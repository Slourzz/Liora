package com.liora.android.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.ui.components.backdrop.highlight.Highlight
import com.liora.android.ui.components.backdrop.highlight.HighlightStyle
import com.liora.android.ui.components.backdrop.shadow.InnerShadow
import com.liora.android.ui.components.backdrop.shadow.Shadow
import com.liora.android.ui.theme.isDark
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.depth.PrismalDepthInset
import com.styropyr0.prismal.depth.PrismalDepthShadow
import com.styropyr0.prismal.drawPrismalGlass
import com.styropyr0.prismal.effects.applyPrismalGlassEffects
import com.styropyr0.prismal.shapes.PrismalRoundedRectangularShape
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.specular.PrismalSpecular
import com.styropyr0.prismal.specular.PrismalSpecularStyle
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials
import dev.chrisbanes.haze.hazeSource

/**
 * Material Prismal compartido por la navegación, el mini reproductor, la
 * búsqueda y las barras superiores. Los mismos valores viajan al AGSL, así
 * que todas las superficies parecen cortadas de la misma pieza de cristal.
 */
val LIORA_GLASS_BLUR_RADIUS = 8.dp
val LIORA_GLASS_REFRACTION_HEIGHT = 24.dp
val LIORA_GLASS_REFRACTION_AMOUNT = 24.dp

/**
 * Tinte base del cristal. La barra de navegación usa este mismo valor
 * (0.40) para que el material coincida aunque venga de otra implementación.
 */
@Composable
fun lioraGlassTint(alpha: Float = 0.40f): Color {
    val dark = MaterialTheme.colorScheme.isDark
    return if (dark) {
        Color(0xFF121212).copy(alpha = alpha)
    } else {
        Color(0xFFFAFAFA).copy(alpha = alpha)
    }
}

/** PrismalAGSL ofrece frost desde API 25 y activa la refracción AGSL desde API 33. */
fun isLiquidGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    sdkInt >= PrismalGlass.MIN_SDK

private fun Highlight.toPrismalSpecular(): PrismalSpecular {
    val style = when (val source = style) {
        is HighlightStyle.Ambient -> PrismalSpecularStyle.Ambient(source.intensity)
        is HighlightStyle.Plain -> PrismalSpecularStyle.Plain(source.color, source.blendMode)
        is HighlightStyle.Default -> PrismalSpecularStyle.Default(
            color = source.color,
            blendMode = source.blendMode,
            angle = source.angle,
            falloff = source.falloff,
        )
        else -> PrismalSpecularStyle.Default()
    }
    return PrismalSpecular(
        width = width,
        blurRadius = blurRadius,
        alpha = alpha,
        style = style,
    )
}

private fun Shadow.toPrismalShadow(): PrismalDepthShadow = PrismalDepthShadow(
    radius = radius,
    offset = offset,
    color = color,
    alpha = alpha,
    blendMode = blendMode,
)

private fun InnerShadow.toPrismalInset(): PrismalDepthInset = PrismalDepthInset(
    radius = radius,
    offset = offset,
    color = color,
    alpha = alpha,
    blendMode = blendMode,
)

/**
 * Superficie óptica de Liora implementada directamente sobre PrismalAGSL.
 */
