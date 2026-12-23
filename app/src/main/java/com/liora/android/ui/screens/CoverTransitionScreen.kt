package com.liora.android.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.prefs.CoverTransitionStyle
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.components.lioraGlass
import com.liora.android.ui.components.lioraGlassTint
import com.liora.android.ui.viewmodel.MusicViewModel
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import com.liora.android.ui.components.LioraIcons

private val SettingsCardShape = RoundedCornerShape(12.dp)

private fun pixelCardShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> RoundedCornerShape(24.dp)
    isFirst -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    isLast -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

private fun transitionLabel(style: CoverTransitionStyle): String = when (style) {
    CoverTransitionStyle.Simple -> "Simple"
    CoverTransitionStyle.Crossfade -> "Disolver"
    CoverTransitionStyle.Slide -> "Página"
}

private fun transitionDescription(style: CoverTransitionStyle): String = when (style) {
    CoverTransitionStyle.Simple -> "Cambio instantáneo sin animación"
    CoverTransitionStyle.Crossfade -> "Se disuelve suavemente en la siguiente"
    CoverTransitionStyle.Slide -> "Se desliza lateralmente hacia la siguiente"
}

private fun transitionIcon(style: CoverTransitionStyle): ImageVector = when (style) {
    CoverTransitionStyle.Simple -> LioraIcons.Rounded.Image
    CoverTransitionStyle.Crossfade -> LioraIcons.Rounded.Gradient
    CoverTransitionStyle.Slide -> LioraIcons.Rounded.ViewCarousel
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun CoverTransitionScreen(
    viewModel: MusicViewModel,
    selectedStyle: CoverTransitionStyle,
    onSelectStyle: (CoverTransitionStyle) -> Unit,
    themesEnabled: Boolean = false,
    liquidGlass: Boolean = false,
    backdrop: PrismalGlassLayer? = null,
    hazeState: HazeState? = null,
    bottomPadding: Dp = 0.dp,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val isPixel = themesEnabled
    val isLightTheme = isPixel && scheme.background.luminance() > 0.5f

    val fallbackBackdrop = rememberPrismalGlassLayer(
        captureScale = 0.10f,
        onDraw = { drawRect(Color.Black) },
    )
    val activeBackdrop = backdrop ?: fallbackBackdrop

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isPixel) scheme.surfaceContainerLow else scheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!isPixel && backdrop != null && hazeState != null) {
                        Modifier.glassSource(
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            hazeState = hazeState,
                        )
                    } else {
                        Modifier
                    },
                )
                .verticalScroll(rememberScrollState())
                .padding(
                    top = if (isPixel) 76.dp else 82.dp,
                    bottom = bottomPadding + 16.dp,
                ),
        ) {
            AnimatedSilhouettePreview(
                style = selectedStyle,
                isPixel = isPixel,
                isLightTheme = isLightTheme,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )

            Spacer(modifier = Modifier.height(14.dp))

            TransitionStyleSection(
                isPixel = isPixel,
                selected = selectedStyle,
                onSelect = { style ->
                    if (style != selectedStyle) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectStyle(style)
                    }
                },
            )
        }

        if (!isPixel && hazeState != null) {
            TopFadeBlur(
                hazeState = hazeState,
                pageColor = scheme.background,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }

        if (isPixel) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerLow.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceContainerHigh)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Volver",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Animación de portada",
                    color = scheme.onSurface,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .lioraGlass(
                            liquidGlass = liquidGlass,
                            backdrop = activeBackdrop,
                            hazeState = hazeState,
                            surfaceColor = lioraGlassTint(alpha = 0.40f),
                            shape = CircleShape,
                            refractionHeight = 14.dp,
                            refractionAmount = 14.dp,
                        )
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBack()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Volver",
                        tint = scheme.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Animación de portada",
                    color = scheme.onBackground,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun TransitionStyleSection(
    isPixel: Boolean,
    selected: CoverTransitionStyle,
    onSelect: (CoverTransitionStyle) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val styles = CoverTransitionStyle.entries

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isPixel) 16.dp else 14.dp,
                vertical = if (isPixel) 8.dp else 6.dp,
            ),
    ) {
        Text(
            text = "Estilo de transición",
            style = if (isPixel) {
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = scheme.primary,
            modifier = Modifier.padding(start = if (isPixel) 16.dp else 12.dp, bottom = 8.dp),
        )

        if (isPixel) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                styles.forEachIndexed { index, style ->
                    val isSelected = style == selected
                    TransitionOptionRow(
                        style = style,
                        selected = isSelected,
                        isPixel = true,
                        isFirst = index == 0,
                        isLast = index == styles.lastIndex,
                        onClick = { onSelect(style) },
                    )
                }
            }
        } else {
            Surface(
                shape = SettingsCardShape,
                color = scheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    styles.forEachIndexed { index, style ->
                        val isSelected = style == selected
                        TransitionOptionRow(
                            style = style,
                            selected = isSelected,
                            isPixel = false,
                            isFirst = index == 0,
                            isLast = index == styles.lastIndex,
                            onClick = { onSelect(style) },
                        )
                        if (index != styles.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                color = scheme.outlineVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransitionOptionRow(
    style: CoverTransitionStyle,
    selected: Boolean,
    isPixel: Boolean,
    isFirst: Boolean,
    isLast: Boolean,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = if (isPixel) pixelCardShape(isFirst, isLast) else SettingsCardShape

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (isPixel) {
                    Modifier.background(
                        if (selected) scheme.secondaryContainer else scheme.surfaceContainerHigh,
                    )
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = if (isPixel) 68.dp else 64.dp)
            .padding(horizontal = 16.dp, vertical = if (isPixel) 14.dp else 12.dp),
    ) {
        Box(
            modifier = Modifier.width(if (isPixel) 40.dp else 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (isPixel) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) scheme.primaryContainer else scheme.secondaryContainer,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = transitionIcon(style),
                        contentDescription = null,
                        tint = if (selected) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                Icon(
                    imageVector = transitionIcon(style),
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = transitionLabel(style),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isPixel) FontWeight.Medium else FontWeight.Normal,
                ),
                color = if (isPixel && selected) scheme.onSecondaryContainer else scheme.onSurface,
            )
            Text(
                text = transitionDescription(style),
                style = if (isPixel) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = if (isPixel && selected) {
                    scheme.onSecondaryContainer.copy(alpha = 0.8f)
                } else {
                    scheme.onSurfaceVariant
                },
            )
        }

        RadioButton(
            selected = selected,
            onClick = onClick,
        )
    }
}

@Composable
private fun AnimatedSilhouettePreview(
    style: CoverTransitionStyle,
    isPixel: Boolean,
    isLightTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var slot by remember { mutableIntStateOf(0) }

    LaunchedEffect(style) {
        slot = 0
        val stepDelay = if (style == CoverTransitionStyle.Crossfade) 2450L else 2000L
        while (true) {
            delay(stepDelay)
            slot = 1
            delay(stepDelay)
            slot = 0
        }
    }

    val cardShape = RoundedCornerShape(28.dp)
    val cardContainerColor = if (isPixel && isLightTheme) {
        scheme.surfaceContainerLowest
    } else {
        scheme.surfaceContainerHigh
    }

    Box(
        modifier = modifier.height(280.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = cardShape,
            color = cardContainerColor,
            modifier = Modifier.size(width = 240.dp, height = 272.dp),
        ) {
            AnimatedContent(
                targetState = slot,
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val spec = when (style) {
                        CoverTransitionStyle.Simple -> {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        }
                        CoverTransitionStyle.Crossfade -> {
                            fadeIn(
                                animationSpec = tween(
                                    durationMillis = 1050,
                                    easing = FastOutSlowInEasing,
                                ),
                            ) togetherWith fadeOut(
                                animationSpec = tween(
                                    durationMillis = 1050,
                                    easing = FastOutSlowInEasing,
                                ),
                            )
                        }
                        CoverTransitionStyle.Slide -> {
                            slideInHorizontally(
                                animationSpec = spring(
                                    dampingRatio = 0.96f,
                                    stiffness = 240f,
                                ),
                                initialOffsetX = { w -> (w * 1.05f).roundToInt() },
                            ) togetherWith slideOutHorizontally(
                                animationSpec = spring(
                                    dampingRatio = 1.0f,
                                    stiffness = 320f,
                                ),
                                targetOffsetX = { w -> (-w * 1.05f).roundToInt() },
                            )
                        }
                    }
                    spec using SizeTransform(clip = true)
                },
                label = "silhouetteInnerContent",
            ) { activeSlot ->
                SilhouetteInnerArtwork(
                    variant = activeSlot,
                    isPixel = isPixel,
                    isLightTheme = isLightTheme,
                )
            }
        }
    }
}

