package com.liora.android.automix.automix

import com.liora.android.automix.analysis.MusicalKey
import com.liora.android.automix.analysis.TrackAnalysis
import com.liora.android.automix.dsp.CurveType
import com.liora.android.automix.dsp.MixParameter
import com.liora.android.automix.editor.MixPreset
import com.liora.android.automix.editor.TransitionLane
import com.liora.android.automix.editor.TransitionPoint
import com.liora.android.automix.editor.TransitionPreview
import com.liora.android.automix.editor.TrackTransition
import com.liora.android.automix.sync.BeatSyncPlanner
import com.liora.android.automix.sync.SyncDecision
import com.liora.android.automix.sync.SyncPolicy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

private const val DEFAULT_AUTOMIX_LEAD_US = 15_000_000L
private const val DOWNBEAT_TOLERANCE_US = 65_000L
private const val VOCAL_ACTIVE_THRESHOLD = 0.35

object AutoMixAudibleEndDetector {
    fun audibleEndUs(track: TrackAnalysis): Long {
        val hop = track.featureHopUs
        val envelope = track.energyEnvelope
        val startUs = track.featureStartUs
        if (hop <= 0L || envelope.isEmpty() || track.durationUs <= 0L) return track.durationUs
        val valid = envelope.filter { it.isFinite() && it >= 0f }.sorted()
        if (valid.isEmpty()) return track.durationUs
        val reference = valid[((valid.lastIndex) * 0.90).roundToLong().toInt()]
        if (reference <= 1e-7f) return track.durationUs
        val threshold = max(5e-5f, reference * 0.01585f)
        val window = (300_000L / hop).toInt().coerceAtLeast(1)
        var squareSum = 0.0
        for (index in envelope.indices.reversed()) {
            val value = envelope[index].takeIf { it.isFinite() && it >= 0f } ?: 0f
            squareSum += value * value
            val leaving = index + window
            if (leaving < envelope.size) {
                val old = envelope[leaving].takeIf { it.isFinite() && it >= 0f } ?: 0f
                squareSum -= old * old
            }
            val count = minOf(window, envelope.size - index)
            if (count == window && sqrt((squareSum / count).coerceAtLeast(0.0)) >= threshold) {
                val candidate = (startUs + (index + window).toLong() * hop + 250_000L)
                    .coerceAtMost(track.durationUs)
                val silentTail = track.durationUs - candidate
                return if (silentTail >= 750_000L) candidate else track.durationUs
            }
        }
        return track.durationUs
    }
}

enum class AutoMixStrategy {
    BEATMATCH_BLEND,
    BASS_SWAP,
    FILTER_RISE,
    SMOOTH_MELT,
    ENERGY_SLAM,
    FREE_OVERLAP,
    SIMPLE_FADE,
    ECHO_RIDE,
}

data class AutoMixCompatibility(
    val total: Double,
    val tempo: Double,
    val key: Double,
    val loudness: Double,
    val energy: Double,
    val timbre: Double,
) {
    init {
        for (value in listOf(total, tempo, key, loudness, energy, timbre)) {
            require(value.isFinite() && value in 0.0..1.0)
        }
    }
}

data class AutoMixPlan(
    val transition: TrackTransition,
    val preview: TransitionPreview,
    val strategy: AutoMixStrategy,
    val compatibility: AutoMixCompatibility,
    val usedBeatSync: Boolean,
    val beatIntervals: Int?,
    val reasons: List<String>,
) {
    init {
        require(transition.source == com.liora.android.automix.editor.TransitionSource.AUTO)
        require(usedBeatSync == (beatIntervals != null))
        require(beatIntervals == null || (beatIntervals in 8..64 && beatIntervals % 4 == 0))
        require(reasons.isNotEmpty())
    }
}

sealed interface AutoMixDecision {
    data class Ready(val plan: AutoMixPlan) : AutoMixDecision
    data class Unavailable(val reason: String) : AutoMixDecision
}

