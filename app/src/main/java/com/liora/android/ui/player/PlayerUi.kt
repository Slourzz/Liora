package com.liora.android.ui.player

import com.liora.android.ui.haptics.Haptics

import android.app.Activity
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.zIndex
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import androidx.core.view.WindowCompat
import androidx.media3.common.Player
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.model.LyricLine
import com.liora.android.data.model.LyricsAttribution
import com.liora.android.data.model.Song
import com.liora.android.data.playlists.LioraPlaylist
import com.liora.android.data.playlists.PlaylistTrack
import com.liora.android.extensions.model.ProviderTrack
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.ui.components.LyricsCreditsSheet
import com.liora.android.ui.components.PlayPauseMorphIcon
import com.liora.android.ui.components.TranslationErrorDialog
import com.liora.android.ui.components.prismalButtonPress
import com.liora.android.ui.components.prismalButtonScale
import com.liora.android.ui.components.rememberPrismalButtonPhysics
import com.liora.android.ui.components.rememberSongArtwork
import com.liora.android.ui.components.SmartArtwork
import com.liora.android.ui.components.shimmerWhileWorking
import com.liora.android.ui.lyrics.lyrics.lyra.LyraLyricsDisplay
import com.liora.android.ui.lyrics.lyrics.lyra.LyraSingleLinePreview
import com.liora.android.ui.lyrics.lyrics.lyra.renderer.romanizationText
import com.liora.android.ui.viewmodel.AutoMixVisualState
import com.liora.android.ui.viewmodel.LyricsTranslationState
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.ui.components.LioraGlassMenu
import com.liora.android.ui.components.LioraGlassMenuItem
import com.liora.android.ui.components.lioraMenuAnchor
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.liora.android.ui.components.backdrop.highlight.Highlight
import com.liora.android.ui.components.drawLioraGlassMaterial
import com.liora.android.ui.theme.isDark
import com.liora.android.ui.viewmodel.PlaybackProgress
import com.liora.android.ui.viewmodel.QueueUiItem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.liora.android.R

/** Milisegundos que tarda la superficie en pasar de una portada a otra. */
private const val AtmosphereTransitionMs = 650

/** Cuánto color de la portada pasa al fondo sólido, y entre qué topes. */
private const val SurfaceSaturation = 0.70f
private const val SurfaceSaturationMin = 0.07f
private const val SurfaceSaturationMax = 0.40f

/** Luz del fondo sólido: se asienta a media luz, venga de donde venga. */
private const val SurfaceLightnessGain = 0.62f
private const val SurfaceLightnessBase = 0.22f
private const val SurfaceLightnessMin = 0.40f
private const val SurfaceLightnessMax = 0.62f

/**
 * Muelle compartido para el panel y la portada: sin rebote y con una respuesta
 * firme pero amortiguada. La portada lee el mismo progreso del panel, por lo
 * que no ejecuta una segunda animación independiente.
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
 * apretarlo contra la portada. La portada se queda donde está: el aire que
 * sobra se va al borde de abajo, que no estorba.
 */
private val PlayerDetailsLift = 30.dp

/**
 * Cuánto se encoge la portada al pausar. Un suspiro, no un salto: al volver
 * el play recupera su tamaño con la misma calma.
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
 *
 * [strength] 0 = sin fundido (todo opaco), 1 = fundido completo.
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
private const val MiniCoverRadius = 12f
private const val HeroCoverRadius = 14f
private const val HeaderCoverRadius = 12f

/** El botón de idioma de la letra y el aire que deja sobre la barra. */
private val LyricsLanguageButtonSize = 36.dp
private val LyricsLanguageButtonGap = 10.dp

/** Cuánto esperan los controles en las letras antes de retirarse solos. */
private const val LyricsControlsTimeoutMs = 4_000L

/**
 * La plaza que ocupa una portada: dónde está y cómo de grande. Cada destino
 * de la copia —la barra, el bloque superior de letras y cola y la portada
 * grande del reproductor central— es una de estas.
 */
private data class CoverRect(
    val pos: Offset,
    val size: Size,
    /** Radio de las esquinas, en dp, para que el viaje también lo cambie. */
    val radius: Float,
)

/** El vuelo de la portada: la plaza que ocupa la copia y su radio. */
private data class CoverFlight(
    val rect: CoverRect,
    val radius: Float,
)

/**
 * El progreso ya viene suavizado por el spring del panel cuando la transición
 * es automática, y es 1:1 con el dedo cuando se arrastra. No aplicar una segunda
 * curva aquí: hacerlo introduce retraso y aceleraciones no deseadas en la portada.
 */
private fun coverMorphProgress(t: Float): Float = t.coerceIn(0f, 1f)

/** Interpola dos plazas con una curva suave de entrada y salida. */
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
        radius = a.radius + (b.radius - a.radius) * progress,
    )
}

/** Interpola dos radios con la misma curva del movimiento de la portada. */
private fun lerpRadius(a: Float, b: Float, t: Float): Float {
    val progress = coverMorphProgress(t)
    return a + (b - a) * progress
}

/**
 * Cristal de los controles del reproductor.
 *
 * Usa PrismalAGSL para copiar la atmósfera de la portada, aplicar vibrancy y
 * desenfoque, refractar el canto y dibujar el brillo especular. La forma y el
 * tamaño llegan intactos desde cada control.
 */
