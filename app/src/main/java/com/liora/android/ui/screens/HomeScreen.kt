package com.liora.android.ui.screens

import com.liora.android.ui.components.LioraMenuHeader
import com.liora.android.ui.components.LioraMenuHost
import com.liora.android.ui.components.LioraMenuItem
import com.liora.android.ui.components.LioraMenuQuickAction
import com.liora.android.ui.components.LioraMenuRole
import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.data.model.Song
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.HomeArtworkTracker
import com.liora.android.ui.components.HomeFeedMoreSkeleton
import com.liora.android.ui.components.HomeSkeleton
import com.liora.android.ui.components.LioraGlassMenu
import com.liora.android.ui.components.LioraGlassMenuItem
import com.liora.android.ui.components.LioraGlassPill
import com.liora.android.ui.launch.LocalLaunchIntro
import com.liora.android.ui.launch.ReportLaunchHomeComposed
import com.liora.android.ui.launch.feedReveal
import com.liora.android.ui.launch.launchMarkTarget
import com.liora.android.ui.launch.launchSkeletonFade
import com.liora.android.ui.components.LocalHomeArtworkTracker
import com.liora.android.ui.components.LocalLioraGlassMode
import com.liora.android.ui.components.LocalShimmerMotionEnabled
import com.liora.android.ui.components.ProviderArtwork
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.SongArtworkBox
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.components.lioraMenuAnchor
import com.liora.android.ui.icons.LioraMenuIcons
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.ui.viewmodel.ProviderBrowsePage
import com.liora.android.ui.viewmodel.ProviderOrigin
import com.liora.android.ui.viewmodel.UiState
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import com.liora.android.ui.components.LioraIcons

private val HomePureBlack = Color(0xFF000000)

private data class HomeColors(
    val background: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val hairlineBorder: Color,
    val divider: Color,
    val avatarBackground: Color,
    val avatarBorder: Color,
    val chevronTint: Color,
)

@Composable
private fun rememberHomeColors(): HomeColors {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    return remember(isDark, scheme) {
        if (isDark) {
            HomeColors(
                background = HomePureBlack,
                primaryText = Color.White,
                secondaryText = Color.White.copy(alpha = 0.56f),
                hairlineBorder = Color.White.copy(alpha = 0.11f),
                divider = Color.White.copy(alpha = 0.08f),
                avatarBackground = Color(0xFF1A1A1D),
                avatarBorder = Color.White.copy(alpha = 0.28f),
                chevronTint = Color.White.copy(alpha = 0.42f),
            )
        } else {
            HomeColors(
                background = scheme.background,
                primaryText = scheme.onBackground,
                secondaryText = scheme.onSurfaceVariant,
                hairlineBorder = Color.Black.copy(alpha = 0.09f),
                divider = Color.Black.copy(alpha = 0.08f),
                avatarBackground = scheme.surfaceVariant,
                avatarBorder = scheme.outline.copy(alpha = 0.32f),
                chevronTint = scheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
        }
    }
}

private val HeroBlurHeight = 136.dp
private val HeroBlurMax = 24.dp
private const val HeroHeadFadeEnd = 0.45f
private const val HeroFadeStops = 8
private val HeroBottomMask = Brush.verticalGradient(
    colorStops = Array(HeroFadeStops + 1) { index ->
        val t = index / HeroFadeStops.toFloat()
        val position = HeroHeadFadeEnd * t
        position to Color.Black.copy(alpha = EaseInOut.transform(t))
    },
)

private data class AlbumGroup(
    val album: String,
    val songs: List<Song>,
)

private fun emptyAlbumGroups(): List<AlbumGroup> = emptyList()

/**
 * La pantalla de inicio.
 */
@Composable
fun HomeScreen(
    viewModel: MusicViewModel,
    hasPermission: Boolean,
    onRequestPermissions: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
    onOpenSearch: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    pixelStyle: Boolean = false,
) {
    val view = androidx.compose.ui.platform.LocalView.current
    val colors = rememberHomeColors()
    ReportLaunchHomeComposed()

    androidx.compose.runtime.DisposableEffect(view) {
        val metricsStateHolder =
            androidx.metrics.performance.PerformanceMetricsState.getHolderForHierarchy(view)
        metricsStateHolder.state?.putState("CurrentScreen", "HomeScreen")
        onDispose {
            metricsStateHolder.state?.removeState("CurrentScreen")
        }
    }

    val uiState by viewModel.uiState.collectAsState()
    val currentSong by viewModel.currentSong.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val playbackHistory by viewModel.playbackHistory.collectAsState()
    val avatarUri by viewModel.accountAvatarUri.collectAsState()
    val providerShelves by viewModel.homeShelves.collectAsState()
    val providerHomeLoading by viewModel.homeLoading.collectAsState()
    val providerHomeLoadingMore by viewModel.homeLoadingMore.collectAsState()
    val providerCollection by viewModel.providerCollection.collectAsState()
    val homeBrowse by viewModel.homeBrowse.collectAsState()
    val openArtistPage by viewModel.openArtistPage.collectAsState()
    val artistDiscography by viewModel.artistDiscography.collectAsState()
    val downloadProgress by viewModel.downloadProgress.collectAsState()
    val downloadedKeys by viewModel.downloadedKeys.collectAsState()

    androidx.activity.compose.BackHandler(
        enabled = providerCollection?.origin == ProviderOrigin.HOME ||
            homeBrowse != null ||
            openArtistPage != null,
    ) {
        when {
            providerCollection?.origin == ProviderOrigin.HOME -> viewModel.closeProviderCollection()
            artistDiscography -> viewModel.setArtistDiscography(false)
            openArtistPage != null -> viewModel.closeArtistPage()
            else -> viewModel.closeHomeBrowse()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        val openCollection = providerCollection?.takeIf { it.origin == ProviderOrigin.HOME }
        if (openCollection != null) {
            ProviderCollectionRoute(
                page = openCollection,
                viewModel = viewModel,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                collapseConnection = collapseConnection,
            )
            return
        }

        val browsePage = homeBrowse
        if (browsePage != null) {
            ProviderBrowseScreen(
                page = browsePage,
                colors = colors,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = { viewModel.closeHomeBrowse() },
                onOpenItem = viewModel::openHomeItem,
            )
            return
        }

        val selectedArtist = openArtistPage
        if (selectedArtist != null) {
            if (artistDiscography) {
                ArtistDiscographyScreen(
                    data = selectedArtist,
                    bottomPadding = bottomPadding,
                    collapseConnection = collapseConnection,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    onBack = { viewModel.setArtistDiscography(false) },
                    onOpenCollection = {
                        viewModel.openProviderCollection(it, ProviderOrigin.HOME)
                    },
                )
            } else {
                ArtistProfileScreen(
                    data = selectedArtist,
                    bottomPadding = bottomPadding,
                    collapseConnection = collapseConnection,
                    downloading = downloadProgress,
                    downloaded = downloadedKeys,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    onBack = { viewModel.closeArtistPage() },
                    onOpenDiscography = { viewModel.setArtistDiscography(true) },
                    onOpenCollection = {
                        viewModel.openProviderCollection(it, ProviderOrigin.HOME)
                    },
                    onPlay = { viewModel.playProviderTrack(it) },
                    onDownload = { viewModel.downloadProviderTrack(it) },
                    onAddToQueue = viewModel::addProviderTrackToQueue,
                    onPlayNext = viewModel::playProviderTrackNext,
                )
            }
            return
        }

        when (val state = uiState) {
                is UiState.Loading -> Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                        .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),
                ) {
                    HomeSkeleton(
                        includeTopBar = true,
                        includeGreeting = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                is UiState.Error -> EmptyState(
                    title = "No se pudo leer tu música",
                    message = state.message,
                    modifier = Modifier.align(Alignment.Center),
                )

                is UiState.Success -> if (pixelStyle) {
                    // El inicio Pixel también alimenta el Haze de la barra
                    // inferior y del mini reproductor. Sin este `glassSource`
                    // esas superficies no tienen nada que desenfocar y se ven
                    // como un color plano.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.background)
                            .glassSource(
                                liquidGlass = liquidGlass,
                                backdrop = backdrop,
                                hazeState = hazeState,
                            ),
                    ) {
                        PixelHomeContent(
                            songs = state.songs,
                            currentSong = currentSong,
                            playbackHistory = playbackHistory,
                            avatarUri = avatarUri,
                            providerShelves = providerShelves,
                            bottomPadding = bottomPadding,
                            collapseConnection = collapseConnection,
                            onOpenSearch = onOpenSearch,
                            onOpenDownloads = onOpenDownloads,
                            onOpenAccount = viewModel::startYoutubeSignIn,
                            onPlay = viewModel::playSong,
                            onPlayHistoryEntry = viewModel::playHistoryEntry,
                            onOpenProviderItem = viewModel::openHomeItem,
                        )
                    }
                } else {
                    HomeContent(
                        viewModel = viewModel,
                        colors = colors,
                        songs = state.songs,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        playbackHistory = playbackHistory,
                        avatarUri = avatarUri,
                        onOpenAccount = viewModel::startYoutubeSignIn,
                        backdropFrozen = false,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        onOpenDownloads = onOpenDownloads,
                        onPlay = viewModel::playSong,
                        providerShelves = providerShelves,
                        providerLoading = providerHomeLoading,
                        providerLoadingMore = providerHomeLoadingMore,
                        onOpenProviderItem = viewModel::openHomeItem,
                        onLoadMoreProvider = viewModel::loadMoreProviderHome,
                        collapseConnection = collapseConnection,
                        bottomPadding = bottomPadding,
                    )
                }
            }
        }
    }

@Composable
private fun ProviderCollectionRoute(
    page: com.liora.android.ui.viewmodel.ProviderCollectionPage,
    viewModel: MusicViewModel,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    collapseConnection: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
) {
    val downloading by viewModel.downloadProgress.collectAsState()
    val downloaded by viewModel.downloadedKeys.collectAsState()
    val playFromCollection: (ProviderTrack) -> Unit = remember(page.tracks, viewModel) {
        { track ->
            val tracks = page.tracks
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
    }

    ProviderCollectionScreen(
        page = page,
        bottomPadding = bottomPadding,
        collapseConnection = collapseConnection,
        downloading = downloading,
        downloaded = downloaded,
        liquidGlass = liquidGlass,
        backdrop = backdrop,
        hazeState = hazeState,
        onBack = { viewModel.closeProviderCollection() },
        onRetry = { viewModel.openProviderCollection(page.collection, page.origin) },
        onPlay = playFromCollection,
        onDownload = { viewModel.downloadProviderTrack(it) },
        onDownloadCollection = { viewModel.downloadProviderCollection(page) },
        onAddToQueue = viewModel::addProviderTrackToQueue,
        onSwipeToLike = viewModel::likeProviderTrack,
        onDeleteCollection = { viewModel.deleteProviderCollection(page.collection) },
        onPlayNext = viewModel::playProviderTrackNext,
    )
}

@Composable
private fun HomeContent(
    viewModel: MusicViewModel,
    colors: HomeColors,
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    playbackHistory: List<PlaybackHistoryEntry>,
    avatarUri: String?,
    onOpenAccount: () -> Unit,
    backdropFrozen: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onOpenDownloads: () -> Unit,
    onPlay: (Song) -> Unit,
    providerShelves: List<ProviderHomeShelf>,
    providerLoading: Boolean,
    providerLoadingMore: Boolean,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
    onLoadMoreProvider: () -> Unit,
    collapseConnection: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
    bottomPadding: Dp,
) {
    val artworkTracker = remember { HomeArtworkTracker() }
    val listState = rememberLazyListState()
    // Mientras la intro de arranque está en el aire, Inicio se queda en su
    // esqueleto (ligero) y el contenido pesado se compone después de aterrizar.
    val launchIntro = LocalLaunchIntro.current
    val launchHold = launchIntro != null && launchIntro.plays && !launchIntro.done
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
    var dataReady by remember { mutableStateOf(false) }
    var revealed by remember { mutableStateOf(false) }

    LaunchedEffect(providerLoading, providerShelves.size) {
        if (providerLoading) {
            dataReady = false
        } else {
            withFrameNanos { }
            withFrameNanos { }
            dataReady = true
        }
    }

    LaunchedEffect(dataReady, artworkTracker.settled, artworkTracker.hasStarted) {
        if (dataReady && artworkTracker.settled) revealed = true
    }

    LaunchedEffect(revealed, launchIntro) {
        if (revealed && launchIntro != null) launchIntro.markHomeReady()
    }

    val showFeed = !launchHold && revealed
    LaunchedEffect(showFeed, launchIntro) {
        val intro = launchIntro
        if (showFeed && intro != null && intro.plays) intro.playFeedReveal()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .glassSource(
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    scrollableState = listState,
                ),
        ) {
            CompositionLocalProvider(LocalHomeArtworkTracker provides artworkTracker) {
                HomeFeed(
                    viewModel = viewModel,
                    colors = colors,
                    listState = listState,
                    songs = songs,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    playbackHistory = playbackHistory,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    liquidGlass = liquidGlass,
                    onPlay = onPlay,
                    onPlayHistoryEntry = viewModel::playHistoryEntry,
                    providerShelves = providerShelves,
                    providerLoadingMore = providerLoadingMore,
                    onOpenProviderItem = onOpenProviderItem,
                    onLoadMoreProvider = onLoadMoreProvider,
                    collapseConnection = collapseConnection,
                    bottomPadding = bottomPadding,
                    // En modo cristal el brillo de carga obliga a regrabar el
                    // fondo entero y a recomponer cada superficie Prismal en
                    // cada fotograma; se queda quieto.
                    allowShimmerMotion = revealed && !backdropFrozen && !liquidGlass,
                )
            }

            if (launchHold || !revealed ||
                (launchIntro != null && launchIntro.plays && !launchIntro.skeletonGone)
            ) {
                HomeSkeleton(
                    includeTopBar = true,
                    includeGreeting = false,
                    recentTitle = if (playbackHistory.isNotEmpty()) "Recientes" else "Para ti",
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        }
                        .launchSkeletonFade(),
                )
            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = colors.background,
            alpha = topFadeAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        HomeFloatingAvatarAction(
            viewModel = viewModel,
            colors = colors,
            avatarUri = avatarUri,
            onOpenAccount = onOpenAccount,
            onOpenDownloads = onOpenDownloads,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 11.dp, end = 20.dp),
        )
    }
}

private fun PlaybackHistoryEntry.canonicalTrackKey(): String {
    val normTitle = title.trim().lowercase()
    val normArtist = artist.trim().lowercase()
    if (normTitle.isNotEmpty() && normArtist.isNotEmpty()) {
        return "track:$normTitle|$normArtist"
    }
    providerTrack?.let { return "provider:${it.providerId}:${it.id}" }
    localSongId?.let { return "local:$it" }
    return "entry:$key"
}

private fun PlaybackHistoryEntry.isVideoEntry(localSong: Song?): Boolean {
    if (localSong != null) return false
    val art = artworkUrl?.toString()?.lowercase().orEmpty()
    if ("ytimg.com" in art || "youtube.com/vi/" in art) return true
    val lowerTitle = title.lowercase()
    return "(official video)" in lowerTitle ||
            "(video oficial)" in lowerTitle ||
            "(vídeo oficial)" in lowerTitle ||
            "(music video)" in lowerTitle ||
            "[official video]" in lowerTitle
}

@Composable
private fun RevealItem(order: Int, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .feedReveal(order),
    ) {
        content()
    }
}

