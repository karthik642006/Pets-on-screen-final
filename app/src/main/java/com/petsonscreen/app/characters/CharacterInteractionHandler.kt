package com.petsonscreen.app.characters

import kotlin.random.Random

class CharacterInteractionHandler(
    seed: Int,
    private val behavior: CharacterBehaviorController,
    private val movement: CharacterMovementController
) {
    private val rng = Random(seed xor 0x4A9E)

    fun onSingleTap(tapOffsetXFrac: Float? = null) {
        if (tapOffsetXFrac != null) {
            // Turn toward the side tapped by user or face forward warmly
            movement.faceTowardDelta((tapOffsetXFrac - 0.5f) * 100f)
        }
        val profile = behavior.profile
        val phrase = if (behavior.state == CharacterAnimState.SLEEPING) {
            profile.greetPhrases.randomOrNull(rng) ?: "Wide awake!"
        } else {
            profile.tapPhrases.randomOrNull(rng) ?: profile.greetPhrases.firstOrNull() ?: "Hello!"
        }

        val targetState = when (behavior.state) {
            CharacterAnimState.SLEEPING -> CharacterAnimState.WAVING
            CharacterAnimState.WAVING -> CharacterAnimState.DANCING
            CharacterAnimState.DANCING -> CharacterAnimState.CELEBRATING
            else -> CharacterAnimState.WAVING
        }
        val emotion = if (behavior.state == CharacterAnimState.SLEEPING) {
            CharacterEmotion.SURPRISED
        } else {
            CharacterEmotion.HAPPY
        }

        behavior.wakeAndInteract(
            newState = targetState,
            newEmotion = emotion,
            durationSec = 2.0f,
            speech = phrase,
            sfx = CharacterSfxKind.GIGGLE,
            spokenText = phrase
        )
    }

    fun onDoubleTap(triggerAction: () -> Unit) {
        behavior.onSignatureActionStarted()
        triggerAction()
    }

    fun onHoldChanged(isHeld: Boolean) {
        behavior.onHoldChanged(isHeld)
    }

    fun onDragStart() {
        behavior.onEnterDrag()
    }

    fun onDragEnd(isHeld: Boolean) {
        behavior.onEndDrag(isHeld)
    }
}
