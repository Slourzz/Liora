package com.liora.android.ui.lyrics.lyrics.lyra.renderer

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.model.LyricLine
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.ui.lyrics.lyrics.lyra.animation.LyraAnimationSpec
import com.liora.android.ui.lyrics.lyrics.lyra.engine.LyraLineFrame
import com.liora.android.ui.player.LyricsPickerState
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LyraLyricLine(
    line: LyricLine,
    index: Int = 0,
    picker: LyricsPickerState? = null,
    isSelectionMode: Boolean = picker?.isActive == true,
    isSelectedForShare: Boolean = picker?.selectedIndices?.contains(index) == true,
    roundTopCorners: Boolean = true,
    roundBottomCorners: Boolean = true,
    lineHeightMultiplier: Float = LyraAnimationSpec.LINE_HEIGHT,
    scrollExiting: Boolean = false,
    frame: LyraLineFrame,
    visualActive: Boolean = frame.active,
    visualPreActive: Boolean = frame.preActive,
    fontSizeSp: Float,
    lineSpacing: Dp,
    duetGutter: Dp,
    hasDuetLines: Boolean,
    nextLineBlurEm: Float,
    animationsEnabled: Boolean,
    wordByWordEnabled: Boolean = true,
    animationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    /**
     * Reloj continuo del engine. Lo usan el motor Exagerado y también el Normal
     * (las animaciones de palabra salen de la posición real del audio).
     */
    positionMs: Double = 0.0,
    isPlaying: Boolean = false,
    showRomanization: Boolean = false,
    showTranslation: Boolean = false,
    isUserScrolling: Boolean = false,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val distance = abs(frame.distanceFromFocus)
    val isExaggerated = animationLevel == LyricAnimationLevel.Exaggerated
    val isNormal = animationLevel == LyricAnimationLevel.Normal

    /*
     * AMLL (base/index.ts → resolveBlurLevel):
     *   - líneas por delante del foco: |índice - foco|
     *   - líneas ya pasadas: |foco - índice| + 1
     *   - el foco nunca se desenfoca
     *   - level = 1 + distancia; ×0.8 si el viewport mide <= 1024 px; máx 5 px
     */
    val blurDistance =
        if (frame.distanceFromFocus < 0) {
            distance + 1
        } else {
            distance
        }

    val narrowViewport =
        LocalConfiguration.current.screenWidthDp <=
                LyraAnimationSpec.AMLL_BLUR_NARROW_MAX_WIDTH_DP

    val blurPx =
        if (isExaggerated) {
            // Spicy clásico: `--BlurAmount: 0px`; solo atenúa, no desenfoca.
            0f
        } else if (blurDistance == 0) {
            0f
        } else {
            val level = 1f + blurDistance
            val scaled = if (narrowViewport) {
                level * LyraAnimationSpec.AMLL_BLUR_NARROW_FACTOR
            } else {
                level
            }
            scaled.coerceIn(0f, LyraAnimationSpec.AMLL_BLUR_MAX_PX)
        }

    // Proveedor estable: LyraWordMaskText lo lee solo al dibujar, sin recomponer su texto.
    val positionState = rememberUpdatedState(positionMs)
    val positionProvider: () -> Double = remember { { positionState.value } }

    // ─────────────────────────────────────────────
    // Opacidad
    // ─────────────────────────────────────────────

    val targetOpacity =
        if (isSelectionMode || (isNormal && isUserScrolling)) {
            if (visualActive || isSelectionMode) 1f else 0.72f
        } else if (isExaggerated) {
            when {
                frame.active -> 1f
                frame.distanceFromFocus < 0 -> LyraAnimationSpec.SPICY_SUNG_OPACITY
                else -> LyraAnimationSpec.SPICY_NOT_SUNG_OPACITY
            }
        } else if (isNormal) {
            when {
                scrollExiting -> LyraAnimationSpec.NORMAL_BASE_LINE_OPACITY
                visualActive -> 1f
                visualPreActive -> LyraAnimationSpec.NORMAL_PRE_ACTIVE_OPACITY
                distance == 1 -> LyraAnimationSpec.NORMAL_DISTANCE_1_OPACITY
                distance == 2 -> LyraAnimationSpec.NORMAL_DISTANCE_2_OPACITY
                distance == 3 -> LyraAnimationSpec.NORMAL_DISTANCE_3_OPACITY
                distance == 4 -> LyraAnimationSpec.NORMAL_DISTANCE_4_OPACITY
                else -> LyraAnimationSpec.NORMAL_BASE_LINE_OPACITY
            }
        } else {
            // Simple queda intacto
            when {
                scrollExiting -> LyraAnimationSpec.BASE_LINE_OPACITY
                visualActive -> 1f
                visualPreActive -> 1f
                distance == 2 -> LyraAnimationSpec.DISTANCE_2_OPACITY
                distance == 3 -> LyraAnimationSpec.DISTANCE_3_OPACITY
                distance == 4 -> LyraAnimationSpec.DISTANCE_4_OPACITY
                else -> LyraAnimationSpec.BASE_LINE_OPACITY
            }
        }

    val opacity by animateFloatAsState(
        targetValue = targetOpacity,
        animationSpec = if (animationsEnabled) {
            tween(
                durationMillis = LyraAnimationSpec.LINE_FADE_DURATION_MS,
                easing = CssEase,
            )
        } else {
            snap()
        },
        label = "LyraLineOpacity",
    )

    // ─────────────────────────────────────────────
    // Color
    // ─────────────────────────────────────────────

    /*
     * AMLL separa la opacidad de línea (capa bright/dim) del color del
     * texto. El texto va blanco pleno y la atenuación la hace `opacity`;
     * las palabras aún no cantadas usan su propio dimColor.
     */
    val textColor = Color.White

    /*
     * Exagerado usa los extremos exactos del gradiente de Spicy
     * (`--gradient-alpha` 0.85 y `--gradient-alpha-end` 0.5); Normal conserva
     * el dim/bright de AMLL.
     */
    val waveDimColor =
        if (isExaggerated) {
            Color.White.copy(alpha = LyraAnimationSpec.SPICY_GRADIENT_DIM_ALPHA)
        } else {
            Color.White.copy(alpha = 0.46f)
        }

    val waveBrightColor =
        if (isExaggerated) {
            Color.White.copy(alpha = LyraAnimationSpec.SPICY_GRADIENT_BRIGHT_ALPHA)
        } else {
            Color.White
        }

    // ─────────────────────────────────────────────
    // Escala (resorte estilo AMLL)
    // ─────────────────────────────────────────────

    val scaleFocused = !isSelectionMode && !scrollExiting && (visualActive || visualPreActive)

    val restingScale =
        if (isExaggerated || isSelectionMode) {
            1f
        } else if (scaleFocused) {
            LyraAnimationSpec.ACTIVE_LINE_SCALE
        } else if (isNormal) {
            LyraAnimationSpec.NORMAL_INACTIVE_LINE_SCALE
        } else {
            LyraAnimationSpec.INACTIVE_LINE_SCALE
        }

    val targetScale =
        if (pressed) {
            LyraAnimationSpec.TOUCH_SCALE
        } else {
            restingScale
        }

    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = when {
            !animationsEnabled -> snap()
            pressed -> spring(dampingRatio = 0.85f, stiffness = 520f)
            isNormal -> spring(
                dampingRatio = LyraAnimationSpec.AMLL_SCALE_DAMPING_RATIO,
                stiffness = LyraAnimationSpec.NORMAL_SCALE_STIFFNESS,
            )
            else -> spring(
                dampingRatio = LyraAnimationSpec.AMLL_SCALE_DAMPING_RATIO,
                stiffness = LyraAnimationSpec.AMLL_SCALE_STIFFNESS,
            )
        },
        label = "LyraLineScale",
    )

    // ─────────────────────────────────────────────
    // Blur
    // ─────────────────────────────────────────────

    val animatedBlur by animateFloatAsState(
        targetValue = blurPx,
        animationSpec = if (animationsEnabled) {
            tween(
                durationMillis = LyraAnimationSpec.LINE_FADE_DURATION_MS,
                easing = CssEase,
            )
        } else {
            snap()
        },
        label = "LyraLineBlur",
    )

    val blurRadius =
        with(density) {
            animatedBlur.dp
        }

    val effectiveBlurRadius =
        if (!isNormal || isSelectionMode || isUserScrolling || blurPx <= 0f) {
            0.dp
        } else {
            blurRadius
        }

    // ─────────────────────────────────────────────
    // Seguridad para scale 1.04
    // ─────────────────────────────────────────────

    val normalScaleSafetyPadding = 0.dp
    val oppositeScaleSafetyPadding = 0.dp

    val startPadding =
        if (line.oppositeAligned) {
            oppositeScaleSafetyPadding + if (hasDuetLines) duetGutter else 0.dp
        } else {
            0.dp
        }

    val endPadding =
        if (!line.oppositeAligned) {
            normalScaleSafetyPadding + if (hasDuetLines) duetGutter else 0.dp
        } else {
            0.dp
        }

    // ─────────────────────────────────────────────
    // Origen de escala
    // ─────────────────────────────────────────────

    val transformOrigin =
        if (line.oppositeAligned) {
            TransformOrigin(pivotFractionX = 1f, pivotFractionY = 0.5f)
        } else {
            TransformOrigin(pivotFractionX = 0f, pivotFractionY = 0.5f)
        }

    // ─────────────────────────────────────────────
    // Render
    // ─────────────────────────────────────────────

    val textAlign = if (line.oppositeAligned) TextAlign.End else TextAlign.Start
    val romanization = remember(line) { line.romanizationText() }
    val translation = remember(line) { line.translationText() }

    val wordHighlight =
        wordByWordEnabled && (visualActive || visualPreActive || scrollExiting)

    val isAdjacentToSelection = isSelectionMode && !isSelectedForShare && (
            picker?.selectedIndices?.contains(index - 1) == true ||
                    picker?.selectedIndices?.contains(index + 1) == true
            )
    val isCutoutSelected = isSelectionMode && isSelectedForShare
    val effectiveWordHighlight = !isSelectionMode && wordHighlight
    val horizontalPad by animateDpAsState(
        targetValue = if (isSelectionMode) 12.dp else 0.dp,
        animationSpec = tween(durationMillis = 180),
        label = "lyric_selection_pad"
    )

    val cardBg by animateColorAsState(
        targetValue = when {
            isCutoutSelected -> Color.White
            isAdjacentToSelection -> Color.White.copy(alpha = 0.18f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 180),
        label = "lyric_selection_bg"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .graphicsLayer {
                compositingStrategy = if (isSelectionMode) {
                    CompositingStrategy.Offscreen
                } else {
                    CompositingStrategy.Auto
                }
                alpha = if (isSelectionMode) 1f else opacity
                scaleX = scale
                scaleY = scale
                this.transformOrigin = transformOrigin
            }
            .then(
                if (effectiveBlurRadius > 0.01.dp) {
                    Modifier.blur(
                        radius = effectiveBlurRadius,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded,
                    )
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    if (picker?.isActive == true) {
                        picker.toggle(index)
                    } else {
                        onSeek(line.startMs.coerceAtLeast(0L))
                    }
                },
                onLongClick = {
                    picker?.startWith(index)
                }
            )
            .padding(horizontal = horizontalPad, vertical = 10.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    if (isCutoutSelected) {
                        blendMode = BlendMode.DstOut
                    }
                },
            horizontalAlignment = if (line.oppositeAligned) Alignment.End else Alignment.Start,
        ) {
            if (animationLevel == LyricAnimationLevel.Exaggerated) {
                LyraWaveText(
                    text = line.text,
                    words = line.words,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                    dimColor = if (isSelectionMode) Color.White else waveDimColor,
                    brightColor = if (isSelectionMode) Color.White else waveBrightColor,
                    fallbackColor = textColor,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LyraWordMaskText(
                    text = line.text,
                    words = line.words,
                    frames = frame.words,
                    wordByWord = effectiveWordHighlight,
                    dimColor = if (isSelectionMode) Color.White else Color.White.copy(alpha = 0.46f),
                    brightColor = Color.White,
                    fallbackColor = textColor,
                    fontSize = fontSizeSp.sp,
                    lineHeight = (fontSizeSp * lineHeightMultiplier).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = textAlign,
                    positionMs = positionProvider,
                    tightFeather = isNormal,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            line.background.forEachIndexed { bgIndex, background ->
                val backgroundFrame = frame.backgrounds.getOrNull(bgIndex)
                val backgroundActive = backgroundFrame?.active == true
                val backgroundVisible = backgroundFrame?.active ?: visualActive
                val backgroundAlign = if (background.oppositeAligned) TextAlign.End else textAlign

                LyraBackgroundReveal(
                    visible = backgroundVisible,
                    animationsEnabled = animationsEnabled,
                    alignEnd = backgroundAlign == TextAlign.End,
                ) {
                    if (animationLevel == LyricAnimationLevel.Exaggerated) {
                        LyraWaveText(
                            text = background.text,
                            words = background.words,
                            positionMs = positionMs,
                            isPlaying = isPlaying,
                            dimColor = Color.White.copy(alpha = 0.34f),
                            brightColor = Color.White.copy(alpha = 0.92f),
                            fallbackColor = Color.White.copy(
                                alpha = if (backgroundActive) 0.70f else 0.40f,
                            ),
                            fontSize = (fontSizeSp * 0.56f).sp,
                            lineHeight = (fontSizeSp * 0.72f).sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = backgroundAlign,
                            modifier = Modifier.padding(top = 1.dp),
                        )
                    } else {
                        LyraWordMaskText(
                            text = background.text,
                            words = background.words,
                            frames = backgroundFrame?.words.orEmpty(),
                            wordByWord = effectiveWordHighlight,
                            dimColor = Color.White.copy(alpha = 0.30f),
                            brightColor = Color.White.copy(alpha = 0.92f),
                            fallbackColor = Color.White.copy(
                                alpha = if (backgroundActive) 0.76f else 0.40f,
                            ),
                            fontSize = (fontSizeSp * 0.56f).sp,
                            lineHeight = (fontSizeSp * 0.72f).sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = backgroundAlign,
                            modifier = Modifier.padding(top = 1.dp),
                            positionMs = positionProvider,
                            isBackground = true,
                        )
                    }
                }
            }

            if (showRomanization && romanization != null) {
                LyraSecondaryLyricText(
                    text = romanization,
                    color = Color.White.copy(alpha = if (isCutoutSelected) 0.85f else 0.58f),
                    fontSizeSp = fontSizeSp,
                    textAlign = textAlign,
                )
            }

            if (showTranslation && translation != null) {
                LyraSecondaryLyricText(
                    text = translation,
                    color = Color.White.copy(alpha = if (isCutoutSelected) 0.90f else 0.64f),
                    fontSizeSp = fontSizeSp,
                    textAlign = textAlign,
                )
            }
        }
    }
}

/**
 * Entrada y salida de las líneas de fondo, estilo AMLL: la línea nace pequeña y transparente
 * (escala [BG_HIDDEN_SCALE]), crece y se aclara al empezar a cantarse, y al terminar se
 * encoge y se desvanece. Opcionalmente su altura también se colapsa ([BG_COLLAPSE_HEIGHT]),
 * así las líneas de abajo se desplazan con suavidad en vez de dejar un hueco.
 */
@Composable
private fun LyraBackgroundReveal(
    visible: Boolean,
    animationsEnabled: Boolean,
    alignEnd: Boolean,
    content: @Composable () -> Unit,
) {
    val reveal by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = when {
            !animationsEnabled -> snap()
            visible -> tween(durationMillis = BG_ENTER_MS, easing = BgEnterEasing)
            else -> tween(durationMillis = BG_EXIT_MS, easing = BgExitEasing)
        },
        label = "LyraBackgroundReveal",
    )

    // Completamente oculta: ni se compone ni ocupa espacio.
    if (!visible && reveal <= 0.001f) return

    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val height = if (BG_COLLAPSE_HEIGHT) {
                    (placeable.height * reveal).roundToInt()
                } else {
                    placeable.height
                }
                layout(placeable.width, height) {
                    placeable.placeRelative(0, 0)
                }
            }
            .graphicsLayer {
                val progress = reveal.coerceIn(0f, 1f)
                alpha = progress
                val s = BG_HIDDEN_SCALE + (1f - BG_HIDDEN_SCALE) * progress
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(
                    pivotFractionX = if (alignEnd) 1f else 0f,
                    pivotFractionY = 0.5f,
                )
            },
    ) {
        content()
    }
}

@Composable
private fun LyraSecondaryLyricText(
    text: String,
    color: Color,
    fontSizeSp: Float,
    textAlign: TextAlign,
) {
    Text(
        text = text,
        color = color,
        fontSize = (fontSizeSp * 0.54f).sp,
        lineHeight = (fontSizeSp * 0.70f).sp,
        fontWeight = FontWeight.Medium,
        textAlign = textAlign,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 1.dp),
    )
}

private val CssEase = CubicBezierEasing(0.25f, 0.10f, 0.25f, 1.00f)

private val BgEnterEasing = CubicBezierEasing(0.20f, 0.90f, 0.30f, 1.00f)
private val BgExitEasing = CubicBezierEasing(0.40f, 0.00f, 0.20f, 1.00f)

private const val BG_ENTER_MS = 480
private const val BG_EXIT_MS = 320
private const val BG_HIDDEN_SCALE = 0.8f

/** Pon false si tu lista cachea la altura de cada línea y no tolera que cambie animada. */
private const val BG_COLLAPSE_HEIGHT = true

internal val LyraScrollEasing = CubicBezierEasing(0.41f, 0.00f, 0.12f, 0.99f)