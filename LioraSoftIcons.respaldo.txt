package com.liora.android.ui.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

// -----------------------------------------------------------------------------
// 1. NÃšCLEO GEOMÃ‰TRICO SUAVE ("cero puntas")
// -----------------------------------------------------------------------------

private fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Construye un polÃ­gono cerrado donde cada vÃ©rtice se suaviza con `quadraticTo`
 * y queda protegido contra divisiones entre cero o radios mayores al lado.
 */
private fun softPolygon(
    points: List<Offset>,
    cornerRadius: Float,
): Path = Path().apply {
    val n = points.size
    if (n < 3) return@apply
    for (i in 0 until n) {
        val prev = points[(i - 1 + n) % n]
        val corner = points[i]
        val next = points[(i + 1) % n]

        val into = corner - prev
        val out = next - corner
        val intoLen = into.getDistance().coerceAtLeast(0.0001f)
        val outLen = out.getDistance().coerceAtLeast(0.0001f)

        // Hasta 45% de cada lado para permitir triÃ¡ngulos y estrellas muy regordetes
        val r = minOf(cornerRadius, intoLen * 0.45f, outLen * 0.45f)
        val a = corner - (into / intoLen) * r
        val b = corner + (out / outLen) * r

        if (i == 0) moveTo(a.x, a.y) else lineTo(a.x, a.y)
        quadraticTo(corner.x, corner.y, b.x, b.y)
    }
    close()
}

private fun subtract(base: Path, cutout: Path): Path =
    Path().apply { op(base, cutout, PathOperation.Difference) }

private fun unite(a: Path, b: Path): Path =
    Path().apply { op(a, b, PathOperation.Union) }

// -----------------------------------------------------------------------------
// 2. TRANSPORTE ANIMADO (100% Liora, sin XMLs externos)
// -----------------------------------------------------------------------------

private const val PLAY_SQUASH_MIN = 0.52f
private const val PLAY_VIEWPORT_HEIGHT = 16.0f
private const val SKIP_TRIANGLE_WIDTH = 9.05f
private const val SKIP_STEP = 9.6f
private const val SKIP_PAIR_WIDTH = SKIP_STEP + SKIP_TRIANGLE_WIDTH

private object LioraTransportPaths {
    /** TriÃ¡ngulo regordete (radio 3.6 sobre altura ~16): Ã³pticamente centrado en x=12 */
    val playTriangle: Path by lazy {
        softPolygon(
            points = listOf(
                Offset(7.7f, 2.6f),
                Offset(21.7f, 12.0f),
                Offset(7.7f, 21.4f),
            ),
            cornerRadius = 3.6f,
        )
    }

    /** TriÃ¡ngulo unitario para Skip (esquina izq en x=0, centrado en y=12) */
    val skipTriangle: Path by lazy {
        softPolygon(
            points = listOf(
                Offset(0f, 6.2f),
                Offset(10.0f, 12.0f),
                Offset(0f, 17.8f),
            ),
            cornerRadius = 2.2f,
        )
    }
}

@Stable
class LioraPlayState(isPlaying: Boolean) {
    val squash = Animatable(1f)
    var showPause by mutableStateOf(isPlaying)
        private set

    suspend fun swapTo(isPlaying: Boolean) {
        if (isPlaying == showPause && squash.value == 1f) return
        squash.animateTo(PLAY_SQUASH_MIN, tween(105, easing = FastOutLinearInEasing))
        showPause = isPlaying
        // Rebote elÃ¡stico suave (un pelÃ­n menos loco que 0.34f para sentirse premium)
        squash.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 420f))
    }
}

@Composable
fun rememberLioraPlayState(isPlaying: Boolean): LioraPlayState {
    val state = remember { LioraPlayState(isPlaying) }
    LaunchedEffect(isPlaying) { state.swapTo(isPlaying) }
    return state
}

