package com.liora.android.ui.player

import android.content.Context
import android.graphics.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.liora.android.data.art.ArtworkRepository
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import com.liora.android.ui.components.LioraIcons

enum class ShareFormat {
    CARD,
    STORY
}

enum class ShareBackgroundStyle {
    KAWARP,
    SOLID
}

data class ShareRenderOptions(
    val format: ShareFormat = ShareFormat.CARD,
    val backgroundStyle: ShareBackgroundStyle = ShareBackgroundStyle.KAWARP,
    val showBranding: Boolean = true,
    val typeface: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
)

class LyricsCardPainter(
    private val context: Context,
    private val request: LyricsShareRequest,
    private val options: ShareRenderOptions
) {
    companion object {
        const val WIDTH = 1080
        const val CARD_HEIGHT = 1080
        const val STORY_HEIGHT = 1920

        // Parámetros exactos de PlayerUi.kt (AtmosphereSolid / AtmosphereFields / AtmosphereShader)
        private const val SIDE = 128
        private const val SAMPLE_SIZE = 24
        private val ATMOSPHERE_FALLBACK = Color.parseColor("#26252B")

        private const val SURFACE_SATURATION = 0.78f
        private const val SURFACE_SATURATION_MIN = 0.08f
        private const val SURFACE_SATURATION_MAX = 0.54f
        private const val SURFACE_LIGHTNESS_GAIN = 0.65f
        private const val SURFACE_LIGHTNESS_BASE = 0.08f
        private const val SURFACE_LIGHTNESS_MIN = 0.13f
        private const val SURFACE_LIGHTNESS_MAX = 0.46f

        private const val WARP = 1f
        private const val SATURATION = 1.25f
        private const val DEFAULT_BRIGHTNESS = 0.95f
        private const val ABERRATION = 0.45f
        private const val STATIC_TIME = 12.0f

        private val CARD_FIT_LADDER = floatArrayOf(112f, 100f, 88f, 78f, 68f, 60f, 52f, 46f, 40f, 35f)
        private val STORY_FIT_LADDER = floatArrayOf(132f, 118f, 106f, 94f, 84f, 74f, 66f, 58f, 50f, 44f)
    }

    private data class VisualRow(
        val text: String,
        val isGap: Boolean,
        val isLastRowOfVerse: Boolean
    )

    private data class FittedLayout(
        val fontSize: Float,
        val wrappedLineStep: Float,
        val verseSpacing: Float,
        val rows: List<VisualRow>,
        val totalLyricsHeight: Float
    )

    private val lyricPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = options.typeface
        color = Color.WHITE
    }

    private val metaTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        color = Color.WHITE
    }

    private val metaArtistPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        color = Color.argb(200, 255, 255, 255)
    }

    val outputWidth: Int = WIDTH
    val outputHeight: Int = if (options.format == ShareFormat.STORY) STORY_HEIGHT else CARD_HEIGHT

    private val layout: FittedLayout = computeLayout()

    fun renderBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawToCanvas(canvas)
        return bmp
    }

    private fun drawToCanvas(canvas: Canvas) {
        val fullBounds = RectF(0f, 0f, WIDTH.toFloat(), outputHeight.toFloat())

        when (options.backgroundStyle) {
            ShareBackgroundStyle.KAWARP -> drawKawarpBackdrop(canvas, fullBounds)
            ShareBackgroundStyle.SOLID -> drawSolidBackdrop(canvas, fullBounds)
        }

        if (options.format == ShareFormat.STORY) {
            drawStoryLayout(canvas, fullBounds)
        } else {
            drawCardLayout(canvas, fullBounds)
        }
    }

    /**
     * Estructura Story 9:16 full-bleed:
     * - Versos grandes alineados a la izquierda cubriendo el área central
     * - Portada + Título y Artista abajo a la izquierda
     * - Logo de Liora hasta abajo a la derecha
     */
    private fun drawStoryLayout(canvas: Canvas, bounds: RectF) {
        val sidePad = 68f
        val topPad = 112f
        val bottomPad = 76f
        val logoHeight = 70f

        // 1. Logo Liora abajo a la derecha (más grande)
        val logoLeftEdge = if (options.showBranding) {
            drawLioraLogoBottomRight(
                canvas = canvas,
                rightEdge = bounds.right - sidePad,
                bottomEdge = bounds.bottom - bottomPad,
                logoHeight = logoHeight
            )
        } else {
            bounds.right - sidePad
        }

        // 2. Portada + Título y Artista abajo a la izquierda (más grandes)
        val artSize = 136f
        val artLeft = bounds.left + sidePad
        val artBottom = bounds.bottom - bottomPad
        val artTop = artBottom - artSize
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artBottom)
        drawAlbumArt(canvas, artRect, radius = 22f)

        metaTitlePaint.textSize = 41f
        metaArtistPaint.textSize = 34f

        val metaTextLeft = artRect.right + 28f
        val rightLimit = if (options.showBranding) (logoLeftEdge - 28f) else (bounds.right - sidePad)
        val maxMetaWidth = (rightLimit - metaTextLeft).coerceAtLeast(120f)

        canvas.drawText(
            ellipsizeText(request.trackTitle.ifBlank { "Canción" }, metaTitlePaint, maxMetaWidth),
            metaTextLeft,
            artTop + (artSize * 0.43f),
            metaTitlePaint
        )
        canvas.drawText(
            ellipsizeText(request.artistName.ifBlank { "Artista" }, metaArtistPaint, maxMetaWidth),
            metaTextLeft,
            artTop + (artSize * 0.83f),
            metaArtistPaint
        )

        // 3. Bloque de letras ocupando el centro
        val lyricsAreaTop = bounds.top + topPad
        val lyricsAreaBottom = artTop - 56f
        val availableSpace = (lyricsAreaBottom - lyricsAreaTop).coerceAtLeast(layout.totalLyricsHeight)
        val verticalOffset = ((availableSpace - layout.totalLyricsHeight) * 0.46f).coerceAtLeast(0f)

        drawLyricsRows(
            canvas = canvas,
            textX = bounds.left + sidePad,
            startY = lyricsAreaTop + verticalOffset + (layout.fontSize * 0.84f)
        )
    }

    /**
     * Estructura 1:1 (Tarjeta cuadrada)
     */
    private fun drawCardLayout(canvas: Canvas, bounds: RectF) {
        val sidePad = 72f
        val topPad = 68f
        val bottomPad = 64f
        val logoHeight = 68f

        val artSize = 104f
        val artLeft = bounds.left + sidePad
        val artTop = bounds.top + topPad
        val artRect = RectF(artLeft, artTop, artLeft + artSize, artTop + artSize)
        drawAlbumArt(canvas, artRect, radius = 18f)

        metaTitlePaint.textSize = 35f
        metaArtistPaint.textSize = 29f

        val metaTextLeft = artRect.right + 26f
        val maxMetaWidth = (bounds.right - sidePad) - metaTextLeft
        canvas.drawText(
            ellipsizeText(request.trackTitle.ifBlank { "Canción" }, metaTitlePaint, maxMetaWidth),
            metaTextLeft,
            artTop + (artSize * 0.43f),
            metaTitlePaint
        )
        canvas.drawText(
            ellipsizeText(request.artistName.ifBlank { "Artista" }, metaArtistPaint, maxMetaWidth),
            metaTextLeft,
            artTop + (artSize * 0.83f),
            metaArtistPaint
        )

        if (options.showBranding) {
            drawLioraLogoBottomRight(
                canvas = canvas,
                rightEdge = bounds.right - sidePad,
                bottomEdge = bounds.bottom - bottomPad,
                logoHeight = logoHeight
            )
        }

        val footerTop = if (options.showBranding) {
            bounds.bottom - bottomPad - logoHeight
        } else {
            bounds.bottom - bottomPad
        }

        val lyricsAreaTop = artRect.bottom + 44f
        val lyricsAreaBottom = footerTop - 40f
        val availableSpace = (lyricsAreaBottom - lyricsAreaTop).coerceAtLeast(layout.totalLyricsHeight)
        val verticalOffset = ((availableSpace - layout.totalLyricsHeight) * 0.45f).coerceAtLeast(0f)

        drawLyricsRows(
            canvas = canvas,
            textX = bounds.left + sidePad,
            startY = lyricsAreaTop + verticalOffset + (layout.fontSize * 0.84f)
        )
    }

    private fun drawLyricsRows(canvas: Canvas, textX: Float, startY: Float) {
        lyricPaint.textSize = layout.fontSize
        var cursorY = startY

        for (row in layout.rows) {
            lyricPaint.alpha = if (row.isGap) 130 else 255
            canvas.drawText(row.text, textX, cursorY, lyricPaint)
            cursorY += layout.wrappedLineStep
            if (row.isLastRowOfVerse) {
                cursorY += layout.verseSpacing
            }
        }
    }

    private fun drawKawarpBackdrop(canvas: Canvas, bounds: RectF) {
        val sample = request.albumArt?.let { art ->
            Bitmap.createScaledBitmap(art, SAMPLE_SIZE, SAMPLE_SIZE, true)
        }
        val atmosphereField = sample?.let { bmp ->
            runCatching {
                runBlocking(Dispatchers.Default) {
                    AtmosphereFields.fromFrame(bmp)
                }
            }
                .onFailure { if (!bmp.isRecycled) bmp.recycle() }
                .getOrNull()
        }

        val field = if (atmosphereField != null) {
            bitmapToField128(atmosphereField.image.asAndroidBitmap())
        } else {
            buildFallbackField128(resolveSeedColorArgb())
        }
        val shaderBrightness = atmosphereField?.brightness ?: DEFAULT_BRIGHTNESS

        val rw = outputWidth / 8
        val rh = outputHeight / 8
        val pixels = IntArray(rw * rh)

        val t = STATIC_TIME * 0.05f

        for (py in 0 until rh) {
            val uvY = (py + 0.5f) / rh
            val cy = uvY - 0.5f

            for (px in 0 until rw) {
                val uvX = (px + 0.5f) / rw
                val cx = uvX - 0.5f

                val dist = sqrt(cx * cx + cy * cy)
                val centerWeight = 1f - smoothstep(0f, 0.7f, dist)

                val n1 = snoise(uvX * 0.35f + t, uvY * 0.35f + t * 0.7f)
                val n2 = snoise(uvX * 0.35f - t * 0.8f + 50f, uvY * 0.35f + t * 0.5f + 50f)
                val n3 = snoise(uvX * 0.9f + t * 1.2f + 100f, uvY * 0.9f - t)
                val n4 = snoise(uvX * 0.9f - t, uvY * 0.9f + t * 1.1f + 100f)

                val warpX = (n1 * 0.65f + n3 * 0.35f) * centerWeight
                val warpY = (n2 * 0.65f + n4 * 0.35f) * centerWeight

                val wuvX = (uvX + warpX * WARP).coerceIn(0f, 1f)
                val wuvY = (uvY + warpY * WARP).coerceIn(0f, 1f)

                val spotX = wuvX * (SIDE - 1)
                val spotY = wuvY * (SIDE - 1)

                val invDist = 1f / max(dist, 0.0001f)
                val fringeScale = ABERRATION * (0.35f + dist)
                val fringeX = cx * invDist * fringeScale
                val fringeY = cy * invDist * fringeScale

                val r = sampleFieldChannel(field, spotX + fringeX, spotY + fringeY, 0)
                val g = sampleFieldChannel(field, spotX, spotY, 1)
                val b = sampleFieldChannel(field, spotX - fringeX, spotY - fringeY, 2)

                val vignette = 1f - (cx * cx + cy * cy) * 0.3f
                var cr = r * vignette
                var cg = g * vignette
                var cb = b * vignette

                val gray = cr * 0.299f + cg * 0.587f + cb * 0.114f
                cr = (gray + (cr - gray) * SATURATION) * shaderBrightness
                cg = (gray + (cg - gray) * SATURATION) * shaderBrightness
                cb = (gray + (cb - gray) * SATURATION) * shaderBrightness

                val ir = (cr.coerceIn(0f, 1f) * 255f).roundToInt()
                val ig = (cg.coerceIn(0f, 1f) * 255f).roundToInt()
                val ib = (cb.coerceIn(0f, 1f) * 255f).roundToInt()
                pixels[py * rw + px] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
            }
        }

        val lowRes = Bitmap.createBitmap(pixels, rw, rh, Bitmap.Config.ARGB_8888)
        canvas.drawBitmap(
            lowRes,
            Rect(0, 0, rw, rh),
            bounds,
            Paint(Paint.FILTER_BITMAP_FLAG)
        )
        lowRes.recycle()
        drawControlShade(canvas, bounds)
    }

    private fun bitmapToField128(bmp128: Bitmap): FloatArray {
        val scaled = if (bmp128.width == SIDE && bmp128.height == SIDE) {
            bmp128
        } else {
            Bitmap.createScaledBitmap(bmp128, SIDE, SIDE, true)
        }
        val intPixels = IntArray(SIDE * SIDE)
        scaled.getPixels(intPixels, 0, SIDE, 0, 0, SIDE, SIDE)
        if (scaled !== bmp128) scaled.recycle()

        val field = FloatArray(SIDE * SIDE * 3)
        for (i in intPixels.indices) {
            val px = intPixels[i]
            val base = i * 3
            field[base] = ((px shr 16) and 0xFF) / 255f
            field[base + 1] = ((px shr 8) and 0xFF) / 255f
            field[base + 2] = (px and 0xFF) / 255f
        }
        return field
    }

    private fun buildFallbackField128(fallbackAccent: Int): FloatArray {
        val bmp = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val hsv = FloatArray(3)
        Color.colorToHSV(fallbackAccent, hsv)
        hsv[1] = hsv[1].coerceAtLeast(0.35f)
        hsv[2] = hsv[2].coerceAtLeast(0.38f)
        val cA = Color.HSVToColor(hsv)
        val cB = Color.HSVToColor(floatArrayOf((hsv[0] + 38f) % 360f, hsv[1], hsv[2] * 0.72f))
        c.drawRect(
            0f, 0f, SIDE.toFloat(), SIDE.toFloat(),
            Paint().apply {
                shader = LinearGradient(0f, 0f, SIDE.toFloat(), SIDE.toFloat(), cA, cB, Shader.TileMode.CLAMP)
            }
        )
        val field = bitmapToField128(bmp)
        bmp.recycle()
        return field
    }

    private fun sampleFieldChannel(field: FloatArray, x: Float, y: Float, channel: Int): Float {
        val cx = x.coerceIn(0f, (SIDE - 1).toFloat())
        val cy = y.coerceIn(0f, (SIDE - 1).toFloat())
        val x0 = cx.toInt()
        val y0 = cy.toInt()
        val x1 = min(x0 + 1, SIDE - 1)
        val y1 = min(y0 + 1, SIDE - 1)
        val fx = cx - x0
        val fy = cy - y0

        val c00 = field[(y0 * SIDE + x0) * 3 + channel]
        val c10 = field[(y0 * SIDE + x1) * 3 + channel]
        val c01 = field[(y1 * SIDE + x0) * 3 + channel]
        val c11 = field[(y1 * SIDE + x1) * 3 + channel]

        val top = c00 + (c10 - c00) * fx
        val bottom = c01 + (c11 - c01) * fx
        return top + (bottom - top) * fy
    }

    private fun snoise(vx: Float, vy: Float): Float {
        val c0 = 0.21132487f
        val c1 = 0.36602542f
        val c2 = -0.57735026f
        val c3 = 0.024390243f

        val s = (vx + vy) * c1
        val ix = floor(vx + s)
        val iy = floor(vy + s)

        val t = (ix + iy) * c0
        val x0x = vx - ix + t
        val x0y = vy - iy + t

        val i1x = if (x0x > x0y) 1f else 0f
        val i1y = if (x0x > x0y) 0f else 1f

        val x12x = x0x + c0 - i1x
        val x12y = x0y + c0 - i1y
        val x12z = x0x + c2
        val x12w = x0y + c2

        val miX = mod289(ix)
        val miY = mod289(iy)

        val p0 = permute(permute(miY) + miX)
        val p1 = permute(permute(miY + i1y) + miX + i1x)
        val p2 = permute(permute(miY + 1f) + miX + 1f)

        var m0 = max(0.5f - (x0x * x0x + x0y * x0y), 0f)
        var m1 = max(0.5f - (x12x * x12x + x12y * x12y), 0f)
        var m2 = max(0.5f - (x12z * x12z + x12w * x12w), 0f)
        m0 = m0 * m0 * m0 * m0
        m1 = m1 * m1 * m1 * m1
        m2 = m2 * m2 * m2 * m2

        val xx0 = 2f * fract(p0 * c3) - 1f
        val xx1 = 2f * fract(p1 * c3) - 1f
        val xx2 = 2f * fract(p2 * c3) - 1f

        val h0 = kotlin.math.abs(xx0) - 0.5f
        val h1 = kotlin.math.abs(xx1) - 0.5f
        val h2 = kotlin.math.abs(xx2) - 0.5f

        val a0 = xx0 - floor(xx0 + 0.5f)
        val a1 = xx1 - floor(xx1 + 0.5f)
        val a2 = xx2 - floor(xx2 + 0.5f)

        m0 *= 1.7928429f - 0.85373473f * (a0 * a0 + h0 * h0)
        m1 *= 1.7928429f - 0.85373473f * (a1 * a1 + h1 * h1)
        m2 *= 1.7928429f - 0.85373473f * (a2 * a2 + h2 * h2)

        val g0 = a0 * x0x + h0 * x0y
        val g1 = a1 * x12x + h1 * x12y
        val g2 = a2 * x12z + h2 * x12w

        return 130f * (m0 * g0 + m1 * g1 + m2 * g2)
    }

    private fun mod289(x: Float): Float = x - floor(x * (1f / 289f)) * 289f
    private fun permute(x: Float): Float = mod289(((x * 34f) + 1f) * x)
    private fun fract(x: Float): Float = x - floor(x)
    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun drawSolidBackdrop(canvas: Canvas, bounds: RectF) {
        val surface = mutedSurfaceArgb(resolveSeedColorArgb())
        val topColor = ColorUtils.blendARGB(surface, Color.WHITE, 0.05f)
        val bottomColor = ColorUtils.blendARGB(surface, Color.BLACK, 0.24f)

        val gradientPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                bounds.left, bounds.top,
                bounds.left, bounds.bottom,
                intArrayOf(topColor, surface, bottomColor),
                floatArrayOf(0.0f, 0.55f, 1.0f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(bounds, gradientPaint)
        drawControlShade(canvas, bounds)
    }

    private fun resolveSeedColorArgb(): Int {
        if (request.accentColor != 0xFF1C1C22.toInt()) {
            return request.accentColor
        }
        val art = request.albumArt
        if (art != null) {
            ArtworkRepository.colorFor(art)?.let { return it.toArgb() }
        }
        return ATMOSPHERE_FALLBACK
    }

    private fun mutedSurfaceArgb(seedArgb: Int): Int {
        if (seedArgb == ATMOSPHERE_FALLBACK) return ATMOSPHERE_FALLBACK
        val hsl = FloatArray(3)
        ColorUtils.RGBToHSL(
            Color.red(seedArgb),
            Color.green(seedArgb),
            Color.blue(seedArgb),
            hsl,
        )
        hsl[1] = (hsl[1] * SURFACE_SATURATION)
            .coerceIn(SURFACE_SATURATION_MIN, SURFACE_SATURATION_MAX)
        hsl[2] = (hsl[2] * SURFACE_LIGHTNESS_GAIN + SURFACE_LIGHTNESS_BASE)
            .coerceIn(SURFACE_LIGHTNESS_MIN, SURFACE_LIGHTNESS_MAX)
        return ColorUtils.HSLToColor(hsl)
    }

    private fun drawControlShade(canvas: Canvas, bounds: RectF) {
        val radius = max(bounds.width(), bounds.height()).coerceAtLeast(1f)
        val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                bounds.left + bounds.width() * 0.68f,
                bounds.top + bounds.height() * 1.02f,
                radius,
                intArrayOf(Color.argb(51, 0, 0, 0), Color.TRANSPARENT),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(bounds, shadePaint)
    }

    /**
     * Dibuja el logo de Liora abajo a la derecha y devuelve su borde izquierdo (left)
     * para evitar que los metadatos de la canción lo invadan.
     */
    private fun drawLioraLogoBottomRight(
        canvas: Canvas,
        rightEdge: Float,
        bottomEdge: Float,
        logoHeight: Float
    ): Float {
        val drawable = ContextCompat.getDrawable(context, LioraIcons.Res.LioraLogo)?.mutate()
            ?: return rightEdge

        val aspectRatio = if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
            drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight.toFloat()
        } else {
            3.2f
        }
        val targetWidth = logoHeight * aspectRatio
        val left = rightEdge - targetWidth
        val top = bottomEdge - logoHeight

        drawable.setBounds(
            left.roundToInt(),
            top.roundToInt(),
            rightEdge.roundToInt(),
            bottomEdge.roundToInt()
        )
        drawable.setTint(Color.argb(245, 255, 255, 255))
        drawable.draw(canvas)

        return left
    }

    private fun drawAlbumArt(canvas: Canvas, rect: RectF, radius: Float) {
        val save = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
        val art = request.albumArt
        if (art != null) {
            canvas.drawBitmap(art, null, rect, Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            canvas.drawRect(rect, Paint().apply { color = request.accentColor })
        }
        canvas.restoreToCount(save)
    }

    private fun computeLayout(): FittedLayout {
        val isStory = options.format == ShareFormat.STORY
        val sidePad = if (isStory) 68f else 72f
        val maxTextWidth = WIDTH - (sidePad * 2f)

        val maxAllowedLyricsHeight = if (isStory) {
            val topUsed = 112f
            val bottomUsed = 76f + 136f + 56f
            STORY_HEIGHT - topUsed - bottomUsed
        } else {
            val headerSpace = 68f + 104f + 44f
            val footerSpace = 64f + (if (options.showBranding) 68f else 0f) + 40f
            CARD_HEIGHT - headerSpace - footerSpace
        }

        val ladder = if (isStory) STORY_FIT_LADDER else CARD_FIT_LADDER

        for (size in ladder) {
            lyricPaint.textSize = size
            val wrappedLineStep = size * (if (isStory) 1.14f else 1.20f)
            val verseSpacing = size * (if (isStory) 0.36f else 0.22f)
            val wrapped = wrapAllLines(maxTextWidth)

            var totalHeight = 0f
            for (i in wrapped.indices) {
                totalHeight += wrappedLineStep
                if (wrapped[i].isLastRowOfVerse && i < wrapped.lastIndex) {
                    totalHeight += verseSpacing
                }
            }

            if (totalHeight <= maxAllowedLyricsHeight || size == ladder.last()) {
                return FittedLayout(
                    fontSize = size,
                    wrappedLineStep = wrappedLineStep,
                    verseSpacing = verseSpacing,
                    rows = wrapped,
                    totalLyricsHeight = totalHeight
                )
            }
        }
        error("Unreachable")
    }

    private fun wrapAllLines(maxWidth: Float): List<VisualRow> {
        val result = mutableListOf<VisualRow>()
        for (line in request.lines) {
            if (line.isGap) {
                result += VisualRow("(...)", isGap = true, isLastRowOfVerse = true)
                continue
            }
            val text = line.text.trim()
            val verseRows = mutableListOf<String>()

            if (text.contains(' ')) {
                val words = text.split(' ')
                var currentLine = ""
                for (word in words) {
                    val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                    if (currentLine.isNotEmpty() && lyricPaint.measureText(candidate) > maxWidth) {
                        verseRows += currentLine
                        currentLine = word
                    } else {
                        currentLine = candidate
                    }
                }
                if (currentLine.isNotEmpty()) verseRows += currentLine
            } else {
                var start = 0
                while (start < text.length) {
                    val count = lyricPaint.breakText(text, start, text.length, true, maxWidth, null)
                        .coerceAtLeast(1)
                    verseRows += text.substring(start, start + count)
                    start += count
                }
            }

            verseRows.forEachIndexed { idx, rowText ->
                result += VisualRow(
                    text = rowText,
                    isGap = false,
                    isLastRowOfVerse = idx == verseRows.lastIndex
                )
            }
        }
        return result
    }

    private fun ellipsizeText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = "…"
        val count = paint.breakText(text, true, maxWidth - paint.measureText(ellipsis), null)
        return text.take(count.coerceAtLeast(1)) + ellipsis
    }
}