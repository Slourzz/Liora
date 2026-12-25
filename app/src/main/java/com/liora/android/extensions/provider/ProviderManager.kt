package com.liora.android.extensions.provider

import com.liora.android.data.identification.SearchNameSimilarity
import com.liora.android.data.model.Song
import com.liora.android.extensions.model.AnimatedArtwork
import com.liora.android.extensions.model.AudioSource
import com.liora.android.extensions.model.AudioSourceKind
import com.liora.android.extensions.model.Availability
import com.liora.android.extensions.model.ExtensionException
import com.liora.android.extensions.model.ProviderArtist
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderHomeFeed
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.extensions.model.ProviderLyrics
import com.liora.android.extensions.model.ProviderSearchPage
import com.liora.android.extensions.model.ProviderSearchResult
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.model.ProviderYoutubeLibrary
import com.liora.android.extensions.model.ProviderType
import com.liora.android.extensions.net.hostOf
import com.liora.android.extensions.youtube.YoutubeResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Enrutador de fuentes de música.
 *
 * YouTube Music es un proveedor integrado en Liora (Innertube + Media3), no
 * una extensión JavaScript. El registro sigue atendiendo proveedores externos;
 * las peticiones de YouTube siempre pasan por [YoutubeResolver].
 */
class ProviderManager(
    private val registry: ProviderRegistry,
    /**
     * El motor nativo de YouTube Music.
     *
     * Sus búsquedas, biblioteca y resoluciones se hacen directamente aquí;
     * no necesita un paquete JavaScript ni un runtime de extensión.
     */
    private val youtube: YoutubeResolver? = null,
) {

    data class ResolvedPlaybackStreams(
        val audio: AudioSource,
        val video: AudioSource? = null,
        val isVideoHls: Boolean = false,
        val musicVideoType: String? = null,
    )

    /** Convierte una pista nativa al contrato de proveedores. */
    private fun YoutubeResolver.SearchTrack.toProvider(extensionId: String): ProviderTrack =
        ProviderTrack(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            providerId = extensionId,
            remoteSetVideoId = remoteSetVideoId,
        )

    /** Convierte una colección nativa al contrato de proveedores. */
    private fun YoutubeResolver.SearchCollection.toProvider(
        extensionId: String,
    ): ProviderCollection = ProviderCollection(
        id = id,
        title = title,
        subtitle = subtitle,
        artworkUrl = artworkUrl,
        kind = when (kind.trim().lowercase()) {
            "playlist" -> ProviderCollectionKind.PLAYLIST
            "artist" -> ProviderCollectionKind.ARTIST
            else -> ProviderCollectionKind.ALBUM
        },
        providerId = extensionId,
    )

    /** Convierte el catálogo nativo al contrato de proveedores. */
    private fun YoutubeResolver.SearchCatalog.toProvider(
        extensionId: String,
    ): ProviderSearchResult = ProviderSearchResult(
        tracks = tracks.map { it.toProvider(extensionId) },
        albums = albums.map { it.toProvider(extensionId) },
        playlists = playlists.map { it.toProvider(extensionId) },
        artist = artist?.let {
            ProviderArtist(
                name = it.name,
                subtitle = it.subtitle,
                artworkUrl = it.artworkUrl,
                id = it.browseId,
                providerId = extensionId,
            )
        },
    )

    /** Una búsqueda del catálogo integrada en Liora, sin paquete JS. */
    private suspend fun nativeCatalog(
        query: String,
        limit: Int,
        collectionLimit: Int,
        onTracks: ((List<ProviderTrack>) -> Unit)?,
    ): ProviderSearchResult {
        val resolver = youtube ?: return ProviderSearchResult()
        return withTimeout(PROVIDER_TIMEOUT_MS) {
            try {
                resolver.searchCatalog(query, limit, collectionLimit) { tracks ->
                    onTracks?.invoke(tracks.map { it.toProvider(YOUTUBE_PROVIDER_ID) })
                }.toProvider(YOUTUBE_PROVIDER_ID)
            } catch (error: YoutubeResolver.SearchException) {
                throw ExtensionException.ProviderFailure(
                    YOUTUBE_PROVIDER_ID,
                    error.message ?: "YouTube Music no pudo completar la búsqueda",
                    error,
                )
            }
        }
    }

    /** Una fuente nativa de YouTube Music, con el mismo formato del contrato. */
    private fun YoutubeResolver.Resolved.toAudioSource(kind: AudioSourceKind): AudioSource =
        AudioSource(
            kind = kind,
            url = url,
            mimeType = mimeType?.substringBefore(";")?.trim()?.ifBlank { null },
            bitrateKbps = bitrate?.div(1_000)?.takeIf { it > 0 },
            sampleRateHz = sampleRate?.takeIf { it > 0 },
            durationMs = durationMs,
            expiresAtMs = expiresAtMs,
            headers = headers,
            notes = "Fuente de YouTube Music resuelta con InnerTubeX ($clientName)",
        )

    /** Convierte una tarjeta del Inicio nativo al contrato de proveedores. */
    private fun YoutubeResolver.HomeItem.toProvider(extensionId: String): ProviderHomeItem {
        val track = videoId?.takeIf(String::isNotBlank)?.let { id ->
            ProviderTrack(
                id = id,
                title = title,
                artist = subtitle.substringBefore(" • ").trim(),
                album = "",
                durationMs = 0L,
                artworkUrl = artworkUrl,
                providerId = extensionId,
            )
        }
        val collectionKind = when {
            kind.equals("artist", ignoreCase = true) -> ProviderCollectionKind.ARTIST
            kind.equals("category", ignoreCase = true) -> ProviderCollectionKind.CATEGORY
            kind.equals("browse", ignoreCase = true) -> ProviderCollectionKind.CATEGORY
            kind.equals("album", ignoreCase = true) -> ProviderCollectionKind.ALBUM
            else -> ProviderCollectionKind.PLAYLIST
        }
        val collection = if (track == null) {
            browseId?.takeIf(String::isNotBlank)?.let { id ->
                ProviderCollection(
                    id = id,
                    title = title,
                    subtitle = subtitle,
                    artworkUrl = artworkUrl,
                    kind = collectionKind,
                    providerId = extensionId,
                    params = params,
                )
            }
        } else {
            null
        }
        return ProviderHomeItem(
            title = title,
            subtitle = subtitle,
            artworkUrl = artworkUrl,
            track = track,
            collection = collection,
            kind = kind,
        )
    }

    /** Convierte una estantería del Inicio nativo al contrato de proveedores. */
    private fun YoutubeResolver.HomeShelf.toProvider(extensionId: String): ProviderHomeShelf =
        ProviderHomeShelf(
            title = title,
            subtitle = subtitle,
            items = items.map { it.toProvider(extensionId) },
        )

    /** El catálogo de YouTube Music es nativo; no se busca una ProviderEntry. */
    private fun homeProvider(): YoutubeResolver? = youtube

    /**
     * Descarga la biblioteca y las recomendaciones personalizadas de YouTube Music.
     * Cada endpoint falla de forma independiente para no ocultar la sección que sí
     * haya respondido (por ejemplo, playlists guardadas aunque los mixes fallen).
     */
    suspend fun youtubeMusicLibrary(): ProviderYoutubeLibrary = withContext(Dispatchers.IO) {
        val resolver = youtube ?: return@withContext ProviderYoutubeLibrary()
        try {
            withTimeout(PROVIDER_TIMEOUT_MS) {
                val playlistsTask = async {
                    try { resolver.libraryPlaylists().map { it.toProvider(YOUTUBE_PROVIDER_ID) } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (error: Exception) {
                        com.liora.android.extensions.ExtLog.w("YT playlists biblioteca: ${error.message}")
                        emptyList()
                    }
                }
                val albumsTask = async {
                    try { resolver.libraryAlbums().map { it.toProvider(YOUTUBE_PROVIDER_ID) } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (error: Exception) {
                        com.liora.android.extensions.ExtLog.w("YT álbumes biblioteca: ${error.message}")
                        emptyList()
                    }
                }
                val artistsTask = async {
                    try { resolver.libraryArtists().map { it.toProvider(YOUTUBE_PROVIDER_ID) } }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (error: Exception) {
                        com.liora.android.extensions.ExtLog.w("YT artistas biblioteca: ${error.message}")
                        emptyList()
                    }
                }
                val homeTask = async {
                    try { resolver.home() }
                    catch (cancel: CancellationException) { throw cancel }
                    catch (error: Exception) {
                        com.liora.android.extensions.ExtLog.w("YT recomendaciones biblioteca: ${error.message}")
                        null
                    }
                }
                val playlists = playlistsTask.await()
                val albums = albumsTask.await()
                val artists = artistsTask.await()
                val home = homeTask.await()
                val savedIds = playlists.mapTo(mutableSetOf()) { it.id }
                val recommendations = home?.shelves.orEmpty().mapNotNull { shelf ->
                    val items = shelf.items.map { it.toProvider(YOUTUBE_PROVIDER_ID) }
                        .filter { item ->
                            val collection = item.collection
                            collection != null && collection.kind == ProviderCollectionKind.PLAYLIST &&
                                    collection.id !in savedIds
                        }
                    ProviderHomeShelf(title = shelf.title, subtitle = shelf.subtitle, items = items)
                        .takeIf { it.items.isNotEmpty() }
                }
                ProviderYoutubeLibrary(
                    playlists = playlists,
                    albums = albums,
                    artists = artists,
                    recommendationShelves = recommendations,
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            com.liora.android.extensions.ExtLog.e("No se pudo cargar la biblioteca de YouTube Music: ${error.message}", error)
            throw error
        }
    }

    suspend fun homeFeed(): ProviderHomeFeed = withContext(Dispatchers.IO) {
        val resolver = homeProvider() ?: return@withContext ProviderHomeFeed()
        try {
            withTimeout(PROVIDER_TIMEOUT_MS) {
                val feed = resolver.home()
                ProviderHomeFeed(
                    shelves = feed.shelves.map { it.toProvider(YOUTUBE_PROVIDER_ID) },
                    continuation = feed.continuation,
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            com.liora.android.extensions.ExtLog.e("YouTube Music no pudo cargar Inicio: ${error.message}", error)
            throw error
        }
    }

    /** La página siguiente del Inicio integrado de YouTube Music. */
    suspend fun homeFeedMore(token: String): ProviderHomeFeed = withContext(Dispatchers.IO) {
        val resolver = homeProvider() ?: return@withContext ProviderHomeFeed()
        try {
            withTimeout(PROVIDER_TIMEOUT_MS) {
                val feed = resolver.moreHome(token)
                ProviderHomeFeed(
                    shelves = feed.shelves.map { it.toProvider(YOUTUBE_PROVIDER_ID) },
                    continuation = feed.continuation,
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            com.liora.android.extensions.ExtLog.e("YouTube Music no pudo cargar más Inicio: ${error.message}", error)
            throw error
        }
    }

    /** Abre un artista o una categoría usando el browse nativo de Innertube. */
    suspend fun browseFeed(browseId: String, params: String? = null): ProviderHomeFeed =
        withContext(Dispatchers.IO) {
            val resolver = homeProvider() ?: return@withContext ProviderHomeFeed()
            try {
                withTimeout(PROVIDER_TIMEOUT_MS) {
                    val feed = resolver.browseShelves(browseId, params)
                    ProviderHomeFeed(
                        shelves = feed.shelves.map { it.toProvider(YOUTUBE_PROVIDER_ID) },
                        continuation = feed.continuation,
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                com.liora.android.extensions.ExtLog.e("YouTube Music no pudo abrir $browseId: ${error.message}", error)
                throw error
            }
        }

    /** Las sugerencias de YouTube Music; el motor está integrado en Liora. */
    suspend fun searchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val resolver = youtube ?: return@withContext emptyList()
        try {
            withTimeout(PROVIDER_TIMEOUT_MS) { resolver.searchSuggestions(query) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            com.liora.android.extensions.ExtLog.w("Sugerencias de YouTube Music: ${error.message}")
            emptyList()
        }
    }

    /** Búsqueda filtrada nativa de YouTube Music, sin dependencia de extensiones. */
    suspend fun searchFiltered(
        query: String,
        filter: YoutubeResolver.SearchFilter,
        limit: Int = 40,
        token: String? = null,
    ): ProviderSearchPage = withContext(Dispatchers.IO) {
        val resolver = homeProvider() ?: return@withContext ProviderSearchPage()
        try {
            withTimeout(PROVIDER_TIMEOUT_MS) {
                val page = resolver.searchFiltered(query, filter, limit, token)
                ProviderSearchPage(
                    result = page.catalog.toProvider(YOUTUBE_PROVIDER_ID),
                    continuation = page.continuation,
                )
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            com.liora.android.extensions.ExtLog.e("Búsqueda de YouTube Music falló: ${error.message}", error)
            throw error
        }
    }

    /**
     * Busca en todos los proveedores de búsqueda.
     *
     * Los proveedores se consultan a la vez. Uno lento (o caído) no retrasa a
     * los demás: cada uno tiene su propio plazo y, si no contesta, se descarta
     * su resultado. Al final se intercalan en el orden de los proveedores,
     * primero los del proveedor con mejor coincidencia, sin repetir pistas.
     */
    suspend fun searchTracks(query: String, limit: Int = 20): List<ProviderTrack> =
        withContext(Dispatchers.IO) {
            val candidates = registry.providers(ProviderType.TRACK_SEARCH)
                .filterNot { it.extensionId == YOUTUBE_PROVIDER_ID }
            val (nativeResult, results) = coroutineScope {
                val nativeTask = async<Result<List<ProviderTrack>>> {
                    val resolver = youtube ?: return@async Result.success(emptyList())
                    try {
                        Result.success(
                            withTimeout(PROVIDER_TIMEOUT_MS) {
                                resolver.search(query, limit).map { it.toProvider(YOUTUBE_PROVIDER_ID) }
                            },
                        )
                    } catch (timeout: TimeoutCancellationException) {
                        Result.failure(timeout)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                }
                val externalTasks = candidates.map { entry ->
                    async {
                        val result = try {
                            Result.success(withTimeout(PROVIDER_TIMEOUT_MS) {
                                entry.runtime.searchTracks(query, limit)
                            })
                        } catch (timeout: TimeoutCancellationException) {
                            Result.failure<List<ProviderTrack>>(
                                ExtensionException.ProviderTimeout(entry.extensionId, PROVIDER_TIMEOUT_MS),
                            )
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Exception) {
                            Result.failure(error)
                        }
                        entry to result
                    }
                }.awaitAll()
                nativeTask.await() to externalTasks
            }

            val found = mutableListOf<ProviderTrack>()
            val seen = mutableSetOf<String>()
            nativeResult.getOrElse { error ->
                com.liora.android.extensions.ExtLog.w("YouTube Music no pudo buscar '$query': ${error.message}", error)
                emptyList()
            }.forEach { track ->
                if (seen.add("${track.providerId}:${track.id}")) found += track
            }
            for ((entry, result) in results) {
                val tracks = result.getOrElse { error ->
                    if (error is ExtensionException.ProviderTimeout) {
                        com.liora.android.extensions.ExtLog.w(
                            "El proveedor '${entry.extensionId}' no respondió en ${PROVIDER_TIMEOUT_MS / 1000} s",
                        )
                    } else {
                        com.liora.android.extensions.ExtLog.w(
                            "El proveedor '${entry.extensionId}' falló en la búsqueda: ${error.message}", error,
                        )
                        registry.setError(entry.extensionId, error.message)
                    }
                    emptyList()
                }
                tracks.forEach { track ->
                    if (seen.add("${track.providerId}:${track.id}")) found += track
                }
            }
            found.take(limit)
        }

    /**
     * La portada de una canción en YouTube Music.
     *
     * La usa el ajuste "Proveedor de portadas" cuando se elige YT Music. La
     * búsqueda se puntúa por título y artista para no devolver la miniatura de
     * otra versión; una coincidencia floja se descarta para que la canción
     * conserve su carátula anterior.
     */
    suspend fun coverArtwork(
        title: String,
        artist: String,
        album: String = "",
    ): String? = withContext(Dispatchers.IO) {
        val resolver = youtube ?: return@withContext null
        val query = listOf(artist, title, album)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (query.isBlank()) return@withContext null

        try {
            val candidates = withTimeout(PROVIDER_TIMEOUT_MS) {
                resolver.search(query, limit = 8)
            }
            val scored = candidates
                .filterNot { it.artworkUrl.isNullOrBlank() }
                .map { track ->
                    SearchNameSimilarity.score(title, artist, track.title, track.artist) to track
                }
            val (score, best) = scored.maxByOrNull { it.first } ?: return@withContext null
            if (score < 0.62) return@withContext null
            best.artworkUrl
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            com.liora.android.extensions.ExtLog.w(
                "YT Music no dio portada para '$query': ${error.message}",
            )
            null
        }
    }

    /**
     * La portada animada de una canción, según las extensiones de portadas.
     *
     * Se pregunta por orden a las extensiones activas. La URL que entregan se
     * comprueba contra sus permisos de red, igual que una fuente de audio: una
     * extensión no puede colar un flujo de un dominio que no le corresponde.
     */
    suspend fun animatedArtwork(
        title: String,
        artist: String,
        album: String,
    ): AnimatedArtwork? = withContext(Dispatchers.IO) {
        if (title.isBlank() && album.isBlank()) return@withContext null
        for (entry in registry.providers(ProviderType.ARTWORK)) {
            val artwork = runCatching {
                entry.runtime.getAnimatedArtwork(title, artist, album)
            }.getOrElse { error ->
                com.liora.android.extensions.ExtLog.w(
                    "La extensión de portadas '${entry.extensionId}' falló: ${error.message}",
                )
                null
            } ?: continue

            val host = hostOf(artwork.url)
            if (!entry.allowsDomain(host)) {
                com.liora.android.extensions.ExtLog.w(
                    "La extensión de portadas '${entry.extensionId}' devolvió '$host', un dominio sin permiso",
                )
                continue
            }
            return@withContext artwork.copy(providerId = entry.extensionId)
        }
        null
    }

    /**
     * Busca el catálogo completo de los proveedores: pistas, álbumes, listas
     * y artista.
     *
     * Es la búsqueda que alimenta la pantalla de resultados. Se hace en
     * paralelo, igual que [searchTracks], para que un proveedor lento no
     * retrase a los demás.
     */
    suspend fun searchCatalog(
        query: String,
        limit: Int = 20,
        collectionLimit: Int = 12,
        onPartial: ((ProviderSearchResult) -> Unit)? = null,
    ): ProviderSearchResult = withContext(Dispatchers.IO) {
        val candidates = registry.providers(ProviderType.TRACK_SEARCH)
            .filterNot { it.extensionId == YOUTUBE_PROVIDER_ID }
        val (nativeResult, results) = coroutineScope {
            val nativeTask = async<Result<ProviderSearchResult>> {
                if (youtube == null) return@async Result.success(ProviderSearchResult())
                try {
                    Result.success(
                        nativeCatalog(
                            query = query,
                            limit = limit,
                            collectionLimit = collectionLimit,
                            onTracks = { tracks ->
                                if (tracks.isNotEmpty()) onPartial?.invoke(ProviderSearchResult(tracks = tracks))
                            },
                        ),
                    )
                } catch (timeout: TimeoutCancellationException) {
                    Result.failure(timeout)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    Result.failure(error)
                }
            }
            val externalTasks = candidates.map { entry ->
                async {
                    val result = try {
                        Result.success(withTimeout(PROVIDER_TIMEOUT_MS) {
                            entry.runtime.searchCatalog(query, limit)
                        })
                    } catch (timeout: TimeoutCancellationException) {
                        Result.failure<ProviderSearchResult>(
                            ExtensionException.ProviderTimeout(entry.extensionId, PROVIDER_TIMEOUT_MS),
                        )
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        Result.failure(error)
                    }
                    entry to result
                }
            }.awaitAll()
            nativeTask.await() to externalTasks
        }

        val tracks = mutableListOf<ProviderTrack>()
        val albums = LinkedHashMap<String, ProviderCollection>()
        val playlists = LinkedHashMap<String, ProviderCollection>()
        val seenTracks = mutableSetOf<String>()
        var artist: ProviderArtist? = null

        fun merge(found: ProviderSearchResult) {
            for (track in found.tracks) {
                if (seenTracks.add("${track.providerId}:${track.id}")) tracks += track
            }
            found.albums.forEach { albums.putIfAbsent("${it.providerId}:${it.id}", it) }
            found.playlists.forEach { playlists.putIfAbsent("${it.providerId}:${it.id}", it) }
            if (artist == null && found.artist != null) artist = found.artist
        }

        nativeResult.onFailure { error ->
            com.liora.android.extensions.ExtLog.w("Catálogo nativo de YouTube Music falló: ${error.message}", error)
        }.getOrNull()?.let(::merge)

        for ((entry, result) in results) {
            val found = result.getOrElse { error ->
                if (error is ExtensionException.ProviderTimeout) {
                    com.liora.android.extensions.ExtLog.w(
                        "El proveedor '${entry.extensionId}' no respondió en ${PROVIDER_TIMEOUT_MS / 1000} s",
                    )
                } else {
                    com.liora.android.extensions.ExtLog.w(
                        "El proveedor '${entry.extensionId}' falló en la búsqueda: ${error.message}", error,
                    )
                    registry.setError(entry.extensionId, error.message)
                }
                ProviderSearchResult()
            }
            merge(found)
        }

        ProviderSearchResult(
            tracks = tracks.take(limit),
            albums = albums.values.take(collectionLimit),
            playlists = playlists.values.take(collectionLimit),
            artist = artist,
        )
    }

    /**
     * Abre un álbum o una lista y devuelve sus pistas.
     *
     * Se usa el mismo proveedor que dio la colección: el id solo tiene
     * sentido dentro de esa extensión. Si no sabe abrirla, se lanza un error
     * para que la ficha pueda explicarlo en vez de quedarse cargando.
     */
    suspend fun collectionTracks(collection: ProviderCollection): List<ProviderTrack> =
        withContext(Dispatchers.IO) {
            withTimeout(PROVIDER_TIMEOUT_MS) {
                if (collection.providerId == YOUTUBE_PROVIDER_ID && youtube != null) {
                    try {
                        youtube.collectionTracks(collection.id)
                            .map { it.toProvider(YOUTUBE_PROVIDER_ID) }
                    } catch (error: YoutubeResolver.SearchException) {
                        throw ExtensionException.ProviderFailure(
                            YOUTUBE_PROVIDER_ID,
                            error.message ?: "YouTube Music no pudo abrir la colección",
                            error,
                        )
                    }
                } else {
                    val entry = registry.find(collection.providerId)
                        ?: throw ExtensionException.ProviderFailure(
                            collection.providerId,
                            "La extensión que dio la colección ya no está instalada",
                        )
                    if (!entry.provides(ProviderType.TRACK_SEARCH)) {
                        throw ExtensionException.NotSupported(entry.extensionId, "abrir colecciones")
                    }
                    entry.runtime.getCollectionTracks(collection.id)
                }
            }
        }

    /**
     * Recupera la radio real de YouTube Music asociada a un vídeo.
     *
     * YouTube Music identifica esta estación con el playlistId RDAMVM +
     * videoId y la sirve por /next (no por /browse, que responde 400).
     */
    suspend fun radioTracks(trackId: String, limit: Int = 40): List<ProviderTrack> =
        withContext(Dispatchers.IO) {
            val cleanId = trackId.trim()
            val resolver = youtube ?: return@withContext emptyList()
            if (cleanId.isEmpty()) return@withContext emptyList()
            try {
                withTimeout(PROVIDER_TIMEOUT_MS) {
                    resolver.radioTracks(cleanId, limit.coerceIn(1, 100))
                        .map { it.toProvider(YOUTUBE_PROVIDER_ID) }
                        .distinctBy { it.id }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: YoutubeResolver.SearchException) {
                throw ExtensionException.ProviderFailure(
                    YOUTUBE_PROVIDER_ID,
                    error.message ?: "YouTube Music no pudo iniciar la radio",
                    error,
                )
            }
        }

    /**
     * Busca la pista que corresponde a una canción local.
     *
     * Se pregunta a los proveedores de búsqueda y se puntúa con el mismo
     * criterio que usa Liora para identificar canciones (`SearchNameSimilarity`),
     * de modo que la comparación con la canción local sea coherente con el
     * resto de la app.
     */
    suspend fun resolveSong(song: Song, limit: Int = 20): ProviderTrack? =
        withContext(Dispatchers.IO) {
            val candidates = searchTracks("${song.title} ${song.artist}", limit)
            bestMatch(song.title, song.artist, song.duration, candidates)
        }

    /**
     * La mejor coincidencia entre una canción local y una lista de candidatas.
     *
     * Se puntúa con el mismo criterio que usa Liora para identificar canciones
     * (`SearchNameSimilarity`), de modo que la comparación con la canción
     * local sea coherente con el resto de la app.
     */
    fun bestMatch(
        title: String,
        artist: String,
        durationMs: Long,
        candidates: List<ProviderTrack>,
    ): ProviderTrack? {
        var best: ProviderTrack? = null
        var bestScore = 0.0
        for (candidate in candidates) {
            val score = SearchNameSimilarity.score(
                title = title,
                artist = artist,
                candidateTitle = candidate.title,
                candidateArtist = candidate.artist,
            )
            val total = score - durationMismatch(durationMs, candidate.durationMs)
            if (total > bestScore) {
                bestScore = total
                best = candidate
            }
        }
        return best?.takeIf { bestScore >= SearchNameSimilarity.MatchThreshold }
    }

    /**
     * Cuánto penaliza que las duraciones no cuadren.
     *
     * Dos canciones con el mismo nombre pero de distinta duración rara vez son
     * la misma grabación: se resta una parte proporcional a la diferencia.
     */
    private fun durationMismatch(localMs: Long, candidateMs: Long): Double {
        if (localMs <= 0L || candidateMs <= 0L) return 0.0
        val difference = kotlin.math.abs(localMs - candidateMs).toDouble()
        val ratio = difference / maxOf(localMs, candidateMs).toDouble()
        return (ratio * 0.5).coerceAtMost(0.5)
    }

    /**
     * La ficha completa de una pista, tal y como la ve el proveedor.
     *
     * La busqueda no siempre trae el artista ni el album: la ficha completa
     * sale del proveedor, que es quien la sabe.
     */
    suspend fun trackOf(trackId: String): ProviderTrack? = withContext(Dispatchers.IO) {
        for (entry in registry.providers(ProviderType.METADATA)) {
            val track = runCatching { entry.runtime.getTrack(trackId) }
                .getOrElse { error ->
                    registry.setError(entry.extensionId, error.message)
                    null
                }
            if (track != null) return@withContext track
        }
        null
    }

    /**
     * La fuente con la que se puede reproducir una pista.
     *
     * Se pregunta a los proveedores de audio por orden; el primero que
     * devuelve una fuente válida sirve. Los que fallan se saltan.
     *
     * Antes de devolverla se comprueba que el proveedor tenga permiso para
     * hablar con el dominio de la fuente: una extensión no puede entregar una
     * URL de un sitio que no le está permitido.
     */
    suspend fun audioSource(
        trackId: String,
        quality: String? = null,
        providerId: String? = null,
    ): AudioSource? = withContext(Dispatchers.IO) {
        if (providerId == YOUTUBE_PROVIDER_ID && youtube != null) {
            return@withContext runCatching {
                youtube.resolve(trackId).toAudioSource(AudioSourceKind.PLAYABLE)
            }.getOrElse { error ->
                com.liora.android.extensions.ExtLog.w("YT no pudo resolver $trackId: ${error.message}")
                null
            }
        }
        for (entry in registry.providers(ProviderType.AUDIO_SOURCE)
            .filterNot { it.extensionId == YOUTUBE_PROVIDER_ID }
        ) {
            val source = runCatching { entry.runtime.getAudioSource(trackId, quality) }
                .getOrElse { error ->
                    registry.setError(entry.extensionId, error.message)
                    null
                }
            if (source == null) continue
            val host = hostOf(source.url)
            if (!entry.allowsDomain(host)) {
                registry.setError(
                    entry.extensionId,
                    "La fuente apunta a '$host', un dominio sin permiso",
                )
                continue
            }
            return@withContext source
        }
        null
    }

    /**
     * Resuelve los flujos de reproducción de YouTube Music (audio y, si se solicita
     * y está disponible, el stream de vídeo adaptativo para combinar con Media3).
     */
    suspend fun youtubePlaybackStreams(
        trackId: String,
        preferVideo: Boolean,
        maxVideoHeight: Int? = null,
        videoOnlyProbe: Boolean = false,
    ): ResolvedPlaybackStreams? = withContext(Dispatchers.IO) {
        val resolver = youtube ?: return@withContext null
        runCatching {
            val resolved = resolver.resolve(
                trackId,
                preferVideo = preferVideo,
                maxVideoHeight = maxVideoHeight,
                videoOnlyProbe = videoOnlyProbe,
            )
            val audio = resolved.toAudioSource(AudioSourceKind.PLAYABLE)
            // Una pista ATV no aporta videoclip: su flujo visual es la portada.
            val video = resolved.videoUrl
                ?.takeIf { !resolved.isStaticArtTrack }
                ?.takeIf { it.isNotBlank() }
                ?.let { vUrl ->
                AudioSource(
                    kind = AudioSourceKind.PLAYABLE,
                    url = vUrl,
                    mimeType = resolved.videoMimeType?.substringBefore(";")?.trim()?.ifBlank { null },
                    bitrateKbps = resolved.videoBitrate?.div(1_000)?.takeIf { it > 0 },
                    sampleRateHz = null,
                    durationMs = resolved.durationMs,
                    expiresAtMs = resolved.expiresAtMs,
                    headers = resolved.headers,
                    notes = "Vídeo de YouTube Music ${resolved.videoHeight ?: ""}p (${resolved.clientName})",
                )
            }
            val isVideoHls = video != null && (
                    video.mimeType?.contains("mpegurl", ignoreCase = true) == true ||
                            video.mimeType?.contains("m3u8", ignoreCase = true) == true ||
                            video.url.contains(".m3u8", ignoreCase = true) ||
                            video.url.contains("/hls_", ignoreCase = true) ||
                            video.url.contains("manifest/hls", ignoreCase = true)
                    )
            ResolvedPlaybackStreams(
                audio = audio,
                video = video,
                isVideoHls = isVideoHls,
                musicVideoType = resolved.musicVideoType,
            )
        }.getOrElse { error ->
            com.liora.android.extensions.ExtLog.w("YT no pudo resolver streams de $trackId: ${error.message}")
            null
        }
    }

    /** Invalida la resolución cacheada de un vídeo para pedir una URL nueva. */
    fun invalidateYoutubeVideo(videoId: String) {
        youtube?.invalidateVideoCache(videoId)
    }

    /** Invalida la resolución cacheada de audio para pedir una URL nueva tras un 403. */
    fun invalidateYoutubeAudio(videoId: String) {
        youtube?.invalidateAudioCache(videoId)
    }

    /** La disponibilidad de una pista, según los proveedores de audio. */
    suspend fun availability(trackId: String): Availability = withContext(Dispatchers.IO) {
        for (entry in (registry.providers(ProviderType.AUDIO_SOURCE) +
                registry.providers(ProviderType.AUDIO_DOWNLOAD)).distinctBy { it.extensionId }
            .filterNot { it.extensionId == YOUTUBE_PROVIDER_ID }
        ) {
            val availability = runCatching { entry.runtime.checkAvailability(trackId) }
                .getOrElse { error ->
                    registry.setError(entry.extensionId, error.message)
                    null
                }
            if (availability != null && availability.available) return@withContext availability
        }
        Availability(false, reason = "Ningún proveedor tiene esta pista")
    }

    /**
     * El origen descargable de una pista, si el proveedor lo ofrece.
     *
     * Para YouTube Music se resuelve directamente en el motor nativo; así la
     * descarga no depende de que la extensión esté libre.
     */
    suspend fun downloadSource(
        provider: ProviderEntry,
        trackId: String,
        quality: String? = null,
    ): AudioSource? = withContext(Dispatchers.IO) {
        if (provider.extensionId == YOUTUBE_PROVIDER_ID && youtube != null) {
            return@withContext runCatching {
                youtube.resolve(trackId).toAudioSource(AudioSourceKind.DOWNLOADABLE)
            }.getOrElse { error ->
                com.liora.android.extensions.ExtLog.w("YT no pudo resolver descarga $trackId: ${error.message}")
                null
            }
        }
        val source = runCatching { provider.runtime.getDownloadUrl(trackId, quality) }
            .getOrElse { error ->
                registry.setError(provider.extensionId, error.message)
                null
            }
        if (source == null) return@withContext null
        val host = hostOf(source.url)
        if (!provider.allowsDomain(host)) {
            registry.setError(
                provider.extensionId,
                "La descarga apunta a '$host', un dominio sin permiso",
            )
            return@withContext null
        }
        source
    }

    /** Resuelve una fuente descargable para un proveedor concreto o el primero disponible. */
    suspend fun downloadSource(
        trackId: String,
        quality: String? = null,
        providerId: String? = null,
    ): AudioSource? = withContext(Dispatchers.IO) {
        if (providerId == YOUTUBE_PROVIDER_ID && youtube != null) {
            return@withContext runCatching {
                youtube.resolve(trackId).toAudioSource(AudioSourceKind.DOWNLOADABLE)
            }.getOrElse { error ->
                com.liora.android.extensions.ExtLog.w("YT no pudo resolver descarga $trackId: ${error.message}")
                null
            }
        }
        val candidates = if (providerId != null) {
            listOfNotNull(registry.find(providerId))
        } else {
            registry.providers(ProviderType.AUDIO_DOWNLOAD)
        }
        for (entry in candidates) {
            if (!entry.provides(ProviderType.AUDIO_DOWNLOAD)) continue
            downloadSource(entry, trackId, quality)?.let { return@withContext it }
        }
        null
    }

    /**
     * La letra de una pista, según los proveedores de letras.
     *
     * Los proveedores externos se consultan antes que los integrados: si
     * alguien instala una fuente de letras, esa manda.
     */
    suspend fun lyrics(track: ProviderTrack, durationSec: Int): ProviderLyrics? =
        withContext(Dispatchers.IO) {
            for (entry in registry.providers(ProviderType.LYRICS)) {
                val lyrics = runCatching {
                    entry.runtime.fetchLyrics(track, durationSec)
                }.getOrElse { error ->
                    registry.setError(entry.extensionId, error.message)
                    null
                }
                if (lyrics != null && (lyrics.lines.isNotEmpty() || lyrics.plainText.isNotBlank())) {
                    return@withContext lyrics
                }
            }
            null
        }

    /** Los proveedores de un tipo, para mostrarlos en la interfaz. */
    fun providers(type: ProviderType): List<ProviderEntry> = registry.providers(type)

    /** Lanza si no hay ningún proveedor para la operación. */
    fun requireProvider(type: ProviderType, operation: String): ProviderEntry =
        registry.providers(type).firstOrNull()
            ?: throw ExtensionException.NotSupported("liora", operation)

    private companion object {
        /** Lo máximo que se espera a un proveedor de búsqueda. */
        const val PROVIDER_TIMEOUT_MS = 15_000L

        /** Identificador estable de las pistas y colecciones nativas de YouTube Music. */
        const val YOUTUBE_PROVIDER_ID = "ytmusic"
    }
}