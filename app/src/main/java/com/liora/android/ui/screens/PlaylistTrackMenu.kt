package com.liora.android.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.liora.android.ui.components.DownloadProgressRing
import com.liora.android.ui.components.LioraGlassMenu
import com.liora.android.ui.components.LioraGlassMenuItem
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.liora.android.ui.components.LioraIcons

/**
 * Menú de opciones (3 puntos) de una canción dentro de una playlist.
 *
 * Se separó de las filas para que la playlist local y la de un proveedor usen
 * el mismo estilo de menú sin duplicar la superficie de cristal.
 */

private fun menuSurface(isLightCover: Boolean): Color =
    if (isLightCover) {
        Color(0xFFE6DFE6).copy(alpha = 0.72f)
    } else {
        Color(0xFF0E1B26).copy(alpha = 0.80f)
    }

private fun menuTextColor(isLightCover: Boolean): Color =
    if (isLightCover) Color(0xFF141414) else Color.White

/** Opciones de una pista de una playlist creada en Liora. */
@Composable
internal fun LioraPlaylistTrackMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    backdrop: PrismalGlassLayer,
    isLightCover: Boolean,
    canDownload: Boolean,
    isOnline: Boolean,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit,
    onAddToOtherPlaylist: (() -> Unit)?,
    onRemove: () -> Unit,
) {
    val textColor = menuTextColor(isLightCover)
    LioraGlassMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        width = 246.dp,
        surfaceColor = menuSurface(isLightCover),
    ) {
        LioraGlassMenuItem(
            text = "Reproducir a continuación",
            textColor = textColor,
            leadingIcon = { PlaylistMenuIcon(LioraIcons.Default.PlayArrow, tint = textColor) },
            onClick = { onDismissRequest(); onPlayNext() },
        )
        LioraGlassMenuItem(
            text = "Añadir a la cola",
            textColor = textColor,
            leadingIcon = { PlaylistMenuIcon(LioraIcons.Default.Add, tint = textColor) },
            onClick = { onDismissRequest(); onAddToQueue() },
        )
        if (canDownload && isOnline) {
            LioraGlassMenuItem(
                text = "Descargar",
                textColor = textColor,
                leadingIcon = { PlaylistMenuIcon(LioraIcons.Default.ArrowDownward, tint = textColor) },
                onClick = { onDismissRequest(); onDownload() },
            )
        }
        if (onAddToOtherPlaylist != null) {
            LioraGlassMenuItem(
                text = "Añadir a otra playlist",
                textColor = textColor,
                leadingIcon = {
                    PlaylistMenuIcon(LioraIcons.AutoMirrored.Filled.PlaylistAdd, tint = textColor)
                },
                onClick = { onDismissRequest(); onAddToOtherPlaylist() },
            )
        }
        LioraGlassMenuItem(
            text = "Quitar de la playlist",
            textColor = textColor,
            leadingIcon = { PlaylistMenuIcon(LioraIcons.Default.DeleteOutline, tint = textColor) },
            onClick = { onDismissRequest(); onRemove() },
        )
    }
}

/** Opciones de una pista de una playlist remota (YouTube Music / Spotify). */
@Composable
internal fun ProviderPlaylistTrackMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    backdrop: PrismalGlassLayer,
    isLightCover: Boolean,
    downloaded: Boolean,
    progress: Float?,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit,
) {
    val textColor = menuTextColor(isLightCover)
    LioraGlassMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        width = 246.dp,
        surfaceColor = menuSurface(isLightCover),
    ) {
        LioraGlassMenuItem(
            text = "Reproducir a continuación",
            textColor = textColor,
            leadingIcon = { PlaylistMenuIcon(LioraIcons.Default.PlayArrow, tint = textColor) },
            onClick = { onDismissRequest(); onPlayNext() },
        )
        LioraGlassMenuItem(
            text = "Añadir a la cola",
            textColor = textColor,
            leadingIcon = { PlaylistMenuIcon(LioraIcons.Default.Add, tint = textColor) },
            onClick = { onDismissRequest(); onAddToQueue() },
        )
        LioraGlassMenuItem(
            text = when {
                downloaded -> "Ya descargada"
                progress != null -> "Descargando…"
                else -> "Descargar"
            },
            enabled = !downloaded && progress == null,
            textColor = textColor,
            leadingIcon = {
                when {
                    downloaded -> PlaylistMenuIcon(LioraIcons.Default.Check, tint = textColor)
                    progress != null -> DownloadProgressRing(
                        progress = progress,
                        size = 19.dp,
                        color = textColor.copy(alpha = 0.9f),
                    )
                    else -> PlaylistMenuIcon(LioraIcons.Default.Download, tint = textColor)
                }
            },
            onClick = { onDismissRequest(); onDownload() },
        )
    }
}
