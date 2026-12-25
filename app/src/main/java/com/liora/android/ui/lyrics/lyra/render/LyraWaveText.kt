package com.liora.android.ui.lyrics.lyrics.lyra.renderer

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import com.liora.android.data.model.LyricWord
import com.liora.android.ui.lyrics.SpicyElementState
import com.liora.android.ui.lyrics.SpicySpline
import com.liora.android.ui.lyrics.SpicySplinePoint
import com.liora.android.ui.lyrics.SpicySpring
import com.liora.android.ui.lyrics.getSpicyElementState
import com.liora.android.ui.lyrics.getSpicyProgressPercentage
import java.text.BreakIterator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Estilos visuales del motor de spicy-lyrics (`Renderer Visual Style`). */
internal enum class LyraWaveStyle {
    /** Clásico con rebote: reposo en 0.95, pop de escala y barrido nítido (20%). */
    Spring,

    /** Estilo Apple Music: reposo en 1.0, barrido suave (42%) y lift/glow escalados por duración. */
    Bloom,
}

@Composable
internal fun LyraWaveText(
    text: String,
    words: List<LyricWord>,
    positionMs: Double,
    isPlaying: Boolean,
    dimColor: Color,
    brightColor: Color,
    fallbackColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    fontWeight: FontWeight,
    textAlign: TextAlign,
    modifier: Modifier = Modifier,
    style: LyraWaveStyle = LyraWaveStyle.Spring,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    fillWidth: Boolean = true,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val model = remember(text, words) {
        buildLyraWaveModel(text = text, words = words)
    }

    if (model == null) {
        Text(
            text = text,
            color = fallbackColor,
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = fontWeight,
            fontSize = fontSize,
            lineHeight = lineHeight,
            textAlign = textAlign,
            maxLines = maxLines,
            overflow = overflow,
            onTextLayout = { layout ->
                onTextLayout?.invoke(layout)
            },
            modifier = modifier.then(
                if (fillWidth) Modifier.fillMaxWidth() else Modifier,
            ),
        )
        return
    }

    val typographyStyle = MaterialTheme.typography.headlineLarge
    val waveTextStyle = remember(typographyStyle, fontWeight, fontSize, lineHeight) {
        typographyStyle.copy(
            fontWeight = fontWeight,
            fontSize = fontSize,
            lineHeight = lineHeight,
        )
    }

    val textMeasurer = rememberTextMeasurer()
    val glyphLayouts = remember(model, waveTextStyle) {
        buildLyraWaveGlyphLayouts(
            model = model,
            measurer = textMeasurer,
            style = waveTextStyle,
        )
    }

    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    val spriteBoxes = remember(textLayout, model) {
        textLayout?.let { layout ->
            model.sprites.map { sprite ->
                lyraWaveSpriteBox(layout = layout, sprite = sprite)
            }
        }
    }

    val animator = remember(model, style) {
        LyraWaveAnimator(model = model, style = style)
    }
    var waveFrame by remember(animator) { mutableStateOf<FloatArray?>(null) }

    val latestPositionMs = rememberUpdatedState(positionMs)
    val latestIsPlaying = rememberUpdatedState(isPlaying)
    var anchorPositionMs by remember { mutableStateOf(positionMs) }
    var anchorNanos by remember { mutableStateOf(0L) }

    LaunchedEffect(positionMs, isPlaying) {
        anchorPositionMs = positionMs
        anchorNanos = 0L
    }

    LaunchedEffect(animator) {
        var previousFrameNanos = withFrameNanos { it }
        while (true) {
            val frameNanos = withFrameNanos { it }
            val deltaSeconds = (frameNanos - previousFrameNanos) / 1_000_000_000.0
            previousFrameNanos = frameNanos
            if (anchorNanos == 0L) anchorNanos = frameNanos

            val projectedPositionMs = if (latestIsPlaying.value) {
                anchorPositionMs + (frameNanos - anchorNanos) / 1_000_000.0
            } else {
                latestPositionMs.value
            }

            waveFrame = animator.step(
                positionMs = projectedPositionMs,
                deltaSeconds = deltaSeconds.coerceIn(0.0, LYRA_WAVE_MAX_FRAME_DELTA_SECONDS),
            )
        }
    }

    val widthModifier = if (fillWidth) Modifier.fillMaxWidth() else Modifier

    Box(
        modifier = modifier
            .then(widthModifier)
            .drawBehind {
                val frame = waveFrame
                val boxes = spriteBoxes
                if (frame != null && boxes != null) {
                    drawLyraWaveSprites(
                        frame = frame,
                        model = model,
                        boxes = boxes,
                        glyphLayouts = glyphLayouts,
                        dimColor = dimColor,
                        brightColor = brightColor,
                        fontSize = fontSize,
                        style = style,
                        rtl = isRtlText(text),
                    )
                }
            },
    ) {
        Text(
            text = text,
            color = Color.Transparent,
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
            modifier = widthModifier,
        )
    }
}

