package com.liora.android.ui.player

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.components.backdrop.highlight.Highlight
import com.liora.android.ui.components.drawLioraGlassMaterial
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import com.liora.android.ui.components.LioraIcons

const val SHARE_CARD_CHAR_BUDGET = 150

data class LyricsShareLine(
    val index: Int,
    val text: String,
    val isGap: Boolean = false
)

data class LyricsShareRequest(
    val lines: List<LyricsShareLine>,
    val trackTitle: String,
    val artistName: String,
    val albumArt: Bitmap?,
    val accentColor: Int
)

@Stable
class LyricsPickerState(
    private val allLines: List<LyricsShareLine>
) {
    var isActive by mutableStateOf(false)
        private set

    var selectedIndices by mutableStateOf(setOf<Int>())
        private set

    var limitReachedTrigger by mutableIntStateOf(0)
        private set

    val selectedCount: Int get() = selectedIndices.size

    fun startWith(index: Int) {
        val target = allLines.getOrNull(index) ?: return
        if (target.text.isBlank()) return
        isActive = true
        selectedIndices = setOf(index)
    }

    fun toggle(index: Int) {
        val target = allLines.getOrNull(index) ?: return
        if (target.text.isBlank()) return

        if (index in selectedIndices) {
            val next = selectedIndices - index
            if (next.isEmpty()) cancel() else selectedIndices = next
        } else {
            val candidate = selectedIndices + index
            if (fitsOnCard(candidate)) {
                selectedIndices = candidate
            } else {
                limitReachedTrigger++
            }
        }
    }

    fun cancel() {
        isActive = false
        selectedIndices = emptySet()
    }

    fun fitsOnCard(indices: Set<Int> = selectedIndices): Boolean {
        val built = buildDisplayLines(indices)
        val totalChars = built.sumOf { if (it.isGap) 5 else it.text.length }
        return totalChars <= SHARE_CARD_CHAR_BUDGET
    }

    fun buildDisplayLines(indices: Set<Int> = selectedIndices): List<LyricsShareLine> {
        val sorted = indices.sorted().mapNotNull { allLines.getOrNull(it) }
        if (sorted.isEmpty()) return emptyList()

        val result = mutableListOf<LyricsShareLine>()
        for (i in sorted.indices) {
            val current = sorted[i]
            if (i > 0) {
                val prev = sorted[i - 1]
                val hasSkippedContent = ((prev.index + 1) until current.index)
                    .any { idx -> allLines.getOrNull(idx)?.text?.isNotBlank() == true }
                if (hasSkippedContent) {
                    result += LyricsShareLine(index = -1, text = "(...)", isGap = true)
                }
            }
            result += current
        }
        return result
    }

    fun buildRequest(
        trackTitle: String,
        artistName: String,
        albumArt: Bitmap?,
        accentColor: Int
    ): LyricsShareRequest? {
        val lines = buildDisplayLines()
        if (lines.isEmpty()) return null
        return LyricsShareRequest(
            lines = lines,
            trackTitle = trackTitle,
            artistName = artistName,
            albumArt = albumArt,
            accentColor = accentColor
        )
    }
}

@Composable
fun rememberLyricsPicker(lines: List<LyricsShareLine>): LyricsPickerState {
    return remember(lines) { LyricsPickerState(lines) }
}

inline fun <T> List<T>.toShareableLines(
    crossinline textSelector: (T) -> String
): List<LyricsShareLine> {
    return mapIndexed { index, item ->
        LyricsShareLine(index = index, text = textSelector(item).trim())
    }
}

