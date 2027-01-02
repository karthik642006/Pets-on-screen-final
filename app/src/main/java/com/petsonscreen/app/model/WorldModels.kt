package com.petsonscreen.app.model

import java.util.UUID

enum class WorldMotionType {
    DRIFT,
    FLUTTER,
    BIRD_FLIGHT,
    TWINKLE,
    ORBIT_GLOW,
    LIVING_TREE,
    WATERFALL,
    CHARACTER_ACTION,
    DRAGON_FLIGHT
}

data class WorldComponentDef(
    val id: String,
    val name: String,
    val subtitle: String,
    val motionType: WorldMotionType,
    val variantCount: Int,
    val variantNames: List<String>,
    val defaultScaleMultiplier: Float = 1.0f
)

data class WorldInstanceConfig(
    val instanceId: String = UUID.randomUUID().toString(),
    val componentId: String,
    val variantIndex: Int = 0,
    val scaleMultiplier: Float = 1.0f,
    val xFrac: Float = -1f,
    val yFrac: Float = -1f,
    val isHeld: Boolean = false,
    val isStopped: Boolean = false,
    val growthProgress: Float = 1.0f,
    val growthResetSeq: Long = 0L,
    val actionTriggerSeq: Long = 0L,
    val dragonCommand: String = "",
    val dragonCommandSeq: Long = 0L
)

enum class CharacterActionStyle {
    FORGE_SLAM,
    ALCHEMY_BREW,
    ROYAL_DECREE,
    TIDAL_SURF,
    RANGER_SHOT,
    LANTERN_GLOW,
    COSMIC_ORB,
    SPEAR_LEAP,
    HARP_MELODY,
    CAMERA_SNAP
}

data class CharacterThemeSpec(
    val style: CharacterActionStyle,
    val actionLabel: String,
    val actionDescription: String,
    val primaryColor: Int,
    val accentColor: Int,
    val walkSpeedPx: Float,
    val walkBobPx: Float,
    val actionCooldownSec: Float,
    val actionDurationSec: Float
)

enum class TreeLeafShape {
    PETAL,
    CRYSTAL,
    CLASSIC,
    WISTERIA,
    PINE,
    WILLOW,
    MAPLE,
    STAR
}

data class TreeEcosystemTheme(
    val leafColors: List<Int>,
    val leafShape: TreeLeafShape,
    val fruitColor: Int,
    val fruitGlowColor: Int,
    val fishColors: List<Pair<Int, Int>>,
    val pondHighlightColor: Int
)

object WorldRegistry {
    const val ID_CLOUDS = "clouds"
    const val ID_BUTTERFLIES = "butterflies"
    const val ID_BIRDS = "birds"
    const val ID_STARS = "stars"
    const val ID_SUN = "sun"
    const val ID_MOON = "moon"
    const val ID_TREES = "trees"
    const val ID_WATERFALLS = "waterfalls"
    const val ID_CHARACTERS = "characters"
    const val ID_DRAGONS = "dragons"

    const val TREE_INITIAL_GROWTH = 0.25f
    const val BIRD_ANIM_FRAME_COUNT = 8
    const val BIRD_GLIDE_FRAME_INDEX = 2

    private val birdFlapFpsByVariant: FloatArray = floatArrayOf(
        14.2f, // 0: Sakura Songbird
        13.6f, // 1: Crystal Bluejay
        14.6f, // 2: Emerald Finch
        13.4f, // 3: Wisteria Thrush
        14.8f, // 4: Sunburst Canary
        14.0f, // 5: Lagoon Jewel
        13.8f, // 6: Ember Robin
        13.2f, // 7: Royal Dove
        14.4f, // 8: Nebula Starling
        15.6f, // 9: Garden Wren
        13.0f, // 10: Blossom Swift
        12.6f, // 11: Frost Wing
        11.2f, // 12: Lantern Owl
        12.8f, // 13: Amethyst Swallow
        11.0f, // 14: Solar Phoenix
        12.4f, // 15: Ice Fairy Bird
        11.4f, // 16: Crimson Phoenix
        12.5f, // 17: Moonlight Chick
        15.2f, // 18: Dewdrop Sprite
        10.8f, // 19: Royal Peacock
        14.5f  // 20: Rosy Heartbird
    )

