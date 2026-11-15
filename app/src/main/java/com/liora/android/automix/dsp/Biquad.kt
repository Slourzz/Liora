package com.liora.android.automix.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class FilterKind { LOW_PASS, HIGH_PASS }

/**
 * RBJ/W3C Audio EQ Cookbook. Coeficientes y estado en `Double`; PCM en
 * `Float`. Los cambios de control se interpolan durante un número fijo de
 * muestras, no durante un bloque de render.
 */
class Biquad {
    private val current = doubleArrayOf(1.0, 0.0, 0.0, 0.0, 0.0)
    private val target = current.copyOf()
    private val step = DoubleArray(5)
    private val z1 = DoubleArray(2)
    private val z2 = DoubleArray(2)
    private var remaining = 0

    fun configure(kind: FilterKind, rate: Int, hz: Double, q: Double, rampFrames: Int = 0) {
        require(rate in 8000..192_000 && hz.isFinite() && hz > 0 && hz < rate * 0.5)
        require(q.isFinite() && q in 0.25..4.0 && rampFrames >= 0)
        val w = 2 * PI * hz / rate
        val cosine = cos(w)
        val alpha = sin(w) / (2 * q)
        val divisor = 1 + alpha
        if (kind == FilterKind.LOW_PASS) {
            target[0] = (1 - cosine) * 0.5 / divisor
            target[1] = (1 - cosine) / divisor
        } else {
            target[0] = (1 + cosine) * 0.5 / divisor
            target[1] = -(1 + cosine) / divisor
        }
        target[2] = target[0]
        target[3] = -2 * cosine / divisor
        target[4] = (1 - alpha) / divisor
        remaining = rampFrames
        for (i in 0..4) {
            if (rampFrames == 0) current[i] = target[i]
            else step[i] = (target[i] - current[i]) / rampFrames
        }
    }

    fun advance() {
        if (remaining > 0) {
            remaining--
            for (i in 0..4) {
                current[i] = if (remaining == 0) target[i] else current[i] + step[i]
            }
        }
    }

    fun process(input: Double, channel: Int): Double {
        val output = current[0] * input + z1[channel]
        z1[channel] = current[1] * input - current[3] * output + z2[channel]
        z2[channel] = current[2] * input - current[4] * output
        // Evita aritmética subnormal en colas silenciosas largas.
        if (abs(z1[channel]) < 1e-25) z1[channel] = 0.0
        if (abs(z2[channel]) < 1e-25) z2[channel] = 0.0
        return output
    }
}

class FilterCascade(val slopeDbPerOctave: Int) {
    init {
        require(slopeDbPerOctave == 12 || slopeDbPerOctave == 24)
    }

    private val stages = Array(slopeDbPerOctave / 12) { Biquad() }

    fun configure(kind: FilterKind, rate: Int, hz: Double, q: Double, rampFrames: Int = 0) {
        for (stage in stages) stage.configure(kind, rate, hz, q, rampFrames)
    }

    fun advance() {
        for (stage in stages) stage.advance()
    }

    fun process(input: Double, channel: Int): Double {
        var value = input
        for (stage in stages) value = stage.process(value, channel)
        return value
    }
}

data class EqConfiguration(
    val lowMidCrossoverHz: Double = 320.0,
    val midHighCrossoverHz: Double = 3200.0,
    val slopeDbPerOctave: Int = 24,
) {
    init {
        require(lowMidCrossoverHz.isFinite() && midHighCrossoverHz.isFinite())
        require(lowMidCrossoverHz >= 20 && midHighCrossoverHz > lowMidCrossoverHz)
        require(slopeDbPerOctave == 12 || slopeDbPerOctave == 24)
    }
}

/**
 * Split Linkwitz-Riley de tres vías. La banda baja recibe la compensación de
 * fase del segundo cruce. Ganancias unidad dan magnitud plana, no un bypass
 * idéntico bit a bit: la fase del all-pass forma parte del EQ activo.
 */
class ThreeBandEq(rate: Int, config: EqConfiguration) {
    private val low = FilterCascade(config.slopeDbPerOctave)
    private val upper = FilterCascade(config.slopeDbPerOctave)
    private val mid = FilterCascade(config.slopeDbPerOctave)
    private val high = FilterCascade(config.slopeDbPerOctave)
    private val lowPhaseLp = FilterCascade(config.slopeDbPerOctave)
    private val lowPhaseHp = FilterCascade(config.slopeDbPerOctave)
    private val sign = if (config.slopeDbPerOctave == 12) -1.0 else 1.0

    init {
        require(config.midHighCrossoverHz < rate * 0.45)
        val q = if (config.slopeDbPerOctave == 12) 0.5 else sqrt(0.5)
        low.configure(FilterKind.LOW_PASS, rate, config.lowMidCrossoverHz, q)
        upper.configure(FilterKind.HIGH_PASS, rate, config.lowMidCrossoverHz, q)
        mid.configure(FilterKind.LOW_PASS, rate, config.midHighCrossoverHz, q)
        high.configure(FilterKind.HIGH_PASS, rate, config.midHighCrossoverHz, q)
        lowPhaseLp.configure(FilterKind.LOW_PASS, rate, config.midHighCrossoverHz, q)
        lowPhaseHp.configure(FilterKind.HIGH_PASS, rate, config.midHighCrossoverHz, q)
    }

    fun process(
        input: Double,
        channel: Int,
        lowGain: Double,
        midGain: Double,
        highGain: Double,
    ): Double {
        val lo = low.process(input, channel)
        val up = upper.process(input, channel) * sign
        val alignedLow = lowPhaseLp.process(lo, channel) +
            sign * lowPhaseHp.process(lo, channel)
        return alignedLow * lowGain +
            mid.process(up, channel) * midGain +
            sign * high.process(up, channel) * highGain
    }
}
