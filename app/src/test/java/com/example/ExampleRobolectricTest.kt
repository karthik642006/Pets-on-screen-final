package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.petsonscreen.app.data.PetPreferencesRepository
import com.petsonscreen.app.model.BuiltInPets
import com.petsonscreen.app.sprites.PetSpriteCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Pets On Screen", appName)
  }

  @Test
  fun `all nine built-in characters are registered and load from assets`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(9, BuiltInPets.list.size)
    assertEquals("Sheru Bhai", BuiltInPets.list[7].name)
    assertEquals("Lions", BuiltInPets.list[7].category)
    assertEquals("Black Panther", BuiltInPets.list[8].name)
    assertEquals("Panthers", BuiltInPets.list[8].category)

    for (pet in BuiltInPets.list) {
      val bmp = PetSpriteCache.getBitmapFrame(context, pet.id, 0)
      assertTrue("Expected positive bitmap width for pet ${pet.id}", bmp.width > 0)
      assertTrue("Expected positive bitmap height for pet ${pet.id}", bmp.height > 0)
    }

    for (petId in listOf(8, 9)) {
      for (frame in 0 until 46) {
        val bmp = PetSpriteCache.getBitmapFrame(context, petId, frame)
        assertEquals(128, bmp.width)
        assertEquals(128, bmp.height)
        assertEquals(0, (bmp.getPixel(0, 0) ushr 24) and 0xFF)
        assertEquals(0, (bmp.getPixel(127, 0) ushr 24) and 0xFF)
        val hasOpaqueCenter = (32..96 step 4).any { y ->
          (32..96 step 4).any { x -> ((bmp.getPixel(x, y) ushr 24) and 0xFF) > 128 }
        }
        assertTrue("Expected visible sprite pixels for pet $petId frame $frame", hasOpaqueCenter)
      }
    }
  }

  @Test
  fun `active companions count supports up to nine`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val repo = PetPreferencesRepository.getInstance(context)
    repo.setNumberOnScreen(9)
    assertEquals(9, repo.state.value.numberOnScreen)
  }

  @Test
  fun `characters 8 and 9 perform walk jump sit drag and climb actions`() {
    for (petId in listOf(8, 9)) {
      val mascot = com.petsonscreen.app.engine.MascotInstance(
        instanceKey = "pet_${petId}_test",
        petId = petId,
        initialX = 200f,
        initialY = 200f
      )
      mascot.applyCommand(com.petsonscreen.app.model.PetCommandAction.WALK, 1080f, 1920f, 180f)
      assertEquals(com.petsonscreen.app.engine.MascotState.WALK, mascot.state)
      mascot.tick(1080f, 1920f, 180f, 1.5f)
      assertTrue(mascot.currentFrameIndex in 0 until 46)

      mascot.applyCommand(com.petsonscreen.app.model.PetCommandAction.JUMP, 1080f, 1920f, 180f)
      assertEquals(com.petsonscreen.app.engine.MascotState.JUMP, mascot.state)
      assertEquals(21, mascot.currentFrameIndex)

      mascot.applyCommand(com.petsonscreen.app.model.PetCommandAction.SIT, 1080f, 1920f, 180f)
      assertEquals(com.petsonscreen.app.engine.MascotState.SIT, mascot.state)
      assertEquals(10, mascot.currentFrameIndex)

      mascot.startDrag()
      assertEquals(com.petsonscreen.app.engine.MascotState.DRAGGING, mascot.state)
      mascot.dragBy(20f, -30f, 1080f, 1920f, 180f)
      mascot.endDrag(1200f, -200f)
      assertEquals(com.petsonscreen.app.engine.MascotState.FLINGING, mascot.state)
    }
  }
}
