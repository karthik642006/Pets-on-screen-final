package com.petsonscreen.app.sprites

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.petsonscreen.app.characters.CharacterAnimState
import com.petsonscreen.app.characters.CharacterEmotion
import com.petsonscreen.app.characters.CharacterPropMode
import com.petsonscreen.app.characters.CharacterRigMeta
import com.petsonscreen.app.characters.CharacterSkeletalPose
import com.petsonscreen.app.engine.CharacterActionState
import com.petsonscreen.app.engine.CharacterParticle
import com.petsonscreen.app.engine.CharacterParticleKind
import com.petsonscreen.app.engine.CharacterRingEffect
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.CharacterActionStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object CharacterCanvasRenderer {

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

    fun draw(
        canvas: Canvas,
        width: Float,
        height: Float,
        characterBitmap: Bitmap,
        world: WorldInstance,
        rigAssets: CharacterRigAssets? = CharacterRigCache.getRigCachedOrNull(world.variantIndex)
    ) {
        val state = world.characterState ?: return
        if (width <= 2f || height <= 2f) return

        val minDim = minOf(width, height)
        val spec = state.spec
        val pose = state.skeletalPose
        val feetX = width * 0.50f
        val feetY = height * 0.92f

        // 1. Dynamic ground shadow shrinks nicely during leaps or levitation
        val liftRatio = (-(pose.hopYFrac + pose.bodyBobYFrac) / 0.18f).coerceIn(0f, 1f)
        val shadowRx = minDim * 0.24f * (1f - 0.36f * liftRatio)
        val shadowRy = minDim * 0.044f * (1f - 0.36f * liftRatio)
        fillPaint.color = Color.argb((78f * (1f - 0.45f * liftRatio)).roundToInt(), 12, 16, 30)
        canvas.drawOval(feetX - shadowRx, feetY - shadowRy, feetX + shadowRx, feetY + shadowRy, fillPaint)

        // 2. Facing horizontal mirror block for character body, props, and directional VFX
        canvas.save()
        if (world.shouldFlipHorizontal) {
            canvas.scale(-1f, 1f, width * 0.50f, height * 0.50f)
        }

        // Back-layer conjured props (King's Royal Throne, Witch's Swirling Portal) + ambient aura & rings
        drawBackProps(canvas, width, height, minDim, state, pose)
        drawStyleAuraBehind(canvas, width, height, minDim, state)
        drawRings(canvas, width, height, minDim, state.rings)

        // 3. Articulated Skeletal Character Sprite
        val rootOffsetY = (pose.hopYFrac + pose.bodyBobYFrac) * height
        canvas.save()
        canvas.translate(feetX, feetY + rootOffsetY)
        canvas.rotate(pose.bodyTiltDeg)
        canvas.scale(pose.scaleX, pose.scaleY)
        canvas.translate(-feetX, -feetY)

        bitmapPaint.alpha = (world.alpha * 255f).roundToInt().coerceIn(0, 255)
        if (rigAssets != null) {
            drawArticulatedRig(canvas, width, height, minDim, rigAssets, pose, state)
        } else {
            canvas.drawBitmap(characterBitmap, null, RectF(0f, 0f, width, height), bitmapPaint)
        }

        // Camera flash starburst for Fox Explorer
        if (state.flashIntensity > 0.02f && spec.style == CharacterActionStyle.CAMERA_SNAP) {
            drawCameraFlashBurst(canvas, width * 0.36f, height * 0.40f, minDim, state.flashIntensity)
        }
        canvas.restore()

        // Front conjured props (Dryad watering can & flower sprout, Explorer binoculars)
        drawFrontProps(canvas, width, height, minDim, pose)

        // Foreground style particles (sparks, potion bubbles, arrows, fireflies, notes, hearts)
        drawParticles(canvas, width, height, minDim, state.particles)

        canvas.restore()

        // 4. Unflipped comic speech / "Zzz" bubble above head so text always reads left-to-right
        val speech = pose.speechBubbleText
        if (!speech.isNullOrBlank() && pose.speechBubbleAlpha > 0.05f && !world.isMenuOpen) {
            drawSpeechBubble(
                canvas = canvas,
                width = width,
                height = height,
                minDim = minDim,
                text = speech,
                alphaFrac = pose.speechBubbleAlpha,
                rootOffsetY = rootOffsetY,
                accentColor = spec.primaryColor
            )
        }
    }

    /**
     * Renders the human companion straddling the dragon saddle inside the dragon's
     * forward (+X) local coordinate frame and returns the rider's raised rein-hand
     * coordinates in the same local space so golden leather reins connect accurately.
     */
    fun drawMountedRider(
        canvas: Canvas,
        saddleX: Float,
        saddleY: Float,
        riderSizePx: Float,
        riderWorld: WorldInstance,
        fallbackBitmap: Bitmap,
        rigAssets: CharacterRigAssets? = CharacterRigCache.getRigCachedOrNull(riderWorld.variantIndex),
        dragonPitchDeg: Float = 0f,
        alpha: Float = 1f
    ): Pair<Float, Float> {
        val state = riderWorld.characterState ?: return (saddleX to saddleY)
        val pose = state.skeletalPose

        // Stabilize upright lean slightly against dragon's climb/dive pitch
        val riderTiltDeg = -dragonPitchDeg * 0.45f + pose.bodyTiltDeg * 0.55f

        canvas.save()
        canvas.translate(saddleX, saddleY)
        canvas.rotate(riderTiltDeg)
        // Human sprites face left (-X) by default; flip horizontally so rider faces dragon's +X forward heading
        canvas.scale(-1f, 1f)
        // Anchor rider hips/pelvis (x=0.50, y=0.69) right onto the saddle point
        canvas.translate(-riderSizePx * 0.50f, -riderSizePx * 0.69f + pose.bodyBobYFrac * riderSizePx)

        bitmapPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        if (rigAssets != null) {
            drawArticulatedRig(canvas, riderSizePx, riderSizePx, riderSizePx, rigAssets, pose, state)
        } else {
            canvas.drawBitmap(fallbackBitmap, null, RectF(0f, 0f, riderSizePx, riderSizePx), bitmapPaint)
        }
        canvas.restore()

        // Compute forward rein-hand position rotated by riderTiltDeg relative to saddle
        val localHandX = riderSizePx * 0.14f
        val localHandY = -riderSizePx * 0.18f
        val rad = riderTiltDeg * (PI.toFloat() / 180f)
        val cosR = cos(rad)
        val sinR = sin(rad)
        val handX = saddleX + localHandX * cosR - localHandY * sinR
        val handY = saddleY + localHandX * sinR + localHandY * cosR
        return handX to handY
    }

    private fun drawArticulatedRig(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        rig: CharacterRigAssets,
        pose: CharacterSkeletalPose,
        state: CharacterActionState
    ) {
        val meta = rig.meta

        fun drawPart(
            key: String,
            angleDeg: Float,
            offXFrac: Float = 0f,
            offYFrac: Float = 0f,
            extraInside: (() -> Unit)? = null
        ) {
            val partMeta = meta.parts[key] ?: return
            val bmp = rig.parts[key] ?: return
            canvas.save()
            canvas.translate(offXFrac * width, offYFrac * height)
            canvas.rotate(angleDeg, partMeta.pivotX * width, partMeta.pivotY * height)
            sharedRect.set(
                partMeta.boundsLeft * width,
                partMeta.boundsTop * height,
                partMeta.boundsRight * width,
                partMeta.boundsBottom * height
            )
            canvas.drawBitmap(bmp, null, sharedRect, bitmapPaint)
            extraInside?.invoke()
            canvas.restore()
        }

        val torsoAngle = pose.torsoAngleDeg

        // 1. Back layer: flowing capes, hair locks, quivers, ribbons
        drawPart("back", pose.backAngleDeg + torsoAngle * 0.45f)

        // 2. Legs articulated independently around hip pivots
        drawPart("leg_l", pose.legLAngleDeg, 0f, pose.legLOffsetYFrac)
        drawPart("leg_r", pose.legRAngleDeg, 0f, pose.legROffsetYFrac)

        // 3. Torso
        drawPart("torso", torsoAngle)

        // 4. Far/trailing arm
        drawPart("arm_r", pose.armRAngleDeg + torsoAngle * 0.3f, pose.armROffsetXFrac, pose.armROffsetYFrac)

        // 5. Head + dynamic blink, eye gaze, brows & mouth expressions
        drawPart("head", pose.headAngleDeg + torsoAngle * 0.4f, 0f, pose.headOffsetYFrac) {
            drawDynamicFaceOverlay(canvas, width, height, minDim, meta, pose, state.animState)
        }

        // 6. Foreground weapon/tool arm (Hammer, Flask, Scepter, Coconut, Bow, Lantern, Spear, Harp, Camera)
        drawPart("arm_l", pose.armLAngleDeg + torsoAngle * 0.3f, pose.armLOffsetXFrac, pose.armLOffsetYFrac)

        // 7. Fox companion on Fox Explorer (#10)
        val compMeta = meta.parts["companion"]
        val compBmp = rig.parts["companion"]
        if (compMeta != null && compBmp != null) {
            canvas.save()
            val px = compMeta.pivotX * width
            val py = compMeta.pivotY * height
            canvas.translate(0f, pose.companionHopFrac * height)
            canvas.rotate(pose.companionAngleDeg, px, py)
            canvas.scale(pose.companionScale, pose.companionScale, px, py)
            sharedRect.set(
                compMeta.boundsLeft * width,
                compMeta.boundsTop * height,
                compMeta.boundsRight * width,
                compMeta.boundsBottom * height
            )
            canvas.drawBitmap(compBmp, null, sharedRect, bitmapPaint)
            canvas.restore()
        }
    }

    private fun drawDynamicFaceOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        meta: CharacterRigMeta,
        pose: CharacterSkeletalPose,
        animState: CharacterAnimState
    ) {
        val eyeR = (meta.eyeRadiusFrac * minDim).coerceAtLeast(2.2f)
        val lx = meta.eyeLeftX * width
        val ly = meta.eyeLeftY * height
        val rx = meta.eyeRightX * width
        val ry = meta.eyeRightY * height

        if (!meta.hasGlasses) {
            val isFoxExplorer = (meta.id == 10)
            val isSmilingEyes = (meta.id == 9)

            if (!isSmilingEyes) {
                val closeFrac = pose.eyeCloseFrac.coerceIn(0f, 1f)
                if (closeFrac > 0.06f) {
                    // Blink / Sleep eyelid cover matching character skin tone
                    drawEyelid(canvas, lx, ly, eyeR, meta.skinRgb, closeFrac)
                    if (!isFoxExplorer) {
                        // Explorer's artwork right eye is already a cute closed wink (^)
                        drawEyelid(canvas, rx, ry, eyeR, meta.skinRgb, closeFrac)
                    }
                } else {
                    // Subtle live pupil glint shifting as character looks around
                    val gx = pose.eyeGazeXFrac * eyeR * 0.34f
                    val gy = pose.eyeGazeYFrac * eyeR * 0.28f
                    fillPaint.color = Color.argb(185, 255, 255, 255)
                    canvas.drawCircle(lx - eyeR * 0.25f + gx, ly - eyeR * 0.25f + gy, eyeR * 0.24f, fillPaint)
                    if (!isFoxExplorer) {
                        canvas.drawCircle(rx - eyeR * 0.25f + gx, ry - eyeR * 0.25f + gy, eyeR * 0.24f, fillPaint)
                    }
                }
            }

            // Expressive eyebrows above eyes on heightened emotions
            if (pose.emotion != CharacterEmotion.NEUTRAL && animState != CharacterAnimState.SLEEPING) {
                strokePaint.color = Color.argb(190, 68, 36, 24)
                strokePaint.strokeWidth = (eyeR * 0.30f).coerceIn(1.5f, 4f)
                val browW = eyeR * 1.05f
                when (pose.emotion) {
                    CharacterEmotion.SURPRISED -> {
                        canvas.drawArc(lx - browW, ly - eyeR * 1.75f, lx + browW, ly - eyeR * 0.95f, 200f, 140f, false, strokePaint)
                        canvas.drawArc(rx - browW, ry - eyeR * 1.75f, rx + browW, ry - eyeR * 0.95f, 200f, 140f, false, strokePaint)
                    }
                    CharacterEmotion.SAD -> {
                        canvas.drawLine(lx - browW, ly - eyeR * 1.15f, lx + browW * 0.7f, ly - eyeR * 1.50f, strokePaint)
                        canvas.drawLine(rx - browW * 0.7f, ry - eyeR * 1.50f, rx + browW, ry - eyeR * 1.15f, strokePaint)
                    }
                    CharacterEmotion.EXCITED, CharacterEmotion.HAPPY -> {
                        canvas.drawLine(lx - browW * 0.8f, ly - eyeR * 1.45f, lx + browW * 0.8f, ly - eyeR * 1.55f, strokePaint)
                        canvas.drawLine(rx - browW * 0.8f, ry - eyeR * 1.55f, rx + browW * 0.8f, ry - eyeR * 1.45f, strokePaint)
                    }
                    else -> Unit
                }
            }
        }

        // Subtle mouth reactions for strong emotions (cheerful laugh, surprise, singing, soft frown)
        val mx = meta.mouthX * width
        val my = meta.mouthY * height
        val mR = (eyeR * 0.95f).coerceAtLeast(2.2f)
        when (pose.emotion) {
            CharacterEmotion.SURPRISED -> {
                fillPaint.color = Color.argb(215, 165, 58, 66)
                canvas.drawOval(mx - mR * 0.55f, my - mR * 0.52f, mx + mR * 0.55f, my + mR * 0.65f, fillPaint)
            }
            CharacterEmotion.SINGING -> {
                fillPaint.color = Color.argb(210, 196, 68, 86)
                canvas.drawOval(mx - mR * 0.65f, my - mR * 0.42f, mx + mR * 0.65f, my + mR * 0.55f, fillPaint)
            }
            CharacterEmotion.EXCITED -> {
                fillPaint.color = Color.argb(195, 224, 92, 96)
                sharedRect.set(mx - mR * 0.9f, my - mR * 0.45f, mx + mR * 0.9f, my + mR * 0.85f)
                canvas.drawArc(sharedRect, 0f, 180f, true, fillPaint)
            }
            CharacterEmotion.SAD -> {
                strokePaint.color = Color.argb(210, 96, 48, 44)
                strokePaint.strokeWidth = (mR * 0.34f).coerceIn(1.5f, 3.6f)
                sharedRect.set(mx - mR * 0.75f, my, mx + mR * 0.75f, my + mR * 0.8f)
                canvas.drawArc(sharedRect, 200f, 140f, false, strokePaint)
            }
            else -> Unit
        }
    }

    private fun drawEyelid(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        eyeR: Float,
        skinRgb: Int,
        closeFrac: Float
    ) {
        val coverRx = eyeR * 1.18f
        val coverRy = eyeR * 1.15f
        val topY = cy - coverRy
        val bottomY = topY + coverRy * 2f * closeFrac
        fillPaint.color = skinRgb
        sharedRect.set(cx - coverRx, topY, cx + coverRx, bottomY)
        canvas.drawOval(sharedRect, fillPaint)

        if (closeFrac >= 0.45f) {
            strokePaint.color = Color.rgb(58, 32, 22)
            strokePaint.strokeWidth = (eyeR * 0.30f).coerceIn(1.5f, 3.8f)
            sharedRect.set(cx - coverRx * 0.82f, cy - coverRy * 0.15f, cx + coverRx * 0.82f, cy + coverRy * 0.65f)
            canvas.drawArc(sharedRect, 15f, 150f, false, strokePaint)
        }
    }

    private fun drawBackProps(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        state: CharacterActionState,
        pose: CharacterSkeletalPose
    ) {
        if (pose.propAlpha <= 0.03f) return
        val a = (pose.propAlpha * 235f).roundToInt().coerceIn(0, 255)
        when (pose.propMode) {
            CharacterPropMode.THRONE -> {
                // Royal golden & crimson throne behind Crystal King (#3) when sitting or decreeing
                val tx = width * 0.50f
                val by = height * 0.90f
                val tw = minDim * 0.46f
                val th = minDim * 0.58f
                fillPaint.color = Color.argb((a * 0.92f).roundToInt(), 184, 134, 34)
                sharedRect.set(tx - tw * 0.5f, by - th, tx + tw * 0.5f, by)
                canvas.drawRoundRect(sharedRect, minDim * 0.08f, minDim * 0.08f, fillPaint)

                // Crimson velvet backrest
                fillPaint.color = Color.argb(a, 148, 22, 42)
                sharedRect.set(tx - tw * 0.38f, by - th * 0.88f, tx + tw * 0.38f, by - th * 0.16f)
                canvas.drawRoundRect(sharedRect, minDim * 0.05f, minDim * 0.05f, fillPaint)

                // Sapphire jewel at throne crown
                fillPaint.color = Color.argb(a, 56, 212, 255)
                canvas.drawCircle(tx, by - th * 0.95f, minDim * 0.035f, fillPaint)
            }
            CharacterPropMode.PORTAL -> {
                // Swirling violet-cyan arcane portal behind Cosmic Witch (#7)
                val px = width * 0.54f
                val py = height * 0.52f
                val rx = minDim * 0.34f * (0.85f + 0.15f * pose.portalGlowFrac)
                val ry = minDim * 0.44f * (0.85f + 0.15f * pose.portalGlowFrac)
                fillPaint.color = Color.argb((a * 0.42f).roundToInt(), 156, 39, 176)
                canvas.drawOval(px - rx, py - ry, px + rx, py + ry, fillPaint)

                strokePaint.color = Color.argb(a, 132, 255, 255)
                strokePaint.strokeWidth = (minDim * 0.016f).coerceIn(2f, 5.5f)
                val spin = state.elapsedSec * 120f
                sharedRect.set(px - rx * 0.86f, py - ry * 0.86f, px + rx * 0.86f, py + ry * 0.86f)
                canvas.drawArc(sharedRect, spin, 140f, false, strokePaint)
                canvas.drawArc(sharedRect, spin + 180f, 140f, false, strokePaint)
            }
            else -> Unit
        }
    }

    private fun drawFrontProps(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        pose: CharacterSkeletalPose
    ) {
        if (pose.propAlpha <= 0.04f) return
        val a = (pose.propAlpha * 240f).roundToInt().coerceIn(0, 255)
        when (pose.propMode) {
            CharacterPropMode.WATERING -> {
                // Sparkling water droplets & sprouting flower beside Lantern Dryad (#6)
                val spoutX = width * 0.20f
                val spoutY = height * 0.52f
                val flowerX = width * 0.14f
                val flowerY = height * 0.88f

                fillPaint.color = Color.argb(a, 100, 225, 255)
                for (i in 0 until 4) {
                    val t = (pose.waterDropProgress + i * 0.25f) % 1f
                    val dx = spoutX - t * width * 0.06f
                    val dy = spoutY + t * (flowerY - spoutY)
                    canvas.drawCircle(dx, dy, minDim * 0.016f, fillPaint)
                }

                // Blooming sprout stem + blossom
                strokePaint.color = Color.argb(a, 102, 187, 106)
                strokePaint.strokeWidth = (minDim * 0.015f).coerceIn(2f, 5f)
                val stemTop = flowerY - minDim * (0.06f + 0.06f * pose.propProgress)
                canvas.drawLine(flowerX, flowerY, flowerX, stemTop, strokePaint)
                fillPaint.color = Color.argb(a, 255, 138, 178)
                canvas.drawCircle(flowerX, stemTop, minDim * 0.026f, fillPaint)
                fillPaint.color = Color.argb(a, 255, 235, 130)
                canvas.drawCircle(flowerX, stemTop, minDim * 0.012f, fillPaint)
            }
            CharacterPropMode.BINOCULARS -> {
                // Explorer binoculars held near eyes (#10)
                val bx = width * 0.42f
                val by = height * 0.31f
                val r = minDim * 0.032f
                fillPaint.color = Color.argb(a, 66, 74, 92)
                canvas.drawCircle(bx - r * 0.9f, by, r, fillPaint)
                canvas.drawCircle(bx + r * 0.9f, by, r, fillPaint)
                fillPaint.color = Color.argb(a, 128, 222, 234)
                canvas.drawCircle(bx - r * 0.9f, by, r * 0.62f, fillPaint)
                canvas.drawCircle(bx + r * 0.9f, by, r * 0.62f, fillPaint)
            }
            else -> Unit
        }
    }

    private fun drawSpeechBubble(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        text: String,
        alphaFrac: Float,
        rootOffsetY: Float,
        accentColor: Int
    ) {
        val alpha = (alphaFrac * 245f).roundToInt().coerceIn(0, 255)
        val fontSize = (minDim * 0.068f).coerceIn(11f, 24f)
        textPaint.textSize = fontSize
        textPaint.color = Color.argb(alpha, 26, 28, 38)

        val padH = fontSize * 0.72f
        val padV = fontSize * 0.44f
        val measuredW = textPaint.measureText(text)
        val boxW = (measuredW + padH * 2f).coerceAtMost(width * 0.94f)
        val boxH = fontSize + padV * 2f

        val cx = (width * 0.50f).coerceIn(boxW * 0.5f + 2f, (width - boxW * 0.5f - 2f).coerceAtLeast(boxW * 0.5f + 2f))
        val topY = (height * 0.04f + rootOffsetY * 0.45f).coerceIn(2f, (height * 0.25f).coerceAtLeast(4f))

        sharedRect.set(cx - boxW * 0.5f, topY, cx + boxW * 0.5f, topY + boxH)
        val cornerR = boxH * 0.45f
        fillPaint.color = Color.argb(alpha, 255, 252, 244)
        canvas.drawRoundRect(sharedRect, cornerR, cornerR, fillPaint)

        strokePaint.color = Color.argb(
            alpha,
            Color.red(accentColor),
            Color.green(accentColor),
            Color.blue(accentColor)
        )
        strokePaint.strokeWidth = (fontSize * 0.11f).coerceIn(1.5f, 3.2f)
        canvas.drawRoundRect(sharedRect, cornerR, cornerR, strokePaint)

        // Small pointer tail toward character's head
        val tailTipY = topY + boxH + fontSize * 0.34f
        sharedPath.reset()
        sharedPath.moveTo(cx - fontSize * 0.25f, topY + boxH - 1f)
        sharedPath.lineTo(cx, tailTipY)
        sharedPath.lineTo(cx + fontSize * 0.25f, topY + boxH - 1f)
        sharedPath.close()
        fillPaint.color = Color.argb(alpha, 255, 252, 244)
        canvas.drawPath(sharedPath, fillPaint)

        val fm = textPaint.fontMetrics
        val textBaselineY = topY + boxH * 0.5f - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, cx, textBaselineY, textPaint)
    }

    private fun drawStyleAuraBehind(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        state: CharacterActionState
    ) {
        val pulse = state.auraPulse
        val spec = state.spec
        when (spec.style) {
            CharacterActionStyle.LANTERN_GLOW -> {
                val lx = width * 0.24f
                val ly = height * 0.62f
                val r = minDim * (0.14f + 0.04f * pulse + if (state.actionActive) 0.09f else 0f)
                fillPaint.color = Color.argb(if (state.actionActive) 85 else 52, 255, 210, 72)
                canvas.drawCircle(lx, ly, r, fillPaint)
            }
            CharacterActionStyle.COSMIC_ORB -> {
                val ox = width * 0.76f
                val oy = height * 0.45f
                val r = minDim * (0.12f + 0.03f * pulse + if (state.actionActive) 0.07f else 0f)
                fillPaint.color = Color.argb(if (state.actionActive) 92 else 55, 213, 0, 249)
                canvas.drawCircle(ox, oy, r, fillPaint)
            }
            CharacterActionStyle.ALCHEMY_BREW -> {
                val fx = width * 0.26f
                val fy = height * 0.42f
                val r = minDim * (0.11f + 0.03f * pulse + if (state.actionActive) 0.06f else 0f)
                fillPaint.color = Color.argb(if (state.actionActive) 88 else 48, 179, 102, 255)
                canvas.drawCircle(fx, fy, r, fillPaint)
            }
            CharacterActionStyle.ROYAL_DECREE -> {
                if (state.actionActive) {
                    val cx = width * 0.22f
                    val cy = height * 0.22f
                    val beam = sin(state.actionProgress * PI.toFloat()).coerceIn(0f, 1f)
                    fillPaint.color = Color.argb((110 * beam).roundToInt(), 56, 224, 255)
                    canvas.drawCircle(cx, cy, minDim * (0.10f + 0.08f * beam), fillPaint)
                }
            }
            CharacterActionStyle.TIDAL_SURF -> {
                val waveStrength = if (state.actionActive) 1.0f else 0.48f
                val baseY = height * 0.87f
                val waveRx = minDim * (0.28f + 0.06f * pulse)
                val waveRy = minDim * 0.055f * waveStrength
                strokePaint.color = spec.primaryColor
                strokePaint.alpha = (145f * waveStrength).roundToInt().coerceIn(0, 255)
                strokePaint.strokeWidth = (minDim * 0.016f).coerceIn(2f, 6f)
                sharedPath.reset()
                sharedPath.moveTo(width * 0.22f, baseY)
                sharedPath.quadTo(width * 0.50f, baseY - waveRy * 2.2f, width * 0.78f, baseY)
                canvas.drawPath(sharedPath, strokePaint)

                strokePaint.color = 0xFFFFFFFF.toInt()
                strokePaint.alpha = (120f * waveStrength).roundToInt().coerceIn(0, 255)
                strokePaint.strokeWidth = (minDim * 0.008f).coerceIn(1.2f, 3.5f)
                canvas.drawOval(width * 0.50f - waveRx, baseY - waveRy, width * 0.50f + waveRx, baseY + waveRy, strokePaint)
            }
            else -> Unit
        }
    }

    private fun drawCameraFlashBurst(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        minDim: Float,
        intensity: Float
    ) {
        val alpha = (intensity * 235f).roundToInt().coerceIn(0, 255)
        val outerR = minDim * (0.22f * intensity + 0.05f)
        fillPaint.color = Color.argb((alpha * 0.45f).roundToInt(), 255, 245, 157)
        canvas.drawCircle(cx, cy, outerR * 0.75f, fillPaint)

        fillPaint.color = Color.argb(alpha, 255, 255, 255)
        sharedPath.reset()
        val rays = 8
        for (i in 0 until rays * 2) {
            val angle = (i.toFloat() / (rays * 2)) * 2f * PI.toFloat()
            val rad = if (i % 2 == 0) outerR else outerR * 0.22f
            val px = cx + cos(angle) * rad
            val py = cy + sin(angle) * rad
            if (i == 0) sharedPath.moveTo(px, py) else sharedPath.lineTo(px, py)
        }
        sharedPath.close()
        canvas.drawPath(sharedPath, fillPaint)
    }

    private fun drawRings(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        rings: List<CharacterRingEffect>
    ) {
        rings.forEach { r ->
            val p = r.progress.coerceIn(0f, 1f)
            val alpha = ((1f - p) * 200f).roundToInt().coerceIn(0, 255)
            if (alpha <= 4) return@forEach

            val cx = r.xFrac * width
            val cy = r.yFrac * height
            val rx = r.maxRadiusFrac * minDim * (0.25f + 0.85f * p)
            val ry = rx * r.yFlatten
            strokePaint.color = r.color
            strokePaint.alpha = alpha
            strokePaint.strokeWidth = (minDim * (if (r.isSlashArc) 0.018f else 0.010f) * (1f - 0.5f * p))
                .coerceIn(1.5f, 6.5f)
            if (r.isSlashArc) {
                sharedRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
                canvas.drawArc(sharedRect, -135f + p * 40f, 165f, false, strokePaint)
            } else {
                canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, strokePaint)
            }
        }
    }

    private fun drawParticles(
        canvas: Canvas,
        width: Float,
        height: Float,
        minDim: Float,
        particles: List<CharacterParticle>
    ) {
        particles.forEach { pt ->
            val lifeT = (pt.ageSec / pt.lifeSec).coerceIn(0f, 1f)
            val fade = if (lifeT < 0.2f) lifeT / 0.2f else 1f - ((lifeT - 0.2f) / 0.8f)
            val alpha = (fade * pt.alphaPeak * 255f).roundToInt().coerceIn(0, 255)
            if (alpha <= 4) return@forEach

            val cx = pt.xFrac * width
            val cy = pt.yFrac * height
            val sz = (pt.sizeFrac * minDim).coerceAtLeast(2.2f)
            val baseColor = Color.argb(alpha, Color.red(pt.color), Color.green(pt.color), Color.blue(pt.color))

            when (pt.kind) {
                CharacterParticleKind.SPARK_DIAMOND,
                CharacterParticleKind.RUNE_GLYPH -> {
                    fillPaint.color = baseColor
                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(pt.rotationDeg)
                    sharedPath.reset()
                    sharedPath.moveTo(0f, -sz)
                    sharedPath.lineTo(sz * 0.65f, 0f)
                    sharedPath.lineTo(0f, sz)
                    sharedPath.lineTo(-sz * 0.65f, 0f)
                    sharedPath.close()
                    canvas.drawPath(sharedPath, fillPaint)
                    canvas.restore()
                }
                CharacterParticleKind.BUBBLE_ORB -> {
                    fillPaint.color = Color.argb((alpha * 0.48f).roundToInt(), Color.red(pt.color), Color.green(pt.color), Color.blue(pt.color))
                    canvas.drawCircle(cx, cy, sz, fillPaint)
                    strokePaint.color = pt.color
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = (sz * 0.25f).coerceIn(1f, 2.5f)
                    canvas.drawCircle(cx, cy, sz, strokePaint)
                }
                CharacterParticleKind.RAY_STREAK -> {
                    strokePaint.color = pt.color
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = (sz * 0.38f).coerceIn(1.5f, 4f)
                    val rad = pt.rotationDeg * (PI.toFloat() / 180f)
                    canvas.drawLine(
                        cx - cos(rad) * sz,
                        cy - sin(rad) * sz,
                        cx + cos(rad) * sz,
                        cy + sin(rad) * sz,
                        strokePaint
                    )
                }
                CharacterParticleKind.WATER_DROP -> {
                    fillPaint.color = baseColor
                    canvas.drawCircle(cx, cy, sz * 0.72f, fillPaint)
                }
                CharacterParticleKind.ARROW_BOLT -> {
                    strokePaint.color = pt.color
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = (sz * 0.20f).coerceIn(1.8f, 4.2f)
                    canvas.drawLine(cx - sz * 1.1f, cy, cx + sz * 0.9f, cy, strokePaint)
                    fillPaint.color = Color.argb(alpha, 255, 235, 130)
                    sharedPath.reset()
                    sharedPath.moveTo(cx + sz * 1.25f, cy)
                    sharedPath.lineTo(cx + sz * 0.60f, cy - sz * 0.36f)
                    sharedPath.lineTo(cx + sz * 0.60f, cy + sz * 0.36f)
                    sharedPath.close()
                    canvas.drawPath(sharedPath, fillPaint)
                }
                CharacterParticleKind.LEAF_PETAL -> {
                    fillPaint.color = baseColor
                    canvas.save()
                    canvas.translate(cx, cy)
                    canvas.rotate(pt.rotationDeg)
                    sharedRect.set(-sz, -sz * 0.45f, sz, sz * 0.45f)
                    canvas.drawOval(sharedRect, fillPaint)
                    canvas.restore()
                }
                CharacterParticleKind.FIREFLY -> {
                    val twinkle = 0.60f + 0.40f * cos(pt.ageSec * 8f + pt.phase)
                    val glowA = (alpha * twinkle * 0.42f).roundToInt()
                    fillPaint.color = Color.argb(glowA, Color.red(pt.color), Color.green(pt.color), Color.blue(pt.color))
                    canvas.drawCircle(cx, cy, sz * 1.7f, fillPaint)
                    fillPaint.color = Color.argb((alpha * twinkle).roundToInt(), 255, 255, 220)
                    canvas.drawCircle(cx, cy, sz * 0.62f, fillPaint)
                }
                CharacterParticleKind.STAR_GLINT -> {
                    fillPaint.color = baseColor
                    sharedPath.reset()
                    sharedPath.moveTo(cx, cy - sz)
                    sharedPath.lineTo(cx + sz * 0.28f, cy - sz * 0.28f)
                    sharedPath.lineTo(cx + sz, cy)
                    sharedPath.lineTo(cx + sz * 0.28f, cy + sz * 0.28f)
                    sharedPath.lineTo(cx, cy + sz)
                    sharedPath.lineTo(cx - sz * 0.28f, cy + sz * 0.28f)
                    sharedPath.lineTo(cx - sz, cy)
                    sharedPath.lineTo(cx - sz * 0.28f, cy - sz * 0.28f)
                    sharedPath.close()
                    canvas.drawPath(sharedPath, fillPaint)
                }
                CharacterParticleKind.DUST_PUFF -> {
                    fillPaint.color = Color.argb((alpha * 0.55f).roundToInt(), 245, 235, 225)
                    canvas.drawCircle(cx, cy, sz * (0.85f + 0.55f * lifeT), fillPaint)
                }
                CharacterParticleKind.MUSIC_NOTE -> {
                    fillPaint.color = baseColor
                    strokePaint.color = pt.color
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = (sz * 0.20f).coerceIn(1.5f, 3.2f)
                    canvas.drawCircle(cx - sz * 0.28f, cy + sz * 0.35f, sz * 0.34f, fillPaint)
                    canvas.drawLine(cx + sz * 0.02f, cy + sz * 0.35f, cx + sz * 0.02f, cy - sz * 0.65f, strokePaint)
                    canvas.drawLine(cx + sz * 0.02f, cy - sz * 0.65f, cx + sz * 0.52f, cy - sz * 0.40f, strokePaint)
                }
                CharacterParticleKind.MINI_BUTTERFLY -> {
                    val flap = 0.45f + 0.55f * abs(cos(pt.ageSec * 12f + pt.phase))
                    fillPaint.color = baseColor
                    canvas.save()
                    canvas.translate(cx, cy)
                    sharedRect.set(-sz * flap, -sz * 0.55f, 0f, sz * 0.55f)
                    canvas.drawOval(sharedRect, fillPaint)
                    sharedRect.set(0f, -sz * 0.55f, sz * flap, sz * 0.55f)
                    canvas.drawOval(sharedRect, fillPaint)
                    canvas.restore()
                }
                CharacterParticleKind.HEART_POP -> {
                    fillPaint.color = baseColor
                    sharedPath.reset()
                    sharedPath.moveTo(cx, cy + sz * 0.72f)
                    sharedPath.cubicTo(cx - sz * 1.1f, cy + sz * 0.1f, cx - sz * 0.75f, cy - sz * 0.85f, cx, cy - sz * 0.22f)
                    sharedPath.cubicTo(cx + sz * 0.75f, cy - sz * 0.85f, cx + sz * 1.1f, cy + sz * 0.1f, cx, cy + sz * 0.72f)
                    sharedPath.close()
                    canvas.drawPath(sharedPath, fillPaint)
                }
            }
        }
    }
}
