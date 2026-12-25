package com.liora.android.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.theme.Inter
import kotlinx.coroutines.CancellationException
import kotlin.math.min
import kotlin.math.roundToInt

private const val ENTER_REVEAL_MS = 720

private val ExpandUpEasing = CubicBezierEasing(0.18f, 0.92f, 0.24f, 1.0f)
private val ExpandSideEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private val CornerSettleEasing = CubicBezierEasing(0.28f, 0.0f, 0.22f, 1.0f)
private val ColorMorphEasing = CubicBezierEasing(0.32f, 0.0f, 0.45f, 1.0f)
private val FadeInEasing = CubicBezierEasing(0.20f, 0.0f, 0.25f, 1.0f)

private data class MorphGeometry(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radiusPx: Float,
)

private data class ExpandingPillShape(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val radiusPx: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val clampedLeft = left.coerceIn(0f, size.width)
        val clampedTop = top.coerceIn(0f, size.height)
        val clampedRight = right.coerceIn(clampedLeft, size.width)
        val clampedBottom = bottom.coerceIn(clampedTop, size.height)
        val maxRadius = (min(clampedRight - clampedLeft, clampedBottom - clampedTop) * 0.5f)
            .coerceAtLeast(0f)
        val r = radiusPx.coerceIn(0f, maxRadius)
        return Outline.Rounded(
            RoundRect(
                left = clampedLeft,
                top = clampedTop,
                right = clampedRight,
                bottom = clampedBottom,
                cornerRadius = CornerRadius(r, r),
            ),
        )
    }
}

/**
 * Envuelve el cambio entre onboarding y la pantalla principal (Home):
 * al activar [isTransitioning], el botón medido en [startBoundsInWindow] se expande
 * hacia arriba y hacia los lados mientras revela [homeContent] dentro de su contorno.
 */
@Composable
fun OnboardingEnterRevealTransition(
    showOnboarding: Boolean,
    isTransitioning: Boolean,
    startBoundsInWindow: Rect?,
    onTransitionFinished: () -> Unit,
    onboardingContent: @Composable () -> Unit,
    homeContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    pillColor: Color = OnboardingMatteColors.Badge,
    pillTextColor: Color = OnboardingMatteColors.BadgeInk,
    pillLabel: String = "Ir a Liora",
    homeBackdropColor: Color = OnboardingMatteColors.Background,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val animationsEnabled = remember(context) { areOnboardingAnimationsEnabled(context) }

    val progress = remember { Animatable(0f) }
    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(isTransitioning) {
        if (!isTransitioning) {
            progress.snapTo(0f)
            return@LaunchedEffect
        }

        if (!animationsEnabled) {
            onTransitionFinished()
            return@LaunchedEffect
        }

        progress.snapTo(0f)
        // Dos frames en t = 0 (píldora opaca) para que el Home monte y mida sin tirones
        withFrameNanos { }
        withFrameNanos { }

        val vibrator = triggerEnterRevealHaptic(context)
        try {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = ENTER_REVEAL_MS, easing = LinearEasing),
            )
            onTransitionFinished()
        } catch (e: CancellationException) {
            runCatching { vibrator?.cancel() }
            throw e
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                rootOffsetInWindow = coords.positionInWindow()
            },
    ) {
        if (!isTransitioning) {
            if (showOnboarding) onboardingContent() else homeContent()
            return@BoxWithConstraints
        }

        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()
        val homeRisePx = with(density) { 26.dp.toPx() }
        val rimStrokePx = with(density) { 1.dp.toPx() }

        val localStartRect = remember(startBoundsInWindow, rootOffsetInWindow, screenW, screenH, density) {
            startBoundsInWindow?.translate(-rootOffsetInWindow.x, -rootOffsetInWindow.y)
                ?: Rect(
                    left = with(density) { 24.dp.toPx() },
                    top = (screenH - with(density) { 96.dp.toPx() }).coerceAtLeast(0f),
                    right = (screenW - with(density) { 24.dp.toPx() }).coerceAtLeast(1f),
                    bottom = (screenH - with(density) { 42.dp.toPx() }).coerceAtLeast(1f),
                )
        }

        // Fondo: pantalla final del onboarding retrocediendo y atenuándose suavemente
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val t = progress.value
                    val sink = ExpandSideEasing.transform((t / 0.72f).coerceIn(0f, 1f))
                    val s = lerpMorph(1f, 0.945f, sink)
                    scaleX = s
                    scaleY = s
                    alpha = lerpMorph(1f, 0.28f, sink)
                },
        ) {
            onboardingContent()
        }

        // Frente recortado: nace exactamente en la píldora, cambia de color sin flashazo
        // y va revelando el Home real al subir y ensancharse
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val g = computeMorphGeometry(localStartRect, size.width, size.height, progress.value)
                    clip = true
                    shape = ExpandingPillShape(g.left, g.top, g.right, g.bottom, g.radiusPx)
                }
                .drawBehind {
                    val colorU = ColorMorphEasing.transform((progress.value / 0.36f).coerceIn(0f, 1f))
                    drawRect(color = lerp(pillColor, homeBackdropColor, colorU))
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = progress.value
                        val revealU = FadeInEasing.transform(((t - 0.16f) / 0.56f).coerceIn(0f, 1f))
                        val settleU = ExpandUpEasing.transform(((t - 0.08f) / 0.88f).coerceIn(0f, 1f))
                        val s = lerpMorph(0.955f, 1f, settleU)
                        alpha = revealU
                        scaleX = s
                        scaleY = s
                        translationY = lerpMorph(homeRisePx, 0f, settleU)
                    },
            ) {
                homeContent()
            }

            // Etiqueta inicial "Ir a Liora" (ajusta fontSize/fontWeight si OnboardingPillButton difiere)
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            localStartRect.left.roundToInt(),
                            localStartRect.top.roundToInt(),
                        )
                    }
                    .size(
                        width = with(density) { localStartRect.width.toDp() },
                        height = with(density) { localStartRect.height.toDp() },
                    )
                    .graphicsLayer {
                        val fadeOutU = (progress.value / 0.15f).coerceIn(0f, 1f)
                        alpha = 1f - fadeOutU
                        val s = lerpMorph(1f, 0.94f, fadeOutU)
                        scaleX = s
                        scaleY = s
                    }
                    .clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = pillLabel,
                    color = pillTextColor,
                    fontFamily = Inter,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        // Borde sutil tipo vidrio alrededor de la píldora en expansión
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clearAndSetSemantics {},
        ) {
            val t = progress.value
            if (t <= 0.001f || t >= 0.99f) return@Canvas

            val g = computeMorphGeometry(localStartRect, size.width, size.height, t)
            val fadeIn = (t / 0.08f).coerceIn(0f, 1f)
            val fadeOut = 1f - ((t - 0.55f) / 0.44f).coerceIn(0f, 1f)
            val rimAlpha = fadeIn * fadeOut * 0.24f
            if (rimAlpha <= 0.003f) return@Canvas

            val w = (g.right - g.left).coerceAtLeast(0f)
            val h = (g.bottom - g.top).coerceAtLeast(0f)
            val maxR = min(w, h) * 0.5f
            val r = g.radiusPx.coerceIn(0f, maxR)

            drawRoundRect(
                color = Color.White.copy(alpha = rimAlpha),
                topLeft = Offset(g.left, g.top),
                size = Size(w, h),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = rimStrokePx),
            )
        }
    }
}

