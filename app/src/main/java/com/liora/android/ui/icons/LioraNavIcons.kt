package com.liora.android.ui.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Iconos de navegación de Liora (barra inferior, barra superior y drawers).
 * Todos son `ImageVector` construidos con `LioraIconSpec.pair` / `stroked`:
 * una sola geometría `PathNode` compartida entre outline y filled.
 */
object LioraNavIcons {

    // -------------------------------------------------------------------------
    // 1. INICIO — misma casita regordeta, puerta abierta hasta abajo (sin barra)
    // -------------------------------------------------------------------------
    val Home: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_home", outlineWidth = LioraIconSpec.STROKE_BOLD) {
            // Contorno exacto de softPolygon(cornerRadius = 3.0f) abierto en la puerta
            moveTo(9.722f, 5.352f)
            quadTo(12.0f, 3.4f, 14.278f, 5.352f)
            lineTo(18.122f, 8.648f)
            quadTo(20.4f, 10.6f, 20.4f, 13.6f)
            lineTo(20.4f, 17.2f)
            quadTo(20.4f, 20.2f, 17.4f, 20.2f)
            // Pie derecho -> sube por la puerta (cero línea horizontal abajo)
            lineTo(15.8f, 20.2f)
            quadTo(15.0f, 20.2f, 15.0f, 19.4f)
            lineTo(15.0f, 15.6f)
            quadTo(15.0f, 13.9f, 13.3f, 13.9f)
            lineTo(10.7f, 13.9f)
            quadTo(9.0f, 13.9f, 9.0f, 15.6f)
            lineTo(9.0f, 19.4f)
            // Baja -> pie izquierdo -> sube al techo
            quadTo(9.0f, 20.2f, 8.2f, 20.2f)
            lineTo(6.6f, 20.2f)
            quadTo(3.6f, 20.2f, 3.6f, 17.2f)
            lineTo(3.6f, 13.6f)
            quadTo(3.6f, 10.6f, 5.878f, 8.648f)
            close()
        }
    }
    val HomeOutline: ImageVector get() = Home.outline
    val HomeFilled: ImageVector get() = Home.filled

    // -------------------------------------------------------------------------
    // 2. BIBLIOTECA — Líneas normales arriba + rectángulo Outline / Filled
    // -------------------------------------------------------------------------
    val Library: LioraIconPair by lazy {
        val lineWidth = LioraIconSpec.STROKE_REGULAR
        val half = lineWidth / 2f

        val linesNodes = PathBuilder().apply {
            moveTo(8.5f, 4.6f); lineTo(15.5f, 4.6f)
            moveTo(6.5f, 8.2f); lineTo(17.5f, 8.2f)
        }.nodes

        val frontLeft = 3.8f
        val frontTop = 10.8f
        val frontRight = 20.2f
        val frontBottom = 20.2f
        val outerRadius = 3.0f

        // En Outline se mete la mitad del trazo para que el borde exterior
        // coincida exacto con el rectángulo sólido de Filled.
        val outlineRectNodes = PathBuilder().apply {
            softRoundRect(
                left = frontLeft + half,
                top = frontTop + half,
                right = frontRight - half,
                bottom = frontBottom - half,
                radius = (outerRadius - half).coerceAtLeast(0f),
            )
        }.nodes

        val filledRectNodes = PathBuilder().apply {
            softRoundRect(
                left = frontLeft,
                top = frontTop,
                right = frontRight,
                bottom = frontBottom,
                radius = outerRadius,
            )
        }.nodes

        val outline = ImageVector.Builder(
            name = "liora_library_outline",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = linesNodes,
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = lineWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = outlineRectNodes,
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = lineWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

        val filled = ImageVector.Builder(
            name = "liora_library_filled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = linesNodes,
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = lineWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = filledRectNodes,
                fill = LioraIconSpec.Ink,
            )
        }.build()

        LioraIconPair(outline = outline, filled = filled)
    }
    val LibraryOutline: ImageVector get() = Library.outline
    val LibraryFilled: ImageVector get() = Library.filled

    // -------------------------------------------------------------------------
    // 3. EXPLORAR — cuadrícula 2x2 de pastillas
    // -------------------------------------------------------------------------
    val Explore: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_explore", outlineWidth = LioraIconSpec.STROKE_REGULAR) {
            softRoundRect(3.6f, 3.6f, 10.8f, 10.8f, 2.7f)
            softRoundRect(13.2f, 3.6f, 20.4f, 10.8f, 2.7f)
            softRoundRect(3.6f, 13.2f, 10.8f, 20.4f, 2.7f)
            softRoundRect(13.2f, 13.2f, 20.4f, 20.4f, 2.7f)
        }
    }
    val ExploreOutline: ImageVector get() = Explore.outline
    val ExploreFilled: ImageVector get() = Explore.filled

    // -------------------------------------------------------------------------
    // 4. BUSCAR — Outline normal de un solo trazo / Filled sólido con reflejo opcional
    // -------------------------------------------------------------------------
    val Search: LioraIconPair by lazy {
        val outline = LioraIconSpec.stroked("liora_search_outline", width = LioraIconSpec.STROKE_BOLD) {
            // r = 6.9 - (2.25 / 2) = 5.775 -> misma huella exterior exacta que Filled
            circle(cx = 10.5f, cy = 10.5f, radius = 5.78f)
            moveTo(14.59f, 14.59f)
            lineTo(18.91f, 18.91f)
        }

        val filledNodes = PathBuilder().apply {
            // Mismo contorno exterior continuo (aro R = 6.9 + empalmes r = 1.6 + mango 3.4)
            moveTo(13.102f, 16.891f)
            arcTo(6.9f, 6.9f, 0f, true, true, 16.891f, 13.102f)
            arcTo(1.6f, 1.6f, 0f, false, false, 17.241f, 14.837f)
            lineTo(19.702f, 17.298f)
            arcTo(1.7f, 1.7f, 0f, false, true, 17.298f, 19.702f)
            lineTo(14.837f, 17.241f)
            arcTo(1.6f, 1.6f, 0f, false, false, 13.102f, 16.891f)
            close()

            // Descomenta este bloque si el disco sólido liso te parece "paleta":
            // agrega un brillo en media luna (EvenOdd) en la esquina superior izquierda.
            /*
            moveTo(6.177f, 8.927f)
            arcTo(4.6f, 4.6f, 0f, false, true, 8.927f, 6.177f)
            arcTo(0.7f, 0.7f, 0f, false, true, 9.406f, 7.493f)
            arcTo(3.2f, 3.2f, 0f, false, false, 7.493f, 9.406f)
            arcTo(0.7f, 0.7f, 0f, false, true, 6.177f, 8.927f)
            close()
            */
        }.nodes

        val filled = ImageVector.Builder(
            name = "liora_search_filled",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = filledNodes,
                pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
                fill = LioraIconSpec.Ink,
            )
        }.build()

        LioraIconPair(outline = outline, filled = filled)
    }
    val SearchOutline: ImageVector get() = Search.outline
    val SearchFilled: ImageVector get() = Search.filled

    // -------------------------------------------------------------------------
    // 5. RADIO / EN VIVO — punto central + 2 ondas suaves
    // -------------------------------------------------------------------------
    val Radio: ImageVector by lazy {
        ImageVector.Builder(
            name = "liora_radio",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathBuilder().apply {
                    // Onda izquierda (interior + exterior)
                    moveTo(7.8f, 6.6f)
                    arcToRelative(7.4f, 7.4f, 0f, false, false, 0f, 10.8f)
                    moveTo(4.6f, 4.0f)
                    arcToRelative(11.3f, 11.3f, 0f, false, false, 0f, 16.0f)
                    // Onda derecha (interior + exterior)
                    moveTo(16.2f, 6.6f)
                    arcToRelative(7.4f, 7.4f, 0f, false, true, 0f, 10.8f)
                    moveTo(19.4f, 4.0f)
                    arcToRelative(11.3f, 11.3f, 0f, false, true, 0f, 16.0f)
                }.nodes,
                stroke = LioraIconSpec.Ink,
                strokeLineWidth = LioraIconSpec.STROKE_REGULAR,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            addPath(
                pathData = PathBuilder().apply {
                    circle(cx = 12f, cy = 12f, radius = 2.3f)
                }.nodes,
                fill = LioraIconSpec.Ink,
            )
        }.build()
    }

    // -------------------------------------------------------------------------
    // 6. AJUSTES — engrane pillowy de 8 lóbulos con hueco central (EvenOdd)
    // -------------------------------------------------------------------------
    val Settings: LioraIconPair by lazy {
        val teeth = 8
        val pts = List(teeth * 2) { i ->
            val angle = (-90.0 + i * (180.0 / teeth)) * (PI / 180.0)
            val r = if (i % 2 == 0) 9.8f else 7.1f
            Offset(12f + (r * cos(angle)).toFloat(), 12f + (r * sin(angle)).toFloat())
        }
        LioraIconSpec.pair("liora_settings", outlineWidth = LioraIconSpec.STROKE_REGULAR) {
            softPolygon(pts, cornerRadius = 2.6f)
            circle(cx = 12f, cy = 12f, radius = 3.1f)
        }
    }
    val SettingsOutline: ImageVector get() = Settings.outline
    val SettingsFilled: ImageVector get() = Settings.filled

    // -------------------------------------------------------------------------
    // 7. PERFIL / CUENTA
    // -------------------------------------------------------------------------
    val Profile: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_profile", outlineWidth = LioraIconSpec.STROKE_REGULAR) {
            circle(cx = 12f, cy = 8.0f, radius = 3.8f)
            softRoundRect(4.6f, 13.6f, 19.4f, 20.4f, 3.4f)
        }
    }
    val ProfileOutline: ImageVector get() = Profile.outline
    val ProfileFilled: ImageVector get() = Profile.filled

    // -------------------------------------------------------------------------
    // 8. DIRECCIÓN Y CHROME
    // -------------------------------------------------------------------------
    val ChevronLeft: ImageVector by lazy {
        LioraIconSpec.stroked("liora_chevron_left", width = LioraIconSpec.STROKE_BOLD) {
            moveTo(14.8f, 5.6f)
            lineTo(9.1f, 11.3f)
            quadTo(8.4f, 12.0f, 9.1f, 12.7f)
            lineTo(14.8f, 18.4f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        LioraIconSpec.stroked("liora_chevron_right", width = LioraIconSpec.STROKE_BOLD) {
            moveTo(9.2f, 5.6f)
            lineTo(14.9f, 11.3f)
            quadTo(15.6f, 12.0f, 14.9f, 12.7f)
            lineTo(9.2f, 18.4f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        LioraIconSpec.stroked("liora_chevron_down", width = LioraIconSpec.STROKE_BOLD) {
            moveTo(5.6f, 9.2f)
            lineTo(11.3f, 14.9f)
            quadTo(12.0f, 15.6f, 12.7f, 14.9f)
            lineTo(18.4f, 9.2f)
        }
    }

    val Close: ImageVector by lazy {
        LioraIconSpec.stroked("liora_close", width = LioraIconSpec.STROKE_BOLD) {
            moveTo(6.4f, 6.4f); lineTo(17.6f, 17.6f)
            moveTo(17.6f, 6.4f); lineTo(6.4f, 17.6f)
        }
    }

    val MoreHoriz: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_more_horiz", outlineWidth = LioraIconSpec.STROKE_REGULAR) {
            circle(cx = 5.5f, cy = 12.0f, radius = 1.95f)
            circle(cx = 12.0f, cy = 12.0f, radius = 1.95f)
            circle(cx = 18.5f, cy = 12.0f, radius = 1.95f)
        }
    }
    val MoreHorizOutline: ImageVector get() = MoreHoriz.outline
    val MoreHorizFilled: ImageVector get() = MoreHoriz.filled

    val MoreVert: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_more_vert", outlineWidth = LioraIconSpec.STROKE_REGULAR) {
            circle(cx = 12.0f, cy = 5.5f, radius = 1.95f)
            circle(cx = 12.0f, cy = 12.0f, radius = 1.95f)
            circle(cx = 12.0f, cy = 18.5f, radius = 1.95f)
        }
    }
    val MoreVertOutline: ImageVector get() = MoreVert.outline
    val MoreVertFilled: ImageVector get() = MoreVert.filled
}

/**
 * Icono de pestaña con micro-rebote (scale 0.84 -> 1f) al pasar a seleccionado.
 * Usa `ImageVector` + `Icon` y difiere la escala a la fase Draw con `graphicsLayer`.
 */
@Composable
fun LioraNavTabIcon(
    imageVector: ImageVector,
    contentDescription: String,
    tint: Color,
    selected: Boolean,
    size: Dp = 24.dp,
    modifier: Modifier = Modifier,
) {
    val scaleAnim = remember { Animatable(1f) }
    var firstRender by remember { mutableStateOf(true) }

    LaunchedEffect(selected) {
        if (firstRender) {
            firstRender = false
            return@LaunchedEffect
        }
        if (selected) {
            scaleAnim.snapTo(0.84f)
            scaleAnim.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.48f, stiffness = 460f),
            )
        } else {
            scaleAnim.animateTo(1f, tween(120))
        }
    }

    Icon(
        imageVector = imageVector,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier
            .size(size)
            .semantics { this.contentDescription = contentDescription }
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            },
    )
}