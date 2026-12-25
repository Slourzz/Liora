package com.liora.android.ui.navigation

import com.liora.android.data.prefs.LioraPrefs
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.components.LIORA_GLASS_BLUR_RADIUS
import com.liora.android.ui.components.LIORA_GLASS_CHROMATIC_ABERRATION
import com.liora.android.ui.components.LIORA_GLASS_REFRACTION_AMOUNT
import com.liora.android.ui.components.LIORA_GLASS_REFRACTION_HEIGHT
import com.liora.android.ui.components.LIORA_GLASS_SHADOW_RADIUS
import com.liora.android.ui.components.lioraGlassTint
import com.liora.android.ui.components.lioraHazeThinStyle
import com.liora.android.ui.components.prismalButtonPress
import com.liora.android.ui.components.prismalButtonScale
import com.liora.android.ui.components.rememberPrismalButtonPhysics
import com.liora.android.ui.haptics.Haptics
import com.liora.android.ui.icons.LioraNavIcons
import com.liora.android.ui.icons.LioraNavTabIcon
import com.liora.android.ui.theme.isDark
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalGlassButton
import com.styropyr0.prismal.depth.PrismalDepthShadow
import com.styropyr0.prismal.shapes.PrismalCapsule
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

internal val LiquidNavBarHeight = 62.dp
internal val LiquidNavBarPadding = 12.dp
internal val LiquidNavBarSidePadding = 19.dp
internal val LiquidNavBarCollapsedSize = 42.dp
internal val LiquidNavBarSearchSize = 56.dp
internal val LiquidNavBarSearchGap = 8.dp
internal val LiquidNavBarCollapsedSidePadding = 12.dp
internal val LiquidNavBarCollapsedGap = 5.dp

internal fun navBarSidePadding(collapse: Float): Dp =
    LiquidNavBarSidePadding +
            (LiquidNavBarCollapsedSidePadding - LiquidNavBarSidePadding) * collapse

/** Las cuatro entradas de la barra unificada: tres pestañas y la búsqueda. */
private val NavItems = listOf("Inicio", "Biblioteca", "Buscar", "Ajustes")

