package com.petsonscreen.app.emote

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class EmoteParticleSystem(private val random: Random = Random.Default) {

    private class ParticleSlot {
        var active = false
        var type = ParticleType.SPARK
        var zIndex = 10
        var respectSlowMotion = true
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var gravity = 0f
        var ageSec = 0f
        var maxLifeSec = 1f
        var sizePx = 10f
        var phase = 0f
        var spinSpeed = 0f
        var color = Color.WHITE
        var hasBounced = false
    }

    private val pool = Array(POOL_CAPACITY) { ParticleSlot() }
    private val cueCarry = HashMap<String, Float>(16)
    private val burstDone = HashSet<String>(16)

    // Reusable zero-allocation drawing primitives
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val workRect = RectF()
    private val workPath = Path()

    fun reset() {
        for (slot in pool) {
            slot.active = false
        }
        cueCarry.clear()
        burstDone.clear()
    }

    fun step(
        cues: List<EmoteParticleCue>,
        anchor: EmoteSceneAnchor,
        simTimeMs: Long,
        realDtSec: Float,
        simDtSec: Float
    ) {
        // 1. Spawn from active cues
        for (cue in cues) {
            if (simTimeMs < cue.startMs || simTimeMs > cue.endMs) continue

            val ox = anchor.screenWidth * (cue.screenXWeight + anchor.sideDir * cue.sideScreenWeight) +
                anchor.petCenterX * cue.petXWeight +
                anchor.sideDir * cue.dxDp * anchor.density
            val oy = anchor.screenHeight * cue.screenYWeight +
                anchor.petGroundY * cue.petYWeight +
                cue.dyDp * anchor.density
            val spreadX = cue.spreadXdp * anchor.density
            val spreadY = cue.spreadYdp * anchor.density

            if (cue.burstCount > 0 && burstDone.add(cue.id)) {
                repeat(cue.burstCount) {
                    spawn(cue, ox, oy, spreadX, spreadY, anchor.sideDir, anchor.density)
                }
            }

            if (cue.ratePerSec > 0f) {
                val dt = if (cue.respectSlowMotion) simDtSec else realDtSec
                val accum = (cueCarry[cue.id] ?: 0f) + cue.ratePerSec * dt
                val toSpawn = accum.toInt().coerceAtMost(12)
                cueCarry[cue.id] = accum - toSpawn
                repeat(toSpawn) {
                    spawn(cue, ox, oy, spreadX, spreadY, anchor.sideDir, anchor.density)
                }
            }
        }

        // 2. Integrate active particles
        val groundY = anchor.petGroundY.coerceAtLeast(anchor.screenHeight * 0.5f)
        for (slot in pool) {
            if (!slot.active) continue
            val dt = if (slot.respectSlowMotion) simDtSec else realDtSec
            slot.ageSec += dt
            if (slot.ageSec >= slot.maxLifeSec) {
                slot.active = false
                continue
            }

            if (slot.type == ParticleType.MONEY_RAIN ||
                slot.type == ParticleType.FLOWER_WHITE ||
                slot.type == ParticleType.FLOWER_RED ||
                slot.type == ParticleType.FLOWER_GOLD
            ) {
                val swayAmplitude = if (slot.type == ParticleType.MONEY_RAIN) 38f else 28f
                val swayFreq = if (slot.type == ParticleType.MONEY_RAIN) 4.5f else 3.2f
                val swayVx = cos((slot.ageSec * swayFreq + slot.phase).toDouble()).toFloat() *
                    swayAmplitude * anchor.density
                slot.x += (slot.vx + swayVx) * dt
                slot.y += slot.vy * dt
                if (slot.y >= groundY && slot.vy > 0f && slot.type != ParticleType.MONEY_RAIN) {
                    slot.y = groundY
                    slot.vy = 0f
                    slot.vx *= 0.25f
                }
            } else {
                slot.vy += slot.gravity * dt
                slot.x += slot.vx * dt
                slot.y += slot.vy * dt
            }

            if (slot.type == ParticleType.GOLD_COIN && !slot.hasBounced && slot.y >= groundY && slot.vy > 0f) {
                slot.y = groundY
                slot.vy = -slot.vy * 0.42f
                slot.vx *= 0.72f
                slot.hasBounced = true
            }
        }
    }

    fun drawParticlesAtZ(canvas: Canvas, zTarget: Int, density: Float) {
        for (slot in pool) {
            if (!slot.active || slot.zIndex != zTarget) continue
            val progress = (slot.ageSec / slot.maxLifeSec).coerceIn(0f, 1f)
            val fadeAlpha = when {
                progress < 0.12f -> progress / 0.12f
                progress > 0.75f -> (1f - progress) / 0.25f
                else -> 1f
            }.coerceIn(0f, 1f)

            when (slot.type) {
                ParticleType.SPARK -> {
                    fillPaint.color = slot.color
                    fillPaint.alpha = (255 * fadeAlpha).toInt().coerceIn(0, 255)
                    val r = slot.sizePx * (1f - progress * 0.4f)
                    canvas.drawCircle(slot.x, slot.y, r, fillPaint)
                    strokePaint.color = Color.WHITE
                    strokePaint.strokeWidth = (1.5f * density).coerceAtLeast(1f)
                    strokePaint.alpha = (200 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawLine(slot.x - r * 1.4f, slot.y, slot.x + r * 1.4f, slot.y, strokePaint)
                    canvas.drawLine(slot.x, slot.y - r * 1.4f, slot.x, slot.y + r * 1.4f, strokePaint)
                }

                ParticleType.SMOKE -> {
                    fillPaint.color = slot.color
                    fillPaint.alpha = (115 * (1f - progress)).toInt().coerceIn(0, 255)
                    val r = slot.sizePx * (0.7f + progress * 1.6f)
                    canvas.drawCircle(slot.x, slot.y, r, fillPaint)
                }

                ParticleType.DUST -> {
                    fillPaint.color = slot.color
                    fillPaint.alpha = (150 * (1f - progress)).toInt().coerceIn(0, 255)
                    val r = slot.sizePx * (0.8f + progress * 1.1f)
                    canvas.drawCircle(slot.x, slot.y, r, fillPaint)
                }

                ParticleType.WIND -> {
                    strokePaint.color = slot.color
                    strokePaint.strokeWidth = (2.2f * density).coerceAtLeast(1.5f)
                    strokePaint.alpha = (180 * fadeAlpha).toInt().coerceIn(0, 255)
                    val len = slot.sizePx * 2.8f
                    val dir = if (slot.vx >= 0f) 1f else -1f
                    canvas.drawLine(slot.x, slot.y, slot.x + len * dir, slot.y, strokePaint)
                }

                ParticleType.MONEY_RAIN -> {
                    val angle = sin((slot.ageSec * 4.2f + slot.phase).toDouble()).toFloat() * 28f
                    val halfW = slot.sizePx * 0.9f
                    val halfH = slot.sizePx * 0.5f
                    canvas.save()
                    canvas.translate(slot.x, slot.y)
                    canvas.rotate(angle)
                    fillPaint.color = Color.rgb(66, 158, 86)
                    fillPaint.alpha = (235 * fadeAlpha).toInt().coerceIn(0, 255)
                    workRect.set(-halfW, -halfH, halfW, halfH)
                    canvas.drawRoundRect(workRect, 2f * density, 2f * density, fillPaint)
                    strokePaint.color = Color.rgb(214, 245, 206)
                    strokePaint.strokeWidth = (1.2f * density).coerceAtLeast(1f)
                    strokePaint.alpha = (220 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawRoundRect(workRect, 2f * density, 2f * density, strokePaint)
                    fillPaint.color = Color.rgb(228, 250, 220)
                    fillPaint.alpha = (210 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawCircle(0f, 0f, halfH * 0.55f, fillPaint)
                    canvas.restore()
                }

                ParticleType.GOLD_COIN -> {
                    val spinWidthFactor = kotlin.math.abs(cos((slot.ageSec * slot.spinSpeed + slot.phase).toDouble()).toFloat())
                        .coerceAtLeast(0.22f)
                    val rx = slot.sizePx * spinWidthFactor
                    val ry = slot.sizePx
                    workRect.set(slot.x - rx, slot.y - ry, slot.x + rx, slot.y + ry)
                    fillPaint.color = Color.rgb(245, 194, 58)
                    fillPaint.alpha = (245 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawOval(workRect, fillPaint)
                    strokePaint.color = Color.rgb(255, 240, 165)
                    strokePaint.strokeWidth = (1.4f * density).coerceAtLeast(1f)
                    strokePaint.alpha = (220 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawOval(workRect, strokePaint)
                }

                ParticleType.GOLDEN_AURA -> {
                    val pulse = 0.85f + 0.18f * sin((slot.ageSec * 6f + slot.phase).toDouble()).toFloat()
                    val r = slot.sizePx * pulse * (0.9f + progress * 0.5f)
                    fillPaint.color = Color.rgb(255, 210, 82)
                    fillPaint.alpha = (55 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawCircle(slot.x, slot.y, r, fillPaint)
                    strokePaint.color = Color.rgb(255, 224, 118)
                    strokePaint.strokeWidth = (2.5f * density).coerceAtLeast(1.5f)
                    strokePaint.alpha = (135 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawCircle(slot.x, slot.y, r * 0.82f, strokePaint)
                }

                ParticleType.EMBER -> {
                    val flicker = 0.7f + 0.3f * sin((slot.ageSec * 14f + slot.phase).toDouble()).toFloat()
                    val r = slot.sizePx * (1f - progress * 0.45f) * flicker
                    fillPaint.color = if (progress < 0.4f) Color.rgb(255, 218, 92) else Color.rgb(255, 112, 34)
                    fillPaint.alpha = (235 * fadeAlpha).toInt().coerceIn(0, 255)
                    canvas.drawCircle(slot.x, slot.y, r, fillPaint)
                }

                ParticleType.FLAME_RING -> {
                    val radius = slot.sizePx * (0.5f + progress * 1.9f)
                    strokePaint.color = Color.rgb(255, 148, 42)
                    strokePaint.strokeWidth = ((3.5f * (1f - progress * 0.6f)) * density).coerceAtLeast(1.5f)
                    strokePaint.alpha = (200 * (1f - progress)).toInt().coerceIn(0, 255)
                    workRect.set(slot.x - radius, slot.y - radius * 0.45f, slot.x + radius, slot.y + radius * 0.45f)
                    canvas.drawOval(workRect, strokePaint)
                }

                ParticleType.FLOWER_WHITE,
                ParticleType.FLOWER_RED,
                ParticleType.FLOWER_GOLD -> {
                    drawFlowerOrPetal(canvas, slot, fadeAlpha, density)
                }
            }
        }
    }

    private fun drawFlowerOrPetal(
        canvas: Canvas,
        slot: ParticleSlot,
        fadeAlpha: Float,
        density: Float
    ) {
        val alpha = (240 * fadeAlpha).toInt().coerceIn(0, 255)
        val spinAngle = ((slot.ageSec * slot.spinSpeed * 24f) + slot.phase * 57f) % 360f
        val foreshorten = kotlin.math.abs(cos((slot.ageSec * 3.4f + slot.phase).toDouble()).toFloat())
            .coerceAtLeast(0.32f)
        val isBlossom = (slot.phase * 10f).toInt() % 3 == 0

        canvas.save()
        canvas.translate(slot.x, slot.y)
        canvas.rotate(spinAngle)

        if (isBlossom) {
            val r = slot.sizePx * 0.88f
            fillPaint.color = slot.color
            fillPaint.alpha = alpha
            for (petal in 0 until 4) {
                canvas.save()
                canvas.rotate(petal * 45f)
                workRect.set(-r, -r * 0.42f * foreshorten, r, r * 0.42f * foreshorten)
                canvas.drawOval(workRect, fillPaint)
                canvas.restore()
            }
            fillPaint.color = when (slot.type) {
                ParticleType.FLOWER_WHITE -> Color.rgb(255, 206, 72)
                ParticleType.FLOWER_RED -> Color.rgb(255, 224, 130)
                else -> Color.rgb(255, 245, 196)
            }
            fillPaint.alpha = alpha
            canvas.drawCircle(0f, 0f, slot.sizePx * 0.24f, fillPaint)
        } else {
            val rx = slot.sizePx * 0.92f
            val ry = slot.sizePx * 0.54f * foreshorten
            workRect.set(-rx, -ry, rx, ry)
            fillPaint.color = slot.color
            fillPaint.alpha = alpha
            canvas.drawOval(workRect, fillPaint)

            strokePaint.color = when (slot.type) {
                ParticleType.FLOWER_WHITE -> Color.rgb(236, 228, 210)
                ParticleType.FLOWER_RED -> Color.rgb(255, 165, 165)
                else -> Color.rgb(255, 242, 168)
            }
            strokePaint.strokeWidth = (1.0f * density).coerceAtLeast(1f)
            strokePaint.alpha = (160 * fadeAlpha).toInt().coerceIn(0, 255)
            canvas.drawOval(workRect, strokePaint)
        }

        canvas.restore()
    }

    private fun spawn(
        cue: EmoteParticleCue,
        ox: Float,
        oy: Float,
        spreadX: Float,
        spreadY: Float,
        sideDir: Int,
        density: Float
    ) {
        val slot = pool.firstOrNull { !it.active } ?: return
        slot.active = true
        slot.type = cue.type
        slot.zIndex = cue.zIndex
        slot.respectSlowMotion = cue.respectSlowMotion
        slot.ageSec = 0f
        slot.hasBounced = false
        slot.phase = random.nextFloat() * (2f * PI.toFloat())
        slot.spinSpeed = 7f + random.nextFloat() * 6f
        slot.x = ox + (random.nextFloat() * 2f - 1f) * spreadX
        slot.y = oy + (random.nextFloat() * 2f - 1f) * spreadY

        when (cue.type) {
            ParticleType.SPARK -> {
                val angle = random.nextFloat() * 2f * PI.toFloat()
                val spd = (45f + random.nextFloat() * 85f) * density
                slot.vx = cos(angle.toDouble()).toFloat() * spd * sideDir
                slot.vy = sin(angle.toDouble()).toFloat() * spd - 30f * density
                slot.gravity = 140f * density
                slot.maxLifeSec = 0.45f + random.nextFloat() * 0.45f
                slot.sizePx = (3.0f + random.nextFloat() * 3.0f) * density
                slot.color = if (random.nextBoolean()) Color.rgb(255, 215, 72) else Color.rgb(255, 240, 155)
            }

            ParticleType.SMOKE -> {
                slot.vx = (-12f + random.nextFloat() * 24f) * density * sideDir
                slot.vy = (-32f - random.nextFloat() * 28f) * density
                slot.gravity = -12f * density
                slot.maxLifeSec = 0.9f + random.nextFloat() * 0.6f
                slot.sizePx = (8f + random.nextFloat() * 7f) * density
                slot.color = Color.rgb(210, 214, 222)
            }

            ParticleType.DUST -> {
                val dir = if (random.nextBoolean()) 1f else -1f
                slot.vx = dir * (40f + random.nextFloat() * 90f) * density * sideDir
                slot.vy = (-18f - random.nextFloat() * 32f) * density
                slot.gravity = 24f * density
                slot.maxLifeSec = 0.6f + random.nextFloat() * 0.4f
                slot.sizePx = (7f + random.nextFloat() * 8f) * density
                slot.color = Color.rgb(214, 198, 168)
            }

            ParticleType.WIND -> {
                val dir = if (random.nextBoolean()) 1f else -1f
                slot.vx = dir * (130f + random.nextFloat() * 140f) * density * sideDir
                slot.vy = (-6f + random.nextFloat() * 12f) * density
                slot.gravity = 0f
                slot.maxLifeSec = 0.35f + random.nextFloat() * 0.25f
                slot.sizePx = (10f + random.nextFloat() * 8f) * density
                slot.color = Color.argb(200, 245, 250, 255)
            }

            ParticleType.MONEY_RAIN -> {
                slot.vx = (-15f + random.nextFloat() * 30f) * density * sideDir
                slot.vy = (95f + random.nextFloat() * 85f) * density
                slot.gravity = 0f
                slot.maxLifeSec = 2.4f + random.nextFloat() * 1.4f
                slot.sizePx = (9f + random.nextFloat() * 4f) * density
                slot.color = Color.rgb(66, 158, 86)
            }

            ParticleType.GOLD_COIN -> {
                slot.vx = (-45f + random.nextFloat() * 90f) * density * sideDir
                slot.vy = (130f + random.nextFloat() * 110f) * density
                slot.gravity = 420f * density
                slot.maxLifeSec = 2.5f + random.nextFloat() * 1.2f
                slot.sizePx = (6f + random.nextFloat() * 3.5f) * density
                slot.color = Color.rgb(245, 194, 58)
            }

            ParticleType.GOLDEN_AURA -> {
                slot.x = ox
                slot.y = oy
                slot.vx = 0f
                slot.vy = 0f
                slot.gravity = 0f
                slot.maxLifeSec = 0.85f
                slot.sizePx = (44f + random.nextFloat() * 16f) * density
                slot.color = Color.rgb(255, 212, 84)
            }

            ParticleType.EMBER -> {
                slot.vx = (-35f + random.nextFloat() * 70f) * density * sideDir
                slot.vy = (-55f - random.nextFloat() * 75f) * density
                slot.gravity = -18f * density
                slot.maxLifeSec = 0.55f + random.nextFloat() * 0.55f
                slot.sizePx = (3.5f + random.nextFloat() * 4.5f) * density
                slot.color = Color.rgb(255, 140, 40)
            }

            ParticleType.FLAME_RING -> {
                slot.x = ox
                slot.y = oy
                slot.vx = 0f
                slot.vy = 0f
                slot.gravity = 0f
                slot.maxLifeSec = 0.7f
                slot.sizePx = 42f * density
                slot.color = Color.rgb(255, 148, 42)
            }

            ParticleType.FLOWER_WHITE -> {
                slot.vx = (-18f + random.nextFloat() * 36f) * density * sideDir
                slot.vy = (62f + random.nextFloat() * 58f) * density
                slot.gravity = 0f
                slot.maxLifeSec = 3.2f + random.nextFloat() * 1.8f
                slot.sizePx = (5.5f + random.nextFloat() * 4.0f) * density
                slot.color = if (random.nextFloat() < 0.7f) {
                    Color.rgb(255, 255, 252)
                } else {
                    Color.rgb(255, 245, 224)
                }
            }

            ParticleType.FLOWER_RED -> {
                slot.vx = (-20f + random.nextFloat() * 40f) * density * sideDir
                slot.vy = (66f + random.nextFloat() * 62f) * density
                slot.gravity = 0f
                slot.maxLifeSec = 3.2f + random.nextFloat() * 1.8f
                slot.sizePx = (5.5f + random.nextFloat() * 4.2f) * density
                slot.color = when (random.nextInt(3)) {
                    0 -> Color.rgb(218, 28, 46)
                    1 -> Color.rgb(240, 56, 72)
                    else -> Color.rgb(172, 14, 34)
                }
            }

            ParticleType.FLOWER_GOLD -> {
                slot.vx = (-18f + random.nextFloat() * 36f) * density * sideDir
                slot.vy = (64f + random.nextFloat() * 60f) * density
                slot.gravity = 0f
                slot.maxLifeSec = 3.2f + random.nextFloat() * 1.8f
                slot.sizePx = (5.5f + random.nextFloat() * 4.2f) * density
                slot.color = when (random.nextInt(3)) {
                    0 -> Color.rgb(255, 196, 28)
                    1 -> Color.rgb(255, 148, 0)
                    else -> Color.rgb(255, 218, 86)
                }
            }
        }
    }

    companion object {
        private const val POOL_CAPACITY = 340
    }
}
