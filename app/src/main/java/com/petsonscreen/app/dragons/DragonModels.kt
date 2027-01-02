package com.petsonscreen.app.dragons

import com.petsonscreen.app.model.WorldRegistry

enum class DragonElementKind {
    ICE,
    SHADOW,
    FIRE,
    NATURE,
    SOLAR,
    ARCANE,
    ROSE,
    WATER,
    OBSIDIAN,
    COSMIC
}

enum class DragonFlightState {
    TAKING_OFF,
    FLYING,
    GLIDING,
    DIVING,
    SWOOP_LANDING,
    LANDED,
    WALKING,
    RESTING,
    ROARING,
    HELD,
    DRAGGED
}

enum class DragonClipKind(
    val key: String,
    val frameIndices: IntArray,
    val defaultFps: Float
) {
    FLY("fly", intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11), 13.5f),
    GLIDE("glide", intArrayOf(2, 3, 4, 3), 5.0f),
    ROAR("roar", intArrayOf(12, 13, 14, 15, 16, 17, 18, 19), 9.5f),
    DIVE("dive", intArrayOf(20, 21, 22, 23, 24, 25), 12.5f),
    TAKE_OFF("takeoff", intArrayOf(29, 28, 27, 5, 0, 1, 8, 9, 10, 11), 14.0f),
    LAND("land", intArrayOf(20, 21, 22, 23, 24, 25, 26, 27, 28, 29), 10.5f),
    WALK("walk", intArrayOf(30, 31, 32, 33, 34, 35, 36, 37), 11.0f),
    IDLE("idle", intArrayOf(38, 39, 40, 41, 42, 43, 44, 45), 8.0f),
    REST("rest", intArrayOf(28, 29, 29, 28), 3.0f);

    val frameCount: Int get() = frameIndices.size

    fun sheetFrameAt(clipFrameIndex: Int): Int {
        if (frameIndices.isEmpty()) return 0
        val safe = ((clipFrameIndex % frameIndices.size) + frameIndices.size) % frameIndices.size
        return frameIndices[safe]
    }
}

data class DragonClipSpec(
    val indices: IntArray,
    val fps: Float
) {
    fun sheetFrameAt(clipFrameIndex: Int): Int {
        if (indices.isEmpty()) return 0
        val safe = ((clipFrameIndex % indices.size) + indices.size) % indices.size
        return indices[safe]
    }
}

data class DragonClipAnchors(
    val saddleX: Float = 0.380f,
    val saddleY: Float = 0.400f,
    val reinX: Float = 0.465f,
    val reinY: Float = 0.350f,
    val mouthX: Float = 0.575f,
    val mouthY: Float = 0.380f,
    val eyeX: Float = 0.530f,
    val eyeY: Float = 0.270f
)

data class DragonSheetMeta(
    val cols: Int = 8,
    val rows: Int = 6,
    val totalFrames: Int = 46,
    val cellW: Int = 382,
    val cellH: Int = 156,
    val clips: Map<DragonClipKind, DragonClipSpec> = defaultClips(),
    val anchors: Map<DragonClipKind, DragonClipAnchors> = defaultAnchors()
) {
    val aspectRatio: Float get() = cellW.toFloat() / cellH.coerceAtLeast(1).toFloat()

    fun clipSpecFor(clip: DragonClipKind): DragonClipSpec =
        clips[clip] ?: DragonClipSpec(clip.frameIndices, clip.defaultFps)

    fun anchorsFor(clip: DragonClipKind): DragonClipAnchors = anchors[clip] ?: DragonClipAnchors()

    companion object {
        fun defaultClips(): Map<DragonClipKind, DragonClipSpec> =
            DragonClipKind.entries.associateWith { DragonClipSpec(it.frameIndices, it.defaultFps) }

        fun defaultAnchors(): Map<DragonClipKind, DragonClipAnchors> = mapOf(
            DragonClipKind.FLY to DragonClipAnchors(0.380f, 0.400f, 0.465f, 0.350f, 0.575f, 0.380f, 0.530f, 0.270f),
            DragonClipKind.GLIDE to DragonClipAnchors(0.380f, 0.420f, 0.465f, 0.370f, 0.575f, 0.400f, 0.530f, 0.290f),
            DragonClipKind.ROAR to DragonClipAnchors(0.385f, 0.390f, 0.480f, 0.350f, 0.585f, 0.360f, 0.525f, 0.270f),
            DragonClipKind.DIVE to DragonClipAnchors(0.375f, 0.450f, 0.470f, 0.410f, 0.585f, 0.430f, 0.535f, 0.340f),
            DragonClipKind.TAKE_OFF to DragonClipAnchors(0.380f, 0.410f, 0.465f, 0.360f, 0.575f, 0.370f, 0.530f, 0.270f),
            DragonClipKind.LAND to DragonClipAnchors(0.375f, 0.500f, 0.490f, 0.470f, 0.630f, 0.520f, 0.575f, 0.440f),
            DragonClipKind.WALK to DragonClipAnchors(0.345f, 0.550f, 0.445f, 0.520f, 0.555f, 0.580f, 0.515f, 0.490f),
            DragonClipKind.IDLE to DragonClipAnchors(0.320f, 0.470f, 0.415f, 0.390f, 0.505f, 0.340f, 0.465f, 0.250f),
            DragonClipKind.REST to DragonClipAnchors(0.375f, 0.560f, 0.490f, 0.530f, 0.630f, 0.570f, 0.575f, 0.490f)
        )
    }
}

