package com.liora.android.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.ui.theme.Inter

/**
 * Pasos automáticos: entran con fade + scale (sin slide) y bloquean volver atrás.
 * Si en el futuro añades un paso tipo "Restaurando...", agrégalo aquí.
 */
private val OnboardingAutoSteps = setOf(
    OnboardingStep.Done,
)

/**
 * Mantiene el historial y la dirección exacta de cada cambio de paso
 * (equivalente al forward + lista de historial de Mochy), funcionando
 * tanto para clics internos como para saltos desde LaunchedEffect.
 */
private class OnboardingNavTracker(initialStep: OnboardingStep) {
    private val history = ArrayDeque<OnboardingStep>().apply { add(initialStep) }
    var forward: Boolean = true
        private set

    fun sync(currentStep: OnboardingStep) {
        if (history.lastOrNull() == currentStep) return

        val previousInHistory = if (history.size >= 2) {
            history[history.size - 2]
        } else {
            null
        }

        when {
            currentStep == previousInHistory -> {
                forward = false
                history.removeLast()
            }
            currentStep == OnboardingStep.Welcome && history.size > 1 -> {
                forward = false
                history.clear()
                history.add(currentStep)
            }
            else -> {
                forward = true
                history.add(currentStep)
            }
        }
    }
}

@Composable
fun LioraOnboardingFlow(
    state: OnboardingUiState,
    onStartFromWelcome: () -> Unit,
    onAcceptTerms: () -> Unit,
    onStartYtMusicSignIn: () -> Unit,
    onSkipYtMusic: () -> Unit,
    onContinueFromYtMusic: () -> Unit,
    onRequestLocalPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSkipLocal: () -> Unit,
    onToggleFolderExcluded: (path: String, excluded: Boolean) -> Unit,
    onConfirmFolders: () -> Unit,
    onImportSpotify: (() -> Unit)? = null,
    onImportAppleMusic: (() -> Unit)? = null,
    onRestoreBackup: (() -> Unit)? = null,
    onImportCsv: (() -> Unit)? = null,
    onImportTidal: (() -> Unit)? = null,
    onFinishImport: () -> Unit,
    onComplete: () -> Unit,
    onEnterAppFromRect: ((androidx.compose.ui.geometry.Rect?) -> Unit)? = null,
    onBack: () -> Unit,
    onOpenCredits: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val animationsEnabled = remember(context) { areOnboardingAnimationsEnabled(context) }

    val navTracker = remember { OnboardingNavTracker(state.step) }
    // Se actualiza de forma síncrona antes de que AnimatedContent evalúe transitionSpec
    remember(state.step) { navTracker.sync(state.step) }

    var wipeActive by remember { mutableStateOf(false) }
    var cutUnderWipe by remember { mutableStateOf(false) }
    val wipeProgress = remember { mutableFloatStateOf(0f) }
    var rootOffsetInWindow by remember { mutableStateOf(Offset.Zero) }
    var welcomeLogoAnchor by remember { mutableStateOf<LogoAnchor?>(null) }
    var frozenLogoAnchor by remember { mutableStateOf<LogoAnchor?>(null) }
    val zoomLogoData = rememberVectorLogoData(R.drawable.ic_note_black)

    LaunchedEffect(wipeActive) {
        if (!wipeActive) return@LaunchedEffect
        runWelcomeLogoZoom(
            context = context,
            onProgress = { wipeProgress.floatValue = it },
            onMidpointCut = onStartFromWelcome,
        )
        wipeActive = false
        cutUnderWipe = false
    }

    val startWelcomeWithWipe: () -> Unit = {
        if (!wipeActive) {
            if (!animationsEnabled) {
                onStartFromWelcome()
            } else {
                frozenLogoAnchor = welcomeLogoAnchor
                wipeProgress.floatValue = 0f
                cutUnderWipe = true
                wipeActive = true
            }
        }
    }

    val isAutoStep = state.step in OnboardingAutoSteps
    val canGoBack = !isAutoStep && !wipeActive && state.previousStep() != null
    BackHandler(enabled = canGoBack) {
        onBack()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OnboardingMatteColors.Background)
            .onGloballyPositioned { rootOffsetInWindow = it.positionInWindow() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
        ) {
            AnimatedContent(
                targetState = state.step,
                transitionSpec = {
                    val auto = targetState in OnboardingAutoSteps || initialState in OnboardingAutoSteps
                    when {
                        cutUnderWipe ->
                            EnterTransition.None togetherWith ExitTransition.None
                        auto ->
                            (fadeIn(tween(420)) + scaleIn(tween(520), initialScale = 0.96f)) togetherWith
                                    fadeOut(tween(260))
                        navTracker.forward ->
                            (slideInHorizontally(tween(380)) { it / 3 } + fadeIn(tween(320))) togetherWith
                                    (slideOutHorizontally(tween(380)) { -it / 4 } + fadeOut(tween(220)))
                        else ->
                            (slideInHorizontally(tween(380)) { -it / 3 } + fadeIn(tween(320))) togetherWith
                                    (slideOutHorizontally(tween(380)) { it / 4 } + fadeOut(tween(220)))
                    }.using(SizeTransform(clip = false))
                },
                label = "onboardingStep",
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        val s = logoZoomContentScale(wipeProgress.floatValue, wipeActive)
                        scaleX = s
                        scaleY = s
                    },
            ) { step ->
                when (step) {
                    OnboardingStep.Welcome -> OnboardingWelcomePage(
                        onStart = startWelcomeWithWipe,
                        onOpenCredits = onOpenCredits,
                        onIconAnchorChanged = { welcomeLogoAnchor = it },
                        // Durante el zoom, el overlay dibuja el mismo logo vectorial:
                        // ocultamos el original para que nunca se vean dos siluetas.
                        logoVisible = !wipeActive,
                    )

                    OnboardingStep.Terms -> OnboardingTermsPage(
                        onAccept = onAcceptTerms,
                    )

                    OnboardingStep.YtMusic -> OnboardingYtMusicPage(
                        isConnected = state.ytMusicChoice == YtMusicChoice.Connected,
                        accountLabel = state.ytMusicAccountLabel,
                        onConnect = onStartYtMusicSignIn,
                        onSkip = onSkipYtMusic,
                        onContinue = onContinueFromYtMusic,
                        onBack = onBack,
                    )

                    OnboardingStep.LocalMusic -> OnboardingLocalMusicFallbackPage(
                        isScanning = state.isScanningLocal,
                        permanentlyDenied = state.localPermissionPermanentlyDenied,
                        onAllowAudio = onRequestLocalPermission,
                        onOpenSettings = onOpenAppSettings,
                        onSkip = onSkipLocal,
                        onBack = onBack,
                    )

                    OnboardingStep.Folders -> OnboardingFoldersFallbackPage(
                        folders = state.detectedFolders,
                        onToggleExcluded = onToggleFolderExcluded,
                        onContinue = onConfirmFolders,
                        onBack = onBack,
                    )

                    OnboardingStep.Import -> OnboardingImportPage(
                        summaryLine = state.summaryLine,
                        completedImports = state.completedImports,
                        activeImportLabel = state.activeImportLabel,
                        onImportSpotify = onImportSpotify,
                        onImportAppleMusic = onImportAppleMusic,
                        onRestoreBackup = onRestoreBackup,
                        onImportCsv = onImportCsv,
                        onFinish = onFinishImport,
                        ytMusicConnected = state.ytMusicChoice == YtMusicChoice.Connected,
                        onConnectYtMusic = onStartYtMusicSignIn,
                        onImportTidal = onImportTidal,
                    )

                    OnboardingStep.Done -> OnboardingDonePage(
                        summaryLine = state.summaryLine,
                        onEnterApp = onComplete,
                        onEnterAppFromRect = onEnterAppFromRect,
                    )
                }
            }
        }

        // La cortina cubre edge-to-edge (incluyendo zonas de barras del sistema)
        if (wipeActive) {
            val swallowInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = swallowInteraction,
                        indication = null,
                        onClick = {},
                    ),
            )
            OnboardingLogoZoomOverlay(
                progressProvider = { wipeProgress.floatValue },
                anchor = frozenLogoAnchor,
                rootOffsetInWindow = rootOffsetInWindow,
                vectorLogo = zoomLogoData,
            )
        }
    }
}

