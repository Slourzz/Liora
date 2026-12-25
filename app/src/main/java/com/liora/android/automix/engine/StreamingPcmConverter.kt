package com.liora.android.automix.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/**
 * Conversor de frecuencia de muestreo en streaming, 64 taps y 1024 fases,
 * con ventana sinc. Corre en el hilo del decodificador, nunca en el de render.
 * Mismo rate hace bypass. Mono se duplica a estéreo; multichannel se rechaza.
 * Cambia la frecuencia de muestreo, no el tempo ni el tono.
 */
class StreamingPcmConverter(
    private val inputRate: Int,
    private val channels: Int,
    private val outputRate: Int,
    private val discardOutputFrames: Long = 0,
    private val inputStartFrame: Long = 0,
    private val emit: (FloatArray, Int) -> Unit,
) {
    init {
        require(inputRate in 8000..192_000 && outputRate in 8000..192_000 && channels in 1..2)
        require(discardOutputFrames >= 0)
        require(inputStartFrame in 0..inputRate * 3600L)
        require(discardOutputFrames >= (inputStartFrame * outputRate + inputRate - 1) / inputRate)
    }

    private val half = 32
    private val history = FloatArray(256)
    private val output = FloatArray(1024)
    private var filled = 0
    private var inputFrames = inputStartFrame
    private var outputFrames = (inputStartFrame * outputRate + inputRate - 1) / inputRate
    private var finished = false
    private val table = if (inputRate == outputRate) {
        emptyArray()
    } else {
        Array(1024) { phase ->
            val fraction = phase / 1024.0
            val cutoff = min(1.0, outputRate.toDouble() / inputRate) * 0.94
            val coefficients = FloatArray(64) { tap ->
                val x = tap - half + 1 - fraction
                val z = x * cutoff
                val sinc = if (abs(z) < 1e-12) 1.0 else sin(PI * z) / (PI * z)
                val window = 0.42 + 0.5 * cos(PI * x / half) + 0.08 * cos(2 * PI * x / half)
                (cutoff * sinc * window).toFloat()
            }
            val sum = coefficients.sum()
            for (i in coefficients.indices) coefficients[i] /= sum
            coefficients
        }
    }

    fun accept(samples: FloatArray, count: Int) {
        check(!finished)
        require(count in 0..samples.size && count % channels == 0)
        for (i in 0 until count step channels) {
            val l = samples[i]
            val r = samples[i + channels - 1]
            require(l.isFinite() && r.isFinite())
            if (inputRate == outputRate) {
                if (outputFrames >= discardOutputFrames) send(l, r)
                inputFrames++
                outputFrames++
            } else {
                val index = (inputFrames and 127).toInt() * 2
                history[index] = l
                history[index + 1] = r
                inputFrames++
                while (floor(outputFrames.toDouble() * inputRate / outputRate).toLong() + half < inputFrames) {
                    interpolate()
                }
            }
        }
    }

    fun finish() {
        check(!finished)
        finished = true
        if (inputRate != outputRate) {
            val total = (inputFrames * outputRate + inputRate - 1) / inputRate
            while (outputFrames < total) interpolate()
        }
        if (filled > 0) {
            emit(output, filled)
            filled = 0
        }
    }

    private fun interpolate() {
        // Conserva la fase absoluta y todo el historial, pero no convoluciona
        // PCM que un cue descartaría de inmediato.
        if (outputFrames < discardOutputFrames) {
            outputFrames++
            return
        }
        val position = outputFrames.toDouble() * inputRate / outputRate
        val center = floor(position).toLong()
        val phase = ((position - center) * 1024).toInt().coerceIn(0, 1023)
        var l = 0f
        var r = 0f
        for (tap in 0 until 64) {
            val frame = center - half + 1 + tap
            if (frame in inputStartFrame until inputFrames) {
                val index = (frame and 127).toInt() * 2
                val weight = table[phase][tap]
                l += history[index] * weight
                r += history[index + 1] * weight
            }
        }
        send(l, r)
        outputFrames++
    }

    private fun send(l: Float, r: Float) {
        output[filled * 2] = l
        output[filled * 2 + 1] = r
        filled++
        if (filled == 512) {
            emit(output, filled)
            filled = 0
        }
    }
}
