package com.liora.android.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.liora.android.data.model.Song
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private const val DEFAULT_SOUL = 0.60f

private const val AURORA_RIBBON_AGSL = """
uniform shader uTexA;
uniform shader uTexB;
uniform float2 uResolution;
uniform float4 uCropA;
uniform float4 uCropB;
uniform float uProgress;
uniform float uSoul;

float hash21(float2 p) {
    return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453123);
}

float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float3 sampleA(float2 uv) {
    float2 clamped = clamp(uv, float2(0.0), float2(1.0));
    float2 screenUv = float2(clamped.x, 1.0 - clamped.y);
    float2 bmpPx = screenUv * uCropA.xy + uCropA.zw;
    return float3(uTexA.eval(bmpPx).rgb);
}

float3 sampleB(float2 uv) {
    float2 clamped = clamp(uv, float2(0.0), float2(1.0));
    float2 screenUv = float2(clamped.x, 1.0 - clamped.y);
    float2 bmpPx = screenUv * uCropB.xy + uCropB.zw;
    return float3(uTexB.eval(bmpPx).rgb);
}

float3 sampleSoft5A(float2 uv, float r) {
    float3 c = sampleA(uv) * 0.36;
    c += sampleA(uv + float2(r, 0.0)) * 0.16;
    c += sampleA(uv - float2(r, 0.0)) * 0.16;
    c += sampleA(uv + float2(0.0, r)) * 0.16;
    c += sampleA(uv - float2(0.0, r)) * 0.16;
    return c;
}

float3 sampleSoft5B(float2 uv, float r) {
    float3 c = sampleB(uv) * 0.36;
    c += sampleB(uv + float2(r, 0.0)) * 0.16;
    c += sampleB(uv - float2(r, 0.0)) * 0.16;
    c += sampleB(uv + float2(0.0, r)) * 0.16;
    c += sampleB(uv - float2(0.0, r)) * 0.16;
    return c;
}

half4 main(float2 fragCoord) {
    // Equivalencia exacta a UNPACK_FLIP_Y_WEBGL = true (0 abajo, 1 arriba)
    float2 rawUv = fragCoord / max(uResolution, float2(1.0));
    float2 vUv = float2(rawUv.x, 1.0 - rawUv.y);

    float p = clamp(uProgress, 0.0, 1.0);
    float ease = p * p * (3.0 - 2.0 * p);
    float arch = sin(p * 3.14159265);

    // Onda S sedosa barriendo diagonal/horizontalmente
    float sWave = sin(vUv.y * 5.2 - 1.4 + p * 2.6) * 0.115;
    float n = vnoise(vUv * 3.6 + float2(p * 0.9, p * 0.4));
    float coord = vUv.x * 0.78 + vUv.y * 0.22 + sWave + (n - 0.5) * 0.04;
    float edge = -0.22 + 1.44 * ease;
    float dist = coord - edge;

    float bandW = 0.21 + 0.06 * arch;
    float dNorm = abs(dist) / bandW;
    float silk = exp(-(dNorm * dNorm) * 2.6);
    float maskB = 1.0 - smoothstep(-bandW * 0.68, bandW * 0.68, dist);

    // A se expande suavemente (1.00 -> 1.035), B asienta (0.97 -> 1.00)
    float scaleA = 1.0 + 0.035 * ease;
    float scaleB = 0.97 + 0.03 * smoothstep(0.0, 0.85, p);

    // Taper minimo en 0..7% y 93..100% para handoff sin salto con la portada fija
    float endTaper = smoothstep(0.0, 0.07, p) * (1.0 - smoothstep(0.93, 1.0, p));

    // Refraccion de cristal curvo grueso + micro-dispersion RGB
    float bendAmt = 0.036 * silk * (0.6 + 0.55 * uSoul) * endTaper;
    float2 bend = float2(cos(vUv.y * 5.0 + p * 3.0), sin(vUv.x * 4.5)) * bendAmt;

    float2 uvA = (vUv - 0.5) / scaleA + 0.5 + bend;
    float2 uvB = (vUv - 0.5) / scaleB + 0.5 - bend * 0.8;

    float blurAmt = (0.011 * silk + 0.006 * ease * (1.0 - maskB)) * endTaper;
    float ca = 0.014 * silk * (0.35 + 1.1 * uSoul) * endTaper;

    float3 colA = float3(0.0);
    if (maskB < 0.999) {
        if (ca > 0.0002 || blurAmt > 0.0002) {
            colA = float3(
                sampleSoft5A(uvA + float2(ca, 0.0), blurAmt).r,
                sampleSoft5A(uvA, blurAmt).g,
                sampleSoft5A(uvA - float2(ca, 0.0), blurAmt).b
            );
        } else {
            colA = sampleA(uvA);
        }
    }

    float3 colB = float3(0.0);
    if (maskB > 0.001) {
        float blurB = blurAmt * 0.8;
        float caB = ca * 0.75;
        if (caB > 0.0002 || blurB > 0.0002) {
            colB = float3(
                sampleSoft5B(uvB + float2(caB, 0.0), blurB).r,
                sampleSoft5B(uvB, blurB).g,
                sampleSoft5B(uvB - float2(caB, 0.0), blurB).b
            );
        } else {
            colB = sampleB(uvB);
        }
        colB *= (1.0 + 0.04 * arch);
    }

    float3 color = mix(colA, colB, maskB);

    // Brillo aurora nacarado: cyan -> violeta -> rosa
    float hueMix = clamp(vUv.y * 0.85 + dist * 1.4, 0.0, 1.0);
    float3 aur = mix(float3(0.42, 0.92, 1.0), float3(0.76, 0.58, 1.0), hueMix);
    aur = mix(aur, float3(1.0, 0.64, 0.86), smoothstep(0.45, 1.0, hueMix));
    float crest = silk * arch * (0.22 + 0.42 * uSoul);
    color += aur * crest * 0.62;

    return half4(half3(clamp(color, float3(0.0), float3(1.0))), 1.0);
}
"""

