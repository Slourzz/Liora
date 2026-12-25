package com.liora.android.data.apple

import android.net.Uri
import android.util.Log
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.json.JSONArray
import org.json.JSONObject

class AppleMusicAuthExpiredException(
    message: String = "La sesión de Apple Music ha caducado. Vuelve a conectar tu cuenta.",
) : Exception(message)

/** Resumen de una lista de Apple Music (playlist o álbum público). */
data class AppleMusicPlaylistSummary(
    val id: String,
    val title: String,
    val owner: String,
    val trackCount: Int,
    val artworkUrl: String?,
    val kind: String = "playlist",
    val canEdit: Boolean = true,
)

/** Una pista leída de una lista de Apple Music. */
data class AppleMusicPlaylistTrack(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val trackNumber: Int? = null,
)

/** Lista pública o privada de Apple Music con sus pistas. */
data class AppleMusicPlaylistDetail(
    val id: String,
    val kind: String,
    val sourceUrl: String,
    val title: String,
    val owner: String,
    val description: String,
    val artworkUrl: String?,
    val declaredTrackCount: Int?,
    val tracks: List<AppleMusicPlaylistTrack>,
) {
    fun toSummary(): AppleMusicPlaylistSummary = AppleMusicPlaylistSummary(
        id = id,
        title = title,
        owner = owner,
        trackCount = declaredTrackCount ?: tracks.size,
        artworkUrl = artworkUrl,
        kind = kind,
    )
}

private data class ApiResponse(
    val code: Int,
    val body: String,
)

/**
 * Lee playlists y álbumes de Apple Music (tanto públicos por enlace como privados de cuenta).
 */
