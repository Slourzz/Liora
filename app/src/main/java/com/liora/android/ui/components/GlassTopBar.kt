package com.liora.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.HazeState

/**
 * Barra superior translúcida: el contenido se ve difuminado al pasar por debajo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlassTopBar(
    title: String,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    showTopFadeBlur: Boolean = true,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        // En pantallas sencillas la barra puede montar el blur por sí misma.
        // Pantallas con un chrome propio pueden dibujarlo como capa hermana.
        if (showTopFadeBlur) {
            TopFadeBlur(
                hazeState = hazeState,
                pageColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        TopAppBar(
            title = {
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            navigationIcon = { navigationIcon?.invoke() },
            actions = actions,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .lioraGlass(
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    surfaceColor = lioraGlassTint(),
                    shape = RectangleShape,
                ),
        )
    }
}
