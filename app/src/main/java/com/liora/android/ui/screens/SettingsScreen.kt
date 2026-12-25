package com.liora.android.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.data.model.AudioFolder
import com.liora.android.data.prefs.AppStyle
import com.liora.android.data.prefs.AppThemeMode
import com.liora.android.data.prefs.CoverProvider
import com.liora.android.data.prefs.CoverTransitionStyle
import com.liora.android.data.prefs.CoverVisualStyle
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.extensions.ExtensionsService
import com.liora.android.extensions.session.GoogleAccountSession
import com.liora.android.extensions.session.YoutubeSession
import com.liora.android.ui.components.GlassSwitch
import com.liora.android.ui.components.GlassTopBar
import com.liora.android.ui.components.LioraGlassSlider
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.components.LioraSnackbarHost
import com.liora.android.ui.components.SpotifyLoginDialog
import com.liora.android.ui.components.SpotifyLogo
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.clearSpotifyWebSession
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.theme.isDark
import com.liora.android.ui.haptics.Haptics
import com.liora.android.ui.icons.IconStyle
import com.liora.android.ui.icons.LauncherIconManager
import com.liora.android.ui.icons.LioraSettingsTabIcons
import com.liora.android.ui.viewmodel.MusicViewModel
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val REPOSITORY_URL = "https://github.com/Slourzz/Liora"

// Redondeado clásico (Glass / Haze)
private val SectionShape = RoundedCornerShape(12.dp)

// Activa el diseño Pixel / Material 3 Expressive solo cuando `themesEnabled == true`
private val LocalPixelSettingsStyle = compositionLocalOf { false }

private fun pixelCardShape(isFirst: Boolean, isLast: Boolean): Shape = when {
    isFirst && isLast -> RoundedCornerShape(24.dp)
    isFirst -> RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
    isLast -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 24.dp, bottomEnd = 24.dp)
    else -> RoundedCornerShape(6.dp)
}

