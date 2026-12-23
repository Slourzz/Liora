package com.liora.android.ui.screens

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.downloads.DownloadKind
import com.liora.android.data.downloads.DownloadedCollection
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.data.model.Song
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ArtistPageData
import com.liora.android.extensions.model.ProviderArtist
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.extensions.youtube.YoutubeResolver
import com.liora.android.ui.components.AddToPlaylistSheet
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.components.LocalHomeArtworkTracker
import com.liora.android.ui.components.LocalSongRow
import com.liora.android.ui.components.PlaylistAutoArtwork
import com.liora.android.ui.components.QueueSwipeBox
import com.liora.android.ui.components.SearchSkeleton
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.lioraGlass
import com.liora.android.ui.components.lioraGlassTint
import com.liora.android.ui.components.shimmerWhileWorking
import com.liora.android.ui.icons.LioraSettingsTabIcons
import com.liora.android.ui.icons.LioraUiIcons
import com.liora.android.ui.theme.isDark
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.ui.viewmodel.ProviderOrigin
import com.liora.android.ui.viewmodel.UiState
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import java.text.Normalizer
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Texto de ayuda del campo vacío. */
private const val SearchHint = "Canciones, artistas o álbumes"

/** Margen lateral de la página. */
private val PageGutter = 16.dp

/** Alto del campo de búsqueda y del avatar de la cuenta. */
private val SearchFieldHeight = 48.dp
private val AccountAvatarSize = 42.dp

/** Cuántas búsquedas recientes se guardan. */
private const val HistoryMax = 12

/** Cuántos álbumes y listas se enseñan en «Todo» antes de pasar a su filtro. */
private const val ShelfPreview = 4

/** Tipos de entrada del historial. */
private const val KindTrack = "track"
private const val KindArtist = "artist"
private const val KindCollection = "collection"

/** Canciones y playlists del propio teléfono. */
private const val KindLocalTrack = "local_track"
private const val KindLocalPlaylist = "local_playlist"

/** Canciones y colecciones descargadas de un proveedor. */
private const val KindDownload = "download"
private const val KindDownloadCollection = "download_collection"

/** Qué se está buscando: en el telefono o en todo lo que dan los proveedores. */
private enum class SearchScope(val label: String) {
    LIBRARY("Biblioteca"),
    GLOBAL("YT Music"),
}

/**
 * Algo que el usuario abrió o reprodujo desde la búsqueda. Lleva lo justo para
 * dibujar la fila (portada, título, subtítulo) y para volver a abrirla.
 */
private data class RecentEntry(
    val kind: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val providerId: String,
    val id: String,
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val collectionKind: String = "",
) {
    fun sameAs(other: RecentEntry): Boolean =
        kind == other.kind &&
                providerId == other.providerId &&
                if (id.isNotBlank() && other.id.isNotBlank()) {
                    id == other.id
                } else {
                    title.equals(other.title, ignoreCase = true)
                }

    fun toTrack() = ProviderTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUrl = artworkUrl,
        providerId = providerId,
    )

    fun toCollection(): ProviderCollection {
        val resolvedKind = ProviderCollectionKind.values()
            .firstOrNull { it.name == collectionKind }
            ?: ProviderCollectionKind.values().first()
        return ProviderCollection(
            id = id,
            title = title,
            subtitle = subtitle,
            artworkUrl = artworkUrl,
            kind = resolvedKind,
            providerId = providerId,
        )
    }
}

private fun ProviderTrack.toRecent() = RecentEntry(
    kind = KindTrack,
    title = title,
    subtitle = artist.ifBlank { "Canción" },
    artworkUrl = artworkUrl,
    providerId = providerId,
    id = id,
    artist = artist,
    album = album,
    durationMs = durationMs,
)

private fun ProviderArtist.toRecent() = RecentEntry(
    kind = KindArtist,
    title = name,
    subtitle = subtitle.ifBlank { "Artista" },
    artworkUrl = artworkUrl,
    providerId = providerId,
    id = id.orEmpty(),
)

private fun ProviderCollection.toRecent() = RecentEntry(
    kind = KindCollection,
    title = title,
    subtitle = subtitle.ifBlank { "Álbum" },
    artworkUrl = artworkUrl,
    providerId = providerId,
    id = id,
    collectionKind = kind.name,
)

private fun Song.toRecent() = RecentEntry(
    kind = KindLocalTrack,
    title = title,
    subtitle = subtitle.ifBlank { "Canción" },
    artworkUrl = albumArtUri?.toString(),
    providerId = "",
    id = id.toString(),
    artist = displayArtist,
    album = album,
    durationMs = duration,
)

private fun LioraPlaylist.toRecent() = RecentEntry(
    kind = KindLocalPlaylist,
    title = title,
    subtitle = subtitle.ifBlank { "Playlist" },
    artworkUrl = coverUrl,
    providerId = "liora",
    id = id,
    collectionKind = ProviderCollectionKind.PLAYLIST.name,
)

private fun DownloadedTrack.toRecent() = RecentEntry(
    kind = KindDownload,
    title = title,
    subtitle = listOf(artist, album)
        .filter { it.isNotBlank() }
        .joinToString(" • ")
        .ifBlank { "Descargada" },
    artworkUrl = artworkUrl,
    providerId = providerId,
    id = "$providerId:$trackId",
    artist = artist,
    album = album,
    durationMs = durationMs,
)

private fun DownloadedCollection.toRecent() = RecentEntry(
    kind = KindDownloadCollection,
    title = title,
    subtitle = when (kind) {
        DownloadKind.PLAYLIST -> "Playlist descargada"
        DownloadKind.SINGLE -> "Sencillo descargado"
        else -> "Álbum descargado"
    },
    artworkUrl = artworkUrl,
    providerId = providerId,
    id = key,
    artist = artist,
    collectionKind = ProviderCollectionKind.PLAYLIST.name,
)

private fun DownloadedTrack.asProviderTrack() = ProviderTrack(
    id = trackId,
    title = title,
    artist = artist,
    album = album,
    durationMs = durationMs,
    artworkUrl = artworkUrl,
    providerId = providerId,
)

