package com.liora.android.ui.screens

import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.data.downloads.downloadKey
import com.liora.android.data.downloads.isMarkedDownloaded
import com.liora.android.extensions.model.ArtistPageData
import com.liora.android.extensions.model.ProviderArtist
import com.liora.android.extensions.model.ProviderCollection
import com.liora.android.extensions.model.ProviderSearchResult
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.DownloadedCheck
import com.liora.android.ui.components.LioraCircleAction
import com.liora.android.ui.components.ProviderArtwork
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.icons.LioraUiIcons

/**
 * La ficha del artista: foto grande, nombre, acciones, último lanzamiento,
 * canciones principales y una vista previa de la discografía.
 */
@Composable
internal fun ArtistProfileScreen(
    data: ArtistPageData,
    bottomPadding: Dp,
    downloading: Map<String, Float>,
    downloaded: Set<String>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenDiscography: () -> Unit,
    onOpenCollection: (ProviderCollection) -> Unit,
    onPlay: (ProviderTrack) -> Unit,
    onDownload: (ProviderTrack) -> Unit,
    onAddToQueue: (ProviderTrack) -> Unit = {},
    onPlayNext: (ProviderTrack) -> Unit = {},
    collapseConnection: NestedScrollConnection? = null,
) {
    val background = MaterialTheme.colorScheme.background
    val latest = data.releases.firstOrNull()
    val listState = rememberLazyListState()
    val topFadeAlpha by remember(listState) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else {
                val heroHeight = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == 0 }?.size?.toFloat() ?: 0f
                if (heroHeight <= 0f) 0f
                else {
                    val progress = listState.firstVisibleItemScrollOffset / heroHeight
                    ((progress - 0.55f) / 0.30f).coerceIn(0f, 1f)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .then(if (collapseConnection != null) Modifier.nestedScroll(collapseConnection) else Modifier).glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),

        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
    ) {
        item(key = "artist-hero") {
            ArtistHero(
                data = data,
                background = background,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                listState = listState,
                onBack = onBack,
                onShuffle = { data.songs.randomOrNull()?.let(onPlay) },
                onOpenDiscography = onOpenDiscography,
            )
        }

        if (data.songs.isNotEmpty()) {
            item(key = "artist-actions") {
                ArtistActions(
                    songs = data.songs,
                    liquidGlass = false,
                    backdrop = backdrop,
                    onPlay = onPlay,
                )
            }
        }

        if (latest != null) {
            item(key = "artist-latest-title") {
                ArtistSectionTitle("Último lanzamiento")
            }
            item(key = "artist-latest") {
                LatestReleaseCard(
                    collection = latest,
                    onClick = { onOpenCollection(latest) },
                )
            }
        }

        if (data.songs.isNotEmpty()) {
            item(key = "artist-songs-title") {
                ArtistSectionTitle("Canciones principales")
            }
            item(key = "artist-songs") {
                Column {
                    data.songs.take(5).forEachIndexed { index, track ->
                        ArtistSongRow(
                            index = index,
                            track = track,
                            progress = downloading[track.downloadKey()],
                            downloaded = track.isMarkedDownloaded(downloaded),
                            onClick = { onPlay(track) },
                            onDownload = { onDownload(track) },
                            onAddToQueue = { onAddToQueue(track) },
                            onPlayNext = { onPlayNext(track) },
                        )
                    }
                }
            }
        }

        if (data.releases.isNotEmpty()) {
            item(key = "artist-discography-title") {
                ArtistSectionTitle(
                    title = "Discografía",
                    action = "Ver todo",
                    onAction = onOpenDiscography,
                )
            }
            item(key = "artist-discography") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        items = data.releases.take(8),
                        key = { "artist-release-${it.providerId}-${it.id}" },
                    ) { release ->
                        ArtistReleaseCard(
                            collection = release,
                            onClick = { onOpenCollection(release) },
                        )
                    }
                }
            }
        }

        item(key = "artist-bottom") { Spacer(Modifier.height(12.dp)) }
    }
    TopFadeBlur(
        hazeState = hazeState,
        pageColor = background,
        alpha = topFadeAlpha,
        modifier = Modifier.align(Alignment.TopCenter),
    )
    }
}

