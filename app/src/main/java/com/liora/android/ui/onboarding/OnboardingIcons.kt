package com.liora.android.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liora.android.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val SOFT_ICON_VIEWPORT = 24f

@Immutable
internal data class SoftIconLayer(
    val path: Path,
    val style: DrawStyle = Fill,
    val alpha: Float = 1f,
)

@Immutable
internal class SoftIconSpec(
    val name: String,
    val layers: List<SoftIconLayer>,
)

/**
 * Constructores geométricos de Liora Soft Icons (lienzo 24f × 24f).
 * Todo usa quadraticTo, extremos redondeados y protección contra NaN.
 */
internal object LioraSoftShapes {

    fun softPolygon(points: List<Offset>, radius: Float): Path {
        val path = Path()
        val count = points.size
        if (count < 3) return path

        for (i in 0 until count) {
            val prev = points[(i - 1 + count) % count]
            val curr = points[i]
            val next = points[(i + 1) % count]

            val v1x = prev.x - curr.x
            val v1y = prev.y - curr.y
            val v2x = next.x - curr.x
            val v2y = next.y - curr.y

            val len1 = hypot(v1x, v1y).coerceAtLeast(0.0001f)
            val len2 = hypot(v2x, v2y).coerceAtLeast(0.0001f)
            val trim = min(radius, min(len1, len2) * 0.48f).coerceAtLeast(0f)

            val pInX = curr.x + (v1x / len1) * trim
            val pInY = curr.y + (v1y / len1) * trim
            val pOutX = curr.x + (v2x / len2) * trim
            val pOutY = curr.y + (v2y / len2) * trim

            if (i == 0) path.moveTo(pInX, pInY) else path.lineTo(pInX, pInY)
            path.quadraticTo(curr.x, curr.y, pOutX, pOutY)
        }
        path.close()
        return path
    }

    fun softOpenPolyline(points: List<Offset>, radius: Float): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].x, points[0].y)
        if (points.size == 1) return path

        for (i in 1 until points.lastIndex) {
            val prev = points[i - 1]
            val curr = points[i]
            val next = points[i + 1]

            val v1x = prev.x - curr.x
            val v1y = prev.y - curr.y
            val v2x = next.x - curr.x
            val v2y = next.y - curr.y

            val len1 = hypot(v1x, v1y).coerceAtLeast(0.0001f)
            val len2 = hypot(v2x, v2y).coerceAtLeast(0.0001f)
            val trim = min(radius, min(len1, len2) * 0.48f).coerceAtLeast(0f)

            path.lineTo(curr.x + (v1x / len1) * trim, curr.y + (v1y / len1) * trim)
            path.quadraticTo(
                curr.x,
                curr.y,
                curr.x + (v2x / len2) * trim,
                curr.y + (v2y / len2) * trim,
            )
        }
        val last = points.last()
        path.lineTo(last.x, last.y)
        return path
    }

    fun softRoundRect(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        radius: Float,
    ): Path = Path().apply {
        addRoundRect(
            RoundRect(
                rect = Rect(left, top, right, bottom),
                cornerRadius = CornerRadius(radius, radius),
            ),
        )
    }

    fun roundStroke(width: Float): Stroke = Stroke(
        width = width,
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
    )

    fun pointOnCircle(cx: Float, cy: Float, radius: Float, degrees: Float): Offset {
        val rad = degrees * (PI / 180.0)
        return Offset(
            x = cx + radius * cos(rad).toFloat(),
            y = cy + radius * sin(rad).toFloat(),
        )
    }

    val DisabledSlashPath: Path by lazy {
        Path().apply {
            moveTo(4.2f, 4.2f)
            lineTo(19.8f, 19.8f)
        }
    }

    val DisabledSlashStroke: Stroke by lazy { roundStroke(2.15f) }
}

/**
 * Iconos del onboarding de Liora alineados al significado real de cada opción.
 * Conserva ic_note_black y los logos de proveedores sin modificar.
 */
internal object OnboardingIcons {

    // Conservados sin cambios
    val WelcomeLogo: Int = R.drawable.ic_note_black
    val YtMusic: Int = R.drawable.ic_youtube_music
    val Spotify: Int = R.drawable.ic_spotify
    val Tidal: Int = R.drawable.ic_tidal

