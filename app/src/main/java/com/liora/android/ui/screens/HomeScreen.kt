package com.liora.android.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.data.model.Song
import com.liora.android.data.model.PlaybackHistoryEntry
import com.liora.android.extensions.model.ProviderHomeItem
import com.liora.android.extensions.model.ProviderHomeShelf
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.HomeArtworkTracker
import com.liora.android.ui.components.LioraGlassPill
import com.liora.android.ui.components.HomeFeedMoreSkeleton
import com.liora.android.ui.components.HomeSkeleton
import com.liora.android.ui.components.LocalHomeArtworkTracker
import com.liora.android.ui.components.LocalShimmerMotionEnabled
import com.liora.android.ui.components.SongArtworkBox
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.ui.viewmodel.ProviderBrowsePage
import com.liora.android.ui.viewmodel.UiState
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * La pantalla de inicio.
 *
 * Inicio comparte con Biblioteca una cabecera editorial de título grande y
 * acciones circulares. El contenido prioriza escuchas recientes y accesos
 * rápidos compactos, antes de las estanterías de música.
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
) {
    val view = androidx.compose.ui.platform.LocalView.current

    // Integración correcta de PerformanceMetricsState para Compose en HomeScreen
    androidx.compose.runtime.DisposableEffect(view) {
        val metricsStateHolder = androidx.metrics.performance.PerformanceMetricsState.getHolderForHierarchy(view)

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

    // Las fichas de colección y de navegación viven encima del Inicio: el
    // gesto de volver cierra primero la colección y después la ficha.
    androidx.activity.compose.BackHandler(
        enabled = providerCollection != null || homeBrowse != null,
    ) {
        when {
            providerCollection != null -> viewModel.closeProviderCollection()
            else -> viewModel.closeHomeBrowse()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val openCollection = providerCollection
        if (openCollection != null) {
            ProviderCollectionRoute(
                page = openCollection,
                viewModel = viewModel,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
            )
            return
        }

        val browsePage = homeBrowse
        if (browsePage != null) {
            ProviderBrowseScreen(
                page = browsePage,
                bottomPadding = bottomPadding,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = { viewModel.closeHomeBrowse() },
                onOpenItem = viewModel::openHomeItem,
            )
            return
        }

        when {
            !hasPermission -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),
            ) {
                PermissionPrompt(
                    onRequestPermissions = onRequestPermissions,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            else -> when (val state = uiState) {
                is UiState.Loading -> Box(
                    modifier = Modifier
                        .fillMaxSize()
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

                is UiState.Success -> HomeContent(
                    viewModel = viewModel,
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

/**
 * Aísla el progreso de descargas de una colección del árbol de Home.
 * Estos flujos solo se observan mientras la ficha de colección está visible.
 */
@Composable
private fun ProviderCollectionRoute(
    page: com.liora.android.ui.viewmodel.ProviderCollectionPage,
    viewModel: MusicViewModel,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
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
        downloading = downloading,
        downloaded = downloaded,
        liquidGlass = liquidGlass,
        backdrop = backdrop,
        hazeState = hazeState,
        onBack = { viewModel.closeProviderCollection() },
        onRetry = { viewModel.openProviderCollection(page.collection) },
        onPlay = playFromCollection,
        onDownload = { viewModel.downloadProviderTrack(it) },
        onDownloadCollection = { viewModel.downloadProviderCollection(page) },
        onAddToQueue = viewModel::addProviderTrackToQueue,
        onPlayNext = viewModel::playProviderTrackNext,
    )
}

/**
 * El contenido del inicio.
 *
 * La lista real se pinta siempre debajo de la plantilla de carga: así sus
 * tarjetas empiezan a buscar las portadas desde el primer momento. La
 * plantilla se retira cuando el catálogo está listo y no queda ninguna
 * portada pendiente de las que el Inicio tiene en pantalla.
 */
@Composable
private fun HomeContent(
    viewModel: MusicViewModel,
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

    // Con la plantilla encima, la lista sigue componiendo sus tarjetas y
    // registrando sus portadas. Se esperan dos fotogramas para que la página
    // recién llegada y sus tarjetas lleguen a existir antes de decidir.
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

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),
        ) {
            CompositionLocalProvider(LocalHomeArtworkTracker provides artworkTracker) {
                HomeFeed(
                    viewModel = viewModel,
                    listState = listState,
                    songs = songs,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    playbackHistory = playbackHistory,
                    avatarUri = avatarUri,
                    onOpenAccount = onOpenAccount,
                    onOpenDownloads = onOpenDownloads,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    onPlay = onPlay,
                    onPlayHistoryEntry = viewModel::playHistoryEntry,
                    providerShelves = providerShelves,
                    providerLoadingMore = providerLoadingMore,
                    onOpenProviderItem = onOpenProviderItem,
                    onLoadMoreProvider = onLoadMoreProvider,
                    collapseConnection = collapseConnection,
                    bottomPadding = bottomPadding,
                    allowShimmerMotion = revealed && !backdropFrozen,
                )
            }

            if (!revealed) {
                HomeSkeleton(
                    includeTopBar = true,
                    includeGreeting = false,
                    recentTitle = if (playbackHistory.isNotEmpty()) "Recientes" else "Para ti",
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            // La plantilla tapa la página: nada de debajo debe
                            // responder a un toque mientras siga en pantalla.
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        },
                )
            }
        }

        // Efecto hermano de la fuente Haze: así nunca se captura a sí mismo.
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            alpha = topFadeAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        HomeTopActionsPill(
            viewModel = viewModel,
            avatarUri = avatarUri,
            onOpenAccount = onOpenAccount,
            onOpenDownloads = onOpenDownloads,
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

/**
 * La lista perezosa del Inicio: cada sección es un elemento y sus carruseles
 * van dentro. Así el inicio no se dibuja entero cuando hay muchas canciones.
 */
@Composable
private fun HomeFeed(
    viewModel: MusicViewModel,
    listState: LazyListState,
    songs: List<Song>,
    currentSong: Song?,
    isPlaying: Boolean,
    playbackHistory: List<PlaybackHistoryEntry>,
    avatarUri: String?,
    onOpenAccount: () -> Unit,
    onOpenDownloads: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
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
        initialValue = emptyList<Map.Entry<String, List<Song>>>(),
        key1 = songs,
    ) {
        value = withContext(Dispatchers.Default) {
            songs.groupBy { it.album }.entries.take(14).toList()
        }
    }
    // La primera estantería de YouTube Music se funde con las canciones
    // recientes: una local, una recomendada. Así el Inicio enseña las dos
    // cosas en un solo carrusel y no como dos filas separadas.
    val recommendationShelf = providerShelves.firstOrNull()
    val recordedRecents = remember(playbackHistory, songsById) {
        playbackHistory.asSequence()
            .filter { entry ->
                entry.providerTrack != null || entry.localSongId?.let(songsById::containsKey) == true
            }
            .take(8)
            .map { entry -> HomeCarouselEntry.History(entry, entry.localSongId?.let(songsById::get)) }
            .toList()
    }
    val hasListeningHistory = recordedRecents.isNotEmpty()
    val mixedRecents = remember(recordedRecents, recent, recommendationShelf) {
        if (hasListeningHistory) recordedRecents
        else mixRecents(
            songs = recent,
            recommendations = recommendationShelf?.items.orEmpty(),
            limit = 8,
        )
    }
    var showQuickPickGrid by rememberSaveable { mutableStateOf(true) }

    // Se mira el final cada vez que llega una página o termina una carga. Si
    // una página trae pocas estanterías y la lista sigue cerca del final, se
    // pide la siguiente en vez de quedarse a medias.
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
    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(collapseConnection),
        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
    ) {
        item("cabecera") {
            MusicScreenHeader(
                title = "Escuchar Ahora",
                avatarUri = avatarUri,
                viewModel = viewModel,
                onOpenAccount = onOpenAccount,
                onOpenDownloads = onOpenDownloads,
                showActions = false,
            )
        }

        if (mixedRecents.isEmpty() && providerShelves.isEmpty()) {
            item("vacio") {
                EmptyState(
                    title = "Todavía no hay canciones",
                    message = "Copia música a tu teléfono y vuelve a abrir Liora.",
                    modifier = Modifier.padding(top = 24.dp),
                )
            }
            return@LazyColumn
        }

        // "Recientes" va primero, como el Recently Played de la app de
        // referencia, y lleva dentro tanto las canciones locales como la
        // primera estantería de recomendaciones de YouTube Music.
        if (mixedRecents.isNotEmpty()) {
            item("recientes-cabecera") {
                RecentsHeader(
                    title = if (hasListeningHistory) "Recientes" else "Para ti",
                    subtitle = if (hasListeningHistory) "Retoma lo último que escuchaste" else "Tu música y recomendaciones",
                    quickPickGrid = showQuickPickGrid,
                    onToggleLayout = { showQuickPickGrid = !showQuickPickGrid },
                )
            }
            item("recientes") {
                if (showQuickPickGrid) {
                    MixedRecentCards(
                        entries = mixedRecents,
                        onPlay = onPlay,
                        onOpenProviderItem = onOpenProviderItem,
                        onPlayHistoryEntry = onPlayHistoryEntry,
                    )
                } else {
                    MixedRecentList(
                        entries = mixedRecents,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onPlay = onPlay,
                        onOpenProviderItem = onOpenProviderItem,
                        onPlayHistoryEntry = onPlayHistoryEntry,
                    )
                }
            }
        }

        // El resto del catálogo de YouTube Music sigue debajo en filas
        // compactas. La primera estantería ya vive dentro de Recents.
        providerShelves.forEachIndexed { shelfIndex, shelf ->
            if (shelfIndex > 0 || hasListeningHistory) {
                item(key = "yt-title-${shelf.title}") {
                    SectionTitle(
                        title = shelf.title,
                        subtitle = shelf.subtitle,
                    )
                }
                item(key = "yt-shelf-${shelf.title}") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(
                            items = shelf.items,
                            key = { item ->
                                "yt-${item.track?.id ?: item.collection?.id ?: item.title}"
                            },
                        ) { item ->
                            ProviderHomeCard(
                                item = item,
                                onClick = { onOpenProviderItem(item) },
                            )
                        }
                    }
                }
            }
        }

        if (providerLoadingMore) {
            item("yt-mas") {
                HomeFeedMoreSkeleton(modifier = Modifier.padding(top = 2.dp))
            }
        }

        if (songs.isEmpty()) return@LazyColumn

        item("escuchadas-cabecera") { SectionTitle(title = "De tu biblioteca") }
        item("escuchadas") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                items(recent.take(14), key = { "played-${it.id}" }) { song ->
                    SongSquareCard(song = song, subtitle = song.artist, onClick = { onPlay(song) })
                }
            }
        }

        if (albums.isNotEmpty()) {
            item("albumes-cabecera") { SectionTitle(title = "Álbumes") }
            item("albumes") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(albums, key = { "album-${it.key}" }) { (album, songs) ->
                        SongSquareCard(
                            song = songs.first(),
                            title = album,
                            subtitle = "${songs.size} canciones",
                            onClick = { onPlay(songs.first()) },
                        )
                    }
                }
            }
        }
    }
    }
    }
}