@Composable
private fun Modifier.playerGlass(
    backdrop: PrismalBackdrop,
    shape: Shape,
    surfaceColor: Color,
    /** Cuánto brilla el canto del cristal: menos, cuando el control está apagado. */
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
 *
 * Es el mismo lenguaje del reproductor de Cloud —portada grande, controles
 * semi transparentes, panel de cola y modo inmersivo— adaptado a las piezas
 * que Liora ya tiene: su morfología de reproducir/pausar, su portada de 512 px
 * y el análisis de color del álbum. Encima vive la atmósfera: la portada hecha
 * manchas de color que se mecen despacio —el warp de kawarp— mientras la
 * música suena, y que se quedan quietas al pausar.
 *
 * La entrada y la salida son un viaje compartido con la barra del mini
 * reproductor: el cuerpo se despliega desde ella y la portada viaja como si
 * fuera la misma imagen, con los detalles apareciendo por su cuenta. Al
 * cerrar, todo recorre el camino a la inversa.
 */
@Composable
fun LioraFullPlayer(
    song: Song,
    isPlaying: Boolean,
    /**
     * La intención de sonar. El botón de reproducir/pausar la mira: mientras
     * la canción carga todavía no suena, pero va a sonar, y el icono tiene que
     * prometer la pausa y no el play.
     */
    playWhenReady: Boolean = isPlaying,
    progress: PlaybackProgress,
    queue: List<Song>,
    isMixing: Boolean = false,
    mixVisualState: AutoMixVisualState = AutoMixVisualState(),
    /** Inserciones manuales que tienen prioridad sobre el álbum o playlist. */
    upNextQueue: List<QueueUiItem> = emptyList(),
    /** Índice de la pista actual dentro del contexto (no de la cola manual). */
    queueCurrentIndex: Int = -1,
    onPlayUpNext: (String) -> Unit = {},
    onRemoveUpNext: (String) -> Unit = {},
    onMoveUpNext: (String, Int) -> Unit = { _, _ -> },
    onClearUpNext: () -> Unit = {},
    onPlayContextQueueIndex: (Int) -> Unit = {},
    /** Letras sincronizadas, si la fuente de la canción las trae. */
    lyrics: List<LyricLine> = emptyList(),
    /** Verdadero mientras se buscan las letras de la canción actual. */
    lyricsLoading: Boolean = false,
    /** Proveedor y créditos de las letras, para la atribución del panel. */
    lyricsAttribution: LyricsAttribution? = null,
    /** En qué punto está la traducción de la letra. */
    lyricsTranslation: LyricsTranslationState = LyricsTranslationState.Idle,
    /** El error de traducción pendiente de enseñar, si lo hay. */
    translationError: String? = null,
    /** Cierra el diálogo de error. */
    onDismissTranslationError: () -> Unit = {},
    /** Si la letra que se ve es la traducida. */
    lyricsTranslationVisible: Boolean = false,
    /** Pide la letra traducida u original. */
    onToggleLyricsTranslation: (Boolean) -> Unit = {},
    /** Nivel de animación de las letras: Simple, Normal o Exagerada. */
    lyricsAnimationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    /** Flujo heredado del botón de añadir a playlist de la portada. */
    onAddToPlaylist: () -> Unit = {},
    /** Playlists del usuario para el selector integrado en Opciones. */
    playlists: List<LioraPlaylist> = emptyList(),
    /** Identidad de la canción actual tal como se guarda en las playlists. */
    currentPlaylistTrack: PlaylistTrack? = null,
    /** Confirma las playlists elegidas sin salir del reproductor. */
    onAddToPlaylists: (Set<String>) -> Unit = {},
    /** Marca la pista actual como Me gusta en YouTube Music. */
    onLikeYoutubeTrack: () -> Unit = {},
    canLikeYoutubeTrack: Boolean = false,
    youtubeTrackLiked: Boolean = false,
    youtubeLikeBusy: Boolean = false,
    /** Cuenta atrás del temporizador de apagado, en milisegundos. */
    sleepTimerRemainingMs: Long = 0L,
    /** Inicia el temporizador; false si el controlador no admite ajustar su ganancia. */
    onStartSleepTimer: (Int) -> Boolean = { false },
    onCancelSleepTimer: () -> Unit = {},
    providerTrack: ProviderTrack? = null,
    onDownloadSong: () -> Unit = {},
    onStartRadio: () -> Unit = {},
    onOpenAlbum: () -> Unit = {},
    onOpenArtist: () -> Unit = {},
    onAddToLikes: () -> Unit = {},
    onAddToQueue: () -> Unit = {},
    onPlayNext: () -> Unit = {},
    /** Qué se ve detrás de la portada: el campo vivo o un color sólido. */
    backgroundStyle: PlayerBackground = PlayerBackground.Kawarp,
    /** Dock compartido entre la portada del mini reproductor y la hoja. */
    dock: PlayerDock,
    /** Distancia, en píxeles, que recorre la hoja desde el borde inferior. */
    sheetTravelPx: Float,
    /** Preferencia persistente de portada a sangre (BitChord fullBleedArtwork). */
    fullBleedArtwork: Boolean = true,
    onFullBleedArtworkChange: (Boolean) -> Unit = {},
    /** Última superficie del reproductor: MAIN, LYRICS o QUEUE. */
    initialPlayerScreen: String = "MAIN",
    onPlayerScreenChange: (String) -> Unit = {},
    /** Progreso del despliegue: 0 es la hoja fuera de pantalla y 1 abierta. */
    unfold: Animatable<Float, AnimationVector1D>,
    /** Indica cuándo existe una copia compartida válida de la portada. */
    onCoverFlightStateChange: (Boolean) -> Unit = {},
    /** El tema Glass activa el material de cristal en los controles. */
    liquidGlass: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    // 0 = hoja completamente fuera de la pantalla; 1 = hoja abierta.
    // Esta misma fracción conduce el panel y PlayerDock.
    val sheetOffsetPx = { sheetTravelPx * (1f - unfold.value.coerceIn(0f, 1f)) }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnCoverFlightStateChange by rememberUpdatedState(onCoverFlightStateChange)
    val currentOnFullBleedArtworkChange by rememberUpdatedState(onFullBleedArtworkChange)
    val currentOnPlayerScreenChange by rememberUpdatedState(onPlayerScreenChange)

    val effectiveMixing = isMixing || mixVisualState.active
    val incomingMixSong = mixVisualState.incomingSong?.takeIf {
        mixVisualState.active && it.id != song.id
    }
    val mixProgress = if (incomingMixSong != null) {
        mixVisualState.progress.coerceIn(0f, 1f)
    } else {
        0f
    }
    val visualAtmosphereSong = if (incomingMixSong != null && mixProgress >= 0.45f) {
        incomingMixSong
    } else {
        song
    }

    // El fondo del reproductor se captura aparte para que los controles de
    // cristal refracten la atmósfera de la portada, no la pantalla de atrás.
    val playerBackdrop = rememberPrismalGlassLayer()
    var playerOptionsOpen by remember { mutableStateOf(false) }
    var lyricsCreditsSheetOpen by remember { mutableStateOf(false) }
    var openPlaylistPickerOnOptions by remember { mutableStateOf(false) }

    // La hoja ocupa toda la ventana y arranca debajo del borde inferior. Sube
    // sobre el MiniPlayer y la navegación, que permanecen fijos detrás; al
    // arrastrar hacia abajo, la misma hoja vuelve a salir por ese borde.
    // El dedo conduce el mismo progreso que usa PlayerDock para mover la portada.
    //
    // La portada viaja aparte, por encima de todo: una copia vuela desde su
    // sitio en la barra hasta el destino de su panel siguiendo el mismo
    // progreso, y la de verdad espera oculta a que aterrice. Hay dos
    // destinos: la portada grande del reproductor central y la del bloque
    // superior que comparten letras y cola. Cada uno con su morph: el central
    // no se asoma en los menús que no son suyos, y al revés.
    val cover = rememberSongArtwork(song, 512)
    // Un único color de acento por canción: los botones simples y los iconos
    // de volumen comparten el tono dominante extraído de la portada.
    var coverAccentColor by remember(visualAtmosphereSong.id) { mutableStateOf<Color?>(null) }
    LaunchedEffect(visualAtmosphereSong.id) {
        coverAccentColor = ArtworkRepository.seedColor(context, visualAtmosphereSong)
    }

    // La portada grande del reproductor central: se mantiene medida para que
    // el vuelo se adapte también a cambios de tamaño o posición de la ventana.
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

    // La del bloque superior, el que comparten letras y cola: también mantiene
    // su geometría actualizada si cambia la disposición del panel.
    val headerMeasure = Modifier.onGloballyPositioned { coords ->
        if (coords.size.width > 0) {
            dock.reportHeaderArtwork(coords)
        }
    }

    // Bajar la hoja fuera de la ventana; el MiniPlayer ya permanece montado detrás.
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
    LaunchedEffect(panel) {
        currentOnPlayerScreenChange(panel.toPreferenceValue())
    }

    // Mientras se busca la letra, las letras no se pueden abrir: el botón
    // brilla para avisar de la búsqueda y, si el panel ya estaba abierto, se
    // vuelve al reproductor principal en vez de dejar un cartel a medias.
    LaunchedEffect(lyricsLoading, lyrics.isEmpty()) {
        if (panel == PlayerPanel.Lyrics && (lyricsLoading || lyrics.isEmpty())) {
            panel = PlayerPanel.Artwork
        }
    }

    // La letra traducida y su romanización: dos capas que la fuente puede
    // traer o no. Cada pista empieza de cero: si su letra no tiene
    // traducción, el interruptor no puede hacer nada.
    var showRomanization by remember { mutableStateOf(false) }
    LaunchedEffect(song.id) {
        showRomanization = false
    }

    // Qué trae la letra de esta canción. La romanización se mira con la misma
    // regla que usa el motor al pintarla, para no prometer lo que no se ve.
    val hasRomanization = lyrics.any { it.romanizationText() != null }

    // El morph entre el bloque superior (letras y cola) y la portada grande
    // del reproductor central: 0 es el bloque, 1 es la portada. Al cambiar de
    // panel la imagen viaja de uno al otro, en vez de fundirse con el otro.
    val panelMorph = remember { Animatable(1f) }
    LaunchedEffect(panel) {
        panelMorph.animateTo(
            targetValue = if (panel == PlayerPanel.Artwork) 1f else 0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 165f,
                visibilityThreshold = 0.0005f,
            ),
        )
    }

    // La plaza que ocupa la copia de la portada mientras viaja. La calculan el
    // gesto del reproductor (la barra ↔ el destino de su panel) y el cambio de
    // panel (el bloque superior ↔ la portada grande).
    val fullBleedActive = fullBleedArtwork && panel == PlayerPanel.Artwork
    val flightState = remember(dock, sheetTravelPx, fullBleedArtwork, panel) {
        derivedStateOf {
            // El dock comparte la geometría y consulta directamente el progreso
            // del Animatable que conduce la hoja.
            val u = dock.openFraction
            val h = panelMorph.value
            // Include u=0: once the destination is measured, the overlay first
            // sits exactly on the mini artwork; only then does the sheet animate.
            val flying = u < 1f - CoverFlightEpsilon
            val morphing = !flying && h > CoverFlightEpsilon && h < 1f - CoverFlightEpsilon
            val miniBounds = dock.miniArtwork
            val heroBounds = if (fullBleedActive) dock.fullBleedArtwork else dock.heroArtwork
            val headerBounds = dock.headerArtwork
            val heroRadius = if (fullBleedActive) 0f else HeroCoverRadius
            val sheetCorrection = Offset(0f, sheetOffsetPx())
            val hero = CoverRect(
                (heroBounds?.position ?: Offset.Zero) - sheetCorrection,
                heroBounds?.size ?: Size.Zero,
                heroRadius,
            )
            val header = CoverRect(
                (headerBounds?.position ?: Offset.Zero) - sheetCorrection,
                headerBounds?.size ?: Size.Zero,
                HeaderCoverRadius,
            )
            // La copia compartida se dibuja en el Box raíz de LioraFullPlayer,
            // FUERA del Box de la hoja que usa Modifier.offset(sheetOffsetPx()).
            // Por eso el MiniPlayer ya está expresado en el sistema correcto:
            // permanece fijo detrás de la hoja y NO debe recibir sheetCorrection.
            // Sólo los destinos medidos dentro de la hoja necesitan quitar ese
            // offset para representar su posición final cuando el panel está abierto.
            val mini = CoverRect(
                miniBounds?.position ?: Offset.Zero,
                miniBounds?.size ?: Size.Zero,
                MiniCoverRadius,
            )
            when {
                flying -> {
                    val target = if (panel == PlayerPanel.Artwork) hero else header
                    if (miniBounds == null || mini.size.width <= 0f ||
                        mini.size.height <= 0f || target.size.width <= 0f ||
                        target.size.height <= 0f
                    ) {
                        null
                    } else {
                        CoverFlight(
                            rect = lerpCoverRect(mini, target, u),
                            radius = lerpRadius(MiniCoverRadius, target.radius, u),
                        )
                    }
                }

                morphing -> {
                    if (headerBounds == null || heroBounds == null ||
                        header.size.width <= 0f || header.size.height <= 0f ||
                        hero.size.width <= 0f || hero.size.height <= 0f
                    ) {
                        null
                    } else {
                        CoverFlight(
                            rect = lerpCoverRect(header, hero, h),
                            radius = lerpRadius(HeaderCoverRadius, heroRadius, h),
                        )
                    }
                }

                else -> null
            }
        }
    }

    // La copia se dibuja sobre el destino de mayor tamaño, para no perder detalle.
    val reference by remember(dock, sheetTravelPx, fullBleedArtwork, panel) {
        derivedStateOf {
            val hero = if (fullBleedActive) dock.fullBleedArtwork else dock.heroArtwork
            val header = dock.headerArtwork
            val sheetCorrection = Offset(0f, sheetOffsetPx())
            val heroRect = CoverRect(
                (hero?.position ?: Offset.Zero) - sheetCorrection,
                hero?.size ?: Size.Zero,
                if (fullBleedActive) 0f else HeroCoverRadius,
            )
            val headerRect = CoverRect(
                (header?.position ?: Offset.Zero) - sheetCorrection,
                header?.size ?: Size.Zero,
                HeaderCoverRadius,
            )
            val heroArea = heroRect.size.width * heroRect.size.height
            val headerArea = headerRect.size.width * headerRect.size.height
            if (heroArea >= headerArea) heroRect else headerRect
        }
    }

    // La barra se oculta únicamente cuando el bitmap y la geometría de la copia
    // están listos para dibujarse. Antes de eso mantiene su portada original.
    val copyActive by remember(flightState, cover, reference) {
        derivedStateOf {
            cover != null && reference.size.width > 0f && reference.size.height > 0f &&
                    flightState.value != null
        }
    }
    LaunchedEffect(copyActive) {
        currentOnCoverFlightStateChange(copyActive)
    }
    // En letras, los controles se retiran solos a los cuatro segundos para
    // dejar la portada, el título y la letra a solas. Un toque en el vacío los
    // enciende o los esconde; si los esconde a mano, el temporizador no los
    // revive hasta el siguiente toque.
    var lyricsControlsVisible by remember(song.id) { mutableStateOf(true) }
    var lyricsControlsDismissed by remember(song.id) { mutableStateOf(false) }
    var lyricsControlsWakeToken by remember(song.id) { mutableStateOf(0) }
    // La portada no tiene una lista desplazable; cola y letras actualizan la
    // visibilidad desde su propio contenedor de scroll, sin escuchar el panel entero.
    var artworkControlsVisible by remember(song.id) { mutableStateOf(true) }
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
            // Sin lista de letras (o mientras carga) no se ocultan controles.
            lyricsControlsVisible = true
        }
    }

    // Sólo las listas de cola y letras controlan la visibilidad mediante nested scroll.
    // Artwork, encabezados y zonas vacías no reaccionan a esos deslizamientos.
    val controlsVisible = when (panel) {
        PlayerPanel.Lyrics -> lyricsControlsVisible
        PlayerPanel.Queue -> queueControlsVisible
        PlayerPanel.Artwork -> artworkControlsVisible
    }
    // Los controles sólo responden al desplazamiento real dentro de listas.
    // Artwork y las zonas vacías quedan libres para el gesto de cerrar la hoja.

    // Los botones del pie de las letras aparecen junto a la barra de controles
    // y se quedan: cuando la barra se retira, ellos siguen ahí.
    var controlsAppeared by remember { mutableStateOf(false) }
    LaunchedEffect(controlsVisible) {
        if (controlsVisible) controlsAppeared = true
    }
    val languageButtonsVisible = controlsVisible || controlsAppeared

    /**
     * Un toque en el vacío de las letras enciende los controles o los
     * esconde, según estén.
     */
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

    fun setControlsVisible(visible: Boolean) {
        when (panel) {
            PlayerPanel.Lyrics -> {
                lyricsControlsVisible = visible
                lyricsControlsDismissed = !visible
                if (visible) lyricsControlsWakeToken += 1
            }
            PlayerPanel.Artwork -> artworkControlsVisible = visible
            PlayerPanel.Queue -> queueControlsVisible = visible
        }
    }

    // The classic card shrinks while paused; its measured layout uses the same
    // animated size so PlayerDock follows the visible 90% bounds during a flight.
    // Lyra también respeta "quitar animaciones" del sistema.
    val lyricsAnimated = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) != 0f
    }

    // Full-bleed follows the saved appearance preference, but only on the main
    // artwork surface. Leaving for lyrics/queue folds the banner away without
    // overwriting the user's chosen artwork treatment.
    val fullBleedProgress by animateFloatAsState(
        targetValue = if (fullBleedArtwork && panel == PlayerPanel.Artwork) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (fullBleedArtwork && panel == PlayerPanel.Artwork) 560 else 280,
            easing = FastOutSlowInEasing,
        ),
        label = "portada full-bleed",
    )

    val requestClose = { closeWithUnfold() }

    // Mientras el reproductor está delante, los iconos del sistema van claros.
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

    // La superficie del reproductor: el campo de color de la portada, hecho
    // manchas con la receta de kawarp. La pantalla principal lo adelanta
    // mientras la canción suena en el mini reproductor, así que el reproductor
    // nace casi con él puesto; al cambiar de canción, el campo nuevo entra
    // fundiéndose con el que estaba. Con el fondo sólido no hay nada que
    // preparar: ni campo, ni caché, ni desenfoque.
    var field by remember { mutableStateOf(AtmosphereFields.cached(visualAtmosphereSong)) }
    LaunchedEffect(visualAtmosphereSong.id, backgroundStyle) {
        if (backgroundStyle != PlayerBackground.Kawarp) return@LaunchedEffect
        // Si el campo nuevo no sale, se queda el anterior: un fondo en blanco
        // delata más el fallo que un cambio a destiempo.
        val loaded = AtmosphereFields.load(context, visualAtmosphereSong) ?: return@LaunchedEffect
        if (loaded !== field) field = loaded
    }

    val toggleFullBleedArtwork = {
        // Keep the destination stable during the mini-to-player shared flight.
        if (unfold.value >= 0.9985f) {
            currentOnFullBleedArtworkChange(!fullBleedArtwork)
        }
    }

    // La capa con todo el contenido del reproductor: el fondo y la letra. Es
    // lo que se ve a través del cristal de los menús, las hojas y los
    // diálogos, para que refracten la letra que tienen detrás y no solo el
    // color del fondo.
    val contentBackdrop = rememberPrismalGlassLayer()

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .drawWithContent {
                // BitChord dibuja el scrim detrás de la hoja, proporcional a
                // su apertura. El MiniPlayer y la navegación siguen anclados
                // debajo y se oscurecen antes de quedar cubiertos por el panel.
                val open = unfold.value.coerceIn(0f, 1f)
                if (open > 0f) {
                    drawRect(Color.Black.copy(alpha = 0.32f * open))
                }
                drawContent()
            }
            // Este detector vive en el contenedor raíz, que NO se desplaza con
            // la hoja. Así las coordenadas del dedo permanecen estables mientras
            // el panel baja; si el detector viviera dentro del panel desplazado,
            // el propio movimiento de la hoja contaminaría el delta del puntero
            // y produciría vibración tanto en el panel como en la portada.
            .pointerInput(sheetTravelPx) {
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
                        // El detector raíz cubre toda la ventana, pero solo toma
                        // gestos que comienzan dentro de la parte visible de la
                        // hoja. No debe interceptar la barra/nav que sigue detrás.
                        if (down.position.y < sheetOffsetPx()) {
                            return@awaitEachGesture
                        }

                        // Un canal conflado mantiene un único escritor de unfold:
                        // si llegan varios eventos entre frames, aplica el más
                        // reciente sin cancelar snapTo a mitad de su mutación.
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
                            // Final permite saber si LazyColumn/Lyra ya consumió
                            // el movimiento. Si lo hizo, no cerramos la hoja.
                            // Como este nodo es raíz, change.position no cambia
                            // cuando el panel se desplaza debajo del dedo.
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

                        // Cierra el canal para que el escritor aplique el último
                        // delta pendiente. La espera se hace en una corrutina hija,
                        // nunca dentro del AwaitPointerEventScope restringido.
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

                            // Un único escritor: primero termina de drenar los
                            // eventos del dedo y luego empieza el spring de snap.
                            // Esto evita competir con snapTo y elimina el error de
                            // Kotlin por llamar join() desde awaitEachGesture.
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                // El panel parte debajo de la ventana y sube sobre el MiniPlayer
                // y la navegación, que permanecen anclados detrás de él.
                .offset { IntOffset(0, sheetOffsetPx().roundToInt()) }
                .graphicsLayer {
                    val lead = 0.30f
                    alpha = ((unfold.value - 0.05f) / lead).coerceIn(0f, 1f)
                }
                .drawWithContent {
                    // Recorta también la superficie de fondo y el backdrop, no
                    // solo los controles que se dibujan encima de la hoja.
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
            // El contenido vive quieto en su sitio: el panel lo va descubriendo
            // de abajo arriba, así que no hay que desplazarlo.
            // Recoge los toques que no caen en un control para que no atraviesen
            // hasta la pantalla que queda detrás. En las letras, además, el toque
            // en el vacío enciende los controles o los esconde.
            Box(modifier = Modifier.fillMaxSize()) {

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            toggleLyricsControls()
                        },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (liquidGlass) {
                                Modifier.prismalGlassLayer(playerBackdrop)
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Atmosphere(
                        song = visualAtmosphereSong,
                        field = field,
                        style = backgroundStyle,
                        isPlaying = isPlaying,
                    )

                    if (fullBleedProgress > 0.01f && panel == PlayerPanel.Artwork) {
                        // Como el resto del contenido: entra cuando la ventana ya subió.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                                },
                        ) {
                            FullBleedArtwork(
                                song = song,
                                incomingSong = incomingMixSong,
                                mixProgress = mixProgress,
                                progress = fullBleedProgress,
                                onToggle = toggleFullBleedArtwork,
                                artworkModifier = fullBleedMeasure,
                                artworkVisible = { !copyActive },
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        // El contenido (portada grande, títulos, controles) entra
                        // cuando la ventana ya se ha despegado de la barra; la
                        // superficie teñida que hay detrás, en cambio, está viva desde
                        // el primer píxel: por eso la barra se "recolorea" en cuanto
                        // arranca el gesto, sin que se vea un panel superpuesto.
                        .graphicsLayer {
                            alpha = (unfold.value / 0.06f).coerceIn(0f, 1f)
                        }
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                ) {
                    AnimatedContent(
                        targetState = panel,
                        transitionSpec = {
                            (
                                    fadeIn(
                                        animationSpec = tween(
                                            durationMillis = 300,
                                            delayMillis = 36,
                                            easing = FastOutSlowInEasing,
                                        ),
                                    ) togetherWith fadeOut(
                                        animationSpec = tween(
                                            durationMillis = 240,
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
                        when (selectedPanel) {
                            PlayerPanel.Artwork -> ArtworkPanel(
                                song = song,
                                incomingSong = incomingMixSong,
                                mixProgress = mixProgress,
                                contentProgress = { unfold.value },
                                fullBleedProgress = fullBleedProgress,
                                fullBleedArtwork = fullBleedArtwork,
                                onToggleFullBleedArtwork = toggleFullBleedArtwork,
                                isPlaying = isPlaying,
                                artworkModifier = heroMeasure,
                                artworkVisible = { !copyActive },
                                lyrics = lyrics,
                                positionMs = progress.positionMs,
                                lyricsAnimationsEnabled = lyricsAnimated,
                                lyricsAnimationLevel = lyricsAnimationLevel,
                                onOpenLyrics = {
                                    // Con la letra en camino no se abre el panel: el
                                    // brillo del botón de letras avisa de la búsqueda.
                                    if (!lyricsLoading) {
                                        panel = PlayerPanel.Lyrics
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
                                isMixing = effectiveMixing,
                            )

                            PlayerPanel.Lyrics -> LyricsPanel(
                                song = song,
                                lyrics = lyrics,
                                attribution = lyricsAttribution,
                                loading = lyricsLoading,
                                positionMs = progress.positionMs,
                                isPlaying = isPlaying,
                                animationsEnabled = lyricsAnimated,
                                lyricsAnimationLevel = lyricsAnimationLevel,
                                onSeek = onSeek,
                                contentProgress = { unfold.value },
                                onOpenArtwork = { panel = PlayerPanel.Artwork },
                                artworkModifier = headerMeasure,
                                artworkVisible = { !copyActive },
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
                                onOpenCredits = { lyricsCreditsSheetOpen = true },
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
                                shuffleEnabled = shuffleEnabled,
                                repeatMode = repeatMode,
                                contentProgress = { unfold.value },
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onScrollDirection = { visible -> setControlsVisible(visible) },
                                liquidGlass = liquidGlass,
                                backdrop = playerBackdrop,
                                artworkModifier = headerMeasure,
                                artworkVisible = { !copyActive },
                            )
                        }
                    }

                    // Los controles se desvanecen en su sitio, sin moverse: el espacio
                    // que dejan se encoge después, despacio, para que la letra recupere
                    // su sitio sin saltos.
                    AnimatedVisibility(
                        visible = controlsVisible,
                        enter = expandVertically(
                            animationSpec = tween(320, easing = FastOutSlowInEasing),
                            expandFrom = Alignment.Bottom,
                        ) + fadeIn(
                            animationSpec = tween(200, delayMillis = 280, easing = FastOutSlowInEasing),
                        ),
                        exit = fadeOut(
                            animationSpec = tween(200, easing = FastOutSlowInEasing),
                        ) + shrinkVertically(
                            animationSpec = tween(340, delayMillis = 200, easing = FastOutSlowInEasing),
                            shrinkTowards = Alignment.Bottom,
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                // El grupo entero sube un poco, para no dejar un hueco
                                // entre la portada y el título.
                                .offset(y = -PlayerDetailsLift)
                                .graphicsLayer {
                                    // Los controles completan la composición después, también
                                    // siguiendo el arrastre: suben y aparecen a medida que el
                                    // panel toma la pantalla.
                                    val arrival = ((unfold.value - 0.30f) / 0.42f).coerceIn(0f, 1f)
                                    alpha = arrival
                                    translationY = (1f - arrival) * 22.dp.toPx()
                                },
                        ) {
                            Spacer(Modifier.height(22.dp))
                            PlayerProgressBar(
                                positionMs = progress.positionMs,
                                durationMs = progress.durationMs,
                                onSeek = onSeek,
                                busy = lyricsLoading,
                                mixing = effectiveMixing,
                            )
                            Spacer(Modifier.height(16.dp))
                            TransportControls(
                                isPlaying = playWhenReady,
                                onPlayPause = onPlayPause,
                                onPrevious = onPrevious,
                                onNext = onNext,
                            )
                            Spacer(Modifier.height(16.dp))
                            PlayerVolumeBar(accentColor = coverAccentColor)
                            Spacer(Modifier.height(36.dp))
                            BottomControls(
                                lyricsOpen = panel == PlayerPanel.Lyrics,
                                lyricsLoading = lyricsLoading,
                                lyricsAvailable = lyrics.isNotEmpty(),
                                queueOpen = panel == PlayerPanel.Queue,
                                shuffleEnabled = shuffleEnabled,
                                repeatMode = repeatMode,
                                onToggleLyrics = {
                                    if (panel == PlayerPanel.Lyrics) {
                                        panel = PlayerPanel.Artwork
                                    } else {
                                        panel = PlayerPanel.Lyrics
                                    }
                                },
                                onToggleShuffle = onToggleShuffle,
                                onCycleRepeat = onCycleRepeat,
                                onToggleQueue = {
                                    if (panel == PlayerPanel.Queue) {
                                        panel = PlayerPanel.Artwork
                                    } else {
                                        panel = PlayerPanel.Queue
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

        // La hoja de créditos se dibuja como hermana del nodo capturado.
        // Así puede leer contentBackdrop sin muestrearse a sí misma.
        if (lyricsCreditsSheetOpen && lyricsAttribution != null) {
            LyricsCreditsSheet(
                attribution = lyricsAttribution,
                backdrop = contentBackdrop,
                onDismiss = { lyricsCreditsSheetOpen = false },
            )
        }

        // El error de traducción: un panel de cristal sobre el reproductor,
        // con la letra refractada detrás.
        translationError?.let { message ->
            TranslationErrorDialog(
                message = message,
                onDismiss = onDismissTranslationError,
                backdrop = contentBackdrop,
            )
        }

        PlayerOptionsSheet(
            visible = playerOptionsOpen,
            onDismissRequest = { playerOptionsOpen = false },
            cover = cover,
            song = song,
            providerTrack = providerTrack,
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
            onDownloadSong = {
                playerOptionsOpen = false
                onDownloadSong()
            },
            onStartRadio = {
                playerOptionsOpen = false
                onStartRadio()
            },
            onOpenAlbum = {
                playerOptionsOpen = false
                closeWithUnfold(afterClose = onOpenAlbum)
            },
            onOpenArtist = {
                playerOptionsOpen = false
                closeWithUnfold(afterClose = onOpenArtist)
            },
            onAddToQueue = {
                playerOptionsOpen = false
                onAddToQueue()
            },
            onPlayNext = {
                playerOptionsOpen = false
                onPlayNext()
            },
        )

        // La portada que viaja: sale del sitio de la barra y aterriza en el
        // destino de su panel —la grande del reproductor central o la del
        // bloque superior de letras y cola— siguiendo el mismo progreso del
        // panel. En los extremos queda justo encima de la portada de verdad,
        // así que el relevo no se nota.
        //
        // La copia se dibuja sobre la plaza más grande que se conoce, para no
        // perder detalle al encogerla; de ahí se escala hasta donde viaje.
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
                        compositingStrategy = CompositingStrategy.Offscreen
                        // La plaza y el redondeo los lleva el vuelo: son los
                        // de su destino, no los del reproductor central.
                        val flight = flightState.value
                        if (flight == null) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val rect = flight.rect
                        val scale = rect.size.width / reference.size.width
                        if (rect.size.width <= 0f || rect.size.height <= 0f || scale <= 0f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        alpha = 1f
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = rect.size.height / reference.size.height
                        translationX = rect.pos.x - reference.pos.x
                        translationY = rect.pos.y - reference.pos.y
                        // El borde redondeado también viaja: nace con el de la
                        // barra y termina con el de su destino. El radio se
                        // compensa con la escala de la capa, que lo encoge
                        // junto con la imagen: en pantalla es siempre el que
                        // toca.
                        val radiusPx = flight.radius.dp.toPx() / scale
                        shape = RoundedCornerShape(radiusPx.toDp())
                        clip = true
                    }
                    .drawWithContent {
                        drawContent()
                        if (fullBleedActive) {
                            val t = (dock.openFraction * panelMorph.value).coerceIn(0f, 1f)
                            drawRect(
                                brush = fullBleedFadeBrush(t),
                                blendMode = BlendMode.DstIn,
                            )
                        }
                    },
            ) {
                Image(
                    bitmap = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

// ------------------------------------------------------------------ atmósfera

/**
 * El fondo del reproductor, según lo elegido en Ajustes. Los dos salen de la
 * portada: [PlayerBackground.Kawarp] la vuelve manchas que se mecen, y
 * [PlayerBackground.Solid] la deja en un único color, quieto.
 */
@Composable
private fun Atmosphere(
    song: Song,
    field: AtmosphereField?,
    style: PlayerBackground,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    when (style) {
        PlayerBackground.Kawarp ->
            AtmosphereFlow(field = field, isPlaying = isPlaying, modifier = modifier)

        PlayerBackground.Solid ->
            AtmosphereSolid(song = song, modifier = modifier)
    }
}

/**
 * El campo vivo: la portada hecha manchas de color —el campo que prepara
 * [AtmosphereFields] con la receta de kawarp—, meciéndose con el warp de kawarp
 * y una pizca de aberración cromática hacia los bordes. Donde el Android lo
 * permite lo mueve un shader (AGSL); en Android 12 o anterior, y si el shader
 * no compilara, queda el mismo campo quieto.
 *
 * El flujo avanza a veinte pasos por segundo y se pinta sobre una quinta parte
 * de la pantalla —un campo de manchas no tiene detalle que perder, y estirarlo
 * es casi gratis—, así que tenerlo encendido mientras suena la música no pesa.
 */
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

    // El compás del flujo: avanza solo mientras suena, y al pausar se queda
    // donde estaba sin gastar un solo fotograma.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        while (true) {
            delay(AtmosphereStepMs)
            clock.value += AtmosphereStepMs / 1000f
        }
    }

    // El relevo entre canciones: el campo nuevo entra fundiéndose con el que
    // estaba, como hace kawarp.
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
                // El fondo se mide pequeño y se estira al pintarse: sobre una
                // mancha de color no se nota, y el shader trabaja una porción
                // mínima de píxeles.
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
            // Respaldo sin AGSL: los mismos campos, quietos, fundidos a mano.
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

/**
 * El fondo sólido: un único color sacado de la portada —apagado con la misma
 * receta de siempre—, sin degradado y sin animación. Mientras el color llega
 * queda la superficie neutra, y el cambio entra fundido.
 */
@Composable
private fun AtmosphereSolid(
    song: Song,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var seed by remember(song.id) { mutableStateOf<Color?>(null) }
    LaunchedEffect(song.id) {
        seed = ArtworkRepository.seedColor(context, song)
    }
    val surface by animateColorAsState(
        targetValue = seed?.let(::mutedSurface) ?: AtmosphereFallback,
        animationSpec = tween(AtmosphereTransitionMs, easing = FastOutSlowInEasing),
        label = "fondo sólido",
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = surface)
        drawControlShade()
    }
}

/** La sombra de abajo: donde viven los controles, apenas más honda. */
private fun DrawScope.drawControlShade() {
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(size.width * 0.68f, size.height * 1.02f),
            radius = size.maxDimension,
        ),
    )
}

/**
 * Apaga el color de la portada hasta dejarlo en una superficie serena: poco
 * color y media luz, para que cualquier portada deje un fondo tranquilo sobre
 * el que se lean los controles.
 */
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

/**
 * Portada a sangre: de pared a pared y desde el borde superior de la pantalla,
 * con tamaño fijo (no crece ni se escala al entrar) y un fundido que termina
 * en transparente. El sombreado del fondo arranca dentro de la portada y baja
 * hasta los controles.
 */
@Composable
private fun FullBleedArtwork(
    song: Song,
    incomingSong: Song? = null,
    mixProgress: Float = 0f,
    progress: Float,
    onToggle: () -> Unit,
    artworkModifier: Modifier = Modifier,
    artworkVisible: () -> Boolean = { true },
    modifier: Modifier = Modifier,
) {
    val artwork = rememberSongArtwork(song, 512)
    val incomingArtwork = incomingSong?.let { rememberSongArtwork(it, 512) }
    val haptics = LocalHapticFeedback.current
    val currentOnToggleFullBleed by rememberUpdatedState(onToggle)

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        // La portada es cuadrada: ocupa todo el ancho y arranca en el píxel
        // superior del reproductor. Así no se estira a un banner alto ni se
        // recortan los laterales de la carátula.
        val coverHeight = maxWidth

        if (artwork != null || incomingArtwork != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(coverHeight)
                    .then(artworkModifier)
                    .graphicsLayer {
                        alpha = progress * if (artworkVisible()) 1f else 0f
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnToggleFullBleed()
                            },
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
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = fullBleedFadeBrush(),
                                    blendMode = BlendMode.DstIn,
                                )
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
                                compositingStrategy = CompositingStrategy.Offscreen
                            }
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = fullBleedFadeBrush(),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    )
                }
            }
        }

        // Sombreado del fondo: empieza dentro de la portada (donde ya se está
        // fundiendo) y baja hasta abajo, para que el paso de imagen a fondo
        // sea continuo. Sube o baja el 0.30f para más o menos sombra.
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

/**
 * Panel principal: la portada grande —con el gesto de mantener pulsado para
 * alternar el tratamiento full-bleed— y, abajo, título y subtítulo.
 * En full-bleed la tarjeta cuadrada se apaga y queda el banner. Al pausar,
 * la portada se encoge un poco y vuelve a crecer cuando suena la música.
 *
 * La portada lleva el elemento compartido: es la misma imagen que viaja desde
 * el mini reproductor y se posa aquí, sin fundidos ni saltos. El achicado de
 * pausa solo entra cuando el panel ya está asentado, para no pelear con la
 * copia que viaja durante la transición.
 */
@Composable
private fun ArtworkPanel(
    song: Song,
    incomingSong: Song? = null,
    mixProgress: Float = 0f,
    contentProgress: () -> Float,
    fullBleedProgress: Float,
    fullBleedArtwork: Boolean,
    onToggleFullBleedArtwork: () -> Unit,
    isPlaying: Boolean,
    /** Mide la portada en su sitio de reposo y la esconde mientras viaja su copia. */
    artworkModifier: Modifier = Modifier,
    /** Verdadero cuando la portada de verdad está en su sitio y no viaja su copia. */
    artworkVisible: () -> Boolean = { true },
    /** Letra sincronizada para el preview sobre el título. */
    lyrics: List<LyricLine> = emptyList(),
    positionMs: Long = 0L,
    lyricsAnimationsEnabled: Boolean = true,
    /** Nivel de animación de Lyra que decide qué se anima en el preview. */
    lyricsAnimationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    onOpenLyrics: () -> Unit = {},
    /** Abre la hoja para añadir la canción actual a una playlist. */
    onAddToPlaylist: () -> Unit = {},
    onLikeYoutubeTrack: () -> Unit = {},
    canLikeYoutubeTrack: Boolean = false,
    youtubeTrackLiked: Boolean = false,
    youtubeLikeBusy: Boolean = false,
    onOpenOptions: () -> Unit = {},
    isMixing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val artwork = rememberSongArtwork(song, 512)
    val incomingArtwork = incomingSong?.let { rememberSongArtwork(it, 512) }
    val haptics = LocalHapticFeedback.current
    val currentOnToggleFullBleed by rememberUpdatedState(onToggleFullBleedArtwork)

    // BitChord's card treatment keeps the shrink-while-paused effect. Full-bleed
    // artwork stays at banner size; the classic card's measured child shrinks in
    // layout (not only in graphicsLayer), so the shared dock sees its visible size.
    val coverScale by animateFloatAsState(
        targetValue = if (!fullBleedArtwork && !isPlaying) PausedCoverScale else 1f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "portada en pausa",
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        // Crossfade parejo: la tarjeta cuadrada pierde opacidad al mismo ritmo
        // que entra el banner, evitando el pequeño apagón entre ambas portadas.
        val squareAlpha = 1f - fullBleedProgress.coerceIn(0f, 1f)
        // La portada ocupa el mismo ancho que la barra de progreso: de pared a
        // pared, con el mismo margen a los lados. Así todo el reproductor se
        // lee como una sola columna y la portada no queda como un rectángulo
        // suelto en medio.
        val coverSize = maxWidth
        // La portada vive centrada en el aire que dejan los detalles de abajo.
        val detailsReserve = 74.dp
        val coverTop = ((maxHeight - detailsReserve - coverSize) / 2f).coerceAtLeast(0.dp)

        Box(
            modifier = Modifier
                .offset(y = coverTop)
                .size(coverSize),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(coverSize * coverScale)
                    .then(artworkModifier)
                    .graphicsLayer {
                        alpha = squareAlpha * if (artworkVisible()) 1f else 0f
                    }
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnToggleFullBleed()
                            },
                        )
                    },
            ) {
                val activeMixCrossfade = incomingSong != null && mixProgress > 0f
                if (artwork != null) {
                    val outgoingScale = if (activeMixCrossfade) 1f - 0.04f * mixProgress else 1f
                    val outgoingAlpha = if (activeMixCrossfade) 1f - mixProgress else 1f
                    Image(
                        bitmap = artwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = outgoingAlpha
                                scaleX = outgoingScale
                                scaleY = outgoingScale
                            },
                    )
                } else if (!activeMixCrossfade) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.50f),
                            modifier = Modifier.size(64.dp),
                        )
                    }
                }

                if (activeMixCrossfade) {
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
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.50f),
                                modifier = Modifier.size(64.dp),
                            )
                        }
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
                            // El preview sube cosido al resto de los detalles.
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
                        if (isMixing) {
                            Box(
                                modifier = Modifier
                                    .padding(end = 7.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.16f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "AUTOMIX",
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 0.8.sp,
                                )
                            }
                        }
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
                    IconButton(
                        onClick = onLikeYoutubeTrack,
                        enabled = !youtubeLikeBusy,
                        modifier = Modifier
                            .padding(start = 12.dp)
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.09f))
                            .graphicsLayer {
                                val arrival = ((contentProgress() - 0.20f) / 0.36f).coerceIn(0f, 1f)
                                alpha = arrival
                                translationY = (1f - arrival) * 30.dp.toPx()
                            },
                    ) {
                        if (youtubeLikeBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                strokeWidth = 2.dp,
                                color = Color.White,
                            )
                        } else {
                            Icon(
                                painter = painterResource(
                                    if (youtubeTrackLiked) {
                                        R.drawable.solar_heart_bold
                                    } else {
                                        R.drawable.solar_heart_outline
                                    },
                                ),
                                contentDescription = if (youtubeTrackLiked) {
                                    "Quitar Me gusta en YouTube Music"
                                } else {
                                    "Me gusta en YouTube Music"
                                },
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onOpenOptions,
                    modifier = Modifier
                        .padding(start = if (canLikeYoutubeTrack) 8.dp else 12.dp)
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.09f))
                        .graphicsLayer {
                            val arrival = ((contentProgress() - 0.20f) / 0.36f).coerceIn(0f, 1f)
                            alpha = arrival
                            translationY = (1f - arrival) * 30.dp.toPx()
                        },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Opciones del reproductor",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------- opciones del player

