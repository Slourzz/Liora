package com.liora.android.ui.player

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.ui.components.GlassSwitch
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import com.liora.android.ui.components.LioraIcons

private val AppleSheetShape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
private val AppleSheetBg = Color(0xFF161618)
private val AppleElevatedBg = Color(0xFF232326)
private val AppleThumbBg = Color(0xFF3A3A3E)
private val AppleGreen = Color(0xFF30D158)

@Composable
fun LyricsShareSheet(
    request: LyricsShareRequest,
    backgroundStyle: PlayerBackground = PlayerBackground.Kawarp,
    @Suppress("UNUSED_PARAMETER") backdrop: PrismalBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") hazeState: HazeState? = null,
    liquidGlass: Boolean = false,
    themesEnabled: Boolean = false,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scheme = MaterialTheme.colorScheme

    var format by remember { mutableStateOf(ShareFormat.CARD) }
    var currentBgStyle by remember(backgroundStyle) {
        mutableStateOf(
            when (backgroundStyle) {
                PlayerBackground.Solid -> ShareBackgroundStyle.SOLID
                else -> ShareBackgroundStyle.KAWARP
            }
        )
    }
    var showBranding by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    var visible by remember { mutableStateOf(false) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val dragThresholdPx = with(density) { 88.dp.toPx() }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
        label = "appleShareSheetDrag",
    )

    LaunchedEffect(Unit) {
        visible = true
    }

    fun dismissSheet() {
        if (isExporting) return
        visible = false
        onDismiss()
    }

    BackHandler(enabled = true) {
        dismissSheet()
    }

    val options = remember(format, currentBgStyle, showBranding) {
        ShareRenderOptions(
            format = format,
            backgroundStyle = currentBgStyle,
            showBranding = showBranding,
        )
    }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, context, request, options) {
        value = withContext(Dispatchers.Default) {
            LyricsCardPainter(context, request, options).renderBitmap()
        }
    }

    val sheetSurfaceColor = if (themesEnabled) scheme.surfaceContainerLow else AppleSheetBg
    val groupSurfaceColor = if (themesEnabled) scheme.surfaceContainerHigh else AppleElevatedBg
    val thumbSurfaceColor = if (themesEnabled) scheme.secondaryContainer else AppleThumbBg
    val primaryTextColor = if (themesEnabled) scheme.onSurface else Color.White
    val secondaryTextColor = if (themesEnabled) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.52f)
    val selectedTabTextColor = if (themesEnabled) scheme.onSecondaryContainer else Color.White
    val unselectedTabTextColor = if (themesEnabled) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.62f)
    val hairlineColor = if (themesEnabled) scheme.outlineVariant.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.09f)

    // Fuente limpia para GlassSwitch que muestra solo el fondo oscuro de la fila
    val switchBackdrop = remember(groupSurfaceColor) {
        object : PrismalBackdrop {
            override val isCoordinatesDependent: Boolean = false

            override fun DrawScope.drawPrismalGlass(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                drawRect(groupSurfaceColor)
            }
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Fondo oscurecido limpio sin glass ni haze
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ::dismissSheet,
                    ),
            )

            // Sheet modal estilo Apple Music iOS
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = spring(dampingRatio = 0.88f, stiffness = 420f),
                            initialOffsetY = { it },
                        ),
                        exit = slideOutVertically(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                            targetOffsetY = { it },
                        ),
                    )
                    .offset { IntOffset(0, animatedDragOffset.roundToInt()) }
                    .fillMaxWidth()
                    .clip(AppleSheetShape)
                    .background(sheetSurfaceColor)
                    .border(0.5.dp, hairlineColor, AppleSheetShape)
                    .pointerInput(Unit) {},
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 18.dp),
                ) {
                    // Cabecera arrastrable estilo iOS (Grabber + Título + Botón X)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(isExporting) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { change, amount ->
                                        if (!isExporting) {
                                            dragOffsetPx = (dragOffsetPx + amount).coerceAtLeast(0f)
                                            change.consume()
                                        }
                                    },
                                    onDragEnd = {
                                        if (dragOffsetPx >= dragThresholdPx) {
                                            dismissSheet()
                                        } else {
                                            dragOffsetPx = 0f
                                        }
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                )
                            }
                            .padding(horizontal = 20.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(36.dp)
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (themesEnabled) scheme.onSurfaceVariant.copy(alpha = 0.32f)
                                        else Color.White.copy(alpha = 0.24f)
                                    ),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Compartir letra",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryTextColor,
                                    letterSpacing = (-0.45).sp,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = buildString {
                                        append(request.trackTitle.ifBlank { "Canción" })
                                        if (request.artistName.isNotBlank()) {
                                            append(" · ")
                                            append(request.artistName)
                                        }
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Normal,
                                    color = secondaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(Modifier.width(12.dp))

                            // Botón circular de cierre (×) característico de iOS
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(groupSurfaceColor)
                                    .clickable(enabled = !isExporting, onClick = ::dismissSheet),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.Close,
                                    contentDescription = "Cerrar",
                                    tint = if (themesEnabled) scheme.onSurfaceVariant else Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Vista previa flotante de la tarjeta (tocar alterna 1:1 / 9:16)
                    val isStory = format == ShareFormat.STORY
                    val previewScale by animateFloatAsState(
                        targetValue = if (isStory) 1.0f else 0.97f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                        label = "appleCardPreviewScale",
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(272.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            AnimatedContent(
                                targetState = previewBitmap,
                                transitionSpec = {
                                    (fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.96f)) togetherWith
                                            (fadeOut(tween(150)) + scaleOut(tween(150), targetScale = 0.97f))
                                },
                                label = "appleSharePreview",
                            ) { bmp ->
                                if (bmp != null) {
                                    val cardRadius = if (isStory) 24.dp else 20.dp
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Vista previa de tarjeta de letra",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .graphicsLayer {
                                                scaleX = previewScale
                                                scaleY = previewScale
                                            }
                                            .shadow(
                                                elevation = 22.dp,
                                                shape = RoundedCornerShape(cardRadius),
                                                ambientColor = Color.Black.copy(alpha = 0.55f),
                                                spotColor = Color.Black.copy(alpha = 0.55f),
                                            )
                                            .clip(RoundedCornerShape(cardRadius))
                                            .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(cardRadius))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                format = if (isStory) ShareFormat.CARD else ShareFormat.STORY
                                            },
                                    )
                                } else {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(26.dp),
                                        strokeWidth = 2.2.dp,
                                        color = if (themesEnabled) scheme.primary else Color.White.copy(alpha = 0.85f),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = if (isStory) "Historia · 9:16" else "Publicación · 1:1",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = secondaryTextColor,
                            letterSpacing = (-0.1).sp,
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Controles segmentados deslizables estilo iOS (Formato y Estilo de fondo)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        IosSlidingSegmentedControl(
                            options = listOf("Tarjeta 1:1", "Historia 9:16"),
                            selectedIndex = if (isStory) 1 else 0,
                            onSelect = { idx ->
                                val next = if (idx == 1) ShareFormat.STORY else ShareFormat.CARD
                                if (next != format) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    format = next
                                }
                            },
                            trackColor = groupSurfaceColor,
                            thumbColor = thumbSurfaceColor,
                            selectedTextColor = selectedTabTextColor,
                            unselectedTextColor = unselectedTabTextColor,
                        )

                        IosSlidingSegmentedControl(
                            options = listOf("Kawarp", "Sólido"),
                            selectedIndex = if (currentBgStyle == ShareBackgroundStyle.SOLID) 1 else 0,
                            onSelect = { idx ->
                                val next = if (idx == 1) ShareBackgroundStyle.SOLID else ShareBackgroundStyle.KAWARP
                                if (next != currentBgStyle) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentBgStyle = next
                                }
                            },
                            trackColor = groupSurfaceColor,
                            thumbColor = thumbSurfaceColor,
                            selectedTextColor = selectedTabTextColor,
                            unselectedTextColor = unselectedTabTextColor,
                        )

                        // Fila agrupada iOS para la marca de agua
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(groupSurfaceColor)
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showBranding = !showBranding
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Marca de Liora",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = primaryTextColor,
                                letterSpacing = (-0.2).sp,
                            )

                            if (liquidGlass) {
                                GlassSwitch(
                                    checked = showBranding,
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showBranding = it
                                    },
                                    backdrop = switchBackdrop,
                                )
                            } else {
                                Switch(
                                    checked = showBranding,
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showBranding = it
                                    },
                                    colors = if (themesEnabled) {
                                        SwitchDefaults.colors()
                                    } else {
                                        SwitchDefaults.colors(
                                            checkedThumbColor = Color.White,
                                            checkedTrackColor = AppleGreen,
                                            uncheckedThumbColor = Color.White,
                                            uncheckedTrackColor = Color.White.copy(alpha = 0.16f),
                                            uncheckedBorderColor = Color.Transparent,
                                        )
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Botones de acción inferiores estilo iOS (14.dp squircle)
                    val saveBtnBg = groupSurfaceColor
                    val saveBtnFg = primaryTextColor
                    val shareBtnBg = if (themesEnabled) scheme.primary else Color.White
                    val shareBtnFg = if (themesEnabled) scheme.onPrimary else Color(0xFF111113)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(saveBtnBg)
                                .clickable(enabled = !isExporting) {
                                    scope.launch {
                                        isExporting = true
                                        try {
                                            val file = withContext(Dispatchers.Default) {
                                                LyricsShareExporter.exportImageToCache(context, request, options)
                                            }
                                            LyricsShareExporter.saveToGallery(context, file)
                                            Toast.makeText(context, "Guardada en Fotos", Toast.LENGTH_SHORT).show()
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Error al guardar: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isExporting = false
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = saveBtnFg.copy(alpha = if (isExporting) 0.45f else 1f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Guardar",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = saveBtnFg.copy(alpha = if (isExporting) 0.45f else 1f),
                                    letterSpacing = (-0.2).sp,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .weight(1.35f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(shareBtnBg)
                                .clickable(enabled = !isExporting) {
                                    scope.launch {
                                        isExporting = true
                                        try {
                                            val file = withContext(Dispatchers.Default) {
                                                LyricsShareExporter.exportImageToCache(context, request, options)
                                            }
                                            LyricsShareExporter.shareImageFile(context, file)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Error al compartir: ${e.message}", Toast.LENGTH_LONG).show()
                                        } finally {
                                            isExporting = false
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.IosShare,
                                    contentDescription = null,
                                    tint = shareBtnFg.copy(alpha = if (isExporting) 0.55f else 1f),
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = if (isExporting) "Preparando…" else "Compartir",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = shareBtnFg.copy(alpha = if (isExporting) 0.55f else 1f),
                                    letterSpacing = (-0.2).sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IosSlidingSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    trackColor: Color,
    thumbColor: Color,
    selectedTextColor: Color,
    unselectedTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val trackPadding = 3.dp
    val trackShape = RoundedCornerShape(11.dp)
    val thumbShape = RoundedCornerShape(8.5.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(trackShape)
            .background(trackColor)
            .padding(trackPadding),
    ) {
        val segmentWidth = maxWidth / options.size.coerceAtLeast(1)
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 460f),
            label = "iosSegmentThumbOffset",
        )

        // Thumb deslizante estilo UISegmentedControl
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .shadow(elevation = 2.dp, shape = thumbShape)
                .clip(thumbShape)
                .background(thumbColor)
                .border(0.5.dp, Color.White.copy(alpha = 0.10f), thumbShape),
        )

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) selectedTextColor else unselectedTextColor,
                    animationSpec = tween(160),
                    label = "iosSegmentTextColor",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(thumbShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        fontSize = 13.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = textColor,
                        letterSpacing = (-0.15).sp,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}