package com.liora.android.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.debug.LioraJankDiagnostics
import com.liora.android.data.prefs.AppStyle
import com.liora.android.data.prefs.AppThemeMode
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.ui.components.MiniPlayer
import com.liora.android.ui.components.MiniPlayerCollapsedHeight
import com.liora.android.ui.components.MiniPlayerHeight
import com.liora.android.ui.components.MiniPlayerSidePadding
import com.liora.android.ui.components.rememberBottomAreaCollapseController
import com.liora.android.ui.navigation.LioraTab
import com.liora.android.ui.navigation.LiquidGlassNavBar
import com.liora.android.ui.navigation.LiquidNavBarCollapsedGap
import com.liora.android.ui.navigation.LiquidNavBarCollapsedSize
import com.liora.android.ui.navigation.LiquidNavBarHeight
import com.liora.android.ui.navigation.LiquidNavBarPadding
import com.liora.android.ui.navigation.SimpleNavBar
import com.liora.android.ui.navigation.SimpleNavBarHeight
import com.liora.android.ui.navigation.navBarSidePadding
import com.liora.android.ui.player.AtmosphereFields
import com.liora.android.ui.player.LioraFullPlayer
import com.liora.android.ui.player.PlayerPanelSpec
import com.liora.android.ui.player.PlayerDock
import com.liora.android.ui.screens.HomeScreen
import com.liora.android.ui.screens.LibraryScreen
import com.liora.android.ui.screens.SearchScreen
import com.liora.android.ui.screens.DownloadsScreen
import com.liora.android.extensions.ExtensionsService
import com.liora.android.ui.screens.ExtensionsScreen
import com.liora.android.ui.screens.SettingsScreen
import com.liora.android.ui.screens.YoutubeLoginScreen
import com.liora.android.ui.theme.LioraSystemBars
import com.liora.android.ui.theme.LioraTheme
import com.liora.android.ui.theme.neutralScheme
import com.liora.android.ui.theme.rememberDynamicColorScheme
import com.liora.android.ui.components.isLiquidGlassSupported
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.liora.android.ui.viewmodel.MusicViewModel
import com.liora.android.service.PlaybackService
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

/** Alto de la barra de navegación con sus márgenes. */
private val NavBarAreaHeight = 86.dp

/** Aire entre la barra de música y la de navegación cuando todo está abierto. */
private val BottomAreaGap = 8.dp

/** Alto del área inferior cuando hay algo sonando (música + aire + navegación). */
private val BottomAreaWithPlayerHeight = 152.dp + BottomAreaGap

/**
 * Modo simple: la barra de música va pegada arriba de la navegación, así que el
 * bloque inferior mide exactamente la suma de las dos piezas (sin aire).
 */
private val SimpleBottomAreaWithPlayerHeight = MiniPlayerHeight + SimpleNavBarHeight

/**
 * Punto de entrada de la interfaz: lee el estilo y el modo de tema elegidos en
 * Ajustes, aplica el tema a toda la app y monta la cáscara.
 */
@Composable
fun LioraApp(
    viewModel: MusicViewModel,
    extensions: ExtensionsService,
    hasPermission: Boolean,
    onRequestPermissions: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember { LioraPrefs(context) }

    var appStyle by remember { mutableStateOf(prefs.appStyle) }
    var themeMode by remember { mutableStateOf(prefs.appThemeMode) }
    var backgroundStyle by remember { mutableStateOf(prefs.playerBackground) }
    var lyricsAnimationLevel by remember { mutableStateOf(prefs.lyricsAnimationLevel) }

    // La canción actual decide la paleta del estilo Dinámico.
    val currentSong by viewModel.currentSong.collectAsState()

    val darkTheme = when (themeMode) {
        AppThemeMode.System -> isSystemInDarkTheme()
        AppThemeMode.Light -> false
        AppThemeMode.Dark -> true
    }

    // Cada estilo viste su paleta: Dinámico la saca de la portada de la canción
    // actual, Glass se queda en grises (neutro, para no competir con el
    // cristal) y Material You usa la del teléfono, la de siempre.
    val colorSchemeOverride = when (appStyle) {
        AppStyle.Dynamic -> rememberDynamicColorScheme(song = currentSong, darkTheme = darkTheme)
        AppStyle.Glass -> remember(darkTheme) { neutralScheme(darkTheme) }
        AppStyle.Material -> null
    }

    LioraTheme(darkTheme = darkTheme, colorSchemeOverride = colorSchemeOverride) {
        // Las barras del sistema siguen al modo elegido dentro de la app.
        LioraSystemBars(darkTheme = darkTheme)

        LioraAppContent(
            viewModel = viewModel,
            extensions = extensions,
            hasPermission = hasPermission,
            onRequestPermissions = onRequestPermissions,
            appStyle = appStyle,
            themeMode = themeMode,
            onAppStyleChange = { style ->
                appStyle = style
                prefs.appStyle = style
            },
            onThemeModeChange = { mode ->
                themeMode = mode
                prefs.appThemeMode = mode
            },
            backgroundStyle = backgroundStyle,
            onBackgroundStyleChange = { style ->
                backgroundStyle = style
                prefs.playerBackground = style
            },
            lyricsAnimationLevel = lyricsAnimationLevel,
            onLyricsAnimationLevelChange = { level ->
                lyricsAnimationLevel = level
                prefs.lyricsAnimationLevel = level
            },
        )
    }
}

