package com.petsonscreen.app.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.petsonscreen.app.emote.EmoteRegistry
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class RingAction(val label: String, val angleDeg: Float) {
    EMOTE("EMOTE", -90f),
    HOLD("HOLD", 0f),
    STOP("STOP", 52f),
    SETTINGS("SETTINGS", 128f),
    SPEAK("SPEAK", 180f)
}

enum class ActionRingTheme(
    val auraOuterColor: Int,
    val auraMidColor: Int,
    val rimLightColor: Int,
    val rimDarkColor: Int,
    val accentColor: Int,
    val medallionCoreColor: Int,
    val medallionEdgeColor: Int,
    val medallionBorderColor: Int,
    val textColor: Int
) {
    /** Royal Flame & Gold — inspired by the crimson-fire ring */
    FLAME(
        auraOuterColor = Color.argb(120, 224, 58, 12),
        auraMidColor = Color.argb(220, 255, 168, 34),
        rimLightColor = Color.rgb(255, 226, 138),
        rimDarkColor = Color.rgb(184, 118, 22),
        accentColor = Color.rgb(255, 112, 24),
        medallionCoreColor = Color.rgb(92, 26, 20),
        medallionEdgeColor = Color.rgb(42, 10, 10),
        medallionBorderColor = Color.rgb(238, 198, 106),
        textColor = Color.rgb(255, 232, 168)
    ),

    /** Frost Crystal & Sapphire — inspired by the icy-blue ring */
    FROST(
        auraOuterColor = Color.argb(115, 24, 152, 255),
        auraMidColor = Color.argb(220, 126, 222, 255),
        rimLightColor = Color.rgb(228, 248, 255),
        rimDarkColor = Color.rgb(74, 148, 204),
        accentColor = Color.rgb(86, 204, 255),
        medallionCoreColor = Color.rgb(34, 68, 104),
        medallionEdgeColor = Color.rgb(16, 36, 62),
        medallionBorderColor = Color.rgb(194, 232, 252),
        textColor = Color.rgb(234, 247, 255)
    ),

    /** Botanical Emerald & Rose — inspired by the floral vine ring */
    FLORAL(
        auraOuterColor = Color.argb(110, 96, 164, 68),
        auraMidColor = Color.argb(215, 178, 214, 102),
        rimLightColor = Color.rgb(236, 218, 142),
        rimDarkColor = Color.rgb(112, 136, 54),
        accentColor = Color.rgb(212, 46, 78),
        medallionCoreColor = Color.rgb(54, 86, 44),
        medallionEdgeColor = Color.rgb(28, 50, 24),
        medallionBorderColor = Color.rgb(228, 206, 122),
        textColor = Color.rgb(250, 240, 198)
    );

    companion object {
        fun forPet(petId: Int, override: String? = null): ActionRingTheme {
            when (override?.uppercase()) {
                "FLAME", "FIRE" -> return FLAME
                "FROST", "ICE" -> return FROST
                "FLORAL", "FLOWER" -> return FLORAL
            }
            return when (petId) {
                8, 7, 4 -> FLAME
                9, 2, 5 -> FROST
                1, 3, 6 -> FLORAL
                else -> when (petId % 3) {
                    0 -> FLORAL
                    1 -> FROST
                    else -> FLAME
                }
            }
        }
    }
}

data class RingEmoteOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val isCinematic: Boolean
)

fun buildRingEmoteOptions(petId: Int): List<RingEmoteOption> {
    val cinematic = EmoteRegistry.emotesForPet(petId).map { entry ->
        val shortLabel = when (entry.id) {
            EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND -> "Chopper Command"
            EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE -> "Inferno Ride"
            EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER -> "Supercar Shower"
            else -> entry.title
        }
        RingEmoteOption(
            id = entry.id,
            label = shortLabel,
            subtitle = "Cinematic • ${entry.durationSec}s",
            isCinematic = true
        )
    }
    val actions = listOf(
        RingEmoteOption("action_jump", "Jump", "Spring leap", false),
        RingEmoteOption("action_walk", "Walk", "Roam screen", false),
        RingEmoteOption("action_sit", "Sit", "Relax pose", false),
        RingEmoteOption("action_special", "Special", "Signature move", false),
        RingEmoteOption("action_special2", "Play", "Bonus animation", false)
    )
    return cinematic + actions
}

