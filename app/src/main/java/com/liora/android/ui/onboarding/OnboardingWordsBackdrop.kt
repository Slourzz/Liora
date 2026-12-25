package com.liora.android.ui.onboarding

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil

data class OnboardingWordBand(
    val words: List<String>,
    val durationMs: Int,
    val reverse: Boolean,
)

val LIORA_WELCOME_BANDS = listOf(
    OnboardingWordBand(
        words = listOf("BIENVENIDO", "WELCOME", "BIENVENUE", "BENVENUTO"),
        durationMs = 34_000,
        reverse = false,
    ),
    OnboardingWordBand(
        words = listOf("ようこそ", "환영해요", "欢迎", "BEM-VINDO"),
        durationMs = 40_000,
        reverse = true,
    ),
    OnboardingWordBand(
        words = listOf("WILLKOMMEN", "ยินดีต้อนรับ", "WELKOM", "VÄLKOMMEN"),
        durationMs = 36_000,
        reverse = false,
    ),
    OnboardingWordBand(
        words = listOf("مرحباً", "WITAMY", "ΚΑΛΩΣ ΟΡΙΣΑΤΕ", "WELCOME"),
        durationMs = 42_000,
        reverse = true,
    ),
    OnboardingWordBand(
        words = listOf("BIENVENIDO", "欢迎", "BENVENUTO", "ようこそ"),
        durationMs = 38_000,
        reverse = false,
    ),
)

val LIORA_DONE_BANDS = listOf(
    OnboardingWordBand(
        words = listOf("LISTO", "ALL SET", "READY", "PRÊT"),
        durationMs = 26_000,
        reverse = false,
    ),
    OnboardingWordBand(
        words = listOf("準備完了", "준비 완료", "就绪", "PRONTO"),
        durationMs = 32_000,
        reverse = true,
    ),
    OnboardingWordBand(
        words = listOf("BEREIT", "พร้อมแล้ว", "KLAAR", "REDO"),
        durationMs = 28_000,
        reverse = false,
    ),
    OnboardingWordBand(
        words = listOf("جاهز", "GOTOWE", "ΕΤΟΙΜΟ", "ALL SET"),
        durationMs = 34_000,
        reverse = true,
    ),
    OnboardingWordBand(
        words = listOf("LISTO", "就绪", "PRONTO", "READY"),
        durationMs = 30_000,
        reverse = false,
    ),
)

/**
 * Fondo editorial con matriz de puntos sutil y filas de "bienvenida" en contorno
 * hueco exterior (sin líneas internas de fuentes variables ni uniones CJK/Thai/Árabe).
 */
@Composable
fun OnboardingWordsBackdrop(
    modifier: Modifier = Modifier,
    backgroundColor: Color = OnboardingMatteColors.Background,
    inkColor: Color = OnboardingMatteColors.TextPrimary,
    dotAlpha: Float = 0.045f,
    wordAlpha: Float = 0.065f,
    fontSize: TextUnit = 88.sp,
    strokeWidth: Dp = 1.4.dp,
    animate: Boolean = true,
    bands: List<OnboardingWordBand> = LIORA_WELCOME_BANDS,
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context, animate) {
        if (!animate) {
            false
        } else {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) > 0f
            }.getOrDefault(true)
        }
    }

    val strokePx = with(LocalDensity.current) { strokeWidth.toPx() }
    val textMeasurer = rememberTextMeasurer(cacheSize = 0)
    val opaqueInk = inkColor.copy(alpha = 1f)
    val finalWordAlpha = (wordAlpha * inkColor.alpha).coerceIn(0f, 1f)

    // Se mide SIN drawStyle = Stroke para que el pase de recorte (Fill + DstOut)
    // no herede el Stroke del layoutResult.
    val baseStyle = MaterialTheme.typography.displayLarge.copy(
        fontSize = fontSize,
        lineHeight = fontSize * 1.02f,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.sp,
        color = opaqueInk,
    )

    val outerStroke = remember(strokePx) {
        Stroke(
            width = strokePx * 2f,
            miter = 8f,
            join = StrokeJoin.Round,
        )
    }

    val wordGap = (36.dp - strokeWidth * 2).coerceAtLeast(16.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .clipToBounds()
            .clearAndSetSemantics {},
    ) {
        // Capa 1: cuadrícula sutil de puntos
        DotMatrixLayer(
            color = inkColor.copy(alpha = dotAlpha),
            spacing = 22.dp,
            radius = 1.dp,
            modifier = Modifier.fillMaxSize(),
        )

        // Capa 2: filas en contorno limpio con desplazamiento continuo en GPU
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy((-4).dp, Alignment.CenterVertically),
        ) {
            bands.forEach { band ->
                OutlinedMarqueeBand(
                    words = band.words,
                    textStyle = baseStyle,
                    textMeasurer = textMeasurer,
                    strokeColor = opaqueInk,
                    outerStroke = outerStroke,
                    strokePx = strokePx,
                    wordAlpha = finalWordAlpha,
                    wordGap = wordGap,
                    durationMs = band.durationMs,
                    reverse = band.reverse,
                    animate = animationsEnabled,
                )
            }
        }

        // Capa 3: desvanecido arriba y abajo para proteger cabecera y botones
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to backgroundColor,
                        0.18f to backgroundColor.copy(alpha = 0.35f),
                        0.32f to Color.Transparent,
                        0.70f to Color.Transparent,
                        0.88f to backgroundColor.copy(alpha = 0.85f),
                        1.0f to backgroundColor,
                    ),
                ),
        )
    }
}

