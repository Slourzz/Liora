package com.liora.android.data.downloads

import com.liora.android.extensions.model.ProviderTrack
import org.json.JSONArray
import org.json.JSONObject

/**
 * Las pistas de un proveedor se guardan como JSON cuando tienen que sobrevivir
 * al cierre de la app: descargas, playlists y la última reproducción.
 *
 * Los identificadores no bastan: un proveedor puede devolver otro id para la
 * misma canción. Por eso viajan también título, artista, álbum, duración y
 * portada, que son los datos con los que la biblioteca reconoce una pista
 * incluso sin conexión.
 */
internal fun ProviderTrack.toJsonObject(): JSONObject = JSONObject()
    .put("id", id)
    .put("title", title)
    .put("artist", artist)
    .put("album", album)
    .put("durationMs", durationMs)
    .put("isrc", isrc.orEmpty())
    .put("artworkUrl", artworkUrl.orEmpty())
    .put("providerId", providerId)
    .put("remoteSetVideoId", remoteSetVideoId.orEmpty())

internal fun providerTrackFromJson(item: JSONObject?): ProviderTrack? {
    if (item == null) return null
    val id = item.optString("id")
    if (id.isBlank()) return null
    return ProviderTrack(
        id = id,
        title = item.optString("title"),
        artist = item.optString("artist"),
        album = item.optString("album"),
        durationMs = item.optLong("durationMs", 0L),
        isrc = item.optString("isrc").ifBlank { null },
        artworkUrl = item.optString("artworkUrl").ifBlank { null },
        providerId = item.optString("providerId"),
        remoteSetVideoId = item.optString("remoteSetVideoId").ifBlank { null },
    )
}

/** Una pista suelta, en una sola clave de preferencias. */
fun providerTrackJson(track: ProviderTrack): String = track.toJsonObject().toString()

/** Recupera una pista guardada con [providerTrackJson]. */
fun providerTrackFromJson(raw: String?): ProviderTrack? {
    if (raw.isNullOrBlank()) return null
    return runCatching { providerTrackFromJson(JSONObject(raw)) }.getOrNull()
}

/** Una colección de pistas para una clave de preferencias. */
fun providerTracksJson(tracks: List<ProviderTrack>): String {
    val array = JSONArray()
    tracks.forEach { array.put(it.toJsonObject()) }
    return array.toString()
}

/** Recupera una lista guardada con [providerTracksJson]. */
fun providerTracksFromJson(raw: String?): List<ProviderTrack> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                providerTrackFromJson(array.optJSONObject(index))?.let(::add)
            }
        }
    }.getOrDefault(emptyList())
}
