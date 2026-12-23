package com.liora.android.data.lyrics

import com.liora.android.data.identification.SongIdentificationRepository
import com.liora.android.data.model.LyricsAttribution
import com.liora.android.data.model.LyricsResult
import com.liora.android.data.model.Song

/**
 * Encadena las fuentes de letras de Liora:
 *
 * 1. Spicy Lyrics, usando el id de Spotify de la canción o el que resuelve
 *    [SongIdentificationRepository] contra iTunes, ListenBrainz y MusicBrainz.
 * 2. Apple Music a través de Paxsenix, reutilizando el `trackId` de iTunes que
 *    ya haya verificado la identificación.
 *
 * Si la clave de Spicy no está configurada, ni siquiera se intenta identificar
 * la canción: se va directo a Apple Music, como antes.
 *
 * El resultado no se tira al terminar: se guarda con la propia pista (ver
 * [LyricsStore]) y a partir de ahí la canción ya se lo lleva encima. Una
 * pista se busca una sola vez: la segunda vez que suena, sus letras están
 * ahí y no se vuelve a preguntar a nadie.
 */
class LioraLyricsRepository(
    private val spicyLyrics: SpicyLyricsRepository,
    private val appleMusicLyrics: AppleMusicLyricsRepository,
    private val songIdentification: SongIdentificationRepository,
    private val store: LyricsStore,
    private val chainLyrics: LyricsRepository? = null,
) {

    /**
     * Lo que la pista ya lleva encima: sus letras guardadas, si las tiene.
     *
     * No toca la red: solo lee lo que hay en el disco. Es lo que permite
     * enseñar la letra al instante, sin el "Buscando letras…" de por medio.
     */
    suspend fun storedLyrics(song: Song): LyricsResult? {
        store.invalidateLegacyTranslations()
        return song.lyrics ?: store.read(song)
    }

    /** Cuántas pistas tienen ya sus letras guardadas. */
    suspend fun storedCount(): Int = store.count()

    /**
     * Borra las letras guardadas: la próxima vez que suene cada pista, sus
     * letras se vuelven a buscar.
     */
    suspend fun clearStored() = store.clear()

    /**
     * Las letras ya resueltas, con su traducción si la hay.
     *
     * Se guardan con la pista: la traducción viaja dentro de la letra y está
     * disponible la próxima vez, aunque no haya conexión.
     */
    suspend fun saveLyrics(song: Song, result: LyricsResult) {
        store.write(song, result)
    }

    /**
     * Las letras de [song] con su atribución, o el resultado vacío si ninguna
     * fuente las tiene. Nunca lanza.
     *
     * Si la pista ya las traía consigo, se devuelven tal cual. Si no, se
     * buscan y se guardan con ella para no volver a buscarlas.
     */
    suspend fun findLyrics(song: Song): LyricsResult = findLyrics(song, forcedProviderId = null)

    /**
     * Como [findLyrics], pero forzando UN proveedor («Cambiar fuente»).
     * Con forzado se ignora lo guardado y tampoco se guarda el resultado:
     * la letra automática de la pista no debe pisarse con la elección puntual.
     */
    suspend fun findLyrics(song: Song, forcedProviderId: String?): LyricsResult {
        if (forcedProviderId == null) {
            storedLyrics(song)?.let { return it }
        }

        val result = searchLyrics(song, forcedProviderId)
        // Solo se guarda lo que se pudo confirmar: un fallo de la red no
        // significa que la pista no tenga letra.
        // Con fuente forzada, si la letra vino de esa fuente no se guarda
        // (no pisa la automática); si vino del fallback, sí se guarda como
        // automática de la pista.
        val shouldStore = forcedProviderId == null || !result.fromUserSource
        if (shouldStore && result.confirmed) store.write(song, result.result)
        return result.result
    }

    /**
     * Comprobación en segundo plano de la comunidad de Spicy.
     *
     * Se lanza cuando la canción ya está sonando con sus letras puestas: no
     * toca lo que se está viendo ni muestra el estado de "Buscando letras…".
     * Si Spicy tiene una versión comunitaria se devuelve para sustituir la
     * actual; si no, se devuelve null y la letra que ya había se conserva.
     *
     * Si la identificación guardada no tiene id de Spotify, se fuerza una
     * segunda pasada para que un fallo antiguo no condene la pista para
     * siempre.
     */
    suspend fun verifyWithSpicy(song: Song): LyricsResult? {
        if (!spicyLyrics.isConfigured) return null

        val directSpotifyId = song.spotifyTrackId?.takeIf(String::isNotBlank)
        var identification = if (directSpotifyId == null) {
            songIdentification.identify(song)
        } else {
            null
        }

        if (directSpotifyId == null && identification?.spotifyTrackIds.isNullOrEmpty()) {
            identification = songIdentification.identify(song, refresh = true)
        }

        val spotifyIds = buildList {
            directSpotifyId?.let(::add)
            identification?.spotifyTrackIds?.let(::addAll)
        }.distinct()

        for (spotifyId in spotifyIds.take(MaxSpicyAttempts)) {
            val attempt = spicyLyrics.findLyrics(spotifyId, song.duration)
            attempt.result?.takeIf { it.lines.isNotEmpty() }?.let { return it }
        }
        return null
    }

    /**
     * La búsqueda de verdad, sin tocar lo guardado. Devuelve el resultado y si
     * es fiable: solo es fiable si alguna fuente respondió de verdad.
     */
    private suspend fun searchLyrics(song: Song, forcedProviderId: String? = null): SearchOutcome {
        val directSpotifyId = song.spotifyTrackId?.takeIf(String::isNotBlank)

        val identification = if (spicyLyrics.isConfigured && directSpotifyId == null) {
            songIdentification.identify(song)
        } else {
            null
        }

        val spotifyIds = buildList {
            directSpotifyId?.let(::add)
            identification?.spotifyTrackIds?.let(::addAll)
        }.distinct()

        var confirmed = false

        // «Cambiar fuente» con Spicy Lyrics: se pide primero a Spicy y,
        // si no tiene la letra, se pasa a las demás fuentes.
        if (forcedProviderId == "spicy") {
            if (spicyLyrics.isConfigured) {
                for (spotifyId in spotifyIds.take(MaxSpicyAttempts)) {
                    val attempt = spicyLyrics.findLyrics(spotifyId, song.duration)
                    if (attempt.reachable) confirmed = true
                    attempt.result?.let { return SearchOutcome(it, confirmed) }
                }
            }
            // Spicy no la tiene: se busca en el resto (sin Spicy).
            return searchLyricsWithoutSpicy(
                song = song,
                identification = identification,
                confirmed = confirmed,
                forcedProviderId = forcedProviderId,
            )
        }

        if (forcedProviderId != null) {
            // Primero el proveedor elegido; si no tiene la letra, se pasa
            // a la cascada automática sin repetir la petición a ese proveedor.
            val forced = chainLyrics?.findLyrics(
                song = song,
                preferredTrackId = identification?.itunesTrackId,
                forcedProviderId = forcedProviderId,
            )
            if (forced != null && forced.reachable) confirmed = true
            if (forced != null && forced.lines.isNotEmpty()) {
                return SearchOutcome(
                    result = LyricsResult(
                        lines = forced.lines,
                        attribution = LyricsAttribution(
                            providerName = forced.providerName ?: forcedProviderId,
                        ),
                    ),
                    confirmed = confirmed,
                )
            }
            return searchLyricsWithoutSpicy(
                song = song,
                identification = identification,
                confirmed = confirmed,
                forcedProviderId = forcedProviderId,
            )
        }

        if (spicyLyrics.isConfigured) {
            // ListenBrainz puede devolver varias ediciones de la misma
            // grabación; se prueban unas pocas por si alguna no tiene sync.
            for (spotifyId in spotifyIds.take(MaxSpicyAttempts)) {
                val attempt = spicyLyrics.findLyrics(spotifyId, song.duration)
                if (attempt.reachable) confirmed = true
                attempt.result?.let { return SearchOutcome(it, confirmed) }
            }
        }

        val apple = appleMusicLyrics.findLyrics(
            song = song,
            preferredTrackId = identification?.itunesTrackId,
        )
        if (apple.reachable) confirmed = true

        if (apple.lines.isNotEmpty()) {
            return SearchOutcome(
                result = LyricsResult(
                    lines = apple.lines,
                    attribution = LyricsAttribution(providerName = "Apple Music"),
                ),
                confirmed = confirmed,
            )
        }

        // Apple no tenía la letra (o no hubo red): entra la cadena
        // LRCLIB → KuGou → Megalobiz → Genius, con rescate por sílabas de
        // QQ Music. La cadena vuelve a probar Apple primero y reutiliza la
        // caché TTML del disco, así que este segundo paso es barato.
        val chain = chainLyrics?.findLyrics(
            song = song,
            preferredTrackId = identification?.itunesTrackId,
        )
        if (chain != null) {
            if (chain.reachable) confirmed = true
            if (chain.lines.isNotEmpty()) {
                return SearchOutcome(
                    result = LyricsResult(
                        lines = chain.lines,
                        attribution = LyricsAttribution(
                            providerName = chain.providerName ?: "LRCLIB",
                        ),
                    ),
                    confirmed = confirmed,
                )
            }
        }

        return SearchOutcome(LyricsResult(), confirmed, fromUserSource = forcedProviderId == null)
    }

    /**
     * Cascada automática sin Spicy: Apple Music → cadena LRCLIB/KuGou/
     * Megalobiz/Genius (con rescate QQ). [excludeProviderId] evita repetir
     * la petición al proveedor ya probado y fallido. Siempre marca
     * `fromUserSource = false`: si aquí hay letra, vino del fallback.
     */
    private suspend fun searchLyricsWithoutSpicy(
        song: Song,
        identification: com.liora.android.data.identification.SongIdentification?,
        confirmed: Boolean,
        forcedProviderId: String?,
    ): SearchOutcome {
        var reachableConfirmed = confirmed
        val excluded = forcedProviderId

        fun LyricsResult.withProvider(name: String): LyricsResult =
            copy(attribution = LyricsAttribution(providerName = name))

        if (excluded != LyricsRepository.ProviderAppleMusic) {
            val apple = appleMusicLyrics.findLyrics(
                song = song,
                preferredTrackId = identification?.itunesTrackId,
            )
            if (apple.reachable) reachableConfirmed = true
            if (apple.lines.isNotEmpty()) {
                return SearchOutcome(
                    result = LyricsResult(lines = apple.lines)
                        .withProvider("Apple Music"),
                    confirmed = reachableConfirmed,
                    fromUserSource = false,
                )
            }
        }

        val chain = chainLyrics?.findLyrics(
            song = song,
            preferredTrackId = identification?.itunesTrackId,
            excludeProviderId = excluded,
        )
        if (chain != null) {
            if (chain.reachable) reachableConfirmed = true
            if (chain.lines.isNotEmpty()) {
                return SearchOutcome(
                    result = LyricsResult(lines = chain.lines)
                        .withProvider(chain.providerName ?: "LRCLIB"),
                    confirmed = reachableConfirmed,
                    fromUserSource = false,
                )
            }
        }

        return SearchOutcome(
            result = LyricsResult(),
            confirmed = reachableConfirmed,
            fromUserSource = false,
        )
    }

    /** El resultado de la búsqueda y si se puede dar por bueno. */
    private data class SearchOutcome(
        val result: LyricsResult,
        /** Verdadero si alguna fuente respondió: el "no hay letra" es real. */
        val confirmed: Boolean,
        /** Verdadero si la letra vino de la fuente elegida por el usuario. */
        val fromUserSource: Boolean = true,
    )

    private companion object {
        const val MaxSpicyAttempts = 3
    }
}
