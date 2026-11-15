package com.liora.android.ui.viewmodel

import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.liora.android.data.cache.PlaybackCache
import com.liora.android.data.cache.ProviderHomeDiskCache
import com.liora.android.data.cache.ProviderCollectionDiskCache
import com.liora.android.data.art.ArtworkRepository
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
import com.liora.android.data.lyrics.LyricsTranslationProgress
import com.liora.android.data.lyrics.LyricsTranslationRepository
import com.liora.android.data.model.AudioFolder
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.LyricsAttribution
import com.liora.android.data.model.LyricsResult
import com.liora.android.data.model.Song
import com.liora.android.data.model.toAudioFolders
import com.liora.android.data.model.withTranslation
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistCoverStore
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.extensions.ExtensionsService
import com.liora.android.extensions.session.CapturedSession
import com.liora.android.extensions.session.WebLoginRequest
import com.liora.android.extensions.session.WebSessionMode
import com.liora.android.extensions.audio.ProviderSourceRegistry
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderHomeFeed
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.extensions.model.ProviderSearchPage
import com.liora.android.extensions.model.ProviderSearchResult
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.youtube.YoutubeResolver
import com.liora.android.data.repository.MediaRepository
import com.liora.android.service.DownloadService
import com.liora.android.service.PlaybackService
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.File
import java.text.Normalizer
import java.util.Locale

sealed class UiState {
    object Loading : UiState()
    data class Success(val songs: List<Song>) : UiState()
    data class Error(val message: String) : UiState()
}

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
 * La ficha de un álbum o una lista que se ha abierto desde la búsqueda.
 *
 * La cabecera se pinta en cuanto se toca la tarjeta; las pistas llegan
 * después, para que la pantalla no espere a YouTube con la portada a medias.
 */
