package com.petsonscreen.app.dragons

import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class DragonAnimationController(
    seed: Int
) {
    private val rng = Random(seed xor 0x3D91)
    private var currentPose = DragonSkeletalPose()
    private var activeClip: DragonClipKind = DragonClipKind.FLY
    private var frameCursor: Float = rng.nextFloat() * DragonClipKind.FLY.frameCount
    private var lastFrameIndex: Int = 0

    fun reset() {
        currentPose = DragonSkeletalPose()
        activeClip = DragonClipKind.FLY
        frameCursor = 0f
        lastFrameIndex = 0
    }

    /**
     * Evaluates clip & frame index across all 46 sprite sheet frames
     * (FLY, GLIDE, ROAR, DIVE, TAKE_OFF, LAND, WALK, IDLE, REST),
     * plus smooth trajectory pitch banking, breath flame sync, dive wind intensity, and ground shadow.
     */
    fun evaluatePose(
        dt: Float,
        elapsedSec: Float,
        stateElapsedSec: Float,
        stateDurationSec: Float,
        flightState: DragonFlightState,
        spec: DragonThemeSpec,
        movePitchDeg: Float,
        altitudeFrac: Float,
        dragTiltDeg: Float,
        breathIntensity: Float,
        speechBubbleText: String?,
        speechBubbleAlpha: Float
    ): Pair<DragonSkeletalPose, Boolean> {
        val targetClip = when (flightState) {
            DragonFlightState.TAKING_OFF -> DragonClipKind.TAKE_OFF
            DragonFlightState.FLYING,
            DragonFlightState.HELD,
            DragonFlightState.DRAGGED -> DragonClipKind.FLY
            DragonFlightState.GLIDING -> DragonClipKind.GLIDE
            DragonFlightState.DIVING -> DragonClipKind.DIVE
            DragonFlightState.ROARING -> DragonClipKind.ROAR
            DragonFlightState.SWOOP_LANDING -> DragonClipKind.LAND
            DragonFlightState.WALKING -> DragonClipKind.WALK
            DragonFlightState.LANDED -> DragonClipKind.IDLE
            DragonFlightState.RESTING -> DragonClipKind.REST
        }

        if (targetClip != activeClip) {
            activeClip = targetClip
            frameCursor = 0f
            lastFrameIndex = 0
        }

        val count = activeClip.frameCount.coerceAtLeast(1)
        val frameIndex: Int
        var didDownstroke = false

        when (flightState) {
            DragonFlightState.GLIDING -> {
                val fps = DragonClipKind.GLIDE.defaultFps
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
            }
            DragonFlightState.SWOOP_LANDING -> {
                val progress = ((1f - altitudeFrac) * 0.85f + (stateElapsedSec / 2.2f) * 0.15f).coerceIn(0f, 1f)
                frameIndex = (progress * (count - 1)).toInt().coerceIn(0, count - 1)
                frameCursor = frameIndex.toFloat()
            }
            DragonFlightState.TAKING_OFF -> {
                if (stateElapsedSec < 0.24f) {
                    // Rapid crouch-to-spread launch preparation (f29 -> f28 -> f27)
                    val launchT = (stateElapsedSec / 0.24f).coerceIn(0f, 1f)
                    frameIndex = (launchT * 2.4f).toInt().coerceIn(0, 2)
                    frameCursor = frameIndex.toFloat()
                } else {
                    // Loop flight wing-beat indices [3..9] in TAKE_OFF clip (f05,f00,f01,f08..f11)
                    val loopLen = (count - 3).coerceAtLeast(1)
                    val flyRate = DragonClipKind.TAKE_OFF.defaultFps
                    frameCursor = 3f + ((frameCursor - 3f).coerceAtLeast(0f) + dt * flyRate) % loopLen
                    frameIndex = frameCursor.toInt().coerceIn(3, count - 1)
                    didDownstroke = (lastFrameIndex < 6 && frameIndex >= 6)
                }
            }
            DragonFlightState.FLYING -> {
                val fps = DragonClipKind.FLY.defaultFps * (spec.wingBeatHz / 1.15f)
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
                didDownstroke = (lastFrameIndex < 6 && frameIndex >= 6)
            }
            DragonFlightState.DIVING -> {
                val fps = DragonClipKind.DIVE.defaultFps
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
            }
            DragonFlightState.HELD, DragonFlightState.DRAGGED -> {
                val fps = DragonClipKind.FLY.defaultFps * 0.90f
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
            }
            DragonFlightState.ROARING -> {
                // Ramp smoothly from f12 (mouth open) through f19 (full blazing breath blast), holding peak cleanly
                val roarT = (stateElapsedSec / stateDurationSec.coerceAtLeast(0.8f)).coerceIn(0f, 1f)
                frameIndex = when {
                    roarT < 0.45f -> ((roarT / 0.45f) * 6f).toInt().coerceIn(0, 6)
                    roarT < 0.88f -> if ((elapsedSec * 9f).toInt() % 2 == 0) 7 else 6
                    else -> 5
                }
                frameCursor = frameIndex.toFloat()
            }
            DragonFlightState.WALKING -> {
                val fps = DragonClipKind.WALK.defaultFps
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
            }
            DragonFlightState.LANDED -> {
                val fps = DragonClipKind.IDLE.defaultFps
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
            }
            DragonFlightState.RESTING -> {
                val fps = DragonClipKind.REST.defaultFps
                frameCursor = (frameCursor + dt * fps) % count
                frameIndex = frameCursor.toInt().coerceIn(0, count - 1)
            }
        }
        lastFrameIndex = frameIndex

        val bobWave = sin(elapsedSec * 3.0f)
        val bodyBobY = when (flightState) {
            DragonFlightState.FLYING -> sin((frameIndex / 12f) * 2f * PI.toFloat()) * 0.018f
            DragonFlightState.GLIDING -> bobWave * 0.010f
            DragonFlightState.DIVING -> bobWave * 0.008f
            DragonFlightState.TAKING_OFF -> -0.014f
            DragonFlightState.ROARING -> if (altitudeFrac > 0.08f) bobWave * 0.012f else 0f
            else -> 0f
        }

        val targetPitch = when (flightState) {
            DragonFlightState.DRAGGED -> (dragTiltDeg * 0.55f).coerceIn(-16f, 16f)
            DragonFlightState.DIVING -> movePitchDeg.coerceIn(-16f, 28f)
            DragonFlightState.FLYING, DragonFlightState.GLIDING,
            DragonFlightState.TAKING_OFF, DragonFlightState.SWOOP_LANDING -> movePitchDeg.coerceIn(-18f, 15f)
            DragonFlightState.ROARING -> if (altitudeFrac > 0.08f) -6f else -2f
            else -> 0f
        }

        val roarSwell = if (flightState == DragonFlightState.ROARING) {
            1f + 0.025f * sin((stateElapsedSec * 4.8f).coerceAtMost(PI.toFloat()))
        } else 1f

        val wingFold = when (flightState) {
            DragonFlightState.LANDED, DragonFlightState.WALKING, DragonFlightState.RESTING -> 1f
            DragonFlightState.SWOOP_LANDING -> (frameIndex / (count - 1f).coerceAtLeast(1f)).coerceIn(0f, 1f)
            else -> 0f
        }

        val k = (dt * 12f).coerceIn(0.12f, 1f)
        fun mix(a: Float, b: Float): Float = a + (b - a) * k

        val shadowAlpha = (0.30f - altitudeFrac * 0.16f).coerceIn(0.10f, 0.30f)
        val shadowScale = (1.02f - altitudeFrac * 0.42f).coerceIn(0.54f, 1.04f)
        val diveIntTarget = if (flightState == DragonFlightState.DIVING) {
            sin((stateElapsedSec / stateDurationSec.coerceAtLeast(0.5f)).coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0.25f, 1f)
        } else 0f

        currentPose = DragonSkeletalPose(
            bodyBobYFrac = mix(currentPose.bodyBobYFrac, bodyBobY),
            bodyPitchDeg = mix(currentPose.bodyPitchDeg, targetPitch),
            scaleX = mix(currentPose.scaleX, roarSwell),
            scaleY = mix(currentPose.scaleY, roarSwell),
            activeClip = activeClip,
            frameIndex = frameIndex,
            wingFoldFrac = mix(currentPose.wingFoldFrac, wingFold),
            altitudeFrac = mix(currentPose.altitudeFrac, altitudeFrac),
            shadowAlpha = shadowAlpha,
            shadowScale = shadowScale,
            breathIntensity = breathIntensity,
            diveIntensity = mix(currentPose.diveIntensity, diveIntTarget),
            speechBubbleText = speechBubbleText,
            speechBubbleAlpha = speechBubbleAlpha
        )
        return currentPose to didDownstroke
    }
}
