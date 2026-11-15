package com.liora.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.liora.android.ui.theme.isDark

/** El tinte que usan todos los botones de cristal de Liora. */
@Composable
fun lioraGlassButtonTint(): Color = if (MaterialTheme.colorScheme.isDark) {
    Color(0xFF121212).copy(alpha = 0.24f)
} else {
    Color(0xFFFAFAFA).copy(alpha = 0.34f)
}

/**
 * Un botón circular que solo se convierte en cristal Prismal en el tema Glass.
 *
 * En Material You y Dinámico conserva exactamente el fondo y el borde que tenía
 * la pantalla. En Glass usa el mismo material, la misma refracción y la misma
 * física de [PrismalGlassButton] que la navegación y el buscador.
 */
@Composable
fun LioraCircleAction(
    onClick: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
    glassShape: Shape = CircleShape,
    nonGlassBackground: Color = Color.Black.copy(alpha = 0.30f),
    nonGlassBorder: Color? = null,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    if (liquidGlass) {
        val physics = rememberPrismalButtonPhysics()
        Box(
            modifier = modifier
                .prismalButtonScale(physics, pressLift = 4.dp)
                .size(size)
                .clip(glassShape)
                .lioraGlass(
                    liquidGlass = true,
                    backdrop = backdrop,
                    hazeState = null,
                    surfaceColor = lioraGlassButtonTint(),
                    shape = glassShape,
                    refractionHeight = 12.dp,
                    refractionAmount = 26.dp,
                    showShadow = false,
                )
                .prismalButtonPress(physics)
                .clickable(onClick = onClick),
            contentAlignment = contentAlignment,
        ) {
            content()
        }
    } else {
        Box(
            modifier = modifier
                .size(size)
                .background(nonGlassBackground, glassShape)
                .then(
                    if (nonGlassBorder != null) {
                        Modifier.border(1.dp, nonGlassBorder, glassShape)
                    } else {
                        Modifier
                    },
                )
                .clickable(onClick = onClick),
            contentAlignment = contentAlignment,
        ) {
            content()
        }
    }
}

/**
 * La píldora semitransparente de la barra superior (buscar y menú).
 *
 * El cristal es del contenedor; cada icono conserva su propia física para que
 * el gesto se sienta igual que en el resto de botones Prismal.
 */
@Composable
fun LioraGlassPill(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: dev.chrisbanes.haze.HazeState,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    nonGlassBackground: Color = Color.Black.copy(alpha = 0.30f),
    nonGlassBorder: Color? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .then(
                if (liquidGlass) {
                    Modifier.lioraGlass(
                        liquidGlass = true,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        surfaceColor = lioraGlassButtonTint(),
                        shape = shape,
                        refractionHeight = 12.dp,
                        refractionAmount = 26.dp,
                        showShadow = false,
                    )
                } else {
                    Modifier
                        .background(nonGlassBackground, shape)
                        .then(
                            if (nonGlassBorder != null) {
                                Modifier.border(1.dp, nonGlassBorder, shape)
                            } else {
                                Modifier
                            },
                        )
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}