@Composable
private fun SilhouetteInnerArtwork(
    variant: Int,
    isPixel: Boolean,
    isLightTheme: Boolean,
) {
    val scheme = MaterialTheme.colorScheme

    val innerWash = when {
        variant == 0 -> Color.Transparent
        isPixel && isLightTheme -> scheme.secondaryContainer.copy(alpha = 0.72f)
        isPixel -> scheme.secondaryContainer.copy(alpha = 0.42f)
        else -> scheme.surfaceContainerHighest.copy(alpha = 0.75f)
    }

    val shapeTintPrimary = when {
        isPixel && variant == 0 -> scheme.primary.copy(alpha = 0.15f)
        isPixel -> scheme.tertiary.copy(alpha = 0.20f)
        variant == 0 -> scheme.primary.copy(alpha = 0.16f)
        else -> scheme.primary.copy(alpha = 0.11f)
    }

    val shapeTintSecondary = when {
        isPixel && variant == 0 -> scheme.onSurface.copy(alpha = 0.06f)
        isPixel -> scheme.primary.copy(alpha = 0.12f)
        else -> scheme.onSurface.copy(alpha = 0.06f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(innerWash),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            if (variant == 0) {
                drawCircle(
                    color = shapeTintPrimary,
                    radius = w * 0.22f,
                    center = Offset(w * 0.34f, h * 0.34f),
                )
                val wavePath = Path().apply {
                    moveTo(0f, h * 0.72f)
                    cubicTo(
                        w * 0.32f,
                        h * 0.56f,
                        w * 0.66f,
                        h * 0.84f,
                        w,
                        h * 0.66f,
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path = wavePath, color = shapeTintSecondary)
            } else {
                drawCircle(
                    color = shapeTintPrimary,
                    radius = w * 0.26f,
                    center = Offset(w * 0.68f, h * 0.38f),
                )
                drawRoundRect(
                    color = shapeTintSecondary,
                    topLeft = Offset(w * 0.18f, h * 0.62f),
                    size = Size(w * 0.64f, h * 0.16f),
                    cornerRadius = CornerRadius(h * 0.08f, h * 0.08f),
                )
            }
        }
    }
}