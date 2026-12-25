package com.liora.android.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.theme.Inter

@Composable
fun OnboardingYtMusicPage(
    isConnected: Boolean,
    accountLabel: String?,
    onConnect: () -> Unit,
    onSkip: () -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current

    OnboardingPage(
        badge = {
            OnboardingProviderSquircle(
                provider = OnboardingProvider.YouTubeMusic,
                size = 40.dp,
            )
        },
        title = "YouTube Music",
        subtitle = when {
            isConnected -> "Tu cuenta ya está conectada"
            else -> "Sincroniza tu música sin ocupar espacio"
        },
        modifier = modifier,
        footer = {
            OnboardingPillButton(
                text = "Volver atrás",
                onClick = onBack,
                primary = false,
            )
        },
    ) {
        OnbOptionCard(
            title = if (isConnected) "Continuar" else "Iniciar sesión con YT Music",
            description = when {
                isConnected && !accountLabel.isNullOrBlank() ->
                    "Conectado como $accountLabel. Sigue al siguiente paso con tu biblioteca lista."
                isConnected ->
                    "Tu cuenta ya está conectada. Sigue al siguiente paso con tu biblioteca lista."
                else ->
                    "Sincroniza tu biblioteca, listas y búsqueda sin llenar la memoria del teléfono."
            },
            icon = {
                if (isConnected) {
                    OnboardingSoftIcon(
                        icon = OnboardingIcons.Check,
                        tint = OnboardingMatteColors.BadgeInk,
                        size = 22.dp,
                        contentDescription = "Conectado",
                    )
                } else {
                    OnboardingSoftIcon(
                        icon = OnboardingIcons.SignIn,
                        tint = OnboardingMatteColors.BadgeInk,
                        size = 22.dp,
                        contentDescription = "Iniciar sesión con YouTube Music",
                    )
                }
            },
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (isConnected) onContinue() else onConnect()
            },
        )

        Spacer(Modifier.height(10.dp))

        OnbOptionCard(
            title = if (isConnected) "Cambiar de cuenta" else "Omitir por ahora",
            description = if (isConnected) {
                "Inicia sesión con otra cuenta si prefieres usar una biblioteca distinta."
            } else {
                "Puedes conectar YouTube Music más tarde desde Ajustes o escuchar solo música local."
            },
            icon = {
                OnboardingSoftIcon(
                    icon = if (isConnected) OnboardingIcons.SwitchAccount else OnboardingIcons.SkipStep,
                    tint = OnboardingMatteColors.BadgeInk,
                    size = 22.dp,
                    contentDescription = if (isConnected) "Cambiar de cuenta" else "Omitir por ahora",
                )
            },
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (isConnected) onConnect() else onSkip()
            },
        )
    }
}

@Composable
private fun OnbOptionCard(
    title: String,
    description: String,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OnboardingCard(
        modifier = modifier.fillMaxWidth(),
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(OnboardingMatteColors.Badge),
                contentAlignment = Alignment.Center,
            ) {
                icon()
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontFamily = Inter,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = description,
                    color = OnboardingMatteColors.TextTertiary,
                    fontFamily = Inter,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
