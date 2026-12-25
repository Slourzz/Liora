package com.liora.android.ui.components

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.player.LioraMenuPopover
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Rol semántico de cada acción (evita heurísticas por color). */
enum class LioraMenuRole {
    Default,
    Accent,
    Completed,
    Destructive,
}

/** Cabecera contextual mostrada en el Bottom Sheet Material You. */
class LioraMenuHeader(
    val title: String,
    val subtitle: String? = null,
    val artworkUrl: String? = null,
    val trailingBadge: String? = null,
    val artwork: (@Composable () -> Unit)? = null,
)

/** Acción principal mostrada como mosaico tonal en Pixel y fila completa en Glass/Haze. */
class LioraMenuQuickAction(
    val label: String,
    val popoverLabel: String = label,
    val icon: ImageVector? = null,
    val leadingIcon: (@Composable (tint: Color) -> Unit)? = null,
    val role: LioraMenuRole = LioraMenuRole.Default,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** Acción secundaria dentro de un grupo segmentado. */
class LioraMenuItem(
    val label: String,
    val description: String? = null,
    val icon: ImageVector? = null,
    val leadingIcon: (@Composable (tint: Color) -> Unit)? = null,
    val trailing: (@Composable (tint: Color) -> Unit)? = null,
    val role: LioraMenuRole = LioraMenuRole.Default,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * Host unificado de menús para Inicio, Álbum y Playlist:
 * 1. themesEnabled == true  -> Bottom Sheet Material You / M3 Expressive (edge-to-edge,
 *    cabecera con portada, mosaicos rápidos, grupos segmentados con morph de esquinas al pulsar).
 * 2. themesEnabled == false && liquidGlass == true  -> Popover Prismal flotante en overlay raíz.
 * 3. themesEnabled == false && liquidGlass == false -> Popover Haze translúcido en overlay raíz.
 */
@Composable
fun LioraMenuHost(
    expanded: Boolean,
    anchorBoundsInWindow: Rect?,
    onDismiss: () -> Unit,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    liquidGlass: Boolean,
    header: LioraMenuHeader? = null,
    quickActions: List<LioraMenuQuickAction> = emptyList(),
    groups: List<List<LioraMenuItem>> = emptyList(),
    themesEnabled: Boolean? = null,
    panelWidth: Dp = 264.dp,
    alignStart: Boolean = false,
) {
    val context = LocalContext.current
    val usePixelSheet = themesEnabled ?: LioraPrefs(context).themesEnabled
    val nonEmptyGroups = remember(groups) { groups.filter { it.isNotEmpty() } }

    if (usePixelSheet) {
        PixelExpressiveMenuSheet(
            expanded = expanded,
            onDismiss = onDismiss,
            header = header,
            quickActions = quickActions,
            groups = nonEmptyGroups,
        )
        return
    }

    var mounted by remember { mutableStateOf(expanded) }
    if (expanded && !mounted) {
        SideEffect { mounted = true }
    }
    LaunchedEffect(expanded) {
        if (!expanded && mounted) {
            delay(240L)
            mounted = false
        }
    }
    if (!mounted) return

    LioraOverlayPortal {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBoundsInWindow?.takeIf { !it.isEmpty },
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = panelWidth,
            alignStart = alignStart,
        ) {
            val reserveIconSlot = remember(nonEmptyGroups) {
                nonEmptyGroups.any { group -> group.any { it.icon != null || it.leadingIcon != null } }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                var drawnAny = false
                fun startsGroup(): Boolean = drawnAny.also { drawnAny = true }

                if (quickActions.isNotEmpty()) {
                    if (startsGroup()) GlassMenuSeparator()
                    if (quickActions.size <= 4) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(66.dp)
                                .padding(horizontal = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            quickActions.forEach { action ->
                                GlassQuickActionTile(
                                    action = action,
                                    compactLabel = quickActions.size >= 4,
                                )
                            }
                        }
                    } else {
                        quickActions.forEach { action ->
                            GlassMenuRow(
                                label = action.popoverLabel,
                                description = null,
                                icon = action.icon,
                                leadingIcon = action.leadingIcon,
                                trailing = null,
                                role = action.role,
                                enabled = action.enabled,
                                reserveIconSlot = reserveIconSlot || quickActions.any { it.icon != null || it.leadingIcon != null },
                                onClick = action.onClick,
                            )
                        }
                    }
                }
                nonEmptyGroups.forEach { group ->
                    if (startsGroup()) GlassMenuSeparator()
                    group.forEach { item ->
                        GlassMenuRow(
                            label = item.label,
                            description = item.description,
                            icon = item.icon,
                            leadingIcon = item.leadingIcon,
                            trailing = item.trailing,
                            role = item.role,
                            enabled = item.enabled,
                            reserveIconSlot = reserveIconSlot,
                            onClick = item.onClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelExpressiveMenuSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    header: LioraMenuHeader?,
    quickActions: List<LioraMenuQuickAction>,
    groups: List<List<LioraMenuItem>>,
) {
    val transitionState = remember { MutableTransitionState(false) }
    var mounted by remember { mutableStateOf(expanded) }
    if (expanded && !mounted) {
        SideEffect { mounted = true }
    }

    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelMenuSheetDrag",
    )

    LaunchedEffect(expanded, mounted) {
        if (expanded && mounted) {
            dragOffsetPx = 0f
            transitionState.targetState = true
        } else if (!expanded && mounted) {
            transitionState.targetState = false
            delay(230L)
            mounted = false
        }
    }

    if (!mounted) return

    BackHandler(enabled = expanded, onBack = onDismiss)
    val scheme = MaterialTheme.colorScheme

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            dialogWindow?.let { win ->
                WindowCompat.setDecorFitsSystemWindows(win, false)
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                win.setDimAmount(0f)
                @Suppress("DEPRECATION")
                win.statusBarColor = android.graphics.Color.TRANSPARENT
                @Suppress("DEPRECATION")
                win.navigationBarColor = android.graphics.Color.TRANSPARENT
            }
        }

        AnimatedVisibility(
            visibleState = transitionState,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Scrim oscuro que bloquea gestos subyacentes
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.50f))
                        .pointerInput(expanded) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = expanded,
                            onClick = onDismiss,
                        ),
                )

                // Hoja edge-to-edge alineada con LocalSongRow / ProviderTrackOptionsSheet / PlaylistScreenMenus
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .animateEnterExit(
                            enter = slideInVertically(
                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                initialOffsetY = { it },
                            ),
                            exit = slideOutVertically(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                                targetOffsetY = { it },
                            ),
                        )
                        .offset { IntOffset(0, animatedDragOffset.roundToInt().coerceAtLeast(0)) }
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(scheme.surfaceContainerLow)
                        .pointerInput(Unit) {},
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = 18.dp),
                    ) {
                        // Zona de arrastre: handle + cabecera contextual
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(expanded) {
                                    detectVerticalDragGestures(
                                        onVerticalDrag = { change, amount ->
                                            dragOffsetPx = (dragOffsetPx + amount).coerceAtLeast(0f)
                                            change.consume()
                                        },
                                        onDragEnd = {
                                            if (dragOffsetPx >= dragThresholdPx) {
                                                onDismiss()
                                            } else {
                                                dragOffsetPx = 0f
                                            }
                                        },
                                        onDragCancel = { dragOffsetPx = 0f },
                                    )
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp, bottom = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(scheme.onSurfaceVariant.copy(alpha = 0.38f)),
                                )
                            }

                            if (header != null) {
                                PixelMenuHeaderBlock(header = header)
                                Spacer(Modifier.height(14.dp))
                            }
                        }

                        // Cuerpo desplazable en pantallas compactas o landscape
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            if (quickActions.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    quickActions.forEach { action ->
                                        PixelQuickActionTile(
                                            action = action,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                                if (groups.isNotEmpty()) {
                                    Spacer(Modifier.height(10.dp))
                                }
                            }

                            groups.forEachIndexed { groupIndex, group ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    group.forEachIndexed { index, item ->
                                        PixelGroupedActionRow(
                                            item = item,
                                            index = index,
                                            total = group.size,
                                        )
                                    }
                                }
                                if (groupIndex < groups.lastIndex) {
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelMenuHeaderBlock(header: LioraMenuHeader) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (header.artwork != null) {
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .widthIn(min = 48.dp, max = 80.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        width = 0.5.dp,
                        color = scheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                header.artwork.invoke()
            }
            Spacer(Modifier.width(14.dp))
        } else if (header.artworkUrl != null) {
            SmartArtwork(
                source = header.artworkUrl,
                iconSize = 26.dp,
                maxSizePx = 144,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        width = 0.5.dp,
                        color = scheme.outlineVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                    ),
            )
            Spacer(Modifier.width(14.dp))
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = header.title,
                color = scheme.onSurface,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!header.subtitle.isNullOrBlank()) {
                Text(
                    text = header.subtitle,
                    color = scheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (!header.trailingBadge.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(scheme.secondaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = header.trailingBadge,
                    color = scheme.onSecondaryContainer,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PixelQuickActionTile(
    action: LioraMenuQuickAction,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed && action.enabled) 12.dp else 20.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 850f),
        label = "quickTileCorner",
    )
    val shape = RoundedCornerShape(corner)
    val alpha = if (action.enabled) 1f else 0.52f

    val containerColor = when (action.role) {
        LioraMenuRole.Accent -> scheme.primaryContainer
        LioraMenuRole.Completed -> scheme.secondaryContainer
        LioraMenuRole.Destructive -> scheme.errorContainer
        LioraMenuRole.Default -> scheme.surfaceContainerHigh
    }
    val labelColor = when (action.role) {
        LioraMenuRole.Accent -> scheme.onPrimaryContainer
        LioraMenuRole.Completed -> scheme.onSecondaryContainer
        LioraMenuRole.Destructive -> scheme.onErrorContainer
        LioraMenuRole.Default -> scheme.onSurface
    }
    val iconColor = when (action.role) {
        LioraMenuRole.Accent -> scheme.onPrimaryContainer
        LioraMenuRole.Completed -> scheme.onSecondaryContainer
        LioraMenuRole.Destructive -> scheme.onErrorContainer
        LioraMenuRole.Default -> scheme.onSurfaceVariant
    }

    Column(
        modifier = modifier
            .heightIn(min = 74.dp)
            .clip(shape)
            .background(containerColor)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = action.enabled,
                onClick = action.onClick,
            )
            .padding(horizontal = 8.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val resolvedIconTint = iconColor.copy(alpha = iconColor.alpha * alpha)
        if (action.leadingIcon != null) {
            action.leadingIcon.invoke(resolvedIconTint)
        } else if (action.icon != null) {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = resolvedIconTint,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = action.label,
            color = labelColor.copy(alpha = labelColor.alpha * alpha),
            fontSize = 12.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PixelGroupedActionRow(
    item: LioraMenuItem,
    index: Int,
    total: Int,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val outerTarget = if (pressed && item.enabled) 14.dp else 24.dp
    val innerTarget = if (pressed && item.enabled) 14.dp else 6.dp
    val topRadius by animateDpAsState(
        targetValue = if (index == 0) outerTarget else innerTarget,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 850f),
        label = "groupRowTop",
    )
    val bottomRadius by animateDpAsState(
        targetValue = if (index == total - 1) outerTarget else innerTarget,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 850f),
        label = "groupRowBottom",
    )
    val shape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val alpha = if (item.enabled) 1f else 0.45f

    val containerColor = when (item.role) {
        LioraMenuRole.Destructive -> scheme.errorContainer
        LioraMenuRole.Accent -> scheme.primaryContainer
        LioraMenuRole.Completed -> scheme.secondaryContainer
        LioraMenuRole.Default -> scheme.surfaceContainerHigh
    }
    val labelColor = when (item.role) {
        LioraMenuRole.Destructive -> scheme.onErrorContainer
        LioraMenuRole.Accent -> scheme.onPrimaryContainer
        LioraMenuRole.Completed -> scheme.onSecondaryContainer
        LioraMenuRole.Default -> scheme.onSurface
    }
    val iconColor = when (item.role) {
        LioraMenuRole.Destructive -> scheme.onErrorContainer
        LioraMenuRole.Accent -> scheme.onPrimaryContainer
        LioraMenuRole.Completed -> scheme.onSecondaryContainer
        LioraMenuRole.Default -> scheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(containerColor)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                enabled = item.enabled,
                onClick = item.onClick,
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val resolvedIconTint = iconColor.copy(alpha = iconColor.alpha * alpha)
        val resolvedLabelColor = labelColor.copy(alpha = labelColor.alpha * alpha)
        if (item.leadingIcon != null || item.icon != null) {
            Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                if (item.leadingIcon != null) {
                    item.leadingIcon.invoke(resolvedIconTint)
                } else if (item.icon != null) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = resolvedIconTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = item.label,
                color = resolvedLabelColor,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.description.isNullOrBlank()) {
                Text(
                    text = item.description,
                    color = resolvedLabelColor.copy(alpha = resolvedLabelColor.alpha * 0.72f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.trailing != null) {
            Spacer(Modifier.width(10.dp))
            item.trailing.invoke(resolvedIconTint)
        }
    }
}

private object PlayerGlassMenuPalette {
    val Label = Color.White.copy(alpha = 0.96f)
    val SecondaryLabel = Color.White.copy(alpha = 0.64f)
    val Separator = Color.White.copy(alpha = 0.12f)
    val Pressed = Color.White.copy(alpha = 0.12f)
    val Completed = Color.White.copy(alpha = 0.56f)
    val Destructive = Color(0xFFE56B6F)
}

@Composable
private fun RowScope.GlassQuickActionTile(
    action: LioraMenuQuickAction,
    compactLabel: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val foreground = when {
        !action.enabled -> when (action.role) {
            LioraMenuRole.Destructive -> PlayerGlassMenuPalette.Destructive.copy(alpha = 0.45f)
            else -> PlayerGlassMenuPalette.SecondaryLabel
        }
        action.role == LioraMenuRole.Destructive -> PlayerGlassMenuPalette.Destructive
        action.role == LioraMenuRole.Completed -> PlayerGlassMenuPalette.Completed
        else -> PlayerGlassMenuPalette.Label
    }

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed && action.enabled) PlayerGlassMenuPalette.Pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = action.enabled,
                onClick = action.onClick,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (action.leadingIcon != null || action.icon != null) {
            Box(modifier = Modifier.size(22.dp), contentAlignment = Alignment.Center) {
                if (action.leadingIcon != null) {
                    action.leadingIcon.invoke(foreground)
                } else if (action.icon != null) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = action.label,
                        tint = foreground,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Text(
            text = action.label,
            color = foreground,
            fontSize = if (compactLabel) 11.sp else 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GlassMenuRow(
    label: String,
    description: String?,
    icon: ImageVector?,
    leadingIcon: (@Composable (tint: Color) -> Unit)?,
    trailing: (@Composable (tint: Color) -> Unit)?,
    role: LioraMenuRole,
    enabled: Boolean,
    reserveIconSlot: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = when (role) {
        LioraMenuRole.Destructive -> PlayerGlassMenuPalette.Destructive
        LioraMenuRole.Completed -> PlayerGlassMenuPalette.Completed
        LioraMenuRole.Accent, LioraMenuRole.Default -> PlayerGlassMenuPalette.Label
    }
    val tint = foreground.copy(alpha = foreground.alpha * alpha)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed && enabled) PlayerGlassMenuPalette.Pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reserveIconSlot) {
            Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                if (leadingIcon != null) {
                    leadingIcon.invoke(tint)
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                color = tint,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                letterSpacing = (-0.3).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = PlayerGlassMenuPalette.SecondaryLabel.copy(
                        alpha = PlayerGlassMenuPalette.SecondaryLabel.alpha * alpha,
                    ),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing.invoke(tint)
        }
    }
}

@Composable
private fun GlassMenuSeparator() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(17.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(PlayerGlassMenuPalette.Separator),
        )
    }
}
