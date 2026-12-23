package com.liora.android.ui.lyrics.lyrics.lyra.renderer

import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.liora.android.data.model.LyricWord
import com.liora.android.ui.lyrics.lyrics.lyra.engine.LyraElementState
import com.liora.android.ui.lyrics.lyrics.lyra.engine.LyraWordFrame
import java.text.BreakIterator
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renderizador de letras palabra por palabra (modos Normal y Simple), modelado sobre AMLL
 * (packages/core/src/lyric-player/dom/lyric-line.ts):
 *
 * - Revelado con máscara: gradiente bright -> dark que recorre la palabra de -fade a +ancho,
 *   así que en progreso 0 la palabra está 100 % apagada y en progreso 1 100 % encendida.
 * - Float: cada palabra sube suavemente (ease-out) durante max(1 s, duración de la palabra).
 * - Énfasis: palabras >= 1 s (y 2..7 letras si no son CJK) animan cada letra con stagger,
 *   escala y elevación extra, con curva de subida/bajada en dos fases.
 * - Todo el tiempo sale de la posición real del audio (positionMs), no de un reloj local,
 *   así que seek, pausa y reanudación quedan consistentes.
 *
 * Rendimiento: las palabras "en reposo" (pendientes o ya terminadas) se pintan en UNA sola
 * pasada por grupo (clip con la unión de sus rectángulos). Solo las palabras que se están
 * animando pagan una pasada propia.
 *
 * Si [positionMs] no se pasa (NaN) o vale <= 0, cae a los frames del engine (menos suave).
 */
@Composable
internal fun LyraWordMaskText(
    text: String,
    words: List<LyricWord>,
    frames: List<LyraWordFrame>,
    wordByWord: Boolean,
    dimColor: Color,
    brightColor: Color,
    fallbackColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    fillWidth: Boolean = true,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    positionMs: () -> Double = NoPosition,
    /** Las voces de fondo suben el doble (AMLL: isBG). */
    isBackground: Boolean = false,
    tightFeather: Boolean = false,
) {
    val spans = remember(text, words) {
        mapAmllWordSpans(text, words, isBackground)
    }

    val hasValidFrames =
        wordByWord &&
                spans != null &&
                words.isNotEmpty() &&
                frames.size == words.size

    // Holder normal (no State): escribir un State durante la composición que ya lo leyó
    // provoca una recomposición extra por cada cambio de frames.
    val lastFrames = remember(text, words) { FrameHolder() }
    if (hasValidFrames) {
        lastFrames.value = frames
    }

    val effectiveFrames = if (hasValidFrames) frames else lastFrames.value
    val hasSungProgress = hasValidFrames && frames.any {
        it.state == LyraElementState.Active || it.state == LyraElementState.Finished
    }

    val lineFloatEnvelope by animateFloatAsState(
        targetValue = if (hasSungProgress) 1f else 0f,
        animationSpec = tween(
            durationMillis = AMLL_LINE_SETTLE_MS,
            easing = AmllSettleEasing,
        ),
        label = "AmllLineFloatEnvelope",
    )

    val renderPhysics =
        spans != null &&
                effectiveFrames.size == words.size &&
                (hasValidFrames || lineFloatEnvelope > 0.001f)

    val effectiveBrightColor = if (hasValidFrames) {
        brightColor
    } else {
        lerp(fallbackColor, brightColor, lineFloatEnvelope)
    }
    val effectiveDimColor = if (hasValidFrames) {
        dimColor
    } else {
        lerp(fallbackColor, dimColor, lineFloatEnvelope)
    }

    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    // La geometría (rectángulos por palabra/letra) se calcula UNA vez por layout,
    // no en cada frame.
    val geometry = remember(textLayout, spans) {
        val layout = textLayout
        if (layout != null && spans != null) buildLineGeometry(layout, spans, text) else null
    }

    val tintPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
    }
    val glowPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val groupPath = remember { Path() }
    val scratch = remember(spans) { DrawScratch(spans?.size ?: 0) }

    val density = LocalDensity.current
    val fontSizePx = remember(fontSize, density) {
        with(density) { fontSize.toPx() }
    }

    // Se lee SOLO en la fase de dibujo: no recompone el texto en cada frame.
    val currentPosition = rememberUpdatedState(positionMs)

    val widthModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier
    val drawingPhysics = renderPhysics && spans != null && geometry != null

    Box(modifier = modifier.then(widthModifier)) {
        Text(
            text = text,
            // Con física activa el texto base es blanco opaco y cada palabra se tiñe
            // en una sola pasada con SRC_IN.
            color = if (drawingPhysics) Color.White else fallbackColor,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = fontWeight,
            fontSize = fontSize,
            lineHeight = lineHeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout ->
                textLayout = layout
                onTextLayout?.invoke(layout)
            },
            modifier = widthModifier.then(
                if (drawingPhysics && spans != null && geometry != null) {
                    Modifier.drawWithContent {
                        drawAmllWords(
                            geometry = geometry,
                            spans = spans,
                            frames = effectiveFrames,
                            positionNow = currentPosition.value.invoke(),
                            fontSizePx = fontSizePx,
                            envelope = lineFloatEnvelope,
                            dimArgb = effectiveDimColor.toArgb(),
                            brightArgb = effectiveBrightColor.toArgb(),
                            tintPaint = tintPaint,
                            glowPaint = glowPaint,
                            groupPath = groupPath,
                            scratch = scratch,
                            tightFeather = tightFeather,
                        )
                    }
                } else {
                    Modifier
                },
            ),
        )
    }
}

