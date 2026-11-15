package com.liora.android.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.ui.haptics.Haptics
import com.liora.android.ui.theme.isDark
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.shapes.PrismalCapsule
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.materials.HazeMaterials

internal val LiquidNavBarHeight = 62.dp
internal val LiquidNavBarPadding = 12.dp
internal val LiquidNavBarSidePadding = 19.dp
internal val LiquidNavBarCollapsedSize = 42.dp
internal val LiquidNavBarSearchSize = 56.dp
internal val LiquidNavBarSearchGap = 8.dp
internal val LiquidNavBarCollapsedSidePadding = 12.dp
internal val LiquidNavBarCollapsedGap = 5.dp
internal val SimpleNavBarHeight = 72.dp

internal fun navBarSidePadding(collapse: Float): Dp =
    LiquidNavBarSidePadding +
            (LiquidNavBarCollapsedSidePadding - LiquidNavBarSidePadding) * collapse

@Composable
fun SimpleNavBar(
    selected: LioraTab,
    onSelect: (LioraTab) -> Unit,
    onSearchClick: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    searchSelected: Boolean = false,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = modifier
            .fillMaxWidth()
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = HazeMaterials.thin(),
            )
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.70f))
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        LioraTab.entries.forEach { tab ->
            if (tab == LioraTab.Settings) {
                SimpleNavItem(
                    icon = Icons.Default.Search,
                    label = "Buscar",
                    isSelected = searchSelected,
                    onClick = onSearchClick,
                    modifier = Modifier.weight(1f),
                )
            }

            val isSelected = tab == selected
            SimpleNavItem(
                icon = if (isSelected) tab.selectedIcon else tab.icon,
                label = tab.label,
                isSelected = isSelected,
                onClick = { onSelect(tab) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SimpleNavItem(
    icon: ImageVector,
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = color,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            color = color,
        )
    }
}

/** Barra de navegación que usa la gota elástica y la refracción de PrismalAGSL. */
@Composable
fun LiquidGlassNavBar(
    selected: LioraTab,
    onSelect: (LioraTab) -> Unit,
    backdrop: PrismalBackdrop,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    collapseProgress: Float = 0f,
    searchSelected: Boolean = false,
    onExpandBottomArea: () -> Unit = {},
) {
    val context = LocalContext.current
    val collapse = collapseProgress.coerceIn(0f, 1f)
    val tabs = LioraTab.entries
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    // El proveedor debe conservar su identidad entre recomposiciones: el
    // componente observa el índice con snapshotFlow y, si la lambda cambia,
    // el flujo se queda leyendo el estado anterior y la píldora no se mueve.
    val latestSelectedIndex = rememberUpdatedState(selectedIndex)
    val selectedIndexProvider = remember { { latestSelectedIndex.value } }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selected)
    val darkMode = MaterialTheme.colorScheme.isDark
    val selectedColor = if (darkMode) {
        MaterialTheme.colorScheme.onSurface
    } else {
        Color.Black
    }
    val unselectedColor = if (darkMode) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
    } else {
        Color(0xFF777777)
    }
    val searchTint = if (searchSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                horizontal = navBarSidePadding(collapse),
                vertical = LiquidNavBarPadding,
            )
            .height(LiquidNavBarHeight),
    ) {
        val searchSize =
            LiquidNavBarSearchSize +
                    (LiquidNavBarCollapsedSize - LiquidNavBarSearchSize) * collapse
        val pillFullWidth =
            (maxWidth - searchSize - LiquidNavBarSearchGap).coerceAtLeast(1.dp)
        val pillProgress = (collapse / 0.45f).coerceIn(0f, 1f)
        val pillWidth = pillFullWidth + (LiquidNavBarCollapsedSize - pillFullWidth) * pillProgress
        val pillHeight =
            LiquidNavBarHeight + (LiquidNavBarCollapsedSize - LiquidNavBarHeight) * pillProgress

        // Crossfade escalonado entre la barra y el botón de expandir:
        // 1) el botón (debajo) se vuelve opaco en la primera mitad,
        // 2) las tabs (encima) se desvanecen después, con el botón ya sólido,
        // 3) la flecha aparece al final.
        val buttonAlpha = (pillProgress / 0.5f).coerceIn(0f, 1f)
        val tabsAlpha = (1f - (pillProgress - 0.5f) / 0.3f).coerceIn(0f, 1f)
        val arrowAlpha = ((pillProgress - 0.55f) / 0.45f).coerceIn(0f, 1f)
        val buttonActive = pillProgress >= 0.95f

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(pillWidth)
                .height(pillHeight),
        ) {
            // Capa de abajo: el botón de expandir.
            if (buttonAlpha > 0f) {
                PrismalGlassButton(
                    onClick = {
                        if (buttonActive) {
                            Haptics.click(context)
                            onExpandBottomArea()
                        }
                    },
                    backdrop = backdrop,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(buttonAlpha),
                    height = null,
                    shape = { PrismalCapsule() },
                    blurRadius = 8.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 24.dp,
                    chromaticAberration = 0.4f,
                    depthEffect = true,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Icon(
                        painter = painterResource(
                            when (selected) {
                                LioraTab.Home -> R.drawable.home_2_bold
                                LioraTab.Library -> R.drawable.library_bold
                                LioraTab.Settings -> R.drawable.settings_bold
                            },
                        ),
                        contentDescription = "Mostrar navegación",
                        tint = selectedColor,
                        modifier = Modifier
                            .size(22.dp)
                            .alpha(arrowAlpha),
                    )
                }
            }

            // Capa de arriba: la barra con tabs. Se quita de la composición
            // solo cuando ya es invisible, así no hay corte.
            if (tabsAlpha > 0f) {
                PrismalGlassBottomTabs(
                    selectedTabIndex = selectedIndexProvider,
                    onTabSelected = { index ->
                        tabs.getOrNull(index)?.let { tab ->
                            if (tab != latestSelected) latestOnSelect(tab)
                        }
                    },
                    backdrop = backdrop,
                    tabsCount = tabs.size,
                    tintDropletContent = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(tabsAlpha),
                ) {
                    tabs.forEachIndexed { index, tab ->
                        PrismalGlassBottomTab(
                            onClick = {
                                Haptics.click(context)
                                latestOnSelect(tab)
                            },
                        ) {
                            val highlighted =
                                LocalPrismalBottomTabHighlightedIndex.current() == index
                            val color = if (highlighted) selectedColor else unselectedColor
                            val painter = when (tab) {
                                LioraTab.Home -> painterResource(R.drawable.home_2_bold)
                                LioraTab.Library -> painterResource(R.drawable.library_bold)
                                LioraTab.Settings -> painterResource(R.drawable.settings_bold)
                            }
                            Icon(
                                painter = painter,
                                contentDescription = tab.label,
                                tint = color,
                                modifier = Modifier.size(25.dp),
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.5.sp,
                                ),
                                color = color,
                            )
                        }
                    }
                }
            }
        }

        // Botón de búsqueda: va después de declarar searchSize y al final,
        // para dibujarse encima.
        PrismalGlassButton(
            onClick = {
                Haptics.click(context)
                onSearchClick()
            },
            backdrop = backdrop,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(searchSize),
            height = null,
            shape = { PrismalCapsule() },
            blurRadius = 8.dp,
            refractionHeight = 12.dp,
            refractionAmount = 24.dp,
            chromaticAberration = 0.4f,
            depthEffect = true,
            contentPadding = PaddingValues(0.dp),
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Buscar",
                tint = searchTint,
                modifier = Modifier.size(24.dp - (5.dp * collapse)),
            )
        }
    }
}