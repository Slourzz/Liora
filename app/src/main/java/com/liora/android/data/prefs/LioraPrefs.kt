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
import com.liora.android.data.model.Song
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.data.lyrics.TranslationLanguages
import org.json.JSONArray
import org.json.JSONObject
import com.liora.android.ui.onboarding.CURRENT_ONBOARDING_VERSION
import com.liora.android.ui.onboarding.CURRENT_TERMS_VERSION
import com.liora.android.ui.onboarding.OnboardingPrefsSnapshot
import com.liora.android.ui.onboarding.YtMusicChoice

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
            if (prefs.contains(KEY_LIQUID_GLASS)) {
                return if (prefs.getBoolean(KEY_LIQUID_GLASS, false)) {
                    AppStyle.Glass
                } else {
                    AppStyle.Material
                }
            }
            return AppStyle.Material
        }
        set(value) = prefs.edit().putString(KEY_APP_STYLE, value.name).apply()

    /**
     * Los temas de color están activos. Cuando están apagados se usa el tema
     * simple (grises neutros, [AppStyle.Glass]), sin seguir el fondo de
     * pantalla ni la portada de la canción.
     *
     * Si la clave no existe todavía se deduce del estilo guardado para que
     * quien ya tenía Glass siga viendo el tema simple y quien tenía Material
     * You o Dinámico conserve sus colores.
     */
    var themesEnabled: Boolean
        get() = prefs.getBoolean(KEY_THEMES_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_THEMES_ENABLED, value).apply()

    /**
     * Usa los elementos de cristal líquido (Prismal) en la interfaz. Cuando
     * está apagado, los mismos elementos se pintan con Haze.
     *
     * Si la clave no existe todavía se deduce del estilo guardado: el antiguo
     * estilo Glass lo tenía activo y los demás no.
     */
    var liquidGlassEnabled: Boolean
        get() = prefs.getBoolean(KEY_LIQUID_GLASS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_LIQUID_GLASS_ENABLED, value).apply()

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

    /**
     * De dónde salen las portadas de las canciones.
     *
     * - [CoverProvider.AppleMusic]: catálogo de Apple Music (iTunes).
     * - [CoverProvider.YouTubeMusic]: búsqueda de YouTube Music (por defecto).
     */
    var coverProvider: CoverProvider
        get() {
            val saved = prefs.getString(KEY_COVER_PROVIDER, null)
            return CoverProvider.entries.firstOrNull { it.name == saved }
                ?: CoverProvider.YouTubeMusic
        }
        set(value) = prefs.edit().putString(KEY_COVER_PROVIDER, value.name).apply()

    /** Observa el proveedor de portadas para refrescar las carátulas ya pintadas. */
    fun watchCoverProvider(onChange: (CoverProvider) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_COVER_PROVIDER) onChange(coverProvider)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Tema de la app: claro, oscuro o el que tenga el teléfono. */
    var appThemeMode: AppThemeMode
        get() {
            val saved = prefs.getString(KEY_APP_THEME_MODE, null)
            return AppThemeMode.entries.firstOrNull { it.name == saved } ?: AppThemeMode.Dark
        }
        set(value) = prefs.edit().putString(KEY_APP_THEME_MODE, value.name).apply()

    /** Fondo del reproductor completo: el campo vivo de kawarp o un color. */
    var playerBackground: PlayerBackground
        get() {
            val saved = prefs.getString(KEY_PLAYER_BACKGROUND, null)
            return PlayerBackground.entries.firstOrNull { it.name == saved }
                ?: PlayerBackground.Solid
        }
        set(value) = prefs.edit().putString(KEY_PLAYER_BACKGROUND, value.name).apply()

    /** Animacion de la portada de Liora. */
    var coverTransitionStyle: CoverTransitionStyle
        get() = runCatching {
            CoverTransitionStyle.valueOf(
                prefs.getString("cover_transition_style", CoverTransitionStyle.Simple.name)
                    ?: CoverTransitionStyle.Simple.name,
            )
        }.getOrDefault(CoverTransitionStyle.Simple)
        set(value) {
            prefs.edit().putString("cover_transition_style", value.name).apply()
        }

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
     * Activa la traducción y romanización local con Gemma 3 1B.
     * Si está en false, Liora usa el flujo estándar con ML Kit.
     */
    var lyricsEnhancedTranslation: Boolean
        get() = prefs.getBoolean(KEY_LYRICS_ENHANCED_TRANSLATION, false)
        set(value) = prefs.edit()
            .putBoolean(KEY_LYRICS_ENHANCED_TRANSLATION, value)
            .apply()

    /**
     * Fuente de letras elegida en «Cambiar fuente» (`null` = automática).
     * El id es estable (`LyricsRepository.Provider*` o `"spicy"`) y se
     * recuerda entre sesiones; al elegir «Automático» se borra la clave.
     */
    var lyricsSourceId: String?
        get() = prefs.getString(KEY_LYRICS_SOURCE, null)
        set(value) {
            val editor = prefs.edit()
            if (value.isNullOrBlank()) editor.remove(KEY_LYRICS_SOURCE) else editor.putString(KEY_LYRICS_SOURCE, value)
            editor.apply()
        }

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
     * Copia persistente de la última canción local reproducida.
     *
     * Permite pintar el mini reproductor al instante al abrir la app, sin
     * esperar a que MediaStore vuelva a leer toda la biblioteca (o aunque la
     * sesión se haya conservado tras una actualización).
     */
    val lastLocalTrack: Song?
        get() {
            val raw = runCatching { prefs.getString(KEY_LAST_LOCAL_TRACK, null) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: return null
            return runCatching {
                val item = JSONObject(raw)
                val title = item.optString("title")
                if (title.isBlank()) return null
                val contentUri = item.optString("contentUri")
                val albumArtUri = item.optString("albumArtUri")
                Song(
                    id = item.optLong("id", 0L),
                    title = title,
                    artist = item.optString("artist"),
                    album = item.optString("album"),
                    duration = item.optLong("duration", 0L),
                    contentUri = android.net.Uri.parse(contentUri.ifBlank { "content://" }),
                    albumArtUri = albumArtUri.takeIf { it.isNotBlank() }
                        ?.let(android.net.Uri::parse),
                    folder = item.optString("folder"),
                    systemSound = item.optBoolean("systemSound", false),
                    spotifyTrackId = item.optString("spotifyTrackId").ifBlank { null },
                    dateModified = item.optLong("dateModified", 0L),
                    albumArtist = item.optString("albumArtist"),
                )
            }.getOrNull()
        }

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
     * Las extensiones integradas que el usuario ha quitado a propósito.
     *
     * Liora trae algunas extensiones de serie (por ejemplo, las portadas
     * animadas). Se siembran al arrancar si faltan, pero esta lista evita que
     * una que el usuario desinstaló vuelva a aparecer sola.
     */
    var removedBundledExtensions: Set<String>
        get() = prefs.getStringSet(KEY_REMOVED_BUNDLED_EXTENSIONS, emptySet()).orEmpty().toSet()
        set(value) = prefs.edit()
            .putStringSet(KEY_REMOVED_BUNDLED_EXTENSIONS, value.toSet())
            .apply()

    /**
     * El canvas de Spotify está activo.
     *
     * Necesita además la cookie de sesión ([spotifySessionCookie]); sin ella
     * el proveedor no hace ninguna petición y Liora usa la portada animada de
     * Apple o la carátula quieta.
     */
    var spotifyCanvasEnabled: Boolean
        get() = prefs.getBoolean(KEY_SPOTIFY_CANVAS_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SPOTIFY_CANVAS_ENABLED, value).apply()

    /**
     * La cookie `sp_dc` de la sesión de Spotify del usuario.
     *
     * Se obtiene del WebView de inicio de sesión y se guarda aquí para pedir
     * el token con el que Spotify sirve el canvas. Nunca se envía a Liora.
     */
    var spotifySessionCookie: String
        get() = prefs.getString(KEY_SPOTIFY_SESSION_COOKIE, "").orEmpty()
        set(value) = prefs.edit().putString(KEY_SPOTIFY_SESSION_COOKIE, value).apply()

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
                            authorName = item.optString("authorName").ifBlank { null },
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
                    .put("description", playlist.description)
                    .put("authorName", playlist.authorName.orEmpty()),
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
        song: Song? = null,
    ) {
        val queueJson = JSONArray().apply { queue.forEach { put(it) } }
        val editor = prefs.edit()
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
        if (song != null) {
            editor.putString(KEY_LAST_LOCAL_TRACK, localTrackJson(song))
        } else {
            editor.remove(KEY_LAST_LOCAL_TRACK)
        }
        editor.apply()
    }

    private fun localTrackJson(song: Song): String = JSONObject()
        .put("id", song.id)
        .put("title", song.title)
        .put("artist", song.artist)
        .put("album", song.album)
        .put("duration", song.duration)
        .put("contentUri", song.contentUri.toString())
        .put("albumArtUri", song.albumArtUri?.toString().orEmpty())
        .put("folder", song.folder)
        .put("systemSound", song.systemSound)
        .put("spotifyTrackId", song.spotifyTrackId.orEmpty())
        .put("dateModified", song.dateModified)
        .put("albumArtist", song.albumArtist)
        .toString()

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
            .remove(KEY_LAST_LOCAL_TRACK)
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
            .remove(KEY_LAST_LOCAL_TRACK)
            .remove(KEY_LAST_PROVIDER_TRACK)
            .remove(KEY_LAST_PROVIDER_QUEUE)
            .remove(KEY_LAST_PROVIDER_QUEUE_INDEX)
            .apply()
    }

    /** Segundos de crossfade fijo entre pistas. 0 = desactivado. */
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

    /** Observa "Omitir silencios" para aplicarlo al reproductor en caliente. */
    fun watchSkipSilence(onChange: (Boolean) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_SKIP_SILENCE) onChange(skipSilence)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Pausa la reproducción cuando el volumen multimedia del teléfono llega a 0. */
    var pauseOnZeroVolume: Boolean
        get() = prefs.getBoolean(KEY_PAUSE_ON_ZERO_VOLUME, true)
        set(value) = prefs.edit().putBoolean(KEY_PAUSE_ON_ZERO_VOLUME, value).apply()

    /** Observa la preferencia de pausa al volumen 0 para aplicarla en caliente. */
    fun watchPauseOnZeroVolume(onChange: (Boolean) -> Unit): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == KEY_PAUSE_ON_ZERO_VOLUME) onChange(pauseOnZeroVolume)
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        return { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Presupuesto de CPU para el análisis de AutoMix (Beat This!, detecto de beats). */
    var automixPerformanceMode: AutomixPerformanceMode
        get() = runCatching {
            AutomixPerformanceMode.valueOf(prefs.getString(KEY_AUTOMIX_PERFORMANCE_MODE, null) ?: AutomixPerformanceMode.Balanced.name)
        }.getOrDefault(AutomixPerformanceMode.Balanced)
        set(value) = prefs.edit().putString(KEY_AUTOMIX_PERFORMANCE_MODE, value.name).apply()

    fun onboardingSnapshot(): OnboardingPrefsSnapshot = OnboardingPrefsSnapshot(
        onboardingVersion = prefs.getInt(KEY_ONBOARDING_VERSION, 0),
        onboardingCompleted = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false),
        welcomeSeen = prefs.getBoolean(KEY_WELCOME_SEEN, false),
        termsAcceptedVersion = prefs.getInt(KEY_TERMS_ACCEPTED_VERSION, 0),
        ytMusicChoice = YtMusicChoice.entries.firstOrNull {
            it.name == prefs.getString(KEY_YTMUSIC_CHOICE, null)
        } ?: YtMusicChoice.Pending,
        localPermissionGranted = prefs.getBoolean(KEY_LOCAL_PERMISSION_GRANTED, false),
        localSkipped = prefs.getBoolean(KEY_LOCAL_SKIPPED, false),
        localFoldersConfigured = prefs.getBoolean(KEY_LOCAL_FOLDERS_CONFIGURED, false),
        importStepSeen = prefs.getBoolean(KEY_IMPORT_STEP_SEEN, false),
    )

    fun setWelcomeSeen(seen: Boolean) {
        prefs.edit()
            .putBoolean(KEY_WELCOME_SEEN, seen)
            .putInt(KEY_ONBOARDING_VERSION, CURRENT_ONBOARDING_VERSION)
            .apply()
    }

    fun markTermsAccepted(version: Int = CURRENT_TERMS_VERSION) {
        prefs.edit().putInt(KEY_TERMS_ACCEPTED_VERSION, version).apply()
    }

    fun setYtMusicChoice(choice: YtMusicChoice) {
        prefs.edit().putString(KEY_YTMUSIC_CHOICE, choice.name).apply()
    }

    fun setLocalPermissionResult(granted: Boolean, skipped: Boolean) {
        prefs.edit()
            .putBoolean(KEY_LOCAL_PERMISSION_GRANTED, granted)
            .putBoolean(KEY_LOCAL_SKIPPED, skipped)
            .apply()
    }

    fun setLocalFoldersConfigured(configured: Boolean) {
        prefs.edit().putBoolean(KEY_LOCAL_FOLDERS_CONFIGURED, configured).apply()
    }

    fun setImportStepSeen(seen: Boolean) {
        prefs.edit().putBoolean(KEY_IMPORT_STEP_SEEN, seen).apply()
    }

    /**
     * No pisa KEY_TUTORIAL_COMPLETED si el usuario ya había hecho el tutorial
     * en una versión igual o superior y solo repitió la configuración inicial.
     */
    fun markOnboardingCompleted(version: Int = CURRENT_ONBOARDING_VERSION) {
        val editor = prefs.edit()
            .putInt(KEY_ONBOARDING_VERSION, version)
            .putBoolean(KEY_IMPORT_STEP_SEEN, true)
            .putBoolean(KEY_ONBOARDING_COMPLETED, true)
        if (!prefs.contains(KEY_TUTORIAL_COMPLETED)) {
            editor.putBoolean(KEY_TUTORIAL_COMPLETED, false)
        }
        editor.apply()
    }

    fun resetOnboardingOnly() {
        prefs.edit()
            .remove(KEY_ONBOARDING_VERSION)
            .remove(KEY_WELCOME_SEEN)
            .remove(KEY_TERMS_ACCEPTED_VERSION)
            .remove(KEY_YTMUSIC_CHOICE)
            .remove(KEY_LOCAL_SKIPPED)
            .remove(KEY_LOCAL_PERMISSION_GRANTED)
            .remove(KEY_LOCAL_FOLDERS_CONFIGURED)
            .remove(KEY_IMPORT_STEP_SEEN)
            .remove(KEY_ONBOARDING_COMPLETED)
            .apply()
    }

    fun isTutorialCompleted(currentVersion: Int = CURRENT_TUTORIAL_VERSION): Boolean =
        prefs.getBoolean(KEY_TUTORIAL_COMPLETED, false) &&
            prefs.getInt(KEY_TUTORIAL_VERSION, 0) >= currentVersion

    fun markTutorialCompleted(version: Int = CURRENT_TUTORIAL_VERSION) {
        prefs.edit()
            .putInt(KEY_TUTORIAL_VERSION, version)
            .putBoolean(KEY_TUTORIAL_COMPLETED, true)
            .putBoolean(KEY_TUTORIAL_REPLAY_REQUESTED, false)
            .apply()
    }

    fun requestTutorialReplay() {
        prefs.edit().putBoolean(KEY_TUTORIAL_REPLAY_REQUESTED, true).apply()
    }

    fun consumeTutorialReplayRequest(): Boolean {
        val requested = prefs.getBoolean(KEY_TUTORIAL_REPLAY_REQUESTED, false)
        if (requested) {
            prefs.edit().putBoolean(KEY_TUTORIAL_REPLAY_REQUESTED, false).apply()
        }
        return requested
    }

    fun notificationPermissionRequestedOnPlay(): Boolean =
        prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED_ON_PLAY, false)

    fun markNotificationPermissionRequestedOnPlay() {
        prefs.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_REQUESTED_ON_PLAY, true).apply()
    }

    fun resetOnboardingAndTutorial() {
        prefs.edit()
            .remove(KEY_ONBOARDING_VERSION)
            .remove(KEY_WELCOME_SEEN)
            .remove(KEY_TERMS_ACCEPTED_VERSION)
            .remove(KEY_YTMUSIC_CHOICE)
            .remove(KEY_LOCAL_SKIPPED)
            .remove(KEY_LOCAL_PERMISSION_GRANTED)
            .remove(KEY_LOCAL_FOLDERS_CONFIGURED)
            .remove(KEY_IMPORT_STEP_SEEN)
            .remove(KEY_ONBOARDING_COMPLETED)
            .remove(KEY_TUTORIAL_VERSION)
            .remove(KEY_TUTORIAL_COMPLETED)
            .remove(KEY_TUTORIAL_REPLAY_REQUESTED)
            .remove(KEY_NOTIFICATION_PERMISSION_REQUESTED_ON_PLAY)
            .apply()
    }

    var customAnimatedArtworkUrl: String
        get() = prefs.getString(KEY_CUSTOM_ANIMATED_ARTWORK_URL, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_ANIMATED_ARTWORK_URL, value).apply()
        }

    var videoExperimentalWarned: Boolean
        get() = prefs.getBoolean(KEY_VIDEO_EXPERIMENTAL_WARNED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_VIDEO_EXPERIMENTAL_WARNED, value).apply()
        }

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
        private const val KEY_THEMES_ENABLED = "themes_enabled"
        private const val KEY_LIQUID_GLASS_ENABLED = "liquid_glass_enabled"
        private const val KEY_APP_THEME_MODE = "app_theme_mode"
        private const val KEY_COVER_PROVIDER = "cover_provider_v2"
        private const val KEY_PLAYER_BACKGROUND = "player_background"
        private const val KEY_PLAYER_FULL_BLEED_ARTWORK = "player_full_bleed_artwork"
        private const val KEY_SPATIAL_AUDIO = "spatial_audio"
        private const val KEY_AUTO_MIX = "auto_mix"
        private const val KEY_LYRICS_WORD_BY_WORD = "lyrics_word_by_word"
        private const val KEY_LYRICS_ANIMATION_LEVEL = "lyrics_animation_level"
        private const val KEY_LYRICS_SHOW_ROMANIZATION = "lyrics_show_romanization"
        private const val KEY_LYRICS_SHOW_TRANSLATION = "lyrics_show_translation"
        private const val KEY_LYRICS_TRANSLATION_LANGUAGE = "lyrics_translation_language"
        private const val KEY_LYRICS_ENHANCED_TRANSLATION = "lyrics_enhanced_translation"
        private const val KEY_LYRICS_SOURCE = "lyrics_source"

        /** Clave del antiguo interruptor; se lee solo para migrar el estilo. */
        private const val KEY_LIQUID_GLASS = "liquid_glass"
        private const val KEY_EXCLUDED_FOLDERS = "excluded_folders"
        private const val KEY_CACHE_MAX_MB = "cache_max_mb"
        private const val DEFAULT_CACHE_MB = 500
        private const val KEY_FILTER_SYSTEM_SOUNDS = "filter_system_sounds"
        private const val KEY_LAST_SONG_ID = "last_song_id"
        private const val KEY_LAST_POSITION_MS = "last_position_ms"
        private const val KEY_LAST_PLAYING = "last_playing"
        private const val KEY_LAST_LOCAL_TRACK = "last_local_track"
        private const val KEY_LAST_PROVIDER_TRACK = "last_provider_track"
        private const val KEY_LAST_PROVIDER_QUEUE = "last_provider_queue"
        private const val KEY_LAST_PROVIDER_QUEUE_INDEX = "last_provider_queue_index"
        private const val KEY_LAST_LOCAL_QUEUE = "last_local_queue"
        private const val KEY_LAST_LOCAL_QUEUE_INDEX = "last_local_queue_index"
        private const val KEY_LAST_MIXED_QUEUE = "last_mixed_queue"
        private const val KEY_LAST_MIXED_QUEUE_INDEX = "last_mixed_queue_index"
        private const val KEY_EXTENSION_REPOSITORIES = "extension_repositories"
        private const val KEY_DISABLED_EXTENSIONS = "disabled_extensions"
        private const val KEY_REMOVED_BUNDLED_EXTENSIONS = "removed_bundled_extensions"
        private const val KEY_EXTENSION_SETTINGS = "extension_settings"
        private const val KEY_SPOTIFY_CANVAS_ENABLED = "spotify_canvas_enabled"
        private const val KEY_SPOTIFY_SESSION_COOKIE = "spotify_session_cookie"
        private const val KEY_CUSTOM_ANIMATED_ARTWORK_URL = "custom_animated_artwork_url"
        private const val KEY_VIDEO_EXPERIMENTAL_WARNED = "video_experimental_warned"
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
        private const val KEY_PAUSE_ON_ZERO_VOLUME = "pause_on_zero_volume"
        private const val KEY_AUTOMIX_PERFORMANCE_MODE = "automix_performance_mode"

        const val CURRENT_TUTORIAL_VERSION = 1

        private const val KEY_ONBOARDING_VERSION = "onboarding_version"
        private const val KEY_WELCOME_SEEN = "welcome_seen"
