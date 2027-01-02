package com.petsonscreen.app.dragons

import com.petsonscreen.app.characters.CharacterAudioEvent
import com.petsonscreen.app.characters.CharacterSfxKind
import com.petsonscreen.app.characters.SiblingSpatialInfo
import com.petsonscreen.app.model.WorldRegistry
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class DragonActionState(
    seed: Int,
    initialVariant: Int,
    val instanceId: String = "dragon_${seed.toString(16)}"
) {
    private val rng = Random(seed xor 0x62D1)
    var variantIndex: Int = WorldRegistry.normalizeVariant(WorldRegistry.ID_DRAGONS, initialVariant)
        private set
    var spec: DragonThemeSpec = DragonRegistry.forVariant(variantIndex)
        private set

    private val movementController = DragonMovementController(seed, variantIndex)
    private val animationController = DragonAnimationController(seed)

    var flightState: DragonFlightState = DragonFlightState.FLYING
        private set
    var stateElapsedSec: Float = 0f
        private set
    var stateDurationSec: Float = 6.5f
        private set
    var elapsedSec: Float = 0f
        private set

    var riderInstanceId: String? = null
    var riderLabel: String? = null

    var skeletalPose: DragonSkeletalPose = DragonSkeletalPose()
        private set
    val facingRight: Boolean
        get() = movementController.facingRight

    val breathParticles = mutableListOf<DragonBreathParticle>()

    private var speechText: String? = null
    private var speechTimerSec: Float = 0f
    private var speechDurationSec: Float = 2.2f
    private var breathSpawnCooldown: Float = 0f
    private var breathIntensity: Float = 0f
    private var pendingTakeOffForRiderSec: Float = -1f
    private var walkAfterLanding: Boolean = false
    private var roarFollowupFlight: Boolean = true
    private var wingSoundCooldown: Float = 0f

    private val audioOutbox = mutableListOf<CharacterAudioEvent>()

    fun drainAudioEvents(): List<CharacterAudioEvent> {
        if (audioOutbox.isEmpty()) return emptyList()
        val copy = audioOutbox.toList()
        audioOutbox.clear()
        return copy
    }

    private fun enqueueAudio(sfx: CharacterSfxKind, speech: String? = null, priority: Int = 1) {
        if (audioOutbox.size >= 4) return
        audioOutbox.add(
            CharacterAudioEvent(
                instanceId = instanceId,
                variantIndex = variantIndex,
                sfxKind = sfx,
                speechText = speech,
                pitch = spec.voicePitch,
                rate = 0.96f,
                priority = priority
            )
        )
    }

    fun showSpeech(text: String, durationSec: Float = 2.2f) {
        speechText = text
        speechTimerSec = 0f
        speechDurationSec = durationSec.coerceAtLeast(0.8f)
    }

    fun syncVariant(newVariantIndex: Int) {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_DRAGONS, newVariantIndex)
        if (safe == variantIndex) return
        variantIndex = safe
        spec = DragonRegistry.forVariant(safe)
        movementController.syncVariant(safe)
        animationController.reset()
        breathParticles.clear()
    }

    fun onSingleTap(tapOffsetXFrac: Float? = null) {
        if (tapOffsetXFrac != null) {
            movementController.setFacing(tapOffsetXFrac >= 0.5f)
        }
        when (flightState) {
            DragonFlightState.RESTING -> {
                flightState = DragonFlightState.LANDED
                stateElapsedSec = 0f
                stateDurationSec = 4.5f
                showSpeech(spec.landPhrases.randomOrNull(rng) ?: "Awake!", 1.8f)
            }
            DragonFlightState.LANDED -> {
                flightState = DragonFlightState.WALKING
                stateElapsedSec = 0f
                stateDurationSec = 3.8f
                showSpeech("Strolling!", 1.5f)
            }
            DragonFlightState.WALKING -> {
                triggerRoar(shortBurst = true)
            }
            DragonFlightState.FLYING, DragonFlightState.GLIDING -> {
                triggerRoar(shortBurst = true)
            }
            else -> {
                showSpeech(spec.roarPhrases.randomOrNull(rng) ?: "Roar!", 1.6f)
            }
        }
    }

    fun onDoubleTap() {
        triggerRoar(shortBurst = false)
    }

    fun triggerRoar(shortBurst: Boolean = false) {
        walkAfterLanding = false
        roarFollowupFlight = (
            flightState != DragonFlightState.LANDED &&
                flightState != DragonFlightState.WALKING &&
                flightState != DragonFlightState.RESTING
            )
        flightState = DragonFlightState.ROARING
        stateElapsedSec = 0f
        stateDurationSec = if (shortBurst) 1.35f else 2.05f
        breathIntensity = 0.25f
        val phrase = spec.roarPhrases.randomOrNull(rng) ?: "Roar!"
        showSpeech(phrase, 1.9f)
        enqueueAudio(CharacterSfxKind.DRAGON_ROAR, phrase, priority = 3)
        enqueueAudio(CharacterSfxKind.DRAGON_BREATH, priority = 2)
    }

    fun triggerDive(curX: Float, curY: Float, maxX: Float, maxY: Float) {
        walkAfterLanding = false
        pendingTakeOffForRiderSec = -1f
        movementController.prepareDive(curX, curY, maxX, maxY)
        flightState = DragonFlightState.DIVING
        stateElapsedSec = 0f
        stateDurationSec = 2.15f
        val phrase = spec.divePhrases.randomOrNull(rng) ?: "Swoop dive!"
        showSpeech(phrase, 1.6f)
        enqueueAudio(CharacterSfxKind.DRAGON_WING, priority = 2)
    }

    fun triggerWalk(
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        siblings: List<SiblingSpatialInfo>
    ) {
        pendingTakeOffForRiderSec = -1f
        if (flightState == DragonFlightState.LANDED ||
            flightState == DragonFlightState.RESTING ||
            flightState == DragonFlightState.WALKING
        ) {
            flightState = DragonFlightState.WALKING
            stateElapsedSec = 0f
            stateDurationSec = 4.6f
            showSpeech("Patrolling!", 1.5f)
            return
        }
        walkAfterLanding = true
        movementController.prepareLandingSpot(curX, curY, maxX, maxY, itemSizePx, siblings)
        flightState = DragonFlightState.SWOOP_LANDING
        stateElapsedSec = 0f
        stateDurationSec = 5.5f
    }

    fun triggerTakeOff(curX: Float, maxX: Float) {
        if (flightState == DragonFlightState.FLYING || flightState == DragonFlightState.TAKING_OFF) return
        walkAfterLanding = false
        pendingTakeOffForRiderSec = -1f
        movementController.prepareTakeOff(curX, maxX)
        flightState = DragonFlightState.TAKING_OFF
        stateElapsedSec = 0f
        stateDurationSec = 1.25f
        enqueueAudio(CharacterSfxKind.DRAGON_WING, priority = 2)
    }

    fun triggerLanding(
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        siblings: List<SiblingSpatialInfo>
    ) {
        if (flightState == DragonFlightState.LANDED ||
            flightState == DragonFlightState.WALKING ||
            flightState == DragonFlightState.RESTING ||
            flightState == DragonFlightState.SWOOP_LANDING
        ) return
        walkAfterLanding = false
        pendingTakeOffForRiderSec = -1f
        movementController.prepareLandingSpot(curX, curY, maxX, maxY, itemSizePx, siblings)
        flightState = DragonFlightState.SWOOP_LANDING
        stateElapsedSec = 0f
        stateDurationSec = 5.5f
    }

    fun toggleLandOrTakeOff(
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        siblings: List<SiblingSpatialInfo>
    ) {
        if (flightState == DragonFlightState.LANDED ||
            flightState == DragonFlightState.WALKING ||
            flightState == DragonFlightState.RESTING ||
            flightState == DragonFlightState.SWOOP_LANDING
        ) {
            triggerTakeOff(curX, maxX)
        } else {
            triggerLanding(curX, curY, maxX, maxY, itemSizePx, siblings)
        }
    }

    fun onRiderMounted(heroId: String, heroName: String) {
        riderInstanceId = heroId
        riderLabel = heroName
        walkAfterLanding = false
        val phrase = spec.mountPhrases.randomOrNull(rng) ?: "Hold tight!"
        showSpeech(phrase, 2.2f)
        enqueueAudio(CharacterSfxKind.DRAGON_ROAR, phrase, priority = 2)
        if (flightState == DragonFlightState.LANDED ||
            flightState == DragonFlightState.WALKING ||
            flightState == DragonFlightState.RESTING
        ) {
            pendingTakeOffForRiderSec = 0.85f
        } else if (flightState == DragonFlightState.SWOOP_LANDING) {
            flightState = DragonFlightState.FLYING
            stateElapsedSec = 0f
            stateDurationSec = 10.5f
        }
    }

    fun onRiderDismounted(): String? {
        val old = riderInstanceId
        riderInstanceId = null
        riderLabel = null
        pendingTakeOffForRiderSec = -1f
        if (old != null) {
            showSpeech("Safe landing!", 1.8f)
        }
        return old
    }

    fun onHoldChanged(isHeld: Boolean) {
        if (isHeld) {
            flightState = DragonFlightState.HELD
            stateElapsedSec = 0f
            stateDurationSec = 8f
        } else if (flightState == DragonFlightState.HELD) {
            flightState = DragonFlightState.FLYING
            stateElapsedSec = 0f
            stateDurationSec = 5.5f
        }
    }

    fun onDragStart() {
        flightState = DragonFlightState.DRAGGED
        stateElapsedSec = 0f
        stateDurationSec = 10f
    }

    fun onDragEnd(isHeld: Boolean, curY: Float, maxY: Float) {
        if (isHeld) {
            flightState = DragonFlightState.HELD
            stateElapsedSec = 0f
            stateDurationSec = 6f
        } else if (maxY > 20f && curY >= maxY * 0.72f) {
            flightState = DragonFlightState.LANDED
            stateElapsedSec = 0f
            stateDurationSec = 5.5f + rng.nextFloat() * 3f
            enqueueAudio(CharacterSfxKind.DRAGON_LAND, priority = 1)
        } else {
            flightState = DragonFlightState.FLYING
            stateElapsedSec = 0f
            stateDurationSec = 6.5f + rng.nextFloat() * 3f
        }
    }

    fun tickDragon(
        dt: Float,
        speedMul: Float,
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        isHeld: Boolean,
        isDragging: Boolean,
        dragTiltDeg: Float,
        isStopped: Boolean,
        siblings: List<SiblingSpatialInfo>
    ): Pair<Float, Float> {
        if (isStopped) return curX to curY
        val effDt = (dt * speedMul).coerceIn(0.001f, 0.12f)
        elapsedSec += effDt
        stateElapsedSec += effDt
        wingSoundCooldown = (wingSoundCooldown - effDt).coerceAtLeast(0f)

        if (speechText != null) {
            speechTimerSec += effDt
            if (speechTimerSec >= speechDurationSec) {
                speechText = null
                speechTimerSec = 0f
            }
        }

        if (pendingTakeOffForRiderSec >= 0f) {
            pendingTakeOffForRiderSec -= effDt
            if (pendingTakeOffForRiderSec <= 0f) {
                pendingTakeOffForRiderSec = -1f
                triggerTakeOff(curX, maxX)
            }
        }

        if (isDragging) {
            flightState = DragonFlightState.DRAGGED
        } else if (isHeld && flightState != DragonFlightState.ROARING) {
            flightState = DragonFlightState.HELD
        }

        val moveOut = movementController.tick(
            dt = dt,
            speedMul = speedMul,
            flightState = flightState,
            stateElapsedSec = stateElapsedSec,
            stateDurationSec = stateDurationSec,
            curX = curX,
            curY = curY,
            maxX = maxX,
            maxY = maxY,
            itemSizePx = itemSizePx
        )

        if (moveOut.landedJustNow) {
            if (walkAfterLanding) {
                walkAfterLanding = false
                flightState = DragonFlightState.WALKING
                stateElapsedSec = 0f
                stateDurationSec = 4.2f + rng.nextFloat() * 2.0f
                enqueueAudio(CharacterSfxKind.DRAGON_LAND, priority = 2)
                showSpeech("Strolling!", 1.6f)
            } else {
                flightState = DragonFlightState.LANDED
                stateElapsedSec = 0f
                stateDurationSec = if (riderInstanceId != null) 4.2f else (5.0f + rng.nextFloat() * 3.0f)
                enqueueAudio(CharacterSfxKind.DRAGON_LAND, priority = 2)
                showSpeech(spec.landPhrases.randomOrNull(rng) ?: "Landed!", 1.8f)
            }
        } else if (!isHeld && !isDragging) {
            advanceAutonomousStateMachine(curX, curY, maxX, maxY, itemSizePx, siblings, moveOut.altitudeFrac)
        }

        val (pose, didDownstroke) = animationController.evaluatePose(
            dt = effDt,
            elapsedSec = elapsedSec,
            stateElapsedSec = stateElapsedSec,
            stateDurationSec = stateDurationSec,
            flightState = flightState,
            spec = spec,
            movePitchDeg = moveOut.pitchDeg,
            altitudeFrac = moveOut.altitudeFrac,
            dragTiltDeg = dragTiltDeg,
            breathIntensity = breathIntensity,
            speechBubbleText = speechText,
            speechBubbleAlpha = computeSpeechAlpha()
        )

        if (flightState == DragonFlightState.ROARING) {
            val targetBreath = if (pose.frameIndex >= 2) 1f else 0.35f
            breathIntensity += (targetBreath - breathIntensity) * (effDt * 8f).coerceAtMost(1f)
            breathSpawnCooldown -= effDt
            if (breathSpawnCooldown <= 0f && pose.frameIndex >= 2 && breathParticles.size < 24) {
                spawnBreathParticle()
                breathSpawnCooldown = 0.055f
            }
        } else {
            breathIntensity = (breathIntensity - effDt * 4.2f).coerceAtLeast(0f)
        }
        updateBreathParticles(effDt)

        skeletalPose = pose.copy(breathIntensity = breathIntensity)

        if (didDownstroke && wingSoundCooldown <= 0f) {
            wingSoundCooldown = 0.65f
            if (flightState == DragonFlightState.TAKING_OFF || rng.nextFloat() < 0.35f) {
                enqueueAudio(CharacterSfxKind.DRAGON_WING, priority = 1)
            }
        }

        return moveOut.nextX to moveOut.nextY
    }

    private fun computeSpeechAlpha(): Float = if (speechText == null) {
        0f
    } else when {
        speechTimerSec < 0.15f -> (speechTimerSec / 0.15f).coerceIn(0f, 1f)
        speechTimerSec > speechDurationSec - 0.32f -> ((speechDurationSec - speechTimerSec) / 0.32f).coerceIn(0f, 1f)
        else -> 1f
    }

    private fun advanceAutonomousStateMachine(
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        siblings: List<SiblingSpatialInfo>,
        altitudeFrac: Float
    ) {
        when (flightState) {
            DragonFlightState.TAKING_OFF -> {
                if (stateElapsedSec >= stateDurationSec || altitudeFrac > 0.45f) {
                    flightState = DragonFlightState.FLYING
                    stateElapsedSec = 0f
                    stateDurationSec = if (riderInstanceId != null) 8.5f + rng.nextFloat() * 3.5f else 5.0f + rng.nextFloat() * 3.0f
                }
            }
            DragonFlightState.FLYING -> {
                if (stateElapsedSec >= stateDurationSec) {
                    val roll = rng.nextFloat()
                    when {
                        roll < 0.32f -> {
                            flightState = DragonFlightState.GLIDING
                            stateElapsedSec = 0f
                            stateDurationSec = 2.6f + rng.nextFloat() * 1.8f
                        }
                        roll < 0.56f -> {
                            triggerDive(curX, curY, maxX, maxY)
                        }
                        roll < 0.78f -> {
                            triggerRoar(shortBurst = true)
                        }
                        else -> {
                            triggerLanding(curX, curY, maxX, maxY, itemSizePx, siblings)
                        }
                    }
                }
            }
            DragonFlightState.GLIDING -> {
                if (stateElapsedSec >= stateDurationSec) {
                    val roll = rng.nextFloat()
                    when {
                        roll < 0.36f -> triggerDive(curX, curY, maxX, maxY)
                        roll < 0.72f -> triggerLanding(curX, curY, maxX, maxY, itemSizePx, siblings)
                        else -> {
                            flightState = DragonFlightState.FLYING
                            stateElapsedSec = 0f
                            stateDurationSec = 4.2f + rng.nextFloat() * 2.4f
                        }
                    }
                }
            }
            DragonFlightState.DIVING -> {
                if (stateElapsedSec >= stateDurationSec) {
                    if (rng.nextFloat() < 0.40f) {
                        triggerRoar(shortBurst = true)
                    } else {
                        flightState = DragonFlightState.FLYING
                        stateElapsedSec = 0f
                        stateDurationSec = 4.5f + rng.nextFloat() * 2.0f
                    }
                }
            }
            DragonFlightState.SWOOP_LANDING -> {
                if (stateElapsedSec >= stateDurationSec) {
                    flightState = DragonFlightState.LANDED
                    stateElapsedSec = 0f
                    stateDurationSec = 5.0f + rng.nextFloat() * 2.5f
                }
            }
            DragonFlightState.LANDED -> {
                if (stateElapsedSec >= stateDurationSec && pendingTakeOffForRiderSec < 0f) {
                    val roll = rng.nextFloat()
                    when {
                        roll < 0.48f -> {
                            flightState = DragonFlightState.WALKING
                            stateElapsedSec = 0f
                            stateDurationSec = 3.2f + rng.nextFloat() * 2.2f
                        }
                        roll < 0.72f -> {
                            flightState = DragonFlightState.RESTING
                            stateElapsedSec = 0f
                            stateDurationSec = 3.4f + rng.nextFloat() * 2.2f
                            showSpeech("Resting...", 1.6f)
                        }
                        roll < 0.85f -> {
                            triggerRoar(shortBurst = true)
                        }
                        else -> {
                            triggerTakeOff(curX, maxX)
                        }
                    }
                }
            }
            DragonFlightState.WALKING -> {
                if (stateElapsedSec >= stateDurationSec && pendingTakeOffForRiderSec < 0f) {
                    val roll = rng.nextFloat()
                    when {
                        roll < 0.55f -> triggerTakeOff(curX, maxX)
                        roll < 0.80f -> {
                            flightState = DragonFlightState.LANDED
                            stateElapsedSec = 0f
                            stateDurationSec = 3.2f + rng.nextFloat() * 2.0f
                        }
                        else -> triggerRoar(shortBurst = true)
                    }
                }
            }
            DragonFlightState.RESTING -> {
                if (stateElapsedSec >= stateDurationSec && pendingTakeOffForRiderSec < 0f) {
                    if (rng.nextFloat() < 0.48f) {
                        triggerTakeOff(curX, maxX)
                    } else {
                        flightState = DragonFlightState.LANDED
                        stateElapsedSec = 0f
                        stateDurationSec = 3.0f + rng.nextFloat() * 2.0f
                    }
                }
            }
            DragonFlightState.ROARING -> {
                if (stateElapsedSec >= stateDurationSec) {
                    flightState = if (roarFollowupFlight) DragonFlightState.FLYING else DragonFlightState.LANDED
                    stateElapsedSec = 0f
                    stateDurationSec = if (flightState == DragonFlightState.FLYING) 5.0f else 4.5f
                }
            }
            DragonFlightState.HELD, DragonFlightState.DRAGGED -> Unit
        }
    }

    private fun spawnBreathParticle() {
        val spread = (rng.nextFloat() - 0.5f) * 0.22f
        val speed = 0.42f + rng.nextFloat() * 0.30f
        breathParticles.add(
            DragonBreathParticle(
                xFrac = 0.68f + rng.nextFloat() * 0.24f,
                yFrac = 0.36f + (rng.nextFloat() - 0.5f) * 0.14f,
                vx = cos(spread) * speed,
                vy = sin(spread) * speed * 0.55f,
                sizeFrac = 0.018f + rng.nextFloat() * 0.016f,
                color = if (rng.nextBoolean()) spec.primaryColor else spec.glowColor,
                isRingOrStar = (spec.element == DragonElementKind.COSMIC ||
                    spec.element == DragonElementKind.ARCANE ||
                    spec.element == DragonElementKind.NATURE ||
                    spec.element == DragonElementKind.ICE ||
                    spec.element == DragonElementKind.ROSE),
                lifeSec = 0.48f + rng.nextFloat() * 0.24f,
                rotDeg = rng.nextFloat() * 360f
            )
        )
    }

    private fun updateBreathParticles(dt: Float) {
        val it = breathParticles.iterator()
        while (it.hasNext()) {
            val pt = it.next()
            pt.ageSec += dt
            if (pt.ageSec >= pt.lifeSec) {
                it.remove()
                continue
            }
            pt.xFrac += pt.vx * dt
            pt.yFrac += pt.vy * dt
            pt.rotDeg = (pt.rotDeg + 140f * dt) % 360f
        }
    }
}
