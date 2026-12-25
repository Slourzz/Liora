package com.liora.android.ui.player
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.positionInRoot

import androidx.compose.ui.graphics.asImageBitmap
import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Outline
import android.provider.Settings
import android.util.LruCache
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.LyricsAttribution
import com.liora.android.data.model.Song
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.ui.components.AudioQualityBadgeView
import com.liora.android.ui.components.AudioStreamQualityInfo
import com.liora.android.ui.components.LioraAutoMixIcon
import com.liora.android.ui.components.LioraCrossfadeIcon
import com.liora.android.ui.components.LioraGlassMenu
import com.liora.android.ui.components.LioraGlassMenuItem
import com.liora.android.ui.components.LyricsCreditsSheet
import com.liora.android.ui.components.LyricsOptionsMenu
import com.liora.android.ui.components.LyricsSourceSheet
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.TranslationErrorDialog
import com.liora.android.ui.components.backdrop.highlight.Highlight
import com.liora.android.ui.components.drawLioraGlassMaterial
import com.liora.android.ui.components.lioraMenuAnchor
import com.liora.android.ui.components.prismalButtonPress
import com.liora.android.ui.components.prismalButtonScale
import com.liora.android.ui.components.rememberPrismalButtonPhysics
import com.liora.android.ui.components.rememberSongArtwork
import com.liora.android.ui.components.rememberSongArtworkPlaceholderColor
import androidx.compose.ui.graphics.asAndroidBitmap
import com.liora.android.ui.components.rememberSongArtworkState
import com.liora.android.ui.components.shimmerWhileWorking
import com.liora.android.ui.haptics.Haptics
import com.liora.android.ui.lyrics.lyra.LyraLyricsDisplay
import com.liora.android.ui.lyrics.lyrics.lyra.LyraSingleLinePreview
import com.liora.android.ui.lyrics.lyrics.lyra.renderer.romanizationText
import com.liora.android.ui.player.LyricsShareRequest
import com.liora.android.ui.player.LyricsShareSheet
import com.liora.android.ui.player.SHARE_CARD_CHAR_BUDGET
import com.liora.android.ui.player.rememberLyricsPicker
import com.liora.android.ui.player.toShareableLines
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.liora.android.ui.theme.isDark
import com.liora.android.LioraApplication
import com.liora.android.ui.viewmodel.AutoMixVisualState
import com.liora.android.data.lyrics.LyricsSourceProbe
import com.liora.android.ui.viewmodel.LyricsTranslationState
import com.liora.android.ui.viewmodel.PlaybackProgress
import com.liora.android.ui.viewmodel.QueueUiItem
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.SideEffect
import com.liora.android.data.prefs.CoverTransitionStyle
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.icons.LioraSoftPlayPause
import com.liora.android.ui.icons.LioraSoftSkip
import com.liora.android.ui.icons.LioraTransportIcons
import com.liora.android.ui.icons.LioraUiIcons
import com.liora.android.ui.icons.rememberLioraSkipState


/** Milisegundos que tarda la superficie en pasar de una portada a otra. */
private const val AtmosphereTransitionMs = 650

/**
 * Cada cuánto se vuelve a leer la portada animada para refrescar el fondo.
 */
private const val AnimatedArtworkSampleMs = 3000L
private const val AnimatedArtworkFirstSampleMs = 1200L

/** Lado de la captura: el campo final es de 128, así que 24 sobra. */
private const val AnimatedArtworkSampleSize = 24

/** Cuánto color de la portada pasa al fondo sólido, y entre qué topes. */
private const val SurfaceSaturation = 0.78f
private const val SurfaceSaturationMin = 0.08f
private const val SurfaceSaturationMax = 0.54f

/** Luz adaptativa: profunda en portadas oscuras, luminosa en portadas claras. */
private const val SurfaceLightnessGain = 0.65f
private const val SurfaceLightnessBase = 0.08f
private const val SurfaceLightnessMin = 0.13f
private const val SurfaceLightnessMax = 0.46f

/**
 * Muelle compartido para el panel y la portada: sin rebote y con una respuesta
 * firme pero amortiguada.
 */
internal val PlayerPanelSpec: FiniteAnimationSpec<Float> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 195f,
    visibilityThreshold = 0.0005f,
)

/** Fondo de noche del reproductor; la atmósfera se pinta encima. */
private val PlayerNight = Color(0xFF07070A)

/** Superficie neutra mientras llega el campo de la portada. */
private val AtmosphereFallback = Color(0xFF26252B)

/**
 * Cuánto sube el grupo de detalles —título, artista, barra y controles— para
 * apretarlo contra la portada.
 */
private val PlayerDetailsLift = 30.dp

/** Espera a que los controles terminen de aparecer antes de mover la portada. */
private const val PANEL_CONTROLS_REVEAL_MS = 150L

/**
 * Cuánto se encoge la portada al pausar.
 */
private const val PausedCoverScale = 0.90f

/** Paneles del reproductor, como los de Cloud: portada, letras o cola. */
private enum class PlayerPanel { Artwork, Lyrics, Queue }

/** Preference values are intentionally stable and match BitChord's MAIN/LYRICS/QUEUE. */
private fun playerPanelFromPreference(value: String): PlayerPanel = when (value.uppercase()) {
    "LYRICS" -> PlayerPanel.Lyrics
    "QUEUE" -> PlayerPanel.Queue
    else -> PlayerPanel.Artwork
}

private fun PlayerPanel.toPreferenceValue(): String = when (this) {
    PlayerPanel.Artwork -> "MAIN"
    PlayerPanel.Lyrics -> "LYRICS"
    PlayerPanel.Queue -> "QUEUE"
}

/**
 * Margen de vuelo de la portada: por debajo o por encima de este valor el
 * gesto ya está asentado y no hay nada viajando.
 */
private const val CoverFlightEpsilon = 0.0015f

/** Desde qué punto de su alto la portada empieza a fundirse con el fondo. */
private const val FullBleedFadeStart = 0.50f

/**
 * Máscara de fundido de la portada a sangre. La usan la portada de verdad y la
 * copia que vuela, para que al aterrizar sean idénticas y no haya corte.
 */
private fun fullBleedFadeBrush(strength: Float = 1f): Brush {
    fun a(v: Float) = 1f - (1f - v) * strength.coerceIn(0f, 1f)
    return Brush.verticalGradient(
        0f to Color.Black,
        FullBleedFadeStart to Color.Black,
        0.72f to Color.Black.copy(alpha = a(0.80f)),
        0.88f to Color.Black.copy(alpha = a(0.35f)),
        1f to Color.Black.copy(alpha = a(0f)),
    )
}

/** El radio de las esquinas de la portada en cada uno de sus sitios. */
private val MiniCoverRadius = 5.dp
private val HeroCoverRadius = 14.dp
private val HeaderCoverRadius = 12.dp

/** El botón de idioma de la letra y el aire que deja sobre la barra. */
private val LyricsLanguageButtonSize = 36.dp
private val LyricsLanguageButtonGap = 10.dp

/** Cuánto esperan los controles en las letras antes de retirarse solos. */
private const val LyricsControlsTimeoutMs = 4_000L

/** Cuánto tardan en retirarse los controles sobre el canvas al reproducir. */
private const val CanvasControlsTimeoutMs = 3_000L

private data class CoverRect(
    val pos: Offset,
    val size: Size,
    val radius: Dp,
)

private data class CoverFlight(
    val rect: CoverRect,
    val radius: Dp,
)

private fun coverMorphProgress(t: Float): Float = t.coerceIn(0f, 1f)

private fun lerpCoverRect(a: CoverRect, b: CoverRect, t: Float): CoverRect {
    val progress = coverMorphProgress(t)
    return CoverRect(
        pos = Offset(
            x = a.pos.x + (b.pos.x - a.pos.x) * progress,
            y = a.pos.y + (b.pos.y - a.pos.y) * progress,
        ),
        size = Size(
            width = a.size.width + (b.size.width - a.size.width) * progress,
            height = a.size.height + (b.size.height - a.size.height) * progress,
        ),
        radius = androidx.compose.ui.unit.lerp(a.radius, b.radius, progress),
    )
}

private fun lerpRadius(start: Dp, stop: Dp, fraction: Float): Dp =
    androidx.compose.ui.unit.lerp(start, stop, fraction.coerceIn(0f, 1f))

private fun blendedHeroRect(dock: PlayerDock, bleed: Float, sheetCorrection: Offset): CoverRect {
    val card = dock.heroArtwork
    val banner = dock.fullBleedArtwork
    val cardRect = CoverRect(
        (card?.position ?: Offset.Zero) - sheetCorrection,
        card?.size ?: Size.Zero,
        HeroCoverRadius,
    )
    val bannerRect = CoverRect(
        (banner?.position ?: Offset.Zero) - sheetCorrection,
        banner?.size ?: Size.Zero,
        0.dp,
    )
    val bannerReady = bannerRect.size.width > 0f && bannerRect.size.height > 0f
    val cardReady = cardRect.size.width > 0f && cardRect.size.height > 0f
    return when {
        !bannerReady || bleed <= 0.001f -> cardRect
        !cardReady || bleed >= 0.999f -> bannerRect
        else -> lerpCoverRect(cardRect, bannerRect, bleed)
    }
}

@Composable
private fun Modifier.playerGlass(
    backdrop: PrismalBackdrop,
    shape: Shape,
    surfaceColor: Color,
    rimAlpha: Float = 1f,
): Modifier = drawLioraGlassMaterial(
    backdrop = backdrop,
    shape = shape,
    surfaceColor = surfaceColor,
    chromaticAberration = true,
    depthEffect = true,
    highlight = { Highlight.Default.copy(alpha = rimAlpha) },
    shadow = null,
)

