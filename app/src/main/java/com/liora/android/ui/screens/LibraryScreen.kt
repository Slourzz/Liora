package com.liora.android.ui.screens

import com.liora.android.data.prefs.LioraPrefs
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.liora.android.data.apple.AppleMusicPlaylistRepository
import com.liora.android.data.apple.AppleMusicPlaylistSummary
import com.liora.android.data.downloads.DownloadKind
import com.liora.android.data.downloads.DownloadedCollection
import com.liora.android.data.downloads.DownloadedTrack
import com.liora.android.data.downloads.keys
import com.liora.android.data.downloads.playbackUri
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.model.Song
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.data.spotify.SpotifyPlaylistSummary
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.AddToPlaylistSheet
import com.liora.android.ui.components.AppleMusicLoginDialog
import com.liora.android.ui.components.AppleMusicLogo
import com.liora.android.ui.components.DownloadedCheck
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.components.LocalShimmerMotionEnabled
import com.liora.android.ui.components.LocalSongRow
import com.liora.android.ui.components.PlaylistAutoArtwork
import com.liora.android.ui.components.PlaylistEditorDialog
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.SongArtworkBox
import com.liora.android.ui.components.SpotifyLoginDialog
import com.liora.android.ui.components.SpotifyLogo
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.clearAppleMusicWebSession
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.icons.LioraUiIcons
import com.liora.android.ui.viewmodel.AppleMusicPlaylistsUiState
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.ui.viewmodel.ProviderCollectionPage
import com.liora.android.ui.viewmodel.ProviderOrigin
import com.liora.android.ui.viewmodel.SpotifyPlaylistsUiState
import com.liora.android.ui.viewmodel.UiState
import com.liora.android.ui.viewmodel.YoutubeMusicLibraryState
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Biblioteca de Liora.
 */
