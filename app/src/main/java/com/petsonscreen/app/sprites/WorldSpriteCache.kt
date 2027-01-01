package com.petsonscreen.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.petsonscreen.app.model.WorldRegistry
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import kotlin.math.roundToInt

object WorldSpriteCache {
    private const val MAX_RAW_CACHE_BYTES = 26 * 1024 * 1024
    private const val MAX_SCALED_CACHE_BYTES = 26 * 1024 * 1024
    private const val MAX_COMPOSE_CACHE_BYTES = 20 * 1024 * 1024

    private val rawBitmapCache = object : LruCache<String, Bitmap>(MAX_RAW_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    private val scaledBitmapCache = object : LruCache<String, Bitmap>(MAX_SCALED_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    private val composeCache = object : LruCache<String, ImageBitmap>(MAX_COMPOSE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            (value.width * value.height * 4).coerceAtLeast(1)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val inFlightWaiters = ConcurrentHashMap<String, CopyOnWriteArrayList<() -> Unit>>()
    private val sequencePreloadDone = ConcurrentHashMap<String, Boolean>()

    private val placeholderBitmap: Bitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }
    private val placeholderImageBitmap: ImageBitmap by lazy {
        placeholderBitmap.asImageBitmap()
    }

    private val decodeExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "world-sprite-loader").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }

    fun isPlaceholder(bmp: Bitmap): Boolean = bmp === placeholderBitmap

    fun trimMemory() {
        composeCache.evictAll()
        scaledBitmapCache.trimToSize(MAX_SCALED_CACHE_BYTES / 2)
        rawBitmapCache.trimToSize(MAX_RAW_CACHE_BYTES / 2)
        sequencePreloadDone.clear()
    }

    private fun resolveFramePath(componentId: String, variantIndex: Int, frameIndex: Int): String {
        return if (componentId == WorldRegistry.ID_BIRDS && frameIndex in 0 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
            WorldRegistry.birdFrameAssetPath(variantIndex, frameIndex)
        } else {
            WorldRegistry.assetPath(componentId, variantIndex)
        }
    }

    private fun resolveRawKey(componentId: String, variantIndex: Int, frameIndex: Int): String {
        return if (componentId == WorldRegistry.ID_BIRDS && frameIndex in 0 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
            "${componentId}_${variantIndex}_f$frameIndex"
        } else {
            "${componentId}_$variantIndex"
        }
    }

    fun getComposeFrameFastOrQueue(
        context: Context,
        componentId: String,
        variantIndex: Int,
        targetSizePx: Int = 256,
        frameIndex: Int = -1,
        onReady: () -> Unit
    ): ImageBitmap {
        val safeIdx = WorldRegistry.normalizeVariant(componentId, variantIndex)
        val safeFrame = if (componentId == WorldRegistry.ID_BIRDS && frameIndex >= 0) {
            ((frameIndex % WorldRegistry.BIRD_ANIM_FRAME_COUNT) + WorldRegistry.BIRD_ANIM_FRAME_COUNT) % WorldRegistry.BIRD_ANIM_FRAME_COUNT
        } else {
            -1
        }
        val bucket = resolveScaleBucket(targetSizePx)
        val rawKey = resolveRawKey(componentId, safeIdx, safeFrame)
        val key = "${rawKey}_$bucket"
        synchronized(composeCache) {
            composeCache.get(key)?.let { return it }
        }
        val appCtx = context.applicationContext
        if (safeFrame >= 0) {
            preloadBirdSequenceIfNeeded(appCtx, safeIdx, bucket, composeMode = true)
        }
        val cachedRaw = rawBitmapCache.get(rawKey)
        if (cachedRaw != null) {
            if (bucket >= maxOf(cachedRaw.width, cachedRaw.height)) {
                val img = cachedRaw.asImageBitmap()
                synchronized(composeCache) { composeCache.put(key, img) }
                return img
            }
            enqueueAsync("wc_$key", onReady) {
                val scaled = getBitmapFrame(appCtx, componentId, safeIdx, safeFrame, bucket)
                val img = scaled.asImageBitmap()
                synchronized(composeCache) { composeCache.put(key, img) }
            }
            return cachedRaw.asImageBitmap()
        }
        enqueueAsync("wc_$key", onReady) {
            val raw = getRawBitmap(appCtx, componentId, safeIdx, safeFrame)
            val scaled = if (bucket >= maxOf(raw.width, raw.height)) {
                raw
            } else {
                getBitmapFrame(appCtx, componentId, safeIdx, safeFrame, bucket)
            }
            val img = scaled.asImageBitmap()
            synchronized(composeCache) { composeCache.put(key, img) }
        }
        if (safeFrame >= 0) {
            findNearestCachedComposeFrame(safeIdx, safeFrame, bucket)?.let { return it }
        }
        return placeholderImageBitmap
    }