/** Panel inferior de opciones, con la portada actual ampliada, difuminada y degradada. */
@Composable
private fun PlayerOptionsSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    cover: ImageBitmap?,
    song: Song,
    providerTrack: ProviderTrack?,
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
    onOpenAlbum: () -> Unit,
    onOpenArtist: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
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
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    // Colocado antes de la restricción de tamaño para animar
                    // la altura medida al cambiar entre opciones y temporizador.
                    .animateContentSize(
                        // El borde inferior queda anclado: solo se desplaza el superior.
                        alignment = Alignment.BottomCenter,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    )
                    .heightIn(max = screenHeight * 0.84f)
                    .graphicsLayer { translationY = animatedDragOffset }
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)),
            ) {
                // Fondo real del panel: la carátula actual, escalada para cubrir
                // toda la superficie y difuminada; no hay material refractivo.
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
                    // El asa es el área de arrastre para retirar el bottom bar.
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
                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Volver", tint = Color.White)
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
                                    painter = painterResource(R.drawable.solar_moon_stars_bold),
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
                                    iconRes = R.drawable.solar_close_circle_bold,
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
                                        imageVector = Icons.Rounded.QueueMusic,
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
                                                    imageVector = Icons.Rounded.Check,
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
                            // Navegación: fichas relacionadas con la canción.
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_library_outline,
                                title = "Ir al álbum",
                                subtitle = providerTrack?.album?.takeIf { it.isValidPlayerAlbumLabel() }
                                    ?: song.album.takeIf { it.isValidPlayerAlbumLabel() },
                                enabled = providerTrack != null,
                                onClick = onOpenAlbum,
                            )
                            PlayerOptionRow(
                                iconVector = Icons.Outlined.Person,
                                title = "Ir al artista",
                                subtitle = providerTrack?.artist?.takeIf(String::isNotBlank)
                                    ?: song.displayArtist.takeIf(String::isNotBlank),
                                enabled = providerTrack?.artist?.isNotBlank() == true || song.displayArtist.isNotBlank(),
                                onClick = onOpenArtist,
                            )
                            PlayerOptionsDivider()

                            // Cola: acciones de reproducción inmediata.
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_list_plus_outline,
                                title = "Agregar a la cola",
                                onClick = onAddToQueue,
                            )
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_playlist_outline,
                                title = "Reproducir después",
                                onClick = onPlayNext,
                            )
                            PlayerOptionsDivider()

                            // Biblioteca personal.
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_playlist_minimalistic_2_outline,
                                title = "Agregar a playlist",
                                onClick = { showPlaylistPicker = true },
                            )
                            PlayerOptionRow(
                                iconRes = if (youtubeTrackLiked) {
                                    R.drawable.solar_heart_crack_outline
                                } else {
                                    R.drawable.solar_heart_outline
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

                            // Herramientas para la canción actual.
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_moon_sleep_outline,
                                title = "Temporizador de apagado",
                                onClick = { showSleepTimer = true; startError = false },
                            )
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_download_outline,
                                title = "Descargar canción",
                                enabled = providerTrack != null,
                                onClick = onDownloadSong,
                            )
                            PlayerOptionRow(
                                iconRes = R.drawable.solar_play_stream_bold,
                                title = "Iniciar radio",
                                enabled = providerTrack?.providerId == "ytmusic",
                                onClick = onStartRadio,
                            )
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
        // Icono libre: sin pastilla, recuadro, fondo ni contenedor decorativo.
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

