package com.liora.android.extensions.youtube

import android.content.Context
import com.liora.android.data.video.MusicVideoTypes
import com.liora.android.extensions.ExtLog
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.net.Ipv4FirstDns
import com.liora.android.extensions.session.SessionStore
import com.liora.android.extensions.session.YoutubeSession
import com.liora.android.extensions.session.sapisidOf
import com.liora.android.extensions.youtube.potoken.PoTokenGenerator
import com.liora.android.extensions.youtube.potoken.PoTokenWebView
import com.metrolist.innertubex.InnerTube
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodedPath
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
 * Resuelve audio, vídeo y búsquedas de YouTube Music usando InnerTubeX.
 */
class YoutubeResolver(
    private val sessions: SessionStore,
    context: Context,
) {
    private val appContext = context.applicationContext

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Acuña PO tokens de BotGuard en un WebView. Sin ellos InnerTubeX no
     * puede elegir WEB_REMIX/WEB para vídeo: son los únicos clientes que
     * devuelven un stream de vídeo progresivo sin SABR.
     */
    private val poTokens by lazy {
        PoTokenGenerator(
            createMinter = { PoTokenWebView.getNewPoTokenGenerator(appContext) },
        )
    }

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
            const val SONG_FILTER = "EgWKAQIIAWoKEAkQBRAKEAMQBA=="
        }
    }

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

    data class HomeItem(
        val title: String,
        val subtitle: String,
        val artworkUrl: String?,
        val videoId: String?,
        val browseId: String?,
        val kind: String,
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

    data class HomeFeed(
        val shelves: List<HomeShelf>,
        val continuation: String?,
    ) {
        fun toJson(): JSONObject = JSONObject()
            .put("shelves", JSONArray(shelves.map { it.toJson() }))
            .put("continuation", continuation ?: JSONObject.NULL)
    }

    data class SearchPage(
        val catalog: SearchCatalog,
        val continuation: String?,
    )

    enum class SearchFilter(val label: String, val params: String?) {
        ALL("Todo", null),
        SONGS("Canciones", "EgWKAQIIAWoKEAkQChAFEAMQBA=="),
        VIDEOS("Vídeos", "EgWKAQIQAWoKEAkQChAFEAMQBA=="),
        ALBUMS("Álbumes", "EgWKAQIYAWoKEAkQChAFEAMQBA=="),
        ARTISTS("Artistas", "EgWKAQIgAWoKEAkQChAFEAMQBA=="),
        PLAYLISTS("Listas", "EgWKAQIoAWoKEAkQChAFEAMQBA=="),
    }

    class ResolveException(
        val reason: String,
        message: String,
        cause: Throwable? = null,
    ) : IllegalStateException(message, cause)

    class SearchException(
        val reason: String,
        message: String,
        cause: Throwable? = null,
    ) : IllegalStateException(message, cause)

    data class Resolved(
        val videoId: String,
        val url: String,
        val videoUrl: String? = null,
        val videoMimeType: String? = null,
        val musicVideoType: String? = null,
        val videoCodecs: String? = null,
        val videoBitrate: Int? = null,
        val videoWidth: Int? = null,
        val videoHeight: Int? = null,
        val availableVideoHeights: List<Int> = emptyList(),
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
        val playbackUrl: String? = null,
        val watchtimeUrl: String? = null,
    ) {
        /** ¿YouTube la declara como audio con carátula en vez de videoclip? */
        val isStaticArtTrack: Boolean
            get() = MusicVideoTypes.isStaticArtTrack(musicVideoType)

        fun toJson(): JSONObject {
            val headerJson = JSONObject()
            headers.forEach { (key, value) -> headerJson.put(key, value) }
            return JSONObject()
                .put("ok", true)
                .put("videoId", videoId)
                .put("url", url)
                .put("videoUrl", videoUrl ?: JSONObject.NULL)
                .put("musicVideoType", musicVideoType ?: JSONObject.NULL)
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
                    dns(Ipv4FirstDns)
                }
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 20_000
                connectTimeoutMillis = 8_000
                socketTimeoutMillis = 15_000
            }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            install(youtubePageIdPlugin(sessions))
            followRedirects = false
        }
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val logger = InnerTubeLogger { event: InnerTubeLogEvent ->
        val details = if (event.details.isEmpty()) {
            ""
        } else {
            " " + event.details.entries.joinToString(" ") { "${it.key}=${it.value}" }
        }
        val message = "YT ${event.tag}: ${event.message}$details"
        when (event.level) {
            InnerTubeLogLevel.ERROR -> ExtLog.e(message)
            InnerTubeLogLevel.WARN -> ExtLog.w(message)
            InnerTubeLogLevel.INFO -> ExtLog.i(message)
            InnerTubeLogLevel.DEBUG -> ExtLog.i(message)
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
            tokenProvider = poTokens.asTokenProvider(),
            logger = logger,
        )
    }

    private val inFlightMutex = Mutex() // solo protege el acceso al mapa/caché (microsegundos)
    private val searchMutex = Mutex()
    private val cache = ConcurrentHashMap<String, Cached>()
    private val videoUnavailableCache = ConcurrentHashMap<String, Long>()
    private val inFlightAudioResolves = ConcurrentHashMap<String, Deferred<Resolved>>()
    private val inFlightVideoResolves = ConcurrentHashMap<String, Deferred<Resolved>>()
    private val searchCache = ConcurrentHashMap<String, CachedSearch>()
    private val catalogCache = ConcurrentHashMap<String, CachedCatalog>()
    private val collectionCache = ConcurrentHashMap<String, CachedCollection>()

    @Volatile
    private var appliedSessionKey: String? = null

    @Volatile
    private var preferOkHttpSearch = false

    private val searchOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .dns(Ipv4FirstDns)
            .build()
    }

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
     * Descarta la resolución en caché de un vídeo.
     *
     * Un flujo de googlevideo puede empezar a responder 403 si el nodo CDN
     * asignado deja de servir la URL. Al reintentar hay que resolver de nuevo
     * para recibir otro nodo/URL en lugar de volver a usar la misma.
     */
    fun invalidateAudioCache(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val keysToRemove = cache.keys.filter { it.endsWith(":$cleanId") || it == cleanId }
        for (k in keysToRemove) {
            cache.remove(k)
        }
        ExtLog.i("YT cache de audio invalidada para $cleanId (${keysToRemove.size} entradas)")
    }

    fun invalidateVideoCache(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val marker = "|$cleanId|"
        cache.keys.filter { it.contains(marker) }.forEach { cache.remove(it) }
        videoUnavailableCache.keys.filter { it.contains(marker) }
            .forEach { videoUnavailableCache.remove(it) }
    }

    /**
     * Borra solo el marcador de "este vídeo no tiene stream visual".
     *
     * Se usa al reintentar a mano: una resolución de vídeo que ya estaba en
     * caché sigue siendo válida y se reutiliza al instante; solo se descarta
     * el recuerdo del fallo anterior.
     */
    fun invalidateVideoUnavailable(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val marker = "|$cleanId|"
        videoUnavailableCache.keys.filter { it.contains(marker) }
            .forEach { videoUnavailableCache.remove(it) }
    }

    private fun validCached(key: String): Resolved? {        val cached = cache[key] ?: return null
        val now = System.currentTimeMillis()
        val isFresh = now < cached.storedAtMs + CACHE_MS &&
                cached.resolved.expiresAtMs?.let { now < it - 60_000 } != false
        if (isFresh) return cached.resolved
        cache.remove(key)
        return null
    }

    private suspend fun awaitPoTokenWarmUp(timeoutMs: Long = 2_500L) {
        ensureSession()
        val visitor = innerTube.visitorData?.takeIf { it.isNotBlank() } ?: return
        val warmJob = bgScope.launch {
            runCatching { poTokens.warmUp(visitor) }
                .onFailure { ExtLog.w("YT warmUp PO token: ${it.message}") }
        }
        withTimeoutOrNull(timeoutMs) {
            warmJob.join()
        }
    }

    suspend fun resolve(videoId: String): Resolved = resolve(videoId, preferVideo = false)

    private fun audioCacheKeyFor(sessionPrefix: String, cleanId: String): String =
        "$sessionPrefix|$cleanId|a|a"

    /**
     * Resuelve el audio de [videoId] en segundo plano para adelantar la
     * siguiente pista de la cola. Reutiliza la caché y el single-flight de
     * [resolve], así que si el usuario salta a esa pista mientras se está
     * prefetcheando no se duplica la petición.
     */
    fun prefetchAudio(videoId: String) {
        val cleanId = videoId.trim()
        if (!VIDEO_ID.matches(cleanId)) return
        bgScope.launch {
            runCatching {
                val session = ensureSession()
                val sessionPrefix = session?.cacheKey ?: ANONYMOUS_SESSION
                val cacheKey = audioCacheKeyFor(sessionPrefix, cleanId)
                if (validCached(cacheKey) != null) return@runCatching
                if (inFlightAudioResolves[cacheKey]?.isActive == true) return@runCatching
                ExtLog.i("YT prefetch inicio id=$cleanId")
                resolve(cleanId, preferVideo = false)
                ExtLog.i("YT prefetch listo id=$cleanId")
            }.onFailure { error ->
                if (error !is CancellationException) {
                    ExtLog.w("YT prefetch falló id=$cleanId: ${error.message}")
                }
            }
        }
    }

    suspend fun resolve(
        videoId: String,
        preferVideo: Boolean,
        maxVideoHeight: Int? = null,
        videoOnlyProbe: Boolean = false,
    ): Resolved {
        val cleanId = videoId.trim()
        if (!VIDEO_ID.matches(cleanId)) {
            throw ResolveException("invalid_id", "El identificador '$videoId' no es un vídeo de YouTube")
        }

        val session = ensureSession()
        val sessionPrefix = session?.cacheKey ?: ANONYMOUS_SESSION
        val modeTag = if (preferVideo) "v" else "a"
        val heightTag = if (preferVideo) (maxVideoHeight ?: "auto") else "a"
        val cacheKey = "$sessionPrefix|$cleanId|$modeTag|$heightTag"
        val audioCacheKey = audioCacheKeyFor(sessionPrefix, cleanId)

        validCached(cacheKey)?.let { cached ->
            if (!preferVideo) warmUpPoToken()
            return cached
        }
        if (preferVideo) {
            videoUnavailableCache[cacheKey]?.let { failedAt ->
                if (System.currentTimeMillis() < failedAt + VIDEO_UNAVAILABLE_CACHE_MS) {
                    if (videoOnlyProbe) {
                        throw ResolveException("no_video", "El video no tiene stream visual")
                    }
                    return resolve(cleanId, preferVideo = false)
                }
                videoUnavailableCache.remove(cacheKey)
            }
        }

        return resolveLocked(
            cleanId = cleanId,
            preferVideo = preferVideo,
            maxVideoHeight = maxVideoHeight,
            cacheKey = cacheKey,
            audioCacheKey = audioCacheKey,
            videoOnlyProbe = videoOnlyProbe,
        )
    }

    private suspend fun resolveLocked(
        cleanId: String,
        preferVideo: Boolean,
        maxVideoHeight: Int?,
        cacheKey: String,
        audioCacheKey: String,
        videoOnlyProbe: Boolean = false,
    ): Resolved {
        // 1) Lectura rápida de caché sin candado
        validCached(cacheKey)?.let { cached ->
            if (!preferVideo) warmUpPoToken()
            return cached
        }
        if (preferVideo) {
            videoUnavailableCache[cacheKey]?.let { failedAt ->
                if (System.currentTimeMillis() < failedAt + VIDEO_UNAVAILABLE_CACHE_MS) {
                    if (videoOnlyProbe) {
                        throw ResolveException("no_video", "El video no tiene stream visual")
                    }
                    validCached(audioCacheKey)?.let { return it }
                } else {
                    videoUnavailableCache.remove(cacheKey)
                }
            }
        }

        val inFlightMap = if (preferVideo) inFlightVideoResolves else inFlightAudioResolves

        // 2) Sección crítica mínima: obtener o crear el Deferred compartido
        val deferred = inFlightMutex.withLock {
            validCached(cacheKey)?.let { cached ->
                if (!preferVideo) warmUpPoToken()
                return cached
            }

            inFlightMap[cacheKey]?.takeIf { it.isActive }?.let { return@withLock it }

            lateinit var newDeferred: Deferred<Resolved>
            newDeferred = bgScope.async {
                try {
                    performResolve(
                        cleanId = cleanId,
                        preferVideo = preferVideo,
                        maxVideoHeight = maxVideoHeight,
                        cacheKey = cacheKey,
                        audioCacheKey = audioCacheKey,
                        videoOnlyProbe = videoOnlyProbe,
                    )
                } finally {
                    // Solo remueve si sigue siendo la misma instancia (evita borrar uno más nuevo)
                    inFlightMap.remove(cacheKey, newDeferred)
                }
            }
            inFlightMap[cacheKey] = newDeferred
            newDeferred
        }

        // 3) Espera cooperativa: si el llamador se cancela (ej. salto de pista),
        // este await() se cancela inmediatamente sin bloquear al resto.
        return deferred.await()
    }

    private suspend fun performResolve(
        cleanId: String,
        preferVideo: Boolean,
        maxVideoHeight: Int?,
        cacheKey: String,
        audioCacheKey: String,
        videoOnlyProbe: Boolean,
    ): Resolved {
        val stream = extractWithRetries(
            videoId = cleanId,
            preferVideo = preferVideo,
            maxVideoHeight = maxVideoHeight,
            cachedAudioFallback = if (preferVideo) validCached(audioCacheKey) else null,
            allowAudioFallback = !videoOnlyProbe,
        )
        if (stream.cachedFallback != null) {
            return stream.cachedFallback
        }

        val extracted = stream.extracted
            ?: throw ResolveException("no_stream", "YouTube no devolvió ningún flujo")
        if (extracted.sabrBootstrap != null) {
            throw ResolveException(
                "sabr_only",
                "YouTube solo ofreció un flujo SABR, que Liora no puede reproducir",
            )
        }
        val finalAudioUrl = stream.finalAudioUrl?.takeIf { it.isNotBlank() } ?: extracted.audioUrl
        if (finalAudioUrl.isBlank()) {
            throw ResolveException("no_stream", "YouTube no devolvió una URL de audio")
        }

        val headers = extracted.headers.toMutableMap()
        if (extracted.requireBoundedRange) {
            headers["Range"] = "bytes=0-"
        }

        val metadata = extracted.mediaMetadata
        val artwork = metadata?.thumbnails
            ?.maxByOrNull { (it.width ?: 0) * (it.height ?: 0) }
            ?.url
        val musicVideoType = metadata?.musicVideoType
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        // Las pistas ATV devuelven un flujo "visual" que solo es la carátula
        // estática del álbum. Nunca se acepta como versión en vídeo.
        val validVideoUrl = if (preferVideo && !MusicVideoTypes.isStaticArtTrack(musicVideoType)) {
            (stream.finalVideoUrl ?: extracted.videoUrl)?.takeIf { it.isNotBlank() }
        } else {
            null
        }

        val resolved = Resolved(
            videoId = cleanId,
            url = finalAudioUrl,
            videoUrl = validVideoUrl,
            videoMimeType = extracted.videoMimeType,
            musicVideoType = musicVideoType,
            videoCodecs = extracted.videoCodecs,
            videoBitrate = extracted.videoBitrate,
            videoWidth = extracted.videoWidth,
            videoHeight = extracted.videoHeight,
            availableVideoHeights = extracted.availableVideoHeights.orEmpty(),
            headers = headers,
            mimeType = extracted.mimeType,
            codecs = extracted.codecs,
            bitrate = extracted.bitrate,
            sampleRate = extracted.sampleRate,
            durationMs = metadata?.durationSeconds?.times(1_000),
            title = metadata?.title,
            artist = metadata?.author,
            artworkUrl = artwork,
            expiresAtMs = extracted.expiresAt?.toEpochMilliseconds(),
            contentLengthBytes = extracted.contentLengthBytes,
            itag = extracted.itag,
            clientName = extracted.clientName,
            profileId = extracted.profileId,
            requireBoundedRange = extracted.requireBoundedRange,
            loudnessDb = extracted.loudnessDb,
            playbackUrl = extracted.playbackTracking?.playbackUrl,
            watchtimeUrl = extracted.playbackTracking?.watchtimeUrl,
        )
        val now = System.currentTimeMillis()
        if (!preferVideo) {
            cache[cacheKey] = Cached(resolved, now)
        } else if (validVideoUrl != null) {
            cache[cacheKey] = Cached(resolved, now)
        } else {
            videoUnavailableCache[cacheKey] = now
            cache.putIfAbsent(audioCacheKey, Cached(resolved, now))
        }
        val modeTag = if (preferVideo) "v" else "a"
        ExtLog.i(
            "YT resuelto $cleanId ($modeTag) con ${extracted.clientName} " +
                    "(itag ${extracted.itag}, video=${validVideoUrl != null}, " +
                    "res=${extracted.videoWidth ?: "?"}x${extracted.videoHeight ?: "?"}, " +
                    "musicVideoType=${musicVideoType ?: "desconocido"})",
        )
        if (!preferVideo) warmUpPoToken()
        return resolved
    }

    /**
     * Cancela una resolución en vuelo para un vídeo concreto.
     *
     * Solo debe llamarse cuando la pista anterior ya no es la actual ni un
     * prefetch que siga haciendo falta. El `await()` de otros llamadores se
     * cancelará con `CancellationException`, que es lo esperado.
     */
    fun cancelResolve(videoId: String) {
        val cleanId = videoId.trim()
        if (cleanId.isEmpty()) return
        val marker = "|$cleanId|"
        inFlightAudioResolves.entries
            .filter { (key, _) -> key.contains(marker) }
            .forEach { (key, deferred) ->
                if (inFlightAudioResolves.remove(key, deferred)) {
                    deferred.cancel()
                }
            }
    }

    fun warmUpPoToken() {
        bgScope.launch {
            ensureSession()
            innerTube.visitorData
                ?.takeIf { it.isNotBlank() }
                ?.let { poTokens.warmUp(it) }
        }
    }

    suspend fun resolveVideo(title: String, artist: String): ProviderTrack? =
        resolveVideoCandidates(title, artist, limit = 1).firstOrNull()

    /**
     * Busca la versión en vídeo de [title] de [artist] y devuelve los candidatos
     * ordenados por probabilidad de ser el videoclip correcto.
     *
     * El primer resultado de la búsqueda no siempre es el videoclip: puede ser
     * un audio automático, una cover, un lyric video o directamente un vídeo
     * sin stream visual. Quien llama puede probarlos en orden y quedarse con el
     * primero que realmente tenga vídeo.
     */
    private data class VideoCandidateEval(
        val score: Int,
        val artistMatched: Boolean,
        val titleMatched: Boolean,
        val isTopic: Boolean,
    )

    suspend fun resolveVideoCandidates(
        title: String,
        artist: String,
        limit: Int = 6,
        expectedDurationMs: Long = 0L,
    ): List<ProviderTrack> {
        val cleanTitle = title
            .replace(Regex("""\s*[\(\[].*?[\)\]]\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleanTitle.isEmpty() && artist.isBlank()) return emptyList()
        val queries = buildList {
            if (artist.isNotBlank()) {
                add("$cleanTitle $artist")
                add("$artist $cleanTitle")
                add("$cleanTitle $artist official video".trim())
            } else {
                add(cleanTitle)
                add("$cleanTitle official video".trim())
            }
        }.map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        ExtLog.i("YT resolveVideo buscando: ${queries.joinToString(" | ")}")
        return runCatching {
            val seen = LinkedHashMap<String, SearchTrack>()
            for (query in queries) {
                val page = runCatching {
                    searchFiltered(query, SearchFilter.VIDEOS, limit = 12)
                }.onFailure {
                    ExtLog.w("YT resolveVideo fallo en '$query': ${it.message}")
                }.getOrNull() ?: continue
                ExtLog.i("YT resolveVideo '$query' devolvio ${page.catalog.tracks.size} pistas")
                for (track in page.catalog.tracks) {
                    if (seen.putIfAbsent(track.id, track) == null) {
                        if (seen.size >= 36) break
                    }
                }
                val strong = seen.values.count {
                    val ev = evaluateVideoCandidate(
                        it.title, it.artist, cleanTitle, artist, it.durationMs, expectedDurationMs, title,
                    )
                    ev.artistMatched && ev.titleMatched && !ev.isTopic && ev.score >= 16
                }
                if (strong >= limit && seen.size >= 16) break
            }
            val evaluated = seen.values
                .map { track ->
                    track to evaluateVideoCandidate(
                        track.title, track.artist, cleanTitle, artist, track.durationMs, expectedDurationMs, title,
                    )
                }
                .sortedByDescending { (_, ev) -> ev.score }
            val accepted = evaluated
                .filter { (_, ev) -> ev.artistMatched && ev.titleMatched && ev.score >= 8 }
                .take(limit)
            if (accepted.isEmpty()) {
                ExtLog.i("YT resolveVideo: ningun candidato valido para '$title' - '$artist' (revisados=${evaluated.size})")
                evaluated.take(5).forEach { (st, ev) ->
                    ExtLog.i(
                        "YT resolveVideo descartado: '${st.title}' (${st.id}) " +
                                "artista='${st.artist}' dur=${st.durationMs} " +
                                "artOk=${ev.artistMatched} titOk=${ev.titleMatched} topic=${ev.isTopic} score=${ev.score}",
                    )
                }
                return@runCatching emptyList()
            }
            accepted.map { (st, ev) ->
                ExtLog.i(
                    "YT resolveVideo candidato: '${st.title}' (${st.id}) " +
                            "artista='${st.artist}' dur=${st.durationMs} score=${ev.score}",
                )
                ProviderTrack(
                    id = st.id,
                    title = st.title,
                    artist = st.artist,
                    album = st.album,
                    durationMs = st.durationMs,
                    artworkUrl = st.artworkUrl,
                    providerId = "ytmusic",
                )
            }
        }.onFailure {
            ExtLog.e("YT resolveVideo excepcion: ${it.message}", it)
        }.getOrElse { emptyList() }
    }

    private fun scoreVideoCandidate(
        candidateTitle: String,
        candidateArtist: String,
        wantedTitle: String,
        wantedArtist: String,
        candidateDurationMs: Long = 0L,
        expectedDurationMs: Long = 0L,
        rawWantedTitle: String = wantedTitle,
    ): Int = evaluateVideoCandidate(
        candidateTitle, candidateArtist, wantedTitle, wantedArtist, candidateDurationMs, expectedDurationMs, rawWantedTitle,
    ).score

    private fun evaluateVideoCandidate(
        candidateTitle: String,
        candidateArtist: String,
        wantedTitle: String,
        wantedArtist: String,
        candidateDurationMs: Long = 0L,
        expectedDurationMs: Long = 0L,
        rawWantedTitle: String = wantedTitle,
    ): VideoCandidateEval {
        val title = normalizeVideoText(candidateTitle)
        val artist = normalizeVideoText(candidateArtist)
        val wanted = normalizeVideoText(wantedTitle)
        val rawWanted = normalizeVideoText(rawWantedTitle)
        val wantedBy = normalizeVideoText(wantedArtist)

        val candidateTitleWords = title.split(' ').filter { it.isNotEmpty() }.toSet()
        val candidateAllWords = "$title $artist".split(' ').filter { it.isNotEmpty() }.toSet()

        val artistStopWords = setOf("the", "and", "feat", "with", "los", "las", "del", "por", "von")
        val artistChunks = wantedArtist
            .split(Regex("""(?i)(?:\s*[,&;]\s*|\s+(?:/|feat\.?|ft\.?|with|x)\s+)"""))
            .map { normalizeVideoText(it) }
            .filter { it.length >= 2 }
        val artistMatched = if (artistChunks.isEmpty()) {
            true
        } else {
            artistChunks.any { chunk ->
                (chunk.length >= 3 && (artist.contains(chunk) || title.contains(chunk))) || run {
                    val tokens = chunk.split(' ').filter { it.length >= 2 && it !in artistStopWords }
                    tokens.isNotEmpty() && tokens.all { it in candidateAllWords }
                }
            }
        }

        val titleStopWords = setOf(
            "the", "and", "for", "with", "feat", "from", "this", "that", "your", "you",
            "los", "las", "del", "con", "por", "para", "una", "uno", "que",
        )
        val wantedAllTokens = wanted.split(' ').filter { it.length >= 2 }
        val wantedKeyTokens = wantedAllTokens.filter { it.length >= 3 && it !in titleStopWords }
            .ifEmpty { wantedAllTokens }
        val titleTokenHits = wantedKeyTokens.count { it in candidateTitleWords }
        val titleMatched = when {
            wanted.isBlank() -> false
            title.contains(wanted) -> true
            wantedAllTokens.size in 1..3 -> wantedAllTokens.isNotEmpty() && wantedAllTokens.all { it in candidateTitleWords }
            wantedKeyTokens.isNotEmpty() -> titleTokenHits >= maxOf(2, (wantedKeyTokens.size * 2 + 2) / 3)
            else -> false
        }

        var score = 0
        if (wanted.isNotBlank() && title.contains(wanted)) score += 3
        if (wantedKeyTokens.isNotEmpty()) {
            score += (titleTokenHits * 6) / wantedKeyTokens.size
            if (titleTokenHits == wantedKeyTokens.size) score += 3
        }
        if (artistMatched && wantedBy.isNotBlank()) {
            score += 5
            if (artist == wantedBy || artistChunks.any { it.length >= 3 && artist == it }) score += 3
        }
        if (expectedDurationMs > 0L && candidateDurationMs > 0L) {
            val diffMs = kotlin.math.abs(candidateDurationMs - expectedDurationMs)
            when {
                diffMs <= 15_000L -> score += 5
                diffMs <= 45_000L -> score += 2
                candidateDurationMs < 45_000L -> score -= 8
                diffMs > 120_000L -> score -= 6
                diffMs > 60_000L -> score -= 3
            }
        }
        val official = listOf(
            "official video", "official music video", "video oficial",
            "musica oficial", "music video",
        )
        if (official.any { title.contains(it) }) score += 4
        if (title.contains("official") || title.contains("oficial")) score += 2

        val isTopic = candidateArtist.trim().endsWith("- Topic", ignoreCase = true) ||
                artist.contains("auto generated") ||
                title.contains("provided to youtube")
        if (isTopic) score -= 20

        val conditionalRejects = listOf(
            "karaoke", "cover", "instrumental", "nightcore", "8d audio", "reaction",
            "parody", "tutorial", "letra", "lyrics", "traducao", "legendado",
            "sub espanol", "subtitulada", "ao vivo", "en vivo", "live from", "live at",
            "remix", "sped up", "slowed", "pitched", "bass boosted", "teaser", "demo", "edit",
        )
        if (conditionalRejects.any { title.contains(it) && !rawWanted.contains(it) }) score -= 8

        val nonVideoRejects = listOf(
            "beat saber", "trombone champ", "geometry dash", "gameplay",
            "official audio", "audio only", "visualizer", "provided to youtube",
        )
        if (nonVideoRejects.any { title.contains(it) && !rawWanted.contains(it) }) score -= 10
        if ("osu" in candidateTitleWords && "osu" !in rawWanted.split(' ')) score -= 10

        return VideoCandidateEval(
            score = score,
            artistMatched = artistMatched,
            titleMatched = titleMatched,
            isTopic = isTopic,
        )
    }

    private fun normalizeVideoText(value: String): String =
        java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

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
            .put(
                JSONObject().put("action", "ACTION_SET_PLAYLIST_DESCRIPTION")
                    .put("playlistDescription", description.trim()),
            )
            .put(
                JSONObject().put("action", "ACTION_SET_PLAYLIST_PRIVACY")
                    .put("playlistPrivacy", privacy),
            )
        authenticatedMusicPost(
            endpoint = "browse/edit_playlist",
            payload = JSONObject()
                .put("playlistId", playlistId.removePrefix("VL"))
                .put("actions", actions),
        )
        collectionCache.clear()
        clearSessionCaches()
    }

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

    suspend fun removeRemotePlaylistTrack(playlistId: String, videoId: String, setVideoId: String? = null) {
        require(VIDEO_ID.matches(videoId))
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

    suspend fun deleteRemotePlaylist(playlistId: String) {
        authenticatedMusicPost(
            endpoint = "playlist/delete",
            payload = JSONObject().put("playlistId", playlistId.removePrefix("VL")),
        )
        collectionCache.clear()
        clearSessionCaches()
    }

    suspend fun setRemoteLiked(videoId: String, liked: Boolean) {
        require(VIDEO_ID.matches(videoId)) { "La canción no tiene un ID de YouTube válido." }
        authenticatedMusicPost(
            endpoint = if (liked) "like/like" else "like/removelike",
            payload = JSONObject().put("target", JSONObject().put("videoId", videoId)),
        )
        clearSessionCaches()
    }

    fun newPlaybackCpn(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(16)

    suspend fun reportPlaybackStarted(videoId: String, cpn: String) {
        val resolved = resolve(videoId)
        sendPlaybackStat(resolved.playbackUrl, cpn)
    }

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
                .joinToString("") { b -> "%02x".format(Locale.ROOT, b) }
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
            .joinToString("") { b -> "%02x".format(Locale.ROOT, b) }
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

    suspend fun preload(videoId: String) {
        val cleanId = videoId.trim()
        if (!VIDEO_ID.matches(cleanId)) return
        runCatching { resolve(cleanId) }
    }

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

    suspend fun searchCatalog(
        query: String,
        limit: Int = 20,
        collectionLimit: Int = 12,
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

    suspend fun home(): HomeFeed {
        val started = System.currentTimeMillis()
        val signedIn = ensureSession()?.isSignedIn == true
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

    private suspend fun shelvesOfPage(browseId: String, setLogin: Boolean): HomeFeed {
        val root = parseSearchRoot(
            browseBody(browseId, params = null, continuation = null, setLogin = setLogin),
        )
        val shelves = mutableListOf<HomeShelf>()
        collectHomeShelves(root, shelves)
        return HomeFeed(shelves, continuationToken(root))
    }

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
                cleanId.startsWith("RDAMVM") -> cleanId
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
     * Radio de YouTube Music para un vídeo (RDAMVM + videoId).
     *
     * La radio no se sirve por /browse: ese endpoint responde 400 para
     * RDAMVM. Se pide a /next con playlistId RDAMVM..., que devuelve la cola
     * en playlistPanelVideoRenderer junto con un token de continuación.
     */
    suspend fun radioTracks(videoId: String, limit: Int = 40): List<SearchTrack> {
        val cleanId = videoId.trim()
        if (!VIDEO_ID.matches(cleanId)) return emptyList()
        val safeLimit = limit.coerceIn(1, 100)
        ensureSession()
        val playlistId = "RDAMVM$cleanId"
        return searchMutex.withLock {
            val tracks = linkedMapOf<String, SearchTrack>()
            var continuation: String? = null
            var page = 0
            val started = System.currentTimeMillis()
            while (page < MAX_LIBRARY_PAGES && tracks.size < safeLimit) {
                val root = parseRadioRoot(
                    nextRadioBody(
                        playlistId = playlistId,
                        continuation = continuation,
                    ),
                )
                collectRadioRenderers(root, tracks, safeLimit)
                continuation = continuationToken(root)
                page++
                if (continuation.isNullOrBlank()) break
            }
            val result = tracks.values.take(safeLimit).toList()
            ExtLog.i(
                "YT radio '$cleanId' -> ${result.size} pistas en " +
                        "${System.currentTimeMillis() - started} ms ($page página(s))",
            )
            result
        }
    }

    private suspend fun nextRadioBody(
        playlistId: String,
        continuation: String?,
    ): String {
        val response = try {
            innerTube.next(
                YouTubeClient.WEB_REMIX,
                null,
                playlistId,
                null,
                null,
                if (continuation == null) RADIO_PARAMS else null,
                continuation,
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            throw SearchException(
                "request_failed",
                "YouTube Music no respondió a la radio: ${error.message}",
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
                "No se pudo leer la radio de YouTube Music: ${error.message}",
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

    private fun parseRadioRoot(body: String): JsonElement = try {
        json.parseToJsonElement(body)
    } catch (error: Exception) {
        throw SearchException(
            "invalid_json",
            "La respuesta de radio de YouTube Music no es JSON válido",
            error,
        )
    }

    private fun collectRadioRenderers(
        element: JsonElement,
        out: MutableMap<String, SearchTrack>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val renderer = element["playlistPanelVideoRenderer"] as? JsonObject
                if (renderer != null) {
                    parseRadioTrack(renderer)?.let { track ->
                        if (out.size < limit) out.putIfAbsent(track.id, track)
                    }
                }
                for ((key, value) in element) {
                    if (key == "menu" || key == "menuRenderer") continue
                    collectRadioRenderers(value, out, limit)
                    if (out.size >= limit) return
                }
            }

            is JsonArray -> {
                for (value in element) {
                    collectRadioRenderers(value, out, limit)
                    if (out.size >= limit) return
                }
            }

            else -> Unit
        }
    }

    private fun parseRadioTrack(renderer: JsonObject): SearchTrack? {
        val navigation = renderer["navigationEndpoint"] as? JsonObject
        val watch = navigation?.get("watchEndpoint") as? JsonObject
        val id = (renderer["videoId"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf(String::isNotBlank)
            ?: (watch?.get("videoId") as? JsonPrimitive)?.contentOrNull
                ?.takeIf(String::isNotBlank)
            ?: return null
        val title = textOf(renderer, "title").trim()
        if (title.isEmpty()) return null
        val artist = textOf(renderer, "shortBylineText").trim()
            .ifEmpty { textOf(renderer, "longBylineText").trim() }
        val durationMs = parseDuration(textOf(renderer, "lengthText").trim()) ?: 0L
        val setVideoId = (renderer["playlistSetVideoId"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf(String::isNotBlank)
            ?: (watch?.get("playlistSetVideoId") as? JsonPrimitive)?.contentOrNull
                ?.takeIf(String::isNotBlank)
        return SearchTrack(
            id = id,
            title = title,
            artist = artist,
            album = "",
            durationMs = durationMs,
            artworkUrl = artworkOf(renderer),
            remoteSetVideoId = setVideoId,
        )
    }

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

    private suspend fun searchBody(query: String, filter: String): String =
        searchBodyWithParams(query, filter, null)

    private suspend fun searchBodyWithParams(
        query: String,
        params: String?,
        continuation: String?,
    ): String {
        if (preferOkHttpSearch) {
            return searchBodyViaOkHttp(query, params, continuation)
        }
        val innerTubeError: Exception? = try {
            val response = innerTube.search(
                client = YouTubeClient.WEB_REMIX,
                query = query,
                params = params,
                continuation = continuation,
                setLogin = false,
            )
            val body = response.bodyAsTextLimited(MAX_SEARCH_BYTES)
            if (response.status.value in 200..299) {
                return body
            }
            SearchException(
                "http_${response.status.value}",
                "YouTube Music respondio con el codigo ${response.status.value}",
            )
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            error
        }
        val msg = innerTubeError?.message.orEmpty()
        if (msg.contains("Content-Length mismatch", ignoreCase = true)) {
            preferOkHttpSearch = true
            ExtLog.w("YT search: Content-Length mismatch en InnerTube/Ktor; cambiando busquedas a OkHttp directo")
        } else {
            ExtLog.w("YT search: InnerTube fallo ($msg); reintentando con OkHttp directo")
        }
        return try {
            searchBodyViaOkHttp(query, params, continuation)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (fallbackError: Exception) {
            throw fallbackError
        }
    }

    private suspend fun searchBodyViaOkHttp(
        query: String,
        params: String?,
        continuation: String?,
    ): String = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val version = YouTubeClient.WEB_REMIX.clientVersion
        val language = Locale.getDefault().language.ifBlank { "es" }
        val country = Locale.getDefault().country.ifBlank { "MX" }
        val visitorData = runCatching { sessions.activeYoutubeSession()?.visitorData }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: innerTube.visitorData?.takeIf { it.isNotBlank() }
        val jsonBody = JSONObject().apply {
            put("context", JSONObject().apply {
                put("client", JSONObject().apply {
                    put("clientName", "WEB_REMIX")
                    put("clientVersion", version)
                    put("hl", language)
                    put("gl", country)
                    visitorData?.let { put("visitorData", it) }
                })
                put("user", JSONObject().put("lockedSafetyMode", false))
                put("request", JSONObject().put("useSsl", true))
            })
            if (!continuation.isNullOrBlank()) {
                put("continuation", continuation)
            } else {
                put("query", query)
                if (!params.isNullOrBlank()) put("params", params)
            }
        }
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val requestBuilder = Request.Builder()
            .url("$MUSIC_ORIGIN/youtubei/v1/search?prettyPrint=false")
            .post(jsonBody.toString().toRequestBody(mediaType))
            .header("Accept-Language", "$language-$country,$language;q=0.9,en;q=0.8")
            .header("User-Agent", USER_AGENT)
            .header("X-Origin", MUSIC_ORIGIN)
            .header("Origin", MUSIC_ORIGIN)
            .header("Referer", "$MUSIC_ORIGIN/")
            .header("X-YouTube-Client-Name", YouTubeClient.WEB_REMIX.clientId)
            .header("X-YouTube-Client-Version", version)
        visitorData?.let { requestBuilder.header("X-Goog-Visitor-Id", it) }
        val request = requestBuilder.build()

        searchOkHttpClient.newCall(request).execute().use { response ->
            val status = response.code
            val contentType = response.header("Content-Type").orEmpty()
            val encoding = response.header("Content-Encoding").orEmpty()
            val declaredLen = response.header("Content-Length").orEmpty()
            val location = response.header("Location").orEmpty()
            val text = response.body.string()
            if (status !in 200..299) {
                val preview = text.take(200).replace('\n', ' ').replace('\r', ' ')
                ExtLog.w(
                    "YT search OkHttp HTTP $status len=${text.length} declared=$declaredLen " +
                            "type='$contentType' enc='$encoding' loc='$location' body='$preview'",
                )
                throw SearchException(
                    "http_$status",
                    "YouTube Music respondio con el codigo $status",
                )
            }
            if (text.isBlank()) {
                ExtLog.w(
                    "YT search OkHttp vacio (HTTP $status) declared=$declaredLen type='$contentType' enc='$encoding'",
                )
                throw SearchException("empty_body", "YouTube Music devolvio una respuesta vacia")
            }
            if (text.length.toLong() > MAX_SEARCH_BYTES.toLong()) {
                throw SearchException("body_too_large", "La respuesta de busqueda excede el limite")
            }
            ExtLog.i(
                "YT search OkHttp OK HTTP $status len=${text.length} type='$contentType' enc='$encoding'",
            )
            text
        }
    }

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
                "No se pudieron leer el catálogo de YouTube Music: ${error.message}",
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

    private suspend fun <T> partial(block: suspend () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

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

    private fun parseHomeItem(renderer: JsonObject): HomeItem? {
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

    private fun collectionIdOf(renderer: JsonObject): String? {
        playlistIdOf(renderer)?.let { return normalizeCollectionId(it) }
        val browse = browseIdOf(renderer) ?: return null
        if (browse.startsWith("UC")) return browse
        return normalizeCollectionId(browse)
    }

    private fun normalizeCollectionId(id: String): String =
        if (id.startsWith("VL") && id.length > 2) id.substring(2) else id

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

    private fun textOf(parent: JsonObject?, key: String): String {
        val element = parent?.get(key) as? JsonObject ?: return ""
        (element["simpleText"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        val runs = element["runs"] as? JsonArray ?: return ""
        return runs.mapNotNull { run ->
            ((run as? JsonObject)?.get("text") as? JsonPrimitive)?.contentOrNull
        }.joinToString("")
    }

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
                val radio = element["nextRadioContinuationData"] as? JsonObject
                (radio?.get("continuation") as? JsonPrimitive)?.contentOrNull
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

    private fun parseTracks(body: String, limit: Int): List<SearchTrack> {
        val renderers = mutableListOf<JsonObject>()
        collectSearchRenderers(parseSearchRoot(body), renderers, limit)
        return renderers.asSequence()
            .mapNotNull(::parseSearchTrack)
            .distinctBy { it.id }
            .take(limit)
            .toList()
    }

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

    private fun parseArtists(body: String, limit: Int): List<SearchArtist> {
        val renderers = mutableListOf<JsonObject>()
        collectSearchRenderers(parseSearchRoot(body), renderers, limit)
        return renderers.asSequence()
            .mapNotNull(::parseArtist)
            .distinctBy { it.browseId ?: it.name }
            .take(limit)
            .toList()
    }

    private fun parseSearchRoot(body: String): JsonElement = try {
        json.parseToJsonElement(body)
    } catch (error: Exception) {
        throw SearchException(
            "invalid_json",
            "La respuesta de YouTube Music no es JSON válido",
            error,
        )
    }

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
        val isAlbum = explicitAlbum ||
                playableCollectionId?.startsWith("OLAK") == true ||
                browseId?.startsWith("OLAK") == true ||
                (kind == "album" && !explicitPlaylist && playableCollectionId == null && browseId == null)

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
                if (out.isEmpty() && element["musicResponsiveListItemRenderer"] is JsonObject) {
                    out += element["musicResponsiveListItemRenderer"] as? JsonObject ?: return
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

    private fun collectSearchRenderers(
        element: JsonElement,
        out: MutableList<JsonObject>,
        limit: Int,
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val renderer = element["musicResponsiveListItemRenderer"]
                    ?: element["videoRenderer"]
                    ?: element["musicVideoRenderer"]
                    ?: element["compactVideoRenderer"]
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

    private fun parseSearchTrack(renderer: JsonObject): SearchTrack? {
        val id = videoIdOf(renderer) ?: return null
        val title = runsOf(renderer, 0).joinToString("").trim()
        if (title.isEmpty()) return null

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
        if (candidates.isEmpty()) renderer["thumbnail"]?.let { collect(it, 0) }
        return candidates.maxWithOrNull(
            compareBy<Candidate> { it.area }.thenBy { it.order }.thenBy { it.url.length },
        )?.url
    }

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

    private fun parseDuration(text: String): Long? {
        if (!DURATION.matches(text)) return null
        var seconds = 0L
        for (part in text.split(":")) {
            seconds = seconds * 60 + (part.toIntOrNull() ?: return null)
        }
        return seconds * 1_000L
    }

    private fun trimSearchCache() {
        if (searchCache.size <= MAX_SEARCH_CACHE) return
        searchCache.entries
            .sortedBy { it.value.storedAtMs }
            .take(searchCache.size - MAX_SEARCH_CACHE)
            .forEach { searchCache.remove(it.key) }
    }

    private fun trimCatalogCache() {
        if (catalogCache.size <= MAX_SEARCH_CACHE) return
        catalogCache.entries
            .sortedBy { it.value.storedAtMs }
            .take(catalogCache.size - MAX_SEARCH_CACHE)
            .forEach { catalogCache.remove(it.key) }
    }

    private fun trimCollectionCache() {
        if (collectionCache.size <= MAX_SEARCH_CACHE) return
        collectionCache.entries
            .sortedBy { it.value.storedAtMs }
            .take(collectionCache.size - MAX_SEARCH_CACHE)
            .forEach { collectionCache.remove(it.key) }
    }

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
        videoUnavailableCache.clear()
        inFlightAudioResolves.clear()
        inFlightVideoResolves.clear()
        searchCache.clear()
        catalogCache.clear()
        collectionCache.clear()
    }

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

    private data class ExtractionOutcome(
        val extracted: ExtractedStream? = null,
        val cachedFallback: Resolved? = null,
        val finalAudioUrl: String? = null,
        val finalVideoUrl: String? = null,
    )

    private data class ProbedExtraction(
        val stream: ExtractedStream,
        val finalAudioUrl: String,
        val finalVideoUrl: String?,
    )

    private suspend fun extractWithRetries(
        videoId: String,
        preferVideo: Boolean = false,
        maxVideoHeight: Int? = null,
        cachedAudioFallback: Resolved? = null,
        allowAudioFallback: Boolean = true,
        tokenRetried: Boolean = false,
    ): ExtractionOutcome {
        var lastError: Throwable? = null
        val startMs = System.currentTimeMillis()
        if (preferVideo) {
            ExtLog.i("YT video extract inicio id=$videoId maxHeight=$maxVideoHeight timeoutMs=$VIDEO_EXTRACT_TIMEOUT_MS")
            warmUpPoToken()
        }
        val qualities = if (preferVideo) {
            listOf(AudioQuality.AUTO)
        } else {
            listOf(AudioQuality.MP4)
        }
        val maxAttempts = if (preferVideo) 2 else MAX_ATTEMPTS
        val timeoutMs = if (preferVideo) VIDEO_EXTRACT_TIMEOUT_MS else AUDIO_EXTRACT_TIMEOUT_MS

        val candidate = withTimeoutOrNull(timeoutMs) {
            attemptExtract(
                videoId = videoId,
                preferVideo = preferVideo,
                maxVideoHeight = if (preferVideo) maxVideoHeight else null,
                qualities = qualities,
                maxAttempts = maxAttempts,
                onError = { error ->
                    lastError = error
                    ExtLog.w(
                        "YT ${if (preferVideo) "video" else "audio"} error id=$videoId: " +
                                "${error::class.simpleName}: ${error.message}",
                    )
                },
            )
        }

        if (candidate == null && lastError == null) {
            lastError = ResolveException(
                "extract_timeout",
                "La extracción de ${if (preferVideo) "vídeo" else "audio"} agotó ${timeoutMs} ms",
            )
        }

        if (candidate != null) {
            if (preferVideo) {
                val cookie = sessions.cookieHeader(SessionStore.YOUTUBE)
                val probeResult = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                    probe(candidate.stream, cookie = cookie, preferVideo = true)
                }
                if (probeResult != null && probeResult.first != null) {
                    ExtLog.i(
                        "YT video resuelto y verificado id=$videoId cliente=${candidate.stream.clientName} " +
                                "en ${System.currentTimeMillis() - startMs} ms",
                    )
                    return ExtractionOutcome(
                        extracted = candidate.stream,
                        finalAudioUrl = probeResult.first,
                        finalVideoUrl = probeResult.second,
                    )
                }
                lastError = if (probeResult != null) {
                    ResolveException(
                        "cdn_rejected",
                        "El CDN rechazó ${candidate.stream.clientName} (403/rango)",
                    )
                } else {
                    ResolveException(
                        "cdn_probe_timeout",
                        "La prueba del CDN agotó ${PROBE_TIMEOUT_MS} ms para ${candidate.stream.clientName}",
                    )
                }
            } else {
                return ExtractionOutcome(
                    extracted = candidate.stream,
                    finalAudioUrl = candidate.finalAudioUrl,
                    finalVideoUrl = candidate.finalVideoUrl,
                )
            }
        }

        // Un rechazo típico de token (403/bot/cdn_rejected con WEB_REMIX)
        // merece un único reintento con un PoToken fresco y cooldown.
        if (!tokenRetried && isTokenRejection(lastError)) {
            val visitor = innerTube.visitorData?.takeIf { it.isNotBlank() }
            if (visitor != null && poTokens.refreshIfAllowed(visitor)) {
                ExtLog.w(
                    "YT token rechazado para $videoId; reintentando extracción una vez",
                )
                return extractWithRetries(
                    videoId = videoId,
                    preferVideo = preferVideo,
                    maxVideoHeight = maxVideoHeight,
                    cachedAudioFallback = cachedAudioFallback,
                    allowAudioFallback = allowAudioFallback,
                    tokenRetried = true,
                )
            }
        }

        if (preferVideo) {
            val elapsedMs = System.currentTimeMillis() - startMs
            val errSummary = lastError?.let { "${it::class.simpleName}: ${it.message}" }
                ?: "timeout/sin candidato válido"
            ExtLog.w(
                "YT sin stream de vídeo válido para $videoId tras ${elapsedMs} ms " +
                        "($errSummary); haciendo fallback a audio",
            )
            if (cachedAudioFallback != null) {
                return ExtractionOutcome(cachedFallback = cachedAudioFallback)
            }
            if (!allowAudioFallback) {
                throw lastError ?: ResolveException("no_video", "El video no tiene stream visual")
            }
            return extractWithRetries(
                videoId,
                preferVideo = false,
                tokenRetried = tokenRetried,
            )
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

    private fun isTokenRejection(error: Throwable?): Boolean {
        if (error == null) return false
        val reason = (error as? ResolveException)?.reason.orEmpty()
        val details = buildString {
            append(error.message.orEmpty())
            var cause = error.cause
            var depth = 0
            while (cause != null && depth < 4) {
                append(' ')
                append(cause.message.orEmpty())
                cause = cause.cause
                depth++
            }
        }
        val haystack = "$reason $details".lowercase()
        if (haystack.contains("cdn_rejected") && haystack.contains("web_remix")) return true
        return haystack.contains("403") ||
                haystack.contains("forbidden") ||
                haystack.contains("sign_in") ||
                haystack.contains("login_required") ||
                haystack.contains("bot_detected") ||
                haystack.contains("botguard") ||
                haystack.contains("not a bot") ||
                haystack.contains("po_token") ||
                haystack.contains("potoken")
    }

    private suspend fun attemptExtract(
        videoId: String,
        preferVideo: Boolean,
        maxVideoHeight: Int?,
        qualities: List<AudioQuality>,
        maxAttempts: Int,
        onError: (Throwable) -> Unit,
    ): ProbedExtraction? {
        for (quality in qualities) {
            val excluded = mutableSetOf<String>()
            for (attempt in 0 until maxAttempts) {
                currentCoroutineContext().ensureActive()

                val stream = try {
                    extractor.extract(
                        videoId = videoId,
                        hints = ContentHints(
                            wantVideo = preferVideo,
                            maxVideoHeight = if (preferVideo) maxVideoHeight else null,
                        ).withStreamCapabilities(
                            allowHls = preferVideo,
                            allowSabr = false,
                            allowBoundedRange = true,
                        ),
                        excludedClients = excluded.toSet(),
                        audioQuality = quality,
                    )
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: StreamResolveException) {
                    onError(error)
                    if (preferVideo) {
                        ExtLog.w("YT video StreamResolveException (${error.reason}): ${error.message}")
                        error.diagnostics?.attempts?.forEach { diagAttempt ->
                            ExtLog.w(
                                "YT diag ${diagAttempt.clientName}/${diagAttempt.profileId}: ${diagAttempt.outcome}",
                            )
                        }
                    }
                    // Si la causa fue QuickJsException/cipher, no repetir la misma ronda en cada cliente
                    val msg = error.message.orEmpty()
                    if (msg.contains("QuickJsException", ignoreCase = true)) {
                        break
                    }
                    val failed = error.diagnostics?.attempts
                        ?.mapNotNull { it.profileId ?: it.clientName.takeIf(String::isNotBlank) }
                        ?.toSet()
                        .orEmpty()
                    if (failed.isEmpty() || !excluded.addAll(failed)) break
                    continue
                } catch (error: Exception) {
                    onError(error)
                    break
                }

                if (stream == null) {
                    onError(ResolveException("no_stream", "YouTube no devolvió ningún flujo"))
                    break
                }
                if (stream.sabrBootstrap != null || stream.audioUrl.isBlank()) {
                    onError(ResolveException("sabr_only", "El flujo no es directo"))
                    break
                }

                if (preferVideo) {
                    if (stream.videoUrl.isNullOrBlank()) {
                        onError(
                            ResolveException(
                                "no_video_url",
                                "${stream.clientName} no devolvió videoUrl",
                            ),
                        )
                        val profile = stream.profileId.ifBlank { stream.clientName }
                        if (!excluded.add(profile)) break
                        continue
                    }
                    return ProbedExtraction(stream, stream.audioUrl, stream.videoUrl)
                }

                val cookie = sessions.cookieHeader(SessionStore.YOUTUBE)
                val probeResult = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                    probe(stream, cookie = cookie, preferVideo = false)
                }
                val finalAudioUrl = probeResult?.first
                if (finalAudioUrl != null) {
                    return ProbedExtraction(stream, finalAudioUrl, null)
                }

                onError(
                    ResolveException(
                        "cdn_rejected",
                        "El CDN rechazó o agotó ${PROBE_TIMEOUT_MS} ms para ${stream.clientName}",
                    ),
                )
                val profile = stream.profileId.ifBlank { stream.clientName }
                if (!excluded.add(profile)) break
                ExtLog.w(
                    "YT ${stream.clientName} devolvió una URL rechazada; " +
                            "se prueba otro cliente (intento ${attempt + 1})",
                )
            }
        }
        return null
    }

    private suspend fun probe(
        stream: ExtractedStream,
        cookie: String?,
        preferVideo: Boolean = false,
    ): Pair<String?, String?> = coroutineScope {
        val videoUrl = stream.videoUrl?.takeIf { it.isNotBlank() }
        if (preferVideo && videoUrl == null) {
            ExtLog.w("YT ${stream.clientName} no devolvió videoUrl; se prueba otro cliente")
            return@coroutineScope null to null
        }
        val audioDeferred = async { probeUrl(stream.audioUrl, stream, cookie) }
        val videoDeferred = if (preferVideo && videoUrl != null && videoUrl != stream.audioUrl) {
            async { probeUrl(videoUrl, stream, cookie) }
        } else {
            null
        }
        val audioFinal = audioDeferred.await()
        val videoFinal = if (videoDeferred != null) {
            videoDeferred.await()
        } else {
            videoUrl
        }
        if (audioFinal == null || (videoDeferred != null && videoFinal == null)) {
            null to null
        } else {
            audioFinal to videoFinal
        }
    }

    private suspend fun probeUrl(
        targetUrl: String,
        stream: ExtractedStream,
        cookie: String?,
    ): String? {
        val started = System.currentTimeMillis()
        val end = 1L
        var currentUrl = targetUrl
        for (hop in 0..MAX_PROBE_REDIRECTS) {
            val isGoogleVideo = runCatching {
                java.net.URI(currentUrl).host?.lowercase()?.endsWith(".googlevideo.com") == true
            }.getOrDefault(false)
            val response = try {
                http.get(currentUrl) {
                    stream.headers.forEach { (key, value) ->
                        if (isGoogleVideo && (
                                    key.equals("Cookie", ignoreCase = true) ||
                                            key.equals("Authorization", ignoreCase = true) ||
                                            key.equals("Origin", ignoreCase = true) ||
                                            key.equals("Referer", ignoreCase = true)
                                    )
                        ) {
                            return@forEach
                        }
                        header(key, value)
                    }
                    header("Range", "bytes=0-$end")
                    header("Accept-Encoding", "identity")
                    if (!isGoogleVideo && !cookie.isNullOrBlank()) header("Cookie", cookie)
                }
            } catch (error: Exception) {
                ExtLog.w(
                    "YT la prueba del CDN falló tras ${System.currentTimeMillis() - started} ms: " +
                            error.message,
                )
                return null
            }
            val status = response.status.value
            if (status in 300..399) {
                val location = response.headers["Location"]
                response.bodyAsChannel().cancel()
                if (location.isNullOrBlank()) {
                    ExtLog.w(
                        "YT el CDN respondió $status sin Location al probar ${stream.clientName}",
                    )
                    return null
                }
                val nextUrl = runCatching {
                    java.net.URI(currentUrl).resolve(location).toString()
                }.getOrNull()
                if (nextUrl.isNullOrBlank() || nextUrl == currentUrl) {
                    ExtLog.w(
                        "YT el CDN respondió $status con redirección no resoluble al probar " +
                                "${stream.clientName}",
                    )
                    return null
                }
                ExtLog.w(
                    "YT el CDN redirigió $status al probar ${stream.clientName}; " +
                            "siguiendo redirección (${hop + 1}/$MAX_PROBE_REDIRECTS)",
                )
                currentUrl = nextUrl
                continue
            }
            if (status !in 200..299) {
                ExtLog.w("YT el CDN respondió $status al probar ${stream.clientName}")
                response.bodyAsChannel().cancel()
                return null
            }
            val totalBytes = response.headers["Content-Range"]
                ?.substringAfter('/')
                ?.trim()
                ?.toLongOrNull()
                ?: runCatching {
                    java.net.URI(currentUrl).rawQuery
                        ?.split('&')
                        ?.firstOrNull { it.startsWith("clen=") }
                        ?.substringAfter('=')
                        ?.toLongOrNull()
                }.getOrNull()
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(1)
            val read = try {
                channel.readAvailable(buffer, 0, 1)
            } finally {
                channel.cancel()
            }
            if (read <= 0) {
                ExtLog.i(
                    "YT prueba CDN ${stream.clientName}: $status, 0 byte(s) " +
                            "en ${System.currentTimeMillis() - started} ms",
                )
                return null
            }
            val isHls = currentUrl.contains("/hls_", ignoreCase = true) ||
                    currentUrl.contains("manifest/hls", ignoreCase = true) ||
                    currentUrl.contains(".m3u8", ignoreCase = true)
            val authBoundary = 1024L * 1024L // 1 MiB (limite real de 403 en googlevideo)
            val tailWindow = 512L * 1024L   // misma ventana que PolicyHttpDataSource
            val tailMinRead = 16 * 1024
            val tailStart = when {
                totalBytes != null && totalBytes > authBoundary + tailMinRead -> authBoundary
                totalBytes != null && totalBytes > 700_000L -> 655_360L
                else -> -1L
            }
            if (isGoogleVideo && !isHls && totalBytes != null && tailStart >= 0L) {
                val tailEnd = minOf(tailStart + tailWindow - 1L, totalBytes - 1L)
                val tailRange = "bytes=$tailStart-$tailEnd"
                val tailResponse = try {
                    http.get(currentUrl) {
                        stream.headers.forEach { (key, value) ->
                            if (key.equals("Cookie", ignoreCase = true) ||
                                key.equals("Authorization", ignoreCase = true) ||
                                key.equals("Origin", ignoreCase = true) ||
                                key.equals("Referer", ignoreCase = true)
                            ) {
                                return@forEach
                            }
                            header(key, value)
                        }
                        header("Range", tailRange)
                        header("Accept-Encoding", "identity")
                    }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    ExtLog.w(
                        "YT prueba CDN $tailRange fallo por red (${stream.clientName}): ${error.message}",
                    )
                    return null
                }
                val tailStatus = tailResponse.status.value
                val tailType = tailResponse.headers["Content-Type"]?.lowercase()
                val tailChannel = tailResponse.bodyAsChannel()
                if (tailStatus !in 200..299) {
                    tailChannel.cancel()
                    ExtLog.w(
                        "YT prueba CDN ${stream.clientName} rechazo $tailRange ($tailStatus); se descarta URL",
                    )
                    return null
                }
                if (tailType != null &&
                    !tailType.startsWith("audio/") &&
                    !tailType.startsWith("video/") &&
                    !tailType.startsWith("application/octet-stream")
                ) {
                    tailChannel.cancel()
                    ExtLog.w(
                        "YT prueba CDN ${stream.clientName} devolvio Content-Type inesperado ($tailType) en $tailRange; se descarta URL",
                    )
                    return null
                }
                val tailBuf = ByteArray(tailMinRead)
                var tailRead = 0
                try {
                    while (tailRead < tailMinRead) {
                        val n = tailChannel.readAvailable(tailBuf, tailRead, tailMinRead - tailRead)
                        if (n <= 0) break
                        tailRead += n
                    }
                } finally {
                    tailChannel.cancel()
                }
                if (tailRead <= 0) {
                    ExtLog.w(
                        "YT prueba CDN ${stream.clientName} devolvio 0 bytes en $tailRange; se descarta URL",
                    )
                    return null
                }
            }
            ExtLog.i(
                "YT prueba CDN ${stream.clientName}: $status, $read byte(s) " +
                        "en ${System.currentTimeMillis() - started} ms",
            )
            return currentUrl
        }
        ExtLog.w(
            "YT el CDN superó $MAX_PROBE_REDIRECTS redirecciones al probar ${stream.clientName}",
        )
        return null
    }

    fun close() {
        bgScope.cancel()
        runCatching { http.close() }
        clearSessionCaches()
    }

    private companion object {
        const val MUSIC_ORIGIN = "https://music.youtube.com"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Mobile Safari/537.36"
        const val ANONYMOUS_SESSION = "anon"
        val VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")
        val DURATION = Regex("^\\d{1,2}(:\\d{2}){1,2}$")
        val PLAY_COUNT = Regex(
            "^[\\d.,]+\\s*[KMB]?\\s*(de\\s+)?(plays|reproducciones|views|vistas|oyentes|visualizaciones)\\b.*$",
            RegexOption.IGNORE_CASE,
        )
        val TYPE_LABELS = setOf(
            "song", "video", "album", "artist", "playlist", "single", "episode",
            "cancion", "canciones", "artista", "lista de reproduccion",
            "musique", "chanson", "lied",
        )
        const val MAX_ATTEMPTS = 2
        const val AUDIO_EXTRACT_TIMEOUT_MS = 18_000L
        const val CACHE_MS = 10 * 60 * 1_000L
        const val VIDEO_UNAVAILABLE_CACHE_MS = 2 * 60 * 1_000L
        const val VIDEO_EXTRACT_TIMEOUT_MS = 30_000L
        const val PROBE_TIMEOUT_MS = 5_000L
        const val MAX_PROBE_REDIRECTS = 3
        const val SEARCH_CACHE_MS = 5 * 60 * 1_000L
        const val ALBUM_FILTER = "EgWKAQIYAWoMEA4QChADEAQQCRAF"
        const val PLAYLIST_FILTER = "EgWKAQIoAWoMEA4QChADEAQQCRAF"
        const val ARTIST_FILTER = "EgWKAQIgAWoMEA4QChADEAQQCRAF"
        const val MAX_SEARCH_CACHE = 24
        const val MAX_HOME_SHELVES = 24
        const val MAX_HOME_ITEMS = 30
        const val MAX_LIBRARY_PAGES = 5
        const val HOME_NEW_RELEASES = "FEmusic_new_releases"
        const val HOME_CHARTS = "FEmusic_charts"
        const val HOME_EXPLORE = "FEmusic_explore"
        const val MAX_SUGGESTIONS = 10
        const val MAX_SEARCH_BYTES = 4 * 1024 * 1024
        const val RADIO_PARAMS = "wAEB8gECeAE%3D"
    }
}