@Composable
private fun ArtistHero(
    data: ArtistPageData,
    background: Color,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    listState: LazyListState,
    onBack: () -> Unit,
    onShuffle: () -> Unit,
    onOpenDiscography: () -> Unit,
) {
    val imageUrl = largeProviderArtwork(data.artist.artworkUrl, size = 1024)
    val heroBackdrop = rememberPrismalGlassLayer()
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(390.dp),
        ) {
            // La foto es la fuente del cristal; los botones quedan fuera para
            // que Prismal copie la imagen y no se copie a sí mismo.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .glassSource(
                        liquidGlass = liquidGlass,
                        backdrop = heroBackdrop,
                        hazeState = hazeState,
                        scrollableState = listState,
                    ),
            ) {
                ProviderArtwork(
                    artworkUrl = imageUrl,
                    iconSize = 72.dp,
                    maxSizePx = 1024,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.42f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    background,
                                ),
                            ),
                        ),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtistCircleButton(
                    icon = LioraIcons.Default.ArrowBack,
                    description = "Volver",
                    liquidGlass = liquidGlass,
                    backdrop = heroBackdrop,
                    onClick = onBack,
                )
                Spacer(Modifier.weight(1f))
                Box {
                    var menuOpen by remember { mutableStateOf(false) }
                    ArtistCircleButton(
                        icon = LioraIcons.Default.MoreVert,
                        description = "Más opciones",
                        liquidGlass = liquidGlass,
                        backdrop = heroBackdrop,
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        if (data.songs.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Aleatorio") },
                                onClick = {
                                    menuOpen = false
                                    onShuffle()
                                },
                            )
                        }
                        if (data.releases.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Ver discografía") },
                                onClick = {
                                    menuOpen = false
                                    onOpenDiscography()
                                },
                            )
                        }
                    }
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 2.dp),
        ) {
            Text(
                text = "ARTISTA",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = data.artist.name,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val description = data.artist.subtitle
                .substringAfter("•", data.artist.subtitle)
                .trim()
            if (description.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ArtistActions(
    songs: List<ProviderTrack>,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onPlay: (ProviderTrack) -> Unit,
) {
    var favorite by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtistCircleButton(
            icon = LioraIcons.Default.Shuffle,
            description = "Aleatorio",
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            onClick = { songs.randomOrNull()?.let(onPlay) },
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .clip(RoundedCornerShape(27.dp))
                .background(MaterialTheme.colorScheme.onSurface)
                .clickable { songs.firstOrNull()?.let(onPlay) }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Default.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Reproducir",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.surface,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(12.dp))
        ArtistCircleButton(
            icon = if (favorite) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
            description = if (favorite) "Quitar de favoritos" else "Añadir a favoritos",
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            onClick = { favorite = !favorite },
            tint = if (favorite) MaterialTheme.colorScheme.primary else null,
        )
    }
}

@Composable
private fun ArtistCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onClick: () -> Unit,
    tint: Color? = null,
) {
    LioraCircleAction(
        onClick = onClick,
        liquidGlass = liquidGlass,
        backdrop = backdrop,
        size = 52.dp,
        nonGlassBackground = Color.Black.copy(alpha = 0.30f),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint ?: Color.White,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ArtistSectionTitle(
    title: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        if (action != null && onAction != null) {
            Text(
                text = action,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun LatestReleaseCard(
    collection: ProviderCollection,
    onClick: () -> Unit,
) {
    val meta = collection.meta()
    var saved by remember(collection.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProviderArtwork(
            artworkUrl = collection.artworkUrl,
            iconSize = 26.dp,
            maxSizePx = 512,
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            val kind = listOf(meta.type, meta.year)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            if (kind.isNotBlank()) {
                Text(
                    text = kind,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = collection.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (meta.artist.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = meta.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = { saved = !saved }) {
            Icon(
                imageVector = if (saved) LioraIcons.Default.Check else LioraIcons.Default.Add,
                contentDescription = if (saved) "Quitar de la biblioteca" else "Añadir a la biblioteca",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ArtistSongRow(
    index: Int,
    track: ProviderTrack,
    progress: Float?,
    downloaded: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
) {
    var menuOpen by remember(track.id) { mutableStateOf(false) }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val currentAddToQueue by rememberUpdatedState(onAddToQueue)
    val swipeThresholdPx = with(density) { 82.dp.toPx() }
    var dragOffset by remember(track.id) { mutableFloatStateOf(0f) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = dragOffset }
            .pointerInput(track.providerId, track.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount ->
                        dragOffset = (dragOffset + amount).coerceIn(0f, swipeThresholdPx * 1.3f)
                    },
                    onDragEnd = {
                        if (dragOffset >= swipeThresholdPx) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentAddToQueue()
                        }
                        dragOffset = 0f
                    },
                    onDragCancel = { dragOffset = 0f },
                )
            }
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${index + 1}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
        )
        Spacer(Modifier.width(8.dp))
        ProviderArtwork(
            artworkUrl = track.artworkUrl,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp)),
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
                size = 20.dp,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        } else if (downloaded) {
            DownloadedCheck(
                size = 18.dp,
                modifier = Modifier.padding(horizontal = 11.dp),
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = LioraIcons.Default.MoreVert,
                    contentDescription = "Opciones de ${track.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Reproducir a continuación") },
                    leadingIcon = { Icon(LioraIcons.Default.PlayArrow, contentDescription = null) },
                    onClick = { menuOpen = false; onPlayNext() },
                )
                DropdownMenuItem(
                    text = { Text("Añadir a la cola") },
                    leadingIcon = { Icon(LioraIcons.Default.Add, contentDescription = null) },
                    onClick = { menuOpen = false; onAddToQueue() },
                )
                DropdownMenuItem(
                    text = {
                        Text(
                            when {
                                downloaded -> "Ya descargada"
                                progress != null -> "Descargando…"
                                else -> "Descargar"
                            },
                        )
                    },
                    enabled = !downloaded && progress == null,
                    leadingIcon = {
                        when {
                            downloaded -> Icon(
                                imageVector = LioraIcons.Default.Check,
                                contentDescription = null,
                            )

                            progress != null -> DownloadProgressRing(
                                progress = progress,
                                size = 18.dp,
                            )

                            else -> Icon(
                                imageVector = LioraIcons.Default.Download,
                                contentDescription = null,
                            )
                        }
                    },
                    onClick = {
                        menuOpen = false
                        onDownload()
                    },
                )
            }
        }
    }
}

@Composable
private fun ArtistReleaseCard(
    collection: ProviderCollection,
    onClick: () -> Unit,
) {
    val meta = collection.meta()
    Column(
        modifier = Modifier
            .width(132.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        ProviderArtwork(
            artworkUrl = collection.artworkUrl,
            iconSize = 26.dp,
            maxSizePx = 512,
            modifier = Modifier
                .size(132.dp)
                .clip(RoundedCornerShape(14.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = collection.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val detail = listOf(meta.type, meta.year)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ------------------------------------------------------------------ discografía

private enum class ReleaseFilter(val label: String) {
    ALL("Todo"),
    ALBUMS("Álbumes"),
    SINGLES("Sencillos y EP"),
}

/**
 * La discografía completa del artista, en una cuadrícula de dos columnas.
 *
 * Se separa de la ficha para que la lista principal no crezca sin fin; el
 * filtro deja ver solo álbumes o solo sencillos y EP.
 */
@Composable
internal fun ArtistDiscographyScreen(
    data: ArtistPageData,
    bottomPadding: Dp,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    onOpenCollection: (ProviderCollection) -> Unit,
    collapseConnection: NestedScrollConnection? = null,
) {
    var filter by remember { mutableStateOf(ReleaseFilter.ALL) }
    val albums = data.releases.filterNot { it.isSingleRelease() }
    val singles = data.releases.filter { it.isSingleRelease() }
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

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(MaterialTheme.colorScheme.background),
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().then(if (collapseConnection != null) Modifier.nestedScroll(collapseConnection) else Modifier).glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState),

            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
        ) {
            item(key = "discography-top") {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtistCircleButton(
                            icon = LioraIcons.Default.ArrowBack,
                            description = "Volver",
                            liquidGlass = false,
                            backdrop = backdrop,
                            onClick = onBack,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Discografía",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = data.artist.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ReleaseFilter.entries.forEach { option ->
                            val selected = option == filter
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                    )
                                    .clickable { filter = option }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    fontWeight = if (selected) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                )
                            }
                        }
                    }
                }
            }

            when (filter) {
            ReleaseFilter.ALL -> {
                if (albums.isNotEmpty()) {
                    item(key = "discography-albums-title") {
                        DiscographySectionTitle("Álbumes", albums.size)
                    }
                    item(key = "discography-albums") {
                        ReleaseGrid(items = albums, onOpenCollection = onOpenCollection)
                    }
                }
                if (singles.isNotEmpty()) {
                    item(key = "discography-singles-title") {
                        DiscographySectionTitle("Sencillos y EP", singles.size)
                    }
                    item(key = "discography-singles") {
                        ReleaseGrid(items = singles, onOpenCollection = onOpenCollection)
                    }
                }
                if (albums.isEmpty() && singles.isEmpty()) {
                    item(key = "discography-empty") {
                        DiscographyEmpty()
                    }
                }
            }

            ReleaseFilter.ALBUMS -> item(key = "discography-filter-albums") {
                if (albums.isEmpty()) {
                    DiscographyEmpty()
                } else {
                    ReleaseGrid(items = albums, onOpenCollection = onOpenCollection)
                }
            }

            ReleaseFilter.SINGLES -> item(key = "discography-filter-singles") {
                if (singles.isEmpty()) {
                    DiscographyEmpty()
                } else {
                    ReleaseGrid(items = singles, onOpenCollection = onOpenCollection)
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
    }
}

@Composable
private fun DiscographySectionTitle(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$count",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ReleaseGrid(
    items: List<ProviderCollection>,
    onOpenCollection: (ProviderCollection) -> Unit,
) {
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { collection ->
                    ReleaseGridCard(
                        collection = collection,
                        onClick = { onOpenCollection(collection) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ReleaseGridCard(
    collection: ProviderCollection,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val meta = collection.meta()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        ProviderArtwork(
            artworkUrl = collection.artworkUrl,
            iconSize = 30.dp,
            maxSizePx = 512,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp)),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = collection.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val detail = listOf(meta.type, meta.year)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DiscographyEmpty() {
    Text(
        text = "No hay lanzamientos para este filtro.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
    )
}
