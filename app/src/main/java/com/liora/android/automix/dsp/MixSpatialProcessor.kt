package com.liora.android.automix.dsp

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Misma matemática psicoacústica de SpatialAudioProcessor aplicada
 * directamente sobre buffers FloatArray estéreo intercalados.
 */
class MixSpatialProcessor(sampleRate: Int) {
    private val delaySamples = (sampleRate * DELAY_MS / 1000f)
        .roundToInt()
        .coerceAtLeast(1)
    private val delayLeft = FloatArray(delaySamples)
    private val delayRight = FloatArray(delaySamples)
    private var delayIndex = 0
    private var lowpassLeft = 0f
    private var lowpassRight = 0f
    private var wasEnabled = false

    fun process(pcm: FloatArray, frames: Int, enabled: Boolean) {
        if (!enabled) {
            if (wasEnabled) reset()
            return
        }
        wasEnabled = true
        for (i in 0 until frames) {
            val left = pcm[i * 2]
            val right = pcm[i * 2 + 1]

            val mid = (left + right) * 0.5f
            val side = (left - right) * 0.5f * WIDTH_GAIN
            val widenedLeft = mid + side
            val widenedRight = mid - side

            val delayedOppositeForLeft = delayRight[delayIndex]
            val delayedOppositeForRight = delayLeft[delayIndex]
            delayLeft[delayIndex] = widenedLeft
            delayRight[delayIndex] = widenedRight

            lowpassLeft += LOWPASS_COEFF * (delayedOppositeForLeft - lowpassLeft)
            lowpassRight += LOWPASS_COEFF * (delayedOppositeForRight - lowpassRight)

            val mixedLeft = (widenedLeft + lowpassLeft * CROSSFEED_GAIN) * OUTPUT_GAIN
            val mixedRight = (widenedRight + lowpassRight * CROSSFEED_GAIN) * OUTPUT_GAIN

            pcm[i * 2] = softLimit(mixedLeft)
            pcm[i * 2 + 1] = softLimit(mixedRight)

            delayIndex++
            if (delayIndex == delaySamples) delayIndex = 0
        }
    }

    private fun reset() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        wasEnabled = false
    }

    private fun softLimit(value: Float): Float {
        val magnitude = abs(value)
        if (magnitude <= LIMIT_START) return value
        val over = magnitude - LIMIT_START
        val compressed = LIMIT_START + over / (1f + over / LIMIT_KNEE)
        return if (value < 0f) -compressed else compressed
    }

    private companion object {
        const val WIDTH_GAIN = 2.5f
        const val OUTPUT_GAIN = 0.82f
        const val CROSSFEED_GAIN = 0.2f
        const val LOWPASS_COEFF = 0.3f
        const val DELAY_MS = 15f
        const val LIMIT_START = 0.88f
        const val LIMIT_KNEE = 0.12f
    }
}