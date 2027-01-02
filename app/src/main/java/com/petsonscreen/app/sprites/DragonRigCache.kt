package com.petsonscreen.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import com.petsonscreen.app.dragons.DragonClipAnchors
import com.petsonscreen.app.dragons.DragonClipKind
import com.petsonscreen.app.dragons.DragonClipSpec
import com.petsonscreen.app.dragons.DragonSheetMeta
import com.petsonscreen.app.model.WorldRegistry
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

data class DragonVariantAssets(
    val variantIndex: Int,
    val meta: DragonSheetMeta,
    val sheetBitmap: Bitmap,
    private val cellRects: List<Rect>
) {
    fun srcRectFor(clip: DragonClipKind, clipFrameIndex: Int): Rect {
        val clipSpec = meta.clipSpecFor(clip)
        val sheetIdx = clipSpec.sheetFrameAt(clipFrameIndex).coerceIn(0, (cellRects.size - 1).coerceAtLeast(0))
        return cellRects[sheetIdx]
    }
}

object DragonRigCache {

    const val SHEETS_FOLDER = "world/dragons/sheets"
    const val META_FILENAME = "dragon_sheet_meta.json"

    @Volatile
    private var cachedMeta: DragonSheetMeta? = null
    private val variantCache = ConcurrentHashMap<Int, DragonVariantAssets>()
    private val loadingVariants = ConcurrentHashMap.newKeySet<Int>()
    private val waitersByVariant = ConcurrentHashMap<Int, CopyOnWriteArrayList<() -> Unit>>()
    private val mainHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    private val decodeExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "dragon-sheet-loader").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }

    fun sheetAssetPath(variantIndex: Int): String {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_DRAGONS, variantIndex)
        return "$SHEETS_FOLDER/dragon_$safe.png"
    }

    fun getRigCachedOrNull(variantIndex: Int = 0): DragonVariantAssets? {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_DRAGONS, variantIndex)
        return variantCache[safe]
    }

    fun getRigFastOrQueue(
        context: Context,
        variantIndex: Int = 0,
        onReady: () -> Unit
    ): DragonVariantAssets? {
        val safe = WorldRegistry.normalizeVariant(WorldRegistry.ID_DRAGONS, variantIndex)
        variantCache[safe]?.let { return it }

        waitersByVariant.getOrPut(safe) { CopyOnWriteArrayList() }.add(onReady)
        if (!loadingVariants.add(safe)) {
            return null
        }

        val appCtx = context.applicationContext
        decodeExecutor.execute {
            try {
                loadVariantBlocking(appCtx, safe)?.let { loaded ->
                    variantCache[safe] = loaded
                }
            } finally {
                loadingVariants.remove(safe)
                val callbacks = waitersByVariant.remove(safe)?.toList().orEmpty()
                if (callbacks.isNotEmpty()) {
                    mainHandler.post {
                        callbacks.forEach { cb -> cb() }
                    }
                }
            }
        }
        return null
    }

    fun trimMemory() {
        variantCache.clear()
    }

    private fun loadMetaBlocking(context: Context): DragonSheetMeta {
        cachedMeta?.let { return it }
        val metaText = runCatching {
            context.assets.open("$SHEETS_FOLDER/$META_FILENAME").bufferedReader().use { it.readText() }
        }.getOrNull()
        val parsed = if (metaText != null) {
            runCatching { parseSheetMetaJson(metaText) }.getOrDefault(DragonSheetMeta())
        } else {
            DragonSheetMeta()
        }
        cachedMeta = parsed
        return parsed
    }

    private fun loadVariantBlocking(context: Context, safeVariant: Int): DragonVariantAssets? {
        val meta = loadMetaBlocking(context)
        val path = sheetAssetPath(safeVariant)
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = true
        }
        val bmp = runCatching {
            context.assets.open(path).use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }.getOrNull() ?: return null

        val rects = buildList(meta.totalFrames) {
            for (f in 0 until meta.totalFrames) {
                val r = f / meta.cols.coerceAtLeast(1)
                val c = f % meta.cols.coerceAtLeast(1)
                val left = c * meta.cellW
                val top = r * meta.cellH
                add(Rect(left, top, left + meta.cellW, top + meta.cellH))
            }
        }
        return DragonVariantAssets(
            variantIndex = safeVariant,
            meta = meta,
            sheetBitmap = bmp,
            cellRects = rects
        )
    }

    fun parseSheetMetaJson(jsonStr: String): DragonSheetMeta {
        val root = JSONObject(jsonStr)
        val cols = root.optInt("cols", 8).coerceAtLeast(1)
        val rows = root.optInt("rows", 6).coerceAtLeast(1)
        val totalFrames = root.optInt("totalFrames", 46).coerceAtLeast(1)
        val cellW = root.optInt("cellW", 382).coerceAtLeast(1)
        val cellH = root.optInt("cellH", 156).coerceAtLeast(1)

        val defaultClips = DragonSheetMeta.defaultClips()
        val parsedClips = HashMap<DragonClipKind, DragonClipSpec>(DragonClipKind.entries.size)
        val clipsObj = root.optJSONObject("clips")
        for (clip in DragonClipKind.entries) {
            val def = defaultClips[clip] ?: DragonClipSpec(clip.frameIndices, clip.defaultFps)
            val cObj = clipsObj?.optJSONObject(clip.key)
            if (cObj == null) {
                parsedClips[clip] = def
                continue
            }
            val arr = cObj.optJSONArray("indices")
            val indices = if (arr != null && arr.length() > 0) {
                IntArray(arr.length()) { idx -> arr.optInt(idx, 0).coerceIn(0, totalFrames - 1) }
            } else {
                def.indices
            }
            val fps = cObj.optDouble("fps", def.fps.toDouble()).toFloat().coerceAtLeast(1f)
            parsedClips[clip] = DragonClipSpec(indices = indices, fps = fps)
        }

        val defaultAnchors = DragonSheetMeta.defaultAnchors()
        val parsedAnchors = HashMap<DragonClipKind, DragonClipAnchors>(DragonClipKind.entries.size)
        val anchorsObj = root.optJSONObject("anchors")
        for (clip in DragonClipKind.entries) {
            val def = defaultAnchors[clip] ?: DragonClipAnchors()
            val cObj = anchorsObj?.optJSONObject(clip.key)
            if (cObj == null) {
                parsedAnchors[clip] = def
                continue
            }
            fun pair(name: String, dx: Float, dy: Float): Pair<Float, Float> {
                val arr = cObj.optJSONArray(name) ?: return dx to dy
                if (arr.length() < 2) return dx to dy
                return arr.optDouble(0, dx.toDouble()).toFloat() to arr.optDouble(1, dy.toDouble()).toFloat()
            }
            val saddle = pair("saddle", def.saddleX, def.saddleY)
            val rein = pair("rein", def.reinX, def.reinY)
            val mouth = pair("mouth", def.mouthX, def.mouthY)
            val eye = pair("eye", def.eyeX, def.eyeY)
            parsedAnchors[clip] = DragonClipAnchors(
                saddleX = saddle.first,
                saddleY = saddle.second,
                reinX = rein.first,
                reinY = rein.second,
                mouthX = mouth.first,
                mouthY = mouth.second,
                eyeX = eye.first,
                eyeY = eye.second
            )
        }

        return DragonSheetMeta(
            cols = cols,
            rows = rows,
            totalFrames = totalFrames,
            cellW = cellW,
            cellH = cellH,
            clips = parsedClips,
            anchors = parsedAnchors
        )
    }
}