/**
 * Reproductor completo, desplegado desde el mini reproductor.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun LioraFullPlayer(
    song: Song,
    isPlaying: Boolean,
    player: Player? = null,
    playWhenReady: Boolean = isPlaying,
    videoMode: Boolean = false,
    animatedArtworkUrl: String? = null,
    animatedArtworkIsCanvas: Boolean = false,
    incomingAnimatedArtworkUrl: String? = null,
    incomingAnimatedArtworkIsCanvas: Boolean = false,
    progress: PlaybackProgress,
    queue: List<Song>,
    isMixing: Boolean = false,
    mixVisualState: AutoMixVisualState = AutoMixVisualState(),
    upNextQueue: List<QueueUiItem> = emptyList(),
    queueCurrentIndex: Int = -1,
    onPlayUpNext: (String) -> Unit = {},
    onRemoveUpNext: (String) -> Unit = {},
    onMoveUpNext: (String, Int) -> Unit = { _, _ -> },
    onClearUpNext: () -> Unit = {},
    onPlayContextQueueIndex: (Int) -> Unit = {},
    onMoveContextSong: (Long, Int) -> Unit = { _, _ -> },
    onRefreshAutoMixInsights: () -> Unit = {},
    likedSongIds: Set<Long> = emptySet(),
    onToggleSongLike: (Song) -> Unit = {},
    lyrics: List<LyricLine> = emptyList(),
    lyricsLoading: Boolean = false,
    lyricsAttribution: LyricsAttribution? = null,
    lyricsSourceId: String? = null,
    onLyricsSourceChange: (String?) -> Unit = {},
    lyricsSourceProbes: Map<String, LyricsSourceProbe> = emptyMap(),
    onRefreshLyricsSourceAvailability: () -> Unit = {},
    lyricsTranslation: LyricsTranslationState = LyricsTranslationState.Idle,
    translationError: String? = null,
    onDismissTranslationError: () -> Unit = {},
    lyricsTranslationVisible: Boolean = false,
    lyricsEnhancedTranslation: Boolean = false,
    onToggleLyricsTranslation: (Boolean) -> Unit = {},
    lyricsAnimationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,

    canSkipNext: Boolean = true,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    autoMixEnabled: Boolean = false,
    crossfadeSeconds: Int = 0,
    onToggleAutoMix: () -> Unit = {},
    onToggleCrossfade: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    playlists: List<LioraPlaylist> = emptyList(),
    currentPlaylistTrack: PlaylistTrack? = null,
    onAddToPlaylists: (Set<String>) -> Unit = {},
    onLikeYoutubeTrack: () -> Unit = {},
    canLikeYoutubeTrack: Boolean = false,
    youtubeTrackLiked: Boolean = false,
    youtubeLikeBusy: Boolean = false,
    sleepTimerRemainingMs: Long = 0L,
    onStartSleepTimer: (Int) -> Boolean = { false },
    onCancelSleepTimer: () -> Unit = {},
    providerTrack: ProviderTrack? = null,
    playbackContextTitle: String = "Selecciones rápidas",
    onDownloadSong: () -> Unit = {},
    onStartRadio: () -> Unit = {},
    onSwitchToVideo: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    onAddToLikes: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onPlayNext: () -> Unit = {},
    audioQuality: AudioStreamQualityInfo? = null,
    onQualityBadgeClick: (() -> Unit)? = null,
    backgroundStyle: PlayerBackground = PlayerBackground.Kawarp,
    coverTransitionStyle: CoverTransitionStyle = CoverTransitionStyle.Simple,
    dock: PlayerDock,
    sheetTravelPx: Float,
    fullBleedArtwork: Boolean = true,
    onFullBleedArtworkChange: (Boolean) -> Unit = {},
    initialPlayerScreen: String = "MAIN",
    onPlayerScreenChange: (String) -> Unit = {},
    unfold: Animatable<Float, AnimationVector1D>,
    onCoverFlightStateChange: (Boolean) -> Unit = {},
    liquidGlass: Boolean = false,
    themesEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val sheetOffsetPx = { sheetTravelPx * (1f - unfold.value.coerceIn(0f, 1f)) }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnCoverFlightStateChange by rememberUpdatedState(onCoverFlightStateChange)
    val currentOnFullBleedArtworkChange by rememberUpdatedState(onFullBleedArtworkChange)
    val currentOnPlayerScreenChange by rememberUpdatedState(onPlayerScreenChange)

    val effectiveMixing = isMixing || mixVisualState.active
    val rawProgress = (mixVisualState.smartMixBlend?.progress ?: mixVisualState.progress).coerceIn(0f, 1f)
    val mixProgress = if (effectiveMixing) rawProgress else 0f

    val mixBlend = mixVisualState.smartMixBlend
    fun findSongByMediaId(rawId: String?): Song? {
        if (rawId.isNullOrBlank()) return null
        val cleanId = rawId.substringBefore("@").trim()
        if (cleanId.isEmpty()) return null
        return queue.firstOrNull { s ->
            val uri = s.contentUri.toString()
            val art = s.albumArtUri?.toString().orEmpty()
            s.id.toString() == rawId ||
                s.id.toString() == cleanId ||
                (uri.isNotBlank() && (
                    uri == rawId ||
                        uri == cleanId ||
                        uri.endsWith("/$cleanId") ||
                        (cleanId.length >= 8 && uri.contains(cleanId))
                    )) ||
                (cleanId.length >= 8 && art.contains(cleanId))
        }
    }
    val resolvedSongA = findSongByMediaId(mixBlend?.fromMediaId) ?: song
    val candidateBFromId = findSongByMediaId(mixBlend?.toMediaId)
    val resolvedSongB = sequenceOf(
        candidateBFromId,
        mixVisualState.incomingSong,
        queue.getOrNull(queueCurrentIndex + 1),
    ).firstOrNull { it != null && it.id != resolvedSongA.id }
    val mixPairHolder = remember(effectiveMixing) {
        object {
            var pair: Pair<Song, Song?>? = null
        }
    }
    val lockedMixPair = if (effectiveMixing) {
        val current = mixPairHolder.pair
        if (
            current == null ||
            (current.second == null && resolvedSongB != null) ||
            (current.second?.id == current.first.id && resolvedSongB != null)
        ) {
            val next = resolvedSongA to resolvedSongB
            mixPairHolder.pair = next
            next
        } else {
            current
        }
    } else {
        null
    }
    val mixSongA = lockedMixPair?.first ?: resolvedSongA
    val mixSongB = if (effectiveMixing) (lockedMixPair?.second ?: resolvedSongB) else null
    val mixAnimatedUrlsHolder = remember(effectiveMixing) {
        object {
            var initializedA = false
            var songAId: Any? = null
            var urlA: String? = null
            var isCanvasA: Boolean = false
            var songBId: Any? = null
            var urlB: String? = null
            var isCanvasB: Boolean = false
        }
    }
    val nextQueueSongForMix = remember(queue, queueCurrentIndex) {
        queue.getOrNull(queueCurrentIndex + 1)
    }
    val mixAnimatedUrlA = if (effectiveMixing) {
        if (!mixAnimatedUrlsHolder.initializedA || mixAnimatedUrlsHolder.songAId != mixSongA.id) {
            mixAnimatedUrlsHolder.initializedA = true
            mixAnimatedUrlsHolder.songAId = mixSongA.id
            mixAnimatedUrlsHolder.urlA = if (song.id == mixSongA.id) animatedArtworkUrl else null
            mixAnimatedUrlsHolder.isCanvasA = song.id == mixSongA.id && animatedArtworkIsCanvas
        } else if (mixAnimatedUrlsHolder.urlA.isNullOrBlank() && song.id == mixSongA.id && !animatedArtworkUrl.isNullOrBlank()) {
            mixAnimatedUrlsHolder.urlA = animatedArtworkUrl
            mixAnimatedUrlsHolder.isCanvasA = animatedArtworkIsCanvas
        }
        mixAnimatedUrlsHolder.urlA
    } else {
        animatedArtworkUrl
    }
    val mixIsCanvasA = if (effectiveMixing) mixAnimatedUrlsHolder.isCanvasA else animatedArtworkIsCanvas
    val mixAnimatedUrlB = if (effectiveMixing) {
        val targetBId = mixSongB?.id
        if (mixAnimatedUrlsHolder.songBId != targetBId) {
            mixAnimatedUrlsHolder.songBId = targetBId
            when {
                targetBId == null -> {
                    mixAnimatedUrlsHolder.urlB = null
                    mixAnimatedUrlsHolder.isCanvasB = false
                }
                song.id == targetBId -> {
                    mixAnimatedUrlsHolder.urlB = animatedArtworkUrl
                    mixAnimatedUrlsHolder.isCanvasB = animatedArtworkIsCanvas
                }
                nextQueueSongForMix?.id == targetBId -> {
                    mixAnimatedUrlsHolder.urlB = incomingAnimatedArtworkUrl
                    mixAnimatedUrlsHolder.isCanvasB = incomingAnimatedArtworkIsCanvas
                }
                else -> {
                    mixAnimatedUrlsHolder.urlB = null
                    mixAnimatedUrlsHolder.isCanvasB = false
                }
            }
        } else if (mixAnimatedUrlsHolder.urlB.isNullOrBlank() && targetBId != null) {
            when {
                song.id == targetBId && !animatedArtworkUrl.isNullOrBlank() -> {
                    mixAnimatedUrlsHolder.urlB = animatedArtworkUrl
                    mixAnimatedUrlsHolder.isCanvasB = animatedArtworkIsCanvas
                }
                nextQueueSongForMix?.id == targetBId && !incomingAnimatedArtworkUrl.isNullOrBlank() -> {
                    mixAnimatedUrlsHolder.urlB = incomingAnimatedArtworkUrl
                    mixAnimatedUrlsHolder.isCanvasB = incomingAnimatedArtworkIsCanvas
                }
            }
        }
        mixAnimatedUrlsHolder.urlB
    } else {
        incomingAnimatedArtworkUrl
    }
    val mixIsCanvasB = if (effectiveMixing) mixAnimatedUrlsHolder.isCanvasB else incomingAnimatedArtworkIsCanvas

    LaunchedEffect(effectiveMixing, mixProgress, mixSongB) {
        android.util.Log.i(
            "LioraAutoMixUI",
            "isMixing=$effectiveMixing, progress=$mixProgress, hasSongB=${mixSongB != null}, songBTitle=${mixSongB?.title}"
        )
    }
    LaunchedEffect(effectiveMixing, mixSongA.id, mixSongB?.id, mixBlend?.fromMediaId, mixBlend?.toMediaId) {
        if (effectiveMixing) {
            android.util.Log.i(
                "LioraAutoMixUI",
                "PAIR from=${mixBlend?.fromMediaId} to=${mixBlend?.toMediaId} song=${song.id}:${song.title} " +
                    "A=${mixSongA.id}:${mixSongA.title} aUri=${mixSongA.contentUri} " +
                    "B=${mixSongB?.id}:${mixSongB?.title} bUri=${mixSongB?.contentUri} " +
                    "findB=${candidateBFromId?.id} inc=${mixVisualState.incomingSong?.id}:${mixVisualState.incomingSong?.title} " +
                    "qNext=${queue.getOrNull(queueCurrentIndex + 1)?.let { "${it.id}:${it.title}" }} " +
                    "qSize=${queue.size} qIdx=$queueCurrentIndex",
            )
        }
    }

    val visualAtmosphereSong = if (mixSongB != null && mixProgress >= 0.45f) {
        mixSongB
    } else {
        mixSongA
    }

    // Debe registrarse una sola vez: Prismal compara la lambda por identidad.
    // Frena la captura del fondo para que el cristal lo muestree pocas veces
    // sin limitar la velocidad a la que se mueve el campo.
    val backdropCapture = remember {
        val gate = BackdropCaptureGate(intervalMs = 12L)
        val enabled: () -> Boolean = { gate.shouldCapture() }
        enabled
    }
    val playerBackdrop = rememberPrismalGlassLayer(captureScale = 0.33f)
    val portraitHazeState = rememberHazeState()
    var playerOptionsOpen by remember { mutableStateOf(false) }

    LaunchedEffect(playerOptionsOpen) {
        if (playerOptionsOpen) {
            onRefreshAutoMixInsights()
        }
    }
    var optionsAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val lyricsLanguageMenuState = remember { LyricsLanguageMenuState() }
    var lyricsCreditsSheetOpen by remember { mutableStateOf(false) }
    var lyricsOptionsMenuOpen by remember { mutableStateOf(false) }
    var lyricsOptionsMenuAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    var lyricsSourceSheetOpen by remember { mutableStateOf(false) }
    var lyricsSourceAnchorBounds by remember { mutableStateOf<Rect?>(null) }
    val currentOnRefreshLyricsSources by rememberUpdatedState(onRefreshLyricsSourceAvailability)
    LaunchedEffect(lyricsSourceSheetOpen, song.id) {
        if (lyricsSourceSheetOpen) currentOnRefreshLyricsSources()
    }
    var openPlaylistPickerOnOptions by remember { mutableStateOf(false) }
    var isVideoFullscreen by remember { mutableStateOf(false) }
    var lyricOffsetMs by remember(song.id) { mutableLongStateOf(0L) }
    var activeShareRequest by remember(song.id) { mutableStateOf<LyricsShareRequest?>(null) }
    val overlayOpen = playerOptionsOpen ||
            lyricsCreditsSheetOpen ||
            lyricsOptionsMenuOpen ||
            lyricsSourceSheetOpen ||
            translationError != null ||
            activeShareRequest != null

    LaunchedEffect(videoMode) {
        if (!videoMode) isVideoFullscreen = false
    }

    // Precarga de portadas para la cola con mayor resolución (512) para evitar recargas
    LaunchedEffect(queue, queueCurrentIndex) {
        val nextItems = queue.drop(queueCurrentIndex + 1).take(5)
        for (song in nextItems) {
            // También precargamos el color para evitar parpadeos
            ArtworkRepository.seedColor(context, song)
            ArtworkRepository.displayArtwork(context, song, 512)
        }
    }

    val cover = rememberSongArtwork(song, 512)
    var coverAccentColor by remember(visualAtmosphereSong.id) { mutableStateOf<Color?>(null) }
    LaunchedEffect(visualAtmosphereSong.id) {
        coverAccentColor = ArtworkRepository.seedColor(context, visualAtmosphereSong)
    }

    val heroMeasure = Modifier.onGloballyPositioned { coords ->
        if (coords.size.width > 0) {
            dock.reportHeroArtwork(coords)
        }
    }
    val fullBleedMeasure = Modifier.onGloballyPositioned { coords ->
        if (coords.size.width > 0) {
            dock.reportFullBleedArtwork(coords)
        }
    }

    fun closeWithUnfold(
        initialVelocity: Float = 0f,
        afterClose: (() -> Unit)? = null,
    ) {
        scope.launch {
            unfold.animateTo(
                targetValue = 0f,
                animationSpec = PlayerPanelSpec,
                initialVelocity = initialVelocity,
            )
            currentOnClose()
            afterClose?.invoke()
        }
    }

    var panel by remember(song.id) {
        mutableStateOf(playerPanelFromPreference(initialPlayerScreen))
    }
    var pendingPanel by remember(song.id) {
        mutableStateOf<PlayerPanel?>(null)
    }
    var panelRequestToken by remember(song.id) {
        mutableLongStateOf(0L)
    }
    LaunchedEffect(panel) {
        currentOnPlayerScreenChange(panel.toPreferenceValue())
        // Un cambio de panel externo (p. ej. el fallback de letras) invalida
        // cualquier transición en espera.
        if (pendingPanel != null && pendingPanel != panel) {
            pendingPanel = null
            panelRequestToken += 1L
        }
    }

    LaunchedEffect(lyricsLoading, lyrics.isEmpty()) {
        if (panel == PlayerPanel.Lyrics && lyricsLoading && lyrics.isEmpty()) {
            pendingPanel = null
            panelRequestToken += 1L
            panel = PlayerPanel.Artwork
        }
    }

    val hasRomanization = lyrics.any { it.romanizationText() != null }

    var showRomanization by remember(song.id) {
        mutableStateOf(lyricsEnhancedTranslation && hasRomanization)
    }
    LaunchedEffect(song.id, lyricsEnhancedTranslation, hasRomanization) {
        if (lyricsEnhancedTranslation && hasRomanization) {
            showRomanization = true
        }
    }

    // Reloj unificado para el cambio de panel (1f = Artwork, 0f = Lyrics/Queue)
    val panelMorph = remember { Animatable(if (panel == PlayerPanel.Artwork) 1f else 0f) }
    LaunchedEffect(panel) {
        panelMorph.animateTo(
            targetValue = if (panel == PlayerPanel.Artwork) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.88f,
                stiffness = 380f,
                visibilityThreshold = 0.001f,
            ),
        )
    }

    // Caché de últimas coordenadas válidas para evitar jitter si el header se está midiendo
    var lastValidHeaderBounds by remember { mutableStateOf<DockArtwork?>(null) }
    var lastValidHeroRect by remember { mutableStateOf<CoverRect?>(null) }

    LaunchedEffect(dock.headerArtwork) {
        dock.headerArtwork?.takeIf { it.size.width > 0f && it.size.height > 0f }?.let {
            lastValidHeaderBounds = it
        }
    }

    val headerMeasure = Modifier.onGloballyPositioned { coords ->
        if (coords.size.width > 0 && coords.size.height > 0 && !panelMorph.isRunning) {
            dock.reportHeaderArtwork(coords)
        }
    }

    // Detector de direccion
    var previousQueueIndex by remember { mutableIntStateOf(queueCurrentIndex) }
    val coverTransitionDirection = remember(queueCurrentIndex, song.id) {
        val dir = when {
            queue.size > 1 && previousQueueIndex == queue.lastIndex && queueCurrentIndex == 0 -> 1
            queue.size > 1 && previousQueueIndex == 0 && queueCurrentIndex == queue.lastIndex -> -1
            queueCurrentIndex >= previousQueueIndex -> 1
            else -> -1
        }
        previousQueueIndex = queueCurrentIndex
        dir
    }
    // Umbrales derivados sin recomposición por frame
    val panelIsArtwork = panel == PlayerPanel.Artwork
    val panelMorphInProgress by remember {
        derivedStateOf { panelMorph.value > 0.01f && panelMorph.value < 0.99f }
    }
    val panelSettledAsSecondary by remember {
        derivedStateOf { panelMorph.value <= 0.03f }
    }
    val panelContentAlpha by animateFloatAsState(
        targetValue = if (!panelIsArtwork && panelSettledAsSecondary) 1f else 0f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "panelContentReveal",
    )

    // Crossfade suave del fondo desenfocado cuando se abren Letras o Cola
    val panelBlurBackdropAlpha by animateFloatAsState(
        targetValue = if (panelIsArtwork) 0f else 1f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "panelBlurBackdropAlpha",
    )

    val animatedArtworkActive = !videoMode && !animatedArtworkUrl.isNullOrBlank()
    val fullScreenCanvas = animatedArtworkActive && animatedArtworkIsCanvas
    // Una portada animada (Apple Music) va al modo inmersivo, con la portada
    // agrandada; solo el canvas de Spotify ocupa la pantalla completa con su
    // recorte vertical, y ese caso conserva la preferencia del usuario.
    val wantsFullBleed = fullBleedArtwork || (animatedArtworkActive && !animatedArtworkIsCanvas)
    val effectiveFullBleed = wantsFullBleed && !videoMode
    val fullBleedProgress by animateFloatAsState(
        targetValue = if (wantsFullBleed && !videoMode && panelIsArtwork) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (effectiveFullBleed && panelIsArtwork) 380 else 280,
            easing = FastOutSlowInEasing,
        ),
        label = "portada full-bleed",
    )

    // 1. Referencia estable (no cambia su rect base en mitad de un vuelo)
    val reference by remember(dock) {
        derivedStateOf {
            val card = dock.heroArtwork
            val banner = dock.fullBleedArtwork
            val header = dock.headerArtwork ?: lastValidHeaderBounds
            val rects = listOf(
                CoverRect(card?.position ?: Offset.Zero, card?.size ?: Size.Zero, HeroCoverRadius),
                CoverRect(banner?.position ?: Offset.Zero, banner?.size ?: Size.Zero, 0.dp),
                CoverRect(header?.position ?: Offset.Zero, header?.size ?: Size.Zero, HeaderCoverRadius),
            )
            rects.maxByOrNull { it.size.width * it.size.height } ?: rects.first()
        }
    }

    // 2. Interpolación continua estilo Apple Music sin saltos ni temblor
    val flightState = remember(dock, sheetTravelPx, panel) {
        derivedStateOf {
            val u = dock.openFraction
            val h = panelMorph.value
            val bleed = fullBleedProgress
            val flying = u < 1f - CoverFlightEpsilon
            val morphing = !flying && (panelMorph.isRunning || (h > 0f && h < 1f))

            if (!flying && !morphing) return@derivedStateOf null

            val miniBounds = dock.miniArtwork
            val headerBounds = dock.headerArtwork
                ?.takeIf { it.size.width > 0f && it.size.height > 0f }
                ?: lastValidHeaderBounds

            val sheetCorrection = Offset(0f, sheetOffsetPx())
            val computedHero = blendedHeroRect(dock, bleed, sheetCorrection)
            val hero = if (computedHero.size.width > 0f && computedHero.size.height > 0f) {
                lastValidHeroRect = computedHero
                computedHero
            } else {
                lastValidHeroRect ?: computedHero
            }

            val header = CoverRect(
                pos = (headerBounds?.position ?: Offset.Zero) - sheetCorrection,
                size = headerBounds?.size ?: Size.Zero,
                radius = HeaderCoverRadius,
            )
            val mini = CoverRect(
                pos = miniBounds?.position ?: Offset.Zero,
                size = miniBounds?.size ?: Size.Zero,
                radius = MiniCoverRadius,
            )

            // Destino en el reproductor completo interpolado suavemente según panelMorph (h):
            // si h == 1f es hero, si h == 0f es header, y en medio es su punto exacto.
            val hasValidHeader = headerBounds != null && header.size.width > 0f && header.size.height > 0f
            val hasValidHero = hero.size.width > 0f && hero.size.height > 0f

            when {
                flying -> {
                    val fullTarget = when {
                        hasValidHeader && hasValidHero -> CoverRect(
                            pos = androidx.compose.ui.geometry.lerp(header.pos, hero.pos, h),
                            size = Size(
                                header.size.width + (hero.size.width - header.size.width) * h,
                                header.size.height + (hero.size.height - header.size.height) * h,
                            ),
                            radius = lerpRadius(header.radius, hero.radius, h),
                        )
                        panel == PlayerPanel.Artwork && hasValidHero -> hero
                        hasValidHeader -> header
                        else -> hero
                    }

                    if (miniBounds == null || mini.size.width <= 0f ||
                        mini.size.height <= 0f || fullTarget.size.width <= 0f ||
                        fullTarget.size.height <= 0f
                    ) {
                        null
                    } else {
                        val offset = sheetOffsetPx()
                        val travel = sheetTravelPx.coerceAtLeast(1f)
                        val ride = ((mini.pos.y - fullTarget.pos.y) / travel).coerceIn(0f, 1f)
                        val riddenTarget = fullTarget.copy(
                            pos = fullTarget.pos + Offset(0f, offset * ride),
                        )
                        CoverFlight(
                            rect = lerpCoverRect(mini, riddenTarget, u),
                            radius = lerpRadius(MiniCoverRadius, fullTarget.radius, u),
                        )
                    }
                }

                else -> {
                    if (!hasValidHeader || !hasValidHero) {
                        null
                    } else {
                        CoverFlight(
                            rect = lerpCoverRect(header, hero, h),
                            radius = lerpRadius(header.radius, hero.radius, h),
                        )
                    }
                }
            }
        }
    }

    val copyActive by remember(flightState, cover, reference) {
        derivedStateOf {
            cover != null && reference.size.width > 0f && reference.size.height > 0f &&
                    flightState.value != null
        }
    }
    LaunchedEffect(copyActive) {
        currentOnCoverFlightStateChange(copyActive)
    }

    var lyricsControlsVisible by remember(song.id) { mutableStateOf(true) }
    var lyricsControlsDismissed by remember(song.id) { mutableStateOf(false) }
    var lyricsControlsWakeToken by remember(song.id) { mutableStateOf(0) }
    var artworkControlsVisible by remember(song.id) { mutableStateOf(true) }
    var artworkControlsDismissed by remember(song.id) { mutableStateOf(false) }
    var artworkControlsWakeToken by remember(song.id) { mutableStateOf(0) }
    var queueControlsVisible by remember(song.id) { mutableStateOf(true) }

    LaunchedEffect(
        panel,
        song.id,
        lyricsControlsWakeToken,
        lyricsLoading,
        lyrics.isNotEmpty(),
    ) {
        if (panel == PlayerPanel.Lyrics && lyrics.isNotEmpty() && !lyricsLoading) {
            if (!lyricsControlsDismissed) {
                lyricsControlsVisible = true
                delay(LyricsControlsTimeoutMs)
                lyricsControlsVisible = false
            }
        } else {
            lyricsControlsVisible = true
        }
    }

    val mixIsLandscapeConfig = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val mixLayoutStateHolder = remember(effectiveMixing) {
        object {
            var captured = false
            var wasFullBleedA = false
        }
    }
    if (effectiveMixing && !mixLayoutStateHolder.captured) {
        mixLayoutStateHolder.captured = true
        mixLayoutStateHolder.wasFullBleedA = fullBleedProgress > 0.05f && !mixIsCanvasA
    }
    val mixWasFullBleedA = if (effectiveMixing) mixLayoutStateHolder.wasFullBleedA else false
    val mixIsFullBleedB = !mixIsCanvasB && (fullBleedArtwork || !mixAnimatedUrlB.isNullOrBlank())

    val mixFullScreenBg = !mixIsLandscapeConfig && !videoMode && effectiveMixing && (
        fullScreenCanvas || mixIsCanvasA || mixIsCanvasB || fullBleedProgress > 0.01f || mixWasFullBleedA
    )

    val mixSceneContext = LocalContext.current
    val mixBgCaptureLayer = rememberGraphicsLayer()
    var mixBgSizePx by remember { mutableStateOf(Size.Zero) }
    var mixBgOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var mixKawarpBgBmp by remember { mutableStateOf<Bitmap?>(null) }

    val lastHeroRectHolder = remember {
        object {
            var pos: Offset = Offset.Zero
            var size: Size = Size.Zero
        }
    }
    val currentHeroArtwork = dock.heroArtwork
    if (!mixFullScreenBg && !fullScreenCanvas && fullBleedProgress < 0.05f &&
        dock.openFraction > 0.99f && panelIsArtwork &&
        currentHeroArtwork != null && currentHeroArtwork.size.width > 50f && currentHeroArtwork.size.height > 50f
    ) {
        lastHeroRectHolder.pos = currentHeroArtwork.position
        lastHeroRectHolder.size = currentHeroArtwork.size
    }

    var mixSeedA by remember(mixSongA.id) { mutableStateOf<Color?>(null) }
    LaunchedEffect(mixSongA.id) {
        mixSeedA = ArtworkRepository.seedColor(mixSceneContext, mixSongA)
    }
    var mixPreloadedSeedB by remember(nextQueueSongForMix?.id) { mutableStateOf<Color?>(null) }
    LaunchedEffect(nextQueueSongForMix?.id) {
        val target = nextQueueSongForMix
        mixPreloadedSeedB = if (target != null) ArtworkRepository.seedColor(mixSceneContext, target) else null
    }
    var mixSeedB by remember(mixSongB?.id) { mutableStateOf<Color?>(null) }
    LaunchedEffect(mixSongB?.id) {
        val target = mixSongB
        mixSeedB = if (target != null) ArtworkRepository.seedColor(mixSceneContext, target) else null
    }

    val captureKawarpBg = !mixIsLandscapeConfig && !videoMode &&
        backgroundStyle == PlayerBackground.Kawarp &&
        panelIsArtwork && !fullScreenCanvas && !mixFullScreenBg && fullBleedProgress < 0.05f

    LaunchedEffect(mixFullScreenBg, mixSongA.id, mixIsCanvasA, backgroundStyle) {
        if (mixFullScreenBg && !mixIsCanvasA && backgroundStyle == PlayerBackground.Kawarp &&
            mixBgCaptureLayer.size.width > 0 && mixBgCaptureLayer.size.height > 0
        ) {
            mixKawarpBgBmp = runCatching {
                val raw = mixBgCaptureLayer.toImageBitmap().asAndroidBitmap()
                toSoftwareBitmap(raw)
            }.getOrNull()
        } else if (!mixFullScreenBg) {
            mixKawarpBgBmp = null
        }
    }
    val mixPreloadedCoverB = nextQueueSongForMix?.let { rememberSongArtwork(it, 512) }
    val mixLiveFrameA = rememberAnimatedArtworkFrame(
        url = mixAnimatedUrlA,
        active = !mixIsLandscapeConfig && !videoMode && effectiveMixing && !mixAnimatedUrlA.isNullOrBlank(),
        isPlaying = isPlaying && panelIsArtwork,
        preloadOnly = false,
        isCanvas = mixIsCanvasA,
        sizePx = if (mixFullScreenBg) 720 else 512,
    )
    val mixLiveFrameB = rememberAnimatedArtworkFrame(
        url = mixAnimatedUrlB,
        active = !mixIsLandscapeConfig && !videoMode && effectiveMixing && !mixAnimatedUrlB.isNullOrBlank(),
        isPlaying = isPlaying && panelIsArtwork,
        preloadOnly = !mixIsLandscapeConfig && !videoMode && !effectiveMixing && !mixAnimatedUrlB.isNullOrBlank(),
        isCanvas = mixIsCanvasB,
        sizePx = if (mixFullScreenBg) 720 else 512,
    )

    LaunchedEffect(panel, song.id, fullScreenCanvas, artworkControlsWakeToken, isPlaying) {
        if (panel == PlayerPanel.Artwork && fullScreenCanvas) {
            if (!artworkControlsDismissed) {
                artworkControlsVisible = true
                if (isPlaying) {
                    delay(CanvasControlsTimeoutMs)
                    artworkControlsVisible = false
                }
            }
        } else {
            artworkControlsVisible = true
        }
    }

    val controlsVisible = when (panel) {
        PlayerPanel.Lyrics -> lyricsControlsVisible
        PlayerPanel.Queue -> queueControlsVisible
        PlayerPanel.Artwork -> artworkControlsVisible
    }

    var controlsAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) controlsAppeared = true
    }
    val languageButtonsVisible = controlsVisible || controlsAppeared

    fun toggleLyricsControls() {
        if (panel != PlayerPanel.Lyrics) return
        if (lyricsControlsVisible) {
            lyricsControlsVisible = false
            lyricsControlsDismissed = true
        } else {
            lyricsControlsVisible = true
            lyricsControlsDismissed = false
            lyricsControlsWakeToken += 1
        }
    }

    fun toggleArtworkControls() {
        if (panel != PlayerPanel.Artwork || !fullScreenCanvas) return
        if (artworkControlsVisible) {
            artworkControlsVisible = false
            artworkControlsDismissed = true
        } else {
            artworkControlsVisible = true
            artworkControlsDismissed = false
            artworkControlsWakeToken += 1
        }
    }

    fun setControlsVisible(visible: Boolean) {
        when (panel) {
            PlayerPanel.Lyrics -> {
                lyricsControlsVisible = visible
                lyricsControlsDismissed = !visible
                if (visible) lyricsControlsWakeToken += 1
            }
            PlayerPanel.Artwork -> {
                artworkControlsVisible = visible
                artworkControlsDismissed = !visible
                if (visible && fullScreenCanvas) artworkControlsWakeToken += 1
            }
            PlayerPanel.Queue -> queueControlsVisible = visible
        }
    }

    // Cambio de panel con secuencia limpia: si los controles están ocultos,
    // primero se muestran y se espera a que terminen de aparecer; después se
    // mueve la portada y se cambia el contenido. Así los controles no suben a
    // medias mientras la portada ya está viajando.
    fun requestPanel(target: PlayerPanel) {
        if (target == panel && pendingPanel == null) return
        val token = ++panelRequestToken
        if (controlsVisible) {
            pendingPanel = null
            panel = target
            setControlsVisible(true)
            return
        }
        pendingPanel = target
        setControlsVisible(true)
        scope.launch {
            delay(PANEL_CONTROLS_REVEAL_MS)
            if (token != panelRequestToken || pendingPanel != target) return@launch
            pendingPanel = null
            panel = target
            setControlsVisible(true)
        }
    }

    val lyricsAnimated = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) != 0f
    }

    val requestClose = {
        if (isVideoFullscreen) {
            isVideoFullscreen = false
        } else {
            closeWithUnfold()
        }
    }

    val appIsDark = MaterialTheme.colorScheme.isDark
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = false
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            controller?.isAppearanceLightStatusBars = !appIsDark
            controller?.isAppearanceLightNavigationBars = !appIsDark
        }
    }

    BackHandler { requestClose() }

    var field by remember(visualAtmosphereSong.id) {
        mutableStateOf(AtmosphereFields.cached(visualAtmosphereSong))
    }
    LaunchedEffect(visualAtmosphereSong.id, backgroundStyle) {
        if (backgroundStyle != PlayerBackground.Kawarp) return@LaunchedEffect
        val loaded = AtmosphereFields.load(context, visualAtmosphereSong) ?: return@LaunchedEffect
        if (loaded !== field) field = loaded
    }

    var animatedField by remember(visualAtmosphereSong.id) { mutableStateOf<AtmosphereField?>(null) }
    val dynamicScope = rememberCoroutineScope()
    val latestAnimatedUrl by rememberUpdatedState(animatedArtworkUrl)
    LaunchedEffect(animatedArtworkUrl) {
        // Se mantiene el último frame de canvas conocido hasta que llegue el nuevo para evitar el parpadeo negro.
    }
    val onAnimatedFrame: (Bitmap) -> Unit = { frame ->
        val forUrl = latestAnimatedUrl
        dynamicScope.launch(Dispatchers.IO) {
            val color = ArtworkRepository.colorFor(frame)
            if (color != null && latestAnimatedUrl == forUrl) {
                withContext(Dispatchers.Main) {
                    coverAccentColor = color
                }
            }
            if (backgroundStyle == PlayerBackground.Kawarp) {
                val prepared = runCatching { AtmosphereFields.fromFrame(frame) }
                    .onFailure { frame.recycle() }
                    .getOrNull()
                if (prepared != null && latestAnimatedUrl == forUrl) {
                    withContext(Dispatchers.Main) {
                        animatedField = prepared
                    }
                }
            } else {
                frame.recycle()
            }
        }
    }

    val toggleFullBleedArtwork = {
        if (!videoMode && !animatedArtworkActive && unfold.value >= 0.9985f) {
            currentOnFullBleedArtworkChange(!fullBleedArtwork)
        }
    }

    val contentBackdrop = rememberPrismalGlassLayer()

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()

                    .drawWithContent {
                val open = unfold.value.coerceIn(0f, 1f)
                if (open > 0f) {
                    drawRect(Color.Black.copy(alpha = 0.32f * open))
                }
                drawContent()
            }
            .pointerInput(sheetTravelPx, isVideoFullscreen) {
                if (isVideoFullscreen) return@pointerInput
                coroutineScope {
                    val gestureScope = this
                    val range = sheetTravelPx.coerceAtLeast(1f)
                    val pullFlingVelocityPx = with(density) { 400.dp.toPx() }
                    val touchSlop = viewConfiguration.touchSlop

                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        if (down.position.y < sheetOffsetPx()) {
                            return@awaitEachGesture
                        }

                        val dragUpdates = Channel<Float>(Channel.CONFLATED)
                        var dragUpdateJob: Job? = null
                        val velocityTracker = VelocityTracker()
                        velocityTracker.addPosition(down.uptimeMillis, down.position)
                        var lastPosition = down.position
                        var accumulatedDown = 0f
                        var pulling = false
                        var ended = false
                        var dragUnfoldValue = unfold.value

                        while (!ended) {
                            val event = awaitPointerEvent(PointerEventPass.Final)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) break
                            val delta = change.position - lastPosition
                            lastPosition = change.position
                            velocityTracker.addPosition(change.uptimeMillis, change.position)

                            val verticalDominant = abs(delta.y) > abs(delta.x) * 1.18f
                            var startedNow = false

                            if (!pulling) {
                                if (!change.isConsumed && verticalDominant && delta.y > 0f) {
                                    accumulatedDown += delta.y
                                    if (accumulatedDown >= touchSlop) {
                                        pulling = true
                                        startedNow = true
                                    }
                                } else if (delta.y <= 0f || !verticalDominant || change.isConsumed) {
                                    accumulatedDown = 0f
                                }
                            }

                            if (pulling && !change.isConsumed) {
                                change.consume()
                                val appliedDelta = if (startedNow) accumulatedDown else delta.y
                                dragUnfoldValue =
                                    (dragUnfoldValue - appliedDelta / range).coerceIn(0f, 1f)
                                if (dragUpdateJob == null) {
                                    dragUpdateJob = gestureScope.launch(
                                        start = CoroutineStart.UNDISPATCHED,
                                    ) {
                                        for (value in dragUpdates) {
                                            unfold.snapTo(value)
                                        }
                                    }
                                }
                                dragUpdates.trySend(dragUnfoldValue)
                            }

                            ended = event.changes.none { it.pressed }
                        }

                        dragUpdates.close()

                        if (pulling) {
                            val velocity = velocityTracker.calculateVelocity().y
                            val targetOpen = when {
                                velocity < -pullFlingVelocityPx -> true
                                velocity > pullFlingVelocityPx -> false
                                else -> dragUnfoldValue >= 0.5f
                            }
                            val normalizedVelocity = (-velocity / range).coerceIn(-6f, 6f)
                            val pendingDragJob = dragUpdateJob

                            gestureScope.launch(start = CoroutineStart.UNDISPATCHED) {
                                pendingDragJob?.join()
                                if (targetOpen) {
                                    unfold.animateTo(
                                        targetValue = 1f,
                                        animationSpec = PlayerPanelSpec,
                                        initialVelocity = normalizedVelocity,
                                    )
                                } else {
                                    unfold.animateTo(
                                        targetValue = 0f,
                                        animationSpec = PlayerPanelSpec,
                                        initialVelocity = normalizedVelocity,
                                    )
                                    currentOnClose()
                                }
                            }
                        }
                    }
                }
            },
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .offset { IntOffset(0, sheetOffsetPx().roundToInt()) }
                .graphicsLayer {
                    val lead = 0.30f
                    alpha = ((unfold.value - 0.05f) / lead).coerceIn(0f, 1f)
                }

                    .drawWithContent {
                    val corner = 26.dp.toPx() * (1f - unfold.value)
                    clipPath(
                        Path().apply {
                            addRoundRect(
                                RoundRect(
                                    left = 0f,
                                    top = 0f,
                                    right = size.width,
                                    bottom = size.height,
                                    topLeftCornerRadius = CornerRadius(corner, corner),
                                    topRightCornerRadius = CornerRadius(corner, corner),
                                    bottomRightCornerRadius = CornerRadius.Zero,
                                    bottomLeftCornerRadius = CornerRadius.Zero,
                                ),
                            )
                        },
                    ) {
                        this@drawWithContent.drawContent()
                    }
                }
                .then(
                    if (liquidGlass) {
                        Modifier.prismalGlassLayer(contentBackdrop)
                    } else {
                        Modifier
                    },
                )
                .background(PlayerNight),
        ) {
            val isLandscape = maxWidth > maxHeight
            val isCompactPhoneLandscape = isLandscape && (maxHeight < 480.dp || maxWidth < 680.dp)

            DisposableEffect(isLandscape, isVideoFullscreen) {
                val window = (view.context as? Activity)?.window
                val controller = window?.let { WindowCompat.getInsetsController(it, view) }
                if (isLandscape && !isVideoFullscreen) {
                    controller?.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller?.hide(WindowInsetsCompat.Type.statusBars())
                }
                onDispose {
                    if (isLandscape && !isVideoFullscreen) {
                        controller?.show(WindowInsetsCompat.Type.statusBars())
                    }
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (!isLandscape) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                if (panel == PlayerPanel.Artwork && fullScreenCanvas) {
                                    toggleArtworkControls()
                                } else {
                                    toggleLyricsControls()
                                }
                            },
                    )
                }

                // CAPA DE FONDO + FUENTE DE HAZE PARA EL FROSTED INFERIOR
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            val newSize = Size(coords.size.width.toFloat(), coords.size.height.toFloat())
                            if (newSize.width > 0f && newSize.height > 0f &&
                                (kotlin.math.abs(newSize.width - mixBgSizePx.width) > 1f ||
                                    kotlin.math.abs(newSize.height - mixBgSizePx.height) > 1f)
                            ) {
                                mixBgSizePx = newSize
                            }
                            if (dock.openFraction > 0.99f && !mixFullScreenBg) {
                                val origin = coords.positionInRoot()
                                if (kotlin.math.abs(origin.x - mixBgOriginInRoot.x) > 1f ||
                                    kotlin.math.abs(origin.y - mixBgOriginInRoot.y) > 1f
                                ) {
                                    mixBgOriginInRoot = origin
                                }
                            }
                        }
                        .hazeSource(state = portraitHazeState)
                        .then(
                            if (liquidGlass) {
                                Modifier.prismalGlassLayer(
                                    backdrop = playerBackdrop,
                                    captureEnabled = backdropCapture,
                                )
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                if (captureKawarpBg) {
                                    mixBgCaptureLayer.record {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawLayer(mixBgCaptureLayer)
                                } else {
                                    drawContent()
                                }
                            },
                    ) {
                        Atmosphere(
                            song = mixSongA,
                            nextSong = mixSongB,
                            mixProgress = if (effectiveMixing) mixProgress else null,
                            field = animatedField ?: field,
                            style = backgroundStyle,
                            isPlaying = isPlaying,
                        )
                    }

                    // Crossfade sin hueco negro hacia fondo desenfocado al abrir Letras o Cola
                    if (!isLandscape && panelBlurBackdropAlpha > 0.005f &&
                        backgroundStyle == PlayerBackground.Blurry
                    ) {
                        AtmosphereBlurry(
                            song = visualAtmosphereSong,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = panelBlurBackdropAlpha },
                        )
                    }

                    if (!isLandscape && fullBleedProgress > 0.01f && !fullScreenCanvas) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                                },
                        ) {
                            FullBleedArtwork(
                                song = song,
                                incomingSong = mixSongB,
                                mixProgress = mixProgress,
                                animatedArtworkUrl = animatedArtworkUrl,
                                isPlaying = isPlaying && panelIsArtwork,
                                onAnimatedFrame = if (
                                    isPlaying && panelIsArtwork &&
                                    backgroundStyle == PlayerBackground.Kawarp
                                ) {
                                    onAnimatedFrame
                                } else {
                                    null
                                },
                                progress = fullBleedProgress,
                                onToggle = toggleFullBleedArtwork,
                                artworkModifier = fullBleedMeasure,
                                artworkVisible = { !copyActive && !mixFullScreenBg && !(effectiveMixing && cover != null && reference.size.width > 0f) },
                                coverTransitionStyle = coverTransitionStyle,
                                coverTransitionDirection = coverTransitionDirection,
                            )
                        }
                    }

                    if (isLandscape && animatedArtworkActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                                },
                        ) {
                            LandscapeFullBleedAnimatedArtwork(
                                song = song,
                                incomingSong = mixSongB,
                                mixProgress = mixProgress,
                                animatedArtworkUrl = animatedArtworkUrl,
                                animatedArtworkIsCanvas = animatedArtworkIsCanvas,
                                onAnimatedFrame = if (
                                    isPlaying && backgroundStyle == PlayerBackground.Kawarp
                                ) {
                                    onAnimatedFrame
                                } else {
                                    null
                                },
                            )
                        }
                    }

                    // Canvas vertical: se mantiene montado mientras el panel esté
                    // abierto, aunque el usuario pase a Letras o Cola. Así no se
                    // libera ExoPlayer ni se vuelve a pedir el clip al regresar
                    // a Portada; solo se pausa y se oculta.
                    val keepCanvasMounted = !isLandscape && fullScreenCanvas
                    if (keepCanvasMounted) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val sheetAlpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                                    alpha = if (mixFullScreenBg) 0f else sheetAlpha * panelMorph.value
                                },
                        ) {
                            FullScreenAnimatedCanvas(
                                url = animatedArtworkUrl,
                                isPlaying = isPlaying && panelIsArtwork && !mixFullScreenBg,
                                onSample = if (
                                    isPlaying && panelIsArtwork && !mixFullScreenBg &&
                                    backgroundStyle == PlayerBackground.Kawarp
                                ) {
                                    onAnimatedFrame
                                } else {
                                    null
                                },
                            )
                            // El velo táctil solo existe sobre Portada: en Letras
                            // o Cola no debe interceptar los gestos del panel.
                            if (panelIsArtwork) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) {
                                            toggleArtworkControls()
                                        },
                                )
                            }
                        }
                    }

                    if (!isLandscape && mixFullScreenBg) {
                        val fullCoverA = rememberSongArtwork(mixSongA, 512) ?: cover.takeIf { mixSongA.id == song.id }
                        val fullCoverB = mixSongB?.let { rememberSongArtwork(it, 512) }
                            ?: mixPreloadedCoverB?.takeIf { mixSongB?.id == nextQueueSongForMix?.id }
                        val effectiveMixSeedB = mixSeedB ?: mixPreloadedSeedB?.takeIf { mixSongB?.id == nextQueueSongForMix?.id }

                        val density = LocalDensity.current
                        val sceneOutW = 540
                        val sceneOutH = if (mixBgSizePx.width > 1f && mixBgSizePx.height > 1f) {
                            (sceneOutW * mixBgSizePx.height / mixBgSizePx.width).roundToInt().coerceIn(540, 1440)
                        } else {
                            1170
                        }
                        val screenW = mixBgSizePx.width.takeIf { it > 1f } ?: 1080f
                        val screenH = mixBgSizePx.height.takeIf { it > 1f } ?: (screenW * sceneOutH / sceneOutW.toFloat())
                        val heroRadiusPx = with(density) { HeroCoverRadius.toPx() }
                        val hasCapturedHero = lastHeroRectHolder.size.width > 50f && lastHeroRectHolder.size.height > 50f
                        val heroLeft = if (hasCapturedHero) lastHeroRectHolder.pos.x - mixBgOriginInRoot.x else screenW * 0.095f
                        val heroTop = if (hasCapturedHero) lastHeroRectHolder.pos.y - mixBgOriginInRoot.y else screenH * 0.105f
                        val heroW = if (hasCapturedHero) lastHeroRectHolder.size.width else screenW * 0.81f
                        val heroH = if (hasCapturedHero) lastHeroRectHolder.size.height else heroW

                        val normalSceneA = remember(
                            mixSongA.id,
                            mixIsCanvasA,
                            mixWasFullBleedA,
                            fullCoverA,
                            mixSeedA,
                            backgroundStyle,
                            mixKawarpBgBmp,
                            sceneOutW,
                            sceneOutH,
                            heroLeft,
                            heroTop,
                            heroW,
                            heroH,
                            heroRadiusPx,
                        ) {
                            if (mixIsCanvasA) null
                            else composeNormalPlayerSceneBitmap(
                                outW = sceneOutW,
                                outH = sceneOutH,
                                screenW = screenW,
                                screenH = screenH,
                                cover = fullCoverA,
                                seedColor = mixSeedA,
                                style = backgroundStyle,
                                capturedKawarpBg = mixKawarpBgBmp,
                                heroLeftPx = heroLeft,
                                heroTopPx = heroTop,
                                heroWidthPx = heroW,
                                heroHeightPx = heroH,
                                heroRadiusPx = heroRadiusPx,
                                isFullBleed = mixWasFullBleedA,
                            )
                        }

                        val normalSceneB = remember(
                            mixSongB?.id,
                            mixIsCanvasB,
                            mixIsFullBleedB,
                            fullCoverB,
                            effectiveMixSeedB,
                            backgroundStyle,
                            sceneOutW,
                            sceneOutH,
                            heroLeft,
                            heroTop,
                            heroW,
                            heroH,
                            heroRadiusPx,
                        ) {
                            if (mixSongB == null || mixIsCanvasB) null
                            else composeNormalPlayerSceneBitmap(
                                outW = sceneOutW,
                                outH = sceneOutH,
                                screenW = screenW,
                                screenH = screenH,
                                cover = fullCoverB,
                                seedColor = effectiveMixSeedB,
                                style = backgroundStyle,
                                capturedKawarpBg = null,
                                heroLeftPx = heroLeft,
                                heroTopPx = heroTop,
                                heroWidthPx = heroW,
                                heroHeightPx = heroH,
                                heroRadiusPx = heroRadiusPx,
                                isFullBleed = mixIsFullBleedB,
                            )
                        }

                        val sceneArtA: ImageBitmap? = if (mixIsCanvasA) (mixLiveFrameA ?: fullCoverA) else (normalSceneA ?: fullCoverA)
                        val sceneArtB: ImageBitmap? = if (mixIsCanvasB) (mixLiveFrameB ?: fullCoverB) else (normalSceneB ?: fullCoverB)

                        LaunchedEffect(
                            mixFullScreenBg,
                            mixSongA.id,
                            mixSongB?.id,
                            mixIsCanvasA,
                            mixIsCanvasB,
                            hasCapturedHero,
                            mixKawarpBgBmp != null,
                            mixLiveFrameA != null,
                            mixLiveFrameB != null,
                        ) {
                            android.util.Log.d(
                                "LioraMixDiag",
                                "bgMix songA=${mixSongA.id} songB=${mixSongB?.id} canvasA=$mixIsCanvasA canvasB=$mixIsCanvasB " +
                                    "fullBleedA=$mixWasFullBleedA fullBleedB=$mixIsFullBleedB heroCaptured=$hasCapturedHero " +
                                    "rect=${heroLeft.roundToInt()},${heroTop.roundToInt()},${heroW.roundToInt()}x${heroH.roundToInt()} " +
                                    "kawarpCap=${mixKawarpBgBmp != null} liveA=${mixLiveFrameA != null} liveB=${mixLiveFrameB != null} p=$mixProgress",
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val sheetAlpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                                    alpha = sheetAlpha * panelMorph.value
                                },
                        ) {
                            com.liora.android.ui.components.AutoMixCoverFlow(
                                artworkA = sceneArtA,
                                artworkB = sceneArtB,
                                mixProgress = mixProgress,
                                cornerRadius = 0.dp,
                                showAmbientShadow = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // FROSTED PROGRESSIVE BLUR EN EL DECK INFERIOR (Canvas / Full-Bleed en modo vertical)
                if (!isLandscape && (fullScreenCanvas || fullBleedProgress > 0.05f || mixFullScreenBg)) {
                    val bottomFrostedAlpha by animateFloatAsState(
                        targetValue = if (panelIsArtwork && controlsVisible) {
                            if (fullScreenCanvas || mixFullScreenBg) 1f else fullBleedProgress
                        } else {
                            0f
                        },
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                        label = "bottomFrostedAlpha",
                    )
                    if (bottomFrostedAlpha > 0.01f) {
                        PlayerBottomFrostedBlur(
                            hazeState = portraitHazeState,
                            alpha = bottomFrostedAlpha * (unfold.value / 0.06f).coerceIn(0f, 1f),
                            blurEnabled = !overlayOpen,
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }

                if (isLandscape) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                            }
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        M500LandscapePlayer(

                            song = song,
                            player = player,
                            videoMode = videoMode,
                            animatedArtworkUrl = animatedArtworkUrl,
                            isVideoFullscreen = isVideoFullscreen,
                            onEnterFullscreenVideo = { isVideoFullscreen = true },
                            isPlaying = isPlaying,
                            playWhenReady = playWhenReady,
                            progress = progress,
                            panel = panel,
                            onPanelChange = { target ->
                                pendingPanel = null
                                panelRequestToken += 1L
                                panel = target
                            },
                            queue = queue,
                            upNextQueue = upNextQueue,
                            queueCurrentIndex = queueCurrentIndex,
                            onPlayUpNext = onPlayUpNext,
                            onRemoveUpNext = onRemoveUpNext,
                            onMoveUpNext = onMoveUpNext,
                            onClearUpNext = onClearUpNext,
                            onPlayContextQueueIndex = onPlayContextQueueIndex,
                            lyrics = lyrics,
                            lyricsLoading = lyricsLoading,
                            lyricsAttribution = lyricsAttribution,
                            lyricsTranslation = lyricsTranslation,
                            lyricsTranslationVisible = lyricsTranslationVisible,
                            showRomanization = showRomanization,
                            hasRomanization = hasRomanization,
                            onToggleLyricsTranslation = onToggleLyricsTranslation,
                            onToggleRomanization = { showRomanization = !showRomanization },
                            onOpenCredits = { lyricsCreditsSheetOpen = true },
                            onOpenLyricsOptionsMenu = { bounds ->
                                lyricsOptionsMenuAnchorBounds = bounds
                                lyricsOptionsMenuOpen = true
                            },
                            onOpenLyricsSource = { bounds ->
                                lyricsSourceAnchorBounds = bounds
                                lyricsSourceSheetOpen = true
                            },
                            lyricsAnimated = lyricsAnimated,
                            lyricsAnimationLevel = lyricsAnimationLevel,
                            shuffleEnabled = shuffleEnabled,
                            repeatMode = repeatMode,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onClose = requestClose,
                            onPlayPause = onPlayPause,
                            onPrevious = onPrevious,
                            onNext = onNext,
                            onSeek = onSeek,
                            canLikeYoutubeTrack = canLikeYoutubeTrack,
                            youtubeTrackLiked = youtubeTrackLiked,
                            youtubeLikeBusy = youtubeLikeBusy,
                            onLikeYoutubeTrack = onLikeYoutubeTrack,
                            onOpenOptions = { playerOptionsOpen = true },
                            isMixing = effectiveMixing,
                            incomingSong = mixSongB,
                            mixProgress = mixProgress,
                            playbackContextTitle = playbackContextTitle,
                            providerTrack = providerTrack,
                            compactPhone = isCompactPhoneLandscape,
                            artworkModifier = heroMeasure,
                            artworkVisible = { !copyActive && !(effectiveMixing && cover != null && reference.size.width > 0f) },
                            liquidGlass = liquidGlass,
                            backdrop = playerBackdrop,
                            accentColor = coverAccentColor,
                            onOptionsAnchorChanged = { optionsAnchorBounds = it },
                            lyricOffsetMs = lyricOffsetMs,
                            audioQuality = audioQuality,
                            onQualityBadgeClick = onQualityBadgeClick,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                            }
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    ) {
                        AnimatedVisibility(
                            visible = !fullScreenCanvas || controlsVisible,
                            enter = fadeIn(tween(200)) +
                                    expandVertically(tween(240), expandFrom = Alignment.Top),
                            exit = fadeOut(tween(150)) +
                                    shrinkVertically(tween(220), shrinkTowards = Alignment.Top),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(32.dp)
                                        .height(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.35f)),
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Reproduciendo de ${
                                        playingFromContext(
                                            song,
                                            playbackContextTitle
                                        )
                                    }",
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        AnimatedContent(
                            targetState = panel,
                            transitionSpec = {
                                (
                                        fadeIn(
                                            animationSpec = tween(
                                                durationMillis = 280,
                                                delayMillis = 30,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        ) togetherWith fadeOut(
                                            animationSpec = tween(
                                                durationMillis = 210,
                                                easing = FastOutSlowInEasing,
                                            ),
                                        )
                                        ) using SizeTransform(clip = false)
                            },
                            label = "paneles del reproductor",
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) { selectedPanel ->
                            val syncedPositionMs =
                                (progress.positionMs + lyricOffsetMs).coerceAtLeast(0L)
                            when (selectedPanel) {
                                PlayerPanel.Artwork -> ArtworkPanel(
                                    song = song,
                                    player = player,
                                    videoMode = videoMode,
                                    animatedArtworkUrl = animatedArtworkUrl,
                                    isVideoFullscreen = isVideoFullscreen,
                                    onEnterFullscreenVideo = { isVideoFullscreen = true },
                                    liquidGlass = liquidGlass,
                                    backdrop = playerBackdrop,
                                    hazeState = portraitHazeState,
                                    incomingSong = mixSongB,
                                    isMixing = effectiveMixing,
                                    coverTransitionStyle = coverTransitionStyle,
                                    coverTransitionDirection = coverTransitionDirection,
                                    fullScreenCanvas = fullScreenCanvas || mixFullScreenBg,
                                    mixProgress = mixProgress,
                                    contentProgress = { unfold.value },
                                    fullBleedProgress = fullBleedProgress,
                                    fullBleedArtwork = effectiveFullBleed,
                                    onToggleFullBleedArtwork = toggleFullBleedArtwork,
                                    isPlaying = isPlaying,
                                    artworkModifier = heroMeasure,
                                    artworkVisible = { !copyActive && !mixFullScreenBg && !(effectiveMixing && cover != null && reference.size.width > 0f) },
                                    lyrics = lyrics,
                                    positionMs = syncedPositionMs,
                                    lyricsAnimationsEnabled = lyricsAnimated,
                                    lyricsAnimationLevel = lyricsAnimationLevel,
                                    onOpenLyrics = {
                                        if (!lyricsLoading) {
                                            requestPanel(PlayerPanel.Lyrics)
                                        }
                                    },
                                    onAddToPlaylist = {
                                        openPlaylistPickerOnOptions = true
                                        playerOptionsOpen = true
                                    },
                                    onLikeYoutubeTrack = onLikeYoutubeTrack,
                                    canLikeYoutubeTrack = canLikeYoutubeTrack,
                                    youtubeTrackLiked = youtubeTrackLiked,
                                    youtubeLikeBusy = youtubeLikeBusy,
                                    onOpenOptions = { playerOptionsOpen = true },
                                    onOptionsAnchorChanged = { optionsAnchorBounds = it },
                                )

                                PlayerPanel.Lyrics -> LyricsPanel(
                                    hazeState = portraitHazeState,
                                    themesEnabled = themesEnabled,
                                    song = song,
                                    lyrics = lyrics,
                                    attribution = lyricsAttribution,
                                    loading = lyricsLoading,
                                    positionMs = syncedPositionMs,
                                    isPlaying = isPlaying,
                                    animationsEnabled = lyricsAnimated,
                                    lyricsAnimationLevel = lyricsAnimationLevel,
                                    onSeek = onSeek,
                                    contentProgress = { unfold.value },
                                    bodyRevealAlpha = panelContentAlpha,
                                    onOpenArtwork = { requestPanel(PlayerPanel.Artwork) },
                                    artworkModifier = headerMeasure,
                                    artworkVisible = { !copyActive && !mixFullScreenBg && !(effectiveMixing && cover != null && reference.size.width > 0f) },
                                    player = player,
                                    videoMode = videoMode,
                                    showRomanization = showRomanization,
                                    translationState = lyricsTranslation,
                                    hasRomanization = hasRomanization,
                                    lyricsTranslationVisible = lyricsTranslationVisible,
                                    onToggleLyricsTranslation = onToggleLyricsTranslation,
                                    onToggleRomanization = { showRomanization = !showRomanization },
                                    onScrollDirection = { visible -> setControlsVisible(visible) },
                                    buttonsVisible = languageButtonsVisible,
                                    liquidGlass = liquidGlass,
                                    backdrop = playerBackdrop,
                                    menuState = lyricsLanguageMenuState,
                                    onOpenOptions = { playerOptionsOpen = true },
                                    onOptionsAnchorChanged = { optionsAnchorBounds = it },
                                    onOpenCredits = { lyricsCreditsSheetOpen = true },
                                    onOpenLyricsOptionsMenu = { bounds ->
                                        lyricsOptionsMenuAnchorBounds = bounds
                                        lyricsOptionsMenuOpen = true
                                    },
                                    onOpenLyricsSource = { bounds ->
                                        lyricsSourceAnchorBounds = bounds
                                        lyricsSourceSheetOpen = true
                                    },
                                    onShareLyrics = { activeShareRequest = it },
                                    trackTitle = song.title,
                                    artistName = song.displayArtist,
                                    albumArtBitmap = cover?.asAndroidBitmap(),
                                    accentColorArgb = coverAccentColor?.let { c ->
                                        ((c.alpha * 255f).roundToInt() shl 24) or
                                                ((c.red * 255f).roundToInt() shl 16) or
                                                ((c.green * 255f).roundToInt() shl 8) or
                                                (c.blue * 255f).roundToInt()
                                    } ?: 0xFF1C1C22.toInt(),
                                    backgroundStyle = backgroundStyle,
                                )

                                PlayerPanel.Queue -> QueuePanel(
                                    currentSong = song,
                                    queue = queue,
                                    upNextQueue = upNextQueue,
                                    queueCurrentIndex = queueCurrentIndex,
                                    onPlayUpNext = onPlayUpNext,
                                    onRemoveUpNext = onRemoveUpNext,
                                    onMoveUpNext = onMoveUpNext,
                                    onClearUpNext = onClearUpNext,
                                    onPlayContextQueueIndex = onPlayContextQueueIndex,
                                    onMoveContextSong = onMoveContextSong,
                                    likedSongIds = likedSongIds,
                                    onToggleSongLike = onToggleSongLike,
                                    shuffleEnabled = shuffleEnabled,
                                    repeatMode = repeatMode,
                                    contentProgress = { unfold.value },
                                    bodyRevealAlpha = panelContentAlpha,
                                    onToggleShuffle = onToggleShuffle,
                                    onCycleRepeat = onCycleRepeat,
                                    autoMixEnabled = autoMixEnabled,
                                    crossfadeSeconds = crossfadeSeconds,
                                    onToggleAutoMix = onToggleAutoMix,
                                    onToggleCrossfade = onToggleCrossfade,
                                    onScrollDirection = { visible -> setControlsVisible(visible) },
                                    liquidGlass = liquidGlass,
                                    backdrop = playerBackdrop,
                                    hazeState = portraitHazeState,
                                    artworkModifier = headerMeasure,
                                    artworkVisible = { !copyActive && !mixFullScreenBg && !(effectiveMixing && cover != null && reference.size.width > 0f) },
                                    player = player,
                                    videoMode = videoMode,
                                    onLikeSong = if (canLikeYoutubeTrack) onLikeYoutubeTrack else onAddToLikes,
                                    songLiked = youtubeTrackLiked,
                                    onOpenOptions = { playerOptionsOpen = true },
                                    onOptionsAnchorChanged = { optionsAnchorBounds = it },
                                    onOpenArtwork = { requestPanel(PlayerPanel.Artwork) },
                                    accentColor = coverAccentColor,
                                )
                            }
                        }

                        AnimatedVisibility(
                            visible = controlsVisible,
                            enter = expandVertically(
                                animationSpec = tween(170, easing = FastOutSlowInEasing),
                                expandFrom = Alignment.Bottom,
                            ) + fadeIn(
                                animationSpec = tween(
                                    130,
                                    delayMillis = 50,
                                    easing = FastOutSlowInEasing
                                ),
                            ),
                            exit = fadeOut(
                                animationSpec = tween(200, easing = FastOutSlowInEasing),
                            ) + shrinkVertically(
                                animationSpec = tween(
                                    340,
                                    delayMillis = 200,
                                    easing = FastOutSlowInEasing
                                ),
                                shrinkTowards = Alignment.Bottom,
                            ),
                        ) {
                            Column(
                                modifier = Modifier
                                    .offset(y = -PlayerDetailsLift)
                                    .graphicsLayer {
                                        val arrival =
                                            ((unfold.value - 0.30f) / 0.42f).coerceIn(0f, 1f)
                                        alpha = arrival
                                        translationY = (1f - arrival) * 22.dp.toPx()
                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                    },
                            ) {
                                Spacer(Modifier.height(22.dp))
                                PlayerProgressBar(
                                    positionMs = progress.positionMs,
                                    durationMs = progress.durationMs,
                                    onSeek = onSeek,
                                    busy = playWhenReady && !isPlaying,
                                    mixing = effectiveMixing,
                                    audioQuality = audioQuality,
                                    onQualityBadgeClick = onQualityBadgeClick,
                                    accentColor = coverAccentColor,
                                )
                                Spacer(Modifier.height(if (videoMode) 28.dp else 16.dp))
                                TransportControls(
                                    isPlaying = playWhenReady,
                                    onPlayPause = onPlayPause,
                                    onPrevious = onPrevious,
                                    onNext = onNext,
    canSkipNext = canSkipNext,
                                )
                                Spacer(Modifier.height(if (videoMode) 28.dp else 16.dp))
                                PlayerVolumeBar(accentColor = coverAccentColor)
                                Spacer(Modifier.height(if (videoMode) 42.dp else 36.dp))
                                BottomControls(
                                    lyricsOpen = panel == PlayerPanel.Lyrics,
                                    lyricsLoading = lyricsLoading,
                                    lyricsAvailable = lyrics.isNotEmpty(),
                                    queueOpen = panel == PlayerPanel.Queue,
                                    shuffleEnabled = shuffleEnabled,
                                    repeatMode = repeatMode,
                                    onToggleLyrics = {
                                        if (panel == PlayerPanel.Lyrics) {
                                            requestPanel(PlayerPanel.Artwork)
                                        } else {
                                            requestPanel(PlayerPanel.Lyrics)
                                        }
                                    },
                                    onToggleShuffle = onToggleShuffle,
                                    onCycleRepeat = onCycleRepeat,
                                    onToggleQueue = {
                                        if (panel == PlayerPanel.Queue) {
                                            requestPanel(PlayerPanel.Artwork)
                                        } else {
                                            requestPanel(PlayerPanel.Queue)
                                        }
                                    },
                                    liquidGlass = liquidGlass,
                                    backdrop = playerBackdrop,
                                    accentColor = coverAccentColor,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (lyricsOptionsMenuOpen && lyricsAttribution != null) {
            LyricsOptionsMenu(
                expanded = true,
                onDismissRequest = { lyricsOptionsMenuOpen = false },
                anchorBounds = lyricsOptionsMenuAnchorBounds,
                backdrop = contentBackdrop,
                hazeState = portraitHazeState,
                liquidGlass = liquidGlass,
                themesEnabled = themesEnabled,
                currentSourceName = lyricsAttribution.providerName.takeIf { it.isNotBlank() }
                    ?: lyricsAttribution.originName,
                onViewCredits = { lyricsCreditsSheetOpen = true },
                onChangeSource = {
                    lyricsSourceSheetOpen = true
                },
            )
        }

        if (lyricsCreditsSheetOpen && lyricsAttribution != null) {
            LyricsCreditsSheet(
                attribution = lyricsAttribution,
                backdrop = contentBackdrop,
                hazeState = portraitHazeState,
                liquidGlass = liquidGlass,
                themesEnabled = themesEnabled,
                onDismiss = { lyricsCreditsSheetOpen = false },
            )
        }

        if (lyricsSourceSheetOpen) {
            LyricsSourceSheet(
                visible = true,
                selectedSourceId = lyricsSourceId,
                onSelectSource = onLyricsSourceChange,
                backdrop = contentBackdrop,
                onDismiss = { lyricsSourceSheetOpen = false },
                anchorBounds = lyricsSourceAnchorBounds,
                hazeState = portraitHazeState,
                liquidGlass = liquidGlass,
                themesEnabled = themesEnabled,
                accentColor = coverAccentColor ?: MaterialTheme.colorScheme.primary,
                sourceProbes = lyricsSourceProbes,
            )
        }

        translationError?.let { message ->
            TranslationErrorDialog(
                message = message,
                onDismiss = onDismissTranslationError,
                backdrop = contentBackdrop,
            )
        }

        LioraPlayerOptionsOverlay(
            expanded = playerOptionsOpen,
            anchorBoundsInWindow = optionsAnchorBounds,
            onDismiss = { playerOptionsOpen = false },
            backdrop = contentBackdrop,
            hazeState = portraitHazeState,
            liquidGlass = liquidGlass,
            themesEnabled = themesEnabled,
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
            startInPlaylistPicker = openPlaylistPickerOnOptions,
            onInitialRouteConsumed = { openPlaylistPickerOnOptions = false },
            accentColor = coverAccentColor ?: MaterialTheme.colorScheme.primary,
            onDownloadSong = onDownloadSong,
            onStartRadio = onStartRadio,
            onSwitchToVideo = onSwitchToVideo,
            onOpenAlbum = { closeWithUnfold(afterClose = onOpenAlbum) },
            onOpenArtist = { closeWithUnfold(afterClose = onOpenArtist) },
            onAddToQueue = onAddToQueue,
            onPlayNext = onPlayNext,
            hasLyrics = lyrics.isNotEmpty(),
            lyricOffsetMs = lyricOffsetMs,
            onLyricOffsetChange = { lyricOffsetMs = it },
            autoMixInsights = mixVisualState.insights,
            modifier = Modifier.zIndex(50f),
        )
    }
    activeShareRequest?.let { shareReq ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(55f),
        ) {
            LyricsShareSheet(
                request = shareReq,
                backgroundStyle = backgroundStyle,
                backdrop = contentBackdrop,
                hazeState = portraitHazeState,
                liquidGlass = liquidGlass,
                themesEnabled = themesEnabled,
                onDismiss = { activeShareRequest = null },
            )
        }
    }
    LioraLyricsLanguageOverlay(
        expanded = lyricsLanguageMenuState.expanded,
        anchorBoundsInWindow = lyricsLanguageMenuState.anchorBounds,
        onDismiss = { lyricsLanguageMenuState.expanded = false },
        backdrop = contentBackdrop,
        hazeState = portraitHazeState,
        liquidGlass = liquidGlass,
        themesEnabled = themesEnabled,
        songTitle = song.title,
        hasRomanization = lyricsLanguageMenuState.hasRomanization,
        showTranslation = lyricsLanguageMenuState.showTranslation,
        showRomanization = lyricsLanguageMenuState.showRomanization,
        translating = lyricsLanguageMenuState.translating,
        onToggleTranslation = lyricsLanguageMenuState.onToggleTranslation,
        onToggleRomanization = lyricsLanguageMenuState.onToggleRomanization,
        accentColor = coverAccentColor ?: MaterialTheme.colorScheme.primary,
        modifier = Modifier.zIndex(50f),
    )


        if (cover != null && reference.size.width > 0f) {
            val density = LocalDensity.current
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(reference.pos.x.roundToInt(), reference.pos.y.roundToInt())
                    }
                    .size(
                        with(density) { reference.size.width.toDp() },
                        with(density) { reference.size.height.toDp() },
                    )
                    .graphicsLayer {
                        val flight = flightState.value
                        val refW = reference.size.width
                        val refH = reference.size.height
                        if (refW <= 0f || refH <= 0f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        if (flight == null && (!effectiveMixing || mixFullScreenBg)) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val rect: CoverRect = flight?.rect ?: CoverRect(
                            pos = reference.pos,
                            size = reference.size,
                            radius = HeroCoverRadius,
                        )
                        val scale = rect.size.width / refW
                        if (rect.size.width <= 0f || rect.size.height <= 0f || scale <= 0f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val bleedFade = (dock.openFraction * panelMorph.value * fullBleedProgress).coerceIn(0f, 1f)
                        compositingStrategy = if (bleedFade > 0.001f) {
                            CompositingStrategy.Offscreen
                        } else {
                            CompositingStrategy.Auto
                        }
                        alpha = 1f
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = rect.size.height / refH
                        translationX = rect.pos.x - reference.pos.x
                        translationY = rect.pos.y - reference.pos.y
                        val flightArc = kotlin.math.sin(panelMorph.value * Math.PI).toFloat().coerceIn(0f, 1f)
                        val minElevation = 4.dp.toPx()
                        val maxElevation = 18.dp.toPx()
                        shadowElevation = if (effectiveMixing) 0f else minElevation + (maxElevation - minElevation) * panelMorph.value + (6.dp.toPx() * flightArc)
                        val radiusPx = (flight?.radius ?: rect.radius).toPx() / scale.coerceAtLeast(0.05f)
                        shape = RoundedCornerShape(with(density) { radiusPx.toDp() })
                        clip = !effectiveMixing
                    }
                    .zIndex(if (effectiveMixing && !mixFullScreenBg) 60f else 0f)
                    .drawWithContent {
                        drawContent()
                        val t = (dock.openFraction * panelMorph.value * fullBleedProgress).coerceIn(0f, 1f)
                        if (t > 0.001f) {
                            drawRect(
                                brush = fullBleedFadeBrush(t),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                if (effectiveMixing && !mixFullScreenBg) {
                    val coverA = rememberSongArtwork(mixSongA, 512) ?: cover.takeIf { mixSongA.id == song.id }
                    val coverB = mixSongB?.let { rememberSongArtwork(it, 512) }
                        ?: mixPreloadedCoverB?.takeIf { mixSongB?.id == nextQueueSongForMix?.id }

                    LaunchedEffect(
                        effectiveMixing,
                        fullBleedProgress,
                        mixSongA.id,
                        mixSongB?.id,
                        coverB != null,
                        mixLiveFrameA != null,
                        mixLiveFrameB != null,
                        mixAnimatedUrlA,
                        mixAnimatedUrlB,
                    ) {
                        android.util.Log.d(
                            "LioraMixDiag",
                            "ui fullBleed=$fullBleedProgress songA=${mixSongA.id} songB=${mixSongB?.id} " +
                                "urlA=${!mixAnimatedUrlA.isNullOrBlank()} urlB=${!mixAnimatedUrlB.isNullOrBlank()} " +
                                "hasCoverB=${coverB != null} hasLiveA=${mixLiveFrameA != null} hasLiveB=${mixLiveFrameB != null} p=$mixProgress",
                        )
                    }
                    com.liora.android.ui.components.AutoMixCoverFlow(
                        artworkA = mixLiveFrameA ?: coverA,
                        artworkB = mixLiveFrameB ?: coverB,
                        mixProgress = mixProgress,
                        cornerRadius = HeroCoverRadius,
                        showAmbientShadow = fullBleedProgress < 0.01f,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Modo pantalla completa horizontal para el vídeo musical.
        if (isVideoFullscreen && videoMode && player != null) {
            FullscreenVideoPlayer(
                song = song,
                player = player,
                isPlaying = playWhenReady,
                progress = progress,
                hasNext = queueCurrentIndex in 0 until queue.lastIndex,
                hasPrevious = queueCurrentIndex > 0,
                liquidGlass = liquidGlass,
                backdrop = playerBackdrop,
                onPlayPause = onPlayPause,
                onPrevious = onPrevious,
                onNext = onNext,
                onSeek = onSeek,
                onExitFullscreen = { isVideoFullscreen = false },
                audioQuality = audioQuality,
                onQualityBadgeClick = onQualityBadgeClick,
            )
        }
    }

/**
 * Cristal esmerilado progresivo (Haze) en la mitad inferior del reproductor vertical.
 * Desenfoca en tiempo real el Canvas vertical o la portada a sangre detrás de los detalles
 * y controles, y congela el blur cuando hay una hoja modal encima.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
private fun PlayerBottomFrostedBlur(
    hazeState: HazeState,
    alpha: Float,
    blurEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val bottomMask = remember {
        Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.16f to Color.Black.copy(alpha = 0.65f),
            0.38f to Color.Black,
            1.00f to Color.Black,
        )
    }

    val blurStyle = HazeBlurStyle {
        blurEnabled(blurEnabled)
        // 48 dp obligaba a muestrear mucho más de lo que el ojo distingue en
        // una zona ya oscurecida; con 30 dp el cristal se ve igual y baja
        // bastante el coste por fotograma.
        blurRadius(30.dp)
        noiseFactor(0f)
        backgroundColor(Color.Black.copy(alpha = 0.28f))
        colorEffects(emptyList())
        progressive(
            HazeProgressive.verticalGradient(
                easing = FastOutSlowInEasing,
                startIntensity = 0.15f,
                endIntensity = 1f,
            ),
        )
        mask(bottomMask)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.66f)
            .clipToBounds()
            .graphicsLayer {
                this.alpha = alpha.coerceIn(0f, 1f)
            }
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = blurStyle,
                performanceMode = HazePerformanceMode.Performance,
                expandLayerBounds = false,
            ),
    )
}

// ------------------------------------------------------------------ atmósfera

@Composable
private fun Atmosphere(
    song: Song,
    field: AtmosphereField?,
    style: PlayerBackground,
    isPlaying: Boolean,
    nextSong: Song? = null,
    mixProgress: Float? = null,
    modifier: Modifier = Modifier,
) {
    when (style) {
        PlayerBackground.Kawarp -> {
            if (field != null) {
                AtmosphereFlow(field = field, isPlaying = isPlaying, modifier = modifier)
            } else {
                AtmosphereSolid(song = song, nextSong = nextSong, mixProgress = mixProgress, modifier = modifier)
            }
        }

        PlayerBackground.Solid ->
            AtmosphereSolid(song = song, nextSong = nextSong, mixProgress = mixProgress, modifier = modifier)

        PlayerBackground.Blurry ->
            AtmosphereBlurry(song = song, modifier = modifier)
    }
}

/**
 * Limita la frecuencia con la que Prismal vuelve a grabar el fondo animado.
 *
 * El campo de Kawarp se redibuja a ~60 pasos, pero la capa que muestrean las
 * superficies de cristal solo necesita refrescarse de vez en cuando: está muy
 * desenfocada y el ojo no distingue un fondo borroso actualizado a 12 pasos de
 * uno a 60. Sin esta puerta, cada paso obligaba a grabar la capa entera y a
 * recomponer el Haze, que era lo que bajaba el fondo a ~10 fps en modo cristal.
 */
