package com.liora.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
import com.liora.android.data.prefs.LioraPrefs
import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur

/** True only while the user-selected Glass visual style is active. */
val LocalLioraGlassMode = staticCompositionLocalOf { false }

private val FadeRun = 16.dp
private val BlurMax = 24.dp
private const val FootFadeStart = 0.6f
private const val FootFadeStops = 8
private val FootFade = Brush.verticalGradient(
    colorStops = Array(FootFadeStops + 1) { index ->
        val t = index / FootFadeStops.toFloat()
        val position = FootFadeStart + (1f - FootFadeStart) * t
        position to Color.Black.copy(alpha = 1f - EaseInOut.transform(t))
    },
)

/**
 * Top edge progressive blur, adapted to Liora's Material 3 top-bar size.
 * The effect samples the Haze sources behind the status bar and top controls:
 * no colour tint, no colour scrim and no lens/refraction layer.
 *
 * Haze 2.0 replaced HazeInputScale and the legacy hazeEffect DSL with the
 * typed hazeBlur API. Performance mode keeps the effect on the cheaper side
 * while Haze owns the platform-specific sampling policy.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun TopFadeBlur(
    hazeState: HazeState,
    pageColor: Color,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    force: Boolean = false,
) {
    if (!force && (!LocalLioraGlassMode.current || alpha <= 0f)) return
    if (alpha <= 0f) return

    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val fadeHeight = statusBarHeight + 52.dp + FadeRun

    val blurStyle = HazeBlurStyle {
        blurEnabled(true)
        blurRadius(BlurMax)
        noiseFactor(0f)
        backgroundColor(pageColor)
        colorEffects(emptyList())
        progressive(
            HazeProgressive.verticalGradient(
                easing = EaseInOut,
                startIntensity = 1f,
                endIntensity = 0f,
            ),
        )
        mask(FootFade)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(fadeHeight)
            .graphicsLayer {
                this.alpha = alpha.coerceIn(0f, 1f)
            }
            .then(
                if (LioraPrefs(LocalContext.current).themesEnabled) {
                    Modifier.background(
                        Brush.verticalGradient(
                            0f to pageColor.copy(alpha = 0.96f),
                            0.55f to pageColor.copy(alpha = 0.65f),
                            1f to Color.Transparent,
                        ),
                    )
                } else {
                    Modifier.hazeBlur(
                        input = HazeInput.Sources(hazeState),
                        style = blurStyle,
                        performanceMode = HazePerformanceMode.Performance,
                        expandLayerBounds = true,
                    )
                },
            ),
    )
}
