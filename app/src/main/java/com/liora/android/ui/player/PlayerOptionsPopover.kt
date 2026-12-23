package com.liora.android.ui.player

import com.liora.android.automix.AutoMixManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.liora.android.data.model.Song
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.backdrop.highlight.Highlight
import com.liora.android.ui.components.drawLioraGlassMaterial
import com.liora.android.ui.components.rememberSongArtwork
import com.styropyr0.prismal.PrismalBackdrop
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.ui.unit.Dp
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.icons.LioraUiIcons

private val MenuPanelShape: Shape = RoundedCornerShape(28.dp)
private val MenuPanelWidth = 264.dp

@Immutable
private data class GlassMenuPalette(
    val slab: Color = Color(0xFF161618).copy(alpha = 0.58f),
    val rim: Color = Color.White.copy(alpha = 0.16f),
    val label: Color = Color.White.copy(alpha = 0.96f),
    val secondaryLabel: Color = Color.White.copy(alpha = 0.64f),
    val separator: Color = Color.White.copy(alpha = 0.12f),
    val pressed: Color = Color.White.copy(alpha = 0.12f),
)

private enum class OptionsSubPage {
    MAIN,
    PLAYLIST_PICKER,
    SLEEP_TIMER,
    SONG_INFO,
    LYRIC_SYNC,
    AUTOMIX,
}

/**
 * Punto de entrada unificado para el menú de opciones del reproductor:
 * - `themesEnabled == true`: Bottom Sheet estilo Pixel / Material 3 Expressive.
 * - `themesEnabled == false && liquidGlass == true`: Popover flotante con refracción Prismal sin tinte.
 * - `themesEnabled == false && liquidGlass == false`: Mismo popover flotante con Haze blanco translúcido.
 */
@Composable
fun LioraPlayerOptionsOverlay(
    expanded: Boolean,
    autoMixInsights: AutoMixManager.AutoMixInsights? = null,
    anchorBoundsInWindow: Rect?,
    onDismiss: () -> Unit,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    song: Song,
    providerTrack: ProviderTrack?,
    videoMode: Boolean,
    sleepTimerRemainingMs: Long,
    onStartSleepTimer: (Int) -> Boolean,
    onCancelSleepTimer: () -> Unit,
    playlists: List<LioraPlaylist>,
    currentPlaylistTrack: PlaylistTrack?,
    onAddToPlaylists: (Set<String>) -> Unit,
    onLikeYoutubeTrack: () -> Unit,
    canLikeYoutubeTrack: Boolean,
    youtubeTrackLiked: Boolean,
    youtubeLikeBusy: Boolean,
    startInPlaylistPicker: Boolean,
    onInitialRouteConsumed: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onDownloadSong: () -> Unit,
    onStartRadio: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    hasLyrics: Boolean = true,
    lyricOffsetMs: Long = 0L,
    onLyricOffsetChange: (Long) -> Unit = {},
    modifier: Modifier = Modifier,

) {
    if (themesEnabled) {
        PixelPlayerOptionsSheet(
            expanded = expanded,
            autoMixInsights = autoMixInsights,
            onDismiss = onDismiss,
            song = song,
            providerTrack = providerTrack,
            videoMode = videoMode,
            sleepTimerRemainingMs = sleepTimerRemainingMs,
            onStartSleepTimer = onStartSleepTimer,
            onCancelSleepTimer = onCancelSleepTimer,
            playlists = playlists,
            currentPlaylistTrack = currentPlaylistTrack,
            onAddToPlaylists = onAddToPlaylists,
            onLikeYoutubeTrack = onLikeYoutubeTrack,
            canLikeYoutubeTrack = canLikeYoutubeTrack,
            youtubeTrackLiked = youtubeTrackLiked,
            youtubeLikeBusy = youtubeLikeBusy,
            startInPlaylistPicker = startInPlaylistPicker,
            onInitialRouteConsumed = onInitialRouteConsumed,
            onDownloadSong = onDownloadSong,
            onStartRadio = onStartRadio,
            onSwitchToVideo = onSwitchToVideo,
            onOpenAlbum = onOpenAlbum,
            onOpenArtist = onOpenArtist,
            onAddToQueue = onAddToQueue,
            onPlayNext = onPlayNext,
            hasLyrics = hasLyrics,
            lyricOffsetMs = lyricOffsetMs,
            onLyricOffsetChange = onLyricOffsetChange,
            modifier = modifier,
        )
    } else {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBoundsInWindow,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            modifier = modifier,
        ) {
            LioraPlayerOptionsMenu(
                song = song,
                autoMixInsights = autoMixInsights,
                providerTrack = providerTrack,
                videoMode = videoMode,
                sleepTimerRemainingMs = sleepTimerRemainingMs,
                onStartSleepTimer = onStartSleepTimer,
                onCancelSleepTimer = onCancelSleepTimer,
                playlists = playlists,
                currentPlaylistTrack = currentPlaylistTrack,
                onAddToPlaylists = onAddToPlaylists,
                onLikeYoutubeTrack = onLikeYoutubeTrack,
                canLikeYoutubeTrack = canLikeYoutubeTrack,
                youtubeTrackLiked = youtubeTrackLiked,
                youtubeLikeBusy = youtubeLikeBusy,
                startInPlaylistPicker = startInPlaylistPicker,
                onInitialRouteConsumed = onInitialRouteConsumed,
                accentColor = accentColor,
                onDismiss = onDismiss,
                onDownloadSong = onDownloadSong,
                onStartRadio = onStartRadio,
                onSwitchToVideo = onSwitchToVideo,
                onOpenAlbum = onOpenAlbum,
                onOpenArtist = onOpenArtist,
                onAddToQueue = onAddToQueue,
                onPlayNext = onPlayNext,
                hasLyrics = hasLyrics,
                lyricOffsetMs = lyricOffsetMs,
                onLyricOffsetChange = onLyricOffsetChange,
            )
        }
    }
}

// ------------------------------------------------------------------ Popover iOS (Glass / Haze)