private class BackdropCaptureGate(private val intervalMs: Long) {
    private var lastCaptureNanos = 0L

    fun shouldCapture(): Boolean {
        val now = System.nanoTime()
        val interval = intervalMs * 1_000_000L
        if (now - lastCaptureNanos < interval) return false
        lastCaptureNanos = now
        return true
    }
}

@Composable
private fun AtmosphereFlow(
    field: AtmosphereField?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduceMotion = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    val fabric = rememberAtmosphereShader()
    val brush = remember(fabric) { fabric?.let(::ShaderBrush) }
    val moving = isPlaying && !reduceMotion && brush != null

    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var lastFrame = 0L
        var pending = 0L
        while (true) {
            val now = withFrameNanos { it }
            if (lastFrame != 0L) {
                pending += now - lastFrame
                // Se actualiza a ~60 pasos aunque la pantalla vaya a 120 Hz:
                // el campo se mueve despacio y duplicar el coste no se ve.
                if (pending >= AtmosphereStepMs * 1_000_000L) {
                    clock.value += pending / 1_000_000_000f
                    pending = 0L
                }
            }
            lastFrame = now
        }
    }

    var shown by remember { mutableStateOf(field) }
    var leaving by remember { mutableStateOf<AtmosphereField?>(null) }
    val blend = remember { Animatable(1f) }
    LaunchedEffect(field) {
        if (field != null && field !== shown) {
            leaving = shown
            shown = field
            blend.snapTo(0f)
            blend.animateTo(1f, tween(AtmosphereTransitionMs, easing = LinearEasing))
        }
    }

    Canvas(
        modifier = modifier
            .layout { measurable, constraints ->
                val width = (constraints.maxWidth / AtmosphereRenderScale).toInt().coerceAtLeast(1)
                val height = (constraints.maxHeight / AtmosphereRenderScale).toInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                scaleX = AtmosphereRenderScale
                scaleY = AtmosphereRenderScale
                transformOrigin = TransformOrigin(0f, 0f)
                compositingStrategy = CompositingStrategy.Offscreen
            },
    ) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val current = shown
        if (current == null) {
            drawRect(color = AtmosphereFallback)
            return@Canvas
        }

        val previous = leaving ?: current
        if (fabric != null && brush != null) {
            fabric.paintAtmosphere(
                size = size,
                seconds = clock.value,
                blend = blend.value,
                fieldA = previous.shader,
                fieldB = current.shader,
                darken = current.brightness,
            )
            drawRect(brush = brush)
        } else {
            val target = IntSize(width.toInt(), height.toInt())
            if (previous !== current) {
                drawImage(
                    image = previous.image,
                    dstSize = target,
                    filterQuality = FilterQuality.Low,
                )
                drawImage(
                    image = current.image,
                    dstSize = target,
                    alpha = blend.value,
                    filterQuality = FilterQuality.Low,
                )
            } else {
                drawImage(
                    image = current.image,
                    dstSize = target,
                    filterQuality = FilterQuality.Low,
                )
            }
        }

        drawControlShade()
    }
}

