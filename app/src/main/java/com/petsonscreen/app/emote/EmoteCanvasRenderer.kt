package com.petsonscreen.app.emote

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint

class EmoteCanvasRenderer {

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = Matrix()
    private val evalOut = EvaluatedTransform()

    private class EvaluatedTransform {
        var x: Float = 0f
        var y: Float = 0f
        var scale: Float = 1f
        var alpha: Float = 1f
        var rotationDeg: Float = 0f
        var flipX: Boolean = false
    }

    fun collectSortedZIndices(definition: EmoteDefinition): IntArray {
        val set = HashSet<Int>(16)
        for (layer in definition.layers) set.add(layer.zIndex)
        for (cue in definition.particleCues) set.add(cue.zIndex)
        return set.toIntArray().apply { sort() }
    }

    fun render(
        canvas: Canvas,
        definition: EmoteDefinition,
        sortedZIndices: IntArray,
        assetCache: EmoteAssetCache,
        particleSystem: EmoteParticleSystem,
        anchor: EmoteSceneAnchor,
        simTimeMs: Long
    ) {
        for (z in sortedZIndices) {
            for (layer in definition.layers) {
                if (layer.zIndex != z) continue
                if (simTimeMs < layer.startMs || simTimeMs > layer.endMs) continue
                if (layer.frames.isEmpty() || layer.keyframes.isEmpty()) continue

                val framePath = resolveFramePath(layer, simTimeMs)
                val bitmap = assetCache.getBitmap(definition.id, framePath) ?: continue

                evaluateTransform(layer, anchor, simTimeMs, evalOut)
                if (evalOut.alpha <= 0.01f || evalOut.scale <= 0.01f) continue

                val targetW = layer.widthDp * anchor.density * evalOut.scale
                val targetH = layer.heightDp * anchor.density * evalOut.scale
                val sx = targetW / bitmap.width.toFloat().coerceAtLeast(1f)
                val sy = targetH / bitmap.height.toFloat().coerceAtLeast(1f)

                val effectiveFlipX = (anchor.sideDir < 0 && layer.flipWithSideDir) xor evalOut.flipX
                val pivotX = bitmap.width * layer.anchorX
                val pivotY = bitmap.height * layer.anchorY

                matrix.reset()
                matrix.postTranslate(-pivotX, -pivotY)
                matrix.postScale(if (effectiveFlipX) -sx else sx, sy)
                val rot = evalOut.rotationDeg * anchor.sideDir
                if (rot != 0f) {
                    matrix.postRotate(rot)
                }
                matrix.postTranslate(evalOut.x, evalOut.y)

                bitmapPaint.alpha = (evalOut.alpha * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(bitmap, matrix, bitmapPaint)
            }
            particleSystem.drawParticlesAtZ(canvas, z, anchor.density)
        }
    }

    private fun resolveFramePath(layer: EmoteLayer, simTimeMs: Long): String {
        val frames = layer.frames
        if (frames.size == 1) return frames[0]
        val localMs = (simTimeMs - layer.startMs).coerceAtLeast(0L)
        val rawIndex = ((localMs * layer.fps) / 1000f).toInt()
        val idx = when (layer.playbackMode) {
            FramePlaybackMode.LOOP_FPS -> rawIndex % frames.size
            FramePlaybackMode.ONCE_HOLD_LAST -> rawIndex.coerceIn(0, frames.lastIndex)
            FramePlaybackMode.PING_PONG -> {
                val period = (frames.size - 1) * 2
                val pos = rawIndex % period
                if (pos < frames.size) pos else period - pos
            }
        }
        return frames[idx]
    }

    private fun evaluateTransform(
        layer: EmoteLayer,
        anchor: EmoteSceneAnchor,
        simTimeMs: Long,
        out: EvaluatedTransform
    ) {
        val kfs = layer.keyframes
        if (simTimeMs <= kfs.first().timeMs || kfs.size == 1) {
            val k = kfs.first()
            applyKeyframe(k, anchor, out)
            return
        }
        if (simTimeMs >= kfs.last().timeMs) {
            val k = kfs.last()
            applyKeyframe(k, anchor, out)
            return
        }

        var k0 = kfs[0]
        var k1 = kfs[1]
        for (i in 0 until kfs.lastIndex) {
            if (simTimeMs >= kfs[i].timeMs && simTimeMs <= kfs[i + 1].timeMs) {
                k0 = kfs[i]
                k1 = kfs[i + 1]
                break
            }
        }

        val span = (k1.timeMs - k0.timeMs).coerceAtLeast(1L)
        val rawT = ((simTimeMs - k0.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        val t = k1.easing.evaluate(rawT)

        val x0 = computeX(k0, anchor)
        val x1 = computeX(k1, anchor)
        val y0 = computeY(k0, anchor)
        val y1 = computeY(k1, anchor)

        out.x = lerp(x0, x1, t)
        out.y = lerp(y0, y1, t)
        out.scale = lerp(k0.scale, k1.scale, t)
        out.alpha = lerp(k0.alpha, k1.alpha, t).coerceIn(0f, 1f)
        out.rotationDeg = lerp(k0.rotationDeg, k1.rotationDeg, t)
        out.flipX = if (rawT >= 1f) k1.flipX else k0.flipX
    }

    private fun applyKeyframe(
        kf: EmoteKeyframe,
        anchor: EmoteSceneAnchor,
        out: EvaluatedTransform
    ) {
        out.x = computeX(kf, anchor)
        out.y = computeY(kf, anchor)
        out.scale = kf.scale
        out.alpha = kf.alpha.coerceIn(0f, 1f)
        out.rotationDeg = kf.rotationDeg
        out.flipX = kf.flipX
    }

    private fun computeX(kf: EmoteKeyframe, anchor: EmoteSceneAnchor): Float {
        return (kf.screenXWeight + anchor.sideDir * kf.sideScreenWeight) * anchor.screenWidth +
            kf.petXWeight * anchor.petCenterX +
            anchor.sideDir * kf.dxDp * anchor.density
    }

    private fun computeY(kf: EmoteKeyframe, anchor: EmoteSceneAnchor): Float {
        return kf.screenYWeight * anchor.screenHeight +
            kf.petYWeight * anchor.petGroundY +
            kf.dyDp * anchor.density
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
