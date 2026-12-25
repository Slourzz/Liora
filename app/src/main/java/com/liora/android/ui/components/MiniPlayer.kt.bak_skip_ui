package com.liora.android.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.model.Song
import com.liora.android.ui.icons.LioraBounceIconButton
import com.liora.android.ui.icons.LioraSoftPlayPause
import com.liora.android.ui.icons.LioraTransportIcons
import com.liora.android.ui.player.VideoPlayerSurface
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.shapes.PrismalCapsule
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.sqrt

/** Alto del mini reproductor expandido y cuánto se comprime al colapsar. */
internal val MiniPlayerHeight = 50.dp
private val MiniPlayerCollapsedDelta = 4.dp

/** Alto del mini reproductor ya comprimido; lo usa el área inferior para alinear. */
internal val MiniPlayerCollapsedHeight = MiniPlayerHeight - MiniPlayerCollapsedDelta

/** Margen lateral de la barra; el área inferior lo descuenta al comprimir. */
internal val MiniPlayerSidePadding = 12.dp

/** Ancho de los tres controles expandidos (2 botones de 40 dp + margen). */
private val MiniPlayerControlsWidth = 95.dp
private val MiniPlayerButtonSize = 30.dp
private val CompactButtonSize = 36.dp

/** Fracción del ancho que hay que recorrer para confirmar el cambio de pista. */
private const val CommitFraction = 0.28f

/** Velocidad (px/s) que también confirma el cambio al soltar. */
private const val CommitVelocity = 900f

/** La misma cápsula continua que usan la navegación y el botón de búsqueda. */
private val MiniPlayerShape = PrismalCapsule()

/** Igual que BitChord: la barra cede al dedo cada vez menos al elevarse. */
private val MiniPlayerPullLiftEase = 72.dp
private const val MiniPlayerPullLiftRate = 0.5f

private fun miniPlayerPullLift(pulledPx: Float, easePx: Float): Float =
    if (pulledPx <= 0f || easePx <= 0f) {
        0f
    } else {
        MiniPlayerPullLiftRate * 2f * easePx * (sqrt(1f + pulledPx / easePx) - 1f)
    }