// ─────────────────────────────────────────────────────────────
// Constantes (valores AMLL reconstruidos: afínalos a gusto)
// ─────────────────────────────────────────────────────────────

private val NoPosition: () -> Double = { Double.NaN }

/** CSS `ease-out`, usado por AMLL en el float de cada palabra. */
private val AmllFloatEasing = CubicBezierEasing(0.0f, 0.0f, 0.58f, 1.0f)
private val AmllEmpRiseEasing = CubicBezierEasing(0.2f, 0.4f, 0.58f, 1.0f)
private val AmllEmpFallEasing = CubicBezierEasing(0.3f, 0.0f, 0.58f, 1.0f)
private val AmllSettleEasing = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1.0f)

private const val AMLL_LINE_SETTLE_MS = 650

/** Elevación final de una palabra cantada normal (em). AMLL: 0.05 em (×2 en BG). */
private const val AMLL_RISE_EM = 0.05f

/** Ancho del degradado del revelado (em). */
private const val AMLL_FEATHER_EM = 0.5f
private const val AMLL_TIGHT_FEATHER_EM = 0.28f

/** Margen vertical SOLO para la primera/última línea (acentos que se salen de la caja). */
private const val AMLL_CLIP_OVERSHOOT_EM = 0.35f

/*
 * Parámetros AMLL de énfasis (emphasize/index.ts):
 *   du = max(1000, duration)
 *   amount = (du/2000)^(√ si >1, ^3 si no) · 0.6 · (1.6 si es el último verso)
 *   blur   = (du/3000)^(√ si >1, ^3 si no) · 0.5 · (1.5 si es el último verso)
 * con topes amount ≤ 1.2, blur ≤ 0.8.
 */
private const val AMLL_EMPH_AMOUNT_SCALE = 0.6f
private const val AMLL_EMPH_BLUR_SCALE = 0.5f
private const val AMLL_EMPH_LAST_AMOUNT_SCALE = 1.6f
private const val AMLL_EMPH_LAST_BLUR_SCALE = 1.5f
private const val AMLL_EMPH_LAST_DURATION_SCALE = 1.2
private const val AMLL_EMPH_MAX_AMOUNT = 1.2
private const val AMLL_EMPH_MAX_BLUR = 0.8

/** El float de un carácter enfatizado dura 1.4× la animación de glow. */
private const val AMLL_EMPH_FLOAT_DURATION_SCALE = 1.4

/** Radio del text-shadow: min(0.3, blur·0.3) em. */
private const val AMLL_EMPH_SHADOW_RADIUS_EM = 0.3f
private const val AMLL_TIGHT_EMPH_SHADOW_RADIUS_EM = 0.22f

