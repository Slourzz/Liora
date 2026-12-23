package com.liora.android.data.lyrics

import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.LyricWord

/**
 * Lo que todos los formatos por sílabas comparten.
 *
 * Cada formato que temporiza sílabas dice cuáles van juntas de la misma
 * manera: dejando fuera el espacio. `e` seguida de `nough ` es una palabra
 * partida en dos; un tramo en blanco —un espacio suelto, o la marca final de
 * una línea A2— cierra la palabra que se lleva en la mano. Sin espacios en
 * ningún tramo, cada tramo es su propia palabra: es lo que hacía hasta ahora y
 * lo que hay que seguir haciendo con Han/kana/tai, que se escriben sin
 * espacios (pegarlos convertiría la línea entera en una sola palabra).
 *
 * El resultado usa los `partOfWord`/`joinWithNext` de [LyricWord]: el motor de
 * Liora ya sabe pintar sílabas pegadas.
 */
internal object SyllableRuns {

    /** Un tramo con su tiempo tal como lo escribió la fuente, espacios incluidos. */
    internal data class TimedRun(val startMs: Long, val endMs: Long, val raw: String)

    /** Pega tramos en palabras; al final cada `LyricWord` es una palabra. */
    fun wordsFromRuns(runs: List<TimedRun>): List<LyricWord> {
        val glue = runs.any { run -> run.raw.any(Char::isWhitespace) }
        if (!glue) {
            return runs.mapNotNull { run ->
                val text = run.raw.trim()
                if (text.isEmpty()) null else LyricWord(text, run.startMs, maxOf(run.startMs, run.endMs))
            }
        }

        val out = ArrayList<LyricWord>()
        var current = StringBuilder()
        var start = 0L
        var end = 0L
        var syllables = 0

        fun flush() {
            if (current.isEmpty()) return
            val joined = syllables > 1
            out += LyricWord(
                text = current.toString(),
                startMs = start,
                endMs = maxOf(start, end),
                partOfWord = joined,
                joinWithPrevious = joined,
                joinWithNext = joined,
            )
            current = StringBuilder()
            syllables = 0
        }

        for (run in runs) {
            val content = run.raw.trim()
            if (content.isEmpty()) {
                flush()
                continue
            }
            val joins = current.isNotEmpty() && !run.raw.first().isWhitespace() &&
                !current.last().isUnspacedScript() && !content.first().isUnspacedScript()
            if (!joins) flush()
            if (current.isEmpty()) {
                start = run.startMs
                end = run.startMs
                syllables = 0
            }
            current.append(content)
            syllables++
            end = maxOf(end, maxOf(run.startMs, run.endMs))
        }
        flush()
        return out
    }

    /** Escrituras sin espacios entre palabras. */
    private fun Char.isUnspacedScript(): Boolean =
        this in '\u3400'..'\u9FFF' || // Han
            this in '\u3040'..'\u30FF' || // hiragana y katakana
            this in '\u3000'..'\u303F' || // puntuación CJK
            this in '\uFF00'..'\uFFEF' || // full-width
            this in '\u0E00'..'\u0E7F' // tailandés
}

/**
 * LRC de LRCLIB, KuGou y Megalobiz: `[mm:ss.xx]` por línea y, en las
 * versiones "enhanced" (A2), `<mm:ss.xx>` por palabra.
 *
 * Una marca sin palabras es un hueco instrumental: se conserva solo donde el
 * silencio es lo bastante largo para merecer verse, o al cierre. Sin marcas
 * en blanco al principio, la introducción se queda sin representar — LRC
 * empieza en la primera palabra cantada — así que si la primera llega tarde
 * se le da su hueco desde el cero.
 */
internal object LrcLyricsParser {

    /** Mínimo silencio para dibujar un hueco instrumental. */
    const val MinGapMs = 4_000L

    /** Lo que tarda en barrerse la última palabra si nadie dice cuándo acaba. */
    private const val TailMs = 800L

    fun parse(lrc: String): List<LyricLine> {
        val all = lrc.lineSequence().flatMap { line ->
            // `[00:12.00][00:45.00]Estribillo`: la misma línea cantada dos
            // veces, la forma comprimida de muchos archivos LRC.
            val stamps = generateSequence(LineStamp.find(line)) { previous ->
                LineStamp.find(line, previous.range.last + 1)?.takeIf {
                    line.substring(previous.range.last + 1, it.range.first).isBlank()
                }
            }.toList()
            if (stamps.isEmpty()) return@flatMap emptySequence()
            val body = line.substring(stamps.last().range.last + 1)
            val (text, opposite) = stripAlignmentMarker(body)
            stamps.asSequence().map { match ->
                val start = stampMs(match)
                val words = parseWordRuns(text)
                val textContent = text.replace(WordStamp, "").trim()
                LyricLine(
                    text = textContent,
                    startMs = start,
                    endMs = if (words.isEmpty()) start else maxOf(start, words.maxOf(LyricWord::endMs)),
                    words = words,
                    oppositeAligned = opposite,
                )
            }
        }.sortedBy { it.startMs }.toList()

        val kept = all.filterIndexed { index, line ->
            if (line.text.isNotEmpty()) return@filterIndexed true
            // Una marca final cierra la última línea: es el outro.
            val next = all.getOrNull(index + 1) ?: return@filterIndexed true
            next.startMs - line.startMs >= MinGapMs
        }

        // Nada representa la introducción en un LRC; su hueco va desde cero
        // cuando es lo bastante largo.
        val first = kept.firstOrNull() ?: return kept
        return if (first.text.isNotEmpty() && first.startMs >= MinGapMs) {
            listOf(LyricLine(text = "", startMs = 0L, endMs = 0L)) + kept
        } else {
            kept
        }
    }