@Composable
fun MiniPlayer(
    song: Song?,
    previousSong: Song?,
    nextSong: Song?,
    playWhenReady: Boolean,
    progressFraction: Float,
    collapseProgress: Float,
    onTogglePlay: () -> Unit,
    streamMatch: com.liora.android.extensions.model.ProviderTrack? = null,
    onPlayStream: (() -> Unit)? = null,
    onPrevious: () -> Unit,
    onPreviousSong: () -> Unit,
    onNext: () -> Unit,
    onOpenFromTap: () -> Unit,
    onOpenDragStart: () -> Unit,
    onOpenDrag: (Float) -> Unit,
    onOpenDragEnd: (Float) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    isMixing: Boolean = false,
    player: androidx.media3.common.Player? = null,
    videoMode: Boolean = false,
    modifier: Modifier = Modifier,
    boundsModifier: Modifier = Modifier,
    artworkModifier: Modifier = Modifier,
) {
    if (song == null) {
        MiniPlayerIdle(
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            modifier = modifier,
            artworkModifier = artworkModifier,
        )
        return
    }
    val collapse = collapseProgress.coerceIn(0f, 1f)
    val playerHeight = MiniPlayerHeight - MiniPlayerCollapsedDelta * collapse
    val barShape = MiniPlayerShape

    val surfaceTint = lioraGlassTint()
    val contentColor = MaterialTheme.colorScheme.onSurface

    val animatedFraction by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 600, easing = LinearEasing),
        label = "progreso mini reproductor",
    )

    // --- Deslizar para cambiar de canción ----------------------------------
    val slide = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var activeDragOffset by remember { mutableFloatStateOf(0f) }
    var useDragOffset by remember { mutableStateOf(false) }

    /** Un cambio confirmado por desliz ya dejó la pista nueva centrada. */
    var pendingCommit by remember { mutableStateOf(false) }

    var shownSong by remember { mutableStateOf(song) }
    var shownPrevious by remember { mutableStateOf(previousSong) }
    var shownNext by remember { mutableStateOf(nextSong) }

    /** El siguiente fotograma no debe fundir la fila central. */
    var suppressCrossfade by remember { mutableStateOf(false) }

    /** +1 entra desde la derecha, -1 desde la izquierda; lo fijan los botones. */
    var hintedDirection by remember { mutableIntStateOf(0) }
    var initialized by remember { mutableStateOf(false) }
    val currentSongId = rememberUpdatedState(song.id)
    val density = LocalDensity.current

    var pullLiftPx by remember { mutableFloatStateOf(0f) }
    val pullLiftSettle = remember { arrayOfNulls<Job>(1) }
    val pullLiftEasePx = with(density) { MiniPlayerPullLiftEase.toPx() }
    val dragAxisSlopPx = with(density) { 14.dp.toPx() }

    val settleSpec = remember(liquidGlass) {
        if (liquidGlass) {
            spring<Float>(dampingRatio = .74f, stiffness = 400f)
        } else {
            tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
        }
    }

    val currentOnOpenFromTap by rememberUpdatedState(onOpenFromTap)
    val currentOnOpenDragStart by rememberUpdatedState(onOpenDragStart)
    val currentOnOpenDrag by rememberUpdatedState(onOpenDrag)
    val currentOnOpenDragEnd by rememberUpdatedState(onOpenDragEnd)

    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = MiniPlayerSidePadding)
            .height(playerHeight)
    ) {
        val windowStart = 12.dp
        val windowWidth = (maxWidth - windowStart - MiniPlayerControlsWidth - 8.dp)
            .coerceAtLeast(1.dp)
        val pillWidth = maxWidth
        val windowWidthPx = with(density) { windowWidth.toPx() }
        val windowWidthState = rememberUpdatedState(windowWidthPx)
        val commitThresholdState = rememberUpdatedState(windowWidthPx * CommitFraction)

        val expandedControlsAlpha = (1f - collapse / .58f).coerceIn(0f, 1f)
        val compactControlsAlpha = ((collapse - .34f) / .58f).coerceIn(0f, 1f)
        val expandedEnabled = collapse < .45f
        val compactEnabled = collapse >= .45f

        LaunchedEffect(song.id, previousSong?.id, nextSong?.id) {
            if (!initialized) {
                initialized = true
                shownSong = song
                shownPrevious = previousSong
                shownNext = nextSong
                return@LaunchedEffect
            }
            if (pendingCommit) {
                if (song.id == shownSong.id) return@LaunchedEffect
                pendingCommit = false
                suppressCrossfade = true
                shownPrevious = previousSong
                shownSong = song
                shownNext = nextSong
                useDragOffset = false
                slide.snapTo(0f)
                return@LaunchedEffect
            }
            val songChanged = song.id != shownSong.id
            shownPrevious = previousSong
            shownSong = song
            shownNext = nextSong
            if (!songChanged) return@LaunchedEffect
            val direction = if (hintedDirection != 0) hintedDirection else 1
            hintedDirection = 0
            useDragOffset = false
            slide.snapTo(direction * windowWidthPx * 0.35f)
            slide.animateTo(0f, settleSpec)
        }

        SideEffect {
            if (suppressCrossfade) suppressCrossfade = false
        }

        val pillModifier = Modifier
            .fillMaxSize()
            .then(boundsModifier)
            .then(if (liquidGlass) Modifier else Modifier.clip(barShape))
            .lioraGlass(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                surfaceColor = surfaceTint,
                shape = barShape,
            )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { currentOnOpenFromTap() })
                }
                .pointerInput(nextSong?.id, previousSong?.id, liquidGlass) {
                    val velocityTracker = VelocityTracker()
                    var axis = 0
                    var axisX = 0f
                    var axisY = 0f
                    var pulledPx = 0f
                    var rawSlide = 0f
                    var slideTarget = 0f
                    var pulling = false

                    fun settleBack() {
                        val releaseOffset = slideTarget
                        slideTarget = 0f
                        scope.launch {
                            slide.snapTo(releaseOffset)
                            useDragOffset = false
                            slide.animateTo(0f, settleSpec)
                        }
                    }

                    fun pushSlide(delta: Float) {
                        rawSlide += delta
                        val width = windowWidthState.value
                        val resisted = when {
                            rawSlide < 0f && nextSong == null -> rawSlide * 0.18f
                            rawSlide > 0f && previousSong == null -> rawSlide * 0.18f
                            else -> rawSlide
                        }
                        slideTarget = resisted.coerceIn(-width * 1.05f, width * 1.05f)
                        activeDragOffset = slideTarget
                    }

                    fun beginPull() {
                        if (pulling) return
                        pulling = true
                        currentOnOpenDragStart()
                    }

                    fun pushPull(deltaY: Float) {
                        pulledPx = (pulledPx - deltaY).coerceAtLeast(0f)
                        pullLiftPx = miniPlayerPullLift(pulledPx, pullLiftEasePx)
                        currentOnOpenDrag(deltaY)
                    }

                    detectDragGestures(
                        onDragStart = {
                            velocityTracker.resetTracking()
                            pullLiftSettle[0]?.cancel()
                            pullLiftPx = 0f
                            pulledPx = 0f
                            axisX = 0f
                            axisY = 0f
                            val startOffset = slide.value
                            rawSlide = startOffset
                            slideTarget = startOffset
                            activeDragOffset = startOffset
                            useDragOffset = true
                            axis = 0
                            pulling = false
                        },
                        onDrag = { change, dragAmount ->
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            if (axis == 0) {
                                axisX += dragAmount.x
                                axisY += dragAmount.y
                                if (abs(axisX) + abs(axisY) >= dragAxisSlopPx) {
                                    axis = if (abs(axisY) > abs(axisX)) 2 else 1
                                    if (axis == 1) {
                                        change.consume()
                                        pushSlide(axisX)
                                    } else if (axisY < 0f) {
                                        change.consume()
                                        beginPull()
                                        pushPull(axisY)
                                    }
                                }
                            } else if (axis == 2) {
                                if (!pulling && dragAmount.y < 0f) beginPull()
                                if (pulling) {
                                    change.consume()
                                    pushPull(dragAmount.y)
                                }
                            } else {
                                change.consume()
                                pushSlide(dragAmount.x)
                            }
                        },
                        onDragEnd = {
                            if (axis == 2) {
                                useDragOffset = false
                                if (pulling) {
                                    pulling = false
                                    currentOnOpenDragEnd(velocityTracker.calculateVelocity().y)
                                    val liftAtRelease = pullLiftPx
                                    pullLiftSettle[0] = scope.launch {
                                        animate(
                                            initialValue = liftAtRelease,
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.65f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ) { value, _ -> pullLiftPx = value }
                                    }
                                }
                            } else {
                                val velocity = velocityTracker.calculateVelocity().x
                                val offset = slideTarget
                                val threshold = commitThresholdState.value
                                val goNext = (offset <= -threshold || velocity <= -CommitVelocity) &&
                                        nextSong != null
                                val goPrevious = (offset >= threshold || velocity >= CommitVelocity) &&
                                        previousSong != null

                                if (goNext || goPrevious) {
                                    scope.launch {
                                        val width = windowWidthState.value
                                        val fromId = currentSongId.value

                                        slide.snapTo(offset)
                                        useDragOffset = false
                                        pendingCommit = true
                                        slide.animateTo(
                                            targetValue = if (goNext) -width else width,
                                            animationSpec = tween(
                                                durationMillis = 240,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        )
                                        if (goNext) onNext() else onPreviousSong()

                                        val changed = withTimeoutOrNull(600L) {
                                            snapshotFlow { currentSongId.value }
                                                .first { it != fromId }
                                        } != null
                                        if (!changed) {
                                            pendingCommit = false
                                            slide.animateTo(0f, settleSpec)
                                        }
                                    }
                                } else {
                                    settleBack()
                                }
                            }
                        },
                        onDragCancel = {
                            if (axis == 2) {
                                useDragOffset = false
                                if (pulling) {
                                    pulling = false
                                    currentOnOpenDragEnd(0f)
                                    val liftAtRelease = pullLiftPx
                                    pullLiftSettle[0] = scope.launch {
                                        animate(
                                            initialValue = liftAtRelease,
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.65f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ) { value, _ -> pullLiftPx = value }
                                    }
                                }
                            } else {
                                settleBack()
                            }
                        },
                    )
                },
        ) {
            val currentSlideProvider = remember(slide) {
                { if (useDragOffset) activeDragOffset else slide.value }
            }
            val showNeighbors by remember(slide) {
                derivedStateOf {
                    useDragOffset || pendingCommit || abs(slide.value) > 0.5f
                }
            }

            Box(
                modifier = Modifier
                    .graphicsLayer { translationY = -pullLiftPx }
                    .then(pillModifier),
            ) {
                // 1) Ventana deslizante
                Box(
                    modifier = Modifier
                        .offset(x = windowStart)
                        .width(windowWidth)
                        .fillMaxHeight()
                        .clipToBounds(),
                ) {
                    if (showNeighbors) {
                        shownPrevious?.let { previous ->
                            MiniPlayerInfoRow(
                                song = previous,
                                collapse = collapse,
                                translationX = { currentSlideProvider() - windowWidthState.value },
                            )
                        }
                    }

                    MiniPlayerInfoRow(
                        song = shownSong,
                        collapse = collapse,
                        translationX = currentSlideProvider,
                        artworkModifier = artworkModifier,
                        player = player,
                        videoMode = videoMode,
                        animateSongChange = !suppressCrossfade,
                    )

                    if (showNeighbors) {
                        shownNext?.let { next ->
                            MiniPlayerInfoRow(
                                song = next,
                                collapse = collapse,
                                translationX = { currentSlideProvider() + windowWidthState.value },
                            )
                        }
                    }
                }

                // 2) Controles expandidos
                if (expandedControlsAlpha > 0.02f) {
                    val buttonY = (playerHeight - MiniPlayerButtonSize) / 2f
                    val previousX = pillWidth - MiniPlayerControlsWidth + 6.dp

                    IconButton(
                        onClick = onTogglePlay,
                        enabled = expandedEnabled,
                        modifier = Modifier
                            .offset(x = previousX, y = buttonY)
                            .size(MiniPlayerButtonSize)
                            .graphicsLayer { alpha = expandedControlsAlpha },
                    ) {
                        LioraSoftPlayPause(
                            isPlaying = playWhenReady,
                            tint = contentColor,
                            size = 26.dp,
                        )
                    }

                    LioraBounceIconButton(
                        icon = LioraTransportIcons.SkipNext,
                        contentDescription = "Canción siguiente",
                        stateKey = song?.id ?: "idle",
                        onClick = {
                            hintedDirection = 1
                            onNext()
                        },
                        tint = contentColor,
                        iconSize = 24.dp,
                        enabled = expandedEnabled,
                        modifier = Modifier
                            .offset(x = previousX + MiniPlayerButtonSize + 6.dp, y = buttonY)
                            .size(MiniPlayerButtonSize)
                            .graphicsLayer { alpha = expandedControlsAlpha },
                    )
                }

                // 3) Control compacto
                if (compactControlsAlpha > 0.02f) {
                    val buttonY = (playerHeight - CompactButtonSize) / 2f

                    IconButton(
                        onClick = onTogglePlay,
                        enabled = compactEnabled,
                        modifier = Modifier
                            .offset(x = pillWidth - 52.dp, y = buttonY)
                            .size(CompactButtonSize)
                            .graphicsLayer { alpha = compactControlsAlpha },
                    ) {
                        LioraSoftPlayPause(
                            isPlaying = playWhenReady,
                            tint = contentColor,
                            size = 24.dp,
                        )
                    }
                }

                // 4) Línea de progreso escalada en GPU (cero layout passes por frame)
                val progressHeight = 3.dp
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(progressHeight)
                        .background(contentColor.copy(alpha = 0.10f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedFraction
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(contentColor.copy(alpha = 0.75f)),
                    )
                }
            }
        }
    }
}

