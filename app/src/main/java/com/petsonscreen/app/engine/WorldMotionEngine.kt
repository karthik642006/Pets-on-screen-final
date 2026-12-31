package com.petsonscreen.app.engine

import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.model.WorldMotionType
import com.petsonscreen.app.model.WorldRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class WorldInstance(
    val config: WorldInstanceConfig,
    stageWidth: Float,
    stageHeight: Float,
    itemSizePx: Float,
    indexHint: Int = 0
) {
    val instanceId: String get() = config.instanceId
    val componentId: String get() = config.componentId
    var variantIndex: Int = WorldRegistry.normalizeVariant(config.componentId, config.variantIndex)
    var scaleMultiplier: Float = WorldRegistry.clampScale(config.scaleMultiplier)
    val motionType: WorldMotionType =
        WorldRegistry.findComponent(config.componentId)?.motionType ?: WorldMotionType.DRIFT

    var x: Float = 0f
    var y: Float = 0f
    var isHeld: Boolean = config.isHeld
    var isMenuOpen: Boolean = false
    var isDragging: Boolean = false

    // Dynamic visual transforms updated every tick
    var scaleXFactor: Float = 1f
        private set
    var scaleYFactor: Float = 1f
        private set
    var rotationDeg: Float = 0f
        private set
    var alpha: Float = 1f
        private set
    var facingRight: Boolean = false
        private set

    private var phase: Float = ((config.instanceId.hashCode() and 0xFF) / 255f) * (2f * PI.toFloat())
    private var vx: Float
    private var vy: Float
    private var anchorY: Float

    init {
        val maxX = (stageWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (stageHeight - itemSizePx).coerceAtLeast(0f)
        x = if (config.xFrac in 0f..1f) {
            (config.xFrac * maxX).coerceIn(0f, maxX)
        } else {
            val spread = ((indexHint % 4) + 1) / 5f
            (maxX * spread).coerceIn(0f, maxX)
        }
        y = if (config.yFrac in 0f..1f) {
            (config.yFrac * maxY).coerceIn(0f, maxY)
        } else {
            val baseFrac = when (motionType) {
                WorldMotionType.ORBIT_GLOW -> 0.12f
                WorldMotionType.DRIFT -> 0.16f + (indexHint % 3) * 0.12f
                WorldMotionType.TWINKLE -> 0.14f + (indexHint % 3) * 0.16f
                WorldMotionType.FLUTTER -> 0.28f + (indexHint % 3) * 0.14f
            }
            (maxY * baseFrac).coerceIn(0f, maxY)
        }
        anchorY = y

        val rng = Random(config.instanceId.hashCode())
        val dir = if (rng.nextBoolean()) 1f else -1f
        when (motionType) {
            WorldMotionType.DRIFT -> {
                vx = dir * (16f + rng.nextFloat() * 14f)
                vy = 0f
            }
            WorldMotionType.FLUTTER -> {
                vx = dir * (44f + rng.nextFloat() * 28f)
                vy = (rng.nextFloat() - 0.5f) * 26f
                facingRight = vx > 0f
            }
            WorldMotionType.TWINKLE -> {
                val isShootingStar = (componentId == WorldRegistry.ID_STARS && variantIndex == 3)
                vx = if (isShootingStar) 52f else dir * (8f + rng.nextFloat() * 10f)
                vy = if (isShootingStar) 12f else (rng.nextFloat() - 0.5f) * 8f
            }
            WorldMotionType.ORBIT_GLOW -> {
                vx = dir * 6f
                vy = 0f
            }
        }
    }

    fun startDrag() {
        isDragging = true
        isMenuOpen = false
    }

    fun dragBy(dx: Float, dy: Float, playgroundWidth: Float, playgroundHeight: Float, itemSizePx: Float) {
        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(0f)
        x = (x + dx).coerceIn(0f, maxX)
        y = (y + dy).coerceIn(0f, maxY)
        anchorY = y
    }

    fun endDrag() {
        isDragging = false
        anchorY = y
    }

    fun normalizedPosition(playgroundWidth: Float, playgroundHeight: Float, itemSizePx: Float): Pair<Float, Float> {
        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(1f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(1f)
        return (x / maxX).coerceIn(0f, 1f) to (y / maxY).coerceIn(0f, 1f)
    }

    fun clampToBounds(playgroundWidth: Float, playgroundHeight: Float, itemSizePx: Float) {
        if (playgroundWidth <= 0f || playgroundHeight <= 0f || itemSizePx <= 0f) return
        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(0f)
        x = x.coerceIn(0f, maxX)
        y = y.coerceIn(0f, maxY)
        anchorY = anchorY.coerceIn(0f, maxY)
    }

    fun tick(playgroundWidth: Float, playgroundHeight: Float, itemSizePx: Float, speed: Float) {
        if (playgroundWidth <= 0f || playgroundHeight <= 0f || itemSizePx <= 0f) return
        val dt = TICK_MS / 1000f
        val speedMul = (0.55f + speed * 0.35f).coerceIn(0.6f, 2.3f)
        phase = (phase + dt * 2.2f * speedMul) % (200f * PI.toFloat())

        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(0f)

        if (isDragging || isMenuOpen) {
            clampToBounds(playgroundWidth, playgroundHeight, itemSizePx)
            return
        }

        // Gentle ambient visual animation even while held
        when (motionType) {
            WorldMotionType.DRIFT -> {
                scaleXFactor = 1f
                scaleYFactor = 1f
                rotationDeg = sin(phase * 0.45f) * 1.5f
                alpha = 0.96f
                if (!isHeld) {
                    x += vx * dt * speedMul
                    if (maxX > 2f) {
                        if (x <= 0f) {
                            x = 0f
                            vx = abs(vx)
                        } else if (x >= maxX) {
                            x = maxX
                            vx = -abs(vx)
                        }
                    }
                    y = (anchorY + sin(phase * 0.7f) * 12f).coerceIn(0f, maxY)
                }
            }
            WorldMotionType.FLUTTER -> {
                val flap = 0.74f + 0.26f * abs(cos(phase * 3.4f))
                scaleXFactor = flap
                scaleYFactor = 0.94f + 0.06f * sin(phase * 3.4f)
                rotationDeg = sin(phase * 1.4f) * 11f
                alpha = 1f
                if (!isHeld) {
                    val swayY = cos(phase * 1.3f) * 32f
                    x += vx * dt * speedMul
                    y += (vy + swayY) * dt * speedMul
                    if (maxX > 2f) {
                        if (x <= 0f) {
                            x = 0f
                            vx = abs(vx)
                        } else if (x >= maxX) {
                            x = maxX
                            vx = -abs(vx)
                        }
                    }
                    if (maxY > 2f) {
                        if (y <= 0f) {
                            y = 0f
                            vy = abs(vy)
                        } else if (y >= maxY) {
                            y = maxY
                            vy = -abs(vy)
                        }
                    }
                    facingRight = vx > 0f
                }
            }
            WorldMotionType.TWINKLE -> {
                val pulse = 0.90f + 0.12f * sin(phase * 1.8f)
                scaleXFactor = pulse
                scaleYFactor = pulse
                alpha = 0.76f + 0.24f * (0.5f + 0.5f * sin(phase * 2.1f))
                val isShootingStar = (componentId == WorldRegistry.ID_STARS && variantIndex == 3)
                rotationDeg = if (isShootingStar) {
                    sin(phase * 0.8f) * 3f
                } else {
                    sin(phase * 0.7f) * 8f
                }
                if (!isHeld) {
                    x += vx * dt * speedMul
                    y += vy * dt * speedMul
                    if (isShootingStar && maxX > 10f) {
                        if (x > maxX) x = 0f
                        if (y > maxY) y = 0f
                    } else {
                        if (maxX > 2f && (x <= 0f || x >= maxX)) {
                            x = x.coerceIn(0f, maxX)
                            vx = -vx
                        }
                        if (maxY > 2f && (y <= 0f || y >= maxY)) {
                            y = y.coerceIn(0f, maxY)
                            vy = -vy
                        }
                    }
                }
            }
            WorldMotionType.ORBIT_GLOW -> {
                val breathe = 0.96f + 0.05f * sin(phase * 0.9f)
                scaleXFactor = breathe
                scaleYFactor = breathe
                alpha = 0.94f + 0.06f * sin(phase * 0.9f)
                rotationDeg = if (componentId == WorldRegistry.ID_SUN) {
                    sin(phase * 0.35f) * 6f
                } else {
                    sin(phase * 0.25f) * 2.5f
                }
                if (!isHeld) {
                    x += vx * dt * speedMul * 0.6f
                    if (maxX > 2f && (x <= 0f || x >= maxX)) {
                        x = x.coerceIn(0f, maxX)
                        vx = -vx
                    }
                    y = (anchorY + sin(phase * 0.55f) * 8f).coerceIn(0f, maxY)
                }
            }
        }
    }

    companion object {
        fun resolveItemSizePx(
            baseSpriteSizePx: Float,
            scaleMultiplier: Float,
            stageWidth: Float,
            stageHeight: Float
        ): Float {
            val minStage = minOf(stageWidth, stageHeight).coerceAtLeast(32f)
            val maxAllowed = (minStage * 0.85f).coerceAtLeast(24f)
            return (baseSpriteSizePx * WorldRegistry.clampScale(scaleMultiplier)).coerceIn(16f, maxAllowed)
        }
    }
}