private fun computeMorphGeometry(
    start: Rect,
    screenW: Float,
    screenH: Float,
    t: Float,
): MorphGeometry {
    val up = ExpandUpEasing.transform((t / 0.92f).coerceIn(0f, 1f))
    val sides = ExpandSideEasing.transform(((t - 0.03f) / 0.72f).coerceIn(0f, 1f))
    val down = ExpandSideEasing.transform((t / 0.56f).coerceIn(0f, 1f))
    val corner = CornerSettleEasing.transform(((t - 0.10f) / 0.86f).coerceIn(0f, 1f))

    val startRadius = (min(start.width, start.height) * 0.5f).coerceAtLeast(0f)

    return MorphGeometry(
        left = lerpMorph(start.left, 0f, sides),
        top = lerpMorph(start.top, 0f, up),
        right = lerpMorph(start.right, screenW, sides),
        bottom = lerpMorph(start.bottom, screenH, down),
        radiusPx = lerpMorph(startRadius, 0f, corner),
    )
}

private fun triggerEnterRevealHaptic(context: Context): Vibrator? =
    runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val hasPerm = context.checkSelfPermission(Manifest.permission.VIBRATE) ==
                PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null

        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return null

        if (!vibrator.hasVibrator()) return null

        val effect = if (vibrator.hasAmplitudeControl()) {
            // Toque inicial firme -> expansión suave hacia arriba -> aterrizaje tenue
            val timings = longArrayOf(28, 34, 48, 56, 60, 44, 34)
            val amplitudes = intArrayOf(210, 0, 105, 165, 130, 75, 32)
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            val timings = longArrayOf(24, 42, 36, 48, 22)
            val amplitudes = intArrayOf(255, 0, 255, 0, 255)
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_TOUCH)
                .build()
            vibrator.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            val attrs = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, attrs)
        }
        vibrator
    }.getOrNull()

private fun lerpMorph(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction