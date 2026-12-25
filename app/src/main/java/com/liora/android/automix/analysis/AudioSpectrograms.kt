/*
 * Adapted from Orchard / BitChord (AGPL-3.0) for Liora.
 * Copyright (C) 2026 SFG545, Kushagra Singh, and Liora Contributors.
 */
package com.liora.android.automix.analysis

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.ln1p
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object MelSpectrogram {
    const val MELS = 128
    const val SAMPLE_RATE = 22_050.0
    const val HOP = 441
    const val FFT_SIZE = 1024
    const val FRAME_RATE = SAMPLE_RATE / HOP // 50.0 fps

    private const val F_MIN = 30.0
    private const val F_MAX = 11_000.0
    private const val BINS = FFT_SIZE / 2 + 1 // 513

    private val hannWindow = DoubleArray(FFT_SIZE) { i ->
        0.5 - 0.5 * cos(2.0 * PI * i / FFT_SIZE)
    }

    private val melFilterbank: Array<DoubleArray> by lazy { buildSlaneyFilterbank() }

    data class Spectrogram(val values: FloatArray, val frames: Int, val mels: Int = MELS)

    fun compute(samples: FloatArray, sampleRate: Double = SAMPLE_RATE): Spectrogram? {
        if (abs(sampleRate - SAMPLE_RATE) > 1.0 || samples.isEmpty()) return null
        val pad = FFT_SIZE / 2
        if (samples.size <= pad + 1) return null

        val padded = reflectPad(samples, pad)
        val frames = (padded.size - FFT_SIZE) / HOP + 1
        if (frames <= 0) return null

        val values = FloatArray(frames * MELS)
        val re = DoubleArray(FFT_SIZE)
        val im = DoubleArray(FFT_SIZE)
        val mag = DoubleArray(BINS)
        val invSqrtN = 1.0 / sqrt(FFT_SIZE.toDouble()) // torchaudio normalized=True
        val filters = melFilterbank

        for (frame in 0 until frames) {
            val start = frame * HOP
            for (i in 0 until FFT_SIZE) {
                re[i] = padded[start + i] * hannWindow[i]
                im[i] = 0.0
            }
            Radix2Fft.fft(re, im)
            for (b in 0 until BINS) {
                mag[b] = sqrt(re[b] * re[b] + im[b] * im[b]) * invSqrtN
            }
            val rowOffset = frame * MELS
            for (m in 0 until MELS) {
                val weights = filters[m]
                var energy = 0.0
                for (b in 0 until BINS) {
                    val w = weights[b]
                    if (w != 0.0) energy += w * mag[b]
                }
                values[rowOffset + m] = ln1p(1000.0 * energy).toFloat()
            }
        }
        return Spectrogram(values = values, frames = frames, mels = MELS)
    }

    /** Resampler windowed-sinc (Hann-sinc de 16 taps) para evitar aliasing al bajar de frecuencia. */
    fun resample(samples: FloatArray, inputRate: Double, outputRate: Double = SAMPLE_RATE): FloatArray? {
        if (samples.isEmpty() || inputRate <= 0.0 || outputRate <= 0.0) return null
        if (abs(inputRate - outputRate) <= 0.5) return samples

        val ratio = outputRate / inputRate
        val outLen = floor(samples.size * ratio).toInt()
        if (outLen <= 0) return null

        val halfWidth = 8
        val cutoff = min(1.0, ratio)
        val out = FloatArray(outLen)
        val invRatio = 1.0 / ratio

        for (i in 0 until outLen) {
            val center = i * invRatio
            val centerInt = floor(center).toInt()
            val start = max(0, centerInt - halfWidth + 1)
            val end = min(samples.lastIndex, centerInt + halfWidth)
            var sum = 0.0
            var weightSum = 0.0
            for (j in start..end) {
                val x = (j - center) * cutoff
                val sinc = if (abs(x) < 1e-8) 1.0 else sin(PI * x) / (PI * x)
                val winPos = (j - center) / halfWidth
                val window = 0.5 + 0.5 * cos(PI * winPos.coerceIn(-1.0, 1.0))
                val w = sinc * window
                sum += samples[j] * w
                weightSum += w
            }
            out[i] = if (weightSum > 1e-9) (sum / weightSum).toFloat() else 0f
        }
        return out
    }

    private fun buildSlaneyFilterbank(): Array<DoubleArray> {
        fun hzToMel(hz: Double): Double {
            val fSp = 200.0 / 3.0
            val minLogHz = 1000.0
            val minLogMel = minLogHz / fSp
            val logStep = ln(6.4) / 27.0
            return if (hz >= minLogHz) minLogMel + ln(hz / minLogHz) / logStep else hz / fSp
        }

        fun melToHz(mel: Double): Double {
            val fSp = 200.0 / 3.0
            val minLogHz = 1000.0
            val minLogMel = minLogHz / fSp
            val logStep = ln(6.4) / 27.0
            return if (mel >= minLogMel) minLogHz * kotlin.math.exp(logStep * (mel - minLogMel)) else mel * fSp
        }

        val melMin = hzToMel(F_MIN)
        val melMax = hzToMel(F_MAX)
        val melPoints = DoubleArray(MELS + 2) { i ->
            melToHz(melMin + (melMax - melMin) * i / (MELS + 1))
        }
        val fftFreqs = DoubleArray(BINS) { b -> b * SAMPLE_RATE / FFT_SIZE }

        return Array(MELS) { m ->
            val fLeft = melPoints[m]
            val fCenter = melPoints[m + 1]
            val fRight = melPoints[m + 2]
            val enorm = 2.0 / (fRight - fLeft)
            DoubleArray(BINS) { b ->
                val f = fftFreqs[b]
                when {
                    f in fLeft..fCenter && fCenter > fLeft -> ((f - fLeft) / (fCenter - fLeft)) * enorm
                    f in fCenter..fRight && fRight > fCenter -> ((fRight - f) / (fRight - fCenter)) * enorm
                    else -> 0.0
                }
            }
        }
    }

    internal fun reflectPad(input: FloatArray, pad: Int): FloatArray {
        val out = FloatArray(input.size + 2 * pad)
        var pos = 0
        for (i in pad downTo 1) out[pos++] = input[i.coerceAtMost(input.lastIndex)]
        input.copyInto(out, pos)
        pos += input.size
        for (i in 1..pad) out[pos++] = input[(input.lastIndex - i).coerceAtLeast(0)]
        return out
    }
}

