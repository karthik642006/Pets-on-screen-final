package com.petsonscreen.app

import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.PetAppPreferences
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.sprites.DragonRigCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorldComponentTest {

    @Test
    fun worldRegistry_containsAllTenComponentsAndValidAssetPaths() {
        val ids = WorldRegistry.components.map { it.id }
        assertEquals(
            listOf(
                WorldRegistry.ID_CLOUDS,
                WorldRegistry.ID_BUTTERFLIES,
                WorldRegistry.ID_BIRDS,
                WorldRegistry.ID_STARS,
                WorldRegistry.ID_SUN,
                WorldRegistry.ID_MOON,
                WorldRegistry.ID_TREES,
                WorldRegistry.ID_WATERFALLS,
                WorldRegistry.ID_CHARACTERS,
                WorldRegistry.ID_DRAGONS
            ),
            ids
        )

        val assetsDir = File("src/main/assets")
        if (assetsDir.exists()) {
            WorldRegistry.components.forEach { def ->
                for (i in 0 until def.variantCount) {
                    val path = WorldRegistry.assetPath(def.id, i)
                    assertTrue("Missing asset: $path", File(assetsDir, path).exists())
                }
            }
            val birdsDef = WorldRegistry.findComponent(WorldRegistry.ID_BIRDS)!!
            for (v in 0 until birdsDef.variantCount) {
                for (f in 0 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
                    val framePath = WorldRegistry.birdFrameAssetPath(v, f)
                    assertTrue("Missing bird animation frame: $framePath", File(assetsDir, framePath).exists())
                }
            }
            val sheetsDir = File(assetsDir, DragonRigCache.SHEETS_FOLDER)
            assertTrue("Missing dragon_sheet_meta.json", File(sheetsDir, DragonRigCache.META_FILENAME).exists())
            val dragonsDef = WorldRegistry.findComponent(WorldRegistry.ID_DRAGONS)!!
            for (v in 0 until dragonsDef.variantCount) {
                val sheetPath = DragonRigCache.sheetAssetPath(v)
                assertTrue("Missing dragon sprite sheet: $sheetPath", File(assetsDir, sheetPath).exists())
            }
        }
    }

    @Test
    fun duplicateInstance_createsDistinctCopyWithShiftedAnchor() {
        val firstSun = WorldRegistry.createInstance(WorldRegistry.ID_SUN, emptyList())
        assertNotNull(firstSun)
        val duplicateSun = WorldRegistry.duplicateInstance(firstSun!!, listOf(firstSun))

        assertEquals(WorldRegistry.ID_SUN, duplicateSun.componentId)
        assertNotEquals(firstSun.instanceId, duplicateSun.instanceId)
        assertTrue(duplicateSun.xFrac in 0f..1f)
        assertTrue(duplicateSun.yFrac in 0f..1f)

        val firstCloud = WorldRegistry.createInstance(WorldRegistry.ID_CLOUDS, listOf(firstSun, duplicateSun), preferredVariant = 4)
        assertNotNull(firstCloud)
        assertEquals(4, firstCloud!!.variantIndex)
        val secondCloud = WorldRegistry.duplicateInstance(firstCloud, listOf(firstSun, duplicateSun, firstCloud))
        assertEquals(4, secondCloud.variantIndex)
        assertNotEquals(firstCloud.instanceId, secondCloud.instanceId)

        val prefs = PetAppPreferences(worldInstances = listOf(firstSun, duplicateSun, firstCloud, secondCloud))
        assertEquals(4, prefs.activeWorldCount)
    }

    @Test
    fun worldMotion_ticksAndDragsWithinPlaygroundBounds() {
        val stageW = 1080f
        val stageH = 1920f
        WorldRegistry.components.forEachIndexed { idx, def ->
            val cfg = WorldRegistry.createInstance(def.id, emptyList())!!
            val itemPx = WorldInstance.resolveItemSizePx(120f, cfg.scaleMultiplier, stageW, stageH)
            val inst = WorldInstance(cfg, stageW, stageH, itemPx, idx)

            repeat(120) {
                inst.tick(stageW, stageH, itemPx, speed = 2.0f)
                assertTrue(inst.x >= 0f && inst.x <= stageW - itemPx + 0.01f)
                assertTrue(inst.y >= 0f && inst.y <= stageH - itemPx + 0.01f)
                assertTrue(inst.alpha in 0f..1f)
            }

            inst.startDrag()
            inst.dragBy(5000f, 5000f, stageW, stageH, itemPx)
            assertEquals(stageW - itemPx, inst.x, 0.5f)
            assertEquals(stageH - itemPx, inst.y, 0.5f)
            inst.endDrag()
        }
    }

    @Test
    fun worldScaling_clampsAdjustsFormatsAndPreservesOnDuplicate() {
        assertEquals(WorldRegistry.MIN_SCALE_MULTIPLIER, WorldRegistry.clampScale(0.05f), 0.001f)
        assertEquals(WorldRegistry.MAX_SCALE_MULTIPLIER, WorldRegistry.clampScale(9.0f), 0.001f)

        val defaultButterflies = WorldRegistry.findComponent(WorldRegistry.ID_BUTTERFLIES)!!.defaultScaleMultiplier
        assertEquals("100%", WorldRegistry.formatScalePercent(WorldRegistry.ID_BUTTERFLIES, defaultButterflies))

        val enlarged = WorldRegistry.adjustScale(1.0f, WorldRegistry.SCALE_STEP_MULTIPLIER)
        val reduced = WorldRegistry.adjustScale(1.0f, -WorldRegistry.SCALE_STEP_MULTIPLIER)
        assertTrue(enlarged > 1.0f)
        assertTrue(reduced < 1.0f)

        val baseSize = 140f
        val smallerPx = WorldInstance.resolveItemSizePx(baseSize, reduced, 1080f, 1920f)
        val largerPx = WorldInstance.resolveItemSizePx(baseSize, enlarged, 1080f, 1920f)
        assertTrue(smallerPx < baseSize)
        assertTrue(largerPx > smallerPx)

        val customSun = WorldRegistry.createInstance(
            WorldRegistry.ID_SUN,
            emptyList(),
            preferredScale = 2.4f
        )!!
        assertEquals(2.4f, customSun.scaleMultiplier, 0.001f)
        val duplicatedSun = WorldRegistry.duplicateInstance(customSun, listOf(customSun))
        assertEquals(2.4f, duplicatedSun.scaleMultiplier, 0.001f)
    }

    @Test
    fun livingTree_growsSlowly_catchesFruitsAndRespectsStopAndHold() {
        val treeDef = WorldRegistry.findComponent(WorldRegistry.ID_TREES)!!
        assertEquals(8, treeDef.variantCount)
        for (v in 0 until treeDef.variantCount) {
            val theme = WorldRegistry.treeTheme(v)
            assertTrue(theme.fishColors.size >= 4)
            assertTrue(theme.leafColors.isNotEmpty())
        }

        val cfg = WorldRegistry.createInstance(WorldRegistry.ID_TREES, emptyList(), preferredVariant = 0)!!
        assertEquals(WorldRegistry.TREE_INITIAL_GROWTH, cfg.growthProgress, 0.001f)

        val stageW = 1080f
        val stageH = 1920f
        val itemPx = WorldInstance.resolveItemSizePx(120f, cfg.scaleMultiplier, stageW, stageH)
        val tree = WorldInstance(cfg, stageW, stageH, itemPx, 0)
        val eco = tree.treeEcosystem
        assertNotNull(eco)
        assertEquals(5, eco!!.fishes.size)

        // When stopped, nothing grows or spawns
        tree.isStopped = true
        repeat(60) {
            tree.tick(stageW, stageH, itemPx, speed = 2.0f)
        }
        assertEquals(WorldRegistry.TREE_INITIAL_GROWTH, tree.growthProgress, 0.001f)
        assertEquals(0f, eco.elapsedSec, 0.001f)
        assertTrue(eco.leaves.isEmpty())

        // When held, tree pauses growth while leaves & fishes still play
        tree.isStopped = false
        tree.isHeld = true
        repeat(60) {
            tree.tick(stageW, stageH, itemPx, speed = 2.0f)
        }
        assertEquals(WorldRegistry.TREE_INITIAL_GROWTH, tree.growthProgress, 0.001f)
        assertTrue(eco.elapsedSec > 0f)
        assertTrue(eco.leaves.isNotEmpty())

        // When active & unheld, tree grows slowly and fishes catch falling fruits
        tree.isHeld = false
        repeat(650) {
            tree.tick(stageW, stageH, itemPx, speed = 2.5f)
        }
        assertTrue(tree.growthProgress > WorldRegistry.TREE_INITIAL_GROWTH + 0.15f)
        assertTrue(eco.totalFruitsCaught > 0)
    }

    @Test
    fun birds_animateMultiFrameWings_orientTowardsFlightAndRespectHoldAndStop() {
        val birdsDef = WorldRegistry.findComponent(WorldRegistry.ID_BIRDS)!!
        assertEquals(21, birdsDef.variantCount)
        assertEquals(21, birdsDef.variantNames.size)

        // Verify distinct per-character wingbeat cadences across birds
        val wrenFps = WorldRegistry.birdFlapFps(9)
        val peacockFps = WorldRegistry.birdFlapFps(19)
        assertTrue("Expected smaller wren to flap faster than peacock", wrenFps > peacockFps)

        val birdCfg = WorldRegistry.createInstance(WorldRegistry.ID_BIRDS, emptyList(), preferredVariant = 14)!!
        assertEquals(14, birdCfg.variantIndex)

        val stageW = 1080f
        val stageH = 1920f
        val itemPx = WorldInstance.resolveItemSizePx(120f, birdCfg.scaleMultiplier, stageW, stageH)
        val bird = WorldInstance(birdCfg, stageW, stageH, itemPx, 0)
        assertTrue(bird.facesRightByDefault)

        // Unheld bird cycles smoothly through actual 0..7 wing-flap PNG frames without static scaling
        val seenFrames = mutableSetOf<Int>()
        var minRot = Float.MAX_VALUE
        var maxRot = Float.MIN_VALUE
        repeat(240) {
            bird.tick(stageW, stageH, itemPx, speed = 1.6f)
            assertTrue(bird.x in 0f..(stageW - itemPx + 0.01f))
            assertTrue(bird.y in 0f..(stageH - itemPx + 0.01f))
            assertEquals(!bird.facingRight, bird.shouldFlipHorizontal)
            assertEquals(1.0f, bird.scaleXFactor, 0.001f)
            assertEquals(1.0f, bird.scaleYFactor, 0.001f)
            seenFrames.add(bird.birdFrameIndex)
            minRot = minOf(minRot, bird.rotationDeg)
            maxRot = maxOf(maxRot, bird.rotationDeg)
        }
        assertTrue("Expected full multi-frame wing cycle (seen $seenFrames)", seenFrames.size >= 7)
        assertTrue("Expected trajectory pitch banking", maxRot - minRot > 2.0f)

        // When held, position stays anchored while wing frames continue hovering loop
        val heldX = bird.x
        val heldY = bird.y
        bird.isHeld = true
        val heldFrames = mutableSetOf<Int>()
        repeat(45) {
            bird.tick(stageW, stageH, itemPx, speed = 1.6f)
            heldFrames.add(bird.birdFrameIndex)
        }
        assertEquals(heldX, bird.x, 0.01f)
        assertEquals(heldY, bird.y, 0.01f)
        assertTrue("Expected continuous hover flapping while held", heldFrames.size >= 5)

        // When stopped, frame & coordinates freeze cleanly
        bird.isHeld = false
        bird.isStopped = true
        val stoppedFrame = bird.birdFrameIndex
        val stoppedX = bird.x
        val stoppedY = bird.y
        repeat(25) {
            bird.tick(stageW, stageH, itemPx, speed = 2.0f)
        }
        assertEquals(stoppedFrame, bird.birdFrameIndex)
        assertEquals(stoppedX, bird.x, 0.001f)
        assertEquals(stoppedY, bird.y, 0.001f)

        // Duplicating creates a distinct bird copy with preserved size
        val dup = WorldRegistry.duplicateInstance(birdCfg, listOf(birdCfg))
        assertEquals(WorldRegistry.ID_BIRDS, dup.componentId)
        assertNotEquals(birdCfg.instanceId, dup.instanceId)
        assertEquals(birdCfg.scaleMultiplier, dup.scaleMultiplier, 0.001f)
    }

    @Test
    fun waterfall_flowsContinuously_respectsStopAndHold_andDuplicatesCleanly() {
        val wfDef = WorldRegistry.findComponent(WorldRegistry.ID_WATERFALLS)!!
        assertEquals(10, wfDef.variantCount)
        assertEquals(10, wfDef.variantNames.size)

        val wfCfg = WorldRegistry.createInstance(WorldRegistry.ID_WATERFALLS, emptyList(), preferredVariant = 3)!!
        assertEquals(3, wfCfg.variantIndex)

        val stageW = 1080f
        val stageH = 1920f
        val itemPx = WorldInstance.resolveItemSizePx(120f, wfCfg.scaleMultiplier, stageW, stageH)
        val wf = WorldInstance(wfCfg, stageW, stageH, itemPx, 0)
        val state = wf.waterfallState
        assertNotNull(state)
        assertTrue(state!!.streaks.isNotEmpty())
        assertTrue(state.droplets.isNotEmpty())
        assertTrue(state.mistPuffs.isNotEmpty())

        // Stopped waterfall freezes elapsed flow time cleanly
        wf.isStopped = true
        repeat(30) {
            wf.tick(stageW, stageH, itemPx, speed = 2.0f)
        }
        assertEquals(0f, state.elapsedSec, 0.001f)

        // Held waterfall stays anchored in place while water flow, droplets, mist & ripples keep running
        wf.isStopped = false
        wf.isHeld = true
        val heldY = wf.y
        repeat(60) {
            wf.tick(stageW, stageH, itemPx, speed = 2.0f)
        }
        assertEquals(heldY, wf.y, 0.01f)
        assertTrue(state.elapsedSec > 0.5f)
        assertTrue(state.ripples.isNotEmpty())

        // Duplicating creates a second distinct waterfall with same style & size
        val dup = WorldRegistry.duplicateInstance(wfCfg, listOf(wfCfg))
        assertEquals(WorldRegistry.ID_WATERFALLS, dup.componentId)
        assertNotEquals(wfCfg.instanceId, dup.instanceId)
        assertEquals(wfCfg.variantIndex, dup.variantIndex)
    }

    @Test
    fun characters_haveUniqueStylesAndTriggerSignatureActions() {
        val charDef = WorldRegistry.findComponent(WorldRegistry.ID_CHARACTERS)!!
        assertEquals(10, charDef.variantCount)
        assertEquals(10, charDef.variantNames.size)

        val styles = (0 until charDef.variantCount).map { WorldRegistry.characterSpec(it).style }.toSet()
        val actionLabels = (0 until charDef.variantCount).map { WorldRegistry.characterSpec(it).actionLabel }.toSet()
        assertEquals(10, styles.size)
        assertEquals(10, actionLabels.size)

        val stageW = 1080f
        val stageH = 1920f

        for (variant in 0 until charDef.variantCount) {
            val cfg = WorldRegistry.createInstance(WorldRegistry.ID_CHARACTERS, emptyList(), preferredVariant = variant)!!
            val itemPx = WorldInstance.resolveItemSizePx(120f, cfg.scaleMultiplier, stageW, stageH)
            val inst = WorldInstance(cfg, stageW, stageH, itemPx, variant)
            val state = inst.characterState
            assertNotNull(state)
            assertEquals(WorldRegistry.characterSpec(variant).style, state!!.spec.style)

            state.triggerSignatureAction()
            assertTrue(state.actionActive)
            repeat(45) {
                inst.tick(stageW, stageH, itemPx, speed = 1.6f)
                assertTrue(inst.x in 0f..(stageW - itemPx + 0.01f))
                assertTrue(inst.y in 0f..(stageH - itemPx + 0.01f))
            }
            assertTrue("Expected particles or rings for variant $variant", state.particles.isNotEmpty() || state.rings.isNotEmpty())
        }

        // Held character stays anchored while performing signature action; stopped freezes it
        val cfg = WorldRegistry.createInstance(WorldRegistry.ID_CHARACTERS, emptyList(), preferredVariant = 8)!!
        val itemPx = WorldInstance.resolveItemSizePx(120f, cfg.scaleMultiplier, stageW, stageH)
        val ch = WorldInstance(cfg, stageW, stageH, itemPx, 0)
        ch.isHeld = true
        val heldX = ch.x
        val heldY = ch.y
        ch.characterState!!.triggerSignatureAction()
        repeat(30) {
            ch.tick(stageW, stageH, itemPx, speed = 1.6f)
        }
        assertEquals(heldX, ch.x, 0.01f)
        assertEquals(heldY, ch.y, 0.01f)
        assertTrue(ch.characterState!!.particles.isNotEmpty() || ch.characterState!!.rings.isNotEmpty())

        ch.isStopped = true
        val frozenElapsed = ch.characterState!!.elapsedSec
        repeat(20) {
            ch.tick(stageW, stageH, itemPx, speed = 2.0f)
        }
        assertEquals(frozenElapsed, ch.characterState!!.elapsedSec, 0.001f)
    }
}
