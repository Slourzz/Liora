package com.liora.android.ui

import com.liora.android.ui.player.CanvasPlayerCache
import androidx.compose.runtime.produceState
import android.Manifest
import android.widget.Toast
import com.liora.android.ui.components.VideoExperimentalDialog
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import com.liora.android.data.art.ArtworkRepository
import com.liora.android.data.model.AudioFolder
import com.liora.android.data.prefs.AppStyle
import com.liora.android.data.prefs.AppThemeMode
import com.liora.android.data.prefs.CoverTransitionStyle
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.data.video.VideoModeState
import com.liora.android.debug.LioraJankDiagnostics
import com.liora.android.extensions.ExtensionsService
import com.liora.android.service.PlaybackService
import com.liora.android.ui.components.AppleMusicLoginWebContent
import com.liora.android.ui.components.LocalLioraGlassMode
import com.liora.android.ui.components.rememberLioraOverlayHostState
import com.liora.android.ui.components.LocalLioraOverlayHost
import com.liora.android.ui.components.LioraOverlayHostLayer
import com.liora.android.ui.components.MiniPlayer
import com.liora.android.ui.components.MiniPlayerCollapsedHeight
import com.liora.android.ui.components.MiniPlayerHeight
import com.liora.android.ui.components.MiniPlayerSidePadding
import com.liora.android.ui.components.SpotifyLoginWebContent
import com.liora.android.ui.components.isLiquidGlassSupported
import com.liora.android.ui.components.rememberBottomAreaCollapseController
import com.liora.android.ui.launch.LioraLaunchIntroOverlay
import com.liora.android.ui.launch.LocalLaunchIntro
import com.liora.android.ui.launch.rememberLioraLaunchIntroState
import com.liora.android.ui.navigation.HazeGlassNavBar
import com.liora.android.ui.navigation.LioraTab
import com.liora.android.ui.navigation.LiquidGlassNavBar
import com.liora.android.ui.navigation.LiquidNavBarCollapsedGap
import com.liora.android.ui.navigation.LiquidNavBarCollapsedSize
import com.liora.android.ui.navigation.LiquidNavBarHeight
import com.liora.android.ui.navigation.LiquidNavBarPadding
import com.liora.android.ui.navigation.navBarSidePadding
import com.liora.android.ui.onboarding.LioraOnboardingFlow
import com.liora.android.ui.onboarding.OnboardingBrowserBehindScale
import com.liora.android.ui.onboarding.OnboardingBrowserSheet
import com.liora.android.ui.onboarding.OnboardingBrowserSpring
import com.liora.android.ui.onboarding.OnboardingEnterRevealTransition
import com.liora.android.ui.onboarding.OnboardingFolderItem
import com.liora.android.ui.onboarding.OnboardingMatteColors
import com.liora.android.ui.onboarding.OnboardingPage
import com.liora.android.ui.onboarding.OnboardingPillButton
import com.liora.android.ui.onboarding.OnboardingProvider
import com.liora.android.ui.onboarding.OnboardingProviderSetupPage
import com.liora.android.ui.onboarding.OnboardingProviderSquircle
import com.liora.android.ui.onboarding.OnboardingStep
import com.liora.android.ui.onboarding.OnboardingUiState
import com.liora.android.ui.onboarding.YtMusicChoice
import com.liora.android.ui.player.AtmosphereFields
import com.liora.android.ui.player.LioraFullPlayer
import com.liora.android.ui.player.PlayerDock
import com.liora.android.ui.player.PlayerPanelSpec
import com.liora.android.ui.screens.DownloadsScreen
import com.liora.android.ui.screens.ExtensionsScreen
import com.liora.android.ui.screens.HomeScreen
import com.liora.android.ui.screens.LibraryScreen
import com.liora.android.ui.screens.SearchScreen
import com.liora.android.ui.screens.SettingsScreen
import com.liora.android.ui.screens.YoutubeLoginScreen
import com.liora.android.ui.theme.Inter
import com.liora.android.ui.theme.LioraSystemBars
import com.liora.android.ui.theme.LioraTheme
import com.liora.android.ui.theme.neutralScheme
import com.liora.android.ui.theme.rememberDynamicColorScheme
import com.liora.android.ui.viewmodel.MusicViewModel
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

/** Alto de la barra de navegación con sus márgenes. */
private val NavBarAreaHeight = 86.dp

/** Aire entre la barra de música y la de navegación cuando todo está abierto. */
private val BottomAreaGap = 8.dp

/** Alto del área inferior cuando hay algo sonando (música + aire + navegación). */
private val BottomAreaWithPlayerHeight = 152.dp + BottomAreaGap

/**
- Modo simple: la barra de música va pegada arriba de la navegación, así que el
- bloque inferior mide exactamente la suma de las dos piezas (sin aire).
 */
private val SimpleBottomAreaWithPlayerHeight =
    MiniPlayerHeight + LiquidNavBarHeight + LiquidNavBarPadding * 2

