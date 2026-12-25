package com.liora.android.automix.analysis

/**
 * Análisis de una canción para AutoMix, extendido con el modelo de Cloud.
 *
 * Añade: clave musical con notación Camelot, medición de loudness (LUFS, true
 * peak, momentary/short-term), espectro por bandas (bajo/medio/alto), flux
 * espectral, energía envolvente y perfil cromático. Los campos opcionales
 * quedan en null cuando no se han calculado; el planificador los trata como
 * información desconocida, nunca como certeza.
 */
data class TrackAnalysis(
    val trackId: String,
    val durationUs: Long,
    val sampleRate: Int,
    val channels: Int,
    val bpm: Float? = null,
    val bpmConfidence: Float = 0f,
    /** Sonoridad integrada en LUFS, si se midió. */
    val loudnessDb: Float? = null,
    /** Pico verdadero estimado en dBFS, si se midió. */
    val truePeakDb: Float? = null,
    /** Primer instante real cubierto por [energyEnvelope]. */
    val featureStartUs: Long = 0L,
    val featureHopUs: Long = 0L,
    val energyEnvelope: FloatArray = FloatArray(0),
    val lowEnergy: FloatArray = FloatArray(0),
    val midEnergy: FloatArray = FloatArray(0),
    val highEnergy: FloatArray = FloatArray(0),
    /** Flux espectral por frame (evidencia rítmica para sync de beats). */
    val spectralFlux: FloatArray = FloatArray(0),
    /** Energía momentánea (ventana corta) en LUFS por frame. */
    val momentaryLufs: FloatArray = FloatArray(0),
    /** Energía a corto plazo en LUFS por frame. */
    val shortTermLufs: FloatArray = FloatArray(0),
    /** Perfil cromático (12 semitonos) por frame, para compatibilidad tonal. */
    val chroma: Array<FloatArray> = Array(0) { FloatArray(0) },
    /** Clave musical estimada con notación Camelot. */
    val key: KeyEstimate? = null,
    /** Grid de beats con tiempos y confianza, si se detectó. */
    val beats: BeatGrid? = null,
    /** Fuente del grid de beats. */
    val beatSource: BeatSource = BeatSource.CLASSIC,
    /** Versión del análisis, para invalidar cachés. */
    val analysisVersion: Int = 1,
    /** Instantes en microsegundos correspondientes al tiempo 1 (downbeat) de cada compás. */
    val downbeatsUs: LongArray = longArrayOf(),
    /** Probabilidad de presencia vocal [0.0..1.0] alineada con [energyEnvelope]. */
    val vocalProbability: FloatArray = FloatArray(0),
)

/** Estimación de clave musical con confianza y afinación. */
data class KeyEstimate(
    val key: MusicalKey?,
    val confidence: Float,
    val tuningCents: Float,
)

/** Clave musical con nombre y notación Camelot. */
data class MusicalKey(val pitchClass: Int, val minor: Boolean) {
    init { require(pitchClass in 0..11) }
    val name: String
        get() = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")[pitchClass] +
            if (minor) " minor" else " major"
    /** Notación Camelot (por ejemplo "8A" o "1B"). */
    val camelot: String
        get() = if (minor) {
            "${intArrayOf(5, 12, 7, 2, 9, 4, 11, 6, 1, 8, 3, 10)[pitchClass]}A"
        } else "${intArrayOf(8, 3, 10, 5, 12, 7, 2, 9, 4, 11, 6, 1)[pitchClass]}B"
}

/** Nivel de forma de onda por cubo temporal. */
data class WaveformLevel(
    val bucketUs: Long,
    val positive: FloatArray,
    val negative: FloatArray,
    val rms: FloatArray,
    val sampleCounts: IntArray,
    val boundariesUs: LongArray = longArrayOf(),
)

/** Grid de beats: tiempos en microsegundos y confianza por beat. */
data class BeatGrid(val timesUs: LongArray, val confidence: FloatArray)

/** Fuente del grid de beats detectado. */
enum class BeatSource { CLASSIC, BEAT_THIS_SMALL }

/** Medición de loudness completa. */
data class LoudnessMeasurement(
    val integratedLufs: Float?,
    val samplePeakDb: Float?,
    val truePeakDb: Float? = null,
    val momentaryLufs: FloatArray = FloatArray(0),
    val shortTermLufs: FloatArray = FloatArray(0),
)

/** Candidato de tempo detectado. */
data class TempoCandidate(val bpm: Float, val score: Float)
