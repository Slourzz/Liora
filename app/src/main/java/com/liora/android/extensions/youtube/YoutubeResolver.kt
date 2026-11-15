package com.liora.android.extensions.youtube

import com.liora.android.extensions.ExtLog
import com.liora.android.extensions.session.SessionStore
import com.liora.android.extensions.session.YoutubeSession
import com.liora.android.extensions.session.sapisidOf
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogEvent
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.bodyAsTextLimited
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import java.net.HttpURLConnection
import java.net.URI
import java.text.Normalizer
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONArray
import org.json.JSONObject

/** Añade el identificador del canal de marca a las peticiones Innertube de Music. */
private fun youtubePageIdPlugin(sessions: SessionStore) =
    createClientPlugin("LioraYoutubePageId") {
        onRequest { request, _ ->
            val isMusicInnertube = request.url.host == "music.youtube.com" &&
                request.url.encodedPath.startsWith("/youtubei/v1/")
            val carriesAccountIdentity = request.headers.contains("Cookie") &&
                request.headers.contains("X-Goog-AuthUser")
            if (isMusicInnertube && carriesAccountIdentity) {
                sessions.activeYoutubeSession()?.pageId
                    ?.takeIf { it.isNotBlank() }
                    ?.let { pageId ->
                        request.headers.remove("X-Goog-PageId")
                        request.headers.append("X-Goog-PageId", pageId)
                    }
            }
        }
    }

/**
 * Resuelve audio y búsquedas de YouTube Music con el mismo motor que BitChord.
 *
 * La diferencia con la versión anterior de la extensión es que aquí no se
 * elige un cliente a mano: InnerTubeX prueba los perfiles de cliente de
 * YouTube, descifra la firma y el parámetro `n` con QuickJS y devuelve una
 * URL directa ya utilizable. Después se hace una petición real por rango a esa
 * URL: una fuente que conteste 403 no se acepta, aunque el extractor la haya
 * devuelto.
 *
 * La búsqueda también es nativa. Así no hay que bajar el JSON de YouTube sin
 * comprimir ni recorrerlo con Rhino: se pide con el cliente WEB_REMIX, se
 * filtran las canciones y se devuelven ya convertidas en pistas.
 *
 * El resultado no contiene cookies: la app las añade al reproducir y al
 * descargar. Así una extensión nunca ve la sesión del usuario.
 */
class YoutubeResolver(private val sessions: SessionStore) {

    /** Una pista de YouTube Music, ya lista para la extensión. */
    data class SearchTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val artworkUrl: String?,
        val remoteSetVideoId: String? = null,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("id", id)
            .put("title", title)
            .put("artist", artist)
            .put("album", album)
            .put("durationMs", durationMs)
            .put("isrc", JSONObject.NULL)
            .put("artworkUrl", artworkUrl ?: JSONObject.NULL)
            .put("setVideoId", remoteSetVideoId ?: JSONObject.NULL)

