package com.liora.android.ui.screens

import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.ui.components.LioraMenuHeader
import com.liora.android.ui.components.LioraMenuHost
import com.liora.android.ui.components.LioraMenuQuickAction
import com.liora.android.ui.components.LioraMenuRole
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderCollectionKind
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.DownloadedCheck
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.LioraGlassMenu
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import com.liora.android.extensions.model.asSong
import com.liora.android.ui.components.LioraGlassMenuDivider
import com.liora.android.ui.components.LioraGlassMenuItem
import com.liora.android.ui.components.PlaylistAutoArtwork
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.SmartArtworkLoader
import com.liora.android.ui.components.QueueSwipeBox
import com.liora.android.ui.components.softerQueueSwipeBandColor
import com.liora.android.ui.components.rememberSongArtwork
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.components.lioraMenuAnchor
import com.liora.android.ui.components.prismalButtonPress
import com.liora.android.ui.components.prismalButtonScale
import com.liora.android.ui.components.rememberPrismalButtonPhysics
import com.liora.android.ui.theme.isDark
import com.liora.android.ui.viewmodel.ProviderCollectionPage
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.liora.android.ui.components.LioraImportPlaylistIcon
import com.liora.android.ui.components.LioraAddToQueueIcon
import com.liora.android.ui.components.LioraCircleDownloadIcon
import com.liora.android.ui.components.LioraEditSquareIcon
import com.liora.android.ui.components.LioraPlayNextQueueIcon
import com.liora.android.ui.components.LioraTrashBinIcon
import com.liora.android.ui.components.ProviderCollectionOptionsGlassMenu
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.icons.LioraTransportIcons

