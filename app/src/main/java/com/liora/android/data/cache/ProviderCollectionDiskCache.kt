package com.liora.android.data.cache

import android.content.Context
import android.util.AtomicFile
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderTrack
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

/** Caché persistente de las pistas de álbumes/listas abiertas desde un proveedor. */
internal class ProviderCollectionDiskCache(context: Context) {

    private val root = File(context.applicationContext.filesDir, "catalog/collections")
    private val writeCount = AtomicInteger()

    data class Snapshot(
        val tracks: List<ProviderTrack>,
        val savedAt: Long,
    ) {
        val isFresh: Boolean
            get() = (System.currentTimeMillis() - savedAt) in 0..TTL_MS

        companion object {
            const val TTL_MS = 12L * 60 * 60 * 1000
        }
    }

    fun read(collection: ProviderCollection): Snapshot? {
        val file = cacheFile(collection)
        if (!file.isFile) return null
        return runCatching {
            val json = AtomicFile(file).openRead().bufferedReader().use { JSONObject(it.readText()) }
            if (json.optInt("version") != VERSION) return null
            val values = json.optJSONArray("tracks") ?: return null
            val tracks = buildList(values.length()) {
                for (index in 0 until values.length()) {
                    val item = values.optJSONObject(index) ?: continue
                    add(
                        ProviderTrack(
                            id = item.optString("id"),
                            title = item.optString("title"),
                            artist = item.optString("artist"),
                            album = item.optString("album"),
                            durationMs = item.optLong("durationMs"),
                            isrc = item.optString("isrc").takeIf(String::isNotBlank),
                            artworkUrl = item.optString("artworkUrl").takeIf(String::isNotBlank),
                            providerId = item.optString("providerId"),
                        ),
                    )
                }
            }
            file.setLastModified(System.currentTimeMillis())
            Snapshot(tracks, json.optLong("savedAt", 0L))
        }.getOrNull()
    }

    /** Invalida una colección cuando una acción remota modifica su contenido. */
    fun invalidate(collection: ProviderCollection) {
        runCatching {
            val file = cacheFile(collection)
            if (file.exists()) file.delete()
        }
    }

    fun write(collection: ProviderCollection, tracks: List<ProviderTrack>) {
        if (tracks.isEmpty()) return
        runCatching {
            root.mkdirs()
            val json = JSONObject()
                .put("version", VERSION)
                .put("savedAt", System.currentTimeMillis())
                .put("tracks", JSONArray().apply {
                    tracks.forEach { track ->
                        put(
                            JSONObject()
                                .put("id", track.id)
                                .put("title", track.title)
                                .put("artist", track.artist)
                                .put("album", track.album)
                                .put("durationMs", track.durationMs)
                                .put("isrc", track.isrc.orEmpty())
                                .put("artworkUrl", track.artworkUrl.orEmpty())
                                .put("providerId", track.providerId),
                        )
                    }
                })
            val file = cacheFile(collection)
            val atomic = AtomicFile(file)
            val output = atomic.startWrite()
            try {
                output.write(json.toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
                atomic.finishWrite(output)
                file.setLastModified(System.currentTimeMillis())
                // Mantiene el catálogo acotado incluso si el usuario abre cientos de álbumes.
                if (writeCount.incrementAndGet() % 16 == 0) trim()
            } catch (error: Exception) {
                atomic.failWrite(output)
                throw error
            }
        }
    }

    private fun trim() {
        val files = root.listFiles()?.filter { it.isFile && it.extension == "json" }
            ?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        val maxBytes = 32L * 1024 * 1024
        val maxEntries = 128
        var remaining = files.size
        for (file in files) {
            if (total <= maxBytes && remaining <= maxEntries) break
            val length = file.length()
            if (file.delete()) {
                total -= length
                remaining--
            }
        }
    }

    private fun cacheFile(collection: ProviderCollection): File {
        val identity = listOf(
            collection.providerId,
            collection.id,
            collection.kind.wire,
            collection.params.orEmpty(),
        ).joinToString("|")
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
        return File(root, "$digest.json")
    }

    private companion object {
        const val VERSION = 1
    }
}
