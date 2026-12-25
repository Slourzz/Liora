package com.liora.android.data.lyrics

import com.liora.android.data.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * LRC sincronizado por línea raspado de Megalobiz.
 *
 * Megalobiz no tiene tiempos por palabra: sus `.lrc` son en el mejor de los
 * casos línea por línea. Va después de LRCLIB/KuGou para cosas que esas
 * fuentes no tienen, y antes de QQ/Genius porque trae detalle por línea.
 */
class MegalobizLyricsRepository {

    suspend fun findLyrics(title: String, artist: String): ProviderLyricsAttempt =
        withContext(Dispatchers.IO) {
            val search = "$Base/searchall".toHttpUrl().newBuilder()
                .addQueryParameter("qry", "$artist $title".trim()).build()
            val results = LyricsHttp.get(search.toString())
                ?: return@withContext ProviderLyricsAttempt()
            val path = LrcLink.find(results)?.groupValues?.get(1)
                ?: return@withContext ProviderLyricsAttempt(reachable = true)
            val page = LyricsHttp.get(Base + path.replace("&amp;", "&"))
                ?: return@withContext ProviderLyricsAttempt()
            val raw = LrcBody.find(page)?.groupValues?.get(1)
                ?: return@withContext ProviderLyricsAttempt(reachable = true)
            val lrc = raw.replace(BreakTag, "\n")
                .replace(AnyTag, "")
                .let(LrcLyricsParser::decodeEntities)
            val lines = LrcLyricsParser.parse(lrc)
                .ifEmpty { LrcLyricsParser.parseEnhanced(lrc) }
                .filter { it.text.isNotBlank() }
            ProviderLyricsAttempt(
                lines = lines,
                reachable = lines.isNotEmpty() || results.isNotBlank(),
            )
        }

    private companion object {
        const val Base = "https://www.megalobiz.com"

        val LrcLink = Regex(
            """href=["'](/lrc/maker/download/[^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
        val LrcBody = Regex(
            """id=["']lrc_[^"']*_details["'][^>]*>(.*?)</span>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
        )
        val BreakTag = Regex("""(?i)<br\s*/?>""")
        val AnyTag = Regex("""<[^>]+>""")
    }
}