    // YT Music · Iniciar sesión: flecha entrando en un marco de acceso redondeado
    val SignIn: SoftIconSpec by lazy {
        val door = LioraSoftShapes.softOpenPolyline(
            points = listOf(
                Offset(11.8f, 4.1f),
                Offset(19.0f, 4.1f),
                Offset(19.0f, 19.9f),
                Offset(11.8f, 19.9f),
            ),
            radius = 3.4f,
        )
        val shaft = Path().apply {
            moveTo(4.6f, 12.0f)
            lineTo(14.3f, 12.0f)
        }
        val arrowHead = LioraSoftShapes.softOpenPolyline(
            points = listOf(
                Offset(10.8f, 8.4f),
                Offset(14.6f, 12.0f),
                Offset(10.8f, 15.6f),
            ),
            radius = 1.5f,
        )
        val stroke = LioraSoftShapes.roundStroke(2.15f)
        SoftIconSpec(
            name = "SignIn",
            layers = listOf(
                SoftIconLayer(door, style = stroke, alpha = 0.52f),
                SoftIconLayer(shaft, style = stroke, alpha = 1f),
                SoftIconLayer(arrowHead, style = stroke, alpha = 1f),
            ),
        )
    }

    // YT Music · Cambiar cuenta: dos siluetas suaves separadas con calado real (Difference)
    val SwitchAccount: SoftIconSpec by lazy {
        val frontHead = Path().apply {
            addOval(Rect(6.05f, 6.05f, 11.95f, 11.95f))
        }
        val frontBody = LioraSoftShapes.softRoundRect(
            left = 3.6f,
            top = 13.3f,
            right = 14.4f,
            bottom = 19.7f,
            radius = 3.2f,
        )

        val rearHeadRaw = Path().apply {
            addOval(Rect(13.5f, 4.8f, 18.7f, 10.0f))
        }
        val rearBodyRaw = LioraSoftShapes.softRoundRect(
            left = 11.7f,
            top = 11.4f,
            right = 20.4f,
            bottom = 17.6f,
            radius = 3.05f,
        )
        val rearCombined = Path.combine(PathOperation.Union, rearHeadRaw, rearBodyRaw)

        // Margen de recorte alrededor de la persona frontal para evitar doble mezcla
        val frontHeadCut = Path().apply {
            addOval(Rect(4.8f, 4.8f, 13.2f, 13.2f))
        }
        val frontBodyCut = LioraSoftShapes.softRoundRect(
            left = 2.2f,
            top = 11.9f,
            right = 15.8f,
            bottom = 21.1f,
            radius = 4.6f,
        )
        val frontCut = Path.combine(PathOperation.Union, frontHeadCut, frontBodyCut)
        val rearVisible = Path.combine(PathOperation.Difference, rearCombined, frontCut)

        SoftIconSpec(
            name = "SwitchAccount",
            layers = listOf(
                SoftIconLayer(rearVisible, style = Fill, alpha = 0.48f),
                SoftIconLayer(frontHead, style = Fill, alpha = 1f),
                SoftIconLayer(frontBody, style = Fill, alpha = 1f),
            ),
        )
    }

    // YT Music · Omitir por ahora: flecha suave hacia adelante
    val SkipStep: SoftIconSpec by lazy {
        val shaft = Path().apply {
            moveTo(5.2f, 12.0f)
            lineTo(18.0f, 12.0f)
        }
        val head = LioraSoftShapes.softOpenPolyline(
            points = listOf(
                Offset(13.2f, 6.6f),
                Offset(18.6f, 12.0f),
                Offset(13.2f, 17.4f),
            ),
            radius = 2.0f,
        )
        val stroke = LioraSoftShapes.roundStroke(2.25f)
        SoftIconSpec(
            name = "SkipStep",
            layers = listOf(
                SoftIconLayer(shaft, style = stroke, alpha = 0.52f),
                SoftIconLayer(head, style = stroke, alpha = 1f),
            ),
        )
    }

