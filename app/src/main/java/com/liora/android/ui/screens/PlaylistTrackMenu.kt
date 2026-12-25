package com.liora.android.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.components.LioraMenuHeader
import com.liora.android.ui.components.LioraMenuHost
import com.liora.android.ui.components.LioraMenuItem
import com.liora.android.ui.components.LioraMenuQuickAction
import com.liora.android.ui.components.LioraMenuRole
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState

/** Opciones de una pista de una playlist creada en Liora. */
@Composable
internal fun LioraPlaylistTrackMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean? = null,
    @Suppress("UNUSED_PARAMETER") isLightCover: Boolean,
    trackTitle: String = "",
    trackArtist: String = "",
    trackArtworkUrl: String? = null,
    canDownload: Boolean,
    isOnline: Boolean,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit,
    onAddToOtherPlaylist: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    val header = if (trackTitle.isNotBlank()) {
        LioraMenuHeader(
            title = trackTitle,
            subtitle = trackArtist.ifBlank { null },
            artworkUrl = trackArtworkUrl,
        )
    } else null

    val quickActions = buildList {
        add(
            LioraMenuQuickAction(
                label = "Siguiente",
                popoverLabel = "Reproducir a continuación",
                icon = LioraIcons.Rounded.QueuePlayNext,
                role = LioraMenuRole.Accent,
                onClick = { onDismissRequest(); onPlayNext() },
            ),
        )
        add(
            LioraMenuQuickAction(
                label = "En cola",
                popoverLabel = "Añadir a la cola",
                icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                onClick = { onDismissRequest(); onAddToQueue() },
            ),
        )
        if (canDownload && isOnline) {
            add(
                LioraMenuQuickAction(
                    label = "Descargar",
                    icon = LioraIcons.Rounded.Download,
                    onClick = { onDismissRequest(); onDownload() },
                ),
            )
        }
    }

    val groups = buildList {
        if (onAddToOtherPlaylist != null) {
            add(
                listOf(
                    LioraMenuItem(
                        label = "Añadir a otra playlist",
                        icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
                        onClick = { onDismissRequest(); onAddToOtherPlaylist() },
                    ),
                ),
            )
        }
        add(
            listOf(
                LioraMenuItem(
                    label = "Quitar de la playlist",
                    icon = LioraIcons.Rounded.DeleteOutline,
                    role = LioraMenuRole.Destructive,
                    onClick = { onDismissRequest(); onRemove() },
                ),
            ),
        )
    }

    LioraMenuHost(
        expanded = expanded,
        anchorBoundsInWindow = anchorBounds,
        onDismiss = onDismissRequest,
        backdrop = backdrop,
        hazeState = hazeState,
        liquidGlass = liquidGlass,
        themesEnabled = themesEnabled,
        header = header,
        quickActions = quickActions,
        groups = groups,
    )
}

/** Opciones de una pista de una playlist remota (YouTube Music / Spotify). */
@Composable
internal fun ProviderPlaylistTrackMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean? = null,
    @Suppress("UNUSED_PARAMETER") isLightCover: Boolean,
    trackTitle: String = "",
    trackArtist: String = "",
    trackArtworkUrl: String? = null,
    downloaded: Boolean,
    progress: Float?,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit,
) {
    val header = if (trackTitle.isNotBlank()) {
        LioraMenuHeader(
            title = trackTitle,
            subtitle = trackArtist.ifBlank { null },
            artworkUrl = trackArtworkUrl,
            trailingBadge = if (downloaded) "Offline" else null,
        )
    } else null

    val quickActions = listOf(
        LioraMenuQuickAction(
            label = "Siguiente",
            popoverLabel = "Reproducir a continuación",
            icon = LioraIcons.Rounded.QueuePlayNext,
            role = LioraMenuRole.Accent,
            onClick = { onDismissRequest(); onPlayNext() },
        ),
        LioraMenuQuickAction(
            label = "En cola",
            popoverLabel = "Añadir a la cola",
            icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
            onClick = { onDismissRequest(); onAddToQueue() },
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
            onClick = { onDismissRequest(); onDownload() },
        ),
    )

    LioraMenuHost(
        expanded = expanded,
        anchorBoundsInWindow = anchorBounds,
        onDismiss = onDismissRequest,
        backdrop = backdrop,
        hazeState = hazeState,
        liquidGlass = liquidGlass,
        themesEnabled = themesEnabled,
        header = header,
        quickActions = quickActions,
    )
}