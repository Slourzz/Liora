package com.liora.android.ui.onboarding

import android.content.Context
import android.graphics.Matrix
import android.graphics.Path as AndroidPath
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liora.android.R
import kotlinx.coroutines.CancellationException
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val LOGO_ZOOM_DURATION_NANOS = 900_000_000L
private const val ANTICIPATION_END = 0.12f
private const val VEIL_SOLID_START = 0.56f
private const val CUT_POINT = 0.62f
private const val VEIL_SOLID_END = 0.70f

private val ZoomInEasing = CubicBezierEasing(0.35f, 0f, 0.75f, 0.65f)
private val RevealEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val ExitFadeEasing = CubicBezierEasing(0.40f, 0f, 1f, 1f)

@Immutable
data class LogoAnchor(
    val centerInWindow: Offset,
    val sizePx: Float,
)

@Immutable
data class VectorLogoLayer(
    val path: Path,
    val hasFill: Boolean,
    val fillAlpha: Float,
    val hasStroke: Boolean,
    val strokeAlpha: Float,
    val strokeWidth: Float,
    val strokeCap: StrokeCap,
    val strokeJoin: StrokeJoin,
    val strokeMiter: Float,
)

@Immutable
data class VectorLogoData(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val layers: List<VectorLogoLayer>,
    val contentBounds: Rect,
)

/** Icono real de la nota de Liora para la bienvenida. */
@Composable
internal fun OnboardingMusicNoteIcon(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(R.drawable.ic_note_black),
        contentDescription = null,
        tint = color,
        modifier = modifier,
    )
}

/**
 * Extrae una sola vez los paths nativos de un VectorDrawable XML para poder
 * escalarlos en Canvas a resolución real de pantalla sin pixelar.
 */
@Composable
fun rememberVectorLogoData(@DrawableRes resId: Int): VectorLogoData {
    val imageVector = ImageVector.vectorResource(id = resId)
    return remember(imageVector) { extractVectorLogoData(imageVector) }
}

private fun extractVectorLogoData(imageVector: ImageVector): VectorLogoData {
    val layers = mutableListOf<VectorLogoLayer>()
    collectVectorLayers(
        group = imageVector.root,
        parentMatrix = Matrix(),
        parentScale = 1f,
        out = layers,
    )

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    layers.forEach { layer ->
        val b = layer.path.getBounds()
        if (!b.isEmpty) {
            minX = minOf(minX, b.left)
            minY = minOf(minY, b.top)
            maxX = maxOf(maxX, b.right)
            maxY = maxOf(maxY, b.bottom)
        }
    }

    val vpW = imageVector.viewportWidth.coerceAtLeast(1f)
    val vpH = imageVector.viewportHeight.coerceAtLeast(1f)
    val bounds = if (minX.isFinite() && maxX.isFinite()) {
        Rect(minX, minY, maxX, maxY)
    } else {
        Rect(0f, 0f, vpW, vpH)
    }

    return VectorLogoData(
        viewportWidth = vpW,
        viewportHeight = vpH,
        layers = layers,
        contentBounds = bounds,
    )
}

private fun collectVectorLayers(
    group: VectorGroup,
    parentMatrix: Matrix,
    parentScale: Float,
    out: MutableList<VectorLogoLayer>,
) {
    val groupMatrix = Matrix(parentMatrix)
    groupMatrix.preTranslate(group.translationX + group.pivotX, group.translationY + group.pivotY)
    groupMatrix.preRotate(group.rotation)
    groupMatrix.preScale(group.scaleX, group.scaleY)
    groupMatrix.preTranslate(-group.pivotX, -group.pivotY)

    val groupScale = parentScale * sqrt(
        (abs(group.scaleX) * abs(group.scaleY)).coerceAtLeast(0.0001f),
    )

    for (node in group) {
        when (node) {
            is VectorGroup -> collectVectorLayers(node, groupMatrix, groupScale, out)
            is VectorPath -> {
                val localPath = PathParser()
                    .addPathNodes(node.pathData)
                    .toPath(Path())
                val bakedAndroid = AndroidPath()
                localPath.asAndroidPath().transform(groupMatrix, bakedAndroid)
                val bakedCompose = bakedAndroid.asComposePath().apply {
                    fillType = node.pathFillType
                }
                out.add(
                    VectorLogoLayer(
                        path = bakedCompose,
                        hasFill = node.fill != null,
                        fillAlpha = node.fillAlpha,
                        hasStroke = node.stroke != null,
                        strokeAlpha = node.strokeAlpha,
                        strokeWidth = node.strokeLineWidth * groupScale,
                        strokeCap = node.strokeLineCap,
                        strokeJoin = node.strokeLineJoin,
                        strokeMiter = node.strokeLineMiter,
                    ),
                )
            }
        }
    }
}