@Composable
private fun HomeFeed(
    viewModel: MusicViewModel,
    colors: HomeColors,
    listState: LazyListState,
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    playbackHistory: List<PlaybackHistoryEntry>,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    onPlay: (Song) -> Unit,
    onPlayHistoryEntry: (PlaybackHistoryEntry) -> Unit,
    providerShelves: List<ProviderHomeShelf>,
    providerLoadingMore: Boolean,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
    onLoadMoreProvider: () -> Unit,
    collapseConnection: androidx.compose.ui.input.nestedscroll.NestedScrollConnection,
    bottomPadding: Dp,
    allowShimmerMotion: Boolean,
) {
    val recent = remember(songs) { songs.take(20) }
    val songsById = remember(songs) { songs.associateBy { it.id } }
    val albums by produceState(
        initialValue = emptyAlbumGroups(),
        key1 = songs,
    ) {
        value = withContext(Dispatchers.Default) {
            songs.groupBy { it.album }
                .entries
                .take(14)
                .map { AlbumGroup(it.key, it.value) }
        }
    }

    val recordedRecents = remember(playbackHistory, songsById) {
        playbackHistory.asSequence()
            .filter { entry ->
                entry.providerTrack != null || entry.localSongId?.let(songsById::containsKey) == true
            }
            .distinctBy { it.canonicalTrackKey() }
            .take(16)
            .map { entry -> HomeCarouselEntry.History(entry, entry.localSongId?.let(songsById::get)) }
            .toList()
    }

    val videoShelves = remember(providerShelves) {
        providerShelves.filter { it.isVideoShelf() }
    }
    val catalogShelves = remember(providerShelves) {
        providerShelves.filterNot { it.isVideoShelf() }
    }
    val recommendationItems = catalogShelves.firstOrNull()?.items.orEmpty()

    val localRecos = remember(recent) { recent.take(8) }
    val libraryPreview = remember(recent) { recent.take(16) }
    val extraCatalogShelves = remember(catalogShelves) { catalogShelves.drop(1) }

    val loadMore by rememberUpdatedState(onLoadMoreProvider)
    LaunchedEffect(listState, providerLoadingMore, providerShelves.size) {
        snapshotFlow {
            val layout = listState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: -1) to layout.totalItemsCount
        }.collect { (lastVisible, total) ->
            if (!providerLoadingMore && total > 0 && lastVisible >= total - 3) {
                loadMore()
            }
        }
    }

    CompositionLocalProvider(
        LocalShimmerMotionEnabled provides (allowShimmerMotion && !listState.isScrollInProgress),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .clipToBounds()
                    .nestedScroll(collapseConnection),
                contentPadding = PaddingValues(bottom = bottomPadding + 28.dp),
            ) {
                var revealOrder = 0
                item("cabecera", contentType = "greeting_header") {
                    HomeGreetingHeader(colors = colors)
                }

                if (songs.isEmpty() && providerShelves.isEmpty()) {
                    val emptyOrder = revealOrder++
                    item("vacio", contentType = "empty_state") {
                        RevealItem(order = emptyOrder) {
                            EmptyState(
                                title = "Todavía no hay canciones",
                                message = "Copia música a tu teléfono y vuelve a abrir Liora.",
                                modifier = Modifier.padding(top = 24.dp),
                            )
                        }
                    }
                    return@LazyColumn
                }

                if (recommendationItems.isNotEmpty()) {
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item("recomendaciones-cabecera", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = "Recomendaciones para ti",
                                colors = colors,
                                topPadding = 12.dp,
                            )
                        }
                    }
                    item("recomendaciones", contentType = "hero_carousel") {
                        RevealItem(order = rowOrder) {
                            RecommendationRow(
                                items = recommendationItems,
                                colors = colors,
                                onOpenProviderItem = onOpenProviderItem,
                            )
                        }
                    }
                } else if (recent.isNotEmpty()) {
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item("recomendaciones-cabecera", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = "Recomendaciones para ti",
                                colors = colors,
                                topPadding = 12.dp,
                            )
                        }
                    }
                    item("recomendaciones", contentType = "hero_carousel") {
                        RevealItem(order = rowOrder) {
                            LocalRecommendationRow(
                                songs = localRecos,
                                colors = colors,
                                onPlay = onPlay,
                            )
                        }
                    }
                }

                if (recordedRecents.isNotEmpty()) {
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item("recientes-cabecera", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = "Reproducido recientemente",
                                colors = colors,
                            )
                        }
                    }
                    item("recientes", contentType = "paged_columns") {
                        RevealItem(order = rowOrder) {
                            HistoryPagedColumns(
                                entries = recordedRecents,
                                colors = colors,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                backdrop = backdrop,
                                hazeState = hazeState,
                                liquidGlass = liquidGlass,
                                viewModel = viewModel,
                                onPlayHistoryEntry = onPlayHistoryEntry,
                            )
                        }
                    }
                } else if (recent.isNotEmpty() && recommendationItems.isNotEmpty()) {
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item("biblioteca-cabecera", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = "De tu biblioteca",
                                colors = colors,
                            )
                        }
                    }
                    item("biblioteca", contentType = "paged_columns") {
                        RevealItem(order = rowOrder) {
                            LibraryPagedColumns(
                                songs = libraryPreview,
                                colors = colors,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                backdrop = backdrop,
                                hazeState = hazeState,
                                liquidGlass = liquidGlass,
                                viewModel = viewModel,
                                onPlay = onPlay,
                            )
                        }
                    }
                }

                if (albums.isNotEmpty()) {
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item("albumes-cabecera", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = "Álbumes y sencillos",
                                colors = colors,
                            )
                        }
                    }
                    item("albumes", contentType = "square_cards_row") {
                        RevealItem(order = rowOrder) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = albums,
                                    key = { "album-${it.album}" },
                                    contentType = { "album_square_card" },
                                ) { group ->
                                    val firstSong = group.songs.first()
                                    val kindLabel = if (group.songs.size == 1) "Sencillo" else "Álbum"
                                    val onAlbumClick = remember(firstSong.id) { { onPlay(firstSong) } }
                                    SongSquareCard(
                                        song = firstSong,
                                        colors = colors,
                                        title = group.album,
                                        subtitle = "$kindLabel • ${firstSong.artist}",
                                        onClick = onAlbumClick,
                                    )
                                }
                            }
                        }
                    }
                }

                videoShelves.forEach { shelf ->
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item(key = "videos-cabecera-${shelf.title}", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = shelf.title.ifBlank { "Videos musicales" },
                                colors = colors,
                                subtitle = shelf.subtitle,
                            )
                        }
                    }
                    item(key = "videos-${shelf.title}", contentType = "video_cards_row") {
                        RevealItem(order = rowOrder) {
                            VideoShelfRow(
                                items = shelf.items,
                                colors = colors,
                                onOpenProviderItem = onOpenProviderItem,
                            )
                        }
                    }
                }

                extraCatalogShelves.forEach { shelf ->
                    val headerOrder = revealOrder++
                    val rowOrder = revealOrder++
                    item(key = "yt-title-${shelf.title}", contentType = "section_title") {
                        RevealItem(order = headerOrder) {
                            SectionTitle(
                                title = shelf.title,
                                colors = colors,
                                subtitle = shelf.subtitle,
                            )
                        }
                    }
                    item(key = "yt-shelf-${shelf.title}", contentType = "square_cards_row") {
                        RevealItem(order = rowOrder) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = shelf.items,
                                    key = { item ->
                                        "yt-${item.track?.id ?: item.collection?.id ?: item.title}"
                                    },
                                    contentType = { "provider_home_card" },
                                ) { item ->
                                    val itemKey = item.track?.id ?: item.collection?.id ?: item.title
                                    val onCardClick = remember(itemKey) { { onOpenProviderItem(item) } }
                                    ProviderHomeCard(
                                        item = item,
                                        colors = colors,
                                        onClick = onCardClick,
                                    )
                                }
                            }
                        }
                    }
                }

                if (providerLoadingMore) {
                    item("yt-mas", contentType = "loading_skeleton") {
                        HomeFeedMoreSkeleton(modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

private fun ProviderHomeShelf.isVideoShelf(): Boolean {
    val normalized = title.lowercase()
    return normalized.contains("video") || normalized.contains("vídeo")
}

private fun greetForHour(hour: Int): String = when (hour) {
    in 5..11 -> "Buenos días"
    in 12..18 -> "Buenas tardes"
    else -> "Buenas noches"
}

@Composable
private fun HomeGreetingHeader(colors: HomeColors) {
    val greeting = remember {
        greetForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 68.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_notification_liora),
            contentDescription = null,
            tint = colors.primaryText,
            modifier = Modifier
                .size(26.dp)
                .launchMarkTarget(),
        )
        Text(
            text = greeting,
            color = colors.primaryText,
            fontSize = 27.sp,
            lineHeight = 31.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Desenfoque progresivo inferior con Haze 2.0 (`hazeBlur`):
 * mantiene nítidos los dos tercios superiores de la portada y difumina de forma
 * luminosa la parte inferior preservando los colores del álbum.
 */
@Composable
private fun BoxScope.HeroFrostedBottomBlur(
    cardHazeState: HazeState,
) {
    val glassEnabled = LocalLioraGlassMode.current

    if (glassEnabled) {
        val blurStyle = remember {
            HazeBlurStyle {
                blurEnabled(true)
                blurRadius(HeroBlurMax)
                noiseFactor(0f)
                backgroundColor(Color.Transparent)
                colorEffects(emptyList())
                progressive(
                    HazeProgressive.verticalGradient(
                        easing = EaseInOut,
                        startIntensity = 0f,
                        endIntensity = 1f,
                    ),
                )
                mask(HeroBottomMask)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(HeroBlurHeight)
                .hazeBlur(
                    input = HazeInput.Sources(cardHazeState),
                    style = blurStyle,
                    performanceMode = HazePerformanceMode.Performance,
                    expandLayerBounds = true,
                ),
        )
    }

    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(HeroBlurHeight)
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.38f to Color.Black.copy(alpha = if (glassEnabled) 0.12f else 0.24f),
                    0.72f to Color.Black.copy(alpha = if (glassEnabled) 0.28f else 0.56f),
                    1.0f to Color.Black.copy(alpha = if (glassEnabled) 0.44f else 0.78f),
                ),
            ),
    )
}

@Composable
private fun BoxScope.HeroThreeLineCaption(
    topArtist: String,
    title: String,
    bottomMeta: String,
) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .padding(horizontal = 15.dp, vertical = 14.dp),
    ) {
        if (topArtist.isNotBlank()) {
            Text(
                text = topArtist,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
        }
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            lineHeight = 20.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (bottomMeta.isNotBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = bottomMeta,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private val RecommendationCardWidth = 248.dp
private val RecommendationCardHeight = 316.dp
private val RecommendationCardShape = RoundedCornerShape(14.dp)

private fun ProviderHomeItem.extractHeroLabels(): Triple<String, String, String> {
    val trackArtist = track?.artist?.trim().orEmpty()
    val rawSub = subtitle.trim()
    val parts = rawSub.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }

    if (trackArtist.isNotEmpty()) {
        val metaParts = parts.filterNot { it.equals(trackArtist, ignoreCase = true) }
        val bottomMeta = if (metaParts.isNotEmpty()) metaParts.joinToString(" • ") else "Sencillo"
        return Triple(trackArtist, title, bottomMeta)
    }

    return when {
        parts.size >= 3 -> Triple(parts[0], title, parts.drop(1).joinToString(" • "))
        parts.size == 2 -> {
            val firstLower = parts[0].lowercase()
            val isTypePrefix = firstLower in setOf("sencillo", "álbum", "album", "ep", "playlist", "lista", "canción")
            if (isTypePrefix) {
                Triple(parts[1], title, parts[0])
            } else {
                Triple(parts[0], title, parts[1])
            }
        }
        parts.size == 1 -> Triple(parts[0], title, "")
        else -> Triple("", title, "")
    }
}

@Composable
private fun RecommendationRow(
    items: List<ProviderHomeItem>,
    colors: HomeColors,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
) {
    val rowState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)

    LazyRow(
        state = rowState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(
            items = items,
            key = { item -> "reco-${item.track?.id ?: item.collection?.id ?: item.title}" },
            contentType = { "reco_hero_card" },
        ) { item ->
            val itemKey = item.track?.id ?: item.collection?.id ?: item.title
            val onItemClick = remember(itemKey) { { onOpenProviderItem(item) } }
            RecommendationHeroCard(
                item = item,
                colors = colors,
                onClick = onItemClick,
            )
        }
    }
}

@Composable
private fun RecommendationHeroCard(
    item: ProviderHomeItem,
    colors: HomeColors,
    onClick: () -> Unit,
) {
    val (artistLine, mainTitle, metaLine) = remember(item) { item.extractHeroLabels() }
    val cardHazeState = remember { HazeState() }

    Box(
        modifier = Modifier
            .width(RecommendationCardWidth)
            .height(RecommendationCardHeight)
            .clip(RecommendationCardShape)
            .border(0.5.dp, colors.hairlineBorder, RecommendationCardShape)
            .clickable(onClick = onClick),
    ) {
        ProviderArtwork(
            artworkUrl = largeProviderArtwork(item.artworkUrl, 1024),
            iconSize = 52.dp,
            maxSizePx = 1024,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = cardHazeState),
        )
        HeroFrostedBottomBlur(cardHazeState = cardHazeState)
        HeroThreeLineCaption(
            topArtist = artistLine,
            title = mainTitle,
            bottomMeta = metaLine,
        )
    }
}

@Composable
private fun LocalRecommendationRow(
    songs: List<Song>,
    colors: HomeColors,
    onPlay: (Song) -> Unit,
) {
    val rowState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)

    LazyRow(
        state = rowState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(songs, key = { song -> "reco-local-${song.id}" }) { song ->
            val cardHazeState = remember { HazeState() }
            Box(
                modifier = Modifier
                    .width(RecommendationCardWidth)
                    .height(RecommendationCardHeight)
                    .clip(RecommendationCardShape)
                    .border(0.5.dp, colors.hairlineBorder, RecommendationCardShape)
                    .clickable { onPlay(song) },
            ) {
                SongArtworkBox(
                    song = song,
                    modifier = Modifier
                        .fillMaxSize()
                        .hazeSource(state = cardHazeState),
                )
                HeroFrostedBottomBlur(cardHazeState = cardHazeState)
                HeroThreeLineCaption(
                    topArtist = song.artist,
                    title = song.title,
                    bottomMeta = song.album.ifBlank { "Sencillo" },
                )
            }
        }
    }
}

