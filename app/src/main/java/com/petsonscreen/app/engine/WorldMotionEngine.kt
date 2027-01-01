package com.petsonscreen.app.engine

import com.petsonscreen.app.model.TreeEcosystemTheme
import com.petsonscreen.app.model.TreeLeafShape
import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.model.WorldMotionType
import com.petsonscreen.app.model.WorldRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class PondFishState(
    val id: Int,
    var xFrac: Float,
    var yFrac: Float,
    var vx: Float,
    var vy: Float,
    var primaryColor: Int,
    var accentColor: Int,
    val sizeScale: Float,
    var tailPhase: Float,
    var jumpOffsetFrac: Float = 0f,
    var jumpVel: Float = 0f,
    var happyTimer: Float = 0f,
    var playJumpCooldown: Float = 2f
)

data class FallingLeafState(
    var xFrac: Float,
    var yFrac: Float,
    val fallSpeed: Float,
    val swayAmplitude: Float,
    val swayFreq: Float,
    var phase: Float,
    var rotationDeg: Float,
    val rotationSpeed: Float,
    val sizeFrac: Float,
    val color: Int,
    val shape: TreeLeafShape,
    var settledTimer: Float = -1f,
    var alpha: Float = 1f
)

data class FallingFruitState(
    val id: Int,
    var xFrac: Float,
    var yFrac: Float,
    var vy: Float,
    var ageSec: Float = 0f,
    val budDurationSec: Float = 0.75f,
    val color: Int,
    val glowColor: Int,
    var landedTimer: Float = -1f,
    var caughtSplashTimer: Float = -1f
)

data class PondRippleState(
    val xFrac: Float,
    val yFrac: Float,
    var progress: Float = 0f,
    val maxRadiusFrac: Float = 0.055f,
    val color: Int
)

data class WaterfallStreakState(
    var xFrac: Float,
    var yFrac: Float,
    val speed: Float,
    val lengthFrac: Float,
    val widthFrac: Float,
    val tiltFrac: Float,
    val color: Int,
    var alpha: Float
)

data class WaterfallDropletState(
    var xFrac: Float,
    var yFrac: Float,
    var vx: Float,
    var vy: Float,
    val radiusFrac: Float,
    val phase: Float,
    var alpha: Float
)

data class WaterfallMistState(
    var xFrac: Float,
    var yFrac: Float,
    var progress: Float,
    val radiusFrac: Float
)

data class WaterfallRippleState(
    val xFrac: Float,
    val yFrac: Float,
    var progress: Float = 0f,
    val maxRadiusFrac: Float = 0.08f,
    val color: Int
)