/**
 * La foto de la cuenta, si la hay.
 *
 * Se baja en segundo plano: mientras llega se ve el icono de perfil.
 */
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

/**
 * Cabecera compartida de Inicio y Biblioteca: título principal grande y
 * acciones compactas que se mantienen en el mismo orden en ambas pantallas.
 */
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
            // Permite alinear el título de Biblioteca con el encabezado grande
            // de Ajustes sin mover el encabezado de Inicio.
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
                // En Biblioteca las acciones viven en una pastilla flotante,
                // fuera de glassSource, para no capturar su propio backdrop.
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                        .clickable(onClick = onOpenHistory),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_solar_history_bold),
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

/**
 * Acciones flotantes de Biblioteca. La pastilla está anclada al viewport
 * (no al LazyColumn), por lo que permanece fija mientras el contenido pasa
 * por detrás. No usa animaciones de escala ni comportamiento elástico.
 */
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
    // El material pertenece al contenedor completo: ambos accesos quedan
    // integrados en una única superficie Prismal, sin cristal individual ni
    // animación elástica en los botones. La pastilla sigue anclada al viewport.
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
                imageVector = ImageVector.vectorResource(R.drawable.ic_solar_history_bold),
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
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = "Abrir cuenta",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
    }
}

/**
 * Pastilla flotante de Inicio: misma superficie y geometría que Biblioteca,
 * cambiando el acceso de Historial por Descargas y su progreso real.
 */