data class DragonThemeSpec(
    val variantIndex: Int,
    val name: String,
    val element: DragonElementKind,
    val title: String,
    val primaryColor: Int,
    val secondaryColor: Int,
    val glowColor: Int,
    val wingBeatHz: Float,
    val cruiseSpeedPx: Float,
    val voicePitch: Float,
    val roarPhrases: List<String>,
    val divePhrases: List<String>,
    val mountPhrases: List<String>,
    val landPhrases: List<String>
)

data class DragonSkeletalPose(
    val bodyBobYFrac: Float = 0f,
    val bodyPitchDeg: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val activeClip: DragonClipKind = DragonClipKind.FLY,
    val frameIndex: Int = 0,
    val wingFoldFrac: Float = 0f,
    val altitudeFrac: Float = 1f,
    val shadowAlpha: Float = 0.22f,
    val shadowScale: Float = 0.72f,
    val breathIntensity: Float = 0f,
    val diveIntensity: Float = 0f,
    val speechBubbleText: String? = null,
    val speechBubbleAlpha: Float = 0f
)

data class DragonBreathParticle(
    var xFrac: Float,
    var yFrac: Float,
    var vx: Float,
    var vy: Float,
    var sizeFrac: Float,
    val color: Int,
    val isRingOrStar: Boolean,
    var ageSec: Float = 0f,
    val lifeSec: Float = 0.75f,
    var rotDeg: Float = 0f
)

