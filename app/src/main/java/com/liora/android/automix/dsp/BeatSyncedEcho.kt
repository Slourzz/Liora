package com.liora.android.automix.dsp

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * Línea de eco/delay estéreo sincronizada a BPM con filtro de realimentación
 * estilo DJM (paso-alto suave + paso-bajo cálido en cada repetición).
 * Sin asignaciones en el hilo de render.
 */
class BeatSyncedEcho(
    private val sampleRate: Int,
    bpm: Double,
    subdivisionBeats: Double = 0.75, // 3/4 de beat (dotted eighth) clásico de DJ
    private val feedback: Double = 0.48,
) {
    private val delayFrames: Int
    private val bufferL: FloatArray
    private val bufferR: FloatArray
    private var writeIndex = 0

    // Filtros de un polo en el lazo de realimentación (elimina barro en graves y brillo excesivo)
    private val hpAlpha = 1.0 - exp(-2.0 * PI * 240.0 / sampleRate)
    private val lpAlpha = 1.0 - exp(-2.0 * PI * 4_200.0 / sampleRate)
    private var hpStateL = 0.0
    private var hpStateR = 0.0
    private var lpStateL = 0.0
    private var lpStateR = 0.0

    init {
        val safeBpm = if (bpm.isFinite() && bpm in 40.0..220.0) bpm else 120.0
        val delaySeconds = (60.0 / safeBpm) * subdivisionBeats
        // Tope de seguridad de 2 segundos para acotar memoria
        delayFrames = (delaySeconds * sampleRate).roundToInt().coerceIn(1, sampleRate * 2)
        bufferL = FloatArray(delayFrames)
        bufferR = FloatArray(delayFrames)
    }

    /**
     * Procesa un frame estéreo. [sendAmount] en [0.0..1.0] controla cuánto de la señal
     * entra al eco; la cola de eco sigue sonando incluso cuando [sendAmount] vuelve a 0.
     */
    fun process(left: Double, right: Double, sendAmount: Double): Pair<Double, Double> {
        val wetL = bufferL[writeIndex].toDouble()
        val wetR = bufferR[writeIndex].toDouble()

        // Filtrado en el lazo de feedback
        hpStateL += hpAlpha * (wetL - hpStateL)
        hpStateR += hpAlpha * (wetR - hpStateR)
        val highPassedL = wetL - hpStateL
        val highPassedR = wetR - hpStateR

        lpStateL += lpAlpha * (highPassedL - lpStateL)
        lpStateR += lpAlpha * (highPassedR - lpStateR)

        val nextL = (left * sendAmount + lpStateL * feedback).coerceIn(-1.5, 1.5)
        val nextR = (right * sendAmount + lpStateR * feedback).coerceIn(-1.5, 1.5)

        bufferL[writeIndex] = nextL.toFloat()
        bufferR[writeIndex] = nextR.toFloat()

        writeIndex++
        if (writeIndex >= delayFrames) writeIndex = 0

        return (left + wetL * 0.72) to (right + wetR * 0.72)
    }
}