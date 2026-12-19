package com.petsonscreen.app.emote

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin

class EmoteCanvasRenderer {

    private val bitmapPaint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
    )
    private val matrix = Matrix()
    private val localScratch = EvaluatedTransform()
    private val layerById = HashMap<String, EmoteLayer>(24)
    private val evaluatedById = HashMap<String, EvaluatedTransform>(24)
    private val visitingIds = HashSet<String>(8)
    private val transformPool = ArrayList<EvaluatedTransform>(24)
    private var poolCursor = 0

    private class EvaluatedTransform {
        var x: Float = 0f
        var y: Float = 0f
        var scale: Float = 1f
        var alpha: Float = 1f
        var rotationDeg: Float = 0f
        var effectiveFlipX: Boolean = false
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
        layerById.clear()
        evaluatedById.clear()
        visitingIds.clear()
        poolCursor = 0

        for (layer in definition.layers) {
            layerById[layer.id] = layer
        }

        for (z in sortedZIndices) {
            for (layer in definition.layers) {
                if (layer.zIndex != z) continue
                if (!isLayerActive(layer, simTimeMs, definition.durationMs)) continue
                if (layer.frames.isEmpty()) continue
                if (layer.parentLayerId == null && layer.keyframes.isEmpty()) continue

                val framePath = resolveFramePath(layer, simTimeMs)
                val bitmap = assetCache.getBitmap(definition.id, framePath) ?: continue

                val eval = resolveTransform(layer, anchor, simTimeMs, definition.durationMs) ?: continue
                if (eval.alpha <= 0.01f || eval.scale <= 0.01f) continue

                val targetW = layer.widthDp * anchor.density * eval.scale
                val targetH = layer.heightDp * anchor.density * eval.scale
                val sx = targetW / bitmap.width.toFloat().coerceAtLeast(1f)
                val sy = targetH / bitmap.height.toFloat().coerceAtLeast(1f)

                val pivotX = bitmap.width * layer.anchorX
                val pivotY = bitmap.height * layer.anchorY

                matrix.reset()
                matrix.postTranslate(-pivotX, -pivotY)
                matrix.postScale(if (eval.effectiveFlipX) -sx else sx, sy)
                if (eval.rotationDeg != 0f) {
                    matrix.postRotate(eval.rotationDeg)
                }
                matrix.postTranslate(eval.x, eval.y)

                bitmapPaint.alpha = (eval.alpha * 255f).toInt().coerceIn(0, 255)
                canvas.drawBitmap(bitmap, matrix, bitmapPaint)
            }
            particleSystem.drawParticlesAtZ(canvas, z, anchor.density)
        }
    }

    private fun isLayerActive(layer: EmoteLayer, simTimeMs: Long, durationMs: Long): Boolean {
        if (simTimeMs < layer.startMs) return false
        return if (layer.endMs >= durationMs) simTimeMs <= layer.endMs else simTimeMs < layer.endMs
    }

    private fun nextTransformSlot(): EvaluatedTransform {
        if (poolCursor >= transformPool.size) {
            transformPool.add(EvaluatedTransform())
        }
        return transformPool[poolCursor++]
    }

    private fun resolveTransform(
        layer: EmoteLayer,
        anchor: EmoteSceneAnchor,
        simTimeMs: Long,
        durationMs: Long
    ): EvaluatedTransform? {
        evaluatedById[layer.id]?.let { return it }

        val parentId = layer.parentLayerId
        if (parentId == null) {
            if (layer.keyframes.isEmpty()) return null
            val out = nextTransformSlot()
            evaluateKeyframes(layer, anchor, simTimeMs, out)
            val effectiveFlipX = (anchor.sideDir < 0 && layer.flipWithSideDir) xor out.effectiveFlipX
            out.effectiveFlipX = effectiveFlipX
            out.rotationDeg = out.rotationDeg * anchor.sideDir
            evaluatedById[layer.id] = out
            return out
        }

        if (!visitingIds.add(layer.id)) return null
        val parentLayer = layerById[parentId]
        val parentEval = if (parentLayer != null && isLayerActive(parentLayer, simTimeMs, durationMs)) {
            resolveTransform(parentLayer, anchor, simTimeMs, durationMs)
        } else {
            null
        }
        visitingIds.remove(layer.id)

        if (parentEval == null) {
            // Fallback to own keyframes if parent is missing/inactive on this frame
            if (layer.keyframes.isEmpty()) return null
            val out = nextTransformSlot()
            evaluateKeyframes(layer, anchor, simTimeMs, out)
            out.effectiveFlipX = (anchor.sideDir < 0 && layer.flipWithSideDir) xor out.effectiveFlipX
            out.rotationDeg = out.rotationDeg * anchor.sideDir
            evaluatedById[layer.id] = out
            return out
        }

        val out = nextTransformSlot()
        val childScale: Float
        val childAlpha: Float
        val childRot: Float
        val childFlipX: Boolean
        val childExtraDxDp: Float
        val childExtraDyDp: Float

        if (layer.keyframes.isNotEmpty()) {
            evaluateLocalChildKeyframes(layer, simTimeMs, localScratch)
            childScale = localScratch.scale
            childAlpha = localScratch.alpha
            childRot = localScratch.rotationDeg
            childFlipX = localScratch.effectiveFlipX
            childExtraDxDp = localScratch.x
            childExtraDyDp = localScratch.y
        } else {
            childScale = 1f
            childAlpha = 1f
            childRot = 0f
            childFlipX = false
            childExtraDxDp = 0f
            childExtraDyDp = 0f
        }

        val signX = if (parentEval.effectiveFlipX) -1f else 1f
        val localDx = (layer.parentOffsetXdp + childExtraDxDp) * anchor.density * parentEval.scale * signX
        val localDy = (layer.parentOffsetYdp + childExtraDyDp) * anchor.density * parentEval.scale
        val rad = Math.toRadians(parentEval.rotationDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()

        out.x = parentEval.x + localDx * cosR - localDy * sinR
        out.y = parentEval.y + localDx * sinR + localDy * cosR
        out.scale = parentEval.scale * childScale
        out.alpha = (parentEval.alpha * childAlpha).coerceIn(0f, 1f)
        out.rotationDeg = parentEval.rotationDeg + childRot * signX
        out.effectiveFlipX = parentEval.effectiveFlipX xor childFlipX

        evaluatedById[layer.id] = out
        return out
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

    private fun evaluateLocalChildKeyframes(
        layer: EmoteLayer,
        simTimeMs: Long,
        out: EvaluatedTransform
    ) {
        val kfs = layer.keyframes
        if (simTimeMs <= kfs.first().timeMs || kfs.size == 1) {
            val k = kfs.first()
            out.x = k.dxDp
            out.y = k.dyDp
            out.scale = k.scale
            out.alpha = k.alpha.coerceIn(0f, 1f)
            out.rotationDeg = k.rotationDeg
            out.effectiveFlipX = k.flipX
            return
        }
        if (simTimeMs >= kfs.last().timeMs) {
            val k = kfs.last()
            out.x = k.dxDp
            out.y = k.dyDp
            out.scale = k.scale
            out.alpha = k.alpha.coerceIn(0f, 1f)
            out.rotationDeg = k.rotationDeg
            out.effectiveFlipX = k.flipX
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
        out.x = lerp(k0.dxDp, k1.dxDp, t)
        out.y = lerp(k0.dyDp, k1.dyDp, t)
        out.scale = lerp(k0.scale, k1.scale, t)
        out.alpha = lerp(k0.alpha, k1.alpha, t).coerceIn(0f, 1f)
        out.rotationDeg = lerp(k0.rotationDeg, k1.rotationDeg, t)
        out.effectiveFlipX = if (rawT >= 1f) k1.flipX else k0.flipX
    }

    private fun evaluateKeyframes(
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
        out.effectiveFlipX = if (rawT >= 1f) k1.flipX else k0.flipX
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
        out.effectiveFlipX = kf.flipX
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
