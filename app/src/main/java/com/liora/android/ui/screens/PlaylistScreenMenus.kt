package com.liora.android.ui.screens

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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.ui.components.LioraFilterBarsIcon
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.player.LioraMenuPopover
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import android.view.WindowManager
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.liora.android.ui.components.LioraIcons

@Immutable
private data class PlaylistGlassPalette(
    val label: Color = Color.White.copy(alpha = 0.96f),
    val secondaryLabel: Color = Color.White.copy(alpha = 0.64f),
    val separator: Color = Color.White.copy(alpha = 0.12f),
    val pressed: Color = Color.White.copy(alpha = 0.12f),
)

/**
 * Menú de ordenación/filtrado de la playlist:
 * - `themesEnabled == true`: Bottom Sheet estilo Pixel / Material 3 Expressive.
 * - `themesEnabled == false && liquidGlass == true`: Popover flotante con refracción Prismal.
 * - `themesEnabled == false && liquidGlass == false`: Popover flotante con Haze translúcido.
 */
@Composable
internal fun PlaylistFilterGlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect?,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    sortMode: PlaylistSortMode,
    showAddedDate: Boolean = true,
    playlistTitle: String = "Playlist",
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onSelectSortMode: (PlaylistSortMode) -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    if (themesEnabled) {
        PixelPlaylistFilterSheet(
            expanded = expanded,
            onDismiss = onDismissRequest,
            playlistTitle = playlistTitle,
            sortMode = sortMode,
            showAddedDate = showAddedDate,
            onSelectSortMode = { mode ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectSortMode(mode)
                onDismissRequest()
            },
        )
    } else {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismissRequest,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = 248.dp,
        ) {
            val palette = remember { PlaylistGlassPalette() }
            val isDateActive = sortMode == PlaylistSortMode.DATE_ADDED_DESC ||
                    sortMode == PlaylistSortMode.DATE_ADDED_ASC

            Column(modifier = Modifier.fillMaxWidth()) {
                if (showAddedDate) {
                    PlaylistGlassRow(
                        icon = LioraIcons.Rounded.Schedule,
                        label = "Fecha añadida",
                        description = when (sortMode) {
                            PlaylistSortMode.DATE_ADDED_DESC -> "Más recientes primero"
                            PlaylistSortMode.DATE_ADDED_ASC -> "Más antiguas primero"
                            else -> null
                        },
                        trailingContent = if (isDateActive) {
                            {
                                Icon(
                                    imageVector = if (sortMode == PlaylistSortMode.DATE_ADDED_DESC) {
                                        LioraIcons.Rounded.ArrowDownward
                                    } else {
                                        LioraIcons.Rounded.ArrowUpward
                                    },
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        palette = palette,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val next = if (sortMode == PlaylistSortMode.DATE_ADDED_DESC) {
                                PlaylistSortMode.DATE_ADDED_ASC
                            } else {
                                PlaylistSortMode.DATE_ADDED_DESC
                            }
                            onSelectSortMode(next)
                            onDismissRequest()
                        },
                    )
                    PlaylistGlassSeparator(palette)
                }

                PlaylistGlassRow(
                    icon = LioraIcons.AutoMirrored.Rounded.Sort,
                    label = "Orden predeterminado",
                    trailingContent = if (sortMode == PlaylistSortMode.DEFAULT) {
                        {
                            Icon(
                                imageVector = LioraIcons.Rounded.Check,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    palette = palette,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSortMode(PlaylistSortMode.DEFAULT)
                        onDismissRequest()
                    },
                )

                PlaylistGlassRow(
                    icon = LioraIcons.Rounded.SortByAlpha,
                    label = "Alfabético (A – Z)",
                    trailingContent = if (sortMode == PlaylistSortMode.ALPHA_ASC) {
                        {
                            Icon(
                                imageVector = LioraIcons.Rounded.Check,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    palette = palette,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSortMode(PlaylistSortMode.ALPHA_ASC)
                        onDismissRequest()
                    },
                )

                PlaylistGlassRow(
                    icon = LioraIcons.Rounded.SortByAlpha,
                    label = "Alfabético (Z – A)",
                    trailingContent = if (sortMode == PlaylistSortMode.ALPHA_DESC) {
                        {
                            Icon(
                                imageVector = LioraIcons.Rounded.Check,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    palette = palette,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSortMode(PlaylistSortMode.ALPHA_DESC)
                        onDismissRequest()
                    },
                )
            }
        }
    }
}

/**
 * Menú de opciones globales de la playlist (3 puntos) en formato lista:
 * - `themesEnabled == true`: Bottom Sheet estilo Pixel / Material 3 Expressive.
 * - `themesEnabled == false && liquidGlass == true`: Popover flotante con refracción Prismal.
 * - `themesEnabled == false && liquidGlass == false`: Popover flotante con Haze translúcido.
 */
@Composable
internal fun PlaylistGlobalOptionsGlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect?,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    displayedTracks: List<PlaylistTrack>,
    allDownloaded: Boolean,
    playlistTitle: String = "Playlist",
    playlistCoverUrl: String? = null,
    onPlayNextAll: () -> Unit,
    onAddToQueueAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onEditPlaylist: () -> Unit,
    onDeletePlaylist: () -> Unit,
) {
    if (themesEnabled) {
        PixelPlaylistGlobalOptionsSheet(
            expanded = expanded,
            onDismiss = onDismissRequest,
            playlistTitle = playlistTitle,
            playlistCoverUrl = playlistCoverUrl,
            hasTracks = displayedTracks.isNotEmpty(),
            allDownloaded = allDownloaded,
            onPlayNextAll = {
                onDismissRequest()
                onPlayNextAll()
            },
            onAddToQueueAll = {
                onDismissRequest()
                onAddToQueueAll()
            },
            onDownloadAll = {
                onDismissRequest()
                onDownloadAll()
            },
            onEditPlaylist = {
                onDismissRequest()
                onEditPlaylist()
            },
            onDeletePlaylist = {
                onDismissRequest()
                onDeletePlaylist()
            },
        )
    } else {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismissRequest,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = 248.dp,
        ) {
            val palette = remember { PlaylistGlassPalette() }

            Column(modifier = Modifier.fillMaxWidth()) {
                if (displayedTracks.isNotEmpty()) {
                    PlaylistGlassRow(
                        icon = LioraIcons.Rounded.QueuePlayNext,
                        label = "Reproducir después",
                        palette = palette,
                        onClick = {
                            onDismissRequest()
                            onPlayNextAll()
                        },
                    )
                    PlaylistGlassRow(
                        icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                        label = "Agregar a la cola",
                        palette = palette,
                        onClick = {
                            onDismissRequest()
                            onAddToQueueAll()
                        },
                    )
                    PlaylistGlassRow(
                        icon = if (allDownloaded) LioraIcons.Rounded.Check else LioraIcons.Rounded.Download,
                        label = if (allDownloaded) "Descargada" else "Descargar todo",
                        iconTint = if (allDownloaded) Color(0xFF34C759) else null,
                        palette = palette,
                        onClick = {
                            onDismissRequest()
                            onDownloadAll()
                        },
                    )

                    PlaylistGlassSeparator(palette)
                }

                PlaylistGlassRow(
                    icon = LioraIcons.Rounded.Edit,
                    label = "Editar playlist",
                    description = "Portada, título y orden",
                    palette = palette,
                    onClick = {
                        onDismissRequest()
                        onEditPlaylist()
                    },
                )

                PlaylistGlassSeparator(palette)

                val destructiveColor = MaterialTheme.colorScheme.error
                PlaylistGlassRow(
                    icon = LioraIcons.Rounded.DeleteOutline,
                    label = "Eliminar playlist",
                    iconTint = destructiveColor,
                    labelColor = destructiveColor,
                    palette = palette,
                    onClick = {
                        onDismissRequest()
                        onDeletePlaylist()
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Componentes iOS (Glass / Haze)

@Composable
private fun PlaylistGlassSeparator(palette: PlaylistGlassPalette) {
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
private fun PlaylistGlassRow(
    label: String,
    icon: ImageVector,
    palette: PlaylistGlassPalette,
    onClick: () -> Unit,
    description: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: palette.label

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
                tint = (iconTint ?: foreground).let { it.copy(alpha = it.alpha * alpha) },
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
                color = foreground.copy(alpha = foreground.alpha * alpha),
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
        if (trailingContent != null) {
            Spacer(Modifier.width(10.dp))
            trailingContent()
        }
    }
}

// ------------------------------------------------------------------ Bottom Sheets Pixel / M3 Expressive

private data class PixelSortOptionData(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val selected: Boolean,
    val trailingContent: (@Composable (Color) -> Unit)? = null,
    val onClick: () -> Unit,
)

private data class PixelSheetActionData(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun PixelPlaylistFilterSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    playlistTitle: String,
    sortMode: PlaylistSortMode,
    showAddedDate: Boolean,
    onSelectSortMode: (PlaylistSortMode) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isDateActive = sortMode == PlaylistSortMode.DATE_ADDED_DESC ||
            sortMode == PlaylistSortMode.DATE_ADDED_ASC

    val options = buildList {
        if (showAddedDate) {
            add(
                PixelSortOptionData(
                    icon = LioraIcons.Rounded.Schedule,
                    label = "Fecha añadida",
                    subtitle = when (sortMode) {
                        PlaylistSortMode.DATE_ADDED_DESC -> "Más recientes primero"
                        PlaylistSortMode.DATE_ADDED_ASC -> "Más antiguas primero"
                        else -> null
                    },
                    selected = isDateActive,
                    trailingContent = if (isDateActive) {
                        { tint ->
                            Icon(
                                imageVector = if (sortMode == PlaylistSortMode.DATE_ADDED_DESC) {
                                    LioraIcons.Rounded.ArrowDownward
                                } else {
                                    LioraIcons.Rounded.ArrowUpward
                                },
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        val next = if (sortMode == PlaylistSortMode.DATE_ADDED_DESC) {
                            PlaylistSortMode.DATE_ADDED_ASC
                        } else {
                            PlaylistSortMode.DATE_ADDED_DESC
                        }
                        onSelectSortMode(next)
                    },
                ),
            )
        }
        add(
            PixelSortOptionData(
                icon = LioraIcons.AutoMirrored.Rounded.Sort,
                label = "Orden predeterminado",
                selected = sortMode == PlaylistSortMode.DEFAULT,
                trailingContent = if (sortMode == PlaylistSortMode.DEFAULT) {
                    { tint ->
                        Icon(
                            imageVector = LioraIcons.Rounded.Check,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    null
                },
                onClick = { onSelectSortMode(PlaylistSortMode.DEFAULT) },
            ),
        )
        add(
            PixelSortOptionData(
                icon = LioraIcons.Rounded.SortByAlpha,
                label = "Alfabético (A a la Z)",
                selected = sortMode == PlaylistSortMode.ALPHA_ASC,
                trailingContent = if (sortMode == PlaylistSortMode.ALPHA_ASC) {
                    { tint ->
                        Icon(
                            imageVector = LioraIcons.Rounded.Check,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    null
                },
                onClick = { onSelectSortMode(PlaylistSortMode.ALPHA_ASC) },
            ),
        )
        add(
            PixelSortOptionData(
                icon = LioraIcons.Rounded.SortByAlpha,
                label = "Alfabético (Z a la A)",
                selected = sortMode == PlaylistSortMode.ALPHA_DESC,
                trailingContent = if (sortMode == PlaylistSortMode.ALPHA_DESC) {
                    { tint ->
                        Icon(
                            imageVector = LioraIcons.Rounded.Check,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    null
                },
                onClick = { onSelectSortMode(PlaylistSortMode.ALPHA_DESC) },
            ),
        )
    }

    PixelModalSheetFrame(
        expanded = expanded,
        onDismiss = onDismiss,
        title = "Ordenar canciones",
        subtitle = playlistTitle,
        headerLeading = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                LioraFilterBarsIcon(tint = scheme.onSecondaryContainer)
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { index, option ->
                val shape = pixelGroupedCardShape(index = index, total = options.size)
                val container = if (option.selected) {
                    scheme.secondaryContainer
                } else {
                    scheme.surfaceContainerHigh
                }
                val content = if (option.selected) {
                    scheme.onSecondaryContainer
                } else {
                    scheme.onSurface
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(container)
                        .clickable(onClick = option.onClick)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (option.selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            color = content,
                            fontSize = 15.sp,
                            fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!option.subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(1.dp))
                            Text(
                                text = option.subtitle,
                                color = if (option.selected) {
                                    scheme.onSecondaryContainer.copy(alpha = 0.78f)
                                } else {
                                    scheme.onSurfaceVariant
                                },
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (option.trailingContent != null) {
                        Spacer(Modifier.width(12.dp))
                        option.trailingContent.invoke(content)
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelPlaylistGlobalOptionsSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    playlistTitle: String,
    playlistCoverUrl: String?,
    hasTracks: Boolean,
    allDownloaded: Boolean,
    onPlayNextAll: () -> Unit,
    onAddToQueueAll: () -> Unit,
    onDownloadAll: () -> Unit,
    onEditPlaylist: () -> Unit,
    onDeletePlaylist: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme

    val playbackGroup = buildList {
        if (hasTracks) {
            add(
                PixelSheetActionData(
                    icon = LioraIcons.Rounded.QueuePlayNext,
                    label = "Reproducir después",
                    onClick = onPlayNextAll,
                ),
            )
            add(
                PixelSheetActionData(
                    icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                    label = "Agregar a la cola",
                    onClick = onAddToQueueAll,
                ),
            )
            add(
                PixelSheetActionData(
                    icon = if (allDownloaded) LioraIcons.Rounded.Check else LioraIcons.Rounded.Download,
                    label = if (allDownloaded) "Descargada" else "Descargar todo",
                    onClick = onDownloadAll,
                ),
            )
        }
    }

    val managementGroup = listOf(
        PixelSheetActionData(
            icon = LioraIcons.Rounded.Edit,
            label = "Editar playlist",
            subtitle = "Cambiar portada, título, descripción u orden",
            onClick = onEditPlaylist,
        ),
        PixelSheetActionData(
            icon = LioraIcons.Rounded.DeleteOutline,
            label = "Eliminar playlist",
            isDestructive = true,
            onClick = onDeletePlaylist,
        ),
    )

    PixelModalSheetFrame(
        expanded = expanded,
        onDismiss = onDismiss,
        title = playlistTitle,
        subtitle = "Opciones de la playlist",
        headerLeading = {
            if (!playlistCoverUrl.isNullOrBlank()) {
                SmartArtwork(
                    source = playlistCoverUrl,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    iconSize = 20.dp,
                    maxSizePx = 128,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (playbackGroup.isNotEmpty()) {
                PixelSheetActionGroup(items = playbackGroup)
            }
            PixelSheetActionGroup(items = managementGroup)
        }
    }
}

@Composable
private fun PixelSheetActionGroup(items: List<PixelSheetActionData>) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, item ->
            val shape = pixelGroupedCardShape(index = index, total = items.size)
            val foreground = if (item.isDestructive) scheme.error else scheme.onSurface
            val iconTint = if (item.isDestructive) scheme.error else scheme.onSurfaceVariant

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(onClick = item.onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        color = foreground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = item.subtitle,
                            color = scheme.onSurfaceVariant,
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
private fun PixelModalSheetFrame(
    expanded: Boolean,
    onDismiss: () -> Unit,
    title: String,
    subtitle: String,
    headerLeading: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = expanded

    if (!transitionState.currentState && !transitionState.targetState) return

    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelPlaylistMenuDrag",
    )

    LaunchedEffect(expanded) {
        if (expanded) dragOffsetPx = 0f
    }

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
                                            if (dragOffsetPx >= dragThresholdPx) {
                                                onDismiss()
                                            } else {
                                                dragOffsetPx = 0f
                                            }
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
                                headerLeading()
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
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
                        content()
                    }
                }
            }
        }
    }
}
private fun pixelGroupedCardShape(index: Int, total: Int): RoundedCornerShape = when {
    total == 1 -> RoundedCornerShape(20.dp)
    index == 0 -> RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 6.dp,
        bottomEnd = 6.dp,
    )
    index == total - 1 -> RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 6.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )
    else -> RoundedCornerShape(6.dp)
}