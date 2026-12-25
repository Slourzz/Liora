package com.liora.android.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

enum class AppleMusicLogoStyle {
    /** Degradado oficial clásico (iOS 14–26): #FB5C74 arriba → #FA233B abajo. */
    CLASSIC_GRADIENT,
    /** Rediseño oficial iOS 27.2 en modo claro. */
    MONOCHROME_LIGHT,
    /** Rediseño oficial iOS 27.2 en modo oscuro. */
    MONOCHROME_DARK,
}

@Composable
fun AppleMusicLogo(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    style: AppleMusicLogoStyle = AppleMusicLogoStyle.CLASSIC_GRADIENT,
    showGlassRim: Boolean = false,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .size(size)
            .semantics {
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                    this.role = Role.Image
                }
            }
            .drawWithCache {
                val side = minOf(this.size.width, this.size.height)
                val originX = (this.size.width - side) / 2f
                val originY = (this.size.height - side) / 2f

                val squirclePath = buildIosSquirclePath(side)
                val notePath = buildAppleMusicNotePath(side)

                // Degradado vertical directo fiel al SVG oficial (arriba → abajo)
                val backgroundBrush = when (style) {
                    AppleMusicLogoStyle.CLASSIC_GRADIENT -> Brush.verticalGradient(
                        0.0f to Color(0xFFFB5C74),
                        1.0f to Color(0xFFFA233B),
                        startY = 0f,
                        endY = side,
                    )
                    AppleMusicLogoStyle.MONOCHROME_LIGHT -> Brush.verticalGradient(
                        0.0f to Color.White,
                        1.0f to Color(0xFFF5F5F7),
                        startY = 0f,
                        endY = side,
                    )
                    AppleMusicLogoStyle.MONOCHROME_DARK -> Brush.verticalGradient(
                        0.0f to Color(0xFF1C1C1E),
                        1.0f to Color.Black,
                        startY = 0f,
                        endY = side,
                    )
                }

                val noteColor = when (style) {
                    AppleMusicLogoStyle.CLASSIC_GRADIENT,
                    AppleMusicLogoStyle.MONOCHROME_DARK -> Color.White
                    AppleMusicLogoStyle.MONOCHROME_LIGHT -> Color.Black
                }

                val rimBrush = Brush.linearGradient(
                    0.00f to Color.White.copy(alpha = if (style == AppleMusicLogoStyle.MONOCHROME_LIGHT) 0.6f else 0.34f),
                    0.50f to Color.White.copy(alpha = 0.05f),
                    1.00f to Color.White.copy(alpha = 0.16f),
                    start = Offset.Zero,
                    end = Offset(side, side),
                )
                val rimStroke = Stroke(width = (side * 0.025f).coerceAtLeast(0.8f))

                onDrawBehind {
                    translate(left = originX, top = originY) {
                        clipPath(squirclePath) {
                            drawRect(brush = backgroundBrush)
                            drawPath(path = notePath, color = noteColor)

                            if (showGlassRim) {
                                drawPath(
                                    path = squirclePath,
                                    brush = rimBrush,
                                    style = rimStroke,
                                )
                            }
                        }
                    }
                }
            },
    )
}

/**
 * Superelipse continua (n = 5) para aproximar el contorno squircle de iOS.
 */
