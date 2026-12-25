package com.liora.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.ui.screens.largeProviderArtwork

/**
 * Carátula automática para las playlists que no tienen portada propia.
 *
 * - Con 1 a 3 pistas usa la portada de la primera pista (por orden de adición,
 *   así que reordenar la lista no la cambia).
 * - Con 4 o más pistas arma un mosaico de 2x2 con las portadas de las primeras
 *   cuatro pistas.
 *
 * La lista recibida debe venir en orden de adición y puede contener nulos; las
 * entradas vacías se descartan.
 */
@Composable
internal fun PlaylistAutoArtwork(
    artworkUrls: List<String?>,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    iconSize: Dp = 32.dp,
    maxSizePx: Int = 512,
) {
    // Las miniaturas de YouTube llegan a veces a 60/120 px. Se pide la variante
    // grande para que el mosaico no se vea borroso al ampliarlo.
    val covers = artworkUrls
        .mapNotNull { url ->
            url?.takeIf { it.isNotBlank() }?.let { largeProviderArtwork(it, maxSizePx) }
        }
        .distinct()

    if (covers.size >= 4) {
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(cornerRadius))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                CollageCell(covers[0], iconSize, maxSizePx, Modifier.weight(1f).fillMaxHeight())
                CollageCell(covers[1], iconSize, maxSizePx, Modifier.weight(1f).fillMaxHeight())
            }
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                CollageCell(covers[2], iconSize, maxSizePx, Modifier.weight(1f).fillMaxHeight())
                CollageCell(covers[3], iconSize, maxSizePx, Modifier.weight(1f).fillMaxHeight())
            }
        }
    } else {
        SmartArtwork(
            source = covers.firstOrNull(),
            maxSizePx = maxSizePx,
            iconSize = iconSize,
            modifier = modifier.clip(RoundedCornerShape(cornerRadius)),
        )
    }
}

@Composable
private fun CollageCell(
    source: String,
    iconSize: Dp,
    maxSizePx: Int,
    modifier: Modifier = Modifier,
) {
    SmartArtwork(
        source = source,
        maxSizePx = maxSizePx,
        iconSize = iconSize,
        modifier = modifier,
    )
}
