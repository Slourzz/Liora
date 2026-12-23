package com.liora.android.data.video

/**
 * Intención de reproducir vídeo musical durante la sesión actual.
 *
 * El modo vídeo no puede vivir dentro de cada `MediaItem`: ExoPlayer conserva
 * los elementos de la cola creados antes de que el usuario pidiera vídeo, así
 * que una canción siguiente nunca lo activaría. Esta intención es única para
 * todo el proceso, y `PlaybackService` la consulta justo antes de construir la
 * fuente de cada pista.
 *
 * Si un vídeo concreto falla (sin stream, códec no soportado, red), esa pista
 * se marca como suprimida para no volver a intentarlo en bucle. La intención
 * global sigue activa para que la siguiente canción de la cola pueda mostrar
 * su vídeo sin salir del reproductor a pantalla completa.
 */
object VideoPlaybackIntent {

    /** Límite de pistas fallidas recordadas; evita crecer sin fin. */
    private const val MAX_SUPPRESSED = 32

    @Volatile
    private var requested: Boolean = false

    private val suppressed = mutableSetOf<String>()

    /** Cambia con cada activación/desactivación para forzar elementos nuevos. */
    @Volatile
    var revision: Int = 0
        private set

    fun isEnabled(): Boolean = requested

    @Synchronized
    fun enable() {
        if (!requested) {
            requested = true
            revision += 1
        }
    }

    @Synchronized
    fun disable() {
        if (requested) {
            requested = false
            revision += 1
        }
        suppressed.clear()
    }

    /** ¿Debe esta pista intentar traer su flujo de vídeo? */
    @Synchronized
    fun isWanted(trackId: String): Boolean =
        requested && trackId.isNotBlank() && trackId !in suppressed

    /** El vídeo de esta pista falló: se reproduce en audio. */
    @Synchronized
    fun suppress(trackId: String) {
        if (trackId.isBlank()) return
        suppressed += trackId
        while (suppressed.size > MAX_SUPPRESSED) {
            val oldest = suppressed.firstOrNull() ?: break
            suppressed -= oldest
        }
    }

    @Synchronized
    fun isSuppressed(trackId: String): Boolean = trackId in suppressed

    /** El usuario vuelve a pedir vídeo: se reintentan las pistas fallidas. */
    @Synchronized
    fun clearSuppressions() {
        suppressed.clear()
    }
}
