package com.liora.android.data.video

/**
 * Tipos de vídeo musical que declara YouTube en `VideoDetails.musicVideoType`.
 *
 * Las pistas de catálogo de YouTube Music (`MUSIC_VIDEO_TYPE_ATV`) son audios
 * con carátula: su flujo "visual" no es un videoclip, solo la portada estática.
 * Liora no debe presentarlas como versión en vídeo ni guardarlas como si lo
 * fueran, porque al reproducirlas el reproductor parece quedarse en la portada.
 */
object MusicVideoTypes {

    const val STATIC_ART_TRACK = "MUSIC_VIDEO_TYPE_ATV"

    /** Un videoclip real va a 24-60 fps; una portada fija se codifica a ~1 fps. */
    const val STATIC_MAX_FRAME_RATE = 2.5f

    fun isStaticArtTrack(type: String?): Boolean =
        type?.trim()?.equals(STATIC_ART_TRACK, ignoreCase = true) == true

    fun isStaticArtFrameRate(frameRate: Float): Boolean =
        frameRate > 0f && frameRate <= STATIC_MAX_FRAME_RATE
}