class WaterfallState(
    seed: Int
) {
    private val rng = Random(seed)
    val streaks = mutableListOf<WaterfallStreakState>()
    val droplets = mutableListOf<WaterfallDropletState>()
    val mistPuffs = mutableListOf<WaterfallMistState>()
    val ripples = mutableListOf<WaterfallRippleState>()
    var elapsedSec: Float = 0f
        private set

    private var nextRippleCooldown: Float = 0.25f

    init {
        for (i in 0 until 14) {
            streaks.add(spawnStreak(randomY = true))
        }
        for (i in 0 until 12) {
            droplets.add(spawnDroplet(randomY = true))
        }
        for (i in 0 until 7) {
            mistPuffs.add(
                WaterfallMistState(
                    xFrac = 0.34f + rng.nextFloat() * 0.32f,
                    yFrac = 0.78f + rng.nextFloat() * 0.10f,
                    progress = rng.nextFloat(),
                    radiusFrac = 0.045f + rng.nextFloat() * 0.040f
                )
            )
        }
    }

    private fun spawnStreak(randomY: Boolean): WaterfallStreakState {
        val isWhite = rng.nextFloat() < 0.65f
        return WaterfallStreakState(
            xFrac = 0.38f + rng.nextFloat() * 0.24f,
            yFrac = if (randomY) (0.14f + rng.nextFloat() * 0.62f) else (0.13f + rng.nextFloat() * 0.06f),
            speed = 0.48f + rng.nextFloat() * 0.34f,
            lengthFrac = 0.06f + rng.nextFloat() * 0.07f,
            widthFrac = 0.0055f + rng.nextFloat() * 0.0045f,
            tiltFrac = (rng.nextFloat() - 0.5f) * 0.015f,
            color = if (isWhite) 0xFFFFFFFF.toInt() else 0xFF8CE8FF.toInt(),
            alpha = 0.45f + rng.nextFloat() * 0.40f
        )
    }

    private fun spawnDroplet(randomY: Boolean): WaterfallDropletState {
        val isSplash = rng.nextFloat() < 0.42f
        return if (isSplash) {
            WaterfallDropletState(
                xFrac = 0.36f + rng.nextFloat() * 0.28f,
                yFrac = 0.78f + rng.nextFloat() * 0.07f,
                vx = (rng.nextFloat() - 0.5f) * 0.14f,
                vy = -0.14f - rng.nextFloat() * 0.10f,
                radiusFrac = 0.006f + rng.nextFloat() * 0.005f,
                phase = rng.nextFloat() * 6.28f,
                alpha = 0.75f + rng.nextFloat() * 0.25f
            )
        } else {
            WaterfallDropletState(
                xFrac = 0.35f + rng.nextFloat() * 0.30f,
                yFrac = if (randomY) (0.18f + rng.nextFloat() * 0.62f) else (0.15f + rng.nextFloat() * 0.06f),
                vx = (rng.nextFloat() - 0.5f) * 0.025f,
                vy = 0.34f + rng.nextFloat() * 0.22f,
                radiusFrac = 0.0055f + rng.nextFloat() * 0.0045f,
                phase = rng.nextFloat() * 6.28f,
                alpha = 0.65f + rng.nextFloat() * 0.35f
            )
        }
    }

    fun tick(dt: Float, speedMul: Float, isStopped: Boolean) {
        if (isStopped) return
        val effDt = (dt * speedMul).coerceIn(0.001f, 0.12f)
        elapsedSec += effDt

        for (i in streaks.indices) {
            val s = streaks[i]
            s.yFrac += s.speed * effDt
            if (s.yFrac > 0.78f) {
                streaks[i] = spawnStreak(randomY = false)
            }
        }

        for (i in droplets.indices) {
            val d = droplets[i]
            d.vy += 0.35f * effDt
            d.xFrac += d.vx * effDt
            d.yFrac += d.vy * effDt
            if (d.yFrac > 0.87f || d.xFrac < 0.18f || d.xFrac > 0.82f) {
                droplets[i] = spawnDroplet(randomY = false)
            }
        }

        mistPuffs.forEach { m ->
            m.progress += effDt * 0.42f
            if (m.progress >= 1f) {
                m.progress -= 1f
                m.xFrac = 0.32f + rng.nextFloat() * 0.36f
                m.yFrac = 0.79f + rng.nextFloat() * 0.09f
            }
        }

        nextRippleCooldown -= effDt
        if (nextRippleCooldown <= 0f) {
            if (ripples.size < 7) {
                ripples.add(
                    WaterfallRippleState(
                        xFrac = 0.38f + rng.nextFloat() * 0.24f,
                        yFrac = 0.83f + rng.nextFloat() * 0.06f,
                        progress = 0f,
                        maxRadiusFrac = 0.055f + rng.nextFloat() * 0.045f,
                        color = if (rng.nextBoolean()) 0xFFFFFFFF.toInt() else 0xFF80E5FF.toInt()
                    )
                )
            }
            nextRippleCooldown = 0.38f + rng.nextFloat() * 0.35f
        }
        val ripIt = ripples.iterator()
        while (ripIt.hasNext()) {
            val r = ripIt.next()
            r.progress += effDt * 0.90f
            if (r.progress >= 1f) ripIt.remove()
        }
    }
}

