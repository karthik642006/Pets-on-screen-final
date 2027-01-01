package com.petsonscreen.app.sprites

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.petsonscreen.app.engine.WaterfallDropletState
import com.petsonscreen.app.engine.WaterfallMistState
import com.petsonscreen.app.engine.WaterfallRippleState
import com.petsonscreen.app.engine.WaterfallState
import com.petsonscreen.app.engine.WaterfallStreakState
import com.petsonscreen.app.engine.WorldInstance
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object WaterfallCanvasRenderer {

    private val bitmapPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
    )
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        waterfallBitmap: Bitmap,
        world: WorldInstance
    ) {
        val state = world.waterfallState ?: return
        if (width <= 2f || height <= 2f) return

        val pivotX = width * 0.50f
        val pivotY = height * 0.50f

        canvas.save()
        canvas.rotate(world.rotationDeg, pivotX, pivotY)

        // 1. Painterly Waterfall base sprite (keep crisp clouds & cliffs)
        bitmapPaint.alpha = (world.alpha * 255f).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(waterfallBitmap, null, RectF(0f, 0f, width, height), bitmapPaint)

        val minDim = minOf(width, height)

        // 2. Flowing luminous water shimmer streaks down the cascade
        drawStreaks(canvas, width, height, minDim, state.streaks)

        // 3. Soft expanding mist puffs around the splash clouds at the base
        drawMist(canvas, width, height, minDim, state.mistPuffs)

        // 4. Concentric splash foam ripples at base
        drawRipples(canvas, width, height, minDim, state.ripples)

        // 5. Sparkling plunging droplets and spray bursts
        drawDroplets(canvas, width, height, minDim, state.droplets, state.elapsedSec)

        canvas.restore()
    }

    private fun drawStreaks(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        streaks: List<WaterfallStreakState>
    ) {
        streaks.forEach { s ->
            val x = s.xFrac * width
            val yTop = s.yFrac * height
            val yBot = (s.yFrac + s.lengthFrac) * height
            val edgeFade = sin((s.yFrac.coerceIn(0.14f, 0.84f) - 0.14f) / 0.70f * PI.toFloat())
                .coerceIn(0f, 1f)
            val alpha = (s.alpha * edgeFade * 215f).roundToInt().coerceIn(0, 255)
            if (alpha <= 4) return@forEach

            strokePaint.color = s.color
            strokePaint.alpha = alpha
            strokePaint.strokeWidth = (s.widthFrac * minDim).coerceIn(1.1f, 3.6f)
            canvas.drawLine(x, yTop, x + s.tiltFrac * width, yBot, strokePaint)
        }
    }

    private fun drawMist(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        puffs: List<WaterfallMistState>
    ) {
        puffs.forEach { puff ->
            val p = puff.progress.coerceIn(0f, 1f)
            val fade = sin(p * PI.toFloat()).coerceIn(0f, 1f)
            val alpha = (fade * 88f).roundToInt().coerceIn(0, 255)
            if (alpha <= 2) return@forEach

            val cx = puff.xFrac * width
            val cy = (puff.yFrac - p * 0.045f) * height
            val rx = puff.radiusFrac * minDim * (0.65f + 0.60f * p)
            val ry = rx * 0.62f

            fillPaint.color = Color.argb(alpha, 232, 248, 255)
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, fillPaint)
        }
    }

    private fun drawRipples(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        ripples: List<WaterfallRippleState>
    ) {
        ripples.forEach { r ->
            val p = r.progress.coerceIn(0f, 1f)
            val alpha = ((1f - p) * 145f).roundToInt().coerceIn(0, 255)
            if (alpha <= 3) return@forEach

            val cx = r.xFrac * width
            val cy = r.yFrac * height
            val rx = r.maxRadiusFrac * minDim * (0.28f + 0.85f * p)
            val ry = rx * 0.36f
            strokePaint.color = r.color
            strokePaint.alpha = alpha
            strokePaint.strokeWidth = (minDim * 0.0045f).coerceIn(1f, 2.5f)
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, strokePaint)
        }
    }

    private fun drawDroplets(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        droplets: List<WaterfallDropletState>,
        elapsedSec: Float
    ) {
        droplets.forEach { d ->
            val cx = d.xFrac * width
            val cy = d.yFrac * height
            val r = (d.radiusFrac * minDim).coerceAtLeast(1.3f)
            val twinkle = 0.65f + 0.35f * cos(elapsedSec * 7.5f + d.phase)
            val alpha = (d.alpha * twinkle * 235f).roundToInt().coerceIn(0, 255)
            if (alpha <= 4) return@forEach

            // Soft azure glow
            fillPaint.color = Color.argb((alpha * 0.45f).roundToInt(), 128, 226, 255)
            canvas.drawCircle(cx, cy, r * 1.7f, fillPaint)

            // Crisp bright droplet core
            fillPaint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawCircle(cx, cy, r, fillPaint)
        }
    }
}
