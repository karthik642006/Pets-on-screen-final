package com.petsonscreen.app.characters

import com.petsonscreen.app.model.CharacterActionStyle
import com.petsonscreen.app.model.WorldRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class MovementTickOutput(
    val nextX: Float,
    val nextY: Float,
    val facingRight: Boolean,
    val normalizedSpeedFrac: Float,
    val distanceMovedPx: Float,
    val nearestPeer: SiblingSpatialInfo?,
    val nearestPeerDistPx: Float,
    val nearestWorldObject: SiblingSpatialInfo?,
    val nearestWorldObjectDistPx: Float
)

class CharacterMovementController(
    seed: Int,
    initialVariant: Int
) {
    private val rng = Random(seed xor 0x3F1B)
    var profile: CharacterPersonalityProfile = CharacterPersonalities.forVariant(initialVariant)
        private set

    var vx: Float = 0f
        private set
    var vy: Float = 0f
        private set
    var targetVx: Float = 0f
        private set
    var targetVy: Float = 0f
        private set
    var facingRight: Boolean = rng.nextBoolean()
        private set
    var currentSpeedPx: Float = 0f
        private set

    private var wanderCurvePhase: Float = rng.nextFloat() * 6.28f
    private var wanderRetargetSec: Float = 0.8f
    private var desiredHeadingRad: Float = if (facingRight) 0f else PI.toFloat()

    fun syncVariant(variantIndex: Int) {
        profile = CharacterPersonalities.forVariant(variantIndex)
    }

    fun setFacing(faceRight: Boolean) {
        facingRight = faceRight
        desiredHeadingRad = if (faceRight) 0f else PI.toFloat()
    }

    fun faceTowardDelta(dx: Float) {
        if (abs(dx) > 4f) {
            setFacing(dx > 0f)
        }
    }

    fun chooseFreshHeading(
        x: Float,
        y: Float,
        maxX: Float,
        minWalkY: Float,
        maxWalkY: Float
    ) {
        var baseAngle = (rng.nextFloat() - 0.5f) * 0.72f
        val goRight = when {
            maxX > 20f && x < maxX * 0.16f -> true
            maxX > 20f && x > maxX * 0.84f -> false
            else -> rng.nextFloat() < 0.75f && facingRight || (rng.nextFloat() < 0.45f)
        }
        if (!goRight) {
            baseAngle = PI.toFloat() - baseAngle
        }
        if (maxWalkY > minWalkY + 12f) {
            if (y < minWalkY + (maxWalkY - minWalkY) * 0.22f) {
                baseAngle = if (goRight) abs(baseAngle).coerceIn(0.15f, 0.55f) else PI.toFloat() - abs(baseAngle).coerceIn(0.15f, 0.55f)
            } else if (y > maxWalkY - (maxWalkY - minWalkY) * 0.22f) {
                baseAngle = if (goRight) -abs(baseAngle).coerceIn(0.15f, 0.55f) else -PI.toFloat() + abs(baseAngle).coerceIn(0.15f, 0.55f)
            }
        }
        desiredHeadingRad = baseAngle
        wanderRetargetSec = 1.6f + rng.nextFloat() * 2.4f
    }

    fun tick(
        dt: Float,
        speedMul: Float,
        animState: CharacterAnimState,
        style: CharacterActionStyle,
        actionActive: Boolean,
        selfId: String,
        curX: Float,
        curY: Float,
        itemSizePx: Float,
        stageW: Float,
        stageH: Float,
        isHeld: Boolean,
        siblings: List<SiblingSpatialInfo>
    ): MovementTickOutput {
        val maxX = (stageW - itemSizePx).coerceAtLeast(0f)
        val maxY = (stageH - itemSizePx).coerceAtLeast(0f)
        val minWalkY = (maxY * 0.28f).coerceAtLeast(0f)
        val maxWalkY = maxY.coerceAtLeast(minWalkY)

        val selfCx = curX + itemSizePx * 0.5f
        val selfCy = curY + itemSizePx * 0.5f

        // Detect closest peer character & closest world object (butterflies/trees/waterfalls/birds)
        var nearestPeer: SiblingSpatialInfo? = null
        var nearestPeerDist = Float.MAX_VALUE
        var nearestWorld: SiblingSpatialInfo? = null
        var nearestWorldDist = Float.MAX_VALUE

        var sepFx = 0f
        var sepFy = 0f

        for (sib in siblings) {
            if (sib.instanceId == selfId) continue
            val dx = selfCx - sib.centerX
            val dy = selfCy - sib.centerY
            val dist = hypot(dx, dy).coerceAtLeast(0.01f)
            if (sib.componentId == WorldRegistry.ID_CHARACTERS) {
                if (dist < nearestPeerDist) {
                    nearestPeerDist = dist
                    nearestPeer = sib
                }
                // Soft pairwise separation radius so characters do not overlap/stack
                val minAllowed = ((itemSizePx * 0.5f + sib.radiusPx) * 0.72f).coerceAtLeast(24f)
                if (dist < minAllowed && !isHeld && animState != CharacterAnimState.DRAGGED) {
                    val push = ((minAllowed - dist) / minAllowed).coerceIn(0f, 1f)
                    val nx = dx / dist
                    val ny = dy / dist
                    sepFx += nx * push * 145f
                    sepFy += ny * push * 95f
                }
            } else if (sib.componentId == WorldRegistry.ID_BUTTERFLIES ||
                sib.componentId == WorldRegistry.ID_TREES ||
                sib.componentId == WorldRegistry.ID_WATERFALLS ||
                sib.componentId == WorldRegistry.ID_BIRDS ||
                sib.componentId == WorldRegistry.ID_DRAGONS
            ) {
                if (dist < nearestWorldDist) {
                    nearestWorldDist = dist
                    nearestWorld = sib
                }
            }
        }

        if (isHeld || animState == CharacterAnimState.DRAGGED || animState == CharacterAnimState.RIDING_DRAGON) {
            vx = 0f
            vy = 0f
            targetVx = 0f
            targetVy = 0f
            currentSpeedPx = 0f
            return MovementTickOutput(
                nextX = curX.coerceIn(0f, maxX),
                nextY = curY.coerceIn(0f, maxY),
                facingRight = facingRight,
                normalizedSpeedFrac = 0f,
                distanceMovedPx = 0f,
                nearestPeer = nearestPeer,
                nearestPeerDistPx = nearestPeerDist,
                nearestWorldObject = nearestWorld,
                nearestWorldObjectDistPx = nearestWorldDist
            )
        }

        wanderCurvePhase = (wanderCurvePhase + dt * 1.35f) % (200f * PI.toFloat())
        wanderRetargetSec -= dt
        if (wanderRetargetSec <= 0f) {
            chooseFreshHeading(curX, curY, maxX, minWalkY, maxWalkY)
        }

        // Compute target velocity by state
        val isMovingState = when (animState) {
            CharacterAnimState.WALKING,
            CharacterAnimState.RUNNING -> true
            CharacterAnimState.SPECIAL_ACTION -> actionActive && (
                style == CharacterActionStyle.TIDAL_SURF ||
                    style == CharacterActionStyle.SPEAR_LEAP ||
                    style == CharacterActionStyle.COSMIC_ORB
                )
            else -> false
        }

        if (isMovingState) {
            val baseSpeed = when {
                animState == CharacterAnimState.RUNNING -> profile.runSpeedPx
                animState == CharacterAnimState.SPECIAL_ACTION && style == CharacterActionStyle.TIDAL_SURF ->
                    profile.walkSpeedPx * 1.48f
                animState == CharacterAnimState.SPECIAL_ACTION && style == CharacterActionStyle.SPEAR_LEAP ->
                    profile.walkSpeedPx * 1.28f
                animState == CharacterAnimState.SPECIAL_ACTION && style == CharacterActionStyle.COSMIC_ORB ->
                    profile.walkSpeedPx * 0.72f
                else -> profile.walkSpeedPx
            }
            // Gently curve before hitting stage margins
            if (maxX > 24f) {
                val edgeMargin = (maxX * 0.12f).coerceAtLeast(18f)
                if (curX < edgeMargin && cos(desiredHeadingRad) < 0f) {
                    desiredHeadingRad = (rng.nextFloat() - 0.5f) * 0.45f
                } else if (curX > maxX - edgeMargin && cos(desiredHeadingRad) > 0f) {
                    desiredHeadingRad = PI.toFloat() + (rng.nextFloat() - 0.5f) * 0.45f
                }
            }
            val curveOffset = sin(wanderCurvePhase) * 0.22f
            val h = desiredHeadingRad + curveOffset
            targetVx = cos(h) * baseSpeed
            targetVy = sin(h) * (baseSpeed * 0.42f)
        } else {
            targetVx = 0f
            targetVy = 0f
        }

        // Apply separation force safely on moving/standing states
        val desiredTotalVx = targetVx + sepFx
        val desiredTotalVy = targetVy + sepFy

        // Smooth acceleration & deceleration
        val accelRate = if (isMovingState) 5.5f else 8.0f
        val blend = (dt * accelRate).coerceAtMost(1f)
        vx += (desiredTotalVx - vx) * blend
        vy += (desiredTotalVy - vy) * blend

        var nextX = curX + vx * dt * speedMul
        var nextY = curY + vy * dt * speedMul

        // Enforce horizontal boundary and smooth turn-back
        if (maxX > 2f) {
            if (nextX <= 0f) {
                nextX = 0f
                vx = abs(vx) * 0.6f
                if (cos(desiredHeadingRad) < 0f) desiredHeadingRad = 0f
            } else if (nextX >= maxX) {
                nextX = maxX
                vx = -abs(vx) * 0.6f
                if (cos(desiredHeadingRad) > 0f) desiredHeadingRad = PI.toFloat()
            }
        } else {
            nextX = 0f
        }

        // Enforce walkable floor band
        if (maxWalkY > minWalkY + 2f) {
            if (nextY < minWalkY) {
                nextY = minWalkY
                vy = abs(vy) * 0.4f
            } else if (nextY > maxWalkY) {
                nextY = maxWalkY
                vy = -abs(vy) * 0.4f
            }
        } else {
            nextY = nextY.coerceIn(0f, maxY)
        }

        // Soft post-step push away from overlapping sibling characters
        if (abs(sepFx) > 2f && maxX > 4f) {
            nextX = (nextX + sepFx * dt * 0.25f).coerceIn(0f, maxX)
            nextY = (nextY + sepFy * dt * 0.25f).coerceIn(minWalkY, maxWalkY)
            if (abs(sepFx) > 28f && isMovingState) {
                desiredHeadingRad = atan2(sepFy, sepFx)
            }
        }

        // Turn facing direction smoothly without jitter on tiny forces
        if (abs(targetVx) > 8f) {
            facingRight = vx > 0f
        } else if (abs(vx) > 26f && abs(sepFx) < 10f) {
            facingRight = vx > 0f
        }

        val moved = hypot(nextX - curX, nextY - curY)
        currentSpeedPx = hypot(vx, vy)
        val normSpeed = (currentSpeedPx / profile.runSpeedPx.coerceAtLeast(1f)).coerceIn(0f, 1.15f)

        return MovementTickOutput(
            nextX = nextX,
            nextY = nextY,
            facingRight = facingRight,
            normalizedSpeedFrac = normSpeed,
            distanceMovedPx = moved,
            nearestPeer = nearestPeer,
            nearestPeerDistPx = nearestPeerDist,
            nearestWorldObject = nearestWorld,
            nearestWorldObjectDistPx = nearestWorldDist
        )
    }
}
