package com.example.ui.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

object PreviewSceneGenerator {

    suspend fun renderTextureSceneBitmap(
        width: Int = 640,
        height: Int = 420
    ): Bitmap = withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val horizonY = height * 0.44f

        // Wall mortar base
        paint.color = Color.rgb(42, 38, 34)
        canvas.drawRect(0f, 0f, width.toFloat(), horizonY, paint)

        // Procedural mossy brick wall
        val rows = 6
        val cols = 7
        val brickH = horizonY / rows
        val brickW = width.toFloat() / cols

        for (r in 0 until rows) {
            val offsetX = if (r % 2 == 1) -brickW * 0.5f else 0f
            for (c in 0..cols) {
                val left = c * brickW + offsetX + 2.5f
                val top = r * brickH + 2.5f
                val right = left + brickW - 5f
                val bottom = top + brickH - 5f

                val hash = ((r * 31 + c * 17) and 0xFF)
                val isMossy = hash % 3 == 0
                val baseR = if (isMossy) 96 + (hash % 24) else 124 + (hash % 26)
                val baseG = if (isMossy) 118 + (hash % 28) else 104 + (hash % 22)
                val baseB = if (isMossy) 72 + (hash % 18) else 86 + (hash % 18)

                paint.shader = LinearGradient(
                    left, top, left, bottom,
                    Color.rgb(baseR, baseG, baseB),
                    Color.rgb((baseR * 0.78f).toInt(), (baseG * 0.78f).toInt(), (baseB * 0.78f).toInt()),
                    Shader.TileMode.CLAMP
                )
                canvas.drawRoundRect(RectF(left, top, right, bottom), 4f, 4f, paint)
                paint.shader = null

                // Subtle surface grain inside each brick
                paint.color = Color.argb(38, 255, 255, 240)
                canvas.drawLine(left + 4f, top + 3f, right - 4f, top + 3f, paint)
                if (isMossy) {
                    paint.color = Color.argb(70, 82, 130, 56)
                    canvas.drawCircle(
                        (left + right) * 0.5f,
                        bottom - 6f,
                        brickH * 0.22f,
                        paint
                    )
                }
            }
        }

        // Ground base dirt & grass gradient
        paint.shader = LinearGradient(
            0f, horizonY, 0f, height.toFloat(),
            Color.rgb(54, 72, 46),
            Color.rgb(72, 62, 44),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, horizonY, width.toFloat(), height.toFloat(), paint)
        paint.shader = null

        // Perspective dirt/grass streaks
        val centerX = width * 0.5f
        for (i in -14..14) {
            val t = i / 14f
            val topX = centerX + t * width * 0.45f
            val botX = centerX + t * width * 1.35f
            paint.strokeWidth = if (i % 3 == 0) 6f else 3f
            paint.color = when {
                i % 4 == 0 -> Color.argb(115, 76, 128, 58)
                i % 2 == 0 -> Color.argb(95, 118, 92, 64)
                else -> Color.argb(75, 48, 86, 40)
            }
            canvas.drawLine(topX, horizonY, botX, height.toFloat(), paint)
        }

        // Foreground grass tufts & pebble detail
        for (i in 0..90) {
            val px = ((i * 73 + 19) % width).toFloat()
            val py = horizonY + ((i * 47 + 11) % (height - horizonY).toInt()).toFloat()
            val depthScale = ((py - horizonY) / (height - horizonY)).coerceIn(0.2f, 1f)
            paint.color = if (i % 3 == 0) {
                Color.argb(145, 92, 146, 66)
            } else {
                Color.argb(120, 124, 96, 68)
            }
            canvas.drawRect(
                px,
                py,
                px + 10f * depthScale,
                py + 4f * depthScale,
                paint
            )
        }