class AppleMusicPlaylistRepository(
    private val getPublicHtml: suspend (String) -> String?,
    private val developerTokenProvider: () -> String? = { null },
    private val userTokenProvider: () -> String? = { null },
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile
    private var cachedStorefront: String? = null

    private fun requireAuthHeaders(
        developerTokenOverride: String? = null,
        userTokenOverride: String? = null,
    ): Map<String, String> {
        val devToken = (developerTokenOverride ?: developerTokenProvider())
            ?.trim()
            ?.trim('"')
            ?.removePrefix("Bearer ")
            ?.trim()
            .orEmpty()
        val rawUser = (userTokenOverride ?: userTokenProvider())
            ?.trim()
            ?.trim('"')
            .orEmpty()
        val userToken = if (rawUser.contains('%')) Uri.decode(rawUser) else rawUser

        Log.d(
            "AppleMusicRepo",
            "tokens devLen=${devToken.length} userLen=${userToken.length} " +
                    "override=${developerTokenOverride != null || userTokenOverride != null} " +
                    "userWasEncoded=${rawUser.contains('%')}",
        )

        if (devToken.isBlank() || userToken.isBlank()) {
            val missing = when {
                devToken.isBlank() && userToken.isBlank() -> "developerToken y userToken"
                devToken.isBlank() -> "developerToken"
                else -> "userToken"
            }
            throw AppleMusicAuthExpiredException(
                "No hay una sesión activa de Apple Music (falta: $missing).",
            )
        }
        return mapOf(
            "Authorization" to "Bearer $devToken",
            "Media-User-Token" to userToken,
            "Origin" to APPLE_MUSIC_ORIGIN,
            "Referer" to "$APPLE_MUSIC_ORIGIN/",
            "Accept" to "application/json",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
        )
    }

    suspend fun validateSession(
        developerToken: String? = null,
        userToken: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val headers = requireAuthHeaders(
                developerTokenOverride = developerToken,
                userTokenOverride = userToken,
            )
            val response = getWithRetry("$AMP_API_BASE/v1/me/storefront", headers)
            Log.d("AppleMusicRepo", "storefront code=${response.code} body=${response.body.take(250)}")
            when (response.code) {
                in 200..299 -> {
                    val data = JSONObject(response.body).optJSONArray("data")
                    val storefront = data?.optJSONObject(0)?.optString("id").orEmpty()
                    val resolved = storefront.ifBlank { "us" }
                    cachedStorefront = resolved
                    Result.success(resolved)
                }
                401 -> Result.failure(AppleMusicAuthExpiredException())
                403 -> Result.failure(
                    IllegalStateException("Apple Music rechazó el acceso a tu cuenta (403). Prueba volver a iniciar sesión."),
                )
                else -> Result.failure(
                    IllegalStateException("No se pudo validar tu cuenta de Apple Music (HTTP ${response.code})."),
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    /** Una playlist o álbum público a partir de un enlace de Apple Music. */
    suspend fun playlist(link: String): Result<AppleMusicPlaylistDetail> =
        withContext(Dispatchers.IO) {
            val parsed = parseLink(link)
                ?: return@withContext Result.failure(
                    IllegalStateException("El enlace no parece ser una playlist o un álbum de Apple Music."),
                )

            if (parsed.appleId.startsWith("p.", ignoreCase = true)) {
                return@withContext accountPlaylist(parsed.appleId)
            }

            runCatching {
                val html = getPublicHtml(parsed.url)
                    ?: error("No se pudo abrir la página de Apple Music.")
                parsePage(html, parsed.url, parsed.kind, parsed.appleId)
            }
        }

    /** Carga las playlists de la biblioteca privada del usuario si la sesión está conectada. */
    suspend fun libraryPlaylists(): Result<List<AppleMusicPlaylistSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val headers = requireAuthHeaders()
                val results = mutableListOf<AppleMusicPlaylistSummary>()
                var nextUrl: String? = "$AMP_API_BASE/v1/me/library/playlists?limit=$PAGE_LIMIT"
                var pages = 0

                while (nextUrl != null && pages < MAX_PAGES) {
                    pages++
                    val response = getWithRetry(nextUrl, headers)
                    Log.d("AppleMusicRepo", "playlists p$pages code=${response.code} body=${response.body.take(400)}")
                    when (response.code) {
                        in 200..299 -> {
                            val json = JSONObject(response.body)
                            val data = json.optJSONArray("data") ?: JSONArray()
                            val before = results.size
                            for (i in 0 until data.length()) {
                                val item = data.optJSONObject(i) ?: continue
                                parseLibraryPlaylistSummary(item)?.let(results::add)
                            }
                            Log.d(
                                "AppleMusicRepo",
                                "playlists p$pages rawCount=${data.length()} parsed=${results.size - before} hasNext=${json.optString("next").isNotBlank()}",
                            )
                            nextUrl = resolveNextUrl(json.optString("next"))
                        }
                        401 -> return@withContext Result.failure(AppleMusicAuthExpiredException())
                        404 -> return@withContext Result.failure(
                            IllegalStateException("Apple Music devolvió 404 al pedir tus playlists: ${response.body.take(180)}"),
                        )
                        403 -> return@withContext Result.failure(AppleMusicAuthExpiredException())
                        else -> return@withContext Result.failure(
                            IllegalStateException("Apple Music respondió con error HTTP ${response.code}."),
                        )
                    }
                }
                results
            }
        }

    /** Lee las canciones de una playlist de la cuenta. */
    suspend fun libraryPlaylistTracks(id: String): Result<List<AppleMusicPlaylistTrack>> =
        withContext(Dispatchers.IO) {
            try {
                val headers = requireAuthHeaders()
                val encodedId = Uri.encode(id.trim())
                fetchTracksPaged(
                    startUrl = "$AMP_API_BASE/v1/me/library/playlists/$encodedId/tracks?limit=$PAGE_LIMIT",
                    headers = headers,
                    tag = "libTracks",
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                Result.failure(e)
            }
        }

    /** Obtiene metadatos y canciones de una playlist de la cuenta (con fallback por include=tracks y globalId). */
    suspend fun accountPlaylist(
        id: String,
        summary: AppleMusicPlaylistSummary? = null,
    ): Result<AppleMusicPlaylistDetail> = withContext(Dispatchers.IO) {
        try {
            val cleanId = id.trim()
            val headers = requireAuthHeaders()
            val encodedId = Uri.encode(cleanId)

            var title = summary?.title.orEmpty()
            var owner = summary?.owner.orEmpty()
            var description = ""
            var artworkUrl = summary?.artworkUrl
            var globalId: String? = null
            var inlineTracks = emptyList<AppleMusicPlaylistTrack>()
            var inlineNextUrl: String? = null

            val metaResponse = getWithRetry(
                "$AMP_API_BASE/v1/me/library/playlists/$encodedId?include=tracks",
                headers,
            )
            Log.d(
                "AppleMusicRepo",
                "meta id=$cleanId code=${metaResponse.code} body=${metaResponse.body.take(400)}",
            )

            when (metaResponse.code) {
                in 200..299 -> {
                    val item = JSONObject(metaResponse.body)
                        .optJSONArray("data")
                        ?.optJSONObject(0)
                    val attrs = item?.optJSONObject("attributes")
                    if (attrs != null) {
                        title = attrs.optString("name").ifBlank { title }
                        owner = attrs.optString("curatorName").ifBlank {
                            attrs.optString("authorName").ifBlank { owner }
                        }
                        val descObj = attrs.optJSONObject("description")
                        description = descObj?.optString("standard")?.ifBlank {
                            attrs.optString("description")
                        }.orEmpty()
                        artworkUrl = formatAppleArtworkUrl(
                            attrs.optJSONObject("artwork")?.optString("url"),
                        ) ?: artworkUrl
                        globalId = attrs.optJSONObject("playParams")
                            ?.optString("globalId")
                            ?.trim()
                            ?.takeIf { it.isNotBlank() && it != "null" }
                    }

                    val relTracks = item?.optJSONObject("relationships")?.optJSONObject("tracks")
                    val relData = relTracks?.optJSONArray("data")
                    if (relData != null && relData.length() > 0) {
                        inlineTracks = buildList(relData.length()) {
                            for (i in 0 until relData.length()) {
                                relData.optJSONObject(i)
                                    ?.let { parseLibraryTrack(it, position = size + 1) }
                                    ?.let(this::add)
                            }
                        }
                        inlineNextUrl = resolveNextUrl(relTracks.optString("next"))
                    }
                }
                401 -> return@withContext Result.failure(AppleMusicAuthExpiredException())
                404 -> if (summary == null && globalId == null) {
                    return@withContext Result.failure(
                        IllegalStateException("Esta playlist ya no está disponible en tu cuenta (404)."),
                    )
                }
            }

            // 1) Ruta principal de biblioteca
            val primaryResult = fetchTracksPaged(
                startUrl = "$AMP_API_BASE/v1/me/library/playlists/$encodedId/tracks?limit=$PAGE_LIMIT",
                headers = headers,
                tag = "libTracks",
            )
            if (primaryResult.exceptionOrNull() is AppleMusicAuthExpiredException) {
                return@withContext Result.failure(primaryResult.exceptionOrNull()!!)
            }
            var tracks = primaryResult.getOrNull().orEmpty()

            // 2) Fallback: pistas que ya venían en ?include=tracks
            if (tracks.isEmpty() && inlineTracks.isNotEmpty()) {
                val combined = inlineTracks.toMutableList()
                if (inlineNextUrl != null) {
                    fetchTracksPaged(
                        startUrl = inlineNextUrl,
                        headers = headers,
                        tag = "relTracksNext",
                        startPosition = combined.size + 1,
                    )
                        .getOrNull()
                        ?.let(combined::addAll)
                }
                tracks = combined
            }

            // 3) Fallback: playlist del catálogo seguida (pl.xxx)
            if (tracks.isEmpty() && globalId != null) {
                val storefront = cachedStorefront ?: validateSession().getOrDefault("us")
                val catalogResult = fetchTracksPaged(
                    startUrl = "$AMP_API_BASE/v1/catalog/$storefront/playlists/${Uri.encode(globalId)}/tracks?limit=$PAGE_LIMIT",
                    headers = headers,
                    tag = "catalogTracks",
                )
                if (catalogResult.exceptionOrNull() is AppleMusicAuthExpiredException) {
                    return@withContext Result.failure(catalogResult.exceptionOrNull()!!)
                }
                tracks = catalogResult.getOrNull().orEmpty()
            }

            Log.d(
                "AppleMusicRepo",
                "accountPlaylist id=$cleanId globalId=$globalId tracks=${tracks.size} inline=${inlineTracks.size}",
            )
            Log.d(
                "AppleMusicRepo",
                "orden repo: ${tracks.take(8).mapIndexed { idx, t -> "${idx + 1}:${t.title}(tn=${t.trackNumber})" }}",
            )

            if (tracks.isEmpty() && primaryResult.isFailure) {
                return@withContext Result.failure(primaryResult.exceptionOrNull()!!)
            }

            Result.success(
                AppleMusicPlaylistDetail(
                    id = cleanId,
                    kind = "playlist",
                    sourceUrl = "$APPLE_MUSIC_ORIGIN/library/playlist/$encodedId",
                    title = title.ifBlank { "Playlist de Apple Music" },
                    owner = owner,
                    description = description,
                    artworkUrl = artworkUrl ?: tracks.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                    declaredTrackCount = tracks.size,
                    tracks = tracks,
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private suspend fun fetchTracksPaged(
        startUrl: String,
        headers: Map<String, String>,
        tag: String,
        startPosition: Int = 1,
    ): Result<List<AppleMusicPlaylistTrack>> {
        val tracks = mutableListOf<AppleMusicPlaylistTrack>()
        val visited = mutableSetOf<String>()
        var nextUrl: String? = startUrl
        var pages = 0

        while (nextUrl != null && pages < MAX_PAGES && visited.add(nextUrl)) {
            pages++
            val response = getWithRetry(nextUrl, headers)
            Log.d(
                "AppleMusicRepo",
                "$tag p$pages code=${response.code} body=${response.body.take(400)}",
            )
            when (response.code) {
                in 200..299 -> {
                    val json = JSONObject(response.body)
                    val data = json.optJSONArray("data") ?: JSONArray()
                    val before = tracks.size
                    for (i in 0 until data.length()) {
                        val item = data.optJSONObject(i) ?: continue
                        parseLibraryTrack(
                            item = item,
                            position = startPosition + tracks.size,
                        )?.let(tracks::add)
                    }
                    val parsed = tracks.size - before
                    Log.d(
                        "AppleMusicRepo",
                        "$tag p$pages rawCount=${data.length()} parsed=$parsed hasNext=${json.optString("next").isNotBlank()}",
                    )
                    if (data.length() > 0 && parsed == 0) {
                        Log.d("AppleMusicRepo", "$tag sample=${data.optJSONObject(0)?.toString()?.take(350)}")
                    }
                    nextUrl = resolveNextUrl(json.optString("next"))
                }
                401 -> return Result.failure(AppleMusicAuthExpiredException())
                403 -> return Result.failure(
                    IllegalStateException("Apple Music rechazó leer las canciones (403)."),
                )
                404 -> return Result.failure(
                    IllegalStateException("No se encontraron canciones en /tracks (404): ${response.body.take(180)}"),
                )
                else -> return Result.failure(
                    IllegalStateException("Error al leer canciones de Apple Music (HTTP ${response.code})."),
                )
            }
        }
        return Result.success(tracks)
    }

    private suspend fun getWithRetry(
        url: String,
        headers: Map<String, String>,
        maxRetries: Int = 2,
    ): ApiResponse = withContext(Dispatchers.IO) {
        var attempt = 0
        var lastException: Exception? = null
        while (attempt <= maxRetries) {
            attempt++
            try {
                val connection = (URI.create(url).toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12_000
                    readTimeout = 15_000
                    headers.forEach { (key, value) -> setRequestProperty(key, value) }
                }
                try {
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (code == 429 || code in 500..599) {
                        if (attempt <= maxRetries) {
                            kotlinx.coroutines.delay(1_000L * attempt)
                            continue
                        }
                    }
                    return@withContext ApiResponse(code, body)
                } finally {
                    connection.disconnect()
                }
            } catch (e: Exception) {
                lastException = e
                if (attempt <= maxRetries) {
                    kotlinx.coroutines.delay(1_000L * attempt)
                }
            }
        }
        throw lastException ?: IllegalStateException("Error al conectar con Apple Music.")
    }

    private fun parseLibraryPlaylistSummary(item: JSONObject): AppleMusicPlaylistSummary? {
        val id = item.optString("id").trim()
        if (id.isBlank()) return null
        val attributes = item.optJSONObject("attributes") ?: return null
        val title = attributes.optString("name").ifBlank { "Playlist sin nombre" }
        val artworkObj = attributes.optJSONObject("artwork")
        val artworkUrl = formatAppleArtworkUrl(artworkObj?.optString("url"))
        val owner = attributes.optString("curatorName").ifBlank {
            attributes.optString("authorName").ifBlank { "Apple Music" }
        }
        val trackCount = attributes.optInt("trackCount", 0)
        val canEdit = attributes.optBoolean("canEdit", true) && attributes.optBoolean("isEditable", true)

        return AppleMusicPlaylistSummary(
            id = id,
            title = title,
            owner = owner,
            trackCount = trackCount,
            artworkUrl = artworkUrl,
            kind = "playlist",
            canEdit = canEdit,
        )
    }

    private fun parseLibraryTrack(
        item: JSONObject,
        position: Int? = null,
    ): AppleMusicPlaylistTrack? {
        val attributes = item.optJSONObject("attributes") ?: return null
        val title = attributes.optString("name").trim()
        if (title.isBlank()) return null
        val artist = attributes.optString("artistName").ifBlank { "Artista desconocido" }
        val album = attributes.optString("albumName").orEmpty()
        val durationMs = attributes.optLong("durationInMillis", 0L)
        val artworkObj = attributes.optJSONObject("artwork")
        val artworkUrl = formatAppleArtworkUrl(artworkObj?.optString("url"))
        val trackNumber = position
            ?: attributes.optInt("trackNumber").takeIf { attributes.has("trackNumber") && it > 0 }

        return AppleMusicPlaylistTrack(
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            trackNumber = trackNumber,
        )
    }

    private fun formatAppleArtworkUrl(urlTemplate: String?): String? {
        if (urlTemplate.isNullOrBlank()) return null
        return artworkUrl(urlTemplate)
    }

    private fun resolveNextUrl(nextPath: String?): String? {
        val trimmed = nextPath?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://amp-api.music.apple.com$trimmed"
        }
    }

    private fun parsePage(
        html: String,
        sourceUrl: String,
        kind: String,
        appleId: String,
    ): AppleMusicPlaylistDetail {
        val raw = SerializedData.find(html)?.groupValues?.getOrNull(1)
            ?: error("Apple Music no devolvió los datos de la lista.")
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: error("Apple Music devolvió datos ilegibles.")

        val page = pageData(root)
            ?: error("La lista de Apple Music es privada o no existe.")
        val sections = (page["sections"] as? JsonArray)
            .orEmpty()
            .mapNotNull { it as? JsonObject }

        val header = sections
            .firstOrNull { it.string("itemKind") == "containerDetailHeaderLockup" }
            ?.let { (it["items"] as? JsonArray)?.firstOrNull() as? JsonObject }

        val title = header?.string("title")?.ifBlank { null }
            ?: if (kind == "album") "Álbum de Apple Music" else "Playlist de Apple Music"
        val owner = (header?.get("subtitleLinks") as? JsonArray)
            ?.firstOrNull()
            ?.let { it as? JsonObject }
            ?.string("title")
            .orEmpty()
        val declaredCount = header?.long("trackCount")?.toInt()?.takeIf { it > 0 }
        val coverTemplate = header?.get("artwork")?.let { artworkTemplate(it) }
        val cover = coverTemplate?.let(::artworkUrl)

        val tracks = buildList {
            sections
                .filter { it.string("itemKind") == "trackLockup" }
                .flatMap { section -> (section["items"] as? JsonArray).orEmpty() }
                .forEach { element ->
                    val track = element as? JsonObject ?: return@forEach
                    val trackTitle = track.string("title") ?: return@forEach
                    val subtitleArtists = (track["subtitleLinks"] as? JsonArray).orEmpty()
                        .mapNotNull { (it as? JsonObject)?.string("title") }
                        .joinToString(", ")
                    val artist = track.string("artistName")
                        ?: subtitleArtists.ifBlank { owner }
                    val album = if (kind == "album") {
                        title
                    } else {
                        (track["tertiaryLinks"] as? JsonArray)
                            ?.firstOrNull()
                            ?.let { (it as? JsonObject)?.string("title") }
                            .orEmpty()
                    }
                    val trackNum = if (kind == "album") {
                        track.long("trackNumber")?.toInt()?.takeIf { it > 0 } ?: (size + 1)
                    } else {
                        size + 1
                    }
                    add(
                        AppleMusicPlaylistTrack(
                            title = trackTitle,
                            artist = artist,
                            album = album,
                            durationMs = track.long("duration") ?: 0L,
                            artworkUrl = cover,
                            trackNumber = trackNum,
                        ),
                    )
                }
        }

        if (tracks.isEmpty()) {
            error("La lista de Apple Music no tiene canciones legibles.")
        }
        Log.d(TAG, "Lista Apple Music leída: kind=$kind id=$appleId tracks=${tracks.size} declaradas=$declaredCount")

        return AppleMusicPlaylistDetail(
            id = appleId,
            kind = kind,
            sourceUrl = sourceUrl,
            title = title,
            owner = owner,
            description = "",
            artworkUrl = cover,
            declaredTrackCount = declaredCount,
            tracks = tracks,
        )
    }

    private fun pageData(root: JsonElement): JsonObject? {
        val first = when (root) {
            is JsonArray -> root.firstOrNull() as? JsonObject
            is JsonObject -> (root["data"] as? JsonArray)?.firstOrNull() as? JsonObject
            else -> null
        }
        return first?.get("data") as? JsonObject
    }

    private fun artworkTemplate(artwork: JsonElement): String? {
        val obj = artwork as? JsonObject ?: return null
        val dictionary = obj["dictionary"] as? JsonObject
        return dictionary?.string("url") ?: obj.string("url")
    }

    private fun artworkUrl(template: String): String = template
        .replace("{w}", "600")
        .replace("{h}", "600")
        .replace("{c}", "bb")
        .replace("{f}", "jpg")

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

    private data class ParsedLink(
        val url: String,
        val kind: String,
        val appleId: String,
    )

    private fun parseLink(link: String): ParsedLink? {
        val clean = link.trim()
        if (clean.isEmpty()) return null
        val match = LinkRegex.find(clean) ?: return null
        val kind = match.groupValues[1].lowercase()
        val appleId = match.groupValues[2]
        val url = if (clean.startsWith("http://") || clean.startsWith("https://")) {
            clean.substringBefore('#')
        } else {
            "https://$clean".substringBefore('#')
        }
        return ParsedLink(url = url, kind = kind, appleId = appleId)
    }

    companion object {
        private const val TAG = "LioraApple"
        private const val APPLE_MUSIC_ORIGIN = "https://music.apple.com"
        private const val AMP_API_BASE = "https://amp-api.music.apple.com"
        private const val PAGE_LIMIT = 100
        private const val MAX_PAGES = 10

        /**
         * Enlace web de Apple Music. El país es opcional para aceptar enlaces
         * recortados; la ruta debe ser de playlist o de álbum.
         */
        private val LinkRegex = Regex(
            """music\.apple\.com/(?:[a-z]{2}/)?(playlist|album|library/playlist)/(?:[^/?#]+/)?(pl\.[A-Za-z0-9-]+|p\.[A-Za-z0-9-]+|\d+)""",
            RegexOption.IGNORE_CASE,
        )

        private val SerializedData = Regex(
            """<script[^>]*id=["']serialized-server-data["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )

        /** `true` si el texto parece un enlace web de playlist o álbum de Apple Music. */
        fun isPlaylistLink(link: String): Boolean = LinkRegex.containsMatchIn(link.trim())

        /** `true` si el título corresponde a las canciones favoritas de la cuenta de Apple Music. */
        fun isFavoriteSongsTitle(title: String): Boolean {
            val t = title.trim().lowercase()
            return t == "favorite songs" || t == "canciones favoritas" || t == "canciones que te gustan" || t == "favoritos"
        }
    }
}