/**
 * Panel de letras: el mismo encabezado de la cola y, debajo, Lyra —el motor de
 * letras de Cloud— cuando la canción trae líneas sincronizadas. Si no las
 * trae, un estado vacío tranquilo en lugar de una lista en blanco.
 */
@Composable
private fun LyricsPanel(
    song: Song,
    lyrics: List<LyricLine>,
    attribution: LyricsAttribution?,
    loading: Boolean,
    positionMs: Long,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    /** Nivel de animación de Lyra: Simple, Normal o Exagerada. */
    lyricsAnimationLevel: LyricAnimationLevel = LyricAnimationLevel.Normal,
    onSeek: (Long) -> Unit,
    contentProgress: () -> Float,
    onOpenArtwork: () -> Unit = {},
    /** Mide la portada del bloque superior: es el destino del morph de este menú. */
    artworkModifier: Modifier = Modifier,
    /** Verdadero cuando la portada de verdad está en su sitio y no viaja su copia. */
    artworkVisible: () -> Boolean = { true },
    /** Pinta la romanización de la letra, si la fuente la trajo. */
    showRomanization: Boolean = false,
    /** En qué punto está la traducción de la letra. */
    translationState: LyricsTranslationState = LyricsTranslationState.Idle,
    /** Si la letra trae romanización, para poder ofrecerla. */
    hasRomanization: Boolean = false,
    /** Si la letra que se ve es la traducida. */
    lyricsTranslationVisible: Boolean = false,
    /** Pide la letra traducida u original. */
    onToggleLyricsTranslation: (Boolean) -> Unit = {},
    /** Enciende o apaga la romanización. */
    onToggleRomanization: () -> Unit = {},
    /** Abre la hoja de créditos fuera del nodo que captura el contenido. */
    onOpenCredits: () -> Unit = {},
    /** Recibe dirección del scroll real de la lista de letras. */
    onScrollDirection: (Boolean) -> Unit = {},
    /** Si los botones del pie están en pantalla. */
    buttonsVisible: Boolean = true,
    liquidGlass: Boolean = false,
    backdrop: PrismalBackdrop,
    modifier: Modifier = Modifier,
) {
    // Este observador está unido exclusivamente a LyraLyricsDisplay. No recibe
    // gestos del encabezado, créditos, botones ni del resto del reproductor.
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
                // Sólo recibe eventos iniciados dentro de la LazyColumn de Lyra.
                // También funciona al tocar los límites de la lista, sin extenderse
                // al encabezado, créditos ni a las zonas vacías del reproductor.
                if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                    val currentDirection = if (available.y > 0f) 1 else -1
                    if (currentDirection != direction) {
                        direction = currentDirection
                        distance = 0f
                    }
                    distance += abs(available.y)
                    if (distance >= lyricsScrollThresholdPx) {
                        // En Compose: delta negativo = dedo hacia arriba; positivo = abajo.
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
                // Las letras aterrizan con el gesto, como la cola.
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
        )

        Spacer(Modifier.height(18.dp))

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
                        imageVector = LyricsQuoteBubble,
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
            LyraLyricsDisplay(
                lyrics = lyrics,
                positionMs = positionMs,
                isPlaying = isPlaying,
                animationsEnabled = animationsEnabled,
                animationLevel = lyricsAnimationLevel,
                onSeek = onSeek,
                // La traducción no se pinta debajo: sustituye a la letra
                // original, que ya viene traducida en la propia línea.
                showTranslation = false,
                showRomanization = showRomanization,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .nestedScroll(lyricsScrollConnection),
            )

            // Al pie del panel: el idioma de la letra a la izquierda y los
            // créditos a la derecha. Los dos viven aquí y no en el bloque de
            // controles, así que no se retiran con ellos.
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
                    // El botón va dentro de la capa que contiene la letra, así
                    // que no puede muestrearla: toma la del fondo.
                    backdrop = backdrop,
                    visible = buttonsVisible,
                )

                if (attribution != null) {
                    LyricsCreditsButton(
                        onClick = onOpenCredits,
                        liquidGlass = liquidGlass,
                        // Igual que el botón de idioma: va dentro de la capa
                        // de la letra, así que muestrea la del fondo.
                        backdrop = backdrop,
                        visible = buttonsVisible,
                    )
                }
            }

            // El estado de la traducción, con el mismo aire discreto que los
            // créditos: avisa de lo que está pasando.
            LyricsTranslationStatus(translationState)
        }
    }
}

