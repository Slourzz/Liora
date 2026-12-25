package com.liora.android.ui.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Núcleo unificado de "Liora Fusion + Soft":
 * - Genera `ImageVector` compatibles directo con `Icon(...)`
 * - Geometría redondeada mediante `quadTo` en `PathBuilder`
 * - Una sola `List<PathNode>` produce tanto `.outline` como `.filled`
 */
object LioraIconSpec {
    const val SIZE = 24f
    const val STROKE_REGULAR = 1.95f
    const val STROKE_BOLD = 2.25f
    val Ink = SolidColor(Color.Black)

    /** Convierte una sola definición de nodos en pareja Outline + Filled idéntica. */
    fun pair(
        name: String,
        nodes: List<PathNode>,
        outlineWidth: Float = STROKE_REGULAR,
        fillType: PathFillType = PathFillType.EvenOdd,
    ): LioraIconPair = LioraIconPair(
        outline = buildVector(
            name = "${name}_outline",
            nodes = nodes,
            fillType = fillType,
            filled = false,
            strokeWidth = outlineWidth,
        ),
        filled = buildVector(
            name = "${name}_filled",
            nodes = nodes,
            fillType = fillType,
            filled = true,
            strokeWidth = 0f,
        ),
    )

    /** Pareja Outline + Filled a partir de un `PathBuilder` compartido. */
    fun pair(
        name: String,
        outlineWidth: Float = STROKE_REGULAR,
        fillType: PathFillType = PathFillType.EvenOdd,
        block: PathBuilder.() -> Unit,
    ): LioraIconPair = pair(
        name = name,
        nodes = PathBuilder().apply(block).nodes,
        outlineWidth = outlineWidth,
        fillType = fillType,
    )

    /** Para iconos de solo trazo (Search, Shuffle, Repeat, Chevrons, Plus, Check). */
    fun stroked(
        name: String,
        width: Float = STROKE_REGULAR,
        block: PathBuilder.() -> Unit,
    ): ImageVector = buildVector(
        name = name,
        nodes = PathBuilder().apply(block).nodes,
        fillType = PathFillType.NonZero,
        filled = false,
        strokeWidth = width,
    )