    fun birdFlapFps(variantIndex: Int): Float {
        val safeIdx = normalizeVariant(ID_BIRDS, variantIndex)
        return birdFlapFpsByVariant.getOrElse(safeIdx) { 13.5f }
    }

    fun birdFrameAssetPath(variantIndex: Int, frameIndex: Int): String {
        val safeIdx = normalizeVariant(ID_BIRDS, variantIndex)
        val safeFrame = ((frameIndex % BIRD_ANIM_FRAME_COUNT) + BIRD_ANIM_FRAME_COUNT) % BIRD_ANIM_FRAME_COUNT
        return "world/$ID_BIRDS/bird_${safeIdx + 1}/frame_$safeFrame.png"
    }

    val components: List<WorldComponentDef> = listOf(
        WorldComponentDef(
            id = ID_CLOUDS,
            name = "Clouds",
            subtitle = "12 drifting sky clouds",
            motionType = WorldMotionType.DRIFT,
            variantCount = 12,
            variantNames = listOf(
                "Cumulus Breeze",
                "Wispy Cirrus",
                "Storm Thunderhead",
                "Soft Morning Puff",
                "Golden Sunset",
                "Silver Lining",
                "Moonlit Storm",
                "Swirling Mist",
                "Rose Twilight",
                "Dream Puffs",
                "Towering Cumulus",
                "Feather Wisp"
            ),
            defaultScaleMultiplier = 1.65f
        ),
        WorldComponentDef(
            id = ID_BUTTERFLIES,
            name = "Butterflies",
            subtitle = "12 crystal fluttering styles",
            motionType = WorldMotionType.FLUTTER,
            variantCount = 12,
            variantNames = listOf(
                "Sapphire Crystal",
                "Amethyst Wing",
                "Rose Quartz",
                "Amber Gold",
                "Rainbow Prism",
                "Ice Frost",
                "Midnight Violet",
                "Cobalt Spark",
                "Royal Orchid",
                "Sky Cyan",
                "Champagne Pearl",
                "Pastel Prism"
            ),
            defaultScaleMultiplier = 1.05f
        ),
        WorldComponentDef(
            id = ID_BIRDS,
            name = "Birds",
            subtitle = "21 soaring & flapping birds",
            motionType = WorldMotionType.BIRD_FLIGHT,
            variantCount = 21,
            variantNames = listOf(
                "Sakura Songbird",
                "Crystal Bluejay",
                "Emerald Finch",
                "Wisteria Thrush",
                "Sunburst Canary",
                "Lagoon Jewel",
                "Ember Robin",
                "Royal Dove",
                "Nebula Starling",
                "Garden Wren",
                "Blossom Swift",
                "Frost Wing",
                "Lantern Owl",
                "Amethyst Swallow",
                "Solar Phoenix",
                "Ice Fairy Bird",
                "Crimson Phoenix",
                "Moonlight Chick",
                "Dewdrop Sprite",
                "Royal Peacock",
                "Rosy Heartbird"
            ),
            defaultScaleMultiplier = 1.15f
        ),
        WorldComponentDef(
            id = ID_STARS,
            name = "Stars",
            subtitle = "10 twinkling stars & comet",
            motionType = WorldMotionType.TWINKLE,
            variantCount = 10,
            variantNames = listOf(
                "Sunburst Gold",
                "Azure Nova",
                "Golden Gleam",
                "Shooting Star",
                "Amber Flare",
                "Sapphire Spark",
                "Celestial Star",
                "Golden Cross",
                "Blue Twinkle",
                "Radiant Star"
            ),
            defaultScaleMultiplier = 1.15f
        ),
        WorldComponentDef(
            id = ID_SUN,
            name = "Sun",
            subtitle = "Radiant solar glow",
            motionType = WorldMotionType.ORBIT_GLOW,
            variantCount = 1,
            variantNames = listOf("Solar Flare"),
            defaultScaleMultiplier = 1.75f
        ),
        WorldComponentDef(
            id = ID_MOON,
            name = "Moon",
            subtitle = "Luminous sapphire moon",
            motionType = WorldMotionType.ORBIT_GLOW,
            variantCount = 1,
            variantNames = listOf("Sapphire Moon"),
            defaultScaleMultiplier = 1.55f
        ),
        WorldComponentDef(
            id = ID_TREES,
            name = "Trees",
            subtitle = "8 pond trees · koi fish, leaves & fruit",
            motionType = WorldMotionType.LIVING_TREE,
            variantCount = 8,
            variantNames = listOf(
                "Sakura Blossom",
                "Crystal Frost",
                "Lantern Emerald",
                "Violet Wisteria",
                "Golden Bonsai",
                "Emerald Willow",
                "Crimson Maple",
                "Celestial Gold"
            ),
            defaultScaleMultiplier = 2.15f
        ),
        WorldComponentDef(
            id = ID_WATERFALLS,
            name = "Waterfalls",
            subtitle = "10 sky & crystal waterfalls with live flow & mist",
            motionType = WorldMotionType.WATERFALL,
            variantCount = 10,
            variantNames = listOf(
                "Cloud Curtain",
                "Winding Sky Stream",
                "Grand Azure Fall",
                "Mossy Terrace Falls",
                "Spiral Ribbon Fall",
                "Blossom Cliff Falls",
                "Sky Bonsai Tower",
                "Crystal Mist Cavern",
                "Terraced Canyon Fall",
                "Crystal Helix Falls"
            ),
            defaultScaleMultiplier = 1.95f
        ),
        WorldComponentDef(
            id = ID_CHARACTERS,
            name = "Characters",
            subtitle = "10 heroes · unique actions, props & effects",
            motionType = WorldMotionType.CHARACTER_ACTION,
            variantCount = 10,
            variantNames = listOf(
                "Runic Smith",
                "Arcane Alchemist",
                "Crystal King",
                "Beach Surfer",
                "Forest Ranger",
                "Lantern Dryad",
                "Cosmic Witch",
                "Tribal Huntress",
                "Harp Princess",
                "Fox Explorer"
            ),
            defaultScaleMultiplier = 1.50f
        ),
        WorldComponentDef(
            id = ID_DRAGONS,
            name = "Dragons",
            subtitle = "10 elemental dragons · walk, stand, fly, dive, roar & carry heroes",
            motionType = WorldMotionType.DRAGON_FLIGHT,
            variantCount = 10,
            variantNames = listOf(
                "Frostwing",
                "Shadowfang",
                "Ignis",
                "Verdant",
                "Solaris",
                "Amethyst",
                "Rosalia",
                "Tidal",
                "Obsidian",
                "Nebula"
            ),
            defaultScaleMultiplier = 2.25f
        )
    )

