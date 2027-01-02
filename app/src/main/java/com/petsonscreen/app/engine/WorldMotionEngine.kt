package com.petsonscreen.app.engine

import com.petsonscreen.app.characters.CharacterAnimState
import com.petsonscreen.app.characters.CharacterAnimationController
import com.petsonscreen.app.characters.CharacterAudioEvent
import com.petsonscreen.app.characters.CharacterBehaviorController
import com.petsonscreen.app.characters.CharacterEmotion
import com.petsonscreen.app.characters.CharacterInteractionHandler
import com.petsonscreen.app.characters.CharacterMovementController
import com.petsonscreen.app.characters.CharacterSkeletalPose
import com.petsonscreen.app.characters.SiblingSpatialInfo
import com.petsonscreen.app.dragons.DragonActionState
import com.petsonscreen.app.dragons.DragonFlightState
import com.petsonscreen.app.model.CharacterActionStyle
import com.petsonscreen.app.model.CharacterThemeSpec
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

enum class CharacterParticleKind {
    SPARK_DIAMOND,
    BUBBLE_ORB,
    RUNE_GLYPH,
    RAY_STREAK,
    WATER_DROP,
    ARROW_BOLT,
    LEAF_PETAL,
    FIREFLY,
    STAR_GLINT,
    DUST_PUFF,
    MUSIC_NOTE,
    MINI_BUTTERFLY,
    HEART_POP
}

data class CharacterParticle(
    val kind: CharacterParticleKind,
    var xFrac: Float,
    var yFrac: Float,
    var vx: Float,
    var vy: Float,
    val gravity: Float = 0f,
    val sizeFrac: Float,
    val color: Int,
    var rotationDeg: Float = 0f,
    var rotationSpeed: Float = 0f,
    var ageSec: Float = 0f,
    val lifeSec: Float = 1.1f,
    val phase: Float = 0f,
    val alphaPeak: Float = 0.95f
)

data class CharacterRingEffect(
    val xFrac: Float,
    val yFrac: Float,
    var progress: Float = 0f,
    val speed: Float = 1.35f,
    val maxRadiusFrac: Float = 0.24f,
    val yFlatten: Float = 0.38f,
    val color: Int,
    val isSlashArc: Boolean = false
)

