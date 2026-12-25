package com.liora.android.service

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.liora.android.automix.dsp.Biquad
import com.liora.android.automix.dsp.FilterKind
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Color tonal del cruce entre canciones.
 *
 * Durante un crossfade la pista saliente recibe un filtro paso-alto que sube y
 * un paso-bajo que baja (el "filter rise" de AutoMix), mientras la entrante
 * abre su paso-bajo. En reposo el procesador es transparente y devuelve los
 * bytes originales, así que no afecta a la reproducción normal.
 *
 * Solo procesa PCM 16-bit estéreo; para cualquier otro formato se declara
 * NOT_SET y Media3 sigue con su cadena habitual.
 */
@OptIn(UnstableApi::class)
class CrossfadeToneProcessor : BaseAudioProcessor() {

    @Volatile
    var highPassHz: Double = 20.0

    @Volatile
    var highPassWet: Double = 0.0

    @Volatile
    var lowPassHz: Double = 20_000.0

    @Volatile
    var lowPassWet: Double = 0.0

    private var highPass = Biquad()
    private var lowPass = Biquad()
    private var appliedHighPass = Double.NaN
    private var appliedLowPass = Double.NaN
    private var appliedHighWet = -1.0
    private var appliedLowWet = -1.0
    private var rate = 44_100
    private var active = false
    private var wasActive = false

    /** Vuelve al estado transparente al terminar el cruce. */
    fun resetParams() {
        highPassHz = 20.0
        highPassWet = 0.0
        lowPassHz = 20_000.0
        lowPassWet = 0.0
    }

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat,
    ): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount != 2
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        rate = inputAudioFormat.sampleRate
        resetFilters()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return

        val hpHz = highPassHz.coerceIn(20.0, rate * 0.45)
        val lpHz = lowPassHz.coerceIn(30.0, rate * 0.45)
        val hpWet = if (highPassWet <= 0.0) 0.0 else highPassWet.coerceIn(0.0, 1.0)
        val lpWet = if (lowPassWet <= 0.0) 0.0 else lowPassWet.coerceIn(0.0, 1.0)
        active = hpWet > 0.001 || lpWet > 0.001

        val outputBuffer = replaceOutputBuffer(inputBuffer.remaining())
        outputBuffer.order(ByteOrder.nativeOrder())
        inputBuffer.order(ByteOrder.nativeOrder())

        if (!active) {
            if (wasActive) resetFilters()
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }
        wasActive = true

        // Los cambios de control se rampan en ~20 ms para no producir chasquidos
        // al actualizar el filtro cada tick del crossfade.
        val ramp = (rate / 50).coerceAtLeast(1)
        if (appliedHighWet != hpWet || abs(appliedHighPass - hpHz) > 0.5) {
            highPass.configure(FilterKind.HIGH_PASS, rate, hpHz, 0.707, ramp)
            appliedHighPass = hpHz
            appliedHighWet = hpWet
        }
        if (appliedLowWet != lpWet || abs(appliedLowPass - lpHz) > 0.5) {
            lowPass.configure(FilterKind.LOW_PASS, rate, lpHz, 0.707, ramp)
            appliedLowPass = lpHz
            appliedLowWet = lpWet
        }

        while (inputBuffer.remaining() >= BYTES_PER_FRAME) {
            val dryLeft = inputBuffer.getShort().toInt() / PCM_SCALE.toDouble()
            val dryRight = inputBuffer.getShort().toInt() / PCM_SCALE.toDouble()
            var left = dryLeft
            var right = dryRight
            if (hpWet > 0.001) {
                left += (highPass.process(dryLeft, 0) - dryLeft) * hpWet
                right += (highPass.process(dryRight, 1) - dryRight) * hpWet
            }
            if (lpWet > 0.001) {
                left += (lowPass.process(dryLeft, 0) - dryLeft) * lpWet
                right += (lowPass.process(dryRight, 1) - dryRight) * lpWet
            }
            highPass.advance()
            lowPass.advance()
            outputBuffer.putShort(toPcm16(left))
            outputBuffer.putShort(toPcm16(right))
        }

        while (inputBuffer.hasRemaining()) {
            outputBuffer.put(inputBuffer.get())
        }
        outputBuffer.flip()
    }

    override fun onFlush() {
        resetFilters()
    }

    override fun onReset() {
        resetFilters()
    }

    private fun resetFilters() {
        highPass = Biquad()
        lowPass = Biquad()
        appliedHighPass = Double.NaN
        appliedLowPass = Double.NaN
        appliedHighWet = -1.0
        appliedLowWet = -1.0
        active = false
        wasActive = false
    }

    private fun toPcm16(value: Double): Short {
        val bounded = value.coerceIn(-1.0, 1.0)
        if (bounded <= -1.0) return Short.MIN_VALUE
        return (bounded * Short.MAX_VALUE.toDouble())
            .roundToInt()
            .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            .toShort()
    }

    private companion object {
        const val PCM_SCALE = 32768f
        const val BYTES_PER_FRAME = 4
    }
}