    private val characterSpecs: List<CharacterThemeSpec> = listOf(
        // 0: Runic Smith (Hammer + rune belt)
        CharacterThemeSpec(
            style = CharacterActionStyle.FORGE_SLAM,
            actionLabel = "Rune Slam",
            actionDescription = "Slams rune hammer with glowing shockwaves & sparks",
            primaryColor = 0xFF38E8FF.toInt(),
            accentColor = 0xFFFFD54F.toInt(),
            walkSpeedPx = 56f,
            walkBobPx = 4.5f,
            actionCooldownSec = 3.2f,
            actionDurationSec = 1.35f
        ),
        // 1: Arcane Alchemist (Goggles + purple potion + rune tome)
        CharacterThemeSpec(
            style = CharacterActionStyle.ALCHEMY_BREW,
            actionLabel = "Brew Magic",
            actionDescription = "Brews bubbling violet potions & floating rune glyphs",
            primaryColor = 0xFFB366FF.toInt(),
            accentColor = 0xFF40E0FF.toInt(),
            walkSpeedPx = 54f,
            walkBobPx = 4.0f,
            actionCooldownSec = 3.0f,
            actionDurationSec = 1.55f
        ),
        // 2: Crystal King (Crown + red cloak + sapphire scepter)
        CharacterThemeSpec(
            style = CharacterActionStyle.ROYAL_DECREE,
            actionLabel = "Crown Decree",
            actionDescription = "Raises crystal scepter with golden crown rays",
            primaryColor = 0xFF29B6F6.toInt(),
            accentColor = 0xFFFFD740.toInt(),
            walkSpeedPx = 48f,
            walkBobPx = 3.5f,
            actionCooldownSec = 3.4f,
            actionDurationSec = 1.50f
        ),
        // 3: Beach Surfer (Sunglasses + coconut drink + palm surfboard)
        CharacterThemeSpec(
            style = CharacterActionStyle.TIDAL_SURF,
            actionLabel = "Surf Wave",
            actionDescription = "Carves ocean wave ribbons with cool water splashes",
            primaryColor = 0xFF00E5FF.toInt(),
            accentColor = 0xFFFFE082.toInt(),
            walkSpeedPx = 82f,
            walkBobPx = 5.5f,
            actionCooldownSec = 2.8f,
            actionDurationSec = 1.55f
        ),
        // 4: Forest Ranger (Red headband + cloak + bow & spear)
        CharacterThemeSpec(
            style = CharacterActionStyle.RANGER_SHOT,
            actionLabel = "Arrow Volley",
            actionDescription = "Fires magic emerald arrows with swirling leaves",
            primaryColor = 0xFF69F0AE.toInt(),
            accentColor = 0xFFFFD54F.toInt(),
            walkSpeedPx = 86f,
            walkBobPx = 5.0f,
            actionCooldownSec = 2.9f,
            actionDurationSec = 1.40f
        ),
        // 5: Lantern Dryad (Flower crown + leaf gown + glowing lantern)
        CharacterThemeSpec(
            style = CharacterActionStyle.LANTERN_GLOW,
            actionLabel = "Firefly Light",
            actionDescription = "Lifts glowing lantern to summon fireflies & petals",
            primaryColor = 0xFFFFCA28.toInt(),
            accentColor = 0xFF81C784.toInt(),
            walkSpeedPx = 52f,
            walkBobPx = 5.2f,
            actionCooldownSec = 3.0f,
            actionDurationSec = 1.65f
        ),
        // 6: Cosmic Witch (Flower hat + purple robes + glowing orb)
        CharacterThemeSpec(
            style = CharacterActionStyle.COSMIC_ORB,
            actionLabel = "Orb Spell",
            actionDescription = "Levitates while swirling nebula orbs & starlights",
            primaryColor = 0xFFD500F9.toInt(),
            accentColor = 0xFF84FFFF.toInt(),
            walkSpeedPx = 62f,
            walkBobPx = 6.0f,
            actionCooldownSec = 3.1f,
            actionDurationSec = 1.65f
        ),
        // 7: Tribal Huntress (Bone ponytail + spear + crimson cape)
        CharacterThemeSpec(
            style = CharacterActionStyle.SPEAR_LEAP,
            actionLabel = "Spear Leap",
            actionDescription = "Leaps swiftly with crimson spear slash & dust puffs",
            primaryColor = 0xFFFF5252.toInt(),
            accentColor = 0xFFFFCA28.toInt(),
            walkSpeedPx = 94f,
            walkBobPx = 6.0f,
            actionCooldownSec = 2.7f,
            actionDurationSec = 1.35f
        ),
        // 8: Harp Princess (Pink flower crown & gown + golden harp)
        CharacterThemeSpec(
            style = CharacterActionStyle.HARP_MELODY,
            actionLabel = "Harp Song",
            actionDescription = "Plays golden harp notes that summon dancing butterflies",
            primaryColor = 0xFFFF80AB.toInt(),
            accentColor = 0xFFFFE57F.toInt(),
            walkSpeedPx = 56f,
            walkBobPx = 4.5f,
            actionCooldownSec = 3.0f,
            actionDurationSec = 1.70f
        ),
        // 9: Fox Explorer (Safari helmet + camera + orange fox buddy)
        CharacterThemeSpec(
            style = CharacterActionStyle.CAMERA_SNAP,
            actionLabel = "Photo Snap",
            actionDescription = "Snaps bright camera flash bursts while fox pops hearts",
            primaryColor = 0xFFFFF59D.toInt(),
            accentColor = 0xFFFF8A65.toInt(),
            walkSpeedPx = 70f,
            walkBobPx = 4.8f,
            actionCooldownSec = 3.1f,
            actionDurationSec = 1.45f
        )
    )

