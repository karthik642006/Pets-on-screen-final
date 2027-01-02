package com.petsonscreen.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.petsonscreen.app.emote.EmoteCatalogEntry
import com.petsonscreen.app.emote.EmoteController
import com.petsonscreen.app.emote.EmoteHudState
import com.petsonscreen.app.emote.EmoteRegistry
import com.petsonscreen.app.engine.MascotInstance
import com.petsonscreen.app.engine.MascotState
import com.petsonscreen.app.engine.SpriteEdgeAlign
import com.petsonscreen.app.engine.TICK_MS
import com.petsonscreen.app.model.CommandEvent
import com.petsonscreen.app.model.EmoteTriggerEvent
import com.petsonscreen.app.model.PetCommandAction
import com.petsonscreen.app.model.PetScale
import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.sprites.PetSpriteCache
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.viewmodel.PendingBrainAction
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun PetSpriteFrame(
    petId: Int,
    frameIndex: Int,
    facingRight: Boolean,
    modifier: Modifier = Modifier,
    targetSizePx: Int = 256,
    edgeAlign: SpriteEdgeAlign = SpriteEdgeAlign.NONE
) {
    val context = LocalContext.current
    var scaledVersion by remember(petId, frameIndex, targetSizePx) { mutableIntStateOf(0) }
    val imageBitmap = remember(petId, frameIndex, targetSizePx, scaledVersion) {
        PetSpriteCache.getComposeFrameFastOrQueue(context, petId, frameIndex, targetSizePx) {
            scaledVersion++
        }
    }
    val contentBounds = remember(petId, frameIndex, scaledVersion) {
        PetSpriteCache.getContentBoundsFastOrQueue(context, petId, frameIndex) {
            scaledVersion++
        }
    }
    Canvas(modifier = modifier) {
        val dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1))
        val shiftX = when (edgeAlign) {
            SpriteEdgeAlign.LEFT_WALL -> -(contentBounds.leftFrac * size.width)
            SpriteEdgeAlign.RIGHT_WALL -> +(contentBounds.leftFrac * size.width)
            else -> 0f
        }
        val shiftY = when (edgeAlign) {
            SpriteEdgeAlign.CEILING -> -(contentBounds.topFrac * size.height)
            SpriteEdgeAlign.FLOOR -> +((1f - contentBounds.bottomFrac) * size.height)
            else -> 0f
        }
        translate(left = shiftX, top = shiftY) {
            if (facingRight) {
                scale(scaleX = -1f, scaleY = 1f) {
                    drawImage(
                        image = imageBitmap,
                        dstSize = dstSize,
                        filterQuality = FilterQuality.High
                    )
                }
            } else {
                drawImage(
                    image = imageBitmap,
                    dstSize = dstSize,
                    filterQuality = FilterQuality.High
                )
            }
        }
    }
}

