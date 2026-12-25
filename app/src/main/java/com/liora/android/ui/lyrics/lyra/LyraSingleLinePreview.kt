package com.liora.android.ui.lyrics.lyrics.lyra

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.model.LyricLine
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.ui.lyrics.lyrics.lyra.engine.LyraLyricsEngine
import com.liora.android.ui.lyrics.lyrics.lyra.engine.rememberLyraPlaybackClock
import com.liora.android.ui.lyrics.lyrics.lyra.renderer.LyraWaitingDots
import com.liora.android.ui.lyrics.lyrics.lyra.renderer.LyraWaveText
import com.liora.android.ui.lyrics.lyrics.lyra.renderer.LyraWordMaskText
import kotlin.math.roundToInt
import com.liora.android.ui.components.LioraIcons

/** Tamaño de la flecha y aire que deja entre ella y el final de la frase. */
private val PreviewArrowSize = 11.dp
private val PreviewArrowGap = 5.dp

/** Guarda el último valor no nulo: la animación de salida de los puntos lo necesita. */
private class LastValue<T>(var value: T)

/**
 * Lo que enseña el preview: una línea de la letra o, en los silencios largos,
 * solo los puntos de espera.
 */
private data class PreviewContent(val index: Int, val dots: Boolean)

/** Anchos (px) que necesita el morph entre verso y puntos de espera. */
private class MorphSizes(var text: Float = 0f, var dots: Float = 0f)

