package com.liora.android.automix.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.liora.android.automix.editor.TransitionPreview
import com.liora.android.automix.engine.MixAudioEngine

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
        audioSessionId = resolveAudioSessionId(player),
    )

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

    fun startPlayback() {
        check(Looper.myLooper() == Looper.getMainLooper())
        check(!closed && !playbackStarted && engine.prepared)
        engine.playPrepared()
        // Mantener ExoPlayer activo en silencio conserva STATE_PLAYING en MediaSession
        // y evita que Android/OEM desactiven el audio espacial durante la mezcla.
        player.volume = 0f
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
        engine.close()
        if (registered) {
            runCatching { context.unregisterReceiver(noisy) }
            registered = false
        }
    }

    @OptIn(UnstableApi::class)
    private fun resolveAudioSessionId(player: Player): Int {
        var current: Player = player
        while (current is ForwardingPlayer) {
            current = current.wrappedPlayer
        }
        val sessionId = (current as? ExoPlayer)?.audioSessionId
            ?: AudioManager.AUDIO_SESSION_ID_GENERATE
        android.util.Log.i(
            "LioraAutoMix",
            "🔊 AudioSessionId resuelto: $sessionId (${current.javaClass.simpleName})"
        )
        return sessionId
    }
}