    fun characterSpec(variantIndex: Int): CharacterThemeSpec {
        val safeIdx = normalizeVariant(ID_CHARACTERS, variantIndex)
        return characterSpecs[safeIdx]
    }

    private val treeThemes: List<TreeEcosystemTheme> = listOf(
        // 0: Sakura Blossom
        TreeEcosystemTheme(
            leafColors = listOf(0xFFFF85C0.toInt(), 0xFFFFB3D9.toInt(), 0xFFFF5CA8.toInt()),
            leafShape = TreeLeafShape.PETAL,
            fruitColor = 0xFFFF4081.toInt(),
            fruitGlowColor = 0xFFFFD1E6.toInt(),
            fishColors = listOf(
                0xFFFF5C93.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFF9E44.toInt() to 0xFFFFE082.toInt(),
                0xFF40C4FF.toInt() to 0xFFE1F5FE.toInt(),
                0xFFFF80AB.toInt() to 0xFFFFD54F.toInt()
            ),
            pondHighlightColor = 0xFF80D8FF.toInt()
        ),
        // 1: Crystal Frost
        TreeEcosystemTheme(
            leafColors = listOf(0xFF40C4FF.toInt(), 0xFF80D8FF.toInt(), 0xFF7C4DFF.toInt()),
            leafShape = TreeLeafShape.CRYSTAL,
            fruitColor = 0xFF00E5FF.toInt(),
            fruitGlowColor = 0xFFB388FF.toInt(),
            fishColors = listOf(
                0xFF00E5FF.toInt() to 0xFFFFFFFF.toInt(),
                0xFF448AFF.toInt() to 0xFF84FFFF.toInt(),
                0xFFB388FF.toInt() to 0xFFE0F7FA.toInt(),
                0xFFFFD740.toInt() to 0xFFFFFFFF.toInt()
            ),
            pondHighlightColor = 0xFF84FFFF.toInt()
        ),
        // 2: Lantern Emerald
        TreeEcosystemTheme(
            leafColors = listOf(0xFF66BB6A.toInt(), 0xFF8BC34A.toInt(), 0xFF2E7D32.toInt()),
            leafShape = TreeLeafShape.CLASSIC,
            fruitColor = 0xFFFFAB00.toInt(),
            fruitGlowColor = 0xFFFFE57F.toInt(),
            fishColors = listOf(
                0xFFFF6D00.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFFD600.toInt() to 0xFFFFF59D.toInt(),
                0xFF00E676.toInt() to 0xFFB9F6CA.toInt(),
                0xFF29B6F6.toInt() to 0xFFFFFFFF.toInt()
            ),
            pondHighlightColor = 0xFF80DEEA.toInt()
        ),
        // 3: Violet Wisteria
        TreeEcosystemTheme(
            leafColors = listOf(0xFFBA68C8.toInt(), 0xFFE040FB.toInt(), 0xFF9C27B0.toInt()),
            leafShape = TreeLeafShape.WISTERIA,
            fruitColor = 0xFFE040FB.toInt(),
            fruitGlowColor = 0xFFF8BBD0.toInt(),
            fishColors = listOf(
                0xFFCE93D8.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFF80AB.toInt() to 0xFFFFE0B2.toInt(),
                0xFFFFD54F.toInt() to 0xFFEA80FC.toInt(),
                0xFF40C4FF.toInt() to 0xFFFFFFFF.toInt()
            ),
            pondHighlightColor = 0xFFCE93D8.toInt()
        ),
        // 4: Golden Bonsai
        TreeEcosystemTheme(
            leafColors = listOf(0xFF43A047.toInt(), 0xFF9CCC65.toInt(), 0xFF1B5E20.toInt()),
            leafShape = TreeLeafShape.PINE,
            fruitColor = 0xFFFF8F00.toInt(),
            fruitGlowColor = 0xFFFFE082.toInt(),
            fishColors = listOf(
                0xFFFF5252.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFFD740.toInt() to 0xFFFF6E40.toInt(),
                0xFF69F0AE.toInt() to 0xFFFFFFFF.toInt(),
                0xFF40C4FF.toInt() to 0xFFFFE57F.toInt()
            ),
            pondHighlightColor = 0xFFFFE082.toInt()
        ),
        // 5: Emerald Willow
        TreeEcosystemTheme(
            leafColors = listOf(0xFF26A69A.toInt(), 0xFF64FFDA.toInt(), 0xFF4DB6AC.toInt()),
            leafShape = TreeLeafShape.WILLOW,
            fruitColor = 0xFF1DE9B6.toInt(),
            fruitGlowColor = 0xFFB2DFDB.toInt(),
            fishColors = listOf(
                0xFF00E5FF.toInt() to 0xFFA7FFEB.toInt(),
                0xFFFF6E40.toInt() to 0xFFFFFFFF.toInt(),
                0xFF69F0AE.toInt() to 0xFF80D8FF.toInt(),
                0xFFFFD740.toInt() to 0xFFFFFFFF.toInt()
            ),
            pondHighlightColor = 0xFF64FFDA.toInt()
        ),
        // 6: Crimson Maple
        TreeEcosystemTheme(
            leafColors = listOf(0xFFFF3D00.toInt(), 0xFFFF6E40.toInt(), 0xFFD50000.toInt()),
            leafShape = TreeLeafShape.MAPLE,
            fruitColor = 0xFFFF1744.toInt(),
            fruitGlowColor = 0xFFFFCC80.toInt(),
            fishColors = listOf(
                0xFFFF3D00.toInt() to 0xFFFFD740.toInt(),
                0xFFFFAB00.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFF5252.toInt() to 0xFFFFFFFF.toInt(),
                0xFF40C4FF.toInt() to 0xFFFFE0B2.toInt()
            ),
            pondHighlightColor = 0xFFFFAB40.toInt()
        ),
        // 7: Celestial Gold
        TreeEcosystemTheme(
            leafColors = listOf(0xFFFFD54F.toInt(), 0xFFFFCA28.toInt(), 0xFFFFB300.toInt()),
            leafShape = TreeLeafShape.STAR,
            fruitColor = 0xFFFFC400.toInt(),
            fruitGlowColor = 0xFFFFFFFF.toInt(),
            fishColors = listOf(
                0xFFFFD740.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFF6D00.toInt() to 0xFFFFF59D.toInt(),
                0xFF40C4FF.toInt() to 0xFFFFFFFF.toInt(),
                0xFFFF80AB.toInt() to 0xFFFFE57F.toInt()
            ),
            pondHighlightColor = 0xFFFFE57F.toInt()
        )
    )