@Composable
fun LioraSoftPlayPause(
    isPlaying: Boolean,
    tint: Color = Color.White,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val state = rememberLioraPlayState(isPlaying)
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = if (isPlaying) "Pausar" else "Reproducir" },
    ) {
        val unit = this.size.minDimension / 24f
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val s = state.squash.value

        withTransform({ scale(s, s, Offset(cx, cy)) }) {
            if (state.showPause) {
                // Dos cÃ¡psulas sÃºper suaves con puntas 100% redondeadas
                val playH = PLAY_VIEWPORT_HEIGHT * unit
                val barW = playH * 0.28f
                val barH = playH * 0.88f
                val gap = playH * 0.19f
                val r = CornerRadius(barW / 2f)
                drawRoundRect(tint, Offset(cx - gap / 2f - barW, cy - barH / 2f), Size(barW, barH), r)
                drawRoundRect(tint, Offset(cx + gap / 2f, cy - barH / 2f), Size(barW, barH), r)
            } else {
                withTransform({
                    translate(cx - 12f * unit, cy - 12f * unit)
                    scale(unit, unit, Offset.Zero)
                }) {
                    drawPath(LioraTransportPaths.playTriangle, tint)
                }
            }
        }
    }
}

@Stable
class LioraSkipState {
    val position = Animatable(0f)
    var target by mutableIntStateOf(0)
        private set

    suspend fun step() {
        target += 1
        position.animateTo(target.toFloat(), spring(dampingRatio = 0.60f, stiffness = 320f))
    }

    fun phase(): Float {
        val f = position.value - (target - 1)
        return if (f >= 0f) f else position.value - floor(position.value)
    }
}

@Composable
fun rememberLioraSkipState(): LioraSkipState = remember { LioraSkipState() }

/**
 * Doble triÃ¡ngulo gordito deslizable: el de adelante se encoge y desaparece,
 * el de atrÃ¡s avanza, y nace uno nuevo atrÃ¡s.
 */
@Composable
fun LioraSoftSkip(
    state: LioraSkipState,
    backwards: Boolean,
    tint: Color = Color.White,
    width: Dp = 36.dp,
    modifier: Modifier = Modifier,
) {
    val aspect = 12f / SKIP_PAIR_WIDTH
    Canvas(
        modifier = modifier
            .size(width = width, height = width * aspect)
            .semantics { contentDescription = if (backwards) "Anterior" else "Siguiente" },
    ) {
        val unit = this.size.width / SKIP_PAIR_WIDTH
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val phase = state.phase().coerceAtLeast(0f)
        val gone = phase.coerceAtMost(1f)
        val startX = cx - (SKIP_PAIR_WIDTH * unit) / 2f

        withTransform({ if (backwards) scale(-1f, 1f, Offset(cx, cy)) }) {
            // 1. Nuevo triÃ¡ngulo creciendo atrÃ¡s
            drawScaledSkipTri(
                x = startX,
                cy = cy,
                unit = unit,
                scale = phase,
                alpha = (phase * 2.4f).coerceIn(0f, 1f),
                color = tint,
            )
            // 2. El trasero avanzando suavemente al frente
            drawScaledSkipTri(
                x = startX + SKIP_STEP * unit * phase,
                cy = cy,
                unit = unit,
                scale = 1f,
                alpha = 1f,
                color = tint,
            )
            // 3. El frontal saliendo y encogiendose
            if (gone < 1f) {
                drawScaledSkipTri(
                    x = startX + SKIP_STEP * unit * (1f + 0.78f * gone),
                    cy = cy,
                    unit = unit,
                    scale = 1f - gone,
                    alpha = 1f - gone,
                    color = tint,
                )
            }
        }
    }
}

private fun DrawScope.drawScaledSkipTri(
    x: Float,
    cy: Float,
    unit: Float,
    scale: Float,
    alpha: Float,
    color: Color,
) {
    if (scale <= 0.002f || alpha <= 0.002f) return
    val halfW = (SKIP_TRIANGLE_WIDTH * unit) / 2f
    withTransform({
        scale(scale, scale, Offset(x + halfW, cy))
        translate(x, cy - 12f * unit)
        scale(unit, unit, Offset.Zero)
    }) {
        drawPath(LioraTransportPaths.skipTriangle, color, alpha = alpha)
    }
}

// -----------------------------------------------------------------------------
// 3. BOCINAS SOFT CON ONDAS Y ECO (100% redondeadas)
// -----------------------------------------------------------------------------

private const val SPEAKER_WAVE_CX = 0.36f
private val SPEAKER_WAVE_RADII = floatArrayOf(0.45f, 0.69f, 0.93f)
private const val SPEAKER_WAVE_HALF_DEG = 35f
private const val SPEAKER_STROKE_RATIO = 0.13f