data class ProviderCollectionPage(
    val collection: ProviderCollection,
    val tracks: List<ProviderTrack> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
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

/** Lo que se espera entre teclas antes de buscar en los proveedores. */
private const val SEARCH_DEBOUNCE_MS = 320L

/** Lo que se espera entre teclas antes de pedir sugerencias. */
private const val SUGGEST_DEBOUNCE_MS = 180L
/** ID reservado para el espejo local de «Me gusta» (la lista remota sigue siendo VLLM). */
private const val LIORA_LIKED_PLAYLIST_ID = "liora-liked-songs"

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
        registerNetworkMonitor()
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
            _storedLyricsCount.value = runCatching { lyricsRepository.storedCount() }.getOrDefault(0)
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

    /** En qué punto está la traducción de la letra actual. */
    private val _lyricsTranslation = MutableStateFlow<LyricsTranslationState>(LyricsTranslationState.Idle)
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

    /**
     * El catálogo de Inicio de YouTube Music.
     *
     * Es independiente de la biblioteca local: si la extensión de YouTube
     * Music no está instalada, la lista queda vacía y el Inicio sigue
     * enseñando las canciones del teléfono.
     */
    private val _homeShelves = MutableStateFlow<List<ProviderHomeShelf>>(emptyList())
    val homeShelves: StateFlow<List<ProviderHomeShelf>> = _homeShelves.asStateFlow()

    private val _homeLoading = MutableStateFlow(false)
    val homeLoading: StateFlow<Boolean> = _homeLoading.asStateFlow()

    /** Se está pidiendo la página siguiente del Inicio. */
    private val _homeLoadingMore = MutableStateFlow(false)
    val homeLoadingMore: StateFlow<Boolean> = _homeLoadingMore.asStateFlow()

    private var homeContinuation: String? = null
    private var homeLoaded = false
    private var homeJob: Job? = null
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

    /** La letra tal como la trae la fuente, sin traducir. */
    private var lyricsOriginal: List<LyricLine> = emptyList()

    /** La letra traducida, si la hay; vacía mientras no la haya. */
    private var lyricsTranslated: List<LyricLine> = emptyList()

    /** Si la letra que se ve es la traducida. */
    private val _lyricsTranslationVisible = MutableStateFlow(false)
    val lyricsTranslationVisible: StateFlow<Boolean> = _lyricsTranslationVisible.asStateFlow()

    init {
        // Cada pista nueva dispara su propia búsqueda; el identificador es la
        // clave, de modo que volver a colgarle las letras no la busca otra vez.
        // collectLatest cancela la búsqueda anterior si el usuario salta de
        // canción antes de que termine.
        viewModelScope.launch {
            _currentSong
                .distinctUntilChangedBy { it?.id }
                .collectLatest { song ->
                    // La búsqueda anterior se ha cancelado: el cartel de
                    // "buscando" se limpia antes de empezar con la nueva.
                    _lyricsLoading.value = false
                    // Y con ella la traducción que estuviera en marcha: su
                    // resultado ya no valdría para otra canción.
                    translationJob?.cancel()
                    translationJob = null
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

                    // Las letras viajan con la pista: si ya están guardadas con
                    // ella aparecen al instante, sin buscar nada y sin el
                    // "Buscando letras…" de por medio.
                    val stored = runCatching { lyricsRepository.storedLyrics(song) }
                        .getOrNull()
                    if (stored != null) {
                        publishLyrics(song, stored)
                        return@collectLatest
                    }

                    _lyricsLoading.value = true
                    val result = runCatching { lyricsRepository.findLyrics(song) }
                        .getOrDefault(LyricsResult())
                    // La cancelación solo se nota en los puntos de espera: si
                    // mientras tanto sonó otra canción, este resultado es de
                    // la anterior y no se publica.
                    if (_currentSong.value?.id != song.id) return@collectLatest
                    publishLyrics(song, result)
                    _lyricsLoading.value = false
                    // La letra recién guardada cuenta para Ajustes.
                    refreshStoredLyricsCount()
                }
        }
    }

    /**
     * Las letras ya resueltas de cada pista, para que la canción vaya siempre
     * con las suyas. Es el espejo en memoria de lo que está guardado en disco.
     */
    private val lyricsBySong = mutableMapOf<Long, LyricsResult>()

    /**
     * Publica las letras de la pista y se las cuelga encima: a partir de aquí
     * la canción ya lleva las suyas y no hay que volver a buscarlas.
     */
    private fun publishLyrics(song: Song, result: LyricsResult) {
        // Las letras se guardan siempre —sirven para cuando vuelva a sonar—,
        // pero solo se publican si la canción sigue siendo la que suena: un
        // resultado tardío de la anterior no puede sustituir a la actual.
        lyricsBySong[song.id] = result
        if (_currentSong.value?.id != song.id) return
        lyricsOriginal = result.lines
        lyricsTranslated = result.lines.withTranslationText()
        _lyrics.value = result.lines
        _lyricsAttribution.value = result.attribution
        _currentSong.value = song.copy(lyrics = result)
    }

    /**
     * Las líneas con la traducción puesta, si la hay. El original se sustituye
     * por la traducción, con su mismo ritmo.
     *
     * Si ninguna línea trae traducción, la lista queda vacía: así se sabe que
     * todavía no hay traducción que enseñar (y hay que pedirla).
     */
    private fun List<LyricLine>.withTranslationText(): List<LyricLine> {
        if (none { !it.translation.isNullOrBlank() }) return emptyList()
        return map { line ->
            val text = line.translation
            if (text.isNullOrBlank()) line else line.withTranslation(text)
        }
    }

    /**
     * Publica la canción que suena, con sus letras encima si ya las tiene: el
     * reproductor va devolviendo la pista sin ellas y hay que volver a
     * colgárselas.
     */
    /** Registra cambios reales de pista, incluidos los saltos automáticos de cola. */
    private fun recordPlaybackHistory(mediaItem: MediaItem?) {
        if (mediaItem == null) return
        val song = songOf(mediaItem) ?: return
        val provider = _providerTrack.value
        val playedAt = System.currentTimeMillis()
        // La clave identifica una reproducción concreta, no solo la canción:
        // volver a escuchar un tema debe crear otra entrada en el historial.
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

    private fun publishSong(song: Song?) {
        _currentSong.value = song?.let { current ->
            lyricsBySong[current.id]?.let { current.copy(lyrics = it) } ?: current
        }
        if (song != null && playingUserQueueEntry && song.id != activeUserQueueEntry?.song?.id) {
            // Una selección explícita desde otra pantalla sustituye el contexto
            // que se había interrumpido, pero conserva las inserciones pendientes.
            playingUserQueueEntry = false
            activeUserQueueEntry = null
            queueResumePoint = null
        }
        if (song != null && !playingUserQueueEntry) {
            val contextIndex = when {
                manualQueue.isNotEmpty() -> manualQueueIndex
                providerQueue.isNotEmpty() -> providerQueueIndex
                (mediaController?.currentMediaItemIndex ?: -1) in queue.indices ->
                    mediaController?.currentMediaItemIndex ?: -1
                else -> queue.indexOfLast { it.id == song.id }
            }
            if (contextIndex >= 0) _queueCurrentIndex.value = contextIndex
            // Al cambiar de contexto con canciones pendientes, el punto de
            // retorno debe seguir a la nueva selección, no al álbum anterior.
            if (userQueue.isNotEmpty()) queueResumePoint = captureQueueResumePoint()
        }
        if (song != null) refreshNotificationArtwork(song)
    }

    /**
     * Traduce la letra de la canción que suena, con el servicio de Unison.
     *
     * Si la fuente ya trajo traducción, esa se muestra tal cual y aquí no hay
     * nada que hacer. Si no, se le pide la traducción al servicio: la letra
     * original no se toca —la traducción se pega a su línea y los tiempos
     * quedan como estaban— y si el servicio falla, la letra se queda como
     * estaba y se enseña el error.
     */
    fun requestLyricsTranslation() {
        val song = _currentSong.value ?: return
        val lines = lyricsOriginal
        if (lines.isEmpty()) return
        // Si la fuente ya la tradujo, esa es la traducción.
        if (lines.any { !it.translation.isNullOrBlank() }) return

        Log.i("LioraTraduce", "Petición de traducción para ${song.title}")
        translationJob?.cancel()
        translationJob = viewModelScope.launch {
            val target = prefs.lyricsTranslationLanguage
            val outcome = runCatching {
                translationRepository.translate(song, lines, target) { progress ->
                    _lyricsTranslation.value = when (progress) {
                        is LyricsTranslationProgress.Translating ->
                            LyricsTranslationState.Translating(progress.done, progress.total)
                    }
                }
            }
            // Si mientras tanto sonó otra canción, este resultado no vale.
            if (_currentSong.value?.id != song.id) return@launch
            outcome
                .onSuccess { translated ->
                    // La traducción se cuelga de la línea original, que no se
                    // toca: en la letra guardada conviven las dos.
                    val withTranslation = lines.zip(translated) { line, text ->
                        if (text.isBlank()) line else line.copy(translation = text)
                    }
                    lyricsOriginal = withTranslation
                    lyricsTranslated = withTranslation.withTranslationText()
                    lyricsBySong[song.id] = lyricsBySong[song.id]
                        ?.copy(lines = withTranslation)
                        ?: LyricsResult(lines = withTranslation)
                    _lyricsTranslationVisible.value = true
                    _lyrics.value = lyricsTranslated
                    _lyricsTranslation.value = LyricsTranslationState.Idle

                    // Y se guarda con la pista: la traducción viaja dentro de la
                    // letra y la próxima vez está aunque no haya conexión.
                    runCatching {
                        lyricsRepository.saveLyrics(
                            song = song,
                            result = LyricsResult(
                                lines = withTranslation,
                                attribution = _lyricsAttribution.value,
                            ),
                        )
                    }
                }
                .onFailure { error ->
                    // La letra original se queda: un fallo nunca la borra.
                    _lyricsTranslation.value = LyricsTranslationState.Idle
                    _translationError.value = translationErrorMessage(error)
                }
        }
    }

    /**
     * El motivo de un fallo, en cristiano: lo que dice el servicio viene con
     * códigos y en inglés, así que se traduce a lo que pasó.
     */
    private fun translationErrorMessage(error: Throwable): String {
        val reason = error.message.orEmpty()
        return when {
            reason.isBlank() -> "No se pudo traducir la letra."
            else -> reason
        }
    }

    /**
     * Enseña la letra traducida u original.
     *
     * Cuando se pide la traducción y todavía no la hay, se traduce en el
     * teléfono: el original se retira en cuanto llega la traducción.
     */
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
        // La fuente ya trajo traducción: se usa esa.
        if (lyricsOriginal.any { !it.translation.isNullOrBlank() }) {
            lyricsTranslated = lyricsOriginal.withTranslationText()
            _lyricsTranslationVisible.value = true
            _lyrics.value = lyricsTranslated
            return
        }
        // Si no, se traduce aquí mismo.
        requestLyricsTranslation()
    }

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    /** Estado local de la acción Me gusta para la pista actual de YouTube Music. */
    private val _currentYoutubeLiked = MutableStateFlow(false)
    val currentYoutubeLiked: StateFlow<Boolean> = _currentYoutubeLiked.asStateFlow()
    private val _youtubeLikeBusy = MutableStateFlow(false)
    val youtubeLikeBusy: StateFlow<Boolean> = _youtubeLikeBusy.asStateFlow()
    private var youtubePlaybackTrackingJob: Job? = null
    private var trackedYoutubeVideoId: String? = null
    private var trackedYoutubeSessionKey: String? = null
    private var trackedYoutubeCpn: String? = null
    private var trackedYoutubeLastReportedPositionMs: Long = 0L
    private var youtubePlaybackStartSent = false

    /**
     * Lo que el usuario quiere oír, más allá de lo que suena ahora mismo.
     *
     * Mientras el reproductor carga, [isPlaying] es false aunque la canción
     * vaya a sonar: el botón tiene que mirar aquí, o una pausa se convertiría
     * en un "play" y la música seguiría sonando.
     */
    private val _playWhenReady = MutableStateFlow(false)
    val playWhenReady: StateFlow<Boolean> = _playWhenReady.asStateFlow()

    /** Cola de reproducción actual, en el mismo orden que el reproductor. */
    private var queue: List<Song> = emptyList()

    /**
     * La lista de pistas de un proveedor que se está recorriendo.
     *
     * Media3 solo tiene cargada la pista actual: las URL de YouTube caducan y
     * resolverlas todas de golpe retrasaría el play. Cuando termina una, el
     * ViewModel resuelve la siguiente con la lista que guarda aquí.
     */
    private var providerQueue: List<ProviderTrack> = emptyList()
    private var providerQueueIndex = -1

    /**
     * Identificador de la última petición de pista de proveedor.
     *
     * Resolver una URL tarda; si el usuario salta de canción mientras tanto,
     * la respuesta vieja no puede pisar la nueva.
     */
    private var providerRequestId = 0

    /** Evita avanzar dos veces si el reproductor repite el aviso de fin. */
    private var providerEndedIndex = -1

    /**
     * Una pista de una cola armada a mano.
     *
     * Las playlists de Liora pueden mezclar archivos del teléfono con pistas
     * de YouTube Music. Media3 solo carga una pista de proveedor cada vez, así
     * que la lista vive aquí y este ViewModel va entregando cada pista al
     * reproductor cuando le toca.
     */
    private sealed class ManualEntry {
        abstract val song: Song

        /** La pista de proveedor, si la entrada viene del catálogo. */
        abstract val track: ProviderTrack?

        /** El archivo local que se puede usar ya, si existe. */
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

    /**
     * La playlist mixta en curso, con su orden completo y la pista actual.
     *
     * Mientras no esté vacía, "siguiente", "anterior" y el avance automático
     * la recorren en lugar de preguntarle la cola a Media3.
     */
    private var manualQueue: List<ManualEntry> = emptyList()
    private var manualQueueIndex = -1

    /** Evita avanzar dos veces en la playlist mixta al terminar una pista. */
    private var manualEndedIndex = -1

    /** Olvida la playlist mixta: las reproducciones normales no la arrastran. */
    private fun clearManualQueue() {
        manualQueue = emptyList()
        manualQueueIndex = -1
        manualEndedIndex = -1
        manualQueueOriginalOrder = null
    }

    /** Posición y duración de la pista actual, para la barra de progreso. */
    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** Canciones vecinas en la cola; el mini reproductor las asoma al deslizar. */
    private val _neighbors = MutableStateFlow(QueueNeighbors())
    val neighbors: StateFlow<QueueNeighbors> = _neighbors.asStateFlow()

    /** Cola completa tal como está cargada en el reproductor (panel "Cola"). */
    private val _queueSongs = MutableStateFlow<List<Song>>(emptyList())
    val queueSongs: StateFlow<List<Song>> = _queueSongs.asStateFlow()

    /** Cola manual separada del álbum/playlist para conservar el contexto original. */
    private val _upNextQueue = MutableStateFlow<List<QueueUiItem>>(emptyList())
    val upNextQueue: StateFlow<List<QueueUiItem>> = _upNextQueue.asStateFlow()

    /** Índice de la canción del contexto; permanece estable mientras suena una inserción manual. */
    private val _queueCurrentIndex = MutableStateFlow(-1)
    val queueCurrentIndex: StateFlow<Int> = _queueCurrentIndex.asStateFlow()

    /** Modo aleatorio del reproductor, espejo del controlador. */
    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    /** Modo de repetición del reproductor (Player.REPEAT_MODE_*). */
    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private var progressJob: Job? = null

    /** La portada que se está preparando para la notificación actual. */
    private var notificationArtworkJob: Job? = null

    private var mediaController: MediaController? = null

    /** Conexión en marcha (o ya hecha) con el servicio de reproducción. */
    private var controllerFuture: ListenableFuture<MediaController>? = null

    /** Mientras no se haya intentado volver a la sesión anterior. */
    private var restorePending = true

    /** Evita guardar el estado a medias mientras se restaura la sesión. */
    private var restoring = false

    /** Verdadero cuando las extensiones ya están cargadas y pueden resolver. */
    private var providersReady = false

    /**
     * MainActivity avisa cuando las extensiones han terminado de cargar.
     *
     * La restauración de una pista de YouTube necesita el proveedor, así que
     * no se puede intentar antes aunque el reproductor ya esté conectado.
     */
    fun onExtensionsLoaded() {
        providersReady = true
        restorePlaybackIfPossible()
        loadProviderHome()
    }

    /**
     * Carga el catálogo de Inicio de YouTube Music.
     *
     * Se puede llamar varias veces (al volver a la pantalla o al tirar para
     * refrescar); [force] evita repetir la petición si ya está cargado.
     */
    fun loadProviderHome(force: Boolean = false) {
        if (homeJob?.isActive == true) return
        if (!force && homeLoaded && _homeShelves.value.isNotEmpty()) return
        homeJob = viewModelScope.launch {
            var cached: ProviderHomeDiskCache.Snapshot? = null
            if (!force && _homeShelves.value.isEmpty()) {
                cached = runCatching {
                    withContext(Dispatchers.IO) { providerHomeDiskCache.read() }
                }.getOrNull()
                if (cached != null && cached.shelves.isNotEmpty()) {
                    _homeShelves.value = cached.shelves
                    // Los tokens de paginación pueden caducar; solo se reutilizan
                    // cuando el snapshot todavía está dentro de su TTL.
                    homeContinuation = cached.continuation.takeIf { cached.isFresh }
                    homeLoaded = true
                }
                if (cached?.isFresh == true && cached.shelves.isNotEmpty()) {
                    _homeLoading.value = false
                    return@launch
                }
            }

            // Si hay datos viejos se siguen mostrando mientras se actualizan.
            _homeLoading.value = _homeShelves.value.isEmpty()
            try {
                val feed = runCatching { extensions.providers.homeFeed() }.getOrNull()
                if (!isActive) return@launch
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
            _homeLoadingMore.value = true
            try {
                val feed = runCatching { extensions.providers.homeFeedMore(token) }.getOrNull()
                    ?: return@launch
                if (!isActive) return@launch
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
                    // Evita pedir repetidamente un token que ya no entrega páginas,
                    // y persiste ese estado para no revivir el token al reiniciar.
                    homeContinuation = null
                    withContext(Dispatchers.IO) {
                        providerHomeDiskCache.write(_homeShelves.value, null)
                    }
                }
            } finally {
                if (isActive) _homeLoadingMore.value = false
            }
        }
    }

    /**
     * Reproduce una tarjeta del Inicio.
     *
     * Si es una pista, se reproduce como una cola de una sola entrada (igual
     * que BitChord: tocar una tarjeta no encola la estantería entera). Si es
     * un artista o una categoría, se abre su ficha de navegación; si es un
     * álbum o una lista, su ficha de colección.
     */
    fun openHomeItem(item: ProviderHomeItem) {
        item.track?.let {
            playProviderTrack(it)
            return
        }
        val collection = item.collection ?: return
        when (collection.kind) {
            ProviderCollectionKind.ARTIST, ProviderCollectionKind.CATEGORY ->
                openHomeBrowse(collection)
            else -> openProviderCollection(collection)
        }
    }

    /**
     * Abre la ficha de navegación de un artista o una categoría.
     *
     * Las estanterías tardan un instante; mientras llegan se enseña el título
     * con la carga, y si falla se queda el aviso en la propia ficha.
     */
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

    fun initializeMediaController(context: Context) {
        // Solo se conecta una vez: si la pantalla se recrea, la conexión que ya
        // está en marcha sirve igual.
        if (controllerFuture != null) return

        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            // El campo se asigna ANTES de usar el controlador: dentro del
            // apply() todavía sería null y la restauración saldría sin hacer nada.
            val controller = future.get()
            mediaController = controller
            controller.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) {
                    _isPlaying.value = playing
                    if (playing) startYoutubePlaybackTracking() else finishYoutubePlaybackTracking()
                    // Pausa o reanudación: el momento exacto que interesa guardar.
                    savePlaybackState()

                    /*
                     * La posición y la pausa van en el mismo par de estado.
                     * Sin esto, al pausar en medio de una palabra la letra
                     * puede reaccionar a una posición de hace hasta 500 ms
                     * (el último poll del ticker): reloj hacia atrás, la
                     * palabra pierde su color, y con el siguiente poll
                     * (1.5 s en pausa) lo recupera. Se ve como el
                     * parpadeo "desaparece y aparece".
                     */
                    refreshProgress()
                }

                /**
                 * Cambia la intención de sonar: el botón tiene que mirar aquí
                 * y no en el estado, porque entre carga y carga hay un rato
                 * en el que la música todavía no suena pero va a sonar.
                 */
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    _playWhenReady.value = playWhenReady
                    // Al parar de verdad o llegar al final no queda nada sonando.
                    if (!playWhenReady) _isPlaying.value = false
                }

                /** Se dispara al cambiar de pista (automático o manual). */
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    finishYoutubePlaybackTracking()
                    trackedYoutubeVideoId = null
                    trackedYoutubeSessionKey = null
                    trackedYoutubeCpn = null
                    trackedYoutubeLastReportedPositionMs = 0L
                    youtubePlaybackStartSent = false
                    _currentYoutubeLiked.value = false
                    reconcileProviderFor(mediaItem)
                    // Mantiene el índice de la cola local al día cuando Media3
                    // avanza solo dentro de la playlist.
                    if (!playingUserQueueEntry && manualQueue.isEmpty() && providerQueue.isEmpty()) {
                        val localId = mediaItem?.mediaId?.toLongOrNull()
                        val localIndex = queue.indexOfFirst { it.id == localId }
                        if (localIndex >= 0) _queueCurrentIndex.value = localIndex
                    }
                    recordPlaybackHistory(mediaItem)
                    refreshYoutubeLikeState(_providerTrack.value)
                    if (_isPlaying.value) startYoutubePlaybackTracking()
                    publishSong(songOf(mediaItem))
                    refreshProgress()
                    refreshNeighbors()
                    savePlaybackState()
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_ENDED) {
                        finishYoutubePlaybackTracking()
                        _isPlaying.value = false
                        _playWhenReady.value = false
                        mediaController?.pause()
                        refreshProgress()
                        savePlaybackState()
                        // Las inserciones manuales tienen prioridad sobre el álbum/lista.
                        if (playingUserQueueEntry) {
                            if (!startNextUserQueueEntry()) resumeContextAfterUserQueue()
                            return
                        }
                        if (startNextUserQueueEntry()) return
                        // La playlist mixta se recorre a mano: al terminar una
                        // pista se entra en la siguiente, sea local o remota.
                        val manualIndex = manualQueueIndex
                        if (manualQueue.isNotEmpty() &&
                            manualIndex in manualQueue.indices &&
                            manualEndedIndex != manualIndex
                        ) {
                            manualEndedIndex = manualIndex
                            when {
                                manualIndex < manualQueue.lastIndex -> playManualQueueAt(manualIndex + 1)
                                _repeatMode.value == Player.REPEAT_MODE_ALL -> playManualQueueAt(0)
                            }
                            return
                        }
                        // Media3 solo tiene una pista de proveedor cargada:
                        // el avance y Repeat All los gestiona el ViewModel.
                        val endedIndex = providerQueueIndex
                        if (providerQueue.isNotEmpty() &&
                            endedIndex in providerQueue.indices &&
                            providerEndedIndex != endedIndex
                        ) {
                            providerEndedIndex = endedIndex
                            when {
                                endedIndex < providerQueue.lastIndex -> playProviderQueueAt(endedIndex + 1)
                                _repeatMode.value == Player.REPEAT_MODE_ALL -> playProviderQueueAt(0)
                            }
                        }

                        // Último recurso para la cola local: a veces Media3 se
                        // queda con una sola pista cargada (por ejemplo al
                        // cambiar a la versión en streaming o al restaurar la
                        // sesión). Al terminar esa pista no debe quedarse en
                        // pausa: se sigue por la cola guardada.
                        val endedMediaId = mediaController
                            ?.currentMediaItem
                            ?.mediaId
                            ?.toLongOrNull()
                        val localIndex = queue.indexOfFirst { it.id == endedMediaId }
                        if (localIndex >= 0 && localIndex < queue.lastIndex) {
                            val nextIndex = localIndex + 1
                            _queueCurrentIndex.value = nextIndex
                            mediaController?.let { active ->
                                active.setMediaItems(
                                    queue.map { it.toMediaItem() },
                                    nextIndex,
                                    0L,
                                )
                                active.prepare()
                                active.play()
                            }
                        }
                    }
                }

                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                    _shuffleEnabled.value = shuffleModeEnabled
                }

                override fun onRepeatModeChanged(repeatMode: Int) {
                    // Mientras hay inserciones manuales, Media3 usa Repeat Off
                    // para que no las salte. Conservamos aparte la preferencia
                    // real del usuario y la restauramos al volver al contexto.
                    if (!playingUserQueueEntry &&
                        userQueue.isEmpty() &&
                        manualQueue.isEmpty() &&
                        providerQueue.isEmpty()
                    ) {
                        _repeatMode.value = repeatMode
                    }
                }
            })
            _shuffleEnabled.value = controller.shuffleModeEnabled
            _repeatMode.value = controller.repeatMode
            _playWhenReady.value = controller.playWhenReady
            _isPlaying.value = controller.isPlaying
            adoptRunningSession()
            reconcileProviderFor(controller.currentMediaItem)
            publishSong(songOf(controller.currentMediaItem))
            refreshProgress()
            refreshNeighbors()
            startProgressTicker()
            restorePlaybackIfPossible()
        }, MoreExecutors.directExecutor())
    }

    /**
     * Si el servicio ya venía sonando (la actividad se recreó pero el proceso
     * sobrevivió), reconstruye la cola para que la interfaz sepa qué suena.
     */
    private fun adoptRunningSession() {
        val controller = mediaController ?: return
        if (queue.isNotEmpty() || controller.mediaItemCount == 0) return

        val current = controller.currentMediaItem

        // Cola local normal: cada mediaId es el id de MediaStore. Se mira
        // primero para no confundir una canción del teléfono con una pista
        // de proveedor que casualmente tenga el mismo identificador.
        queue = (0 until controller.mediaItemCount)
            .mapNotNull { index -> songById(controller.getMediaItemAt(index).mediaId) }
        _queueSongs.value = queue
        if (queue.isNotEmpty()) return

        // La sesión viva puede ser una pista de YouTube: su mediaId no es un
        // número y la ficha no está en la biblioteca local. Se recupera del
        // último estado guardado y, si estaba sonando un álbum, también su
        // cola para que siga avanzando al terminar la pista actual.
        val saved = prefs.lastProviderTrack
        if (saved != null && providerMatchesItem(saved, current)) {
            val savedQueue = prefs.lastProviderQueue
            val queueIndex = savedQueue.indexOfFirst { it.key() == saved.key() }
            if (savedQueue.isNotEmpty() && queueIndex >= 0) {
                providerQueue = savedQueue
                providerQueueIndex = queueIndex
                providerQueueOriginalOrder = null
                queue = savedQueue.map { it.asSong() }
            } else {
                providerQueue = emptyList()
                providerQueueIndex = -1
                providerQueueOriginalOrder = null
                queue = listOf(saved.asSong())
            }
            _queueSongs.value = queue
            _providerTrack.value = saved
            ArtworkRepository.rememberArtwork(saved.asSong(), saved.artworkUrl)
            publishSong(saved.asSong())
            return
        }

        // Último recurso: la sesión puede venir de una versión anterior, de
        // una pista descargada o de un proveedor ya desinstalado. Los
        // metadatos del MediaItem bastan para que la barra siga mostrando lo
        // que suena en vez de desaparecer.
        val fallback = songFromMediaItem(current) ?: return
        queue = listOf(fallback)
        _queueSongs.value = queue
        publishSong(fallback)
    }

    /**
     * Vuelve donde se quedó la última sesión: la misma canción, la misma
     * posición y el mismo estado (si sonaba, sigue; si estaba en pausa,
     * espera al usuario). Solo actúa una vez, con controlador y biblioteca
     * listos, y nunca si ya hay algo cargado en el reproductor.
     */
    private fun restorePlaybackIfPossible() {
        if (!restorePending) return
        val controller = mediaController ?: return

        // Con música ya cargada (sesión viva) no se toca nada: adoptRunningSession
        // ya se encargó de reconstruir lo que la interfaz necesita.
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
            // La barra puede enseñar ya la ficha guardada mientras las
            // extensiones terminan de cargar. Así no desaparece al reabrir la
            // app aunque la red o el proveedor tarden.
            previewSavedProvider(savedProvider)
            // La pista de YouTube necesita sus proveedores cargados para
            // resolver una URL nueva, aunque sea un archivo ya descargado.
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

        // Se restaura la cola que estaba sonando, no la biblioteca entera: si
        // el usuario dejó una playlist, al volver debe seguir esa playlist.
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
        controller.setMediaItems(restoreQueue.map { it.toMediaItem() }, startIndex, prefs.lastPositionMs)
        controller.prepare()
        if (prefs.lastPlaying) controller.play()
        restoring = false
        refreshNeighbors()
    }

    /**
     * Vuelve a una pista de YouTube tal como estaba.
     *
     * La URL del CDN caduca, pero la ficha de la canción no: se resuelve una
     * fuente nueva y se entra directamente en la posición guardada. Si el
     * archivo ya está descargado se usa ese, sin pedir nada a la red.
     */
    private fun restoreProviderPlayback(track: ProviderTrack) {
        providerRequestId++
        viewModelScope.launch {
            restoring = true
            try {
                val saved = prefs.downloadedTracks().firstOrNull { file ->
                    file.keys().any { it in track.keys() }
                }
                val localUri = saved?.playbackUri()
                val song = track.asSong().copy(contentUri = localUri ?: Uri.EMPTY)

                // Recupera la lista de proveedor si la pista forma parte de
                // ella: al terminar esta canción, el álbum debe continuar.
                val savedQueue = prefs.lastProviderQueue
                val queueIndex = savedQueue.indexOfFirst { it.key() == track.key() }
                if (savedQueue.isNotEmpty() && queueIndex >= 0) {
                    providerQueue = savedQueue
                    providerQueueIndex = queueIndex
                    providerQueueOriginalOrder = null
                    queue = savedQueue.map { it.asSong() }
                } else {
                    providerQueue = emptyList()
                    providerQueueIndex = -1
                    providerQueueOriginalOrder = null
                    queue = listOf(song)
                }
                _queueSongs.value = queue
                _providerTrack.value = track
                ArtworkRepository.rememberArtwork(song, track.artworkUrl)
                // Se publica antes de resolver la URL: si el proveedor no
                // responde, la barra conserva la última ficha conocida.
                publishSong(song)
                refreshNeighbors()

                val item = if (localUri != null) {
                    song.toMediaItem()
                } else {
                    val source = runCatching { extensions.providers.audioSource(track.id, providerId = track.providerId) }.getOrNull()
                    if (source == null || source.isExpired()) {
                        Log.i("LioraExt", "No se pudo restaurar la fuente de ${track.id}")
                        return@launch
                    }
                    val resolved = runCatching { extensions.audio.resolve(source) }.getOrNull()
                        ?: return@launch
                    extensions.audio.toMediaItem(
                        resolved,
                        track.id,
                        track.title,
                        track.artist,
                        track.album,
                        track.durationMs,
                        track.artworkUrl?.let(Uri::parse),
                    )
                }

                mediaController?.let { controller ->
                    controller.setMediaItem(item, prefs.lastPositionMs.coerceAtLeast(0L))
                    controller.prepare()
                    if (prefs.lastPlaying) controller.play()
                }
            } finally {
                restoring = false
            }
        }
    }

    /**
     * Deja la ficha guardada en la barra sin tocar el reproductor.
     *
     * Solo actúa cuando no hay ya una canción publicada: la restauración real
     * la sustituirá por la misma pista cuando el proveedor esté listo.
     */
    private fun previewSavedProvider(track: ProviderTrack) {
        if (_currentSong.value != null) return
        val song = track.asSong()
        if (queue.isEmpty()) {
            queue = listOf(song)
            _queueSongs.value = queue
        }
        _providerTrack.value = track
        ArtworkRepository.rememberArtwork(song, track.artworkUrl)
        publishSong(song)
        refreshNeighbors()
    }

    /**
     * Vuelve a la playlist mixta tal como estaba.
     *
     * Solo se vuelve a cargar la pista que sonaba: las demás están en la cola
     * manual y se resolverán cuando les toque. Si esa pista es un archivo (o
     * una descarga), se puede restaurar de inmediato; si es un stream de
     * proveedor, hay que esperar a que las extensiones estén listas.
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

        restoring = true
        manualQueue = entries
        manualQueueIndex = index
        manualQueueOriginalOrder = null
        manualEndedIndex = -1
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

        val localUri = entry.localUri
        if (localUri != null) {
            restorePending = false
            val parsed = runCatching { Uri.parse(localUri) }.getOrNull()
            if (parsed != null && parsed != Uri.EMPTY) {
                controller.setMediaItem(entry.song.toMediaItem(), prefs.lastPositionMs)
                controller.prepare()
                if (prefs.lastPlaying) controller.play()
            }
            restoring = false
            return
        }

        // Un stream necesita el proveedor; mientras tanto la barra ya muestra
        // la pista guardada y la restauración se reintenta al cargar.
        val track = entry.track ?: run {
            restorePending = false
            restoring = false
            return
        }
        if (!providersReady) return

        restorePending = false
        viewModelScope.launch {
            try {
                val source = runCatching { extensions.providers.audioSource(track.id, providerId = track.providerId) }.getOrNull()
                if (source == null || source.isExpired()) {
                    Log.i("LioraExt", "No se pudo restaurar la fuente de ${track.id}")
                    return@launch
                }
                val resolved = runCatching { extensions.audio.resolve(source) }.getOrNull()
                    ?: return@launch
                val item = extensions.audio.toMediaItem(
                    resolved,
                    track.id,
                    track.title,
                    track.artist,
                    track.album,
                    track.durationMs,
                    track.artworkUrl?.let(Uri::parse),
                )
                mediaController?.let { active ->
                    active.setMediaItem(item, prefs.lastPositionMs)
                    active.prepare()
                    if (prefs.lastPlaying) active.play()
                }
            } finally {
                restoring = false
            }
        }
    }

    /** Guarda canción, posición y estado para la próxima vez que se abra Liora. */
    private fun savePlaybackState() {
        if (restoring || playingUserQueueEntry) return
        val controller = mediaController ?: return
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
        // Se guarda el orden real de la cola, no solo la canción actual.
        val queueIds = queue.map { it.id }
        val queueIndex = queue.indexOfFirst { it.id == id }
            .takeIf { it >= 0 }
            ?: _queueCurrentIndex.value
        prefs.savePlayback(
            songId = id,
            positionMs = position,
            playing = playing,
            queue = queueIds,
            queueIndex = queueIndex,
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
        // La cola manual siempre ocupa el siguiente turno, antes del contexto.
        if (userQueue.isNotEmpty()) {
            val previous = when {
                manualQueue.isNotEmpty() -> manualQueue.getOrNull(manualQueueIndex - 1)?.song
                providerQueue.isNotEmpty() -> providerQueue.getOrNull(providerQueueIndex - 1)?.asSong()
                else -> null
            }
            _neighbors.value = QueueNeighbors(previous = previous, next = userQueue.first().song)
            return
        }
        // Mientras suena una inserción, el contexto queda congelado en el punto
        // donde se interrumpió; no debe mostrar la propia pista como siguiente.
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
        // La playlist mixta también se recorre a mano: el panel debe enseñar
        // la lista entera aunque Media3 solo tenga cargada la pista actual.
        if (manualQueue.isNotEmpty() && manualQueueIndex in manualQueue.indices) {
            _neighbors.value = QueueNeighbors(
                previous = manualQueue.getOrNull(manualQueueIndex - 1)?.song,
                next = manualQueue.getOrNull(manualQueueIndex + 1)?.song,
            )
            return
        }
        // Las listas de proveedor se recorren a mano: Media3 solo tiene
        // cargada la pista actual, pero el panel debe enseñar la lista entera.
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

                // MediaStore se verifica en segundo plano. La UI ya puede usar
                // el snapshot anterior mientras aparecen altas/bajas recientes.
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
                    Log.w("LioraLibraryCache", "No se pudo actualizar MediaStore; se conserva la caché", error)
                }
            }
        }
    }

    /**
     * Vuelve a leer el teléfono ("Leer carpetas"): aparecen los audios nuevos,
     * se recalcula la lista de carpetas y se respetan las exclusiones guardadas.
     * [onDone] recibe (carpetas, canciones visibles); -1 si la lectura falló.
     */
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

    /** Muestra u oculta una carpeta; la decisión queda guardada. */
    fun setFolderExcluded(folder: String, excluded: Boolean) {
        val updated = _excludedFolders.value.toMutableSet().apply {
            if (excluded) add(folder) else remove(folder)
        }
        _excludedFolders.value = updated
        prefs.excludedFolders = updated
        publishSongs()
    }

    /** Activa o desactiva el filtro de sonidos del sistema; queda guardado. */
    fun setFilterSystemSounds(filter: Boolean) {
        prefs.filterSystemSounds = filter
        _filterSystemSounds.value = filter
        publishSongs()
    }

    /** Guarda el ajuste de audio espacial y actualiza el estado de Ajustes. */
    fun setSpatialAudio(enabled: Boolean) {
        prefs.spatialAudio = enabled
        _spatialAudio.value = enabled
    }

    /** Guarda AutoMix; el servicio escucha la preferencia y reacciona al momento. */
    fun setAutoMix(enabled: Boolean) {
        prefs.autoMix = enabled
        _autoMix.value = enabled
    }

    /** Cambia el máximo de la caché de reproducción y la recorta al momento. */
    fun setCacheMaxMb(maxMb: Int) {
        prefs.cacheMaxMb = maxMb
        _cacheMaxMb.value = maxMb
        viewModelScope.launch(Dispatchers.IO) {
            cache.trimTo(maxMb)
            _cacheBytes.value = cache.usageBytes()
        }
    }

    /** Aplica las carpetas excluidas y el filtro de sonidos, y publica todo. */
    private fun publishSongs() {
        val excluded = _excludedFolders.value
        val filterSystem = _filterSystemSounds.value
        _folders.value = allSongs.toAudioFolders()
        _uiState.value = UiState.Success(
            allSongs.filter { song ->
                song.folder !in excluded && (!filterSystem || !song.systemSound)
            },
        )
        // Lo que ya está en la biblioteca también cuenta como descargado: si el
        // usuario tenía la canción de antes, no se le vuelve a bajar.
        refreshDownloadedKeys()
        // La biblioteca ya está lista: si faltaba esto para volver a la última
        // sesión (controlador conectado antes que las canciones), se hace ya.
        restorePlaybackIfPossible()
    }

    /**
     * Reproduce [song] armando la cola con toda la lista visible, empezando por
     * la canción elegida. Así funcionan "siguiente", "anterior" y el avance
     * automático al terminar cada pista.
     */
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
        providerRequestId++
        clearManualQueue()
        applyControllerRepeatMode()
        publishSong(song)
        // Vuelve la musica local: se olvida la pista del proveedor y sus
        // cabeceras, que no tienen por que viajar a otra reproduccion.
        _providerTrack.value = null
        ProviderSourceRegistry.clear()

        mediaController?.let { controller ->
            controller.setMediaItems(songs.map { it.toMediaItem() }, startIndex, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
        // Y en segundo plano se busca la misma cancion en los proveedores
        // externos: si la hay, el reproductor ofrece el stream sin que haya
        // que buscar nada a mano.
        resolveStreamFor(song)
    }

    /**
     * Reproduce una lista concreta de canciones locales (un álbum, por
     * ejemplo), sin mezclarla con toda la biblioteca visible.
     */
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
        providerRequestId++
        clearManualQueue()
        applyControllerRepeatMode()
        publishSong(songs[startIndex])
        _providerTrack.value = null
        ProviderSourceRegistry.clear()
        mediaController?.let { controller ->
            controller.setMediaItems(songs.map { it.toMediaItem() }, startIndex, 0L)
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
        resolveStreamFor(startSong)
    }

    /**
     * Busca la canción local en los proveedores externos.
     *
     * Va en segundo plano: la musica local suena igual, y cuando el
     * proveedor encuentra la pista, la app tiene lista la fuente de streaming
     * para ofrecerla con un toque.
     */
    private fun resolveStreamFor(song: Song) {
        if (extensions.registry.all().none { it.enabled }) return
        viewModelScope.launch {
            val match = runCatching { extensions.providers.resolveSong(song) }.getOrNull()
            if (match != null) {
                _streamMatch.value = StreamMatch(song.id, match)
            }
        }
    }

    /** La pista que un proveedor externo tiene de una cancion local. */
    data class StreamMatch(val songId: Long, val track: ProviderTrack)

    private val _streamMatch = MutableStateFlow<StreamMatch?>(null)
    val streamMatch: StateFlow<StreamMatch?> = _streamMatch.asStateFlow()

    /**
     * Reproduce la versión en streaming de la canción que suena.
     *
     * Busca la pista en los proveedores (si aún no está) y, cuando la
     * encuentra, reproduce su fuente. Si el proveedor no la tiene, no se
     * cambia nada: sigue sonando el archivo local.
     */
    fun playStreamOf(song: Song) {
        providerRequestId++
        viewModelScope.launch {
            val match = _streamMatch.value?.takeIf { it.songId == song.id }?.track
                ?: runCatching { extensions.providers.resolveSong(song) }.getOrNull()
            if (match == null) return@launch
            val source = runCatching { extensions.providers.audioSource(match.id, providerId = match.providerId) }.getOrNull()
                ?: return@launch
            if (source.isExpired()) return@launch
            val resolved = runCatching { extensions.audio.resolve(source) }.getOrNull()
                ?: return@launch
            val item = extensions.audio.toMediaItem(
                resolved,
                match.id,
                match.title,
                match.artist,
                match.album,
                match.durationMs,
                match.artworkUrl?.let(Uri::parse),
            )
            val providerSong = match.asSong()
            leaveUserQueueForContextSelection()
            providerQueue = emptyList()
            providerQueueIndex = -1
            providerQueueOriginalOrder = null
            clearManualQueue()
            queue = listOf(providerSong)
            rememberContextForPendingUserQueue(QueueResumePoint.SingleProvider(match))
            applyControllerRepeatMode()
            _queueSongs.value = queue
            _queueCurrentIndex.value = 0
            _providerTrack.value = match
            ArtworkRepository.rememberArtwork(providerSong, match.artworkUrl)
            publishSong(providerSong)
            mediaController?.let { controller ->
                controller.setMediaItem(item)
                controller.prepare()
                controller.play()
            }
        }
    }

    /**
     * Reproduce una pista que viene de un proveedor externo.
     *
     * Se le pide al proveedor una fuente con la que se pueda reproducir y se
     * entrega a Media3, que ya es el motor de la app. Si el proveedor no
     * tiene esa pista, o su fuente caduca, no se reproduce nada: la app no
     * se inventa una canción que no está.
     */
    fun playProviderTrack(track: ProviderTrack) {
        leaveUserQueueForContextSelection()
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerEndedIndex = -1
        providerQueueOriginalOrder = null
        clearManualQueue()
        rememberContextForPendingUserQueue(QueueResumePoint.SingleProvider(track))
        applyControllerRepeatMode()
        playProviderTrackInternal(track)
    }

    /**
     * Reproduce una lista de proveedor desde [startIndex].
     *
     * Solo se resuelve la URL de la pista elegida. Las demás quedan en
     * [providerQueue] y se resuelven cuando toque, porque resolver todas por
     * adelantado retrasaría el primer sonido y muchas URL caducarían antes de
     * usarse.
     */
    fun playProviderQueue(tracks: List<ProviderTrack>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        leaveUserQueueForContextSelection()
        val index = startIndex.coerceIn(tracks.indices)
        providerQueue = tracks
        providerQueueIndex = index
        providerEndedIndex = -1
        providerQueueOriginalOrder = null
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
        refreshNeighbors()
        playProviderTrackInternal(tracks[index])
    }

    /** Salta a otra pista de la lista de proveedor ya cargada. */
    private fun playProviderQueueAt(index: Int) {
        val track = providerQueue.getOrNull(index) ?: return
        providerQueueIndex = index
        providerEndedIndex = -1
        _queueCurrentIndex.value = index
        applyControllerRepeatMode()
        playProviderTrackInternal(track)
        refreshNeighbors()
    }

    private fun playProviderTrackInternal(track: ProviderTrack) {
        val request = ++providerRequestId
        viewModelScope.launch {
            // Si ya está descargada, se reproduce el archivo local: no hace
            // falta resolver nada contra el proveedor.
            val saved = prefs.downloadedTracks().firstOrNull { file ->
                file.keys().any { it in track.keys() }
            }
            if (request != providerRequestId) return@launch
            val localUri = saved?.playbackUri()
            if (localUri != null) {
                val song = track.asSong().copy(contentUri = localUri)
                ensureQueueForProvider(song)
                _providerTrack.value = track
                ProviderSourceRegistry.clear()
                ArtworkRepository.rememberArtwork(song, track.artworkUrl)
                publishSong(song)
                mediaController?.let { controller ->
                    controller.setMediaItem(song.toMediaItem())
                    controller.prepare()
                    controller.play()
                }
                refreshNeighbors()
                return@launch
            }
            // Una lista de proveedor no puede cambiar a la versión local: la
            // cola se rompería y el botón siguiente no seguiría la lista.
            if (providerQueue.isEmpty()) {
                val localSong = allSongs.firstOrNull { song ->
                    song.title.equals(track.title, ignoreCase = true) &&
                        song.artist.equals(track.artist, ignoreCase = true)
                }
                if (localSong != null) {
                    playSong(localSong)
                    return@launch
                }
            }

            // La búsqueda ya trae título, artista, álbum y portada. No se
            // pide otra ficha antes de resolver: cada llamada extra retrasaba
            // el inicio de la canción.
            val meta = track
            val source = runCatching { extensions.providers.audioSource(meta.id, providerId = meta.providerId) }.getOrNull()
            if (request != providerRequestId) return@launch
            if (source == null) {
                Log.i("LioraExt", "El proveedor no tiene fuente para ${meta.id}")
                skipProviderAfterFailure(meta)
                return@launch
            }
            if (source.isExpired()) {
                Log.i("LioraExt", "La fuente de ${meta.id} ha caducado")
                skipProviderAfterFailure(meta)
                return@launch
            }
            val resolved = runCatching { extensions.audio.resolve(source) }.getOrNull()
            if (request != providerRequestId) return@launch
            if (resolved == null) {
                Log.i("LioraExt", "No se pudo preparar la fuente de ${meta.id}")
                skipProviderAfterFailure(meta)
                return@launch
            }
            val item = extensions.audio.toMediaItem(
                resolved,
                meta.id,
                meta.title,
                meta.artist,
                meta.album,
                meta.durationMs,
                meta.artworkUrl?.let(Uri::parse),
            )
            val song = meta.asSong()
            ensureQueueForProvider(song)
            // La pista que suena es la del proveedor: su titulo, su artista y
            // su duracion, con una identidad propia para no mezclarse con la
            // cancion local.
            _providerTrack.value = meta
            // La portada la da el proveedor: el reproductor y las listas
            // muestran la misma.
            ArtworkRepository.rememberArtwork(song, meta.artworkUrl)
            publishSong(song)
            mediaController?.let { controller ->
                controller.setMediaItem(item)
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
        }
    }

    /**
     * Si una pista de un álbum no se puede resolver, el álbum no se detiene:
     * se prueba la siguiente. Al final de la lista se deja de intentar.
     */
    private fun skipProviderAfterFailure(failed: ProviderTrack) {
        if (providerQueue.isEmpty()) return
        val failedIndex = providerQueue.indexOfFirst { it.key() == failed.key() }
        if (failedIndex < 0 || failedIndex != providerQueueIndex) return
        if (failedIndex < providerQueue.lastIndex) {
            playProviderQueueAt(failedIndex + 1)
        } else {
            _isPlaying.value = false
            refreshProgress()
        }
    }

    /** Ajusta la cola visible sin romper la lista de proveedor en curso. */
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

    /**
     * El servicio en el que se está iniciando sesión, si hay alguno.
     *
     * La pantalla de inicio lo usa para abrir la página de inicio de sesión.
     */
    private val _signingIn = MutableStateFlow<String?>(null)
    val signingIn: StateFlow<String?> = _signingIn.asStateFlow()

    /** Si hay sesión iniciada con YouTube. */
    private val _signedIn = MutableStateFlow(extensions.sessions.has("youtube"))
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    /** La foto de la cuenta con la que se ha iniciado sesión, si la hay. */
    private val _accountAvatarUri = MutableStateFlow(
        extensions.sessions.avatarUrl("youtube"),
    )
    val accountAvatarUri: StateFlow<String?> = _accountAvatarUri.asStateFlow()

    private val _youtubeMusicLibrary = MutableStateFlow(YoutubeMusicLibraryState())
    val youtubeMusicLibrary: StateFlow<YoutubeMusicLibraryState> =
        _youtubeMusicLibrary.asStateFlow()
    private var youtubeMusicLibraryJob: Job? = null

    /** Solicitud de login/cambio de canal que dibuja la capa global de la app. */
    private val _youtubeLoginRequest = MutableStateFlow<WebLoginRequest?>(null)
    val youtubeLoginRequest: StateFlow<WebLoginRequest?> = _youtubeLoginRequest.asStateFlow()

    /** La captura está validándose contra account_menu. */
    private val _youtubeLoginValidating = MutableStateFlow(false)
    val youtubeLoginValidating: StateFlow<Boolean> = _youtubeLoginValidating.asStateFlow()

    /** Error de la captura actual, visible junto al WebView. */
    private val _youtubeLoginError = MutableStateFlow<String?>(null)
    val youtubeLoginError: StateFlow<String?> = _youtubeLoginError.asStateFlow()

    /** Estado de las acciones de administración en Ajustes. */
    private val _youtubeAccountActionBusy = MutableStateFlow(false)
    val youtubeAccountActionBusy: StateFlow<Boolean> = _youtubeAccountActionBusy.asStateFlow()

    /** Mensaje de resultado de cambiar, actualizar o quitar una cuenta. */
    private val _youtubeAccountMessage = MutableStateFlow<String?>(null)
    val youtubeAccountMessage: StateFlow<String?> = _youtubeAccountMessage.asStateFlow()

    init {
        // La fuente de verdad es AccountManager. Esto mantiene el avatar y el
        // indicador de sesión sincronizados cuando cambia cuenta o canal.
        viewModelScope.launch {
            extensions.accounts.session.collect { session ->
                _signedIn.value = session?.isSignedIn == true
                _accountAvatarUri.value = session?.avatar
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

    /** Actualiza playlists, álbumes guardados y mixes de la cuenta activa. */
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
                        it.copy(loading = false, error = error.message ?: "No se pudo cargar la biblioteca de YouTube Music")
                    }
                }
            }
        }
    }

    /** Añade una cuenta de Google sin reutilizar la sesión del WebView anterior. */
    fun startYoutubeSignIn() {
        _youtubeLoginError.value = null
        viewModelScope.launch {
            runCatching { extensions.accounts.prepareNewLogin() }
                .onFailure { _youtubeLoginError.value = "No se pudo preparar el navegador: ${it.message}" }
                .onSuccess { _youtubeLoginRequest.value = WebLoginRequest(mode = WebSessionMode.SIGN_IN) }
        }
    }

    /** Abre el selector web después de instalar y confirmar la cookie de la cuenta elegida. */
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

    /** Cancela la pantalla y devuelve el jar web a la cuenta que ya estaba activa. */
    fun cancelYoutubeLogin() {
        extensions.accounts.restoreBrowserSession()
        _youtubeLoginRequest.value = null
        _youtubeLoginError.value = null
        _youtubeLoginValidating.value = false
    }

    /** Valida una captura real de ytcfg antes de persistirla. */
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
                        // Las extensiones reciben una nueva inicialización después
                        // de cambiar la identidad de YouTube Music.
                        runCatching { extensions.reloadSessionUsers("youtube") }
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

    /** Activa un canal guardado después de comprobarlo con account_menu. */
    fun selectYoutubeProfile(accountId: String, profileId: String) {
        if (_youtubeAccountActionBusy.value) return
        viewModelScope.launch {
            _youtubeAccountActionBusy.value = true
            try {
                val result = extensions.accounts.selectProfile(accountId, profileId)
                result.fold(
                    onSuccess = {
                        runCatching { extensions.reloadSessionUsers("youtube") }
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

    /** Actualiza la lista de canales que Google devuelve para una cuenta. */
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

    /** Elimina solo la cuenta elegida; las demás sesiones permanecen guardadas. */
    fun removeYoutubeAccount(accountId: String) {
        val removed = extensions.accounts.removeAccount(accountId)
        _youtubeAccountMessage.value = if (removed) {
            "Cuenta eliminada."
        } else {
            "La cuenta ya no estaba guardada."
        }
        if (removed) {
            viewModelScope.launch { runCatching { extensions.reloadSessionUsers("youtube") } }
        }
    }

    fun dismissYoutubeAccountMessage() {
        _youtubeAccountMessage.value = null
    }

    /** Empieza el inicio de sesión con un servicio. */
    fun startSignIn(service: String) {
        _signingIn.value = service
    }

    /** Cierra el inicio de sesión. */
    fun cancelSignIn() {
        _signingIn.value = null
    }

    /**
     * Guarda la sesión que el usuario ha hecho en la página del servicio.
     *
     * Las cookies se guardan cifradas y la extensión las usa sin verlas.
     */
    fun onSessionCaptured(service: String, cookies: String, sapisid: String?, avatarUrl: String?) {
        extensions.sessions.save(service, cookies, sapisid, avatarUrl)
        _signingIn.value = null
        _signedIn.value = extensions.sessions.has(service)
        _accountAvatarUri.value = extensions.sessions.avatarUrl(service)
        // Las extensiones deciden en su `initialize` si hay sesion: hay que
        // recargarlas para que lo sepan.
        viewModelScope.launch { extensions.reloadSessionUsers(service) }
    }

    /** Cierra el menú de opciones de una pista de proveedor. */
    fun dismissProviderOptions() {
        _providerOptions.value = null
    }

    /** Abre el menú de opciones de una pista de proveedor. */
    fun showProviderOptions(track: ProviderTrack) {
        _providerOptions.value = track
    }

    // -------------------------------------------------------------- playlists

    /**
     * La canción que está sonando, con la forma que se guarda en una playlist.
     *
     * Si suena una pista de YouTube se guarda su ficha y, cuando ya está
     * descargada, también la ruta del archivo para que la lista siga sonando
     * sin conexión.
     */
    fun currentPlaylistTrack(): PlaylistTrack? {
        val song = _currentSong.value ?: return null
        val provider = _providerTrack.value
        return if (provider != null) {
            PlaylistTrack.from(provider, localUriFor(provider))
        } else {
            PlaylistTrack.from(song)
        }
    }

    /** Crea la playlist remota primero; solo después registra el espejo local. */
    fun createPlaylist(
        title: String,
        coverPath: String? = null,
        id: String = UUID.randomUUID().toString(),
        description: String = "",
        privacyStatus: String = "PRIVATE",
        onComplete: (LioraPlaylist?) -> Unit = {},
    ) {
        val clean = title.trim()
        if (clean.isBlank()) { onComplete(null); return }
        viewModelScope.launch {
            val session = extensions.accounts.session.value?.takeIf { it.isSignedIn }
            val remoteId = if (session != null) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.createRemotePlaylist(clean, description, privacyStatus)
                    }
                }.getOrElse { error ->
                    _downloadMessage.value = "No se pudo crear en YouTube Music: ${error.message ?: "error de red"}"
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

    /** Vincula la playlist y reintenta únicamente las pistas remotas pendientes. */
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
            // Guardar el vínculo antes de subir pistas evita crear listas huérfanas
            // si la conexión se interrumpe a mitad de la sincronización.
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
            // Confirmar cada canción individualmente: si falla una posterior,
            // el siguiente intento solo reenvía las que faltan.
            prefs.savePlaylist(linked)
        }
        return linked
    }

    /** Cambia el nombre y descripción también en YouTube Music. */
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
                _downloadMessage.value = "Conecta la cuenta propietaria para sincronizar los cambios de esta playlist."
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
                        _downloadMessage.value = "Cambia a la cuenta propietaria para editar esta playlist."
                        return@launch
                    }
                    runCatching {
                        withContext(Dispatchers.IO) {
                            extensions.youtube.editRemotePlaylist(remoteId, clean, description, privacyStatus)
                        }
                    }.onFailure { error ->
                        _downloadMessage.value = "YouTube Music rechazó los cambios: ${error.message}"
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

    /** Elimina primero en YouTube Music para no dejar dos bibliotecas divergentes. */
    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            val current = prefs.playlists().firstOrNull { it.id == playlistId } ?: return@launch
            val remoteId = current.remotePlaylistId
            val session = extensions.accounts.session.value
            if (remoteId != null) {
                if (session?.isSignedIn != true ||
                    (current.remoteAccountId != null && current.remoteAccountId != session.accountId)
                ) {
                    _downloadMessage.value = "Conecta la cuenta propietaria para eliminar esta playlist de YouTube Music."
                    return@launch
                }
                runCatching {
                    withContext(Dispatchers.IO) { extensions.youtube.deleteRemotePlaylist(remoteId) }
                }.onFailure { error ->
                    _downloadMessage.value = "No se pudo eliminar en YouTube Music: ${error.message}"
                    return@launch
                }
            }
            prefs.deletePlaylist(playlistId)
            PlaylistCoverStore.delete(current.coverPath)
            reloadPlaylists()
            _downloadMessage.value = if (remoteId != null) "Playlist eliminada de YouTube Music y Liora" else "Playlist eliminada"
        }
    }

    /** Añade cada pista a la copia local y, cuando es de YTM, a la lista remota. */
    fun addTrackToPlaylists(playlistIds: Set<String>, track: PlaylistTrack) {
        if (playlistIds.isEmpty()) return
        viewModelScope.launch {
            var added = 0
            var localOnly = 0
            var alreadyPresent = 0
            for (playlist in prefs.playlists().filter { it.id in playlistIds }) {
                if (playlist.contains(track)) { alreadyPresent++; continue }
                var updatedPlaylist = playlist
                val activeSession = extensions.accounts.session.value?.takeIf { it.isSignedIn }
                if (playlist.remotePlaylistId != null && activeSession == null && track.providerId == "ytmusic") {
                    _downloadMessage.value = "Conecta la cuenta propietaria para añadir canciones a esta playlist sincronizada."
                    continue
                }
                var storedTrack = track
                if (activeSession != null && track.providerId == "ytmusic") {
                    updatedPlaylist = try {
                        ensureRemotePlaylist(playlist)
                    } catch (error: Exception) {
                        _downloadMessage.value = "No se pudo sincronizar ${playlist.title}: ${error.message}"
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
                            _downloadMessage.value = "YouTube Music no pudo añadir ${track.title}: ${error.message}"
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

    /** Añade la pista del menú de búsqueda a las playlists elegidas. */
    fun addProviderTrackToPlaylists(playlistIds: Set<String>, track: ProviderTrack) {
        addTrackToPlaylists(playlistIds, PlaylistTrack.from(track, localUriFor(track)))
    }

    /** Añade lo que está sonando a las playlists elegidas. */
    fun addCurrentSongToPlaylists(playlistIds: Set<String>) {
        val track = currentPlaylistTrack() ?: return
        addTrackToPlaylists(playlistIds, track)
    }

    /** Quita una pista también de la playlist remota cuando ambas están enlazadas. */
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
                    _downloadMessage.value = "Conecta la cuenta propietaria para modificar esta playlist remota."
                    return@launch
                }
                runCatching {
                    withContext(Dispatchers.IO) {
                        extensions.youtube.removeRemotePlaylistTrack(remoteId, track.trackId, track.remoteSetVideoId)
                    }
                }.onFailure { error ->
                    _downloadMessage.value = "YouTube Music no pudo quitar la canción: ${error.message}"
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

    /** Restaura el estado visual del corazón desde el espejo local al cambiar de pista. */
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

    /** Devuelve el espejo local reservado de «Me gusta», o la playlist local antigua por nombre. */
    private fun lioraLikedPlaylist(): LioraPlaylist? {
        val playlists = prefs.playlists()
        return playlists.firstOrNull { it.id == LIORA_LIKED_PLAYLIST_ID }
            ?: playlists.firstOrNull { playlist ->
                playlist.remotePlaylistId == null && playlist.title.trim().lowercase()
                    .replace(Regex("\\s+"), " ") in setOf("me gusta", "me gusta de liora", "liked songs")
            }
    }

    private fun isInLioraLikedPlaylist(trackId: String): Boolean =
        lioraLikedPlaylist()?.tracks?.any { it.providerId == "ytmusic" && it.trackId == trackId } == true

    /** Mantiene la copia local para que el corazón y la biblioteca reaccionen al instante. */
    private fun updateLioraLikedPlaylist(track: ProviderTrack, liked: Boolean) {
        val current = lioraLikedPlaylist()
        val entry = PlaylistTrack.from(track, localUriFor(track))
        if (liked) {
            val base = current ?: LioraPlaylist(
                id = LIORA_LIKED_PLAYLIST_ID,
                title = "Me gusta",
                description = "Tus canciones favoritas en Liora",
            )
            val updated = base.copy(
                id = LIORA_LIKED_PLAYLIST_ID,
                // Esta playlist solo decora la entrada remota VLLM. Nunca debe
                // enlazarse a otra playlist remota ni provocar escrituras de rename.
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

    /** Identidad estable de la playlist especial de YouTube Music. */
    private fun youtubeLikedCollection(): ProviderCollection = ProviderCollection(
        id = "VLLM",
        title = "Me gusta",
        subtitle = "Canciones que te gustan",
        kind = ProviderCollectionKind.PLAYLIST,
        providerId = "ytmusic",
    )

    /** Incluye el espejo solo como respaldo visual si el browse remoto aún tarda en reflejar el like. */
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

    /** Alterna Me gusta en YouTube Music y mantiene el espejo local de Liora. */
    fun likeCurrentYoutubeTrack() {
        val track = _providerTrack.value?.takeIf { it.providerId == "ytmusic" } ?: return
        if (_youtubeLikeBusy.value) return
        val shouldLike = !(_currentYoutubeLiked.value || isInLioraLikedPlaylist(track.id))
        viewModelScope.launch {
            _youtubeLikeBusy.value = true
            try {
                // Primero confirma YouTube. Si falla la petición, no se altera
                // la playlist local y las dos bibliotecas no quedan divergentes.
                withContext(Dispatchers.IO) {
                    extensions.youtube.setRemoteLiked(track.id, shouldLike)
                    providerCollectionDiskCache.invalidate(youtubeLikedCollection())
                }
                updateLioraLikedPlaylist(track, shouldLike)
                if (_providerTrack.value?.id == track.id) _currentYoutubeLiked.value = shouldLike

                val opened = _providerCollection.value?.collection
                if (opened != null && opened.providerId == "ytmusic" &&
                    opened.kind == ProviderCollectionKind.PLAYLIST && opened.id.removePrefix("VL") == "LM"
                ) {
                    openProviderCollection(opened)
                }
                _downloadMessage.value = if (shouldLike) {
                    "Añadida a Me gusta en YouTube Music y Liora"
                } else {
                    "Quitada de Me gusta en YouTube Music y Liora"
                }
            } catch (error: Exception) {
                _downloadMessage.value = "No se pudo actualizar Me gusta: ${error.message ?: "error desconocido"}"
            } finally {
                _youtubeLikeBusy.value = false
            }
        }
    }

    /**
     * Alterna Me gusta para una pista seleccionada desde un menú contextual.
     * YouTube Music actualiza también el estado remoto; otros proveedores se
     * guardan en la playlist local especial de Me gusta.
     */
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
                val opened = _providerCollection.value?.collection
                if (track.providerId == "ytmusic" && opened != null &&
                    opened.providerId == "ytmusic" &&
                    opened.kind == ProviderCollectionKind.PLAYLIST &&
                    opened.id.removePrefix("VL") == "LM"
                ) {
                    openProviderCollection(opened)
                }
                _downloadMessage.value = when {
                    shouldLike && track.providerId == "ytmusic" -> "Añadida a Me gusta en YouTube Music y Liora"
                    !shouldLike && track.providerId == "ytmusic" -> "Quitada de Me gusta en YouTube Music y Liora"
                    shouldLike -> "Añadida a Me gusta"
                    else -> "Quitada de Me gusta"
                }
            } catch (error: Exception) {
                _downloadMessage.value = "No se pudo actualizar Me gusta: ${error.message ?: "error desconocido"}"
            } finally {
                _youtubeLikeBusy.value = false
            }
        }
    }

    /** Comienza el evento de reproducción y envía muestras de tiempo escuchado. */
    private fun startYoutubePlaybackTracking() {
        val track = _providerTrack.value?.takeIf { it.providerId == "ytmusic" } ?: return
        val session = extensions.accounts.session.value?.takeIf { it.isSignedIn } ?: return
        if (trackedYoutubeVideoId != track.id || trackedYoutubeSessionKey != session.cacheKey) {
            youtubePlaybackTrackingJob?.cancel()
            trackedYoutubeVideoId = track.id
            trackedYoutubeSessionKey = session.cacheKey
            trackedYoutubeCpn = extensions.youtube.newPlaybackCpn()
            trackedYoutubeLastReportedPositionMs = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
            youtubePlaybackStartSent = false
        }
        val sessionKey = session.cacheKey
        val cpn = trackedYoutubeCpn ?: extensions.youtube.newPlaybackCpn().also { trackedYoutubeCpn = it }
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
                    extensions.accounts.session.value?.cacheKey != sessionKey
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

    /** Envía el último tramo al pausar, saltar o terminar la reproducción. */
    private fun finishYoutubePlaybackTracking() {
        youtubePlaybackTrackingJob?.cancel()
        youtubePlaybackTrackingJob = null
        val videoId = trackedYoutubeVideoId ?: return
        val sessionKey = trackedYoutubeSessionKey ?: return
        val cpn = trackedYoutubeCpn ?: return
        val track = _providerTrack.value?.takeIf { it.providerId == "ytmusic" && it.id == videoId } ?: return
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

    /** Vuelve a publicar las playlists guardadas. */
    fun reloadPlaylists() {
        _playlists.value = prefs.playlists().sortedByDescending { it.updatedAt }
    }

    /** Reproduce una playlist desde una pista. */
    fun playPlaylist(playlist: LioraPlaylist, startIndex: Int = 0) {
        if (playlist.tracks.isEmpty()) return
        leaveUserQueueForContextSelection()
        val selected = playlist.tracks.getOrNull(startIndex) ?: playlist.tracks.first()
        val providerTracks = playlist.tracks.mapNotNull { it.asProviderTrack() }
        val selectedProvider = selected.asProviderTrack()
        if (selectedProvider != null && providerTracks.size == playlist.tracks.size) {
            // Solo pistas de proveedor: se conserva la cola de proveedor de
            // siempre, que resuelve cada URL cuando llega su turno.
            val index = providerTracks.indexOfFirst { it.key() == selectedProvider.key() }
            playProviderQueue(providerTracks, index.coerceAtLeast(0))
            return
        }
        // Playlist de archivos locales: se arma una cola normal de Media3.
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
            mediaController?.let { controller ->
                controller.setMediaItems(localSongs.map { it.toMediaItem() }, index, 0L)
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
            return
        }

        // Mezcla de locales y de proveedor: la única cola que conserva el
        // orden completo es una cola manual. Media3 recibe una pista cada vez
        // y este ViewModel decide la siguiente.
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

    /** La identidad estable de una entrada mixta, con la forma de [PlaylistTrack]. */
    private val ManualEntry.identity: String
        get() = track?.let { "${it.providerId}:${it.id}" }
            ?: "local:${song.title.trim().lowercase().replace(Regex("\\s+"), " ")}" +
                "|${song.artist.trim().lowercase().replace(Regex("\\s+"), " ")}"

    /**
     * Convierte una pista guardada en playlist en una entrada reproducible.
     *
     * Una pista de proveedor siempre entra, aunque no esté descargada: cuando
     * le toque sonar se resolverá su stream. Una pista local necesita su
     * archivo; si el guardado ya no existe, se busca en la biblioteca por
     * título y artista antes de rendirse.
     */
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

    /** Coloca la playlist mixta y empieza por la pista elegida. */
    private fun startManualQueue(entries: List<ManualEntry>, index: Int) {
        if (entries.isEmpty()) return
        leaveUserQueueForContextSelection()
        manualQueue = entries
        manualQueueIndex = index.coerceIn(entries.indices)
        manualEndedIndex = -1
        manualQueueOriginalOrder = null
        providerQueue = emptyList()
        providerQueueIndex = -1
        providerQueueOriginalOrder = null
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

    /** Salta a otra pista de la playlist mixta ya cargada. */
    private fun playManualQueueAt(index: Int) {
        val entry = manualQueue.getOrNull(index) ?: return
        manualQueueIndex = index
        manualEndedIndex = -1
        applyControllerRepeatMode()
        queue = manualQueue.map { it.song }
        _queueSongs.value = queue
        _queueCurrentIndex.value = index
        refreshNeighbors()
        playManualEntry(entry)
    }

    /** Resuelve y carga una pista concreta de la playlist mixta. */
    private fun playManualEntry(entry: ManualEntry) {
        val request = ++providerRequestId
        val song = entry.song
        val track = entry.track

        // Archivo local o descarga del proveedor: no hay que pedir nada.
        val localUri = entry.localUri
        if (localUri != null) {
            _providerTrack.value = track
            ProviderSourceRegistry.clear()
            if (track != null) ArtworkRepository.rememberArtwork(song, track.artworkUrl)
            publishSong(song)
            mediaController?.let { controller ->
                controller.setMediaItem(song.toMediaItem())
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
            return
        }

        if (track == null) {
            // Pista local pura: Media3 la abre directamente.
            _providerTrack.value = null
            ProviderSourceRegistry.clear()
            publishSong(song)
            mediaController?.let { controller ->
                controller.setMediaItem(song.toMediaItem())
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
            return
        }

        // Pista de proveedor en streaming: se resuelve solo esta; las demás
        // esperan a su turno para no pedir URLs que caducarían antes de usarse.
        viewModelScope.launch {
            val source = runCatching { extensions.providers.audioSource(track.id, providerId = track.providerId) }.getOrNull()
            if (request != providerRequestId) return@launch
            if (source == null || source.isExpired()) {
                Log.i("LioraExt", "El proveedor no tiene fuente para ${track.id}")
                if (playingUserQueueEntry) continueAfterUserQueueFailure()
                else skipManualAfterFailure(track)
                return@launch
            }
            val resolved = runCatching { extensions.audio.resolve(source) }.getOrNull()
            if (request != providerRequestId) return@launch
            if (resolved == null) {
                Log.i("LioraExt", "No se pudo preparar la fuente de ${track.id}")
                if (playingUserQueueEntry) continueAfterUserQueueFailure()
                else skipManualAfterFailure(track)
                return@launch
            }
            val item = extensions.audio.toMediaItem(
                resolved,
                track.id,
                track.title,
                track.artist,
                track.album,
                track.durationMs,
                track.artworkUrl?.let(Uri::parse),
            )
            _providerTrack.value = track
            ArtworkRepository.rememberArtwork(song, track.artworkUrl)
            publishSong(song)
            mediaController?.let { controller ->
                controller.setMediaItem(item)
                controller.prepare()
                controller.play()
            }
            refreshNeighbors()
        }
    }

    /**
     * Si una pista de la playlist mixta no se puede resolver, la lista sigue
     * con la siguiente. Al final se detiene; no se inventa una pista más.
     */
    private fun skipManualAfterFailure(failed: ProviderTrack) {
        if (manualQueue.isEmpty()) return
        val failedIndex = manualQueue.indexOfFirst { it.identity == "${failed.providerId}:${failed.id}" }
        if (failedIndex < 0 || failedIndex != manualQueueIndex) return
        if (failedIndex < manualQueue.lastIndex) {
            playManualQueueAt(failedIndex + 1)
        } else {
            _isPlaying.value = false
            refreshProgress()
        }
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
        // La identidad de la pista descargada tiene que ser la misma que usa
        // el proveedor: si no, al reabrir la app su mediaId no se reconocía y
        // la barra se quedaba sin canción.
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
        mediaController?.let { controller ->
            controller.setMediaItem(song.toMediaItem())
            controller.prepare()
            controller.play()
        }
        refreshNeighbors()
    }

    private fun localUriFor(track: ProviderTrack): String? =
        prefs.downloadedTracks().firstOrNull { file ->
            file.keys().any { it in track.keys() }
        }?.playbackUri()?.toString()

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

    /** La clave de una pista de proveedor, con la misma forma que en playlists. */
    private fun ProviderTrack.key(): String = "$providerId:$id"

    /** Convierte una entrada mixta al formato que se guarda en playlists. */
    private fun ManualEntry.asPlaylistTrack(): PlaylistTrack {
        track?.let { return PlaylistTrack.from(it, localUri) }
        return PlaylistTrack.from(song)
    }

    // -------------------------------------------------------------- descargas

    /** El mensaje de la última descarga, para enseñarlo al usuario. */
    private val _downloadMessage = MutableStateFlow<String?>(null)
    val downloadMessage: StateFlow<String?> = _downloadMessage.asStateFlow()

    /** El historial de descargas, de la más reciente a la más antigua. */
    private val _downloads = MutableStateFlow(
        prefs.downloadedTracks().sortedByDescending { it.downloadedAt },
    )
    val downloads: StateFlow<List<DownloadedTrack>> = _downloads.asStateFlow()

    /** Progreso de las descargas en curso, compartido con el servicio. */
    val downloadProgress: StateFlow<Map<String, Float>> = DownloadBus.progress

    /** Las descargas que se están haciendo ahora, con sus datos para el menú. */
    val activeDownloads: StateFlow<Map<String, com.liora.android.data.downloads.ActiveDownload>> =
        DownloadBus.active

    /** Colecciones que se están bajando enteras, para no duplicar la cola. */
    val downloadingCollections: StateFlow<Set<String>> = DownloadBus.activeCollections

    /** Fichas de álbumes y sencillos guardadas para abrirlas sin conexión. */
    private val _downloadedCollections = MutableStateFlow(prefs.downloadedCollections())
    val downloadedCollections: StateFlow<List<DownloadedCollection>> =
        _downloadedCollections.asStateFlow()

    /** Las playlists creadas dentro de Liora. */
    private val _playlists = MutableStateFlow(prefs.playlists().sortedByDescending { it.updatedAt })
    val playlists: StateFlow<List<LioraPlaylist>> = _playlists.asStateFlow()

    /**
     * Claves de las canciones que ya están en el teléfono.
     *
     * Incluye lo descargado por Liora y lo que ya aparezca en la biblioteca
     * local, para no volver a bajar una canción que el usuario ya tiene.
     */
    private val _downloadedKeys = MutableStateFlow(
        prefs.downloadedTracks().flatMap { it.keys() }.toSet(),
    )
    val downloadedKeys: StateFlow<Set<String>> = _downloadedKeys.asStateFlow()

    /**
     * Avisos para pedir el permiso de notificaciones cuando empieza la primera
     * descarga. La interfaz los observa y lanza el diálogo del sistema.
     */
    private val _notificationPermissionRequests = MutableStateFlow(0)
    val notificationPermissionRequests: StateFlow<Int> =
        _notificationPermissionRequests.asStateFlow()
    private var notificationPermissionRequested = false

    init {
        // El servicio de descargas es el único que modifica el historial. La
        // pantalla se entera por este bus y vuelve a leer las preferencias.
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

    /** Cierra el mensaje de la última descarga. */
    fun dismissDownloadMessage() {
        _downloadMessage.value = null
    }

    /**
     * Cancela la descarga que está en curso con esa clave.
     *
     * El servicio corta el trabajo y la descarga de red; el bus quita el
     * registro activo para que el menú no siga enseñando algo que ya no existe.
     */
    fun cancelDownload(key: String) {
        if (DownloadBus.active.value[key] == null) return
        DownloadService.cancel(appContext, key)
    }

    /**
     * Borra una descarga del teléfono y deja de reconocerla como descargada.
     *
     * Si el archivo está en MediaStore se borra con el ContentResolver; si es
     * un archivo normal, se borra directamente. Aunque el sistema no deje
     * borrarlo, se quita del historial para que la app no lo ofrezca como
     * descargado.
     */
    fun deleteDownloadedTrack(track: DownloadedTrack) {
        viewModelScope.launch {
            val deleted = deleteDownloadFile(track.uri)
            prefs.removeDownloadedTrack(track)
            _downloads.value = prefs.downloadedTracks().sortedByDescending { it.downloadedAt }
            refreshDownloadedKeys()
            // Una ficha de álbum sin ninguna pista descargada ya no tiene
            // sentido en la biblioteca: se retira junto con la última copia.
            pruneDownloadedCollections()
            _downloadMessage.value = if (deleted) {
                "Descarga eliminada"
            } else {
                "Se quitó del historial; el archivo no se pudo borrar"
            }
        }
    }

    /** Quita las fichas de colecciones que ya no tienen ninguna pista guardada. */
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

    /** Recalcula las claves de «ya descargada» con el historial y la biblioteca. */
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

    /**
     * Descarga una pista de un proveedor.
     *
     * El servicio se encarga del trabajo y de la notificación; aquí solo se
     * prepara el encargo, se pide permiso para avisar y se deja el archivo
     * dentro de Liora, con la jerarquía Artista > Álbum.
     */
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

    /**
     * Abre el álbum o sencillo al que pertenece la pista que está sonando.
     * El contrato de ProviderTrack no incluye el browseId del álbum, así que
     * se resuelve por título + artista en el catálogo real del mismo proveedor.
     */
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
                openProviderCollection(matched)
            }
        }
    }

    /**
     * Resuelve los artistas individuales de una canción (p. ej. "A, B") y
     * obtiene la miniatura de cada ficha para el menú Artistas del reproductor.
     */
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

    /** Abre la ficha de navegación del artista seleccionado. */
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

    /** Inicia la radio nativa de YouTube Music y conserva la canción de origen. */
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

            // La canción que originó la radio queda en primer lugar; después
            // continúa la lista de recomendaciones entregada por YouTube Music.
            playProviderQueue(listOf(track) + unique, startIndex = 0)
            _downloadMessage.value = "Radio iniciada · ${unique.size + 1} canciones"
        }
    }

    /** Normaliza nombres para comparar el álbum/artista sin acentos ni puntuación. */
    private fun normalizePlayerLookup(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "")
            .lowercase(Locale.ROOT)
            .replace("[^a-z0-9]+".toRegex(), " ")
            .trim()

    /** Pide una sola vez el permiso de notificaciones al empezar una descarga. */
    private fun requestNotificationPermission() {
        if (notificationPermissionRequested) return
        notificationPermissionRequested = true
        _notificationPermissionRequests.update { it + 1 }
    }

    /**
     * Baja todas las canciones de un álbum que todavía no estén descargadas.
     *
     * Antes de empezar se guarda la ficha completa (incluidas las pistas que
     * falten) para que la biblioteca pueda enseñar el álbum sin conexión. El
     * servicio se salta las que ya tienen archivo, así que pulsar el botón de
     * un álbum a medias solo completa lo que queda.
     */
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

    /** Clasifica una colección según su subtítulo («Álbum», «Sencillo», «Playlist»). */
    private fun downloadKind(subtitle: String): DownloadKind {
        val text = subtitle.lowercase()
        return when {
            "playlist" in text || "lista" in text -> DownloadKind.PLAYLIST
            "single" in text || "sencillo" in text || "ep" in text -> DownloadKind.SINGLE
            else -> DownloadKind.ALBUM
        }
    }

    /**
     * Una pista de proveedor, vista como cancion.
     *
     * El identificador es negativo: nunca coincide con el de una cancion del
     * telefono, asi que las dos identidades siguen separadas.
     */
    private fun ProviderTrack.asSong(): Song = Song(
        // El identificador del proveedor es una cadena: se deriva un numero
        // negativo para que nunca choque con el de una cancion del telefono.
        id = -kotlin.math.abs(this.id.hashCode().toLong()) - 1L,
        title = title,
        artist = artist,
        album = album,
        duration = durationMs,
        contentUri = Uri.EMPTY,
        albumArtUri = artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse),
        folder = "",
        systemSound = false,
    )

    /**
     * Busca en los proveedores que aportan las extensiones instaladas.
     *
     * Es una búsqueda aparte de la de la biblioteca: aquí no hay ficheros
     * locales, sino lo que el proveedor sepa de ese servicio. Con un filtro
     * distinto de «Todo» se pide una sola página filtrada a YouTube Music;
     * con «Todo» se mantiene la búsqueda de catálogo de siempre, que reparte
     * la consulta entre canciones, álbumes, listas y artista.
     */
    fun searchProviders(query: String) {
        val needle = query.trim()
        providerQuery = needle
        providerSearchJob?.cancel()
        searchContinuation = null
        if (needle.length < 2) {
            _providerResults.value = ProviderSearchResult()
            _providerSearching.value = false
            return
        }
        val filter = _searchFilter.value
        providerSearchJob = viewModelScope.launch {
            // La plantilla de carga aparece en cuanto se escribe; la pausa
            // evita preguntar a los proveedores con cada tecla, pero ya no
            // deja un hueco con el mensaje de "sin resultados".
            _providerSearching.value = true
            _providerResults.value = ProviderSearchResult()
            try {
                delay(SEARCH_DEBOUNCE_MS)
                if (filter == YoutubeResolver.SearchFilter.ALL) {
                    val results = runCatching {
                        extensions.providers.searchCatalog(
                            query = needle,
                            limit = 20,
                            collectionLimit = 12,
                            onPartial = { partial ->
                                // Las canciones se pintan en cuanto llegan; los
                                // álbumes, listas y artista completan después.
                                if (isActive && partial.tracks.isNotEmpty()) {
                                    _providerResults.value = partial
                                }
                            },
                        )
                    }.getOrDefault(ProviderSearchResult())
                    if (isActive) _providerResults.value = results
                } else {
                    val page = runCatching {
                        extensions.providers.searchFiltered(needle, filter)
                    }.getOrNull()
                    if (isActive && page != null) {
                        _providerResults.value = page.result
                        searchContinuation = page.continuation
                    }
                }
            } finally {
                if (isActive) _providerSearching.value = false
            }
        }
    }

    /** Cambia el filtro de la búsqueda y la repite con la misma consulta. */
    fun setSearchFilter(filter: YoutubeResolver.SearchFilter) {
        if (_searchFilter.value == filter) return
        _searchFilter.value = filter
        searchContinuation = null
        if (providerQuery.length >= 2) {
            searchProviders(providerQuery)
        } else {
            _providerResults.value = ProviderSearchResult()
        }
    }

    /** Pide la página siguiente de la búsqueda filtrada. */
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

    /** Fusiona dos páginas sin repetir pistas, álbumes ni listas. */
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

    /**
     * Pide las sugerencias de texto de YouTube Music.
     *
     * Se espera un poco entre tecla y tecla; si la consulta cambia, la
     * petición anterior se cancela y no pinta sugerencias viejas.
     */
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

    /** Oculta y olvida las sugerencias del campo. */
    fun clearSearchSuggestions() {
        suggestionJob?.cancel()
        _searchSuggestions.value = emptyList()
    }

    /** La pista del proveedor que está sonando, si la hay. */
    val _providerTrack = MutableStateFlow<ProviderTrack?>(null)
    val providerTrack: StateFlow<ProviderTrack?> = _providerTrack.asStateFlow()

    /** Artistas individuales detectados para la canción actual del reproductor. */
    private val _playerArtistOptions = MutableStateFlow<List<PlayerArtistOption>>(emptyList())
    val playerArtistOptions: StateFlow<List<PlayerArtistOption>> = _playerArtistOptions.asStateFlow()

    /**
     * Abre la ficha de un álbum o una lista.
     *
     * La cabecera se pinta de inmediato con los datos que ya trajo la
     * búsqueda y las pistas se cargan aparte. Si el usuario abre otra
     * colección antes de que termine, la anterior se cancela.
     */
    fun openProviderCollection(collection: ProviderCollection) {
        closeHomeBrowse()
        providerCollectionJob?.cancel()
        _providerCollection.value = ProviderCollectionPage(collection)
        providerCollectionJob = viewModelScope.launch {
            // YouTube suele omitir la miniatura por pista en ciertos renderers
            // de álbum/lista. Conservamos la miniatura propia cuando existe y,
            // solo si falta, heredamos la portada de la colección.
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
                )
                if (cached.isFresh) return@launch
            }

            // Si hay una copia vieja se mantiene visible mientras el proveedor
            // actualiza la colección; no se muestra una pantalla vacía.
            val result = runCatching { extensions.providers.collectionTracks(collection) }
            if (!isActive) return@launch
            result.fold(
                onSuccess = { rawTracks ->
                    val tracks = withLikedMirror(rawTracks)
                    if (tracks.isEmpty() && cached?.tracks?.isNotEmpty() == true) {
                        // Una respuesta vacía temporal no debe borrar una ficha válida guardada.
                        _providerCollection.value = ProviderCollectionPage(
                            collection = collection,
                            tracks = cached.tracks,
                            loading = false,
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
                            error = if (tracks.isEmpty()) {
                                "Este álbum no tiene canciones disponibles"
                            } else {
                                null
                            },
                        )
                    }
                },
                onFailure = { error ->
                    // Si existe snapshot, se conserva aunque el proveedor esté offline.
                    if (cached == null || cached.tracks.isEmpty()) {
                        _providerCollection.value = ProviderCollectionPage(
                            collection = collection,
                            loading = false,
                            error = error.message ?: "No se pudo abrir la colección",
                        )
                    }
                },
            )
        }
    }

    /** Cierra la ficha de álbum o lista y cancela su carga. */
    fun closeProviderCollection() {
        providerCollectionJob?.cancel()
        providerCollectionJob = null
        _providerCollection.value = null
    }

    /** Cancela la búsqueda en curso en los proveedores. */
    private var providerSearchJob: Job? = null

    /** Cancela la carga de la ficha de álbum o lista en curso. */
    private var providerCollectionJob: Job? = null
    private var playerRelatedLookupJob: Job? = null
    private var playerRadioJob: Job? = null
    private var playerArtistOptionsJob: Job? = null

    fun togglePlayPause() {
        mediaController?.let { controller ->
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
                controller.play()
                return@let
            }
            if (controller.playWhenReady) {
                controller.pause()
            } else {
                controller.play()
            }
        }
    }

    fun skipToNext() {
        if (playingUserQueueEntry) {
            if (!startNextUserQueueEntry()) resumeContextAfterUserQueue()
            return
        }
        if (startNextUserQueueEntry()) return
        if (manualQueue.isNotEmpty()) {
            if (manualQueueIndex < manualQueue.lastIndex) {
                playManualQueueAt(manualQueueIndex + 1)
            }
            return
        }
        if (providerQueue.isNotEmpty()) {
            if (providerQueueIndex < providerQueue.lastIndex) {
                playProviderQueueAt(providerQueueIndex + 1)
            }
            return
        }
        mediaController?.seekToNextMediaItem()
    }

    /** Reinicia la canción actual o salta a la anterior, como en los reproductores clásicos. */
    fun skipToPrevious() {
        if (playingUserQueueEntry) {
            returnToContextCurrent()
            return
        }
        if (manualQueue.isNotEmpty()) {
            if (manualQueueIndex > 0) {
                playManualQueueAt(manualQueueIndex - 1)
            } else {
                seekTo(0L)
            }
            return
        }
        if (providerQueue.isNotEmpty()) {
            if (providerQueueIndex > 0) {
                playProviderQueueAt(providerQueueIndex - 1)
            } else {
                seekTo(0L)
            }
            return
        }
        mediaController?.seekToPrevious()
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
        if (manualQueue.isNotEmpty() || providerQueue.isNotEmpty()) {
            skipToPrevious()
            return
        }
        mediaController?.seekToPreviousMediaItem()
    }

    /**
     * Salta por posición dentro del contexto, sin confundir apariciones repetidas.
     * Si sonaba una inserción manual, se vuelve a cargar el contexto interrumpido:
     * Media3 solo contiene la pista insertada y no se puede hacer seek a su índice.
     */
    fun playContextQueueAt(index: Int) {
        val wasPlayingUserQueue = playingUserQueueEntry
        val interruptedContext = queueResumePoint
        leaveUserQueueForContextSelection()
        when {
            manualQueue.isNotEmpty() -> {
                rememberContextForPendingUserQueue(QueueResumePoint.Mixed(index))
                playManualQueueAt(index)
            }
            providerQueue.isNotEmpty() -> {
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
                if (userQueue.isNotEmpty()) applyRepeatForPendingUserQueue()
                if (wasPlayingUserQueue) {
                    // La inserción actual dejó Media3 con una sola pista;
                    // recargamos el álbum/lista antes de saltar a su índice.
                    controller.shuffleModeEnabled = _shuffleEnabled.value
                    controller.setMediaItems(contextSongs.map { it.toMediaItem() }, index, 0L)
                    controller.prepare()
                } else {
                    controller.seekTo(index, 0L)
                }
                controller.play()
                refreshNeighbors()
            }
        }
    }

    /**
     * Un salto explícito desde biblioteca, búsqueda o la sección de contexto
     * termina la inserción actual, pero conserva las demás entradas pendientes.
     */
    private fun leaveUserQueueForContextSelection() {
        if (!playingUserQueueEntry) return
        playingUserQueueEntry = false
        activeUserQueueEntry = null
        queueResumePoint = null
        val controller = mediaController ?: return
        controller.repeatMode = controllerRepeatMode()
    }

    /** Actualiza el punto de retorno si quedan inserciones manuales pendientes. */
    private fun rememberContextForPendingUserQueue(point: QueueResumePoint?) {
        queueResumePoint = if (userQueue.isNotEmpty() || playingUserQueueEntry) point else null
    }

    /**
     * Reproduce una pista tocada en el panel de cola sin destruir la lista.
     *
     * Si suena una playlist mixta o una cola de proveedor, se busca su índice
     * y se salta dentro de esa misma cola; si es una cola local normal, se
     * usa la reproducción de siempre.
     */
    fun playQueuedSong(song: Song) {
        if (manualQueue.isNotEmpty()) {
            val index = manualQueue.indexOfFirst { it.song.id == song.id }
            if (index >= 0) {
                playManualQueueAt(index)
                return
            }
        }
        if (providerQueue.isNotEmpty()) {
            val index = providerQueue.indexOfFirst { it.asSong().id == song.id }
            if (index >= 0) {
                playProviderQueueAt(index)
                return
            }
        }
        playSong(song)
    }

    /** Añade una pista local al final de la cola manual sin cambiar el álbum actual. */
    fun addSongToQueue(song: Song) = enqueueUserTrack(ManualEntry.Local(song), playNext = false)

    /** Inserta una pista local inmediatamente después de la canción que suena. */
    fun playSongNext(song: Song) = enqueueUserTrack(ManualEntry.Local(song), playNext = true)

    /** Añade una pista de proveedor conservando su identidad y su posible descarga local. */
    fun addProviderTrackToQueue(track: ProviderTrack) =
        enqueueUserTrack(ManualEntry.Remote(track, localUriFor(track)), playNext = false)

    /** Inserta una pista de proveedor como la siguiente, sin resolver su URL antes de tiempo. */
    fun playProviderTrackNext(track: ProviderTrack) =
        enqueueUserTrack(ManualEntry.Remote(track, localUriFor(track)), playNext = true)

    /** Añade cualquier pista de una playlist de Liora (local o remota) a la cola prioritaria. */
    fun addPlaylistTrackToQueue(track: PlaylistTrack) {
        manualEntryFor(track)?.let { enqueueUserTrack(it, playNext = false) }
    }

    /** Coloca una pista de playlist justo después de la que está sonando. */
    fun playPlaylistTrackNext(track: PlaylistTrack) {
        manualEntryFor(track)?.let { enqueueUserTrack(it, playNext = true) }
    }

    private fun enqueueUserTrack(entry: ManualEntry, playNext: Boolean) {
        if (userQueue.isEmpty() && !playingUserQueueEntry) {
            queueResumePoint = captureQueueResumePoint()
        }
        val item = UserQueueEntry(entry = entry)
        userQueue = if (playNext) listOf(item) + userQueue else userQueue + item
        publishUserQueue()
        applyRepeatForPendingUserQueue()
        refreshNeighbors()
    }

    /** Elimina una entrada concreta; otras apariciones de la misma canción permanecen. */
    fun removeFromUserQueue(id: String) {
        userQueue = userQueue.filterNot { it.id == id }
        publishUserQueue()
        if (userQueue.isEmpty() && !playingUserQueueEntry) {
            queueResumePoint = null
            applyControllerRepeatMode()
        }
        refreshNeighbors()
    }

    /** Reordena únicamente la cola manual, nunca las canciones del álbum o playlist. */
    fun moveUserQueueItem(id: String, targetIndex: Int) {
        val fromIndex = userQueue.indexOfFirst { it.id == id }
        if (fromIndex < 0 || userQueue.isEmpty()) return
        val toIndex = targetIndex.coerceIn(userQueue.indices)
        if (fromIndex == toIndex) return
        val updated = userQueue.toMutableList()
        val item = updated.removeAt(fromIndex)
        updated.add(toIndex, item)
        userQueue = updated
        publishUserQueue()
        refreshNeighbors()
    }

    /** Mueve una entrada respecto a su posición actual; el id evita confusiones con canciones repetidas. */
    fun moveUserQueueItemBy(id: String, delta: Int) {
        if (delta == 0) return
        val fromIndex = userQueue.indexOfFirst { it.id == id }
        if (fromIndex < 0) return
        moveUserQueueItem(id, (fromIndex + delta).coerceIn(userQueue.indices))
    }

    /** Limpia solo las canciones agregadas manualmente; el contexto sigue intacto. */
    fun clearUserQueue() {
        userQueue = emptyList()
        publishUserQueue()
        if (!playingUserQueueEntry) {
            queueResumePoint = null
            applyControllerRepeatMode()
        }
        refreshNeighbors()
    }

    /** Tocar una entrada la reproduce ahora y descarta solo las entradas anteriores a ella. */
    fun playUserQueueItem(id: String) {
        val index = userQueue.indexOfFirst { it.id == id }
        if (index < 0) return
        val selected = userQueue[index]
        userQueue = userQueue.drop(index + 1)
        playingUserQueueEntry = true
        activeUserQueueEntry = selected
        if (queueResumePoint == null) queueResumePoint = captureQueueResumePoint()
        publishUserQueue()
        applyRepeatForUserQueueEntry()
        playManualEntry(selected.entry)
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

    private fun startNextUserQueueEntry(): Boolean {
        val next = userQueue.firstOrNull() ?: return false
        userQueue = userQueue.drop(1)
        playingUserQueueEntry = true
        activeUserQueueEntry = next
        publishUserQueue()
        applyRepeatForUserQueueEntry()
        playManualEntry(next.entry)
        return true
    }

    /**
     * Media3 solo conoce una pista a la vez en las colas remotas/mixtas.
     * Repeat All se ejecuta entonces desde el ViewModel, no sobre esa pista
     * aislada; Repeat One sí puede delegarse directamente al reproductor.
     */
    private fun controllerRepeatMode(): Int = when {
        _repeatMode.value == Player.REPEAT_MODE_ONE -> Player.REPEAT_MODE_ONE
        playingUserQueueEntry || userQueue.isNotEmpty() ||
            manualQueue.isNotEmpty() || providerQueue.isNotEmpty() -> Player.REPEAT_MODE_OFF
        else -> _repeatMode.value
    }

    private fun applyControllerRepeatMode() {
        mediaController?.repeatMode = controllerRepeatMode()
    }

    /** Aplica el modo correcto a una inserción individual. */
    private fun applyRepeatForUserQueueEntry() = applyControllerRepeatMode()

    /** Evita que Repeat All se salte las inserciones manuales. */
    private fun applyRepeatForPendingUserQueue() = applyControllerRepeatMode()

    private fun resumeContextAfterUserQueue() {
        playingUserQueueEntry = false
        activeUserQueueEntry = null
        val resume = queueResumePoint
        queueResumePoint = null
        val controller = mediaController ?: return
        controller.repeatMode = controllerRepeatMode()
        controller.shuffleModeEnabled = _shuffleEnabled.value
        when (resume) {
            is QueueResumePoint.Mixed -> {
                val next = resume.index + 1
                when {
                    next in manualQueue.indices -> playManualQueueAt(next)
                    _repeatMode.value == Player.REPEAT_MODE_ALL && manualQueue.isNotEmpty() -> playManualQueueAt(0)
                    else -> stopAtQueueEnd()
                }
            }
            is QueueResumePoint.Provider -> {
                val next = resume.index + 1
                when {
                    next in providerQueue.indices -> playProviderQueueAt(next)
                    _repeatMode.value == Player.REPEAT_MODE_ALL && providerQueue.isNotEmpty() -> playProviderQueueAt(0)
                    else -> stopAtQueueEnd()
                }
            }
            is QueueResumePoint.SingleProvider -> stopAtQueueEnd()
            is QueueResumePoint.Local -> {
                val next = resume.index + 1
                val resumeIndex = when {
                    next in resume.songs.indices -> next
                    _repeatMode.value == Player.REPEAT_MODE_ALL && resume.songs.isNotEmpty() -> 0
                    else -> -1
                }
                if (resumeIndex >= 0) {
                    queue = resume.songs
                    _queueSongs.value = queue
                    _queueCurrentIndex.value = resumeIndex
                    controller.setMediaItems(queue.map { it.toMediaItem() }, resumeIndex, 0L)
                    controller.prepare()
                    controller.play()
                } else {
                    stopAtQueueEnd()
                }
            }
            null -> stopAtQueueEnd()
        }
    }

    private fun returnToContextCurrent() {
        val resume = queueResumePoint
        if (resume == null) {
            // Si la cola manual empezó sin una canción de contexto, «anterior»
            // actúa como reiniciar la pista que está sonando.
            mediaController?.seekTo(0L)
            return
        }
        val active = activeUserQueueEntry
        if (active != null) {
            userQueue = listOf(active) + userQueue
            publishUserQueue()
        }
        playingUserQueueEntry = false
        activeUserQueueEntry = null
        val controller = mediaController ?: return
        controller.repeatMode = controllerRepeatMode()
        controller.shuffleModeEnabled = _shuffleEnabled.value
        when (resume) {
            is QueueResumePoint.Mixed -> playManualQueueAt(resume.index)
            is QueueResumePoint.Provider -> playProviderQueueAt(resume.index)
            is QueueResumePoint.SingleProvider -> playProviderTrack(resume.track)
            is QueueResumePoint.Local -> {
                if (resume.index in resume.songs.indices) {
                    queue = resume.songs
                    _queueSongs.value = queue
                    _queueCurrentIndex.value = resume.index
                    controller.setMediaItems(queue.map { it.toMediaItem() }, resume.index, 0L)
                    controller.prepare()
                    controller.play()
                }
            }
        }
    }

    private fun stopAtQueueEnd() {
        mediaController?.pause()
        _isPlaying.value = false
        _playWhenReady.value = false
        refreshProgress()
    }

    private fun continueAfterUserQueueFailure() {
        if (!startNextUserQueueEntry()) resumeContextAfterUserQueue()
    }

    /** Mueve la reproducción a [positionMs] dentro de la pista actual. */
    fun seekTo(positionMs: Long) {
        mediaController?.let { controller ->
            controller.seekTo(positionMs.coerceAtLeast(0L))
            refreshProgress()
        }
    }

    /**
     * Enciende o apaga Shuffle sin tocar la cola manual prioritaria.
     * En listas locales, Media3 hace el orden aleatorio; en listas remotas o
     * mixtas, el ViewModel mezcla solo las pistas posteriores a la actual.
     */
    fun toggleShuffle() {
        val controller = mediaController ?: return
        val enabled = !_shuffleEnabled.value
        controller.shuffleModeEnabled = enabled
        _shuffleEnabled.value = enabled

        if (manualQueue.isNotEmpty()) {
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
            refreshNeighbors()
            return
        }

        if (providerQueue.isNotEmpty()) {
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
            refreshNeighbors()
        }
    }

    /** Rota el modo de repetición: apagado → todo → una → apagado. */
    fun cycleRepeat() {
        val controller = mediaController ?: return
        val selectedMode = when (_repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        _repeatMode.value = selectedMode
        // La preferencia se conserva aunque Media3 tenga que usar Repeat Off
        // para que una cola remota/mixta pueda avanzar pista por pista.
        controller.repeatMode = controllerRepeatMode()
    }

    /** Lee posición y duración del controlador (operación barata). */
    private fun refreshProgress() {
        val controller = mediaController ?: return
        _progress.value = PlaybackProgress(
            positionMs = controller.currentPosition.coerceAtLeast(0L),
            durationMs = controller.duration.coerceAtLeast(0L),
        )
    }

    /**
     * Sondea el avance dos veces por segundo mientras suena la música (y más
     * despacio en pausa). Es suficiente para una línea de progreso de 2 dp y
     * no cuesta prácticamente nada.
     */
    private fun startProgressTicker() {
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch {
            var ticks = 0
            while (isActive) {
                refreshProgress()
                // Red de seguridad: si la pista que suena no es la que se está
                // enseñando, se corrige. Algún aviso del reproductor se puede
                // escapar por alto (un salto desde la notificación, un
                // cambio de pista en cola) y el título se quedaría en la
                // canción anterior.
                syncCurrentSong()
                val playing = mediaController?.isPlaying == true
                // Cada 5 s de música se guarda el punto exacto por el que va.
                if (playing && ++ticks >= 10) {
                    ticks = 0
                    savePlaybackState()
                }
                delay(if (playing) 500L else 1500L)
            }
        }
    }

    /**
     * Comprueba que la canción que se enseña sea la que suena en el
     * reproductor y, si no lo es, publica la correcta.
     */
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
     * Mantiene sincronizada la ficha de proveedor con el MediaItem actual.
     *
     * Un MediaItem de una pista descargada puede llevar un id numérico
     * sintético distinto del id del servicio. Los metadatos permiten volver a
     * unirlos y, sobre todo, que al reabrir la app no se pierda la canción.
     */
    private fun reconcileProviderFor(mediaItem: MediaItem?) {
        if (mediaItem == null) return
        val provider = providerTrackFor(mediaItem)
        if (provider != null) {
            _providerTrack.value = provider
            ArtworkRepository.rememberArtwork(provider.asSong(), provider.artworkUrl)
            return
        }
        // Si el elemento es una canción local, no debe arrastrar la ficha del
        // proveedor anterior a la hora de guardar la sesión.
        if (songById(mediaItem.mediaId) != null) _providerTrack.value = null
    }

    /** La ficha de proveedor que corresponde a [mediaItem], si la hay. */
    private fun providerTrackFor(mediaItem: MediaItem?): ProviderTrack? {
        if (mediaItem == null) return null
        val mediaId = mediaItem.mediaId
        val numericId = mediaId.toLongOrNull()
        val matchesId: (ProviderTrack) -> Boolean = { track ->
            track.id == mediaId || track.asSong().id.toString() == mediaId
        }

        _providerTrack.value?.takeIf(matchesId)?.let { return it }
        providerQueue.getOrNull(providerQueueIndex)?.takeIf(matchesId)?.let { return it }
        providerQueue.firstOrNull(matchesId)?.let { return it }

        val saved = prefs.lastProviderTrack
        // Un id positivo es una canción del teléfono (MediaStore). La ficha
        // guardada solo puede ser una pista de proveedor con id no numérico o
        // con el id sintético negativo de una descarga.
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
            // La ficha guardada solo se reconoce por texto cuando el id no es
            // numérico: así una canción local con el mismo título no se
            // confunde con una pista de YouTube.
            if (numericId == null) saved?.let(::add)
        }
        return candidates.firstOrNull { track ->
            track.title.equals(title, ignoreCase = true) &&
                (track.artist.isBlank() || artist.isBlank() ||
                    track.artist.equals(artist, ignoreCase = true))
        }
    }

    /** ¿Esta ficha de proveedor es la del MediaItem que tiene cargado Media3? */
    private fun providerMatchesItem(track: ProviderTrack, mediaItem: MediaItem?): Boolean {
        if (mediaItem == null) return false
        val mediaId = mediaItem.mediaId
        if (track.id == mediaId || track.asSong().id.toString() == mediaId) return true
        if (mediaId.toLongOrNull() != null) return false
        val metadata = mediaItem.mediaMetadata
        val title = metadata.title?.toString()?.trim().orEmpty()
        if (title.isEmpty()) return false
        val artist = metadata.artist?.toString()?.trim().orEmpty()
        return track.title.equals(title, ignoreCase = true) &&
            (track.artist.isBlank() || artist.isBlank() ||
                track.artist.equals(artist, ignoreCase = true))
    }

    /**
     * Convierte un MediaItem del reproductor de vuelta a su [Song].
     *
     * Primero se usan las colas y la biblioteca. Si el MediaItem no se
     * reconoce (por ejemplo, una sesión viva de una versión anterior), sus
     * propios metadatos fabrican una ficha para que la barra nunca se quede
     * vacía mientras haya algo cargado.
     */
    private fun songOf(mediaItem: MediaItem?): Song? {
        if (mediaItem == null) return null
        val id = mediaItem.mediaId.toLongOrNull()
        if (id != null) {
            queue.firstOrNull { it.id == id }?.let { return it }
            songById(mediaItem.mediaId)?.let { return it }
        }
        providerTrackFor(mediaItem)?.let { return it.asSong() }
        return songFromMediaItem(mediaItem)
    }

    /** Una ficha de respaldo construida con lo que viaja en el MediaItem. */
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

    /** ¿El MediaItem cargado corresponde a [song]? */
    private fun mediaItemMatchesSong(mediaItem: MediaItem, song: Song): Boolean {
        if (mediaItem.mediaId.toLongOrNull() == song.id) return true
        providerTrackFor(mediaItem)?.asSong()?.id?.let { return it == song.id }
        return songFromMediaItem(mediaItem)?.id == song.id
    }

    /**
     * Añade la portada comprimida al MediaItem actual sin reiniciar la
     * reproducción. `replaceMediaItem` reutiliza la misma fuente cuando solo
     * cambian los metadatos, así que la notificación se actualiza sin cortar
     * la música.
     */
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

    /**
     * Incluye los metadatos para que la notificación del servicio muestre
     * título, artista, álbum y carátula en vez de "Unknown".
     */
    private fun Song.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri)
            .setIsBrowsable(false)
            .setIsPlayable(true)
        if (duration > 0L) metadata.setDurationMs(duration)
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(metadata.build())
            .build()
    }

    override fun onCleared() {
        super.onCleared()
        // Última oportunidad de dejar guardado dónde iba la música.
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

    /**
     * Suelta la conexión con el servicio de reproducción. Si todavía estaba
     * conectando se cancela el intento; si ya estaba hecha, se cierra el
     * controlador. El try/catch cubre un fallo conocido de media3 cuando la app
     * se cierra justo mientras conecta (el servicio aún no estaba registrado).
     */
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