    // Música del teléfono: cuerpo de teléfono redondeado + nota musical interior
    val LocalMusic: SoftIconSpec by lazy {
        val phoneOutline = LioraSoftShapes.softRoundRect(
            left = 5.6f,
            top = 3.3f,
            right = 18.4f,
            bottom = 20.7f,
            radius = 3.3f,
        )
        val homeBar = LioraSoftShapes.softRoundRect(
            left = 9.8f,
            top = 16.9f,
            right = 14.2f,
            bottom = 18.2f,
            radius = 0.65f,
        )
        val noteHead = Path().apply {
            addOval(Rect(8.2f, 11.7f, 12.0f, 14.7f))
        }
        val noteStemAndFlag = Path().apply {
            moveTo(11.15f, 13.1f)
            lineTo(11.15f, 7.1f)
            quadraticTo(13.6f, 7.3f, 14.8f, 9.2f)
        }
        SoftIconSpec(
            name = "LocalMusic",
            layers = listOf(
                SoftIconLayer(phoneOutline, style = LioraSoftShapes.roundStroke(2.05f), alpha = 0.58f),
                SoftIconLayer(homeBar, style = Fill, alpha = 0.45f),
                SoftIconLayer(noteHead, style = Fill, alpha = 1f),
                SoftIconLayer(noteStemAndFlag, style = LioraSoftShapes.roundStroke(1.95f), alpha = 1f),
            ),
        )
    }

    // Excluir carpetas: carpeta suavizada + insignia circular inferior derecha con signo menos calado
    val ExcludeFolders: SoftIconSpec by lazy {
        val backRaw = LioraSoftShapes.softPolygon(
            points = listOf(
                Offset(3.3f, 5.6f),
                Offset(8.8f, 5.6f),
                Offset(10.5f, 7.8f),
                Offset(18.4f, 7.8f),
                Offset(18.4f, 17.8f),
                Offset(3.3f, 17.8f),
            ),
            radius = 2.1f,
        )
        val frontRaw = LioraSoftShapes.softPolygon(
            points = listOf(
                Offset(3.2f, 8.9f),
                Offset(19.0f, 8.9f),
                Offset(19.0f, 18.2f),
                Offset(3.2f, 18.2f),
            ),
            radius = 2.4f,
        )

        val badgeCutout = Path().apply {
            addOval(Rect(12.0f, 11.0f, 22.4f, 21.4f))
        }
        val frontVisible = Path.combine(PathOperation.Difference, frontRaw, badgeCutout)
        val backMinusFront = Path.combine(PathOperation.Difference, backRaw, frontRaw)
        val backVisible = Path.combine(PathOperation.Difference, backMinusFront, badgeCutout)

        val badgeCircle = Path().apply {
            addOval(Rect(13.3f, 12.3f, 21.1f, 20.1f))
        }
        val minusBar = LioraSoftShapes.softRoundRect(
            left = 15.1f,
            top = 15.2f,
            right = 19.3f,
            bottom = 17.2f,
            radius = 1.0f,
        )
        val badge = Path.combine(PathOperation.Difference, badgeCircle, minusBar)

        SoftIconSpec(
            name = "ExcludeFolders",
            layers = listOf(
                SoftIconLayer(backVisible, style = Fill, alpha = 0.48f),
                SoftIconLayer(frontVisible, style = Fill, alpha = 0.92f),
                SoftIconLayer(badge, style = Fill, alpha = 1f),
            ),
        )
    }

