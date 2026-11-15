package com.liora.android.automix.automix

import com.liora.android.automix.analysis.TrackAnalysis
import com.liora.android.automix.dsp.CurveType
import com.liora.android.automix.dsp.MixParameter
import com.liora.android.automix.editor.MixPreset
import com.liora.android.automix.editor.TrackTransition
import com.liora.android.automix.editor.TransitionLane
import com.liora.android.automix.editor.TransitionPoint
import com.liora.android.automix.editor.TransitionPreview
import com.liora.android.automix.editor.TransitionSource
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sqrt

private const val TARGET_AUTOMIX_LEAD_US = 10_000_000L

/**
 * Encuentra el final audible de una pista a partir de la cola analizada.
 * Conserva un pequeño colchón de reverb y no acorta una canción por una cola
 * silenciosa de menos de 750 ms.
 */
object AutoMixAudibleEndDetector {
    fun audibleEndUs(track: TrackAnalysis): Long {
        val hop = track.featureHopUs
        val envelope = track.energyEnvelope
        if (hop <= 0L || envelope.isEmpty() || track.durationUs <= 0L) {
            return track.durationUs
        }
        val valid = envelope.filter { it.isFinite() && it >= 0f }.sorted()
        if (valid.isEmpty()) return track.durationUs
        val reference = valid[(valid.lastIndex * 0.90).roundToInt()]
        if (reference <= 1e-7f) return track.durationUs
        // Aproximadamente -36 dB respecto al nivel típico del programa.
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
                val candidate = (
                    track.featureStartUs + (index + window).toLong() * hop + 250_000L
                ).coerceAtMost(track.durationUs)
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
        require(transition.source == TransitionSource.AUTO)
        require(usedBeatSync == (beatIntervals != null))
        require(beatIntervals == null || (beatIntervals in 8..32 && beatIntervals % 4 == 0))
        require(reasons.isNotEmpty())
    }
}

sealed interface AutoMixDecision {
    data class Ready(val plan: AutoMixPlan) : AutoMixDecision
    data class Unavailable(val reason: String) : AutoMixDecision
}

/**
 * Planificador determinista A → B. Analiza y elige; nunca abre audio, cambia
 * la cola ni toca la reproducción normal. La versión de Liora no hace
 * beatmatch: no hay analizador de beats fiable en la app, así que el plan
 * siempre usa anclajes temporales medidos y tempo 1.0.
 */
