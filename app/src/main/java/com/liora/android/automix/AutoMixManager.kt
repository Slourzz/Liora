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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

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

    /** Estado público de la mezcla en vuelo (progreso 0-1 y beat actual). */
    data class SmartMixBlend(
        val progress: Float,
        val beat: Int?,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LioraAutoMix-worker").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(false)

    @Volatile
    private var enabled = prefs.autoMix

    private val _isMixing = MutableStateFlow(false)
    val isMixing: StateFlow<Boolean> = _isMixing.asStateFlow()

    /** La mezcla en vuelo: progreso (0-1) y el beat actual, o null entre blends. */
    private val _smartMixBlend = MutableStateFlow<SmartMixBlend?>(null)
    val smartMixBlend: StateFlow<SmartMixBlend?> = _smartMixBlend.asStateFlow()

    /** Duración real del cruce activo en ms para sincronizar el crossfade de la UI. */
    private val _mixDurationMs = MutableStateFlow(DEFAULT_CROSSFADE_SECONDS * 1_000L)
    val mixDurationMs: StateFlow<Long> = _mixDurationMs.asStateFlow()

    private var preparingKey: String? = null
    private var triggerScheduled = false
    private var prepared: Prepared? = null
    private var consumingKey: String? = null
    private var mixing = false
    private var handoffTargetId: String? = null
    private var mixingSession: AutoMixPlaybackSession? = null
    private var closingSession: AutoMixPlaybackSession? = null

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mixing) {
                if (mediaItem?.mediaId != handoffTargetId) {
                    mixingSession?.interrupt()
                }
                return
            }
            cancelPrepared()
            consumingKey = null
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) {
                if (mixing) {
                    mixingSession?.interrupt()
                } else {
                    cancelPrepared()
                }
            }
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
        Log.i(TAG, "🟢 [ESTADO] AutoMixManager iniciado. Habilitado = $enabled")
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
        Log.i(TAG, "⚙️ [ESTADO] AutoMix ${if (value) "ACTIVADO" else "DESACTIVADO"}")
        if (!value) {
            cancelPrepared()
            mixingSession?.interrupt()
        }
    }

    private fun configuredOverlapMs(): Long {
        val seconds = prefs.crossfadeSeconds.takeIf { it > 0 } ?: DEFAULT_CROSSFADE_SECONDS
        return (seconds * 1_000L).coerceIn(MIN_OVERLAP_MS, MAX_OVERLAP_MS)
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
        // Sin plan, con poco tiempo ya no se planifica. Con un plan preparado se
        // conserva: en cruces cortos su disparo cae dentro de esos últimos segundos
        // y antes se cancelaba justo antes de empezar.
        if (remainingMs < MIN_PLAN_REMAINING_MS && prepared == null) {
            cancelPrepared()
            return
        }

        val pending = prepared
        if (pending != null && pending.key != key) cancelPrepared()
        if (preparingKey != null && preparingKey != key) cancelPrepared()

        val targetOverlapMs = configuredOverlapMs()
        val planLeadMs = targetOverlapMs + PLAN_ANALYSIS_BUFFER_MS

        val active = prepared
        if (active == null) {
            if (preparingKey == key) return
            if (remainingMs > planLeadMs) return
            Log.i(
                TAG,
                "🎯 [ANALIZANDO] Faltan ${remainingMs / 1000}s (objetivo ${targetOverlapMs / 1000}s). Par: $key",
            )
            schedulePlan(from, to, key, targetOverlapMs)
            return
        }
        if (!active.ready) return

        val position = player.currentPosition
        val untilTrigger = active.triggerPositionMs - position
        if (untilTrigger > TRIGGER_TOLERANCE_MS) {
            // El tick es de 100 ms y el motor arranca desde el cue exacto: si se
            // disparaba en el tick, A podía repetirse o saltarse hasta ~50 ms.
            // Cuando falta poco se agenda el disparo al milisegundo.
            if (untilTrigger <= TICK_MS * 2 && !triggerScheduled) {
                triggerScheduled = true
                mainHandler.postDelayed({
                    triggerScheduled = false
                    val current = prepared
                    if (
                        current === active && !mixing && !closed.get() &&
                        enabled && player.isPlaying
                    ) {
                        startMix(current)
                    }
                }, untilTrigger)
            }
            return
        }
        if (position > active.triggerPositionMs + TRIGGER_LATE_MS) {
            Log.w(
                TAG,
                "⏰ [TARDÍO] Cancelando mezcla $key por llegar ${position - active.triggerPositionMs}ms tarde",
            )
            cancelPrepared()
            return
        }
        startMix(active)
    }

    private fun schedulePlan(
        from: TrackRef,
        to: TrackRef,
        key: String,
        targetOverlapMs: Long,
    ) {
        preparingKey = key
        worker.execute {
            var failureReason: String? = null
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
                    AutoMixPlanner(
                        smartFadeEnabled = prefs.smartFadeEnabled,
                    ).plan(
                        a = analysisA,
                        b = analysisB,
                        fromRevision = revisionOf(from),
                        toRevision = revisionOf(to),
                        contextKey = "liora",
                        targetOverlapUs = targetOverlapMs * 1_000L,
                    )
                }
            }.onFailure {
                failureReason = it.message ?: it.toString()
                Log.w(TAG, "❌ [ERROR] Excepción durante la planificación de AutoMix para $key", it)
            }.getOrNull()

            mainHandler.post {
                if (closed.get() || preparingKey != key) return@post
                preparingKey = null
                if (decision !is AutoMixDecision.Ready) {
                    if (decision is AutoMixDecision.Unavailable) {
                        Log.w(TAG, "⚠️ [NO DISPONIBLE] AutoMix no disponible para $key: ${decision.reason}")
                    } else if (failureReason != null) {
                        Log.w(TAG, "❌ [FALLO PLANIFICACIÓN] AutoMix falló para $key: $failureReason")
                    }
                    return@post
                }
                if (!enabled || mixing || !player.isPlaying) return@post
                if (currentTrack()?.mediaId != from.mediaId) return@post
                if (nextTrack()?.mediaId != to.mediaId) return@post
                Log.i(
                    TAG,
                    "✅ [PLAN LISTO] Estrategia: ${decision.plan.strategy}, overlap: ${decision.plan.transition.overlapUs / 1_000_000}s",
                )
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
            Log.w(TAG, "❌ [ERROR] No se pudo crear la sesión AutoMix", it)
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
                    Log.w(TAG, "❌ [ERROR] AutoMix no pudo precargar PCM: ${session.engine.error}")
                    cancelPrepared()
                } else {
                    Log.i(TAG, "⚡ [PREPARADO] Motor PCM listo para $key (Disparador en ${triggerMs}ms)")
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
            Log.w(TAG, "⚠️ [ABORTADO] La siguiente canción cambió antes del disparo")
            cancelPrepared()
            return
        }
        mixing = true
        _mixDurationMs.value = item.plan.transition.overlapUs / 1_000L
        _isMixing.value = true
        _smartMixBlend.value = SmartMixBlend(0f, item.plan.beatIntervals)
        handoffTargetId = item.to.mediaId
        consumingKey = item.key
        prepared = null
        preparingKey = null
        mixingSession = item.session
        Log.i(TAG, "🔥 [MEZCLANDO] Iniciando transición ${item.from.mediaId} -> ${item.to.mediaId}")
        runCatching { item.session.startPlayback() }.onFailure {
            Log.w(TAG, "❌ [ERROR] AutoMix no pudo iniciar el motor PCM", it)
            mixing = false
            _isMixing.value = false
            _smartMixBlend.value = null
            handoffTargetId = null
            mixingSession = null
            item.session.close()
            if (!closed.get()) player.play()
            return
        }
        val mixStartMs = System.currentTimeMillis()
        val mixDurationMs = item.plan.transition.overlapUs / 1_000L
        worker.execute {
            while (!closed.get() && mixing) {
                val elapsed = System.currentTimeMillis() - mixStartMs
                val progress = (elapsed / mixDurationMs.toFloat()).coerceIn(0f, 1f)
                mainHandler.post { _smartMixBlend.value = SmartMixBlend(progress, item.plan.beatIntervals) }
                if (progress >= 1f) break
                Thread.sleep(100)
            }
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
        if (mixingSession === item.session) mixingSession = null
        if (prepared === item) prepared = null
        mixing = false
        _isMixing.value = false
        _smartMixBlend.value = null
        handoffTargetId = null
        if (!completed) {
            Log.w(TAG, "❌ [ERROR MEZCLA] AutoMix terminó con error: ${item.session.engine.error}")
        } else {
            Log.i(TAG, "🎉 [FINALIZADO] Transición AutoMix completada exitosamente")
        }

        // 1. Antes de mover el seek de ExoPlayer, fijamos su volumen en 0f temporalmente
        // para evitar cualquier golpe de volumen al reanudar la pista B.
        player.volume = 0f

        val nextIndex = player.nextMediaItemIndex
        if (player.currentMediaItem?.mediaId == item.to.mediaId) {
            runCatching {
                player.seekTo(item.continuationMs)
            }
        } else if (
            nextIndex != C.INDEX_UNSET &&
            player.getMediaItemAt(nextIndex).mediaId == item.to.mediaId
        ) {
            runCatching {
                player.seekTo(nextIndex, item.continuationMs)
            }
        }
        if (player.playWhenReady || completed) {
            player.play()
        }

        // 2. Restauramos gradualmente el volumen de ExoPlayer a 1.0f en los siguientes 150 ms
        mainHandler.postDelayed({
            val steps = 10
            var currentStep = 0
            val rampRunnable = object : Runnable {
                override fun run() {
                    currentStep++
                    val progress = currentStep.toFloat() / steps
                    player.volume = progress.coerceIn(0f, 1f)
                    if (currentStep < steps) {
                        mainHandler.postDelayed(this, 15L)
                    }
                }
            }
            mainHandler.post(rampRunnable)
        }, 50L)

        // 3. Cerramos el AudioTrack PCM del motor con soltura
        closingSession?.close()
        closingSession = item.session
        mainHandler.postDelayed({
            if (closingSession === item.session) {
                closingSession = null
            }
            item.session.close()
        }, HANDOFF_OVERLAP_MS)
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
        closingSession?.close()
        closingSession = null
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
        const val DEFAULT_CROSSFADE_SECONDS = 12
        const val MIN_OVERLAP_MS = 2_000L
        const val MAX_OVERLAP_MS = 28_000L
        const val PLAN_ANALYSIS_BUFFER_MS = 12_000L
        const val MIN_PLAN_REMAINING_MS = 8_000L
        const val TRIGGER_TOLERANCE_MS = 50L
        const val TRIGGER_LATE_MS = 3_000L
        const val HANDOFF_OVERLAP_MS = 80L
        const val MIN_TRACK_US = 13_000_000L
    }
}