package com.petsonscreen.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.petsonscreen.app.characters.CharacterAnimState
import com.petsonscreen.app.characters.CharacterAudioEvent
import com.petsonscreen.app.characters.CharacterAudioManager
import com.petsonscreen.app.characters.CharacterBehaviorController
import com.petsonscreen.app.characters.CharacterEmotion
import com.petsonscreen.app.characters.CharacterPersonalities
import com.petsonscreen.app.characters.CharacterSfxKind
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.sprites.CharacterRigCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CharacterSystemTest {

    @Test
    fun allTenPersonalitiesHaveDistinctIdentitiesAndSpeeds() {
        val names = mutableSetOf<String>()
        val dances = mutableSetOf<String>()
        for (variant in 0 until 10) {
            val profile = CharacterPersonalities.forVariant(variant)
            assertEquals(variant, profile.variantIndex)
            assertTrue("Empty name for $variant", profile.name.isNotBlank())
            assertTrue("Empty roleTitle for $variant", profile.roleTitle.isNotBlank())
            assertTrue("runSpeedPx must exceed walkSpeedPx for $variant", profile.runSpeedPx > profile.walkSpeedPx)
            assertTrue(profile.greetPhrases.isNotEmpty())
            assertTrue(profile.tapPhrases.isNotEmpty())
            assertTrue(profile.specialPhrases.isNotEmpty())
            assertTrue(profile.dragPhrases.isNotEmpty())
            assertTrue(profile.sleepPhrases.isNotEmpty())
            names.add(profile.name)
            dances.add(profile.danceStyleName)
        }
        assertEquals(10, names.size)
        assertEquals(10, dances.size)
    }

    @Test
    fun allTenRigMetaJsonAndPartPngsExistAndParseCleanly() {
        val assetsRoot = File("src/main/assets")
        assertTrue("Expected src/main/assets directory", assetsRoot.exists())

        for (variant in 0 until 10) {
            val folder = CharacterRigCache.rigFolderAssetPath(variant)
            val rigDir = File(assetsRoot, folder)
            assertTrue("Missing rig dir: $folder", rigDir.isDirectory)

            val metaFile = File(rigDir, "rig_meta.json")
            assertTrue("Missing rig_meta.json in $folder", metaFile.exists())

            val meta = CharacterRigCache.parseRigMetaJson(metaFile.readText())
            assertEquals(variant + 1, meta.id)

            val redChannel = (meta.skinRgb ushr 16) and 0xFF
            assertTrue("Expected warm skin RGB in $folder (r=$redChannel)", redChannel > 150)

            val coreParts = listOf("torso", "leg_l", "leg_r", "arm_l", "arm_r", "head")
            for (part in coreParts) {
                assertTrue("Missing core meta part '$part' in $folder", meta.parts.containsKey(part))
            }
            for (part in meta.parts.keys) {
                val png = File(rigDir, "$part.png")
                assertTrue("Missing PNG file ${png.path}", png.exists() && png.length() > 100L)
            }
            if (variant == 9) {
                assertTrue("Explorer girl rig_10 must contain companion part", meta.parts.containsKey("companion"))
            }
        }
    }

    @Test
    fun behaviorFsmTransitionsExploreSleepAndWakeOnSingleTap() {
        val profile = CharacterPersonalities.forVariant(5) // Lantern Dryad
        val behavior = CharacterBehaviorController("char_test_dryad", seed = 42, initialVariant = 5)
        val seenStates = mutableSetOf<CharacterAnimState>()

        // Tick autonomously through states for ~14s to observe diverse states
        repeat(450) {
            behavior.tick(
                dt = 0.033f,
                isHeld = false,
                isDragging = false,
                actionActive = false,
                nearestWorld = null,
                nearestWorldDistPx = Float.MAX_VALUE,
                itemSizePx = 120f,
                onRequestNewHeading = {},
                onRequestSignatureAction = {}
            )
            seenStates.add(behavior.state)
        }
        assertTrue("Expected multiple autonomous states (saw $seenStates)", seenStates.size >= 3)

        // Put into SITTING / IDLE and advance past sleepAfterSec until SLEEPING engages
        behavior.wakeAndInteract(
            newState = CharacterAnimState.SITTING,
            newEmotion = CharacterEmotion.HAPPY,
            durationSec = 999f
        )
        var enteredSleep = false
        val maxSteps = ((profile.sleepAfterSec + 3f) / 0.05f).toInt()
        for (i in 0 until maxSteps) {
            behavior.tick(
                dt = 0.05f,
                isHeld = false,
                isDragging = false,
                actionActive = false,
                nearestWorld = null,
                nearestWorldDistPx = Float.MAX_VALUE,
                itemSizePx = 120f,
                onRequestNewHeading = {},
                onRequestSignatureAction = {}
            )
            if (behavior.state == CharacterAnimState.SLEEPING) {
                enteredSleep = true
                break
            }
        }
        assertTrue("Expected character to fall asleep after extended inactivity", enteredSleep)
        assertEquals(CharacterEmotion.SLEEPY, behavior.emotion)

        // Single tap greets and emits speech + audio event
        val stageW = 1080f
        val stageH = 1920f
        val cfg = WorldInstanceConfig(
            instanceId = "char_wake_test",
            componentId = WorldRegistry.ID_CHARACTERS,
            variantIndex = 9
        )
        val world = WorldInstance(cfg, stageW, stageH, itemSizePx = 140f, indexHint = 0)
        val cState = world.characterState!!
        cState.setQuickState(CharacterAnimState.SITTING)
        repeat(10) {
            world.tick(stageW, stageH, 140f, speed = 1.5f)
        }
        cState.drainAudioEvents()
        cState.onSingleTap(0.8f)
        world.tick(stageW, stageH, 140f, speed = 1.5f)
        assertEquals(CharacterAnimState.WAVING, cState.animState)
        assertTrue(cState.skeletalPose.speechBubbleText?.isNotBlank() == true)
        val tapAudio = cState.drainAudioEvents()
        assertTrue("Expected tap audio event", tapAudio.isNotEmpty())
        assertEquals(CharacterSfxKind.GIGGLE, tapAudio.first().sfxKind)
    }

    @Test
    fun pairwiseCollisionAvoidanceSeparatesOverlappingCharacters() {
        val stageW = 1080f
        val stageH = 1920f
        val itemPx = 160f

        val cfgA = WorldInstanceConfig(
            instanceId = "char_overlap_a",
            componentId = WorldRegistry.ID_CHARACTERS,
            variantIndex = 0,
            xFrac = 0.50f,
            yFrac = 0.70f
        )
        val cfgB = WorldInstanceConfig(
            instanceId = "char_overlap_b",
            componentId = WorldRegistry.ID_CHARACTERS,
            variantIndex = 7,
            xFrac = 0.50f,
            yFrac = 0.70f
        )
        val instA = WorldInstance(cfgA, stageW, stageH, itemPx, 0)
        val instB = WorldInstance(cfgB, stageW, stageH, itemPx, 1)
        val siblings = listOf(instA, instB)

        val startDist = hypot(instA.x - instB.x, instA.y - instB.y)
        assertTrue("Characters should start overlapped", startDist < 5f)

        repeat(60) {
            instA.tickWithEnvironment(stageW, stageH, itemPx, speed = 1.6f, siblings = siblings)
            instB.tickWithEnvironment(stageW, stageH, itemPx, speed = 1.6f, siblings = siblings)
            assertTrue(instA.x in 0f..(stageW - itemPx + 0.01f))
            assertTrue(instB.x in 0f..(stageW - itemPx + 0.01f))
        }

        val endDist = hypot(instA.x - instB.x, instA.y - instB.y)
        assertTrue("Expected overlapping characters to separate (endDist=$endDist)", endDist > itemPx * 0.45f)
    }

    @Test
    fun doubleTapAndDragBehaveProperlyWithSfxAndSkeletalTilt() {
        val stageW = 1080f
        val stageH = 1920f
        val itemPx = 140f
        val cfg = WorldInstanceConfig(
            instanceId = "char_double_tap",
            componentId = WorldRegistry.ID_CHARACTERS,
            variantIndex = 2 // Crystal King
        )
        val inst = WorldInstance(cfg, stageW, stageH, itemPx, 0)
        val cState = inst.characterState!!
        cState.drainAudioEvents()

        cState.onDoubleTap()
        assertEquals(CharacterAnimState.SPECIAL_ACTION, cState.animState)
        assertTrue(cState.actionActive)
        val audioEvents = cState.drainAudioEvents()
        assertTrue(audioEvents.isNotEmpty())
        assertEquals(CharacterSfxKind.ROYAL_FANFARE, audioEvents.first().sfxKind)

        // Dragging tilts skeletal pose and clears on release
        inst.startDrag()
        inst.dragBy(32f, -10f, stageW, stageH, itemPx)
        inst.tick(stageW, stageH, itemPx, speed = 1.6f)
        assertEquals(CharacterAnimState.DRAGGED, cState.animState)
        assertTrue("Expected drag tilt", abs(cState.skeletalPose.bodyTiltDeg) > 1.0f)

        inst.endDrag()
        inst.tick(stageW, stageH, itemPx, speed = 1.6f)
        assertEquals(CharacterAnimState.JUMPING, cState.animState)
    }

    @Test
    fun audioManagerRespectsMuteVolumeAndCooldowns() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val audioManager = CharacterAudioManager(context)
        try {
            val evt = CharacterAudioEvent(
                instanceId = "char_audio_1",
                variantIndex = 0,
                sfxKind = CharacterSfxKind.GIGGLE,
                speechText = null,
                priority = 1
            )

            assertTrue(audioManager.canEmitNow("char_audio_1", priority = 1, nowMs = 5_000L))
            assertTrue(audioManager.handleEvent(evt, nowMs = 5_000L))

            // Within cooldown -> blocked
            assertFalse(audioManager.canEmitNow("char_audio_1", priority = 1, nowMs = 5_400L))
            // Different character within global gap -> blocked
            assertFalse(audioManager.canEmitNow("char_audio_2", priority = 1, nowMs = 5_400L))
            // After global gap -> different character allowed
            assertTrue(audioManager.canEmitNow("char_audio_2", priority = 1, nowMs = 6_200L))

            // Mute blocks everything
            audioManager.setMuted(true)
            assertFalse(audioManager.canEmitNow("char_audio_2", priority = 3, nowMs = 9_000L))

            // Volume near 0 blocks emission even when unmuted
            audioManager.setMuted(false)
            audioManager.setVolume(0.0f)
            assertFalse(audioManager.canEmitNow("char_audio_2", priority = 3, nowMs = 9_000L))
        } finally {
            audioManager.release()
        }
    }
}