/**
 * Barra flotante inferior con los dos botones lado a lado: [✕ Cancelar] y [Compartir].
 * Soporta los 3 temas de Liora:
 * - Material You (`themesEnabled == true`)
 * - Liquid Glass (`liquidGlass == true && backdrop != null`)
 * - Haze (`hazeState != null`)
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun LyricsPickBar(
    picker: LyricsPickerState,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
    backdrop: PrismalBackdrop? = null,
    hazeState: HazeState? = null,
    liquidGlass: Boolean = false,
    themesEnabled: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val shareInteraction = remember { MutableInteractionSource() }
    val isSharePressed by shareInteraction.collectIsPressedAsState()
    val shareScale by animateFloatAsState(
        targetValue = if (isSharePressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "share_btn_scale"
    )

    val useMaterialYou = themesEnabled
    val useGlass = !useMaterialYou && liquidGlass && backdrop != null
    val useHaze = !useMaterialYou && !useGlass && hazeState != null

    val barShape = RoundedCornerShape(24.dp)
    val btnShape = RoundedCornerShape(16.dp)

    val barSurfaceModifier = when {
        useMaterialYou -> Modifier.background(scheme.surfaceContainerHigh)
        useGlass -> Modifier.drawLioraGlassMaterial(
            backdrop = backdrop!!,
            shape = barShape,
            surfaceColor = Color(0xFF161618).copy(alpha = 0.28f),
            chromaticAberration = true,
            depthEffect = true,
            highlight = { Highlight.Default.copy(alpha = 0.90f) },
            shadow = null,
        )
        useHaze -> Modifier
            .hazeBlur(
                input = HazeInput.Sources(hazeState!!),
                style = HazeBlurStyle {
                    blurEnabled(true)
                    blurRadius(36.dp)
                    noiseFactor(0f)
                    backgroundColor(Color.Black.copy(alpha = 0.26f))
                    colorEffects(emptyList())
                },
                performanceMode = HazePerformanceMode.Performance,
                expandLayerBounds = false,
            )
            .background(Color.White.copy(alpha = 0.17f))
        else -> Modifier.background(Color(0xD91E1E24))
    }

    val barBorderColor = when {
        useMaterialYou -> scheme.outlineVariant.copy(alpha = 0.45f)
        useGlass -> Color.White.copy(alpha = 0.16f)
        useHaze -> Color.White.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.12f)
    }

    val cancelContainerColor = if (useMaterialYou) {
        scheme.secondaryContainer
    } else {
        Color.White.copy(alpha = 0.12f)
    }
    val cancelContentColor = if (useMaterialYou) {
        scheme.onSecondaryContainer
    } else {
        Color.White
    }

    val shareContainerColor = if (useMaterialYou) {
        scheme.primary
    } else {
        Color.White
    }
    val shareContentColor = if (useMaterialYou) {
        scheme.onPrimary
    } else {
        Color(0xFF121216)
    }

    AnimatedVisibility(
        visible = picker.isActive,
        enter = slideInVertically { it + 40 } + fadeIn(),
        exit = slideOutVertically { it + 40 } + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .shadow(
                    elevation = 20.dp,
                    shape = barShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(barShape)
                .then(barSurfaceModifier)
                .border(
                    width = if (useGlass || useHaze) 0.5.dp else 1.dp,
                    color = barBorderColor,
                    shape = barShape
                )
                .graphicsLayer {
                    if (useGlass || useHaze) {
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                }
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Botón izquierdo: ✕ Cancelar
            Button(
                onClick = { picker.cancel() },
                shape = btnShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cancelContainerColor,
                    contentColor = cancelContentColor
                ),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = LioraIcons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Cancelar",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Botón derecho: Compartir
            Button(
                onClick = onShareClick,
                enabled = picker.selectedCount > 0,
                interactionSource = shareInteraction,
                shape = btnShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = shareContainerColor,
                    contentColor = shareContentColor,
                    disabledContainerColor = shareContainerColor.copy(alpha = 0.32f),
                    disabledContentColor = shareContentColor.copy(alpha = 0.50f)
                ),
                contentPadding = PaddingValues(vertical = 13.dp),
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        scaleX = shareScale
                        scaleY = shareScale
                    }
            ) {
                Icon(
                    imageVector = LioraIcons.Rounded.IosShare,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Compartir",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}