/** Desplazamientos laterales/verticales de la onda de énfasis (em por unidad de amount). */
private const val AMLL_EMPH_PUSH_X_EM = 0.03f
private const val AMLL_EMPH_LIFT_Y_EM = 0.04f
private const val AMLL_EMPH_SCALE_GAIN = 0.12f

private const val KIND_PENDING = 0
private const val KIND_SETTLED = 1
private const val KIND_ANIMATED = 2

// ─────────────────────────────────────────────────────────────
// Modelo
// ─────────────────────────────────────────────────────────────

private class FrameHolder {
    var value: List<LyraWordFrame> = emptyList()
}

private class DrawScratch(size: Int) {
    val elapsed = DoubleArray(size)
    val progress = FloatArray(size)
    val kind = IntArray(size)
}

private class WordSpan(
    /** Rango de recorte: llega hasta el inicio de la siguiente palabra (sin huecos). */
    val clipStart: Int,
    val clipEnd: Int,
    /** Rango de glifos sin espacios en los extremos. */
    val wordStart: Int,
    val wordEnd: Int,
    val startMs: Long,
    val endMs: Long,
    val emphasized: Boolean,
    /** Duración de trabajo de AMLL: max(1000, duración); ×1.2 si es la última. */
    val du: Double,
    val amount: Float,
    val blur: Float,
    val staggerMs: Double,
    val charCount: Int,
    val isLastWord: Boolean,
    val isBackground: Boolean,
    /** Tiempo desde el inicio de la palabra a partir del cual ya no se mueve nada. */
    val settleMs: Double,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)

    /** Desplazamiento final del float normal (em). */
    val finalFloatEm: Float
        get() = if (isBackground) {
            -AMLL_RISE_EM * 2f
        } else {
            -AMLL_RISE_EM
        }
}

/** Fragmento de una palabra en UNA línea visual (una palabra puede partirse en dos). */
private class Seg(
    val clipLeft: Float,
    val clipTop: Float,
    val clipRight: Float,
    val clipBottom: Float,
    val extendLeft: Boolean,
    val extendRight: Boolean,
    val extendTop: Boolean,
    val extendBottom: Boolean,
    val glyphLeft: Float,
    /** Posición de este fragmento sobre el eje continuo de la palabra. */
    val axisOffset: Float,
)

private fun Seg.left(): Float = if (extendLeft) 0f else clipLeft
private fun Seg.right(width: Float): Float = if (extendRight) width else clipRight
private fun Seg.top(overshoot: Float): Float = if (extendTop) clipTop - overshoot else clipTop
private fun Seg.bottom(overshoot: Float): Float = if (extendBottom) clipBottom + overshoot else clipBottom

private class SpanGeometry(
    val segs: List<Seg>,
    val wordWidth: Float,
    /** Rangos (offsets del texto) de cada grafema, solo si la palabra se anima. */
    val charRanges: List<IntRange>?,
    /** [left0, right0, left1, right1, ...] solo si la palabra se anima letra a letra. */
    val charEdges: FloatArray?,
)

private class LineGeometry(val spans: List<SpanGeometry?>)

// ─────────────────────────────────────────────────────────────
// Mapeo de palabras y geometría
// ─────────────────────────────────────────────────────────────

private fun isCjkChar(ch: Char): Boolean =
    when (Character.UnicodeBlock.of(ch)) {
        Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS,
        Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A,
        Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B,
        Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS,
        Character.UnicodeBlock.HIRAGANA,
        Character.UnicodeBlock.KATAKANA,
        Character.UnicodeBlock.HANGUL_SYLLABLES -> true
        else -> false
    }

/** AMLL: >= 850 ms; si no es CJK, además entre 2 y 14 caracteres. */
private fun shouldEmphasizeAmll(wordText: String, durationMs: Long): Boolean {
    if (durationMs < 850L) return false
    val trimmed = wordText.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed.any(::isCjkChar)) return true
    return trimmed.length in 2..14 // incluye palabras largas sostenidas
}