    fun treeTheme(variantIndex: Int): TreeEcosystemTheme {
        val safeIdx = normalizeVariant(ID_TREES, variantIndex)
        return treeThemes[safeIdx]
    }

    const val MIN_SCALE_MULTIPLIER = 0.35f
    const val MAX_SCALE_MULTIPLIER = 3.5f
    const val SCALE_STEP_MULTIPLIER = 0.20f

    fun findComponent(componentId: String): WorldComponentDef? =
        components.firstOrNull { it.id == componentId }

    fun clampScale(scale: Float): Float =
        scale.coerceIn(MIN_SCALE_MULTIPLIER, MAX_SCALE_MULTIPLIER)

    fun adjustScale(current: Float, delta: Float): Float =
        clampScale((kotlin.math.round((current + delta) * 100f) / 100f))

    fun formatScalePercent(componentId: String, scaleMultiplier: Float): String {
        val base = (findComponent(componentId)?.defaultScaleMultiplier ?: 1.0f).coerceAtLeast(0.1f)
        val pct = kotlin.math.round((clampScale(scaleMultiplier) / base) * 100f).toInt().coerceAtLeast(10)
        return "$pct%"
    }

    fun normalizeVariant(componentId: String, variantIndex: Int): Int {
        val count = (findComponent(componentId)?.variantCount ?: 1).coerceAtLeast(1)
        return ((variantIndex % count) + count) % count
    }

