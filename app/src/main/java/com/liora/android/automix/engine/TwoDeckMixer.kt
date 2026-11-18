package com.liora.android.automix.engine

import android.util.Log
import com.liora.android.automix.dsp.DeckDsp
import com.liora.android.automix.dsp.LookAheadLimiter
import com.liora.android.automix.dsp.MixDspPlan
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class TwoDeckMixer(
    val a: PcmRingBuffer,
    val b: PcmRingBuffer,
    val timeline: MixTimeline,
    val blockFrames: Int = 512,
    dspPlan: MixDspPlan? = null,
) {
    init {
        require(blockFrames in 1..8192)
    }

    private val scratchA = FloatArray(blockFrames * 2)
    private val scratchB = FloatArray(blockFrames * 2)
    private val dspA = dspPlan?.let { DeckDsp(timeline.sampleRate, it.a, it, true) }
    private val dspB = dspPlan?.let { DeckDsp(timeline.sampleRate, it.b, it, false) }
    private val limiter = dspPlan?.let {
        LookAheadLimiter(
            timeline.sampleRate,
            (timeline.sampleRate * it.lookAheadMs / 1000.0).roundToInt(),
            it.ceilingDb,
            it.releaseMs,
        )
    }
    private val raw = FloatArray(blockFrames * 2)
    private var rawOffset = 0
    private var rawCount = 0
    private var sourceFrame = 0L

    val limitedFrames: Long get() = limiter?.limitedFrames ?: 0L
    val maxReductionDb: Double get() = limiter?.maxReductionDb ?: 0.0
    val dspLatencyFrames: Int get() = limiter?.lookAheadFrames ?: 0

    var frame = 0L
        private set
    var guardedSamples = 0L
        private set
    var error: String? = null
        private set

    fun render(output: FloatArray, requestedFrames: Int = blockFrames): Int {
        require(requestedFrames in 1..blockFrames && output.size >= requestedFrames * 2)
        if (frame >= timeline.endFrame || error != null) return -1
        if (limiter == null) {
            val count = renderRaw(output, requestedFrames)
            if (count > 0) frame += count
            return count
        }
        var emitted = 0
        while (emitted < requestedFrames && frame + emitted < timeline.endFrame) {
            var l = 0f
            var r = 0f
            if (rawOffset >= rawCount && sourceFrame < timeline.endFrame) {
                rawCount = renderRaw(raw, blockFrames)
                rawOffset = 0
                if (rawCount <= 0) break
            }
            if (rawOffset < rawCount) {
                l = raw[rawOffset * 2]
                r = raw[rawOffset * 2 + 1]
                rawOffset++
            }
            if (limiter.push(l, r)) {
                output[emitted * 2] = limiter.outputLeft
                output[emitted * 2 + 1] = limiter.outputRight
                emitted++
            }
        }
        frame += emitted
        return if (emitted == 0 && error != null) -1 else emitted
    }

    private fun renderRaw(output: FloatArray, requestedFrames: Int): Int {
        val count = minOf(requestedFrames.toLong(), timeline.endFrame - sourceFrame).toInt()
        val aCount = (timeline.aFrames - sourceFrame).coerceIn(0, count.toLong()).toInt()
        val bOffset = (timeline.transitionStartFrame - sourceFrame).coerceIn(0, count.toLong()).toInt()
        val bCount = count - bOffset
        if (!ready(a, aCount) || !ready(b, bCount)) return if (error == null) 0 else -1

        a.read(scratchA, 0, aCount)
        b.read(scratchB, bOffset, bCount)

        val fadeOutTailFrames = (timeline.sampleRate / 20).coerceAtLeast(1)

        for (i in 0 until count) {
            val position = sourceFrame + i
            if (i < aCount) dspA?.processFrame(scratchA, i * 2, position)
            if (i >= bOffset) dspB?.processFrame(scratchB, i * 2, position)

            val progress = (
                    (position - timeline.transitionStartFrame).toDouble() / timeline.transitionFrames
                    ).coerceIn(0.0, 1.0).toFloat()

            // Cierre limpio al final de la pista A sin afectar el arranque
            val framesLeftInA = (timeline.aFrames - position).coerceAtLeast(0L)
            val tailSafety = if (framesLeftInA < fadeOutTailFrames) {
                (framesLeftInA.toFloat() / fadeOutTailFrames.toFloat()).coerceIn(0f, 1f)
            } else {
                1f
            }

            // A arranca limpio al 100% (sin pausa) y va bajando; B entra suave con sin()
            val aEnvelope = cos(progress * Math.PI / 2.0).toFloat() * tailSafety
            val bEnvelope = sin(progress * Math.PI / 2.0).toFloat()

            val equalPowerBoost = 1.0f + 0.12f * sin(progress * Math.PI).toFloat()
            val gain = timeline.masterGain * equalPowerBoost

            for (channel in 0..1) {
                val j = i * 2 + channel
                val left = if (i < aCount) scratchA[j] else 0f
                val right = if (i >= bOffset) scratchB[j] else 0f
                val mixed = (left * aEnvelope + right * bEnvelope) * gain
                if (limiter == null) {
                    if (!mixed.isFinite() || mixed < -1f || mixed > 1f) guardedSamples++
                    output[j] = if (mixed.isFinite()) mixed.coerceIn(-1f, 1f) else 0f
                } else {
                    check(mixed.isFinite()) { "La suma DSP produjo PCM no finito" }
                    output[j] = mixed
                }
            }
        }
        sourceFrame += count
        if (limiter != null) {
            guardedSamples = (dspA?.invalidSamples ?: 0) + (dspB?.invalidSamples ?: 0)
        }
        return count
    }

    private fun ready(source: PcmRingBuffer, frames: Int): Boolean {
        if (frames == 0) return true
        source.failure?.let {
            error = it
            return false
        }
        if (source.availableFrames >= frames) return true
        if (source.ended) error = "La fuente terminó antes del punto de salida"
        return false
    }
}