@Composable
fun SettingsScreen(
    viewModel: MusicViewModel,
    extensions: ExtensionsService,
    onOpenExtensions: () -> Unit,
    liquidGlass: Boolean,
    appStyle: AppStyle,
    themesEnabled: Boolean,
    liquidGlassEnabled: Boolean,
    themeMode: AppThemeMode,
    onAppStyleChange: (AppStyle) -> Unit,
    onThemesEnabledChange: (Boolean) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    backgroundStyle: PlayerBackground,
    onBackgroundStyleChange: (PlayerBackground) -> Unit,
    /** Animacion de la portada. */
    coverTransitionStyle: CoverTransitionStyle = CoverTransitionStyle.Simple,
    onCoverTransitionStyleChange: (CoverTransitionStyle) -> Unit = {},
    /** Nivel de animación de las letras: Simple, Normal o Exagerada. */
    lyricsAnimationLevel: LyricAnimationLevel,
    onLyricsAnimationLevelChange: (LyricAnimationLevel) -> Unit,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    bottomPadding: Dp,
    collapseConnection: NestedScrollConnection,
    /** AutoMix: mezcla el final de A con la entrada de B sin pausa. */
    autoMix: Boolean,
    onAutoMixChange: (Boolean) -> Unit,
    crossfadeSeconds: Int,
    onCrossfadeSecondsChange: (Int) -> Unit,
    /** SmartFade: el analizador decide el timing y la longitud de la transición. */
    smartFadeEnabled: Boolean,
    onSmartFadeEnabledChange: (Boolean) -> Unit,
    /** Omitir silencios: recorta partes de la canción con pausas de más de un segundo. */
    skipSilence: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
    /** Pausa la reproducción cuando el volumen multimedia del teléfono llega a 0. */
    pauseOnZeroVolume: Boolean,
    onPauseOnZeroVolumeChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCoverTransitionScreen by remember { mutableStateOf(false) }
    var showAcknowledgementsScreen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val prefs = remember(context) { LioraPrefs(context) }

    val columnScrollState = rememberScrollState()
    val controlSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val controlBackdrop = rememberPrismalGlassLayer(
        captureScale = 0.10f,
        onDraw = remember(controlSurfaceColor) {
            { drawRect(controlSurfaceColor) }
        },
    )
    var selectedStyle by remember { mutableStateOf(LauncherIconManager.currentStyle(context)) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var showCacheDialog by remember { mutableStateOf(false) }
    var showStoredLyricsDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    var showBackgroundDialog by remember { mutableStateOf(false) }
    var showCoverProviderPicker by remember { mutableStateOf(false) }
    var coverProvider by remember { mutableStateOf(prefs.coverProvider) }
    var spotifyCanvasEnabled by remember { mutableStateOf(prefs.spotifyCanvasEnabled) }
    var spotifyConnected by remember { mutableStateOf(prefs.spotifySessionCookie.isNotBlank()) }
    var showSpotifyLogin by remember { mutableStateOf(false) }
    var showAccountsMenu by remember { mutableStateOf(false) }
    var showCustomArtworkDialog by remember { mutableStateOf(false) }

    val folders by viewModel.folders.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val cacheMaxMb by viewModel.cacheMaxMb.collectAsState()
    val cacheBytes by viewModel.cacheBytes.collectAsState()
    val storedLyricsCount by viewModel.storedLyricsCount.collectAsState()
    val filterSystemSounds by viewModel.filterSystemSounds.collectAsState()
    val spatialAudio by viewModel.spatialAudio.collectAsState()
    val smartFade by viewModel.smartFadeEnabled.collectAsState()
    val skipSilenceState by viewModel.skipSilence.collectAsState()
    val pauseOnZeroVolumeState by viewModel.pauseOnZeroVolume.collectAsState()
    val customAnimatedArtworkUrl by viewModel.customAnimatedArtworkUrl.collectAsState()
    val youtubeAccounts by extensions.accounts.accounts.collectAsState()
    val activeYoutubeSession by extensions.accounts.session.collectAsState()
    val youtubeAccountBusy by viewModel.youtubeAccountActionBusy.collectAsState()
    val youtubeAccountMessage by viewModel.youtubeAccountMessage.collectAsState()

    LaunchedEffect(youtubeAccountMessage) {
        val message = youtubeAccountMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.dismissYoutubeAccountMessage()
    }

    val youtubeAccountSummary = listOfNotNull(
        activeYoutubeSession?.name?.takeIf(String::isNotBlank),
        activeYoutubeSession?.email?.takeIf(String::isNotBlank),
    ).distinct().joinToString(" · ").ifBlank {
        if (youtubeAccounts.isEmpty()) "Sin conectar" else "${youtubeAccounts.size} cuentas guardadas"
    }

    val versionName = remember {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    BackHandler(
        enabled = showFolderPicker || showCacheDialog || showThemeDialog ||
                showBackgroundDialog || showCoverProviderPicker || showAccountsMenu || showCustomArtworkDialog,
    ) {
        when {
            showAccountsMenu -> showAccountsMenu = false
            showCoverProviderPicker -> showCoverProviderPicker = false
            showThemeDialog -> showThemeDialog = false
            showBackgroundDialog -> showBackgroundDialog = false
            showCacheDialog -> showCacheDialog = false
            showCustomArtworkDialog -> showCustomArtworkDialog = false
            else -> showFolderPicker = false
        }
    }

    if (showCoverTransitionScreen) {
        CoverTransitionScreen(
            viewModel = viewModel,
            selectedStyle = coverTransitionStyle,
            onSelectStyle = onCoverTransitionStyleChange,
            themesEnabled = themesEnabled,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            bottomPadding = bottomPadding,
            onBack = { showCoverTransitionScreen = false },
        )
        return
    }

    if (showAcknowledgementsScreen) {
        AcknowledgementsScreen(
            themesEnabled = themesEnabled,
            liquidGlass = liquidGlass,
            backdrop = backdrop,
            hazeState = hazeState,
            onBack = { showAcknowledgementsScreen = false },
            bottomPadding = bottomPadding,
        )
        return
    }

    CompositionLocalProvider(LocalPixelSettingsStyle provides themesEnabled) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (themesEnabled) {
                        Modifier
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .hazeSource(hazeState)
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (!themesEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .prismalGlassLayer(controlBackdrop),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (themesEnabled) {
                            Modifier
                        } else {
                            Modifier.glassSource(
                                liquidGlass = liquidGlass,
                                backdrop = backdrop,
                                hazeState = hazeState,
                                scrollableState = columnScrollState,
                            )
                        },
                    )
                    .nestedScroll(collapseConnection)
                    .verticalScroll(columnScrollState)
                    .padding(
                        top = if (themesEnabled) 76.dp else 92.dp,
                        bottom = bottomPadding + 12.dp,
                    ),
            ) {
                if (!showFolderPicker && !showCoverProviderPicker && !showAccountsMenu) {
                    if (themesEnabled) {
                        PixelSettingsHeader(appStyle = appStyle)
                    } else {
                        Text(
                            text = "Ajustes",
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 29.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 18.dp),
                        )
                    }
                }

                if (showFolderPicker) {
                    FolderPicker(
                        folders = folders,
                        excludedFolders = excludedFolders,
                        onToggle = { folder, excluded ->
                            viewModel.setFolderExcluded(folder, excluded)
                        },
                        liquidGlass = liquidGlass,
                        backdrop = controlBackdrop,
                    )
                } else if (showCoverProviderPicker) {
                    CoverProviderPicker(
                        current = coverProvider,
                        onSelect = { provider ->
                            if (provider != coverProvider) {
                                prefs.coverProvider = provider
                                coverProvider = provider
                            }
                        },
                        liquidGlass = liquidGlass,
                        backdrop = controlBackdrop,
                    )
                } else if (showAccountsMenu) {
                    AccountsSettings(
                        spotifyConnected = spotifyConnected,
                        onSpotifyConnect = { showSpotifyLogin = true },
                        onSpotifyDisconnect = {
                            prefs.spotifySessionCookie = ""
                            prefs.spotifyCanvasEnabled = false
                            spotifyCanvasEnabled = false
                            spotifyConnected = false
                            clearSpotifyWebSession()
                            viewModel.refreshAnimatedArtwork()
                        },
                        youtubeAccounts = youtubeAccounts,
                        activeYoutubeSession = activeYoutubeSession,
                        youtubeBusy = youtubeAccountBusy,
                        onAddYoutubeAccount = viewModel::startYoutubeSignIn,
                        onSelectYoutubeProfile = viewModel::selectYoutubeProfile,
                        onRefreshYoutubeProfiles = viewModel::refreshYoutubeProfiles,
                        onManageYoutubeChannels = viewModel::startYoutubeChannelSwitcher,
                        onRemoveYoutubeAccount = viewModel::removeYoutubeAccount,
                    )
                } else {
                    AccountsEntry(
                        spotifyConnected = spotifyConnected,
                        youtubeSummary = youtubeAccountSummary,
                        onOpen = { showAccountsMenu = true },
                    )

                    PersonalizationSection(
                        iconStyle = selectedStyle,
                        onSelectStyle = { style ->
                            if (style == selectedStyle) return@PersonalizationSection
                            val result = runCatching {
                                LauncherIconManager.setStyle(context, style)
                            }
                            if (result.isSuccess) {
                                selectedStyle = style
                                scope.launch {
                                    snackbarHostState.showSnackbar("Logo: ${style.label}")
                                }
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("No se pudo cambiar el logo")
                                }
                            }
                        },
                    )

                    DesignSection(
                        appStyle = appStyle,
                        themeMode = themeMode,
                        themesEnabled = themesEnabled,
                        liquidGlassEnabled = liquidGlassEnabled,
                        liquidGlass = liquidGlass,
                        backdrop = controlBackdrop,
                        onAppStyleChange = { style ->
                            onAppStyleChange(style)
                            scope.launch {
                                snackbarHostState.showSnackbar("Estilo: ${styleTitle(style)}")
                            }
                        },
                        onThemesEnabledChange = { enabled ->
                            onThemesEnabledChange(enabled)
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (enabled) "Temas activados" else "Tema simple activado",
                                )
                            }
                        },
                        onLiquidGlassChange = { enabled ->
                            onLiquidGlassChange(enabled)
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    if (enabled) "Liquid Glass activado" else "Haze activado",
                                )
                            }
                        },
                        onOpenThemePicker = { showThemeDialog = true },
                        onOpenBackgroundPicker = { showBackgroundDialog = true },
                        backgroundStyle = backgroundStyle,
                        coverTransitionStyle = coverTransitionStyle,
                        onOpenCoverTransitionPicker = { showCoverTransitionScreen = true },
                        lyricsAnimationLevel = lyricsAnimationLevel,
                        onLyricsAnimationLevelChange = onLyricsAnimationLevelChange,
                    )

                    PlaybackSettingsSection(
                        liquidGlass = liquidGlass,
                        backdrop = controlBackdrop,
                        spatialAudio = spatialAudio,
                        onSpatialAudioChange = viewModel::setSpatialAudio,
                        autoMix = autoMix,
                        onAutoMixChange = viewModel::setAutoMix,
                        crossfadeSeconds = crossfadeSeconds,
                        onCrossfadeSecondsChange = onCrossfadeSecondsChange,
                        smartFadeEnabled = smartFade,
                        onSmartFadeEnabledChange = viewModel::setSmartFadeEnabled,
                        skipSilence = skipSilenceState,
                        onSkipSilenceChange = viewModel::setSkipSilence,
                        pauseOnZeroVolume = pauseOnZeroVolumeState,
                        onPauseOnZeroVolumeChange = viewModel::setPauseOnZeroVolume,
                    )

                    ArtworkProviderSection(
                        provider = coverProvider,
                        onOpenProviderPicker = { showCoverProviderPicker = true },
                        spotifyConnected = spotifyConnected,
                        canvasEnabled = spotifyCanvasEnabled,
                        customUrl = customAnimatedArtworkUrl,
                        onOpenCustomAnimatedArtwork = { showCustomArtworkDialog = true },
                        liquidGlass = liquidGlass,
                        backdrop = controlBackdrop,
                        onCanvasEnabledChange = { enabled ->
                            if (spotifyConnected) {
                                spotifyCanvasEnabled = enabled
                                prefs.spotifyCanvasEnabled = enabled
                                viewModel.refreshAnimatedArtwork()
                            }
                        },
                    )

                    ExtensionsEntry(
                        installedCount = extensions.installedEntries().size,
                        repositoryCount = extensions.repositories().size,
                        onOpen = onOpenExtensions,
                    )

                    StorageSection(
                        activeFolders = folders.count { it.path !in excludedFolders },
                        totalFolders = folders.size,
                        filterSystemSounds = filterSystemSounds,
                        cacheUsageLabel = Formatter.formatShortFileSize(context, cacheBytes),
                        cacheMaxMb = cacheMaxMb,
                        storedLyricsCount = storedLyricsCount,
                        isScanning = isScanning,
                        liquidGlass = liquidGlass,
                        backdrop = controlBackdrop,
                        onOpenFolderPicker = { showFolderPicker = true },
                        onFilterSystemSoundsChange = viewModel::setFilterSystemSounds,
                        onRescan = {
                            viewModel.rescanSongs { folderCount, songCount ->
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (folderCount < 0) {
                                            "No se pudieron leer las carpetas"
                                        } else {
                                            "$folderCount carpetas · $songCount canciones"
                                        },
                                    )
                                }
                            }
                        },
                        onOpenCachePicker = { showCacheDialog = true },
                        onOpenStoredLyrics = { showStoredLyricsDialog = true },
                    )

                    AboutSection(
                        versionName = versionName,
                        onOpenRepository = { openUrl(context, REPOSITORY_URL) },
                        onOpenAcknowledgements = { showAcknowledgementsScreen = true },
                    )
                }
            }

            if (!themesEnabled) {
                TopFadeBlur(
                    hazeState = hazeState,
                    pageColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }

            if (showFolderPicker || showCoverProviderPicker || showAccountsMenu) {
                val subPageTitle = when {
                    showAccountsMenu -> "Cuentas"
                    showFolderPicker -> "Carpetas de audio"
                    else -> "Portadas"
                }
                val onNavigateBack = {
                    when {
                        showAccountsMenu -> showAccountsMenu = false
                        showFolderPicker -> showFolderPicker = false
                        else -> showCoverProviderPicker = false
                    }
                }

                if (themesEnabled) {
                    PixelSubPageTopBar(
                        title = subPageTitle,
                        onBack = onNavigateBack,
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                } else {
                    GlassTopBar(
                        title = subPageTitle,
                        liquidGlass = liquidGlass,
                        backdrop = backdrop,
                        hazeState = hazeState,
                        showTopFadeBlur = false,
                        navigationIcon = {
                            IconButton(onClick = onNavigateBack) {
                                Icon(
                                    imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Volver",
                                )
                            }
                        },
                        modifier = Modifier.align(Alignment.TopCenter),
                    )
                }
            }

            LioraSnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomPadding),
            )

            if (showCacheDialog) {
                CacheSizeDialog(
                    currentMb = cacheMaxMb,
                    usageLabel = Formatter.formatShortFileSize(context, cacheBytes),
                    onSelect = { mb ->
                        viewModel.setCacheMaxMb(mb)
                        showCacheDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Caché: ${LioraPrefs.cacheSizeLabel(mb)}")
                        }
                    },
                    onDismiss = { showCacheDialog = false },
                )
            }

            if (showSpotifyLogin) {
                SpotifyLoginDialog(
                    onConnected = { cookie ->
                        prefs.spotifySessionCookie = cookie
                        spotifyConnected = true
                        showSpotifyLogin = false
                        viewModel.refreshAnimatedArtwork()
                    },
                    onDismiss = { showSpotifyLogin = false },
                )
            }

            if (showCustomArtworkDialog) {
                CustomAnimatedArtworkDialog(
                    currentUrl = customAnimatedArtworkUrl,
                    onSave = { url ->
                        viewModel.setCustomAnimatedArtworkUrl(url)
                        showCustomArtworkDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Portada animada actualizada")
                        }
                    },
                    onDismiss = { showCustomArtworkDialog = false },
                )
            }

            if (showStoredLyricsDialog) {
                AlertDialog(
                    onDismissRequest = { showStoredLyricsDialog = false },
                    shape = RoundedCornerShape(28.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    title = { Text("Borrar las letras guardadas") },
                    text = {
                        Text(
                            "Se borrarán las letras de $storedLyricsCount canciones. " +
                                    "La próxima vez que suenen, se buscarán otra vez.",
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.clearStoredLyrics()
                                showStoredLyricsDialog = false
                                scope.launch {
                                    snackbarHostState.showSnackbar("Letras guardadas borradas")
                                }
                            },
                        ) {
                            Text("Borrar")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showStoredLyricsDialog = false }) {
                            Text("Cancelar")
                        }
                    },
                )
            }

            if (showThemeDialog) {
                ThemeModeDialog(
                    current = themeMode,
                    onSelect = { mode ->
                        onThemeModeChange(mode)
                        showThemeDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Tema: ${themeModeLabel(mode)}")
                        }
                    },
                    onDismiss = { showThemeDialog = false },
                )
            }

            if (showBackgroundDialog) {
                BackgroundStyleDialog(
                    current = backgroundStyle,
                    onSelect = { style ->
                        onBackgroundStyleChange(style)
                        showBackgroundDialog = false
                        scope.launch {
                            snackbarHostState.showSnackbar("Fondo: ${backgroundStyleLabel(style)}")
                        }
                    },
                    onDismiss = { showBackgroundDialog = false },
                )
            }
        }
    }
}

