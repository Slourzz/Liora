package com.liora.android.data.downloads

import android.net.Uri
import android.util.LruCache
import com.liora.android.extensions.model.ProviderTrack
import java.text.Normalizer
import java.util.Locale

private data class DownloadKeyInput(
    val providerId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
)

/** Regex precompiladas y claves memoizadas: la biblioteca consulta esto muchas veces al desplazarse. */
private val marksRegex = Regex("\\p{M}+")
private val nonWordRegex = Regex("[^a-z0-9]+")
private val downloadKeyCache = LruCache<DownloadKeyInput, Set<String>>(4096)

/**
 * Una canción que ya se descargó y que Liora puede volver a reproducir sin
 * pedirle nada al proveedor.
 *
 * Se guarda también el título, el artista y el álbum porque los identificadores
 * de un proveedor pueden cambiar entre búsquedas. Con esos datos se reconoce la
 * misma canción aunque el proveedor devuelva otro id.
 */
data class DownloadedTrack(
    val providerId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    /** URI con la que Media3 puede abrir el archivo. */
    val uri: String,
    /** Texto legible para Ajustes y los mensajes. */
    val location: String,
    val fileName: String,
    val format: String? = null,
    val artworkUrl: String? = null,
    val downloadedAt: Long = 0L,
    /** Duración de la pista, para las fichas de álbum guardadas sin conexión. */
    val durationMs: Long = 0L,
    /** Número de pista dentro de su álbum, si se descargó con la colección. */
    val trackNumber: Int? = null,
    /** Si vino de una canción suelta, un álbum, un sencillo o una playlist. */
    val kind: DownloadKind = DownloadKind.SONG,
) {
    /** Las claves con las que se reconoce esta descarga en una búsqueda. */
    fun keys(): Set<String> = downloadKeys(
        providerId = providerId,
        trackId = trackId,
        title = title,
        artist = artist,
        album = album,
    )
}

/** El tipo de descarga, para poder agruparla en la pantalla de descargas. */
enum class DownloadKind(val label: String) {
    SONG("Canción"),
    ALBUM("Álbum"),
    SINGLE("Sencillo"),
    PLAYLIST("Playlist"),
}

/**
 * Una descarga que está ocurriendo ahora mismo.
 *
 * Los datos se guardan aparte del progreso para que el menú de descargas pueda
 * enseñar qué se está bajando, de quién es y de qué tipo, y ofrecer cancelarlo.
 */
data class ActiveDownload(
    val key: String,
    val providerId: String,
    val title: String,
    val artist: String,
    val album: String,
    val kind: DownloadKind,
    val startedAt: Long = System.currentTimeMillis(),
)

/**
 * La descarga de una pista se reconoce por dos vías:
 *  - el id exacto del proveedor, que es lo primero que se mira;
 *  - título + artista (y título + artista + álbum), para cuando el proveedor
 *    cambia el id o la canción se descargó desde otra búsqueda.
 */
fun ProviderTrack.downloadKey(): String =
    if (providerId.isBlank()) trackIdKey(id) else "$providerId:$id"

/** ¿Esta pista ya está descargada, según las claves que conoce la app? */
fun ProviderTrack.isMarkedDownloaded(downloadedKeys: Set<String>): Boolean =
    keys().any { it in downloadedKeys } || ("song:" + normalized(title, artist)) in downloadedKeys

/** Todas las claves que identifican esta pista. */
fun ProviderTrack.keys(): Set<String> = downloadKeys(
    providerId = providerId,
    trackId = id,
    title = title,
    artist = artist,
    album = album,
)

/** Las claves de una canción local o de una descarga ya guardada. */
fun downloadKeys(
    providerId: String,
    trackId: String,
    title: String,
    artist: String,
    album: String,
): Set<String> {
    val input = DownloadKeyInput(providerId, trackId, title, artist, album)
    downloadKeyCache.get(input)?.let { return it }

    val keys = buildSet {
        if (providerId.isNotBlank() && trackId.isNotBlank()) {
            add("${providerId}:$trackId")
        } else if (trackId.isNotBlank()) {
            add(trackIdKey(trackId))
        }

        val song = normalized(title, artist)
        if (song.isNotBlank()) add("song:$song")

        val release = normalized(album, title, artist)
        if (release.isNotBlank()) add("album:$release")
    }
    downloadKeyCache.put(input, keys)
    return keys
}

/** Las claves de una canción que ya está en la biblioteca del teléfono. */
fun localSongKeys(title: String, artist: String, album: String): Set<String> =
    downloadKeys("", "", title, artist, album)

/** URI guardada, si la descarga se puede reproducir directamente. */
fun DownloadedTrack.playbackUri(): Uri? =
    uri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }

private fun trackIdKey(id: String): String = "track:$id"

/**
 * Minúsculas, sin acentos y sin signos: «Final Feelings» y «final feelings!»
 * se reconocen como la misma canción.
 */
internal fun normalized(vararg parts: String): String = parts
    .joinToString("|") { part ->
        Normalizer.normalize(part.trim(), Normalizer.Form.NFD)
            .replace(marksRegex, "")
            .lowercase(Locale.ROOT)
            .replace(nonWordRegex, " ")
            .trim()
    }
    .trim('|')
