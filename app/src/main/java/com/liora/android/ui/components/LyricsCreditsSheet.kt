package com.liora.android.ui.components

import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.liora.android.data.lyrics.LyricsSourceAvailability
import com.liora.android.data.lyrics.LyricsSourceProbe
import com.liora.android.data.model.LyricsAttribution
import com.liora.android.data.model.LyricsContributor
import com.liora.android.ui.player.LioraMenuPopover
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt

// ------------------------------------------------------------------ Modelos de fuentes

enum class LyricsSyncTier(val label: String) {
    WordByWord("Sincronización sílaba / palabra"),
    LineByLine("Sincronización por línea"),
    PlainText("Texto plano"),
}

data class LyricsSourceOption(
    val id: String,
    val name: String,
    val description: String,
    val tier: LyricsSyncTier,
)

val DefaultLyricsSources: List<LyricsSourceOption> = listOf(
    // Solo proveedores con repositorio real en la app; el id es el mismo que
    // entiende `LyricsRepository.findLyrics(forcedProviderId = …)`.
    LyricsSourceOption("spicy", "Spicy Lyrics", "Letras de la comunidad de Spicy Lyrics", LyricsSyncTier.WordByWord),
    LyricsSourceOption("apple_music", "Apple Music", "Timing palabra a palabra de Apple Music", LyricsSyncTier.WordByWord),
    LyricsSourceOption("qq_music", "QQ Music", "Timing karaoke de QQ Music", LyricsSyncTier.WordByWord),
    LyricsSourceOption("kugou", "KuGou", "LRC por líneas enteras", LyricsSyncTier.LineByLine),
    LyricsSourceOption("lrclib", "LRCLIB", "LRC por líneas siempre disponible", LyricsSyncTier.LineByLine),
    LyricsSourceOption("megalobiz", "Megalobiz", "LRC con tiempos por línea", LyricsSyncTier.LineByLine),
    LyricsSourceOption("genius", "Genius", "Texto plano sin tiempos", LyricsSyncTier.PlainText),
)

@Immutable
private data class LyricsGlassPalette(
    val label: Color = Color.White.copy(alpha = 0.96f),
    val secondaryLabel: Color = Color.White.copy(alpha = 0.64f),
    val separator: Color = Color.White.copy(alpha = 0.12f),
    val pressed: Color = Color.White.copy(alpha = 0.12f),
    val badgeFill: Color = Color.White.copy(alpha = 0.12f),
)

// ------------------------------------------------------------------ 1. Menú de opciones (2 acciones)

/**
 * Menú contextual de letras:
 * - `themesEnabled == true`: Bottom Sheet estilo Pixel / Material 3 Expressive.
 * - `themesEnabled == false && liquidGlass == true`: Popover con refracción Prismal en tiempo real.
 * - `themesEnabled == false && liquidGlass == false`: Popover con blur Haze en tiempo real.
 */