@OptIn(ExperimentalHazeApi::class)
@Composable
fun LioraMenuPopover(
    expanded: Boolean,
    anchorBoundsInWindow: Rect?,
    onDismiss: () -> Unit,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    modifier: Modifier = Modifier,
    panelWidth: Dp = MenuPanelWidth,
    alignStart: Boolean = false,
    content: @Composable () -> Unit,
) {
    var lastAnchor by remember { mutableStateOf<Rect?>(null) }
    if (expanded && anchorBoundsInWindow != null) {
        SideEffect { lastAnchor = anchorBoundsInWindow }
    }
    val activeAnchor = anchorBoundsInWindow ?: lastAnchor

    val context = LocalContext.current
    val reduceMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }

    val progress = remember { Animatable(0f) }
    var keepComposed by remember { mutableStateOf(expanded) }
    if (expanded && !keepComposed) {
        SideEffect { keepComposed = true }
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = if (reduceMotion) {
                    tween(durationMillis = 120, easing = LinearEasing)
                } else {
                    spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 600f,
                    )
                },
            )
        } else {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(
                    durationMillis = if (reduceMotion) 100 else 170,
                    easing = FastOutSlowInEasing,
                ),
            )
            keepComposed = false
            lastAnchor = null
        }
    }

    if (!keepComposed) return

    BackHandler(enabled = expanded, onBack = onDismiss)

    val palette = remember { GlassMenuPalette() }
    val insets = WindowInsets.safeDrawing
    var overlayOffset by remember { mutableStateOf(Offset.Zero) }

    Layout(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOffset = it.positionInWindow() },
        content = {
            // 1. Scrim que absorbe gestos para no arrastrar el reproductor debajo
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = 0.30f))
                    .pointerInput(expanded) {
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
                        enabled = expanded,
                        onClick = onDismiss,
                    ),
            )

            // 2. Placa de sombra independiente
            Box(
                modifier = Modifier.shadow(
                    elevation = 24.dp,
                    shape = MenuPanelShape,
                    ambientColor = Color.Black.copy(alpha = 0.36f),
                    spotColor = Color.Black.copy(alpha = 0.36f),
                ),
            )

            // 3. Contenedor: Liquid Glass (refracción pura) o Haze (blanco translúcido)
            Box(
                modifier = Modifier
                    .pointerInput(Unit) {}
                    .clip(MenuPanelShape)
                    .then(
                        if (liquidGlass) {
                            Modifier.drawLioraGlassMaterial(
                                backdrop = backdrop,
                                shape = MenuPanelShape,
                                surfaceColor = palette.slab,
                                chromaticAberration = true,
                                depthEffect = true,
                                highlight = { Highlight.Default.copy(alpha = 0.85f) },
                                shadow = null,
                            )
                        } else {
                            Modifier
                                .hazeBlur(
                                    input = HazeInput.Sources(hazeState),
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
                        },
                    )
                    .border(
                        width = 0.5.dp,
                        color = if (liquidGlass) palette.rim else Color.White.copy(alpha = 0.24f),
                        shape = MenuPanelShape,
                    ),
                propagateMinConstraints = true,
            ) {
                Column(
                    modifier = Modifier
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .padding(vertical = 8.dp),
                ) {
                    content()
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val margin = 16.dp.roundToPx()
        val topSafe = insets.getTop(this) + 8.dp.roundToPx()
        val bottomSafe = height - insets.getBottom(this) - 14.dp.roundToPx()

        val scrimPlaceable = measurables[0].measure(Constraints.fixed(width, height))
        val resolvedPanelWidth = panelWidth.roundToPx().coerceAtMost((width - margin * 2).coerceAtLeast(180))
        val panel = measurables[2].measure(
            Constraints(
                minWidth = resolvedPanelWidth,
                maxWidth = resolvedPanelWidth,
                maxHeight = (bottomSafe - topSafe).coerceAtLeast(120),
            ),
        )
        val shadowPlate = measurables[1].measure(Constraints.fixed(panel.width, panel.height))

        val anchorBounds = activeAnchor?.translate(-overlayOffset)
        val rawPanelX = if (alignStart) {
            anchorBounds?.left?.roundToInt() ?: margin
        } else {
            val anchorRight = anchorBounds?.right?.roundToInt() ?: (width - margin)
            anchorRight - panel.width
        }
        val panelX = rawPanelX.coerceIn(margin, (width - margin - panel.width).coerceAtLeast(margin))

        val hangsDown = anchorBounds != null && anchorBounds.center.y < height / 2f
        val lowestY = (bottomSafe - panel.height).coerceAtLeast(topSafe)
        val panelY = if (hangsDown) {
            (anchorBounds.bottom.roundToInt() + 6.dp.roundToPx()).coerceIn(topSafe, lowestY)
        } else {
            val aboveAnchor = anchorBounds?.top?.roundToInt()?.minus(panel.height + 6.dp.roundToPx())
            (aboveAnchor ?: lowestY).coerceIn(topSafe, lowestY)
        }

        val growthTransform: GraphicsLayerScope.() -> Unit = {
            val p = progress.value
            alpha = (p * 2.5f).coerceIn(0f, 1f)
            if (!reduceMotion) {
                transformOrigin = TransformOrigin(
                    pivotFractionX = if (alignStart) 0f else 1f,
                    pivotFractionY = if (hangsDown) 0f else 1f,
                )
                val scale = lerp(0.32f, 1f, p)
                scaleX = scale
                scaleY = scale
            }
        }

        layout(width, height) {
            scrimPlaceable.place(0, 0)
            shadowPlate.placeWithLayer(panelX, panelY, layerBlock = growthTransform)
            panel.placeWithLayer(panelX, panelY) {
                growthTransform()
                compositingStrategy = CompositingStrategy.Offscreen
            }
        }
    }
}

@Composable
fun LioraPlayerOptionsMenu(
    song: Song,
    autoMixInsights: AutoMixManager.AutoMixInsights? = null,
    providerTrack: ProviderTrack?,
    videoMode: Boolean,
    sleepTimerRemainingMs: Long,
    onStartSleepTimer: (Int) -> Boolean,
    onCancelSleepTimer: () -> Unit,
    playlists: List<LioraPlaylist>,
    currentPlaylistTrack: PlaylistTrack?,
    onAddToPlaylists: (Set<String>) -> Unit,
    onLikeYoutubeTrack: () -> Unit,
    canLikeYoutubeTrack: Boolean,
    youtubeTrackLiked: Boolean,
    youtubeLikeBusy: Boolean,
    startInPlaylistPicker: Boolean,
    onInitialRouteConsumed: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onDismiss: () -> Unit,
    onDownloadSong: () -> Unit,
    onStartRadio: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    hasLyrics: Boolean = true,
    lyricOffsetMs: Long = 0L,
    onLyricOffsetChange: (Long) -> Unit = {},
) {
    val palette = remember { GlassMenuPalette() }
    var subPage by remember(song.id) {
        mutableStateOf(
            if (startInPlaylistPicker) OptionsSubPage.PLAYLIST_PICKER else OptionsSubPage.MAIN,
        )
    }

    LaunchedEffect(startInPlaylistPicker) {
        if (startInPlaylistPicker) {
            subPage = OptionsSubPage.PLAYLIST_PICKER
            onInitialRouteConsumed()
        }
    }

    val albumLabel = remember(providerTrack?.album, song.album) {
        providerTrack?.album?.takeIf { it.isValidAlbumLabel() }
            ?: song.album.takeIf { it.isValidAlbumLabel() }
    }
    val artistLabel = remember(providerTrack?.artist, song.displayArtist) {
        providerTrack?.artist?.takeIf { it.isNotBlank() }
            ?: song.displayArtist.takeIf { it.isNotBlank() }
    }
    val isYtMusic = providerTrack?.providerId == "ytmusic"

    AnimatedContent(
        targetState = subPage,
        transitionSpec = {
            fadeIn(tween(150)) togetherWith fadeOut(tween(120))
        },
        label = "lioraOptionsSubPage",
    ) { page ->
        when (page) {
            OptionsSubPage.MAIN -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    var drawnAny = false
                    fun startsGroup(): Boolean = drawnAny.also { drawnAny = true }

                    if (startsGroup()) GlassMenuSeparator(palette)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                            .padding(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        GlassQuickActionTile(
                            icon = if (youtubeTrackLiked) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
                            label = "Me gusta",
                            tint = if (youtubeTrackLiked) Color(0xFFFF4D79) else null,
                            enabled = canLikeYoutubeTrack && !youtubeLikeBusy,
                            palette = palette,
                            onClick = onLikeYoutubeTrack,
                        )
                        GlassQuickActionTile(
                            icon = if (videoMode) LioraIcons.Rounded.MusicNote else LioraIcons.Rounded.OndemandVideo,
                            label = if (videoMode) "Audio" else "Vídeo",
                            tint = if (videoMode) accentColor else null,
                            palette = palette,
                            onClick = {
                                onDismiss()
                                onSwitchToVideo()
                            },
                        )
                        GlassQuickActionTile(
                            icon = LioraIcons.Rounded.Download,
                            label = "Descargar",
                            enabled = providerTrack != null,
                            palette = palette,
                            onClick = {
                                onDismiss()
                                onDownloadSong()
                            },
                        )
                    }

                    if (startsGroup()) GlassMenuSeparator(palette)
                    GlassMenuRow(
                        icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
                        label = "Agregar a playlist",
                        palette = palette,
                        onClick = { subPage = OptionsSubPage.PLAYLIST_PICKER },
                    )

                    if (startsGroup()) GlassMenuSeparator(palette)
                    if (isYtMusic) {
                        GlassMenuRow(
                            icon = LioraIcons.Rounded.Radio,
                            label = "Iniciar radio",
                            palette = palette,
                            onClick = {
                                onDismiss()
                                onStartRadio()
                            },
                        )
                    }
                    GlassMenuRow(
                        icon = LioraIcons.Rounded.QueuePlayNext,
                        label = "Reproducir después",
                        palette = palette,
                        onClick = {
                            onDismiss()
                            onPlayNext()
                        },
                    )
                    GlassMenuRow(
                        icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                        label = "Agregar a la cola",
                        palette = palette,
                        onClick = {
                            onDismiss()
                            onAddToQueue()
                        },
                    )

                    if (startsGroup()) GlassMenuSeparator(palette)
                    if (providerTrack != null && !albumLabel.isNullOrBlank()) {
                        GlassMenuRow(
                            icon = LioraIcons.Rounded.Album,
                            label = "Ir al álbum",
                            description = albumLabel,
                            palette = palette,
                            onClick = {
                                onDismiss()
                                onOpenAlbum()
                            },
                        )
                    }
                    if (!artistLabel.isNullOrBlank()) {
                        GlassMenuRow(
                            icon = LioraIcons.Rounded.Person,
                            label = "Ir al artista",
                            description = artistLabel,
                            palette = palette,
                            onClick = {
                                onDismiss()
                                onOpenArtist()
                            },
                        )
                    }
                    GlassMenuRow(
                        icon = LioraIcons.Rounded.Info,
                        label = "Información de la canción",
                        palette = palette,
                        onClick = { subPage = OptionsSubPage.SONG_INFO },
                    )

                    if (startsGroup()) GlassMenuSeparator(palette)
                    val timerStatus = if (sleepTimerRemainingMs > 0L) {
                        val totalSec = sleepTimerRemainingMs / 1000L
                        "%d:%02d".format(Locale.ROOT, totalSec / 60L, totalSec % 60L)
                    } else {
                        null
                    }
                    GlassMenuRow(
                        icon = LioraIcons.Rounded.Bedtime,
                        label = "Temporizador",
                        value = timerStatus,
                        valueColor = accentColor,
                        palette = palette,
                        onClick = { subPage = OptionsSubPage.SLEEP_TIMER },
                    )
                    if (hasLyrics) {
                        GlassMenuRow(
                            icon = LioraIcons.Rounded.Subtitles,
                            label = "Sincronización de letra",
                            value = lyricOffsetMs.takeIf { it != 0L }?.let(::formatLyricOffset),
                            valueColor = accentColor,
                            palette = palette,
                            onClick = { subPage = OptionsSubPage.LYRIC_SYNC },
                        )
                    }

                    if (autoMixInsights != null && autoMixInsights.enabled) {
                        val badgeText = when {
                            autoMixInsights.isAnalyzing -> "…"
                            autoMixInsights.unavailableReason != null -> "N/D"
                            autoMixInsights.compatibilityPercent != null -> "${autoMixInsights.compatibilityPercent}%"
                            else -> null
                        }
                        val badgeColor = when {
                            autoMixInsights.isAnalyzing -> palette.secondaryLabel
                            autoMixInsights.unavailableReason != null || !autoMixInsights.isCompatible ->
                                MaterialTheme.colorScheme.error
                            else -> Color(0xFF34C759)
                        }
                        val summaryLine = buildList {
                            val cur = listOfNotNull(
                                autoMixInsights.currentBpm?.let { "$it BPM" },
                                autoMixInsights.currentCamelot,
                            ).joinToString(" · ")
                            val nxt = listOfNotNull(
                                autoMixInsights.nextBpm?.let { "$it BPM" },
                                autoMixInsights.nextCamelot,
                            ).joinToString(" · ")
                            if (cur.isNotEmpty()) add(cur)
                            if (nxt.isNotEmpty()) add("→ $nxt")
                        }.joinToString(" ")

                        GlassMenuRow(
                            icon = LioraIcons.Rounded.Info,
                            label = "AutoMix",
                            description = summaryLine.ifEmpty { autoMixInsights.strategyName ?: "Listo" },
                            value = badgeText,
                            valueColor = badgeColor,
                            palette = palette,
                            onClick = { subPage = OptionsSubPage.AUTOMIX },
                        )
                    }
                }
            }

            OptionsSubPage.PLAYLIST_PICKER -> {
                PlaylistPickerSubView(
                    songTitle = song.title,
                    playlists = playlists,
                    currentPlaylistTrack = currentPlaylistTrack,
                    palette = palette,
                    onBack = { subPage = OptionsSubPage.MAIN },
                    onSave = { selectedIds ->
                        onAddToPlaylists(selectedIds)
                        onDismiss()
                    },
                )
            }

            OptionsSubPage.SLEEP_TIMER -> {
                SleepTimerSubView(
                    remainingMs = sleepTimerRemainingMs,
                    palette = palette,
                    onBack = { subPage = OptionsSubPage.MAIN },
                    onSelectMinutes = { mins ->
                        if (onStartSleepTimer(mins)) {
                            onDismiss()
                        }
                    },
                    onCancelTimer = {
                        onCancelSleepTimer()
                        onDismiss()
                    },
                )
            }

            OptionsSubPage.SONG_INFO -> {
                SongInfoSubView(
                    song = song,
                    albumLabel = albumLabel,
                    artistLabel = artistLabel,
                    providerTrack = providerTrack,
                    palette = palette,
                    onBack = { subPage = OptionsSubPage.MAIN },
                )
            }

            OptionsSubPage.LYRIC_SYNC -> {
                LyricSyncSubView(
                    songTitle = song.title,
                    offsetMs = lyricOffsetMs,
                    accentColor = accentColor,
                    palette = palette,
                    onBack = { subPage = OptionsSubPage.MAIN },
                    onOffsetChange = onLyricOffsetChange,
                )
            }

            OptionsSubPage.AUTOMIX -> {
                AutoMixGlassSubView(
                    insights = autoMixInsights,
                    palette = palette,
                    onBack = { subPage = OptionsSubPage.MAIN },
                )
            }
        }
    }
}