/* ─────────────────────────────────────────────
 * CONSTANTES DEL MOTOR — spicy-lyrics Main.ts
 * ─────────────────────────────────────────────
 */

private const val LYRA_WAVE_MAX_FRAME_DELTA_SECONDS = 0.08
private const val LYRA_WAVE_LETTER_MIN_DURATION_MS = 1000.0
private const val LYRA_WAVE_LETTER_END_TRIM_MS = 250L

/** Rango adicional sobre 1000 ms para saturar el escalado de Bloom (1.0s → 2.8s). */
private const val LYRA_WAVE_BLOOM_HOLD_SPAN_MS = 1800.0

/** Escala de palabra (Spring): 0.95 → 1.0505 en 70% → 1 (ScaleRange). */
private val WaveWordScaleSpline = SpicySpline(
    listOf(
        SpicySplinePoint(time = 0.0, value = 0.95),
        SpicySplinePoint(time = 0.7, value = 1.0505),
        SpicySplinePoint(time = 1.0, value = 1.0),
    ),
)

/** Flotación de palabra (Spring): 1/100 em → −1/60 em en 90% → 0 (YOffsetRange). */
private val WaveWordYOffsetSpline = SpicySpline(
    listOf(
        SpicySplinePoint(time = 0.0, value = 1.0 / 100.0),
        SpicySplinePoint(time = 0.9, value = -(1.0 / 60.0)),
        SpicySplinePoint(time = 1.0, value = 0.0),
    ),
)

/** Escala por letra (Spring): 0.95 → 1.175 en 70% → 1 (LetterScaleRange). */
private val WaveLetterScaleSpline = SpicySpline(
    listOf(
        SpicySplinePoint(time = 0.0, value = 0.95),
        SpicySplinePoint(time = 0.7, value = 1.175),
        SpicySplinePoint(time = 1.0, value = 1.0),
    ),
)

/** Flotación por letra (Spring): 1/100 em → −1/56 em en 90% → 0 (LetterYOffsetRange). */
private val WaveLetterYOffsetSpline = SpicySpline(
    listOf(
        SpicySplinePoint(time = 0.0, value = 1.0 / 100.0),
        SpicySplinePoint(time = 0.9, value = -(1.0 / 56.0)),
        SpicySplinePoint(time = 1.0, value = 0.0),
    ),
)

/** Curva unitaria normalizada (0 → 1 → 0) para modular lift y glow en Bloom. */
private val BloomEnvelopeSpline = SpicySpline(
    listOf(
        SpicySplinePoint(time = 0.0, value = 0.0),
        SpicySplinePoint(time = 0.35, value = 1.0),
        SpicySplinePoint(time = 0.75, value = 0.85),
        SpicySplinePoint(time = 1.0, value = 0.0),
    ),
)

/** Brillo: sube en 15%, aguanta hasta 60% y se apaga al terminar (GlowRange). */
private val WaveGlowSpline = SpicySpline(
    listOf(
        SpicySplinePoint(time = 0.0, value = 0.0),
        SpicySplinePoint(time = 0.15, value = 1.0),
        SpicySplinePoint(time = 0.6, value = 1.0),
        SpicySplinePoint(time = 1.0, value = 0.0),
    ),
)

/** Muelles de Spring (createWordSprings / createLetterSprings). */
private const val LYRA_WAVE_SCALE_FREQUENCY = 0.88
private const val LYRA_WAVE_SCALE_DAMPING = 0.64

private const val LYRA_WAVE_Y_OFFSET_FREQUENCY = 1.45
private const val LYRA_WAVE_Y_OFFSET_DAMPING = 0.4

private const val LYRA_WAVE_GLOW_FREQUENCY = 1.18
private const val LYRA_WAVE_GLOW_DAMPING = 0.56

