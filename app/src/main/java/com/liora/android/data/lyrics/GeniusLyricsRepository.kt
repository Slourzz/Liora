package com.liora.android.data.lyrics

import com.liora.android.data.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.TextNode
import java.net.URLEncoder
import java.util.Locale

/**
 * Letras raspadas de Genius: último recurso sin sincronizar.
 *
 * Genius no da marcas de tiempo, pero tiene un catálogo inmenso. Se busca
 * con la API pública de búsqueda múltiple (sin clave), se elige la mejor
 * candidata y se raspa su página: los contenedores `data-lyrics-container`
 * se limpian de cabeceras, publicidad y botones, conservando los encabezados
 * de sección (`[Verse 1]`) para una lectura bonita.
 *
 * El User-Agent no es un navegador a propósito. Genius está tras Cloudflare,
 * que desafía a un UA de navegador cuyo fingerprint TLS y cabeceras
 * `sec-ch-ua` no lo respaldan; un UA plano responde 200 con el JSON y el
 * HTML. Reclamar ser un navegador era lo que hacía que lo bloquearan.
 */
class GeniusLyricsRepository {

    suspend fun findLyrics(title: String, artist: String): ProviderLyricsAttempt =
        withContext(Dispatchers.IO) {
            val lines = scrapeLyrics(title, artist)
            ProviderLyricsAttempt(lines = lines.orEmpty(), reachable = lines != null)
        }

    private fun scrapeLyrics(title: String, artist: String): List<LyricLine>? {
        val cleanTitle = title.cleanQuery()
        val cleanArtist = artist.cleanQuery()

        // Si el título viene como "Artist - Title", sepáralo.
        val titleParts = if (cleanTitle.contains(TitleSeparator)) {
            cleanTitle.split(TitleSeparator, limit = 2)
        } else null

        val extractedTitle = when {
            titleParts != null && titleParts[0].trim().equals(cleanArtist, ignoreCase = true) ->
                titleParts[1].trim()
            titleParts != null && titleParts[1].trim().equals(cleanArtist, ignoreCase = true) ->
                titleParts[0].trim()
            titleParts != null && titleParts[0].isNotBlank() && titleParts[1].isNotBlank() ->
                titleParts[1].trim()
            else -> cleanTitle
        }

        val extractedArtist = when {
            titleParts != null && titleParts[0].trim().equals(cleanArtist, ignoreCase = true) ->
                cleanArtist
            titleParts != null && titleParts[1].trim().equals(cleanArtist, ignoreCase = true) ->
                cleanArtist
            titleParts != null && cleanArtist.isBlank() -> titleParts[0].trim()
            else -> cleanArtist
        }

        val titleWithoutBrackets = extractedTitle
            .replace(BracketedContent, " ")
            .replace(NonAlphanumeric, " ")
            .replace(Regex("\\s+"), " ")
            .trim()

        val searchAttempts = mutableListOf<SearchAttempt>()

        // 1. Artista extraído + título extraído
        if (extractedArtist.isNotBlank() && extractedTitle.isNotBlank()) {
            searchAttempts.add(
                SearchAttempt("$extractedArtist $extractedTitle".trim(), extractedTitle, extractedArtist),
            )
        }

        // 2. Artista extraído + título sin corchetes
        if (extractedArtist.isNotBlank() && titleWithoutBrackets.isNotBlank() && titleWithoutBrackets != extractedTitle) {
            searchAttempts.add(
                SearchAttempt("$extractedArtist $titleWithoutBrackets".trim(), titleWithoutBrackets, extractedArtist),
            )
        }

        // 3. Artista limpio + título limpio (por si el separador no era Artist - Title)
        if (cleanTitle != extractedTitle) {
            searchAttempts.add(SearchAttempt("$cleanArtist $cleanTitle".trim(), cleanTitle, cleanArtist))
            searchAttempts.add(SearchAttempt(cleanTitle, extractedTitle, extractedArtist))
        }

        // 4. Solo el título extraído, sin prefijo de artista
        if (titleWithoutBrackets.isNotBlank()) {
            searchAttempts.add(SearchAttempt(titleWithoutBrackets, titleWithoutBrackets, extractedArtist))
        } else if (extractedTitle.isNotBlank()) {
            searchAttempts.add(SearchAttempt(extractedTitle, extractedTitle, extractedArtist))
        }

        val distinctAttempts = searchAttempts.distinctBy { it.query }

        val songUrl = distinctAttempts.asSequence()
            .mapNotNull { attempt -> searchSongUrl(attempt.query, attempt.title, attempt.artist) }
            .firstOrNull() ?: return null

        val html = LyricsHttp.get(songUrl, userAgent = "Liora")
        if (html.isNullOrBlank()) return null

        val lines = parseHtml(html)
        if (lines.isNullOrEmpty()) return null
        return lines
    }

