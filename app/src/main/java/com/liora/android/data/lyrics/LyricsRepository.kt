package com.liora.android.data.lyrics

import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resultado de buscar la letra de una canción: las líneas y si algún
 * proveedor confirmó el resultado. `reachable = false` significa "sin red":
 * no se puede afirmar que la canción no tenga letra, así que no se cachea
 * el fracaso y se reintenta en la siguiente reproducción.
 */
data class LyricsAttempt(
    val lines: List<LyricLine> = emptyList(),
    val reachable: Boolean = false,
    /** Verdadero si la letra trae tiempos por palabra. */
    val hasWordTiming: Boolean = false,
    /** Nombre visible del proveedor ganador, para la atribución. */
    val providerName: String? = null,
)

/**
 * Orquestación de proveedores de letra, en el orden de BitChord:
 * Apple Music (TTML con sílabas) → LRCLIB → KuGou → Megalobiz → Genius.
 *
 * La regla de duración de BitChord vive aquí: Apple solo manda si su_trackId
 * coincide con la canción que suena (su endpoint casa por id, no por
 * búsqueda). LRCLIB y QQ usan la duración para desambiguar; KuGou la usa
 * como tolerancia; Megalobiz y Genius no la tienen.
 *
 * Rescate por sílabas: si lo que hay es una letra sin palabras (LRC por
 * línea), se pregunta a QQ Music — el mejor proveedor gratuito por sílabas —
 * y solo se la queda si trae `words` de verdad. Nunca se sustituye una
 * sincronización por línea buena por una por sílabas mala sin esa prueba.
 */
