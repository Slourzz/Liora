package com.liora.android.ui.components

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.liora.android.data.model.Song
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.ui.player.LioraMenuPopover
import com.styropyr0.prismal.PrismalBackdrop
import kotlin.math.roundToInt
import dev.chrisbanes.haze.HazeState

/**
 * Fila de una canción del teléfono con su menú de opciones.
 *
 * Si se proporciona [onMoreClick], delega la apertura del menú al overlay unificado
 * ([LioraTrackOptionsOverlay]) en la raíz de la pantalla para soportar los 3 temas
 * (Pixel Sheet, Liquid Glass y Haze) sin recortarse dentro del LazyColumn.
 */
@Composable
fun LocalSongRow(
    song: Song,
    onClick: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    onAddToPlaylist: (Song) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    showDownloaded: Boolean = true,
    onAddToQueue: ((Song) -> Unit)? = null,
    onPlayNext: ((Song) -> Unit)? = null,
    onSwipeToLike: ((Song) -> Unit)? = null,
    onMoreClick: ((Song, Rect) -> Unit)? = null,
) {
    var menuOpen by remember(song.id) { mutableStateOf(false) }
    var menuAnchor by remember(song.id) { mutableStateOf(Rect.Zero) }

    SongRow(
        song = song,
        onClick = onClick,
        modifier = modifier,
        subtitle = subtitle,
        isCurrent = isCurrent,
        isPlaying = isPlaying,
        showDownloaded = showDownloaded,
        onSwipeToQueue = onAddToQueue?.let { add -> { add(song) } },
        onSwipeToLike = onSwipeToLike?.let { like -> { like(song) } },
        trailingContent = {
            Box(
                modifier = Modifier.lioraMenuAnchor { menuAnchor = it },
            ) {
                IconButton(
                    onClick = {
                        if (onMoreClick != null) {
                            onMoreClick(song, menuAnchor)
                        } else {
                            menuOpen = true
                        }
                    },
                ) {
                    Icon(
                        imageVector = LioraIcons.Default.MoreVert,
                        contentDescription = "Opciones de ${song.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        },
    )

    // Fallback para pantallas que aún no pasan onMoreClick
    if (onMoreClick != null) return

    val addToPlaylist: () -> Unit = {
        menuOpen = false
        onAddToPlaylist(song)
    }
    val addToQueue: () -> Unit = {
        menuOpen = false
        onAddToQueue?.invoke(song)
    }
    val playNext: () -> Unit = {
        menuOpen = false
        onPlayNext?.invoke(song)
    }

    if (liquidGlass) {
        LioraGlassMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            anchorBounds = menuAnchor,
            backdrop = backdrop,
            width = 220.dp,
        ) {
            if (onPlayNext != null) {
                LioraGlassMenuItem(
                    text = "Reproducir a continuación",
                    leadingIcon = { PlaylistAddIcon(LioraIcons.Rounded.QueuePlayNext) },
                    onClick = playNext,
                )
            }
            if (onAddToQueue != null) {
                LioraGlassMenuItem(
                    text = "Añadir a la cola",
                    leadingIcon = { PlaylistAddIcon(LioraIcons.AutoMirrored.Rounded.QueueMusic) },
                    onClick = addToQueue,
                )
            }
            LioraGlassMenuItem(
                text = "Añadir a playlist",
                leadingIcon = { PlaylistAddIcon(LioraIcons.AutoMirrored.Rounded.PlaylistAdd) },
                onClick = addToPlaylist,
            )
        }
    } else {
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
        ) {
            if (onPlayNext != null) {
                DropdownMenuItem(
                    text = { Text("Reproducir a continuación") },
                    leadingIcon = { PlaylistAddIcon(LioraIcons.Rounded.QueuePlayNext) },
                    onClick = playNext,
                )
            }
            if (onAddToQueue != null) {
                DropdownMenuItem(
                    text = { Text("Añadir a la cola") },
                    leadingIcon = { PlaylistAddIcon(LioraIcons.AutoMirrored.Rounded.QueueMusic) },
                    onClick = addToQueue,
                )
            }
            DropdownMenuItem(
                text = { Text("Añadir a playlist") },
                leadingIcon = { PlaylistAddIcon(LioraIcons.AutoMirrored.Rounded.PlaylistAdd) },
                onClick = addToPlaylist,
            )
        }
    }
}

/**
 * Overlay unificado para las opciones de una canción (`LocalSongRow`), soportando los 3 temas:
 * 1. `themes` (themesEnabled == true) -> Bottom Sheet Pixel / M3 Expressive.
 * 2. Liquid Glass (themesEnabled == false && liquidGlass == true) -> Popover Prismal.
 * 3. Haze (themesEnabled == false && liquidGlass == false) -> Popover Haze translúcido.
 */
@Composable
fun LioraTrackOptionsOverlay(
    song: Song?,
    anchorBounds: Rect,
    onDismiss: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    if (song == null) return
    val context = LocalContext.current
    val prefs = remember(context) { LioraPrefs(context) }
    val themesEnabled = prefs.themesEnabled

    if (themesEnabled) {
        PixelSongTrackSheet(
            song = song,
            onDismiss = onDismiss,
            onPlayNext = { onPlayNext(); onDismiss() },
            onAddToQueue = { onAddToQueue(); onDismiss() },
            onAddToPlaylist = { onAddToPlaylist(); onDismiss() },
        )
    } else {
        LioraMenuPopover(
            expanded = true,
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = 248.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                LioraGlassMenuItem(
                    text = "Reproducir a continuación",
                    leadingIcon = { PlaylistAddIcon(LioraIcons.Rounded.QueuePlayNext) },
                    onClick = { onDismiss(); onPlayNext() },
                )
                LioraGlassMenuItem(
                    text = "Añadir a la cola",
                    leadingIcon = { PlaylistAddIcon(LioraIcons.AutoMirrored.Rounded.QueueMusic) },
                    onClick = { onDismiss(); onAddToQueue() },
                )
                LioraGlassMenuItem(
                    text = "Añadir a playlist",
                    leadingIcon = { PlaylistAddIcon(LioraIcons.AutoMirrored.Rounded.PlaylistAdd) },
                    onClick = { onDismiss(); onAddToPlaylist() },
                )
            }
        }
    }
}

@Composable
private fun PixelSongTrackSheet(
    song: Song,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = true

    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelSongSheetDrag",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { win ->
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                win.setDimAmount(0f)
                @Suppress("DEPRECATION")
                win.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                win.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
        }

        AnimatedVisibility(
            visibleState = transitionState,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f))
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
                            .padding(bottom = 20.dp),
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
                                .padding(horizontal = 20.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SmartArtwork(
                                source = song.albumArtUri?.toString(),
                                iconSize = 32.dp,
                                maxSizePx = 128,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    color = scheme.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = song.artist,
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            PixelSongActionCard(
                                icon = LioraIcons.Default.PlayArrow,
                                label = "Reproducir a continuación",
                                index = 0,
                                total = 3,
                                onClick = onPlayNext,
                            )
                            PixelSongActionCard(
                                icon = LioraIcons.Default.Add,
                                label = "Añadir a la cola",
                                index = 1,
                                total = 3,
                                onClick = onAddToQueue,
                            )
                            PixelSongActionCard(
                                icon = LioraIcons.AutoMirrored.Filled.PlaylistAdd,
                                label = "Añadir a playlist",
                                index = 2,
                                total = 3,
                                onClick = onAddToPlaylist,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelSongActionCard(
    icon: ImageVector,
    label: String,
    index: Int,
    total: Int,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = pixelSongCardShape(index, total)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = label,
            color = scheme.onSurface,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun pixelSongCardShape(index: Int, total: Int): RoundedCornerShape = when {
    total == 1 -> RoundedCornerShape(20.dp)
    index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    index == total - 1 -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
    else -> RoundedCornerShape(6.dp)
}

@Composable
private fun PlaylistAddIcon(icon: androidx.compose.ui.graphics.vector.ImageVector = LioraIcons.AutoMirrored.Rounded.PlaylistAdd) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(20.dp),
    )
}
