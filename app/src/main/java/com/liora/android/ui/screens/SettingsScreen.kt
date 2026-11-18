package com.liora.android.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.data.model.AudioFolder
import com.liora.android.data.prefs.AppStyle
import com.liora.android.data.prefs.AppThemeMode
import com.liora.android.data.prefs.LioraPrefs
import com.liora.android.data.prefs.LyricAnimationLevel
import com.liora.android.data.prefs.PlayerBackground
import com.liora.android.extensions.ExtensionsService
import com.liora.android.ui.components.GlassSwitch
import com.liora.android.ui.components.GlassTopBar
import com.liora.android.ui.components.LioraGlassSlider
import com.liora.android.ui.components.LioraSnackbarHost
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.liora.android.ui.icons.IconStyle
import com.liora.android.ui.icons.LauncherIconManager
import com.liora.android.ui.viewmodel.MusicViewModel
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items


private const val REPOSITORY_URL = "https://github.com/Slourzz/Liora"

// Redondeado
private val SectionShape = RoundedCornerShape(12.dp)

@Composable
fun SettingsScreen(
    viewModel: MusicViewModel,
    extensions: ExtensionsService,
    onOpenExtensions: () -> Unit,
    liquidGlass: Boolean,
    appStyle: AppStyle,
    themeMode: AppThemeMode,
    onAppStyleChange: (AppStyle) -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    backgroundStyle: PlayerBackground,
    onBackgroundStyleChange: (PlayerBackground) -> Unit,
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
    /** SmartFade: el analizador decide el timing y la longitud de la transición. */
    smartFadeEnabled: Boolean,
    onSmartFadeEnabledChange: (Boolean) -> Unit,
    /** Omitir silencios: recorta partes de la canción con pausas de más de un segundo. */
    skipSilence: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Los interruptores y el slider de cristal viven dentro del contenido que
    // se registra en `backdrop`. Si muestrearan esa misma capa se dibujarían a
    // sí mismos y el RenderThread desbordaría la pila (SIGSEGV al abrir
    // Ajustes). Se les da una capa pasiva propia, con el color de las
    // secciones, que no contiene ningún control.
    val controlSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val controlBackdrop = rememberPrismalGlassLayer(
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

    val folders by viewModel.folders.collectAsState()
    val excludedFolders by viewModel.excludedFolders.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val cacheMaxMb by viewModel.cacheMaxMb.collectAsState()
    val cacheBytes by viewModel.cacheBytes.collectAsState()
    val storedLyricsCount by viewModel.storedLyricsCount.collectAsState()
    val filterSystemSounds by viewModel.filterSystemSounds.collectAsState()
    val spatialAudio by viewModel.spatialAudio.collectAsState()
    val smartFade by viewModel.smartFadeEnabled.collectAsState()
    val skipSilence by viewModel.skipSilence.collectAsState()
    val youtubeAccounts by extensions.accounts.accounts.collectAsState()
    val activeYoutubeSession by extensions.accounts.session.collectAsState()
    val youtubeAccountBusy by viewModel.youtubeAccountActionBusy.collectAsState()
    val youtubeAccountMessage by viewModel.youtubeAccountMessage.collectAsState()

    LaunchedEffect(youtubeAccountMessage) {
        val message = youtubeAccountMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.dismissYoutubeAccountMessage()
    }

    val versionName = remember {
        runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    BackHandler(
        enabled = showFolderPicker || showCacheDialog || showThemeDialog || showBackgroundDialog,
    ) {
        when {
            showThemeDialog -> showThemeDialog = false
            showBackgroundDialog -> showBackgroundDialog = false
            showCacheDialog -> showCacheDialog = false
            else -> showFolderPicker = false
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Fondo pasivo que muestrean los controles de cristal. Es hermano del
        // contenido, no parte de él: así la capa registrada nunca se contiene.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .prismalGlassLayer(controlBackdrop),
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(liquidGlass = liquidGlass, backdrop = backdrop, hazeState = hazeState)
                .nestedScroll(collapseConnection)
                .verticalScroll(rememberScrollState())
                .padding(top = 92.dp, bottom = bottomPadding + 8.dp),
        ) {
            // Encabezado de página, siguiendo el estilo grande del Inicio.
            // Los subapartados conservan su barra superior con botón Atrás.
            if (!showFolderPicker) {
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
                } else {
                // La gestión de la cuenta queda al principio para que cambiar
                // de Google/canal y cerrar sesión sean acciones fáciles de encontrar.
                YoutubeAccountsSettings(
                    accounts = youtubeAccounts,
                    activeSession = activeYoutubeSession,
                    busy = youtubeAccountBusy,
                    onAddAccount = viewModel::startYoutubeSignIn,
                    onSelectProfile = viewModel::selectYoutubeProfile,
                    onRefreshProfiles = viewModel::refreshYoutubeProfiles,
                    onManageChannels = viewModel::startYoutubeChannelSwitcher,
                    onRemoveAccount = viewModel::removeYoutubeAccount,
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
                    onAppStyleChange = { style ->
                        onAppStyleChange(style)
                        scope.launch {
                            snackbarHostState.showSnackbar("Estilo: ${styleTitle(style)}")
                        }
                    },
                    onOpenThemePicker = { showThemeDialog = true },
                )

                PlayerDesignSection(
                    backgroundStyle = backgroundStyle,
                    onOpenBackgroundPicker = { showBackgroundDialog = true },
                )

                PlaybackSettingsSection(
                    liquidGlass = liquidGlass,
                    backdrop = controlBackdrop,
                    spatialAudio = spatialAudio,
                    onSpatialAudioChange = viewModel::setSpatialAudio,
                    autoMix = autoMix,
                    onAutoMixChange = viewModel::setAutoMix,
                    smartFadeEnabled = smartFade,
                    onSmartFadeEnabledChange = viewModel::setSmartFadeEnabled,
                    skipSilence = skipSilence,
                    onSkipSilenceChange = viewModel::setSkipSilence,
                )

                ExtensionsEntry(
                    installedCount = extensions.installedEntries().size,
                    repositoryCount = extensions.repositories().size,
                    onOpen = onOpenExtensions,
                )

                LyricsSection(
                    animationLevel = lyricsAnimationLevel,
                    liquidGlass = liquidGlass,
                    backdrop = controlBackdrop,
                    onLevelChange = onLyricsAnimationLevelChange,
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
                )
            }
        }

        // La pantalla de Ajustes monta su propio TopFadeBlur como capa hermana
        // del contenido desplazable: captura la lista y queda detrás de la barra.
        // TopFadeBlur se activa internamente solo cuando Glass está seleccionado.
        TopFadeBlur(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        if (showFolderPicker) {
            GlassTopBar(
                title = "Carpetas de audio",
                liquidGlass = liquidGlass,
                backdrop = backdrop,
                hazeState = hazeState,
                showTopFadeBlur = false,
                navigationIcon = {
                    IconButton(onClick = { showFolderPicker = false }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                        )
                    }
                },
                modifier = Modifier.align(Alignment.TopCenter),
            )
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

        if (showStoredLyricsDialog) {
            AlertDialog(
                onDismissRequest = { showStoredLyricsDialog = false },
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

/**
 * Fila base de Ajustes: centra verticalmente el icono izquierdo, el bloque de texto
 * y el control derecho sin importar cuántas líneas ocupe la descripción.
 */
@Composable
private fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val clickableModifier = if (onClick != null) {
        Modifier
            .clip(SectionShape)
            .clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier.clip(SectionShape)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .defaultMinSize(minHeight = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (leading != null) {
            Box(
                modifier = Modifier.width(44.dp),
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
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (subtitle != null) {
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                ) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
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
    smartFadeEnabled: Boolean,
    onSmartFadeEnabledChange: (Boolean) -> Unit,
    skipSilence: Boolean,
    onSkipSilenceChange: (Boolean) -> Unit,
) {
    SettingsSection(title = "Reproducción") {
        SettingsRow(
            title = "Audio Espacial",
            subtitle = {
                Text("Ensancha el estéreo y añade profundidad; se nota más con auriculares")
            },
            leading = { SettingsSolarIcon(R.drawable.solar_speaker_outline) },
            trailing = {
                if (liquidGlass) {
                    GlassSwitch(
                        checked = spatialAudio,
                        onCheckedChange = onSpatialAudioChange,
                        backdrop = backdrop,
                    )
                } else {
                    Switch(
                        checked = spatialAudio,
                        onCheckedChange = onSpatialAudioChange,
                    )
                }
            },
            onClick = { onSpatialAudioChange(!spatialAudio) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "AutoMix",
            subtitle = {
                Text("Mezcla el final de una canción con el inicio de la siguiente sin pausa")
            },
            leading = { SettingsSolarIcon(R.drawable.solar_play_next_bold) },
            trailing = {
                if (liquidGlass) {
                    GlassSwitch(
                        checked = autoMix,
                        onCheckedChange = onAutoMixChange,
                        backdrop = backdrop,
                    )
                } else {
                    Switch(
                        checked = autoMix,
                        onCheckedChange = onAutoMixChange,
                    )
                }
            },
            onClick = { onAutoMixChange(!autoMix) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "SmartFade",
            subtitle = {
                Text("El analizador decide el timing y la longitud de la transición a partir del tempo, energía y estructura de cada pista")
            },
            leading = { SettingsSolarIcon(R.drawable.solar_refresh_bold) },
            trailing = {
                if (liquidGlass) {
                    GlassSwitch(
                        checked = smartFadeEnabled,
                        onCheckedChange = onSmartFadeEnabledChange,
                        backdrop = backdrop,
                    )
                } else {
                    Switch(
                        checked = smartFadeEnabled,
                        onCheckedChange = onSmartFadeEnabledChange,
                    )
                }
            },
            onClick = { onSmartFadeEnabledChange(!smartFadeEnabled) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Omitir silencios",
            subtitle = {
                Text("Recorta partes de la canción con pausas de más de un segundo")
            },
            leading = { SettingsSolarIcon(R.drawable.solar_volume_cross_bold) },
            trailing = {
                if (liquidGlass) {
                    GlassSwitch(
                        checked = skipSilence,
                        onCheckedChange = onSkipSilenceChange,
                        backdrop = backdrop,
                    )
                } else {
                    Switch(
                        checked = skipSilence,
                        onCheckedChange = onSkipSilenceChange,
                    )
                }
            },
            onClick = { onSkipSilenceChange(!skipSilence) },
        )
    }
}

@Composable
private fun PersonalizationSection(
    iconStyle: IconStyle,
    onSelectStyle: (IconStyle) -> Unit,
) {
    SettingsSection(title = "Logo") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(
                items = IconStyle.entries,
                key = { it.name },
            ) { style ->
                LogoOptionItem(
                    style = style,
                    selected = style == iconStyle,
                    onClick = { onSelectStyle(style) },
                )
            }
        }
    }
}

@Composable
private fun LogoOptionItem(
    style: IconStyle,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val borderModifier = if (selected) {
        Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(18.dp),
        )
    } else {
        Modifier
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .width(80.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = borderModifier.padding(3.dp),
        ) {
            Image(
                painter = painterResource(style.preview),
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

/**
 * La entrada a la sección de extensiones: cuántos repositorios hay añadidos y
 * cuántas extensiones están instaladas.
 */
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
            leading = { SettingsSolarIcon(R.drawable.solar_plug_circle_bold) },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = onOpen,
        )
    }
}

/**
 * Sección "Diseño": el estilo visual de Liora (solo uno a la vez) y el modo de
 * tema de la app.
 */
@Composable
private fun DesignSection(
    appStyle: AppStyle,
    themeMode: AppThemeMode,
    onAppStyleChange: (AppStyle) -> Unit,
    onOpenThemePicker: () -> Unit,
) {
    SettingsSection(title = "Diseño") {
        AppStyle.entries.forEach { style ->
            SettingsRow(
                title = styleTitle(style),
                subtitle = { Text(styleDescription(style)) },
                leading = {
                    SettingsSolarIcon(
                        when (style) {
                            AppStyle.Material -> R.drawable.solar_palette_2_bold
                            AppStyle.Dynamic -> R.drawable.solar_sun_bold
                            AppStyle.Glass -> R.drawable.solar_layers_bold
                        },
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

            HorizontalDivider(
                modifier = Modifier.padding(start = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
        }

        SettingsRow(
            title = "Tema de la app",
            subtitle = { Text(themeModeLabel(themeMode)) },
            leading = {
                SettingsSolarIcon(
                    when (themeMode) {
                        AppThemeMode.System -> R.drawable.solar_monitor_bold
                        AppThemeMode.Light -> R.drawable.solar_sun_bold
                        AppThemeMode.Dark -> R.drawable.solar_moon_stars_bold
                    },
                )
            },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = onOpenThemePicker,
        )
    }
}

/** Nombre visible de cada estilo visual. */
private fun styleTitle(style: AppStyle): String = when (style) {
    AppStyle.Material -> "Material You"
    AppStyle.Dynamic -> "Dinámico"
    AppStyle.Glass -> "Glass"
}

/** Explicación corta de cada estilo visual. */
private fun styleDescription(style: AppStyle): String = when (style) {
    AppStyle.Material -> "Interfaz basada en tu fondo de pantalla"
    AppStyle.Dynamic ->
        "Cambia algunos elementos por los colores de la cancion que se este reproduciendo"
    AppStyle.Glass ->
        "Rediseña la navegacion y usa elementos liquidos. Solo Android 12+; Usa mas GPU"
}

/** Nombre visible de cada modo de tema. */
private fun themeModeLabel(mode: AppThemeMode): String = when (mode) {
    AppThemeMode.System -> "Sigue al sistema"
    AppThemeMode.Light -> "Claro"
    AppThemeMode.Dark -> "Oscuro"
}

/** Nombre visible de cada fondo del reproductor. */
private fun backgroundStyleLabel(style: PlayerBackground): String = when (style) {
    PlayerBackground.Kawarp -> "Deforme"
    PlayerBackground.Solid -> "Sólido"
}

/** Explicación corta de cada fondo del reproductor. */
private fun backgroundStyleDescription(style: PlayerBackground): String = when (style) {
    PlayerBackground.Kawarp ->
        "Fondo abstracto y deforme; Usa mas GPU"
    PlayerBackground.Solid ->
        "Color solido de la portada"
}

/**
 * Sección "Diseño del reproductor": cómo se viste el reproductor completo.
 */
@Composable
private fun PlayerDesignSection(
    backgroundStyle: PlayerBackground,
    onOpenBackgroundPicker: () -> Unit,
) {
    SettingsSection(title = "Diseño del reproductor") {
        SettingsRow(
            title = "Estilo del fondo",
            subtitle = { Text(backgroundStyleLabel(backgroundStyle)) },
            leading = { SettingsSolarIcon(R.drawable.solar_gallery_wide_bold) },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = onOpenBackgroundPicker,
        )
    }
}

/** Nivel de animación de las letras. */
private fun lyricsAnimationLabel(level: LyricAnimationLevel): String = when (level) {
    LyricAnimationLevel.Simple -> "Simple"
    LyricAnimationLevel.Normal -> "Normal"
    LyricAnimationLevel.Exaggerated -> "Exagerada"
}

@Composable
private fun LyricsSection(
    animationLevel: LyricAnimationLevel,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
    onLevelChange: (LyricAnimationLevel) -> Unit,
) {
    /*
     * El slider tiene 3 paradas —Simple, Normal, Exagerada—, en el orden
     * natural del nivel: 0 apaga la ola, 2 la dispara con todo. Solo el
     * estilo Glass lleva el material de Prismal; el resto usa el Slider
     * de Material sin ruido.
     */
    SettingsSection(title = "Letras") {
        SettingsRow(
            title = "Animación de letras",
            leading = { SettingsSolarIcon(R.drawable.solar_text_square_bold) },
            subtitle = {
                Column {
                    Text(lyricsAnimationLabel(animationLevel))

                    if (liquidGlass) {
                        LioraGlassSlider(
                            value = { animationLevel.ordinal.toFloat() },
                            onValueChange = { value ->
                                val level = LyricAnimationLevel
                                    .entries[value.roundToInt()]
                                    .coerceIn(
                                        LyricAnimationLevel.Simple,
                                        LyricAnimationLevel.Exaggerated,
                                    )

                                if (level != animationLevel) {
                                    onLevelChange(level)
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
                            value = animationLevel.ordinal.toFloat(),
                            onValueChange = { value ->
                                val level = LyricAnimationLevel
                                    .entries[value.roundToInt()]
                                    .coerceIn(
                                        LyricAnimationLevel.Simple,
                                        LyricAnimationLevel.Exaggerated,
                                    )

                                if (level != animationLevel) {
                                    onLevelChange(level)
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
    // Almacenamiento
    SettingsSection(title = "Almacenamiento") {
        SettingsRow(
            title = "Excluir carpetas de audio",
            leading = { SettingsSolarIcon(R.drawable.solar_folder_open_bold) },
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
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = onOpenFolderPicker,
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Ocultar sonidos del sistema",
            leading = { SettingsSolarIcon(R.drawable.solar_volume_cross_bold) },
            subtitle = { Text("Oculta sonidos de el sistema") },
            trailing = {
                if (liquidGlass) {
                    GlassSwitch(
                        checked = filterSystemSounds,
                        onCheckedChange = onFilterSystemSoundsChange,
                        backdrop = backdrop,
                    )
                } else {
                    Switch(
                        checked = filterSystemSounds,
                        onCheckedChange = onFilterSystemSoundsChange,
                    )
                }
            },
            onClick = { onFilterSystemSoundsChange(!filterSystemSounds) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Leer carpetas",
            leading = { SettingsSolarIcon(R.drawable.solar_refresh_bold) },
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
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            enabled = !isScanning,
            onClick = onRescan,
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Caché de reproducción",
            leading = { SettingsSolarIcon(R.drawable.solar_database_bold) },
            subtitle = {
                Text(
                    "Actualmente $cacheUsageLabel · " +
                            "Máximo ${LioraPrefs.cacheSizeLabel(cacheMaxMb)}",
                )
            },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = onOpenCachePicker,
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Letras guardadas",
            leading = { SettingsSolarIcon(R.drawable.solar_music_note_2_bold) },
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
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            enabled = storedLyricsCount > 0,
            onClick = onOpenStoredLyrics,
        )
    }
}

/**
 * Lista vertical de carpetas con audio. Cada interruptor decide si Liora la
 * reproduce (y la muestra) o la deja fuera por completo.
 */
@Composable
private fun FolderPicker(
    folders: List<AudioFolder>,
    excludedFolders: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    liquidGlass: Boolean,
    backdrop: PrismalGlassLayer,
) {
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
                trailing = {
                    if (liquidGlass) {
                        GlassSwitch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggle(folder.path, !checked) },
                            backdrop = backdrop,
                        )
                    } else {
                        Switch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggle(folder.path, !checked) },
                        )
                    }
                },
                onClick = { onToggle(folder.path, enabled) },
            )

            if (index != folders.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

/** Resumen corto de una ruta larga: "…/emulated/0/Download". */
private fun prettyPath(path: String): String {
    val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
    return if (parts.size <= 3) path else "…/" + parts.takeLast(3).joinToString("/")
}

/** Selector del tamaño máximo de la caché de reproducción. */
@Composable
private fun CacheSizeDialog(
    currentMb: Int,
    usageLabel: String,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Caché de reproducción") },
        text = {
            Column {
                Text(
                    text = "Máximo de espacio que Liora puede usar para copias " +
                            "temporales de la música. Ahora mismo ocupa $usageLabel.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))

                LioraPrefs.CACHE_SIZES_MB.forEach { mb ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(mb) }
                            .padding(vertical = 2.dp),
                    ) {
                        RadioButton(
                            selected = mb == currentMb,
                            onClick = { onSelect(mb) },
                        )
                        Text(
                            text = LioraPrefs.cacheSizeLabel(mb),
                            style = MaterialTheme.typography.bodyLarge,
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

/** Selector del modo de tema: según el sistema, claro u oscuro. */
@Composable
private fun ThemeModeDialog(
    current: AppThemeMode,
    onSelect: (AppThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tema de la app") },
        text = {
            Column {
                Text(
                    text = "Elige si Liora sigue el modo del teléfono o si se ve " +
                            "siempre clara u oscura.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))

                AppThemeMode.entries.forEach { mode ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(mode) }
                            .padding(vertical = 2.dp),
                    ) {
                        RadioButton(
                            selected = mode == current,
                            onClick = { onSelect(mode) },
                        )
                        SettingsSolarIcon(
                            when (mode) {
                                AppThemeMode.System -> R.drawable.solar_monitor_bold
                                AppThemeMode.Light -> R.drawable.solar_sun_bold
                                AppThemeMode.Dark -> R.drawable.solar_moon_stars_bold
                            },
                            modifier = Modifier.padding(start = 8.dp, end = 10.dp),
                        )
                        Text(
                            text = themeModeLabel(mode),
                            style = MaterialTheme.typography.bodyLarge,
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

/** Selector del fondo del reproductor: el campo vivo o un único color. */
@Composable
private fun BackgroundStyleDialog(
    current: PlayerBackground,
    onSelect: (PlayerBackground) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Estilo del fondo") },
        text = {
            Column {
                Text(
                    text = "Elige qué se ve detrás de la portada en el reproductor.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(8.dp))

                PlayerBackground.entries.forEach { style ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(style) }
                            .padding(vertical = 2.dp),
                    ) {
                        RadioButton(
                            selected = style == current,
                            onClick = { onSelect(style) },
                        )
                        SettingsSolarIcon(
                            when (style) {
                                PlayerBackground.Kawarp -> R.drawable.solar_layers_bold
                                PlayerBackground.Solid -> R.drawable.solar_palette_2_bold
                            },
                            modifier = Modifier.padding(start = 8.dp, end = 10.dp),
                        )
                        Column(modifier = Modifier.padding(start = 4.dp)) {
                            Text(
                                text = backgroundStyleLabel(style),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = backgroundStyleDescription(style),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun SettingsSolarIcon(
    iconRes: Int,
    modifier: Modifier = Modifier,
) {
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.size(24.dp),
    )
}

@Composable
private fun AboutSection(
    versionName: String,
    onOpenRepository: () -> Unit,
) {
    SettingsSection(title = "Acerca de") {
        SettingsRow(
            title = "Versión",
            subtitle = { Text(versionName) },
            leading = { SettingsSolarIcon(R.drawable.solar_info_square_bold) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Licencia",
            subtitle = { Text("AGPL-3.0 · software libre") },
            leading = { SettingsSolarIcon(R.drawable.solar_file_text_bold) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Iconos",
            subtitle = { Text("Solar Icons · 480 Design · CC BY 4.0") },
            leading = { SettingsSolarIcon(R.drawable.solar_palette_2_bold) },
        )

        HorizontalDivider(
            modifier = Modifier.padding(start = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant,
        )

        SettingsRow(
            title = "Repositorio",
            subtitle = { Text("github.com/Slourzz/Liora") },
            leading = { SettingsSolarIcon(R.drawable.solar_code_square_bold) },
            trailing = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = onOpenRepository,
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
        )
        Surface(
            shape = SectionShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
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
                    imageVector = Icons.Default.Check,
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