package com.liora.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.CompositeMediaSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaPeriod
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.Allocator
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.ConnectionResult
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.liora.android.LioraApplication
import com.liora.android.automix.AutoMixManager
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.data.video.MusicVideoTypes
import com.liora.android.data.video.VideoPlaybackIntent
import com.liora.android.data.video.VideoTrackPolicy
import com.liora.android.extensions.ExtLog
import com.liora.android.extensions.audio.ProviderDataSourceFactory
import com.liora.android.extensions.audio.ProviderSourceRegistry
import com.liora.android.extensions.session.SessionStore
import com.liora.android.ui.components.AudioFormatDetector
import com.liora.android.ui.components.AudioStreamQualityInfo
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.math.cos
import kotlin.math.sin
import com.liora.android.ui.components.LioraIcons

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var notificationLiked = false
    private var notificationLikeEnabled = false
    private var likeStateReceiver: BroadcastReceiver? = null
    private var stopWatchingSpatialAudio: (() -> Unit)? = null
    private var stopWatchingVideoNetwork: (() -> Unit)? = null
    private var stopWatchingSkipSilence: (() -> Unit)? = null
    private var stopWatchingPauseOnZeroVolume: (() -> Unit)? = null
    private var volumeObserver: ContentObserver? = null
    private var volumeReceiver: BroadcastReceiver? = null
    private var autoMixManager: AutoMixManager? = null
    private var stopWatchingAutoMix: (() -> Unit)? = null
    private var crossfadeJob: Job? = null
    private var playbackPlayer: ExoPlayer? = null
    /** Segundo reproductor que suena superpuesto durante el crossfade real. */
    private var crossfadePlayer: ExoPlayer? = null
    private var crossfadeSourceFactory: MediaSource.Factory? = null
    private var crossfadeToneOutgoing: CrossfadeToneProcessor? = null
    private var crossfadeToneIncoming: CrossfadeToneProcessor? = null
    private val sleepTimerHandler = Handler(Looper.getMainLooper())
    private var sleepTimerDeadlineElapsedMs = 0L
    private var sleepTimerBaseVolume = 1f
    private var lastSleepTimerPublishElapsedMs = 0L

    private val sleepTimerTicker = object : Runnable {
        override fun run() {
            val player = playbackPlayer ?: return
            val deadline = sleepTimerDeadlineElapsedMs
            if (deadline <= 0L) return

            val now = SystemClock.elapsedRealtime()
            val remaining = (deadline - now).coerceAtLeast(0L)
            if (remaining == 0L) {
                sleepTimerDeadlineElapsedMs = 0L
                player.pause()
                // Ya pausado, restaura el nivel para la siguiente reproducción.
                player.volume = sleepTimerBaseVolume
                publishSleepTimerRemaining(0L)
                lastSleepTimerPublishElapsedMs = 0L
                return
            }

            // El fundido afecta solo al volumen de salida de ExoPlayer; no
            // modifica el volumen multimedia del teléfono. Los últimos 20 s
            // bajan progresivamente hasta la pausa.
            val fadeDurationMs = 20_000L
            val fade = if (remaining < fadeDurationMs) {
                (remaining.toFloat() / fadeDurationMs).coerceIn(0f, 1f)
            } else {
                1f
            }
            player.volume = sleepTimerBaseVolume * fade

            if (lastSleepTimerPublishElapsedMs == 0L || now - lastSleepTimerPublishElapsedMs >= 500L) {
                publishSleepTimerRemaining(remaining)
                lastSleepTimerPublishElapsedMs = now
            }
            sleepTimerHandler.postDelayed(this, 250L)
        }
    }

    private val likeSessionCommand = SessionCommand(ACTION_NOTIFICATION_LIKE, Bundle.EMPTY)

    private val sessionCallback = object : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ConnectionResult {
            val commands = ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(likeSessionCommand)
                .build()
            return ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == ACTION_NOTIFICATION_LIKE) {
                // La acción remota llega al mismo ViewModel que actualiza el
                // corazón de PlayerUi; éste devuelve el nuevo estado al servicio.
                sendBroadcast(Intent(ACTION_NOTIFICATION_LIKE).setPackage(packageName))
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return Futures.immediateFuture(
                SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED),
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as LioraApplication
        val prefs = app.prefs

        // Los origins HTTP pasan por la política de red de Liora: cada salto
        // de una redirección se comprueba y las cabeceras de una fuente no
        // viajan a otro dominio. Lo local (ficheros del teléfono) sigue
        // usando el comportamiento normal de Media3.
        val baseDataSourceFactory = ProviderDataSourceFactory(
            context = this,
            sessions = SessionStore(this),
        )

        // Resuelve las pistas remotas (liora://resolve/<providerId>/<trackId>)
        // en el hilo Loader de ExoPlayer justo antes de reproducir o pre-bufferear
        // cada pista, evitando bloquear el hilo principal o que las URLs caduquen.
        val resolvingDataSourceFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme != RESOLVE_SCHEME || uri.host != RESOLVE_HOST) {
                return@Factory dataSpec
            }
            val segments = uri.pathSegments
            val providerId = segments.getOrNull(0) ?: return@Factory dataSpec
            val trackId = segments.getOrNull(1) ?: return@Factory dataSpec
            val part = uri.getQueryParameter("part")

            // Si la canción se descargó mientras esperaba en la cola, usa el fichero local.
            val localUri = prefs.downloadedTracks().firstOrNull { file ->
                file.keys().any { it == "$providerId:$trackId" || it == trackId }
            }?.playbackUri()
            if (localUri != null) {
                if (part == "video") {
                    throw VideoUnavailableException("La pista local $trackId no tiene stream de vídeo")
                }
                return@Factory dataSpec.withUri(localUri)
            }

            if (providerId == "ytmusic" && (part == "video" || part == "audio")) {
                val maxHeight = uri.getQueryParameter("maxHeight")?.toIntOrNull()
                val resolvedUrl = runBlocking(Dispatchers.IO) {
                    val streams = app.extensions.providers.youtubePlaybackStreams(
                        trackId = trackId,
                        preferVideo = true,
                        maxVideoHeight = maxHeight,
                    ) ?: throw IOException("Sin streams para $providerId:$trackId")
                    if (streams.audio.isExpired()) {
                        throw IOException("Fuente de audio caducada para $providerId:$trackId")
                    }

                    if (part == "video") {
                        if (MusicVideoTypes.isStaticArtTrack(streams.musicVideoType)) {
                            throw VideoUnavailableException(
                                "La pista $trackId es una carátula estática, no un videoclip",
                            )
                        }
                        val videoSource = (streams.video ?: throw VideoUnavailableException("Sin stream de vídeo para $trackId"))
    .also { if (it.isExpired()) throw IOException("El enlace del vídeo caducó para $trackId") }
                        val videoResolved = app.extensions.audio.resolve(videoSource)
                            ?: throw IOException("No se pudo resolver el vídeo para $trackId")
                        if (videoResolved.headers.isNotEmpty()) {
                            ProviderSourceRegistry.register(videoResolved.url, videoResolved.headers)
                        }
                        videoResolved.url
                    } else {
                        val audioResolved = app.extensions.audio.resolve(streams.audio)
                            ?: throw IOException("No se pudo resolver el audio para $providerId:$trackId")
                        if (audioResolved.headers.isNotEmpty()) {
                            ProviderSourceRegistry.register(audioResolved.url, audioResolved.headers)
                        }
                        audioResolved.url
                    }
                }
                return@Factory dataSpec.withUri(Uri.parse(resolvedUrl))
            }

            val resolved = runBlocking(Dispatchers.IO) {
                val source = app.extensions.providers.audioSource(trackId, providerId = providerId)
                    ?: throw IOException("Sin fuente de audio para $providerId:$trackId")
                if (source.isExpired()) {
                    throw IOException("Fuente caducada para $providerId:$trackId")
                }
                app.extensions.audio.resolve(source)
                    ?: throw IOException("No se pudo resolver el stream de $providerId:$trackId")
            }

            if (resolved.headers.isNotEmpty()) {
                ProviderSourceRegistry.register(resolved.url, resolved.headers)
            }
            dataSpec.withUri(Uri.parse(resolved.url))
        }

        // El procesador se crea junto al reproductor. La preferencia se lee
        // antes de iniciar la salida de audio y después se observa para poder
        // activar/desactivar el efecto sin recrear ExoPlayer.
        val spatialProcessor = SpatialAudioProcessor().apply {
            enabled = prefs.spatialAudio
        }
        stopWatchingSpatialAudio = prefs.watchSpatialAudio { enabled ->
            spatialProcessor.enabled = enabled
        }

        // Color tonal del crossfade real en el reproductor principal (saliente).
        val toneOutgoing = CrossfadeToneProcessor()
        crossfadeToneOutgoing = toneOutgoing

        // Si un tema no tiene vídeo disponible, falla de inmediato sin reintentos
        // para que MusicViewModel vuelva a audio al instante.
        val videoLoadErrorPolicy = object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(
                loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo,
            ): Long {
                val error = loadErrorInfo.exception
                if (error is VideoUnavailableException || error.cause is VideoUnavailableException) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }

        val defaultMediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(resolvingDataSourceFactory)
            .setLoadErrorHandlingPolicy(videoLoadErrorPolicy)

        val videoAwareMediaSourceFactory = object : MediaSource.Factory {
            override fun setDrmSessionManagerProvider(
                drmSessionManagerProvider: DrmSessionManagerProvider,
            ): MediaSource.Factory {
                defaultMediaSourceFactory.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(
                loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
            ): MediaSource.Factory {
                defaultMediaSourceFactory.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }

            override fun getSupportedTypes(): IntArray = defaultMediaSourceFactory.supportedTypes

            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                val uri = mediaItem.localConfiguration?.uri
                if (uri?.scheme != RESOLVE_SCHEME || uri.host != RESOLVE_HOST) {
                    return defaultMediaSourceFactory.createMediaSource(mediaItem)
                }

                val providerId = uri.pathSegments.getOrNull(0)
                val trackId = uri.pathSegments.getOrNull(1)
                if (providerId != "ytmusic" || trackId.isNullOrBlank()) {
                    return defaultMediaSourceFactory.createMediaSource(mediaItem)
                }

                // El reproductor secundario del crossfade pide solo audio: dos
                // decodificadores de vídeo a la vez no aportan nada al cruce.
                if (uri.getQueryParameter("crossfadeAudio") != null) {
                    return defaultMediaSourceFactory.createMediaSource(mediaItem)
                }

                // Solo los MediaItem marcados explícitamente con `video=1`
                // intentan reproducir videoclip. El resto de la cola suena en
                // audio hasta que MusicViewModel encuentre su videoclip real;
                // así una pista ATV no se cuela como portada estática.
                val videoItem = uri.getQueryParameter("video") == "1"
                if (!videoItem || !VideoPlaybackIntent.isWanted(trackId)) {
                    android.util.Log.i(
                        "LioraExt",
                        "VideoMode: $trackId fuente de audio (videoItem=$videoItem)",
                    )
                    return defaultMediaSourceFactory.createMediaSource(mediaItem)
                }
                android.util.Log.i("LioraExt", "VideoMode: construyendo fuente de vídeo para $trackId")

                val maxHeight = VideoTrackPolicy.limitsFor(this@PlaybackService).maxHeight
                return YouTubeVideoMediaSource(
                    item = mediaItem,
                    trackId = trackId,
                    maxHeight = maxHeight,
                    app = app,
                    delegateFactory = defaultMediaSourceFactory,
                )
            }
        }

        val trackSelector = DefaultTrackSelector(this).also { selector ->
            VideoTrackPolicy.applyTo(this, selector)
        }
        stopWatchingVideoNetwork = VideoTrackPolicy.watchNetwork(this, trackSelector)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_000,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500,
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val player = ExoPlayer.Builder(
            this,
            LioraSpatialRenderersFactory(this, spatialProcessor, listOf(toneOutgoing)),
        )
            .setMediaSourceFactory(videoAwareMediaSourceFactory)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .build()
        playbackPlayer = player
        crossfadeSourceFactory = videoAwareMediaSourceFactory
        player.skipSilenceEnabled = prefs.skipSilence
        stopWatchingSkipSilence = prefs.watchSkipSilence { enabled ->
            playbackPlayer?.skipSilenceEnabled = enabled
            crossfadePlayer?.skipSilenceEnabled = enabled
        }

        // Pausa la reproducción cuando el volumen multimedia del teléfono llega
        // a 0, si el usuario activó la opción. Se observa tanto el ajuste del
        // sistema como el broadcast de cambio de volumen para cubrir todos los
        // fabricantes.
        val audioManager = getSystemService(AudioManager::class.java)
        if (audioManager != null) {
            val checkVolume: () -> Unit = {
                val current = playbackPlayer
                if (
                    current != null &&
                    current.playWhenReady &&
                    prefs.pauseOnZeroVolume &&
                    audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) <= 0
                ) {
                    current.pause()
                }
            }
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    checkVolume()
                }
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (
                        intent.getIntExtra(
                            "android.media.EXTRA_VOLUME_STREAM_TYPE",
                            Int.MIN_VALUE,
                        ) == AudioManager.STREAM_MUSIC
                    ) {
                        checkVolume()
                    }
                }
            }
            contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer,
            )
            ContextCompat.registerReceiver(
                this,
                receiver,
                IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            volumeObserver = observer
            volumeReceiver = receiver
            stopWatchingPauseOnZeroVolume = prefs.watchPauseOnZeroVolume { enabled ->
                if (enabled) checkVolume()
            }
        }

        val notificationProvider = DefaultMediaNotificationProvider(this).apply {
            setSmallIcon(LioraIcons.Res.NotificationLiora)
        }
        setMediaNotificationProvider(notificationProvider)

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(sessionCallback)
            .setMediaButtonPreferences(mediaButtons(player.shuffleModeEnabled))
            .build()

        // AutoMix vive junto al único ExoPlayer: observa la pareja actual y,
        // cuando toca, cede el reloj a su motor PCM y devuelve la cola a B.
        autoMixManager = AutoMixManager(this, player, prefs).also { it.start() }
        (application as LioraApplication).autoMixManager = autoMixManager
        // AutoMix y crossfade fijo son excluyentes; el view model apaga uno
        // cuando se enciende el otro.
        stopWatchingAutoMix = prefs.watchAutoMix { autoMixManager?.setEnabled(it) }

        // Crossfade real: un segundo ExoPlayer precarga la pista siguiente y la
        // suena superpuesta a la actual con fundido equitativo y los filtros de
        // AutoMix (A cierra agudos, B abre medios). Al terminar, la cola salta a
        // B en la posición exacta que ya venía sonando. Solo corre cuando
        // AutoMix está apagado.
        crossfadeJob = CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
            val fadeInMs = 600L
            val prepareLeadMs = 4_000L
            var fading = false
            var fadeInPending = false
            var fadeInAtMs = 0L
            var preparedIndex = -1
            var mixing = false
            var mixFromIndex = -1

            fun resetTone() {
                crossfadeToneOutgoing?.resetParams()
                crossfadeToneIncoming?.resetParams()
            }

            fun stopMix(restoreVolume: Boolean) {
                crossfadePlayer?.let { second ->
                    runCatching { second.stop() }
                    runCatching { second.clearMediaItems() }
                    second.volume = 0f
                    second.playWhenReady = false
                }
                resetTone()
                mixing = false
                mixFromIndex = -1
                preparedIndex = -1
                if (restoreVolume) player.volume = 1f
            }

            fun secondaryPlayer(): ExoPlayer? {
                crossfadePlayer?.let { return it }
                val factory = crossfadeSourceFactory ?: return null
                val spatial = SpatialAudioProcessor().apply { enabled = prefs.spatialAudio }
                val tone = CrossfadeToneProcessor()
                crossfadeToneIncoming = tone
                val selector = DefaultTrackSelector(this@PlaybackService).also {
                    VideoTrackPolicy.applyTo(this@PlaybackService, it)
                }
                val second = ExoPlayer.Builder(
                    this@PlaybackService,
                    LioraSpatialRenderersFactory(
                        this@PlaybackService,
                        spatial,
                        listOf(tone),
                    ),
                )
                    .setMediaSourceFactory(factory)
                    .setTrackSelector(selector)
                    .build()
                second.volume = 0f
                second.playWhenReady = false
                second.skipSilenceEnabled = prefs.skipSilence
                crossfadePlayer = second
                return second
            }

            while (true) {
                delay(40L)
                val now = SystemClock.elapsedRealtime()

                // Con el temporizador de sueño activo el volumen lo manda él.
                if (sleepTimerDeadlineElapsedMs > 0L) {
                    if (mixing) stopMix(false)
                    fading = false
                    fadeInPending = false
                    fadeInAtMs = 0L
                    continue
                }

                // Espera a que la pista nueva realmente empiece a sonar.
                if (fadeInPending) {
                    if (!player.playWhenReady) {
                        // El usuario pausó: no dejamos el volumen a cero.
                        player.volume = 1f
                        fadeInPending = false
                        fading = false
                        continue
                    }
                    if (!player.isPlaying) continue
                    fadeInAtMs = now
                    fadeInPending = false
                }

                // Subida de volumen después de cambiar de pista.
                if (fadeInAtMs > 0L) {
                    if (!player.playWhenReady) {
                        player.volume = 1f
                        fadeInAtMs = 0L
                        fading = false
                        continue
                    }
                    val elapsed = now - fadeInAtMs
                    if (elapsed < fadeInMs) {
                        player.volume = (elapsed.toFloat() / fadeInMs).coerceIn(0f, 1f)
                        continue
                    }
                    player.volume = 1f
                    fadeInAtMs = 0L
                    fading = false
                }

                val secs = prefs.crossfadeSeconds
                if (secs <= 0 || prefs.autoMix) {
                    if (mixing) stopMix(true)
                    if (fading) {
                        player.volume = 1f
                        fading = false
                    }
                    continue
                }
                if (!player.isPlaying || !player.hasNextMediaItem()) {
                    if (mixing) stopMix(true)
                    if (fading) {
                        player.volume = 1f
                        fading = false
                    }
                    continue
                }
                if (!player.playWhenReady) {
                    if (mixing) stopMix(true)
                    continue
                }

                val duration = player.duration
                val position = player.currentPosition
                if (duration == C.TIME_UNSET || duration <= 0L || position == C.TIME_UNSET) {
                    continue
                }
                val transitionMs = secs * 1_000L
                val remaining = duration - position
                val nextIndex = player.nextMediaItemIndex

                // Un salto manual cambió de vecino: abandonar la mezcla en curso.
                if (mixing && (nextIndex != preparedIndex || player.currentMediaItemIndex != mixFromIndex)) {
                    stopMix(true)
                    continue
                }

                if (!mixing && remaining <= transitionMs + prepareLeadMs && remaining > 140L) {
                    // Precarga de B. Sin vídeo: durante el cruce solo importa el audio.
                    if (preparedIndex != nextIndex) {
                        val second = secondaryPlayer()
                        if (second != null) {
                            val baseItem = player.getMediaItemAt(nextIndex)
                            val item = baseItem.localConfiguration?.uri?.let { raw ->
                                baseItem.buildUpon()
                                    .setUri(
                                        raw.buildUpon()
                                            .appendQueryParameter("crossfadeAudio", "1")
                                            .build(),
                                    )
                                    .build()
                            } ?: baseItem
                            runCatching {
                                second.setMediaItem(item)
                                second.prepare()
                            }
                            second.volume = 0f
                            second.playWhenReady = false
                            resetTone()
                            preparedIndex = nextIndex
                        }
                    }
                    if (preparedIndex == nextIndex && remaining <= transitionMs) {
                        val second = crossfadePlayer
                        if (second != null && second.playerError == null) {
                            mixing = true
                            mixFromIndex = player.currentMediaItemIndex
                            second.volume = 0f
                            second.playWhenReady = true
                            android.util.Log.i(
                                "LioraCrossfade",
                                "Cruce real ${transitionMs}ms inicio=$mixFromIndex siguiente=$preparedIndex",
                            )
                        } else if (second != null) {
                            preparedIndex = -1
                        }
                    }
                }

                if (mixing) {
                    val second = crossfadePlayer
                    if (second == null) {
                        stopMix(true)
                        continue
                    }
                    val progress =
                        ((transitionMs - remaining).toFloat() / transitionMs).coerceIn(0f, 1f)
                    // Curva equitativa: suma de potencias constante durante el cruce.
                    player.volume = cos(progress * (Math.PI / 2)).toFloat().coerceIn(0f, 1f)
                    second.volume = sin(progress * (Math.PI / 2)).toFloat().coerceIn(0f, 1f)

                    // Efectos AutoMix: A cierra agudos mientras B abre medios y
                    // retira su paso-alto inicial.
                    crossfadeToneOutgoing?.apply {
                        highPassHz = 20.0
                        highPassWet = 0.0
                        lowPassHz = (18_000.0 - 16_200.0 * progress).coerceAtLeast(1_200.0)
                        lowPassWet = progress.toDouble()
                    }
                    crossfadeToneIncoming?.apply {
                        highPassHz = (500.0 - 480.0 * progress).coerceAtLeast(20.0)
                        highPassWet = (1.0 - progress).coerceAtLeast(0.0)
                        lowPassHz = 1_600.0 + 16_400.0 * progress
                        lowPassWet = (1.0 - progress).coerceAtLeast(0.0)
                    }

                    if (remaining <= 160L || progress >= 0.995f) {
                        // Handoff: la pista entrante ya sonó el tramo del cruce; la
                        // cola principal continúa desde esa misma posición real.
                        val handoffIndex = preparedIndex
                        val bPosition = second.currentPosition.coerceAtLeast(0L)
                        stopMix(false)
                        player.volume = 1f
                        if (handoffIndex >= 0) {
                            player.seekTo(handoffIndex, bPosition)
                            android.util.Log.i(
                                "LioraCrossfade",
                                "Handoff a índice $handoffIndex en ${bPosition}ms",
                            )
                        }
                    }
                    continue
                }

                if (fading) {
                    player.volume = 1f
                    fading = false
                }
            }
        }

        // El estado de Me gusta lo publica LioraApp desde la pista activa. La
        // notificación actualiza el mismo botón sin reconstruir el servicio.
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    ACTION_UPDATE_NOTIFICATION_LIKE_STATE -> {
                        notificationLiked = intent.getBooleanExtra(EXTRA_NOTIFICATION_LIKED, false)
                        notificationLikeEnabled = intent.getBooleanExtra(EXTRA_NOTIFICATION_LIKE_ENABLED, false)
                        mediaSession?.setMediaButtonPreferences(mediaButtons(player.shuffleModeEnabled))
                    }
                    ACTION_START_SLEEP_TIMER -> startSleepTimer(
                        intent.getLongExtra(EXTRA_SLEEP_TIMER_DURATION_MS, 0L),
                    )
                    ACTION_CANCEL_SLEEP_TIMER -> cancelSleepTimer()
                }
            }
        }
        likeStateReceiver = receiver
        val receiverFilter = IntentFilter().apply {
            addAction(ACTION_UPDATE_NOTIFICATION_LIKE_STATE)
            addAction(ACTION_START_SLEEP_TIMER)
            addAction(ACTION_CANCEL_SLEEP_TIMER)
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            receiverFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // Shuffle refleja siempre el estado real de ExoPlayer, tanto si se
        // cambia desde la notificación como desde los controles de Liora.
        player.addListener(object : Player.Listener {
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                mediaSession?.setMediaButtonPreferences(mediaButtons(shuffleModeEnabled))
            }

            override fun onTracksChanged(tracks: Tracks) {
                _currentAudioQuality.value = AudioFormatDetector.fromTracks(tracks)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    _currentAudioQuality.value = AudioFormatDetector.fromTracks(player.currentTracks)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (mediaItem == null) {
                    _currentAudioQuality.value = null
                }
            }
        })
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = playbackPlayer
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    private fun startSleepTimer(durationMs: Long) {
        val player = playbackPlayer
        if (player == null || player.currentMediaItem == null || durationMs <= 0L) {
            publishSleepTimerRemaining(0L)
            return
        }

        // Si ya había un temporizador, recupera primero el volumen original
        // para que reiniciarlo no empiece desde un fundido parcial.
        sleepTimerHandler.removeCallbacks(sleepTimerTicker)
        if (sleepTimerDeadlineElapsedMs > 0L) {
            player.volume = sleepTimerBaseVolume
        } else {
            sleepTimerBaseVolume = player.volume
        }

        val boundedDuration = durationMs.coerceIn(60_000L, 8 * 60 * 60_000L)
        sleepTimerDeadlineElapsedMs = SystemClock.elapsedRealtime() + boundedDuration
        lastSleepTimerPublishElapsedMs = 0L
        player.volume = sleepTimerBaseVolume
        publishSleepTimerRemaining(boundedDuration)
        sleepTimerHandler.post(sleepTimerTicker)
    }

    private fun cancelSleepTimer() {
        val wasActive = sleepTimerDeadlineElapsedMs > 0L
        sleepTimerHandler.removeCallbacks(sleepTimerTicker)
        sleepTimerDeadlineElapsedMs = 0L
        lastSleepTimerPublishElapsedMs = 0L
        if (wasActive) playbackPlayer?.volume = sleepTimerBaseVolume
        publishSleepTimerRemaining(0L)
    }

    private fun publishSleepTimerRemaining(remainingMs: Long) {
        sendBroadcast(
            Intent(ACTION_SLEEP_TIMER_UPDATE)
                .setPackage(packageName)
                .putExtra(EXTRA_SLEEP_TIMER_REMAINING_MS, remainingMs.coerceAtLeast(0L)),
        )
    }

    private fun mediaButtons(shuffleEnabled: Boolean): List<CommandButton> = listOf(
        createShuffleButton(shuffleEnabled),
        createLikeButton(notificationLiked, notificationLikeEnabled),
    )

    private fun createShuffleButton(shuffleEnabled: Boolean): CommandButton {
        val iconRes = if (shuffleEnabled) {
            LioraIcons.Res.CupertinoShuffle
        } else {
            LioraIcons.Res.CupertinoShuffleInactive
        }
        return CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName("Shuffle")
            .setCustomIconResId(iconRes)
            .setPlayerCommand(Player.COMMAND_SET_SHUFFLE_MODE)
            // Primer control, antes de Anterior.
            .setSlots(CommandButton.SLOT_BACK_SECONDARY)
            .build()
    }

    private fun createLikeButton(liked: Boolean, enabled: Boolean): CommandButton {
        val iconRes = if (liked) {
            LioraIcons.Res.NotificationHeartFilled
        } else {
            LioraIcons.Res.NotificationHeartOutline
        }
        return CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(if (liked) "Quitar Me gusta" else "Me gusta")
            .setCustomIconResId(iconRes)
            .setSessionCommand(likeSessionCommand)
            // Va después de Siguiente: Shuffle, Anterior, Pausa, Siguiente, Me gusta.
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY)
            .setEnabled(enabled)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        cancelSleepTimer()
        crossfadeJob?.cancel()
        crossfadeJob = null
        stopWatchingAutoMix?.invoke()
        stopWatchingAutoMix = null
        autoMixManager?.close()
        autoMixManager = null
        crossfadePlayer?.let { second ->
            runCatching { second.release() }
            crossfadePlayer = null
        }
        crossfadeSourceFactory = null
        crossfadeToneOutgoing = null
        crossfadeToneIncoming = null
        playbackPlayer = null
        stopWatchingSpatialAudio?.invoke()
        stopWatchingSpatialAudio = null
        stopWatchingVideoNetwork?.invoke()
        stopWatchingVideoNetwork = null

        likeStateReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
            likeStateReceiver = null
        }
        stopWatchingSkipSilence?.invoke()
        stopWatchingSkipSilence = null
        stopWatchingPauseOnZeroVolume?.invoke()
        stopWatchingPauseOnZeroVolume = null
        volumeObserver?.let { observer ->
            runCatching { contentResolver.unregisterContentObserver(observer) }
            volumeObserver = null
        }
        volumeReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
            volumeReceiver = null
        }
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        private val _currentAudioQuality = MutableStateFlow<AudioStreamQualityInfo?>(null)
        val currentAudioQuality: StateFlow<AudioStreamQualityInfo?> = _currentAudioQuality.asStateFlow()

        const val RESOLVE_SCHEME = "liora"
        const val RESOLVE_HOST = "resolve"

        fun buildResolveUri(providerId: String, trackId: String): Uri =
            Uri.Builder()
                .scheme(RESOLVE_SCHEME)
                .authority(RESOLVE_HOST)
                .appendPath(providerId)
                .appendPath(trackId)
                .build()

        const val ACTION_NOTIFICATION_LIKE = "com.liora.android.action.NOTIFICATION_LIKE"
        const val ACTION_UPDATE_NOTIFICATION_LIKE_STATE =
            "com.liora.android.action.UPDATE_NOTIFICATION_LIKE_STATE"
        const val EXTRA_NOTIFICATION_LIKED = "notification_liked"
        const val EXTRA_NOTIFICATION_LIKE_ENABLED = "notification_like_enabled"
        const val ACTION_START_SLEEP_TIMER = "com.liora.android.action.START_SLEEP_TIMER"
        const val ACTION_CANCEL_SLEEP_TIMER = "com.liora.android.action.CANCEL_SLEEP_TIMER"
        const val ACTION_SLEEP_TIMER_UPDATE = "com.liora.android.action.SLEEP_TIMER_UPDATE"
        const val EXTRA_SLEEP_TIMER_DURATION_MS = "sleep_timer_duration_ms"
        const val EXTRA_SLEEP_TIMER_REMAINING_MS = "sleep_timer_remaining_ms"
        const val ACTION_VIDEO_STREAM_UNAVAILABLE =
            "com.liora.android.action.VIDEO_STREAM_UNAVAILABLE"

        /** Indica si el fallo de reproduccion proviene de un video no disponible. */
        fun isVideoUnavailableError(error: Throwable?): Boolean {
            var current = error
            while (current != null) {
                if (current is VideoUnavailableException) return true
                current = current.cause
            }
            return false
        }
    }
}

private class VideoUnavailableException(message: String) : IOException(message)

/** El contenedor real del vídeo guardado (MP4/AVC o WebM/VP9). */
private fun localVideoMimeType(file: File): String = runCatching {
    file.inputStream().use { input ->
        val head = ByteArray(4)
        if (input.read(head) == 4 &&
            head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() &&
            head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte()
        ) {
            MimeTypes.VIDEO_WEBM
        } else {
            MimeTypes.VIDEO_MP4
        }
    }
}.getOrDefault(MimeTypes.VIDEO_MP4)

@OptIn(UnstableApi::class)
private class YouTubeVideoMediaSource(
    private val item: MediaItem,
    private val trackId: String,
    private val maxHeight: Int?,
    private val app: LioraApplication,
    private val delegateFactory: MediaSource.Factory,
) : CompositeMediaSource<Void>() {

    private var childSource: MediaSource? = null
    private var fatalError: IOException? = null
    private var resolveJob: Job? = null

    @Volatile
    private var isReleased = false

    override fun getMediaItem(): MediaItem = item

    override fun prepareSourceInternal(mediaTransferListener: TransferListener?) {
        super.prepareSourceInternal(mediaTransferListener)
        isReleased = false
        fatalError = null
        val callbackHandler = Handler(Looper.myLooper() ?: Looper.getMainLooper())
        resolveJob = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val storedVideo = app.videoStore.existingForPlayback(trackId)
                val streams = app.extensions.providers.youtubePlaybackStreams(
                    trackId = trackId,
                    // Si el vídeo ya está en el teléfono, solo hace falta el
                    // audio: ese enlace sí caduca y se resuelve cada vez.
                    preferVideo = storedVideo == null,
                    maxVideoHeight = maxHeight,
                ) ?: throw IOException("Sin streams para ytmusic:$trackId")

                if (streams.audio.isExpired()) {
                    throw IOException("Fuente de audio caducada para ytmusic:$trackId")
                }
                android.util.Log.i(
                    "LioraExt",
                    "VideoMode: streams audio=${streams.audio != null} " +
                            "video=${streams.video != null} hls=${streams.isVideoHls} " +
                            "videoExpired=${streams.video?.isExpired()} local=${storedVideo != null} " +
                            "musicVideoType=${streams.musicVideoType ?: "desconocido"}",
                )
                if (MusicVideoTypes.isStaticArtTrack(streams.musicVideoType)) {
                    storedVideo?.let { app.videoStore.delete(trackId) }
                    throw VideoUnavailableException(
                        "La pista $trackId es una carátula estática (ATV), no un videoclip",
                    )
                }

                val builtChild = if (storedVideo != null) {
                    // El vídeo vive con la pista: se abre desde el teléfono y
                    // solo se resuelve el audio, que se mezcla encima.
                    val audioResolved = app.extensions.audio.resolve(streams.audio)
                        ?: throw IOException("No se pudo resolver el audio para ytmusic:$trackId")
                    if (audioResolved.headers.isNotEmpty()) {
                        ProviderSourceRegistry.register(audioResolved.url, audioResolved.headers)
                    }
                    val localVideoItem = item.buildUpon()
                        .setUri(Uri.fromFile(storedVideo))
                        .setMimeType(localVideoMimeType(storedVideo))
                        .build()
                    val audioItem = MediaItem.Builder()
                        .setUri(Uri.parse(audioResolved.url))
                        .setMimeType(audioResolved.mimeType)
                        .build()
                    MergingMediaSource(
                        /* adjustPeriodTimeOffsets = */ true,
                        /* clipDurations = */ false,
                        delegateFactory.createMediaSource(audioItem),
                        delegateFactory.createMediaSource(localVideoItem),
                    )
                } else {
                    val videoSourceData = (streams.video ?: throw VideoUnavailableException("Sin stream de vídeo para $trackId"))
    .also { if (it.isExpired()) throw IOException("El enlace del vídeo caducó para $trackId") }

                    if (streams.isVideoHls) {
                        val videoResolved = app.extensions.audio.resolve(videoSourceData)
                            ?: throw IOException(
                                "No se pudo resolver el vídeo HLS para $trackId",
                            )
                        if (videoResolved.headers.isNotEmpty()) {
                            ProviderSourceRegistry.register(videoResolved.url, videoResolved.headers)
                        }
                        val hlsItem = item.buildUpon()
                            .setUri(Uri.parse(videoResolved.url))
                            .setMimeType(MimeTypes.APPLICATION_M3U8)
                            .build()
                        delegateFactory.createMediaSource(hlsItem)
                    } else {
                        val videoResolved = app.extensions.audio.resolve(videoSourceData)
                            ?: throw IOException(
                                "No se pudo resolver el vídeo para $trackId",
                            )
                        val audioResolved = app.extensions.audio.resolve(streams.audio)
                            ?: throw IOException("No se pudo resolver el audio para ytmusic:$trackId")
                        if (videoResolved.headers.isNotEmpty()) {
                            ProviderSourceRegistry.register(videoResolved.url, videoResolved.headers)
                        }
                        if (audioResolved.headers.isNotEmpty()) {
                            ProviderSourceRegistry.register(audioResolved.url, audioResolved.headers)
                        }
                        // Se guarda el archivo completo mientras suena, para la
                        // próxima vez. Solo el vídeo progresivo: un HLS son
                        // segmentos que no forman un MP4.
                        app.videoStore.saveInBackground(
                            trackId = trackId,
                            url = videoResolved.url,
                            headers = videoResolved.headers.ifEmpty {
                                ProviderSourceRegistry.headersFor(videoResolved.url).orEmpty()
                            },
                            musicVideoType = streams.musicVideoType,
                        )
                        val videoItem = item.buildUpon()
                            .setUri(Uri.parse(videoResolved.url))
                            .setMimeType(videoResolved.mimeType)
                            .build()
                        val audioItem = MediaItem.Builder()
                            .setUri(Uri.parse(audioResolved.url))
                            .setMimeType(audioResolved.mimeType)
                            .build()
                        MergingMediaSource(
                            /* adjustPeriodTimeOffsets = */ true,
                            /* clipDurations = */ false,
                            delegateFactory.createMediaSource(audioItem),
                            delegateFactory.createMediaSource(videoItem),
                        )
                    }
                }

                callbackHandler.post {
                    if (!isReleased) {
                        childSource = builtChild
                        prepareChildSource(null, builtChild)
                    }
                }
            } catch (_: CancellationException) {
                // Fuente liberada antes de terminar la resolución.
            } catch (error: VideoUnavailableException) {
                callbackHandler.post {
                    if (!isReleased) {
                        // Esta pista se queda en audio, pero la intención
                        // global sigue viva para el resto de la cola.
                        VideoPlaybackIntent.suppress(trackId)
                        runCatching {
                            app.sendBroadcast(
                                Intent(PlaybackService.ACTION_VIDEO_STREAM_UNAVAILABLE)
                                    .setPackage(app.packageName)
                                    .putExtra("track_id", trackId),
                            )
                        }
                        fatalError = error
                    }
                }
            } catch (error: Throwable) {
                val ioError = error as? IOException
                    ?: IOException(error.message ?: "Error al resolver vídeo", error)
                callbackHandler.post {
                    if (!isReleased) {
                        fatalError = ioError
                    }
                }
            }
        }
    }

    override fun maybeThrowSourceInfoRefreshError() {
        fatalError?.let { throw it }
        super.maybeThrowSourceInfoRefreshError()
    }

    override fun onChildSourceInfoRefreshed(
        childSourceId: Void?,
        mediaSource: MediaSource,
        newTimeline: Timeline,
    ) {
        refreshSourceInfo(newTimeline)
    }

    override fun createPeriod(
        id: MediaSource.MediaPeriodId,
        allocator: Allocator,
        startPositionUs: Long,
    ): MediaPeriod {
        val child = checkNotNull(childSource) { "createPeriod llamado antes de preparar childSource" }
        return child.createPeriod(id, allocator, startPositionUs)
    }

    override fun releasePeriod(mediaPeriod: MediaPeriod) {
        childSource?.releasePeriod(mediaPeriod)
    }

    override fun releaseSourceInternal() {
        isReleased = true
        resolveJob?.cancel()
        resolveJob = null
        childSource = null
        fatalError = null
        super.releaseSourceInternal()
    }
}