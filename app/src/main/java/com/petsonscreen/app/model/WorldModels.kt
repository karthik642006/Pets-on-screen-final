package com.petsonscreen.app.model

import java.util.UUID

enum class WorldMotionType {
    DRIFT,
    FLUTTER,
    TWINKLE,
    ORBIT_GLOW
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
    val isHeld: Boolean = false
)

object WorldRegistry {
    const val ID_CLOUDS = "clouds"
    const val ID_BUTTERFLIES = "butterflies"
    const val ID_STARS = "stars"
    const val ID_SUN = "sun"
    const val ID_MOON = "moon"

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
        )
    )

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
            yFrac = anchor.second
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
            yFrac = nextY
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
        }
        return baseX to baseY
    }
}
