package com.liora.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.liora.android.LioraApplication
import com.liora.android.MainActivity
import com.liora.android.R
import com.liora.android.data.downloads.ActiveDownload
import com.liora.android.data.downloads.DownloadBus
import com.liora.android.data.downloads.DownloadJob
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.keys
import com.liora.android.extensions.audio.DownloadDestination
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Descargas de música en segundo plano.
 *
 * El trabajo pesado no vive en el hilo de la interfaz ni en el runtime de una
 * extensión: el servicio pide la URL al proveedor, baja los bytes con el
 * cliente HTTP de Liora y publica el archivo dentro de la app. Mientras tanto
 * deja una notificación con progreso y se puede cancelar desde ella o desde la
 * pantalla de Descargas.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val specs = ConcurrentHashMap<String, DownloadJob>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val job = DownloadJob.fromJson(intent.getStringExtra(EXTRA_JOB))
                if (job == null) {
                    stopIfIdle()
                    return START_NOT_STICKY
                }
                if (!jobs.containsKey(job.id)) {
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
                    DownloadBus.addTasks(tasks)
                    job.collectionKey?.let(DownloadBus::addCollection)
                    specs[job.id] = job
                    startForegroundSafely(titleForStart(job))
                    jobs[job.id] = scope.launch { runJob(job) }
                }
            }

            ACTION_CANCEL -> {
                val key = intent.getStringExtra(EXTRA_KEY).orEmpty()
                cancelMatching(key)
            }

            ACTION_CANCEL_ALL -> {
                jobs.keys.toList().forEach(::cancelJob)
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun runJob(job: DownloadJob) {
        val app = application as LioraApplication
        val prefs = app.prefs
        app.awaitExtensionsLoaded()
        var completed = 0
        var failed = 0
        var lastSaved: DownloadedTrack? = null
        var lastError: String? = null

        try {
            job.tracks.forEachIndexed { index, track ->
                val key = track.downloadKey()
                if (DownloadBus.active.value[key] == null) return@forEachIndexed
                val already = prefs.downloadedTracks().any { saved ->
                    saved.keys().any { it in track.keys() }
                }
                if (already) {
                    DownloadBus.removeTask(key)
                    return@forEachIndexed
                }

                DownloadBus.updateProgress(key, 0f)
                updateNotification(track.title)
                val provider = app.extensions.registry.find(track.providerId)
                val isNativeYoutube = track.providerId == "ytmusic"
                if (provider == null && !isNativeYoutube) {
                    failed++
                    lastError = "No se encuentra el proveedor que dio esta canción"
                    Log.w(TAG, "No se encuentra '${track.providerId}' para '${track.title}'")
                    DownloadBus.removeTask(key)
                    return@forEachIndexed
                }

                val destination = DownloadDestination(
                    artist = job.artist.ifBlank { track.artist },
                    album = job.album.ifBlank { track.album },
                    trackNumber = if (job.isCollection) index + 1 else null,
                )
                val displayName = if (job.isCollection) {
                    String.format(java.util.Locale.ROOT, "%02d - %s", index + 1, track.title)
                } else {
                    track.title
                }

                try {
                    val progress: (Long, Long) -> Unit = { written, total ->
                        val fraction = if (total > 0L) {
                            (written.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        DownloadBus.updateProgress(key, fraction)
                        updateNotification(track.title)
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
                        artist = job.artist.ifBlank { track.artist },
                        album = job.album.ifBlank { track.album },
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
                    lastSaved = saved
                    completed++
                    DownloadBus.notifyChanged()
                    Log.i(TAG, "Descargada '${track.title}' en ${file.location}")
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    failed++
                    lastError = error.message ?: "No se pudo descargar"
                    Log.w(TAG, "No se pudo descargar '${track.title}'", error)
                } finally {
                    DownloadBus.removeTask(key)
                }
            }
        } catch (cancel: CancellationException) {
            DownloadBus.postMessage("Descarga cancelada")
        } finally {
            job.collectionKey?.let(DownloadBus::removeCollection)
            jobs.remove(job.id)
            specs.remove(job.id)
            DownloadBus.notifyChanged()

            val message = if (job.isCollection) {
                when {
                    completed == 0 && failed == 0 -> "Ya estaban descargadas todas las canciones"
                    failed == 0 -> "$completed " + if (completed == 1) {
                        "canción descargada"
                    } else {
                        "canciones descargadas"
                    }

                    completed == 0 -> lastError ?: "No se pudo descargar ninguna canción"
                    else -> "$completed descargadas · $failed con error"
                }
            } else {
                if (completed > 0 && lastSaved != null) {
                    "Guardado en ${lastSaved?.location} (${lastSaved?.format ?: "audio"})"
                } else {
                    lastError ?: "No se pudo descargar"
                }
            }
            DownloadBus.postMessage(message)
            finishJobNotification(job, completed, failed, lastError)
            stopIfIdle()
        }
    }

    private fun cancelMatching(key: String) {
        val ids = specs.values
            .filter { spec ->
                spec.id == key || spec.tracks.any { it.downloadKey() == key }
            }
            .map { it.id }
        ids.forEach(::cancelJob)
        if (ids.isEmpty()) {
            DownloadBus.removeTask(key)
            DownloadBus.postMessage("Descarga cancelada")
        }
    }

    private fun cancelJob(jobId: String) {
        val job = specs[jobId]
        jobs.remove(jobId)?.cancel()
        specs.remove(jobId)
        job?.tracks?.forEach { DownloadBus.removeTask(it.downloadKey()) }
        job?.collectionKey?.let(DownloadBus::removeCollection)
        if (job != null) {
            val app = application as LioraApplication
            job.tracks.firstOrNull()?.let { track ->
                app.extensions.registry.find(track.providerId)?.let { provider ->
                    app.extensions.downloads.cancel(provider)
                }
            }
        }
        DownloadBus.postMessage("Descarga cancelada")
        DownloadBus.notifyChanged()
        stopIfIdle()
    }

    private fun stopIfIdle() {
        if (jobs.isNotEmpty()) {
            updateNotification(null)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun startForegroundSafely(title: String) {
        val notification = buildNotification(title)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(currentTitle: String?) {
        if (jobs.isEmpty() && currentTitle == null) return
        val notification = buildNotification(currentTitle)
        runCatching {
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(currentTitle: String?): Notification {
        val active = DownloadBus.active.value
        val progress = DownloadBus.progress.value
        val total = active.size
        val value = if (total == 0) {
            0f
        } else {
            active.values.sumOf { task -> (progress[task.key] ?: 0f).toDouble() }
                .div(total)
                .toFloat()
        }
        val percent = (value * 100f).toInt().coerceIn(0, 100)
        val title = when (total) {
            0, 1 -> currentTitle ?: "Preparando la descarga…"
            else -> "$total canciones en cola"
        }
        val detail = active.values.firstOrNull { it.title == currentTitle }?.let {
            listOf(it.artist, it.album).filter(String::isNotBlank).joinToString(" · ")
        }.orEmpty()

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Descargando música")
            .setContentText(if (detail.isBlank()) title else "$title · $detail")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, total == 0)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancelar", cancel)
            .build()
    }

    private fun finishJobNotification(
        job: DownloadJob,
        completed: Int,
        failed: Int,
        error: String?,
    ) {
        if (jobs.isNotEmpty()) return
        val openApp = PendingIntent.getActivity(
            this,
            job.id.hashCode(),
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            completed == 0 && failed == 0 -> "Las canciones ya estaban descargadas"
            failed == 0 -> if (job.isCollection) {
                "$completed canciones guardadas en Liora"
            } else {
                "Canción guardada en Liora"
            }

            completed == 0 -> error ?: "No se pudo completar la descarga"
            else -> "$completed descargadas · $failed con error"
        }
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(if (completed > 0) "Descarga completada" else "Descarga terminada")
            .setContentText(text)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        val id = NOTIFICATION_ID + 1 + (job.id.hashCode() and 0x0FFF)
        runCatching {
            NotificationManagerCompat.from(this).notify(id, notification)
        }
    }

    private fun titleForStart(job: DownloadJob): String =
        if (job.isCollection) job.album.ifBlank { job.tracks.size.toString() + " canciones" }
        else job.tracks.firstOrNull()?.title.orEmpty()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Descargas",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progreso de las canciones que Liora guarda en el teléfono"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LioraDownload"
        private const val CHANNEL_ID = "liora_downloads"
        private const val NOTIFICATION_ID = 7301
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
    }
}
