package com.liora.android.ui.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.ui.theme.Inter

// Solo la parte superior es redondeada: la tarjeta continúa fuera de la pantalla
// bajo el degradado de cierre, igual que en la introducción de Mochy.
private val TermsShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)

// Espacio inferior reservado para la casilla y el botón que flotan sobre el texto.
private val TermsFooterRoom = 150.dp

// Subida suave y sin rebote para la marca de Liora.
private val TermsRiseEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingTermsPage(
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
    requireScrollToEnd: Boolean = true,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()

    var unlockedByScroll by rememberSaveable { mutableStateOf(!requireScrollToEnd) }
    var accepted by rememberSaveable { mutableStateOf(false) }

    val reachedEnd by remember {
        derivedStateOf {
            val max = scrollState.maxValue
            max != Int.MAX_VALUE && (max == 0 || scrollState.value >= max - 24)
        }
    }
    LaunchedEffect(reachedEnd) {
        if (reachedEnd) unlockedByScroll = true
    }

    val canContinue = unlockedByScroll && accepted

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(OnboardingMatteColors.Background),
    ) {
        val side = rememberOnboardingSidePadding(maxWidth)
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = OnboardingMaxContentWidth)
                .fillMaxSize()
                .padding(horizontal = side)
                .padding(top = 22.dp),
        ) {
            PoppingTermsMark()
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Términos de uso",
                color = OnboardingMatteColors.TextPrimary,
                fontFamily = Inter,
                fontSize = 32.sp,
                lineHeight = 36.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = OnboardingTitleTracking,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(TermsShape)
                    .background(OnboardingMatteColors.Surface),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 24.dp)
                        .padding(top = 26.dp, bottom = TermsFooterRoom + navBottom),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Actualizado el 20 dic 2026",
                        color = Color.White,
                        fontFamily = Inter,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )

                    Text(
                        text = "Liora es un reproductor de música gratuito y de código abierto (licencia AGPL-3.0). Cualquiera puede revisar su código, auditar cómo funciona y proponer mejoras.",
                        color = OnboardingMatteColors.TextSecondary.copy(alpha = 0.78f),
                        fontFamily = Inter,
                        fontSize = 14.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Normal,
                    )

                    TermsParagraph(
                        title = "Qué hace y qué no",
                        text = "Liora es una app de terceros: no está hecha, afiliada ni respaldada por YouTube Music, Spotify, Apple Music, Tidal ni ningún sello o artista. No aloja, almacena ni posee música, videos, letras ni portadas en servidores propios; todo proviene de tus archivos locales o de servicios externos.",
                    )

                    TermsParagraph(
                        title = "Cómo funcionan las descargas",
                        text = "Cuando descargas una canción, álbum o playlist, el audio se obtiene directamente desde la fuente o extensión que elegiste y se guarda únicamente en el almacenamiento de tu teléfono para escuchar sin conexión. Liora no redistribuye archivos ni los sube a servidores propios. Eres responsable de usar las descargas respetando las leyes de tu país y las condiciones de cada servicio.",
                    )

                    TermsParagraph(
                        title = "Extensiones y módulos",
                        text = "Las extensiones y repositorios externos provienen de terceros, no de Liora, y pueden cambiar el comportamiento de la app o el origen de las pistas. Añade solo fuentes en las que confíes.",
                    )

                    TermsParagraph(
                        title = "Privacidad y datos locales",
                        text = "Tu biblioteca, playlists, historial, descargas, carpetas excluidas, ajustes y sesiones que decidas iniciar permanecen guardados localmente en este dispositivo. No vendemos tus datos ni incluimos rastreo ni telemetría.",
                    )

                    TermsParagraph(
                        title = "Cambios y responsabilidad",
                        text = "Liora se ofrece tal cual, sin garantías. Los servicios externos pueden cambiar y dejar de funcionar temporalmente; no podemos hacernos responsables por pérdidas o fallos derivados de terceros. Si estos términos cambian de forma importante, te los volveremos a mostrar.",
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        TermsInlineLink(
                            label = "Licencia AGPL-3.0",
                            onClick = { openTermsUrl(context, LIORA_REPOSITORY_URL) },
                        )
                        TermsInlineLink(
                            label = "Código en GitHub",
                            onClick = { openTermsUrl(context, LIORA_REPOSITORY_URL) },
                        )
                    }
                }

                // El fondo de la página sube sobre la tarjeta para que las palabras
                // se apaguen bajo la casilla y el botón, sin mostrar un final brusco.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(TermsFooterRoom + 40.dp + navBottom)
                        .drawWithCache {
                            val fade = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.45f to OnboardingMatteColors.Background.copy(alpha = 0.92f),
                                1f to OnboardingMatteColors.Background,
                            )
                            onDrawBehind { drawRect(fade) }
                        },
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp)
                        .padding(top = 14.dp, bottom = 18.dp),
                ) {
                    AnimatedVisibility(
                        visible = unlockedByScroll,
                        enter = fadeIn(tween(260)) + expandVertically(
                            animationSpec = tween(320),
                            expandFrom = Alignment.Bottom,
                        ),
                    ) {
                        AgreeTick(
                            checked = accepted,
                            onToggle = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                accepted = !accepted
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OnboardingPillButton(
                        text = if (!unlockedByScroll) "Lee hasta el final primero" else "Continuar",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onAccept()
                        },
                        enabled = canContinue,
                    )
                }
            }
        }
    }
}

/** Marca de Liora subiendo suavemente en su sitio, con los bordes fundidos en la página. */
@Composable
private fun PoppingTermsMark(
    modifier: Modifier = Modifier,
    width: Dp = 96.dp,
) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, tween(640, easing = TermsRiseEasing))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width)
            .graphicsLayer {
                val p = pop.value
                translationY = (1f - p) * 34.dp.toPx()
                alpha = p.coerceIn(0f, 1f)
            }
            .drawWithCache {
                val fade = Brush.verticalGradient(
                    0.66f to Color.Transparent,
                    1f to OnboardingMatteColors.Background,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(fade)
                }
            },
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_note_black),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(width),
        )
    }
}

@Composable
private fun TermsParagraph(
    text: String,
    title: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title,
                color = Color.White,
                fontFamily = Inter,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = text,
            color = OnboardingMatteColors.TextSecondary.copy(alpha = 0.78f),
            fontFamily = Inter,
            fontSize = 14.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Normal,
        )
    }
}

@Composable
private fun TermsInlineLink(
    label: String,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        color = Color.White,
        fontFamily = Inter,
        fontSize = 12.sp,
        textDecoration = TextDecoration.Underline,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
    )
}

/** Casilla redonda que se rellena de blanco con un pequeño rebote. */
@Composable
private fun AgreeTick(
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val fill by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 520f),
        label = "terms_tick",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Checkbox,
                onClick = onToggle,
            )
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .border(1.6.dp, Color.White.copy(alpha = 0.55f), CircleShape),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        alpha = fill.coerceIn(0f, 1f)
                        scaleX = fill
                        scaleY = fill
                    }
                    .clip(CircleShape)
                    .background(Color.White),
            ) {
                OnboardingSoftIcon(
                    icon = OnboardingIcons.Check,
                    tint = Color.Black,
                    size = 16.dp,
                    contentDescription = "Términos aceptados",
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = "He leído todo y entiendo cómo funciona Liora",
            color = Color.White,
            fontFamily = Inter,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun openTermsUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