@Composable
private fun HomeTopActionsPill(
    viewModel: MusicViewModel,
    avatarUri: String?,
    onOpenAccount: () -> Unit,
    onOpenDownloads: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val activeDownloads by viewModel.activeDownloads.collectAsState()
    val downloadsProgress by viewModel.downloadProgress.collectAsState()
    val downloading = activeDownloads.isNotEmpty()
    val progress = remember(activeDownloads, downloadsProgress) {
        if (activeDownloads.isEmpty()) 0f
        else activeDownloads.keys.map { downloadsProgress[it] ?: 0f }.average().toFloat()
    }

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
                .clickable(onClick = onOpenDownloads),
            contentAlignment = Alignment.Center,
        ) {
            if (downloading) {
                DownloadProgressRing(
                    progress = progress,
                    size = 32.dp,
                    color = MaterialTheme.colorScheme.primary,
                    strokeWidth = 2.dp,
                )
            }
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = if (downloading) "Descargas en curso" else "Descargas",
                tint = if (downloading) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(21.dp),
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
                    imageVector = Icons.Default.AccountCircle,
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
                imageVector = Icons.Default.AccountCircle,
                contentDescription = "Abrir cuenta",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/**
 * El botón de descargas del inicio.
 *
 * En reposo es un círculo con la flecha de descarga, hermano del avatar. Mientras
 * hay una descarga en curso, el aro se va llenando con el progreso real de todas
 * las pistas activas; al tocarlo se abre el menú de descargas.
 */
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
                imageVector = Icons.Default.Download,
                contentDescription = "Descargando",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Download,
                contentDescription = "Descargas",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

/** La cabecera de "Recents", con el botón de cambiar de disposición. */
@Composable
private fun RecentsHeader(
    title: String,
    subtitle: String,
    quickPickGrid: Boolean,
    onToggleLayout: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.68f))
                .clickable(onClick = onToggleLayout),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (quickPickGrid) Icons.AutoMirrored.Rounded.List else Icons.Rounded.GridView,
                contentDescription = if (quickPickGrid) "Cambiar a lista" else "Cambiar a cuadrícula",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Una entrada del carrusel de Recents: una canción local o una recomendación
 * de YouTube Music.
 */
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

