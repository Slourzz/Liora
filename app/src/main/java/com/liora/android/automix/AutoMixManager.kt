package com.liora.android.automix

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.liora.android.automix.analysis.AutoMixAnalyzer
import com.liora.android.automix.automix.AutoMixDecision
import com.liora.android.automix.automix.AutoMixPlan
import com.liora.android.automix.automix.AutoMixPlanner
import com.liora.android.automix.player.AutoMixPlaybackSession
import com.liora.android.data.prefs.LioraPrefs
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking

/**
 * Orquesta AutoMix sobre el único ExoPlayer de Liora.
 *
 * No reemplaza la cola ni la sesión: cuando una pareja local A → B se acerca
 * al final, analiza A/B en segundo plano, prepara el motor PCM mientras A
 * sigue sonando, cambia el reloj al motor en el cue y deja a ExoPlayer en la
 * posición exacta de B que el motor ya consumió. Así el cruce no depende de
 * dos reproductores ni de temporizadores de volumen.
 */
class AutoMixManager(
    private val context: Context,
    private val player: Player,
    private val prefs: LioraPrefs,
) : AutoCloseable {
    private data class TrackRef(
        val mediaId: String,
        val uri: Uri,
        val durationUs: Long,
    )

    private data class Prepared(
        val key: String,
        val from: TrackRef,
        val to: TrackRef,
        val plan: AutoMixPlan,
        val session: AutoMixPlaybackSession,
        val triggerPositionMs: Long,
        val continuationMs: Long,
        @Volatile var ready: Boolean = false,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LioraAutoMix-worker").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(false)

    @Volatile
    private var enabled = prefs.autoMix

    private var preparingKey: String? = null
    private var prepared: Prepared? = null
    private var consumingKey: String? = null
    private var mixing = false
    private var handoffTargetId: String? = null
    private var mixingSession: AutoMixPlaybackSession? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mixing) {
                // El propio handoff mueve la cola a B; cualquier otro cambio
                // durante el mix es del usuario y debe cortar el motor.
                if (mediaItem?.mediaId != handoffTargetId) {
                    mixingSession?.interrupt()
                }
                return
            }
            cancelPrepared()
            consumingKey = null
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && !mixing) cancelPrepared()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (
                !mixing &&
                (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE)
            ) {
                cancelPrepared()
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (closed.get()) return
            runCatching { tick() }
                .onFailure { Log.w(TAG, "AutoMix tick", it) }
            if (!closed.get()) mainHandler.postDelayed(this, TICK_MS)
        }
    }

    fun start() {
        player.addListener(listener)
        mainHandler.post(ticker)
    }

    fun setEnabled(value: Boolean) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { setEnabled(value) }
            return
        }
        if (enabled == value) return
        enabled = value
        if (!value) {
            cancelPrepared()
            mixingSession?.interrupt()
        }
    }

    private fun tick() {
        if (!enabled || mixing || closed.get()) return
        if (!player.isPlaying) return
        val from = currentTrack() ?: return
        val to = nextTrack() ?: return
        if (from.mediaId == to.mediaId) return
        if (from.durationUs < MIN_TRACK_US || to.durationUs in 1 until MIN_TRACK_US) return

        val key = keyOf(from, to)
        if (consumingKey == key) return

        val remainingMs = (from.durationUs - player.currentPosition * 1_000L) / 1_000L
        if (remainingMs < MIN_PLAN_REMAINING_MS) {
            cancelPrepared()
            return
        }

        val pending = prepared
        if (pending != null && pending.key != key) cancelPrepared()
        if (preparingKey != null && preparingKey != key) cancelPrepared()

        val active = prepared
        if (active == null) {
            if (preparingKey == key) return
            if (remainingMs > PLAN_LEAD_MS) return
            schedulePlan(from, to, key)
            return
        }
        if (!active.ready) return

        val position = player.currentPosition
        if (position + TRIGGER_TOLERANCE_MS < active.triggerPositionMs) return
        // Si el análisis llegó demasiado tarde, no se rebobina A: se deja la
        // reproducción normal y AutoMix lo intentará en la siguiente pareja.
        if (position > active.triggerPositionMs + TRIGGER_LATE_MS) {
            cancelPrepared()
            return
        }
        startMix(active)
    }

    private fun schedulePlan(from: TrackRef, to: TrackRef, key: String) {
        preparingKey = key
        worker.execute {
            val decision = runCatching {
                runBlocking {
                    val analysisA = AutoMixAnalyzer.analyze(
                        context,
                        from.mediaId,
                        from.uri,
                        from.durationUs,
                        fromEnd = true,
                    )
                    val analysisB = AutoMixAnalyzer.analyze(
                        context,
                        to.mediaId,
                        to.uri,
                        to.durationUs,
                        fromEnd = false,
                    )
                    AutoMixPlanner().plan(
                        analysisA,
                        analysisB,
                        revisionOf(from),
                        revisionOf(to),
                        "liora",
                    )
                }
            }.getOrNull()

            mainHandler.post {
                if (closed.get() || preparingKey != key) return@post
                preparingKey = null
                if (decision !is AutoMixDecision.Ready) return@post
                if (!enabled || mixing || !player.isPlaying) return@post
                if (currentTrack()?.mediaId != from.mediaId) return@post
                if (nextTrack()?.mediaId != to.mediaId) return@post
                createPrepared(from, to, key, decision.plan)
            }
        }
    }

    private fun createPrepared(
        from: TrackRef,
        to: TrackRef,
        key: String,
        plan: AutoMixPlan,
    ) {
        val session = runCatching {
            AutoMixPlaybackSession(context, player, from.uri, to.uri, plan.preview)
        }.getOrElse {
            Log.w(TAG, "No se pudo crear la sesión AutoMix", it)
            return
        }
        val timeline = plan.preview.timeline
        val triggerMs = plan.preview.a.cueFrame * 1_000L / timeline.sampleRate
        val continuationMs = (
            plan.preview.b.cueFrame + timeline.bFrames
            ) * 1_000L / timeline.sampleRate
        val item = Prepared(
            key = key,
            from = from,
            to = to,
            plan = plan,
            session = session,
            triggerPositionMs = triggerMs,
            continuationMs = continuationMs,
        )
        prepared = item
        worker.execute {
            val ready = runCatching { session.awaitPrepared() }.getOrDefault(false)
            mainHandler.post {
                if (closed.get() || prepared !== item) {
                    if (prepared !== item) session.close()
                    return@post
                }
                item.ready = ready
                if (!ready) {
                    Log.w(TAG, "AutoMix no pudo precargar: ${session.engine.error}")
                    cancelPrepared()
                }
            }
        }
    }

    private fun startMix(item: Prepared) {
        if (mixing) return
        val nextIndex = player.nextMediaItemIndex
        if (
            nextIndex == C.INDEX_UNSET ||
            player.getMediaItemAt(nextIndex).mediaId != item.to.mediaId
        ) {
            cancelPrepared()
            return
        }
        mixing = true
        handoffTargetId = item.to.mediaId
        consumingKey = item.key
        prepared = null
        preparingKey = null
        mixingSession = item.session
        runCatching { item.session.startPlayback() }.onFailure {
            Log.w(TAG, "AutoMix no pudo tomar el foco", it)
            mixing = false
            handoffTargetId = null
            mixingSession = null
            item.session.close()
            if (!closed.get()) player.play()
            return
        }
        // Media3 queda en la posición ya consumida de B, en pausa, mientras
        // el motor termina el cruce. Al acabar solo hay que dar play.
        runCatching {
            player.seekTo(nextIndex, item.continuationMs)
            player.prepare()
        }
        worker.execute {
            item.session.awaitCompletion()
            mainHandler.post { finishMix(item) }
        }
    }

    private fun finishMix(item: Prepared) {
        if (closed.get()) {
            item.session.close()
            return
        }
        val completed = item.session.engine.error == null && !item.session.interrupted
        item.session.close()
        if (mixingSession === item.session) mixingSession = null
        if (prepared === item) prepared = null
        mixing = false
        handoffTargetId = null
        if (!completed) {
            Log.w(TAG, "AutoMix terminó con error: ${item.session.engine.error}")
        }
        // El player ya está en B (o donde el usuario lo haya movido). Si el
        // handoff no llegó a moverlo, se busca B antes de reanudar.
        if (player.currentMediaItem?.mediaId != item.to.mediaId) {
            val nextIndex = player.nextMediaItemIndex
            if (
                nextIndex != C.INDEX_UNSET &&
                player.getMediaItemAt(nextIndex).mediaId == item.to.mediaId
            ) {
                runCatching { player.seekTo(nextIndex, item.continuationMs) }
            }
        }
        if (player.playWhenReady || completed) player.play()
    }

    private fun cancelPrepared() {
        preparingKey = null
        val item = prepared ?: return
        prepared = null
        item.session.close()
    }

    private fun currentTrack(): TrackRef? {
        val item = player.currentMediaItem ?: return null
        val uri = item.localConfiguration?.uri ?: return null
        if (!isLocal(uri)) return null
        val duration = player.duration
        if (duration <= 0L) return null
        return TrackRef(item.mediaId, uri, duration * 1_000L)
    }

    private fun nextTrack(): TrackRef? {
        if (!player.hasNextMediaItem()) return null
        val index = player.nextMediaItemIndex
        if (index == C.INDEX_UNSET) return null
        val item = player.getMediaItemAt(index)
        val uri = item.localConfiguration?.uri ?: return null
        if (!isLocal(uri)) return null
        val durationMs = item.mediaMetadata.durationMs ?: 0L
        return TrackRef(item.mediaId, uri, durationMs * 1_000L)
    }

    private fun isLocal(uri: Uri): Boolean = uri.scheme == "content" || uri.scheme == "file"

    private fun keyOf(from: TrackRef, to: TrackRef): String =
        "${from.mediaId}@${from.uri}→${to.mediaId}@${to.uri}"

    private fun revisionOf(track: TrackRef): String =
        "${track.mediaId}:${track.uri}:${track.durationUs}"

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        mainHandler.removeCallbacksAndMessages(null)
        player.removeListener(listener)
        cancelPrepared()
        mixingSession?.let {
            it.interrupt()
            it.close()
        }
        mixingSession = null
        mixing = false
        worker.shutdownNow()
    }

    private companion object {
        const val TAG = "LioraAutoMix"
        const val TICK_MS = 100L
        const val PLAN_LEAD_MS = 16_000L
        const val MIN_PLAN_REMAINING_MS = 8_000L
        const val TRIGGER_TOLERANCE_MS = 50L
        const val TRIGGER_LATE_MS = 750L
        const val MIN_TRACK_US = 13_000_000L
    }
}