@Composable
internal fun rememberDefaultNoteLogoData(): VectorLogoData = remember {
    val stem = Path().apply {
        moveTo(42f, 72f)
        lineTo(42f, 24f)
        lineTo(80f, 16f)
        lineTo(80f, 64f)
    }
    val heads = Path().apply {
        addOval(Rect(18f, 62f, 42f, 86f))
        addOval(Rect(56f, 54f, 80f, 78f))
    }
    VectorLogoData(
        viewportWidth = 100f,
        viewportHeight = 100f,
        layers = listOf(
            VectorLogoLayer(
                path = stem,
                hasFill = false,
                fillAlpha = 0f,
                hasStroke = true,
                strokeAlpha = 1f,
                strokeWidth = 7.5f,
                strokeCap = StrokeCap.Round,
                strokeJoin = StrokeJoin.Round,
                strokeMiter = 4f,
            ),
            VectorLogoLayer(
                path = heads,
                hasFill = true,
                fillAlpha = 1f,
                hasStroke = false,
                strokeAlpha = 0f,
                strokeWidth = 0f,
                strokeCap = StrokeCap.Butt,
                strokeJoin = StrokeJoin.Miter,
                strokeMiter = 4f,
            ),
        ),
        contentBounds = Rect(18f, 16f, 80f, 86f),
    )
}

internal fun areOnboardingAnimationsEnabled(context: Context): Boolean =
    runCatching {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
    }.getOrDefault(true)

internal fun triggerLogoZoomHapticRamp(context: Context) {
    startLogoZoomHapticRamp(context)
}

private fun startLogoZoomHapticRamp(context: Context): Vibrator? =
    runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return null

        if (!vibrator.hasVibrator()) return null

        val effect = if (vibrator.hasAmplitudeControl()) {
            // Rampa continua sincronizada con LOGO_ZOOM_DURATION_NANOS (900 ms):
            // anticipación suave -> aceleración con flutter -> zumbido pleno (255)
            // justo en CUT_POINT (558 ms) -> caída al disolverse (810 ms).
            val timings = longArrayOf(
                36, 36, 36,                                 // 0..108 ms
                28, 26, 30, 22, 32, 18, 32, 16, 34, 14,     // 108..360 ms
                34, 34, 34,                                 // 360..462 ms
                48, 48,                                     // 462..558 ms (corte 0.62)
                90,                                         // 558..648 ms (impacto sostenido)
                32, 32, 32, 32, 34,                         // 648..810 ms (salida)
            )
            val amplitudes = intArrayOf(
                42, 0, 58,
                72, 18, 102, 35, 134, 65, 164, 110, 192, 150,
                216, 234, 248,
                255, 255,
                255,
                190, 125, 75, 38, 18,
            )
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            // Motores ON/OFF: ráfagas cada vez más juntas hasta rugido continuo en el corte (764 ms).
            val timings = longArrayOf(
                16, 78,
                20, 58,
                24, 44,
                28, 32,
                34, 22,
                42, 16,
                52, 10,
                164,
                18, 22,
                24, 16,
                32, 12,
            )
            val amplitudes = intArrayOf(
                255, 0,
                255, 0,
                255, 0,
                255, 0,
                255, 0,
                255, 0,
                255, 0,
                255,
                0, 255,
                0, 255,
                0, 255,
            )
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        }

        vibrator.vibrate(effect)
        vibrator
    }.getOrNull()

internal suspend fun runWelcomeLogoZoom(
    context: Context? = null,
    onProgress: (Float) -> Unit,
    onMidpointCut: () -> Unit,
) {
    val vibrator = context?.let(::startLogoZoomHapticRamp)
    try {
        var elapsedNanos = 0L
        var lastFrameNanos = withFrameNanos { it }
        var cutDone = false

        while (elapsedNanos < LOGO_ZOOM_DURATION_NANOS) {
            val now = withFrameNanos { it }
            elapsedNanos = (elapsedNanos + (now - lastFrameNanos).coerceAtLeast(0L))
                .coerceAtMost(LOGO_ZOOM_DURATION_NANOS)
            lastFrameNanos = now

            val t = elapsedNanos.toFloat() / LOGO_ZOOM_DURATION_NANOS.toFloat()
            onProgress(t)

            if (!cutDone && t >= CUT_POINT) {
                cutDone = true
                withFrameNanos { }
                onMidpointCut()
                withFrameNanos { }
                withFrameNanos { }
                lastFrameNanos = withFrameNanos { it }
            }
        }

        if (!cutDone) {
            withFrameNanos { }
            onMidpointCut()
            withFrameNanos { }
            withFrameNanos { }
        }
        onProgress(1f)
    } catch (e: CancellationException) {
        runCatching { vibrator?.cancel() }
        throw e
    }
}

