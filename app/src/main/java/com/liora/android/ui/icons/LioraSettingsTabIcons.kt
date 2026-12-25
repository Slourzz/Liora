package com.liora.android.ui.icons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

private fun vectorIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = LioraIconSpec.SIZE.dp,
        defaultHeight = LioraIconSpec.SIZE.dp,
        viewportWidth = LioraIconSpec.SIZE,
        viewportHeight = LioraIconSpec.SIZE,
    ).apply(block).build()

private fun ImageVector.Builder.fillPath(
    fillType: PathFillType = PathFillType.EvenOdd,
    alpha: Float = 1f,
    block: PathBuilder.() -> Unit,
) {
    addPath(
        pathData = PathBuilder().apply(block).nodes,
        pathFillType = fillType,
        fill = LioraIconSpec.Ink,
        fillAlpha = alpha,
    )
}

private fun ImageVector.Builder.strokePath(
    width: Float = LioraIconSpec.STROKE_REGULAR,
    alpha: Float = 1f,
    block: PathBuilder.() -> Unit,
) {
    addPath(
        pathData = PathBuilder().apply(block).nodes,
        stroke = LioraIconSpec.Ink,
        strokeAlpha = alpha,
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    )
}

private fun containerPair(
    name: String,
    outlineBody: PathBuilder.() -> Unit,
    outlineDetail: PathBuilder.() -> Unit,
    filledCombined: PathBuilder.() -> Unit,
    strokeWidth: Float = LioraIconSpec.STROKE_REGULAR,
): LioraIconPair = LioraIconPair(
    outline = vectorIcon("${name}_outline") {
        strokePath(strokeWidth, block = outlineBody)
        strokePath(strokeWidth, block = outlineDetail)
    },
    filled = vectorIcon("${name}_filled") {
        fillPath(PathFillType.EvenOdd, block = filledCombined)
    },
)

private fun sparklePoints(
    cx: Float,
    cy: Float,
    rOuter: Float,
    rInner: Float,
): List<Offset> = listOf(
    Offset(cx, cy - rOuter),
    Offset(cx + rInner, cy - rInner),
    Offset(cx + rOuter, cy),
    Offset(cx + rInner, cy + rInner),
    Offset(cx, cy + rOuter),
    Offset(cx - rInner, cy + rInner),
    Offset(cx - rOuter, cy),
    Offset(cx - rInner, cy - rInner),
)

private val SpeakerBodyPts = listOf(
    Offset(3.4f, 9.0f),
    Offset(6.4f, 9.0f),
    Offset(11.2f, 5.0f),
    Offset(11.2f, 19.0f),
    Offset(6.4f, 15.0f),
    Offset(3.4f, 15.0f),
)

/**
 * 26 iconos únicos en estilo "Liora Fusion + Soft" para la pestaña Ajustes.
 * Ninguna opción comparte icono con otra (SpotifyLogo se conserva oficial).
 */
object LioraSettingsTabIcons {

    // =========================================================================
    // 1. REPRODUCCIÓN (AUDIO)
    // =========================================================================

    /** Audio Espacial: altavoz redondeado con doble onda */
    val SpatialAudio: LioraIconPair by lazy {
        val waves: PathBuilder.() -> Unit = {
            moveTo(13.455f, 8.675f)
            arcToRelative(5.4f, 5.4f, 0f, false, true, 0f, 6.65f)
            moveTo(16.248f, 6.086f)
            arcToRelative(9.2f, 9.2f, 0f, false, true, 0f, 11.828f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_spatial_audio_outline") {
                strokePath { softPolygon(SpeakerBodyPts, 1.3f) }
                strokePath(block = waves)
            },
            filled = vectorIcon("liora_spatial_audio_filled") {
                fillPath { softPolygon(SpeakerBodyPts, 1.3f) }
                strokePath(block = waves)
            },
        )
    }

