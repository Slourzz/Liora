package com.liora.android.automix.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import com.liora.android.automix.editor.TransitionPreview
import com.liora.android.automix.engine.MixAudioEngine

class AutoMixPlaybackSession(
    private val context: Context,
    private val player: Player,
    uriA: android.net.Uri,
    uriB: android.net.Uri,
    mediaIdA: String = uriA.toString(),
    mediaIdB: String = uriB.toString(),
    preview: TransitionPreview,
    spatialEnabled: () -> Boolean = { false },
    onEndingSoon: (() -> Unit)? = null,
) : AutoCloseable {
    val engine = MixAudioEngine(
        context = context,
        uriA = uriA,
        uriB = uriB,
        mediaIdA = mediaIdA,
        mediaIdB = mediaIdB,
        timeline = preview.timeline,
        dspPlan = preview.dsp,
        sourceA = preview.a,
        sourceB = preview.b,
        audioSessionId = AudioManager.AUDIO_SESSION_ID_GENERATE,
        spatialEnabled = spatialEnabled,
        onEndingSoon = onEndingSoon,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private var registered = false
    private var closed = false
    private var playbackStarted = false

    @Volatile
    var interrupted = false
        private set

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

    fun startPlayback(triggerPositionMs: Long = 0L) {
        check(Looper.myLooper() == Looper.getMainLooper())
        check(!closed && !playbackStarted && engine.prepared)
        val playerPosMs = player.currentPosition
        val rawSkipMs = (playerPosMs - triggerPositionMs).coerceAtLeast(0L)
        val overlapMs = engine.timeline.transitionFrames * 1_000L / engine.timeline.sampleRate
        val maxAllowedSkipMs = (overlapMs * 0.5f).toLong().coerceAtLeast(250L)
        if (rawSkipMs > maxAllowedSkipMs) {
            android.util.Log.w("LioraAutoMix", "⏭️ [SKIP] Se pasó el disparador por ${rawSkipMs}ms (máx ${maxAllowedSkipMs}ms). Cancelando mix.")
            close()
            return
        }
        val skipMs = rawSkipMs
        android.util.Log.i("LioraAutoMix", "⏱️ [SYNC] trigger=${triggerPositionMs}ms, player=${playerPosMs}ms, skip=${skipMs}ms")
        engine.playPrepared(skipMs)

        // Corte limpio sin superposición: evita que ExoPlayer y PCM toquen A al mismo tiempo
        mainHandler.postDelayed({
            if (closed || interrupted) return@postDelayed
            player.volume = 0f
        }, 10L)

        ContextCompat.registerReceiver(
            context,
            noisy,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        registered = true
        playbackStarted = true
    }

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
        mainHandler.removeCallbacksAndMessages(null)
        engine.close()
        if (registered) {
            runCatching { context.unregisterReceiver(noisy) }
            registered = false
        }
    }
}