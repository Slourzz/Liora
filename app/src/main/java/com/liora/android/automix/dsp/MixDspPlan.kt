package com.liora.android.automix.dsp

import com.liora.android.automix.engine.MixTimeline
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sqrt

data class DeckDspConfiguration(
    val eq: EqConfiguration? = null,
    val filterSlopeDbPerOctave: Int = 12,
    val highPassQ: Double = sqrt(0.5),
    val lowPassQ: Double = sqrt(0.5),
    val echoBpm: Double? = null,
) {
    init {
        require(filterSlopeDbPerOctave == 12 || filterSlopeDbPerOctave == 24)
        require(highPassQ.isFinite() && highPassQ in 0.25..4.0)
        require(lowPassQ.isFinite() && lowPassQ in 0.25..4.0)
        require(echoBpm == null || (echoBpm.isFinite() && echoBpm in 40.0..240.0))
    }
}

class MixDspPlan(
    val a: DeckDspConfiguration = DeckDspConfiguration(),
    val b: DeckDspConfiguration = DeckDspConfiguration(),
    lanes: List<FrameLane> = emptyList(),
    val lookAheadMs: Double = 5.0,
    val ceilingDb: Double = -1.0,
    val releaseMs: Double = 80.0,
) {
    private val lanes = arrayOfNulls<FrameLane>(MixParameter.entries.size)

    init {
        require(lookAheadMs.isFinite() && lookAheadMs in 1.0..20.0)
        require(ceilingDb.isFinite() && ceilingDb in -12.0..-0.1)
        require(releaseMs.isFinite() && releaseMs in 5.0..1000.0)
        for (lane in lanes) {
            require(this.lanes[lane.parameter.ordinal] == null) {
                "Una sola automatización por parámetro"
            }
            this.lanes[lane.parameter.ordinal] = lane
        }
        val eqA = listOf(MixParameter.A_LOW, MixParameter.A_MID, MixParameter.A_HIGH)
        val eqB = listOf(MixParameter.B_LOW, MixParameter.B_MID, MixParameter.B_HIGH)
        require(a.eq != null || eqA.none { this.lanes[it.ordinal] != null }) {
            "Activa EQ A para automatizar sus bandas"
        }
        require(b.eq != null || eqB.none { this.lanes[it.ordinal] != null }) {
            "Activa EQ B para automatizar sus bandas"
        }
    }

    fun value(parameter: MixParameter, frame: Long): Double =
        lanes[parameter.ordinal]?.valueAt(frame) ?: parameter.defaultValue

    fun hasAutomation(parameter: MixParameter): Boolean =
        lanes[parameter.ordinal] != null

    companion object {
        /** Fixture de laboratorio con tiempo explícito, no detección de beats. */
        fun laboratory(timeline: MixTimeline): MixDspPlan {
            val start = timeline.transitionStartFrame
            val end = start + timeline.transitionFrames
            fun lane(parameter: MixParameter, from: Double, to: Double) = FrameLane(
                parameter,
                listOf(
                    FramePoint(start, from, CurveType.SMOOTH_STEP),
                    FramePoint(end, to),
                ),
            )
            return MixDspPlan(
                DeckDspConfiguration(EqConfiguration()),
                DeckDspConfiguration(EqConfiguration()),
                listOf(
                    lane(MixParameter.A_GAIN, 1.0, 0.0),
                    lane(MixParameter.B_GAIN, 0.0, 1.0),
                    lane(MixParameter.A_LOW, 0.0, -18.0),
                    lane(MixParameter.B_LOW, -18.0, 0.0),
                    lane(MixParameter.A_LPF, 18_000.0, 1_800.0),
                    lane(MixParameter.A_LPF_WET, 0.0, 1.0),
                    lane(MixParameter.B_HPF, 500.0, 20.0),
                    lane(MixParameter.B_HPF_WET, 1.0, 0.0),
                    lane(MixParameter.B_LPF, 1_600.0, 18_000.0),
                    lane(MixParameter.B_LPF_WET, 1.0, 0.0),
                ),
            )
        }
    }
}

