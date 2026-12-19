package com.petsonscreen.app.emote

import org.json.JSONObject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

enum class EasingCurve {
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    OVERSHOOT,
    BOUNCE_OUT;

    fun evaluate(rawT: Float): Float {
        val t = rawT.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> t
            EASE_IN -> t * t * t
            EASE_OUT -> 1f - (1f - t).pow(3)
            EASE_IN_OUT -> if (t < 0.5f) {
                4f * t * t * t
            } else {
                1f - ((-2f * t + 2f).pow(3) / 2f)
            }
            OVERSHOOT -> {
                val c1 = 1.70158f
                val c3 = c1 + 1f
                1f + c3 * (t - 1f).pow(3) + c1 * (t - 1f).pow(2)
            }
            BOUNCE_OUT -> {
                val n1 = 7.5625f
                val d1 = 2.75f
                when {
                    t < 1f / d1 -> n1 * t * t
                    t < 2f / d1 -> {
                        val u = t - 1.5f / d1
                        n1 * u * u + 0.75f
                    }
                    t < 2.5f / d1 -> {
                        val u = t - 2.25f / d1
                        n1 * u * u + 0.9375f
                    }
                    else -> {
                        val u = t - 2.625f / d1
                        n1 * u * u + 0.984375f
                    }
                }
            }
        }
    }

    companion object {
        fun fromString(raw: String?): EasingCurve {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LINEAR
        }
    }
}

enum class FramePlaybackMode {
    LOOP_FPS,
    ONCE_HOLD_LAST,
    PING_PONG;

    companion object {
        fun fromString(raw: String?): FramePlaybackMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LOOP_FPS
        }
    }
}

enum class ParticleType {
    SPARK,
    SMOKE,
    DUST,
    WIND,
    MONEY_RAIN,
    GOLD_COIN,
    GOLDEN_AURA,
    EMBER,
    FLAME_RING,
    FLOWER_WHITE,
    FLOWER_RED,
    FLOWER_GOLD;

    companion object {
        fun fromString(raw: String?): ParticleType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SPARK
        }
    }
}

data class EmoteKeyframe(
    val timeMs: Long,
    val screenXWeight: Float = 0f,
    val sideScreenWeight: Float = 0f,
    val screenYWeight: Float = 0f,
    val petXWeight: Float = 1f,
    val petYWeight: Float = 1f,
    val dxDp: Float = 0f,
    val dyDp: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f,
    val rotationDeg: Float = 0f,
    val flipX: Boolean = false,
    val easing: EasingCurve = EasingCurve.LINEAR
)

data class EmoteLayer(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val zIndex: Int,
    val frames: List<String>,
    val fps: Float = 8f,
    val playbackMode: FramePlaybackMode = FramePlaybackMode.LOOP_FPS,
    val widthDp: Float = 84f,
    val heightDp: Float = 84f,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 1.0f,
    val flipWithSideDir: Boolean = true,
    val parentLayerId: String? = null,
    val parentOffsetXdp: Float = 0f,
    val parentOffsetYdp: Float = 0f,
    val keyframes: List<EmoteKeyframe>
)

data class EmoteTimeSegment(
    val startMs: Long,
    val endMs: Long,
    val timeScale: Float
)

data class EmoteParticleCue(
    val id: String,
    val type: ParticleType,
    val startMs: Long,
    val endMs: Long,
    val zIndex: Int,
    val ratePerSec: Float,
    val burstCount: Int = 0,
    val screenXWeight: Float = 0f,
    val sideScreenWeight: Float = 0f,
    val screenYWeight: Float = 0f,
    val petXWeight: Float = 1f,
    val petYWeight: Float = 1f,
    val dxDp: Float = 0f,
    val dyDp: Float = 0f,
    val spreadXdp: Float = 24f,
    val spreadYdp: Float = 16f,
    val respectSlowMotion: Boolean = true
)

data class EmoteAudioCue(
    val id: String,
    val cueKey: String,
    val triggerMs: Long,
    val assetPath: String? = null,
    val loop: Boolean = false,
    val stopAtMs: Long? = null,
    val volume: Float = 0.85f
)

data class EmoteDefinition(
    val id: String,
    val title: String,
    val petId: Int,
    val durationMs: Long,
    val layers: List<EmoteLayer>,
    val timeSegments: List<EmoteTimeSegment>,
    val particleCues: List<EmoteParticleCue>,
    val audioCues: List<EmoteAudioCue>
)

