package com.petsonscreen.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.petsonscreen.app.ui.theme.PetColors
import org.junit.Assert.assertTrue
import org.junit.Test

class PetButtonContrastTest {
    private fun contrast(a: Color, b: Color): Float {
        val first = a.luminance()
        val second = b.luminance()
        return (maxOf(first, second) + 0.05f) / (minOf(first, second) + 0.05f)
    }

    @Test
    fun primaryAndFeaturedTextMeetNormalTextContrast() {
        assertTrue(contrast(Color.White, PetColors.ObsidianInk) >= 4.5f)
        assertTrue(contrast(PetColors.ObsidianInk, PetColors.GoldAction) >= 4.5f)
    }

    @Test
    fun goldAndDestructiveActionsRemainLegibleOnLightSurfaces() {
        assertTrue(contrast(PetColors.GoldInk, PetColors.CardSurface) >= 4.5f)
        assertTrue(contrast(PetColors.GoldInk, PetColors.ChampagneTint) >= 4.5f)
        assertTrue(contrast(PetColors.DestructiveRed, PetColors.DestructiveTint) >= 4.5f)
    }

    @Test
    fun controlBoundariesHaveVisibleContrast() {
        assertTrue(contrast(PetColors.ControlBorder, PetColors.CardSurface) >= 3f)
        assertTrue(contrast(PetColors.ControlBorder, PetColors.CanvasBackground) >= 3f)
    }
}
