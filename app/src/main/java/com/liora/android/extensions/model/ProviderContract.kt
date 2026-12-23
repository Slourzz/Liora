package com.liora.android.extensions.model

/**
 * El contrato de proveedores: lo que Liora conoce de una extensión.
 *
 * Liora no sabe nada del interior de una extensión: solo conoce su
 * identificador, los tipos de proveedor que declara y los datos que devuelve.
 */

/** Una pista según la entiende un proveedor externo. */
data class ProviderTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val isrc: String? = null,
    val artworkUrl: String? = null,
    val providerId: String = "",
    /** Identificador de elemento de una playlist remota, distinto del videoId. */
    val remoteSetVideoId: String? = null,
)

/**
 * Identificador interno de una pista de proveedor.
 *
 * Siempre es negativo para no chocar con los ids positivos de MediaStore y se
 * usa en todas las pantallas y en la reproducción, de modo que las letras y
 * portadas guardadas encuentren siempre la misma pista.
 */
fun providerTrackSongId(trackId: String): Long =
    -kotlin.math.abs(trackId.hashCode().toLong()) - 1L

fun ProviderTrack.asSong(): com.liora.android.data.model.Song = com.liora.android.data.model.Song(
    id = providerTrackSongId(id),
    title = title,
    artist = artist,
    album = album,
    duration = durationMs,
    contentUri = android.net.Uri.EMPTY,
    albumArtUri = artworkUrl?.takeIf { it.isNotBlank() }?.let(android.net.Uri::parse),
    folder = "",
)

/** Si una colección es un álbum, una lista, un artista o una categoría. */
enum class ProviderCollectionKind(val wire: String) {
    ALBUM("album"),
    PLAYLIST("playlist"),
    ARTIST("artist"),
    CATEGORY("category"),
    ;

    companion object {
        fun fromWire(value: String): ProviderCollectionKind = when (value.trim().lowercase()) {
            "playlist", "lista", "list" -> PLAYLIST
            "artist", "artista" -> ARTIST
            "category", "categoria", "categoría", "mood", "moods" -> CATEGORY
            else -> ALBUM
        }
    }
}

/**
 * Un álbum o una lista que aparece junto a las canciones.
 *
 * No es una pista: todavía no se puede reproducir directamente, pero sirve
 * para que la búsqueda enseñe el mismo catálogo que YouTube Music y no solo
 * una lista plana de canciones.
 */
data class ProviderCollection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val kind: ProviderCollectionKind = ProviderCollectionKind.ALBUM,
    val providerId: String = "",
    /** El `params` del `browseEndpoint`, para artistas y categorías. */
    val params: String? = null,
)

/** El artista que encabeza la búsqueda, con su foto y su descripción. */
data class ProviderArtist(
    val name: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    val id: String? = null,
    val providerId: String = "",
)

/**
 * Todo lo que la búsqueda sabe de un artista, ya separado para pintarlo.
 *
 * La búsqueda nativa devuelve las pistas y las colecciones en la misma
 * respuesta que el artista. Al tocar la cabecera se guarda este resumen para
 * que la ficha siga teniendo contenido aunque el usuario cierre la búsqueda.
 */
data class ArtistPageData(
    val artist: ProviderArtist,
    val songs: List<ProviderTrack> = emptyList(),
    val releases: List<ProviderCollection> = emptyList(),
) {
    companion object {
        fun from(artist: ProviderArtist, results: ProviderSearchResult): ArtistPageData {
            val name = artist.name.trim()
            fun matches(value: String): Boolean {
                val text = value.trim()
                if (name.isEmpty()) return true
                if (text.isEmpty()) return false
                return text.contains(name, ignoreCase = true) ||
                    name.contains(text, ignoreCase = true)
            }

            val songs = results.tracks
                .filter { matches(it.artist) }
                .ifEmpty { results.tracks }
                .distinctBy { it.id }
            val releases = results.albums
                .filter { matches(it.subtitle) }
                .distinctBy { it.id }
            return ArtistPageData(artist = artist, songs = songs, releases = releases)
        }
    }
}