/** Muelles más sedosos para Bloom (sin sobreimpulso elástico). */
private const val LYRA_WAVE_BLOOM_SCALE_FREQUENCY = 0.72
private const val LYRA_WAVE_BLOOM_SCALE_DAMPING = 0.82

private const val LYRA_WAVE_BLOOM_Y_OFFSET_FREQUENCY = 0.95
private const val LYRA_WAVE_BLOOM_Y_OFFSET_DAMPING = 0.72

private const val LYRA_WAVE_BLOOM_GLOW_FREQUENCY = 0.92
private const val LYRA_WAVE_BLOOM_GLOW_DAMPING = 0.74

/** Resplandor de letras cantadas sin letra activa (SungLetterGlow). */
private const val LYRA_WAVE_SUNG_GLOW = 0.2

private const val LYRA_WAVE_LETTER_GLOW_ALPHA = 1.85
private const val LYRA_WAVE_WORD_GLOW_ALPHA = 0.35

private const val LYRA_WAVE_LETTER_GLOW_BASE_EM = 4.0 / 34.0
private const val LYRA_WAVE_LETTER_GLOW_SPAN_EM = 12.0 / 34.0

private const val LYRA_WAVE_WORD_GLOW_BASE_EM = 4.0 / 34.0
private const val LYRA_WAVE_WORD_GLOW_SPAN_EM = 2.0 / 34.0

private const val LYRA_WAVE_GLOW_DRAW_THRESHOLD = 0.03

private fun waveEaseSinOut(progress: Double): Double {
    val fixed = progress.coerceIn(0.0, 1.0)
    return sin(fixed * PI / 2.0)
}

/* ─────────────────────────────────────────────
 * ANCLAJE DE PARTES — transform-origin de spicy
 * ─────────────────────────────────────────────
 */

private enum class WaveAnchor {
    Left,
    Center,
    Right,
}

private fun waveSpriteAnchor(
    words: List<LyricWord>,
    index: Int,
): WaveAnchor {
    val selfIsPart = words[index].joinWithNext && index != words.lastIndex
    val prevIsPart = index > 0 && words[index - 1].joinWithNext && index - 1 != words.lastIndex

    return when {
        selfIsPart && prevIsPart -> WaveAnchor.Center
        selfIsPart -> WaveAnchor.Right
        prevIsPart -> WaveAnchor.Left
        else -> WaveAnchor.Center
    }
}

private fun isRtlText(text: String): Boolean {
    val rtlScriptRegexChars: List<CharRange> = listOf(
        '\u0590'..'\u05FF',
        '\uFB1D'..'\uFB4F',
        '\u0600'..'\u06FF',
        '\u0750'..'\u077F',
        '\u08A0'..'\u08FF',
        '\uFB50'..'\uFDFF',
        '\uFE70'..'\uFEFF',
    )

    val neutralChars = "1234567890 \t\n,.;:?!()[]{}\"'\\/<>@#$%^&*_=+-"

    for (character in text) {
        if (character in neutralChars) continue
        return rtlScriptRegexChars.any { range -> character in range }
    }

    return false
}

/* ─────────────────────────────────────────────
 * MODELO
 * ─────────────────────────────────────────────
 */

private class LyraWaveSprite(
    val text: String,
    val charStart: Int,
    val charEnd: Int,
    val startMs: Long,
    val endMs: Long,
    val isLetterSprite: Boolean,
    val anchor: WaveAnchor = WaveAnchor.Center,
)

private class LyraWaveElement(
    val startMs: Long,
    val endMs: Long,
    val spriteStart: Int,
    val spriteCount: Int,
    val isLetterGroup: Boolean,
)

private class LyraWaveModel(
    val sprites: List<LyraWaveSprite>,
    val elements: List<LyraWaveElement>,
)