    fun assetPath(componentId: String, variantIndex: Int): String {
        val def = findComponent(componentId) ?: components.first()
        val safeIdx = ((variantIndex % def.variantCount) + def.variantCount) % def.variantCount
        return "world/${def.id}/world_${safeIdx + 1}.png"
    }

    fun variantLabel(componentId: String, variantIndex: Int): String {
        val def = findComponent(componentId) ?: return componentId
        val safeIdx = normalizeVariant(componentId, variantIndex)
        return def.variantNames.getOrNull(safeIdx) ?: "${def.name} #${safeIdx + 1}"
    }

    fun createInstance(
        componentId: String,
        existing: List<WorldInstanceConfig>,
        preferredVariant: Int? = null,
        preferredScale: Float? = null
    ): WorldInstanceConfig? {
        val def = findComponent(componentId) ?: return null
        val sameTypeCount = existing.count { it.componentId == componentId }
        val variant = normalizeVariant(
            componentId,
            preferredVariant ?: (sameTypeCount % def.variantCount)
        )
        val anchor = suggestSpreadPosition(existing.size, def.motionType)
        return WorldInstanceConfig(
            instanceId = UUID.randomUUID().toString(),
            componentId = def.id,
            variantIndex = variant,
            scaleMultiplier = clampScale(preferredScale ?: def.defaultScaleMultiplier),
            xFrac = anchor.first,
            yFrac = anchor.second,
            growthProgress = if (def.id == ID_TREES) TREE_INITIAL_GROWTH else 1.0f
        )
    }

