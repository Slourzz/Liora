package com.liora.android.data.spotify

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonNull

data class SpotifyPlaylistSummary(
    val id: String,
    val title: String,
    val owner: String,
    val trackCount: Int,
    val artworkUrl: String?,
)

data class SpotifyPlaylistTrack(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String?,
)

data class SpotifyPlaylistDetail(
    val id: String,
    val title: String,
    val owner: String,
    val description: String,
    val artworkUrl: String?,
    val tracks: List<SpotifyPlaylistTrack>,
)

class SpotifyPlaylistRepository(
    private val getJson: suspend (String) -> String?,
    private val postPathfinder: (suspend (operationName: String, variables: JsonObject, fallbackHash: String) -> String?)? = null,
    private val getPublicHtml: (suspend (String) -> String?)? = null,
    private val getWebLibraryJson: (suspend () -> String?)? = null,
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Las playlists de la cuenta conectada mediante Pathfinder (libraryV3). */
    suspend fun playlists(): Result<List<SpotifyPlaylistSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            val fetcher = postPathfinder
                ?: error("Pathfinder no está conectado en ExtensionsService.")
            fetchPlaylistsViaPathfinder(fetcher)
        }
    }

    /** Una playlist concreta a partir de su id, `liked` o de un enlace de Spotify. */
    suspend fun playlist(idOrLink: String): Result<SpotifyPlaylistDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (idOrLink == "liked") {
                    return@runCatching fetchLikedSongs()
                }
                val id = parsePlaylistId(idOrLink)
                    ?: error("El enlace no parece una playlist de Spotify.")

                // 1. Pathfinder fetchPlaylist (funciona con sesión y listas privadas)
                if (postPathfinder != null) {
                    val pfDetail = runCatching { fetchPlaylistViaPathfinder(id) }
                        .onFailure { Log.w(TAG, "fetchPlaylist Pathfinder falló: ${it.message}") }
                        .getOrNull()
                    if (pfDetail != null && pfDetail.tracks.isNotEmpty()) {
                        return@runCatching pfDetail
                    }
                }

                // 2. Fallback público vía Embed (sin necesidad de sesión)
                if (getPublicHtml != null) {
                    val embedDetail = runCatching { fetchPlaylistViaEmbed(id) }
                        .onFailure { Log.w(TAG, "fetchPlaylist Embed falló: ${it.message}") }
                        .getOrNull()
                    if (embedDetail != null && embedDetail.tracks.isNotEmpty()) {
                        return@runCatching embedDetail
                    }
                }

                error("No se pudo leer la playlist. Verifica que sea pública o inicia sesión.")
            }
        }

    private suspend fun fetchPlaylistsViaPathfinder(
        fetcher: suspend (operationName: String, variables: JsonObject, fallbackHash: String) -> String?,
    ): List<SpotifyPlaylistSummary> {
        val variables = buildJsonObject {
            put("filters", JsonArray(listOf(JsonPrimitive("Playlists"))))
            put("order", JsonNull)
            put("textFilter", JsonNull)
            put(
                "features",
                JsonArray(
                    listOf(
                        JsonPrimitive("LIKED_SONGS"),
                        JsonPrimitive("YOUR_EPISODES_V2"),
                    ),
                ),
            )
            put("limit", JsonPrimitive(100))
            put("offset", JsonPrimitive(0))
            put("flatten", JsonPrimitive(true))
            put("folderUri", JsonNull)
            put("includeFoldersWhenFlattening", JsonPrimitive(true))
        }

        val raw = fetcher("libraryV3", variables, LibraryV3Hash)
            ?: error("Spotify no respondió a libraryV3. Vuelve a iniciar sesión.")

        val root = json.parseToJsonElement(raw).jsonObject
        val errors = (root["errors"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.string("message") }
            .orEmpty()
        if (errors.isNotEmpty()) {
            Log.e(TAG, "libraryV3 GraphQL errors: $errors")
        }

        val items = root["data"]?.jsonObject
            ?.get("me")?.jsonObject
            ?.get("libraryV3")?.jsonObject
            ?.get("items")?.jsonArray
            ?: error(
                if (errors.isNotEmpty()) "Spotify rechazó libraryV3: ${errors.first()}"
                else "JSON inesperado: ${raw.take(400)}",
            )

        val list = mutableListOf<SpotifyPlaylistSummary>()
        for (entry in items) {
            val itemObj = entry.jsonObject["item"]?.jsonObject ?: continue
            val uri = itemObj.string("_uri") ?: continue
            val data = itemObj["data"]?.jsonObject ?: continue
            val typeName = data.string("__typename")

            if (uri.contains(":collection") || typeName == "PseudoPlaylist") {
                val count = data["count"]?.jsonPrimitiveInt() ?: 0
                list.add(
                    SpotifyPlaylistSummary(
                        id = "liked",
                        title = "Liked Songs",
                        owner = "Spotify",
                        trackCount = count,
                        artworkUrl = null,
                    ),
                )
            } else if (uri.startsWith("spotify:playlist:")) {
                val id = uri.substringAfter("spotify:playlist:")
                val name = data.string("name") ?: continue
                val owner = data["ownerV2"]?.jsonObject
                    ?.get("data")?.jsonObject
                    ?.string("name")
                    .orEmpty()
                val cover = data["images"]?.jsonObject
                    ?.get("items")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("sources")?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.string("url")

                list.add(
                    SpotifyPlaylistSummary(
                        id = id,
                        title = name,
                        owner = owner,
                        trackCount = 0,
                        artworkUrl = cover,
                    ),
                )
            }
        }
        Log.d(TAG, "libraryV3 parseadas: ${list.size} playlists")
        return list.distinctBy { it.id }
    }

    private suspend fun fetchPlaylistViaPathfinder(id: String): SpotifyPlaylistDetail? {
        val variables = buildJsonObject {
            put("uri", JsonPrimitive("spotify:playlist:$id"))
            put("offset", JsonPrimitive(0))
            put("limit", JsonPrimitive(100))
            put("enableWatchFeedEntrypoint", JsonPrimitive(false))
        }
        val raw = postPathfinder?.invoke("fetchPlaylist", variables, FetchPlaylistHash) ?: return null
        Log.d(TAG, "fetchPlaylist($id) raw (${raw.length} chars): ${raw.take(300)}")
        val playlistV2 = json.parseToJsonElement(raw).jsonObject["data"]?.jsonObject
            ?.get("playlistV2")?.jsonObject ?: return null

        val title = playlistV2.string("name") ?: "Playlist de Spotify"
        val description = playlistV2.string("description").orEmpty()
        val owner = playlistV2["ownerV2"]?.jsonObject?.get("data")?.jsonObject?.string("name").orEmpty()
        val cover = playlistV2["images"]?.jsonObject?.get("items")?.jsonArray
            ?.firstOrNull()?.jsonObject?.get("sources")?.jsonArray
            ?.firstOrNull()?.jsonObject?.string("url")

        val items = playlistV2["content"]?.jsonObject?.get("items")?.jsonArray ?: return null
        val tracks = items.mapNotNull { entry ->
            val trackData = entry.jsonObject["itemV2"]?.jsonObject?.get("data")?.jsonObject
                ?: return@mapNotNull null
            val trackName = trackData.string("name") ?: return@mapNotNull null
            val artists = trackData["artists"]?.jsonObject?.get("items")?.jsonArray
                ?.mapNotNull { it.jsonObject["profile"]?.jsonObject?.string("name") }
                .orEmpty()
                .joinToString(", ")
            val albumObj = trackData["albumOfTrack"]?.jsonObject
            val albumName = albumObj?.string("name").orEmpty()
            val trackCover = albumObj?.get("coverArt")?.jsonObject?.get("sources")?.jsonArray
                ?.firstOrNull()?.jsonObject?.string("url") ?: cover
            val durationMs = trackData["trackDuration"]?.jsonObject
                ?.get("totalMilliseconds")?.jsonPrimitiveLong() ?: 0L

            SpotifyPlaylistTrack(
                title = trackName,
                artist = artists,
                album = albumName,
                durationMs = durationMs,
                artworkUrl = trackCover,
            )
        }

        return SpotifyPlaylistDetail(
            id = id,
            title = title,
            owner = owner,
            description = description,
            artworkUrl = cover,
            tracks = tracks,
        )
    }

    private suspend fun fetchLikedSongs(): SpotifyPlaylistDetail {
        val fetcher = postPathfinder ?: error("Pathfinder no está conectado.")
        val variables = buildJsonObject {
            put("offset", JsonPrimitive(0))
            put("limit", JsonPrimitive(250))
        }
        val raw = fetcher("fetchLibraryTracks", variables, FetchLibraryTracksHash)
            ?: error("Spotify no devolvió tus canciones guardadas.")
        Log.d(TAG, "fetchLibraryTracks raw (${raw.length} chars): ${raw.take(300)}")

        val items = json.parseToJsonElement(raw).jsonObject["data"]?.jsonObject
            ?.get("me")?.jsonObject
            ?.get("library")?.jsonObject
            ?.get("tracks")?.jsonObject
            ?.get("items")?.jsonArray
            ?: error("No se encontraron pistas en Liked Songs.")

        val tracks = items.mapNotNull { entry ->
            val trackData = entry.jsonObject["track"]?.jsonObject?.get("data")?.jsonObject
                ?: return@mapNotNull null
            val trackName = trackData.string("name") ?: return@mapNotNull null
            val artists = trackData["artists"]?.jsonObject?.get("items")?.jsonArray
                ?.mapNotNull { it.jsonObject["profile"]?.jsonObject?.string("name") }
                .orEmpty()
                .joinToString(", ")
            val albumObj = trackData["albumOfTrack"]?.jsonObject
            val trackCover = albumObj?.get("coverArt")?.jsonObject?.get("sources")?.jsonArray
                ?.firstOrNull()?.jsonObject?.string("url")
            val durationMs = trackData["duration"]?.jsonObject
                ?.get("totalMilliseconds")?.jsonPrimitiveLong() ?: 0L
            SpotifyPlaylistTrack(
                title = trackName,
                artist = artists,
                album = albumObj?.string("name").orEmpty(),
                durationMs = durationMs,
                artworkUrl = trackCover,
            )
        }

        return SpotifyPlaylistDetail(
            id = "liked",
            title = "Liked Songs",
            owner = "Spotify",
            description = "Canciones que te gustan en Spotify",
            artworkUrl = null,
            tracks = tracks,
        )
    }

    private suspend fun fetchPlaylistViaEmbed(id: String): SpotifyPlaylistDetail? {
        val html = getPublicHtml?.invoke("https://open.spotify.com/embed/playlist/$id") ?: return null
        val scriptMatch = Regex(
            """<script id="__NEXT_DATA__"[^>]*>(.*?)</script>""",
            RegexOption.DOT_MATCHES_ALL,
        ).find(html)?.groupValues?.getOrNull(1) ?: return null

        val root = json.parseToJsonElement(scriptMatch).jsonObject
        val entity = root["props"]?.jsonObject
            ?.get("pageProps")?.jsonObject
            ?.get("state")?.jsonObject
            ?.get("data")?.jsonObject
            ?.get("entity")?.jsonObject
            ?: return null

        val title = entity.string("name") ?: entity.string("title") ?: "Playlist de Spotify"
        val owner = entity.string("subtitle").orEmpty()
        val cover = entity["coverArt"]?.jsonObject
            ?.get("sources")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.string("url")
            ?: entity["visualIdentity"]?.jsonObject
                ?.get("image")?.jsonArray
                ?.firstOrNull()?.jsonObject
                ?.string("url")

        val trackList = entity["trackList"]?.jsonArray ?: return null
        val tracks = trackList.mapNotNull { el ->
            val obj = el.jsonObject
            val trackTitle = obj.string("title") ?: return@mapNotNull null
            val artist = obj.string("subtitle").orEmpty()
            val duration = (obj["duration"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L
            SpotifyPlaylistTrack(
                title = trackTitle,
                artist = artist,
                album = "",
                durationMs = duration,
                artworkUrl = cover,
            )
        }

        return SpotifyPlaylistDetail(
            id = id,
            title = title,
            owner = owner,
            description = "",
            artworkUrl = cover,
            tracks = tracks,
        )
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonElement.jsonPrimitiveInt(): Int =
        (this as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 0

    private fun JsonElement.jsonPrimitiveLong(): Long =
        (this as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: 0L

    companion object {
        private const val TAG = "LioraSpotify"
        private const val LibraryV3Hash =
            "17d801ba80f3a3d7405966641818c334fe32158f97e9e8b38f1a92f764345df9"
        private const val FetchPlaylistHash =
            "9c53fb83f35c6a177be83f1b0d1a8c3255f51435729d8d39f519a11e6132c9d7"
        private const val FetchLibraryTracksHash =
            "087278b20b743578a6262c2b0b4bcd20d879c503235965bdceb0affbd0dc0f9c"

        private val PlaylistId = Regex("^[A-Za-z0-9]{22}$")
        private val PlaylistLink = Regex("""playlist[/:]([A-Za-z0-9]{22})""")

        /** Acepta un id suelto, `spotify:playlist:…` o un enlace web. */
        fun parsePlaylistId(value: String): String? {
            val clean = value.trim()
            if (clean.isEmpty()) return null
            if (PlaylistId.matches(clean)) return clean
            return PlaylistLink.find(clean)?.groupValues?.getOrNull(1)
        }
    }
}