private fun buildLyraWaveModel(
    text: String,
    words: List<LyricWord>,
): LyraWaveModel? {
    if (words.isEmpty() || text.isEmpty()) return null

    val spans = ArrayList<Pair<Int, Int>>(words.size)
    var cursor = 0

    for (word in words) {
        if (word.text.isEmpty()) return null

        val start = text.indexOf(
            string = word.text,
            startIndex = cursor,
        )

        if (start < 0) return null

        val end = start + word.text.length
        spans += Pair(first = start, second = end)
        cursor = end
    }

    val sprites = ArrayList<LyraWaveSprite>(text.length)
    val elements = ArrayList<LyraWaveElement>(words.size)

    for ((wordIndex, word) in words.withIndex()) {
        val spanStart = spans[wordIndex].first
        val spanEnd = spans[wordIndex].second
        val spriteStart = sprites.size
        val anchor = waveSpriteAnchor(words = words, index = wordIndex)
        val clusters = graphemeClusters(word.text)

        val canSampleLetters =
            clusters.isNotEmpty() &&
                    (word.endMs - word.startMs) >= LYRA_WAVE_LETTER_MIN_DURATION_MS &&
                    !isRtlText(word.text)

        if (!canSampleLetters) {
            sprites += LyraWaveSprite(
                text = word.text,
                charStart = spanStart,
                charEnd = spanEnd,
                startMs = word.startMs,
                endMs = word.endMs,
                isLetterSprite = false,
                anchor = anchor,
            )
        } else {
            val sampledWindowMs = (word.endMs - word.startMs) - LYRA_WAVE_LETTER_END_TRIM_MS
            val stepMs = maxOf(1L, sampledWindowMs / clusters.size)

            for (letterIndex in clusters.indices) {
                val letterSpan = clusters[letterIndex]
                sprites += LyraWaveSprite(
                    text = word.text.substring(
                        startIndex = letterSpan.first,
                        endIndex = letterSpan.last + 1,
                    ),
                    charStart = spanStart + letterSpan.first,
                    charEnd = spanStart + letterSpan.last + 1,
                    startMs = word.startMs + stepMs * letterIndex,
                    endMs = word.startMs + stepMs * (letterIndex + 1),
                    isLetterSprite = true,
                )
            }
        }

        elements += LyraWaveElement(
            startMs = word.startMs,
            endMs = word.endMs,
            spriteStart = spriteStart,
            spriteCount = sprites.size - spriteStart,
            isLetterGroup = canSampleLetters,
        )
    }

    return LyraWaveModel(
        sprites = sprites,
        elements = elements,
    )
}

private fun graphemeClusters(text: String): List<IntRange> {
    if (text.isEmpty()) return emptyList()

    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)

    val clusters = ArrayList<IntRange>()
    var start = iterator.first()
    var end = iterator.next()

    while (end != BreakIterator.DONE) {
        clusters += start until end
        start = end
        end = iterator.next()
    }

    return clusters
}

/* ─────────────────────────────────────────────
 * ANIMATOR — LyricsAnimator.ts (Spring + Bloom)
 * ─────────────────────────────────────────────
 */

private class LyraWaveAnimatedSprite(
    val sprite: LyraWaveSprite,
    style: LyraWaveStyle,
) {
    private val restScale = when (style) {
        LyraWaveStyle.Spring -> if (sprite.isLetterSprite) {
            WaveLetterScaleSpline.at(0.0)
        } else {
            WaveWordScaleSpline.at(0.0)
        }
        LyraWaveStyle.Bloom -> 1.0
    }

    private val restY = when (style) {
        LyraWaveStyle.Spring -> if (sprite.isLetterSprite) {
            WaveLetterYOffsetSpline.at(0.0)
        } else {
            WaveWordYOffsetSpline.at(0.0)
        }
        LyraWaveStyle.Bloom -> 0.0
    }

    val scaleSpring = SpicySpring(
        startPosition = restScale,
        frequency = if (style == LyraWaveStyle.Bloom) {
            LYRA_WAVE_BLOOM_SCALE_FREQUENCY
        } else {
            LYRA_WAVE_SCALE_FREQUENCY
        },
        dampingRatio = if (style == LyraWaveStyle.Bloom) {
            LYRA_WAVE_BLOOM_SCALE_DAMPING
        } else {
            LYRA_WAVE_SCALE_DAMPING
        },
        goal = restScale,
    )

    val ySpring = SpicySpring(
        startPosition = restY,
        frequency = if (style == LyraWaveStyle.Bloom) {
            LYRA_WAVE_BLOOM_Y_OFFSET_FREQUENCY
        } else {
            LYRA_WAVE_Y_OFFSET_FREQUENCY
        },
        dampingRatio = if (style == LyraWaveStyle.Bloom) {
            LYRA_WAVE_BLOOM_Y_OFFSET_DAMPING
        } else {
            LYRA_WAVE_Y_OFFSET_DAMPING
        },
        goal = restY,
    )

    val glowSpring = SpicySpring(
        startPosition = 0.0,
        frequency = if (style == LyraWaveStyle.Bloom) {
            LYRA_WAVE_BLOOM_GLOW_FREQUENCY
        } else {
            LYRA_WAVE_GLOW_FREQUENCY
        },
        dampingRatio = if (style == LyraWaveStyle.Bloom) {
            LYRA_WAVE_BLOOM_GLOW_DAMPING
        } else {
            LYRA_WAVE_GLOW_DAMPING
        },
        goal = 0.0,
    )

    var scale = restScale
    var yEm = restY
    var glow = 0.0
    var fill = 0.0
}

