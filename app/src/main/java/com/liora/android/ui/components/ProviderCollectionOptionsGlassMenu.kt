package com.liora.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.styropyr0.prismal.PrismalBackdrop

@Composable
fun ProviderCollectionOptionsGlassMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect,
    backdrop: PrismalBackdrop,
    isLightCover: Boolean,
    canEditPlaylist: Boolean,
    onDownloadCollection: () -> Unit,
    onImportPlaylist: (() -> Unit)? = null,
    onDeleteCollection: (() -> Unit)? = null,
) {
    val menuSurface = if (isLightCover) {
        Color(0xFFE6DFE6).copy(alpha = 0.72f)
    } else {
        Color(0xFF0E1B26).copy(alpha = 0.80f)
    }
    val menuTextColor = if (isLightCover) Color(0xFF141414) else Color.White
    val menuDividerColor = if (isLightCover) {
        Color.Black.copy(alpha = 0.12f)
    } else {
        Color.White.copy(alpha = 0.14f)
    }
    val itemStyle = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium)

    LioraGlassMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        width = 246.dp,
        surfaceColor = menuSurface,
    ) {
        LioraGlassMenuItem(
            text = "Descargar todo",
            textStyle = itemStyle,
            textColor = menuTextColor,
            leadingIcon = {
                LioraCircleDownloadIcon(
                    tint = menuTextColor,
                    size = 19.dp,
                )
            },
            onClick = {
                onDismissRequest()
                onDownloadCollection()
            },
        )

        if (onImportPlaylist != null) {
            LioraGlassMenuDivider(color = menuDividerColor)
            LioraGlassMenuItem(
                text = "Importar Playlist",
                textStyle = itemStyle,
                textColor = menuTextColor,
                leadingIcon = {
                    LioraImportPlaylistIcon(
                        tint = menuTextColor,
                        size = 19.dp,
                    )
                },
                onClick = {
                    onDismissRequest()
                    onImportPlaylist()
                },
            )
        }

        if (canEditPlaylist && onDeleteCollection != null) {
            LioraGlassMenuDivider(color = menuDividerColor)
            LioraGlassMenuItem(
                text = "Eliminar playlist",
                textStyle = itemStyle,
                textColor = Color(0xFFE56B6F),
                leadingIcon = {
                    LioraTrashBinIcon(
                        tint = Color(0xFFE56B6F),
                        size = 19.dp,
                    )
                },
                onClick = {
                    onDismissRequest()
                    onDeleteCollection()
                },
            )
        }
    }
}
