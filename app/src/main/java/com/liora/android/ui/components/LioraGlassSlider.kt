package com.liora.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.PrismalGlassSlider

/** Slider del estilo Glass basado en el componente óptico oficial de PrismalAGSL. */
@Composable
fun LioraGlassSlider(
    value: () -> Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    visibilityThreshold: Float,
    backdrop: PrismalBackdrop,
    modifier: Modifier = Modifier,
    adaptiveLuminance: Boolean = false,
    luminance: () -> Float = { 0.5f },
    stops: List<Float>? = null,
) {
    PrismalGlassSlider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        visibilityThreshold = visibilityThreshold,
        backdrop = backdrop,
        modifier = modifier,
        adaptiveLuminance = adaptiveLuminance,
        luminance = luminance,
        stops = stops,
    )
}