/**
 * Botón de créditos: abre la hoja con de dónde viene la letra y quién la
 * subió o la creó.
 *
 * Es una gota de cristal en el tema Glass y un círculo translúcido en el modo
 * simple, igual que el botón de idioma.
 */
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
            imageVector = Icons.Rounded.Info,
            contentDescription = "Créditos",
            tint = Color.White,
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * El estado de la traducción de la letra: el motivo por el que no se pudo.
 * Mientras se traduce no hace falta ningún cartel: el botón de idioma brilla
 * para que se sepa que la cosa está en marcha.
 */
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

/**
 * Cola del reproductor inspirada en la experiencia de BitChord:
 * bloque Now Playing compacto;
 * cola manual prioritaria, con Clear y reordenamiento por arrastre;
 * contexto de álbum/playlist en una sección independiente.
 *
 * El reordenamiento sólo opera sobre la sección manual. El contexto no cambia
 * de categoría ni se altera accidentalmente al arrastrar una canción.
 */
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
    shuffleEnabled: Boolean,
    repeatMode: Int,
    contentProgress: () -> Float,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onScrollDirection: (Boolean) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    /** Mide la portada del bloque superior: es el destino del morph de este menú. */
    artworkModifier: Modifier = Modifier,
    /** Verdadero cuando la portada de verdad está en su sitio y no viaja su copia. */
    artworkVisible: () -> Boolean = { true },
    modifier: Modifier = Modifier,
) {
    val resolvedContextIndex = queueCurrentIndex.takeIf { it in queue.indices }
        ?: queue.indexOfFirst { it.id == currentSong.id }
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

    // El dedo se sigue en coordenadas del viewport de la LazyColumn. El offset
    // visual de la fila se recalcula respecto a su nueva posición de layout, así
    // la fila continúa bajo el dedo incluso después de cada reordenamiento.
    val edgeZonePx = with(density) { 76.dp.toPx() }
    val maxAutoScrollPxPerSecond = with(density) { 1120.dp.toPx() }
    val fallbackRowHeightPx = with(density) { 62.dp.toPx() }

    var draggingId by remember { mutableStateOf<String?>(null) }
    var draggingInitialOffsetPx by remember { mutableFloatStateOf(0f) }
    var draggingItemHeightPx by remember { mutableFloatStateOf(fallbackRowHeightPx) }
    var draggingPointerDeltaPx by remember { mutableFloatStateOf(0f) }
    var dragFinishing by remember { mutableStateOf(false) }

    val latestOnScrollDirection by rememberUpdatedState(onScrollDirection)
    val latestHasQueueRows by rememberUpdatedState(upNextQueue.isNotEmpty() || contextSongs.isNotEmpty())
    val controlSwipeThresholdPx = with(density) { 30.dp.toPx() }
    val queueScrollConnection = remember(controlSwipeThresholdPx) {
        object : NestedScrollConnection {
            private var controlSwipeDirection = 0
            private var controlSwipeDistance = 0f
            private var lastVisibility: Boolean? = null

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // El callback sólo se alcanza al iniciar un scroll dentro de la
                // LazyColumn; no reacciona al encabezado ni a otras zonas del panel.
                if (
                    source == NestedScrollSource.UserInput &&
                    latestHasQueueRows &&
                    draggingId == null &&
                    abs(available.y) > 0.5f
                ) {
                    val direction = if (available.y > 0f) 1 else -1
                    if (direction != controlSwipeDirection) {
                        controlSwipeDirection = direction
                        controlSwipeDistance = 0f
                    }
                    controlSwipeDistance += abs(available.y)
                    if (controlSwipeDistance >= controlSwipeThresholdPx) {
                        // Delta negativo = dedo arriba -> ocultar; positivo = abajo -> mostrar.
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
        }
    }

    // El elemento arrastrado nunca puede invadir los encabezados ni la sección
    // de contexto. Si un límite de la sección queda fuera del viewport, se usa
    // el propio borde de la LazyColumn para permitir auto-scroll dentro de ella.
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

    // Al soltar, la fila aterriza con un muelle desde el offset visual exacto
    // que tenía en ese momento. El resto de filas usa animateItem placement.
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

        // Sólo se consideran filas realmente visibles. Si se alcanza un borde,
        // el auto-scroll revela las siguientes y el destino avanza con ellas.
        val visibleCandidates = remaining.mapIndexedNotNull { remainingIndex, item ->
            val info = visibleByKey["manual-song-${item.id}"] ?: return@mapIndexedNotNull null
            Triple(remainingIndex, info.offset + info.size / 2f, item.id)
        }.sortedBy { it.second }

        val destination = visibleCandidates.firstOrNull { draggedCenter < it.second }?.first
            ?: visibleCandidates.lastOrNull()?.first?.plus(1)
            ?: return
        val safeDestination = destination.coerceIn(0, remaining.size)

        if (safeDestination != fromIndex) {
            // El ViewModel recibe deltas de posición, no una copia visual de la cola.
            latestMove(activeId, safeDestination - fromIndex)
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun finishQueueDrag(activeId: String) {
        if (draggingId != activeId || dragFinishing) return
        dragFinishing = true
        // Procesa también el último pequeño movimiento que pudo llegar justo
        // antes de levantar el dedo.
        updateDropTarget(activeId)
        val initialOffset = draggingInitialOffsetPx
        val pointerDelta = draggingPointerDeltaPx

        settlingJob?.cancel()
        settlingJob = scope.launch {
            // Deja que el último movimiento llegue al ViewModel y que LazyColumn
            // aplique su nuevo layout antes de calcular el offset de aterrizaje.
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

    // Auto-scroll real y continuo: la velocidad crece cuanto más cerca está el
    // centro de la fila arrastrada del borde. También recalcula el destino cada
    // frame, incluso si el dedo permanece quieto junto al borde.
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
                // Al entrar el encabezado de la siguiente sección en pantalla,
                // recalcula el límite y mantiene la fila dentro de la cola manual.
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
        Text(
            text = "REPRODUCIENDO AHORA",
            color = Color.White.copy(alpha = 0.48f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.15.sp,
        )
        Spacer(Modifier.height(7.dp))
        QueueHeader(
            song = currentSong,
            artworkModifier = artworkModifier,
            artworkVisible = artworkVisible,
        )

        Spacer(Modifier.height(15.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModePill(
                painter = painterResource(R.drawable.ic_cupertino_shuffle),
                description = "Aleatorio",
                active = shuffleEnabled,
                onClick = onToggleShuffle,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
            )
            ModePill(
                painter = painterResource(
                    id = if (repeatMode == Player.REPEAT_MODE_ONE) {
                        R.drawable.ic_repeat_one
                    } else {
                        R.drawable.ic_repeat
                    },
                ),
                description = "Repetir",
                active = repeatMode != Player.REPEAT_MODE_OFF,
                onClick = onCycleRepeat,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
            )
        }

        Spacer(Modifier.height(17.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "user-queue-header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Siguiente en la cola",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Text(
                            text = "Canciones añadidas manualmente",
                            color = Color.White.copy(alpha = 0.46f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (upNextQueue.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = upNextQueue.size.toString(),
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(7.dp))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.085f))
                                .clickable(onClick = onClearUpNext)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.76f),
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Limpiar",
                                color = Color.White.copy(alpha = 0.82f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            if (upNextQueue.isEmpty()) {
                item(key = "user-queue-empty") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(15.dp))
                            .background(Color.White.copy(alpha = 0.045f))
                            .padding(horizontal = 13.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_list_rounded),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.48f),
                            modifier = Modifier.size(19.dp),
                        )
                        Text(
                            text = "Añade canciones para escucharlas a continuación",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            } else {
                itemsIndexed(
                    items = upNextQueue,
                    key = { _, item -> "manual-song-${item.id}" },
                ) { _, item ->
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
                                spring(
                                    dampingRatio = 0.76f,
                                    stiffness = 460f,
                                )
                            },
                            fadeOutSpec = tween(120),
                        ),
                        onClick = { onPlayUpNext(item.id) },
                        onRemove = { onRemoveUpNext(item.id) },
                        isDragging = isDragging,
                        dragOffsetY = currentDragOffset,
                        isSettlingDrag = settlingId == item.id,
                        dragSettleOffsetY = if (settlingId == item.id) settlingOffsetY else 0f,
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
                        text = "Siguiente del álbum o playlist",
                        color = Color.White,
                        fontSize = 16.sp,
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
                    key = { index, song -> "context-$index-${song.id}" },
                ) { index, song ->
                    QueueSongRow(
                        song = song,
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(170, easing = FastOutSlowInEasing),
                            placementSpec = spring(
                                dampingRatio = 0.76f,
                                stiffness = 460f,
                            ),
                            fadeOutSpec = tween(120),
                        ),
                        onClick = { onPlayContextQueueIndex(resolvedContextIndex + index + 1) },
                    )
                }
            }
        }
    }
}

/**
 * Encabezado de la cola: la que suena ahora. Es también el bloque superior
 * de las letras, así que su portada es el destino del morph de esos dos
 * menús: cuando la copia viaja, la de verdad se apaga.
 */
@Composable
private fun QueueHeader(
    song: Song,
    /** En letras, tocar la portada vuelve al panel principal. */
    onArtworkClick: (() -> Unit)? = null,
    /** Mide la portada en su sitio de reposo. */
    artworkModifier: Modifier = Modifier,
    /** Verdadero cuando la portada de verdad está en su sitio y no viaja su copia. */
    artworkVisible: () -> Boolean = { true },
) {
    val artwork = rememberSongArtwork(song, 256)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .then(artworkModifier)
                .graphicsLayer { alpha = if (artworkVisible()) 1f else 0f }
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.08f))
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
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.50f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .padding(start = 12.dp)
                .weight(1f),
        ) {
            Text(
                text = song.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.displayArtist.ifBlank { song.album },
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Fila de cola con superficie Glass, gesto de quitar y un handle de arrastre.
 * El item usa animateItem en LazyColumn: los vecinos se desplazan con muelle
 * al cambiar el orden, mientras la fila levantada sigue el dedo.
 */
@Composable
private fun QueueSongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onRemove: (() -> Unit)? = null,
    isDragging: Boolean = false,
    dragOffsetY: Float = 0f,
    isSettlingDrag: Boolean = false,
    dragSettleOffsetY: Float = 0f,
    onDragStart: () -> Unit = {},
    onDrag: (Float) -> Unit = {},
    onDragEnd: () -> Unit = {},
) {
    val artwork = rememberSongArtwork(song, 128)
    val scope = rememberCoroutineScope()
    val currentOnRemove by rememberUpdatedState(onRemove)
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val swipeThresholdPx = with(LocalDensity.current) { 88.dp.toPx() }
    val shape = RoundedCornerShape(15.dp)

    var swipeOffset by remember(song.id) { mutableFloatStateOf(0f) }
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
            .height(62.dp)
            .zIndex(if (isDragging) 3f else 0f)
            // Sin sombra externa: LazyColumn recorta sus límites y producía
            // un halo incompleto. La elevación se comunica sólo con una escala
            // suave y una superficie algo más opaca mientras se arrastra.
            .graphicsLayer {
                translationY = dragTranslation
                scaleX = dragScale
                scaleY = dragScale
            }
            .clip(shape)
            .background(
                Color.White.copy(
                    alpha = when {
                        isDragging -> 0.22f
                        onRemove != null -> 0.065f
                        else -> 0.026f
                    },
                ),
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        if (onRemove != null && swipeOffset < -5f) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFFB94B55).copy(alpha = 0.76f))
                    .padding(end = 17.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = "Quitar",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 5.dp),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = swipeOffset }
                // El gesto de quitar sigue siendo horizontal y sólo empieza al
                // superar el touch slop en ese eje.
                .pointerInput(song.id) {
                    if (currentOnRemove != null) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, dragAmount ->
                                swipeOffset = (swipeOffset + dragAmount)
                                    .coerceIn(-swipeThresholdPx * 1.35f, 0f)
                            },
                            onDragEnd = {
                                if (swipeOffset <= -swipeThresholdPx) {
                                    currentOnRemove?.invoke()
                                    swipeOffset = 0f
                                } else {
                                    val start = swipeOffset
                                    scope.launch {
                                        val settle = Animatable(start)
                                        settle.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.62f,
                                                stiffness = 520f,
                                            ),
                                        ) {
                                            swipeOffset = value
                                        }
                                    }
                                }
                            },
                            onDragCancel = {
                                val start = swipeOffset
                                scope.launch {
                                    val settle = Animatable(start)
                                    settle.animateTo(0f, spring(stiffness = 520f)) {
                                        swipeOffset = value
                                    }
                                }
                            },
                        )
                    }
                }
                // Mantener pulsada cualquier parte de la fila (no sólo el asa)
                // levanta la canción; después el movimiento vertical sigue al dedo.
                .pointerInput(song.id, currentOnRemove != null) {
                    if (currentOnRemove != null) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                currentOnDragStart()
                            },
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
                        contentDescription = "${song.title}. Mantén pulsada la canción y arrastra para reordenar. Desliza a la izquierda para quitar."
                    }
                }
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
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
                            imageVector = Icons.Rounded.MusicNote,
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
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = song.displayArtist.ifBlank { song.album },
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (onRemove != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .semantics {
                            contentDescription = "Asa visual de arrastre para ${song.title}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = if (isDragging) 0.92f else 0.48f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

/** Píldora de una acción (aleatorio, repetir), al estilo de Cloud. */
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
) {
    val shape = RoundedCornerShape(18.dp)

    val activeProgress by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "$description activo",
    )

    // Inactivo: 10% (transparencia muy sutil que se mezcla con el fondo)
    // Activo: 85% (blanco brillante y esmerilado)
    val containerAlpha = 0.10f + (0.75f * activeProgress)

    val containerColor = Color.White.copy(alpha = containerAlpha)

    Box(
        modifier = modifier
            .width(96.dp)
            .height(36.dp)
            .graphicsLayer {
                // Aísla la composición para que DstOut solo perfore este botón
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .clip(shape) // El clip va antes de pintar los fondos
            .then(
                if (liquidGlass) {
                    Modifier.playerGlass(
                        backdrop = backdrop,
                        shape = shape,
                        surfaceColor = containerColor,
                    )
                } else {
                    // Cero bordes explícitos, puro relleno suave
                    Modifier.background(containerColor)
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val iconSize = 18.dp

        // 1. Capa de perforación (Knockout) - Solo actúa cuando está encendiéndose
        if (activeProgress > 0f) {
            val knockoutModifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    alpha = activeProgress
                    blendMode = BlendMode.DstOut
                }
            when {
                painter != null -> Icon(painter, contentDescription = null, tint = Color.Black, modifier = knockoutModifier)
                icon != null -> Icon(icon, contentDescription = null, tint = Color.Black, modifier = knockoutModifier)
            }
        }

        // 2. Capa del ícono blanco - Visible cuando está inactivo, se desvanece al encender
        if (activeProgress < 1f) {
            val whiteModifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    alpha = 1f - activeProgress
                }
            when {
                painter != null -> Icon(painter, contentDescription = description, tint = Color.White, modifier = whiteModifier)
                icon != null -> Icon(icon, contentDescription = description, tint = Color.White, modifier = whiteModifier)
            }
        }
    }
}

// ------------------------------------------------------------------ controles

/** Línea de progreso con tiempos: se toca o se arrastra para buscar. */
@Composable
private fun PlayerProgressBar(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    /** Verdadero mientras se busca la letra: la barra avisa de que hay algo en marcha. */
    busy: Boolean = false,
    /** Verdadero mientras AutoMix está cruzando hacia la siguiente canción. */
    mixing: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val progressFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var draggingFraction by remember { mutableStateOf<Float?>(null) }
    var isInteracting by remember { mutableStateOf(false) }
    val currentOnSeek by rememberUpdatedState(onSeek)
    val progressTrackHeight by animateDpAsState(
        targetValue = if (isInteracting) 11.dp else 7.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "altura barra de progreso",
    )

    val tickedFraction by animateFloatAsState(
        targetValue = progressFraction,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "avance de la pista",
    )
    val displayFraction = draggingFraction ?: tickedFraction

    fun fractionToMs(fraction: Float): Long = (safeDuration * fraction).toLong()

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // La zona táctil conserva una altura fija; solo cambia la pista
                // visible para que el layout no salte mientras se busca.
                .height(14.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        isInteracting = true
                        try {
                            // Observa el contacto en Initial sin consumirlo:
                            // tap y arrastre siguen funcionando debajo.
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
                    .background(Color.White.copy(alpha = 0.20f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(displayFraction)
                        .height(progressTrackHeight)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (mixing) 0.90f else 0.76f)),
                ) {
                    // Mientras se busca la letra o se realiza una mezcla AutoMix,
                    // un brillo recorre la barra de progreso.
                    if (busy || mixing) {
                        val sweep = rememberSweep()
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(46.dp)
                                .graphicsLayer {
                                    val travel = size.width + 46.dp.toPx()
                                    translationX = (sweep * travel) - 46.dp.toPx()
                                }
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.Transparent,
                                            Color.White.copy(alpha = 0.95f),
                                            Color.Transparent,
                                        ),
                                    ),
                                ),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(2.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
        ) {
            val shownMs = if (draggingFraction != null) {
                fractionToMs(displayFraction)
            } else {
                positionMs.coerceIn(0L, safeDuration)
            }
            Text(
                text = formatTime(shownMs),
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Text(
                text = "-" + formatTime(safeDuration - shownMs),
                color = Color.White.copy(alpha = 0.42f),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }
    }
}

/** Fila de transporte: anterior, reproducir/pausar y siguiente.
 *
 * Estos tres controles quedan deliberadamente planos también en el tema Glass:
 * sin elevación elástica ni canto iluminado de Prismal. Se conservan sus
 * tamaños, la morfología de Play/Pause, el pequeño desplazamiento direccional
 * de anterior/siguiente y la respuesta háptica.
 */
@Composable
private fun TransportControls(
    isPlaying: Boolean,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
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
            icon = painterResource(R.drawable.backward_fill),
            description = "Anterior",
        )

        IconButton(
            onClick = {
                Haptics.click(context)
                onPlayPause()
            },
            modifier = Modifier.size(76.dp),
        ) {
            PlayPauseMorphIcon(
                isPlaying = isPlaying,
                modifier = Modifier.size(70.dp),
                color = Color.White,
            )
        }

        DirectionalSkipButton(
            direction = 1,
            onClick = onNext,
            icon = painterResource(R.drawable.forward_fill),
            description = "Siguiente",
        )
    }
}