private data class HomeRowAction(
    val label: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

private val RecentArtworkHeight = 52.dp
private val RecentSongArtworkWidth = 52.dp
private val RecentVideoArtworkWidth = 92.dp

@Composable
private fun HistoryPagedColumns(
    entries: List<HomeCarouselEntry.History>,
    colors: HomeColors,
    currentSong: Song?,
    isPlaying: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    viewModel: MusicViewModel,
    onPlayHistoryEntry: (PlaybackHistoryEntry) -> Unit,
) {
    val pages = remember(entries) { entries.chunked(4) }
    val rowState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)

    LazyRow(
        state = rowState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(
            items = pages,
            key = { group -> "hist-col-" + group.joinToString("_") { it.key } },
        ) { columnEntries ->
            Column(
                modifier = Modifier.fillParentMaxWidth(0.86f),
            ) {
                columnEntries.forEachIndexed { index, entry ->
                    val localSong = entry.localSong
                    val providerTrack = entry.entry.providerTrack
                    val isVideo = remember(entry) { entry.entry.isVideoEntry(localSong) }
                    val artworkWidth = if (isVideo) RecentVideoArtworkWidth else RecentSongArtworkWidth
                    val actions = buildList {
                        if (localSong != null) {
                            add(HomeRowAction("Reproducir a continuación", LioraIcons.Rounded.QueuePlayNext) {
                                viewModel.playSongNext(localSong)
                            })
                            add(HomeRowAction("Añadir a la cola", LioraIcons.AutoMirrored.Rounded.QueueMusic) {
                                viewModel.addSongToQueue(localSong)
                            })
                        } else if (providerTrack != null) {
                            add(HomeRowAction("Reproducir a continuación", LioraIcons.Rounded.QueuePlayNext) {
                                viewModel.playProviderTrackNext(providerTrack)
                            })
                            add(HomeRowAction("Añadir a la cola", LioraIcons.AutoMirrored.Rounded.QueueMusic) {
                                viewModel.addProviderTrackToQueue(providerTrack)
                            })
                        }
                    }
                    HomeListRow(
                        title = entry.entry.title,
                        subtitle = entry.entry.artist,
                        colors = colors,
                        isCurrent = localSong != null && localSong.id == currentSong?.id,
                        isPlaying = isPlaying,
                        showDivider = index < columnEntries.lastIndex,
                        dividerStartPadding = 4.dp + artworkWidth + 13.dp,
                        onClick = { onPlayHistoryEntry(entry.entry) },
                        backdrop = backdrop,
                        hazeState = hazeState,
                        liquidGlass = liquidGlass,
                        actions = actions,
                    ) {
                        if (localSong != null) {
                            SongArtworkBox(
                                song = localSong,
                                modifier = Modifier
                                    .width(artworkWidth)
                                    .height(RecentArtworkHeight)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(0.5.dp, colors.hairlineBorder, RoundedCornerShape(8.dp)),
                            )
                        } else {
                            SmartArtwork(
                                source = entry.entry.artworkUrl,
                                iconSize = 20.dp,
                                maxSizePx = if (isVideo) 260 else 144,
                                modifier = Modifier
                                    .width(artworkWidth)
                                    .height(RecentArtworkHeight)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(0.5.dp, colors.hairlineBorder, RoundedCornerShape(8.dp)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryPagedColumns(
    songs: List<Song>,
    colors: HomeColors,
    currentSong: Song?,
    isPlaying: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    viewModel: MusicViewModel,
    onPlay: (Song) -> Unit,
) {
    val pages = remember(songs) { songs.chunked(4) }
    val rowState = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)

    LazyRow(
        state = rowState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(
            items = pages,
            key = { group -> "lib-col-" + group.joinToString("_") { it.id.toString() } },
        ) { columnSongs ->
            Column(
                modifier = Modifier.fillParentMaxWidth(0.86f),
            ) {
                columnSongs.forEachIndexed { index, song ->
                    HomeListRow(
                        title = song.title,
                        subtitle = song.artist,
                        colors = colors,
                        isCurrent = song.id == currentSong?.id,
                        isPlaying = isPlaying,
                        showDivider = index < columnSongs.lastIndex,
                        onClick = { onPlay(song) },
                        backdrop = backdrop,
                        hazeState = hazeState,
                        liquidGlass = liquidGlass,
                        actions = listOf(
                            HomeRowAction("Reproducir a continuación", LioraIcons.Rounded.QueuePlayNext) {
                                viewModel.playSongNext(song)
                            },
                            HomeRowAction("Añadir a la cola", LioraIcons.AutoMirrored.Rounded.QueueMusic) {
                                viewModel.addSongToQueue(song)
                            },
                        ),
                    ) {
                        SongArtworkBox(
                            song = song,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(0.5.dp, colors.hairlineBorder, RoundedCornerShape(8.dp)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeListRow(
    title: String,
    subtitle: String,
    colors: HomeColors,
    isCurrent: Boolean,
    isPlaying: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    actions: List<HomeRowAction>,
    dividerStartPadding: Dp = 69.dp,
    artwork: @Composable () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(vertical = 6.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            artwork()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 13.dp, end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else colors.primaryText,
                    fontSize = 15.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    color = colors.secondaryText,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isCurrent && isPlaying) {
                Icon(
                    imageVector = LioraIcons.Default.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(18.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .lioraMenuAnchor { menuAnchor = it }
                    .clip(CircleShape)
                    .clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.MoreVert,
                    contentDescription = "Más opciones",
                    tint = colors.primaryText.copy(alpha = 0.78f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = dividerStartPadding, end = 4.dp),
                thickness = 0.5.dp,
                color = colors.divider,
            )
        }
    }

    val quickActions = if (actions.size <= 3) {
        actions.mapIndexed { idx, action ->
            val shortLabel = when {
                action.label.startsWith("Reproducir") -> "Siguiente"
                action.label.startsWith("Añadir a la cola") -> "En cola"
                else -> action.label
            }
            LioraMenuQuickAction(
                label = shortLabel,
                popoverLabel = action.label,
                icon = action.icon,
                role = if (idx == 0) LioraMenuRole.Accent else LioraMenuRole.Default,
                onClick = {
                    menuOpen = false
                    action.onClick()
                },
            )
        }
    } else {
        emptyList()
    }
    val actionGroups = if (actions.size > 3) {
        listOf(
            actions.map { action ->
                LioraMenuItem(
                    label = action.label,
                    icon = action.icon,
                    onClick = {
                        menuOpen = false
                        action.onClick()
                    },
                )
            },
        )
    } else {
        emptyList()
    }

    LioraMenuHost(
        expanded = menuOpen,
        anchorBoundsInWindow = menuAnchor,
        onDismiss = { menuOpen = false },
        backdrop = backdrop,
        hazeState = hazeState,
        liquidGlass = liquidGlass,
        header = LioraMenuHeader(
            title = title,
            subtitle = subtitle.ifBlank { null },
            artwork = artwork,
        ),
        quickActions = quickActions,
        groups = actionGroups,
    )
}
@Composable
private fun VideoShelfRow(
    items: List<ProviderHomeItem>,
    colors: HomeColors,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(
            items = items,
            key = { item -> "video-${item.track?.id ?: item.collection?.id ?: item.title}" },
            contentType = { "video_card" },
        ) { item ->
            val itemKey = item.track?.id ?: item.collection?.id ?: item.title
            val onVideoClick = remember(itemKey) { { onOpenProviderItem(item) } }
            VideoCard(item = item, colors = colors, onClick = onVideoClick)
        }
    }
}

@Composable
private fun VideoCard(
    item: ProviderHomeItem,
    colors: HomeColors,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(256.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
                .clip(RoundedCornerShape(12.dp))
                .border(0.5.dp, colors.hairlineBorder, RoundedCornerShape(12.dp)),
        ) {
            ProviderArtwork(
                artworkUrl = item.artworkUrl,
                iconSize = 34.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.48f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraIcons.Default.PlayArrow,
                    contentDescription = "Reproducir vídeo",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(
            text = item.title,
            color = colors.primaryText,
            fontSize = 14.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                color = colors.secondaryText,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun rememberAccountPhoto(avatarUri: String?): ImageBitmap? {
    val context = LocalContext.current
    val cachedPhoto = remember(avatarUri) {
        avatarUri?.takeIf(String::isNotBlank)
            ?.let { ProviderArtworkLoader.peek(it, 96)?.asImageBitmap() }
    }
    var photo by remember(avatarUri) { mutableStateOf(cachedPhoto) }
    LaunchedEffect(avatarUri) {
        if (photo == null) {
            photo = avatarUri?.let { url ->
                withContext(Dispatchers.IO) {
                    ProviderArtworkLoader.load(context, url, 96)?.asImageBitmap()
                }
            }
        }
    }
    return photo
}

@Composable
private fun HomeFloatingAvatarAction(
    viewModel: MusicViewModel,
    colors: HomeColors,
    avatarUri: String?,
    onOpenAccount: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeDownloads by viewModel.activeDownloads.collectAsState()
    val downloadsProgress by viewModel.downloadProgress.collectAsState()
    val downloading = activeDownloads.isNotEmpty()
    val progress = remember(activeDownloads, downloadsProgress) {
        if (activeDownloads.isEmpty()) 0f
        else activeDownloads.keys.map { downloadsProgress[it] ?: 0f }.average().toFloat()
    }

    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .border(
                width = 1.dp,
                color = colors.avatarBorder,
                shape = CircleShape,
            )
            .background(colors.avatarBackground)
            .clickable(onClick = if (downloading) onOpenDownloads else onOpenAccount),
        contentAlignment = Alignment.Center,
    ) {
        val photo = rememberAccountPhoto(avatarUri)
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "Foto de la cuenta",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        } else {
            Icon(
                imageVector = LioraIcons.Default.AccountCircle,
                contentDescription = "Abrir cuenta",
                tint = colors.primaryText.copy(alpha = 0.85f),
                modifier = Modifier.size(24.dp),
            )
        }
        if (downloading) {
            DownloadProgressRing(
                progress = progress,
                size = 38.dp,
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.2.dp,
            )
        }
    }
}

@Composable
internal fun MusicScreenHeader(
    title: String,
    avatarUri: String?,
    viewModel: MusicViewModel,
    onOpenAccount: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenHistory: (() -> Unit)? = null,
    topPadding: Dp = 0.dp,
    showActions: Boolean = true,
) {
    val activeDownloads by viewModel.activeDownloads.collectAsState()
    val downloadsProgress by viewModel.downloadProgress.collectAsState()
    val downloading = activeDownloads.isNotEmpty()
    val downloadProgress = remember(activeDownloads, downloadsProgress) {
        if (activeDownloads.isEmpty()) 0f
        else activeDownloads.keys.map { downloadsProgress[it] ?: 0f }.average().toFloat()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = topPadding)
            .height(62.dp)
            .padding(horizontal = 20.dp)
            .then(if (!showActions) Modifier.padding(end = 94.dp) else Modifier),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 29.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (showActions) {
            if (onOpenHistory == null) {
                DownloadsButton(
                    downloading = downloading,
                    progress = downloadProgress,
                    onClick = onOpenDownloads,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                        .clickable(onClick = onOpenHistory),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraMenuIcons.History,
                        contentDescription = "Historial",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            AccountAvatarButton(
                avatarUri = avatarUri,
                onClick = onOpenAccount,
            )
        }
    }
}

@Composable
internal fun LibraryTopActionsPill(
    avatarUri: String?,
    onOpenAccount: () -> Unit,
    onOpenHistory: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    LioraGlassPill(
        liquidGlass = liquidGlass,
        backdrop = backdrop,
        hazeState = hazeState,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(50),
        nonGlassBackground = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.78f),
        nonGlassBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.24f),
    ) {
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenHistory),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraMenuIcons.History,
                contentDescription = "Historial",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(27.dp),
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenAccount),
            contentAlignment = Alignment.Center,
        ) {
            val photo = rememberAccountPhoto(avatarUri)
            if (photo != null) {
                Image(
                    bitmap = photo,
                    contentDescription = "Foto de la cuenta",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape),
                )
            } else {
                Icon(
                    imageVector = LioraIcons.Default.AccountCircle,
                    contentDescription = "Abrir cuenta",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
    }
}

@Composable
private fun AccountAvatarButton(
    avatarUri: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.58f),
                shape = CircleShape,
            )
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val photo = rememberAccountPhoto(avatarUri)
        if (photo != null) {
            Image(
                bitmap = photo,
                contentDescription = "Foto de la cuenta",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = LioraIcons.Default.AccountCircle,
                contentDescription = "Abrir cuenta",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun DownloadsButton(
    downloading: Boolean,
    progress: Float,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.58f),
                shape = CircleShape,
            )
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (downloading) {
            DownloadProgressRing(
                progress = progress,
                size = 34.dp,
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.5.dp,
            )
            Icon(
                imageVector = LioraIcons.Default.Download,
                contentDescription = "Descargando",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        } else {
            Icon(
                imageVector = LioraIcons.Default.Download,
                contentDescription = "Descargas",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

private sealed interface HomeCarouselEntry {
    val key: String

    data class Local(val song: Song) : HomeCarouselEntry {
        override val key: String get() = "recent-local-${song.id}"
    }

    data class Remote(val item: ProviderHomeItem) : HomeCarouselEntry {
        override val key: String
            get() = "recent-remote-" +
                    (item.track?.id ?: item.collection?.id ?: item.title)
    }

    data class History(
        val entry: PlaybackHistoryEntry,
        val localSong: Song?,
    ) : HomeCarouselEntry {
        override val key: String get() = "recent-history-${entry.key}"
    }
}

@Composable
private fun SongSquareCard(
    song: Song,
    colors: HomeColors,
    subtitle: String,
    onClick: () -> Unit,
    title: String = song.title,
) {
    Column(
        modifier = Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        SongArtworkBox(
            song = song,
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(11.dp))
                .border(0.5.dp, colors.hairlineBorder, RoundedCornerShape(11.dp)),
        )
        Text(
            text = title,
            color = colors.primaryText,
            fontSize = 14.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = subtitle,
            color = colors.secondaryText,
            fontSize = 12.5.sp,
            lineHeight = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionTitle(
    title: String,
    colors: HomeColors,
    subtitle: String = "",
    topPadding: Dp = 22.dp,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = topPadding, bottom = 10.dp)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    color = colors.primaryText,
                    fontSize = 19.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.25f).sp,
                )
                if (onClick != null) {
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = colors.chevronTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = colors.secondaryText,
                    fontSize = 12.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProviderHomeCard(
    item: ProviderHomeItem,
    colors: HomeColors,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(160.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(bottom = 4.dp),
    ) {
        ProviderArtwork(
            artworkUrl = item.artworkUrl,
            iconSize = 34.dp,
            modifier = Modifier
                .size(160.dp)
                .clip(RoundedCornerShape(11.dp))
                .border(0.5.dp, colors.hairlineBorder, RoundedCornerShape(11.dp)),
        )
        Text(
            text = item.title,
            color = colors.primaryText,
            fontSize = 14.5.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                color = colors.secondaryText,
                fontSize = 12.5.sp,
                lineHeight = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PermissionPrompt(
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 32.dp),
    ) {
        Icon(
            imageVector = LioraIcons.Default.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Liora necesita permiso para leer tu música",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(onClick = onRequestPermissions) {
            Text("Conceder permiso de audio")
        }
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.padding(horizontal = 32.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ProviderBrowseScreen(
    page: ProviderBrowsePage,
    colors: HomeColors,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenItem: (ProviderHomeItem) -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),
        ) {
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(60.dp),
            )

            when {
                page.loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }

                page.error != null -> EmptyState(
                    title = "No se pudo abrir",
                    message = page.error,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 40.dp),
                )

                page.isEmpty -> EmptyState(
                    title = "Nada por aquí",
                    message = "Esta página no tiene contenido disponible ahora mismo.",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 40.dp),
                )

                else -> LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                ) {
                    page.shelves.forEach { shelf ->
                        item(key = "browse-title-${shelf.title}") {
                            SectionTitle(
                                title = shelf.title,
                                colors = colors,
                                subtitle = shelf.subtitle,
                            )
                        }
                        item(key = "browse-shelf-${shelf.title}") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = shelf.items,
                                    key = { item ->
                                        "browse-${item.track?.id ?: item.collection?.id ?: item.title}"
                                    },
                                ) { item ->
                                    if (shelf.isVideoShelf()) {
                                        VideoCard(
                                            item = item,
                                            colors = colors,
                                            onClick = { onOpenItem(item) },
                                        )
                                    } else {
                                        ProviderHomeCard(
                                            item = item,
                                            colors = colors,
                                            onClick = { onOpenItem(item) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = colors.background,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = colors.primaryText,
                )
            }
            Text(
                text = page.title,
                color = colors.primaryText,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 16.dp),
            )
        }
    }
}