package com.petsonscreen.app.emote

import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class EmoteController(
    context: Context,
    private val onInvalidateFrame: () -> Unit,
    private val onEmoteEnded: (mascotInstanceKey: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val assetCache = EmoteAssetCache(appContext)
    private val particleSystem = EmoteParticleSystem()
    private val renderer = EmoteCanvasRenderer()
    private val audioPlayer = EmoteAudioPlayer(appContext)

    private val _hudState = MutableStateFlow(EmoteHudState())
    val hudState: StateFlow<EmoteHudState> = _hudState.asStateFlow()

    private var activeDefinition: EmoteDefinition? = null
    private var sortedZIndices: IntArray = IntArray(0)
    private var activeAnchorProvider: (() -> EmoteSceneAnchor)? = null
    private var fixedAnchor: EmoteSceneAnchor? = null

    private var activeMascotKey: String = ""
    private var simTimeMs: Double = 0.0
    private var lastFrameNanos: Long = 0L
    private var lastRenderNanos: Long = 0L
    private var lastPrefetchMs: Long = -1000L
    private var isPlaying: Boolean = false
    private var prepareJob: Job? = null

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isPlaying) return
            val def = activeDefinition ?: return

            if (lastFrameNanos == 0L) {
                lastFrameNanos = frameTimeNanos
                lastRenderNanos = frameTimeNanos
                onInvalidateFrame()
                Choreographer.getInstance().postFrameCallback(this)
                return
            }

            val targetIntervalNs = if (_hudState.value.is60Fps) 14_500_000L else 31_000_000L
            if (frameTimeNanos - lastRenderNanos < targetIntervalNs) {
                Choreographer.getInstance().postFrameCallback(this)
                return
            }

            val realDtSec = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0)
                .toFloat()
                .coerceIn(0.001f, 0.08f)
            lastFrameNanos = frameTimeNanos
            lastRenderNanos = frameTimeNanos

            val curSimMs = simTimeMs.toLong()
            val timeScale = resolveTimeScale(def.timeSegments, curSimMs)
            val simDtSec = realDtSec * timeScale
            simTimeMs += simDtSec * 1000.0

            val newSimMs = simTimeMs.toLong()
            val anchor = activeAnchorProvider?.invoke() ?: fixedAnchor
            if (anchor != null) {
                fixedAnchor = anchor
                particleSystem.step(def.particleCues, anchor, newSimMs, realDtSec, simDtSec)
            }
            audioPlayer.step(def.audioCues, newSimMs)

            if (newSimMs - lastPrefetchMs >= 350L) {
                lastPrefetchMs = newSimMs
                assetCache.prefetchLookahead(scope, def, newSimMs, lookaheadMs = 1200L)
            }

            _hudState.value = _hudState.value.copy(
                elapsedMs = newSimMs.coerceAtMost(def.durationMs)
            )
            onInvalidateFrame()

            if (newSimMs >= def.durationMs) {
                finishPlayback()
            } else {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    fun startEmote(
        emoteId: String,
        mascotInstanceKey: String,
        petId: Int,
        anchorProvider: () -> EmoteSceneAnchor
    ) {
        if (!EmoteRegistry.hasEmotes(petId)) return
        cancel(notifyEnded = true)

        activeMascotKey = mascotInstanceKey
        activeAnchorProvider = anchorProvider
        fixedAnchor = anchorProvider()
        val catalogEntry = EmoteRegistry.emotesForPet(petId).firstOrNull { it.id == emoteId }
            ?: EmoteRegistry.defaultEmoteForPet(petId)
            ?: return

        _hudState.value = _hudState.value.copy(
            isActive = true,
            isWarming = true,
            emoteId = catalogEntry.id,
            title = catalogEntry.title,
            mascotInstanceKey = mascotInstanceKey,
            petId = petId,
            elapsedMs = 0L,
            durationMs = catalogEntry.durationSec * 1000L
        )

        prepareJob = scope.launch {
            val definition = loadDefinition(catalogEntry.id)
            if (definition == null) {
                cancel(notifyEnded = true)
                return@launch
            }
            assetCache.warmInitialWindow(definition, windowMs = 800L)
            audioPlayer.prepareCuesAsync(scope, definition.id, definition.audioCues)

            activeDefinition = definition
            sortedZIndices = renderer.collectSortedZIndices(definition)
            particleSystem.reset()
            audioPlayer.resetPlayback()

            simTimeMs = 0.0
            lastFrameNanos = 0L
            lastRenderNanos = 0L
            lastPrefetchMs = -1000L
            isPlaying = true

            _hudState.value = _hudState.value.copy(
                isActive = true,
                isWarming = false,
                emoteId = definition.id,
                title = definition.title,
                elapsedMs = 0L,
                durationMs = definition.durationMs
            )

            Choreographer.getInstance().postFrameCallback(frameCallback)
        }
    }

    fun draw(canvas: Canvas) {
        if (!isPlaying) return
        val def = activeDefinition ?: return
        val anchor = activeAnchorProvider?.invoke() ?: fixedAnchor ?: return
        renderer.render(
            canvas = canvas,
            definition = def,
            sortedZIndices = sortedZIndices,
            assetCache = assetCache,
            particleSystem = particleSystem,
            anchor = anchor,
            simTimeMs = simTimeMs.toLong()
        )
    }

    fun toggleMute() {
        val next = !_hudState.value.isMuted
        audioPlayer.setMuted(next)
        _hudState.value = _hudState.value.copy(isMuted = next)
    }

    fun toggleFps() {
        _hudState.value = _hudState.value.copy(is60Fps = !_hudState.value.is60Fps)
    }

    fun isMascotPaused(instanceKey: String): Boolean {
        return _hudState.value.isActive && _hudState.value.mascotInstanceKey == instanceKey
    }

    fun cancel(notifyEnded: Boolean = true) {
        val prevKey = activeMascotKey
        val wasActive = _hudState.value.isActive
        prepareJob?.cancel()
        prepareJob = null
        isPlaying = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        audioPlayer.stopAllActive()
        particleSystem.reset()
        assetCache.clear()
        activeDefinition = null
        sortedZIndices = IntArray(0)
        activeMascotKey = ""
        activeAnchorProvider = null
        fixedAnchor = null
        _hudState.value = EmoteHudState(
            isMuted = _hudState.value.isMuted,
            is60Fps = _hudState.value.is60Fps
        )
        onInvalidateFrame()
        if (notifyEnded && wasActive && prevKey.isNotEmpty()) {
            onEmoteEnded(prevKey)
        }
    }

    private fun finishPlayback() {
        cancel(notifyEnded = true)
    }

    fun release() {
        cancel(notifyEnded = false)
        audioPlayer.release()
        scope.cancel()
    }

    private suspend fun loadDefinition(emoteId: String): EmoteDefinition? =
        withContext(Dispatchers.IO) {
            runCatching {
                val raw = appContext.assets.open("emotes/$emoteId/timeline.json")
                    .bufferedReader()
                    .use { it.readText() }
                EmoteTimelineParser.parse(raw)
            }.getOrNull()
        }

    companion object {
        fun computeBestSceneAnchor(
            screenWidth: Float,
            screenHeight: Float,
            density: Float,
            petX: Float,
            petY: Float,
            petSpriteSizePx: Float
        ): EmoteSceneAnchor {
            val petCenterX = (petX + petSpriteSizePx * 0.5f).coerceIn(
                petSpriteSizePx * 0.5f,
                (screenWidth - petSpriteSizePx * 0.5f).coerceAtLeast(petSpriteSizePx * 0.5f)
            )
            val petGroundY = (petY + petSpriteSizePx).coerceIn(
                petSpriteSizePx,
                screenHeight.coerceAtLeast(petSpriteSizePx)
            )
            val sideDir = if (petCenterX <= screenWidth * 0.5f) 1 else -1
            return EmoteSceneAnchor(
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                density = density,
                petCenterX = petCenterX,
                petGroundY = petGroundY,
                sideDir = sideDir,
                petSpriteSizePx = petSpriteSizePx
            )
        }

        fun resolveTimeScale(segments: List<EmoteTimeSegment>, simTimeMs: Long): Float {
            for (seg in segments) {
                if (simTimeMs in seg.startMs..seg.endMs) {
                    return seg.timeScale.coerceIn(0.15f, 3.0f)
                }
            }
            return 1.0f
        }
    }
}
