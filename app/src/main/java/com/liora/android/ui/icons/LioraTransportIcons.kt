package com.liora.android.ui.icons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Controles de reproducción, cola y letras de Liora (ImageVector soft). */
object LioraTransportIcons {

    val Play: ImageVector by lazy {
        LioraIconSpec.softSolid("liora_play", roundStroke = 2.0f) {
            softPolygon(
                points = listOf(
                    Offset(8.0f, 5.4f),
                    Offset(18.8f, 12.0f),
                    Offset(8.0f, 18.6f),
                ),
                cornerRadius = 2.4f,
            )
        }
    }

    val Pause: ImageVector by lazy {
        LioraIconSpec.softSolid("liora_pause", roundStroke = 1.6f) {
            softRoundRect(7.0f, 5.0f, 10.0f, 19.0f, 1.5f)
            softRoundRect(14.0f, 5.0f, 17.0f, 19.0f, 1.5f)
        }
    }

    val SkipNext: ImageVector by lazy {
        LioraIconSpec.softSolid("liora_skip_next", roundStroke = 1.45f) {
            softPolygon(
                listOf(Offset(4.0f, 7.2f), Offset(11.3f, 12f), Offset(4.0f, 16.8f)),
                cornerRadius = 1.8f,
            )
            softPolygon(
                listOf(Offset(12.2f, 7.2f), Offset(19.5f, 12f), Offset(12.2f, 16.8f)),
                cornerRadius = 1.8f,
            )
        }
    }

    val SkipPrevious: ImageVector by lazy {
        LioraIconSpec.softSolid("liora_skip_previous", roundStroke = 1.45f) {
            softPolygon(
                listOf(Offset(20.0f, 7.2f), Offset(12.7f, 12f), Offset(20.0f, 16.8f)),
                cornerRadius = 1.8f,
            )
            softPolygon(
                listOf(Offset(11.8f, 7.2f), Offset(4.5f, 12f), Offset(11.8f, 16.8f)),
                cornerRadius = 1.8f,
            )
        }
    }

    /** Shuffle con curvas S suaves (misma geometría que LioraSoftShapes). */
    val Shuffle: ImageVector by lazy {
        LioraIconSpec.stroked("liora_shuffle", width = 1.95f) {
            moveTo(3.8f, 7.2f)
            curveTo(9.8f, 7.2f, 12.4f, 16.8f, 19.2f, 16.8f)
            moveTo(16.8f, 14.3f); lineTo(19.6f, 16.8f); lineTo(16.8f, 19.3f)
            moveTo(3.8f, 16.8f)
            curveTo(9.8f, 16.8f, 12.4f, 7.2f, 19.2f, 7.2f)
            moveTo(16.8f, 4.7f); lineTo(19.6f, 7.2f); lineTo(16.8f, 9.7f)
        }
    }

    /** Repeat en cápsula suave. */
    val Repeat: ImageVector by lazy {
        LioraIconSpec.stroked("liora_repeat", width = 2.2f) {
            softRoundCapsule(4.0f, 7.4f, 20.0f, 16.6f, 4.6f)
            moveTo(13.0f, 5.2f); lineTo(15.6f, 7.4f); lineTo(13.0f, 9.6f)
            moveTo(11.0f, 14.4f); lineTo(8.4f, 16.6f); lineTo(11.0f, 18.8f)
        }
    }

    val RepeatOne: ImageVector by lazy {
        ImageVector.Builder("liora_repeat_one", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                softRoundCapsule(4.0f, 7.4f, 20.0f, 16.6f, 4.6f)
                moveTo(13.0f, 5.2f); lineTo(15.6f, 7.4f); lineTo(13.0f, 9.6f)
                moveTo(11.0f, 14.4f); lineTo(8.4f, 16.6f); lineTo(11.0f, 18.8f)
            }
            path(
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(11.4f, 11.2f)
                lineTo(12.6f, 10.2f)
                lineTo(12.6f, 14.0f)
            }
        }.build()
    }

    val Queue: ImageVector by lazy {
        ImageVector.Builder("liora_queue", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = LioraIconSpec.Ink,
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = 0.8f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                softPolygon(
                    listOf(Offset(4.2f, 5.6f), Offset(7.2f, 7.2f), Offset(4.2f, 8.8f)),
                    cornerRadius = 0.9f,
                )
            }
            path(
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = LioraIconSpec.STROKE_REGULAR,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(10.2f, 7.2f); lineTo(19.6f, 7.2f)
                moveTo(4.4f, 12.2f); lineTo(19.6f, 12.2f)
                moveTo(4.4f, 17.2f); lineTo(19.6f, 17.2f)
            }
        }.build()
    }

    /** Globo de letras con trazos suaves. */
    val LyricsBubble: ImageVector by lazy {
        LioraIconSpec.stroked("liora_lyrics_bubble") {
            moveTo(6.2f, 4.6f)
            lineTo(17.8f, 4.6f)
            arcToRelative(2.7f, 2.7f, 0f, false, true, 2.7f, 2.7f)
            lineTo(20.5f, 13.4f)
            arcToRelative(2.7f, 2.7f, 0f, false, true, -2.7f, 2.7f)
            lineTo(10.5f, 16.1f)
            lineTo(6.8f, 19.4f)
            lineTo(6.8f, 16.1f)
            lineTo(6.2f, 16.1f)
            arcToRelative(2.7f, 2.7f, 0f, false, true, -2.7f, -2.7f)
            lineTo(3.5f, 7.3f)
            arcToRelative(2.7f, 2.7f, 0f, false, true, 2.7f, -2.7f)
            close()
            moveTo(7.8f, 8.8f); lineTo(16.2f, 8.8f)
            moveTo(7.8f, 12.0f); lineTo(13.2f, 12.0f)
        }
    }

    /** Globo de letras relleno con las dos líneas caladas (EvenOdd). */
    val LyricsBubbleFilled: ImageVector by lazy {
        ImageVector.Builder("liora_lyrics_bubble_filled", 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathBuilder().apply {
                    softRoundRect(3.2f, 4.0f, 20.8f, 16.6f, 4.6f)
                    softPolygon(
                        listOf(Offset(6.4f, 15.2f), Offset(10.8f, 15.2f), Offset(6.4f, 20.0f)),
                        cornerRadius = 1.4f,
                    )
                    softRoundRect(7.0f, 7.7f, 17.0f, 9.5f, 0.9f)
                    softRoundRect(7.0f, 11.1f, 13.8f, 12.9f, 0.9f)
                }.nodes,
                pathFillType = PathFillType.EvenOdd,
                fill = LioraIconSpec.Ink,
            )
        }.build()
    }
}

/** Cápsula con extremos completamente redondeados (radius = altura/2). */
private fun PathBuilder.softRoundCapsule(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    radius: Float,
) {
    softRoundRect(left, top, right, bottom, radius)
}