/**
 * Shared vector Canvas painter rendering the ornate Flame, Frost, or Floral radial
 * Action Ring and glowing medallion backdrops identically in Compose and Overlay windows.
 */
object ActionRingCanvasPainter {

    fun drawRingBackground(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        ringRadius: Float,
        theme: ActionRingTheme,
        phaseRad: Float
    ) {
        // Subtle soft backdrop scrim directly behind ring edge so icons pop on bright/dark apps
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, ringRadius * 1.32f,
                intArrayOf(
                    Color.argb(95, 10, 12, 18),
                    Color.argb(55, 10, 12, 18),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, ringRadius * 1.32f, scrimPaint)

        // Outer glowing halo
        val glowStroke = (ringRadius * 0.14f).coerceAtLeast(8f)
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = glowStroke
            color = theme.auraOuterColor
            maskFilter = BlurMaskFilter(glowStroke * 0.9f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawCircle(cx, cy, ringRadius, haloPaint)

        // Theme-specific decorative accents around the ring
        when (theme) {
            ActionRingTheme.FLAME -> drawFlameAccents(canvas, cx, cy, ringRadius, theme, phaseRad)
            ActionRingTheme.FROST -> drawFrostAccents(canvas, cx, cy, ringRadius, theme, phaseRad)
            ActionRingTheme.FLORAL -> drawFloralAccents(canvas, cx, cy, ringRadius, theme, phaseRad)
        }

        // Inner bright energy stroke
        val innerEnergy = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (ringRadius * 0.058f).coerceAtLeast(4f)
            color = theme.auraMidColor
        }
        canvas.drawCircle(cx, cy, ringRadius, innerEnergy)

        // Metallic gold/ice/vine double rim
        val rimRect = RectF(cx - ringRadius, cy - ringRadius, cx + ringRadius, cy + ringRadius)
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (ringRadius * 0.042f).coerceAtLeast(3f)
            shader = LinearGradient(
                rimRect.left, rimRect.top, rimRect.right, rimRect.bottom,
                intArrayOf(theme.rimLightColor, theme.rimDarkColor, theme.rimLightColor, theme.rimDarkColor),
                floatArrayOf(0f, 0.35f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, ringRadius, rimPaint)

        // Crisp hairline inner highlight
        val innerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = Color.argb(180, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, ringRadius - (ringRadius * 0.03f), innerLine)
    }

    private fun drawFlameAccents(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        ringRadius: Float,
        theme: ActionRingTheme,
        phaseRad: Float
    ) {
        val wispPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.accentColor
        }
        val tipPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(235, 255, 224, 118)
        }
        val count = 18
        for (i in 0 until count) {
            val baseAngle = (i.toFloat() / count) * (2f * PI.toFloat())
            val flicker = 0.85f + 0.25f * sin(phaseRad * 2f + i * 1.9f)
            val len = ringRadius * (0.14f + 0.08f * ((i % 3) / 2f)) * flicker
            val px = cx + cos(baseAngle) * ringRadius
            val py = cy + sin(baseAngle) * ringRadius
            val tx = cos(baseAngle + 0.14f) * (ringRadius + len) + cx
            val ty = sin(baseAngle + 0.14f) * (ringRadius + len) + cy
            val backAngle = baseAngle - 0.11f
            val path = Path().apply {
                moveTo(px, py)
                quadTo(
                    cx + cos(baseAngle - 0.03f) * (ringRadius + len * 0.6f),
                    cy + sin(baseAngle - 0.03f) * (ringRadius + len * 0.6f),
                    tx, ty
                )
                quadTo(
                    cx + cos(backAngle) * (ringRadius + len * 0.35f),
                    cy + sin(backAngle) * (ringRadius + len * 0.35f),
                    cx + cos(backAngle) * (ringRadius - ringRadius * 0.02f),
                    cy + sin(backAngle) * (ringRadius - ringRadius * 0.02f)
                )
                close()
            }
            wispPaint.alpha = (160 + (i % 3) * 32).coerceAtMost(240)
            canvas.drawPath(path, wispPaint)
            if (i % 2 == 0) {
                canvas.drawCircle(tx, ty, ringRadius * 0.018f, tipPaint)
            }
        }
    }

    private fun drawFrostAccents(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        ringRadius: Float,
        theme: ActionRingTheme,
        phaseRad: Float
    ) {
        val shardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = theme.accentColor
        }
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(230, 232, 250, 255)
        }
        val crystalAngles = listOf(-45f, 90f, -135f, 25f, 155f, -65f, -115f)
        for ((idx, deg) in crystalAngles.withIndex()) {
            val rad = deg * (PI.toFloat() / 180f)
            val pulse = 0.92f + 0.1f * sin(phaseRad + idx)
            val len = ringRadius * (if (idx < 3) 0.19f else 0.11f) * pulse
            val spread = 0.08f
            val bx = cx + cos(rad) * (ringRadius - ringRadius * 0.02f)
            val by = cy + sin(rad) * (ringRadius - ringRadius * 0.02f)
            val tipX = cx + cos(rad) * (ringRadius + len)
            val tipY = cy + sin(rad) * (ringRadius + len)
            val lx = cx + cos(rad - spread) * (ringRadius + len * 0.25f)
            val ly = cy + sin(rad - spread) * (ringRadius + len * 0.25f)
            val rx = cx + cos(rad + spread) * (ringRadius + len * 0.25f)
            val ry = cy + sin(rad + spread) * (ringRadius + len * 0.25f)
            val path = Path().apply {
                moveTo(bx, by)
                lineTo(lx, ly)
                lineTo(tipX, tipY)
                lineTo(rx, ry)
                close()
            }
            shardPaint.alpha = 205
            canvas.drawPath(path, shardPaint)
            val inner = Path().apply {
                moveTo(bx, by)
                lineTo(lx, ly)
                lineTo(tipX, tipY)
                close()
            }
            canvas.drawPath(inner, highlightPaint)
        }
    }

    private fun drawFloralAccents(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        ringRadius: Float,
        theme: ActionRingTheme,
        phaseRad: Float
    ) {
        val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.rgb(92, 148, 58)
        }
        val leafCount = 16
        for (i in 0 until leafCount) {
            val angle = (i.toFloat() / leafCount) * (2f * PI.toFloat())
            val sway = 0.03f * sin(phaseRad + i)
            val px = cx + cos(angle + sway) * (ringRadius + ringRadius * 0.06f)
            val py = cy + sin(angle + sway) * (ringRadius + ringRadius * 0.06f)
            val r = ringRadius * 0.055f
            canvas.save()
            canvas.translate(px, py)
            canvas.rotate((angle * 180f / PI.toFloat()) + if (i % 2 == 0) 35f else -35f)
            val leafPath = Path().apply {
                moveTo(-r, 0f)
                quadTo(0f, -r * 0.75f, r, 0f)
                quadTo(0f, r * 0.75f, -r, 0f)
                close()
            }
            canvas.drawPath(leafPath, leafPaint)
            canvas.restore()
        }

        val blooms = listOf(
            -130f to theme.accentColor,
            90f to theme.accentColor,
            -42f to Color.rgb(244, 152, 174),
            155f to Color.rgb(244, 152, 174),
            26f to Color.rgb(156, 102, 214),
            -156f to Color.rgb(156, 102, 214)
        )
        for ((deg, bloomColor) in blooms) {
            val rad = deg * (PI.toFloat() / 180f)
            val fx = cx + cos(rad) * (ringRadius + ringRadius * 0.035f)
            val fy = cy + sin(rad) * (ringRadius + ringRadius * 0.035f)
            val fr = ringRadius * 0.075f
            val petalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = bloomColor
            }
            for (p in 0 until 5) {
                val pa = p * (2f * PI.toFloat() / 5f)
                canvas.drawCircle(
                    fx + cos(pa) * (fr * 0.55f),
                    fy + sin(pa) * (fr * 0.55f),
                    fr * 0.52f,
                    petalPaint
                )
            }
            val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(252, 218, 112)
            }
            canvas.drawCircle(fx, fy, fr * 0.36f, centerPaint)
        }
    }

    fun drawMedallion(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        theme: ActionRingTheme,
        pressed: Boolean = false
    ) {
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy - radius * 0.25f, radius * 1.15f,
                intArrayOf(
                    if (pressed) theme.accentColor else theme.medallionCoreColor,
                    theme.medallionEdgeColor
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 0, 0, 0)
            maskFilter = BlurMaskFilter(radius * 0.25f, BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawCircle(cx, cy + radius * 0.08f, radius, shadowPaint)
        canvas.drawCircle(cx, cy, radius, fillPaint)

        // Outer metallic border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (radius * 0.1f).coerceAtLeast(2.2f)
            color = theme.medallionBorderColor
        }
        canvas.drawCircle(cx, cy, radius, borderPaint)

        // Subtle inner rim shine
        val shinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            color = Color.argb(140, 255, 255, 255)
        }
        canvas.drawCircle(cx, cy, radius * 0.86f, shinePaint)
    }

    fun drawActionGlyph(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        action: RingAction,
        color: Int,
        isHeld: Boolean = false
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = (size * 0.1f).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val r = size * 0.42f

        when (action) {
            RingAction.EMOTE -> {
                // 4-point royal sparkle + small twin stars
                drawSparkle(canvas, cx, cy, r * 1.05f, fillPaint)
                drawSparkle(canvas, cx + r * 0.72f, cy - r * 0.58f, r * 0.38f, fillPaint)
                drawSparkle(canvas, cx - r * 0.62f, cy - r * 0.52f, r * 0.25f, fillPaint)
            }
            RingAction.HOLD -> {
                if (isHeld) {
                    // Release / resume movement play triangle inside clean arc
                    val playPath = Path().apply {
                        moveTo(cx - r * 0.38f, cy - r * 0.72f)
                        lineTo(cx + r * 0.62f, cy)
                        lineTo(cx - r * 0.38f, cy + r * 0.72f)
                        close()
                    }
                    canvas.drawPath(playPath, fillPaint)
                    canvas.drawLine(cx - r * 0.68f, cy - r * 0.55f, cx - r * 0.68f, cy + r * 0.55f, paint)
                } else {
                    // Open palm hand icon
                    val palm = RectF(cx - r * 0.52f, cy - r * 0.05f, cx + r * 0.52f, cy + r * 0.82f)
                    canvas.drawRoundRect(palm, r * 0.35f, r * 0.35f, paint)
                    canvas.drawLine(cx - r * 0.42f, cy + r * 0.12f, cx - r * 0.42f, cy - r * 0.58f, paint)
                    canvas.drawLine(cx - r * 0.14f, cy - r * 0.05f, cx - r * 0.14f, cy - r * 0.85f, paint)
                    canvas.drawLine(cx + r * 0.14f, cy - r * 0.05f, cx + r * 0.14f, cy - r * 0.78f, paint)
                    canvas.drawLine(cx + r * 0.42f, cy + r * 0.05f, cx + r * 0.42f, cy - r * 0.52f, paint)
                    canvas.drawLine(cx - r * 0.52f, cy + r * 0.4f, cx - r * 0.86f, cy + r * 0.02f, paint)
                }
            }
            RingAction.STOP -> {
                val rect = RectF(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f)
                canvas.drawRoundRect(rect, r * 0.22f, r * 0.22f, paint)
            }
            RingAction.SETTINGS -> {
                // Crisp gear icon
                val outerR = r * 0.88f
                val innerR = r * 0.64f
                val gearPath = Path()
                val teeth = 8
                for (i in 0 until teeth * 2) {
                    val a = i * (PI.toFloat() / teeth)
                    val rad = if (i % 2 == 0) outerR else innerR
                    val px = cx + cos(a) * rad
                    val py = cy + sin(a) * rad
                    if (i == 0) gearPath.moveTo(px, py) else gearPath.lineTo(px, py)
                }
                gearPath.close()
                canvas.drawPath(gearPath, paint)
                canvas.drawCircle(cx, cy, r * 0.28f, paint)
            }
            RingAction.SPEAK -> {
                // Classic studio microphone icon
                val capsule = RectF(cx - r * 0.34f, cy - r * 0.86f, cx + r * 0.34f, cy + r * 0.08f)
                canvas.drawRoundRect(capsule, r * 0.34f, r * 0.34f, paint)
                val arcRect = RectF(cx - r * 0.64f, cy - r * 0.38f, cx + r * 0.64f, cy + r * 0.44f)
                canvas.drawArc(arcRect, 0f, 180f, false, paint)
                canvas.drawLine(cx, cy + r * 0.44f, cx, cy + r * 0.86f, paint)
                canvas.drawLine(cx - r * 0.42f, cy + r * 0.86f, cx + r * 0.42f, cy + r * 0.86f, paint)
            }
        }
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
        val path = Path().apply {
            moveTo(cx, cy - r)
            quadTo(cx, cy, cx + r, cy)
            quadTo(cx, cy, cx, cy + r)
            quadTo(cx, cy, cx - r, cy)
            quadTo(cx, cy, cx, cy - r)
            close()
        }
        canvas.drawPath(path, paint)
    }
}