private data class AuroraMote(
    val t: Float,
    val perp: Float,
    val r: Float,
    val color: Color,
    val phase: Float,
)

// Las 6 motas exactas de Aurora Ribbon en el HTML de referencia
private val AURORA_MOTES = listOf(
    AuroraMote(t = 0.16f, perp = -0.09f, r = 9f, color = Color(255, 245, 255), phase = 0.4f),
    AuroraMote(t = 0.32f, perp = 0.06f, r = 12f, color = Color(178, 236, 255), phase = 1.7f),
    AuroraMote(t = 0.47f, perp = -0.04f, r = 8f, color = Color(255, 204, 234), phase = 2.8f),
    AuroraMote(t = 0.62f, perp = 0.10f, r = 11f, color = Color(224, 208, 255), phase = 3.9f),
    AuroraMote(t = 0.76f, perp = -0.07f, r = 7f, color = Color(255, 252, 255), phase = 5.0f),
    AuroraMote(t = 0.86f, perp = 0.05f, r = 9f, color = Color(184, 242, 255), phase = 0.9f),
)

private class ShaderInputTracker(
    var a: Shader? = null,
    var b: Shader? = null,
)

@Composable
fun AutoMixCoverFlow(
    artworkA: Any?,
    artworkB: Any?,
    mixProgress: Float?,
    cornerRadius: Dp = 14.dp,
    soul: Float = DEFAULT_SOUL,
    showAmbientShadow: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val p = (mixProgress ?: 0f).coerceIn(0f, 1f)
    val clampedSoul = soul.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(cornerRadius)

    val imgA = resolveImageBitmap(artworkA)
    val imgB = resolveImageBitmap(artworkB)

    // Rutas rapidas sin costo de shader en reposo
    if (imgA == null && imgB == null) {
        Box(modifier = modifier)
        return
    }
    if (imgB == null || p <= 0.001f) {
        val staticArt = imgA ?: imgB ?: return
        Box(
            modifier = modifier.graphicsLayer {
                this.shape = shape
                clip = true
            },
        ) {
            Image(
                bitmap = staticArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }
    if (imgA == null || p >= 0.999f) {
        val staticArt = imgB
        Box(
            modifier = modifier.graphicsLayer {
                this.shape = shape
                clip = true
            },
        ) {
            Image(
                bitmap = staticArt,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    val bmpA = remember(imgA) { imgA.asAndroidBitmap() }
    val bmpB = remember(imgB) { imgB.asAndroidBitmap() }
    val domA = rememberDominantColor(bmpA)
    val domB = rememberDominantColor(bmpB)
    val shadowPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    Box(
        modifier = modifier
            .drawBehind {
                if (showAmbientShadow) {
                    drawAuroraAmbientShadow(
                        paint = shadowPaint,
                        cornerRadiusPx = cornerRadius.toPx(),
                        colorA = domA,
                        colorB = domB,
                        p = p,
                        soul = clampedSoul,
                    )
                }
            }
            .graphicsLayer {
                this.shape = shape
                clip = true
            },
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            AuroraRibbonAgslCanvas(
                bmpA = bmpA,
                bmpB = bmpB,
                fallbackA = imgA,
                fallbackB = imgB,
                p = p,
                soul = clampedSoul,
            )
        } else {
            AuroraRibbonFallbackCanvas(
                imgA = imgA,
                imgB = imgB,
                p = p,
                soul = clampedSoul,
            )
        }
    }
}

@Composable
private fun resolveImageBitmap(artwork: Any?): ImageBitmap? = when (artwork) {
    is ImageBitmap -> artwork
    is Song -> rememberSongArtwork(artwork, 512)
    else -> null
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AuroraRibbonAgslCanvas(
    bmpA: Bitmap,
    bmpB: Bitmap,
    fallbackA: ImageBitmap,
    fallbackB: ImageBitmap,
    p: Float,
    soul: Float,
) {
    val runtimeShader = remember {
        runCatching { RuntimeShader(AURORA_RIBBON_AGSL) }.getOrNull()
    }
    if (runtimeShader == null) {
        AuroraRibbonFallbackCanvas(imgA = fallbackA, imgB = fallbackB, p = p, soul = soul)
        return
    }

    val shaderA = remember(bmpA) {
        if (bmpA.isRecycled) null
        else BitmapShader(bmpA, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }
    val shaderB = remember(bmpB) {
        if (bmpB.isRecycled) null
        else BitmapShader(bmpB, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            filterMode = BitmapShader.FILTER_MODE_LINEAR
        }
    }
    if (shaderA == null || shaderB == null) {
        AuroraRibbonFallbackCanvas(imgA = fallbackA, imgB = fallbackB, p = p, soul = soul)
        return
    }

    val tracker = remember(runtimeShader) { ShaderInputTracker() }
    val fxPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 1f || size.height <= 1f || bmpA.isRecycled || bmpB.isRecycled) return@Canvas

        if (tracker.a !== shaderA) {
            runtimeShader.setInputShader("uTexA", shaderA)
            tracker.a = shaderA
        }
        if (tracker.b !== shaderB) {
            runtimeShader.setInputShader("uTexB", shaderB)
            tracker.b = shaderB
        }

        runtimeShader.setFloatUniform("uResolution", size.width, size.height)
        setCropUniform(runtimeShader, "uCropA", size.width, size.height, bmpA.width.toFloat(), bmpA.height.toFloat())
        setCropUniform(runtimeShader, "uCropB", size.width, size.height, bmpB.width.toFloat(), bmpB.height.toFloat())
        runtimeShader.setFloatUniform("uProgress", p)
        runtimeShader.setFloatUniform("uSoul", soul)

        fxPaint.shader = runtimeShader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, fxPaint)
        }

        // Mismo Canvas para que BlendMode.Screen se funda sobre el shader opaco
        drawStarlightOverlay(p = p, soul = soul)
    }
}

@Composable
private fun AuroraRibbonFallbackCanvas(
    imgA: ImageBitmap,
    imgB: ImageBitmap,
    p: Float,
    soul: Float,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (size.width <= 1f || size.height <= 1f) return@Canvas
        val ease = p * p * (3f - 2f * p)
        val arch = sin(p * PI).toFloat().coerceIn(0f, 1f)

        val scaleA = 1f + 0.035f * ease
        val scaleB = 0.97f + 0.03f * smoothStep(0f, 0.85f, p)
        val mixB = smoothStep(0.08f, 0.92f, p)

        drawCroppedImage(imgA, scaleA, 1f)
        drawCroppedImage(imgB, scaleB, mixB)

        val bandX = (-0.25f + 1.5f * ease) * size.width
        val halfW = (0.24f + 0.06f * arch) * size.width
        val crestAlpha = (arch * (0.22f + 0.42f * soul) * 0.62f).coerceIn(0f, 0.65f)
        if (crestAlpha > 0.005f) {
            drawRect(
                brush = Brush.linearGradient(
                    0.0f to Color.Transparent,
                    0.35f to Color(0xFF6BEBFF).copy(alpha = crestAlpha),
                    0.55f to Color(0xFFC294FF).copy(alpha = crestAlpha),
                    0.75f to Color(0xFFFFA3DC).copy(alpha = crestAlpha),
                    1.0f to Color.Transparent,
                    start = Offset(bandX - halfW, size.height),
                    end = Offset(bandX + halfW, 0f),
                ),
                blendMode = BlendMode.Screen,
            )
        }

        drawStarlightOverlay(p = p, soul = soul)
    }
}

private fun DrawScope.drawStarlightOverlay(p: Float, soul: Float) {
    if (soul <= 0.1f || p <= 0.02f || p >= 0.98f) return

    val envelope = smoothStep(0.05f, 0.35f, p) * (1f - smoothStep(0.75f, 0.97f, p))
    val intensity = envelope * smoothStep(0.1f, 1.0f, soul)
    if (intensity <= 0.005f) return

    val sx = size.width / 512f
    val sy = size.height / 512f
    val sr = size.minDimension / 512f

    for (mote in AURORA_MOTES) {
        val x = (p * 1.15f - 0.08f) * size.width + mote.perp * 170f * sx
        val y = mote.t * size.height + sin(p * 5f + mote.phase) * 24f * sy

        val twinkle = 0.55f + 0.45f * sin(p * 10f + mote.phase)
        val alpha = (intensity * twinkle * 0.72f).coerceIn(0f, 1f)
        val rad = mote.r * 1.7f * sr
        if (rad <= 0.5f || alpha <= 0.005f) continue

        // Halo radial gaussiano suave (stop 0 -> 0.45 -> 1.0 como en Canvas2D)
        val coreStop = (0.5f / (mote.r * 1.7f)).coerceIn(0.01f, 0.2f)
        drawCircle(
            brush = Brush.radialGradient(
                coreStop to mote.color.copy(alpha = alpha),
                0.45f to mote.color.copy(alpha = alpha * 0.35f),
                1.0f to Color.Transparent,
                center = Offset(x, y),
                radius = rad,
            ),
            radius = rad,
            center = Offset(x, y),
            blendMode = BlendMode.Screen,
        )

        // Destello en cruz fina de 4 puntas
        val arm = mote.r * 1.15f * twinkle * sr
        val glintColor = Color.White.copy(alpha = (alpha * 0.85f).coerceIn(0f, 1f))
        val glintWidth = 1.1f * sr
        drawLine(
            color = glintColor,
            start = Offset(x - arm, y),
            end = Offset(x + arm, y),
            strokeWidth = glintWidth,
            cap = StrokeCap.Round,
            blendMode = BlendMode.Screen,
        )
        drawLine(
            color = glintColor,
            start = Offset(x, y - arm),
            end = Offset(x, y + arm),
            strokeWidth = glintWidth,
            cap = StrokeCap.Round,
            blendMode = BlendMode.Screen,
        )
    }
}

private fun DrawScope.drawAuroraAmbientShadow(
    paint: android.graphics.Paint,
    cornerRadiusPx: Float,
    colorA: Color,
    colorB: Color,
    p: Float,
    soul: Float,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return
    val env = smoothStep(0f, 0.14f, p) * (1f - smoothStep(0.86f, 1f, p))
    if (env <= 0.005f || size.minDimension <= 1f) return

    val s = size.minDimension / 344f
    val inset = 1.5f
    val r = (cornerRadiusPx - inset).coerceAtLeast(0f)
    val glowColor = lerp(colorA, colorB, p)

    // Color de relleno opaco cubierto por el Canvas superior (evita que Skia omita la sombra)
    paint.color = android.graphics.Color.BLACK

    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas

        val darkBlur = 60f * s
        if (darkBlur > 0.5f) {
            paint.setShadowLayer(
                darkBlur,
                0f,
                24f * s,
                Color.Black.copy(alpha = (0.58f * env).coerceIn(0f, 1f)).toArgb(),
            )
            nc.drawRoundRect(inset, inset, size.width - inset, size.height - inset, r, r, paint)
        }

        val glowBlur = 42f * s
        if (glowBlur > 0.5f) {
            paint.setShadowLayer(
                glowBlur,
                0f,
                12f * s,
                glowColor.copy(alpha = ((0.28f + soul * 0.18f) * env).coerceIn(0f, 1f)).toArgb(),
            )
            nc.drawRoundRect(inset, inset, size.width - inset, size.height - inset, r, r, paint)
        }
    }
}