// ------------------------------------------------------------------ Cabeceras Material You / Pixel

@Composable
private fun PixelSettingsHeader(appStyle: AppStyle) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Ajustes",
                color = scheme.onBackground,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Personaliza Liora a tu manera",
                color = scheme.onSurfaceVariant,
                fontSize = 14.sp,
            )
        }
        Text(
            text = styleTitle(appStyle),
            color = scheme.onSecondaryContainer,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(CircleShape)
                .background(scheme.secondaryContainer)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun PixelSubPageTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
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
                imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = scheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            color = scheme.onSurface,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun PixelValuePill(text: String) {
    val scheme = MaterialTheme.colorScheme
    Text(
        text = text,
        color = scheme.onSecondaryContainer,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(scheme.secondaryContainer)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun SettingsGroupDivider() {
    if (!LocalPixelSettingsStyle.current) {
        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
    }
}

@Composable
private fun PixelSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        thumbContent = {
            Icon(
                imageVector = if (checked) LioraIcons.Default.Check else LioraIcons.Default.Close,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        },
    )
}

/**
 * Fila base de Ajustes:
 * - En modo Material You (`themesEnabled == true`): tarjeta individual con esquinas
 *   asimétricas (`isFirst` / `isLast`) sobre `surfaceContainerHigh`.
 * - En modo simple / Glass: fila plana dentro del contenedor compartido.
 */
@Composable
private fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    isFirst: Boolean = true,
    isLast: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val isPixel = LocalPixelSettingsStyle.current
    val shape = if (isPixel) pixelCardShape(isFirst, isLast) else SectionShape
    val contentAlpha = if (enabled) 1f else 0.45f

    val containerModifier = if (isPixel) {
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
    } else {
        Modifier
            .fillMaxWidth()
            .clip(shape)
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .then(containerModifier)
            .then(clickableModifier)
            .defaultMinSize(minHeight = if (isPixel) 68.dp else 64.dp)
            .padding(horizontal = 16.dp, vertical = if (isPixel) 14.dp else 12.dp),
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier.width(if (isPixel) 40.dp else 44.dp),
                contentAlignment = Alignment.Center,
            ) {
                leading()
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isPixel) FontWeight.Medium else FontWeight.Normal,
                ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            if (subtitle != null) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = contentAlpha,
                    ),
                ) {
                    ProvideTextStyle(
                        if (isPixel) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    ) {
                        subtitle()
                    }
                }
            }
        }

        if (trailing != null) {
            Box(contentAlignment = Alignment.Center) {
                trailing()
            }
        }
    }
}

/**
 * Reproducción: sección de ajustes de reproducción.
 */
