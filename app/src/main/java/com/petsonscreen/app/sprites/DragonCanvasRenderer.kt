package com.petsonscreen.app.sprites

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import com.petsonscreen.app.dragons.DragonBreathParticle
import com.petsonscreen.app.dragons.DragonClipAnchors
import com.petsonscreen.app.dragons.DragonFlightState
import com.petsonscreen.app.dragons.DragonSkeletalPose
import com.petsonscreen.app.dragons.DragonSheetMeta
import com.petsonscreen.app.dragons.DragonThemeSpec
import com.petsonscreen.app.engine.WorldInstance
import kotlin.math.roundToInt

object DragonCanvasRenderer {

    private val bitmapPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
    )
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val sharedPath = Path()
    private val sharedRect = RectF()
    private val fallbackSrcRect = Rect()

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        dragonBitmap: Bitmap,
        world: WorldInstance,
        frameAssets: DragonVariantAssets? = DragonRigCache.getRigCachedOrNull(world.variantIndex),
        riderWorld: WorldInstance? = null,
        riderBitmap: Bitmap? = null,
        riderRigAssets: CharacterRigAssets? = null
    ) {
        val state = world.dragonState ?: return
        if (width <= 2f || height <= 2f) return

        val minDim = minOf(width, height)
        val pose = state.skeletalPose
        val spec = state.spec
        val meta = frameAssets?.meta ?: DragonSheetMeta()
        val anchors = meta.anchorsFor(pose.activeClip)

        // Preserve exact 382:156 (~2.45:1) normalized sprite aspect ratio centered cleanly inside the overlay bounds
        val aspect = meta.aspectRatio
        val drawW: Float
        val drawH: Float
        if (width / height > aspect) {
            drawH = height
            drawW = drawH * aspect
        } else {
            drawW = width
            drawH = drawW / aspect
        }
        val frameLeft = (width - drawW) * 0.5f
        val frameTop = (height - drawH) * 0.5f

        // 1. Dynamic ground shadow under the dragon's feet (center-left of frame where dragon stands)
        val shadowCx = frameLeft + drawW * 0.36f
        val shadowCy = frameTop + drawH * (0.91f + (1f - pose.altitudeFrac) * 0.02f)
        val shadowRx = drawW * 0.20f * pose.shadowScale
        val shadowRy = drawH * 0.068f * pose.shadowScale
        val shadowA = (pose.shadowAlpha * 255f * world.alpha).roundToInt().coerceIn(0, 255)
        if (shadowA > 4) {
            fillPaint.color = Color.argb(shadowA, 10, 14, 28)
            canvas.drawOval(shadowCx - shadowRx, shadowCy - shadowRy, shadowCx + shadowRx, shadowCy + shadowRy, fillPaint)
        }

        val rootAlpha = (world.alpha * 255f).roundToInt().coerceIn(0, 255)
        bitmapPaint.alpha = rootAlpha
        bitmapPaint.colorFilter = null

        // 2. Horizontal mirror when facing left (all sprite sheet frames face right!)
        canvas.save()
        if (world.shouldFlipHorizontal) {
            canvas.scale(-1f, 1f, width * 0.50f, height * 0.50f)
        }

        // 3. Trajectory pitch banking + subtle vertical wingbeat bob around dragon chest
        val pivotX = frameLeft + drawW * 0.38f
        val pivotY = frameTop + drawH * 0.52f
        val rootOffsetY = pose.bodyBobYFrac * drawH

        canvas.save()
        canvas.translate(pivotX, pivotY + rootOffsetY)
        canvas.rotate(pose.bodyPitchDeg)
        canvas.scale(pose.scaleX, pose.scaleY)
        canvas.translate(-pivotX, -pivotY)

        // Dive speed wind streaks streaming gracefully behind dragon's wings during aerial dives
        if (pose.diveIntensity > 0.06f) {
            drawDiveWindStreaks(canvas, frameLeft, frameTop, drawW, drawH, pose.diveIntensity * world.alpha, spec)
        }

        // 4. Draw true per-variant painted sprite sheet frame!
        sharedRect.set(frameLeft, frameTop, frameLeft + drawW, frameTop + drawH)
        if (frameAssets != null) {
            val srcRect = frameAssets.srcRectFor(pose.activeClip, pose.frameIndex)
            canvas.drawBitmap(frameAssets.sheetBitmap, srcRect, sharedRect, bitmapPaint)
        } else {
            fallbackSrcRect.set(0, 0, dragonBitmap.width, dragonBitmap.height)
            val iconSize = drawH * 0.86f
            sharedRect.set(
                width * 0.5f - iconSize * 0.5f,
                height * 0.5f - iconSize * 0.5f,
                width * 0.5f + iconSize * 0.5f,
                height * 0.5f + iconSize * 0.5f
            )
            canvas.drawBitmap(dragonBitmap, fallbackSrcRect, sharedRect, bitmapPaint)
        }

        // Elemental eye gleam during roaring, diving, or takeoff surge
        if (pose.breathIntensity > 0.08f ||
            state.flightState == DragonFlightState.TAKING_OFF ||
            state.flightState == DragonFlightState.DIVING
        ) {
            val eyePx = frameLeft + anchors.eyeX * drawW
            val eyePy = frameTop + anchors.eyeY * drawH
            val gleamStrength = maxOf(pose.breathIntensity, pose.diveIntensity * 0.7f, 0.35f)
            val glowAlpha = ((0.25f + 0.50f * gleamStrength) * world.alpha * 255f)
                .roundToInt().coerceIn(0, 190)
            fillPaint.color = Color.argb(
                glowAlpha,
                Color.red(spec.glowColor),
                Color.green(spec.glowColor),
                Color.blue(spec.glowColor)
            )
            canvas.drawCircle(eyePx, eyePy, minDim * 0.015f, fillPaint)
        }

        // 5. Mounted Human Character drawn neatly seated on the dragon's back with golden leather reins
        val saddleX = frameLeft + anchors.saddleX * drawW
        val saddleY = frameTop + anchors.saddleY * drawH
        val reinX = frameLeft + anchors.reinX * drawW
        val reinY = frameTop + anchors.reinY * drawH

        if (riderWorld != null && riderBitmap != null) {
            val riderRatio = (riderWorld.scaleMultiplier / world.scaleMultiplier.coerceAtLeast(0.5f))
                .coerceIn(0.62f, 1.25f)
            val riderSize = drawH * 0.66f * riderRatio

            val (handX, handY) = CharacterCanvasRenderer.drawMountedRider(
                canvas = canvas,
                saddleX = saddleX,
                saddleY = saddleY - drawH * 0.03f,
                riderSizePx = riderSize,
                riderWorld = riderWorld,
                fallbackBitmap = riderBitmap,
                rigAssets = riderRigAssets,
                dragonPitchDeg = pose.bodyPitchDeg,
                alpha = world.alpha
            )

            val reinsAlpha = (world.alpha * 235f).roundToInt().coerceIn(0, 255)
            strokePaint.color = Color.argb(reinsAlpha, 224, 168, 62)
            strokePaint.strokeWidth = (minDim * 0.0085f).coerceIn(1.8f, 4.2f)
            sharedPath.reset()
            sharedPath.moveTo(handX, handY)
            sharedPath.quadTo(
                (handX + reinX) * 0.5f,
                maxOf(handY, reinY) + drawH * 0.032f,
                reinX,
                reinY
            )
            canvas.drawPath(sharedPath, strokePaint)

            fillPaint.color = Color.argb(reinsAlpha, 255, 215, 110)
            canvas.drawCircle(reinX, reinY, minDim * 0.010f, fillPaint)
        }

        // 6. Subtle elemental glow & flying sparks complementing the sheet's painted flame/energy stream
        if (pose.breathIntensity > 0.05f) {
            drawMouthSparkHalo(canvas, frameLeft, frameTop, drawW, drawH, minDim, anchors, pose.breathIntensity, spec)
        }
        if (state.breathParticles.isNotEmpty()) {
            drawBreathParticlesOnly(canvas, frameLeft, frameTop, drawW, drawH, minDim, state.breathParticles)
        }

        canvas.restore() // end body root transform
        canvas.restore() // end horizontal mirror

        // 7. Unflipped comic speech bubble above the dragon's head
        val speech = pose.speechBubbleText
        if (!speech.isNullOrBlank() && pose.speechBubbleAlpha > 0.05f && !world.isMenuOpen) {
            drawSpeechBubble(
                canvas = canvas,
                width = width,
                height = height,
                minDim = minDim,
                text = speech,
                alphaFrac = pose.speechBubbleAlpha,
                facingRight = world.facingRight,
                rootOffsetY = rootOffsetY,
                accentColor = spec.primaryColor
            )
        }
    }

    private fun drawDiveWindStreaks(
        canvas: Canvas,
        frameLeft: Float,
        frameTop: Float,
        drawW: Float,
        drawH: Float,
        intensity: Float,
        spec: DragonThemeSpec
    ) {
        val alpha = (intensity * 165f).roundToInt().coerceIn(0, 210)
        strokePaint.color = Color.argb(
            alpha,
            Color.red(spec.secondaryColor),
            Color.green(spec.secondaryColor),
            Color.blue(spec.secondaryColor)
        )
        strokePaint.strokeWidth = (drawH * 0.014f).coerceIn(1.5f, 3.2f)
        val offsets = arrayOf(
            floatArrayOf(0.06f, 0.22f, 0.24f, 0.26f),
            floatArrayOf(0.02f, 0.42f, 0.21f, 0.46f),
            floatArrayOf(0.08f, 0.68f, 0.25f, 0.72f)
        )
        for (o in offsets) {
            canvas.drawLine(
                frameLeft + drawW * o[0],
                frameTop + drawH * o[1],
                frameLeft + drawW * o[2],
                frameTop + drawH * o[3],
                strokePaint
            )
        }
    }

    private fun drawMouthSparkHalo(
        canvas: Canvas,
        frameLeft: Float,
        frameTop: Float,
        drawW: Float,
        drawH: Float,
        minDim: Float,
        anchors: DragonClipAnchors,
        intensity: Float,
        spec: DragonThemeSpec
    ) {
        val mx = frameLeft + anchors.mouthX * drawW
        val my = frameTop + anchors.mouthY * drawH
        fillPaint.color = Color.argb(
            (intensity * 115f).roundToInt().coerceIn(0, 145),
            Color.red(spec.glowColor),
            Color.green(spec.glowColor),
            Color.blue(spec.glowColor)
        )
        canvas.drawCircle(mx, my, minDim * 0.042f * intensity, fillPaint)
    }

    private fun drawBreathParticlesOnly(
        canvas: Canvas,
        frameLeft: Float,
        frameTop: Float,
        drawW: Float,
        drawH: Float,
        minDim: Float,
        particles: List<DragonBreathParticle>
    ) {
        particles.forEach { pt ->
            val lifeT = (pt.ageSec / pt.lifeSec).coerceIn(0f, 1f)
            val fade = if (lifeT < 0.15f) lifeT / 0.15f else 1f - ((lifeT - 0.15f) / 0.85f)
            val alpha = (fade * 225f).roundToInt().coerceIn(0, 255)
            if (alpha <= 4) return@forEach

            val cx = frameLeft + pt.xFrac * drawW
            val cy = frameTop + pt.yFrac * drawH
            val sz = (pt.sizeFrac * minDim).coerceAtLeast(2.0f)
            fillPaint.color = Color.argb(alpha, Color.red(pt.color), Color.green(pt.color), Color.blue(pt.color))

            if (pt.isRingOrStar) {
                canvas.save()
                canvas.translate(cx, cy)
                canvas.rotate(pt.rotDeg)
                sharedPath.reset()
                sharedPath.moveTo(0f, -sz)
                sharedPath.lineTo(sz * 0.35f, -sz * 0.35f)
                sharedPath.lineTo(sz, 0f)
                sharedPath.lineTo(sz * 0.35f, sz * 0.35f)
                sharedPath.lineTo(0f, sz)
                sharedPath.lineTo(-sz * 0.35f, sz * 0.35f)
                sharedPath.lineTo(-sz, 0f)
                sharedPath.lineTo(-sz * 0.35f, -sz * 0.35f)
                sharedPath.close()
                canvas.drawPath(sharedPath, fillPaint)
                canvas.restore()
            } else {
                canvas.drawCircle(cx, cy, sz, fillPaint)
                fillPaint.color = Color.argb((alpha * 0.60f).roundToInt(), 255, 255, 235)
                canvas.drawCircle(cx, cy, sz * 0.45f, fillPaint)
            }
        }
    }

    private fun drawSpeechBubble(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        text: String,
        alphaFrac: Float,
        facingRight: Boolean,
        rootOffsetY: Float,
        accentColor: Int
    ) {
        val alpha = (alphaFrac * 245f).roundToInt().coerceIn(0, 255)
        val fontSize = (minDim * 0.056f).coerceIn(11f, 22f)
        textPaint.textSize = fontSize
        textPaint.color = Color.argb(alpha, 24, 26, 36)

        val padH = fontSize * 0.72f
        val padV = fontSize * 0.42f
        val measuredW = textPaint.measureText(text)
        val boxW = (measuredW + padH * 2f).coerceAtMost(width * 0.90f)
        val boxH = fontSize + padV * 2f

        val headFocusX = if (facingRight) width * 0.56f else width * 0.44f
        val cx = headFocusX.coerceIn(
            boxW * 0.5f + 2f,
            (width - boxW * 0.5f - 2f).coerceAtLeast(boxW * 0.5f + 2f)
        )
        val topY = (height * 0.05f + rootOffsetY * 0.45f).coerceIn(2f, (height * 0.24f).coerceAtLeast(4f))

        sharedRect.set(cx - boxW * 0.5f, topY, cx + boxW * 0.5f, topY + boxH)
        val cornerR = boxH * 0.45f
        fillPaint.color = Color.argb(alpha, 255, 252, 246)
        canvas.drawRoundRect(sharedRect, cornerR, cornerR, fillPaint)

        strokePaint.color = Color.argb(
            alpha,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        strokePaint.strokeWidth = (fontSize * 0.11f).coerceIn(1.5f, 3.2f)
        canvas.drawRoundRect(sharedRect, cornerR, cornerR, strokePaint)

        val tailTipY = topY + boxH + fontSize * 0.34f
        sharedPath.reset()
        sharedPath.moveTo(cx - fontSize * 0.24f, topY + boxH - 1f)
        sharedPath.lineTo(cx, tailTipY)
        sharedPath.lineTo(cx + fontSize * 0.24f, topY + boxH - 1f)
        sharedPath.close()
        fillPaint.color = Color.argb(alpha, 255, 252, 246)
        canvas.drawPath(sharedPath, fillPaint)

        val fm = textPaint.fontMetrics
        val textBaselineY = topY + boxH * 0.5f - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, cx, textBaselineY, textPaint)
    }
}
