package com.liora.android.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.ui.theme.Inter

@Composable
fun OnboardingImportPage(
    summaryLine: String?,
    completedImports: Set<String>,
    activeImportLabel: String?,
    onImportSpotify: (() -> Unit)?,
    onImportAppleMusic: (() -> Unit)?,
    onRestoreBackup: (() -> Unit)?,
    onImportCsv: (() -> Unit)?,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    ytMusicConnected: Boolean = false,
    onConnectYtMusic: (() -> Unit)? = null,
    onImportTidal: (() -> Unit)? = null,
) {
    var showPicker by rememberSaveable { mutableStateOf(completedImports.isNotEmpty()) }

    BackHandler(enabled = showPicker) {
        showPicker = false
    }

    AnimatedContent(
        targetState = showPicker,
        transitionSpec = {
            val enter = fadeIn(tween(170)) + slideInHorizontally(
                animationSpec = tween(220, easing = FastOutSlowInEasing),
            ) { width -> if (targetState) width / 6 else -width / 6 }
            val exit = fadeOut(tween(130)) + slideOutHorizontally(
                animationSpec = tween(190, easing = FastOutSlowInEasing),
            ) { width -> if (targetState) -width / 8 else width / 8 }
            enter togetherWith exit
        },
        label = "import_substep",
        modifier = modifier
            .fillMaxSize()
            .background(OnboardingMatteColors.Background),
    ) { pickerVisible ->
        if (!pickerVisible) {
            ImportPromptView(
                summaryLine = summaryLine,
                onYes = { showPicker = true },
                onSkip = onFinish,
            )
        } else {
            ImportPlatformsView(
                completedImports = completedImports,
                activeImportLabel = activeImportLabel,
                ytMusicConnected = ytMusicConnected,
                onImportSpotify = onImportSpotify,
                onImportAppleMusic = onImportAppleMusic,
                onConnectYtMusic = onConnectYtMusic,
                onImportTidal = onImportTidal,
                onImportCsv = onImportCsv,
                onRestoreBackup = onRestoreBackup,
                onBackToPrompt = { showPicker = false },
                onContinue = onFinish,
            )
        }
    }
}