private class LyraWaveAnimator(
    private val model: LyraWaveModel,
    private val style: LyraWaveStyle,
) {
    private val animatedSprites = model.sprites.map { sprite ->
        LyraWaveAnimatedSprite(sprite = sprite, style = style)
    }

    fun step(
        positionMs: Double,
        deltaSeconds: Double,
    ): FloatArray {
        val frame = FloatArray(animatedSprites.size * 4)

        for (elementIndex in model.elements.indices) {
            val element = model.elements[elementIndex]
            val wordState = getSpicyElementState(
                currentTimeMs = positionMs,
                startTimeMs = element.startMs.toDouble(),
                endTimeMs = element.endMs.toDouble(),
            )

            if (element.isLetterGroup) {
                stepLetterGroup(
                    element = element,
                    wordState = wordState,
                    positionMs = positionMs,
                    deltaSeconds = deltaSeconds,
                    frame = frame,
                )
            } else {
                stepWordSprite(
                    element = element,
                    wordState = wordState,
                    positionMs = positionMs,
                    deltaSeconds = deltaSeconds,
                    frame = frame,
                )
            }
        }

        return frame
    }

    private fun stepLetterGroup(
        element: LyraWaveElement,
        wordState: SpicyElementState,
        positionMs: Double,
        deltaSeconds: Double,
        frame: FloatArray,
    ) {
        var activeLetterIndex = -1
        var activeLetterPercentage = 0.0

        if (wordState == SpicyElementState.Active) {
            for (k in 0 until element.spriteCount) {
                val letterSprite = model.sprites[element.spriteStart + k]
                val letterState = getSpicyElementState(
                    currentTimeMs = positionMs,
                    startTimeMs = letterSprite.startMs.toDouble(),
                    endTimeMs = letterSprite.endMs.toDouble(),
                )

                if (letterState == SpicyElementState.Active) {
                    activeLetterIndex = k
                    activeLetterPercentage = getSpicyProgressPercentage(
                        currentTimeMs = positionMs,
                        startTimeMs = letterSprite.startMs.toDouble(),
                        endTimeMs = letterSprite.endMs.toDouble(),
                    )
                    break
                }
            }
        }

        val restingScale = if (style == LyraWaveStyle.Bloom) {
            1.0
        } else {
            WaveLetterScaleSpline.at(0.0)
        }
        val restingY = if (style == LyraWaveStyle.Bloom) {
            0.0
        } else {
            WaveLetterYOffsetSpline.at(0.0)
        }

        /*
         * Factor de duración sostenida para Bloom: 0.0 en palabras de 1000 ms,
         * escalando hasta 1.0 en notas sostenidas de >= 2800 ms.
         */
        val durationMs = (element.endMs - element.startMs).toDouble()
        val holdIntensity = ((durationMs - LYRA_WAVE_LETTER_MIN_DURATION_MS) / LYRA_WAVE_BLOOM_HOLD_SPAN_MS)
            .coerceIn(0.0, 1.0)

        for (k in 0 until element.spriteCount) {
            val animated = animatedSprites[element.spriteStart + k]
            val letterSprite = animated.sprite
            val letterState = getSpicyElementState(
                currentTimeMs = positionMs,
                startTimeMs = letterSprite.startMs.toDouble(),
                endTimeMs = letterSprite.endMs.toDouble(),
            )

            var targetScale = restingScale
            var targetY = restingY
            var targetGlow = 0.0
            var targetFill = 0.0

            when (wordState) {
                SpicyElementState.Active -> {
                    if (activeLetterIndex != -1) {
                        val baseScale: Double
                        val baseY: Double
                        val baseGlow: Double

                        if (style == LyraWaveStyle.Bloom) {
                            val envelope = BloomEnvelopeSpline.at(activeLetterPercentage)
                            val peakScale = 1.0 + (0.045 + 0.055 * holdIntensity)
                            val peakLiftY = -(0.014 + 0.022 * holdIntensity)
                            val peakGlow = 0.35 + 0.65 * holdIntensity

                            baseScale = 1.0 + (peakScale - 1.0) * envelope
                            baseY = peakLiftY * envelope
                            baseGlow = peakGlow * WaveGlowSpline.at(activeLetterPercentage)
                        } else {
                            baseScale = WaveLetterScaleSpline.at(activeLetterPercentage)
                            baseY = WaveLetterYOffsetSpline.at(activeLetterPercentage)
                            baseGlow = WaveGlowSpline.at(activeLetterPercentage)
                        }

                        val distance = abs(k - activeLetterIndex).toDouble()
                        val falloff = maxOf(0.0, 1.0 / (1.0 + distance.pow(2.8)))
                        val glowFalloff = maxOf(0.0, 1.0 / (1.0 + distance * 0.9))

                        targetScale = restingScale + (baseScale - restingScale) * falloff
                        targetY = restingY + (baseY - restingY) * falloff
                        targetGlow = baseGlow * glowFalloff
                    }

                    if (letterState == SpicyElementState.NotSung) {
                        targetScale = restingScale
                        targetY = restingY
                        targetGlow = 0.0
                    } else if (letterState == SpicyElementState.Sung && activeLetterIndex == -1) {
                        val sungBase = WaveGlowSpline.at(LYRA_WAVE_SUNG_GLOW)
                        targetGlow = if (style == LyraWaveStyle.Bloom) {
                            sungBase * (0.45 + 0.55 * holdIntensity)
                        } else {
                            sungBase
                        }
                    }

                    targetFill = when (letterState) {
                        SpicyElementState.NotSung -> 0.0
                        SpicyElementState.Active -> when {
                            k == activeLetterIndex -> waveEaseSinOut(activeLetterPercentage)
                            k < activeLetterIndex -> 1.0
                            else -> 0.0
                        }
                        SpicyElementState.Sung -> 1.0
                    }
                }

                SpicyElementState.NotSung -> {
                    targetScale = restingScale
                    targetY = restingY
                    targetGlow = 0.0
                    targetFill = 0.0
                }

                SpicyElementState.Sung -> {
                    targetScale = 1.0
                    targetY = 0.0
                    targetGlow = 0.0
                    targetFill = 1.0
                }
            }

            stepAnimatedSprite(
                animated = animated,
                targetScale = targetScale,
                targetY = targetY,
                targetGlow = targetGlow,
                deltaSeconds = deltaSeconds,
            )

            animated.fill = targetFill

            writeSpriteFrame(
                frame = frame,
                spriteIndex = element.spriteStart + k,
                animated = animated,
            )
        }
    }

    private fun stepWordSprite(
        element: LyraWaveElement,
        wordState: SpicyElementState,
        positionMs: Double,
        deltaSeconds: Double,
        frame: FloatArray,
    ) {
        val animated = animatedSprites[element.spriteStart]

        val restingScale = if (style == LyraWaveStyle.Bloom) {
            1.0
        } else {
            WaveWordScaleSpline.at(0.0)
        }
        val restingY = if (style == LyraWaveStyle.Bloom) {
            0.0
        } else {
            WaveWordYOffsetSpline.at(0.0)
        }

        var targetScale = restingScale
        var targetY = restingY
        var targetGlow = 0.0
        var fill = 0.0

        when (wordState) {
            SpicyElementState.Active -> {
                val percentage = getSpicyProgressPercentage(
                    currentTimeMs = positionMs,
                    startTimeMs = element.startMs.toDouble(),
                    endTimeMs = element.endMs.toDouble(),
                )

                if (style == LyraWaveStyle.Bloom) {
                    // En Bloom las palabras cortas no rebotan ni emiten glow; solo fluye el relleno
                    targetScale = 1.0
                    targetY = 0.0
                    targetGlow = 0.0
                    fill = waveEaseSinOut(percentage)
                } else {
                    targetScale = WaveWordScaleSpline.at(percentage)
                    targetY = WaveWordYOffsetSpline.at(percentage)
                    targetGlow = WaveGlowSpline.at(percentage)
                    fill = percentage
                }
            }

            SpicyElementState.NotSung -> {
                targetScale = restingScale
                targetY = restingY
                targetGlow = 0.0
                fill = 0.0
            }

            SpicyElementState.Sung -> {
                targetScale = 1.0
                targetY = 0.0
                targetGlow = 0.0
                fill = 1.0
            }
        }

        stepAnimatedSprite(
            animated = animated,
            targetScale = targetScale,
            targetY = targetY,
            targetGlow = targetGlow,
            deltaSeconds = deltaSeconds,
        )

        animated.fill = fill

        writeSpriteFrame(
            frame = frame,
            spriteIndex = element.spriteStart,
            animated = animated,
        )
    }

    private fun stepAnimatedSprite(
        animated: LyraWaveAnimatedSprite,
        targetScale: Double,
        targetY: Double,
        targetGlow: Double,
        deltaSeconds: Double,
    ) {
        animated.scaleSpring.setGoal(targetScale)
        animated.ySpring.setGoal(targetY)
        animated.glowSpring.setGoal(targetGlow)

        animated.scale = animated.scaleSpring.step(deltaSeconds)
        animated.yEm = animated.ySpring.step(deltaSeconds)
        animated.glow = animated.glowSpring.step(deltaSeconds)
    }

    private fun writeSpriteFrame(
        frame: FloatArray,
        spriteIndex: Int,
        animated: LyraWaveAnimatedSprite,
    ) {
        val offset = spriteIndex * 4
        frame[offset] = animated.scale.toFloat()
        frame[offset + 1] = animated.yEm.toFloat()
        frame[offset + 2] = animated.glow.toFloat()
        frame[offset + 3] = animated.fill.toFloat()
    }
}

