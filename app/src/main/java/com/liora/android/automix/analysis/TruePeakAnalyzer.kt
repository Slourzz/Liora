package com.liora.android.automix.analysis

import kotlin.math.*

/**
 * Analizador de pico verdadero (true peak) con sobresampling 4x y windowed-sinc FIR.
 *
 * Estima el pico inter-muestral de una señal PCM, útil para detectar clipping
 * oculto entre muestras y normalizar la sonoridad de forma segura antes de una
 * transición de AutoMix.
 *
 * No es un medidor certificado BS.1770, pero da una estimación conservadora
 * suficiente para decisiones de mezclado.
 */
class TruePeakAnalyzer(private val channels: Int) {

    private val taps = 24
    private val history = Array(channels) { FloatArray(taps) }
    private val coefficients = Array(3) { phase ->
        val fraction = (phase + 1) / 4.0
        DoubleArray(taps) { tap ->
            val x = tap - (taps / 2 - 1) - fraction
            val sinc = if (abs(x) < 1e-12) 1.0 else sin(PI * x) / (PI * x)
            val window =
                0.42 - 0.5 * cos(2 * PI * tap / (taps - 1)) + 0.08 * cos(4 * PI * tap / (taps - 1))
            sinc * window
        }.also { kernel ->
            val sum = kernel.sum()
            for (i in kernel.indices) kernel[i] /= sum
        }
    }
    private var cursor = 0
    private var peak = 0.0
    private var finished = false

    fun accept(samples: FloatArray, size: Int) {
        check(!finished)
        require(size % channels == 0)
        var index = 0
        while (index < size) {
            for (channel in 0 until channels) {
                val sample = samples[index++]
                peak = max(peak, abs(sample.toDouble()))
                history[channel][cursor] = sample
            }
            interpolateFrame()
        }
    }

    private fun interpolateFrame() {
        // cursor apunta al muestra más nueva; el siguiente slot es la más vieja.
        for (channel in 0 until channels) {
            for (kernel in coefficients) {
                var sum = 0.0
                var at = cursor + 1
                for (tap in 0 until taps) {
                    if (at == taps) at = 0
                    sum += history[channel][at++] * kernel[tap]
                }
                peak = max(peak, abs(sum))
            }
        }
        cursor = (cursor + 1) % taps
    }

    fun finishDb(): Float? {
        if (!finished) {
            repeat(taps) {
                for (channel in 0 until channels) history[channel][cursor] = 0f
                interpolateFrame()
            }
            finished = true
        }
        return peak.takeIf { it > 0 }?.let { (20 * log10(it)).toFloat() }
    }
}