@Composable
private fun PlaybackSettingsSection(
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    spatialAudio: Boolean,
    onSpatialAudioChange: (Boolean) -> Unit,
    autoMix: Boolean,
    onAutoMixChange: (Boolean) -> Unit,
    crossfadeSeconds: Int,
    onCrossfadeSecondsChange: (Int) -> Unit,
    smartFadeEnabled: Boolean,
    onSmartFadeEnabledChange: (Boolean) -> Unit,
    skipSilence: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
    pauseOnZeroVolume: Boolean,
    onPauseOnZeroVolumeChange: (Boolean) -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current

    SettingsSection(title = "Reproducción") {
        SettingsRow(
            title = "Audio Espacial",
            subtitle = {
                Text("Ensancha el estéreo y añade profundidad; se nota más con auriculares")
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.SpatialAudio.filled,
                    highlighted = spatialAudio,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(checked = spatialAudio, onCheckedChange = onSpatialAudioChange)
                    liquidGlass -> GlassSwitch(
                        checked = spatialAudio,
                        onCheckedChange = onSpatialAudioChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(checked = spatialAudio, onCheckedChange = onSpatialAudioChange)
                }
            },
            isFirst = true,
            isLast = false,
            onClick = { onSpatialAudioChange(!spatialAudio) },
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "AutoMix [BETA]",
            subtitle = {
                Text("Mezcla las canciones para obtener una transición fluida entre ellas. Desactivalo si el audio se entrecorta")
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.AutoMix.filled,
                    highlighted = autoMix,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(checked = autoMix, onCheckedChange = onAutoMixChange)
                    liquidGlass -> GlassSwitch(
                        checked = autoMix,
                        onCheckedChange = onAutoMixChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(checked = autoMix, onCheckedChange = onAutoMixChange)
                }
            },
            isFirst = false,
            isLast = false,
            onClick = { onAutoMixChange(!autoMix) },
        )

        SettingsGroupDivider()

        val crossfadeCardModifier = if (isPixel) {
            Modifier
                .fillMaxWidth()
                .clip(pixelCardShape(isFirst = false, isLast = false))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        }

        Column(modifier = crossfadeCardModifier) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    if (isPixel) {
                        SettingsSolarIcon(
                            LioraSettingsTabIcons.Crossfade.filled,
                            highlighted = crossfadeSeconds > 0,
                        )
                        Spacer(Modifier.width(14.dp))
                    }
                    Text(
                        text = "Fundido cruzado (Crossfade)",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isPixel) FontWeight.Medium else FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(8.dp))
                val label = if (crossfadeSeconds == 0) "Desactivado" else "$crossfadeSeconds s"
                if (isPixel) {
                    PixelValuePill(label)
                } else {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Duración del fundido cruzado entre pistas (0 a 12s). Es un efecto independiente y puede convivir con AutoMix.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            val context = LocalContext.current
            Slider(
                value = crossfadeSeconds.toFloat(),
                onValueChange = { newValue ->
                    val newInt = newValue.toInt()
                    if (newInt != crossfadeSeconds) {
                        Haptics.click(context)
                        onCrossfadeSecondsChange(newInt)
                    }
                },
                valueRange = 0f..12f,
                steps = 11,
            )
        }

        SettingsGroupDivider()

        SettingsRow(
            title = "SmartFade",
            subtitle = {
                Text("El analizador decide el timing y la longitud de la transición a partir del tempo, energía y estructura de cada pista")
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.SmartFade.filled,
                    highlighted = smartFadeEnabled,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(checked = smartFadeEnabled, onCheckedChange = onSmartFadeEnabledChange)
                    liquidGlass -> GlassSwitch(
                        checked = smartFadeEnabled,
                        onCheckedChange = onSmartFadeEnabledChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(checked = smartFadeEnabled, onCheckedChange = onSmartFadeEnabledChange)
                }
            },
            isFirst = false,
            isLast = false,
            onClick = { onSmartFadeEnabledChange(!smartFadeEnabled) },
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Omitir silencios",
            subtitle = {
                Text("Recorta partes de la canción con pausas de más de un segundo")
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.SkipSilence.filled,
                    highlighted = skipSilence,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(checked = skipSilence, onCheckedChange = onSkipSilenceChange)
                    liquidGlass -> GlassSwitch(
                        checked = skipSilence,
                        onCheckedChange = onSkipSilenceChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(checked = skipSilence, onCheckedChange = onSkipSilenceChange)
                }
            },
            isFirst = false,
            isLast = false,
            onClick = { onSkipSilenceChange(!skipSilence) },
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Pausar al silenciar",
            subtitle = {
                Text("Pausa la música cuando el volumen multimedia del teléfono llega a 0")
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.VolumeZeroPause.filled,
                    highlighted = pauseOnZeroVolume,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(checked = pauseOnZeroVolume, onCheckedChange = onPauseOnZeroVolumeChange)
                    liquidGlass -> GlassSwitch(
                        checked = pauseOnZeroVolume,
                        onCheckedChange = onPauseOnZeroVolumeChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(checked = pauseOnZeroVolume, onCheckedChange = onPauseOnZeroVolumeChange)
                }
            },
            isFirst = false,
            isLast = true,
            onClick = { onPauseOnZeroVolumeChange(!pauseOnZeroVolume) },
        )
    }
}

@Composable
private fun PersonalizationSection(
    iconStyle: IconStyle,
    onSelectStyle: (IconStyle) -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    SettingsSection(title = "Logo") {
        Box(
            modifier = if (isPixel) {
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            } else {
                Modifier.fillMaxWidth()
            },
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(
                    items = IconStyle.entries.filter { it != IconStyle.Predeterminado },
                    key = { it.name },
                ) { style ->
                    LogoOptionItem(
                        style = style,
                        selected = style == iconStyle || (style == IconStyle.Monochromatic && iconStyle == IconStyle.Predeterminado),
                        iconStyle = iconStyle,
                        onClick = { onSelectStyle(style) },
                        onSelectStyle = onSelectStyle,
                    )
                }
            }
        }
    }
}

