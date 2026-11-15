package com.liora.android.automix.dsp

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Limitador estéreo enlazado por pico de muestra, con ataque lineal
 * programado antes de cada pico y release exponencial. Sin clipping duro,
 * normalización ni makeup gain. No es un limitador certificado de true peak.
 */
class LookAheadLimiter(
    val sampleRate: Int,
    val lookAheadFrames: Int = sampleRate / 200,
    ceilingDb: Double = -1.0,
    releaseMs: Double = 80.0,
) {
    init {
        require(sampleRate in 8000..192_000 && lookAheadFrames in 1..sampleRate / 20)
        require(ceilingDb.isFinite() && ceilingDb in -12.0..-0.1)
        require(releaseMs.isFinite() && releaseMs in 5.0..1000.0)
    }

    val ceiling = 10.0.pow(ceilingDb / 20)
    private val size = lookAheadFrames + 1
    private val left = FloatArray(size)
    private val right = FloatArray(size)
    private val envelope = DoubleArray(size) { 1.0 }
    private val release = 1 - exp(-1.0 / (sampleRate * releaseMs / 1000))
    private var pushed = 0L
    private var gain = 1.0

    var outputLeft = 0f
        private set
    var outputRight = 0f
        private set
    var limitedFrames = 0L
        private set
    var maxReductionDb = 0.0
        private set

    fun push(l: Float, r: Float): Boolean {
        require(l.isFinite() && r.isFinite())
        val index = (pushed % size).toInt()
        left[index] = l
        right[index] = r
        envelope[index] = 1.0
        val peak = max(abs(l.toDouble()), abs(r.toDouble()))
        if (peak > ceiling) {
            val required = ceiling / peak
            val available = min(pushed, lookAheadFrames.toLong()).toInt()
            for (distance in 0..available) {
                val slot = (index - distance + size) % size
                val allowed = required + (1 - required) * distance / lookAheadFrames
                envelope[slot] = min(envelope[slot], allowed)
            }
        }
        pushed++
        if (pushed <= lookAheadFrames) return false
        val read = ((pushed - 1 - lookAheadFrames) % size).toInt()
        gain = min(envelope[read], gain + (1 - gain) * release)
        if (gain < 0.999999) {
            limitedFrames++
            maxReductionDb = max(maxReductionDb, -20 * log10(gain.coerceAtLeast(1e-20)))
        }
        outputLeft = (left[read] * gain).toFloat()
        outputRight = (right[read] * gain).toFloat()
        return true
    }
}