internal fun logoZoomContentScale(t: Float, active: Boolean): Float {
    if (!active || t < CUT_POINT) return 1f
    val u = ((t - VEIL_SOLID_END) / (1f - VEIL_SOLID_END)).coerceIn(0f, 1f)
    return lerpF(0.95f, 1f, RevealEasing.transform(u))
}

@Composable
internal fun OnboardingLogoZoomOverlay(
    progressProvider: () -> Float,
    anchor: LogoAnchor?,
    rootOffsetInWindow: Offset,
    vectorLogo: VectorLogoData,
    modifier: Modifier = Modifier,
    backdropColor: Color = OnboardingMatteColors.Background,
    logoColor: Color = OnboardingMatteColors.TextPrimary,
    maxShakeDp: Dp = 6.dp,
) {
    val density = LocalDensity.current
    val defaultStartSizePx = with(density) { 40.dp.toPx() }
    val haloStrokePx = with(density) { 1.75.dp.toPx() }
    val maxShakePx = with(density) { maxShakeDp.toPx() }

    val drawMatrix = remember { Matrix() }
    val layerPaint = remember { Paint().apply { isAntiAlias = true } }
    val groupPaint = remember { Paint().apply { isAntiAlias = true } }
    val scratchPaths = remember(vectorLogo) {
        List(vectorLogo.layers.size) {
            val android = AndroidPath()
            android to android.asComposePath()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenW = constraints.maxWidth.toFloat()
        val screenH = constraints.maxHeight.toFloat()

        val startCenterX = if (anchor != null) {
            anchor.centerInWindow.x - rootOffsetInWindow.x
        } else {
            screenW / 2f
        }
        val startCenterY = if (anchor != null) {
            anchor.centerInWindow.y - rootOffsetInWindow.y
        } else {
            screenH / 2f
        }

        val startSizePx = anchor?.sizePx ?: defaultStartSizePx
        val viewportMax = maxOf(vectorLogo.viewportWidth, vectorLogo.viewportHeight)
        val boundsMax = maxOf(
            vectorLogo.contentBounds.width,
            vectorLogo.contentBounds.height,
        ).coerceAtLeast(1f)

        // Escala estrictamente uniforme (1:1) en ambos ejes: nunca deforma ni enchueca
        val startScale = (startSizePx / viewportMax).coerceAtLeast(0.05f)
        val dipScale = startScale * 0.85f
        val coverScale = (maxOf(screenW, screenH) * 2.4f) / boundsMax
        val exitScale = coverScale * 1.45f

        val vpCenterX = vectorLogo.viewportWidth / 2f
        val vpCenterY = vectorLogo.viewportHeight / 2f
        val opticalCenterX = vectorLogo.contentBounds.center.x
        val opticalCenterY = vectorLogo.contentBounds.center.y

        // Todo se dibuja en un único Canvas a resolución nativa de pantalla
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent),
        ) {
            val t = progressProvider()

            // 1. Velo mate opaco al 100% entre 0.56 y 0.70 (corte en 0.62 totalmente invisible)
            val veilAlpha = when {
                t <= 0.30f ->
                    lerpF(0f, 0.25f, FastOutSlowInEasing.transform((t / 0.30f).coerceIn(0f, 1f)))
                t <= VEIL_SOLID_START ->
                    lerpF(
                        0.25f,
                        1f,
                        FastOutSlowInEasing.transform(
                            ((t - 0.30f) / (VEIL_SOLID_START - 0.30f)).coerceIn(0f, 1f),
                        ),
                    )
                t <= VEIL_SOLID_END -> 1f
                else ->
                    1f - RevealEasing.transform(
                        ((t - VEIL_SOLID_END) / (1f - VEIL_SOLID_END)).coerceIn(0f, 1f),
                    )
            }
            if (veilAlpha > 0.001f) {
                drawRect(color = backdropColor.copy(alpha = veilAlpha))
            }

            // 2. Halo discreto al despegar (trazo en px fijos para que nunca engorde)
            if (t in 0.04f..0.46f) {
                val u = ((t - 0.04f) / 0.42f).coerceIn(0f, 1f)
                val eased = RevealEasing.transform(u)
                val ringRadius = lerpF(startSizePx * 0.7f, startSizePx * 3.1f, eased)
                drawCircle(
                    color = logoColor.copy(alpha = (1f - eased) * 0.38f),
                    radius = ringRadius,
                    center = Offset(startCenterX, startCenterY),
                    style = Stroke(width = haloStrokePx),
                )
            }

            // 3. Logo vectorial transformado en píxeles reales de pantalla (cero bitmap estirado)
            val currentScale = when {
                t <= ANTICIPATION_END -> {
                    val u = (t / ANTICIPATION_END).coerceIn(0f, 1f)
                    lerpF(startScale, dipScale, FastOutSlowInEasing.transform(u))
                }
                t <= CUT_POINT -> {
                    val u = ((t - ANTICIPATION_END) / (CUT_POINT - ANTICIPATION_END)).coerceIn(0f, 1f)
                    val eased = ZoomInEasing.transform(u)
                    val ratio = (coverScale / dipScale).coerceAtLeast(1f)
                    dipScale * ratio.pow(eased)
                }
                else -> {
                    val u = ((t - CUT_POINT) / (0.92f - CUT_POINT)).coerceIn(0f, 1f)
                    lerpF(coverScale, exitScale, RevealEasing.transform(u))
                }
            }

            val logoAlpha = if (t <= 0.66f) {
                1f
            } else {
                val u = ((t - 0.66f) / 0.24f).coerceIn(0f, 1f)
                1f - ExitFadeEasing.transform(u)
            }
            if (logoAlpha <= 0.001f) return@Canvas

            // Temblor visual progresivo solo en X/Y (cero rotación para no enchuecar el logo)
            val shakeIntensity = when {
                t <= ANTICIPATION_END -> 0f
                t <= CUT_POINT -> {
                    val u = ((t - ANTICIPATION_END) / (CUT_POINT - ANTICIPATION_END)).coerceIn(0f, 1f)
                    u.pow(2.3f)
                }
                else -> {
                    val u = ((t - CUT_POINT) / (0.90f - CUT_POINT)).coerceIn(0f, 1f)
                    (1f - u).pow(1.7f)
                }
            }
            val shakeAmpPx = maxShakePx * shakeIntensity
            val shakeAngle = t * 118f
            val shakeX = if (shakeAmpPx > 0.01f) {
                (0.70f * sin(shakeAngle) + 0.30f * sin(shakeAngle * 1.73f)) * shakeAmpPx
            } else {
                0f
            }
            val shakeY = if (shakeAmpPx > 0.01f) {
                (0.70f * cos(shakeAngle * 1.29f) + 0.30f * cos(shakeAngle * 2.17f)) * shakeAmpPx
            } else {
                0f
            }

            // Recentra suavemente desde la posición del ícono hacia el centro óptico de la pantalla
            val centerBlend = RevealEasing.transform(
                ((t - ANTICIPATION_END) / (0.45f - ANTICIPATION_END)).coerceIn(0f, 1f),
            )
            val pivotX = lerpF(vpCenterX, opticalCenterX, centerBlend)
            val pivotY = lerpF(vpCenterY, opticalCenterY, centerBlend)
            val targetX = lerpF(startCenterX, screenW / 2f, centerBlend)
            val targetY = lerpF(startCenterY, screenH / 2f, centerBlend)

            drawMatrix.reset()
            drawMatrix.postTranslate(-pivotX, -pivotY)
            drawMatrix.postScale(currentScale, currentScale)
            drawMatrix.postTranslate(targetX + shakeX, targetY + shakeY)

            val useGroupLayer = vectorLogo.layers.size > 1 && logoAlpha < 0.999f
            val perLayerMultiplier = if (useGroupLayer) 1f else logoAlpha

            drawIntoCanvas { canvas ->
                if (useGroupLayer) {
                    groupPaint.alpha = logoAlpha
                    canvas.saveLayer(Rect(0f, 0f, size.width, size.height), groupPaint)
                }

                vectorLogo.layers.forEachIndexed { index, layer ->
                    val (dstAndroid, dstCompose) = scratchPaths[index]
                    layer.path.asAndroidPath().transform(drawMatrix, dstAndroid)
                    dstCompose.fillType = layer.path.fillType

                    if (layer.hasFill) {
                        layerPaint.style = PaintingStyle.Fill
                        layerPaint.color = logoColor.copy(
                            alpha = (perLayerMultiplier * layer.fillAlpha).coerceIn(0f, 1f),
                        )
                        canvas.drawPath(dstCompose, layerPaint)
                    }
                    if (layer.hasStroke) {
                        layerPaint.style = PaintingStyle.Stroke
                        layerPaint.strokeWidth = layer.strokeWidth * currentScale
                        layerPaint.strokeCap = layer.strokeCap
                        layerPaint.strokeJoin = layer.strokeJoin
                        layerPaint.strokeMiterLimit = layer.strokeMiter
                        layerPaint.color = logoColor.copy(
                            alpha = (perLayerMultiplier * layer.strokeAlpha).coerceIn(0f, 1f),
                        )
                        canvas.drawPath(dstCompose, layerPaint)
                    }
                }

                if (useGroupLayer) {
                    canvas.restore()
                }
            }
        }
    }
}

private fun lerpF(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction