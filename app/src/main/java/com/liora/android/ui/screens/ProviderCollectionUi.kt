package com.liora.android.ui.screens

import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind

/**
 * La ficha que se puede sacar del subtítulo de una colección de YouTube Music.
 *
 * En los álbumes el subtítulo viene como «Álbum • Artista • 2024»; en las
 * listas, como «Autor • 1,2 M de vistas». La app no inventa los datos que
 * faltan: si una parte no está, se queda vacía.
 */
internal data class CollectionMeta(
    val type: String,
    val artist: String,
    val year: String,
)

/** Separa el subtítulo de una colección en sus partes útiles. */
internal fun ProviderCollection.meta(): CollectionMeta {
    val parts = subtitle
        .split('•', '·')
        .map(String::trim)
        .filter(String::isNotEmpty)
    if (kind == ProviderCollectionKind.PLAYLIST) {
        return CollectionMeta(
            type = "Lista",
            artist = parts.firstOrNull().orEmpty(),
            year = parts.firstOrNull { YEAR.matches(it) }.orEmpty(),
        )
    }
    val type = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: "Álbum"
    return CollectionMeta(
        type = type,
        artist = parts.getOrNull(1).orEmpty(),
        year = parts.firstOrNull { YEAR.matches(it) }.orEmpty(),
    )
}

/** ¿Esta colección es un sencillo o un EP? */
internal fun ProviderCollection.isSingleRelease(): Boolean {
    val type = meta().type.lowercase()
    return type.contains("sencillo") || type.contains("single") || type == "ep"
}

/**
 * Pide a YouTube una versión más grande de una miniatura.
 *
 * La búsqueda de artistas solo devuelve 120 px; el mismo servicio acepta
 * variantes mayores cambiando el sufijo de tamaño. Si la URL no trae ese
 * sufijo, se deja tal cual.
 */
internal fun largeProviderArtwork(url: String?, size: Int = 1024): String? {
    if (url.isNullOrBlank()) return null
    return url
        .replace(Regex("=w\\d+-h\\d+([^\$&]*)"), "=w$size-h$size$1")
        .replace(Regex("=s\\d+([^\$&]*)"), "=s$size$1")
        .replace(Regex("hqdefault\\.jpg"), "maxresdefault.jpg")
}

private val YEAR = Regex("^\\d{4}$")