    fun duplicateInstance(
        source: WorldInstanceConfig,
        existing: List<WorldInstanceConfig>,
        cycleVariantIfMulti: Boolean = false
    ): WorldInstanceConfig {
        val def = findComponent(source.componentId)
        val nextVariant = if (cycleVariantIfMulti && def != null && def.variantCount > 1) {
            (source.variantIndex + 1) % def.variantCount
        } else {
            normalizeVariant(source.componentId, source.variantIndex)
        }
        val offsetStep = ((existing.count { it.componentId == source.componentId } % 4) + 1) * 0.06f
        val baseX = if (source.xFrac in 0f..1f) source.xFrac else 0.35f
        val baseY = if (source.yFrac in 0f..1f) source.yFrac else 0.22f
        val nextX = ((baseX + offsetStep) % 0.78f).coerceIn(0.06f, 0.84f)
        val nextY = ((baseY + offsetStep * 0.85f) % 0.68f).coerceIn(0.06f, 0.76f)
        return source.copy(
            instanceId = UUID.randomUUID().toString(),
            variantIndex = nextVariant,
            xFrac = nextX,
            yFrac = nextY,
            isStopped = false,
            growthProgress = if (source.componentId == ID_TREES) TREE_INITIAL_GROWTH else 1.0f
        )
    }

    private fun suggestSpreadPosition(index: Int, motionType: WorldMotionType): Pair<Float, Float> {
        val col = index % 3
        val row = (index / 3) % 3
        val baseX = (0.14f + col * 0.30f).coerceIn(0.08f, 0.82f)
        val baseY = when (motionType) {
            WorldMotionType.ORBIT_GLOW -> (0.08f + row * 0.14f).coerceIn(0.06f, 0.42f)
            WorldMotionType.DRIFT -> (0.10f + row * 0.16f).coerceIn(0.08f, 0.50f)
            WorldMotionType.TWINKLE -> (0.12f + row * 0.20f).coerceIn(0.08f, 0.66f)
            WorldMotionType.FLUTTER -> (0.24f + row * 0.20f).coerceIn(0.14f, 0.74f)
            WorldMotionType.BIRD_FLIGHT -> (0.14f + row * 0.18f).coerceIn(0.10f, 0.62f)
            WorldMotionType.LIVING_TREE -> (0.58f + (row % 2) * 0.16f).coerceIn(0.45f, 0.80f)
            WorldMotionType.WATERFALL -> (0.28f + (row % 2) * 0.18f).coerceIn(0.18f, 0.56f)
            WorldMotionType.CHARACTER_ACTION -> (0.54f + (row % 2) * 0.16f).coerceIn(0.44f, 0.78f)
            WorldMotionType.DRAGON_FLIGHT -> (0.14f + row * 0.18f).coerceIn(0.10f, 0.52f)
        }
        return baseX to baseY
    }
}
