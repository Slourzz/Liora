package com.liora.android.ui.screens

import androidx.compose.runtime.Immutable
import com.liora.android.data.downloads.DownloadedCollection
import com.liora.android.data.model.Song
import com.liora.android.extensions.model.ProviderTrack

/** Tipo de colección guardada que se muestra en Biblioteca. */
internal enum class LibraryReleaseKind(val label: String) {
    ALBUM("Álbum"),
    SINGLE("Sencillo"),
    PLAYLIST("Playlist"),
}

/**
 * Una pista dentro de una ficha de Biblioteca.
 *
 * Puede venir de la biblioteca local, de una descarga de Liora o de la ficha
 * guardada de un álbum. Los tres caminos se reducen aquí para que la pantalla
 * de detalle no tenga que saber de dónde salió cada fila.
 */
@Immutable
internal data class LibraryTrackItem(
    val key: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val providerTrack: ProviderTrack? = null,
    val song: Song? = null,
    /** Archivo ya descargado, si lo hay. */
    val downloadedUri: String? = null,
) {
    /** Se puede oír sin conexión con solo tener el archivo. */
    val offlinePlayable: Boolean get() = song != null || downloadedUri != null

    /** Se puede oír ahora mismo. */
    fun playable(isOnline: Boolean): Boolean =
        offlinePlayable || (isOnline && providerTrack != null)
}

/** Un álbum, sencillo o lista guardada en la Biblioteca. */
@Immutable
internal data class LibraryReleaseItem(
    val key: String,
    val title: String,
    val artist: String,
    val kind: LibraryReleaseKind,
    val artworkUrl: String?,
    val tracks: List<LibraryTrackItem>,
    val isLocal: Boolean = false,
    val cached: DownloadedCollection? = null,
) {
    val downloadedCount: Int
        get() = tracks.count { it.offlinePlayable }

    val allDownloaded: Boolean
        get() = tracks.isNotEmpty() && tracks.all { it.offlinePlayable }

    val providerTracks: List<ProviderTrack>
        get() = tracks.mapNotNull { it.providerTrack }

    val totalDurationMs: Long
        get() = tracks.sumOf { it.durationMs }

    val subtitle: String
        get() {
            val count = if (tracks.size == 1) "1 canción" else "${tracks.size} canciones"
            return listOf(kind.label, count).joinToString(" · ")
        }
}

/** Un artista reunido a partir de sus fichas en la Biblioteca. */
@Immutable
internal data class LibraryArtistItem(
    val name: String,
    val artworkUrl: String?,
    val releases: List<LibraryReleaseItem>,
) {
    val trackCount: Int get() = releases.sumOf { it.tracks.size }
}
