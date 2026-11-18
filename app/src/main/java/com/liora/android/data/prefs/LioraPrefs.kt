package com.liora.android.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.liora.android.data.downloads.DownloadKind
import com.liora.android.data.downloads.providerTrackJson
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.downloads.DownloadedCollection
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.providerTrackFromJson
import com.liora.android.data.downloads.providerTracksFromJson
import com.liora.android.data.downloads.providerTracksJson
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.data.lyrics.TranslationLanguages
import org.json.JSONArray
import org.json.JSONObject

/**
 * Preferencias locales de Liora (SharedPreferences, sin dependencias extra).
 */
class LioraPrefs(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("liora_settings", Context.MODE_PRIVATE)

    /**
     * Estilo visual de Liora: Material You, Dinámico (colores de la portada) o
     * Glass (cristal líquido). Solo uno puede estar activo a la vez.
     *
     * El antiguo interruptor de Liquid Glass se migra aquí: quien lo tuviera
     * activado pasa a [AppStyle.Glass] y quien no, a [AppStyle.Material].
     */
    var appStyle: AppStyle
        get() {
            val saved = prefs.getString(KEY_APP_STYLE, null)
            AppStyle.entries.firstOrNull { it.name == saved }?.let { return it }
            return if (prefs.getBoolean(KEY_LIQUID_GLASS, true)) {
                AppStyle.Glass
            } else {
                AppStyle.Material
            }
        }
        set(value) = prefs.edit().putString(KEY_APP_STYLE, value.name).apply()

    /** Activa el ensanchamiento estéreo psicoacústico del reproductor. */
    var spatialAudio: Boolean
        get() = prefs.getBoolean(KEY_SPATIAL_AUDIO, false)
        set(value) = prefs.edit().putBoolean(KEY_SPATIAL_AUDIO, value).apply()

    /**
     * Observa cambios del efecto espacial para aplicarlos al reproductor sin
     * recrear ExoPlayer ni interrumpir la pista actual.
     */
    fun watchSpatialAudio(onChange: (Boolean) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_SPATIAL_AUDIO) onChange(spatialAudio)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /**
     * AutoMix calcula la transición a partir de la cola de A y la cabecera de B
     * y la reproduce con un motor PCM propio. Desactivado por defecto: en
     * teléfonos lentos puede provocar cortes mientras prepara el cruce.
     */
    var autoMix: Boolean
        get() = prefs.getBoolean(KEY_AUTO_MIX, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_MIX, value).apply()

    /**
     * Observa AutoMix para activarlo o desactivarlo en caliente, sin recrear
     * el reproductor ni la sesión.
     */
    fun watchAutoMix(onChange: (Boolean) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_AUTO_MIX) onChange(autoMix)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Tema de la app: claro, oscuro o el que tenga el teléfono. */
    var appThemeMode: AppThemeMode
        get() {
            val saved = prefs.getString(KEY_APP_THEME_MODE, null)
            return AppThemeMode.entries.firstOrNull { it.name == saved } ?: AppThemeMode.System
        }
        set(value) = prefs.edit().putString(KEY_APP_THEME_MODE, value.name).apply()

    /** Fondo del reproductor completo: el campo vivo de kawarp o un color. */
    var playerBackground: PlayerBackground
        get() {
            val saved = prefs.getString(KEY_PLAYER_BACKGROUND, null)
            return PlayerBackground.entries.firstOrNull { it.name == saved }
                ?: PlayerBackground.Kawarp
        }
        set(value) = prefs.edit().putString(KEY_PLAYER_BACKGROUND, value.name).apply()

    /** Alterna entre la portada cuadrada y el diseño panorámico del reproductor. */
    var playerFullBleedArtwork: Boolean
        get() = prefs.getBoolean(KEY_PLAYER_FULL_BLEED_ARTWORK, true)
        set(value) = prefs.edit().putBoolean(KEY_PLAYER_FULL_BLEED_ARTWORK, value).apply()

    /**
     * Modo de lectura de las letras.
     *
     * En [wordByWord] cada palabra se enciende cuando empieza su tiempo; si la
     * fuente solo trae tiempos por línea, Lyra cae sola al modo por línea.
     */
    var lyricsWordByWord: Boolean
        get() = prefs.getBoolean(KEY_LYRICS_WORD_BY_WORD, true)
        set(value) = prefs.edit().putBoolean(KEY_LYRICS_WORD_BY_WORD, value).apply()

    /**
     * Nivel de animación de las letras de Lyra.
     *
     * - [LyricAnimationLevel.Simple]: letras planas ligadas a la línea y puntos
     *   de espera de AMLL (respiración y encendido secuencial).
     * - [LyricAnimationLevel.Normal]: palabra a palabra con muelle, tal como
     *   está desde que existe Lyra.
     * - [LyricAnimationLevel.Exaggerated]: motora de spicy-lyrics recreada con
     *   primitivas nativas: muestreo por letras, splits que se abren con física
     *   y brillo sobre la palabra que suena.
     */
    var lyricsAnimationLevel: LyricAnimationLevel
        get() {
            val saved = prefs.getString(KEY_LYRICS_ANIMATION_LEVEL, null)
            return LyricAnimationLevel.entries.firstOrNull { it.name == saved }
                ?: LyricAnimationLevel.Normal
        }
        set(value) = prefs.edit().putString(KEY_LYRICS_ANIMATION_LEVEL, value.name).apply()

    /** Muestra la romanización bajo la letra original cuando la fuente la trae. */
    var lyricsShowRomanization: Boolean
        get() = prefs.getBoolean(KEY_LYRICS_SHOW_ROMANIZATION, false)
        set(value) = prefs.edit().putBoolean(KEY_LYRICS_SHOW_ROMANIZATION, value).apply()

    /** Muestra la traducción bajo la letra original cuando la fuente la trae. */
    var lyricsShowTranslation: Boolean
        get() = prefs.getBoolean(KEY_LYRICS_SHOW_TRANSLATION, false)
        set(value) = prefs.edit().putBoolean(KEY_LYRICS_SHOW_TRANSLATION, value).apply()

    /**
     * Idioma al que se traduce la letra en el teléfono cuando la fuente no trae
     * traducción.
     *
     * Ahora es el de la app, el español. Cuando llegue el selector global de
     * idioma de Liora, será ese selector quien lo sincronice con aquí.
     */
    var lyricsTranslationLanguage: String
        get() = prefs.getString(
            KEY_LYRICS_TRANSLATION_LANGUAGE,
            TranslationLanguages.DEFAULT,
        ) ?: TranslationLanguages.DEFAULT
        set(value) = prefs.edit()
            .putString(KEY_LYRICS_TRANSLATION_LANGUAGE, value)
            .apply()

    /**
     * Carpetas de audio que Liora no debe mostrar ni reproducir. Se guardan por
     * ruta completa para que dos carpetas con el mismo nombre no se confundan.
     */
    var excludedFolders: Set<String>
        get() = prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, value).apply()

    /**
     * Cuando está activo, Liora oculta los sonidos del sistema (alarmas,
     * timbres y avisos) que se cuelan en la biblioteca del teléfono.
     */
    var filterSystemSounds: Boolean
        get() = prefs.getBoolean(KEY_FILTER_SYSTEM_SOUNDS, true)
        set(value) = prefs.edit().putBoolean(KEY_FILTER_SYSTEM_SOUNDS, value).apply()

    /**
     * Tamaño máximo de la caché de reproducción en MB. 0 la desactiva; al bajar
     * el límite se borran primero los archivos más viejos.
     */
    var cacheMaxMb: Int
        get() = prefs.getInt(KEY_CACHE_MAX_MB, DEFAULT_CACHE_MB)
        set(value) = prefs.edit().putInt(KEY_CACHE_MAX_MB, value).apply()

    /** Identificador de la última canción reproducida (0 = ninguna). */
    val lastSongId: Long
        get() = prefs.getLong(KEY_LAST_SONG_ID, 0L)

    /** Posición en la que se quedó esa canción, en milisegundos. */
    val lastPositionMs: Long
        get() = prefs.getLong(KEY_LAST_POSITION_MS, 0L)

    /** Si la última sesión estaba sonando, para reanudarla tal cual. */
    val lastPlaying: Boolean
        get() = prefs.getBoolean(KEY_LAST_PLAYING, false)

    /**
     * La cola local (ids de MediaStore) que se estaba recorriendo.
     *
     * Sin esto, al reabrir la app solo se sabía qué canción sonaba y se
     * reconstruía desde la biblioteca entera: una playlist terminaba sonando
     * con canciones que no eran suyas. Guardar el orden exacto evita eso.
     */
    val lastLocalQueue: List<Long>
        get() {
            val raw = prefs.getString(KEY_LAST_LOCAL_QUEUE, null) ?: return emptyList()
            return runCatching {
                val array = JSONArray(raw)
                List(array.length()) { index -> array.getLong(index) }
            }.getOrDefault(emptyList())
        }

    /** Índice de la canción actual dentro de [lastLocalQueue]. */
    val lastLocalQueueIndex: Int
        get() = prefs.getInt(KEY_LAST_LOCAL_QUEUE_INDEX, -1)

    /**
     * La pista de un proveedor que estaba sonando.
     *
     * Las canciones locales se reconocen por [lastSongId]; las de YouTube
     * Music no tienen un id numérico, así que se guarda su ficha completa y se
     * vuelve a resolver la fuente temporal al abrir la app.
     */
    val lastProviderTrack: ProviderTrack?
        get() = providerTrackFromJson(prefs.getString(KEY_LAST_PROVIDER_TRACK, null))

    /**
     * La lista de proveedor que se estaba recorriendo, si la había.
     *
     * Se guarda junto a la pista actual para que, al reabrir la app, un álbum
     * de YouTube Music siga avanzando pista a pista en vez de quedarse en la
     * canción que sonaba.
     */
    val lastProviderQueue: List<ProviderTrack>
        get() = providerTracksFromJson(prefs.getString(KEY_LAST_PROVIDER_QUEUE, null))

    /** Índice de la pista actual dentro de [lastProviderQueue]. */
    val lastProviderQueueIndex: Int
        get() = prefs.getInt(KEY_LAST_PROVIDER_QUEUE_INDEX, -1)

    /**
     * La playlist mixta que se estaba recorriendo, si la había.
     *
     * Cada pista se guarda con su ficha completa (y con su archivo local si ya
     * estaba descargado), así que al reabrir la app se conserva el orden entre
     * canciones del teléfono y pistas de YouTube Music.
     */
    val lastMixedQueue: List<PlaylistTrack>
        get() = playlistTracksFromJson(prefs.getString(KEY_LAST_MIXED_QUEUE, null).orEmpty())

    /** Índice de la pista actual dentro de [lastMixedQueue]. */
    val lastMixedQueueIndex: Int
        get() = prefs.getInt(KEY_LAST_MIXED_QUEUE_INDEX, -1)

    /**
     * Los repositorios de extensiones que el usuario ha añadido.
     *
     * Cada entrada es la dirección https del `registry.json` de un repositorio
     * externo. Es lo único que Liora guarda de ellos: el registro y los
     * paquetes se descargan cuando hacen falta.
     */
    var extensionRepositories: List<String>
        get() = prefs.getStringSet(KEY_EXTENSION_REPOSITORIES, emptySet()).orEmpty().toList()
        set(value) = prefs.edit()
            .putStringSet(KEY_EXTENSION_REPOSITORIES, value.toSet())
            .apply()

    /**
     * Las extensiones que están desactivadas.
     *
     * Una extensión desactivada sigue instalada (su código y sus ajustes se
     * conservan) pero no aporta ningún proveedor a Liora.
     */
    var disabledExtensions: Set<String>
        get() = prefs.getStringSet(KEY_DISABLED_EXTENSIONS, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit()
            .putStringSet(KEY_DISABLED_EXTENSIONS, value.toSet())
            .apply()

    /**
     * Los ajustes que el usuario ha puesto a cada extension.
     *
     * Son claves sueltas (por ejemplo, las credenciales de una API), nunca
     * secretos de la app. Se guardan en las preferencias de la app, no en la
     * extension: la extension solo los recibe al inicializarse.
     */
    var extensionSettings: Map<String, Map<String, String>>
        get() {
            val raw = prefs.getString(KEY_EXTENSION_SETTINGS, null) ?: return emptyMap()
            return runCatching {
                val json = org.json.JSONObject(raw)
                val result = mutableMapOf<String, Map<String, String>>()
                for (id in json.keys()) {
                    val values = json.optJSONObject(id) ?: continue
                    result[id] = values.keys().asSequence().associateWith { key ->
                        values.optString(key)
                    }
                }
                result
            }.getOrDefault(emptyMap())
        }
        set(value) {
            val json = org.json.JSONObject()
            for ((id, values) in value) {
                val object_ = org.json.JSONObject()
                for ((key, item) in values) object_.put(key, item)
                json.put(id, object_)
            }
            prefs.edit().putString(KEY_EXTENSION_SETTINGS, json.toString()).apply()
        }

    /**
     * La carpeta elegida para las descargas, como árbol SAF.
     *
     * Si está en el almacenamiento principal se guarda además su ruta relativa
     * (`Music`, `Download/Liora`…) para publicar con MediaStore y que la
     * biblioteca del teléfono vea las canciones al momento.
     */
    var downloadFolderUri: String?
        get() = prefs.getString(KEY_DOWNLOAD_FOLDER_URI, null)
        set(value) = prefs.edit().putString(KEY_DOWNLOAD_FOLDER_URI, value).apply()

    var downloadFolderRelativePath: String?
        get() = prefs.getString(KEY_DOWNLOAD_FOLDER_PATH, null)
        set(value) = prefs.edit().putString(KEY_DOWNLOAD_FOLDER_PATH, value).apply()

    /** Un texto legible para Ajustes cuando la carpeta no es del almacenamiento principal. */
    var downloadFolderLabel: String?
        get() = prefs.getString(KEY_DOWNLOAD_FOLDER_LABEL, null)
        set(value) = prefs.edit().putString(KEY_DOWNLOAD_FOLDER_LABEL, value).apply()

    /**
     * Todas las canciones descargadas por Liora.
     *
     * Se guarda la lista entera en una sola clave para que la lectura sea
     * atómica. Es un historial pequeño: una entrada por canción, no por intento.
     */
    fun downloadedTracks(): List<DownloadedTrack> {
        val raw = prefs.getString(KEY_DOWNLOADED_TRACKS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    add(
                        DownloadedTrack(
                            providerId = item.optString("providerId"),
                            trackId = item.optString("trackId"),
                            title = item.optString("title"),
                            artist = item.optString("artist"),
                            album = item.optString("album"),
                            uri = item.optString("uri"),
                            location = item.optString("location"),
                            fileName = item.optString("fileName"),
                            format = item.optString("format").ifBlank { null },
                            artworkUrl = item.optString("artworkUrl").ifBlank { null },
                            downloadedAt = item.optLong("downloadedAt", 0L),
                            durationMs = item.optLong("durationMs", 0L),
                            trackNumber = item.optInt("trackNumber", 0).takeIf { it > 0 },
                            kind = runCatching {
                                DownloadKind.valueOf(item.optString("kind"))
                            }.getOrDefault(DownloadKind.SONG),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Añade o reemplaza una descarga. */
    fun addDownloadedTrack(track: DownloadedTrack) {
        val current = downloadedTracks().toMutableList()
        val keys = track.keys()
        current.removeAll { saved ->
            saved.trackId == track.trackId && saved.providerId == track.providerId ||
                saved.keys().any { it in keys && it.startsWith("song:") }
        }
        current.add(track)
        writeDownloadedTracks(current)
    }

    /** Quita una descarga del historial (el archivo lo borra la app). */
    fun removeDownloadedTrack(track: DownloadedTrack) {
        val current = downloadedTracks().filterNot { saved ->
            saved.uri == track.uri ||
                (saved.providerId == track.providerId && saved.trackId == track.trackId)
        }
        writeDownloadedTracks(current)
    }

    private fun writeDownloadedTracks(tracks: List<DownloadedTrack>) {
        val array = JSONArray()
        tracks.forEach { saved ->
            array.put(
                JSONObject()
                    .put("providerId", saved.providerId)
                    .put("trackId", saved.trackId)
                    .put("title", saved.title)
                    .put("artist", saved.artist)
                    .put("album", saved.album)
                    .put("uri", saved.uri)
                    .put("location", saved.location)
                    .put("fileName", saved.fileName)
                    .put("format", saved.format.orEmpty())
                    .put("artworkUrl", saved.artworkUrl.orEmpty())
                    .put("downloadedAt", saved.downloadedAt)
                    .put("durationMs", saved.durationMs)
                    .put("trackNumber", saved.trackNumber ?: 0)
                    .put("kind", saved.kind.name),
            )
        }
        prefs.edit().putString(KEY_DOWNLOADED_TRACKS, array.toString()).apply()
    }

    // ------------------------------------------------- descargas guardadas

    /** Las fichas de álbumes y sencillos descargados, para abrirlas sin red. */
    fun downloadedCollections(): List<DownloadedCollection> {
        val raw = prefs.getString(KEY_DOWNLOADED_COLLECTIONS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id")
                    if (id.isBlank()) continue
                    add(
                        DownloadedCollection(
                            providerId = item.optString("providerId"),
                            id = id,
                            title = item.optString("title"),
                            subtitle = item.optString("subtitle"),
                            artworkUrl = item.optString("artworkUrl").ifBlank { null },
                            kind = runCatching {
                                DownloadKind.valueOf(item.optString("kind"))
                            }.getOrDefault(DownloadKind.ALBUM),
                            artist = item.optString("artist"),
                            savedAt = item.optLong("savedAt", 0L),
                            tracks = providerTracksFromJson(item.optString("tracks")),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Guarda (o actualiza) la ficha de una colección descargada. */
    fun saveDownloadedCollection(collection: DownloadedCollection) {
        val current = downloadedCollections()
            .filterNot { it.providerId == collection.providerId && it.id == collection.id }
            .toMutableList()
        current.add(collection)
        writeDownloadedCollections(current)
    }

    /** Quita la ficha de una colección descargada. */
    fun removeDownloadedCollection(providerId: String, id: String) {
        writeDownloadedCollections(
            downloadedCollections().filterNot { it.providerId == providerId && it.id == id },
        )
    }

    private fun writeDownloadedCollections(collections: List<DownloadedCollection>) {
        val array = JSONArray()
        collections.forEach { collection ->
            array.put(
                JSONObject()
                    .put("providerId", collection.providerId)
                    .put("id", collection.id)
                    .put("title", collection.title)
                    .put("subtitle", collection.subtitle)
                    .put("artworkUrl", collection.artworkUrl.orEmpty())
                    .put("kind", collection.kind.name)
                    .put("artist", collection.artist)
                    .put("savedAt", collection.savedAt)
                    .put("tracks", providerTracksJson(collection.tracks)),
            )
        }
        prefs.edit().putString(KEY_DOWNLOADED_COLLECTIONS, array.toString()).apply()
    }

    // ------------------------------------------------------------- playlists

    /** Las playlists del usuario, de la más reciente a la más antigua. */
    fun playlists(): List<LioraPlaylist> {
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val id = item.optString("id")
                    val title = item.optString("title")
                    if (id.isBlank() && title.isBlank()) continue
                    add(
                        LioraPlaylist(
                            id = id.ifBlank { title },
                            title = title,
                            coverPath = item.optString("coverPath").ifBlank { null },
                            createdAt = item.optLong("createdAt", 0L),
                            updatedAt = item.optLong("updatedAt", 0L),
                            tracks = playlistTracksFromJson(item.optString("tracks")),
                            remotePlaylistId = item.optString("remotePlaylistId").ifBlank { null },
                            remoteAccountId = item.optString("remoteAccountId").ifBlank { null },
                            privacyStatus = item.optString("privacyStatus").ifBlank { "PRIVATE" },
                            description = item.optString("description"),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Crea o reemplaza una playlist. */
    fun savePlaylist(playlist: LioraPlaylist) {
        val current = playlists()
            .filterNot { it.id == playlist.id }
            .toMutableList()
        current.add(playlist.copy(updatedAt = System.currentTimeMillis()))
        writePlaylists(current)
    }

    /** Borra una playlist. La portada la elimina quien llama. */
    fun deletePlaylist(playlistId: String) {
        writePlaylists(playlists().filterNot { it.id == playlistId })
    }

    private fun writePlaylists(playlists: List<LioraPlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            val tracks = JSONArray()
            playlist.tracks.forEach { track ->
                tracks.put(playlistTrackToJson(track))
            }
            array.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("title", playlist.title)
                    .put("coverPath", playlist.coverPath.orEmpty())
                    .put("createdAt", playlist.createdAt)
                    .put("updatedAt", playlist.updatedAt)
                    .put("tracks", tracks.toString())
                    .put("remotePlaylistId", playlist.remotePlaylistId.orEmpty())
                    .put("remoteAccountId", playlist.remoteAccountId.orEmpty())
                    .put("privacyStatus", playlist.privacyStatus)
                    .put("description", playlist.description),
            )
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    private fun playlistTracksFromJson(raw: String): List<PlaylistTrack> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val title = item.optString("title")
                    if (title.isBlank()) continue
                    add(
                        PlaylistTrack(
                            providerId = item.optString("providerId"),
                            trackId = item.optString("trackId"),
                            title = title,
                            artist = item.optString("artist"),
                            album = item.optString("album"),
                            durationMs = item.optLong("durationMs", 0L),
                            artworkUrl = item.optString("artworkUrl").ifBlank { null },
                            localUri = item.optString("localUri").ifBlank { null },
                            addedAt = item.optLong("addedAt", 0L),
                            remoteSetVideoId = item.optString("remoteSetVideoId").ifBlank { null },
                            remoteSynced = item.optBoolean("remoteSynced", false),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun playlistTrackToJson(track: PlaylistTrack): JSONObject = JSONObject()
        .put("providerId", track.providerId)
        .put("trackId", track.trackId)
        .put("title", track.title)
        .put("artist", track.artist)
        .put("album", track.album)
        .put("durationMs", track.durationMs)
        .put("artworkUrl", track.artworkUrl.orEmpty())
        .put("localUri", track.localUri.orEmpty())
        .put("addedAt", track.addedAt)
        .put("remoteSetVideoId", track.remoteSetVideoId.orEmpty())
        .put("remoteSynced", track.remoteSynced)

    // --------------------------------------------------------- historial

    /** Historial de reproducciones, de la más reciente a la más antigua. */
    fun playbackHistory(): List<PlaybackHistoryEntry> {
        // Protege también la lectura de SharedPreferences: getString puede
        // lanzar ClassCastException si una versión anterior dejó otro tipo
        // de valor bajo esta clave. El historial no debe impedir abrir Liora.
        val raw = runCatching { prefs.getString(KEY_PLAYBACK_HISTORY, null) }
            .getOrNull()
            ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val key = item.optString("key")
                    val title = item.optString("title")
                    if (key.isBlank() || title.isBlank()) continue

                    val providerJson = item.optString("providerTrack").ifBlank { null }
                    val localSongId = item.optLong("localSongId", 0L).takeIf { it > 0L }
                    add(
                        PlaybackHistoryEntry(
                            key = key,
                            title = title,
                            artist = item.optString("artist"),
                            album = item.optString("album"),
                            artworkUrl = item.optString("artworkUrl").ifBlank { null },
                            providerTrack = providerTrackFromJson(providerJson),
                            localSongId = localSongId,
                            playedAt = item.optLong("playedAt", 0L),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    /** Añade una reproducción al principio y limita el historial a 200 entradas. */
    fun addPlaybackHistory(entry: PlaybackHistoryEntry) {
        val updated = buildList {
            add(entry)
            addAll(playbackHistory().filterNot { it.key == entry.key })
        }.take(MAX_PLAYBACK_HISTORY_ENTRIES)
        writePlaybackHistory(updated)
    }

    /** Borra únicamente el historial; no afecta canciones ni playlists. */
    fun clearPlaybackHistory() {
        prefs.edit().remove(KEY_PLAYBACK_HISTORY).apply()
    }

    private fun writePlaybackHistory(entries: List<PlaybackHistoryEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("key", entry.key)
                    .put("title", entry.title)
                    .put("artist", entry.artist)
                    .put("album", entry.album)
                    .put("artworkUrl", entry.artworkUrl.orEmpty())
                    .put("providerTrack", entry.providerTrack?.let(::providerTrackJson).orEmpty())
                    .put("localSongId", entry.localSongId ?: 0L)
                    .put("playedAt", entry.playedAt),
            )
        }
        prefs.edit().putString(KEY_PLAYBACK_HISTORY, array.toString()).apply()
    }

    // ------------------------------------------------------------ reproducción

    /** Guarda la reproducción de una canción local y olvida la del proveedor. */
    fun savePlayback(
        songId: Long,
        positionMs: Long,
        playing: Boolean,
        queue: List<Long> = emptyList(),
        queueIndex: Int = -1,
    ) {
        val queueJson = JSONArray().apply { queue.forEach { put(it) } }
        prefs.edit()
            .putLong(KEY_LAST_SONG_ID, songId)
            .putLong(KEY_LAST_POSITION_MS, positionMs)
            .putBoolean(KEY_LAST_PLAYING, playing)
            .putString(KEY_LAST_LOCAL_QUEUE, queueJson.toString())
            .putInt(KEY_LAST_LOCAL_QUEUE_INDEX, queueIndex)
            .remove(KEY_LAST_PROVIDER_TRACK)
            .remove(KEY_LAST_PROVIDER_QUEUE)
            .remove(KEY_LAST_PROVIDER_QUEUE_INDEX)
            .remove(KEY_LAST_MIXED_QUEUE)
            .remove(KEY_LAST_MIXED_QUEUE_INDEX)
            .apply()
    }

    /**
     * Guarda la reproducción de una pista de proveedor.
     *
     * La posición y el estado son los mismos que para una canción local; lo
     * que cambia es la ficha que identifica la pista, porque su id de YouTube
     * no cabe en un `Long`.
     */
    fun saveProviderPlayback(
        track: ProviderTrack,
        positionMs: Long,
        playing: Boolean,
        queue: List<ProviderTrack> = emptyList(),
        queueIndex: Int = -1,
    ) {
        prefs.edit()
            .putLong(KEY_LAST_SONG_ID, 0L)
            .putLong(KEY_LAST_POSITION_MS, positionMs)
            .putBoolean(KEY_LAST_PLAYING, playing)
            .putString(KEY_LAST_PROVIDER_TRACK, com.liora.android.data.downloads.providerTrackJson(track))
            .putString(KEY_LAST_PROVIDER_QUEUE, providerTracksJson(queue))
            .putInt(KEY_LAST_PROVIDER_QUEUE_INDEX, queueIndex)
            .remove(KEY_LAST_LOCAL_QUEUE)
            .remove(KEY_LAST_LOCAL_QUEUE_INDEX)
            .remove(KEY_LAST_MIXED_QUEUE)
            .remove(KEY_LAST_MIXED_QUEUE_INDEX)
            .apply()
    }

    /**
     * Guarda la reproducción de una playlist mixta.
     *
     * A diferencia de [saveProviderPlayback], aquí la cola puede contener
     * archivos locales y pistas de proveedor; cada entrada viaja como
     * [PlaylistTrack] para conservar las dos identidades.
     */
    fun saveMixedPlayback(
        queue: List<PlaylistTrack>,
        queueIndex: Int,
        positionMs: Long,
        playing: Boolean,
    ) {
        val queueJson = JSONArray()
        queue.forEach { track -> queueJson.put(playlistTrackToJson(track)) }
        prefs.edit()
            .putLong(KEY_LAST_SONG_ID, 0L)
            .putLong(KEY_LAST_POSITION_MS, positionMs)
            .putBoolean(KEY_LAST_PLAYING, playing)
            .putString(KEY_LAST_MIXED_QUEUE, queueJson.toString())
            .putInt(KEY_LAST_MIXED_QUEUE_INDEX, queueIndex)
            .remove(KEY_LAST_LOCAL_QUEUE)
            .remove(KEY_LAST_LOCAL_QUEUE_INDEX)
            .remove(KEY_LAST_PROVIDER_TRACK)
            .remove(KEY_LAST_PROVIDER_QUEUE)
            .remove(KEY_LAST_PROVIDER_QUEUE_INDEX)
            .apply()
    }

    /** Segundos de crossfade entre pistas cuando AutoMix está activo. 0 = desactivado. */
    var crossfadeSeconds: Int
        get() = prefs.getInt(KEY_CROSSFADE_SECONDS, 0)
        set(value) = prefs.edit().putInt(KEY_CROSSFADE_SECONDS, value).apply()

    /** Deja que el analizador de AutoMix decida el timing y la longitud de la
     * transición a partir del tempo, energía y estructura de cada pista, en vez
     * de usar un crossfade fijo. Apagado por defecto: el análisis cuesta un
     * decode por pista en segundo plano. */
    var smartFadeEnabled: Boolean
        get() = prefs.getBoolean(KEY_SMART_FADE, false)
        set(value) = prefs.edit().putBoolean(KEY_SMART_FADE, value).apply()

    /** Recorta automáticamente las pausas de más de un segundo dentro de una
     * canción antes de mezclarla. Apagado por defecto. */
    var skipSilence: Boolean
        get() = prefs.getBoolean(KEY_SKIP_SILENCE, false)
        set(value) = prefs.edit().putBoolean(KEY_SKIP_SILENCE, value).apply()

    /** Presupuesto de CPU para el análisis de AutoMix (Beat This!, detecto de beats). */
    var automixPerformanceMode: AutomixPerformanceMode
        get() = runCatching {
            AutomixPerformanceMode.valueOf(prefs.getString(KEY_AUTOMIX_PERFORMANCE_MODE, null) ?: AutomixPerformanceMode.Balanced.name)
        }.getOrDefault(AutomixPerformanceMode.Balanced)
        set(value) = prefs.edit().putString(KEY_AUTOMIX_PERFORMANCE_MODE, value.name).apply()

    companion object {
        /** Tamaños de caché que ofrece Ajustes, en MB. */
        val CACHE_SIZES_MB = listOf(0, 200, 500, 1024, 2048, 5120)

        /** Etiqueta legible para un tamaño de caché. */
        fun cacheSizeLabel(mb: Int): String = when {
            mb <= 0 -> "Desactivada"
            mb % 1024 == 0 -> "${mb / 1024} GB"
            else -> "$mb MB"
        }

        private const val KEY_APP_STYLE = "app_style"
        private const val KEY_APP_THEME_MODE = "app_theme_mode"
        private const val KEY_PLAYER_BACKGROUND = "player_background"
        private const val KEY_PLAYER_FULL_BLEED_ARTWORK = "player_full_bleed_artwork"
        private const val KEY_SPATIAL_AUDIO = "spatial_audio"
        private const val KEY_AUTO_MIX = "auto_mix"
        private const val KEY_LYRICS_WORD_BY_WORD = "lyrics_word_by_word"
        private const val KEY_LYRICS_ANIMATION_LEVEL = "lyrics_animation_level"
        private const val KEY_LYRICS_SHOW_ROMANIZATION = "lyrics_show_romanization"
        private const val KEY_LYRICS_SHOW_TRANSLATION = "lyrics_show_translation"
        private const val KEY_LYRICS_TRANSLATION_LANGUAGE = "lyrics_translation_language"

        /** Clave del antiguo interruptor; se lee solo para migrar el estilo. */
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_CACHE_MAX_MB = "cache_max_mb"
        private const val DEFAULT_CACHE_MB = 500
        private const val KEY_FILTER_SYSTEM_SOUNDS = "filter_system_sounds"
        private const val KEY_LAST_SONG_ID = "last_song_id"
        private const val KEY_LAST_POSITION_MS = "last_position_ms"
        private const val KEY_LAST_PLAYING = "last_playing"
        private const val KEY_LAST_PROVIDER_TRACK = "last_provider_track"
        private const val KEY_LAST_PROVIDER_QUEUE = "last_provider_queue"
        private const val KEY_LAST_PROVIDER_QUEUE_INDEX = "last_provider_queue_index"
        private const val KEY_LAST_LOCAL_QUEUE = "last_local_queue"
        private const val KEY_LAST_LOCAL_QUEUE_INDEX = "last_local_queue_index"
        private const val KEY_LAST_MIXED_QUEUE = "last_mixed_queue"
        private const val KEY_LAST_MIXED_QUEUE_INDEX = "last_mixed_queue_index"
        private const val KEY_EXTENSION_REPOSITORIES = "extension_repositories"
        private const val KEY_DISABLED_EXTENSIONS = "disabled_extensions"
        private const val KEY_EXTENSION_SETTINGS = "extension_settings"
        private const val KEY_DOWNLOAD_FOLDER_URI = "download_folder_uri"
        private const val KEY_DOWNLOAD_FOLDER_PATH = "download_folder_path"
        private const val KEY_DOWNLOAD_FOLDER_LABEL = "download_folder_label"
        private const val KEY_DOWNLOADED_TRACKS = "downloaded_tracks"
        private const val KEY_DOWNLOADED_COLLECTIONS = "downloaded_collections"
        private const val KEY_PLAYLISTS = "playlists"
        private const val KEY_PLAYBACK_HISTORY = "playback_history"
        private const val MAX_PLAYBACK_HISTORY_ENTRIES = 200

        private const val KEY_CROSSFADE_SECONDS = "crossfade_seconds"
        private const val KEY_SMART_FADE = "smart_fade_enabled"
        private const val KEY_SKIP_SILENCE = "skip_silence"
        private const val KEY_AUTOMIX_PERFORMANCE_MODE = "automix_performance_mode"
    }
}

/**
 * Estilo visual de Liora. Los tres son excluyentes: activar uno apaga el otro.
 *
 * - [Material]: el aspecto de siempre, con los colores del sistema (Material You).
 * - [Dynamic]: los colores salen de la portada de la canción actual, y cambian
 *   con un degradado suave al pasar de una canción a otra.
 * - [Glass]: cristal líquido con refracción real (Backdrop): navegación, barra
 *   de música y controles de cristal.
 */
enum class AppStyle { Material, Dynamic, Glass }

/** Modo de tema elegido por quien usa la app. */
enum class AppThemeMode { System, Light, Dark }

/**
 * Fondo del reproductor completo.
 *
 * - [Kawarp]: la portada hecha manchas de color, meciéndose despacio con el
 *   warp de kawarp mientras suena la música.
 * - [Solid]: un único color sacado de la portada, sin degradado y sin gastar
 *   ni un fotograma.
 */
enum class PlayerBackground { Kawarp, Solid }

/**
 * Nivel de animación de las letras, en orden de intensidad. El orden también es
 * el de los pasos del slider de Ajustes (0 = Simple, 2 = Exagerada).
 */
enum class LyricAnimationLevel {
    Simple,
    Normal,
    Exaggerated,
}

/**
 * Presupuesto de CPU para el análisis de AutoMix, inspirado en BitChord.
 *
 * - [Low]: análisis ligero, sólo detección clásica de beats y tempo.
 * - [Balanced]: añade espectro por bandas y energía envolvente (por defecto).
 * - [High]: análisis completo con todas las características, más CPU.
 */
/**
 * Presupuesto de CPU para el análisis de AutoMix, inspirado en BitChord.
 *
 * - Low: análisis ligero, sólo detección clásica de beats y tempo.
 * - Balanced: añade espectro por bandas y energía envolvente (por defecto).
 * - High: análisis completo con todas las características, más CPU.
 */
enum class AutomixPerformanceMode { Low, Balanced, High }