@Composable
private fun LogoOptionItem(
    style: IconStyle,
    selected: Boolean,
    iconStyle: IconStyle,
    onClick: () -> Unit,
    onSelectStyle: (IconStyle) -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    val haptics = LocalHapticFeedback.current
    var isPredeterminadoMode by remember(iconStyle) {
        mutableStateOf(style == IconStyle.Monochromatic && iconStyle == IconStyle.Predeterminado)
    }

    val borderModifier = if (selected) {
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (isPixel) {
                    Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                } else {
                    Modifier
                },
            )
            .border(
                width = 2.dp,
                color = MaterialTheme.colorScheme.primary,
                shape = RoundedCornerShape(18.dp),
            )
    } else {
        Modifier
    }

    val previewRes = if (style == IconStyle.Monochromatic && isPredeterminadoMode) {
        LioraIcons.Res.StylePredeterminado
    } else {
        style.preview
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .width(80.dp)
            .clip(RoundedCornerShape(16.dp))
            .pointerInput(style) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = {
                        if (style == IconStyle.Monochromatic) {
                            isPredeterminadoMode = !isPredeterminadoMode
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            val targetStyle = if (isPredeterminadoMode) IconStyle.Predeterminado else IconStyle.Monochromatic
                            onSelectStyle(targetStyle)
                        }
                    },
                )
            }
            .padding(vertical = 4.dp, horizontal = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = borderModifier.padding(3.dp),
        ) {
            Image(
                painter = painterResource(previewRes),
                contentDescription = style.label,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(15.dp)),
            )
        }

        Text(
            text = style.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExtensionsEntry(
    installedCount: Int,
    repositoryCount: Int,
    onOpen: () -> Unit,
) {
    SettingsSection(title = "Extensiones") {
        SettingsRow(
            title = "Extensiones",
            subtitle = {
                Text(
                    text = if (repositoryCount == 0 && installedCount == 0) {
                        "Añade un repositorio para instalar proveedores"
                    } else {
                        "$repositoryCount repositorios · $installedCount instaladas"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.Extensions.filled) },
            trailing = {
                Icon(
                    imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            isFirst = true,
            isLast = true,
            onClick = onOpen,
        )
    }
}

@Composable
private fun AccountsEntry(
    spotifyConnected: Boolean,
    youtubeSummary: String,
    onOpen: () -> Unit,
) {
    SettingsSection(title = "Cuentas") {
        SettingsRow(
            title = "Spotify y YouTube Music",
            subtitle = {
                Text(
                    text = buildString {
                        append(if (spotifyConnected) "Spotify conectado" else "Spotify sin conectar")
                        append(" · YT Music: ")
                        append(youtubeSummary)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.AccountCircle.filled,
                    highlighted = spotifyConnected,
                )
            },
            trailing = {
                Icon(
                    imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            isFirst = true,
            isLast = true,
            onClick = onOpen,
        )
    }
}

@Composable
private fun AccountsSettings(
    spotifyConnected: Boolean,
    onSpotifyConnect: () -> Unit,
    onSpotifyDisconnect: () -> Unit,
    youtubeAccounts: List<GoogleAccountSession>,
    activeYoutubeSession: YoutubeSession?,
    youtubeBusy: Boolean,
    onAddYoutubeAccount: () -> Unit,
    onSelectYoutubeProfile: (accountId: String, profileId: String) -> Unit,
    onRefreshYoutubeProfiles: (accountId: String) -> Unit,
    onManageYoutubeChannels: (accountId: String) -> Unit,
    onRemoveYoutubeAccount: (accountId: String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SettingsSection(title = "Spotify") {
            SettingsRow(
                title = if (spotifyConnected) "Cuenta de Spotify conectada" else "Conectar Spotify",
                leading = { SpotifyLogo(modifier = Modifier.size(24.dp)) },
                trailing = {
                    TextButton(
                        onClick = if (spotifyConnected) onSpotifyDisconnect else onSpotifyConnect,
                    ) {
                        Text(if (spotifyConnected) "Desconectar" else "Conectar")
                    }
                },
                isFirst = true,
                isLast = true,
                onClick = if (spotifyConnected) onSpotifyDisconnect else onSpotifyConnect,
                subtitle = {
                    Text(
                        if (spotifyConnected) {
                            "El Canvas se pide con tu sesión. La contraseña no se guarda."
                        } else {
                            "Inicia sesión para que Liora pueda pedir el Canvas a Spotify."
                        },
                    )
                },
            )
        }

        YoutubeAccountsSettings(
            accounts = youtubeAccounts,
            activeSession = activeYoutubeSession,
            busy = youtubeBusy,
            themesEnabled = LocalPixelSettingsStyle.current,
            onAddAccount = onAddYoutubeAccount,
            onSelectProfile = onSelectYoutubeProfile,
            onRefreshProfiles = onRefreshYoutubeProfiles,
            onManageChannels = onManageYoutubeChannels,
            onRemoveAccount = onRemoveYoutubeAccount,
        )
    }
}

private fun styleTitle(style: AppStyle): String = when (style) {
    AppStyle.Material -> "Material You"
    AppStyle.Dynamic -> "Dinámico"
    AppStyle.Glass -> "Glass"
}

private fun styleDescription(style: AppStyle): String = when (style) {
    AppStyle.Material -> "Interfaz basada en tu fondo de pantalla"
    AppStyle.Dynamic ->
        "Cambia algunos elementos por los colores de la cancion que se este reproduciendo"
    AppStyle.Glass ->
        "Rediseña la navegacion y usa elementos liquidos. Solo Android 12+; Usa mas GPU"
}

private fun themeModeLabel(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.System -> "Sigue al sistema"
    AppThemeMode.Light -> "Claro"
    AppThemeMode.Dark -> "Oscuro"
}

private fun backgroundStyleLabel(style: PlayerBackground): String = when (style) {
    PlayerBackground.Kawarp -> "Deforme"
    PlayerBackground.Solid -> "Sólido"
    PlayerBackground.Blurry -> "Blurry"
}

private fun backgroundStyleDescription(style: PlayerBackground): String = when (style) {
    PlayerBackground.Kawarp ->
        "Fondo abstracto y deforme; Usa mas GPU"
    PlayerBackground.Solid ->
        "Color solido de la portada"
    PlayerBackground.Blurry ->
        "La carátula de la canción con un difuminado estático suave"
}

private fun coverProviderLabel(provider: CoverProvider): String = when (provider) {
    CoverProvider.AppleMusic -> "Apple Music"
    CoverProvider.YouTubeMusic -> "YT Music"
}

private fun coverProviderDescription(provider: CoverProvider): String = when (provider) {
    CoverProvider.AppleMusic ->
        "Busca cada carátula en el catálogo de Apple Music"
    CoverProvider.YouTubeMusic ->
        "Usa la miniatura de cada canción en YouTube Music"
}

@Composable
private fun ArtworkProviderSection(
    provider: CoverProvider,
    onOpenProviderPicker: () -> Unit,
    spotifyConnected: Boolean,
    canvasEnabled: Boolean,
    customUrl: String,
    onOpenCustomAnimatedArtwork: () -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onCanvasEnabledChange: (Boolean) -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    SettingsSection(title = "Portadas") {
        SettingsRow(
            title = "Proveedor de portadas",
            subtitle = { Text(coverProviderDescription(provider)) },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.PlayerBackground.filled) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel) {
                        PixelValuePill(coverProviderLabel(provider))
                        Spacer(Modifier.width(4.dp))
                    } else {
                        Text(
                            text = coverProviderLabel(provider),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            isFirst = true,
            isLast = false,
            onClick = onOpenProviderPicker,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Canvas de Spotify",
            leading = { SpotifyLogo(modifier = Modifier.size(24.dp)) },
            enabled = spotifyConnected,
            trailing = {
                when {
                    isPixel -> PixelSwitch(
                        checked = canvasEnabled,
                        onCheckedChange = onCanvasEnabledChange,
                        enabled = spotifyConnected,
                    )
                    liquidGlass -> GlassSwitch(
                        checked = canvasEnabled,
                        onCheckedChange = onCanvasEnabledChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(
                        checked = canvasEnabled,
                        onCheckedChange = onCanvasEnabledChange,
                        enabled = spotifyConnected,
                    )
                }
            },
            isFirst = false,
            isLast = false,
            onClick = { if (spotifyConnected) onCanvasEnabledChange(!canvasEnabled) },
            subtitle = {
                Text(
                    if (spotifyConnected) {
                        "Reproduce el vídeo vertical original de Spotify cuando la " +
                                "canción lo tenga. Si falta, se usa la portada animada."
                    } else {
                        "Inicia sesión con tu cuenta de Spotify para poder activar el Canvas."
                    },
                )
            },
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "URL de portada animada personalizada",
            subtitle = {
                Text(
                    customUrl.ifBlank { "Pega un enlace directo de vídeo o stream para forzarlo como portada animada" },
                )
            },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.CoverAnimation.filled) },
            isFirst = false,
            isLast = true,
            onClick = onOpenCustomAnimatedArtwork,
        )
    }
}

@Composable
private fun CustomAnimatedArtworkDialog(
    currentUrl: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var urlInput by remember { mutableStateOf(currentUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("URL de portada animada") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Introduce el enlace directo al vídeo o stream que se usará como portada animada:")
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    placeholder = { Text("https://...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(urlInput.trim())
            }) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                onSave("")
            }) {
                Text("Borrar URL")
            }
        },
    )
}

private fun lyricsAnimationLabel(level: LyricAnimationLevel): String = when (level) {
    LyricAnimationLevel.Simple -> "Simple"
    LyricAnimationLevel.Normal -> "Normal"
    LyricAnimationLevel.Exaggerated -> "Exagerada"
}

@Composable
private fun DesignSection(
    appStyle: AppStyle,
    themeMode: AppThemeMode,
    themesEnabled: Boolean,
    liquidGlassEnabled: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onAppStyleChange: (AppStyle) -> Unit,
    onThemesEnabledChange: (Boolean) -> Unit,
    onLiquidGlassChange: (Boolean) -> Unit,
    onOpenThemePicker: () -> Unit,
    onOpenBackgroundPicker: () -> Unit,
    backgroundStyle: PlayerBackground,
    coverTransitionStyle: CoverTransitionStyle,
    onOpenCoverTransitionPicker: () -> Unit,
    lyricsAnimationLevel: LyricAnimationLevel,
    onLyricsAnimationLevelChange: (LyricAnimationLevel) -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    val scheme = MaterialTheme.colorScheme
    val themeOptions = remember { AppStyle.entries.filter { it != AppStyle.Glass } }

    SettingsSection(title = "Diseño") {
        SettingsRow(
            title = "Habilitar temas",
            subtitle = {
                Text(
                    if (themesEnabled) {
                        "Material You o Dinámico para dar color a la interfaz"
                    } else {
                        "Tema simple oscuro, sin colores del sistema ni de la portada"
                    },
                )
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.Palette.filled,
                    highlighted = themesEnabled,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(checked = themesEnabled, onCheckedChange = onThemesEnabledChange)
                    liquidGlass -> GlassSwitch(
                        checked = themesEnabled,
                        onCheckedChange = onThemesEnabledChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(checked = themesEnabled, onCheckedChange = onThemesEnabledChange)
                }
            },
            isFirst = true,
            isLast = false,
            onClick = { onThemesEnabledChange(!themesEnabled) },
        )

        if (themesEnabled) {
            if (isPixel) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(pixelCardShape(isFirst = false, isLast = false))
                        .background(scheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = "Paleta activa",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(scheme.surfaceContainer)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        themeOptions.forEach { style ->
                            val selected = style == appStyle
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
                                    )
                                    .clickable { onAppStyleChange(style) }
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = LioraIcons.Default.Check,
                                        contentDescription = null,
                                        tint = scheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = styleTitle(style),
                                    color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = styleDescription(appStyle),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
            } else {
                themeOptions.forEach { style ->
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp),
                        color = scheme.outlineVariant,
                    )

                    SettingsRow(
                        title = styleTitle(style),
                        subtitle = { Text(styleDescription(style)) },
                        leading = {
                            val selected = style == appStyle
                            SettingsSolarIcon(
                                when (style) {
                                    AppStyle.Material -> LioraSettingsTabIcons.Palette.filled
                                    AppStyle.Dynamic -> LioraSettingsTabIcons.DynamicStyle.filled
                                    AppStyle.Glass -> LioraSettingsTabIcons.LiquidGlass.filled
                                },
                                highlighted = selected,
                            )
                        },
                        trailing = {
                            RadioButton(
                                selected = style == appStyle,
                                onClick = { onAppStyleChange(style) },
                            )
                        },
                        onClick = { onAppStyleChange(style) },
                    )
                }
            }
        }

        SettingsGroupDivider()

        SettingsRow(
            title = "Liquid Glass",
            enabled = !themesEnabled,
            subtitle = {
                Text(
                    when {
                        themesEnabled ->
                            "Solo disponible con el tema simple; con un tema activo se usa Material You"
                        liquidGlassEnabled ->
                            "Elementos de cristal líquido en la navegación y los controles"
                        else ->
                            "Usa Haze para los mismos elementos, con menos consumo"
                    },
                )
            },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.LiquidGlass.filled,
                    highlighted = liquidGlassEnabled && !themesEnabled,
                )
            },
            trailing = {
                when {
                    isPixel -> PixelSwitch(
                        checked = false,
                        onCheckedChange = onLiquidGlassChange,
                        enabled = false,
                    )
                    liquidGlass -> GlassSwitch(
                        checked = liquidGlassEnabled,
                        onCheckedChange = onLiquidGlassChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(
                        checked = liquidGlassEnabled && !themesEnabled,
                        onCheckedChange = onLiquidGlassChange,
                        enabled = !themesEnabled,
                    )
                }
            },
            isFirst = false,
            isLast = false,
            onClick = if (themesEnabled) null else ({ onLiquidGlassChange(!liquidGlassEnabled) }),
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Estilo del fondo",
            subtitle = if (isPixel) {
                { Text(backgroundStyleDescription(backgroundStyle)) }
            } else {
                { Text(backgroundStyleLabel(backgroundStyle)) }
            },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.PlayerBackground.filled) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel) {
                        PixelValuePill(backgroundStyleLabel(backgroundStyle))
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                    )
                }
            },
            isFirst = false,
            isLast = false,
            onClick = onOpenBackgroundPicker,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Animación de portada",
            subtitle = { Text(coverTransitionDescription(coverTransitionStyle)) },
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.CoverAnimation.filled,
                    highlighted = coverTransitionStyle != CoverTransitionStyle.Simple,
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel) {
                        PixelValuePill(coverTransitionLabel(coverTransitionStyle))
                        Spacer(Modifier.width(4.dp))
                    } else {
                        Text(
                            text = coverTransitionLabel(coverTransitionStyle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                    )
                }
            },
            isFirst = false,
            isLast = false,
            onClick = onOpenCoverTransitionPicker,
        )

        SettingsGroupDivider()

        if (isPixel) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(pixelCardShape(isFirst = false, isLast = false))
                    .background(scheme.surfaceContainerHigh)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SettingsSolarIcon(LioraSettingsTabIcons.LyricsStyle.filled, highlighted = true)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Animación de letras",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = scheme.onSurface,
                        )
                    }
                    PixelValuePill(lyricsAnimationLabel(lyricsAnimationLevel))
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(scheme.surfaceContainer)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LyricAnimationLevel.entries.forEach { level ->
                        val selected = level == lyricsAnimationLevel
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
                                )
                                .clickable { onLyricsAnimationLevelChange(level) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = lyricsAnimationLabel(level),
                                color = if (selected) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        } else {
            SettingsRow(
                title = "Animación de letras",
                leading = { SettingsSolarIcon(LioraSettingsTabIcons.LyricsStyle.filled) },
                subtitle = {
                    Column {
                        Text(lyricsAnimationLabel(lyricsAnimationLevel))

                        if (liquidGlass) {
                            LioraGlassSlider(
                                value = { lyricsAnimationLevel.ordinal.toFloat() },
                                onValueChange = { value ->
                                    val level = LyricAnimationLevel
                                        .entries[value.roundToInt()]
                                        .coerceIn(
                                            LyricAnimationLevel.Simple,
                                            LyricAnimationLevel.Exaggerated,
                                        )

                                    if (level != lyricsAnimationLevel) {
                                        onLyricsAnimationLevelChange(level)
                                    }
                                },
                                valueRange = 0f..2f,
                                visibilityThreshold = 0.25f,
                                backdrop = backdrop,
                                stops = listOf(0f, 1f, 2f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp, bottom = 6.dp),
                            )
                        } else {
                            Slider(
                                value = lyricsAnimationLevel.ordinal.toFloat(),
                                onValueChange = { value ->
                                    val level = LyricAnimationLevel
                                        .entries[value.roundToInt()]
                                        .coerceIn(
                                            LyricAnimationLevel.Simple,
                                            LyricAnimationLevel.Exaggerated,
                                        )

                                    if (level != lyricsAnimationLevel) {
                                        onLyricsAnimationLevelChange(level)
                                    }
                                },
                                valueRange = 0f..2f,
                                steps = 1,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                },
            )
        }

        SettingsGroupDivider()

        SettingsRow(
            title = "Tema de la app",
            subtitle = if (isPixel) {
                { Text("Claro, oscuro o automático del sistema") }
            } else {
                { Text(themeModeLabel(themeMode)) }
            },
            leading = {
                SettingsSolarIcon(
                    when (themeMode) {
                        AppThemeMode.System -> LioraSettingsTabIcons.Monitor.filled
                        AppThemeMode.Light -> LioraSettingsTabIcons.Sun.filled
                        AppThemeMode.Dark -> LioraSettingsTabIcons.MoonStars.filled
                    },
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel) {
                        PixelValuePill(themeModeLabel(themeMode))
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                    )
                }
            },
            isFirst = false,
            isLast = true,
            onClick = onOpenThemePicker,
        )
    }
}