/* ─────────────────────────────────────────────
 * DIBUJO
 * ─────────────────────────────────────────────
 */

private fun buildLyraWaveGlyphLayouts(
    model: LyraWaveModel,
    measurer: TextMeasurer,
    style: TextStyle,
): Map<String, TextLayoutResult> {
    val layouts = HashMap<String, TextLayoutResult>()

    for (sprite in model.sprites) {
        val glyph = sprite.text
        if (glyph.isBlank() || layouts.containsKey(glyph)) continue

        layouts[glyph] = measurer.measure(
            text = AnnotatedString(glyph),
            style = style,
        )
    }

    return layouts
}

private fun lyraWaveSpriteBox(
    layout: TextLayoutResult,
    sprite: LyraWaveSprite,
): Rect? {
    val textLength = layout.layoutInput.text.length

    if (
        sprite.charStart < 0 ||
        sprite.charEnd > textLength ||
        sprite.charStart >= sprite.charEnd
    ) {
        return null
    }

    val startLine = layout.getLineForOffset(sprite.charStart)
    val endLine = layout.getLineForOffset(sprite.charEnd - 1)

    if (startLine == endLine) {
        val startBox = layout.getBoundingBox(sprite.charStart)
        val endBox = layout.getBoundingBox(sprite.charEnd - 1)

        return Rect(
            left = minOf(startBox.left, endBox.left),
            top = minOf(startBox.top, endBox.top),
            right = maxOf(startBox.right, endBox.right),
            bottom = maxOf(startBox.bottom, endBox.bottom),
        )
    }

    return layout.getBoundingBox(sprite.charStart)
}