/** Todo lo que puede devolver una búsqueda de catálogo. */
data class ProviderSearchResult(
    val tracks: List<ProviderTrack> = emptyList(),
    val albums: List<ProviderCollection> = emptyList(),
    val playlists: List<ProviderCollection> = emptyList(),
    val artist: ProviderArtist? = null,
) {
    /** ¿No hay nada que pintar? */
    val isEmpty: Boolean
        get() = tracks.isEmpty() && albums.isEmpty() && playlists.isEmpty() && artist == null
}

/** Una tarjeta del catálogo de Inicio de un proveedor. */
data class ProviderHomeItem(
    val title: String,
    val subtitle: String = "",
    val artworkUrl: String? = null,
    /** La pista, si la tarjeta se puede reproducir directamente. */
    val track: ProviderTrack? = null,
    /** La ficha, si la tarjeta abre un álbum, una lista o un artista. */
    val collection: ProviderCollection? = null,
    val kind: String = "track",
)

/** Una sección del catálogo de Inicio. */
data class ProviderHomeShelf(
    val title: String,
    val subtitle: String = "",
    val items: List<ProviderHomeItem> = emptyList(),
)

/** El catálogo de Inicio completo de un proveedor. */
data class ProviderHomeFeed(
    val shelves: List<ProviderHomeShelf> = emptyList(),
    val continuation: String? = null,
) {
    val isEmpty: Boolean get() = shelves.isEmpty()
}

/**
 * Biblioteca remota de YouTube Music para la cuenta activa.
 *
 * Las playlists y álbumes guardados proceden de la biblioteca de la cuenta;
 * las estanterías recomendadas proceden del Inicio personalizado de YouTube.
 */
data class ProviderYoutubeLibrary(
    val playlists: List<ProviderCollection> = emptyList(),
    val albums: List<ProviderCollection> = emptyList(),
    val artists: List<ProviderCollection> = emptyList(),
    val recommendationShelves: List<ProviderHomeShelf> = emptyList(),
)

/** Una página de búsqueda con el token para pedir la siguiente. */
data class ProviderSearchPage(
    val result: ProviderSearchResult = ProviderSearchResult(),
    val continuation: String? = null,
)

/**
 * Qué se puede hacer con una pista concreta.
 *
 * `kinds` distingue lo que el proveedor ofrece de verdad: una muestra de 30
 * segundos no es una fuente reproducible, y una fuente reproducible no es
 * necesariamente un archivo descargable.
 */
data class Availability(
    val available: Boolean,
    val kinds: List<AudioSourceKind> = emptyList(),
    val reason: String? = null,
    val quality: String? = null,
)

/** La naturaleza de una fuente de audio. */
enum class AudioSourceKind(val wire: String) {
    /** Un fragmento corto para escuchar: no es la canción completa. */
    SAMPLE("sample"),

    /** Un flujo que se puede reproducir entero. */
    PLAYABLE("playable"),

    /** Un archivo completo que se puede descargar. */
    DOWNLOADABLE("downloadable"),
    ;

    companion object {
        fun fromWire(value: String): AudioSourceKind? =
            entries.firstOrNull { it.wire.equals(value.trim(), ignoreCase = true) }
    }
}

/**
 * Una fuente de audio que devuelve un proveedor.
 *
 * `url` es lo que Media3 reproduce o lo que el gestor de descargas guarda.
 * `expiresAtMs` marca los enlaces temporales: un enlace caducado da error
 * explícito en vez de una descarga vacía.
 */
data class AudioSource(
    val kind: AudioSourceKind,
    val url: String,
    val mimeType: String? = null,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val channels: Int? = null,
    val durationMs: Long? = null,
    val expiresAtMs: Long? = null,
    val headers: Map<String, String> = emptyMap(),
    val requiresAuthentication: Boolean = false,
    val notes: String? = null,
) {
    /** ¿El enlace puede haber caducado ya? */
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val expiry = expiresAtMs ?: return false
        return expiry in 1..nowMs
    }
}