data class EmoteSceneAnchor(
    val screenWidth: Float,
    val screenHeight: Float,
    val density: Float,
    val petCenterX: Float,
    val petGroundY: Float,
    val sideDir: Int,
    val petSpriteSizePx: Float
)

data class EmoteHudState(
    val isActive: Boolean = false,
    val isWarming: Boolean = false,
    val emoteId: String = "",
    val title: String = "",
    val mascotInstanceKey: String = "",
    val petId: Int = -1,
    val elapsedMs: Long = 0L,
    val durationMs: Long = 0L,
    val isMuted: Boolean = false,
    val is60Fps: Boolean = false
)

data class EmoteCatalogEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val durationSec: Int,
    val petId: Int
)

object EmoteRegistry {
    const val EMOTE_BILLIONAIRES_COMMAND = "billionaires_command"
    const val EMOTE_ROYAL_INFERNO_RIDE = "royal_inferno_ride"
    const val EMOTE_ROYAL_SUPERCAR_SHOWER = "royal_supercar_shower"

    private val entries = listOf(
        EmoteCatalogEntry(
            id = EMOTE_BILLIONAIRES_COMMAND,
            title = "Billionaire's Command",
            subtitle = "Pearl-gold chopper arrival & Black Panther escort",
            durationSec = 20,
            petId = 8
        ),
        EmoteCatalogEntry(
            id = EMOTE_ROYAL_INFERNO_RIDE,
            title = "Royal Inferno Ride",
            subtitle = "Command & 2-round cinema stallion ride",
            durationSec = 18,
            petId = 8
        ),
        EmoteCatalogEntry(
            id = EMOTE_ROYAL_SUPERCAR_SHOWER,
            title = "Royal Supercar Shower",
            subtitle = "3-chopper flower shower & golden supercar lounge",
            durationSec = 40,
            petId = 8
        )
    )

    fun emotesForPet(petId: Int): List<EmoteCatalogEntry> {
        return entries.filter { it.petId == petId }
    }

    fun hasEmotes(petId: Int): Boolean {
        return entries.any { it.petId == petId }
    }

    fun defaultEmoteForPet(petId: Int): EmoteCatalogEntry? {
        return entries.firstOrNull { it.petId == petId }
    }
}