class AutoMixPlanner(
    private val syncPolicy: SyncPolicy = SyncPolicy(),
    /** Cuando está activo, el analizador decide el timing y la longitud de la
     * transición a partir del tempo, energía y estructura de cada pista,
     * reemplazando el crossfade fijo. Inspirado en BitChord smartFade. */
    private val smartFadeEnabled: Boolean = false,
) {

    fun plan(
        a: TrackAnalysis,
        b: TrackAnalysis,
        fromRevision: String,
        toRevision: String,
        contextKey: String = "liora",
        targetOverlapUs: Long = DEFAULT_AUTOMIX_LEAD_US,
    ): AutoMixDecision {
        if (a.trackId == b.trackId) {
            return AutoMixDecision.Unavailable("AutoMix necesita dos canciones distintas")
        }
        if (fromRevision.isBlank() || toRevision.isBlank() || contextKey.isBlank()) {
            return AutoMixDecision.Unavailable("Faltan revisiones vigentes de los archivos")
        }
        if (a.durationUs < 500_000 || b.durationUs < 2_500_000) {
            return AutoMixDecision.Unavailable("Las canciones son demasiado cortas para una transición segura")
        }

        val audibleEndA = AutoMixAudibleEndDetector.audibleEndUs(a)
        val compatibility = compatibility(a, b)

        val desiredOverlapUs = when {
            smartFadeEnabled -> {
                val overlapRange = 28_000_000L - 2_000_000L
                val smartOverlap = 2_000_000L + (overlapRange * compatibility.total).toLong()
                smartOverlap.coerceIn(2_000_000L, 28_000_000L)
            }
            else -> targetOverlapUs.coerceIn(2_000_000L, 28_000_000L)
        }

        val synchronized = bestSynchronized(
            a, b, fromRevision, toRevision, contextKey,
            compatibility, audibleEndA, desiredOverlapUs,
        )
        if (synchronized != null && compatibility.total >= 0.48) {
            return AutoMixDecision.Ready(synchronized)
        }

        val maxOverlap = minOf(30_000_000L, audibleEndA, b.durationUs - 2_000_000L)
        if (maxOverlap < 500_000L) {
            return AutoMixDecision.Unavailable("B no tiene cola suficiente para una transición segura")
        }

        val energyA = median(a.energyEnvelope)
        val energyB = median(b.energyEnvelope)
        val strategy = when {
            maxOverlap < 1_500_000L -> AutoMixStrategy.SIMPLE_FADE
            compatibility.tempo < 0.45 && compatibility.total >= 0.36 -> AutoMixStrategy.ECHO_RIDE
            compatibility.total < 0.34 || compatibility.tempo < 0.12 -> AutoMixStrategy.SIMPLE_FADE
            energyRise(energyA, energyB) > 0.18 && compatibility.total >= 0.42 -> AutoMixStrategy.FILTER_RISE
            energyRise(energyA, energyB) < -0.18 && compatibility.total >= 0.42 -> AutoMixStrategy.SMOOTH_MELT
            compatibility.timbre >= 0.66 && compatibility.total >= 0.50 -> AutoMixStrategy.BASS_SWAP
            compatibility.total >= 0.42 -> AutoMixStrategy.FREE_OVERLAP
            else -> AutoMixStrategy.SIMPLE_FADE
        }

        val overlap = desiredOverlapUs.coerceIn(500_000L, maxOverlap)
        val cueA = pickFallbackCueA(a, audibleEndA, overlap)
        val cueB = pickFallbackCueB(b, overlap)
        val transition = autoTransition(
            a, b, fromRevision, toRevision, contextKey,
            cueA, cueB, overlap, 1.0, strategy,
        )
        return try {
            val preview = transition.compile(a.durationUs, b.durationUs)
            AutoMixDecision.Ready(
                AutoMixPlan(
                    transition,
                    preview,
                    strategy,
                    compatibility,
                    usedBeatSync = false,
                    beatIntervals = null,
                    reasons = listOf(
                        "Transición ajustada a ${(overlap / 1_000_000.0).roundToLong()}s",
                        strategyReason(strategy),
                    ),
                ),
            )
        } catch (failure: IllegalArgumentException) {
            AutoMixDecision.Unavailable(failure.message ?: "No hay audio suficiente para la transición")
        }
    }

    fun compatibility(a: TrackAnalysis, b: TrackAnalysis): AutoMixCompatibility {
        val tempo = if (validBpm(a) && validBpm(b)) {
            val relative = abs(a.bpm!! - b.bpm!!) / max(a.bpm, b.bpm)
            (1.0 - relative / 0.25).coerceIn(0.0, 1.0)
        } else 0.35
        val key = keyCompatibility(a, b)
        val loudness = if (a.loudnessDb?.isFinite() == true && b.loudnessDb?.isFinite() == true) {
            (1.0 - abs(a.loudnessDb!! - b.loudnessDb!!) / 12.0).coerceIn(0.0, 1.0)
        } else 0.50
        val energy = ratioSimilarity(median(a.energyEnvelope), median(b.energyEnvelope))
        val timbre = spectralSimilarity(a, b)
        val total = (tempo * 0.30 + key * 0.23 + loudness * 0.16 + energy * 0.14 + timbre * 0.17).coerceIn(0.0, 1.0)
        return AutoMixCompatibility(total, tempo, key, loudness, energy, timbre)
    }

    private fun bestSynchronized(
        a: TrackAnalysis,
        b: TrackAnalysis,
        revisionA: String,
        revisionB: String,
        contextKey: String,
        compatibility: AutoMixCompatibility,
        audibleEndA: Long,
        targetOverlapUs: Long,
    ): AutoMixPlan? {
        val planner = BeatSyncPlanner(syncPolicy)
        var best: Pair<Double, AutoMixPlan>? = null

        val beatPeriodUs = if (validBpm(a)) 60_000_000.0 / a.bpm!! else 500_000.0
        val minAllowedUs = (targetOverlapUs * 0.65).roundToLong()
        val maxAllowedUs = (targetOverlapUs * 1.35).roundToLong().coerceAtMost(28_000_000L)

        val allBeatCounts = (8..64 step 4).toList()
        val beatCounts = allBeatCounts
            .filter { (it * beatPeriodUs).roundToLong() in minAllowedUs..maxAllowedUs }
            .ifEmpty { allBeatCounts }
            .sortedBy { abs(it * beatPeriodUs - targetOverlapUs) }
            .take(5)

        for (beatCount in beatCounts) {
            val startsA = trustedStarts(a, beatCount)
                .filter { (a.beats?.timesUs?.getOrNull(it + beatCount) ?: 0L) <= audibleEndA }
                .sortedByDescending { index ->
                    val startTime = a.beats?.timesUs?.getOrNull(index) ?: 0L
                    val endTime = a.beats?.timesUs?.getOrNull(index + beatCount) ?: 0L
                    val dbBonus = if (isDownbeat(a, startTime)) 0.25 else 0.0
                    positionScore(endTime, audibleEndA, 1.0) + dbBonus
                }
                .take(24)
            val startsB = trustedStarts(b, beatCount).sortedByDescending { index ->
                val startTime = b.beats?.timesUs?.getOrNull(index) ?: 0L
                val dbBonus = if (isDownbeat(b, startTime)) 0.25 else 0.0
                positionScore(startTime, b.durationUs, 0.04) + dbBonus
            }.take(24)

            for (beatA in startsA) {
                for (beatB in startsB) {
                    val decision = planner.plan(a, b, beatA, beatB, beatCount)
                    if (decision !is SyncDecision.Ready) continue
                    val measured = decision.plan
                    val overlapUs = (measured.overlapFrames / 0.048).roundToLong()
                    if (overlapUs !in 500_000L..30_000_000L) continue

                    val localA = localEnergy(a, measured.sourceCueUs)
                    val localB = localEnergy(b, measured.targetCueUs)
                    val vocalA = vocalDensity(a, measured.sourceCueUs, measured.sourceCueUs + overlapUs)
                    val vocalB = vocalDensity(b, measured.targetCueUs, measured.targetCueUs + overlapUs)
                    val vocalClash = vocalA > VOCAL_ACTIVE_THRESHOLD && vocalB > VOCAL_ACTIVE_THRESHOLD

                    val strategy = synchronizedStrategy(a, b, compatibility, localA, localB, vocalClash)

                    val availableTailUs = (audibleEndA - measured.sourceCueUs).coerceAtLeast(0L)
                    val loopWindow = if (availableTailUs < targetOverlapUs * 0.85) {
                        findInstrumentalFourBarLoop(a, measured.sourceCueUs, audibleEndA)
                    } else {
                        null
                    }
                    val loopRepeats = if (loopWindow != null) {
                        val loopDur = (loopWindow.second - loopWindow.first).coerceAtLeast(1L)
                        ((targetOverlapUs - availableTailUs + loopDur - 1) / loopDur)
                            .toInt()
                            .coerceIn(1, 2)
                    } else {
                        0
                    }

                    val transition = autoTransition(
                        a, b, revisionA, revisionB, contextKey,
                        measured.sourceCueUs, measured.targetCueUs, overlapUs, measured.tempoRatioB, strategy,
                        loopWindow?.first, loopWindow?.second, loopRepeats,
                    )
                    val preview = try {
                        transition.compile(a.durationUs, b.durationUs)
                    } catch (e: IllegalArgumentException) {
                        continue
                    }

                    val downbeatA = isDownbeat(a, measured.sourceCueUs)
                    val downbeatB = isDownbeat(b, measured.targetCueUs)
                    val downbeatScore = when {
                        downbeatA && downbeatB -> 1.0
                        downbeatA || downbeatB -> 0.55
                        else -> 0.0
                    }

                    // Penaliza fuertemente cuando ambas pistas cantan a la vez; premia tramos instrumentales
                    val vocalScore = when {
                        vocalClash -> (1.0 - (vocalA + vocalB) * 0.5).coerceIn(0.0, 0.25)
                        else -> (1.0 - max(vocalA, vocalB) * 0.4).coerceIn(0.4, 1.0)
                    }

                    val positional = (positionScore(measured.sourceCueUs + overlapUs, audibleEndA, 1.0) +
                            positionScore(measured.targetCueUs, b.durationUs, 0.05)) * 0.5
                    val localEnergyScore = ratioSimilarity(localA, localB)
                    val phase = (1.0 - measured.predictedMaxPhaseErrorUs / syncPolicy.maxGridPhaseErrorUs.toDouble())
                        .coerceIn(0.0, 1.0)
                    val durationFit = (1.0 - abs(overlapUs - targetOverlapUs) / targetOverlapUs.toDouble())
                        .coerceIn(0.0, 1.0)

                    val score = compatibility.total * 0.28 +
                            positional * 0.16 +
                            localEnergyScore * 0.10 +
                            phase * 0.05 +
                            durationFit * 0.18 +
                            downbeatScore * 0.12 +
                            vocalScore * 0.11

                    val planReasons = buildList {
                        add("Ambas ventanas superaron la puerta de beats real")
                        if (downbeatA && downbeatB) {
                            add("Entrada y salida alineadas en tiempo 1 (downbeat)")
                        } else if (downbeatA || downbeatB) {
                            add("Alineado sobre downbeat estructural")
                        }
                        if (!vocalClash && (a.vocalProbability.isNotEmpty() || b.vocalProbability.isNotEmpty())) {
                            add("Ventana libre de choque vocal")
                        }
                        add("Se alinean $beatCount intervalos (~${(overlapUs / 1_000_000.0).roundToLong()}s) cerca del final")
                        add(strategyReason(strategy))
                        if (loopRepeats > 0) {
                            add("Bucle instrumental de 4 compases (x$loopRepeats) para extender el relevo")
                        }
                        add(
                            if (measured.tempoRatioB == 1.0) "No se necesita cambio de tempo"
                            else "B usa tempo ${(measured.tempoRatioB * 100).roundToLong()}% y vuelve gradualmente a 100%"
                        )
                    }

                    val plan = AutoMixPlan(
                        transition,
                        preview,
                        strategy,
                        compatibility,
                        true,
                        beatCount,
                        planReasons,
                    )
                    if (best == null || score > best!!.first) {
                        best = score to plan
                    }
                }
            }
        }
        return best?.second
    }

    /** Cuando no hay beatgrid válido, intenta anclar la salida de A a un downbeat cercano al final. */
    private fun pickFallbackCueA(a: TrackAnalysis, audibleEndA: Long, overlap: Long): Long {
        val idealCue = (audibleEndA - overlap).coerceIn(0L, 3_600_000_000L)
        if (a.downbeatsUs.isEmpty()) return idealCue
        val candidate = a.downbeatsUs
            .filter { it in 0L..(audibleEndA - overlap).coerceAtMost(3_600_000_000L) }
            .minByOrNull { abs(it - idealCue) }
        return if (candidate != null && abs(candidate - idealCue) <= 2_500_000L) candidate else idealCue
    }

    /** Si B empieza con un downbeat claro en los primeros segundos, arranca ahí. */
    private fun pickFallbackCueB(b: TrackAnalysis, overlap: Long): Long {
        val firstDownbeat = b.downbeatsUs.firstOrNull { it in 0L..4_000_000L } ?: return 0L
        return if (firstDownbeat + overlap + 2_000_000L <= b.durationUs) firstDownbeat else 0L
    }

    private fun isDownbeat(track: TrackAnalysis, timeUs: Long): Boolean {
        val dbs = track.downbeatsUs
        if (dbs.isEmpty()) return false
        var lo = 0
        var hi = dbs.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val diff = dbs[mid] - timeUs
            if (abs(diff) <= DOWNBEAT_TOLERANCE_US) return true
            if (diff < 0) lo = mid + 1 else hi = mid - 1
        }
        return false
    }

    /** Densidad vocal promedio [0.0..1.0] en el intervalo [fromUs, toUs]. */
    private fun vocalDensity(track: TrackAnalysis, fromUs: Long, toUs: Long): Double {
        val probs = track.vocalProbability
        val hop = track.featureHopUs
        if (probs.isEmpty() || hop <= 0L || toUs <= fromUs) return 0.0
        val startIdx = ((fromUs - track.featureStartUs) / hop).toInt().coerceIn(0, probs.lastIndex)
        val endIdx = ((toUs - track.featureStartUs) / hop).toInt().coerceIn(startIdx, probs.lastIndex)
        var sum = 0.0
        var count = 0
        for (i in startIdx..endIdx) {
            val v = probs[i]
            if (v.isFinite()) {
                sum += v.coerceIn(0f, 1f)
                count++
            }
        }
        return if (count > 0) sum / count else 0.0
    }

    /**
     * Busca un bucle limpio de 4 compases (4 intervalos de downbeat) con densidad
     * vocal <= 0.12 para extender zonas instrumentales cortas antes del relevo.
     */
    private fun findInstrumentalFourBarLoop(
        track: TrackAnalysis,
        minStartUs: Long,
        maxEndUs: Long,
    ): Pair<Long, Long>? {
        val dbs = track.downbeatsUs
        if (dbs.size < 5 || track.vocalProbability.isEmpty()) return null

        var bestWindow: Pair<Long, Long>? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (i in 0..(dbs.size - 5)) {
            val startUs = dbs[i]
            val endUs = dbs[i + 4]
            val durationUs = endUs - startUs
            if (startUs < minStartUs || endUs > maxEndUs) continue
            // 4 compases a 4/4 suelen durar entre 5s y 16s
            if (durationUs !in 4_500_000L..16_000_000L) continue

            val vDensity = vocalDensity(track, startUs, endUs)
            if (vDensity > 0.12) continue

            // Estabilidad de energía entre inicio y fin del bucle para que no salte al repetir
            val eStart = localEnergy(track, startUs) ?: continue
            val eEnd = localEnergy(track, endUs) ?: continue
            val stability = ratioSimilarity(eStart, eEnd)
            val score = (1.0 - vDensity) * 0.65 + stability * 0.35

            if (score > bestScore) {
                bestScore = score
                bestWindow = startUs to endUs
            }
        }
        return bestWindow
    }

    private fun trustedStarts(track: TrackAnalysis, beatCount: Int): List<Int> {
        val times = track.beats?.timesUs ?: return emptyList()
        if (times.size < beatCount + 1) return emptyList()
        return (0 until times.size - beatCount).filter { start ->
            times[start] <= 3_600_000_000L &&
                    com.liora.android.automix.sync.BeatWindowReliability.rejectionReason(track, start, beatCount, syncPolicy) == null
        }
    }

    private fun autoTransition(
        a: TrackAnalysis,
        b: TrackAnalysis,
        revisionA: String,
        revisionB: String,
        contextKey: String,
        cueA: Long,
        cueB: Long,
        overlap: Long,
        ratio: Double,
        strategy: AutoMixStrategy,
        loopStartUs: Long? = null,
        loopEndUs: Long? = null,
        loopRepeats: Int = 0,
    ): TrackTransition {
        val lanes = compensateVolume(recipe(strategy, a, b), a, b)
        return TrackTransition(
            a.trackId,
            b.trackId,
            revisionA,
            revisionB,
            contextKey = contextKey,
            source = com.liora.android.automix.editor.TransitionSource.AUTO,
            preset = presetFor(strategy),
            cueAUs = cueA,
            cueBUs = cueB,
            overlapUs = overlap,
            tempoRatioB = ratio,
            lanes = lanes,
            echoBpmA = if (strategy == AutoMixStrategy.ECHO_RIDE) a.bpm?.toDouble() ?: 120.0 else null,
            loopStartAUs = loopStartUs,
            loopEndAUs = loopEndUs,
            loopRepeatsA = loopRepeats,
        )
    }

    private fun compensateVolume(lanes: List<TransitionLane>, a: TrackAnalysis, b: TrackAnalysis): List<TransitionLane> {
        val lufsA = a.loudnessDb
        val lufsB = b.loudnessDb
        if (lufsA == null || lufsB == null) return lanes
        val gain = 10.0.pow((lufsA - lufsB) / 20.0).coerceIn(0.78, 1.12)
        val clampedGain = gain.coerceIn(MixParameter.B_GAIN.minimum, MixParameter.B_GAIN.maximum)
        val hasBGain = lanes.any { it.parameter == MixParameter.B_GAIN }
        return if (hasBGain) {
            lanes.map { lane ->
                if (lane.parameter != MixParameter.B_GAIN) lane else lane.copy(
                    points = lane.points.map {
                        it.copy(
                            value = (it.value * gain).coerceIn(
                                MixParameter.B_GAIN.minimum,
                                MixParameter.B_GAIN.maximum,
                            ),
                        )
                    },
                )
            }
        } else {
            lanes + TransitionLane(
                MixParameter.B_GAIN,
                listOf(
                    TransitionPoint(0.0, clampedGain, CurveType.SMOOTH_STEP),
                    TransitionPoint(0.80, clampedGain, CurveType.SMOOTH_STEP),
                    TransitionPoint(1.0, 1.0),
                ),
            )
        }
    }

    private fun recipe(strategy: AutoMixStrategy, a: TrackAnalysis, b: TrackAnalysis): List<TransitionLane> {
        fun point(at: Double, value: Double, curve: CurveType = CurveType.SMOOTH_STEP) =
            TransitionPoint(at, value, curve)
        fun lane(parameter: MixParameter, vararg points: TransitionPoint): TransitionLane {
            val clamped = points.map { pt ->
                pt.copy(value = pt.value.coerceIn(parameter.minimum, parameter.maximum))
            }
            return TransitionLane(parameter, clamped)
        }

        val contrast = (1.0 - spectralSimilarity(a, b)).coerceIn(0.0, 1.0)
        return when (strategy) {
            // 1. SIMPLE_FADE: Crossfade corto y limpio con ligero cruce de graves
            AutoMixStrategy.SIMPLE_FADE -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(1.0, 0.0, CurveType.SMOOTH_STEP)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(1.0, 1.0, CurveType.SMOOTH_STEP)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.50, -6.0), point(1.0, -14.0)),
                lane(MixParameter.B_LOW, point(0.0, -14.0), point(0.50, -6.0), point(1.0, 0.0)),
            )

            // 2. FREE_OVERLAP: Ambas suenan llenas al centro y se relevan con curvas en S
            AutoMixStrategy.FREE_OVERLAP -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.60, 0.85), point(1.0, 0.0, CurveType.EASE_IN)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.40, 0.85), point(1.0, 1.0, CurveType.EASE_OUT)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.50, -9.0), point(1.0, -18.0)),
                lane(MixParameter.B_LOW, point(0.0, -18.0), point(0.50, -9.0), point(1.0, 0.0)),
            )

            // 3. BEATMATCH_BLEND: Mezcla de club larga; intercambia graves y abre espacio en medios
            AutoMixStrategy.BEATMATCH_BLEND -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.65, 0.90), point(1.0, 0.0, CurveType.EASE_IN)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.35, 0.90), point(1.0, 1.0, CurveType.EASE_OUT)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.45, -12.0), point(0.65, -24.0), point(1.0, -24.0)),
                lane(MixParameter.B_LOW, point(0.0, -24.0), point(0.35, -18.0), point(0.55, 0.0), point(1.0, 0.0)),
                lane(MixParameter.A_MID, point(0.0, 0.0), point(0.50, -3.5), point(1.0, -8.0)),
                lane(MixParameter.B_MID, point(0.0, -8.0), point(0.50, -2.0), point(1.0, 0.0)),
            )

            // 4. BASS_SWAP (WAVE): Mantiene volúmenes altos y cambia el bajo de golpe al 50%
            AutoMixStrategy.BASS_SWAP -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.75, 0.95), point(1.0, 0.0, CurveType.EASE_IN)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.25, 0.95), point(1.0, 1.0, CurveType.EASE_OUT)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.47, -2.0), point(0.52, -24.0), point(1.0, -24.0)),
                lane(MixParameter.B_LOW, point(0.0, -24.0), point(0.48, -24.0), point(0.53, 0.0), point(1.0, 0.0)),
                lane(MixParameter.A_HPF, point(0.0, 20.0), point(0.50, 120.0), point(1.0, 320.0)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.50, 0.85), point(1.0, 1.0)),
            )

            // 5. FILTER_RISE (RISE): Barrido agresivo paso-alto en A mientras B abre brillo
            AutoMixStrategy.FILTER_RISE -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.70, 0.92), point(1.0, 0.0, CurveType.EASE_IN)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.30, 0.85), point(0.75, 1.0), point(1.0, 1.0)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.40, -14.0), point(1.0, -24.0)),
                lane(MixParameter.B_LOW, point(0.0, -24.0), point(0.65, -8.0), point(0.75, 0.0), point(1.0, 0.0)),
                lane(MixParameter.A_HPF, point(0.0, 30.0), point(0.45, 380.0), point(0.85, 1_650.0), point(1.0, 2_400.0)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.20, 1.0), point(1.0, 1.0)),
                lane(MixParameter.B_LPF, point(0.0, 450.0 + contrast * 350.0), point(0.65, 3_200.0), point(0.85, 20_000.0), point(1.0, 20_000.0)),
                lane(MixParameter.B_LPF_WET, point(0.0, 1.0), point(0.80, 1.0), point(0.90, 0.0), point(1.0, 0.0)),
            )

            // 6. SMOOTH_MELT (MELT): A se sumerge "bajo el agua" (Low-Pass profundo) y se derrite despacio
            AutoMixStrategy.SMOOTH_MELT -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.65, 0.78), point(1.0, 0.0, CurveType.EASE_IN)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.45, 0.75), point(1.0, 1.0, CurveType.EASE_OUT)),
                lane(MixParameter.A_HIGH, point(0.0, 0.0), point(0.50, -9.0), point(1.0, -18.0)),
                lane(MixParameter.A_MID, point(0.0, 0.0), point(0.60, -4.0), point(1.0, -10.0)),
                lane(MixParameter.A_LPF, point(0.0, 18_000.0), point(0.45, 2_200.0), point(0.85, 380.0), point(1.0, 240.0)),
                lane(MixParameter.A_LPF_WET, point(0.0, 0.0), point(0.20, 1.0), point(1.0, 1.0)),
            )

            // 7. ENERGY_SLAM (SLAM): Sube tensión con filtro y corta A en seco (75%) cuando B golpea al 100%
            AutoMixStrategy.ENERGY_SLAM -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.72, 1.0), point(0.76, 0.0), point(1.0, 0.0)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.72, 0.35), point(0.75, 1.0), point(1.0, 1.0)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.55, -10.0), point(0.74, -24.0), point(1.0, -24.0)),
                lane(MixParameter.B_LOW, point(0.0, -24.0), point(0.73, -24.0), point(0.75, 0.0), point(1.0, 0.0)),
                lane(MixParameter.A_HPF, point(0.0, 40.0), point(0.50, 480.0), point(0.74, 1_900.0), point(1.0, 1_900.0)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.15, 1.0), point(0.76, 1.0), point(1.0, 1.0)),
            )

            // 8. ECHO_RIDE: Vacía graves de A, dispara eco rítmico y corta A al 68% dejando la cola flotando
            AutoMixStrategy.ECHO_RIDE -> listOf(
                lane(MixParameter.A_GAIN, point(0.0, 1.0), point(0.55, 0.90), point(0.68, 0.0), point(1.0, 0.0)),
                lane(MixParameter.B_GAIN, point(0.0, 0.0), point(0.45, 0.65), point(0.68, 1.0), point(1.0, 1.0)),
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.35, -14.0), point(0.65, -24.0), point(1.0, -24.0)),
                lane(MixParameter.B_LOW, point(0.0, -24.0), point(0.55, -12.0), point(0.68, 0.0), point(1.0, 0.0)),
                lane(MixParameter.A_HPF, point(0.0, 60.0), point(0.40, 450.0), point(0.65, 1_100.0), point(1.0, 1_100.0)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.15, 1.0), point(0.70, 1.0), point(1.0, 1.0)),
                lane(
                    MixParameter.A_ECHO_SEND,
                    point(0.0, 0.0),
                    point(0.25, 0.45),
                    point(0.55, 0.85, CurveType.EASE_IN),
                    point(0.66, 0.0),
                    point(1.0, 0.0),
                ),
            )
        }
    }

    private fun presetFor(strategy: AutoMixStrategy): MixPreset = when (strategy) {
        AutoMixStrategy.BEATMATCH_BLEND, AutoMixStrategy.FREE_OVERLAP -> MixPreset.BLEND
        AutoMixStrategy.BASS_SWAP -> MixPreset.WAVE
        AutoMixStrategy.FILTER_RISE, AutoMixStrategy.ECHO_RIDE -> MixPreset.RISE
        AutoMixStrategy.SMOOTH_MELT -> MixPreset.MELT
        AutoMixStrategy.ENERGY_SLAM -> MixPreset.SLAM
        AutoMixStrategy.SIMPLE_FADE -> MixPreset.FADE
    }

    private fun synchronizedStrategy(
        a: TrackAnalysis,
        b: TrackAnalysis,
        compatibility: AutoMixCompatibility,
        localA: Float?,
        localB: Float?,
        vocalClash: Boolean,
    ): AutoMixStrategy {
        val rise = energyRise(localA, localB)
        val lowDifference = abs(spectralProfile(a)[0] - spectralProfile(b)[0])
        return when {
            !vocalClash && compatibility.total >= 0.72 && compatibility.tempo >= 0.78 &&
                    compatibility.key >= 0.55 && rise >= 0.14 -> AutoMixStrategy.ENERGY_SLAM
            vocalClash || rise >= 0.18 || compatibility.timbre < 0.58 -> AutoMixStrategy.FILTER_RISE
            compatibility.key >= 0.65 && (lowDifference >= 0.07 || compatibility.energy < 0.78) -> AutoMixStrategy.BASS_SWAP
            else -> AutoMixStrategy.BEATMATCH_BLEND
        }
    }

    private fun strategyReason(strategy: AutoMixStrategy): String = when (strategy) {
        AutoMixStrategy.BEATMATCH_BLEND -> "Blend sincronizado: bajo y medios se entregan sobre anclas reales"
        AutoMixStrategy.BASS_SWAP -> "Bass swap: el LOW de A sale antes de que el LOW de B quede completo"
        AutoMixStrategy.FILTER_RISE -> "Filter rise: B abre su espectro mientras A libera bajo"
        AutoMixStrategy.ENERGY_SLAM -> "Slam corto: energía, tempo y estructura admiten un handoff rápido"
        AutoMixStrategy.SMOOTH_MELT -> "Melt: curvas largas para un descenso de energía"
        AutoMixStrategy.FREE_OVERLAP -> "Overlap libre sin afirmar una cuadrícula de beats"
        AutoMixStrategy.SIMPLE_FADE -> "Fade seguro"
        AutoMixStrategy.ECHO_RIDE -> "Echo ride: cola de eco a ritmo libera A cuando los BPM difieren"
    }

    private fun energyRise(a: Float?, b: Float?): Double {
        if (a == null || b == null || max(a, b) <= 1e-9f) return 0.0
        return ((b - a) / max(a, b)).toDouble().coerceIn(-1.0, 1.0)
    }

    private fun spectralProfile(track: TrackAnalysis): DoubleArray {
        val values = doubleArrayOf(
            median(track.lowEnergy)?.toDouble() ?: 1.0,
            median(track.midEnergy)?.toDouble() ?: 1.0,
            median(track.highEnergy)?.toDouble() ?: 1.0,
        )
        val sum = values.sum().takeIf { it.isFinite() && it > 1e-12 } ?: 3.0
        return DoubleArray(3) { values[it] / sum }
    }

    private fun validBpm(track: TrackAnalysis) = track.bpm?.let { it.isFinite() && it > 0 } == true

    private fun keyCompatibility(a: TrackAnalysis, b: TrackAnalysis): Double {
        val ka = a.key?.key
        val kb = b.key?.key
        if (ka == null || kb == null || a.key?.confidence ?: 0f < 0.55f || b.key?.confidence ?: 0f < 0.55f) return 0.50
        if (ka == kb) return 1.0
        val ca = camelot(ka)
        val cb = camelot(kb)
        val distance = min(abs(ca.first - cb.first), 12 - abs(ca.first - cb.first))
        return when {
            distance == 0 && ca.second != cb.second -> 0.95
            distance == 1 && ca.second == cb.second -> 0.85
            distance == 1 -> 0.70
            distance == 2 && ca.second == cb.second -> 0.55
            else -> 0.25
        }
    }

    private fun camelot(key: MusicalKey): Pair<Int, Char> {
        val value = key.camelot
        return value.dropLast(1).toInt() to value.last()
    }

    private fun positionScore(timeUs: Long, durationUs: Long, target: Double): Double {
        if (durationUs <= 0) return 0.0
        return (1.0 - abs(timeUs.toDouble() / durationUs - target)).coerceIn(0.0, 1.0)
    }

    private fun localEnergy(track: TrackAnalysis, timeUs: Long): Float? {
        if (track.energyEnvelope.isEmpty() || track.featureHopUs <= 0) return null
        val center = (timeUs / track.featureHopUs).toInt().coerceIn(0, track.energyEnvelope.lastIndex)
        val radius = (500_000L / track.featureHopUs).toInt().coerceAtLeast(1)
        val values = (max(0, center - radius)..min(track.energyEnvelope.lastIndex, center + radius))
            .map { track.energyEnvelope[it] }
            .filter { it.isFinite() && it >= 0f }
        return median(values.toFloatArray())
    }

    private fun median(values: FloatArray): Float? {
        val valid = values.filter { it.isFinite() && it >= 0f }.sorted()
        return if (valid.isEmpty()) null else valid[valid.size / 2]
    }

    private fun ratioSimilarity(a: Float?, b: Float?): Double {
        if (a == null || b == null) return 0.50
        if (a <= 1e-9f && b <= 1e-9f) return 1.0
        if (a <= 1e-9f || b <= 1e-9f) return 0.0
        return (min(a, b) / max(a, b)).toDouble().coerceIn(0.0, 1.0)
    }

    private fun spectralSimilarity(a: TrackAnalysis, b: TrackAnalysis): Double {
        fun fingerprint(track: TrackAnalysis): DoubleArray? {
            val bands = doubleArrayOf(
                median(track.lowEnergy)?.toDouble() ?: return null,
                median(track.midEnergy)?.toDouble() ?: return null,
                median(track.highEnergy)?.toDouble() ?: return null,
            )
            val sum = bands.sum()
            if (!sum.isFinite() || sum <= 1e-12) return null
            return DoubleArray(3) { bands[it] / sum }
        }
        val left = fingerprint(a) ?: return 0.50
        val right = fingerprint(b) ?: return 0.50
        val distance = sqrt(left.indices.sumOf { (left[it] - right[it]).pow(2) })
        return (1.0 - distance / sqrt(2.0)).coerceIn(0.0, 1.0)
    }
}