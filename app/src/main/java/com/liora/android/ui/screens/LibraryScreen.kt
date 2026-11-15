package com.liora.android.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.data.downloads.DownloadKind
import com.liora.android.data.downloads.DownloadedCollection
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.data.model.Song
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.AddToPlaylistSheet
import com.liora.android.ui.components.DownloadedCheck
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.LocalSongRow
import com.liora.android.ui.components.PlaylistEditorDialog
import com.liora.android.ui.components.LocalShimmerMotionEnabled
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.SongArtworkBox
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.ui.viewmodel.ProviderCollectionPage
import com.liora.android.ui.viewmodel.YoutubeMusicLibraryState
import com.liora.android.ui.viewmodel.UiState
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Biblioteca de Liora.
 *
 * La portada es un resumen: descargas, álbumes, sencillos, artistas, playlists
 * y canciones del teléfono. Cada sección tiene su «Ver más» y una pantalla
 * propia. Las fichas de álbum y las playlists comparten el mismo diseño para
 * que la app se sienta como una sola biblioteca y no como pantallas sueltas.
 */
@Composable
fun LibraryScreen(
    viewModel: MusicViewModel,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
    onOpenDownloads: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val avatarUri by viewModel.accountAvatarUri.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val collections by viewModel.downloadedCollections.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    val youtubeSignedIn by viewModel.signedIn.collectAsState()
    val youtubeLibrary by viewModel.youtubeMusicLibrary.collectAsState()
    val openProviderCollection by viewModel.providerCollection.collectAsState()
    val collectionDownloading by viewModel.downloadProgress.collectAsState()
    val downloadedProviderTracks by viewModel.downloadedKeys.collectAsState()

    // Las colecciones remotas usan el mismo reproductor/cola que Inicio y Búsqueda.
    val remoteCollection = openProviderCollection
    if (remoteCollection != null) {
        val playFromCollection: (ProviderTrack) -> Unit = { track ->
            val tracks = remoteCollection.tracks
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
        BackHandler(enabled = true) { viewModel.closeProviderCollection() }
        ProviderCollectionScreen(
            page = remoteCollection,
            bottomPadding = bottomPadding,
            downloading = collectionDownloading,
            downloaded = downloadedProviderTracks,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = { viewModel.closeProviderCollection() },
            onRetry = { viewModel.openProviderCollection(remoteCollection.collection) },
            onPlay = playFromCollection,
            onDownload = viewModel::downloadProviderTrack,
            onDownloadCollection = { viewModel.downloadProviderCollection(remoteCollection) },
            onAddToQueue = viewModel::addProviderTrackToQueue,
            onPlayNext = viewModel::playProviderTrackNext,
        )
        return
    }

    val localSongs = (uiState as? UiState.Success)?.songs.orEmpty()
    var snapshot by remember {
        mutableStateOf(
            LibrarySnapshot(
                releases = emptyList(),
                albums = emptyList(),
                singles = emptyList(),
                artists = emptyList(),
                downloadedReleases = emptyList(),
            ),
        )
    }
    LaunchedEffect(localSongs, downloads, collections) {
        // Agrupar y normalizar miles de pistas no debe ejecutarse dentro de la
        // composición del hilo principal: se calcula en Default y luego se publica.
        snapshot = withContext(Dispatchers.Default) {
            buildLibrarySnapshot(localSongs, downloads, collections)
        }
    }

    // Pequeña pila de navegación: artista → álbum vuelve al artista, no a la
    // portada. Así una biblioteca con muchas fichas no pierde el contexto.
    val pages = remember { mutableStateListOf<LibraryPage>(LibraryPage.Home) }
    val page = pages.lastOrNull() ?: LibraryPage.Home
    val goBack: () -> Unit = {
        if (pages.size > 1) pages.removeAt(pages.lastIndex)
    }
    BackHandler(enabled = pages.size > 1) { goBack() }

    val navigate: (LibraryPage) -> Unit = { destination ->
        pages.add(destination)
    }

    var addTrack by remember { mutableStateOf<PlaylistTrack?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<LioraPlaylist?>(null) }

    val openPlaylistEditor: (LioraPlaylist?) -> Unit = { playlist ->
        editingPlaylist = playlist
        editorOpen = true
    }

    val deletePlaylist: (LioraPlaylist) -> Unit = { playlist ->
        viewModel.deletePlaylist(playlist.id)
        editorOpen = false
        editingPlaylist = null
        val current = pages.lastOrNull()
        if (current is LibraryPage.Playlist && current.id == playlist.id) goBack()
    }

    // Si una ficha deja de existir (por ejemplo, al borrar su última descarga)
    // no se deja al usuario en una pantalla vacía: se vuelve a la anterior.
    LaunchedEffect(page, snapshot, playlists) {
        val orphan = when (page) {
            is LibraryPage.Release -> snapshot.releases.none { it.key == page.key }
            is LibraryPage.Artist -> snapshot.artists.none { it.name == page.name }
            is LibraryPage.Playlist -> playlists.none { it.id == page.id }
            else -> false
        }
        if (orphan) goBack()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = page) {
            LibraryPage.Home -> LibraryHome(
                state = uiState,
                snapshot = snapshot,
                playlists = playlists,
                downloadedTrackCount = downloads.size,
                youtubeSignedIn = youtubeSignedIn,
                youtubeLibrary = youtubeLibrary,
                onRefreshYoutubeLibrary = viewModel::refreshYoutubeMusicLibrary,
                onOpenYoutubeCollection = viewModel::openProviderCollection,
                currentSong = currentSong,
                isPlaying = isPlaying,
                avatarUri = avatarUri,
                viewModel = viewModel,
                onOpenAccount = onOpenAccount,
                onOpenHistory = { navigate(LibraryPage.History) },
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                bottomPadding = bottomPadding,
                collapseConnection = collapseConnection,
                onOpenDownloads = onOpenDownloads,
                onOpenRelease = { navigate(LibraryPage.Release(it.key)) },
                onOpenArtist = { navigate(LibraryPage.Artist(it.name)) },
                onOpenPlaylist = { navigate(LibraryPage.Playlist(it.id)) },
                onCreatePlaylist = { openPlaylistEditor(null) },
                onOpenCategory = { navigate(LibraryPage.Category(it)) },
                onPlaySong = { song -> viewModel.playSongs(localSongs, song) },
                onAddSongToPlaylist = { song -> addTrack = PlaylistTrack.from(song) },
                onAddToQueue = viewModel::addSongToQueue,
                onPlayNext = viewModel::playSongNext,
            )

            LibraryPage.History -> LibraryHistoryScreen(
                viewModel = viewModel,
                songs = localSongs,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = goBack,
            )

            is LibraryPage.Category -> key(current.category) {
                LibraryCategoryScreen(
                category = current.category,
                snapshot = snapshot,
                downloads = downloads,
                playlists = playlists,
                youtubeSignedIn = youtubeSignedIn,
                youtubeLibrary = youtubeLibrary,
                onOpenYoutubeCollection = viewModel::openProviderCollection,
                currentSong = currentSong,
                isPlaying = isPlaying,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                bottomPadding = bottomPadding,
                onBack = goBack,
                onOpenRelease = { navigate(LibraryPage.Release(it.key)) },
                onOpenArtist = { navigate(LibraryPage.Artist(it.name)) },
                onOpenPlaylist = { navigate(LibraryPage.Playlist(it.id)) },
                onCreatePlaylist = { openPlaylistEditor(null) },
                onPlaySong = { song -> viewModel.playSongs(localSongs, song) },
                onAddSongToPlaylist = { song -> addTrack = PlaylistTrack.from(song) },
                onAddToQueue = viewModel::addSongToQueue,
                onPlayNext = viewModel::playSongNext,
                onPlayDownloadedTrack = viewModel::playDownloadedTrack,
                onManageDownloads = onOpenDownloads,
                )
            }

            is LibraryPage.Release -> {
                val release = snapshot.releases.firstOrNull { it.key == current.key }
                if (release != null) {
                    LibraryReleaseRoute(
                        release = release,
                        viewModel = viewModel,
                        bottomPadding = bottomPadding,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        isOnline = isOnline,
                        onBack = goBack,
                        onAddToPlaylist = { provider ->
                            addTrack = PlaylistTrack.from(provider)
                        },
                    )
                }
            }

            is LibraryPage.Artist -> {
                val artist = snapshot.artists.firstOrNull { it.name == current.name }
                if (artist != null) {
                    LibraryArtistScreen(
                        artist = artist,
                        bottomPadding = bottomPadding,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        onBack = goBack,
                        onOpenRelease = { navigate(LibraryPage.Release(it.key)) },
                    )
                }
            }

            is LibraryPage.Playlist -> {
                val playlist = playlists.firstOrNull { it.id == current.id }
                if (playlist != null) {
                    PlaylistScreen(
                        playlist = playlist,
                        downloads = downloads,
                        bottomPadding = bottomPadding,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        isOnline = isOnline,
                        onBack = goBack,
                        onPlay = { index -> viewModel.playPlaylist(playlist, index) },
                        onEdit = { openPlaylistEditor(playlist) },
                        onDelete = { deletePlaylist(playlist) },
                        onRemoveTrack = { track ->
                            viewModel.removePlaylistTrack(playlist.id, track.key)
                        },
                        onAddToPlaylist = { provider ->
                            addTrack = PlaylistTrack.from(provider)
                        },
                    )
                }
            }
        }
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

    if (editorOpen) {
        PlaylistEditorDialog(
            playlist = editingPlaylist,
            onDismiss = {
                editorOpen = false
                editingPlaylist = null
            },
            onSave = { id, title, coverPath, description, privacyStatus ->
                val currentPlaylist = editingPlaylist
                editorOpen = false
                editingPlaylist = null
                if (currentPlaylist == null) {
                    viewModel.createPlaylist(title, coverPath, id, description, privacyStatus) { created ->
                        if (created != null) navigate(LibraryPage.Playlist(created.id))
                    }
                } else {
                    viewModel.updatePlaylist(currentPlaylist.id, title, coverPath, description, privacyStatus)
                }
            },
            onDelete = editingPlaylist?.let { playlist ->
                { deletePlaylist(playlist) }
            },
        )
    }
}

private sealed interface LibraryPage {
    data object Home : LibraryPage
    data object History : LibraryPage
    data class Category(val category: LibraryCategory) : LibraryPage
    data class Release(val key: String) : LibraryPage
    data class Artist(val name: String) : LibraryPage
    data class Playlist(val id: String) : LibraryPage
}

/**
 * Mantiene las actualizaciones frecuentes del progreso de descargas dentro
 * de la ficha del lanzamiento. La portada de Library no se recompone por cada
 * avance de descarga cuando esta ruta no está visible.
 */
@Composable
private fun LibraryReleaseRoute(
    release: LibraryReleaseItem,
    viewModel: MusicViewModel,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    isOnline: Boolean,
    onBack: () -> Unit,
    onAddToPlaylist: (ProviderTrack) -> Unit,
) {
    val downloading by viewModel.downloadProgress.collectAsState()
    val downloaded by viewModel.downloadedKeys.collectAsState()

    LibraryReleaseScreen(
        release = release,
        bottomPadding = bottomPadding,
        liquidGlass = liquidGlass,
        backdrop = backdrop,
        hazeState = hazeState,
        isOnline = isOnline,
        downloadable = !release.isLocal,
        downloading = downloading,
        downloaded = downloaded,
        onBack = onBack,
        onPlay = { index -> playRelease(viewModel, release, index) },
        onDownloadTrack = viewModel::downloadProviderTrack,
        onDownloadAll = {
            if (release.cached != null) {
                viewModel.downloadProviderCollection(
                    ProviderCollectionPage(
                        collection = release.cached.asProviderCollection(),
                        tracks = release.cached.tracks,
                        loading = false,
                    ),
                )
            } else {
                release.tracks
                    .filterNot { it.offlinePlayable }
                    .mapNotNull { it.providerTrack }
                    .forEach(viewModel::downloadProviderTrack)
            }
        },
        onAddToPlaylist = onAddToPlaylist,
        onAddToQueue = viewModel::addProviderTrackToQueue,
        onPlayNext = viewModel::playProviderTrackNext,
    )
}

private enum class LibraryCategory(val title: String) {
    PLAYLISTS("Playlists"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    SONGS("Canciones"),
    DOWNLOADS("Descargas"),
    // Conservado para rutas antiguas; la interfaz ahora integra sencillos en Álbumes.
    SINGLES("Sencillos"),
}

private data class LibrarySnapshot(
    val releases: List<LibraryReleaseItem>,
    val albums: List<LibraryReleaseItem>,
    val singles: List<LibraryReleaseItem>,
    val artists: List<LibraryArtistItem>,
    val downloadedReleases: List<LibraryReleaseItem>,
)

@Composable
private fun LibraryHome(
    state: UiState,
    snapshot: LibrarySnapshot,
    playlists: List<LioraPlaylist>,
    downloadedTrackCount: Int,
    youtubeSignedIn: Boolean,
    youtubeLibrary: YoutubeMusicLibraryState,
    onRefreshYoutubeLibrary: () -> Unit,
    onOpenYoutubeCollection: (ProviderCollection) -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    avatarUri: String?,
    viewModel: MusicViewModel,
    onOpenAccount: () -> Unit,
    onOpenHistory: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
    onOpenDownloads: () -> Unit,
    onOpenRelease: (LibraryReleaseItem) -> Unit,
    onOpenArtist: (LibraryArtistItem) -> Unit,
    onOpenPlaylist: (LioraPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenCategory: (LibraryCategory) -> Unit,
    onPlaySong: (Song) -> Unit,
    onAddSongToPlaylist: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
) {
    val songs = (state as? UiState.Success)?.songs.orEmpty()
    val albumItems = remember(snapshot.albums, snapshot.singles, youtubeLibrary.albums) {
        buildUnifiedAlbums(snapshot.albums + snapshot.singles, youtubeLibrary.albums)
    }
    val playlistItems = remember(playlists, youtubeLibrary.playlists, youtubeSignedIn) {
        buildUnifiedPlaylists(playlists, youtubeLibrary.playlists, youtubeSignedIn)
    }
    val playlistGridEntries = remember(playlistItems) {
        (listOf<UnifiedPlaylistItem?>(null) + playlistItems.take(7)).chunked(2)
    }
    val artistItems = remember(snapshot.artists, youtubeLibrary.artists) {
        buildUnifiedArtists(snapshot.artists, youtubeLibrary.artists)
    }
    val listState = rememberLazyListState()
    val topFadeAlpha by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else {
                val headerHeight = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == 0 }?.size?.toFloat() ?: 0f
                if (headerHeight <= 0f) 0f
                else (listState.firstVisibleItemScrollOffset / headerHeight).coerceIn(0f, 1f)
            }
        }
    }
    val savedSongsCollection = remember {
        ProviderCollection(
            id = "FEmusic_liked_videos",
            title = "Canciones guardadas",
            subtitle = "Canciones añadidas a tu biblioteca",
            kind = ProviderCollectionKind.PLAYLIST,
            providerId = "ytmusic",
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState)
                .background(MaterialTheme.colorScheme.background),
        ) {
            CompositionLocalProvider(
                LocalShimmerMotionEnabled provides (
                    !listState.isScrollInProgress
                ),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(collapseConnection),
                    contentPadding = PaddingValues(
                        bottom = bottomPadding + 24.dp,
                    ),
                ) {
                    item(key = "library-header") {
                        MusicScreenHeader(
                            title = "Biblioteca",
                            avatarUri = avatarUri,
                            viewModel = viewModel,
                            onOpenAccount = onOpenAccount,
                            onOpenDownloads = onOpenDownloads,
                            onOpenHistory = onOpenHistory,
                            // Ajustes coloca el título a 92 dp del borde superior.
                            // Con el inset de estado y el centrado de 62 dp,
                            // 53 dp adicionales dejan ambos títulos a la misma altura.
                            topPadding = 53.dp,
                            showActions = false,
                        )
                    }

                    // La navegación principal se presenta como categorías visuales,
                    // en lugar de una fila de filtros que competía con el contenido.
                    item(key = "library-category-grid") {
                        LibraryCategoryGrid(
                            playlistCount = playlistItems.size,
                            albumCount = albumItems.size,
                            artistCount = artistItems.size,
                            songCount = songs.size,
                            downloadCount = downloadedTrackCount,
                            onOpenCategory = onOpenCategory,
                        )
                    }

                    if (youtubeSignedIn && youtubeLibrary.loading) {
                        item(key = "library-refreshing") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                )
                                Text(
                                    text = "Actualizando tu biblioteca",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (youtubeSignedIn && youtubeLibrary.error != null) {
                        item(key = "library-youtube-error") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = youtubeLibrary.error.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = onRefreshYoutubeLibrary) { Text("Reintentar") }
                            }
                        }
                    }

                    item(key = "library-playlists-header") {
                        SectionHeader(
                            title = "Playlists",
                            action = "Ver todo",
                            onAction = { onOpenCategory(LibraryCategory.PLAYLISTS) },
                        )
                    }
                    item(key = "library-playlists-content") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(17.dp),
                        ) {
                            playlistGridEntries.forEach { rowEntries ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    rowEntries.forEach { entry ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            if (entry == null) {
                                                CreatePlaylistCard(
                                                    onClick = onCreatePlaylist,
                                                    modifier = Modifier.fillMaxWidth(),
                                                )
                                            } else {
                                                when (entry) {
                                                    is UnifiedPlaylistItem.Local -> UnifiedLibraryCard(
                                                        title = entry.playlist.title,
                                                        subtitle = entry.playlist.subtitle,
                                                        artworkUrl = entry.playlist.coverUrl,
                                                        onClick = { onOpenPlaylist(entry.playlist) },
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                    is UnifiedPlaylistItem.Remote -> UnifiedLibraryCard(
                                                        title = entry.displayTitle,
                                                        subtitle = entry.displaySubtitle.ifBlank { "Playlist" },
                                                        artworkUrl = entry.displayArtworkUrl,
                                                        likedSongs = entry.useLikedArtwork,
                                                        onClick = {
                                                            onOpenYoutubeCollection(
                                                                entry.collection.copy(
                                                                    title = entry.displayTitle,
                                                                    subtitle = entry.displaySubtitle,
                                                                    artworkUrl = entry.displayArtworkUrl,
                                                                ),
                                                            )
                                                        },
                                                        modifier = Modifier.fillMaxWidth(),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    if (rowEntries.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (albumItems.isNotEmpty()) {
                        item(key = "library-albums-header") {
                            SectionHeader(
                                title = "Álbumes",
                                action = "Ver todo",
                                onAction = { onOpenCategory(LibraryCategory.ALBUMS) },
                            )
                        }
                        item(key = "library-albums-content") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(albumItems, key = { it.key }) { item ->
                                    when (item) {
                                        is UnifiedAlbumItem.Local -> LibraryReleaseCard(
                                            release = item.release,
                                            onClick = { onOpenRelease(item.release) },
                                        )
                                        is UnifiedAlbumItem.Remote -> UnifiedLibraryCard(
                                            title = item.collection.title,
                                            subtitle = item.collection.subtitle.ifBlank { "Álbum" },
                                            artworkUrl = item.collection.artworkUrl,
                                            onClick = { onOpenYoutubeCollection(item.collection) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (artistItems.isNotEmpty()) {
                        item(key = "library-artists-header") {
                            SectionHeader(
                                title = "Artistas",
                                action = "Ver todo",
                                onAction = { onOpenCategory(LibraryCategory.ARTISTS) },
                            )
                        }
                        item(key = "library-artists-content") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                items(artistItems, key = { it.key }) { item ->
                                    when (item) {
                                        is UnifiedArtistItem.Local -> LibraryArtistCard(
                                            artist = item.artist,
                                            onClick = { onOpenArtist(item.artist) },
                                        )
                                        is UnifiedArtistItem.Remote -> UnifiedLibraryArtistCard(
                                            name = item.collection.title,
                                            subtitle = item.collection.subtitle.ifBlank { "Artista" },
                                            artworkUrl = item.collection.artworkUrl,
                                            onClick = { onOpenYoutubeCollection(item.collection) },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (songs.isNotEmpty() || youtubeSignedIn) {
                        item(key = "library-songs-header") {
                            SectionHeader(
                                title = "Canciones",
                                action = "Ver todo",
                                onAction = { onOpenCategory(LibraryCategory.SONGS) },
                            )
                        }
                        if (youtubeSignedIn) {
                            item(key = "library-saved-songs-shortcut") {
                                UnifiedLibraryRow(
                                    title = savedSongsCollection.title,
                                    subtitle = savedSongsCollection.subtitle,
                                    artworkUrl = null,
                                    onClick = { onOpenYoutubeCollection(savedSongsCollection) },
                                    leadingIcon = Icons.Default.MusicNote,
                                )
                            }
                        }
                        items(songs.take(8), key = { "library-song-${it.id}" }) { song ->
                            LocalSongRow(
                                song = song,
                                onClick = { onPlaySong(song) },
                                liquidGlass = liquidGlass,
                                backdrop = backdrop,
                                onAddToPlaylist = onAddSongToPlaylist,
                                onAddToQueue = onAddToQueue,
                                onPlayNext = onPlayNext,
                                isCurrent = song.id == currentSong?.id,
                                isPlaying = isPlaying,
                            )
                        }
                    }

                    item(key = "library-downloads-header") {
                        SectionHeader(
                            title = "Descargas",
                            action = "Ver todo",
                            onAction = onOpenDownloads,
                        )
                    }
                    if (snapshot.downloadedReleases.isEmpty()) {
                        item(key = "library-downloads-empty") {
                            DownloadsShortcut(onClick = onOpenDownloads)
                        }
                    } else {
                        item(key = "library-downloads-content") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(snapshot.downloadedReleases, key = { it.key }) { release ->
                                    LibraryReleaseCard(
                                        release = release,
                                        onClick = { onOpenRelease(release) },
                                    )
                                }
                            }
                        }
                    }

                    if (state is UiState.Error && songs.isEmpty() && snapshot.releases.isEmpty()) {
                        item(key = "library-local-error") {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    } else if (state is UiState.Loading && songs.isEmpty() && !youtubeSignedIn) {
                        item(key = "library-local-loading") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                            }
                        }
                    }
                }
            }
        }
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            alpha = topFadeAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        LibraryTopActionsPill(
            avatarUri = avatarUri,
            onOpenAccount = onOpenAccount,
            onOpenHistory = onOpenHistory,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 8.dp, end = 20.dp),
        )
    }
}

@Composable
private fun LibraryHistoryScreen(
    viewModel: MusicViewModel,
    songs: List<Song>,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
) {
    val history by viewModel.playbackHistory.collectAsState()
    val songsById = remember(songs) { songs.associateBy { it.id } }
    val groups = remember(history) { groupPlaybackHistoryByDay(history) }
    var confirmClear by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState)
                .background(MaterialTheme.colorScheme.background),
        ) {
            if (history.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 34.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier.size(100.dp).clip(CircleShape).background(
                            Brush.linearGradient(
                                listOf(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.secondaryContainer),
                            ),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_solar_history_bold),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(43.dp),
                        )
                    }
                    Text(
                        text = "Tu música deja huella",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(top = 22.dp),
                    )
                    Text(
                        text = "Aquí aparecerán las canciones que reproduzcas, en el mismo orden en que las escuchaste.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 20.dp, end = 20.dp, top = 84.dp, bottom = bottomPadding + 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    item(key = "history-feature") {
                        val latest = history.first()
                        val localSong = latest.localSongId?.let(songsById::get)
                        val playable = latest.providerTrack != null || localSong != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.82f),
                                        ),
                                    ),
                                )
                                .clickable(enabled = playable) { viewModel.playHistoryEntry(latest) }
                                .padding(15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(modifier = Modifier.size(88.dp).clip(RoundedCornerShape(15.dp))) {
                                if (localSong != null) {
                                    SongArtworkBox(song = localSong, modifier = Modifier.fillMaxSize())
                                } else {
                                    SmartArtwork(
                                        source = latest.artworkUrl, iconSize = 30.dp, maxSizePx = 240,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                if (playable) {
                                    Box(
                                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                                            .size(27.dp).clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = androidx.compose.material.icons.Icons.Default.PlayArrow,
                                            contentDescription = "Reproducir la última canción",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "ÚLTIMA REPRODUCCIÓN",
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.15.sp,
                                )
                                Text(
                                    text = latest.title.ifBlank { "Canción desconocida" },
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = latest.artist.ifBlank { "Artista desconocido" },
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    item(key = "history-overview") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 23.dp, bottom = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tu recorrido musical",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                                Text(
                                    text = "${history.size} ${if (history.size == 1) "reproducción guardada" else "reproducciones guardadas"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                            TextButton(onClick = { confirmClear = true }) {
                                Text("Borrar")
                            }
                        }
                    }

                    groups.forEach { group ->
                        item(key = "history-day-${group.key}") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 13.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = group.title.uppercase(Locale.getDefault()),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.05.sp,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = group.entries.size.toString(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp, fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        items(group.entries, key = { it.key }) { entry ->
                            HistoryTrackRow(
                                entry = entry,
                                localSong = entry.localSongId?.let(songsById::get),
                                onClick = { viewModel.playHistoryEntry(entry) },
                            )
                        }
                    }
                }
            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        LioraCircleAction(
            onClick = onBack,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = 8.dp),
            size = 46.dp,
            nonGlassBackground = Color.Black.copy(alpha = 0.30f),
        ) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = Color.Black,
                modifier = Modifier.size(22.dp),
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Borrar historial") },
            text = { Text("Se eliminarán las reproducciones guardadas en este dispositivo. Esta acción no afecta tus canciones ni tus playlists.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    viewModel.clearPlaybackHistory()
                    confirmClear = false
                }) { Text("Borrar") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmClear = false }) { Text("Cancelar") }
            },
        )
    }
}

private data class PlaybackHistoryDay(
    val key: String,
    val title: String,
    val entries: List<PlaybackHistoryEntry>,
)

private fun groupPlaybackHistoryByDay(entries: List<PlaybackHistoryEntry>): List<PlaybackHistoryDay> {
    if (entries.isEmpty()) return emptyList()
    val locale = Locale.getDefault()
    val today = Calendar.getInstance()
    val todayKey = historyCalendarKey(today)
    today.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayKey = historyCalendarKey(today)
    return entries.groupBy { entry ->
        if (entry.playedAt <= 0L) "unknown"
        else historyCalendarKey(Calendar.getInstance().apply { timeInMillis = entry.playedAt })
    }.map { (key, dayEntries) ->
        val label = when (key) {
            "unknown" -> "Anteriormente"
            todayKey -> "Hoy"
            yesterdayKey -> "Ayer"
            else -> SimpleDateFormat("EEEE, d 'de' MMMM", locale)
                .format(Date(dayEntries.first().playedAt))
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        }
        PlaybackHistoryDay(key = key, title = label, entries = dayEntries)
    }
}

private fun historyCalendarKey(calendar: Calendar): String =
    "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.DAY_OF_YEAR)}"

@Composable
private fun HistoryTrackRow(
    entry: PlaybackHistoryEntry,
    localSong: Song?,
    onClick: () -> Unit,
) {
    val playable = entry.providerTrack != null || localSong != null
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(enabled = playable, onClick = onClick)
            .padding(vertical = 7.dp, horizontal = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (localSong != null) {
            SongArtworkBox(song = localSong, modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
        } else {
            SmartArtwork(
                source = entry.artworkUrl,
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
                iconSize = 22.dp, maxSizePx = 160,
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = entry.title.ifBlank { "Canción desconocida" },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (playable) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = listOf(entry.artist, entry.album).filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (entry.playedAt > 0L) SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(entry.playedAt)) else "—",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp, fontWeight = FontWeight.Medium,
            )
            if (playable) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Default.PlayArrow,
                    contentDescription = "Reproducir ${entry.title}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryCategoryGrid(
    playlistCount: Int,
    albumCount: Int,
    artistCount: Int,
    songCount: Int,
    downloadCount: Int,
    onOpenCategory: (LibraryCategory) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Explorar",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Todo lo que escuchas, en un solo lugar",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            LibraryCategoryTile(
                title = "Playlists",
                subtitle = categoryCountLabel(playlistCount, "playlist", "playlists"),
                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                accent = Color(0xFFE45D83),
                onClick = { onOpenCategory(LibraryCategory.PLAYLISTS) },
                modifier = Modifier.weight(1f),
            )
            LibraryCategoryTile(
                title = "Artistas",
                subtitle = categoryCountLabel(artistCount, "artista", "artistas"),
                icon = Icons.Default.Person,
                accent = Color(0xFF4D9DD6),
                onClick = { onOpenCategory(LibraryCategory.ARTISTS) },
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            LibraryCategoryTile(
                title = "Álbumes",
                subtitle = categoryCountLabel(albumCount, "álbum", "álbumes"),
                icon = Icons.Default.Album,
                accent = Color(0xFF8D70DA),
                onClick = { onOpenCategory(LibraryCategory.ALBUMS) },
                modifier = Modifier.weight(1f),
            )
            LibraryCategoryTile(
                title = "Canciones",
                subtitle = categoryCountLabel(songCount, "canción", "canciones"),
                icon = Icons.Default.MusicNote,
                accent = Color(0xFF42A889),
                onClick = { onOpenCategory(LibraryCategory.SONGS) },
                modifier = Modifier.weight(1f),
            )
        }

        LibraryCategoryTile(
            title = "Descargas",
            subtitle = if (downloadCount == 0) {
                "Tu música disponible sin conexión"
            } else {
                categoryCountLabel(downloadCount, "canción descargada", "canciones descargadas")
            },
            icon = Icons.Default.Download,
            accent = Color(0xFFD49A4B),
            onClick = { onOpenCategory(LibraryCategory.DOWNLOADS) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LibraryCategoryTile(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(accent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(21.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
            modifier = Modifier.size(17.dp),
        )
    }
}

private fun categoryCountLabel(count: Int, singular: String, plural: String): String =
    if (count == 1) "1 $singular" else "$count $plural"

@Composable
private fun LibraryCategoryHeading(
    title: String,
    gridLayout: Boolean,
    showLayoutToggle: Boolean,
    onGridLayoutChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.weight(1f),
        )
        if (showLayoutToggle) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onGridLayoutChange(true) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = "Vista de cuadrícula",
                        tint = if (gridLayout) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = { onGridLayoutChange(false) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.List,
                        contentDescription = "Vista de lista",
                        tint = if (!gridLayout) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

private sealed interface UnifiedPlaylistItem {
    val key: String
    data class Local(val playlist: LioraPlaylist) : UnifiedPlaylistItem {
        override val key: String = "local:${playlist.id}"
    }
    data class Remote(
        val collection: ProviderCollection,
        override val key: String = "remote:${collection.id}",
        val displayTitle: String = collection.title,
        val displaySubtitle: String = collection.subtitle,
        val displayArtworkUrl: String? = collection.artworkUrl,
        val useLikedArtwork: Boolean = false,
    ) : UnifiedPlaylistItem
}

private sealed interface UnifiedAlbumItem {
    val key: String
    data class Local(val release: LibraryReleaseItem) : UnifiedAlbumItem {
        override val key: String = "local:${release.key}"
    }
    data class Remote(val collection: ProviderCollection, override val key: String = "remote:${collection.id}") : UnifiedAlbumItem
}

private sealed interface UnifiedArtistItem {
    val key: String
    data class Local(val artist: LibraryArtistItem) : UnifiedArtistItem {
        override val key: String = "local:${artist.name.lowercase()}"
    }
    data class Remote(val collection: ProviderCollection, override val key: String = "remote:${collection.id}") : UnifiedArtistItem
}

private fun buildUnifiedPlaylists(
    local: List<LioraPlaylist>,
    remote: List<ProviderCollection>,
    includeLikedSongs: Boolean,
): List<UnifiedPlaylistItem> {
    val linkedIds = local.mapNotNull { playlist -> playlist.remotePlaylistId?.let(::canonicalPlaylistId) }.toSet()
    // La playlist local «Me gusta» aporta únicamente la presentación. El elemento
    // que se abre sigue siendo VLLM, por lo que lectura y reproducción proceden
    // de YouTube Music. Nunca se envía un rename ni un cambio de portada remoto.
    val localLiked = local.firstOrNull { it.id == "liora-liked-songs" }
        ?: local.firstOrNull { normalizeLibraryText(it.title) in setOf("me gusta", "me gusta de liora", "liked songs") }
    val remoteLiked = remote.firstOrNull { collection ->
        canonicalPlaylistId(collection.id) == "LM" ||
            normalizeLibraryText(collection.title) in setOf("me gusta", "musica que te gusto", "liked songs")
    }
    val result = buildList {
        if (includeLikedSongs) {
            val likedCollection = (remoteLiked ?: ProviderCollection(
                id = "VLLM",
                title = "Me gusta",
                subtitle = "Canciones que te gustan",
                kind = ProviderCollectionKind.PLAYLIST,
                providerId = "ytmusic",
            )).copy(id = "VLLM", providerId = "ytmusic")
            val displayArtwork = localLiked?.coverUrl?.takeIf { it.isNotBlank() }
                ?: remoteLiked?.artworkUrl?.takeIf { it.isNotBlank() }
            add(
                UnifiedPlaylistItem.Remote(
                    collection = likedCollection,
                    key = "special:liked-songs",
                    displayTitle = localLiked?.title?.takeIf { it.isNotBlank() } ?: "Me gusta",
                    displaySubtitle = localLiked?.subtitle?.takeIf { it.isNotBlank() }
                        ?: "Canciones que te gustan",
                    displayArtworkUrl = displayArtwork,
                    useLikedArtwork = displayArtwork.isNullOrBlank(),
                ),
            )
        }
        local.sortedByDescending { it.updatedAt }
            .filterNot { includeLikedSongs && localLiked?.id == it.id }
            .forEach { add(UnifiedPlaylistItem.Local(it)) }
        remote.filter { collection ->
            canonicalPlaylistId(collection.id) !in linkedIds &&
                !(includeLikedSongs && (
                    canonicalPlaylistId(collection.id) == "LM" ||
                        normalizeLibraryText(collection.title) in setOf("me gusta", "musica que te gusto", "liked songs")
                    ))
        }.forEach { add(UnifiedPlaylistItem.Remote(it)) }
    }
    return result.distinctBy { it.key }
}

private fun buildUnifiedAlbums(
    local: List<LibraryReleaseItem>,
    remote: List<ProviderCollection>,
): List<UnifiedAlbumItem> {
    val identities = local.mapTo(mutableSetOf()) { albumIdentity(it.title, it.artist) }
    return buildList {
        local.forEach { add(UnifiedAlbumItem.Local(it)) }
        remote.filter { collection ->
            collection.kind == ProviderCollectionKind.ALBUM &&
                albumIdentity(collection.title, collection.subtitle.substringBefore(" • ")) !in identities
        }.forEach { add(UnifiedAlbumItem.Remote(it)) }
    }
}

private fun buildUnifiedArtists(
    local: List<LibraryArtistItem>,
    remote: List<ProviderCollection>,
): List<UnifiedArtistItem> {
    val names = local.mapTo(mutableSetOf()) { normalizeLibraryText(it.name) }
    return buildList {
        local.forEach { add(UnifiedArtistItem.Local(it)) }
        remote.filter { it.kind == ProviderCollectionKind.ARTIST && normalizeLibraryText(it.title) !in names }
            .forEach { add(UnifiedArtistItem.Remote(it)) }
    }
}

private fun canonicalPlaylistId(id: String): String = id.removePrefix("VL").trim()
private fun normalizeLibraryText(value: String): String =
    java.text.Normalizer.normalize(value.trim(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(java.util.Locale.ROOT)
        .replace(Regex("\\s+"), " ")
private fun albumIdentity(title: String, artist: String): String =
    "${normalizeLibraryText(title)}|${normalizeLibraryText(artist)}"

@Composable
internal fun LikedSongsArtwork(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFF5D78),
                        Color(0xFFB33380),
                        Color(0xFF542A91),
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(if (compact) 5.dp else 10.dp)
                .size(if (compact) 19.dp else 48.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.11f)),
        )
        Icon(
            imageVector = Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(if (compact) 25.dp else 52.dp),
        )
        if (!compact) {
            Text(
                text = "ME GUSTA",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.88f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
        }
    }
}

@Composable
private fun UnifiedLibraryCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(146.dp),
    likedSongs: Boolean = false,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        if (likedSongs) {
            LikedSongsArtwork(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            )
        } else {
            SmartArtwork(
                source = artworkUrl,
                maxSizePx = 512,
                iconSize = 30.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(15.dp)),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UnifiedLibraryArtistCard(
    name: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(102.dp),
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SmartArtwork(
            source = artworkUrl,
            maxSizePx = 384,
            iconSize = 28.dp,
            modifier = Modifier.size(94.dp).clip(CircleShape),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun UnifiedLibraryRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    circularArtwork: Boolean = false,
    likedSongs: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (likedSongs) {
            LikedSongsArtwork(
                modifier = Modifier.size(58.dp),
                compact = true,
            )
        } else if (leadingIcon != null && artworkUrl == null) {
            Box(
                modifier = Modifier.size(58.dp).clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(leadingIcon, contentDescription = null, modifier = Modifier.size(25.dp))
            }
        } else {
            SmartArtwork(
                source = artworkUrl,
                maxSizePx = 256,
                iconSize = 24.dp,
                modifier = Modifier
                    .size(58.dp)
                    .clip(if (circularArtwork) CircleShape else RoundedCornerShape(12.dp)),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun YoutubeSubsectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
    )
}

@Composable
private fun YoutubeCollectionCard(
    collection: ProviderCollection,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        SmartArtwork(
            source = collection.artworkUrl,
            maxSizePx = 512,
            iconSize = 30.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(15.dp)),
        )
        Text(
            text = collection.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = collection.subtitle.ifBlank {
                if (collection.kind == ProviderCollectionKind.ALBUM) "Álbum de YouTube Music" else "Playlist de YouTube Music"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionHeader(
    title: String,
    action: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 12.dp, top = 24.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onAction) {
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DownloadsShortcut(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Tus descargas",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Álbumes y canciones que puedes oír sin internet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Default.Download,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun LibraryReleaseCard(
    release: LibraryReleaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(146.dp),
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Box {
            SmartArtwork(
                source = release.artworkUrl,
                maxSizePx = 512,
                iconSize = 30.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(15.dp)),
            )
            if (release.downloadedCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)),
                    contentAlignment = Alignment.Center,
                ) {
                    DownloadedCheck(
                        size = 15.dp,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        Text(
            text = release.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = release.artist.ifBlank { release.kind.label },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlaylistCard(
    playlist: LioraPlaylist,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(146.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        SmartArtwork(
            source = playlist.coverUrl,
            maxSizePx = 512,
            iconSize = 30.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(15.dp)),
        )
        Text(
            text = playlist.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = playlist.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun CreatePlaylistCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(146.dp),
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(15.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(25.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Nueva playlist",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Text(
            text = "Nueva playlist",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = "Crea y organiza tu música",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LibraryArtistCard(
    artist: LibraryArtistItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(102.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SmartArtwork(
            source = artist.artworkUrl,
            maxSizePx = 384,
            iconSize = 28.dp,
            modifier = Modifier
                .size(94.dp)
                .clip(CircleShape),
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = if (artist.releases.size == 1) "1 álbum" else "${artist.releases.size} álbumes",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun LibraryCategoryScreen(
    category: LibraryCategory,
    snapshot: LibrarySnapshot,
    downloads: List<DownloadedTrack>,
    playlists: List<LioraPlaylist>,
    youtubeSignedIn: Boolean,
    youtubeLibrary: YoutubeMusicLibraryState,
    onOpenYoutubeCollection: (ProviderCollection) -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    onBack: () -> Unit,
    onOpenRelease: (LibraryReleaseItem) -> Unit,
    onOpenArtist: (LibraryArtistItem) -> Unit,
    onOpenPlaylist: (LioraPlaylist) -> Unit,
    onCreatePlaylist: () -> Unit,
    onPlaySong: (Song) -> Unit,
    onAddSongToPlaylist: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onPlayNext: (Song) -> Unit,
    onPlayDownloadedTrack: (DownloadedTrack) -> Unit,
    onManageDownloads: () -> Unit,
) {
    // Un solo LazyColumn por destino. Las cuadrículas se dibujan como filas
    // normales dentro de esa lista: no se comparte LazyGridState al cambiar
    // filtros ni se anidan contenedores verticales con estados incompatibles.
    val listState = rememberLazyListState()
    var gridLayout by rememberSaveable(category) {
        mutableStateOf(category != LibraryCategory.SONGS)
    }
    val albumItems = remember(snapshot.albums, snapshot.singles, youtubeLibrary.albums, category) {
        buildUnifiedAlbums(
            if (category == LibraryCategory.SINGLES) snapshot.singles else snapshot.albums + snapshot.singles,
            if (category == LibraryCategory.SINGLES) emptyList() else youtubeLibrary.albums,
        ).distinctBy { it.key }
    }
    val playlistItems = remember(playlists, youtubeLibrary.playlists, youtubeSignedIn) {
        buildUnifiedPlaylists(playlists, youtubeLibrary.playlists, youtubeSignedIn).distinctBy { it.key }
    }
    val artistItems = remember(snapshot.artists, youtubeLibrary.artists) {
        buildUnifiedArtists(snapshot.artists, youtubeLibrary.artists).distinctBy { it.key }
    }
    val localSongs = remember(snapshot.releases) {
        snapshot.releases
            .filter { it.isLocal }
            .flatMap { it.tracks }
            .mapNotNull { it.song }
            .distinctBy { it.id }
    }
    val savedSongsCollection = remember {
        ProviderCollection(
            id = "FEmusic_liked_videos",
            title = "Canciones guardadas",
            subtitle = "Canciones añadidas a tu biblioteca",
            kind = ProviderCollectionKind.PLAYLIST,
            providerId = "ytmusic",
        )
    }

    CompositionLocalProvider(
        LocalShimmerMotionEnabled provides (!listState.isScrollInProgress),
    ) {
        // El contenido que se captura como backdrop debe contener solo contenido
        // pasivo. Los botones de cristal que consumen `backdrop` (LibraryBackBar)
        // van como hermanos fuera de esta capa: incluirlos aquí provoca que la
        // captura de PrismalGlassLayer intente dibujar un botón que vuelve a leer la
        // misma GraphicsLayer, creando recursión RenderNode en el RenderThread.
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState)
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    when (category) {
                        LibraryCategory.ALBUMS, LibraryCategory.SINGLES -> {
                            val rows = remember(albumItems, gridLayout) {
                                if (gridLayout) albumItems.chunked(2) else albumItems.map { listOf(it) }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(top = 84.dp, bottom = bottomPadding + 24.dp),
                                verticalArrangement = Arrangement.spacedBy(if (gridLayout) 18.dp else 0.dp),
                            ) {
                                item(key = "category-heading-${category.name}") {
                                    LibraryCategoryHeading(
                                        title = category.title,
                                        gridLayout = gridLayout,
                                        showLayoutToggle = true,
                                        onGridLayoutChange = { gridLayout = it },
                                    )
                                }
                                items(rows, key = { row -> "album-row-${row.firstOrNull()?.key.orEmpty()}" }) { row ->
                                    if (gridLayout) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        ) {
                                            row.forEach { item ->
                                                Box(Modifier.weight(1f)) {
                                                    when (item) {
                                                        is UnifiedAlbumItem.Local -> LibraryReleaseCard(
                                                            release = item.release,
                                                            onClick = { onOpenRelease(item.release) },
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                        is UnifiedAlbumItem.Remote -> UnifiedLibraryCard(
                                                            title = item.collection.title,
                                                            subtitle = item.collection.subtitle.ifBlank { "Álbum" },
                                                            artworkUrl = item.collection.artworkUrl,
                                                            onClick = { onOpenYoutubeCollection(item.collection) },
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                    }
                                                }
                                            }
                                            if (row.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    } else {
                                        when (val item = row.first()) {
                                            is UnifiedAlbumItem.Local -> UnifiedLibraryRow(
                                                title = item.release.title,
                                                subtitle = item.release.artist,
                                                artworkUrl = item.release.artworkUrl,
                                                onClick = { onOpenRelease(item.release) },
                                            )
                                            is UnifiedAlbumItem.Remote -> UnifiedLibraryRow(
                                                title = item.collection.title,
                                                subtitle = item.collection.subtitle.ifBlank { "Álbum" },
                                                artworkUrl = item.collection.artworkUrl,
                                                onClick = { onOpenYoutubeCollection(item.collection) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        LibraryCategory.ARTISTS -> {
                            val rows = remember(artistItems, gridLayout) {
                                if (gridLayout) artistItems.chunked(3) else artistItems.map { listOf(it) }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(top = 84.dp, bottom = bottomPadding + 24.dp),
                                verticalArrangement = Arrangement.spacedBy(if (gridLayout) 18.dp else 0.dp),
                            ) {
                                item(key = "category-heading-artists") {
                                    LibraryCategoryHeading(
                                        title = category.title,
                                        gridLayout = gridLayout,
                                        showLayoutToggle = true,
                                        onGridLayoutChange = { gridLayout = it },
                                    )
                                }
                                items(rows, key = { row -> "artist-row-${row.firstOrNull()?.key.orEmpty()}" }) { row ->
                                    if (gridLayout) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            row.forEach { item ->
                                                Box(Modifier.weight(1f)) {
                                                    when (item) {
                                                        is UnifiedArtistItem.Local -> UnifiedLibraryArtistCard(
                                                            name = item.artist.name,
                                                            subtitle = if (item.artist.releases.size == 1) "1 álbum" else "${item.artist.releases.size} álbumes",
                                                            artworkUrl = item.artist.artworkUrl,
                                                            onClick = { onOpenArtist(item.artist) },
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                        is UnifiedArtistItem.Remote -> UnifiedLibraryArtistCard(
                                                            name = item.collection.title,
                                                            subtitle = item.collection.subtitle.ifBlank { "Artista" },
                                                            artworkUrl = item.collection.artworkUrl,
                                                            onClick = { onOpenYoutubeCollection(item.collection) },
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                    }
                                                }
                                            }
                                            repeat((3 - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                                        }
                                    } else {
                                        when (val item = row.first()) {
                                            is UnifiedArtistItem.Local -> ArtistRow(
                                                artist = item.artist,
                                                onClick = { onOpenArtist(item.artist) },
                                            )
                                            is UnifiedArtistItem.Remote -> UnifiedLibraryRow(
                                                title = item.collection.title,
                                                subtitle = item.collection.subtitle.ifBlank { "Artista" },
                                                artworkUrl = item.collection.artworkUrl,
                                                circularArtwork = true,
                                                onClick = { onOpenYoutubeCollection(item.collection) },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        LibraryCategory.PLAYLISTS -> {
                            val entries = remember(playlistItems) { listOf<UnifiedPlaylistItem?>(null) + playlistItems }
                            val rows = remember(entries, gridLayout) {
                                if (gridLayout) entries.chunked(2) else entries.map { listOf(it) }
                            }
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(top = 84.dp, bottom = bottomPadding + 24.dp),
                                verticalArrangement = Arrangement.spacedBy(if (gridLayout) 18.dp else 0.dp),
                            ) {
                                item(key = "category-heading-playlists") {
                                    LibraryCategoryHeading(
                                        title = category.title,
                                        gridLayout = gridLayout,
                                        showLayoutToggle = true,
                                        onGridLayoutChange = { gridLayout = it },
                                    )
                                }
                                items(rows, key = { row -> "playlist-row-${row.firstOrNull()?.key ?: "create"}" }) { row ->
                                    if (gridLayout) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        ) {
                                            row.forEach { item ->
                                                Box(Modifier.weight(1f)) {
                                                    if (item == null) {
                                                        CreatePlaylistCard(onClick = onCreatePlaylist, modifier = Modifier.fillMaxWidth())
                                                    } else when (item) {
                                                        is UnifiedPlaylistItem.Local -> UnifiedLibraryCard(
                                                            title = item.playlist.title,
                                                            subtitle = item.playlist.subtitle,
                                                            artworkUrl = item.playlist.coverUrl,
                                                            onClick = { onOpenPlaylist(item.playlist) },
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                        is UnifiedPlaylistItem.Remote -> UnifiedLibraryCard(
                                                            title = item.displayTitle,
                                                            subtitle = item.displaySubtitle.ifBlank { "Playlist" },
                                                            artworkUrl = item.displayArtworkUrl,
                                                            likedSongs = item.useLikedArtwork,
                                                            onClick = {
                                                                onOpenYoutubeCollection(item.collection.copy(
                                                                    title = item.displayTitle,
                                                                    subtitle = item.displaySubtitle,
                                                                    artworkUrl = item.displayArtworkUrl,
                                                                ))
                                                            },
                                                            modifier = Modifier.fillMaxWidth(),
                                                        )
                                                    }
                                                }
                                            }
                                            if (row.size == 1) Spacer(Modifier.weight(1f))
                                        }
                                    } else {
                                        val item = row.first()
                                        if (item == null) {
                                            UnifiedLibraryRow(
                                                title = "Crear playlist",
                                                subtitle = "Organiza tus canciones",
                                                artworkUrl = null,
                                                leadingIcon = Icons.Default.Add,
                                                onClick = onCreatePlaylist,
                                            )
                                        } else when (item) {
                                            is UnifiedPlaylistItem.Local -> UnifiedLibraryRow(
                                                title = item.playlist.title,
                                                subtitle = item.playlist.subtitle,
                                                artworkUrl = item.playlist.coverUrl,
                                                onClick = { onOpenPlaylist(item.playlist) },
                                            )
                                            is UnifiedPlaylistItem.Remote -> UnifiedLibraryRow(
                                                title = item.displayTitle,
                                                subtitle = item.displaySubtitle.ifBlank { "Playlist" },
                                                artworkUrl = item.displayArtworkUrl,
                                                likedSongs = item.useLikedArtwork,
                                                onClick = {
                                                    onOpenYoutubeCollection(item.collection.copy(
                                                        title = item.displayTitle,
                                                        subtitle = item.displaySubtitle,
                                                        artworkUrl = item.displayArtworkUrl,
                                                    ))
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        LibraryCategory.SONGS -> {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentPadding = PaddingValues(top = 84.dp, bottom = bottomPadding + 24.dp),
                            ) {
                                item(key = "category-heading-songs") {
                                    LibraryCategoryHeading(
                                        title = category.title,
                                        gridLayout = gridLayout,
                                        showLayoutToggle = false,
                                        onGridLayoutChange = { gridLayout = it },
                                    )
                                }
                                if (youtubeSignedIn) {
                                    item(key = "saved-songs-row") {
                                        UnifiedLibraryRow(
                                            title = savedSongsCollection.title,
                                            subtitle = savedSongsCollection.subtitle,
                                            artworkUrl = null,
                                            leadingIcon = Icons.Default.MusicNote,
                                            onClick = { onOpenYoutubeCollection(savedSongsCollection) },
                                        )
                                    }
                                }
                                items(localSongs, key = { "category-song-${it.id}" }) { song ->
                                    LocalSongRow(
                                        song = song,
                                        onClick = { onPlaySong(song) },
                                        liquidGlass = liquidGlass,
                                        backdrop = backdrop,
                                        onAddToPlaylist = onAddSongToPlaylist,
                                        onAddToQueue = onAddToQueue,
                                        onPlayNext = onPlayNext,
                                        isCurrent = song.id == currentSong?.id,
                                        isPlaying = isPlaying,
                                    )
                                }
                            }
                        }

                        LibraryCategory.DOWNLOADS -> LibraryDownloadsBrowser(
                            downloads = downloads,
                            downloadedReleases = snapshot.downloadedReleases,
                            gridLayout = gridLayout,
                            onGridLayoutChange = { gridLayout = it },
                            bottomPadding = bottomPadding,
                            onOpenRelease = onOpenRelease,
                            onPlayTrack = onPlayDownloadedTrack,
                            onManageDownloads = onManageDownloads,
                        )
                    }
                }
            }

            TopFadeBlur(
                hazeState = hazeState,
                pageColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // Mantener el botón Atrás fuera de la GraphicsLayer que captura la página.
            // Su cristal Prismal lee el backdrop de contenido pasivo.
            LibraryBackBar(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                onBack = onBack,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }
}

private enum class LibraryDownloadFilter(val title: String) {
    ALL("Todo"),
    SONGS("Canciones"),
    ALBUMS("Álbumes"),
    PLAYLISTS("Playlists"),
    ARTISTS("Artistas"),
}

@Composable
private fun LibraryDownloadsBrowser(
    downloads: List<DownloadedTrack>,
    downloadedReleases: List<LibraryReleaseItem>,
    gridLayout: Boolean,
    onGridLayoutChange: (Boolean) -> Unit,
    bottomPadding: Dp,
    onOpenRelease: (LibraryReleaseItem) -> Unit,
    onPlayTrack: (DownloadedTrack) -> Unit,
    onManageDownloads: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(LibraryDownloadFilter.ALL) }
    var selectedArtist by rememberSaveable { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val tracks = remember(downloads) { downloads.sortedByDescending { it.downloadedAt } }
    val albums = remember(downloadedReleases) {
        downloadedReleases.filter { it.kind != LibraryReleaseKind.PLAYLIST }
    }
    val playlists = remember(downloadedReleases) {
        downloadedReleases.filter { it.kind == LibraryReleaseKind.PLAYLIST }
    }
    val artists = remember(downloads) {
        downloads.groupBy { normalizeLibraryText(it.artist.ifBlank { "Artista desconocido" }) }
            .map { (_, groupedTracks) ->
                (groupedTracks.firstOrNull()?.artist?.ifBlank { "Artista desconocido" } ?: "Artista desconocido") to groupedTracks
            }
            .sortedBy { it.first.lowercase() }
    }
    val visibleSongs = remember(tracks, selectedArtist) {
        if (selectedArtist == null) tracks else tracks.filter { it.artist.equals(selectedArtist, ignoreCase = true) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 84.dp, bottom = bottomPadding + 28.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "downloads-heading") {
            LibraryCategoryHeading(
                title = "Descargas",
                gridLayout = gridLayout,
                showLayoutToggle = true,
                onGridLayoutChange = onGridLayoutChange,
            )
        }
        item(key = "downloads-summary") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (downloads.size) {
                        0 -> "Sin descargas"
                        1 -> "1 elemento sin conexión"
                        else -> "${downloads.size} elementos sin conexión"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onManageDownloads) { Text("Administrar") }
            }
        }
        item(key = "downloads-filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                items(LibraryDownloadFilter.entries, key = { "download-filter-${it.name}" }) { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = {
                            filter = option
                            if (option != LibraryDownloadFilter.SONGS) selectedArtist = null
                        },
                        label = { Text(option.title) },
                    )
                }
            }
        }
        if (selectedArtist != null && filter == LibraryDownloadFilter.SONGS) {
            item(key = "downloads-selected-artist") {
                TextButton(
                    onClick = { selectedArtist = null; filter = LibraryDownloadFilter.ARTISTS },
                    modifier = Modifier.padding(start = 14.dp),
                ) { Text("‹ Artistas  ·  $selectedArtist") }
            }
        }
            when (filter) {
                LibraryDownloadFilter.ALL -> {
                    if (tracks.isEmpty() && downloadedReleases.isEmpty()) {
                        item(key = "downloads-empty") {
                            DownloadsLibraryEmpty(onManageDownloads)
                        }
                    } else {
                        item(key = "downloads-recent-title") {
                            SectionHeader("Canciones recientes", "Ver todo") {
                                filter = LibraryDownloadFilter.SONGS
                            }
                        }
                        items(tracks.take(8), key = { "download-song:${it.providerId}:${it.trackId}:${it.uri}" }) { track ->
                            DownloadLibraryTrackRow(track, onClick = { onPlayTrack(track) })
                        }
                        if (albums.isNotEmpty()) {
                            item(key = "downloads-albums-title") {
                                SectionHeader("Álbumes", "Ver todo") { filter = LibraryDownloadFilter.ALBUMS }
                            }
                            val rows = if (gridLayout) albums.take(6).chunked(2) else albums.take(6).map { listOf(it) }
                            items(rows, key = { "downloads-album-row-${it.first().key}" }) { row ->
                                if (gridLayout) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        row.forEach { release ->
                                            Box(Modifier.weight(1f)) {
                                                LibraryReleaseCard(release, { onOpenRelease(release) }, Modifier.fillMaxWidth())
                                            }
                                        }
                                        if (row.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                } else {
                                    val release = row.first()
                                    UnifiedLibraryRow(release.title, release.artist, release.artworkUrl, { onOpenRelease(release) })
                                }
                            }
                        }
                        if (playlists.isNotEmpty()) {
                            item(key = "downloads-playlists-title") {
                                SectionHeader("Playlists", "Ver todo") { filter = LibraryDownloadFilter.PLAYLISTS }
                            }
                            val rows = if (gridLayout) playlists.take(6).chunked(2) else playlists.take(6).map { listOf(it) }
                            items(rows, key = { "downloads-playlist-row-${it.first().key}" }) { row ->
                                if (gridLayout) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        row.forEach { release ->
                                            Box(Modifier.weight(1f)) {
                                                LibraryReleaseCard(release, { onOpenRelease(release) }, Modifier.fillMaxWidth())
                                            }
                                        }
                                        if (row.size == 1) Spacer(Modifier.weight(1f))
                                    }
                                } else {
                                    val release = row.first()
                                    UnifiedLibraryRow(release.title, release.artist, release.artworkUrl, { onOpenRelease(release) })
                                }
                            }
                        }
                    }
                }
                LibraryDownloadFilter.SONGS -> {
                    if (visibleSongs.isEmpty()) item(key = "downloads-songs-empty") { DownloadsLibraryEmpty(onManageDownloads) }
                    items(visibleSongs, key = { "download-song:${it.providerId}:${it.trackId}:${it.uri}" }) { track ->
                        DownloadLibraryTrackRow(track, onClick = { onPlayTrack(track) })
                    }
                }
                LibraryDownloadFilter.ALBUMS -> {
                    val rows = if (gridLayout) albums.chunked(2) else albums.map { listOf(it) }
                    if (rows.isEmpty()) item(key = "downloads-albums-empty") { DownloadsLibraryEmpty(onManageDownloads) }
                    items(rows, key = { "downloads-album-row-${it.first().key}" }) { row ->
                        if (gridLayout) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                row.forEach { release ->
                                    Box(Modifier.weight(1f)) { LibraryReleaseCard(release, { onOpenRelease(release) }, Modifier.fillMaxWidth()) }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        } else {
                            val release = row.first()
                            UnifiedLibraryRow(release.title, release.artist, release.artworkUrl, { onOpenRelease(release) })
                        }
                    }
                }
                LibraryDownloadFilter.PLAYLISTS -> {
                    val rows = if (gridLayout) playlists.chunked(2) else playlists.map { listOf(it) }
                    if (rows.isEmpty()) item(key = "downloads-playlists-empty") { DownloadsLibraryEmpty(onManageDownloads) }
                    items(rows, key = { "downloads-playlist-row-${it.first().key}" }) { row ->
                        if (gridLayout) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 9.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                row.forEach { release ->
                                    Box(Modifier.weight(1f)) { LibraryReleaseCard(release, { onOpenRelease(release) }, Modifier.fillMaxWidth()) }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        } else {
                            val release = row.first()
                            UnifiedLibraryRow(release.title, release.artist, release.artworkUrl, { onOpenRelease(release) })
                        }
                    }
                }
                LibraryDownloadFilter.ARTISTS -> {
                    if (artists.isEmpty()) item(key = "downloads-artists-empty") { DownloadsLibraryEmpty(onManageDownloads) }
                    items(artists, key = { "download-artist:${normalize(it.first)}" }) { (artist, artistTracks) ->
                        DownloadLibraryArtistRow(
                            artist = artist,
                            trackCount = artistTracks.size,
                            artworkUrl = artistTracks.firstNotNullOfOrNull { it.artworkUrl?.takeIf(String::isNotBlank) },
                            onClick = { selectedArtist = artist; filter = LibraryDownloadFilter.SONGS },
                        )
                    }
                }
            }
    }
}

@Composable
private fun DownloadLibraryTrackRow(track: DownloadedTrack, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartArtwork(
            source = track.artworkUrl,
            maxSizePx = 256,
            iconSize = 22.dp,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(track.artist, track.album).filter(String::isNotBlank).distinct().joinToString(" · ").ifBlank { "Descarga" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DownloadedCheck(size = 17.dp, tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun DownloadLibraryArtistRow(
    artist: String,
    trackCount: Int,
    artworkUrl: String?,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartArtwork(source = artworkUrl, maxSizePx = 256, iconSize = 24.dp, modifier = Modifier.size(56.dp).clip(CircleShape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (trackCount == 1) "1 canción descargada" else "$trackCount canciones descargadas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DownloadsLibraryEmpty(onManageDownloads: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 54.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
        Text("Todavía no hay descargas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("Cuando descargues música, aparecerá aquí organizada por canciones, álbumes, playlists y artistas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(onClick = onManageDownloads) { Text("Abrir administrador") }
    }
}

@Composable
private fun ArtistRow(
    artist: LibraryArtistItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartArtwork(
            source = artist.artworkUrl,
            maxSizePx = 256,
            iconSize = 24.dp,
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (artist.releases.size == 1) "1 álbum" else "${artist.releases.size} álbumes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlaylistRow(
    playlist: LioraPlaylist,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmartArtwork(
            source = playlist.coverUrl,
            maxSizePx = 256,
            iconSize = 24.dp,
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = playlist.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Construye la biblioteca a partir de tres fuentes que no saben las unas de
 * las otras: canciones del teléfono, descargas sueltas y fichas de álbum
 * guardadas completas. Las descargas que ya están dentro de una ficha no se
 * repiten como sencillos sueltos.
 */
private fun buildLibrarySnapshot(
    localSongs: List<Song>,
    downloads: List<DownloadedTrack>,
    collections: List<DownloadedCollection>,
): LibrarySnapshot {
    val downloadByKey = mutableMapOf<String, DownloadedTrack>()
    downloads.forEach { download ->
        download.keys().forEach { key -> downloadByKey.putIfAbsent(key, download) }
    }
    val coveredDownloads = mutableSetOf<String>()
    fun downloadFor(track: ProviderTrack): DownloadedTrack? =
        track.keys().firstNotNullOfOrNull { downloadByKey[it] }

    val cachedReleases = collections.mapNotNull { collection ->
        val tracks = collection.tracks.map { provider ->
            val file = downloadFor(provider)
            if (file != null) coveredDownloads += downloadIdentity(file)
            val artwork = provider.artworkUrl?.takeIf(String::isNotBlank)
                ?: file?.artworkUrl?.takeIf(String::isNotBlank)
                ?: collection.artworkUrl?.takeIf(String::isNotBlank)
            val trackWithArtwork = if (provider.artworkUrl == artwork) provider else provider.copy(artworkUrl = artwork)
            LibraryTrackItem(
                key = "download:${provider.providerId}:${provider.id}",
                title = provider.title,
                artist = provider.artist,
                album = provider.album,
                durationMs = provider.durationMs,
                artworkUrl = artwork,
                providerTrack = trackWithArtwork,
                downloadedUri = file?.playbackUri()?.toString(),
            )
        }
        if (tracks.none { it.downloadedUri != null }) return@mapNotNull null
        val artist = collection.artist.ifBlank {
            collection.tracks.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty()
        }
        LibraryReleaseItem(
            key = "downloaded:${collection.providerId}:${collection.id}",
            title = collection.title,
            artist = artist,
            kind = when (collection.kind) {
                DownloadKind.SINGLE -> LibraryReleaseKind.SINGLE
                DownloadKind.PLAYLIST -> LibraryReleaseKind.PLAYLIST
                else -> LibraryReleaseKind.ALBUM
            },
            artworkUrl = largeProviderArtwork(collection.artworkUrl, size = 1024),
            tracks = tracks,
            cached = collection,
        )
    }

    // Descargas que no venían de una ficha guardada: se agrupan por álbum y,
    // si solo hay una canción, se muestran como sencillo.
    val looseReleases = downloads
        .filterNot { downloadIdentity(it) in coveredDownloads }
        .groupBy { download ->
            "${normalize(download.artist)}|${normalize(download.album)}"
        }
        .values
        .mapNotNull { group ->
            val providerTracks = group
                .sortedBy { it.trackNumber ?: Int.MAX_VALUE }
                .mapNotNull { download ->
                    if (download.trackId.isBlank() || download.providerId.isBlank()) {
                        null
                    } else {
                        ProviderTrack(
                            id = download.trackId,
                            title = download.title,
                            artist = download.artist,
                            album = download.album,
                            durationMs = download.durationMs,
                            artworkUrl = download.artworkUrl,
                            providerId = download.providerId,
                        )
                    }
                }
            if (providerTracks.isEmpty()) return@mapNotNull null
            val first = group.first()
            val artwork = group.firstNotNullOfOrNull { it.artworkUrl?.takeIf(String::isNotBlank) }
            val trackItems = providerTracks.map { provider ->
                val file = downloadFor(provider)
                LibraryTrackItem(
                    key = "download:${provider.providerId}:${provider.id}",
                    title = provider.title,
                    artist = provider.artist,
                    album = provider.album,
                    durationMs = provider.durationMs,
                    artworkUrl = provider.artworkUrl,
                    providerTrack = provider,
                    downloadedUri = file?.playbackUri()?.toString(),
                )
            }
            LibraryReleaseItem(
                key = "downloads:${normalize(first.artist)}:${normalize(first.album)}",
                title = first.album.ifBlank { first.title },
                artist = first.artist,
                kind = when {
                    first.kind == DownloadKind.PLAYLIST -> LibraryReleaseKind.PLAYLIST
                    group.size > 1 || first.kind == DownloadKind.ALBUM -> LibraryReleaseKind.ALBUM
                    else -> LibraryReleaseKind.SINGLE
                },
                artworkUrl = largeProviderArtwork(artwork, size = 1024),
                tracks = trackItems,
            )
        }

    // Álbumes del teléfono. Se agrupan por artista y álbum para no mezclar dos
    // discos que se llamen igual.
    val localReleases = localSongs
        .groupBy { song ->
            "${normalize(song.album)}|${normalize(song.artist)}"
        }
        .values
        .mapNotNull { songs ->
            val first = songs.firstOrNull() ?: return@mapNotNull null
            val album = first.album.ifBlank { "Sin álbum" }
            val artist = first.artist.ifBlank { "Artista desconocido" }
            val ordered = songs.sortedBy { it.title.lowercase() }
            LibraryReleaseItem(
                key = "local:${normalize(artist)}:${normalize(album)}",
                title = album,
                artist = artist,
                kind = LibraryReleaseKind.ALBUM,
                artworkUrl = first.albumArtUri?.toString(),
                isLocal = true,
                tracks = ordered.map { song ->
                    LibraryTrackItem(
                        key = "local:${song.id}",
                        title = song.title,
                        artist = song.artist,
                        album = song.album,
                        durationMs = song.duration,
                        artworkUrl = song.albumArtUri?.toString(),
                        song = song,
                        downloadedUri = song.contentUri
                            .takeIf { it != Uri.EMPTY }
                            ?.toString(),
                    )
                },
            )
        }

    val releases = (cachedReleases + looseReleases + localReleases)
        .distinctBy { it.key }
        .sortedWith(compareBy({ it.kind.ordinal }, { it.title.lowercase() }))

    val albums = releases.filter { it.kind == LibraryReleaseKind.ALBUM }
    val singles = releases.filter { it.kind == LibraryReleaseKind.SINGLE }

    val artists = releases
        .groupBy { it.artist.ifBlank { "Artista desconocido" } }
        .map { (name, artistReleases) ->
            LibraryArtistItem(
                name = name,
                artworkUrl = artistReleases.firstNotNullOfOrNull {
                    it.artworkUrl?.takeIf(String::isNotBlank)
                },
                releases = artistReleases,
            )
        }
        .sortedBy { it.name.lowercase() }

    val downloadedReleases = releases
        .filter { !it.isLocal && it.downloadedCount > 0 }
        .sortedByDescending { it.cached?.savedAt ?: 0L }

    return LibrarySnapshot(
        releases = releases,
        albums = albums,
        singles = singles,
        artists = artists,
        downloadedReleases = downloadedReleases,
    )
}

private fun downloadIdentity(track: DownloadedTrack): String =
    "${track.providerId}:${track.trackId}:${track.downloadedAt}:${track.uri}"

private fun normalize(value: String): String =
    value.trim().lowercase().replace(Regex("\\s+"), " ")

private fun playRelease(
    viewModel: MusicViewModel,
    release: LibraryReleaseItem,
    index: Int,
) {
    if (release.isLocal) {
        val songs = release.tracks.mapNotNull { it.song }
        val song = release.tracks.getOrNull(index)?.song ?: songs.firstOrNull()
        if (songs.isNotEmpty() && song != null) viewModel.playSongs(songs, song)
        return
    }
    val selected = release.tracks.getOrNull(index)?.providerTrack
    val providerTracks = release.providerTracks
    if (providerTracks.isEmpty()) return
    val providerIndex = if (selected == null) {
        0
    } else {
        providerTracks.indexOfFirst {
            it.id == selected.id && it.providerId == selected.providerId
        }.coerceAtLeast(0)
    }
    viewModel.playProviderQueue(providerTracks, providerIndex)
}
