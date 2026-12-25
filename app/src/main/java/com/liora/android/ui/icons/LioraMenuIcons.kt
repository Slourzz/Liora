package com.liora.android.ui.icons

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.unit.dp

/**
 * Iconos de menús contextuales y acciones bajo el sistema "Liora Soft Icons":
 * - Lienzo 24x24 con margen de seguridad y centrado óptico.
 * - Cero puntas agudas: `softPolygon`, `softRoundRect`, `quadTo` y `StrokeCap/Join.Round`.
 * - Calados reales con `PathFillType.EvenOdd` (sin `BlendMode.Clear` ni `Offscreen`).
 * - Definiciones `by lazy` con un único tinte dinámico (`LioraIconSpec.Ink`).
 */
object LioraMenuIcons {

    private inline fun vector(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = LioraIconSpec.SIZE.dp,
        defaultHeight = LioraIconSpec.SIZE.dp,
        viewportWidth = LioraIconSpec.SIZE,
        viewportHeight = LioraIconSpec.SIZE,
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        width: Float = 2.05f,
        alpha: Float = 1f,
        block: PathBuilder.() -> Unit,
    ) {
        addPath(
            pathData = PathBuilder().apply(block).nodes,
            pathFillType = PathFillType.NonZero,
            stroke = LioraIconSpec.Ink,
            strokeAlpha = alpha,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }

    private fun ImageVector.Builder.fillPath(
        fillType: PathFillType = PathFillType.NonZero,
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

    /** Reproducir a continuación (triángulo suave arriba + 3 barras). */
    val PlayNext: ImageVector by lazy {
        vector("liora_menu_play_next") {
            fillPath {
                softPolygon(
                    points = listOf(
                        Offset(3.5f, 4.25f),
                        Offset(8.3f, 7.0f),
                        Offset(3.5f, 9.75f),
                    ),
                    cornerRadius = 1.15f,
                )
            }
            strokePath(width = 2.05f) {
                moveTo(11.3f, 7.0f); lineTo(20.0f, 7.0f)
                moveTo(4.0f, 12.0f); lineTo(20.0f, 12.0f)
                moveTo(4.0f, 17.0f); lineTo(20.0f, 17.0f)
            }
        }
    }

    /** Agregar a la cola (2 barras + triángulo suave abajo). */
    val AddToQueue: ImageVector by lazy {
        vector("liora_menu_add_to_queue") {
            strokePath(width = 2.05f) {
                moveTo(4.0f, 7.0f); lineTo(20.0f, 7.0f)
                moveTo(4.0f, 12.0f); lineTo(20.0f, 12.0f)
                moveTo(11.3f, 17.0f); lineTo(20.0f, 17.0f)
            }
            fillPath {
                softPolygon(
                    points = listOf(
                        Offset(3.5f, 14.25f),
                        Offset(8.3f, 17.0f),
                        Offset(3.5f, 19.75f),
                    ),
                    cornerRadius = 1.15f,
                )
            }
        }
    }

    /** Agregar a playlist (3 barras redondeadas + signo `+`). */
    val PlaylistAdd: ImageVector by lazy {
        vector("liora_menu_playlist_add") {
            strokePath(width = 2.0f) {
                moveTo(4.0f, 6.5f); lineTo(19.6f, 6.5f)
                moveTo(4.0f, 11.8f); lineTo(12.4f, 11.8f)
                moveTo(4.0f, 17.1f); lineTo(10.0f, 17.1f)
                // Signo "+" abajo a la derecha
                moveTo(13.9f, 16.6f); lineTo(19.9f, 16.6f)
                moveTo(16.9f, 13.6f); lineTo(16.9f, 19.6f)
            }
        }
    }

    /** Descargar (flecha vertical suave + bandeja redondeada). */
    val Download: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_download", width = 2.1f) {
            moveTo(12.0f, 4.4f); lineTo(12.0f, 14.3f)
            moveTo(7.6f, 10.3f); lineTo(12.0f, 14.6f); lineTo(16.4f, 10.3f)
            // Bandeja en U con esquinas suaves
            moveTo(4.4f, 14.8f)
            lineTo(4.4f, 16.6f)
            quadTo(4.4f, 19.6f, 7.4f, 19.6f)
            lineTo(16.6f, 19.6f)
            quadTo(19.6f, 19.6f, 19.6f, 16.6f)
            lineTo(19.6f, 14.8f)
        }
    }