/**
 * Barra de navegación original del estilo Glass: una píldora con las tres
 * pestañas a la izquierda y un círculo de búsqueda separado a la derecha.
 * Al colapsar, la píldora se encoge en un botón redondo que la vuelve a
 * desplegar.
 */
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
    val latestSelectedIndex = rememberUpdatedState(selectedIndex)
    val selectedIndexProvider = remember { { latestSelectedIndex.value } }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selected)
    val darkMode = MaterialTheme.colorScheme.isDark
    val glassSurface = lioraGlassTint()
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

    val pillPhysics = rememberPrismalButtonPhysics()
    val searchPhysics = rememberPrismalButtonPhysics()
    val scope = rememberCoroutineScope()
    val selectorSpec = remember {
        spring<Float>(
            dampingRatio = 0.72f,
            stiffness = 520f,
            visibilityThreshold = 0.001f,
        )
    }
    val indicator = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        indicator.animateTo(selectedIndex.toFloat(), selectorSpec)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                horizontal = navBarSidePadding(collapse),
                vertical = LiquidNavBarPadding,
            )
            .height(LiquidNavBarHeight)
            .pointerInput(Unit) {
                val tabWidthPx = (size.width / tabs.size).toFloat()
                if (tabWidthPx <= 0f) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        scope.launch { indicator.stop() }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            indicator.snapTo(
                                (indicator.value + dragAmount / tabWidthPx)
                                    .coerceIn(0f, tabs.lastIndex.toFloat()),
                            )
                        }
                    },
                    onDragEnd = {
                        val target = indicator.value
                            .roundToInt()
                            .coerceIn(0, tabs.lastIndex)
                        scope.launch { indicator.animateTo(target.toFloat(), selectorSpec) }
                        tabs.getOrNull(target)?.let(latestOnSelect)
                    },
                    onDragCancel = {
                        val target = indicator.value
                            .roundToInt()
                            .coerceIn(0, tabs.lastIndex)
                        scope.launch { indicator.animateTo(target.toFloat(), selectorSpec) }
                    },
                )
            },
    ) {
        val searchSize = LiquidNavBarSearchSize -
                (LiquidNavBarSearchSize - LiquidNavBarCollapsedSize) * collapse
        val pillFullWidth = (maxWidth - searchSize - LiquidNavBarSearchGap)
            .coerceAtLeast(1.dp)
        val pillProgress = (collapse / 0.45f).coerceIn(0f, 1f)
        val pillWidth = pillFullWidth -
                (pillFullWidth - LiquidNavBarCollapsedSize) * pillProgress
        val pillHeight = LiquidNavBarHeight -
                (LiquidNavBarHeight - LiquidNavBarCollapsedSize) * pillProgress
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
                        .prismalButtonScale(physics = pillPhysics, pressLift = 2.dp)
                        .fillMaxSize()
                        .alpha(buttonAlpha)
                        .prismalButtonPress(pillPhysics),
                    isInteractive = false,
                    adaptiveLuminance = false,
                    blurRadius = LIORA_GLASS_BLUR_RADIUS,
                    height = null,
                    tintAlpha = 0f,
                    surfaceColor = glassSurface,
                    shape = { PrismalCapsule() },
                    refractionHeight = LIORA_GLASS_REFRACTION_HEIGHT,
                    refractionAmount = LIORA_GLASS_REFRACTION_AMOUNT,
                    chromaticAberration = LIORA_GLASS_CHROMATIC_ABERRATION,
                    depthEffect = true,
                    useVibrancy = false,
                    depthShadow = { PrismalDepthShadow(radius = LIORA_GLASS_SHADOW_RADIUS) },
                    pressLift = 0.dp,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    LioraSoftTabIcon(
                        tab = selected,
                        selected = true,
                        tint = selectedColor,
                        modifier = Modifier
                            .graphicsLayer {
                                val boost = 1f + 1.1f * (1f - arrowAlpha)
                                scaleX = boost
                                scaleY = boost
                            }
                            .alpha(arrowAlpha),
                    )
                }
            }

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
                    modifier = Modifier
                        .fillMaxSize()
                        .alpha(tabsAlpha),
                    adaptiveLuminance = false,
                    tintDropletContent = false,
                    containerColor = glassSurface,
                    isDarkTheme = darkMode,
                    depthEffect = true,
                    chromaticAberration = LIORA_GLASS_CHROMATIC_ABERRATION,
                    depthShadow = { PrismalDepthShadow(radius = LIORA_GLASS_SHADOW_RADIUS) },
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
                            LioraSoftTabIcon(
                                tab = tab,
                                selected = highlighted,
                                tint = color,
                                size = 28.dp,
                            )
                        }
                    }
                }
            }
        }

        PrismalGlassButton(
            onClick = {
                Haptics.click(context)
                onSearchClick()
            },
            backdrop = backdrop,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .prismalButtonScale(physics = searchPhysics, pressLift = 1.5.dp)
                .size(searchSize)
                .clip(CircleShape)
                .prismalButtonPress(searchPhysics),
            isInteractive = false,
            adaptiveLuminance = false,
            blurRadius = LIORA_GLASS_BLUR_RADIUS,
            height = null,
            tintAlpha = 0f,
            surfaceColor = glassSurface,
            shape = { CircleShape },
            refractionHeight = LIORA_GLASS_REFRACTION_HEIGHT,
            refractionAmount = LIORA_GLASS_REFRACTION_AMOUNT,
            chromaticAberration = LIORA_GLASS_CHROMATIC_ABERRATION,
            depthEffect = true,
            useVibrancy = false,
            depthShadow = { PrismalDepthShadow(radius = LIORA_GLASS_SHADOW_RADIUS) },
            pressLift = 0.dp,
            contentPadding = PaddingValues(0.dp),
        ) {
            LioraNavTabIcon(
                imageVector = LioraNavIcons.Search.get(searchSelected),
                contentDescription = "Buscar",
                tint = searchTint,
                selected = searchSelected,
                size = 28.dp,
            )
        }
    }
}

/**
 * Barra unificada para Material You y Dinámico: la misma forma y los mismos
 * iconos que la de Glass, pero con Haze semitransparente.
 *
 * El selector se desliza con un muelle (la misma física que la gota de Glass)
 * y queda siempre dentro de la cápsula: no sobresale al pulsar ni al cambiar
 * de pestaña.
 */
