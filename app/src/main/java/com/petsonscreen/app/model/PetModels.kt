package com.petsonscreen.app.model

import android.util.DisplayMetrics
import android.util.TypedValue
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Physical scale helper converting between millimeters (1 mm..150 mm / 15.0 cm)
 * and screen pixels using real display DPI, plus a smooth two-segment slider curve
 * so 1..10 mm stays easy to select precisely alongside 1.0..15.0 cm.
 */
object PetScale {
    const val MIN_SIZE_MM: Float = 1f
    const val MAX_SIZE_MM: Float = 150f // 15.0 cm
    const val DEFAULT_SIZE_MM: Float = 22f // 2.2 cm

    private const val FINE_SPLIT_POS = 0.25f
    private const val FINE_SPLIT_MM = 10f // 1.0 cm

    fun clampMm(mm: Float): Float = mm.coerceIn(MIN_SIZE_MM, MAX_SIZE_MM)

    fun mmToPx(mm: Float, displayMetrics: DisplayMetrics): Float {
        val clamped = clampMm(mm)
        val rawPx = if (displayMetrics.xdpi > 50f) {
            TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_MM, clamped, displayMetrics)
        } else {
            // Safe fallback if a virtual display reports bogus/zero xdpi
            clamped * (displayMetrics.density * 160f / 25.4f)
        }
        return rawPx.coerceAtLeast(3f)
    }

    /** Maps slider position [0f..1f] -> physical millimeters [1 mm..150 mm]. */
    fun sliderToMm(pos: Float): Float {
        val p = pos.coerceIn(0f, 1f)
        return if (p <= FINE_SPLIT_POS) {
            val t = p / FINE_SPLIT_POS
            (MIN_SIZE_MM + t * (FINE_SPLIT_MM - MIN_SIZE_MM)).roundToInt().toFloat()
        } else {
            val t = (p - FINE_SPLIT_POS) / (1f - FINE_SPLIT_POS)
            val rawMm = FINE_SPLIT_MM + t * (MAX_SIZE_MM - FINE_SPLIT_MM)
            // Snap to 1 mm increments between 10 mm and 150 mm (0.1 cm precision)
            rawMm.roundToInt().toFloat()
        }.coerceIn(MIN_SIZE_MM, MAX_SIZE_MM)
    }

    /** Maps physical millimeters [1 mm..150 mm] -> slider position [0f..1f]. */
    fun mmToSlider(mm: Float): Float {
        val c = clampMm(mm)
        return if (c <= FINE_SPLIT_MM) {
            ((c - MIN_SIZE_MM) / (FINE_SPLIT_MM - MIN_SIZE_MM)) * FINE_SPLIT_POS
        } else {
            FINE_SPLIT_POS + ((c - FINE_SPLIT_MM) / (MAX_SIZE_MM - FINE_SPLIT_MM)) * (1f - FINE_SPLIT_POS)
        }.coerceIn(0f, 1f)
    }

    fun formatSize(mm: Float): String {
        val c = clampMm(mm)
        return if (c < 10f) {
            "${c.roundToInt()} mm"
        } else {
            String.format(Locale.US, "%.1f cm", c / 10f)
        }
    }
}

data class PetItem(
    val id: Int,
    val name: String,
    val category: String,
    val isBuiltIn: Boolean = true
)

data class ConversationTurn(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val timestamp: Long
)

enum class PetCommandAction {
    WALK,
    JUMP,
    SIT,
    DANCE,
    MOVE_LEFT,
    MOVE_RIGHT,
    HOLD,
    RESUME,
    STOP,
    SLEEP,
    WAKE,
    SPECIAL_ACTION
}

data class TtsUtterance(
    val id: Long,
    val text: String,
    val localeTag: String = "en-US",
    val pitch: Float = 1.0f,
    val rate: Float = 1.0f
)

data class CommandEvent(
    val seq: Long,
    val action: PetCommandAction
)

data class EmoteTriggerEvent(
    val seq: Long,
    val emoteId: String,
    val targetPetId: Int = 8
)

data class PetAppPreferences(
    val onboarded: Boolean = false,
    val enabled: Boolean = false,
    val petsHidden: Boolean = false,
    val numberOnScreen: Int = 1,
    val size: Float = PetScale.DEFAULT_SIZE_MM,
    val speed: Float = 1.5f,
    val timeChange: Int = 5,
    val slots: List<Int?> = listOf(1, 3, 5, null, null, null, null, null, null),
    val imported: List<PetItem> = emptyList(),
    val conversation: List<ConversationTurn> = emptyList(),
    val surveyAnswer: String? = null,
    val petBrainLanguage: String = "en",
    val userName: String = "",
    val ringThemeOverride: String = "AUTO",
    val selectedDisplayPetIds: List<Int> = emptyList(),
    val worldInstances: List<WorldInstanceConfig> = emptyList(),
    val characterAudioMuted: Boolean = false,
    val characterAudioVolume: Float = 0.85f
) {
    val allPets: List<PetItem>
        get() = BuiltInPets.list + imported

    fun findPet(petId: Int?): PetItem? {
        if (petId == null) return null
        return allPets.firstOrNull { it.id == petId }
    }

    val filledSlotsCount: Int
        get() = slots.count { it != null }

    fun resolvedDisplayPetIds(): List<Int>? {
        val valid = selectedDisplayPetIds
            .filter { id -> slots.contains(id) }
            .distinct()
        return valid.takeIf { it.isNotEmpty() }
    }

    fun activeDisplayCount(): Int {
        val pinned = resolvedDisplayPetIds()
        if (pinned != null) return pinned.size
        val filled = slots.filterNotNull()
        if (filled.isEmpty()) return 0
        return minOf(numberOnScreen, filled.size)
    }

    val activeWorldCount: Int
        get() = worldInstances.size
}

object BuiltInPets {
    val list: List<PetItem> = listOf(
        PetItem(id = 1, name = "Mochi", category = "Cats", isBuiltIn = true),
        PetItem(id = 2, name = "Smokey", category = "Cats", isBuiltIn = true),
        PetItem(id = 3, name = "Bun", category = "Bunnies", isBuiltIn = true),
        PetItem(id = 4, name = "Biscuit", category = "Dogs", isBuiltIn = true),
        PetItem(id = 5, name = "Bao", category = "Bears", isBuiltIn = true),
        PetItem(id = 6, name = "Kero", category = "Frogs", isBuiltIn = true),
        PetItem(id = 7, name = "Foxy", category = "Foxes", isBuiltIn = true),
        PetItem(id = 8, name = "Sheru Bhai", category = "Lions", isBuiltIn = true),
        PetItem(id = 9, name = "Black Panther", category = "Panthers", isBuiltIn = true)
    )

    val categories: List<String> = listOf(
        "All",
        "Cats",
        "Bunnies",
        "Dogs",
        "Bears",
        "Frogs",
        "Foxes",
        "Lions",
        "Panthers"
    )
}
