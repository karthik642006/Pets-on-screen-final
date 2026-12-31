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
    private const val MAX_RAW_CACHE_BYTES = 18 * 1024 * 1024
    private const val MAX_SCALED_CACHE_BYTES = 20 * 1024 * 1024
    private const val MAX_COMPOSE_CACHE_BYTES = 14 * 1024 * 1024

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
    }

    fun getComposeFrameFastOrQueue(
        context: Context,
        componentId: String,
        variantIndex: Int,
        targetSizePx: Int = 256,
        onReady: () -> Unit
    ): ImageBitmap {
        val safeIdx = WorldRegistry.normalizeVariant(componentId, variantIndex)
        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${componentId}_${safeIdx}_$bucket"
        synchronized(composeCache) {
            composeCache.get(key)?.let { return it }
        }
        val appCtx = context.applicationContext
        val rawKey = "${componentId}_$safeIdx"
        val cachedRaw = rawBitmapCache.get(rawKey)
        if (cachedRaw != null) {
            if (bucket >= maxOf(cachedRaw.width, cachedRaw.height)) {
                val img = cachedRaw.asImageBitmap()
                synchronized(composeCache) { composeCache.put(key, img) }
                return img
            }
            enqueueAsync("wc_$key", onReady) {
                val scaled = getBitmapFrame(appCtx, componentId, safeIdx, bucket)
                val img = scaled.asImageBitmap()
                synchronized(composeCache) { composeCache.put(key, img) }
            }
            return cachedRaw.asImageBitmap()
        }
        enqueueAsync("wc_$key", onReady) {
            val raw = getRawBitmap(appCtx, componentId, safeIdx)
            val scaled = if (bucket >= maxOf(raw.width, raw.height)) {
                raw
            } else {
                getBitmapFrame(appCtx, componentId, safeIdx, bucket)
            }
            val img = scaled.asImageBitmap()
            synchronized(composeCache) { composeCache.put(key, img) }
        }
        return placeholderImageBitmap
    }

    fun getBitmapFrameFastOrQueue(
        context: Context,
        componentId: String,
        variantIndex: Int,
        targetSizePx: Int,
        onReady: () -> Unit
    ): Bitmap {
        val safeIdx = WorldRegistry.normalizeVariant(componentId, variantIndex)
        val appCtx = context.applicationContext
        val rawKey = "${componentId}_$safeIdx"
        if (targetSizePx <= 0) {
            rawBitmapCache.get(rawKey)?.let { return it }
            enqueueAsync("wr_$rawKey", onReady) {
                getRawBitmap(appCtx, componentId, safeIdx)
            }
            return placeholderBitmap
        }
        val bucket = resolveScaleBucket(targetSizePx)
        val key = "${componentId}_${safeIdx}_$bucket"
        scaledBitmapCache.get(key)?.let { return it }
        val cachedRaw = rawBitmapCache.get(rawKey)
        if (cachedRaw != null) {
            if (bucket >= maxOf(cachedRaw.width, cachedRaw.height)) return cachedRaw
            enqueueAsync("wb_$key", onReady) {
                getBitmapFrame(appCtx, componentId, safeIdx, bucket)
            }
            return cachedRaw
        }
        enqueueAsync("wb_$key", onReady) {
            val raw = getRawBitmap(appCtx, componentId, safeIdx)
            if (bucket < maxOf(raw.width, raw.height)) {
                getBitmapFrame(appCtx, componentId, safeIdx, bucket)
            }
        }
        return placeholderBitmap
    }

    private fun getBitmapFrame(
        context: Context,
        componentId: String,
        variantIndex: Int,
        bucket: Int
    ): Bitmap {
        val key = "${componentId}_${variantIndex}_$bucket"
        scaledBitmapCache.get(key)?.let { return it }
        val raw = getRawBitmap(context, componentId, variantIndex)
        val rawMax = maxOf(raw.width, raw.height)
        if (bucket >= rawMax) return raw
        val scaled = downscaleSmooth(raw, bucket)
        synchronized(scaledBitmapCache) {
            scaledBitmapCache.put(key, scaled)
        }
        return scaled
    }

    private fun getRawBitmap(context: Context, componentId: String, variantIndex: Int): Bitmap {
        val key = "${componentId}_$variantIndex"
        rawBitmapCache.get(key)?.let { return it }
        val path = WorldRegistry.assetPath(componentId, variantIndex)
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