    /** AutoMix: dos discos de vinilo superpuestos (con separación limpia) */
    val AutoMix: LioraIconPair by lazy {
        val backCrescent: PathBuilder.() -> Unit = {
            moveTo(13.21f, 7.40f)
            arcTo(4.9f, 4.9f, 0f, true, true, 13.21f, 16.60f)
            arcTo(6.3f, 6.3f, 0f, false, false, 13.21f, 7.40f)
            close()
        }
        LioraIconPair(
            outline = vectorIcon("liora_automix_outline") {
                strokePath {
                    circle(8.9f, 12.0f, 4.9f)
                    circle(8.9f, 12.0f, 1.6f)
                }
                strokePath(alpha = 0.65f, block = backCrescent)
            },
            filled = vectorIcon("liora_automix_filled") {
                fillPath {
                    circle(8.9f, 12.0f, 4.9f)
                    circle(8.9f, 12.0f, 1.65f)
                }
                fillPath(alpha = 0.50f, block = backCrescent)
            },
        )
    }

    /** Fundido cruzado (Crossfade): dos rampas suaves cruzándose */
    val Crossfade: LioraIconPair by lazy {
        val leftRamp = listOf(
            Offset(3.8f, 7.0f),
            Offset(17.2f, 17.0f),
            Offset(3.8f, 17.0f),
        )
        val rightRamp = listOf(
            Offset(6.8f, 17.0f),
            Offset(20.2f, 7.0f),
            Offset(20.2f, 17.0f),
        )
        LioraIconPair(
            outline = vectorIcon("liora_crossfade_outline") {
                strokePath(width = 1.85f) { softPolygon(leftRamp, 1.8f) }
                strokePath(width = 1.85f, alpha = 0.48f) { softPolygon(rightRamp, 1.8f) }
            },
            filled = vectorIcon("liora_crossfade_filled") {
                fillPath { softPolygon(leftRamp, 1.8f) }
                fillPath(alpha = 0.45f) { softPolygon(rightRamp, 1.8f) }
            },
        )
    }

    /** SmartFade: curva sigmoide de transición + destello suave */
    val SmartFade: LioraIconPair by lazy {
        val fadeCurve: PathBuilder.() -> Unit = {
            moveTo(3.8f, 17.6f)
            curveTo(10.6f, 17.6f, 11.4f, 8.6f, 19.8f, 8.6f)
        }
        val spark = sparklePoints(cx = 8.0f, cy = 7.4f, rOuter = 3.2f, rInner = 1.05f)
        LioraIconPair(
            outline = vectorIcon("liora_smartfade_outline") {
                strokePath(width = 2.0f, block = fadeCurve)
                strokePath(width = 1.45f) { softPolygon(spark, 0.42f) }
            },
            filled = vectorIcon("liora_smartfade_filled") {
                strokePath(width = 2.45f, block = fadeCurve)
                fillPath { softPolygon(spark, 0.45f) }
            },
        )
    }

    /** Omitir silencios: dos barras de audio con punto de silencio saltado por arco */
    val SkipSilence: LioraIconPair by lazy {
        val jumpArrow: PathBuilder.() -> Unit = {
            moveTo(6.2f, 9.4f)
            quadTo(12.0f, 3.0f, 17.8f, 9.4f)
            moveTo(14.75f, 8.87f)
            lineTo(17.8f, 9.4f)
            lineTo(17.57f, 6.31f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_skip_silence_outline") {
                strokePath(width = 1.9f) {
                    softRoundRect(4.0f, 11.2f, 6.4f, 18.8f, 1.2f)
                    softRoundRect(17.6f, 11.2f, 20.0f, 18.8f, 1.2f)
                }
                fillPath { circle(12.0f, 17.0f, 1.1f) }
                strokePath(width = 1.95f, block = jumpArrow)
            },
            filled = vectorIcon("liora_skip_silence_filled") {
                fillPath {
                    softRoundRect(4.0f, 11.2f, 6.4f, 18.8f, 1.2f)
                    softRoundRect(17.6f, 11.2f, 20.0f, 18.8f, 1.2f)
                    circle(12.0f, 17.0f, 1.25f)
                }
                strokePath(width = LioraIconSpec.STROKE_BOLD, block = jumpArrow)
            },
        )
    }

