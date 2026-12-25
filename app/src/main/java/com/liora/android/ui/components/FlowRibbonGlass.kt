package com.liora.android.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.liora.android.R
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.isActive
import kotlin.math.PI

/**
 * Efecto de cristal líquido animado (FlowRibbon) de Cloudapp, adaptado a Liora.
 *
 * Usa shaders AGSL (Android Graphics Shading Language) para crear distorsión
 * líquida, reflejos y ondas sobre una superficie de cristal.
 *
 * Requiere API 31+ para AGSL. En APIs menores se muestra un color sólido
 * como fallback.
 *
 * @param color Color base del cristal.
 * @param distortionStrength Fuerza de la distorsión líquida (0-10).
 * @param highlightIntensity Intensidad de los reflejos (0-1).
 * @param gamma Corrección gamma del color.
 * @param horizontalMix Mezcla horizontal de bandas de reflejo.
 * @param microStrength Fuerza de las micro-distorsiones de ruido (0-1).
 * @param autoAnimate Si se anima automáticamente el tiempo.
 * @param scaleOverride Escala del efecto.
 * @param rotationOverride Rotación fija (si autoAnimate=false).
 * @param timeSpeedOverride Velocidad de la animación del tiempo.
 * @param animSpeedMultiplicator Multiplicador de velocidad de animación.
 */
@Composable
fun FlowRibbonGlass(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFCCCCCC),
    distortionStrength: Float = 3.18f,
    highlightIntensity: Float = 0.33f,
    gamma: Float = 1.86f,
    horizontalMix: Float = 0.72f,
    microStrength: Float = 0f,
    autoAnimate: Boolean = true,
    scaleOverride: Float = 1.85f,
    rotationOverride: Float = 0f,
    timeSpeedOverride: Float = 1.24f,
    animSpeedMultiplicator: Float = 0.5f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
        // Fallback para APIs < 31: color sólido sin shader AGSL
        Box(
            modifier = modifier.fillMaxSize().background(color)
        )
        return
    }

    val context = LocalContext.current
    val shaderSource = remember {
        context.resources.openRawResource(R.raw.flow_ribbon_shader).bufferedReader().use { it.readText() }
    }
    val shader = remember(shaderSource) { RuntimeShader(shaderSource) }

    var time by remember { mutableStateOf(0f) }
    var canvasSize by remember { mutableStateOf(Size.Zero) }

    // Animación del tiempo optimizada
    LaunchedEffect(autoAnimate) {
        val start = System.nanoTime()
        while (isActive) {
            withFrameMillis {
                if (autoAnimate) {
                    time = ((System.nanoTime() - start) / 1_000_000_000f) % 1000f
                }
            }
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = Size(it.width.toFloat(), it.height.toFloat()) }
    ) {
        val w = canvasSize.width
        val h = canvasSize.height
        if (w == 0f || h == 0f) return@Canvas

        val animatedRotation = if (autoAnimate) (time * 0.03f) % (2f * PI.toFloat()) else rotationOverride
        val animatedScale = scaleOverride

        shader.apply {
            setColorUniform("u_Color", color.toArgb())
            setFloatUniform("u_Time", time * animSpeedMultiplicator)
            setFloatUniform("u_DistortionStrength", distortionStrength)
            setFloatUniform("u_TimeSpeed", timeSpeedOverride)
            setFloatUniform("u_HighlightIntensity", highlightIntensity)
            setFloatUniform("u_Gamma", gamma)
            setFloatUniform("u_HorizontalMix", horizontalMix)
            setFloatUniform("u_MicroStrength", microStrength)
            setFloatUniform("u_Scale", animatedScale)
            setFloatUniform("u_Rotation", animatedRotation.toFloat())
            setFloatUniform("u_Resolution", floatArrayOf(w, h))
        }

        drawContext.canvas.nativeCanvas.apply {
            val paint = android.graphics.Paint().apply { this.shader = shader }
            drawRect(0f, 0f, w, h, paint)
        }
    }
}

/**
 * Efecto de texto con cristal líquido animado (FlowRibbon Text) de Cloudapp.
 *
 * Dibuja texto con máscara de shader AGSL y distorsión líquida, con un
 * texto overlay encima.
 *
 * Requiere API 31+ para AGSL.
 */
@Composable
fun FlowRibbonTextGlass(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: Float = 180f,
    waveColor: Color = Color(0xFFFF498A),
    backgroundColor: Color = Color(0xFF00E5FF),
    overlayColor: Color = Color.White,
    overlayOffset: androidx.compose.ui.geometry.Offset = androidx.compose.ui.geometry.Offset(-5f, -14f),
    distortionStrength: Float = 3.18f,
    highlightIntensity: Float = 0.43f,
    gamma: Float = 0.6f,
    horizontalMix: Float = 2.72f,
    microStrength: Float = 0f,
    autoAnimate: Boolean = true,
    scaleOverride: Float = 0.7f,
    rotationOverride: Float = 0f,
    timeSpeedOverride: Float = 1.24f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
        // Fallback para APIs < 31: color sólido sin shader AGSL
        Box(
            modifier = modifier.fillMaxSize().background(backgroundColor)
        )
        return
    }

    val context = LocalContext.current
    val shaderSource = remember {
        context.resources.openRawResource(R.raw.text_flow_ribbon_shader).bufferedReader().use { it.readText() }
    }
    val shader = remember(shaderSource) { RuntimeShader(shaderSource) }

    var time by remember { mutableStateOf(0f) }
    var canvasSize by remember { mutableStateOf(Size.Zero) }

    LaunchedEffect(autoAnimate) {
        val start = System.nanoTime()
        while (isActive) {
            withFrameMillis {
                if (autoAnimate) {
                    time = ((System.nanoTime() - start) / 1_000_000_000f) % 1000f
                }
            }
        }
    }

    Canvas(
        modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = Size(it.width.toFloat(), it.height.toFloat()) }
    ) {
        val w = canvasSize.width
        val h = canvasSize.height
        if (w == 0f || h == 0f) return@Canvas

        val animatedRotation = if (autoAnimate) (time * 0.3f) % (2f * PI.toFloat()) else rotationOverride
        val animatedScale = scaleOverride

        shader.apply {
            setColorUniform("u_WaveColor", waveColor.toArgb())
            setColorUniform("u_BackgroundColor", backgroundColor.toArgb())
            setFloatUniform("u_Time", time)
            setFloatUniform("u_DistortionStrength", distortionStrength)
            setFloatUniform("u_TimeSpeed", timeSpeedOverride)
            setFloatUniform("u_HighlightIntensity", highlightIntensity)
            setFloatUniform("u_Gamma", gamma)
            setFloatUniform("u_HorizontalMix", horizontalMix)
            setFloatUniform("u_MicroStrength", microStrength)
            setFloatUniform("u_Scale", animatedScale)
            setFloatUniform("u_Rotation", animatedRotation.toFloat())
            setFloatUniform("u_Resolution", floatArrayOf(w, h))
        }

        drawContext.canvas.nativeCanvas.apply {
            val paint = android.graphics.Paint().apply { this.shader = shader }
            drawRect(0f, 0f, w, h, paint)
        }
    }
}
