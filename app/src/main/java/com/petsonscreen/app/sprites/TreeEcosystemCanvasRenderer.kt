package com.petsonscreen.app.sprites

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.petsonscreen.app.engine.FallingFruitState
import com.petsonscreen.app.engine.FallingLeafState
import com.petsonscreen.app.engine.PondFishState
import com.petsonscreen.app.engine.PondRippleState
import com.petsonscreen.app.engine.TreeEcosystemState
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.TreeLeafShape
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object TreeEcosystemCanvasRenderer {

    private val bitmapPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
    )
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        treeBitmap: Bitmap,
        world: WorldInstance
    ) {
        val eco = world.treeEcosystem ?: return
        if (width <= 2f || height <= 2f) return

        val growthScale = 0.48f + 0.52f * world.growthProgress.coerceIn(0.25f, 1.0f)
        val pivotX = width * 0.50f
        val pivotY = height * 0.88f

        canvas.save()
        canvas.rotate(world.rotationDeg, pivotX, pivotY)
        canvas.scale(growthScale, growthScale, pivotX, pivotY)

        // 1. Tree + Pond base sprite
        bitmapPaint.alpha = (world.alpha * 255f).roundToInt().coerceIn(0, 255)
        canvas.drawBitmap(treeBitmap, null, RectF(0f, 0f, width, height), bitmapPaint)

        // 2. Pond water ripples
        val minDim = minOf(width, height)
        drawRipples(canvas, width, height, minDim, eco.ripples)

        // 3. Colorful fishes playing in the pond
        drawFishes(canvas, width, height, minDim, eco.fishes, eco.theme.pondHighlightColor)

        // 4. Slow one-by-one falling leaves
        drawLeaves(canvas, width, height, minDim, eco.leaves)

        // 5. Falling fruits & fish catch splashes
        drawFruits(canvas, width, height, minDim, eco.fruits)

        canvas.restore()
    }

    private fun drawRipples(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        ripples: List<PondRippleState>
    ) {
        ripples.forEach { ripple ->
            val p = ripple.progress.coerceIn(0f, 1f)
            val rx = ripple.maxRadiusFrac * minDim * (0.25f + 0.85f * p)
            val ry = rx * 0.42f
            val cx = ripple.xFrac * width
            val cy = ripple.yFrac * height
            strokePaint.color = ripple.color
            strokePaint.alpha = ((1f - p) * 165f).roundToInt().coerceIn(0, 255)
            strokePaint.strokeWidth = (minDim * 0.0055f).coerceIn(1f, 3.2f)
            canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, strokePaint)
        }
    }

    private fun drawFishes(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        fishes: List<PondFishState>,
        highlightColor: Int
    ) {
        fishes.forEach { fish ->
            val cx = fish.xFrac * width
            val waterY = fish.yFrac * height
            val cy = (fish.yFrac + fish.jumpOffsetFrac) * height
            val fishLen = minDim * 0.044f * fish.sizeScale
            val fishHalfW = fishLen * 0.34f
            val facingLeft = fish.vx < 0f
            val swimAngleDeg = (atan2(fish.vy, if (facingLeft) -fish.vx else fish.vx) * (180f / PI.toFloat()))
                .coerceIn(-24f, 24f)

            // Shadow on pond water while leaping
            if (fish.jumpOffsetFrac < -0.003f) {
                fillPaint.color = Color.argb(95, 8, 25, 58)
                val shadowRx = fishLen * 0.36f
                val shadowRy = fishHalfW * 0.45f
                canvas.drawOval(cx - shadowRx, waterY - shadowRy, cx + shadowRx, waterY + shadowRy, fillPaint)
            }

            canvas.save()
            canvas.translate(cx, cy)
            if (facingLeft) {
                canvas.scale(-1f, 1f)
            }
            val jumpTilt = (fish.jumpVel * 85f).coerceIn(-28f, 28f)
            canvas.rotate(swimAngleDeg + jumpTilt)

            val tailWag = sin(fish.tailPhase) * (fishHalfW * 0.72f)

            // Wagging tail fin
            val tailPath = Path().apply {
                moveTo(-fishLen * 0.38f, 0f)
                lineTo(-fishLen * 0.74f, -fishHalfW * 0.85f + tailWag * 0.55f)
                lineTo(-fishLen * 0.62f, tailWag * 0.45f)
                lineTo(-fishLen * 0.74f, fishHalfW * 0.85f + tailWag * 0.55f)
                close()
            }
            fillPaint.color = fish.accentColor
            fillPaint.alpha = 235
            canvas.drawPath(tailPath, fillPaint)

            // Side pectoral fins
            fillPaint.color = fish.accentColor
            fillPaint.alpha = 190
            canvas.drawOval(-fishLen * 0.08f, -fishHalfW * 1.15f, fishLen * 0.14f, -fishHalfW * 0.45f, fillPaint)
            canvas.drawOval(-fishLen * 0.08f, fishHalfW * 0.45f, fishLen * 0.14f, fishHalfW * 1.15f, fillPaint)

            // Koi body
            fillPaint.color = fish.primaryColor
            fillPaint.alpha = 255
            canvas.drawOval(-fishLen * 0.44f, -fishHalfW, fishLen * 0.46f, fishHalfW, fillPaint)

            // Koi contrasting markings
            fillPaint.color = fish.accentColor
            fillPaint.alpha = 230
            canvas.drawOval(-fishLen * 0.20f, -fishHalfW * 0.65f, fishLen * 0.16f, fishHalfW * 0.55f, fillPaint)

            // Bright eye
            fillPaint.color = Color.WHITE
            fillPaint.alpha = 255
            canvas.drawCircle(fishLen * 0.28f, -fishHalfW * 0.28f, (fishHalfW * 0.22f).coerceAtLeast(1.2f), fillPaint)
            fillPaint.color = Color.BLACK
            canvas.drawCircle(fishLen * 0.30f, -fishHalfW * 0.28f, (fishHalfW * 0.12f).coerceAtLeast(0.8f), fillPaint)

            canvas.restore()

            // Happy sparkle halo right after catching a fruit
            if (fish.happyTimer > 0f) {
                val p = 1f - (fish.happyTimer / 1.4f).coerceIn(0f, 1f)
                strokePaint.color = highlightColor
                strokePaint.alpha = ((1f - p) * 210f).roundToInt().coerceIn(0, 255)
                strokePaint.strokeWidth = (minDim * 0.005f).coerceIn(1f, 3f)
                val r = fishLen * (0.45f + p * 0.45f)
                canvas.drawCircle(cx, cy, r, strokePaint)
            }
        }
    }

    private fun drawLeaves(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        leaves: List<FallingLeafState>
    ) {
        leaves.forEach { leaf ->
            val cx = leaf.xFrac * width
            val cy = leaf.yFrac * height
            val r = (leaf.sizeFrac * minDim).coerceAtLeast(2.8f)
            val alphaInt = (leaf.alpha * 245f).roundToInt().coerceIn(0, 255)
            if (alphaInt <= 2) return@forEach

            canvas.save()
            canvas.translate(cx, cy)
            canvas.rotate(leaf.rotationDeg)
            fillPaint.color = leaf.color
            fillPaint.alpha = alphaInt

            when (leaf.shape) {
                TreeLeafShape.PETAL, TreeLeafShape.WISTERIA -> {
                    val path = Path().apply {
                        moveTo(0f, -r)
                        quadTo(r * 0.85f, -r * 0.15f, 0f, r)
                        quadTo(-r * 0.85f, -r * 0.15f, 0f, -r)
                        close()
                    }
                    canvas.drawPath(path, fillPaint)
                }
                TreeLeafShape.CRYSTAL, TreeLeafShape.STAR -> {
                    val path = Path().apply {
                        moveTo(0f, -r * 1.15f)
                        lineTo(r * 0.45f, 0f)
                        lineTo(0f, r * 1.15f)
                        lineTo(-r * 0.45f, 0f)
                        close()
                    }
                    canvas.drawPath(path, fillPaint)
                }
                TreeLeafShape.WILLOW, TreeLeafShape.PINE -> {
                    canvas.drawOval(-r * 0.35f, -r * 1.25f, r * 0.35f, r * 1.25f, fillPaint)
                }
                TreeLeafShape.MAPLE -> {
                    val path = Path().apply {
                        moveTo(0f, -r * 1.15f)
                        lineTo(r * 0.35f, -r * 0.30f)
                        lineTo(r * 1.10f, -r * 0.25f)
                        lineTo(r * 0.48f, r * 0.28f)
                        lineTo(r * 0.72f, r * 1.05f)
                        lineTo(0f, r * 0.55f)
                        lineTo(-r * 0.72f, r * 1.05f)
                        lineTo(-r * 0.48f, r * 0.28f)
                        lineTo(-r * 1.10f, -r * 0.25f)
                        lineTo(-r * 0.35f, -r * 0.30f)
                        close()
                    }
                    canvas.drawPath(path, fillPaint)
                }
                TreeLeafShape.CLASSIC -> {
                    val path = Path().apply {
                        moveTo(0f, -r * 1.1f)
                        quadTo(r * 0.95f, 0f, 0f, r * 1.1f)
                        quadTo(-r * 0.95f, 0f, 0f, -r * 1.1f)
                        close()
                    }
                    canvas.drawPath(path, fillPaint)
                }
            }

            canvas.restore()
        }
    }

    private fun drawFruits(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        fruits: List<FallingFruitState>
    ) {
        fruits.forEach { fruit ->
            val cx = fruit.xFrac * width
            val cy = fruit.yFrac * height

            if (fruit.caughtSplashTimer >= 0f) {
                val p = (fruit.caughtSplashTimer / 0.55f).coerceIn(0f, 1f)
                val burstR = minDim * (0.018f + 0.045f * p)
                val alpha = ((1f - p) * 240f).roundToInt().coerceIn(0, 255)
                fillPaint.color = fruit.glowColor
                fillPaint.alpha = alpha
                val dotR = (minDim * 0.008f * (1f - 0.5f * p)).coerceAtLeast(1.4f)
                for (k in 0 until 6) {
                    val ang = (k / 6f) * 2f * PI.toFloat() + p * 0.7f
                    val sx = cx + cos(ang) * burstR
                    val sy = cy - p * minDim * 0.025f + sin(ang) * (burstR * 0.6f)
                    canvas.drawCircle(sx, sy, dotR, fillPaint)
                }
                return@forEach
            }

            val budProgress = (fruit.ageSec / fruit.budDurationSec).coerceIn(0f, 1f)
            val baseRadius = (minDim * 0.016f).coerceAtLeast(3.2f) * (0.35f + 0.65f * budProgress)

            // Soft luminous halo
            fillPaint.color = fruit.glowColor
            fillPaint.alpha = 115
            canvas.drawCircle(cx, cy, baseRadius * 1.55f, fillPaint)

            // Fruit sphere
            fillPaint.color = fruit.color
            fillPaint.alpha = 255
            canvas.drawCircle(cx, cy, baseRadius, fillPaint)

            // Tiny leaf stem on top
            fillPaint.color = Color.argb(235, 76, 175, 80)
            canvas.drawOval(
                cx - baseRadius * 0.15f,
                cy - baseRadius * 1.35f,
                cx + baseRadius * 0.55f,
                cy - baseRadius * 0.75f,
                fillPaint
            )

            // Specular highlight
            fillPaint.color = Color.WHITE
            fillPaint.alpha = 215
            canvas.drawCircle(cx - baseRadius * 0.30f, cy - baseRadius * 0.30f, baseRadius * 0.28f, fillPaint)
        }
    }
}