/**
 * Mezcla las canciones locales con la primera estantería de YouTube Music.
 *
 * Entra una local y una remota por turnos. Si una de las dos listas se acaba
 * antes, las restantes de la otra siguen en su orden.
 */
private fun mixRecents(
    songs: List<Song>,
    recommendations: List<ProviderHomeItem>,
    limit: Int = 24,
): List<HomeCarouselEntry> {
    if (recommendations.isEmpty()) {
        return songs.take(limit).map { HomeCarouselEntry.Local(it) }
    }
    if (songs.isEmpty()) {
        return recommendations.take(limit).map { HomeCarouselEntry.Remote(it) }
    }
    val mixed = ArrayList<HomeCarouselEntry>(limit)
    var songIndex = 0
    var recommendationIndex = 0
    while (mixed.size < limit &&
        (songIndex < songs.size || recommendationIndex < recommendations.size)
    ) {
        if (songIndex < songs.size) {
            mixed += HomeCarouselEntry.Local(songs[songIndex++])
        }
        if (mixed.size < limit && recommendationIndex < recommendations.size) {
            mixed += HomeCarouselEntry.Remote(recommendations[recommendationIndex++])
        }
    }
    return mixed
}

/**
 * El carrusel mezclado en modo lista: bloques de cuatro, como antes.
 *
 * Cada fila es una canción local o una recomendación; el orden mezclado se
 * conserva al pasar de un modo al otro.
 */