@Composable
private fun AtmosphereSolid(
    song: Song,
    nextSong: Song? = null,
    mixProgress: Float? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var seedA by remember(song.id) { mutableStateOf<Color?>(null) }
    var seedB by remember(nextSong?.id) { mutableStateOf<Color?>(null) }

    LaunchedEffect(song.id) {
        seedA = ArtworkRepository.seedColor(context, song)
    }
    LaunchedEffect(nextSong?.id) {
        seedB = if (nextSong != null) ArtworkRepository.seedColor(context, nextSong) else null
    }

    val p = mixProgress?.coerceIn(0f, 1f) ?: 0f
    val targetSurface = if (nextSong != null && seedB != null && p > 0f) {
        val colorA = seedA?.let(::mutedSurface) ?: AtmosphereFallback
        val colorB = mutedSurface(seedB!!)
        lerp(colorA, colorB, p)
    } else {
        seedA?.let(::mutedSurface) ?: AtmosphereFallback
    }

    val surface by animateColorAsState(
        targetValue = targetSurface,
        animationSpec = tween(
            durationMillis = if (p > 0f) 120 else AtmosphereTransitionMs,
            easing = FastOutSlowInEasing,
        ),
        label = "fondo sólido",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val topColor = lerp(surface, Color.White, 0.05f)
        val bottomColor = lerp(surface, Color.Black, 0.24f)
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to topColor,
                0.55f to surface,
                1.0f to bottomColor,
            ),
        )
        drawControlShade()
    }
}

@Composable
private fun AtmosphereBlurry(
    song: Song,
    modifier: Modifier = Modifier,
) {
    val artwork = rememberSongArtwork(song, 512)
    val artworkColor = rememberSongArtworkPlaceholderColor(song)

    Box(modifier = modifier.fillMaxSize().background(artworkColor ?: Color.Black)) {
        if (artwork != null) {
            Image(
                bitmap = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(72.dp)
                    .graphicsLayer {
                        scaleX = 1.25f
                        scaleY = 1.25f
                    },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.38f)),
        )
    }
}

private fun DrawScope.drawControlShade() {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(size.width * 0.68f, size.height * 1.02f),
            radius = size.maxDimension,
        ),
    )
}

private fun mutedSurface(seed: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.RGBToHSL(
        (seed.red * 255f).roundToInt(),
        (seed.green * 255f).roundToInt(),
        (seed.blue * 255f).roundToInt(),
        hsl,
    )
    hsl[1] = (hsl[1] * SurfaceSaturation)
        .coerceIn(SurfaceSaturationMin, SurfaceSaturationMax)
    hsl[2] = (hsl[2] * SurfaceLightnessGain + SurfaceLightnessBase)
        .coerceIn(SurfaceLightnessMin, SurfaceLightnessMax)
    return Color(ColorUtils.HSLToColor(hsl))
}

