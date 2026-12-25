package com.liora.android.data.playlists

import android.net.Uri
import com.liora.android.data.model.Song
import com.liora.android.data.downloads.*
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.model.providerTrackSongId
import java.util.UUID

/**
 * Una pista dentro de una playlist de Liora.
 *
 * Puede venir del catálogo de un proveedor o del propio teléfono. Cuando el
 * usuario ya la tenía descargada se guarda además su archivo local, para que
 * siga sonando sin conexión. El resto de datos viaja con ella: una playlist no
 * debe depender de que el proveedor vuelva a devolver la misma ficha.
 */
data class PlaylistTrack(
    val providerId: String = "",
    val trackId: String = "",
    val title: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    /** Archivo local (`file://` o `content://`) si ya está en el teléfono. */
    val localUri: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    /** setVideoId de YouTube Music: permite eliminar la aparición exacta de una canción. */
    val remoteSetVideoId: String? = null,
    /** La adición ya fue aceptada por la playlist remota vinculada. */
    val remoteSynced: Boolean = false,
) {
    /** La identidad estable para no añadir dos veces la misma pista. */
    val key: String get() = if (providerId.isNotBlank() && trackId.isNotBlank()) {
        "$providerId:$trackId"
    } else if (trackId.isNotBlank()) {
        "track:$trackId"
    } else {
        "local:${normalizedKey(title)}|${normalizedKey(artist)}"
    }

    /** Convierte esta entrada en un objeto Song para resolver metadatos y portadas. */
    fun asSong(): com.liora.android.data.model.Song = com.liora.android.data.model.Song(
        id = providerTrackSongId(trackId),
        title = title,
        artist = artist,
        album = album,
        duration = durationMs,
        contentUri = localUri?.let(android.net.Uri::parse) ?: android.net.Uri.EMPTY,
        albumArtUri = artworkUrl?.takeIf { it.isNotBlank() }?.let(android.net.Uri::parse),
        folder = "",
    )

    /** La pista del proveedor, si esta entrada vino del catálogo. */
    fun asProviderTrack(): ProviderTrack? {
        if (providerId.isBlank() || trackId.isBlank()) return null
        return ProviderTrack(
            id = trackId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            providerId = providerId,
            remoteSetVideoId = remoteSetVideoId,
        )
    }

    /** ¿Esta pista de la playlist ya está descargada? */
    fun isMarkedDownloaded(
        downloadedKeys: Set<String>,
        downloadedUriByKey: Map<String, String> = emptyMap(),
    ): Boolean {
        if (localUri != null) return true
        val prov = asProviderTrack()
        if (prov != null && (prov.keys().any { it in downloadedKeys || it in downloadedUriByKey })) return true
        val keys = com.liora.android.data.downloads.downloadKeys(providerId, trackId, title, artist, album)
        if (keys.any { it in downloadedKeys || it in downloadedUriByKey }) return true
        val songKey = "song:" + com.liora.android.data.downloads.normalized(title, artist)
        return songKey in downloadedKeys || songKey in downloadedUriByKey
    }

    companion object {
        fun from(track: ProviderTrack, localUri: String? = null): PlaylistTrack =
            PlaylistTrack(
                providerId = track.providerId,
                trackId = track.id,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                artworkUrl = track.artworkUrl,
                localUri = localUri,
                remoteSetVideoId = track.remoteSetVideoId,
            )

        fun from(song: Song): PlaylistTrack = PlaylistTrack(
            title = song.title,
            artist = song.artist,
            album = song.album,
            durationMs = song.duration,
            artworkUrl = song.albumArtUri?.toString(),
            localUri = song.contentUri.takeIf { it != Uri.EMPTY }?.toString(),
        )

        private fun normalizedKey(value: String): String =
            value.trim().lowercase().replace(Regex("\\s+"), " ")
    }
}

/**
 * Una playlist creada dentro de Liora.
 *
 * La portada es opcional: si no se elige una, se usa la de la primera pista.
 * Se guarda una ruta de archivo copiada a la carpeta privada de la app para que
 * el editor no dependa de permisos de galería que caducan.
 */
data class LioraPlaylist(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val coverPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val tracks: List<PlaylistTrack> = emptyList(),
    /** ID real de YouTube Music. Si es null, la lista aún solo existe en Liora. */
    val remotePlaylistId: String? = null,
    /** Cuenta de Google propietaria de la playlist remota. */
    val remoteAccountId: String? = null,
    /** PRIVATE, UNLISTED o PUBLIC, como en YouTube Music. */
    val privacyStatus: String = "PRIVATE",
    val description: String = "",
    /** Nombre del autor/creador de la playlist (p. ej. el canal de YouTube). */
    val authorName: String? = null,
) {
    /**
     * Portadas para la carátula automática, en orden de adición.
     *
     * Se ordena por [PlaylistTrack.addedAt] para que reordenar las canciones no
     * cambie la portada generada. La UI decide si usa una sola imagen (1-3
     * pistas) o un mosaico 2x2 (4 o más).
     */
    val autoCoverUrls: List<String?>
        get() = tracks.sortedBy { it.addedAt }.map { it.artworkUrl }

    /** Portadas automáticas solo si el usuario no eligió una portada propia. */
    val generatedCoverUrls: List<String?>
        get() = if (coverPath.isNullOrBlank()) autoCoverUrls else emptyList()

    /** La portada elegida o, si no hay, la de la primera canción añadida. */
    val coverUrl: String?
        get() = coverPath?.takeIf { it.isNotBlank() }
            ?: autoCoverUrls.firstOrNull()?.takeIf { it.isNotBlank() }

    /** La línea corta que resume la lista. */
    val subtitle: String
        get() {
            val count = when (tracks.size) {
                0 -> "Sin canciones"
                1 -> "1 canción"
                else -> "${tracks.size} canciones"
            }
            val creator = authorName?.trim()?.takeIf { it.isNotBlank() }
            if (creator != null) return "$creator · $count"
            val artist = tracks.map { it.artist }.filter { it.isNotBlank() }.distinct()
            return if (artist.size == 1) "$artist · $count" else count
        }

    fun contains(track: PlaylistTrack): Boolean = tracks.any { it.key == track.key }
}