@Composable
private fun MixedRecentList(
    entries: List<HomeCarouselEntry>,
    currentSong: Song?,
    isPlaying: Boolean,
    onPlay: (Song) -> Unit,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
    onPlayHistoryEntry: (PlaybackHistoryEntry) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(
            items = entries.chunked(4),
            key = { block -> "recent-block-${block.first().key}" },
        ) { block ->
            Column(
                modifier = Modifier.fillParentMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                block.forEach { entry ->
                    when (entry) {
                        is HomeCarouselEntry.Local -> LocalRecentRow(
                            song = entry.song,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            onPlay = onPlay,
                        )

                        is HomeCarouselEntry.Remote -> ProviderRecentRow(
                            item = entry.item,
                            onClick = { onOpenProviderItem(entry.item) },
                        )

                        is HomeCarouselEntry.History -> HistoryRecentRow(
                            entry = entry,
                            onClick = { onPlayHistoryEntry(entry.entry) },
                        )
                    }
                }
            }
        }
    }
}

/** Una fila de lista con una canción del teléfono. */
@Composable
private fun LocalRecentRow(
    song: Song,
    currentSong: Song?,
    isPlaying: Boolean,
    onPlay: (Song) -> Unit,
) {
    val playing = currentSong?.id == song.id && isPlaying
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongArtworkBox(
            song = song,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(7.dp))
                .clickable { onPlay(song) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable { onPlay(song) }
                .padding(start = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = song.title,
                color = if (playing) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Una fila de lista con una recomendación de YouTube Music. */
@Composable
private fun ProviderRecentRow(
    item: ProviderHomeItem,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderArtwork(
            artworkUrl = item.artworkUrl,
            iconSize = 20.dp,
            maxSizePx = 128,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(7.dp)),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = item.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Cuadrícula compacta de accesos rápidos, con el lenguaje visual de BitChord. */
@Composable
private fun MixedRecentCards(
    entries: List<HomeCarouselEntry>,
    onPlay: (Song) -> Unit,
    onOpenProviderItem: (ProviderHomeItem) -> Unit,
    onPlayHistoryEntry: (PlaybackHistoryEntry) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        entries.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                pair.forEach { entry ->
                    when (entry) {
                        is HomeCarouselEntry.Local -> RecentQuickPick(
                            title = entry.song.title,
                            subtitle = entry.song.artist,
                            modifier = Modifier.weight(1f),
                            onClick = { onPlay(entry.song) },
                        ) {
                            SongArtworkBox(
                                song = entry.song,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                            )
                        }
                        is HomeCarouselEntry.Remote -> RecentQuickPick(
                            title = entry.item.title,
                            subtitle = entry.item.subtitle,
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenProviderItem(entry.item) },
                        ) {
                            ProviderArtwork(
                                artworkUrl = entry.item.artworkUrl,
                                iconSize = 20.dp,
                                maxSizePx = 144,
                                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                            )
                        }
                        is HomeCarouselEntry.History -> RecentQuickPick(
                            title = entry.entry.title,
                            subtitle = entry.entry.artist,
                            modifier = Modifier.weight(1f),
                            onClick = { onPlayHistoryEntry(entry.entry) },
                        ) {
                            if (entry.localSong != null) {
                                SongArtworkBox(
                                    song = entry.localSong,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            } else {
                                SmartArtwork(
                                    source = entry.entry.artworkUrl,
                                    iconSize = 20.dp,
                                    maxSizePx = 144,
                                    modifier = Modifier.size(54.dp).clip(RoundedCornerShape(10.dp)),
                                )
                            }
                        }
                    }
                }
                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecentQuickPick(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    artwork: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        artwork()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle.ifBlank { "Liora" },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HistoryRecentRow(
    entry: HomeCarouselEntry.History,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(50.dp)
            .clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (entry.localSong != null) {
            SongArtworkBox(entry.localSong, Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)))
        } else {
            SmartArtwork(
                source = entry.entry.artworkUrl,
                iconSize = 20.dp,
                maxSizePx = 128,
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.entry.title, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entry.entry.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Una canción local en tarjeta grande. */
@Composable
private fun LargeRecentCard(
    song: Song,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(248.dp)
            .height(276.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        SongArtworkBox(song = song, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.54f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(14.dp),
        ) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 18.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                color = Color.White.copy(alpha = 0.82f),
                fontSize = 13.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * La tarjeta grande del Inicio: la portada ocupa todo el bloque y el título
 * se lee sobre un degradado, como el hero de la app de referencia.
 */
@Composable
private fun ProviderHeroCard(
    item: ProviderHomeItem,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .width(248.dp)
            .height(276.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
    ) {
        ProviderArtwork(
            artworkUrl = item.artworkUrl,
            iconSize = 46.dp,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.52f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.80f),
                    ),
                ),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = item.title,
                color = Color.White,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Una tarjeta cuadrada con su título y su subtítulo.
 *
 * La usan las tres secciones de carrusel: así hay un solo componente.
 */
@Composable
private fun SongSquareCard(
    song: Song,
    subtitle: String,
    onClick: () -> Unit,
    title: String = song.title,
) {
    Column(
        modifier = Modifier
            .width(138.dp)
            .clickable(onClick = onClick),
    ) {
        SongArtworkBox(
            song = song,
            modifier = Modifier
                .size(138.dp)
                .clip(RoundedCornerShape(11.dp)),
        )
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        Text(
            text = subtitle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** El título de una sección. */
@Composable
private fun SectionTitle(
    title: String,
    subtitle: String = "",
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 20.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.ExtraBold,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Una tarjeta del catálogo de YouTube Music en el Inicio. */
@Composable
private fun ProviderHomeCard(
    item: ProviderHomeItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(138.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick),
    ) {
        ProviderArtwork(
            artworkUrl = item.artworkUrl,
            iconSize = 30.dp,
            modifier = Modifier
                .size(138.dp)
                .clip(RoundedCornerShape(11.dp)),
        )
        Text(
            text = item.title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 7.dp),
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                lineHeight = 14.sp,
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
            imageVector = Icons.Default.LibraryMusic,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Liora necesita permiso para leer tu música",
            style = MaterialTheme.typography.titleMedium,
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

/**
 * La ficha de navegación del Inicio: la página de un artista o una
 * categoría de estado de ánimo, con sus estanterías y el botón de volver.
 */
@Composable
private fun ProviderBrowseScreen(
    page: ProviderBrowsePage,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenItem: (ProviderHomeItem) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),
        ) {
            // La barra queda fija; el contenido desplazable comienza debajo.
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
                                subtitle = shelf.subtitle,
                            )
                        }
                        item(key = "browse-shelf-${shelf.title}") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = shelf.items,
                                    key = { item ->
                                        "browse-${item.track?.id ?: item.collection?.id ?: item.title}"
                                    },
                                ) { item ->
                                    ProviderHomeCard(
                                        item = item,
                                        onClick = { onOpenItem(item) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // El blur cubre el borde superior, pero los controles se dibujan encima.
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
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
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = page.title,
                color = MaterialTheme.colorScheme.onBackground,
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