private fun DrawScope.drawCroppedImage(
    image: ImageBitmap,
    scale: Float,
    alpha: Float,
) {
    val bmpW = image.width.toFloat()
    val bmpH = image.height.toFloat()
    if (bmpW <= 0f || bmpH <= 0f || size.width <= 0f || size.height <= 0f) return
    val baseScale = max(size.width / bmpW, size.height / bmpH) * scale
    val drawW = bmpW * baseScale
    val drawH = bmpH * baseScale
    val left = (size.width - drawW) * 0.5f
    val top = (size.height - drawH) * 0.5f
    drawImage(
        image = image,
        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
        dstSize = IntSize(drawW.roundToInt(), drawH.roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Low,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun setCropUniform(
    shader: RuntimeShader,
    name: String,
    outW: Float,
    outH: Float,
    bmpW: Float,
    bmpH: Float,
) {
    if (bmpW <= 0f || bmpH <= 0f) {
        shader.setFloatUniform(name, 1f, 1f, 0f, 0f)
        return
    }
    val s = max(outW / bmpW, outH / bmpH)
    val offX = (outW - bmpW * s) * 0.5f
    val offY = (outH - bmpH * s) * 0.5f
    shader.setFloatUniform(name, outW / s, outH / s, -offX / s, -offY / s)
}

@Composable
private fun rememberDominantColor(bmp: Bitmap): Color = remember(bmp) {
    if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 0) {
        return@remember Color(0xFF8AA8FF)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bmp.config == Bitmap.Config.HARDWARE) {
        return@remember Color(0xFF8AA8FF)
    }
    var rSum = 0f
    var gSum = 0f
    var bSum = 0f
    var wSum = 0f
    val grid = 5
    for (gy in 0 until grid) {
        val y = ((gy + 0.5f) / grid * bmp.height).toInt().coerceIn(0, bmp.height - 1)
        for (gx in 0 until grid) {
            val x = ((gx + 0.5f) / grid * bmp.width).toInt().coerceIn(0, bmp.width - 1)
            val px = bmp.getPixel(x, y)
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val maxC = maxOf(r, g, b)
            val minC = minOf(r, g, b)
            val w = 0.25f + (maxC - minC) / 255f
            rSum += r * w
            gSum += g * w
            bSum += b * w
            wSum += w
        }
    }
    if (wSum <= 0f) Color(0xFF8AA8FF)
    else Color(
        red = (rSum / wSum / 255f).coerceIn(0f, 1f),
        green = (gSum / wSum / 255f).coerceIn(0f, 1f),
        blue = (bSum / wSum / 255f).coerceIn(0f, 1f),
    )
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}