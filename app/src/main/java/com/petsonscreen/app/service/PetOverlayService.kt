package com.petsonscreen.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.petsonscreen.app.MainActivity
import com.petsonscreen.app.ai.PetBrain
import com.petsonscreen.app.ai.PetBrainAction
import com.petsonscreen.app.data.PetPreferencesRepository
import com.petsonscreen.app.emote.EmoteController
import com.petsonscreen.app.emote.EmoteHudState
import com.petsonscreen.app.emote.EmoteRegistry
import com.petsonscreen.app.engine.MascotInstance
import com.petsonscreen.app.engine.MascotState
import com.petsonscreen.app.engine.SpriteEdgeAlign
import com.petsonscreen.app.engine.TICK_MS
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.PetAppPreferences
import com.petsonscreen.app.model.PetCommandAction
import com.petsonscreen.app.model.PetScale
import com.petsonscreen.app.model.WorldMotionType
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.characters.CharacterAnimState
import com.petsonscreen.app.characters.CharacterAudioManager
import com.petsonscreen.app.characters.SiblingSpatialInfo
import com.petsonscreen.app.dragons.DragonFlightState
import com.petsonscreen.app.engine.DragonRidingCoordinator
import com.petsonscreen.app.sprites.CharacterCanvasRenderer
import com.petsonscreen.app.sprites.CharacterRigCache
import com.petsonscreen.app.sprites.DragonCanvasRenderer
import com.petsonscreen.app.sprites.DragonRigCache
import com.petsonscreen.app.sprites.PetSpriteCache
import com.petsonscreen.app.sprites.TreeEcosystemCanvasRenderer
import com.petsonscreen.app.sprites.WaterfallCanvasRenderer
import com.petsonscreen.app.sprites.WorldSpriteCache
import com.petsonscreen.app.ui.components.ActionRingTheme
import com.petsonscreen.app.ui.components.RingAction
import com.petsonscreen.app.ui.components.buildRingEmoteOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

class PetOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var repository: PetPreferencesRepository
    private lateinit var windowManager: WindowManager
    private lateinit var emoteController: EmoteController
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentPrefs = PetAppPreferences()
    private var isScreenOn = true
    private var lastCommandSeq = 0L
    private var lastEmoteSeq = 0L

    private val petViews = mutableListOf<OverlayPetEntry>()
    private val worldViews = mutableListOf<OverlayWorldEntry>()
    private val handledWorldRegrowSeqs = mutableMapOf<String, Long>()
    private val handledWorldActionSeqs = mutableMapOf<String, Long>()
    private val handledWorldDragonCmdSeqs = mutableMapOf<String, Long>()
    private val lastSavedWorldGrowths = mutableMapOf<String, Float>()
    private var quickMenuView: View? = null
    private var quickMenuDismissRunnable: Runnable? = null
    private var activeRingMascot: MascotInstance? = null
    private var activeMenuWorld: WorldInstance? = null
    private var ttsEngine: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private val petChat = com.petsonscreen.app.ai.PetChat()
    private var characterAudioManager: CharacterAudioManager? = null
    @Volatile
    private var petBrain: PetBrain? = null

    private var emoteCanvasView: EmoteOverlayCanvasView? = null
    private var emoteHudView: LinearLayout? = null
    private var emoteTitleText: TextView? = null
    private var emoteTimerText: TextView? = null
    private var emoteFpsButton: TextView? = null
    private var emoteMuteButton: TextView? = null

    private data class OverlayPetEntry(
        val mascot: MascotInstance,
        val view: PetOverlayView,
        val params: WindowManager.LayoutParams
    )

    private data class OverlayWorldEntry(
        val world: WorldInstance,
        val view: WorldOverlayView,
        val params: WindowManager.LayoutParams
    )

    private data class SafeBounds(
        val left: Int,
        val top: Int,
        val width: Int,
        val height: Int,
        val rawWidth: Int,
        val rawHeight: Int
    ) {
        val widthF: Float get() = width.toFloat()
        val heightF: Float get() = height.toFloat()
    }

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!isScreenOn || !currentPrefs.enabled || currentPrefs.petsHidden) return
            val safe = computeSafeDisplayBounds()
            val spritePx = computeSpriteSizePx(currentPrefs.size, safe)

            petViews.forEach { entry ->
                val isEmotePaused = emoteController.isMascotPaused(entry.mascot.instanceKey)
                val targetVisibility = if (isEmotePaused) View.INVISIBLE else View.VISIBLE
                if (entry.view.visibility != targetVisibility) {
                    entry.view.visibility = targetVisibility
                }
                if (!isEmotePaused) {
                    val previousX = entry.params.x
                    val previousY = entry.params.y
                    val sizeChanged = entry.params.width != spritePx || entry.params.height != spritePx
                    if (sizeChanged) {
                        entry.params.width = spritePx
                        entry.params.height = spritePx
                    }
                    entry.mascot.tick(safe.widthF, safe.heightF, spritePx.toFloat(), currentPrefs.speed)
                    entry.mascot.clampToBounds(safe.widthF, safe.heightF, spritePx.toFloat())
                    applySafeWindowPosition(entry, safe, spritePx)
                    if (sizeChanged || previousX != entry.params.x || previousY != entry.params.y) {
                        runCatching { windowManager.updateViewLayout(entry.view, entry.params) }
                    }
                    entry.view.invalidateIfSpriteChanged()
                }
            }

            val allWorldSiblings = worldViews.map { it.world }
            worldViews.forEach { entry ->
                val itemSizePx = WorldInstance.resolveItemSizePx(
                    baseSpriteSizePx = spritePx.toFloat(),
                    scaleMultiplier = entry.world.scaleMultiplier,
                    stageWidth = safe.widthF,
                    stageHeight = safe.heightF
                ).roundToInt().coerceAtLeast(16)
                val previousX = entry.params.x
                val previousY = entry.params.y
                val sizeChanged = entry.params.width != itemSizePx || entry.params.height != itemSizePx
                if (sizeChanged) {
                    entry.params.width = itemSizePx
                    entry.params.height = itemSizePx
                }
                entry.world.tickWithEnvironment(
                    playgroundWidth = safe.widthF,
                    playgroundHeight = safe.heightF,
                    itemSizePx = itemSizePx.toFloat(),
                    speed = currentPrefs.speed,
                    siblings = allWorldSiblings,
                    siblingBaseSpritePx = spritePx.toFloat()
                )
                entry.world.clampToBounds(safe.widthF, safe.heightF, itemSizePx.toFloat())
                entry.world.characterState?.drainAudioEvents()?.forEach { evt ->
                    characterAudioManager?.handleEvent(evt)
                }
                entry.world.dragonState?.drainAudioEvents()?.forEach { evt ->
                    characterAudioManager?.handleEvent(evt)
                }
                val isMountedRider = entry.world.characterState?.mountedDragonId != null
                val targetWorldVis = if (isMountedRider) View.INVISIBLE else View.VISIBLE
                if (entry.view.visibility != targetWorldVis) {
                    entry.view.visibility = targetWorldVis
                }
                if (entry.world.motionType == WorldMotionType.LIVING_TREE) {
                    val saved = lastSavedWorldGrowths[entry.world.instanceId] ?: entry.world.growthProgress
                    val hitFull = entry.world.growthProgress >= 0.999f && saved < 0.999f
                    if (hitFull || abs(entry.world.growthProgress - saved) >= 0.08f) {
                        lastSavedWorldGrowths[entry.world.instanceId] = entry.world.growthProgress
                        repository.setWorldInstanceGrowth(entry.world.instanceId, entry.world.growthProgress)
                    }
                }
                if (!isMountedRider) {
                    applySafeWorldWindowPosition(entry, safe, itemSizePx)
                    if (sizeChanged || previousX != entry.params.x || previousY != entry.params.y) {
                        runCatching { windowManager.updateViewLayout(entry.view, entry.params) }
                    }
                    entry.view.invalidate()
                }
            }
            mainHandler.postDelayed(this, TICK_MS)
        }
    }

    private val reshuffleRunnable = object : Runnable {
        override fun run() {
            if (isScreenOn && currentPrefs.enabled && !currentPrefs.petsHidden) {
                rebuildActivePets(forceReshuffle = true)
            }
            val intervalMs = currentPrefs.timeChange.coerceIn(1, 60) * 60_000L
            mainHandler.postDelayed(this, intervalMs)
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    mainHandler.removeCallbacks(tickRunnable)
                    emoteController.cancel(notifyEnded = true)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenOn = true
                    restartTickLoopIfNeeded()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = PetPreferencesRepository.getInstance(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        isScreenOn = pm.isInteractive

        emoteController = EmoteController(
            context = this,
            onInvalidateFrame = { emoteCanvasView?.invalidate() },
            onEmoteEnded = { _ ->
                removeEmoteOverlayWindows()
                petViews.forEach { it.view.visibility = View.VISIBLE }
            }
        )
        characterAudioManager = CharacterAudioManager(this)

        // Defer TextToSpeech IPC binding until actually needed so overlay windows draw immediately

        serviceScope.launch(Dispatchers.Default) {
            petBrain = runCatching { PetBrain(applicationContext) }.getOrNull()
        }

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)

        serviceScope.launch {
            emoteController.hudState.collectLatest { state ->
                if (state.isActive) {
                    ensureEmoteOverlayWindows()
                    updateEmoteHud(state)
                } else {
                    removeEmoteOverlayWindows()
                }
            }
        }

        serviceScope.launch {
            repository.state.collectLatest { prefs ->
                val prev = currentPrefs
                currentPrefs = prefs
                characterAudioManager?.setMuted(prefs.characterAudioMuted)
                characterAudioManager?.setVolume(prefs.characterAudioVolume)
                if (!prefs.enabled || !Settings.canDrawOverlays(this@PetOverlayService)) {
                    clearOverlayViews()
                    stopSelf()
                    return@collectLatest
                }
                updateNotification()
                if (prefs.petsHidden) {
                    clearOverlayViews()
                    mainHandler.removeCallbacks(tickRunnable)
                } else {
                    val rosterChanged = prev.slots != prefs.slots ||
                        prev.numberOnScreen != prefs.numberOnScreen ||
                        prev.selectedDisplayPetIds != prefs.selectedDisplayPetIds ||
                        prev.petsHidden != prefs.petsHidden ||
                        petViews.isEmpty()
                    if (rosterChanged) {
                        rebuildActivePets(forceReshuffle = false)
                    }
                    if (prev.worldInstances != prefs.worldInstances || prev.petsHidden != prefs.petsHidden) {
                        rebuildActiveWorldViews()
                    }
                    if (prev.timeChange != prefs.timeChange) {
                        scheduleReshuffle()
                    }
                    restartTickLoopIfNeeded()
                }
            }
        }

        serviceScope.launch {
            repository.commandEvents.collectLatest { cmd ->
                if (cmd != null && cmd.seq > lastCommandSeq) {
                    lastCommandSeq = cmd.seq
                    val safe = computeSafeDisplayBounds()
                    val spritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
                    petViews.forEach { entry ->
                        if (!emoteController.isMascotPaused(entry.mascot.instanceKey)) {
                            entry.mascot.applyCommand(cmd.action, safe.widthF, safe.heightF, spritePx)
                        }
                    }
                }
            }
        }

        serviceScope.launch {
            repository.emoteEvents.collectLatest { evt ->
                if (evt != null && evt.seq > lastEmoteSeq) {
                    lastEmoteSeq = evt.seq
                    val targetEntry = petViews.firstOrNull { it.mascot.petId == evt.targetPetId }
                    if (targetEntry != null) {
                        launchEmoteOnOverlayEntry(targetEntry, evt.emoteId)
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                repository.setEnabled(false)
                clearOverlayViews()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_HIDE -> {
                repository.setPetsHidden(!currentPrefs.petsHidden)
            }
            else -> {
                if (!Settings.canDrawOverlays(this) || !repository.state.value.enabled) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                currentPrefs = repository.state.value
                if (!currentPrefs.petsHidden && petViews.isEmpty()) {
                    rebuildActivePets(forceReshuffle = false)
                }
                if (!currentPrefs.petsHidden && worldViews.isEmpty() && currentPrefs.worldInstances.isNotEmpty()) {
                    rebuildActiveWorldViews()
                }
                scheduleReshuffle()
                restartTickLoopIfNeeded()
            }
        }
        return START_STICKY
    }

    override fun onLowMemory() {
        super.onLowMemory()
        PetSpriteCache.trimMemory()
        WorldSpriteCache.trimMemory()
        CharacterRigCache.trimMemory()
        DragonRigCache.trimMemory()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(screenReceiver) }
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        runCatching {
            ttsEngine?.stop()
            ttsEngine?.shutdown()
        }
        ttsEngine = null
        characterAudioManager?.release()
        characterAudioManager = null
        emoteController.release()
        clearOverlayViews()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!currentPrefs.enabled || currentPrefs.petsHidden || (petViews.isEmpty() && worldViews.isEmpty())) return
        val safe = computeSafeDisplayBounds()
        val spritePx = computeSpriteSizePx(currentPrefs.size, safe)
        petViews.forEach { entry ->
            entry.params.width = spritePx
            entry.params.height = spritePx
            entry.mascot.clampToBounds(safe.widthF, safe.heightF, spritePx.toFloat())
            applySafeWindowPosition(entry, safe, spritePx)
            runCatching { windowManager.updateViewLayout(entry.view, entry.params) }
            entry.view.invalidate()
        }
        worldViews.forEach { entry ->
            val itemSizePx = WorldInstance.resolveItemSizePx(
                spritePx.toFloat(), entry.world.scaleMultiplier, safe.widthF, safe.heightF
            ).roundToInt().coerceAtLeast(16)
            entry.params.width = itemSizePx
            entry.params.height = itemSizePx
            entry.world.clampToBounds(safe.widthF, safe.heightF, itemSizePx.toFloat())
            applySafeWorldWindowPosition(entry, safe, itemSizePx)
            runCatching { windowManager.updateViewLayout(entry.view, entry.params) }
            entry.view.invalidate()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun computeSafeDisplayBounds(): SafeBounds {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val rawBounds = metrics.bounds
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            )
            val left = insets.left.coerceAtLeast(0)
            val top = insets.top.coerceAtLeast(0)
            val safeW = (rawBounds.width() - insets.left - insets.right).coerceAtLeast(120)
            val safeH = (rawBounds.height() - insets.top - insets.bottom).coerceAtLeast(120)
            SafeBounds(
                left = left,
                top = top,
                width = safeW,
                height = safeH,
                rawWidth = rawBounds.width(),
                rawHeight = rawBounds.height()
            )
        } else {
            val dm = resources.displayMetrics
            val statusBarId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val statusBarPx = if (statusBarId > 0) resources.getDimensionPixelSize(statusBarId) else 0
            val safeH = (dm.heightPixels - statusBarPx).coerceAtLeast(120)
            SafeBounds(
                left = 0,
                top = statusBarPx,
                width = dm.widthPixels.coerceAtLeast(120),
                height = safeH,
                rawWidth = dm.widthPixels,
                rawHeight = dm.heightPixels
            )
        }
    }

    private fun applySafeWindowPosition(entry: OverlayPetEntry, safe: SafeBounds, spritePx: Int) {
        val maxX = (safe.left + safe.width - spritePx).coerceAtLeast(safe.left)
        val maxY = (safe.top + safe.height - spritePx).coerceAtLeast(safe.top)
        entry.params.x = (safe.left + entry.mascot.x.roundToInt()).coerceIn(safe.left, maxX)
        entry.params.y = (safe.top + entry.mascot.y.roundToInt()).coerceIn(safe.top, maxY)
    }

    private fun applySafeWorldWindowPosition(entry: OverlayWorldEntry, safe: SafeBounds, itemSizePx: Int) {
        val maxX = (safe.left + safe.width - itemSizePx).coerceAtLeast(safe.left)
        val maxY = (safe.top + safe.height - itemSizePx).coerceAtLeast(safe.top)
        entry.params.x = (safe.left + entry.world.x.roundToInt()).coerceIn(safe.left, maxX)
        entry.params.y = (safe.top + entry.world.y.roundToInt()).coerceIn(safe.top, maxY)
    }

    private fun computeSpriteSizePx(sizeMm: Float, safe: SafeBounds = computeSafeDisplayBounds()): Int {
        val rawPx = PetScale.mmToPx(sizeMm, resources.displayMetrics)
        val maxAllowed = (minOf(safe.width, safe.height) * 0.94f).roundToInt().coerceAtLeast(16)
        return rawPx.roundToInt().coerceIn(3, maxAllowed)
    }

    private fun scheduleReshuffle() {
        mainHandler.removeCallbacks(reshuffleRunnable)
        val intervalMs = currentPrefs.timeChange.coerceIn(1, 60) * 60_000L
        mainHandler.postDelayed(reshuffleRunnable, intervalMs)
    }

    private fun restartTickLoopIfNeeded() {
        mainHandler.removeCallbacks(tickRunnable)
        if (isScreenOn && currentPrefs.enabled && !currentPrefs.petsHidden && (petViews.isNotEmpty() || worldViews.isNotEmpty())) {
            mainHandler.post(tickRunnable)
        }
    }

    private fun clearPetViewsOnly() {
        petViews.forEach { entry ->
            runCatching { windowManager.removeView(entry.view) }
        }
        petViews.clear()
    }

    private fun clearWorldViewsOnly() {
        worldViews.forEach { entry ->
            runCatching { windowManager.removeView(entry.view) }
        }
        worldViews.clear()
    }

    private fun rebuildActivePets(forceReshuffle: Boolean) {
        if (!Settings.canDrawOverlays(this)) return
        val filled = currentPrefs.slots.filterNotNull()
        if (filled.isEmpty() || currentPrefs.petsHidden || !currentPrefs.enabled) {
            clearPetViewsOnly()
            return
        }

        val pinned = currentPrefs.resolvedDisplayPetIds()
        val existingIds = petViews.map { it.mascot.petId }
        val chosenIds = if (pinned != null) {
            if (existingIds == pinned) {
                return
            }
            pinned
        } else {
            val targetCount = minOf(currentPrefs.numberOnScreen, filled.size)
            if (!forceReshuffle && petViews.size == targetCount && existingIds.all { it in filled }) {
                return
            }
            filled.shuffled(Random.Default).take(targetCount)
        }

        dismissQuickMenu()
        emoteController.cancel(notifyEnded = false)
        removeEmoteOverlayWindows()
        clearPetViewsOnly()
        val safe = computeSafeDisplayBounds()
        val spritePx = computeSpriteSizePx(currentPrefs.size, safe)

        chosenIds.forEachIndexed { index, petId ->
            val startX = ((safe.widthF - spritePx) * ((index + 1f) / (chosenIds.size + 1f)))
                .coerceAtLeast(0f)
            val startY = (safe.heightF * 0.12f) + (index * 36f)
            val mascot = MascotInstance(
                instanceKey = "overlay_${index}_$petId",
                petId = petId,
                initialX = startX,
                initialY = startY
            )
            mascot.clampToBounds(safe.widthF, safe.heightF, spritePx.toFloat())
            val params = WindowManager.LayoutParams(
                spritePx,
                spritePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "PetOverlay_$petId"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                    isFitInsetsIgnoringVisibility = true
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                x = safe.left + mascot.x.roundToInt()
                y = safe.top + mascot.y.roundToInt()
            }
            val view = PetOverlayView(this, mascot, params)
            runCatching {
                windowManager.addView(view, params)
                petViews.add(OverlayPetEntry(mascot, view, params))
            }
        }
    }

    private fun rebuildActiveWorldViews() {
        if (!Settings.canDrawOverlays(this)) return
        val configs = currentPrefs.worldInstances
        if (configs.isEmpty() || currentPrefs.petsHidden || !currentPrefs.enabled) {
            clearWorldViewsOnly()
            return
        }
        val existingIds = worldViews.map { it.world.instanceId }
        val targetIds = configs.map { it.instanceId }
        if (existingIds == targetIds) {
            val safe = computeSafeDisplayBounds()
            val baseSpritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
            configs.forEach { cfg ->
                worldViews.firstOrNull { it.world.instanceId == cfg.instanceId }?.let { entry ->
                    entry.world.variantIndex = WorldRegistry.normalizeVariant(cfg.componentId, cfg.variantIndex)
                    entry.world.isHeld = cfg.isHeld
                    entry.world.isStopped = cfg.isStopped
                    entry.world.scaleMultiplier = WorldRegistry.clampScale(cfg.scaleMultiplier)
                    val prevSeq = handledWorldRegrowSeqs[cfg.instanceId] ?: cfg.growthResetSeq
                    if (cfg.growthResetSeq > prevSeq) {
                        entry.world.growthProgress = WorldRegistry.TREE_INITIAL_GROWTH
                        entry.world.isStopped = false
                        entry.world.treeEcosystem?.clearParticlesForReset()
                        lastSavedWorldGrowths[cfg.instanceId] = WorldRegistry.TREE_INITIAL_GROWTH
                    }
                    handledWorldRegrowSeqs[cfg.instanceId] = cfg.growthResetSeq
                    val prevActionSeq = handledWorldActionSeqs[cfg.instanceId] ?: cfg.actionTriggerSeq
                    if (cfg.actionTriggerSeq > prevActionSeq) {
                        entry.world.isStopped = false
                        entry.world.characterState?.triggerSignatureAction()
                    }
                    handledWorldActionSeqs[cfg.instanceId] = cfg.actionTriggerSeq
                    val prevDragonSeq = handledWorldDragonCmdSeqs[cfg.instanceId] ?: cfg.dragonCommandSeq
                    if (cfg.dragonCommandSeq > prevDragonSeq) {
                        entry.world.isStopped = false
                        val dState = entry.world.dragonState
                        if (dState != null) {
                            val dSizePx = WorldInstance.resolveItemSizePx(
                                baseSpritePx, entry.world.scaleMultiplier, safe.widthF, safe.heightF
                            )
                            val maxX = (safe.widthF - dSizePx).coerceAtLeast(0f)
                            val maxY = (safe.heightF - dSizePx).coerceAtLeast(0f)
                            val allWorlds = worldViews.map { it.world }
                            fun buildSibInfos() = allWorlds.filter { it.instanceId != entry.world.instanceId }.map { sib ->
                                val sPx = WorldInstance.resolveItemSizePx(baseSpritePx, sib.scaleMultiplier, safe.widthF, safe.heightF)
                                SiblingSpatialInfo(
                                    instanceId = sib.instanceId,
                                    componentId = sib.componentId,
                                    variantIndex = sib.variantIndex,
                                    centerX = sib.x + sPx * 0.5f,
                                    centerY = sib.y + sPx * 0.5f,
                                    radiusPx = sPx * 0.5f,
                                    label = WorldRegistry.variantLabel(sib.componentId, sib.variantIndex)
                                )
                            }
                            when (cfg.dragonCommand.uppercase()) {
                                "ROAR" -> dState.triggerRoar()
                                "DIVE" -> dState.triggerDive(entry.world.x, entry.world.y, maxX, maxY)
                                "WALK" -> dState.triggerWalk(entry.world.x, entry.world.y, maxX, maxY, dSizePx, buildSibInfos())
                                "TOGGLE_LAND_TAKEOFF" -> {
                                    dState.toggleLandOrTakeOff(entry.world.x, entry.world.y, maxX, maxY, dSizePx, buildSibInfos())
                                }
                                "TOGGLE_RIDE" -> {
                                    DragonRidingCoordinator.toggleRideForInstance(
                                        entry.world, allWorlds, safe.widthF, safe.heightF, baseSpritePx
                                    )
                                }
                            }
                            dState.drainAudioEvents().forEach { characterAudioManager?.handleEvent(it) }
                        }
                    }
                    handledWorldDragonCmdSeqs[cfg.instanceId] = cfg.dragonCommandSeq
                    val itemSizePx = WorldInstance.resolveItemSizePx(
                        baseSpriteSizePx = baseSpritePx,
                        scaleMultiplier = entry.world.scaleMultiplier,
                        stageWidth = safe.widthF,
                        stageHeight = safe.heightF
                    ).roundToInt().coerceAtLeast(16)
                    if (entry.params.width != itemSizePx || entry.params.height != itemSizePx) {
                        entry.params.width = itemSizePx
                        entry.params.height = itemSizePx
                        entry.world.clampToBounds(safe.widthF, safe.heightF, itemSizePx.toFloat())
                        applySafeWorldWindowPosition(entry, safe, itemSizePx)
                        runCatching { windowManager.updateViewLayout(entry.view, entry.params) }
                    }
                    entry.view.invalidate()
                }
            }
            return
        }

        clearWorldViewsOnly()
        handledWorldRegrowSeqs.clear()
        handledWorldActionSeqs.clear()
        handledWorldDragonCmdSeqs.clear()
        lastSavedWorldGrowths.clear()
        val safe = computeSafeDisplayBounds()
        val baseSpritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()

        configs.forEachIndexed { idx, cfg ->
            handledWorldRegrowSeqs[cfg.instanceId] = cfg.growthResetSeq
            handledWorldActionSeqs[cfg.instanceId] = cfg.actionTriggerSeq
            handledWorldDragonCmdSeqs[cfg.instanceId] = cfg.dragonCommandSeq
            lastSavedWorldGrowths[cfg.instanceId] = cfg.growthProgress
            val itemSizePx = WorldInstance.resolveItemSizePx(
                baseSpriteSizePx = baseSpritePx,
                scaleMultiplier = cfg.scaleMultiplier,
                stageWidth = safe.widthF,
                stageHeight = safe.heightF
            ).roundToInt().coerceAtLeast(16)
            val world = WorldInstance(
                config = cfg,
                stageWidth = safe.widthF,
                stageHeight = safe.heightF,
                itemSizePx = itemSizePx.toFloat(),
                indexHint = idx
            )
            world.clampToBounds(safe.widthF, safe.heightF, itemSizePx.toFloat())
            val params = WindowManager.LayoutParams(
                itemSizePx,
                itemSizePx,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "WorldOverlay_${cfg.componentId}_${idx}"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    fitInsetsTypes = 0
                    isFitInsetsIgnoringVisibility = true
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                x = safe.left + world.x.roundToInt()
                y = safe.top + world.y.roundToInt()
            }
            val view = WorldOverlayView(this, world, params)
            runCatching {
                windowManager.addView(view, params)
                worldViews.add(OverlayWorldEntry(world, view, params))
            }
        }
    }

    private fun launchEmoteOnOverlayEntry(entry: OverlayPetEntry, emoteId: String) {
        if (!EmoteRegistry.hasEmotes(entry.mascot.petId) || !Settings.canDrawOverlays(this)) return
        dismissQuickMenu()
        val safe = computeSafeDisplayBounds()
        val spritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
        val density = resources.displayMetrics.density
        val bounds = MascotInstance.computeBounds(safe.widthF, safe.heightF, spritePx)
        if (entry.mascot.y < bounds.maxY - spritePx * 0.25f) {
            entry.mascot.y = bounds.maxY
        }

        ensureEmoteOverlayWindows()
        entry.view.visibility = View.INVISIBLE
        emoteController.startEmote(
            emoteId = emoteId,
            mascotInstanceKey = entry.mascot.instanceKey,
            petId = entry.mascot.petId,
            anchorProvider = {
                EmoteController.computeBestSceneAnchor(
                    screenWidth = safe.rawWidth.toFloat(),
                    screenHeight = safe.rawHeight.toFloat(),
                    density = density,
                    petX = safe.left + entry.mascot.x,
                    petY = safe.top + entry.mascot.y,
                    petSpriteSizePx = spritePx
                )
            }
        )
    }

    private fun ensureEmoteOverlayWindows() {
        if (!Settings.canDrawOverlays(this)) return
        val density = resources.displayMetrics.density

        if (emoteCanvasView == null) {
            val canvasView = EmoteOverlayCanvasView(this)
            val canvasParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            runCatching {
                windowManager.addView(canvasView, canvasParams)
                emoteCanvasView = canvasView
            }
        }

        if (emoteHudView == null) {
            val hud = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(
                    (12 * density).roundToInt(),
                    (6 * density).roundToInt(),
                    (8 * density).roundToInt(),
                    (6 * density).roundToInt()
                )
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#EE111318"))
                    cornerRadius = 24f * density
                    setStroke((1.2f * density).roundToInt(), Color.parseColor("#B68D40"))
                }
                elevation = 12f * density
            }

            val titleCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, (10 * density).roundToInt(), 0)
            }
            val titleTv = TextView(this).apply {
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            }
            val timerTv = TextView(this).apply {
                setTextColor(Color.parseColor("#B68D40"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
            }
            titleCol.addView(titleTv)
            titleCol.addView(timerTv)

            val minTap = (48 * density).roundToInt()

            val fpsBtn = TextView(this).apply {
                gravity = Gravity.CENTER
                minWidth = minTap
                minHeight = minTap
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding((8 * density).roundToInt(), 0, (8 * density).roundToInt(), 0)
                setOnClickListener { emoteController.toggleFps() }
            }

            val muteBtn = TextView(this).apply {
                gravity = Gravity.CENTER
                minWidth = minTap
                minHeight = minTap
                setTextColor(Color.parseColor("#B68D40"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding((8 * density).roundToInt(), 0, (8 * density).roundToInt(), 0)
                setOnClickListener { emoteController.toggleMute() }
            }

            val closeBtn = TextView(this).apply {
                text = "✕"
                gravity = Gravity.CENTER
                minWidth = minTap
                minHeight = minTap
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                setOnClickListener { emoteController.cancel(notifyEnded = true) }
            }

            hud.addView(titleCol)
            hud.addView(fpsBtn)
            hud.addView(muteBtn)
            hud.addView(closeBtn)

            val hudParams = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = (36 * density).roundToInt()
            }

            runCatching {
                windowManager.addView(hud, hudParams)
                emoteHudView = hud
                emoteTitleText = titleTv
                emoteTimerText = timerTv
                emoteFpsButton = fpsBtn
                emoteMuteButton = muteBtn
            }
        }
    }

    private fun updateEmoteHud(state: EmoteHudState) {
        val elapsedSec = (state.elapsedMs / 1000L).coerceAtLeast(0L)
        val totalSec = (state.durationMs / 1000L).coerceAtLeast(1L)
        emoteTitleText?.text = state.title
        emoteTimerText?.text = if (state.isWarming) "Preparing..." else "${elapsedSec}s / ${totalSec}s"
        emoteFpsButton?.text = if (state.is60Fps) "60 FPS" else "30 FPS"
        emoteMuteButton?.text = if (state.isMuted) "Muted" else "Sound"
    }

    private fun removeEmoteOverlayWindows() {
        emoteCanvasView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        emoteCanvasView = null

        emoteHudView?.let { v ->
            runCatching { windowManager.removeView(v) }
        }
        emoteHudView = null
        emoteTitleText = null
        emoteTimerText = null
        emoteFpsButton = null
        emoteMuteButton = null
    }

    private fun clearOverlayViews() {
        dismissQuickMenu()
        emoteController.cancel(notifyEnded = false)
        removeEmoteOverlayWindows()
        clearPetViewsOnly()
        clearWorldViewsOnly()
    }

    private fun showQuickMenuAbove(entry: OverlayPetEntry) {
        dismissQuickMenu()
        val density = resources.displayMetrics.density
        val safe = computeSafeDisplayBounds()
        val theme = ActionRingTheme.forPet(entry.mascot.petId, currentPrefs.ringThemeOverride)
        val medallionRadiusPx = 31f * density
        val maxRingRadiusPx = (minOf(safe.width, safe.height) * 0.5f - medallionRadiusPx - 14f * density)
            .coerceAtLeast(64f * density)
        val ringRadiusPx = minOf(104f * density, maxRingRadiusPx)
        val canvasSizePx = ((ringRadiusPx + medallionRadiusPx) * 2.25f).roundToInt()

        val petCenterX = entry.params.x + entry.params.width * 0.5f
        val petCenterY = entry.params.y + entry.params.height * 0.5f
        val desiredX = (petCenterX - canvasSizePx * 0.5f).roundToInt()
            .coerceIn(safe.left, (safe.left + safe.width - canvasSizePx).coerceAtLeast(safe.left))
        val desiredY = (petCenterY - canvasSizePx * 0.5f).roundToInt()
            .coerceIn(safe.top, (safe.top + safe.height - canvasSizePx).coerceAtLeast(safe.top))

        entry.mascot.isRingOpen = true
        activeRingMascot = entry.mascot

        val ringView = ActionRingOverlayView(
            context = this,
            theme = theme,
            ringRadiusPx = ringRadiusPx,
            medallionRadiusPx = medallionRadiusPx,
            isHeld = entry.mascot.isHeld,
            onAction = { action ->
                when (action) {
                    RingAction.EMOTE -> showEmotePickerOverlay(entry)
                    RingAction.HOLD -> {
                        dismissQuickMenu()
                        val ringSafe = computeSafeDisplayBounds()
                        val spritePx = entry.params.width.toFloat().coerceAtLeast(3f)
                        if (entry.mascot.isHeld) {
                            entry.mascot.releaseHold(ringSafe.widthF, ringSafe.heightF, spritePx)
                        } else {
                            entry.mascot.enterHold()
                        }
                        entry.view.invalidate()
                    }
                    RingAction.STOP -> {
                        dismissQuickMenu()
                        repository.setEnabled(false)
                        clearOverlayViews()
                        stopSelf()
                    }
                    RingAction.SETTINGS -> {
                        dismissQuickMenu()
                        val launchIntent = Intent(this@PetOverlayService, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra(MainActivity.EXTRA_TARGET_TAB, MainActivity.TAB_SETTINGS)
                        }
                        startActivity(launchIntent)
                    }
                    RingAction.SPEAK -> showSpeakOverlay(entry)
                }
            },
            onDismiss = { dismissQuickMenu() }
        )

        val ringParams = createOverlayWindowParams(canvasSizePx, canvasSizePx, desiredX, desiredY)
        runCatching {
            windowManager.addView(ringView, ringParams)
            quickMenuView = ringView
        }
    }

    private fun showEmotePickerOverlay(entry: OverlayPetEntry) {
        dismissQuickMenu()
        val density = resources.displayMetrics.density
        val safe = computeSafeDisplayBounds()
        val theme = ActionRingTheme.forPet(entry.mascot.petId, currentPrefs.ringThemeOverride)
        val options = buildRingEmoteOptions(entry.mascot.petId)

        entry.mascot.isRingOpen = true
        activeRingMascot = entry.mascot

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * density).roundToInt(), (14 * density).roundToInt(), (16 * density).roundToInt(), (14 * density).roundToInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F212141B"))
                cornerRadius = 22f * density
                setStroke((1.5f * density).roundToInt(), theme.medallionBorderColor)
            }
            elevation = 12f * density
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(TextView(this).apply {
            text = "Choose Emote"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            minWidth = (48 * density).roundToInt()
            minHeight = (48 * density).roundToInt()
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setOnClickListener { dismissQuickMenu() }
        })
        card.addView(headerRow)

        options.forEach { option ->
            val btn = TextView(this).apply {
                text = if (option.isCinematic) "✦ ${option.label} (${option.subtitle})" else "${option.label}  •  ${option.subtitle}"
                gravity = Gravity.CENTER_VERTICAL
                minHeight = (48 * density).roundToInt()
                setTextColor(if (option.isCinematic) theme.textColor else Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding((14 * density).roundToInt(), (10 * density).roundToInt(), (14 * density).roundToInt(), (10 * density).roundToInt())
                background = GradientDrawable().apply {
                    setColor(if (option.isCinematic) theme.medallionCoreColor else Color.parseColor("#1F2330"))
                    cornerRadius = 14f * density
                    setStroke((1 * density).roundToInt(), if (option.isCinematic) theme.medallionBorderColor else Color.parseColor("#353A47"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (8 * density).roundToInt() }
                setOnClickListener {
                    dismissQuickMenu()
                    if (option.isCinematic) {
                        launchEmoteOnOverlayEntry(entry, option.id)
                    } else {
                        when (option.id) {
                            "action_jump" -> entry.mascot.applyCommand(PetCommandAction.JUMP, safe.widthF, safe.heightF, entry.params.width.toFloat())
                            "action_walk" -> entry.mascot.applyCommand(PetCommandAction.WALK, safe.widthF, safe.heightF, entry.params.width.toFloat())
                            "action_sit" -> entry.mascot.applyCommand(PetCommandAction.SIT, safe.widthF, safe.heightF, entry.params.width.toFloat())
                            "action_special" -> entry.mascot.triggerSpecialAction(useSecondary = false)
                            "action_special2" -> entry.mascot.triggerSpecialAction(useSecondary = true)
                        }
                        entry.view.invalidate()
                    }
                }
            }
            card.addView(btn)
        }

        val cardW = (280 * density).roundToInt().coerceAtMost(safe.width - (24 * density).roundToInt())
        val estH = ((68 + options.size * 56) * density).roundToInt().coerceAtMost(safe.height - (32 * density).roundToInt())
        val desiredX = (safe.left + (safe.width - cardW) / 2)
        val desiredY = (safe.top + (safe.height - estH) / 2)
        val params = createOverlayWindowParams(cardW, WindowManager.LayoutParams.WRAP_CONTENT, desiredX, desiredY)
        runCatching {
            windowManager.addView(card, params)
            quickMenuView = card
        }
    }

    private fun showSpeakOverlay(entry: OverlayPetEntry) {
        dismissQuickMenu()
        val hasMic = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        val density = resources.displayMetrics.density
        val safe = computeSafeDisplayBounds()
        val theme = ActionRingTheme.forPet(entry.mascot.petId, currentPrefs.ringThemeOverride)
        val lang = currentPrefs.petBrainLanguage
        val localeTag = petBrain?.speechLocaleTag(lang)
            ?: PetBrain.SUPPORTED_LOCALES.firstOrNull { it.code == lang }?.bcp47
            ?: "en-US"
        entry.mascot.isRingOpen = true
        activeRingMascot = entry.mascot

        val statusTv = TextView(this).apply {
            text = "Listening ($localeTag)..."
            gravity = Gravity.CENTER
            setTextColor(theme.textColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding((10 * density).roundToInt(), (8 * density).roundToInt(), (10 * density).roundToInt(), (8 * density).roundToInt())
        }

        val confirmRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(0, (8 * density).roundToInt(), 0, 0)
        }

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((16 * density).roundToInt(), (12 * density).roundToInt(), (16 * density).roundToInt(), (12 * density).roundToInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F212141B"))
                cornerRadius = 22f * density
                setStroke((1.5f * density).roundToInt(), theme.medallionBorderColor)
            }
            elevation = 12f * density
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(TextView(this).apply {
            text = "Chat with Companion"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(TextView(this).apply {
            text = "✕"
            gravity = Gravity.CENTER
            minWidth = (48 * density).roundToInt()
            minHeight = (48 * density).roundToInt()
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setOnClickListener { dismissQuickMenu() }
        })
        pill.addView(topRow)
        pill.addView(statusTv)
        pill.addView(confirmRow)

        val pillW = (300 * density).roundToInt().coerceAtMost(safe.width - (24 * density).roundToInt())
        val desiredX = safe.left + (safe.width - pillW) / 2
        val desiredY = (safe.top + safe.height / 2 - (70 * density).roundToInt()).coerceAtLeast(safe.top + 16)
        val params = createOverlayWindowParams(pillW, WindowManager.LayoutParams.WRAP_CONTENT, desiredX, desiredY)
        runCatching {
            windowManager.addView(pill, params)
            quickMenuView = pill
        }

        if (!hasMic) {
            pill.addView(TextView(this).apply {
                text = "Enable voice in Settings"
                gravity = Gravity.CENTER
                minHeight = (48 * density).roundToInt()
                setTextColor(Color.WHITE)
                setOnClickListener {
                    dismissQuickMenu()
                    startActivity(Intent(this@PetOverlayService, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(MainActivity.EXTRA_TARGET_TAB, MainActivity.TAB_SETTINGS)
                        putExtra(MainActivity.EXTRA_START_SPEAK, true)
                    })
                }
            })
        }
        var typing = false
        var submitted = false
        lateinit var box: com.petsonscreen.app.ai.TypeBox
        fun submitQuestion(transcripts: List<String>) {
            if (submitted || quickMenuView !== pill) return
            val spoken = transcripts.firstOrNull().orEmpty()
            if (spoken.isBlank()) {
                box.open()
                return
            }
            submitted = true
            box.hide()
            statusTv.text = "…"
            serviceScope.launch(Dispatchers.Default) {
                val brain = petBrain ?: runCatching { PetBrain(applicationContext) }.getOrNull().also {
                    petBrain = it
                }
                val petName = currentPrefs.findPet(entry.mascot.petId)?.name ?: "Sheru Bhai"
                val turn = if (brain == null) null else petChat.respond(
                    brain = brain,
                    petId = entry.mascot.petId,
                    transcripts = transcripts,
                    petName = petName,
                    userName = currentPrefs.userName.ifBlank { null },
                    language = lang
                )
                mainHandler.post {
                    if (quickMenuView !== pill) return@post
                    if (turn == null) {
                        statusTv.text = "Companion AI unavailable."
                        return@post
                    }
                    val requestedAction = turn.action
                    if (requestedAction != null && turn.requiresConfirmation) {
                        statusTv.text = turn.reply
                        speakReply(turn.reply, localeTag, entry.mascot.petId)
                        confirmRow.removeAllViews()
                        val cancelBtn = TextView(this@PetOverlayService).apply {
                            text = "Cancel"
                            gravity = Gravity.CENTER
                            minHeight = (48 * density).roundToInt()
                            setTextColor(Color.WHITE)
                            setPadding((14 * density).roundToInt(), 0, (14 * density).roundToInt(), 0)
                            background = GradientDrawable().apply {
                                setColor(Color.parseColor("#2A2E3A"))
                                cornerRadius = 12f * density
                            }
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginEnd = (6 * density).roundToInt()
                            }
                            setOnClickListener { dismissQuickMenu() }
                        }
                        val confirmBtn = TextView(this@PetOverlayService).apply {
                            text = "Confirm"
                            gravity = Gravity.CENTER
                            minHeight = (48 * density).roundToInt()
                            setTextColor(Color.WHITE)
                            setPadding((14 * density).roundToInt(), 0, (14 * density).roundToInt(), 0)
                            background = GradientDrawable().apply {
                                setColor(Color.parseColor("#B68D40"))
                                cornerRadius = 12f * density
                            }
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                                marginStart = (6 * density).roundToInt()
                            }
                            setOnClickListener {
                                val outcome = executeOverlayBrainAction(entry, turn.intent, requestedAction)
                                statusTv.text = outcome
                                speakReply(outcome, localeTag, entry.mascot.petId)
                                repository.appendConversation(spoken, outcome)
                                confirmRow.visibility = View.GONE
                                mainHandler.postDelayed({ if (quickMenuView === pill) dismissQuickMenu() }, 1600L)
                            }
                        }
                        confirmRow.addView(cancelBtn)
                        confirmRow.addView(confirmBtn)
                        confirmRow.visibility = View.VISIBLE
                    } else {
                        val reply = if (requestedAction != null) {
                            executeOverlayBrainAction(entry, turn.intent, requestedAction)
                            turn.reply
                        } else {
                            turn.reply
                        }
                        statusTv.text = reply
                        speakReply(reply, localeTag, entry.mascot.petId)
                        repository.appendConversation(spoken, reply)
                        val readingTime = (reply.length * 65L).coerceIn(2800L, 24000L)
                        mainHandler.postDelayed({ if (quickMenuView === pill) dismissQuickMenu() }, readingTime)
                    }
                }
            }
        }
        box = com.petsonscreen.app.ai.TypeBox(pill,windowManager,params,onTyping = {
            typing = true
            statusTv.text = "Type your question or command"
            val old = speechRecognizer
            speechRecognizer = null
            runCatching { old?.cancel() }
            runCatching { old?.destroy() }
        },submit = { submitQuestion(listOf(it)) })
        if (!hasMic || !SpeechRecognizer.isRecognitionAvailable(this)) {
            box.open()
            return
        }
        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(this) }.getOrNull()
        if (recognizer == null) {
            box.open()
            return
        }
        speechRecognizer = recognizer
        fun listening() = quickMenuView === pill && !typing && !submitted
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (listening()) statusTv.text = "Listening ($localeTag)..."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                if (listening()) statusTv.text = "Thinking..."
            }
            override fun onError(error: Int) {
                if (listening()) box.open()
            }
            override fun onResults(results: Bundle?) {
                if (listening()) submitQuestion(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty().take(5).map { it.trim() })
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            if (listening()) box.open()
        }
    }

    private fun executeOverlayBrainAction(
        entry: OverlayPetEntry,
        intent: String,
        action: PetBrainAction
    ): String {
        val safe = computeSafeDisplayBounds()
        val spritePx = entry.params.width.toFloat()
        return when (intent) {
            "STOP" -> {
                emoteController.cancel(notifyEnded = true)
                entry.mascot.enterHold()
                entry.view.invalidate()
                "Stopped. Say resume to move again."
            }
            "DISABLE_OVERLAY" -> {
                mainHandler.postDelayed({
                    repository.setEnabled(false)
                    clearOverlayViews()
                    stopSelf()
                }, 1200L)
                "Stopping now. See you soon!"
            }
            "HOLD" -> {
                entry.mascot.enterHold()
                entry.view.invalidate()
                "Holding right here! Drag me anywhere."
            }
            "RESUME" -> {
                entry.mascot.applyCommand(PetCommandAction.RESUME, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Moving again!"
            }
            "DANCE" -> {
                entry.mascot.applyCommand(PetCommandAction.DANCE, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Dancing now!"
            }
            "WALK" -> {
                entry.mascot.applyCommand(PetCommandAction.WALK, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Walking across your screen!"
            }
            "MOVE_LEFT" -> {
                entry.mascot.applyCommand(PetCommandAction.MOVE_LEFT, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Moving left!"
            }
            "MOVE_RIGHT" -> {
                entry.mascot.applyCommand(PetCommandAction.MOVE_RIGHT, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Moving right!"
            }
            "JUMP" -> {
                entry.mascot.applyCommand(PetCommandAction.JUMP, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Jumping high!"
            }
            "SIT" -> {
                entry.mascot.applyCommand(PetCommandAction.SIT, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Sitting down to relax."
            }
            "SLEEP" -> {
                entry.mascot.applyCommand(PetCommandAction.SLEEP, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Taking a nap."
            }
            "WAKE" -> {
                entry.mascot.applyCommand(PetCommandAction.WAKE, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Awake and ready!"
            }
            "EMOTE_CAR" -> {
                if (EmoteRegistry.hasEmotes(entry.mascot.petId)) {
                    launchEmoteOnOverlayEntry(entry, EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER)
                    "Launching Supercar Flower Shower!"
                } else {
                    "Supercar Shower is a Sheru Bhai emote."
                }
            }
            "EMOTE_HELICOPTER" -> {
                if (EmoteRegistry.hasEmotes(entry.mascot.petId)) {
                    launchEmoteOnOverlayEntry(entry, EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND)
                    "Executing Billionaire's Command!"
                } else {
                    "Billionaire's Command is a Sheru Bhai emote."
                }
            }
            "EMOTE_HORSE" -> {
                if (EmoteRegistry.hasEmotes(entry.mascot.petId)) {
                    launchEmoteOnOverlayEntry(entry, EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE)
                    "Summoning Royal Inferno Stallion!"
                } else {
                    "Royal Inferno Ride is a Sheru Bhai emote."
                }
            }
            "EMOTE_TRANSFORM" -> {
                entry.mascot.applyCommand(PetCommandAction.SPECIAL_ACTION, safe.widthF, safe.heightF, spritePx)
                entry.view.invalidate()
                "Showing my special transformation move!"
            }
            "OPEN_EMOTES" -> {
                mainHandler.post { showEmotePickerOverlay(entry) }
                "Opening your emotes!"
            }
            "OPEN_SETTINGS" -> {
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_TARGET_TAB, MainActivity.TAB_SETTINGS)
                }
                startActivity(launchIntent)
                "Opening Settings!"
            }
            "THEME_FIRE" -> {
                repository.setRingThemeOverride("FLAME")
                "Switched ring theme to Royal Fire!"
            }
            "THEME_ICE" -> {
                repository.setRingThemeOverride("FROST")
                "Switched ring theme to Frost Crystal!"
            }
            "THEME_FLOWER" -> {
                repository.setRingThemeOverride("FLORAL")
                "Switched ring theme to Floral Vine!"
            }
            else -> "Action \"${action.type}\" is not supported here."
        }
    }

    private fun speakReply(text: String, localeTag: String = "en-US", petId: Int = 8) {
        val speakWith: (TextToSpeech) -> Unit = { engine ->
            runCatching {
                val requested = Locale.forLanguageTag(localeTag)
                val res = engine.setLanguage(requested)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.language = Locale.US
                }
                val profile = petBrain?.voiceProfile(petId)
                engine.setPitch((profile?.pitch ?: 1.0f).coerceIn(0.6f, 1.5f))
                engine.setSpeechRate((profile?.rate ?: 1.0f).coerceIn(0.6f, 1.4f))
                engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "overlay_speak_${System.currentTimeMillis()}")
            }
        }
        val engine = ttsEngine
        if (engine == null) {
            runCatching {
                ttsEngine = TextToSpeech(applicationContext) { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        ttsReady = true
                        ttsEngine?.let(speakWith)
                    }
                }
            }
            return
        }
        if (ttsReady) {
            speakWith(engine)
        }
    }

    private fun createOverlayWindowParams(width: Int, height: Int, x: Int, y: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            title = "PetOverlayPanel"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                isFitInsetsIgnoringVisibility = true
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            this.x = x
            this.y = y
        }
    }

    private fun showWorldQuickMenu(entry: OverlayWorldEntry) {
        dismissQuickMenu()
        val density = resources.displayMetrics.density
        val safe = computeSafeDisplayBounds()
        val def = WorldRegistry.findComponent(entry.world.componentId)
        val hasMultiVariants = (def?.variantCount ?: 1) > 1
        val isLivingTree = entry.world.motionType == WorldMotionType.LIVING_TREE
        val isCharacter = entry.world.motionType == WorldMotionType.CHARACTER_ACTION && entry.world.characterState != null
        val isDragon = entry.world.motionType == WorldMotionType.DRAGON_FLIGHT && entry.world.dragonState != null
        val allWorldsSnapshot = worldViews.map { it.world }
        val hasAnyDragon = allWorldsSnapshot.any { it.motionType == WorldMotionType.DRAGON_FLIGHT && !it.isStopped }
        val hasAnyHero = allWorldsSnapshot.any { it.motionType == WorldMotionType.CHARACTER_ACTION && !it.isStopped }
        val charSpec = if (isCharacter) WorldRegistry.characterSpec(entry.world.variantIndex) else null

        entry.world.isMenuOpen = true
        activeMenuWorld = entry.world

        val pill = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding((10 * density).roundToInt(), (2 * density).roundToInt(), (10 * density).roundToInt(), (2 * density).roundToInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F2111318"))
                cornerRadius = 22f * density
                setStroke((1.2f * density).roundToInt(), Color.parseColor("#B68D40"))
            }
            elevation = 12f * density
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val stateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val sizeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val minTap = (48 * density).roundToInt()
        fun addActionText(targetRow: LinearLayout, label: String, textColor: Int, onClick: () -> Unit): TextView {
            val tv = TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                minHeight = minTap
                minWidth = minTap
                setTextColor(textColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding((8 * density).roundToInt(), 0, (8 * density).roundToInt(), 0)
                setOnClickListener { onClick() }
            }
            targetRow.addView(tv)
            return tv
        }

        fun makeDivider(): View = View(this).apply {
            setBackgroundColor(Color.parseColor("#353A47"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).roundToInt().coerceAtLeast(1)
            ).apply {
                leftMargin = (8 * density).roundToInt()
                rightMargin = (8 * density).roundToInt()
            }
        }

        addActionText(topRow, "Duplicate", Color.parseColor("#E9C46A")) {
            dismissQuickMenu()
            repository.duplicateWorldInstance(entry.world.instanceId)
        }
        if (hasMultiVariants) {
            addActionText(topRow, "Style", Color.WHITE) {
                repository.setWorldInstanceVariant(entry.world.instanceId, entry.world.variantIndex + 1)
                entry.view.invalidate()
            }
        }
        if (isLivingTree) {
            addActionText(topRow, "Regrow", Color.parseColor("#80E5B5")) {
                entry.world.growthProgress = WorldRegistry.TREE_INITIAL_GROWTH
                entry.world.isStopped = false
                entry.world.treeEcosystem?.clearParticlesForReset()
                repository.resetWorldTreeGrowth(entry.world.instanceId)
                dismissQuickMenu()
            }
        }
        if (charSpec != null) {
            addActionText(topRow, charSpec.actionLabel, Color.parseColor("#9EE6FF")) {
                entry.world.isStopped = false
                entry.world.characterState?.triggerSignatureAction()
                repository.triggerWorldCharacterAction(entry.world.instanceId)
                entry.view.invalidate()
                dismissQuickMenu()
            }
        }
        if (isDragon) {
            addActionText(topRow, "Roar", Color.parseColor("#FFB74D")) {
                entry.world.isStopped = false
                entry.world.dragonState?.triggerRoar()
                entry.world.dragonState?.drainAudioEvents()?.forEach { characterAudioManager?.handleEvent(it) }
                entry.view.invalidate()
                dismissQuickMenu()
            }
            addActionText(topRow, "Dive", Color.parseColor("#9EE6FF")) {
                entry.world.isStopped = false
                val dSizePx = entry.params.width.toFloat().coerceAtLeast(16f)
                val maxX = (safe.widthF - dSizePx).coerceAtLeast(0f)
                val maxY = (safe.heightF - dSizePx).coerceAtLeast(0f)
                entry.world.dragonState?.triggerDive(entry.world.x, entry.world.y, maxX, maxY)
                entry.world.dragonState?.drainAudioEvents()?.forEach { characterAudioManager?.handleEvent(it) }
                entry.view.invalidate()
                dismissQuickMenu()
            }
        }
        addActionText(topRow, "Remove", Color.parseColor("#FF9B9B")) {
            dismissQuickMenu()
            repository.removeWorldInstance(entry.world.instanceId)
        }
        addActionText(topRow, "✕", Color.parseColor("#A0A8B8")) {
            dismissQuickMenu()
        }

        lateinit var stopBtn: TextView
        stopBtn = addActionText(
            stateRow,
            if (entry.world.isStopped) "Start" else "Stop",
            if (entry.world.isStopped) Color.parseColor("#80E5B5") else Color.parseColor("#FFD580")
        ) {
            val nextStopped = !entry.world.isStopped
            entry.world.isStopped = nextStopped
            stopBtn.text = if (nextStopped) "Start" else "Stop"
            stopBtn.setTextColor(if (nextStopped) Color.parseColor("#80E5B5") else Color.parseColor("#FFD580"))
            repository.setWorldInstanceStopped(entry.world.instanceId, nextStopped)
            entry.view.invalidate()
        }
        lateinit var holdBtn: TextView
        holdBtn = addActionText(
            stateRow,
            if (entry.world.isHeld) "Float" else "Hold",
            if (entry.world.isHeld) Color.parseColor("#80D8FF") else Color.WHITE
        ) {
            val nextHeld = !entry.world.isHeld
            entry.world.isHeld = nextHeld
            entry.world.characterState?.onHoldChanged(nextHeld)
            entry.world.dragonState?.onHoldChanged(nextHeld)
            holdBtn.text = if (nextHeld) "Float" else "Hold"
            holdBtn.setTextColor(if (nextHeld) Color.parseColor("#80D8FF") else Color.WHITE)
            repository.setWorldInstanceHold(entry.world.instanceId, nextHeld)
            entry.view.invalidate()
        }
        if (isCharacter) {
            addActionText(stateRow, "Dance", Color.parseColor("#FFC1E3")) {
                entry.world.isStopped = false
                entry.world.characterState?.setQuickState(CharacterAnimState.DANCING)
                entry.world.characterState?.drainAudioEvents()?.forEach { characterAudioManager?.handleEvent(it) }
                dismissQuickMenu()
            }
            addActionText(stateRow, "Rest", Color.parseColor("#B3E5FC")) {
                entry.world.isStopped = false
                entry.world.characterState?.setQuickState(CharacterAnimState.SITTING)
                dismissQuickMenu()
            }
            if (hasAnyDragon) {
                addActionText(stateRow, "Ride", Color.parseColor("#FFD54F")) {
                    val baseSpritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
                    DragonRidingCoordinator.toggleRideForInstance(
                        entry.world, worldViews.map { it.world }, safe.widthF, safe.heightF, baseSpritePx
                    )
                    entry.world.characterState?.drainAudioEvents()?.forEach { characterAudioManager?.handleEvent(it) }
                    dismissQuickMenu()
                }
            }
        }
        if (isDragon) {
            val dState = entry.world.dragonState!!
            val isGrounded = dState.flightState == DragonFlightState.LANDED ||
                dState.flightState == DragonFlightState.WALKING ||
                dState.flightState == DragonFlightState.RESTING ||
                dState.flightState == DragonFlightState.SWOOP_LANDING
            fun collectSiblings(): List<SiblingSpatialInfo> {
                val baseSpritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
                return worldViews.map { it.world }.filter { it.instanceId != entry.world.instanceId }.map { sib ->
                    val sPx = WorldInstance.resolveItemSizePx(baseSpritePx, sib.scaleMultiplier, safe.widthF, safe.heightF)
                    SiblingSpatialInfo(
                        instanceId = sib.instanceId,
                        componentId = sib.componentId,
                        variantIndex = sib.variantIndex,
                        centerX = sib.x + sPx * 0.5f,
                        centerY = sib.y + sPx * 0.5f,
                        radiusPx = sPx * 0.5f,
                        label = WorldRegistry.variantLabel(sib.componentId, sib.variantIndex)
                    )
                }
            }
            addActionText(stateRow, "Walk", Color.parseColor("#B9F6CA")) {
                entry.world.isStopped = false
                val dSizePx = entry.params.width.toFloat().coerceAtLeast(16f)
                val maxX = (safe.widthF - dSizePx).coerceAtLeast(0f)
                val maxY = (safe.heightF - dSizePx).coerceAtLeast(0f)
                dState.triggerWalk(entry.world.x, entry.world.y, maxX, maxY, dSizePx, collectSiblings())
                dState.drainAudioEvents().forEach { characterAudioManager?.handleEvent(it) }
                entry.view.invalidate()
                dismissQuickMenu()
            }
            addActionText(stateRow, if (isGrounded) "Take Off" else "Land", Color.parseColor("#80E5B5")) {
                entry.world.isStopped = false
                val dSizePx = entry.params.width.toFloat().coerceAtLeast(16f)
                val maxX = (safe.widthF - dSizePx).coerceAtLeast(0f)
                val maxY = (safe.heightF - dSizePx).coerceAtLeast(0f)
                dState.toggleLandOrTakeOff(entry.world.x, entry.world.y, maxX, maxY, dSizePx, collectSiblings())
                dState.drainAudioEvents().forEach { characterAudioManager?.handleEvent(it) }
                entry.view.invalidate()
                dismissQuickMenu()
            }
            if (hasAnyHero || dState.riderInstanceId != null) {
                addActionText(stateRow, if (dState.riderInstanceId != null) "Dismount" else "Ride", Color.parseColor("#FFD54F")) {
                    val baseSpritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
                    DragonRidingCoordinator.toggleRideForInstance(
                        entry.world, worldViews.map { it.world }, safe.widthF, safe.heightF, baseSpritePx
                    )
                    dState.drainAudioEvents().forEach { characterAudioManager?.handleEvent(it) }
                    entry.view.invalidate()
                    dismissQuickMenu()
                }
            }
        }
        if (isLivingTree) {
            val growthPct = (entry.world.growthProgress * 100f).roundToInt().coerceIn(25, 100)
            stateRow.addView(TextView(this).apply {
                text = if (growthPct >= 100) "Full Grown" else "Grow $growthPct%"
                gravity = Gravity.CENTER
                minHeight = minTap
                setTextColor(Color.parseColor("#E9C46A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding((8 * density).roundToInt(), 0, (8 * density).roundToInt(), 0)
            })
        }

        val sizePctTv = TextView(this).apply {
            text = WorldRegistry.formatScalePercent(entry.world.componentId, entry.world.scaleMultiplier)
            gravity = Gravity.CENTER
            minHeight = minTap
            setTextColor(Color.parseColor("#E9C46A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding((10 * density).roundToInt(), 0, (10 * density).roundToInt(), 0)
        }

        addActionText(sizeRow, "− Smaller", Color.WHITE) {
            val nextScale = WorldRegistry.adjustScale(
                entry.world.scaleMultiplier,
                -WorldRegistry.SCALE_STEP_MULTIPLIER
            )
            entry.world.scaleMultiplier = nextScale
            sizePctTv.text = WorldRegistry.formatScalePercent(entry.world.componentId, nextScale)
            repository.setWorldInstanceScale(entry.world.instanceId, nextScale)
        }
        sizeRow.addView(sizePctTv)
        addActionText(sizeRow, "+ Larger", Color.WHITE) {
            val nextScale = WorldRegistry.adjustScale(
                entry.world.scaleMultiplier,
                +WorldRegistry.SCALE_STEP_MULTIPLIER
            )
            entry.world.scaleMultiplier = nextScale
            sizePctTv.text = WorldRegistry.formatScalePercent(entry.world.componentId, nextScale)
            repository.setWorldInstanceScale(entry.world.instanceId, nextScale)
        }

        pill.addView(topRow)
        pill.addView(makeDivider())
        pill.addView(stateRow)
        pill.addView(makeDivider())
        pill.addView(sizeRow)

        val estW = (if (charSpec != null || isDragon) 356 else if (hasMultiVariants || isLivingTree) 330 else 280) * density
        val estH = (156 * density).roundToInt()
        val pillW = estW.roundToInt().coerceAtMost(safe.width - (16 * density).roundToInt())
        val itemCenterX = entry.params.x + entry.params.width * 0.5f
        val desiredX = (itemCenterX - pillW * 0.5f).roundToInt()
            .coerceIn(safe.left, (safe.left + safe.width - pillW).coerceAtLeast(safe.left))
        val desiredY = if (entry.params.y > safe.top + safe.height * 0.35f) {
            (entry.params.y - estH - (8 * density).roundToInt()).coerceAtLeast(safe.top + 8)
        } else {
            (entry.params.y + entry.params.height + (8 * density).roundToInt())
                .coerceAtMost((safe.top + safe.height - estH - (8 * density).roundToInt()).coerceAtLeast(safe.top + 8))
        }
        val params = createOverlayWindowParams(pillW, WindowManager.LayoutParams.WRAP_CONTENT, desiredX, desiredY)
        runCatching {
            windowManager.addView(pill, params)
            quickMenuView = pill
        }
    }

    private fun dismissQuickMenu() {
        quickMenuDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        quickMenuDismissRunnable = null
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        activeRingMascot?.isRingOpen = false
        activeRingMascot = null
        activeMenuWorld?.isMenuOpen = false
        activeMenuWorld = null
        quickMenuView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        quickMenuView = null
    }

    private inner class EmoteOverlayCanvasView(context: Context) : View(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            emoteController.draw(canvas)
        }
    }

    private inner class PetOverlayView(
        context: Context,
        private val mascot: MascotInstance,
        private val params: WindowManager.LayoutParams
    ) : View(context) {

        private val bitmapPaint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
        )
        private val drawMatrix = Matrix()
        private var lastDrawnFrame = -1
        private var lastDrawnFacingRight = false
        private var lastDrawnAlign: SpriteEdgeAlign? = null
        private var lastDrawnWidth = -1
        private var lastDrawnHeight = -1

        fun invalidateIfSpriteChanged() {
            if (lastDrawnFrame != mascot.currentFrameIndex ||
                lastDrawnFacingRight != mascot.facingRight ||
                lastDrawnAlign != mascot.edgeAlign() ||
                lastDrawnWidth != width || lastDrawnHeight != height) {
                invalidate()
            }
        }

        private var velocityTracker: VelocityTracker? = null
        private var downRawX = 0f
        private var downRawY = 0f
        private var lastRawX = 0f
        private var lastRawY = 0f
        private var maxDragDistance = 0f
        private var downTimeMs = 0L
        private var lastTapUpMs = 0L
        private var longPressTriggered = false

        private val longPressRunnable = Runnable {
            val tapSlop = 6f * resources.displayMetrics.density
            if (maxDragDistance < tapSlop && EmoteRegistry.hasEmotes(mascot.petId)) {
                longPressTriggered = true
                mascot.endDrag(0f, 0f)
                petViews.firstOrNull { it.view === this }?.let { entry ->
                    launchEmoteOnOverlayEntry(entry, EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND)
                }
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val targetPx = maxOf(width, height).coerceAtLeast(1)
            val bmp = PetSpriteCache.getBitmapFrameFastOrQueue(
                context,
                mascot.petId,
                mascot.currentFrameIndex,
                targetPx
            ) {
                if (isAttachedToWindow) invalidate()
            }
            if (PetSpriteCache.isPlaceholder(bmp)) {
                return
            }
            val content = PetSpriteCache.getContentBoundsFastOrQueue(
                context,
                mascot.petId,
                mascot.currentFrameIndex
            ) {
                if (isAttachedToWindow) invalidate()
            }
            val sx = width.toFloat() / bmp.width.toFloat()
            val sy = height.toFloat() / bmp.height.toFloat()
            val align = mascot.edgeAlign()
            lastDrawnFrame = mascot.currentFrameIndex
            lastDrawnFacingRight = mascot.facingRight
            lastDrawnAlign = align
            lastDrawnWidth = width
            lastDrawnHeight = height
            val shiftX = when (align) {
                SpriteEdgeAlign.LEFT_WALL -> -(content.leftFrac * width)
                SpriteEdgeAlign.RIGHT_WALL -> +(content.leftFrac * width)
                else -> 0f
            }
            val shiftY = when (align) {
                SpriteEdgeAlign.CEILING -> -(content.topFrac * height)
                SpriteEdgeAlign.FLOOR -> +((1f - content.bottomFrac) * height)
                else -> 0f
            }
            drawMatrix.reset()
            if (mascot.facingRight) {
                drawMatrix.setScale(-sx, sy)
                drawMatrix.postTranslate(width.toFloat() + shiftX, shiftY)
            } else {
                drawMatrix.setScale(sx, sy)
                drawMatrix.postTranslate(shiftX, shiftY)
            }
            canvas.drawBitmap(bmp, drawMatrix, bitmapPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dismissQuickMenu()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    maxDragDistance = 0f
                    longPressTriggered = false
                    downTimeMs = SystemClock.uptimeMillis()
                    velocityTracker?.recycle()
                    velocityTracker = VelocityTracker.obtain().apply { addMovement(event) }
                    mascot.startDrag()
                    if (!mascot.isHeld && EmoteRegistry.hasEmotes(mascot.petId)) {
                        mainHandler.postDelayed(longPressRunnable, 450L)
                    }
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    velocityTracker?.addMovement(event)
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    val totalDist = hypot(event.rawX - downRawX, event.rawY - downRawY)
                    if (totalDist > maxDragDistance) maxDragDistance = totalDist
                    val tapSlop = 6f * resources.displayMetrics.density
                    if (maxDragDistance >= tapSlop) {
                        mainHandler.removeCallbacks(longPressRunnable)
                    }

                    if (!longPressTriggered) {
                        val safe = computeSafeDisplayBounds()
                        val spritePx = width.toFloat().coerceAtLeast(3f)
                        mascot.dragBy(dx, dy, safe.widthF, safe.heightF, spritePx)
                        val maxX = (safe.left + safe.width - spritePx.roundToInt()).coerceAtLeast(safe.left)
                        val maxY = (safe.top + safe.height - spritePx.roundToInt()).coerceAtLeast(safe.top)
                        params.x = (safe.left + mascot.x.roundToInt()).coerceIn(safe.left, maxX)
                        params.y = (safe.top + mascot.y.roundToInt()).coerceIn(safe.top, maxY)
                        runCatching { windowManager.updateViewLayout(this, params) }
                        invalidate()
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(longPressRunnable)
                    velocityTracker?.addMovement(event)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vx = velocityTracker?.xVelocity ?: 0f
                    val vy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null

                    if (!longPressTriggered) {
                        val now = SystemClock.uptimeMillis()
                        val elapsed = now - downTimeMs
                        val tapSlop = 6f * resources.displayMetrics.density
                        if (maxDragDistance < tapSlop && elapsed < 420L) {
                            mascot.endDrag(0f, 0f)
                            if (!mascot.isHeld && now - lastTapUpMs <= 340L && EmoteRegistry.hasEmotes(mascot.petId)) {
                                lastTapUpMs = 0L
                                petViews.firstOrNull { it.view === this }?.let { entry ->
                                    launchEmoteOnOverlayEntry(entry, EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE)
                                }
                            } else {
                                lastTapUpMs = now
                                petViews.firstOrNull { it.view === this }?.let { showQuickMenuAbove(it) }
                            }
                        } else {
                            mascot.endDrag(vx, vy)
                        }
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private inner class WorldOverlayView(
        context: Context,
        private val world: WorldInstance,
        private val params: WindowManager.LayoutParams
    ) : View(context) {

        private val bitmapPaint = Paint(
            Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG
        )
        private val drawMatrix = Matrix()
        private var downRawX = 0f
        private var downRawY = 0f
        private var lastRawX = 0f
        private var lastRawY = 0f
        private var maxDragDistance = 0f
        private var downTimeMs = 0L
        private var lastTapUpMs = 0L

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val targetPx = maxOf(width, height).coerceAtLeast(32)
            val frameIdx = if (world.componentId == WorldRegistry.ID_BIRDS) world.birdFrameIndex else -1
            val bmp = WorldSpriteCache.getBitmapFrameFastOrQueue(
                context = context,
                componentId = world.componentId,
                variantIndex = world.variantIndex,
                targetSizePx = targetPx,
                frameIndex = frameIdx
            ) {
                if (isAttachedToWindow) invalidate()
            }

            if (world.characterState != null) {
                val rig = CharacterRigCache.getRigFastOrQueue(context, world.variantIndex) {
                    if (isAttachedToWindow) invalidate()
                }
                if (rig != null || !WorldSpriteCache.isPlaceholder(bmp)) {
                    CharacterCanvasRenderer.draw(
                        canvas = canvas,
                        width = width.toFloat(),
                        height = height.toFloat(),
                        characterBitmap = bmp,
                        world = world,
                        rigAssets = rig
                    )
                }
                return
            }

            if (world.dragonState != null) {
                val dragonRig = DragonRigCache.getRigFastOrQueue(context, world.variantIndex) {
                    if (isAttachedToWindow) invalidate()
                }
                val riderWorld = world.dragonState?.riderInstanceId?.let { rid ->
                    worldViews.firstOrNull { it.world.instanceId == rid }?.world
                }
                val riderSizePx = (targetPx * 0.55f).roundToInt().coerceAtLeast(48)
                val riderBmp = riderWorld?.let { rw ->
                    WorldSpriteCache.getBitmapFrameFastOrQueue(
                        context = context,
                        componentId = rw.componentId,
                        variantIndex = rw.variantIndex,
                        targetSizePx = riderSizePx
                    ) {
                        if (isAttachedToWindow) invalidate()
                    }
                }
                val riderRig = riderWorld?.let { rw ->
                    CharacterRigCache.getRigFastOrQueue(context, rw.variantIndex) {
                        if (isAttachedToWindow) invalidate()
                    }
                }
                if (dragonRig != null || !WorldSpriteCache.isPlaceholder(bmp)) {
                    DragonCanvasRenderer.draw(
                        canvas = canvas,
                        width = width.toFloat(),
                        height = height.toFloat(),
                        dragonBitmap = bmp,
                        world = world,
                        frameAssets = dragonRig,
                        riderWorld = riderWorld,
                        riderBitmap = riderBmp,
                        riderRigAssets = riderRig
                    )
                }
                return
            }

            if (WorldSpriteCache.isPlaceholder(bmp)) return

            if (world.treeEcosystem != null) {
                TreeEcosystemCanvasRenderer.draw(
                    canvas = canvas,
                    width = width.toFloat(),
                    height = height.toFloat(),
                    treeBitmap = bmp,
                    world = world
                )
                return
            }

            if (world.waterfallState != null) {
                WaterfallCanvasRenderer.draw(
                    canvas = canvas,
                    width = width.toFloat(),
                    height = height.toFloat(),
                    waterfallBitmap = bmp,
                    world = world
                )
                return
            }

            val baseSx = width.toFloat() / bmp.width.toFloat()
            val baseSy = height.toFloat() / bmp.height.toFloat()
            val sx = if (world.shouldFlipHorizontal) -baseSx * world.scaleXFactor else baseSx * world.scaleXFactor
            val sy = baseSy * world.scaleYFactor
            bitmapPaint.alpha = (world.alpha * 255f).roundToInt().coerceIn(0, 255)

            drawMatrix.reset()
            drawMatrix.postTranslate(-bmp.width * 0.5f, -bmp.height * 0.5f)
            drawMatrix.postScale(sx, sy)
            drawMatrix.postRotate(world.rotationDeg)
            drawMatrix.postTranslate(width * 0.5f, height * 0.5f)
            canvas.drawBitmap(bmp, drawMatrix, bitmapPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dismissQuickMenu()
                    downRawX = event.rawX
                    downRawY = event.rawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    maxDragDistance = 0f
                    downTimeMs = SystemClock.uptimeMillis()
                    world.startDrag()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    val totalDist = hypot(event.rawX - downRawX, event.rawY - downRawY)
                    if (totalDist > maxDragDistance) maxDragDistance = totalDist

                    val safe = computeSafeDisplayBounds()
                    val itemPx = width.toFloat().coerceAtLeast(16f)
                    world.dragBy(dx, dy, safe.widthF, safe.heightF, itemPx)
                    world.characterState?.drainAudioEvents()?.forEach { evt ->
                        characterAudioManager?.handleEvent(evt)
                    }
                    world.dragonState?.drainAudioEvents()?.forEach { evt ->
                        characterAudioManager?.handleEvent(evt)
                    }
                    val maxX = (safe.left + safe.width - itemPx.roundToInt()).coerceAtLeast(safe.left)
                    val maxY = (safe.top + safe.height - itemPx.roundToInt()).coerceAtLeast(safe.top)
                    params.x = (safe.left + world.x.roundToInt()).coerceIn(safe.left, maxX)
                    params.y = (safe.top + world.y.roundToInt()).coerceIn(safe.top, maxY)
                    runCatching { windowManager.updateViewLayout(this, params) }
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    world.endDrag()
                    val now = SystemClock.uptimeMillis()
                    val elapsed = now - downTimeMs
                    val tapSlop = 6f * resources.displayMetrics.density
                    if (maxDragDistance < tapSlop && elapsed < 420L) {
                        val cState = world.characterState
                        val dState = world.dragonState
                        if (cState != null && now - lastTapUpMs <= 320L) {
                            lastTapUpMs = 0L
                            world.isStopped = false
                            cState.onDoubleTap()
                            cState.drainAudioEvents().forEach { evt ->
                                characterAudioManager?.handleEvent(evt)
                            }
                            repository.triggerWorldCharacterAction(world.instanceId)
                            dismissQuickMenu()
                        } else if (dState != null && now - lastTapUpMs <= 320L) {
                            lastTapUpMs = 0L
                            world.isStopped = false
                            dState.onDoubleTap()
                            dState.drainAudioEvents().forEach { evt ->
                                characterAudioManager?.handleEvent(evt)
                            }
                            dismissQuickMenu()
                        } else {
                            lastTapUpMs = now
                            if (cState != null) {
                                cState.onSingleTap((event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f))
                                cState.drainAudioEvents().forEach { evt ->
                                    characterAudioManager?.handleEvent(evt)
                                }
                            }
                            if (dState != null) {
                                dState.onSingleTap((event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f))
                                dState.drainAudioEvents().forEach { evt ->
                                    characterAudioManager?.handleEvent(evt)
                                }
                            }
                            worldViews.firstOrNull { it.view === this }?.let { showWorldQuickMenu(it) }
                        }
                    } else {
                        val safe = computeSafeDisplayBounds()
                        if (world.motionType == WorldMotionType.CHARACTER_ACTION) {
                            val baseSpritePx = computeSpriteSizePx(currentPrefs.size, safe).toFloat()
                            DragonRidingCoordinator.tryMountOnDragDrop(
                                dropped = world,
                                allInstances = worldViews.map { it.world },
                                stageW = safe.widthF,
                                stageH = safe.heightF,
                                baseSpritePx = baseSpritePx
                            )
                        }
                        world.characterState?.drainAudioEvents()?.forEach { evt ->
                            characterAudioManager?.handleEvent(evt)
                        }
                        world.dragonState?.drainAudioEvents()?.forEach { evt ->
                            characterAudioManager?.handleEvent(evt)
                        }
                        val itemPx = width.toFloat().coerceAtLeast(16f)
                        val (xf, yf) = world.normalizedPosition(safe.widthF, safe.heightF, itemPx)
                        repository.setWorldInstancePosition(world.instanceId, xf, yf)
                    }
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Desktop Companions",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Controls for active desktop companions on screen"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleLabel = if (currentPrefs.petsHidden) "Show" else "Hide"
        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PetOverlayService::class.java).apply { action = ACTION_TOGGLE_HIDE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, PetOverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val activeCount = currentPrefs.activeDisplayCount()
        val worldCount = currentPrefs.activeWorldCount
        val subtitle = if (currentPrefs.petsHidden) {
            "Companions hidden · Tap Show to resume"
        } else if (worldCount > 0) {
            "$activeCount companion${if (activeCount == 1) "" else "s"} · $worldCount world active"
        } else {
            "$activeCount companion${if (activeCount == 1) "" else "s"} active on screen"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Pets On Screen")
            .setContentText(subtitle)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, toggleLabel, toggleIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "pet_overlay_channel"
        private const val NOTIFICATION_ID = 4012
        const val ACTION_TOGGLE_HIDE = "com.petsonscreen.app.action.TOGGLE_HIDE"
        const val ACTION_STOP = "com.petsonscreen.app.action.STOP"

        fun syncServiceState(context: Context, prefs: PetAppPreferences) {
            val appCtx = context.applicationContext
            if (prefs.enabled && Settings.canDrawOverlays(appCtx)) {
                val intent = Intent(appCtx, PetOverlayService::class.java)
                ContextCompat.startForegroundService(appCtx, intent)
            } else {
                appCtx.stopService(Intent(appCtx, PetOverlayService::class.java))
            }
        }
    }
}