/** Grafemas Unicode (emoji, acentos combinados, etc.) entre dos offsets. */
private fun graphemeRanges(text: String, from: Int, to: Int): List<IntRange> {
    if (from >= to || from < 0 || to > text.length) return emptyList()
    val word = text.substring(from, to)
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(word)
    val ranges = ArrayList<IntRange>(word.length)
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        if (start < end) ranges += (from + start) until (from + end)
        start = end
        end = iterator.next()
    }
    return ranges
}

private fun mapAmllWordSpans(
    text: String,
    words: List<LyricWord>,
    isBackground: Boolean,
): List<WordSpan>? {
    if (words.isEmpty()) return null

    val rawStarts = IntArray(words.size)
    val rawEnds = IntArray(words.size)
    var cursor = 0

    for (i in words.indices) {
        val wordText = words[i].text
        if (wordText.isEmpty()) return null

        var start = text.indexOf(wordText, cursor)
        var length = wordText.length
        if (start < 0) {
            // Tolerancia: la palabra puede traer un espacio que `text` no tiene.
            val trimmed = wordText.trim()
            if (trimmed.isEmpty()) return null
            start = text.indexOf(trimmed, cursor)
            length = trimmed.length
            if (start < 0) return null
        }
        rawStarts[i] = start
        rawEnds[i] = start + length
        cursor = start + length
    }

    return List(words.size) { i ->
        val raw = text.substring(rawStarts[i], rawEnds[i])
        val lead = raw.length - raw.trimStart().length
        val trail = raw.length - raw.trimEnd().length
        val wordStart = rawStarts[i] + lead
        val wordEnd = (rawEnds[i] - trail).coerceAtLeast(wordStart)

        val durationMs = (words[i].endMs - words[i].startMs).coerceAtLeast(0L)
        val charCount = graphemeRanges(text, wordStart, wordEnd)
            .size
            .coerceAtLeast(1)
        val emphasized = wordStart < wordEnd &&
                shouldEmphasizeAmll(text.substring(wordStart, wordEnd), durationMs)
        val isLastWord = i == words.lastIndex

        /*
         * calculateEmphasizeParams de AMLL. du parte de max(1000, duration)
         * y, solo para el último verso, se alarga un 20 %.
         */
        var du = maxOf(1000.0, durationMs.toDouble())
        var amount = du / 2000.0
        amount = if (amount > 1.0) sqrt(amount) else amount.pow(3)
        var blur = du / 3000.0
        blur = if (blur > 1.0) sqrt(blur) else blur.pow(3)

        amount *= AMLL_EMPH_AMOUNT_SCALE
        blur *= AMLL_EMPH_BLUR_SCALE

        if (emphasized && isLastWord) {
            amount *= AMLL_EMPH_LAST_AMOUNT_SCALE
            blur *= AMLL_EMPH_LAST_BLUR_SCALE
            du *= AMLL_EMPH_LAST_DURATION_SCALE
        }

        amount = minOf(AMLL_EMPH_MAX_AMOUNT, amount)
        blur = minOf(AMLL_EMPH_MAX_BLUR, blur)

        val staggerMs = du / 2.5 / charCount
        val settleMs = if (emphasized) {
            du * AMLL_EMPH_FLOAT_DURATION_SCALE + staggerMs * (charCount - 1)
        } else {
            du
        }

        WordSpan(
            clipStart = if (i == 0) 0 else rawStarts[i],
            clipEnd = if (i == words.lastIndex) text.length else rawStarts[i + 1],
            wordStart = wordStart,
            wordEnd = wordEnd,
            startMs = words[i].startMs,
            endMs = words[i].endMs,
            emphasized = emphasized,
            du = du,
            amount = amount.toFloat(),
            blur = blur.toFloat(),
            staggerMs = staggerMs,
            charCount = charCount,
            isLastWord = isLastWord,
            isBackground = isBackground,
            settleMs = settleMs,
        )
    }
}

private fun buildLineGeometry(
    layout: TextLayoutResult,
    spans: List<WordSpan>,
    text: String,
): LineGeometry {
    val textLength = layout.layoutInput.text.length
    val lastLineIndex = layout.lineCount - 1
    return LineGeometry(
        spans.map { span -> buildSpanGeometry(layout, span, text, textLength, lastLineIndex) },
    )
}

