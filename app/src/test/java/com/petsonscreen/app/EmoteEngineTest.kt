package com.petsonscreen.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.petsonscreen.app.emote.EasingCurve
import com.petsonscreen.app.emote.EmoteController
import com.petsonscreen.app.emote.EmoteParticleSystem
import com.petsonscreen.app.emote.EmoteRegistry
import com.petsonscreen.app.emote.EmoteSceneAnchor
import com.petsonscreen.app.emote.EmoteTimelineParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EmoteEngineTest {

    @Test
    fun `registry exposes all three flagship emotes exclusively for Sheru Bhai`() {
        val sheruEmotes = EmoteRegistry.emotesForPet(8)
        assertEquals(3, sheruEmotes.size)
        assertTrue(sheruEmotes.any { it.id == EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND })
        assertTrue(sheruEmotes.any { it.id == EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE })
        assertTrue(sheruEmotes.any { it.id == EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER && it.durationSec in 30..60 })
        assertTrue(EmoteRegistry.hasEmotes(8))
        assertFalse(EmoteRegistry.hasEmotes(1))
        assertFalse(EmoteRegistry.hasEmotes(9))
    }

    @Test
    fun `all bundled emote timelines parse and every referenced frame exists in assets`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val emotes = EmoteRegistry.emotesForPet(8)

        emotes.forEach { catalogEntry ->
            val json = context.assets
                .open("emotes/${catalogEntry.id}/timeline.json")
                .bufferedReader()
                .use { it.readText() }
            val def = EmoteTimelineParser.parse(json)

            assertEquals(catalogEntry.id, def.id)
            assertEquals(8, def.petId)
            assertTrue("Layers empty for ${def.id}", def.layers.isNotEmpty())
            assertTrue("Particle cues empty for ${def.id}", def.particleCues.isNotEmpty())
            assertTrue("Audio cues empty for ${def.id}", def.audioCues.isNotEmpty())
            assertTrue("Slow motion missing for ${def.id}", def.timeSegments.any { it.timeScale < 0.6f })

            def.layers.forEach { layer ->
                assertTrue("No frames in layer ${layer.id}", layer.frames.isNotEmpty())
                assertTrue("No keyframes in layer ${layer.id}", layer.keyframes.isNotEmpty())
                layer.frames.forEach { relPath ->
                    val fullPath = "emotes/${def.id}/$relPath"
                    context.assets.open(fullPath).use { stream ->
                        assertNotNull("Missing frame $fullPath", stream)
                        assertTrue("Empty frame $fullPath", stream.available() > 0)
                    }
                }
            }
        }
    }

    @Test
    fun `scene anchor picks sideDir away from occupied screen edge and flower shower renders cleanly`() {
        val leftAnchor = EmoteController.computeBestSceneAnchor(
            screenWidth = 1080f,
            screenHeight = 2400f,
            density = 3f,
            petX = 120f,
            petY = 1800f,
            petSpriteSizePx = 240f
        )
        assertEquals(1, leftAnchor.sideDir)

        val rightAnchor = EmoteController.computeBestSceneAnchor(
            screenWidth = 1080f,
            screenHeight = 2400f,
            density = 3f,
            petX = 760f,
            petY = 1800f,
            petSpriteSizePx = 240f
        )
        assertEquals(-1, rightAnchor.sideDir)

        for (curve in EasingCurve.entries) {
            assertEquals(0f, curve.evaluate(0f), 0.001f)
            assertEquals(1f, curve.evaluate(1f), 0.001f)
        }

        val context = ApplicationProvider.getApplicationContext<Context>()
        val supercarJson = context.assets
            .open("emotes/${EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER}/timeline.json")
            .bufferedReader()
            .use { it.readText() }
        val supercarDef = EmoteTimelineParser.parse(supercarJson)
        assertEquals(40000L, supercarDef.durationMs)
        assertEquals(1.0f, EmoteController.resolveTimeScale(supercarDef.timeSegments, 15000L), 0.01f)
        assertEquals(0.48f, EmoteController.resolveTimeScale(supercarDef.timeSegments, 36000L), 0.01f)

        val particles = EmoteParticleSystem()
        val bmp = Bitmap.createBitmap(320, 320, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val anchor = EmoteSceneAnchor(1080f, 2400f, 3f, 540f, 2000f, 1, 240f)
        particles.step(supercarDef.particleCues, anchor, 16000L, 0.033f, 0.033f)
        particles.drawParticlesAtZ(canvas, 11, 3f)
        particles.drawParticlesAtZ(canvas, 12, 3f)
        bmp.recycle()
    }

    @Test
    fun `all three emotes enforce parent-locked sync, forward panther walk, full-body lounge, and no dance ending`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        EmoteRegistry.emotesForPet(8).forEach { entry ->
            val raw = context.assets.open("emotes/${entry.id}/timeline.json")
                .bufferedReader().use { it.readText() }
            val def = EmoteTimelineParser.parse(raw)
            val byId = def.layers.associateBy { it.id }

            def.layers.forEach { layer ->
                assertFalse(
                    "Removed awkward dance frame still used in ${def.id}/${layer.id}",
                    layer.frames.any { it.contains("sheru_victory_") }
                )
                layer.parentLayerId?.let { parentId ->
                    val parent = byId[parentId]
                    assertNotNull("Missing parent layer $parentId for ${def.id}/${layer.id}", parent)
                    assertTrue(
                        "Parent $parentId must cover child ${layer.id} timeframe in ${def.id}",
                        parent!!.startMs <= layer.startMs && parent.endMs >= layer.endMs
                    )
                }
            }
        }

        val billionaire = EmoteTimelineParser.parse(
            context.assets.open("emotes/${EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND}/timeline.json")
                .bufferedReader().use { it.readText() }
        )
        val pantherWalk = billionaire.layers.first { it.id == "panther_assistant_walk" }
        assertTrue("Panther walk must flipX=true to walk forward", pantherWalk.keyframes.all { it.flipX })
        val crown = billionaire.layers.first { it.id == "golden_ceremonial_accessory" }
        assertEquals("sheru_victory_pose", crown.parentLayerId)

        val inferno = EmoteTimelineParser.parse(
            context.assets.open("emotes/${EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE}/timeline.json")
                .bufferedReader().use { it.readText() }
        )
        assertEquals("stallion_ride_round1", inferno.layers.first { it.id == "sheru_ride_round1" }.parentLayerId)
        assertEquals("stallion_rear_turn_r1", inferno.layers.first { it.id == "sheru_rider_salute_r1" }.parentLayerId)
        assertEquals("stallion_ride_round2", inferno.layers.first { it.id == "sheru_ride_round2" }.parentLayerId)
        assertEquals("stallion_center_charge", inferno.layers.first { it.id == "sheru_center_charge" }.parentLayerId)

        val supercar = EmoteTimelineParser.parse(
            context.assets.open("emotes/${EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER}/timeline.json")
                .bufferedReader().use { it.readText() }
        )
        val lounge = supercar.layers.first { it.id == "sheru_hood_lounge" }
        assertEquals("supercar_hero_parked", lounge.parentLayerId)
        assertTrue("Hood lounge must use wide full-body aspect", lounge.widthDp > lounge.heightDp * 1.5f)
        context.assets.open("emotes/${EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER}/${lounge.frames.first()}").use { s ->
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeStream(s, null, opts)
            assertTrue("Lounge sprite must be wide full-body canvas", opts.outWidth > opts.outHeight * 1.5f)
        }
    }
}
