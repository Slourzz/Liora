package com.liora.android.automix.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.liora.android.automix.editor.TransitionPreview
import com.liora.android.automix.engine.MixAudioEngine

/**
 * Posee el foco de audio solo durante una transición real A → B. El player
 * normal de Media3 sigue siendo el único dueño de la cola y de la sesión; el
 * llamador lo reanuda en la posición exacta de B que consumió este motor.
 */
class AutoMixPlaybackSession(
    private val context: Context,
    private val player: Player,
    uriA: android.net.Uri,
    uriB: android.net.Uri,
    preview: TransitionPreview,
) : AutoCloseable {
    val engine = MixAudioEngine(
        context = context,
        uriA = uriA,
        uriB = uriB,
        timeline = preview.timeline,
        dspPlan = preview.dsp,
        sourceA = preview.a,
        sourceB = preview.b,
    )

    private val manager = context.getSystemService(AudioManager::class.java)
    private var focusGranted = false
    private var registered = false
    private var closed = false
    private var playbackStarted = false

    @Volatile
    var interrupted = false
        private set

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ change ->
            if (!closed) {
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS -> interrupt()
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
                    AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                        engine.setFocusPaused(true)
                    AudioManager.AUDIOFOCUS_GAIN -> engine.setFocusPaused(false)
                }
            }
        }, Handler(Looper.getMainLooper()))
        .build()

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) interrupt()
        }
    }

    init {
        check(Looper.myLooper() == Looper.getMainLooper())
        try {
            engine.prepare()
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    fun awaitPrepared(): Boolean = engine.awaitPrepared()

    /** Pide foco después de que el PCM está caliente y cambia de reloj. */
    fun startPlayback() {
        check(Looper.myLooper() == Looper.getMainLooper())
        check(!closed && !playbackStarted && engine.prepared)
        focusGranted = manager.requestAudioFocus(focusRequest) ==
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        check(focusGranted) { "Otra aplicación está usando el audio" }
        player.pause()
        ContextCompat.registerReceiver(
            context,
            noisy,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
        engine.playPrepared()
        playbackStarted = true
    }

    /** Espera el drenaje real del motor, no un temporizador de UI. */
    fun awaitCompletion() = engine.awaitCompletion()

    fun interrupt() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        interrupted = true
        engine.close()
    }

    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        closed = true
        engine.close()
        if (registered) {
            runCatching { context.unregisterReceiver(noisy) }
            registered = false
        }
        if (focusGranted) {
            runCatching { manager.abandonAudioFocusRequest(focusRequest) }
            focusGranted = false
        }
    }
}