@Composable
private fun OnboardingLocalMusicFallbackPage(
    isScanning: Boolean,
    permanentlyDenied: Boolean,
    onAllowAudio: () -> Unit,
    onOpenSettings: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
) {
    OnboardingPage(
        badge = {
            OnboardingPageBadge {
                OnboardingSoftIcon(
                    icon = OnboardingIcons.LocalMusic,
                    tint = OnboardingMatteColors.BadgeInk,
                    size = 22.dp,
                    contentDescription = "Música del teléfono",
                )
            }
        },
        title = "Música del teléfono",
        subtitle = "Concede acceso solo a tus archivos de audio para detectar tus canciones locales. Nada se sube fuera del dispositivo.",
        footer = {
            if (permanentlyDenied) {
                OnboardingPillButton(
                    text = "Abrir Ajustes",
                    onClick = onOpenSettings,
                )
            } else {
                OnboardingPillButton(
                    text = if (isScanning) "Escaneando…" else "Usar música del teléfono",
                    onClick = onAllowAudio,
                    enabled = !isScanning,
                )
            }
            OnboardingPillButton(
                text = "Ahora no",
                onClick = onSkip,
                primary = false,
            )
            OnboardingPillButton(
                text = "Volver atrás",
                onClick = onBack,
                primary = false,
            )
        },
    ) {
        if (permanentlyDenied) {
            OnboardingCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
            ) {
                Text(
                    text = "El permiso quedó bloqueado por el sistema. Puedes habilitarlo desde Ajustes de la app o continuar sin música local.",
                    color = OnboardingMatteColors.TextSecondary,
                    fontFamily = Inter,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
            }
        }

        if (isScanning) {
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 4.dp),
            ) {
                CircularProgressIndicator(
                    color = OnboardingMatteColors.TextPrimary,
                    trackColor = OnboardingMatteColors.SurfaceElevated,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Buscando carpetas con audio…",
                    color = OnboardingMatteColors.TextSecondary,
                    fontFamily = Inter,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun OnboardingFoldersFallbackPage(
    folders: List<OnboardingFolderItem>,
    onToggleExcluded: (path: String, excluded: Boolean) -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
) {
    val totalTracks = folders.sumOf { it.trackCount }

    OnboardingPage(
        badge = {
            OnboardingPageBadge {
                OnboardingSoftIcon(
                    icon = OnboardingIcons.ExcludeFolders,
                    tint = OnboardingMatteColors.BadgeInk,
                    size = 22.dp,
                    contentDescription = "Carpetas",
                )
            }
        },
        title = "Excluir carpetas",
        subtitle = "Se detectaron $totalTracks pistas en ${folders.size} carpetas. Apaga las que no quieras mostrar en tu biblioteca.",
        scrollable = false,
        footer = {
            OnboardingPillButton(
                text = "Continuar",
                onClick = onContinue,
            )
            OnboardingPillButton(
                text = "Volver atrás",
                onClick = onBack,
                primary = false,
            )
        },
    ) {
        OnboardingCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(folders, key = { _, item -> item.path }) { index, folder ->
                    val enabled = !folder.excluded
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleExcluded(folder.path, enabled) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = folder.displayName,
                                color = Color.White,
                                fontFamily = Inter,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(folder.trackCount)
                                    append(if (folder.trackCount == 1) " canción" else " canciones")
                                    if (folder.suggestedExclusion) {
                                        append(" · Sugerida para ocultar")
                                    }
                                },
                                color = OnboardingMatteColors.TextTertiary,
                                fontFamily = Inter,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggleExcluded(folder.path, !checked) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OnboardingMatteColors.BadgeInk,
                                checkedTrackColor = OnboardingMatteColors.Badge,
                                uncheckedThumbColor = OnboardingMatteColors.TextSecondary,
                                uncheckedTrackColor = OnboardingMatteColors.SurfaceElevated,
                                uncheckedBorderColor = OnboardingMatteColors.BorderStrong,
                            ),
                        )
                    }
                    if (index != folders.lastIndex) {
                        OnboardingHairline(modifier = Modifier.padding(horizontal = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun OnboardingPrimaryButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    OnboardingPillButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        primary = true,
        enabled = enabled,
    )
}

@Composable
internal fun OnboardingSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OnboardingPillButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        primary = false,
    )
}

@Composable
internal fun OnboardingBadgeIcon(
    content: @Composable () -> Unit,
) {
    OnboardingPageBadge(content = content)
}

@Composable
internal fun OnboardingHairline(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = OnboardingMatteColors.Border,
    )
}

@Composable
internal fun OnboardingCheckIcon(color: Color, modifier: Modifier = Modifier) {
    OnboardingSoftIcon(
        icon = OnboardingIcons.Check,
        tint = color,
        size = 20.dp,
        modifier = modifier,
    )
}