    fun getBitmapFrameFastOrQueue(
        context: Context,
        componentId: String,
        variantIndex: Int,
        targetSizePx: Int,
        frameIndex: Int = -1,
        onReady: () -> Unit
    ): Bitmap {
        val safeIdx = WorldRegistry.normalizeVariant(componentId, variantIndex)
        val safeFrame = if (componentId == WorldRegistry.ID_BIRDS && frameIndex >= 0) {
            ((frameIndex % WorldRegistry.BIRD_ANIM_FRAME_COUNT) + WorldRegistry.BIRD_ANIM_FRAME_COUNT) % WorldRegistry.BIRD_ANIM_FRAME_COUNT
        } else {
            -1
        }
        val appCtx = context.applicationContext
        val rawKey = resolveRawKey(componentId, safeIdx, safeFrame)
        if (targetSizePx <= 0) {
            rawBitmapCache.get(rawKey)?.let { return it }
            enqueueAsync("wr_$rawKey", onReady) {
                getRawBitmap(appCtx, componentId, safeIdx, safeFrame)
            }
            if (safeFrame >= 0) {
                findNearestCachedRawBitmap(safeIdx, safeFrame)?.let { return it }
            }
            return placeholderBitmap
        }
        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${rawKey}_$bucket"
        scaledBitmapCache.get(key)?.let { return it }
        if (safeFrame >= 0) {
            preloadBirdSequenceIfNeeded(appCtx, safeIdx, bucket, composeMode = false)
        }
        val cachedRaw = rawBitmapCache.get(rawKey)
        if (cachedRaw != null) {
            if (bucket >= maxOf(cachedRaw.width, cachedRaw.height)) return cachedRaw
            enqueueAsync("wb_$key", onReady) {
                getBitmapFrame(appCtx, componentId, safeIdx, safeFrame, bucket)
            }
            return cachedRaw
        }
        enqueueAsync("wb_$key", onReady) {
            val raw = getRawBitmap(appCtx, componentId, safeIdx, safeFrame)
            if (bucket < maxOf(raw.width, raw.height)) {
                getBitmapFrame(appCtx, componentId, safeIdx, safeFrame, bucket)
            }
        }
        if (safeFrame >= 0) {
            findNearestCachedBitmapFrame(safeIdx, safeFrame, bucket)?.let { return it }
        }
        return placeholderBitmap
    }

    private fun preloadBirdSequenceIfNeeded(
        appCtx: Context,
        variantIndex: Int,
        bucket: Int,
        composeMode: Boolean
    ) {
        val seqKey = "${variantIndex}_${bucket}_$composeMode"
        if (sequencePreloadDone.putIfAbsent(seqKey, true) != null) return
        decodeExecutor.execute {
            for (f in 0 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
                val frame = getBitmapFrame(appCtx, WorldRegistry.ID_BIRDS, variantIndex, f, bucket)
                if (composeMode && frame !== placeholderBitmap) {
                    val key = "${resolveRawKey(WorldRegistry.ID_BIRDS, variantIndex, f)}_$bucket"
                    synchronized(composeCache) {
                        if (composeCache.get(key) == null) {
                            composeCache.put(key, frame.asImageBitmap())
                        }
                    }
                }
            }
        }
    }

    private fun findNearestCachedComposeFrame(variantIndex: Int, frameIndex: Int, bucket: Int): ImageBitmap? {
        synchronized(composeCache) {
            for (offset in 1 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
                val prev = (frameIndex - offset + WorldRegistry.BIRD_ANIM_FRAME_COUNT) % WorldRegistry.BIRD_ANIM_FRAME_COUNT
                val key = "${resolveRawKey(WorldRegistry.ID_BIRDS, variantIndex, prev)}_$bucket"
                composeCache.get(key)?.let { return it }
            }
        }
        return null
    }

