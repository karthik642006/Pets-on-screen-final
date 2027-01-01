package com.petsonscreen.app.sprites

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import com.petsonscreen.app.characters.CharacterRigMeta
import com.petsonscreen.app.characters.CharacterRigPartMeta
import com.petsonscreen.app.model.WorldRegistry
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

data class CharacterRigAssets(
    val meta: CharacterRigMeta,
    val parts: Map<String, Bitmap>
)

object CharacterRigCache {

    private val rigCache = ConcurrentHashMap<Int, CharacterRigAssets>()
    private val inFlightWaiters = ConcurrentHashMap<Int, CopyOnWriteArrayList<() -> Unit>>()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val decodeExecutor = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "character-rig-loader").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
    }

    fun rigFolderAssetPath(variantIndex: Int): String {
        val safeIdx = WorldRegistry.normalizeVariant(WorldRegistry.ID_CHARACTERS, variantIndex)
        return "world/${WorldRegistry.ID_CHARACTERS}/rig_${safeIdx + 1}"
    }

    fun getRigCachedOrNull(variantIndex: Int): CharacterRigAssets? {
        val safeIdx = WorldRegistry.normalizeVariant(WorldRegistry.ID_CHARACTERS, variantIndex)
        return rigCache[safeIdx]
    }

    fun getRigFastOrQueue(
        context: Context,
        variantIndex: Int,
        onReady: () -> Unit
    ): CharacterRigAssets? {
        val safeIdx = WorldRegistry.normalizeVariant(WorldRegistry.ID_CHARACTERS, variantIndex)
        rigCache[safeIdx]?.let { return it }

        val existing = inFlightWaiters[safeIdx]
        if (existing != null) {
            existing.add(onReady)
            return null
        }

        val waiters = CopyOnWriteArrayList<() -> Unit>()
        waiters.add(onReady)
        val raced = inFlightWaiters.putIfAbsent(safeIdx, waiters)
        if (raced != null) {
            raced.add(onReady)
            return null
        }

        val appCtx = context.applicationContext
        decodeExecutor.execute {
            try {
                loadRigBlocking(appCtx, safeIdx)?.let { loaded ->
                    rigCache[safeIdx] = loaded
                }
            } finally {
                val toNotify = inFlightWaiters.remove(safeIdx)
                if (toNotify != null && toNotify.isNotEmpty()) {
                    mainHandler.post {
                        toNotify.forEach { cb -> cb() }
                    }
                }
            }
        }
        return null
    }

    fun trimMemory() {
        rigCache.clear()
    }

    private fun loadRigBlocking(context: Context, safeIdx: Int): CharacterRigAssets? {
        val folder = rigFolderAssetPath(safeIdx)
        val metaJson = runCatching {
            context.assets.open("$folder/rig_meta.json").bufferedReader().use { it.readText() }
        }.getOrNull() ?: return null

        val meta = runCatching { parseRigMetaJson(metaJson) }.getOrNull() ?: return null
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPremultiplied = true
        }
        val bitmaps = HashMap<String, Bitmap>(meta.parts.size)
        meta.parts.keys.forEach { partName ->
            val bmp = runCatching {
                context.assets.open("$folder/$partName.png").use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }.getOrNull()
            if (bmp != null) {
                bitmaps[partName] = bmp
            }
        }
        if (bitmaps.isEmpty()) return null
        return CharacterRigAssets(meta = meta, parts = bitmaps)
    }

    fun parseRigMetaJson(jsonStr: String): CharacterRigMeta {
        val root = JSONObject(jsonStr)
        val eyeL = root.getJSONArray("eyeLeft")
        val eyeR = root.getJSONArray("eyeRight")
        val mouth = root.getJSONArray("mouth")
        val skinArr = root.getJSONArray("skinRgb")
        val irisArr = root.getJSONArray("irisRgb")

        fun packRgb(arr: org.json.JSONArray): Int {
            val r = arr.optInt(0, 240).coerceIn(0, 255)
            val g = arr.optInt(1, 180).coerceIn(0, 255)
            val b = arr.optInt(2, 140).coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        val partsObj = root.getJSONObject("parts")
        val partsMap = LinkedHashMap<String, CharacterRigPartMeta>()
        val keys = partsObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val partJson = partsObj.getJSONObject(k)
            val bounds = partJson.getJSONArray("bounds")
            val pivot = partJson.getJSONArray("pivot")
            partsMap[k] = CharacterRigPartMeta(
                boundsLeft = bounds.getDouble(0).toFloat(),
                boundsTop = bounds.getDouble(1).toFloat(),
                boundsRight = bounds.getDouble(2).toFloat(),
                boundsBottom = bounds.getDouble(3).toFloat(),
                pivotX = pivot.getDouble(0).toFloat(),
                pivotY = pivot.getDouble(1).toFloat()
            )
        }

        return CharacterRigMeta(
            id = root.getInt("id"),
            name = root.getString("name"),
            gender = root.optString("gender", "M"),
            hasGlasses = root.optBoolean("hasGlasses", false),
            defaultClosedEyes = root.optBoolean("defaultClosedEyes", false),
            hasSkirt = root.optBoolean("hasSkirt", false),
            eyeLeftX = eyeL.getDouble(0).toFloat(),
            eyeLeftY = eyeL.getDouble(1).toFloat(),
            eyeRightX = eyeR.getDouble(0).toFloat(),
            eyeRightY = eyeR.getDouble(1).toFloat(),
            eyeRadiusFrac = root.optDouble("eyeRadiusFrac", 0.03).toFloat(),
            mouthX = mouth.getDouble(0).toFloat(),
            mouthY = mouth.getDouble(1).toFloat(),
            skinRgb = packRgb(skinArr),
            irisRgb = packRgb(irisArr),
            parts = partsMap
        )
    }
}
