package com.liora.android.data.lyrics

import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.LyricWord

/**
 * QRC (QQ Music) y YRC (NetEase) son la misma forma: `[start,duration]`
 * seguido de sílabas con su tiempo, bien como prefijo
 * `word(start,duration)` o como sufijo `word(start,duration)`… — no: como
 * prefijo `word(start,duration)` en QRC y como sufijo `word(start,duration)`
 * en YRC. El cuerpo viene en XML escapado (`&quot;` y demás).
 *
 * QRC y YRC estampan cada sílaba y dicen cuáles forman una palabra dejando
 * fuera el espacio — ver [SyllableRuns.wordsFromRuns].
 */
internal object ProviderLyricsParser {

    fun parse(raw: String): List<LyricLine> {
        val content = lyricContent(raw)
        val rows = content.lineSequence()
            .mapNotNull { line ->
                val match = Line.matchEntire(line.trim()) ?: return@mapNotNull null
                val lineStart = match.groupValues[1].toLong()
                val lineDuration = match.groupValues[2].toLong()
                val body = match.groupValues[3]
                // Se prueban las dos formas y se conserva la que más texto da:
                // una fuente a veces estampa por otro sitio del que dice.
                val prefixed = SyllableRuns.wordsFromRuns(
                    PrefixWord.findAll(body).map { word ->
                        timedRun(word.groupValues[3], word.groupValues[1], word.groupValues[2])
                    }.toList(),
                )
                val suffixed = SyllableRuns.wordsFromRuns(
                    SuffixWord.findAll(body).map { word ->
                        timedRun(word.groupValues[1], word.groupValues[2], word.groupValues[3])
                    }.toList(),
                )
                val words = if (prefixed.sumOf { it.text.length } >= suffixed.sumOf { it.text.length }) {
                    prefixed
                } else {
                    suffixed
                }
                if (words.isEmpty()) return@mapNotNull null
                LyricLine(
                    text = words.joinToString(" ") { it.text },
                    startMs = minOf(lineStart, words.first().startMs),
                    endMs = maxOf(lineStart + lineDuration, words.maxOf(LyricWord::endMs)),
                    words = words,
                )
            }
            .filter { it.text.isNotEmpty() }
            .sortedBy { it.startMs }
            .toList()
        // Sin huecos insertados: el motor de Liora ya deriva los huecos
        // instrumentales de los tiempos entre líneas.
        return rows
    }

    private fun timedRun(text: String, start: String, duration: String): SyllableRuns.TimedRun {
        val startMs = start.toLong()
        return SyllableRuns.TimedRun(
            startMs,
            startMs + duration.toLong(),
            LrcLyricsParser.decodeEntities(text),
        )
    }

    /** El cuerpo dentro de `<Lyric_1 LyricType="1">…</Lyric_1>`, ya sin escapes. */
    private fun lyricContent(raw: String): String = Content.find(raw)?.groupValues?.get(1)
        ?.replace("&quot;", "\"")
        ?.replace("&apos;", "'")
        ?.replace("&lt;", "<")
        ?.replace("&gt;", ">")
        ?.replace("&amp;", "&")
        ?: raw

    private val Line = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val PrefixWord = Regex("""\((\d+),(\d+)\)([^(]+)""")
    private val SuffixWord = Regex("""([^(]+)\((\d+),(\d+)\)""")
    private val Content = Regex(
        """<Lyric_1\s+LyricType="1">(.*?)</Lyric_1>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
}