class CharacterActionState(
    seed: Int,
    initialVariant: Int,
    val instanceId: String = "char_${seed.toString(16)}"
) {
    private val rng = Random(seed)
    var variantIndex: Int = WorldRegistry.normalizeVariant(WorldRegistry.ID_CHARACTERS, initialVariant)
        private set
    var spec: CharacterThemeSpec = WorldRegistry.characterSpec(variantIndex)
        private set

    private val movementController = CharacterMovementController(seed, variantIndex)
    private val behaviorController = CharacterBehaviorController(instanceId, seed, variantIndex)
    private val animationController = CharacterAnimationController(seed)
    private val interactionHandler = CharacterInteractionHandler(seed, behaviorController, movementController)

    val particles = mutableListOf<CharacterParticle>()
    val rings = mutableListOf<CharacterRingEffect>()

    var elapsedSec: Float = 0f
        private set
    var actionActive: Boolean = false
        private set
    var actionProgress: Float = 0f
        private set
    var totalActionsPerformed: Int = 0
        private set

    var walkCycleRad: Float = 0f
        private set
    var actionHopFrac: Float = 0f
        private set
    var poseTiltDeg: Float = 0f
        private set
    var poseScaleX: Float = 1f
        private set
    var poseScaleY: Float = 1f
        private set
    var flashIntensity: Float = 0f
        private set
    var auraPulse: Float = 0f
        private set

    var skeletalPose: CharacterSkeletalPose = CharacterSkeletalPose()
        private set
    val animState: CharacterAnimState
        get() = behaviorController.state
    val emotion: CharacterEmotion
        get() = behaviorController.emotion
    val facingRight: Boolean
        get() = movementController.facingRight

    var mountedDragonId: String? = null
        private set
    var mountCooldownSec: Float = 0f

    private var actionCooldown: Float = 0.65f
    private var ambientSpawnCooldown: Float = 0.22f
    private var burstStage: Int = 0

    fun drainAudioEvents(): List<CharacterAudioEvent> = behaviorController.drainAudioEvents()

    fun enterMountedState(dragonId: String, dragonLabel: String) {
        mountedDragonId = dragonId
        actionActive = false
        actionProgress = 0f
        behaviorController.enterMountedOnDragon(dragonLabel)
    }

    fun exitMountedState(cheerSpeech: String? = "Awesome flight!") {
        if (mountedDragonId == null && behaviorController.state != CharacterAnimState.RIDING_DRAGON) return
        mountedDragonId = null
        mountCooldownSec = 8.0f
        behaviorController.exitMountedOnDragon(cheerSpeech)
    }

    fun onSingleTap(tapOffsetXFrac: Float? = null) {
        interactionHandler.onSingleTap(tapOffsetXFrac)
    }

    fun onDoubleTap() {
        interactionHandler.onDoubleTap {
            triggerSignatureActionInternal(notifyBehavior = false)
        }
    }

    fun onHoldChanged(isHeld: Boolean) {
        interactionHandler.onHoldChanged(isHeld)
    }

    fun onDragStart() {
        if (mountedDragonId != null) {
            exitMountedState("Jumping off!")
        }
        interactionHandler.onDragStart()
    }

    fun onDragEnd(isHeld: Boolean) {
        interactionHandler.onDragEnd(isHeld)
    }

    fun setQuickState(targetState: CharacterAnimState) {
        when (targetState) {
            CharacterAnimState.DANCING -> behaviorController.wakeAndInteract(
                newState = CharacterAnimState.DANCING,
                newEmotion = if (variantIndex == 8) CharacterEmotion.SINGING else CharacterEmotion.HAPPY,
                durationSec = 3.2f,
                speech = behaviorController.profile.danceStyleName
            )
            CharacterAnimState.SITTING -> behaviorController.wakeAndInteract(
                newState = CharacterAnimState.SITTING,
                newEmotion = CharacterEmotion.HAPPY,
                durationSec = 3.5f
            )
            else -> behaviorController.wakeAndInteract(
                newState = targetState,
                newEmotion = CharacterEmotion.HAPPY,
                durationSec = 2.4f
            )
        }
    }

    fun syncVariant(newVariantIndex: Int) {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_CHARACTERS, newVariantIndex)
        if (safe == variantIndex) return
        variantIndex = safe
        spec = WorldRegistry.characterSpec(safe)
        movementController.syncVariant(safe)
        behaviorController.syncVariant(safe)
        animationController.reset()
        skeletalPose = CharacterSkeletalPose()
        particles.clear()
        rings.clear()
        actionActive = false
        actionProgress = 0f
        actionHopFrac = 0f
        poseTiltDeg = 0f
        poseScaleX = 1f
        poseScaleY = 1f
        flashIntensity = 0f
        actionCooldown = 0.35f
        burstStage = 0
    }

    fun triggerSignatureAction() {
        triggerSignatureActionInternal(notifyBehavior = true)
    }

    private fun triggerSignatureActionInternal(notifyBehavior: Boolean) {
        actionActive = true
        actionProgress = 0f
        burstStage = 0
        totalActionsPerformed++
        actionCooldown = spec.actionCooldownSec * (0.85f + rng.nextFloat() * 0.30f)
        if (notifyBehavior) {
            behaviorController.onSignatureActionStarted()
        }
    }

    fun tick(dt: Float, speedMul: Float, isMovingHorizontally: Boolean, isStopped: Boolean) {
        if (isStopped) return
        val effDt = (dt * speedMul).coerceIn(0.001f, 0.12f)
        advanceEffectsAndAction(effDt)

        behaviorController.tick(
            dt = effDt,
            isHeld = !isMovingHorizontally && !actionActive && behaviorController.state == CharacterAnimState.HELD,
            isDragging = false,
            actionActive = actionActive,
            nearestWorld = null,
            nearestWorldDistPx = Float.MAX_VALUE,
            itemSizePx = 120f,
            onRequestNewHeading = {},
            onRequestSignatureAction = { triggerSignatureAction() }
        )

        if (isMovingHorizontally && !actionActive) {
            walkCycleRad = (walkCycleRad + effDt * 11.5f) % (200f * PI.toFloat())
        } else if (!actionActive) {
            walkCycleRad = (walkCycleRad + effDt * 3.8f) % (200f * PI.toFloat())
        }

        skeletalPose = animationController.evaluatePose(
            dt = effDt,
            elapsedSec = elapsedSec,
            stateElapsedSec = behaviorController.stateElapsedSec,
            stateDurationSec = behaviorController.stateDurationSec,
            animState = behaviorController.state,
            emotion = behaviorController.emotion,
            style = spec.style,
            variantIndex = variantIndex,
            actionProgress = actionProgress.coerceIn(0f, 1f),
            walkCycleRad = walkCycleRad,
            normalizedSpeedFrac = if (isMovingHorizontally) 0.7f else 0f,
            isDragging = false,
            dragTiltDeg = 0f,
            propMode = behaviorController.propMode,
            propAlpha = behaviorController.propAlpha,
            propProgress = behaviorController.propProgress,
            speechBubbleText = behaviorController.speechBubbleText,
            speechBubbleAlpha = computeSpeechAlpha()
        )
        if (!actionActive) {
            actionHopFrac = skeletalPose.hopYFrac
            poseTiltDeg = skeletalPose.bodyTiltDeg
        }
    }

    internal fun tickLiving(
        dt: Float,
        speedMul: Float,
        curX: Float,
        curY: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        stageW: Float,
        stageH: Float,
        isHeld: Boolean,
        isDragging: Boolean,
        dragTiltDeg: Float,
        isStopped: Boolean,
        siblings: List<SiblingSpatialInfo>
    ): Pair<Float, Float> {
        if (isStopped) return curX to curY
        val effDt = (dt * speedMul).coerceIn(0.001f, 0.12f)
        advanceEffectsAndAction(effDt)

        val minWalkY = (maxY * 0.28f).coerceAtLeast(0f)
        val maxWalkY = maxY.coerceAtLeast(minWalkY)

        val moveOut = movementController.tick(
            dt = dt,
            speedMul = speedMul,
            animState = behaviorController.state,
            style = spec.style,
            actionActive = actionActive,
            selfId = instanceId,
            curX = curX,
            curY = curY,
            itemSizePx = itemSizePx,
            stageW = stageW,
            stageH = stageH,
            isHeld = isHeld,
            siblings = siblings
        )

        moveOut.nearestPeer?.let { peer ->
            behaviorController.notifyPeerNearby(peer, moveOut.nearestPeerDistPx, itemSizePx)
        }

        behaviorController.tick(
            dt = effDt,
            isHeld = isHeld,
            isDragging = isDragging,
            actionActive = actionActive,
            nearestWorld = moveOut.nearestWorldObject,
            nearestWorldDistPx = moveOut.nearestWorldObjectDistPx,
            itemSizePx = itemSizePx,
            onRequestNewHeading = {
                movementController.chooseFreshHeading(
                    x = moveOut.nextX,
                    y = moveOut.nextY,
                    maxX = maxX,
                    minWalkY = minWalkY,
                    maxWalkY = maxWalkY
                )
            },
            onRequestSignatureAction = {
                triggerSignatureAction()
            }
        )

        // Synchronize foot swing cycle directly with real displacement on screen
        val isLocomoting = behaviorController.state == CharacterAnimState.WALKING ||
            behaviorController.state == CharacterAnimState.RUNNING
        if (isLocomoting && moveOut.distanceMovedPx > 0.05f) {
            val strideUnit = (itemSizePx * 0.14f).coerceAtLeast(6f)
            walkCycleRad = (walkCycleRad + (moveOut.distanceMovedPx / strideUnit) * 1.45f) % (200f * PI.toFloat())
        } else {
            walkCycleRad = (walkCycleRad + effDt * 2.4f) % (200f * PI.toFloat())
        }

        skeletalPose = animationController.evaluatePose(
            dt = effDt,
            elapsedSec = elapsedSec,
            stateElapsedSec = behaviorController.stateElapsedSec,
            stateDurationSec = behaviorController.stateDurationSec,
            animState = behaviorController.state,
            emotion = behaviorController.emotion,
            style = spec.style,
            variantIndex = variantIndex,
            actionProgress = actionProgress.coerceIn(0f, 1f),
            walkCycleRad = walkCycleRad,
            normalizedSpeedFrac = moveOut.normalizedSpeedFrac,
            isDragging = isDragging,
            dragTiltDeg = dragTiltDeg,
            propMode = behaviorController.propMode,
            propAlpha = behaviorController.propAlpha,
            propProgress = behaviorController.propProgress,
            speechBubbleText = behaviorController.speechBubbleText,
            speechBubbleAlpha = computeSpeechAlpha()
        )

        actionHopFrac = skeletalPose.hopYFrac
        poseTiltDeg = skeletalPose.bodyTiltDeg
        poseScaleX = skeletalPose.scaleX
        poseScaleY = skeletalPose.scaleY

        return moveOut.nextX to moveOut.nextY
    }

    private fun computeSpeechAlpha(): Float {
        if (behaviorController.speechBubbleText == null) return 0f
        val t = behaviorController.speechBubbleTimerSec
        val dur = behaviorController.speechBubbleDurationSec
        return when {
            t < 0.15f -> (t / 0.15f).coerceIn(0f, 1f)
            t > dur - 0.35f -> ((dur - t) / 0.35f).coerceIn(0f, 1f)
            else -> 1f
        }
    }

    private fun advanceEffectsAndAction(effDt: Float) {
        elapsedSec += effDt
        mountCooldownSec = (mountCooldownSec - effDt).coerceAtLeast(0f)
        auraPulse = 0.5f + 0.5f * sin(elapsedSec * 4.2f)

        // Ambient prop shimmer particles even between signature bursts
        ambientSpawnCooldown -= effDt
        if (ambientSpawnCooldown <= 0f) {
            spawnAmbientPropParticle()
            ambientSpawnCooldown = when (spec.style) {
                CharacterActionStyle.LANTERN_GLOW,
                CharacterActionStyle.ALCHEMY_BREW,
                CharacterActionStyle.COSMIC_ORB,
                CharacterActionStyle.HARP_MELODY -> 0.28f
                else -> 0.48f
            }
        }

        if (!actionActive) {
            actionCooldown -= effDt
            flashIntensity = (flashIntensity - effDt * 2.5f).coerceAtLeast(0f)
        } else {
            actionProgress += effDt / spec.actionDurationSec
            val p = actionProgress.coerceIn(0f, 1f)
            updateChoreographyPose(p)
            emitActionVfx(p)
            if (actionProgress >= 1f) {
                actionActive = false
                actionProgress = 0f
                flashIntensity = 0f
            }
        }

        // Update particles
        val pIt = particles.iterator()
        while (pIt.hasNext()) {
            val pt = pIt.next()
            pt.ageSec += effDt
            if (pt.ageSec >= pt.lifeSec) {
                pIt.remove()
                continue
            }
            pt.vy += pt.gravity * effDt
            pt.xFrac += pt.vx * effDt
            pt.yFrac += pt.vy * effDt
            pt.rotationDeg = (pt.rotationDeg + pt.rotationSpeed * effDt) % 360f
        }

        // Update rings / shockwaves / slashes
        val rIt = rings.iterator()
        while (rIt.hasNext()) {
            val ring = rIt.next()
            ring.progress += effDt * ring.speed
            if (ring.progress >= 1f) {
                rIt.remove()
            }
        }
    }

    private fun updateChoreographyPose(p: Float) {
        when (spec.style) {
            CharacterActionStyle.FORGE_SLAM -> {
                if (p < 0.36f) {
                    val t = p / 0.36f
                    actionHopFrac = -sin(t * PI.toFloat() * 0.5f) * 0.11f
                    poseTiltDeg = -10f * t
                    poseScaleX = 0.96f
                    poseScaleY = 1.06f
                } else if (p < 0.54f) {
                    val t = (p - 0.36f) / 0.18f
                    actionHopFrac = -0.11f * (1f - t)
                    poseTiltDeg = -10f + 22f * t
                    poseScaleX = 1f + 0.10f * t
                    poseScaleY = 1f - 0.11f * t
                } else {
                    val settle = (p - 0.54f) / 0.46f
                    actionHopFrac = 0f
                    poseTiltDeg = 12f * (1f - settle)
                    poseScaleX = 1.10f - 0.10f * settle
                    poseScaleY = 0.89f + 0.11f * settle
                }
            }
            CharacterActionStyle.ALCHEMY_BREW -> {
                actionHopFrac = -sin(p * PI.toFloat()) * 0.055f
                poseTiltDeg = sin(p * 3f * PI.toFloat()) * 5.5f
                poseScaleX = 1f + 0.03f * sin(p * 2f * PI.toFloat())
                poseScaleY = 1f - 0.03f * sin(p * 2f * PI.toFloat())
            }
            CharacterActionStyle.ROYAL_DECREE -> {
                actionHopFrac = -sin(p * PI.toFloat()) * 0.04f
                poseTiltDeg = -sin(p * PI.toFloat()) * 6f
                val swell = sin(p * PI.toFloat()) * 0.055f
                poseScaleX = 1f + swell
                poseScaleY = 1f + swell
            }
            CharacterActionStyle.TIDAL_SURF -> {
                actionHopFrac = -sin(p * 2f * PI.toFloat()) * 0.045f - 0.03f * sin(p * PI.toFloat())
                poseTiltDeg = sin(p * 2f * PI.toFloat()) * 11f
                poseScaleX = 1.03f
                poseScaleY = 0.97f
            }
            CharacterActionStyle.RANGER_SHOT -> {
                // Lean forward & pull back cleanly on release
                val release = if (p < 0.35f) p / 0.35f else (1f - (p - 0.35f) / 0.65f)
                poseTiltDeg = -9f * release
                actionHopFrac = -0.02f * sin(p * PI.toFloat())
                poseScaleX = 1f + 0.04f * release
                poseScaleY = 1f - 0.04f * release
            }
            CharacterActionStyle.LANTERN_GLOW -> {
                actionHopFrac = -sin(p * PI.toFloat()) * 0.05f
                poseTiltDeg = sin(p * 2f * PI.toFloat()) * 5f
                poseScaleX = 1f
                poseScaleY = 1.03f * sin(p * PI.toFloat()) + (1f - sin(p * PI.toFloat()))
            }
            CharacterActionStyle.COSMIC_ORB -> {
                // Smooth mystic levitation float
                actionHopFrac = -sin(p * PI.toFloat()) * 0.12f
                poseTiltDeg = sin(p * 2f * PI.toFloat()) * 6f
                poseScaleX = 1f - 0.03f * sin(p * PI.toFloat())
                poseScaleY = 1f + 0.04f * sin(p * PI.toFloat())
            }
            CharacterActionStyle.SPEAR_LEAP -> {
                // Athletic leap high into the air with mid-air thrust tilt
                actionHopFrac = -sin(p * PI.toFloat()) * 0.17f
                poseTiltDeg = if (p < 0.5f) -12f * sin(p * 2f * PI.toFloat()) else 10f * sin((p - 0.5f) * 2f * PI.toFloat())
                poseScaleX = 1f - 0.05f * sin(p * PI.toFloat())
                poseScaleY = 1f + 0.07f * sin(p * PI.toFloat())
            }
            CharacterActionStyle.HARP_MELODY -> {
                // Gentle waltz sway while strumming harp
                actionHopFrac = -sin(p * 2f * PI.toFloat()) * 0.035f
                poseTiltDeg = sin(p * 3f * PI.toFloat()) * 7.5f
                poseScaleX = 1f + 0.03f * cos(p * 3f * PI.toFloat())
                poseScaleY = 1f + 0.03f * sin(p * 3f * PI.toFloat())
            }
            CharacterActionStyle.CAMERA_SNAP -> {
                val crouch = sin(p * PI.toFloat())
                actionHopFrac = if (p in 0.25f..0.45f) -0.04f else 0f
                poseTiltDeg = -4.5f * crouch
                poseScaleX = 1f + 0.035f * crouch
                poseScaleY = 1f - 0.035f * crouch
                flashIntensity = if (p in 0.28f..0.48f) {
                    sin(((p - 0.28f) / 0.20f) * PI.toFloat())
                } else {
                    0f
                }
            }
        }
    }

    private fun spawnAmbientPropParticle() {
        if (particles.size >= 26) return
        when (spec.style) {
            CharacterActionStyle.FORGE_SLAM -> {
                particles.add(
                    CharacterParticle(
                        kind = CharacterParticleKind.SPARK_DIAMOND,
                        xFrac = 0.22f + (rng.nextFloat() - 0.5f) * 0.08f,
                        yFrac = 0.28f + (rng.nextFloat() - 0.5f) * 0.08f,
                        vx = (rng.nextFloat() - 0.5f) * 0.06f,
                        vy = -0.08f - rng.nextFloat() * 0.05f,
                        sizeFrac = 0.022f,
                        color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                        lifeSec = 0.85f
                    )
                )
            }
            CharacterActionStyle.ALCHEMY_BREW -> {
                particles.add(
                    CharacterParticle(
                        kind = if (rng.nextFloat() < 0.7f) CharacterParticleKind.BUBBLE_ORB else CharacterParticleKind.RUNE_GLYPH,
                        xFrac = 0.25f + (rng.nextFloat() - 0.5f) * 0.08f,
                        yFrac = 0.34f,
                        vx = (rng.nextFloat() - 0.5f) * 0.05f,
                        vy = -0.14f - rng.nextFloat() * 0.08f,
                        sizeFrac = 0.022f + rng.nextFloat() * 0.012f,
                        color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                        lifeSec = 1.0f
                    )
                )
            }
            CharacterActionStyle.ROYAL_DECREE -> {
                particles.add(
                    CharacterParticle(
                        kind = CharacterParticleKind.STAR_GLINT,
                        xFrac = 0.22f + (rng.nextFloat() - 0.5f) * 0.10f,
                        yFrac = 0.22f + (rng.nextFloat() - 0.5f) * 0.08f,
                        vx = (rng.nextFloat() - 0.5f) * 0.06f,
                        vy = -0.07f - rng.nextFloat() * 0.05f,
                        sizeFrac = 0.024f,
                        color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                        lifeSec = 0.9f
                    )
                )
            }
            CharacterActionStyle.TIDAL_SURF -> {
                particles.add(
                    CharacterParticle(
                        kind = CharacterParticleKind.WATER_DROP,
                        xFrac = 0.48f + (rng.nextFloat() - 0.5f) * 0.28f,
                        yFrac = 0.86f,
                        vx = (rng.nextFloat() - 0.5f) * 0.14f,
                        vy = -0.14f - rng.nextFloat() * 0.08f,
                        gravity = 0.45f,
                        sizeFrac = 0.018f,
                        color = if (rng.nextBoolean()) spec.primaryColor else 0xFFFFFFFF.toInt(),
                        lifeSec = 0.75f
                    )
                )
            }
            CharacterActionStyle.RANGER_SHOT -> {
                particles.add(
                    CharacterParticle(
                        kind = CharacterParticleKind.LEAF_PETAL,
                        xFrac = 0.50f + (rng.nextFloat() - 0.5f) * 0.22f,
                        yFrac = 0.30f + rng.nextFloat() * 0.22f,
                        vx = -0.08f - rng.nextFloat() * 0.08f,
                        vy = 0.07f + rng.nextFloat() * 0.06f,
                        sizeFrac = 0.024f,
                        color = spec.primaryColor,
                        rotationSpeed = (rng.nextFloat() - 0.5f) * 140f,
                        lifeSec = 1.1f
                    )
                )
            }
            CharacterActionStyle.LANTERN_GLOW -> {
                particles.add(
                    CharacterParticle(
                        kind = if (rng.nextFloat() < 0.72f) CharacterParticleKind.FIREFLY else CharacterParticleKind.LEAF_PETAL,
                        xFrac = 0.24f + (rng.nextFloat() - 0.5f) * 0.18f,
                        yFrac = 0.58f + (rng.nextFloat() - 0.5f) * 0.16f,
                        vx = (rng.nextFloat() - 0.5f) * 0.08f,
                        vy = -0.08f - rng.nextFloat() * 0.05f,
                        sizeFrac = 0.020f,
                        color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                        phase = rng.nextFloat() * 6.28f,
                        lifeSec = 1.3f
                    )
                )
            }
            CharacterActionStyle.COSMIC_ORB -> {
                particles.add(
                    CharacterParticle(
                        kind = CharacterParticleKind.STAR_GLINT,
                        xFrac = 0.76f + (rng.nextFloat() - 0.5f) * 0.14f,
                        yFrac = 0.44f + (rng.nextFloat() - 0.5f) * 0.14f,
                        vx = (rng.nextFloat() - 0.5f) * 0.10f,
                        vy = -0.09f - rng.nextFloat() * 0.06f,
                        sizeFrac = 0.024f,
                        color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                        lifeSec = 1.0f
                    )
                )
            }
            CharacterActionStyle.SPEAR_LEAP -> {
                particles.add(
                    CharacterParticle(
                        kind = CharacterParticleKind.SPARK_DIAMOND,
                        xFrac = 0.24f + (rng.nextFloat() - 0.5f) * 0.08f,
                        yFrac = 0.26f + (rng.nextFloat() - 0.5f) * 0.08f,
                        vx = (rng.nextFloat() - 0.5f) * 0.08f,
                        vy = -0.07f - rng.nextFloat() * 0.05f,
                        sizeFrac = 0.020f,
                        color = spec.accentColor,
                        lifeSec = 0.75f
                    )
                )
            }
            CharacterActionStyle.HARP_MELODY -> {
                particles.add(
                    CharacterParticle(
                        kind = if (rng.nextBoolean()) CharacterParticleKind.MUSIC_NOTE else CharacterParticleKind.MINI_BUTTERFLY,
                        xFrac = 0.36f + (rng.nextFloat() - 0.5f) * 0.18f,
                        yFrac = 0.48f,
                        vx = (rng.nextFloat() - 0.5f) * 0.07f,
                        vy = -0.14f - rng.nextFloat() * 0.07f,
                        sizeFrac = 0.030f,
                        color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                        phase = rng.nextFloat() * 6.28f,
                        lifeSec = 1.25f
                    )
                )
            }
            CharacterActionStyle.CAMERA_SNAP -> {
                particles.add(
                    CharacterParticle(
                        kind = if (rng.nextBoolean()) CharacterParticleKind.MINI_BUTTERFLY else CharacterParticleKind.HEART_POP,
                        xFrac = 0.78f + (rng.nextFloat() - 0.5f) * 0.08f,
                        yFrac = 0.68f,
                        vx = (rng.nextFloat() - 0.5f) * 0.05f,
                        vy = -0.10f - rng.nextFloat() * 0.05f,
                        sizeFrac = 0.026f,
                        color = spec.accentColor,
                        phase = rng.nextFloat() * 6.28f,
                        lifeSec = 1.1f
                    )
                )
            }
        }
    }

    private fun emitActionVfx(p: Float) {
        when (spec.style) {
            CharacterActionStyle.FORGE_SLAM -> {
                if (burstStage == 0 && p >= 0.46f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.36f, 0.88f, maxRadiusFrac = 0.36f, color = spec.primaryColor))
                    rings.add(CharacterRingEffect(0.36f, 0.88f, progress = 0.15f, maxRadiusFrac = 0.24f, color = spec.accentColor))
                    for (k in 0 until 10) {
                        val a = (k / 10f) * 2f * PI.toFloat()
                        particles.add(
                            CharacterParticle(
                                kind = CharacterParticleKind.SPARK_DIAMOND,
                                xFrac = 0.34f,
                                yFrac = 0.82f,
                                vx = cos(a) * (0.22f + rng.nextFloat() * 0.12f),
                                vy = sin(a) * 0.10f - 0.16f,
                                gravity = 0.35f,
                                sizeFrac = 0.028f,
                                color = if (k % 2 == 0) spec.primaryColor else spec.accentColor,
                                lifeSec = 0.95f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.ALCHEMY_BREW -> {
                if (burstStage == 0 && p >= 0.18f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.25f, 0.42f, maxRadiusFrac = 0.22f, yFlatten = 1f, color = spec.primaryColor))
                    for (k in 0 until 9) {
                        particles.add(
                            CharacterParticle(
                                kind = if (k % 3 == 0) CharacterParticleKind.RUNE_GLYPH else CharacterParticleKind.BUBBLE_ORB,
                                xFrac = if (k % 3 == 0) 0.72f else 0.25f + (rng.nextFloat() - 0.5f) * 0.08f,
                                yFrac = if (k % 3 == 0) 0.48f else 0.38f,
                                vx = (rng.nextFloat() - 0.5f) * 0.16f,
                                vy = -0.22f - rng.nextFloat() * 0.14f,
                                sizeFrac = 0.028f + rng.nextFloat() * 0.014f,
                                color = if (k % 2 == 0) spec.primaryColor else spec.accentColor,
                                lifeSec = 1.2f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.ROYAL_DECREE -> {
                if (burstStage == 0 && p >= 0.22f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.22f, 0.22f, maxRadiusFrac = 0.30f, yFlatten = 1f, color = spec.primaryColor))
                    rings.add(CharacterRingEffect(0.50f, 0.14f, progress = 0.1f, maxRadiusFrac = 0.22f, yFlatten = 1f, color = spec.accentColor))
                    for (k in 0 until 10) {
                        val a = -PI.toFloat() * 0.5f + (k - 4.5f) * 0.42f
                        particles.add(
                            CharacterParticle(
                                kind = if (k % 2 == 0) CharacterParticleKind.RAY_STREAK else CharacterParticleKind.STAR_GLINT,
                                xFrac = 0.22f,
                                yFrac = 0.22f,
                                vx = cos(a) * 0.26f,
                                vy = sin(a) * 0.26f,
                                sizeFrac = 0.032f,
                                color = if (k % 2 == 0) spec.primaryColor else spec.accentColor,
                                rotationDeg = a * (180f / PI.toFloat()),
                                lifeSec = 1.05f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.TIDAL_SURF -> {
                if (burstStage == 0 && p >= 0.14f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.50f, 0.86f, maxRadiusFrac = 0.38f, yFlatten = 0.34f, color = spec.primaryColor))
                    for (k in 0 until 11) {
                        particles.add(
                            CharacterParticle(
                                kind = if (k % 4 == 0) CharacterParticleKind.STAR_GLINT else CharacterParticleKind.WATER_DROP,
                                xFrac = 0.32f + rng.nextFloat() * 0.40f,
                                yFrac = 0.84f,
                                vx = (rng.nextFloat() - 0.5f) * 0.34f,
                                vy = -0.26f - rng.nextFloat() * 0.18f,
                                gravity = 0.58f,
                                sizeFrac = 0.025f,
                                color = if (k % 3 == 0) 0xFFFFFFFF.toInt() else spec.primaryColor,
                                lifeSec = 0.95f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.RANGER_SHOT -> {
                if (burstStage < 3 && p >= 0.22f + burstStage * 0.20f) {
                    burstStage++
                    particles.add(
                        CharacterParticle(
                            kind = CharacterParticleKind.ARROW_BOLT,
                            xFrac = 0.68f,
                            yFrac = 0.44f + (rng.nextFloat() - 0.5f) * 0.08f,
                            vx = 0.62f,
                            vy = -0.05f + (rng.nextFloat() - 0.5f) * 0.08f,
                            sizeFrac = 0.055f,
                            color = spec.primaryColor,
                            lifeSec = 0.72f
                        )
                    )
                    repeat(3) {
                        particles.add(
                            CharacterParticle(
                                kind = CharacterParticleKind.LEAF_PETAL,
                                xFrac = 0.60f,
                                yFrac = 0.46f,
                                vx = 0.18f + rng.nextFloat() * 0.14f,
                                vy = (rng.nextFloat() - 0.5f) * 0.14f,
                                sizeFrac = 0.026f,
                                color = if (rng.nextBoolean()) spec.primaryColor else spec.accentColor,
                                rotationSpeed = (rng.nextFloat() - 0.5f) * 180f,
                                lifeSec = 0.9f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.LANTERN_GLOW -> {
                if (burstStage == 0 && p >= 0.20f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.24f, 0.62f, maxRadiusFrac = 0.28f, yFlatten = 1f, color = spec.primaryColor))
                    for (k in 0 until 10) {
                        particles.add(
                            CharacterParticle(
                                kind = if (k % 3 == 0) CharacterParticleKind.LEAF_PETAL else CharacterParticleKind.FIREFLY,
                                xFrac = 0.24f + (rng.nextFloat() - 0.5f) * 0.10f,
                                yFrac = 0.60f,
                                vx = (rng.nextFloat() - 0.5f) * 0.20f,
                                vy = -0.14f - rng.nextFloat() * 0.16f,
                                sizeFrac = 0.026f,
                                color = if (k % 3 == 0) spec.accentColor else spec.primaryColor,
                                phase = rng.nextFloat() * 6.28f,
                                lifeSec = 1.4f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.COSMIC_ORB -> {
                if (burstStage == 0 && p >= 0.18f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.76f, 0.45f, maxRadiusFrac = 0.30f, yFlatten = 1f, color = spec.primaryColor))
                    rings.add(CharacterRingEffect(0.50f, 0.58f, progress = 0.12f, maxRadiusFrac = 0.34f, yFlatten = 0.38f, color = spec.accentColor))
                    for (k in 0 until 12) {
                        val a = (k / 12f) * 2f * PI.toFloat()
                        particles.add(
                            CharacterParticle(
                                kind = if (k % 2 == 0) CharacterParticleKind.STAR_GLINT else CharacterParticleKind.BUBBLE_ORB,
                                xFrac = 0.76f,
                                yFrac = 0.45f,
                                vx = cos(a) * 0.22f,
                                vy = sin(a) * 0.22f - 0.06f,
                                sizeFrac = 0.028f,
                                color = if (k % 2 == 0) spec.accentColor else spec.primaryColor,
                                lifeSec = 1.15f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.SPEAR_LEAP -> {
                if (burstStage == 0 && p >= 0.28f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.35f, 0.45f, maxRadiusFrac = 0.34f, yFlatten = 0.55f, color = spec.primaryColor, isSlashArc = true))
                    rings.add(CharacterRingEffect(0.50f, 0.88f, progress = 0.15f, maxRadiusFrac = 0.28f, yFlatten = 0.36f, color = spec.accentColor))
                    for (k in 0 until 8) {
                        particles.add(
                            CharacterParticle(
                                kind = if (k < 4) CharacterParticleKind.DUST_PUFF else CharacterParticleKind.RAY_STREAK,
                                xFrac = 0.46f + (rng.nextFloat() - 0.5f) * 0.20f,
                                yFrac = if (k < 4) 0.86f else 0.38f,
                                vx = (rng.nextFloat() - 0.5f) * 0.28f,
                                vy = if (k < 4) -0.08f - rng.nextFloat() * 0.06f else -0.18f,
                                sizeFrac = 0.032f,
                                color = if (k < 4) 0xFFEFEBE9.toInt() else spec.primaryColor,
                                lifeSec = 0.85f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.HARP_MELODY -> {
                if (burstStage < 3 && p >= 0.14f + burstStage * 0.25f) {
                    burstStage++
                    rings.add(CharacterRingEffect(0.38f, 0.54f, maxRadiusFrac = 0.32f, yFlatten = 1f, color = spec.accentColor))
                    repeat(4) { idx ->
                        particles.add(
                            CharacterParticle(
                                kind = if (idx % 2 == 0) CharacterParticleKind.MUSIC_NOTE else CharacterParticleKind.MINI_BUTTERFLY,
                                xFrac = 0.38f + (rng.nextFloat() - 0.5f) * 0.22f,
                                yFrac = 0.50f,
                                vx = (rng.nextFloat() - 0.5f) * 0.16f,
                                vy = -0.18f - rng.nextFloat() * 0.12f,
                                sizeFrac = 0.035f,
                                color = if (idx % 2 == 0) spec.primaryColor else spec.accentColor,
                                phase = rng.nextFloat() * 6.28f,
                                lifeSec = 1.35f
                            )
                        )
                    }
                }
            }
            CharacterActionStyle.CAMERA_SNAP -> {
                if (burstStage == 0 && p >= 0.28f) {
                    burstStage = 1
                    rings.add(CharacterRingEffect(0.36f, 0.40f, maxRadiusFrac = 0.34f, yFlatten = 1f, color = 0xFFFFFFFF.toInt()))
                    for (k in 0 until 8) {
                        val a = (k / 8f) * 2f * PI.toFloat()
                        particles.add(
                            CharacterParticle(
                                kind = CharacterParticleKind.STAR_GLINT,
                                xFrac = 0.36f,
                                yFrac = 0.40f,
                                vx = cos(a) * 0.24f,
                                vy = sin(a) * 0.24f,
                                sizeFrac = 0.028f,
                                color = spec.primaryColor,
                                lifeSec = 0.85f
                            )
                        )
                    }
                    repeat(3) {
                        particles.add(
                            CharacterParticle(
                                kind = CharacterParticleKind.HEART_POP,
                                xFrac = 0.78f + (rng.nextFloat() - 0.5f) * 0.10f,
                                yFrac = 0.70f,
                                vx = (rng.nextFloat() - 0.5f) * 0.08f,
                                vy = -0.16f - rng.nextFloat() * 0.08f,
                                sizeFrac = 0.032f,
                                color = 0xFFFF6E8A.toInt(),
                                lifeSec = 1.1f
                            )
                        )
                    }
                }
            }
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

    val characterState: CharacterActionState? = if (motionType == WorldMotionType.CHARACTER_ACTION) {
        CharacterActionState(
            seed = config.instanceId.hashCode() xor 0x7C2D,
            initialVariant = config.variantIndex,
            instanceId = config.instanceId
        )
    } else {
        null
    }

    val dragonState: DragonActionState? = if (motionType == WorldMotionType.DRAGON_FLIGHT) {
        DragonActionState(
            seed = config.instanceId.hashCode() xor 0x4E8A,
            initialVariant = config.variantIndex,
            instanceId = config.instanceId
        )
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
        internal set
    val facesRightByDefault: Boolean = (componentId == WorldRegistry.ID_BIRDS || componentId == WorldRegistry.ID_DRAGONS)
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
                WorldMotionType.CHARACTER_ACTION -> 0.58f + (indexHint % 2) * 0.12f
                WorldMotionType.DRAGON_FLIGHT -> 0.16f + (indexHint % 3) * 0.14f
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
            WorldMotionType.CHARACTER_ACTION -> {
                val cSpec = WorldRegistry.characterSpec(variantIndex)
                vx = dir * cSpec.walkSpeedPx
                vy = (rng.nextFloat() - 0.5f) * 14f
                facingRight = vx > 0f
            }
            WorldMotionType.DRAGON_FLIGHT -> {
                vx = dir * 120f
                vy = -14f
                facingRight = dragonState?.facingRight ?: (vx > 0f)
            }
        }
    }

    private var dragTiltDeg: Float = 0f
    private var cumulativeDragPx: Float = 0f
    private var dragSignaled: Boolean = false
    private var lastStageMaxY: Float = (stageHeight - itemSizePx).coerceAtLeast(0f)

    fun startDrag() {
        isDragging = true
        isMenuOpen = false
        cumulativeDragPx = 0f
        dragSignaled = false
        dragTiltDeg = 0f
    }

    fun dragBy(dx: Float, dy: Float, playgroundWidth: Float, playgroundHeight: Float, itemSizePx: Float) {
        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(0f)
        lastStageMaxY = maxY
        x = (x + dx).coerceIn(0f, maxX)
        y = (y + dy).coerceIn(0f, maxY)
        anchorY = y
        cumulativeDragPx += hypot(dx, dy)
        if (!dragSignaled && cumulativeDragPx > 6f) {
            dragSignaled = true
            characterState?.onDragStart()
            dragonState?.onDragStart()
        }
        dragTiltDeg = (dragTiltDeg * 0.65f + (dx * 0.55f).coerceIn(-22f, 22f) * 0.35f).coerceIn(-22f, 22f)
    }

    fun endDrag() {
        isDragging = false
        anchorY = y
        if (dragSignaled) {
            characterState?.onDragEnd(isHeld)
            dragonState?.onDragEnd(isHeld, y, lastStageMaxY)
        }
        dragTiltDeg = 0f
        cumulativeDragPx = 0f
        dragSignaled = false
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
        tickWithEnvironment(
            playgroundWidth = playgroundWidth,
            playgroundHeight = playgroundHeight,
            itemSizePx = itemSizePx,
            speed = speed,
            siblings = emptyList(),
            siblingBaseSpritePx = itemSizePx
        )
    }

    fun tickWithEnvironment(
        playgroundWidth: Float,
        playgroundHeight: Float,
        itemSizePx: Float,
        speed: Float,
        siblings: List<WorldInstance>,
        siblingBaseSpritePx: Float = itemSizePx
    ) {
        if (playgroundWidth <= 0f || playgroundHeight <= 0f || itemSizePx <= 0f) return
        val dt = TICK_MS / 1000f
        val speedMul = (0.55f + speed * 0.35f).coerceIn(0.6f, 2.3f)

        treeEcosystem?.syncVariant(variantIndex)
        characterState?.syncVariant(variantIndex)
        dragonState?.syncVariant(variantIndex)

        if (isStopped) {
            clampToBounds(playgroundWidth, playgroundHeight, itemSizePx)
            return
        }

        phase = (phase + dt * 2.2f * speedMul) % (200f * PI.toFloat())

        val maxX = (playgroundWidth - itemSizePx).coerceAtLeast(0f)
        val maxY = (playgroundHeight - itemSizePx).coerceAtLeast(0f)
        lastStageMaxY = maxY

        if (isDragging || isMenuOpen) {
            treeEcosystem?.tick(dt, speedMul, growthProgress, isStopped = false)
            waterfallState?.tick(dt, speedMul, isStopped = false)
            characterState?.tickLiving(
                dt = dt,
                speedMul = speedMul,
                curX = x,
                curY = y,
                maxX = maxX,
                maxY = maxY,
                itemSizePx = itemSizePx,
                stageW = playgroundWidth,
                stageH = playgroundHeight,
                isHeld = true,
                isDragging = isDragging,
                dragTiltDeg = dragTiltDeg,
                isStopped = false,
                siblings = emptyList()
            )
            dragonState?.tickDragon(
                dt = dt,
                speedMul = speedMul,
                curX = x,
                curY = y,
                maxX = maxX,
                maxY = maxY,
                itemSizePx = itemSizePx,
                isHeld = true,
                isDragging = isDragging,
                dragTiltDeg = dragTiltDeg,
                isStopped = false,
                siblings = emptyList()
            )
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
            WorldMotionType.CHARACTER_ACTION -> {
                tickCharacterMotion(
                    dt = dt,
                    speedMul = speedMul,
                    maxX = maxX,
                    maxY = maxY,
                    itemSizePx = itemSizePx,
                    stageW = playgroundWidth,
                    stageH = playgroundHeight,
                    siblings = siblings,
                    siblingBaseSpritePx = siblingBaseSpritePx
                )
            }
            WorldMotionType.DRAGON_FLIGHT -> {
                tickDragonMotion(
                    dt = dt,
                    speedMul = speedMul,
                    maxX = maxX,
                    maxY = maxY,
                    itemSizePx = itemSizePx,
                    stageW = playgroundWidth,
                    stageH = playgroundHeight,
                    siblings = siblings,
                    siblingBaseSpritePx = siblingBaseSpritePx
                )
            }
        }
    }

    private fun tickDragonMotion(
        dt: Float,
        speedMul: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        stageW: Float,
        stageH: Float,
        siblings: List<WorldInstance>,
        siblingBaseSpritePx: Float
    ) {
        val dState = dragonState ?: return
        scaleXFactor = 1f
        scaleYFactor = 1f
        alpha = 1f

        val siblingInfos = if (siblings.isEmpty()) {
            emptyList()
        } else {
            siblings.mapNotNull { sib ->
                if (sib.instanceId == instanceId) return@mapNotNull null
                if (sib.componentId == WorldRegistry.ID_CHARACTERS &&
                    (sib.characterState?.mountedDragonId != null || sib.isStopped)
                ) {
                    return@mapNotNull null
                }
                val sibSize = resolveItemSizePx(
                    baseSpriteSizePx = siblingBaseSpritePx,
                    scaleMultiplier = sib.scaleMultiplier,
                    stageWidth = stageW,
                    stageHeight = stageH
                )
                SiblingSpatialInfo(
                    instanceId = sib.instanceId,
                    componentId = sib.componentId,
                    variantIndex = sib.variantIndex,
                    centerX = sib.x + sibSize * 0.5f,
                    centerY = sib.y + sibSize * 0.5f,
                    radiusPx = sibSize * 0.5f,
                    label = WorldRegistry.variantLabel(sib.componentId, sib.variantIndex)
                )
            }
        }

        val (nextX, nextY) = dState.tickDragon(
            dt = dt,
            speedMul = speedMul,
            curX = x,
            curY = y,
            maxX = maxX,
            maxY = maxY,
            itemSizePx = itemSizePx,
            isHeld = isHeld,
            isDragging = isDragging,
            dragTiltDeg = dragTiltDeg,
            isStopped = false,
            siblings = siblingInfos
        )
        x = nextX
        y = nextY
        facingRight = dState.facingRight
        rotationDeg = 0f // Pitch handled internally in DragonCanvasRenderer for saddle/rider accuracy

        // Coordinate attached rider
        val currentRiderId = dState.riderInstanceId
        if (currentRiderId != null) {
            val rider = siblings.firstOrNull { it.instanceId == currentRiderId }
            val rState = rider?.characterState
            if (rider == null || rState == null || rider.isStopped || rState.mountedDragonId != instanceId) {
                dState.onRiderDismounted()
            } else {
                // Keep rider coordinates pinned safely to dragon so dismounting lands smoothly at dragon
                rider.x = (x + itemSizePx * 0.25f).coerceIn(0f, (stageW - itemSizePx * 0.5f).coerceAtLeast(0f))
                rider.y = (y + itemSizePx * 0.14f).coerceIn(0f, (stageH - itemSizePx * 0.5f).coerceAtLeast(0f))
                rider.facingRight = facingRight

                // If dragon landed after giving the hero a sky ride, let hero dismount gracefully onto ground
                if ((dState.flightState == DragonFlightState.LANDED || dState.flightState == DragonFlightState.WALKING) && dState.stateElapsedSec >= 2.1f) {
                    DragonRidingCoordinator.dismountHero(rider, this, stageW, stageH, siblingBaseSpritePx)
                }
            }
        } else if ((dState.flightState == DragonFlightState.LANDED || dState.flightState == DragonFlightState.WALKING) && dState.stateElapsedSec in 0.45f..3.8f) {
            // Autonomous boarding: an unmounted hero standing/walking close by can climb onto the landed dragon
            val dragCx = x + itemSizePx * 0.5f
            val dragCy = y + itemSizePx * 0.5f
            val nearbyHero = siblings.firstOrNull { sib ->
                val cs = sib.characterState ?: return@firstOrNull false
                !sib.isStopped && !sib.isHeld && !sib.isDragging &&
                    cs.mountedDragonId == null &&
                    cs.mountCooldownSec <= 0f &&
                    cs.animState != CharacterAnimState.SLEEPING &&
                    hypot(sib.x + itemSizePx * 0.3f - dragCx, sib.y + itemSizePx * 0.3f - dragCy) < itemSizePx * 0.85f
            }
            if (nearbyHero != null) {
                DragonRidingCoordinator.mountHeroOnDragon(nearbyHero, this, siblings)
            }
        }
    }

    private fun tickCharacterMotion(
        dt: Float,
        speedMul: Float,
        maxX: Float,
        maxY: Float,
        itemSizePx: Float,
        stageW: Float,
        stageH: Float,
        siblings: List<WorldInstance>,
        siblingBaseSpritePx: Float
    ) {
        val cState = characterState ?: return
        scaleXFactor = 1f
        scaleYFactor = 1f
        alpha = 1f

        val mDragonId = cState.mountedDragonId
        if (mDragonId != null && siblings.isNotEmpty()) {
            val dragon = siblings.firstOrNull { it.instanceId == mDragonId }
            if (dragon == null || dragon.isStopped || dragon.dragonState?.riderInstanceId != instanceId) {
                cState.exitMountedState(null)
            }
        }

        val siblingInfos = if (siblings.isEmpty()) {
            emptyList()
        } else {
            siblings.mapNotNull { sib ->
                if (sib.instanceId == instanceId) return@mapNotNull null
                val sibSize = resolveItemSizePx(
                    baseSpriteSizePx = siblingBaseSpritePx,
                    scaleMultiplier = sib.scaleMultiplier,
                    stageWidth = stageW,
                    stageHeight = stageH
                )
                SiblingSpatialInfo(
                    instanceId = sib.instanceId,
                    componentId = sib.componentId,
                    variantIndex = sib.variantIndex,
                    centerX = sib.x + sibSize * 0.5f,
                    centerY = sib.y + sibSize * 0.5f,
                    radiusPx = sibSize * 0.5f,
                    label = WorldRegistry.variantLabel(sib.componentId, sib.variantIndex)
                )
            }
        }

        val (nextX, nextY) = cState.tickLiving(
            dt = dt,
            speedMul = speedMul,
            curX = x,
            curY = y,
            maxX = maxX,
            maxY = maxY,
            itemSizePx = itemSizePx,
            stageW = stageW,
            stageH = stageH,
            isHeld = isHeld,
            isDragging = isDragging,
            dragTiltDeg = dragTiltDeg,
            isStopped = false,
            siblings = siblingInfos
        )
        if (cState.mountedDragonId == null) {
            x = nextX
            y = nextY
            facingRight = cState.facingRight
            rotationDeg = if (shouldFlipHorizontal) -cState.poseTiltDeg * 0.35f else cState.poseTiltDeg * 0.35f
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

object DragonRidingCoordinator {
    fun mountHeroOnDragon(
        hero: WorldInstance,
        dragon: WorldInstance,
        allInstances: List<WorldInstance> = emptyList()
    ): Boolean {
        val hState = hero.characterState ?: return false
        val dState = dragon.dragonState ?: return false
        if (hero.isStopped || dragon.isStopped) return false

        // Safely clear any prior mount on hero or dragon
        hState.mountedDragonId?.let { oldDragonId ->
            if (oldDragonId != dragon.instanceId) {
                allInstances.firstOrNull { it.instanceId == oldDragonId }?.dragonState?.onRiderDismounted()
            }
        }
        dState.riderInstanceId?.let { oldRiderId ->
            if (oldRiderId != hero.instanceId) {
                allInstances.firstOrNull { it.instanceId == oldRiderId }?.characterState?.exitMountedState("Switching riders!")
            }
        }

        val heroLabel = WorldRegistry.variantLabel(hero.componentId, hero.variantIndex)
        val dragonLabel = WorldRegistry.variantLabel(dragon.componentId, dragon.variantIndex)
        hero.isHeld = false
        hero.isMenuOpen = false
        hero.facingRight = dragon.facingRight
        hState.enterMountedState(dragon.instanceId, dragonLabel)
        dState.onRiderMounted(hero.instanceId, heroLabel)
        return true
    }

    fun dismountHero(
        hero: WorldInstance,
        dragon: WorldInstance?,
        stageW: Float,
        stageH: Float,
        baseSpritePx: Float
    ) {
        val hState = hero.characterState ?: return
        dragon?.dragonState?.onRiderDismounted()
        val heroSize = WorldInstance.resolveItemSizePx(baseSpritePx, hero.scaleMultiplier, stageW, stageH)
        if (dragon != null) {
            val dragSize = WorldInstance.resolveItemSizePx(baseSpritePx, dragon.scaleMultiplier, stageW, stageH)
            val maxX = (stageW - heroSize).coerceAtLeast(0f)
            val maxY = (stageH - heroSize).coerceAtLeast(0f)
            hero.x = (dragon.x + dragSize * 0.35f).coerceIn(0f, maxX)
            hero.y = (dragon.y + dragSize * 0.55f).coerceIn((maxY * 0.45f).coerceAtMost(maxY), maxY)
        }
        hState.exitMountedState("Awesome flight!")
    }

    fun toggleRideForInstance(
        target: WorldInstance,
        allInstances: List<WorldInstance>,
        stageW: Float,
        stageH: Float,
        baseSpritePx: Float
    ): Boolean {
        if (target.motionType == WorldMotionType.CHARACTER_ACTION) {
            val cs = target.characterState ?: return false
            val curDragonId = cs.mountedDragonId
            if (curDragonId != null) {
                val dragon = allInstances.firstOrNull { it.instanceId == curDragonId }
                dismountHero(target, dragon, stageW, stageH, baseSpritePx)
                return true
            }
            val availableDragon = allInstances.firstOrNull {
                it.motionType == WorldMotionType.DRAGON_FLIGHT &&
                    !it.isStopped &&
                    it.dragonState?.riderInstanceId == null
            } ?: return false
            return mountHeroOnDragon(target, availableDragon, allInstances)
        } else if (target.motionType == WorldMotionType.DRAGON_FLIGHT) {
            val ds = target.dragonState ?: return false
            val curRiderId = ds.riderInstanceId
            if (curRiderId != null) {
                val rider = allInstances.firstOrNull { it.instanceId == curRiderId }
                if (rider != null) {
                    dismountHero(rider, target, stageW, stageH, baseSpritePx)
                } else {
                    ds.onRiderDismounted()
                }
                return true
            }
            val availableHero = allInstances.firstOrNull {
                it.motionType == WorldMotionType.CHARACTER_ACTION &&
                    !it.isStopped &&
                    it.characterState?.mountedDragonId == null
            } ?: return false
            return mountHeroOnDragon(availableHero, target, allInstances)
        }
        return false
    }

    fun tryMountOnDragDrop(
        dropped: WorldInstance,
        allInstances: List<WorldInstance>,
        stageW: Float,
        stageH: Float,
        baseSpritePx: Float
    ): Boolean {
        if (dropped.motionType != WorldMotionType.CHARACTER_ACTION) return false
        val heroSize = WorldInstance.resolveItemSizePx(baseSpritePx, dropped.scaleMultiplier, stageW, stageH)
        val hx = dropped.x + heroSize * 0.5f
        val hy = dropped.y + heroSize * 0.5f

        val match = allInstances.firstOrNull { drag ->
            if (drag.motionType != WorldMotionType.DRAGON_FLIGHT || drag.isStopped) return@firstOrNull false
            if (drag.dragonState?.riderInstanceId != null) return@firstOrNull false
            val dSize = WorldInstance.resolveItemSizePx(baseSpritePx, drag.scaleMultiplier, stageW, stageH)
            val dx = drag.x + dSize * 0.5f
            val dy = drag.y + dSize * 0.5f
            hypot(hx - dx, hy - dy) < (dSize * 0.62f).coerceAtLeast(52f)
        } ?: return false

        return mountHeroOnDragon(dropped, match, allInstances)
    }
}

