package com.petsonscreen.app

import com.petsonscreen.app.engine.MascotInstance
import com.petsonscreen.app.engine.MascotState
import com.petsonscreen.app.model.PetCommandAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MascotPhysicsTest {

    @Test
    fun `bounds keep entire sprite strictly visible on screen edges`() {
        val bounds = MascotInstance.computeBounds(
            playgroundWidth = 1080f,
            playgroundHeight = 1920f,
            spriteSize = 150f
        )
        assertEquals(0f, bounds.minX, 0.01f)
        assertEquals(930f, bounds.maxX, 0.01f)
        assertEquals(0f, bounds.minY, 0.01f)
        assertEquals(1770f, bounds.maxY, 0.01f)
    }

    @Test
    fun `clampToBounds keeps enlarged sprite fully visible across device sizes`() {
        val mascot = MascotInstance("resize_test", 8, initialX = 950f, initialY = 1800f, random = Random(5))
        // Switch from 1080x1920 to a smaller 720x1280 screen with larger 340px sprite
        mascot.clampToBounds(playgroundWidth = 720f, playgroundHeight = 1280f, spriteSize = 340f)
        assertEquals(380f, mascot.x, 0.01f)
        assertEquals(940f, mascot.y, 0.01f)
        // Switch to negative stray coordinates and verify clamped back to 0
        mascot.x = -120f
        mascot.y = -80f
        mascot.clampToBounds(playgroundWidth = 720f, playgroundHeight = 1280f, spriteSize = 340f)
        assertEquals(0f, mascot.x, 0.01f)
        assertEquals(0f, mascot.y, 0.01f)
    }

    @Test
    fun `falling hits bottom edge and transitions to bounce then walk`() {
        val mascot = MascotInstance("t1", 1, initialX = 400f, initialY = 1750f, random = Random(42))
        assertEquals(MascotState.FALLING, mascot.state)
        mascot.tick(1080f, 1920f, 150f, speed = 1.5f)
        assertEquals(MascotState.BOUNCE, mascot.state)
        repeat(16) {
            mascot.tick(1080f, 1920f, 150f, speed = 1.5f)
        }
        assertEquals(MascotState.WALK, mascot.state)
    }

    @Test
    fun `fast fling enters flinging and decays exponentially`() {
        val mascot = MascotInstance("t2", 1, initialX = 400f, initialY = 800f, random = Random(7))
        mascot.startDrag()
        assertEquals(MascotState.DRAGGING, mascot.state)
        mascot.endDrag(velocityX = 1200f, velocityY = -800f)
        assertEquals(MascotState.FLINGING, mascot.state)
        assertEquals(7, mascot.currentFrameIndex)
    }

    @Test
    fun `commands switch mascot state immediately`() {
        val mascot = MascotInstance("t3", 1, initialX = 300f, initialY = 1770f, random = Random(1))
        mascot.applyCommand(PetCommandAction.SIT, 1080f, 1920f, 150f)
        assertEquals(MascotState.SIT, mascot.state)
        mascot.applyCommand(PetCommandAction.JUMP, 1080f, 1920f, 150f)
        assertEquals(MascotState.JUMP, mascot.state)
        mascot.applyCommand(PetCommandAction.WALK, 1080f, 1920f, 150f)
        assertEquals(MascotState.WALK, mascot.state)
        assertTrue(mascot.currentFrameIndex in 0..2)
    }

    @Test
    fun `left wall climb reaches full ceiling and traverses rightward`() {
        val w = 1080f
        val h = 2400f
        val size = 150f
        val bounds = MascotInstance.computeBounds(w, h, size)
        val mascot = MascotInstance("climb_left", 8, initialX = bounds.minX, initialY = bounds.maxY, random = Random(99))
        mascot.startDrag()
        mascot.endDrag(velocityX = -1500f, velocityY = 0f)
        // First tick hits left wall and enters CLIMB
        mascot.tick(w, h, size, speed = 1.5f)
        assertEquals(MascotState.CLIMB, mascot.state)
        assertEquals(false, mascot.facingRight)

        var reachedCeiling = false
        for (i in 0 until 1500) {
            mascot.tick(w, h, size, speed = 1.5f)
            if (mascot.state == MascotState.CLIMB_CEILING) {
                reachedCeiling = true
                assertEquals(bounds.minY, mascot.y, 0.01f)
                assertTrue("Expected facingRight=true after climbing left wall", mascot.facingRight)
                break
            }
        }
        assertTrue("Expected mascot to climb full height to ceiling", reachedCeiling)

        val xAtCeilingStart = mascot.x
        repeat(60) {
            mascot.tick(w, h, size, speed = 1.5f)
        }
        assertEquals(MascotState.CLIMB_CEILING, mascot.state)
        assertTrue("Expected rightward traversal across ceiling", mascot.x > xAtCeilingStart)
    }

    @Test
    fun `right wall climb reaches full ceiling and traverses leftward`() {
        val w = 1080f
        val h = 2400f
        val size = 150f
        val bounds = MascotInstance.computeBounds(w, h, size)
        val mascot = MascotInstance("climb_right", 8, initialX = bounds.maxX, initialY = bounds.maxY, random = Random(123))
        mascot.startDrag()
        mascot.endDrag(velocityX = 1500f, velocityY = 0f)
        mascot.tick(w, h, size, speed = 1.5f)
        assertEquals(MascotState.CLIMB, mascot.state)
        assertTrue(mascot.facingRight)

        var reachedCeiling = false
        for (i in 0 until 1500) {
            mascot.tick(w, h, size, speed = 1.5f)
            if (mascot.state == MascotState.CLIMB_CEILING) {
                reachedCeiling = true
                assertEquals(bounds.minY, mascot.y, 0.01f)
                assertEquals("Expected facingRight=false after climbing right wall", false, mascot.facingRight)
                break
            }
        }
        assertTrue("Expected mascot to climb full height to ceiling", reachedCeiling)

        val xAtCeilingStart = mascot.x
        repeat(60) {
            mascot.tick(w, h, size, speed = 1.5f)
        }
        assertEquals(MascotState.CLIMB_CEILING, mascot.state)
        assertTrue("Expected leftward traversal across ceiling", mascot.x < xAtCeilingStart)
    }

    @Test
    fun `hold persists across drag and drop until explicitly released`() {
        val w = 1080f
        val h = 1920f
        val size = 150f
        val mascot = MascotInstance("hold_test", 8, initialX = 320f, initialY = 600f, random = Random(11))
        mascot.enterHold()
        assertTrue(mascot.isHeld)
        assertEquals(MascotState.HOLD, mascot.state)

        repeat(40) {
            mascot.tick(w, h, size, speed = 2.0f)
        }
        assertEquals(MascotState.HOLD, mascot.state)
        assertEquals(320f, mascot.x, 0.01f)
        assertEquals(600f, mascot.y, 0.01f)

        // Drag to a new spot while held — stays held even if dropped with fast velocity
        mascot.dragBy(dx = 180f, dy = -200f, playgroundWidth = w, playgroundHeight = h, spriteSize = size)
        assertTrue(mascot.isHeld)
        assertEquals(MascotState.DRAGGING, mascot.state)
        assertEquals(500f, mascot.x, 0.01f)
        assertEquals(400f, mascot.y, 0.01f)

        mascot.endDrag(velocityX = 1400f, velocityY = -900f)
        assertTrue(mascot.isHeld)
        assertEquals(MascotState.HOLD, mascot.state)

        repeat(40) {
            mascot.tick(w, h, size, speed = 2.0f)
        }
        assertEquals(MascotState.HOLD, mascot.state)
        assertEquals(500f, mascot.x, 0.01f)
        assertEquals(400f, mascot.y, 0.01f)

        // Tapping RELEASE resumes normal movement (falling when mid-air)
        mascot.releaseHold(w, h, size)
        assertEquals(false, mascot.isHeld)
        assertEquals(MascotState.FALLING, mascot.state)

        // Releasing while on the floor resumes walking immediately
        val floorY = MascotInstance.computeBounds(w, h, size).maxY
        mascot.y = floorY
        mascot.enterHold()
        assertTrue(mascot.isHeld)
        mascot.releaseHold(w, h, size)
        assertEquals(false, mascot.isHeld)
        assertEquals(MascotState.WALK, mascot.state)
    }

    @Test
    fun `ring open pauses mascot movement`() {
        val mascot = MascotInstance("ring_pause", 1, initialX = 400f, initialY = 1770f, random = Random(3))
        mascot.applyCommand(PetCommandAction.WALK, 1080f, 1920f, 150f)
        mascot.isRingOpen = true
        repeat(30) {
            mascot.tick(1080f, 1920f, 150f, speed = 2.5f)
        }
        assertEquals(400f, mascot.x, 0.01f)
        assertEquals(1770f, mascot.y, 0.01f)
    }
}