/**
 * Cáscara de la app: contenido + mini reproductor + navegación inferior.
 *
 * El contenido se dibuja por debajo de las barras y se copia al backdrop
 * (cristal líquido) o se registra para Haze (modo simple).
 *
 * El área inferior es adaptativa, igual que en Cloud: al bajar por la lista el
 * mini reproductor se comprime y baja, y la píldora de navegación se convierte
 * en un círculo, de modo que ambas barras terminan fusionadas en una sola fila.
 */
@Composable
private fun LioraAppContent(
    viewModel: MusicViewModel,
    extensions: ExtensionsService,
    hasPermission: Boolean,
    onRequestPermissions: () -> Unit,
    appStyle: AppStyle,
    themeMode: AppThemeMode,
    onAppStyleChange: (AppStyle) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    backgroundStyle: PlayerBackground,
    onBackgroundStyleChange: (PlayerBackground) -> Unit,
    /** Nivel de animación de las letras que los dos consumidores comparten. */
    lyricsAnimationLevel: LyricAnimationLevel,
    onLyricsAnimationLevelChange: (LyricAnimationLevel) -> Unit,
) {
    // Solo el estilo Glass usa PrismalAGSL; Material You y Dinámico conservan
    // la navegación simple. Prismal degrada sus efectos automáticamente en
    // API 25–32; Android 7.0 (API 24) mantiene el fallback Haze.
    val liquidGlass = appStyle == AppStyle.Glass && isLiquidGlassSupported()
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var downloadsOpen by rememberSaveable { mutableStateOf(false) }

    // La seccion de extensiones ocupa la pantalla entera: su catalogo puede
    // ser largo y no cabe dentro del scroll de Ajustes.
    var showExtensions by rememberSaveable { mutableStateOf(false) }

    /** El reproductor completo se despliega al tocar el mini reproductor. */
    var playerOpen by remember { mutableStateOf(false) }

    val hazeState = rememberHazeState()
    val backgroundColor = MaterialTheme.colorScheme.background
    val backdrop = rememberPrismalGlassLayer(
        onDraw = remember(backgroundColor) {
            {
                drawRect(backgroundColor)
                drawContent()
            }
        },
    )

    val currentSong by viewModel.currentSong.collectAsState()
    val currentProviderTrack by viewModel.providerTrack.collectAsState()
    val youtubeSignedInForPlayer by viewModel.signedIn.collectAsState()
    val currentYoutubeLiked by viewModel.currentYoutubeLiked.collectAsState()
    val youtubeLikeBusy by viewModel.youtubeLikeBusy.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    // La intención de sonar: el botón la mira, porque mientras la canción
    // carga todavía no suena pero va a sonar.
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val playbackProgress by viewModel.progress.collectAsState()
    val neighbors by viewModel.neighbors.collectAsState()
    val queueSongs by viewModel.queueSongs.collectAsState()
    val upNextQueue by viewModel.upNextQueue.collectAsState()
    val queueCurrentIndex by viewModel.queueCurrentIndex.collectAsState()
    val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()
    val lyricsLoading by viewModel.lyricsLoading.collectAsState()
    val lyricsAttribution by viewModel.lyricsAttribution.collectAsState()
    val lyricsTranslation by viewModel.lyricsTranslation.collectAsState()
    val lyricsTranslationVisible by viewModel.lyricsTranslationVisible.collectAsState()
    val translationError by viewModel.translationError.collectAsState()
    val streamMatch by viewModel.streamMatch.collectAsState()
    val downloadMessage by viewModel.downloadMessage.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val notificationPermissionRequests by viewModel.notificationPermissionRequests.collectAsState()
    val youtubeLoginRequest by viewModel.youtubeLoginRequest.collectAsState()
    val youtubeLoginError by viewModel.youtubeLoginError.collectAsState()
    val youtubeLoginValidating by viewModel.youtubeLoginValidating.collectAsState()
    val isMixing by viewModel.isMixing.collectAsState()
    val mixVisualState by viewModel.mixVisualState.collectAsState()
    val downloadSnackbar = remember { SnackbarHostState() }

    // El permiso de notificaciones se pide al empezar la primera descarga, no
    // al abrir la app. Si el usuario lo deniega, la descarga sigue igual: solo
    // se queda sin el aviso de progreso.
    val context = LocalContext.current
    val permissionContext = context
    val playerUiPrefs = remember {
        context.getSharedPreferences("liora_player_ui", android.content.Context.MODE_PRIVATE)
    }
    var fullBleedArtwork by remember {
        mutableStateOf(playerUiPrefs.getBoolean("full_bleed_artwork", true))
    }

    // La acción Me gusta de la notificación entra por el mismo ViewModel que
    // usa PlayerUi, de modo que el estado remoto y el espejo local no divergen.
    DisposableEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context, intent: Intent) {
                if (intent.action == PlaybackService.ACTION_NOTIFICATION_LIKE) {
                    viewModel.likeCurrentYoutubeTrack()
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(PlaybackService.ACTION_NOTIFICATION_LIKE),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    // El servicio usa estos datos para mostrar Outline o Bold y desactivar el
    // botón cuando la pista activa no pertenece a una sesión de YouTube Music.
    LaunchedEffect(
        currentSong?.id,
        currentProviderTrack?.id,
        currentYoutubeLiked,
        youtubeSignedInForPlayer,
    ) {
        context.sendBroadcast(
            Intent(PlaybackService.ACTION_UPDATE_NOTIFICATION_LIKE_STATE)
                .setPackage(context.packageName)
                .putExtra(PlaybackService.EXTRA_NOTIFICATION_LIKED, currentYoutubeLiked)
                .putExtra(
                    PlaybackService.EXTRA_NOTIFICATION_LIKE_ENABLED,
                    currentProviderTrack?.providerId == "ytmusic" && youtubeSignedInForPlayer,
                ),
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(notificationPermissionRequests) {
        if (notificationPermissionRequests <= 0) return@LaunchedEffect
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return@LaunchedEffect
        val granted = ContextCompat.checkSelfPermission(
            permissionContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(downloadMessage) {
        val message = downloadMessage ?: return@LaunchedEffect
        downloadSnackbar.showSnackbar(message)
        viewModel.dismissDownloadMessage()
    }

    /** Altura a la que reposa la barra del mini reproductor, en píxeles. */
    var miniTopPx by remember { mutableStateOf(0f) }
    /** Recorrido vertical de la hoja: la altura real del viewport en píxeles. */
    var playerViewportHeightPx by remember { mutableFloatStateOf(0f) }
    val playerSheetTravelPx = playerViewportHeightPx.takeIf { it > 1f } ?: 2000f

    // El dock conserva la geometría compartida entre la barra y la portada grande.
    // La copia compartida debe estar lista antes de ocultar la portada de la
    // barra. Evita el destello cuando el reproductor aún está midiendo el destino.
    var coverFlightReady by remember { mutableStateOf(false) }
    // Distingue el regreso desde PlayerUi de la aparición normal de una nueva pista.
    var returningToMini by remember { mutableStateOf(false) }
    LaunchedEffect(currentSong?.id) {
        coverFlightReady = false
        returningToMini = false
    }

    val collapseController = rememberBottomAreaCollapseController()
    val hasSong = currentSong != null
    SideEffect { collapseController.updateHasMiniPlayer(hasSong) }

    // El despliegue del reproductor lo manda el dedo: 0 es la barra y 1 la
    // pantalla completa. La barra lo conduce al subirla y el propio panel al
    // bajarlo; las animaciones de asentamiento viven acá para que no se corten
    // cuando la barra deja de existir.
    val playerUnfold = remember { Animatable(0f) }
    val playerScope = rememberCoroutineScope()
    // Lee exactamente el progreso que anima el panel: no crea un segundo reloj.
    val playerDock = remember(playerUnfold) { PlayerDock { playerUnfold.value } }
    // Solo cambia dos veces por apertura: evita recomponer LioraApp en cada
    // fotograma del Animatable y sirve como salida segura si una portada aún
    // no tiene geometría disponible para el vuelo compartido.
    val playerFullyExpanded by remember(playerUnfold) {
        derivedStateOf { playerUnfold.value >= 0.9985f }
    }

    /** Un dedo lleva el reproductor: la barra sigue viva con él. */
    var miniDragging by remember { mutableStateOf(false) }

    // Al cerrar del todo, la barra recupera el mando y suelta el arrastre.
    LaunchedEffect(playerOpen) {
        if (!playerOpen) {
            miniDragging = false
            coverFlightReady = false
        } else {
            returningToMini = false
        }
    }

    // El color de la portada —y, si el fondo es el vivo, su campo con la receta
    // de kawarp— se preparan mientras la canción suena en el mini reproductor:
    // así el reproductor completo nace ya con su fondo puesto. Se reutiliza el
    // mismo context declarado arriba para el receptor de la notificación.
    LaunchedEffect(currentSong?.id, backgroundStyle) {
        currentSong?.let {
            ArtworkRepository.seedColor(context, it)
            if (backgroundStyle == PlayerBackground.Kawarp) {
                AtmosphereFields.load(context, it)
            }
        }
    }

    val tabs = LioraTab.entries
    val selectedTab = tabs[selectedIndex.coerceIn(0, tabs.lastIndex)]
    val youtubeLoginReq = youtubeLoginRequest
    val diagnosticScreen = when {
        youtubeLoginReq != null -> "Login"
        playerOpen -> "Player"
        showExtensions -> "Extensions"
        downloadsOpen -> "Downloads"
        searchOpen -> "Search"
        else -> selectedTab.name
    }
    SideEffect {
        LioraJankDiagnostics.setUiState("Screen", diagnosticScreen)
        LioraJankDiagnostics.setUiState(
            "RenderMode",
            if (liquidGlass) "LiquidGlass" else appStyle.name,
        )
    }

    val navigationBarInsets = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()
    val bottomPadding = navigationBarInsets + if (liquidGlass) {
        if (hasSong) BottomAreaWithPlayerHeight else NavBarAreaHeight
    } else {
        if (hasSong) SimpleBottomAreaWithPlayerHeight else SimpleNavBarHeight
    }

    val onSelect: (LioraTab) -> Unit = { tab ->
        searchOpen = false
        downloadsOpen = false
        // Al cambiar de seccion tambien se cierra la pantalla de extensiones:
        // si no, el boton no hace nada y parece que la app esta colgada.
        showExtensions = false
        selectedIndex = tab.ordinal
    }

    BackHandler(enabled = youtubeLoginReq != null || searchOpen || showExtensions || downloadsOpen) {
        when {
            youtubeLoginReq != null -> viewModel.cancelYoutubeLogin()
            showExtensions -> showExtensions = false
            downloadsOpen -> downloadsOpen = false
            else -> searchOpen = false
        }
    }

    // Cambiar de pantalla devuelve la lista arriba, así que el área inferior
    // vuelve a su sitio: si no, quedaría comprimida sin nada que lo explique.
    LaunchedEffect(selectedTab, searchOpen, showExtensions, downloadsOpen) {
        collapseController.expand()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // El fondo lo pinta la app, no la ventana. Sin esto, las pantallas
            // que no dibujan su propia superficie dejaban ver el blanco del
            // tema Light del manifest y el modo oscuro se rompía por completo.
            .background(backgroundColor)
            .onSizeChanged { playerViewportHeightPx = it.height.toFloat() },
    ) {
        if (youtubeLoginReq != null) {
            YoutubeLoginScreen(
                request = youtubeLoginReq,
                errorMessage = youtubeLoginError,
                validating = youtubeLoginValidating,
                onCaptured = viewModel::onYoutubeSessionCaptured,
                onCancel = { viewModel.cancelYoutubeLogin() },
                modifier = Modifier.fillMaxSize(),
            )
        } else if (showExtensions) {
            ExtensionsScreen(
                service = extensions,
                onBack = { showExtensions = false },
                hazeState = hazeState,
                bottomPadding = bottomPadding,
            )
        } else if (downloadsOpen) {
            DownloadsScreen(
                viewModel = viewModel,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                bottomPadding = bottomPadding,
                onBack = { downloadsOpen = false },
            )
        } else if (searchOpen) {
            SearchScreen(
                viewModel = viewModel,
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                bottomPadding = bottomPadding,
                collapseConnection = collapseController.nestedScrollConnection,
            )
        } else {
            when (selectedTab) {
                LioraTab.Home -> HomeScreen(
                    viewModel = viewModel,
                    hasPermission = hasPermission,
                    onRequestPermissions = onRequestPermissions,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    bottomPadding = bottomPadding,
                    collapseConnection = collapseController.nestedScrollConnection,
                    onOpenSearch = { searchOpen = true },
                    onOpenDownloads = { downloadsOpen = true },
                )

                LioraTab.Library -> LibraryScreen(
                    viewModel = viewModel,
                    liquidGlass = liquidGlass,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    bottomPadding = bottomPadding,
                    collapseConnection = collapseController.nestedScrollConnection,
                    onOpenDownloads = { downloadsOpen = true },
                    onOpenAccount = viewModel::startYoutubeSignIn,
                )

                LioraTab.Settings -> SettingsScreen(
                    viewModel = viewModel,
                    extensions = extensions,
                    onOpenExtensions = { showExtensions = true },
                    liquidGlass = liquidGlass,
                    appStyle = appStyle,
                    themeMode = themeMode,
                    onAppStyleChange = onAppStyleChange,
                    onThemeModeChange = onThemeModeChange,
                    backgroundStyle = backgroundStyle,
                    onBackgroundStyleChange = onBackgroundStyleChange,
                    lyricsAnimationLevel = lyricsAnimationLevel,
                    onLyricsAnimationLevelChange = onLyricsAnimationLevelChange,
                    backdrop = backdrop,
                    hazeState = hazeState,
                    bottomPadding = bottomPadding,
                    collapseConnection = collapseController.nestedScrollConnection,
                    autoMix = viewModel.autoMix.value,
                    onAutoMixChange = viewModel::setAutoMix,
                    smartFadeEnabled = viewModel.smartFadeEnabled.value,
                    onSmartFadeEnabledChange = viewModel::setSmartFadeEnabled,
                    skipSilence = viewModel.skipSilence.value,
                    onSkipSilenceChange = viewModel::setSkipSilence,
                )
            }
        }

        // El mini reproductor y el reproductor completo viven en el mismo
        // lienzo: la barra se apaga bajo el panel y el panel la releva.
        if (youtubeLoginReq == null) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.fillMaxSize()) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            // La franja inferior (navegación + barra) va por encima
                            // del reproductor: así se la ve bajar y apagarse durante
                            // el despliegue, como en Apple Music, y la superficie que
                            // se recolorea es la suya.
                            .zIndex(if (liquidGlass) 9f else 10.5f)
                            .fillMaxWidth()
                            .height(
                                if (liquidGlass) {
                                    if (hasSong) BottomAreaWithPlayerHeight else NavBarAreaHeight
                                } else {
                                    // En modo simple el bloque es la suma de sus piezas (la
                                    // navegación ya incluye su inset de gestos).
                                    navigationBarInsets +
                                            if (hasSong) SimpleBottomAreaWithPlayerHeight else SimpleNavBarHeight
                                },
                            ),
                    ) {
                        // Sigue al dedo mientras se hace scroll y se asienta con un muelle.
                        // El morph del área inferior es exclusivo del cristal líquido: en
                        // modo simple (Haze) las barras quedan pegadas y no se anima nada.
                        val collapseState = animateFloatAsState(
                            targetValue = if (hasSong && liquidGlass) collapseController.target else 0f,
                            animationSpec = if (collapseController.directManipulation) {
                                snap()
                            } else {
                                spring(
                                    dampingRatio = .82f,
                                    stiffness = 430f,
                                    visibilityThreshold = .001f,
                                )
                            },
                            label = "colapso del area inferior",
                        )
                        val collapse = collapseState.value

                        val density = LocalDensity.current
                        // El círculo se centra en la franja de navegación, que va pegada al
                        // borde inferior con su inset de gestos: su centro queda a
                        // margen + media píldora + inset del borde de abajo. El mini
                        // reproductor tiene que caer en esa misma fila, así que baja
                        // (alto del área - centro de la franja - medio reproductor).
                        val navRowCenter =
                            LiquidNavBarPadding + LiquidNavBarHeight / 2 + navigationBarInsets
                        val collapseDrop = (
                                BottomAreaWithPlayerHeight - navRowCenter -
                                        MiniPlayerCollapsedHeight / 2
                                ).coerceAtLeast(0.dp)
                        // Al comprimirse, la navegación se abre hacia los bordes (con el
                        // mismo margen que usa la barra), así que el mini reproductor
                        // arranca donde termina el círculo y acaba donde empieza la
                        // búsqueda: los tres comparten fila y respiro.
                        val sideInset = if (liquidGlass) {
                            (
                                    navBarSidePadding(collapse) + LiquidNavBarCollapsedSize +
                                            LiquidNavBarCollapsedGap - MiniPlayerSidePadding
                                    ) * collapse
                        } else {
                            0.dp
                        }
                        val sideInsetPx = with(density) { sideInset.toPx() }
                        val collapseDropPx = with(density) {
                            (if (liquidGlass) collapseDrop else 0.dp).toPx()
                        }
                        val expandedDropPx = with(density) { 12.dp.toPx() }
                        val miniPlayerWidth = (maxWidth - sideInset * 2).coerceAtLeast(1.dp)

                        // Cuánto baja la franja de navegación al abrirse el
                        // reproductor: su propia altura con su inset de gestos.
                        val navSlidePx = with(density) {
                            if (liquidGlass) {
                                (LiquidNavBarPadding + LiquidNavBarHeight + navigationBarInsets).toPx()
                            } else {
                                (SimpleNavBarHeight + navigationBarInsets).toPx()
                            }
                        }

                        // La navegación acompaña al gesto, como en Apple Music: el
                        // panel la empuja hacia abajo (recorre su alto en la primera
                        // mitad del despliegue) y se apaga antes de llegar abajo.
                        // Va por encima del reproductor para que se la vea caer, y
                        // por debajo de la barra del mini.
                        val navSlide = if (liquidGlass) {
                            Modifier
                        } else {
                            Modifier
                                .zIndex(10.5f)
                                .graphicsLayer {
                                    val unfold = playerUnfold.value
                                    translationY = navSlidePx * (unfold / 0.5f).coerceIn(0f, 1f)
                                    alpha = (1f - unfold / 0.25f).coerceIn(0f, 1f)
                                }
                        }

                        if (liquidGlass) {
                            LiquidGlassNavBar(
                                selected = selectedTab,
                                onSelect = onSelect,
                                backdrop = backdrop,
                                onSearchClick = { searchOpen = true },
                                searchSelected = searchOpen,
                                collapseProgress = collapse,
                                onExpandBottomArea = collapseController::expand,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(navSlide),
                            )
                        } else {
                            SimpleNavBar(
                                selected = selectedTab,
                                onSelect = onSelect,
                                onSearchClick = { searchOpen = true },
                                searchSelected = searchOpen,
                                hazeState = hazeState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .then(navSlide),
                            )
                        }

                        currentSong?.let { song ->
                            // La barra se retira cuando el reproductor toma la pantalla;
                            // al cerrar vuelve, deslizándose desde el propio reproductor.
                            AnimatedVisibility(
                                // Mantiene la barra visible hasta que el destino del
                                // vuelo esté medido. Así no desaparece la portada antes
                                // de que exista la copia compartida.
                                visible = !playerOpen || miniDragging || !playerFullyExpanded,
                                // El cierre del panel ya conduce la entrada: la barra
                                // aparece en el mismo punto en el que aterriza la portada.
                                enter = if (playerOpen || returningToMini) {
                                    EnterTransition.None
                                } else {
                                    fadeIn(
                                        animationSpec = tween(
                                            durationMillis = 220,
                                            delayMillis = 40,
                                            easing = FastOutSlowInEasing,
                                        ),
                                    )
                                },
                                exit = fadeOut(
                                    animationSpec = tween(
                                        durationMillis = 120,
                                        easing = FastOutSlowInEasing,
                                    ),
                                ),
                                modifier = if (liquidGlass) {
                                    Modifier
                                        .width(miniPlayerWidth)
                                        .graphicsLayer {
                                            val progress = collapseState.value
                                            translationX = sideInsetPx
                                            translationY = expandedDropPx * (1f - progress) +
                                                    collapseDropPx * progress
                                        }
                                        .zIndex(11f)
                                } else {
                                    // Pegada a la navegación: ocupa todo el ancho y reposa
                                    // justo encima, porque el área mide la suma de las dos.
                                    // Va por encima del reproductor que sube, como la barra
                                    // de Apple Music, y se apaga cuando el panel la tapa.
                                    Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (playerOpen && coverFlightReady) 9.5f else 11f)
                                },
                            ) {
                                MiniPlayer(
                                    song = song,
                                    previousSong = neighbors.previous,
                                    nextSong = neighbors.next,
                                    playWhenReady = playWhenReady,
                                    streamMatch = streamMatch?.track,
                                    onPlayStream = { viewModel.playStreamOf(song) },
                                    progressFraction = playbackProgress.fraction,
                                    collapseProgress = collapse,
                                    onTogglePlay = { viewModel.togglePlayPause() },
                                    onPrevious = { viewModel.skipToPrevious() },
                                    onPreviousSong = { viewModel.skipToPreviousSong() },
                                    onNext = { viewModel.skipToNext() },
                                    onOpenFromTap = {
                                        if (!playerOpen) {
                                            returningToMini = false
                                            coverFlightReady = false
                                            playerOpen = true
                                            playerScope.launch {
                                                playerUnfold.animateTo(1f, PlayerPanelSpec)
                                            }
                                        }
                                    },
                                    onOpenDragStart = {
                                        // El reproductor nace ya con el panel en su
                                        // sitio: desde el primer tramo el dedo manda.
                                        returningToMini = false
                                        coverFlightReady = false
                                        if (!playerOpen) playerOpen = true
                                        miniDragging = true
                                    },
                                    onOpenDrag = { dy ->
                                        // Subir la altura entera de la barra despliega
                                        // el panel entero, como en Apple Music.
                                        val range = if (miniTopPx > 1f) miniTopPx else 2000f
                                        playerScope.launch {
                                            playerUnfold.snapTo(
                                                (playerUnfold.value - dy / range).coerceIn(0f, 1f),
                                            )
                                        }
                                    },
                                    onOpenDragEnd = { velocityY ->
                                        val range = if (miniTopPx > 1f) miniTopPx else 2000f
                                        val targetOpen = when {
                                            velocityY < -1_200f -> true
                                            velocityY > 1_200f -> false
                                            else -> playerUnfold.value >= 0.45f
                                        }
                                        val normalizedVelocity = (-velocityY / range).coerceIn(-3f, 3f)
                                        if (targetOpen) {
                                            miniDragging = false
                                            playerScope.launch {
                                                playerUnfold.animateTo(
                                                    targetValue = 1f,
                                                    animationSpec = PlayerPanelSpec,
                                                    initialVelocity = normalizedVelocity,
                                                )
                                            }
                                        } else {
                                            // Vuelve a su sitio: el panel baja y, ya
                                            // invisible, la barra se rearma sola.
                                            playerScope.launch {
                                                playerUnfold.animateTo(
                                                    targetValue = 1f,
                                                    animationSpec = PlayerPanelSpec,
                                                    initialVelocity = normalizedVelocity,
                                                )
                                                returningToMini = true
                                                playerOpen = false
                                                miniDragging = false
                                            }
                                        }
                                    },
                                    liquidGlass = liquidGlass,
                                    backdrop = backdrop,
                                    hazeState = hazeState,
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            // Dónde reposa la barra: es la altura desde
                                            // la que arranca el despliegue del reproductor.
                                            if (coords.positionInRoot().y > 0f) {
                                                miniTopPx = coords.positionInRoot().y
                                            }
                                        },
                                    artworkModifier = Modifier
                                        // La portada de la barra se mide para que la
                                        // copia que vuela sepa de dónde sale; en
                                        // cuanto la copia queda encima (idéntica, al
                                        // mismo píxel) la de la barra se apaga, para
                                        // que nunca haya dos portadas a la vez.
                                        .graphicsLayer {
                                            // Solo se oculta cuando la copia compartida
                                            // ya tiene un destino válido y se dibuja encima.
                                            alpha = if (playerOpen && coverFlightReady) 0f else 1f
                                        }
                                        .onGloballyPositioned { coords ->
                                            if (coords.size.width > 0) {
                                                playerDock.reportMiniArtwork(coords)
                                            }
                                        },
                                    isMixing = isMixing,
                                )
                            }
                        }
                    }

                    // Reproductor completo: se despliega desde la barra del mini
                    // reproductor y, al cerrar, recorre el camino a la inversa.
                    AnimatedVisibility(
                        visible = playerOpen && currentSong != null,
                        enter = EnterTransition.None,
                        // El recorrido vertical lo conduce `unfold`; al llegar al
                        // mini solo hace falta retirar el resto del panel sin retraso.
                        exit = fadeOut(
                            animationSpec = tween(
                                durationMillis = 120,
                                easing = FastOutSlowInEasing,
                            ),
                        ),
                        modifier = Modifier.zIndex(10f),
                    ) {
                        currentSong?.let { song ->
                            LioraFullPlayer(
                                song = song,
                                isPlaying = isPlaying,
                                playWhenReady = playWhenReady,
                                backgroundStyle = backgroundStyle,
                                progress = playbackProgress,
                                queue = queueSongs,
                                upNextQueue = upNextQueue,
                                queueCurrentIndex = queueCurrentIndex,
                                onPlayUpNext = viewModel::playUserQueueItem,
                                onRemoveUpNext = viewModel::removeFromUserQueue,
                                onMoveUpNext = viewModel::moveUserQueueItemBy,
                                onClearUpNext = viewModel::clearUserQueue,
                                onPlayContextQueueIndex = viewModel::playContextQueueAt,
                                playlists = playlists,
                                currentPlaylistTrack = viewModel.currentPlaylistTrack(),
                                onAddToPlaylists = viewModel::addCurrentSongToPlaylists,
                                lyrics = lyrics,
                                lyricsLoading = lyricsLoading,
                                lyricsAttribution = lyricsAttribution,
                                lyricsTranslation = lyricsTranslation,
                                lyricsTranslationVisible = lyricsTranslationVisible,
                                onToggleLyricsTranslation = viewModel::setLyricsTranslationVisible,
                                translationError = translationError,
                                onDismissTranslationError = viewModel::dismissTranslationError,
                                lyricsAnimationLevel = lyricsAnimationLevel,
                                shuffleEnabled = shuffleEnabled,
                                repeatMode = repeatMode,
                                isMixing = isMixing,
                                mixVisualState = mixVisualState,
                                onClose = {
                                    returningToMini = true
                                    playerOpen = false
                                },
                                unfold = playerUnfold,
                                onPlayPause = { viewModel.togglePlayPause() },
                                onPrevious = { viewModel.skipToPrevious() },
                                onNext = { viewModel.skipToNext() },
                                onSeek = { viewModel.seekTo(it) },
                                onToggleShuffle = { viewModel.toggleShuffle() },
                                onCycleRepeat = { viewModel.cycleRepeat() },
                                onLikeYoutubeTrack = viewModel::likeCurrentYoutubeTrack,
                                canLikeYoutubeTrack = currentProviderTrack?.providerId == "ytmusic" && youtubeSignedInForPlayer,
                                youtubeTrackLiked = currentYoutubeLiked,
                                youtubeLikeBusy = youtubeLikeBusy,
                                sheetTravelPx = playerSheetTravelPx,
                                dock = playerDock,
                                onCoverFlightStateChange = { ready ->
                                    // Una vez lista, permanece así durante todo el
                                    // reproductor; solo playerOpen=false la reinicia.
                                    if (ready) coverFlightReady = true
                                },
                                liquidGlass = liquidGlass,
                                fullBleedArtwork = fullBleedArtwork,
                                onFullBleedArtworkChange = { value ->
                                    fullBleedArtwork = value
                                    playerUiPrefs.edit().putBoolean("full_bleed_artwork", value).apply()
                                },
                            )
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = downloadSnackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = bottomPadding + 12.dp),
        )
    }
}