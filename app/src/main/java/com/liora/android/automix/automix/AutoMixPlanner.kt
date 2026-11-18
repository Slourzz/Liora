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

        // Cuando smartFade está activo, el analizador decide la longitud del
        // overlap a partir del tempo, energía y estructura (compatibilidad)
        // en vez de usar un crossfade fijo. Inspirado en BitChord smartFade.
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
            compatibility.total < 0.34 || compatibility.tempo < 0.12 -> AutoMixStrategy.SIMPLE_FADE
            energyRise(energyA, energyB) > 0.18 && compatibility.total >= 0.42 -> AutoMixStrategy.FILTER_RISE
            energyRise(energyA, energyB) < -0.18 && compatibility.total >= 0.42 -> AutoMixStrategy.SMOOTH_MELT
            compatibility.timbre >= 0.66 && compatibility.total >= 0.50 -> AutoMixStrategy.BASS_SWAP
            compatibility.total >= 0.42 -> AutoMixStrategy.FREE_OVERLAP
            else -> AutoMixStrategy.SIMPLE_FADE
        }

        val overlap = desiredOverlapUs.coerceIn(500_000L, maxOverlap)
        val cueA = min(audibleEndA - overlap, 3_600_000_000L).coerceAtLeast(0L)
        val transition = autoTransition(
            a, b, fromRevision, toRevision, contextKey,
            cueA, 0, overlap, 1.0, strategy,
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

        // Soporta de 8 hasta 64 beats y prioriza los múltiplos cercanos a targetOverlapUs (ej. 15s = 32-36 beats)
        val allBeatCounts = (8..64 step 4).toList()
        val beatCounts = allBeatCounts
            .filter { (it * beatPeriodUs).roundToLong() in minAllowedUs..maxAllowedUs }
            .ifEmpty { allBeatCounts }
            .sortedBy { abs(it * beatPeriodUs - targetOverlapUs) }
            .take(5)

        for (beatCount in beatCounts) {
            val startsA = trustedStarts(a, beatCount)
                .filter { a.beats?.timesUs?.getOrNull(it + beatCount) ?: 0L <= audibleEndA }
                .sortedByDescending { index ->
                    positionScore(a.beats?.timesUs?.getOrNull(index + beatCount) ?: 0L, audibleEndA, 1.0)
                }
                .take(24)
            val startsB = trustedStarts(b, beatCount).sortedByDescending {
                positionScore(b.beats?.timesUs?.getOrNull(it) ?: 0L, b.durationUs, 0.04)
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
                    val strategy = synchronizedStrategy(a, b, compatibility, localA, localB)

                    val transition = autoTransition(
                        a, b, revisionA, revisionB, contextKey,
                        measured.sourceCueUs, measured.targetCueUs, overlapUs, measured.tempoRatioB, strategy,
                    )
                    val preview = try {
                        transition.compile(a.durationUs, b.durationUs)
                    } catch (e: IllegalArgumentException) {
                        continue
                    }

                    val positional = (positionScore(measured.sourceCueUs + overlapUs, audibleEndA, 1.0) +
                            positionScore(measured.targetCueUs, b.durationUs, 0.05)) * 0.5
                    val localEnergyScore = ratioSimilarity(localA, localB)
                    val phase = (1.0 - measured.predictedMaxPhaseErrorUs / syncPolicy.maxGridPhaseErrorUs.toDouble())
                        .coerceIn(0.0, 1.0)
                    val durationFit = (1.0 - abs(overlapUs - targetOverlapUs) / targetOverlapUs.toDouble())
                        .coerceIn(0.0, 1.0)
                    val score = compatibility.total * 0.35 +
                            positional * 0.20 +
                            localEnergyScore * 0.15 +
                            phase * 0.05 +
                            durationFit * 0.25

                    val plan = AutoMixPlan(
                        transition,
                        preview,
                        strategy,
                        compatibility,
                        true,
                        beatCount,
                        listOf(
                            "Ambas ventanas superaron la puerta de beats real",
                            "Se alinean $beatCount intervalos (~${(overlapUs / 1_000_000.0).roundToLong()}s) cerca del final",
                            strategyReason(strategy),
                            if (measured.tempoRatioB == 1.0) "No se necesita cambio de tempo"
                            else "B usa tempo ${(measured.tempoRatioB * 100).roundToLong()}% y vuelve gradualmente a 100%",
                        ),
                    )
                    if (best == null || score > best!!.first) {
                        best = score to plan
                    }
                }
            }
        }
        return best?.second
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
        )
    }

    private fun compensateVolume(lanes: List<TransitionLane>, a: TrackAnalysis, b: TrackAnalysis): List<TransitionLane> {
        val lufsA = a.loudnessDb
        val lufsB = b.loudnessDb
        if (lufsA == null || lufsB == null) return lanes
        // Compensa diferencia de sonoridad sin disparar picos y aterriza en 1.0 al final
        // para que el relevo a ExoPlayer no tenga salto de volumen.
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
        fun lane(parameter: MixParameter, vararg points: TransitionPoint) =
            TransitionLane(parameter, points.toList())

        fun bassSwap(amount: Double = 6.0): List<TransitionLane> = listOf(
            lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.55, -1.5), point(1.0, -amount, CurveType.EASE_IN)),
            lane(MixParameter.B_LOW, point(0.0, -amount), point(0.45, -1.5), point(1.0, 0.0, CurveType.EASE_OUT)),
        )

        val contrast = (1.0 - spectralSimilarity(a, b)).coerceIn(0.0, 1.0)
        return when (strategy) {
            AutoMixStrategy.SIMPLE_FADE -> emptyList() // <-- Sin lanes forzadas; el fundido lo hace TwoDeckMixer con cos/sin de forma limpia
            AutoMixStrategy.FREE_OVERLAP -> bassSwap(4.5)
            AutoMixStrategy.BEATMATCH_BLEND -> bassSwap(6.0) + listOf(
                lane(MixParameter.A_MID, point(0.0, 0.0), point(0.50, -0.5), point(1.0, -1.5)),
                lane(MixParameter.B_MID, point(0.0, -1.5), point(0.50, -0.5), point(1.0, 0.0)),
            )
            AutoMixStrategy.BASS_SWAP -> bassSwap(6.5) + listOf(
                lane(MixParameter.A_HPF, point(0.0, 20.0), point(0.50, 45.0), point(1.0, 140.0, CurveType.EASE_IN)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.50, 0.10), point(1.0, 0.65)),
                lane(MixParameter.B_LPF, point(0.0, 5500.0), point(0.50, 12000.0), point(1.0, 20000.0, CurveType.EASE_OUT)),
                lane(MixParameter.B_LPF_WET, point(0.0, 0.45), point(0.50, 0.15), point(1.0, 0.0)),
            )
            AutoMixStrategy.FILTER_RISE -> listOf(
                lane(MixParameter.A_LOW, point(0.0, 0.0), point(0.50, -2.0), point(1.0, -6.0)),
                lane(MixParameter.B_LOW, point(0.0, -6.0), point(0.50, -1.5), point(1.0, 0.0)),
                lane(MixParameter.A_HPF, point(0.0, 20.0), point(0.50, 55.0), point(1.0, 180.0)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.50, 0.15), point(1.0, 0.72)),
                lane(MixParameter.B_LPF, point(0.0, 4200.0 + contrast * 1800.0), point(0.50, 11000.0), point(1.0, 20000.0)),
                lane(MixParameter.B_LPF_WET, point(0.0, 0.55), point(0.50, 0.18), point(1.0, 0.0)),
            )
            AutoMixStrategy.SMOOTH_MELT -> listOf(
                lane(MixParameter.A_MID, point(0.0, 0.0), point(0.55, -0.8), point(1.0, -2.0)),
                lane(MixParameter.A_HIGH, point(0.0, 0.0), point(0.45, -0.8), point(1.0, -3.0)),
                lane(MixParameter.A_LPF, point(0.0, 20000.0), point(0.58, 11000.0), point(1.0, 4500.0)),
                lane(MixParameter.A_LPF_WET, point(0.0, 0.0), point(0.50, 0.12), point(1.0, 0.55)),
            )
            AutoMixStrategy.ENERGY_SLAM -> bassSwap(7.0) + listOf(
                lane(MixParameter.A_HPF, point(0.0, 20.0), point(0.50, 50.0), point(0.75, 190.0), point(1.0, 240.0)),
                lane(MixParameter.A_HPF_WET, point(0.0, 0.0), point(0.50, 0.10), point(0.75, 0.75), point(1.0, 0.85)),
            )
        }
    }

    private fun presetFor(strategy: AutoMixStrategy): MixPreset = when (strategy) {
        AutoMixStrategy.BEATMATCH_BLEND, AutoMixStrategy.FREE_OVERLAP -> MixPreset.BLEND
        AutoMixStrategy.BASS_SWAP -> MixPreset.WAVE
        AutoMixStrategy.FILTER_RISE -> MixPreset.RISE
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
    ): AutoMixStrategy {
        val rise = energyRise(localA, localB)
        val lowDifference = abs(spectralProfile(a)[0] - spectralProfile(b)[0])
        return when {
            compatibility.total >= 0.72 && compatibility.tempo >= 0.78 &&
                    compatibility.key >= 0.55 && rise >= 0.14 -> AutoMixStrategy.ENERGY_SLAM
            rise >= 0.18 || compatibility.timbre < 0.58 -> AutoMixStrategy.FILTER_RISE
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