package com.liora.android.ui.components

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import com.liora.android.ui.icons.LioraUiIcons
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Color base que las fichas de playlist/álbum aportan a la banda de cola.
 * Si no se define, se usa el color primario del tema actual.
 */
val LocalQueueSwipeBandColor = compositionLocalOf<Color?> { null }

/** Versión más clara y suave del color del contexto para la banda de cola. */
fun softerQueueSwipeBandColor(base: Color): Color = lerp(base, Color.White, 0.45f)

/**
 * Gestos de fila al estilo Spotify.
 *
 * - Deslizar a la derecha: banda con un tono más claro del fondo actual y el
 *   icono de cola de Liora.
 * - Deslizar a la izquierda (si [onSwipeToLike] existe): banda roja con el
 *   corazon de Liora para sumar la cancion a "Me gusta".
 *
 * La fila sigue al dedo, vibra al cruzar el umbral y vuelve con un rebote tipo
 * resorte. [bandExtension] permite empujar el borde de la banda bajo el padding
 * inicial de la fila.
 */
@Composable
fun QueueSwipeBox(
    key: Any?,
    onAddToQueue: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSwipeToLike: (() -> Unit)? = null,
    bandColor: Color? = null,
    iconTint: Color = Color(0xFF101010),
    likeBandColor: Color = Color(0xFFE53935),
    likeIconTint: Color = Color.White,
    bandExtension: Dp = 0.dp,
    content: @Composable (swipeModifier: Modifier) -> Unit,
) {
    val resolvedBandColor = bandColor
        ?: LocalQueueSwipeBandColor.current
        ?: softerQueueSwipeBandColor(MaterialTheme.colorScheme.background)
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentAddToQueue by rememberUpdatedState(onAddToQueue)
    val currentLike by rememberUpdatedState(onSwipeToLike)

    val threshold = with(density) { 82.dp.toPx() }
    val maxDrag = threshold * 1.4f
    val minDrag = if (onSwipeToLike != null) -maxDrag else 0f
    val offset = remember(key) { Animatable(0f) }
    var queueBuzzed by remember(key) { mutableStateOf(false) }
    var likeBuzzed by remember(key) { mutableStateOf(false) }

    val queueProgress = (offset.value / threshold).coerceIn(0f, 1f)
    val likeProgress = (-offset.value / threshold).coerceIn(0f, 1f)
    val bandWidth = with(density) { kotlin.math.abs(offset.value).toDp() + bandExtension }

    Box(modifier = modifier) {
        if (enabled && offset.value > 0f) {
            // matchParentSize toma el alto exacto de la fila sin alterarlo.
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(bandWidth)
                        .background(resolvedBandColor)
                        .clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    LioraAddToQueueIcon(
                        tint = iconTint.copy(alpha = queueProgress),
                        size = 24.dp,
                        modifier = Modifier.graphicsLayer {
                            val s = 0.8f + 0.2f * queueProgress
                            scaleX = s
                            scaleY = s
                        },
                    )
                }
            }
        }

        if (enabled && offset.value < 0f && onSwipeToLike != null) {
            Box(modifier = Modifier.matchParentSize()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .width(bandWidth)
                        .background(likeBandColor)
                        .clipToBounds(),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraUiIcons.HeartFilled,
                        contentDescription = "Agregar a Me gusta",
                        tint = likeIconTint.copy(alpha = likeProgress),
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                val s = 0.8f + 0.2f * likeProgress
                                scaleX = s
                                scaleY = s
                            },
                    )
                }
            }
        }

        content(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offset.value }
                .then(
                    if (enabled) {
                        Modifier.pointerInput(key) {
                            detectHorizontalDragGestures(
                                onHorizontalDrag = { _, amount ->
                                    val next = (offset.value + amount)
                                        .coerceIn(minDrag, maxDrag)
                                    scope.launch { offset.snapTo(next) }
                                    if (!queueBuzzed && next >= threshold) {
                                        queueBuzzed = true
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    if (!likeBuzzed && next <= -threshold) {
                                        likeBuzzed = true
                                        haptics.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                },
                                onDragEnd = {
                                    val value = offset.value
                                    queueBuzzed = false
                                    likeBuzzed = false
                                    when {
                                        value >= threshold -> {
                                            currentAddToQueue()
                                            Toast.makeText(
                                                context,
                                                "Agregada a la cola",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                        value <= -threshold && currentLike != null -> {
                                            // El mensaje de confirmacion lo publica el
                                            // ViewModel ("Añadida a Me gusta").
                                            currentLike?.invoke()
                                        }
                                    }
                                    scope.launch {
                                        offset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.62f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                },
                                onDragCancel = {
                                    queueBuzzed = false
                                    likeBuzzed = false
                                    scope.launch {
                                        offset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.75f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        )
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        )
    }
}
