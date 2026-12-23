package com.liora.android.data.canvas

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/**
 * Los canvas ya encontrados, guardados junto a la canción.
 *
 * A diferencia de una caché temporal, la dirección del vídeo queda asociada
 * al título, artista y álbum de la pista y se conserva entre reinicios. Así
 * una canción que ya tuvo canvas no vuelve a pedírselo a Spotify: se resuelve
 * una vez y queda disponible siempre.
 */
class SpotifyCanvasStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "spotify_canvas.json")

    /**
     * Los MP4 de los canvas ya descargados. Se guardan por canción para que el
     * reproductor los lea del disco: si el panel se cierra, cambia a Letras o
     * se vuelve a abrir, el clip arranca al instante y también funciona sin red.
     */
    private val videoDir = File(context.applicationContext.filesDir, "spotify_canvas")
    private val mutex = Mutex()

    @Volatile private var loaded = false
    private val urls = mutableMapOf<String, String>()

    /** La dirección guardada para esa canción, o null si nunca tuvo canvas. */
    suspend fun url(key: String): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            urls[key]
        }
    }

    /** Guarda el canvas de la canción para no volver a resolverlo. */
    suspend fun save(key: String, url: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureLoadedLocked()
            if (urls[key] == url) return@withLock
            urls[key] = url
            persistLocked()
        }
    }

    /**
     * El archivo local donde se guarda el MP4 de esa canción. Puede no existir
     * todavía: el repositorio lo rellena la primera vez que reproduce.
     */
    fun videoFile(key: String): File {
        videoDir.mkdirs()
        return File(videoDir, sha1(key) + ".mp4")
    }

    /** El MP4 ya descargado de esa canción, o null si aún no está en disco. */
    fun existingVideo(key: String): File? {
        val target = videoFile(key)
        return target.takeIf { it.isFile && it.length() > 0L }
    }

    private fun sha1(value: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-1")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        loaded = true
        if (!file.isFile) return
        val root = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val url = root.optString(key)
            if (url.startsWith("https://")) urls[key] = url
        }
    }

    private fun persistLocked() {
        runCatching {
            val root = JSONObject()
            urls.forEach { (key, url) -> root.put(key, url) }
            file.parentFile?.mkdirs()
            file.writeText(root.toString())
        }
    }

    companion object {
        /**
         * La identidad de la canción, sin acentos ni mayúsculas.
         *
         * No se usa el id de MediaStore: si la biblioteca se vuelve a leer o
         * la pista se copia a otra carpeta, el canvas debe seguir siendo el
         * mismo.
         */
        fun key(title: String, artist: String, album: String): String =
            "${normalize(title)}|${normalize(artist)}|${normalize(album)}"

        private fun normalize(value: String): String =
            java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replace(Regex("""\p{M}+"""), "")
                .lowercase()
                .replace(Regex("""[^a-z0-9]+"""), " ")
                .trim()
    }
}