private class SmoothedValue(rate: Int) {
    private val step = 1 - exp(-1.0 / (rate * 0.005))
    private var current = 0.0
    private var initialized = false

    fun next(target: Double): Double {
        if (!initialized) {
            current = target
            initialized = true
        } else {
            current += (target - current) * step
        }
        if (abs(target - current) < 1e-12) current = target
        return current
    }
}

/**
 * Estado por deck en el hilo de render. Los parámetros se evalúan sobre el
 * reloj común del contenido; los coeficientes de filtro rampan cada 32
 * muestras, independientemente de los bloques del códec o del render.
 */
class DeckDsp(
    private val rate: Int,
    private val config: DeckDspConfiguration,
    private val plan: MixDspPlan,
    deckA: Boolean,
) {
    private val eq = config.eq?.let { ThreeBandEq(rate, it) }
    private val hp = FilterCascade(config.filterSlopeDbPerOctave)
    private val lp = FilterCascade(config.filterSlopeDbPerOctave)
    private val echo = config.echoBpm?.let { BeatSyncedEcho(rate, it) }
    private val parameters = if (deckA) {
        arrayOf(
            MixParameter.A_GAIN, MixParameter.A_LOW, MixParameter.A_MID,
            MixParameter.A_HIGH, MixParameter.A_HPF, MixParameter.A_LPF,
            MixParameter.A_HPF_WET, MixParameter.A_LPF_WET, MixParameter.A_ECHO_SEND,
        )
    } else {
        arrayOf(
            MixParameter.B_GAIN, MixParameter.B_LOW, MixParameter.B_MID,
            MixParameter.B_HIGH, MixParameter.B_HPF, MixParameter.B_LPF,
            MixParameter.B_HPF_WET, MixParameter.B_LPF_WET, MixParameter.B_ECHO_SEND,
        )
    }
    private val gains = Array(7) { SmoothedValue(rate) }
    private var first = true
    var invalidSamples = 0L
        private set

    fun processFrame(data: FloatArray, offset: Int, frame: Long) {
        val gain = gains[0].next(plan.value(parameters[0], frame))
        val low = gains[1].next(10.0.pow(plan.value(parameters[1], frame) / 20))
        val mid = gains[2].next(10.0.pow(plan.value(parameters[2], frame) / 20))
        val high = gains[3].next(10.0.pow(plan.value(parameters[3], frame) / 20))
        val hpWet = gains[4].next(plan.value(parameters[6], frame))
        val lpWet = gains[5].next(plan.value(parameters[7], frame))
        val echoSend = gains[6].next(plan.value(parameters[8], frame))
        if (first || frame % 32 == 0L) {
            hp.configure(
                FilterKind.HIGH_PASS,
                rate,
                plan.value(parameters[4], frame).coerceAtMost(rate * 0.45),
                config.highPassQ,
                if (first) 0 else 32,
            )
            lp.configure(
                FilterKind.LOW_PASS,
                rate,
                plan.value(parameters[5], frame).coerceAtMost(rate * 0.45),
                config.lowPassQ,
                if (first) 0 else 32,
            )
            first = false
        }
        hp.advance()
        lp.advance()

        var outL = 0.0
        var outR = 0.0
        for (channel in 0..1) {
            val raw = data[offset + channel]
            var value = if (raw.isFinite()) {
                raw.toDouble()
            } else {
                invalidSamples++
                0.0
            }
            if (eq != null) value = eq.process(value, channel, low, mid, high)
            val highPassed = hp.process(value, channel)
            value += (highPassed - value) * hpWet
            val lowPassed = lp.process(value, channel)
            value += (lowPassed - value) * lpWet
            if (channel == 0) outL = value else outR = value
        }

        if (echo != null) {
            val (echoL, echoR) = echo.process(outL, outR, echoSend)
            outL = echoL
            outR = echoR
        }

        data[offset] = (outL * gain).toFloat()
        data[offset + 1] = (outR * gain).toFloat()
        check(data[offset].isFinite() && data[offset + 1].isFinite()) { "El DSP produjo PCM no finito" }
    }
}