/** Las búsquedas recientes, guardadas en el teléfono. La más nueva va primero. */
private class SearchHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("liora_search_recents", Context.MODE_PRIVATE)

    /** Cada fuente (Biblioteca o YT Music) guarda su propio historial. */
    private fun entriesKey(scope: String): String =
        if (scope == "LIBRARY") "entries_library" else "entries"

    fun read(scope: String): List<RecentEntry> = runCatching {
        val array = JSONArray(prefs.getString(entriesKey(scope), "[]"))
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { json ->
                RecentEntry(
                    kind = json.optString("kind"),
                    title = json.optString("title"),
                    subtitle = json.optString("subtitle"),
                    artworkUrl = json.optString("art").takeIf { it.isNotBlank() },
                    providerId = json.optString("pid"),
                    id = json.optString("id"),
                    artist = json.optString("artist"),
                    album = json.optString("album"),
                    durationMs = json.optLong("dur"),
                    collectionKind = json.optString("ckind"),
                )
            }?.takeIf { it.title.isNotBlank() }
        }
    }.getOrDefault(emptyList())

    fun write(scope: String, items: List<RecentEntry>) {
        val array = JSONArray()
        items.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("kind", entry.kind)
                    put("title", entry.title)
                    put("subtitle", entry.subtitle)
                    put("art", entry.artworkUrl.orEmpty())
                    put("pid", entry.providerId)
                    put("id", entry.id)
                    put("artist", entry.artist)
                    put("album", entry.album)
                    put("dur", entry.durationMs)
                    put("ckind", entry.collectionKind)
                },
            )
        }
        prefs.edit().putString(entriesKey(scope), array.toString()).apply()
    }

    /** Última fuente usada (Biblioteca o YT Music), para recordarla al volver. */
    fun readScope(): String = prefs.getString("scope", null).orEmpty()

    fun writeScope(scope: String) {
        prefs.edit().putString("scope", scope).apply()
    }
}

/**
 * Resultados de la búsqueda dentro de la biblioteca. Además de las canciones
 * del teléfono incluye las playlists (locales y de la cuenta) y todo lo que el
 * usuario haya descargado, para que el buscador no se limite a la música local.
 */
private data class LibraryPlaylistHit(
    val key: String,
    val title: String,
    val subtitle: String,
    val local: LioraPlaylist? = null,
    val remote: ProviderCollection? = null,
    val artworkUrls: List<String?> = emptyList(),
)

private data class LibraryDownloadHit(
    val key: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    val track: DownloadedTrack? = null,
    val collection: DownloadedCollection? = null,
)

private data class LibrarySearchResults(
    val songs: List<Song> = emptyList(),
    val playlists: List<LibraryPlaylistHit> = emptyList(),
    val downloads: List<LibraryDownloadHit> = emptyList(),
)

/**
 * Pantalla de búsqueda con el diseño de BitChord.
 *
 * - Arriba, fijos y sin superponerse a nada: el campo y el avatar de la cuenta.
 * - Vacía: el selector de fuente y las búsquedas recientes, con portada.
 * - Escribiendo: hasta 3 sugerencias con la flecha y, debajo, los resultados.
 * - Enviada: filtros y resultados por secciones.
 */
