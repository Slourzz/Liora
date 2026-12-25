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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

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
        @Volatile var continuationMs: Long,
        @Volatile var ready: Boolean = false,
    )

    /** Estado público de la mezcla en vuelo (progreso 0-1 y beat actual). */
    data class SmartMixBlend(
        val progress: Float,
        val beat: Int?,
        val fromMediaId: String? = null,
        val toMediaId: String? = null,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker = Executors.newFixedThreadPool(3) { runnable ->
        Thread(runnable, "LioraAutoMix-worker").apply { isDaemon = true }
    }
    private val closed = AtomicBoolean(false)

    // AutoMix es su propio motor: no se enciende con el crossfade fijo. El
    // crossfade vive aparte, en PlaybackService, y no debe mezclar ambos.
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

    data class AutoMixInsights(
        val enabled: Boolean,
        val currentBpm: Int?,
        val currentCamelot: String?,      // ej. "8A"
        val nextTitle: String?,
        val nextBpm: Int?,
        val nextCamelot: String?,         // ej. "10A"
        val compatibilityPercent: Int?,   // 0..100
        val strategyName: String?,        // ej. "Echo Ride", "Bass Swap"
        val isCompatible: Boolean,
        val unavailableReason: String? = null,
        val isAnalyzing: Boolean = false,
    )

    private val _insights = MutableStateFlow<AutoMixInsights?>(null)
    val insights: StateFlow<AutoMixInsights?> = _insights.asStateFlow()

    private val failedKeys = mutableSetOf<String>()

    /** Llama esto al abrir el menú de opciones del reproductor para analizar el par actual/siguiente. */
    fun refreshInsights() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { refreshInsights() }
            return
        }
        val from = currentTrack()
        val to = nextTrack()
        val nextTitle = if (player.hasNextMediaItem() && player.nextMediaItemIndex != C.INDEX_UNSET) {
            player.getMediaItemAt(player.nextMediaItemIndex).mediaMetadata.title?.toString()
        } else null

        if (!enabled) {
            _insights.value = AutoMixInsights(
                enabled = false,
                currentBpm = null,
                currentCamelot = null,
                nextTitle = nextTitle,
                nextBpm = null,
                nextCamelot = null,
                compatibilityPercent = null,
                strategyName = null,
                isCompatible = true,
            )
            return
        }
        if (from == null || to == null) {
            _insights.value = AutoMixInsights(
                enabled = true,
                currentBpm = null,
                currentCamelot = null,
                nextTitle = nextTitle,
                nextBpm = null,
                nextCamelot = null,
                compatibilityPercent = null,
                strategyName = null,
                isCompatible = false,
                unavailableReason = "Sin siguiente canción local en cola",
            )
            return
        }

        // Si ya tenemos un plan preparado para este par, publícalo al instante
        val active = prepared
        if (active != null && active.from.mediaId == from.mediaId && active.to.mediaId == to.mediaId) {
            return
        }

        _insights.value = _insights.value?.copy(isAnalyzing = true, nextTitle = nextTitle)
            ?: AutoMixInsights(
                enabled = true,
                currentBpm = null,
                currentCamelot = null,
                nextTitle = nextTitle,
                nextBpm = null,
                nextCamelot = null,
                compatibilityPercent = null,
                strategyName = null,
                isCompatible = true,
                isAnalyzing = true,
            )

        val targetOverlapMs = configuredOverlapMs()
        worker.execute {
            runCatching {
                runBlocking(Dispatchers.Default) {
                    val a = AutoMixAnalyzer.analyze(context, from.mediaId, from.uri, from.durationUs, fromEnd = true)
                    val b = AutoMixAnalyzer.analyze(context, to.mediaId, to.uri, to.durationUs, fromEnd = false)
                    val decision = AutoMixPlanner(smartFadeEnabled = prefs.smartFadeEnabled).plan(
                        a = a,
                        b = b,
                        fromRevision = revisionOf(from),
                        toRevision = revisionOf(to),
                        contextKey = "liora",
                        targetOverlapUs = targetOverlapMs * 1_000L,
                    )
                    publishInsights(a, b, nextTitle, decision)
                }
            }.onFailure {
                Log.i(TAG, "❌ [ERROR] Análisis fallido en refreshInsights", it)
            }
        }
    }

    private fun publishInsights(
        a: com.liora.android.automix.analysis.TrackAnalysis,
        b: com.liora.android.automix.analysis.TrackAnalysis,
        nextTitle: String?,
        decision: AutoMixDecision,
    ) {
        val bpmA = a.bpm?.takeIf { it.isFinite() && it > 0f }?.toInt()
        val bpmB = b.bpm?.takeIf { it.isFinite() && it > 0f }?.toInt()
        val keyA = a.key?.takeIf { it.confidence >= 0.55f }?.key?.camelot
        val keyB = b.key?.takeIf { it.confidence >= 0.55f }?.key?.camelot

        val state = when (decision) {
            is AutoMixDecision.Unavailable -> AutoMixInsights(
                enabled = enabled,
                currentBpm = bpmA,
                currentCamelot = keyA,
                nextTitle = nextTitle,
                nextBpm = bpmB,
                nextCamelot = keyB,
                compatibilityPercent = null,
                strategyName = null,
                isCompatible = false,
                unavailableReason = decision.reason,
                isAnalyzing = false,
            )
            is AutoMixDecision.Ready -> {
                val plan = decision.plan
                val pct = (plan.compatibility.total * 100.0).toInt().coerceIn(0, 100)
                val compatible = plan.compatibility.total >= 0.48 &&
                    plan.strategy != com.liora.android.automix.automix.AutoMixStrategy.SIMPLE_FADE
                AutoMixInsights(
                    enabled = enabled,
                    currentBpm = bpmA,
                    currentCamelot = keyA,
                    nextTitle = nextTitle,
                    nextBpm = bpmB,
                    nextCamelot = keyB,
                    compatibilityPercent = pct,
                    strategyName = formatStrategyLabel(plan.strategy),
                    isCompatible = compatible,
                    unavailableReason = null,
                    isAnalyzing = false,
                )
            }
        }
        mainHandler.post { _insights.value = state }
    }

    private fun formatStrategyLabel(strategy: com.liora.android.automix.automix.AutoMixStrategy): String =
        when (strategy) {
            com.liora.android.automix.automix.AutoMixStrategy.BEATMATCH_BLEND -> "Beatmatch Blend"
            com.liora.android.automix.automix.AutoMixStrategy.BASS_SWAP -> "Bass Swap"
            com.liora.android.automix.automix.AutoMixStrategy.FILTER_RISE -> "Filter Rise"
            com.liora.android.automix.automix.AutoMixStrategy.ENERGY_SLAM -> "Energy Slam"
            com.liora.android.automix.automix.AutoMixStrategy.ECHO_RIDE -> "Echo Ride"
            com.liora.android.automix.automix.AutoMixStrategy.SMOOTH_MELT -> "Smooth Melt"
            com.liora.android.automix.automix.AutoMixStrategy.FREE_OVERLAP -> "Free Overlap"
            com.liora.android.automix.automix.AutoMixStrategy.SIMPLE_FADE -> "Simple Fade"
        }

    private var preparingKey: String? = null
    private var triggerScheduled = false
    private var prepared: Prepared? = null
    private var consumingKey: String? = null
    private var mixing = false
    private var internalPlayerPause = false
    private var handoffTargetId: String? = null
    private var mixingSession: AutoMixPlaybackSession? = null
    private var closingSession: AutoMixPlaybackSession? = null
    private var audioPauseTimeMs = 0L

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
                if (internalPlayerPause) return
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
        // Solo AutoMix decide su duración. El ajuste de crossfade fijo no
        // participa aquí: es un efecto distinto y no debe alterar este motor.
        val seconds = if (prefs.autoMix) DEFAULT_CROSSFADE_SECONDS else 0
        return (seconds * 1_000L).coerceIn(MIN_OVERLAP_MS, MAX_OVERLAP_MS)
    }

    private fun tick() {
        val overlapMs = configuredOverlapMs()
        if (!enabled || overlapMs <= 0 || mixing || closed.get()) return
        if (!player.isPlaying) return
        val from = currentTrack() ?: return
        val to = nextTrack() ?: return
        if (from.mediaId == to.mediaId) return
        if (from.durationUs < MIN_TRACK_US || to.durationUs in 1 until MIN_TRACK_US) return

        val key = keyOf(from, to)
        if (consumingKey == key || key in failedKeys) return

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
                runBlocking(Dispatchers.Default) {
                    val deferredA = async {
                        AutoMixAnalyzer.analyze(
                            context,
                            from.mediaId,
                            from.uri,
                            from.durationUs,
                            fromEnd = true,
                        )
                    }
                    val deferredB = async {
                        AutoMixAnalyzer.analyze(
                            context,
                            to.mediaId,
                            to.uri,
                            to.durationUs,
                            fromEnd = false,
                        )
                    }
                    AutoMixPlanner(
                        smartFadeEnabled = prefs.smartFadeEnabled,
                    ).plan(
                        a = deferredA.await(),
                        b = deferredB.await(),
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
                if (decision !is AutoMixDecision.Ready) {
                    preparingKey = null
                    if (decision is AutoMixDecision.Unavailable) {
                        Log.w(TAG, "⚠️ [NO DISPONIBLE] AutoMix no disponible para $key: ${decision.reason}")
                    } else if (failureReason != null) {
                        Log.w(TAG, "❌ [FALLO PLANIFICACIÓN] AutoMix falló para $key: $failureReason")
                    }
                    return@post
                }
                if (!enabled || mixing || !player.isPlaying) {
                    preparingKey = null
                    return@post
                }
                if (currentTrack()?.mediaId != from.mediaId) {
                    preparingKey = null
                    return@post
                }
                if (nextTrack()?.mediaId != to.mediaId) {
                    preparingKey = null
                    return@post
                }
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
        worker.execute {
            val resolvedA = runCatching {
                runBlocking(Dispatchers.IO) { AutoMixAnalyzer.resolveUri(context, from.uri) }
            }.getOrElse {
                mainHandler.post {
                    failedKeys.add(key)
                    if (preparingKey == key) preparingKey = null
                }
                Log.w(TAG, "❌ [ERROR] No se pudo resolver uriA (${from.uri})", it)
                return@execute
            }
            val resolvedB = runCatching {
                runBlocking(Dispatchers.IO) { AutoMixAnalyzer.resolveUri(context, to.uri) }
            }.getOrElse {
                mainHandler.post {
                    failedKeys.add(key)
                    if (preparingKey == key) preparingKey = null
                }
                Log.w(TAG, "❌ [ERROR] No se pudo resolver uriB (${to.uri})", it)
                return@execute
            }

            mainHandler.post {
                if (closed.get()) {
                    if (preparingKey == key) preparingKey = null
                    return@post
                }
                var handoffTriggered = false
                lateinit var item: Prepared
                val session = try {
                    AutoMixPlaybackSession(
                        context = context,
                        player = player,
                        uriA = resolvedA,
                        uriB = resolvedB,
                        mediaIdA = from.mediaId,
                        mediaIdB = to.mediaId,
                        preview = plan.preview,
                        spatialEnabled = { prefs.spatialAudio },
                        onEndingSoon = {
                            mainHandler.post {
                                if (!handoffTriggered && !closed.get()) {
                                    handoffTriggered = true
                                    val timeline = plan.preview.timeline
                                    val bFrame = plan.preview.b.cueFrame + (item.session.engine.playedFrames - timeline.transitionStartFrame).coerceAtLeast(0L)
                                    val mixPositionMs = bFrame * 1_000L / timeline.sampleRate
                                    Log.i(TAG, "[ENDING SOON] handoff: mixPosB=${mixPositionMs}ms, prebuffered=${item.continuationMs}ms, playerPos=${player.currentPosition}ms, state=${player.playbackState}")
                                    finishMix(item)
                                }
                            }
                        },
                    )
                } catch (e: Throwable) {
                    failedKeys.add(key)
                    if (preparingKey == key) preparingKey = null
                    Log.w(TAG, "❌ [ERROR] No se pudo crear la sesión AutoMix", e)
                    return@post
                }
                if (preparingKey == key) preparingKey = null

                val timeline = plan.preview.timeline
                val triggerMs = plan.preview.a.cueFrame * 1_000L / timeline.sampleRate
                val continuationMs = (
                        plan.preview.b.cueFrame + timeline.bFrames
                        ) * 1_000L / timeline.sampleRate
                item = Prepared(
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
                            failedKeys.add(key)
                            cancelPrepared()
                        } else {
                            Log.i(TAG, "⚡ [PREPARADO] Motor PCM listo para $key (Disparador en ${triggerMs}ms)")
                        }
                    }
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
        _smartMixBlend.value = SmartMixBlend(
            progress = 0f,
            beat = item.plan.beatIntervals,
            fromMediaId = item.from.mediaId,
            toMediaId = item.to.mediaId,
        )
        handoffTargetId = item.to.mediaId
        consumingKey = item.key
        prepared = null
        preparingKey = null
        mixingSession = item.session
        Log.i(TAG, "🔥 [MEZCLANDO] Iniciando transición ${item.from.mediaId} -> ${item.to.mediaId}")
        internalPlayerPause = true
        val livePosMs = player.currentPosition
        val startPosMs = if (livePosMs >= item.triggerPositionMs && livePosMs - item.triggerPositionMs <= 500L) {
            livePosMs
        } else {
            item.triggerPositionMs
        }
        runCatching { item.session.startPlayback(startPosMs) }.onFailure {
            internalPlayerPause = false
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
        mainHandler.post { internalPlayerPause = false }
        val mixStartMs = System.currentTimeMillis()
        val mixDurationMs = item.plan.transition.overlapUs / 1_000L
        var preBuffered = false
        worker.execute {
            while (!closed.get() && mixing && !item.session.interrupted) {
                val elapsed = System.currentTimeMillis() - mixStartMs
                val progress = (elapsed / mixDurationMs.toFloat()).coerceIn(0f, 1f)
                mainHandler.post {
                    _smartMixBlend.value = SmartMixBlend(
                        progress = progress,
                        beat = item.plan.beatIntervals,
                        fromMediaId = item.from.mediaId,
                        toMediaId = item.to.mediaId,
                    )
                    // A los 300 ms de empezar (ya con ExoPlayer en volumen 0), déjalo listo en B
                    if (!preBuffered && elapsed >= 300L && mixing) {
                        preBuffered = true
                        internalPlayerPause = true
                        player.volume = 0f
                        audioPauseTimeMs = System.currentTimeMillis()
                        player.pause()
                        val targetIdx = player.nextMediaItemIndex
                        if (player.currentMediaItem?.mediaId == item.to.mediaId) {
                            runCatching { player.seekTo(item.continuationMs) }
                        } else if (targetIdx != C.INDEX_UNSET &&
                            player.getMediaItemAt(targetIdx).mediaId == item.to.mediaId
                        ) {
                            runCatching { player.seekTo(targetIdx, item.continuationMs) }
                        }
                        internalPlayerPause = false
                    }
                }
                if (progress >= 1f) break
                Thread.sleep(40)
            }
        }
        worker.execute {
            item.session.awaitCompletion()
            mainHandler.post {
                if (mixingSession === item.session && !closed.get()) {
                    finishMix(item)
                }
            }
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

        player.volume = 0f

        val nextIndex = player.nextMediaItemIndex
        if (player.currentMediaItem?.mediaId != item.to.mediaId) {
            if (nextIndex != C.INDEX_UNSET &&
                player.getMediaItemAt(nextIndex).mediaId == item.to.mediaId
            ) {
                runCatching { player.seekTo(nextIndex, item.continuationMs) }
            }
        } else if (kotlin.math.abs(player.currentPosition - item.continuationMs) > 250L) {
            Log.i(TAG, "[HANDOFF SEEK] playerPos=${player.currentPosition}ms -> ${item.continuationMs}ms")
            runCatching { player.seekTo(item.continuationMs) }
        }

        if (player.playWhenReady || completed) {
            player.play()
            val elapsedMs = System.currentTimeMillis() - audioPauseTimeMs
            Log.i(TAG, "▶️ [RESUME] player.play() llamado, elapsed desde pausa=${elapsedMs}ms")
        }

        val rampWhenReady = object : Runnable {
            var waitedMs = 0L
            override fun run() {
                if (closed.get()) return
                if (player.playbackState != Player.STATE_READY && waitedMs < 200L) {
                    waitedMs += 10L
                    mainHandler.postDelayed(this, 10L)
                    return
                }
                val steps = 4
                var currentStep = 0
                val rampRunnable = object : Runnable {
                    override fun run() {
                        currentStep++
                        val t = (currentStep.toFloat() / steps).coerceIn(0f, 1f)
                        // Curva seno: sube rápido desde el arranque para evitar el valle de volumen
                        player.volume = kotlin.math.sin(t * Math.PI * 0.5).toFloat()
                        if (currentStep < steps) {
                            mainHandler.postDelayed(this, 6L)
                        }
                    }
                }
                mainHandler.post(rampRunnable)
            }
        }
        mainHandler.post(rampWhenReady)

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
        val local = isLocal(uri)
        if (!local) {
            Log.i(TAG, "currentTrack: descartado por esquema no soportado (scheme=${uri.scheme})")
            return null
        }
        val duration = player.duration
        if (duration <= 0L) {
            return null
        }
        return TrackRef(item.mediaId, uri, duration * 1_000L)
    }

    private fun nextTrack(): TrackRef? {
        if (!player.hasNextMediaItem()) return null
        val index = player.nextMediaItemIndex
        if (index == C.INDEX_UNSET) return null
        val item = player.getMediaItemAt(index)
        val uri = item.localConfiguration?.uri ?: return null
        val local = isLocal(uri)
        if (!local) {
            Log.i(TAG, "nextTrack: descartado por esquema no soportado (scheme=${uri.scheme})")
            return null
        }
        val durationMs = item.mediaMetadata.durationMs ?: 0L
        return TrackRef(item.mediaId, uri, durationMs * 1_000L)
    }

    private fun isLocal(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        return scheme == "content" ||
            scheme == "file" ||
            scheme == "http" ||
            scheme == "https" ||
            (scheme == "liora" && uri.host == "resolve")
    }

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
        const val PLAN_ANALYSIS_BUFFER_MS = 60_000L
        const val MIN_PLAN_REMAINING_MS = 8_000L
        const val TRIGGER_TOLERANCE_MS = 8L
        const val TRIGGER_LATE_MS = 6_000L
        const val HANDOFF_OVERLAP_MS = 300L
        const val MIN_TRACK_US = 13_000_000L
    }
}