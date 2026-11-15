/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package com.liora.android.ui.components.backdrop.internal

import android.os.Trace
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toIntSize

// Vendored change: the upstream declaration used an experimental Kotlin context
// parameter (`context(node: DelegatableNode)`), which would require enabling
// -Xcontext-parameters for the whole app module; the node is an explicit
// parameter instead.
internal fun DrawScope.recordLayer(
    node: DelegatableNode,
    layer: GraphicsLayer,
    size: IntSize = this.size.toIntSize(),
    block: DrawScope.() -> Unit
) {
    val density = node.requireDensity()
    Trace.beginSection("Liora.LayerRecorder.record")
    try {
        layer.record(size) {
            val prevDensity = drawContext.density
            drawContext.density = density
            try {
                Trace.beginSection("Liora.LayerRecorder.content")
                try {
                    this.block()
                } finally {
                    Trace.endSection()
                }
            } finally {
                drawContext.density = prevDensity
            }
        }
    } finally {
        Trace.endSection()
    }
}

// ContentDrawScope overload for callbacks that must invoke drawContent().
// The callback is invoked on the original content scope, matching the previous
// LayerBackdropModifier behavior while allowing its function object to be reused.
internal fun ContentDrawScope.recordLayer(
    node: DelegatableNode,
    layer: GraphicsLayer,
    size: IntSize = this.size.toIntSize(),
    block: ContentDrawScope.() -> Unit
) {
    val density = node.requireDensity()
    Trace.beginSection("Liora.LayerRecorder.record")
    try {
        layer.record(size) {
            val prevDensity = drawContext.density
            drawContext.density = density
            try {
                Trace.beginSection("Liora.LayerRecorder.content")
                try {
                    block.invoke(this@recordLayer)
                } finally {
                    Trace.endSection()
                }
            } finally {
                drawContext.density = prevDensity
            }
        }
    } finally {
        Trace.endSection()
    }
}