@Composable
fun HazeGlassNavBar(
    selected: LioraTab,
    onSelect: (LioraTab) -> Unit,
    onSearchClick: () -> Unit,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    searchSelected: Boolean = false,
) {
    val context = LocalContext.current
    val tabs = LioraTab.entries
    val density = LocalDensity.current
    val darkMode = MaterialTheme.colorScheme.isDark
    val glassSurface = lioraGlassTint()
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
    val selectedIndex = selectedNavIndex(selected, searchSelected)
    val scope = rememberCoroutineScope()
    val selectorSpec = remember {
        spring<Float>(
            dampingRatio = 0.72f,
            stiffness = 520f,
            visibilityThreshold = 0.001f,
        )
    }
    val indicator = remember { Animatable(selectedIndex.toFloat()) }
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnSearchClick by rememberUpdatedState(onSearchClick)

    LaunchedEffect(selectedIndex) {
        indicator.animateTo(selectedIndex.toFloat(), selectorSpec)
    }

    fun selectNavIndex(index: Int) {
        when (index) {
            2 -> latestOnSearchClick()
            else -> tabs.getOrNull(navIndexToTab(index))?.let(latestOnSelect)
        }
    }

    val capsule = RoundedCornerShape(percent = 50)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(
                horizontal = LiquidNavBarSidePadding,
                vertical = LiquidNavBarPadding,
            )
            .height(LiquidNavBarHeight),
    ) {
        val tabWidth = maxWidth / NavItems.size
        val tabWidthPx = with(density) { tabWidth.toPx() }
        val inset = 4.dp
        val insetPx = with(density) { inset.toPx() }
        val indicatorWidth = (tabWidth - inset * 2).coerceAtLeast(1.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(capsule)
                .then(if (LioraPrefs(LocalContext.current).themesEnabled) Modifier.background(MaterialTheme.colorScheme.surfaceContainer) else Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = lioraHazeThinStyle(), performanceMode = HazePerformanceMode.Performance))
                .background(glassSurface)
                .pointerInput(tabWidthPx) {
                    if (tabWidthPx <= 0f) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            scope.launch { indicator.stop() }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            scope.launch {
                                indicator.snapTo(
                                    (indicator.value + dragAmount / tabWidthPx)
                                        .coerceIn(0f, NavItems.lastIndex.toFloat()),
                                )
                            }
                        },
                        onDragEnd = {
                            val target = indicator.value
                                .roundToInt()
                                .coerceIn(0, NavItems.lastIndex)
                            scope.launch { indicator.animateTo(target.toFloat(), selectorSpec) }
                            selectNavIndex(target)
                        },
                        onDragCancel = {
                            val target = indicator.value
                                .roundToInt()
                                .coerceIn(0, NavItems.lastIndex)
                            scope.launch { indicator.animateTo(target.toFloat(), selectorSpec) }
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset {
                        IntOffset(
                            x = (indicator.value * tabWidthPx + insetPx).roundToInt(),
                            y = 0,
                        )
                    }
                    .width(indicatorWidth)
                    .height(LiquidNavBarHeight - inset * 2)
                    .clip(capsule)
                    .background(
                        if (darkMode) {
                            Color.White.copy(alpha = 0.10f)
                        } else {
                            Color.Black.copy(alpha = 0.08f)
                        },
                    ),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                NavItems.forEachIndexed { index, label ->
                    val isItemSelected = index == selectedIndex
                    val color = if (isItemSelected) selectedColor else unselectedColor
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(capsule)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                Haptics.click(context)
                                if (index == 2) {
                                    onSearchClick()
                                } else {
                                    tabs.getOrNull(navIndexToTab(index))?.let(onSelect)
                                }
                            },
                    ) {
                        if (index == 2) {
                            LioraNavTabIcon(
                                imageVector = LioraNavIcons.Search.get(isItemSelected),
                                contentDescription = label,
                                tint = color,
                                selected = isItemSelected,
                                size = 28.dp,
                            )
                        } else {
                            val tab = tabs[navIndexToTab(index)]
                            LioraSoftTabIcon(
                                tab = tab,
                                selected = isItemSelected,
                                tint = color,
                                size = 28.dp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LioraSoftTabIcon(
    tab: LioraTab,
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
) {
    val icon = when (tab) {
        LioraTab.Home -> LioraNavIcons.Home.get(selected)
        LioraTab.Library -> LioraNavIcons.Library.get(selected)
        LioraTab.Settings -> LioraNavIcons.Settings.get(selected)
    }
    LioraNavTabIcon(
        imageVector = icon,
        contentDescription = tab.label,
        tint = tint,
        selected = selected,
        size = size,
        modifier = modifier,
    )
}

/** Posición en la barra unificada de la pestaña o la búsqueda activa. */
private fun selectedNavIndex(selected: LioraTab, searchSelected: Boolean): Int =
    if (searchSelected) 2 else navIndexToBar(LioraTab.entries.indexOf(selected))

private fun navIndexToBar(tabIndex: Int): Int =
    if (tabIndex <= 1) tabIndex else tabIndex + 1

private fun navIndexToTab(barIndex: Int): Int =
    if (barIndex <= 1) barIndex else barIndex - 1