private fun buildSpanGeometry(
    layout: TextLayoutResult,
    span: WordSpan,
    text: String,
    textLength: Int,
    lastLineIndex: Int,
): SpanGeometry? {
    if (span.wordStart < 0 || span.wordEnd > textLength || span.wordStart >= span.wordEnd) {
        return null
    }

    val firstLine = layout.getLineForOffset(span.wordStart)
    val lastLine = layout.getLineForOffset(span.wordEnd - 1)
    val segs = ArrayList<Seg>(lastLine - firstLine + 1)
    var axis = 0f

    for (line in firstLine..lastLine) {
        val lineStart = layout.getLineStart(line)
        val lineEnd = layout.getLineEnd(line, visibleEnd = true)
        val gStart = maxOf(span.wordStart, lineStart)
        val gEnd = minOf(span.wordEnd, lineEnd)
        if (gStart >= gEnd) continue

        val gA = layout.getBoundingBox(gStart)
        val gB = layout.getBoundingBox(gEnd - 1)
        val glyphLeft = minOf(gA.left, gB.left)
        val glyphRight = maxOf(gA.right, gB.right)

        val isFirstSeg = segs.isEmpty()
        val isLastLine = line == lastLine

        // Los recortes de palabras contiguas se tocan exactamente: no hay huecos ni solapes.
        val cStart = if (isFirstSeg) span.clipStart.coerceIn(lineStart, gStart) else lineStart
        val cEnd = if (isLastLine) span.clipEnd.coerceIn(gEnd, lineEnd) else lineEnd

        val cA = layout.getBoundingBox(cStart)
        val cB = layout.getBoundingBox(cEnd - 1)

        segs += Seg(
            clipLeft = minOf(cA.left, cB.left, glyphLeft),
            clipTop = minOf(cA.top, cB.top),
            clipRight = maxOf(cA.right, cB.right, glyphRight),
            clipBottom = maxOf(cA.bottom, cB.bottom),
            extendLeft = isFirstSeg && span.clipStart == 0,
            extendRight = isLastLine && span.clipEnd >= textLength,
            extendTop = line == 0,
            extendBottom = line >= lastLineIndex,
            glyphLeft = glyphLeft,
            axisOffset = axis,
        )
        axis += glyphRight - glyphLeft
    }

    if (segs.isEmpty()) return null

    val charRanges =
        if (span.emphasized && segs.size == 1) {
            graphemeRanges(text, span.wordStart, span.wordEnd)
        } else {
            null
        }

    var charEdges: FloatArray? = null
    if (!charRanges.isNullOrEmpty()) {
        val edges = FloatArray(charRanges.size * 2)
        for (k in charRanges.indices) {
            val range = charRanges[k]
            val a = layout.getBoundingBox(range.first)
            val b = layout.getBoundingBox(range.last)
            edges[k * 2] = minOf(a.left, b.left)
            edges[k * 2 + 1] = maxOf(a.right, b.right)
        }
        charEdges = edges
    }

    return SpanGeometry(
        segs = segs,
        wordWidth = axis,
        charRanges = charRanges,
        charEdges = charEdges,
    )
}

// ─────────────────────────────────────────────────────────────
// Dibujo
// ─────────────────────────────────────────────────────────────

/** Subida hasta el pico (mitad) y bajada suave: la "ola" del énfasis de AMLL. */
private fun amllEmphasizeWave(t: Float): Float {
    if (t <= 0f || t >= 1f) return 0f
    return if (t < 0.5f) {
        AmllEmpRiseEasing.transform(t / 0.5f)
    } else {
        1f - AmllEmpFallEasing.transform((t - 0.5f) / 0.5f)
    }
}

