package com.liora.android.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModel
import com.liora.android.automix.AutoMixManager.SmartMixBlend
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.liora.android.LioraApplication
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.cache.PlaybackCache
import com.liora.android.data.cache.ProviderCollectionDiskCache
import com.liora.android.data.cache.ProviderHomeDiskCache
import com.liora.android.data.downloads.DownloadBus
import com.liora.android.data.downloads.DownloadJob
import com.liora.android.data.downloads.DownloadKind
import com.liora.android.data.downloads.DownloadedCollection
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.localSongKeys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.data.lyrics.LioraLyricsRepository
import com.liora.android.data.lyrics.LyricsSourceAvailability
import com.liora.android.data.lyrics.LyricsSourceProbe
import com.liora.android.data.lyrics.LyricsTranslationProgress
import com.liora.android.data.lyrics.LyricsTranslationRepository
import com.liora.android.data.model.AudioFolder
import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.LyricsAttribution
import com.liora.android.data.model.LyricsResult
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.model.Song
import com.liora.android.data.model.toAudioFolders
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistCoverStore
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.data.apple.AppleMusicPlaylistDetail
import com.liora.android.data.apple.AppleMusicPlaylistRepository
import com.liora.android.data.apple.AppleMusicPlaylistSummary
import com.liora.android.data.apple.AppleMusicPlaylistTrack
import com.liora.android.data.apple.AppleMusicSession
import com.liora.android.data.spotify.SpotifyPlaylistSummary
import com.liora.android.data.spotify.SpotifyPlaylistTrack
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.repository.MediaRepository
import com.liora.android.data.video.MusicVideoTypes
import com.liora.android.data.video.VideoModeState
import com.liora.android.data.video.VideoPlaybackIntent
import com.liora.android.data.video.VideoTrackPolicy
import com.liora.android.extensions.ExtensionsService
import com.liora.android.extensions.audio.ProviderSourceRegistry
import com.liora.android.extensions.model.AnimatedArtwork
import com.liora.android.extensions.model.ArtistPageData
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderArtist
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.extensions.model.ProviderSearchResult
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.model.asSong
import com.liora.android.extensions.session.CapturedSession
import com.liora.android.extensions.session.WebLoginRequest
import com.liora.android.extensions.session.WebSessionMode
import com.liora.android.extensions.youtube.YoutubeResolver
import com.liora.android.service.DownloadService
import com.liora.android.service.PlaybackService
import com.liora.android.ui.components.AudioStreamQualityInfo
import java.io.File
import java.text.Normalizer
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.liora.android.ai.EnhancedTranslationRuntime
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.withPermit
import com.liora.android.automix.AutoMixManager

sealed class UiState {
    object Loading : UiState()
    data class Success(val songs: List<Song>) : UiState()
    data class Error(val message: String) : UiState()
}

data class AutoMixVisualState(
    val active: Boolean = false,
    val progress: Float = 0f,
    val elapsedMs: Long = 0L,
    val incomingSong: Song? = null,
    /** Progreso y beat de la mezcla en vuelo, o null entre blends. */
    val smartMixBlend: SmartMixBlend? = null,
    /** Cuando está activo, el analizador decide el timing y la longitud de la transición. */
    val smartFadeEnabled: Boolean = false,
    val insights: AutoMixManager.AutoMixInsights? = null,
)

/** Estado de avance de la reproducción, para la línea de progreso del mini reproductor. */
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
) {
    /** Fracción 0..1 lista para dibujar. */
    val fraction: Float
        get() = if (durationMs > 0L) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/** Opción de artista relacionada con la canción actual, lista para el selector del reproductor. */
data class PlayerArtistOption(
    val name: String,
    val artworkUrl: String? = null,
)

/**
 * La pestaña desde la que se abrió una colección.
 *
 * La colección pertenece a su pestaña de origen: al cambiar de pestaña no se
 * muestra, pero al volver a la de origen sigue abierta con su contenido y su
 * scroll, en vez de reiniciarse.
 */
enum class ProviderOrigin { HOME, LIBRARY, SEARCH }

/**
 * La ficha de un álbum o una lista que se ha abierto.
 *
 * La cabecera se pinta en cuanto se toca la tarjeta; las pistas llegan
 * después, para que la pantalla no espere a YouTube con la portada a medias.
 */
data class ProviderCollectionPage(
    val collection: ProviderCollection,
    val tracks: List<ProviderTrack> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val origin: ProviderOrigin = ProviderOrigin.SEARCH,
)

/** Estado de la biblioteca remota de YouTube Music que se muestra en Liora. */
data class YoutubeMusicLibraryState(
    val loading: Boolean = false,
    val playlists: List<ProviderCollection> = emptyList(),
    val albums: List<ProviderCollection> = emptyList(),
    val artists: List<ProviderCollection> = emptyList(),
    val recommendationShelves: List<ProviderHomeShelf> = emptyList(),
    val error: String? = null,
)

/** Estado de la importación de playlists de Spotify. */
data class SpotifyPlaylistsUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val playlists: List<SpotifyPlaylistSummary> = emptyList(),
    val error: String? = null,
    val importing: Boolean = false,
    val imported: Int = 0,
    val total: Int = 0,
    val importMessage: String? = null,
    /** Playlist de Liora creada al terminar una importación, para abrirla. */
    val importedPlaylistId: String? = null,
)

/** Estado de la importación de playlists de Apple Music. */
data class AppleMusicPlaylistsUiState(
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val playlists: List<AppleMusicPlaylistSummary> = emptyList(),
    val error: String? = null,
    val importing: Boolean = false,
    val imported: Int = 0,
    val total: Int = 0,
    val importMessage: String? = null,
    /** Playlist de Liora creada al terminar una importación, para abrirla. */
    val importedPlaylistId: String? = null,
    /** Hay una cuenta de Apple Music guardada y validada. */
    val connected: Boolean = false,
    /** Se están comprobando los tokens contra Apple. */
    val connecting: Boolean = false,
    /** Último error al conectar la cuenta de Apple Music. */
    val connectError: String? = null,
)

/**
 * Una ficha de navegación del Inicio: la página de un artista o una
 * categoría de estado de ánimo, con sus estanterías.
 */
data class ProviderBrowsePage(
    val title: String,
    val shelves: List<ProviderHomeShelf> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
) {
    val isEmpty: Boolean get() = !loading && shelves.isEmpty() && error == null
}

/** Pistas vecinas en la cola, para la vista previa al deslizar el mini reproductor. */
data class QueueNeighbors(
    val previous: Song? = null,
    val next: Song? = null,
)

/** Entrada identificable de la cola manual; el id distingue repeticiones de una misma canción. */
data class QueueUiItem(
    val id: String,
    val song: Song,
)

/**
 * En qué punto está la traducción de la letra actual.
 *
 * La traducción la pide el servicio de Unison: primero se le manda el bloque
 * de líneas y después se pintan ya traducidas.
 */
sealed interface LyricsTranslationState {
    /** Nada que traducir: la letra ya viene traducida o nadie lo ha pedido. */
    data object Idle : LyricsTranslationState

    /** Se está traduciendo línea a línea. */
    data class Translating(val done: Int, val total: Int) : LyricsTranslationState

    /** No se pudo traducir. */
    data class Failed(val message: String) : LyricsTranslationState
}

private fun containsNonLatinScript(text: String): Boolean =
    text.any { ch ->
        ch.isLetter() && Character.UnicodeScript.of(ch.code) !in setOf(
            Character.UnicodeScript.LATIN,
            Character.UnicodeScript.COMMON,
            Character.UnicodeScript.INHERITED,
        )
    }

/** Lo que se espera entre teclas antes de buscar en los proveedores. */
private const val SEARCH_DEBOUNCE_MS = 320L
private const val SEARCH_OVERALL_TIMEOUT_MS = 20_000L

/** Lo que se espera entre teclas antes de pedir sugerencias. */
private const val SUGGEST_DEBOUNCE_MS = 180L

/** Proveedores reales que sondea el selector de fuente (mismos ids que la UI). */
private val KnownLyricsProviderIds = listOf(
    "spicy",
    "apple_music",
    "qq_music",
    "kugou",
    "lrclib",
    "megalobiz",
    "genius",
)

/** ID reservado para el espejo local de «Me gusta» (la lista remota sigue siendo VLLM). */
private const val LIORA_LIKED_PLAYLIST_ID = "liora-liked-songs"

/** Claves de metadatos compartidas con PlaybackService a través de MediaSession. */
private const val EXTRA_PROVIDER_ID = "liora_provider_id"
private const val EXTRA_USER_QUEUE_ID = "liora_user_queue_id"

/** Formato de un ID de vídeo de YouTube. */
private val YOUTUBE_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