        bitmap
    }

    suspend fun renderLightSceneBitmap(
        safeZoneLabel: String,
        width: Int = 640,
        height: Int = 420
    ): Bitmap = withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val horizonY = height * 0.58f

        // Night sky gradient
        paint.shader = LinearGradient(
            0f, 0f, 0f, horizonY,
            Color.rgb(9, 17, 34),
            Color.rgb(28, 44, 68),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), horizonY, paint)
        paint.shader = null

        // Stars
        paint.color = Color.argb(190, 225, 240, 255)
        for (i in 0..42) {
            val sx = ((i * 97 + 23) % width).toFloat()
            val sy = ((i * 53 + 13) % (horizonY * 0.72f).toInt()).toFloat()
            val sr = if (i % 5 == 0) 2.2f else 1.3f
            canvas.drawCircle(sx, sy, sr, paint)
        }

        // Distant mountain silhouette
        val mountainPath = Path().apply {
            moveTo(0f, horizonY)
            lineTo(width * 0.16f, horizonY - 38f)
            lineTo(width * 0.34f, horizonY - 18f)
            lineTo(width * 0.56f, horizonY - 46f)
            lineTo(width * 0.78f, horizonY - 22f)
            lineTo(width.toFloat(), horizonY - 36f)
            lineTo(width.toFloat(), horizonY)
            close()
        }
        paint.color = Color.rgb(22, 33, 52)
        canvas.drawPath(mountainPath, paint)

        // City buildings with lit windows (left & right flanks)
        val buildings = listOf(
            RectF(14f, horizonY - 140f, 76f, horizonY),
            RectF(82f, horizonY - 185f, 152f, horizonY),
            RectF(158f, horizonY - 115f, 212f, horizonY),
            RectF(428f, horizonY - 125f, 486f, horizonY),
            RectF(494f, horizonY - 190f, 566f, horizonY),
            RectF(572f, horizonY - 135f, 626f, horizonY)
        )
        buildings.forEachIndexed { bIdx, rect ->
            paint.color = Color.rgb(16, 24, 38)
            canvas.drawRect(rect, paint)
            val cols = ((rect.width() - 12f) / 12f).toInt().coerceAtLeast(2)
            val rows = ((rect.height() - 16f) / 14f).toInt().coerceAtLeast(3)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val lit = ((bIdx * 7 + r * 11 + c * 5) % 3) != 0
                    if (lit) {
                        paint.color = if ((r + c) % 4 == 0) {
                            Color.rgb(125, 211, 252)
                        } else {
                            Color.rgb(251, 191, 96)
                        }
                        val wx = rect.left + 8f + c * 11f
                        val wy = rect.top + 10f + r * 13f
                        if (wx + 6f < rect.right - 4f && wy + 7f < rect.bottom - 4f) {
                            canvas.drawRect(wx, wy, wx + 6f, wy + 7f, paint)
                        }
                    }
                }
            }
        }

        // Ground & asphalt road in perspective
        paint.color = Color.rgb(26, 34, 46)
        canvas.drawRect(0f, horizonY, width.toFloat(), height.toFloat(), paint)

        val roadPath = Path().apply {
            moveTo(width * 0.44f, horizonY)
            lineTo(width * 0.56f, horizonY)
            lineTo(width * 0.86f, height.toFloat())
            lineTo(width * 0.14f, height.toFloat())
            close()
        }
        paint.shader = LinearGradient(
            0f, horizonY, 0f, height.toFloat(),
            Color.rgb(42, 50, 62),
            Color.rgb(28, 34, 44),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(roadPath, paint)
        paint.shader = null

        // Road curbs
        paint.color = Color.rgb(156, 168, 184)
        paint.strokeWidth = 4f
        canvas.drawLine(width * 0.44f, horizonY, width * 0.14f, height.toFloat(), paint)
        canvas.drawLine(width * 0.56f, horizonY, width * 0.86f, height.toFloat(), paint)

        // Center dashed yellow line
        paint.color = Color.rgb(245, 196, 81)
        val dashes = 7
        for (d in 0 until dashes) {
            val t0 = d.toFloat() / dashes
            val t1 = (d + 0.55f) / dashes
            val y0 = horizonY + (height - horizonY) * (t0 * t0)
            val y1 = horizonY + (height - horizonY) * (t1 * t1)
            paint.strokeWidth = 2.5f + t0 * 5f
            canvas.drawLine(width * 0.5f, y0, width * 0.5f, y1, paint)
        }

        // Center crosshair
        paint.color = Color.argb(180, 255, 255, 255)
        paint.strokeWidth = 2f
        val cx = width * 0.5f
        val cy = horizonY - 18f
        canvas.drawLine(cx - 10f, cy, cx - 4f, cy, paint)
        canvas.drawLine(cx + 4f, cy, cx + 10f, cy, paint)
        canvas.drawLine(cx, cy - 10f, cx, cy - 4f, paint)
        canvas.drawLine(cx, cy + 4f, cx, cy + 10f, paint)

        // HUD Text overlays so sharpness loss from downscaling is obvious
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(165, 10, 16, 24)
        canvas.drawRoundRect(RectF(14f, height - 48f, 134f, height - 14f), 10f, 10f, paint)
        canvas.drawRoundRect(
            RectF(width - 134f, height - 48f, width - 14f, height - 14f),
            10f,
            10f,
            paint
        )

        paint.color = Color.WHITE
        paint.textSize = 22f
        paint.isFakeBoldText = true
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText(safeZoneLabel, width * 0.5f, 44f, paint)

        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("HP 200", 24f, height - 23f, paint)

        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("30 / 120", width - 24f, height - 23f, paint)

        bitmap
    }

    suspend fun processBitmapFallback(
        source: Bitmap,
        isLightMode: Boolean,
        textureLevel: Int,
        sharpPixels: Boolean,
        sharpDistance: Boolean,
        resolutionPercent: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        val w = source.width
        val h = source.height

        if (isLightMode) {
            val scale = (resolutionPercent.coerceIn(50, 90) / 100f)
            if (scale >= 0.99f) return@withContext source
            val dw = max(16, (w * scale).roundToInt())
            val dh = max(12, (h * scale).roundToInt())
            val small = Bitmap.createScaledBitmap(source, dw, dh, true)
            val up = Bitmap.createScaledBitmap(small, w, h, true)
            small.recycle()
            return@withContext up
        }

        if (textureLevel <= 0) return@withContext source

        val ratio = when (textureLevel) {
            1 -> 0.50f
            2 -> 0.25f
            3 -> 0.12f
            else -> 0.06f
        }

        if (!sharpDistance) {
            val dw = max(8, (w * ratio).roundToInt())
            val dh = max(6, (h * ratio).roundToInt())
            val small = Bitmap.createScaledBitmap(source, dw, dh, !sharpPixels)
            val up = Bitmap.createScaledBitmap(small, w, h, !sharpPixels)
            small.recycle()
            return@withContext if (!sharpPixels) applySoftBlurPass(up) else up
        }

        // sharpDistance ON: blend resolution by vertical position (top/far = blockier, bottom/near = sharper)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bands = 4
        val bandH = h / bands
        for (b in 0 until bands) {
            val yStart = b * bandH
            val yEnd = if (b == bands - 1) h else (b + 1) * bandH
            // Far (b=0) gets ~0.7x ratio (blockier), near (b=3) gets up to 2.4x ratio (sharper)
            val bandRatio = (ratio * (0.7f + b * 0.55f)).coerceIn(0.04f, 0.85f)
            val dw = max(6, (w * bandRatio).roundToInt())
            val dh = max(4, (h * bandRatio).roundToInt())
            val small = Bitmap.createScaledBitmap(source, dw, dh, !sharpPixels)
            val up = Bitmap.createScaledBitmap(small, w, h, !sharpPixels)
            small.recycle()
            val processedBand = if (!sharpPixels) applySoftBlurPass(up) else up
            canvas.save()
            canvas.clipRect(0, yStart, w, yEnd)
            canvas.drawBitmap(processedBand, 0f, 0f, null)
            canvas.restore()
            if (processedBand !== up) up.recycle()
            processedBand.recycle()
        }
        out
    }

    private fun applySoftBlurPass(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val half = Bitmap.createScaledBitmap(src, max(8, w / 2), max(6, h / 2), true)
        val smooth = Bitmap.createScaledBitmap(half, w, h, true)
        half.recycle()
        return smooth
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun createAgslPreviewShader(
        width: Float,
        height: Float,
        isLightMode: Boolean,
        textureLevel: Int,
        sharpPixels: Boolean,
        sharpDistance: Boolean,
        resolutionPercent: Int
    ): RuntimeShader {
        val shader = RuntimeShader(AGSL_PREVIEW_SHADER)
        shader.setFloatUniform("resolution", max(1f, width), max(1f, height))
        shader.setFloatUniform("isLightMode", if (isLightMode) 1f else 0f)
        val baseBlock = when {
            isLightMode -> ((100 - resolutionPercent.coerceIn(50, 100)) / 10f).coerceAtLeast(1f)
            textureLevel <= 0 -> 1f
            textureLevel == 1 -> 4f
            textureLevel == 2 -> 9f
            textureLevel == 3 -> 16f
            else -> 26f
        }
        shader.setFloatUniform("blockSize", baseBlock)
        shader.setFloatUniform("sharpPixels", if (sharpPixels) 1f else 0f)
        shader.setFloatUniform("sharpDistance", if (sharpDistance) 1f else 0f)
        return shader
    }

    private const val AGSL_PREVIEW_SHADER = """
        uniform shader content;
        uniform float2 resolution;
        uniform float isLightMode;
        uniform float blockSize;
        uniform float sharpPixels;
        uniform float sharpDistance;

        half4 main(float2 fragCoord) {
            if (blockSize <= 1.01) {
                return content.eval(fragCoord);
            }
            if (isLightMode > 0.5) {
                float step = max(1.0, blockSize * 0.65);
                half4 c0 = content.eval(fragCoord);
                half4 c1 = content.eval(fragCoord + float2(step, 0.0));
                half4 c2 = content.eval(fragCoord - float2(step, 0.0));
                half4 c3 = content.eval(fragCoord + float2(0.0, step));
                half4 c4 = content.eval(fragCoord - float2(0.0, step));
                return (c0 * 2.0 + c1 + c2 + c3 + c4) / 6.0;
            }
            float effectiveBlock = blockSize;
            if (sharpDistance > 0.5) {
                float ny = clamp(fragCoord.y / max(1.0, resolution.y), 0.0, 1.0);
                float band = floor(ny * 4.0) / 3.0;
                effectiveBlock = max(2.0, blockSize * (1.35 - band * 0.78));
            }
            float2 snapped = floor(fragCoord / effectiveBlock) * effectiveBlock + effectiveBlock * 0.5;
            if (sharpPixels > 0.5) {
                return content.eval(snapped);
            } else {
                float s = effectiveBlock * 0.35;
                half4 a = content.eval(snapped);
                half4 b = content.eval(fragCoord + float2(s, 0.0));
                half4 c = content.eval(fragCoord - float2(s, 0.0));
                half4 d = content.eval(fragCoord + float2(0.0, s));
                half4 e = content.eval(fragCoord - float2(0.0, s));
                return (a + b + c + d + e) * 0.2;
            }
        }
    """
}
