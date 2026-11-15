/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package com.liora.android.ui.components.backdrop.backdrops

import android.os.Trace
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.liora.android.ui.components.backdrop.internal.recordLayer

fun Modifier.layerBackdrop(backdrop: LayerBackdrop): Modifier =
    this then LayerBackdropElement(backdrop)

private class LayerBackdropElement(
    val backdrop: LayerBackdrop
) : ModifierNodeElement<LayerBackdropNode>() {

    override fun create(): LayerBackdropNode {
        return LayerBackdropNode(backdrop)
    }

    override fun update(node: LayerBackdropNode) {
        if (node.backdrop !== backdrop) {
            node.backdrop.layerCoordinates = null
            node.backdrop.hasRecordedSnapshot = false
            node.backdrop = backdrop
            backdrop.hasRecordedSnapshot = false
            node.invalidateDraw()
        }
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "layerBackdrop"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LayerBackdropElement) return false

        if (backdrop != other.backdrop) return false

        return true
    }

    override fun hashCode(): Int {
        return backdrop.hashCode()
    }
}

private class LayerBackdropNode(
    var backdrop: LayerBackdrop
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    // Reuse the recording block; this node can draw on every frame while a page
    // animates, so an inline capturing lambda would otherwise be allocated each time.
    private val recordBackdropBlock: ContentDrawScope.() -> Unit = {
        backdrop.onDraw(this)
    }

    override fun ContentDrawScope.draw() {
        // Keep the normal Compose draw pass as the visible output. The backdrop
        // is a secondary recording used by Glass surfaces; it must never become
        // the page's own visible output by drawing its GraphicsLayer back into
        // the same node. Doing record-then-composite here changes the RenderNode
        // ownership graph and can create a recursive layer dependency in Skia.
        drawContent()

        if (size.width < 1f || size.height < 1f) {
            backdrop.hasRecordedSnapshot = false
            return
        }

        // A glass menu pins the last complete snapshot while it animates. The
        // page is still drawn normally above; only the secondary recording is
        // skipped until the freeze is released.
        if (!backdrop.isSnapshotFrozen || !backdrop.hasRecordedSnapshot) {
            Trace.beginSection("Liora.PageBackdrop.record")
            try {
                recordLayer(
                    this@LayerBackdropNode,
                    backdrop.graphicsLayer,
                    block = recordBackdropBlock
                )
                backdrop.hasRecordedSnapshot = true
            } finally {
                Trace.endSection()
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            backdrop.layerCoordinates = coordinates
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
        backdrop.hasRecordedSnapshot = false
    }
}