    private fun findNearestCachedBitmapFrame(variantIndex: Int, frameIndex: Int, bucket: Int): Bitmap? {
        for (offset in 1 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
            val prev = (frameIndex - offset + WorldRegistry.BIRD_ANIM_FRAME_COUNT) % WorldRegistry.BIRD_ANIM_FRAME_COUNT
            val rawKey = resolveRawKey(WorldRegistry.ID_BIRDS, variantIndex, prev)
            scaledBitmapCache.get("${rawKey}_$bucket")?.let { return it }
            rawBitmapCache.get(rawKey)?.let { return it }
        }
        return null
    }

    private fun findNearestCachedRawBitmap(variantIndex: Int, frameIndex: Int): Bitmap? {
        for (offset in 1 until WorldRegistry.BIRD_ANIM_FRAME_COUNT) {
            val prev = (frameIndex - offset + WorldRegistry.BIRD_ANIM_FRAME_COUNT) % WorldRegistry.BIRD_ANIM_FRAME_COUNT
            rawBitmapCache.get(resolveRawKey(WorldRegistry.ID_BIRDS, variantIndex, prev))?.let { return it }
        }
        return null
    }

    private fun getBitmapFrame(
        context: Context,
        componentId: String,
        variantIndex: Int,
        frameIndex: Int,
        bucket: Int
    ): Bitmap {
        val rawKey = resolveRawKey(componentId, variantIndex, frameIndex)
        val key = "${rawKey}_$bucket"
        scaledBitmapCache.get(key)?.let { return it }
        val raw = getRawBitmap(context, componentId, variantIndex, frameIndex)
        val rawMax = maxOf(raw.width, raw.height)
        if (bucket >= rawMax) return raw
        val scaled = downscaleSmooth(raw, bucket)
        synchronized(scaledBitmapCache) {
            scaledBitmapCache.put(key, scaled)
        }
        return scaled
    }

    private fun getRawBitmap(
        context: Context,
        componentId: String,
        variantIndex: Int,
        frameIndex: Int
    ): Bitmap {
        val key = resolveRawKey(componentId, variantIndex, frameIndex)
        rawBitmapCache.get(key)?.let { return it }
        val path = resolveFramePath(componentId, variantIndex, frameIndex)
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = true
        }
        val decoded = runCatching {
            context.assets.open(path).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull() ?: placeholderBitmap
        if (decoded !== placeholderBitmap) {
            synchronized(rawBitmapCache) {
                rawBitmapCache.get(key)?.let { return it }
                rawBitmapCache.put(key, decoded)
            }
        }
        return decoded
    }

    private fun downscaleSmooth(src: Bitmap, targetMaxDim: Int): Bitmap {
        val sw = src.width
        val sh = src.height
        val rawMax = maxOf(sw, sh)
        if (sw <= 1 || sh <= 1 || targetMaxDim >= rawMax) return src

        var current = src
        var cw = sw
        var ch = sh
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

        while (maxOf(cw, ch) > targetMaxDim * 2) {
            val nw = (cw / 2).coerceAtLeast(1)
            val nh = (ch / 2).coerceAtLeast(1)
            val step = Bitmap.createBitmap(nw, nh, Bitmap.Config.ARGB_8888)
            Canvas(step).drawBitmap(current, null, RectF(0f, 0f, nw.toFloat(), nh.toFloat()), paint)
            if (current !== src) current.recycle()
            current = step
            cw = nw
            ch = nh
        }

        val ratio = targetMaxDim.toFloat() / rawMax.toFloat()
        val dw = (sw * ratio).roundToInt().coerceAtLeast(1)
        val dh = (sh * ratio).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(current, null, RectF(0f, 0f, dw.toFloat(), dh.toFloat()), paint)
        if (current !== src) current.recycle()
        return out
    }

    private fun resolveScaleBucket(targetSizePx: Int): Int {
        return when {
            targetSizePx <= 64 -> 64
            targetSizePx <= 128 -> 128
            targetSizePx <= 256 -> 256
            targetSizePx <= 384 -> 384
            else -> 512
        }
    }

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
        decodeExecutor.execute {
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
}