private fun buildIosSquirclePath(side: Float, segments: Int = 120): Path {
    val half = side / 2f
    val exponent = 0.4f
    return Path().apply {
        for (i in 0 until segments) {
            val angle = (2.0 * PI * i) / segments
            val cosA = cos(angle).toFloat()
            val sinA = sin(angle).toFloat()
            val x = half + half * sign(cosA) * abs(cosA).pow(exponent)
            val y = half + half * sign(sinA) * abs(sinA).pow(exponent)
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

/**
 * Doble corchea con barra inclinada en coordenadas 100x100 unida en un solo Path.
 */
private fun buildAppleMusicNotePath(side: Float): Path {
    val s = side / 100f
    val slope = -0.215f
    val angleRad = atan(slope)
    val ux = 0.97766f
    val uy = -0.21020f
    val cornerR = 2.4f

    val leftStemL = 34.4f
    val leftStemR = 40.4f
    val rightStemL = 71.4f
    val rightStemR = 77.4f

    val beamTopRightY = 17.2f
    val beamThickness = 12.8f

    fun beamTopY(x: Float): Float = beamTopRightY + (rightStemR - x) * (-slope)
    fun beamBottomY(x: Float): Float = beamTopY(x) + beamThickness

    val leftCx = 30.4f
    val leftCy = 75.2f
    val rightCx = 67.4f
    val rightCy = 67.2f

    val beamAndStems = Path().apply {
        moveTo(leftStemL * s, (beamTopY(leftStemL) + cornerR) * s)
        quadraticTo(
            leftStemL * s,
            beamTopY(leftStemL) * s,
            (leftStemL + ux * cornerR) * s,
            (beamTopY(leftStemL) + uy * cornerR) * s,
        )
        lineTo((rightStemR - ux * cornerR) * s, (beamTopY(rightStemR) - uy * cornerR) * s)
        quadraticTo(
            rightStemR * s,
            beamTopY(rightStemR) * s,
            rightStemR * s,
            (beamTopY(rightStemR) + cornerR) * s,
        )

        lineTo(rightStemR * s, (rightCy - 0.95f) * s)
        lineTo(rightStemL * s, rightCy * s)
        lineTo((rightStemL - 2.1f) * s, (rightCy - 7.55f) * s)
        quadraticTo(
            rightStemL * s,
            (rightCy - 7.55f) * s,
            rightStemL * s,
            (rightCy - 10.4f) * s,
        )

        lineTo(rightStemL * s, (beamBottomY(rightStemL) + cornerR) * s)
        quadraticTo(
            rightStemL * s,
            beamBottomY(rightStemL) * s,
            (rightStemL - ux * cornerR) * s,
            (beamBottomY(rightStemL) - uy * cornerR) * s,
        )
        lineTo((leftStemR + ux * cornerR) * s, (beamBottomY(leftStemR) + uy * cornerR) * s)
        quadraticTo(
            leftStemR * s,
            beamBottomY(leftStemR) * s,
            leftStemR * s,
            (beamBottomY(leftStemR) + cornerR) * s,
        )

        lineTo(leftStemR * s, (leftCy - 0.95f) * s)
        lineTo(leftStemL * s, leftCy * s)
        lineTo((leftStemL - 2.1f) * s, (leftCy - 7.55f) * s)
        quadraticTo(
            leftStemL * s,
            (leftCy - 7.55f) * s,
            leftStemL * s,
            (leftCy - 10.4f) * s,
        )
        close()
    }

    val leftOval = buildTiltedOvalPath(
        cx = leftCx * s,
        cy = leftCy * s,
        rx = 10.1f * s,
        ry = 7.45f * s,
        angleRad = angleRad,
    )
    val rightOval = buildTiltedOvalPath(
        cx = rightCx * s,
        cy = rightCy * s,
        rx = 10.1f * s,
        ry = 7.45f * s,
        angleRad = angleRad,
    )

    val mergedLeft = Path()
    mergedLeft.op(beamAndStems, leftOval, PathOperation.Union)
    val result = Path()
    result.op(mergedLeft, rightOval, PathOperation.Union)
    return result
}

private fun buildTiltedOvalPath(
    cx: Float,
    cy: Float,
    rx: Float,
    ry: Float,
    angleRad: Float,
    segments: Int = 60,
): Path {
    val cosT = cos(angleRad)
    val sinT = sin(angleRad)
    return Path().apply {
        for (i in 0 until segments) {
            val a = (2.0 * PI * i) / segments
            val lx = rx * cos(a).toFloat()
            val ly = ry * sin(a).toFloat()
            val x = cx + lx * cosT - ly * sinT
            val y = cy + lx * sinT + ly * cosT
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}