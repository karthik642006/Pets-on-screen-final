package com.petsonscreen.app

import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.PetAppPreferences
import com.petsonscreen.app.model.WorldRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WorldComponentTest {

    @Test
    fun worldRegistry_containsAllFiveComponentsAndValidAssetPaths() {
        val ids = WorldRegistry.components.map { it.id }
        assertEquals(
            listOf(
                WorldRegistry.ID_CLOUDS,
                WorldRegistry.ID_BUTTERFLIES,
                WorldRegistry.ID_STARS,
                WorldRegistry.ID_SUN,
                WorldRegistry.ID_MOON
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
}