class TreeEcosystemState(
    seed: Int,
    initialVariant: Int
) {
    private val rng = Random(seed)
    var variantIndex: Int = WorldRegistry.normalizeVariant(WorldRegistry.ID_TREES, initialVariant)
        private set
    var theme: TreeEcosystemTheme = WorldRegistry.treeTheme(variantIndex)
        private set

    val fishes = mutableListOf<PondFishState>()
    val leaves = mutableListOf<FallingLeafState>()
    val fruits = mutableListOf<FallingFruitState>()
    val ripples = mutableListOf<PondRippleState>()

    var totalFruitsCaught: Int = 0
        private set
    var elapsedSec: Float = 0f
        private set

    private var nextLeafCooldown: Float = 0.7f
    private var nextFruitCooldown: Float = 2.0f
    private var nextAmbientRippleCooldown: Float = 0.9f
    private var nextFruitId: Int = 1

    init {
        val fishCount = 5
        for (i in 0 until fishCount) {
            val angle = (i.toFloat() / fishCount) * 2f * PI.toFloat()
            val fx = POND_CX + cos(angle) * (POND_RX * 0.52f)
            val fy = POND_CY + sin(angle) * (POND_RY * 0.52f)
            val colors = theme.fishColors[i % theme.fishColors.size]
            val dir = if (i % 2 == 0) 1f else -1f
            fishes.add(
                PondFishState(
                    id = i,
                    xFrac = fx,
                    yFrac = fy,
                    vx = dir * (0.045f + rng.nextFloat() * 0.03f),
                    vy = (rng.nextFloat() - 0.5f) * 0.018f,
                    primaryColor = colors.first,
                    accentColor = colors.second,
                    sizeScale = 0.85f + rng.nextFloat() * 0.35f,
                    tailPhase = rng.nextFloat() * 6.28f,
                    playJumpCooldown = 2.2f + i * 1.4f
                )
            )
        }
    }

    fun syncVariant(newVariantIndex: Int) {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_TREES, newVariantIndex)
        if (safe == variantIndex) return
        variantIndex = safe
        theme = WorldRegistry.treeTheme(safe)
        fishes.forEachIndexed { idx, fish ->
            val colors = theme.fishColors[idx % theme.fishColors.size]
            fish.primaryColor = colors.first
            fish.accentColor = colors.second
        }
    }

    fun clearParticlesForReset() {
        leaves.clear()
        fruits.clear()
        ripples.clear()
        nextLeafCooldown = 0.8f
        nextFruitCooldown = 2.4f
    }

    fun tick(dt: Float, speedMul: Float, growthProgress: Float, isStopped: Boolean) {
        if (isStopped) return
        val effectiveDt = (dt * speedMul).coerceIn(0.001f, 0.12f)
        elapsedSec += effectiveDt

        // 1. Slow one-by-one falling leaves from canopy
        nextLeafCooldown -= effectiveDt
        if (nextLeafCooldown <= 0f) {
            if (leaves.size < MAX_ACTIVE_LEAVES) {
                spawnSlowLeaf(growthProgress)
            }
            nextLeafCooldown = 1.45f + rng.nextFloat() * 0.85f
        }
        updateLeaves(effectiveDt)

        // 2. Falling fruits from canopy toward the pond
        nextFruitCooldown -= effectiveDt
        if (nextFruitCooldown <= 0f) {
            if (fruits.size < MAX_ACTIVE_FRUITS && growthProgress >= 0.30f) {
                spawnFallingFruit(growthProgress)
            }
            nextFruitCooldown = 3.2f + rng.nextFloat() * 1.6f
        }
        updateFruitsAndCatching(effectiveDt)

        // 3. Playful colorful fishes swimming & leaping in pond
        updateFishes(effectiveDt)

        // 4. Water ripples (waterfall shimmer + fish splashes)
        nextAmbientRippleCooldown -= effectiveDt
        if (nextAmbientRippleCooldown <= 0f) {
            if (ripples.size < 10) {
                ripples.add(
                    PondRippleState(
                        xFrac = POND_CX + (rng.nextFloat() - 0.5f) * (POND_RX * 0.85f),
                        yFrac = POND_CY + (rng.nextFloat() - 0.5f) * (POND_RY * 0.65f),
                        progress = 0f,
                        maxRadiusFrac = 0.032f + rng.nextFloat() * 0.02f,
                        color = theme.pondHighlightColor
                    )
                )
            }
            nextAmbientRippleCooldown = 1.1f + rng.nextFloat() * 1.1f
        }
        val rippleIt = ripples.iterator()
        while (rippleIt.hasNext()) {
            val r = rippleIt.next()
            r.progress += effectiveDt * 0.95f
            if (r.progress >= 1f) rippleIt.remove()
        }
    }

    private fun spawnSlowLeaf(growthProgress: Float) {
        val xFrac = 0.24f + rng.nextFloat() * 0.52f
        val yFrac = 0.17f + rng.nextFloat() * 0.19f
        val color = theme.leafColors[rng.nextInt(theme.leafColors.size)]
        leaves.add(
            FallingLeafState(
                xFrac = xFrac,
                yFrac = yFrac,
                fallSpeed = (0.040f + rng.nextFloat() * 0.024f) / (0.6f + 0.4f * growthProgress),
                swayAmplitude = 0.022f + rng.nextFloat() * 0.018f,
                swayFreq = 1.4f + rng.nextFloat() * 0.8f,
                phase = rng.nextFloat() * 6.28f,
                rotationDeg = rng.nextFloat() * 360f,
                rotationSpeed = (rng.nextFloat() - 0.5f) * 42f,
                sizeFrac = 0.018f + rng.nextFloat() * 0.008f,
                color = color,
                shape = theme.leafShape
            )
        )
    }

    private fun updateLeaves(dt: Float) {
        val it = leaves.iterator()
        while (it.hasNext()) {
            val leaf = it.next()
            if (leaf.settledTimer >= 0f) {
                leaf.settledTimer += dt
                leaf.alpha = (1f - leaf.settledTimer / 0.85f).coerceIn(0f, 1f)
                if (leaf.settledTimer >= 0.85f) {
                    it.remove()
                }
                continue
            }
            leaf.phase += dt * leaf.swayFreq
            leaf.xFrac = (leaf.xFrac + sin(leaf.phase) * leaf.swayAmplitude * dt).coerceIn(0.10f, 0.90f)
            leaf.yFrac += leaf.fallSpeed * dt
            leaf.rotationDeg = (leaf.rotationDeg + leaf.rotationSpeed * dt) % 360f
            val pondLandingY = POND_CY + (sin(leaf.phase) * 0.015f)
            if (leaf.yFrac >= pondLandingY) {
                leaf.yFrac = pondLandingY
                leaf.settledTimer = 0f
                if (abs(leaf.xFrac - POND_CX) <= POND_RX && ripples.size < 12) {
                    ripples.add(
                        PondRippleState(
                            xFrac = leaf.xFrac,
                            yFrac = pondLandingY,
                            progress = 0f,
                            maxRadiusFrac = 0.028f,
                            color = theme.pondHighlightColor
                        )
                    )
                }
            }
        }
    }

    private fun spawnFallingFruit(growthProgress: Float) {
        val span = POND_RX * (0.65f + 0.15f * growthProgress)
        val xFrac = (POND_CX + (rng.nextFloat() - 0.5f) * 2f * span)
            .coerceIn(POND_CX - POND_RX * 0.82f, POND_CX + POND_RX * 0.82f)
        fruits.add(
            FallingFruitState(
                id = nextFruitId++,
                xFrac = xFrac,
                yFrac = 0.30f + rng.nextFloat() * 0.06f,
                vy = 0.03f,
                color = theme.fruitColor,
                glowColor = theme.fruitGlowColor
            )
        )
    }

    private fun updateFruitsAndCatching(dt: Float) {
        val it = fruits.iterator()
        while (it.hasNext()) {
            val fruit = it.next()
            if (fruit.caughtSplashTimer >= 0f) {
                fruit.caughtSplashTimer += dt
                if (fruit.caughtSplashTimer >= 0.55f) {
                    it.remove()
                }
                continue
            }

            fruit.ageSec += dt
            if (fruit.ageSec < fruit.budDurationSec) {
                // Growing gently on the branch before detaching
                continue
            }

            if (fruit.landedTimer < 0f) {
                fruit.vy = (fruit.vy + 0.14f * dt).coerceAtMost(0.24f)
                fruit.yFrac += fruit.vy * dt

                // Can a leaping fish catch the fruit right as it nears the pond?
                if (fruit.yFrac >= POND_CY - 0.055f) {
                    val catcher = fishes.firstOrNull { fish ->
                        hypot(fish.xFrac - fruit.xFrac, (fish.yFrac - POND_CY) * 2.2f) < 0.065f
                    }
                    if (catcher != null && fruit.yFrac >= POND_CY - 0.038f) {
                        triggerFruitCatch(fruit, catcher)
                        continue
                    }
                }

                if (fruit.yFrac >= POND_CY) {
                    fruit.yFrac = POND_CY
                    fruit.landedTimer = 0f
                    ripples.add(
                        PondRippleState(
                            xFrac = fruit.xFrac,
                            yFrac = fruit.yFrac,
                            progress = 0f,
                            maxRadiusFrac = 0.048f,
                            color = fruit.glowColor
                        )
                    )
                }
            } else {
                fruit.landedTimer += dt
                // Slight surface bobbing while fish darts in to catch it
                fruit.yFrac = POND_CY + sin(fruit.landedTimer * 6f) * 0.004f
                val catcher = fishes.minByOrNull { fish ->
                    hypot(fish.xFrac - fruit.xFrac, (fish.yFrac - POND_CY) * 2f)
                }
                if (catcher != null && hypot(catcher.xFrac - fruit.xFrac, (catcher.yFrac - POND_CY) * 2f) < 0.062f) {
                    triggerFruitCatch(fruit, catcher)
                } else if (fruit.landedTimer >= 2.2f) {
                    if (catcher != null) {
                        triggerFruitCatch(fruit, catcher)
                    } else {
                        it.remove()
                    }
                }
            }
        }
    }

    private fun triggerFruitCatch(fruit: FallingFruitState, fish: PondFishState) {
        fruit.caughtSplashTimer = 0f
        totalFruitsCaught++
        fish.happyTimer = 1.4f
        if (fish.jumpOffsetFrac >= -0.002f) {
            fish.jumpVel = -0.15f
        }
        ripples.add(
            PondRippleState(
                xFrac = fruit.xFrac,
                yFrac = POND_CY,
                progress = 0f,
                maxRadiusFrac = 0.065f,
                color = fruit.glowColor
            )
        )
        ripples.add(
            PondRippleState(
                xFrac = fruit.xFrac,
                yFrac = POND_CY,
                progress = 0.15f,
                maxRadiusFrac = 0.042f,
                color = theme.pondHighlightColor
            )
        )
    }

    private fun updateFishes(dt: Float) {
        val activeFruit = fruits.firstOrNull { f ->
            f.caughtSplashTimer < 0f && (f.ageSec >= f.budDurationSec && f.yFrac >= 0.45f || f.landedTimer >= 0f)
        }
        val chaserId = if (activeFruit != null) {
            fishes.minByOrNull { hypot(it.xFrac - activeFruit.xFrac, (it.yFrac - POND_CY) * 2f) }?.id
        } else null

        fishes.forEach { fish ->
            fish.tailPhase = (fish.tailPhase + dt * (if (fish.happyTimer > 0f) 18f else 10.5f)) % 62.8f
            if (fish.happyTimer > 0f) {
                fish.happyTimer = (fish.happyTimer - dt).coerceAtLeast(0f)
            }

            // Playful leaps out of the pond water
            if (fish.jumpOffsetFrac < 0f || fish.jumpVel < 0f) {
                fish.jumpVel += 0.55f * dt
                fish.jumpOffsetFrac += fish.jumpVel * dt
                if (fish.jumpOffsetFrac >= 0f) {
                    fish.jumpOffsetFrac = 0f
                    fish.jumpVel = 0f
                    if (ripples.size < 12) {
                        ripples.add(
                            PondRippleState(
                                xFrac = fish.xFrac,
                                yFrac = fish.yFrac,
                                progress = 0f,
                                maxRadiusFrac = 0.044f,
                                color = theme.pondHighlightColor
                            )
                        )
                    }
                }
            } else {
                fish.playJumpCooldown -= dt
                if (fish.playJumpCooldown <= 0f) {
                    fish.playJumpCooldown = 4.2f + rng.nextFloat() * 4.5f
                    if (rng.nextFloat() < 0.7f) {
                        fish.jumpVel = -0.11f - rng.nextFloat() * 0.04f
                    }
                }
            }

            if (activeFruit != null && fish.id == chaserId) {
                // Swim toward the falling/landed fruit to catch it
                val targetX = activeFruit.xFrac.coerceIn(POND_CX - POND_RX * 0.85f, POND_CX + POND_RX * 0.85f)
                val targetY = POND_CY
                val dx = targetX - fish.xFrac
                val dy = targetY - fish.yFrac
                val dist = hypot(dx, dy).coerceAtLeast(0.001f)
                val chaseSpeed = 0.145f
                fish.vx = (dx / dist) * chaseSpeed
                fish.vy = (dy / dist) * chaseSpeed * 0.65f
                // Leap slightly as the fruit gets right overhead
                if (dist < 0.055f && activeFruit.yFrac in (POND_CY - 0.07f)..(POND_CY - 0.015f) && fish.jumpOffsetFrac >= -0.001f) {
                    fish.jumpVel = -0.14f
                }
            } else {
                // Playful meandering figure-8 inside the pond
                val swirl = sin(elapsedSec * 1.4f + fish.id * 1.7f) * 0.028f
                fish.vy += swirl * dt
                val maxSpeed = 0.078f
                val sp = hypot(fish.vx, fish.vy).coerceAtLeast(0.001f)
                if (sp > maxSpeed) {
                    fish.vx = (fish.vx / sp) * maxSpeed
                    fish.vy = (fish.vy / sp) * maxSpeed
                } else if (sp < 0.036f) {
                    val dir = if (fish.vx >= 0f) 1f else -1f
                    fish.vx = dir * 0.048f
                }
            }

            fish.xFrac += fish.vx * dt
            fish.yFrac += fish.vy * dt

            // Keep fish smoothly inside the pond ellipse
            val nx = (fish.xFrac - POND_CX) / (POND_RX * 0.82f)
            val ny = (fish.yFrac - POND_CY) / (POND_RY * 0.82f)
            val r2 = nx * nx + ny * ny
            if (r2 > 1f) {
                val inv = 1f / sqrt(r2)
                fish.xFrac = POND_CX + nx * inv * (POND_RX * 0.82f)
                fish.yFrac = POND_CY + ny * inv * (POND_RY * 0.82f)
                // Gently turn inward
                fish.vx = -nx * 0.052f + (rng.nextFloat() - 0.5f) * 0.02f
                fish.vy = -ny * 0.018f + (rng.nextFloat() - 0.5f) * 0.01f
            }
        }
    }

    companion object {
        const val POND_CX = 0.50f
        const val POND_CY = 0.80f
        const val POND_RX = 0.195f
        const val POND_RY = 0.046f
        private const val MAX_ACTIVE_LEAVES = 7
        private const val MAX_ACTIVE_FRUITS = 2
    }
}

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
    var isStopped: Boolean = config.isStopped
    var growthProgress: Float = if (motionType == WorldMotionType.LIVING_TREE) {
        config.growthProgress.coerceIn(WorldRegistry.TREE_INITIAL_GROWTH, 1.0f)
    } else {
        1.0f
    }
    var isMenuOpen: Boolean = false
    var isDragging: Boolean = false

    val treeEcosystem: TreeEcosystemState? = if (motionType == WorldMotionType.LIVING_TREE) {
        TreeEcosystemState(
            seed = config.instanceId.hashCode(),
            initialVariant = config.variantIndex
        )
    } else {
        null
    }

    val waterfallState: WaterfallState? = if (motionType == WorldMotionType.WATERFALL) {
        WaterfallState(seed = config.instanceId.hashCode() xor 0x3A7E)
    } else {
        null
    }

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
    val facesRightByDefault: Boolean = (componentId == WorldRegistry.ID_BIRDS)
    val shouldFlipHorizontal: Boolean
        get() = if (facesRightByDefault) !facingRight else facingRight

    var birdFrameIndex: Int = 0
        private set

    private var phase: Float = ((config.instanceId.hashCode() and 0xFF) / 255f) * (2f * PI.toFloat())
    private val birdRng = Random(config.instanceId.hashCode() xor 0x51A7)
    private var vx: Float
    private var vy: Float
    private var anchorY: Float

    // Realistic bird flight state machine (flap-climb -> glide-soar -> brief hover/bank)
    private enum class BirdFlightPhase { FLAP_CLIMB, GLIDE_SOAR, HOVER_PAUSE }
    private var birdPhase: BirdFlightPhase = BirdFlightPhase.FLAP_CLIMB
    private var birdPhaseTimer: Float = 1.6f
    private var birdAnimPhase: Float = (phase / (2f * PI.toFloat())) * WorldRegistry.BIRD_ANIM_FRAME_COUNT
    private var birdGlideSettled: Boolean = false
    private var birdTargetVx: Float = 96f
    private var birdCruisingSpeed: Float = 96f
    private var birdFlapIntervalToHover: Float = 8.5f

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
                WorldMotionType.BIRD_FLIGHT -> 0.18f + (indexHint % 3) * 0.15f
                WorldMotionType.LIVING_TREE -> 0.68f
                WorldMotionType.WATERFALL -> 0.32f + (indexHint % 2) * 0.14f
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
            WorldMotionType.BIRD_FLIGHT -> {
                birdCruisingSpeed = 84f + rng.nextFloat() * 38f
                vx = dir * birdCruisingSpeed
                birdTargetVx = vx
                vy = -18f - rng.nextFloat() * 20f
                facingRight = vx > 0f
                birdPhase = BirdFlightPhase.FLAP_CLIMB
                birdPhaseTimer = 1.2f + rng.nextFloat() * 1.1f
                birdFlapIntervalToHover = 7.5f + rng.nextFloat() * 5.0f
                birdFrameIndex = birdAnimPhase.toInt().coerceIn(0, WorldRegistry.BIRD_ANIM_FRAME_COUNT - 1)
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
            WorldMotionType.LIVING_TREE, WorldMotionType.WATERFALL -> {
                vx = 0f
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

        treeEcosystem?.syncVariant(variantIndex)

        if (isStopped) {
            clampToBounds(playgroundWidth, playgroundHeight, itemSizePx)
            return
        }

        phase = (phase + dt * 2.2f * speedMul) % (200f * PI.toFloat())

        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(0f)

        if (isDragging || isMenuOpen) {
            treeEcosystem?.tick(dt, speedMul, growthProgress, isStopped = false)
            waterfallState?.tick(dt, speedMul, isStopped = false)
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
            WorldMotionType.BIRD_FLIGHT -> {
                tickRealBirdFlight(dt, speedMul, maxX, maxY)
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
            WorldMotionType.LIVING_TREE -> {
                scaleXFactor = 1f
                scaleYFactor = 1f
                rotationDeg = if (isHeld) 0f else sin(phase * 0.35f) * 1.1f
                alpha = 1f
                if (!isHeld && growthProgress < 1.0f) {
                    growthProgress = (growthProgress + dt * 0.014f * speedMul).coerceAtMost(1.0f)
                }
                treeEcosystem?.tick(dt, speedMul, growthProgress, isStopped = false)
            }
            WorldMotionType.WATERFALL -> {
                scaleXFactor = 1f
                scaleYFactor = 1f
                rotationDeg = if (isHeld) 0f else sin(phase * 0.32f) * 0.8f
                alpha = 1f
                if (!isHeld && maxY > 2f) {
                    // Weightless floating cloud levitation
                    y = (anchorY + sin(phase * 0.52f) * 7f).coerceIn(0f, maxY)
                }
                waterfallState?.tick(dt, speedMul, isStopped = false)
            }
        }
    }

    private fun advanceBirdFlapFrames(effDt: Float, fps: Float): Float {
        birdAnimPhase = (birdAnimPhase + effDt * fps) % WorldRegistry.BIRD_ANIM_FRAME_COUNT
        birdFrameIndex = birdAnimPhase.toInt().coerceIn(0, WorldRegistry.BIRD_ANIM_FRAME_COUNT - 1)
        return (birdAnimPhase / WorldRegistry.BIRD_ANIM_FRAME_COUNT) * (2f * PI.toFloat())
    }

    private fun tickRealBirdFlight(dt: Float, speedMul: Float, maxX: Float, maxY: Float) {
        val effDt = dt * speedMul
        val baseFps = WorldRegistry.birdFlapFps(variantIndex)
        alpha = 1f
        // Real wing-flapping animation frames drive the wings; never squash/stretch the sprite
        scaleXFactor = 1f
        scaleYFactor = 1f

        if (isHeld) {
            // Smooth in-place hovering wing beats while held
            birdGlideSettled = false
            val cycleRad = advanceBirdFlapFrames(effDt, baseFps * 0.86f)
            val hoverPitch = -3.8f + sin(cycleRad) * 2.4f
            val signed = if (shouldFlipHorizontal) -hoverPitch else hoverPitch
            rotationDeg += (signed - rotationDeg) * (effDt * 8f).coerceAtMost(1f)
            return
        }

        birdPhaseTimer -= effDt
        birdFlapIntervalToHover -= effDt

        if (birdPhaseTimer <= 0f) {
            when (birdPhase) {
                BirdFlightPhase.FLAP_CLIMB -> {
                    // Transition cleanly from climbing wing beats into an outstretched glide
                    birdPhase = BirdFlightPhase.GLIDE_SOAR
                    birdGlideSettled = false
                    birdPhaseTimer = 1.40f + birdRng.nextFloat() * 1.40f
                }
                BirdFlightPhase.GLIDE_SOAR -> {
                    birdGlideSettled = false
                    if (birdFlapIntervalToHover <= 0f) {
                        birdPhase = BirdFlightPhase.HOVER_PAUSE
                        birdPhaseTimer = 0.95f + birdRng.nextFloat() * 0.90f
                        birdFlapIntervalToHover = 8.5f + birdRng.nextFloat() * 6.5f
                    } else {
                        birdPhase = BirdFlightPhase.FLAP_CLIMB
                        birdPhaseTimer = 1.25f + birdRng.nextFloat() * 1.10f
                        // Occasionally bank spontaneously toward a fresh sky arc
                        if (birdRng.nextFloat() < 0.28f) {
                            val nextDir = if (birdRng.nextBoolean()) 1f else -1f
                            birdCruisingSpeed = 82f + birdRng.nextFloat() * 44f
                            birdTargetVx = nextDir * birdCruisingSpeed
                        }
                    }
                }
                BirdFlightPhase.HOVER_PAUSE -> {
                    birdGlideSettled = false
                    birdPhase = BirdFlightPhase.FLAP_CLIMB
                    birdPhaseTimer = 1.35f + birdRng.nextFloat() * 0.95f
                    val nextDir = if (x < maxX * 0.25f) {
                        1f
                    } else if (x > maxX * 0.75f) {
                        -1f
                    } else if (birdRng.nextBoolean()) {
                        1f
                    } else {
                        -1f
                    }
                    birdCruisingSpeed = 86f + birdRng.nextFloat() * 42f
                    birdTargetVx = nextDir * birdCruisingSpeed
                    vy = -28f - birdRng.nextFloat() * 24f
                }
            }
        }

        // Smooth curved turning before reaching screen edges
        if (maxX > 40f) {
            val turnMarginX = (maxX * 0.12f).coerceAtLeast(24f)
            if (x < turnMarginX && birdTargetVx < 0f) {
                birdTargetVx = birdCruisingSpeed
            } else if (x > maxX - turnMarginX && birdTargetVx > 0f) {
                birdTargetVx = -birdCruisingSpeed
            }
        }

        val cycleRad: Float
        when (birdPhase) {
            BirdFlightPhase.FLAP_CLIMB -> {
                cycleRad = advanceBirdFlapFrames(effDt, baseFps * (0.98f + 0.10f * speedMul))
                val beat = sin(cycleRad)
                vx += (birdTargetVx * 1.10f - vx) * (effDt * 3.2f).coerceAtMost(1f)
                val desiredClimbVy = if (maxY > 20f && y < maxY * 0.14f) {
                    14f
                } else {
                    -32f + sin(phase * 0.9f) * 14f
                }
                vy += (desiredClimbVy - vy) * (effDt * 2.8f).coerceAtMost(1f)
                // Natural stroke-synced body bob while climbing
                y += (-beat * 18f) * effDt
            }
            BirdFlightPhase.GLIDE_SOAR -> {
                if (!birdGlideSettled) {
                    // Finish current stroke smoothly until wings rest in horizontal glide pose
                    val prevFrame = birdFrameIndex
                    cycleRad = advanceBirdFlapFrames(effDt, baseFps * 0.78f)
                    if (birdFrameIndex == WorldRegistry.BIRD_GLIDE_FRAME_INDEX ||
                        (prevFrame < WorldRegistry.BIRD_GLIDE_FRAME_INDEX && birdFrameIndex > WorldRegistry.BIRD_GLIDE_FRAME_INDEX)
                    ) {
                        birdFrameIndex = WorldRegistry.BIRD_GLIDE_FRAME_INDEX
                        birdAnimPhase = WorldRegistry.BIRD_GLIDE_FRAME_INDEX.toFloat() + 0.15f
                        birdGlideSettled = true
                    }
                } else {
                    birdFrameIndex = WorldRegistry.BIRD_GLIDE_FRAME_INDEX
                    cycleRad = (birdAnimPhase / WorldRegistry.BIRD_ANIM_FRAME_COUNT) * (2f * PI.toFloat())
                }

                vx += (birdTargetVx * 0.95f - vx) * (effDt * 2.1f).coerceAtMost(1f)
                // Gentle gravity swoop downward, pulling up slightly near bottom of sky
                val ceilingPull = if (maxY > 20f && y > maxY * 0.70f) -46f else 26f
                vy = (vy + ceilingPull * effDt).coerceIn(-68f, 62f)
            }
            BirdFlightPhase.HOVER_PAUSE -> {
                cycleRad = advanceBirdFlapFrames(effDt, baseFps * 1.06f)
                val beat = sin(cycleRad)
                vx += (0f - vx) * (effDt * 4.5f).coerceAtMost(1f)
                vy += (beat * 11f - vy) * (effDt * 5.0f).coerceAtMost(1f)
            }
        }

        // Gentle vertical sky-zone steering so birds soar smoothly within upper/mid screen
        if (maxY > 20f) {
            if (y < maxY * 0.06f && vy < 0f) {
                vy += 85f * effDt
            } else if (y > maxY * 0.78f && vy > 0f) {
                vy -= 95f * effDt
                if (birdPhase == BirdFlightPhase.GLIDE_SOAR) {
                    birdPhase = BirdFlightPhase.FLAP_CLIMB
                    birdGlideSettled = false
                    birdPhaseTimer = 1.3f
                }
            }
        }

        x += vx * effDt
        y += vy * effDt

        if (maxX > 2f) {
            if (x <= 0f) {
                x = 0f
                vx = abs(vx).coerceAtLeast(35f)
                birdTargetVx = birdCruisingSpeed
            } else if (x >= maxX) {
                x = maxX
                vx = -abs(vx).coerceAtLeast(35f)
                birdTargetVx = -birdCruisingSpeed
            }
        }
        if (maxY > 2f) {
            if (y <= 0f) {
                y = 0f
                vy = abs(vy) * 0.5f
            } else if (y >= maxY) {
                y = maxY
                vy = -abs(vy).coerceAtLeast(24f)
            }
        }

        if (abs(vx) > 8f) {
            facingRight = vx > 0f
        }

        // True trajectory-aligned pitch banking (+ subtle beat nod synced with stroke)
        val rawPitchDeg = (atan2(vy, abs(vx).coerceAtLeast(28f)) * (180f / PI.toFloat())).coerceIn(-20f, 18f)
        val flapNodDeg = if (birdPhase == BirdFlightPhase.FLAP_CLIMB) sin(cycleRad) * 2.5f else 0f
        val targetPitchDeg = rawPitchDeg + flapNodDeg
        val signedPitchDeg = if (shouldFlipHorizontal) -targetPitchDeg else targetPitchDeg
        rotationDeg += (signedPitchDeg - rotationDeg) * (effDt * 8.5f).coerceAtMost(1f)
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