@Composable
private fun FullBleedArtwork(
    song: Song,
    incomingSong: Song? = null,
    mixProgress: Float = 0f,
    animatedArtworkUrl: String? = null,
    isPlaying: Boolean = true,
    onAnimatedFrame: ((Bitmap) -> Unit)? = null,
    progress: Float,
    onToggle: () -> Unit,
    artworkModifier: Modifier = Modifier,
    artworkVisible: () -> Boolean = { true },
    coverTransitionStyle: CoverTransitionStyle = CoverTransitionStyle.Simple,
    coverTransitionDirection: Int = 1,
    modifier: Modifier = Modifier,
) {
    val artwork = rememberSongArtwork(song, 512)
    val artworkColor = rememberSongArtworkPlaceholderColor(song)
    val incomingArtwork = incomingSong?.let { rememberSongArtwork(it, 512) }
    val haptics = LocalHapticFeedback.current
    val currentOnToggleFullBleed by rememberUpdatedState(onToggle)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        val coverHeight = maxWidth

        if (artwork != null || incomingArtwork != null || animatedArtworkUrl != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverHeight)
                    .clip(RoundedCornerShape(HeroCoverRadius))
                    .then(artworkModifier)
                    .graphicsLayer {
                        alpha = progress * if (artworkVisible()) 1f else 0f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    // La máscara tiene que envolver también el color de relleno:
                    // si solo se aplicara a la imagen, el fondo sólido del
                    // marco acabaría en un borde recto sobre el degradado.

                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = fullBleedFadeBrush(),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .background(artworkColor ?: Color.White.copy(alpha = 0.08f))
                    .pointerInput(animatedArtworkUrl) {
                        if (animatedArtworkUrl.isNullOrBlank()) {
                            detectTapGestures(
                                onLongPress = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnToggleFullBleed()
                                },
                            )
                        }
                    },
            ) {
                val mixingArtwork = false
                val animatedActive = !animatedArtworkUrl.isNullOrBlank() && incomingArtwork == null
                if (mixingArtwork) {
                    if (artwork != null) {
                        Image(
                            bitmap = artwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = (1f - mixProgress * 0.45f).coerceIn(0f, 1f)
                                },
                        )
                    }
                    if (incomingArtwork != null) {
                        Image(
                            bitmap = incomingArtwork,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = mixProgress.coerceIn(0f, 1f) },
                        )
                    }
                } else if (animatedActive) {
                    // Portada animada en modo inmersivo: el vídeo llena la portada
                    // agrandada (no el recorte vertical del canvas de Spotify).
                    AnimatedArtworkSurface(
                        url = animatedArtworkUrl,
                        isPlaying = isPlaying,
                        isCanvas = false,
                        cornerRadius = 0.dp,
                        onSample = onAnimatedFrame,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    // La transición elegida en Ajustes también se aplica a la
                    // portada inmersiva (Simple, Disolver y Página).
                    SongCoverTransition(
                        song = song,
                        transitionStyle = coverTransitionStyle,
                        direction = coverTransitionDirection,
                        modifier = Modifier.fillMaxSize(),
                    ) { targetSong ->
                        val targetArtwork = rememberSongArtwork(targetSong, 512)
                        val targetColor = rememberSongArtworkPlaceholderColor(targetSong)
                        if (targetArtwork != null) {
                            Image(
                                bitmap = targetArtwork,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(targetColor ?: Color.White.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.56f),
                                    modifier = Modifier.size(72.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        val shadeStart = coverHeight * FullBleedFadeStart
        Box(
            modifier = Modifier
                .offset(y = shadeStart)
                .fillMaxWidth()
                .height(maxHeight - shadeStart)
                .graphicsLayer { alpha = progress }
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.14f),
                        1f to Color.Black.copy(alpha = 0.30f),
                    ),
                ),
        )
    }
}

// -------------------------------------------------------------------- portada

@Composable
private fun ArtworkPanel(
    song: Song,
    player: Player? = null,
    videoMode: Boolean = false,
    animatedArtworkUrl: String? = null,
    isVideoFullscreen: Boolean = false,
    onEnterFullscreenVideo: () -> Unit = {},
    liquidGlass: Boolean = false,
    backdrop: PrismalBackdrop,
    hazeState: HazeState? = null,
    incomingSong: Song? = null,
    mixProgress: Float = 0f,
    contentProgress: () -> Float,
    fullBleedProgress: Float,
    fullBleedArtwork: Boolean,
    onToggleFullBleedArtwork: () -> Unit,
    isPlaying: Boolean,
    artworkModifier: Modifier = Modifier,
    artworkVisible: () -> Boolean = { true },
    lyrics: List<LyricLine> = emptyList(),
    positionMs: Long = 0L,
    lyricsAnimationsEnabled: Boolean = true,
    lyricsAnimationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    onOpenLyrics: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onLikeYoutubeTrack: () -> Unit = {},
    canLikeYoutubeTrack: Boolean = false,
    youtubeTrackLiked: Boolean = false,
    youtubeLikeBusy: Boolean = false,
    onOpenOptions: () -> Unit = {},
    isMixing: Boolean = false,
    coverTransitionStyle: CoverTransitionStyle = CoverTransitionStyle.Simple,
    coverTransitionDirection: Int = 1,
    fullScreenCanvas: Boolean = false,
    modifier: Modifier = Modifier,
    onOptionsAnchorChanged: (Rect) -> Unit = {}
) {
    val artwork = rememberSongArtwork(song, 512)
    val artworkColor = rememberSongArtworkPlaceholderColor(song)
    val incomingArtwork = incomingSong?.let { rememberSongArtwork(it, 512) }
    val haptics = LocalHapticFeedback.current
    val currentOnToggleFullBleed by rememberUpdatedState(onToggleFullBleedArtwork)

    val coverScale by animateFloatAsState(
        targetValue = if (!videoMode && !fullBleedArtwork && !isPlaying) PausedCoverScale else 1f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "portada en pausa",
    )

    var videoReady by remember(song.id, videoMode) { mutableStateOf(false) }
    DisposableEffect(player, song.id, videoMode) {
        if (player == null || !videoMode) {
            videoReady = false
            return@DisposableEffect onDispose { }
        }
        // Solo se considera listo cuando ExoPlayer ha decodificado vídeo real
        // (tamaño de vídeo/fotograma). Tener una pista visual seleccionada no
        // basta: una carátula estática seleccionaría una pista de vídeo sin
        // que haya un videoclip que mostrar.
        val alreadyHasVideo = player.videoSize.width > 0 && player.videoSize.height > 0
        if (alreadyHasVideo) {
            videoReady = true
        }
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                videoReady = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoReady = true
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val squareAlpha = 1f - fullBleedProgress.coerceIn(0f, 1f)
        val coverSize = maxWidth
        val detailsReserve = 74.dp
        val coverTop = (((maxHeight - detailsReserve - coverSize) / 2f) - 28.dp)
            .coerceAtLeast(0.dp)

        val mediaWidth by animateDpAsState(
            targetValue = if (videoMode) coverSize else coverSize * coverScale,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
            label = "ancho medio reproductor",
        )
        val mediaHeight by animateDpAsState(
            targetValue = if (videoMode) coverSize * (9f / 16f) else coverSize * coverScale,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
            label = "alto medio reproductor",
        )

        if (!fullScreenCanvas) {
            Box(
                modifier = Modifier
                    .offset(y = coverTop)
                    .size(coverSize),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(width = mediaWidth, height = mediaHeight)
                        .then(artworkModifier)
                        .graphicsLayer {
                            alpha = squareAlpha * if (artworkVisible()) 1f else 0f
                        }
                        .clip(RoundedCornerShape(14.dp))
                        .background(artworkColor ?: Color.White.copy(alpha = 0.08f))
                        .pointerInput(videoMode, animatedArtworkUrl) {
                            if (!videoMode && animatedArtworkUrl.isNullOrBlank()) {
                                detectTapGestures(
                                    onLongPress = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnToggleFullBleed()
                                    },
                                )
                            }
                        },
                ) {
                    val activeMixCrossfade = false

                    if (videoMode && player != null) {
                        VideoPlayerSurface(
                            player = player,
                            active = !isVideoFullscreen,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                        )

                        AnimatedVisibility(
                            visible = !videoReady,
                            enter = fadeIn(tween(150)),
                            exit = fadeOut(tween(260, easing = FastOutSlowInEasing)),
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (artwork != null) {
                                    Image(
                                        bitmap = artwork,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = 0.42f },
                                    )
                                }
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                .clickable(onClick = onEnterFullscreenVideo),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.Fullscreen,
                                contentDescription = "Pantalla completa",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        val outgoingScale = if (activeMixCrossfade) 1f - 0.04f * mixProgress else 1f
                        val outgoingAlpha = if (activeMixCrossfade) 1f - mixProgress else 1f
                        SongCoverTransition(
                            song = song,
                            transitionStyle = if (isMixing || activeMixCrossfade) {
                                CoverTransitionStyle.Simple
                            } else {
                                coverTransitionStyle
                            },
                            direction = coverTransitionDirection,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = outgoingAlpha
                                    scaleX = outgoingScale
                                    scaleY = outgoingScale
                                },
                        ) { targetSong ->
                            val targetArtwork = rememberSongArtwork(targetSong, 512)
                            val targetColor = rememberSongArtworkPlaceholderColor(targetSong)
                            if (targetArtwork != null) {
                                Image(
                                    bitmap = targetArtwork,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(targetColor ?: Color.White.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = LioraIcons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.56f),
                                        modifier = Modifier.size(56.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (!videoMode && activeMixCrossfade) {
                        AnimatedArtworkSurface(
                            url = animatedArtworkUrl,
                            isPlaying = isPlaying,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    if (!videoMode && activeMixCrossfade) {
                        val incomingScale = 0.96f + 0.04f * mixProgress
                        if (incomingArtwork != null) {
                            Image(
                                bitmap = incomingArtwork,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = mixProgress
                                        scaleX = incomingScale
                                        scaleY = incomingScale
                                    },
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = mixProgress
                                        scaleX = incomingScale
                                        scaleY = incomingScale
                                    }
                                    .background(Color.White.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = LioraIcons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.50f),
                                    modifier = Modifier.size(64.dp),
                                )
                            }
                        }
                    }

                    if (!videoMode && !fullScreenCanvas && !activeMixCrossfade &&
                        fullBleedProgress < 0.01f && animatedArtworkUrl != null
                    ) {
                        // Portada animada de Apple Music: se pinta dentro del
                        // marco cuadrado de la carátula, no como canvas.
                        AnimatedArtworkSurface(
                            url = animatedArtworkUrl,
                            isPlaying = isPlaying,
                            isCanvas = false,
                            cornerRadius = 14.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(bottom = PlayerDetailsLift),
        ) {
            if (lyrics.isNotEmpty() && !isMixing) {
                LyraSingleLinePreview(
                    lyrics = lyrics,
                    positionMs = positionMs,
                    isPlaying = isPlaying,
                    animationsEnabled = lyricsAnimationsEnabled,
                    animationLevel = lyricsAnimationLevel,
                    onClick = onOpenLyrics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val arrival = ((contentProgress() - 0.18f) / 0.36f).coerceIn(0f, 1f)
                            alpha = arrival
                            translationY = (1f - arrival) * 28.dp.toPx()
                        },
                )
                Spacer(Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val activeMixText = incomingSong != null && mixProgress > 0f
                val displayedSong = if (activeMixText && mixProgress >= 0.5f) incomingSong!! else song
                val mixTextAlpha = if (!activeMixText) {
                    1f
                } else if (mixProgress < 0.5f) {
                    1f - (mixProgress / 0.5f)
                } else {
                    (mixProgress - 0.5f) / 0.5f
                }
                val mixTextSlideDp = if (!activeMixText) {
                    0f
                } else if (mixProgress < 0.5f) {
                    -6f * (mixProgress / 0.5f)
                } else {
                    6f * (1f - (mixProgress - 0.5f) / 0.5f)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            alpha = mixTextAlpha
                            translationY = mixTextSlideDp.dp.toPx()
                        },
                ) {
                    Text(
                        text = displayedSong.title,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            val arrival = ((contentProgress() - 0.16f) / 0.36f).coerceIn(0f, 1f)
                            alpha = arrival
                            translationY = (1f - arrival) * 26.dp.toPx()
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer {
                            val arrival = ((contentProgress() - 0.20f) / 0.36f).coerceIn(0f, 1f)
                            alpha = arrival
                            translationY = (1f - arrival) * 32.dp.toPx()
                        },
                    ) {
                        Text(
                            text = displayedSong.subtitle,
                            color = Color.White.copy(alpha = 0.60f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (canLikeYoutubeTrack) {
                    PlayerHeaderActionButton(
                        onClick = onLikeYoutubeTrack,
                        enabled = !youtubeLikeBusy,
                        contentDescription = if (youtubeTrackLiked) {
                            "Quitar Me gusta en YouTube Music"
                        } else {
                            "Me gusta en YouTube Music"
                        },
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .graphicsLayer {
                                val arrival = ((contentProgress() - 0.20f) / 0.36f).coerceIn(0f, 1f)
                                alpha = arrival
                                translationY = (1f - arrival) * 30.dp.toPx()
                            },
                    ) {
                        if (youtubeLikeBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(
                                imageVector = if (youtubeTrackLiked) {
                                    LioraUiIcons.HeartFilled
                                } else {
                                    LioraUiIcons.HeartOutline
                                },
                                contentDescription = null,
                                tint = if (youtubeTrackLiked) Color(0xFFFF4D6D) else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                PlayerHeaderActionButton(
                    onClick = onOpenOptions,
                    contentDescription = "Opciones del reproductor",
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    modifier = Modifier
                        .padding(start = if (canLikeYoutubeTrack) 8.dp else 12.dp)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) onOptionsAnchorChanged(coords.boundsInWindow())
                        }
                        .graphicsLayer {
                            val arrival = ((contentProgress() - 0.20f) / 0.36f).coerceIn(0f, 1f)
                            alpha = arrival
                            translationY = (1f - arrival) * 30.dp.toPx()
                        },
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.MoreHoriz,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SongCoverTransition(
    song: Song,
    transitionStyle: CoverTransitionStyle,
    direction: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Song) -> Unit,
) {
    if (transitionStyle == CoverTransitionStyle.Simple) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            content(song)
        }
        return
    }

    val crossfadeEasing = remember {
        androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    }

    AnimatedContent(
        targetState = song,
        contentKey = { it.id },
        contentAlignment = Alignment.Center,
        modifier = modifier,
        transitionSpec = {
            val spec = when (transitionStyle) {
                CoverTransitionStyle.Simple -> {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                }
                CoverTransitionStyle.Crossfade -> {
                    fadeIn(
                        animationSpec = tween(
                            durationMillis = 360,
                            delayMillis = 60,
                            easing = crossfadeEasing,
                        ),
                    ) togetherWith fadeOut(
                        animationSpec = tween(
                            durationMillis = 280,
                            easing = crossfadeEasing,
                        ),
                    )
                }
                CoverTransitionStyle.Slide -> {
                    val dir = if (direction >= 0) 1 else -1
                    // 1. Entrada: espera 90 ms y entra con resorte sin rebote (frenado largo)
                    (
                            fadeIn(
                                animationSpec = tween(durationMillis = 90, delayMillis = 90),
                            ) + slideInHorizontally(
                                animationSpec = androidx.compose.animation.core.spring(
                                    dampingRatio = 1.0f,
                                    stiffness = 240f,
                                ),
                                initialOffsetX = { fullWidth -> (fullWidth * 1.12f * dir).roundToInt() },
                            )
                            ) togetherWith (
                            // 2. Salida: arranca al instante y despeja rápido el centro
                            slideOutHorizontally(
                                animationSpec = androidx.compose.animation.core.spring(
                                    dampingRatio = 1.0f,
                                    stiffness = 360f,
                                ),
                                targetOffsetX = { fullWidth -> (-fullWidth * 1.12f * dir).roundToInt() },
                            )
                            )
                }
            }
            spec using SizeTransform(clip = false)
        },
        label = "songCoverTransition",
    ) { targetSong ->
        content(targetSong)
    }
}

/**
 * Superficie de vídeo a pantalla completa en orientación horizontal con Liquid Glass
 * en tiempo real, FadeBlur en ambos extremos al pausar y gesto pinch-to-zoom tipo YouTube.
 */
@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun FullscreenVideoPlayer(
    song: Song,
    player: Player,
    isPlaying: Boolean,
    progress: PlaybackProgress,
    hasNext: Boolean = true,
    hasPrevious: Boolean = true,
    liquidGlass: Boolean = false,
    backdrop: PrismalBackdrop? = null,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,

    canSkipNext: Boolean = true,
    onSeek: (Long) -> Unit,
    onExitFullscreen: () -> Unit,
    audioQuality: AudioStreamQualityInfo? = null,
    onQualityBadgeClick: (() -> Unit)? = null,
) {
    val view = LocalView.current
    val context = LocalContext.current
    var overlayVisible by remember { mutableStateOf(true) }
    var wakeToken by remember { mutableIntStateOf(0) }
    val artwork = rememberSongArtwork(song, 128)

    var isBuffering by remember(player) {
        mutableStateOf(player.playbackState == Player.STATE_BUFFERING)
    }
    var actualPlayWhenReady by remember(player) {
        mutableStateOf(player.playWhenReady)
    }
    var videoAspectRatio by remember(player, song.id) {
        val size = player.videoSize
        val initialRatio = if (size.width > 0 && size.height > 0) {
            (size.width * size.pixelWidthHeightRatio) / size.height
        } else {
            16f / 9f
        }
        mutableFloatStateOf(initialRatio)
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                actualPlayWhenReady = playWhenReady
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoAspectRatio =
                        (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val isTrulyPaused = !actualPlayWhenReady && !isBuffering

    val videoGlassBackdrop = rememberPrismalGlassLayer(captureScale = 0.25f)
    val videoHazeState = rememberHazeState()

    val controlsBlurAlpha by animateFloatAsState(
        targetValue = if (overlayVisible) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "blur bordes con controles",
    )

    val minimizePhysics = rememberPrismalButtonPhysics()
    val pausePhysics = rememberPrismalButtonPhysics()

    BackHandler { onExitFullscreen() }

    DisposableEffect(Unit) {
        val activity = view.context as? Activity
        val previousOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            activity?.requestedOrientation = previousOrientation
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(overlayVisible, actualPlayWhenReady, isBuffering, wakeToken) {
        if (overlayVisible && actualPlayWhenReady && !isBuffering) {
            delay(3000L)
            overlayVisible = false
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(60f)
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val screenRatio = (maxWidth / maxHeight).coerceAtLeast(0.1f)
        val safeVideoRatio = videoAspectRatio.coerceAtLeast(0.1f)
        val fillScale = if (screenRatio > safeVideoRatio) {
            screenRatio / safeVideoRatio
        } else {
            safeVideoRatio / screenRatio
        }.coerceAtLeast(1.05f)

        var isZoomedFill by remember(song.id) { mutableStateOf(false) }
        var isPinching by remember { mutableStateOf(false) }
        var pinchFactor by remember { mutableFloatStateOf(1f) }

        val targetVideoScale = if (isPinching) {
            val base = if (isZoomedFill) fillScale else 1f
            (base * pinchFactor).coerceIn(0.92f, fillScale * 1.10f)
        } else {
            if (isZoomedFill) fillScale else 1f
        }

        val animatedVideoScale by animateFloatAsState(
            targetValue = targetVideoScale,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
            label = "escala zoom video",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(fillScale) {
                    awaitEachGesture {
                        var cumulativeZoom = 1f
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            if (event.changes.count { it.pressed } >= 2) {
                                isPinching = true
                                val zoomChange = event.calculateZoom()
                                if (zoomChange != 1f) {
                                    cumulativeZoom *= zoomChange
                                    pinchFactor = cumulativeZoom
                                }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })

                        if (isPinching) {
                            val currentScale = (if (isZoomedFill) fillScale else 1f) * pinchFactor
                            val threshold = 1f + (fillScale - 1f) * 0.35f
                            val shouldFill = currentScale >= threshold
                            if (shouldFill != isZoomedFill) {
                                isZoomedFill = shouldFill
                                Haptics.click(context)
                            }
                            isPinching = false
                            pinchFactor = 1f
                        }
                    }
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {
                    overlayVisible = !overlayVisible
                    if (overlayVisible) wakeToken += 1
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(state = videoHazeState)
                    .then(
                        if (liquidGlass) {
                            Modifier.prismalGlassLayer(videoGlassBackdrop)
                        } else {
                            Modifier
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                VideoPlayerSurface(
                    player = player,
                    videoAspectRatio = safeVideoRatio,
                    active = true,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            transformOrigin = TransformOrigin.Center
                            scaleX = animatedVideoScale
                            scaleY = animatedVideoScale
                        },
                )
            }

            if (controlsBlurAlpha > 0.01f) {
                VideoEdgeFadeBlur(
                    hazeState = videoHazeState,
                    alpha = controlsBlurAlpha,
                    isBottom = false,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                VideoEdgeFadeBlur(
                    hazeState = videoHazeState,
                    alpha = controlsBlurAlpha,
                    isBottom = true,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }

            AnimatedVisibility(
                visible = !overlayVisible && isBuffering,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .then(
                            if (liquidGlass) {
                                Modifier.playerGlass(
                                    backdrop = videoGlassBackdrop,
                                    shape = CircleShape,
                                    surfaceColor = Color.White.copy(alpha = 0.16f),
                                )
                            } else {
                                Modifier.background(Color.White.copy(alpha = 0.18f))
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = overlayVisible,
                enter = fadeIn(tween(200)),
                exit = fadeOut(tween(260)),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = if (isTrulyPaused && liquidGlass) {
                                        listOf(
                                            Color.Black.copy(alpha = 0.26f),
                                            Color.Transparent,
                                        )
                                    } else {
                                        listOf(
                                            Color.Black.copy(alpha = 0.80f),
                                            Color.Black.copy(alpha = 0.34f),
                                            Color.Transparent,
                                        )
                                    },
                                ),
                            )
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (artwork != null) {
                            Image(
                                bitmap = artwork,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(6.dp)),
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.displayArtist,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .then(
                                    if (liquidGlass) {
                                        Modifier
                                            .prismalButtonScale(physics = minimizePhysics, pressLift = 2.dp)
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .playerGlass(
                                                backdrop = videoGlassBackdrop,
                                                shape = CircleShape,
                                                surfaceColor = Color.White.copy(alpha = 0.14f),
                                            )
                                            .prismalButtonPress(minimizePhysics)
                                    } else {
                                        Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.18f))
                                    },
                                )
                                .clickable {
                                    Haptics.click(context)
                                    wakeToken += 1
                                    onExitFullscreen()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = LioraIcons.Rounded.FullscreenExit,
                                contentDescription = "Salir de pantalla completa",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DirectionalSkipButton(
                            direction = -1,
                            onClick = {
                                if (hasPrevious) {
                                    wakeToken += 1
                                    onPrevious()
                                }
                            },
                            description = "Anterior",
                            modifier = Modifier.graphicsLayer {
                                alpha = if (hasPrevious) 1f else 0.35f
                            },
                        )

                        Box(
                            modifier = Modifier
                                .then(
                                    if (liquidGlass) {
                                        Modifier
                                            .prismalButtonScale(physics = pausePhysics, pressLift = 3.dp)
                                            .size(74.dp)
                                            .clip(CircleShape)
                                            .playerGlass(
                                                backdrop = videoGlassBackdrop,
                                                shape = CircleShape,
                                                surfaceColor = Color.White.copy(alpha = 0.16f),
                                            )
                                            .prismalButtonPress(pausePhysics)
                                    } else {
                                        Modifier
                                            .size(74.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.18f))
                                    },
                                )
                                .clickable {
                                    Haptics.click(context)
                                    wakeToken += 1
                                    onPlayPause()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Crossfade(
                                targetState = isBuffering,
                                animationSpec = tween(durationMillis = 180),
                                label = "estado carga pausa",
                            ) { buffering ->
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (buffering) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    } else {
                                        LioraSoftPlayPause(
                                            isPlaying = actualPlayWhenReady,
                                            size = 54.dp,
                                            tint = Color.White,
                                        )
                                    }
                                }
                            }
                        }

                        DirectionalSkipButton(
                            direction = 1,
                            onClick = {
                                if (hasNext) {
                                    wakeToken += 1
                                    onNext()
                                }
                            },
                            description = "Siguiente",
                            modifier = Modifier.graphicsLayer {
                                alpha = if (hasNext) 1f else 0.35f
                            },
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = if (isTrulyPaused && liquidGlass) {
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.26f),
                                        )
                                    } else {
                                        listOf(
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.34f),
                                            Color.Black.copy(alpha = 0.80f),
                                        )
                                    },
                                ),
                            )
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                    ) {
                        PlayerProgressBar(
                            positionMs = progress.positionMs,
                            durationMs = progress.durationMs,
                            onSeek = {
                                wakeToken += 1
                                onSeek(it)
                            },
                            busy = isBuffering,
                            audioQuality = audioQuality,
                            onQualityBadgeClick = onQualityBadgeClick,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun VideoEdgeFadeBlur(
    hazeState: HazeState,
    alpha: Float,
    isBottom: Boolean,
    modifier: Modifier = Modifier,
) {
    val edgeMask = remember(isBottom) {
        Brush.verticalGradient(
            colorStops = Array(9) { index ->
                val t = index / 8f
                if (isBottom) {
                    t to Color.Black.copy(alpha = EaseInOut.transform(t))
                } else {
                    t to Color.Black.copy(alpha = 1f - EaseInOut.transform(t))
                }
            },
        )
    }

    val blurStyle = HazeBlurStyle {
        blurEnabled(true)
        blurRadius(22.dp)
        noiseFactor(0f)
        backgroundColor(Color.Transparent)
        colorEffects(emptyList())
        progressive(
            HazeProgressive.verticalGradient(
                easing = EaseInOut,
                startIntensity = if (isBottom) 0f else 1f,
                endIntensity = if (isBottom) 1f else 0f,
            ),
        )
        mask(edgeMask)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .clipToBounds()
            .graphicsLayer {
                this.alpha = alpha.coerceIn(0f, 1f)
            }
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = blurStyle,
                performanceMode = HazePerformanceMode.Performance,
                expandLayerBounds = false,
            ),
    )
}

// -------------------------------------------------------- opciones del player

@Composable
private fun PlayerOptionsSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    cover: ImageBitmap?,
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
    liquidGlass: Boolean = false,
    backdrop: PrismalBackdrop? = null,
    hasLyrics: Boolean = false,
    lyricOffsetMs: Long = 0L,
    onLyricOffsetChange: (Long) -> Unit = {},
) {
    var showSleepTimer by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }
    var selectedPlaylistIds by remember(currentPlaylistTrack?.key, playlists) {
        mutableStateOf(
            playlists.filter { playlist -> currentPlaylistTrack?.let(playlist::contains) == true }
                .map { it.id }.toSet(),
        )
    }
    var startError by remember { mutableStateOf(false) }
    var dragOffsetPx by remember { mutableFloatStateOf(0f) }
    val animatedDragOffset by animateFloatAsState(
        targetValue = dragOffsetPx,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
        label = "arrastre de opciones",
    )
    val density = LocalDensity.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val dragThresholdPx = with(density) { 88.dp.toPx() }

    BackHandler(enabled = visible) {
        when {
            showSleepTimer -> showSleepTimer = false
            showPlaylistPicker -> showPlaylistPicker = false
            else -> onDismissRequest()
        }
    }
    LaunchedEffect(visible) {
        if (!visible) {
            showSleepTimer = false
            showPlaylistPicker = false
            startError = false
            dragOffsetPx = 0f
        }
    }
    LaunchedEffect(visible, startInPlaylistPicker) {
        if (visible && startInPlaylistPicker) {
            showSleepTimer = false
            showPlaylistPicker = true
            onInitialRouteConsumed()
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(220)),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(170)),
        modifier = Modifier.fillMaxSize().zIndex(40f),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(onClick = onDismissRequest),
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(top = 56.dp, end = 16.dp, bottom = 24.dp)
                    .width(280.dp)
                    .animateContentSize(
                        alignment = Alignment.TopEnd,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    )
                    .heightIn(max = screenHeight * 0.80f)
                    .graphicsLayer { translationY = animatedDragOffset }
                    .clip(RoundedCornerShape(26.dp))
                    .then(
                        if (liquidGlass && backdrop != null) {
                            Modifier
                                .playerGlass(
                                    backdrop = backdrop,
                                    shape = RoundedCornerShape(26.dp),
                                    surfaceColor = Color(0xFF161618).copy(alpha = 0.55f),
                                )
                                .border(
                                    0.5.dp,
                                    Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(26.dp),
                                )
                        } else {
                            Modifier
                                .background(Color(0xFF1C1C1F))
                                .border(
                                    0.5.dp,
                                    Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(26.dp),
                                )
                        },
                    ),
            ) {
                if (cover != null) {
                    Image(
                        bitmap = cover,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                scaleX = 1.22f
                                scaleY = 1.22f
                            }
                            .blur(38.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(Color(0xFF202027)))
                }
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.38f),
                                0.38f to Color.Black.copy(alpha = 0.66f),
                                1f to Color.Black.copy(alpha = 0.91f),
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(bottom = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .pointerInput(visible) {
                                detectVerticalDragGestures(
                                    onVerticalDrag = { change, dragAmount ->
                                        dragOffsetPx = (dragOffsetPx + dragAmount).coerceAtLeast(0f)
                                        change.consume()
                                    },
                                    onDragEnd = {
                                        if (dragOffsetPx >= dragThresholdPx) onDismissRequest()
                                        else dragOffsetPx = 0f
                                    },
                                    onDragCancel = { dragOffsetPx = 0f },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.52f)),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 18.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showSleepTimer || showPlaylistPicker) {
                            IconButton(onClick = {
                                showSleepTimer = false
                                showPlaylistPicker = false
                            }) {
                                Icon(LioraIcons.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    showSleepTimer -> "Temporizador de apagado"
                                    showPlaylistPicker -> "Agregar a playlist"
                                    else -> "Opciones"
                                },
                                color = Color.White,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = song.title,
                                color = Color.White.copy(alpha = 0.70f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (!showSleepTimer && !showPlaylistPicker && sleepTimerRemainingMs > 0L) {
                            Text(
                                text = formatTime(sleepTimerRemainingMs),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.15f))
                                    .padding(horizontal = 11.dp, vertical = 7.dp),
                            )
                        }
                    }

                    if (showSleepTimer) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp)
                                .heightIn(max = screenHeight * 0.55f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(LioraIcons.Res.SolarMoonStarsBold),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(23.dp),
                                )
                                Column(Modifier.padding(start = 15.dp)) {
                                    Text("Fundido y pausa", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text("El volumen de la canción baja gradualmente, no el del teléfono.", color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, lineHeight = 16.sp)
                                }
                            }
                            if (sleepTimerRemainingMs > 0L) {
                                Text(
                                    text = "Tiempo restante · ${formatTime(sleepTimerRemainingMs)}",
                                    color = Color.White,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 12.dp),
                                )
                                PlayerOptionRow(
                                    iconRes = LioraIcons.Res.SolarCloseCircleBold,
                                    title = "Cancelar temporizador",
                                    subtitle = "La música seguirá reproduciéndose normalmente",
                                    onClick = {
                                        onCancelSleepTimer()
                                        startError = false
                                    },
                                )
                            } else {
                                Text(
                                    text = "Apagar después de",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(bottom = 10.dp),
                                )
                                val presets = listOf(5, 10, 15, 30, 45, 60, 90, 120)
                                presets.chunked(4).forEach { rowPresets ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        rowPresets.forEach { minutes ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(Color.White.copy(alpha = 0.13f))
                                                    .clickable { startError = !onStartSleepTimer(minutes) }
                                                    .padding(vertical = 14.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text("${minutes} min", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        repeat(4 - rowPresets.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                }
                                if (startError) {
                                    Text(
                                        text = "No se pudo iniciar el temporizador. El reproductor aún no está listo.",
                                        color = Color(0xFFFFB4AB),
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    } else if (showPlaylistPicker) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = screenHeight * 0.64f)
                                .padding(horizontal = 12.dp),
                        ) {
                            if (playlists.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 26.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Icon(
                                        imageVector = LioraIcons.Rounded.QueueMusic,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.64f),
                                        modifier = Modifier.size(34.dp),
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "Todavía no tienes playlists",
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Crea una desde Biblioteca y vuelve aquí.",
                                        color = Color.White.copy(alpha = 0.64f),
                                        fontSize = 11.sp,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false),
                                ) {
                                    items(playlists, key = { it.id }) { playlist ->
                                        val alreadyThere = currentPlaylistTrack?.let(playlist::contains) == true
                                        val checked = alreadyThere || playlist.id in selectedPlaylistIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(13.dp))
                                                .clickable(enabled = !alreadyThere) {
                                                    selectedPlaylistIds = if (playlist.id in selectedPlaylistIds) {
                                                        selectedPlaylistIds - playlist.id
                                                    } else {
                                                        selectedPlaylistIds + playlist.id
                                                    }
                                                }
                                                .padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SmartArtwork(
                                                source = playlist.coverUrl,
                                                modifier = Modifier
                                                    .size(39.dp)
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
                                                    color = Color.White.copy(alpha = if (alreadyThere) 0.55f else 0.96f),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = if (alreadyThere) "Ya está en esta playlist" else playlist.subtitle,
                                                    color = Color.White.copy(alpha = 0.58f),
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            if (checked) {
                                                Icon(
                                                    imageVector = LioraIcons.Rounded.Check,
                                                    contentDescription = if (alreadyThere) "Ya agregada" else "Seleccionada",
                                                    tint = Color.White,
                                                    modifier = Modifier.padding(horizontal = 7.dp).size(19.dp),
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(horizontal = 7.dp)
                                                        .size(18.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.14f)),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            val newlySelected = selectedPlaylistIds.any { id ->
                                playlists.firstOrNull { it.id == id }
                                    ?.let { currentPlaylistTrack?.let(it::contains) != true } == true
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 5.dp, end = 5.dp, top = 10.dp, bottom = 7.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { showPlaylistPicker = false }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text("Cancelar", color = Color.White.copy(alpha = 0.80f), fontSize = 12.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (newlySelected) 0.20f else 0.08f))
                                        .clickable(enabled = newlySelected) {
                                            onAddToPlaylists(selectedPlaylistIds)
                                            showPlaylistPicker = false
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "Agregar",
                                        color = Color.White.copy(alpha = if (newlySelected) 1f else 0.38f),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = screenHeight * 0.64f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp),
                        ) {
                            // Baldosas rápidas estilo BitChord (Me gusta, Vídeo)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = if (youtubeTrackLiked) 0.20f else 0.08f))
                                        .clickable(enabled = canLikeYoutubeTrack && !youtubeLikeBusy) {
                                            onLikeYoutubeTrack()
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (youtubeTrackLiked) {
                                                LioraUiIcons.HeartFilled
                                            } else {
                                                LioraUiIcons.HeartOutline
                                            },
                                            contentDescription = null,
                                            tint = if (youtubeTrackLiked) Color(0xFFFF4081) else Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Me gusta",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .clickable {
                                            onDismissRequest()
                                            onSwitchToVideo()
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            painter = painterResource(LioraIcons.Res.SolarGalleryWideBold),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Vídeo",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }

                            PlayerOptionsDivider()

                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarPlayStreamBold,
                                title = "Calidad de audio",
                                subtitle = "Streaming HD / Lossless activo",
                                enabled = true,
                                onClick = onDismissRequest,
                            )
                            PlayerOptionsDivider()

                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarLibraryOutline,
                                title = "Ir al álbum",
                                subtitle = providerTrack?.album?.takeIf { it.isValidPlayerAlbumLabel() }
                                    ?: song.album.takeIf { it.isValidPlayerAlbumLabel() },
                                enabled = providerTrack != null,
                                onClick = onOpenAlbum,
                            )
                            PlayerOptionRow(
                                iconVector = LioraIcons.Outlined.Person,
                                title = "Ir al artista",
                                subtitle = providerTrack?.artist?.takeIf(String::isNotBlank)
                                    ?: song.displayArtist.takeIf(String::isNotBlank),
                                enabled = providerTrack?.artist?.isNotBlank() == true || song.displayArtist.isNotBlank(),
                                onClick = onOpenArtist,
                            )
                            PlayerOptionsDivider()

                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarListPlusOutline,
                                title = "Agregar a la cola",
                                onClick = onAddToQueue,
                            )
                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarPlaylistOutline,
                                title = "Reproducir después",
                                onClick = onPlayNext,
                            )
                            PlayerOptionsDivider()

                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarPlaylistMinimalistic2Outline,
                                title = "Agregar a playlist",
                                onClick = { showPlaylistPicker = true },
                            )
                            PlayerOptionRow(
                                iconVector = if (youtubeTrackLiked) {
                                    LioraUiIcons.HeartFilled
                                } else {
                                    LioraUiIcons.HeartOutline
                                },
                                title = if (youtubeTrackLiked) {
                                    "Eliminar de Me gusta"
                                } else {
                                    "Agregar a tus me gusta"
                                },
                                enabled = canLikeYoutubeTrack && !youtubeLikeBusy,
                                onClick = onLikeYoutubeTrack,
                            )
                            PlayerOptionsDivider()

                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarMoonSleepOutline,
                                title = "Temporizador de apagado",
                                onClick = { showSleepTimer = true; startError = false },
                            )
                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarDownloadOutline,
                                title = "Descargar canción",
                                enabled = providerTrack != null,
                                onClick = onDownloadSong,
                            )
                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarPlayStreamBold,
                                title = "Iniciar radio",
                                enabled = providerTrack?.providerId == "ytmusic",
                                onClick = onStartRadio,
                            )
                            PlayerOptionRow(
                                iconRes = LioraIcons.Res.SolarGalleryWideBold,
                                title = if (videoMode) "Ver versión en audio" else "Ver versión en vídeo",
                                enabled = true,
                                onClick = onSwitchToVideo,
                            )
                            if (hasLyrics) {
                                PlayerOptionsDivider()
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Sincronización de letra",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        val offsetSec = lyricOffsetMs / 1000f
                                        Text(
                                            text = when {
                                                lyricOffsetMs > 0L -> "+%.2fs".format(offsetSec)
                                                lyricOffsetMs < 0L -> "%.2fs".format(offsetSec)
                                                else -> "0.00s"
                                            },
                                            color = Color.White.copy(alpha = 0.65f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            "-0.5s" to -500L,
                                            "-0.1s" to -100L,
                                            "0s" to 0L,
                                            "+0.1s" to 100L,
                                            "+0.5s" to 500L,
                                        ).forEach { (label, delta) ->
                                            val isReset = delta == 0L
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        Color.White.copy(
                                                            alpha = if (isReset && lyricOffsetMs == 0L) 0.06f else 0.14f,
                                                        ),
                                                    )
                                                    .clickable {
                                                        onLyricOffsetChange(if (isReset) 0L else lyricOffsetMs + delta)
                                                    }
                                                    .padding(vertical = 8.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(7.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun String.isValidPlayerAlbumLabel(): Boolean {
    val value = trim()
    return value.length > 1 && value.lowercase() !in setOf(
        "y", "canción", "song", "track", "album", "álbum", "unknown", "desconocido",
    )
}

@Composable
private fun PlayerOptionsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .height(1.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.20f)),
    )
}

@Composable
private fun PlayerOptionRow(
    iconRes: Int? = null,
    iconVector: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.width(27.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (enabled) 0.94f else 0.34f),
                    modifier = Modifier.size(21.dp),
                )
            } else if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (enabled) 0.94f else 0.34f),
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 5.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                color = Color.White.copy(alpha = if (enabled) 1f else 0.42f),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            subtitle?.takeIf(String::isNotBlank)?.let { description ->
                Text(
                    text = description,
                    color = Color.White.copy(alpha = if (enabled) 0.59f else 0.30f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

// --------------------------------------------------------------------- letras

@Composable
private fun LyricsPanel(
    song: Song,
    lyrics: List<LyricLine>,
    attribution: LyricsAttribution?,
    loading: Boolean,
    positionMs: Long,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    lyricsAnimationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    onSeek: (Long) -> Unit,
    contentProgress: () -> Float,
    bodyRevealAlpha: Float = 1f,
    onOpenArtwork: () -> Unit = {},
    artworkModifier: Modifier = Modifier,
    onShareLyrics: (LyricsShareRequest) -> Unit = {},
    artworkVisible: () -> Boolean = { true },
    player: Player? = null,
    videoMode: Boolean = false,
    showRomanization: Boolean = false,
    translationState: LyricsTranslationState = LyricsTranslationState.Idle,
    hasRomanization: Boolean = false,
    lyricsTranslationVisible: Boolean = false,
    onToggleLyricsTranslation: (Boolean) -> Unit = {},
    onToggleRomanization: () -> Unit = {},
    onOpenCredits: () -> Unit = {},
    onOpenLyricsOptionsMenu: (Rect?) -> Unit = {},
    onOpenLyricsSource: (Rect?) -> Unit = {},
    onScrollDirection: (Boolean) -> Unit = {},
    buttonsVisible: Boolean = true,
    liquidGlass: Boolean = false,
    backdrop: PrismalBackdrop,
    menuState: LyricsLanguageMenuState? = null,
    onOpenOptions: () -> Unit = {},
    onOptionsAnchorChanged: (Rect) -> Unit = {},
    trackTitle: String = "",
    artistName: String = "",
    albumArtBitmap: Bitmap? = null,
    accentColorArgb: Int = 0xFF1C1C22.toInt(),
    hazeState: HazeState? = null,
    themesEnabled: Boolean = false,
    backgroundStyle: PlayerBackground = PlayerBackground.Kawarp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val shareableLines = remember(lyrics) { lyrics.toShareableLines { it.text } }
    val picker = rememberLyricsPicker(shareableLines)
    val artworkState = rememberSongArtworkState(song, 512)


    LaunchedEffect(picker.limitReachedTrigger) {
        if (picker.limitReachedTrigger > 0) {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            android.widget.Toast.makeText(
                context,
                "Máximo $SHARE_CARD_CHAR_BUDGET caracteres por tarjeta",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(lyrics) {
        if (picker.isActive) picker.cancel()
    }

    val latestOnLyricsScrollDirection by rememberUpdatedState(onScrollDirection)
    val lyricsScrollThresholdPx = with(LocalDensity.current) { 30.dp.toPx() }
    val lyricsScrollConnection = remember(lyricsScrollThresholdPx) {
        object : NestedScrollConnection {
            private var direction = 0
            private var distance = 0f
            private var lastVisibility: Boolean? = null

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                    val currentDirection = if (available.y > 0f) 1 else -1
                    if (currentDirection != direction) {
                        direction = currentDirection
                        distance = 0f
                    }
                    distance += abs(available.y)
                    if (distance >= lyricsScrollThresholdPx) {
                        val visible = currentDirection > 0
                        if (lastVisibility != visible) {
                            latestOnLyricsScrollDirection(visible)
                            lastVisibility = visible
                        }
                        distance = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val arrival = ((contentProgress() - 0.16f) / 0.36f).coerceIn(0f, 1f)
                alpha = arrival
                translationY = (1f - arrival) * 26.dp.toPx()
            },
    ) {
        QueueHeader(
            song = song,
            onArtworkClick = onOpenArtwork,
            artworkModifier = artworkModifier,
            artworkVisible = artworkVisible,
            player = player,
            videoMode = videoMode,
            onOpenOptions = onOpenOptions,
            onOptionsAnchorChanged = onOptionsAnchorChanged,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
        )

        Spacer(Modifier.height(18.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { alpha = bodyRevealAlpha },
        ) {
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(
                            color = Color.White.copy(alpha = 0.72f),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Buscando letras…",
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
            } else if (lyrics.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = LioraTransportIcons.LyricsBubble,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.30f),
                            modifier = Modifier.size(46.dp),
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Aún no hay letras",
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "No encontramos letras para esta canción.",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    LyraLyricsDisplay(
                        lyrics = lyrics,
                        positionMs = positionMs,
                        isPlaying = isPlaying,
                        animationsEnabled = animationsEnabled,
                        animationLevel = lyricsAnimationLevel,
                        onSeek = onSeek,
                        showTranslation = lyricsTranslationVisible,
                        showRomanization = showRomanization,
                        picker = picker,
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(lyricsScrollConnection),
                    )
                }

                LyricsPickBar(
                    picker = picker,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    liquidGlass = liquidGlass,
                    themesEnabled = themesEnabled,
                    onShareClick = {
                        val resolvedArt = albumArtBitmap
                            ?: artworkState.bitmap?.asAndroidBitmap()
                        val resolvedAccent = artworkState.placeholderColor?.let { c ->
                            ((c.alpha * 255f).roundToInt() shl 24) or
                                    ((c.red * 255f).roundToInt() shl 16) or
                                    ((c.green * 255f).roundToInt() shl 8) or
                                    (c.blue * 255f).roundToInt()
                        } ?: accentColorArgb
                        picker.buildRequest(
                            trackTitle = trackTitle.ifBlank { song.title },
                            artistName = artistName.ifBlank { song.displayArtist },
                            albumArt = resolvedArt,
                            accentColor = resolvedAccent,
                        )?.let(onShareLyrics)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LyricsLanguageButton(
                        hasRomanization = hasRomanization,
                        showTranslation = lyricsTranslationVisible,
                        showRomanization = showRomanization,
                        translating = translationState is LyricsTranslationState.Translating,
                        onToggleTranslation = { onToggleLyricsTranslation(!lyricsTranslationVisible) },
                        onToggleRomanization = onToggleRomanization,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        menuState = menuState,
                        visible = buttonsVisible,
                    )

                    if (attribution != null) {
                        var creditsAnchorBounds by remember { mutableStateOf<Rect?>(null) }
                        LyricsCreditsButton(
                            onClick = { onOpenLyricsOptionsMenu(creditsAnchorBounds) },
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            visible = buttonsVisible,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                if (coords.isAttached) creditsAnchorBounds = coords.boundsInWindow()
                            },
                        )
                    }
                }

                LyricsTranslationStatus(translationState)
            }
        }
    }
}

@Composable
private fun LyricsCreditsButton(
    onClick: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val physics = rememberPrismalButtonPhysics()
    val shape = CircleShape
    val fill = Color.White.copy(alpha = 0.16f)
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "botón de créditos",
    )

    Box(
        modifier = modifier
            .graphicsLayer { this.alpha = alpha }
            .then(
                if (liquidGlass) {
                    Modifier
                        .prismalButtonScale(
                            physics = physics,
                            pressLift = 2.dp,
                        )
                        .size(LyricsLanguageButtonSize)
                        .clip(shape)
                        .playerGlass(
                            backdrop = backdrop,
                            shape = shape,
                            surfaceColor = fill,
                        )
                        .prismalButtonPress(physics)
                } else {
                    Modifier
                        .size(LyricsLanguageButtonSize)
                        .clip(shape)
                        .background(fill)
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = LioraIcons.Rounded.Info,
            contentDescription = "Créditos",
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun LyricsTranslationStatus(
    state: LyricsTranslationState,
    modifier: Modifier = Modifier,
) {
    val message = when (state) {
        is LyricsTranslationState.Idle -> null
        is LyricsTranslationState.Translating -> null
        is LyricsTranslationState.Failed -> state.message
    } ?: return

    Text(
        text = message,
        color = Color.White.copy(alpha = 0.42f),
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    )
}

@Composable
private fun QueuePanel(
    currentSong: Song,
    queue: List<Song>,
    upNextQueue: List<QueueUiItem>,
    queueCurrentIndex: Int,
    onPlayUpNext: (String) -> Unit,
    onRemoveUpNext: (String) -> Unit,
    onMoveUpNext: (String, Int) -> Unit,
    onClearUpNext: () -> Unit,
    onPlayContextQueueIndex: (Int) -> Unit,
    onMoveContextSong: (Long, Int) -> Unit = { _, _ -> },
    likedSongIds: Set<Long> = emptySet(),
    onToggleSongLike: (Song) -> Unit = {},
    shuffleEnabled: Boolean,
    repeatMode: Int,
    contentProgress: () -> Float,
    bodyRevealAlpha: Float = 1f,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    autoMixEnabled: Boolean = false,
    crossfadeSeconds: Int = 0,
    onToggleAutoMix: () -> Unit = {},
    onToggleCrossfade: () -> Unit = {},
    onScrollDirection: (Boolean) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState? = null,
    onLikeSong: () -> Unit = {},
    songLiked: Boolean = false,
    onOpenOptions: () -> Unit = {},
    onOptionsAnchorChanged: (Rect) -> Unit = {},
    onOpenArtwork: (() -> Unit)? = null,
    artworkModifier: Modifier = Modifier,
    artworkVisible: () -> Boolean = { true },
    player: Player? = null,
    videoMode: Boolean = false,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
) {
    val resolvedContextIndex = queueCurrentIndex.takeIf { it in queue.indices }
        ?: queue.indexOfFirst { it.id == currentSong.id }
    val contextSongs = if (resolvedContextIndex >= 0) {
        queue.drop(resolvedContextIndex + 1)
    } else {
        queue.filterNot { it.id == currentSong.id }
    }
    // Historial del contexto: lo ya reproducido antes de la pista actual.
    // Se muestra arriba, como en Apple Music/BitChord, y se revela al subir.
    val playedSongs = if (resolvedContextIndex > 0) {
        queue.take(resolvedContextIndex)
    } else {
        emptyList()
    }
    // El historial vive por encima de "A continuación", pero la cola se abre
    // mostrando solo lo que viene. Solo se despliega si el usuario tira hacia
    // abajo estando ya arriba, como en Apple Music.
    val historyItemCount = if (playedSongs.isNotEmpty()) 1 + playedSongs.size else 0
    var historyExpanded by remember { mutableStateOf(false) }
    var historyRevealInProgress by remember { mutableStateOf(false) }
    var historyHasBeenViewed by remember { mutableStateOf(false) }

    // Claves estables (con aparición) para permitir reordenar aunque una misma
    // canción aparezca más de una vez en el contexto.
    val contextKeys = remember(contextSongs) {
        val counts = HashMap<Long, Int>()
        contextSongs.map { song ->
            val occurrence = counts.getOrDefault(song.id, 0)
            counts[song.id] = occurrence + 1
            "context-${song.id}-$occurrence"
        }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val latestUpNext by rememberUpdatedState(upNextQueue)
    val latestMove by rememberUpdatedState(onMoveUpNext)
    val latestContext by rememberUpdatedState(contextSongs)
    val latestContextKeys by rememberUpdatedState(contextKeys)
    val latestContextMove by rememberUpdatedState(onMoveContextSong)
    val latestContextIndex by rememberUpdatedState(resolvedContextIndex)

    val edgeZonePx = with(density) { 76.dp.toPx() }
    val maxAutoScrollPxPerSecond = with(density) { 1120.dp.toPx() }
    val fallbackRowHeightPx = with(density) { 62.dp.toPx() }

    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingInitialOffsetPx by remember { mutableFloatStateOf(0f) }
    var draggingItemHeightPx by remember { mutableFloatStateOf(fallbackRowHeightPx) }
    var draggingPointerDeltaPx by remember { mutableFloatStateOf(0f) }
    var dragFinishing by remember { mutableStateOf(false) }

    var contextDraggingKey by remember { mutableStateOf<String?>(null) }
    var contextInitialOffsetPx by remember { mutableFloatStateOf(0f) }
    var contextItemHeightPx by remember { mutableFloatStateOf(fallbackRowHeightPx) }
    var contextPointerDeltaPx by remember { mutableFloatStateOf(0f) }
    var contextDragFinishing by remember { mutableStateOf(false) }
    var contextSettlingKey by remember { mutableStateOf<String?>(null) }
    var contextSettlingOffsetY by remember { mutableFloatStateOf(0f) }
    var contextSettlingJob by remember { mutableStateOf<Job?>(null) }

    val latestOnScrollDirection by rememberUpdatedState(onScrollDirection)
    val latestHasQueueRows by rememberUpdatedState(upNextQueue.isNotEmpty() || contextSongs.isNotEmpty())
    val latestHasHistory by rememberUpdatedState(playedSongs.isNotEmpty())
    val latestHistoryItemCount by rememberUpdatedState(historyItemCount)
    val latestPlayedCount by rememberUpdatedState(playedSongs.size)
    val latestDragging by rememberUpdatedState(draggingId != null || contextDraggingKey != null)
    val controlSwipeThresholdPx = with(density) { 30.dp.toPx() }
    val historyPullThresholdPx = with(density) { 56.dp.toPx() }
    val queueScrollConnection = remember(controlSwipeThresholdPx, historyPullThresholdPx) {
        object : NestedScrollConnection {
            private var controlSwipeDirection = 0
            private var controlSwipeDistance = 0f
            private var lastVisibility: Boolean? = null
            private var historyPullDistance = 0f

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // Tirar hacia abajo estando ya arriba del todo despliega el
                // historial por encima de "A continuación". Se detecta en
                // pre-scroll porque el efecto de overscroll del LazyColumn
                // puede consumir el desplazamiento disponible antes del
                // post-scroll cuando la lista sí tiene canciones para bajar.
                if (
                    source == NestedScrollSource.UserInput &&
                    !latestDragging &&
                    available.y > 0.5f &&
                    !historyExpanded &&
                    latestHasHistory &&
                    !listState.canScrollBackward
                ) {
                    historyPullDistance += available.y
                    if (historyPullDistance >= historyPullThresholdPx) {
                        historyPullDistance = 0f
                        val baselineCount = listState.layoutInfo.totalItemsCount
                        val itemCount = latestHistoryItemCount
                        val playedCount = latestPlayedCount
                        val revealIndex = if (playedCount <= 4) {
                            0
                        } else {
                            (itemCount - 3).coerceAtLeast(0)
                        }
                        historyHasBeenViewed = false
                        historyRevealInProgress = true
                        historyExpanded = true
                        scope.launch {
                            try {
                                var frames = 0
                                while (
                                    (
                                        listState.layoutInfo.totalItemsCount <
                                            baselineCount + itemCount ||
                                        listState.isScrollInProgress
                                        ) &&
                                    frames < 120
                                ) {
                                    withFrameNanos { }
                                    frames++
                                }
                                runCatching { listState.animateScrollToItem(revealIndex) }
                            } finally {
                                historyRevealInProgress = false
                            }
                        }
                    }
                } else if (available.y < -0.5f || listState.canScrollBackward) {
                    historyPullDistance = 0f
                }
                if (
                    source == NestedScrollSource.UserInput &&
                    latestHasQueueRows &&
                    !latestDragging &&
                    abs(available.y) > 0.5f
                ) {
                    val direction = if (available.y > 0f) 1 else -1
                    if (direction != controlSwipeDirection) {
                        controlSwipeDirection = direction
                        controlSwipeDistance = 0f
                    }
                    controlSwipeDistance += abs(available.y)
                    if (controlSwipeDistance >= controlSwipeThresholdPx) {
                        val visible = direction > 0
                        if (lastVisibility != visible) {
                            latestOnScrollDirection(visible)
                            lastVisibility = visible
                        }
                        controlSwipeDistance = 0f
                    }
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset.Zero
        }
    }

    // Una vez el usuario baja hasta "A continuación" (el historial queda por
    // encima de la vista), el historial se pliega solo. Así, al volver arriba,
    // la cola muestra únicamente lo que viene hasta que se tire de nuevo hacia
    // abajo. Observar el índice visible es más fiable que mirar el delta del
    // gesto, que puede perderse en el último frame del scroll.
    LaunchedEffect(listState, historyExpanded, historyItemCount) {
        if (!historyExpanded || historyItemCount <= 0) return@LaunchedEffect
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                historyRevealInProgress,
                historyHasBeenViewed,
            )
        }.collect { (firstVisible, revealing, viewed) ->
            if (revealing) return@collect
            if (firstVisible < historyItemCount) {
                if (!viewed) historyHasBeenViewed = true
            } else if (viewed) {
                historyExpanded = false
                historyHasBeenViewed = false
            }
        }
    }

    fun clampDragDeltaToManualSection(requestedDelta: Float): Float {
        val layout = listState.layoutInfo
        val visible = layout.visibleItemsInfo
        val firstManualId = latestUpNext.firstOrNull()?.id
        val firstManualInfo = firstManualId?.let { id ->
            visible.firstOrNull { it.key.toString() == "manual-song-$id" }
        }
        val contextHeaderInfo = visible.firstOrNull {
            it.key.toString() == "context-queue-header"
        }

        val sectionTop = firstManualInfo?.offset?.toFloat()
            ?: layout.viewportStartOffset.toFloat()
        val sectionBottom = contextHeaderInfo?.offset?.toFloat()
            ?: layout.viewportEndOffset.toFloat()
        val minTop = sectionTop
        val maxTop = (sectionBottom - draggingItemHeightPx).coerceAtLeast(minTop)
        val requestedTop = draggingInitialOffsetPx + requestedDelta
        return requestedTop.coerceIn(minTop, maxTop) - draggingInitialOffsetPx
    }

    var settlingId by remember { mutableStateOf<String?>(null) }
    var settlingOffsetY by remember { mutableFloatStateOf(0f) }
    var settlingJob by remember { mutableStateOf<Job?>(null) }

    fun updateDropTarget(activeId: String) {
        val currentItems = latestUpNext
        val fromIndex = currentItems.indexOfFirst { it.id == activeId }
        if (fromIndex < 0) return

        val remaining = currentItems.filterNot { it.id == activeId }
        if (remaining.isEmpty()) return

        draggingPointerDeltaPx = clampDragDeltaToManualSection(draggingPointerDeltaPx)
        val layout = listState.layoutInfo
        val visibleByKey = layout.visibleItemsInfo.associateBy { it.key.toString() }
        val draggedCenter = draggingInitialOffsetPx + draggingPointerDeltaPx +
                draggingItemHeightPx / 2f

        val visibleCandidates = remaining.mapIndexedNotNull { remainingIndex, item ->
            val info = visibleByKey["manual-song-${item.id}"] ?: return@mapIndexedNotNull null
            Triple(remainingIndex, info.offset + info.size / 2f, item.id)
        }.sortedBy { it.second }

        val destination = visibleCandidates.firstOrNull { draggedCenter < it.second }?.first
            ?: visibleCandidates.lastOrNull()?.first?.plus(1)
            ?: return
        val safeDestination = destination.coerceIn(0, remaining.size)

        if (safeDestination != fromIndex) {
            latestMove(activeId, safeDestination - fromIndex)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun finishQueueDrag(activeId: String) {
        if (draggingId != activeId || dragFinishing) return
        dragFinishing = true
        updateDropTarget(activeId)
        val initialOffset = draggingInitialOffsetPx
        val pointerDelta = draggingPointerDeltaPx

        settlingJob?.cancel()
        settlingJob = scope.launch {
            withFrameNanos { }
            withFrameNanos { }
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                it.key.toString() == "manual-song-$activeId"
            }
            val releaseOffset = if (info != null) {
                initialOffset + pointerDelta - info.offset
            } else {
                0f
            }

            draggingId = null
            draggingPointerDeltaPx = 0f
            dragFinishing = false

            if (releaseOffset != 0f) {
                settlingId = activeId
                settlingOffsetY = releaseOffset
                val settle = Animatable(releaseOffset)
                settle.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = 520f,
                    ),
                ) {
                    settlingOffsetY = value
                }
                if (settlingId == activeId) {
                    settlingId = null
                    settlingOffsetY = 0f
                }
            }
        }
    }

    fun clampContextDragDelta(requestedDelta: Float): Float {
        val layout = listState.layoutInfo
        val visible = layout.visibleItemsInfo
        val firstContextKey = latestContextKeys.firstOrNull()
        val firstContextInfo = firstContextKey?.let { key ->
            visible.firstOrNull { it.key.toString() == key }
        }

        val sectionTop = firstContextInfo?.offset?.toFloat()
            ?: layout.viewportStartOffset.toFloat()
        val sectionBottom = layout.viewportEndOffset.toFloat()
        val minTop = sectionTop
        val maxTop = (sectionBottom - contextItemHeightPx).coerceAtLeast(minTop)
        val requestedTop = contextInitialOffsetPx + requestedDelta
        return requestedTop.coerceIn(minTop, maxTop) - contextInitialOffsetPx
    }

    fun updateContextDropTarget(activeKey: String) {
        val currentItems = latestContext
        val currentKeys = latestContextKeys
        val fromIndex = currentKeys.indexOf(activeKey)
        if (fromIndex < 0 || fromIndex >= currentItems.size) return
        val activeSong = currentItems[fromIndex]

        val remainingItems = currentItems.filterIndexed { index, _ -> index != fromIndex }
        val remainingKeys = currentKeys.filterIndexed { index, _ -> index != fromIndex }
        if (remainingItems.isEmpty()) return

        contextPointerDeltaPx = clampContextDragDelta(contextPointerDeltaPx)
        val layout = listState.layoutInfo
        val visibleByKey = layout.visibleItemsInfo.associateBy { it.key.toString() }
        val draggedCenter = contextInitialOffsetPx + contextPointerDeltaPx +
                contextItemHeightPx / 2f

        val visibleCandidates = remainingItems.mapIndexedNotNull { remainingIndex, _ ->
            val key = remainingKeys[remainingIndex]
            val info = visibleByKey[key] ?: return@mapIndexedNotNull null
            remainingIndex to (info.offset + info.size / 2f)
        }.sortedBy { it.second }

        val destination = visibleCandidates.firstOrNull { draggedCenter < it.second }?.first
            ?: visibleCandidates.lastOrNull()?.first?.plus(1)
            ?: return
        val safeDestination = destination.coerceIn(0, remainingItems.size)

        if (safeDestination != fromIndex) {
            // El ViewModel espera índices absolutos del contexto, no índices
            // relativos a la sección "A continuación".
            latestContextMove(activeSong.id, latestContextIndex + 1 + safeDestination)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun finishContextDrag(activeKey: String) {
        if (contextDraggingKey != activeKey || contextDragFinishing) return
        contextDragFinishing = true
        updateContextDropTarget(activeKey)
        val initialOffset = contextInitialOffsetPx
        val pointerDelta = contextPointerDeltaPx

        contextSettlingJob?.cancel()
        contextSettlingJob = scope.launch {
            withFrameNanos { }
            withFrameNanos { }
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                it.key.toString() == activeKey
            }
            val releaseOffset = if (info != null) {
                initialOffset + pointerDelta - info.offset
            } else {
                0f
            }

            contextDraggingKey = null
            contextPointerDeltaPx = 0f
            contextDragFinishing = false

            if (releaseOffset != 0f) {
                contextSettlingKey = activeKey
                contextSettlingOffsetY = releaseOffset
                val settle = Animatable(releaseOffset)
                settle.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 0.72f,
                        stiffness = 520f,
                    ),
                ) {
                    contextSettlingOffsetY = value
                }
                if (contextSettlingKey == activeKey) {
                    contextSettlingKey = null
                    contextSettlingOffsetY = 0f
                }
            }
        }
    }

    LaunchedEffect(contextDraggingKey) {
        val activeKey = contextDraggingKey ?: return@LaunchedEffect
        var previousFrameNanos = 0L

        while (true) {
            val frameNanos = withFrameNanos { it }
            if (previousFrameNanos != 0L && !contextDragFinishing) {
                val deltaSeconds = ((frameNanos - previousFrameNanos) / 1_000_000_000f)
                    .coerceIn(0f, 0.05f)
                val layout = listState.layoutInfo
                val draggedCenter = contextInitialOffsetPx + contextPointerDeltaPx +
                        contextItemHeightPx / 2f
                val topEdge = layout.viewportStartOffset + edgeZonePx
                val bottomEdge = layout.viewportEndOffset - edgeZonePx

                val topProximity = ((topEdge - draggedCenter) / edgeZonePx).coerceIn(0f, 1f)
                val bottomProximity = ((draggedCenter - bottomEdge) / edgeZonePx).coerceIn(0f, 1f)

                val contextHeaderVisible = layout.visibleItemsInfo.any {
                    it.key.toString() == "context-queue-header"
                }
                val scrollVelocity = when {
                    topProximity > 0f && !contextHeaderVisible && listState.canScrollBackward ->
                        -maxAutoScrollPxPerSecond * topProximity * topProximity
                    bottomProximity > 0f && listState.canScrollForward ->
                        maxAutoScrollPxPerSecond * bottomProximity * bottomProximity
                    else -> 0f
                }

                if (scrollVelocity != 0f && deltaSeconds > 0f) {
                    listState.scrollBy(scrollVelocity * deltaSeconds)
                }
                contextPointerDeltaPx = clampContextDragDelta(contextPointerDeltaPx)
                updateContextDropTarget(activeKey)
            }
            previousFrameNanos = frameNanos
        }
    }

    LaunchedEffect(draggingId) {
        val activeId = draggingId ?: return@LaunchedEffect
        var previousFrameNanos = 0L

        while (true) {
            val frameNanos = withFrameNanos { it }
            if (previousFrameNanos != 0L && !dragFinishing) {
                val deltaSeconds = ((frameNanos - previousFrameNanos) / 1_000_000_000f)
                    .coerceIn(0f, 0.05f)
                val layout = listState.layoutInfo
                val draggedCenter = draggingInitialOffsetPx + draggingPointerDeltaPx +
                        draggingItemHeightPx / 2f
                val topEdge = layout.viewportStartOffset + edgeZonePx
                val bottomEdge = layout.viewportEndOffset - edgeZonePx

                val topProximity = ((topEdge - draggedCenter) / edgeZonePx).coerceIn(0f, 1f)
                val bottomProximity = ((draggedCenter - bottomEdge) / edgeZonePx).coerceIn(0f, 1f)

                val firstManualId = latestUpNext.firstOrNull()?.id
                val manualStartVisible = firstManualId?.let { id ->
                    layout.visibleItemsInfo.any { it.key.toString() == "manual-song-$id" }
                } == true
                val contextSectionVisible = layout.visibleItemsInfo.any {
                    it.key.toString() == "context-queue-header"
                }
                val scrollVelocity = when {
                    topProximity > 0f && !manualStartVisible && listState.canScrollBackward ->
                        -maxAutoScrollPxPerSecond * topProximity * topProximity
                    bottomProximity > 0f && !contextSectionVisible && listState.canScrollForward ->
                        maxAutoScrollPxPerSecond * bottomProximity * bottomProximity
                    else -> 0f
                }

                if (scrollVelocity != 0f && deltaSeconds > 0f) {
                    listState.scrollBy(scrollVelocity * deltaSeconds)
                }
                draggingPointerDeltaPx = clampDragDeltaToManualSection(draggingPointerDeltaPx)
                updateDropTarget(activeId)
            }
            previousFrameNanos = frameNanos
        }
    }

    Column(
        modifier = modifier
            .nestedScroll(queueScrollConnection)
            .fillMaxSize()
            .padding(bottom = PlayerDetailsLift)
            .graphicsLayer {
                val arrival = ((contentProgress() - 0.16f) / 0.36f).coerceIn(0f, 1f)
                alpha = arrival
                translationY = (1f - arrival) * 26.dp.toPx()
            },
    ) {
        QueueHeader(
            song = currentSong,
            onArtworkClick = onOpenArtwork,
            artworkModifier = artworkModifier,
            artworkVisible = artworkVisible,
            player = player,
            videoMode = videoMode,
            onLike = onLikeSong,
            liked = songLiked,
            onOpenOptions = onOpenOptions,
            onOptionsAnchorChanged = onOptionsAnchorChanged,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
        )

        Spacer(Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .graphicsLayer { alpha = bodyRevealAlpha },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ModePill(
                    icon = LioraTransportIcons.Shuffle,
                    description = "Aleatorio",
                    active = shuffleEnabled,
                    onClick = onToggleShuffle,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    accentColor = accentColor,
                )
                ModePill(
                    icon = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        LioraTransportIcons.RepeatOne
                    } else {
                        LioraTransportIcons.Repeat
                    },
                    description = "Repetir",
                    active = repeatMode != Player.REPEAT_MODE_OFF,
                    onClick = onCycleRepeat,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    accentColor = accentColor,
                )
                ModePill(
                    customIcon = { tint ->
                        LioraAutoMixIcon(tint = tint, size = 19.dp)
                    },
                    description = "AutoMix",
                    active = autoMixEnabled,
                    onClick = onToggleAutoMix,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    accentColor = accentColor,
                )
                ModePill(
                    customIcon = { tint ->
                        LioraCrossfadeIcon(tint = tint, size = 20.dp)
                    },
                    description = "Crossfade",
                    active = crossfadeSeconds > 0,
                    onClick = onToggleCrossfade,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    modifier = Modifier.weight(1f),
                    accentColor = accentColor,
                )
            }

            Spacer(Modifier.height(18.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .clipToBounds(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (historyExpanded && playedSongs.isNotEmpty()) {
                    item(key = "history-queue-header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 3.dp),
                        ) {
                            Text(
                                text = "Historial",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "Toca para volver a escuchar",
                                color = Color.White.copy(alpha = 0.46f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    itemsIndexed(
                        items = playedSongs,
                        key = { index, song -> "history-$index-${song.id}" },
                    ) { index, song ->
                        QueueSongRow(
                            song = song,
                            modifier = Modifier
                                .animateItem(
                                    fadeInSpec = tween(160, easing = FastOutSlowInEasing),
                                    placementSpec = tween(200, easing = FastOutSlowInEasing),
                                    fadeOutSpec = null,
                                )
                                .graphicsLayer { alpha = 0.58f },
                            onClick = { onPlayContextQueueIndex(index) },
                            accentColor = accentColor,
                        )
                    }
                }

                if (upNextQueue.isNotEmpty()) {
                    item(key = "user-queue-header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Cola",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Limpiar",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onClearUpNext)
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    itemsIndexed(
                        items = upNextQueue,
                        key = { _, item -> "manual-song-${item.id}" },
                    ) { itemIndex, item ->
                        val isDragging = draggingId == item.id
                        val rowInfo = if (isDragging) {
                            listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                it.key.toString() == "manual-song-${item.id}"
                            }
                        } else {
                            null
                        }
                        val currentDragOffset = if (isDragging && rowInfo != null) {
                            draggingInitialOffsetPx + draggingPointerDeltaPx - rowInfo.offset
                        } else {
                            0f
                        }
                        QueueSongRow(
                            song = item.song,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(170, easing = FastOutSlowInEasing),
                                placementSpec = if (isDragging) {
                                    snap()
                                } else {
                                    tween(200, easing = FastOutSlowInEasing)
                                },
                                fadeOutSpec = tween(120),
                            ),
                            onClick = { onPlayUpNext(item.id) },
                            onRemove = { onRemoveUpNext(item.id) },
                            onPlayNext = if (itemIndex > 0) {
                                { onMoveUpNext(item.id, -itemIndex) }
                            } else {
                                null
                            },
                            isDragging = isDragging,
                            dragOffsetY = currentDragOffset,
                            isSettlingDrag = settlingId == item.id,
                            dragSettleOffsetY = if (settlingId == item.id) settlingOffsetY else 0f,
                            accentColor = accentColor,
                            onDragStart = {
                                settlingJob?.cancel()
                                settlingId = null
                                settlingOffsetY = 0f
                                dragFinishing = false

                                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                    it.key.toString() == "manual-song-${item.id}"
                                }
                                draggingId = item.id
                                draggingInitialOffsetPx = info?.offset?.toFloat() ?: 0f
                                draggingItemHeightPx = info?.size?.toFloat() ?: fallbackRowHeightPx
                                draggingPointerDeltaPx = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { amount ->
                                if (draggingId == item.id) {
                                    draggingPointerDeltaPx = clampDragDeltaToManualSection(
                                        requestedDelta = draggingPointerDeltaPx + amount,
                                    )
                                }
                            },
                            onDragEnd = { finishQueueDrag(item.id) },
                        )
                    }
                }

                item(key = "context-queue-header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 15.dp, bottom = 3.dp),
                    ) {
                        Text(
                            text = "A continuación",
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = currentSong.album.ifBlank { "Orden de reproducción original" },
                            color = Color.White.copy(alpha = 0.46f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (contextSongs.isEmpty()) {
                    item(key = "context-queue-empty") {
                        Text(
                            text = "No hay más canciones en este contexto",
                            color = Color.White.copy(alpha = 0.42f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(vertical = 9.dp),
                        )
                    }
                } else {
                    itemsIndexed(
                        items = contextSongs,
                        key = { index, _ -> contextKeys[index] },
                    ) { index, song ->
                        val rowKey = contextKeys[index]
                        val isDragging = contextDraggingKey == rowKey
                        val rowInfo = if (isDragging) {
                            listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                it.key.toString() == rowKey
                            }
                        } else {
                            null
                        }
                        val currentDragOffset = if (isDragging && rowInfo != null) {
                            contextInitialOffsetPx + contextPointerDeltaPx - rowInfo.offset
                        } else {
                            0f
                        }
                        QueueSongRow(
                            song = song,
                            modifier = Modifier.animateItem(
                                fadeInSpec = tween(170, easing = FastOutSlowInEasing),
                                placementSpec = if (isDragging) {
                                    snap()
                                } else {
                                    tween(200, easing = FastOutSlowInEasing)
                                },
                                fadeOutSpec = null,
                            ),
                            onClick = { onPlayContextQueueIndex(resolvedContextIndex + index + 1) },
                            isDragging = isDragging,
                            dragOffsetY = currentDragOffset,
                            isSettlingDrag = contextSettlingKey == rowKey,
                            dragSettleOffsetY = if (contextSettlingKey == rowKey) {
                                contextSettlingOffsetY
                            } else {
                                0f
                            },
                            draggable = true,
                            liked = song.id in likedSongIds,
                            onToggleLike = { onToggleSongLike(song) },
                            accentColor = accentColor,
                            onDragStart = {
                                contextSettlingJob?.cancel()
                                contextSettlingKey = null
                                contextSettlingOffsetY = 0f
                                contextDragFinishing = false

                                val info = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                                    it.key.toString() == rowKey
                                }
                                contextDraggingKey = rowKey
                                contextInitialOffsetPx = info?.offset?.toFloat() ?: 0f
                                contextItemHeightPx = info?.size?.toFloat() ?: fallbackRowHeightPx
                                contextPointerDeltaPx = 0f
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDrag = { amount ->
                                if (contextDraggingKey == rowKey) {
                                    contextPointerDeltaPx = clampContextDragDelta(
                                        requestedDelta = contextPointerDeltaPx + amount,
                                    )
                                }
                            },
                            onDragEnd = { finishContextDrag(rowKey) },
                        )
                    }
                }

            }
        }
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
private fun PlayerHeaderActionButton(
    onClick: () -> Unit,
    contentDescription: String,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    hazeState: HazeState? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val physics = rememberPrismalButtonPhysics()
    val shape = CircleShape
    val surfaceModifier = when {
        liquidGlass -> Modifier
            .prismalButtonScale(physics = physics, pressLift = 2.dp)
            .clip(shape)
            .playerGlass(
                backdrop = backdrop,
                shape = shape,
                surfaceColor = Color.White.copy(alpha = 0.16f),
                rimAlpha = 0.9f,
            )
            .prismalButtonPress(physics)
        hazeState != null -> Modifier.lioraHazeCircle(hazeState = hazeState, active = false)
        else -> Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.13f))
    }
    Box(
        modifier = modifier
            .size(34.dp)
            .then(surfaceModifier)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun QueueHeader(
    song: Song,
    onArtworkClick: (() -> Unit)? = null,
    artworkModifier: Modifier = Modifier,
    artworkVisible: () -> Boolean = { true },
    player: Player? = null,
    videoMode: Boolean = false,
    onLike: () -> Unit = {},
    liked: Boolean = false,
    onOpenOptions: () -> Unit = {},
    onOptionsAnchorChanged: (Rect) -> Unit = {},
    liquidGlass: Boolean = false,
    backdrop: PrismalBackdrop,
    hazeState: HazeState? = null,
) {
    val artworkState = rememberSongArtworkState(song, 512)
    val artwork = artworkState.bitmap
    val artworkColor = artworkState.placeholderColor

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val headerArtSize = if (videoMode) {
            Modifier
                .height(64.dp)
                .width(64.dp * 16f / 9f)
        } else {
            Modifier.size(64.dp)
        }
        Box(
            modifier = Modifier
                .then(headerArtSize)
                .clip(RoundedCornerShape(HeaderCoverRadius))
                .then(artworkModifier)
                .graphicsLayer { alpha = if (artworkVisible()) 1f else 0f }
                .background(artworkColor ?: Color.White.copy(alpha = 0.08f))
                .then(
                    if (onArtworkClick != null) {
                        Modifier
                            .clickable(onClick = onArtworkClick)
                            .semantics { contentDescription = "Abrir portada" }
                    } else {
                        Modifier
                    },
                ),
        ) {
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
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = LioraIcons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.50f),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = song.title,
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 21.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = song.displayArtist.ifBlank { song.album },
                color = Color.White.copy(alpha = 0.54f),
                fontSize = 16.5.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(12.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Botón circular Favorito (mismo tamaño que cola/letras)
            PlayerHeaderActionButton(
                onClick = onLike,
                contentDescription = "Me gusta",
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
            ) {
                Icon(
                    imageVector = if (liked) LioraUiIcons.HeartFilled else LioraUiIcons.HeartOutline,
                    contentDescription = null,
                    tint = if (liked) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(18.dp),
                )
            }

            // Botón circular Más opciones (...)
            PlayerHeaderActionButton(
                onClick = onOpenOptions,
                contentDescription = "Más opciones",
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                modifier = Modifier.onGloballyPositioned { coords ->
                    if (coords.isAttached) onOptionsAnchorChanged(coords.boundsInWindow())
                },
            ) {
                Icon(
                    imageVector = LioraIcons.Rounded.MoreHoriz,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun QueueSongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
    onPlayNext: (() -> Unit)? = null,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    isSettlingDrag: Boolean = false,
    dragSettleOffsetY: Float = 0f,
    onDragStart: () -> Unit = {},
    onDrag: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
    draggable: Boolean = onRemove != null,
    liked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    accentColor: Color? = null,
) {
    val artwork = rememberSongArtwork(song, 128)
    val artworkColor = rememberSongArtworkPlaceholderColor(song)
    val scope = rememberCoroutineScope()
    val currentOnRemove by rememberUpdatedState(onRemove)
    val currentOnPlayNext by rememberUpdatedState(onPlayNext)
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(12.dp)

    var rowWidthPx by remember(song.id) { mutableFloatStateOf(0f) }
    var swipeOffset by remember(song.id) { mutableFloatStateOf(0f) }
    var swipeArmed by remember(song.id) { mutableStateOf(false) }
    val dragTranslation = when {
        isDragging -> dragOffsetY
        isSettlingDrag -> dragSettleOffsetY
        else -> 0f
    }
    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.025f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 430f),
        label = "queue-drag-scale",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(60.dp)
            .onSizeChanged { rowWidthPx = it.width.toFloat() }
            .zIndex(if (isDragging) 3f else 0f)
            .graphicsLayer {
                translationY = dragTranslation
                scaleX = dragScale
                scaleY = dragScale
            }
            .clip(shape)
            .background(
                Color.White.copy(
                    alpha = when {
                        isDragging -> 0.14f
                        else -> 0.0f
                    },
                ),
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        // Fondo de swipe al estilo BitChord: tinte tenue y un único icono.
        // La cola usa una versión más clara del fondo actual del reproductor.
        val queueBase = accentColor?.let(::mutedSurface) ?: PlayerNight
        val queueBandTint = lerp(queueBase, Color.White, 0.45f)
        val swipeTint = if (swipeOffset < 0f) Color(0xFFE35B67) else queueBandTint
        if (abs(swipeOffset) > 2f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(swipeTint.copy(alpha = 0.22f))
                    .padding(horizontal = 20.dp),
                contentAlignment = if (swipeOffset < 0f) {
                    Alignment.CenterEnd
                } else {
                    Alignment.CenterStart
                },
            ) {
                Icon(
                    imageVector = if (swipeOffset < 0f) {
                        LioraIcons.Rounded.DeleteOutline
                    } else {
                        LioraIcons.Rounded.PlaylistPlay
                    },
                    contentDescription = null,
                    tint = swipeTint,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = swipeOffset }
                .pointerInput(song.id, currentOnRemove != null, currentOnPlayNext != null, rowWidthPx) {
                    if (rowWidthPx <= 0f) return@pointerInput
                    if (currentOnRemove == null && currentOnPlayNext == null) return@pointerInput
                    // Gestos de BitChord: umbral al 45 % del ancho de la fila,
                    // vibración al armar y salida a toda velocidad al soltar.
                    detectHorizontalDragGestures(
                        onDragStart = { swipeArmed = false },
                        onHorizontalDrag = { _, dragAmount ->
                            val minOffset = if (currentOnRemove != null) -rowWidthPx else 0f
                            val maxOffset = if (currentOnPlayNext != null) rowWidthPx else 0f
                            swipeOffset = (swipeOffset + dragAmount)
                                .coerceIn(minOffset, maxOffset)
                            val pastThreshold = abs(swipeOffset) >= rowWidthPx * 0.45f
                            if (pastThreshold && !swipeArmed) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                swipeArmed = true
                            } else if (abs(swipeOffset) < rowWidthPx * 0.36f) {
                                swipeArmed = false
                            }
                        },
                        onDragEnd = {
                            swipeArmed = false
                            val offset = swipeOffset
                            val remove = currentOnRemove != null &&
                                offset <= -rowWidthPx * 0.45f
                            val playNext = currentOnPlayNext != null &&
                                offset >= rowWidthPx * 0.45f
                            if (remove || playNext) {
                                val destination = if (offset < 0f) -rowWidthPx else rowWidthPx
                                scope.launch {
                                    val settle = Animatable(offset)
                                    settle.animateTo(
                                        targetValue = destination,
                                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                                    ) {
                                        swipeOffset = value
                                    }
                                    if (remove) {
                                        currentOnRemove?.invoke()
                                    } else {
                                        currentOnPlayNext?.invoke()
                                    }
                                    swipeOffset = 0f
                                }
                            } else {
                                scope.launch {
                                    val settle = Animatable(offset)
                                    settle.animateTo(
                                        targetValue = 0f,
                                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                                    ) {
                                        swipeOffset = value
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            swipeArmed = false
                            val start = swipeOffset
                            scope.launch {
                                val settle = Animatable(start)
                                settle.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                ) {
                                    swipeOffset = value
                                }
                            }
                        },
                    )
                }
                .pointerInput(song.id, draggable) {
                    if (draggable) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { currentOnDragStart() },
                            onDrag = { change, amount ->
                                change.consume()
                                currentOnDrag(amount.y)
                            },
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragEnd() },
                        )
                    }
                }
                .clickable(onClick = { currentOnClick() })
                .semantics {
                    if (currentOnRemove != null) {
                        contentDescription = "${song.title}. Mantén pulsada la canción o usa el asa para reordenar. Desliza a la izquierda para quitar o a la derecha para reproducir siguiente."
                    }
                }
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(artworkColor ?: Color.White.copy(alpha = 0.08f)),
            ) {
                if (artwork != null) {
                    Image(
                        bitmap = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = LioraIcons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.50f),
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .padding(start = 11.dp)
                    .weight(1f),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = song.title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = song.displayArtist.ifBlank { song.album },
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (onToggleLike != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onToggleLike)
                        .semantics {
                            contentDescription = if (liked) {
                                "Quitar ${song.title} de Me gusta"
                            } else {
                                "Añadir ${song.title} a Me gusta"
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (liked) {
                            LioraUiIcons.HeartFilled
                        } else {
                            LioraUiIcons.HeartOutline
                        },
                        contentDescription = null,
                        tint = if (liked) Color(0xFFFF6B8A) else Color.White.copy(alpha = 0.58f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            if (onRemove != null || draggable) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .pointerInput(song.id, draggable) {
                            if (!draggable) return@pointerInput
                            // Como en BitChord, el reordenado nace del asa: el
                            // resto de la fila queda libre para el swipe y el toque.
                            detectDragGestures(
                                onDragStart = { currentOnDragStart() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    currentOnDrag(amount.y)
                                },
                                onDragEnd = { currentOnDragEnd() },
                                onDragCancel = { currentOnDragEnd() },
                            )
                        }
                        .semantics {
                            contentDescription = "Arrastrar para reordenar ${song.title}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (isDragging) 0.92f else 0.40f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModePill(
    description: String,
    active: Boolean,
    onClick: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    painter: Painter? = null,
    customIcon: (@Composable (Color) -> Unit)? = null,
    accentColor: Color? = null,
) {
    val shape = RoundedCornerShape(50)
    // Tono de la portada: se aclara a un pastel para que el icono oscuro
    // siga leyéndose, sin caer en el azul fijo de antes.
    val accent = (accentColor ?: Color(0xFFC7D1E8)).copy(alpha = 1f)
    val pastel = lerp(accent, Color.White, 0.62f)
    val activeFill = if (pastel.luminance() < 0.55f) {
        lerp(pastel, Color.White, 0.35f)
    } else {
        pastel
    }
    val containerColor by animateColorAsState(
        targetValue = if (active) activeFill else Color.White.copy(alpha = 0.10f),
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "$description fondo",
    )
    val borderColor by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.55f) else Color.Transparent,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "$description borde",
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) Color(0xFF1B2130) else Color.White,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "$description icono",
    )

    Box(
        modifier = modifier
            .height(42.dp)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .clip(shape)
            .then(
                if (liquidGlass) {
                    Modifier.playerGlass(
                        backdrop = backdrop,
                        shape = shape,
                        surfaceColor = containerColor,
                    )
                } else {
                    Modifier.background(containerColor)
                },
            )
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            customIcon != null -> customIcon(contentColor)
            painter != null -> Icon(
                painter = painter,
                contentDescription = description,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = description,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ controles

@Composable
private fun PlayerProgressBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    busy: Boolean = false,
    mixing: Boolean = false,
    audioQuality: AudioStreamQualityInfo? = null,
    onQualityBadgeClick: (() -> Unit)? = null,
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val uiTint = accentColor?.let { lerp(Color.White, it, 0.36f) } ?: Color.White

    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    var isInteracting by remember { mutableStateOf(false) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    val progressTrackHeight by animateDpAsState(
        targetValue = if (draggingFraction != null) 11.dp else 7.5.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "progressTrackHeight",
    )

    val tickedFraction by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "avance de la pista",
    )
    val displayFraction = draggingFraction ?: tickedFraction

    fun fractionToMs(fraction: Float): Long = (safeDuration * fraction).toLong()

    val mixingAlpha by animateFloatAsState(
        targetValue = if (mixing) 1f else 0f,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "automix_sweep_alpha",
    )

    val filledTrackAlpha by animateFloatAsState(
        targetValue = if (mixing) 0.0f else 0.76f,
        animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
        label = "filled_track_alpha",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        isInteracting = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isInteracting = false
                        }
                    }
                }
                .pointerInput(safeDuration) {
                    detectTapGestures { position ->
                        val fraction = (position.x / size.width).coerceIn(0f, 1f)
                        currentOnSeek(fractionToMs(fraction))
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { position ->
                            draggingFraction =
                                (position.x / size.width).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            draggingFraction = (
                                    (draggingFraction ?: 0f) + dragAmount / size.width
                                    ).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            draggingFraction?.let { currentOnSeek(fractionToMs(it)) }
                            draggingFraction = null
                        },
                        onDragCancel = { draggingFraction = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(progressTrackHeight)
                    .clip(CircleShape)
                    // 1. Pista de fondo (antes Color.White.copy(alpha = 0.20f))
                    .background(uiTint.copy(alpha = 0.16f)),
            ) {
                if (busy || mixingAlpha > 0.005f) {
                    val sweep = rememberSweep()
                    val sweepOpacity = if (busy) 1f else mixingAlpha
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .graphicsLayer { alpha = sweepOpacity },
                    ) {
                        val band = size.width * 0.34f
                        val x = sweep * size.width
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0f to Color.Transparent,
                                    // 2. Destello de carga / Automix
                                    0.5f to uiTint.copy(alpha = 0.85f),
                                    1f to Color.Transparent,
                                ),
                                startX = x,
                                endX = x + band,
                            ),
                            size = Size(size.width, size.height),
                            cornerRadius = CornerRadius(size.height / 2f),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth(displayFraction)
                        .height(progressTrackHeight)
                        .clip(CircleShape)
                        // 3. Progreso activo (antes Color.White.copy(alpha = filledTrackAlpha))
                        .background(uiTint.copy(alpha = filledTrackAlpha)),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // --- Tiempos Transcurrido, Insignia de Calidad y Restante ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
        ) {
            val shownMs = if (draggingFraction != null) {
                fractionToMs(displayFraction)
            } else {
                positionMs.coerceIn(0L, safeDuration)
            }

            // Tiempo Transcurrido
            Text(
                text = formatTime(shownMs),
                color = uiTint.copy(alpha = 0.46f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterStart),
            )

            // Insignia centrada estilo Apple Music
            audioQuality?.let { quality ->
                AudioQualityBadgeView(
                    qualityInfo = quality,
                    tint = uiTint.copy(alpha = 0.68f),
                    modifier = Modifier.align(Alignment.Center),
                    onClick = onQualityBadgeClick,
                )
            }

            // Tiempo Restante
            Text(
                text = "-" + formatTime(safeDuration - shownMs),
                color = uiTint.copy(alpha = 0.46f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

@Composable
private fun TransportControls(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,

    canSkipNext: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DirectionalSkipButton(
            direction = -1,
            onClick = onPrevious,
            description = "Anterior",
        )

        IconButton(
            onClick = {
                Haptics.click(context)
                onPlayPause()
            },
            modifier = Modifier.size(76.dp),
        ) {
            LioraSoftPlayPause(
                isPlaying = isPlaying,
                size = 70.dp,
                tint = Color.White,
            )
        }

        DirectionalSkipButton(
            direction = 1,
                    modifier = Modifier.graphicsLayer { alpha = if (canSkipNext) 1f else 0.35f },
            onClick = onNext,
            description = "Siguiente",
        )
    }
}

@Composable
private fun DirectionalSkipButton(
    direction: Int,
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    iconSize: Dp = 46.dp,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentOnClick by rememberUpdatedState(onClick)
    val skipState = com.liora.android.ui.icons.rememberLioraSkipState()

    IconButton(
        onClick = {
            Haptics.click(context)
            currentOnClick()
            scope.launch { skipState.step() }
        },
        modifier = modifier.size(66.dp),
    ) {
        com.liora.android.ui.icons.LioraSoftSkip(
            state = skipState,
            backwards = direction < 0,
            tint = Color.White,
            width = iconSize,
        )
    }
}

@Composable
private fun rememberSweep(): Float {
    val transition = rememberInfiniteTransition(label = "carga")
    val sweep by transition.animateFloat(
        initialValue = -0.34f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "barrido",
    )
    return sweep
}

@Composable
private fun BottomControls(
    lyricsOpen: Boolean,
    lyricsLoading: Boolean = false,
    lyricsAvailable: Boolean = true,
    queueOpen: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onToggleLyrics: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleQueue: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    accentColor: Color?,
    modifier: Modifier = Modifier,
) {
    val modePillShape = CircleShape
    // 55% blanco + 45% color del álbum: mantiene el matiz vivo y luminoso (como el verde lima)
    val appleTint = accentColor?.let { lerp(Color.White, it, 0.45f) } ?: Color.White

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleToggle(
            active = lyricsOpen,
            icon = if (lyricsOpen) LyricsQuoteBubbleFill else LyricsQuoteBubble,
            description = if (lyricsOpen) "Ocultar letras" else "Letras",
            onClick = onToggleLyrics,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            accentColor = appleTint,
            busy = lyricsLoading,
            enabled = lyricsAvailable,
            enablePhysics = false,
        )

        Row(
            modifier = Modifier
                .width(104.dp)
                .height(34.dp)
                .clip(modePillShape)
                .then(
                    if (liquidGlass) {
                        Modifier.playerGlass(
                            backdrop = backdrop,
                            shape = modePillShape,
                            surfaceColor = appleTint.copy(alpha = 0.10f),
                            rimAlpha = 0f, // Elimina el borde blanco alrededor de la cápsula
                        )
                    } else {
                        Modifier.background(appleTint.copy(alpha = 0.10f))
                    },
                )
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillHalf(
                active = shuffleEnabled,
                tintColor = appleTint,
                onClick = onToggleShuffle,
            ) { tint, blend ->
                Icon(
                    imageVector = LioraTransportIcons.Shuffle,
                    contentDescription = "Aleatorio",
                    tint = tint,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { blendMode = blend },
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(appleTint.copy(alpha = 0.14f)),
            )

            val repeatActive = repeatMode != Player.REPEAT_MODE_OFF
            PillHalf(
                active = repeatActive,
                tintColor = appleTint,
                onClick = onCycleRepeat,
            ) { tint, blend ->
                Icon(
                    imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        LioraTransportIcons.RepeatOne
                    } else {
                        LioraTransportIcons.Repeat
                    },
                    contentDescription = "Repetir",
                    tint = tint,
                    modifier = Modifier
                        .size(16.dp)
                        .graphicsLayer { blendMode = blend },
                )
            }
        }

        CircleToggle(
            active = queueOpen,
            icon = LioraTransportIcons.Queue,
            description = if (queueOpen) "Ocultar cola" else "Cola",
            onClick = onToggleQueue,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            accentColor = appleTint,
            enablePhysics = false,
        )
    }
}

@Composable
private fun RowScope.PillHalf(
    active: Boolean,
    tintColor: Color,
    onClick: () -> Unit,
    content: @Composable (tint: Color, blendMode: BlendMode) -> Unit,
) {
    val activeProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "pillHalfActive",
    )

    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .clip(CircleShape)
            .background(
                if (activeProgress > 0.01f) tintColor.copy(alpha = 0.90f * activeProgress)
                else Color.Transparent
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (active) {
            content(Color.Black, BlendMode.DstOut)
        } else {
            content(tintColor.copy(alpha = 0.65f), BlendMode.SrcOver)
        }
    }
}

@Composable
private fun CircleToggle(
    active: Boolean,
    icon: ImageVector? = null,
    painter: Painter? = null,
    description: String,
    onClick: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    accentColor: Color? = null,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
    iconSize: Dp = 20.dp,
    shape: Shape = RoundedCornerShape(8.dp),
    busy: Boolean = false,
    enabled: Boolean = true,
    enablePhysics: Boolean = true,
) {
    val physics = rememberPrismalButtonPhysics()
    val tintColor = accentColor ?: Color.White

    val activeProgress by animateFloatAsState(
        targetValue = if (active && enabled && !busy) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "$description activo",
    )

    // Solo aplica superficie/cristal cuando realmente se está encendiendo
    val glassModifier = if (activeProgress > 0.01f) {
        val fill = tintColor.copy(alpha = 0.92f * activeProgress)
        if (liquidGlass) {
            Modifier.playerGlass(
                backdrop = backdrop,
                shape = shape,
                surfaceColor = fill,
                rimAlpha = 0.25f * activeProgress,
            )
        } else {
            Modifier.background(fill)
        }
    } else {
        Modifier
    }

    val physicsModifier = if (liquidGlass && enablePhysics) {
        Modifier
            .prismalButtonScale(physics = physics, pressLift = 2.dp)
            .prismalButtonPress(physics)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(physicsModifier)
            .size(size)
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .clip(shape)
            .then(glassModifier)
            .clickable(enabled = enabled && !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val resolvedPainter = painter ?: icon?.let { rememberVectorPainter(it) }

        if (resolvedPainter != null) {
            // Icono recortado cuando está activo (deja ver el fondo oscuro)
            if (activeProgress > 0f) {
                Icon(
                    painter = resolvedPainter,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier
                        .size(iconSize)
                        .graphicsLayer {
                            alpha = activeProgress
                            blendMode = BlendMode.DstOut
                        },
                )
            }

            // Icono flotando limpio cuando está inactivo
            if (activeProgress < 1f) {
                val inactiveAlpha = (1f - activeProgress) * when {
                    !enabled -> 0.35f
                    busy -> 0.55f
                    else -> 0.72f
                }
                val iconMod = if (busy) {
                    Modifier.size(iconSize).shimmerWhileWorking()
                } else {
                    Modifier.size(iconSize)
                }

                if (inactiveAlpha > 0f) {
                    Icon(
                        painter = resolvedPainter,
                        contentDescription = description,
                        tint = tintColor,
                        modifier = iconMod.graphicsLayer { alpha = inactiveAlpha },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalHazeApi::class)
private class LyricsLanguageMenuState {
    var expanded by mutableStateOf(false)
    var anchorBounds by mutableStateOf<Rect?>(null)
    var hasRomanization by mutableStateOf(false)
    var showTranslation by mutableStateOf(false)
    var showRomanization by mutableStateOf(false)
    var translating by mutableStateOf(false)
    var onToggleTranslation by mutableStateOf<() -> Unit>({})
    var onToggleRomanization by mutableStateOf<() -> Unit>({})
}

@Composable
private fun LyricsLanguageButton(
    hasRomanization: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    translating: Boolean = false,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    themesEnabled: Boolean = false,
    hazeState: HazeState? = null,
    menuState: LyricsLanguageMenuState? = null,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val physics = rememberPrismalButtonPhysics()
    val shape = CircleShape
    val scheme = MaterialTheme.colorScheme
    val isActive = showTranslation || showRomanization
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "botones del pie de las letras",
    )

    SideEffect {
        menuState?.let { state ->
            state.hasRomanization = hasRomanization
            state.showTranslation = showTranslation
            state.showRomanization = showRomanization
            state.translating = translating
            state.onToggleTranslation = onToggleTranslation
            state.onToggleRomanization = onToggleRomanization
        }
    }

    val iconTint = when {
        themesEnabled && isActive -> scheme.onSecondaryContainer
        themesEnabled -> scheme.onSurface
        else -> Color.White
    }

    Row(
        modifier = modifier.graphicsLayer { this.alpha = alpha },
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .lioraMenuAnchor { bounds -> menuState?.anchorBounds = bounds }
                .then(
                    when {
                        themesEnabled -> {
                            Modifier
                                .size(LyricsLanguageButtonSize)
                                .clip(shape)
                                .background(
                                    if (isActive) scheme.secondaryContainer
                                    else scheme.surfaceContainerHigh,
                                )
                        }
                        liquidGlass -> {
                            Modifier
                                .prismalButtonScale(physics = physics, pressLift = 2.dp)
                                .size(LyricsLanguageButtonSize)
                                .clip(shape)
                                .playerGlass(
                                    backdrop = backdrop,
                                    shape = shape,
                                    surfaceColor = Color.White.copy(alpha = if (isActive) 0.24f else 0.16f),
                                )
                                .prismalButtonPress(physics)
                        }
                        hazeState != null -> {
                            Modifier
                                .size(LyricsLanguageButtonSize)
                                .lioraHazeCircle(hazeState = hazeState, active = isActive)
                        }
                        else -> {
                            Modifier
                                .size(LyricsLanguageButtonSize)
                                .clip(shape)
                                .background(Color.White.copy(alpha = 0.16f))
                        }
                    },
                )
                .clickable { menuState?.expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.Rounded.Translate,
                contentDescription = "Idioma de la letra",
                tint = iconTint,
                modifier = if (translating) {
                    Modifier.size(19.dp).shimmerWhileWorking()
                } else {
                    Modifier.size(19.dp)
                },
            )
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

private fun playingFromContext(song: Song, contextTitle: String?): String {
    val ctx = contextTitle?.trim().orEmpty()
    return if (ctx.isNotBlank()) {
        ctx
    } else {
        val album = song.album.trim()
        if (album.isNotBlank() && !album.equals("Unknown Album", ignoreCase = true)) {
            album
        } else {
            "Selecciones rápidas"
        }
    }
}

/** ¿La URL es una lista HLS o un archivo progresivo (MP4)? */
private fun esHls(url: String): Boolean {
    val path = url.substringBefore('?').substringBefore('#').lowercase()
    return path.endsWith(".m3u8") || path.endsWith(".m3u")
}

/**
 * El reproductor mudo que anima una portada o un canvas.
 */
@OptIn(UnstableApi::class)
private fun buildAnimatedPlayer(context: Context, url: String): ExoPlayer =
    ExoPlayer.Builder(context).build().apply {
        volume = 0f
        repeatMode = Player.REPEAT_MODE_ONE
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
            // La portada animada se pinta como mucho a ~1200 px de ancho:
            // decodificar 4K sólo gasta GPU y batería sin que se note. El
            // límite es holgado (1080p) para no descartar pistas disponibles.
            .setMaxVideoSize(1080, 1920)
            .build()
        val dataSource = DefaultDataSource.Factory(context)
        val mediaSource = if (esHls(url)) {
            HlsMediaSource.Factory(dataSource)
                .createMediaSource(MediaItem.fromUri(url))
        } else {
            ProgressiveMediaSource.Factory(dataSource)
                .createMediaSource(MediaItem.fromUri(url))
        }
        setMediaSource(mediaSource)
        prepare()
        playWhenReady = true
    }

internal object CanvasPlayerCache {
    private val cache = LruCache<String, ExoPlayer>(8)

    fun obtain(context: Context, url: String, key: String = url): ExoPlayer {
        cache.get(key)?.let { return it }
        val player = buildAnimatedPlayer(context.applicationContext, url)
        cache.put(key, player)
        return player
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun AnimatedArtworkSurface(
    url: String?,
    isPlaying: Boolean = true,
    isCanvas: Boolean = false,
    /** Esquinas redondeadas del marco donde se pinta la portada animada. */
    cornerRadius: Dp = 0.dp,
    modifier: Modifier = Modifier,
    onAspectRatioChanged: ((Float) -> Unit)? = null,
    onSample: ((Bitmap) -> Unit)? = null,
) {
    if (url.isNullOrBlank()) return
    val context = LocalContext.current
    val player = remember(url) { CanvasPlayerCache.obtain(context, url) }
    var videoRatio by remember(player, url, isCanvas) {
        mutableFloatStateOf(if (isCanvas) 9f / 16f else 1f)
    }
    val currentOnAspectRatioChanged by rememberUpdatedState(onAspectRatioChanged)

    LaunchedEffect(player, isPlaying) {
        player.playWhenReady = isPlaying
    }

    DisposableEffect(player) {
        val initialSize = player.videoSize
        if (initialSize.width > 0 && initialSize.height > 0) {
            val ratio = (initialSize.width * initialSize.pixelWidthHeightRatio) / initialSize.height
            videoRatio = ratio
            currentOnAspectRatioChanged?.invoke(ratio)
        }
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height
                    videoRatio = ratio
                    currentOnAspectRatioChanged?.invoke(ratio)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
        }
    }

    val textureView = remember(context) {
        TextureView(context).apply {
            keepScreenOn = true
            clipToOutline = false
            outlineProvider = null
        }
    }

    DisposableEffect(player, textureView) {
        player.setVideoTextureView(textureView)
        onDispose {
            player.clearVideoTextureView(textureView)
        }
    }

    val currentOnSample by rememberUpdatedState(onSample)
    LaunchedEffect(textureView, onSample != null, isPlaying) {
        if (onSample == null || !isPlaying) return@LaunchedEffect
        var first = true
        while (isActive) {
            delay(if (first) AnimatedArtworkFirstSampleMs else AnimatedArtworkSampleMs)
            first = false
            if (!textureView.isAvailable) continue
            val frame = runCatching {
                textureView.getBitmap(AnimatedArtworkSampleSize, AnimatedArtworkSampleSize)
            }.getOrNull() ?: continue
            currentOnSample?.invoke(frame)
        }
    }

    // La TextureView se dibuja fuera del lienzo de Compose, así que el clip de
    // la tarjeta no le llega: se recorta con un contorno redondeado propio.
    val cornerPx = with(LocalDensity.current) { cornerRadius.toPx() }
    val outlineProvider = remember(cornerPx) {
        if (cornerPx <= 0f) {
            null
        } else {
            object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, cornerPx)
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier.clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val containerW = maxWidth
        val containerH = maxHeight
        val safeRatio = videoRatio.coerceAtLeast(0.1f)
        val containerRatio = if (containerH > 0.dp) (containerW / containerH) else safeRatio

        val (targetW, targetH) = if (containerRatio > safeRatio) {
            containerW to (containerW / safeRatio)
        } else {
            (containerH * safeRatio) to containerH
        }

        AndroidView(
            factory = {
                textureView.apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER,
                    )
                }
            },
            update = { view ->
                view.clipToOutline = outlineProvider != null
                view.outlineProvider = outlineProvider
            },
            modifier = Modifier.size(width = targetW, height = targetH),
        )
    }
}

/**
 * Superficie TextureView con recorte tipo CenterCrop para el Canvas vertical,
 * compatible con Haze y captura de fotogramas.
 */
@OptIn(UnstableApi::class)
@Composable
private fun CanvasTextureSurface(
    url: String,
    isPlaying: Boolean = true,
    onSample: ((Bitmap) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // El canvas a pantalla completa reutiliza su propio reproductor en caché
    // (clave distinta a la miniatura): al volver de Letras o reabrir el panel
    // no hay que liberar ni volver a preparar el clip.
    val player = remember(url) { CanvasPlayerCache.obtain(context, url, "full:$url") }
    var videoRatio by remember(player, url) { mutableFloatStateOf(9f / 16f) }

    LaunchedEffect(player, isPlaying) {
        player.playWhenReady = isPlaying
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoRatio =
                        (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            // Se conserva en caché para la próxima apertura; solo se pausa.
            player.playWhenReady = false
        }
    }

    val textureView = remember(context) {
        TextureView(context).apply {
            keepScreenOn = true
            clipToOutline = false
            outlineProvider = null
        }
    }

    DisposableEffect(player, textureView) {
        player.setVideoTextureView(textureView)
        onDispose {
            player.clearVideoTextureView(textureView)
        }
    }

    val currentOnSample by rememberUpdatedState(onSample)
    LaunchedEffect(textureView, onSample != null, isPlaying) {
        if (onSample == null || !isPlaying) return@LaunchedEffect
        var first = true
        while (isActive) {
            delay(if (first) AnimatedArtworkFirstSampleMs else AnimatedArtworkSampleMs)
            first = false
            if (!textureView.isAvailable) continue
            val frame = runCatching {
                textureView.getBitmap(AnimatedArtworkSampleSize, AnimatedArtworkSampleSize)
            }.getOrNull() ?: continue
            currentOnSample?.invoke(frame)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        contentAlignment = Alignment.Center,
    ) {
        val containerW = maxWidth
        val containerH = maxHeight
        val safeRatio = videoRatio.coerceAtLeast(0.1f)
        val containerRatio = if (containerH > 0.dp) (containerW / containerH) else safeRatio

        val (targetW, targetH) = if (containerRatio > safeRatio) {
            containerW to (containerW / safeRatio)
        } else {
            (containerH * safeRatio) to containerH
        }

        AndroidView(
            factory = {
                textureView.apply {
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        Gravity.CENTER,
                    )
                }
            },
            update = { view ->
                view.clipToOutline = false
                view.outlineProvider = null
            },
            modifier = Modifier.size(width = targetW, height = targetH),
        )
    }
}

@Composable
private fun FullScreenAnimatedCanvas(
    url: String?,
    isPlaying: Boolean = true,
    onSample: ((Bitmap) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (url.isNullOrBlank()) return

    Box(modifier = modifier.fillMaxSize()) {
        CanvasTextureSurface(
            url = url,
            isPlaying = isPlaying,
            onSample = onSample,
        )

        // Sombra de lectura superior
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.65f),
                        0.40f to Color.Black.copy(alpha = 0.22f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        // Viñeta inferior sutil sobre el Haze progresivo para asegurar contraste del texto
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.36f to Color.Transparent,
                            0.58f to Color.Black.copy(alpha = 0.34f),
                            0.82f to Color.Black.copy(alpha = 0.62f),
                            1.0f to Color.Black.copy(alpha = 0.78f),
                        ),
                    ),
                ),
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoPlayerSurface(
    player: Player?,
    videoAspectRatio: Float = 16f / 9f,
    active: Boolean = true,
    modifier: Modifier = Modifier,
    onTextureView: ((TextureView) -> Unit)? = null,
) {
    if (player == null) return
    val context = LocalContext.current

    val textureView = remember(context) {
        TextureView(context).apply {
            keepScreenOn = true
            clipToOutline = false
            outlineProvider = null
        }
    }

    LaunchedEffect(textureView) { onTextureView?.invoke(textureView) }

    DisposableEffect(player, textureView, active) {
        if (!active) {
            return@DisposableEffect onDispose { }
        }
        player.setVideoTextureView(textureView)
        onDispose {
            player.clearVideoTextureView(textureView)
        }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        AndroidView(
            factory = { textureView },
            update = { view ->
                view.clipToOutline = false
                view.outlineProvider = null
                (view.parent as? ViewGroup)?.apply {
                    clipToOutline = false
                    outlineProvider = null
                }
            },
            modifier = Modifier
                .aspectRatio(videoAspectRatio.coerceAtLeast(0.1f))
                .fillMaxSize()
                .clip(RectangleShape),
        )
    }
}

// -------------------------------------------------- diseño horizontal M500 × Apple Music

private fun landscapeFullBleedFadeBrush(): Brush = Brush.horizontalGradient(
    0.0f to Color.Black,
    0.48f to Color.Black,
    0.72f to Color.Black.copy(alpha = 0.78f),
    0.88f to Color.Black.copy(alpha = 0.30f),
    1.0f to Color.Transparent,
)

@Composable
private fun LandscapeFullBleedAnimatedArtwork(
    song: Song,
    incomingSong: Song? = null,
    mixProgress: Float = 0f,
    animatedArtworkUrl: String?,
    animatedArtworkIsCanvas: Boolean = false,
    incomingAnimatedArtworkUrl: String? = null,
    incomingAnimatedArtworkIsCanvas: Boolean = false,
    onAnimatedFrame: ((Bitmap) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val artwork = rememberSongArtwork(song, 512)
    val artworkColor = rememberSongArtworkPlaceholderColor(song)
    val incomingArtwork = incomingSong?.let { rememberSongArtwork(it, 512) }
    var videoRatio by remember(animatedArtworkUrl, animatedArtworkIsCanvas) {
        mutableFloatStateOf(if (animatedArtworkIsCanvas) 9f / 16f else 1f)
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.CenterStart,
    ) {
        val targetArtWidth = (maxHeight * videoRatio.coerceAtLeast(0.4f))
            .coerceIn(maxWidth * 0.28f, maxWidth * 0.62f)
        val artWidth by animateDpAsState(
            targetValue = targetArtWidth,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
            label = "ancho canvas landscape",
        )

        Box(
            modifier = Modifier
                .width(artWidth)
                .fillMaxHeight()
                // El color de relleno debe dibujarse DENTRO de la capa del
                // fundido: si queda fuera, el DstIn no lo borra y asoma un
                // rectángulo sólido con un borde recto entre portada y fondo.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .background(artworkColor ?: Color.White.copy(alpha = 0.08f))

                    .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = landscapeFullBleedFadeBrush(),
                        blendMode = BlendMode.DstIn,
                    )
                },
        ) {
            if (artwork != null) {
                Image(
                    bitmap = artwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (incomingArtwork != null) {
                                (1f - mixProgress * 0.45f).coerceIn(0f, 1f)
                            } else {
                                1f
                            }
                        },
                )
            }

            if (incomingArtwork != null && mixProgress > 0f) {
                Image(
                    bitmap = incomingArtwork,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = mixProgress.coerceIn(0f, 1f)
                        },
                )
            }

            if (animatedArtworkUrl != null && !(incomingSong != null && mixProgress > 0f)) {
                AnimatedArtworkSurface(
                    url = animatedArtworkUrl,
                    isCanvas = animatedArtworkIsCanvas,
                    modifier = Modifier.fillMaxSize(),
                    onAspectRatioChanged = { videoRatio = it },
                    onSample = onAnimatedFrame,
                )
            }
        }
    }
}

@Composable
private fun M500LandscapePlayer(
    song: Song,
    player: Player?,
    videoMode: Boolean,
    animatedArtworkUrl: String? = null,
    isVideoFullscreen: Boolean,
    onEnterFullscreenVideo: () -> Unit,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    progress: PlaybackProgress,
    panel: PlayerPanel,
    onPanelChange: (PlayerPanel) -> Unit,
    queue: List<Song>,
    upNextQueue: List<QueueUiItem>,
    queueCurrentIndex: Int,
    onPlayUpNext: (String) -> Unit,
    onRemoveUpNext: (String) -> Unit,
    onMoveUpNext: (String, Int) -> Unit,
    onClearUpNext: () -> Unit,
    onPlayContextQueueIndex: (Int) -> Unit,
    lyrics: List<LyricLine>,
    lyricsLoading: Boolean,
    lyricsAttribution: LyricsAttribution?,
    lyricsTranslation: LyricsTranslationState,
    lyricsTranslationVisible: Boolean,
    showRomanization: Boolean,
    hasRomanization: Boolean,
    onToggleLyricsTranslation: (Boolean) -> Unit,
    onToggleRomanization: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenLyricsOptionsMenu: (Rect?) -> Unit = {},
    onOpenLyricsSource: (Rect?) -> Unit = {},
    lyricsAnimated: Boolean,
    lyricsAnimationLevel: LyricAnimationLevel,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,

    canSkipNext: Boolean = true,
    onSeek: (Long) -> Unit,
    canLikeYoutubeTrack: Boolean,
    youtubeTrackLiked: Boolean,
    youtubeLikeBusy: Boolean,
    onLikeYoutubeTrack: () -> Unit,
    onOpenOptions: () -> Unit,
    isMixing: Boolean,
    incomingSong: Song?,
    mixProgress: Float,
    playbackContextTitle: String,
    providerTrack: ProviderTrack?,
    compactPhone: Boolean = false,
    artworkModifier: Modifier,
    artworkVisible: () -> Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    accentColor: Color?,
    onOptionsAnchorChanged: (Rect) -> Unit = {},
    lyricOffsetMs: Long = 0L,
    audioQuality: AudioStreamQualityInfo? = null,
    onQualityBadgeClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val artwork = rememberSongArtwork(song, 512)
    val artworkColor = rememberSongArtworkPlaceholderColor(song)
    val incomingArtwork = incomingSong?.let { rememberSongArtwork(it, 512) }

    val closePhysics = rememberPrismalButtonPhysics()
    val optionsPhysics = rememberPrismalButtonPhysics()

    val animatedArtworkActive = !videoMode && !animatedArtworkUrl.isNullOrBlank()
    var compactControlsVisible by remember { mutableStateOf(false) }
    var landscapeControlsVisible by remember { mutableStateOf(true) }
    var wakeToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(landscapeControlsVisible, isPlaying, wakeToken) {
        if (landscapeControlsVisible && isPlaying) {
            delay(3000L)
            landscapeControlsVisible = false
        }
    }

    @Composable
    fun LandscapeControlsBlock(
        barWidth: Dp,
        compact: Boolean,
        modifier: Modifier = Modifier,
    ) {
        Column(
            modifier = modifier
                .width(barWidth)
                .pointerInput(Unit) { detectTapGestures { } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PlayerProgressBar(
                positionMs = progress.positionMs,
                durationMs = progress.durationMs,
                onSeek = onSeek,
                busy = (playWhenReady && !isPlaying) || lyricsLoading,
                mixing = isMixing,
                audioQuality = audioQuality,
                onQualityBadgeClick = onQualityBadgeClick,
                accentColor = accentColor,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DirectionalSkipButton(
                    direction = -1,
                    onClick = onPrevious,
                    description = "Anterior",
                    modifier = Modifier.size(if (compact) 42.dp else 50.dp),
                    iconSize = if (compact) 28.dp else 34.dp,
                )

                IconButton(
                    onClick = {
                        Haptics.click(context)
                        onPlayPause()
                    },
                    modifier = Modifier.size(if (compact) 48.dp else 56.dp),
                ) {
                    LioraSoftPlayPause(
                        isPlaying = playWhenReady,
                        size = if (compact) 44.dp else 52.dp,
                        tint = Color.White,
                    )
                }

                DirectionalSkipButton(
                    direction = 1,
                    onClick = onNext,
                    description = "Siguiente",
                    modifier = (Modifier.size(if (compact) 42.dp else 50.dp)).graphicsLayer { alpha = if (canSkipNext) 1f else 0.35f },
                    iconSize = if (compact) 28.dp else 34.dp,
                )
            }

            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))

            Box(modifier = Modifier.fillMaxWidth()) {
                PlayerVolumeBar(accentColor = accentColor)
            }
        }
    }

    val resolvedIndex = queueCurrentIndex.takeIf { it in queue.indices }
        ?: queue.indexOfFirst { it.id == song.id }

    val totalTracks = queue.size.coerceAtLeast(1)
    val currentTrackNumber = (resolvedIndex + 1).coerceIn(1, totalTracks)

    val displayedSong = if (incomingSong != null && mixProgress >= 0.5f) {
        incomingSong
    } else {
        song
    }

    val sourceBadgeText = remember(providerTrack?.providerId, videoMode, isMixing) {
        when {
            isMixing -> "AUTOMIX · CROSSFADE"
            videoMode -> "VÍDEO MUSICAL · HD"
            providerTrack?.providerId == "ytmusic" -> "YOUTUBE MUSIC · STREAM"
            providerTrack != null -> providerTrack.providerId.uppercase()
            else -> "AUDIO LOCAL · LOSSLESS"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(compactPhone) {
                if (compactPhone) {
                    detectTapGestures {
                        compactControlsVisible = !compactControlsVisible
                    }
                }
            }
            .padding(
                horizontal = if (compactPhone) 22.dp else 36.dp,
                vertical = if (compactPhone) 10.dp else 14.dp,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Box(
                    modifier = Modifier
                        .then(
                            if (liquidGlass) {
                                Modifier
                                    .prismalButtonScale(physics = closePhysics, pressLift = 2.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .playerGlass(
                                        backdrop = backdrop,
                                        shape = CircleShape,
                                        surfaceColor = Color.White.copy(alpha = 0.12f),
                                    )
                                    .prismalButtonPress(closePhysics)
                            } else {
                                Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.11f))
                            },
                        )
                        .clickable(onClick = onClose)
                        .semantics { contentDescription = "Minimizar reproductor" },
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.size(14.dp)) {
                        val path = Path().apply {
                            moveTo(2.dp.toPx(), 4.5.dp.toPx())
                            lineTo(size.width / 2f, 10.dp.toPx())
                            lineTo(size.width - 2.dp.toPx(), 4.5.dp.toPx())
                        }
                        drawPath(
                            path = path,
                            color = Color.White.copy(alpha = 0.90f),
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                }

                if (!compactPhone) {
                    Column {
                        Text(
                            text = "REPRODUCIENDO DE",
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        )
                        Text(
                            text = playingFromContext(displayedSong, playbackContextTitle),
                            color = Color.White.copy(alpha = 0.84f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }



            Row(
                modifier = Modifier
                    .height(38.dp)
                    .clip(CircleShape)
                    .then(
                        if (liquidGlass) {
                            Modifier.playerGlass(
                                backdrop = backdrop,
                                shape = CircleShape,
                                surfaceColor = Color.White.copy(alpha = 0.12f),
                            )
                        } else {
                            Modifier
                                .background(Color.White.copy(alpha = 0.11f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.16f), CircleShape)
                        },
                    )
                    .padding(horizontal = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (!compactPhone && canLikeYoutubeTrack) {
                    CircleToggle(
                        active = youtubeTrackLiked,
                        icon = if (youtubeTrackLiked) {
                            LioraUiIcons.HeartFilled
                        } else {
                            LioraUiIcons.HeartOutline
                        },
                        description = "Me gusta",
                        onClick = onLikeYoutubeTrack,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        accentColor = accentColor,
                        busy = youtubeLikeBusy,
                        size = 30.dp,
                        iconSize = 17.dp,
                        shape = CircleShape,
                    )
                }

                CircleToggle(
                    active = panel == PlayerPanel.Lyrics,
                    icon = if (panel == PlayerPanel.Lyrics) {
                        LyricsQuoteBubbleFill
                    } else {
                        LyricsQuoteBubble
                    },
                    description = "Letras",
                    onClick = {
                        onPanelChange(
                            if (panel == PlayerPanel.Lyrics) PlayerPanel.Artwork else PlayerPanel.Lyrics,
                        )
                    },
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    accentColor = accentColor,
                    busy = lyricsLoading,
                    enabled = lyrics.isNotEmpty() || lyricsLoading,
                    size = 30.dp,
                    iconSize = 17.dp,
                    shape = CircleShape,
                    enablePhysics = false,
                )

                CircleToggle(
                    active = panel == PlayerPanel.Queue,
                    icon = LioraTransportIcons.Queue,
                    description = "Cola",
                    onClick = {
                        onPanelChange(
                            if (panel == PlayerPanel.Queue) PlayerPanel.Artwork else PlayerPanel.Queue,
                        )
                    },
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    accentColor = accentColor,
                    size = 30.dp,
                    iconSize = 17.dp,
                    shape = CircleShape,
                    enablePhysics = false,
                )

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(16.dp)
                        .background(Color.White.copy(alpha = 0.18f)),
                )

                Box(
                    modifier = Modifier
                        .prismalButtonScale(physics = optionsPhysics, pressLift = 1.5.dp)
                        .size(30.dp)
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) onOptionsAnchorChanged(coords.boundsInWindow())
                        }
                        .clip(CircleShape)
                        .clickable(onClick = onOpenOptions),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LioraIcons.Rounded.MoreHoriz,
                        contentDescription = "Opciones del reproductor",
                        tint = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = if (compactPhone) 4.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (compactPhone) 22.dp else 34.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(if (compactPhone) 0.46f else 0.42f)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                val leftColumnWidth = maxWidth
                val leftColumnHeight = maxHeight

                if (animatedArtworkActive) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(artworkModifier)
                                .graphicsLayer { alpha = 0f },
                        )

                        val showControls = if (compactPhone) compactControlsVisible else true
                        Column(modifier = Modifier.align(Alignment.BottomCenter)) {
                            AnimatedVisibility(
                                visible = showControls,
                                enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                        slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 6 },
                                exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 6 },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(leftColumnWidth)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color.Black.copy(alpha = 0.18f),
                                                    Color.Black.copy(alpha = 0.56f),
                                                ),
                                            ),
                                        )
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                ) {
                                    LandscapeControlsBlock(
                                        barWidth = leftColumnWidth - 20.dp,
                                        compact = compactPhone,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val availableArtHeight = leftColumnHeight
                        val baseSquareSize = minOf(leftColumnWidth, availableArtHeight)
                        val staticSquareSize = baseSquareSize

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            val mediaW = if (videoMode) leftColumnWidth else staticSquareSize
                            val mediaH = if (videoMode) {
                                (leftColumnWidth * (9f / 16f)).coerceAtMost(availableArtHeight)
                            } else {
                                staticSquareSize
                            }
                            val cardShape =
                                RoundedCornerShape(if (compactPhone) 18.dp else 22.dp)

                            Box(
                                modifier = Modifier
                                    .size(width = mediaW, height = mediaH)
                                    .then(artworkModifier)
                                    .graphicsLayer { alpha = if (artworkVisible()) 1f else 0f }
                                    .clip(cardShape)
                                    .background(artworkColor ?: Color.White.copy(alpha = 0.08f))
                                    .border(
                                        0.75.dp,
                                        Color.White.copy(alpha = 0.20f),
                                        cardShape
                                    )
                                    .clickable {
                                        landscapeControlsVisible = !landscapeControlsVisible
                                        if (landscapeControlsVisible) wakeToken += 1
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (videoMode && player != null) {
                                    VideoPlayerSurface(
                                        player = player,
                                        active = !isVideoFullscreen,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(10.dp)
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.56f))
                                            .border(
                                                0.75.dp,
                                                Color.White.copy(alpha = 0.22f),
                                                CircleShape
                                            )
                                            .clickable(onClick = onEnterFullscreenVideo),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = LioraIcons.Rounded.Fullscreen,
                                            contentDescription = "Pantalla completa",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                } else if (artwork != null) {
                                    val outgoingScale =
                                        if (incomingArtwork != null && mixProgress > 0f) {
                                            1f - 0.03f * mixProgress
                                        } else {
                                            1f
                                        }
                                    Image(
                                        bitmap = artwork,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                alpha =
                                                    if (incomingArtwork != null && mixProgress > 0f) {
                                                        1f - mixProgress
                                                    } else {
                                                        1f
                                                    }
                                                scaleX = outgoingScale
                                                scaleY = outgoingScale
                                            },
                                    )
                                    if (incomingArtwork != null && mixProgress > 0f) {
                                        val incomingScale = 0.97f + 0.03f * mixProgress
                                        Image(
                                            bitmap = incomingArtwork,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    alpha = mixProgress
                                                    scaleX = incomingScale
                                                    scaleY = incomingScale
                                                },
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = LioraIcons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.45f),
                                        modifier = Modifier.size(56.dp),
                                    )
                                }

                                if (!videoMode && !(incomingArtwork != null && mixProgress > 0f)) {
                                    AnimatedArtworkSurface(
                                        url = animatedArtworkUrl,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(if (compactPhone) 0.54f else 0.58f)
                    .fillMaxHeight(),
            ) {
                AnimatedContent(
                    targetState = panel,
                    transitionSpec = {
                        (
                                fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                        slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 18 }
                                ) togetherWith (
                                fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 18 }
                                )
                    },
                    label = "m500-apple-panel-content",
                    modifier = Modifier.fillMaxSize(),
                ) { activePanel ->
                    when (activePanel) {
                        PlayerPanel.Artwork -> {
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val rightWidth = maxWidth
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = displayedSong.title,
                                        color = Color.White,
                                        fontSize = if (compactPhone) 22.sp else 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.4).sp,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Spacer(Modifier.height(7.dp))

                                    val subtitle = buildString {
                                        append(displayedSong.displayArtist)
                                        if (displayedSong.album.isValidPlayerAlbumLabel()) {
                                            append("  ·  ")
                                            append(displayedSong.album)
                                        }
                                    }
                                    Text(
                                        text = subtitle,
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = if (compactPhone) 13.5.sp else 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Spacer(Modifier.height(16.dp))

                                    AnimatedVisibility(
                                        visible = landscapeControlsVisible,
                                        enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                                        exit = fadeOut(tween(180)) + shrinkVertically(tween(180)),
                                    ) {
                                        LandscapeControlsBlock(
                                            barWidth = rightWidth - 16.dp,
                                            compact = compactPhone,
                                        )
                                    }
                                }

                                if (!compactPhone) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(bottom = 2.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AnimatedVisibility(
                                            visible = isMixing,
                                            enter = fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.9f),
                                            exit = fadeOut(tween(400)) + scaleOut(tween(400), targetScale = 0.9f),
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(Color.White.copy(alpha = 0.14f))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = LioraIcons.Filled.GraphicEq,
                                                    contentDescription = null,
                                                    tint = Color.White.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(11.dp),
                                                )
                                                Text(
                                                    text = "AutoMix",
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 0.4.sp,
                                                )
                                            }
                                        }

                                        Text(
                                            text = "$currentTrackNumber / $totalTracks",
                                            color = Color.White.copy(alpha = 0.45f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = sourceBadgeText,
                                            color = Color.White.copy(alpha = 0.50f),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.8.sp,
                                        )
                                    }
                                }
                            }
                        }

                        PlayerPanel.Lyrics -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                if (lyricsLoading || lyrics.isEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (lyricsLoading) {
                                            CircularProgressIndicator(
                                                color = Color.White.copy(alpha = 0.78f),
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(24.dp),
                                            )
                                        } else {
                                            Text(
                                                text = "No hay letras para esta canción",
                                                color = Color.White.copy(alpha = 0.55f),
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                } else {
                                    LyraLyricsDisplay(
                                        lyrics = lyrics,
                                        positionMs = (progress.positionMs + lyricOffsetMs).coerceAtLeast(0L),
                                        isPlaying = isPlaying,
                                        animationsEnabled = lyricsAnimated,
                                        animationLevel = lyricsAnimationLevel,
                                        onSeek = onSeek,
                                        showTranslation = lyricsTranslationVisible,
                                        showRomanization = showRomanization,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth(),
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        LyricsLanguageButton(
                                            hasRomanization = hasRomanization,
                                            showTranslation = lyricsTranslationVisible,
                                            showRomanization = showRomanization,
                                            translating = lyricsTranslation is LyricsTranslationState.Translating,
                                            onToggleTranslation = {
                                                onToggleLyricsTranslation(!lyricsTranslationVisible)
                                            },
                                            onToggleRomanization = onToggleRomanization,
                                            liquidGlass = liquidGlass,
                                            backdrop = backdrop,
                                        )
                                        if (lyricsAttribution != null) {
                                            var landscapeCreditsAnchor by remember { mutableStateOf<Rect?>(null) }
                                            LyricsCreditsButton(
                                                onClick = { onOpenLyricsOptionsMenu(landscapeCreditsAnchor) },
                                                liquidGlass = liquidGlass,
                                                backdrop = backdrop,
                                                modifier = Modifier.onGloballyPositioned { coords ->
                                                    if (coords.isAttached) landscapeCreditsAnchor = coords.boundsInWindow()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        PlayerPanel.Queue -> {
                            M500LandscapeQueue(
                                currentSong = song,
                                queue = queue,
                                upNextQueue = upNextQueue,
                                resolvedContextIndex = resolvedIndex,
                                onPlayUpNext = onPlayUpNext,
                                onRemoveUpNext = onRemoveUpNext,
                                onMoveUpNext = onMoveUpNext,
                                onClearUpNext = onClearUpNext,
                                onPlayContextQueueIndex = onPlayContextQueueIndex,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun M500ScrubberBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    mixing: Boolean = false,
    compact: Boolean = false,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val rawFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    var isInteracting by remember { mutableStateOf(false) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    val displayFraction = draggingFraction ?: rawFraction
    val markerCoral = Color(0xFFFF4757)

    val trackHeight by animateDpAsState(
        targetValue = if (isInteracting) (if (compact) 4.dp else 5.dp) else (if (compact) 2.5.dp else 3.dp),
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "m500-track-height",
    )
    val needleHeight by animateDpAsState(
        targetValue = if (isInteracting) (if (compact) 20.dp else 28.dp) else (if (compact) 15.dp else 21.dp),
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "m500-needle-height",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val shownMs = (safeDuration * displayFraction).toLong()
            Text(
                text = formatTime(shownMs),
                color = Color.White.copy(alpha = if (isInteracting) 0.96f else 0.76f),
                fontSize = if (compact) 9.5.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = formatTime(safeDuration),
                color = Color.White.copy(alpha = 0.72f),
                fontSize = if (compact) 9.5.sp else 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (compact) 22.dp else 30.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        isInteracting = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isInteracting = false
                        }
                    }
                }
                .pointerInput(safeDuration) {
                    detectTapGestures { pos ->
                        val f = (pos.x / size.width).coerceIn(0f, 1f)
                        currentOnSeek((safeDuration * f).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { pos ->
                            draggingFraction = (pos.x / size.width).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, delta ->
                            change.consume()
                            draggingFraction = ((draggingFraction ?: 0f) + delta / size.width)
                                .coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            draggingFraction?.let { currentOnSeek((safeDuration * it).toLong()) }
                            draggingFraction = null
                        },
                        onDragCancel = { draggingFraction = null },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.22f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(displayFraction)
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (mixing) 0.95f else 0.88f)),
            )
            Row(
                modifier = Modifier.offset(
                    x = (maxWidth * displayFraction - 2.dp).coerceIn(0.dp, (maxWidth - 8.dp).coerceAtLeast(0.dp)),
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(if (compact) 3.dp else 3.5.dp)
                        .height(needleHeight)
                        .clip(CircleShape)
                        .background(markerCoral),
                )
                Spacer(Modifier.width(2.dp))
                Box(
                    modifier = Modifier
                        .width(if (compact) 1.5.dp else 2.dp)
                        .height(needleHeight * 0.46f)
                        .clip(CircleShape)
                        .background(markerCoral.copy(alpha = 0.72f)),
                )
            }
        }
    }
}

@Composable
private fun M500LandscapeQueue(
    currentSong: Song,
    queue: List<Song>,
    upNextQueue: List<QueueUiItem>,
    resolvedContextIndex: Int,
    onPlayUpNext: (String) -> Unit,
    onRemoveUpNext: (String) -> Unit,
    onMoveUpNext: (String, Int) -> Unit,
    onClearUpNext: () -> Unit,
    onPlayContextQueueIndex: (Int) -> Unit,
) {
    val contextSongs = if (resolvedContextIndex >= 0) {
        queue.drop(resolvedContextIndex + 1)
    } else {
        queue.filterNot { it.id == currentSong.id }
    }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val latestUpNext by rememberUpdatedState(upNextQueue)
    val latestMove by rememberUpdatedState(onMoveUpNext)
    val fallbackRowHeightPx = with(density) { 62.dp.toPx() }

    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingInitialOffsetPx by remember { mutableFloatStateOf(0f) }
    var draggingItemHeightPx by remember { mutableFloatStateOf(fallbackRowHeightPx) }
    var draggingPointerDeltaPx by remember { mutableFloatStateOf(0f) }

    fun updateDropTarget(activeId: String) {
        val currentItems = latestUpNext
        val fromIndex = currentItems.indexOfFirst { it.id == activeId }
        if (fromIndex < 0) return

        val remaining = currentItems.filterNot { it.id == activeId }
        if (remaining.isEmpty()) return

        val visibleByKey = listState.layoutInfo.visibleItemsInfo.associateBy { it.key.toString() }
        val draggedCenter = draggingInitialOffsetPx + draggingPointerDeltaPx + draggingItemHeightPx / 2f

        val visibleCandidates = remaining.mapIndexedNotNull { remainingIndex, item ->
            val info = visibleByKey["m500-manual-${item.id}"] ?: return@mapIndexedNotNull null
            Triple(remainingIndex, info.offset + info.size / 2f, item.id)
        }.sortedBy { it.second }

        val destination = visibleCandidates.firstOrNull { draggedCenter < it.second }?.first
            ?: visibleCandidates.lastOrNull()?.first?.plus(1)
            ?: return
        val safeDestination = destination.coerceIn(0, remaining.size)

        if (safeDestination != fromIndex) {
            latestMove(activeId, safeDestination - fromIndex)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        item(key = "m500-upnext-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (upNextQueue.isNotEmpty()) {
                        "Siguiente en la cola (${upNextQueue.size})"
                    } else {
                        "Siguiente en reproducción"
                    },
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (upNextQueue.isNotEmpty()) {
                    Text(
                        text = "Limpiar",
                        color = Color.White.copy(alpha = 0.84f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onClearUpNext)
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                    )
                }
            }
        }

        itemsIndexed(
            items = upNextQueue,
            key = { _, item -> "m500-manual-${item.id}" },
        ) { _, item ->
            val isDragging = draggingId == item.id
            val rowInfo = if (isDragging) {
                listState.layoutInfo.visibleItemsInfo.firstOrNull {
                    it.key.toString() == "m500-manual-${item.id}"
                }
            } else {
                null
            }
            val currentDragOffset = if (isDragging && rowInfo != null) {
                draggingInitialOffsetPx + draggingPointerDeltaPx - rowInfo.offset
            } else {
                0f
            }
            QueueSongRow(
                song = item.song,
                modifier = Modifier.animateItem(
                    fadeInSpec = tween(170, easing = FastOutSlowInEasing),
                    placementSpec = if (isDragging) snap() else spring(dampingRatio = 0.76f, stiffness = 460f),
                    fadeOutSpec = tween(120),
                ),
                onClick = { onPlayUpNext(item.id) },
                onRemove = { onRemoveUpNext(item.id) },
                isDragging = isDragging,
                dragOffsetY = currentDragOffset,
                onDragStart = {
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                        it.key.toString() == "m500-manual-${item.id}"
                    }
                    draggingId = item.id
                    draggingInitialOffsetPx = info?.offset?.toFloat() ?: 0f
                    draggingItemHeightPx = info?.size?.toFloat() ?: fallbackRowHeightPx
                    draggingPointerDeltaPx = 0f
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onDrag = { amount ->
                    if (draggingId == item.id) {
                        draggingPointerDeltaPx += amount
                        updateDropTarget(item.id)
                    }
                },
                onDragEnd = {
                    scope.launch {
                        updateDropTarget(item.id)
                        draggingId = null
                        draggingPointerDeltaPx = 0f
                    }
                },
            )
        }

        itemsIndexed(
            items = contextSongs,
            key = { index, song -> "m500-ctx-$index-${song.id}" },
        ) { index, song ->
            QueueSongRow(
                song = song,
                onClick = { onPlayContextQueueIndex(resolvedContextIndex + index + 1) },
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun rememberAnimatedArtworkFrame(
    url: String?,
    active: Boolean,
    isPlaying: Boolean,
    preloadOnly: Boolean = false,
    isCanvas: Boolean = false,
    sizePx: Int = 512,
    fps: Int = 30,
): ImageBitmap? {
    if (url.isNullOrBlank() || (!active && !preloadOnly)) return null
    val context = LocalContext.current
    val player = remember(url) { CanvasPlayerCache.obtain(context, url) }
    val textureView = remember(context, url) {
        TextureView(context).apply {
            alpha = 0.01f
            isOpaque = false
        }
    }
    var frame by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    var hasRenderedFirstFrame by remember(player, textureView) { mutableStateOf(false) }

    fun captureFrame(): ImageBitmap? {
        if (!textureView.isAvailable) return null
        val vs = player.videoSize
        val outW: Int
        val outH: Int
        if (vs.width > 0 && vs.height > 0) {
            val ratio = (vs.width * vs.pixelWidthHeightRatio) / vs.height.toFloat()
            if (ratio >= 1f) {
                outW = sizePx
                outH = (sizePx / ratio).roundToInt().coerceAtLeast(1)
            } else {
                outH = sizePx
                outW = (sizePx * ratio).roundToInt().coerceAtLeast(1)
            }
        } else if (isCanvas) {
            outH = sizePx
            outW = (sizePx * 9f / 16f).roundToInt().coerceAtLeast(1)
        } else {
            outW = sizePx
            outH = sizePx
        }
        val bmp = runCatching { textureView.getBitmap(outW, outH) }.getOrNull() ?: return null
        return if (!bmp.isRecycled) bmp.asImageBitmap() else null
    }

    LaunchedEffect(player, active, isPlaying) {
        player.playWhenReady = active && isPlaying
    }

    DisposableEffect(player, textureView) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }
        }
        player.addListener(listener)
        player.setVideoTextureView(textureView)
        onDispose {
            player.removeListener(listener)
            player.clearVideoTextureView(textureView)
        }
    }

    AndroidView(
        factory = { textureView },
        modifier = Modifier.size(1.dp),
    )

    LaunchedEffect(textureView, active, isPlaying, preloadOnly, hasRenderedFirstFrame, isCanvas, sizePx, fps) {
        if (!hasRenderedFirstFrame) return@LaunchedEffect
        if (active) {
            val intervalMs = (1000L / fps.coerceIn(10, 60))
            while (isActive) {
                if (isPlaying || frame == null) {
                    captureFrame()?.let { frame = it }
                }
                delay(intervalMs)
            }
        } else if (preloadOnly && frame == null) {
            while (isActive && frame == null) {
                captureFrame()?.let {
                    frame = it
                    break
                }
                delay(150L)
            }
        }
    }

    return frame
}

private fun toSoftwareBitmap(src: android.graphics.Bitmap): android.graphics.Bitmap? {
    if (src.isRecycled || src.width <= 0 || src.height <= 0) return null
    return if (
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
        src.config == android.graphics.Bitmap.Config.HARDWARE
    ) {
        runCatching { src.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull()
    } else {
        src
    }
}

private fun drawBitmapCenterCrop(
    canvas: android.graphics.Canvas,
    src: android.graphics.Bitmap,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    extraScale: Float = 1f,
    paint: android.graphics.Paint,
) {
    val dstW = right - left
    val dstH = bottom - top
    val srcW = src.width.toFloat()
    val srcH = src.height.toFloat()
    if (dstW <= 0f || dstH <= 0f || srcW <= 0f || srcH <= 0f) return
    val scale = maxOf(dstW / srcW, dstH / srcH) * extraScale
    val drawW = srcW * scale
    val drawH = srcH * scale
    val dx = left + (dstW - drawW) * 0.5f
    val dy = top + (dstH - drawH) * 0.5f
    canvas.save()
    canvas.clipRect(left, top, right, bottom)
    canvas.drawBitmap(src, null, android.graphics.RectF(dx, dy, dx + drawW, dy + drawH), paint)
    canvas.restore()
}

private fun composeNormalPlayerSceneBitmap(
    outW: Int,
    outH: Int,
    screenW: Float,
    screenH: Float,
    cover: ImageBitmap?,
    seedColor: Color?,
    style: PlayerBackground,
    capturedKawarpBg: Bitmap?,
    heroLeftPx: Float,
    heroTopPx: Float,
    heroWidthPx: Float,
    heroHeightPx: Float,
    heroRadiusPx: Float,
    isFullBleed: Boolean,
): ImageBitmap? {
    if (outW <= 0 || outH <= 0 || screenW <= 0f || screenH <= 0f) return null
    return runCatching {
        val out = android.graphics.Bitmap.createBitmap(outW, outH, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        val filterPaint = android.graphics.Paint(
            android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG,
        )
        val safeCover = cover?.asAndroidBitmap()?.let(::toSoftwareBitmap)
        val safeKawarp = capturedKawarpBg?.let(::toSoftwareBitmap)

        // 1. Fondo igual al del reproductor actual
        when {
            style == PlayerBackground.Kawarp && safeKawarp != null -> {
                drawBitmapCenterCrop(canvas, safeKawarp, 0f, 0f, outW.toFloat(), outH.toFloat(), 1f, filterPaint)
            }
            style == PlayerBackground.Blurry && safeCover != null -> {
                canvas.drawColor((seedColor ?: Color.Black).toArgb())
                val w1 = 48
                val h1 = (w1 * outH / outW.toFloat()).roundToInt().coerceAtLeast(16)
                val w2 = 14
                val h2 = (w2 * outH / outW.toFloat()).roundToInt().coerceAtLeast(10)
                val step1 = android.graphics.Bitmap.createBitmap(w1, h1, android.graphics.Bitmap.Config.ARGB_8888)
                val c1 = android.graphics.Canvas(step1)
                drawBitmapCenterCrop(c1, safeCover, 0f, 0f, w1.toFloat(), h1.toFloat(), 1.25f, filterPaint)
                val step2 = android.graphics.Bitmap.createScaledBitmap(step1, w2, h2, true)
                if (step2 !== step1) step1.recycle()
                canvas.drawBitmap(step2, null, android.graphics.Rect(0, 0, outW, outH), filterPaint)
                step2.recycle()
                canvas.drawColor(android.graphics.Color.argb(97, 0, 0, 0))
            }
            else -> {
                val surface = seedColor?.let(::mutedSurface) ?: AtmosphereFallback
                val topColor = lerp(surface, Color.White, 0.05f)
                val bottomColor = lerp(surface, Color.Black, 0.24f)
                val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.LinearGradient(
                        0f,
                        0f,
                        0f,
                        outH.toFloat(),
                        intArrayOf(topColor.toArgb(), surface.toArgb(), bottomColor.toArgb()),
                        floatArrayOf(0f, 0.55f, 1f),
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)
                val shadePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    shader = android.graphics.RadialGradient(
                        outW * 0.68f,
                        outH * 1.02f,
                        maxOf(outW, outH).toFloat(),
                        intArrayOf(android.graphics.Color.argb(51, 0, 0, 0), android.graphics.Color.TRANSPARENT),
                        floatArrayOf(0f, 1f),
                        android.graphics.Shader.TileMode.CLAMP,
                    )
                }
                canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), shadePaint)
            }
        }

        // 2. Portada en su posicion y tamano reales (sin agrandarla)
        if (isFullBleed && safeCover != null) {
            val layerBounds = android.graphics.RectF(0f, 0f, outW.toFloat(), outW.toFloat())
            val saveCount = canvas.saveLayer(layerBounds, null)
            drawBitmapCenterCrop(canvas, safeCover, 0f, 0f, outW.toFloat(), outW.toFloat(), 1f, filterPaint)
            val maskPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
                shader = android.graphics.LinearGradient(
                    0f,
                    outW * 0.55f,
                    0f,
                    outW.toFloat(),
                    intArrayOf(android.graphics.Color.BLACK, android.graphics.Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    android.graphics.Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(layerBounds, maskPaint)
            canvas.restoreToCount(saveCount)
        } else {
            val sx = outW / screenW
            val sy = outH / screenH
            val rect = android.graphics.RectF(
                heroLeftPx * sx,
                heroTopPx * sy,
                (heroLeftPx + heroWidthPx) * sx,
                (heroTopPx + heroHeightPx) * sy,
            )
            val radius = (heroRadiusPx * sx).coerceAtLeast(0f)
            val shadowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(64, 0, 0, 0)
                setShadowLayer(18f * sx, 0f, 8f * sx, android.graphics.Color.argb(90, 0, 0, 0))
            }
            canvas.drawRoundRect(rect, radius, radius, shadowPaint)

            val clipPath = android.graphics.Path().apply {
                addRoundRect(rect, radius, radius, android.graphics.Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            if (safeCover != null) {
                drawBitmapCenterCrop(canvas, safeCover, rect.left, rect.top, rect.right, rect.bottom, 1f, filterPaint)
            } else {
                val placeholderPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(24, 255, 255, 255)
                }
                canvas.drawRect(rect, placeholderPaint)
            }
            canvas.restore()
        }

        out.asImageBitmap()
    }.getOrNull()
}