/** Una línea de letra con su tiempo. */
data class ProviderLyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

/** La letra que devuelve un proveedor. */
data class ProviderLyrics(
    val lines: List<ProviderLyricLine> = emptyList(),
    val plainText: String = "",
    val provider: String = "",
)

/** El resultado de una descarga hecha por un proveedor. */
data class DownloadResult(
    val success: Boolean,
    val filePath: String? = null,
    val bytesWritten: Long = 0L,
    val error: String? = null,
    val errorType: String? = null,
    /** El tipo del fichero, si el proveedor lo sabe: `audio/mpeg`, `audio/flac`… */
    val mimeType: String? = null,
)

/** Metadatos de una pista. */
interface MetadataProvider {
    /** Los datos de una pista por su identificador. */
    fun getTrack(trackId: String): ProviderTrack?
}

/** Búsqueda de canciones. */
interface TrackSearchProvider {
    /** Las pistas que el proveedor encuentra para una consulta. */
    fun searchTracks(query: String, limit: Int): List<ProviderTrack>

    /**
     * El catálogo que el proveedor encuentra para una consulta.
     *
     * Por defecto solo devuelve pistas: así una extensión antigua sigue
     * funcionando sin cambios. Las que sepan devolver álbumes, listas o
     * artista lo sobrescriben.
     */
    fun searchCatalog(query: String, limit: Int): ProviderSearchResult =
        ProviderSearchResult(tracks = searchTracks(query, limit))

    /**
     * Las pistas de un álbum o una lista.
     *
     * No todas las extensiones saben abrir una colección; las que no, dejan
     * la lista vacía y la app enseña la ficha sin pistas. El identificador es
     * el mismo que devolvió [searchCatalog] en [ProviderCollection.id].
     */
    fun getCollectionTracks(collectionId: String): List<ProviderTrack> = emptyList()
}

/** Fuentes de audio que se pueden reproducir. */
interface AudioSourceProvider {
    /** Si hay fuente para esa pista y de qué tipo. */
    fun checkAvailability(trackId: String): Availability

    /** La fuente con la que se puede reproducir la pista. */
    fun getAudioSource(trackId: String, quality: String?): AudioSource?
}

/** Archivos completos que se pueden descargar. */
interface AudioDownloadProvider {
    /** El origen descargable de una pista. */
    fun getDownloadUrl(trackId: String, quality: String?): AudioSource?

    /**
     * Descarga la pista a [targetPath].
     *
     * @param onProgress se llama con (escritos, total) mientras baja.
     */
    fun download(
        trackId: String,
        quality: String?,
        targetPath: String,
        onProgress: (written: Long, total: Long) -> Unit,
    ): DownloadResult
}

/** Letras. */
interface LyricsProvider {
    /** La letra de una pista, si el proveedor la tiene. */
    fun fetchLyrics(track: ProviderTrack, durationSec: Int): ProviderLyrics?
}

/**
 * Una portada animada: un flujo corto en bucle que sustituye a la carátula
 * quieta mientras suena la canción.
 *
 * `url` es la versión cuadrada (la que encaja en el reproductor) y `urlTall`
 * la vertical, para pantallas donde la portada ocupa más alto que ancho.
 */
data class AnimatedArtwork(
    val url: String,
    val urlTall: String? = null,
    val providerId: String = "",
)

/**
 * Portadas animadas de canciones.
 *
 * Es un proveedor opcional: si la extensión está desactivada o no conoce la
 * canción, Liora se queda con la carátula normal sin cambiar nada más.
 */
interface ArtworkProvider {
    /** La portada animada de una canción, o null si no la hay. */
    fun getAnimatedArtwork(title: String, artist: String, album: String): AnimatedArtwork?
}
