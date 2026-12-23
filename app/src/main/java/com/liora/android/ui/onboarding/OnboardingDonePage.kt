package com.liora.android.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.theme.Inter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val SOFT_ICON_VP = 24f
private const val CHECK_VISUAL_SPAN = 18f

private const val PARTICLE_COUNT = 72
private const val BURST_DURATION_MS = 2_450
private const val BURST_DURATION_SEC = BURST_DURATION_MS / 1000f
private const val AIR_DRAG = 1.90f
private const val GRAVITY_DP = 900f

private val RevealOutEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Immutable
private data class CheckGlyphArt(
    val centerline: Path,
    val filled: Path,
)

@Immutable
private data class CheckParticle(
    val spawnDelaySec: Float,
    val lifeSec: Float,
    val x0Dp: Float,
    val y0Dp: Float,
    val vxDpPerSec: Float,
    val vyDpPerSec: Float,
    val sizeDp: Float,
    val baseRotationDeg: Float,
    val spinDegPerSec: Float,
    val flipPhaseRad: Float,
    val flipSpeedRad: Float,
    val depthTier: Int, // 0 = fondo, 1 = medio, 2 = frente
)

@Composable
fun OnboardingDonePage(
    summaryLine: String?,
    onEnterApp: () -> Unit,
    onEnterAppFromRect: ((Rect?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context) { areOnboardingAnimationsEnabled(context) }

    val badgePop = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val checkDraw = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val burstClock = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val contentReveal = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    val backdropSettle = remember { Animatable(if (animationsEnabled) 0f else 1f) }

    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var badgeCenterInRoot by remember { mutableStateOf<Offset?>(null) }
    var enterButtonBounds by remember { mutableStateOf<Rect?>(null) }

    LaunchedEffect(Unit) {
        val vibrator = triggerDoneCelebrationHaptics(context)
        if (!animationsEnabled) return@LaunchedEffect

        try {
            coroutineScope {
                launch {
                    backdropSettle.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 620, easing = RevealOutEasing),
                    )
                }
                launch {
                    badgePop.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 560, easing = LinearEasing),
                    )
                }
                launch {
                    delay(120L)
                    checkDraw.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 360, easing = RevealOutEasing),
                    )
                }
                launch {
                    delay(55L)
                    burstClock.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = BURST_DURATION_MS, easing = LinearEasing),
                    )
                }
                launch {
                    delay(150L)
                    contentReveal.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMillis = 760, easing = LinearEasing),
                    )
                }
            }
        } catch (e: CancellationException) {
            runCatching { vibrator?.cancel() }
            throw e
        }
    }

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(OnboardingMatteColors.Background)
            .onGloballyPositioned { coords ->
                rootOffsetInWindow = coords.positionInWindow()
            },
    ) {
        val side = rememberOnboardingSidePadding(maxWidth)

        // Capa 1: Fondo editorial en contorno con "listo / all set / ready" en varios idiomas
        OnboardingWordsBackdrop(
            bands = LIORA_DONE_BANDS,
            wordAlpha = 0.072f,
            dotAlpha = 0.044f,
            animate = animationsEnabled,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val settled = backdropSettle.value
                    val s = lerpDone(1.05f, 1f, settled)
                    scaleX = s
                    scaleY = s
                    alpha = lerpDone(0.35f, 1f, settled)
                },
        )

        // Capa 2: Animación única — destello suave, un sonar de palomita y lluvia física de palomitas sólidas
        if (animationsEnabled) {
            CheckmarkClusterBurstOverlay(
                centerProvider = { badgeCenterInRoot },
                progressProvider = { burstClock.value },
                backdropColor = OnboardingMatteColors.Background,
                inkColor = OnboardingMatteColors.TextPrimary,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Capa 3: Contenido principal
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = OnboardingMaxContentWidth)
                .fillMaxSize()
                .padding(horizontal = side),
        ) {
            Spacer(Modifier.weight(1f))

            // Contenedor fijo para medir el centro real sin vibraciones durante el rebote
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        val sz = coords.size
                        badgeCenterInRoot = Offset(
                            x = pos.x + sz.width / 2f - rootOffsetInWindow.x,
                            y = pos.y + sz.height / 2f - rootOffsetInWindow.y,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = badgePop.value
                            val s = easeOutBackStrong(p)
                            scaleX = s
                            scaleY = s
                            rotationZ = lerpDone(-14f, 0f, FastOutSlowInEasing.transform(p))
                        }
                        .clip(CircleShape)
                        .background(OnboardingMatteColors.Badge),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedSoftCheckIcon(
                        progressProvider = { checkDraw.value },
                        tint = OnboardingMatteColors.BadgeInk,
                        modifier = Modifier
                            .size(36.dp)
                            .semantics {
                                contentDescription = "Todo listo"
                                role = Role.Image
                            },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            Text(
                text = "Todo listo",
                color = OnboardingMatteColors.TextPrimary,
                fontFamily = Inter,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
                modifier = Modifier.graphicsLayer {
                    val r = revealSlice(contentReveal.value, 0.06f, 0.56f)
                    alpha = r
                    translationY = with(density) { (1f - r) * 18.dp.toPx() }
                },
            )

            Spacer(Modifier.height(10.dp))

            Text(
                text = summaryLine
                    ?: "Ya puedes explorar Liora. Conecta servicios o añade música local cuando quieras desde Ajustes.",
                color = OnboardingMatteColors.TextSecondary.copy(alpha = 0.88f),
                fontFamily = Inter,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .graphicsLayer {
                        val r = revealSlice(contentReveal.value, 0.18f, 0.70f)
                        alpha = r
                        translationY = with(density) { (1f - r) * 20.dp.toPx() }
                    },
            )

            Spacer(Modifier.height(26.dp))

            OnboardingCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val r = revealSlice(contentReveal.value, 0.30f, 0.84f)
                        alpha = r
                        translationY = with(density) { (1f - r) * 22.dp.toPx() }
                    },
                shape = RoundedCornerShape(20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(OnboardingMatteColors.Badge),
                        contentAlignment = Alignment.Center,
                    ) {
                        OnboardingSoftIcon(
                            icon = OnboardingIcons.PlayTutorial,
                            tint = OnboardingMatteColors.BadgeInk,
                            size = 18.dp,
                            contentDescription = "Tutorial de gestos",
                        )
                    }
                    Text(
                        text = "La primera vez que abras el reproductor completo verás un tutorial rápido de gestos.",
                        color = OnboardingMatteColors.TextTertiary,
                        fontFamily = Inter,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
            }

            Spacer(Modifier.weight(1.15f))

            OnboardingPillButton(
                text = "Ir a Liora",
                onClick = {
                    if (onEnterAppFromRect != null) {
                        onEnterAppFromRect(enterButtonBounds)
                    } else {
                        triggerEnterAppHaptic(context)
                        onEnterApp()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .onGloballyPositioned { coords ->
                        enterButtonBounds = coords.boundsInWindow()
                    }
                    .graphicsLayer {
                        val r = revealSlice(contentReveal.value, 0.42f, 1.0f)
                        val s = lerpDone(0.94f, 1f, r)
                        alpha = r
                        scaleX = s
                        scaleY = s
                        translationY = with(density) { (1f - r) * 24.dp.toPx() }
                    },
            )

            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun CheckmarkClusterBurstOverlay(
    centerProvider: () -> Offset?,
    progressProvider: () -> Float,
    backdropColor: Color,
    inkColor: Color,
    modifier: Modifier = Modifier,
) {
    val checkArt = remember { buildCheckGlyphArt() }
    val particles = remember { generateCheckParticles() }

    val density = LocalDensity.current
    val badgeRadiusPx = with(density) { 36.dp.toPx() }
    val glowMaxRadiusPx = with(density) { 170.dp.toPx() }
    val sonarStrokeMaxPx = with(density) { 2.0.dp.toPx() }
    val sonarStrokeMinPx = with(density) { 0.55.dp.toPx() }
    val echoRingStrokePx = with(density) { 1.0.dp.toPx() }
    val dpToPx = density.density

    // Tres planos sólidos (sin contorno): gris medio -> claro -> blanco para mantener profundidad
    val tierFills = remember(backdropColor, inkColor) {
        arrayOf(
            lerp(backdropColor, inkColor, 0.42f),
            lerp(backdropColor, inkColor, 0.72f),
            lerp(backdropColor, inkColor, 0.98f),
        )
    }
    val tierFillAlphas = remember { floatArrayOf(0.55f, 0.78f, 0.96f) }

    Canvas(modifier = modifier) {
        val progress = progressProvider()
        if (progress <= 0.0005f || progress >= 0.9995f) return@Canvas

        val center = centerProvider() ?: Offset(size.width / 2f, size.height * 0.40f)
        val timeSec = progress * BURST_DURATION_SEC

        // 1. Destello suave en el origen (acompaña el instante en que brota el cúmulo)
        if (progress < 0.48f) {
            val u = (progress / 0.48f).coerceIn(0f, 1f)
            val glowIn = (u / 0.10f).coerceIn(0f, 1f)
            val glowOut = (1f - u).pow(1.9f)
            val glowAlpha = glowIn * glowOut * 0.22f
            if (glowAlpha > 0.002f) {
                val radius = lerpDone(badgeRadiusPx * 1.1f, glowMaxRadiusPx, RevealOutEasing.transform(u))
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to inkColor.copy(alpha = glowAlpha),
                        0.45f to inkColor.copy(alpha = glowAlpha * 0.42f),
                        1.0f to Color.Transparent,
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }

        // 2. Un único sonar discreto con borde de palomita + aro tenue de eco
        if (progress < 0.56f) {
            val u = (progress / 0.56f).coerceIn(0f, 1f)
            val expand = 1f - (1f - u).pow(2.65f)
            val fade = (u / 0.10f).coerceIn(0f, 1f) * (1f - u).pow(1.55f)

            if (fade > 0.003f) {
                val maxSpan = min(size.width, size.height) * 0.68f
                val targetSpan = lerpDone(badgeRadiusPx * 2.15f, maxSpan, expand)
                val sonarScale = targetSpan / CHECK_VISUAL_SPAN
                val strokePx = lerpDone(sonarStrokeMaxPx, sonarStrokeMinPx, expand)

                translate(left = center.x, top = center.y) {
                    scale(scaleX = sonarScale, scaleY = sonarScale, pivot = Offset.Zero) {
                        drawPath(
                            path = checkArt.centerline,
                            color = inkColor.copy(alpha = fade * 0.30f),
                            style = Stroke(
                                width = strokePx / sonarScale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }

                // Aro sutil concéntrico que acompaña la expansión de la palomita
                drawCircle(
                    color = inkColor.copy(alpha = fade * 0.10f),
                    radius = targetSpan * 0.62f,
                    center = center,
                    style = Stroke(width = echoRingStrokePx * lerpDone(1.0f, 0.55f, expand)),
                )
            }
        }

        // 3. Cúmulo único de palomitas sólidas que estalla, se abre, despeja el centro y cae girando
        val invDrag = 1f / AIR_DRAG
        val terminalVy = GRAVITY_DP * invDrag

        for (i in particles.indices) {
            val p = particles[i]
            val localT = timeSec - p.spawnDelaySec
            if (localT <= 0f || localT >= p.lifeSec) continue

            val lifeU = (localT / p.lifeSec).coerceIn(0f, 1f)
            val expTerm = exp(-AIR_DRAG * localT)
            val dragDistFactor = (1f - expTerm) * invDrag

            val xDp = p.x0Dp + p.vxDpPerSec * dragDistFactor
            val yDp = p.y0Dp + terminalVy * localT + (p.vyDpPerSec - terminalVy) * dragDistFactor

            val px = center.x + xDp * dpToPx
            val py = center.y + yDp * dpToPx

            // Omite las que ya salieron del área visible
            val marginPx = p.sizeDp * dpToPx * 1.4f
            if (px < -marginPx || px > size.width + marginPx || py > size.height + marginPx) {
                continue
            }

            // Entrada rápida con leve rebote -> caída y desvanecido suave en el tramo final
            val popScale = if (localT < 0.085f) {
                easeOutBackSubtle((localT / 0.085f).coerceIn(0f, 1f))
            } else {
                1f
            }
            val exitU = ((lifeU - 0.68f) / 0.32f).coerceIn(0f, 1f)
            val fade = 1f - exitU.pow(1.6f)
            if (fade <= 0.01f) continue

            val shrink = lerpDone(1f, 0.62f, exitU)
            val iconSizePx = p.sizeDp * dpToPx * popScale * shrink
            val drawScale = iconSizePx / CHECK_VISUAL_SPAN

            // Rotación más rápida al salir y suavizada por el arrastre del aire
            val spinFactor = dragDistFactor * 1.55f + localT * 0.25f
            val angleDeg = p.baseRotationDeg + p.spinDegPerSec * spinFactor

            // Leve ilusión de giro plano tipo confeti sin perder legibilidad
            val flipCos = cos(p.flipPhaseRad + p.flipSpeedRad * localT)
            val flipScaleX = lerpDone(0.46f, 1f, abs(flipCos))

            val tier = p.depthTier
            val fillColor = tierFills[tier].copy(alpha = tierFillAlphas[tier] * fade)

            translate(left = px, top = py) {
                rotate(degrees = angleDeg, pivot = Offset.Zero) {
                    scale(
                        scaleX = drawScale * flipScaleX,
                        scaleY = drawScale,
                        pivot = Offset.Zero,
                    ) {
                        drawPath(path = checkArt.filled, color = fillColor)
                    }
                }
            }
        }
    }
}

/**
 * Construye una sola vez la palomita sólida redondeada (rellena, sin borde exterior).
 */
private fun buildCheckGlyphArt(): CheckGlyphArt {
    val centerline = LioraSoftShapes.softOpenPolyline(
        points = listOf(
            Offset(-6.4f, 0.3f),
            Offset(-2.0f, 4.7f),
            Offset(6.8f, -4.7f),
        ),
        radius = 2.4f,
    )
    val filledPaint = AndroidPaint().apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = 3.5f // Grosor sólido y gordito al estilo Liora Soft Icons
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    val filledAndroid = AndroidPath()
    filledPaint.getFillPath(centerline.asAndroidPath(), filledAndroid)

    return CheckGlyphArt(
        centerline = centerline,
        filled = filledAndroid.asComposePath(),
    )
}

/**
 * Semilla fija para una dispersión equilibrada y repetible:
 * núcleo denso al inicio que se abre en cúpula, despeja el centro y cae abriendo los lados.
 */
private fun generateCheckParticles(): List<CheckParticle> {
    val rng = Random(20261221)
    val list = ArrayList<CheckParticle>(PARTICLE_COUNT)

    for (i in 0 until PARTICLE_COUNT) {
        val isCore = i < (PARTICLE_COUNT * 0.64f).toInt()
        val depthTier = when {
            i < (PARTICLE_COUNT * 0.28f).toInt() -> 0
            i < (PARTICLE_COUNT * 0.68f).toInt() -> 1
            else -> 2
        }

        // Distribución radial con leve preferencia hacia arriba y los lados (forma de domo)
        val angleDeg = when {
            i % 10 < 6 -> lerpDone(-164f, -16f, rng.nextFloat())
            i % 10 < 8 -> if (rng.nextBoolean()) {
                lerpDone(-16f, 42f, rng.nextFloat())
            } else {
                lerpDone(138f, 196f, rng.nextFloat())
            }
            else -> lerpDone(42f, 138f, rng.nextFloat())
        }
        val rad = angleDeg * (PI / 180.0)

        val baseSpeed = when (depthTier) {
            0 -> lerpDone(210f, 390f, rng.nextFloat())
            1 -> lerpDone(280f, 490f, rng.nextFloat())
            else -> lerpDone(340f, 580f, rng.nextFloat())
        }
        val speed = if (isCore) baseSpeed * lerpDone(0.75f, 1.05f, rng.nextFloat()) else baseSpeed

        val sizeDp = when (depthTier) {
            0 -> lerpDone(12.5f, 16.5f, rng.nextFloat())
            1 -> lerpDone(16.5f, 21.0f, rng.nextFloat())
            else -> lerpDone(20.5f, 26.0f, rng.nextFloat())
        }

        val spawnDelay = if (isCore) {
            lerpDone(0.00f, 0.055f, rng.nextFloat())
        } else {
            lerpDone(0.045f, 0.145f, rng.nextFloat())
        }

        val lifeSec = lerpDone(1.45f, 2.22f, rng.nextFloat())

        list.add(
            CheckParticle(
                spawnDelaySec = spawnDelay,
                lifeSec = lifeSec,
                x0Dp = lerpDone(-16f, 16f, rng.nextFloat()),
                y0Dp = lerpDone(-14f, 14f, rng.nextFloat()),
                vxDpPerSec = cos(rad).toFloat() * speed,
                vyDpPerSec = sin(rad).toFloat() * speed - lerpDone(45f, 125f, rng.nextFloat()),
                sizeDp = sizeDp,
                baseRotationDeg = lerpDone(-180f, 180f, rng.nextFloat()),
                spinDegPerSec = (if (rng.nextBoolean()) 1f else -1f) *
                        lerpDone(120f, 320f, rng.nextFloat()),
                flipPhaseRad = lerpDone(0f, (PI * 2.0).toFloat(), rng.nextFloat()),
                flipSpeedRad = lerpDone(2.2f, 5.2f, rng.nextFloat()),
                depthTier = depthTier,
            ),
        )
    }

    // Ordenadas de atrás hacia adelante para evitar saltos de superposición
    list.sortBy { it.depthTier }
    return list
}

@Composable
private fun AnimatedSoftCheckIcon(
    progressProvider: () -> Float,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val checkLayer = remember { OnboardingIcons.Check.layers.firstOrNull() }
    val pathMeasure = remember { PathMeasure() }
    val segmentPath = remember { Path() }

    if (checkLayer == null) {
        OnboardingSoftIcon(
            icon = OnboardingIcons.Check,
            tint = tint,
            size = 34.dp,
            modifier = modifier,
        )
        return
    }

    Canvas(modifier = modifier) {
        val progress = progressProvider().coerceIn(0f, 1f)
        if (progress <= 0.01f) return@Canvas

        val uniformScale = min(size.width, size.height) / SOFT_ICON_VP
        val offsetX = (size.width - SOFT_ICON_VP * uniformScale) * 0.5f
        val offsetY = (size.height - SOFT_ICON_VP * uniformScale) * 0.5f

        pathMeasure.setPath(checkLayer.path, false)
        val totalLength = pathMeasure.length
        if (totalLength <= 0f) return@Canvas

        segmentPath.reset()
        pathMeasure.getSegment(0f, totalLength * progress, segmentPath, true)

        translate(left = offsetX, top = offsetY) {
            scale(scaleX = uniformScale, scaleY = uniformScale, pivot = Offset.Zero) {
                drawPath(
                    path = segmentPath,
                    color = tint,
                    style = checkLayer.style,
                )
            }
        }
    }
}

private fun resolvePermittedVibrator(context: Context): Vibrator? {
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

    return vibrator.takeIf { it.hasVibrator() }
}

private fun dispatchDoneVibration(vibrator: Vibrator, effect: VibrationEffect) {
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
}

private fun triggerDoneCelebrationHaptics(context: Context): Vibrator? =
    runCatching {
        val vibrator = resolvePermittedVibrator(context) ?: return null
        val effect = if (vibrator.hasAmplitudeControl()) {
            // Golpe del badge -> estallido del cúmulo -> cascada suave al dispersarse las palomitas
            val timings = longArrayOf(
                24, 38,
                68, 48,
                40, 56,
                26, 68,
                20, 74,
                16, 86,
                14,
            )
            val amplitudes = intArrayOf(
                125, 0,
                255, 0,
                185, 0,
                120, 0,
                80, 0,
                48, 0,
                28,
            )
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        } else {
            val timings = longArrayOf(
                20, 46,
                58, 60,
                32, 74,
                18, 92,
                14,
            )
            val amplitudes = intArrayOf(
                255, 0,
                255, 0,
                255, 0,
                255, 0,
                255,
            )
            VibrationEffect.createWaveform(timings, amplitudes, -1)
        }
        dispatchDoneVibration(vibrator, effect)
        vibrator
    }.getOrNull()

private fun triggerEnterAppHaptic(context: Context) {
    runCatching {
        val vibrator = resolvePermittedVibrator(context) ?: return
        val amp = if (vibrator.hasAmplitudeControl()) 215 else VibrationEffect.DEFAULT_AMPLITUDE
        dispatchDoneVibration(vibrator, VibrationEffect.createOneShot(26L, amp))
    }
}

private fun easeOutBackStrong(t: Float): Float {
    val c1 = 1.85f
    val c3 = c1 + 1f
    val x = t - 1f
    return (1f + c3 * x * x * x + c1 * x * x).coerceAtLeast(0f)
}

private fun easeOutBackSubtle(t: Float): Float {
    val c1 = 1.15f
    val c3 = c1 + 1f
    val x = t - 1f
    return (1f + c3 * x * x * x + c1 * x * x).coerceAtLeast(0f)
}

private fun revealSlice(t: Float, start: Float, end: Float): Float {
    val u = ((t - start) / (end - start)).coerceIn(0f, 1f)
    return RevealOutEasing.transform(u)
}

private fun lerpDone(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction