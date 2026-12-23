package com.liora.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.liora.android.data.model.Song
import com.styropyr0.prismal.PrismalBackdrop

/**
 * Fila de una canción del teléfono con su menú de opciones.
 *
 * El menú ofrece acciones de cola y de playlist. En el estilo Glass usa la
 * misma superficie de cristal que el resto de Liora; en Material conserva
 * el desplegable de siempre.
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
                    onClick = { menuOpen = true },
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
                    leadingIcon = { PlaylistAddIcon() },
                    onClick = playNext,
                )
            }
            if (onAddToQueue != null) {
                LioraGlassMenuItem(
                    text = "Añadir a la cola",
                    leadingIcon = { PlaylistAddIcon() },
                    onClick = addToQueue,
                )
            }
            LioraGlassMenuItem(
                text = "Añadir a playlist",
                leadingIcon = { PlaylistAddIcon() },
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
                    leadingIcon = { PlaylistAddIcon() },
                    onClick = playNext,
                )
            }
            if (onAddToQueue != null) {
                DropdownMenuItem(
                    text = { Text("Añadir a la cola") },
                    leadingIcon = { PlaylistAddIcon() },
                    onClick = addToQueue,
                )
            }
            DropdownMenuItem(
                text = { Text("Añadir a playlist") },
                leadingIcon = { PlaylistAddIcon() },
                onClick = addToPlaylist,
            )
        }
    }
}

@Composable
private fun PlaylistAddIcon() {
    Icon(
        imageVector = LioraIcons.AutoMirrored.Filled.PlaylistAdd,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(20.dp),
    )
}
