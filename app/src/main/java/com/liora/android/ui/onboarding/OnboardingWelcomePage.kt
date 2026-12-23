package com.liora.android.ui.onboarding

import android.content.Context
import android.content.Intent
import android.graphics.Matrix
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.graphics.RectF
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt
import com.liora.android.R

const val LIORA_REPOSITORY_URL = "https://github.com/Slourzz/Liora"

private const val PULSE_WAVE_COUNT = 3
private const val PULSE_CYCLE_MS = 3_000
private const val PULSE_MAX_EXTRA_SCALE = 1.10f // 1.0x -> 2.1x
private const val PULSE_MAX_ALPHA = 0.42f

@Immutable
private data class WelcomeIconSilhouette(
    val viewportWidth: Float,
    val viewportHeight: Float,
    val path: AndroidPath,
    val opticalCenter: Offset,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingWelcomePage(
    onStart: () -> Unit,
    onOpenCredits: (() -> Unit)? = null,
    eyebrow: String = "Bienvenido a",
    appName: String = "Liora",
    versionBadge: String? = null,
    tagline: String = "Silence the noise, feel the sound",
    onIconAnchorChanged: ((LogoAnchor) -> Unit)? = null,
    @DrawableRes iconResId: Int? = null,
    logoVisible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val animationsEnabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) > 0f
        }.getOrDefault(true)
    }

    val tapInteraction = remember { MutableInteractionSource() }
    val isPressed by tapInteraction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.68f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "welcome_press_alpha",
    )

    val infiniteTransition = if (animationsEnabled) {
        rememberInfiniteTransition(label = "welcome_infinite")
    } else {
        null
    }

    val hintPulse = if (infiniteTransition != null) {
        val animated by infiniteTransition.animateFloat(
            initialValue = 0.56f,
            targetValue = 0.96f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1_700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "hint_alpha",
        )
        animated
    } else {
        0.85f
    }

    // Los pulsos son parte de la identidad de la bienvenida: laten siempre,
    // incluso si el sistema desactiva otras animaciones decorativas.
    val pulsePhase by rememberInfiniteTransition(label = "icon_border_pulse_transition")
        .animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = PULSE_CYCLE_MS, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "icon_border_pulse",
        )

    // Tamaño del logo de Liora en la bienvenida (124 dp originales + 100%).
    val iconSize = 248.dp
    // Usa siempre la silueta vectorial real de Liora (o el icono indicado),
    // tanto para el logo como para los pulsos que lo rodean.
    @DrawableRes val resolvedIconRes = iconResId ?: R.drawable.ic_note_black
    val iconVector = ImageVector.vectorResource(id = resolvedIconRes)
    val iconSilhouette = remember(iconVector) { extractIconSilhouette(iconVector) }

    Box(modifier = modifier.fillMaxSize()) {
        OnboardingWordsBackdrop(
            wordAlpha = 0.065f,
            dotAlpha = 0.045f,
        )

        Column(modifier = Modifier.fillMaxSize()) {
            // Toda esta zona (encabezado + centro + indicador inferior) avanza al tocar
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = tapInteraction,
                        indication = null,
                        role = Role.Button,
                        onClickLabel = "Avanzar al siguiente paso",
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onStart()
                    }
                    .padding(horizontal = 24.dp),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Indicador superior discreto
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(OnboardingMatteColors.BorderStrong),
                    )

                    Spacer(Modifier.height(34.dp))

                    // Bloque de título alineado a la izquierda
                    Text(
                        text = eyebrow,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.2).sp,
                            color = OnboardingMatteColors.TextSecondary,
                        ),
                    )

                    Spacer(Modifier.height(2.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = appName,
                            style = MaterialTheme.typography.displayLarge.copy(
                                fontSize = 52.sp,
                                lineHeight = 54.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-2.0).sp,
                                color = OnboardingMatteColors.TextPrimary,
                            ),
                        )
                        if (!versionBadge.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OnboardingMatteColors.SurfaceElevated)
                                    .border(
                                        width = 1.dp,
                                        color = OnboardingMatteColors.BorderStrong,
                                        shape = RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                            ) {
                                Text(
                                    text = versionBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp,
                                        color = OnboardingMatteColors.TextSecondary,
                                    ),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = tagline,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = OnboardingMatteColors.TextSecondary.copy(alpha = 0.78f),
                            letterSpacing = (-0.1).sp,
                        ),
                    )

                    // Logo limpio centrado con pulsos del mismo contorno
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (logoVisible) {
                            OnboardingIconBorderPulses(
                                silhouette = iconSilhouette,
                                iconSize = iconSize,
                                progressProvider = { pulsePhase },
                                color = OnboardingMatteColors.TextPrimary,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }

                        val logoModifier = Modifier
                            .size(iconSize)
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInWindow()
                                val sz = coords.size
                                onIconAnchorChanged?.invoke(
                                    LogoAnchor(
                                        centerInWindow = Offset(
                                            x = pos.x + sz.width / 2f,
                                            y = pos.y + sz.height / 2f,
                                        ),
                                        sizePx = maxOf(sz.width, sz.height).toFloat(),
                                    ),
                                )
                            }

                        if (logoVisible) {
                            Image(
                                painter = painterResource(id = resolvedIconRes),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.tint(OnboardingMatteColors.TextPrimary),
                                modifier = logoModifier,
                            )
                        } else {
                            // Mantiene el espacio y el ancla, pero deja el logo al overlay del zoom.
                            Spacer(modifier = logoModifier)
                        }
                    }

                    // Cierre inferior izquierdo que responde al toque
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                            .graphicsLayer { alpha = pressAlpha },
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = "Hora de escuchar",
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                lineHeight = 27.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.6).sp,
                                color = OnboardingMatteColors.TextPrimary,
                            ),
                        )
                        Text(
                            text = "Toca cualquier parte para avanzar",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Normal,
                                color = OnboardingMatteColors.TextSecondary,
                            ),
                            modifier = Modifier.graphicsLayer { alpha = hintPulse },
                        )
                    }
                }
            }

            // Franja legal aislada: tocar aquí nunca dispara onStart por error
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(OnboardingMatteColors.Background.copy(alpha = 0.92f))
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.Start,
            ) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = OnboardingMatteColors.Border.copy(alpha = 0.7f),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Tu música, listas y ajustes permanecen en este teléfono.",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = OnboardingMatteColors.TextTertiary,
                        lineHeight = 15.sp,
                    ),
                    textAlign = TextAlign.Start,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WelcomeLegalLink(
                        label = "Licencia AGPL-3.0",
                        onClick = { openExternalUrl(context, LIORA_REPOSITORY_URL) },
                    )
                    WelcomeLegalLink(
                        label = "Privacidad",
                        onClick = { showPrivacyDialog = true },
                    )
                    WelcomeLegalLink(
                        label = "Repositorio",
                        onClick = { openExternalUrl(context, LIORA_REPOSITORY_URL) },
                    )
                    if (onOpenCredits != null) {
                        WelcomeLegalLink(
                            label = "Créditos",
                            onClick = onOpenCredits,
                        )
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = OnboardingMatteColors.SurfaceElevated,
            titleContentColor = OnboardingMatteColors.TextPrimary,
            textContentColor = OnboardingMatteColors.TextSecondary,
            title = {
                Text(
                    text = "Privacidad en Liora",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "• En tu teléfono se guardan: tus playlists, historial, descargas, carpetas excluidas, preferencias y sesiones que decidas iniciar.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    )
                    Text(
                        text = "• Fuera de tu teléfono: solo se hacen peticiones directas a los servicios o extensiones que tú uses (por ejemplo YouTube Music, Spotify o portadas).",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    )
                    Text(
                        text = "• Liora es software libre bajo licencia AGPL-3.0 y no envía telemetría ni vende información.",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Entendido", color = OnboardingMatteColors.TextPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { openExternalUrl(context, LIORA_REPOSITORY_URL) }) {
                    Text("Ver código", color = OnboardingMatteColors.TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun OnboardingIconBorderPulses(
    silhouette: WelcomeIconSilhouette,
    iconSize: Dp,
    progressProvider: () -> Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val iconSizePx = with(density) { iconSize.toPx() }
    val maxStrokePx = with(density) { 1.7.dp.toPx() }
    val minStrokePx = with(density) { 0.85.dp.toPx() }

    val drawMatrix = remember { Matrix() }
    val scratchAndroid = remember { AndroidPath() }
    val scratchCompose = remember { scratchAndroid.asComposePath() }
    val strokePaint = remember {
        Paint().apply {
            isAntiAlias = true
            style = PaintingStyle.Stroke
            strokeCap = StrokeCap.Round
            strokeJoin = StrokeJoin.Round
        }
    }

    Canvas(modifier = modifier) {
        if (silhouette.path.isEmpty) return@Canvas

        val vpMax = maxOf(silhouette.viewportWidth, silhouette.viewportHeight).coerceAtLeast(1f)
        val baseScale = iconSizePx / vpMax
        val vpCenterX = silhouette.viewportWidth / 2f
        val vpCenterY = silhouette.viewportHeight / 2f
        val optCenterX = silhouette.opticalCenter.x
        val optCenterY = silhouette.opticalCenter.y

        // El icono se dibuja centrado por su viewport dentro de los 124 dp.
        // Mantenemos ese mismo centro base para que el pulso a escala 1.0
        // coincida exactamente con el logo y solo se expanda desde su centro óptico.
        val canvasCenterX = size.width / 2f
        val canvasCenterY = size.height / 2f
        val baseOpticalCenterX = canvasCenterX + (optCenterX - vpCenterX) * baseScale
        val baseOpticalCenterY = canvasCenterY + (optCenterY - vpCenterY) * baseScale

        val progress = progressProvider()

        drawIntoCanvas { canvas ->
            for (i in 0 until PULSE_WAVE_COUNT) {
                val phase = (progress + i.toFloat() / PULSE_WAVE_COUNT.toFloat()) % 1f
                val expand = 1f - (1f - phase).pow(2.3f)
                val waveScale = 1f + expand * PULSE_MAX_EXTRA_SCALE
                val finalScale = baseScale * waveScale

                val fadeIn = (phase / 0.10f).coerceIn(0f, 1f)
                val fadeOut = (1f - phase).pow(1.65f)
                val alpha = fadeIn * fadeOut * PULSE_MAX_ALPHA
                if (alpha <= 0.002f) continue

                drawMatrix.reset()
                drawMatrix.postTranslate(-optCenterX, -optCenterY)
                drawMatrix.postScale(finalScale, finalScale)
                drawMatrix.postTranslate(baseOpticalCenterX, baseOpticalCenterY)

                silhouette.path.transform(drawMatrix, scratchAndroid)
                scratchAndroid.fillType = silhouette.path.fillType

                strokePaint.strokeWidth = maxStrokePx + (minStrokePx - maxStrokePx) * expand
                strokePaint.color = color.copy(alpha = alpha.coerceIn(0f, 1f))
                canvas.drawPath(scratchCompose, strokePaint)
            }
        }
    }
}

private fun extractIconSilhouette(imageVector: ImageVector): WelcomeIconSilhouette {
    val combined = AndroidPath()
    val state = SilhouetteBuilderState(combined)

    collectSilhouette(
        group = imageVector.root,
        parentMatrix = Matrix(),
        parentScale = 1f,
        state = state,
    )

    val vpW = imageVector.viewportWidth.coerceAtLeast(1f)
    val vpH = imageVector.viewportHeight.coerceAtLeast(1f)
    val bounds = RectF()
    if (!combined.isEmpty) {
        combined.computeBounds(bounds, true)
    }
    val opticalCenter = if (!bounds.isEmpty) {
        Offset(bounds.centerX(), bounds.centerY())
    } else {
        Offset(vpW / 2f, vpH / 2f)
    }

    return WelcomeIconSilhouette(
        viewportWidth = vpW,
        viewportHeight = vpH,
        path = combined,
        opticalCenter = opticalCenter,
    )
}

private class SilhouetteBuilderState(
    val combined: AndroidPath,
    var hasAny: Boolean = false,
) {
    fun unite(part: AndroidPath) {
        if (part.isEmpty) return
        if (!hasAny) {
            combined.set(part)
            hasAny = true
        } else {
            combined.op(part, AndroidPath.Op.UNION)
        }
    }
}

private fun collectSilhouette(
    group: VectorGroup,
    parentMatrix: Matrix,
    parentScale: Float,
    state: SilhouetteBuilderState,
) {
    val groupMatrix = Matrix(parentMatrix)
    groupMatrix.preTranslate(group.translationX + group.pivotX, group.translationY + group.pivotY)
    groupMatrix.preRotate(group.rotation)
    groupMatrix.preScale(group.scaleX, group.scaleY)
    groupMatrix.preTranslate(-group.pivotX, -group.pivotY)

    val groupScale = parentScale * sqrt(
        (abs(group.scaleX) * abs(group.scaleY)).coerceAtLeast(0.0001f),
    )

    for (node in group) {
        when (node) {
            is VectorGroup -> collectSilhouette(node, groupMatrix, groupScale, state)
            is VectorPath -> {
                val localPath = PathParser()
                    .addPathNodes(node.pathData)
                    .toPath(Path())
                val baked = AndroidPath()
                localPath.asAndroidPath().transform(groupMatrix, baked)
                baked.fillType = when (node.pathFillType) {
                    androidx.compose.ui.graphics.PathFillType.EvenOdd -> AndroidPath.FillType.EVEN_ODD
                    else -> AndroidPath.FillType.WINDING
                }

                if (node.fill != null) {
                    state.unite(baked)
                }
                if (node.stroke != null && node.strokeLineWidth > 0f) {
                    val strokeOutline = AndroidPath()
                    val androidPaint = AndroidPaint().apply {
                        style = AndroidPaint.Style.STROKE
                        strokeWidth = node.strokeLineWidth * groupScale
                        strokeCap = when (node.strokeLineCap) {
                            StrokeCap.Round -> AndroidPaint.Cap.ROUND
                            StrokeCap.Square -> AndroidPaint.Cap.SQUARE
                            else -> AndroidPaint.Cap.BUTT
                        }
                        strokeJoin = when (node.strokeLineJoin) {
                            StrokeJoin.Round -> AndroidPaint.Join.ROUND
                            StrokeJoin.Bevel -> AndroidPaint.Join.BEVEL
                            else -> AndroidPaint.Join.MITER
                        }
                        strokeMiter = node.strokeLineMiter
                    }
                    androidPaint.getFillPath(baked, strokeOutline)
                    state.unite(strokeOutline)
                }
            }
        }
    }
}

private fun buildDefaultNoteSilhouette(): WelcomeIconSilhouette {
    val stem = AndroidPath().apply {
        moveTo(42f, 72f)
        lineTo(42f, 24f)
        lineTo(80f, 16f)
        lineTo(80f, 64f)
    }
    val stemOutline = AndroidPath()
    val paint = AndroidPaint().apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = 7.5f
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }
    paint.getFillPath(stem, stemOutline)

    val combined = AndroidPath(stemOutline)
    val headLeft = AndroidPath().apply { addOval(RectF(18f, 62f, 42f, 86f), AndroidPath.Direction.CW) }
    val headRight = AndroidPath().apply { addOval(RectF(56f, 54f, 80f, 78f), AndroidPath.Direction.CW) }
    combined.op(headLeft, AndroidPath.Op.UNION)
    combined.op(headRight, AndroidPath.Op.UNION)

    val bounds = RectF()
    combined.computeBounds(bounds, true)

    return WelcomeIconSilhouette(
        viewportWidth = 100f,
        viewportHeight = 100f,
        path = combined,
        opticalCenter = Offset(bounds.centerX(), bounds.centerY()),
    )
}

@Composable
private fun WelcomeLegalLink(
    label: String,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            color = OnboardingMatteColors.TextSecondary,
            fontWeight = FontWeight.Medium,
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
    )
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}