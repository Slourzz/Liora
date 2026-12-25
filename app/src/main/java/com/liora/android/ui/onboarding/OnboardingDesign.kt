package com.liora.android.ui.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.liora.android.R
import com.liora.android.ui.components.AppleMusicLogo
import com.liora.android.ui.components.SpotifyLogo
import com.liora.android.ui.theme.Inter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

internal object OnboardingMatteColors {
    val Background = Color(0xFF1C1C1C)
    val Surface = Color(0xFF2C2C2C)
    val SurfaceElevated = Color(0xFF353535)
    val Border = Color(0xFF3A3A3A)
    val BorderStrong = Color(0xFF494949)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFBDBDBD)
    val TextTertiary = Color(0xFF8C8C8C)
    val TextFaint = Color(0xFF6A6A6A)
    val Badge = Color(0xFFD9D9D9)
    val BadgeInk = Color(0xFF1C1C1C)
    val ButtonPrimary = Color(0xFF5E5E5E)
    val ButtonSecondary = Color(0xFF353535)
}

internal val OnboardingTitleTracking = (-0.04).em
internal val OnboardingSubtitleTracking = (-0.035).em
internal val OnboardingMaxContentWidth = 560.dp

@Composable
internal fun rememberOnboardingSidePadding(maxWidth: Dp): Dp =
    remember(maxWidth) { if (maxWidth < 340.dp) 20.dp else 28.dp }

/**
 * Página base del onboarding: badge circular arriba a la izquierda, título grande,
 * subtítulo opcional, contenido desplazable y pie fijo sobre la barra de navegación.
 */
@Composable
internal fun OnboardingPage(
    badge: @Composable () -> Unit,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    scrollable: Boolean = true,
    contentTop: Dp = 24.dp,
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val side = rememberOnboardingSidePadding(maxWidth)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = OnboardingMaxContentWidth)
                .fillMaxSize(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    .padding(horizontal = side)
                    .padding(top = contentTop, bottom = 16.dp),
            ) {
                badge()
                Spacer(Modifier.height(22.dp))
                Text(
                    text = title,
                    color = OnboardingMatteColors.TextPrimary,
                    fontFamily = Inter,
                    fontSize = 34.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = OnboardingTitleTracking,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = subtitle,
                        color = OnboardingMatteColors.TextSecondary,
                        fontFamily = Inter,
                        fontSize = 18.sp,
                        lineHeight = 23.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = OnboardingSubtitleTracking,
                    )
                }
                Spacer(Modifier.height(22.dp))
                content()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = side)
                    .padding(bottom = 18.dp, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = footer,
            )
        }
    }
}

@Composable
internal fun OnboardingPageBadge(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(OnboardingMatteColors.Badge),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun OnboardingRealIcon(
    @DrawableRes res: Int,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Icon(
        painter = painterResource(res),
        contentDescription = null,
        tint = tint,
        modifier = modifier.size(size),
    )
}

@Composable
internal fun OnboardingCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = tween(120),
        label = "onboarding_card_scale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .clip(shape)
            .background(
                if (pressed && enabled) {
                    OnboardingMatteColors.SurfaceElevated
                } else {
                    OnboardingMatteColors.Surface
                },
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        content()
    }
}

@Composable
internal fun OnboardingOrDivider(modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    ) {
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(OnboardingMatteColors.Border),
        )
        Text(
            text = "o",
            color = OnboardingMatteColors.TextTertiary,
            fontFamily = Inter,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
        Box(
            Modifier
                .weight(1f)
                .height(1.dp)
                .background(OnboardingMatteColors.Border),
        )
    }
}

internal enum class OnboardingProvider {
    Spotify,
    AppleMusic,
    YouTubeMusic,
    Tidal,
}

private val OnboardingSquircleShape = GenericShape { size, _ ->
    addPath(buildOnboardingSquircle(size))
}

private fun buildOnboardingSquircle(size: Size): Path {
    val path = Path()
    val cx = size.width / 2f
    val cy = size.height / 2f
    val rx = size.width / 2f
    val ry = size.height / 2f
    val exponent = 5.0
    val steps = 72
    for (i in 0..steps) {
        val t = 2.0 * PI * i / steps
        val c = cos(t)
        val s = sin(t)
        val x = cx + rx * sign(c) * kotlin.math.abs(c).pow(2.0 / exponent)
        val y = cy + ry * sign(s) * kotlin.math.abs(s).pow(2.0 / exponent)
        if (i == 0) path.moveTo(x.toFloat(), y.toFloat()) else path.lineTo(x.toFloat(), y.toFloat())
    }
    path.close()
    return path
}

@Composable
internal fun OnboardingProviderSquircle(
    provider: OnboardingProvider,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
) {
    val shape = OnboardingSquircleShape
    when (provider) {
        OnboardingProvider.Spotify -> Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color(0xFF191414)),
            contentAlignment = Alignment.Center,
        ) {
            SpotifyLogo(modifier = Modifier.size(size * 0.66f))
        }

        OnboardingProvider.AppleMusic -> Box(
            modifier = modifier.size(size),
            contentAlignment = Alignment.Center,
        ) {
            AppleMusicLogo(size = size)
        }

        OnboardingProvider.YouTubeMusic -> Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color(0xFFFF0033)),
            contentAlignment = Alignment.Center,
        ) {
            OnboardingRealIcon(
                res = R.drawable.ic_youtube_music,
                tint = Color.White,
                size = size * 0.66f,
            )
        }

        OnboardingProvider.Tidal -> Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            OnboardingRealIcon(
                res = R.drawable.ic_tidal,
                tint = Color.White,
                size = size * 0.58f,
            )
        }
    }
}

@Composable
internal fun OnboardingPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.97f else 1f,
        animationSpec = tween(100),
        label = "onboarding_button_scale",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.25f
            }
            .clip(CircleShape)
            .background(
                if (primary) OnboardingMatteColors.ButtonPrimary else OnboardingMatteColors.ButtonSecondary,
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 20.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (primary) Color.White else OnboardingMatteColors.TextTertiary,
            fontFamily = Inter,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
