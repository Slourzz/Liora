package com.liora.android.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.icons.LioraUiIcons
import com.liora.android.ui.player.LioraMenuPopover
import com.liora.android.ui.screens.ProviderArtworkLoader
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Immutable
private data class ProviderGlassPalette(
    val label: Color = Color.White.copy(alpha = 0.96f),
    val secondaryLabel: Color = Color.White.copy(alpha = 0.64f),
    val separator: Color = Color.White.copy(alpha = 0.12f),
    val pressed: Color = Color.White.copy(alpha = 0.12f),
    val liked: Color = Color(0xFFFF4D79),
)

private data class ProviderPixelItemData(
    val icon: ImageVector,
    val label: String,
    val description: String? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@Composable
fun ProviderTrackOptionsSheet(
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
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    expanded: Boolean = true,
    anchorBoundsInWindow: Rect? = null,
    modifier: Modifier = Modifier,
) {
    LioraOverlayPortal {
    if (themesEnabled) {
        PixelProviderOptionsSheet(
            expanded = expanded,
            track = track,
            isLiked = isLiked,
            likeBusy = likeBusy,
            downloaded = downloaded,
            downloadProgress = downloadProgress,
            canOpenAlbum = canOpenAlbum,
            onDismiss = onDismiss,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            onAddToQueue = onAddToQueue,
            onPlayNext = onPlayNext,
            onAddToPlaylist = onAddToPlaylist,
            onToggleLike = onToggleLike,
            onDownload = onDownload,
            modifier = modifier,
        )
    } else {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBoundsInWindow,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = 264.dp,
            modifier = modifier,
        ) {
            GlassProviderOptionsMenu(
                track = track,
                isLiked = isLiked,
                likeBusy = likeBusy,
                downloaded = downloaded,
                downloadProgress = downloadProgress,
                canOpenAlbum = canOpenAlbum,
                onDismiss = onDismiss,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onAddToQueue = onAddToQueue,
                onPlayNext = onPlayNext,
                onAddToPlaylist = onAddToPlaylist,
                onToggleLike = onToggleLike,
                onDownload = onDownload,
            )
        }
    }
    }
}

@Composable
private fun GlassProviderOptionsMenu(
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
    val palette = remember { ProviderGlassPalette() }
    val subtitle = remember(track.artist, track.album) {
        listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · ")
    }
    val downloadLabel = when {
        downloaded -> "Descargada"
        downloadProgress != null -> "Bajando…"
        else -> "Descargar"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        // Cabecera compacta
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProviderArtwork(
                artworkUrl = track.artworkUrl,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp)),
                iconSize = 18.dp,
                maxSizePx = 128,
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = palette.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        color = palette.secondaryLabel,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Fila de acciones rápidas (mismo estilo transparente que GlassQuickActionTile)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ProviderGlassQuickTile(
                icon = if (isLiked) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
                label = "Me gusta",
                tint = if (isLiked) palette.liked else null,
                enabled = !likeBusy,
                palette = palette,
                onClick = onToggleLike,
            )
            ProviderGlassQuickTile(
                icon = LioraIcons.Rounded.QueuePlayNext,
                label = "Siguiente",
                palette = palette,
                onClick = { onDismiss(); onPlayNext() },
            )
            ProviderGlassQuickTile(
                icon = if (downloaded) LioraIcons.Rounded.Check else LioraIcons.Rounded.Download,
                label = downloadLabel,
                enabled = !downloaded && downloadProgress == null,
                palette = palette,
                onClick = { onDismiss(); onDownload() },
            )
        }

        ProviderGlassSeparator(palette)
        ProviderGlassRow(
            icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
            label = "Agregar a playlist",
            palette = palette,
            onClick = { onDismiss(); onAddToPlaylist() },
        )
        ProviderGlassRow(
            icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
            label = "Agregar a la cola",
            palette = palette,
            onClick = { onDismiss(); onAddToQueue() },
        )

        if (canOpenAlbum || track.artist.isNotBlank()) {
            ProviderGlassSeparator(palette)
            if (canOpenAlbum) {
                ProviderGlassRow(
                    icon = LioraIcons.Rounded.Album,
                    label = "Ir al álbum",
                    description = track.album.takeIf { it.isNotBlank() },
                    palette = palette,
                    onClick = { onDismiss(); onOpenAlbum() },
                )
            }
            if (track.artist.isNotBlank()) {
                ProviderGlassRow(
                    icon = LioraIcons.Rounded.Person,
                    label = "Ir al artista",
                    description = track.artist,
                    palette = palette,
                    onClick = { onDismiss(); onOpenArtist() },
                )
            }
        }
    }
}