        companion object {
            /** El identificador de filtro de "solo canciones" de YouTube Music. */
            const val SONG_FILTER = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
        }
    }

    /**
     * Un álbum o una lista de YouTube Music.
     *
     * La búsqueda de YouTube Music no devuelve una pista sino una colección:
     * se identifica por el id de su lista (`OLAK5uy_…` para álbumes,
     * `PL…`/`VL…` para listas) y conserva la portada y el subtítulo que ya
     * vienen en la respuesta.
     */
    data class SearchCollection(
        val id: String,
        val title: String,
        val subtitle: String,
        val artworkUrl: String?,
        val kind: String,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("id", id)
            .put("title", title)
            .put("subtitle", subtitle)
            .put("artworkUrl", artworkUrl ?: JSONObject.NULL)
            .put("kind", kind)
    }

    /** El artista que encabeza los resultados, con su foto circular. */
    data class SearchArtist(
        val name: String,
        val subtitle: String,
        val artworkUrl: String?,
        val browseId: String?,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("name", name)
            .put("subtitle", subtitle)
            .put("artworkUrl", artworkUrl ?: JSONObject.NULL)
            .put("browseId", browseId ?: JSONObject.NULL)
    }

    /** Todo lo que devuelve una búsqueda de catálogo. */
    data class SearchCatalog(
        val tracks: List<SearchTrack>,
        val albums: List<SearchCollection>,
        val playlists: List<SearchCollection>,
        val artist: SearchArtist?,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("tracks", JSONArray(tracks.map { it.toJson() }))
            .put("albums", JSONArray(albums.map { it.toJson() }))
            .put("playlists", JSONArray(playlists.map { it.toJson() }))
            .put("artist", artist?.toJson() ?: JSONObject.NULL)
    }

    /**
     * Una fila del catálogo de Inicio de YouTube Music.
     *
     * Puede ser una pista (con `videoId`) o una ficha que se abre (álbum,
     * lista, artista). El parser rellena una u otra según lo que traiga el
     * renderer, igual que hace YouTube Music en su propia pantalla.
     */
    data class HomeItem(
        val title: String,
        val subtitle: String,
        val artworkUrl: String?,
        val videoId: String?,
        val browseId: String?,
        val kind: String,
        /** El `params` del `browseEndpoint`, para categorías y estados de ánimo. */
        val params: String? = null,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("title", title)
            .put("subtitle", subtitle)
            .put("artworkUrl", artworkUrl ?: JSONObject.NULL)
            .put("videoId", videoId ?: JSONObject.NULL)
            .put("browseId", browseId ?: JSONObject.NULL)
            .put("kind", kind)
            .put("params", params ?: JSONObject.NULL)
    }

    /** Una estantería del Inicio: título y sus tarjetas. */
    data class HomeShelf(
        val title: String,
        val subtitle: String,
        val items: List<HomeItem>,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("title", title)
            .put("subtitle", subtitle)
            .put("items", JSONArray(items.map { it.toJson() }))
    }

    /** Todo el Inicio, con el token para pedir la página siguiente. */
    data class HomeFeed(
        val shelves: List<HomeShelf>,
        val continuation: String?,
    ) {

        fun toJson(): JSONObject = JSONObject()
            .put("shelves", JSONArray(shelves.map { it.toJson() }))
            .put("continuation", continuation ?: JSONObject.NULL)
    }

    /** Una página de búsqueda con su continuación. */
    data class SearchPage(
        val catalog: SearchCatalog,
        val continuation: String?,
    )

    /** Los filtros de YouTube Music, con los mismos params que usa BitChord. */
    enum class SearchFilter(val label: String, val params: String?) {
        ALL("Todo", null),
        SONGS("Canciones", "EgWKAQIIAWoKEAkQChAFEAMQBA=="),
        VIDEOS("Vídeos", "EgWKAQIQAWoKEAkQChAFEAMQBA=="),
        ALBUMS("Álbumes", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
        ARTISTS("Artistas", "EgWKAQIgAWoKEAkQChAFEAMQBA=="),
        PLAYLISTS("Listas", "EgWKAQIoAWoKEAkQChAFEAMQBA=="),
    }

    /** El fallo de resolución, con la razón que entiende la extensión. */
    class ResolveException(
        val reason: String,
        message: String,
        cause: Throwable? = null,
    ) : IllegalStateException(message, cause)

    /** El fallo de búsqueda, con una razón estable para la extensión. */
    class SearchException(
        val reason: String,
        message: String,
        cause: Throwable? = null,
    ) : IllegalStateException(message, cause)

    /** Un audio resuelto, listo para Media3 o para el descargador. */
    data class Resolved(
        val videoId: String,
        val url: String,
        val headers: Map<String, String>,
        val mimeType: String?,
        val codecs: String?,
        val bitrate: Int?,
        val sampleRate: Int?,
        val durationMs: Long?,
        val title: String?,
        val artist: String?,
        val artworkUrl: String?,
        val expiresAtMs: Long?,
        val contentLengthBytes: Long?,
        val itag: Int,
        val clientName: String,
        val profileId: String,
        val requireBoundedRange: Boolean,
        val loudnessDb: Double?,
        /** URLs de telemetría que YouTube usa para guardar historial y tiempo escuchado. */
        val playbackUrl: String? = null,
        val watchtimeUrl: String? = null,
    ) {

        fun toJson(): JSONObject {
            val headerJson = JSONObject()
            headers.forEach { (key, value) -> headerJson.put(key, value) }
            return JSONObject()
                .put("ok", true)
                .put("videoId", videoId)
                .put("url", url)
                .put("headers", headerJson)
                .put("mimeType", mimeType ?: JSONObject.NULL)
                .put("codecs", codecs ?: JSONObject.NULL)
                .put("bitrate", bitrate ?: 0)
                .put("bitrateKbps", bitrate?.let { it / 1_000 } ?: 0)
                .put("sampleRateHz", sampleRate ?: 0)
                .put("durationMs", durationMs ?: 0L)
                .put("title", title ?: JSONObject.NULL)
                .put("artist", artist ?: JSONObject.NULL)
                .put("artworkUrl", artworkUrl ?: JSONObject.NULL)
                .put("expiresAtMs", expiresAtMs ?: 0L)
                .put("contentLengthBytes", contentLengthBytes ?: 0L)
                .put("itag", itag)
                .put("clientName", clientName)
                .put("profileId", profileId)
                .put("requireBoundedRange", requireBoundedRange)
                .put("loudnessDb", loudnessDb ?: 0.0)
        }
    }

    private val http by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    followRedirects(false)
                    followSslRedirects(false)
                }
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 60_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            // InnerTubeX v0.10.0 envía authUser y onBehalfOfUser, pero no
            // añade X-Goog-PageId. Para los canales de marca lo inyectamos
            // solo en endpoints Innertube de Music, nunca en URLs externas.
            install(youtubePageIdPlugin(sessions))
            followRedirects = false
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val logger = InnerTubeLogger { event: InnerTubeLogEvent ->
        val message = "YT ${event.tag}: ${event.message}"
        when (event.level) {
            InnerTubeLogLevel.ERROR -> ExtLog.e(message)
            InnerTubeLogLevel.WARN -> ExtLog.w(message)
            InnerTubeLogLevel.INFO -> ExtLog.i(message)
            InnerTubeLogLevel.DEBUG -> Unit
        }
    }

    private val innerTube by lazy { InnerTube(http, logger = logger) }

    private val cipher by lazy { YouTubeCipherService(http, logger = logger) }

    private val extractor by lazy {
        InnerTubeExtractor(
            YtConfigParserImpl(
                httpClient = http,
                innerTube = innerTube,
                logger = logger,
                cipherService = cipher,
            ),
            cipher,
            innerTube,
            tokenProvider = null,
            logger = logger,
        )
    }

    /** Serializa las resoluciones: el extractor y el descifrador guardan cachés internas. */
    private val mutex = Mutex()

    /** Serializa las búsquedas; el cliente de InnerTube comparte su sesión. */
    private val searchMutex = Mutex()

    /** Resoluciones recientes, para no volver a resolver la misma pista al instante. */
    private val cache = ConcurrentHashMap<String, Cached>()

    /** Búsquedas recientes, para que repetir la misma consulta sea inmediato. */
    private val searchCache = ConcurrentHashMap<String, CachedSearch>()

    /** Catálogos recientes: pistas, álbumes, listas y artista de una consulta. */
    private val catalogCache = ConcurrentHashMap<String, CachedCatalog>()

    /** Pistas recientes de álbumes y listas, para no volver a abrirlos. */
    private val collectionCache = ConcurrentHashMap<String, CachedCollection>()

    /**
     * La identidad que InnerTube tiene aplicada ahora mismo.
     *
     * No basta la cookie: dos canales de la misma cuenta comparten cookie y
     * responden cosas distintas. La clave del [YoutubeSession] incluye cuenta,
     * canal, cookie y `authUser`.
     */
    @Volatile
    private var appliedSessionKey: String? = null

    private data class Cached(val resolved: Resolved, val storedAtMs: Long)

    private data class CachedSearch(val tracks: List<SearchTrack>, val storedAtMs: Long)

    private data class CachedCatalog(val catalog: SearchCatalog, val storedAtMs: Long)

    private data class CachedCollection(val tracks: List<SearchTrack>, val storedAtMs: Long)

    private data class CatalogParts(
        val tracks: Result<List<SearchTrack>>,
        val albums: Result<List<SearchCollection>>,
        val playlists: Result<List<SearchCollection>>,
        val artists: Result<List<SearchArtist>>,
    )

    /**
     * Resuelve [videoId] y comprueba que el CDN entrega audio de verdad.
     *
     * @throws ResolveException si YouTube no da ninguna fuente reproducible.
     */
    suspend fun resolve(videoId: String): Resolved {
        val cleanId = videoId.trim()
        if (!VIDEO_ID.matches(cleanId)) {
            throw ResolveException("invalid_id", "El identificador '$videoId' no es un vídeo de YouTube")
        }

        // Aplicar la sesión antes de mirar la caché: la misma pista resuelta
        // con otra cuenta no es la misma respuesta.
        val session = ensureSession()
        val cacheKey = "${session?.cacheKey ?: ANONYMOUS_SESSION}|$cleanId"
        cache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() < cached.storedAtMs + CACHE_MS &&
                cached.resolved.expiresAtMs?.let { System.currentTimeMillis() < it - 60_000 } != false
            ) {
                return cached.resolved
            }
        }

        return mutex.withLock {
            cache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() < cached.storedAtMs + CACHE_MS &&
                    cached.resolved.expiresAtMs?.let { System.currentTimeMillis() < it - 60_000 } != false
                ) {
                    return@withLock cached.resolved
                }
                cache.remove(cacheKey)
            }

            val stream = extractWithRetries(cleanId)
            if (stream.sabrBootstrap != null) {
                throw ResolveException(
                    "sabr_only",
                    "YouTube solo ofreció un flujo SABR, que Liora no puede reproducir",
                )
            }
            if (stream.audioUrl.isBlank()) {
                throw ResolveException("no_stream", "YouTube no devolvió una URL de audio")
            }

            val headers = stream.headers.toMutableMap()
            if (stream.requireBoundedRange) {
                // El descargador pide el fichero entero. Para los clientes que
                // exigen rangos, se lo decimos ya; el reproductor reemplaza este
                // valor por el rango exacto que necesite en cada apertura.
                headers["Range"] = "bytes=0-"
            }

            val metadata = stream.mediaMetadata
            val artwork = metadata?.thumbnails
                ?.maxByOrNull { (it.width ?: 0) * (it.height ?: 0) }
                ?.url
            val resolved = Resolved(
                videoId = cleanId,
                url = stream.audioUrl,
                headers = headers,
                mimeType = stream.mimeType,
                codecs = stream.codecs,
                bitrate = stream.bitrate,
                sampleRate = stream.sampleRate,
                durationMs = metadata?.durationSeconds?.times(1_000),
                title = metadata?.title,
                artist = metadata?.author,
                artworkUrl = artwork,
                expiresAtMs = stream.expiresAt?.toEpochMilliseconds(),
                contentLengthBytes = stream.contentLengthBytes,
                itag = stream.itag,
                clientName = stream.clientName,
                profileId = stream.profileId,
                requireBoundedRange = stream.requireBoundedRange,
                loudnessDb = stream.loudnessDb,
                playbackUrl = stream.playbackTracking?.playbackUrl,
                watchtimeUrl = stream.playbackTracking?.watchtimeUrl,
            )
            cache[cacheKey] = Cached(resolved, System.currentTimeMillis())
            ExtLog.i(
                "YT resuelto $cleanId con ${stream.clientName} " +
                    "(itag ${stream.itag}, ${stream.bitrate ?: 0} bps, ${stream.mimeType ?: "?"})",
            )
            resolved
        }
    }

    // ------------------------------------------------------- sincronización YT Music

    /** Crea una playlist real en la biblioteca de la cuenta activa. */
    suspend fun createRemotePlaylist(
        title: String,
        description: String = "",
        privacyStatus: String = "PRIVATE",
    ): String {
        val cleanTitle = title.trim().take(150)
        require(cleanTitle.isNotEmpty()) { "Escribe un nombre para la playlist." }
        val privacy = privacyStatus.takeIf { it in setOf("PRIVATE", "UNLISTED", "PUBLIC") }
            ?: "PRIVATE"
        val response = authenticatedMusicPost(
            endpoint = "playlist/create",
            payload = JSONObject()
                .put("title", cleanTitle)
                .put("description", description.trim().take(5000))
                .put("privacyStatus", privacy),
        )
        val id = response.optString("playlistId").takeIf { it.isNotBlank() }
            ?: response.optString("playlistIdToken").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("YouTube Music no devolvió el ID de la playlist.")
        clearSessionCaches()
        return id
    }

    /** Cambia nombre, descripción y visibilidad de una playlist sincronizada. */
    suspend fun editRemotePlaylist(
        playlistId: String,
        title: String,
        description: String,
        privacyStatus: String,
    ) {
        val privacy = privacyStatus.takeIf { it in setOf("PRIVATE", "UNLISTED", "PUBLIC") }
            ?: "PRIVATE"
        val actions = JSONArray()
            .put(JSONObject().put("action", "ACTION_SET_PLAYLIST_NAME").put("playlistName", title.trim()))
            .put(JSONObject().put("action", "ACTION_SET_PLAYLIST_DESCRIPTION")
                .put("playlistDescription", description.trim()))
            .put(JSONObject().put("action", "ACTION_SET_PLAYLIST_PRIVACY")
                .put("playlistPrivacy", privacy))
        authenticatedMusicPost(
            endpoint = "browse/edit_playlist",
            payload = JSONObject()
                .put("playlistId", playlistId.removePrefix("VL"))
                .put("actions", actions),
        )
        collectionCache.clear()
        clearSessionCaches()
    }

    /** Añade un video de YouTube a una playlist remota. */
    suspend fun addRemotePlaylistTrack(playlistId: String, videoId: String) {
        require(VIDEO_ID.matches(videoId)) { "La canción no tiene un ID de YouTube válido." }
        val action = JSONObject()
            .put("action", "ACTION_ADD_VIDEO")
            .put("addedVideoId", videoId)
            .put("dedupeOption", "DEDUPE_OPTION_SKIP")
        authenticatedMusicPost(
            endpoint = "browse/edit_playlist",
            payload = JSONObject()
                .put("playlistId", playlistId.removePrefix("VL"))
                .put("actions", JSONArray().put(action)),
        )
        clearSessionCaches()
    }

    /** Elimina un video de una playlist remota mediante su endpoint de edición. */
    suspend fun removeRemotePlaylistTrack(playlistId: String, videoId: String, setVideoId: String? = null) {
        require(VIDEO_ID.matches(videoId))
        // YouTube exige el setVideoId de esa aparición concreta (un mismo video
        // puede estar repetido). Si Liora aún no lo tiene, lo recupera del browse.
        val itemSetId = setVideoId?.takeIf { it.isNotBlank() }
            ?: collectionTracks(playlistId).firstOrNull { it.id == videoId }?.remoteSetVideoId
            ?: throw IllegalStateException("No se pudo identificar esta aparición en la playlist remota.")
        val actions = JSONArray().put(
            JSONObject()
                .put("action", "ACTION_REMOVE_VIDEO")
                .put("setVideoId", itemSetId)
                .put("removedVideoId", videoId),
        )
        authenticatedMusicPost(
            endpoint = "browse/edit_playlist",
            payload = JSONObject().put("playlistId", playlistId.removePrefix("VL")).put("actions", actions),
        )
        collectionCache.clear()
        clearSessionCaches()
    }

    /** Elimina una playlist de YouTube Music. */
    suspend fun deleteRemotePlaylist(playlistId: String) {
        authenticatedMusicPost(
            endpoint = "playlist/delete",
            payload = JSONObject().put("playlistId", playlistId.removePrefix("VL")),
        )
        collectionCache.clear()
        clearSessionCaches()
    }

    /** Marca o desmarca una canción como Me gusta en la cuenta activa. */
    suspend fun setRemoteLiked(videoId: String, liked: Boolean) {
        require(VIDEO_ID.matches(videoId)) { "La canción no tiene un ID de YouTube válido." }
        authenticatedMusicPost(
            endpoint = if (liked) "like/like" else "like/removelike",
            payload = JSONObject().put("target", JSONObject().put("videoId", videoId)),
        )
        clearSessionCaches()
    }

    /** Identificador que YouTube usa para correlacionar los eventos de una reproducción. */
    fun newPlaybackCpn(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(16)

    /** Envía el evento de inicio que YouTube usa para su historial de reproducciones. */
    suspend fun reportPlaybackStarted(videoId: String, cpn: String) {
        val resolved = resolve(videoId)
        sendPlaybackStat(resolved.playbackUrl, cpn)
    }

    /** Envía una muestra de tiempo escuchado vinculada al mismo CPN del inicio. */
    suspend fun reportPlaybackWatchtime(
        videoId: String,
        startPositionMs: Long,
        positionMs: Long,
        durationMs: Long,
        cpn: String,
        final: Boolean = false,
    ) {
        val resolved = resolve(videoId)
        val base = resolved.watchtimeUrl ?: return
        val startSeconds = (startPositionMs / 1000L).coerceAtLeast(0L)
        val positionSeconds = (positionMs / 1000L).coerceAtLeast(startSeconds)
        val durationSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        sendPlaybackStat(
            base,
            cpn,
            listOf(
                "st" to startSeconds.toString(),
                "et" to positionSeconds.toString(),
                "len" to durationSeconds.toString(),
                "cmt" to positionSeconds.toString(),
                "state" to if (final) "paused" else "playing",
                "final" to if (final) "1" else "0",
            ),
        )
    }

    private suspend fun sendPlaybackStat(
        url: String?,
        cpn: String,
        extraParams: List<Pair<String, String>> = emptyList(),
    ) {
        val session = ensureSession() ?: return
        if (!session.isSignedIn || url.isNullOrBlank()) return
        if (cpn.length != 16 || cpn.any { !(it.isLetterOrDigit() || it == '_' || it == '-') }) return
        val params = listOf("ver" to "2", "c" to "WEB_REMIX", "cpn" to cpn) + extraParams
        val separator = if ('?' in url) '&' else '?'
        val targetUrl = url + separator + params.joinToString("&") { (key, value) -> "$key=$value" }
        val sapisid = session.sapisid?.takeIf { it.isNotBlank() } ?: sapisidOf(session.cookie)
        val authorization = sapisid?.let {
            val timestamp = System.currentTimeMillis() / 1000L
            val digest = MessageDigest.getInstance("SHA-1")
                .digest("$timestamp $it $MUSIC_ORIGIN".toByteArray(Charsets.UTF_8))
                .joinToString("") { byte -> "%02x".format(Locale.ROOT, byte) }
            "SAPISIDHASH ${timestamp}_$digest"
        }
        runCatching {
            val response = http.get(targetUrl) {
                header("Cookie", session.cookie)
                header("User-Agent", USER_AGENT)
                header("Origin", MUSIC_ORIGIN)
                header("Referer", "$MUSIC_ORIGIN/")
                header("X-Goog-AuthUser", session.authUser.ifBlank { "0" })
                session.pageId?.takeIf { it.isNotBlank() }?.let { header("X-Goog-PageId", it) }
                session.visitorData?.takeIf { it.isNotBlank() }?.let { header("X-Goog-Visitor-Id", it) }
                authorization?.let { header("Authorization", it) }
            }
            if (response.status.value !in 200..299) {
                ExtLog.w("YT stats respondió HTTP ${response.status.value}")
            }
            response.bodyAsChannel().cancel()
        }.onFailure { ExtLog.w("YT no se pudo enviar el evento de reproducción: ${it.message}") }
    }

    /** Hace una petición Innertube autenticada, con el alcance real del canal activo. */
    private suspend fun authenticatedMusicPost(endpoint: String, payload: JSONObject): JSONObject {
        val session = ensureSession()
            ?: throw IllegalStateException("Conecta una cuenta de YouTube Music primero.")
        if (!session.isSignedIn) throw IllegalStateException("La sesión de YouTube Music no está activa.")
        val sapisid = session.sapisid?.takeIf { it.isNotBlank() } ?: sapisidOf(session.cookie)
            ?: throw IllegalStateException("La sesión no tiene una cookie SAPISID válida.")
        val version = YouTubeClient.WEB_REMIX.clientVersion
        val language = Locale.getDefault().language.ifBlank { "es" }
        val country = Locale.getDefault().country.ifBlank { "MX" }
        val body = JSONObject().put("context", JSONObject().apply {
            put("client", JSONObject().apply {
                put("clientName", "WEB_REMIX")
                put("clientVersion", version)
                put("hl", language)
                put("gl", country)
                session.visitorData?.takeIf { it.isNotBlank() }?.let { put("visitorData", it) }
            })
            put("user", JSONObject().apply {
                put("lockedSafetyMode", false)
                session.dataSyncId?.takeIf { it.isNotBlank() }?.let { put("onBehalfOfUser", it) }
            })
            put("request", JSONObject().put("useSsl", true))
        })
        payload.keys().forEach { key -> body.put(key, payload.opt(key)) }
        val timestamp = System.currentTimeMillis() / 1000L
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$timestamp $sapisid $MUSIC_ORIGIN".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it) }
        val response = http.post("$MUSIC_ORIGIN/youtubei/v1/$endpoint?prettyPrint=false") {
            contentType(ContentType.Application.Json)
            header("Accept-Language", "$language-$country,$language;q=0.9,en;q=0.8")
            header("User-Agent", USER_AGENT)
            header("X-Origin", MUSIC_ORIGIN)
            header("Origin", MUSIC_ORIGIN)
            header("Referer", "$MUSIC_ORIGIN/")
            header("X-YouTube-Client-Name", YouTubeClient.WEB_REMIX.clientId)
            header("X-YouTube-Client-Version", version)
            header("Cookie", session.cookie)
            header("X-Goog-AuthUser", session.authUser.ifBlank { "0" })
            session.pageId?.takeIf { it.isNotBlank() }?.let { header("X-Goog-PageId", it) }
            session.visitorData?.takeIf { it.isNotBlank() }?.let { header("X-Goog-Visitor-Id", it) }
            header("Authorization", "SAPISIDHASH ${timestamp}_$digest")
            setBody(body.toString())
        }
        val raw = response.bodyAsText()
        if (response.status.value !in 200..299) {
            throw IllegalStateException("YouTube Music respondió ${response.status.value} al actualizar la biblioteca.")
        }
        val parsed = runCatching { JSONObject(raw) }
            .getOrElse { throw IllegalStateException("YouTube Music devolvió una respuesta no válida.", it) }
        if (parsed.has("error")) {
            val error = parsed.optJSONObject("error")
            throw IllegalStateException(
                error?.optString("message")?.takeIf { it.isNotBlank() }
                    ?: "YouTube Music rechazó la operación ($endpoint).",
            )
        }
        return parsed
    }

    /**
     * Precarga [videoId] en segundo plano si no está en caché o está por caducar.
     */
    suspend fun preload(videoId: String) {
        val cleanId = videoId.trim()
        if (!VIDEO_ID.matches(cleanId)) return
        runCatching { resolve(cleanId) }
    }

    /**
     * Busca canciones en YouTube Music y devuelve solo los datos que necesita
     * la extensión.
     *
     * Se usa el filtro de canciones de YouTube Music: así no aparecen
     * videoclips, álbumes ni listas sin identificador de vídeo. La respuesta se
     * pide con el cliente WEB_REMIX y se recorre en Kotlin, sin pasar el JSON
     * por Rhino.
     */
    suspend fun search(query: String, limit: Int = 20): List<SearchTrack> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()
        val safeLimit = limit.coerceIn(1, 50)
        val session = ensureSession()
        val cacheKey = "${session?.cacheKey ?: ANONYMOUS_SESSION}|${cleanQuery.lowercase()}|$safeLimit"
        searchCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.storedAtMs < SEARCH_CACHE_MS) {
                return cached.tracks
            }
            searchCache.remove(cacheKey)
        }

        return searchMutex.withLock {
            searchCache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.storedAtMs < SEARCH_CACHE_MS) {
                    return@withLock cached.tracks
                }
                searchCache.remove(cacheKey)
            }

            val started = System.currentTimeMillis()
            val body = searchBody(cleanQuery, SearchTrack.SONG_FILTER)
            val root = try {
                json.parseToJsonElement(body)
            } catch (error: Exception) {
                throw SearchException(
                    "invalid_json",
                    "La respuesta de YouTube Music no es JSON válido",
                    error,
                )
            }
            val renderers = mutableListOf<JsonObject>()
            collectSearchRenderers(root, renderers, safeLimit)
            val tracks = renderers.asSequence()
                .mapNotNull(::parseSearchTrack)
                .distinctBy { it.id }
                .take(safeLimit)
                .toList()
            val now = System.currentTimeMillis()
            searchCache[cacheKey] = CachedSearch(tracks, now)
            trimSearchCache()
            ExtLog.i(
                "YT búsqueda '$cleanQuery' -> ${tracks.size} pistas " +
                    "en ${now - started} ms (${body.length / 1024} KB)",
            )
            tracks
        }
    }

    /**
     * Busca a la vez canciones, álbumes, listas y el artista principal.
     *
     * Las cuatro peticiones van en paralelo: el resultado tarda lo que la más
     * lenta, no la suma. Cada una tiene su propio filtro de YouTube Music y se
     * parsea en Kotlin, sin pasar el JSON por Rhino. Si una categoría falla,
     * las demás siguen sirviendo; solo se lanza el error cuando no hay nada
     * que enseñar.
     */
    suspend fun searchCatalog(
        query: String,
        limit: Int = 20,
        collectionLimit: Int = 12,
        /**
         * Se llama en cuanto llegan las canciones, antes de esperar a los
         * álbumes, listas y artista. La pantalla pinta los resultados sin
         * quedarse mirando una plantilla de carga.
         */
        onTracks: ((List<SearchTrack>) -> Unit)? = null,
    ): SearchCatalog {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return SearchCatalog(emptyList(), emptyList(), emptyList(), null)
        }
        val safeLimit = limit.coerceIn(1, 50)
        val safeCollections = collectionLimit.coerceIn(1, 24)
        val session = ensureSession()
        val cacheKey =
            "${session?.cacheKey ?: ANONYMOUS_SESSION}|${cleanQuery.lowercase()}|$safeLimit|$safeCollections"
        catalogCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.storedAtMs < SEARCH_CACHE_MS) {
                if (cached.catalog.tracks.isNotEmpty()) {
                    onTracks?.invoke(cached.catalog.tracks)
                }
                return cached.catalog
            }
            catalogCache.remove(cacheKey)
        }

        val started = System.currentTimeMillis()
        val parts = coroutineScope {
            val songsTask = async {
                partial {
                    parseTracks(
                        searchBody(cleanQuery, SearchTrack.SONG_FILTER),
                        safeLimit,
                    )
                }
            }
            val albumsTask = async {
                partial {
                    parseCollections(
                        searchBody(cleanQuery, ALBUM_FILTER),
                        "album",
                        safeCollections,
                    )
                }
            }
            val playlistsTask = async {
                partial {
                    parseCollections(
                        searchBody(cleanQuery, PLAYLIST_FILTER),
                        "playlist",
                        safeCollections,
                    )
                }
            }
            val artistsTask = async {
                partial {
                    parseArtists(
                        searchBody(cleanQuery, ARTIST_FILTER),
                        1,
                    )
                }
            }
            val songs = songsTask.await()
            val earlyTracks = songs.getOrNull().orEmpty()
            if (earlyTracks.isNotEmpty()) onTracks?.invoke(earlyTracks)
            CatalogParts(
                tracks = songs,
                albums = albumsTask.await(),
                playlists = playlistsTask.await(),
                artists = artistsTask.await(),
            )
        }

        val tracks = parts.tracks.getOrNull().orEmpty()
        val albumList = parts.albums.getOrNull().orEmpty()
        val playlistList = parts.playlists.getOrNull().orEmpty()
        val artist = parts.artists.getOrNull().orEmpty().firstOrNull()
            ?: tracks.firstOrNull { it.artist.isNotBlank() }?.let {
                SearchArtist(
                    name = it.artist,
                    subtitle = "",
                    artworkUrl = it.artworkUrl,
                    browseId = null,
                )
            }

        val errors = listOf(parts.tracks, parts.albums, parts.playlists, parts.artists)
            .mapNotNull { it.exceptionOrNull() }
        if (tracks.isEmpty() && albumList.isEmpty() && playlistList.isEmpty() && artist == null) {
            throw errors.firstOrNull() as? SearchException
                ?: SearchException(
                    "empty",
                    "YouTube Music no devolvió resultados para «$cleanQuery»",
                )
        }

        val catalog = SearchCatalog(tracks, albumList, playlistList, artist)
        val now = System.currentTimeMillis()
        catalogCache[cacheKey] = CachedCatalog(catalog, now)
        trimCatalogCache()
        ExtLog.i(
            "YT catálogo '$cleanQuery' -> ${tracks.size} pistas, " +
                "${albumList.size} álbumes, ${playlistList.size} listas, " +
                "artista ${artist?.name ?: "sin identificar"} en ${now - started} ms",
        )
        return catalog
    }

    /**
     * El catálogo de Inicio de YouTube Music.
     *
     * Es el mismo `browse("FEmusic_home")` que usa BitChord: YouTube devuelve
     * una lista de estanterías (novedades, charts, estados de ánimo, mezclas…)
     * y aquí se convierten en tarjetas que la pantalla de Inicio puede pintar.
     */
    suspend fun home(): HomeFeed {
        val started = System.currentTimeMillis()
        val signedIn = ensureSession()?.isSignedIn == true
        // Cuando hay una sesión válida, FEmusic_home se consulta como WEB_REMIX
        // autenticado: YouTube decide las mezclas y recomendaciones de esa cuenta.
        // Sin sesión se conserva el catálogo público.
        val parts = coroutineScope {
            val main = async { partial { shelvesOfPage("FEmusic_home", signedIn) } }
            val releases = async { partial { shelvesOfPage(HOME_NEW_RELEASES, signedIn) } }
            val charts = async { partial { shelvesOfPage(HOME_CHARTS, signedIn) } }
            val explore = async { partial { shelvesOfPage(HOME_EXPLORE, signedIn) } }
            listOf(main.await(), releases.await(), charts.await(), explore.await())
        }
        val main = parts.firstOrNull()
        val shelves = mutableListOf<HomeShelf>()
        val seen = mutableSetOf<String>()
        for (part in parts) {
            val pageShelves = part.getOrNull()?.shelves.orEmpty()
            for (shelf in pageShelves) {
                val key = shelf.title.trim().lowercase()
                if (key.isEmpty() || !seen.add(key)) continue
                shelves += shelf
                if (shelves.size >= MAX_HOME_SHELVES) break
            }
            if (shelves.size >= MAX_HOME_SHELVES) break
        }
        val feed = HomeFeed(shelves, main?.getOrNull()?.continuation)
        ExtLog.i(
            "YT inicio -> ${shelves.size} estanterías en " +
                "${System.currentTimeMillis() - started} ms",
        )
        return feed
    }

    /** Las estanterías de una página de navegación concreta, con su token. */
    private suspend fun shelvesOfPage(browseId: String, setLogin: Boolean): HomeFeed {
        val root = parseSearchRoot(
            browseBody(browseId, params = null, continuation = null, setLogin = setLogin),
        )
        val shelves = mutableListOf<HomeShelf>()
        collectHomeShelves(root, shelves)
        return HomeFeed(shelves, continuationToken(root))
    }

    /**
     * Las estanterías de una ficha de navegación arbitraria.
     *
     * Es el mismo recorrido del Inicio, pero con un `browseId` y unos `params`
     * cualesquiera: así se abren las categorías de estado de ánimo o la página
     * de un artista sin un parser distinto para cada una.
     */
    suspend fun browseShelves(browseId: String, params: String? = null): HomeFeed {
        val cleanId = browseId.trim()
        if (cleanId.isEmpty()) return HomeFeed(emptyList(), null)
        val signedIn = ensureSession()?.isSignedIn == true
        val root = parseSearchRoot(
            browseBody(cleanId, params = params, continuation = null, setLogin = signedIn),
        )
        val shelves = mutableListOf<HomeShelf>()
        collectHomeShelves(root, shelves)
        return HomeFeed(shelves, continuationToken(root))
    }

    /** La página siguiente del Inicio. */
    suspend fun moreHome(token: String): HomeFeed {
        val clean = token.trim()
        if (clean.isEmpty()) return HomeFeed(emptyList(), null)
        val signedIn = ensureSession()?.isSignedIn == true
        val body = browseBody("FEmusic_home", params = null, continuation = clean, setLogin = signedIn)
        val root = parseSearchRoot(body)
        val shelves = mutableListOf<HomeShelf>()
        collectHomeShelves(root, shelves)
        return HomeFeed(shelves, continuationToken(root))
    }

    /**
     * Las sugerencias de texto de YouTube Music.
     *
     * Van sin sesión, igual que en BitChord: escribir no debe quedar
     * registrado en el historial de la cuenta.
     */
    suspend fun searchSuggestions(query: String): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        ensureSession()
        val response = try {
            innerTube.getSearchSuggestions(
                client = YouTubeClient.WEB_REMIX,
                input = clean,
                setLogin = false,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "suggest_failed",
                "YouTube Music no respondió a las sugerencias: ${error.message}",
                error,
            )
        }
        val body = try {
            response.bodyAsTextLimited(MAX_SEARCH_BYTES)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "body_failed",
                "No se pudieron leer las sugerencias: ${error.message}",
                error,
            )
        }
        if (response.status.value !in 200..299) {
            throw SearchException(
                "http_${response.status.value}",
                "YouTube Music respondió con el código ${response.status.value}",
            )
        }
        return parseSuggestions(parseSearchRoot(body))
    }

    /**
     * Busca con un filtro concreto.
     *
     * A diferencia de [searchCatalog], que reparte la consulta en cuatro
     * peticiones, aquí se pide una sola página con el `params` del filtro,
     * igual que hace la pestaña de búsqueda de BitChord. [token] permite
     * pedir la página siguiente sin repetir la consulta.
     */
    suspend fun searchFiltered(
        query: String,
        filter: SearchFilter,
        limit: Int = 40,
        token: String? = null,
    ): SearchPage {
        val clean = query.trim()
        if (clean.isEmpty()) {
            return SearchPage(SearchCatalog(emptyList(), emptyList(), emptyList(), null), null)
        }
        val safeLimit = limit.coerceIn(1, 60)
        ensureSession()
        val body = searchBodyWithParams(clean, filter.params, token)
        val root = parseSearchRoot(body)
        val renderers = mutableListOf<JsonObject>()
        collectSearchRenderers(root, renderers, safeLimit)
        val catalog = catalogOf(renderers, filter, safeLimit)
        return SearchPage(catalog, continuationToken(root))
    }

    /** Convierte los renderers de una página filtrada en el catálogo de la UI. */
    private fun catalogOf(
        renderers: List<JsonObject>,
        filter: SearchFilter,
        limit: Int,
    ): SearchCatalog = when (filter) {
        SearchFilter.SONGS, SearchFilter.VIDEOS -> SearchCatalog(
            tracks = renderers.asSequence()
                .mapNotNull(::parseSearchTrack)
                .distinctBy { it.id }
                .take(limit)
                .toList(),
            albums = emptyList(),
            playlists = emptyList(),
            artist = null,
        )

        SearchFilter.ALBUMS -> SearchCatalog(
            tracks = emptyList(),
            albums = renderers.asSequence()
                .mapNotNull { parseCollection(it, "album") }
                .distinctBy { it.id }
                .take(limit)
                .toList(),
            playlists = emptyList(),
            artist = null,
        )

        SearchFilter.PLAYLISTS -> SearchCatalog(
            tracks = emptyList(),
            albums = emptyList(),
            playlists = renderers.asSequence()
                .mapNotNull { parseCollection(it, "playlist") }
                .distinctBy { it.id }
                .take(limit)
                .toList(),
            artist = null,
        )

        SearchFilter.ARTISTS -> SearchCatalog(
            tracks = emptyList(),
            albums = emptyList(),
            playlists = emptyList(),
            artist = renderers.asSequence()
                .mapNotNull(::parseArtist)
                .firstOrNull(),
        )

        SearchFilter.ALL -> {
            val tracks = mutableListOf<SearchTrack>()
            val albums = mutableListOf<SearchCollection>()
            val playlists = mutableListOf<SearchCollection>()
            var artist: SearchArtist? = null
            for (renderer in renderers) {
                val track = parseSearchTrack(renderer)
                if (track != null) {
                    if (tracks.none { it.id == track.id }) tracks += track
                    continue
                }
                val collection = parseCollection(renderer, "album")
                if (collection != null) {
                    if (collection.kind == "playlist") {
                        if (playlists.none { it.id == collection.id }) playlists += collection
                    } else if (albums.none { it.id == collection.id }) {
                        albums += collection
                    }
                    continue
                }
                if (artist == null) artist = parseArtist(renderer)
            }
            SearchCatalog(
                tracks = tracks.take(limit),
                albums = albums.take(limit),
                playlists = playlists.take(limit),
                artist = artist,
            )
        }
    }

    /**
     * Abre un álbum o una lista de YouTube Music y devuelve sus pistas.
     *
     * La búsqueda entrega el id de la lista (`OLAK5uy_…` para álbumes). El
     * endpoint de navegación de YouTube Music espera ese id con el prefijo
     * `VL`; con él devuelve la ficha y todas las pistas en orden. Se parsea
     * en Kotlin, igual que la búsqueda, para no meter el JSON en Rhino.
     */
    suspend fun collectionTracks(collectionId: String, limit: Int = 200): List<SearchTrack> {
        val cleanId = collectionId.trim()
        if (cleanId.isEmpty()) return emptyList()
        val safeLimit = limit.coerceIn(1, 500)
        val session = ensureSession()
        val cacheKey = "${session?.cacheKey ?: ANONYMOUS_SESSION}|$cleanId|$safeLimit"
        collectionCache[cacheKey]?.let { cached ->
            if (System.currentTimeMillis() - cached.storedAtMs < SEARCH_CACHE_MS) {
                return cached.tracks
            }
            collectionCache.remove(cacheKey)
        }

        return searchMutex.withLock {
            collectionCache[cacheKey]?.let { cached ->
                if (System.currentTimeMillis() - cached.storedAtMs < SEARCH_CACHE_MS) {
                    return@withLock cached.tracks
                }
                collectionCache.remove(cacheKey)
            }

            val browseId = when {
                cleanId.startsWith("VL") -> cleanId
                cleanId.startsWith("MPRE") || cleanId.startsWith("UC") -> cleanId
                cleanId.startsWith("FEmusic_") -> cleanId
                cleanId == "LM" -> "VLLM"
                else -> "VL$cleanId"
            }
            val tracks = linkedMapOf<String, SearchTrack>()
            var continuation: String? = null
            var page = 0
            val started = System.currentTimeMillis()
            while (page < MAX_LIBRARY_PAGES && tracks.size < safeLimit) {
                val root = parseSearchRoot(
                    browseBody(
                        browseId = browseId,
                        params = null,
                        continuation = continuation,
                        setLogin = session?.isSignedIn == true,
                    ),
                )
                val renderers = mutableListOf<JsonObject>()
                collectCollectionRenderers(root, renderers, safeLimit - tracks.size)
                // Algunas páginas especiales (incluida la biblioteca de canciones)
                // entregan el mismo renderer de pista sin envolverlo en PlaylistShelf.
                if (renderers.isEmpty()) {
                    collectSearchRenderers(root, renderers, safeLimit - tracks.size)
                }
                renderers.asSequence()
                    .mapNotNull(::parseSearchTrack)
                    .forEach { track -> tracks.putIfAbsent(track.id, track) }
                continuation = continuationToken(root)
                page++
                if (continuation.isNullOrBlank()) break
            }
            val result = tracks.values.take(safeLimit).toList()
            val now = System.currentTimeMillis()
            collectionCache[cacheKey] = CachedCollection(result, now)
            trimCollectionCache()
            ExtLog.i(
                "YT colección '$cleanId' -> ${result.size} pistas en " +
                    "${now - started} ms ($page página(s))",
            )
            result
        }
    }

    /**
     * Colecciones guardadas en la biblioteca de la cuenta de YouTube Music.
     *
     * `FEmusic_liked_playlists` contiene playlists guardadas por el usuario;
     * `FEmusic_liked_albums` es el corpus separado de álbumes guardados.
     * Las tarjetas se convierten con el mismo parser que Inicio y búsqueda.
     */
    suspend fun libraryPlaylists(limit: Int = 80): List<SearchCollection> =
        libraryCollections("FEmusic_liked_playlists", "playlist", limit)

    suspend fun libraryAlbums(limit: Int = 80): List<SearchCollection> =
        libraryCollections("FEmusic_liked_albums", "album", limit)

    suspend fun libraryArtists(limit: Int = 100): List<SearchCollection> =
        libraryCollections("FEmusic_library_corpus_track_artists", "artist", limit)

    private suspend fun libraryCollections(
        browseId: String,
        expectedKind: String,
        limit: Int,
    ): List<SearchCollection> {
        val safeLimit = limit.coerceIn(1, 200)
        if (ensureSession()?.isSignedIn != true) return emptyList()
        val collections = linkedMapOf<String, SearchCollection>()
        var continuation: String? = null
        var page = 0
        while (page < MAX_LIBRARY_PAGES && collections.size < safeLimit) {
            val root = parseSearchRoot(
                browseBody(
                    browseId = browseId,
                    params = null,
                    continuation = continuation,
                    setLogin = true,
                ),
            )
            collectLibraryCollections(root, expectedKind, collections, safeLimit)
            continuation = continuationToken(root)
            page++
            if (continuation.isNullOrBlank()) break
        }
        ExtLog.i("YT biblioteca $expectedKind -> ${collections.size} elementos ($page página(s))")
        return collections.values.take(safeLimit).toList()
    }

    /**
     * La Biblioteca usa renderers distintos al Inicio: playlists en grid,
     * álbumes en grid y artistas como filas/listas. Se recorren todos esos
     * formatos y se conservan las continuaciones de la página.
     */
    private fun collectLibraryCollections(
        element: JsonElement,
        expectedKind: String,
        out: MutableMap<String, SearchCollection>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val twoRow = element["musicTwoRowItemRenderer"] as? JsonObject
                if (twoRow != null) {
                    val item = parseHomeItem(JsonObject(mapOf("musicTwoRowItemRenderer" to twoRow)))
                    if (item != null && item.kind == expectedKind) {
                        val id = item.browseId?.takeIf(String::isNotBlank)
                        if (id != null && item.title.isNotBlank()) {
                            out.putIfAbsent(
                                id,
                                SearchCollection(
                                    id = id,
                                    title = item.title,
                                    subtitle = item.subtitle,
                                    artworkUrl = item.artworkUrl,
                                    kind = expectedKind,
                                ),
                            )
                        }
                    }
                }

                val responsive = element["musicResponsiveListItemRenderer"] as? JsonObject
                if (responsive != null) {
                    val item = if (expectedKind == "artist") {
                        parseArtist(responsive)?.let { artist ->
                            artist.browseId?.let { id ->
                                SearchCollection(
                                    id = id,
                                    title = artist.name,
                                    subtitle = artist.subtitle,
                                    artworkUrl = artist.artworkUrl,
                                    kind = "artist",
                                )
                            }
                        }
                    } else {
                        parseCollection(responsive, expectedKind)
                            ?.takeIf { it.kind == expectedKind }
                    }
                    if (item != null) out.putIfAbsent(item.id, item)
                }

                for (value in element.values) {
                    if (out.size >= limit) return
                    collectLibraryCollections(value, expectedKind, out, limit)
                }
            }

            is JsonArray -> {
                for (value in element) {
                    if (out.size >= limit) return
                    collectLibraryCollections(value, expectedKind, out, limit)
                }
            }

            else -> Unit
        }
    }

    /** Una petición de búsqueda ya validada. */
    private suspend fun searchBody(query: String, filter: String): String {
        val response = try {
            innerTube.search(
                client = YouTubeClient.WEB_REMIX,
                query = query,
                params = filter,
                setLogin = false,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "request_failed",
                "YouTube Music no respondió a la búsqueda: ${error.message}",
                error,
            )
        }
        val body = try {
            response.bodyAsTextLimited(MAX_SEARCH_BYTES)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "body_failed",
                "No se pudo leer la respuesta de YouTube Music: ${error.message}",
                error,
            )
        }
        if (response.status.value !in 200..299) {
            throw SearchException(
                "http_${response.status.value}",
                "YouTube Music respondió con el código ${response.status.value}",
            )
        }
        return body
    }

    /** Una petición de búsqueda con filtro y, opcionalmente, continuación. */
    private suspend fun searchBodyWithParams(
        query: String,
        params: String?,
        continuation: String?,
    ): String {
        val response = try {
            innerTube.search(
                client = YouTubeClient.WEB_REMIX,
                query = query,
                params = params,
                continuation = continuation,
                setLogin = false,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "request_failed",
                "YouTube Music no respondió a la búsqueda: ${error.message}",
                error,
            )
        }
        val body = try {
            response.bodyAsTextLimited(MAX_SEARCH_BYTES)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "body_failed",
                "No se pudo leer la respuesta de YouTube Music: ${error.message}",
                error,
            )
        }
        if (response.status.value !in 200..299) {
            throw SearchException(
                "http_${response.status.value}",
                "YouTube Music respondió con el código ${response.status.value}",
            )
        }
        return body
    }

    /** Una petición de navegación con o sin continuación. */
    private suspend fun browseBody(
        browseId: String,
        params: String?,
        continuation: String?,
        setLogin: Boolean = false,
    ): String {
        val response = try {
            innerTube.browse(
                client = YouTubeClient.WEB_REMIX,
                browseId = browseId,
                params = params,
                continuation = continuation,
                setLogin = setLogin,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "request_failed",
                "YouTube Music no respondió al catálogo: ${error.message}",
                error,
            )
        }
        val body = try {
            response.bodyAsTextLimited(MAX_SEARCH_BYTES)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "body_failed",
                "No se pudo leer el catálogo de YouTube Music: ${error.message}",
                error,
            )
        }
        if (response.status.value !in 200..299) {
            throw SearchException(
                "http_${response.status.value}",
                "YouTube Music respondió con el código ${response.status.value}",
            )
        }
        return body
    }

    /**
     * Guarda un fallo sin tragarse la cancelación.
     *
     * Es importante: si el usuario cambia de búsqueda, la corrutina se cancela
     * y no debe seguir pintando resultados de la consulta anterior.
     */
    private suspend fun <T> partial(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

    /**
     * Recorre el catálogo de Inicio y convierte cada estantería.
     *
     * YouTube anida las estanterías en `sectionListRenderer.contents`; la
     * continuación usa la misma forma, así que el recorrido vale para las dos.
     */
    private fun collectHomeShelves(element: JsonElement, out: MutableList<HomeShelf>) {
        if (out.size >= MAX_HOME_SHELVES) return
        when (element) {
            is JsonObject -> {
                val carousel = element["musicCarouselShelfRenderer"] as? JsonObject
                val plain = element["musicShelfRenderer"] as? JsonObject
                val grid = element["gridRenderer"] as? JsonObject
                val header = (carousel?.get("header") as? JsonObject)
                    ?.get("musicCarouselShelfBasicHeaderRenderer") as? JsonObject
                val shelf = when {
                    carousel != null -> parseHomeShelf(
                        title = textOf(header, "title"),
                        subtitle = textOf(header, "strapline"),
                        contents = carousel["contents"] as? JsonArray,
                    )

                    plain != null -> parseHomeShelf(
                        title = textOf(plain, "title"),
                        subtitle = textOf(plain, "subtitle"),
                        contents = plain["contents"] as? JsonArray,
                    )

                    grid != null -> parseHomeShelf(
                        title = textOf(
                            grid["header"] as? JsonObject,
                            "title",
                        ),
                        subtitle = "",
                        contents = grid["items"] as? JsonArray,
                    )

                    else -> null
                }
                if (shelf != null && shelf.items.isNotEmpty()) {
                    out += shelf
                    if (out.size >= MAX_HOME_SHELVES) return
                }
                for (value in element.values) collectHomeShelves(value, out)
            }

            is JsonArray -> {
                for (value in element) {
                    if (out.size >= MAX_HOME_SHELVES) return
                    collectHomeShelves(value, out)
                }
            }

            else -> Unit
        }
    }

    /** Convierte los contenidos de una estantería en tarjetas. */
    private fun parseHomeShelf(
        title: String,
        subtitle: String,
        contents: JsonArray?,
    ): HomeShelf? {
        if (contents == null) return null
        val items = contents.asSequence()
            .mapNotNull { entry ->
                val obj = entry as? JsonObject ?: return@mapNotNull null
                parseHomeItem(obj)
            }
            .distinctBy { item -> item.videoId ?: item.browseId ?: item.title }
            .take(MAX_HOME_ITEMS)
            .toList()
        if (items.isEmpty()) return null
        val cleanTitle = title.trim().ifBlank { "Para ti" }
        return HomeShelf(cleanTitle, subtitle.trim(), items)
    }

    /** Una tarjeta de Inicio: pista, álbum, lista, artista o categoría. */
    private fun parseHomeItem(renderer: JsonObject): HomeItem? {
        // Los botones de "Ánimo y géneros" y de la rejilla de categorías no
        // llevan portada: navegan a una página de estanterías con su `params`.
        val navButton = renderer["musicNavigationButtonRenderer"] as? JsonObject
        if (navButton != null) {
            val title = textOf(navButton, "buttonText").trim()
            if (title.isEmpty()) return null
            val endpoint = (navButton["clickCommand"] as? JsonObject)
                ?.get("browseEndpoint") as? JsonObject
                ?: (navButton["navigationEndpoint"] as? JsonObject)
                    ?.get("browseEndpoint") as? JsonObject
                ?: return null
            val browseId = (endpoint["browseId"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf(String::isNotBlank) ?: return null
            val params = (endpoint["params"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf(String::isNotBlank)
            val kind = when {
                browseId.startsWith("FEmusic_moods_and_genres") -> "category"
                browseId.startsWith("UC") -> "artist"
                else -> "browse"
            }
            return HomeItem(
                title = title,
                subtitle = "",
                artworkUrl = null,
                videoId = null,
                browseId = browseId,
                kind = kind,
                params = params,
            )
        }

        val twoRow = renderer["musicTwoRowItemRenderer"] as? JsonObject
        if (twoRow != null) {
            val title = textOf(twoRow, "title").trim()
            if (title.isEmpty()) return null
            val navigation = twoRow["navigationEndpoint"] as? JsonObject
            val videoId = (navigation?.get("watchEndpoint") as? JsonObject)
                ?.let { (it["videoId"] as? JsonPrimitive)?.contentOrNull }
                ?.takeIf(String::isNotBlank)
            val browseId = collectionIdOf(twoRow)
            val kind = kindOf(twoRow, videoId, browseId)
            return HomeItem(
                title = title,
                subtitle = textOf(twoRow, "subtitle").trim(),
                artworkUrl = twoRowArtwork(twoRow),
                videoId = videoId,
                browseId = browseId,
                kind = kind,
            )
        }

        val responsive = renderer["musicResponsiveListItemRenderer"] as? JsonObject
        if (responsive != null) {
            val title = runsOf(responsive, 0).joinToString("").trim()
            if (title.isEmpty()) return null
            val videoId = videoIdOf(responsive)
            val browse = browseIdOf(responsive)
            val browseId = if (browse != null && !browse.startsWith("UC")) {
                normalizeCollectionId(browse)
            } else {
                null
            }
            val artistId = browse?.takeIf { it.startsWith("UC") }
            val kind = kindOf(responsive, videoId, browseId)
            return HomeItem(
                title = title,
                subtitle = runsOf(responsive, 1).joinToString("").trim(),
                artworkUrl = artworkOf(responsive),
                videoId = videoId,
                browseId = browseId ?: artistId,
                kind = if (artistId != null && videoId == null) "artist" else kind,
            )
        }

        return null
    }

    /** El tipo de una tarjeta, para que la UI sepa cómo abrirla. */
    private fun kindOf(renderer: JsonObject, videoId: String?, browseId: String?): String {
        if (!videoId.isNullOrBlank()) return "track"
        val pageType = browseEndpointOf(renderer)
            ?.let { (it["pageType"] as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
        return when {
            pageType.contains("ARTIST") || browseId?.startsWith("UC") == true -> "artist"
            pageType.contains("ALBUM") || browseId?.startsWith("MPRE") == true ||
                browseId?.startsWith("OLAK") == true -> "album"
            else -> "playlist"
        }
    }

    /** El id de una ficha navegable, sin el prefijo `VL` de las listas. */
    private fun collectionIdOf(renderer: JsonObject): String? {
        playlistIdOf(renderer)?.let { return normalizeCollectionId(it) }
        val browse = browseIdOf(renderer) ?: return null
        if (browse.startsWith("UC")) return browse
        return normalizeCollectionId(browse)
    }

    /** Quita el `VL` que YouTube pone delante del id de una lista. */
    private fun normalizeCollectionId(id: String): String =
        if (id.startsWith("VL") && id.length > 2) id.substring(2) else id

    /** El `browseEndpoint` de un renderer, incluso en onTap/clickCommand. */
    private fun browseEndpointOf(renderer: JsonObject): JsonObject? {
        val containers = listOf(
            renderer["navigationEndpoint"] as? JsonObject,
            renderer["onTap"] as? JsonObject,
            renderer["clickCommand"] as? JsonObject,
        )
        for (container in containers) {
            val endpoint = container?.get("browseEndpoint") as? JsonObject
            if (endpoint != null) return endpoint
        }
        return null
    }

    /** El `browseId` de un renderer, mirando también la portada. */
    private fun browseIdOf(renderer: JsonObject): String? {
        browseEndpointOf(renderer)
            ?.let { (it["browseId"] as? JsonPrimitive)?.contentOrNull }
            ?.takeIf(String::isNotBlank)
            ?.let { return it }
        listOf(
            renderer["navigationEndpoint"] as? JsonObject,
            renderer["onTap"] as? JsonObject,
            renderer["clickCommand"] as? JsonObject,
        ).forEach { navigation ->
            (navigation?.get("watchPlaylistEndpoint") as? JsonObject)
                ?.let { (it["playlistId"] as? JsonPrimitive)?.contentOrNull }
                ?.takeIf(String::isNotBlank)
                ?.let { return it }
        }
        val overlay = renderer["overlay"] as? JsonObject
        val itemOverlay = overlay?.get("musicItemThumbnailOverlayRenderer") as? JsonObject
        val content = itemOverlay?.get("content") as? JsonObject
        val playButton = content?.get("musicPlayButtonRenderer") as? JsonObject
        val playNavigation = playButton?.get("playNavigationEndpoint") as? JsonObject
        (playNavigation?.get("browseEndpoint") as? JsonObject)
            ?.let { (it["browseId"] as? JsonPrimitive)?.contentOrNull }
            ?.takeIf(String::isNotBlank)
            ?.let { return it }
        return null
    }

    /** La portada de una tarjeta de dos filas. */
    private fun twoRowArtwork(renderer: JsonObject): String? {
        val thumbnail = renderer["thumbnailRenderer"] as? JsonObject
            ?: renderer["thumbnail"] as? JsonObject
            ?: return null
        val music = thumbnail["musicThumbnailRenderer"] as? JsonObject ?: return null
        val image = music["thumbnail"] as? JsonObject ?: return null
        val thumbs = image["thumbnails"] as? JsonArray ?: return null
        return (thumbs.lastOrNull() as? JsonObject)
            ?.get("url")
            ?.let { (it as? JsonPrimitive)?.contentOrNull }
    }

    /** El texto de un campo con `simpleText` o `runs`. */
    private fun textOf(parent: JsonObject?, key: String): String {
        val element = parent?.get(key) as? JsonObject ?: return ""
        (element["simpleText"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        val runs = element["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { run ->
            ((run as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
        }.joinToString("")
    }

    /** El token de continuación de una respuesta, si lo hay. */
    private fun continuationToken(element: JsonElement): String? {
        when (element) {
            is JsonObject -> {
                val command = element["continuationCommand"] as? JsonObject
                (command?.get("token") as? JsonPrimitive)?.contentOrNull
                    ?.takeIf(String::isNotBlank)
                    ?.let { return it }
                val next = element["nextContinuationData"] as? JsonObject
                (next?.get("continuation") as? JsonPrimitive)?.contentOrNull
                    ?.takeIf(String::isNotBlank)
                    ?.let { return it }
                for (value in element.values) {
                    continuationToken(value)?.let { return it }
                }
            }

            is JsonArray -> {
                for (value in element) {
                    continuationToken(value)?.let { return it }
                }
            }

            else -> Unit
        }
        return null
    }

    /** Las completaciones de texto de `music/get_search_suggestions`. */
    private fun parseSuggestions(element: JsonElement): List<String> {
        val out = mutableListOf<String>()
        fun walk(value: JsonElement) {
            when (value) {
                is JsonObject -> {
                    val renderer = value["searchSuggestionRenderer"] as? JsonObject
                    if (renderer != null) {
                        val text = textOf(renderer, "suggestion").trim()
                        if (text.isNotEmpty() && out.none { it.equals(text, ignoreCase = true) }) {
                            out += text
                        }
                    }
                    for (child in value.values) walk(child)
                }

                is JsonArray -> for (child in value) walk(child)
                else -> Unit
            }
        }
        walk(element)
        return out.take(MAX_SUGGESTIONS)
    }

    /** Convierte el JSON de la búsqueda de canciones en pistas. */
    private fun parseTracks(body: String, limit: Int): List<SearchTrack> {
        val renderers = mutableListOf<JsonObject>()
        collectSearchRenderers(parseSearchRoot(body), renderers, limit)
        return renderers.asSequence()
            .mapNotNull(::parseSearchTrack)
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }

    /**
     * YouTube alterna entre filas responsivas y tarjetas de dos filas en las
     * búsquedas filtradas de álbumes/listas. Conserva ambas presentaciones.
     */
    private fun collectCollectionSearchRenderers(
        element: JsonElement,
        out: MutableList<JsonObject>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val responsive = element["musicResponsiveListItemRenderer"] as? JsonObject
                if (responsive != null) {
                    out += responsive
                    return
                }
                val twoRow = element["musicTwoRowItemRenderer"] as? JsonObject
                if (twoRow != null) {
                    out += JsonObject(mapOf("musicTwoRowItemRenderer" to twoRow))
                    return
                }
                for (value in element.values) {
                    if (out.size >= limit) return
                    collectCollectionSearchRenderers(value, out, limit)
                }
            }
            is JsonArray -> {
                for (value in element) {
                    if (out.size >= limit) return
                    collectCollectionSearchRenderers(value, out, limit)
                }
            }
            else -> Unit
        }
    }

    /** Convierte el JSON de una búsqueda filtrada en álbumes o listas. */
    private fun parseCollections(
        body: String,
        kind: String,
        limit: Int,
    ): List<SearchCollection> {
        val renderers = mutableListOf<JsonObject>()
        collectCollectionSearchRenderers(parseSearchRoot(body), renderers, limit)
        return renderers.asSequence()
            .mapNotNull { parseCollection(it, kind) }
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }

    /** El artista principal de la búsqueda de artistas. */
    private fun parseArtists(body: String, limit: Int): List<SearchArtist> {
        val renderers = mutableListOf<JsonObject>()
        collectSearchRenderers(parseSearchRoot(body), renderers, limit)
        return renderers.asSequence()
            .mapNotNull(::parseArtist)
            .distinctBy { it.browseId ?: it.name }
            .take(limit)
            .toList()
    }

    /** El JSON de búsqueda, o un error estable si YouTube devolvió otra cosa. */
    private fun parseSearchRoot(body: String): JsonElement {
        return try {
            json.parseToJsonElement(body)
        } catch (error: Exception) {
            throw SearchException(
                "invalid_json",
                "La respuesta de YouTube Music no es JSON válido",
                error,
            )
        }
    }

    /** Convierte una tarjeta de álbum/lista, ya sea fila o tarjeta de dos filas. */
    private fun parseCollection(renderer: JsonObject, kind: String): SearchCollection? {
        val responsive = renderer["musicResponsiveListItemRenderer"] as? JsonObject
        val twoRow = renderer["musicTwoRowItemRenderer"] as? JsonObject
        val source = responsive ?: twoRow ?: renderer

        val playlistId = playlistIdOf(source)
        val rawBrowseId = browseIdOf(source)?.takeIf { !it.startsWith("UC") }
        val browseId = rawBrowseId?.let(::normalizeCollectionId)
        val pageType = browseEndpointOf(source)
            ?.let { (it["pageType"] as? JsonPrimitive)?.contentOrNull }
            .orEmpty()
        val explicitAlbum = pageType.contains("ALBUM", ignoreCase = true) ||
            browseId?.startsWith("MPRE") == true
        val explicitPlaylist = pageType.contains("PLAYLIST", ignoreCase = true)
        val playableCollectionId = playlistId?.let(::normalizeCollectionId)
        // El filtro de álbumes a veces no entrega pageType/MPRE y solo trae OLAK.
        // No confundimos una lista PL/RD con un álbum en resultados mixtos.
        val isAlbum = explicitAlbum ||
            playableCollectionId?.startsWith("OLAK") == true ||
            browseId?.startsWith("OLAK") == true ||
            (kind == "album" && !explicitPlaylist && playableCollectionId == null && browseId == null)

        // Para abrir la colección necesitamos el id reproducible (OLAK/VL),
        // no la ficha MPRE cuando la respuesta ofrece ambos.
        val id = when {
            isAlbum && playableCollectionId != null -> playableCollectionId
            explicitAlbum && browseId != null -> browseId
            playableCollectionId != null -> playableCollectionId
            browseId != null -> browseId
            else -> return null
        }
        val title = if (twoRow != null) {
            textOf(twoRow, "title").trim()
        } else {
            runsOf(source, 0).joinToString("").trim()
        }
        if (!isUsableCollectionTitle(title)) return null
        val actualKind = when {
            isAlbum -> "album"
            explicitPlaylist || playlistId != null -> "playlist"
            else -> kind
        }
        val subtitle = if (twoRow != null) {
            textOf(twoRow, "subtitle").trim()
        } else {
            runsOf(source, 1).joinToString("").trim()
        }
        return SearchCollection(
            id = id,
            title = title,
            subtitle = subtitle,
            artworkUrl = if (twoRow != null) twoRowArtwork(twoRow) ?: artworkOf(source) else artworkOf(source),
            kind = actualKind,
        )
    }

    /** Evita publicar un separador o una etiqueta de tipo como nombre de álbum. */
    private fun isUsableCollectionTitle(value: String): Boolean {
        val normalized = normalizeCatalogText(value)
        return normalized.length > 1 &&
            normalized !in TYPE_LABELS &&
            normalized !in setOf("y", "and", "or", "unknown", "desconocido")
    }

    private fun normalizeCatalogText(value: String): String =
        Normalizer.normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    /** Convierte un renderer de artista en la ficha que usa la cabecera. */
    private fun parseArtist(renderer: JsonObject): SearchArtist? {
        val name = runsOf(renderer, 0).joinToString("").trim()
        if (name.isEmpty()) return null
        val navigation = renderer["navigationEndpoint"] as? JsonObject
        val browse = navigation?.get("browseEndpoint") as? JsonObject
        val browseId = (browse?.get("browseId") as? JsonPrimitive)?.contentOrNull
            ?.takeIf(String::isNotBlank)
        return SearchArtist(
            name = name,
            subtitle = runsOf(renderer, 1).joinToString("").trim(),
            artworkUrl = artworkOf(renderer),
            browseId = browseId,
        )
    }

    /**
     * El id de la lista de un álbum o playlist.
     *
     * YouTube Music lo pone en el botón de reproducción de la portada. En
     * algunas respuestas viene en el menú; se mira también ahí por si cambia
     * el formato.
     */
    private fun playlistIdOf(renderer: JsonObject): String? {
        val overlay = renderer["overlay"] as? JsonObject
        val itemOverlay = overlay?.get("musicItemThumbnailOverlayRenderer") as? JsonObject
        val content = itemOverlay?.get("content") as? JsonObject
        val playButton = content?.get("musicPlayButtonRenderer") as? JsonObject
        val playNavigation = playButton?.get("playNavigationEndpoint") as? JsonObject
        val playPlaylist = playNavigation?.get("watchPlaylistEndpoint") as? JsonObject
        (playPlaylist?.get("playlistId") as? JsonPrimitive)?.contentOrNull
            ?.takeIf(String::isNotBlank)
            ?.let { return it }

        val menu = (renderer["menu"] as? JsonObject)?.get("menuRenderer") as? JsonObject
        val items = menu?.get("items") as? JsonArray
        items?.forEach { item ->
            val menuItem = (item as? JsonObject)?.get("menuNavigationItemRenderer") as? JsonObject
            val endpoint = menuItem?.get("navigationEndpoint") as? JsonObject
            val playlist = endpoint?.get("watchPlaylistEndpoint") as? JsonObject
            val id = (playlist?.get("playlistId") as? JsonPrimitive)?.contentOrNull
                ?.takeIf(String::isNotBlank)
            if (id != null) return id
        }

        val containers = listOf(
            renderer["navigationEndpoint"] as? JsonObject,
            renderer["onTap"] as? JsonObject,
            renderer["clickCommand"] as? JsonObject,
        )
        containers.forEach { container ->
            (container?.get("watchPlaylistEndpoint") as? JsonObject)
                ?.let { (it["playlistId"] as? JsonPrimitive)?.contentOrNull }
                ?.takeIf(String::isNotBlank)
                ?.let { return it }
        }
        return null
    }

    /**
     * Recorre la ficha de una colección y recoge solo las pistas de su
     * estantería. Así no se cuelan las recomendaciones que YouTube añade
     * debajo del álbum.
     */
    private fun collectCollectionRenderers(
        element: JsonElement,
        out: MutableList<JsonObject>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val shelf = element["musicPlaylistShelfRenderer"] as? JsonObject
                    ?: element["musicShelfRenderer"] as? JsonObject
                if (shelf != null) {
                    collectSearchRenderers(shelf, out, limit)
                    if (out.isNotEmpty()) return
                }
                // VLLM y algunas vistas de biblioteca pueden presentar la lista
                // en un musicShelfRenderer sin el wrapper musicPlaylistShelfRenderer.
                if (out.isEmpty() && element["musicResponsiveListItemRenderer"] is JsonObject) {
                    out += element["musicResponsiveListItemRenderer"] as JsonObject
                    if (out.size >= limit) return
                }
                for (value in element.values) collectCollectionRenderers(value, out, limit)
            }
            is JsonArray -> {
                for (value in element) {
                    if (out.size >= limit) return
                    collectCollectionRenderers(value, out, limit)
                }
            }
            else -> Unit
        }
    }

    /** Recorre el JSON de búsqueda y recoge los renderers de pista. */
    private fun collectSearchRenderers(
        element: JsonElement,
        out: MutableList<JsonObject>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val renderer = element["musicResponsiveListItemRenderer"]
                if (renderer is JsonObject) {
                    out += renderer
                    if (out.size >= limit) return
                }
                for (value in element.values) collectSearchRenderers(value, out, limit)
            }
            is JsonArray -> {
                for (value in element) {
                    if (out.size >= limit) return
                    collectSearchRenderers(value, out, limit)
                }
            }
            else -> Unit
        }
    }

    /** Convierte un `musicResponsiveListItemRenderer` en una pista. */
    private fun parseSearchTrack(renderer: JsonObject): SearchTrack? {
        val id = videoIdOf(renderer) ?: return null
        val title = runsOf(renderer, 0).joinToString("").trim()
        if (title.isEmpty()) return null

        // Una columna puede tener varios artistas enlazados: se reconstruye
        // primero el texto completo y solo entonces se separa por bullets.
        val pieces = metadataSegmentsOf(renderer, 1)
        val durationIndex = pieces.indexOfFirst { parseDuration(it) != null }
        val durationMs = if (durationIndex >= 0) {
            parseDuration(pieces[durationIndex]) ?: 0L
        } else {
            fixedDurationOf(renderer) ?: 0L
        }
        val metadata = if (durationIndex >= 0) pieces.take(durationIndex) else pieces
        val clean = metadata.filterNot { piece ->
            isMetadataTypeLabel(piece) || PLAY_COUNT.matches(piece)
        }
        val artist = clean.firstOrNull().orEmpty().takeUnless(::isMetadataJoiner).orEmpty()
        val album = clean.drop(1).firstOrNull { segment ->
            !isMetadataJoiner(segment) && isUsableCollectionTitle(segment)
        }.orEmpty()
        return SearchTrack(
            id = id,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkOf(renderer),
            remoteSetVideoId = (renderer["playlistItemData"] as? JsonObject)
                ?.get("setVideoId")?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?.takeIf(String::isNotBlank),
        )
    }

    /** Recompone la columna antes de separar artista y álbum. */
    private fun metadataSegmentsOf(renderer: JsonObject, index: Int): List<String> {
        val completeText = runsOf(renderer, index).joinToString("")
            .replace('\u00A0', ' ')
            .trim()
        if (completeText.isBlank()) return emptyList()
        return completeText
            .split(Regex("\\s*[•·]\\s*"))
            .map(String::trim)
            .filter(String::isNotBlank)
    }

    private fun isMetadataJoiner(value: String): Boolean =
        normalizeCatalogText(value) in setOf("y", "and", "or", "feat", "ft")

    /** Las diferentes partes de texto de una columna del renderer. */
    private fun runsOf(renderer: JsonObject, index: Int): List<String> {
        val flex = renderer["flexColumns"] as? JsonArray ?: return emptyList()
        val column = flex.getOrNull(index) as? JsonObject ?: return emptyList()
        val rendered = column["musicResponsiveListItemFlexColumnRenderer"] as? JsonObject
            ?: return emptyList()
        val text = rendered["text"] as? JsonObject ?: return emptyList()
        (text["simpleText"] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)?.let {
            return listOf(it)
        }
        val runs = text["runs"] as? JsonArray ?: return emptyList()
        return runs.mapNotNull { run ->
            ((run as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
        }
    }

    /** El identificador del vídeo, venga en la lista o en el botón de play. */
    private fun videoIdOf(renderer: JsonObject): String? {
        val playlist = renderer["playlistItemData"] as? JsonObject
        (playlist?.get("videoId") as? JsonPrimitive)?.contentOrNull
            ?.takeIf(String::isNotBlank)
            ?.let { return it }
        val navigation = renderer["navigationEndpoint"] as? JsonObject
        val watch = navigation?.get("watchEndpoint") as? JsonObject
        return (watch?.get("videoId") as? JsonPrimitive)?.contentOrNull
            ?.takeIf(String::isNotBlank)
    }

    /**
     * Algunas respuestas de Innertube incluyen el tipo de resultado dentro de
     * la columna que normalmente contiene al artista (p. ej. «Canción»).
     * Normalizamos diacríticos y contadores antes de aceptar ese texto como
     * metadato para que nunca se pinte «Canción» como nombre del artista.
     */
    private fun isMetadataTypeLabel(value: String): Boolean {
        val normalized = Normalizer.normalize(value.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()
        if (normalized in TYPE_LABELS) return true
        return normalized.matches(
            Regex("^\\d+\\s+(song|video|album|artist|playlist|single|episode|cancion|canciones|artista|lista de reproduccion)$"),
        )
    }

    /** La portada de mayor tamaño disponible en cualquiera de los esquemas de thumbnail. */
    private fun artworkOf(renderer: JsonObject): String? {
        data class Candidate(val url: String, val area: Long, val order: Int)
        val candidates = mutableListOf<Candidate>()
        var order = 0

        fun collect(element: JsonElement, depth: Int) {
            if (depth > 12) return
            when (element) {
                is JsonObject -> {
                    val url = (element["url"] as? JsonPrimitive)?.contentOrNull
                        ?.trim()
                        ?.takeIf { it.startsWith("https://") || it.startsWith("http://") || it.startsWith("//") }
                    if (url != null) {
                        val width = (element["width"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
                        val height = (element["height"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
                        candidates += Candidate(if (url.startsWith("//")) "https:$url" else url, width * height, order++)
                    }
                    element.forEach { (key, child) ->
                        // Las URLs de navegación no son imágenes; no recorrerlas.
                        if (key != "navigationEndpoint" && key != "watchEndpoint") collect(child, depth + 1)
                    }
                }
                is JsonArray -> element.forEach { collect(it, depth + 1) }
                else -> Unit
            }
        }

        val thumbnailRoots = listOf("thumbnail", "thumbnails", "thumbnailRenderer", "thumbnailDetails")
            .mapNotNull(renderer::get)
        thumbnailRoots.forEach { collect(it, 0) }
        // Algunas respuestas colocan thumbnails directamente al nivel del renderer.
        if (candidates.isEmpty()) renderer["thumbnail"]?.let { collect(it, 0) }
        return candidates.maxWithOrNull(
            compareBy<Candidate> { it.area }.thenBy { it.order }.thenBy { it.url.length },
        )?.url
    }

    /**
     * La duración que YouTube pone en la columna fija de una pista.
     *
     * Sobre todo aparece en las fichas de álbum y de lista: la segunda
     * columna solo lleva el artista, y los minutos quedan a la derecha en
     * `musicResponsiveListItemFixedColumnRenderer`.
     */
    private fun fixedDurationOf(renderer: JsonObject): Long? {
        val fixed = renderer["fixedColumns"] as? JsonArray ?: return null
        for (column in fixed) {
            val item = (column as? JsonObject)
                ?.get("musicResponsiveListItemFixedColumnRenderer") as? JsonObject
                ?: continue
            val text = item["text"] as? JsonObject ?: continue
            (text["simpleText"] as? JsonPrimitive)?.contentOrNull?.let { value ->
                parseDuration(value)?.let { return it }
            }
            val runs = text["runs"] as? JsonArray ?: continue
            for (run in runs) {
                val value = ((run as? JsonObject)?.get("text") as? JsonPrimitive)
                    ?.contentOrNull
                    ?: continue
                parseDuration(value)?.let { return it }
            }
        }
        return null
    }

    /** Convierte "5:55" o "1:02:03" en milisegundos. */
    private fun parseDuration(text: String): Long? {
        if (!DURATION.matches(text)) return null
        var seconds = 0L
        for (part in text.split(":")) {
            seconds = seconds * 60 + (part.toIntOrNull() ?: return null)
        }
        return seconds * 1_000L
    }

    /** Mantiene la caché de búsquedas en un tamaño razonable. */
    private fun trimSearchCache() {
        if (searchCache.size <= MAX_SEARCH_CACHE) return
        searchCache.entries
            .sortedBy { it.value.storedAtMs }
            .take(searchCache.size - MAX_SEARCH_CACHE)
            .forEach { searchCache.remove(it.key) }
    }

    /** Mantiene la caché de catálogos en un tamaño razonable. */
    private fun trimCatalogCache() {
        if (catalogCache.size <= MAX_SEARCH_CACHE) return
        catalogCache.entries
            .sortedBy { it.value.storedAtMs }
            .take(catalogCache.size - MAX_SEARCH_CACHE)
            .forEach { catalogCache.remove(it.key) }
    }

    /** Mantiene la caché de colecciones en un tamaño razonable. */
    private fun trimCollectionCache() {
        if (collectionCache.size <= MAX_SEARCH_CACHE) return
        collectionCache.entries
            .sortedBy { it.value.storedAtMs }
            .take(collectionCache.size - MAX_SEARCH_CACHE)
            .forEach { collectionCache.remove(it.key) }
    }

    /**
     * La sesión activa, aplicada al motor de InnerTube.
     *
     * La llama el gestor de cuentas después de guardar un alta, un cambio de
     * canal o un cierre de sesión. Las cachés se tiran aquí mismo: una
     * resolución o una búsqueda hecha con la cuenta anterior no vale para la
     * nueva, aunque la cookie sea la misma (dos canales de la misma cuenta
     * responden cosas distintas).
     */
    fun onSessionChanged(session: YoutubeSession? = sessions.activeYoutubeSession()) {
        applySessionSnapshot(session)
        clearSessionCaches()
    }

    private fun applySessionSnapshot(session: YoutubeSession?) {
        innerTube.replaceSession(
            session?.cookie,
            session?.visitorData,
            session?.dataSyncId,
            session?.authUser ?: "0",
            session?.isSignedIn == true,
        )
        appliedSessionKey = session?.cacheKey
    }

    private fun clearSessionCaches() {
        cache.clear()
        searchCache.clear()
        catalogCache.clear()
        collectionCache.clear()
    }

    /**
     * Aplica la sesión si ha cambiado y asegura un visitante.
     *
     * El visitante es lo único que InnerTube necesita sin cuenta; se pide una
     * vez y se conserva hasta que una sesión nueva lo reemplace.
     */
    private suspend fun ensureSession(): YoutubeSession? {
        val session = sessions.activeYoutubeSession()
        if (session?.cacheKey != appliedSessionKey) {
            applySessionSnapshot(session)
            clearSessionCaches()
        }
        if (innerTube.visitorData.isNullOrBlank()) {
            runCatching { innerTube.fetchFreshVisitorData() }
                .onSuccess { data ->
                    if (!data.isNullOrBlank()) innerTube.visitorData = data
                }
                .onFailure { ExtLog.w("YT no se pudo obtener el visitante: ${it.message}") }
        }
        return session
    }

    /**
     * Extrae el audio y reintenta con otros clientes si el CDN rechaza la URL.
     *
     * Algunos perfiles devuelven una URL firmada que el CDN luego rechaza.
     * Cuando pasa, se excluye ese cliente y se vuelve a pedir; InnerTubeX
     * elige entonces el siguiente perfil disponible.
     */
    private suspend fun extractWithRetries(videoId: String): ExtractedStream {
        var lastError: Throwable? = null
        for (quality in listOf(AudioQuality.MP4, AudioQuality.AUTO)) {
            val excluded = mutableSetOf<String>()
            for (attempt in 0 until MAX_ATTEMPTS) {
                val stream = try {
                    extractor.extract(
                        videoId = videoId,
                        hints = ContentHints().withStreamCapabilities(
                            allowHls = false,
                            allowSabr = false,
                            allowBoundedRange = true,
                        ),
                        excludedClients = excluded.toSet(),
                        audioQuality = quality,
                    )
                } catch (error: StreamResolveException) {
                    lastError = error
                    val failed = error.diagnostics?.attempts
                        ?.mapNotNull { it.profileId ?: it.clientName.takeIf(String::isNotBlank) }
                        ?.toSet()
                        .orEmpty()
                    if (failed.isEmpty() || !excluded.addAll(failed)) break
                    continue
                } catch (error: Exception) {
                    lastError = error
                    break
                }

                if (stream == null) {
                    lastError = ResolveException("no_stream", "YouTube no devolvió ningún flujo")
                    break
                }
                if (stream.sabrBootstrap != null || stream.audioUrl.isBlank()) {
                    lastError = ResolveException("sabr_only", "El flujo no es directo")
                    break
                }

                if (probe(stream, cookie = sessions.cookieHeader(SessionStore.YOUTUBE))) {
                    return stream
                }

                lastError = ResolveException(
                    "cdn_rejected",
                    "El CDN rechazó el audio de ${stream.clientName}",
                )
                val profile = stream.profileId.ifBlank { stream.clientName }
                if (!excluded.add(profile)) break
                ExtLog.w(
                    "YT ${stream.clientName} devolvió una URL rechazada; " +
                        "se prueba otro cliente (intento ${attempt + 1})",
                )
            }
        }
        throw when (val error = lastError) {
            is ResolveException -> error
            is StreamResolveException -> ResolveException(
                error.reason.name.lowercase(),
                error.message ?: "No se pudo resolver el audio",
                error,
            )
            else -> ResolveException(
                "resolve_failed",
                error?.message ?: "No se pudo resolver el audio",
                error,
            )
        }
    }

    /**
     * Pide unos pocos bytes al CDN para comprobar que la URL está viva.
     *
     * No vale con mirar solo el código de estado del extractor: una URL
     * firmada puede seguir pareciendo válida y responder 403 al pedirla. Se
     * usa el mismo cliente Ktor/OkHttp de InnerTubeX, que reutiliza conexiones
     * y no se queda esperando como `HttpURLConnection` en algunos CDN.
     */
    private suspend fun probe(stream: ExtractedStream, cookie: String?): Boolean {
        val started = System.currentTimeMillis()
        val end = if (stream.useRangeChunks) {
            maxOf(1L, stream.rangeChunkSizeBytes) - 1
        } else {
            1L
        }
        return try {
            val response = http.get(stream.audioUrl) {
                stream.headers.forEach { (key, value) -> header(key, value) }
                header("Range", "bytes=0-$end")
                header("Accept-Encoding", "identity")
                if (!cookie.isNullOrBlank()) header("Cookie", cookie)
            }
            val status = response.status.value
            if (status !in 200..299) {
                ExtLog.w("YT el CDN respondió $status al probar ${stream.clientName}")
                response.bodyAsChannel().cancel()
                return false
            }
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(1)
            val read = try {
                channel.readAvailable(buffer, 0, 1)
            } finally {
                channel.cancel()
            }
            ExtLog.i(
                "YT prueba CDN ${stream.clientName}: $status, $read byte(s) " +
                    "en ${System.currentTimeMillis() - started} ms",
            )
            read > 0
        } catch (error: Exception) {
            ExtLog.w(
                "YT la prueba del CDN falló tras ${System.currentTimeMillis() - started} ms: " +
                    error.message,
            )
            false
        }
    }

    /** Cierra el cliente HTTP cuando el servicio de extensiones termina. */
    fun close() {
        runCatching { http.close() }
        clearSessionCaches()
    }

    private companion object {
        const val MUSIC_ORIGIN = "https://music.youtube.com"
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36"

        /** Marca de caché cuando no hay ninguna cuenta activa. */
        const val ANONYMOUS_SESSION = "anon"

        /** Solo identificadores de vídeo de YouTube. */
        val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

        /** Una duración de pista: "5:55" o "1:02:03". */
        val DURATION = Regex("^\\d{1,2}(:\\d{2}){1,2}$")

        /** "1.8M plays", "313M de vistas" y equivalentes. */
        val PLAY_COUNT = Regex(
            "^[\\d.,]+\\s*[KMB]?\\s*(de\\s+)?(plays|reproducciones|views|vistas|oyentes|visualizaciones)\\b.*$",
            RegexOption.IGNORE_CASE,
        )

        /** Etiquetas de tipo que no son el artista. */
        val TYPE_LABELS = setOf(
            "song", "video", "album", "artist", "playlist", "single", "episode",
            "cancion", "canciones", "artista", "lista de reproduccion",
            "musique", "chanson", "lied",
        )

        /** Cuántas veces se reintenta con clientes distintos. */
        const val MAX_ATTEMPTS = 4

        /** Cuánto se reutiliza una resolución antes de volver a pedirla. */
        const val CACHE_MS = 10 * 60 * 1_000L

        /** Cuánto se reutiliza una búsqueda. */
        const val SEARCH_CACHE_MS = 5 * 60 * 1_000L

        /** Filtros de YouTube Music para el resto del catálogo. */
        const val ALBUM_FILTER = "EgWKAQIYAWoMEA4QChADEAQQCRAF"
        const val PLAYLIST_FILTER = "EgWKAQIoAWoMEA4QChADEAQQCRAF"
        const val ARTIST_FILTER = "EgWKAQIgAWoMEA4QChADEAQQCRAF"

        /** Cuántas búsquedas se guardan como máximo. */
        const val MAX_SEARCH_CACHE = 24

        /** Cuántas estanterías y tarjetas se aceptan del Inicio. */
        const val MAX_HOME_SHELVES = 24
        const val MAX_HOME_ITEMS = 30
        const val MAX_LIBRARY_PAGES = 5

        /** Las páginas que completan el Inicio personalizado. */
        const val HOME_NEW_RELEASES = "FEmusic_new_releases"
        const val HOME_CHARTS = "FEmusic_charts"
        const val HOME_EXPLORE = "FEmusic_explore"

        /** Cuántas sugerencias de texto se devuelven. */
        const val MAX_SUGGESTIONS = 10

        /** El máximo de JSON de búsqueda que se acepta. */
        const val MAX_SEARCH_BYTES = 4 * 1024 * 1024
    }
}
