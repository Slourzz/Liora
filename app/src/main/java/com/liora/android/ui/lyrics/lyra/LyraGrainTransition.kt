package com.liora.android.ui.lyrics.lyrics.lyra

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/** Tiempos de la transición (ms). Súbelos para que se sienta más lenta. */
internal const val LyraEnterMs = 650
internal const val LyraEnterDelayMs = 120
internal const val LyraExitMs = 450

/** Intensidad del efecto. */
private val MaxBlur = 7.dp
private val GrainSize = 1.dp
private val GrainScatter = 3.dp

private const val GrainShader = """
uniform shader content;
uniform float amount;
uniform float grainPx;
uniform float scatterPx;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 main(float2 coord) {
    float2 cell = floor(coord / grainPx);
    float2 jitter = float2(hash(cell), hash(cell + 19.19)) - 0.5;
    half4 color = content.eval(coord + jitter * scatterPx * amount);
    float grain = hash(cell + 47.7);
    return color * (1.0 - grain * 0.7 * amount);
}
"""

/** Se desenfoca y se granula al salir; llega granulado y se aclara al entrar. */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun AnimatedVisibilityScope.lyraGrainModifier(
    enabled: Boolean,
    morph: GraphicsLayerScope.(amount: Float) -> Unit = {},
): Modifier {
    val amount by transition.animateFloat(
        transitionSpec = {
            when {
                !enabled -> snap()
                targetState == EnterExitState.Visible ->
                    tween(LyraEnterMs, LyraEnterDelayMs, FastOutSlowInEasing)
                else -> tween(LyraExitMs, easing = FastOutSlowInEasing)
            }
        },
        label = "lyra grano",
    ) { state -> if (state == EnterExitState.Visible || !enabled) 0f else 1f }

    val density = LocalDensity.current
    val blurPx = with(density) { MaxBlur.toPx() }
    val grain = remember(density) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            with(density) { GrainEffect(GrainSize.toPx(), GrainScatter.toPx()) }
        } else {
            null
        }
    }

    // La animación se lee dentro de graphicsLayer para no recomponer en cada frame.
    return Modifier.graphicsLayer {
        val a = amount
        morph(a)
        // Antes de Android 12 no hay RenderEffect: queda el morph con fundido.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@graphicsLayer
        renderEffect = if (a < 0.01f) {
            null
        } else {
            val blur = RenderEffect.createBlurEffect(blurPx * a, blurPx * a, Shader.TileMode.DECAL)
            val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && grain != null) {
                grain.after(blur, a)
            } else {
                blur
            }
            result.asComposeRenderEffect()
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class GrainEffect(grainPx: Float, scatterPx: Float) {
    private val shader = RuntimeShader(GrainShader).apply {
        setFloatUniform("grainPx", grainPx)
        setFloatUniform("scatterPx", scatterPx)
    }

    /** Primero desenfoca y encima aplica el grano, para que este quede nítido. */
    fun after(blur: RenderEffect, amount: Float): RenderEffect {
        shader.setFloatUniform("amount", amount)
        return RenderEffect.createChainEffect(
            RenderEffect.createRuntimeShaderEffect(shader, "content"),
            blur,
        )
    }
}