class MusicViewModel(
    private val repository: MediaRepository,
    private val prefs: LioraPrefs,
    private val cache: PlaybackCache,
    private val lyricsRepository: LioraLyricsRepository,
    private val translationRepository: LyricsTranslationRepository,
    /** El sistema de extensiones: los proveedores que aportan las extensiones. */
    private val extensions: ExtensionsService,
    /** Para borrar los archivos publicados en MediaStore o en el árbol SAF. */
    private val appContext: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    /** Todas las canciones leídas, antes de aplicar las carpetas excluidas. */
    private var allSongs: List<Song> = emptyList()
    private var songsLoadJob: Job? = null
    private var downloadedKeysJob: Job? = null

    /** Carpetas con audio, para el selector de Ajustes. */
    private val _folders = MutableStateFlow<List<AudioFolder>>(emptyList())
    val folders: StateFlow<List<AudioFolder>> = _folders.asStateFlow()

    private val _excludedFolders = MutableStateFlow(prefs.excludedFolders)
    val excludedFolders: StateFlow<Set<String>> = _excludedFolders.asStateFlow()

    /** Verdadero si Liora oculta los sonidos del sistema de la biblioteca. */
    private val _filterSystemSounds = MutableStateFlow(prefs.filterSystemSounds)
    val filterSystemSounds: StateFlow<Boolean> = _filterSystemSounds.asStateFlow()

    /** Activa el ensanchamiento estéreo psicoacústico del reproductor. */
    private val _spatialAudio = MutableStateFlow(prefs.spatialAudio)
    val spatialAudio: StateFlow<Boolean> = _spatialAudio.asStateFlow()

    /** Activa AutoMix, que calcula y mezcla el final de A con la entrada de B. */
    private val _autoMix = MutableStateFlow(prefs.autoMix)
    val autoMix: StateFlow<Boolean> = _autoMix.asStateFlow()

    private val _crossfadeSeconds = MutableStateFlow(prefs.crossfadeSeconds)
    val crossfadeSeconds: StateFlow<Int> = _crossfadeSeconds.asStateFlow()

    /** Deja que el analizador de AutoMix decida el timing y la longitud de la
     * transición a partir del tempo, energía y estructura de cada pista,
     * en vez de usar un crossfade fijo. */
    private val _smartFadeEnabled = MutableStateFlow(prefs.smartFadeEnabled)
    val smartFadeEnabled: StateFlow<Boolean> = _smartFadeEnabled.asStateFlow()

    /** Recorta automáticamente las pausas de más de un segundo dentro de una
     * canción antes de mezclarla. */
    private val _skipSilence = MutableStateFlow(prefs.skipSilence)
    val skipSilence: StateFlow<Boolean> = _skipSilence.asStateFlow()

    /** Pausa la reproducción cuando el volumen multimedia del teléfono llega a 0. */
    private val _pauseOnZeroVolume = MutableStateFlow(prefs.pauseOnZeroVolume)
    val pauseOnZeroVolume: StateFlow<Boolean> = _pauseOnZeroVolume.asStateFlow()

    /** Verdadero mientras hay una transición AutoMix realmente mezclando. */
    private val _isMixing = MutableStateFlow(false)
    val isMixing: StateFlow<Boolean> = _isMixing.asStateFlow()

    private val _mixVisualState = MutableStateFlow(AutoMixVisualState())
    val mixVisualState: StateFlow<AutoMixVisualState> = _mixVisualState.asStateFlow()

    /** Verdadero mientras "Leer carpetas" está releyendo el teléfono. */
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _cacheMaxMb = MutableStateFlow(prefs.cacheMaxMb)
    val cacheMaxMb: StateFlow<Int> = _cacheMaxMb.asStateFlow()

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    /** Cuántas pistas tienen ya sus letras guardadas con ellas. */
    private val _storedLyricsCount = MutableStateFlow(0)
    val storedLyricsCount: StateFlow<Int> = _storedLyricsCount.asStateFlow()

    /**
     * Si hay una red con la que hablar con los proveedores.
     *
     * La biblioteca usa esta señal para atenuar las pistas de un álbum que no
     * están descargadas: sin conexión no se pueden reproducir ni descargar.
     */
    private val _isOnline = MutableStateFlow(currentNetworkAvailable())
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    init {
        // AutoMix y el crossfade fijo no pueden estar activos a la vez. Si la
        // configuración quedó con ambos encendidos, AutoMix gana y el
        // crossfade se apaga.
        if (prefs.autoMix && prefs.crossfadeSeconds > 0) {
            prefs.crossfadeSeconds = 0
            _crossfadeSeconds.value = 0
        }

        registerNetworkMonitor()
        observeAutoMixVisuals()

        // Expone el indicador público de "mezclando" de AutoMixManager,
        // publicado por PlaybackService en LioraApplication.autoMixManager.
        viewModelScope.launch {
            val app = appContext as LioraApplication
            while (isActive) {
                val mgr = app.autoMixManager
                if (mgr != null) {
                    launch { mgr.isMixing.collect { _isMixing.value = it } }
                    launch {
                        mgr.smartMixBlend.collect { blend ->
                            val current = _mixVisualState.value
                            _mixVisualState.value = current.copy(smartMixBlend = blend)
                        }
                    }
                    launch {
                        mgr.insights.collect { info ->
                            val current = _mixVisualState.value
                            _mixVisualState.value = current.copy(insights = info)
                        }
                    }
                    return@launch
                }
                delay(200)
            }
        }

        // Expone smartFadeEnabled en el estado visual para que la UI pueda mostrarlo.
        viewModelScope.launch {
            _smartFadeEnabled.collect { enabled ->
                val current = _mixVisualState.value
                _mixVisualState.value = current.copy(smartFadeEnabled = enabled)
            }
        }
    }

    fun refreshAutoMixInsights() {
        (appContext as? LioraApplication)?.autoMixManager?.refreshInsights()
    }

    private fun observeAutoMixVisuals() {
        viewModelScope.launch {
            isMixing.collectLatest { mixing ->
                if (mixing) {
                    val targetSong = _neighbors.value.next
                    val mgr = (appContext.applicationContext as? LioraApplication)?.autoMixManager
                    val mixDurationMs = mgr?.mixDurationMs?.value ?: 12_000L
                    val startTime = SystemClock.elapsedRealtime()
                    val lockedIncoming = targetSong ?: _mixVisualState.value.incomingSong

                    _isPlaying.value = true
                    while (isActive) {
                        val elapsed = SystemClock.elapsedRealtime() - startTime
                        val fraction = (elapsed.toFloat() / mixDurationMs).coerceIn(0f, 1f)
                        val blend = mgr?.smartMixBlend?.value ?: _mixVisualState.value.smartMixBlend
                        _mixVisualState.value = _mixVisualState.value.copy(
                            active = true,
                            progress = blend?.progress ?: fraction,
                            elapsedMs = elapsed,
                            incomingSong = _mixVisualState.value.incomingSong ?: lockedIncoming,
                            smartMixBlend = blend,
                        )
                        refreshProgress()
                        refreshSkipAvailability()
                        delay(32L)
                    }
                } else {
                    val currentMix = _mixVisualState.value
                    // Si ExoPlayer todavía no cambia a la canción B, mantenemos el 100% en B
                    // hasta que onMediaItemTransition dispare publishSong(B)
                    if (currentMix.active && currentMix.incomingSong != null &&
                        _currentSong.value?.id != currentMix.incomingSong.id
                    ) {
                        _mixVisualState.value = currentMix.copy(progress = 1f)
                        delay(500L)
                    }
                    _mixVisualState.value = AutoMixVisualState()
                    refreshProgress()
                        refreshSkipAvailability()
                }
            }
        }
    }

    private fun registerNetworkMonitor() {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                _isOnline.value = currentNetworkAvailable()
            }

            override fun onLost(network: Network) {
                _isOnline.value = currentNetworkAvailable()
            }

            override fun onCapabilitiesChanged(
                network: Network,
                capabilities: NetworkCapabilities,
            ) {
                _isOnline.value = capabilities.hasCapability(
                    NetworkCapabilities.NET_CAPABILITY_INTERNET,
                )
            }
        }
        networkCallback = callback
        runCatching { manager.registerDefaultNetworkCallback(callback) }
    }

    private fun currentNetworkAvailable(): Boolean {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    init {
        // Deja la caché dentro del límite elegido y calcula cuánto ocupa.
        viewModelScope.launch(Dispatchers.IO) {
            cache.trimTo(prefs.cacheMaxMb)
            _cacheBytes.value = cache.usageBytes()
        }
        refreshStoredLyricsCount()
    }

    /** Cuenta las pistas que ya tienen sus letras guardadas. */
    fun refreshStoredLyricsCount() {
        viewModelScope.launch(Dispatchers.IO) {
            _storedLyricsCount.value =
                runCatching { lyricsRepository.storedCount() }.getOrDefault(0)
        }
    }

    /**
     * Borra las letras guardadas: la próxima vez que suene cada pista, sus
     * letras se buscan otra vez.
     */
    fun clearStoredLyrics() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { lyricsRepository.clearStored() }
            }
            // El espejo en memoria se vacía aquí, en el hilo principal, que es
            // el único que lo consulta.
            lyricsBySong.clear()
            _storedLyricsCount.value = 0
        }
    }

    private val _currentSong = MutableStateFlow<Song?>(null)
    val currentSong: StateFlow<Song?> = _currentSong.asStateFlow()

    val currentAudioQuality: StateFlow<AudioStreamQualityInfo?> =
        PlaybackService.currentAudioQuality

    /**
     * La portada animada de la canción actual, si una extensión activa la
     * conoce. La interfaz la pinta encima de la carátula quieta, que sigue
     * sirviendo de respaldo y de color para el fondo.
     */
    private val _animatedArtwork = MutableStateFlow<AnimatedArtwork?>(null)
    val animatedArtwork: StateFlow<AnimatedArtwork?> = _animatedArtwork.asStateFlow()

    val customAnimatedArtworkUrl: StateFlow<String> = MutableStateFlow(prefs.customAnimatedArtworkUrl).asStateFlow()

    private var animatedArtworkJob: Job? = null

    /** La canción cuya portada animada ya se está buscando o ya se buscó. */
    private var animatedArtworkKey: String? = null

    /** Vuelve a pedir la portada animada cuando cambian las extensiones. */
    private fun observeExtensionChanges() {
        viewModelScope.launch {
            extensions.revision.collectLatest { revision ->
                // La primera lectura también cuenta: si las extensiones ya
                // estaban cargadas antes de crearse el ViewModel, esta es la
                // única señal que tendremos para resolver la portada.
                if (revision > 0 || _currentSong.value != null) {
                    resolveAnimatedArtwork(_currentSong.value, force = true)
                }
            }
        }
    }

    // Tiene que ir detrás de _currentSong y _animatedArtwork: un init anterior
    // ejecutaría la suscripción con esos flujos aún sin construir.
    init {
        observeExtensionChanges()
    }

    /** Reproducciones recientes guardadas en el dispositivo. */
    private val _playbackHistory = MutableStateFlow(prefs.playbackHistory())
    val playbackHistory: StateFlow<List<PlaybackHistoryEntry>> = _playbackHistory.asStateFlow()

    /** Letras sincronizadas de la canción actual; llegan solas al cambiar de pista. */
    private val _lyrics = MutableStateFlow<List<LyricLine>>(emptyList())
    val lyrics: StateFlow<List<LyricLine>> = _lyrics.asStateFlow()

    /** Verdadero mientras se buscan las letras de la canción actual. */
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading.asStateFlow()

    /** Proveedor y créditos de las letras actuales, para la atribución del panel. */
    private val _lyricsAttribution = MutableStateFlow<LyricsAttribution?>(null)
    val lyricsAttribution: StateFlow<LyricsAttribution?> = _lyricsAttribution.asStateFlow()

    /**
     * Fuente de letras elegida a mano («Cambiar fuente»); `null` = automática.
     * Se persiste en [LioraPrefs.lyricsSourceId] y se respeta en cada carga.
     */
    private val _lyricsSourceId = MutableStateFlow(prefs.lyricsSourceId)
    val lyricsSourceId: StateFlow<String?> = _lyricsSourceId.asStateFlow()

    /**
     * Disponibilidad real de cada fuente de letras para la canción actual.
     * La hoja de «Fuente de letras» en modo Pixel la usa para marcar las que
     * no tienen letra y no dejar elegirlas.
     */
    private val _lyricsSourceProbes = MutableStateFlow<Map<String, LyricsSourceProbe>>(emptyMap())
    val lyricsSourceProbes: StateFlow<Map<String, LyricsSourceProbe>> =
        _lyricsSourceProbes.asStateFlow()

    private var lyricsProbeJob: Job? = null
    private var lyricsProbeSongId: Long? = null

    /** En qué punto está la traducción de la letra actual. */
    private val _lyricsTranslation =
        MutableStateFlow<LyricsTranslationState>(LyricsTranslationState.Idle)
    val lyricsTranslation: StateFlow<LyricsTranslationState> = _lyricsTranslation.asStateFlow()

    /** Lo que han encontrado los proveedores: pistas, álbumes, listas y artista. */
    private val _providerResults = MutableStateFlow(ProviderSearchResult())
    val providerResults: StateFlow<ProviderSearchResult> = _providerResults.asStateFlow()

    /** Verdadero mientras los proveedores están buscando. */
    private val _providerSearching = MutableStateFlow(false)
    val providerSearching: StateFlow<Boolean> = _providerSearching.asStateFlow()

    /** La ficha de álbum o lista abierta, si hay alguna. */
    private val _providerCollection = MutableStateFlow<ProviderCollectionPage?>(null)
    val providerCollection: StateFlow<ProviderCollectionPage?> = _providerCollection.asStateFlow()

    /** Contexto actual de reproducción para el encabezado del reproductor ("Reproduciendo de ..."). */
    private val _playbackContextTitle = MutableStateFlow<String>("Selecciones rápidas")
    val playbackContextTitle: StateFlow<String> = _playbackContextTitle.asStateFlow()

    /**
     * El artista abierto desde la búsqueda.
     *
     * Vive en el ViewModel (y no en la pantalla) para que la ficha sobreviva
     * al cierre de la búsqueda y a los cambios de pestaña: volver a buscar no
     * debe perder lo que el usuario ya estaba viendo.
     */
    private val _openArtistPage = MutableStateFlow<ArtistPageData?>(null)
    val openArtistPage: StateFlow<ArtistPageData?> = _openArtistPage.asStateFlow()

    /** Verdadero cuando la ficha del artista enseña la discografía completa. */
    private val _artistDiscography = MutableStateFlow(false)
    val artistDiscography: StateFlow<Boolean> = _artistDiscography.asStateFlow()

    /**
     * El catálogo de Inicio de YouTube Music.
     *
     * Es independiente de la biblioteca local: si la extensión de YouTube
     * Music no está instalada, la lista queda vacía y el Inicio sigue
     * enseñando las canciones del teléfono.
     */
    private val _homeShelves = MutableStateFlow<List<ProviderHomeShelf>>(emptyList())
    val homeShelves: StateFlow<List<ProviderHomeShelf>> = _homeShelves.asStateFlow()

    // Arranca cargando: el Inicio espera a que esta primera carga termine para
    // revelar su contenido, no antes.
    private val _homeLoading = MutableStateFlow(true)
    val homeLoading: StateFlow<Boolean> = _homeLoading.asStateFlow()

    /** Se está pidiendo la página siguiente del Inicio. */
    private val _homeLoadingMore = MutableStateFlow(false)
    val homeLoadingMore: StateFlow<Boolean> = _homeLoadingMore.asStateFlow()

    private var homeContinuation: String? = null
    private var homeLoaded = false
    private var homeJob: Job? = null
    private var lastHomeSessionKey: String? = null
    private var homeSessionInitialized = false
    private val providerHomeDiskCache = ProviderHomeDiskCache(appContext)
    private val providerCollectionDiskCache = ProviderCollectionDiskCache(appContext)

    /** La ficha de navegación abierta (artista o categoría), si hay alguna. */
    private val _homeBrowse = MutableStateFlow<ProviderBrowsePage?>(null)
    val homeBrowse: StateFlow<ProviderBrowsePage?> = _homeBrowse.asStateFlow()

    private var homeBrowseJob: Job? = null

    /** El filtro activo de la búsqueda de catálogo. */
    private val _searchFilter = MutableStateFlow(YoutubeResolver.SearchFilter.ALL)
    val searchFilter: StateFlow<YoutubeResolver.SearchFilter> = _searchFilter.asStateFlow()

    /** Verdadero mientras se pide la página siguiente de resultados. */
    private val _searchLoadingMore = MutableStateFlow(false)
    val searchLoadingMore: StateFlow<Boolean> = _searchLoadingMore.asStateFlow()

    /** Las sugerencias de texto de YouTube Music para el campo. */
    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private var searchContinuation: String? = null
    private var providerQuery = ""
    private var providerSearchGeneration = 0L
    private var suggestionJob: Job? = null
    private var suggestionQuery = ""

    /**
     * El error de traducción pendiente de enseñar.
     *
     * Se limpia en cuanto se cierra el diálogo, así que el mismo fallo no
     * vuelve a aparecer en cada recomposición.
     */
    private val _translationError = MutableStateFlow<String?>(null)
    val translationError: StateFlow<String?> = _translationError.asStateFlow()

    /** Cierra el diálogo de error: el fallo ya se ha visto. */
    fun dismissTranslationError() {
        _translationError.value = null
    }

    /** La traducción en marcha: al cambiar de canción se cancela. */
    private var translationJob: Job? = null

    /**
     * La comprobación de Spicy en segundo plano. Nunca pone la letra en
     * "cargando": la que ya se ve sigue visible hasta que haya otra mejor.
     */
    private var lyricsVerificationJob: Job? = null

    /** Canción para la que está corriendo la verificación (o la última). */
    private var lyricsVerificationSongId: Long? = null

    /** La letra tal como la trae la fuente, sin traducir. */
    private var lyricsOriginal: List<LyricLine> = emptyList()

    /** La letra traducida, si la hay; vacía mientras no la haya. */
    private var lyricsTranslated: List<LyricLine> = emptyList()

    /** Si la letra que se ve es la traducida. */
    private val _lyricsTranslationVisible = MutableStateFlow(false)

    private val _lyricsEnhancedTranslation = MutableStateFlow(prefs.lyricsEnhancedTranslation)
    val lyricsEnhancedTranslation: StateFlow<Boolean> = _lyricsEnhancedTranslation.asStateFlow()

    private val _activePlayer = MutableStateFlow<androidx.media3.common.Player?>(null)
    val activePlayer: StateFlow<androidx.media3.common.Player?> = _activePlayer.asStateFlow()

    fun setLyricsEnhancedTranslation(enabled: Boolean) {
        prefs.lyricsEnhancedTranslation = enabled
        _lyricsEnhancedTranslation.value = enabled
    }

    val lyricsTranslationVisible: StateFlow<Boolean> = _lyricsTranslationVisible.asStateFlow()

    init {
        viewModelScope.launch {
            _currentSong
                .distinctUntilChangedBy { it?.id }
                .collectLatest { song ->
                    _lyricsLoading.value = false
                    translationJob?.cancel()
                    translationJob = null
                    lyricsVerificationJob?.cancel()
                    lyricsVerificationJob = null
                    lyricsVerificationSongId = null
                    lyricsProbeJob?.cancel()
                    lyricsProbeJob = null
                    lyricsProbeSongId = null
                    _lyricsSourceProbes.value = emptyMap()
                    _lyricsTranslation.value = LyricsTranslationState.Idle
                    lyricsOriginal = emptyList()
                    lyricsTranslated = emptyList()
                    _lyricsTranslationVisible.value = false
                    if (song == null) {
                        _lyrics.value = emptyList()
                        _lyricsAttribution.value = null
                        return@collectLatest
                    }
                    _lyrics.value = emptyList()
                    _lyricsAttribution.value = null

                    val forcedSourceId = _lyricsSourceId.value
                    if (forcedSourceId == null) {
                        val stored = runCatching { lyricsRepository.storedLyrics(song) }
                            .getOrNull()
                        if (stored != null) {
                            publishLyrics(song, stored)
                            startLyricsVerification(song)
                            return@collectLatest
                        }
                    }

                    _lyricsLoading.value = true
                    val result = runCatching { lyricsRepository.findLyrics(song, forcedSourceId) }
                        .getOrDefault(LyricsResult())
                    if (_currentSong.value?.id != song.id) return@collectLatest
                    publishLyrics(song, result)
                    _lyricsLoading.value = false
                    refreshStoredLyricsCount()
                    startLyricsVerification(song)
                }
        }
    }

    /**
     * Fija la fuente de letras (o vuelve a «Automático» con `null`) y recarga
     * la letra de la pista actual desde ese proveedor. La elección persisiste
     * y manda sobre la verificación automática de Spicy.
     */
    fun setLyricsSource(sourceId: String?) {
        if (sourceId != null &&
            _lyricsSourceProbes.value[sourceId]?.availability != LyricsSourceAvailability.Available
        ) {
            return
        }
        if (_lyricsSourceId.value == sourceId) return
        _lyricsSourceId.value = sourceId
        prefs.lyricsSourceId = sourceId

        val song = _currentSong.value ?: return
        lyricsVerificationJob?.cancel()
        lyricsVerificationJob = null
        lyricsVerificationSongId = null
        translationJob?.cancel()
        translationJob = null
        _lyricsTranslation.value = LyricsTranslationState.Idle
        lyricsOriginal = emptyList()
        lyricsTranslated = emptyList()
        _lyricsTranslationVisible.value = false

        viewModelScope.launch {
            _lyricsLoading.value = true
            val result = runCatching {
                lyricsRepository.findLyrics(song, sourceId)
            }.getOrDefault(LyricsResult())
            if (_currentSong.value?.id != song.id) return@launch
            publishLyrics(song, result)
            _lyricsLoading.value = false
            refreshStoredLyricsCount()
            if (sourceId == null) startLyricsVerification(song)
        }
    }

    /**
     * Sondea en paralelo las fuentes de letras para la canción actual. Se
     * llama al abrir el selector de fuente en modo Pixel; cada resultado
     * actualiza su fila en cuanto llega.
     */
    fun refreshLyricsSourceAvailability() {
        val song = _currentSong.value ?: return
        if (lyricsProbeSongId == song.id && lyricsProbeJob?.isActive == true) return
        lyricsProbeJob?.cancel()
        lyricsProbeSongId = song.id
        _lyricsSourceProbes.value = KnownLyricsProviderIds.associateWith { providerId ->
            LyricsSourceProbe(providerId, LyricsSourceAvailability.Checking)
        }
        lyricsProbeJob = viewModelScope.launch {
            lyricsRepository.probeSources(song, KnownLyricsProviderIds) { probe ->
                if (_currentSong.value?.id == song.id) {
                    _lyricsSourceProbes.update { current ->
                        current + (probe.providerId to probe)
                    }
                }
            }
        }
    }

    /**
     * Las letras ya resueltas de cada pista, para que la canción vaya siempre
     * con las suyas. Es el espejo en memoria de lo que está guardado en disco.
     */
    private val lyricsBySong = mutableMapOf<Long, LyricsResult>()

    private fun publishLyrics(song: Song, result: LyricsResult) {
        lyricsBySong[song.id] = result
        if (_currentSong.value?.id != song.id) return
        lyricsOriginal = result.lines
        lyricsTranslated = result.lines.withTranslationText()
        _lyrics.value = result.lines
        _lyricsAttribution.value = result.attribution
        _currentSong.value = song.copy(lyrics = result)
    }

    private fun List<LyricLine>.withTranslationText(): List<LyricLine> {
        // La traducción se conserva como subtítulo: el texto original sigue en
        // la línea y la traducción se pinta debajo, en vez de sustituirla.
        return if (any { !it.translation.isNullOrBlank() }) this else emptyList()
    }

    /** Registra cambios reales de pista, incluidos los saltos automáticos de cola. */
    private fun recordPlaybackHistory(mediaItem: MediaItem?) {
        if (mediaItem == null) return
        val song = songOf(mediaItem) ?: return
        val provider = _providerTrack.value
        val playedAt = System.currentTimeMillis()
        val playStamp = "$playedAt-${System.nanoTime()}"
        val entry = if (provider != null) {
            PlaybackHistoryEntry(
                key = "provider:${provider.providerId}:${provider.id}:$playStamp",
                title = provider.title.ifBlank { song.title },
                artist = provider.artist.ifBlank { song.artist },
                album = provider.album.ifBlank { song.album },
                artworkUrl = provider.artworkUrl,
                providerTrack = provider,
                playedAt = playedAt,
            )
        } else {
            PlaybackHistoryEntry(
                key = "local:${song.id}:$playStamp",
                title = song.title,
                artist = song.artist,
                album = song.album,
                localSongId = song.id,
                playedAt = playedAt,
            )
        }
        prefs.addPlaybackHistory(entry)
        _playbackHistory.value = prefs.playbackHistory()
    }

    /** Reproduce una entrada del historial si la pista sigue disponible. */
    fun playHistoryEntry(entry: PlaybackHistoryEntry) {
        entry.providerTrack?.let { track ->
            playProviderTrack(track)
            return
        }
        val songId = entry.localSongId ?: return
        val song = (_uiState.value as? UiState.Success)?.songs
            ?.firstOrNull { it.id == songId }
            ?: return
        playSong(song)
    }

    fun clearPlaybackHistory() {
        prefs.clearPlaybackHistory()
        _playbackHistory.value = emptyList()
    }

    /**
     * Pide la portada animada de [song] y publica la que corresponda.
     *
     * Se cancela la búsqueda anterior: si el usuario salta de canción, la
     * respuesta que llegue tarde no puede pisar la portada de la nueva.
     */
    private fun resolveAnimatedArtwork(song: Song?, force: Boolean = false) {
        if (song == null) {
            animatedArtworkJob?.cancel()
            animatedArtworkKey = null
            _animatedArtwork.value = null
            return
        }
        if (song.title.isBlank() && song.album.isBlank()) {
            _animatedArtwork.value = null
            return
        }
        val songId = song.id
        val title = song.title
        val artist = song.artist
        val album = song.album
        val key = "$songId|$title|$artist|$album"
        // La pista se publica varias veces seguidas (cola, servicio,
        // transición). Sin esta guarda, cada publicación cancelaría la
        // búsqueda anterior y la portada no llegaría nunca.
        if (!force && key == animatedArtworkKey) return
        animatedArtworkKey = key
        animatedArtworkJob?.cancel()
        _animatedArtwork.value = null
        val spotifyTrackId = song.spotifyTrackId
        animatedArtworkJob = viewModelScope.launch {
            val artwork = runCatching {
                /*
                 * Primero el Canvas real de Spotify (si el usuario conectó su
                 * cuenta), porque es el que corresponde a lo que suena en
                 * Spotify. Si no hay sesión o esa pista no tiene canvas, se
                 * cae a la extensión de portadas animadas de Apple.
                 */
                extensions.spotifyCanvas.canvas(
                    title = title,
                    artist = artist,
                    album = album,
                    spotifyTrackId = spotifyTrackId,
                ) ?: extensions.animatedArtwork(title, artist, album)
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                com.liora.android.extensions.ExtLog.w(
                    "Portada animada: fallo al resolver '$title': ${error.message}",
                )
            }.getOrNull()
            if (_currentSong.value?.id == songId) {
                _animatedArtwork.value = artwork
            }
        }
    }

    /**
     * Vuelve a buscar la portada animada de la canción actual.
     *
     * Lo usa Ajustes al conectar o desconectar Spotify Canvas: el cambio de
     * sesión no pasa por el flujo de extensiones, así que hay que pedirlo a
     * mano para que el reproductor lo note sin cambiar de canción.
     */
    suspend fun resolveAnimatedArtworkFor(song: Song): AnimatedArtwork? {
        return runCatching {
            val customUrl = prefs.customAnimatedArtworkUrl.trim()
            if (customUrl.isNotBlank()) {
                return@runCatching AnimatedArtwork(url = customUrl, providerId = "custom-url")
            }
            extensions.animatedArtwork(song.title, song.artist, song.album)
        }.getOrNull()
    }

    fun setCustomAnimatedArtworkUrl(url: String) {
        prefs.customAnimatedArtworkUrl = url
        (customAnimatedArtworkUrl as? MutableStateFlow)?.value = url
        refreshAnimatedArtwork()
    }

    fun refreshAnimatedArtwork() {
        extensions.spotifyCanvas.invalidate()
        resolveAnimatedArtwork(_currentSong.value, force = true)
    }

    private fun publishSong(song: Song?) {
        if (song == null) {
            Log.w("LioraTraduce", "publishSong(null): se vacía la canción actual")
        }
        if (_currentSong.value?.id != song?.id) {
            _animatedArtwork.value = null
        }
        if (song != null && _mixVisualState.value.active &&
            !_isMixing.value &&
            song.id == _mixVisualState.value.incomingSong?.id
        ) {
            _mixVisualState.value = _mixVisualState.value.copy(
                active = false,
                progress = 0f,
                elapsedMs = 0L,
                incomingSong = null,
                smartMixBlend = null,
            )
        }

        _currentSong.value = song?.let { current ->
            lyricsBySong[current.id]?.let { current.copy(lyrics = it) } ?: current
        }
        resolveAnimatedArtwork(song)
        if (song != null && playingUserQueueEntry && song.id != activeUserQueueEntry?.song?.id) {
            playingUserQueueEntry = false
            activeUserQueueEntry = null
            queueResumePoint = null
        }
        if (song != null && !playingUserQueueEntry) {
            val contextIndex = when {
                manualQueue.isNotEmpty() -> manualQueueIndex
                providerQueue.isNotEmpty() -> providerQueueIndex
                else -> currentContextIndexInController()
                    .takeIf { it in queue.indices }
                    ?: queue.indexOfLast { it.id == song.id }
            }
            if (contextIndex >= 0) _queueCurrentIndex.value = contextIndex
            if (userQueue.isNotEmpty()) queueResumePoint = captureQueueResumePoint()
        }
        if (song != null) refreshNotificationArtwork(song)
    }

    fun requestLyricsTranslation() {
        val song = _currentSong.value ?: return
        val lines = lyricsOriginal
        if (lines.isEmpty()) return

        val alreadyHasEverything = lines.none { line ->
            line.translation.isNullOrBlank() ||
                    (containsNonLatinScript(line.text) && line.transliteration.isNullOrBlank()) ||
                    // Las voces en off no vienen traducidas de serie: si hay,
                    // toca pasar por el traductor para cubrirlas.
                    line.background.isNotEmpty()
        }
        if (alreadyHasEverything) {
            lyricsTranslated = lines.withTranslationText()
            _lyricsTranslationVisible.value = true
            _lyrics.value = lyricsTranslated
            return
        }

        Log.i("LioraTraduce", "Petición de traducción para ${song.title}")
        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            Log.i("LioraTraduce", "Antes de runtime.get para ${song.title}")
            val runtime = EnhancedTranslationRuntime.get(appContext)
            val ready = runtime.modelManager.isModelReady()
            val useEnhanced = prefs.lyricsEnhancedTranslation && ready
            Log.i(
                "LioraTraduce",
                "Runtime listo: enhanced=${prefs.lyricsEnhancedTranslation}, ready=$ready, useEnhanced=$useEnhanced"
            )

            if (useEnhanced) {
                _lyricsTranslation.value = LyricsTranslationState.Translating(0, lines.size)
                val trackId = _providerTrack.value?.let { "${it.providerId}:${it.id}" }
                    ?: "local:${song.id}"

                val outcome = runCatching {
                    runtime.translator.translateAndRomanizeToSpanish(
                        trackId,
                        lines
                    ) { done, total ->
                        _lyricsTranslation.value = LyricsTranslationState.Translating(done, total)
                    }
                }
                if (_currentSong.value?.id != song.id) return@launch

                outcome
                    .onSuccess { annotations ->
                        val merged = lines.mapIndexed { index, line ->
                            val ann = annotations[index] ?: return@mapIndexed line
                            val nextTranslation =
                                ann.translationEs?.takeIf { it.isNotBlank() } ?: line.translation
                            val nextTransliteration =
                                ann.romanization?.takeIf { it.isNotBlank() } ?: line.transliteration
                            line.copy(
                                translation = nextTranslation,
                                transliteration = nextTransliteration,
                            )
                        }
                        applyTranslatedLines(song, merged)
                    }
                    .onFailure { error ->
                        _lyricsTranslation.value = LyricsTranslationState.Idle
                        _translationError.value = translationErrorMessage(error)
                    }
                return@launch
            }

            val target = prefs.lyricsTranslationLanguage
            val outcome = runCatching {
                translationRepository.translateWithTransliteration(
                    song,
                    lines,
                    target
                ) { progress ->
                    _lyricsTranslation.value = when (progress) {
                        is LyricsTranslationProgress.Translating ->
                            LyricsTranslationState.Translating(progress.done, progress.total)
                    }
                }
            }
            if (_currentSong.value?.id != song.id) return@launch
            outcome
                .onSuccess { batch ->
                    val merged = lines.mapIndexed { index, line ->
                        val translatedText = batch.translations.getOrNull(index).orEmpty()
                        val aiRomanization = batch.transliterations
                            .getOrNull(index)
                            ?.takeIf { it.isNotBlank() }
                        // Las voces en off / coros de fondo también se traducen:
                        // si el traductor las devolvió, sustituyen a las originales.
                        val background =
                            batch.backgroundTranslations.getOrNull(index)?.let { translated ->
                                line.background.mapIndexed { bgIndex, offLine ->
                                    val text =
                                        translated.getOrNull(bgIndex)?.takeIf { it.isNotBlank() }
                                    if (text == null) offLine else offLine.copy(text = text)
                                }
                            } ?: line.background
                        line.copy(
                            translation = if (translatedText.isBlank()) line.translation else translatedText,
                            transliteration = aiRomanization ?: line.transliteration,
                            background = background,
                        )
                    }
                    applyTranslatedLines(song, merged)
                }
                .onFailure { error ->
                    _lyricsTranslation.value = LyricsTranslationState.Idle
                    _translationError.value = translationErrorMessage(error)
                }
        }
    }

    private suspend fun applyTranslatedLines(song: Song, merged: List<LyricLine>) {
        val updatedResult = (lyricsBySong[song.id] ?: LyricsResult(
            lines = merged,
            attribution = _lyricsAttribution.value,
        )).copy(lines = merged)

        lyricsOriginal = merged
        lyricsTranslated = merged.withTranslationText()
        lyricsBySong[song.id] = updatedResult
        _currentSong.value = song.copy(lyrics = updatedResult)
        _lyricsTranslationVisible.value = true
        _lyrics.value = lyricsTranslated
        _lyricsTranslation.value = LyricsTranslationState.Idle

        runCatching {
            lyricsRepository.saveLyrics(
                song = song,
                result = updatedResult,
            )
        }
    }

    /**
     * Comprueba en segundo plano si Spicy tiene una versión comunitaria de la
     * letra que ya está sonando.
     *
     * No toca el estado de carga ni vacía la letra actual: si la verificación
     * no encuentra nada, lo que se está viendo se queda tal cual. Tampoco pisa
     * una traducción que el usuario tenga delante o que esté en marcha.
     */
    private fun startLyricsVerification(song: Song) {
        // Con fuente forzada manda la elección del usuario: Spicy no la pisa.
        if (_lyricsSourceId.value != null) return
        if (lyricsVerificationSongId == song.id && lyricsVerificationJob?.isActive == true) {
            return
        }
        lyricsVerificationSongId = song.id
        lyricsVerificationJob?.cancel()
        lyricsVerificationJob = viewModelScope.launch {
            val candidate = runCatching { lyricsRepository.verifyWithSpicy(song) }
                .getOrNull()
                ?: return@launch
            if (candidate.lines.isEmpty()) return@launch
            if (_currentSong.value?.id != song.id) return@launch
            if (_lyricsTranslationVisible.value) return@launch
            if (_lyricsTranslation.value is LyricsTranslationState.Translating) return@launch

            val current = lyricsBySong[song.id] ?: return@launch
            val currentHasWordTiming = current.lines.any { it.words.isNotEmpty() }
            val candidateHasWordTiming = candidate.lines.any { it.words.isNotEmpty() }
            if (currentHasWordTiming && !candidateHasWordTiming) return@launch
            if (!isNewerLyrics(current, candidate)) return@launch

            publishLyrics(song, candidate)
            runCatching {
                lyricsRepository.saveLyrics(song = song, result = candidate)
            }
            refreshStoredLyricsCount()
        }
    }

    /**
     * Evita republicar la misma letra. Basta con que cambie el proveedor (por
     * ejemplo, una versión comunitaria de Spicy) o cualquiera de las líneas.
     */
    private fun isNewerLyrics(current: LyricsResult, candidate: LyricsResult): Boolean {
        if (current.attribution?.providerName != candidate.attribution?.providerName) {
            return true
        }
        if (current.lines.size != candidate.lines.size) return true
        return current.lines.indices.any { index ->
            val before = current.lines[index]
            val after = candidate.lines[index]
            before.text != after.text ||
                    before.startMs != after.startMs ||
                    before.endMs != after.endMs
        }
    }

    private fun translationErrorMessage(error: Throwable): String {
        val reason = error.message.orEmpty()
        return when {
            reason.isBlank() -> "No se pudo traducir la letra."
            else -> reason
        }
    }

    fun setLyricsTranslationVisible(visible: Boolean) {
        if (!visible) {
            _lyricsTranslationVisible.value = false
            _lyrics.value = lyricsOriginal
            return
        }
        if (lyricsTranslated.isNotEmpty()) {
            _lyricsTranslationVisible.value = true
            _lyrics.value = lyricsTranslated
            return
        }
        if (lyricsOriginal.any { !it.translation.isNullOrBlank() }) {
            lyricsTranslated = lyricsOriginal.withTranslationText()
            _lyricsTranslationVisible.value = true
            _lyrics.value = lyricsTranslated
            return
        }
        requestLyricsTranslation()
    }

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _videoModeState = MutableStateFlow<VideoModeState>(VideoModeState.AudioOnly)
    val videoModeState: StateFlow<VideoModeState> = _videoModeState.asStateFlow()

    /**
     * Cambia el estado de vídeo dejando en el registro el motivo. El modo es
     * fácil de perder entre la petición del usuario y la llegada del flujo,
     * así que cada transición dice de dónde viene.
     */
    private fun setVideoState(next: VideoModeState, reason: String) {
        if (_videoModeState.value == next) return
        Log.i("LioraTraduce", "videoMode -> $next ($reason)")
        _videoModeState.value = next
    }

    /**
     * El usuario pidió vídeo para la sesión. Vive en un singleton de proceso
     * para que las canciones que ya estaban en la cola también lo respeten.
     */
    private val videoRequested: Boolean
        get() = VideoPlaybackIntent.isEnabled()

    /** Estado local de la acción Me gusta para la pista actual de YouTube Music. */
    private val _currentYoutubeLiked = MutableStateFlow(false)
    val currentYoutubeLiked: StateFlow<Boolean> = _currentYoutubeLiked.asStateFlow()
    private val _youtubeLikeBusy = MutableStateFlow(false)
    val youtubeLikeBusy: StateFlow<Boolean> = _youtubeLikeBusy.asStateFlow()
    private var youtubePlaybackTrackingJob: Job? = null
    private var trackedYoutubeVideoId: String? = null
    private var trackedYoutubeSessionKey: String? = null

    /** Candidato de vídeo que se está reproduciendo para la pista actual. */
    private var activeVideoCandidateId: String? = null

    /** Pista original para la que se lanzó la última búsqueda de vídeo. */
    private var videoLookupTrackId: String? = null

    /** Último MediaItem real visto en `onMediaItemTransition`. */
    private var lastTransitionMediaId: String? = null

    /** Candidato de vídeo para el que ya se intentó una URL nueva tras un 403. */
    private var videoFreshRetryCandidateId: String? = null
    private var videoFreshRetryCount: Int = 0
    private var failedVideoTrackId: String? = null
    private val failedVideoCandidateIds = mutableSetOf<String>()

    private fun isForbiddenPlaybackError(error: androidx.media3.common.PlaybackException): Boolean {
        var cause: Throwable? = error.cause
        var depth = 0
        while (cause != null && depth < 6) {
            if (cause is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException &&
                cause.responseCode == 403
            ) {
                return true
            }
            if (cause.message?.contains("403") == true) return true
            cause = cause.cause
            depth++
        }
        return error.message?.contains("403") == true
    }

    /** Candidato cuyo fallo ya se procesó (evita duplicar PlayerError + broadcast). */
    private var handledVideoFailureCandidateId: String? = null
    private var trackedYoutubeCpn: String? = null
    private var trackedYoutubeLastReportedPositionMs: Long = 0L
    private var youtubePlaybackStartSent = false

    /** ID del siguiente vídeo de YouTube cuyo audio se está prefetcheando. */
    private var prefetchedYoutubeTrackId: String? = null

    /** Pista actual para la que ya se lanzó el prefetch de la siguiente. */
    private var prefetchTriggeredForTrackId: String? = null

    /** Evita lanzar prefetch mientras el timeline se está reconstruyendo. */
    private var suppressYoutubePrefetch = false

    private val _playWhenReady = MutableStateFlow(false)
    val playWhenReady: StateFlow<Boolean> = _playWhenReady.asStateFlow()

    /** Cola de reproducción de contexto actual. */
    private var queue: List<Song> = emptyList()

    /** Lista de pistas de proveedor en reproducción. */
    private var providerQueue: List<ProviderTrack> = emptyList()
    private var providerQueueIndex = -1

    private var providerRequestId = 0

    /** Una pista de una cola armada a mano. */
    private sealed class ManualEntry {
        abstract val song: Song
        abstract val track: ProviderTrack?
        abstract val localUri: String?

        data class Local(override val song: Song) : ManualEntry() {
            override val track: ProviderTrack? = null
            override val localUri: String? = song.contentUri.takeIf { it != Uri.EMPTY }?.toString()
        }

        data class Remote(
            override val track: ProviderTrack,
            override val localUri: String?,
        ) : ManualEntry() {
            override val song: Song = Song(
                id = -kotlin.math.abs(track.id.hashCode().toLong()) - 1L,
                title = track.title,
                artist = track.artist,
                album = track.album,
                duration = track.durationMs,
                contentUri = localUri?.let(Uri::parse) ?: Uri.EMPTY,
                albumArtUri = track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                folder = "",
                systemSound = false,
            )
        }
    }

    /** Una entrada manual tiene identidad propia incluso si la canción se repite. */
    private data class UserQueueEntry(
        val id: String = UUID.randomUUID().toString(),
        val entry: ManualEntry,
    ) {
        val song: Song get() = entry.song
    }

    /** Punto de retorno al contexto que estaba sonando antes de consumir la cola manual. */
    private sealed interface QueueResumePoint {
        data class Mixed(val index: Int) : QueueResumePoint
        data class Provider(val index: Int) : QueueResumePoint
        data class SingleProvider(val track: ProviderTrack) : QueueResumePoint
        data class Local(val songs: List<Song>, val index: Int) : QueueResumePoint
    }

    private var userQueue: List<UserQueueEntry> = emptyList()
    private var activeUserQueueEntry: UserQueueEntry? = null
    private var playingUserQueueEntry = false
    private var queueResumePoint: QueueResumePoint? = null

    /** Orden original del contexto para poder activar y desactivar Shuffle sin perder la posición. */
    private var manualQueueOriginalOrder: List<ManualEntry>? = null
    private var providerQueueOriginalOrder: List<ProviderTrack>? = null
    private var localQueueOriginalOrder: List<Song>? = null

    /** La playlist mixta en curso, con su orden completo y la pista actual. */
    private var manualQueue: List<ManualEntry> = emptyList()
    private var manualQueueIndex = -1

    /** Olvida la playlist mixta: las reproducciones normales no la arrastran. */
    private fun clearManualQueue() {
        manualQueue = emptyList()
        manualQueueIndex = -1
        manualQueueOriginalOrder = null
    }

    /** Posición y duración de la pista actual, para la barra de progreso. */
    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** Canciones vecinas en la cola; el mini reproductor las asoma al deslizar. */
    private val _neighbors = MutableStateFlow(QueueNeighbors())
    val neighbors: StateFlow<QueueNeighbors> = _neighbors.asStateFlow()

    /** Cola completa de contexto (panel "Cola"). */
    private val _queueSongs = MutableStateFlow<List<Song>>(emptyList())
    val queueSongs: StateFlow<List<Song>> = _queueSongs.asStateFlow()

    /** Cola manual separada del álbum/playlist para conservar el contexto original. */
    private val _upNextQueue = MutableStateFlow<List<QueueUiItem>>(emptyList())
    val upNextQueue: StateFlow<List<QueueUiItem>> = _upNextQueue.asStateFlow()

    /** Índice de la canción del contexto; permanece estable mientras suena una inserción manual. */
    private val _queueCurrentIndex = MutableStateFlow(-1)
    val queueCurrentIndex: StateFlow<Int> = _queueCurrentIndex.asStateFlow()

    /** Modo aleatorio del reproductor. */
    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    /** Modo de repetición del reproductor (Player.REPEAT_MODE_*). */
    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()
    private val _canSkipNext = MutableStateFlow(false)
    val canSkipNext: StateFlow<Boolean> = _canSkipNext.asStateFlow()

    private var progressJob: Job? = null

    /** La portada que se está preparando para la notificación actual. */
    private var notificationArtworkJob: Job? = null

    private var mediaController: MediaController? = null

    /** Conexión en marcha (o ya hecha) con el servicio de reproducción. */
    private var controllerFuture: ListenableFuture<MediaController>? = null

    private val _mediaControllerReady = MutableStateFlow(false)
    val mediaControllerReady: StateFlow<Boolean> = _mediaControllerReady.asStateFlow()

    /** Mientras no se haya intentado volver a la sesión anterior. */
    private var restorePending = true

    /** Evita guardar el estado a medias mientras se restaura la sesión. */
    private var restoring = false

    /** Verdadero cuando las extensiones ya están cargadas y pueden resolver. */
    private var providersReady = false

    fun onExtensionsLoaded() {
        providersReady = true
        restorePlaybackIfPossible()
        loadProviderHome()
    }

    /** Carga el catálogo de Inicio de YouTube Music. */
    fun loadProviderHome(force: Boolean = false) {
        if (force) {
            homeJob?.cancel()
            _homeLoadingMore.value = false
        } else if (homeJob?.isActive == true) {
            return
        }
        if (!force && homeLoaded && _homeShelves.value.isNotEmpty()) return
        homeJob = viewModelScope.launch {
            val requestSessionKey = extensions.accounts.session.value?.cacheKey
            var cached: ProviderHomeDiskCache.Snapshot? = null
            if (!force && _homeShelves.value.isEmpty()) {
                cached = runCatching {
                    withContext(Dispatchers.IO) { providerHomeDiskCache.read() }
                }.getOrNull()
                if (!isActive || extensions.accounts.session.value?.cacheKey != requestSessionKey) {
                    return@launch
                }
                if (cached != null && cached.shelves.isNotEmpty()) {
                    _homeShelves.value = cached.shelves
                    homeContinuation = cached.continuation.takeIf { cached.isFresh }
                    homeLoaded = true
                }
                if (cached?.isFresh == true && cached.shelves.isNotEmpty()) {
                    _homeLoading.value = false
                    return@launch
                }
            }

            _homeLoading.value = _homeShelves.value.isEmpty()
            try {
                val feed = runCatching { extensions.providers.homeFeed() }.getOrNull()
                if (!isActive || extensions.accounts.session.value?.cacheKey != requestSessionKey) {
                    return@launch
                }
                if (feed != null && feed.shelves.isNotEmpty()) {
                    _homeShelves.value = feed.shelves
                    homeContinuation = feed.continuation
                    homeLoaded = true
                    withContext(Dispatchers.IO) {
                        providerHomeDiskCache.write(feed.shelves, feed.continuation)
                    }
                } else if (_homeShelves.value.isEmpty()) {
                    homeLoaded = false
                }
            } finally {
                if (isActive) _homeLoading.value = false
            }
        }
    }

    /** Pide la página siguiente y la añade al snapshot persistente de Inicio. */
    fun loadMoreProviderHome() {
        val token = homeContinuation ?: return
        if (homeJob?.isActive == true) return
        homeJob = viewModelScope.launch {
            val requestSessionKey = extensions.accounts.session.value?.cacheKey
            _homeLoadingMore.value = true
            try {
                val feed = runCatching { extensions.providers.homeFeedMore(token) }.getOrNull()
                    ?: return@launch
                if (!isActive || extensions.accounts.session.value?.cacheKey != requestSessionKey) {
                    return@launch
                }
                if (feed.shelves.isNotEmpty()) {
                    val existing = _homeShelves.value.toMutableList()
                    for (shelf in feed.shelves) {
                        if (existing.none { it.title.equals(shelf.title, ignoreCase = true) }) {
                            existing += shelf
                        }
                    }
                    _homeShelves.value = existing
                    homeContinuation = feed.continuation
                    homeLoaded = true
                    withContext(Dispatchers.IO) {
                        providerHomeDiskCache.write(existing, feed.continuation)
                    }
                } else {
                    homeContinuation = null
                    withContext(Dispatchers.IO) {
                        providerHomeDiskCache.write(_homeShelves.value, null)
                    }
                }
            } finally {
                _homeLoadingMore.value = false
            }
        }
    }

    fun openHomeItem(item: ProviderHomeItem) {
        item.track?.let {
            playProviderTrack(it)
            return
        }
        val collection = item.collection ?: return
        when (collection.kind) {
            ProviderCollectionKind.ARTIST -> openHomeArtist(collection)

            ProviderCollectionKind.CATEGORY -> openHomeBrowse(collection)

            else -> openProviderCollection(collection, ProviderOrigin.HOME)
        }
    }

    /**
     * Abre la ficha de un artista recomendado en Inicio.
     *
     * La tarjeta solo trae nombre y foto, así que la ficha aparece al momento
     * con esos datos y, en segundo plano, se piden al proveedor sus canciones
     * y sus lanzamientos. El usuario ve el perfil del artista, no una
     * discografía suelta.
     */
    fun openHomeArtist(collection: ProviderCollection) {
        val artist = ProviderArtist(
            name = collection.title,
            subtitle = collection.subtitle,
            artworkUrl = collection.artworkUrl,
            id = collection.id.takeIf { it.isNotBlank() },
            providerId = collection.providerId,
        )
        openArtistPage(ArtistPageData(artist = artist))
        homeBrowseJob?.cancel()
        homeBrowseJob = viewModelScope.launch {
            val feed = runCatching {
                extensions.providers.browseFeed(collection.id, collection.params)
            }.getOrNull() ?: return@launch
            if (!isActive) return@launch
            val items = feed.shelves.flatMap { it.items }
            val songs = items.mapNotNull { it.track }.distinctBy { it.id }
            val releases = items.mapNotNull { it.collection }
                .filter {
                    it.kind == ProviderCollectionKind.ALBUM ||
                            it.kind == ProviderCollectionKind.PLAYLIST
                }
                .distinctBy { it.id }
            _openArtistPage.value = ArtistPageData(
                artist = artist,
                songs = songs,
                releases = releases,
            )
        }
    }

    fun openHomeBrowse(collection: ProviderCollection) {
        closeProviderCollection()
        homeBrowseJob?.cancel()
        _homeBrowse.value = ProviderBrowsePage(title = collection.title)
        homeBrowseJob = viewModelScope.launch {
            val feed = runCatching {
                extensions.providers.browseFeed(collection.id, collection.params)
            }.getOrNull()
            if (!isActive) return@launch
            _homeBrowse.value = when {
                feed == null -> ProviderBrowsePage(
                    title = collection.title,
                    loading = false,
                    error = "No se pudo abrir «${collection.title}»",
                )

                feed.isEmpty -> ProviderBrowsePage(
                    title = collection.title,
                    loading = false,
                    error = "Esta página no tiene contenido disponible",
                )

                else -> ProviderBrowsePage(
                    title = collection.title,
                    shelves = feed.shelves,
                    loading = false,
                )
            }
        }
    }

    /** Cierra la ficha de navegación y cancela su carga. */
    fun closeHomeBrowse() {
        homeBrowseJob?.cancel()
        homeBrowseJob = null
        _homeBrowse.value = null
    }

    private var consecutivePlaybackErrors = 0
    private var audioFreshRetryTrackId: String? = null
    fun initializeMediaController(context: Context) {
        if (controllerFuture != null) return

        // Muestra de inmediato la última sesión guardada mientras el servicio
        // de reproducción y MediaStore terminan de cargar. Así el mini
        // reproductor nunca parpadea a «Sin reproducción» si ya había música.
        previewSavedSession()

        val sessionToken =
            SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            val controller = future.get()
            mediaController = controller
            _activePlayer.value = controller
            _mediaControllerReady.value = true
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    _isPlaying.value = playing || _mixVisualState.value.active
                    if (playing) {
                        consecutivePlaybackErrors = 0
                        audioFreshRetryTrackId = null
                        startYoutubePlaybackTracking()
                    } else {
                        finishYoutubePlaybackTracking()
                    }
                    savePlaybackState()
                    refreshProgress()
                        refreshSkipAvailability()
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    _playWhenReady.value = playWhenReady || _mixVisualState.value.active
                    if (!playWhenReady && !_mixVisualState.value.active) {
                        _isPlaying.value = false
                    }
                }

                /** Se dispara al cambiar de pista (automático en segundo plano o manual). */
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    // Reconstruir el timeline (por ejemplo, al activar el vídeo
                    // con `setMediaItems`) avisa con un item nulo o vacío de
                    // forma transitoria. Eso no es un cambio real de pista: si
                    // se publicara, `currentSong` quedaría nulo y el
                    // reproductor completo se cerraría de golpe. Además no se
                    // deben borrar las reservas de audio/vídeo en ese paso.
                    if (mediaItem == null || mediaItem.mediaId.isBlank()) {
                        Log.w(
                            "LioraTraduce",
                            "onMediaItemTransition transitorio: se conserva la pista actual",
                        )
                        finishYoutubePlaybackTracking()
                        return
                    }
                    val trackChanged = mediaItem.mediaId != lastTransitionMediaId
                    if (trackChanged) {
                        lastTransitionMediaId = mediaItem.mediaId
                        videoFreshRetryCandidateId = null
                        videoFreshRetryCount = 0
                        handledVideoFailureCandidateId = null
                        activeVideoCandidateId = null
                        videoLookupTrackId = null
                        pendingVideoSeekTrackId = null
                        // Una búsqueda en vuelo pertenecía a la pista anterior.
                        cancelVideoSearch()
                    }
                    finishYoutubePlaybackTracking()
                    trackedYoutubeVideoId = null
                    trackedYoutubeSessionKey = null
                    trackedYoutubeCpn = null
                    trackedYoutubeLastReportedPositionMs = 0L
                    youtubePlaybackStartSent = false
                    _currentYoutubeLiked.value = false

                    syncQueuePositionFromController(controller, mediaItem)
                    reconcileProviderFor(mediaItem)
                    syncVideoStateFor(mediaItem)
                    recordPlaybackHistory(mediaItem)
                    refreshYoutubeLikeState(_providerTrack.value)
                    if (_isPlaying.value) startYoutubePlaybackTracking()
                    val transitionSong = songOf(mediaItem)
                    if (transitionSong != null) {
                        publishSong(transitionSong)
                    } else {
                        // Si la pista nueva aún no se puede identificar, se
                        // mantiene la anterior en pantalla en vez de vaciar el
                        // reproductor.
                        Log.w(
                            "LioraTraduce",
                            "onMediaItemTransition sin canción (${mediaItem.mediaId}); " +
                                    "se conserva la actual",
                        )
                    }
                    refreshProgress()
                        refreshSkipAvailability()
                    suppressYoutubePrefetch = true
                    refreshNeighbors()
                    suppressYoutubePrefetch = false
                    reconcileYoutubePrefetch(controller, allowPrefetch = false)
                    savePlaybackState()
                    if (trackChanged && videoRequested &&
                        _providerTrack.value?.providerId == "ytmusic"
                    ) {
                        // El modo vídeo sigue activo al cambiar de canción: se
                        // busca el videoclip real de la nueva pista en vez de
                        // reproducir su pista de catálogo (a menudo carátula ATV).
                        Log.i(
                            "LioraTraduce",
                            "onMediaItemTransition: modo vídeo activo, buscando videoclip de " +
                                    "${_providerTrack.value?.id}",
                        )
                        startVideoLookupForCurrentTrack(
                            auto = true,
                            reason = "nueva pista en modo vídeo",
                        )
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        applyPendingVideoSeek(controller)
                        reconcileYoutubePrefetch(controller, allowPrefetch = true)
                    }
                    // ExoPlayer avanza automáticamente entre todas las canciones de la
                    // cola en segundo plano; STATE_ENDED solo ocurre al terminar la
                    // última pista de toda la lista (cuando Repeat All está apagado).
                    if (playbackState == Player.STATE_ENDED) {
                        finishYoutubePlaybackTracking()
                        val keepMixPlaying = _mixVisualState.value.active
                        _isPlaying.value = keepMixPlaying
                        _playWhenReady.value = keepMixPlaying
                        refreshProgress()
                        refreshSkipAvailability()
                        savePlaybackState()
                    }
                }

                override fun onTracksChanged(tracks: Tracks) {
                    // El vídeo pasa a Active cuando ExoPlayer ya tiene una pista
                    // de vídeo soportada y seleccionada. No basta con que el
                    // estado previo sea Loading: al activar el vídeo sobre una
                    // canción descargada el estado llegó a ponerse en AudioOnly,
                    // y entonces la UI se quedaba sin superficie aunque el audio
                    // del vídeo sí sonara. Si hay pista visual, se muestra.
                    var selectedVideoFormat: androidx.media3.common.Format? = null
                    for (group in tracks.groups) {
                        if (group.type != C.TRACK_TYPE_VIDEO) continue
                        for (index in 0 until group.length) {
                            if (group.isTrackSupported(index) && group.isTrackSelected(index)) {
                                selectedVideoFormat = group.getTrackFormat(index)
                                break
                            }
                        }
                        if (selectedVideoFormat != null) break
                    }
                    val hasVideo = selectedVideoFormat != null
                    val frameRate = selectedVideoFormat?.frameRate ?: 0f
                    Log.i(
                        "LioraTraduce",
                        "onTracksChanged grupos=${tracks.groups.size} videoSoportado=$hasVideo " +
                                "fps=$frameRate estado=${_videoModeState.value}",
                    )
                    if (videoRequested && hasVideo) {
                        // Una pista ATV puede llegar sin `musicVideoType` y
                        // decodificarse como portada fija a ~1 fps. Se descarta
                        // igual que si YouTube la declarase ATV y se prueba el
                        // siguiente candidato real.
                        if (MusicVideoTypes.isStaticArtFrameRate(frameRate)) {
                            val candidateId = activeVideoCandidateId
                                ?: videoCandidateIdOf(controller.currentMediaItem)
                            Log.i(
                                "LioraTraduce",
                                "onTracksChanged: vídeo estático detectado id=$candidateId fps=$frameRate",
                            )
                            if (candidateId != null) {
                                handleStaticVideoCandidate(candidateId, frameRate)
                            } else {
                                activeVideoCandidateId = null
                                if (_videoModeState.value is VideoModeState.Active) {
                                    setVideoState(
                                        VideoModeState.AudioOnly,
                                        "vídeo estático sin candidato identificable",
                                    )
                                }
                            }
                            return
                        }
                        setVideoState(VideoModeState.Active, "ExoPlayer ya tiene pista de vídeo")
                        applyPendingVideoSeek(controller)
                    } else if (videoRequested &&
                        _videoModeState.value is VideoModeState.Active
                    ) {
                        // La pista nueva no trae vídeo utilizable.
                        setVideoState(VideoModeState.AudioOnly, "la pista no tiene pista visual")
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.w("LioraExt", "Error de reproducción en cola: ${error.message}")
                    // En modo vídeo un fallo del stream visual no debe saltar la
                    // canción: primero se prueba una resolución nueva del
                    // candidato actual y, si tampoco hay vídeo, se prueba otro
                    // candidato o se vuelve al audio original de la pista.
                    val track = _providerTrack.value
                    val currentItem = controller.currentMediaItem
                    val candidateId = activeVideoCandidateId ?: videoCandidateIdOf(currentItem)
                    val videoUnavailable = PlaybackService.isVideoUnavailableError(error)
                    val videoModeError = videoRequested &&
                            track?.providerId == "ytmusic" &&
                            (candidateId != null || videoUnavailable)
                    if (videoModeError) {
                        if (candidateId == null) {
                            Log.i(
                                "LioraTraduce",
                                "onPlayerError: error de vídeo ya gestionado por el servicio; se ignora",
                            )
                            return
                        }
                        if (handledVideoFailureCandidateId == candidateId) {
                            Log.i(
                                "LioraTraduce",
                                "onPlayerError: candidato $candidateId ya gestionado; se ignora",
                            )
                            return
                        }
                        val maxFreshRetries = if (isForbiddenPlaybackError(error)) 1 else 2
                        val canRetryFreshVideo = !videoUnavailable &&
                                (videoFreshRetryCandidateId != candidateId || videoFreshRetryCount < maxFreshRetries)
                        if (canRetryFreshVideo) {
                            if (videoFreshRetryCandidateId != candidateId) {
                                videoFreshRetryCandidateId = candidateId
                                videoFreshRetryCount = 1
                            } else {
                                videoFreshRetryCount++
                            }
                            Log.i(
                                "LioraTraduce",
                                "onPlayerError: reintentando vídeo con URL nueva ($candidateId, intento $videoFreshRetryCount/2)",
                            )
                            // Un vídeo guardado a medias o dañado se suelta antes
                            // de reintentar: la próxima resolución lo vuelve a bajar.
                            runCatching {
                                (appContext as? LioraApplication)?.videoStore?.delete(candidateId)
                            }
                            reinvalidateVideoCandidate(candidateId)
                            setVideoState(
                                VideoModeState.Loading,
                                "reintento de vídeo con URL nueva",
                            )
                            if (rebuildCurrentTimeline(videoCandidateId = candidateId)) return
                        }
                        handledVideoFailureCandidateId = candidateId
                        activeVideoCandidateId = null
                        VideoPlaybackIntent.suppress(candidateId)
                        runCatching {
                            (appContext as? LioraApplication)?.videoStore?.delete(candidateId)
                        }
                        reinvalidateVideoCandidate(candidateId)
                        val failedTrackId = track?.id
                        if (failedTrackId != null) {
                            if (failedVideoTrackId != failedTrackId) {
                                failedVideoTrackId = failedTrackId
                                failedVideoCandidateIds.clear()
                            }
                            failedVideoCandidateIds.add(candidateId)
                            if (failedVideoCandidateIds.size >= 2) {
                                Log.w(
                                    "LioraTraduce",
                                    "onPlayerError: ${failedVideoCandidateIds.size} candidatos de video fallaron para $failedTrackId; se vuelve a audio",
                                )
                                setVideoState(VideoModeState.AudioOnly, "limite de candidatos de video fallidos")
                                rebuildCurrentTimeline()
                                return
                            }
                        }
                        Log.w(
                            "LioraTraduce",
                            "onPlayerError: candidato $candidateId descartado; se busca otro vídeo",
                        )
                        if (!videoRequested) {
                            setVideoState(VideoModeState.AudioOnly, "fallo de vídeo con modo apagado")
                            return
                        }
                        startVideoLookupForCurrentTrack(
                            auto = true,
                            reason = "fallo del candidato $candidateId",
                            ignoreTrackSuppression = true,
                        )
                        return
                    }
                    if (!_isOnline.value) {
                        _isPlaying.value = false
                        _playWhenReady.value = false
                        _downloadMessage.value =
                            "Sin conexión para reproducir pistas no descargadas"
                        return
                    }
                    if (track?.providerId == "ytmusic" &&
                        audioFreshRetryTrackId != track.id
                    ) {
                        audioFreshRetryTrackId = track.id
                        Log.i("LioraExt", "onPlayerError: invalidando caché y reintentando audio con URL nueva para ${track.id}")
                        extensions.providers.invalidateYoutubeAudio(track.id)
                        if (rebuildCurrentTimeline()) return
                    }
                    consecutivePlaybackErrors++
                    if (consecutivePlaybackErrors >= 3) {
                        consecutivePlaybackErrors = 0
                        _isPlaying.value = false
                        _playWhenReady.value = false
                        _downloadMessage.value = "No se pudieron reproducir varias pistas seguidas"
                        return
                    }
                    if (controller.hasNextMediaItem()) {
                        controller.seekToNextMediaItem()
                        controller.prepare()
                        controller.play()
                    }
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    if (manualQueue.isNotEmpty() || providerQueue.isNotEmpty() || userQueue.isNotEmpty()) {
                        // Mantenemos shuffleModeEnabled = false en ExoPlayer para respetar el
                        // orden exacto de la cola; si el usuario pulsó Shuffle desde la
                        // notificación, aplicamos la mezcla sobre la cola del ViewModel.
                        if (shuffleModeEnabled) {
                            controller.shuffleModeEnabled = false
                            applyShuffleState(!_shuffleEnabled.value)
                        }
                    } else {
                        _shuffleEnabled.value = shuffleModeEnabled
                        refreshNeighbors()
                    }
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    if (!playingUserQueueEntry && userQueue.isEmpty()) {
                        _repeatMode.value = repeatMode
                        refreshSkipAvailability()
                    }
                }
            })
            _repeatMode.value = controller.repeatMode
            refreshSkipAvailability()
            _playWhenReady.value = controller.playWhenReady
            _isPlaying.value = controller.isPlaying
            adoptRunningSession()
            if (manualQueue.isEmpty() && providerQueue.isEmpty() && userQueue.isEmpty()) {
                _shuffleEnabled.value = controller.shuffleModeEnabled
            }
            val liveItem = controller.currentMediaItem
            if (liveItem != null) {
                reconcileProviderFor(liveItem)
                songOf(liveItem)?.let(::publishSong)
            }
            refreshProgress()
                        refreshSkipAvailability()
            refreshNeighbors()
            startProgressTicker()
            restorePlaybackIfPossible()
        }, MoreExecutors.directExecutor())
    }

    /**
     * Sincroniza el estado de `userQueue` y del contexto (`manualQueue`, `providerQueue`
     * o `queue`) cuando ExoPlayer cambia de pista (automáticamente o por salto).
     */
    private fun syncQueuePositionFromController(
        controller: MediaController,
        mediaItem: MediaItem?
    ) {
        if (mediaItem == null) return

        // 1. Limpia del timeline de ExoPlayer las entradas de la cola manual que ya
        //    quedaron atrás al avanzar.
        val previousActive = activeUserQueueEntry
        val newUserId = mediaItem.mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID)

        if (previousActive != null && previousActive.id != newUserId) {
            removeTimelineItemsByUserIds(controller, setOf(previousActive.id))
            activeUserQueueEntry = null
            playingUserQueueEntry = false
        }

        if (newUserId != null) {
            val matchIdx = userQueue.indexOfFirst { it.id == newUserId }
            if (matchIdx >= 0) {
                val skippedIds = userQueue.take(matchIdx).map { it.id }.toSet()
                if (skippedIds.isNotEmpty()) {
                    removeTimelineItemsByUserIds(controller, skippedIds)
                }
                val selected = userQueue[matchIdx]
                userQueue = userQueue.drop(matchIdx + 1)
                activeUserQueueEntry = selected
                playingUserQueueEntry = true
                if (queueResumePoint == null) queueResumePoint = captureQueueResumePoint()
                publishUserQueue()
            } else if (activeUserQueueEntry?.id == newUserId) {
                playingUserQueueEntry = true
            }
            applyControllerRepeatMode()
            return
        }

        // 2. La nueva pista pertenece al contexto principal (álbum, playlist o biblioteca).
        if (userQueue.isNotEmpty()) {
            val currentIdx = controller.currentMediaItemIndex
            val skippedUserIds = (0 until currentIdx).mapNotNull { idx ->
                controller.getMediaItemAt(idx).mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID)
            }.toSet()
            if (skippedUserIds.isNotEmpty()) {
                removeTimelineItemsByUserIds(controller, skippedUserIds)
                userQueue = userQueue.filterNot { it.id in skippedUserIds }
                publishUserQueue()
            }
        }
        playingUserQueueEntry = false
        activeUserQueueEntry = null
        if (userQueue.isEmpty()) {
            queueResumePoint = null
            applyControllerRepeatMode()
        }

        val contextIdx = currentContextIndexInController()
        when {
            manualQueue.isNotEmpty() -> {
                val resolvedIdx = contextIdx.takeIf { it in manualQueue.indices }
                    ?: manualQueue.indexOfFirst { entry ->
                        val itemProvider =
                            mediaItem.mediaMetadata.extras?.getString(EXTRA_PROVIDER_ID)
                        if (entry.track != null && itemProvider != null) {
                            entry.track?.id == mediaItem.mediaId && entry.track?.providerId == itemProvider
                        } else {
                            entry.song.id.toString() == mediaItem.mediaId
                        }
                    }
                if (resolvedIdx in manualQueue.indices) {
                    manualQueueIndex = resolvedIdx
                    _queueCurrentIndex.value = resolvedIdx
                }
            }

            providerQueue.isNotEmpty() -> {
                val resolvedIdx = contextIdx.takeIf { it in providerQueue.indices }
                    ?: providerQueue.indexOfFirst { it.id == mediaItem.mediaId }
                if (resolvedIdx in providerQueue.indices) {
                    providerQueueIndex = resolvedIdx
                    _queueCurrentIndex.value = resolvedIdx
                }
            }

            else -> {
                val localId = mediaItem.mediaId.toLongOrNull()
                val resolvedIdx = contextIdx.takeIf { it in queue.indices }
                    ?: queue.indexOfFirst { it.id == localId }
                if (resolvedIdx >= 0) {
                    _queueCurrentIndex.value = resolvedIdx
                }
            }
        }
    }

    /** Elimina del timeline de ExoPlayer los items marcados con alguno de [userIds]. */
    private fun removeTimelineItemsByUserIds(controller: MediaController, userIds: Set<String>) {
        if (userIds.isEmpty()) return
        for (i in (controller.mediaItemCount - 1) downTo 0) {
            val uid =
                controller.getMediaItemAt(i).mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID)
            if (uid != null && uid in userIds) {
                controller.removeMediaItem(i)
            }
        }
    }

    /** Índice de la pista actual dentro de las canciones de contexto (ignorando `userQueue`). */
    private fun currentContextIndexInController(): Int {
        val controller = mediaController ?: return -1
        val currentIdx = controller.currentMediaItemIndex
        if (currentIdx !in 0 until controller.mediaItemCount) return -1
        var contextCount = 0
        for (i in 0 until currentIdx) {
            val isUser = controller.getMediaItemAt(i).mediaMetadata.extras
                ?.getString(EXTRA_USER_QUEUE_ID) != null
            if (!isUser) contextCount++
        }
        return contextCount
    }

    /**
     * Si el servicio ya venía sonando (la actividad se recreó pero el proceso
     * sobrevivió), reconstruye la cola completa desde el timeline vivo de ExoPlayer.
     */
    private fun adoptRunningSession() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) return

        val count = controller.mediaItemCount
        val currentIdx = controller.currentMediaItemIndex.coerceIn(0, count - 1)

        val contextItems = mutableListOf<Pair<Int, MediaItem>>()
        val pendingUserEntries = mutableListOf<UserQueueEntry>()
        var activeUser: UserQueueEntry? = null

        for (i in 0 until count) {
            val item = controller.getMediaItemAt(i)
            val userQueueId = item.mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID)
            if (userQueueId != null) {
                val entry = manualEntryFromMediaItem(item) ?: continue
                val uqEntry = UserQueueEntry(id = userQueueId, entry = entry)
                if (i == currentIdx) {
                    activeUser = uqEntry
                } else if (i > currentIdx) {
                    pendingUserEntries += uqEntry
                }
            } else {
                contextItems += i to item
            }
        }

        userQueue = pendingUserEntries
        activeUserQueueEntry = activeUser
        playingUserQueueEntry = activeUser != null
        publishUserQueue()

        if (contextItems.isEmpty()) {
            val currentItem = controller.currentMediaItem
            val fallback = songOf(currentItem) ?: return
            queue = listOf(fallback)
            _queueSongs.value = queue
            _queueCurrentIndex.value = 0
            publishSong(fallback)
            return
        }

        val currentContextPos = contextItems.indexOfLast { it.first <= currentIdx }
            .coerceIn(0, contextItems.lastIndex)

        val entries = contextItems.mapNotNull { (_, item) -> manualEntryFromMediaItem(item) }
        if (entries.isEmpty()) return

        val allRemote = entries.all { it is ManualEntry.Remote }
        val allLocal = entries.all { it is ManualEntry.Local }

        when {
            allRemote -> {
                val tracks = entries.mapNotNull { it.track }
                providerQueue = tracks
                providerQueueIndex = currentContextPos
                providerQueueOriginalOrder = null
                clearManualQueue()
                queue = tracks.map { it.asSong() }
                _queueSongs.value = queue
                _queueCurrentIndex.value = currentContextPos
                val activeTrack =
                    if (activeUser != null) activeUser.entry.track else tracks.getOrNull(
                        currentContextPos
                    )
                _providerTrack.value = activeTrack
                activeTrack?.let { ArtworkRepository.rememberArtwork(it.asSong(), it.artworkUrl) }
            }

            allLocal -> {
                providerQueue = emptyList()
                providerQueueIndex = -1
                providerQueueOriginalOrder = null
                clearManualQueue()
                queue = entries.map { it.song }
                _queueSongs.value = queue
                _queueCurrentIndex.value = currentContextPos
                _providerTrack.value = activeUser?.entry?.track
            }

            else -> {
                providerQueue = emptyList()
                providerQueueIndex = -1
                providerQueueOriginalOrder = null
                manualQueue = entries
                manualQueueIndex = currentContextPos
                manualQueueOriginalOrder = null
                queue = entries.map { it.song }
                _queueSongs.value = queue
                _queueCurrentIndex.value = currentContextPos
                val activeTrack =
                    if (activeUser != null) activeUser.entry.track else entries.getOrNull(
                        currentContextPos
                    )?.track
                _providerTrack.value = activeTrack
                activeTrack?.let { ArtworkRepository.rememberArtwork(it.asSong(), it.artworkUrl) }
            }
        }

        if (playingUserQueueEntry || userQueue.isNotEmpty()) {
            queueResumePoint = captureQueueResumePoint()
        }
        restorePending = false
        publishSong(songOf(controller.currentMediaItem))
    }

    /** Reconstruye una entrada reproducible a partir de un MediaItem vivo en MediaSession. */
    private fun manualEntryFromMediaItem(mediaItem: MediaItem): ManualEntry? {
        val provider = providerTrackFor(mediaItem)
        if (provider != null) {
            return ManualEntry.Remote(provider, localUriFor(provider))
        }
        val local = songById(mediaItem.mediaId) ?: songFromMediaItem(mediaItem) ?: return null
        return ManualEntry.Local(local)
    }

    /**
     * Vuelve donde se quedó la última sesión: la misma canción, la misma
     * posición y el mismo estado.
     */
    private fun restorePlaybackIfPossible() {
        if (!restorePending) return
        val controller = mediaController ?: return

        if (controller.mediaItemCount > 0) {
            restorePending = false
            return
        }

        val savedMixed = prefs.lastMixedQueue
        if (savedMixed.isNotEmpty()) {
            restoreMixedPlayback(savedMixed)
            return
        }

        val savedProvider = prefs.lastProviderTrack
        if (savedProvider != null) {
            previewSavedProvider(savedProvider)
            if (!providersReady) return
            restorePending = false
            restoreProviderPlayback(savedProvider)
            return
        }

        val songs = (_uiState.value as? UiState.Success)?.songs.orEmpty()
        if (songs.isEmpty()) return

        restorePending = false

        val savedId = prefs.lastSongId
        val song = songs.firstOrNull { it.id == savedId } ?: return

        val savedQueue = prefs.lastLocalQueue
            .mapNotNull { id -> songs.firstOrNull { it.id == id } }
        val restoreQueue: List<Song>
        val startIndex: Int
        if (savedQueue.isNotEmpty()) {
            restoreQueue = savedQueue
            val byId = savedQueue.indexOfFirst { it.id == savedId }
            startIndex = if (byId >= 0) {
                byId
            } else {
                prefs.lastLocalQueueIndex.coerceIn(savedQueue.indices)
            }
        } else {
            restoreQueue = songs
            startIndex = songs.indexOfFirst { it.id == savedId }.coerceAtLeast(0)
        }

        restoring = true
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerRequestId++
        _providerTrack.value = null
        queue = restoreQueue
        _queueSongs.value = queue
        _queueCurrentIndex.value = startIndex
        publishSong(restoreQueue[startIndex])
        controller.setMediaItems(
            restoreQueue.map { it.toMediaItem() },
            startIndex,
            prefs.lastPositionMs
        )
        controller.prepare()
        if (prefs.lastPlaying) controller.play()
        restoring = false
        refreshNeighbors()
    }

    /** Vuelve a una pista (o lista) de YouTube cargando el timeline completo en ExoPlayer. */
    private fun restoreProviderPlayback(track: ProviderTrack) {
        providerRequestId++
        restoring = true
        try {
            val saved = prefs.downloadedTracks().firstOrNull { file ->
                file.keys().any { it in track.keys() }
            }
            val localUri = saved?.playbackUri()
            val song = track.asSong().copy(contentUri = localUri ?: Uri.EMPTY)

            val savedQueue = prefs.lastProviderQueue
            val queueIndex = savedQueue.indexOfFirst { it.key() == track.key() }
            val items: List<MediaItem>
            val startIndex: Int
            if (savedQueue.isNotEmpty() && queueIndex >= 0) {
                providerQueue = savedQueue
                providerQueueIndex = queueIndex
                providerQueueOriginalOrder = null
                queue = savedQueue.map { it.asSong() }
                items = savedQueue.map { it.toResolvableMediaItem() }
                startIndex = queueIndex
            } else {
                providerQueue = emptyList()
                providerQueueIndex = -1
                providerQueueOriginalOrder = null
                queue = listOf(song)
                items = listOf(track.toResolvableMediaItem())
                startIndex = 0
            }
            _queueSongs.value = queue
            _queueCurrentIndex.value = startIndex
            _providerTrack.value = track
            ArtworkRepository.rememberArtwork(song, track.artworkUrl)
            publishSong(song)
            refreshNeighbors()

            mediaController?.let { controller ->
                controller.shuffleModeEnabled = false
                controller.repeatMode = controllerRepeatMode()
                controller.setMediaItems(items, startIndex, prefs.lastPositionMs.coerceAtLeast(0L))
                controller.prepare()
                if (prefs.lastPlaying) controller.play()
            }
        } finally {
            restoring = false
        }
    }

    private fun previewSavedProvider(track: ProviderTrack) {
        if (_currentSong.value != null) return
        val song = track.asSong()
        if (queue.isEmpty()) {
            queue = listOf(song)
            _queueSongs.value = queue
            _queueCurrentIndex.value = 0
        }
        _providerTrack.value = track
        ArtworkRepository.rememberArtwork(song, track.artworkUrl)
        publishSong(song)
        refreshNeighbors()
    }

    /**
     * Pinta la última sesión guardada antes de que el reproductor esté listo.
     * Prioriza la cola mixta, luego la pista de proveedor y por último la
     * instantánea local (que no depende de que MediaStore haya terminado).
     */
    private fun previewSavedSession() {
        if (_currentSong.value != null) return

        val savedMixed = prefs.lastMixedQueue
        if (savedMixed.isNotEmpty()) {
            val savedIndex = prefs.lastMixedQueueIndex
                .takeIf { it in savedMixed.indices } ?: 0
            val entry = manualEntryFor(savedMixed[savedIndex])
            if (entry != null) {
                queue = listOf(entry.song)
                _queueSongs.value = queue
                _queueCurrentIndex.value = 0
                _providerTrack.value = entry.track
                entry.track?.let { provider ->
                    ArtworkRepository.rememberArtwork(entry.song, provider.artworkUrl)
                }
                publishSong(entry.song)
                refreshNeighbors()
                return
            }
        }

        val savedProvider = prefs.lastProviderTrack
        if (savedProvider != null) {
            previewSavedProvider(savedProvider)
            return
        }

        val savedLocal = prefs.lastLocalTrack ?: return
        queue = listOf(savedLocal)
        _queueSongs.value = queue
        _queueCurrentIndex.value = 0
        _providerTrack.value = null
        publishSong(savedLocal)
        refreshNeighbors()
    }

    /**
     * Vuelve a la playlist mixta tal como estaba cargando todas sus entradas
     * en ExoPlayer para que continúe en segundo plano sin intervención del ViewModel.
     */
    private fun restoreMixedPlayback(savedTracks: List<PlaylistTrack>) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount > 0) {
            restorePending = false
            return
        }
        val entries = savedTracks.mapNotNull(::manualEntryFor)
        if (entries.isEmpty()) {
            restorePending = false
            return
        }
        val savedIndex = prefs.lastMixedQueueIndex
        val index = if (savedIndex in entries.indices) savedIndex else 0
        val entry = entries[index]

        val hasRemote = entries.any { it.track != null && it.localUri == null }
        if (hasRemote && !providersReady) {
            entry.track?.let(::previewSavedProvider)
            return
        }

        restorePending = false
        restoring = true
        try {
            manualQueue = entries
            manualQueueIndex = index
            manualQueueOriginalOrder = null
            _queueCurrentIndex.value = index
            providerQueue = emptyList()
            providerQueueIndex = -1
            providerRequestId++
            queue = entries.map { it.song }
            _queueSongs.value = queue
            _providerTrack.value = entry.track
            entry.track?.let { provider ->
                ArtworkRepository.rememberArtwork(entry.song, provider.artworkUrl)
            }
            publishSong(entry.song)
            refreshNeighbors()

            val items = entries.map { it.toMediaItem() }
            controller.shuffleModeEnabled = false
            controller.repeatMode = controllerRepeatMode()
            controller.setMediaItems(items, index, prefs.lastPositionMs.coerceAtLeast(0L))
            controller.prepare()
            if (prefs.lastPlaying) controller.play()
        } finally {
            restoring = false
        }
    }

    /** Guarda canción, posición y estado para la próxima vez que se abra Liora. */
    private fun savePlaybackState() {
        if (restoring || playingUserQueueEntry) return
        val controller = mediaController ?: return
        // Si aún no se restauró la sesión y el timeline está vacío, no se debe
        // sobrescribir la última sesión guardada con un estado transitorio.
        if (restorePending && controller.mediaItemCount == 0) return
        val position = controller.currentPosition.coerceAtLeast(0L)
        val playing = controller.playWhenReady

        if (manualQueue.isNotEmpty()) {
            val index = manualQueueIndex.coerceAtLeast(0)
            prefs.saveMixedPlayback(
                queue = manualQueue.map { it.asPlaylistTrack() },
                queueIndex = index,
                positionMs = position,
                playing = playing,
            )
            return
        }
        val provider = _providerTrack.value
        if (provider != null) {
            val queueIndex = providerQueue.indexOfFirst { it.key() == provider.key() }
                .takeIf { it >= 0 }
                ?: providerQueueIndex
            prefs.saveProviderPlayback(
                track = provider,
                positionMs = position,
                playing = playing,
                queue = providerQueue,
                queueIndex = queueIndex,
            )
            return
        }
        val id = controller.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val queueIds = queue.map { it.id }
        val queueIndex = queue.indexOfFirst { it.id == id }
            .takeIf { it >= 0 }
            ?: _queueCurrentIndex.value
        val snapshot = _currentSong.value?.takeIf { it.id == id }
            ?: queue.firstOrNull { it.id == id }
            ?: songById(id.toString())
            ?: songFromMediaItem(controller.currentMediaItem)
        prefs.savePlayback(
            songId = id,
            positionMs = position,
            playing = playing,
            queue = queueIds,
            queueIndex = queueIndex,
            song = snapshot,
        )
    }

    /** Busca una canción por identificador en lo que hay cargado. */
    private fun songById(mediaId: String?): Song? {
        val id = mediaId?.toLongOrNull() ?: return null
        return (_uiState.value as? UiState.Success)?.songs?.firstOrNull { it.id == id }
            ?: allSongs.firstOrNull { it.id == id }
    }

    /** Recalcula las canciones vecinas según la posición actual en el reproductor. */
    private fun refreshNeighbors() {
        if (!suppressYoutubePrefetch) {
            reconcileYoutubePrefetch(
                mediaController,
                allowPrefetch = _isPlaying.value &&
                        mediaController?.playbackState == Player.STATE_READY,
            )
        }
        if (userQueue.isNotEmpty()) {
            val previous = when {
                manualQueue.isNotEmpty() -> manualQueue.getOrNull(manualQueueIndex - 1)?.song
                providerQueue.isNotEmpty() -> providerQueue.getOrNull(providerQueueIndex - 1)
                    ?.asSong()

                else -> {
                    val controller = mediaController
                    val idx = controller?.currentMediaItemIndex ?: -1
                    if (controller != null && idx - 1 >= 0) {
                        songOf(controller.getMediaItemAt(idx - 1))
                    } else {
                        null
                    }
                }
            }
            _neighbors.value = QueueNeighbors(previous = previous, next = userQueue.first().song)
            return
        }
        if (playingUserQueueEntry) {
            val next = when (val resume = queueResumePoint) {
                is QueueResumePoint.Mixed -> manualQueue.getOrNull(resume.index + 1)?.song
                is QueueResumePoint.Provider -> providerQueue.getOrNull(resume.index + 1)?.asSong()
                is QueueResumePoint.SingleProvider -> null
                is QueueResumePoint.Local -> resume.songs.getOrNull(resume.index + 1)
                null -> null
            }
            _neighbors.value = QueueNeighbors(next = next)
            return
        }
        if (manualQueue.isNotEmpty() && manualQueueIndex in manualQueue.indices) {
            _neighbors.value = QueueNeighbors(
                previous = manualQueue.getOrNull(manualQueueIndex - 1)?.song,
                next = manualQueue.getOrNull(manualQueueIndex + 1)?.song,
            )
            return
        }
        if (providerQueue.isNotEmpty() && providerQueueIndex in providerQueue.indices) {
            _neighbors.value = QueueNeighbors(
                previous = providerQueue.getOrNull(providerQueueIndex - 1)?.asSong(),
                next = providerQueue.getOrNull(providerQueueIndex + 1)?.asSong(),
            )
            return
        }
        val controller = mediaController
        val index = controller?.currentMediaItemIndex ?: -1
        if (controller == null || index < 0 || controller.mediaItemCount == 0) {
            _neighbors.value = QueueNeighbors()
            return
        }
        val previous = if (index - 1 >= 0) {
            songOf(controller.getMediaItemAt(index - 1))
        } else {
            null
        }
        val next = if (index + 1 < controller.mediaItemCount) {
            songOf(controller.getMediaItemAt(index + 1))
        } else {
            null
        }
        _neighbors.value = QueueNeighbors(previous = previous, next = next)
    }

    /** Devuelve el ID de YouTube si el MediaItem es una pista reproducible de ytmusic. */
    private fun prefetchableYoutubeIdOf(mediaItem: MediaItem?): String? {
        if (mediaItem == null) return null
        val provider = mediaItem.mediaMetadata.extras?.getString(EXTRA_PROVIDER_ID)
        if (provider != "ytmusic") return null
        val id = mediaItem.mediaId.trim()
        return id.takeIf { YOUTUBE_VIDEO_ID_REGEX.matches(it) }
    }

    /**
     * Mantiene el prefetch de audio de la siguiente pista de YouTube.
     *
     * Si la pista prefetcheada pasa a ser la actual, se deja de rastrear (su
     * resolución ya pertenece a la reproducción). Si deja de ser la siguiente
     * o la actual, se cancela. Con [allowPrefetch] en true lanza el prefetch
     * de la siguiente pista si aún no se había pedido para la actual.
     */
    private fun reconcileYoutubePrefetch(controller: MediaController?, allowPrefetch: Boolean) {
        val currentIndex = controller?.currentMediaItemIndex ?: -1
        val currentItem = if (controller != null && currentIndex >= 0) {
            runCatching { controller.getMediaItemAt(currentIndex) }.getOrNull()
        } else {
            null
        }
        val currentYtId = prefetchableYoutubeIdOf(currentItem)
        val nextItem = if (controller != null && currentIndex >= 0 &&
            currentIndex + 1 < controller.mediaItemCount
        ) {
            runCatching { controller.getMediaItemAt(currentIndex + 1) }.getOrNull()
        } else {
            null
        }
        val nextYtId = prefetchableYoutubeIdOf(nextItem)?.takeIf { it != currentYtId }

        val previous = prefetchedYoutubeTrackId
        if (previous != null) {
            if (previous == currentYtId) {
                prefetchedYoutubeTrackId = null
            } else if (previous != nextYtId) {
                extensions.youtube.cancelResolve(previous)
                prefetchedYoutubeTrackId = null
            }
        }

        if (!allowPrefetch) {
            if (prefetchTriggeredForTrackId != currentYtId) {
                prefetchTriggeredForTrackId = null
            }
            return
        }
        if (nextYtId == null) {
            prefetchTriggeredForTrackId = currentYtId
            return
        }
        if (prefetchedYoutubeTrackId == nextYtId &&
            prefetchTriggeredForTrackId == currentYtId
        ) {
            return
        }
        prefetchedYoutubeTrackId = nextYtId
        prefetchTriggeredForTrackId = currentYtId
        com.liora.android.extensions.ExtLog.i(
            "YT prefetch programado siguiente=$nextYtId actual=$currentYtId",
        )
        extensions.youtube.prefetchAudio(nextYtId)
    }

    fun loadSongs() {
        if (songsLoadJob?.isActive == true) return
        songsLoadJob = viewModelScope.launch {
            var cachePublished = false
            try {
                val cached = repository.getCachedLocalSongs()
                if (cached != null) {
                    allSongs = cached
                    publishSongs()
                    cachePublished = true
                } else {
                    _uiState.value = UiState.Loading
                }

                val refreshed = repository.refreshLocalSongs()
                if (!cachePublished || refreshed != allSongs) {
                    allSongs = refreshed
                    publishSongs()
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (!cachePublished) {
                    _uiState.value = UiState.Error(
                        error.localizedMessage ?: "Error al cargar canciones",
                    )
                } else {
                    Log.w(
                        "LioraLibraryCache",
                        "No se pudo actualizar MediaStore; se conserva la caché",
                        error
                    )
                }
            }
        }
    }

    fun rescanSongs(onDone: (Int, Int) -> Unit) {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            try {
                allSongs = repository.refreshLocalSongs()
                publishSongs()
                onDone(_folders.value.size, (_uiState.value as? UiState.Success)?.songs?.size ?: 0)
            } catch (e: Exception) {
                onDone(-1, 0)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun setFolderExcluded(folder: String, excluded: Boolean) {
        val updated = _excludedFolders.value.toMutableSet().apply {
            if (excluded) add(folder) else remove(folder)
        }
        _excludedFolders.value = updated
        prefs.excludedFolders = updated
        publishSongs()
    }

    fun setFilterSystemSounds(filter: Boolean) {
        prefs.filterSystemSounds = filter
        _filterSystemSounds.value = filter
        publishSongs()
    }

    fun setSpatialAudio(enabled: Boolean) {
        prefs.spatialAudio = enabled
        _spatialAudio.value = enabled
    }

    /**
     * AutoMix y crossfade fijo son mutuamente excluyentes: activar AutoMix
     * apaga el crossfade para que solo un efecto mande sobre el volumen.
     */
    fun setAutoMix(enabled: Boolean) {
        prefs.autoMix = enabled
        _autoMix.value = enabled
        if (enabled && prefs.crossfadeSeconds > 0) {
            prefs.crossfadeSeconds = 0
            _crossfadeSeconds.value = 0
        }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val value = seconds.coerceIn(0, 12)
        prefs.crossfadeSeconds = value
        _crossfadeSeconds.value = value
        // Encender crossfade apaga AutoMix: nunca deben coincidir.
        if (value > 0 && prefs.autoMix) {
            prefs.autoMix = false
            _autoMix.value = false
        }
    }

    /** Enciende o apaga el crossfade fijo usando una duración por defecto. */
    fun toggleCrossfade() {
        setCrossfadeSeconds(if (_crossfadeSeconds.value > 0) 0 else DEFAULT_CROSSFADE_SECONDS)
    }

    private companion object {
        /** Duración del crossfade fijo al activarlo desde la cola (segundos). */
        const val DEFAULT_CROSSFADE_SECONDS = 6
    }

    /** Deja que el analizador de AutoMix decida el timing y la longitud de la
     * transición a partir del tempo, energía y estructura de cada pista,
     * en vez de usar un crossfade fijo. */
    fun setSmartFadeEnabled(enabled: Boolean) {
        prefs.smartFadeEnabled = enabled
        _smartFadeEnabled.value = enabled
    }

    /** Recorta automáticamente las pausas de más de un segundo dentro de una
     * canción antes de mezclarla. */
    fun setSkipSilence(enabled: Boolean) {
        prefs.skipSilence = enabled
        _skipSilence.value = enabled
    }

    /** Pausa la reproducción cuando el volumen multimedia del teléfono llega a 0. */
    fun setPauseOnZeroVolume(enabled: Boolean) {
        prefs.pauseOnZeroVolume = enabled
        _pauseOnZeroVolume.value = enabled
    }

    fun setCacheMaxMb(maxMb: Int) {
        prefs.cacheMaxMb = maxMb
        _cacheMaxMb.value = maxMb
        viewModelScope.launch(Dispatchers.IO) {
            cache.trimTo(maxMb)
            _cacheBytes.value = cache.usageBytes()
        }
    }

    private fun publishSongs() {
        val excluded = _excludedFolders.value
        val filterSystem = _filterSystemSounds.value
        _folders.value = allSongs.toAudioFolders()
        _uiState.value = UiState.Success(
            allSongs.filter { song ->
                song.folder !in excluded && (!filterSystem || !song.systemSound)
            },
        )
        refreshDownloadedKeys()
        restorePlaybackIfPossible()
    }

    /**
     * Construye la lista de MediaItems combinando el contexto y las inserciones
     * pendientes de `userQueue` justo después de [startIndex].
     */
    private fun buildTimelineWithUserQueue(
        contextItems: List<MediaItem>,
        startIndex: Int,
    ): List<MediaItem> {
        if (userQueue.isEmpty() || contextItems.isEmpty()) return contextItems
        val clamped = startIndex.coerceIn(contextItems.indices)
        val beforeAndCurrent = contextItems.take(clamped + 1)
        val after = contextItems.drop(clamped + 1)
        return beforeAndCurrent + userQueue.map { it.toMediaItem() } + after
    }

    fun playSong(song: Song) {
        leaveUserQueueForContextSelection()
        val songs = (_uiState.value as? UiState.Success)?.songs.orEmpty().ifEmpty { listOf(song) }
        val startIndex = songs.indexOfFirst { it.id == song.id }.coerceAtLeast(0)

        queue = songs
        _queueSongs.value = queue
        _queueCurrentIndex.value = startIndex
        rememberContextForPendingUserQueue(QueueResumePoint.Local(songs.toList(), startIndex))
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerQueueOriginalOrder = null
        localQueueOriginalOrder = null
        providerRequestId++
        clearManualQueue()
        applyControllerRepeatMode()
        publishSong(song)
        _providerTrack.value = null
        ProviderSourceRegistry.clear()

        val items = buildTimelineWithUserQueue(songs.map { it.toMediaItem() }, startIndex)
        mediaController?.let { controller ->
            controller.shuffleModeEnabled =
                if (userQueue.isEmpty()) _shuffleEnabled.value else false
            controller.setMediaItems(items, startIndex, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
        resolveStreamFor(song)
    }

    fun playSongs(songs: List<Song>, startSong: Song) {
        if (songs.isEmpty()) return
        leaveUserQueueForContextSelection()
        val startIndex = songs.indexOfFirst { it.id == startSong.id }.coerceAtLeast(0)
        queue = songs
        _queueSongs.value = queue
        _queueCurrentIndex.value = startIndex
        rememberContextForPendingUserQueue(QueueResumePoint.Local(songs.toList(), startIndex))
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerQueueOriginalOrder = null
        localQueueOriginalOrder = null
        providerRequestId++
        clearManualQueue()
        applyControllerRepeatMode()
        publishSong(songs[startIndex])
        _providerTrack.value = null
        ProviderSourceRegistry.clear()

        val items = buildTimelineWithUserQueue(songs.map { it.toMediaItem() }, startIndex)
        mediaController?.let { controller ->
            controller.shuffleModeEnabled =
                if (userQueue.isEmpty()) _shuffleEnabled.value else false
            controller.setMediaItems(items, startIndex, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
        resolveStreamFor(startSong)
    }

    private fun resolveStreamFor(song: Song) {
        if (extensions.registry.all().none { it.enabled }) return
        viewModelScope.launch {
            val match = runCatching { extensions.providers.resolveSong(song) }.getOrNull()
            if (match != null) {
                _streamMatch.value = StreamMatch(song.id, match)
            }
        }
    }

    data class StreamMatch(val songId: Long, val track: ProviderTrack)

    private val _streamMatch = MutableStateFlow<StreamMatch?>(null)
    val streamMatch: StateFlow<StreamMatch?> = _streamMatch.asStateFlow()

    fun playStreamOf(song: Song) {
        providerRequestId++
        viewModelScope.launch {
            val match = _streamMatch.value?.takeIf { it.songId == song.id }?.track
                ?: runCatching { extensions.providers.resolveSong(song) }.getOrNull()
            if (match == null) return@launch
            val providerSong = match.asSong()
            leaveUserQueueForContextSelection()
            providerQueue = emptyList()
            providerQueueIndex = -1
            providerQueueOriginalOrder = null
            localQueueOriginalOrder = null
            clearManualQueue()
            queue = listOf(providerSong)
            rememberContextForPendingUserQueue(QueueResumePoint.SingleProvider(match))
            applyControllerRepeatMode()
            _queueSongs.value = queue
            _queueCurrentIndex.value = 0
            _providerTrack.value = match
            ArtworkRepository.rememberArtwork(providerSong, match.artworkUrl)
            publishSong(providerSong)
            val items = buildTimelineWithUserQueue(listOf(match.toResolvableMediaItem()), 0)
            mediaController?.let { controller ->
                controller.shuffleModeEnabled = false
                controller.setMediaItems(items, 0, 0L)
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
        }
    }

    fun playProviderTrack(track: ProviderTrack, forceRemote: Boolean = false) {
        leaveUserQueueForContextSelection()
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerQueueOriginalOrder = null
        localQueueOriginalOrder = null
        clearManualQueue()
        rememberContextForPendingUserQueue(QueueResumePoint.SingleProvider(track))
        applyControllerRepeatMode()
        playProviderTrackInternal(track, forceRemote = forceRemote)
    }

    /**
     * Entrega toda la lista de proveedor a ExoPlayer mediante URIs diferidas
     * (`liora://resolve/...`). Así la cola continúa en segundo plano aunque
     * la Activity y el ViewModel se cierren.
     */
    fun playProviderQueue(tracks: List<ProviderTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        leaveUserQueueForContextSelection()
        val index = startIndex.coerceIn(tracks.indices)
        providerQueue = tracks
        providerQueueIndex = index
        providerQueueOriginalOrder = null
        localQueueOriginalOrder = null
        clearManualQueue()
        if (_shuffleEnabled.value && index < providerQueue.lastIndex) {
            providerQueueOriginalOrder = providerQueue.toList()
            providerQueue = providerQueue.take(index + 1) + providerQueue.drop(index + 1).shuffled()
        }
        queue = providerQueue.map { it.asSong() }
        _queueSongs.value = queue
        _queueCurrentIndex.value = index
        rememberContextForPendingUserQueue(QueueResumePoint.Provider(index))
        applyControllerRepeatMode()

        val activeTrack = providerQueue[index]
        val activeSong = activeTrack.asSong()
        _providerTrack.value = activeTrack
        ArtworkRepository.rememberArtwork(activeSong, activeTrack.artworkUrl)
        publishSong(activeSong)

        val items = buildTimelineWithUserQueue(
            providerQueue.map { it.toResolvableMediaItem() },
            index,
        )
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = false
            controller.repeatMode = controllerRepeatMode()
            controller.setMediaItems(items, index, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
    }

    /** Salta a otra pista de la lista de proveedor ya cargada en ExoPlayer. */
    private fun playProviderQueueAt(index: Int) {
        val track = providerQueue.getOrNull(index) ?: return
        providerQueueIndex = index
        _queueCurrentIndex.value = index
        applyControllerRepeatMode()
        val song = track.asSong()
        _providerTrack.value = track
        ArtworkRepository.rememberArtwork(song, track.artworkUrl)
        publishSong(song)

        val items = buildTimelineWithUserQueue(
            providerQueue.map { it.toResolvableMediaItem() },
            index,
        )
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = false
            controller.repeatMode = controllerRepeatMode()
            controller.setMediaItems(items, index, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
    }

    private fun playProviderTrackInternal(track: ProviderTrack, forceRemote: Boolean = false) {
        ++providerRequestId
        // Al buscar un videoclip no se debe sustituir por una descarga local
        // con el mismo título: se perdería justamente el vídeo pedido.
        val localUri = if (forceRemote) null else localUriFor(track)
        if (!forceRemote && !videoRequested && localUri == null &&
            providerQueue.isEmpty() && userQueue.isEmpty()
        ) {
            val localSong = allSongs.firstOrNull { song ->
                song.title.equals(track.title, ignoreCase = true) &&
                        song.artist.equals(track.artist, ignoreCase = true)
            }
            if (localSong != null) {
                abandonVideoForLocalPlayback()
                playSong(localSong)
                return
            }
        }
        // Un archivo descargado no tiene stream de vídeo. Sin esto, el menú
        // seguía diciendo "Ver versión en audio" y el vídeo nunca llegaba.
        // En modo vídeo sobre YouTube Music la pista se resuelve remota para
        // buscar su videoclip, aunque exista una copia descargada.
        if (localUri != null && !(videoRequested && track.providerId == "ytmusic")) {
            abandonVideoForLocalPlayback()
        }

        val song = track.asSong().copy(contentUri = localUri?.let(Uri::parse) ?: Uri.EMPTY)
        ensureQueueForProvider(song)
        _providerTrack.value = track
        if (track.album.isNotBlank()) {
            _playbackContextTitle.value = track.album
        } else if (_playbackContextTitle.value.isBlank()) {
            _playbackContextTitle.value = "Selecciones rápidas"
        }
        if (localUri != null) ProviderSourceRegistry.clear()
        ArtworkRepository.rememberArtwork(song, track.artworkUrl)
        publishSong(song)

        val items = buildTimelineWithUserQueue(
            listOf(track.toResolvableMediaItem(forceRemote = forceRemote)),
            0,
        )
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = false
            controller.repeatMode = controllerRepeatMode()
            controller.setMediaItems(items, 0, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
    }

    /**
     * Al reproducir un archivo local no hay vídeo que pedir. Deja el modo en
     * audio para que el menú no anuncie una versión en vídeo que nunca llega.
     */
    private fun abandonVideoForLocalPlayback() {
        if (!videoRequested) return
        setVideoState(VideoModeState.AudioOnly, "pista local sin vídeo")
        _downloadMessage.value = "Esta pista está descargada: se reproduce en audio"
    }

    private fun ensureQueueForProvider(song: Song) {
        if (providerQueue.isNotEmpty()) {
            queue = providerQueue.map { it.asSong() }
            _queueCurrentIndex.value = providerQueueIndex.coerceAtLeast(0)
        } else {
            queue = listOf(song)
            _queueCurrentIndex.value = 0
        }
        _queueSongs.value = queue
    }

    /** La pista de proveedor cuyas opciones se están enseñando. */
    private val _providerOptions = MutableStateFlow<ProviderTrack?>(null)
    val providerOptions: StateFlow<ProviderTrack?> = _providerOptions.asStateFlow()

    private val _signingIn = MutableStateFlow<String?>(null)
    val signingIn: StateFlow<String?> = _signingIn.asStateFlow()

    private val _signedIn = MutableStateFlow(extensions.sessions.has("youtube"))
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    private val _accountAvatarUri = MutableStateFlow(
        extensions.sessions.avatarUrl("youtube"),
    )
    val accountAvatarUri: StateFlow<String?> = _accountAvatarUri.asStateFlow()

    val activeYoutubeAccountName: StateFlow<String> = extensions.accounts.session
        .map { session ->
            session?.name?.takeIf { it.isNotBlank() } ?: "YouTube"
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, "YouTube")

    private val _youtubeMusicLibrary = MutableStateFlow(YoutubeMusicLibraryState())
    val youtubeMusicLibrary: StateFlow<YoutubeMusicLibraryState> =
        _youtubeMusicLibrary.asStateFlow()
    private var youtubeMusicLibraryJob: Job? = null

    private val _youtubeLoginRequest = MutableStateFlow<WebLoginRequest?>(null)
    val youtubeLoginRequest: StateFlow<WebLoginRequest?> = _youtubeLoginRequest.asStateFlow()

    private val _youtubeLoginValidating = MutableStateFlow(false)
    val youtubeLoginValidating: StateFlow<Boolean> = _youtubeLoginValidating.asStateFlow()

    private val _youtubeLoginError = MutableStateFlow<String?>(null)
    val youtubeLoginError: StateFlow<String?> = _youtubeLoginError.asStateFlow()

    private val _youtubeAccountActionBusy = MutableStateFlow(false)
    val youtubeAccountActionBusy: StateFlow<Boolean> = _youtubeAccountActionBusy.asStateFlow()

    private val _youtubeAccountMessage = MutableStateFlow<String?>(null)
    val youtubeAccountMessage: StateFlow<String?> = _youtubeAccountMessage.asStateFlow()

    init {
        viewModelScope.launch {
            extensions.accounts.session.collect { session ->
                val newKey = session?.cacheKey
                val accountChanged = homeSessionInitialized && newKey != lastHomeSessionKey
                lastHomeSessionKey = newKey
                homeSessionInitialized = true

                _signedIn.value = session?.isSignedIn == true
                _accountAvatarUri.value = session?.avatar

                if (accountChanged) {
                    homeJob?.cancel()
                    homeLoaded = false
                    homeContinuation = null
                    _homeLoadingMore.value = false
                    _homeShelves.value = emptyList()
                    closeHomeBrowse()
                    val opened = _providerCollection.value?.collection
                    if (opened != null &&
                        opened.providerId == "ytmusic" &&
                        opened.kind == ProviderCollectionKind.PLAYLIST &&
                        opened.id.removePrefix("VL") == "LM"
                    ) {
                        closeProviderCollection()
                    }
                    withContext(Dispatchers.IO) {
                        runCatching { providerHomeDiskCache.write(emptyList(), null) }
                        runCatching { providerCollectionDiskCache.invalidate(youtubeLikedCollection()) }
                    }
                    if (providersReady) {
                        loadProviderHome(force = true)
                    }
                }

                if (session?.isSignedIn == true) {
                    refreshYoutubeMusicLibrary()
                    if (_isPlaying.value) startYoutubePlaybackTracking()
                } else {
                    finishYoutubePlaybackTracking()
                    youtubeMusicLibraryJob?.cancel()
                    _youtubeMusicLibrary.value = YoutubeMusicLibraryState()
                }
            }
        }
    }

    fun refreshYoutubeMusicLibrary() {
        val session = extensions.accounts.session.value
        if (session?.isSignedIn != true) {
            _youtubeMusicLibrary.value = YoutubeMusicLibraryState()
            return
        }
        val sessionKey = session.cacheKey
        youtubeMusicLibraryJob?.cancel()
        youtubeMusicLibraryJob = viewModelScope.launch {
            _youtubeMusicLibrary.update { current ->
                current.copy(loading = true, error = null)
            }
            try {
                val library = withContext(Dispatchers.IO) {
                    extensions.providers.youtubeMusicLibrary()
                }
                if (extensions.accounts.session.value?.cacheKey == sessionKey) {
                    _youtubeMusicLibrary.value = YoutubeMusicLibraryState(
                        loading = false,
                        playlists = library.playlists,
                        albums = library.albums,
                        artists = library.artists,
                        recommendationShelves = library.recommendationShelves,
                    )
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                if (extensions.accounts.session.value?.cacheKey == sessionKey) {
                    _youtubeMusicLibrary.update {
                        it.copy(
                            loading = false,
                            error = error.message
                                ?: "No se pudo cargar la biblioteca de YouTube Music"
                        )
                    }
                }
            }
        }
    }

    fun startYoutubeSignIn() {
        _youtubeLoginError.value = null
        viewModelScope.launch {
            runCatching { extensions.accounts.prepareNewLogin() }
                .onFailure {
                    _youtubeLoginError.value = "No se pudo preparar el navegador: ${it.message}"
                }
                .onSuccess {
                    _youtubeLoginRequest.value = WebLoginRequest(mode = WebSessionMode.SIGN_IN)
                }
        }
    }

    fun startYoutubeChannelSwitcher(accountId: String) {
        _youtubeLoginError.value = null
        viewModelScope.launch {
            val ready = runCatching { extensions.accounts.prepareChannelSwitcher(accountId) }
                .getOrElse {
                    _youtubeLoginError.value = "No se pudo preparar el navegador: ${it.message}"
                    false
                }
            if (!ready) {
                _youtubeAccountMessage.value = "La cuenta ya no está guardada."
                return@launch
            }
            _youtubeLoginRequest.value = WebLoginRequest(
                mode = WebSessionMode.SWITCH_CHANNEL,
                accountId = accountId,
            )
        }
    }

    fun cancelYoutubeLogin() {
        extensions.accounts.restoreBrowserSession()
        _youtubeLoginRequest.value = null
        _youtubeLoginError.value = null
        _youtubeLoginValidating.value = false
    }

    fun onYoutubeSessionCaptured(captured: CapturedSession) {
        val request = _youtubeLoginRequest.value ?: return
        if (_youtubeLoginValidating.value) return
        _youtubeLoginValidating.value = true
        _youtubeLoginError.value = null
        viewModelScope.launch {
            try {
                val result = extensions.accounts.applyCaptured(
                    captured = captured,
                    mode = request.mode,
                    accountId = request.accountId,
                )
                result.fold(
                    onSuccess = {
                        _youtubeLoginRequest.value = null
                        _youtubeLoginError.value = null
                        runCatching { extensions.reloadSessionUsers("youtube") }
                        if (providersReady) loadProviderHome(force = true)
                        refreshYoutubeMusicLibrary()
                    },
                    onFailure = { error ->
                        _youtubeLoginError.value = error.message
                            ?: "YouTube Music no pudo validar esta sesión."
                    },
                )
            } finally {
                _youtubeLoginValidating.value = false
            }
        }
    }

    fun selectYoutubeProfile(accountId: String, profileId: String) {
        if (_youtubeAccountActionBusy.value) return
        viewModelScope.launch {
            _youtubeAccountActionBusy.value = true
            try {
                val result = extensions.accounts.selectProfile(accountId, profileId)
                result.fold(
                    onSuccess = {
                        runCatching { extensions.reloadSessionUsers("youtube") }
                        if (providersReady) loadProviderHome(force = true)
                        refreshYoutubeMusicLibrary()
                        _youtubeAccountMessage.value = "Canal cambiado."
                    },
                    onFailure = { error ->
                        _youtubeAccountMessage.value = error.message
                            ?: "No se pudo cambiar el canal."
                    },
                )
            } finally {
                _youtubeAccountActionBusy.value = false
            }
        }
    }

    fun refreshYoutubeProfiles(accountId: String) {
        if (_youtubeAccountActionBusy.value) return
        viewModelScope.launch {
            _youtubeAccountActionBusy.value = true
            try {
                val result = extensions.accounts.refreshProfiles(accountId)
                result.fold(
                    onSuccess = { _youtubeAccountMessage.value = "Canales actualizados." },
                    onFailure = { error ->
                        _youtubeAccountMessage.value = error.message
                            ?: "No se pudieron actualizar los canales."
                    },
                )
            } finally {
                _youtubeAccountActionBusy.value = false
            }
        }
    }

    fun removeYoutubeAccount(accountId: String) {
        val removed = extensions.accounts.removeAccount(accountId)
        _youtubeAccountMessage.value = if (removed) {
            "Cuenta eliminada."
        } else {
            "La cuenta ya no estaba guardada."
        }
        if (removed) {
            viewModelScope.launch {
                runCatching { extensions.reloadSessionUsers("youtube") }
                if (providersReady) loadProviderHome(force = true)
            }
        }
    }

    fun dismissYoutubeAccountMessage() {
        _youtubeAccountMessage.value = null
    }

    fun startSignIn(service: String) {
        _signingIn.value = service
    }

    fun cancelSignIn() {
        _signingIn.value = null
    }

    fun onSessionCaptured(service: String, cookies: String, sapisid: String?, avatarUrl: String?) {
        extensions.sessions.save(service, cookies, sapisid, avatarUrl)
        _signingIn.value = null
        _signedIn.value = extensions.sessions.has(service)
        _accountAvatarUri.value = extensions.sessions.avatarUrl(service)
        viewModelScope.launch { extensions.reloadSessionUsers(service) }
    }

    fun dismissProviderOptions() {
        _providerOptions.value = null
    }

    fun showProviderOptions(track: ProviderTrack) {
        _providerOptions.value = track
    }

    // -------------------------------------------------------------- playlists

    fun currentPlaylistTrack(): PlaylistTrack? {
        val song = _currentSong.value ?: return null
        val provider = _providerTrack.value
        return if (provider != null) {
            PlaylistTrack.from(provider, localUriFor(provider))
        } else {
            PlaylistTrack.from(song)
        }
    }

    /**
     * Alterna entre la versión en vídeo y el audio.
     *
     * Al pedir vídeo se busca el videoclip real en YouTube, se prueban los
     * candidatos y solo se reproduce el primero que tenga stream visual de
     * verdad (nunca una pista ATV de carátula estática). Al volver se
     * resuelve el mismo tema solo como audio, sin mover la posición.
     */
    fun toggleVideoVersion() {
        // La opción sigue al estado visible: "audio" solo si el vídeo está
        // cargado o en camino. Si antes falló, volver a pulsar reintenta.
        val videoActive = _videoModeState.value is VideoModeState.Loading ||
                _videoModeState.value is VideoModeState.Active
        if (videoActive) {
            setVideoMode(false)
            return
        }
        val track = providerTrackFor(mediaController?.currentMediaItem) ?: _providerTrack.value
        if (track == null || track.providerId != "ytmusic") {
            _downloadMessage.value = "Solo YouTube Music tiene versión en vídeo"
            return
        }
        cancelVideoSearch()
        // La intención es global desde este momento: cualquier pista de la
        // cola que se reproduzca después también pedirá su vídeo.
        VideoPlaybackIntent.clearSuppressions()
        VideoPlaybackIntent.enable()
        clearVideoLookupState()
        checkAndShowVideoExperimentalWarning()
        Log.i("LioraTraduce", "toggleVideoVersion: '${track.title}' de '${track.artist}'")
        startVideoLookupForCurrentTrack(auto = false, reason = "búsqueda manual de vídeo")
    }

    private fun checkAndShowVideoExperimentalWarning() {
        if (!prefs.videoExperimentalWarned) {
            prefs.videoExperimentalWarned = true
            _downloadMessage.value = "La función de reproducir vídeos aún es experimental, por lo que puede tener fallos. Desactívala si el vídeo no se reproduce correctamente."
        }
    }

    private data class VideoVersionLookup(
        val candidateId: String? = null,
        val label: String? = null,
    )

    /** Devuelve el candidato de vídeo que marca la URI actual, o null si es audio. */
    private fun videoCandidateIdOf(mediaItem: MediaItem?): String? {
        val uri = mediaItem?.localConfiguration?.uri ?: return null
        if (uri.scheme != PlaybackService.RESOLVE_SCHEME ||
            uri.host != PlaybackService.RESOLVE_HOST
        ) return null
        if (uri.getQueryParameter("video") != "1") return null
        return uri.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun clearVideoLookupState() {
        activeVideoCandidateId = null
        videoLookupTrackId = null
        videoFreshRetryCandidateId = null
        videoFreshRetryCount = 0
        handledVideoFailureCandidateId = null
        pendingVideoSeekTrackId = null
    }

    private fun reinvalidateVideoCandidate(candidateId: String) {
        runCatching { extensions.providers.invalidateYoutubeVideo(candidateId) }
    }

    /**
     * Busca y reproduce el videoclip real de la pista actual, sea porque el
     * usuario lo pidió o porque la cola avanzó en modo vídeo.
     *
     * Nunca sustituye la cola: solo cambia la URI resuelta del elemento actual
     * (mismo `mediaId` y metadatos del tema) para apuntar al candidato elegido
     * con `video=1`. Mientras busca o si no encuentra ninguno, la pista original
     * sigue sonando en audio.
     */
    private fun startVideoLookupForCurrentTrack(
        auto: Boolean,
        reason: String,
        ignoreTrackSuppression: Boolean = false,
    ) {
        if (!videoRequested) return
        val controller = mediaController
        val currentItem = controller?.currentMediaItem
        val track = providerTrackFor(currentItem) ?: _providerTrack.value
        if (track == null || track.providerId != "ytmusic" || track.id.isBlank()) {
            setVideoState(VideoModeState.AudioOnly, "la pista actual no es de YouTube Music")
            return
        }
        val currentCandidate = activeVideoCandidateId ?: videoCandidateIdOf(currentItem)
        if (videoSearchJob?.isActive == true &&
            videoLookupTrackId == track.id &&
            currentCandidate == null
        ) {
            Log.i("LioraTraduce", "startVideoLookup: ya hay búsqueda activa para ${track.id}")
            return
        }
        // En un cambio de pista, si ya se agotaron sus candidatos antes, no
        // repetir la búsqueda automáticamente; el modo global sigue activo
        // para la siguiente canción y una pulsación manual reintenta.
        if (auto && !ignoreTrackSuppression && currentCandidate == null &&
            VideoPlaybackIntent.isSuppressed(track.id)
        ) {
            Log.i(
                "LioraTraduce",
                "startVideoLookup: ${track.id} ya sin vídeo conocido ($reason)",
            )
            videoLookupTrackId = null
            setVideoState(VideoModeState.AudioOnly, "pista sin vídeo conocido")
            return
        }

        cancelVideoSearch()
        val searchGeneration = videoSearchGeneration
        val requestTrackId = track.id
        videoLookupTrackId = requestTrackId
        activeVideoCandidateId = null
        videoFreshRetryCandidateId = null
        videoFreshRetryCount = 0
        // Si veníamos de un candidato fallido o estático, se vuelve al audio
        // original de inmediato mientras se busca el siguiente.
        if (currentCandidate != null) {
            Log.i(
                "LioraTraduce",
                "startVideoLookup: $reason; se restaura el audio de $requestTrackId mientras tanto",
            )
            rebuildCurrentTimeline(videoCandidateId = null)
        }
        setVideoState(VideoModeState.Loading, reason)
        if (!auto) _downloadMessage.value = "Buscando versión en vídeo..."

        val title = track.title
        val artist = track.artist
        val expectedDurationMs = track.durationMs.takeIf { it > 0L }
            ?: ((_currentSong.value?.duration ?: 0L).coerceAtLeast(0L) * 1_000L)

        videoSearchJob = viewModelScope.launch {
            try {
                val lookup = withContext(Dispatchers.IO) {
                    val resolver = extensions.youtube
                    val providers = extensions.providers
                    val store = (appContext as? LioraApplication)?.videoStore
                    val maxHeight = VideoTrackPolicy.limitsFor(appContext).maxHeight
                    val probeTimeoutMs = 35_000L

                    suspend fun probe(candidateId: String): Boolean {
                        if (VideoPlaybackIntent.isSuppressed(candidateId)) return false
                        val stored = runCatching {
                            store?.existingForPlayback(candidateId)
                        }.getOrNull()
                        if (stored != null) {
                            Log.i(
                                "LioraTraduce",
                                "startVideoLookup: vídeo real guardado para $candidateId",
                            )
                            return true
                        }
                        resolver.invalidateVideoUnavailable(candidateId)
                        val streams = withTimeoutOrNull(probeTimeoutMs) {
                            providers.youtubePlaybackStreams(
                                trackId = candidateId,
                                preferVideo = true,
                                maxVideoHeight = maxHeight,
                                videoOnlyProbe = true,
                            )
                        }
                        val type = streams?.musicVideoType
                        if (MusicVideoTypes.isStaticArtTrack(type)) {
                            Log.i(
                                "LioraTraduce",
                                "startVideoLookup: $candidateId es ATV (carátula), se descarta",
                            )
                            VideoPlaybackIntent.suppress(candidateId)
                            runCatching { store?.delete(candidateId) }
                            return false
                        }
                        val video = streams?.video
                        val usable = video != null && !video.isExpired()
                        if (!usable && streams != null) {
                            Log.i(
                                "LioraTraduce",
                                "startVideoLookup: $candidateId no tiene stream visual; se descarta",
                            )
                            VideoPlaybackIntent.suppress(candidateId)
                        }
                        return usable
                    }

                    // Atajo: si la propia pista ya tiene un vídeo real guardado
                    // (con tipo conocido distinto de ATV), se usa sin buscar.
                    if (!VideoPlaybackIntent.isSuppressed(requestTrackId)) {
                        val storedCurrent = runCatching {
                            store?.existingForPlayback(requestTrackId)
                        }.getOrNull()
                        if (storedCurrent != null) {
                            Log.i(
                                "LioraTraduce",
                                "startVideoLookup: vídeo real guardado para $requestTrackId",
                            )
                            return@withContext VideoVersionLookup(
                                candidateId = requestTrackId,
                                label = title,
                            )
                        }
                    }

                    val candidates = resolver.resolveVideoCandidates(
                        title = title,
                        artist = artist,
                        limit = 10,
                        expectedDurationMs = expectedDurationMs,
                    )
                    val probed = mutableSetOf<String>()
                    var picked: ProviderTrack? = null
                    for (candidate in candidates) {
                        if (!probed.add(candidate.id)) continue
                        if (probe(candidate.id)) {
                            picked = candidate
                            break
                        }
                    }
                    // Respaldo: si la pista actual es un videoclip real (no ATV)
                    // y la búsqueda no encontró otro, se usa su propio flujo.
                    if (picked == null && probed.add(requestTrackId) &&
                        !VideoPlaybackIntent.isSuppressed(requestTrackId)
                    ) {
                        if (probe(requestTrackId)) {
                            return@withContext VideoVersionLookup(
                                candidateId = requestTrackId,
                                label = title,
                            )
                        }
                    }
                    if (picked != null) {
                        VideoVersionLookup(
                            candidateId = picked.id,
                            label = picked.title,
                        )
                    } else {
                        VideoVersionLookup()
                    }
                }
                if (searchGeneration != videoSearchGeneration || !videoRequested) {
                    Log.i("LioraTraduce", "startVideoLookup: búsqueda cancelada u obsoleta")
                    return@launch
                }
                val stillTrackId = (providerTrackFor(mediaController?.currentMediaItem)
                    ?: _providerTrack.value)?.id
                if (stillTrackId != requestTrackId) {
                    Log.i(
                        "LioraTraduce",
                        "startVideoLookup: la pista cambió durante la búsqueda " +
                                "($requestTrackId -> $stillTrackId)",
                    )
                    return@launch
                }
                val candidateId = lookup.candidateId
                if (candidateId != null) {
                    if (VideoPlaybackIntent.isSuppressed(candidateId)) {
                        Log.i(
                            "LioraTraduce",
                            "startVideoLookup: candidato $candidateId suprimido durante la búsqueda",
                        )
                        VideoPlaybackIntent.suppress(requestTrackId)
                        setVideoState(VideoModeState.AudioOnly, "sin videoclip real disponible")
                        _downloadMessage.value =
                            "Este tema no tiene vídeo disponible; se sigue en audio"
                        return@launch
                    }
                    handledVideoFailureCandidateId = null
                    activeVideoCandidateId = candidateId
                    videoFreshRetryCandidateId = null
                    videoFreshRetryCount = 0
                    _downloadMessage.value = null
                    Log.i(
                        "LioraTraduce",
                        "startVideoLookup resultado: '${lookup.label}' ($candidateId) " +
                                "para $requestTrackId",
                    )
                    setVideoState(VideoModeState.Loading, "videoclip encontrado; preparando")
                    if (!rebuildCurrentTimeline(videoCandidateId = candidateId)) {
                        Log.w(
                            "LioraTraduce",
                            "startVideoLookup: no se pudo reconstruir la pista con $candidateId",
                        )
                        activeVideoCandidateId = null
                        VideoPlaybackIntent.suppress(candidateId)
                        setVideoState(VideoModeState.AudioOnly, "no se pudo preparar el vídeo")
                        _downloadMessage.value =
                            "Este tema no tiene vídeo disponible; se sigue en audio"
                    }
                } else {
                    VideoPlaybackIntent.suppress(requestTrackId)
                    activeVideoCandidateId = null
                    setVideoState(VideoModeState.AudioOnly, "sin videoclip real")
                    _downloadMessage.value =
                        "Este tema no tiene vídeo disponible; se sigue en audio"
                }
            } finally {
                if (searchGeneration == videoSearchGeneration &&
                    videoLookupTrackId == requestTrackId
                ) {
                    videoLookupTrackId = null
                }
            }
        }
    }

    /** Descarta un candidato cuya pista visual es una portada fija (~1 fps). */
    private fun handleStaticVideoCandidate(candidateId: String, frameRate: Float) {
        if (handledVideoFailureCandidateId == candidateId) {
            Log.i("LioraTraduce", "handleStaticVideo: $candidateId ya gestionado")
            return
        }
        handledVideoFailureCandidateId = candidateId
        activeVideoCandidateId = null
        videoFreshRetryCandidateId = null
        videoFreshRetryCount = 0
        VideoPlaybackIntent.suppress(candidateId)
        runCatching {
            (appContext as? LioraApplication)?.videoStore?.delete(candidateId)
        }
        reinvalidateVideoCandidate(candidateId)
        Log.w(
            "LioraTraduce",
            "handleStaticVideo: $candidateId es portada estática (${frameRate}fps); se descarta",
        )
        if (!videoRequested) {
            setVideoState(VideoModeState.AudioOnly, "portada estática en modo audio")
            return
        }
        startVideoLookupForCurrentTrack(
            auto = true,
            reason = "carátula estática de $candidateId",
        )
    }

    fun createPlaylist(
        title: String,
        coverPath: String? = null,
        id: String = UUID.randomUUID().toString(),
        description: String = "",
        privacyStatus: String = "PRIVATE",
        onComplete: (LioraPlaylist?) -> Unit = {},
    ) {
        val clean = title.trim()
        if (clean.isBlank()) {
            onComplete(null); return
        }
        viewModelScope.launch {
            val session = extensions.accounts.session.value?.takeIf { it.isSignedIn }
            val remoteId = if (session != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.createRemotePlaylist(clean, description, privacyStatus)
                    }
                }.getOrElse { error ->
                    _downloadMessage.value =
                        "No se pudo crear en YouTube Music: ${error.message ?: "error de red"}"
                    onComplete(null)
                    return@launch
                }
            } else null
            val playlist = LioraPlaylist(
                id = id,
                title = clean,
                coverPath = coverPath,
                remotePlaylistId = remoteId,
                remoteAccountId = session?.accountId,
                privacyStatus = privacyStatus,
                description = description.trim(),
            )
            prefs.savePlaylist(playlist)
            reloadPlaylists()
            _downloadMessage.value = if (remoteId != null) {
                "Playlist creada en YouTube Music y Liora"
            } else {
                "Playlist creada solo en Liora (conecta YouTube Music para sincronizarla)"
            }
            onComplete(playlist)
        }
    }

    private suspend fun ensureRemotePlaylist(playlist: LioraPlaylist): LioraPlaylist {
        val session = extensions.accounts.session.value?.takeIf { it.isSignedIn }
            ?: return playlist
        var linked = playlist
        val remoteId = playlist.remotePlaylistId
        if (remoteId != null) {
            val owner = playlist.remoteAccountId
            if (owner != null && owner != session.accountId) {
                throw IllegalStateException("Esta playlist pertenece a otra cuenta de YouTube Music.")
            }
        } else {
            val createdId = withContext(Dispatchers.IO) {
                extensions.youtube.createRemotePlaylist(
                    playlist.title,
                    playlist.description,
                    playlist.privacyStatus,
                )
            }
            linked = playlist.copy(
                remotePlaylistId = createdId,
                remoteAccountId = session.accountId,
                updatedAt = System.currentTimeMillis(),
            )
            prefs.savePlaylist(linked)
            reloadPlaylists()
        }

        for (track in linked.tracks.filter { it.providerId == "ytmusic" && !it.remoteSynced }) {
            withContext(Dispatchers.IO) {
                extensions.youtube.addRemotePlaylistTrack(linked.remotePlaylistId!!, track.trackId)
            }
            linked = linked.copy(
                tracks = linked.tracks.map { existing ->
                    if (existing.key == track.key) existing.copy(remoteSynced = true) else existing
                },
                updatedAt = System.currentTimeMillis(),
            )
            prefs.savePlaylist(linked)
        }
        return linked
    }

    fun updatePlaylist(
        playlistId: String,
        title: String,
        coverPath: String?,
        description: String,
        privacyStatus: String,
    ) {
        viewModelScope.launch {
            val current = prefs.playlists().firstOrNull { it.id == playlistId } ?: return@launch
            val clean = title.trim().ifBlank { current.title }
            var linked = current
            val activeSession = extensions.accounts.session.value?.takeIf { it.isSignedIn }
            if (current.remotePlaylistId != null && activeSession == null) {
                _downloadMessage.value =
                    "Conecta la cuenta propietaria para sincronizar los cambios de esta playlist."
                return@launch
            }
            if (activeSession != null) {
                linked = runCatching { ensureRemotePlaylist(current) }.getOrElse { error ->
                    _downloadMessage.value = "No se pudo vincular la playlist: ${error.message}"
                    return@launch
                }
                val remoteId = linked.remotePlaylistId
                if (remoteId != null) {
                    val session = extensions.accounts.session.value
                    if (linked.remoteAccountId != null && linked.remoteAccountId != session?.accountId) {
                        _downloadMessage.value =
                            "Cambia a la cuenta propietaria para editar esta playlist."
                        return@launch
                    }
                    runCatching {
                        withContext(Dispatchers.IO) {
                            extensions.youtube.editRemotePlaylist(
                                remoteId,
                                clean,
                                description,
                                privacyStatus
                            )
                        }
                    }.onFailure { error ->
                        _downloadMessage.value =
                            "YouTube Music rechazó los cambios: ${error.message}"
                        return@launch
                    }
                }
            }
            val updated = linked.copy(
                title = clean,
                coverPath = coverPath,
                description = description.trim(),
                privacyStatus = privacyStatus,
                updatedAt = System.currentTimeMillis(),
            )
            prefs.savePlaylist(updated)
            if (current.coverPath != null && current.coverPath != coverPath) {
                PlaylistCoverStore.delete(current.coverPath)
            }
            reloadPlaylists()
            _downloadMessage.value = if (updated.remotePlaylistId != null) {
                "Playlist actualizada en YouTube Music y Liora"
            } else "Playlist actualizada en Liora"
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            val current = prefs.playlists()
                .firstOrNull { it.id == playlistId || it.remotePlaylistId == playlistId }
            val remoteId = current?.remotePlaylistId
                ?: playlistId.takeIf { it.startsWith("VL") || it.startsWith("PL") }
            val session = extensions.accounts.session.value
            if (remoteId != null) {
                if (session?.isSignedIn != true ||
                    (current?.remoteAccountId != null && current.remoteAccountId != session.accountId)
                ) {
                    _downloadMessage.value =
                        "Conecta la cuenta propietaria para eliminar esta playlist de YouTube Music."
                    return@launch
                }
                val success = runCatching {
                    withContext(Dispatchers.IO) { extensions.youtube.deleteRemotePlaylist(remoteId) }
                }.onFailure { error ->
                    _downloadMessage.value =
                        "No se pudo eliminar en YouTube Music: ${error.message}"
                }.isSuccess

                if (!success) return@launch
                runCatching {
                    providerCollectionDiskCache.invalidate(
                        ProviderCollection(id = remoteId, title = "", providerId = "ytmusic")
                    )
                }
            }
            if (current != null) {
                prefs.deletePlaylist(current.id)
                PlaylistCoverStore.delete(current.coverPath)
            }
            reloadPlaylists()
            closeProviderCollection()
            _downloadMessage.value =
                if (remoteId != null) "Playlist eliminada de YouTube Music" else "Playlist eliminada"
        }
    }

    /**
     * Elimina una playlist remota (por ejemplo una de YouTube Music que quedó
     * en la biblioteca después de borrarla). Si el borrado remoto falla porque
     * ya no existe, igualmente se limpian las cachés y los espejos locales para
     * que no vuelva a aparecer.
     */
    fun deleteProviderCollection(collection: ProviderCollection) {
        viewModelScope.launch {
            if (!collection.providerId.equals("ytmusic", ignoreCase = true)) {
                _downloadMessage.value = "Esta playlist no se puede eliminar desde Liora."
                return@launch
            }
            val targetId = collection.id.removePrefix("VL")
            val session = extensions.accounts.session.value?.takeIf { it.isSignedIn }
            var remoteDeleted = false
            var remoteError: String? = null
            if (session != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.deleteRemotePlaylist(collection.id)
                    }
                }.onSuccess {
                    remoteDeleted = true
                }.onFailure { error ->
                    remoteError = error.message
                }
            }

            // Purga local: caché de pistas, espejo de playlist y biblioteca en memoria.
            runCatching {
                providerCollectionDiskCache.invalidate(collection)
                providerCollectionDiskCache.invalidate(
                    collection.copy(id = "VL$targetId"),
                )
                providerCollectionDiskCache.invalidate(
                    collection.copy(id = targetId),
                )
            }
            prefs.playlists()
                .filter { playlist ->
                    playlist.remotePlaylistId?.removePrefix("VL") == targetId
                }
                .forEach { linked ->
                    prefs.deletePlaylist(linked.id)
                    PlaylistCoverStore.delete(linked.coverPath)
                }
            _youtubeMusicLibrary.update { state ->
                state.copy(
                    playlists = state.playlists.filterNot {
                        it.id.removePrefix("VL") == targetId
                    },
                )
            }
            reloadPlaylists()
            closeProviderCollection()
            _downloadMessage.value = when {
                remoteDeleted -> {
                    refreshYoutubeMusicLibrary()
                    "Playlist eliminada de YouTube Music"
                }

                session == null ->
                    "Quitada de Liora. Conecta YouTube Music para eliminarla también allí."

                else -> {
                    refreshYoutubeMusicLibrary()
                    "Playlist quitada de Liora" +
                            (remoteError?.let { " (YouTube: $it)" } ?: "")
                }
            }
        }
    }

    fun addTrackToPlaylists(playlistIds: Set<String>, track: PlaylistTrack) {
        if (playlistIds.isEmpty()) return
        viewModelScope.launch {
            var added = 0
            var localOnly = 0
            var alreadyPresent = 0
            for (playlist in prefs.playlists().filter { it.id in playlistIds }) {
                if (playlist.contains(track)) {
                    alreadyPresent++; continue
                }
                var updatedPlaylist = playlist
                val activeSession = extensions.accounts.session.value?.takeIf { it.isSignedIn }
                if (playlist.remotePlaylistId != null && activeSession == null && track.providerId == "ytmusic") {
                    _downloadMessage.value =
                        "Conecta la cuenta propietaria para añadir canciones a esta playlist sincronizada."
                    continue
                }
                var storedTrack = track
                if (activeSession != null && track.providerId == "ytmusic") {
                    updatedPlaylist = try {
                        ensureRemotePlaylist(playlist)
                    } catch (error: Exception) {
                        _downloadMessage.value =
                            "No se pudo sincronizar ${playlist.title}: ${error.message}"
                        continue
                    }
                    val remoteId = updatedPlaylist.remotePlaylistId
                    if (remoteId != null) {
                        try {
                            withContext(Dispatchers.IO) {
                                extensions.youtube.addRemotePlaylistTrack(remoteId, track.trackId)
                            }
                            storedTrack = track.copy(remoteSynced = true)
                        } catch (error: Exception) {
                            _downloadMessage.value =
                                "YouTube Music no pudo añadir ${track.title}: ${error.message}"
                            continue
                        }
                    } else localOnly++
                } else localOnly++
                prefs.savePlaylist(
                    updatedPlaylist.copy(
                        tracks = updatedPlaylist.tracks + storedTrack,
                        updatedAt = System.currentTimeMillis(),
                    ),
                )
                added++
            }
            reloadPlaylists()
            _downloadMessage.value = when {
                added == 0 && alreadyPresent > 0 -> "Ya estaba en la playlist"
                added == 1 && localOnly == 0 -> "Añadido en Liora y YouTube Music"
                added > 0 && localOnly == 0 -> "Añadido a $added playlists en Liora y YouTube Music"
                added > 0 -> "Añadido a $added playlists de Liora; algunas pistas/listas son solo locales"
                else -> "No se pudo añadir la canción"
            }
        }
    }

    fun addProviderTrackToPlaylists(playlistIds: Set<String>, track: ProviderTrack) {
        addTrackToPlaylists(playlistIds, PlaylistTrack.from(track, localUriFor(track)))
    }

    fun addCurrentSongToPlaylists(playlistIds: Set<String>) {
        val track = currentPlaylistTrack() ?: return
        addTrackToPlaylists(playlistIds, track)
    }

    fun removePlaylistTrack(playlistId: String, trackKey: String) {
        viewModelScope.launch {
            val playlist = prefs.playlists().firstOrNull { it.id == playlistId } ?: return@launch
            val track = playlist.tracks.firstOrNull { it.key == trackKey } ?: return@launch
            val remoteId = playlist.remotePlaylistId
            val session = extensions.accounts.session.value
            if (remoteId != null && track.providerId == "ytmusic") {
                if (session?.isSignedIn != true ||
                    (playlist.remoteAccountId != null && playlist.remoteAccountId != session.accountId)
                ) {
                    _downloadMessage.value =
                        "Conecta la cuenta propietaria para modificar esta playlist remota."
                    return@launch
                }
                runCatching {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.removeRemotePlaylistTrack(
                            remoteId,
                            track.trackId,
                            track.remoteSetVideoId
                        )
                    }
                }.onFailure { error ->
                    _downloadMessage.value =
                        "YouTube Music no pudo quitar la canción: ${error.message}"
                    return@launch
                }
            }
            prefs.savePlaylist(
                playlist.copy(
                    tracks = playlist.tracks.filterNot { it.key == trackKey },
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            reloadPlaylists()
            _downloadMessage.value = if (remoteId != null && track.providerId == "ytmusic") {
                "Canción quitada de YouTube Music y Liora"
            } else "Canción quitada de Liora"
        }
    }

    private fun refreshYoutubeLikeState(track: ProviderTrack?) {
        if (track?.providerId != "ytmusic") {
            _currentYoutubeLiked.value = false
            return
        }
        val videoId = track.id
        viewModelScope.launch(Dispatchers.IO) {
            val liked = runCatching { isInLioraLikedPlaylist(videoId) }.getOrDefault(false)
            withContext(Dispatchers.Main.immediate) {
                if (_providerTrack.value?.providerId == "ytmusic" && _providerTrack.value?.id == videoId) {
                    _currentYoutubeLiked.value = liked
                }
            }
        }
    }

    private fun lioraLikedPlaylist(): LioraPlaylist? {
        val playlists = prefs.playlists()
        return playlists.firstOrNull { it.id == LIORA_LIKED_PLAYLIST_ID }
            ?: playlists.firstOrNull { playlist ->
                playlist.remotePlaylistId == null && playlist.title.trim().lowercase()
                    .replace(Regex("\\s+"), " ") in setOf(
                    "me gusta",
                    "me gusta de liora",
                    "liked songs"
                )
            }
    }

    private fun isInLioraLikedPlaylist(trackId: String): Boolean =
        lioraLikedPlaylist()?.tracks?.any { it.providerId == "ytmusic" && it.trackId == trackId } == true

    private fun updateLioraLikedPlaylist(track: ProviderTrack, liked: Boolean) {
        saveLikedEntry(PlaylistTrack.from(track, localUriFor(track)), liked)
    }

    private fun saveLikedEntry(entry: PlaylistTrack, liked: Boolean) {
        val current = lioraLikedPlaylist()
        if (liked) {
            val base = current ?: LioraPlaylist(
                id = LIORA_LIKED_PLAYLIST_ID,
                title = "Me gusta",
                description = "Tus canciones favoritas en Liora",
            )
            val updated = base.copy(
                id = LIORA_LIKED_PLAYLIST_ID,
                remotePlaylistId = null,
                remoteAccountId = null,
                tracks = listOf(entry) + base.tracks.filterNot { it.key == entry.key },
                updatedAt = System.currentTimeMillis(),
            )
            if (current != null && current.id != LIORA_LIKED_PLAYLIST_ID) {
                prefs.deletePlaylist(current.id)
            }
            prefs.savePlaylist(updated)
        } else if (current != null) {
            val remaining = current.tracks.filterNot { it.key == entry.key }
            prefs.savePlaylist(
                current.copy(
                    id = LIORA_LIKED_PLAYLIST_ID,
                    remotePlaylistId = null,
                    remoteAccountId = null,
                    tracks = remaining,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            if (current.id != LIORA_LIKED_PLAYLIST_ID) prefs.deletePlaylist(current.id)
        }
        reloadPlaylists()
    }

    private fun youtubeLikedCollection(): ProviderCollection = ProviderCollection(
        id = "VLLM",
        title = "Me gusta",
        subtitle = "Canciones que te gustan",
        kind = ProviderCollectionKind.PLAYLIST,
        providerId = "ytmusic",
    )

    private fun mergeLioraLikedMirror(
        collection: ProviderCollection,
        remoteTracks: List<ProviderTrack>,
    ): List<ProviderTrack> {
        val isLikedPlaylist = collection.providerId == "ytmusic" &&
                collection.kind == ProviderCollectionKind.PLAYLIST &&
                collection.id.removePrefix("VL") == "LM"
        if (!isLikedPlaylist) return remoteTracks
        val mirrorTracks = lioraLikedPlaylist()?.tracks.orEmpty().mapNotNull { saved ->
            saved.asProviderTrack()?.takeIf { it.providerId == "ytmusic" && it.id.isNotBlank() }
        }
        if (mirrorTracks.isEmpty()) return remoteTracks
        val seen = remoteTracks.mapTo(mutableSetOf()) { "${it.providerId}:${it.id}" }
        return remoteTracks + mirrorTracks.filter { seen.add("${it.providerId}:${it.id}") }
    }

    fun likeCurrentYoutubeTrack() {
        val track = _providerTrack.value?.takeIf { it.providerId == "ytmusic" } ?: return
        if (_youtubeLikeBusy.value) return
        val shouldLike = !(_currentYoutubeLiked.value || isInLioraLikedPlaylist(track.id))
        viewModelScope.launch {
            _youtubeLikeBusy.value = true
            try {
                withContext(Dispatchers.IO) {
                    extensions.youtube.setRemoteLiked(track.id, shouldLike)
                    providerCollectionDiskCache.invalidate(youtubeLikedCollection())
                }
                updateLioraLikedPlaylist(track, shouldLike)
                if (_providerTrack.value?.id == track.id) _currentYoutubeLiked.value = shouldLike

                val openedPage = _providerCollection.value
                val opened = openedPage?.collection
                if (opened != null && opened.providerId == "ytmusic" &&
                    opened.kind == ProviderCollectionKind.PLAYLIST && opened.id.removePrefix("VL") == "LM"
                ) {
                    openProviderCollection(opened, openedPage.origin)
                }
                _downloadMessage.value = if (shouldLike) {
                    "Añadida a Me gusta en YouTube Music y Liora"
                } else {
                    "Quitada de Me gusta en YouTube Music y Liora"
                }
            } catch (error: Exception) {
                _downloadMessage.value =
                    "No se pudo actualizar Me gusta: ${error.message ?: "error desconocido"}"
            } finally {
                _youtubeLikeBusy.value = false
            }
        }
    }

    fun toggleProviderTrackLiked(track: ProviderTrack, currentlyLiked: Boolean) {
        if (_youtubeLikeBusy.value) return
        val shouldLike = !currentlyLiked
        viewModelScope.launch {
            _youtubeLikeBusy.value = true
            try {
                if (track.providerId == "ytmusic") {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.setRemoteLiked(track.id, shouldLike)
                        providerCollectionDiskCache.invalidate(youtubeLikedCollection())
                    }
                }
                updateLioraLikedPlaylist(track, shouldLike)
                if (_providerTrack.value?.id == track.id &&
                    _providerTrack.value?.providerId == track.providerId &&
                    track.providerId == "ytmusic"
                ) {
                    _currentYoutubeLiked.value = shouldLike
                }
                val openedPage = _providerCollection.value
                val opened = openedPage?.collection
                if (track.providerId == "ytmusic" && opened != null &&
                    opened.providerId == "ytmusic" &&
                    opened.kind == ProviderCollectionKind.PLAYLIST &&
                    opened.id.removePrefix("VL") == "LM"
                ) {
                    openProviderCollection(opened, openedPage.origin)
                }
                _downloadMessage.value = when {
                    shouldLike && track.providerId == "ytmusic" -> "Añadida a Me gusta en YouTube Music y Liora"
                    !shouldLike && track.providerId == "ytmusic" -> "Quitada de Me gusta en YouTube Music y Liora"
                    shouldLike -> "Añadida a Me gusta"
                    else -> "Quitada de Me gusta"
                }
            } catch (error: Exception) {
                _downloadMessage.value =
                    "No se pudo actualizar Me gusta: ${error.message ?: "error desconocido"}"
            } finally {
                _youtubeLikeBusy.value = false
            }
        }
    }

    /** Indica si una canción de la cola ya está en "Me gusta". */
    fun isSongLiked(song: Song): Boolean {
        val likedKeys = lioraLikedPlaylist()
            ?.tracks
            ?.mapTo(mutableSetOf()) { it.key }
            ?: return false
        val provider = providerQueue.firstOrNull { it.asSong().id == song.id }
            ?: manualQueue.firstOrNull { it.song.id == song.id }?.track
        val key = provider?.let { "${it.providerId}:${it.id}" }
            ?: PlaylistTrack.from(song).key
        return key in likedKeys
    }

    /** Marca o desmarca como "Me gusta" una canción cualquiera de la cola. */
    fun toggleSongLiked(song: Song) {
        val liked = isSongLiked(song)
        val provider = providerQueue.firstOrNull { it.asSong().id == song.id }
            ?: manualQueue.firstOrNull { it.song.id == song.id }?.track
        if (provider != null) {
            toggleProviderTrackLiked(provider, liked)
        } else {
            saveLikedEntry(PlaylistTrack.from(song), !liked)
        }
    }

    /** Suma una pista de proveedor a "Me gusta" desde un gesto (siempre añade). */
    fun likeProviderTrack(track: ProviderTrack) {
        if (track.providerId.isBlank() || track.id.isBlank()) return
        if (_youtubeLikeBusy.value) return
        toggleProviderTrackLiked(track, currentlyLiked = false)
    }

    /** Suma una pista de proveedor concreta a "Me gusta" (siempre añade). */
    fun likePlaylistTrack(track: PlaylistTrack) {
        val provider = track.asProviderTrack()
        if (provider != null) {
            likeProviderTrack(provider)
        } else {
            saveLikedEntry(track, liked = true)
            _downloadMessage.value = "Añadida a Me gusta"
        }
    }

    /** Suma una canción local (o de proveedor de la cola) a "Me gusta". */
    fun likeSong(song: Song) {
        val provider = providerQueue.firstOrNull { it.asSong().id == song.id }
            ?: manualQueue.firstOrNull { it.song.id == song.id }?.track
        if (provider != null) {
            likeProviderTrack(provider)
        } else {
            saveLikedEntry(PlaylistTrack.from(song), liked = true)
            _downloadMessage.value = "Añadida a Me gusta"
        }
    }

    private fun startYoutubePlaybackTracking() {
        val track = _providerTrack.value?.takeIf { it.providerId == "ytmusic" } ?: return
        val session = extensions.accounts.session.value?.takeIf { it.isSignedIn } ?: return
        if (trackedYoutubeVideoId != track.id || trackedYoutubeSessionKey != session.cacheKey) {
            youtubePlaybackTrackingJob?.cancel()
            trackedYoutubeVideoId = track.id
            trackedYoutubeSessionKey = session.cacheKey
            trackedYoutubeCpn = extensions.youtube.newPlaybackCpn()
            trackedYoutubeLastReportedPositionMs =
                mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
            youtubePlaybackStartSent = false
        }
        val sessionKey = session.cacheKey
        val cpn =
            trackedYoutubeCpn ?: extensions.youtube.newPlaybackCpn().also { trackedYoutubeCpn = it }
        if (!youtubePlaybackStartSent) {
            youtubePlaybackStartSent = true
            viewModelScope.launch(Dispatchers.IO) {
                if (extensions.accounts.session.value?.cacheKey == sessionKey) {
                    runCatching { extensions.youtube.reportPlaybackStarted(track.id, cpn) }
                }
            }
        }
        if (youtubePlaybackTrackingJob?.isActive == true) return
        youtubePlaybackTrackingJob = viewModelScope.launch {
            val videoId = track.id
            while (
                isActive && _isPlaying.value &&
                _providerTrack.value?.id == videoId &&
                extensions.accounts.session.value?.cacheKey == sessionKey
            ) {
                delay(30_000L)
                if (
                    !isActive || !_isPlaying.value || _providerTrack.value?.id != videoId ||
                    extensions.accounts.session.value?.cacheKey == sessionKey
                ) break
                val controller = mediaController ?: break
                val position = controller.currentPosition.coerceAtLeast(0L)
                val duration = controller.duration.takeIf { it > 0L } ?: track.durationMs
                val startPosition = trackedYoutubeLastReportedPositionMs.coerceAtMost(position)
                if (position > startPosition) {
                    withContext(Dispatchers.IO) {
                        if (extensions.accounts.session.value?.cacheKey == sessionKey) {
                            runCatching {
                                extensions.youtube.reportPlaybackWatchtime(
                                    videoId, startPosition, position, duration, cpn,
                                )
                            }
                        }
                    }
                    trackedYoutubeLastReportedPositionMs = position
                }
            }
        }
    }

    private fun finishYoutubePlaybackTracking() {
        youtubePlaybackTrackingJob?.cancel()
        youtubePlaybackTrackingJob = null
        val videoId = trackedYoutubeVideoId ?: return
        val sessionKey = trackedYoutubeSessionKey ?: return
        val cpn = trackedYoutubeCpn ?: return
        val track = _providerTrack.value?.takeIf { it.providerId == "ytmusic" && it.id == videoId }
            ?: return
        val controller = mediaController ?: return
        val position = controller.currentPosition.coerceAtLeast(0L)
        val duration = controller.duration.takeIf { it > 0L } ?: track.durationMs
        val startPosition = trackedYoutubeLastReportedPositionMs.coerceAtMost(position)
        if (position < 8_000L || position <= startPosition || extensions.accounts.session.value?.cacheKey != sessionKey) return
        viewModelScope.launch(Dispatchers.IO) {
            if (extensions.accounts.session.value?.cacheKey == sessionKey) {
                runCatching {
                    extensions.youtube.reportPlaybackWatchtime(
                        videoId, startPosition, position, duration, cpn, final = true,
                    )
                }
            }
        }
    }

    fun reloadPlaylists() {
        _playlists.value = prefs.playlists().sortedByDescending { it.updatedAt }
    }

    /** Carga las playlists de la cuenta de Spotify conectada. */
    fun loadSpotifyPlaylists(force: Boolean = false) {
        val current = _spotifyPlaylists.value
        Log.d(
            "LioraSpotify",
            "VM.loadSpotifyPlaylists(force=$force, cookieLen=${prefs.spotifySessionCookie.length})"
        )
        if (!force && (current.loading || current.loaded)) return
        spotifyPlaylistsJob?.cancel()
        spotifyPlaylistsJob = viewModelScope.launch {
            _spotifyPlaylists.update {
                it.copy(loading = true, error = null, importMessage = null)
            }
            val outcome = extensions.spotifyPlaylists.playlists()
            outcome.onSuccess { list ->
                Log.d(
                    "LioraSpotify",
                    "VM.playlists OK: ${list.size} listas -> ${list.map { it.title }}"
                )
            }.onFailure { err ->
                Log.e("LioraSpotify", "VM.playlists ERROR: ${err.message}", err)
            }
            _spotifyPlaylists.update { state ->
                // ... tu código actual sin cambios ...
                outcome.fold(
                    onSuccess = { playlists ->
                        state.copy(
                            loading = false,
                            loaded = true,
                            playlists = playlists,
                            error = null
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            loading = false,
                            loaded = true,
                            error = error.message
                                ?: "No se pudieron leer tus playlists de Spotify.",
                        )
                    },
                )
            }
        }
    }

    /**
     * Importa una playlist de Spotify a Liora.
     *
     * Cada pista se busca primero en el teléfono y, si no está, en los
     * proveedores (YouTube Music). La playlist guardada solo contiene pistas
     * que se pueden reproducir, para que no aparezca llena de entradas muertas.
     */
    fun importSpotifyPlaylist(idOrLink: String) {
        if (_spotifyPlaylists.value.importing) return
        viewModelScope.launch {
            _spotifyPlaylists.update {
                it.copy(
                    importing = true,
                    imported = 0,
                    total = 0,
                    importMessage = null,
                    importedPlaylistId = null,
                )
            }

            val cacheKey = spotifyCacheKey(idOrLink)
            val cachedPage = spotifyPlaylistMemoryCache[cacheKey] ?: withContext(Dispatchers.IO) {
                readSpotifyDiskCache(cacheKey)
            }?.also { spotifyPlaylistMemoryCache[cacheKey] = it }

            val detail = if (cachedPage == null) {
                extensions.spotifyPlaylists.playlist(idOrLink).getOrElse { error ->
                    _spotifyPlaylists.update {
                        it.copy(
                            importing = false,
                            importMessage = error.message
                                ?: "No se pudo leer la playlist de Spotify.",
                        )
                    }
                    return@launch
                }
            } else {
                null
            }

            val playlistTitle = (cachedPage?.collection?.title ?: detail?.title)
                ?.ifBlank { "Playlist de Spotify" } ?: "Playlist de Spotify"
            val playlistDescription = (cachedPage?.collection?.subtitle ?: detail?.description)
                ?.ifBlank { "Importada de Spotify" } ?: "Importada de Spotify"
            val coverUrl = cachedPage?.collection?.artworkUrl ?: detail?.artworkUrl

            val tracks: List<PlaylistTrack>
            val total: Int

            if (cachedPage != null) {
                // Si ya estaba en caché, la importación es instantánea sin volver a buscar
                total = cachedPage.tracks.size
                _spotifyPlaylists.update { it.copy(total = total, imported = total) }
                tracks = cachedPage.tracks.map { track ->
                    PlaylistTrack.from(track, localUriFor(track))
                }
            } else {
                val spotifyTracks = detail!!.tracks
                total = spotifyTracks.size
                _spotifyPlaylists.update { it.copy(total = total) }

                val localSongs = (_uiState.value as? UiState.Success)?.songs.orEmpty()
                val completed = java.util.concurrent.atomic.AtomicInteger(0)
                val semaphore = kotlinx.coroutines.sync.Semaphore(6)

                val resolved = coroutineScope {
                    spotifyTracks.map { spotifyTrack ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val local =
                                    localSongs.firstOrNull { localSongMatches(it, spotifyTrack) }
                                val imported = if (local != null) {
                                    PlaylistTrack.from(local)
                                } else {
                                    val candidates = runCatching {
                                        extensions.providers.searchTracks(
                                            "${spotifyTrack.title} ${spotifyTrack.artist}".trim(),
                                            8,
                                        )
                                    }.getOrDefault(emptyList())
                                    extensions.providers.bestMatch(
                                        title = spotifyTrack.title,
                                        artist = spotifyTrack.artist,
                                        durationMs = spotifyTrack.durationMs,
                                        candidates = candidates,
                                    )?.let { match ->
                                        val art = match.artworkUrl?.takeIf(String::isNotBlank)
                                            ?: spotifyTrack.artworkUrl?.takeIf(String::isNotBlank)
                                        val withArt = match.copy(artworkUrl = art)
                                        PlaylistTrack.from(withArt, localUriFor(withArt))
                                    }
                                }
                                val done = completed.incrementAndGet()
                                _spotifyPlaylists.update { it.copy(imported = done) }
                                imported
                            }
                        }
                    }.awaitAll()
                }

                val used = HashSet<String>()
                tracks = resolved.filterNotNull().filter { used.add(it.key) }
            }

            val isLikedPlaylist = idOrLink.trim().equals("liked", ignoreCase = true) ||
                    playlistTitle.equals("Liked Songs", ignoreCase = true) ||
                    playlistTitle.equals("Tus me gusta", ignoreCase = true)

            val savedCoverPath = withContext(Dispatchers.IO) {
                val dir = File(appContext.filesDir, "playlist_covers").apply { mkdirs() }
                val file = File(dir, "spotify_${UUID.randomUUID()}.jpg")

                if (!coverUrl.isNullOrBlank()) {
                    runCatching {
                        val bitmap = com.liora.android.ui.components.SmartArtworkLoader.load(
                            appContext,
                            coverUrl,
                            1024
                        )
                            ?: return@runCatching null
                        file.outputStream().use { out ->
                            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        file.absolutePath
                    }.getOrNull()
                } else if (isLikedPlaylist) {
                    runCatching {
                        val size = 1024
                        val bmp = android.graphics.Bitmap.createBitmap(
                            size,
                            size,
                            android.graphics.Bitmap.Config.ARGB_8888,
                        )
                        val canvas = android.graphics.Canvas(bmp)
                        val bgPaint =
                            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                shader = android.graphics.LinearGradient(
                                    0f, 0f, size.toFloat(), size.toFloat(),
                                    intArrayOf(
                                        android.graphics.Color.parseColor("#450AF5"),
                                        android.graphics.Color.parseColor("#8E8EE5"),
                                        android.graphics.Color.parseColor("#C4EFD9"),
                                    ),
                                    floatArrayOf(0f, 0.50f, 1f),
                                    android.graphics.Shader.TileMode.CLAMP,
                                )
                            }
                        canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), bgPaint)

                        val heartPaint =
                            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.WHITE
                                style = android.graphics.Paint.Style.FILL
                            }
                        // Corazón centrado (aprox. 36% del lienzo) con proporciones estándar
                        val cx = size * 0.5f
                        val top = size * 0.36f
                        val w = size * 0.19f
                        val h = size * 0.31f

                        val path = android.graphics.Path().apply {
                            moveTo(cx, top + h * 0.24f)
                            cubicTo(
                                cx - w * 0.35f, top - h * 0.12f,
                                cx - w * 1.15f, top + h * 0.05f,
                                cx - w * 0.95f, top + h * 0.52f,
                            )
                            cubicTo(
                                cx - w * 0.78f, top + h * 0.82f,
                                cx - w * 0.22f, top + h * 0.96f,
                                cx, top + h * 1.12f,
                            )
                            cubicTo(
                                cx + w * 0.22f, top + h * 0.96f,
                                cx + w * 0.78f, top + h * 0.82f,
                                cx + w * 0.95f, top + h * 0.52f,
                            )
                            cubicTo(
                                cx + w * 1.15f, top + h * 0.05f,
                                cx + w * 0.35f, top - h * 0.12f,
                                cx, top + h * 0.24f,
                            )
                            close()
                        }
                        canvas.drawPath(path, heartPaint)

                        file.outputStream().use { out ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                        }
                        bmp.recycle()
                        file.absolutePath
                    }.getOrNull()
                } else {
                    null
                }
            }
            val playlistId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val importedPlaylist = LioraPlaylist(
                id = playlistId,
                title = playlistTitle,
                description = playlistDescription,
                coverPath = savedCoverPath,
                tracks = tracks,
                createdAt = now,
                updatedAt = now,
            )
            prefs.savePlaylist(importedPlaylist)
            reloadPlaylists()

            _spotifyPlaylists.update {
                it.copy(
                    importing = false,
                    imported = tracks.size,
                    total = total.coerceAtLeast(tracks.size),
                    importMessage = if (tracks.isEmpty()) {
                        "No se encontraron canciones reproducibles en «$playlistTitle»."
                    } else {
                        "Se importaron ${tracks.size} canciones a «$playlistTitle»."
                    },
                    importedPlaylistId = importedPlaylist.id,
                )
            }
        }
    }


    @kotlinx.serialization.Serializable
    private data class CachedSpotifyPlaylist(
        val id: String,
        val title: String,
        val subtitle: String,
        val artworkUrl: String?,
        val savedAt: Long,
        val tracks: List<CachedProviderTrack>,
    )

    @kotlinx.serialization.Serializable
    private data class CachedProviderTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val artworkUrl: String?,
        val providerId: String,
    )

    private val spotifyPlaylistMemoryCache =
        java.util.concurrent.ConcurrentHashMap<String, ProviderCollectionPage>()
    private val spotifyCacheJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private fun spotifyCacheKey(idOrLink: String): String =
        if (idOrLink.trim().equals("liked", ignoreCase = true)) {
            "liked"
        } else {
            com.liora.android.data.spotify.SpotifyPlaylistRepository.parsePlaylistId(idOrLink)
                ?: idOrLink.trim().hashCode().toString()
        }

    private fun spotifyCacheFile(cacheKey: String): java.io.File {
        val dir = java.io.File(appContext.cacheDir, "spotify_playlists")
        if (!dir.exists()) dir.mkdirs()
        return java.io.File(dir, "$cacheKey.json")
    }

    private fun readSpotifyDiskCache(cacheKey: String): ProviderCollectionPage? = runCatching {
        val file = spotifyCacheFile(cacheKey)
        if (!file.exists()) return null
        val cached = spotifyCacheJson.decodeFromString<CachedSpotifyPlaylist>(file.readText())
        if (cached.tracks.isEmpty()) return null
        ProviderCollectionPage(
            collection = ProviderCollection(
                id = cached.id,
                title = cached.title,
                subtitle = cached.subtitle,
                artworkUrl = cached.artworkUrl,
                kind = ProviderCollectionKind.PLAYLIST,
                providerId = "spotify",
            ),
            tracks = cached.tracks.map {
                ProviderTrack(
                    id = it.id,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    durationMs = it.durationMs,
                    artworkUrl = it.artworkUrl,
                    providerId = it.providerId,
                )
            },
            loading = false,
            origin = ProviderOrigin.LIBRARY,
        )
    }.getOrNull()

    private fun writeSpotifyDiskCache(cacheKey: String, page: ProviderCollectionPage) {
        if (page.tracks.isEmpty()) return
        runCatching {
            val payload = CachedSpotifyPlaylist(
                id = page.collection.id,
                title = page.collection.title,
                subtitle = page.collection.subtitle,
                artworkUrl = page.collection.artworkUrl,
                savedAt = System.currentTimeMillis(),
                tracks = page.tracks.map {
                    CachedProviderTrack(
                        id = it.id,
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        durationMs = it.durationMs,
                        artworkUrl = it.artworkUrl,
                        providerId = it.providerId,
                    )
                },
            )
            spotifyCacheFile(cacheKey).writeText(spotifyCacheJson.encodeToString(payload))
        }
    }

    fun openSpotifyPlaylist(
        idOrLink: String,
        summary: SpotifyPlaylistSummary? = null,
        forceRefresh: Boolean = false,
    ) {
        closeHomeBrowse()
        providerCollectionJob?.cancel()
        val cacheKey = spotifyCacheKey(idOrLink)

        if (!forceRefresh) {
            val cached =
                spotifyPlaylistMemoryCache[cacheKey] ?: readSpotifyDiskCache(cacheKey)?.also {
                    spotifyPlaylistMemoryCache[cacheKey] = it
                }
            if (cached != null) {
                _playbackContextTitle.value = cached.collection.title
                _providerCollection.value = cached.copy(origin = ProviderOrigin.LIBRARY)
                return
            }
        }

        val initialCollection = ProviderCollection(
            id = summary?.id ?: idOrLink,
            title = summary?.title?.ifBlank { "Playlist de Spotify" } ?: "Playlist de Spotify",
            subtitle = summary?.owner?.takeIf { it.isNotBlank() }?.let { "De $it" } ?: "Spotify",
            artworkUrl = summary?.artworkUrl,
            kind = ProviderCollectionKind.PLAYLIST,
            providerId = "spotify",
        )
        _playbackContextTitle.value = initialCollection.title
        _providerCollection.value = ProviderCollectionPage(
            collection = initialCollection,
            loading = true,
            origin = ProviderOrigin.LIBRARY,
        )

        providerCollectionJob = viewModelScope.launch {
            val detail = extensions.spotifyPlaylists.playlist(idOrLink).getOrElse { error ->
                if (isActive) {
                    _providerCollection.value = ProviderCollectionPage(
                        collection = initialCollection,
                        loading = false,
                        origin = ProviderOrigin.LIBRARY,
                        error = error.message ?: "No se pudo abrir la playlist de Spotify",
                    )
                }
                return@launch
            }
            if (!isActive) return@launch

            val resolvedCollection = initialCollection.copy(
                id = detail.id,
                title = detail.title.ifBlank { initialCollection.title },
                subtitle = detail.description.ifBlank { initialCollection.subtitle },
                artworkUrl = detail.artworkUrl ?: initialCollection.artworkUrl,
            )
            _playbackContextTitle.value = resolvedCollection.title
            _providerCollection.value = ProviderCollectionPage(
                collection = resolvedCollection,
                tracks = emptyList(),
                loading = detail.tracks.isNotEmpty(),
                origin = ProviderOrigin.LIBRARY,
            )

            val localSongs = (_uiState.value as? UiState.Success)?.songs.orEmpty()
            val resolvedTracks =
                java.util.Collections.synchronizedList(mutableListOf<ProviderTrack>())
            val seen = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
            val semaphore = kotlinx.coroutines.sync.Semaphore(6)

            coroutineScope {
                detail.tracks.map { spotifyTrack ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!isActive) return@withPermit
                            val local =
                                localSongs.firstOrNull { localSongMatches(it, spotifyTrack) }
                            val candidate = if (local != null) {
                                ProviderTrack(
                                    id = local.id.toString(),
                                    title = local.title,
                                    artist = local.artist,
                                    album = local.album,
                                    durationMs = local.duration,
                                    artworkUrl = local.albumArtUri?.toString()
                                        ?: spotifyTrack.artworkUrl,
                                    providerId = "local",
                                )
                            } else {
                                val matches = runCatching {
                                    extensions.providers.searchTracks(
                                        "${spotifyTrack.title} ${spotifyTrack.artist}".trim(),
                                        5,
                                    )
                                }.getOrDefault(emptyList())
                                extensions.providers.bestMatch(
                                    title = spotifyTrack.title,
                                    artist = spotifyTrack.artist,
                                    durationMs = spotifyTrack.durationMs,
                                    candidates = matches,
                                )?.let { match ->
                                    if (match.artworkUrl.isNullOrBlank() && !spotifyTrack.artworkUrl.isNullOrBlank()) {
                                        match.copy(artworkUrl = spotifyTrack.artworkUrl)
                                    } else {
                                        match
                                    }
                                }
                            }

                            if (candidate != null && seen.add("${candidate.providerId}:${candidate.id}")) {
                                resolvedTracks += candidate
                                if (resolvedTracks.size == 1 || resolvedTracks.size % 5 == 0) {
                                    _providerCollection.value = ProviderCollectionPage(
                                        collection = resolvedCollection,
                                        tracks = resolvedTracks.toList(),
                                        loading = false,
                                        origin = ProviderOrigin.LIBRARY,
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            if (isActive) {
                val finalPage = ProviderCollectionPage(
                    collection = resolvedCollection,
                    tracks = resolvedTracks.toList(),
                    loading = false,
                    origin = ProviderOrigin.LIBRARY,
                    error = if (resolvedTracks.isEmpty()) {
                        "No se encontraron canciones reproducibles en esta playlist"
                    } else {
                        null
                    },
                )
                _providerCollection.value = finalPage
                if (resolvedTracks.isNotEmpty()) {
                    spotifyPlaylistMemoryCache[cacheKey] = finalPage
                    withContext(Dispatchers.IO) {
                        writeSpotifyDiskCache(cacheKey, finalPage)
                    }
                }
            }
        }
    }

    private val appleMusicCollectionCache =
        java.util.concurrent.ConcurrentHashMap<String, ProviderCollectionPage>()

    private suspend fun fetchAppleMusicDetail(
        idOrLink: String,
        summary: AppleMusicPlaylistSummary? = null,
    ): Result<AppleMusicPlaylistDetail> {
        val clean = idOrLink.trim()
        return if (AppleMusicPlaylistRepository.isPlaylistLink(clean)) {
            extensions.appleMusicPlaylists.playlist(clean)
        } else {
            extensions.appleMusicPlaylists.accountPlaylist(clean, summary)
        }
    }

    private fun DownloadedCollection.toProviderCollectionPage(): ProviderCollectionPage =
        ProviderCollectionPage(
            collection = asProviderCollection(),
            tracks = tracks,
            loading = false,
            origin = ProviderOrigin.LIBRARY,
        )

    /**
     * Abre una playlist o un álbum público de Apple Music como colección de
     * Liora: primero se muestran sus datos y luego se resuelven las pistas
     * locales o en los proveedores, igual que con Spotify.
     */
    fun openAppleMusicPlaylist(
        link: String,
        summary: AppleMusicPlaylistSummary? = null,
        forceRefresh: Boolean = false,
    ) {
        closeHomeBrowse()
        providerCollectionJob?.cancel()
        val cacheKey = link.trim()

        val cachedPage = if (!forceRefresh) {
            appleMusicCollectionCache[cacheKey]
                ?: readAppleMusicDiskCache(cacheKey)
                ?: prefs.downloadedCollections()
                    .firstOrNull {
                        it.providerId.equals("appleMusic", ignoreCase = true) &&
                            (it.id == cacheKey || it.id.equals(summary?.id, ignoreCase = true))
                    }?.toProviderCollectionPage()
        } else null

        if (cachedPage != null) {
            appleMusicCollectionCache[cacheKey] = cachedPage
            _playbackContextTitle.value = cachedPage.collection.title
            _providerCollection.value = cachedPage.copy(origin = ProviderOrigin.LIBRARY)
            if (!_isOnline.value) return
        }

        val initialCollection = ProviderCollection(
            id = summary?.id ?: cacheKey,
            title = summary?.title ?: "Apple Music",
            subtitle = summary?.owner ?: "Apple Music",
            artworkUrl = summary?.artworkUrl,
            kind = ProviderCollectionKind.PLAYLIST,
            providerId = "appleMusic",
        )
        if (cachedPage == null) {
            _playbackContextTitle.value = initialCollection.title
            _providerCollection.value = ProviderCollectionPage(
                collection = initialCollection,
                loading = true,
                origin = ProviderOrigin.LIBRARY,
            )
        }

        providerCollectionJob = viewModelScope.launch {
            val fallbackCached = cachedPage ?: withContext(Dispatchers.IO) {
                readAppleMusicDiskCache(cacheKey)
            } ?: prefs.downloadedCollections()
                .firstOrNull {
                    it.providerId.equals("appleMusic", ignoreCase = true) &&
                        (it.id == cacheKey || it.id.equals(summary?.id, ignoreCase = true))
                }?.toProviderCollectionPage()

            val detailResult = fetchAppleMusicDetail(cacheKey, summary)
            val detail = detailResult.getOrElse { error ->
                if (isActive) {
                    if (fallbackCached != null && fallbackCached.tracks.isNotEmpty()) {
                        appleMusicCollectionCache[cacheKey] = fallbackCached
                        _playbackContextTitle.value = fallbackCached.collection.title
                        _providerCollection.value = fallbackCached.copy(origin = ProviderOrigin.LIBRARY)
                    } else {
                        _providerCollection.value = ProviderCollectionPage(
                            collection = initialCollection,
                            loading = false,
                            origin = ProviderOrigin.LIBRARY,
                            error = error.message ?: "No se pudo abrir la lista de Apple Music.",
                        )
                    }
                }
                return@launch
            }
            if (!isActive) return@launch

            Log.d(
                "AppleMusicVM",
                "open idOrLink=$cacheKey detailTracks=${detail.tracks.size} isLink=${
                    AppleMusicPlaylistRepository.isPlaylistLink(
                        cacheKey
                    )
                }",
            )

            val kind = if (detail.kind == "album") {
                ProviderCollectionKind.ALBUM
            } else {
                ProviderCollectionKind.PLAYLIST
            }
            val resolvedCollection = initialCollection.copy(
                id = initialCollection.id,
                title = detail.title.ifBlank { "Apple Music" },
                subtitle = when {
                    detail.owner.isNotBlank() -> "De ${detail.owner}"
                    detail.kind == "album" -> "Álbum · Apple Music"
                    else -> "Apple Music"
                },
                artworkUrl = detail.artworkUrl ?: initialCollection.artworkUrl,
                kind = kind,
            )
            _playbackContextTitle.value = resolvedCollection.title
            _providerCollection.value = ProviderCollectionPage(
                collection = resolvedCollection,
                tracks = emptyList(),
                loading = true,
                origin = ProviderOrigin.LIBRARY,
            )

            val localSongs = (_uiState.value as? UiState.Success)?.songs.orEmpty()
            val orderedSlots = arrayOfNulls<ProviderTrack>(detail.tracks.size)
            val seen = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
            val completed = java.util.concurrent.atomic.AtomicInteger(0)
            val semaphore = kotlinx.coroutines.sync.Semaphore(6)

            fun snapshotOrdered(): List<ProviderTrack> {
                val result = ArrayList<ProviderTrack>(detail.tracks.size)
                val used = HashSet<String>()
                for (track in orderedSlots) {
                    if (track != null && used.add("${track.providerId}:${track.id}")) {
                        result.add(track)
                    }
                }
                return result
            }

            coroutineScope {
                detail.tracks.mapIndexed { index, appleTrack ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            if (!isActive) return@withPermit
                            val local = localSongs.firstOrNull { localSongMatches(it, appleTrack) }
                            val candidate = if (local != null) {
                                ProviderTrack(
                                    id = local.id.toString(),
                                    title = local.title,
                                    artist = local.artist,
                                    album = local.album,
                                    durationMs = local.duration,
                                    artworkUrl = local.albumArtUri?.toString()
                                        ?: appleTrack.artworkUrl,
                                    providerId = "local",
                                )
                            } else {
                                val matches = runCatching {
                                    extensions.providers.searchTracks(
                                        "${appleTrack.title} ${appleTrack.artist}".trim(),
                                        5,
                                    )
                                }.getOrDefault(emptyList())
                                extensions.providers.bestMatch(
                                    title = appleTrack.title,
                                    artist = appleTrack.artist,
                                    durationMs = appleTrack.durationMs,
                                    candidates = matches,
                                )?.let { match ->
                                    if (match.artworkUrl.isNullOrBlank() && !appleTrack.artworkUrl.isNullOrBlank()) {
                                        match.copy(artworkUrl = appleTrack.artworkUrl)
                                    } else {
                                        match
                                    }
                                }
                            }

                            if (candidate != null && seen.add("${candidate.providerId}:${candidate.id}")) {
                                orderedSlots[index] = candidate
                                val done = completed.incrementAndGet()
                                if (done == 1 || done % 5 == 0) {
                                    _providerCollection.value = ProviderCollectionPage(
                                        collection = resolvedCollection,
                                        tracks = snapshotOrdered(),
                                        loading = false,
                                        origin = ProviderOrigin.LIBRARY,
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            val finalTracks = snapshotOrdered()
            val finalPage = ProviderCollectionPage(
                collection = resolvedCollection,
                tracks = finalTracks,
                loading = false,
                origin = ProviderOrigin.LIBRARY,
                error = if (finalTracks.isEmpty()) {
                    "No se encontraron canciones reproducibles en esta playlist"
                } else {
                    null
                },
            )
            _providerCollection.value = finalPage
            if (finalTracks.isNotEmpty()) {
                appleMusicCollectionCache[cacheKey] = finalPage
                withContext(Dispatchers.IO) {
                    writeAppleMusicDiskCache(cacheKey, finalPage)
                }
            }
        }
    }

    /**
     * Importa una playlist o un álbum público de Apple Music a Liora.
     *
     * Cada pista se busca primero en el teléfono y, si no está, en los
     * proveedores; la playlist guardada solo contiene pistas reproducibles.
     */
    fun importAppleMusicPlaylist(link: String) {
        if (_appleMusicPlaylists.value.importing) return
        appleMusicImportJob = viewModelScope.launch {
            _appleMusicPlaylists.update {
                it.copy(
                    importing = true,
                    imported = 0,
                    total = 0,
                    importMessage = null,
                    importedPlaylistId = null,
                    error = null,
                )
            }

            val cacheKey = link.trim()
            val cachedPage = appleMusicCollectionCache[cacheKey] ?: withContext(Dispatchers.IO) {
                readAppleMusicDiskCache(cacheKey)
            }?.also { appleMusicCollectionCache[cacheKey] = it }

            val detail = if (cachedPage == null) {
                fetchAppleMusicDetail(cacheKey).getOrElse { error ->
                    _appleMusicPlaylists.update {
                        it.copy(
                            importing = false,
                            importMessage = error.message
                                ?: "No se pudo leer la lista de Apple Music.",
                        )
                    }
                    return@launch
                }
            } else {
                null
            }

            val fallbackTitle = if (detail?.kind == "album") {
                "Álbum de Apple Music"
            } else {
                "Playlist de Apple Music"
            }
            val playlistTitle = (cachedPage?.collection?.title ?: detail?.title)
                ?.ifBlank { fallbackTitle } ?: fallbackTitle
            val playlistDescription = (cachedPage?.collection?.subtitle ?: detail?.description)
                ?.ifBlank { "Importada de Apple Music" } ?: "Importada de Apple Music"
            val coverUrl = cachedPage?.collection?.artworkUrl ?: detail?.artworkUrl

            val tracks: List<PlaylistTrack>
            val total: Int

            if (cachedPage != null) {
                total = cachedPage.tracks.size
                _appleMusicPlaylists.update { it.copy(total = total, imported = total) }
                tracks = cachedPage.tracks.map { track ->
                    PlaylistTrack.from(track, localUriFor(track))
                }
            } else {
                val appleTracks = detail!!.tracks
                total = appleTracks.size
                _appleMusicPlaylists.update { it.copy(total = total) }

                val localSongs = (_uiState.value as? UiState.Success)?.songs.orEmpty()
                val completed = java.util.concurrent.atomic.AtomicInteger(0)
                val semaphore = kotlinx.coroutines.sync.Semaphore(6)

                val resolved = coroutineScope {
                    appleTracks.map { appleTrack ->
                        async(Dispatchers.IO) {
                            semaphore.withPermit {
                                val local =
                                    localSongs.firstOrNull { localSongMatches(it, appleTrack) }
                                val imported = if (local != null) {
                                    PlaylistTrack.from(local)
                                } else {
                                    val candidates = runCatching {
                                        extensions.providers.searchTracks(
                                            "${appleTrack.title} ${appleTrack.artist}".trim(),
                                            8,
                                        )
                                    }.getOrDefault(emptyList())
                                    extensions.providers.bestMatch(
                                        title = appleTrack.title,
                                        artist = appleTrack.artist,
                                        durationMs = appleTrack.durationMs,
                                        candidates = candidates,
                                    )?.let { match ->
                                        val art = match.artworkUrl?.takeIf(String::isNotBlank)
                                            ?: appleTrack.artworkUrl?.takeIf(String::isNotBlank)
                                        val withArt = match.copy(artworkUrl = art)
                                        PlaylistTrack.from(withArt, localUriFor(withArt))
                                    }
                                }
                                val done = completed.incrementAndGet()
                                _appleMusicPlaylists.update { it.copy(imported = done) }
                                imported
                            }
                        }
                    }.awaitAll()
                }

                val used = HashSet<String>()
                tracks = resolved.filterNotNull().filter { used.add(it.key) }
            }

            if (tracks.isEmpty()) {
                _appleMusicPlaylists.update {
                    it.copy(
                        importing = false,
                        imported = 0,
                        importMessage = "No se encontraron canciones reproducibles en «$playlistTitle».",
                        importedPlaylistId = null,
                    )
                }
                return@launch
            }

            val savedCoverPath = withContext(Dispatchers.IO) {
                if (coverUrl.isNullOrBlank()) return@withContext null
                runCatching {
                    val dir = File(appContext.filesDir, "playlist_covers").apply { mkdirs() }
                    val file = File(dir, "apple_${UUID.randomUUID()}.jpg")
                    val bitmap = com.liora.android.ui.components.SmartArtworkLoader.load(
                        appContext,
                        coverUrl,
                        1024,
                    ) ?: return@runCatching null
                    file.outputStream().use { out ->
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out)
                    }
                    file.absolutePath
                }.getOrNull()
            }

            val playlistId = UUID.randomUUID().toString()
            val now = System.currentTimeMillis()
            val importedPlaylist = LioraPlaylist(
                id = playlistId,
                title = playlistTitle,
                description = playlistDescription,
                coverPath = savedCoverPath,
                tracks = tracks,
                createdAt = now,
                updatedAt = now,
            )
            prefs.savePlaylist(importedPlaylist)
            reloadPlaylists()

            _appleMusicPlaylists.update {
                it.copy(
                    importing = false,
                    imported = tracks.size,
                    total = total.coerceAtLeast(tracks.size),
                    importMessage = "Se importaron ${tracks.size} canciones a «$playlistTitle».",
                    importedPlaylistId = importedPlaylist.id,
                )
            }
        }
    }

    fun clearAppleMusicImportResult() {
        _appleMusicPlaylists.update {
            it.copy(importMessage = null, importedPlaylistId = null, error = null)
        }
    }

    val isAppleMusicConnected: Boolean
        get() = extensions.sessions.appleMusicSession() != null

    /** Carga las playlists de la cuenta de Apple Music conectada. */
    fun loadAppleMusicPlaylists(force: Boolean = false) {
        val current = _appleMusicPlaylists.value
        if (!current.connected) return
        if (!force && (current.loading || current.loaded)) return

        if (!current.loaded && current.playlists.isEmpty()) {
            val cached = readAppleMusicPlaylistsDiskCache()
            if (cached.isNotEmpty()) {
                _appleMusicPlaylists.update {
                    it.copy(playlists = cached, loaded = true)
                }
            }
        }

        appleMusicPlaylistsJob?.cancel()
        appleMusicPlaylistsJob = viewModelScope.launch {
            _appleMusicPlaylists.update {
                it.copy(loading = true, error = null)
            }
            extensions.appleMusicPlaylists.libraryPlaylists()
                .onSuccess { playlists ->
                    if (!isActive) return@onSuccess
                    if (playlists.isNotEmpty()) {
                        writeAppleMusicPlaylistsDiskCache(playlists)
                    }
                    _appleMusicPlaylists.update {
                        it.copy(
                            loading = false,
                            loaded = true,
                            playlists = if (playlists.isNotEmpty()) playlists else it.playlists,
                            error = null,
                        )
                    }
                }
                .onFailure { error ->
                    if (!isActive) return@onFailure
                    _appleMusicPlaylists.update {
                        it.copy(
                            loading = false,
                            loaded = true,
                            error = error.message
                                ?: "No se pudieron cargar tus playlists de Apple Music.",
                        )
                    }
                }
        }
    }

    /**
     * Valida los tokens capturados en el WebView de Apple y solo los guarda si
     * la API de cuenta los acepta. Nunca se registran los valores completos.
     */
    fun connectAppleMusic(developerToken: String, userToken: String) {
        val session = AppleMusicSession(
            developerToken = developerToken.trim(),
            userToken = userToken.trim(),
        )
        if (session.developerToken.length < 20 || session.userToken.length < 20) {
            _appleMusicPlaylists.update {
                it.copy(
                    connecting = false,
                    connectError = "No se pudieron leer los datos de la sesión de Apple Music.",
                )
            }
            return
        }
        if (_appleMusicPlaylists.value.connecting) return

        appleMusicConnectJob?.cancel()
        appleMusicConnectJob = viewModelScope.launch {
            _appleMusicPlaylists.update { it.copy(connecting = true, connectError = null) }
            Log.d(
                "LioraApple",
                "Conectando cuenta: dev=${session.developerToken.length} chars, user=${session.userToken.length} chars",
            )
            extensions.appleMusicPlaylists.validateSession(
                developerToken = session.developerToken,
                userToken = session.userToken,
            )
                .onSuccess {
                    if (!isActive) return@onSuccess
                    extensions.sessions.saveAppleMusicSession(session)
                    _appleMusicPlaylists.update {
                        it.copy(connected = true, connecting = false, connectError = null)
                    }
                    loadAppleMusicPlaylists(force = true)
                    Log.d("LioraApple", "Cuenta Apple Music conectada")
                }
                .onFailure { error ->
                    if (!isActive) return@onFailure
                    _appleMusicPlaylists.update {
                        it.copy(
                            connecting = false,
                            connectError = error.message
                                ?: "No se pudo conectar la cuenta de Apple Music.",
                        )
                    }
                    Log.w("LioraApple", "No se pudo conectar la cuenta: ${error.message}")
                }
        }
    }

    fun disconnectAppleMusic() {
        appleMusicConnectJob?.cancel()
        appleMusicConnectJob = null
        appleMusicPlaylistsJob?.cancel()
        appleMusicPlaylistsJob = null
        appleMusicAccountCacheFile.delete()
        extensions.sessions.clearAppleMusicSession()
        _appleMusicPlaylists.update {
            it.copy(connected = false, connecting = false, loaded = false, playlists = emptyList(), connectError = null)
        }
        Log.d("LioraApple", "Cuenta Apple Music desconectada")
    }

    fun clearAppleMusicConnectError() {
        _appleMusicPlaylists.update { it.copy(connectError = null) }
    }

    @kotlinx.serialization.Serializable
    private data class CachedAppleMusicPlaylist(
        val id: String,
        val title: String,
        val subtitle: String,
        val artworkUrl: String?,
        val savedAt: Long,
        val tracks: List<CachedAppleMusicTrack>,
    )

    @kotlinx.serialization.Serializable
    private data class CachedAppleMusicTrack(
        val id: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long,
        val artworkUrl: String?,
        val providerId: String,
    )

    private val appleMusicCacheJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    private fun appleMusicCacheFile(link: String): File {
        val dir = File(appContext.cacheDir, "apple_music_playlists")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "${link.trim().hashCode()}.json")
    }

    private fun readAppleMusicDiskCache(link: String): ProviderCollectionPage? = runCatching {
        val file = appleMusicCacheFile(link)
        if (!file.exists()) return null
        val cached = appleMusicCacheJson.decodeFromString<CachedAppleMusicPlaylist>(file.readText())
        if (cached.tracks.isEmpty()) return null
        ProviderCollectionPage(
            collection = ProviderCollection(
                id = cached.id,
                title = cached.title,
                subtitle = cached.subtitle,
                artworkUrl = cached.artworkUrl,
                kind = ProviderCollectionKind.PLAYLIST,
                providerId = "appleMusic",
            ),
            tracks = cached.tracks.map {
                ProviderTrack(
                    id = it.id,
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    durationMs = it.durationMs,
                    artworkUrl = it.artworkUrl,
                    providerId = it.providerId,
                )
            },
            loading = false,
            origin = ProviderOrigin.LIBRARY,
        )
    }.getOrNull()

    private fun writeAppleMusicDiskCache(link: String, page: ProviderCollectionPage) {
        if (page.tracks.isEmpty()) return
        runCatching {
            val payload = CachedAppleMusicPlaylist(
                id = page.collection.id,
                title = page.collection.title,
                subtitle = page.collection.subtitle,
                artworkUrl = page.collection.artworkUrl,
                savedAt = System.currentTimeMillis(),
                tracks = page.tracks.map {
                    CachedAppleMusicTrack(
                        id = it.id,
                        title = it.title,
                        artist = it.artist,
                        album = it.album,
                        durationMs = it.durationMs,
                        artworkUrl = it.artworkUrl,
                        providerId = it.providerId,
                    )
                },
            )
            appleMusicCacheFile(link).writeText(appleMusicCacheJson.encodeToString(payload))
        }
    }

    private val appleMusicAccountCacheFile: File
        get() = File(appContext.cacheDir, "apple_music_account_playlists.json")

    private fun readAppleMusicPlaylistsDiskCache(): List<AppleMusicPlaylistSummary> =
        runCatching {
            val file = appleMusicAccountCacheFile
            if (!file.exists()) return@runCatching emptyList()
            val array = org.json.JSONArray(file.readText())
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isBlank()) continue
                    add(
                        AppleMusicPlaylistSummary(
                            id = id,
                            title = obj.optString("title").ifBlank { "Playlist sin nombre" },
                            owner = obj.optString("owner"),
                            trackCount = obj.optInt("trackCount", 0),
                            artworkUrl = if (obj.isNull("artworkUrl")) {
                                null
                            } else {
                                obj.optString("artworkUrl").takeIf { it.isNotBlank() }
                            },
                            kind = obj.optString("kind").ifBlank { "playlist" },
                            canEdit = obj.optBoolean("canEdit", true),
                        ),
                    )
                }
            }
        }.getOrDefault(emptyList())

    private fun writeAppleMusicPlaylistsDiskCache(playlists: List<AppleMusicPlaylistSummary>) {
        runCatching {
            val array = org.json.JSONArray()
            playlists.forEach { playlist ->
                array.put(
                    org.json.JSONObject()
                        .put("id", playlist.id)
                        .put("title", playlist.title)
                        .put("owner", playlist.owner)
                        .put("trackCount", playlist.trackCount)
                        .put("artworkUrl", playlist.artworkUrl ?: org.json.JSONObject.NULL)
                        .put("kind", playlist.kind)
                        .put("canEdit", playlist.canEdit),
                )
            }
            appleMusicAccountCacheFile.writeText(array.toString())
        }
    }

    fun clearSpotifyImportResult() {
        _spotifyPlaylists.update {
            it.copy(importMessage = null, importedPlaylistId = null)
        }
    }
    val isSpotifyConnected: Boolean
        get() = prefs.spotifySessionCookie.isNotBlank()

    fun connectSpotify(cookie: String) {
        Log.d("LioraSpotify", "VM.connectSpotify(${cookie.length} chars)")
        prefs.spotifySessionCookie = cookie
        Log.d("LioraSpotify", "VM prefs guardada=${prefs.spotifySessionCookie.isNotBlank()}")
        refreshAnimatedArtwork()
        loadSpotifyPlaylists(force = true)
    }

    private fun localSongMatches(song: Song, spotify: SpotifyPlaylistTrack): Boolean =
        localSongMatches(song, spotify.title, spotify.artist, spotify.durationMs)

    private fun localSongMatches(song: Song, apple: AppleMusicPlaylistTrack): Boolean =
        localSongMatches(song, apple.title, apple.artist, apple.durationMs)

    private fun localSongMatches(song: Song, title: String, artist: String, durationMs: Long): Boolean {
        val spotifyTitle = normalizePlayerLookup(title)
        val songTitle = normalizePlayerLookup(song.title)
        if (spotifyTitle.isBlank() || songTitle.isBlank()) return false
        val sameTitle = spotifyTitle == songTitle ||
            spotifyTitle.contains(songTitle) ||
            songTitle.contains(spotifyTitle)
        if (!sameTitle) return false

        val spotifyArtist = normalizePlayerLookup(artist)
        val songArtist = normalizePlayerLookup(song.artist)
        val sameArtist = spotifyArtist.isBlank() ||
            songArtist.isBlank() ||
            spotifyArtist.contains(songArtist) ||
            songArtist.contains(spotifyArtist)
        if (!sameArtist) return false

        // La duración evita confundir una versión con otra cuando el nombre
        // coincide. Si falta en algún lado, no se descarta la coincidencia.
        if (durationMs > 0L && song.duration > 0L) {
            val difference = kotlin.math.abs(durationMs - song.duration)
            val longest = maxOf(durationMs, song.duration)
            if (difference.toDouble() / longest > 0.15) return false
        }
        return true
    }

    /**
     * Guarda de una vez todo lo que produce el editor de playlists: nombre,
     * descripción, portada, orden de las canciones y las que se quitaron.
     *
     * El orden y las canciones se guardan siempre en Liora. Si la lista está
     * vinculada a YouTube Music y la cuenta propietaria sigue conectada, se
     * intenta reflejar también allí; si no, el cambio queda solo en Liora en
     * vez de bloquear la edición.
     */
    fun applyPlaylistEdit(
        playlistId: String,
        title: String,
        coverPath: String?,
        description: String,
        privacyStatus: String,
        tracks: List<PlaylistTrack>,
    ) {
        viewModelScope.launch {
            val current = prefs.playlists().firstOrNull { it.id == playlistId } ?: return@launch
            val clean = title.trim().ifBlank { current.title }
            val cleanDescription = description.trim()
            val session = extensions.accounts.session.value?.takeIf { it.isSignedIn }
            val remoteId = current.remotePlaylistId
            val ownerMatches = current.remoteAccountId == null ||
                    current.remoteAccountId == session?.accountId
            val canSyncRemote = remoteId != null && session != null && ownerMatches

            val detailsChanged = clean != current.title ||
                    cleanDescription != current.description ||
                    privacyStatus != current.privacyStatus

            var remoteSynced = remoteId == null
            if (detailsChanged && canSyncRemote) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.editRemotePlaylist(
                            remoteId!!,
                            clean,
                            cleanDescription,
                            privacyStatus,
                        )
                    }
                }.onSuccess {
                    remoteSynced = true
                }.onFailure { error ->
                    _downloadMessage.value =
                        "YouTube Music rechazó los cambios: ${error.message}"
                }
            }

            val removedKeys = current.tracks.map { it.key }.toSet() -
                    tracks.map { it.key }.toSet()
            if (removedKeys.isNotEmpty() && canSyncRemote) {
                current.tracks
                    .filter { it.key in removedKeys && it.providerId == "ytmusic" }
                    .forEach { track ->
                        runCatching {
                            withContext(Dispatchers.IO) {
                                extensions.youtube.removeRemotePlaylistTrack(
                                    remoteId!!,
                                    track.trackId,
                                    track.remoteSetVideoId,
                                )
                            }
                        }.onFailure { error ->
                            _downloadMessage.value =
                                "YouTube Music no pudo quitar «${track.title}»: ${error.message}"
                        }
                    }
            }

            val updated = current.copy(
                title = clean,
                coverPath = coverPath,
                description = cleanDescription,
                privacyStatus = privacyStatus,
                tracks = tracks,
                updatedAt = System.currentTimeMillis(),
            )
            prefs.savePlaylist(updated)
            if (current.coverPath != null && current.coverPath != coverPath) {
                PlaylistCoverStore.delete(current.coverPath)
            }
            reloadPlaylists()
            _downloadMessage.value = when {
                remoteId != null && remoteSynced -> "Playlist actualizada en YouTube Music y Liora"
                remoteId != null -> "Playlist actualizada en Liora; conecta YouTube Music para sincronizarla"
                else -> "Playlist actualizada en Liora"
            }
        }
    }

    fun playPlaylist(playlist: LioraPlaylist, startIndex: Int = 0) {
        if (playlist.tracks.isEmpty()) return
        _playbackContextTitle.value = playlist.title
        leaveUserQueueForContextSelection()
        val selected = playlist.tracks.getOrNull(startIndex) ?: playlist.tracks.first()
        val providerTracks = playlist.tracks.mapNotNull { it.asProviderTrack() }
        val selectedProvider = selected.asProviderTrack()
        if (selectedProvider != null && providerTracks.size == playlist.tracks.size) {
            val index = providerTracks.indexOfFirst { it.key() == selectedProvider.key() }
            playProviderQueue(providerTracks, index.coerceAtLeast(0))
            return
        }
        val localSongs = playlist.tracks.mapNotNull { playlistTrackAsSong(it) }
        val allLocal = localSongs.size == playlist.tracks.size
        if (allLocal && localSongs.isNotEmpty()) {
            val index = localSongs.indexOfFirst {
                it.contentUri.toString() == selected.localUri ||
                        it.title == selected.title
            }.coerceAtLeast(0)
            providerQueue = emptyList()
            providerQueueIndex = -1
            providerQueueOriginalOrder = null
            localQueueOriginalOrder = null
            providerRequestId++
            clearManualQueue()
            applyControllerRepeatMode()
            queue = localSongs
            _queueSongs.value = localSongs
            _queueCurrentIndex.value = index
            rememberContextForPendingUserQueue(QueueResumePoint.Local(localSongs.toList(), index))
            _providerTrack.value = null
            ProviderSourceRegistry.clear()
            publishSong(localSongs[index])
            val items = buildTimelineWithUserQueue(localSongs.map { it.toMediaItem() }, index)
            mediaController?.let { controller ->
                controller.shuffleModeEnabled = if (userQueue.isEmpty()) _shuffleEnabled.value else false
                controller.setMediaItems(items, index, 0L)
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
            return
        }

        val entries = playlist.tracks.mapNotNull(::manualEntryFor)
        if (entries.isEmpty()) {
            selectedProvider?.let(::playProviderTrack)
            return
        }
        val index = entries.indexOfFirst { it.identity == selected.key }
            .takeIf { it >= 0 }
            ?: 0
        startManualQueue(entries, index)
    }

    private val ManualEntry.identity: String
        get() = track?.let { "${it.providerId}:${it.id}" }
            ?: "local:${song.title.trim().lowercase().replace(Regex("\\s+"), " ")}" +
            "|${song.artist.trim().lowercase().replace(Regex("\\s+"), " ")}"

    private fun manualEntryFor(track: PlaylistTrack): ManualEntry? {
        val provider = track.asProviderTrack()
        val localUri = track.localUri ?: provider?.let(::localUriFor)
        if (provider != null) return ManualEntry.Remote(provider, localUri)

        localUri?.let { raw ->
            val parsed = runCatching { Uri.parse(raw) }.getOrNull()
            if (parsed != null && parsed != Uri.EMPTY) {
                return ManualEntry.Local(
                    Song(
                        id = -kotlin.math.abs(track.key.hashCode().toLong()) - 1L,
                        title = track.title,
                        artist = track.artist,
                        album = track.album,
                        duration = track.durationMs,
                        contentUri = parsed,
                        albumArtUri = track.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
                        folder = "",
                        systemSound = false,
                    ),
                )
            }
        }
        val local = allSongs.firstOrNull { song ->
            song.title.equals(track.title, ignoreCase = true) &&
                    song.artist.equals(track.artist, ignoreCase = true)
        } ?: return null
        return ManualEntry.Local(local)
    }

    /**
     * Entrega toda la playlist mixta a ExoPlayer usando URIs diferidas para las
     * pistas remotas y URIs directas para los archivos locales.
     */
    private fun startManualQueue(entries: List<ManualEntry>, index: Int) {
        if (entries.isEmpty()) return
        leaveUserQueueForContextSelection()
        manualQueue = entries
        manualQueueIndex = index.coerceIn(entries.indices)
        manualQueueOriginalOrder = null
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerQueueOriginalOrder = null
        localQueueOriginalOrder = null
        if (_shuffleEnabled.value && manualQueueIndex < manualQueue.lastIndex) {
            manualQueueOriginalOrder = manualQueue.toList()
            manualQueue = manualQueue.take(manualQueueIndex + 1) +
                    manualQueue.drop(manualQueueIndex + 1).shuffled()
        }
        providerRequestId++
        queue = manualQueue.map { it.song }
        _queueSongs.value = queue
        _queueCurrentIndex.value = manualQueueIndex
        rememberContextForPendingUserQueue(QueueResumePoint.Mixed(manualQueueIndex))
        playManualQueueAt(manualQueueIndex)
    }

    /** Carga la playlist mixta en ExoPlayer empezando en [index]. */
    private fun playManualQueueAt(index: Int) {
        val entry = manualQueue.getOrNull(index) ?: return
        manualQueueIndex = index
        applyControllerRepeatMode()
        queue = manualQueue.map { it.song }
        _queueSongs.value = queue
        _queueCurrentIndex.value = index

        _providerTrack.value = entry.track
        if (entry.localUri != null || entry.track == null) {
            ProviderSourceRegistry.clear()
        }
        entry.track?.let { ArtworkRepository.rememberArtwork(entry.song, it.artworkUrl) }
        publishSong(entry.song)

        val items = buildTimelineWithUserQueue(
            manualQueue.map { it.toMediaItem() },
            index,
        )
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = false
            controller.repeatMode = controllerRepeatMode()
            controller.setMediaItems(items, index, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
    }

    /** Reproduce un álbum guardado usando sus metadatos sin conexión. */
    fun playDownloadedCollection(collection: DownloadedCollection, startIndex: Int = 0) {
        playProviderQueue(collection.tracks, startIndex)
    }

    /** Reproduce una pista del historial de descargas. */
    fun playDownloadedTrack(track: DownloadedTrack) {
        val uri = runCatching { Uri.parse(track.uri) }.getOrNull() ?: return
        if (uri == Uri.EMPTY) return
        leaveUserQueueForContextSelection()
        val provider = if (track.providerId.isNotBlank() && track.trackId.isNotBlank()) {
            ProviderTrack(
                id = track.trackId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                artworkUrl = track.artworkUrl,
                providerId = track.providerId,
            )
        } else {
            null
        }
        val song = provider?.asSong()?.copy(contentUri = uri)
            ?: Song(
                id = -kotlin.math.abs("${track.providerId}:${track.trackId}".hashCode().toLong()) - 1L,
                title = track.title,
                artist = track.artist,
                album = track.album,
                duration = track.durationMs,
                contentUri = uri,
                albumArtUri = track.artworkUrl?.let(Uri::parse),
                folder = "",
                systemSound = false,
            )
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerQueueOriginalOrder = null
        localQueueOriginalOrder = null
        clearManualQueue()
        providerRequestId++
        queue = listOf(song)
        _queueSongs.value = queue
        _queueCurrentIndex.value = 0
        rememberContextForPendingUserQueue(QueueResumePoint.Local(queue.toList(), 0))
        applyControllerRepeatMode()
        _providerTrack.value = provider
        ProviderSourceRegistry.clear()
        ArtworkRepository.rememberArtwork(song, track.artworkUrl)
        publishSong(song)

        val baseItem = if (provider != null) {
            val extras = Bundle().apply { putString(EXTRA_PROVIDER_ID, provider.providerId) }
            val meta = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artist)
                .setAlbumTitle(song.album)
                .setArtworkUri(song.albumArtUri)
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setExtras(extras)
                .apply { if (song.duration > 0L) setDurationMs(song.duration) }
                .build()
            MediaItem.Builder()
                .setMediaId(provider.id)
                .setUri(uri)
                .setMediaMetadata(meta)
                .build()
        } else {
            song.toMediaItem()
        }
        val items = buildTimelineWithUserQueue(listOf(baseItem), 0)
        mediaController?.let { controller ->
            controller.shuffleModeEnabled = false
            controller.setMediaItems(items, 0, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
    }

    private fun localUriFor(track: ProviderTrack): String? {
        if (track.providerId == "local") {
            val localId = track.id.toLongOrNull()
            val match = if (localId != null) {
                allSongs.firstOrNull { it.id == localId }
            } else {
                allSongs.firstOrNull {
                    normalizePlayerLookup(it.title) == normalizePlayerLookup(track.title) &&
                            normalizePlayerLookup(it.artist) == normalizePlayerLookup(track.artist)
                }
            }
            return match?.contentUri?.takeIf { it != Uri.EMPTY }?.toString()
        }

        val trackKeys = track.keys()
        val downloaded = prefs.downloadedTracks()

        downloaded.firstOrNull { file ->
            file.keys().any { it in trackKeys }
        }?.let { return it.playbackUri()?.toString() }

        val wantedTitle = normalizePlayerLookup(track.title)
        val wantedArtist = normalizePlayerLookup(track.artist)
        if (wantedTitle.isBlank()) return null

        return downloaded.firstOrNull { file ->
            val fileTitle = normalizePlayerLookup(file.title)
            val fileArtist = normalizePlayerLookup(file.artist)
            fileTitle == wantedTitle &&
                    (wantedArtist.isBlank() || fileArtist.isBlank() || fileArtist == wantedArtist)
        }?.playbackUri()?.toString()
    }

    private fun playlistTrackAsSong(track: PlaylistTrack): Song? {
        val uri = track.localUri ?: track.asProviderTrack()?.let(::localUriFor)
        if (uri.isNullOrBlank()) return null
        val parsed = runCatching { Uri.parse(uri) }.getOrNull() ?: return null
        if (parsed == Uri.EMPTY) return null
        return Song(
            id = -kotlin.math.abs(track.key.hashCode().toLong()) - 1L,
            title = track.title,
            artist = track.artist,
            album = track.album,
            duration = track.durationMs,
            contentUri = parsed,
            albumArtUri = null,
            folder = "",
            systemSound = false,
        )
    }

    private fun ProviderTrack.key(): String = "$providerId:$id"

    private fun ManualEntry.asPlaylistTrack(): PlaylistTrack {
        track?.let { return PlaylistTrack.from(it, localUri) }
        return PlaylistTrack.from(song)
    }

    private fun ManualEntry.toMediaItem(userQueueId: String? = null): MediaItem =
        track?.toResolvableMediaItem(userQueueId) ?: song.toMediaItem(userQueueId)

    private fun UserQueueEntry.toMediaItem(): MediaItem =
        entry.toMediaItem(userQueueId = id)

    /**
     * Convierte una pista de proveedor en un MediaItem diferido que PlaybackService
     * resolverá justo antes de reproducirlo o pre-bufferearlo.
     */
    private fun ProviderTrack.toResolvableMediaItem(
        userQueueId: String? = null,
        reloadToken: Int? = null,
        forceRemote: Boolean = false,
        withVideo: Boolean = false,
        resolutionTrackId: String? = null,
    ): MediaItem {
        val resolveTrackId = resolutionTrackId?.takeIf { it.isNotBlank() } ?: id
        val localUri = if (forceRemote || withVideo) null else localUriFor(this)
        val baseUri = PlaybackService.buildResolveUri(providerId, resolveTrackId)
            .buildUpon()
            .apply {
                if (withVideo) appendQueryParameter("video", "1")
                if (reloadToken != null) appendQueryParameter("vgen", reloadToken.toString())
            }
            .build()
        // El vídeo no viaja en el MediaItem: PlaybackService consulta
        // VideoPlaybackIntent y la URI marca `video=1` solo para el candidato
        // elegido. `reloadToken` fuerza una URI distinta al reconstruir la cola.
        val targetUri = localUri?.let(Uri::parse) ?: baseUri
        val extras = Bundle().apply {
            putString(EXTRA_PROVIDER_ID, providerId)
            if (userQueueId != null) putString(EXTRA_USER_QUEUE_ID, userQueueId)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse))
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(extras)
            .apply { if (durationMs > 0L) setDurationMs(durationMs) }
            .build()
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(targetUri)
            .setMediaMetadata(metadata)
            .build()
    }

    // -------------------------------------------------------------- descargas

    private val _downloadMessage = MutableStateFlow<String?>(null)
    val downloadMessage: StateFlow<String?> = _downloadMessage.asStateFlow()

    private val _showVideoExperimentalDialog = MutableStateFlow(false)
    val showVideoExperimentalDialog: StateFlow<Boolean> = _showVideoExperimentalDialog.asStateFlow()

    fun dismissVideoExperimentalDialog() {
        _showVideoExperimentalDialog.value = false
    }

    private val _downloads = MutableStateFlow(
        prefs.downloadedTracks().sortedByDescending { it.downloadedAt },
    )
    val downloads: StateFlow<List<DownloadedTrack>> = _downloads.asStateFlow()

    val downloadProgress = DownloadBus.progress

    val activeDownloads = DownloadBus.active

    val downloadingCollections: StateFlow<Set<String>> = DownloadBus.activeCollections

    private val _downloadedCollections = MutableStateFlow(prefs.downloadedCollections())
    val downloadedCollections: StateFlow<List<DownloadedCollection>> =
        _downloadedCollections.asStateFlow()

    private val _playlists = MutableStateFlow(prefs.playlists().sortedByDescending { it.updatedAt })
    val playlists: StateFlow<List<LioraPlaylist>> = _playlists.asStateFlow()

    /**
     * IDs de las canciones de la cola actual que ya están en "Me gusta".
     * Se recalcula al cambiar la cola o las playlists para que el corazón de
     * cada fila refleje el estado real.
     */
    val likedQueueSongIds: StateFlow<Set<Long>> =
        combine(_queueSongs, _playlists) { songs, playlists ->
            val likedKeys = playlists.firstOrNull { it.id == LIORA_LIKED_PLAYLIST_ID }
                ?.tracks
                ?.mapTo(mutableSetOf()) { it.key }
                ?: return@combine emptySet()
            if (likedKeys.isEmpty()) return@combine emptySet()
            val providerById = providerQueue.associateBy { it.asSong().id }
            val manualById = manualQueue.associateBy { it.song.id }
            songs.mapNotNullTo(mutableSetOf()) { song ->
                val provider = providerById[song.id] ?: manualById[song.id]?.track
                val key = provider?.let { "${it.providerId}:${it.id}" }
                    ?: PlaylistTrack.from(song).key
                song.id.takeIf { key in likedKeys }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _spotifyPlaylists = MutableStateFlow(SpotifyPlaylistsUiState())
    val spotifyPlaylists: StateFlow<SpotifyPlaylistsUiState> = _spotifyPlaylists.asStateFlow()
    private var spotifyPlaylistsJob: Job? = null

    private val _appleMusicPlaylists = MutableStateFlow(
        AppleMusicPlaylistsUiState(
            connected = extensions.sessions.appleMusicSession() != null,
        ),
    )
    val appleMusicPlaylists: StateFlow<AppleMusicPlaylistsUiState> = _appleMusicPlaylists.asStateFlow()
    private var appleMusicImportJob: Job? = null
    private var appleMusicConnectJob: Job? = null
    private var appleMusicPlaylistsJob: Job? = null

    private val _downloadedKeys = MutableStateFlow(
        prefs.downloadedTracks().flatMap { it.keys() }.toSet(),
    )
    val downloadedKeys: StateFlow<Set<String>> = _downloadedKeys.asStateFlow()

    private val _notificationPermissionRequests = MutableStateFlow(0)
    val notificationPermissionRequests: StateFlow<Int> =
        _notificationPermissionRequests.asStateFlow()
    private var notificationPermissionRequested = false

    init {
        viewModelScope.launch {
            DownloadBus.messages.collect { message ->
                _downloadMessage.value = message
            }
        }
        viewModelScope.launch {
            DownloadBus.changes.collect {
                _downloads.value = prefs.downloadedTracks()
                    .sortedByDescending { it.downloadedAt }
                _downloadedCollections.value = prefs.downloadedCollections()
                refreshDownloadedKeys()
            }
        }
    }

    fun dismissDownloadMessage() {
        _downloadMessage.value = null
    }

    fun cancelDownload(key: String) {
        if (DownloadBus.active.value[key] == null) return
        DownloadService.cancel(appContext, key)
    }

    fun deleteDownloadedTrack(track: DownloadedTrack) {
        viewModelScope.launch {
            val deleted = deleteDownloadFile(track.uri)
            prefs.removeDownloadedTrack(track)
            _downloads.value = prefs.downloadedTracks().sortedByDescending { it.downloadedAt }
            refreshDownloadedKeys()
            pruneDownloadedCollections()
            _downloadMessage.value = if (deleted) {
                "Descarga eliminada"
            } else {
                "Se quitó del historial; el archivo no se pudo borrar"
            }
        }
    }

    private fun pruneDownloadedCollections() {
        val remaining = prefs.downloadedTracks().flatMap { it.keys() }.toSet()
        val cached = prefs.downloadedCollections()
        cached.forEach { collection ->
            val anySaved = collection.tracks.any { it.isMarkedDownloaded(remaining) }
            if (!anySaved) prefs.removeDownloadedCollection(collection.providerId, collection.id)
        }
        _downloadedCollections.value = prefs.downloadedCollections()
    }

    private suspend fun deleteDownloadFile(uriString: String): Boolean =
        withContext(Dispatchers.IO) {
            if (uriString.isBlank()) return@withContext false
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
                ?: return@withContext false
            when (uri.scheme?.lowercase()) {
                "content" -> runCatching {
                    appContext.contentResolver.delete(uri, null, null) > 0
                }.getOrDefault(false)

                "file" -> uri.path?.let { path ->
                    runCatching { File(path).delete() }.getOrDefault(false)
                } ?: false

                else -> false
            }
        }

    private fun refreshDownloadedKeys() {
        val songsSnapshot = allSongs
        downloadedKeysJob?.cancel()
        downloadedKeysJob = viewModelScope.launch(Dispatchers.Default) {
            val keys = HashSet<String>()
            prefs.downloadedTracks().forEach { track -> keys.addAll(track.keys()) }
            songsSnapshot.forEach { song ->
                keys.addAll(localSongKeys(song.title, song.artist, song.album))
            }
            if (isActive) _downloadedKeys.value = keys
        }
    }

    fun downloadProviderTrack(track: ProviderTrack) {
        if (track.isMarkedDownloaded(_downloadedKeys.value)) {
            _downloadMessage.value = "«${track.title}» ya está descargada"
            return
        }
        val key = track.downloadKey()
        if (DownloadBus.active.value.containsKey(key)) {
            _downloadMessage.value = "La descarga de «${track.title}» ya está en curso"
            return
        }
        requestNotificationPermission()
        val job = DownloadJob(
            id = "track:$key",
            album = track.album,
            artist = track.artist,
            kind = DownloadKind.SONG,
            isCollection = false,
            tracks = listOf(track),
        )
        DownloadService.enqueue(appContext, job)
        _downloadMessage.value = "Descarga iniciada · ${track.title}"
    }

    fun openProviderAlbumForTrack(track: ProviderTrack) {
        playerRelatedLookupJob?.cancel()
        playerRelatedLookupJob = viewModelScope.launch {
            val albumName = track.album.trim()
            val usableAlbumName = albumName.isNotBlank() &&
                    albumName.lowercase(Locale.ROOT) !in setOf(
                "unknown album", "desconocido", "álbum desconocido", "album desconocido",
            )
            val trackName = normalizePlayerLookup(track.title)
            val wantedAlbum = normalizePlayerLookup(albumName)
            val queries = buildList {
                if (usableAlbumName) {
                    add("$albumName ${track.artist}".trim())
                    add(albumName)
                }
                add("${track.title} ${track.artist}".trim())
            }.distinct()

            var matched: ProviderCollection? = null
            for (query in queries) {
                val catalog = runCatching {
                    extensions.providers.searchCatalog(
                        query = query,
                        limit = 20,
                        collectionLimit = 20,
                    )
                }.getOrNull() ?: continue
                val candidates = catalog.albums.filter { it.providerId == track.providerId }
                matched = if (usableAlbumName) {
                    candidates.firstOrNull { normalizePlayerLookup(it.title) == wantedAlbum }
                        ?: candidates.firstOrNull {
                            val candidateName = normalizePlayerLookup(it.title)
                            candidateName.isNotEmpty() && wantedAlbum.isNotEmpty() &&
                                    (candidateName.contains(wantedAlbum) || wantedAlbum.contains(candidateName))
                        }
                } else {
                    candidates.firstOrNull { normalizePlayerLookup(it.title) == trackName }
                }
                if (matched != null) break
            }

            if (!isActive) return@launch
            if (matched == null) {
                _downloadMessage.value = if (usableAlbumName) {
                    "No se encontró el álbum «$albumName» de ${track.artist}"
                } else {
                    "No se encontró el álbum de «${track.title}»"
                }
            } else {
                closeHomeBrowse()
                openProviderCollection(matched, _providerCollection.value?.origin ?: ProviderOrigin.SEARCH)
            }
        }
    }

    fun loadPlayerArtistOptions(track: ProviderTrack?) {
        playerArtistOptionsJob?.cancel()
        if (track == null) {
            _playerArtistOptions.value = emptyList()
            return
        }

        val names = splitPlayerArtistNames(track.artist)
        _playerArtistOptions.value = names.map { PlayerArtistOption(it) }
        if (names.size < 2) return

        playerArtistOptionsJob = viewModelScope.launch {
            val resolved = names.map { name ->
                val catalog = runCatching {
                    extensions.providers.searchCatalog(
                        query = "$name artist",
                        limit = 8,
                        collectionLimit = 0,
                    )
                }.getOrNull()
                val artist = catalog?.artist?.takeIf { candidate ->
                    candidate.providerId == track.providerId &&
                            normalizePlayerLookup(candidate.name) == normalizePlayerLookup(name) &&
                            !candidate.id.isNullOrBlank()
                }
                PlayerArtistOption(name = name, artworkUrl = artist?.artworkUrl)
            }
            if (isActive && _providerTrack.value?.id == track.id &&
                _providerTrack.value?.providerId == track.providerId
            ) {
                _playerArtistOptions.value = resolved
            }
        }
    }

    private fun splitPlayerArtistNames(raw: String): List<String> =
        raw.split(Regex("(?i)\\s*(?:,|;|\\s+&\\s+|\\s+feat\\.?\\s+|\\s+ft\\.?\\s+|\\s+x\\s+)\\s*"))
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinctBy { normalizePlayerLookup(it) }
            .take(4)

    fun openProviderArtistForTrack(track: ProviderTrack, requestedArtistName: String = track.artist) {
        val artistName = requestedArtistName.trim()
        if (artistName.isBlank()) {
            _downloadMessage.value = "Esta canción no tiene un artista disponible"
            return
        }
        playerRelatedLookupJob?.cancel()
        playerRelatedLookupJob = viewModelScope.launch {
            val queries = listOf(artistName, "$artistName artist")
            var artistPage: ProviderCollection? = null
            for (query in queries) {
                val catalog = runCatching {
                    extensions.providers.searchCatalog(
                        query = query,
                        limit = 20,
                        collectionLimit = 12,
                    )
                }.getOrNull() ?: continue
                val wantedName = normalizePlayerLookup(artistName)
                val artist = catalog.artist?.takeIf { candidate ->
                    candidate.providerId == track.providerId &&
                            normalizePlayerLookup(candidate.name) == wantedName &&
                            !candidate.id.isNullOrBlank()
                } ?: continue
                artistPage = ProviderCollection(
                    id = requireNotNull(artist.id),
                    title = artist.name,
                    subtitle = artist.subtitle,
                    artworkUrl = artist.artworkUrl,
                    kind = ProviderCollectionKind.ARTIST,
                    providerId = artist.providerId,
                )
                break
            }

            if (!isActive) return@launch
            if (artistPage == null) {
                _downloadMessage.value = "No se encontró la ficha de ${track.artist}"
            } else {
                closeProviderCollection()
                openHomeBrowse(artistPage)
            }
        }
    }

    fun startRadioForTrack(track: ProviderTrack) {
        if (track.providerId != "ytmusic") {
            _downloadMessage.value = "La radio solo está disponible para canciones de YouTube Music"
            return
        }
        playerRadioJob?.cancel()
        playerRadioJob = viewModelScope.launch {
            val recommendations = runCatching {
                extensions.providers.radioTracks(track.id, limit = 40)
            }.getOrElse { error ->
                _downloadMessage.value = "No se pudo iniciar la radio: ${error.message ?: "error de YouTube Music"}"
                return@launch
            }
            val unique = recommendations.asSequence()
                .filter { it.providerId == track.providerId && it.id != track.id }
                .distinctBy { it.id }
                .take(39)
                .toList()
            if (unique.isEmpty()) {
                _downloadMessage.value = "YouTube Music no devolvió canciones para esta radio"
                return@launch
            }

            playProviderQueue(listOf(track) + unique, startIndex = 0)
            _downloadMessage.value = "Radio iniciada · ${unique.size + 1} canciones"
        }
    }

    private fun normalizePlayerLookup(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .replace("[^a-z0-9]+".toRegex(), " ")
            .trim()

    private fun requestNotificationPermission() {
        if (notificationPermissionRequested) return
        notificationPermissionRequested = true
        _notificationPermissionRequests.update { it + 1 }
    }

    fun downloadProviderCollection(page: ProviderCollectionPage) {
        val tracks = page.tracks
        if (tracks.isEmpty()) {
            _downloadMessage.value = "Todavía no se han cargado las canciones del álbum"
            return
        }
        val collectionKey = "${page.collection.providerId}:${page.collection.id}"
        if (collectionKey in DownloadBus.activeCollections.value) return

        val artist = tracks.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty()
        val kind = downloadKind(page.collection.subtitle)
        prefs.saveDownloadedCollection(
            DownloadedCollection(
                providerId = page.collection.providerId,
                id = page.collection.id,
                title = page.collection.title,
                subtitle = page.collection.subtitle,
                artworkUrl = page.collection.artworkUrl,
                kind = kind,
                artist = artist,
                savedAt = System.currentTimeMillis(),
                tracks = tracks,
            ),
        )
        _downloadedCollections.value = prefs.downloadedCollections()

        val missing = tracks.filterNot { it.isMarkedDownloaded(_downloadedKeys.value) }
        if (missing.isEmpty()) {
            _downloadMessage.value = "Ya están descargadas todas las canciones"
            return
        }
        requestNotificationPermission()
        DownloadService.enqueue(
            appContext,
            DownloadJob(
                id = "collection:$collectionKey",
                collectionKey = collectionKey,
                album = page.collection.title,
                artist = artist,
                kind = kind,
                isCollection = true,
                tracks = tracks,
            ),
        )
    }

    /**
     * Descarga todas las canciones de una playlist local que existan en el
     * catálogo. Las pistas que ya son archivos del teléfono no se tocan.
     */
    fun downloadPlaylist(playlist: LioraPlaylist) {
        val providerTracks = playlist.tracks.mapNotNull { it.asProviderTrack() }
        if (providerTracks.isEmpty()) {
            _downloadMessage.value = "Esta playlist no tiene canciones de YouTube Music para descargar"
            return
        }
        val missing = providerTracks.filterNot { it.isMarkedDownloaded(_downloadedKeys.value) }
        if (missing.isEmpty()) {
            _downloadMessage.value = "Ya están descargadas todas las canciones"
            return
        }
        requestNotificationPermission()
        DownloadService.enqueue(
            appContext,
            DownloadJob(
                id = "playlist:${playlist.id}",
                album = playlist.title,
                artist = playlist.tracks.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty(),
                kind = DownloadKind.PLAYLIST,
                isCollection = true,
                tracks = missing,
            ),
        )
        _downloadMessage.value =
            if (missing.size == 1) {
                "Descargando 1 canción de la playlist"
            } else {
                "Descargando ${missing.size} canciones de la playlist"
            }
    }

    private fun downloadKind(subtitle: String): DownloadKind {
        val text = subtitle.lowercase()
        return when {
            "playlist" in text || "lista" in text -> DownloadKind.PLAYLIST
            "single" in text || "sencillo" in text || "ep" in text -> DownloadKind.SINGLE
            else -> DownloadKind.ALBUM
        }
    }

    fun searchProviders(query: String, force: Boolean = false) {
        val needle = query.trim()
        // La misma consulta con resultados ya pintados no se vuelve a pedir:
        // la caché aguanta hasta que el usuario escribe algo nuevo o cambia el
        // filtro (que llama con force = true).
        if (!force && needle == providerQuery && needle.length >= 2 && !_providerResults.value.isEmpty) {
            _providerSearching.value = false
            return
        }
        providerQuery = needle
        providerSearchJob?.cancel()
        val generation = ++providerSearchGeneration
        searchContinuation = null
        if (needle.length < 2) {
            _providerResults.value = ProviderSearchResult()
            _providerSearching.value = false
            return
        }
        val filter = _searchFilter.value
        _providerSearching.value = true
        _providerResults.value = ProviderSearchResult()
        providerSearchJob = viewModelScope.launch {
            try {
                delay(SEARCH_DEBOUNCE_MS)
                if (filter == YoutubeResolver.SearchFilter.ALL) {
                    val results = withTimeoutOrNull(SEARCH_OVERALL_TIMEOUT_MS) {
                        extensions.providers.searchCatalog(
                            query = needle,
                            limit = 20,
                            collectionLimit = 12,
                            onPartial = { partial ->
                                if (
                                    generation == providerSearchGeneration &&
                                    partial.tracks.isNotEmpty()
                                ) {
                                    _providerResults.value = partial
                                }
                            },
                        )
                    }
                    if (generation == providerSearchGeneration) {
                        if (results != null) {
                            _providerResults.value = results
                        } else if (_providerResults.value.isEmpty) {
                            // Plazo agotado sin resultados parciales: se cierra
                            // la carga en vez de dejar el esqueleto eterno.
                            _providerResults.value = ProviderSearchResult()
                        }
                    }
                } else {
                    val page = withTimeoutOrNull(SEARCH_OVERALL_TIMEOUT_MS) {
                        extensions.providers.searchFiltered(needle, filter)
                    }
                    if (generation == providerSearchGeneration && page != null) {
                        _providerResults.value = page.result
                        searchContinuation = page.continuation
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // Los resultados parciales (si los hay) se conservan; el estado
                // de carga siempre se limpia en finally.
            } finally {
                if (generation == providerSearchGeneration) {
                    _providerSearching.value = false
                }
            }
        }
    }

    fun setSearchFilter(filter: YoutubeResolver.SearchFilter) {
        if (_searchFilter.value == filter) return
        _searchFilter.value = filter
        searchContinuation = null
        if (providerQuery.length >= 2) {
            searchProviders(providerQuery, force = true)
        } else {
            _providerResults.value = ProviderSearchResult()
        }
    }

    fun loadMoreProviderSearch() {
        val token = searchContinuation ?: return
        val needle = providerQuery
        val filter = _searchFilter.value
        if (needle.length < 2 || filter == YoutubeResolver.SearchFilter.ALL) return
        if (_searchLoadingMore.value || providerSearchJob?.isActive == true) return
        _searchLoadingMore.value = true
        viewModelScope.launch {
            try {
                val page = runCatching {
                    extensions.providers.searchFiltered(needle, filter, token = token)
                }.getOrNull() ?: return@launch
                if (!isActive) return@launch
                _providerResults.value = mergeProviderResults(_providerResults.value, page.result)
                searchContinuation = page.continuation
            } finally {
                if (isActive) _searchLoadingMore.value = false
            }
        }
    }

    private fun mergeProviderResults(
        first: ProviderSearchResult,
        second: ProviderSearchResult,
    ): ProviderSearchResult {
        val tracks = (first.tracks + second.tracks).distinctBy { "${it.providerId}:${it.id}" }
        val albums = (first.albums + second.albums).distinctBy { "${it.providerId}:${it.id}" }
        val playlists = (first.playlists + second.playlists).distinctBy { "${it.providerId}:${it.id}" }
        return ProviderSearchResult(
            tracks = tracks,
            albums = albums,
            playlists = playlists,
            artist = first.artist ?: second.artist,
        )
    }

    fun loadSearchSuggestions(query: String) {
        suggestionJob?.cancel()
        val needle = query.trim()
        suggestionQuery = needle
        if (needle.length < 2) {
            _searchSuggestions.value = emptyList()
            return
        }
        suggestionJob = viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            val suggestions = runCatching {
                extensions.providers.searchSuggestions(needle)
            }.getOrDefault(emptyList())
            if (isActive && suggestionQuery == needle) {
                _searchSuggestions.value = suggestions
            }
        }
    }

    fun clearSearchSuggestions() {
        suggestionJob?.cancel()
        _searchSuggestions.value = emptyList()
    }

    val _providerTrack = MutableStateFlow<ProviderTrack?>(null)
    val providerTrack: StateFlow<ProviderTrack?> = _providerTrack.asStateFlow()

    private val _playerArtistOptions = MutableStateFlow<List<PlayerArtistOption>>(emptyList())
    val playerArtistOptions: StateFlow<List<PlayerArtistOption>> = _playerArtistOptions.asStateFlow()

    fun openProviderCollection(
        collection: ProviderCollection,
        origin: ProviderOrigin = ProviderOrigin.SEARCH,
    ) {
        closeHomeBrowse()
        providerCollectionJob?.cancel()
        _playbackContextTitle.value = collection.title
        _providerCollection.value = ProviderCollectionPage(collection, origin = origin)
        providerCollectionJob = viewModelScope.launch {
            fun withCollectionArtwork(tracks: List<ProviderTrack>): List<ProviderTrack> =
                tracks.map { track ->
                    if (track.artworkUrl.isNullOrBlank() && !collection.artworkUrl.isNullOrBlank()) {
                        track.copy(artworkUrl = collection.artworkUrl)
                    } else track
                }

            fun withLikedMirror(tracks: List<ProviderTrack>): List<ProviderTrack> =
                mergeLioraLikedMirror(collection, withCollectionArtwork(tracks))

            val cached = runCatching {
                withContext(Dispatchers.IO) { providerCollectionDiskCache.read(collection) }
            }.getOrNull()?.let { it.copy(tracks = withLikedMirror(it.tracks)) }
            if (!isActive) return@launch

            if (cached != null && cached.tracks.isNotEmpty()) {
                _providerCollection.value = ProviderCollectionPage(
                    collection = collection,
                    tracks = cached.tracks,
                    loading = false,
                    origin = origin,
                )
                if (cached.isFresh) return@launch
            }

            val result = runCatching { extensions.providers.collectionTracks(collection) }
            if (!isActive) return@launch
            result.fold(
                onSuccess = { rawTracks ->
                    val tracks = withLikedMirror(rawTracks)
                    if (tracks.isEmpty() && cached?.tracks?.isNotEmpty() == true) {
                        _providerCollection.value = ProviderCollectionPage(
                            collection = collection,
                            tracks = cached.tracks,
                            loading = false,
                            origin = origin,
                        )
                    } else {
                        if (tracks.isNotEmpty()) {
                            withContext(Dispatchers.IO) {
                                providerCollectionDiskCache.write(collection, tracks)
                            }
                        }
                        _providerCollection.value = ProviderCollectionPage(
                            collection = collection,
                            tracks = tracks,
                            loading = false,
                            origin = origin,
                            error = if (tracks.isEmpty()) {
                                "Este álbum no tiene canciones disponibles"
                            } else {
                                null
                            },
                        )
                    }
                },
                onFailure = { error ->
                    if (cached == null || cached.tracks.isEmpty()) {
                        _providerCollection.value = ProviderCollectionPage(
                            collection = collection,
                            loading = false,
                            origin = origin,
                            error = error.message ?: "No se pudo abrir la colección",
                        )
                    }
                },
            )
        }
    }

    fun closeProviderCollection() {
        providerCollectionJob?.cancel()
        providerCollectionJob = null
        _providerCollection.value = null
    }

    /** Abre la ficha del artista guardada desde la búsqueda. */
    fun openArtistPage(data: ArtistPageData) {
        _openArtistPage.value = data
        _artistDiscography.value = false
    }

    /** Cierra la ficha del artista y su discografía. */
    fun closeArtistPage() {
        _openArtistPage.value = null
        _artistDiscography.value = false
    }

    /** Enseña u oculta la discografía completa del artista abierto. */
    fun setArtistDiscography(enabled: Boolean) {
        _artistDiscography.value = enabled
    }

    private var providerSearchJob: Job? = null
    private var providerCollectionJob: Job? = null
    private var playerRelatedLookupJob: Job? = null
    private var playerRadioJob: Job? = null
    private var playerArtistOptionsJob: Job? = null
    private var videoSearchJob: Job? = null
    private var videoSearchGeneration = 0

    private fun cancelVideoSearch() {
        videoSearchGeneration++
        videoSearchJob?.cancel()
        videoSearchJob = null
    }

    fun setVideoMode(enabled: Boolean) {
        if (!enabled) {
            cancelVideoSearch()
            VideoPlaybackIntent.disable()
            val hadVideoItem = videoCandidateIdOf(mediaController?.currentMediaItem) != null
            clearVideoLookupState()
            _videoModeState.value = VideoModeState.AudioOnly
            _downloadMessage.value = null
            if (hadVideoItem) {
                val restored = rebuildCurrentTimeline(videoCandidateId = null)
                Log.i("LioraTraduce", "setVideoMode(false): vuelta a audio original ok=$restored")
            }
            return
        }
        if (videoRequested &&
            (_videoModeState.value is VideoModeState.Loading ||
                _videoModeState.value is VideoModeState.Active)
        ) return
        val track = providerTrackFor(mediaController?.currentMediaItem) ?: _providerTrack.value
        if (track == null || track.providerId != "ytmusic") {
            _downloadMessage.value = "Solo YouTube Music tiene versión en vídeo"
            return
        }
        cancelVideoSearch()
        VideoPlaybackIntent.clearSuppressions()
        VideoPlaybackIntent.enable()
        clearVideoLookupState()
        checkAndShowVideoExperimentalWarning()
        Log.i("LioraTraduce", "setVideoMode(true): '${track.title}' de '${track.artist}'")
        startVideoLookupForCurrentTrack(auto = false, reason = "modo vídeo activado")
    }

    /**
     * El servicio avisa de que un candidato no tiene flujo de vídeo
     * aprovechable. Se suprime solo ese candidato; la intención global sigue
     * activa para probar otro candidato o el vídeo de la siguiente canción.
     */
    fun onVideoStreamUnavailable(trackId: String? = null) {
        val currentItem = mediaController?.currentMediaItem
        val currentCandidate = activeVideoCandidateId ?: videoCandidateIdOf(currentItem)
        val failedId = trackId?.takeIf { it.isNotBlank() } ?: currentCandidate ?: return
        if (currentCandidate != null && failedId != currentCandidate) {
            Log.i(
                "LioraTraduce",
                "onVideoStreamUnavailable: $failedId no es el candidato actual " +
                        "($currentCandidate); se ignora",
            )
            return
        }
        if (handledVideoFailureCandidateId == failedId) {
            Log.i("LioraTraduce", "onVideoStreamUnavailable: $failedId ya gestionado; se ignora")
            return
        }
        handledVideoFailureCandidateId = failedId
        activeVideoCandidateId = null
        videoFreshRetryCandidateId = null
        videoFreshRetryCount = 0
        VideoPlaybackIntent.suppress(failedId)
        runCatching {
            (appContext as? LioraApplication)?.videoStore?.delete(failedId)
        }
        reinvalidateVideoCandidate(failedId)
        Log.w(
            "LioraTraduce",
            "onVideoStreamUnavailable: candidato $failedId sin stream; se prueba el siguiente",
        )
        if (!videoRequested) {
            setVideoState(VideoModeState.AudioOnly, "stream de vídeo no disponible")
            return
        }
        startVideoLookupForCurrentTrack(
            auto = true,
            reason = "stream de vídeo no disponible ($failedId)",
        )
    }

    private var videoReloadGeneration = 0
    private var pendingVideoSeekTrackId: String? = null
    private var pendingVideoSeekPositionMs: Long = 0L

    /**
     * Repone la posición tras reconstruir la fuente de vídeo.
     *
     * Al activar el vídeo con una copia guardada, la fuente fusionada tarda un
     * instante en prepararse y ExoPlayer puede arrancar en 0 aunque se le haya
     * pedido una posición con `setMediaItems`. En cuanto la pista está lista se
     * recoloca en la posición que tenía el audio, sin reiniciar la canción.
     */
    private fun applyPendingVideoSeek(controller: MediaController) {
        val trackId = pendingVideoSeekTrackId ?: return
        if (controller.currentMediaItem?.mediaId != trackId) {
            pendingVideoSeekTrackId = null
            return
        }
        if (controller.playbackState != Player.STATE_READY) return
        val target = pendingVideoSeekPositionMs
        pendingVideoSeekTrackId = null
        if (kotlin.math.abs(controller.currentPosition - target) > 2_000L) {
            controller.seekTo(target)
        }
    }

    /**
     * Reconstruye el timeline conservando toda la cola y cambia solo la URI
     * resuelta del elemento actual: `videoCandidateId` reproduce ese candidato
     * con vídeo; null vuelve al audio original. El `mediaId` y los metadatos
     * siguen siendo los del tema de catálogo, así la identidad de la pista, la
     * portada, "Me gusta", historial y la canción siguiente no cambian.
     */
    private fun rebuildCurrentTimeline(videoCandidateId: String? = null): Boolean {
        val controller = mediaController ?: return false
        val count = controller.mediaItemCount
        val currentIndex = controller.currentMediaItemIndex
        if (count <= 0 || currentIndex !in 0 until count) return false
        val currentItem = controller.getMediaItemAt(currentIndex)
        val currentTrack = providerTrackFor(currentItem) ?: _providerTrack.value
        if (videoCandidateId != null &&
            (currentTrack == null || currentTrack.providerId != "ytmusic")
        ) return false

        val currentPosMs = controller.currentPosition.coerceAtLeast(0L)
        val shouldPlay = controller.playWhenReady
        val token = ++videoReloadGeneration
        val rebuilt = ArrayList<MediaItem>(count)
        for (i in 0 until count) {
            val item = controller.getMediaItemAt(i)
            if (i == currentIndex && currentTrack != null &&
                currentTrack.providerId == "ytmusic"
            ) {
                val itemUserQueueId =
                    item.mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID)
                rebuilt += currentTrack.toResolvableMediaItem(
                    userQueueId = itemUserQueueId,
                    reloadToken = token,
                    forceRemote = videoCandidateId != null,
                    withVideo = videoCandidateId != null,
                    resolutionTrackId = videoCandidateId,
                )
            } else {
                rebuilt += item
            }
        }
        if (rebuilt.isEmpty()) return false
        if (currentTrack != null) {
            pendingVideoSeekTrackId = currentTrack.id
            pendingVideoSeekPositionMs = currentPosMs
        }
        Log.i(
            "LioraTraduce",
            "rebuildTimeline: idx=$currentIndex count=$count track=${currentTrack?.id} " +
                    "candidate=${videoCandidateId ?: "audio"} pos=$currentPosMs token=$token",
        )
        controller.setMediaItems(rebuilt, currentIndex, currentPosMs)
        controller.playWhenReady = shouldPlay
        controller.prepare()
        if (shouldPlay) controller.play()
        refreshProgress()
        refreshSkipAvailability()
        return true
    }

    fun togglePlayPause() {
        mediaController?.let { controller ->
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
                controller.playWhenReady = true
                controller.play()
                _playWhenReady.value = true
                _isPlaying.value = true
                return@let
            }
            if (controller.playWhenReady) {
                controller.pause()
            } else {
                controller.play()
            }
        }
    }

    private fun refreshSkipAvailability() {
        val repeatFlow = runCatching { _repeatMode }.getOrNull() ?: return
        val canSkipFlow = runCatching { _canSkipNext }.getOrNull() ?: return
        val controller = runCatching { mediaController }.getOrNull()
        val repeatAll = repeatFlow.value == Player.REPEAT_MODE_ALL
        val hasManualNext = manualQueue.isNotEmpty() && manualQueueIndex in 0 until manualQueue.lastIndex
        val hasProviderNext = providerQueue.isNotEmpty() && providerQueueIndex in 0 until providerQueue.lastIndex
        val hasControllerNext = controller?.hasNextMediaItem() == true
        canSkipFlow.value = repeatAll || hasManualNext || hasProviderNext || hasControllerNext
    }
    fun skipToNext() {
        mediaController?.seekToNextMediaItem()
    }

    /** Reinicia la canción actual o salta a la anterior, como en los reproductores clásicos. */
    fun skipToPrevious() {
        if (playingUserQueueEntry) {
            returnToContextCurrent()
            return
        }
        val controller = mediaController ?: return
        if (manualQueue.isNotEmpty()) {
            if (manualQueueIndex > 0 && controller.currentPosition <= 3_000L) {
                controller.seekToPreviousMediaItem()
            } else {
                seekTo(0L)
            }
            return
        }
        if (providerQueue.isNotEmpty()) {
            if (providerQueueIndex > 0 && controller.currentPosition <= 3_000L) {
                controller.seekToPreviousMediaItem()
            } else {
                seekTo(0L)
            }
            return
        }
        controller.seekToPrevious()
    }

    /**
     * Salta a la canción anterior sin la heurística de reinicio; es lo que
     * espera el gesto de deslizar hacia la derecha en el mini reproductor.
     */
    fun skipToPreviousSong() {
        if (playingUserQueueEntry) {
            returnToContextCurrent()
            return
        }
        mediaController?.seekToPreviousMediaItem()
    }

    /**
     * Salta por posición dentro del contexto, conservando las canciones
     * pendientes en "A continuación" inmediatamente después de [index].
     */
    fun playContextQueueAt(index: Int) {
        val wasPlayingUserQueue = playingUserQueueEntry
        val interruptedContext = queueResumePoint
        leaveUserQueueForContextSelection()
        when {
            manualQueue.isNotEmpty() -> {
                if (index !in manualQueue.indices) return
                rememberContextForPendingUserQueue(QueueResumePoint.Mixed(index))
                playManualQueueAt(index)
            }
            providerQueue.isNotEmpty() -> {
                if (index !in providerQueue.indices) return
                rememberContextForPendingUserQueue(QueueResumePoint.Provider(index))
                playProviderQueueAt(index)
            }
            else -> {
                val contextSongs = if (wasPlayingUserQueue) {
                    (interruptedContext as? QueueResumePoint.Local)?.songs ?: queue
                } else {
                    queue
                }
                if (index !in contextSongs.indices) return
                val controller = mediaController ?: return
                queue = contextSongs
                _queueSongs.value = contextSongs
                _queueCurrentIndex.value = index
                rememberContextForPendingUserQueue(QueueResumePoint.Local(contextSongs.toList(), index))
                applyControllerRepeatMode()
                if (userQueue.isNotEmpty() || wasPlayingUserQueue) {
                    val items = buildTimelineWithUserQueue(contextSongs.map { it.toMediaItem() }, index)
                    controller.shuffleModeEnabled = false
                    controller.setMediaItems(items, index, 0L)
                    controller.prepare()
                } else {
                    controller.seekTo(index, 0L)
                }
                controller.play()
                refreshNeighbors()
            }
        }
    }

    private fun leaveUserQueueForContextSelection() {
        if (!playingUserQueueEntry) return
        val activeId = activeUserQueueEntry?.id
        if (activeId != null) {
            mediaController?.let { removeTimelineItemsByUserIds(it, setOf(activeId)) }
        }
        playingUserQueueEntry = false
        activeUserQueueEntry = null
        queueResumePoint = null
        applyControllerRepeatMode()
    }

    private fun rememberContextForPendingUserQueue(point: QueueResumePoint?) {
        queueResumePoint = if (userQueue.isNotEmpty() || playingUserQueueEntry) point else null
    }

    fun playQueuedSong(song: Song) {
        if (manualQueue.isNotEmpty()) {
            val index = manualQueue.indexOfFirst { it.song.id == song.id }
            if (index >= 0) {
                playContextQueueAt(index)
                return
            }
        }
        if (providerQueue.isNotEmpty()) {
            val index = providerQueue.indexOfFirst { it.asSong().id == song.id }
            if (index >= 0) {
                playContextQueueAt(index)
                return
            }
        }
        playSong(song)
    }

    fun addSongToQueue(song: Song) = enqueueUserTrack(ManualEntry.Local(song), playNext = false)

    fun playSongNext(song: Song) = enqueueUserTrack(ManualEntry.Local(song), playNext = true)

    fun addProviderTrackToQueue(track: ProviderTrack) =
        enqueueUserTrack(ManualEntry.Remote(track, localUriFor(track)), playNext = false)

    fun playProviderTrackNext(track: ProviderTrack) =
        enqueueUserTrack(ManualEntry.Remote(track, localUriFor(track)), playNext = true)

    fun addPlaylistTrackToQueue(track: PlaylistTrack) {
        manualEntryFor(track)?.let { enqueueUserTrack(it, playNext = false) }
    }

    fun playPlaylistTrackNext(track: PlaylistTrack) {
        manualEntryFor(track)?.let { enqueueUserTrack(it, playNext = true) }
    }

    /** Encola una playlist completa, en el orden en que se está viendo. */
    fun addPlaylistTracksToQueue(tracks: List<PlaylistTrack>) {
        enqueueUserTracks(tracks.mapNotNull(::manualEntryFor), playNext = false)
    }

    /** Mete una playlist completa justo después de la canción actual. */
    fun playPlaylistTracksNext(tracks: List<PlaylistTrack>) {
        enqueueUserTracks(tracks.mapNotNull(::manualEntryFor), playNext = true)
    }

    private fun enqueueUserTrack(entry: ManualEntry, playNext: Boolean) {
        enqueueUserTracks(listOf(entry), playNext)
    }

    private fun enqueueUserTracks(entries: List<ManualEntry>, playNext: Boolean) {
        if (entries.isEmpty()) return
        if (userQueue.isEmpty() && !playingUserQueueEntry) {
            queueResumePoint = captureQueueResumePoint()
        }
        val previousSize = userQueue.size
        val items = entries.map { UserQueueEntry(entry = it) }
        userQueue = if (playNext) items + userQueue else userQueue + items

        mediaController?.let { controller ->
            if (controller.mediaItemCount == 0) {
                controller.shuffleModeEnabled = false
                controller.setMediaItems(items.map { it.toMediaItem() })
                controller.prepare()
            } else {
                // Si el controlador tenía shuffle nativo en una lista local,
                // lo fijamos antes de insertar entradas prioritarias para que
                // reproduzca exactamente la cola manual a continuación.
                if (controller.shuffleModeEnabled) {
                    controller.shuffleModeEnabled = false
                }
                val currentIdx = controller.currentMediaItemIndex.coerceAtLeast(0)
                val insertPos = if (playNext) {
                    (currentIdx + 1).coerceAtMost(controller.mediaItemCount)
                } else {
                    (currentIdx + previousSize + 1).coerceAtMost(controller.mediaItemCount)
                }
                controller.addMediaItems(insertPos, items.map { it.toMediaItem() })
            }
        }

        publishUserQueue()
        applyRepeatForPendingUserQueue()
        refreshNeighbors()
    }

    fun removeFromUserQueue(id: String) {
        userQueue = userQueue.filterNot { it.id == id }
        mediaController?.let { removeTimelineItemsByUserIds(it, setOf(id)) }
        publishUserQueue()
        if (userQueue.isEmpty() && !playingUserQueueEntry) {
            queueResumePoint = null
            applyControllerRepeatMode()
        }
        refreshNeighbors()
    }

    fun moveUserQueueItem(id: String, targetIndex: Int) {
        val fromIndex = userQueue.indexOfFirst { it.id == id }
        if (fromIndex < 0 || userQueue.isEmpty()) return
        val toIndex = targetIndex.coerceIn(userQueue.indices)
        if (fromIndex == toIndex) return
        val updated = userQueue.toMutableList()
        val item = updated.removeAt(fromIndex)
        updated.add(toIndex, item)
        userQueue = updated

        mediaController?.let { controller ->
            val currentIdx = controller.currentMediaItemIndex.coerceAtLeast(0)
            val fromMediaIdx = (0 until controller.mediaItemCount).firstOrNull { idx ->
                controller.getMediaItemAt(idx).mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID) == id
            }
            if (fromMediaIdx != null) {
                val toMediaIdx = (currentIdx + 1 + toIndex).coerceIn(0, controller.mediaItemCount - 1)
                if (fromMediaIdx != toMediaIdx) {
                    controller.moveMediaItem(fromMediaIdx, toMediaIdx)
                }
            }
        }

        publishUserQueue()
        refreshNeighbors()
    }

    fun moveUserQueueItemBy(id: String, delta: Int) {
        if (delta == 0) return
        val fromIndex = userQueue.indexOfFirst { it.id == id }
        if (fromIndex < 0) return
        moveUserQueueItem(id, (fromIndex + delta).coerceIn(userQueue.indices))
    }

    private fun <T> List<T>.moved(from: Int, to: Int): List<T> =
        toMutableList().apply { add(to, removeAt(from)) }

    private fun ManualEntry.mediaId(): String = track?.id ?: song.id.toString()

    private fun moveControllerMediaItem(fromMediaId: String, toMediaId: String) {
        val controller = mediaController ?: return
        if (fromMediaId == toMediaId) return
        val from = (0 until controller.mediaItemCount)
            .firstOrNull { controller.getMediaItemAt(it).mediaId == fromMediaId } ?: return
        val to = (0 until controller.mediaItemCount)
            .firstOrNull { controller.getMediaItemAt(it).mediaId == toMediaId } ?: return
        if (from != to) controller.moveMediaItem(from, to)
    }

    /**
     * Reordena una canción del contexto "A continuación" y mueve también su
     * elemento en el timeline de ExoPlayer para que suene en el nuevo orden.
     */
    fun moveContextQueueItem(songId: Long, targetIndex: Int) {
        when {
            manualQueue.isNotEmpty() -> {
                val from = manualQueue.indexOfFirst { it.song.id == songId }
                if (from < 0) return
                val to = targetIndex.coerceIn(manualQueue.indices)
                if (from == to) return
                val currentSongId = manualQueue.getOrNull(manualQueueIndex)?.song?.id
                val moving = manualQueue[from]
                val updated = manualQueue.moved(from, to)
                manualQueue = updated
                manualQueueIndex = currentSongId
                    ?.let { id -> updated.indexOfFirst { it.song.id == id } }
                    ?.takeIf { it >= 0 }
                    ?: manualQueueIndex
                manualQueueOriginalOrder = manualQueueOriginalOrder?.let { original ->
                    val originalFrom = original.indexOfFirst { it.song.id == moving.song.id }
                    val originalTo = original.indexOfFirst { it.song.id == updated[to].song.id }
                    if (originalFrom >= 0 && originalTo >= 0) {
                        original.moved(originalFrom, originalTo)
                    } else {
                        original
                    }
                }
                queue = updated.map { it.song }
                _queueSongs.value = queue
                _queueCurrentIndex.value = manualQueueIndex
                moveControllerMediaItem(moving.mediaId(), updated[to].mediaId())
                refreshNeighbors()
            }

            providerQueue.isNotEmpty() -> {
                val from = providerQueue.indexOfFirst { it.asSong().id == songId }
                if (from < 0) return
                val to = targetIndex.coerceIn(providerQueue.indices)
                if (from == to) return
                val currentSongId = providerQueue.getOrNull(providerQueueIndex)?.asSong()?.id
                val moving = providerQueue[from]
                val updated = providerQueue.moved(from, to)
                providerQueue = updated
                providerQueueIndex = currentSongId
                    ?.let { id -> updated.indexOfFirst { it.asSong().id == id } }
                    ?.takeIf { it >= 0 }
                    ?: providerQueueIndex
                providerQueueOriginalOrder = providerQueueOriginalOrder?.let { original ->
                    val originalFrom = original.indexOfFirst { it.key() == moving.key() }
                    val originalTo = original.indexOfFirst { it.key() == updated[to].key() }
                    if (originalFrom >= 0 && originalTo >= 0) {
                        original.moved(originalFrom, originalTo)
                    } else {
                        original
                    }
                }
                queue = updated.map { it.asSong() }
                _queueSongs.value = queue
                _queueCurrentIndex.value = providerQueueIndex
                moveControllerMediaItem(moving.id, updated[to].id)
                refreshNeighbors()
            }

            else -> {
                val from = queue.indexOfFirst { it.id == songId }
                if (from < 0) return
                val to = targetIndex.coerceIn(queue.indices)
                if (from == to) return
                val currentSongId = queue.getOrNull(_queueCurrentIndex.value)?.id
                val updated = queue.moved(from, to)
                queue = updated
                _queueSongs.value = queue
                _queueCurrentIndex.value = currentSongId
                    ?.let { id -> updated.indexOfFirst { it.id == id } }
                    ?.takeIf { it >= 0 }
                    ?: _queueCurrentIndex.value
                localQueueOriginalOrder = localQueueOriginalOrder?.let { original ->
                    val originalFrom = original.indexOfFirst { it.id == songId }
                    val originalTo = original.indexOfFirst { it.id == updated[to].id }
                    if (originalFrom >= 0 && originalTo >= 0) {
                        original.moved(originalFrom, originalTo)
                    } else {
                        original
                    }
                }
                moveControllerMediaItem(songId.toString(), updated[to].id.toString())
                refreshNeighbors()
            }
        }
    }

    fun clearUserQueue() {
        val idsToRemove = userQueue.map { it.id }.toSet()
        userQueue = emptyList()
        mediaController?.let { removeTimelineItemsByUserIds(it, idsToRemove) }
        publishUserQueue()
        if (!playingUserQueueEntry) {
            queueResumePoint = null
            applyControllerRepeatMode()
        }
        refreshNeighbors()
    }

    fun playUserQueueItem(id: String) {
        val index = userQueue.indexOfFirst { it.id == id }
        if (index < 0) return
        val selected = userQueue[index]
        val skippedIds = userQueue.take(index).map { it.id }.toSet()
        val previousActiveId = activeUserQueueEntry?.id
        userQueue = userQueue.drop(index + 1)
        playingUserQueueEntry = true
        activeUserQueueEntry = selected
        if (queueResumePoint == null) queueResumePoint = captureQueueResumePoint()
        publishUserQueue()
        applyRepeatForUserQueueEntry()

        mediaController?.let { controller ->
            val toRemove = buildSet {
                addAll(skippedIds)
                if (previousActiveId != null && previousActiveId != id) add(previousActiveId)
            }
            removeTimelineItemsByUserIds(controller, toRemove)
            val targetIdx = (0 until controller.mediaItemCount).firstOrNull { idx ->
                controller.getMediaItemAt(idx).mediaMetadata.extras?.getString(EXTRA_USER_QUEUE_ID) == id
            }
            if (targetIdx != null) {
                controller.seekTo(targetIdx, 0L)
                controller.play()
            } else {
                controller.setMediaItem(selected.toMediaItem())
                controller.prepare()
                controller.play()
            }
        }
    }

    private fun publishUserQueue() {
        _upNextQueue.value = userQueue.map { QueueUiItem(it.id, it.song) }
    }

    private fun captureQueueResumePoint(): QueueResumePoint? {
        if (manualQueue.isNotEmpty() && manualQueueIndex in manualQueue.indices) {
            return QueueResumePoint.Mixed(manualQueueIndex)
        }
        if (providerQueue.isNotEmpty() && providerQueueIndex in providerQueue.indices) {
            return QueueResumePoint.Provider(providerQueueIndex)
        }
        _providerTrack.value?.let { return QueueResumePoint.SingleProvider(it) }
        val song = _currentSong.value ?: return null
        val index = _queueCurrentIndex.value.takeIf { it in queue.indices }
            ?: queue.indexOfLast { it.id == song.id }
        return if (index >= 0) QueueResumePoint.Local(queue.toList(), index) else null
    }

    /**
     * Cuando hay canciones pendientes en `userQueue` y Repeat All está activo,
     * ExoPlayer usa Repeat Off temporalmente para no saltar las inserciones;
     * en cuanto se consumen todas las inserciones, vuelve al Repeat Mode elegido.
     */
    private fun controllerRepeatMode(): Int = when {
        _repeatMode.value == Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ONE
        (playingUserQueueEntry || userQueue.isNotEmpty()) &&
                _repeatMode.value == Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_OFF
        else -> _repeatMode.value
    }

    private fun applyControllerRepeatMode() {
        mediaController?.repeatMode = controllerRepeatMode()
    }

    private fun applyRepeatForUserQueueEntry() = applyControllerRepeatMode()

    private fun applyRepeatForPendingUserQueue() = applyControllerRepeatMode()

    private fun returnToContextCurrent() {
        val resume = queueResumePoint
        if (resume == null) {
            mediaController?.seekTo(0L)
            return
        }
        val active = activeUserQueueEntry
        val controller = mediaController ?: return
        if (active != null) {
            // Reinsertamos la canción manual justo después del punto de retorno
            // en el timeline para que vuelva a sonar a continuación.
            userQueue = listOf(active) + userQueue
            publishUserQueue()
        }
        playingUserQueueEntry = false
        activeUserQueueEntry = null
        controller.repeatMode = controllerRepeatMode()

        when (resume) {
            is QueueResumePoint.Mixed -> playManualQueueAt(resume.index)
            is QueueResumePoint.Provider -> playProviderQueueAt(resume.index)
            is QueueResumePoint.SingleProvider -> playProviderTrack(resume.track)
            is QueueResumePoint.Local -> {
                if (resume.index in resume.songs.indices) {
                    queue = resume.songs
                    _queueSongs.value = queue
                    _queueCurrentIndex.value = resume.index
                    val items = buildTimelineWithUserQueue(
                        queue.map { it.toMediaItem() },
                        resume.index,
                    )
                    controller.shuffleModeEnabled = false
                    controller.setMediaItems(items, resume.index, 0L)
                    controller.prepare()
                    controller.play()
                }
            }
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.let { controller ->
            controller.seekTo(positionMs.coerceAtLeast(0L))
            refreshProgress()
                        refreshSkipAvailability()
        }
    }

    fun toggleShuffle() {
        applyShuffleState(!_shuffleEnabled.value)
    }

    private fun applyShuffleState(enabled: Boolean) {
        val controller = mediaController ?: return
        _shuffleEnabled.value = enabled

        if (manualQueue.isNotEmpty()) {
            controller.shuffleModeEnabled = false
            if (enabled) {
                if (manualQueueOriginalOrder == null && manualQueueIndex < manualQueue.lastIndex) {
                    manualQueueOriginalOrder = manualQueue.toList()
                }
                val split = (manualQueueIndex + 1).coerceIn(0, manualQueue.size)
                manualQueue = manualQueue.take(split) + manualQueue.drop(split).shuffled()
            } else {
                val original = manualQueueOriginalOrder
                if (original != null) {
                    val current = manualQueue.getOrNull(manualQueueIndex)
                    val restoredIndex = current?.let { entry ->
                        original.indexOfFirst { it === entry }
                    } ?: manualQueueIndex
                    manualQueue = original
                    manualQueueIndex = restoredIndex.takeIf { it >= 0 }
                        ?.coerceIn(original.indices) ?: manualQueueIndex.coerceIn(original.indices)
                }
                manualQueueOriginalOrder = null
            }
            queue = manualQueue.map { it.song }
            _queueSongs.value = queue
            _queueCurrentIndex.value = manualQueueIndex
            if (queueResumePoint is QueueResumePoint.Mixed) {
                queueResumePoint = QueueResumePoint.Mixed(manualQueueIndex)
            }
            replaceUpcomingContextInController(
                controller,
                manualQueue.drop(manualQueueIndex + 1).map { it.toMediaItem() },
            )
            refreshNeighbors()
            return
        }

        if (providerQueue.isNotEmpty()) {
            controller.shuffleModeEnabled = false
            if (enabled) {
                if (providerQueueOriginalOrder == null && providerQueueIndex < providerQueue.lastIndex) {
                    providerQueueOriginalOrder = providerQueue.toList()
                }
                val split = (providerQueueIndex + 1).coerceIn(0, providerQueue.size)
                providerQueue = providerQueue.take(split) + providerQueue.drop(split).shuffled()
            } else {
                val original = providerQueueOriginalOrder
                if (original != null) {
                    val current = providerQueue.getOrNull(providerQueueIndex)
                    val restoredIndex = current?.let { track ->
                        original.indexOfFirst { it === track }
                    } ?: providerQueueIndex
                    providerQueue = original
                    providerQueueIndex = restoredIndex.takeIf { it >= 0 }
                        ?.coerceIn(original.indices) ?: providerQueueIndex.coerceIn(original.indices)
                }
                providerQueueOriginalOrder = null
            }
            queue = providerQueue.map { it.asSong() }
            _queueSongs.value = queue
            _queueCurrentIndex.value = providerQueueIndex
            if (queueResumePoint is QueueResumePoint.Provider) {
                queueResumePoint = QueueResumePoint.Provider(providerQueueIndex)
            }
            replaceUpcomingContextInController(
                controller,
                providerQueue.drop(providerQueueIndex + 1).map { it.toResolvableMediaItem() },
            )
            refreshNeighbors()
            return
        }

        if (userQueue.isEmpty() && !playingUserQueueEntry) {
            controller.shuffleModeEnabled = enabled
        } else {
            controller.shuffleModeEnabled = false
            val currentIdx = _queueCurrentIndex.value.coerceAtLeast(0)
            if (enabled) {
                if (localQueueOriginalOrder == null && currentIdx < queue.lastIndex) {
                    localQueueOriginalOrder = queue.toList()
                }
                val split = (currentIdx + 1).coerceIn(0, queue.size)
                queue = queue.take(split) + queue.drop(split).shuffled()
            } else {
                val original = localQueueOriginalOrder
                if (original != null) {
                    val current = queue.getOrNull(currentIdx)
                    val restoredIndex = current?.let { song ->
                        original.indexOfFirst { it.id == song.id }
                    } ?: currentIdx
                    queue = original
                    _queueCurrentIndex.value = restoredIndex.coerceIn(original.indices)
                }
                localQueueOriginalOrder = null
            }
            _queueSongs.value = queue
            replaceUpcomingContextInController(
                controller,
                queue.drop(_queueCurrentIndex.value + 1).map { it.toMediaItem() },
            )
        }
        refreshNeighbors()
    }

    /**
     * Sustituye las pistas de contexto posteriores a `userQueue` sin cortar la
     * canción actual ni tocar las inserciones manuales pendientes.
     */
    private fun replaceUpcomingContextInController(
        controller: MediaController,
        newUpcomingContext: List<MediaItem>,
    ) {
        if (controller.mediaItemCount == 0) return
        val currentIdx = controller.currentMediaItemIndex.coerceAtLeast(0)
        val replaceStart = (currentIdx + 1 + userQueue.size).coerceAtMost(controller.mediaItemCount)
        controller.replaceMediaItems(replaceStart, controller.mediaItemCount, newUpcomingContext)
    }

    fun cycleRepeat() {
        val controller = mediaController ?: return
        val selectedMode = when (_repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        _repeatMode.value = selectedMode
        controller.repeatMode = controllerRepeatMode()
    }

    private fun refreshProgress()
                         {
        val controller = mediaController ?: return
        val duration = controller.duration.coerceAtLeast(0L)
        val basePosition = controller.currentPosition.coerceAtLeast(0L)
        val mix = _mixVisualState.value

        val effectivePosition = if (mix.active) {
            (basePosition + mix.elapsedMs).coerceAtMost(
                if (duration > 0L) duration else Long.MAX_VALUE
            )
        } else {
            basePosition
        }

        _progress.value = PlaybackProgress(
            positionMs = effectivePosition,
            durationMs = duration,
        )
    }

    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                refreshProgress()
                        refreshSkipAvailability()
                syncCurrentSong()
                val mixing = _mixVisualState.value.active
                val playing = mediaController?.isPlaying == true || mixing
                if (playing && ++ticks >= 10) {
                    ticks = 0
                    savePlaybackState()
                }
                delay(
                    when {
                        mixing -> 32L
                        playing -> 500L
                        else -> 1500L
                    },
                )
            }
        }
    }

    private fun syncCurrentSong() {
        val controller = mediaController ?: return
        val mediaItem = controller.currentMediaItem
        reconcileProviderFor(mediaItem)
        val playing = songOf(mediaItem) ?: return
        if (_currentSong.value?.id == playing.id) return
        publishSong(playing)
        refreshNeighbors()
    }

    /**
     * Ajusta el estado de vídeo al entrar en una pista.
     *
     * Mantiene la pantalla completa entre canciones: si la intención sigue
     * activa y la nueva pista puede tener vídeo, el estado pasa a `Loading`
     * (la UI no sale) y ExoPlayer lo sube a `Active` cuando llega el flujo.
     */
    private fun syncVideoStateFor(mediaItem: MediaItem?) {
        if (!videoRequested) {
            _videoModeState.value = VideoModeState.AudioOnly
            return
        }
        val candidateId = videoCandidateIdOf(mediaItem)
        val track = providerTrackFor(mediaItem) ?: _providerTrack.value
        val lookupActive = videoSearchJob?.isActive == true &&
                track != null &&
                videoLookupTrackId == track.id
        // Con el vídeo pedido la reproducción va al stream remoto (incluso si
        // la canción está descargada), así que una copia local no impide el
        // vídeo: la búsqueda automática sustituirá su URI por el candidato.
        val canHaveVideo = track != null &&
                track.providerId == "ytmusic" &&
                if (candidateId != null) {
                    !VideoPlaybackIntent.isSuppressed(candidateId)
                } else {
                    !VideoPlaybackIntent.isSuppressed(track.id)
                }
        val keepActive = candidateId != null &&
                canHaveVideo &&
                activeVideoCandidateId == candidateId &&
                _videoModeState.value is VideoModeState.Active
        _videoModeState.value = when {
            keepActive -> VideoModeState.Active
            lookupActive || canHaveVideo -> VideoModeState.Loading
            else -> VideoModeState.AudioOnly
        }
    }

    private fun reconcileProviderFor(mediaItem: MediaItem?) {
        if (mediaItem == null) return
        val provider = providerTrackFor(mediaItem)
        if (provider != null) {
            _providerTrack.value = provider
            ArtworkRepository.rememberArtwork(provider.asSong(), provider.artworkUrl)
            return
        }
        if (songById(mediaItem.mediaId) != null) _providerTrack.value = null
    }

    /** La ficha de proveedor que corresponde a [mediaItem], si la hay. */
    private fun providerTrackFor(mediaItem: MediaItem?): ProviderTrack? {
        if (mediaItem == null) return null
        val mediaId = mediaItem.mediaId
        val numericId = mediaId.toLongOrNull()
        val extraProviderId = mediaItem.mediaMetadata.extras?.getString(EXTRA_PROVIDER_ID)
        val matchesId: (ProviderTrack) -> Boolean = { track ->
            (extraProviderId == null || track.providerId == extraProviderId) &&
                    (track.id == mediaId || track.asSong().id.toString() == mediaId)
        }

        _providerTrack.value?.takeIf(matchesId)?.let { return it }
        activeUserQueueEntry?.entry?.track?.takeIf(matchesId)?.let { return it }
        userQueue.firstNotNullOfOrNull { it.entry.track?.takeIf(matchesId) }?.let { return it }
        providerQueue.getOrNull(providerQueueIndex)?.takeIf(matchesId)?.let { return it }
        providerQueue.firstOrNull(matchesId)?.let { return it }
        manualQueue.getOrNull(manualQueueIndex)?.track?.takeIf(matchesId)?.let { return it }
        manualQueue.firstNotNullOfOrNull { it.track?.takeIf(matchesId) }?.let { return it }

        // Si el MediaItem viaja desde PlaybackService con EXTRA_PROVIDER_ID tras
        // recrear la Activity, reconstruimos su ProviderTrack con sus metadatos.
        if (!extraProviderId.isNullOrBlank() && mediaId.isNotBlank()) {
            val metadata = mediaItem.mediaMetadata
            val title = metadata.title?.toString()?.trim().orEmpty()
            if (title.isNotEmpty()) {
                return ProviderTrack(
                    id = mediaId,
                    title = title,
                    artist = metadata.artist?.toString().orEmpty(),
                    album = metadata.albumTitle?.toString().orEmpty(),
                    durationMs = metadata.durationMs ?: 0L,
                    artworkUrl = metadata.artworkUri?.toString(),
                    providerId = extraProviderId,
                )
            }
        }

        val saved = prefs.lastProviderTrack
        if (saved != null &&
            (numericId == null || numericId < 0L) &&
            matchesId(saved)
        ) {
            return saved
        }
        if (numericId != null && numericId > 0L) return null

        val metadata = mediaItem.mediaMetadata
        val title = metadata.title?.toString()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val artist = metadata.artist?.toString()?.trim().orEmpty()
        val candidates = buildList {
            _providerTrack.value?.let(::add)
            addAll(providerQueue)
            if (numericId == null) saved?.let(::add)
        }
        return candidates.firstOrNull { track ->
            track.title.equals(title, ignoreCase = true) &&
                    (track.artist.isBlank() || artist.isBlank() ||
                            track.artist.equals(artist, ignoreCase = true))
        }
    }

    private fun songOf(mediaItem: MediaItem?): Song? {
        if (mediaItem == null) return null
        val extraProviderId = mediaItem.mediaMetadata.extras?.getString(EXTRA_PROVIDER_ID)
        if (extraProviderId != null) {
            providerTrackFor(mediaItem)?.let { return it.asSong() }
        }
        val id = mediaItem.mediaId.toLongOrNull()
        if (id != null) {
            queue.firstOrNull { it.id == id }?.let { return it }
            songById(mediaItem.mediaId)?.let { return it }
        }
        providerTrackFor(mediaItem)?.let { return it.asSong() }
        return songFromMediaItem(mediaItem)
    }

    private fun songFromMediaItem(mediaItem: MediaItem?): Song? {
        if (mediaItem == null) return null
        val metadata = mediaItem.mediaMetadata
        val title = metadata.title?.toString()?.trim().orEmpty()
        if (title.isEmpty()) return null
        val localUri = mediaItem.localConfiguration?.uri
        val contentUri = when (localUri?.scheme?.lowercase()) {
            "content", "file", "android.resource" -> localUri
            else -> Uri.EMPTY
        }
        val id = mediaItem.mediaId.toLongOrNull()
            ?: (-kotlin.math.abs(mediaItem.mediaId.hashCode().toLong()) - 1L)
        return Song(
            id = id,
            title = title,
            artist = metadata.artist?.toString().orEmpty(),
            album = metadata.albumTitle?.toString().orEmpty(),
            duration = metadata.durationMs ?: 0L,
            contentUri = contentUri,
            albumArtUri = metadata.artworkUri,
            folder = "",
            systemSound = false,
        )
    }

    private fun mediaItemMatchesSong(mediaItem: MediaItem, song: Song): Boolean {
        if (mediaItem.mediaId.toLongOrNull() == song.id) return true
        providerTrackFor(mediaItem)?.asSong()?.id?.let { return it == song.id }
        return songFromMediaItem(mediaItem)?.id == song.id
    }

    private fun refreshNotificationArtwork(song: Song) {
        val controller = mediaController ?: return
        val item = controller.currentMediaItem ?: return
        if (!mediaItemMatchesSong(item, song)) return
        if (item.mediaMetadata.artworkData != null) return

        notificationArtworkJob?.cancel()
        notificationArtworkJob = viewModelScope.launch {
            val bytes = runCatching {
                ArtworkRepository.notificationArtwork(appContext, song)
            }.getOrNull() ?: return@launch
            if (_currentSong.value?.id != song.id) return@launch

            val currentController = mediaController ?: return@launch
            val currentItem = currentController.currentMediaItem ?: return@launch
            if (!mediaItemMatchesSong(currentItem, song)) return@launch
            if (currentItem.mediaMetadata.artworkData != null) return@launch

            val metadata = currentItem.mediaMetadata.buildUpon()
                .setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                .build()
            val updated = currentItem.buildUpon()
                .setMediaMetadata(metadata)
                .build()
            runCatching {
                currentController.replaceMediaItem(
                    currentController.currentMediaItemIndex,
                    updated,
                )
            }
        }
    }

    private fun Song.toMediaItem(userQueueId: String? = null): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri)
            .setIsBrowsable(false)
            .setIsPlayable(true)
        if (duration > 0L) metadata.setDurationMs(duration)
        if (userQueueId != null) {
            metadata.setExtras(Bundle().apply { putString(EXTRA_USER_QUEUE_ID, userQueueId) })
        }
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(metadata.build())
            .build()
    }

    override fun onCleared() {
        super.onCleared()
        savePlaybackState()
        networkCallback?.let { callback ->
            runCatching {
                appContext.getSystemService(ConnectivityManager::class.java)
                    ?.unregisterNetworkCallback(callback)
            }
        }
        networkCallback = null
        progressJob?.cancel()
        releaseController()
    }

    private fun releaseController() {
        val future = controllerFuture
        if (future != null && !future.isDone) {
            MediaController.releaseFuture(future)
        } else {
            runCatching { mediaController?.release() }
        }
        controllerFuture = null
        mediaController = null
    }
}