@Composable
fun SearchScreen(
    viewModel: MusicViewModel,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
    onOpenLocalPlaylist: (String) -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val providerResults by viewModel.providerResults.collectAsState()
    val providerSearching by viewModel.providerSearching.collectAsState()
    val providerCollection by viewModel.providerCollection.collectAsState()
    val searchFilter by viewModel.searchFilter.collectAsState()
    val searchSuggestions by viewModel.searchSuggestions.collectAsState()
    val searchLoadingMore by viewModel.searchLoadingMore.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val downloadedKeys by viewModel.downloadedKeys.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val downloadedCollections by viewModel.downloadedCollections.collectAsState()
    val youtubeLibrary by viewModel.youtubeMusicLibrary.collectAsState()
    val youtubeLikeBusy by viewModel.youtubeLikeBusy.collectAsState()
    val accountAvatar by viewModel.accountAvatarUri.collectAsState()
    val signedIn by viewModel.signedIn.collectAsState()

    val appContext = LocalContext.current
    val historyStore = remember { SearchHistoryStore(appContext) }
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable {
        mutableStateOf(
            SearchScope.entries.firstOrNull { it.name == historyStore.readScope() }
                ?: SearchScope.GLOBAL,
        )
    }
    var showSuggestions by rememberSaveable { mutableStateOf(true) }
    fun selectScope(value: SearchScope) {
        if (scope != value) scope = value
        historyStore.writeScope(value.name)
    }
    var addTrack by remember { mutableStateOf<PlaylistTrack?>(null) }
    var selectedProviderOptions by remember { mutableStateOf<ProviderTrack?>(null) }
    val artistPage by viewModel.openArtistPage.collectAsState()
    val artistDiscography by viewModel.artistDiscography.collectAsState()
    val overlayStateHolder = rememberSaveableStateHolder()
    val focusRequester = remember { FocusRequester() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val topFadeAlpha by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                val headerHeight = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == 0 }?.size?.toFloat() ?: 0f
                if (headerHeight <= 0f) 0f
                else (listState.firstVisibleItemScrollOffset / headerHeight).coerceIn(0f, 1f)
            }
        }
    }
    val keyboard = LocalSoftwareKeyboardController.current

    var history by remember { mutableStateOf(historyStore.read(scope.name)) }
    LaunchedEffect(scope) {
        history = historyStore.read(scope.name)
    }
    fun saveRecent(entry: RecentEntry) {
        history = (listOf(entry) + history.filterNot { it.sameAs(entry) }).take(HistoryMax)
        historyStore.write(scope.name, history)
    }
    fun removeRecent(entry: RecentEntry) {
        history = history.filterNot { it.sameAs(entry) }
        historyStore.write(scope.name, history)
    }
    fun clearHistory() {
        history = emptyList()
        historyStore.write(scope.name, history)
    }

    val songs = (uiState as? UiState.Success)?.songs.orEmpty()
    val needle = query.trim()
    val libraryMatches = remember(needle, songs, playlists, downloads, youtubeLibrary.playlists) {
        if (needle.isEmpty()) {
            LibrarySearchResults()
        } else {
            val wanted = normalizeForMatch(needle)
            fun matches(vararg values: String): Boolean = values.any { value ->
                value.isNotBlank() && normalizeForMatch(value).contains(wanted)
            }
            val linkedRemoteIds = playlists
                .mapNotNull { it.remotePlaylistId?.removePrefix("VL")?.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            LibrarySearchResults(
                songs = songs.filter { matches(it.title, it.artist, it.album) },
                playlists = buildList {
                    playlists
                        .filter { matches(it.title, it.subtitle) }
                        .forEach { playlist ->
                            add(
                                LibraryPlaylistHit(
                                    key = "local-playlist:${playlist.id}",
                                    title = playlist.title,
                                    subtitle = playlist.subtitle,
                                    local = playlist,
                                    artworkUrls = if (playlist.coverPath.isNullOrBlank()) {
                                        playlist.autoCoverUrls
                                    } else {
                                        listOf(playlist.coverPath)
                                    },
                                ),
                            )
                        }
                    youtubeLibrary.playlists
                        .filter { collection ->
                            (collection.id.removePrefix("VL").trim()) !in linkedRemoteIds &&
                                    matches(collection.title, collection.subtitle)
                        }
                        .forEach { collection ->
                            add(
                                LibraryPlaylistHit(
                                    key = "remote-playlist:${collection.providerId}:${collection.id}",
                                    title = collection.title,
                                    subtitle = collection.subtitle.ifBlank { "Playlist" },
                                    remote = collection,
                                    artworkUrls = listOf(collection.artworkUrl),
                                ),
                            )
                        }
                },
                downloads = buildList {
                    downloads
                        .filter { matches(it.title, it.artist, it.album) }
                        .forEach { track ->
                            add(
                                LibraryDownloadHit(
                                    key = "download:${track.providerId}:${track.trackId}:${track.uri}",
                                    title = track.title,
                                    subtitle = listOf(track.artist, track.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • ")
                                        .ifBlank { "Descargada" },
                                    artworkUrl = track.artworkUrl,
                                    track = track,
                                ),
                            )
                        }
                    downloadedCollections
                        .filter { matches(it.title, it.subtitle, it.artist) }
                        .forEach { collection ->
                            add(
                                LibraryDownloadHit(
                                    key = "collection:${collection.key}",
                                    title = collection.title,
                                    subtitle = when (collection.kind) {
                                        DownloadKind.PLAYLIST -> "Playlist descargada"
                                        DownloadKind.SINGLE -> "Sencillo descargado"
                                        else -> "Álbum descargado"
                                    },
                                    artworkUrl = collection.artworkUrl,
                                    collection = collection,
                                ),
                            )
                        }
                },
            )
        }
    }
    val results = libraryMatches.songs
    val hasLibraryResults = results.isNotEmpty() ||
            libraryMatches.playlists.isNotEmpty() ||
            libraryMatches.downloads.isNotEmpty()

    val openCollection = providerCollection?.takeIf { it.origin == ProviderOrigin.SEARCH }

    BackHandler(
        enabled = selectedProviderOptions != null || openCollection != null || artistPage != null,
    ) {
        when {
            selectedProviderOptions != null -> selectedProviderOptions = null
            openCollection != null -> viewModel.closeProviderCollection()
            artistDiscography -> viewModel.setArtistDiscography(false)
            else -> viewModel.closeArtistPage()
        }
    }

    if (openCollection != null) {
        val playFromCollection: (ProviderTrack) -> Unit = { track ->
            val tracks = openCollection.tracks
            if (tracks.isEmpty()) {
                viewModel.playProviderTrack(track)
            } else {
                val index = tracks.indexOfFirst {
                    it.id == track.id && it.providerId == track.providerId
                }.takeIf { it >= 0 }
                    ?: tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                viewModel.playProviderQueue(tracks, index)
            }
        }
        overlayStateHolder.SaveableStateProvider(key = "collection-${openCollection.collection.id}") {
            ProviderCollectionScreen(
                page = openCollection,
                bottomPadding = bottomPadding,
                downloading = downloadProgress,
                downloaded = downloadedKeys,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = { viewModel.closeProviderCollection() },
                onRetry = { viewModel.openProviderCollection(openCollection.collection, openCollection.origin) },
                onPlay = playFromCollection,
                onDownload = { viewModel.downloadProviderTrack(it) },
                onDownloadCollection = { viewModel.downloadProviderCollection(openCollection) },
                onAddToQueue = viewModel::addProviderTrackToQueue,
                onPlayNext = viewModel::playProviderTrackNext,
                onSwipeToLike = viewModel::likeProviderTrack,
                onDeleteCollection = { viewModel.deleteProviderCollection(openCollection.collection) },
            )
        }
        return
    }

    val selectedArtist = artistPage
    if (selectedArtist != null) {
        overlayStateHolder.SaveableStateProvider(key = "artist-${selectedArtist.artist.id ?: selectedArtist.artist.name}") {
            if (artistDiscography) {
                ArtistDiscographyScreen(
                    data = selectedArtist,
                    bottomPadding = bottomPadding,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    onBack = { viewModel.setArtistDiscography(false) },
                    onOpenCollection = { viewModel.openProviderCollection(it) },
                )
            } else {
                ArtistProfileScreen(
                    data = selectedArtist,
                    bottomPadding = bottomPadding,
                    downloading = downloadProgress,
                    downloaded = downloadedKeys,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    onBack = { viewModel.closeArtistPage() },
                    onOpenDiscography = { viewModel.setArtistDiscography(true) },
                    onOpenCollection = { viewModel.openProviderCollection(it) },
                    onPlay = { viewModel.playProviderTrack(it) },
                    onDownload = { viewModel.downloadProviderTrack(it) },
                    onAddToQueue = viewModel::addProviderTrackToQueue,
                    onPlayNext = viewModel::playProviderTrackNext,
                )
            }
        }
        return
    }

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    LaunchedEffect(needle, scope) {
        if (scope == SearchScope.GLOBAL && needle.length >= 2) {
            viewModel.searchProviders(needle)
        } else {
            viewModel.searchProviders("")
        }
    }

    LaunchedEffect(needle, showSuggestions, scope) {
        if (scope == SearchScope.GLOBAL && showSuggestions && needle.length >= 2) {
            viewModel.loadSearchSuggestions(needle)
        } else {
            viewModel.clearSearchSuggestions()
        }
    }

    LaunchedEffect(listState, searchLoadingMore, searchFilter, scope) {
        if (scope != SearchScope.GLOBAL ||
            searchFilter == YoutubeResolver.SearchFilter.ALL
        ) {
            return@LaunchedEffect
        }
        snapshotFlow {
            val layout = listState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) to layout.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (!searchLoadingMore && total > 0 && lastVisible >= total - 3) {
                viewModel.loadMoreProviderSearch()
            }
        }
    }

    val typeahead = scope == SearchScope.GLOBAL && showSuggestions && needle.length >= 2
    val inlineSuggestions = if (typeahead) {
        searchSuggestions.filterNot { it.equals(needle, ignoreCase = true) }.take(3)
    } else {
        emptyList()
    }
    val isAll = searchFilter == YoutubeResolver.SearchFilter.ALL
    val tracks = providerResults.tracks

    val heroArtist: ProviderArtist? = providerResults.artist
        ?: if (isAll) {
            tracks.firstOrNull { it.artist.isNotBlank() }?.let {
                ProviderArtist(
                    name = it.artist,
                    artworkUrl = it.artworkUrl,
                    providerId = it.providerId,
                )
            }
        } else {
            null
        }

    val artistIsTopResult = heroArtist != null && isAll && !typeahead &&
            artistNameMatches(heroArtist.name, needle)
    val orderedTracks = if (artistIsTopResult && heroArtist != null) {
        tracks.sortedByDescending { trackBelongsTo(it.artist, heroArtist.name) }
    } else {
        tracks
    }

    val runSearch: (String) -> Unit = { term ->
        query = term
        showSuggestions = false
        keyboard?.hide()
    }
    val playTrack: (ProviderTrack) -> Unit = { track ->
        saveRecent(track.toRecent())
        viewModel.playProviderTrack(track)
    }
    val openArtist: (ProviderArtist) -> Unit = { artist ->
        saveRecent(artist.toRecent())
        viewModel.openArtistPage(ArtistPageData.from(artist, providerResults))
        keyboard?.hide()
    }
    val openCollectionFromSearch: (ProviderCollection) -> Unit = { collection ->
        saveRecent(collection.toRecent())
        viewModel.openProviderCollection(collection)
        keyboard?.hide()
    }
    val openRecent: (RecentEntry) -> Unit = { entry ->
        when (entry.kind) {
            KindTrack -> playTrack(entry.toTrack())
            KindCollection -> openCollectionFromSearch(entry.toCollection())
            KindLocalTrack -> {
                val song = songs.firstOrNull { it.id.toString() == entry.id }
                if (song != null) {
                    saveRecent(song.toRecent())
                    viewModel.playSong(song)
                } else {
                    runSearch(entry.title)
                }
            }
            KindLocalPlaylist -> onOpenLocalPlaylist(entry.id)
            KindDownload -> downloads
                .firstOrNull { "${it.providerId}:${it.trackId}" == entry.id }
                ?.let { track ->
                    saveRecent(track.toRecent())
                    viewModel.playDownloadedTrack(track)
                }
            KindDownloadCollection -> downloadedCollections
                .firstOrNull { it.key == entry.id }
                ?.let { collection ->
                    saveRecent(collection.toRecent())
                    viewModel.playDownloadedCollection(collection)
                }
            else -> {
                selectScope(SearchScope.GLOBAL)
                runSearch(entry.title)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PageGutter),
            ) {
                SearchField(
                    query = query,
                    onQueryChange = {
                        query = it
                        showSuggestions = true
                        if (searchFilter != YoutubeResolver.SearchFilter.ALL) {
                            viewModel.setSearchFilter(YoutubeResolver.SearchFilter.ALL)
                        }
                    },
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    focusRequester = focusRequester,
                    onSubmit = {
                        showSuggestions = false
                        keyboard?.hide()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(SearchFieldHeight),
                )
                Spacer(modifier = Modifier.width(12.dp))
                AccountAvatar(
                    avatarUrl = accountAvatar,
                    signedIn = signedIn,
                    onClick = { viewModel.startYoutubeSignIn() },
                )
            }

            AnimatedVisibility(
                visible = needle.isEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Box(modifier = Modifier.padding(top = 12.dp)) {
                    PillSegmentedControl(
                        options = SearchScope.entries.map { it.label },
                        selectedIndex = scope.ordinal,
                        onSelect = { index -> selectScope(SearchScope.entries[index]) },
                        modifier = Modifier
                            .padding(horizontal = PageGutter)
                            .fillMaxWidth(),
                        height = 42.dp,
                    )
                }
            }

            AnimatedVisibility(
                visible = scope == SearchScope.GLOBAL && needle.isNotEmpty() && !showSuggestions,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val filters = YoutubeResolver.SearchFilter.entries
                Box(modifier = Modifier.padding(top = 12.dp)) {
                    PillSegmentedControl(
                        options = filters.map { it.label },
                        selectedIndex = filters.indexOf(searchFilter),
                        onSelect = { index -> viewModel.setSearchFilter(filters[index]) },
                        modifier = Modifier
                            .padding(horizontal = PageGutter)
                            .fillMaxWidth(),
                        height = 42.dp,
                        scrollable = true,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                TopFadeBlur(
                    hazeState = hazeState,
                    pageColor = MaterialTheme.colorScheme.background,
                    alpha = topFadeAlpha,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                when {
                    uiState !is UiState.Success -> SearchMessage(
                        title = "Todavía no podemos buscar",
                        message = "Concede el permiso de audio y vuelve a intentarlo.",
                        icon = LioraIcons.Default.Search,
                    )

                    needle.isEmpty() && history.isEmpty() && scope == SearchScope.LIBRARY -> SearchMessage(
                        title = "¿Qué quieres escuchar?",
                        message = "Busca en tus ${songs.size} canciones, tus playlists y todo lo que tengas descargado.",
                        icon = LioraIcons.Default.Search,
                    )

                    needle.isEmpty() && history.isEmpty() -> SearchMessage(
                        title = "Buscar en todo",
                        message = "Busca en los proveedores que hayas instalado: " +
                                "las canciones que no tienes descargadas también se pueden reproducir.",
                        icon = LioraIcons.Default.Search,
                    )

                    needle.isEmpty() -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(collapseConnection),
                        contentPadding = PaddingValues(bottom = bottomPadding + 8.dp),
                    ) {
                        item(key = "recent-header", contentType = "section_title") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = PageGutter, end = 8.dp, top = 16.dp, bottom = 8.dp),
                            ) {
                                Text(
                                    text = "Búsquedas recientes",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Borrar",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { clearHistory() }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                )
                            }
                        }
                        items(
                            items = history,
                            key = { "recent-${it.kind}-${it.providerId}-${it.id}-${it.title}" },
                            contentType = { "recent_row" },
                        ) { entry ->
                            BrowseRow(
                                title = entry.title,
                                subtitle = entry.subtitle,
                                artworkUrl = entry.artworkUrl,
                                circular = false,
                                onClick = { openRecent(entry) },
                                trailing = {
                                    IconButton(onClick = { removeRecent(entry) }) {
                                        Icon(
                                            imageVector = LioraIcons.Rounded.Close,
                                            contentDescription = "Quitar «${entry.title}» de las recientes",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                },
                            )
                        }
                    }

                    scope == SearchScope.LIBRARY && !hasLibraryResults -> SearchMessage(
                        title = "Sin resultados",
                        message = "No hay nada que coincida con «$needle».",
                        icon = LioraIcons.Default.MusicNote,
                    )

                    scope == SearchScope.GLOBAL &&
                            providerResults.isEmpty &&
                            !providerSearching &&
                            inlineSuggestions.isEmpty() -> SearchMessage(
                        title = "Sin resultados",
                        message = "Ningún proveedor ha encontrado «$needle».",
                        icon = LioraIcons.Default.MusicNote,
                    )

                    else -> LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(collapseConnection),
                        contentPadding = PaddingValues(bottom = bottomPadding + 8.dp),
                    ) {
                        if (scope == SearchScope.LIBRARY) {
                            if (libraryMatches.playlists.isNotEmpty()) {
                                item(key = "library-playlists-title", contentType = "section_title") {
                                    SearchSectionHeader("Playlists")
                                }
                                items(
                                    items = libraryMatches.playlists,
                                    key = { it.key },
                                    contentType = { "library_playlist_row" },
                                ) { hit ->
                                    BrowseRow(
                                        title = hit.title,
                                        subtitle = hit.subtitle,
                                        artworkUrl = hit.artworkUrls.firstOrNull(),
                                        circular = false,
                                        onClick = {
                                            val remote = hit.remote
                                            val local = hit.local
                                            when {
                                                remote != null -> openCollectionFromSearch(remote)
                                                local != null -> {
                                                    saveRecent(local.toRecent())
                                                    onOpenLocalPlaylist(local.id)
                                                }
                                            }
                                        },
                                        artwork = { artworkModifier ->
                                            PlaylistAutoArtwork(
                                                artworkUrls = hit.artworkUrls,
                                                modifier = artworkModifier,
                                                cornerRadius = 8.dp,
                                                iconSize = 22.dp,
                                            )
                                        },
                                    )
                                }
                            }

                            if (libraryMatches.downloads.isNotEmpty()) {
                                item(key = "library-downloads-title", contentType = "section_title") {
                                    SearchSectionHeader("Descargas")
                                }
                                items(
                                    items = libraryMatches.downloads,
                                    key = { it.key },
                                    contentType = { "library_download_row" },
                                ) { hit ->
                                    val downloadedTrack = hit.track
                                    if (downloadedTrack != null) {
                                        ProviderRow(
                                            title = hit.title,
                                            subtitle = hit.subtitle,
                                            artworkUrl = hit.artworkUrl,
                                            onClick = {
                                                saveRecent(downloadedTrack.toRecent())
                                                viewModel.playDownloadedTrack(downloadedTrack)
                                            },
                                            onAddToQueue = {
                                                viewModel.addProviderTrackToQueue(
                                                    downloadedTrack.asProviderTrack(),
                                                )
                                            },
                                            onSwipeToLike = {
                                                viewModel.likeProviderTrack(
                                                    downloadedTrack.asProviderTrack(),
                                                )
                                            },
                                            onMore = {
                                                selectedProviderOptions =
                                                    downloadedTrack.asProviderTrack()
                                            },
                                        )
                                    } else {
                                        BrowseRow(
                                            title = hit.title,
                                            subtitle = hit.subtitle,
                                            artworkUrl = hit.artworkUrl,
                                            circular = false,
                                            onClick = {
                                                hit.collection?.let { collection ->
                                                    saveRecent(collection.toRecent())
                                                    viewModel.playDownloadedCollection(collection)
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            if (results.isNotEmpty()) {
                                if (libraryMatches.playlists.isNotEmpty() ||
                                    libraryMatches.downloads.isNotEmpty()
                                ) {
                                    item(key = "library-songs-title", contentType = "section_title") {
                                        SearchSectionHeader("Canciones")
                                    }
                                }
                                items(
                                    items = results,
                                    key = { it.id },
                                    contentType = { "local_song_row" },
                                ) { song ->
                                    LocalSongRow(
                                        song = song,
                                        onClick = {
                                            saveRecent(song.toRecent())
                                            viewModel.playSong(song)
                                        },
                                        liquidGlass = liquidGlass,
                                        backdrop = backdrop,
                                        onAddToPlaylist = { addTrack = PlaylistTrack.from(it) },
                                        onAddToQueue = viewModel::addSongToQueue,
                                        onPlayNext = viewModel::playSongNext,
                                        onSwipeToLike = viewModel::likeSong,
                                        modifier = Modifier,
                                        subtitle = song.subtitle,
                                        isCurrent = song.id == currentSong?.id,
                                        isPlaying = isPlaying,
                                    )
                                }
                            }
                        } else if (typeahead) {
                            items(
                                items = inlineSuggestions,
                                key = { "suggestion-$it" },
                                contentType = { "suggestion_row" },
                            ) { suggestion ->
                                TermRow(
                                    term = suggestion,
                                    onClick = { runSearch(suggestion) },
                                    onFill = {
                                        query = suggestion
                                        showSuggestions = true
                                    },
                                )
                            }

                            if (providerSearching && providerResults.isEmpty) {
                                item(key = "provider-skeleton", contentType = "loading_skeleton") {
                                    SearchSkeleton(modifier = Modifier.padding(top = 8.dp))
                                }
                            }

                            items(
                                items = tracks.take(2),
                                key = { "ta-${it.providerId}-${it.id}" },
                                contentType = { "provider_row" },
                            ) { track ->
                                ProviderRow(
                                    title = track.title,
                                    subtitle = listOf(track.artist, track.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    artworkUrl = track.artworkUrl,
                                    onClick = { playTrack(track) },
                                    onAddToQueue = { viewModel.addProviderTrackToQueue(track) },
                                    onSwipeToLike = { viewModel.likeProviderTrack(track) },
                                    onMore = { selectedProviderOptions = track },
                                    showMore = false,
                                )
                            }
                            if (heroArtist != null && !providerResults.isEmpty) {
                                item(key = "ta-artist", contentType = "artist_row") {
                                    BrowseRow(
                                        title = heroArtist.name,
                                        subtitle = heroArtist.subtitle.ifBlank { "Artista" },
                                        artworkUrl = heroArtist.artworkUrl,
                                        circular = true,
                                        onClick = { openArtist(heroArtist) },
                                    )
                                }
                            }
                            items(
                                items = tracks.drop(2).take(10),
                                key = { "ta-${it.providerId}-${it.id}" },
                                contentType = { "provider_row" },
                            ) { track ->
                                ProviderRow(
                                    title = track.title,
                                    subtitle = listOf(track.artist, track.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" • "),
                                    artworkUrl = track.artworkUrl,
                                    onClick = { playTrack(track) },
                                    onAddToQueue = { viewModel.addProviderTrackToQueue(track) },
                                    onSwipeToLike = { viewModel.likeProviderTrack(track) },
                                    onMore = { selectedProviderOptions = track },
                                    showMore = false,
                                )
                            }
                        } else {
                            if (providerSearching && providerResults.isEmpty) {
                                item(key = "provider-skeleton", contentType = "loading_skeleton") {
                                    SearchSkeleton(modifier = Modifier.padding(top = 8.dp))
                                }
                            }

                            if (!providerResults.isEmpty) {
                                if (artistIsTopResult && heroArtist != null) {
                                    item(key = "artist-top-result", contentType = "artist_hero") {
                                        ArtistHeroCard(
                                            artist = heroArtist,
                                            onOpen = { openArtist(heroArtist) },
                                            onPlay = {
                                                val own = tracks.filter {
                                                    trackBelongsTo(it.artist, heroArtist.name)
                                                }.ifEmpty { tracks }
                                                if (own.isNotEmpty()) {
                                                    saveRecent(heroArtist.toRecent())
                                                    viewModel.playProviderQueue(own, 0)
                                                }
                                            },
                                        )
                                    }
                                }
                                if (orderedTracks.isNotEmpty()) {
                                    if (isAll) {
                                        item(key = "provider-songs-title", contentType = "section_title") {
                                            SearchSectionHeader("Canciones")
                                        }
                                    }
                                    items(
                                        items = orderedTracks,
                                        key = { "ext-${it.providerId}-${it.id}" },
                                        contentType = { "provider_row" },
                                    ) { track ->
                                        ProviderRow(
                                            title = track.title,
                                            subtitle = listOf(track.artist, track.album)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            artworkUrl = track.artworkUrl,
                                            onClick = { playTrack(track) },
                                            onAddToQueue = { viewModel.addProviderTrackToQueue(track) },
                                            onSwipeToLike = { viewModel.likeProviderTrack(track) },
                                            onMore = { selectedProviderOptions = track },
                                        )
                                    }
                                }

                                if (heroArtist != null && !artistIsTopResult) {
                                    if (isAll) {
                                        item(key = "provider-artist-title", contentType = "section_title") {
                                            SearchSectionHeader("Artistas")
                                        }
                                    }
                                    item(key = "provider-artist", contentType = "artist_row") {
                                        BrowseRow(
                                            title = heroArtist.name,
                                            subtitle = heroArtist.subtitle.ifBlank { "Artista" },
                                            artworkUrl = heroArtist.artworkUrl,
                                            circular = true,
                                            onClick = { openArtist(heroArtist) },
                                        )
                                    }
                                }

                                val albums = if (isAll) {
                                    providerResults.albums.take(ShelfPreview)
                                } else {
                                    providerResults.albums
                                }
                                if (albums.isNotEmpty()) {
                                    if (isAll) {
                                        item(key = "provider-albums-title", contentType = "section_title") {
                                            SearchSectionHeader("Álbumes")
                                        }
                                    }
                                    items(
                                        items = albums,
                                        key = { "album-${it.providerId}-${it.id}" },
                                        contentType = { "album_row" },
                                    ) { collection ->
                                        BrowseRow(
                                            title = collection.title,
                                            subtitle = collection.subtitle.ifBlank { "Álbum" },
                                            artworkUrl = collection.artworkUrl,
                                            circular = false,
                                            onClick = { openCollectionFromSearch(collection) },
                                        )
                                    }
                                }

                                val lists = if (isAll) {
                                    providerResults.playlists.take(ShelfPreview)
                                } else {
                                    providerResults.playlists
                                }
                                if (lists.isNotEmpty()) {
                                    if (isAll) {
                                        item(key = "provider-playlists-title", contentType = "section_title") {
                                            SearchSectionHeader("Listas")
                                        }
                                    }
                                    items(
                                        items = lists,
                                        key = { "playlist-${it.providerId}-${it.id}" },
                                        contentType = { "playlist_row" },
                                    ) { collection ->
                                        BrowseRow(
                                            title = collection.title,
                                            subtitle = collection.subtitle.ifBlank { "Lista" },
                                            artworkUrl = collection.artworkUrl,
                                            circular = false,
                                            onClick = { openCollectionFromSearch(collection) },
                                        )
                                    }
                                }

                                if (!isAll && searchLoadingMore) {
                                    item(key = "provider-loading-more", contentType = "loading_more") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "results-bottom-air", contentType = "bottom_spacer") {
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }

        val optionsTrack = selectedProviderOptions
        if (optionsTrack != null) {
            val likedPlaylist = playlists.firstOrNull {
                it.id == "liora-liked-songs" || it.title.equals("Me gusta", ignoreCase = true)
            }
            val isLiked = likedPlaylist?.contains(PlaylistTrack.from(optionsTrack)) == true
            val matchingAlbum = providerResults.albums.firstOrNull {
                it.title.equals(optionsTrack.album, ignoreCase = true) &&
                        (it.providerId.isBlank() || optionsTrack.providerId.isBlank() || it.providerId == optionsTrack.providerId)
            } ?: providerResults.albums.firstOrNull {
                it.title.equals(optionsTrack.album, ignoreCase = true)
            }
            ProviderTrackOptionsSheet(
                track = optionsTrack,
                isLiked = isLiked,
                likeBusy = youtubeLikeBusy,
                downloaded = optionsTrack.isMarkedDownloaded(downloadedKeys),
                downloadProgress = downloadProgress[optionsTrack.downloadKey()],
                canOpenAlbum = matchingAlbum != null,
                onDismiss = { selectedProviderOptions = null },
                onOpenAlbum = {
                    selectedProviderOptions = null
                    matchingAlbum?.let {
                        viewModel.openProviderCollection(it)
                        keyboard?.hide()
                    }
                },
                onOpenArtist = {
                    val artistName = optionsTrack.artist.trim()
                    if (artistName.isNotEmpty()) {
                        val artist = providerResults.artist?.takeIf {
                            it.name.equals(artistName, ignoreCase = true) &&
                                    (it.providerId.isBlank() || optionsTrack.providerId.isBlank() || it.providerId == optionsTrack.providerId)
                        } ?: ProviderArtist(
                            name = artistName,
                            artworkUrl = optionsTrack.artworkUrl,
                            providerId = optionsTrack.providerId,
                        )
                        val artistTracks = (
                                providerResults.tracks.filter { it.artist.equals(artistName, ignoreCase = true) } + optionsTrack
                                ).distinctBy { "${it.providerId}:${it.id}" }
                        val artistAlbums = providerResults.albums.filter {
                            it.subtitle.contains(artistName, ignoreCase = true) ||
                                    it.title.equals(optionsTrack.album, ignoreCase = true)
                        }
                        val artistResults = providerResults.copy(
                            tracks = artistTracks,
                            albums = artistAlbums,
                            artist = artist,
                        )
                        viewModel.openArtistPage(ArtistPageData.from(artist, artistResults))
                        keyboard?.hide()
                    }
                    selectedProviderOptions = null
                },
                onAddToQueue = {
                    viewModel.addProviderTrackToQueue(optionsTrack)
                    selectedProviderOptions = null
                },
                onPlayNext = {
                    viewModel.playProviderTrackNext(optionsTrack)
                    selectedProviderOptions = null
                },
                onAddToPlaylist = {
                    addTrack = PlaylistTrack.from(optionsTrack)
                    selectedProviderOptions = null
                },
                onToggleLike = {
                    viewModel.toggleProviderTrackLiked(optionsTrack, isLiked)
                    selectedProviderOptions = null
                },
                onDownload = {
                    viewModel.downloadProviderTrack(optionsTrack)
                    selectedProviderOptions = null
                },
            )
        }

        AddToPlaylistSheet(
            track = addTrack,
            playlists = playlists,
            onDismiss = { addTrack = null },
            onConfirm = { selected ->
                val track = addTrack
                addTrack = null
                if (track != null) viewModel.addTrackToPlaylists(selected, track)
            },
        )
    }
}

/**
 * El selector de BitChord: una pista redondeada con una píldora que se desliza
 * hasta la opción elegida. Con [scrollable] las opciones toman su ancho natural
 * y la pista se desplaza; sin él, se reparten el ancho a partes iguales.
 */
@Composable
private fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    scrollable: Boolean = false,
) {
    if (options.isEmpty()) return
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.isDark
    val trackColor = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    val pillColor = if (dark) Color.White.copy(alpha = 0.20f) else Color.White

    val starts = remember(options.size) {
        mutableStateListOf<Int>().apply { repeat(options.size) { add(0) } }
    }
    val widths = remember(options.size) {
        mutableStateListOf<Int>().apply { repeat(options.size) { add(0) } }
    }
    val index = selectedIndex.coerceIn(0, options.lastIndex)
    val ready = widths[index] > 0

    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(ready) { if (ready) settled = true }
    val spec: AnimationSpec<Int> = if (settled) {
        spring<Int>(dampingRatio = 0.82f, stiffness = 520f)
    } else {
        snap<Int>()
    }
    val pillX by animateIntAsState(starts[index], spec, label = "píldora x")
    val pillWidth by animateIntAsState(widths[index], spec, label = "píldora ancho")
    val scroll = rememberScrollState()

    val body: @Composable () -> Unit = {
        Box(modifier = if (scrollable) Modifier.fillMaxHeight() else Modifier.fillMaxSize()) {
            if (ready) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(pillX, 0) }
                        .width(with(density) { pillWidth.toDp() })
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(pillColor),
                )
            }
            Row(modifier = if (scrollable) Modifier.fillMaxHeight() else Modifier.fillMaxSize()) {
                options.forEachIndexed { i, label ->
                    val selected = i == index
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .then(if (scrollable) Modifier else Modifier.weight(1f))
                            .fillMaxHeight()
                            .onGloballyPositioned { coordinates ->
                                starts[i] = coordinates.positionInParent().x.roundToInt()
                                widths[i] = coordinates.size.width
                            }
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) { onSelect(i) }
                            .padding(horizontal = 18.dp),
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .height(height)
            .clip(CircleShape)
            .background(trackColor)
            .padding(3.dp),
    ) {
        if (scrollable) {
            Box(modifier = Modifier.fillMaxHeight().horizontalScroll(scroll)) { body() }
        } else {
            body()
        }
    }
}

/**
 * La foto de la cuenta de YouTube Music, a la derecha del campo. Sin sesión
 * muestra una silueta y, al tocarla, abre el inicio de sesión.
 */
@Composable
private fun AccountAvatar(
    avatarUrl: String?,
    signedIn: Boolean,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(AccountAvatarSize)
            .clip(CircleShape)
            .clickable(enabled = !signedIn, onClick = onClick),
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            ProviderArtwork(
                artworkUrl = avatarUrl,
                iconSize = 20.dp,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            ) {
                Icon(
                    imageVector = LioraIcons.Default.Person,
                    contentDescription = "Iniciar sesión en YouTube Music",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/**
 * Una sugerencia: lupa, texto y la flecha del final, que lleva el texto al
 * campo para seguir escribiendo. Tocar la fila lanza la búsqueda.
 */
@Composable
private fun TermRow(
    term: String,
    onClick: () -> Unit,
    onFill: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = PageGutter, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = LioraIcons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(18.dp))
        Text(
            text = term,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onFill),
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.NorthWest,
                contentDescription = "Usar «$term» en el campo",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Cabecera de una sección de resultados: texto pequeño y discreto. */
@Composable
private fun SearchSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = PageGutter,
            end = PageGutter,
            top = 14.dp,
            bottom = 8.dp,
        ),
    )
}

/**
 * Una fila de artista, álbum, lista o reciente: portada de 52 dp (circular en
 * los artistas), título y subtítulo, y un botón opcional al final.
 */
@Composable
private fun BrowseRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    circular: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    artwork: (@Composable (Modifier) -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                start = PageGutter,
                end = if (trailing != null) 4.dp else PageGutter,
                top = 7.dp,
                bottom = 7.dp,
            ),
    ) {
        val artworkModifier = Modifier
            .size(52.dp)
            .clip(if (circular) CircleShape else RoundedCornerShape(8.dp))
        if (artwork != null) {
            artwork(artworkModifier)
        } else {
            ProviderArtwork(
                artworkUrl = artworkUrl,
                iconSize = 22.dp,
                modifier = artworkModifier,
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

/** Texto comparable: sin acentos, en minúsculas y sin signos. */
private fun normalizeForMatch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .lowercase()
        .replace("[^\\p{L}\\p{N}]+".toRegex(), " ")
        .trim()

/** El artista se llama igual que la búsqueda, o su nombre empieza por ella. */
private fun artistNameMatches(name: String, query: String): Boolean {
    val artist = normalizeForMatch(name)
    val wanted = normalizeForMatch(query)
    if (artist.isEmpty() || wanted.isEmpty()) return false
    return artist == wanted || (wanted.length >= 3 && artist.startsWith(wanted))
}

/** La pista la firma ese artista (también si es una colaboración). */
private fun trackBelongsTo(trackArtist: String, artistName: String): Boolean {
    val artist = normalizeForMatch(artistName)
    return artist.isNotEmpty() && normalizeForMatch(trackArtist).contains(artist)
}

/**
 * El artista como resultado principal: foto circular grande, nombre y un botón
 * para reproducir sus canciones. Tocar la tarjeta abre su ficha.
 */
@Composable
private fun ArtistHeroCard(
    artist: ProviderArtist,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onOpen),
        ) {
            ProviderArtwork(
                artworkUrl = artist.artworkUrl,
                iconSize = 36.dp,
                maxSizePx = 512,
                modifier = Modifier
                    .size(104.dp)
                    .clip(CircleShape),
            )
            Spacer(modifier = Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = artist.subtitle.ifBlank { "Artista" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(42.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onBackground)
                .clickable(onClick = onPlay)
                .padding(start = 14.dp, end = 20.dp),
        ) {
            Icon(
                imageVector = LioraIcons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.background,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Reproducir",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.background,
            )
        }
    }
}

/**
 * Campo de búsqueda: píldora con la lupa a la izquierda (también envía la
 * búsqueda) y la X a la derecha, que borra y deja el teclado listo.
 */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fieldTint = lioraGlassTint()
    val keyboard = LocalSoftwareKeyboardController.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .lioraGlass(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                surfaceColor = fieldTint,
                shape = CircleShape,
                showShadow = true,
                shadowRadius = 10.dp,
            )
            .padding(start = 8.dp, end = 12.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(enabled = query.isNotBlank(), onClick = onSubmit),
        ) {
            Icon(
                imageVector = LioraIcons.Default.Search,
                contentDescription = "Buscar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))

        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = SearchHint,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }

        if (query.isNotEmpty()) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable {
                        onQueryChange("")
                        focusRequester.requestFocus()
                        keyboard?.show()
                    },
            ) {
                Icon(
                    imageVector = LioraIcons.Default.Clear,
                    contentDescription = "Borrar búsqueda",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Una fila de resultado de un proveedor externo: plana, con portada de 52 dp. */
@Composable
private fun ProviderRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    onAddToQueue: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    showMore: Boolean = true,
    onSwipeToLike: (() -> Unit)? = null,
) {
    QueueSwipeBox(
        key = title,
        onAddToQueue = onAddToQueue,
        onSwipeToLike = onSwipeToLike,
        modifier = modifier,
    ) { swipeModifier ->
        Row(
            modifier = swipeModifier
                .clickable(onClick = onClick)
                .padding(
                    start = PageGutter,
                    end = if (showMore) 4.dp else PageGutter,
                    top = 7.dp,
                    bottom = 7.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderArtwork(
                artworkUrl = artworkUrl,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (showMore) {
                IconButton(onClick = onMore) {
                    Icon(
                        imageVector = LioraIcons.Default.MoreVert,
                        contentDescription = "Más opciones",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }
    }
}

/**
 * Menú contextual compartido para las pistas de Búsqueda global.
 * La portada de la pista seleccionada compone el fondo del panel; fuera de
 * la hoja no se aplica scrim ni efecto backdrop.
 */
@Composable
private fun ProviderTrackOptionsSheet(
    track: ProviderTrack,
    isLiked: Boolean,
    likeBusy: Boolean,
    downloaded: Boolean,
    downloadProgress: Float?,
    canOpenAlbum: Boolean,
    onDismiss: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
) {
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = screenHeight * 0.88f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { },
        ) {
            SmartArtwork(
                source = track.artworkUrl,
                iconSize = 48.dp,
                maxSizePx = 512,
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 1.22f
                        scaleY = 1.22f
                    }
                    .blur(38.dp),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.34f),
                            0.42f to Color.Black.copy(alpha = 0.70f),
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.88f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 26.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.52f)),
                    )
                }
                Row(
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 17.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmartArtwork(
                        source = track.artworkUrl,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(11.dp)),
                        iconSize = 24.dp,
                        maxSizePx = 192,
                    )
                    Spacer(Modifier.width(13.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = listOf(track.artist, track.album)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    ProviderTrackOptionRow(
                        iconVector = LioraSettingsTabIcons.LocalMusicFolder.filled,
                        title = "Ir al álbum",
                        subtitle = track.album.takeIf { it.isNotBlank() },
                        enabled = canOpenAlbum,
                        onClick = onOpenAlbum,
                    )
                    ProviderTrackOptionRow(
                        iconVector = LioraSettingsTabIcons.AccountCircle.filled,
                        title = "Ir al artista",
                        subtitle = track.artist,
                        enabled = track.artist.isNotBlank(),
                        onClick = onOpenArtist,
                    )
                    ProviderTrackOptionsDivider()
                    ProviderTrackOptionRow(
                        iconVector = LioraSettingsTabIcons.AutoMix.filled,
                        title = "Agregar a la cola",
                        onClick = onAddToQueue,
                    )
                    ProviderTrackOptionRow(
                        iconVector = LioraSettingsTabIcons.LyricsStyle.filled,
                        title = "Reproducir después",
                        onClick = onPlayNext,
                    )
                    ProviderTrackOptionsDivider()
                    ProviderTrackOptionRow(
                        iconVector = LioraSettingsTabIcons.Extensions.filled,
                        title = "Agregar a playlist",
                        onClick = onAddToPlaylist,
                    )
                    ProviderTrackOptionRow(
                        iconVector = if (isLiked) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
                        title = if (isLiked) "Eliminar de Me gusta" else "Agregar a tus me gusta",
                        enabled = !likeBusy,
                        onClick = onToggleLike,
                    )
                    ProviderTrackOptionsDivider()
                    ProviderTrackOptionRow(
                        iconVector = LioraSettingsTabIcons.Database.filled,
                        title = when {
                            downloaded -> "Ya descargada"
                            downloadProgress != null -> "Descargando canción…"
                            else -> "Descargar canción"
                        },
                        enabled = !downloaded && downloadProgress == null,
                        onClick = onDownload,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderTrackOptionRow(
    iconVector: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconVector != null) {
            Icon(
                imageVector = iconVector,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (enabled) 0.94f else 0.34f),
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(17.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.42f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    color = Color.White.copy(alpha = if (enabled) 0.60f else 0.28f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProviderTrackOptionsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .height(1.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.20f)),
    )
}

/**
 * La portada de una pista de un proveedor.
 *
 * La baja la propia app (no la extensión): el proveedor solo dice de dónde
 * es, y la app se encarga de cogerla y de cachearla.
 */
@Composable
internal fun ProviderArtwork(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    maxSizePx: Int = 256,
) {
    val context = LocalContext.current
    val tracker = LocalHomeArtworkTracker.current
    var bitmap by remember(artworkUrl, maxSizePx) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(artworkUrl, maxSizePx) {
        mutableStateOf(!artworkUrl.isNullOrBlank())
    }

    LaunchedEffect(artworkUrl, maxSizePx, tracker) {
        val key = artworkUrl
            ?.takeIf(String::isNotBlank)
            ?.let { "provider:$it@$maxSizePx" }
        if (key != null) tracker?.register(key)
        loading = !artworkUrl.isNullOrBlank()
        try {
            bitmap = artworkUrl?.let { url ->
                runCatching {
                    withContext(Dispatchers.IO) {
                        ProviderArtworkLoader.load(context, url, maxSizePx)?.asImageBitmap()
                    }
                }.getOrNull()
            }
        } finally {
            loading = false
            if (key != null) tracker?.complete(key)
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        when {
            image != null -> Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .shimmerWhileWorking(durationMs = 1200, baseAlpha = 1f),
            )

            else -> Icon(
                imageVector = LioraIcons.Default.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/** Mensaje centrado para los estados sin lista (pista, sin resultados…). */
@Composable
private fun SearchMessage(
    title: String,
    message: String,
    icon: ImageVector,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 32.dp, end = 32.dp, top = 24.dp),
    ) {
        Spacer(modifier = Modifier.weight(1f))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.weight(1.4f))
    }
}