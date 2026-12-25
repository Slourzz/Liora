package com.liora.android.automix.sync

/**
 * Política de sincronización para la alineación de beats entre dos pistas.
 *
 * Límites fail-closed: admiten falsos negativos (transición libre) pero no
 * falsos positivos (beatmatch incorrecto).
 */
data class SyncPolicy(
    /** Confianza mínima de tempo para pistas no-neurales. */
    val minTempoConfidence: Float = .90f,
    /** Confianza mínima por beat para pistas no-neurales. */
    val minBeatConfidence: Float = .55f,
    /** Cambio máximo de tempo permitido (fracción, ej. .10 = ±10%). */
    val maxTempoChange: Double = .10,
    /** Error máximo de fase del grid en microsegundos. */
    val maxGridPhaseErrorUs: Long = 10_000,
) {
    init {
        require(minTempoConfidence.isFinite() && minTempoConfidence in 0f..1f)
        require(minBeatConfidence.isFinite() && minBeatConfidence in 0f..1f)
        require(maxTempoChange.isFinite() && maxTempoChange in 0.0..0.10)
        require(maxGridPhaseErrorUs in 0..25_000)
    }
}