    /** Álbum / vinilo (aro exterior, eje central y brillo de surco con opacidad). */
    val Album: ImageVector by lazy {
        vector("liora_menu_album") {
            strokePath(width = 2.05f) {
                circle(cx = 12.0f, cy = 12.0f, radius = 8.4f)
            }
            strokePath(width = 1.95f) {
                circle(cx = 12.0f, cy = 12.0f, radius = 2.65f)
            }
            strokePath(width = 1.75f, alpha = 0.44f) {
                moveTo(6.78f, 10.60f)
                arcTo(5.4f, 5.4f, 0f, false, true, 10.15f, 6.93f)
                moveTo(17.22f, 13.40f)
                arcTo(5.4f, 5.4f, 0f, false, true, 13.85f, 17.07f)
            }
        }
    }

    /** Artista / persona (cabeza circular + hombros redondeados sin esquinas). */
    val Person: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_person", width = 2.05f) {
            circle(cx = 12.0f, cy = 7.2f, radius = 3.2f)
            moveTo(12.0f, 19.7f)
            lineTo(7.5f, 19.7f)
            quadTo(4.6f, 19.7f, 4.9f, 17.1f)
            curveTo(5.3f, 14.9f, 8.2f, 14.5f, 12.0f, 14.5f)
            curveTo(15.8f, 14.5f, 18.7f, 14.9f, 19.1f, 17.1f)
            quadTo(19.4f, 19.7f, 16.5f, 19.7f)
            close()
        }
    }

    /** Nota musical (cabeza ovalada rellena + mástil y corchete suaves). */
    val MusicNote: ImageVector by lazy {
        vector("liora_menu_music_note") {
            fillPath {
                moveTo(13.0f, 15.8f)
                curveTo(13.0f, 17.6f, 11.3f, 19.1f, 9.2f, 19.3f)
                curveTo(7.1f, 19.5f, 5.7f, 18.2f, 5.9f, 16.4f)
                curveTo(6.1f, 14.6f, 7.8f, 13.3f, 9.9f, 13.2f)
                curveTo(11.6f, 13.1f, 13.0f, 14.2f, 13.0f, 15.8f)
                close()
            }
            strokePath(width = 2.2f) {
                moveTo(12.2f, 15.8f)
                lineTo(12.2f, 6.4f)
                quadTo(12.2f, 4.9f, 13.7f, 5.2f)
                curveTo(15.6f, 5.6f, 17.2f, 6.7f, 18.0f, 8.5f)
            }
        }
    }

    /** Video (marco redondeado + triángulo Play suavizado y centrado ópticamente). */
    val Video: ImageVector by lazy {
        vector("liora_menu_video") {
            strokePath(width = 2.05f) {
                softRoundRect(left = 3.6f, top = 5.4f, right = 20.4f, bottom = 18.6f, radius = 3.8f)
            }
            fillPath {
                softPolygon(
                    points = listOf(
                        Offset(10.3f, 9.1f),
                        Offset(15.0f, 12.0f),
                        Offset(10.3f, 14.9f),
                    ),
                    cornerRadius = 1.0f,
                )
            }
        }
    }

    /** Información (círculo + `i` redondeada). */
    val Info: ImageVector by lazy {
        vector("liora_menu_info") {
            strokePath(width = 2.05f) {
                circle(cx = 12.0f, cy = 12.0f, radius = 8.4f)
                moveTo(12.0f, 11.8f); lineTo(12.0f, 16.0f)
            }
            fillPath {
                circle(cx = 12.0f, cy = 7.8f, radius = 1.2f)
            }
        }
    }

    /** Temporizador de sueño (luna creciente con puntas suavizadas). */
    val Bedtime: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_bedtime", width = 2.05f) {
            moveTo(14.4f, 4.8f)
            arcTo(7.8f, 7.8f, 0f, true, false, 19.2f, 15.1f)
            curveTo(12.8f, 16.0f, 8.4f, 10.2f, 14.4f, 4.8f)
            close()
        }
    }

    /** Subtítulos (tarjeta suave + dos líneas escalonadas de texto). */
    val Subtitles: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_subtitles", width = 2.0f) {
            softRoundRect(left = 3.6f, top = 5.6f, right = 20.4f, bottom = 18.4f, radius = 3.6f)
            moveTo(7.5f, 10.2f); lineTo(10.9f, 10.2f)
            moveTo(14.5f, 10.2f); lineTo(16.5f, 10.2f)
            moveTo(7.5f, 13.8f); lineTo(9.5f, 13.8f)
            moveTo(13.1f, 13.8f); lineTo(16.5f, 13.8f)
        }
    }

    /** Traducción (glifo suave superior izquierdo + `A` redondeada inferior derecha). */
    val Translate: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_translate", width = 1.95f) {
            moveTo(4.0f, 7.6f); lineTo(12.6f, 7.6f)
            moveTo(8.3f, 4.8f); lineTo(8.3f, 7.6f)
            moveTo(10.8f, 7.6f)
            curveTo(10.4f, 10.8f, 8.2f, 13.5f, 4.6f, 15.0f)
            moveTo(6.3f, 10.4f)
            curveTo(7.3f, 12.1f, 8.8f, 13.6f, 10.8f, 14.6f)
            // "A" suave
            moveTo(12.2f, 19.2f)
            lineTo(15.3f, 11.4f)
            quadTo(15.9f, 9.8f, 16.5f, 11.4f)
            lineTo(19.6f, 19.2f)
            moveTo(13.5f, 16.5f); lineTo(18.3f, 16.5f)
        }
    }

    /** Editar (lápiz diagonal regordete con `softPolygon`). */
    val Edit: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_edit", width = 2.0f) {
            softPolygon(
                points = listOf(
                    Offset(4.4f, 19.6f),
                    Offset(5.5f, 14.6f),
                    Offset(15.2f, 4.9f),
                    Offset(19.1f, 8.8f),
                    Offset(9.4f, 18.5f),
                ),
                cornerRadius = 1.6f,
            )
            moveTo(13.26f, 6.84f); lineTo(17.16f, 10.74f)
        }
    }

    /** Editar nota / compositor (líneas + mini lápiz suave). */
    val EditNote: ImageVector by lazy {
        vector("liora_menu_edit_note") {
            strokePath(width = 2.0f) {
                moveTo(4.0f, 6.8f); lineTo(15.6f, 6.8f)
                moveTo(4.0f, 11.4f); lineTo(14.0f, 11.4f)
                moveTo(4.0f, 16.0f); lineTo(9.8f, 16.0f)
            }
            fillPath {
                softPolygon(
                    points = listOf(
                        Offset(12.2f, 19.6f),
                        Offset(12.8f, 16.9f),
                        Offset(17.5f, 12.2f),
                        Offset(19.8f, 14.5f),
                        Offset(15.1f, 19.2f),
                    ),
                    cornerRadius = 0.85f,
                )
            }
        }
    }

    /** Reloj / recientes (círculo + manecillas con codo suave). */
    val Clock: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_clock", width = 2.05f) {
            circle(cx = 12.0f, cy = 12.0f, radius = 8.4f)
            moveTo(12.0f, 7.6f)
            lineTo(12.0f, 11.7f)
            quadTo(12.0f, 12.5f, 12.7f, 12.9f)
            lineTo(15.5f, 14.6f)
        }
    }

    /** Flecha abajo redondeada. */
    val ArrowDownward: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_arrow_downward", width = 2.0f) {
            moveTo(12.0f, 5.2f); lineTo(12.0f, 18.2f)
            moveTo(6.8f, 13.4f); lineTo(12.0f, 18.6f); lineTo(17.2f, 13.4f)
        }
    }

    /** Flecha arriba redondeada. */
    val ArrowUpward: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_arrow_upward", width = 2.15f) {
            moveTo(12.0f, 18.8f); lineTo(12.0f, 5.8f)
            moveTo(6.8f, 10.6f); lineTo(12.0f, 5.4f); lineTo(17.2f, 10.6f)
        }
    }

    /** Ordenar (3 barras escalonadas suaves). */
    val Sort: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_sort", width = 2.15f) {
            moveTo(4.4f, 7.0f); lineTo(19.6f, 7.0f)
            moveTo(4.4f, 12.0f); lineTo(14.8f, 12.0f)
            moveTo(4.4f, 17.0f); lineTo(10.0f, 17.0f)
        }
    }

    /** Ordenar alfabéticamente (`A` redondeada + flecha abajo). */
    val SortByAlpha: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_sort_by_alpha", width = 2.0f) {
            moveTo(3.6f, 17.4f)
            lineTo(6.3f, 7.8f)
            quadTo(7.0f, 5.8f, 7.7f, 7.8f)
            lineTo(10.4f, 17.4f)
            moveTo(4.7f, 14.2f); lineTo(9.3f, 14.2f)
            moveTo(17.2f, 6.6f); lineTo(17.2f, 17.0f)
            moveTo(14.6f, 14.3f); lineTo(17.2f, 17.2f); lineTo(19.8f, 14.3f)
        }
    }

    /** Intercambiar fuente (doble flecha horizontal suave). */
    val SwapHoriz: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_swap_horiz", width = 2.0f) {
            moveTo(5.2f, 8.6f); lineTo(18.2f, 8.6f)
            moveTo(15.0f, 5.6f); lineTo(18.6f, 8.6f); lineTo(15.0f, 11.6f)
            moveTo(18.8f, 15.4f); lineTo(5.8f, 15.4f)
            moveTo(9.0f, 12.4f); lineTo(5.4f, 15.4f); lineTo(9.0f, 18.4f)
        }
    }

    /** Abrir enlace externo (flecha noreste redondeada). */
    val NorthEast: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_north_east", width = 2.15f) {
            moveTo(6.4f, 17.6f); lineTo(17.4f, 6.6f)
            moveTo(9.8f, 6.4f); lineTo(17.6f, 6.4f); lineTo(17.6f, 14.2f)
        }
    }

    /** Flecha atrás suave. */
    val ArrowBack: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_arrow_back", width = 2.15f) {
            moveTo(19.0f, 12.0f); lineTo(5.8f, 12.0f)
            moveTo(10.6f, 6.8f); lineTo(5.4f, 12.0f); lineTo(10.6f, 17.2f)
        }
    }

    /** Ecualizador / sonando ahora (4 barras verticales redondeadas). */
    val GraphicEq: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_graphic_eq", width = 2.15f) {
            moveTo(5.4f, 9.4f); lineTo(5.4f, 14.6f)
            moveTo(9.8f, 5.0f); lineTo(9.8f, 19.0f)
            moveTo(14.2f, 8.0f); lineTo(14.2f, 16.0f)
            moveTo(18.6f, 10.1f); lineTo(18.6f, 13.9f)
        }
    }


    /** Historial / escuchado recientemente (arco antihorario + flecha y manecillas suaves). */
    val History: ImageVector by lazy {
        LioraIconSpec.stroked("liora_menu_history", width = 2.05f) {
            moveTo(5.57f, 8.53f)
            arcTo(7.4f, 7.4f, 0f, true, true, 7.15f, 17.50f)
            moveTo(5.05f, 5.65f)
            lineTo(5.57f, 8.53f)
            lineTo(8.45f, 8.75f)
            moveTo(12.1f, 8.2f)
            lineTo(12.1f, 11.7f)
            quadTo(12.1f, 12.5f, 12.8f, 12.9f)
            lineTo(15.3f, 14.3f)
        }
    }
}