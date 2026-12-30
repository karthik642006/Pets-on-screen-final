package com.petsonscreen.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.roundToInt

data class SpriteContentBounds(
    val leftFrac: Float,
    val topFrac: Float,
    val rightFrac: Float,
    val bottomFrac: Float
) {
    companion object {
        val FULL = SpriteContentBounds(0f, 0f, 1f, 1f)
    }
}

object PetSpriteCache {
    private const val MAX_RAW_CACHE_BYTES = 24 * 1024 * 1024
    private const val MAX_SCALED_CACHE_BYTES = 32 * 1024 * 1024
    private const val MAX_COMPOSE_CACHE_BYTES = 16 * 1024 * 1024
    private const val ALPHA_THRESHOLD = 16

    private val rawBitmapCache = object : LruCache<String, Bitmap>(MAX_RAW_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }
    private val contentBoundsCache = ConcurrentHashMap<String, SpriteContentBounds>()

    private val scaledBitmapCache = object : LruCache<String, Bitmap>(MAX_SCALED_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private val composeCache = object : LruCache<String, ImageBitmap>(MAX_COMPOSE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4).coerceAtLeast(1)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val inFlightWaiters = ConcurrentHashMap<String, CopyOnWriteArrayList<() -> Unit>>()
    private val placeholderBitmap: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }
    private val placeholderImageBitmap: ImageBitmap by lazy {
        placeholderBitmap.asImageBitmap()
    }
    private val scaleExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "pet-sprite-scaler").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }

    fun isPlaceholder(bmp: Bitmap): Boolean = bmp === placeholderBitmap

    private fun enqueueAsync(taskKey: String, onReady: () -> Unit, work: () -> Unit) {
        val existing = inFlightWaiters[taskKey]
        if (existing != null) {
            existing.add(onReady)
            return
        }
        val waiters = CopyOnWriteArrayList<() -> Unit>()
        waiters.add(onReady)
        val raced = inFlightWaiters.putIfAbsent(taskKey, waiters)
        if (raced != null) {
            raced.add(onReady)
            return
        }
        scaleExecutor.execute {
            try {
                work()
            } finally {
                val toNotify = inFlightWaiters.remove(taskKey)
                if (toNotify != null && toNotify.isNotEmpty()) {
                    mainHandler.post {
                        toNotify.forEach { cb -> cb() }
                    }
                }
            }
        }
    }

    fun trimMemory() {
        composeCache.evictAll()
        scaledBitmapCache.trimToSize(MAX_SCALED_CACHE_BYTES / 2)
        rawBitmapCache.trimToSize(MAX_RAW_CACHE_BYTES / 2)
    }

    fun clearPet(petId: Int) {
        val prefix = "${petId}_"
        rawBitmapCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach { rawBitmapCache.remove(it) }
        contentBoundsCache.keys.filter { it.startsWith(prefix) }.forEach { contentBoundsCache.remove(it) }
        synchronized(scaledBitmapCache) {
            scaledBitmapCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach {
                scaledBitmapCache.remove(it)
            }
        }
        synchronized(composeCache) {
            composeCache.snapshot().keys.filter { it.startsWith(prefix) }.forEach {
                composeCache.remove(it)
            }
        }
    }

    fun getContentBounds(context: Context, petId: Int, frameIndex: Int): SpriteContentBounds {
        val idx = frameIndex.coerceIn(0, 45)
        val key = "${petId}_$idx"
        return contentBoundsCache.getOrPut(key) {
            computeContentBounds(getRawBitmap(context, petId, idx))
        }
    }

    /**
     * Returns cached content bounds immediately without blocking the main thread,
     * or returns FULL and computes bounds asynchronously on the background pool.
     */
    fun getContentBoundsFastOrQueue(
        context: Context,
        petId: Int,
        frameIndex: Int,
        onReady: () -> Unit
    ): SpriteContentBounds {
        val idx = frameIndex.coerceIn(0, 45)
        val key = "${petId}_$idx"
        contentBoundsCache[key]?.let { return it }
        val appCtx = context.applicationContext
        enqueueAsync("cb_$key", onReady) {
            if (!contentBoundsCache.containsKey(key)) {
                contentBoundsCache[key] = computeContentBounds(getRawBitmap(appCtx, petId, idx))
            }
        }
        return SpriteContentBounds.FULL
    }

    fun getComposeFrame(
        context: Context,
        petId: Int,
        frameIndex: Int,
        targetSizePx: Int = 256
    ): ImageBitmap {
        val idx = frameIndex.coerceIn(0, 45)
        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${petId}_${idx}_$bucket"
        synchronized(composeCache) {
            composeCache.get(key)?.let { return it }
        }
        val imageBitmap = getBitmapFrame(context, petId, idx, bucket).asImageBitmap()
        synchronized(composeCache) {
            composeCache.put(key, imageBitmap)
        }
        return imageBitmap
    }

    fun getBitmapFrame(
        context: Context,
        petId: Int,
        frameIndex: Int,
        targetSizePx: Int = 0
    ): Bitmap {
        val idx = frameIndex.coerceIn(0, 45)
        if (targetSizePx <= 0) return getRawBitmap(context, petId, idx)

        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${petId}_${idx}_$bucket"
        // Hit the scaled cache before decoding a raw frame.
        scaledBitmapCache.get(key)?.let { return it }
        val raw = getRawBitmap(context, petId, idx)
        val rawMax = maxOf(raw.width, raw.height)
        if (bucket == rawMax) return raw
        val processed = if (bucket < rawMax) {
            downscaleCrisp(raw, bucket)
        } else {
            upscaleCrisp(raw, bucket, sharpenEdges = true)
        }
        synchronized(scaledBitmapCache) {
            scaledBitmapCache.put(key, processed)
        }
        return processed
    }

    /**
     * Returns an already-cached scaled Compose ImageBitmap immediately without blocking
     * the main thread. On a cache miss, returns an already-decoded raw frame (or a tiny
     * transparent placeholder if cold) while decoding, computing bounds, and scaling
     * on a background thread.
     */
    fun getComposeFrameFastOrQueue(
        context: Context,
        petId: Int,
        frameIndex: Int,
        targetSizePx: Int = 256,
        onReady: () -> Unit
    ): ImageBitmap {
        val idx = frameIndex.coerceIn(0, 45)
        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${petId}_${idx}_$bucket"
        synchronized(composeCache) {
            composeCache.get(key)?.let { return it }
        }
        val appCtx = context.applicationContext
        val rawKey = "${petId}_$idx"
        val cachedRaw = rawBitmapCache.get(rawKey)
        if (cachedRaw != null) {
            if (bucket == maxOf(cachedRaw.width, cachedRaw.height)) {
                val img = cachedRaw.asImageBitmap()
                synchronized(composeCache) { composeCache.put(key, img) }
                return img
            }
            enqueueAsync("c_$key", onReady) {
                if (!contentBoundsCache.containsKey(rawKey)) {
                    contentBoundsCache[rawKey] = computeContentBounds(cachedRaw)
                }
                val scaled = getBitmapFrame(appCtx, petId, idx, bucket)
                val img = scaled.asImageBitmap()
                synchronized(composeCache) { composeCache.put(key, img) }
            }
            return cachedRaw.asImageBitmap()
        }
        enqueueAsync("c_$key", onReady) {
            val raw = getRawBitmap(appCtx, petId, idx)
            if (!contentBoundsCache.containsKey(rawKey)) {
                contentBoundsCache[rawKey] = computeContentBounds(raw)
            }
            val scaled = if (bucket == maxOf(raw.width, raw.height)) {
                raw
            } else {
                getBitmapFrame(appCtx, petId, idx, bucket)
            }
            val img = scaled.asImageBitmap()
            synchronized(composeCache) { composeCache.put(key, img) }
        }
        return placeholderImageBitmap
    }

    /**
     * Returns an already-cached scaled Bitmap immediately without blocking the main thread.
     * On a cache miss, returns an already-decoded raw frame (or a tiny transparent placeholder
     * if cold) while decoding, computing bounds, and scaling on a background thread.
     */
    fun getBitmapFrameFastOrQueue(
        context: Context,
        petId: Int,
        frameIndex: Int,
        targetSizePx: Int,
        onReady: () -> Unit
    ): Bitmap {
        val idx = frameIndex.coerceIn(0, 45)
        val appCtx = context.applicationContext
        val rawKey = "${petId}_$idx"
        if (targetSizePx <= 0) {
            rawBitmapCache.get(rawKey)?.let { return it }
            enqueueAsync("r_$rawKey", onReady) {
                val raw = getRawBitmap(appCtx, petId, idx)
                if (!contentBoundsCache.containsKey(rawKey)) {
                    contentBoundsCache[rawKey] = computeContentBounds(raw)
                }
            }
            return placeholderBitmap
        }
        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${petId}_${idx}_$bucket"
        scaledBitmapCache.get(key)?.let { return it }
        val cachedRaw = rawBitmapCache.get(rawKey)
        if (cachedRaw != null) {
            if (bucket == maxOf(cachedRaw.width, cachedRaw.height)) return cachedRaw
            enqueueAsync("b_$key", onReady) {
                if (!contentBoundsCache.containsKey(rawKey)) {
                    contentBoundsCache[rawKey] = computeContentBounds(cachedRaw)
                }
                getBitmapFrame(appCtx, petId, idx, bucket)
            }
            return cachedRaw
        }
        enqueueAsync("b_$key", onReady) {
            val raw = getRawBitmap(appCtx, petId, idx)
            if (!contentBoundsCache.containsKey(rawKey)) {
                contentBoundsCache[rawKey] = computeContentBounds(raw)
            }
            if (bucket != maxOf(raw.width, raw.height)) {
                getBitmapFrame(appCtx, petId, idx, bucket)
            }
        }
        return placeholderBitmap
    }

    private fun resolveScaleBucket(targetSizePx: Int): Int {
        return when {
            targetSizePx <= 28 -> 24
            targetSizePx <= 56 -> 48
            targetSizePx <= 104 -> 96
            targetSizePx <= 160 -> 128
            targetSizePx <= 300 -> 256
            targetSizePx <= 560 -> 512
            targetSizePx <= 820 -> 768
            else -> 1024
        }
    }

    private fun getRawBitmap(context: Context, petId: Int, frameIndex: Int): Bitmap {
        val key = "${petId}_$frameIndex"
        rawBitmapCache.get(key)?.let { return it }
        val decoded = loadFromDiskOrFallback(context.applicationContext, petId, frameIndex)
        // Do not recycle evicted bitmaps: a visible frame may still hold a reference.
        return synchronized(rawBitmapCache) {
            rawBitmapCache.get(key) ?: decoded.also { rawBitmapCache.put(key, it) }
        }
    }

    private fun decodeOptions(): BitmapFactory.Options = BitmapFactory.Options().apply {
        inScaled = false
        inPreferredConfig = Bitmap.Config.ARGB_8888
        inPremultiplied = true
    }

    private fun loadFromDiskOrFallback(context: Context, petId: Int, frameIndex: Int): Bitmap {
        val frameNum = frameIndex + 1
        val opts = decodeOptions()
        if (petId in 1..999) {
            val path = "pets/$petId/shime$frameNum.png"
            try {
                context.assets.open(path).use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)?.let { return it }
                }
            } catch (_: Exception) {
                try {
                    context.assets.open("pets/$petId/shime1.png").use { stream ->
                        BitmapFactory.decodeStream(stream, null, opts)?.let { return it }
                    }
                } catch (_: Exception) {
                }
            }
        } else {
            val dir = File(context.filesDir, "pets/data_$petId")
            val frameFile = File(dir, "shime$frameNum.png")
            if (frameFile.exists()) {
                BitmapFactory.decodeFile(frameFile.absolutePath, opts)?.let { return it }
            }
            val fallbackFile = File(dir, "shime1.png")
            if (fallbackFile.exists()) {
                BitmapFactory.decodeFile(fallbackFile.absolutePath, opts)?.let { return it }
            }
        }
        return renderFallbackBitmap(petId, frameIndex)
    }

    private fun computeContentBounds(bmp: Bitmap): SpriteContentBounds {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return SpriteContentBounds.FULL
        val pixels = IntArray(w * h)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val a = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (a > ALPHA_THRESHOLD) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) return SpriteContentBounds.FULL
        return SpriteContentBounds(
            leftFrac = minX.toFloat() / w.toFloat(),
            topFrac = minY.toFloat() / h.toFloat(),
            rightFrac = (maxX + 1).toFloat() / w.toFloat(),
            bottomFrac = (maxY + 1).toFloat() / h.toFloat()
        )
    }

    /**
     * Progressive area-averaged halving downscaler with gentle alpha boost so tiny
     * 1 mm–8 mm sprites remain solid, readable, and unbroken instead of fading away.
     */
    private fun downscaleCrisp(src: Bitmap, targetMaxDim: Int): Bitmap {
        val sw = src.width
        val sh = src.height
        val rawMax = maxOf(sw, sh)
        if (sw <= 1 || sh <= 1 || targetMaxDim >= rawMax) return src

        var current = src
        var cw = sw
        var ch = sh
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

        // Halve progressively so high-frequency outlines are averaged cleanly (mipmap style)
        while (maxOf(cw, ch) > targetMaxDim * 2) {
            val nw = (cw / 2).coerceAtLeast(1)
            val nh = (ch / 2).coerceAtLeast(1)
            val step = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(step)
            canvas.drawBitmap(current, null, RectF(0f, 0f, nw.toFloat(), nh.toFloat()), paint)
            if (current !== src) current.recycle()
            current = step
            cw = nw
            ch = nh
        }

        val ratio = targetMaxDim.toFloat() / rawMax.toFloat()
        val dw = (sw * ratio).roundToInt().coerceAtLeast(1)
        val dh = (sh * ratio).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawBitmap(current, null, RectF(0f, 0f, dw.toFloat(), dh.toFloat()), paint)
        if (current !== src) current.recycle()

        // Boost faint outline alpha slightly so miniature 1 mm–5 mm silhouettes stay crisp & opaque
        val pixels = IntArray(dw * dh)
        out.getPixels(pixels, 0, dw, 0, 0, dw, dh)
        for (i in pixels.indices) {
            val c = pixels[i]
            val a = (c ushr 24) and 0xFF
            if (a in 24..225) {
                val boosted = (a * 1.25f).roundToInt().coerceIn(a, 255)
                pixels[i] = (boosted shl 24) or (c and 0x00FFFFFF)
            }
        }
        out.setPixels(pixels, 0, dw, 0, 0, dw, dh)
        return out
    }

    /**
     * Separable Catmull-Rom bicubic upscaler operating in premultiplied RGBA space
     * followed by a mild edge-preserving unsharp mask and crisp alpha tightening.
     * Prevents enlarged 128x128 sprites (up to 15 cm) from looking blurred or faded.
     */
    private fun upscaleCrisp(src: Bitmap, targetMaxDim: Int, sharpenEdges: Boolean): Bitmap {
        val sw = src.width
        val sh = src.height
        if (sw <= 1 || sh <= 1) return src
        val scale = targetMaxDim.toFloat() / maxOf(sw, sh).toFloat()
        val dw = (sw * scale).roundToInt().coerceAtLeast(sw)
        val dh = (sh * scale).roundToInt().coerceAtLeast(sh)

        val srcPixels = IntArray(sw * sh)
        src.getPixels(srcPixels, 0, sw, 0, 0, sw, sh)

        // Convert to premultiplied float channels: A, R, G, B in [0..255]
        val srcA = FloatArray(sw * sh)
        val srcR = FloatArray(sw * sh)
        val srcG = FloatArray(sw * sh)
        val srcB = FloatArray(sw * sh)
        for (i in srcPixels.indices) {
            val c = srcPixels[i]
            val a = ((c ushr 24) and 0xFF).toFloat()
            val af = a / 255f
            srcA[i] = a
            srcR[i] = ((c ushr 16) and 0xFF) * af
            srcG[i] = ((c ushr 8) and 0xFF) * af
            srcB[i] = (c and 0xFF) * af
        }

        // Precompute horizontal Catmull-Rom weights
        val xIdx0 = IntArray(dw)
        val xIdx1 = IntArray(dw)
        val xIdx2 = IntArray(dw)
        val xIdx3 = IntArray(dw)
        val xW0 = FloatArray(dw)
        val xW1 = FloatArray(dw)
        val xW2 = FloatArray(dw)
        val xW3 = FloatArray(dw)
        for (dx in 0 until dw) {
            val sx = ((dx + 0.5f) * sw / dw) - 0.5f
            val ix = kotlin.math.floor(sx).toInt()
            val t = sx - ix
            xIdx0[dx] = (ix - 1).coerceIn(0, sw - 1)
            xIdx1[dx] = ix.coerceIn(0, sw - 1)
            xIdx2[dx] = (ix + 1).coerceIn(0, sw - 1)
            xIdx3[dx] = (ix + 2).coerceIn(0, sw - 1)
            val t2 = t * t
            val t3 = t2 * t
            xW0[dx] = -0.5f * t + t2 - 0.5f * t3
            xW1[dx] = 1f - 2.5f * t2 + 1.5f * t3
            xW2[dx] = 0.5f * t + 2f * t2 - 1.5f * t3
            xW3[dx] = -0.5f * t2 + 0.5f * t3
        }

        // Horizontal pass (dw x sh)
        val tmpA = FloatArray(dw * sh)
        val tmpR = FloatArray(dw * sh)
        val tmpG = FloatArray(dw * sh)
        val tmpB = FloatArray(dw * sh)
        for (y in 0 until sh) {
            val sRow = y * sw
            val tRow = y * dw
            for (dx in 0 until dw) {
                val i0 = sRow + xIdx0[dx]
                val i1 = sRow + xIdx1[dx]
                val i2 = sRow + xIdx2[dx]
                val i3 = sRow + xIdx3[dx]
                val w0 = xW0[dx]
                val w1 = xW1[dx]
                val w2 = xW2[dx]
                val w3 = xW3[dx]
                tmpA[tRow + dx] = (srcA[i0] * w0 + srcA[i1] * w1 + srcA[i2] * w2 + srcA[i3] * w3).coerceIn(0f, 255f)
                tmpR[tRow + dx] = (srcR[i0] * w0 + srcR[i1] * w1 + srcR[i2] * w2 + srcR[i3] * w3).coerceIn(0f, 255f)
                tmpG[tRow + dx] = (srcG[i0] * w0 + srcG[i1] * w1 + srcG[i2] * w2 + srcG[i3] * w3).coerceIn(0f, 255f)
                tmpB[tRow + dx] = (srcB[i0] * w0 + srcB[i1] * w1 + srcB[i2] * w2 + srcB[i3] * w3).coerceIn(0f, 255f)
            }
        }

        // Vertical pass (dw x dh)
        val outA = FloatArray(dw * dh)
        val outR = FloatArray(dw * dh)
        val outG = FloatArray(dw * dh)
        val outB = FloatArray(dw * dh)
        for (dy in 0 until dh) {
            val sy = ((dy + 0.5f) * sh / dh) - 0.5f
            val iy = kotlin.math.floor(sy).toInt()
            val t = sy - iy
            val r0 = (iy - 1).coerceIn(0, sh - 1) * dw
            val r1 = iy.coerceIn(0, sh - 1) * dw
            val r2 = (iy + 1).coerceIn(0, sh - 1) * dw
            val r3 = (iy + 2).coerceIn(0, sh - 1) * dw
            val t2 = t * t
            val t3 = t2 * t
            val w0 = -0.5f * t + t2 - 0.5f * t3
            val w1 = 1f - 2.5f * t2 + 1.5f * t3
            val w2 = 0.5f * t + 2f * t2 - 1.5f * t3
            val w3 = -0.5f * t2 + 0.5f * t3
            val dRow = dy * dw
            for (dx in 0 until dw) {
                val i0 = r0 + dx
                val i1 = r1 + dx
                val i2 = r2 + dx
                val i3 = r3 + dx
                outA[dRow + dx] = (tmpA[i0] * w0 + tmpA[i1] * w1 + tmpA[i2] * w2 + tmpA[i3] * w3).coerceIn(0f, 255f)
                outR[dRow + dx] = (tmpR[i0] * w0 + tmpR[i1] * w1 + tmpR[i2] * w2 + tmpR[i3] * w3).coerceIn(0f, 255f)
                outG[dRow + dx] = (tmpG[i0] * w0 + tmpG[i1] * w1 + tmpG[i2] * w2 + tmpG[i3] * w3).coerceIn(0f, 255f)
                outB[dRow + dx] = (tmpB[i0] * w0 + tmpB[i1] * w1 + tmpB[i2] * w2 + tmpB[i3] * w3).coerceIn(0f, 255f)
            }
        }

        // Convert back to straight ARGB pixels with gentle edge-preserving sharpen & crisp alpha curve
        val outPixels = IntArray(dw * dh)
        val sharpAmount = if (sharpenEdges) 0.38f else 0f
        for (y in 0 until dh) {
            val row = y * dw
            val rowUp = (y - 1).coerceAtLeast(0) * dw
            val rowDn = (y + 1).coerceAtMost(dh - 1) * dw
            for (x in 0 until dw) {
                val i = row + x
                val rawA = outA[i]
                if (rawA < 6f) {
                    outPixels[i] = 0
                    continue
                }
                // Tighten smeared edge alpha so enlarged pets stay solid and never look faded
                val normA = (rawA / 255f).coerceIn(0f, 1f)
                val crispNormA = if (normA >= 0.80f) {
                    1f
                } else if (normA <= 0.14f) {
                    0f
                } else {
                    val s = (normA - 0.14f) / 0.66f
                    (s * s * (3f - 2f * s)).coerceIn(0f, 1f)
                }
                val finalA = (crispNormA * 255f).roundToInt().coerceIn(0, 255)
                if (finalA == 0) {
                    outPixels[i] = 0
                    continue
                }

                val invA = 255f / rawA
                var r = outR[i] * invA
                var g = outG[i] * invA
                var b = outB[i] * invA

                if (sharpAmount > 0f && x > 0 && x < dw - 1 && y > 0 && y < dh - 1) {
                    val l = row + x - 1
                    val rt = row + x + 1
                    val u = rowUp + x
                    val d = rowDn + x
                    val wSum = outA[l] + outA[rt] + outA[u] + outA[d]
                    if (wSum > 64f) {
                        val avgR = (outR[l] + outR[rt] + outR[u] + outR[d]) * 255f / wSum
                        val avgG = (outG[l] + outG[rt] + outG[u] + outG[d]) * 255f / wSum
                        val avgB = (outB[l] + outB[rt] + outB[u] + outB[d]) * 255f / wSum
                        r += (r - avgR) * sharpAmount
                        g += (g - avgG) * sharpAmount
                        b += (b - avgB) * sharpAmount
                    }
                }

                val ri = r.roundToInt().coerceIn(0, 255)
                val gi = g.roundToInt().coerceIn(0, 255)
                val bi = b.roundToInt().coerceIn(0, 255)
                outPixels[i] = (finalA shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }

        val out = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, dw, 0, 0, dw, dh)
        return out
    }

    private fun renderFallbackBitmap(petId: Int, frameIndex: Int): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bodyColor = when (petId) {
            1 -> Color.rgb(250, 247, 242)
            2 -> Color.rgb(58, 64, 78)
            3 -> Color.rgb(248, 244, 238)
            4 -> Color.rgb(218, 154, 92)
            5 -> Color.rgb(248, 246, 242)
            6 -> Color.rgb(107, 168, 120)
            7 -> Color.rgb(218, 108, 56)
            8 -> Color.rgb(245, 226, 178)
            9 -> Color.rgb(42, 46, 56)
            else -> Color.rgb(242, 235, 224)
        }
        val outlineColor = Color.rgb(32, 30, 36)
        val goldColor = Color.rgb(182, 141, 64)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = bodyColor
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outlineColor
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            style = Paint.Style.FILL
        }
        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (petId == 2 || petId == 9) goldColor else outlineColor
            style = Paint.Style.FILL
        }

        val bobY = when (frameIndex) {
            1, 2 -> -3f
            3, 21 -> -8f
            10, 25, 30, 31 -> 8f
            else -> 0f
        }

        // Ears
        val earL = Path().apply {
            moveTo(38f, 44f + bobY)
            lineTo(35f, 18f + bobY)
            lineTo(54f, 34f + bobY)
            close()
        }
        val earR = Path().apply {
            moveTo(70f, 34f + bobY)
            lineTo(86f, 18f + bobY)
            lineTo(86f, 44f + bobY)
            close()
        }
        canvas.drawPath(earL, fillPaint)
        canvas.drawPath(earL, strokePaint)
        canvas.drawPath(earR, fillPaint)
        canvas.drawPath(earR, strokePaint)

        // Body
        val bodyRect = RectF(44f, 68f + bobY, 86f, 106f + bobY)
        canvas.drawOval(bodyRect, fillPaint)
        canvas.drawOval(bodyRect, strokePaint)

        // Collar
        canvas.drawRoundRect(RectF(50f, 67f + bobY, 74f, 73f + bobY), 4f, 4f, accentPaint)

        // Head
        val headRect = RectF(34f, 28f + bobY, 88f, 74f + bobY)
        canvas.drawOval(headRect, fillPaint)
        canvas.drawOval(headRect, strokePaint)

        // Eyes facing left
        canvas.drawCircle(48f, 52f + bobY, 4f, eyePaint)
        canvas.drawCircle(68f, 52f + bobY, 4f, eyePaint)

        return bmp
    }
}