private const val KEY_TERMS_ACCEPTED_VERSION = "terms_accepted_version"
        private const val KEY_YTMUSIC_CHOICE = "ytmusic_choice"
        private const val KEY_LOCAL_SKIPPED = "local_skipped"
        private const val KEY_LOCAL_PERMISSION_GRANTED = "local_permission_granted"
        private const val KEY_LOCAL_FOLDERS_CONFIGURED = "local_folders_configured"
        private const val KEY_IMPORT_STEP_SEEN = "import_step_seen"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_TUTORIAL_VERSION = "tutorial_version"
        private const val KEY_TUTORIAL_COMPLETED = "tutorial_completed"
        private const val KEY_TUTORIAL_REPLAY_REQUESTED = "tutorial_replay_requested"
        private const val KEY_NOTIFICATION_PERMISSION_REQUESTED_ON_PLAY =
            "notification_permission_requested_on_play"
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
 * De dónde salen las carátulas de las canciones.
 *
 * - [AppleMusic]: se busca cada canción en el catálogo de Apple Music.
 * - [YouTubeMusic]: se usa la miniatura de la canción en YouTube Music.
 */
enum class CoverProvider { AppleMusic, YouTubeMusic }


/** Animacion de transicion del reproduxtor y miniplayer */
enum class CoverTransitionStyle {
    Simple,
    Crossfade,
    Slide,
}
/**
 * Fondo del reproductor completo.
 *
 * - [Kawarp]: la portada hecha manchas de color, meciéndose despacio con el
 *   warp de kawarp mientras suena la música.
 * - [Solid]: un único color sacado de la portada, sin degradado y sin gastar
 *   ni un fotograma.
 */
enum class PlayerBackground { Kawarp, Solid, Blurry }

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