object EmoteTimelineParser {
    fun parse(jsonRaw: String): EmoteDefinition {
        val root = JSONObject(jsonRaw)
        val id = root.getString("id")
        val title = root.getString("title")
        val petId = root.getInt("petId")
        val durationMs = root.getLong("durationMs")

        val layersArr = root.optJSONArray("layers")
        val layers = buildList {
            if (layersArr != null) {
                for (i in 0 until layersArr.length()) {
                    val obj = layersArr.getJSONObject(i)
                    val framesArr = obj.getJSONArray("frames")
                    val frames = List(framesArr.length()) { idx -> framesArr.getString(idx) }
                    val kfArr = obj.getJSONArray("keyframes")
                    val keyframes = buildList {
                        for (k in 0 until kfArr.length()) {
                            val kf = kfArr.getJSONObject(k)
                            add(
                                EmoteKeyframe(
                                    timeMs = kf.getLong("timeMs"),
                                    screenXWeight = kf.optDouble("screenXWeight", 0.0).toFloat(),
                                    sideScreenWeight = kf.optDouble("sideScreenWeight", 0.0).toFloat(),
                                    screenYWeight = kf.optDouble("screenYWeight", 0.0).toFloat(),
                                    petXWeight = kf.optDouble("petXWeight", 1.0).toFloat(),
                                    petYWeight = kf.optDouble("petYWeight", 1.0).toFloat(),
                                    dxDp = kf.optDouble("dxDp", 0.0).toFloat(),
                                    dyDp = kf.optDouble("dyDp", 0.0).toFloat(),
                                    scale = kf.optDouble("scale", 1.0).toFloat(),
                                    alpha = kf.optDouble("alpha", 1.0).toFloat(),
                                    rotationDeg = kf.optDouble("rotationDeg", 0.0).toFloat(),
                                    flipX = kf.optBoolean("flipX", false),
                                    easing = EasingCurve.fromString(kf.optString("easing", "LINEAR"))
                                )
                            )
                        }
                    }.sortedBy { it.timeMs }

                    add(
                        EmoteLayer(
                            id = obj.getString("id"),
                            startMs = obj.getLong("startMs"),
                            endMs = obj.getLong("endMs"),
                            zIndex = obj.optInt("zIndex", 0),
                            frames = frames,
                            fps = obj.optDouble("fps", 8.0).toFloat(),
                            playbackMode = FramePlaybackMode.fromString(obj.optString("playbackMode", "LOOP_FPS")),
                            widthDp = obj.optDouble("widthDp", 84.0).toFloat(),
                            heightDp = obj.optDouble("heightDp", 84.0).toFloat(),
                            anchorX = obj.optDouble("anchorX", 0.5).toFloat(),
                            anchorY = obj.optDouble("anchorY", 1.0).toFloat(),
                            flipWithSideDir = obj.optBoolean("flipWithSideDir", true),
                            parentLayerId = if (obj.has("parentLayerId") && !obj.isNull("parentLayerId")) {
                                obj.getString("parentLayerId").takeIf { it.isNotBlank() }
                            } else {
                                null
                            },
                            parentOffsetXdp = obj.optDouble("parentOffsetXdp", 0.0).toFloat(),
                            parentOffsetYdp = obj.optDouble("parentOffsetYdp", 0.0).toFloat(),
                            keyframes = keyframes
                        )
                    )
                }
            }
        }

        val segArr = root.optJSONArray("timeSegments")
        val timeSegments = buildList {
            if (segArr != null) {
                for (i in 0 until segArr.length()) {
                    val obj = segArr.getJSONObject(i)
                    add(
                        EmoteTimeSegment(
                            startMs = obj.getLong("startMs"),
                            endMs = obj.getLong("endMs"),
                            timeScale = obj.optDouble("timeScale", 1.0).toFloat().coerceIn(0.15f, 3.0f)
                        )
                    )
                }
            }
        }

        val pArr = root.optJSONArray("particleCues")
        val particleCues = buildList {
            if (pArr != null) {
                for (i in 0 until pArr.length()) {
                    val obj = pArr.getJSONObject(i)
                    add(
                        EmoteParticleCue(
                            id = obj.getString("id"),
                            type = ParticleType.fromString(obj.getString("type")),
                            startMs = obj.getLong("startMs"),
                            endMs = obj.getLong("endMs"),
                            zIndex = obj.optInt("zIndex", 10),
                            ratePerSec = obj.optDouble("ratePerSec", 0.0).toFloat(),
                            burstCount = obj.optInt("burstCount", 0),
                            screenXWeight = obj.optDouble("screenXWeight", 0.0).toFloat(),
                            sideScreenWeight = obj.optDouble("sideScreenWeight", 0.0).toFloat(),
                            screenYWeight = obj.optDouble("screenYWeight", 0.0).toFloat(),
                            petXWeight = obj.optDouble("petXWeight", 1.0).toFloat(),
                            petYWeight = obj.optDouble("petYWeight", 1.0).toFloat(),
                            dxDp = obj.optDouble("dxDp", 0.0).toFloat(),
                            dyDp = obj.optDouble("dyDp", 0.0).toFloat(),
                            spreadXdp = obj.optDouble("spreadXdp", 24.0).toFloat(),
                            spreadYdp = obj.optDouble("spreadYdp", 16.0).toFloat(),
                            respectSlowMotion = obj.optBoolean("respectSlowMotion", true)
                        )
                    )
                }
            }
        }

        val aArr = root.optJSONArray("audioCues")
        val audioCues = buildList {
            if (aArr != null) {
                for (i in 0 until aArr.length()) {
                    val obj = aArr.getJSONObject(i)
                    add(
                        EmoteAudioCue(
                            id = obj.getString("id"),
                            cueKey = obj.getString("cueKey"),
                            triggerMs = obj.getLong("triggerMs"),
                            assetPath = if (obj.has("assetPath") && !obj.isNull("assetPath")) obj.getString("assetPath") else null,
                            loop = obj.optBoolean("loop", false),
                            stopAtMs = if (obj.has("stopAtMs") && !obj.isNull("stopAtMs")) obj.getLong("stopAtMs") else null,
                            volume = obj.optDouble("volume", 0.85).toFloat()
                        )
                    )
                }
            }
        }

        return EmoteDefinition(
            id = id,
            title = title,
            petId = petId,
            durationMs = durationMs,
            layers = layers,
            timeSegments = timeSegments,
            particleCues = particleCues,
            audioCues = audioCues
        )
    }
}
