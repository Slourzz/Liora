package com.liora.android.data.model

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val contentUri: Uri,
    val albumArtUri: Uri?,
    /** Carpeta que contiene el archivo; Ajustes la usa para excluirla. */
    val folder: String,
    /** Alarmas, timbres o avisos del teléfono; Ajustes puede ocultarlos. */
    val systemSound: Boolean = false,
    /** Id de Spotify de la pista, cuando la fuente lo trae. */
    val spotifyTrackId: String? = null,
    /** Letras guardadas con la canción; nulo hasta que se obtienen. */
    val lyrics: LyricsResult? = null,
    /** Unix timestamp de MediaStore (segundos); invalida la caché si cambia el archivo. */
    val dateModified: Long = 0L,
    /**
     * Intérprete del álbum. MediaStore puede dejar ARTIST vacío en algunas pistas;
     * este campo permite usar ALBUM_ARTIST como respaldo sin perder el artista
     * específico de la pista cuando sí está disponible.
     */
    val albumArtist: String = "",
) {
    /** Artista válido para la interfaz, evitando etiquetas genéricas del catálogo. */
    val displayArtist: String
        get() = firstUsableArtist(artist, albumArtist)

    /** "Artista • Álbum" sin partes vacías, listo para subtítulos. */
    val subtitle: String
        get() = listOf(displayArtist, album)
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinctBy { it.lowercase() }
            .joinToString(" • ")
}