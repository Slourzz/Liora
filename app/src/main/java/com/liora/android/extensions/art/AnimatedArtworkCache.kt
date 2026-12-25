package com.liora.android.extensions.art

import android.content.Context
import android.util.LruCache
import com.liora.android.extensions.model.AnimatedArtwork
import java.security.MessageDigest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/**
 * Caché de portadas animadas, por canción.
 *
 * Buscar una portada animada cuesta una petición a la API de la extensión, y
 * la respuesta (el HLS) no cambia mientras la canción sea la misma. Se guarda
 * en dos niveles:
 *
 * - En memoria, para que pasar de una canción a otra y volver no repita la
 *   búsqueda durante la sesión.
 * - En disco, para que al reabrir Liora siga sabiendo la respuesta.
 *
 * Los fallos también se recuerdan, pero poco tiempo: así una canción que hoy
 * no tiene portada animada se vuelve a probar más adelante sin castigar al
 * proveedor con una petición en cada reproducción.
 */
class AnimatedArtworkCache(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val memory = LruCache<String, Entry>(MAX_MEMORY_ENTRIES)

    /** Serializa las búsquedas: dos pantallas no piden la misma portada a la vez. */
    private val mutex = Mutex()

    data class Entry(
        val url: String?,
        val urlTall: String?,
        val providerId: String,
        val storedAtMs: Long,
    ) {
        fun toArtwork(): AnimatedArtwork? {
            val square = url ?: return null
            return AnimatedArtwork(url = square, urlTall = urlTall, providerId = providerId)
        }
    }

    /**
     * Devuelve la portada animada de la canción, preguntando a [loader] solo
     * cuando no hay una respuesta reciente guardada.
     */
    suspend fun resolve(
        title: String,
        artist: String,
        album: String,
        loader: suspend () -> AnimatedArtwork?,
    ): AnimatedArtwork? = mutex.withLock {
        val key = keyOf(title, artist, album)
        val now = System.currentTimeMillis()

        memory.get(key)?.let { entry ->
            if (isFresh(entry, now)) return entry.toArtwork()
        }

        read(key)?.let { entry ->
            memory.put(key, entry)
            if (isFresh(entry, now)) return entry.toArtwork()
        }

        val loaded = loader()
        val entry = Entry(
            url = loaded?.url,
            urlTall = loaded?.urlTall,
            providerId = loaded?.providerId.orEmpty(),
            storedAtMs = now,
        )
        memory.put(key, entry)
        write(key, entry)
        return loaded
    }

    /** Vacía la caché (al activar/desactivar la extensión, o al pedirlo el usuario). */
    fun clear() {
        memory.evictAll()
        prefs.edit().clear().apply()
    }

    private fun isFresh(entry: Entry, now: Long): Boolean {
        val age = (now - entry.storedAtMs).coerceAtLeast(0L)
        return if (entry.url == null) age < MISS_TTL_MS else age < HIT_TTL_MS
    }

    private fun read(key: String): Entry? {
        val raw = prefs.getString(PREFIX + key, null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            Entry(
                url = json.optString("url").ifBlank { null },
                urlTall = json.optString("urlTall").ifBlank { null },
                providerId = json.optString("providerId"),
                storedAtMs = json.optLong("storedAtMs", 0L),
            )
        }.getOrNull()
    }

    private fun write(key: String, entry: Entry) {
        val json = JSONObject()
            .put("url", entry.url.orEmpty())
            .put("urlTall", entry.urlTall.orEmpty())
            .put("providerId", entry.providerId)
            .put("storedAtMs", entry.storedAtMs)
        prefs.edit().putString(PREFIX + key, json.toString()).apply()
    }

    /** Una clave estable: el mismo título/artista/álbum siempre coincide. */
    private fun keyOf(title: String, artist: String, album: String): String {
        val text = listOf(title, artist, album)
            .joinToString("|") { it.trim().lowercase() }
        val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray())
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    private companion object {
        const val PREFS = "liora_animated_artwork"
        const val PREFIX = "aw_"
        const val MAX_MEMORY_ENTRIES = 128

        /** Una portada encontrada se da por buena durante un mes. */
        const val HIT_TTL_MS = 30L * 24 * 60 * 60 * 1000

        /** Un «no hay» se reintenta pronto: el catálogo del proveedor crece. */
        const val MISS_TTL_MS = 6L * 60 * 60 * 1000
    }
}
