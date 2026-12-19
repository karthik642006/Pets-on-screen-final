package com.petsonscreen.app.emote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class EmoteAssetCache(context: Context) {

    private val appContext = context.applicationContext
    private val inFlight = ConcurrentHashMap.newKeySet<String>()

    private val lruCache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount.coerceAtLeast(1)
        }
    }

    suspend fun warmInitialWindow(definition: EmoteDefinition, windowMs: Long = 800L) {
        withContext(Dispatchers.IO) {
            val paths = collectFramesInWindow(definition, 0L, windowMs)
            paths.forEach { relPath ->
                loadIntoCache(definition.id, relPath)
            }
        }
    }

    fun prefetchLookahead(
        scope: CoroutineScope,
        definition: EmoteDefinition,
        currentTimeMs: Long,
        lookaheadMs: Long = 1200L
    ) {
        val paths = collectFramesInWindow(definition, currentTimeMs, currentTimeMs + lookaheadMs)
        if (paths.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            paths.forEach { relPath ->
                val key = cacheKey(definition.id, relPath)
                if (lruCache.get(key) == null && inFlight.add(key)) {
                    try {
                        loadIntoCache(definition.id, relPath)
                    } finally {
                        inFlight.remove(key)
                    }
                }
            }
        }
    }

    fun getBitmap(emoteId: String, relPath: String): Bitmap? {
        val key = cacheKey(emoteId, relPath)
        lruCache.get(key)?.let { return it }
        // Fallback synchronous decode only if prefetch missed due to rapid jump
        return loadIntoCache(emoteId, relPath)
    }

    fun clear() {
        inFlight.clear()
        lruCache.evictAll()
    }

    private fun collectFramesInWindow(
        definition: EmoteDefinition,
        startMs: Long,
        endMs: Long
    ): List<String> {
        val needed = LinkedHashSet<String>()
        for (layer in definition.layers) {
            if (layer.endMs >= startMs && layer.startMs <= endMs) {
                for (f in layer.frames) {
                    needed.add(f)
                }
            }
        }
        return needed.toList()
    }

    private fun loadIntoCache(emoteId: String, relPath: String): Bitmap? {
        val key = cacheKey(emoteId, relPath)
        lruCache.get(key)?.let { return it }
        val fullAssetPath = "emotes/$emoteId/$relPath"
        return runCatching {
            appContext.assets.open(fullAssetPath).use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                BitmapFactory.decodeStream(stream, null, opts)?.also { bmp ->
                    lruCache.put(key, bmp)
                }
            }
        }.getOrNull()
    }

    private fun cacheKey(emoteId: String, relPath: String): String = "$emoteId/$relPath"

    companion object {
        const val MAX_CACHE_BYTES: Int = 12 * 1024 * 1024 // 12 MB sliding LRU cap
    }
}