class AutoMixPlanner {
    fun plan(
        a: TrackAnalysis,
        b: TrackAnalysis,
        fromRevision: String,
        toRevision: String,
        contextKey: String = "liora",
    ): AutoMixDecision {
        if (a.trackId == b.trackId) {
            return AutoMixDecision.Unavailable("AutoMix necesita dos canciones distintas")
        }
        if (fromRevision.isBlank() || toRevision.isBlank() || contextKey.isBlank()) {
            return AutoMixDecision.Unavailable("Faltan revisiones vigentes de los archivos")
        }
        if (a.durationUs < 500_000 || b.durationUs < 2_500_000) {
            return AutoMixDecision.Unavailable(
                "Las canciones son demasiado cortas para una transición segura",
            )
        }

        val audibleEndA = AutoMixAudibleEndDetector.audibleEndUs(a)
        val compatibility = compatibility(a, b)
        val maxOverlap = minOf(TARGET_AUTOMIX_LEAD_US, audibleEndA, b.durationUs - 2_000_000L)
        if (maxOverlap < 500_000L) {
            return AutoMixDecision.Unavailable("B no tiene cola suficiente para una transición segura")
        }
        val energyA = median(a.energyEnvelope)
        val energyB = median(b.energyEnvelope)
        val strategy = when {
            maxOverlap < 1_500_000L -> AutoMixStrategy.SIMPLE_FADE
            compatibility.total < 0.34 || compatibility.tempo < 0.12 ->
                AutoMixStrategy.SIMPLE_FADE
            energyRise(energyA, energyB) > 0.18 && compatibility.total >= 0.42 ->
                AutoMixStrategy.FILTER_RISE
            energyRise(energyA, energyB) < -0.18 && compatibility.total >= 0.42 ->
                AutoMixStrategy.SMOOTH_MELT
            compatibility.timbre >= 0.66 && compatibility.total >= 0.50 ->
                AutoMixStrategy.BASS_SWAP
            compatibility.total >= 0.42 -> AutoMixStrategy.FREE_OVERLAP
            else -> AutoMixStrategy.SIMPLE_FADE
        }
        val overlap = TARGET_AUTOMIX_LEAD_US.coerceIn(500_000L, maxOverlap)
        val cueA = min(audibleEndA - overlap, 3_600_000_000L).coerceAtLeast(0L)
        val lanes = compensateVolume(recipe(strategy, a, b), a, b)
        val transition = TrackTransition(
            a.trackId,
            b.trackId,
            fromRevision,
            toRevision,
            contextKey,
            TransitionSource.AUTO,
            presetFor(strategy),
            cueA,
            0,
            overlap,
            1.0,
            lanes,
        )
        return try {
            val preview = transition.compile(a.durationUs, b.durationUs)
            AutoMixDecision.Ready(
                AutoMixPlan(
                    transition = transition,
                    preview = preview,
                    strategy = strategy,
                    compatibility = compatibility,
                    usedBeatSync = false,
                    beatIntervals = null,
                    reasons = listOf(
                        "No se fuerza beatmatch: Liora aún no mide beats fiables",
                        when (strategy) {
                            AutoMixStrategy.BASS_SWAP ->
                                "El balance espectral permite intercambiar el bajo sin vaciar ambas canciones"
                            AutoMixStrategy.FILTER_RISE ->
                                "La energía de B sube; el filtro abre su espectro de forma progresiva"
                            AutoMixStrategy.SMOOTH_MELT ->
                                "La energía desciende; A cede medios y agudos con curvas largas"
                            AutoMixStrategy.FREE_OVERLAP ->
                                "La compatibilidad permite un overlap libre con ganancia no lineal y EQ moderado"
                            AutoMixStrategy.SIMPLE_FADE ->
                                "La receta compleja puntuó peor; se eligió el fallback conservador"
                            else -> error("unreachable")
                        },
                    ),
                ),
            )
        } catch (failure: IllegalArgumentException) {
            AutoMixDecision.Unavailable(
                failure.message ?: "No hay audio suficiente para la transición",
            )
        }
    }

    fun compatibility(a: TrackAnalysis, b: TrackAnalysis): AutoMixCompatibility {
        val tempo = if (validBpm(a) && validBpm(b)) {
            val relative = abs(a.bpm!! - b.bpm!!) / max(a.bpm, b.bpm)
            (1.0 - relative / 0.25).coerceIn(0.0, 1.0)
        } else {
            0.35
        }
        // Sin tonalidad medida no se inventa compatibilidad armónica.
        val key = 0.50
        val loudness = if (
            a.loudnessDb?.isFinite() == true && b.loudnessDb?.isFinite() == true
        ) {
            (1.0 - abs(a.loudnessDb!! - b.loudnessDb!!) / 12.0).coerceIn(0.0, 1.0)
        } else {
            0.50
        }
        val energy = ratioSimilarity(median(a.energyEnvelope), median(b.energyEnvelope))
        // Las envolventes low/mid/high reales dan una huella tímbrica estable
        // para decidir si los instrumentos pueden solaparse o necesitan filtro.
        val timbre = spectralSimilarity(a, b)
        val total = (
            tempo * 0.30 + key * 0.23 + loudness * 0.16 +
                energy * 0.14 + timbre * 0.17
            ).coerceIn(0.0, 1.0)
        return AutoMixCompatibility(total, tempo, key, loudness, energy, timbre)
    }

    private fun compensateVolume(
        lanes: List<TransitionLane>,
        a: TrackAnalysis,
        b: TrackAnalysis,
    ): List<TransitionLane> {
        val dbA = a.loudnessDb
        val dbB = b.loudnessDb
        if (dbA?.isFinite() != true || dbB?.isFinite() != true) return lanes
        // Deliberadamente contenido: el limitador sigue siendo la red final,
        // pero AutoMix no debe hacerlo trabajar en cada cruce.
        val gain = 10.0.pow(((dbA - dbB) / 20.0)).coerceIn(0.82, 1.12)
        return lanes.map { lane ->
            if (lane.parameter != MixParameter.B_GAIN) {
                lane
            } else {
                lane.copy(
                    points = lane.points.map {
                        it.copy(
                            value = (it.value * gain)
                                .coerceIn(MixParameter.B_GAIN.minimum, MixParameter.B_GAIN.maximum),
                        )
                    },
                )
            }
        }
    }

