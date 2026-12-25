package com.liora.android.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.ui.components.LioraIcons
import com.liora.android.ui.components.TopFadeBlur
import com.liora.android.ui.components.glassSource
import com.styropyr0.prismal.sources.PrismalGlassLayer
import dev.chrisbanes.haze.HazeState

private data class Credit(val name: String, val detail: String, val url: String)

private val CreditSections = listOf(
    "Diseño" to listOf(
        Credit("Haze", "De Chris Banes. Aporta el material esmerilado que da profundidad a las interfaces.", "https://github.com/chrisbanes/haze"),
        Credit("PrismalAGSL", "De styropyr0. Aporta el material Liquid Glass y sus efectos de refracción.", "https://github.com/styropyr0/PrismalAGSL"),
    ),
    "Letras" to listOf(
        Credit("Spicy Lyrics", "De Spikerko. Su motor de letras, adaptado a Android, da vida a las letras sincronizadas en modo Exagerado.", "https://github.com/Spikerko/spicy-lyrics"),
        Credit("AMLL", "De amll-dev. Su motor de letras, adaptado a Android, da vida a las letras sincronizadas en modo Normal.", "https://github.com/amll-dev/applemusic-like-lyrics"),
    ),
    "Reproducción" to listOf(
        Credit("Media3 / ExoPlayer", "De AndroidX. Es el motor que reproduce tu música y tus videos con fluidez.", "https://github.com/androidx/media"),
    ),
    "Fuentes de música" to listOf(
        Credit("InnerTubeX", "De MetrolistGroup. Conecta Liora con YouTube para buscar y reproducir música.", "https://github.com/MetrolistGroup/innertubex"),
        Credit("jsoup", "De Jonathan Hedley. Lee páginas web y extrae de ellas la información que necesitan las fuentes de música.", "https://github.com/jhy/jsoup"),
        Credit("Rhino", "De Mozilla. Ejecuta los scripts con los que funcionan las extensiones.", "https://github.com/mozilla/rhino"),
    ),
    "En tu dispositivo" to listOf(
        Credit("LiteRT", "De Google. Ejecuta modelos de inteligencia artificial en tu teléfono para traducir letras.", "https://github.com/google-ai-edge/LiteRT"),
        Credit("ONNX Runtime", "De Microsoft. Procesa en el dispositivo los modelos que ayudan a traducir las letras.", "https://github.com/microsoft/onnxruntime"),
        Credit("ML Kit y GenAI", "De Google. Aportan funciones de lenguaje en el dispositivo para entender y traducir las letras.", "https://developers.google.com/ml-kit"),
    ),
    "Inspiración" to listOf(
        Credit("Mochy Music", "De realidkroo. Inspiración para la pantalla de inicio en el tema Pixel y en la introducción de Liora.", "https://github.com/realidkroo/Mochy-Music"),
        Credit("BitChord", "De kushagrasinghx. Inspiración para algunas pantallas y rendimiento general de la app.", "https://github.com/kushagrasinghx/BitChord"),
    ),
)

// ---- Diseño (mismo lenguaje que Extensiones) ----

private val CreditCardShape = RoundedCornerShape(20.dp)

private fun pixelCreditShape(isFirst: Boolean, isLast: Boolean): Shape {
    val top = if (isFirst) 24.dp else 6.dp
    val bottom = if (isLast) 24.dp else 6.dp
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
}

@Composable
fun AcknowledgementsScreen(
    themesEnabled: Boolean = false,
    liquidGlass: Boolean = false,
    backdrop: PrismalGlassLayer,
    hazeState: HazeState,
    onBack: () -> Unit,
    bottomPadding: Dp = 0.dp,
) {
    BackHandler(onBack = onBack)
    val scheme = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (themesEnabled) scheme.surfaceContainerLow else scheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!themesEnabled) {
                        Modifier.glassSource(
                            liquidGlass = liquidGlass,
                            backdrop = backdrop,
                            hazeState = hazeState,
                            scrollableState = scrollState,
                        )
                    } else {
                        Modifier
                    },
                )
                .verticalScroll(scrollState)
                .padding(
                    top = if (themesEnabled) 76.dp else 88.dp,
                    bottom = bottomPadding + 28.dp,
                ),
        ) {
            if (!themesEnabled) CreditsHeader(themesEnabled = false, onBack = onBack)

            CreditSections.forEach { (title, credits) ->
                CreditsSection(title, credits, themesEnabled)
            }

            Text(
                text = "A cada autor y colaborador que comparte su trabajo: gracias.",
                color = scheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
            )
        }

        if (themesEnabled) {
            CreditsHeader(
                themesEnabled = true,
                onBack = onBack,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(scheme.surfaceContainerLow.copy(alpha = 0.96f))
                    .statusBarsPadding()
                    .padding(top = 10.dp),
            )
        } else {
            TopFadeBlur(
                hazeState = hazeState,
                pageColor = scheme.background,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

@Composable
private fun CreditsHeader(
    themesEnabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .border(0.5.dp, scheme.outlineVariant.copy(alpha = 0.35f), CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = LioraIcons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = scheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = "Agradecimientos",
                color = scheme.onBackground,
                fontSize = if (themesEnabled) 21.sp else 28.sp,
                fontWeight = if (themesEnabled) FontWeight.Bold else FontWeight.Black,
            )
            Text(
                text = "Proyectos que hacen posible Liora",
                color = scheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun CreditsSection(title: String, credits: List<Credit>, themesEnabled: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = Modifier.padding(horizontal = if (themesEnabled) 16.dp else 14.dp, vertical = 7.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = scheme.primary,
            modifier = Modifier.padding(start = 10.dp, bottom = 8.dp),
        )
        if (themesEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                credits.forEachIndexed { index, credit ->
                    CreditRow(
                        credit,
                        Modifier
                            .clip(pixelCreditShape(index == 0, index == credits.lastIndex))
                            .background(scheme.surfaceContainerHigh),
                    )
                }
            }
        } else {
            Surface(
                shape = CreditCardShape,
                color = scheme.surfaceContainerHigh,
                border = BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = 0.32f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column {
                    credits.forEachIndexed { index, credit ->
                        CreditRow(credit)
                        if (index != credits.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 68.dp),
                                color = scheme.outlineVariant.copy(alpha = 0.45f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreditRow(credit: Credit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val uriHandler = LocalUriHandler.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { uriHandler.openUri(credit.url) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(scheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = credit.name.take(1).uppercase(),
                color = scheme.primary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = credit.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurface,
            )
            Text(
                text = credit.detail,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = LioraIcons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
        )
    }
}