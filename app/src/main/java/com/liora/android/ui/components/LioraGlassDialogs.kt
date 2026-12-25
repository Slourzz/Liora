/*
 * Diálogo y hoja modal de cristal de Liora. La geometría, los resortes, la
 * entrada/salida y el tratamiento óptico se construyen con PrismalAGSL.
 */
package com.liora.android.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.styropyr0.prismal.PrismalBackdrop

private val DialogCornerRadius = 35.dp
private val DialogWidth = 270.dp
private const val DialogScrimDim = 0.42f

private val DialogSquishEnterSpring = spring<Float>(
    dampingRatio = 0.54f,
    stiffness = 420f,
)

/**
 * Diálogo modal de cristal, centrado en la pantalla.
 *
 * A diferencia de [LioraGlassMenu], que crece desde un botón, este panel
 * aparece en el centro con un escorzo: se estira en horizontal y se comprime
 * en vertical al entrar. El velo de fondo atenúa la pantalla y se puede tocar
 * fuera para cerrar.
 */
@Composable
fun LioraGlassDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    backdrop: PrismalBackdrop,
    modifier: Modifier = Modifier,
    width: androidx.compose.ui.unit.Dp = DialogWidth,
    surfaceColor: Color = Color.Unspecified,
    content: @Composable BoxScope.() -> Unit,
) {
    val transition = updateTransition(visible, label = "diálogo de cristal")

    val scrimAlpha by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(220) else tween(180)
        },
        label = "velo",
    ) { shown -> if (shown) DialogScrimDim else 0f }

    val squishX by transition.animateFloat(
        transitionSpec = {
            when {
                false isTransitioningTo true -> DialogSquishEnterSpring
                true isTransitioningTo false -> tween(150)
                else -> snap()
            }
        },
        label = "escorzo horizontal",
    ) { shown -> if (shown) 1f else 1.1f }

    val squishY by transition.animateFloat(
        transitionSpec = {
            when {
                false isTransitioningTo true -> DialogSquishEnterSpring
                true isTransitioningTo false -> tween(150)
                else -> snap()
            }
        },
        label = "escorzo vertical",
    ) { shown -> if (shown) 1f else 0.72f }

    val contentAlpha by transition.animateFloat(
        transitionSpec = { tween(180) },
        label = "contenido",
    ) { shown -> if (shown) 1f else 0f }

    if (!visible && scrimAlpha <= 0f && contentAlpha <= 0f && !transition.isRunning) return

    val resolvedSurface =
        if (surfaceColor != Color.Unspecified) {
            surfaceColor
        } else {
            // Cristal normal, como el resto de la app: un velo apenas, que el
            // fondo se vea a través. El tinte lo pone quien lo use.
            Color.White.copy(alpha = 0.16f)
        }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = squishX
                        scaleY = squishY
                        alpha = contentAlpha
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = modifier
                        .width(width)
                        .drawLioraGlassMaterial(
                            backdrop = backdrop,
                            shape = RoundedCornerShape(DialogCornerRadius),
                            surfaceColor = resolvedSurface,
                            chromaticAberration = true,
                            depthEffect = true,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                    content = content,
                )
            }
        }
    }
}

private val SheetCornerRadius = 34.dp
private val SheetHandleWidth = 36.dp
private val SheetHandleHeight = 5.dp
private const val SheetScrimDim = 0.42f

private val SheetSquishEnterSpring = spring<Float>(
    dampingRatio = 0.54f,
    stiffness = 420f,
)

/**
 * Hoja modal de cristal, anclada al borde de abajo.
 *
 * La hoja sube desde abajo con un escorzo (se estira en vertical al entrar) y
 * se desliza al salir. El velo de fondo y la pestaña superior son los de
 * siempre.
 */
@Composable
fun LioraGlassBottomSheet(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    backdrop: PrismalBackdrop,
    title: String? = null,
    modifier: Modifier = Modifier,
    surfaceColor: Color = Color.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val transition = updateTransition(visible, label = "hoja de cristal")

    val scrimAlpha by transition.animateFloat(
        transitionSpec = {
            if (false isTransitioningTo true) tween(220) else tween(180)
        },
        label = "velo",
    ) { shown -> if (shown) SheetScrimDim else 0f }

    val slideOffset by transition.animateFloat(
        transitionSpec = {
            when {
                false isTransitioningTo true -> spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                )

                true isTransitioningTo false -> spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMedium,
                )

                else -> snap()
            }
        },
        label = "deslizamiento",
    ) { shown -> if (shown) 0f else 1f }

    val sheetScaleY by transition.animateFloat(
        transitionSpec = {
            when {
                false isTransitioningTo true -> SheetSquishEnterSpring
                true isTransitioningTo false -> tween(160)
                else -> snap()
            }
        },
        label = "escorzo",
    ) { shown -> if (shown) 1f else 0.88f }

    val contentAlpha by transition.animateFloat(
        transitionSpec = { tween(180) },
        label = "contenido",
    ) { shown -> if (shown) 1f else 0f }

    if (!visible && scrimAlpha <= 0f && contentAlpha <= 0f && !transition.isRunning) return

    val resolvedSurface =
        if (surfaceColor != Color.Unspecified) {
            surfaceColor
        } else {
            // Cristal normal, como el resto de la app: un velo apenas, que el
            // fondo se vea a través. El tinte lo pone quien lo use.
            Color.White.copy(alpha = 0.16f)
        }
    val shape = AbsoluteRoundedCornerShape(
        topLeft = SheetCornerRadius,
        topRight = SheetCornerRadius,
        bottomRight = 0.dp,
        bottomLeft = 0.dp,
    )

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
            )

            Column(
                modifier = modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = slideOffset * size.height
                        scaleX = 1f
                        scaleY = sheetScaleY
                        alpha = contentAlpha
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .drawLioraGlassMaterial(
                        backdrop = backdrop,
                        shape = shape,
                        surfaceColor = resolvedSurface,
                        chromaticAberration = true,
                        depthEffect = true,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    // La hoja llega hasta el borde: el contenido no puede quedar
                    // debajo de la barra de gestos.
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .width(SheetHandleWidth)
                            .height(SheetHandleHeight)
                            .clip(RoundedCornerShape(100.dp))
                            .background(Color.White.copy(alpha = 0.28f)),
                    )
                }

                if (title != null) {
                    BasicText(
                        text = title,
                        style = TextStyle(
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                }

                content()
            }
        }
    }
}
