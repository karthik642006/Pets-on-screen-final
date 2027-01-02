package com.petsonscreen.app.characters

import com.petsonscreen.app.model.CharacterActionStyle
import com.petsonscreen.app.model.WorldRegistry
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class CharacterBehaviorController(
    private val instanceId: String,
    seed: Int,
    initialVariant: Int
) {
    private val rng = Random(seed xor 0x19C5)
    var profile: CharacterPersonalityProfile = CharacterPersonalities.forVariant(initialVariant)
        private set

    var state: CharacterAnimState = CharacterAnimState.WALKING
        private set
    var emotion: CharacterEmotion = CharacterEmotion.NEUTRAL
        private set
    var stateElapsedSec: Float = 0f
        private set
    var stateDurationSec: Float = 2.6f
        private set
    var inactivitySec: Float = 0f
        private set

    var propMode: CharacterPropMode = CharacterPropMode.NONE
        private set
    var propAlpha: Float = 0f
        private set
    var propProgress: Float = 0f
        private set

    var speechBubbleText: String? = null
        private set
    var speechBubbleTimerSec: Float = 0f
        private set
    var speechBubbleDurationSec: Float = 2.2f
        private set

    private var peerGreetCooldownSec: Float = 0f
    private var worldInteractCooldownSec: Float = 1.5f
    private var sleepYawnEmitted: Boolean = false
    private val audioOutbox = mutableListOf<CharacterAudioEvent>()

    fun syncVariant(variantIndex: Int) {
        val next = CharacterPersonalities.forVariant(variantIndex)
        if (next.variantIndex != profile.variantIndex) {
            profile = next
            resetToFreshWalk()
        }
    }

    fun resetToFreshWalk() {
        state = CharacterAnimState.WALKING
        emotion = CharacterEmotion.NEUTRAL
        stateElapsedSec = 0f
        stateDurationSec = 2.5f
        propMode = CharacterPropMode.NONE
        propAlpha = 0f
        propProgress = 0f
        speechBubbleText = null
        speechBubbleTimerSec = 0f
    }

    fun drainAudioEvents(): List<CharacterAudioEvent> {
        if (audioOutbox.isEmpty()) return emptyList()
        val copy = audioOutbox.toList()
        audioOutbox.clear()
        return copy
    }

    fun enqueueAudio(sfx: CharacterSfxKind, speech: String? = null, priority: Int = 1) {
        if (audioOutbox.size >= 4) return
        audioOutbox.add(
            CharacterAudioEvent(
                instanceId = instanceId,
                variantIndex = profile.variantIndex,
                sfxKind = sfx,
                speechText = speech,
                pitch = profile.voicePitch,
                rate = profile.voiceRate,
                priority = priority
            )
        )
    }

    fun showSpeech(text: String, durationSec: Float = 2.4f) {
        speechBubbleText = text
        speechBubbleTimerSec = 0f
        speechBubbleDurationSec = durationSec.coerceAtLeast(0.8f)
    }

    fun wakeAndInteract(
        newState: CharacterAnimState,
        newEmotion: CharacterEmotion,
        durationSec: Float,
        speech: String? = null,
        sfx: CharacterSfxKind? = null,
        spokenText: String? = null
    ) {
        inactivitySec = 0f
        sleepYawnEmitted = false
        state = newState
        emotion = newEmotion
        stateElapsedSec = 0f
        stateDurationSec = durationSec
        updatePropForState(newState)
        if (speech != null) {
            showSpeech(speech, durationSec.coerceIn(1.6f, 2.8f))
        }
        if (sfx != null) {
            enqueueAudio(sfx, spokenText, priority = 2)
        }
    }

    fun enterMountedOnDragon(dragonLabel: String) {
        inactivitySec = 0f
        sleepYawnEmitted = false
        state = CharacterAnimState.RIDING_DRAGON
        emotion = CharacterEmotion.EXCITED
        stateElapsedSec = 0f
        stateDurationSec = 999f
        propMode = CharacterPropMode.NONE
        val phrase = "Riding $dragonLabel!"
        showSpeech(phrase, 2.1f)
        enqueueAudio(CharacterSfxKind.GIGGLE, phrase, priority = 2)
    }

    fun exitMountedOnDragon(cheerSpeech: String? = "Awesome flight!") {
        inactivitySec = 0f
        sleepYawnEmitted = false
        state = CharacterAnimState.JUMPING
        emotion = CharacterEmotion.HAPPY
        stateElapsedSec = 0f
        stateDurationSec = 0.75f
        propMode = CharacterPropMode.NONE
        if (cheerSpeech != null) {
            showSpeech(cheerSpeech, 1.8f)
        }
        enqueueAudio(CharacterSfxKind.JUMP_LAND, priority = 1)
    }

    fun onEnterDrag() {
        inactivitySec = 0f
        sleepYawnEmitted = false
        state = CharacterAnimState.DRAGGED
        emotion = CharacterEmotion.SURPRISED
        stateElapsedSec = 0f
        stateDurationSec = 10f
        propMode = CharacterPropMode.NONE
        val phrase = profile.dragPhrases.randomOrNull(rng) ?: "Whoa!"
        showSpeech(phrase, 1.8f)
        enqueueAudio(CharacterSfxKind.GIGGLE, phrase, priority = 2)
    }

    fun onEndDrag(wasHeld: Boolean) {
        inactivitySec = 0f
        if (wasHeld) {
            state = CharacterAnimState.HELD
            emotion = CharacterEmotion.HAPPY
            stateElapsedSec = 0f
            stateDurationSec = 4f
        } else {
            state = CharacterAnimState.JUMPING
            emotion = CharacterEmotion.HAPPY
            stateElapsedSec = 0f
            stateDurationSec = 0.75f
            enqueueAudio(CharacterSfxKind.JUMP_LAND, priority = 1)
        }
        propMode = CharacterPropMode.NONE
    }

    fun onHoldChanged(isHeld: Boolean) {
        inactivitySec = 0f
        if (isHeld) {
            state = CharacterAnimState.HELD
            emotion = CharacterEmotion.HAPPY
            stateElapsedSec = 0f
            stateDurationSec = 8f
            propMode = CharacterPropMode.NONE
        } else if (state == CharacterAnimState.HELD) {
            state = CharacterAnimState.IDLE
            emotion = CharacterEmotion.NEUTRAL
            stateElapsedSec = 0f
            stateDurationSec = 1.4f
        }
    }

    fun onSignatureActionStarted() {
        inactivitySec = 0f
        sleepYawnEmitted = false
        state = CharacterAnimState.SPECIAL_ACTION
        emotion = when (profile.variantIndex) {
            8 -> CharacterEmotion.SINGING
            2, 3, 5, 9 -> CharacterEmotion.HAPPY
            else -> CharacterEmotion.EXCITED
        }
        stateElapsedSec = 0f
        stateDurationSec = WorldRegistry.characterSpec(profile.variantIndex).actionDurationSec
        updatePropForState(state)
        val phrase = profile.specialPhrases.randomOrNull(rng)
        if (phrase != null) {
            showSpeech(phrase, 1.9f)
        }
        enqueueAudio(profile.signatureSfx, phrase, priority = 3)
    }

    fun notifyPeerNearby(peer: SiblingSpatialInfo, distPx: Float, itemSizePx: Float) {
        if (peerGreetCooldownSec > 0f) return
        if (state == CharacterAnimState.SLEEPING || state == CharacterAnimState.DRAGGED || state == CharacterAnimState.SPECIAL_ACTION) {
            return
        }
        if (distPx < itemSizePx * 1.15f && rng.nextFloat() < 0.65f) {
            peerGreetCooldownSec = 12f + rng.nextFloat() * 6f
            state = CharacterAnimState.WAVING
            emotion = CharacterEmotion.HAPPY
            stateElapsedSec = 0f
            stateDurationSec = 1.75f
            val phrase = profile.peerPhrases.randomOrNull(rng) ?: "Hi ${peer.label}!"
            showSpeech(phrase, 2.0f)
            enqueueAudio(CharacterSfxKind.GIGGLE, priority = 1)
        }
    }

    fun tick(
        dt: Float,
        isHeld: Boolean,
        isDragging: Boolean,
        actionActive: Boolean,
        nearestWorld: SiblingSpatialInfo?,
        nearestWorldDistPx: Float,
        itemSizePx: Float,
        onRequestNewHeading: () -> Unit,
        onRequestSignatureAction: () -> Unit
    ) {
        peerGreetCooldownSec = (peerGreetCooldownSec - dt).coerceAtLeast(0f)
        worldInteractCooldownSec = (worldInteractCooldownSec - dt).coerceAtLeast(0f)

        // Update speech bubble fade timing
        if (speechBubbleText != null) {
            speechBubbleTimerSec += dt
            if (speechBubbleTimerSec >= speechBubbleDurationSec) {
                speechBubbleText = null
                speechBubbleTimerSec = 0f
            }
        }

        // Update prop smooth reveal
        val wantProp = (propMode != CharacterPropMode.NONE)
        propAlpha = if (wantProp) {
            (propAlpha + dt * 4.2f).coerceAtMost(1f)
        } else {
            (propAlpha - dt * 4.5f).coerceAtLeast(0f)
        }
        propProgress = (stateElapsedSec / stateDurationSec.coerceAtLeast(0.4f)).coerceIn(0f, 1f)

        if (isDragging) {
            state = CharacterAnimState.DRAGGED
            emotion = CharacterEmotion.SURPRISED
            stateElapsedSec += dt
            return
        }

        if (state == CharacterAnimState.RIDING_DRAGON) {
            inactivitySec = 0f
            stateElapsedSec += dt
            if (stateElapsedSec > 5.5f && speechBubbleText == null && rng.nextFloat() < dt * 0.25f) {
                val skyCheers = listOf("Soaring high!", "Wheee!", "Best flight ever!", "Look at the sky!")
                showSpeech(skyCheers[rng.nextInt(skyCheers.size)], 1.8f)
            }
            return
        }

        if (isHeld) {
            inactivitySec = 0f
            if (actionActive) {
                state = CharacterAnimState.SPECIAL_ACTION
                stateElapsedSec += dt
            } else {
                state = CharacterAnimState.HELD
                emotion = CharacterEmotion.HAPPY
                stateElapsedSec += dt
            }
            return
        }

        stateElapsedSec += dt
        inactivitySec += dt

        // Sync SPECIAL_ACTION completion
        if (state == CharacterAnimState.SPECIAL_ACTION) {
            if (!actionActive && stateElapsedSec >= 0.25f) {
                // Transition cleanly into celebration or idle after signature ability
                if (rng.nextFloat() < 0.35f) {
                    state = CharacterAnimState.CELEBRATING
                    emotion = CharacterEmotion.HAPPY
                    stateElapsedSec = 0f
                    stateDurationSec = 1.4f
                    propMode = CharacterPropMode.NONE
                } else {
                    pickNextAutonomousState(nearestWorld, nearestWorldDistPx, itemSizePx, onRequestNewHeading, onRequestSignatureAction)
                }
            }
            return
        }

        // Natural sleeping after extended idle time without user interaction
        if (state == CharacterAnimState.SLEEPING) {
            emotion = CharacterEmotion.SLEEPY
            if (!sleepYawnEmitted && stateElapsedSec > 0.25f) {
                sleepYawnEmitted = true
                showSpeech("Zzz...", 3.0f)
                enqueueAudio(CharacterSfxKind.SLEEP_YAWN, priority = 1)
            }
            if (stateElapsedSec >= stateDurationSec) {
                // Gently wake up and stretch after a restful nap
                inactivitySec = 0f
                sleepYawnEmitted = false
                state = CharacterAnimState.IDLE
                emotion = CharacterEmotion.HAPPY
                stateElapsedSec = 0f
                stateDurationSec = 1.6f
                showSpeech("*Stretch!* Ready!", 1.8f)
            }
            return
        }

        if (inactivitySec >= profile.sleepAfterSec &&
            (state == CharacterAnimState.IDLE || state == CharacterAnimState.SITTING)
        ) {
            state = CharacterAnimState.SLEEPING
            emotion = CharacterEmotion.SLEEPY
            stateElapsedSec = 0f
            stateDurationSec = 6.5f + rng.nextFloat() * 3.5f
            propMode = CharacterPropMode.NONE
            sleepYawnEmitted = false
            return
        }

        // React to nearby Butterflies, Trees, or Waterfalls
        if (worldInteractCooldownSec <= 0f &&
            nearestWorld != null &&
            nearestWorldDistPx < itemSizePx * 1.45f &&
            (state == CharacterAnimState.WALKING || state == CharacterAnimState.IDLE)
        ) {
            worldInteractCooldownSec = 9.5f + rng.nextFloat() * 6f
            stateElapsedSec = 0f
            when {
                // Nature Girl waters trees or greets butterflies
                profile.variantIndex == 5 && (nearestWorld.componentId == WorldRegistry.ID_TREES || nearestWorld.componentId == WorldRegistry.ID_BUTTERFLIES) -> {
                    state = CharacterAnimState.INTERACTING
                    emotion = CharacterEmotion.HAPPY
                    stateDurationSec = 2.6f
                    propMode = if (nearestWorld.componentId == WorldRegistry.ID_TREES) CharacterPropMode.WATERING else CharacterPropMode.NONE
                    showSpeech(if (nearestWorld.componentId == WorldRegistry.ID_TREES) "Watering the blooms!" else "Hello little butterfly!", 2.2f)
                    enqueueAudio(CharacterSfxKind.LANTERN_CHIME, priority = 1)
                    return
                }
                // Explorer takes photo / uses binoculars near butterflies, birds, or waterfalls
                profile.variantIndex == 9 -> {
                    state = CharacterAnimState.OBSERVING
                    emotion = CharacterEmotion.EXCITED
                    stateDurationSec = 2.2f
                    propMode = CharacterPropMode.BINOCULARS
                    showSpeech("Look at that ${nearestWorld.label}!", 2.0f)
                    return
                }
                else -> {
                    state = CharacterAnimState.OBSERVING
                    emotion = CharacterEmotion.SURPRISED
                    stateDurationSec = 1.9f
                    propMode = CharacterPropMode.NONE
                    showSpeech("Ooh, ${nearestWorld.label}!", 1.8f)
                    return
                }
            }
        }

        if (stateElapsedSec >= stateDurationSec) {
            pickNextAutonomousState(nearestWorld, nearestWorldDistPx, itemSizePx, onRequestNewHeading, onRequestSignatureAction)
        }
    }

    private fun pickNextAutonomousState(
        nearestWorld: SiblingSpatialInfo?,
        nearestWorldDistPx: Float,
        itemSizePx: Float,
        onRequestNewHeading: () -> Unit,
        onRequestSignatureAction: () -> Unit
    ) {
        stateElapsedSec = 0f
        propMode = CharacterPropMode.NONE

        // After resting/stationary states, prefer walking cleanly to keep the screen lively
        if (state != CharacterAnimState.WALKING && state != CharacterAnimState.RUNNING && rng.nextFloat() < 0.56f) {
            state = CharacterAnimState.WALKING
            emotion = CharacterEmotion.NEUTRAL
            stateDurationSec = 2.4f + rng.nextFloat() * 2.6f
            onRequestNewHeading()
            return
        }

        val roll = rng.nextFloat()
        var acc = 0f

        acc += profile.runChance
        if (roll < acc) {
            state = CharacterAnimState.RUNNING
            emotion = CharacterEmotion.EXCITED
            stateDurationSec = 1.6f + rng.nextFloat() * 1.4f
            onRequestNewHeading()
            return
        }

        acc += profile.observeChance
        if (roll < acc) {
            state = CharacterAnimState.OBSERVING
            emotion = if (rng.nextFloat() < 0.4f) CharacterEmotion.HAPPY else CharacterEmotion.NEUTRAL
            stateDurationSec = 1.8f + rng.nextFloat() * 1.2f
            if (profile.variantIndex == 9) {
                propMode = CharacterPropMode.BINOCULARS
            }
            return
        }

        acc += profile.interactChance
        if (roll < acc) {
            state = CharacterAnimState.INTERACTING
            emotion = when (profile.variantIndex) {
                8 -> CharacterEmotion.SINGING
                3, 5, 9 -> CharacterEmotion.HAPPY
                else -> CharacterEmotion.EXCITED
            }
            stateDurationSec = 2.1f + rng.nextFloat() * 1.1f
            updatePropForState(state)
            if (profile.variantIndex == 5) {
                propMode = CharacterPropMode.WATERING
            } else if (profile.variantIndex == 6) {
                propMode = CharacterPropMode.PORTAL
            }
            return
        }

        acc += profile.sitChance
        if (roll < acc) {
            state = CharacterAnimState.SITTING
            emotion = CharacterEmotion.HAPPY
            stateDurationSec = 2.6f + rng.nextFloat() * 1.8f
            updatePropForState(state)
            return
        }

        acc += profile.danceChance
        if (roll < acc) {
            state = CharacterAnimState.DANCING
            emotion = if (profile.variantIndex == 8) CharacterEmotion.SINGING else CharacterEmotion.HAPPY
            stateDurationSec = 2.4f + rng.nextFloat() * 1.2f
            if (profile.variantIndex == 8) {
                enqueueAudio(CharacterSfxKind.HARP_CHORD, priority = 1)
            }
            return
        }

        // Occasional spontaneous jump/celebration or signature action
        val tailRoll = rng.nextFloat()
        when {
            tailRoll < 0.38f -> {
                onRequestSignatureAction()
            }
            tailRoll < 0.65f -> {
                state = CharacterAnimState.JUMPING
                emotion = CharacterEmotion.EXCITED
                stateDurationSec = 0.85f
            }
            tailRoll < 0.85f -> {
                state = CharacterAnimState.WAVING
                emotion = CharacterEmotion.HAPPY
                stateDurationSec = 1.65f
                showSpeech(profile.greetPhrases.randomOrNull(rng) ?: "Hi!", 1.7f)
            }
            else -> {
                state = CharacterAnimState.IDLE
                emotion = if (rng.nextFloat() < 0.12f) CharacterEmotion.SAD else CharacterEmotion.NEUTRAL
                stateDurationSec = 1.6f + rng.nextFloat() * 1.2f
            }
        }
    }

    private fun updatePropForState(animState: CharacterAnimState) {
        val style = WorldRegistry.characterSpec(profile.variantIndex).style
        propMode = when {
            style == CharacterActionStyle.ROYAL_DECREE &&
                (animState == CharacterAnimState.SITTING || animState == CharacterAnimState.SPECIAL_ACTION) ->
                CharacterPropMode.THRONE
            style == CharacterActionStyle.COSMIC_ORB &&
                (animState == CharacterAnimState.SPECIAL_ACTION || animState == CharacterAnimState.INTERACTING) ->
                CharacterPropMode.PORTAL
            style == CharacterActionStyle.LANTERN_GLOW &&
                animState == CharacterAnimState.INTERACTING ->
                CharacterPropMode.WATERING
            style == CharacterActionStyle.CAMERA_SNAP &&
                animState == CharacterAnimState.OBSERVING ->
                CharacterPropMode.BINOCULARS
            else -> CharacterPropMode.NONE
        }
    }
}