/**
- Punto de entrada de la interfaz: lee el estilo y el modo de tema elegidos en
- Ajustes, aplica el tema a toda la app y monta la cáscara.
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

    var themesEnabled by remember { mutableStateOf(prefs.themesEnabled) }
    var liquidGlassEnabled by remember { mutableStateOf(prefs.liquidGlassEnabled) }
    var appStyle by remember {
        val stored = prefs.appStyle
        mutableStateOf(
            if (themesEnabled && stored == AppStyle.Glass) AppStyle.Material else stored,
        )
    }
    var themeMode by remember { mutableStateOf(prefs.appThemeMode) }
    var backgroundStyle by remember { mutableStateOf(prefs.playerBackground) }
    var lyricsAnimationLevel by remember { mutableStateOf(prefs.lyricsAnimationLevel) }

    val currentSong by viewModel.currentSong.collectAsState()

    val darkTheme = when (themeMode) {
        AppThemeMode.System -> isSystemInDarkTheme()
        AppThemeMode.Light -> false
        AppThemeMode.Dark -> true
    }

    val colorSchemeOverride = if (!themesEnabled) {
        remember(darkTheme) { neutralScheme(darkTheme) }
    } else {
        when (appStyle) {
            AppStyle.Dynamic -> rememberDynamicColorScheme(song = currentSong, darkTheme = darkTheme)
            AppStyle.Material -> null
            AppStyle.Glass -> null
        }
    }

    val liquidGlass = !themesEnabled && liquidGlassEnabled && isLiquidGlassSupported()
    val isGlassMode = appStyle == AppStyle.Glass || liquidGlass

    LioraTheme(darkTheme = darkTheme, colorSchemeOverride = colorSchemeOverride) {
        LioraSystemBars(darkTheme = darkTheme)

        CompositionLocalProvider(LocalLioraGlassMode provides isGlassMode) {
            LioraAppContent(
                viewModel = viewModel,
                extensions = extensions,
                hasPermission = hasPermission,
                onRequestPermissions = onRequestPermissions,
                appStyle = appStyle,
                themeMode = themeMode,
                themesEnabled = themesEnabled,
                liquidGlassEnabled = liquidGlassEnabled,
                onThemesEnabledChange = { enabled ->
                    themesEnabled = enabled
                    prefs.themesEnabled = enabled
                    if (enabled && appStyle == AppStyle.Glass) {
                        appStyle = AppStyle.Material
                        prefs.appStyle = AppStyle.Material
                    }
                },
                onLiquidGlassChange = { enabled ->
                    liquidGlassEnabled = enabled
                    prefs.liquidGlassEnabled = enabled
                },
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
}

@Composable
private fun LioraAppContent(
    viewModel: MusicViewModel,
    extensions: ExtensionsService,
    hasPermission: Boolean,
    onRequestPermissions: () -> Unit,
    appStyle: AppStyle,
    themeMode: AppThemeMode,
    themesEnabled: Boolean,
    liquidGlassEnabled: Boolean,
    onThemesEnabledChange: (Boolean) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onAppStyleChange: (AppStyle) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    backgroundStyle: PlayerBackground,
    onBackgroundStyleChange: (PlayerBackground) -> Unit,
    lyricsAnimationLevel: LyricAnimationLevel,
    onLyricsAnimationLevelChange: (LyricAnimationLevel) -> Unit,
) {
    val liquidGlass = !themesEnabled && liquidGlassEnabled && isLiquidGlassSupported()
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var downloadsOpen by rememberSaveable { mutableStateOf(false) }
    var showExtensions by rememberSaveable { mutableStateOf(false) }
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
    val playWhenReady by viewModel.playWhenReady.collectAsState()
    val playbackProgress by viewModel.progress.collectAsState()
    val neighbors by viewModel.neighbors.collectAsState()
    val queueSongs by viewModel.queueSongs.collectAsState()
    val upNextQueue by viewModel.upNextQueue.collectAsState()
    val queueCurrentIndex by viewModel.queueCurrentIndex.collectAsState()
    val shuffleEnabled by viewModel.shuffleEnabled.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val canSkipNext by viewModel.canSkipNext.collectAsState()
    val lyrics by viewModel.lyrics.collectAsState()
    val lyricsLoading by viewModel.lyricsLoading.collectAsState()
    val lyricsAttribution by viewModel.lyricsAttribution.collectAsState()
    val lyricsTranslation by viewModel.lyricsTranslation.collectAsState()
    val lyricsTranslationVisible by viewModel.lyricsTranslationVisible.collectAsState()
    val translationError by viewModel.translationError.collectAsState()
    val streamMatch by viewModel.streamMatch.collectAsState()
    val downloadMessage by viewModel.downloadMessage.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val audioFolders by viewModel.folders.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val spotifyState by viewModel.spotifyPlaylists.collectAsState()
    val appleMusicState by viewModel.appleMusicPlaylists.collectAsState()
    val notificationPermissionRequests by viewModel.notificationPermissionRequests.collectAsState()
    val youtubeLoginRequest by viewModel.youtubeLoginRequest.collectAsState()
    val youtubeLoginError by viewModel.youtubeLoginError.collectAsState()
    val youtubeLoginValidating by viewModel.youtubeLoginValidating.collectAsState()
    val isMixing by viewModel.isMixing.collectAsState()
    val mixVisualState by viewModel.mixVisualState.collectAsState()
    val audioQuality by viewModel.currentAudioQuality.collectAsState()
    val autoMixEnabled by viewModel.autoMix.collectAsState()
    val smartFadeEnabled by viewModel.smartFadeEnabled.collectAsState()
    val skipSilenceEnabled by viewModel.skipSilence.collectAsState()
    val crossfadeSecs by viewModel.crossfadeSeconds.collectAsState()
    val activePlayer by viewModel.activePlayer.collectAsState()
    val videoModeState by viewModel.videoModeState.collectAsState()
    val showVideoExperimentalDialog by viewModel.showVideoExperimentalDialog.collectAsState()
    val videoModeActive = videoModeState is VideoModeState.Loading ||
            videoModeState is VideoModeState.Active
    val animatedArtwork by viewModel.animatedArtwork.collectAsState()
    val incomingSongForMix = remember(queueSongs, queueCurrentIndex) {
        queueSongs.getOrNull(queueCurrentIndex + 1)
    }
    val incomingAnimatedArtwork by produceState<com.liora.android.extensions.model.AnimatedArtwork?>(
        initialValue = null,
        key1 = incomingSongForMix?.id,
    ) {
        val target = incomingSongForMix
        value = if (target == null) null else viewModel.resolveAnimatedArtworkFor(target)
    }
    val mixDiagContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(incomingSongForMix?.id, incomingAnimatedArtwork?.url, isMixing) {
        val nextUrl = incomingAnimatedArtwork?.url
        if (!nextUrl.isNullOrBlank()) {
            runCatching {
                val p = CanvasPlayerCache.obtain(mixDiagContext, nextUrl)
                p.playWhenReady = false
            }
        }
        if (isMixing) {
            val nextIsCanvas = incomingAnimatedArtwork?.providerId == "spotify-canvas"
            android.util.Log.d(
                "LioraMixDiag",
                "app mix nextId=${incomingSongForMix?.id} nextUrl=$nextUrl isCanvas=$nextIsCanvas"
            )
        }
    }
    val playbackContextTitle by viewModel.playbackContextTitle.collectAsState()
    val lyricsSourceId by viewModel.lyricsSourceId.collectAsState()
    val lyricsSourceProbes by viewModel.lyricsSourceProbes.collectAsState()
    val lyricsEnhancedTranslation by viewModel.lyricsEnhancedTranslation.collectAsState()
    val likedQueueSongIds by viewModel.likedQueueSongIds.collectAsState()
    val downloadSnackbar = remember { SnackbarHostState() }

    val context = LocalContext.current
    val prefs = remember(context) { LioraPrefs(context) }
    val onboardingSnapshot = remember { prefs.onboardingSnapshot() }
    var onboardingVisible by rememberSaveable { mutableStateOf(!onboardingSnapshot.onboardingCompleted) }
    var onboardingState by remember { mutableStateOf(OnboardingUiState.fromSnapshot(onboardingSnapshot)) }
    var onboardingConnectProvider by remember { mutableStateOf<OnboardingProvider?>(null) }
    var onboardingBrowserOpen by remember { mutableStateOf(false) }
    val onboardingBrowserPresence = remember { Animatable(0f) }
    val onboardingScope = rememberCoroutineScope()
    var spotifyConnectedInOnboarding by remember {
        mutableStateOf(prefs.spotifySessionCookie.isNotBlank())
    }
    var localScanAttemptedInOnboarding by rememberSaveable { mutableStateOf(false) }
    val launchIntro = LocalLaunchIntro.current ?: rememberLioraLaunchIntroState(plays = !onboardingVisible)

    // Anima la hoja del navegador del onboarding al abrir/cerrar.
    LaunchedEffect(onboardingBrowserOpen) {
        onboardingBrowserPresence.animateTo(
            targetValue = if (onboardingBrowserOpen) 1f else 0f,
            animationSpec = OnboardingBrowserSpring,
        )
    }

    // Refleja el inicio de sesión de YouTube Music dentro del onboarding.
    LaunchedEffect(onboardingVisible, youtubeSignedInForPlayer, onboardingState.step) {
        if (!onboardingVisible || !youtubeSignedInForPlayer) return@LaunchedEffect
        when (onboardingState.step) {
            OnboardingStep.YtMusic -> {
                if (onboardingState.ytMusicChoice != YtMusicChoice.Connected) {
                    onboardingState = onboardingState.withYtMusicResult(YtMusicChoice.Connected)
                }
            }
            OnboardingStep.Import -> {
                if ("ytmusic" !in onboardingState.completedImports ||
                    onboardingState.ytMusicChoice != YtMusicChoice.Connected
                ) {
                    onboardingState = onboardingState.withYtMusicConnectedFromImport()
                }
            }
            else -> {
                if (onboardingState.ytMusicChoice != YtMusicChoice.Connected) {
                    onboardingState = onboardingState.copy(ytMusicChoice = YtMusicChoice.Connected)
                }
            }
        }
    }

    // Escaneo automático de música local al tener permiso dentro del onboarding.
    LaunchedEffect(onboardingVisible, hasPermission, onboardingState.step) {
        if (!onboardingVisible || !hasPermission) return@LaunchedEffect

        if (!onboardingState.localPermissionGranted) {
            prefs.setLocalPermissionResult(granted = true, skipped = false)
            onboardingState = onboardingState.copy(
                localPermissionGranted = true,
                localPermissionPermanentlyDenied = false,
                localSkipped = false,
            )
        }

        if (onboardingState.step == OnboardingStep.LocalMusic && !localScanAttemptedInOnboarding) {
            localScanAttemptedInOnboarding = true
            val existing = viewModel.folders.value
            if (existing.isNotEmpty()) {
                onboardingState = onboardingState.withLocalScanFinished(
                    existing.toOnboardingFolderItems(viewModel.excludedFolders.value),
                )
            } else {
                onboardingState = onboardingState.withLocalPermissionGranted()
                viewModel.rescanSongs { _, _ ->
                    if (onboardingState.step == OnboardingStep.LocalMusic) {
                        val scanned = viewModel.folders.value
                            .toOnboardingFolderItems(viewModel.excludedFolders.value)
                        onboardingState = onboardingState.withLocalScanFinished(scanned)
                    }
                }
            }
        } else if (
            onboardingState.step == OnboardingStep.Folders &&
            !localScanAttemptedInOnboarding &&
            viewModel.folders.value.isEmpty()
        ) {
            localScanAttemptedInOnboarding = true
            viewModel.rescanSongs { _, _ ->
                if (onboardingState.step == OnboardingStep.Folders) {
                    val scanned = viewModel.folders.value
                        .toOnboardingFolderItems(viewModel.excludedFolders.value)
                    onboardingState = onboardingState.copy(detectedFolders = scanned)
                }
            }
        }
    }

    // Mantiene las carpetas y sus exclusiones sincronizadas con MusicViewModel.
    LaunchedEffect(onboardingVisible, onboardingState.step, audioFolders, excludedFolders) {
        if (!onboardingVisible) return@LaunchedEffect
        val mapped = audioFolders.toOnboardingFolderItems(excludedFolders)
        when (onboardingState.step) {
            OnboardingStep.LocalMusic -> {
                if (onboardingState.isScanningLocal && mapped.isNotEmpty()) {
                    onboardingState = onboardingState.withLocalScanFinished(mapped)
                }
            }
            OnboardingStep.Folders -> {
                onboardingState = onboardingState.copy(detectedFolders = mapped)
            }
            else -> Unit
        }
    }

    // Seguimiento del estado de importación de Spotify dentro del onboarding.
    LaunchedEffect(
        onboardingVisible,
        spotifyState.importing,
        spotifyState.importedPlaylistId,
        spotifyState.error,
    ) {
        if (!onboardingVisible) return@LaunchedEffect
        when {
            spotifyState.importedPlaylistId != null -> {
                onboardingState = onboardingState.withImportCompleted("spotify")
            }
            !spotifyState.importing &&
                    spotifyState.error != null &&
                    onboardingState.activeImportLabel == "spotify" -> {
                onboardingState = onboardingState.withImportCancelled()
            }
        }
    }

    // Seguimiento del estado de importación de Apple Music dentro del onboarding.
    LaunchedEffect(
        onboardingVisible,
        appleMusicState.importing,
        appleMusicState.importedPlaylistId,
        appleMusicState.error,
    ) {
        if (!onboardingVisible) return@LaunchedEffect
        when {
            appleMusicState.importedPlaylistId != null -> {
                onboardingState = onboardingState.withImportCompleted("apple_music")
            }
            !appleMusicState.importing &&
                    appleMusicState.error != null &&
                    onboardingState.activeImportLabel == "apple_music" -> {
                onboardingState = onboardingState.withImportCancelled()
            }
        }
    }

    var enterTransitionActive by remember { mutableStateOf(false) }
    var enterButtonRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }

    var crossfadeSeconds by rememberSaveable { mutableIntStateOf(prefs.crossfadeSeconds) }
    var pauseOnZeroVolume by rememberSaveable { mutableStateOf(prefs.pauseOnZeroVolume) }
    val permissionContext = context
    val playerUiPrefs = remember {
        context.getSharedPreferences("liora_player_ui", android.content.Context.MODE_PRIVATE)
    }
    var fullBleedArtwork by remember {
        mutableStateOf(playerUiPrefs.getBoolean("full_bleed_artwork", true))
    }
    var coverTransitionStyle by remember { mutableStateOf(prefs.coverTransitionStyle) }
    var playerScreenPreference by remember {
        mutableStateOf(playerUiPrefs.getString("player_screen", "MAIN") ?: "MAIN")
    }
    var sleepTimerRemainingMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(context, viewModel) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: android.content.Context, intent: Intent) {
                when (intent.action) {
                    PlaybackService.ACTION_NOTIFICATION_LIKE -> {
                        viewModel.likeCurrentYoutubeTrack()
                    }
                    PlaybackService.ACTION_SLEEP_TIMER_UPDATE -> {
                        sleepTimerRemainingMs = intent.getLongExtra(
                            PlaybackService.EXTRA_SLEEP_TIMER_REMAINING_MS,
                            0L,
                        ).coerceAtLeast(0L)
                    }
                    PlaybackService.ACTION_VIDEO_STREAM_UNAVAILABLE -> {
                        viewModel.onVideoStreamUnavailable(intent.getStringExtra("track_id"))
                    }
                }
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter().apply {
                addAction(PlaybackService.ACTION_NOTIFICATION_LIKE)
                addAction(PlaybackService.ACTION_SLEEP_TIMER_UPDATE)
                addAction(PlaybackService.ACTION_VIDEO_STREAM_UNAVAILABLE)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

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
    var notificationPromptedInOnboarding by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(onboardingVisible) {
        if (!onboardingVisible || notificationPromptedInOnboarding) return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPromptedInOnboarding = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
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
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        viewModel.dismissDownloadMessage()
    }

    var miniTopPx by remember { mutableStateOf(0f) }
    var playerViewportHeightPx by remember { mutableFloatStateOf(0f) }
    val playerSheetTravelPx = playerViewportHeightPx.takeIf { it > 1f } ?: 2000f

    var coverFlightReady by remember { mutableStateOf(false) }
    var returningToMini by remember { mutableStateOf(false) }
    LaunchedEffect(currentSong?.id) {
        coverFlightReady = false
        returningToMini = false
    }

    val collapseController = rememberBottomAreaCollapseController()
    val hasSong = currentSong != null
    SideEffect { collapseController.updateHasMiniPlayer(true) }

    val playerUnfold = remember { Animatable(0f) }
    val playerScope = rememberCoroutineScope()
    val playerDock = remember(playerUnfold) { PlayerDock { playerUnfold.value } }
    val playerFullyExpanded by remember(playerUnfold) {
        derivedStateOf { playerUnfold.value >= 0.9985f }
    }

    var miniDragging by remember { mutableStateOf(false) }

    LaunchedEffect(playerOpen) {
        if (!playerOpen) {
            miniDragging = false
            coverFlightReady = false
        } else {
            returningToMini = false
        }
    }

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
        onboardingVisible -> "Onboarding"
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
        BottomAreaWithPlayerHeight
    } else {
        SimpleBottomAreaWithPlayerHeight
    }

    val onSelect: (LioraTab) -> Unit = { tab ->
        searchOpen = false
        downloadsOpen = false
        showExtensions = false
        selectedIndex = tab.ordinal
    }

    BackHandler(
        enabled = youtubeLoginReq != null ||
                (onboardingVisible && onboardingConnectProvider != null) ||
                (!onboardingVisible && (searchOpen || showExtensions || downloadsOpen)),
    ) {
        when {
            youtubeLoginReq != null -> viewModel.cancelYoutubeLogin()
            onboardingVisible && onboardingBrowserOpen -> onboardingBrowserOpen = false
            onboardingVisible && onboardingConnectProvider != null -> {
                onboardingConnectProvider = null
            }
            showExtensions -> showExtensions = false
            downloadsOpen -> downloadsOpen = false
            else -> searchOpen = false
        }
    }

    LaunchedEffect(selectedTab, searchOpen, showExtensions, downloadsOpen) {
        collapseController.expand()
    }

    CompositionLocalProvider(LocalLaunchIntro provides launchIntro) {
        Box(
            modifier = Modifier
                .fillMaxSize()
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
        } else {
            OnboardingEnterRevealTransition(
                showOnboarding = onboardingVisible,
                isTransitioning = enterTransitionActive,
                startBoundsInWindow = enterButtonRect,
                homeBackdropColor = backgroundColor,
                onTransitionFinished = {
                    prefs.markOnboardingCompleted()
                    enterTransitionActive = false
                    onboardingVisible = false
                    onboardingState = onboardingState.withCompleted()
                },
                onboardingContent = {
                    LioraOnboardingFlow(
                        state = onboardingState,
                        onStartFromWelcome = {
                            prefs.setWelcomeSeen(true)
                            onboardingState = onboardingState.copy(
                                onboardingVersion = OnboardingUiState
                                    .fromSnapshot(prefs.onboardingSnapshot())
                                    .onboardingVersion,
                                step = OnboardingStep.Terms,
                            )
                        },
                        onAcceptTerms = {
                            prefs.markTermsAccepted()
                            onboardingState = onboardingState.copy(
                                termsAcceptedVersion = OnboardingUiState
                                    .fromSnapshot(prefs.onboardingSnapshot())
                                    .termsAcceptedVersion,
                                step = OnboardingStep.YtMusic,
                            )
                        },
                        onStartYtMusicSignIn = viewModel::startYoutubeSignIn,
                        onSkipYtMusic = {
                            onboardingState = onboardingState.withYtMusicResult(YtMusicChoice.Skipped)
                        },
                        onContinueFromYtMusic = {
                            val nextStep = when {
                                !onboardingState.localPermissionGranted && !onboardingState.localSkipped ->
                                    OnboardingStep.LocalMusic
                                onboardingState.localPermissionGranted && !onboardingState.localFoldersConfigured ->
                                    OnboardingStep.Folders
                                else -> OnboardingStep.Import
                            }
                            onboardingState = onboardingState.copy(step = nextStep)
                        },
                        onRequestLocalPermission = onRequestPermissions,
                        onOpenAppSettings = {
                            val intent = Intent(
                                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.fromParts("package", context.packageName, null),
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        },
                        onSkipLocal = {
                            prefs.setLocalPermissionResult(granted = false, skipped = true)
                            onboardingState = onboardingState.withLocalSkipped()
                        },
                        onToggleFolderExcluded = { path, excluded ->
                            viewModel.setFolderExcluded(path, excluded)
                            onboardingState = onboardingState.copy(
                                detectedFolders = onboardingState.detectedFolders.map { item ->
                                    if (item.path == path) item.copy(excluded = excluded) else item
                                },
                            )
                        },
                        onConfirmFolders = {
                            prefs.setLocalFoldersConfigured(true)
                            onboardingState = onboardingState.withFoldersConfirmed()
                        },
                        onImportSpotify = {
                            spotifyConnectedInOnboarding = prefs.spotifySessionCookie.isNotBlank()
                            if (spotifyConnectedInOnboarding) {
                                viewModel.loadSpotifyPlaylists(force = false)
                            }
                            onboardingBrowserOpen = false
                            onboardingConnectProvider = OnboardingProvider.Spotify
                        },
                        onImportAppleMusic = {
                            viewModel.clearAppleMusicConnectError()
                            if (appleMusicState.connected) {
                                viewModel.loadAppleMusicPlaylists(force = false)
                            }
                            onboardingBrowserOpen = false
                            onboardingConnectProvider = OnboardingProvider.AppleMusic
                        },
                        onFinishImport = {
                            prefs.setImportStepSeen(true)
                            if (onboardingState.includeDonePage) {
                                onboardingState = onboardingState.withImportFinished()
                            } else {
                                prefs.markOnboardingCompleted()
                                enterTransitionActive = false
                                onboardingVisible = false
                                onboardingState = onboardingState
                                    .withImportFinished()
                                    .withCompleted()
                            }
                        },
                        onComplete = {
                            prefs.markOnboardingCompleted()
                            enterTransitionActive = false
                            onboardingVisible = false
                            onboardingState = onboardingState.withCompleted()
                        },
                        onEnterAppFromRect = { rect ->
                            if (!enterTransitionActive) {
                                enterButtonRect = rect
                                enterTransitionActive = true
                            }
                        },
                        onBack = {
                            onboardingState.previousStep()?.let { prev ->
                                onboardingState = onboardingState.copy(step = prev)
                            }
                        },
                    )
                },
                homeContent = {
                    val overlayHostState = rememberLioraOverlayHostState()
                    CompositionLocalProvider(LocalLioraOverlayHost provides overlayHostState) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (showExtensions) {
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
                                    pixelStyle = themesEnabled,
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
                                    themesEnabled = themesEnabled,
                                    liquidGlassEnabled = liquidGlassEnabled,
                                    onAppStyleChange = onAppStyleChange,
                                    onThemeModeChange = onThemeModeChange,
                                    onThemesEnabledChange = onThemesEnabledChange,
                                    onLiquidGlassChange = onLiquidGlassChange,
                                    backgroundStyle = backgroundStyle,
                                    onBackgroundStyleChange = onBackgroundStyleChange,
                                    coverTransitionStyle = coverTransitionStyle,
                                    onCoverTransitionStyleChange = { style ->
                                        coverTransitionStyle = style
                                        prefs.coverTransitionStyle = style
                                    },
                                    lyricsAnimationLevel = lyricsAnimationLevel,
                                    onLyricsAnimationLevelChange = onLyricsAnimationLevelChange,
                                    backdrop = backdrop,
                                    hazeState = hazeState,
                                    bottomPadding = bottomPadding,
                                    collapseConnection = collapseController.nestedScrollConnection,
                                    autoMix = autoMixEnabled,
                                    onAutoMixChange = viewModel::setAutoMix,
                                    crossfadeSeconds = crossfadeSecs,
                                    onCrossfadeSecondsChange = viewModel::setCrossfadeSeconds,
                                    smartFadeEnabled = smartFadeEnabled,
                                    onSmartFadeEnabledChange = viewModel::setSmartFadeEnabled,
                                    skipSilence = skipSilenceEnabled,
                                    onSkipSilenceChange = viewModel::setSkipSilence,
                                    pauseOnZeroVolume = pauseOnZeroVolume,
                                    onPauseOnZeroVolumeChange = { pauseOnZeroVolume = it; prefs.pauseOnZeroVolume = it },
                                )
                            }
                        }

                        Box(modifier = Modifier.fillMaxSize()) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .zIndex(9f)
                                        .fillMaxWidth()
                                        .height(
                                            if (liquidGlass) {
                                                BottomAreaWithPlayerHeight
                                            } else {
                                                navigationBarInsets + SimpleBottomAreaWithPlayerHeight
                                            },
                                        ),
                                ) {
                                    val collapseState = animateFloatAsState(
                                        targetValue = if (liquidGlass) collapseController.target else 0f,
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
                                    val navRowCenter =
                                        LiquidNavBarPadding + LiquidNavBarHeight / 2 + navigationBarInsets
                                    val collapseDrop = (
                                            BottomAreaWithPlayerHeight - navRowCenter -
                                                    MiniPlayerCollapsedHeight / 2
                                            ).coerceAtLeast(0.dp)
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

                                    val navSlidePx = with(density) {
                                        if (liquidGlass) {
                                            (LiquidNavBarPadding + LiquidNavBarHeight + navigationBarInsets).toPx()
                                        } else {
                                            (LiquidNavBarHeight + navigationBarInsets).toPx()
                                        }
                                    }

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
                                        HazeGlassNavBar(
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

                                    AnimatedVisibility(
                                        visible = !hasSong || !playerOpen || miniDragging || !playerFullyExpanded,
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
                                            Modifier
                                                .fillMaxWidth()
                                                .zIndex(if (playerOpen && coverFlightReady) 9.5f else 11f)
                                        },
                                    ) {
                                        MiniPlayer(
                                            song = currentSong,
                                            previousSong = if (hasSong) neighbors.previous else null,
                                            nextSong = if (hasSong) neighbors.next else null,
                                            playWhenReady = hasSong && playWhenReady,
                                            streamMatch = if (hasSong) streamMatch?.track else null,
                                            onPlayStream = {
                                                currentSong?.let { viewModel.playStreamOf(it) }
                                            },
                                            progressFraction = if (hasSong) playbackProgress.fraction else 0f,
                                            collapseProgress = collapse,
                                            onTogglePlay = {
                                                if (hasSong) viewModel.togglePlayPause()
                                            },
                                            onPrevious = {
                                                if (hasSong) viewModel.skipToPrevious()
                                            },
                                            onPreviousSong = {
                                                if (hasSong) viewModel.skipToPreviousSong()
                                            },
                                            onNext = {
                                                if (hasSong && canSkipNext) viewModel.skipToNext()
                                            },
                                            onOpenFromTap = {
                                                if (hasSong && !playerOpen) {
                                                    returningToMini = false
                                                    coverFlightReady = false
                                                    playerOpen = true
                                                    playerScope.launch {
                                                        playerUnfold.animateTo(1f, PlayerPanelSpec)
                                                    }
                                                }
                                            },
                                            onOpenDragStart = {
                                                if (hasSong) {
                                                    returningToMini = false
                                                    coverFlightReady = false
                                                    if (!playerOpen) playerOpen = true
                                                    miniDragging = true
                                                }
                                            },
                                            onOpenDrag = { dy ->
                                                if (hasSong && miniDragging) {
                                                    val range = if (miniTopPx > 1f) miniTopPx else 2000f
                                                    playerScope.launch {
                                                        playerUnfold.snapTo(
                                                            (playerUnfold.value - dy / range).coerceIn(0f, 1f),
                                                        )
                                                    }
                                                }
                                            },
                                            onOpenDragEnd = { velocityY ->
                                                if (hasSong && miniDragging) {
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
                                                        playerScope.launch {
                                                            playerUnfold.animateTo(
                                                                targetValue = 0f,
                                                                animationSpec = PlayerPanelSpec,
                                                                initialVelocity = normalizedVelocity,
                                                            )
                                                            returningToMini = true
                                                            playerOpen = false
                                                            miniDragging = false
                                                        }
                                                    }
                                                }
                                            },
                                            liquidGlass = liquidGlass,
                                            backdrop = backdrop,
                                            hazeState = hazeState,
                                            modifier = Modifier
                                                .onGloballyPositioned { coords ->
                                                    if (coords.positionInRoot().y > 0f) {
                                                        miniTopPx = coords.positionInRoot().y
                                                    }
                                                },
                                            artworkModifier = Modifier
                                                .graphicsLayer {
                                                    alpha = if (hasSong && playerOpen && coverFlightReady) 0f else 1f
                                                }
                                                .onGloballyPositioned { coords ->
                                                    if (hasSong && coords.size.width > 0) {
                                                        playerDock.reportMiniArtwork(coords)
                                                    }
                                                },
                                            isMixing = hasSong && isMixing,
                                            player = activePlayer,
                                            videoMode = videoModeActive,
                                        )
                                    }
                                }

                                AnimatedVisibility(
                                    visible = playerOpen && currentSong != null,
                                    enter = EnterTransition.None,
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
                                            audioQuality = audioQuality,
                                            autoMixEnabled = autoMixEnabled,
                                            crossfadeSeconds = crossfadeSecs,
                                            onToggleAutoMix = { viewModel.setAutoMix(!autoMixEnabled) },
                                            onToggleCrossfade = viewModel::toggleCrossfade,
                                            isPlaying = isPlaying,
                                            player = activePlayer,
                                            playWhenReady = playWhenReady,
                                            videoMode = videoModeActive,
                                            animatedArtworkUrl = animatedArtwork?.url,
                                            animatedArtworkIsCanvas = animatedArtwork?.providerId == "spotify-canvas",
                                            incomingAnimatedArtworkUrl = incomingAnimatedArtwork?.url,
                                            incomingAnimatedArtworkIsCanvas = incomingAnimatedArtwork?.providerId == "spotify-canvas",
                                            backgroundStyle = backgroundStyle,
                                            coverTransitionStyle = coverTransitionStyle,
                                            progress = playbackProgress,
                                            queue = queueSongs,
                                            upNextQueue = upNextQueue,
                                            queueCurrentIndex = queueCurrentIndex,
                                            onPlayUpNext = viewModel::playUserQueueItem,
                                            onRemoveUpNext = viewModel::removeFromUserQueue,
                                            onMoveUpNext = viewModel::moveUserQueueItemBy,
                                            onClearUpNext = viewModel::clearUserQueue,
                                            onPlayContextQueueIndex = viewModel::playContextQueueAt,
                                            onMoveContextSong = viewModel::moveContextQueueItem,
                                            onRefreshAutoMixInsights = viewModel::refreshAutoMixInsights,
                                            likedSongIds = likedQueueSongIds,
                                            onToggleSongLike = viewModel::toggleSongLiked,
                                            playlists = playlists,
                                            currentPlaylistTrack = viewModel.currentPlaylistTrack(),
                                            onAddToPlaylists = viewModel::addCurrentSongToPlaylists,
                                            lyrics = lyrics,
                                            lyricsLoading = lyricsLoading,
                                            lyricsAttribution = lyricsAttribution,
                                            lyricsSourceId = lyricsSourceId,
                                            onLyricsSourceChange = viewModel::setLyricsSource,
                                            lyricsSourceProbes = lyricsSourceProbes,
                                            onRefreshLyricsSourceAvailability = viewModel::refreshLyricsSourceAvailability,
                                            lyricsTranslation = lyricsTranslation,
                                            lyricsTranslationVisible = lyricsTranslationVisible,
                                            lyricsEnhancedTranslation = lyricsEnhancedTranslation,
                                            onToggleLyricsTranslation = viewModel::setLyricsTranslationVisible,
                                            translationError = translationError,
                                            onDismissTranslationError = viewModel::dismissTranslationError,
                                            lyricsAnimationLevel = lyricsAnimationLevel,
                                            shuffleEnabled = shuffleEnabled,
                                            repeatMode = repeatMode,
    canSkipNext = canSkipNext,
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
                                            sleepTimerRemainingMs = sleepTimerRemainingMs,
                                            onStartSleepTimer = { minutes ->
                                                if (activePlayer == null) {
                                                    false
                                                } else {
                                                    context.sendBroadcast(
                                                        Intent(PlaybackService.ACTION_START_SLEEP_TIMER)
                                                            .setPackage(context.packageName)
                                                            .putExtra(
                                                                PlaybackService.EXTRA_SLEEP_TIMER_DURATION_MS,
                                                                minutes.coerceAtLeast(1) * 60_000L,
                                                            ),
                                                    )
                                                    true
                                                }
                                            },
                                            onCancelSleepTimer = {
                                                context.sendBroadcast(
                                                    Intent(PlaybackService.ACTION_CANCEL_SLEEP_TIMER)
                                                        .setPackage(context.packageName),
                                                )
                                            },
                                            providerTrack = currentProviderTrack,
                                            playbackContextTitle = playbackContextTitle,
                                            onDownloadSong = {
                                                currentProviderTrack?.let {
                                                    viewModel.downloadProviderTrack(it)
                                                }
                                            },
                                            onStartRadio = {
                                                currentProviderTrack?.let {
                                                    viewModel.startRadioForTrack(it)
                                                }
                                            },
                                            onSwitchToVideo = viewModel::toggleVideoVersion,
                                            onOpenAlbum = {
                                                currentProviderTrack?.let {
                                                    viewModel.openProviderAlbumForTrack(it)
                                                }
                                            },
                                            onOpenArtist = {
                                                currentProviderTrack?.let { track ->
                                                    viewModel.openProviderArtistForTrack(track)
                                                }
                                            },
                                            onAddToLikes = {
                                                currentSong?.let(viewModel::likeSong)
                                            },
                                            onAddToQueue = {
                                                val track = currentProviderTrack
                                                if (track != null) {
                                                    viewModel.addProviderTrackToQueue(track)
                                                } else {
                                                    currentSong?.let(viewModel::addSongToQueue)
                                                }
                                            },
                                            onPlayNext = {
                                                val track = currentProviderTrack
                                                if (track != null) {
                                                    viewModel.playProviderTrackNext(track)
                                                } else {
                                                    currentSong?.let(viewModel::playSongNext)
                                                }
                                            },
                                            sheetTravelPx = playerSheetTravelPx,
                                            dock = playerDock,
                                            initialPlayerScreen = playerScreenPreference,
                                            onPlayerScreenChange = { value ->
                                                playerScreenPreference = value
                                                playerUiPrefs.edit()
                                                    .putString("player_screen", value)
                                                    .apply()
                                            },
                                            onCoverFlightStateChange = { ready ->
                                                if (ready) coverFlightReady = true
                                            },
                                            liquidGlass = liquidGlass,
                                            themesEnabled = themesEnabled,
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

                        SnackbarHost(
                            hostState = downloadSnackbar,
                            modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = bottomPadding + 12.dp),
                        )
                        LioraOverlayHostLayer(state = overlayHostState)
                        }
                        }
                    },
            )

            if (showVideoExperimentalDialog) {
                VideoExperimentalDialog(
                    onDismiss = viewModel::dismissVideoExperimentalDialog,
                    backdrop = backdrop,
                )
            }

            // Menú web nativo del onboarding (OnboardingProviderSetupPage + OnboardingBrowserSheet)
            // y lista automática de playlists al iniciar sesión.
            val activeProvider = onboardingConnectProvider
            if (onboardingVisible && activeProvider != null) {
                val isSpotify = activeProvider == OnboardingProvider.Spotify
                val isConnected = if (isSpotify) spotifyConnectedInOnboarding else appleMusicState.connected
                val isConnecting = if (isSpotify) false else appleMusicState.connecting
                val isLoadingPlaylists = if (isSpotify) spotifyState.loading else appleMusicState.loading
                val isImporting = if (isSpotify) spotifyState.importing else appleMusicState.importing
                val importedCount = if (isSpotify) spotifyState.imported else appleMusicState.imported
                val totalCount = if (isSpotify) spotifyState.total else appleMusicState.total
                val errorMessage = if (isSpotify) spotifyState.error else (appleMusicState.connectError ?: appleMusicState.error)
                val importMessage = if (isSpotify) spotifyState.importMessage else appleMusicState.importMessage

                val items = remember(isSpotify, spotifyState.playlists, appleMusicState.playlists) {
                    if (isSpotify) {
                        spotifyState.playlists.map {
                            OnboardingRemotePlaylistItem(it.id, it.title, it.owner, it.trackCount)
                        }
                    } else {
                        appleMusicState.playlists.map {
                            OnboardingRemotePlaylistItem(it.id, it.title, it.owner, it.trackCount)
                        }
                    }
                }

                val loadingLabel = when {
                    isConnecting -> "Validando sesión..."
                    isImporting && totalCount > 0 -> "Importando $importedCount / $totalCount..."
                    isImporting -> "Importando playlist..."
                    isLoadingPlaylists -> "Obteniendo tus playlists..."
                    else -> null
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(OnboardingMatteColors.Background)
                        .statusBarsPadding(),
                ) {
                    val behindModifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = onboardingBrowserPresence.value
                            val s = 1f - (1f - OnboardingBrowserBehindScale) * p
                            scaleX = s
                            scaleY = s
                            alpha = 1f - 0.18f * p
                        }

                    if (!isConnected) {
                        OnboardingProviderSetupPage(
                            provider = activeProvider,
                            browserOpen = onboardingBrowserOpen,
                            errorMessage = errorMessage,
                            loadingLabel = loadingLabel,
                            onOpenBrowser = { onboardingBrowserOpen = true },
                            onBack = {
                                onboardingBrowserOpen = false
                                onboardingConnectProvider = null
                            },
                            modifier = behindModifier,
                        )
                    } else {
                        OnboardingProviderPlaylistsPage(
                            provider = activeProvider,
                            playlists = items,
                            loadingLabel = loadingLabel,
                            importMessage = importMessage,
                            errorMessage = errorMessage,
                            importing = isImporting,
                            onRefresh = {
                                if (isSpotify) {
                                    viewModel.loadSpotifyPlaylists(force = true)
                                } else {
                                    viewModel.loadAppleMusicPlaylists(force = true)
                                }
                            },
                            onImportPlaylist = { idOrLink ->
                                if (isSpotify) {
                                    onboardingState = onboardingState.withImportStarted("spotify")
                                    viewModel.clearSpotifyImportResult()
                                    viewModel.importSpotifyPlaylist(idOrLink)
                                } else {
                                    onboardingState = onboardingState.withImportStarted("apple_music")
                                    viewModel.clearAppleMusicImportResult()
                                    viewModel.importAppleMusicPlaylist(idOrLink)
                                }
                            },
                            onReconnect = { onboardingBrowserOpen = true },
                            onDone = {
                                onboardingBrowserOpen = false
                                onboardingConnectProvider = null
                            },
                            modifier = behindModifier,
                        )
                    }

                    if (onboardingBrowserOpen || onboardingBrowserPresence.value > 0.01f) {
                        OnboardingBrowserSheet(
                            provider = activeProvider,
                            title = if (isSpotify) "Spotify" else "Apple Music",
                            presence = onboardingBrowserPresence,
                            initialUrl = if (isSpotify) "open.spotify.com" else "music.apple.com",
                            onClose = { onboardingBrowserOpen = false },
                        ) { onUrlChange, contentModifier ->
                            if (isSpotify) {
                                SpotifyLoginWebContent(
                                    onConnected = { cookie ->
                                        viewModel.connectSpotify(cookie)
                                        spotifyConnectedInOnboarding = true
                                        onboardingScope.launch {
                                            onboardingBrowserOpen = false
                                        }
                                    },
                                    onUrlChange = onUrlChange,
                                    modifier = contentModifier,
                                )
                            } else {
                                AppleMusicLoginWebContent(
                                    onConnected = { developerToken, userToken ->
                                        viewModel.clearAppleMusicConnectError()
                                        viewModel.connectAppleMusic(developerToken, userToken)
                                        onboardingScope.launch {
                                            onboardingBrowserOpen = false
                                        }
                                    },
                                    onUrlChange = onUrlChange,
                                    modifier = contentModifier,
                                )
                            }
                        }
                    }
                }
            }
        }

        LioraLaunchIntroOverlay(
            state = launchIntro,
            essentialsReady = !onboardingVisible,
        )
        }
    }
}

private fun List<AudioFolder>.toOnboardingFolderItems(
    excluded: Set<String>,
): List<OnboardingFolderItem> = map { folder ->
    OnboardingFolderItem(
        path = folder.path,
        displayName = folder.name,
        trackCount = folder.songCount,
        excluded = folder.path in excluded,
    )
}

private data class OnboardingRemotePlaylistItem(
    val id: String,
    val title: String,
    val owner: String,
    val trackCount: Int,
)

@Composable
private fun OnboardingProviderPlaylistsPage(
    provider: OnboardingProvider,
    playlists: List<OnboardingRemotePlaylistItem>,
    loadingLabel: String?,
    importMessage: String?,
    errorMessage: String?,
    importing: Boolean,
    onRefresh: () -> Unit,
    onImportPlaylist: (String) -> Unit,
    onReconnect: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val serviceName = when (provider) {
        OnboardingProvider.Spotify -> "Spotify"
        OnboardingProvider.AppleMusic -> "Apple Music"
        OnboardingProvider.YouTubeMusic -> "YouTube Music"
        OnboardingProvider.Tidal -> "Tidal"
    }
    var customLink by rememberSaveable(provider) { mutableStateOf("") }

    OnboardingPage(
        badge = { OnboardingProviderSquircle(provider = provider, size = 40.dp) },
        title = "Tus listas de $serviceName",
        subtitle = "Toca una playlist para importarla o pega un enlace.",
        modifier = modifier.fillMaxSize(),
        footer = {
            OnboardingPillButton(
                text = "Listo",
                onClick = onDone,
            )
            OnboardingPillButton(
                text = "Actualizar / Reconectar",
                onClick = {
                    if (playlists.isEmpty()) onReconnect() else onRefresh()
                },
                primary = false,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (loadingLabel != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        color = Color.White,
                        trackColor = OnboardingMatteColors.SurfaceElevated,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = loadingLabel,
                        color = OnboardingMatteColors.TextSecondary,
                        fontFamily = Inter,
                        fontSize = 14.sp,
                    )
                }
            }

            if (!importMessage.isNullOrBlank()) {
                Text(
                    text = importMessage,
                    color = OnboardingMatteColors.TextPrimary,
                    fontFamily = Inter,
                    fontSize = 13.sp,
                )
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = Color(0xFFFF8A80),
                    fontFamily = Inter,
                    fontSize = 13.sp,
                )
            }

            if (playlists.isNotEmpty()) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp),
                ) {
                    items(playlists, key = { it.id }) { item ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(OnboardingMatteColors.SurfaceElevated)
                                .clickable(enabled = !importing) { onImportPlaylist(item.id) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = OnboardingMatteColors.TextPrimary,
                                    fontFamily = Inter,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = buildString {
                                        if (item.owner.isNotBlank()) {
                                            append(item.owner)
                                            append(" · ")
                                        }
                                        append("${item.trackCount} canciones")
                                    },
                                    color = OnboardingMatteColors.TextTertiary,
                                    fontFamily = Inter,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "Importar",
                                color = Color.White,
                                fontFamily = Inter,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            } else if (loadingLabel == null) {
                Text(
                    text = "Aún no se encontraron playlists en tu cuenta.",
                    color = OnboardingMatteColors.TextTertiary,
                    fontFamily = Inter,
                    fontSize = 13.sp,
                )
            }

            OutlinedTextField(
                value = customLink,
                onValueChange = { customLink = it },
                placeholder = {
                    Text(
                        text = if (provider == OnboardingProvider.Spotify) {
                            "https://open.spotify.com/playlist/..."
                        } else {
                            "https://music.apple.com/..."
                        },
                        color = OnboardingMatteColors.TextTertiary,
                        fontSize = 13.sp,
                    )
                },
                singleLine = true,
                enabled = !importing,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = OnboardingMatteColors.TextPrimary,
                    unfocusedTextColor = OnboardingMatteColors.TextPrimary,
                    focusedBorderColor = Color.White.copy(alpha = 0.6f),
                    unfocusedBorderColor = OnboardingMatteColors.SurfaceElevated,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            if (customLink.isNotBlank()) {
                OnboardingPillButton(
                    text = "Importar enlace",
                    onClick = { onImportPlaylist(customLink.trim()) },
                    primary = false,
                )
            }
        }
    }
}