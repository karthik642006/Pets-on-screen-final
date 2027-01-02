package com.petsonscreen.app.dragons

import com.petsonscreen.app.characters.SiblingSpatialInfo
import com.petsonscreen.app.model.WorldRegistry
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

data class DragonMoveOutput(
    val nextX: Float,
    val nextY: Float,
    val facingRight: Boolean,
    val pitchDeg: Float,
    val altitudeFrac: Float,
    val landedJustNow: Boolean,
    val tookOffJustNow: Boolean,
    val divePullUpJustNow: Boolean
)

class DragonMovementController(
    seed: Int,
    initialVariant: Int
) {
    private val rng = Random(seed xor 0x4A9E)
    var spec: DragonThemeSpec = DragonRegistry.forVariant(initialVariant)
        private set

    var vx: Float = (if (rng.nextBoolean()) 1f else -1f) * spec.cruiseSpeedPx
        private set
    var vy: Float = -18f
        private set
    var facingRight: Boolean = vx > 0f
        private set

    private var curvePhase: Float = rng.nextFloat() * 6.28f
    private var desiredDirX: Float = if (facingRight) 1f else -1f
    private var desiredAltFrac: Float = 0.24f + rng.nextFloat() * 0.22f
    private var landingTargetX: Float = -1f
    private var landingTargetY: Float = -1f
    private var diveTargetX: Float = -1f
    private var diveBottomY: Float = -1f
    private var retargetTimerSec: Float = 1.8f

    fun syncVariant(variantIndex: Int) {
        spec = DragonRegistry.forVariant(variantIndex)
    }

    fun setFacing(faceRight: Boolean) {
        facingRight = faceRight
        desiredDirX = if (faceRight) 1f else -1f
    }

    fun prepareTakeOff(curX: Float, maxX: Float) {
        desiredDirX = when {
            maxX > 24f && curX < maxX * 0.22f -> 1f
            maxX > 24f && curX > maxX * 0.78f -> -1f
            else -> if (facingRight) 1f else -1f
        }
        facingRight = desiredDirX > 0f
        desiredAltFrac = 0.14f + rng.nextFloat() * 0.24f
        vy = 0f
    }

    fun prepareDive(curX: Float, curY: Float, maxX: Float, maxY: Float) {
        desiredDirX = when {
            maxX > 32f && curX < maxX * 0.25f -> 1f
            maxX > 32f && curX > maxX * 0.75f -> -1f
            else -> if (facingRight) 1f else -1f
        }
        facingRight = desiredDirX > 0f
        diveTargetX = (curX + desiredDirX * (maxX * 0.38f).coerceAtLeast(140f)).coerceIn(0f, maxX)
        val minPullUpY = (curY + maxY * 0.24f).coerceAtMost(maxY * 0.70f)
        diveBottomY = minPullUpY.coerceIn(maxY * 0.42f, (maxY * 0.72f).coerceAtLeast(curY))
    }

    fun prepareLandingSpot(
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        siblings: List<SiblingSpatialInfo>
    ) {
        val groundMinY = (maxY * 0.66f).coerceAtLeast(0f)
        val groundMaxY = (maxY * 0.86f).coerceAtLeast(groundMinY)
        val candidateGroundY = groundMinY + (groundMaxY - groundMinY) * (0.25f + rng.nextFloat() * 0.55f)

        val groundHero = siblings
            .filter { it.componentId == WorldRegistry.ID_CHARACTERS }
            .minByOrNull { abs(it.centerX - (curX + itemSizePx * 0.5f)) }

        landingTargetX = if (groundHero != null && maxX > 40f && rng.nextFloat() < 0.68f) {
            val offset = if (groundHero.centerX < maxX * 0.5f) itemSizePx * 0.28f else -itemSizePx * 0.28f
            (groundHero.centerX - itemSizePx * 0.5f + offset).coerceIn(maxX * 0.08f, maxX * 0.92f)
        } else {
            (maxX * (0.15f + rng.nextFloat() * 0.70f)).coerceIn(0f, maxX)
        }
        landingTargetY = candidateGroundY.coerceIn(0f, maxY)
        val dx = landingTargetX - curX
        if (abs(dx) > 12f) {
            desiredDirX = if (dx > 0f) 1f else -1f
            facingRight = desiredDirX > 0f
        }
    }

    fun tick(
        dt: Float,
        speedMul: Float,
        flightState: DragonFlightState,
        stateElapsedSec: Float,
        stateDurationSec: Float,
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float
    ): DragonMoveOutput {
        val effDt = (dt * speedMul).coerceIn(0.001f, 0.12f)
        curvePhase = (curvePhase + effDt * 1.45f) % (200f * PI.toFloat())
        val groundY = (maxY * 0.76f).coerceAtLeast(1f)
        val altFracNow = if (groundY > 1f) (1f - (curY / groundY)).coerceIn(0f, 1f) else 0.5f

        if (flightState == DragonFlightState.HELD || flightState == DragonFlightState.DRAGGED) {
            vx *= 0.8f
            vy *= 0.8f
            return DragonMoveOutput(
                nextX = curX.coerceIn(0f, maxX),
                nextY = curY.coerceIn(0f, maxY),
                facingRight = facingRight,
                pitchDeg = 0f,
                altitudeFrac = altFracNow,
                landedJustNow = false,
                tookOffJustNow = false,
                divePullUpJustNow = false
            )
        }

        if (flightState == DragonFlightState.LANDED || flightState == DragonFlightState.RESTING) {
            vx = 0f
            vy = 0f
            return DragonMoveOutput(
                nextX = curX.coerceIn(0f, maxX),
                nextY = curY.coerceIn(0f, maxY),
                facingRight = facingRight,
                pitchDeg = 0f,
                altitudeFrac = 0f,
                landedJustNow = false,
                tookOffJustNow = false,
                divePullUpJustNow = false
            )
        }

        if (flightState == DragonFlightState.WALKING) {
            if (maxX > 24f) {
                val edge = (maxX * 0.10f).coerceAtLeast(18f)
                if (curX < edge && desiredDirX < 0f) desiredDirX = 1f
                else if (curX > maxX - edge && desiredDirX > 0f) desiredDirX = -1f
            }
            val walkSpeed = (spec.cruiseSpeedPx * 0.48f).coerceIn(46f, 76f)
            vx += (desiredDirX * walkSpeed - vx) * (effDt * 6f).coerceAtMost(1f)
            vy = 0f
            val nx = (curX + vx * effDt).coerceIn(0f, maxX)
            val groundMinY = (maxY * 0.66f).coerceAtLeast(0f)
            val groundTargetY = curY.coerceIn(groundMinY, maxY.coerceAtLeast(groundMinY))
            facingRight = desiredDirX > 0f
            return DragonMoveOutput(
                nextX = nx,
                nextY = groundTargetY,
                facingRight = facingRight,
                pitchDeg = 0f,
                altitudeFrac = 0f,
                landedJustNow = false,
                tookOffJustNow = false,
                divePullUpJustNow = false
            )
        }

        if (flightState == DragonFlightState.ROARING) {
            if (altFracNow < 0.08f) {
                vx = 0f
                vy = 0f
                return DragonMoveOutput(
                    nextX = curX.coerceIn(0f, maxX),
                    nextY = curY.coerceIn(0f, maxY),
                    facingRight = facingRight,
                    pitchDeg = -7f,
                    altitudeFrac = 0f,
                    landedJustNow = false,
                    tookOffJustNow = false,
                    divePullUpJustNow = false
                )
            }
            vx += (desiredDirX * spec.cruiseSpeedPx * 0.22f - vx) * (effDt * 3.5f).coerceAtMost(1f)
            vy += (sin(curvePhase * 2f) * 14f - vy) * (effDt * 4f).coerceAtMost(1f)
            val nx = (curX + vx * effDt).coerceIn(0f, maxX)
            val ny = (curY + vy * effDt).coerceIn(0f, maxY)
            return DragonMoveOutput(
                nextX = nx,
                nextY = ny,
                facingRight = facingRight,
                pitchDeg = -9f,
                altitudeFrac = if (groundY > 1f) (1f - (ny / groundY)).coerceIn(0f, 1f) else 0.5f,
                landedJustNow = false,
                tookOffJustNow = false,
                divePullUpJustNow = false
            )
        }

        if (flightState == DragonFlightState.TAKING_OFF) {
            if (stateElapsedSec < 0.24f) {
                vx = 0f
                vy = 0f
                return DragonMoveOutput(
                    nextX = curX.coerceIn(0f, maxX),
                    nextY = curY.coerceIn(0f, maxY),
                    facingRight = facingRight,
                    pitchDeg = 4f,
                    altitudeFrac = altFracNow,
                    landedJustNow = false,
                    tookOffJustNow = false,
                    divePullUpJustNow = false
                )
            }
            val targetVx = desiredDirX * spec.cruiseSpeedPx * 0.96f
            val targetVy = -195f - spec.cruiseSpeedPx * 0.26f
            vx += (targetVx - vx) * (effDt * 5.4f).coerceAtMost(1f)
            vy += (targetVy - vy) * (effDt * 6.0f).coerceAtMost(1f)

            var nx = curX + vx * effDt
            var ny = curY + vy * effDt
            if (maxX > 2f) {
                if (nx <= 0f) { nx = 0f; desiredDirX = 1f; vx = abs(vx) }
                else if (nx >= maxX) { nx = maxX; desiredDirX = -1f; vx = -abs(vx) }
            } else nx = 0f
            ny = ny.coerceIn(0f, maxY)
            facingRight = desiredDirX > 0f
            val newAlt = if (groundY > 1f) (1f - (ny / groundY)).coerceIn(0f, 1f) else 0.5f
            return DragonMoveOutput(
                nextX = nx,
                nextY = ny,
                facingRight = facingRight,
                pitchDeg = -18f,
                altitudeFrac = newAlt,
                landedJustNow = false,
                tookOffJustNow = (stateElapsedSec >= 0.24f && stateElapsedSec < 0.32f),
                divePullUpJustNow = false
            )
        }

        if (flightState == DragonFlightState.DIVING) {
            if (diveBottomY < 0f) {
                prepareDive(curX, curY, maxX, maxY)
            }
            val progress = (stateElapsedSec / stateDurationSec.coerceAtLeast(0.4f)).coerceIn(0f, 1f)
            val pullUpPhase = progress >= 0.68f
            val targetVx = desiredDirX * spec.cruiseSpeedPx * (if (pullUpPhase) 1.38f else 1.58f)
            val targetVy = if (pullUpPhase || (maxY > 20f && curY >= diveBottomY)) {
                -95f - spec.cruiseSpeedPx * 0.25f
            } else {
                235f + spec.cruiseSpeedPx * 0.45f
            }
            vx += (targetVx - vx) * (effDt * 5.2f).coerceAtMost(1f)
            vy += (targetVy - vy) * (effDt * 5.6f).coerceAtMost(1f)

            var nx = curX + vx * effDt
            var ny = curY + vy * effDt
            if (maxX > 2f) {
                if (nx <= 0f) { nx = 0f; desiredDirX = 1f; vx = abs(vx) }
                else if (nx >= maxX) { nx = maxX; desiredDirX = -1f; vx = -abs(vx) }
            } else nx = 0f
            val floorCap = (maxY * 0.74f).coerceAtLeast(0f)
            ny = ny.coerceIn(0f, floorCap)
            facingRight = desiredDirX > 0f
            val divePitch = (atan2(vy, abs(vx).coerceAtLeast(48f)) * (180f / PI.toFloat())).coerceIn(-16f, 28f)
            val newAlt = if (groundY > 1f) (1f - (ny / groundY)).coerceIn(0f, 1f) else 0.5f
            return DragonMoveOutput(
                nextX = nx,
                nextY = ny,
                facingRight = facingRight,
                pitchDeg = divePitch,
                altitudeFrac = newAlt,
                landedJustNow = false,
                tookOffJustNow = false,
                divePullUpJustNow = pullUpPhase
            )
        }

        if (flightState == DragonFlightState.SWOOP_LANDING) {
            if (landingTargetX < 0f || landingTargetY < 0f) {
                landingTargetX = maxX * 0.5f
                landingTargetY = (maxY * 0.76f).coerceIn(0f, maxY)
            }
            val dx = landingTargetX - curX
            val dy = landingTargetY - curY
            val dist = hypot(dx, dy).coerceAtLeast(1f)
            val flareDist = (itemSizePx * 0.65f).coerceAtLeast(42f)

            if (dist < 14f || (curY >= landingTargetY - 4f && abs(dx) < flareDist)) {
                vx = 0f
                vy = 0f
                val finalY = landingTargetY.coerceIn(0f, maxY)
                return DragonMoveOutput(
                    nextX = curX.coerceIn(0f, maxX),
                    nextY = finalY,
                    facingRight = facingRight,
                    pitchDeg = 0f,
                    altitudeFrac = 0f,
                    landedJustNow = true,
                    tookOffJustNow = false,
                    divePullUpJustNow = false
                )
            }

            val approachSpeed = if (dist < flareDist) {
                (spec.cruiseSpeedPx * 0.45f).coerceAtLeast(42f)
            } else {
                spec.cruiseSpeedPx * 1.15f
            }
            val desVx = (dx / dist) * approachSpeed
            val desVy = (dy / dist) * approachSpeed
            vx += (desVx - vx) * (effDt * 4.6f).coerceAtMost(1f)
            vy += (desVy - vy) * (effDt * 4.8f).coerceAtMost(1f)
            if (abs(vx) > 12f) {
                facingRight = vx > 0f
                desiredDirX = if (facingRight) 1f else -1f
            }
            val nx = (curX + vx * effDt).coerceIn(0f, maxX)
            val ny = (curY + vy * effDt).coerceIn(0f, maxY)
            val flarePitch = if (dist < flareDist * 1.4f) -12f else (atan2(vy, abs(vx).coerceAtLeast(36f)) * 180f / PI.toFloat()).coerceIn(-12f, 16f)
            val newAlt = if (groundY > 1f) (1f - (ny / groundY)).coerceIn(0f, 1f) else 0.5f
            return DragonMoveOutput(
                nextX = nx,
                nextY = ny,
                facingRight = facingRight,
                pitchDeg = flarePitch,
                altitudeFrac = newAlt,
                landedJustNow = false,
                tookOffJustNow = false,
                divePullUpJustNow = false
            )
        }

        // FLYING or GLIDING sky navigation
        retargetTimerSec -= effDt
        if (retargetTimerSec <= 0f) {
            retargetTimerSec = 2.0f + rng.nextFloat() * 2.2f
            desiredAltFrac = 0.08f + rng.nextFloat() * 0.38f
            if (rng.nextFloat() < 0.28f) {
                desiredDirX = -desiredDirX
            }
        }

        if (maxX > 40f) {
            val edgeMargin = (maxX * 0.14f).coerceAtLeast(28f)
            if (curX < edgeMargin && desiredDirX < 0f) desiredDirX = 1f
            else if (curX > maxX - edgeMargin && desiredDirX > 0f) desiredDirX = -1f
        }

        val speedFactor = if (flightState == DragonFlightState.GLIDING) 0.86f else 1.04f
        val targetVx = desiredDirX * spec.cruiseSpeedPx * speedFactor
        val targetY = (maxY * desiredAltFrac).coerceIn(0f, maxY * 0.62f)
        val verticalPull = ((targetY - curY) * 1.35f).coerceIn(-68f, 68f)
        val thermalWave = sin(curvePhase * 1.2f) * (if (flightState == DragonFlightState.GLIDING) 18f else 26f)
        val targetVy = verticalPull + thermalWave

        val turnRate = if (flightState == DragonFlightState.GLIDING) 2.2f else 3.2f
        vx += (targetVx - vx) * (effDt * turnRate).coerceAtMost(1f)
        vy += (targetVy - vy) * (effDt * 3.0f).coerceAtMost(1f)

        var nx = curX + vx * effDt
        var ny = curY + vy * effDt
        if (maxX > 2f) {
            if (nx <= 0f) {
                nx = 0f
                desiredDirX = 1f
                vx = abs(vx).coerceAtLeast(40f)
            } else if (nx >= maxX) {
                nx = maxX
                desiredDirX = -1f
                vx = -abs(vx).coerceAtLeast(40f)
            }
        } else nx = 0f

        val skyMaxY = (maxY * 0.66f).coerceAtLeast(0f)
        if (ny < 0f) {
            ny = 0f
            vy = abs(vy) * 0.35f
        } else if (skyMaxY > 4f && ny > skyMaxY) {
            ny = skyMaxY
            vy = -abs(vy) * 0.4f
        }

        if (abs(vx) > 10f) {
            facingRight = vx > 0f
        }

        val pitchDeg = (atan2(vy, abs(vx).coerceAtLeast(42f)) * (180f / PI.toFloat())).coerceIn(-16f, 15f)
        val newAlt = if (groundY > 1f) (1f - (ny / groundY)).coerceIn(0f, 1f) else 0.5f

        return DragonMoveOutput(
            nextX = nx,
            nextY = ny,
            facingRight = facingRight,
            pitchDeg = pitchDeg,
            altitudeFrac = newAlt,
            landedJustNow = false,
            tookOffJustNow = false,
            divePullUpJustNow = false
        )
    }
}
