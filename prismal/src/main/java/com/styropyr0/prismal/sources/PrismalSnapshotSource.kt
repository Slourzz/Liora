package com.styropyr0.prismal.sources

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.internal.PrismalLayerTransformScope
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException

private const val DEFAULT_SNAPSHOT_SCALE = 0.25f

/**
 * Remembers a static-snapshot [PrismalBackdrop] for dialogs, bottom sheets, and menus
 * that sit over mostly static content.
 *
 * Call [PrismalSnapshotSource.capture] when the overlay opens and [PrismalSnapshotSource.release]
 * when it closes so zero live layer recording occurs while the overlay is visible.
 */
@Composable
fun rememberPrismalSnapshotSource(
    snapshotScale: Float = DEFAULT_SNAPSHOT_SCALE,
    floor: Color = Color.Unspecified
): PrismalSnapshotSource {
    val scale = snapshotScale.coerceIn(0.05f, 1f)
    val source = remember(scale, floor) {
        PrismalSnapshotSource(snapshotScale = scale, floor = floor)
    }
    DisposableEffect(source) {
        onDispose { source.release() }
    }
    return source
}

/**
 * Static [ImageBitmap]-backed [PrismalBackdrop].
 *
 * Records its attached source once per [capture] call at [snapshotScale], avoiding per-frame
 * layer re-recording while static overlays (dialogs, context menus, modal sheets) stay open.
 */
@Stable
class PrismalSnapshotSource internal constructor(
    val snapshotScale: Float = DEFAULT_SNAPSHOT_SCALE,
    val floor: Color = Color.Unspecified
) : PrismalBackdrop {

    override val isCoordinatesDependent: Boolean = true

    internal var sourceLayer: GraphicsLayer? = null
    internal var sourceCoordinates: LayoutCoordinates? by mutableStateOf(null)

    private var snapshotBitmap: ImageBitmap? by mutableStateOf(null)
    private var snapshotGeneration by mutableIntStateOf(0)
    private var inverseLayerScope: PrismalLayerTransformScope? = null

    /** `true` when a frozen snapshot bitmap is ready to be sampled. */
    val hasStill: Boolean
        get() = snapshotBitmap != null

    /**
     * Captures the current source content into an [ImageBitmap] scaled by [snapshotScale].
     *
     * Safe to call multiple times; concurrent or stale captures are discarded automatically
     * via generation tracking if [release] or a newer [capture] occurs mid-flight.
     */
    suspend fun capture() {
        val layer = sourceLayer ?: return
        val fullSize = layer.size
        if (fullSize.width <= 0 || fullSize.height <= 0) return

        val gen = ++snapshotGeneration
        try {
            val fullBitmap = layer.toImageBitmap()
            if (gen != snapshotGeneration) return

            val targetW = (fullSize.width * snapshotScale).roundToInt().coerceAtLeast(1)
            val targetH = (fullSize.height * snapshotScale).roundToInt().coerceAtLeast(1)

            val scaled = if (targetW == fullBitmap.width && targetH == fullBitmap.height) {
                fullBitmap
            } else {
                downscaleBitmap(fullBitmap, targetW, targetH)
            }

            if (gen != snapshotGeneration) return
            snapshotBitmap = scaled
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // Leave previous snapshot intact if capture fails transiently
        }
    }

    /** Clears the cached snapshot bitmap and invalidates any in-flight [capture]. */
    fun release() {
        snapshotGeneration++
        snapshotBitmap = null
    }

    override fun readSamplingState() {
        sourceCoordinates
        snapshotBitmap
    }

    override fun DrawScope.drawPrismalGlass(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        val bitmap = snapshotBitmap
        val targetCoords = coordinates ?: return
        val srcCoords = sourceCoordinates

        if (floor != Color.Unspecified) {
            drawRect(color = floor)
        }
        if (bitmap == null) return

        // Compensate animated container scale (e.g. spring dialog scale-in) via 1000px probe
        val containerScale = if (srcCoords != null && srcCoords.isAttached && targetCoords.isAttached) {
            try {
                val p0 = srcCoords.localPositionOf(targetCoords, Offset.Zero)
                val p1 = srcCoords.localPositionOf(targetCoords, Offset(1000f, 0f))
                val measured = hypot(p1.x - p0.x, p1.y - p0.y) / 1000f
                if (measured > 0.01f) measured else 1f
            } catch (_: Exception) {
                1f
            }
        } else {
            1f
        }

        val invCaptureScale = (1f / snapshotScale) / containerScale

        withTransform({
            if (layerBlock != null) {
                with(obtainPrismalLayerTransformScope()) { inverseTransform(density, layerBlock) }
            }
            if (srcCoords != null) {
                val offset =
                    try {
                        srcCoords.localPositionOf(targetCoords)
                    } catch (_: Exception) {
                        targetCoords.positionInWindow() - srcCoords.positionInWindow()
                    }
                translate(-offset.x, -offset.y)
            }
            if (invCaptureScale != 1f) {
                scale(scaleX = invCaptureScale, scaleY = invCaptureScale, pivot = Offset.Zero)
            }
        }) {
            drawImage(image = bitmap)
        }
    }

    private fun obtainPrismalLayerTransformScope(): PrismalLayerTransformScope {
        return inverseLayerScope?.apply { reset() }
            ?: PrismalLayerTransformScope().also { inverseLayerScope = it }
    }
}

/**
 * Attaches a [PrismalSnapshotSource] to the background subtree so [PrismalSnapshotSource.capture]
 * can freeze a low-resolution snapshot on demand without ongoing per-frame recording.
 *
 * If [existingLayer] is provided (for example `glassLayer.graphicsLayer`), it reuses that layer
 * directly instead of recording a duplicate pass.
 */
@Composable
fun Modifier.prismalSnapshotBackdropSource(
    source: PrismalSnapshotSource,
    existingLayer: GraphicsLayer? = null
): Modifier {
    val ownedLayer = existingLayer ?: rememberGraphicsLayer()
    source.sourceLayer = ownedLayer

    val baseModifier = this.onGloballyPositioned { coords ->
        source.sourceCoordinates = coords
    }

    return if (existingLayer != null) {
        baseModifier
    } else {
        baseModifier.drawWithContent {
            ownedLayer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(ownedLayer)
        }
    }
}

private fun downscaleBitmap(
    source: ImageBitmap,
    targetWidth: Int,
    targetHeight: Int
): ImageBitmap {
    val dest = ImageBitmap(targetWidth, targetHeight)
    val canvas = Canvas(dest)
    val drawScope = CanvasDrawScope()
    drawScope.draw(
        density = Density(1f),
        layoutDirection = LayoutDirection.Ltr,
        canvas = canvas,
        size = androidx.compose.ui.geometry.Size(
            targetWidth.toFloat(),
            targetHeight.toFloat()
        )
    ) {
        drawImage(
            image = source,
            dstSize = IntSize(targetWidth, targetHeight)
        )
    }
    return dest
}