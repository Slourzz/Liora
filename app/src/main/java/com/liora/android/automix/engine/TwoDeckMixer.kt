package com.liora.android.automix.engine

import com.liora.android.automix.dsp.DeckDsp
import com.liora.android.automix.dsp.LookAheadLimiter
import com.liora.android.automix.dsp.MixDspPlan
import com.liora.android.automix.dsp.MixParameter
import kotlin.math.roundToInt

/**
 * Overlap indexado por muestra. `render` lo llama exactamente un hilo de
 * salida. Sin relojes por deck, timers de volumen, allocations, IO ni base de
 * datos. Sin DSP se conserva el camino de referencia.
 */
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
    private val customGainA = dspPlan?.hasAutomation(MixParameter.A_GAIN) == true
    private val customGainB = dspPlan?.hasAutomation(MixParameter.B_GAIN) == true
    private val limiter = dspPlan?.let {
        LookAheadLimiter(
            timeline.sampleRate,
            (timeline.sampleRate * it.lookAheadMs / 1000).roundToInt(),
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

    /** >0 frames listos, 0 ambos decks siguen en su posición, -1 fin/error. */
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
            // Tras el EOF de la fuente se empujan ceros por el limitador, no
            // más lecturas. El priming se descarta: la duración no cambia.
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
        // Solo se consume cuando AMBAS fuentes pueden cubrir el bloque completo.
        a.read(scratchA, 0, aCount)
        b.read(scratchB, bOffset, bCount)
        for (i in 0 until count) {
            val position = sourceFrame + i
            if (i < aCount) dspA?.processFrame(scratchA, i * 2, position)
            if (i >= bOffset) dspB?.processFrame(scratchB, i * 2, position)
            val progress = (
                (position - timeline.transitionStartFrame).toDouble() / timeline.transitionFrames
                ).coerceIn(0.0, 1.0).toFloat()
            val edge = if (timeline.edgeRampFrames == 0) {
                1f
            } else {
                minOf(
                    1f,
                    position.toFloat() / timeline.edgeRampFrames,
                    (timeline.endFrame - 1 - position).toFloat() / timeline.edgeRampFrames,
                )
            }
            val gain = timeline.masterGain * edge
            // Incluso un corte explícito recibe un micro-ramp en el límite de
            // vida del deck, separado de la receta de volumen del usuario.
            val aEnvelope = if (!customGainA) {
                1f - progress
            } else if (timeline.edgeRampFrames == 0) {
                1f
            } else {
                ((timeline.aFrames - 1 - position).toFloat() / timeline.edgeRampFrames)
                    .coerceIn(0f, 1f)
            }
            val bEnvelope = if (!customGainB) {
                progress
            } else if (timeline.edgeRampFrames == 0) {
                1f
            } else {
                ((position - timeline.transitionStartFrame).toFloat() / timeline.edgeRampFrames)
                    .coerceIn(0f, 1f)
            }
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
