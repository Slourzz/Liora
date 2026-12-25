package com.liora.android.data.model

import java.text.Normalizer
import java.util.Locale

/**
 * Limpia etiquetas genéricas que algunos proveedores escriben en el campo ARTIST.
 * Conserva los nombres reales y normaliza únicamente los espacios.
 */
fun normalizeArtistName(raw: String?): String {
    val value = raw
        ?.replace('\u0000', ' ')
        ?.replace(Regex("\\s+"), " ")
        ?.trim()
        .orEmpty()
    if (value.isEmpty()) return ""

    val key = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

    if (key in InvalidArtistLabels) return ""
    if (key.matches(Regex("^\\d+ (song|video|album|artist|playlist|single|episode|track|cancion|canciones|artista)$"))) {
        return ""
    }
    return value
}

/** Devuelve el primer nombre de artista real entre las fuentes candidatas. */
fun firstUsableArtist(vararg candidates: String?): String =
    candidates.firstNotNullOfOrNull { normalizeArtistName(it).takeIf(String::isNotBlank) }
        .orEmpty()

private val InvalidArtistLabels = setOf(
    "unknown", "unknown artist", "unknown album artist", "anonymous", "<unknown>",
    "artist unknown", "artista desconocido", "artista desconocida", "artista no disponible",
    "song", "songs", "track", "tracks", "audio", "video", "music video", "album",
    "artist", "artista", "playlist", "single", "episode", "cancion", "canciones",
    "pista", "video musical", "lista de reproduccion", "sencillo", "episodio",
    "n a", "na", "null", "undefined", "desconocido", "desconocida",
)
