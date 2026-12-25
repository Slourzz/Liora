package com.liora.android.automix.sync

import com.liora.android.automix.analysis.TrackAnalysis
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Planificador de sincronización de beats para transiciones AutoMix.
 *
 * Encuentra ventanas de beats en dos pistas que pueden alinearse con un ratio
 * de tempo constante dentro de un margen de error de fase. Nunca deriva un
 * grid a partir de una etiqueta de BPM: usa anclas reales de beat detectadas.
 */
sealed interface SyncDecision {
    data class Unavailable(val reason: String) : SyncDecision
    data class Ready(val plan: BeatSyncPlan) : SyncDecision
}

/** Contrato de tiempo inmutable para una sincronización de beats. */
class BeatSyncPlan internal constructor(
    val fromTrackId: String,
    val toTrackId: String,
    val sourceCueUs: Long,
    val targetCueUs: Long,
    val tempoRatioB: Double,
    val overlapFrames: Long,
    val predictedMaxPhaseErrorUs: Long,
    private val anchors: LongArray,
) {
    private val anchorsCopy = anchors.copyOf()

    /** Tiempos de beat relativos al inicio del overlap, en frames (48 kHz). */
    fun beatFrames(): LongArray = anchorsCopy.copyOf()

    /** Envelope de tempo para un número dado de frames de retorno. */
    fun tempoEnvelope(returnFrames: Long) = TempoEnvelope(tempoRatioB, overlapFrames, returnFrames)
}

/** Planificador principal. */
class BeatSyncPlanner(private val policy: SyncPolicy = SyncPolicy()) {

    /**
     * Planifica una sincronización entre dos pistas usando ventanas de beats.
     *
     * @param beatA índice inicial de beats en la pista A
     * @param beatB índice inicial de beats en la pista B
     * @param beatCount número de beats en la ventana (2-64)
     */
    fun plan(
        a: TrackAnalysis,
        b: TrackAnalysis,
        beatA: Int,
        beatB: Int,
        beatCount: Int,
    ): SyncDecision {
        fun unavailable(reason: String) = SyncDecision.Unavailable(reason)

        if (beatCount !in 2..64) return unavailable("Selecciona entre 2 y 64 beats")

        fun window(track: TrackAnalysis, start: Int): LongArray? {
            fun reject(reason: String): LongArray? {
                return null // no trackear la razón aquí; se devuelve null
            }
            val grid = track.beats ?: return null
            if (start < 0 || start.toLong() + beatCount >= grid.timesUs.size) return null
            return grid.timesUs.sliceArray(start..start + beatCount)
        }

        val wa = window(a, beatA) ?: return unavailable("A no tiene grid de beats en esa ventana")
        val wb = window(b, beatB) ?: return unavailable("B no tiene grid de beats en esa ventana")

        val durationA = wa.last() - wa.first()
        val durationB = wb.last() - wb.first()
        val ratio = durationB.toDouble() / durationA

        if (ratio < 1.0 - policy.maxTempoChange || ratio > 1.0 + policy.maxTempoChange)
            return unavailable("La diferencia de tempo supera el margen de ±${(policy.maxTempoChange * 100).toInt()}%")

        // Un tempo constante debe alinear TODOS los anclas, no solo los extremos.
        val maxError = wa.indices.maxOf {
            abs((wb[it] - wb.first()) / ratio - (wa[it] - wa.first())).roundToLong()
        }
        if (maxError > policy.maxGridPhaseErrorUs)
            return unavailable("El tempo varía dentro de la ventana; usa una transición libre")

        val anchors = LongArray(wa.size) { ((wa[it] - wa.first()) * .048).roundToLong() }
        if ((1 until anchors.size).any { anchors[it] <= anchors[it - 1] })
            return unavailable("Los beats no se pueden representar a 48 kHz")

        return SyncDecision.Ready(
            BeatSyncPlan(
                a.trackId,
                b.trackId,
                wa.first(),
                wb.first(),
                ratio,
                anchors.last(),
                maxError,
                anchors,
            ),
        )
    }
}