/** Botón de salto: conserva el pequeño empujón direccional al tocarlo. */
@Composable
private fun DirectionalSkipButton(
    direction: Int,
    onClick: () -> Unit,
    icon: Painter,
    description: String,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val currentOnClick by rememberUpdatedState(onClick)
    val offsetX = remember { Animatable(0f) }
    val scale = remember { Animatable(1f) }

    IconButton(
        onClick = {
            Haptics.click(context)
            currentOnClick()
            scope.launch {
                launch {
                    offsetX.animateTo(
                        targetValue = direction * 5.5f,
                        animationSpec = tween(230, easing = FastOutSlowInEasing),
                    )
                    offsetX.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                    )
                }
                launch {
                    scale.animateTo(
                        targetValue = 0.94f,
                        animationSpec = tween(120, easing = FastOutSlowInEasing),
                    )
                    scale.animateTo(
                        targetValue = 1f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = 500f),
                    )
                }
            }
        },
        modifier = modifier.size(66.dp),
    ) {
        Icon(
            painter = icon,
            contentDescription = description,
            tint = Color.White,
            modifier = Modifier
                .size(46.dp)
                .graphicsLayer {
                    translationX = offsetX.value.dp.toPx()
                    scaleX = scale.value
                    scaleY = scale.value
                },
        )
    }
}