@Composable
fun Modifier.drawLioraGlassMaterial(
    backdrop: PrismalBackdrop,
    shape: Shape,
    surfaceColor: Color = Color.Unspecified,
    blurRadius: Dp = LIORA_GLASS_BLUR_RADIUS,
    refractionHeight: Dp = LIORA_GLASS_REFRACTION_HEIGHT,
    refractionAmount: Dp = LIORA_GLASS_REFRACTION_AMOUNT,
    lensProgress: Float = 1f,
    chromaticAberration: Boolean = true,
    depthEffect: Boolean = true,
    saturation: Float = 1.5f,
    highlight: (() -> Highlight?)? = { Highlight.Default },
    shadow: (() -> Shadow?)? = { Shadow.Default },
    innerShadow: (() -> InnerShadow?)? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: PrismalGlassLayer? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
): Modifier {
    val latestSurfaceColor = rememberUpdatedState(surfaceColor)
    val latestOnDrawSurface = rememberUpdatedState(onDrawSurface)
    val latestHighlight = rememberUpdatedState(highlight)
    val latestShadow = rememberUpdatedState(shadow)
    val latestInnerShadow = rememberUpdatedState(innerShadow)
    val latestLensProgress = rememberUpdatedState(lensProgress)
    val latestLayerBlock = rememberUpdatedState(layerBlock)
    val hasSurfaceColor = surfaceColor.isSpecified
    val hasCustomSurfaceDraw = onDrawSurface != null
    val canRefract = shape is CornerBasedShape || shape is PrismalRoundedRectangularShape

    val surfaceDraw: (DrawScope.() -> Unit)? = remember(hasSurfaceColor, hasCustomSurfaceDraw) {
        when {
            hasCustomSurfaceDraw -> ({
                latestOnDrawSurface.value?.invoke(this)
                Unit
            })
            hasSurfaceColor -> ({ drawRect(latestSurfaceColor.value) })
            else -> null
        }
    }

    // La aplicación conserva minSdk 24; PrismalAGSL inicia en API 25.
    // En API 24 degradamos esta superficie a tinte plano para no invocar
    // el pipeline de la librería en un nivel no soportado.
    if (!PrismalGlass.isSupported()) {
        var fallback = if (layerBlock != null) {
            graphicsLayer { latestLayerBlock.value?.invoke(this) }
        } else {
            this
        }
        if (hasSurfaceColor) fallback = fallback.background(surfaceColor, shape)
        if (hasCustomSurfaceDraw) {
            fallback = fallback.drawWithContent {
                drawContent()
                latestOnDrawSurface.value?.invoke(this)
            }
        }
        return fallback
    }

    return drawPrismalGlass(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            val progress = latestLensProgress.value.coerceIn(0f, 1f)
            applyPrismalGlassEffects(
                density = this,
                adaptiveLuminance = false,
                luminance = 0.5f,
                blurRadiusPx = blurRadius.toPx(),
                refractionHeightPx = if (canRefract) refractionHeight.toPx() * progress else 0f,
                refractionAmountPx = refractionAmount.toPx() * progress,
                saturation = saturation,
                depthEffect = depthEffect,
                chromaticAberration = if (chromaticAberration) 0.55f else 0f,
                useVibrancy = saturation == 1.5f,
            )
        },
        specular = {
            latestHighlight.value?.invoke()?.toPrismalSpecular()
        },
        depthShadow = {
            latestShadow.value?.invoke()?.toPrismalShadow()
        },
        depthInset = {
            latestInnerShadow.value?.invoke()?.toPrismalInset()
        },
        layerBlock = if (layerBlock == null) null else ({ latestLayerBlock.value?.invoke(this) }),
        nestedGlassSource = exportedBackdrop,
        onDrawSurface = surfaceDraw,
    )
}

/**
 * Modificador común para superficies Liquid Glass y el modo Haze simplificado.
 */
@Composable
fun Modifier.lioraGlass(
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState? = null,
    surfaceColor: Color,
    shape: Shape = RoundedCornerShape(28.dp),
    refractionHeight: Dp = LIORA_GLASS_REFRACTION_HEIGHT,
    refractionAmount: Dp = LIORA_GLASS_REFRACTION_AMOUNT,
    chromaticRefraction: Boolean = true,
    blurRadius: Dp = LIORA_GLASS_BLUR_RADIUS,
    exportedBackdrop: PrismalGlassLayer? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    showHighlight: Boolean = true,
    showShadow: Boolean = true,
    shadowRadius: Dp = 8.dp,
    hazeStyle: HazeBlurStyle = HazeMaterials.thin(),
): Modifier = if (liquidGlass) {
    drawLioraGlassMaterial(
        backdrop = backdrop,
        shape = shape,
        surfaceColor = surfaceColor,
        blurRadius = blurRadius,
        refractionHeight = refractionHeight,
        refractionAmount = refractionAmount,
        chromaticAberration = chromaticRefraction,
        highlight = if (showHighlight) ({ Highlight.Default }) else null,
        shadow = if (showShadow) {
            ({ Shadow(radius = shadowRadius, color = Color.Black.copy(alpha = 0.10f)) })
        } else null,
        layerBlock = layerBlock,
        exportedBackdrop = exportedBackdrop,
    )
} else {
    var fallback = if (layerBlock != null) graphicsLayer(layerBlock) else this
    if (hazeState != null) {
        fallback = fallback.hazeBlur(
            input = HazeInput.Sources(hazeState),
            style = hazeStyle,
        )
    }
    fallback.background(surfaceColor, shape)
}

/** Registra contenido pasivo para Prismal y, en paralelo, para Haze. */
fun Modifier.glassSource(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
): Modifier = if (liquidGlass) {
    prismalGlassLayer(backdrop).hazeSource(hazeState)
} else {
    hazeSource(hazeState)
}