private fun buildSoftSpeakerBody(h: Float): Path {
    val cy = h / 2f
    val back = 0.21f * h // MÃ¡s gordita que 0.19f para un look mÃ¡s "cute"
    return softPolygon(
        points = listOf(
            Offset(0f, cy - back),
            Offset(0.24f * h, cy - back),
            Offset(0.58f * h, 0f),
            Offset(0.58f * h, h),
            Offset(0.24f * h, cy + back),
            Offset(0f, cy + back),
        ),
        cornerRadius = 0.125f * h,
    )
}

@Composable
fun LioraSoftSpeaker(
    level: Float,
    muted: Boolean,
    tint: Color = Color.White,
    height: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    val muteProgress = remember { Animatable(if (muted) 1f else 0f) }
    val echoProgress = remember { Animatable(1f) }
    var lastLevel by remember { mutableFloatStateOf(level) }

    LaunchedEffect(muted) {
        muteProgress.animateTo(
            targetValue = if (muted) 1f else 0f,
            animationSpec = tween(if (muted) 260 else 190, easing = FastOutSlowInEasing),
        )
    }
    LaunchedEffect(level) {
        if (!muted && level > lastLevel + 0.05f && echoProgress.value > 0.3f) {
            launch {
                echoProgress.snapTo(0f)
                echoProgress.animateTo(1f, tween(520, easing = LinearOutSlowInEasing))
            }
        }
        lastLevel = level
    }

    Canvas(
        modifier = modifier
            .size(width = height * 1.45f, height = height)
            .semantics { contentDescription = if (muted) "Silenciado" else "Volumen" },
    ) {
        val h = this.size.height
        val cy = h / 2f
        val body = buildSoftSpeakerBody(h)
        val stroke = Stroke(width = SPEAKER_STROKE_RATIO * h, cap = StrokeCap.Round)
        val mute = muteProgress.value
        val echo = echoProgress.value
        val pop = 1f + 0.10f * sin(PI.toFloat() * (echo / 0.35f).coerceIn(0f, 1f))

        translate(left = 0.08f * h, top = 0f) {
            scale(pop, pop, Offset(0.55f * h, cy)) {
                drawPath(body, tint, alpha = 1f - 0.42f * mute)

                val waveCenter = Offset(SPEAKER_WAVE_CX * h, cy)
                if (mute > 0.01f) {
                    val start = Offset(-0.04f * h, -0.05f * h)
                    val end = Offset(0.72f * h, 1.05f * h)
                    drawLine(
                        color = tint,
                        start = start,
                        end = start + (end - start) * mute,
                        strokeWidth = SPEAKER_STROKE_RATIO * h,
                        cap = StrokeCap.Round,
                    )
                }

                var outerLit = 0
                SPEAKER_WAVE_RADII.forEachIndexed { idx, ratio ->
                    val lit = ((level.coerceIn(0f, 1f) * 3f) - idx).coerceIn(0f, 1f)
                    if (lit > 0f) outerLit = idx
                    val waveAlpha = (1f - mute) * (0.28f + 0.72f * lit)
                    if (waveAlpha > 0.01f) {
                        val r = ratio * h
                        drawArc(
                            color = tint,
                            startAngle = -SPEAKER_WAVE_HALF_DEG,
                            sweepAngle = SPEAKER_WAVE_HALF_DEG * 2f,
                            useCenter = false,
                            topLeft = Offset(waveCenter.x - r, waveCenter.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = stroke,
                            alpha = waveAlpha,
                        )
                    }
                }

                if (!muted && echo < 1f) {
                    val r = SPEAKER_WAVE_RADII[outerLit] * h
                    for (k in 0..1) {
                        val t = ((echo - 0.2f * k) / 0.8f).coerceIn(0f, 1f)
                        if (t <= 0f || t >= 1f) continue
                        val shift = 0.38f * h * smoothstep(t)
                        drawArc(
                            color = tint,
                            startAngle = -SPEAKER_WAVE_HALF_DEG,
                            sweepAngle = SPEAKER_WAVE_HALF_DEG * 2f,
                            useCenter = false,
                            topLeft = Offset(waveCenter.x + shift - r, waveCenter.y - r),
                            size = Size(r * 2f, r * 2f),
                            style = stroke,
                            alpha = 0.82f * (1f - t),
                        )
                    }
                }
            }
        }
    }
}
