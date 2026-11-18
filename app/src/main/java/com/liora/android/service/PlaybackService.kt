package com.liora.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
import com.liora.android.R
import com.liora.android.automix.AutoMixManager
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.extensions.audio.ProviderDataSourceFactory
import com.liora.android.extensions.audio.ProviderSourceRegistry
import com.liora.android.extensions.session.SessionStore
import java.io.IOException
import kotlinx.coroutines.runBlocking

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var notificationLiked = false
    private var notificationLikeEnabled = false
    private var likeStateReceiver: BroadcastReceiver? = null
    private var stopWatchingSpatialAudio: (() -> Unit)? = null
    private var autoMixManager: AutoMixManager? = null
    private var stopWatchingAutoMix: (() -> Unit)? = null
    private var playbackPlayer: ExoPlayer? = null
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
        // cada pista, evitando que las URLs caduquen o que la cola se detenga al
        // cerrar la Activity.
        val resolvingDataSourceFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec: DataSpec ->
            val uri = dataSpec.uri
            if (uri.scheme != RESOLVE_SCHEME || uri.host != RESOLVE_HOST) {
                return@Factory dataSpec
            }
            val segments = uri.pathSegments
            val providerId = segments.getOrNull(0) ?: return@Factory dataSpec
            val trackId = segments.getOrNull(1) ?: return@Factory dataSpec

            // Si la canción se descargó mientras esperaba en la cola, usa el fichero local.
            val localUri = prefs.downloadedTracks().firstOrNull { file ->
                file.keys().any { it == "$providerId:$trackId" || it == trackId }
            }?.playbackUri()
            if (localUri != null) {
                return@Factory dataSpec.withUri(localUri)
            }

            val resolved = runBlocking {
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

        val player = ExoPlayer.Builder(
            this,
            LioraSpatialRenderersFactory(this, spatialProcessor),
        )
            .setMediaSourceFactory(
                DefaultMediaSourceFactory(this)
                    .setDataSourceFactory(resolvingDataSourceFactory),
            )
            .build()
        playbackPlayer = player

        val notificationProvider = DefaultMediaNotificationProvider(this).apply {
            setSmallIcon(R.drawable.ic_notification_liora)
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
        stopWatchingAutoMix = prefs.watchAutoMix { autoMixManager?.setEnabled(it) }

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
            R.drawable.ic_cupertino_shuffle
        } else {
            R.drawable.ic_cupertino_shuffle_inactive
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
            R.drawable.ic_notification_heart_filled
        } else {
            R.drawable.ic_notification_heart_outline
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
        stopWatchingAutoMix?.invoke()
        stopWatchingAutoMix = null
        autoMixManager?.close()
        autoMixManager = null
        playbackPlayer = null
        stopWatchingSpatialAudio?.invoke()
        stopWatchingSpatialAudio = null

        likeStateReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
            likeStateReceiver = null
        }
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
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
    }
}