private fun coverTransitionLabel(style: CoverTransitionStyle): String = when (style) {
    CoverTransitionStyle.Simple -> "Simple"
    CoverTransitionStyle.Crossfade -> "Crossfade"
    CoverTransitionStyle.Slide -> "Deslizamiento"
}

private fun coverTransitionDescription(style: CoverTransitionStyle): String = when (style) {
    CoverTransitionStyle.Simple -> "Cambio instantáneo sin animación"
    CoverTransitionStyle.Crossfade -> "Desaparece y entra suavemente entre portadas"
    CoverTransitionStyle.Slide -> "Deslizamiento elástico con profundidad al estilo Spicy Lyrics"
}

@Composable
private fun StorageSection(
    activeFolders: Int,
    totalFolders: Int,
    filterSystemSounds: Boolean,
    cacheUsageLabel: String,
    cacheMaxMb: Int,
    storedLyricsCount: Int,
    isScanning: Boolean,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onOpenFolderPicker: () -> Unit,
    onFilterSystemSoundsChange: (Boolean) -> Unit,
    onRescan: () -> Unit,
    onOpenCachePicker: () -> Unit,
    onOpenStoredLyrics: () -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current

    SettingsSection(title = "Almacenamiento") {
        SettingsRow(
            title = "Excluir carpetas de audio",
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.LocalMusicFolder.filled) },
            subtitle = {
                Text(
                    if (totalFolders == 0) {
                        "Todavía no hay carpetas leídas"
                    } else {
                        "$activeFolders de $totalFolders carpetas activas"
                    },
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel && totalFolders > 0) {
                        PixelValuePill("$activeFolders/$totalFolders")
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            isFirst = true,
            isLast = false,
            onClick = onOpenFolderPicker,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Ocultar sonidos del sistema",
            leading = {
                SettingsSolarIcon(
                    LioraSettingsTabIcons.IgnoreShortTracks.filled,
                    highlighted = filterSystemSounds,
                )
            },
            subtitle = { Text("Oculta sonidos de el sistema") },
            trailing = {
                when {
                    isPixel -> PixelSwitch(
                        checked = filterSystemSounds,
                        onCheckedChange = onFilterSystemSoundsChange,
                    )
                    liquidGlass -> GlassSwitch(
                        checked = filterSystemSounds,
                        onCheckedChange = onFilterSystemSoundsChange,
                        backdrop = backdrop,
                    )
                    else -> Switch(
                        checked = filterSystemSounds,
                        onCheckedChange = onFilterSystemSoundsChange,
                    )
                }
            },
            isFirst = false,
            isLast = false,
            onClick = { onFilterSystemSoundsChange(!filterSystemSounds) },
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Leer carpetas",
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.RefreshMetadata) },
            subtitle = {
                Text(
                    "Vuelve a leer el teléfono: encuentra audios nuevos y " +
                            "respeta las carpetas excluidas.",
                )
            },
            trailing = {
                if (isScanning) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(
                        imageVector = LioraIcons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            enabled = !isScanning,
            isFirst = false,
            isLast = false,
            onClick = onRescan,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Caché de reproducción",
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.Database.filled) },
            subtitle = {
                Text(
                    "Actualmente $cacheUsageLabel · " +
                            "Máximo ${LioraPrefs.cacheSizeLabel(cacheMaxMb)}",
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel) {
                        PixelValuePill(LioraPrefs.cacheSizeLabel(cacheMaxMb))
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            isFirst = false,
            isLast = false,
            onClick = onOpenCachePicker,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Letras guardadas",
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.LyricsStyle.filled) },
            subtitle = {
                Text(
                    if (storedLyricsCount == 0) {
                        "Todavía no hay ninguna letra guardada"
                    } else {
                        "$storedLyricsCount canciones con su letra · " +
                                "Toca para borrarlas"
                    },
                )
            },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPixel && storedLyricsCount > 0) {
                        PixelValuePill("$storedLyricsCount")
                        Spacer(Modifier.width(4.dp))
                    }
                    Icon(
                        imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            enabled = storedLyricsCount > 0,
            isFirst = false,
            isLast = true,
            onClick = onOpenStoredLyrics,
        )
    }
}

