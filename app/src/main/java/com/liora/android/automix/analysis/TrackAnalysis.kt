package com.liora.android.automix.analysis

/**
 * Análisis mínimo que AutoMix necesita de una canción.
 *
 * Es la misma idea que el `TrackAnalysis` de Cloud, reducida aquí a lo que el
 * planificador usa de verdad: duración, sonoridad, envolvente de energía y
 * reparto espectral bajo/medio/alto. No se inventan BPM, tonalidad ni beats:
 * los campos que faltan quedan en `null` y el planificador los trata como
 * información desconocida, nunca como certeza.
 */
data class TrackAnalysis(
    val trackId: String,
    val durationUs: Long,
    val sampleRate: Int,
    val channels: Int,
    val bpm: Float? = null,
    val bpmConfidence: Float = 0f,
    val loudnessDb: Float? = null,
    /** Primer instante real cubierto por [energyEnvelope]. */
    val featureStartUs: Long = 0L,
    val featureHopUs: Long = 0L,
    val energyEnvelope: FloatArray = FloatArray(0),
    val lowEnergy: FloatArray = FloatArray(0),
    val midEnergy: FloatArray = FloatArray(0),
    val highEnergy: FloatArray = FloatArray(0),
)
