package com.petsonscreen.app.characters

import com.petsonscreen.app.model.CharacterActionStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class CharacterAnimationController(
    seed: Int
) {
    private val rng = Random(seed xor 0x6B2D)

    private var currentPose = CharacterSkeletalPose()
    private var blinkCooldownSec: Float = 1.4f + rng.nextFloat() * 2.4f
    private var blinkTimerSec: Float = -1f
    private var lookPhase: Float = rng.nextFloat() * 6.28f

    fun currentPose(): CharacterSkeletalPose = currentPose

    fun reset() {
        currentPose = CharacterSkeletalPose()
    }

    fun evaluatePose(
        dt: Float,
        elapsedSec: Float,
        stateElapsedSec: Float,
        stateDurationSec: Float,
        animState: CharacterAnimState,
        emotion: CharacterEmotion,
        style: CharacterActionStyle,
        variantIndex: Int,
        actionProgress: Float,
        walkCycleRad: Float,
        normalizedSpeedFrac: Float,
        isDragging: Boolean,
        dragTiltDeg: Float,
        propMode: CharacterPropMode,
        propAlpha: Float,
        propProgress: Float,
        speechBubbleText: String?,
        speechBubbleAlpha: Float
    ): CharacterSkeletalPose {
        lookPhase = (lookPhase + dt * 1.9f) % (200f * PI.toFloat())

        // Random natural eye blinking timer
        blinkCooldownSec -= dt
        var blinkFactor = 0f
        if (blinkTimerSec >= 0f) {
            blinkTimerSec += dt
            val totalBlinkSec = 0.16f
            if (blinkTimerSec >= totalBlinkSec) {
                blinkTimerSec = -1f
                blinkCooldownSec = 2.0f + rng.nextFloat() * 3.4f
            } else {
                blinkFactor = sin((blinkTimerSec / totalBlinkSec) * PI.toFloat()).coerceIn(0f, 1f)
            }
        } else if (blinkCooldownSec <= 0f && animState != CharacterAnimState.SLEEPING) {
            blinkTimerSec = 0f
        }

        val eyeClose = when {
            animState == CharacterAnimState.SLEEPING -> 1f
            emotion == CharacterEmotion.SLEEPY -> maxOf(0.55f, blinkFactor)
            else -> blinkFactor
        }

        val gazeX = when (animState) {
            CharacterAnimState.OBSERVING -> sin(lookPhase * 1.4f) * 0.65f
            CharacterAnimState.IDLE -> sin(lookPhase * 0.55f) * 0.25f
            else -> 0.12f
        }
        val gazeY = when (animState) {
            CharacterAnimState.SLEEPING -> 0.35f
            CharacterAnimState.OBSERVING -> cos(lookPhase * 0.9f) * 0.25f
            else -> 0f
        }

        // Compute target skeletal pose for the current state + character style
        var bodyBobY = 0f
        var hopY = 0f
        var bodyTilt = 0f
        var sx = 1f
        var sy = 1f
        var headAngle = 0f
        var headOffY = 0f
        var torsoAngle = 0f
        var armLAngle = 0f
        var armLOffX = 0f
        var armLOffY = 0f
        var armRAngle = 0f
        var armROffX = 0f
        var armROffY = 0f
        var legLAngle = 0f
        var legLOffY = 0f
        var legRAngle = 0f
        var legROffY = 0f
        var backAngle = 0f
        var compHop = 0f
        var compAngle = 0f
        var compScale = 1f
        var portalGlow = 0f
        var waterProgress = 0f

        val breath = sin(elapsedSec * 2.8f)

        when (animState) {
            CharacterAnimState.IDLE, CharacterAnimState.HELD -> {
                bodyBobY = breath * 0.008f
                headAngle = sin(elapsedSec * 1.4f) * 3.5f
                headOffY = breath * 0.004f
                armLAngle = breath * 3.5f
                armRAngle = -breath * 3.5f
                backAngle = sin(elapsedSec * 2.2f) * 2.5f
                compHop = -abs(sin(elapsedSec * 2.5f)) * 0.015f
                compAngle = sin(elapsedSec * 3.0f) * 4f
            }

            CharacterAnimState.WALKING, CharacterAnimState.RUNNING -> {
                val isRun = animState == CharacterAnimState.RUNNING
                val speedGate = normalizedSpeedFrac.coerceIn(0.25f, 1.15f)
                val strideAmp = (if (isRun) 31f else 22f) * speedGate
                val armAmp = (if (isRun) 26f else 18f) * speedGate
                val strideSin = sin(walkCycleRad)
                val stepLift = abs(sin(walkCycleRad))

                legLAngle = strideSin * strideAmp
                legRAngle = -strideSin * strideAmp
                legLOffY = (-strideSin.coerceAtLeast(0f)) * 0.022f
                legROffY = (-(-strideSin).coerceAtLeast(0f)) * 0.022f

                // Opposite arm swing synced naturally to legs
                armLAngle = -strideSin * armAmp
                armRAngle = strideSin * armAmp
                bodyBobY = -stepLift * (if (isRun) 0.032f else 0.020f)
                torsoAngle = if (isRun) -6.5f else -2.5f
                headAngle = sin(walkCycleRad * 0.5f) * 3.5f + (if (isRun) 4f else 1f)
                bodyTilt = sin(walkCycleRad) * (if (isRun) 3.5f else 1.8f)
                backAngle = sin(walkCycleRad + 0.6f) * (if (isRun) 11f else 6.5f)

                // Fox companion trots eagerly beside Explorer Girl
                compHop = -abs(sin(walkCycleRad * 1.15f)) * (if (isRun) 0.045f else 0.028f)
                compAngle = cos(walkCycleRad) * 6f
            }

            CharacterAnimState.OBSERVING -> {
                headAngle = sin(elapsedSec * 1.7f) * 11f
                torsoAngle = sin(elapsedSec * 1.2f) * 3.5f
                bodyBobY = breath * 0.007f
                if (variantIndex == 9) {
                    // Explorer lifts hands near eyes with binoculars
                    armLAngle = 42f
                    armLOffY = -0.04f
                    armRAngle = -36f
                    armROffY = -0.04f
                } else if (variantIndex == 4 || variantIndex == 7) {
                    // Hunter / Huntress scans horizon holding weapon steady
                    armLAngle = 16f
                    armRAngle = -14f
                } else {
                    armLAngle = 12f * sin(elapsedSec * 1.6f)
                }
                compAngle = sin(elapsedSec * 3.2f) * 7f
            }

            CharacterAnimState.INTERACTING -> {
                val wave = sin(elapsedSec * 4.5f)
                when (style) {
                    CharacterActionStyle.FORGE_SLAM -> {
                        armLAngle = 25f + wave * 18f
                        torsoAngle = wave * 5f
                    }
                    CharacterActionStyle.ALCHEMY_BREW -> {
                        armLAngle = -18f + wave * 14f
                        armRAngle = 22f - wave * 14f
                        headAngle = wave * 5f
                    }
                    CharacterActionStyle.ROYAL_DECREE -> {
                        armLAngle = -24f + wave * 10f
                        torsoAngle = -3f
                    }
                    CharacterActionStyle.TIDAL_SURF -> {
                        // Sipping coconut water chill pose
                        armLAngle = 36f + sin(elapsedSec * 3.0f) * 10f
                        headAngle = -8f + sin(elapsedSec * 2.5f) * 4f
                    }
                    CharacterActionStyle.RANGER_SHOT -> {
                        // Checking bow & quiver
                        armLAngle = 14f + wave * 8f
                        armRAngle = -22f + wave * 10f
                        headAngle = 8f
                    }
                    CharacterActionStyle.LANTERN_GLOW -> {
                        // Watering plants gently
                        armLAngle = 34f + sin(elapsedSec * 3.8f) * 12f
                        torsoAngle = -7f
                        waterProgress = (elapsedSec * 1.4f) % 1f
                    }
                    CharacterActionStyle.COSMIC_ORB -> {
                        // Opening swirling portal
                        portalGlow = 0.65f + 0.35f * sin(elapsedSec * 5f)
                        armRAngle = -32f + wave * 12f
                        armLAngle = 18f - wave * 8f
                    }
                    CharacterActionStyle.SPEAR_LEAP -> {
                        // Defensive spear stance drill
                        armLAngle = -28f + wave * 22f
                        legLAngle = 14f
                        legRAngle = -14f
                        torsoAngle = -8f
                    }
                    CharacterActionStyle.HARP_MELODY -> {
                        // Plucking harp strings gracefully
                        armLAngle = 18f + sin(elapsedSec * 8f) * 10f
                        armRAngle = -16f + cos(elapsedSec * 8f) * 10f
                        headAngle = sin(elapsedSec * 3f) * 7f
                    }
                    CharacterActionStyle.CAMERA_SNAP -> {
                        // Crouching affectionately toward Fox buddy
                        bodyBobY = 0.045f
                        torsoAngle = 10f
                        headAngle = 12f
                        armRAngle = -24f + wave * 12f
                        compHop = -abs(sin(elapsedSec * 6f)) * 0.045f
                        compAngle = sin(elapsedSec * 8f) * 10f
                    }
                }
            }

            CharacterAnimState.SITTING -> {
                bodyBobY = 0.095f + breath * 0.005f
                legLAngle = 52f
                legRAngle = -52f
                legLOffY = -0.025f
                legROffY = -0.025f
                torsoAngle = -3f + breath * 1.5f
                headAngle = sin(elapsedSec * 1.1f) * 4f
                armLAngle = 12f
                armRAngle = -12f
                compHop = 0.025f
                compScale = 0.96f
            }

            CharacterAnimState.SLEEPING -> {
                val snooze = sin(elapsedSec * 1.8f)
                bodyBobY = 0.115f + snooze * 0.010f
                legLAngle = 56f
                legRAngle = -56f
                torsoAngle = 4f + snooze * 1.5f
                headAngle = 12f + snooze * 2.5f
                headOffY = 0.018f
                armLAngle = 18f
                armRAngle = -18f
                compHop = 0.030f
                compAngle = snooze * 3f
            }

            CharacterAnimState.JUMPING, CharacterAnimState.CELEBRATING -> {
                val jumpCycle = if (animState == CharacterAnimState.CELEBRATING) {
                    abs(sin(elapsedSec * 5.2f))
                } else {
                    val t = (stateElapsedSec / stateDurationSec.coerceAtLeast(0.4f)).coerceIn(0f, 1f)
                    sin(t * PI.toFloat()).coerceIn(0f, 1f)
                }
                hopY = -jumpCycle * 0.15f
                sx = 1f - 0.06f * jumpCycle
                sy = 1f + 0.07f * jumpCycle
                armLAngle = -48f * jumpCycle
                armRAngle = 48f * jumpCycle
                legLAngle = 18f * jumpCycle
                legRAngle = -18f * jumpCycle
                headAngle = -6f * jumpCycle
                compHop = -jumpCycle * 0.08f
            }

            CharacterAnimState.WAVING -> {
                val wave = sin(elapsedSec * 11f)
                bodyBobY = -abs(sin(elapsedSec * 3.5f)) * 0.015f
                headAngle = -6f + sin(elapsedSec * 3.5f) * 5f
                armRAngle = 54f + wave * 24f
                armROffY = -0.055f
                armLAngle = 8f
                compHop = -abs(sin(elapsedSec * 5f)) * 0.03f
            }

            CharacterAnimState.RIDING_DRAGON -> {
                val rideBob = sin(elapsedSec * 4.4f)
                bodyBobY = rideBob * 0.012f
                bodyTilt = -6f + rideBob * 2.5f
                torsoAngle = -8f
                headAngle = -4f + sin(elapsedSec * 2.1f) * 4.5f
                // Front arm raised firmly holding dragon reins, rear arm balanced
                armRAngle = 36f + rideBob * 6f
                armROffY = -0.025f
                armROffX = 0.02f
                armLAngle = -22f - rideBob * 4f
                // Legs flexed astride the dragon's back
                legLAngle = 38f
                legRAngle = -36f
                legLOffY = -0.045f
                legROffY = -0.045f
                backAngle = 14f + sin(elapsedSec * 7.5f) * 7f
                compHop = -0.01f + rideBob * 0.015f
            }

            CharacterAnimState.DANCING -> {
                tickCharacterDance(
                    style = style,
                    elapsedSec = elapsedSec,
                    onResult = { bY, hY, tilt, sX, sY, hA, tA, aLA, aRA, lLA, lRA, bA, cH, cA ->
                        bodyBobY = bY
                        hopY = hY
                        bodyTilt = tilt
                        sx = sX
                        sy = sY
                        headAngle = hA
                        torsoAngle = tA
                        armLAngle = aLA
                        armRAngle = aRA
                        legLAngle = lLA
                        legRAngle = lRA
                        backAngle = bA
                        compHop = cH
                        compAngle = cA
                    }
                )
            }

            CharacterAnimState.DRAGGED -> {
                val swing = sin(elapsedSec * 7.5f)
                bodyTilt = dragTiltDeg.coerceIn(-22f, 22f)
                headAngle = -bodyTilt * 0.35f + swing * 4f
                armLAngle = -32f + swing * 12f
                armRAngle = 32f - swing * 12f
                legLAngle = 20f + swing * 16f
                legRAngle = -20f - swing * 16f
                backAngle = swing * 12f
                compHop = 0.02f
                compAngle = -bodyTilt * 0.4f
            }

            CharacterAnimState.SPECIAL_ACTION -> {
                val p = actionProgress.coerceIn(0f, 1f)
                evaluateSpecialActionPose(
                    style = style,
                    p = p,
                    onResult = { bY, hY, tilt, sX, sY, hA, tA, aLA, aRA, lLA, lRA, bA, cH, pGlow ->
                        bodyBobY = bY
                        hopY = hY
                        bodyTilt = tilt
                        sx = sX
                        sy = sY
                        headAngle = hA
                        torsoAngle = tA
                        armLAngle = aLA
                        armRAngle = aRA
                        legLAngle = lLA
                        legRAngle = lRA
                        backAngle = bA
                        compHop = cH
                        portalGlow = pGlow
                    }
                )
            }
        }

        // Smooth damped blend from previous pose so state transitions feel organic without popping
        val lerpRate = if (isDragging) 18f else 13f
        val k = (dt * lerpRate).coerceIn(0.08f, 1f)
        fun mix(a: Float, b: Float): Float = a + (b - a) * k

        currentPose = CharacterSkeletalPose(
            bodyBobYFrac = mix(currentPose.bodyBobYFrac, bodyBobY),
            hopYFrac = mix(currentPose.hopYFrac, hopY),
            bodyTiltDeg = mix(currentPose.bodyTiltDeg, bodyTilt),
            scaleX = mix(currentPose.scaleX, sx),
            scaleY = mix(currentPose.scaleY, sy),
            headAngleDeg = mix(currentPose.headAngleDeg, headAngle),
            headOffsetYFrac = mix(currentPose.headOffsetYFrac, headOffY),
            torsoAngleDeg = mix(currentPose.torsoAngleDeg, torsoAngle),
            armLAngleDeg = mix(currentPose.armLAngleDeg, armLAngle),
            armLOffsetXFrac = mix(currentPose.armLOffsetXFrac, armLOffX),
            armLOffsetYFrac = mix(currentPose.armLOffsetYFrac, armLOffY),
            armRAngleDeg = mix(currentPose.armRAngleDeg, armRAngle),
            armROffsetXFrac = mix(currentPose.armROffsetXFrac, armROffX),
            armROffsetYFrac = mix(currentPose.armROffsetYFrac, armROffY),
            legLAngleDeg = mix(currentPose.legLAngleDeg, legLAngle),
            legLOffsetYFrac = mix(currentPose.legLOffsetYFrac, legLOffY),
            legRAngleDeg = mix(currentPose.legRAngleDeg, legRAngle),
            legROffsetYFrac = mix(currentPose.legROffsetYFrac, legROffY),
            backAngleDeg = mix(currentPose.backAngleDeg, backAngle),
            companionHopFrac = mix(currentPose.companionHopFrac, compHop),
            companionAngleDeg = mix(currentPose.companionAngleDeg, compAngle),
            companionScale = mix(currentPose.companionScale, compScale),
            eyeCloseFrac = eyeClose,
            eyeGazeXFrac = mix(currentPose.eyeGazeXFrac, gazeX),
            eyeGazeYFrac = mix(currentPose.eyeGazeYFrac, gazeY),
            emotion = emotion,
            propMode = propMode,
            propAlpha = propAlpha,
            propProgress = propProgress,
            speechBubbleText = speechBubbleText,
            speechBubbleAlpha = speechBubbleAlpha,
            portalGlowFrac = mix(currentPose.portalGlowFrac, portalGlow),
            waterDropProgress = waterProgress
        )
        return currentPose
    }

    private inline fun tickCharacterDance(
        style: CharacterActionStyle,
        elapsedSec: Float,
        onResult: (
            bodyBobY: Float, hopY: Float, tilt: Float, sx: Float, sy: Float,
            headAngle: Float, torsoAngle: Float, armLA: Float, armRA: Float,
            legLA: Float, legRA: Float, backA: Float, compHop: Float, compAngle: Float
        ) -> Unit
    ) {
        val beat = sin(elapsedSec * 7.2f)
        val bounce = abs(sin(elapsedSec * 7.2f))
        when (style) {
            CharacterActionStyle.TIDAL_SURF -> {
                // Cool hip sway & surfboard arm balance
                onResult(
                    -bounce * 0.024f, 0f, beat * 8f, 1.02f, 0.98f,
                    beat * 7f, beat * 6f, -24f + beat * 16f, 24f + beat * 16f,
                    beat * 12f, -beat * 12f, 0f, 0f, 0f
                )
            }
            CharacterActionStyle.HARP_MELODY -> {
                // Graceful princess waltz sway
                onResult(
                    -bounce * 0.020f, -bounce * 0.025f, sin(elapsedSec * 4.5f) * 6.5f, 1.0f, 1.02f,
                    sin(elapsedSec * 4.5f) * 9f, sin(elapsedSec * 4.5f) * 5f,
                    16f + beat * 10f, -16f - beat * 10f,
                    beat * 14f, -beat * 14f, sin(elapsedSec * 4.5f) * 8f, 0f, 0f
                )
            }
            CharacterActionStyle.SPEAR_LEAP, CharacterActionStyle.FORGE_SLAM -> {
                // Energetic warrior victory step
                onResult(
                    -bounce * 0.028f, -bounce * 0.045f, beat * 5f, 1f - bounce * 0.04f, 1f + bounce * 0.04f,
                    beat * 5f, -3f, -36f + beat * 20f, 28f - beat * 16f,
                    beat * 24f, -beat * 24f, beat * 8f, 0f, 0f
                )
            }
            CharacterActionStyle.COSMIC_ORB -> {
                // Levitating witch twirl
                onResult(
                    0f, -0.045f - bounce * 0.03f, beat * 7f, 0.98f, 1.03f,
                    beat * 6f, -beat * 4f, 22f + beat * 18f, -32f + beat * 18f,
                    10f * beat, -10f * beat, beat * 10f, 0f, 0f
                )
            }
            CharacterActionStyle.CAMERA_SNAP -> {
                // Happy explorer & dancing fox buddy
                onResult(
                    -bounce * 0.025f, -bounce * 0.03f, beat * 5f, 1f, 1f,
                    beat * 8f, beat * 4f, -20f + beat * 14f, 26f - beat * 14f,
                    beat * 18f, -beat * 18f, 0f, -bounce * 0.055f, -beat * 12f
                )
            }
            else -> {
                onResult(
                    -bounce * 0.024f, -bounce * 0.025f, beat * 6f, 1f, 1f,
                    beat * 6f, beat * 4f, -22f + beat * 18f, 22f - beat * 18f,
                    beat * 18f, -beat * 18f, beat * 6f, -bounce * 0.03f, beat * 6f
                )
            }
        }
    }

    private inline fun evaluateSpecialActionPose(
        style: CharacterActionStyle,
        p: Float,
        onResult: (
            bodyBobY: Float, hopY: Float, tilt: Float, sx: Float, sy: Float,
            headAngle: Float, torsoAngle: Float, armLA: Float, armRA: Float,
            legLA: Float, legRA: Float, backA: Float, compHop: Float, portalGlow: Float
        ) -> Unit
    ) {
        when (style) {
            CharacterActionStyle.FORGE_SLAM -> {
                if (p < 0.36f) {
                    val t = p / 0.36f
                    onResult(0f, -sin(t * PI.toFloat() * 0.5f) * 0.11f, -8f * t, 0.96f, 1.06f,
                        -10f * t, -8f * t, -58f * t, 22f * t, 14f * t, -14f * t, 8f * t, 0f, 0f)
                } else if (p < 0.54f) {
                    val t = (p - 0.36f) / 0.18f
                    onResult(0f, -0.11f * (1f - t), -8f + 18f * t, 1f + 0.10f * t, 1f - 0.11f * t,
                        -10f + 18f * t, 12f * t, -58f + 98f * t, 22f - 30f * t, 14f, -14f, -10f * t, 0f, 0f)
                } else {
                    val settle = (p - 0.54f) / 0.46f
                    onResult(0f, 0f, 10f * (1f - settle), 1.10f - 0.10f * settle, 0.89f + 0.11f * settle,
                        8f * (1f - settle), 12f * (1f - settle), 40f * (1f - settle), 0f, 14f * (1f - settle), -14f * (1f - settle), 0f, 0f, 0f)
                }
            }
            CharacterActionStyle.ALCHEMY_BREW -> {
                val s = sin(p * 3f * PI.toFloat())
                onResult(0f, -sin(p * PI.toFloat()) * 0.05f, s * 4.5f, 1f + 0.03f * s, 1f - 0.03f * s,
                    s * 6f, s * 4f, -32f + s * 16f, 28f - s * 14f, 6f, -6f, s * 5f, 0f, 0f)
            }
            CharacterActionStyle.ROYAL_DECREE -> {
                val swell = sin(p * PI.toFloat())
                onResult(0f, -swell * 0.04f, -swell * 5f, 1f + swell * 0.05f, 1f + swell * 0.05f,
                    -6f * swell, -4f * swell, -48f * swell, 18f * swell, 8f * swell, -8f * swell, -8f * swell, 0f, 0f)
            }
            CharacterActionStyle.TIDAL_SURF -> {
                val w = sin(p * 2f * PI.toFloat())
                onResult(0f, -sin(p * PI.toFloat()) * 0.05f, w * 11f, 1.03f, 0.97f,
                    -w * 6f, w * 7f, -26f + w * 18f, 26f + w * 18f, 18f, -18f, 0f, 0f, 0f)
            }
            CharacterActionStyle.RANGER_SHOT -> {
                val pull = if (p < 0.35f) p / 0.35f else (1f - (p - 0.35f) / 0.65f)
                onResult(0f, -0.02f * sin(p * PI.toFloat()), -7f * pull, 1f + 0.04f * pull, 1f - 0.04f * pull,
                    4f * pull, -6f * pull, 34f * pull, -42f * pull, 12f * pull, -12f * pull, 6f * pull, 0f, 0f)
            }
            CharacterActionStyle.LANTERN_GLOW -> {
                val lift = sin(p * PI.toFloat())
                onResult(0f, -lift * 0.045f, sin(p * 2f * PI.toFloat()) * 4f, 1f, 1f + 0.03f * lift,
                    -7f * lift, -3f * lift, -42f * lift, 22f * lift, 6f * lift, -6f * lift, 6f * lift, 0f, 0f)
            }
            CharacterActionStyle.COSMIC_ORB -> {
                // Brief magical portal flight!
                val flight = sin(p * PI.toFloat())
                onResult(0f, -flight * 0.14f, sin(p * 2f * PI.toFloat()) * 6f, 1f - 0.03f * flight, 1f + 0.04f * flight,
                    -6f * flight, -4f * flight, 22f * flight, -44f * flight, 16f * flight, -16f * flight, 12f * flight, 0f, flight)
            }
            CharacterActionStyle.SPEAR_LEAP -> {
                val leap = sin(p * PI.toFloat())
                onResult(0f, -leap * 0.17f, if (p < 0.5f) -10f * sin(p * 2f * PI.toFloat()) else 9f * sin((p - 0.5f) * 2f * PI.toFloat()),
                    1f - 0.05f * leap, 1f + 0.07f * leap, -6f * leap, -10f * leap,
                    -52f * leap, 34f * leap, 24f * leap, -24f * leap, 14f * leap, 0f, 0f)
            }
            CharacterActionStyle.HARP_MELODY -> {
                val strum = sin(p * 6f * PI.toFloat())
                onResult(0f, -sin(p * 2f * PI.toFloat()) * 0.035f, sin(p * 3f * PI.toFloat()) * 6.5f,
                    1f + 0.02f * strum, 1f - 0.02f * strum, sin(p * 3f * PI.toFloat()) * 8f, sin(p * 3f * PI.toFloat()) * 4f,
                    18f + strum * 14f, -18f - strum * 14f, 6f, -6f, 5f * strum, 0f, 0f)
            }
            CharacterActionStyle.CAMERA_SNAP -> {
                val crouch = sin(p * PI.toFloat())
                onResult(0.02f * crouch, if (p in 0.25f..0.45f) -0.035f else 0f, -4f * crouch,
                    1f + 0.035f * crouch, 1f - 0.035f * crouch, 5f * crouch, 6f * crouch,
                    44f * crouch, -38f * crouch, 8f * crouch, -8f * crouch, 0f, -sin(p * 2f * PI.toFloat()).let { abs(it) } * 0.06f, 0f)
            }
        }
    }
}
