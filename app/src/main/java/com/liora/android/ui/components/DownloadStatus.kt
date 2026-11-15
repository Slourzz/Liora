package com.liora.android.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * El aro de descarga: no gira, se va llenando con el progreso real.
 *
 * Es un círculo de trazo, sin relleno. Cuando termina, la pantalla cambia este
 * aro por el check de [DownloadedCheck].
 */
@Composable
fun DownloadProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    strokeWidth: Dp = 2.dp,
) {
    CircularProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.size(size),
        color = color,
        strokeWidth = strokeWidth,
        strokeCap = StrokeCap.Round,
        trackColor = color.copy(alpha = 0.16f),
    )
}

/** El check que marca una canción ya descargada. */
@Composable
fun DownloadedCheck(
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Icon(
        imageVector = Icons.Default.Check,
        contentDescription = "Descargada",
        tint = tint,
        modifier = modifier.size(size),
    )
}