@Composable
fun LyricsOptionsMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    anchorBounds: Rect?,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    currentSourceName: String? = null,
    onViewCredits: () -> Unit,
    onChangeSource: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current

    if (themesEnabled) {
        val scheme = MaterialTheme.colorScheme
        val actions = listOf(
            PixelLyricsSheetActionData(
                icon = LioraIcons.Rounded.Info,
                label = "Ver créditos",
                subtitle = "Origen, compositores y colaboradores",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismissRequest()
                    onViewCredits()
                },
            ),
            PixelLyricsSheetActionData(
                icon = LioraIcons.Rounded.SwapHoriz,
                label = "Cambiar fuente",
                subtitle = currentSourceName?.takeIf { it.isNotBlank() } ?: "Automático",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDismissRequest()
                    onChangeSource()
                },
            ),
        )

        PixelLyricsModalSheetFrame(
            expanded = expanded,
            onDismiss = onDismissRequest,
            title = "Opciones de letra",
            subtitle = currentSourceName?.takeIf { it.isNotBlank() } ?: "Fuente automática",
            headerLeading = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                PixelLyricsActionGroup(items = actions)
            }
        }
    } else {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismissRequest,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = 248.dp,
        ) {
            val palette = remember { LyricsGlassPalette() }

            Column(modifier = Modifier.fillMaxWidth()) {
                LyricsGlassRow(
                    icon = LioraIcons.Rounded.Info,
                    label = "Ver créditos",
                    palette = palette,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissRequest()
                        onViewCredits()
                    },
                )

                LyricsGlassSeparator(palette)

                LyricsGlassRow(
                    icon = LioraIcons.Rounded.SwapHoriz,
                    label = "Cambiar fuente",
                    description = currentSourceName?.takeIf { it.isNotBlank() },
                    palette = palette,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismissRequest()
                        onChangeSource()
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ 2. Créditos (Popover en vivo en Glass/Haze, Sheet en Pixel)

/**
 * Créditos de la letra:
 * - `themesEnabled == false`: Popover flotante (`LioraMenuPopover`) que refracta/desenfoca en tiempo real.
 * - `themesEnabled == true`: Bottom Sheet estilo Pixel / Material 3 Expressive.
 */
@Composable
fun LyricsCreditsSheet(
    attribution: LyricsAttribution,
    backdrop: PrismalBackdrop,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchorBounds: Rect? = null,
    hazeState: HazeState? = null,
    liquidGlass: Boolean = true,
    themesEnabled: Boolean = false,
) {
    val uriHandler = LocalUriHandler.current
    val origin = attribution.originName?.takeIf { it.isNotBlank() }
    val songwriters = attribution.songwriters.takeIf { it.isNotEmpty() }?.joinToString(", ")
    val uploader = attribution.uploader
    val maker = attribution.maker

    if (themesEnabled) {
        val scheme = MaterialTheme.colorScheme
        val items = buildList {
            if (origin != null) {
                add(
                    PixelLyricsSheetActionData(
                        icon = LioraIcons.Rounded.MusicNote,
                        label = origin,
                        subtitle = "Letra de",
                        onClick = {},
                        enabled = false,
                    ),
                )
            }
            if (songwriters != null) {
                add(
                    PixelLyricsSheetActionData(
                        icon = LioraIcons.Rounded.EditNote,
                        label = songwriters,
                        subtitle = "Escrita por",
                        onClick = {},
                        enabled = false,
                        maxLines = Int.MAX_VALUE,
                    ),
                )
            }
            if (uploader != null) {
                val hasUrl = !uploader.url.isNullOrBlank()
                add(
                    PixelLyricsSheetActionData(
                        icon = LioraIcons.Rounded.Person,
                        label = uploader.username,
                        subtitle = "Subida por",
                        trailingIcon = if (hasUrl) LioraIcons.Rounded.NorthEast else null,
                        enabled = hasUrl,
                        onClick = { uploader.url?.let(uriHandler::openUri) },
                    ),
                )
            }
            if (maker != null) {
                val hasUrl = !maker.url.isNullOrBlank()
                add(
                    PixelLyricsSheetActionData(
                        icon = LioraIcons.Rounded.Person,
                        label = maker.username,
                        subtitle = "Creada por",
                        trailingIcon = if (hasUrl) LioraIcons.Rounded.NorthEast else null,
                        enabled = hasUrl,
                        onClick = { maker.url?.let(uriHandler::openUri) },
                    ),
                )
            }
        }

        PixelLyricsModalSheetFrame(
            expanded = true,
            onDismiss = onDismiss,
            title = "Créditos",
            subtitle = origin ?: "Información de la letra",
            headerLeading = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.Info,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                PixelLyricsActionGroup(items = items)
            }
        }
    } else {
        val effectiveHazeState = hazeState ?: rememberHazeState()

        LioraMenuPopover(
            expanded = true,
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = effectiveHazeState,
            liquidGlass = liquidGlass,
            panelWidth = 286.dp,
        ) {
            val palette = remember { LyricsGlassPalette() }

            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // Encabezado compacto con píldora del catálogo de origen
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 14.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Créditos",
                        color = palette.label,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                    )

                    if (origin != null) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.badgeFill)
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = palette.label.copy(alpha = 0.85f),
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = origin,
                                color = palette.label.copy(alpha = 0.92f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                var hasPrevious = false

                if (songwriters != null) {
                    LyricsGlassSeparator(palette)
                    LyricsGlassRow(
                        icon = LioraIcons.Rounded.EditNote,
                        label = songwriters,
                        description = "Escrita por",
                        palette = palette,
                        enabled = false,
                        labelMaxLines = Int.MAX_VALUE,
                        onClick = {},
                    )
                    hasPrevious = true
                }

                if (uploader != null) {
                    if (hasPrevious) LyricsGlassSeparator(palette)
                    GlassContributorPopoverRow(
                        label = "Subida por",
                        contributor = uploader,
                        palette = palette,
                        onClick = { it.url?.let(uriHandler::openUri) },
                    )
                    hasPrevious = true
                }

                if (maker != null) {
                    if (hasPrevious) LyricsGlassSeparator(palette)
                    GlassContributorPopoverRow(
                        label = "Creada por",
                        contributor = maker,
                        palette = palette,
                        onClick = { it.url?.let(uriHandler::openUri) },
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 3. Selector de fuente (Popover en vivo en Glass/Haze, Sheet en Pixel)

/**
 * Selector de fuente de letras (11 proveedores + Automático):
 * - `themesEnabled == false`: Popover flotante (`LioraMenuPopover`) que refracta/desenfoca en tiempo real.
 * - `themesEnabled == true`: Bottom Sheet estilo Pixel / Material 3 Expressive.
 */
@Composable
fun LyricsSourceSheet(
    visible: Boolean,
    sources: List<LyricsSourceOption> = DefaultLyricsSources,
    selectedSourceId: String?,
    onSelectSource: (String?) -> Unit,
    backdrop: PrismalBackdrop,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchorBounds: Rect? = null,
    hazeState: HazeState? = null,
    liquidGlass: Boolean = true,
    themesEnabled: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    sourceProbes: Map<String, LyricsSourceProbe> = emptyMap(),
) {
    if (!visible) return
    val haptics = LocalHapticFeedback.current

    val wordSources = remember(sources) { sources.filter { it.tier == LyricsSyncTier.WordByWord } }
    val lineSources = remember(sources) { sources.filter { it.tier == LyricsSyncTier.LineByLine } }
    val plainSources = remember(sources) { sources.filter { it.tier == LyricsSyncTier.PlainText } }

    if (themesEnabled) {
        val scheme = MaterialTheme.colorScheme

        PixelLyricsModalSheetFrame(
            expanded = true,
            onDismiss = onDismiss,
            title = "Fuente de letras",
            subtitle = "Elige el proveedor de sincronización",
            headerLeading = {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = scheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PixelSourceOptionGroup(
                    header = null,
                    options = listOf(
                        PixelSourceOptionData(
                            icon = LioraIcons.Rounded.AutoAwesome,
                            label = "Automático",
                            subtitle = "Prefiere word by word; luego completa con el resto",
                            selected = selectedSourceId == null,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSource(null)
                                onDismiss()
                            },
                        ),
                    ),
                )

                PixelSourceOptionGroup(
                    header = LyricsSyncTier.WordByWord.label,
                    options = wordSources.map { option ->
                        pixelSourceOption(
                            option = option,
                            probe = sourceProbes[option.id],
                            selected = selectedSourceId == option.id,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSource(option.id)
                                onDismiss()
                            },
                        )
                    },
                )

                PixelSourceOptionGroup(
                    header = LyricsSyncTier.LineByLine.label,
                    options = lineSources.map { option ->
                        pixelSourceOption(
                            option = option,
                            probe = sourceProbes[option.id],
                            selected = selectedSourceId == option.id,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSource(option.id)
                                onDismiss()
                            },
                        )
                    },
                )

                PixelSourceOptionGroup(
                    header = LyricsSyncTier.PlainText.label,
                    options = plainSources.map { option ->
                        pixelSourceOption(
                            option = option,
                            probe = sourceProbes[option.id],
                            selected = selectedSourceId == option.id,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectSource(option.id)
                                onDismiss()
                            },
                        )
                    },
                )
            }
        }
    } else {
        val effectiveHazeState = hazeState ?: rememberHazeState()

        LioraMenuPopover(
            expanded = visible,
            anchorBoundsInWindow = anchorBounds,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = effectiveHazeState,
            liquidGlass = liquidGlass,
            panelWidth = 286.dp,
        ) {
            val palette = remember { LyricsGlassPalette() }

            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "Fuente de letras",
                    color = palette.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )

                LyricsGlassSeparator(palette)

                LyricsGlassRow(
                    icon = LioraIcons.Rounded.AutoAwesome,
                    label = "Automático",
                    description = "Busca en cascada según precisión",
                    trailingContent = if (selectedSourceId == null) {
                        {
                            Icon(
                                imageVector = LioraIcons.Rounded.Check,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    palette = palette,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSource(null)
                        onDismiss()
                    },
                )

                GlassSourceSection(
                    title = LyricsSyncTier.WordByWord.label,
                    options = wordSources,
                    selectedSourceId = selectedSourceId,
                    accentColor = accentColor,
                    palette = palette,
                    onSelect = { id ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSource(id)
                        onDismiss()
                    },
                )

                GlassSourceSection(
                    title = LyricsSyncTier.LineByLine.label,
                    options = lineSources,
                    selectedSourceId = selectedSourceId,
                    accentColor = accentColor,
                    palette = palette,
                    onSelect = { id ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSource(id)
                        onDismiss()
                    },
                )

                GlassSourceSection(
                    title = LyricsSyncTier.PlainText.label,
                    options = plainSources,
                    selectedSourceId = selectedSourceId,
                    accentColor = accentColor,
                    palette = palette,
                    onSelect = { id ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSource(id)
                        onDismiss()
                    },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Componentes iOS (Popover Glass / Haze)

@Composable
private fun LyricsGlassSeparator(palette: LyricsGlassPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(15.dp)
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(palette.separator),
        )
    }
}

@Composable
private fun LyricsGlassRow(
    label: String,
    palette: LyricsGlassPalette,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    description: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    labelMaxLines: Int = 2,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val foreground = labelColor ?: palette.label

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed && enabled) palette.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .heightIn(min = 44.dp)
            .padding(start = 12.dp, end = 14.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint ?: foreground,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                color = foreground,
                fontSize = 15.sp,
                lineHeight = 19.sp,
                letterSpacing = (-0.25).sp,
                maxLines = labelMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = palette.secondaryLabel,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailingContent != null) {
            Spacer(Modifier.width(10.dp))
            trailingContent()
        }
    }
}

@Composable
private fun GlassContributorPopoverRow(
    label: String,
    contributor: LyricsContributor,
    palette: LyricsGlassPalette,
    onClick: (LyricsContributor) -> Unit,
) {
    val hasLink = !contributor.url.isNullOrBlank()
    LyricsGlassRow(
        icon = LioraIcons.Rounded.Person,
        label = contributor.username,
        description = label,
        trailingContent = if (hasLink) {
            {
                Icon(
                    imageVector = LioraIcons.Rounded.NorthEast,
                    contentDescription = null,
                    tint = palette.secondaryLabel,
                    modifier = Modifier.size(16.dp),
                )
            }
        } else {
            null
        },
        palette = palette,
        enabled = hasLink,
        onClick = { onClick(contributor) },
    )
}

@Composable
private fun GlassSourceSection(
    title: String,
    options: List<LyricsSourceOption>,
    selectedSourceId: String?,
    accentColor: Color,
    palette: LyricsGlassPalette,
    onSelect: (String) -> Unit,
) {
    if (options.isEmpty()) return
    LyricsGlassSeparator(palette)
    Text(
        text = title,
        color = palette.secondaryLabel,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
    options.forEach { option ->
        LyricsGlassRow(
            label = option.name,
            description = option.description,
            trailingContent = if (selectedSourceId == option.id) {
                {
                    Icon(
                        imageVector = LioraIcons.Rounded.Check,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else {
                null
            },
            palette = palette,
            onClick = { onSelect(option.id) },
        )
    }
}

// ------------------------------------------------------------------ Bottom Sheets Pixel / M3 Expressive

private fun pixelSourceOption(
    option: LyricsSourceOption,
    probe: LyricsSourceProbe?,
    selected: Boolean,
    onClick: () -> Unit,
): PixelSourceOptionData {
    val availability = probe?.availability ?: LyricsSourceAvailability.Checking
    val available = availability == LyricsSourceAvailability.Available
    val status = when (availability) {
        LyricsSourceAvailability.Checking -> "Comprobando…"
        LyricsSourceAvailability.Available -> if (probe?.hasWordTiming == true) {
            "Con letra · palabra por palabra"
        } else {
            "Con letra"
        }
        LyricsSourceAvailability.NoLyrics -> "Sin letra"
        LyricsSourceAvailability.Unreachable -> "Sin conexión"
    }
    val warning = availability == LyricsSourceAvailability.NoLyrics ||
        availability == LyricsSourceAvailability.Unreachable
    return PixelSourceOptionData(
        label = option.name,
        subtitle = option.description,
        status = status,
        selected = selected,
        enabled = available,
        statusIsWarning = warning,
        showBlockedIcon = warning,
        onClick = onClick,
    )
}

private data class PixelSourceOptionData(
    val icon: ImageVector? = null,
    val label: String,
    val subtitle: String? = null,
    val status: String? = null,
    val selected: Boolean,
    val enabled: Boolean = true,
    val statusIsWarning: Boolean = false,
    val showBlockedIcon: Boolean = false,
    val onClick: () -> Unit,
)

private data class PixelLyricsSheetActionData(
    val icon: ImageVector,
    val label: String,
    val subtitle: String? = null,
    val trailingIcon: ImageVector? = null,
    val enabled: Boolean = true,
    val maxLines: Int = 2,
    val onClick: () -> Unit,
)

@Composable
private fun PixelSourceOptionGroup(
    header: String?,
    options: List<PixelSourceOptionData>,
) {
    if (options.isEmpty()) return
    val scheme = MaterialTheme.colorScheme

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (!header.isNullOrBlank()) {
            Text(
                text = header,
                color = scheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, bottom = 4.dp),
            )
        }
        options.forEachIndexed { index, option ->
            val shape = pixelLyricsGroupedCardShape(index = index, total = options.size)
            val container = when {
                option.selected -> scheme.secondaryContainer
                !option.enabled -> scheme.surfaceContainerHigh.copy(alpha = 0.58f)
                else -> scheme.surfaceContainerHigh
            }
            val baseContent = if (option.selected) {
                scheme.onSecondaryContainer
            } else {
                scheme.onSurface
            }
            val content = if (option.enabled) baseContent else baseContent.copy(alpha = 0.45f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(container)
                    .clickable(enabled = option.enabled, onClick = option.onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (option.icon != null) {
                    Icon(
                        imageVector = option.icon,
                        contentDescription = null,
                        tint = if (option.selected) {
                            scheme.onSecondaryContainer
                        } else {
                            scheme.onSurfaceVariant.copy(alpha = if (option.enabled) 1f else 0.45f)
                        },
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = option.label,
                        color = content,
                        fontSize = 15.sp,
                        fontWeight = if (option.selected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!option.subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = option.subtitle,
                            color = if (option.selected) {
                                scheme.onSecondaryContainer.copy(alpha = if (option.enabled) 0.78f else 0.45f)
                            } else {
                                scheme.onSurfaceVariant.copy(alpha = if (option.enabled) 1f else 0.55f)
                            },
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!option.status.isNullOrBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = option.status,
                            color = when {
                                !option.enabled && option.statusIsWarning ->
                                    scheme.error.copy(alpha = 0.82f)
                                option.selected ->
                                    scheme.onSecondaryContainer.copy(alpha = 0.9f)
                                else -> scheme.onSurfaceVariant
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (option.selected) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        imageVector = LioraIcons.Rounded.Check,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.size(20.dp),
                    )
                } else if (option.showBlockedIcon) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        imageVector = LioraIcons.Rounded.ErrorOutline,
                        contentDescription = "Fuente sin letra disponible",
                        tint = scheme.error.copy(alpha = 0.72f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PixelLyricsActionGroup(items: List<PixelLyricsSheetActionData>) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, item ->
            val shape = pixelLyricsGroupedCardShape(index = index, total = items.size)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(enabled = item.enabled, onClick = item.onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (!item.subtitle.isNullOrBlank()) {
                        Text(
                            text = item.subtitle,
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(1.dp))
                    }
                    Text(
                        text = item.label,
                        color = scheme.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = item.maxLines,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.trailingIcon != null) {
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        imageVector = item.trailingIcon,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PixelLyricsModalSheetFrame(
    expanded: Boolean,
    onDismiss: () -> Unit,
    title: String,
    subtitle: String,
    headerLeading: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = expanded

    if (!transitionState.currentState && !transitionState.targetState) return

    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelLyricsMenuDrag",
    )

    LaunchedEffect(expanded) {
        if (expanded) dragOffsetPx = 0f
    }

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
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.52f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
                )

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
                        .offset { IntOffset(0, animatedDragOffset.roundToInt()) }
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(scheme.surfaceContainerLow)
                        .pointerInput(Unit) {},
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(bottom = 14.dp),
                    ) {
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

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                headerLeading()
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        color = scheme.onSurface,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = subtitle,
                                        color = scheme.onSurfaceVariant,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        content()
                    }
                }
            }
        }
    }
}

private fun pixelLyricsGroupedCardShape(index: Int, total: Int): RoundedCornerShape = when {
    total == 1 -> RoundedCornerShape(20.dp)
    index == 0 -> RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = 6.dp,
        bottomEnd = 6.dp,
    )
    index == total - 1 -> RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 6.dp,
        bottomStart = 20.dp,
        bottomEnd = 20.dp,
    )
    else -> RoundedCornerShape(6.dp)
}