object VocalSpectrogram {
    const val CHANNELS = 2
    const val BINS = 2049
    const val SAMPLE_RATE = 44_100.0
    const val HOP = 1024
    const val FFT_SIZE = 4096
    const val FRAME_RATE = SAMPLE_RATE / HOP

    private val hannWindow = DoubleArray(FFT_SIZE) { i ->
        0.5 - 0.5 * cos(2.0 * PI * i / FFT_SIZE)
    }

    data class Spectrogram(val values: FloatArray, val frames: Int, val bins: Int = BINS)

    fun compute(left: FloatArray, right: FloatArray, rate: Double = SAMPLE_RATE): Spectrogram? {
        if (abs(rate - SAMPLE_RATE) > 1.0 || left.isEmpty() || left.size != right.size) return null
        val pad = FFT_SIZE / 2
        if (left.size <= pad + 1) return null

        val paddedChannels = arrayOf(
            MelSpectrogram.reflectPad(left, pad),
            MelSpectrogram.reflectPad(right, pad),
        )
        val frames = (paddedChannels[0].size - FFT_SIZE) / HOP + 1
        if (frames <= 0) return null

        // Layout bin-major [channel][bin][frame] para el tensor [1, 2, 2049, frames]
        val values = FloatArray(CHANNELS * BINS * frames)
        val re = DoubleArray(FFT_SIZE)
        val im = DoubleArray(FFT_SIZE)

        for (channel in 0 until CHANNELS) {
            val source = paddedChannels[channel]
            val channelBase = channel * BINS * frames
            for (frame in 0 until frames) {
                val start = frame * HOP
                for (i in 0 until FFT_SIZE) {
                    re[i] = source[start + i] * hannWindow[i]
                    im[i] = 0.0
                }
                Radix2Fft.fft(re, im)
                // normalized=False: magnitud DFT cruda
                for (bin in 0 until BINS) {
                    values[channelBase + bin * frames + frame] =
                        sqrt(re[bin] * re[bin] + im[bin] * im[bin]).toFloat()
                }
            }
        }
        return Spectrogram(values = values, frames = frames, bins = BINS)
    }
}

private object Radix2Fft {
    fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * PI / len
            val wLenRe = cos(ang)
            val wLenIm = sin(ang)
            val half = len shr 1
            var start = 0
            while (start < n) {
                var wRe = 1.0
                var wIm = 0.0
                for (offset in 0 until half) {
                    val uRe = re[start + offset]
                    val uIm = im[start + offset]
                    val idxOdd = start + offset + half
                    val vRe = re[idxOdd] * wRe - im[idxOdd] * wIm
                    val vIm = re[idxOdd] * wIm + im[idxOdd] * wRe
                    re[start + offset] = uRe + vRe
                    im[start + offset] = uIm + vIm
                    re[idxOdd] = uRe - vRe
                    im[idxOdd] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                start += len
            }
            len = len shl 1
        }
    }
}