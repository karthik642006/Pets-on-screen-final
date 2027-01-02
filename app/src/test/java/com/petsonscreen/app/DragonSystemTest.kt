package com.petsonscreen.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.petsonscreen.app.characters.CharacterAnimState
import com.petsonscreen.app.characters.CharacterAudioManager
import com.petsonscreen.app.characters.CharacterSfxKind
import com.petsonscreen.app.data.PetPreferencesRepository
import com.petsonscreen.app.dragons.DragonClipKind
import com.petsonscreen.app.dragons.DragonFlightState
import com.petsonscreen.app.dragons.DragonRegistry
import com.petsonscreen.app.engine.DragonRidingCoordinator
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.sprites.DragonRigCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DragonSystemTest {

    @Test
    fun dragonRegistry_hasAllTenSpecsAndParseablePerDragonSheetMetadata() {
        val def = WorldRegistry.findComponent(WorldRegistry.ID_DRAGONS)
        assertNotNull(def)
        assertEquals(10, def!!.variantCount)

        val names = (0 until 10).map { DragonRegistry.forVariant(it).name }.toSet()
        assertEquals(10, names.size)

        val assetsDir = File("src/main/assets")
        if (assetsDir.exists()) {
            val sheetsDir = File(assetsDir, DragonRigCache.SHEETS_FOLDER)
            val metaFile = File(sheetsDir, DragonRigCache.META_FILENAME)
            assertTrue("Missing dragon_sheet_meta.json", metaFile.exists())
            val meta = DragonRigCache.parseSheetMetaJson(metaFile.readText())
            assertEquals(8, meta.cols)
            assertEquals(6, meta.rows)
            assertEquals(46, meta.totalFrames)
            assertEquals(382, meta.cellW)
            assertEquals(156, meta.cellH)

            for (v in 0 until 10) {
                val path = DragonRigCache.sheetAssetPath(v)
                assertTrue("Missing dragon sheet: $path", File(assetsDir, path).exists())
            }

            for (clip in DragonClipKind.entries) {
                val spec = meta.clipSpecFor(clip)
                assertTrue("Empty clip indices for $clip", spec.indices.isNotEmpty())
                val anchor = meta.anchorsFor(clip)
                assertTrue(anchor.saddleX in 0.2f..0.7f)
                assertTrue(anchor.saddleY in 0.2f..0.75f)
                assertTrue(anchor.reinX in 0.25f..0.75f)
                assertTrue(anchor.mouthX in 0.4f..0.85f)
                assertTrue(anchor.eyeX in 0.35f..0.75f)
            }
        }
    }

    @Test
    fun dragonFlightLifecycle_fliesDivesLandsWalksTakesOffRoarsWithBreathAndAudio() {
        val stageW = 1080f
        val stageH = 1920f
        val cfg = WorldRegistry.createInstance(WorldRegistry.ID_DRAGONS, emptyList(), preferredVariant = 6)!!
        val itemPx = WorldInstance.resolveItemSizePx(120f, cfg.scaleMultiplier, stageW, stageH)
        val dragon = WorldInstance(cfg, stageW, stageH, itemPx, 0)
        val ds = dragon.dragonState
        assertNotNull(ds)
        assertEquals(DragonFlightState.FLYING, ds!!.flightState)

        // 1. Verify FLY clip cycles through multiple wing-flapping frames
        val seenFlyFrames = mutableSetOf<Int>()
        repeat(45) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.5f)
            assertEquals(DragonClipKind.FLY, ds.skeletalPose.activeClip)
            seenFlyFrames.add(ds.skeletalPose.frameIndex)
        }
        assertTrue("Expected multi-frame FLY animation cycle (seen $seenFlyFrames)", seenFlyFrames.size >= 8)

        // 2. Trigger aerial DIVE -> DIVE clip + wind streaks
        ds.triggerDive(dragon.x, dragon.y, stageW - itemPx, stageH - itemPx)
        assertEquals(DragonFlightState.DIVING, ds.flightState)
        repeat(18) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.4f)
        }
        assertEquals(DragonClipKind.DIVE, ds.skeletalPose.activeClip)
        assertTrue("Expected active dive intensity during DIVE", ds.skeletalPose.diveIntensity > 0.1f)

        // 3. Force landing swoop -> LAND clip -> LANDED (IDLE breathing clip)
        ds.triggerLanding(dragon.x, dragon.y, stageW - itemPx, stageH - itemPx, itemPx, emptyList())
        assertEquals(DragonFlightState.SWOOP_LANDING, ds.flightState)
        var reachedLanded = false
        for (step in 0 until 400) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.8f)
            if (ds.flightState == DragonFlightState.LANDED) {
                reachedLanded = true
                break
            }
        }
        assertTrue("Expected dragon to complete swoop landing", reachedLanded)
        repeat(12) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.0f)
        }
        assertEquals(DragonFlightState.LANDED, ds.flightState)
        assertEquals(DragonClipKind.IDLE, ds.skeletalPose.activeClip)
        assertTrue(
            "Expected resting wings to fold when landed (got ${ds.skeletalPose.wingFoldFrac})",
            ds.skeletalPose.wingFoldFrac > 0.3f
        )

        // 4. Trigger WALK while landed -> WALK clip & ground stride locomotion
        val startWalkX = dragon.x
        ds.triggerWalk(dragon.x, dragon.y, stageW - itemPx, stageH - itemPx, itemPx, emptyList())
        assertEquals(DragonFlightState.WALKING, ds.flightState)
        val seenWalkFrames = mutableSetOf<Int>()
        repeat(28) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.4f)
            assertEquals(DragonClipKind.WALK, ds.skeletalPose.activeClip)
            seenWalkFrames.add(ds.skeletalPose.frameIndex)
        }
        assertTrue("Expected multi-frame WALK cycle (seen $seenWalkFrames)", seenWalkFrames.size >= 5)
        assertTrue("Expected ground movement during WALK", kotlin.math.abs(dragon.x - startWalkX) > 4f)

        // 5. Trigger takeoff from ground state -> TAKE_OFF clip -> airborne flight
        ds.triggerTakeOff(dragon.x, stageW - itemPx)
        assertEquals(DragonFlightState.TAKING_OFF, ds.flightState)
        dragon.tick(stageW, stageH, itemPx, speed = 1.0f)
        assertEquals(DragonClipKind.TAKE_OFF, ds.skeletalPose.activeClip)
        repeat(80) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.5f)
        }
        assertTrue(
            "Expected dragon to be airborne after takeoff (got ${ds.flightState})",
            ds.flightState == DragonFlightState.FLYING ||
                ds.flightState == DragonFlightState.GLIDING ||
                ds.flightState == DragonFlightState.DIVING ||
                ds.flightState == DragonFlightState.ROARING
        )

        // 6. Trigger roar -> ROAR clip + elemental breath particles + SFX events
        ds.drainAudioEvents()
        ds.triggerRoar(shortBurst = false)
        assertEquals(DragonFlightState.ROARING, ds.flightState)
        val events = ds.drainAudioEvents()
        assertTrue(events.any { it.sfxKind == CharacterSfxKind.DRAGON_ROAR })
        assertTrue(events.any { it.sfxKind == CharacterSfxKind.DRAGON_BREATH })
        repeat(35) {
            dragon.tick(stageW, stageH, itemPx, speed = 1.5f)
        }
        assertEquals(DragonClipKind.ROAR, ds.skeletalPose.activeClip)
        assertTrue("Expected elemental breath particles during roar", ds.breathParticles.isNotEmpty())

        // 7. Verify offline PCM synthesis produces non-empty audio samples for all dragon SFX kinds
        listOf(
            CharacterSfxKind.DRAGON_WING,
            CharacterSfxKind.DRAGON_ROAR,
            CharacterSfxKind.DRAGON_BREATH,
            CharacterSfxKind.DRAGON_LAND
        ).forEach { kind ->
            val pcm = CharacterAudioManager.synthesizeSfxSamples(kind)
            assertTrue("Expected non-empty PCM samples for $kind", pcm.size > 1000)
        }
    }

    @Test
    fun dragonRidingCoordinator_mountsSyncsDismountsTogglesAndDragDrops() {
        val stageW = 1080f
        val stageH = 1920f
        val basePx = 120f

        val heroCfg = WorldRegistry.createInstance(WorldRegistry.ID_CHARACTERS, emptyList(), preferredVariant = 0)!!
        val dragCfg = WorldRegistry.createInstance(WorldRegistry.ID_DRAGONS, emptyList(), preferredVariant = 0)!!
        val heroPx = WorldInstance.resolveItemSizePx(basePx, heroCfg.scaleMultiplier, stageW, stageH)
        val dragPx = WorldInstance.resolveItemSizePx(basePx, dragCfg.scaleMultiplier, stageW, stageH)

        val hero = WorldInstance(heroCfg, stageW, stageH, heroPx, 0)
        val dragon = WorldInstance(dragCfg, stageW, stageH, dragPx, 1)
        val all = listOf(hero, dragon)
        val heroState = hero.characterState!!
        val dragonState = dragon.dragonState!!

        assertTrue(DragonRidingCoordinator.mountHeroOnDragon(hero, dragon, all))
        assertEquals(dragon.instanceId, heroState.mountedDragonId)
        assertEquals(hero.instanceId, dragonState.riderInstanceId)
        assertEquals(CharacterAnimState.RIDING_DRAGON, heroState.animState)

        repeat(30) {
            dragon.tickWithEnvironment(stageW, stageH, dragPx, speed = 1.6f, siblings = all, siblingBaseSpritePx = basePx)
            hero.tickWithEnvironment(stageW, stageH, heroPx, speed = 1.6f, siblings = all, siblingBaseSpritePx = basePx)
        }
        assertEquals(dragon.instanceId, heroState.mountedDragonId)
        assertEquals(hero.instanceId, dragonState.riderInstanceId)
        assertEquals(dragon.facingRight, hero.facingRight)

        assertTrue(DragonRidingCoordinator.toggleRideForInstance(dragon, all, stageW, stageH, basePx))
        assertNull(heroState.mountedDragonId)
        assertNull(dragonState.riderInstanceId)
        assertTrue(hero.x in 0f..(stageW - heroPx + 0.1f))
        assertTrue(hero.y in 0f..(stageH - heroPx + 0.1f))

        hero.x = dragon.x + (dragPx - heroPx) * 0.5f
        hero.y = dragon.y + (dragPx - heroPx) * 0.5f
        assertTrue(DragonRidingCoordinator.tryMountOnDragDrop(hero, all, stageW, stageH, basePx))
        assertEquals(dragon.instanceId, heroState.mountedDragonId)
        assertEquals(hero.instanceId, dragonState.riderInstanceId)

        DragonRidingCoordinator.dismountHero(hero, dragon, stageW, stageH, basePx)
        hero.x = 0f
        hero.y = 0f
        dragon.x = stageW - dragPx
        dragon.y = stageH - dragPx
        assertFalse(DragonRidingCoordinator.tryMountOnDragDrop(hero, all, stageW, stageH, basePx))
    }

    @Test
    fun repository_triggerWorldDragonCommand_persistsAllCommandsAndIncrementsSequence() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = PetPreferencesRepository.getInstance(context)
        val added = repo.addWorldComponent(WorldRegistry.ID_DRAGONS, variantIndex = 6)
        assertNotNull(added)
        val id = added!!.instanceId

        repo.triggerWorldDragonCommand(id, "ROAR")
        val afterFirst = repo.state.value.worldInstances.first { it.instanceId == id }
        assertEquals("ROAR", afterFirst.dragonCommand)
        assertTrue(afterFirst.dragonCommandSeq > 0L)

        repo.triggerWorldDragonCommand(id, "DIVE")
        val afterDive = repo.state.value.worldInstances.first { it.instanceId == id }
        assertEquals("DIVE", afterDive.dragonCommand)
        assertEquals(afterFirst.dragonCommandSeq + 1L, afterDive.dragonCommandSeq)

        repo.triggerWorldDragonCommand(id, "WALK")
        repo.triggerWorldDragonCommand(id, "TOGGLE_LAND_TAKEOFF")
        repo.reload()
        val afterReload = repo.state.value.worldInstances.first { it.instanceId == id }
        assertEquals("TOGGLE_LAND_TAKEOFF", afterReload.dragonCommand)
        assertEquals(afterFirst.dragonCommandSeq + 3L, afterReload.dragonCommandSeq)

        repo.removeWorldInstance(id)
    }
}