@Composable
fun LyraSingleLinePreview(
    lyrics: List<LyricLine>,
    positionMs: Long,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    animationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clock = rememberLyraPlaybackClock(positionMs, isPlaying)
    val engine = remember { LyraLyricsEngine() }
    LaunchedEffect(lyrics) { engine.reset(positionMs.coerceAtLeast(0L).toDouble()) }
    val frame = engine.update(
        lyrics = lyrics,
        positionMs = clock.positionMs,
        computeWordFrames = animationLevel != LyricAnimationLevel.Simple,
    )

    val gap = frame.instrumentalGap
    val lastGap = remember { LastValue(gap) }
    if (gap != null) lastGap.value = gap

    val candidate = frame.activeLineIndices.firstOrNull() ?: frame.focusLineIndex
    val activeIndex = candidate?.takeIf { it in lyrics.indices }
    val showDots = gap != null
    if (activeIndex == null && !showDots) return

    val sizes = remember { MorphSizes() }
    // Solo hay morph cuando el último cambio fue entre verso y puntos.
    val lastDots = remember { LastValue(showDots) }
    val lastKey = remember { LastValue<Any?>(null) }
    val morphing = remember { LastValue(false) }
    val key: Any = if (showDots) "dots" else lyrics[activeIndex!!].startMs
    if (key != lastKey.value) {
        morphing.value = lastKey.value != null && lastDots.value != showDots
        lastKey.value = key
        lastDots.value = showDots
    }

    val interaction = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    var boxHeight by remember { mutableIntStateOf(0) }
    var activeLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var hasMeasuredOnce by remember { mutableStateOf(false) }
    val lastTarget = remember { FloatArray(2) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { boxHeight = it.height }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        val arrowSizePx = with(density) { PreviewArrowSize.toPx() }
        val gapPx = with(density) { PreviewArrowGap.toPx() }
        val fullWidthPx = constraints.maxWidth

        // Toma las coordenadas reales de la última línea pintada en pantalla.
        activeLayout?.takeIf { it.lineCount > 0 }?.let { layout ->
            val last = layout.lineCount - 1
            val top = layout.getLineTop(last)
            val bottom = layout.getLineBottom(last)
            val endX = layout.getLineRight(last)
            val textTopInBox = if (boxHeight > layout.size.height) {
                (boxHeight - layout.size.height) / 2f
            } else {
                0f
            }
            val centerY = textTopInBox + (top + bottom) / 2f
            lastTarget[0] = (endX + gapPx).coerceAtMost(fullWidthPx - arrowSizePx)
            lastTarget[1] = centerY - arrowSizePx / 2f
            hasMeasuredOnce = true
        }

        val animateArrow = animationsEnabled && hasMeasuredOnce
        val arrowSpec: AnimationSpec<Float> = if (animateArrow) {
            spring<Float>(dampingRatio = 0.72f, stiffness = 380f)
        } else {
            snap<Float>()
        }
        val arrowX by animateFloatAsState(lastTarget[0], arrowSpec, label = "flecha x")
        val arrowY by animateFloatAsState(
            lastTarget[1],
            if (animateArrow) spring<Float>(stiffness = 520f) else snap<Float>(),
            label = "flecha y",
        )
        val arrowAlpha by animateFloatAsState(
            targetValue = if (showDots) 0f else 1f,
            animationSpec = tween(180),
            label = "flecha visible",
        )

        AnimatedContent(
            targetState = PreviewContent(index = activeIndex ?: -1, dots = showDots),
            contentKey = { state ->
                if (state.dots) "dots" else (lyrics.getOrNull(state.index)?.startMs ?: state.index)
            },
            transitionSpec = {
                if (animationsEnabled) {
                    fadeIn(tween(LyraEnterMs, LyraEnterDelayMs, FastOutSlowInEasing))
                        .togetherWith(fadeOut(tween(LyraExitMs, easing = FastOutSlowInEasing)))
                        .using(SizeTransform(clip = false))
                } else {
                    fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                }
            },
            label = "lyra-player-line-preview",
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.padding(end = PreviewArrowSize + PreviewArrowGap),
        ) { state ->
            val grain = lyraGrainModifier(animationsEnabled) { amount ->
                if (morphing.value && sizes.text > 0f && sizes.dots > 0f) {
                    // El verso se encoge hasta los puntos; los puntos se estiran hasta el verso.
                    val target = if (state.dots) {
                        (sizes.text / sizes.dots).coerceIn(1f, 4f)
                    } else {
                        (sizes.dots / sizes.text).coerceIn(0.12f, 1f)
                    }
                    transformOrigin = TransformOrigin(0f, 0.5f)
                    scaleX = 1f + (target - 1f) * amount
                    scaleY = if (state.dots) 1f else 1f - 0.6f * amount
                }
            }
            if (state.dots) {
                Row(
                    modifier = Modifier.fillMaxWidth().then(grain),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val dotsGap = gap ?: lastGap.value
                    if (dotsGap != null) {
                        LyraWaitingDots(
                            gap = dotsGap,
                            positionMs = frame.positionMs,
                            isPlaying = isPlaying,
                            simpleStyle = animationLevel == LyricAnimationLevel.Simple,
                            normalStyle = animationLevel == LyricAnimationLevel.Normal,
                            modifier = Modifier
                                .onSizeChanged { sizes.dots = it.width.toFloat() }
                                .padding(vertical = 2.dp),
                        )
                    }
                }
            } else {
                val line = lyrics.getOrNull(state.index) ?: return@AnimatedContent
                val lineFrame = frame.lines.getOrNull(state.index)
                val lineIsActive = state.index in frame.activeLineIndices

                Row(
                    modifier = Modifier.fillMaxWidth().then(grain),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (animationLevel == LyricAnimationLevel.Exaggerated) {
                        LyraWaveText(
                            text = line.text,
                            words = line.words,
                            positionMs = frame.positionMs,
                            isPlaying = isPlaying,
                            dimColor = Color.White.copy(alpha = 0.44f),
                            brightColor = Color.White.copy(alpha = 0.96f),
                            fallbackColor = Color.White.copy(
                                alpha = if (lineIsActive) 0.88f else 0.50f,
                            ),
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Clip,
                            fillWidth = false,
                            onTextLayout = { layout ->
                                if (state.index == activeIndex) {
                                    activeLayout = layout
                                    sizes.text = (0 until layout.lineCount)
                                        .maxOfOrNull { layout.getLineRight(it) } ?: 0f
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        LyraWordMaskText(
                            text = line.text,
                            words = line.words,
                            frames = lineFrame?.words.orEmpty(),
                            wordByWord = animationLevel != LyricAnimationLevel.Simple,
                            dimColor = Color.White.copy(alpha = 0.44f),
                            brightColor = Color.White.copy(alpha = 0.96f),
                            fallbackColor = Color.White.copy(
                                alpha = if (lineIsActive) 0.88f else 0.50f,
                            ),
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Clip,
                            fillWidth = false,
                            onTextLayout = { layout ->
                                if (state.index == activeIndex) {
                                    activeLayout = layout
                                    sizes.text = (0 until layout.lineCount)
                                        .maxOfOrNull { layout.getLineRight(it) } ?: 0f
                                }
                            },
                            modifier = Modifier.weight(1f, fill = false),
                            positionMs = { frame.positionMs },
                        )
                    }
                }
            }
        }

        Icon(
            imageVector = LioraIcons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = "Abrir letras",
            tint = Color.White.copy(alpha = 0.42f),
            modifier = Modifier
                .offset { IntOffset(arrowX.roundToInt(), arrowY.roundToInt()) }
                .size(PreviewArrowSize)
                .graphicsLayer { alpha = arrowAlpha },
        )
    }
}