package com.liora.android.automix.sync

import com.liora.android.automix.analysis.AnalysisVersion
import com.liora.android.automix.analysis.BeatGrid
import com.liora.android.automix.analysis.BeatSource
import com.liora.android.automix.analysis.TrackAnalysis
import kotlin.math.sqrt

/**
 * Puerta conservadora de evidencia para la sincronización experimental de beats.
 *
 * La confianza numérica de BeatGrid es fuerza de onset, no una probabilidad
 * calibrada de que el pulso seleccionado sea musicalmente correcto. Nunca se
 * usa sola para sincronizar.
 */
object BeatWindowReliability {
    fun rejectionReason(
        track: TrackAnalysis,
        start: Int,
        beatCount: Int,
        policy: SyncPolicy = SyncPolicy(),
    ): String? {
        if (track.analysisVersion != AnalysisVersion.CURRENT) return "vuelve a analizar la canción"
        if (track.durationUs <= 0) return "duración de análisis inválida"
        if (track.bpm?.let { it.isFinite() && it > 0 } != true) return "no se detectó un tempo válido"
        val neural = track.beats?.let { it.confidence.size > 0 } == true
        if (!track.bpmConfidence.isFinite() || track.bpmConfidence !in 0f..1f)
            return "señal de tempo inválida"
        if (!neural && track.bpmConfidence < policy.minTempoConfidence)
            return "confianza del tempo insuficiente"
        val grid = track.beats ?: return "grid de beats no disponible"
        if (grid.timesUs.size != grid.confidence.size) return "análisis de beats incompleto"
        if (start < 0 || beatCount < 2 || start.toLong() + beatCount >= grid.timesUs.size)
            return "no hay suficientes beats desde ese punto"
        for (i in start..start + beatCount) {
            val time = grid.timesUs[i]
            if (time !in 0..track.durationUs || (i > start && time <= grid.timesUs[i - 1]))
                return "tiempos de beats inválidos"
            val confidence = grid.confidence[i]
            val minimum = if (neural) .982014f else policy.minBeatConfidence
            if (!confidence.isFinite() || confidence !in minimum..1f)
                return "beat ${i + 1} con confianza insuficiente; prueba otra ventana o una transición libre"
        }
        val flux = track.spectralFlux
        if (track.featureHopUs !in 1..100_000 || flux.isEmpty()) return "evidencia rítmica incompleta"
        fun onsetPeak(timeUs: Long): Float {
            val center = (timeUs / track.featureHopUs).toInt()
            val radius = (50_000L / track.featureHopUs).toInt().coerceAtLeast(1)
            val first = (center - radius).coerceAtLeast(0)
            val last = (center + radius).coerceAtMost(flux.lastIndex)
            if (first > last) return Float.NaN
            var peak = 0f
            for (index in first..last) {
                val value = flux[index]
                if (!value.isFinite() || value !in 0f..1f) return Float.NaN
                if (value > peak) peak = value
            }
            return peak
        }
        val beatPeaks = (start..start + beatCount).map { onsetPeak(grid.timesUs[it]) }.sorted()
        if (beatPeaks.any { !it.isFinite() }) return "evidencia rítmica inválida"
        val medianBeatPeak = beatPeaks[beatPeaks.size / 2]
        if (!neural && medianBeatPeak < .10f) return "los beats carecen de soporte de onsets"
        val intervals = DoubleArray(beatCount) {
            (grid.timesUs[start + it + 1] - grid.timesUs[start + it]).toDouble()
        }
        val mean = intervals.average()
        val variation = sqrt(intervals.sumOf { (it - mean) * (it - mean) } / beatCount) / mean
        if (!variation.isFinite() || variation > if (neural) .05 else .08)
            return "tempo variable dentro de la ventana"
        val midpointPeaks = ArrayList<Float>(beatCount)
        for (i in start until start + beatCount) {
            val midpoint = grid.timesUs[i] + (grid.timesUs[i + 1] - grid.timesUs[i]) / 2
            val midpointPeak = onsetPeak(midpoint)
            if (!midpointPeak.isFinite()) return "evidencia rítmica inválida"
            midpointPeaks += midpointPeak
            if (!neural && midpointPeak >= .55f)
                return "pulso intermedio ambiguo; usa una transición libre"
        }
        if (neural) {
            val contextFirst = (start - 4).coerceAtLeast(0)
            val contextLast = (start + beatCount + 4).coerceAtMost(grid.timesUs.lastIndex)
            val contextIntervals = DoubleArray(contextLast - contextFirst) { i ->
                (grid.timesUs[contextFirst + i + 1] - grid.timesUs[contextFirst + i]).toDouble()
            }
            if (contextIntervals.any { it <= 0 }) return "contexto de beats inválido"
            val contextMean = contextIntervals.average()
            val contextCv = sqrt(contextIntervals.sumOf { (it - contextMean) * (it - contextMean) } /
                contextIntervals.size) / contextMean
            if (!contextCv.isFinite() || contextCv > .03)
                return "el pulso cambia cerca de la ventana; usa una transición libre"
            val sparseReliable = medianBeatPeak < .20f
            val clearOnsetsReliable = medianBeatPeak >= .60f &&
                (midpointPeaks.maxOrNull() ?: 1f) < .30f
            if (!sparseReliable && !clearOnsetsReliable)
                return "pulso ambiguo; usa una transición libre"
        }
        return null
    }

    fun hasEligibleWindow(track: TrackAnalysis, policy: SyncPolicy = SyncPolicy()): Boolean {
        if (track.beats?.timesUs?.size ?: 0 < 9) return false
        return (0..(track.beats!!.timesUs.size - 9)).any {
            rejectionReason(track, it, 8, policy) == null
        }
    }
}
