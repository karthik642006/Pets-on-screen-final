package com.petsonscreen.app

import android.util.DisplayMetrics
import com.petsonscreen.app.model.PetScale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PetScaleTest {

    @Test
    fun `clampMm restricts range to 1mm through 150mm`() {
        assertEquals(1f, PetScale.clampMm(0f), 0.001f)
        assertEquals(1f, PetScale.clampMm(-25f), 0.001f)
        assertEquals(22f, PetScale.clampMm(22f), 0.001f)
        assertEquals(150f, PetScale.clampMm(200f), 0.001f)
    }

    @Test
    fun `formatSize renders millimeters below 1cm and centimeters from 1cm to 15cm`() {
        assertEquals("1 mm", PetScale.formatSize(1f))
        assertEquals("5 mm", PetScale.formatSize(5f))
        assertEquals("9 mm", PetScale.formatSize(9f))
        assertEquals("1.0 cm", PetScale.formatSize(10f))
        assertEquals("2.2 cm", PetScale.formatSize(22f))
        assertEquals("10.0 cm", PetScale.formatSize(100f))
        assertEquals("15.0 cm", PetScale.formatSize(150f))
    }

    @Test
    fun `sliderToMm and mmToSlider round trip across fine and macro ranges`() {
        assertEquals(1f, PetScale.sliderToMm(0f), 0.001f)
        assertEquals(10f, PetScale.sliderToMm(0.25f), 0.001f)
        assertEquals(150f, PetScale.sliderToMm(1f), 0.001f)

        val samples = listOf(1f, 2f, 5f, 9f, 10f, 15f, 22f, 50f, 100f, 125f, 150f)
        samples.forEach { mm ->
            val pos = PetScale.mmToSlider(mm)
            assertTrue("Slider pos out of [0,1] for $mm: $pos", pos in 0f..1f)
            assertEquals("Round trip failed for $mm mm", mm, PetScale.sliderToMm(pos), 0.5f)
        }
    }

    @Test
    fun `mmToPx uses xdpi accurately and falls back safely when xdpi is unset`() {
        val realMetrics = DisplayMetrics().apply {
            xdpi = 400f
            density = 2.5f
        }
        val expected10mm = 10f * 400f / 25.4f
        assertEquals(expected10mm, PetScale.mmToPx(10f, realMetrics), 0.5f)
        assertEquals(expected10mm * 15f, PetScale.mmToPx(150f, realMetrics), 1f)

        val tiny = PetScale.mmToPx(1f, realMetrics)
        assertTrue("1 mm should remain visible (>= 3 px), was $tiny", tiny >= 3f)

        val fallbackMetrics = DisplayMetrics().apply {
            xdpi = 0f
            density = 2.5f
        }
        val expectedFallback = 10f * (2.5f * 160f / 25.4f)
        assertEquals(expectedFallback, PetScale.mmToPx(10f, fallbackMetrics), 0.5f)
    }
}