@Composable
private fun DotMatrixLayer(
    color: Color,
    spacing: Dp,
    radius: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val stepPx = spacing.toPx()
        val radiusPx = radius.toPx()
        val startX = stepPx / 2f
        val startY = stepPx / 2f

        var y = startY
        while (y < size.height) {
            var x = startX
            while (x < size.width) {
                drawCircle(
                    color = color,
                    radius = radiusPx,
                    center = Offset(x, y),
                )
                x += stepPx
            }
            y += stepPx
        }
    }
}

@Composable
private fun OutlinedMarqueeBand(
    words: List<String>,
    textStyle: TextStyle,
    textMeasurer: TextMeasurer,
    strokeColor: Color,
    outerStroke: Stroke,
    strokePx: Float,
    wordAlpha: Float,
    wordGap: Dp,
    durationMs: Int,
    reverse: Boolean,
    animate: Boolean,
) {
    var segmentWidthPx by remember { mutableIntStateOf(0) }

    val progress = if (animate) {
        val transition = rememberInfiniteTransition(label = "welcome_band")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "band_offset",
        )
        animated
    } else {
        0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clipToBounds(),
    ) {
        Row(
            modifier = Modifier
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .graphicsLayer {
                    val width = segmentWidthPx.toFloat()
                    translationX = if (width <= 0f) {
                        0f
                    } else if (reverse) {
                        -(1f - progress) * width
                    } else {
                        -progress * width
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(3) { copyIndex ->
                Row(
                    modifier = if (copyIndex == 0) {
                        Modifier.onSizeChanged { segmentWidthPx = it.width }
                    } else {
                        Modifier
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    words.forEach { word ->
                        OutlinedWord(
                            word = word,
                            textStyle = textStyle,
                            textMeasurer = textMeasurer,
                            strokeColor = strokeColor,
                            outerStroke = outerStroke,
                            strokePx = strokePx,
                            wordAlpha = wordAlpha,
                            modifier = Modifier.padding(end = wordGap),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlinedWord(
    word: String,
    textStyle: TextStyle,
    textMeasurer: TextMeasurer,
    strokeColor: Color,
    outerStroke: Stroke,
    strokePx: Float,
    wordAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val layoutResult = remember(word, textStyle, textMeasurer) {
        textMeasurer.measure(
            text = word,
            style = textStyle,
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Visible,
        )
    }

    val padPx = ceil(strokePx).toInt() + 4
    val widthDp = with(density) { (layoutResult.size.width + padPx * 2).toDp() }
    val heightDp = with(density) { (layoutResult.size.height + padPx * 2).toDp() }
    val topLeft = Offset(padPx.toFloat(), padPx.toFloat())

    Canvas(
        modifier = modifier
            .size(width = widthDp, height = heightDp)
            .graphicsLayer {
                alpha = wordAlpha
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        // 1. Trazo doble (la mitad interior y todas las piezas superpuestas se borran abajo)
        drawText(
            textLayoutResult = layoutResult,
            color = strokeColor,
            topLeft = topLeft,
            drawStyle = outerStroke,
        )
        // 2. Recorte del relleno real: deja únicamente la silueta exterior hueca
        drawText(
            textLayoutResult = layoutResult,
            color = Color.Black,
            topLeft = topLeft,
            drawStyle = Fill,
            blendMode = BlendMode.DstOut,
        )
    }
}