@Composable
fun PetQuickMenuPopup(
    visible: Boolean,
    emotes: List<EmoteCatalogEntry> = emptyList(),
    onPlayEmote: (String) -> Unit = {},
    onNavigateHome: () -> Unit,
    onNavigateSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .shadow(8.dp, RoundedCornerShape(22.dp))
                .clip(RoundedCornerShape(22.dp))
                .background(PetColors.ObsidianInk)
                .border(1.2.dp, PetColors.ChampagneGold, RoundedCornerShape(22.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (emotes.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    emotes.forEachIndexed { idx, entry ->
                        if (idx > 0) {
                            VerticalDivider(
                                modifier = Modifier.height(18.dp),
                                thickness = 1.dp,
                                color = Color(0xFF353A47)
                            )
                        }
                        val shortLabel = when (entry.id) {
                            EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND -> "Chopper"
                            EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE -> "Inferno"
                            EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER -> "Supercar"
                            else -> entry.title
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onPlayEmote(entry.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("quick_menu_emote_${entry.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = shortLabel,
                                color = PetColors.ChampagneGold,
                                fontFamily = CleanSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                HorizontalDivider(
                    color = Color(0xFF353A47),
                    thickness = 1.dp,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onNavigateHome)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("quick_menu_home"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Home",
                        color = Color.White,
                        fontFamily = CleanSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
                VerticalDivider(
                    modifier = Modifier.height(18.dp),
                    thickness = 1.dp,
                    color = Color(0xFF353A47)
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onNavigateSettings)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .testTag("quick_menu_settings"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Settings",
                        color = Color.White,
                        fontFamily = CleanSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun EmoteHudBar(
    hudState: EmoteHudState,
    onToggleMute: () -> Unit,
    onToggleFps: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!hudState.isActive) return
    val elapsedSec = (hudState.elapsedMs / 1000L).coerceAtLeast(0L)
    val totalSec = (hudState.durationMs / 1000L).coerceAtLeast(1L)

    Row(
        modifier = modifier
            .shadow(8.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(PetColors.ObsidianInk.copy(alpha = 0.94f))
            .border(1.2.dp, PetColors.ChampagneGold, RoundedCornerShape(24.dp))
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
            .testTag("emote_hud_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(PetColors.ChampagneGold)
        )
        Column(modifier = Modifier.padding(end = 4.dp)) {
            Text(
                text = hudState.title,
                color = Color.White,
                fontFamily = CleanSansFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                maxLines = 1
            )
            Text(
                text = if (hudState.isWarming) "Preparing..." else "${elapsedSec}s / ${totalSec}s",
                color = PetColors.ChampagneGold,
                fontFamily = CleanSansFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 10.sp
            )
        }
        Spacer(modifier = Modifier.width(2.dp))
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF1F232E))
                .clickable(onClick = onToggleFps)
                .padding(horizontal = 8.dp, vertical = 5.dp)
                .testTag("emote_hud_fps_toggle"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (hudState.is60Fps) "60 FPS" else "30 FPS",
                color = Color.White,
                fontFamily = CleanSansFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 10.sp
            )
        }
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.testTag("emote_hud_mute_toggle")
        ) {
            Icon(
                imageVector = if (hudState.isMuted) {
                    Icons.AutoMirrored.Filled.VolumeOff
                } else {
                    Icons.AutoMirrored.Filled.VolumeUp
                },
                contentDescription = if (hudState.isMuted) "Unmute emote audio" else "Mute emote audio",
                tint = if (hudState.isMuted) PetColors.SecondaryMuted else PetColors.ChampagneGold,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("emote_hud_close_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close emote",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun LivePetPlaygroundStage(
    petIds: List<Int>,
    interactive: Boolean,
    speed: Float = 1.5f,
    scale: Float = PetScale.DEFAULT_SIZE_MM,
    commandEvent: CommandEvent? = null,
    emoteEvent: EmoteTriggerEvent? = null,
    localEmoteTrigger: EmoteTriggerEvent? = null,
    ringThemeOverride: String = "AUTO",
    speechLocaleTag: String = "en-US",
    lastPetReply: String? = null,
    pendingAction: PendingBrainAction? = null,
    openEmotesPetId: Int? = null,
    onConsumeOpenEmotes: () -> Unit = {},
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    onNavigateHome: () -> Unit = {},
    onNavigateSettings: () -> Unit = {},
    onStopPets: () -> Unit = {},
    onSendCommand: (String) -> Unit = {},
    onSendCommandForPet: ((String, Int) -> Unit)? = null,
    worldInstances: List<WorldInstanceConfig> = emptyList(),
    characterAudioMuted: Boolean = false,
    characterAudioVolume: Float = 0.85f,
    onDuplicateWorld: (String) -> Unit = {},
    onCycleWorldVariant: (String) -> Unit = {},
    onToggleWorldHold: (String, Boolean) -> Unit = { _, _ -> },
    onToggleWorldStopped: (String, Boolean) -> Unit = { _, _ -> },
    onResetWorldTreeGrowth: (String) -> Unit = {},
    onTriggerWorldAction: (String) -> Unit = {},
    onTriggerWorldDragonCommand: (String, String) -> Unit = { _, _ -> },
    onUpdateWorldGrowth: (String, Float) -> Unit = { _, _ -> },
    onAdjustWorldScale: (String, Float) -> Unit = { _, _ -> },
    onRemoveWorld: (String) -> Unit = {},
    onUpdateWorldPosition: (String, Float, Float) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val spriteSizePx = remember(scale, context) {
        PetScale.mmToPx(scale, context.resources.displayMetrics)
    }
    val densityPx = density.density
    val tapSlopPx = with(density) { 6.dp.toPx() }.coerceAtLeast(6f)

    BoxWithConstraints(modifier = modifier) {
        val rawWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(64f)
        val rawHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(64f)
        val maxStageSpritePx = (minOf(rawWidthPx, rawHeightPx) * 0.94f).coerceAtLeast(16f)
        val effectiveSpritePx = spriteSizePx.coerceIn(3f, maxStageSpritePx)
        val effectiveSpriteDp = with(density) { effectiveSpritePx.toDp() }
        val widthPx = rawWidthPx
        val heightPx = rawHeightPx

        val mascots = remember(petIds) {
            mutableStateListOf<MascotInstance>().apply {
                petIds.forEachIndexed { index, id ->
                    val startX = ((widthPx - effectiveSpritePx) * ((index + 1f) / (petIds.size + 1f)))
                        .coerceAtLeast(0f)
                    val startY = (heightPx * 0.15f) + (index * 16f)
                    add(MascotInstance(instanceKey = "stage_${index}_$id", petId = id, initialX = startX, initialY = startY))
                }
            }
        }

        var tickCounter by remember { mutableIntStateOf(0) }
        var emoteRenderTick by remember { mutableIntStateOf(0) }
        var activeMenuKey by remember { mutableStateOf<String?>(null) }
        var emotePickerKey by remember { mutableStateOf<String?>(null) }
        var speakOverlayKey by remember { mutableStateOf<String?>(null) }
        val lastTapTimes = remember { mutableStateMapOf<String, Long>() }

        LaunchedEffect(activeMenuKey, emotePickerKey, speakOverlayKey) {
            mascots.forEach { m ->
                m.isRingOpen = (m.instanceKey == activeMenuKey ||
                    m.instanceKey == emotePickerKey ||
                    m.instanceKey == speakOverlayKey)
            }
        }

        val emoteController = remember(context) {
            EmoteController(
                context = context,
                onInvalidateFrame = { emoteRenderTick++ },
                onEmoteEnded = { _ -> tickCounter++ }
            )
        }
        val hudState by emoteController.hudState.collectAsStateWithLifecycle()

        DisposableEffect(emoteController) {
            onDispose { emoteController.release() }
        }

        fun launchEmoteFor(mascot: MascotInstance, emoteId: String) {
            if (!EmoteRegistry.hasEmotes(mascot.petId)) return
            activeMenuKey = null
            val bounds = MascotInstance.computeBounds(widthPx, heightPx, effectiveSpritePx)
            if (mascot.y < bounds.maxY - effectiveSpritePx * 0.25f) {
                mascot.y = bounds.maxY
            }
            emoteController.startEmote(
                emoteId = emoteId,
                mascotInstanceKey = mascot.instanceKey,
                petId = mascot.petId,
                anchorProvider = {
                    EmoteController.computeBestSceneAnchor(
                        screenWidth = widthPx,
                        screenHeight = heightPx,
                        density = densityPx,
                        petX = mascot.x,
                        petY = mascot.y,
                        petSpriteSizePx = effectiveSpritePx
                    )
                }
            )
        }

        LaunchedEffect(activeMenuKey) {
            // Keep ring open until user picks an action or taps outside
        }

        LaunchedEffect(commandEvent?.seq) {
            val evt = commandEvent ?: return@LaunchedEffect
            mascots.forEach { m ->
                if (!emoteController.isMascotPaused(m.instanceKey)) {
                    m.applyCommand(evt.action, widthPx, heightPx, effectiveSpritePx)
                }
            }
        }

        var lastHandledEmoteSeq by remember { mutableStateOf(emoteEvent?.seq ?: 0L) }
        LaunchedEffect(emoteEvent?.seq) {
            val evt = emoteEvent ?: return@LaunchedEffect
            if (evt.seq <= lastHandledEmoteSeq) return@LaunchedEffect
            lastHandledEmoteSeq = evt.seq
            val target = mascots.firstOrNull { it.petId == evt.targetPetId } ?: return@LaunchedEffect
            launchEmoteFor(target, evt.emoteId)
        }

        LaunchedEffect(localEmoteTrigger?.seq) {
            val evt = localEmoteTrigger ?: return@LaunchedEffect
            val target = mascots.firstOrNull { it.petId == evt.targetPetId } ?: return@LaunchedEffect
            launchEmoteFor(target, evt.emoteId)
        }

        LaunchedEffect(openEmotesPetId) {
            val petId = openEmotesPetId ?: return@LaunchedEffect
            val target = mascots.firstOrNull { it.petId == petId } ?: mascots.firstOrNull()
            if (target != null) {
                activeMenuKey = null
                speakOverlayKey = null
                emotePickerKey = target.instanceKey
            }
            onConsumeOpenEmotes()
        }

        LaunchedEffect(petIds, widthPx, heightPx, speed, effectiveSpritePx) {
            mascots.forEach { it.clampToBounds(widthPx, heightPx, effectiveSpritePx) }
            while (isActive) {
                mascots.forEach { mascot ->
                    if (!emoteController.isMascotPaused(mascot.instanceKey)) {
                        mascot.tick(widthPx, heightPx, effectiveSpritePx, speed)
                        mascot.clampToBounds(widthPx, heightPx, effectiveSpritePx)
                    }
                }
                tickCounter++
                delay(TICK_MS)
            }
        }

        if (worldInstances.isNotEmpty()) {
            WorldStageOverlayLayer(
                worldConfigs = worldInstances,
                baseSpritePx = effectiveSpritePx,
                stageWidthPx = widthPx,
                stageHeightPx = heightPx,
                speed = speed,
                interactive = interactive,
                characterAudioMuted = characterAudioMuted,
                characterAudioVolume = characterAudioVolume,
                onDuplicateWorld = onDuplicateWorld,
                onCycleVariant = onCycleWorldVariant,
                onToggleHold = onToggleWorldHold,
                onToggleStopped = onToggleWorldStopped,
                onResetTreeGrowth = onResetWorldTreeGrowth,
                onTriggerCharacterAction = onTriggerWorldAction,
                onTriggerDragonCommand = onTriggerWorldDragonCommand,
                onUpdateGrowth = onUpdateWorldGrowth,
                onAdjustScale = onAdjustWorldScale,
                onRemoveWorld = onRemoveWorld,
                onUpdatePosition = onUpdateWorldPosition
            )
        }

        // Read tickCounter so Canvas frames recompose cleanly at 30ms
        val currentTick = tickCounter
        if (currentTick >= 0) {
            mascots.forEach { mascot ->
                val isEmotePaused = emoteController.isMascotPaused(mascot.instanceKey)
                val isMenuOpen = activeMenuKey == mascot.instanceKey && !isEmotePaused

                if (!isEmotePaused) {
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(mascot.x.roundToInt(), mascot.y.roundToInt()) }
                            .size(effectiveSpriteDp)
                            .then(
                                if (interactive) {
                                    Modifier.pointerInput(mascot.instanceKey, widthPx, heightPx, effectiveSpritePx) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                                                val downPos = down.position
                                                val downTime = down.uptimeMillis
                                                var maxDrag = 0f
                                                var longPressTriggered = false
                                                val tracker = VelocityTracker()
                                                tracker.addPosition(down.uptimeMillis, down.position)
                                                activeMenuKey = null
                                                mascot.startDrag()
                                                down.consume()

                                                val longPressJob: Job? = null

                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) {
                                                        longPressJob?.cancel()
                                                        if (!longPressTriggered) {
                                                            tracker.addPosition(change.uptimeMillis, change.position)
                                                            val vel = tracker.calculateVelocity()
                                                            val elapsed = change.uptimeMillis - downTime
                                                            if (maxDrag < tapSlopPx && elapsed < 420L) {
                                                                mascot.endDrag(0f, 0f)
                                                                lastTapTimes[mascot.instanceKey] = change.uptimeMillis
                                                                activeMenuKey = mascot.instanceKey
                                                            } else {
                                                                mascot.endDrag(vel.x, vel.y)
                                                            }
                                                        }
                                                        change.consume()
                                                        break
                                                    }
                                                    val delta = change.position - change.previousPosition
                                                    tracker.addPosition(change.uptimeMillis, change.position)
                                                    val dist = hypot(
                                                        (change.position.x - downPos.x),
                                                        (change.position.y - downPos.y)
                                                    )
                                                    if (dist > maxDrag) maxDrag = dist
                                                    if (maxDrag >= tapSlopPx) {
                                                        longPressJob?.cancel()
                                                    }
                                                    if (!longPressTriggered) {
                                                        mascot.dragBy(delta.x, delta.y, widthPx, heightPx, effectiveSpritePx)
                                                    }
                                                    change.consume()
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        PetSpriteFrame(
                            petId = mascot.petId,
                            frameIndex = mascot.currentFrameIndex,
                            facingRight = mascot.facingRight,
                            targetSizePx = effectiveSpritePx.roundToInt().coerceAtLeast(1),
                            edgeAlign = mascot.edgeAlign(),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Radial Action Ring overlay centered on selected character
            if (interactive && activeMenuKey != null) {
                val target = mascots.firstOrNull { it.instanceKey == activeMenuKey }
                if (target != null && !emoteController.isMascotPaused(target.instanceKey)) {
                    CharacterActionRing(
                        petId = target.petId,
                        centerX = target.x + effectiveSpritePx * 0.5f,
                        centerY = target.y + effectiveSpritePx * 0.5f,
                        stageWidthPx = widthPx,
                        stageHeightPx = heightPx,
                        ringThemeOverride = ringThemeOverride,
                        isHeld = target.isHeld,
                        onAction = { action ->
                            when (action) {
                                RingAction.EMOTE -> {
                                    activeMenuKey = null
                                    emotePickerKey = target.instanceKey
                                }
                                RingAction.HOLD -> {
                                    activeMenuKey = null
                                    if (target.isHeld) {
                                        target.releaseHold(widthPx, heightPx, effectiveSpritePx)
                                    } else {
                                        target.enterHold()
                                    }
                                    tickCounter++
                                }
                                RingAction.STOP -> {
                                    activeMenuKey = null
                                    target.isRingOpen = false
                                    onStopPets()
                                }
                                RingAction.SETTINGS -> {
                                    activeMenuKey = null
                                    target.isRingOpen = false
                                    onNavigateSettings()
                                }
                                RingAction.SPEAK -> {
                                    activeMenuKey = null
                                    speakOverlayKey = target.instanceKey
                                }
                            }
                        },
                        onDismiss = {
                            activeMenuKey = null
                            target.isRingOpen = false
                        }
                    )
                }
            }

            // Emote options picker for any character
            if (interactive && emotePickerKey != null) {
                val target = mascots.firstOrNull { it.instanceKey == emotePickerKey }
                if (target != null) {
                    EmotePickerCard(
                        petId = target.petId,
                        ringThemeOverride = ringThemeOverride,
                        onSelectEmote = { option ->
                            emotePickerKey = null
                            target.isRingOpen = false
                            if (option.isCinematic) {
                                launchEmoteFor(target, option.id)
                            } else {
                                when (option.id) {
                                    "action_jump" -> target.applyCommand(PetCommandAction.JUMP, widthPx, heightPx, effectiveSpritePx)
                                    "action_walk" -> target.applyCommand(PetCommandAction.WALK, widthPx, heightPx, effectiveSpritePx)
                                    "action_sit" -> target.applyCommand(PetCommandAction.SIT, widthPx, heightPx, effectiveSpritePx)
                                    "action_special" -> target.triggerSpecialAction(useSecondary = false)
                                    "action_special2" -> target.triggerSpecialAction(useSecondary = true)
                                }
                                tickCounter++
                            }
                        },
                        onDismiss = {
                            emotePickerKey = null
                            target.isRingOpen = false
                        }
                    )
                }
            }

            // Live Speak overlay for voice/text communication
            if (interactive && speakOverlayKey != null) {
                val target = mascots.firstOrNull { it.instanceKey == speakOverlayKey }
                if (target != null) {
                    SpeakOverlayCard(
                        petId = target.petId,
                        ringThemeOverride = ringThemeOverride,
                        speechLocaleTag = speechLocaleTag,
                        lastReply = lastPetReply,
                        pendingAction = pendingAction,
                        onConfirmAction = onConfirmAction,
                        onCancelAction = onCancelAction,
                        onSendSpokenText = { spoken ->
                            if (onSendCommandForPet != null) {
                                onSendCommandForPet(spoken, target.petId)
                            } else {
                                onSendCommand(spoken)
                            }
                        },
                        onDismiss = {
                            speakOverlayKey = null
                            target.isRingOpen = false
                        }
                    )
                }
            }
        }

        // Full-stage 2D cinematic emote layer + HUD
        if (hudState.isActive) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val frameSignal = emoteRenderTick
                if (frameSignal >= 0) {
                    drawIntoCanvas { canvas ->
                        emoteController.draw(canvas.nativeCanvas)
                    }
                }
            }

            EmoteHudBar(
                hudState = hudState,
                onToggleMute = { emoteController.toggleMute() },
                onToggleFps = { emoteController.toggleFps() },
                onCancel = { emoteController.cancel(notifyEnded = true) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp, start = 12.dp, end = 12.dp)
            )
        }
    }
}

@Composable
fun InAppPetOverlay(
    petIds: List<Int>,
    speed: Float,
    scale: Float = PetScale.DEFAULT_SIZE_MM,
    commandEvent: CommandEvent?,
    emoteEvent: EmoteTriggerEvent? = null,
    ringThemeOverride: String = "AUTO",
    speechLocaleTag: String = "en-US",
    lastPetReply: String? = null,
    pendingAction: PendingBrainAction? = null,
    openEmotesPetId: Int? = null,
    onConsumeOpenEmotes: () -> Unit = {},
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    onNavigateHome: () -> Unit,
    onNavigateSettings: () -> Unit,
    onStopPets: () -> Unit = {},
    onSendCommand: (String) -> Unit = {},
    onSendCommandForPet: ((String, Int) -> Unit)? = null,
    worldInstances: List<WorldInstanceConfig> = emptyList(),
    characterAudioMuted: Boolean = false,
    characterAudioVolume: Float = 0.85f,
    onDuplicateWorld: (String) -> Unit = {},
    onCycleWorldVariant: (String) -> Unit = {},
    onToggleWorldHold: (String, Boolean) -> Unit = { _, _ -> },
    onToggleWorldStopped: (String, Boolean) -> Unit = { _, _ -> },
    onResetWorldTreeGrowth: (String) -> Unit = {},
    onTriggerWorldAction: (String) -> Unit = {},
    onTriggerWorldDragonCommand: (String, String) -> Unit = { _, _ -> },
    onUpdateWorldGrowth: (String, Float) -> Unit = { _, _ -> },
    onAdjustWorldScale: (String, Float) -> Unit = { _, _ -> },
    onRemoveWorld: (String) -> Unit = {},
    onUpdateWorldPosition: (String, Float, Float) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    if (petIds.isEmpty() && worldInstances.isEmpty()) return
    LivePetPlaygroundStage(
        petIds = petIds,
        interactive = true,
        speed = speed,
        scale = scale,
        commandEvent = commandEvent,
        emoteEvent = emoteEvent,
        ringThemeOverride = ringThemeOverride,
        speechLocaleTag = speechLocaleTag,
        lastPetReply = lastPetReply,
        pendingAction = pendingAction,
        openEmotesPetId = openEmotesPetId,
        onConsumeOpenEmotes = onConsumeOpenEmotes,
        onConfirmAction = onConfirmAction,
        onCancelAction = onCancelAction,
        onNavigateHome = onNavigateHome,
        onNavigateSettings = onNavigateSettings,
        onStopPets = onStopPets,
        onSendCommand = onSendCommand,
        onSendCommandForPet = onSendCommandForPet,
        worldInstances = worldInstances,
        characterAudioMuted = characterAudioMuted,
        characterAudioVolume = characterAudioVolume,
        onDuplicateWorld = onDuplicateWorld,
        onCycleWorldVariant = onCycleWorldVariant,
        onToggleWorldHold = onToggleWorldHold,
        onToggleWorldStopped = onToggleWorldStopped,
        onResetWorldTreeGrowth = onResetWorldTreeGrowth,
        onTriggerWorldAction = onTriggerWorldAction,
        onTriggerWorldDragonCommand = onTriggerWorldDragonCommand,
        onUpdateWorldGrowth = onUpdateWorldGrowth,
        onAdjustWorldScale = onAdjustWorldScale,
        onRemoveWorld = onRemoveWorld,
        onUpdateWorldPosition = onUpdateWorldPosition,
        modifier = modifier.fillMaxSize()
    )
}
