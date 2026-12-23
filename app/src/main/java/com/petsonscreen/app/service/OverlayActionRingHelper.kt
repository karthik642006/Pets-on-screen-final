package com.petsonscreen.app.service

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import com.petsonscreen.app.ui.components.ActionRingCanvasPainter
import com.petsonscreen.app.ui.components.ActionRingTheme
import com.petsonscreen.app.ui.components.RingAction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

class ActionRingOverlayView(
    context: Context,
    private val theme: ActionRingTheme,
    private val ringRadiusPx: Float,
    private val medallionRadiusPx: Float,
    private val isHeld: Boolean = false,
    private val onAction: (RingAction) -> Unit,
    private val onDismiss: () -> Unit
) : View(context) {

    private var pressedAction: RingAction? = null
    private val startTimeMs = SystemClock.uptimeMillis()

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.textColor
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }

    private fun medallionCenter(action: RingAction): Pair<Float, Float> {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val rad = action.angleDeg * (PI.toFloat() / 180f)
        return (cx + cos(rad) * ringRadiusPx) to (cy + sin(rad) * ringRadiusPx)
    }

    private fun hitTestAction(x: Float, y: Float): RingAction? {
        val hitRadius = medallionRadiusPx * 1.15f
        for (action in RingAction.entries) {
            val (mx, my) = medallionCenter(action)
            if (hypot(x - mx, y - my) <= hitRadius) {
                return action
            }
        }
        return null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width * 0.5f
        val cy = height * 0.5f
        val elapsedSec = (SystemClock.uptimeMillis() - startTimeMs) / 1000f
        val phaseRad = elapsedSec * 1.75f

        ActionRingCanvasPainter.drawRingBackground(
            canvas = canvas,
            cx = cx,
            cy = cy,
            ringRadius = ringRadiusPx,
            theme = theme,
            phaseRad = phaseRad
        )

        RingAction.entries.forEach { action ->
            val isReleaseToggle = action == RingAction.HOLD && isHeld
            val displayLabel = if (isReleaseToggle) "RELEASE" else action.label
            val (mx, my) = medallionCenter(action)
            ActionRingCanvasPainter.drawMedallion(
                canvas = canvas,
                cx = mx,
                cy = my,
                radius = medallionRadiusPx,
                theme = theme,
                pressed = action == pressedAction || isReleaseToggle
            )
            ActionRingCanvasPainter.drawActionGlyph(
                canvas = canvas,
                cx = mx,
                cy = my - medallionRadiusPx * 0.24f,
                size = medallionRadiusPx * 0.88f,
                action = action,
                color = theme.textColor,
                isHeld = isHeld
            )
            labelPaint.textSize = android.util.TypedValue.applyDimension(
                android.util.TypedValue.COMPLEX_UNIT_SP,
                if (action == RingAction.SETTINGS || isReleaseToggle) 9f else 10f,
                resources.displayMetrics
            )
            val maxLabelWidth = medallionRadiusPx * 1.65f
            val measuredWidth = labelPaint.measureText(displayLabel)
            if (measuredWidth > maxLabelWidth) {
                labelPaint.textSize *= maxLabelWidth / measuredWidth
            }
            canvas.drawText(displayLabel, mx, my + medallionRadiusPx * 0.54f, labelPaint)
        }

        // Glow does not need to redraw at the full display refresh rate.
        if (isShown && windowVisibility == VISIBLE) postInvalidateDelayed(33L)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedAction = hitTestAction(event.x, event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val nowHit = hitTestAction(event.x, event.y)
                if (nowHit != pressedAction) {
                    pressedAction = nowHit
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                val hit = hitTestAction(event.x, event.y)
                pressedAction = null
                invalidate()
                if (hit != null) {
                    onAction(hit)
                } else {
                    onDismiss()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedAction = null
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
