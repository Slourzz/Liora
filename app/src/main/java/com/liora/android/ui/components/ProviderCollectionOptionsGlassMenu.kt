package com.liora.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState

@Composable
fun ProviderCollectionOptionsGlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean? = null,
    @Suppress("UNUSED_PARAMETER") isLightCover: Boolean,
    playlistTitle: String = "",
    playlistCoverUrl: String? = null,
    canEditPlaylist: Boolean,
    onDownloadCollection: () -> Unit,
    onImportPlaylist: (() -> Unit)? = null,
    onDeleteCollection: (() -> Unit)? = null,
) {
    val header = if (playlistTitle.isNotBlank()) {
        LioraMenuHeader(
            title = playlistTitle,
            subtitle = "Opciones de la playlist",
            artworkUrl = playlistCoverUrl,
        )
    } else null

    val primaryGroup = buildList {
        add(
            LioraMenuItem(
                label = "Descargar todo",
                leadingIcon = { tint ->
                    LioraCircleDownloadIcon(tint = tint, size = 21.dp)
                },
                onClick = {
                    onDismissRequest()
                    onDownloadCollection()
                },
            ),
        )
        if (onImportPlaylist != null) {
            add(
                LioraMenuItem(
                    label = "Importar playlist",
                    leadingIcon = { tint ->
                        LioraImportPlaylistIcon(tint = tint, size = 21.dp)
                    },
                    onClick = {
                        onDismissRequest()
                        onImportPlaylist()
                    },
                ),
            )
        }
    }

    val groups = buildList {
        add(primaryGroup)
        if (canEditPlaylist && onDeleteCollection != null) {
            add(
                listOf(
                    LioraMenuItem(
                        label = "Eliminar playlist",
                        role = LioraMenuRole.Destructive,
                        leadingIcon = { tint ->
                            LioraTrashBinIcon(tint = tint, size = 21.dp)
                        },
                        onClick = {
                            onDismissRequest()
                            onDeleteCollection()
                        },
                    ),
                ),
            )
        }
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
        groups = groups,
    )
}