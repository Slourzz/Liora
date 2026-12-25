package com.liora.android.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.components.ProviderBrowserBar
import com.liora.android.ui.theme.Inter
import kotlinx.coroutines.launch

/** Un solo muelle para la hoja y la página que se aleja detrás. */
internal val OnboardingBrowserSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessLow,
    visibilityThreshold = 0.0005f,
)

internal const val OnboardingBrowserBehindScale = 0.92f
internal val OnboardingBrowserPeek = 26.dp

private val BrowserBarSolidHeight = 76.dp
private val BrowserBarFadeHeight = 28.dp

/**
 * Página de instrucciones de un proveedor antes de abrir su inicio de sesión.
 * Es la página que queda detrás de la hoja del navegador y se aleja cuando
 * esta sube.
 */
@Composable
internal fun OnboardingProviderSetupPage(
    provider: OnboardingProvider,
    browserOpen: Boolean,
    errorMessage: String?,
    loadingLabel: String?,
    onOpenBrowser: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val serviceName = when (provider) {
        OnboardingProvider.Spotify -> "Spotify"
        OnboardingProvider.AppleMusic -> "Apple Music"
        OnboardingProvider.YouTubeMusic -> "YouTube Music"
        OnboardingProvider.Tidal -> "Tidal"
    }

    OnboardingPage(
        badge = {
            OnboardingProviderSquircle(
                provider = provider,
                size = 40.dp,
            )
        },
        title = "Conecta $serviceName",
        subtitle = "Inicia sesión con tu cuenta",
        modifier = modifier.fillMaxSize(),
        footer = {
            if (errorMessage != null) {
                OnboardingPillButton(
                    text = "Reintentar",
                    onClick = onOpenBrowser,
                )
            } else if (!browserOpen) {
                OnboardingPillButton(
                    text = "Abrir inicio de sesión",
                    onClick = onOpenBrowser,
                )
            }
            OnboardingPillButton(
                text = "Volver atrás",
                onClick = onBack,
                primary = false,
            )
        },
    ) {
        when {
            errorMessage != null -> Text(
                text = errorMessage,
                color = Color(0xFFFF8A80),
                fontFamily = Inter,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )

            loadingLabel != null -> Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    color = Color.White,
                    trackColor = OnboardingMatteColors.SurfaceElevated,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = loadingLabel,
                    color = OnboardingMatteColors.TextSecondary,
                    fontFamily = Inter,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            else -> Text(
                text = when (provider) {
                    OnboardingProvider.Spotify ->
                        "Abre el inicio de sesión de Spotify y accede con tu cuenta. " +
                            "Liora guardará la sesión para importar tus canciones y listas; " +
                            "nunca recibe tu contraseña."
                    OnboardingProvider.AppleMusic ->
                        "Abre el inicio de sesión de Apple Music y accede con tu cuenta. " +
                            "Liora leerá los tokens de la sesión para importar tu biblioteca; " +
                            "nunca recibe tu contraseña."
                    OnboardingProvider.YouTubeMusic ->
                        "Abre el inicio de sesión de YouTube Music y accede con tu cuenta de Google. " +
                            "Cuando cargue tu música, pulsa «Usar esta cuenta» para guardar la sesión " +
                            "en Liora; nunca recibe tu contraseña."
                    OnboardingProvider.Tidal ->
                        "Abre el inicio de sesión de Tidal y accede con tu cuenta para importar " +
                            "tu biblioteca."
                },
                color = OnboardingMatteColors.TextTertiary,
                fontFamily = Inter,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
        }
    }
}

/**
 * Hoja de navegador que sube desde abajo, con la página de detrás alejándose.
 * Incluye la barra superior con el proveedor, la URL actual y el botón de
 * cerrar; arrastrarla hacia abajo también la cierra.
 */
@Composable
internal fun OnboardingBrowserSheet(
    provider: OnboardingProvider,
    title: String,
    presence: Animatable<Float, AnimationVector1D>,
    initialUrl: String,
    onClose: () -> Unit,
    content: @Composable (onUrlChange: (String) -> Unit, modifier: Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }
    var dragPx by remember { mutableStateOf(0f) }
    var sheetHeightPx by remember { mutableStateOf(1f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = OnboardingBrowserPeek)
            .onSizeChanged { sheetHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .graphicsLayer {
                translationY = (1f - presence.value) * size.height + dragPx
            }
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(Color(0xFF1C1C1C)),
    ) {
        content(
            { url = it },
            Modifier
                .fillMaxSize()
                .padding(top = BrowserBarSolidHeight),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(BrowserBarSolidHeight + BrowserBarFadeHeight)
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xFF4A4A4A),
                        BrowserBarSolidHeight / (BrowserBarSolidHeight + BrowserBarFadeHeight) to Color(0xFF3A3A3A),
                        1f to Color(0x003A3A3A),
                    ),
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragPx > sheetHeightPx * 0.22f) {
                                onClose()
                            }
                            scope.launch {
                                animate(
                                    initialValue = dragPx,
                                    targetValue = 0f,
                                    animationSpec = OnboardingBrowserSpring,
                                ) { value, _ -> dragPx = value }
                            }
                        },
                    ) { change, delta ->
                        change.consume()
                        dragPx = (dragPx + delta).coerceAtLeast(0f)
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.9f)),
                )
            }
            ProviderBrowserBar(
                icon = {
                    OnboardingProviderSquircle(
                        provider = provider,
                        size = 38.dp,
                    )
                },
                title = title,
                url = url,
                onClose = onClose,
            )
        }
    }
}
