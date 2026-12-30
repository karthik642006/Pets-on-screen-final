package com.petsonscreen.app

import com.petsonscreen.app.model.PetAppPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PetDisplaySelectionTest {

    @Test
    fun resolvedDisplayPetIds_returnsNullWhenEmpty() {
        val prefs = PetAppPreferences(
            slots = listOf(1, 3, 5, null, null, null, null, null, null),
            numberOnScreen = 2,
            selectedDisplayPetIds = emptyList()
        )
        assertNull(prefs.resolvedDisplayPetIds())
        assertEquals(2, prefs.activeDisplayCount())
    }

    @Test
    fun resolvedDisplayPetIds_returnsPinnedOrderWithoutDuplicates() {
        val prefs = PetAppPreferences(
            slots = listOf(1, 3, 5, 8, null, null, null, null, null),
            numberOnScreen = 1,
            selectedDisplayPetIds = listOf(8, 3, 8)
        )
        assertEquals(listOf(8, 3), prefs.resolvedDisplayPetIds())
        assertEquals(2, prefs.activeDisplayCount())
    }

    @Test
    fun resolvedDisplayPetIds_filtersOutRemovedSlots() {
        val prefs = PetAppPreferences(
            slots = listOf(1, 3, null, null, null, null, null, null, null),
            numberOnScreen = 2,
            selectedDisplayPetIds = listOf(8, 3, 5)
        )
        assertEquals(listOf(3), prefs.resolvedDisplayPetIds())
        assertEquals(1, prefs.activeDisplayCount())
    }

    @Test
    fun resolvedDisplayPetIds_fallsBackToRandomWhenAllSelectedAreRemoved() {
        val prefs = PetAppPreferences(
            slots = listOf(1, 3, 5, null, null, null, null, null, null),
            numberOnScreen = 2,
            selectedDisplayPetIds = listOf(8, 9)
        )
        assertNull(prefs.resolvedDisplayPetIds())
        assertEquals(2, prefs.activeDisplayCount())
    }
}
