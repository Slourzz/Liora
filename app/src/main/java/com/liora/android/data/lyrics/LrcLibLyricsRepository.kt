package com.liora.android.data.lyrics

import com.liora.android.data.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONArray
import org.json.JSONObject

/** El resultado de un proveedor comunitario y si se pudo confirmar. */
data class ProviderLyricsAttempt(
    val lines: List<LyricLine> = emptyList(),
    /** Verdadero si el proveedor respondió: un "no hay" también es respuesta. */
    val reachable: Boolean = false,
)

/**
 * Letras de LRCLIB: base de datos comunitaria gratuita, sin clave.
 *
 * Dos llamadas: un `get` exacto por artista + título + duración, y un `search`
 * difuso si eso no acierta (los títulos locales traen ruido — "(From …)",
 * "| Official Video" — que el exacto no tolera). El resultado es LRC
 * sincronizado por línea `[mm:ss.xx]`; LRCLIB no tiene tiempos por palabra,
 * así que el resaltado va por línea.
 */
class LrcLibLyricsRepository {

    suspend fun findLyrics(
        title: String,
        artist: String,
        durationMs: Long,
    ): ProviderLyricsAttempt = withContext(Dispatchers.IO) {
        val cleanTitle = title.clean()
        val cleanArtist = artist.clean()
        val seconds = (durationMs / 1000).toInt()

        val exact = runCatching { exactMatch(cleanTitle, cleanArtist, seconds) }
        val synced = exact.getOrNull() ?: runCatching {
            bestSearchHit(cleanTitle, cleanArtist, seconds)
        }.getOrNull()
        val lines = synced?.let(LrcLyricsParser::parse).orEmpty()
            .ifEmpty { synced?.let(LrcLyricsParser::parseEnhanced).orEmpty() }

        // Un fallo de red no es un "no hay letra": si ni la llamada exacta ni
        // la difusa llegaron, no se confirma nada.
        val reachable = exact.isSuccess || synced != null || lines.isNotEmpty()
        ProviderLyricsAttempt(lines = lines, reachable = reachable)
    }

    private fun exactMatch(title: String, artist: String, seconds: Int): String? {
        val url = "$Base/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .addQueryParameter("duration", seconds.toString())
            .build()
        val body = LyricsHttp.get(url.toString()) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        return root.optString("syncedLyrics").takeIf(String::isNotBlank)
    }

    /**
     * Fallback difuso. Prefiere la coincidencia más cercana en duración a lo
     * que suena: misma canción, distinta edición, derivaría de lo contrario.
     */
    private fun bestSearchHit(title: String, artist: String, seconds: Int): String? {
        val url = "$Base/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", title)
            .addQueryParameter("artist_name", artist)
            .build()
        val body = LyricsHttp.get(url.toString()) ?: return null
        val hits = runCatching { JSONArray(body) }.getOrNull() ?: return null
        var best: Pair<Double, String>? = null
        for (index in 0 until hits.length()) {
            val hit = hits.optJSONObject(index) ?: continue
            val synced = hit.optString("syncedLyrics")
            if (synced.isBlank()) continue
            val duration = hit.optDouble("duration", 0.0)
            val distance = kotlin.math.abs(duration - seconds)
            if (best == null || distance < best.first) best = distance to synced
        }
        return best?.second
    }

    /**
     * Los títulos locales traen ruido — "(From "Raees")", "| Official Video",
     * "(Lyrical)" — y LRCLIB casa con el nombre limpio de la canción.
     */
    private fun String.clean(): String = this
        .replace(Noise, " ")
        .substringBefore(" | ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .ifBlank { this }

    private companion object {
        const val Base = "https://lrclib.net/api"

        val Noise = Regex(
            """\((?:from|feat\.?|official|lyrical|video|audio|remix)[^)]*\)|\[[^]]*]|""" +
                """\b(?:official (?:video|audio|music video)|lyrical|full song|4k video)\b""",
            RegexOption.IGNORE_CASE,
        )
    }
}
