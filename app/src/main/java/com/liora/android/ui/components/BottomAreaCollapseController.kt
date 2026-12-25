package com.liora.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Controla el colapso del área inferior (mini reproductor + navegación) al
 * estilo de BitChord: en vez de seguir al dedo y re-morphar el cristal en cada
 * fotograma de scroll (carísimo: recompone y redibuja todas las superficies
 * Prismal), acumula el desplazamiento y, al pasar un umbral, cambia **una vez**
 * de estado. El morph lo resuelve una animación corta, no el scroll.
 *
 * Al bajar se comprime; al subir se expande. Cambiar de dirección reinicia la
 * acumulación, así un rebote no alterna el estado a medias.
 *
 * @param collapseDistancePx desplazamiento acumulado necesario para cambiar de
 *   estado (BitChord usa ~50 dp).
 */
@Stable
class BottomAreaCollapseController(
    private val collapseDistancePx: Float,
) {
    /** Solo se colapsa cuando hay algo sonando. */
    var hasMiniPlayer by mutableStateOf(false)
        private set

    /** Progreso objetivo: 0 = expandido, 1 = comprimido. La animación lo suaviza. */
    var target by mutableFloatStateOf(0f)
        private set

    /**
     * Se conserva por compatibilidad con el consumidor, pero el área ya no se
     * arrastra con el dedo: siempre se asienta con muelle desde 0 hasta 1.
     */
    val directManipulation: Boolean = false

    private var accumulated = 0f

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (!hasMiniPlayer) return Offset.Zero
            val delta = available.y
            if (abs(delta) < .5f) return Offset.Zero

            // Cambiar de dirección reinicia la cuenta: el umbral se mide en un
            // solo sentido, como en BitChord.
            if ((accumulated > 0f && delta < 0f) || (accumulated < 0f && delta > 0f)) {
                accumulated = 0f
            }
            accumulated += delta

            // Bajar por la lista (Y negativa) comprime; subir expande.
            if (accumulated <= -collapseDistancePx && target < 1f) {
                target = 1f
                accumulated = 0f
            } else if (accumulated >= collapseDistancePx && target > 0f) {
                target = 0f
                accumulated = 0f
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity = Velocity.Zero
    }

    fun updateHasMiniPlayer(value: Boolean) {
        hasMiniPlayer = value
        if (!value) {
            accumulated = 0f
            target = 0f
        }
    }

    /** Expande el área inferior (al tocar el círculo compacto). */
    fun expand() {
        accumulated = 0f
        target = 0f
    }
}

@Composable
fun rememberBottomAreaCollapseController(
    collapseDistance: Dp = 56.dp,
): BottomAreaCollapseController {
    val density = LocalDensity.current
    val distancePx = with(density) { collapseDistance.toPx() }
    return remember(distancePx) { BottomAreaCollapseController(distancePx) }
}