    /** Pausar al volumen 0: altavoz redondeado + dos barras de pausa */
    val VolumeZeroPause: LioraIconPair by lazy {
        val pauseBars: PathBuilder.() -> Unit = {
            moveTo(14.9f, 9.1f); lineTo(14.9f, 14.9f)
            moveTo(18.7f, 9.1f); lineTo(18.7f, 14.9f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_volume_zero_pause_outline") {
                strokePath { softPolygon(SpeakerBodyPts, 1.3f) }
                strokePath(width = LioraIconSpec.STROKE_REGULAR, block = pauseBars)
            },
            filled = vectorIcon("liora_volume_zero_pause_filled") {
                fillPath { softPolygon(SpeakerBodyPts, 1.3f) }
                strokePath(width = LioraIconSpec.STROKE_BOLD, block = pauseBars)
            },
        )
    }

    // =========================================================================
    // 2. EXTENSIONES Y CUENTAS
    // =========================================================================

    /** Extensiones: pieza de rompecabezas redondeada */
    val Extensions: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_extensions", outlineWidth = 1.85f) {
            moveTo(6.8f, 7.2f)
            lineTo(9.5f, 7.2f)
            arcTo(2.0f, 2.0f, 0f, true, true, 11.9f, 7.2f)
            lineTo(14.6f, 7.2f)
            quadTo(16.8f, 7.2f, 16.8f, 9.4f)
            lineTo(16.8f, 12.1f)
            arcTo(2.0f, 2.0f, 0f, true, true, 16.8f, 14.5f)
            lineTo(16.8f, 17.2f)
            quadTo(16.8f, 19.4f, 14.6f, 19.4f)
            lineTo(6.8f, 19.4f)
            quadTo(4.6f, 19.4f, 4.6f, 17.2f)
            lineTo(4.6f, 14.77f)
            arcTo(1.9f, 1.9f, 0f, true, false, 4.6f, 11.83f)
            lineTo(4.6f, 9.4f)
            quadTo(4.6f, 7.2f, 6.8f, 7.2f)
            close()
        }
    }

    /** Spotify y YouTube Music (Cuentas): círculo con cabeza y hombros en arco real */
    val AccountCircle: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_account_circle", outlineWidth = 1.85f) {
            circle(12.0f, 12.0f, 8.8f)
            circle(12.0f, 9.3f, 2.85f)
            moveTo(6.8f, 16.4f)
            curveTo(8.0f, 13.2f, 16.0f, 13.2f, 17.2f, 16.4f)
            arcTo(6.81f, 6.81f, 0f, false, true, 6.8f, 16.4f)
            close()
        }
    }

    // =========================================================================
    // 3. APARIENCIA Y PERSONALIZACIÓN
    // =========================================================================

    /** Estilo Material: paleta de pintor suave */
    val Palette: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_palette", outlineWidth = 1.85f) {
            moveTo(12.0f, 3.6f)
            curveTo(16.6f, 3.6f, 20.4f, 7.2f, 20.4f, 11.4f)
            curveTo(20.4f, 13.4f, 18.8f, 14.3f, 16.9f, 14.3f)
            lineTo(15.6f, 14.3f)
            curveTo(14.1f, 14.3f, 13.4f, 15.2f, 13.9f, 16.7f)
            curveTo(14.6f, 18.7f, 13.8f, 20.4f, 11.8f, 20.4f)
            curveTo(7.1f, 20.4f, 3.6f, 16.7f, 3.6f, 12.0f)
            curveTo(3.6f, 7.3f, 7.2f, 3.6f, 12.0f, 3.6f)
            close()
            circle(8.4f, 8.8f, 1.25f)
            circle(12.8f, 7.4f, 1.25f)
            circle(7.4f, 13.4f, 1.25f)
            circle(16.6f, 10.6f, 1.25f)
        }
    }

    /** Tema Claro: sol redondeado con 8 rayos cortos */
    val Sun: LioraIconPair by lazy {
        val rays: PathBuilder.() -> Unit = {
            moveTo(12.0f, 3.8f); lineTo(12.0f, 5.2f)
            moveTo(12.0f, 18.8f); lineTo(12.0f, 20.2f)
            moveTo(3.8f, 12.0f); lineTo(5.2f, 12.0f)
            moveTo(18.8f, 12.0f); lineTo(20.2f, 12.0f)
            moveTo(6.20f, 6.20f); lineTo(7.19f, 7.19f)
            moveTo(17.80f, 6.20f); lineTo(16.81f, 7.19f)
            moveTo(6.20f, 17.80f); lineTo(7.19f, 16.81f)
            moveTo(17.80f, 17.80f); lineTo(16.81f, 16.81f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_sun_outline") {
                strokePath { circle(12.0f, 12.0f, 3.55f) }
                strokePath(LioraIconSpec.STROKE_BOLD, block = rays)
            },
            filled = vectorIcon("liora_sun_filled") {
                fillPath { circle(12.0f, 12.0f, 4.5f) }
                strokePath(LioraIconSpec.STROKE_BOLD, block = rays)
            },
        )
    }

    /** Estilo Dinámico: destellos dobles suaves de 4 puntas */
    val DynamicStyle: LioraIconPair by lazy {
        val big = sparklePoints(cx = 10.0f, cy = 13.2f, rOuter = 6.2f, rInner = 2.1f)
        val small = sparklePoints(cx = 17.4f, cy = 6.8f, rOuter = 3.0f, rInner = 1.05f)
        LioraIconSpec.pair("liora_dynamic_style", outlineWidth = 1.85f) {
            softPolygon(big, cornerRadius = 0.7f)
            softPolygon(small, cornerRadius = 0.4f)
        }
    }

    /** Tema Oscuro: media luna con arcos circulares exactos y puntas suavizadas + estrella */
    val MoonStars: LioraIconPair by lazy {
        val star = sparklePoints(cx = 17.1f, cy = 6.9f, rOuter = 2.8f, rInner = 1.0f)
        LioraIconSpec.pair("liora_moon_stars", outlineWidth = 1.85f) {
            moveTo(9.09f, 5.02f)
            arcTo(7.8f, 7.8f, 0f, true, false, 18.98f, 14.91f)
            quadTo(19.29f, 13.73f, 18.37f, 14.36f)
            arcTo(6.4f, 6.4f, 0f, false, true, 9.64f, 5.63f)
            quadTo(10.27f, 4.71f, 9.09f, 5.02f)
            close()
            softPolygon(star, cornerRadius = 0.42f)
        }
    }

    /** Tema del Sistema: monitor redondeado con base */
    val Monitor: LioraIconPair by lazy {
        val half = LioraIconSpec.STROKE_REGULAR / 2f
        val stand: PathBuilder.() -> Unit = {
            moveTo(12.0f, 15.8f); lineTo(12.0f, 19.2f)
            moveTo(8.4f, 19.2f); lineTo(15.6f, 19.2f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_monitor_outline") {
                strokePath {
                    softRoundRect(3.6f + half, 4.8f + half, 20.4f - half, 15.6f - half, 2.8f - half)
                }
                strokePath(LioraIconSpec.STROKE_BOLD, block = stand)
            },
            filled = vectorIcon("liora_monitor_filled") {
                fillPath { softRoundRect(3.6f, 4.8f, 20.4f, 15.6f, 2.8f) }
                strokePath(LioraIconSpec.STROKE_BOLD, block = stand)
            },
        )
    }

    /** Liquid Glass: gota suave con reflejo curvo calado (EvenOdd) */
    val LiquidGlass: LioraIconPair by lazy {
        LioraIconSpec.pair("liora_liquid_glass", outlineWidth = 1.9f) {
            moveTo(11.0f, 5.1f)
            quadTo(12.0f, 3.6f, 13.0f, 5.1f)
            lineTo(16.89f, 9.98f)
            arcTo(6.2f, 6.2f, 0f, true, true, 7.11f, 9.98f)
            lineTo(11.0f, 5.1f)
            close()
            // Reflejo en cápsula curva (calado real en Filled)
            moveTo(8.05f, 15.24f)
            arcTo(4.2f, 4.2f, 0f, false, false, 10.56f, 17.75f)
            arcTo(0.75f, 0.75f, 0f, false, false, 11.08f, 16.34f)
            arcTo(2.7f, 2.7f, 0f, false, true, 9.46f, 14.72f)
            arcTo(0.75f, 0.75f, 0f, false, false, 8.05f, 15.24f)
            close()
        }
    }

    /** Fondo Kawarp: tres ondas fluidas en capas (sin marco) */
    val KawarpBackground: LioraIconPair by lazy {
        val waveTop: PathBuilder.() -> Unit = {
            moveTo(4.0f, 7.4f)
            curveTo(8.5f, 3.6f, 15.5f, 11.0f, 20.0f, 7.2f)
        }
        val waveMid: PathBuilder.() -> Unit = {
            moveTo(4.0f, 12.2f)
            curveTo(8.5f, 8.4f, 15.5f, 15.8f, 20.0f, 12.0f)
        }
        val waveBot: PathBuilder.() -> Unit = {
            moveTo(4.0f, 17.0f)
            curveTo(8.5f, 13.2f, 15.5f, 20.6f, 20.0f, 16.8f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_kawarp_outline") {
                strokePath(width = 1.95f, block = waveTop)
                strokePath(width = 1.95f, alpha = 0.65f, block = waveMid)
                strokePath(width = 1.95f, alpha = 0.40f, block = waveBot)
            },
            filled = vectorIcon("liora_kawarp_filled") {
                strokePath(width = 2.45f, block = waveTop)
                strokePath(width = 2.45f, alpha = 0.65f, block = waveMid)
                strokePath(width = 2.45f, alpha = 0.40f, block = waveBot)
            },
        )
    }

    /** Estilo del fondo del reproductor: marco redondeado con sol y colinas */
    val PlayerBackground: LioraIconPair by lazy {
        val hillPts = listOf(
            Offset(6.4f, 16.2f),
            Offset(10.0f, 13.0f),
            Offset(12.2f, 14.8f),
            Offset(14.6f, 11.8f),
            Offset(17.6f, 16.2f),
        )
        LioraIconSpec.pair("liora_player_background", outlineWidth = 1.85f) {
            softRoundRect(3.4f, 5.4f, 20.6f, 18.6f, 3.0f)
            circle(8.4f, 9.8f, 1.35f)
            softPolygon(hillPts, cornerRadius = 1.0f)
        }
    }

    /** Animación de portada: portada frontal + banda peeking detrás sin solape */
    val CoverAnimation: LioraIconPair by lazy {
        val backEdge: PathBuilder.() -> Unit = {
            moveTo(8.6f, 6.6f)
            lineTo(8.6f, 6.4f)
            quadTo(8.6f, 4.2f, 10.8f, 4.2f)
            lineTo(17.6f, 4.2f)
            quadTo(20.0f, 4.2f, 20.0f, 6.6f)
            lineTo(20.0f, 13.4f)
            quadTo(20.0f, 15.6f, 17.8f, 15.6f)
            lineTo(17.2f, 15.6f)
        }
        val backBandFilled: PathBuilder.() -> Unit = {
            moveTo(8.6f, 6.6f)
            quadTo(8.6f, 4.2f, 11.0f, 4.2f)
            lineTo(17.6f, 4.2f)
            quadTo(20.0f, 4.2f, 20.0f, 6.6f)
            lineTo(20.0f, 13.2f)
            quadTo(20.0f, 15.6f, 17.6f, 15.6f)
            lineTo(17.2f, 15.6f)
            lineTo(17.2f, 9.6f)
            quadTo(17.2f, 6.6f, 14.2f, 6.6f)
            close()
        }
        LioraIconPair(
            outline = vectorIcon("liora_cover_animation_outline") {
                strokePath { softRoundRect(3.8f, 8.2f, 15.6f, 20.0f, 2.8f) }
                strokePath(alpha = 0.58f, block = backEdge)
            },
            filled = vectorIcon("liora_cover_animation_filled") {
                fillPath { softRoundRect(3.8f, 8.2f, 15.6f, 20.0f, 2.8f) }
                fillPath(alpha = 0.45f, block = backBandFilled)
            },
        )
    }

    /** Animación y tamaño de las letras: "tT" de dos tamaños sobre la misma base */
    val LyricsStyle: LioraIconPair by lazy {
        val tT: PathBuilder.() -> Unit = {
            // t pequeña (izquierda)
            moveTo(4.2f, 11.4f); lineTo(9.6f, 11.4f)
            moveTo(6.9f, 11.4f); lineTo(6.9f, 18.4f)
            // T grande (derecha)
            moveTo(11.4f, 6.0f); lineTo(19.8f, 6.0f)
            moveTo(15.6f, 6.0f); lineTo(15.6f, 18.4f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_lyrics_style_outline") {
                strokePath(width = LioraIconSpec.STROKE_REGULAR, block = tT)
            },
            filled = vectorIcon("liora_lyrics_style_filled") {
                strokePath(width = 2.45f, block = tT)
            },
        )
    }

    // =========================================================================
    // 4. BIBLIOTECA Y ARCHIVOS LOCALES
    // =========================================================================

    /** Carpetas de música local: carpeta suave con nota musical calada */
    val LocalMusicFolder: LioraIconPair by lazy {
        val folderPts = listOf(
            Offset(3.6f, 5.0f),
            Offset(9.6f, 5.0f),
            Offset(11.6f, 7.2f),
            Offset(20.4f, 7.2f),
            Offset(20.4f, 19.6f),
            Offset(3.6f, 19.6f),
        )
        containerPair(
            name = "liora_local_music_folder",
            outlineBody = { softPolygon(folderPts, 2.0f) },
            outlineDetail = {
                circle(10.8f, 15.2f, 1.45f)
                moveTo(12.25f, 15.2f); lineTo(12.25f, 10.3f)
                quadTo(14.5f, 10.4f, 14.8f, 12.2f)
            },
            filledCombined = {
                softPolygon(folderPts, 2.0f)
                // Nota musical calada (EvenOdd)
                circle(10.7f, 15.2f, 1.85f)
                softRoundRect(11.55f, 9.8f, 13.05f, 15.6f, 0.75f)
                moveTo(12.1f, 9.8f)
                quadTo(15.2f, 10.0f, 15.5f, 12.3f)
                quadTo(15.1f, 13.0f, 14.2f, 12.7f)
                quadTo(14.0f, 11.4f, 12.1f, 11.2f)
                close()
            },
        )
    }

    /** Ignorar pistas cortas: cronómetro minimalista con corte diagonal */
    val IgnoreShortTracks: LioraIconPair by lazy {
        val slash: PathBuilder.() -> Unit = {
            moveTo(5.4f, 6.4f); lineTo(18.6f, 19.6f)
        }
        val crown: PathBuilder.() -> Unit = {
            moveTo(10.0f, 3.8f); lineTo(14.0f, 3.8f)
        }
        LioraIconPair(
            outline = vectorIcon("liora_ignore_short_outline") {
                strokePath(LioraIconSpec.STROKE_BOLD, block = crown)
                strokePath { circle(12.0f, 13.0f, 6.6f) }
                strokePath(LioraIconSpec.STROKE_BOLD, block = slash)
            },
            filled = vectorIcon("liora_ignore_short_filled") {
                strokePath(LioraIconSpec.STROKE_BOLD, block = crown)
                fillPath {
                    // Mitad superior derecha
                    moveTo(8.56f, 7.37f)
                    arcTo(6.6f, 6.6f, 0f, false, true, 17.63f, 16.44f)
                    close()
                    // Mitad inferior izquierda
                    moveTo(15.44f, 18.63f)
                    arcTo(6.6f, 6.6f, 0f, false, true, 6.37f, 9.56f)
                    close()
                }
                strokePath(LioraIconSpec.STROKE_BOLD, block = slash)
            },
        )
    }

    /** Refrescar metadatos y arte de la biblioteca: doble flecha circular */
    val RefreshMetadata: ImageVector by lazy {
        LioraIconSpec.stroked("liora_refresh_metadata", width = LioraIconSpec.STROKE_BOLD) {
            moveTo(5.43f, 10.24f)
            arcToRelative(6.8f, 6.8f, 0f, false, true, 12.96f, -0.57f)
            moveTo(16.03f, 8.57f)
            lineTo(18.39f, 9.67f)
            lineTo(19.49f, 7.31f)
            moveTo(18.57f, 13.76f)
            arcToRelative(6.8f, 6.8f, 0f, false, true, -12.96f, 0.57f)
            moveTo(7.97f, 15.43f)
            lineTo(5.61f, 14.33f)
            lineTo(4.51f, 16.69f)
        }
    }

    /** Limpiar caché y base de datos: cilindro de 3 discos redondeados */
    val Database: LioraIconPair by lazy {
        containerPair(
            name = "liora_database",
            outlineBody = {
                moveTo(4.4f, 6.8f)
                arcToRelative(7.6f, 2.8f, 0f, false, true, 15.2f, 0f)
                lineTo(19.6f, 17.2f)
                arcToRelative(7.6f, 2.8f, 0f, false, true, -15.2f, 0f)
                close()
            },
            outlineDetail = {
                moveTo(4.4f, 6.8f)
                arcToRelative(7.6f, 2.8f, 0f, false, false, 15.2f, 0f)
                moveTo(4.4f, 12.0f)
                arcToRelative(7.6f, 2.8f, 0f, false, false, 15.2f, 0f)
            },
            filledCombined = {
                moveTo(4.4f, 6.8f)
                arcToRelative(7.6f, 2.8f, 0f, false, true, 15.2f, 0f)
                lineTo(19.6f, 17.2f)
                arcToRelative(7.6f, 2.8f, 0f, false, true, -15.2f, 0f)
                close()
                moveTo(6.0f, 9.0f)
                curveTo(8.5f, 10.7f, 15.5f, 10.7f, 18.0f, 9.0f)
                quadTo(18.7f, 9.6f, 18.0f, 10.3f)
                curveTo(15.5f, 12.0f, 8.5f, 12.0f, 6.0f, 10.3f)
                quadTo(5.3f, 9.6f, 6.0f, 9.0f)
                close()
                moveTo(6.0f, 13.5f)
                curveTo(8.5f, 15.2f, 15.5f, 15.2f, 18.0f, 13.5f)
                quadTo(18.7f, 14.1f, 18.0f, 14.8f)
                curveTo(15.5f, 16.5f, 8.5f, 16.5f, 6.0f, 14.8f)
                quadTo(5.3f, 14.1f, 6.0f, 13.5f)
                close()
            },
        )
    }

    // =========================================================================
    // 5. ACERCA DE
    // =========================================================================

    /** Información y versión de Liora */
    val InfoSquare: LioraIconPair by lazy {
        val half = LioraIconSpec.STROKE_REGULAR / 2f
        LioraIconPair(
            outline = vectorIcon("liora_info_square_outline") {
                strokePath {
                    softRoundRect(3.8f + half, 3.8f + half, 20.2f - half, 20.2f - half, 4.2f - half)
                }
                fillPath { circle(12.0f, 8.2f, 1.2f) }
                strokePath(LioraIconSpec.STROKE_BOLD) {
                    moveTo(12.0f, 11.6f); lineTo(12.0f, 16.0f)
                }
            },
            filled = vectorIcon("liora_info_square_filled") {
                fillPath {
                    softRoundRect(3.8f, 3.8f, 20.2f, 20.2f, 4.2f)
                    circle(12.0f, 8.2f, 1.25f)
                    softRoundRect(10.9f, 11.0f, 13.1f, 16.6f, 1.1f)
                }
            },
        )
    }

    /** Licencias de código abierto */
    val FileText: LioraIconPair by lazy {
        val half = LioraIconSpec.STROKE_REGULAR / 2f
        containerPair(
            name = "liora_file_text",
            outlineBody = {
                softRoundRect(4.8f + half, 3.6f + half, 19.2f - half, 20.4f - half, 3.0f - half)
            },
            outlineDetail = {
                moveTo(8.5f, 8.85f); lineTo(15.5f, 8.85f)
                moveTo(8.5f, 12.25f); lineTo(15.5f, 12.25f)
                moveTo(8.5f, 15.65f); lineTo(12.6f, 15.65f)
            },
            filledCombined = {
                softRoundRect(4.8f, 3.6f, 19.2f, 20.4f, 3.0f)
                softRoundRect(8.2f, 8.0f, 15.8f, 9.7f, 0.85f)
                softRoundRect(8.2f, 11.4f, 15.8f, 13.1f, 0.85f)
                softRoundRect(8.2f, 14.8f, 13.0f, 16.5f, 0.85f)
            },
        )
    }

    /** Créditos de los iconos: trío de formas geométricas suaves (triángulo, cuadrado, círculo) */
    val IconCredits: LioraIconPair by lazy {
        val tri = listOf(
            Offset(12.0f, 3.8f),
            Offset(15.8f, 10.2f),
            Offset(8.2f, 10.2f),
        )
        LioraIconSpec.pair("liora_icon_credits", outlineWidth = 1.85f) {
            softPolygon(tri, cornerRadius = 1.4f)
            softRoundRect(4.2f, 13.0f, 10.6f, 19.4f, 1.9f)
            circle(16.6f, 16.2f, 3.2f)
        }
    }

    /** Repositorio de código */
    val CodeSquare: LioraIconPair by lazy {
        val half = LioraIconSpec.STROKE_REGULAR / 2f
        val leftChevron = listOf(
            Offset(9.16f, 8.44f),
            Offset(6.10f, 12.0f),
            Offset(9.16f, 15.56f),
            Offset(10.44f, 14.44f),
            Offset(8.30f, 12.0f),
            Offset(10.44f, 9.56f),
        )
        val rightChevron = leftChevron.map { Offset(24f - it.x, it.y) }
        containerPair(
            name = "liora_code_square",
            outlineBody = {
                softRoundRect(3.8f + half, 3.8f + half, 20.2f - half, 20.2f - half, 4.2f - half)
            },
            outlineDetail = {
                moveTo(9.8f, 9.0f); lineTo(7.2f, 12.0f); lineTo(9.8f, 15.0f)
                moveTo(14.2f, 9.0f); lineTo(16.8f, 12.0f); lineTo(14.2f, 15.0f)
            },
            filledCombined = {
                softRoundRect(3.8f, 3.8f, 20.2f, 20.2f, 4.2f)
                softPolygon(leftChevron, cornerRadius = 0.76f)
                softPolygon(rightChevron, cornerRadius = 0.76f)
            },
        )
    }
}