    /** Busca la canción en Genius y devuelve la URL de su página. */
    private fun searchSongUrl(query: String, targetTitle: String, targetArtist: String): String? {
        val url = "https://genius.com/api/search/multi?q=${URLEncoder.encode(query, "UTF-8")}"
        val responseBody = LyricsHttp.get(url, userAgent = "Liora") ?: return null

        return runCatching {
            val root = JSONObject(responseBody)
            val responseObj = root.optJSONObject("response") ?: return null
            val sections = responseObj.optJSONArray("sections") ?: return null

            val songSection = (0 until sections.length())
                .asSequence()
                .mapNotNull { sections.optJSONObject(it) }
                .firstOrNull { it.optString("type") == "song" } ?: return null

            val hits = songSection.optJSONArray("hits") ?: return null
            val candidates = (0 until hits.length())
                .mapNotNull { hits.optJSONObject(it)?.optJSONObject("result") }

            val best = bestMatch(candidates, targetTitle, targetArtist)
            best?.optString("url")?.takeIf(String::isNotBlank)
        }.getOrNull()
    }

    private fun bestMatch(
        candidates: List<JSONObject>,
        targetTitle: String,
        targetArtist: String,
    ): JSONObject? {
        if (candidates.isEmpty()) return null
        val normTitle = targetTitle.lowercase(Locale.ROOT)
        val normArtist = targetArtist.lowercase(Locale.ROOT)

        val scored = candidates.mapNotNull { item ->
            val title = item.optString("title").lowercase(Locale.ROOT)
            val artist = item.optString("artist_names").lowercase(Locale.ROOT)
            var score = 0

            val titleMatches = normTitle.isNotBlank() &&
                (title == normTitle || title.contains(normTitle) || normTitle.contains(title))
            val artistMatches = normArtist.isNotBlank() &&
                (artist == normArtist || artist.contains(normArtist) || normArtist.contains(artist))

            if (!titleMatches && !artistMatches) return@mapNotNull null

            if (title == normTitle) score += 50 else if (titleMatches) score += 25

            if (artistMatches) {
                if (artist == normArtist) score += 40 else score += 20
            }

            // Penaliza traducciones/instrumentales/reseñas salvo petición expresa.
            val path = item.optString("path")
            if (path.contains("translation", ignoreCase = true) && !normTitle.contains("translation")) score -= 30
            if (path.contains("türkçe", ignoreCase = true) || path.contains("polskie-tlumaczenie", ignoreCase = true)) score -= 40
            if (path.contains("tracklist", ignoreCase = true) || path.contains("album-art", ignoreCase = true)) score -= 50

            if (score <= 0) return@mapNotNull null

            item to score
        }
        return scored.maxByOrNull { it.second }?.first
    }