/**
 * El recorrido de la animación de carga, de 0 a 1 y vuelta a empezar.
 *
 * Es el mismo movimiento que usa la barra de progreso cuando algo se esta
 * buscando: un brillo que pasa de un lado a otro.
 */
@Composable
private fun rememberSweep(): Float {
    val transition = rememberInfiniteTransition(label = "carga")
    val sweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "barrido",
    )
    return sweep
}

/** Fila inferior: letras, aleatorio/repetir y cola. */
@Composable
private fun BottomControls(
    lyricsOpen: Boolean,
    /** Verdadero mientras se busca la letra: el botón brilla y no se abre. */
    lyricsLoading: Boolean = false,
    /** Si la canción tiene letra, el botón de letras se puede abrir. */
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
    val modePillShape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // El fondo inmersivo ya vive en el gesto de mantener pulsada la
        // portada; el hueco del antiguo botón de pantalla completa es ahora
        // la puerta a las letras.
        CircleToggle(
            active = lyricsOpen,
            icon = if (lyricsOpen) LyricsQuoteBubbleFill else LyricsQuoteBubble,
            description = if (lyricsOpen) "Ocultar letras" else "Letras",
            onClick = onToggleLyrics,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            accentColor = accentColor,
            // Buscando letra no se puede abrir el panel: el icono avisa con
            // su brillo de que la búsqueda está en marcha. Y sin letra no hay
            // nada que abrir: el botón se apaga.
            busy = lyricsLoading,
            enabled = lyricsAvailable,
        )

        // Aleatorio y repetir conservan su cápsula original. Solo Letras y
        // Cola usan el tratamiento de estado del botón; Glass sigue con Prismal
        // y Simple usa el borde dinámico de color de portada.
        Row(
            modifier = Modifier
                .width(104.dp)
                .height(36.dp)
                .clip(modePillShape)
                .then(
                    if (liquidGlass) {
                        Modifier.playerGlass(
                            backdrop = backdrop,
                            shape = modePillShape,
                            surfaceColor = Color.White.copy(alpha = 0.16f),
                        )
                    } else {
                        Modifier.background(Color.White.copy(alpha = 0.16f))
                    },
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillHalf(active = shuffleEnabled, onClick = onToggleShuffle) {
                Icon(
                    painter = painterResource(R.drawable.ic_cupertino_shuffle),
                    contentDescription = "Aleatorio",
                    tint = Color.White,
                    modifier = Modifier
                        .size(17.dp)
                        .graphicsLayer { alpha = if (shuffleEnabled) 1f else 0.55f },
                )
            }
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color.White.copy(alpha = 0.20f)),
            )
            PillHalf(
                active = repeatMode != Player.REPEAT_MODE_OFF,
                onClick = onCycleRepeat,
            ) {
                val active = repeatMode != Player.REPEAT_MODE_OFF
                Icon(
                    painter = painterResource(
                        id = if (repeatMode == Player.REPEAT_MODE_ONE) {
                            R.drawable.ic_repeat_one
                        } else {
                            R.drawable.ic_repeat
                        },
                    ),
                    contentDescription = "Repetir",
                    tint = Color.White,
                    modifier = Modifier
                        .size(17.dp)
                        .graphicsLayer { alpha = if (active) 1f else 0.55f },
                )
            }
        }

        CircleToggle(
            active = queueOpen,
            painter = painterResource(R.drawable.ic_list_rounded),
            description = "Cola",
            onClick = onToggleQueue,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            accentColor = accentColor,
        )
    }
}

