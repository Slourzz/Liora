package com.liora.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.PrismalGlassToggle

/** Interruptor del estilo Glass usando la implementación oficial de PrismalAGSL. */
@Composable
fun GlassSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    backdrop: PrismalBackdrop,
    modifier: Modifier = Modifier,
) {
    PrismalGlassToggle(
        selected = { checked },
        onSelect = onCheckedChange,
        backdrop = backdrop,
        modifier = modifier,
    )
}
