package com.liora.android.data.cache

import android.content.Context
import android.util.AtomicFile
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.extensions.model.ProviderTrack
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Guarda el catálogo paginado de Inicio para reutilizarlo entre aperturas. */
internal class ProviderHomeDiskCache(context: Context) {

    private val file = File(context.applicationContext.filesDir, "catalog/provider-home-v1.json")

    data class Snapshot(
        val shelves: List<ProviderHomeShelf>,
        val continuation: String?,
        val savedAt: Long,
    ) {
        val isFresh: Boolean
            get() = (System.currentTimeMillis() - savedAt) in 0..TTL_MS

        companion object {
            const val TTL_MS = 4L * 60 * 60 * 1000
        }
    }

    fun read(): Snapshot? {
        if (!file.isFile) return null
        return runCatching {
            val root = AtomicFile(file).openRead().bufferedReader().use { JSONObject(it.readText()) }
            if (root.optInt("version") != VERSION) return null
            val shelvesJson = root.optJSONArray("shelves") ?: return null
            val shelves = buildList(shelvesJson.length()) {
                for (index in 0 until shelvesJson.length()) {
                    val shelf = shelvesJson.optJSONObject(index) ?: continue
                    add(shelfFromJson(shelf))
                }
            }
            Snapshot(
                shelves = shelves,
                continuation = root.optString("continuation").takeIf(String::isNotBlank),
                savedAt = root.optLong("savedAt", 0L),
            )
        }.getOrNull()
    }

    fun write(shelves: List<ProviderHomeShelf>, continuation: String?) {
        runCatching {
            file.parentFile?.mkdirs()
            val root = JSONObject()
                .put("version", VERSION)
                .put("savedAt", System.currentTimeMillis())
                .put("continuation", continuation.orEmpty())
                .put("shelves", JSONArray().apply { shelves.forEach { put(it.toJson()) } })
            val atomic = AtomicFile(file)
            val output = atomic.startWrite()
            try {
                output.write(root.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
                atomic.finishWrite(output)
            } catch (error: Exception) {
                atomic.failWrite(output)
                throw error
            }
        }
    }

    private fun ProviderHomeShelf.toJson() = JSONObject()
        .put("title", title)
        .put("subtitle", subtitle)
        .put("items", JSONArray().apply { items.forEach { put(it.toJson()) } })

    private fun ProviderHomeItem.toJson() = JSONObject()
        .put("title", title)
        .put("subtitle", subtitle)
        .put("artworkUrl", artworkUrl.orEmpty())
        .put("kind", kind)
        .put("track", track?.toJson() ?: JSONObject.NULL)
        .put("collection", collection?.toJson() ?: JSONObject.NULL)

    private fun ProviderTrack.toJson() = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("artist", artist)
        .put("album", album)
        .put("durationMs", durationMs)
        .put("isrc", isrc.orEmpty())
        .put("artworkUrl", artworkUrl.orEmpty())
        .put("providerId", providerId)

    private fun ProviderCollection.toJson() = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("subtitle", subtitle)
        .put("artworkUrl", artworkUrl.orEmpty())
        .put("kind", kind.wire)
        .put("providerId", providerId)
        .put("params", params.orEmpty())

    private fun shelfFromJson(json: JSONObject): ProviderHomeShelf {
        val itemsJson = json.optJSONArray("items") ?: JSONArray()
        return ProviderHomeShelf(
            title = json.optString("title"),
            subtitle = json.optString("subtitle"),
            items = buildList(itemsJson.length()) {
                for (index in 0 until itemsJson.length()) {
                    val item = itemsJson.optJSONObject(index) ?: continue
                    add(itemFromJson(item))
                }
            },
        )
    }

    private fun itemFromJson(json: JSONObject): ProviderHomeItem = ProviderHomeItem(
        title = json.optString("title"),
        subtitle = json.optString("subtitle"),
        artworkUrl = json.optString("artworkUrl").takeIf(String::isNotBlank),
        track = json.optJSONObject("track")?.let(::trackFromJson),
        collection = json.optJSONObject("collection")?.let(::collectionFromJson),
        kind = json.optString("kind", "track"),
    )

    private fun trackFromJson(json: JSONObject) = ProviderTrack(
        id = json.optString("id"),
        title = json.optString("title"),
        artist = json.optString("artist"),
        album = json.optString("album"),
        durationMs = json.optLong("durationMs"),
        isrc = json.optString("isrc").takeIf(String::isNotBlank),
        artworkUrl = json.optString("artworkUrl").takeIf(String::isNotBlank),
        providerId = json.optString("providerId"),
    )

    private fun collectionFromJson(json: JSONObject) = ProviderCollection(
        id = json.optString("id"),
        title = json.optString("title"),
        subtitle = json.optString("subtitle"),
        artworkUrl = json.optString("artworkUrl").takeIf(String::isNotBlank),
        kind = ProviderCollectionKind.fromWire(json.optString("kind")),
        providerId = json.optString("providerId"),
        params = json.optString("params").takeIf(String::isNotBlank),
    )

    private companion object {
        const val VERSION = 1
    }
}
