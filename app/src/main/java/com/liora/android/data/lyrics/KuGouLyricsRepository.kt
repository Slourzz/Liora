package com.liora.android.data.lyrics

import android.util.Base64
import com.liora.android.data.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import kotlin.math.abs
import kotlin.math.min

/**
 * Letras sincronizadas de los endpoints públicos móviles/de letras de KuGou:
 * un catálogo chino, pero que también trae muchas pistas en inglés e hindi
 * que las demás fuentes no tienen.
 *
 * Tres llamadas sin autenticación, encadenadas: buscar la canción para sacar
 * su `hash` (huella de audio), buscar candidatas de letra contra ese hash y
 * descargar la ganadora. La búsqueda por palabra clave —saltándose el hash—
 * es el fallback que captura lo que las dos primeras no pescan.
 */
class KuGouLyricsRepository {

    suspend fun findLyrics(
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
    ): ProviderLyricsAttempt = withContext(Dispatchers.IO) {
        val keyword = keyword(title, artist, album)
        val seconds = (durationMs / 1000).toInt()

        val candidate = searchSongs(keyword, seconds)?.firstNotNullOfOrNull { hash ->
            searchLyrics(hash = hash)?.firstOrNull()
        } ?: searchLyrics(keyword = keyword, seconds = seconds)?.firstOrNull()
            ?: return@withContext ProviderLyricsAttempt(reachable = true)

        val lrc = download(candidate.id, candidate.accesskey)
            ?: return@withContext ProviderLyricsAttempt(reachable = true)
        val lines = LrcLyricsParser.parse(lrc)
            .ifEmpty { LrcLyricsParser.parseEnhanced(lrc) }
        ProviderLyricsAttempt(lines = lines, reachable = true)
    }

    /**
     * Hashes que merecen probarse, limitados a cortes a
     * [DurationToleranceSeconds] de lo que suena — si no, el primer resultado
     * de un título común es una versión o un remix tan a menudo como la
     * grabación correcta — y ordenados por cercanía.
     */
    private fun searchSongs(keyword: String, seconds: Int): List<String>? {
        val url = "https://mobileservice.kugou.com/api/v3/search/song".toHttpUrl().newBuilder()
            .addQueryParameter("version", "9108")
            .addQueryParameter("plat", "0")
            .addQueryParameter("pagesize", "8")
            .addQueryParameter("showtype", "0")
            .addQueryParameter("keyword", keyword)
            .build()
        val body = LyricsHttp.get(url.toString()) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val info = root.optJSONObject("data")?.optJSONArray("info") ?: return null
        val songs = buildList {
            for (index in 0 until info.length()) {
                val item = info.optJSONObject(index) ?: continue
                val hash = item.optString("hash")
                val duration = item.optInt("duration", -1)
                if (hash.isEmpty()) continue
                if (seconds <= 0 || abs(duration - seconds) <= DurationToleranceSeconds) {
                    add(hash to duration)
                }
            }
        }
        return songs.sortedBy { abs(it.second - seconds) }.map { it.first }
    }

    private fun searchLyrics(
        hash: String? = null,
        keyword: String? = null,
        seconds: Int = -1,
    ): List<Candidate>? {
        val builder = "https://lyrics.kugou.com/search".toHttpUrl().newBuilder()
            .addQueryParameter("ver", "1")
            .addQueryParameter("man", "yes")
            .addQueryParameter("client", "pc")
        when {
            hash != null -> builder.addQueryParameter("hash", hash)
            keyword != null -> {
                builder.addQueryParameter("keyword", keyword)
                if (seconds > 0) {
                    builder.addQueryParameter("duration", (seconds * 1000).toString())
                }
            }
            else -> return null
        }
        val body = LyricsHttp.get(builder.build().toString()) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val array = root.optJSONArray("candidates") ?: return null
        return buildList {
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                add(
                    Candidate(
                        id = item.optString("id"),
                        accesskey = item.optString("accesskey"),
                    ),
                )
            }
        }.filter { it.id.isNotEmpty() && it.accesskey.isNotEmpty() }
    }

    private fun download(id: String, accessKey: String): String? {
        val url = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
            .addQueryParameter("fmt", "lrc")
            .addQueryParameter("charset", "utf8")
            .addQueryParameter("client", "pc")
            .addQueryParameter("ver", "1")
            .addQueryParameter("id", id)
            .addQueryParameter("accesskey", accessKey)
            .build()
        val body = LyricsHttp.get(url.toString()) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val content = root.optString("content")
        if (content.isEmpty()) return null
        val decoded = runCatching {
            Base64.decode(content, Base64.DEFAULT).toString(StandardCharsets.UTF_8)
        }.getOrNull() ?: return null
        return decoded.stripCredits().takeUnless { it.isInstrumentalNotice() }
    }

    private fun keyword(title: String, artist: String, album: String?): String = buildString {
        append(title.stripParenthetical())
        append(" - ")
        append(artist.stripParenthetical())
        if (!album.isNullOrBlank()) {
            append(' ')
            append(album)
        }
    }

    private fun String.stripParenthetical(): String =
        replace(Regex("""[(（].*?[)）]"""), "").trim().ifBlank { this }

    /**
     * Los archivos de KuGou abren y cierran con líneas sin acreditar —
     * letrista, compositor, arreglista — con su marca de tiempo real. Se cortan
     * igual que el cliente de origen: desde cada extremo, hasta la primera/
     * última línea "etiqueta: valor", y solo dentro de las primeras y las
     * últimas 30 líneas, para no tocar una letra legítima con dos puntos.
     */
    private fun String.stripCredits(): String {
        val lines = lineSequence().filter { Stamped.matches(it) }.toList()
        if (lines.isEmpty()) return ""
        val headLimit = min(30, lines.lastIndex)
        val headCut = (headLimit downTo 0).firstOrNull { Credit.matches(lines[it]) }?.let { it + 1 } ?: 0
        val body = lines.drop(headCut)
        val tailLimit = min(30, body.lastIndex)
        val tailCut = (0..tailLimit).firstOrNull { Credit.matches(body[body.lastIndex - it]) }?.let { it + 1 } ?: 0
        return body.dropLast(tailCut).joinToString("\n")
    }

    /**
     * Para una canción sin letra, KuGou devuelve igualmente una "letra": una
     * línea "纯音乐，请欣赏" ("música pura, disfrútala") o una variante más
     * larga. Un archivo hecho solo de ese aviso cuenta como sin letra, para
     * que la siguiente fuente tenga su turno.
     */
    private fun String.isInstrumentalNotice(): Boolean {
        val lines = lineSequence().map { it.replace(Stamp, "").trim() }.filter { it.isNotEmpty() }.toList()
        return lines.isNotEmpty() && lines.all { Instrumental.containsMatchIn(it) }
    }

    private data class Candidate(val id: String, val accesskey: String)

    private companion object {
        const val DurationToleranceSeconds = 8

        val Stamp = Regex("""\[\d{2}:\d{2}\.\d{2,3}]""")
        val Instrumental = Regex("""纯音乐.*欣赏""")
        val Stamped = Regex("""\[\d{2}:\d{2}\.\d{2,3}].*""")
        val Credit = Regex(""".+][^\[]+[:：].+""")
    }
}
