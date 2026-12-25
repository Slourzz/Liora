package com.liora.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.liora.android.LioraApplication
import com.liora.android.MainActivity
import com.liora.android.data.downloads.ActiveDownload
import com.liora.android.data.downloads.DownloadBus
import com.liora.android.data.downloads.DownloadJob
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.keys
import com.liora.android.extensions.audio.DownloadDestination
import com.liora.android.ui.components.LioraIcons
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Descargas de música en segundo plano con progreso global, velocidad suavizada,
 * ETA, carátula en caché y resúmenes útiles sin interrupciones falsas.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val specs = ConcurrentHashMap<String, DownloadJob>()
    private val cancelledJobs = ConcurrentHashMap.newKeySet<String>()
    private val skippedInFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val metricsByKey = ConcurrentHashMap<String, TransferMetrics>()

    private val artworkCache = LruCache<String, Bitmap>(ARTWORK_CACHE_SIZE)
    private val artworkInFlight = ConcurrentHashMap.newKeySet<String>()

    private val sessionLock = Any()
    private val sessionKeys = LinkedHashSet<String>()
    private val sessionDoneKeys = HashSet<String>()
    private val sessionTrackProgress = HashMap<String, Float>()
    private var sessionFailed = 0

    @Volatile private var currentTrack: TrackDisplay? = null
    @Volatile private var isForeground = false
    @Volatile private var lastNotifyAtMs = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val job = DownloadJob.fromJson(intent.getStringExtra(EXTRA_JOB))
                if (job == null) {
                    if (!isForeground && jobs.isEmpty()) {
                        startForegroundSafely()
                    }
                    stopIfIdle()
                    return START_NOT_STICKY
                }
                if (!jobs.containsKey(job.id)) {
                    cancelledJobs.remove(job.id)
                    val tasks = job.tracks.map { track ->
                        ActiveDownload(
                            key = track.downloadKey(),
                            providerId = track.providerId,
                            title = track.title,
                            artist = job.artist.ifBlank { track.artist },
                            album = job.album.ifBlank { track.album },
                            kind = job.kind,
                        )
                    }
                    synchronized(sessionLock) {
                        tasks.forEach { sessionKeys.add(it.key) }
                    }
                    DownloadBus.addTasks(tasks)
                    job.collectionKey?.let(DownloadBus::addCollection)
                    specs[job.id] = job

                    if (currentTrack == null) {
                        val first = job.tracks.firstOrNull()
                        if (first != null) {
                            setCurrentTrack(
                                key = first.downloadKey(),
                                title = first.title,
                                artist = job.artist.ifBlank { first.artist },
                                album = job.album.ifBlank { first.album },
                                artworkUrl = first.artworkUrl,
                            )
                        }
                    }

                    startForegroundSafely()
                    requestNotificationUpdate(force = true)
                    jobs[job.id] = scope.launch { runJob(job) }
                } else if (!isForeground) {
                    startForegroundSafely()
                }
            }

            ACTION_CANCEL -> {
                val key = intent.getStringExtra(EXTRA_KEY).orEmpty()
                cancelMatching(key)
            }

            ACTION_CANCEL_ALL -> {
                val activeIds = jobs.keys.toList()
                activeIds.forEach { cancelJob(it, notifyMessage = false) }
                if (activeIds.isNotEmpty()) {
                    DownloadBus.postMessage(
                        if (activeIds.size == 1) "Descarga cancelada" else "Descargas canceladas",
                    )
                }
                stopIfIdle()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runJob(job: DownloadJob) {
        val app = application as LioraApplication
        val prefs = app.prefs
        app.awaitExtensionsLoaded()

        // Snapshot único por job para no releer preferencias en cada canción
        val existingKeys = prefs.downloadedTracks()
            .flatMapTo(HashSet()) { it.keys() }

        var completed = 0
        var skipped = 0
        var failed = 0
        var lastSaved: DownloadedTrack? = null
        var lastError: String? = null
        val failedItems = ArrayList<String>()

        try {
            job.tracks.forEachIndexed { index, track ->
                val key = track.downloadKey()

                // Si el usuario quitó esta canción de la cola antes de empezar
                if (DownloadBus.active.value[key] == null || skippedInFlightKeys.remove(key)) {
                    removeTrackFromSession(key)
                    return@forEachIndexed
                }

                // Si ya estaba descargada
                if (track.keys().any { it in existingKeys }) {
                    skipped++
                    DownloadBus.removeTask(key)
                    markTrackDone(key, TrackOutcome.SKIPPED)
                    requestNotificationUpdate(force = true)
                    return@forEachIndexed
                }

                val isLocal = track.providerId.equals("local", ignoreCase = true)
                if (isLocal) {
                    skipped++
                    DownloadBus.removeTask(key)
                    markTrackDone(key, TrackOutcome.SKIPPED)
                    return@forEachIndexed
                }

                val artist = job.artist.ifBlank { track.artist }
                val album = job.album.ifBlank { track.album }
                val metrics = TransferMetrics().also { metricsByKey[key] = it }

                setCurrentTrack(
                    key = key,
                    title = track.title,
                    artist = artist,
                    album = album,
                    artworkUrl = track.artworkUrl,
                )
                DownloadBus.updateProgress(key, 0f)
                updateSessionTrackProgress(key, 0f)
                requestNotificationUpdate(force = true)

                val provider = app.extensions.registry.find(track.providerId)
                val isNativeYoutube = track.providerId.equals("ytmusic", ignoreCase = true)
                if (provider == null && !isNativeYoutube) {
                    failed++
                    val reason = "Proveedor no disponible (${track.providerId})"
                    lastError = reason
                    failedItems.add("${track.title} — $reason")
                    Log.w(TAG, "No se encuentra '${track.providerId}' para '${track.title}'")
                    DownloadBus.removeTask(key)
                    metricsByKey.remove(key)
                    markTrackDone(key, TrackOutcome.FAILED)
                    requestNotificationUpdate(force = true)
                    return@forEachIndexed
                }

                val destination = DownloadDestination(
                    artist = artist,
                    album = album,
                    trackNumber = if (job.isCollection) index + 1 else null,
                )
                val displayName = if (job.isCollection) {
                    String.format(Locale.ROOT, "%02d - %s", index + 1, track.title)
                } else {
                    track.title
                }

                var outcome = TrackOutcome.FAILED
                try {
                    var lastProgressAt = 0L
                    var previousStage = metrics.stage

                    val progress: (Long, Long) -> Unit = { written, total ->
                        val now = SystemClock.elapsedRealtime()
                        metrics.onBytes(written, total, now)
                        val fraction = metrics.fraction()

                        val stageChanged = metrics.stage != previousStage
                        if (stageChanged) previousStage = metrics.stage

                        if (now - lastProgressAt >= PROGRESS_THROTTLE_MS || fraction >= 1f || stageChanged) {
                            lastProgressAt = now
                            DownloadBus.updateProgress(key, fraction)
                            updateSessionTrackProgress(key, fraction)
                        }
                        if (stageChanged || now - lastNotifyAtMs >= NOTIFY_THROTTLE_MS) {
                            requestNotificationUpdate(force = stageChanged)
                        }
                    }

                    val file = if (isNativeYoutube) {
                        app.extensions.downloads.downloadNative(
                            providerId = track.providerId,
                            trackId = track.id,
                            quality = null,
                            displayName = displayName,
                            destination = destination,
                            allowedDomains = listOf("googlevideo.com", "*.googlevideo.com"),
                            sourceResolver = { id, quality ->
                                app.extensions.providers.downloadSource(id, quality, track.providerId)
                            },
                            onProgress = progress,
                        )
                    } else {
                        app.extensions.downloads.download(
                            provider = requireNotNull(provider),
                            trackId = track.id,
                            quality = null,
                            displayName = displayName,
                            destination = destination,
                            onProgress = progress,
                        )
                    }

                    val saved = DownloadedTrack(
                        providerId = track.providerId,
                        trackId = track.id,
                        title = track.title,
                        artist = artist,
                        album = album,
                        uri = file.uri?.toString().orEmpty(),
                        location = file.location,
                        fileName = file.displayName,
                        format = file.format,
                        artworkUrl = track.artworkUrl,
                        downloadedAt = System.currentTimeMillis(),
                        durationMs = track.durationMs,
                        trackNumber = if (job.isCollection) index + 1 else null,
                        kind = job.kind,
                    )
                    prefs.addDownloadedTrack(saved)
                    existingKeys.addAll(saved.keys())
                    lastSaved = saved
                    completed++
                    outcome = TrackOutcome.COMPLETED
                    DownloadBus.notifyChanged()
                    Log.i(TAG, "Descargada '${track.title}' en ${file.location}")
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    failed++
                    val reason = error.message?.takeIf { it.isNotBlank() } ?: "Error al descargar"
                    lastError = reason
                    failedItems.add("${track.title} — $reason")
                    Log.w(TAG, "No se pudo descargar '${track.title}'", error)
                } finally {
                    metricsByKey.remove(key)
                    DownloadBus.removeTask(key)
                    if (job.id !in cancelledJobs) {
                        markTrackDone(key, outcome)
                    }
                    if (job.isCollection) {
                        delay(150L)
                    }
                }
            }
        } catch (cancel: CancellationException) {
            cancelledJobs.add(job.id)
        } finally {
            job.collectionKey?.let(DownloadBus::removeCollection)
            jobs.remove(job.id)
            specs.remove(job.id)
            val wasCancelled = cancelledJobs.remove(job.id)
            DownloadBus.notifyChanged()

            if (!wasCancelled) {
                val message = buildSummaryToast(job, completed, skipped, failed, lastSaved, lastError)
                DownloadBus.postMessage(message)
                finishJobNotification(job, completed, skipped, failed, lastSaved, lastError, failedItems)
            }
            stopIfIdle()
        }
    }

    private fun cancelMatching(key: String) {
        if (key.isBlank()) return

        // 1) Coincidencia directa por jobId
        if (specs.containsKey(key)) {
            cancelJob(key, notifyMessage = true)
            return
        }

        // 2) Coincidencia por canción dentro de un job
        val matchingSpec = specs.values.firstOrNull { spec ->
            spec.tracks.any { it.downloadKey() == key }
        }
        if (matchingSpec == null) {
            DownloadBus.removeTask(key)
            removeTrackFromSession(key)
            DownloadBus.postMessage("Descarga cancelada")
            requestNotificationUpdate(force = true)
            return
        }

        // Si el job es de una sola canción, cancela el job completo
        if (matchingSpec.tracks.size == 1) {
            cancelJob(matchingSpec.id, notifyMessage = true)
            return
        }

        // En colección: si la canción aún está en cola, solo la quitamos sin matar el álbum
        if (currentTrack?.key != key) {
            DownloadBus.removeTask(key)
            removeTrackFromSession(key)
            skippedInFlightKeys.add(key)
            DownloadBus.notifyChanged()
            DownloadBus.postMessage("Canción quitada de la cola")
            requestNotificationUpdate(force = true)
        } else {
            // Si está transfiriéndose justo ahora y tu DownloadManager no expone cancel(trackId),
            // se cancela el job para liberar el socket inmediatamente.
            cancelJob(matchingSpec.id, notifyMessage = true)
        }
    }

    private fun cancelJob(jobId: String, notifyMessage: Boolean) {
        val job = specs.remove(jobId)
        cancelledJobs.add(jobId)
        jobs.remove(jobId)?.cancel()

        if (job != null) {
            job.tracks.forEach { track ->
                val key = track.downloadKey()
                metricsByKey.remove(key)
                DownloadBus.removeTask(key)
                removeTrackFromSession(key)
            }
            job.collectionKey?.let(DownloadBus::removeCollection)

            val app = application as LioraApplication
            job.tracks
                .map { it.providerId }
                .distinct()
                .forEach { providerId ->
                    app.extensions.registry.find(providerId)?.let { provider ->
                        app.extensions.downloads.cancel(provider)
                    }
                }
        }

        if (notifyMessage) {
            DownloadBus.postMessage("Descarga cancelada")
        }
        DownloadBus.notifyChanged()
        stopIfIdle()
    }

    private fun stopIfIdle() {
        if (jobs.isNotEmpty()) {
            requestNotificationUpdate(force = true)
            return
        }
        synchronized(sessionLock) {
            sessionKeys.clear()
            sessionDoneKeys.clear()
            sessionTrackProgress.clear()
            sessionFailed = 0
        }
        metricsByKey.clear()
        currentTrack = null
        isForeground = false
        lastNotifyAtMs = 0L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun startForegroundSafely() {
        val notification = buildProgressNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isForeground = true
        lastNotifyAtMs = SystemClock.elapsedRealtime()
    }

    private fun requestNotificationUpdate(force: Boolean = false) {
        if (jobs.isEmpty() && !isForeground) return
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return

        val now = SystemClock.elapsedRealtime()
        if (!force && now - lastNotifyAtMs < NOTIFY_THROTTLE_MS) return
        lastNotifyAtMs = now

        val notification = buildProgressNotification()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    private fun buildProgressNotification(): Notification {
        val snapshot = currentTrack
        val metrics = snapshot?.let { metricsByKey[it.key] }

        val stats = synchronized(sessionLock) {
            val total = sessionKeys.size
            val done = sessionDoneKeys.size
            val activeSum = sessionTrackProgress.entries.sumOf { (k, v) ->
                if (k !in sessionDoneKeys) v.toDouble() else 0.0
            }
            val fraction = if (total == 0) {
                0f
            } else {
                ((done + activeSum) / total).toFloat().coerceIn(0f, 1f)
            }
            SessionSnapshot(
                total = total,
                done = done,
                failed = sessionFailed,
                overallFraction = fraction,
            )
        }

        val currentIndex = (stats.done + 1).coerceAtMost(stats.total.coerceAtLeast(1))
        val percent = (stats.overallFraction * 100f).toInt().coerceIn(0, 100)
        val permille = (stats.overallFraction * PROGRESS_MAX).toInt().coerceIn(0, PROGRESS_MAX)
        val aggregateSpeed = metricsByKey.values.sumOf { it.speedBytesPerSec }

        val stage = metrics?.stage ?: DownloadStage.PREPARING
        val singleHasKnownSize = metrics != null && metrics.totalBytes > 0L
        val isIndeterminate = when {
            stats.total == 0 -> true
            stats.total == 1 -> stage == DownloadStage.PREPARING || stage == DownloadStage.SAVING || !singleHasKnownSize
            else -> stats.done == 0 && (stage == DownloadStage.PREPARING || !singleHasKnownSize)
        }

        val title = snapshot?.title?.ifBlank { null } ?: "Preparando descarga…"
        val artist = snapshot?.artist.orEmpty()

        val etaText = if (stats.total == 1 && stage == DownloadStage.DOWNLOADING) {
            metrics?.etaSeconds()?.let(::formatEta)
        } else {
            null
        }

        val statusText = when {
            stage == DownloadStage.PREPARING -> "Obteniendo enlace…"
            stage == DownloadStage.SAVING -> "Guardando archivo…"
            metrics == null -> "Preparando…"
            metrics.totalBytes > 0L -> buildString {
                append("${formatBytes(metrics.writtenBytes)} / ${formatBytes(metrics.totalBytes)}")
                if (aggregateSpeed >= MIN_SPEED_DISPLAY_BPS) {
                    append(" · ${formatBytes(aggregateSpeed.toLong())}/s")
                }
            }
            metrics.writtenBytes > 0L -> buildString {
                append(formatBytes(metrics.writtenBytes))
                if (aggregateSpeed >= MIN_SPEED_DISPLAY_BPS) {
                    append(" · ${formatBytes(aggregateSpeed.toLong())}/s")
                }
            }
            else -> "Conectando…"
        }

        val contentText = buildString {
            if (artist.isNotBlank()) {
                append(artist)
                append(" · ")
            }
            append(statusText)
            if (stats.failed > 0) {
                append(" · ${stats.failed} con error")
            }
        }

        val subText = when {
            stats.total > 1 && isIndeterminate -> "$currentIndex/${stats.total}"
            stats.total > 1 -> "$currentIndex/${stats.total} · $percent%"
            !isIndeterminate -> if (etaText != null) "$percent% · $etaText" else "$percent%"
            else -> null
        }

        val largeIcon = snapshot?.artworkUrl?.let { artworkCache.get(it) }
        val openDownloads = openDownloadsPendingIntent(requestCode = 0)
        val cancelAction = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelLabel = if (stats.total > 1) "Cancelar todo" else "Cancelar"

        return NotificationCompat.Builder(this, CHANNEL_PROGRESS_ID)
            .setSmallIcon(LioraIcons.System.Download)
            .setLargeIcon(largeIcon)
            .setContentTitle(title)
            .setContentText(contentText)
            .setSubText(subText)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setLocalOnly(true)
            .setWhen(0L)
            .setShowWhen(false)
            .setProgress(PROGRESS_MAX, permille, isIndeterminate)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openDownloads)
            .addAction(LioraIcons.System.Cancel, cancelLabel, cancelAction)
            .build()
    }

    private fun finishJobNotification(
        job: DownloadJob,
        completed: Int,
        skipped: Int,
        failed: Int,
        lastSaved: DownloadedTrack?,
        error: String?,
        failedItems: List<String>,
    ) {
        val manager = NotificationManagerCompat.from(this)
        if (!manager.areNotificationsEnabled()) return

        val id = NOTIFICATION_ID + 1 + (job.id.hashCode() and 0x0FFF)
        val openDownloads = openDownloadsPendingIntent(requestCode = id)

        val title: String
        val text: String
        val icon = if (failed > 0 && completed == 0) {
            LioraIcons.System.Cancel
        } else {
            LioraIcons.System.DownloadDone
        }

        when {
            completed == 0 && failed == 0 && skipped > 0 -> {
                title = "Sin cambios"
                text = if (job.isCollection) {
                    "Las $skipped canciones ya estaban guardadas"
                } else {
                    "Esta canción ya estaba guardada"
                }
            }

            failed == 0 && !job.isCollection && lastSaved != null -> {
                title = "Descargada: ${lastSaved.title}"
                val fmt = lastSaved.format?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT)
                text = listOfNotNull(lastSaved.artist.ifBlank { null }, fmt).joinToString(" · ")
            }

            failed == 0 -> {
                title = "Descarga completada"
                text = buildString {
                    append("$completed ")
                    append(if (completed == 1) "canción guardada" else "canciones guardadas")
                    if (skipped > 0) append(" · $skipped ya estaban")
                }
            }

            completed == 0 -> {
                title = "No se pudo descargar"
                text = error ?: "Ocurrió un error al descargar"
            }

            else -> {
                title = "Descarga con errores"
                text = buildString {
                    append("$completed guardadas · $failed con error")
                    if (skipped > 0) append(" · $skipped omitidas")
                }
            }
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_COMPLETE_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openDownloads)
            .setGroup(GROUP_COMPLETED)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(LioraIcons.System.DownloadDone, "Ver descargas", openDownloads)

        if (!job.isCollection) {
            lastSaved?.artworkUrl?.let { url ->
                artworkCache.get(url)?.let(builder::setLargeIcon)
            }
        }

        if (failedItems.isNotEmpty()) {
            val inbox = NotificationCompat.InboxStyle()
                .setBigContentTitle(title)
                .setSummaryText(text)
            failedItems.take(MAX_ERROR_LINES).forEach(inbox::addLine)
            if (failedItems.size > MAX_ERROR_LINES) {
                inbox.addLine("+ ${failedItems.size - MAX_ERROR_LINES} errores más")
            }
            builder.setStyle(inbox)
        } else if (text.length > 48) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))
        }

        runCatching { manager.notify(id, builder.build()) }
    }

    private fun buildSummaryToast(
        job: DownloadJob,
        completed: Int,
        skipped: Int,
        failed: Int,
        lastSaved: DownloadedTrack?,
        lastError: String?,
    ): String = if (job.isCollection) {
        val collectionName = job.album.trim()
        when {
            completed == 0 && failed == 0 -> "Las canciones ya estaban descargadas"
            completed == 0 -> lastError ?: "No se pudo descargar ninguna canción"
            failed == 0 -> {
                if (collectionName.isNotBlank()) {
                    val countLabel = if (completed == 1) "Canción descargada" else "Canciones descargadas"
                    "$completed $countLabel de $collectionName"
                } else {
                    if (completed == 1) "1 canción descargada" else "$completed canciones descargadas"
                }
            }
            else -> {
                if (collectionName.isNotBlank()) {
                    "$completed Canciones descargadas de $collectionName · $failed con error"
                } else {
                    "$completed descargadas · $failed con error"
                }
            }
        }
    } else {
        if (completed > 0) {
            "Canción descargada"
        } else if (skipped > 0) {
            "La canción ya estaba descargada"
        } else {
            lastError ?: "No se pudo descargar"
        }
    }

    private fun setCurrentTrack(
        key: String,
        title: String,
        artist: String,
        album: String,
        artworkUrl: String?,
    ) {
        currentTrack = TrackDisplay(
            key = key,
            title = title,
            artist = artist,
            album = album,
            artworkUrl = artworkUrl,
        )
        fetchArtworkAsync(artworkUrl)
    }

    private fun fetchArtworkAsync(artworkUrl: String?) {
        if (artworkUrl.isNullOrBlank()) return
        if (artworkCache.get(artworkUrl) != null) return
        if (!artworkInFlight.add(artworkUrl)) return

        scope.launch {
            try {
                val bitmap = downloadArtworkBitmap(artworkUrl)
                if (bitmap != null) {
                    artworkCache.put(artworkUrl, bitmap)
                    if (currentTrack?.artworkUrl == artworkUrl && jobs.isNotEmpty()) {
                        requestNotificationUpdate(force = true)
                    }
                }
            } finally {
                artworkInFlight.remove(artworkUrl)
            }
        }
    }

    private fun downloadArtworkBitmap(url: String): Bitmap? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4000
            readTimeout = 4000
            instanceFollowRedirects = true
        }
        try {
            val bytes = connection.inputStream.use { input ->
                val raw = input.readBytes()
                if (raw.size > MAX_ARTWORK_BYTES) return@runCatching null
                raw
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, ARTWORK_PX)
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                ?: return@runCatching null
            toSquareNotificationArtwork(decoded, ARTWORK_PX)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun toSquareNotificationArtwork(decoded: Bitmap, sizePx: Int): Bitmap {
        val w = decoded.width
        val h = decoded.height
        val ratio = if (h > 0) w.toFloat() / h.toFloat() else 1f
        val isNearSquare = ratio in 0.85f..1.20f

        if (isNearSquare) {
            val side = min(w, h)
            val x = (w - side) / 2
            val y = (h - side) / 2
            val cropped = Bitmap.createBitmap(decoded, x, y, side, side)
            val scaled = if (side == sizePx) {
                cropped
            } else {
                Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
            }
            if (cropped !== decoded && cropped !== scaled) cropped.recycle()
            if (decoded !== scaled) decoded.recycle()
            return scaled
        }

        // Miniatura panorámica (16:9): fondo oscurecido + imagen completa centrada
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val bgSide = min(w, h)
        val bgSrc = Rect(
            (w - bgSide) / 2,
            (h - bgSide) / 2,
            (w + bgSide) / 2,
            (h + bgSide) / 2,
        )
        canvas.drawBitmap(decoded, bgSrc, Rect(0, 0, sizePx, sizePx), paint)
        canvas.drawColor(Color.argb(150, 12, 12, 16))

        val scale = min(sizePx.toFloat() / w, sizePx.toFloat() / h)
        val drawW = (w * scale).toInt()
        val drawH = (h * scale).toInt()
        val left = (sizePx - drawW) / 2
        val top = (sizePx - drawH) / 2
        canvas.drawBitmap(decoded, null, Rect(left, top, left + drawW, top + drawH), paint)

        decoded.recycle()
        return output
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        val halfW = width / 2
        val halfH = height / 2
        while (halfW / inSampleSize >= reqSize && halfH / inSampleSize >= reqSize) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun updateSessionTrackProgress(key: String, fraction: Float) {
        synchronized(sessionLock) {
            if (key !in sessionDoneKeys) {
                sessionTrackProgress[key] = fraction.coerceIn(0f, 1f)
            }
        }
    }

    private fun markTrackDone(key: String, outcome: TrackOutcome) {
        synchronized(sessionLock) {
            if (!sessionDoneKeys.add(key)) return
            sessionTrackProgress.remove(key)
            if (outcome == TrackOutcome.FAILED) {
                sessionFailed++
            }
        }
    }

    private fun removeTrackFromSession(key: String) {
        synchronized(sessionLock) {
            sessionKeys.remove(key)
            sessionDoneKeys.remove(key)
            sessionTrackProgress.remove(key)
        }
    }

    private fun openDownloadsPendingIntent(requestCode: Int): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_OPEN_DOWNLOADS, true)
        }
        return PendingIntent.getActivity(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        if (manager.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
            val progressChannel = NotificationChannel(
                CHANNEL_PROGRESS_ID,
                "Descargas en curso",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Progreso en vivo de las canciones que Liora está descargando"
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(progressChannel)
        }

        if (manager.getNotificationChannel(CHANNEL_COMPLETE_ID) == null) {
            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE_ID,
                "Descargas completadas",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Avisos cuando una descarga termina o presenta errores"
                setShowBadge(true)
            }
            manager.createNotificationChannel(completeChannel)
        }
    }

    override fun onDestroy() {
        artworkCache.evictAll()
        scope.cancel()
        super.onDestroy()
    }

    private enum class DownloadStage {
        PREPARING,
        DOWNLOADING,
        SAVING,
    }

    private enum class TrackOutcome {
        COMPLETED,
        FAILED,
        SKIPPED,
    }

    private data class TrackDisplay(
        val key: String,
        val title: String,
        val artist: String,
        val album: String,
        val artworkUrl: String?,
    )

    private data class SessionSnapshot(
        val total: Int,
        val done: Int,
        val failed: Int,
        val overallFraction: Float,
    )

    private class TransferMetrics {
        @Volatile var writtenBytes: Long = 0L
        @Volatile var totalBytes: Long = -1L
        @Volatile var speedBytesPerSec: Double = 0.0
        @Volatile var stage: DownloadStage = DownloadStage.PREPARING

        private var lastSampleAtMs: Long = 0L
        private var lastSampleBytes: Long = 0L

        fun onBytes(written: Long, total: Long, nowMs: Long) {
            writtenBytes = written
            totalBytes = total
            stage = when {
                total > 0L && written >= total -> DownloadStage.SAVING
                written > 0L -> DownloadStage.DOWNLOADING
                else -> DownloadStage.PREPARING
            }

            if (lastSampleAtMs == 0L) {
                lastSampleAtMs = nowMs
                lastSampleBytes = written
                return
            }

            val deltaMs = nowMs - lastSampleAtMs
            if (deltaMs >= SPEED_WINDOW_MS) {
                val deltaBytes = (written - lastSampleBytes).coerceAtLeast(0L)
                val instantSpeed = deltaBytes * 1000.0 / deltaMs.toDouble()
                speedBytesPerSec = if (speedBytesPerSec <= 0.0) {
                    instantSpeed
                } else {
                    speedBytesPerSec * 0.65 + instantSpeed * 0.35
                }
                lastSampleAtMs = nowMs
                lastSampleBytes = written
            }
        }

        fun fraction(): Float = if (totalBytes > 0L) {
            (writtenBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        fun etaSeconds(): Long? {
            if (totalBytes <= 0L || speedBytesPerSec < MIN_SPEED_DISPLAY_BPS) return null
            val remaining = (totalBytes - writtenBytes).coerceAtLeast(0L)
            if (remaining == 0L) return 0L
            return (remaining / speedBytesPerSec).roundToLong()
        }
    }

    companion object {
        private const val TAG = "LioraDownload"
        private const val CHANNEL_PROGRESS_ID = "liora_downloads"
        private const val CHANNEL_COMPLETE_ID = "liora_downloads_complete"
        private const val GROUP_COMPLETED = "com.liora.android.group.DOWNLOADS_DONE"
        private const val NOTIFICATION_ID = 7301

        private const val PROGRESS_MAX = 1000
        private const val PROGRESS_THROTTLE_MS = 100L
        private const val NOTIFY_THROTTLE_MS = 700L
        private const val SPEED_WINDOW_MS = 350L
        private const val MIN_SPEED_DISPLAY_BPS = 1024.0
        private const val MAX_ERROR_LINES = 5
        private const val ARTWORK_CACHE_SIZE = 12
        private const val ARTWORK_PX = 192
        private const val MAX_ARTWORK_BYTES = 2 * 1024 * 1024

        const val EXTRA_OPEN_DOWNLOADS = "com.liora.android.extra.OPEN_DOWNLOADS"
        private const val ACTION_START = "com.liora.android.action.START_DOWNLOAD"
        private const val ACTION_CANCEL = "com.liora.android.action.CANCEL_DOWNLOAD"
        private const val ACTION_CANCEL_ALL = "com.liora.android.action.CANCEL_ALL_DOWNLOADS"
        private const val EXTRA_JOB = "download_job"
        private const val EXTRA_KEY = "download_key"

        fun enqueue(context: Context, job: DownloadJob) {
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_JOB, job.toJson())
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context, key: String) {
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_CANCEL)
                .putExtra(EXTRA_KEY, key)
            runCatching { context.startService(intent) }
        }

        fun cancelAll(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
                .setAction(ACTION_CANCEL_ALL)
            runCatching { context.startService(intent) }
        }

        private fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(Locale.ROOT, "%.0f KB", kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return String.format(Locale.ROOT, "%.1f MB", mb)
            val gb = mb / 1024.0
            return String.format(Locale.ROOT, "%.2f GB", gb)
        }

        private fun formatEta(seconds: Long): String {
            if (seconds <= 1L) return "~1 s"
            if (seconds < 60L) return "~${seconds} s"
            val mins = seconds / 60L
            val remSec = seconds % 60L
            return if (mins < 60L) {
                if (remSec == 0L) "~${mins} min" else "~${mins} min ${remSec} s"
            } else {
                val hours = mins / 60L
                val remMin = mins % 60L
                "~${hours} h ${remMin} min"
            }
        }
    }
}