    private fun recipe(
        strategy: AutoMixStrategy,
        a: TrackAnalysis,
        b: TrackAnalysis,
    ): List<TransitionLane> {
        fun point(
            at: Double,
            value: Double,
            curve: CurveType = CurveType.SMOOTH_STEP,
        ) = TransitionPoint(at, value, curve)

        fun bezier(
            at: Double,
            value: Double,
            x1: Double,
            y1: Double,
            x2: Double,
            y2: Double,
        ) = TransitionPoint(at, value, CurveType.BEZIER, x1, y1, x2, y2)

        fun lane(parameter: MixParameter, vararg points: TransitionPoint) =
            TransitionLane(parameter, points.toList())

        fun gains(mid: Double = 0.58, handoff: Double = 0.52): List<TransitionLane> = listOf(
            lane(
                MixParameter.A_GAIN,
                point(0.0, 1.0),
                point(handoff, mid),
                point(1.0, 0.0, CurveType.EASE_OUT),
            ),
            lane(
                MixParameter.B_GAIN,
                point(0.0, 0.0, CurveType.EASE_IN),
                point(handoff, mid),
                point(1.0, 1.0),
            ),
        )

        fun bassSwap(amount: Double = 9.0): List<TransitionLane> = listOf(
            lane(
                MixParameter.A_LOW,
                point(0.0, 0.0),
                point(0.50, -2.0),
                point(1.0, -amount, CurveType.EASE_IN),
            ),
            lane(
                MixParameter.B_LOW,
                point(0.0, -amount),
                point(0.50, -2.0),
                point(1.0, 0.0, CurveType.EASE_OUT),
            ),
        )

        val contrast = (1.0 - spectralSimilarity(a, b)).coerceIn(0.0, 1.0)
        return when (strategy) {
            AutoMixStrategy.SIMPLE_FADE -> listOf(
                lane(
                    MixParameter.A_GAIN,
                    point(0.0, 1.0, CurveType.EASE_OUT),
                    point(1.0, 0.0),
                ),
                lane(
                    MixParameter.B_GAIN,
                    point(0.0, 0.0, CurveType.EASE_IN),
                    point(1.0, 1.0),
                ),
            )
            AutoMixStrategy.FREE_OVERLAP -> gains(0.56, 0.50) + bassSwap(6.0)
            AutoMixStrategy.BEATMATCH_BLEND -> gains(0.58, 0.50) + bassSwap(8.0) + listOf(
                lane(
                    MixParameter.A_MID,
                    point(0.0, 0.0),
                    point(0.50, -1.0),
                    point(1.0, -2.5),
                ),
                lane(
                    MixParameter.B_MID,
                    point(0.0, -2.0),
                    point(0.50, -1.0),
                    point(1.0, 0.0),
                ),
            )
            AutoMixStrategy.BASS_SWAP -> gains(0.56, 0.50) + bassSwap(9.0) + listOf(
                lane(
                    MixParameter.A_HPF,
                    point(0.0, 20.0),
                    point(0.50, 55.0),
                    point(1.0, 190.0, CurveType.EASE_IN),
                ),
                lane(
                    MixParameter.A_HPF_WET,
                    point(0.0, 0.0),
                    point(0.50, 0.15),
                    point(1.0, 0.82),
                ),
                lane(
                    MixParameter.B_LPF,
                    point(0.0, 3200.0),
                    point(0.50, 9000.0),
                    point(1.0, 20_000.0, CurveType.EASE_OUT),
                ),
                lane(
                    MixParameter.B_LPF_WET,
                    point(0.0, 0.72),
                    point(0.50, 0.28),
                    point(1.0, 0.0),
                ),
            )
            AutoMixStrategy.FILTER_RISE -> gains(0.52, 0.50) + listOf(
                lane(
                    MixParameter.A_LOW,
                    point(0.0, 0.0),
                    point(0.50, -3.0),
                    point(1.0, -8.0),
                ),
                lane(
                    MixParameter.B_LOW,
                    point(0.0, -8.0),
                    point(0.50, -2.0),
                    point(1.0, 0.0),
                ),
                lane(
                    MixParameter.A_HPF,
                    point(0.0, 20.0),
                    point(0.50, 70.0),
                    point(1.0, 240.0),
                ),
                lane(
                    MixParameter.A_HPF_WET,
                    point(0.0, 0.0),
                    point(0.50, 0.22),
                    point(1.0, 0.88),
                ),
                lane(
                    MixParameter.B_LPF,
                    point(0.0, 2200.0 + contrast * 1300.0),
                    point(0.50, 8500.0),
                    point(1.0, 20_000.0),
                ),
                lane(
                    MixParameter.B_LPF_WET,
                    point(0.0, 0.85),
                    point(0.50, 0.30),
                    point(1.0, 0.0),
                ),
            )
            AutoMixStrategy.SMOOTH_MELT -> listOf(
                lane(
                    MixParameter.A_GAIN,
                    bezier(0.0, 1.0, 0.28, 0.02, 0.72, 0.82),
                    point(1.0, 0.0),
                ),
                lane(
                    MixParameter.B_GAIN,
                    bezier(0.0, 0.0, 0.18, 0.05, 0.62, 0.96),
                    point(1.0, 1.0),
                ),
                lane(
                    MixParameter.A_MID,
                    point(0.0, 0.0),
                    point(0.55, -1.2),
                    point(1.0, -3.2),
                ),
                lane(
                    MixParameter.A_HIGH,
                    point(0.0, 0.0),
                    point(0.42, -1.0),
                    point(1.0, -4.5),
                ),
                lane(
                    MixParameter.A_LPF,
                    point(0.0, 20_000.0),
                    point(0.58, 9000.0),
                    point(1.0, 2800.0),
                ),
                lane(
                    MixParameter.A_LPF_WET,
                    point(0.0, 0.0),
                    point(0.50, 0.18),
                    point(1.0, 0.72),
                ),
            )
            AutoMixStrategy.ENERGY_SLAM -> listOf(
                lane(
                    MixParameter.A_GAIN,
                    point(0.0, 1.0),
                    point(0.50, 0.92),
                    point(0.75, 0.10),
                    point(1.0, 0.0),
                ),
                lane(
                    MixParameter.B_GAIN,
                    point(0.0, 0.0),
                    point(0.50, 0.08),
                    point(0.75, 0.96),
                    point(1.0, 1.0),
                ),
            ) + bassSwap(10.0) + listOf(
                lane(
                    MixParameter.A_HPF,
                    point(0.0, 20.0),
                    point(0.50, 55.0),
                    point(0.75, 260.0),
                    point(1.0, 320.0),
                ),
                lane(
                    MixParameter.A_HPF_WET,
                    point(0.0, 0.0),
                    point(0.50, 0.12),
                    point(0.75, 0.92),
                    point(1.0, 1.0),
                ),
            )
        }
    }