object DragonRegistry {
    private val specs: List<DragonThemeSpec> = listOf(
        DragonThemeSpec(
            variantIndex = 0,
            name = "Frostwing",
            element = DragonElementKind.ICE,
            title = "Blue Ice Dragon",
            primaryColor = 0xFF40C4FF.toInt(),
            secondaryColor = 0xFFE1F5FE.toInt(),
            glowColor = 0xFF84FFFF.toInt(),
            wingBeatHz = 1.15f,
            cruiseSpeedPx = 128f,
            voicePitch = 0.92f,
            roarPhrases = listOf("Frost Breath!", "Winter gale!"),
            divePhrases = listOf("Glacier Dive!", "Ice swoop!"),
            mountPhrases = listOf("Hold tight, rider!", "To the frozen skies!"),
            landPhrases = listOf("Landing softly...", "Perched on ice!")
        ),
        DragonThemeSpec(
            variantIndex = 1,
            name = "Shadowfang",
            element = DragonElementKind.SHADOW,
            title = "Shadow Dragon",
            primaryColor = 0xFF7E8CE0.toInt(),
            secondaryColor = 0xFFB0BEC5.toInt(),
            glowColor = 0xFFC5CAE9.toInt(),
            wingBeatHz = 1.24f,
            cruiseSpeedPx = 142f,
            voicePitch = 0.76f,
            roarPhrases = listOf("Shadow Mist!", "Dusk roar!"),
            divePhrases = listOf("Phantom Dive!", "Silent swoop!"),
            mountPhrases = listOf("Ride the twilight!", "Ready for flight!"),
            landPhrases = listOf("Shadow touchdown!", "Resting wings...")
        ),
        DragonThemeSpec(
            variantIndex = 2,
            name = "Ignis",
            element = DragonElementKind.FIRE,
            title = "Fire Dragon",
            primaryColor = 0xFFFF5722.toInt(),
            secondaryColor = 0xFFFFD740.toInt(),
            glowColor = 0xFFFF9100.toInt(),
            wingBeatHz = 1.20f,
            cruiseSpeedPx = 138f,
            voicePitch = 0.76f,
            roarPhrases = listOf("Inferno Roar!", "Dragonfire!"),
            divePhrases = listOf("Meteor Dive!", "Blazing swoop!"),
            mountPhrases = listOf("Up into the flames!", "Soar with fire!"),
            landPhrases = listOf("Touchdown!", "Embers cooling...")
        ),
        DragonThemeSpec(
            variantIndex = 3,
            name = "Verdant",
            element = DragonElementKind.NATURE,
            title = "Nature Dragon",
            primaryColor = 0xFF69F0AE.toInt(),
            secondaryColor = 0xFFB9F6CA.toInt(),
            glowColor = 0xFF00E676.toInt(),
            wingBeatHz = 1.10f,
            cruiseSpeedPx = 122f,
            voicePitch = 0.96f,
            roarPhrases = listOf("Emerald Flame!", "Forest Roar!"),
            divePhrases = listOf("Canopy Dive!", "Leaf swoop!"),
            mountPhrases = listOf("Let's glide the breeze!", "Forest wings ready!"),
            landPhrases = listOf("Gentle landing!", "Patrolling the glade...")
        ),
        DragonThemeSpec(
            variantIndex = 4,
            name = "Solaris",
            element = DragonElementKind.SOLAR,
            title = "Golden Dragon",
            primaryColor = 0xFFFFCA28.toInt(),
            secondaryColor = 0xFFFFF8E1.toInt(),
            glowColor = 0xFFFFE57F.toInt(),
            wingBeatHz = 1.12f,
            cruiseSpeedPx = 136f,
            voicePitch = 0.88f,
            roarPhrases = listOf("Solar Flare!", "Golden Roar!"),
            divePhrases = listOf("Sunburst Dive!", "Radiant swoop!"),
            mountPhrases = listOf("Up to the sun!", "Noble flight!"),
            landPhrases = listOf("Graceful landing!", "Basking in gold...")
        ),
        DragonThemeSpec(
            variantIndex = 5,
            name = "Amethyst",
            element = DragonElementKind.ARCANE,
            title = "Purple Dragon",
            primaryColor = 0xFFD500F9.toInt(),
            secondaryColor = 0xFFEA80FC.toInt(),
            glowColor = 0xFFE040FB.toInt(),
            wingBeatHz = 1.18f,
            cruiseSpeedPx = 134f,
            voicePitch = 0.86f,
            roarPhrases = listOf("Arcane Blast!", "Violet Roar!"),
            divePhrases = listOf("Spell Dive!", "Amethyst swoop!"),
            mountPhrases = listOf("Magic awaits above!", "Ascend, rider!"),
            landPhrases = listOf("Arcane landing!", "Recharging mana...")
        ),
        DragonThemeSpec(
            variantIndex = 6,
            name = "Rosalia",
            element = DragonElementKind.ROSE,
            title = "Rose Dragon",
            primaryColor = 0xFFFF66B2.toInt(),
            secondaryColor = 0xFFFFD1E8.toInt(),
            glowColor = 0xFFFF80AB.toInt(),
            wingBeatHz = 1.22f,
            cruiseSpeedPx = 132f,
            voicePitch = 1.02f,
            roarPhrases = listOf("Rose Flame!", "Blossom Roar!"),
            divePhrases = listOf("Petal Dive!", "Silken swoop!"),
            mountPhrases = listOf("Floating on rose winds!", "Fly with me!"),
            landPhrases = listOf("Soft touchdown!", "Resting gently...")
        ),
        DragonThemeSpec(
            variantIndex = 7,
            name = "Tidal",
            element = DragonElementKind.WATER,
            title = "Turquoise Dragon",
            primaryColor = 0xFF1DE9B6.toInt(),
            secondaryColor = 0xFFA7FFEB.toInt(),
            glowColor = 0xFF64FFDA.toInt(),
            wingBeatHz = 1.20f,
            cruiseSpeedPx = 138f,
            voicePitch = 0.94f,
            roarPhrases = listOf("Tidal Surge!", "Seaflame!"),
            divePhrases = listOf("Lagoon Dive!", "Wave swoop!"),
            mountPhrases = listOf("Riding the sea breeze!", "Swooping high!"),
            landPhrases = listOf("Splashdown!", "Catching breath...")
        ),
        DragonThemeSpec(
            variantIndex = 8,
            name = "Obsidian",
            element = DragonElementKind.OBSIDIAN,
            title = "Crimson Obsidian",
            primaryColor = 0xFFFF1744.toInt(),
            secondaryColor = 0xFFFF8A65.toInt(),
            glowColor = 0xFFFF5252.toInt(),
            wingBeatHz = 1.14f,
            cruiseSpeedPx = 146f,
            voicePitch = 0.72f,
            roarPhrases = listOf("Crimson Roar!", "Magma fury!"),
            divePhrases = listOf("Obsidian Dive!", "Volcanic swoop!"),
            mountPhrases = listOf("Fearless flight!", "Take the reins!"),
            landPhrases = listOf("Heavy touchdown!", "Guarding the ground...")
        ),
        DragonThemeSpec(
            variantIndex = 9,
            name = "Nebula",
            element = DragonElementKind.COSMIC,
            title = "Cosmic Dragon",
            primaryColor = 0xFF7C4DFF.toInt(),
            secondaryColor = 0xFF84FFFF.toInt(),
            glowColor = 0xFFB388FF.toInt(),
            wingBeatHz = 1.16f,
            cruiseSpeedPx = 140f,
            voicePitch = 0.84f,
            roarPhrases = listOf("Starlight Roar!", "Cosmic breath!"),
            divePhrases = listOf("Comet Dive!", "Warp swoop!"),
            mountPhrases = listOf("To the stars!", "Cosmic soar!"),
            landPhrases = listOf("Starlight landing!", "Resting from the cosmos...")
        )
    )

    fun forVariant(variantIndex: Int): DragonThemeSpec {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_DRAGONS, variantIndex)
        return specs[safe]
    }
}
