package com.styropyr0.prismal.internal

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toIntSize
import kotlin.math.roundToInt

context(node: DelegatableNode)
internal fun DrawScope.capturePrismalLayer(
    layer: GraphicsLayer,
    size: IntSize = this.size.toIntSize(),
    captureScale: Float = 1f,
    block: DrawScope.() -> Unit
) {
    val scale = captureScale.coerceIn(0.05f, 1f)
    val targetSize = if (scale == 1f) {
        size
    } else {
        IntSize(
            width = (size.width * scale).roundToInt().coerceAtLeast(1),
            height = (size.height * scale).roundToInt().coerceAtLeast(1)
        )
    }

    val density = node.requireDensity()
    layer.record(targetSize) {
        val prevDensity = drawContext.density
        drawContext.density = density
        try {
            if (scale == 1f) {
                this.block()
            } else {
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero) {
                    this.block()
                }
            }
        } finally {
            drawContext.density = prevDensity
        }
    }
}