private fun DrawScope.drawLyraWaveSprites(
    frame: FloatArray,
    model: LyraWaveModel,
    boxes: List<Rect?>,
    glyphLayouts: Map<String, TextLayoutResult>,
    dimColor: Color,
    brightColor: Color,
    fontSize: TextUnit,
    style: LyraWaveStyle,
    rtl: Boolean,
) {
    val fontSizePx = fontSize.toPx()
    val featherWidth = if (style == LyraWaveStyle.Bloom) 0.42f else 0.20f

    for (spriteIndex in model.sprites.indices) {
        val sprite = model.sprites[spriteIndex]
        if (sprite.text.isBlank()) continue

        val box = boxes.getOrNull(spriteIndex) ?: continue
        val glyphLayout = glyphLayouts[sprite.text] ?: continue

        val offset = spriteIndex * 4
        val scale = frame[offset]
        val yEm = frame[offset + 1]
        val glow = frame[offset + 2].toDouble()
        val fill = frame[offset + 3]

        val translateYPx = if (sprite.isLetterSprite) {
            yEm * fontSizePx * 2f
        } else {
            yEm * fontSizePx
        }

        val localPivot = when (sprite.anchor) {
            WaveAnchor.Left -> Offset(
                x = 0f,
                y = box.height / 2f,
            )
            WaveAnchor.Center -> Offset(
                x = box.width / 2f,
                y = box.height / 2f,
            )
            WaveAnchor.Right -> Offset(
                x = box.width,
                y = box.height / 2f,
            )
        }

        translate(
            left = box.left,
            top = box.top + translateYPx,
        ) {
            scale(
                scaleX = scale,
                scaleY = scale,
                pivot = localPivot,
            ) {
                if (glow > LYRA_WAVE_GLOW_DRAW_THRESHOLD) {
                    drawLyraWaveGlowRing(
                        glyphLayout = glyphLayout,
                        topLeft = Offset.Zero,
                        fontSizePx = fontSizePx,
                        sprite = sprite,
                        glow = glow,
                        color = brightColor,
                    )
                }

                val glyphWidth = glyphLayout.size.width.toFloat()
                val fillT = fill.coerceIn(0f, 1f)
                val p = -featherWidth + (1f + featherWidth) * fillT

                val gradientStart = if (rtl) {
                    (1f - p) * glyphWidth
                } else {
                    p * glyphWidth
                }
                val gradientEnd = if (rtl) {
                    (1f - (p + featherWidth)) * glyphWidth
                } else {
                    (p + featherWidth) * glyphWidth
                }

                if (glyphWidth > 0.5f) {
                    drawText(
                        textLayoutResult = glyphLayout,
                        brush = Brush.linearGradient(
                            colors = listOf(brightColor, dimColor),
                            start = Offset(gradientStart, 0f),
                            end = Offset(gradientEnd, 0f),
                        ),
                        topLeft = Offset.Zero,
                    )
                } else {
                    drawText(
                        textLayoutResult = glyphLayout,
                        color = dimColor,
                        topLeft = Offset.Zero,
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawLyraWaveGlowRing(
    glyphLayout: TextLayoutResult,
    topLeft: Offset,
    fontSizePx: Float,
    sprite: LyraWaveSprite,
    glow: Double,
    color: Color,
) {
    val isLetter = sprite.isLetterSprite

    val baseEm = if (isLetter) {
        LYRA_WAVE_LETTER_GLOW_BASE_EM
    } else {
        LYRA_WAVE_WORD_GLOW_BASE_EM
    }

    val spanEm = if (isLetter) {
        LYRA_WAVE_LETTER_GLOW_SPAN_EM
    } else {
        LYRA_WAVE_WORD_GLOW_SPAN_EM
    }

    val alphaMultiplier = if (isLetter) {
        LYRA_WAVE_LETTER_GLOW_ALPHA
    } else {
        LYRA_WAVE_WORD_GLOW_ALPHA
    }

    val radiusPx = fontSizePx * (baseEm + spanEm * glow).toFloat()
    val haloAlpha = (glow * alphaMultiplier).coerceIn(0.0, 1.0).toFloat()

    if (haloAlpha <= 0.005f || radiusPx <= 0.05f) return

    // Desviación estándar equivalente al text-shadow de Chromium (~ radio / 2)
    val blurSigma = (radiusPx * 0.55f).coerceAtLeast(0.5f)
    val expand = blurSigma * 3f
    val left = topLeft.x - expand
    val top = topLeft.y - expand
    val right = topLeft.x + glyphLayout.size.width + expand
    val bottom = topLeft.y + glyphLayout.size.height + expand
    val tintAlpha = (haloAlpha * color.alpha).coerceIn(0f, 1f)
    val opaqueTint = color.copy(alpha = 1f)

    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        paint.alpha = (tintAlpha * 255f).roundToInt()
        paint.maskFilter = BlurMaskFilter(
            blurSigma,
            BlurMaskFilter.Blur.NORMAL,
        )

        val saveCount = native.saveLayer(
            left,
            top,
            right,
            bottom,
            paint,
        )

        drawText(
            textLayoutResult = glyphLayout,
            color = opaqueTint,
            topLeft = topLeft,
        )

        native.restoreToCount(saveCount)
        paint.maskFilter = null
    }
}