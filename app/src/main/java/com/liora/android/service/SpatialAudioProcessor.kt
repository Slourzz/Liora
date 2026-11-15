package com.liora.android.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ensanchamiento estéreo psicoacústico para PCM 16-bit estéreo.
 *
 * Trabaja en el hilo de audio y no reserva memoria dentro de queueInput().
 * Para mono, multicanal o PCM de otra profundidad se declara NOT_SET para que
 * Media3 continúe con su cadena normal sin interrumpir la reproducción.
 */
@OptIn(UnstableApi::class)
class SpatialAudioProcessor : BaseAudioProcessor() {

    @Volatile
    var enabled: Boolean = false

    private var delayLeft = FloatArray(0)
    private var delayRight = FloatArray(0)
    private var delayIndex = 0
    private var lowpassLeft = 0f
    private var lowpassRight = 0f
    private var wasEnabled = false

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount != 2
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }

        val delaySamples = (inputAudioFormat.sampleRate * DELAY_MS / 1000f)
            .roundToInt()
            .coerceAtLeast(1)
        if (delayLeft.size != delaySamples) {
            delayLeft = FloatArray(delaySamples)
            delayRight = FloatArray(delaySamples)
        }
        resetProcessingState()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        val outputBuffer = replaceOutputBuffer(inputBuffer.remaining())
        // Media3 entrega y espera buffers PCM en el orden nativo del dispositivo.
        outputBuffer.order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())

        // El camino apagado conserva exactamente los bytes originales.
        if (!enabled) {
            if (wasEnabled) resetProcessingState()
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        wasEnabled = true
        while (inputBuffer.remaining() >= BYTES_PER_FRAME) {
            val left = inputBuffer.getShort().toInt() / PCM_SCALE
            val right = inputBuffer.getShort().toInt() / PCM_SCALE

            // Matriz Mid/Side: mantiene el centro y aumenta la diferencia lateral.
            val mid = (left + right) * 0.5f
            val side = (left - right) * 0.5f * WIDTH_GAIN
            val widenedLeft = mid + side
            val widenedRight = mid - side

            // El canal opuesto llega 15 ms más tarde y pasa por un low-pass.
            val delayedOppositeForLeft = delayRight[delayIndex]
            val delayedOppositeForRight = delayLeft[delayIndex]
            delayLeft[delayIndex] = widenedLeft
            delayRight[delayIndex] = widenedRight

            lowpassLeft += LOWPASS_COEFF * (delayedOppositeForLeft - lowpassLeft)
            lowpassRight += LOWPASS_COEFF * (delayedOppositeForRight - lowpassRight)

            val mixedLeft = (widenedLeft + lowpassLeft * CROSSFEED_GAIN) * OUTPUT_GAIN
            val mixedRight = (widenedRight + lowpassRight * CROSSFEED_GAIN) * OUTPUT_GAIN

            outputBuffer.putShort(toPcm16(softLimit(mixedLeft)))
            outputBuffer.putShort(toPcm16(softLimit(mixedRight)))

            delayIndex++
            if (delayIndex == delayLeft.size) delayIndex = 0
        }

        // Media3 entrega buffers alineados a frames; este fallback evita perder
        // bytes si una implementación futura entrega un fragmento incompleto.
        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    override fun onFlush() {
        resetProcessingState()
    }

    override fun onReset() {
        delayLeft = FloatArray(0)
        delayRight = FloatArray(0)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        wasEnabled = false
    }

    private fun resetProcessingState() {
        delayLeft.fill(0f)
        delayRight.fill(0f)
        delayIndex = 0
        lowpassLeft = 0f
        lowpassRight = 0f
        wasEnabled = false
    }

    /** Compresión suave de picos: evita el recorte que causaría solo clamp16. */
    private fun softLimit(value: Float): Float {
        val magnitude = abs(value)
        if (magnitude <= LIMIT_START) return value
        val over = magnitude - LIMIT_START
        val compressed = LIMIT_START + over / (1f + over / LIMIT_KNEE)
        return if (value < 0f) -compressed else compressed
    }

    private fun toPcm16(value: Float): Short {
        val bounded = value.coerceIn(-1f, 1f)
        if (bounded <= -1f) return Short.MIN_VALUE
        return (bounded * Short.MAX_VALUE.toFloat())
            .roundToInt()
            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            .toShort()
    }

    private companion object {
        const val WIDTH_GAIN = 2.5f
        const val OUTPUT_GAIN = 0.82f
        const val CROSSFEED_GAIN = 0.2f
        const val LOWPASS_COEFF = 0.3f
        const val DELAY_MS = 15f
        const val PCM_SCALE = 32768f
        const val BYTES_PER_FRAME = 4
        const val LIMIT_START = 0.88f
        const val LIMIT_KNEE = 0.12f
    }
}