/** Mitad de una píldora inferior. */
@Composable
private fun RowScope.PillHalf(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Control circular compartido: Glass conserva su superficie Prismal; Simple
 * usa un borde de acento tomado de la portada solo mientras está activo.
 */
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
    size: Dp = 36.dp,
    iconSize: Dp = 23.dp, // Íconos agrandados (antes 19.dp)
    busy: Boolean = false,
    enabled: Boolean = true,
) {
    val physics = rememberPrismalButtonPhysics()
    val shape = RoundedCornerShape(10.dp) // Cuadrado redondeado (Squircle)

    val dim = when {
        busy -> 0.45f
        !enabled -> 0.6f
        else -> 1f
    }

    val activeProgress by animateFloatAsState(
        targetValue = if (active && enabled && !busy) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 500f),
        label = "$description activo",
    )

    // El fondo arranca en 0% (invisible inactivo) y sube hasta 85% (blanco activo)
    val containerAlpha = 0.85f * activeProgress

    val containerColor = Color.White.copy(alpha = containerAlpha)

    val interactionModifier = Modifier
        .size(size)
        .graphicsLayer {
            compositingStrategy = CompositingStrategy.Offscreen
        }
        .clip(shape)
        .then(
            if (liquidGlass) {
                Modifier
                    .prismalButtonScale(physics = physics, pressLift = 2.dp)
                    // Multiplicamos el rimAlpha por activeProgress para que el cristal
                    // desaparezca por completo cuando está inactivo.
                    .playerGlass(
                        backdrop = backdrop,
                        shape = shape,
                        surfaceColor = containerColor,
                        rimAlpha = dim * activeProgress,
                    )
                    .prismalButtonPress(physics)
            } else {
                Modifier.background(containerColor)
            },
        )

    Box(
        modifier = modifier
            .then(interactionModifier)
            .clickable(enabled = enabled && !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        val resolvedPainter = painter ?: icon?.let { rememberVectorPainter(it) }

        if (resolvedPainter != null) {
            // 1. Capa de perforación (Knockout) - Fondo perforado cuando está ACTIVO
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

            // 2. Capa del ícono INACTIVO
            if (activeProgress < 1f) {
                val inactiveAlpha = (1f - activeProgress) * when {
                    !enabled -> 0.38f
                    busy -> 0.72f
                    else -> 1f
                }

                val iconMod = if (busy) Modifier.size(iconSize).shimmerWhileWorking() else Modifier.size(iconSize)

                if (inactiveAlpha > 0f) {
                    // Usamos el color dominante de la canción, si no hay, cae a blanco
                    val inactiveTint = accentColor ?: Color.White

                    Icon(
                        painter = resolvedPainter,
                        contentDescription = description,
                        tint = inactiveTint,
                        modifier = iconMod.graphicsLayer { alpha = inactiveAlpha },
                    )
                }
            }
        }
    }
}

/**
 * Botón del idioma de la letra: abre el menú con la traducción y la
 * romanización.
 *
 * Es una gota de cristal en el tema Glass —con el menú de Prismal, que crece
 * desde el botón— y un círculo translúcido en el modo simple, con un menú
 * sencillo encima. Lo que la letra no trae sale opaco y no se puede activar.
 */
@Composable
private fun LyricsLanguageButton(
    hasRomanization: Boolean,
    showTranslation: Boolean,
    showRomanization: Boolean,
    /** Verdadero mientras se traduce la letra: el icono brilla. */
    translating: Boolean = false,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalBackdrop,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var anchorBounds by remember { mutableStateOf(Rect.Zero) }
    val physics = rememberPrismalButtonPhysics()
    val shape = CircleShape
    val fill = Color.White.copy(alpha = 0.16f)
    // Los botones aparecen con la barra de controles y se quedan.
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "botones del pie de las letras",
    )

    Row(
        modifier = modifier.graphicsLayer { this.alpha = alpha },
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .lioraMenuAnchor { anchorBounds = it }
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
                .clickable { expanded = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = "Idioma de la letra",
                tint = Color.White,
                modifier = if (translating) {
                    // Mientras se traduce, el icono brilla: el botón avisa de
                    // que la cosa está en marcha sin taparle la letra.
                    Modifier.size(19.dp).shimmerWhileWorking()
                } else {
                    Modifier.size(19.dp)
                },
            )
        }

        // En el modo simple el menú es una lista translúcida sobre la propia
        // pantalla; el cristal lo pone Prismal, en su propia ventana.
        if (!liquidGlass) {
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(Color(0xFF1C1C1E).copy(alpha = 0.92f)),
            ) {
                DropdownMenuItem(
                    text = { Text("Mostrar Traducción", color = Color.White) },
                    enabled = true,
                    onClick = {
                        onToggleTranslation()
                        expanded = false
                    },
                    leadingIcon = {
                        if (showTranslation) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        }
                    },
                )
                DropdownMenuItem(
                    text = { Text("Mostrar pronunciación", color = Color.White) },
                    enabled = hasRomanization,
                    onClick = {
                        onToggleRomanization()
                        expanded = false
                    },
                    leadingIcon = {
                        if (showRomanization) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                            )
                        }
                    },
                )
            }
        }
    }

    if (liquidGlass) {
        LioraGlassMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            anchorBounds = anchorBounds,
            backdrop = backdrop,
            width = 220.dp,
            // El menú sube sobre el botón: vive sobre las letras, no sobre la
            // barra de progreso.
            opensAbove = true,
            // Cristal normal, como el resto de la app: sin tinte encima.
            surfaceColor = Color.White.copy(alpha = 0.16f),
        ) {
            LioraGlassMenuItem(
                text = "Mostrar Traducción",
                enabled = true,
                selected = showTranslation,
                onClick = {
                    onToggleTranslation()
                    expanded = false
                },
            )
            LioraGlassMenuItem(
                text = "Mostrar pronunciación",
                enabled = hasRomanization,
                selected = showRomanization,
                onClick = {
                    onToggleRomanization()
                    expanded = false
                },
            )
        }
    }
}

/** Milisegundos a "m:ss" —o "h:mm:ss", si la pista es larga—. */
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