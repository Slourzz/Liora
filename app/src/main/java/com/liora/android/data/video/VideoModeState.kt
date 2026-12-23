package com.liora.android.data.video

/**
 * Estado del modo vídeo musical del reproductor.
 *
 * Sustituye al antiguo booleano para que la interfaz no tenga que adivinar si
 * el vídeo está cargando, ya se ve o acaba de fallar.
 */
sealed interface VideoModeState {

    /** Solo audio: la portada ocupa el reproductor. */
    data object AudioOnly : VideoModeState

    /** Se pidió vídeo y se está resolviendo/preparando el flujo. */
    data object Loading : VideoModeState

    /** El flujo de vídeo está listo y puede pintarse en la superficie. */
    data object Active : VideoModeState

    /** El vídeo falló; se sigue escuchando en audio. */
    data class Error(val message: String) : VideoModeState
}