@Composable
private fun PixelProviderOptionsSheet(
    expanded: Boolean,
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
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelProviderDrag",
    )

    LaunchedEffect(expanded) { if (!expanded) dragOffsetPx = 0f }
    BackHandler(enabled = expanded, onBack = onDismiss)

    val subtitle = remember(track.artist, track.album) {
        listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Canción" }
    }
    val downloadLabel = when {
        downloaded -> "Descargada"
        downloadProgress != null -> "Bajando…"
        else -> "Descargar"
    }

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .pointerInput(expanded) {
                        awaitPointerEventScope {
                            while (true) { awaitPointerEvent().changes.forEach { it.consume() } }
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                            initialOffsetY = { it },
                        ),
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            targetOffsetY = { it },
                        ),
                    )
                    .offset { IntOffset(0, animatedDragOffset.roundToInt()) }
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(scheme.surfaceContainerLow)
                    .pointerInput(Unit) {},
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(expanded) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { change, amount ->
                                        dragOffsetPx = (dragOffsetPx + amount).coerceAtLeast(0f)
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (dragOffsetPx >= dragThresholdPx) onDismiss() else dragOffsetPx = 0f
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(scheme.onSurfaceVariant.copy(alpha = 0.38f)),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ProviderArtwork(
                                artworkUrl = track.artworkUrl,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                iconSize = 22.dp,
                                maxSizePx = 128,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    color = scheme.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = subtitle,
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 460.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Fila de acciones rápidas idéntica a PixelPlayerOptionsSheet
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProviderPixelQuickCard(
                                icon = if (isLiked) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
                                label = "Me gusta",
                                active = isLiked,
                                enabled = !likeBusy,
                                onClick = onToggleLike,
                            )
                            ProviderPixelQuickCard(
                                icon = LioraIcons.Rounded.QueuePlayNext,
                                label = "Siguiente",
                                active = false,
                                onClick = { onDismiss(); onPlayNext() },
                            )
                            ProviderPixelQuickCard(
                                icon = if (downloaded) LioraIcons.Rounded.Check else LioraIcons.Rounded.Download,
                                label = downloadLabel,
                                active = downloaded,
                                enabled = !downloaded && downloadProgress == null,
                                onClick = { onDismiss(); onDownload() },
                            )
                        }

                        ProviderPixelMenuGroup(
                            items = listOf(
                                ProviderPixelItemData(
                                    icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
                                    label = "Agregar a playlist",
                                    onClick = { onDismiss(); onAddToPlaylist() },
                                ),
                                ProviderPixelItemData(
                                    icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                                    label = "Agregar a la cola",
                                    onClick = { onDismiss(); onAddToQueue() },
                                ),
                            ),
                        )

                        val navItems = buildList {
                            if (canOpenAlbum) {
                                add(
                                    ProviderPixelItemData(
                                        icon = LioraIcons.Rounded.Album,
                                        label = "Ir al álbum",
                                        description = track.album.takeIf { it.isNotBlank() },
                                        onClick = { onDismiss(); onOpenAlbum() },
                                    ),
                                )
                            }
                            if (track.artist.isNotBlank()) {
                                add(
                                    ProviderPixelItemData(
                                        icon = LioraIcons.Rounded.Person,
                                        label = "Ir al artista",
                                        description = track.artist,
                                        onClick = { onDismiss(); onOpenArtist() },
                                    ),
                                )
                            }
                        }
                        if (navItems.isNotEmpty()) {
                            ProviderPixelMenuGroup(items = navItems)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderGlassSeparator(palette: ProviderGlassPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.separator),
        )
    }
}

@Composable
private fun RowScope.ProviderGlassQuickTile(
    icon: ImageVector,
    label: String,
    palette: ProviderGlassPalette,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val foreground = if (enabled) palette.label else palette.secondaryLabel

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) palette.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint ?: foreground,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = foreground,
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProviderGlassRow(
    icon: ImageVector,
    label: String,
    palette: ProviderGlassPalette,
    onClick: () -> Unit,
    description: String? = null,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) palette.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.label.copy(alpha = palette.label.alpha * alpha),
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                color = palette.label.copy(alpha = palette.label.alpha * alpha),
                fontSize = 16.sp,
                lineHeight = 20.sp,
                letterSpacing = (-0.3).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = palette.secondaryLabel.copy(alpha = palette.secondaryLabel.alpha * alpha),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun RowScope.ProviderPixelQuickCard(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (active) scheme.secondaryContainer else scheme.surfaceContainerHigh
    val content = if (active) scheme.onSecondaryContainer else scheme.onSurface
    val alpha = if (enabled) 1f else 0.42f

    Column(
        modifier = Modifier
            .weight(1f)
            .height(72.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = content.copy(alpha = alpha),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = content.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ProviderPixelMenuGroup(items: List<ProviderPixelItemData>) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, item ->
            val shape = when {
                items.size == 1 -> RoundedCornerShape(20.dp)
                index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                index == items.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                else -> RoundedCornerShape(6.dp)
            }
            val alpha = if (item.enabled) 1f else 0.42f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(enabled = item.enabled, onClick = item.onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = alpha),
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        color = scheme.onSurface.copy(alpha = alpha),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.description.isNullOrBlank()) {
                        Text(
                            text = item.description,
                            color = scheme.onSurfaceVariant.copy(alpha = alpha),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProviderArtwork(
    artworkUrl: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 20.dp,
    maxSizePx: Int = 256,
) {
    val context = LocalContext.current
    val tracker = LocalHomeArtworkTracker.current
    var bitmap by remember(artworkUrl, maxSizePx) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(artworkUrl, maxSizePx) { mutableStateOf(!artworkUrl.isNullOrBlank()) }

    LaunchedEffect(artworkUrl, maxSizePx, tracker) {
        val key = artworkUrl?.takeIf(String::isNotBlank)?.let { "provider:$it@$maxSizePx" }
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
            image != null -> Image(bitmap = image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            loading -> Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest).shimmerWhileWorking(durationMs = 1200, baseAlpha = 1f))
            else -> Icon(imageVector = LioraIcons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(iconSize))
        }
    }
}