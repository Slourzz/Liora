package com.liora.android.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.toSize

/**
 * Shared artwork geometry for the MiniPlayer and the full player sheet.
 * Coordinates are retained rather than copied as offsets: the cover can read
 * the live transformed position while the mini bar is being lifted.
 */
@Stable
class PlayerDock internal constructor(
    private val sheetProgress: () -> Float,
) {
    private var miniArtworkState by mutableStateOf<DockArtwork?>(null)
    private var heroArtworkState by mutableStateOf<DockArtwork?>(null)
    private var fullBleedArtworkState by mutableStateOf<DockArtwork?>(null)
    private var headerArtworkState by mutableStateOf<DockArtwork?>(null)

    internal val miniArtwork: DockArtwork?
        get() = miniArtworkState?.takeIf { it.isAttached }

    internal val heroArtwork: DockArtwork?
        get() = heroArtworkState?.takeIf { it.isAttached }

    /** Full-bleed banner destination used by the appearance preference. */
    internal val fullBleedArtwork: DockArtwork?
        get() = fullBleedArtworkState?.takeIf { it.isAttached }

    internal val headerArtwork: DockArtwork?
        get() = headerArtworkState?.takeIf { it.isAttached }

    /** 0 = mini player; 1 = sheet fully open. */
    internal val openFraction: Float
        get() = sheetProgress().coerceIn(0f, 1f)

    /** The initial cover flight can start without a positional jump. */
    internal val hasMiniAndHero: Boolean
        get() = miniArtwork != null && heroArtwork != null

    internal val hasMiniAndFullBleedArtwork: Boolean
        get() = miniArtwork != null && fullBleedArtwork != null

    internal val hasMiniAndHeader: Boolean
        get() = miniArtwork != null && headerArtwork != null

    internal fun reportMiniArtwork(coordinates: LayoutCoordinates) {
        miniArtworkState = updateArtwork(miniArtworkState, coordinates)
    }

    internal fun reportHeroArtwork(coordinates: LayoutCoordinates) {
        heroArtworkState = updateArtwork(heroArtworkState, coordinates)
    }

    internal fun reportFullBleedArtwork(coordinates: LayoutCoordinates) {
        fullBleedArtworkState = updateArtwork(fullBleedArtworkState, coordinates)
    }

    internal fun reportHeaderArtwork(coordinates: LayoutCoordinates) {
        headerArtworkState = updateArtwork(headerArtworkState, coordinates)
    }

    private fun updateArtwork(
        current: DockArtwork?,
        coordinates: LayoutCoordinates,
    ): DockArtwork? {
        if (!coordinates.isAttached || coordinates.size.width <= 0 || coordinates.size.height <= 0) {
            return current?.takeIf { it.isAttached }
        }
        // LayoutCoordinates can be the same node while its size/position changes
        // (paused-cover resize, full-bleed reveal, window resize). Publish a fresh
        // state value so derived cover geometry is recalculated for the new bounds.
        return DockArtwork(coordinates)
    }
}

internal class DockArtwork(
    val coordinates: LayoutCoordinates,
) {
    val isAttached: Boolean
        get() = coordinates.isAttached

    val position: Offset
        get() = if (isAttached) coordinates.localToRoot(Offset.Zero) else Offset.Zero

    val size: Size
        get() = if (isAttached) coordinates.size.toSize() else Size.Zero
}
