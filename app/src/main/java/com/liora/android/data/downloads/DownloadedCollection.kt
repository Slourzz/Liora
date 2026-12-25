package com.liora.android.data.downloads

import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderTrack

/**
 * La ficha de un álbum, sencillo o lista que el usuario descargó.
 *
 * Se guarda con todas sus pistas, no solo con las que ya están en el teléfono.
 * Así la biblioteca puede abrir el álbum sin conexión y enseñar el repertorio
 * completo: las pistas descargadas se reproducen y las que faltan se apagan
 * hasta que vuelva la red.
 */
data class DownloadedCollection(
    val providerId: String,
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val kind: DownloadKind = DownloadKind.ALBUM,
    val artist: String = "",
    val savedAt: Long = 0L,
    val tracks: List<ProviderTrack> = emptyList(),
) {
    /** La misma colección con la forma que entiende el resto de la app. */
    fun asProviderCollection(): ProviderCollection = ProviderCollection(
        id = id,
        title = title,
        subtitle = subtitle,
        artworkUrl = artworkUrl,
        kind = if (kind == DownloadKind.PLAYLIST) {
            ProviderCollectionKind.PLAYLIST
        } else {
            ProviderCollectionKind.ALBUM
        },
        providerId = providerId,
    )

    /** La clave con la que se reconoce la colección en la biblioteca. */
    val key: String get() = "$providerId:$id"
}
