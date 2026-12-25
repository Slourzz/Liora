package com.styropyr0.prismal.sources

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import com.styropyr0.prismal.internal.capturePrismalLayer

/**
 * Remembers a snapshot-backed flag that returns `true` while [scrollableState] is idle
 * and `false` while scrolling/flinging.
 *
 * Designed to be passed as `captureEnabled = rememberCaptureEnabledWhileIdle(listState)`
 * so glass overlays pause backdrop re-recording during fast scrolls and automatically
 * capture a crisp frame as soon as scrolling settles.
 */
@Composable
fun rememberCaptureEnabledWhileIdle(
    scrollableState: ScrollableState,
): () -> Boolean {
    val isIdle by remember(scrollableState) {
        derivedStateOf { !scrollableState.isScrollInProgress }
    }
    return remember { { isIdle } }
}

/**
 * Records this composable's drawn content into [backdrop] so glass surfaces can sample it.
 *
 * Apply to background layers (images, scroll content, etc.) before drawing glass on top.
 *
 * @param captureEnabled Consulted during every draw. When it returns `false` the content is
 *   still drawn to the screen but is *not* re-recorded into the backdrop; glass surfaces keep
 *   sampling the last captured frame. During a scroll this halves the draw cost because the
 *   content no longer has to be recorded into an offscreen layer every frame, and the sampled
 *   frame is heavily blurred anyway. The flag is read in the draw phase, so a snapshot-backed
 *   value invalidates only drawing when it flips.
 */
fun Modifier.prismalGlassLayer(
    backdrop: PrismalGlassLayer,
    captureEnabled: () -> Boolean = { true },
): Modifier = this then PrismalGlassLayerElement(backdrop, captureEnabled)

private class PrismalGlassLayerElement(
    val backdrop: PrismalGlassLayer,
    val captureEnabled: () -> Boolean,
) : ModifierNodeElement<PrismalGlassLayerNode>() {

    override fun create(): PrismalGlassLayerNode {
        return PrismalGlassLayerNode(backdrop, captureEnabled)
    }

    override fun update(node: PrismalGlassLayerNode) {
        if (node.backdrop != backdrop) {
            node.backdrop.layerCoordinates = null
            node.backdrop = backdrop
        }
        node.captureEnabled = captureEnabled
        node.invalidateDraw()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "prismalGlassLayer"
        properties["backdrop"] = backdrop
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PrismalGlassLayerElement) return false

        if (backdrop != other.backdrop) return false
        if (captureEnabled !== other.captureEnabled) return false

        return true
    }

    override fun hashCode(): Int {
        return backdrop.hashCode()
    }
}

private class PrismalGlassLayerNode(
    var backdrop: PrismalGlassLayer,
    var captureEnabled: () -> Boolean,
) : DrawModifierNode, GlobalPositionAwareModifierNode, Modifier.Node() {

    override fun ContentDrawScope.draw() {
        drawContent()
        // La captura se salta cuando el contenido es pasajero (p. ej. durante
        // un scroll): se sigue viendo el último fotograma grabado, que ya está
        // muy desenfocado, y el próximo frame en reposo lo refresca.
        if (!captureEnabled()) return
        capturePrismalLayer(
            layer = backdrop.graphicsLayer,
            captureScale = backdrop.captureScale,
        ) {
            backdrop.onDraw(this@draw)
        }
        backdrop.notifyContentRecorded()
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            val wasUnset = backdrop.layerCoordinates == null
            backdrop.layerCoordinates = coordinates
            if (wasUnset) {
                invalidateDraw()
            }
        }
    }

    override fun onDetach() {
        backdrop.layerCoordinates = null
    }
}