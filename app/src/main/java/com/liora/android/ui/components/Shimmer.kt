package com.liora.android.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate

/**
 * Allows scrollable pages to suspend decorative artwork motion while the user
 * is actively scrolling. The default keeps existing shimmer behavior in places
 * that do not provide a scroll policy.
 */
val LocalShimmerMotionEnabled = compositionLocalOf { true }

/**
 * La banda de luz: el brillo que recorre el contenido mientras espera.
 *
 * El contenido se dibuja dos veces. La primera, apagado, para que se vea la
 * forma; la segunda con la banda por encima, recortada con la propia forma
 * (la banda solo se ve donde el contenido es opaco). Así el brillo respeta los
 * bordes del icono en vez de pintar un rectángulo encima.
 *
 * La banda va en diagonal, de la esquina superior izquierda a la inferior
 * derecha: para eso se gira el lienzo 45° y la banda viaja por él. El viaje
 * llega más lejos de lo que el icono ocupa, de modo que la banda sale del
 * todo antes de volver a empezar y el bucle no se nota.
 *
 * @param travel dónde está la banda: -1.3 la saca del todo por la esquina
 * superior izquierda y 1.3 por la inferior derecha. Se lee al dibujar, así
 * que el brillo no obliga a recomponer nada.
 * @param baseAlpha cuán apagado queda el contenido bajo el brillo.
 */
fun Modifier.shimmerBand(travel: () -> Float, baseAlpha: Float = 0.34f): Modifier =
    drawWithCache {
        // La geometría no depende de la posición animada de la banda. Se
        // prepara una vez por tamaño, en lugar de asignar objetos en cada frame.
        val w = size.width
        val bounds = Rect(Offset.Zero, size)
        val bandHalf = w * 0.35f
        val bandTopLeft = Offset(-w * 2f, -w * 2f)
        val bandSize = Size(w * 4f, w * 4f)
        val pivot = Offset(w / 2f, size.height / 2f)
        val baseLayerPaint = Paint().apply { alpha = baseAlpha }
        val highlightLayerPaint = Paint()
        val bandColors = listOf(
            Color.Transparent,
            Color.Transparent,
            Color.White.copy(alpha = 0.95f),
            Color.Transparent,
            Color.Transparent,
        )

        onDrawWithContent {
            val center = w * travel()

            // La base: el contenido se ve, pero sin brillo.
            drawIntoCanvas { canvas ->
                canvas.saveLayer(bounds, baseLayerPaint)
                drawContent()
                canvas.restore()
            }

            // La segunda pasada conserva la máscara SrcIn de la forma original.
            drawIntoCanvas { canvas ->
                canvas.saveLayer(bounds, highlightLayerPaint)
                drawContent()
                rotate(degrees = 45f, pivot = pivot) {
                    val band = Brush.horizontalGradient(
                        colors = bandColors,
                        startX = center - bandHalf,
                        endX = center + bandHalf,
                    )
                    drawRect(
                        brush = band,
                        topLeft = bandTopLeft,
                        size = bandSize,
                        blendMode = BlendMode.SrcIn,
                    )
                }
                canvas.restore()
            }
        }
    }

/**
 * El brillo de trabajo: la banda de luz que recorre el contenido mientras
 * espera. Es [shimmerBand] con la banda ya en marcha.
 *
 * El viaje va de -1.3 a 1.3 para que la banda entre y salga del todo antes de
 * volver a empezar: si el reinicio la pillara a medio camino, se notaría un
 * salto al final del bucle.
 */
@Composable
fun Modifier.shimmerWhileWorking(
    durationMs: Int = 1400,
    baseAlpha: Float = 0.34f,
): Modifier {
    val motionEnabled = LocalShimmerMotionEnabled.current
    // Animatable conserva la posición si el scroll suspende el brillo; al
    // reanudarse continúa desde ese punto en lugar de reiniciar visualmente.
    val travel = remember { Animatable(-1.3f) }

    LaunchedEffect(motionEnabled, durationMs) {
        if (!motionEnabled) return@LaunchedEffect

        while (true) {
            val remaining = ((1.3f - travel.value) / 2.6f).coerceIn(0f, 1f)
            val remainingDuration = (durationMs * remaining).toInt().coerceAtLeast(1)
            travel.animateTo(
                targetValue = 1.3f,
                animationSpec = tween(remainingDuration, easing = LinearEasing),
            )
            travel.snapTo(-1.3f)
        }
    }

    return shimmerBand(travel = { travel.value }, baseAlpha = baseAlpha)
}
