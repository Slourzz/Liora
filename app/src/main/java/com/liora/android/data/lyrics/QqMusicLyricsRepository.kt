package com.liora.android.data.lyrics

import android.util.Base64
import com.liora.android.data.identification.SearchNameSimilarity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.nio.charset.StandardCharsets

/**
 * Letras de QQ Music: catálogo chino con tiempos por sílaba (QRC).
 *
 * QQ tiene la mejor sincronización por sílabas de las fuentes gratuitas.
 * Por eso entra también como remedio cuando ya hay una letra sin palabras:
 * solo se la queda si trae `words` de verdad (ver la orquestación).
 *
 * Búsqueda: `c.y.qq.com/soso/fcgi-bin/client_search_cp` → canción. La letra
 * llega en Base64 dentro de `lyric` y a veces escapada en `trans`… en
 * `lyric` tal cual, en QRC, que se parsea con [ProviderLyricsParser].
 */
class QqMusicLyricsRepository {

    suspend fun findLyrics(
        title: String,
        artist: String,
        durationMs: Long,
    ): ProviderLyricsAttempt = withContext(Dispatchers.IO) {
        val keyword = keywordOf(title, artist)
        val song = searchSong(keyword, title, artist)
            ?: return@withContext ProviderLyricsAttempt(reachable = true)

        val lrc = fetchFullLyrics(song.mid)
            ?: return@withContext ProviderLyricsAttempt(reachable = true)
        val raw = decodeBase64(lrc) ?: lrc
        val lines = ProviderLyricsParser.parse(raw)
            .ifEmpty { LrcLyricsParser.parse(raw) }
        val usable = lines.filterNot { line -> line.text.isBlank() }
        ProviderLyricsAttempt(lines = usable, reachable = true)
    }

    /** La canción que mejor casa por título + artista; la duración orienta. */
    private fun searchSong(
        keyword: String,
        title: String,
        artist: String,
    ): QqSong? {
        val url = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp".toHttpUrl().newBuilder()
            .addQueryParameter("aggr", "1")
            .addQueryParameter("cr", "1")
            .addQueryParameter("catZhida", "1")
            .addQueryParameter("lossless", "0")
            .addQueryParameter("flag_qc", "0")
            .addQueryParameter("p", "1")
            .addQueryParameter("n", "10")
            .addQueryParameter("w", keyword)
            .build()
        val body = LyricsHttp.get(url.toString()) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val songs = root.optJSONObject("data")?.optJSONObject("song")
            ?.optJSONArray("list") ?: return null

        var best: Pair<Double, QqSong>? = null
        for (index in 0 until songs.length()) {
            val item = songs.optJSONObject(index) ?: continue
            val mid = item.optString("songmid")
            if (mid.isBlank()) continue
            val songTitle = item.optString("songname").ifBlank { item.optString("title") }
            val singer = item.optJSONArray("singer")
                ?.let { singers ->
                    (0 until singers.length()).mapNotNull { singers.optJSONObject(it)?.optString("name") }
                        .joinToString(" ")
                }.orEmpty()
            val score = SearchNameSimilarity.score(title, artist, songTitle, singer)
            if (best == null || score > best.first) {
                best = score to QqSong(mid = mid, title = songTitle, singer = singer)
            }
        }
        return best?.second
    }

    /** La letra completa (QRC) de una canción, en Base64 o en claro. */
    private fun fetchFullLyrics(mid: String): String? {
        val url = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg"
            .toHttpUrl().newBuilder()
            .addQueryParameter("songmid", mid)
            .addQueryParameter("g_tk", "5381")
            .addQueryParameter("loginUin", "0")
            .addQueryParameter("hostUin", "0")
            .addQueryParameter("format", "json")
            .addQueryParameter("inCharset", "utf8")
            .addQueryParameter("outCharset", "utf-8")
            .addQueryParameter("notice", "0")
            .addQueryParameter("platform", "yqq.json")
            .addQueryParameter("needNewCode", "0")
            .build()
        val body = LyricsHttp.get(url.toString()) ?: return null
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val lyric = root.optString("lyric")
        if (lyric.isBlank()) return null
        return decodeBase64(lyric) ?: lyric
    }

    private fun decodeBase64(text: String): String? = runCatching {
        Base64.decode(text, Base64.DEFAULT).toString(StandardCharsets.UTF_8)
    }.getOrNull()

    /**
     * QQ busca mejor con "artista título" que con la pieza suelta (los
     * títulos locales traen invitados, versiones...). Se prueba esa forma.
     */
    private fun keywordOf(title: String, artist: String): String =
        "$artist $title".replace(Regex("\\s+"), " ").trim()

    private data class QqSong(val mid: String, val title: String, val singer: String)
}