    /** La línea A2: palabras con `<mm:ss.xx>`, cada una hasta que empieza la siguiente. */
    fun parseEnhanced(
        lrc: String,
        wordsAreWhole: Boolean = false,
    ): List<LyricLine> {
        val rows = lrc.lineSequence()
            .mapNotNull { line -> Line.matchEntire(line.trim()) }
            .map { match ->
                Row(
                    timeMs = stampMs(match.groupValues[1], match.groupValues[2], match.groupValues[3]),
                    words = Word.findAll(match.groupValues[4]).toList(),
                    plain = match.groupValues[4].trim(),
                )
            }
            .sortedBy { it.timeMs }
            .toList()
        if (rows.none { it.words.isNotEmpty() }) return emptyList()

        return rows.mapIndexedNotNull { index, row ->
            if (row.words.isEmpty()) {
                val text = decodeEntities(row.plain)
                if (text.isEmpty()) return@mapIndexedNotNull null
                return@mapIndexedNotNull LyricLine(text = text, startMs = row.timeMs, endMs = row.timeMs)
            }
            // La última palabra corre hasta la línea siguiente; sin siguiente,
            // hasta darle un compás para que el barrido se mueva.
            val lineEnd = rows.getOrNull(index + 1)?.timeMs ?: (stampMs(row.words.last()) + TailMs)
            val runs = row.words.mapIndexed { i, match ->
                val wordStart = stampMs(match)
                val wordEnd = row.words.getOrNull(i + 1)?.let { stampMs(it) } ?: lineEnd
                SyllableRuns.TimedRun(wordStart, wordEnd, decodeEntities(match.groupValues[4]))
            }
            val words = SyllableRuns.wordsFromRuns(runs)
            if (words.isEmpty()) return@mapIndexedNotNull null
            LyricLine(
                text = words.joinToString(" ") { it.text },
                startMs = minOf(row.timeMs, words.first().startMs),
                endMs = maxOf(words.maxOf(LyricWord::endMs), minOf(row.timeMs, words.first().startMs)),
                words = words,
            )
        }
    }

    /**
     * Las `<mm:ss.xx>` de una línea "enhanced", como palabras.
     *
     * Cada tramo acaba donde empieza el siguiente — incluida la marca de
     * cierre, que es la única que da fin a la última palabra. Un tramo sin
     * espacio detrás es una sílaba de una palabra que continúa. Vacío para
     * una línea plana, que es lo que mantiene honesto el "sin palabras".
     */
    private fun parseWordRuns(body: String): List<LyricWord> {
        val marks = WordStamp.findAll(body).toList()
        if (marks.isEmpty()) return emptyList()
        val runs = marks.mapIndexed { index, mark ->
            val until = marks.getOrNull(index + 1)?.range?.first ?: body.length
            stampMs(mark) to body.substring(mark.range.last + 1, until)
        }
        return SyllableRuns.wordsFromRuns(
            runs.mapIndexed { index, (startMs, text) ->
                SyllableRuns.TimedRun(
                    startMs,
                    runs.getOrNull(index + 1)?.first ?: startMs,
                    text,
                )
            },
        )
    }

    /**
     * Quita el marcador de alineación que escribe el A2 y devuelve el cuerpo
     * limpio con la alineación recuperada. El marcador es `<R>`: parece una
     * marca de palabra, pero no aparece en un A2 genuino.
     */
    private fun stripAlignmentMarker(body: String): Pair<String, Boolean> {
        if (body.startsWith(AlignmentMarker)) {
            return body.substringAfter(AlignmentMarker) to true
        }
        return body to false
    }

    private const val AlignmentMarker = "<R>"

    private data class Row(
        val timeMs: Long,
        val words: List<MatchResult>,
        val plain: String,
    )

    private fun stampMs(match: MatchResult): Long =
        stampMs(match.groupValues[1], match.groupValues[2], match.groupValues[3])

    private fun stampMs(minutes: String, seconds: String, fraction: String): Long {
        // Dos dígitos son centésimas; tres, milisegundos.
        val fractionMs = if (fraction.length == 3) fraction.toLong() else fraction.toLong() * 10
        return minutes.toLong() * 60_000 + seconds.toLong() * 1_000 + fractionMs
    }

    /** Entidades HTML que traen algunos proveedores (SimpMusic las trae escapadas). */
    fun decodeEntities(text: String): String {
        if ('&' !in text) return text
        return text
            .replace(Regex("&#x([0-9a-fA-F]+);")) { codePoint(it, 16) }
            .replace(Regex("&#(\\d+);")) { codePoint(it, 10) }
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            // Al final, para que `&amp;#x27;` no se decodifique dos veces.
            .replace("&amp;", "&")
    }

    private fun codePoint(match: MatchResult, radix: Int): String {
        val value = match.groupValues[1].toIntOrNull(radix)
        return if (value != null && Character.isValidCodePoint(value)) {
            String(Character.toChars(value))
        } else {
            match.value
        }
    }

    private val LineStamp = Regex("""\[(\d{1,2}):(\d{2})[.:](\d{2,3})]""")
    private val WordStamp = Regex("""<(\d{1,3}):(\d{2})[.:](\d{2,3})>""")
    private val Line = Regex("""^\[(\d{1,3}):(\d{2})[.:](\d{2,3})](.*)$""")
    private val Word = Regex("""<(\d{1,3}):(\d{2})[.:](\d{2,3})>([^<]*)""")
}