@Composable
fun LibraryScreen(
    viewModel: MusicViewModel,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
    themesEnabled: Boolean? = null,
    onOpenDownloads: () -> Unit,
    onOpenAccount: () -> Unit,
    /** Playlist que debe abrirse al llegar desde otro sitio (p. ej. Buscar). */
    openPlaylistId: String? = null,
    onOpenPlaylistConsumed: () -> Unit = {},
) {
    val effectiveThemesEnabled = themesEnabled ?: LioraPrefs(LocalContext.current).themesEnabled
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
    val spotifyState by viewModel.spotifyPlaylists.collectAsState()
    val appleMusicState by viewModel.appleMusicPlaylists.collectAsState()

    val remoteCollection = openProviderCollection?.takeIf { it.origin == ProviderOrigin.LIBRARY }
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
            collapseConnection = collapseConnection,
            downloading = collectionDownloading,
            downloaded = downloadedProviderTracks,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = { viewModel.closeProviderCollection() },
            onRetry = {
                if (remoteCollection.collection.providerId.equals("appleMusic", ignoreCase = true)) {
                    viewModel.openAppleMusicPlaylist(
                        remoteCollection.collection.id,
                        forceRefresh = true,
                    )
                } else if (remoteCollection.collection.providerId == "spotify") {
                    viewModel.openSpotifyPlaylist(
                        remoteCollection.collection.id,
                        forceRefresh = true,
                    )
                } else {
                    viewModel.openProviderCollection(
                        remoteCollection.collection,
                        remoteCollection.origin,
                    )
                }
            },
            onPlay = playFromCollection,
            onDownload = viewModel::downloadProviderTrack,
            onDownloadCollection = { viewModel.downloadProviderCollection(remoteCollection) },
            onAddToQueue = viewModel::addProviderTrackToQueue,
            onPlayNext = viewModel::playProviderTrackNext,
            onSwipeToLike = viewModel::likeProviderTrack,
            onDeleteCollection = {
                viewModel.deleteProviderCollection(remoteCollection.collection)
            },
            onImportPlaylist = when {
                remoteCollection.collection.providerId.equals("spotify", ignoreCase = true) -> {
                    {
                        val id = remoteCollection.collection.id
                        viewModel.closeProviderCollection()
                        viewModel.importSpotifyPlaylist(id)
                    }
                }
                remoteCollection.collection.providerId.equals("appleMusic", ignoreCase = true) -> {
                    {
                        val id = remoteCollection.collection.id
                        viewModel.closeProviderCollection()
                        viewModel.importAppleMusicPlaylist(id)
                    }
                }
                else -> null
            },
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
        snapshot = withContext(Dispatchers.Default) {
            buildLibrarySnapshot(localSongs, downloads, collections)
        }
    }

    val pages = remember { mutableStateListOf<LibraryPage>(LibraryPage.Home) }
    val page = pages.lastOrNull() ?: LibraryPage.Home
    val goBack: () -> Unit = {
        if (pages.size > 1) pages.removeAt(pages.lastIndex)
    }
    BackHandler(enabled = pages.size > 1) { goBack() }

    val navigate: (LibraryPage) -> Unit = { destination ->
        pages.add(destination)
    }

    // Si venimos de Buscar tocando una playlist de la biblioteca, se abre
    // directamente su ficha y se limpia la petición para no repetirla.
    LaunchedEffect(openPlaylistId) {
        val id = openPlaylistId ?: return@LaunchedEffect
        if (playlists.any { it.id == id } && playlists.isNotEmpty()) {
            navigate(LibraryPage.Playlist(id))
        }
        onOpenPlaylistConsumed()
    }

    var addTrack by remember { mutableStateOf<PlaylistTrack?>(null) }
    var editorOpen by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<LioraPlaylist?>(null) }
    var spotifyLoginOpen by remember { mutableStateOf(false) }
    var appleMusicLoginOpen by remember { mutableStateOf(false) }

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

    LaunchedEffect(page, snapshot, playlists) {
        val orphan = when (page) {
            is LibraryPage.Release -> snapshot.releases.none { it.key == page.key }
            is LibraryPage.Artist -> snapshot.artists.none { it.name == page.name }
            is LibraryPage.Playlist -> playlists.none { it.id == page.id }
            else -> false
        }
        if (orphan) goBack()
    }

    LaunchedEffect(appleMusicState.importedPlaylistId) {
        val created = appleMusicState.importedPlaylistId ?: return@LaunchedEffect
        if (page !is LibraryPage.AppleMusic) return@LaunchedEffect
        if (playlists.any { it.id == created }) {
            viewModel.clearAppleMusicImportResult()
            navigate(LibraryPage.Playlist(created))
        }
    }

    LaunchedEffect(spotifyState.importedPlaylistId) {
        val created = spotifyState.importedPlaylistId ?: return@LaunchedEffect
        if (page !is LibraryPage.Spotify) return@LaunchedEffect
        viewModel.clearSpotifyImportResult()
        if (playlists.any { it.id == created }) {
            navigate(LibraryPage.Playlist(created))
        }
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
                onOpenYoutubeCollection = { viewModel.openProviderCollection(it, ProviderOrigin.LIBRARY) },
                currentSong = currentSong,
                isPlaying = isPlaying,
                avatarUri = avatarUri,
                viewModel = viewModel,
                onOpenAccount = onOpenAccount,
                onOpenHistory = { navigate(LibraryPage.History) },
                onOpenSpotify = { navigate(LibraryPage.Spotify) },
                onOpenAppleMusic = { navigate(LibraryPage.AppleMusic) },
                spotifyState = spotifyState,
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

            LibraryPage.Spotify -> LibrarySpotifyScreen(
                state = spotifyState,
                avatarUri = avatarUri,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                themesEnabled = effectiveThemesEnabled,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = goBack,
                onConnect = { spotifyLoginOpen = true },
                onLoad = { force -> viewModel.loadSpotifyPlaylists(force) },
                onOpenPlaylist = { idOrLink, summary ->
                    viewModel.openSpotifyPlaylist(idOrLink, summary)
                },
                onDismissMessage = viewModel::clearSpotifyImportResult,
            )

            LibraryPage.AppleMusic -> LibraryAppleMusicScreen(
                state = appleMusicState,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                themesEnabled = effectiveThemesEnabled,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = goBack,
                onLoad = { force -> viewModel.loadAppleMusicPlaylists(force) },
                onOpenLink = { link -> viewModel.openAppleMusicPlaylist(link) },
                onOpenPlaylist = { id, summary -> viewModel.openAppleMusicPlaylist(id, summary) },
                onDismissMessage = viewModel::clearAppleMusicImportResult,
                onConnect = { appleMusicLoginOpen = true },
                onDisconnect = {
                    clearAppleMusicWebSession()
                    viewModel.disconnectAppleMusic()
                },
                onDismissConnectError = viewModel::clearAppleMusicConnectError,
            )

            is LibraryPage.Category -> key(current.category) {
                LibraryCategoryScreen(
                    category = current.category,
                    snapshot = snapshot,
                    downloads = downloads,
                    playlists = playlists,
                    youtubeSignedIn = youtubeSignedIn,
                    youtubeLibrary = youtubeLibrary,
                    onOpenYoutubeCollection = { viewModel.openProviderCollection(it, ProviderOrigin.LIBRARY) },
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
                    onLikeSong = viewModel::likeSong,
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
                    LioraPlaylistScreen(
                        playlist = playlist,
                        downloads = downloads,
                        downloading = collectionDownloading,
                        downloadedKeys = downloadedProviderTracks,
                        bottomPadding = bottomPadding,
                        collapseConnection = collapseConnection,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        themesEnabled = effectiveThemesEnabled,
                        isOnline = isOnline,
                        onBack = goBack,
                        onPlay = { tracks, index ->
                            viewModel.playPlaylist(playlist.copy(tracks = tracks), index)
                        },
                        onDelete = { deletePlaylist(playlist) },
                        onRemoveTrack = { track ->
                            viewModel.removePlaylistTrack(playlist.id, track.key)
                        },
                        onAddToPlaylist = { provider ->
                            addTrack = PlaylistTrack.from(provider)
                        },
                        onDownloadAll = { viewModel.downloadPlaylist(playlist) },
                        onApplyEdit = { title, description, coverPath, tracks ->
                            viewModel.applyPlaylistEdit(
                                playlistId = playlist.id,
                                title = title,
                                coverPath = coverPath,
                                description = description,
                                privacyStatus = playlist.privacyStatus,
                                tracks = tracks,
                            )
                        },
                        onQueueAll = { tracks, playNext ->
                            if (playNext) {
                                viewModel.playPlaylistTracksNext(tracks)
                            } else {
                                viewModel.addPlaylistTracksToQueue(tracks)
                            }
                        },
                        onAddToQueue = viewModel::addPlaylistTrackToQueue,
                        onPlayNext = viewModel::playPlaylistTrackNext,
                        onSwipeToLike = viewModel::likePlaylistTrack,
                        onDownloadTrack = viewModel::downloadProviderTrack,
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

    if (spotifyLoginOpen) {
        SpotifyLoginDialog(
            onDismiss = { spotifyLoginOpen = false },
            onConnected = { cookie ->
                spotifyLoginOpen = false
                viewModel.connectSpotify(cookie)
            },
        )
    }

    if (appleMusicLoginOpen) {
        AppleMusicLoginDialog(
            onDismiss = {
                appleMusicLoginOpen = false
                clearAppleMusicWebSession()
            },
            onConnected = { developerToken, userToken ->
                appleMusicLoginOpen = false
                clearAppleMusicWebSession()
                viewModel.connectAppleMusic(developerToken, userToken)
            },
        )
    }
}

private sealed interface LibraryPage {
    data object Home : LibraryPage
    data object History : LibraryPage
    data object Spotify : LibraryPage
    data object AppleMusic : LibraryPage
    data class Category(val category: LibraryCategory) : LibraryPage
    data class Release(val key: String) : LibraryPage
    data class Artist(val name: String) : LibraryPage
    data class Playlist(val id: String) : LibraryPage
}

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
        onSwipeToLike = viewModel::likeProviderTrack,
    )
}

private enum class LibraryCategory(val title: String) {
    PLAYLISTS("Playlists"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    SONGS("Canciones"),
    DOWNLOADS("Descargas"),
    SINGLES("Sencillos"),
}

@Immutable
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
    onOpenSpotify: () -> Unit,
    onOpenAppleMusic: () -> Unit,
    spotifyState: SpotifyPlaylistsUiState,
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
    val localSongs = songs
    val previewSongs = remember(songs) { songs.take(8) }
    val playlistItems = remember(playlists, youtubeLibrary.playlists, youtubeSignedIn) {
        buildUnifiedPlaylists(playlists, youtubeLibrary.playlists, youtubeSignedIn)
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
                .glassSource(
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    scrollableState = listState,
                )
                .background(MaterialTheme.colorScheme.background),
        ) {
            CompositionLocalProvider(
                LocalShimmerMotionEnabled provides (!listState.isScrollInProgress),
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
                    item(key = "library-header", contentType = "header") {
                        MusicScreenHeader(
                            title = "Biblioteca",
                            avatarUri = avatarUri,
                            viewModel = viewModel,
                            onOpenAccount = onOpenAccount,
                            onOpenDownloads = onOpenDownloads,
                            onOpenHistory = onOpenHistory,
                            topPadding = 53.dp,
                            showActions = false,
                        )
                    }

                    // Accesos rápidos estilo minimalista con divisor y flecha
                    item(key = "library-quick-links", contentType = "quick_links") {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        ) {
                            LibraryQuickRow(
                                title = "Descargas",
                                onClick = onOpenDownloads,
                            ) {
                                Icon(
                                    imageVector = LioraIcons.Default.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 40.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            )
                            LibraryQuickRow(
                                title = "Música local",
                                onClick = { onOpenCategory(LibraryCategory.SONGS) },
                            ) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.Folder,
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 40.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            )
                            LibraryQuickRow(
                                title = "Spotify",
                                onClick = onOpenSpotify,
                            ) {
                                SpotifyLogo(modifier = Modifier.size(22.dp))
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 40.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            )
                            LibraryQuickRow(
                                title = "Apple Music",
                                onClick = onOpenAppleMusic,
                            ) {
                                AppleMusicLogo(modifier = Modifier.size(22.dp))
                            }
                        }
                    }

                    // Tarjeta cuadrada «En el dispositivo»
                    item(key = "library-device-header", contentType = "section_title") {
                        LibrarySectionTitle("En el dispositivo")
                    }
                    item(key = "library-device-content", contentType = "device_card") {
                        LibraryDeviceCard(
                            title = "Música local",
                            subtitle = "En el dispositivo · ${categoryCountLabel(songs.size, "pista", "pistas")}",
                            artworkUrl = songs.firstOrNull()?.albumArtUri?.toString(),
                            onClick = { onOpenCategory(LibraryCategory.SONGS) },
                        )
                    }

                    if (youtubeSignedIn && youtubeLibrary.loading) {
                        item(key = "library-refreshing", contentType = "status_notice") {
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
                        item(key = "library-youtube-error", contentType = "status_notice") {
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

                    item(key = "library-playlists-header", contentType = "section_header") {
                        SectionHeader(
                            title = "Listas de reproducción",
                            action = "Ver todo",
                            onAction = { onOpenCategory(LibraryCategory.PLAYLISTS) },
                        )
                    }
                    item(key = "library-playlists-content", contentType = "horizontal_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(
                                items = playlistItems,
                                key = { it.key },
                                contentType = { "playlist_card" },
                            ) { entry ->
                                when (entry) {
                                    is UnifiedPlaylistItem.Local -> {
                                        val onClick = remember(entry.playlist.id, onOpenPlaylist) { { onOpenPlaylist(entry.playlist) } }
                                        UnifiedLibraryCard(
                                            title = entry.playlist.title,
                                            subtitle = entry.playlist.subtitle,
                                            artworkUrl = entry.playlist.coverUrl,
                                            autoArtworkUrls = entry.playlist.generatedCoverUrls,
                                            onClick = onClick,
                                        )
                                    }
                                    is UnifiedPlaylistItem.Remote -> {
                                        val onClick = remember(entry.collection.id, onOpenYoutubeCollection) {
                                            {
                                                onOpenYoutubeCollection(
                                                    entry.collection.copy(
                                                        title = entry.displayTitle,
                                                        subtitle = entry.displaySubtitle,
                                                        artworkUrl = entry.displayArtworkUrl,
                                                    ),
                                                )
                                            }
                                        }
                                        UnifiedLibraryCard(
                                            title = entry.displayTitle,
                                            subtitle = entry.displaySubtitle.ifBlank { "Playlist" },
                                            artworkUrl = entry.displayArtworkUrl,
                                            likedSongs = entry.useLikedArtwork,
                                            onClick = onClick,
                                        )
                                    }
                                }
                            }
                            item(key = "library-new-playlist", contentType = "action_card") {
                                CreatePlaylistCard(onClick = onCreatePlaylist)
                            }
                            item(key = "library-import-spotify", contentType = "action_card") {
                                ImportSpotifyCard(onClick = onOpenSpotify)
                            }
                            item(key = "library-import-apple-music", contentType = "action_card") {
                                ImportAppleMusicCard(onClick = onOpenAppleMusic)
                            }
                        }
                    }

                    if (snapshot.albums.isNotEmpty()) {
                        item(key = "library-albums-header", contentType = "section_header") {
                            SectionHeader(
                                title = "Álbumes",
                                action = "Ver todo",
                                onAction = { onOpenCategory(LibraryCategory.ALBUMS) },
                            )
                        }
                        item(key = "library-albums-content", contentType = "horizontal_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = snapshot.albums,
                                    key = { it.key },
                                    contentType = { "release_card" },
                                ) { release ->
                                    val onReleaseClick = remember(release.key) { { onOpenRelease(release) } }
                                    LibraryReleaseCard(
                                        release = release,
                                        onClick = onReleaseClick,
                                    )
                                }
                            }
                        }
                    }

                    if (artistItems.isNotEmpty()) {
                        item(key = "library-artists-header", contentType = "section_header") {
                            SectionHeader(
                                title = "Artistas",
                                action = "Ver todo",
                                onAction = { onOpenCategory(LibraryCategory.ARTISTS) },
                            )
                        }
                        item(key = "library-artists-content", contentType = "horizontal_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = artistItems,
                                    key = { it.key },
                                    contentType = { "artist_card" },
                                ) { item ->
                                    when (item) {
                                        is UnifiedArtistItem.Local -> {
                                            val onClick = remember(item.artist.name, onOpenArtist) { { onOpenArtist(item.artist) } }
                                            LibraryArtistCard(
                                                artist = item.artist,
                                                onClick = onClick,
                                            )
                                        }
                                        is UnifiedArtistItem.Remote -> {
                                            val onClick = remember(item.collection.id, onOpenYoutubeCollection) { { onOpenYoutubeCollection(item.collection) } }
                                            UnifiedLibraryArtistCard(
                                                name = item.collection.title,
                                                subtitle = item.collection.subtitle.ifBlank { "Artista" },
                                                artworkUrl = item.collection.artworkUrl,
                                                onClick = onClick,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (songs.isNotEmpty() || youtubeSignedIn) {
                        item(key = "library-songs-header", contentType = "section_header") {
                            SectionHeader(
                                title = "Canciones",
                                action = "Ver todo",
                                onAction = { onOpenCategory(LibraryCategory.SONGS) },
                            )
                        }
                        if (youtubeSignedIn) {
                            item(key = "library-saved-songs-shortcut", contentType = "unified_row") {
                                val onClick = remember(savedSongsCollection.id, onOpenYoutubeCollection) {
                                    { onOpenYoutubeCollection(savedSongsCollection) }
                                }
                                UnifiedLibraryRow(
                                    title = savedSongsCollection.title,
                                    subtitle = savedSongsCollection.subtitle,
                                    artworkUrl = null,
                                    onClick = onClick,
                                    leadingIcon = LioraIcons.Default.MusicNote,
                                )
                            }
                        }
                        items(
                            items = previewSongs,
                            key = { "library-song-${it.id}" },
                            contentType = { "local_song_row" },
                        ) { song ->
                            val onSongClick = remember(song.id, localSongs) { { onPlaySong(song) } }
                            LocalSongRow(
                                song = song,
                                onClick = onSongClick,
                                liquidGlass = liquidGlass,
                                backdrop = backdrop,
                                onAddToPlaylist = onAddSongToPlaylist,
                                onAddToQueue = onAddToQueue,
                                onPlayNext = onPlayNext,
                                onSwipeToLike = viewModel::likeSong,
                                isCurrent = song.id == currentSong?.id,
                                isPlaying = isPlaying,
                            )
                        }
                    }

                    item(key = "library-downloads-header", contentType = "section_header") {
                        SectionHeader(
                            title = "Descargas",
                            action = "Ver todo",
                            onAction = onOpenDownloads,
                        )
                    }
                    if (snapshot.downloadedReleases.isEmpty()) {
                        item(key = "library-downloads-empty", contentType = "empty_downloads") {
                            DownloadsShortcut(onClick = onOpenDownloads)
                        }
                    } else {
                        item(key = "library-downloads-content", contentType = "horizontal_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = snapshot.downloadedReleases,
                                    key = { it.key },
                                    contentType = { "release_card" },
                                ) { release ->
                                    val onReleaseClick = remember(release.key) { { onOpenRelease(release) } }
                                    LibraryReleaseCard(
                                        release = release,
                                        onClick = onReleaseClick,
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
                            imageVector = ImageVector.vectorResource(LioraIcons.Res.SolarHistoryBold),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(43.dp),
                        )
                    }
                    Text(
                        text = "Tu música deja huella",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 22.dp),
                    )
                    Text(
                        text = "Aquí aparecerán las canciones que reproduzcas, en el mismo orden en que las escuchaste.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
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
                                            imageVector = LioraIcons.Default.PlayArrow,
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
                                    text = group.title.uppercase(Locale.ROOT),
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
                imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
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
                TextButton(onClick = {
                    viewModel.clearPlaybackHistory()
                    confirmClear = false
                }) { Text("Borrar") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancelar") }
            },
        )
    }
}

@Immutable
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
        val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = if (entry.playedAt > 0L) timeFormat.format(Date(entry.playedAt)) else "—",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp, fontWeight = FontWeight.Medium,
            )
            if (playable) {
                Icon(
                    imageVector = LioraIcons.Default.PlayArrow,
                    contentDescription = "Reproducir ${entry.title}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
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
                        imageVector = LioraIcons.Rounded.GridView,
                        contentDescription = "Vista de cuadrícula",
                        tint = if (gridLayout) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(onClick = { onGridLayoutChange(false) }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Rounded.List,
                        contentDescription = "Vista de lista",
                        tint = if (!gridLayout) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Immutable
private sealed interface UnifiedPlaylistItem {
    val key: String
    @Immutable
    data class Local(val playlist: LioraPlaylist) : UnifiedPlaylistItem {
        override val key: String = "local:${playlist.id}"
    }
    @Immutable
    data class Remote(
        val collection: ProviderCollection,
        override val key: String = "remote:${collection.id}",
        val displayTitle: String = collection.title,
        val displaySubtitle: String = collection.subtitle,
        val displayArtworkUrl: String? = collection.artworkUrl,
        val useLikedArtwork: Boolean = false,
    ) : UnifiedPlaylistItem
}

@Immutable
private sealed interface UnifiedAlbumItem {
    val key: String
    @Immutable
    data class Local(val release: LibraryReleaseItem) : UnifiedAlbumItem {
        override val key: String = "local:${release.key}"
    }
    @Immutable
    data class Remote(val collection: ProviderCollection, override val key: String = "remote:${collection.id}") : UnifiedAlbumItem
}

@Immutable
private sealed interface UnifiedArtistItem {
    val key: String
    @Immutable
    data class Local(val artist: LibraryArtistItem) : UnifiedArtistItem {
        override val key: String = "local:${artist.name.lowercase()}"
    }
    @Immutable
    data class Remote(val collection: ProviderCollection, override val key: String = "remote:${collection.id}") : UnifiedArtistItem
}

private fun buildUnifiedPlaylists(
    local: List<LioraPlaylist>,
    remote: List<ProviderCollection>,
    includeLikedSongs: Boolean,
): List<UnifiedPlaylistItem> {
    val linkedIds = local.mapNotNull { playlist -> playlist.remotePlaylistId?.let(::canonicalPlaylistId) }.toSet()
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
                title = "Música que me gusta",
                subtitle = "Lista creada automáticamente",
                kind = ProviderCollectionKind.PLAYLIST,
                providerId = "ytmusic",
            )).copy(id = "VLLM", providerId = "ytmusic")
            // La colección de Me gusta de YouTube Music siempre usa su
            // portada oficial (pulgar arriba), sin heredar la carátula del
            // espejo local.
            add(
                UnifiedPlaylistItem.Remote(
                    collection = likedCollection,
                    key = "special:liked-songs",
                    displayTitle = localLiked?.title?.takeIf { it.isNotBlank() } ?: "Música que me gusta",
                    displaySubtitle = localLiked?.subtitle?.takeIf { it.isNotBlank() }
                        ?: "Lista creada automáticamente",
                    displayArtworkUrl = null,
                    useLikedArtwork = true,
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
        .lowercase(Locale.ROOT)
        .replace(Regex("\\s+"), " ")
private fun albumIdentity(title: String, artist: String): String =
    "${normalizeLibraryText(title)}|${normalizeLibraryText(artist)}"

@Composable
internal fun LikedSongsArtwork(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    spotify: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 12.dp else 16.dp))
            .background(
                if (spotify) {
                    // Portada oficial de "Canciones que te gustan" de Spotify.
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF450AF5),
                            Color(0xFF8E8EE5),
                            Color(0xFFC4EFD9),
                        ),
                    )
                } else {
                    // Portada oficial de "Música que me gusta" de YouTube Music.
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF8E6CEF),
                            Color(0xFFF058A8),
                        ),
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (spotify) {
            Icon(
                imageVector = LioraUiIcons.HeartFilled,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(if (compact) 22.dp else 46.dp),
            )
        } else {
            Icon(
                imageVector = LioraIcons.Rounded.ThumbUp,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(if (compact) 26.dp else 56.dp),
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
    modifier: Modifier = Modifier.width(156.dp),
    likedSongs: Boolean = false,
    autoArtworkUrls: List<String?> = emptyList(),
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
        } else if (autoArtworkUrls.isNotEmpty()) {
            PlaylistAutoArtwork(
                artworkUrls = autoArtworkUrls,
                maxSizePx = 512,
                iconSize = 30.dp,
                cornerRadius = 16.dp,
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
                    .clip(RoundedCornerShape(16.dp)),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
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
    modifier: Modifier = Modifier.width(156.dp),
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        SmartArtwork(
            source = artworkUrl,
            maxSizePx = 512,
            iconSize = 32.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp)),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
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
private fun UnifiedLibraryRow(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
    leadingIcon: ImageVector? = null,
    circularArtwork: Boolean = false,
    likedSongs: Boolean = false,
    autoArtworkUrls: List<String?> = emptyList(),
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
        } else if (autoArtworkUrls.isNotEmpty()) {
            PlaylistAutoArtwork(
                artworkUrls = autoArtworkUrls,
                maxSizePx = 256,
                iconSize = 24.dp,
                cornerRadius = 12.dp,
                modifier = Modifier.size(58.dp),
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
                imageVector = LioraIcons.Default.Download,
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
            imageVector = LioraIcons.Default.Download,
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
    modifier: Modifier = Modifier.width(156.dp),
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
                    .clip(RoundedCornerShape(16.dp)),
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
            modifier = Modifier.padding(top = 8.dp),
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
private fun CreatePlaylistCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(156.dp),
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
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            text = "Nueva lista",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 8.dp),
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
    modifier: Modifier = Modifier.width(156.dp),
) {
    val totalTracks = remember(artist.releases) {
        artist.releases.sumOf { it.tracks.size }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        SmartArtwork(
            source = artist.artworkUrl,
            maxSizePx = 512,
            iconSize = 32.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp)),
        )
        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = categoryCountLabel(totalTracks, "canción", "canciones"),
            style = MaterialTheme.typography.bodySmall,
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
    onLikeSong: (Song) -> Unit = {},
    onPlayDownloadedTrack: (DownloadedTrack) -> Unit,
    onManageDownloads: () -> Unit,
) {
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
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassSource(
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        scrollableState = listState,
                    )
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
                                items(
                                    items = rows,
                                    key = { row -> "album-row-${row.firstOrNull()?.key.orEmpty()}" },
                                    contentType = { if (gridLayout) "grid_row" else "list_row" },
                                ) { row ->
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
                                if (gridLayout) artistItems.chunked(2) else artistItems.map { listOf(it) }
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
                                items(
                                    items = rows,
                                    key = { row -> "artist-row-${row.firstOrNull()?.key.orEmpty()}" },
                                    contentType = { if (gridLayout) "grid_row" else "list_row" },
                                ) { row ->
                                    if (gridLayout) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        ) {
                                            row.forEach { item ->
                                                Box(Modifier.weight(1f)) {
                                                    when (item) {
                                                        is UnifiedArtistItem.Local -> LibraryArtistCard(
                                                            artist = item.artist,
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
                                            if (row.size == 1) Spacer(Modifier.weight(1f))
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
                                                circularArtwork = false,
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
                                items(
                                    items = rows,
                                    key = { row -> "playlist-row-${row.firstOrNull()?.key ?: "create"}" },
                                    contentType = { if (gridLayout) "grid_row" else "list_row" },
                                ) { row ->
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
                                                            autoArtworkUrls = item.playlist.generatedCoverUrls,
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
                                                leadingIcon = LioraIcons.Default.Add,
                                                onClick = onCreatePlaylist,
                                            )
                                        } else when (item) {
                                            is UnifiedPlaylistItem.Local -> UnifiedLibraryRow(
                                                title = item.playlist.title,
                                                subtitle = item.playlist.subtitle,
                                                artworkUrl = item.playlist.coverUrl,
                                                autoArtworkUrls = item.playlist.generatedCoverUrls,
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
                                            leadingIcon = LioraIcons.Default.MusicNote,
                                            onClick = { onOpenYoutubeCollection(savedSongsCollection) },
                                        )
                                    }
                                }
                                items(
                                    items = localSongs,
                                    key = { "category-song-${it.id}" },
                                    contentType = { "local_song_row" },
                                ) { song ->
                                    val onSongClick = remember(song.id, localSongs) { { onPlaySong(song) } }
                                    LocalSongRow(
                                        song = song,
                                        onClick = onSongClick,
                                        liquidGlass = liquidGlass,
                                        backdrop = backdrop,
                                        onAddToPlaylist = onAddSongToPlaylist,
                                        onAddToQueue = onAddToQueue,
                                        onPlayNext = onPlayNext,
                                        onSwipeToLike = onLikeSong,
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

            LibraryBackBar(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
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
        SmartArtwork(source = artworkUrl, maxSizePx = 256, iconSize = 24.dp, modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (trackCount == 1) "1 canción descargada" else "$trackCount canciones descargadas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(LioraIcons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DownloadsLibraryEmpty(onManageDownloads: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 54.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(LioraIcons.Default.Download, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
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
                .clip(RoundedCornerShape(12.dp)),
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

@Composable
private fun LibraryQuickRow(
    title: String,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = LioraIcons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun LibrarySectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
    )
}

@Composable
private fun LibraryDeviceCard(
    title: String,
    subtitle: String,
    artworkUrl: String?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .width(156.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
    ) {
        SmartArtwork(
            source = artworkUrl,
            maxSizePx = 512,
            iconSize = 36.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp)),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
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
private fun ImportSpotifyCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(156.dp),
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
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            SpotifyLogo(modifier = Modifier.size(44.dp))
        }
        Text(
            text = "Importar de Spotify",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = "Desde un enlace de playlist",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ImportAppleMusicCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(156.dp),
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
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
            contentAlignment = Alignment.Center,
        ) {
            AppleMusicLogo(modifier = Modifier.size(44.dp))
        }
        Text(
            text = "Importar de Apple",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = "Desde un enlace de playlist",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private enum class LibraryServiceStyleMode {
    MATERIAL_YOU,
    APPLE_GLASS,
    APPLE_HAZE,
}

private fun resolveLibraryServiceStyleMode(
    themesEnabled: Boolean,
    liquidGlass: Boolean,
): LibraryServiceStyleMode = when {
    themesEnabled -> LibraryServiceStyleMode.MATERIAL_YOU
    liquidGlass -> LibraryServiceStyleMode.APPLE_GLASS
    else -> LibraryServiceStyleMode.APPLE_HAZE
}

@Immutable
private data class LibraryServiceTokens(
    val mode: LibraryServiceStyleMode,
    val isDark: Boolean,
    val pageBackground: Color,
    val surfaceColor: Color,
    val controlFill: Color,
    val controlBorder: Color,
    val activeToggleFill: Color,
    val primaryLabel: Color,
    val secondaryLabel: Color,
    val placeholderLabel: Color,
    val separator: Color,
    val artworkHairline: Color,
    val accent: Color,
    val accentContent: Color,
    val destructive: Color,
    val errorSurface: Color,
    val useGlassChrome: Boolean,
    val searchPillFill: Color,
    val searchPillBorder: Color,
    val heroAmbientTint: Color,
    val cardRadius: Dp,
    val artworkRadius: Dp,
    val gridArtworkRadius: Dp,
)

@Composable
private fun rememberLibraryServiceTokens(
    mode: LibraryServiceStyleMode,
    appleAccentDark: Color,
    appleAccentLight: Color,
): LibraryServiceTokens {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f

    return remember(mode, scheme, isDark, appleAccentDark, appleAccentLight) {
        when (mode) {
            LibraryServiceStyleMode.MATERIAL_YOU -> LibraryServiceTokens(
                mode = mode,
                isDark = isDark,
                pageBackground = scheme.background,
                surfaceColor = scheme.surfaceContainerLow,
                controlFill = scheme.surfaceContainerHighest,
                controlBorder = Color.Transparent,
                activeToggleFill = scheme.surface,
                primaryLabel = scheme.onSurface,
                secondaryLabel = scheme.onSurfaceVariant,
                placeholderLabel = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                separator = scheme.outlineVariant.copy(alpha = 0.25f),
                artworkHairline = Color.Transparent,
                accent = scheme.primary,
                accentContent = scheme.onPrimary,
                destructive = scheme.error,
                errorSurface = scheme.errorContainer,
                useGlassChrome = false,
                searchPillFill = scheme.surfaceContainerHighest,
                searchPillBorder = Color.Transparent,
                heroAmbientTint = Color.Transparent,
                cardRadius = 24.dp,
                artworkRadius = 12.dp,
                gridArtworkRadius = 18.dp,
            )

            LibraryServiceStyleMode.APPLE_GLASS -> {
                val accent = if (isDark) appleAccentDark else appleAccentLight
                LibraryServiceTokens(
                    mode = mode,
                    isDark = isDark,
                    pageBackground = if (isDark) Color(0xFF000000) else Color(0xFFF8F8FA),
                    surfaceColor = if (isDark) Color(0xFF1C1C1E) else Color.White,
                    controlFill = if (isDark) {
                        Color.White.copy(alpha = 0.13f)
                    } else {
                        Color(0xFFE6E6E8).copy(alpha = 0.88f)
                    },
                    controlBorder = if (isDark) {
                        Color.White.copy(alpha = 0.16f)
                    } else {
                        Color.White.copy(alpha = 0.78f)
                    },
                    activeToggleFill = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White,
                    primaryLabel = if (isDark) Color.White else Color(0xFF0A0A0C),
                    secondaryLabel = if (isDark) Color(0xFF8E8E93) else Color(0xFF6E6E73),
                    placeholderLabel = if (isDark) Color(0xFF8E8E93) else Color(0xFF7B7B80),
                    separator = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f),
                    artworkHairline = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f),
                    accent = accent,
                    accentContent = Color.White,
                    destructive = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30),
                    errorSurface = Color(0xFFFF3B30).copy(alpha = if (isDark) 0.18f else 0.10f),
                    useGlassChrome = true,
                    searchPillFill = if (isDark) {
                        Color(0xFF2C2C2E).copy(alpha = 0.74f)
                    } else {
                        Color(0xFFE5E5E7).copy(alpha = 0.82f)
                    },
                    searchPillBorder = if (isDark) {
                        Color.White.copy(alpha = 0.16f)
                    } else {
                        Color.White.copy(alpha = 0.72f)
                    },
                    heroAmbientTint = accent.copy(alpha = if (isDark) 0.11f else 0.045f),
                    cardRadius = 20.dp,
                    artworkRadius = 10.dp,
                    gridArtworkRadius = 14.dp,
                )
            }

            LibraryServiceStyleMode.APPLE_HAZE -> {
                val accent = if (isDark) appleAccentDark else appleAccentLight
                LibraryServiceTokens(
                    mode = mode,
                    isDark = isDark,
                    pageBackground = if (isDark) Color(0xFF000000) else Color(0xFFF8F8FA),
                    surfaceColor = if (isDark) Color(0xFF1C1C1E) else Color.White,
                    controlFill = if (isDark) Color(0xFF252528) else Color(0xFFE6E6E8),
                    controlBorder = if (isDark) {
                        Color.White.copy(alpha = 0.08f)
                    } else {
                        Color.Black.copy(alpha = 0.04f)
                    },
                    activeToggleFill = if (isDark) Color(0xFF3A3A3D) else Color.White,
                    primaryLabel = if (isDark) Color.White else Color(0xFF0A0A0C),
                    secondaryLabel = if (isDark) Color(0xFF8E8E93) else Color(0xFF6E6E73),
                    placeholderLabel = if (isDark) Color(0xFF7D7D82) else Color(0xFF76767A),
                    separator = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f),
                    artworkHairline = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.07f),
                    accent = accent,
                    accentContent = Color.White,
                    destructive = if (isDark) Color(0xFFFF453A) else Color(0xFFFF3B30),
                    errorSurface = if (isDark) Color(0xFF2F1716) else Color(0xFFFCECEA),
                    useGlassChrome = false,
                    searchPillFill = if (isDark) Color(0xFF252528) else Color(0xFFE6E6E8),
                    searchPillBorder = Color.Transparent,
                    heroAmbientTint = Color.Transparent,
                    cardRadius = 20.dp,
                    artworkRadius = 10.dp,
                    gridArtworkRadius = 14.dp,
                )
            }
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private val ServiceHeaderExpandedHeight = 176.dp
private val ServiceHeaderSidePadding = 16.dp
private val ServiceHeaderRow1Top = 8.dp
private val ServiceHeaderCircleSize = 42.dp
private val ServiceHeaderCircleGap = 8.dp
private val ServiceHeaderRow2Top = 64.dp
private val ServiceHeaderRow2Height = 40.dp
private val ServiceHeaderRow3Top = 116.dp
private val ServiceSearchExpandedHeight = 48.dp
private val ServiceSearchCollapsedHeight = 42.dp
private val ServiceCollapseDistance = 108.dp

/**
 * Cabecera flotante con morph continuo 1:1 al hacer scroll:
 * t = 0f -> logo + título + toggle [Grid | List], búsqueda + lupa circular, <, avatar y ⋮.
 * t = 1f -> <, búsqueda compacta centrada, avatar en el borde derecho.
 */
@Composable
private fun LibraryServiceMorphHeader(
    title: String,
    logo: @Composable () -> Unit,
    query: String,
    onQueryChange: (String) -> Unit,
    isLinkQuery: Boolean,
    gridLayout: Boolean,
    onGridLayoutChange: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    avatarUri: String?,
    accountConnected: Boolean,
    onAccountClick: () -> Unit,
    onBack: () -> Unit,
    morphFraction: Float,
    tokens: LibraryServiceTokens,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    menuContent: @Composable (dismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val t = morphFraction.coerceIn(0f, 1f)
    var menuExpanded by remember { mutableStateOf(false) }

    val titleFade = (1f - t / 0.62f).coerceIn(0f, 1f)
    val overflowFade = (1f - t / 0.50f).coerceIn(0f, 1f)
    val actionBtnFade = (1f - t / 0.52f).coerceIn(0f, 1f)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidth = maxWidth
        val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val searchTop = lerp(ServiceHeaderRow3Top, ServiceHeaderRow1Top, t)
        val searchHeight = lerp(ServiceSearchExpandedHeight, ServiceSearchCollapsedHeight, t)
        val headerHeight = searchTop + searchHeight + 12.dp

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = tokens.pageBackground,
            alpha = ((t - 0.05f) / 0.65f).coerceIn(0f, 1f),
            modifier = Modifier.align(Alignment.TopCenter),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInset)
                .height(headerHeight),
        ) {
            // 1. Botón volver (<)
            LioraCircleAction(
                onClick = onBack,
                liquidGlass = tokens.useGlassChrome,
                backdrop = backdrop,
                size = ServiceHeaderCircleSize,
                nonGlassBackground = tokens.controlFill,
                modifier = Modifier
                    .offset(x = ServiceHeaderSidePadding, y = ServiceHeaderRow1Top)
                    .then(
                        if (!tokens.useGlassChrome && tokens.controlBorder != Color.Transparent) {
                            Modifier.border(0.5.dp, tokens.controlBorder, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
            ) {
                SfBackChevronIcon(color = tokens.primaryLabel)
            }

            // 2. Botón menú (⋮): se encoge y desaparece al subir
            if (overflowFade > 0.01f) {
                val overflowX = totalWidth - ServiceHeaderSidePadding - ServiceHeaderCircleSize
                Box(
                    modifier = Modifier
                        .offset(x = overflowX, y = ServiceHeaderRow1Top)
                        .graphicsLayer {
                            alpha = overflowFade
                            val s = lerpFloat(1f, 0.55f, 1f - overflowFade)
                            scaleX = s
                            scaleY = s
                            translationX = with(density) { (10.dp * t).toPx() }
                        },
                ) {
                    LioraCircleAction(
                        onClick = { if (overflowFade > 0.45f) menuExpanded = true },
                        liquidGlass = tokens.useGlassChrome,
                        backdrop = backdrop,
                        size = ServiceHeaderCircleSize,
                        nonGlassBackground = tokens.controlFill,
                        modifier = Modifier.then(
                            if (!tokens.useGlassChrome && tokens.controlBorder != Color.Transparent) {
                                Modifier.border(0.5.dp, tokens.controlBorder, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    ) {
                        SfMoreDotsIcon(color = tokens.primaryLabel)
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        menuContent { menuExpanded = false }
                    }
                }
            }

            // 3. Avatar de cuenta: se desliza al lugar de (⋮) cuando colapsa
            val avatarExpandedX = totalWidth - ServiceHeaderSidePadding - ServiceHeaderCircleSize - ServiceHeaderCircleGap - ServiceHeaderCircleSize
            val avatarCollapsedX = totalWidth - ServiceHeaderSidePadding - ServiceHeaderCircleSize
            val avatarX = lerp(avatarExpandedX, avatarCollapsedX, t)

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = with(density) { avatarX.toPx() }.roundToInt(),
                            y = with(density) { ServiceHeaderRow1Top.toPx() }.roundToInt(),
                        )
                    }
                    .size(ServiceHeaderCircleSize),
            ) {
                LioraCircleAction(
                    onClick = onAccountClick,
                    liquidGlass = tokens.useGlassChrome && avatarUri.isNullOrBlank(),
                    backdrop = backdrop,
                    size = ServiceHeaderCircleSize,
                    nonGlassBackground = tokens.controlFill,
                    modifier = Modifier.then(
                        if (tokens.artworkHairline != Color.Transparent) {
                            Modifier.border(0.5.dp, tokens.artworkHairline, CircleShape)
                        } else {
                            Modifier
                        },
                    ),
                ) {
                    if (!avatarUri.isNullOrBlank()) {
                        SmartArtwork(
                            source = avatarUri,
                            maxSizePx = 128,
                            iconSize = 18.dp,
                            modifier = Modifier
                                .size(ServiceHeaderCircleSize)
                                .clip(CircleShape),
                        )
                    } else {
                        SfAccountPersonIcon(color = tokens.primaryLabel.copy(alpha = 0.85f))
                    }
                }

                if (accountConnected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-1).dp, y = (-1).dp)
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(tokens.pageBackground)
                            .padding(1.5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF30D158)),
                    )
                }
            }

            // 4. Fila de marca: Logo + Título + Toggle [Grid | List]
            if (titleFade > 0.01f) {
                Row(
                    modifier = Modifier
                        .offset(y = ServiceHeaderRow2Top)
                        .fillMaxWidth()
                        .height(ServiceHeaderRow2Height)
                        .padding(horizontal = ServiceHeaderSidePadding)
                        .graphicsLayer {
                            alpha = titleFade
                            translationY = with(density) { (-20.dp * t).toPx() }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .graphicsLayer {
                                val s = lerpFloat(1f, 0.94f, t)
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            },
                    ) {
                        logo()
                        Text(
                            text = title,
                            color = tokens.primaryLabel,
                            fontSize = 27.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    ServiceViewModeToggle(
                        gridLayout = gridLayout,
                        enabled = titleFade > 0.45f,
                        onToggle = onGridLayoutChange,
                        tokens = tokens,
                    )
                }
            }

            // 5. Cápsula de búsqueda que muta de fila 3 -> fila 1
            val searchStart = lerp(
                ServiceHeaderSidePadding,
                ServiceHeaderSidePadding + ServiceHeaderCircleSize + 10.dp,
                t,
            )
            val searchEndInset = lerp(
                ServiceHeaderSidePadding + ServiceSearchExpandedHeight + 10.dp,
                ServiceHeaderSidePadding + ServiceHeaderCircleSize + 10.dp,
                t,
            )
            val searchWidth = (totalWidth - searchStart - searchEndInset).coerceAtLeast(120.dp)

            Row(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = with(density) { searchStart.toPx() }.roundToInt(),
                            y = with(density) { searchTop.toPx() }.roundToInt(),
                        )
                    }
                    .width(searchWidth)
                    .height(searchHeight)
                    .clip(CircleShape)
                    .background(tokens.searchPillFill, CircleShape)
                    .then(
                        if (tokens.searchPillBorder != Color.Transparent) {
                            Modifier.border(0.75.dp, tokens.searchPillBorder, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(start = 16.dp, end = if (query.isNotEmpty()) 8.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Busca entre tus playlists",
                            color = tokens.placeholderLabel,
                            fontSize = lerpFloat(15.5f, 14.5f, t).sp,
                            letterSpacing = (-0.15).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        cursorBrush = SolidColor(tokens.accent),
                        textStyle = TextStyle(
                            color = tokens.primaryLabel,
                            fontSize = lerpFloat(15.5f, 14.5f, t).sp,
                            letterSpacing = (-0.15).sp,
                        ),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (isLinkQuery) KeyboardType.Uri else KeyboardType.Text,
                            imeAction = if (isLinkQuery) ImeAction.Go else ImeAction.Search,
                        ),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                focusManager.clearFocus()
                                onSubmit()
                            },
                            onSearch = {
                                focusManager.clearFocus()
                                onSubmit()
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (query.isNotEmpty()) {
                    SfClearCircleButton(
                        circleColor = tokens.secondaryLabel.copy(alpha = 0.35f),
                        crossColor = tokens.searchPillFill.copy(alpha = 1f),
                        onClick = { onQueryChange("") },
                    )
                    if (isLinkQuery && t > 0.35f) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(tokens.accent)
                                .clickable {
                                    focusManager.clearFocus()
                                    onSubmit()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            SfArrowRightIcon(color = tokens.accentContent)
                        }
                    }
                }
            }

            // 6. Botón circular derecho (🔍 o → para enlaces)
            if (actionBtnFade > 0.01f) {
                val actionSize = ServiceSearchExpandedHeight
                val actionX = totalWidth - ServiceHeaderSidePadding - actionSize
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = with(density) { actionX.toPx() }.roundToInt(),
                                y = with(density) { searchTop.toPx() }.roundToInt(),
                            )
                        }
                        .graphicsLayer {
                            alpha = actionBtnFade
                            val s = lerpFloat(1f, 0.45f, 1f - actionBtnFade)
                            scaleX = s
                            scaleY = s
                        },
                ) {
                    LioraCircleAction(
                        onClick = {
                            if (actionBtnFade > 0.45f) {
                                if (query.isBlank() && !isLinkQuery) {
                                    val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                    if (pasted.startsWith("http", ignoreCase = true)) {
                                        onQueryChange(pasted)
                                    }
                                } else {
                                    focusManager.clearFocus()
                                    onSubmit()
                                }
                            }
                        },
                        liquidGlass = tokens.useGlassChrome && !isLinkQuery,
                        backdrop = backdrop,
                        size = actionSize,
                        nonGlassBackground = if (isLinkQuery) tokens.accent else tokens.controlFill,
                        modifier = Modifier.then(
                            if (isLinkQuery) {
                                Modifier
                            } else if (!tokens.useGlassChrome && tokens.controlBorder != Color.Transparent) {
                                Modifier.border(0.5.dp, tokens.controlBorder, CircleShape)
                            } else {
                                Modifier
                            },
                        ),
                    ) {
                        if (isLinkQuery) {
                            SfArrowRightIcon(color = tokens.accentContent)
                        } else {
                            SfSearchIcon(color = tokens.primaryLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceViewModeToggle(
    gridLayout: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    tokens: LibraryServiceTokens,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (gridLayout) 0.dp else 30.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 480f),
        label = "service-view-toggle",
    )

    Box(
        modifier = Modifier
            .width(66.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(tokens.controlFill)
            .then(
                if (tokens.controlBorder != Color.Transparent) {
                    Modifier.border(0.5.dp, tokens.controlBorder, CircleShape)
                } else {
                    Modifier
                },
            )
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(width = 30.dp, height = 26.dp)
                .clip(CircleShape)
                .background(tokens.activeToggleFill),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .clickable(enabled = enabled) { onToggle(true) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Rounded.GridView,
                    contentDescription = "Vista de cuadrícula",
                    tint = if (gridLayout) tokens.primaryLabel else tokens.secondaryLabel,
                    modifier = Modifier.size(16.dp),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .clip(CircleShape)
                    .clickable(enabled = enabled) { onToggle(false) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.AutoMirrored.Rounded.List,
                    contentDescription = "Vista de lista",
                    tint = if (!gridLayout) tokens.primaryLabel else tokens.secondaryLabel,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

@Composable
private fun LibraryServiceCanvas(
    tokens: LibraryServiceTokens,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.pageBackground),
    ) {
        if (tokens.heroAmbientTint != Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp)
                    .background(
                        Brush.verticalGradient(
                            0.00f to tokens.heroAmbientTint,
                            0.50f to tokens.heroAmbientTint.copy(alpha = tokens.heroAmbientTint.alpha * 0.25f),
                            1.00f to Color.Transparent,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun LibraryServiceLinkSuggestionRow(
    url: String,
    serviceName: String,
    logo: @Composable () -> Unit,
    tokens: LibraryServiceTokens,
    onOpen: () -> Unit,
) {
    val rowShape = RoundedCornerShape(tokens.cardRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(rowShape)
            .background(tokens.surfaceColor)
            .then(
                if (tokens.artworkHairline != Color.Transparent) {
                    Modifier.border(0.5.dp, tokens.artworkHairline, rowShape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        logo()
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Abrir enlace de $serviceName",
                color = tokens.primaryLabel,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = url.trim(),
                color = tokens.secondaryLabel,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(tokens.accent)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Text(
                text = "Abrir",
                color = tokens.accentContent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun LibraryServiceNoticeBanner(
    message: String,
    tokens: LibraryServiceTokens,
    isError: Boolean,
    onDismiss: () -> Unit,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null,
) {
    val bg = if (isError) tokens.errorSurface else tokens.surfaceColor
    val fg = if (isError) tokens.destructive else tokens.primaryLabel

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(tokens.cardRadius))
            .background(bg)
            .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = if (onRetry != null) 6.dp else 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isError) {
                SfErrorCircleIcon(color = fg)
            } else {
                SfInfoCircleIcon(color = fg)
            }
            Text(
                text = message,
                color = fg,
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f),
            )
            if (onRetry == null) {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = "OK",
                        color = if (isError) fg else tokens.accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        if (onRetry != null && retryLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onRetry) {
                    Text(retryLabel, color = fg, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) {
                    Text("OK", color = fg, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun LibraryServiceProgressBanner(
    text: String,
    tokens: LibraryServiceTokens,
    fraction: Float? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(tokens.cardRadius))
            .background(tokens.surfaceColor)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(17.dp),
                strokeWidth = 2.dp,
                color = tokens.accent,
            )
            Text(
                text = text,
                color = tokens.primaryLabel,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        if (fraction != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(tokens.controlFill),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(tokens.accent),
                )
            }
        }
    }
}

@Composable
private fun LibraryServicePlaylistRow(
    title: String,
    subtitle: String?,
    artworkUrl: String?,
    isSpotifyLiked: Boolean = false,
    isAppleFavorites: Boolean = false,
    tokens: LibraryServiceTokens,
    onClick: () -> Unit,
) {
    val coverShape = RoundedCornerShape(tokens.artworkRadius)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            isSpotifyLiked -> LikedSongsArtwork(
                modifier = Modifier.size(50.dp).clip(coverShape),
                compact = true,
                spotify = true,
            )
            isAppleFavorites -> AppleFavoritesArtwork(
                modifier = Modifier.size(50.dp),
                cornerRadius = tokens.artworkRadius,
                starSize = 24.dp,
                tokens = tokens,
            )
            else -> SmartArtwork(
                source = artworkUrl,
                maxSizePx = 256,
                iconSize = 22.dp,
                modifier = Modifier
                    .size(50.dp)
                    .clip(coverShape)
                    .then(
                        if (tokens.artworkHairline != Color.Transparent) {
                            Modifier.border(0.5.dp, tokens.artworkHairline, coverShape)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = tokens.primaryLabel,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.15).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = tokens.secondaryLabel,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LibraryServicePlaylistGridCard(
    title: String,
    subtitle: String?,
    artworkUrl: String?,
    isSpotifyLiked: Boolean = false,
    isAppleFavorites: Boolean = false,
    tokens: LibraryServiceTokens,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coverShape = RoundedCornerShape(tokens.gridArtworkRadius)
    Column(
        modifier = modifier
            .clip(coverShape)
            .clickable(onClick = onClick),
    ) {
        when {
            isSpotifyLiked -> LikedSongsArtwork(
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(coverShape),
                compact = false,
                spotify = true,
            )
            isAppleFavorites -> AppleFavoritesArtwork(
                modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                cornerRadius = tokens.gridArtworkRadius,
                starSize = 54.dp,
                tokens = tokens,
            )
            else -> SmartArtwork(
                source = artworkUrl,
                maxSizePx = 512,
                iconSize = 32.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(coverShape)
                    .then(
                        if (tokens.artworkHairline != Color.Transparent) {
                            Modifier.border(0.5.dp, tokens.artworkHairline, coverShape)
                        } else {
                            Modifier
                        },
                    ),
            )
        }
        Text(
            text = title,
            color = tokens.primaryLabel,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.15).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = tokens.secondaryLabel,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Portada de "Canciones Favoritas" estilo Apple Music. */
@Composable
private fun AppleFavoritesArtwork(
    modifier: Modifier = Modifier,
    cornerRadius: Dp,
    starSize: Dp,
    tokens: LibraryServiceTokens,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (tokens.isDark) Color(0xFF232326) else Color(0xFFECECEE))
            .then(
                if (tokens.artworkHairline != Color.Transparent) {
                    Modifier.border(0.5.dp, tokens.artworkHairline, shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(starSize)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outer = size.minDimension * 0.48f
            val inner = outer * 0.46f
            val path = Path().apply {
                for (i in 0 until 10) {
                    val radius = if (i % 2 == 0) outer else inner
                    val angle = (-PI / 2.0) + (i * PI / 5.0)
                    val x = cx + (radius * cos(angle)).toFloat()
                    val y = cy + (radius * sin(angle)).toFloat()
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(path = path, color = Color(0xFFFA243C))
        }
    }
}

// Micro-iconos en Canvas (sin dependencias extra de LioraIcons)

@Composable
private fun SfBackChevronIcon(color: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.62f, size.height * 0.18f)
            lineTo(size.width * 0.30f, size.height * 0.50f)
            lineTo(size.width * 0.62f, size.height * 0.82f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(
                width = size.width * 0.13f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
private fun SfMoreDotsIcon(color: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val r = size.minDimension * 0.105f
        val cx = size.width / 2f
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.22f))
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.50f))
        drawCircle(color = color, radius = r, center = Offset(cx, size.height * 0.78f))
    }
}

@Composable
private fun SfSearchIcon(color: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val stroke = size.width * 0.11f
        val r = size.width * 0.30f
        val center = Offset(size.width * 0.43f, size.height * 0.43f)
        drawCircle(
            color = color,
            radius = r,
            center = center,
            style = Stroke(width = stroke),
        )
        drawLine(
            color = color,
            start = Offset(center.x + r * 0.72f, center.y + r * 0.72f),
            end = Offset(size.width * 0.86f, size.height * 0.86f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun SfArrowRightIcon(color: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val stroke = size.width * 0.13f
        val midY = size.height * 0.50f
        drawLine(
            color = color,
            start = Offset(size.width * 0.18f, midY),
            end = Offset(size.width * 0.80f, midY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        val head = Path().apply {
            moveTo(size.width * 0.54f, size.height * 0.24f)
            lineTo(size.width * 0.82f, midY)
            lineTo(size.width * 0.54f, size.height * 0.76f)
        }
        drawPath(
            path = head,
            color = color,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

@Composable
private fun SfClearCircleButton(
    circleColor: Color,
    crossColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(18.dp)) {
            drawCircle(color = circleColor)
            val inset = size.width * 0.31f
            val stroke = size.width * 0.12f
            drawLine(
                color = crossColor,
                start = Offset(inset, inset),
                end = Offset(size.width - inset, size.height - inset),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = crossColor,
                start = Offset(size.width - inset, inset),
                end = Offset(inset, size.height - inset),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun SfAccountPersonIcon(color: Color) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val cx = size.width / 2f
        drawCircle(
            color = color,
            radius = size.width * 0.19f,
            center = Offset(cx, size.height * 0.31f),
        )
        val shoulders = Path().apply {
            arcTo(
                rect = Rect(
                    left = size.width * 0.14f,
                    top = size.height * 0.56f,
                    right = size.width * 0.86f,
                    bottom = size.height * 1.12f,
                ),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 180f,
                forceMoveTo = true,
            )
            close()
        }
        drawPath(path = shoulders, color = color)
    }
}

@Composable
private fun SfErrorCircleIcon(color: Color) {
    Canvas(modifier = Modifier.size(19.dp)) {
        val stroke = size.width * 0.095f
        val cx = size.width / 2f
        drawCircle(color = color, radius = size.minDimension * 0.42f, style = Stroke(width = stroke))
        drawLine(
            color = color,
            start = Offset(cx, size.height * 0.27f),
            end = Offset(cx, size.height * 0.56f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(color = color, radius = stroke * 0.62f, center = Offset(cx, size.height * 0.72f))
    }
}

@Composable
private fun SfInfoCircleIcon(color: Color) {
    Canvas(modifier = Modifier.size(19.dp)) {
        val stroke = size.width * 0.095f
        val cx = size.width / 2f
        drawCircle(color = color, radius = size.minDimension * 0.42f, style = Stroke(width = stroke))
        drawCircle(color = color, radius = stroke * 0.62f, center = Offset(cx, size.height * 0.29f))
        drawLine(
            color = color,
            start = Offset(cx, size.height * 0.46f),
            end = Offset(cx, size.height * 0.73f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun LibrarySpotifyScreen(
    state: SpotifyPlaylistsUiState,
    avatarUri: String?,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    themesEnabled: Boolean = false,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onConnect: () -> Unit,
    onLoad: (Boolean) -> Unit,
    onOpenPlaylist: (String, SpotifyPlaylistSummary?) -> Unit,
    onDismissMessage: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var gridLayout by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val mode = resolveLibraryServiceStyleMode(themesEnabled = themesEnabled, liquidGlass = liquidGlass)
    val tokens = rememberLibraryServiceTokens(
        mode = mode,
        appleAccentDark = Color(0xFF1DB954),
        appleAccentLight = Color(0xFF169C46),
    )

    val collapsePx = remember(density) { with(density) { ServiceCollapseDistance.toPx() } }
    val morphFraction by remember(listState, collapsePx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
        }
    }

    val trimmedQuery = query.trim()
    val isLinkQuery = trimmedQuery.contains("spotify.com/playlist/", ignoreCase = true)
    val filteredPlaylists = remember(state.playlists, trimmedQuery, isLinkQuery) {
        if (trimmedQuery.isEmpty() || isLinkQuery) {
            state.playlists
        } else {
            val needle = normalizeLibraryText(trimmedQuery)
            state.playlists.filter { playlist ->
                normalizeLibraryText(playlist.title).contains(needle) ||
                        normalizeLibraryText(playlist.owner).contains(needle)
            }
        }
    }

    val openLinkAction: () -> Unit = {
        if (isLinkQuery && !state.importing) {
            onOpenPlaylist(trimmedQuery, null)
            query = ""
        }
    }

    LaunchedEffect(Unit) { onLoad(false) }
    LaunchedEffect(trimmedQuery) {
        if (trimmedQuery.isNotEmpty() && listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(
                    liquidGlass = tokens.useGlassChrome,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    scrollableState = listState,
                ),
        ) {
            LibraryServiceCanvas(tokens = tokens)

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topInset + ServiceHeaderExpandedHeight,
                    bottom = bottomPadding + 32.dp,
                ),
            ) {
                if (isLinkQuery) {
                    item(key = "spotify-open-link-suggestion") {
                        LibraryServiceLinkSuggestionRow(
                            url = trimmedQuery,
                            serviceName = "Spotify",
                            logo = { SpotifyLogo(modifier = Modifier.size(30.dp)) },
                            tokens = tokens,
                            onOpen = openLinkAction,
                        )
                    }
                }

                if (state.importing) {
                    item(key = "spotify-importing") {
                        LibraryServiceProgressBanner(
                            text = "Importando playlist a Liora...",
                            tokens = tokens,
                        )
                    }
                }

                state.error?.let { errorMsg ->
                    item(key = "spotify-error") {
                        LibraryServiceNoticeBanner(
                            message = errorMsg,
                            tokens = tokens,
                            isError = true,
                            onDismiss = onDismissMessage,
                        )
                    }
                }

                if (state.loading && state.playlists.isEmpty()) {
                    item(key = "spotify-loading") {
                        LibraryServiceProgressBanner(
                            text = "Cargando tus playlists de Spotify...",
                            tokens = tokens,
                        )
                    }
                } else if (state.playlists.isEmpty()) {
                    item(key = "spotify-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Vincula tu cuenta de Spotify",
                                color = tokens.primaryLabel,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Inicia sesión para buscar entre tus playlists y Tus me gusta, o pega un enlace arriba para abrirla al instante.",
                                color = tokens.secondaryLabel,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onConnect,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.accentContent,
                                ),
                            ) {
                                Text("Iniciar sesión", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else if (filteredPlaylists.isEmpty()) {
                    item(key = "spotify-no-results") {
                        Text(
                            text = "No se encontraron playlists para \"$trimmedQuery\".",
                            color = tokens.secondaryLabel,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 36.dp),
                        )
                    }
                } else if (gridLayout) {
                    val rows = filteredPlaylists.chunked(2)
                    items(
                        items = rows,
                        key = { row -> "spotify-grid-${row.first().id}" },
                        contentType = { "spotify_playlist_grid_row" },
                    ) { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            row.forEach { playlist ->
                                val isLiked = playlist.id == "liked" ||
                                        playlist.title.equals("Liked Songs", ignoreCase = true)
                                val onPlaylistClick = remember(playlist.id, playlist) {
                                    { onOpenPlaylist(playlist.id, playlist) }
                                }
                                LibraryServicePlaylistGridCard(
                                    title = playlist.title,
                                    subtitle = if (isLiked) null else playlist.owner.ifBlank { "Spotify" },
                                    artworkUrl = playlist.artworkUrl,
                                    isSpotifyLiked = isLiked,
                                    tokens = tokens,
                                    onClick = onPlaylistClick,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                } else {
                    items(
                        items = filteredPlaylists,
                        key = { it.id },
                        contentType = { "spotify_playlist_row" },
                    ) { playlist ->
                        val isLiked = playlist.id == "liked" ||
                                playlist.title.equals("Liked Songs", ignoreCase = true)
                        val onPlaylistClick = remember(playlist.id, playlist) {
                            { onOpenPlaylist(playlist.id, playlist) }
                        }
                        LibraryServicePlaylistRow(
                            title = playlist.title,
                            subtitle = if (isLiked) null else playlist.owner.ifBlank { "Spotify" },
                            artworkUrl = playlist.artworkUrl,
                            isSpotifyLiked = isLiked,
                            tokens = tokens,
                            onClick = onPlaylistClick,
                        )
                    }
                }
            }
        }

        LibraryServiceMorphHeader(
            title = "Spotify",
            logo = { SpotifyLogo(modifier = Modifier.size(34.dp)) },
            query = query,
            onQueryChange = { query = it },
            isLinkQuery = isLinkQuery,
            gridLayout = gridLayout,
            onGridLayoutChange = { gridLayout = it },
            onSubmit = openLinkAction,
            avatarUri = avatarUri,
            accountConnected = state.playlists.isNotEmpty(),
            onAccountClick = onConnect,
            onBack = onBack,
            morphFraction = morphFraction,
            tokens = tokens,
            backdrop = backdrop,
            hazeState = hazeState,
            menuContent = { dismiss ->
                DropdownMenuItem(
                    text = { Text("Actualizar playlists") },
                    onClick = {
                        dismiss()
                        onLoad(true)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Pegar enlace") },
                    onClick = {
                        dismiss()
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) query = pasted
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (state.playlists.isEmpty()) "Conectar cuenta" else "Cambiar cuenta") },
                    onClick = {
                        dismiss()
                        onConnect()
                    },
                )
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun LibraryAppleMusicScreen(
    state: AppleMusicPlaylistsUiState,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    themesEnabled: Boolean = false,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onLoad: (Boolean) -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenPlaylist: (String, AppleMusicPlaylistSummary) -> Unit,
    onDismissMessage: () -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onDismissConnectError: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var gridLayout by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val clipboard = LocalClipboardManager.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    val mode = resolveLibraryServiceStyleMode(themesEnabled = themesEnabled, liquidGlass = liquidGlass)
    val tokens = rememberLibraryServiceTokens(
        mode = mode,
        appleAccentDark = Color(0xFFFA243C),
        appleAccentLight = Color(0xFFFA243C),
    )

    val collapsePx = remember(density) { with(density) { ServiceCollapseDistance.toPx() } }
    val morphFraction by remember(listState, collapsePx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / collapsePx).coerceIn(0f, 1f)
        }
    }

    val trimmedQuery = query.trim()
    val isLinkQuery = AppleMusicPlaylistRepository.isPlaylistLink(trimmedQuery)
    val filteredPlaylists = remember(state.playlists, trimmedQuery, isLinkQuery) {
        if (trimmedQuery.isEmpty() || isLinkQuery) {
            state.playlists
        } else {
            val needle = normalizeLibraryText(trimmedQuery)
            state.playlists.filter { playlist ->
                normalizeLibraryText(playlist.title).contains(needle) ||
                    normalizeLibraryText(playlist.owner).contains(needle)
            }
        }
    }

    val openLinkAction: () -> Unit = {
        if (isLinkQuery && !state.importing) {
            onOpenLink(trimmedQuery)
            query = ""
        }
    }

    LaunchedEffect(state.connected) {
        if (state.connected) onLoad(false)
    }
    LaunchedEffect(trimmedQuery) {
        if (trimmedQuery.isNotEmpty() && listState.firstVisibleItemIndex > 0) {
            listState.scrollToItem(0)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(
                    liquidGlass = tokens.useGlassChrome,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    scrollableState = listState,
                ),
        ) {
            LibraryServiceCanvas(tokens = tokens)

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = topInset + ServiceHeaderExpandedHeight,
                    bottom = bottomPadding + 32.dp,
                ),
            ) {
                if (isLinkQuery) {
                    item(key = "apple-open-link-suggestion") {
                        LibraryServiceLinkSuggestionRow(
                            url = trimmedQuery,
                            serviceName = "Apple Music",
                            logo = { AppleMusicLogo(modifier = Modifier.size(30.dp)) },
                            tokens = tokens,
                            onOpen = openLinkAction,
                        )
                    }
                }

                if (state.connecting) {
                    item(key = "apple-connecting") {
                        LibraryServiceProgressBanner(
                            text = "Comprobando tu cuenta de Apple Music...",
                            tokens = tokens,
                        )
                    }
                }

                if (state.importing) {
                    item(key = "apple-importing") {
                        val fraction = if (state.total > 0) {
                            state.imported.toFloat() / state.total.toFloat()
                        } else {
                            null
                        }
                        LibraryServiceProgressBanner(
                            text = if (state.total > 0) {
                                "Importando a Liora (${state.imported}/${state.total})..."
                            } else {
                                "Importando playlist a Liora..."
                            },
                            tokens = tokens,
                            fraction = fraction,
                        )
                    }
                }

                state.connectError?.let { message ->
                    item(key = "apple-connect-error") {
                        LibraryServiceNoticeBanner(
                            message = message,
                            tokens = tokens,
                            isError = true,
                            onDismiss = onDismissConnectError,
                            retryLabel = "Reintentar",
                            onRetry = onConnect,
                        )
                    }
                }

                state.error?.let { message ->
                    item(key = "apple-load-error") {
                        LibraryServiceNoticeBanner(
                            message = message,
                            tokens = tokens,
                            isError = true,
                            onDismiss = { onLoad(true) },
                            retryLabel = "Reintentar",
                            onRetry = { onLoad(true) },
                        )
                    }
                }

                state.importMessage?.let { message ->
                    item(key = "apple-import-message") {
                        LibraryServiceNoticeBanner(
                            message = message,
                            tokens = tokens,
                            isError = false,
                            onDismiss = onDismissMessage,
                        )
                    }
                }

                when {
                    !state.connected -> item(key = "apple-disconnected") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AppleMusicLogo(modifier = Modifier.size(44.dp))
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Vincula tu cuenta de Apple Music",
                                color = tokens.primaryLabel,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Inicia sesión para ver tus playlists privadas y Canciones favoritas, o pega un enlace público de music.apple.com arriba.",
                                color = tokens.secondaryLabel,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onConnect,
                                enabled = !state.connecting,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.accentContent,
                                ),
                            ) {
                                Text("Iniciar sesión", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    state.loading && state.playlists.isEmpty() -> item(key = "apple-loading") {
                        LibraryServiceProgressBanner(
                            text = "Cargando tus playlists de Apple Music...",
                            tokens = tokens,
                        )
                    }

                    state.error != null -> Unit

                    state.playlists.isEmpty() -> item(key = "apple-empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "No encontramos playlists en tu cuenta",
                                color = tokens.primaryLabel,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Si acabas de crear una lista, actualiza la vista. También puedes pegar cualquier enlace público arriba.",
                                color = tokens.secondaryLabel,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onLoad(true) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.accentContent,
                                    ),
                                ) {
                                    Text("Actualizar", fontWeight = FontWeight.SemiBold)
                                }
                                TextButton(onClick = onDisconnect) {
                                    Text("Cerrar sesión", color = tokens.destructive, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    filteredPlaylists.isEmpty() -> item(key = "apple-no-results") {
                        Text(
                            text = "No se encontraron playlists para \"$trimmedQuery\".",
                            color = tokens.secondaryLabel,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 36.dp),
                        )
                    }

                    gridLayout -> {
                        val rows = filteredPlaylists.chunked(2)
                        items(
                            items = rows,
                            key = { row -> "apple-grid-${row.first().id}" },
                            contentType = { "apple_playlist_grid_row" },
                        ) { row ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                row.forEach { playlist ->
                                    val isFavorites = AppleMusicPlaylistRepository.isFavoriteSongsTitle(playlist.title) && !playlist.canEdit
                                    val subtitle = when {
                                        playlist.trackCount > 0 -> categoryCountLabel(playlist.trackCount, "canción", "canciones")
                                        isFavorites -> null
                                        else -> playlist.owner.ifBlank { "Apple Music" }
                                    }
                                    val onClick = remember(playlist.id, playlist) {
                                        { onOpenPlaylist(playlist.id, playlist) }
                                    }
                                    LibraryServicePlaylistGridCard(
                                        title = playlist.title,
                                        subtitle = subtitle,
                                        artworkUrl = playlist.artworkUrl,
                                        isAppleFavorites = isFavorites,
                                        tokens = tokens,
                                        onClick = onClick,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    else -> {
                        items(
                            items = filteredPlaylists,
                            key = { it.id },
                            contentType = { "apple_playlist_row" },
                        ) { playlist ->
                            val isFavorites = AppleMusicPlaylistRepository.isFavoriteSongsTitle(playlist.title) && !playlist.canEdit
                            val subtitle = when {
                                playlist.trackCount > 0 -> categoryCountLabel(playlist.trackCount, "canción", "canciones")
                                isFavorites -> null
                                else -> playlist.owner.ifBlank { "Apple Music" }
                            }
                            val onClick = remember(playlist.id, playlist) {
                                { onOpenPlaylist(playlist.id, playlist) }
                            }
                            LibraryServicePlaylistRow(
                                title = playlist.title,
                                subtitle = subtitle,
                                artworkUrl = playlist.artworkUrl,
                                isAppleFavorites = isFavorites,
                                tokens = tokens,
                                onClick = onClick,
                            )
                        }
                    }
                }
            }
        }

        LibraryServiceMorphHeader(
            title = "Apple Music",
            logo = { AppleMusicLogo(modifier = Modifier.size(34.dp)) },
            query = query,
            onQueryChange = { query = it },
            isLinkQuery = isLinkQuery,
            gridLayout = gridLayout,
            onGridLayoutChange = { gridLayout = it },
            onSubmit = openLinkAction,
            avatarUri = null,
            accountConnected = state.connected,
            onAccountClick = { if (!state.connected) onConnect() },
            onBack = onBack,
            morphFraction = morphFraction,
            tokens = tokens,
            backdrop = backdrop,
            hazeState = hazeState,
            menuContent = { dismiss ->
                if (state.connected) {
                    DropdownMenuItem(
                        text = { Text("Actualizar playlists") },
                        onClick = {
                            dismiss()
                            onLoad(true)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Pegar enlace") },
                    onClick = {
                        dismiss()
                        val pasted = clipboard.getText()?.text?.trim().orEmpty()
                        if (pasted.isNotEmpty()) query = pasted
                    },
                )
                if (state.connected) {
                    DropdownMenuItem(
                        text = { Text("Cerrar sesión") },
                        onClick = {
                            dismiss()
                            onDisconnect()
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("Conectar cuenta") },
                        onClick = {
                            dismiss()
                            onConnect()
                        },
                    )
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}