    private fun presetFor(strategy: AutoMixStrategy) = when (strategy) {
        AutoMixStrategy.BEATMATCH_BLEND,
        AutoMixStrategy.FREE_OVERLAP -> MixPreset.BLEND
        AutoMixStrategy.BASS_SWAP -> MixPreset.WAVE
        AutoMixStrategy.FILTER_RISE -> MixPreset.RISE
        AutoMixStrategy.SMOOTH_MELT -> MixPreset.MELT
        AutoMixStrategy.ENERGY_SLAM -> MixPreset.SLAM
        AutoMixStrategy.SIMPLE_FADE -> MixPreset.FADE
    }

    private fun energyRise(a: Float?, b: Float?): Double {
        if (a == null || b == null || max(a, b) <= 1e-9f) return 0.0
        return ((b - a) / max(a, b)).toDouble().coerceIn(-1.0, 1.0)
    }

    private fun validBpm(track: TrackAnalysis) =
        track.bpm?.let { it.isFinite() && it > 0 } == true

    private fun spectralProfile(track: TrackAnalysis): DoubleArray {
        val values = doubleArrayOf(
            median(track.lowEnergy)?.toDouble() ?: 1.0,
            median(track.midEnergy)?.toDouble() ?: 1.0,
            median(track.highEnergy)?.toDouble() ?: 1.0,
        )
        val sum = values.sum().takeIf { it.isFinite() && it > 1e-12 } ?: 3.0
        return DoubleArray(3) { values[it] / sum }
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