private fun ContentDrawScope.drawAmllWords(
    geometry: LineGeometry,
    spans: List<WordSpan>,
    frames: List<LyraWordFrame>,
    positionNow: Double,
    fontSizePx: Float,
    envelope: Float,
    dimArgb: Int,
    brightArgb: Int,
    tintPaint: Paint,
    glowPaint: Paint,
    groupPath: Path,
    scratch: DrawScratch,
    tightFeather: Boolean,
) {
    val overshoot = fontSizePx * AMLL_CLIP_OVERSHOOT_EM
    val feather = fontSizePx * if (tightFeather) AMLL_TIGHT_FEATHER_EM else AMLL_FEATHER_EM
    val useFrames = positionNow.isNaN() || positionNow <= 0.0
    val background = spans.firstOrNull()?.isBackground == true

    // 1) Clasificar cada palabra con el tiempo real del audio.
    for (i in spans.indices) {
        val span = spans[i]
        val frame = frames.getOrNull(i)
        val elapsed: Double
        val progress: Float

        if (useFrames) {
            progress = (frame?.progress ?: 0f).coerceIn(0f, 1f)
            elapsed = when (frame?.state) {
                LyraElementState.Active -> progress * span.du
                LyraElementState.Finished -> span.settleMs
                else -> -1.0
            }
        } else {
            elapsed = positionNow - span.startMs
            progress = when {
                elapsed <= 0.0 -> 0f
                span.durationMs <= 0L -> 1f
                else -> (elapsed / span.durationMs.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        }

        scratch.elapsed[i] = elapsed
        scratch.progress[i] = progress
        scratch.kind[i] = when {
            elapsed < 0.0 -> KIND_PENDING
            elapsed >= span.settleMs -> KIND_SETTLED
            else -> KIND_ANIMATED
        }
    }

    // 2) Palabras en reposo: una pasada por grupo.
    drawStaticGroup(
        geometry = geometry,
        scratch = scratch,
        kind = KIND_PENDING,
        offsetY = 0f,
        argb = dimArgb,
        overshoot = overshoot,
        tintPaint = tintPaint,
        path = groupPath,
    )
    drawStaticGroup(
        geometry = geometry,
        scratch = scratch,
        kind = KIND_SETTLED,
        offsetY = -fontSizePx * AMLL_RISE_EM * (if (background) 2f else 1f) * envelope,
        argb = brightArgb,
        overshoot = overshoot,
        tintPaint = tintPaint,
        path = groupPath,
    )

    // 3) Palabras en movimiento, encima de todo.
    for (i in spans.indices) {
        if (scratch.kind[i] != KIND_ANIMATED) continue
        val spanGeo = geometry.spans[i] ?: continue
        drawAnimatedWord(
            span = spans[i],
            spanGeo = spanGeo,
            progress = scratch.progress[i],
            elapsed = scratch.elapsed[i],
            fontSizePx = fontSizePx,
            envelope = envelope,
            overshoot = overshoot,
            feather = feather,
            dimArgb = dimArgb,
            brightArgb = brightArgb,
            tintPaint = tintPaint,
            glowPaint = glowPaint,
            tightFeather = tightFeather,
        )
    }
}

private fun ContentDrawScope.drawStaticGroup(
    geometry: LineGeometry,
    scratch: DrawScratch,
    kind: Int,
    offsetY: Float,
    argb: Int,
    overshoot: Float,
    tintPaint: Paint,
    path: Path,
) {
    path.rewind()
    val width = size.width
    var minL = Float.MAX_VALUE
    var minT = Float.MAX_VALUE
    var maxR = -Float.MAX_VALUE
    var maxB = -Float.MAX_VALUE
    var any = false

    for (i in geometry.spans.indices) {
        if (scratch.kind[i] != kind) continue
        val spanGeo = geometry.spans[i] ?: continue
        for (s in spanGeo.segs.indices) {
            val seg = spanGeo.segs[s]
            val l = seg.left()
            val t = seg.top(overshoot)
            val r = seg.right(width)
            val b = seg.bottom(overshoot)
            path.addRect(Rect(l, t, r, b))
            if (l < minL) minL = l
            if (t < minT) minT = t
            if (r > maxR) maxR = r
            if (b > maxB) maxB = b
            any = true
        }
    }
    if (!any) return

    tintPaint.shader = null
    tintPaint.color = argb

    translate(top = offsetY) {
        clipPath(path) {
            this@drawStaticGroup.drawTintedLayer(minL, minT, maxR, maxB, tintPaint)
        }
    }
}

private fun ContentDrawScope.drawAnimatedWord(
    span: WordSpan,
    spanGeo: SpanGeometry,
    progress: Float,
    elapsed: Double,
    fontSizePx: Float,
    envelope: Float,
    overshoot: Float,
    feather: Float,
    dimArgb: Int,
    brightArgb: Int,
    tintPaint: Paint,
    glowPaint: Paint,
    tightFeather: Boolean,
) {
    val width = size.width
    val charEdges = spanGeo.charEdges

    if (span.emphasized && charEdges != null && spanGeo.segs.size == 1) {
        /*
         * Énfasis AMLL (emphasize/index.ts). Por carácter:
         *  - glow: pulso `empEasing(t)` con duración du. Escala 1+0.1·amount·p,
         *    empuje lateral -0.03·amount·(n/2 - k)·p, subida -0.025·amount·p
         *    y text-shadow blanco de alpha p·blur.
         *  - float: duración du·1.4 con `-(sin(xπ)·0.05 + x·up)` em.
         * Ambos se suman (composite add en el float).
         */
        val seg = spanGeo.segs[0]
        val n = charEdges.size / 2
        val top = seg.top(overshoot)
        val bottom = seg.bottom(overshoot)
        val pivotY = (seg.clipTop + seg.clipBottom) * 0.5f
        val floatUpEm = if (span.isBackground) 0.10f else 0.05f
        val sinScale = if (span.isBackground) 0.10f else 0.05f

        configureWipePaint(
            paint = tintPaint,
            progress = progress,
            seg = seg,
            wordWidth = spanGeo.wordWidth,
            feather = feather,
            dimArgb = dimArgb,
            brightArgb = brightArgb,
        )

        for (k in 0 until n) {
            val charElapsed = elapsed - k * span.staggerMs

            val glowT = amllEmphasizeWave((charElapsed / span.du).toFloat())
            val floatX = (charElapsed / (span.du * AMLL_EMPH_FLOAT_DURATION_SCALE))
                .toFloat()
                .coerceIn(0f, 1f)
            val floatWave = sin(floatX * PI.toFloat())

            val floatYEm = -(floatWave * sinScale + floatX * floatUpEm)
            val glowYEm = -glowT * AMLL_EMPH_LIFT_Y_EM * span.amount
            val glowXEm = -glowT * AMLL_EMPH_PUSH_X_EM * span.amount *
                    (n / 2f - k)

            val offsetX = glowXEm * fontSizePx * envelope
            val offsetY = (floatYEm + glowYEm) * fontSizePx * envelope
            val charScale =
                1f + (AMLL_EMPH_SCALE_GAIN * span.amount * glowT) * envelope

            val l = if (k == 0) seg.left() else charEdges[k * 2]
            val r = if (k == n - 1) seg.right(width) else charEdges[k * 2 + 1]
            val pivot = Offset((charEdges[k * 2] + charEdges[k * 2 + 1]) * 0.5f, pivotY)

            val glowAlpha = glowT * span.blur
            val shadowRadiusEm = if (tightFeather) {
                AMLL_TIGHT_EMPH_SHADOW_RADIUS_EM
            } else {
                AMLL_EMPH_SHADOW_RADIUS_EM
            }
            val glowRadiusEm = minOf(
                shadowRadiusEm,
                span.blur * shadowRadiusEm,
            )
            val glowRadiusPx = glowRadiusEm * fontSizePx * charScale

            translate(left = offsetX, top = offsetY) {
                scale(scaleX = charScale, scaleY = charScale, pivot = pivot) {
                    if (glowAlpha > 0.01f && glowRadiusPx > 0.05f) {
                        this@drawAnimatedWord.drawBlurredGlyph(
                            l = l,
                            t = top,
                            r = r,
                            b = bottom,
                            radiusPx = glowRadiusPx,
                            alpha = glowAlpha,
                            paint = glowPaint,
                        )
                    }
                    clipRect(l, top, r, bottom) {
                        this@drawAnimatedWord.drawTintedLayer(l, top, r, bottom, tintPaint)
                    }
                }
            }
        }
        return
    }

    // Palabra normal: float ease-out durante max(1 s, duración).
    val floatT = (elapsed / span.du).toFloat().coerceIn(0f, 1f)
    val upEm = if (span.isBackground) AMLL_RISE_EM * 2f else AMLL_RISE_EM
    val offsetY = -fontSizePx * upEm * AmllFloatEasing.transform(floatT) * envelope

    for (s in spanGeo.segs.indices) {
        val seg = spanGeo.segs[s]
        val l = seg.left()
        val t = seg.top(overshoot)
        val r = seg.right(width)
        val b = seg.bottom(overshoot)

        configureWipePaint(
            paint = tintPaint,
            progress = progress,
            seg = seg,
            wordWidth = spanGeo.wordWidth,
            feather = feather,
            dimArgb = dimArgb,
            brightArgb = brightArgb,
        )

        translate(top = offsetY) {
            clipRect(l, t, r, b) {
                this@drawAnimatedWord.drawTintedLayer(l, t, r, b, tintPaint)
            }
        }
    }
}

/**
 * Halo del énfasis: dibuja el glifo con un `BlurMaskFilter` de capa, que
 * reproduce el `text-shadow: 0 0 r rgba(255,255,255,a)` de AMLL.
 */
private fun ContentDrawScope.drawBlurredGlyph(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    radiusPx: Float,
    alpha: Float,
    paint: Paint,
) {
    val expand = radiusPx * 3f
    val canvas = drawContext.canvas.nativeCanvas
    val save = canvas.save()
    canvas.clipRect(l - expand, t - expand, r + expand, b + expand)

    paint.reset()
    paint.isAntiAlias = true
    paint.color = android.graphics.Color.WHITE
    paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    paint.maskFilter = BlurMaskFilter(radiusPx, BlurMaskFilter.Blur.NORMAL)

    canvas.saveLayer(l - expand, t - expand, r + expand, b + expand, paint)
    this@drawBlurredGlyph.drawContent()
    canvas.restoreToCount(save)
    paint.maskFilter = null
}

/**
 * Máscara de AMLL: el borde de ataque recorre el eje de la palabra de -feather a +ancho.
 * Progreso 0 = todo apagado, progreso 1 = todo encendido, sin saltos en los extremos.
 * Si la palabra se parte en dos líneas, el eje es continuo entre los fragmentos.
 */
private fun configureWipePaint(
    paint: Paint,
    progress: Float,
    seg: Seg,
    wordWidth: Float,
    feather: Float,
    dimArgb: Int,
    brightArgb: Int,
) {
    when {
        progress <= 0f -> {
            paint.shader = null
            paint.color = dimArgb
        }
        progress >= 1f -> {
            paint.shader = null
            paint.color = brightArgb
        }
        else -> {
            val axisReveal = -feather + progress * (wordWidth + feather)
            val localReveal = seg.glyphLeft + (axisReveal - seg.axisOffset)
            paint.shader = LinearGradient(
                localReveal,
                0f,
                localReveal + feather,
                0f,
                brightArgb,
                dimArgb,
                Shader.TileMode.CLAMP,
            )
            // Con shader, el alfa del color multiplica al del shader: lo dejamos opaco.
            paint.color = -1
        }
    }
}

/** Pinta el texto una sola vez en una capa y lo tiñe con [tintPaint] (SRC_IN). */
private fun ContentDrawScope.drawTintedLayer(
    l: Float,
    t: Float,
    r: Float,
    b: Float,
    tintPaint: Paint,
) {
    drawIntoCanvas { canvas ->
        val nativeCanvas = canvas.nativeCanvas
        val saveCount = nativeCanvas.saveLayer(l, t, r, b, null)
        this@drawTintedLayer.drawContent()
        nativeCanvas.drawRect(l, t, r, b, tintPaint)
        nativeCanvas.restoreToCount(saveCount)
    }
}