/**
 * La misma cápsula del mini reproductor cuando todavía no hay una canción.
 * Mantiene el hueco y el estilo para que la barra de navegación nunca salte ni
 * se comprima por falta de sesión.
 */
@Composable
private fun MiniPlayerIdle(
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    artworkModifier: Modifier = Modifier,
) {
    val barShape = MiniPlayerShape
    val surfaceTint = lioraGlassTint()
    val contentColor = MaterialTheme.colorScheme.onSurface
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val fallbackBrush = remember(primaryContainer, tertiaryContainer) {
        Brush.linearGradient(listOf(primaryContainer, tertiaryContainer))
    }

    BoxWithConstraints(
        modifier = modifier
            .padding(horizontal = MiniPlayerSidePadding)
            .height(MiniPlayerHeight),
    ) {
        val pillModifier = Modifier
            .fillMaxSize()
            .then(if (liquidGlass) Modifier else Modifier.clip(barShape))
            .lioraGlass(
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                surfaceColor = surfaceTint,
                shape = barShape,
            )
        Box(modifier = pillModifier) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 12.dp, end = 16.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .then(artworkModifier)
                        .clip(RoundedCornerShape(5.dp))
                        .background(fallbackBrush),
                ) {
                    Icon(
                        imageVector = LioraIcons.Default.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .align(Alignment.CenterVertically),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Sin reproducción",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Elige una canción para empezar",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(contentColor.copy(alpha = 0.10f)),
            )
        }
    }
}