    // Importar · pregunta inicial: bandeja redondeada con cuna semicircular + flecha regordeta entrando
    val ImportPrompt: SoftIconSpec by lazy {
        val tray = Path().apply {
            moveTo(5.6f, 11.4f)
            lineTo(6.8f, 11.4f)
            // Labio interior izquierdo
            arcTo(
                rect = Rect(5.6f, 11.4f, 8.0f, 13.8f),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            // Cuna semicircular central (espacio holgado para la flecha)
            arcTo(
                rect = Rect(8.0f, 8.6f, 16.0f, 16.6f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = -180f,
                forceMoveTo = false,
            )
            // Labio interior derecho
            arcTo(
                rect = Rect(16.0f, 11.4f, 18.4f, 13.8f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(18.4f, 11.4f)
            // Esquina superior derecha
            arcTo(
                rect = Rect(16.2f, 11.4f, 20.6f, 15.8f),
                startAngleDegrees = -90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(20.6f, 16.4f)
            // Esquina inferior derecha
            arcTo(
                rect = Rect(13.4f, 12.8f, 20.6f, 20.0f),
                startAngleDegrees = 0f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(7.0f, 20.0f)
            // Esquina inferior izquierda
            arcTo(
                rect = Rect(3.4f, 12.8f, 10.6f, 20.0f),
                startAngleDegrees = 90f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            lineTo(3.4f, 13.6f)
            // Esquina superior izquierda
            arcTo(
                rect = Rect(3.4f, 11.4f, 7.8f, 15.8f),
                startAngleDegrees = 180f,
                sweepAngleDegrees = 90f,
                forceMoveTo = false,
            )
            close()
        }

        // Flecha en un solo path cerrado (sin costuras ni doble opacidad si disabled = true)
        val arrow = LioraSoftShapes.softPolygon(
            points = listOf(
                Offset(10.6f, 3.9f),
                Offset(13.4f, 3.9f),
                Offset(13.4f, 9.0f),
                Offset(16.4f, 9.0f),
                Offset(12.0f, 14.8f),
                Offset(7.6f, 9.0f),
                Offset(10.6f, 9.0f),
            ),
            radius = 1.34f,
        )

        SoftIconSpec(
            name = "ImportPrompt",
            layers = listOf(
                SoftIconLayer(tray, style = Fill, alpha = 0.48f),
                SoftIconLayer(arrow, style = Fill, alpha = 1f),
            ),
        )
    }

    // Importar · plataformas: cuadrícula 2×2 de squircles suaves
    val ImportPlatforms: SoftIconSpec by lazy {
        val topLeft = LioraSoftShapes.softRoundRect(3.8f, 3.8f, 11.0f, 11.0f, 2.4f)
        val topRight = LioraSoftShapes.softRoundRect(13.0f, 3.8f, 20.2f, 11.0f, 2.4f)
        val bottomLeft = LioraSoftShapes.softRoundRect(3.8f, 13.0f, 11.0f, 20.2f, 2.4f)
        val bottomRight = LioraSoftShapes.softRoundRect(13.0f, 13.0f, 20.2f, 20.2f, 2.4f)
        SoftIconSpec(
            name = "ImportPlatforms",
            layers = listOf(
                SoftIconLayer(topRight, style = Fill, alpha = 0.44f),
                SoftIconLayer(bottomLeft, style = Fill, alpha = 0.44f),
                SoftIconLayer(bottomRight, style = Fill, alpha = 0.76f),
                SoftIconLayer(topLeft, style = Fill, alpha = 1f),
            ),
        )
    }

    // Importar desde .csv: hoja ancha con fila de encabezado + 2 columnas caladas
    val ImportCsv: SoftIconSpec by lazy {
        val sheet = LioraSoftShapes.softRoundRect(
            left = 3.8f,
            top = 4.0f,
            right = 20.2f,
            bottom = 20.0f,
            radius = 3.4f,
        )
        val header = LioraSoftShapes.softRoundRect(6.4f, 6.8f, 17.6f, 9.0f, 1.1f)
        val r2c1 = LioraSoftShapes.softRoundRect(6.4f, 10.9f, 11.1f, 13.1f, 1.1f)
        val r2c2 = LioraSoftShapes.softRoundRect(12.9f, 10.9f, 17.6f, 13.1f, 1.1f)
        val r3c1 = LioraSoftShapes.softRoundRect(6.4f, 15.0f, 11.1f, 17.2f, 1.1f)
        val r3c2 = LioraSoftShapes.softRoundRect(12.9f, 15.0f, 17.6f, 17.2f, 1.1f)

        val cells = listOf(header, r2c1, r2c2, r3c1, r3c2).reduce { acc, next ->
            Path.combine(PathOperation.Union, acc, next)
        }
        val tableSheet = Path.combine(PathOperation.Difference, sheet, cells)

        SoftIconSpec(
            name = "ImportCsv",
            layers = listOf(
                SoftIconLayer(tableSheet, style = Fill, alpha = 1f),
            ),
        )
    }

    // Restaurar respaldo: flecha circular en sentido antihorario + manecillas de reloj
    val RestoreBackup: SoftIconSpec by lazy {
        val arcOval = Rect(5.0f, 4.8f, 19.4f, 19.2f)
        val arc = Path().apply {
            addArc(arcOval, startAngleDegrees = 225f, sweepAngleDegrees = 285f)
        }
        val tip = LioraSoftShapes.pointOnCircle(12.2f, 12.0f, 7.2f, 225f)
        val head = LioraSoftShapes.softOpenPolyline(
            points = listOf(
                Offset(tip.x, tip.y - 2.7f),
                tip,
                Offset(tip.x + 2.7f, tip.y),
            ),
            radius = 0.85f,
        )
        val hands = LioraSoftShapes.softOpenPolyline(
            points = listOf(
                Offset(12.2f, 8.6f),
                Offset(12.2f, 12.2f),
                Offset(14.9f, 13.9f),
            ),
            radius = 0.9f,
        )
        val stroke = LioraSoftShapes.roundStroke(2.15f)
        SoftIconSpec(
            name = "RestoreBackup",
            layers = listOf(
                SoftIconLayer(hands, style = LioraSoftShapes.roundStroke(2.05f), alpha = 0.58f),
                SoftIconLayer(arc, style = stroke, alpha = 1f),
                SoftIconLayer(head, style = stroke, alpha = 1f),
            ),
        )
    }

    // Final "Todo listo": palomita suave redondeada
    val Check: SoftIconSpec by lazy {
        val tick = LioraSoftShapes.softOpenPolyline(
            points = listOf(
                Offset(5.4f, 12.6f),
                Offset(9.8f, 17.0f),
                Offset(18.6f, 7.6f),
            ),
            radius = 1.6f,
        )
        SoftIconSpec(
            name = "Check",
            layers = listOf(
                SoftIconLayer(tick, style = LioraSoftShapes.roundStroke(2.35f), alpha = 1f),
            ),
        )
    }

    // Tarjeta final del tutorial ("Empezar a escuchar"): Play sólido centrado ópticamente
    val PlayTutorial: SoftIconSpec by lazy {
        val play = LioraSoftShapes.softPolygon(
            points = listOf(
                Offset(7.8f, 4.1f),
                Offset(7.8f, 19.9f),
                Offset(21.2f, 12.0f),
            ),
            radius = 3.5f,
        )
        SoftIconSpec(
            name = "PlayTutorial",
            layers = listOf(
                SoftIconLayer(play, style = Fill, alpha = 1f),
            ),
        )
    }

    val allSoftIcons: List<SoftIconSpec> by lazy {
        listOf(
            SignIn,
            SwitchAccount,
            SkipStep,
            LocalMusic,
            ExcludeFolders,
            ImportPrompt,
            ImportPlatforms,
            ImportCsv,
            RestoreBackup,
            Check,
            PlayTutorial,
        )
    }
}

/**
 * Renderiza cualquier [SoftIconSpec] en proporción 1:1 con un único [tint] dinámico.
 * Si [disabled] es true, atenúa a 0.55f y traza la diagonal redondeada.
 */
@Composable
internal fun OnboardingSoftIcon(
    icon: SoftIconSpec,
    tint: Color = Color.White,
    size: Dp = 24.dp,
    disabled: Boolean = false,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val semanticsModifier = if (!contentDescription.isNullOrBlank()) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val uniformScale = min(this.size.width, this.size.height) / SOFT_ICON_VIEWPORT
        val offsetX = (this.size.width - SOFT_ICON_VIEWPORT * uniformScale) * 0.5f
        val offsetY = (this.size.height - SOFT_ICON_VIEWPORT * uniformScale) * 0.5f
        val baseMultiplier = if (disabled) 0.55f else 1f

        translate(left = offsetX, top = offsetY) {
            scale(scaleX = uniformScale, scaleY = uniformScale, pivot = Offset.Zero) {
                icon.layers.forEach { layer ->
                    val effectiveAlpha = (tint.alpha * layer.alpha * baseMultiplier).coerceIn(0f, 1f)
                    drawPath(
                        path = layer.path,
                        color = tint.copy(alpha = effectiveAlpha),
                        style = layer.style,
                    )
                }

                if (disabled) {
                    drawPath(
                        path = LioraSoftShapes.DisabledSlashPath,
                        color = tint,
                        style = LioraSoftShapes.DisabledSlashStroke,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingSoftIconsPreview() {
    val icons = OnboardingIcons.allSoftIcons
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0E0E13))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Liora Soft Icons · Onboarding",
            color = Color(0xFFF5F5F7),
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Spacer(Modifier.height(2.dp))

        icons.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { spec ->
                    SoftIconPreviewCell(
                        spec = spec,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SoftIconPreviewCell(
    spec: SoftIconSpec,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF1A1A20))
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OnboardingSoftIcon(
            icon = spec,
            tint = Color(0xFFF5F5F7),
            size = 24.dp,
            contentDescription = spec.name,
        )

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0xFFE5E5EA)),
            contentAlignment = Alignment.Center,
        ) {
            OnboardingSoftIcon(
                icon = spec,
                tint = Color(0xFF18181A),
                size = 20.dp,
            )
        }

        Text(
            text = spec.name,
            color = Color(0xFFD1D1D6),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}