class LyricsRepository(
    private val apple: AppleMusicLyricsRepository,
    private val lrcLib: LrcLibLyricsRepository = LrcLibLyricsRepository(),
    private val kuGou: KuGouLyricsRepository = KuGouLyricsRepository(),
    private val megalobiz: MegalobizLyricsRepository = MegalobizLyricsRepository(),
    private val qqMusic: QqMusicLyricsRepository = QqMusicLyricsRepository(),
    private val genius: GeniusLyricsRepository = GeniusLyricsRepository(),
) {

    suspend fun findLyrics(
        song: Song,
        preferredTrackId: String? = null,
        forcedProviderId: String? = null,
        excludeProviderId: String? = null,
        excludeProviderIds: Set<String> = emptySet(),
    ): LyricsAttempt = withContext(Dispatchers.IO) {
        // Fuente elegida por el usuario («Cambiar fuente»): se pregunta SOLO a
        // ese proveedor, sin cascada ni rescate QQ, para que lo que ve la
        // atribución sea exactamente lo que se pidió.
        if (forcedProviderId != null) {
            return@withContext findForced(song, preferredTrackId, forcedProviderId)
        }
        val excluded = buildSet {
            addAll(excludeProviderIds)
            excludeProviderId?.let(::add)
        }
        val appleAttempt = if (ProviderAppleMusic in excluded) {
            AppleLyricsAttempt(lines = emptyList(), reachable = false)
        } else {
            apple.findLyrics(song, preferredTrackId)
        }
        if (appleAttempt.lines.isNotEmpty()) {
            // TTML con sílabas: el mejor resultado posible; si Apple solo trae
            // líneas, [finish] intenta primero el rescate QQ por sílabas.
            return@withContext finish(
                lines = appleAttempt.lines,
                reachable = appleAttempt.reachable,
                song = song,
                providerName = "Apple Music",
                excludedProviderIds = excluded,
            )
        }

        var reachable = appleAttempt.reachable

        val lrcLibAttempt = if (ProviderLrcLib in excluded) {
            ProviderLyricsAttempt(lines = emptyList(), reachable = false)
        } else {
            lrcLib.findLyrics(song.title, song.artist, song.duration)
        }
        reachable = reachable || lrcLibAttempt.reachable
        if (lrcLibAttempt.lines.isNotEmpty()) {
            return@withContext finish(
                lines = lrcLibAttempt.lines,
                reachable = reachable,
                song = song,
                providerName = "LRCLIB",
                excludedProviderIds = excluded,
            )
        }

        val kuGouAttempt = if (ProviderKuGou in excluded) {
            ProviderLyricsAttempt(lines = emptyList(), reachable = false)
        } else {
            kuGou.findLyrics(
                title = song.title,
                artist = song.artist,
                durationMs = song.duration,
                album = song.album,
            )
        }
        reachable = reachable || kuGouAttempt.reachable
        if (kuGouAttempt.lines.isNotEmpty()) {
            return@withContext finish(
                lines = kuGouAttempt.lines,
                reachable = reachable,
                song = song,
                providerName = "KuGou",
                excludedProviderIds = excluded,
            )
        }

        val megalobizAttempt = if (ProviderMegalobiz in excluded) {
            ProviderLyricsAttempt(lines = emptyList(), reachable = false)
        } else {
            megalobiz.findLyrics(song.title, song.artist)
        }
        reachable = reachable || megalobizAttempt.reachable
        if (megalobizAttempt.lines.isNotEmpty()) {
            return@withContext finish(
                lines = megalobizAttempt.lines,
                reachable = reachable,
                song = song,
                providerName = "Megalobiz",
                excludedProviderIds = excluded,
            )
        }

        val geniusAttempt = if (ProviderGenius in excluded) {
            ProviderLyricsAttempt(lines = emptyList(), reachable = false)
        } else {
            genius.findLyrics(song.title, song.artist)
        }
        reachable = reachable || geniusAttempt.reachable
        if (geniusAttempt.lines.isNotEmpty()) {
            return@withContext LyricsAttempt(
                lines = geniusAttempt.lines,
                reachable = reachable,
                hasWordTiming = false,
                providerName = "Genius",
            )
        }

        LyricsAttempt(lines = emptyList(), reachable = reachable)
    }

    /**
     * Busca la letra en UN solo proveedor (el elegido en «Cambiar fuente» o la
     * sonda de disponibilidad): sin cascada ni rescate QQ.
     */
    suspend fun findFromProvider(
        song: Song,
        providerId: String,
        preferredTrackId: String? = null,
    ): LyricsAttempt = withContext(Dispatchers.IO) {
        findForced(song, preferredTrackId, providerId)
    }

    /**
     * Busca la letra en UN solo proveedor (el elegido en «Cambiar fuente»).
     * Igual que la cascada, pero sin saltar al siguiente si este no la tiene:
     * vacío con `reachable` verdadero significa «este proveedor no la tiene».
     */
    private suspend fun findForced(
        song: Song,
        preferredTrackId: String?,
        providerId: String,
    ): LyricsAttempt = when (providerId) {
        ProviderAppleMusic -> {
            val attempt = apple.findLyrics(song, preferredTrackId)
            LyricsAttempt(
                lines = attempt.lines,
                reachable = attempt.reachable,
                hasWordTiming = attempt.lines.hasWordTiming(),
                providerName = "Apple Music",
            )
        }
        ProviderLrcLib -> {
            val attempt = lrcLib.findLyrics(song.title, song.artist, song.duration)
            LyricsAttempt(
                lines = attempt.lines,
                reachable = attempt.reachable,
                hasWordTiming = attempt.lines.hasWordTiming(),
                providerName = "LRCLIB",
            )
        }
        ProviderKuGou -> {
            val attempt = kuGou.findLyrics(
                title = song.title,
                artist = song.artist,
                durationMs = song.duration,
                album = song.album,
            )
            LyricsAttempt(
                lines = attempt.lines,
                reachable = attempt.reachable,
                hasWordTiming = attempt.lines.hasWordTiming(),
                providerName = "KuGou",
            )
        }
        ProviderQqMusic -> {
            val attempt = qqMusic.findLyrics(song.title, song.artist, song.duration)
            LyricsAttempt(
                lines = attempt.lines,
                reachable = attempt.reachable,
                hasWordTiming = attempt.lines.hasWordTiming(),
                providerName = "QQ Music",
            )
        }
        ProviderMegalobiz -> {
            val attempt = megalobiz.findLyrics(song.title, song.artist)
            LyricsAttempt(
                lines = attempt.lines,
                reachable = attempt.reachable,
                hasWordTiming = false,
                providerName = "Megalobiz",
            )
        }
        ProviderGenius -> {
            val attempt = genius.findLyrics(song.title, song.artist)
            LyricsAttempt(
                lines = attempt.lines,
                reachable = attempt.reachable,
                hasWordTiming = false,
                providerName = "Genius",
            )
        }
        // Id desconocido (p. ej. una fuente de la UI sin repositorio real):
        // no se inventa nada; se responde vacío y alcanzable.
        else -> LyricsAttempt(lines = emptyList(), reachable = true)
    }

    /**
     * Cierra una línea sincronizada: si no trae palabras, se intenta el
     * rescate QQ por sílabas y solo se acepta si las trae de verdad.
     */
    private suspend fun finish(
        lines: List<LyricLine>,
        reachable: Boolean,
        song: Song,
        providerName: String,
        excludedProviderIds: Set<String> = emptySet(),
    ): LyricsAttempt {
        if (lines.hasWordTiming()) {
            return LyricsAttempt(
                lines = lines,
                reachable = reachable,
                hasWordTiming = true,
                providerName = providerName,
            )
        }
        // QQ ya fue el proveedor probado (y falló): no se repite su petición.
        if (ProviderQqMusic in excludedProviderIds) {
            return LyricsAttempt(
                lines = lines,
                reachable = reachable,
                hasWordTiming = false,
                providerName = providerName,
            )
        }
        val rescued = qqMusic.findLyrics(song.title, song.artist, song.duration)
        val rescuedLines = rescued.lines
        return if (rescuedLines.isNotEmpty() && rescuedLines.hasWordTiming()) {
            LyricsAttempt(
                lines = rescuedLines,
                reachable = reachable || rescued.reachable,
                hasWordTiming = true,
                providerName = "QQ Music",
            )
        } else {
            LyricsAttempt(
                lines = lines,
                reachable = reachable || rescued.reachable,
                hasWordTiming = false,
                providerName = providerName,
            )
        }
    }

    private fun List<LyricLine>.hasWordTiming(): Boolean =
        any { line -> line.words.isNotEmpty() }

    companion object {
        /** Ids estables de proveedor: los mismos que usa la UI («Cambiar fuente»). */
        const val ProviderAppleMusic = "apple_music"
        const val ProviderLrcLib = "lrclib"
        const val ProviderKuGou = "kugou"
        const val ProviderQqMusic = "qq_music"
        const val ProviderMegalobiz = "megalobiz"
        const val ProviderGenius = "genius"
    }
}