@Composable
private fun AutoMixGlassSubView(
    insights: AutoMixManager.AutoMixInsights?,
    palette: GlassMenuPalette,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SubPageHeader(
            title = "AutoMix",
            subtitle = when {
                insights == null || !insights.enabled -> "Desactivado"
                insights.isAnalyzing -> "Analizando pistas…"
                insights.unavailableReason != null -> "No disponible"
                insights.isCompatible -> "Compatible · ${insights.compatibilityPercent ?: 0}%"
                else -> "Incompatible · ${insights.compatibilityPercent ?: 0}%"
            },
            palette = palette,
            onBack = onBack,
        )
        GlassMenuSeparator(palette)

        if (insights == null || !insights.enabled) {
            InfoLine(label = "Estado", value = "AutoMix está desactivado en ajustes", palette = palette)
            return@Column
        }
        if (insights.unavailableReason != null) {
            InfoLine(label = "Motivo", value = insights.unavailableReason, palette = palette)
            return@Column
        }

        val currentMetric = buildList {
            insights.currentBpm?.let { add("$it BPM") }
            insights.currentCamelot?.let { add(it) }
        }.joinToString(" · ").ifEmpty { "Analizando…" }

        val nextMetric = buildList {
            insights.nextBpm?.let { add("$it BPM") }
            insights.nextCamelot?.let { add(it) }
        }.joinToString(" · ").ifEmpty { "Analizando…" }

        InfoLine(label = "Canción actual", value = currentMetric, palette = palette)
        InfoLine(
            label = insights.nextTitle?.let { "Siguiente ($it)" } ?: "Siguiente canción",
            value = nextMetric,
            palette = palette,
        )
        insights.strategyName?.let {
            InfoLine(label = "Estrategia", value = it, palette = palette)
        }
        insights.compatibilityPercent?.let { pct ->
            val verdict = if (insights.isCompatible) "Compatible ($pct%)" else "Baja compatibilidad ($pct%)"
            InfoLine(label = "Compatibilidad", value = verdict, palette = palette)
        }
    }
}