@Composable
private fun FolderPicker(
    folders: List<AudioFolder>,
    excludedFolders: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
) {
    val isPixel = LocalPixelSettingsStyle.current

    Text(
        text = "Elige qué carpetas puede reproducir Liora. Las que apagues no " +
                "aparecen en las listas ni entran en la cola de reproducción.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
    )

    if (folders.isEmpty()) {
        Text(
            text = "Todavía no se encontraron carpetas con audio.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
        )
        return
    }

    val activeCount = folders.count { it.path !in excludedFolders }

    SettingsSection(title = "$activeCount de ${folders.size} carpetas activas") {
        folders.forEachIndexed { index, folder ->
            val enabled = folder.path !in excludedFolders

            SettingsRow(
                title = folder.name,
                subtitle = {
                    Text(
                        text = "${folder.songCount} " +
                                "${if (folder.songCount == 1) "canción" else "canciones"} · " +
                                prettyPath(folder.path),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leading = if (isPixel) {
                    {
                        SettingsSolarIcon(
                            LioraSettingsTabIcons.LocalMusicFolder.filled,
                            highlighted = enabled,
                        )
                    }
                } else {
                    null
                },
                trailing = {
                    when {
                        isPixel -> PixelSwitch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggle(folder.path, !checked) },
                        )
                        liquidGlass -> GlassSwitch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggle(folder.path, !checked) },
                            backdrop = backdrop,
                        )
                        else -> Switch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggle(folder.path, !checked) },
                        )
                    }
                },
                isFirst = index == 0,
                isLast = index == folders.lastIndex,
                onClick = { onToggle(folder.path, enabled) },
            )

            if (index != folders.lastIndex) {
                SettingsGroupDivider()
            }
        }
    }
}

private fun prettyPath(path: String): String {
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    return if (parts.size <= 3) path else "…/" + parts.takeLast(3).joinToString("/")
}

@Composable
private fun CacheSizeDialog(
    currentMb: Int,
    usageLabel: String,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    val scheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Caché de reproducción") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(if (isPixel) 4.dp else 0.dp)) {
                Text(
                    text = "Máximo de espacio que Liora puede usar para copias " +
                            "temporales de la música. Ahora mismo ocupa $usageLabel.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))

                LioraPrefs.CACHE_SIZES_MB.forEach { mb ->
                    val selected = mb == currentMb
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .then(
                                if (isPixel && selected) {
                                    Modifier.background(scheme.secondaryContainer)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelect(mb) }
                            .padding(horizontal = if (isPixel) 8.dp else 0.dp, vertical = 2.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(mb) },
                        )
                        Text(
                            text = LioraPrefs.cacheSizeLabel(mb),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isPixel && selected) scheme.onSecondaryContainer else scheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Listo") }
        },
    )
}