@Composable
private fun MiniPlayerInfoRow(
    song: Song,
    collapse: Float,
    translationX: () -> Float,
    artworkModifier: Modifier = Modifier,
    streamMatch: com.liora.android.extensions.model.ProviderTrack? = null,
    onPlayStream: (() -> Unit)? = null,
    isMixing: Boolean = false,
    player: androidx.media3.common.Player? = null,
    videoMode: Boolean = false,
    animateSongChange: Boolean = true,
) {
    val layer = Modifier
        .fillMaxSize()
        .graphicsLayer { this.translationX = translationX() }

    if (!animateSongChange) {
        Box(modifier = layer) {
            MiniPlayerInfoContent(
                song = song,
                collapse = collapse,
                artworkModifier = artworkModifier,
                player = player,
                videoMode = videoMode,
            )
        }
        return
    }

    Crossfade(
        targetState = song,
        animationSpec = tween(durationMillis = if (isMixing) 12000 else 300),
        modifier = layer,
        label = "MiniPlayerCrossfade",
    ) { targetSong ->
        MiniPlayerInfoContent(
            song = targetSong,
            collapse = collapse,
            artworkModifier = artworkModifier,
            player = player,
            videoMode = videoMode,
        )
    }
}

@Composable
private fun MiniPlayerInfoContent(
    song: Song,
    collapse: Float,
    artworkModifier: Modifier,
    player: androidx.media3.common.Player? = null,
    videoMode: Boolean = false,
) {
    val density = LocalDensity.current
    val titleShiftPx = remember(density) { with(density) { 4.dp.toPx() } }
    val artistShiftPx = remember(density) { with(density) { (-6.5).dp.toPx() } }

    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val tertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val fallbackBrush = remember(primaryContainer, tertiaryContainer) {
        Brush.linearGradient(listOf(primaryContainer, tertiaryContainer))
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxSize(),
    ) {
        val artworkColor = rememberSongArtworkPlaceholderColor(song)
        val artHeight = 28.dp - 1.5.dp * collapse
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(
                    if (videoMode) {
                        Modifier
                            .height(artHeight)
                            .width(artHeight * 16f / 9f)
                    } else {
                        Modifier.size(artHeight)
                    },
                )
                .then(artworkModifier)
                .clip(RoundedCornerShape(5.dp - 0.5.dp * collapse))
                .then(
                    if (artworkColor != null) {
                        Modifier.background(artworkColor)
                    } else {
                        Modifier.background(fallbackBrush)
                    },
                ),
        ) {
            val artwork = rememberSongArtwork(song, sizePx = 132)
            if (videoMode && player != null) {
                VideoPlayerSurface(
                    player = player,
                    active = true,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (artwork != null) {
                Image(
                    bitmap = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = LioraIcons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp - 5.dp * collapse),
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp - 3.dp * collapse))

        Column(
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = song.title,
                fontSize = (12f - 1.5f * collapse).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { translationY = titleShiftPx },
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = song.artist.ifBlank { song.album },
                fontSize = (11f - 1f * collapse).sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.graphicsLayer { translationY = artistShiftPx },
            )
        }
    }
}