package com.liora.android.automix.sync

/**
 * Clock de salida con envelope de tempo: B permanece sincronizado durante el
 * overlap, luego vuelve suavemente al tempo natural.
 *
 * La integral es explícita, así que la posición de origen nunca acumula
 * deriva dependiente del tamaño de bloque.
 */
class TempoEnvelope(
    /** Ratio de tempo durante el overlap (ej. 1.0 = mismo tempo). */
    val matchedRatio: Double,
    /** Frames de overlap donde se mantiene matchedRatio. */
    val overlapFrames: Long,
    /** Frames para volver de matchedRatio a 1.0. */
    val returnFrames: Long,
) {
    init {
        require(matchedRatio.isFinite() && matchedRatio in .9..1.1)
        require(overlapFrames > 0 && returnFrames > 0)
        require(overlapFrames <= Long.MAX_VALUE - returnFrames)
    }

    /** Ratio de tempo en el frame de salida dado. */
    fun ratioAt(outputFrame: Long): Double {
        require(outputFrame >= 0)
        val x = ((outputFrame - overlapFrames).toDouble() / returnFrames).coerceIn(0.0, 1.0)
        return matchedRatio + (1.0 - matchedRatio) * x * x * (3.0 - 2.0 * x)
    }

    /** Frame de origen correspondiente a un frame de salida. */
    fun sourceFrameAt(outputFrame: Long): Double {
        require(outputFrame >= 0)
        return sourceFrameAtContinuous(outputFrame.toDouble())
    }

    private fun sourceFrameAtContinuous(outputFrame: Double): Double {
        if (outputFrame <= overlapFrames) return outputFrame * matchedRatio
        val after = outputFrame - overlapFrames
        val ramp = minOf(after, returnFrames.toDouble())
        val x = ramp / returnFrames
        val integral =
            matchedRatio * ramp +
            (1.0 - matchedRatio) * returnFrames * (x * x * x - x * x * x * x / 2.0)
        return overlapFrames * matchedRatio + integral + maxOf(0.0, after - returnFrames)
    }

    /** Inversa de la integral: frame de salida para un frame de origen dado.
     * Fuera de la rampa es exacta; dentro usa bisección acotada. */
    fun outputFrameAt(sourceFrame: Double): Double {
        require(sourceFrame.isFinite() && sourceFrame >= 0)
        val startSource = overlapFrames * matchedRatio
        if (sourceFrame <= startSource) return sourceFrame / matchedRatio
        val end = overlapFrames.toDouble() + returnFrames
        val endSource = sourceFrameAtContinuous(end)
        if (sourceFrame >= endSource) return end + sourceFrame - endSource
        var low = overlapFrames.toDouble()
        var high = end
        repeat(48) {
            val middle = (low + high) * .5
            if (sourceFrameAtContinuous(middle) < sourceFrame) low = middle else high = middle
        }
        return (low + high) * .5
    }
}