@Composable
internal fun ProviderCollectionScreen(
    page: ProviderCollectionPage,
    bottomPadding: Dp,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onDownloadCollection: () -> Unit,
    onAddToQueue: (ProviderTrack) -> Unit = {},
    onPlayNext: (ProviderTrack) -> Unit = {},
    onSwipeToLike: (ProviderTrack) -> Unit = {},
    onImportPlaylist: (() -> Unit)? = null,
    onEditCollection: ((title: String, description: String, coverPath: String?, tracks: List<ProviderTrack>) -> Unit)? = null,
    onDeleteCollection: (() -> Unit)? = null,
    collapseConnection: NestedScrollConnection = remember { object : NestedScrollConnection {} },
) {
    val collection = page.collection
    val meta = collection.meta()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    var editedTitle by remember(collection.id, collection.title) { mutableStateOf(collection.title) }
    var editedDescription by remember(collection.id) { mutableStateOf("") }
    var editedCoverPath by remember(collection.id) { mutableStateOf<String?>(null) }
    var editedTracks by remember(collection.id, page.tracks) { mutableStateOf(page.tracks) }
    var editSheetOpen by remember { mutableStateOf(false) }
    val usePixelTheme = LioraPrefs(LocalContext.current).themesEnabled
    var confirmDeleteCollection by remember { mutableStateOf(false) }

    val isSpotify = collection.providerId == "spotify"
    val baseCoverUrl = if (isSpotify) {
        collection.artworkUrl?.takeIf { it.isNotBlank() }
    } else {
        largeProviderArtwork(collection.artworkUrl, size = 1024)
    }
    val activeCoverSource = editedCoverPath?.takeIf { it.isNotBlank() } ?: baseCoverUrl

    var accent by remember(activeCoverSource) { mutableStateOf<Color?>(null) }
    var isLightCover by remember(activeCoverSource) { mutableStateOf(false) }

    var neutralStrength by remember(activeCoverSource) { mutableStateOf(0f) }
    var ambientBlur by remember(activeCoverSource) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(activeCoverSource) {
        accent = null
        isLightCover = false
        neutralStrength = 0f
        ambientBlur = null
        if (activeCoverSource == null) return@LaunchedEffect
        val analysis: PlaylistBackdropSample? = withContext(Dispatchers.IO) {
            runCatching {
                val bitmap = SmartArtworkLoader.load(context, activeCoverSource, 512) ?: return@runCatching null
                samplePlaylistBackdrop(bitmap)
            }.getOrNull()
        }
        if (analysis != null) {
            accent = analysis.accentColor
            isLightCover = analysis.isLightCover
            neutralStrength = analysis.neutralStrength
            ambientBlur = analysis.ambientBlur
        }
    }

    val isPlaylist = collection.kind == ProviderCollectionKind.PLAYLIST
    val isLikedSongs = collection.id.equals("VLLM", ignoreCase = true) ||
            (isSpotify && collection.id.equals("liked", ignoreCase = true))
    val canEditPlaylist = isPlaylist && !isLikedSongs && !isSpotify

    val scheme = MaterialTheme.colorScheme
    val base = accent ?: if (isLikedSongs) {
        Color(0xFFB33380)
    } else {
        scheme.primary
    }

    val dark = scheme.isDark
    val gradient = computeVividPlaylistGradient(accent ?: base, isLightCover, dark, neutralStrength)
    val top by animateColorAsState(gradient.topColor, label = "collection-top")
    val middle by animateColorAsState(gradient.middleColor, label = "collection-middle")
    val bottom by animateColorAsState(gradient.bottomColor, label = "collection-bottom")
    val playlistBackground = middle

    val minutes = ((editedTracks.sumOf { it.durationMs } + 59_999L) / 60_000L).toInt()
    val metadata = buildList {
        if (meta.type.isNotBlank()) add(meta.type)
        if (meta.year.isNotBlank()) add(meta.year)
        if (!page.loading && editedTracks.isNotEmpty()) {
            add(if (editedTracks.size == 1) "1 Pista" else "${editedTracks.size} Pistas")
            if (minutes > 0) add("$minutes min")
        }
    }.joinToString(" · ")

    val albumArtist = meta.artist.ifBlank {
        editedTracks.firstOrNull()?.artist.orEmpty()
    }

    val creatorLabel = remember(meta.artist, collection.subtitle) {
        val fromMeta = meta.artist.trim().takeIf {
            it.isNotBlank() &&
                    !it.equals("Playlist", ignoreCase = true) &&
                    !it.equals("Lista", ignoreCase = true)
        }
        if (fromMeta != null) {
            fromMeta
        } else {
            collection.subtitle
                .split("·", "•")
                .map { it.trim() }
                .firstOrNull { part ->
                    part.isNotBlank() &&
                            !part.equals("Playlist", ignoreCase = true) &&
                            !part.equals("Lista", ignoreCase = true) &&
                            !part.endsWith("pistas", ignoreCase = true) &&
                            !part.endsWith("pista", ignoreCase = true) &&
                            !part.endsWith("canciones", ignoreCase = true) &&
                            !part.endsWith("canción", ignoreCase = true) &&
                            !part.all(Char::isDigit)
                }
                ?: "YouTube Music"
        }
    }

    var sortName by rememberSaveable(collection.id) {
        mutableStateOf(PlaylistSortMode.DEFAULT.name)
    }
    val sortMode = PlaylistSortMode.valueOf(sortName)
    val visibleTracks = remember(editedTracks, sortMode, isPlaylist) {
        if (isPlaylist) sortMode.applyToProvider(editedTracks) else editedTracks
    }
    var sortOpen by remember { mutableStateOf(false) }
    var optionsOpen by remember { mutableStateOf(false) }
    var sortAnchor by remember { mutableStateOf(Rect.Zero) }
    var optionsAnchor by remember { mutableStateOf(Rect.Zero) }

    val countLabel = if (visibleTracks.size == 1) "1 pista" else "${visibleTracks.size} pistas"
    val playlistSubtitle = if (!page.loading && visibleTracks.isNotEmpty()) {
        "$creatorLabel • $countLabel"
    } else {
        creatorLabel
    }

    val topFadeAlpha by remember(listState, isPlaylist) {
        derivedStateOf {
            if (!isPlaylist) 1f
            else if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 520f).coerceIn(0f, 1f)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState, scrollableState = listState)
                .background(Brush.verticalGradient(listOf(top, middle, bottom))),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(collapseConnection)
                    .then(if (isPlaylist) Modifier else Modifier.statusBarsPadding()),
                contentPadding = PaddingValues(
                    top = if (isPlaylist) 0.dp else 64.dp,
                    bottom = bottomPadding + 28.dp,
                ),
            ) {
                item(
                    key = "collection-header",
                    contentType = if (isPlaylist) "playlist_hero" else "album_header",
                ) {
                    if (isPlaylist) {
                        val onShuffleClick = remember(visibleTracks) {
                            { visibleTracks.randomOrNull()?.let(onPlay) ?: Unit }
                        }
                        val onPlayFirstClick = remember(visibleTracks) {
                            { visibleTracks.firstOrNull()?.let(onPlay) ?: Unit }
                        }
                        RemotePlaylistHero(
                            collection = collection,
                            coverSource = activeCoverSource,
                            title = editedTitle,
                            subtitle = playlistSubtitle,
                            description = editedDescription,
                            pageBackground = playlistBackground,
                            isLightCover = isLightCover,
                        ambientBlur = ambientBlur,
                            tracks = visibleTracks,
                            downloading = downloading,
                            downloaded = downloaded,
                            onShuffle = onShuffleClick,
                            onPlay = onPlayFirstClick,
                            onDownloadCollection = onDownloadCollection,
                        )
                    } else {
                        CollectionHeader(
                            collection = collection,
                            coverUrl = activeCoverSource,
                            artist = albumArtist,
                            metadata = metadata,
                            tracks = editedTracks,
                            downloading = downloading,
                            downloaded = downloaded,
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            onPlay = onPlay,
                            onDownload = onDownload,
                            onDownloadCollection = onDownloadCollection,
                        )
                    }
                }

                when {
                    page.loading -> item(
                        key = "collection-loading",
                        contentType = "loading_state",
                    ) {
                        CollectionLoading(isPlaylist = isPlaylist)
                    }

                    page.error != null -> item(
                        key = "collection-error",
                        contentType = "error_state",
                    ) {
                        CollectionError(
                            message = page.error,
                            isPlaylist = isPlaylist,
                            onRetry = onRetry,
                        )
                    }

                    isPlaylist -> itemsIndexed(
                        items = visibleTracks,
                        key = { idx, track -> "remote-playlist-${track.providerId}-${track.id}-${track.remoteSetVideoId ?: idx}" },
                        contentType = { _, _ -> "remote_playlist_track" },
                    ) { index, track ->
                        val onTrackPlay = remember(track.id) { { onPlay(track) } }
                        val onTrackDownload = remember(track.id) { { onDownload(track) } }
                        val onTrackQueue = remember(track.id) { { onAddToQueue(track) } }
                        val onTrackNext = remember(track.id) { { onPlayNext(track) } }
                        val onTrackLike = remember(track.id, isLikedSongs) {
                            if (isLikedSongs) null else ({ onSwipeToLike(track) })
                        }

                        RemotePlaylistCleanTrackRow(
                            track = track,
                            artworkFallback = activeCoverSource,
                            progress = downloading[track.downloadKey()],
                            downloaded = track.isMarkedDownloaded(downloaded),
                            showDivider = index < visibleTracks.lastIndex,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            liquidGlass = liquidGlass,
                            themesEnabled = usePixelTheme,
                            isLightCover = isLightCover,
                            bandColor = softerQueueSwipeBandColor(playlistBackground),
                            onPlay = onTrackPlay,
                            onDownload = onTrackDownload,
                            onAddToQueue = onTrackQueue,
                            onPlayNext = onTrackNext,
                            onSwipeToLike = onTrackLike,
                        )
                    }

                    else -> itemsIndexed(
                        items = visibleTracks,
                        key = { _, track -> "collection-${track.providerId}-${track.id}" },
                        contentType = { _, _ -> "collection_track" },
                    ) { index, track ->
                        val onTrackPlay = remember(track.id) { { onPlay(track) } }
                        val onTrackDownload = remember(track.id) { { onDownload(track) } }
                        val onTrackQueue = remember(track.id) { { onAddToQueue(track) } }
                        val onTrackNext = remember(track.id) { { onPlayNext(track) } }
                        val onTrackLike = remember(track.id, isLikedSongs) {
                            if (isLikedSongs) null else ({ onSwipeToLike(track) })
                        }

                        CollectionTrackRow(
                            index = index,
                            track = track,
                            artworkFallback = activeCoverSource,
                            progress = downloading[track.downloadKey()],
                            downloaded = track.isMarkedDownloaded(downloaded),
                            backdrop = backdrop,
                            hazeState = hazeState,
                            liquidGlass = liquidGlass,
                            themesEnabled = usePixelTheme,
                            bandColor = softerQueueSwipeBandColor(middle),
                            onPlay = onTrackPlay,
                            onDownload = onTrackDownload,
                            onAddToQueue = onTrackQueue,
                            onPlayNext = onTrackNext,
                            onSwipeToLike = onTrackLike,
                        )
                    }
                }

                item(key = "collection-bottom", contentType = "bottom_spacer") {
                    Spacer(Modifier.height(12.dp))
                }
            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = if (isPlaylist) playlistBackground else top,
            alpha = topFadeAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (isPlaylist) {
            PlaylistAdaptiveTopBar(
                isLightCover = isLightCover,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                showEdit = canEditPlaylist,
                onBack = onBack,
                onEdit = { editSheetOpen = true },
                onFilterBoundsChanged = { sortAnchor = it },
                onOptionsBoundsChanged = { optionsAnchor = it },
                onOpenFilter = { sortOpen = true },
                onOpenOptions = { optionsOpen = true },
                modifier = Modifier.align(Alignment.TopCenter),
            )
        } else {
            LibraryBackBar(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onBack = onBack,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }
    }

    if (isPlaylist) {
        ProviderCollectionOptionsGlassMenu(
            expanded = optionsOpen,
            onDismissRequest = { optionsOpen = false },
            anchorBounds = optionsAnchor,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            themesEnabled = usePixelTheme,
            isLightCover = isLightCover,
            playlistTitle = editedTitle,
            playlistCoverUrl = activeCoverSource,
            canEditPlaylist = canEditPlaylist,
            onDownloadCollection = onDownloadCollection,
            onImportPlaylist = onImportPlaylist,
            onDeleteCollection = onDeleteCollection?.let { { confirmDeleteCollection = true } },
        )

        // Mismo popover de ordenación que en las playlists de Liora, con las
        // tres opciones (predeterminado, A-Z y Z-A). Aplica a las listas de
        // proveedor: Me gusta de YouTube Music y playlists de Spotify.
        PlaylistFilterGlassMenu(
            expanded = sortOpen,
            onDismissRequest = { sortOpen = false },
            anchorBounds = sortAnchor,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            themesEnabled = usePixelTheme,
            sortMode = sortMode,
            showAddedDate = false,
            playlistTitle = editedTitle,
            accentColor = base,
            onSelectSortMode = { sortName = it.name },
        )
    }

    if (confirmDeleteCollection && canEditPlaylist && onDeleteCollection != null) {
        if (usePixelTheme) {
            AlertDialog(
                onDismissRequest = { confirmDeleteCollection = false },
                shape = RoundedCornerShape(28.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 0.dp,
                icon = {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = LioraIcons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                title = {
                    Text(
                        text = "¿Eliminar «$editedTitle»?",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                },
                text = {
                    Text(
                        text = "Se quitará de YouTube Music y de Liora.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            confirmDeleteCollection = false
                            onDeleteCollection()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Eliminar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteCollection = false }) {
                        Text("Cancelar", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
            )
        } else {
            GlassStackedConfirmDialog(
                title = "¿Eliminar «$editedTitle»?",
                message = "Se quitará de YouTube Music y de Liora.",
                confirmLabel = "ELIMINAR PLAYLIST",
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                onDismiss = { confirmDeleteCollection = false },
                onConfirm = {
                    confirmDeleteCollection = false
                    onDeleteCollection()
                },
            )
        }
    }

    if (editSheetOpen && canEditPlaylist) {
        PlaylistEditBottomSheet(
            collection = collection.copy(title = editedTitle),
            tracks = editedTracks,
            initialDescription = editedDescription,
            initialCoverPath = editedCoverPath,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            onDismiss = { editSheetOpen = false },
            onSave = { newTitle, newDescription, newCoverPath, updatedTracks ->
                editSheetOpen = false
                editedTitle = newTitle
                editedDescription = newDescription
                editedCoverPath = newCoverPath
                editedTracks = updatedTracks
                onEditCollection?.invoke(newTitle, newDescription, newCoverPath, updatedTracks)
            },
        )
    }
}

@Composable
private fun RemotePlaylistHero(
    collection: ProviderCollection,
    coverSource: String?,
    title: String,
    subtitle: String,
    description: String,
    pageBackground: Color,
    isLightCover: Boolean,
    ambientBlur: ImageBitmap? = null,
    tracks: List<ProviderTrack>,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    onDownloadCollection: () -> Unit,
) {

    var bioExpanded by remember(collection.id) { mutableStateOf(false) }
    val downloadStats by remember(tracks, downloading, downloaded) {
        derivedStateOf {
            val all = tracks.isNotEmpty() && tracks.all { it.isMarkedDownloaded(downloaded) }
            val isActive = tracks.any { downloading.containsKey(it.downloadKey()) }
            val avg = if (tracks.isEmpty()) {
                0f
            } else {
                tracks.map { track ->
                    downloading[track.downloadKey()]
                        ?: if (track.isMarkedDownloaded(downloaded)) 1f else 0f
                }.average().toFloat()
            }
            Triple(all, isActive, avg)
        }
    }
    val (allDownloaded, active, overall) = downloadStats
    val likedSongs = (collection.id.equals("VLLM", ignoreCase = true) ||
            (collection.providerId == "spotify" && collection.id.equals("liked", ignoreCase = true))) &&
            coverSource.isNullOrBlank()

    val sideButtonGlassTint = if (isLightCover) {
        Color.White.copy(alpha = 0.22f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val sideButtonRim = Brush.verticalGradient(
        listOf(
            Color.White.copy(alpha = if (isLightCover) 0.48f else 0.36f),
            Color.White.copy(alpha = if (isLightCover) 0.14f else 0.10f),
            Color.White.copy(alpha = if (isLightCover) 0.34f else 0.24f),
        ),
    )
    val playInkTint = lerp(pageBackground, Color.Black, 0.42f)
    val playIconTint = playInkTint
    val playLabelTint = playInkTint
    val descriptionText = description.trim()
    val shufflePhysics = rememberPrismalButtonPhysics()
    val downloadPhysics = rememberPrismalButtonPhysics()

    Box(modifier = Modifier.fillMaxWidth()) {
        if (ambientBlur != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black,
                                0.50f to Color.Black.copy(alpha = 0.88f),
                                0.78f to Color.Black.copy(alpha = 0.44f),
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                Image(
                    bitmap = ambientBlur,
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.52f to Color.Black.copy(alpha = 0.12f),
                                0.85f to Color.Black.copy(alpha = 0.24f),
                                1.0f to Color.Black.copy(alpha = 0.30f),
                            ),
                        ),
                )
            }
        }
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.90f),
        ) {
            val autoCoverUrls = tracks.map { it.artworkUrl }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0.0f to Color.Black,
                                0.30f to Color.Black,
                                0.56f to Color.Black.copy(alpha = 0.60f),
                                0.78f to Color.Black.copy(alpha = 0.18f),
                                0.94f to Color.Transparent,
                                1.0f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                if (likedSongs) {
                    LikedSongsArtwork(
                        modifier = Modifier.matchParentSize(),
                        spotify = collection.providerId == "spotify",
                    )
                } else if (coverSource.isNullOrBlank() &&
                    autoCoverUrls.any { !it.isNullOrBlank() }
                ) {
                    PlaylistAutoArtwork(
                        artworkUrls = autoCoverUrls,
                        maxSizePx = 1280,
                        iconSize = 96.dp,
                        cornerRadius = 0.dp,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    SmartArtwork(
                        source = coverSource,
                        maxSizePx = 1280,
                        iconSize = 96.dp,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = title,
                    fontSize = 26.sp,
                    lineHeight = 31.sp,
                    letterSpacing = (-0.3).sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = lerp(pageBackground, Color.White, 0.72f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        ) {
            Box(
                modifier = Modifier
                    .prismalButtonScale(shufflePhysics, pressLift = 3.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(sideButtonGlassTint)
                    .border(0.5.dp, sideButtonRim, CircleShape)
                    .prismalButtonPress(shufflePhysics)
                    .clickable(enabled = tracks.isNotEmpty(), onClick = onShuffle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LioraTransportIcons.Shuffle,
                    contentDescription = "Reproducir en aleatorio",
                    tint = Color.White,
                    modifier = Modifier.size(21.dp),
                )
            }

                        Box(
                modifier = Modifier
                    .height(52.dp)
                    .widthIn(min = 192.dp)
                    .clip(CircleShape)
                    .clickable(enabled = tracks.isNotEmpty(), onClick = onPlay),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(Color.White),
                    )
                    Row(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Row(
                            modifier = Modifier.graphicsLayer(blendMode = BlendMode.DstOut),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Default.PlayArrow,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Reproducir",
                                fontSize = 16.sp,
                                color = Color.Black,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Clip,
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .prismalButtonScale(downloadPhysics, pressLift = 3.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(sideButtonGlassTint)
                    .border(0.5.dp, sideButtonRim, CircleShape)
                    .prismalButtonPress(downloadPhysics)
                    .clickable(enabled = tracks.isNotEmpty(), onClick = onDownloadCollection),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    active -> DownloadProgressRing(
                        progress = overall,
                        size = 22.dp,
                        color = Color.White,
                    )
                    allDownloaded -> Icon(
                        imageVector = LioraIcons.Default.Check,
                        contentDescription = "Descargadas",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                    else -> Icon(
                        imageVector = LioraIcons.Default.ArrowDownward,
                        contentDescription = "Descargar todo",
                        tint = Color.White,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        if (descriptionText.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            PlaylistExpandableBio(
                text = descriptionText,
                expanded = bioExpanded,
                tintBase = pageBackground,
                onToggle = { bioExpanded = !bioExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                thickness = 0.5.dp,
                color = lerp(pageBackground, Color.White, 0.16f),
            )
            Spacer(Modifier.height(4.dp))
        }

        Spacer(Modifier.height(10.dp))
    }
    }
}

@Composable
private fun RemotePlaylistCleanTrackRow(
    track: ProviderTrack,
    artworkFallback: String?,
    progress: Float?,
    downloaded: Boolean,
    showDivider: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    isLightCover: Boolean,
    bandColor: Color,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onSwipeToLike: (() -> Unit)?,
) {
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    var menuAnchor by remember(track.id) { mutableStateOf(Rect.Zero) }

    QueueSwipeBox(
        key = track.providerId to track.id,
        onAddToQueue = onAddToQueue,
        onSwipeToLike = onSwipeToLike,
        bandColor = bandColor,
    ) { swipeModifier ->
        Column(
            modifier = swipeModifier
                .clickable(onClick = onPlay)
                .padding(start = 20.dp, end = 4.dp),
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val song = remember(track.id) { track.asSong() }
            val songBitmap = rememberSongArtwork(song, 192)

            if (songBitmap != null) {
                Image(
                    bitmap = songBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            } else {
                SmartArtwork(
                    source = track.artworkUrl?.takeIf(String::isNotBlank) ?: artworkFallback,
                    maxSizePx = 192,
                    iconSize = 22.dp,
                    modifier = Modifier
                        .size(50.dp)
                        .clip(RoundedCornerShape(6.dp)),
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (track.artist.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.58f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            when {
                progress != null -> DownloadProgressRing(
                    progress = progress,
                    size = 18.dp,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                downloaded -> Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.70f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Default.ArrowDownward,
                        contentDescription = "Descargada",
                        tint = Color.Black.copy(alpha = 0.78f),
                        modifier = Modifier.size(11.dp),
                    )
                }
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
                    contentDescription = "Opciones de ${track.title}",
                    tint = Color.White.copy(alpha = 0.64f),
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 64.dp, end = 12.dp),
                thickness = 0.5.dp,
                color = Color.White.copy(alpha = 0.16f),
            )
        }
        }
    }

    ProviderPlaylistTrackMenu(
        expanded = menuOpen,
        onDismissRequest = { menuOpen = false },
        anchorBounds = menuAnchor,
        backdrop = backdrop,
        hazeState = hazeState,
        liquidGlass = liquidGlass,
        themesEnabled = themesEnabled,
        trackTitle = track.title,
        trackArtist = track.artist,
        trackArtworkUrl = track.artworkUrl ?: artworkFallback,
        isLightCover = isLightCover,
        downloaded = downloaded,
        progress = progress,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onDownload = onDownload,
    )
}

@Composable
private fun CollectionHeader(
    collection: ProviderCollection,
    coverUrl: String?,
    artist: String,
    metadata: String,
    tracks: List<ProviderTrack>,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onDownloadCollection: () -> Unit,
) {
    val isLikedSongsHeader = collection.id.equals("VLLM", ignoreCase = true) ||
            (collection.providerId.equals("spotify", ignoreCase = true) &&
                    collection.id.equals("liked", ignoreCase = true))
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (isLikedSongsHeader && coverUrl.isNullOrBlank()) {
                LikedSongsArtwork(
                    spotify = collection.providerId.equals("spotify", ignoreCase = true),
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .aspectRatio(1f)
                        .shadow(28.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                )
            } else {
                SmartArtwork(
                    source = coverUrl,
                    iconSize = 72.dp,
                    maxSizePx = 1024,
                    modifier = Modifier
                        .fillMaxWidth(0.80f)
                        .aspectRatio(1f)
                        .shadow(28.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(22.dp),
                        ),
                )
            }
        }

        Text(
            text = collection.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 28.dp, end = 28.dp, top = 22.dp),
        )

        if (artist.isNotBlank()) {
            Text(
                text = artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, top = 5.dp),
            )
        }

        if (metadata.isNotBlank()) {
            Text(
                text = metadata,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 28.dp, end = 28.dp, top = 6.dp),
            )
        }

        CollectionActions(
            tracks = tracks,
            downloading = downloading,
            downloaded = downloaded,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            onPlay = onPlay,
            onDownload = onDownload,
            onDownloadCollection = onDownloadCollection,
        )
    }
}

@Composable
private fun CollectionActions(
    tracks: List<ProviderTrack>,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onDownloadCollection: () -> Unit,
) {
    val downloadStats by remember(tracks, downloading, downloaded) {
        derivedStateOf {
            val all = tracks.isNotEmpty() && tracks.all { it.isMarkedDownloaded(downloaded) }
            val isActive = tracks.any { downloading.containsKey(it.downloadKey()) }
            val avg = if (tracks.isEmpty()) {
                0f
            } else {
                tracks.map { track ->
                    downloading[track.downloadKey()]
                        ?: if (track.isMarkedDownloaded(downloaded)) 1f else 0f
                }.average().toFloat()
            }
            Triple(all, isActive, avg)
        }
    }
    val (allDownloaded, active, overall) = downloadStats

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
    ) {
        CollectionCircleButton(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            nonGlassBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
            nonGlassBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            onClick = { tracks.randomOrNull()?.let(onPlay) },
        ) {
            Icon(
                imageVector = LioraIcons.Default.Shuffle,
                contentDescription = "Reproducir en aleatorio",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }

        Row(
            modifier = Modifier
                .height(56.dp)
                .widthIn(min = 158.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.onSurface)
                .clickable { tracks.firstOrNull()?.let(onPlay) }
                .padding(horizontal = 26.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Reproducir",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.surface,
                fontWeight = FontWeight.Bold,
            )
        }

        CollectionCircleButton(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            nonGlassBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.34f),
            nonGlassBorder = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            onClick = onDownloadCollection,
        ) {
            when {
                active -> DownloadProgressRing(progress = overall, size = 24.dp)
                allDownloaded -> DownloadedCheck(
                    size = 24.dp,
                    tint = MaterialTheme.colorScheme.onSurface,
                )

                else -> Icon(
                    imageVector = LioraIcons.Default.Download,
                    contentDescription = "Descargar el álbum",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun CollectionCircleButton(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    nonGlassBackground: Color,
    nonGlassBorder: Color? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    LioraCircleAction(
        onClick = onClick,
        liquidGlass = false,
        backdrop = backdrop,
        size = 56.dp,
        nonGlassBackground = nonGlassBackground,
        nonGlassBorder = nonGlassBorder,
        content = content,
    )
}

@Composable
private fun CollectionTrackRow(
    index: Int,
    track: ProviderTrack,
    artworkFallback: String?,
    progress: Float?,
    downloaded: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    bandColor: Color,
    onPlay: () -> Unit,
    onDownload: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onSwipeToLike: (() -> Unit)?,
) {
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    var menuAnchor by remember(track.id) { mutableStateOf(Rect.Zero) }
    QueueSwipeBox(
        key = track.providerId to track.id,
        onAddToQueue = onAddToQueue,
        onSwipeToLike = onSwipeToLike,
        bandColor = bandColor,
    ) { swipeModifier ->
        Row(
            modifier = swipeModifier
                .clickable(onClick = onPlay)
                .padding(start = 24.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        SmartArtwork(
            source = track.artworkUrl?.takeIf(String::isNotBlank) ?: artworkFallback,
            maxSizePx = 256,
            iconSize = 18.dp,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.artist.isNotBlank()) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (progress != null) {
            DownloadProgressRing(
                progress = progress,
                size = 22.dp,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else if (downloaded) {
            DownloadedCheck(
                size = 20.dp,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 13.dp),
            )
        }
        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Box(modifier = Modifier.lioraMenuAnchor { menuAnchor = it }) {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = LioraIcons.Default.MoreVert,
                    contentDescription = "Opciones de ${track.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        }
    }

    LioraMenuHost(
        expanded = menuOpen,
        anchorBoundsInWindow = menuAnchor,
        onDismiss = { menuOpen = false },
        backdrop = backdrop,
        hazeState = hazeState,
        liquidGlass = liquidGlass,
        themesEnabled = themesEnabled,
        header = LioraMenuHeader(
            title = track.title,
            subtitle = track.artist.ifBlank { null },
            artworkUrl = track.artworkUrl ?: artworkFallback,
            trailingBadge = if (downloaded) "Offline" else null,
        ),
        quickActions = listOf(
            LioraMenuQuickAction(
                label = "Siguiente",
                popoverLabel = "Reproducir a continuación",
                icon = LioraIcons.Rounded.QueuePlayNext,
                role = LioraMenuRole.Accent,
                onClick = {
                    menuOpen = false
                    onPlayNext()
                },
            ),
            LioraMenuQuickAction(
                label = "En cola",
                popoverLabel = "Añadir a la cola",
                icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                onClick = {
                    menuOpen = false
                    onAddToQueue()
                },
            ),
            LioraMenuQuickAction(
                label = when {
                    downloaded -> "Descargada"
                    progress != null -> "Bajando…"
                    else -> "Descargar"
                },
                popoverLabel = when {
                    downloaded -> "Ya descargada"
                    progress != null -> "Descargando…"
                    else -> "Descargar"
                },
                role = if (downloaded) LioraMenuRole.Completed else LioraMenuRole.Default,
                enabled = !downloaded && progress == null,
                leadingIcon = { tint ->
                    when {
                        downloaded -> Icon(
                            imageVector = LioraIcons.Rounded.Check,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        progress != null -> DownloadProgressRing(
                            progress = progress,
                            size = 20.dp,
                            color = tint,
                        )
                        else -> Icon(
                            imageVector = LioraIcons.Rounded.Download,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
                onClick = {
                    menuOpen = false
                    onDownload()
                },
            ),
        ),
    )
}
@Composable
private fun CollectionLoading(isPlaylist: Boolean = false) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            strokeWidth = 2.dp,
            color = if (isPlaylist) Color.White else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = if (isPlaylist) "Cargando playlist…" else "Abriendo el álbum…",
            style = MaterialTheme.typography.bodySmall,
            color = if (isPlaylist) Color.White.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CollectionError(
    message: String,
    isPlaylist: Boolean = false,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isPlaylist) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onRetry) {
            Text(
                text = "Reintentar",
                color = if (isPlaylist) Color.White else MaterialTheme.colorScheme.primary,
            )
        }
    }
}