@Composable
private fun ThemeModeDialog(
    current: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    val scheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Tema de la app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(if (isPixel) 4.dp else 0.dp)) {
                Text(
                    text = "Elige si Liora sigue el modo del teléfono o si se ve " +
                            "siempre clara u oscura.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))

                AppThemeMode.entries.forEach { mode ->
                    val selected = mode == current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .then(
                                if (isPixel && selected) {
                                    Modifier.background(scheme.secondaryContainer)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelect(mode) }
                            .padding(horizontal = if (isPixel) 8.dp else 0.dp, vertical = 4.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(mode) },
                        )
                        SettingsSolarIcon(
                            when (mode) {
                                AppThemeMode.System -> LioraSettingsTabIcons.Monitor.filled
                                AppThemeMode.Light -> LioraSettingsTabIcons.Sun.filled
                                AppThemeMode.Dark -> LioraSettingsTabIcons.MoonStars.filled
                            },
                            highlighted = selected,
                            modifier = Modifier.padding(start = 6.dp, end = 10.dp),
                        )
                        Text(
                            text = themeModeLabel(mode),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isPixel && selected) scheme.onSecondaryContainer else scheme.onSurface,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Listo") }
        },
    )
}

@Composable
private fun BackgroundStyleDialog(
    current: PlayerBackground,
    onSelect: (PlayerBackground) -> Unit,
    onDismiss: () -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    val scheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = scheme.surfaceContainerHigh,
        title = { Text("Estilo del fondo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(if (isPixel) 6.dp else 0.dp)) {
                Text(
                    text = "Elige qué se ve detrás de la portada en el reproductor.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))

                PlayerBackground.entries.forEach { style ->
                    val selected = style == current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .then(
                                if (isPixel && selected) {
                                    Modifier.background(scheme.secondaryContainer)
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelect(style) }
                            .padding(horizontal = if (isPixel) 8.dp else 0.dp, vertical = 6.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(style) },
                        )
                        SettingsSolarIcon(
                            when (style) {
                                PlayerBackground.Kawarp -> LioraSettingsTabIcons.KawarpBackground.filled
                                PlayerBackground.Solid -> LioraSettingsTabIcons.Palette.filled
                                PlayerBackground.Blurry -> LioraSettingsTabIcons.PlayerBackground.filled
                            },
                            highlighted = selected,
                            modifier = Modifier.padding(start = 6.dp, end = 10.dp),
                        )
                        Column(modifier = Modifier.padding(start = 2.dp)) {
                            Text(
                                text = backgroundStyleLabel(style),
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isPixel && selected) scheme.onSecondaryContainer else scheme.onSurface,
                            )
                            Text(
                                text = backgroundStyleDescription(style),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isPixel && selected) {
                                    scheme.onSecondaryContainer.copy(alpha = 0.8f)
                                } else {
                                    scheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Listo") }
        },
    )
}

@Composable
private fun CoverProviderPicker(
    current: CoverProvider,
    onSelect: (CoverProvider) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
) {
    val isPixel = LocalPixelSettingsStyle.current

    Text(
        text = "Elige de dónde salen las carátulas. Solo puede estar activo un " +
                "proveedor; al cambiarlo, todas las portadas se vuelven a descargar.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
    )

    SettingsSection(title = "Proveedor activo: ${coverProviderLabel(current)}") {
        CoverProvider.entries.forEachIndexed { index, provider ->
            val enabled = provider == current

            SettingsRow(
                title = coverProviderLabel(provider),
                subtitle = { Text(coverProviderDescription(provider)) },
                leading = {
                    SettingsSolarIcon(
                        LioraSettingsTabIcons.PlayerBackground.filled,
                        highlighted = enabled,
                    )
                },
                trailing = {
                    when {
                        isPixel -> PixelSwitch(
                            checked = enabled,
                            onCheckedChange = { checked ->
                                if (checked && provider != current) onSelect(provider)
                            },
                        )
                        liquidGlass -> GlassSwitch(
                            checked = enabled,
                            onCheckedChange = { checked ->
                                if (checked && provider != current) onSelect(provider)
                            },
                            backdrop = backdrop,
                        )
                        else -> Switch(
                            checked = enabled,
                            onCheckedChange = { checked ->
                                if (checked && provider != current) onSelect(provider)
                            },
                        )
                    }
                },
                isFirst = index == 0,
                isLast = index == CoverProvider.entries.lastIndex,
                onClick = { if (provider != current) onSelect(provider) },
            )

            if (index != CoverProvider.entries.lastIndex) {
                SettingsGroupDivider()
            }
        }
    }
}

@Composable
private fun SettingsSolarIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.isDark

    val background = if (highlighted) {
        scheme.primaryContainer
    } else {
        if (isDark) Color(0xFF3A3A3C) else Color(0xFFE4E4E7)
    }

    val tint = if (highlighted) {
        scheme.onPrimaryContainer
    } else {
        if (isDark) Color.White else Color(0xFF1C1C1E)
    }

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun AboutSection(
    versionName: String,
    onOpenRepository: () -> Unit,
    onOpenAcknowledgements: () -> Unit,
) {
    SettingsSection(title = "Acerca de") {
        SettingsRow(
            title = "Versión",
            subtitle = { Text(versionName) },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.InfoSquare.filled) },
            isFirst = true,
            isLast = false,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Licencia",
            subtitle = { Text("AGPL-3.0 · software libre") },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.FileText.filled) },
            isFirst = false,
            isLast = false,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Agradecimientos",
            subtitle = { Text("Créditos a los proyectos open source") },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.FileText.filled) },
            trailing = {
                Icon(
                    imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            isFirst = false,
            isLast = false,
            onClick = onOpenAcknowledgements,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Iconos",
            subtitle = { Text("Liora Icons (diseño propio)") },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.IconCredits.filled) },
            isFirst = false,
            isLast = false,
        )

        SettingsGroupDivider()

        SettingsRow(
            title = "Repositorio",
            subtitle = { Text("github.com/Slourzz/Liora") },
            leading = { SettingsSolarIcon(LioraSettingsTabIcons.CodeSquare.filled) },
            trailing = {
                Icon(
                    imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            isFirst = false,
            isLast = true,
            onClick = onOpenRepository,
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isPixel = LocalPixelSettingsStyle.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (isPixel) 16.dp else 14.dp,
                vertical = if (isPixel) 8.dp else 6.dp,
            ),
    ) {
        Text(
            text = title,
            style = if (isPixel) {
                MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
            } else {
                MaterialTheme.typography.titleSmall
            },
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = if (isPixel) 16.dp else 12.dp, bottom = 8.dp),
        )
        if (isPixel) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                content = content,
            )
        } else {
            Surface(
                shape = SectionShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(content = content)
            }
        }
    }
}

@Composable
private fun IconPicker(
    context: Context,
    selected: IconStyle,
    onSelect: (IconStyle) -> Unit,
) {
    Text(
        text = "Elige cómo quieres que se vea Liora en tu launcher. " +
                "Algunos lanzadores tardan unos segundos en refrescar el icono.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
    )

    IconStyle.entries.forEach { style ->
        IconRow(
            style = style,
            selected = style == selected,
            onClick = { onSelect(style) },
        )
    }
}

@Composable
private fun IconRow(
    style: IconStyle,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        border = if (selected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        elevation = CardDefaults.cardElevation(
            defaultElevation = if (selected) 3.dp else 1.dp,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Image(
                painter = painterResource(style.preview),
                contentDescription = null,
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(15.dp)),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = style.label,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            if (selected) {
                Icon(
                    imageVector = LioraIcons.Default.Check,
                    contentDescription = "Seleccionado",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .size(22.dp),
                )
            }
        }
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}