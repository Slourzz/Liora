package com.liora.android.ui.icons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Acciones habituales de la interfaz de Liora (ImageVector soft). */
object LioraUiIcons {

    /** Ondas de salida hacia un altavoz/dispositivo, dibujo propio. */
    val AudioOutput: ImageVector by lazy {
        ImageVector.Builder("liora_audio_output", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = LioraIconSpec.STROKE_REGULAR,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(8.2f, 19.2f)
                lineTo(5.8f, 19.2f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, -2.0f)
                lineTo(3.8f, 7.2f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, -2.0f)
                lineTo(18.2f, 5.2f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, 2.0f, 2.0f)
                lineTo(20.2f, 17.2f)
                arcToRelative(2.0f, 2.0f, 0f, false, true, -2.0f, 2.0f)
                lineTo(15.8f, 19.2f)
            }
            path(
                fill = LioraIconSpec.Ink,
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = 1.2f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                softPolygon(
                    listOf(Offset(12f, 15.1f), Offset(15.2f, 19.6f), Offset(8.8f, 19.6f)),
                    cornerRadius = 1.0f,
                )
            }
        }.build()
    }

    /** Corazón sin punta inferior: misma geometría para outline y filled. */
    val Heart: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_heart") {
            moveTo(12f, 6.8f)
            curveTo(10.3f, 3.7f, 3.5f, 4.1f, 3.5f, 9.6f)
            curveTo(3.5f, 14.4f, 9.4f, 19.5f, 12f, 19.5f)
            curveTo(14.6f, 19.5f, 20.5f, 14.4f, 20.5f, 9.6f)
            curveTo(20.5f, 4.1f, 13.7f, 3.7f, 12f, 6.8f)
            close()
        }
    }
    val HeartOutline: ImageVector get() = Heart.outline
    val HeartFilled: ImageVector get() = Heart.filled

    /** Estrella tipo almohada: 10 vértices súper redondeados. */
    val Star: LioraIconPair by lazy {
        val pts = List(10) { i ->
            val angle = (-90.0 + i * 36.0) * (PI / 180.0)
            val radius = if (i % 2 == 0) 9.1f else 5.05f
            Offset(12f + (radius * cos(angle)).toFloat(), 12.2f + (radius * sin(angle)).toFloat())
        }
        LioraIconSpec.pair("liora_star") {
            softPolygon(pts, cornerRadius = 1.9f)
        }
    }
    val StarOutline: ImageVector get() = Star.outline
    val StarFilled: ImageVector get() = Star.filled

    /** Bote de basura gordito con huecos reales (EvenOdd). */
    val Trash: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_trash") {
            // Asa exterior + hueco (sin solapar con la tapa)
            softRoundRect(8.9f, 2.9f, 15.1f, 7.0f, 1.7f)
            softRoundRect(10.5f, 4.3f, 13.5f, 5.9f, 0.8f)
            // Tapa y cuerpo separados por una rendija
            softRoundRect(4.0f, 8.0f, 20.0f, 9.9f, 0.95f)
            softRoundRect(5.6f, 10.8f, 18.4f, 20.6f, 2.4f)
            // Ranuras caladas dentro del cuerpo
            softRoundRect(8.8f, 12.2f, 10.6f, 18.2f, 0.9f)
            softRoundRect(13.4f, 12.2f, 15.2f, 18.2f, 0.9f)
        }
    }
    val TrashOutline: ImageVector get() = Trash.outline
    val TrashFilled: ImageVector get() = Trash.filled

    /** Plus y Check comparten el mismo rango (5..19). */
    val Plus: ImageVector by lazy {
        LioraIconSpec.stroked("liora_plus", width = LioraIconSpec.STROKE_REGULAR) {
            moveTo(12f, 5.2f); lineTo(12f, 18.8f)
            moveTo(5.2f, 12f); lineTo(18.8f, 12f)
        }
    }

    val Check: ImageVector by lazy {
        LioraIconSpec.stroked("liora_check", width = LioraIconSpec.STROKE_REGULAR) {
            moveTo(5.2f, 12.6f)
            lineTo(9.8f, 17.2f)
            lineTo(18.8f, 7.0f)
        }
    }
}