// ------------------------------------------------------------------ Bottom Sheet Pixel / M3 Expressive

private data class PixelMenuItemData(
    val icon: ImageVector,
    val label: String,
    val description: String? = null,
    val value: String? = null,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
private fun PixelPlayerOptionsSheet(
    expanded: Boolean,
    autoMixInsights: AutoMixManager.AutoMixInsights? = null,
    onDismiss: () -> Unit,
    song: Song,
    providerTrack: ProviderTrack?,
    videoMode: Boolean,
    sleepTimerRemainingMs: Long,
    onStartSleepTimer: (Int) -> Boolean,
    onCancelSleepTimer: () -> Unit,
    playlists: List<LioraPlaylist>,
    currentPlaylistTrack: PlaylistTrack?,
    onAddToPlaylists: (Set<String>) -> Unit,
    onLikeYoutubeTrack: () -> Unit,
    canLikeYoutubeTrack: Boolean,
    youtubeTrackLiked: Boolean,
    youtubeLikeBusy: Boolean,
    startInPlaylistPicker: Boolean,
    onInitialRouteConsumed: () -> Unit,
    onDownloadSong: () -> Unit,
    onStartRadio: () -> Unit,
    onSwitchToVideo: () -> Unit,
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    hasLyrics: Boolean,
    lyricOffsetMs: Long,
    onLyricOffsetChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    val artwork = rememberSongArtwork(song, 128)

    var subPage by remember(song.id) {
        mutableStateOf(
            if (startInPlaylistPicker) OptionsSubPage.PLAYLIST_PICKER else OptionsSubPage.MAIN,
        )
    }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelSheetDrag",
    )

    LaunchedEffect(expanded) {
        if (!expanded) {
            dragOffsetPx = 0f
            subPage = OptionsSubPage.MAIN
        }
    }
    LaunchedEffect(expanded, startInPlaylistPicker) {
        if (expanded && startInPlaylistPicker) {
            subPage = OptionsSubPage.PLAYLIST_PICKER
            onInitialRouteConsumed()
        }
    }

    BackHandler(enabled = expanded) {
        if (subPage != OptionsSubPage.MAIN) {
            subPage = OptionsSubPage.MAIN
        } else {
            onDismiss()
        }
    }

    val albumLabel = remember(providerTrack?.album, song.album) {
        providerTrack?.album?.takeIf { it.isValidAlbumLabel() }
            ?: song.album.takeIf { it.isValidAlbumLabel() }
    }
    val artistLabel = remember(providerTrack?.artist, song.displayArtist) {
        providerTrack?.artist?.takeIf { it.isNotBlank() }
            ?: song.displayArtist.takeIf { it.isNotBlank() }
    }
    val isYtMusic = providerTrack?.providerId == "ytmusic"

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Scrim de fondo
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .pointerInput(expanded) {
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
                        onClick = onDismiss,
                    ),
            )

            // Sheet inferior estilo Pixel / M3 Expressive
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .animateEnterExit(
                        enter = slideInVertically(
                            animationSpec = spring(
                                dampingRatio = 0.86f,
                                stiffness = 420f,
                            ),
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
                    // Drag handle + encabezado con portada o botón Atrás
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
                            if (subPage != OptionsSubPage.MAIN) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(scheme.surfaceContainerHigh)
                                        .clickable { subPage = OptionsSubPage.MAIN },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = LioraIcons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Volver",
                                        tint = scheme.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(scheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (artwork != null) {
                                        Image(
                                            bitmap = artwork,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = LioraIcons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.width(14.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when (subPage) {
                                        OptionsSubPage.MAIN -> song.title
                                        OptionsSubPage.PLAYLIST_PICKER -> "Agregar a playlist"
                                        OptionsSubPage.SLEEP_TIMER -> "Temporizador de apagado"
                                        OptionsSubPage.SONG_INFO -> "Información de la canción"
                                        OptionsSubPage.LYRIC_SYNC -> "Sincronización de letra"
                                        OptionsSubPage.AUTOMIX -> "AutoMix"
                                    },
                                    color = scheme.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when (subPage) {
                                        OptionsSubPage.MAIN -> artistLabel ?: "Canción"
                                        else -> song.title
                                    },
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    AnimatedContent(
                        targetState = subPage,
                        transitionSpec = {
                            fadeIn(tween(170)) togetherWith fadeOut(tween(130))
                        },
                        label = "pixelSheetSubPage",
                    ) { page ->
                        when (page) {
                            OptionsSubPage.MAIN -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 460.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    // 1. Fila de acciones rápidas tipo Pixel
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        PixelQuickActionCard(
                                            icon = if (youtubeTrackLiked) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
                                            label = "Me gusta",
                                            active = youtubeTrackLiked,
                                            enabled = canLikeYoutubeTrack && !youtubeLikeBusy,
                                            onClick = onLikeYoutubeTrack,
                                        )
                                        PixelQuickActionCard(
                                            icon = if (videoMode) LioraIcons.Rounded.MusicNote else LioraIcons.Rounded.OndemandVideo,
                                            label = if (videoMode) "Audio" else "Vídeo",
                                            active = videoMode,
                                            onClick = {
                                                onDismiss()
                                                onSwitchToVideo()
                                            },
                                        )
                                        PixelQuickActionCard(
                                            icon = LioraIcons.Rounded.Download,
                                            label = "Descargar",
                                            active = false,
                                            enabled = providerTrack != null,
                                            onClick = {
                                                onDismiss()
                                                onDownloadSong()
                                            },
                                        )
                                    }

                                    // 2. Grupo Biblioteca y Cola
                                    val libraryAndQueueItems = buildList {
                                        add(
                                            PixelMenuItemData(
                                                icon = LioraIcons.AutoMirrored.Rounded.PlaylistAdd,
                                                label = "Agregar a playlist",
                                                onClick = { subPage = OptionsSubPage.PLAYLIST_PICKER },
                                            ),
                                        )
                                        if (isYtMusic) {
                                            add(
                                                PixelMenuItemData(
                                                    icon = LioraIcons.Rounded.Radio,
                                                    label = "Iniciar radio",
                                                    onClick = {
                                                        onDismiss()
                                                        onStartRadio()
                                                    },
                                                ),
                                            )
                                        }
                                        add(
                                            PixelMenuItemData(
                                                icon = LioraIcons.Rounded.QueuePlayNext,
                                                label = "Reproducir después",
                                                onClick = {
                                                    onDismiss()
                                                    onPlayNext()
                                                },
                                            ),
                                        )
                                        add(
                                            PixelMenuItemData(
                                                icon = LioraIcons.AutoMirrored.Rounded.QueueMusic,
                                                label = "Agregar a la cola",
                                                onClick = {
                                                    onDismiss()
                                                    onAddToQueue()
                                                },
                                            ),
                                        )
                                    }
                                    PixelMenuGroup(items = libraryAndQueueItems)

                                    // 3. Grupo Navegación e Info
                                    val infoItems = buildList {
                                        if (providerTrack != null && !albumLabel.isNullOrBlank()) {
                                            add(
                                                PixelMenuItemData(
                                                    icon = LioraIcons.Rounded.Album,
                                                    label = "Ir al álbum",
                                                    description = albumLabel,
                                                    onClick = {
                                                        onDismiss()
                                                        onOpenAlbum()
                                                    },
                                                ),
                                            )
                                        }
                                        if (!artistLabel.isNullOrBlank()) {
                                            add(
                                                PixelMenuItemData(
                                                    icon = LioraIcons.Rounded.Person,
                                                    label = "Ir al artista",
                                                    description = artistLabel,
                                                    onClick = {
                                                        onDismiss()
                                                        onOpenArtist()
                                                    },
                                                ),
                                            )
                                        }
                                        add(
                                            PixelMenuItemData(
                                                icon = LioraIcons.Rounded.Info,
                                                label = "Información de la canción",
                                                onClick = { subPage = OptionsSubPage.SONG_INFO },
                                            ),
                                        )
                                    }
                                    PixelMenuGroup(items = infoItems)

                                    // 4. Grupo Herramientas de reproducción
                                    val timerStatus = if (sleepTimerRemainingMs > 0L) {
                                        val totalSec = sleepTimerRemainingMs / 1000L
                                        "%d:%02d".format(Locale.ROOT, totalSec / 60L, totalSec % 60L)
                                    } else {
                                        null
                                    }
                                    val utilityItems = buildList {
                                        add(
                                            PixelMenuItemData(
                                                icon = LioraIcons.Rounded.Bedtime,
                                                label = "Temporizador",
                                                value = timerStatus,
                                                onClick = { subPage = OptionsSubPage.SLEEP_TIMER },
                                            ),
                                        )
                                        if (hasLyrics) {
                                            add(
                                                PixelMenuItemData(
                                                    icon = LioraIcons.Rounded.Subtitles,
                                                    label = "Sincronización de letra",
                                                    value = lyricOffsetMs.takeIf { it != 0L }?.let(::formatLyricOffset),
                                                    onClick = { subPage = OptionsSubPage.LYRIC_SYNC },
                                                ),
                                            )
                                        }
                                        if (autoMixInsights != null && autoMixInsights.enabled) {
                                            val cur = listOfNotNull(
                                                autoMixInsights.currentBpm?.let { "$it BPM" },
                                                autoMixInsights.currentCamelot,
                                            ).joinToString(" · ")
                                            val nxt = listOfNotNull(
                                                autoMixInsights.nextBpm?.let { "$it BPM" },
                                                autoMixInsights.nextCamelot,
                                            ).joinToString(" · ")
                                            val desc = listOfNotNull(
                                                cur.takeIf { it.isNotEmpty() },
                                                nxt.takeIf { it.isNotEmpty() }?.let { "→ $it" },
                                            ).joinToString(" ")

                                            add(
                                                PixelMenuItemData(
                                                    icon = LioraIcons.Rounded.Info,
                                                    label = "AutoMix",
                                                    description = desc.ifEmpty { autoMixInsights.strategyName },
                                                    value = autoMixInsights.compatibilityPercent?.let { "$it%" },
                                                    isDestructive = autoMixInsights.unavailableReason != null || !autoMixInsights.isCompatible,
                                                    onClick = { subPage = OptionsSubPage.AUTOMIX },
                                                ),
                                            )
                                        }
                                    }
                                    PixelMenuGroup(items = utilityItems)
                                }
                            }

                            OptionsSubPage.PLAYLIST_PICKER -> {
                                PixelPlaylistPickerContent(
                                    playlists = playlists,
                                    currentPlaylistTrack = currentPlaylistTrack,
                                    onSave = { selectedIds ->
                                        onAddToPlaylists(selectedIds)
                                        onDismiss()
                                    },
                                )
                            }

                            OptionsSubPage.SLEEP_TIMER -> {
                                PixelSleepTimerContent(
                                    remainingMs = sleepTimerRemainingMs,
                                    onSelectMinutes = { mins ->
                                        if (onStartSleepTimer(mins)) onDismiss()
                                    },
                                    onCancelTimer = {
                                        onCancelSleepTimer()
                                        onDismiss()
                                    },
                                )
                            }

                            OptionsSubPage.SONG_INFO -> {
                                PixelSongInfoContent(
                                    song = song,
                                    albumLabel = albumLabel,
                                    artistLabel = artistLabel,
                                    providerTrack = providerTrack,
                                )
                            }

                            OptionsSubPage.LYRIC_SYNC -> {
                                PixelLyricSyncContent(
                                    offsetMs = lyricOffsetMs,
                                    onOffsetChange = { newOffset ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onLyricOffsetChange(newOffset)
                                    },
                                )
                            }

                            OptionsSubPage.AUTOMIX -> {
                                PixelAutoMixContent(insights = autoMixInsights)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PixelAutoMixContent(
    insights: AutoMixManager.AutoMixInsights?,
) {
    val scheme = MaterialTheme.colorScheme
    if (insights == null || !insights.enabled) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(20.dp),
        ) {
            Text("AutoMix está desactivado.", color = scheme.onSurfaceVariant, fontSize = 14.sp)
        }
        return
    }

    val currentMetric = buildList {
        insights.currentBpm?.let { add("$it BPM") }
        insights.currentCamelot?.let { add(it) }
    }.joinToString(" · ").ifEmpty { "—" }

    val nextMetric = buildList {
        insights.nextBpm?.let { add("$it BPM") }
        insights.nextCamelot?.let { add(it) }
    }.joinToString(" · ").ifEmpty { "—" }

    val entries = buildList {
        if (insights.unavailableReason != null) {
            add("Estado" to insights.unavailableReason)
        } else {
            add("Canción actual" to currentMetric)
            add((insights.nextTitle?.let { "Siguiente · $it" } ?: "Siguiente canción") to nextMetric)
            insights.strategyName?.let { add("Estrategia" to it) }
            insights.compatibilityPercent?.let { pct ->
                add("Compatibilidad" to if (insights.isCompatible) "Compatible ($pct%)" else "Incompatible ($pct%)")
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        entries.forEachIndexed { index, (label, value) ->
            val shape = when {
                entries.size == 1 -> RoundedCornerShape(20.dp)
                index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                index == entries.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                else -> RoundedCornerShape(6.dp)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(text = label, fontSize = 12.sp, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            }
        }
    }
}

@Composable
private fun RowScope.PixelQuickActionCard(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val container = if (active) scheme.secondaryContainer else scheme.surfaceContainerHigh
    val content = if (active) scheme.onSecondaryContainer else scheme.onSurface
    val alpha = if (enabled) 1f else 0.42f

    Column(
        modifier = Modifier
            .weight(1f)
            .height(72.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(container)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = content.copy(alpha = alpha),
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = content.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PixelMenuGroup(items: List<PixelMenuItemData>) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items.forEachIndexed { index, item ->
            val shape = when {
                items.size == 1 -> RoundedCornerShape(20.dp)
                index == 0 -> RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = 6.dp,
                    bottomEnd = 6.dp,
                )
                index == items.lastIndex -> RoundedCornerShape(
                    topStart = 6.dp,
                    topEnd = 6.dp,
                    bottomStart = 20.dp,
                    bottomEnd = 20.dp,
                )
                else -> RoundedCornerShape(6.dp)
            }
            val foreground = if (item.isDestructive) scheme.error else scheme.onSurface

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh)
                    .clickable(onClick = item.onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                    tint = if (item.isDestructive) scheme.error else scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.label,
                        color = foreground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.description.isNullOrBlank()) {
                        Text(
                            text = item.description,
                            color = scheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (!item.value.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = item.value,
                        color = scheme.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(scheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun PixelPlaylistPickerContent(
    playlists: List<LioraPlaylist>,
    currentPlaylistTrack: PlaylistTrack?,
    onSave: (Set<String>) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var selectedIds by remember(currentPlaylistTrack?.key, playlists) {
        mutableStateOf(
            playlists
                .filter { currentPlaylistTrack?.let(it::contains) == true }
                .map { it.id }
                .toSet(),
        )
    }
    val newlySelected = selectedIds.any { id ->
        playlists.firstOrNull { it.id == id }
            ?.let { currentPlaylistTrack?.let(it::contains) != true } == true
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        if (playlists.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.surfaceContainerHigh)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Aún no tienes playlists en tu biblioteca.",
                    color = scheme.onSurfaceVariant,
                    fontSize = 14.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(scheme.surfaceContainerHigh),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val alreadyThere = currentPlaylistTrack?.let(playlist::contains) == true
                    val checked = alreadyThere || playlist.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !alreadyThere) {
                                selectedIds = if (playlist.id in selectedIds) {
                                    selectedIds - playlist.id
                                } else {
                                    selectedIds + playlist.id
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmartArtwork(
                            source = playlist.coverUrl,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            iconSize = 18.dp,
                            maxSizePx = 128,
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                        ) {
                            Text(
                                text = playlist.title,
                                color = scheme.onSurface.copy(alpha = if (alreadyThere) 0.55f else 1f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (alreadyThere) "Ya agregada" else playlist.subtitle,
                                color = scheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (checked) {
                            Icon(
                                imageVector = LioraIcons.Rounded.Check,
                                contentDescription = null,
                                tint = scheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(if (newlySelected) scheme.primary else scheme.surfaceContainerHigh)
                    .clickable(enabled = newlySelected) { onSave(selectedIds) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Guardar",
                    color = if (newlySelected) scheme.onPrimary else scheme.onSurfaceVariant,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun PixelSleepTimerContent(
    remainingMs: Long,
    onSelectMinutes: (Int) -> Unit,
    onCancelTimer: () -> Unit,
) {
    val presets = remember { listOf(10, 15, 30, 45, 60, 90) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        if (remainingMs > 0L) {
            PixelMenuGroup(
                items = listOf(
                    PixelMenuItemData(
                        icon = LioraIcons.Rounded.Close,
                        label = "Cancelar temporizador",
                        isDestructive = true,
                        onClick = onCancelTimer,
                    ),
                ),
            )
        } else {
            PixelMenuGroup(
                items = presets.map { minutes ->
                    PixelMenuItemData(
                        icon = LioraIcons.Rounded.Bedtime,
                        label = when (minutes) {
                            60 -> "1 hora"
                            90 -> "1 hora 30 min"
                            else -> "$minutes minutos"
                        },
                        onClick = { onSelectMinutes(minutes) },
                    )
                },
            )
        }
    }
}

@Composable
private fun PixelSongInfoContent(
    song: Song,
    albumLabel: String?,
    artistLabel: String?,
    providerTrack: ProviderTrack?,
) {
    val scheme = MaterialTheme.colorScheme
    val entries = buildList {
        add("Artista" to (artistLabel ?: "Desconocido"))
        if (!albumLabel.isNullOrBlank()) {
            add("Álbum" to albumLabel)
        }
        add(
            "Origen" to when (providerTrack?.providerId) {
                "ytmusic" -> "YouTube Music"
                null -> "Almacenamiento local"
                else -> providerTrack.providerId.uppercase()
            },
        )
        add("ID" to (providerTrack?.id ?: song.id.toString()))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        entries.forEachIndexed { index, (label, value) ->
            val shape = when {
                entries.size == 1 -> RoundedCornerShape(20.dp)
                index == 0 -> RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                index == entries.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 20.dp, bottomEnd = 20.dp)
                else -> RoundedCornerShape(6.dp)
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(text = label, fontSize = 12.sp, color = scheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scheme.onSurface)
            }
        }
    }
}

@Composable
private fun PixelLyricSyncContent(
    offsetMs: Long,
    onOffsetChange: (Long) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isModified = offsetMs != 0L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh)
                .padding(vertical = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatLyricOffset(offsetMs),
                    color = if (isModified) scheme.primary else scheme.onSurface,
                    style = TextStyle(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Desfase actual",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("-100 ms" to -100L, "+100 ms" to 100L).forEach { (label, delta) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(scheme.secondaryContainer)
                        .clickable { onOffsetChange(offsetMs + delta) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = scheme.onSecondaryContainer,
                        style = TextStyle(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(CircleShape)
                .background(if (isModified) scheme.surfaceContainerHigh else scheme.surfaceContainer)
                .clickable(enabled = isModified) { onOffsetChange(0L) },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.Refresh,
                contentDescription = null,
                tint = if (isModified) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Reiniciar a 0 ms",
                color = if (isModified) scheme.onSurface else scheme.onSurfaceVariant.copy(alpha = 0.45f),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

// ------------------------------------------------------------------ Sub-vistas iOS (Glass / Haze)

@Composable
private fun PlaylistPickerSubView(
    songTitle: String,
    playlists: List<LioraPlaylist>,
    currentPlaylistTrack: PlaylistTrack?,
    palette: GlassMenuPalette,
    onBack: () -> Unit,
    onSave: (Set<String>) -> Unit,
) {
    var selectedIds by remember(currentPlaylistTrack?.key, playlists) {
        mutableStateOf(
            playlists
                .filter { currentPlaylistTrack?.let(it::contains) == true }
                .map { it.id }
                .toSet(),
        )
    }

    val newlySelected = selectedIds.any { id ->
        playlists.firstOrNull { it.id == id }
            ?.let { currentPlaylistTrack?.let(it::contains) != true } == true
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        SubPageHeader(
            title = "Agregar a playlist",
            subtitle = songTitle,
            palette = palette,
            onBack = onBack,
        )
        GlassMenuSeparator(palette)

        if (playlists.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Sin playlists",
                    color = palette.label,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Crea una en Biblioteca y vuelve aquí.",
                    color = palette.secondaryLabel,
                    fontSize = 12.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .padding(horizontal = 8.dp),
            ) {
                items(playlists, key = { it.id }) { playlist ->
                    val alreadyThere = currentPlaylistTrack?.let(playlist::contains) == true
                    val checked = alreadyThere || playlist.id in selectedIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !alreadyThere) {
                                selectedIds = if (playlist.id in selectedIds) {
                                    selectedIds - playlist.id
                                } else {
                                    selectedIds + playlist.id
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmartArtwork(
                            source = playlist.coverUrl,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(9.dp)),
                            iconSize = 18.dp,
                            maxSizePx = 128,
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp),
                        ) {
                            Text(
                                text = playlist.title,
                                color = palette.label.copy(alpha = if (alreadyThere) 0.55f else 0.96f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (alreadyThere) "Ya agregada" else playlist.subtitle,
                                color = palette.secondaryLabel,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (checked) {
                            Icon(
                                imageVector = LioraIcons.Rounded.Check,
                                contentDescription = null,
                                tint = palette.label,
                                modifier = Modifier.size(19.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f)),
                            )
                        }
                    }
                }
            }

            GlassMenuSeparator(palette)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (newlySelected) 0.22f else 0.08f))
                        .clickable(enabled = newlySelected) { onSave(selectedIds) }
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "Guardar",
                        color = Color.White.copy(alpha = if (newlySelected) 1f else 0.38f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SleepTimerSubView(
    remainingMs: Long,
    palette: GlassMenuPalette,
    onBack: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onCancelTimer: () -> Unit,
) {
    val presets = remember { listOf(10, 15, 30, 45, 60, 90) }
    var startError by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SubPageHeader(
            title = "Temporizador",
            subtitle = if (remainingMs > 0L) {
                val sec = remainingMs / 1000L
                "Restante: %d:%02d".format(Locale.ROOT, sec / 60L, sec % 60L)
            } else {
                "Fundido gradual y pausa"
            },
            palette = palette,
            onBack = onBack,
        )
        GlassMenuSeparator(palette)

        if (remainingMs > 0L) {
            GlassMenuRow(
                icon = LioraIcons.Rounded.Close,
                label = "Cancelar temporizador",
                iconTint = MaterialTheme.colorScheme.error,
                labelColor = MaterialTheme.colorScheme.error,
                palette = palette,
                onClick = onCancelTimer,
            )
        } else {
            presets.forEach { minutes ->
                GlassMenuRow(
                    icon = null,
                    label = when (minutes) {
                        60 -> "1 hora"
                        90 -> "1 hora 30 min"
                        else -> "$minutes minutos"
                    },
                    palette = palette,
                    onClick = {
                        onSelectMinutes(minutes)
                        startError = true
                    },
                )
            }
            if (startError) {
                Text(
                    text = "El reproductor aún no está listo.",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun SongInfoSubView(
    song: Song,
    albumLabel: String?,
    artistLabel: String?,
    providerTrack: ProviderTrack?,
    palette: GlassMenuPalette,
    onBack: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SubPageHeader(
            title = "Información",
            subtitle = song.title,
            palette = palette,
            onBack = onBack,
        )
        GlassMenuSeparator(palette)
        InfoLine(label = "Artista", value = artistLabel ?: "Desconocido", palette = palette)
        if (!albumLabel.isNullOrBlank()) {
            InfoLine(label = "Álbum", value = albumLabel, palette = palette)
        }
        InfoLine(
            label = "Origen",
            value = when (providerTrack?.providerId) {
                "ytmusic" -> "YouTube Music"
                null -> "Almacenamiento local"
                else -> providerTrack.providerId.uppercase()
            },
            palette = palette,
        )
        InfoLine(
            label = "ID",
            value = providerTrack?.id ?: song.id.toString(),
            palette = palette,
        )
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    palette: GlassMenuPalette,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = palette.secondaryLabel,
        )
        Text(
            text = value,
            fontSize = 14.sp,
            color = palette.label,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SubPageHeader(
    title: String,
    subtitle: String,
    palette: GlassMenuPalette,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 18.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = LioraIcons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Volver",
                tint = palette.label,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.3).sp,
                color = palette.label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = palette.secondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun GlassMenuSeparator(palette: GlassMenuPalette) {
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
                .background(palette.separator),
        )
    }
}

@Composable
private fun RowScope.GlassQuickActionTile(
    icon: ImageVector,
    label: String,
    palette: GlassMenuPalette,
    tint: Color? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val foreground = if (enabled) palette.label else palette.secondaryLabel

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(if (pressed) palette.pressed else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint ?: foreground,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = foreground,
            fontSize = 12.sp,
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
    icon: ImageVector?,
    palette: GlassMenuPalette,
    onClick: () -> Unit,
    description: String? = null,
    value: String? = null,
    iconTint: Color? = null,
    labelColor: Color? = null,
    valueColor: Color? = null,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val alpha = if (enabled) 1f else 0.4f
    val foreground = labelColor ?: palette.label

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) palette.pressed else Color.Transparent)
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
        Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = (iconTint ?: foreground).let { it.copy(alpha = it.alpha * alpha) },
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = label,
                color = foreground.copy(alpha = foreground.alpha * alpha),
                fontSize = 16.sp,
                lineHeight = 20.sp,
                letterSpacing = (-0.3).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = palette.secondaryLabel.copy(alpha = palette.secondaryLabel.alpha * alpha),
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = value,
                color = (valueColor ?: palette.secondaryLabel).let { it.copy(alpha = it.alpha * alpha) },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

private fun formatLyricOffset(offsetMs: Long): String = when {
    offsetMs > 0L -> "+$offsetMs ms"
    offsetMs < 0L -> "$offsetMs ms"
    else -> "0 ms"
}

@Composable
private fun LyricSyncSubView(
    songTitle: String,
    offsetMs: Long,
    accentColor: Color,
    palette: GlassMenuPalette,
    onBack: () -> Unit,
    onOffsetChange: (Long) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isModified = offsetMs != 0L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
    ) {
        SubPageHeader(
            title = "Sincronización",
            subtitle = songTitle,
            palette = palette,
            onBack = onBack,
        )
        GlassMenuSeparator(palette)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = formatLyricOffset(offsetMs),
                color = if (isModified) accentColor else palette.label,
                style = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Desfase de letra",
                color = palette.secondaryLabel,
                fontSize = 12.sp,
            )
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LyricStepButton(
                label = "-100 ms",
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOffsetChange(offsetMs - 100L)
                },
            )
            LyricStepButton(
                label = "+100 ms",
                palette = palette,
                modifier = Modifier.weight(1f),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOffsetChange(offsetMs + 100L)
                },
            )
        }

        Spacer(Modifier.height(8.dp))

        val resetShape = RoundedCornerShape(14.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .height(40.dp)
                .clip(resetShape)
                .background(
                    if (isModified) Color.White.copy(alpha = 0.12f)
                    else Color.White.copy(alpha = 0.05f),
                )
                .border(0.5.dp, palette.rim, resetShape)
                .clickable(enabled = isModified) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onOffsetChange(0L)
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.Refresh,
                contentDescription = null,
                tint = if (isModified) palette.label else palette.secondaryLabel.copy(alpha = 0.45f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Reiniciar",
                color = if (isModified) palette.label else palette.secondaryLabel.copy(alpha = 0.45f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun LyricStepButton(
    label: String,
    palette: GlassMenuPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.09f))
            .border(0.5.dp, palette.rim, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = palette.label,
            style = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
        )
    }
}

private fun String.isValidAlbumLabel(): Boolean {
    val value = trim()
    return value.length > 1 && value.lowercase() !in setOf(
        "y", "canción", "song", "track", "album", "álbum", "unknown", "desconocido",
    )
}

@Composable
fun LioraLyricsLanguageOverlay(
    expanded: Boolean,
    anchorBoundsInWindow: Rect?,
    onDismiss: () -> Unit,
    backdrop: PrismalBackdrop,
    hazeState: HazeState,
    liquidGlass: Boolean,
    themesEnabled: Boolean,
    songTitle: String,
    hasRomanization: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    translating: Boolean = false,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    if (themesEnabled) {
        PixelLyricsLanguageSheet(
            expanded = expanded,
            onDismiss = onDismiss,
            songTitle = songTitle,
            hasRomanization = hasRomanization,
            showTranslation = showTranslation,
            showRomanization = showRomanization,
            translating = translating,
            onToggleTranslation = onToggleTranslation,
            onToggleRomanization = onToggleRomanization,
            modifier = modifier,
        )
    } else {
        LioraMenuPopover(
            expanded = expanded,
            anchorBoundsInWindow = anchorBoundsInWindow,
            onDismiss = onDismiss,
            backdrop = backdrop,
            hazeState = hazeState,
            liquidGlass = liquidGlass,
            panelWidth = 248.dp,
            alignStart = true,
            modifier = modifier,
        ) {
            val palette = remember { GlassMenuPalette() }
            Column(modifier = Modifier.fillMaxWidth()) {
                GlassMenuRow(
                    icon = LioraIcons.Rounded.Translate,
                    label = "Mostrar traducción",
                    description = if (translating) "Traduciendo..." else null,
                    value = if (showTranslation) "✓" else null,
                    valueColor = accentColor,
                    palette = palette,
                    onClick = {
                        onToggleTranslation()
                        onDismiss()
                    },
                )
                GlassMenuSeparator(palette)
                GlassMenuRow(
                    icon = LioraIcons.Rounded.Subtitles,
                    label = "Mostrar pronunciación",
                    description = if (!hasRomanization) "No disponible" else null,
                    value = if (showRomanization && hasRomanization) "✓" else null,
                    valueColor = accentColor,
                    enabled = hasRomanization,
                    palette = palette,
                    onClick = {
                        onToggleRomanization()
                        onDismiss()
                    },
                )
            }
        }
    }
}

@Composable
private fun PixelLyricsLanguageSheet(
    expanded: Boolean,
    onDismiss: () -> Unit,
    songTitle: String,
    hasRomanization: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    translating: Boolean,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 84.dp.toPx() }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelLyricsLangDrag",
    )

    LaunchedEffect(expanded) {
        if (!expanded) dragOffsetPx = 0f
    }

    BackHandler(enabled = expanded, onBack = onDismiss)

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .pointerInput(expanded) {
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
                        .padding(bottom = 16.dp),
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
                                        if (dragOffsetPx >= dragThresholdPx) onDismiss() else dragOffsetPx = 0f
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
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(scheme.secondaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.Translate,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size(21.dp),
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Idioma de la letra",
                                    color = scheme.onSurface,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = songTitle,
                                    color = scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // Tarjeta 1: Traducción
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 20.dp,
                                        topEnd = 20.dp,
                                        bottomStart = 6.dp,
                                        bottomEnd = 6.dp,
                                    ),
                                )
                                .background(
                                    if (showTranslation) scheme.secondaryContainer
                                    else scheme.surfaceContainerHigh,
                                )
                                .clickable {
                                    onToggleTranslation()
                                    onDismiss()
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.Translate,
                                contentDescription = null,
                                tint = if (showTranslation) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mostrar traducción",
                                    color = if (showTranslation) scheme.onSecondaryContainer else scheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = when {
                                        translating -> "Traduciendo versos..."
                                        showTranslation -> "Activada"
                                        else -> "Traducir letra debajo de cada verso"
                                    },
                                    color = if (showTranslation) {
                                        scheme.onSecondaryContainer.copy(alpha = 0.78f)
                                    } else {
                                        scheme.onSurfaceVariant
                                    },
                                    fontSize = 12.sp,
                                )
                            }
                            if (showTranslation) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.Check,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        // Tarjeta 2: Pronunciación (Romanización)
                        val romAlpha = if (hasRomanization) 1f else 0.45f
                        val romActive = showRomanization && hasRomanization
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(
                                    RoundedCornerShape(
                                        topStart = 6.dp,
                                        topEnd = 6.dp,
                                        bottomStart = 20.dp,
                                        bottomEnd = 20.dp,
                                    ),
                                )
                                .background(
                                    if (romActive) scheme.secondaryContainer
                                    else scheme.surfaceContainerHigh,
                                )
                                .clickable(enabled = hasRomanization) {
                                    onToggleRomanization()
                                    onDismiss()
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.Subtitles,
                                contentDescription = null,
                                tint = (if (romActive) scheme.onSecondaryContainer else scheme.onSurfaceVariant)
                                    .copy(alpha = romAlpha),
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Mostrar pronunciación",
                                    color = (if (romActive) scheme.onSecondaryContainer else scheme.onSurface)
                                        .copy(alpha = romAlpha),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = when {
                                        !hasRomanization -> "No disponible para esta canción"
                                        romActive -> "Activada"
                                        else -> "Romanización fonética"
                                    },
                                    color = (if (romActive) {
                                        scheme.onSecondaryContainer.copy(alpha = 0.78f)
                                    } else {
                                        scheme.onSurfaceVariant
                                    }).copy(alpha = romAlpha),
                                    fontSize = 12.sp,
                                )
                            }
                            if (romActive) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.Check,
                                    contentDescription = null,
                                    tint = scheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
@OptIn(ExperimentalHazeApi::class)
fun Modifier.lioraHazeCircle(
    hazeState: HazeState,
    active: Boolean,
): Modifier = this
    .clip(CircleShape)
    .hazeBlur(
        input = HazeInput.Sources(hazeState),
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
    .background(Color.White.copy(alpha = if (active) 0.26f else 0.17f))
    .border(0.5.dp, Color.White.copy(alpha = 0.24f), CircleShape)