    /**
     * Relleno sólido con un borde redondeado de [roundStroke] para suavizar
     * cualquier vértice (compatibilidad con los iconos ya definidos).
     */
    fun softSolid(
        name: String,
        roundStroke: Float = 1.6f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = SIZE.dp,
        defaultHeight = SIZE.dp,
        viewportWidth = SIZE,
        viewportHeight = SIZE,
    ).apply {
        addPath(
            pathData = PathBuilder().apply(block).nodes,
            pathFillType = PathFillType.NonZero,
            fill = Ink,
            stroke = Ink,
            strokeLineWidth = roundStroke,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    private fun buildVector(
        name: String,
        nodes: List<PathNode>,
        fillType: PathFillType,
        filled: Boolean,
        strokeWidth: Float,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = SIZE.dp,
        defaultHeight = SIZE.dp,
        viewportWidth = SIZE,
        viewportHeight = SIZE,
    ).apply {
        addPath(
            pathData = nodes,
            pathFillType = fillType,
            fill = if (filled) Ink else null,
            stroke = if (filled) null else Ink,
            strokeLineWidth = if (filled) 0f else strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()
}

/** Pareja inmutable Outline / Filled construida a partir del MISMO `List<PathNode>`. */
class LioraIconPair internal constructor(
    val outline: ImageVector,
    val filled: ImageVector,
) {
    fun get(selected: Boolean): ImageVector = if (selected) filled else outline
}

/**
 * Mismo algoritmo `softPolygon` de `LioraSoftIcons`, ahora devolviendo `PathNode`
 * vía `PathBuilder.quadTo` para usarse dentro de `ImageVector`.
 */
fun PathBuilder.softPolygon(
    points: List<Offset>,
    cornerRadius: Float,
): PathBuilder {
    val n = points.size
    if (n < 3) return this
    for (i in 0 until n) {
        val prev = points[(i - 1 + n) % n]
        val corner = points[i]
        val next = points[(i + 1) % n]

        val into = corner - prev
        val out = next - corner
        val intoLen = into.getDistance().coerceAtLeast(0.0001f)
        val outLen = out.getDistance().coerceAtLeast(0.0001f)

        val r = minOf(cornerRadius, intoLen * 0.45f, outLen * 0.45f)
        val a = corner - (into / intoLen) * r
        val b = corner + (out / outLen) * r

        if (i == 0) moveTo(a.x, a.y) else lineTo(a.x, a.y)
        quadTo(corner.x, corner.y, b.x, b.y)
    }
    return close()
}

/** Añade un rectángulo/píldora con esquinas redondeadas usando `quadTo`. */
fun PathBuilder.softRoundRect(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float,
): PathBuilder {
    val r = minOf(radius, (right - left) * 0.5f, (bottom - top) * 0.5f)
    moveTo(left + r, top)
    lineTo(right - r, top)
    quadTo(right, top, right, top + r)
    lineTo(right, bottom - r)
    quadTo(right, bottom, right - r, bottom)
    lineTo(left + r, bottom)
    quadTo(left, bottom, left, bottom - r)
    lineTo(left, top + r)
    quadTo(left, top, left + r, top)
    return close()
}

/** Círculo exacto en `PathBuilder` (útil para huecos con `EvenOdd`, ej. Settings/Profile). */
fun PathBuilder.circle(cx: Float, cy: Float, radius: Float): PathBuilder {
    moveTo(cx - radius, cy)
    arcToRelative(radius, radius, 0f, true, true, radius * 2f, 0f)
    arcToRelative(radius, radius, 0f, true, true, -radius * 2f, 0f)
    return close()
}

/**
 * Animación squash & bounce (deferida a fase Draw con `graphicsLayer` para evitar recomposiciones).
 */
@Composable
fun LioraBounceIconButton(
    icon: ImageVector,
    contentDescription: String,
    stateKey: Any,
    onClick: () -> Unit,
    tint: Color = Color.White,
    iconSize: Dp = 24.dp,
    enabled: Boolean = true,
    bouncy: Boolean = true,
    modifier: Modifier = Modifier,
    directionPulse: Int = 0,
) {
    val scaleX = remember { Animatable(1f) }
    val scaleY = remember { Animatable(1f) }
    var firstFrame by remember { mutableStateOf(true) }
    var pressPulse by remember { mutableIntStateOf(0) }
    val nudgeX = remember { Animatable(0f) }

    LaunchedEffect(stateKey, pressPulse) {
        if (firstFrame) {
            firstFrame = false
            return@LaunchedEffect
        }
        coroutineScope {
            launch { scaleX.animateTo(if (bouncy) 1.15f else 1.08f, tween(65)) }
            launch { scaleY.animateTo(if (bouncy) 0.84f else 0.92f, tween(65)) }
        }
        val spec = spring<Float>(
            dampingRatio = if (bouncy) Spring.DampingRatioMediumBouncy else Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMedium,
        )
        coroutineScope {
            launch { scaleX.animateTo(1f, spec) }
            launch { scaleY.animateTo(1f, spec) }
        }
    }
    LaunchedEffect(directionPulse) {
        if (directionPulse != 0) {
            val sign = if (directionPulse > 0) 1f else -1f
            nudgeX.snapTo(sign * 7f)
            nudgeX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 520f))
        }
    }

    IconButton(
        onClick = {
            pressPulse += 1
            onClick()
        },
        enabled = enabled,
        modifier = modifier.graphicsLayer {
            this.scaleX = scaleX.value
            this.scaleY = scaleY.value
        },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.graphicsLayer { translationX = nudgeX.value }.size(iconSize),
        )
    }
}