@Composable
private fun ImportPromptView(
    summaryLine: String?,
    onYes: () -> Unit,
    onSkip: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    OnboardingPage(
        badge = {
            OnboardingPageBadge {
                OnboardingSoftIcon(
                    icon = OnboardingIcons.ImportPrompt,
                    tint = OnboardingMatteColors.BadgeInk,
                    size = 22.dp,
                    contentDescription = "Importar música",
                )
            }
        },
        title = "Importando música",
        subtitle = "¿Quieres importar música desde plataformas como Spotify, Apple Music o un archivo CSV, o sincronizar tus datos con YouTube Music?",
        footer = {
            OnboardingPillButton(
                text = "¡Sí!",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onYes()
                },
            )
            OnboardingPillButton(
                text = "Omitir",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSkip()
                },
                primary = false,
            )
        },
    ) {
        if (!summaryLine.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(OnboardingMatteColors.Surface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OnboardingSoftIcon(
                    icon = OnboardingIcons.Check,
                    tint = OnboardingMatteColors.TextPrimary,
                    size = 15.dp,
                    contentDescription = "Importación disponible",
                )
                Text(
                    text = summaryLine,
                    color = OnboardingMatteColors.TextSecondary,
                    fontFamily = Inter,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun ImportPlatformsView(
    completedImports: Set<String>,
    activeImportLabel: String?,
    ytMusicConnected: Boolean,
    onImportSpotify: (() -> Unit)?,
    onImportAppleMusic: (() -> Unit)?,
    onConnectYtMusic: (() -> Unit)?,
    onImportTidal: (() -> Unit)?,
    onImportCsv: (() -> Unit)?,
    onRestoreBackup: (() -> Unit)?,
    onBackToPrompt: () -> Unit,
    onContinue: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    OnboardingPage(
        badge = {
            OnboardingPageBadge {
                OnboardingSoftIcon(
                    icon = OnboardingIcons.ImportPlatforms,
                    tint = OnboardingMatteColors.BadgeInk,
                    size = 22.dp,
                    contentDescription = "Importar desde otras plataformas",
                )
            }
        },
        title = "Importando música",
        subtitle = "desde otras plataformas",
        footer = {
            if (completedImports.isNotEmpty()) {
                OnboardingPillButton(
                    text = "Continuar",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onContinue()
                    },
                )
            }
            OnboardingPillButton(
                text = "Volver atrás",
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBackToPrompt()
                },
                primary = false,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ImportProviderCard(
                title = "Spotify",
                subtitle = "Canciones que te gustan y listas de reproducción",
                status = platformStatus("spotify", completedImports, activeImportLabel, onImportSpotify != null),
                enabled = onImportSpotify != null,
                badge = {
                    OnboardingProviderSquircle(
                        provider = OnboardingProvider.Spotify,
                        size = 40.dp,
                    )
                },
                onClick = { onImportSpotify?.invoke() },
            )

            ImportProviderCard(
                title = "Apple Music",
                subtitle = "Listas de tu biblioteca y canciones favoritas",
                status = platformStatus("apple_music", completedImports, activeImportLabel, onImportAppleMusic != null),
                enabled = onImportAppleMusic != null,
                badge = {
                    OnboardingProviderSquircle(
                        provider = OnboardingProvider.AppleMusic,
                        size = 40.dp,
                    )
                },
                onClick = { onImportAppleMusic?.invoke() },
            )

            ImportProviderCard(
                title = "YouTube Music",
                subtitle = "Música preferida y listas · compatible con sincronización",
                status = when {
                    ytMusicConnected -> "Conectado"
                    activeImportLabel == "ytmusic" -> "En curso"
                    onConnectYtMusic == null -> "Próximamente"
                    else -> null
                },
                enabled = onConnectYtMusic != null,
                badge = {
                    OnboardingProviderSquircle(
                        provider = OnboardingProvider.YouTubeMusic,
                        size = 40.dp,
                    )
                },
                onClick = { onConnectYtMusic?.invoke() },
            )

            if (onImportTidal != null) {
                ImportProviderCard(
                    title = "Tidal",
                    subtitle = "Mis pistas y tus listas de reproducción",
                    status = platformStatus("tidal", completedImports, activeImportLabel, true),
                    enabled = true,
                    badge = {
                        OnboardingProviderSquircle(
                            provider = OnboardingProvider.Tidal,
                            size = 40.dp,
                        )
                    },
                    onClick = onImportTidal,
                )
            }

            OnboardingOrDivider()

            ImportProviderCard(
                title = "Importar desde .csv",
                subtitle = "Recupera tus listas desde un archivo exportado",
                status = when {
                    "csv" in completedImports -> "Importado"
                    activeImportLabel == "csv" -> "En curso"
                    onImportCsv == null -> "Próximamente"
                    else -> null
                },
                enabled = onImportCsv != null,
                badge = {
                    OnboardingPageBadge {
                        OnboardingSoftIcon(
                            icon = OnboardingIcons.ImportCsv,
                            tint = Color.White,
                            size = 22.dp,
                            contentDescription = "Importar desde CSV",
                        )
                    }
                },
                onClick = { onImportCsv?.invoke() },
            )

            if (onRestoreBackup != null) {
                ImportProviderCard(
                    title = "Restaurar respaldo",
                    subtitle = "Biblioteca, playlists y ajustes guardados",
                    status = platformStatus("backup", completedImports, activeImportLabel, true),
                    enabled = true,
                    badge = {
                        OnboardingPageBadge {
                            OnboardingSoftIcon(
                                icon = OnboardingIcons.RestoreBackup,
                                tint = OnboardingMatteColors.TextPrimary,
                                size = 22.dp,
                                contentDescription = "Restaurar respaldo",
                            )
                        }
                    },
                    onClick = onRestoreBackup,
                )
            }
        }
    }
}

private fun platformStatus(
    key: String,
    completedImports: Set<String>,
    activeImportLabel: String?,
    available: Boolean,
): String? = when {
    key in completedImports -> "Importado"
    activeImportLabel == key -> "En curso"
    !available -> "Desde Ajustes"
    else -> null
}

@Composable
private fun ImportProviderCard(
    title: String,
    subtitle: String?,
    status: String?,
    enabled: Boolean,
    badge: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    OnboardingCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onClick()
        },
        enabled = enabled,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            badge()
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = Inter,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.02).em,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = OnboardingMatteColors.TextTertiary,
                        fontFamily = Inter,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (status != null) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = status,
                    color = if (status == "Importado" || status == "Conectado") {
                        Color.White
                    } else {
                        OnboardingMatteColors.TextTertiary
                    },
                    fontFamily = Inter,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