    /**
     * Lee la letra de la página de Genius con Jsoup, conservando estrofas y
     * encabezados de sección.
     */
    private fun parseHtml(html: String): List<LyricLine>? = runCatching {
        val doc = Jsoup.parse(html)

        // Genius moderno usa data-lyrics-container="true"; las páginas viejas, div.lyrics
        var containers = doc.select("div[data-lyrics-container=true]")
        if (containers.isEmpty()) {
            containers = doc.select("div.lyrics")
        }
        if (containers.isEmpty()) return null

        val fullTextBuilder = StringBuilder()

        for (container in containers) {
            // Quita cabeceras, colaboradores, enlaces de traducción, botones, anuncios
            container.select(
                "[data-exclude-from-selection=true], " +
                    ".LyricsHeader__Container, " +
                    ".SongBioPreview__Container, " +
                    ".InreadAd__Container, " +
                    "button, " +
                    "script, " +
                    "style",
            ).remove()

            // Convierte <br> en saltos de línea explícitos antes de extraer el texto
            container.select("br").forEach { it.replaceWith(TextNode("\n")) }
            container.select("p").forEach { it.prepend("\n") }

            val text = container.wholeText()
            if (text.isNotBlank()) {
                fullTextBuilder.append(text).append("\n")
            }
        }

        val rawLyrics = fullTextBuilder.toString()
        if (rawLyrics.isBlank()) return null

        val cleaned = stripArtifacts(rawLyrics)
        textToLyricLines(cleaned).takeIf { it.isNotEmpty() }
    }.getOrNull()

    /**
     * Artefactos típicos del scraping de Genius: inserciones "You might also
     * like", el "Embed" final y espacios unicode invisibles.
     */
    private fun stripArtifacts(raw: String): String = raw
        .replace('\u00A0', ' ')
        .replace('\u200B', ' ')
        .replace('\uFEFF', ' ')
        .replace(YouMightAlsoLike, "")
        .trim()
        .replace(TrailingEmbed, "")
        .trim()

    /** Convierte el texto limpio en líneas, conservando los huecos entre estrofas. */
    private fun textToLyricLines(text: String): List<LyricLine> {
        val lines = text.lines()
        val result = mutableListOf<LyricLine>()
        var lastWasGap = false

        for (rawLine in lines) {
            val line = rawLine.trim().replace(TrailingEmbed, "").trim()
            if (line.isEmpty()) {
                if (!lastWasGap && result.isNotEmpty()) {
                    result.add(LyricLine(text = "", startMs = 0L, endMs = 0L))
                    lastWasGap = true
                }
            } else {
                result.add(LyricLine(text = line, startMs = 0L, endMs = 0L))
                lastWasGap = false
            }
        }

        // Quita huecos al principio y al final
        while (result.isNotEmpty() && result.first().text.isEmpty()) result.removeAt(0)
        while (result.isNotEmpty() && result.last().text.isEmpty()) result.removeAt(result.lastIndex)

        return result
    }

    private fun String.cleanQuery(): String {
        var cleaned = this
            .replace(DecorativeChars, " ")
            .replace(Noise, " ")
            .replace(ProducerTags, " ")
            .substringBefore(" | ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.ifBlank { this.trim() }
    }

    private data class SearchAttempt(
        val query: String,
        val title: String,
        val artist: String,
    )

    private companion object {
        val TitleSeparator by lazy { Regex("""\s*[-–—:]\s*""") }
        val DecorativeChars by lazy { Regex("""[♪♫★☆【】《》「」~_]""") }
        val ProducerTags by lazy { Regex("""(?i)\b(?:prod(?:uced)?\.?(?:\s+by)?)\s+.*$""") }
        val Noise by lazy {
            Regex(
                """\s*[(\[]\s*(?:from|feat\.?|ft\.?|featuring|with|prod\.?|produced by|official|lyrical|video|audio|remix|music video|visualizer|mv|hd|4k|hq|full song)[^)\]]*[)\]]|""" +
                    """\s*\b(?:official\s+(?:music\s+)?(?:video|audio)|lyrical(?:\s+video)?|full\s+song|4k\s+video|hd\s+video|music\s+video)\b""",
                RegexOption.IGNORE_CASE,
            )
        }
        val BracketedContent by lazy { Regex("""\s*[\(\[].*?[\)\]]""") }
        val NonAlphanumeric by lazy { Regex("[^\\p{L}\\p{N}\\s]") }
        val YouMightAlsoLike by lazy { Regex("""\d*You might also like""", RegexOption.IGNORE_CASE) }
        val TrailingEmbed by lazy { Regex("""\d*Embed\s*$""", RegexOption.IGNORE_CASE) }

        // El mismo User-Agent plano que usa LyricsHttp; Genius bloquea a los
        // que reclaman ser un navegador, no a este.
        val UserAgent get() = LyricsHttp.UserAgent
    }
}
