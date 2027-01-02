package com.petsonscreen.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.petsonscreen.app.characters.CharacterAnimState
import com.petsonscreen.app.characters.CharacterAudioManager
import com.petsonscreen.app.characters.SiblingSpatialInfo
import com.petsonscreen.app.dragons.DragonFlightState
import com.petsonscreen.app.dragons.DragonRegistry
import com.petsonscreen.app.engine.DragonRidingCoordinator
import com.petsonscreen.app.engine.TICK_MS
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.WorldComponentDef
import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.model.WorldMotionType
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.sprites.CharacterCanvasRenderer
import com.petsonscreen.app.sprites.CharacterRigCache
import com.petsonscreen.app.sprites.DragonCanvasRenderer
import com.petsonscreen.app.sprites.DragonRigCache
import com.petsonscreen.app.sprites.TreeEcosystemCanvasRenderer
import com.petsonscreen.app.sprites.WaterfallCanvasRenderer
import com.petsonscreen.app.sprites.WorldSpriteCache
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetButton
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.PetOutlinedButton
import com.petsonscreen.app.ui.theme.PetTextButton
import com.petsonscreen.app.ui.theme.TabularNumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun WorldSpriteFrame(
    componentId: String,
    variantIndex: Int,
    facingRight: Boolean = false,
    frameIndex: Int = -1,
    modifier: Modifier = Modifier,
    targetSizePx: Int = 256,
    scaleXFactor: Float = 1f,
    scaleYFactor: Float = 1f,
    rotationDeg: Float = 0f,
    alpha: Float = 1f
) {
    val context = LocalContext.current
    var cacheVersion by remember(componentId, variantIndex, targetSizePx, frameIndex) { mutableIntStateOf(0) }
    val imageBitmap = remember(componentId, variantIndex, targetSizePx, frameIndex, cacheVersion) {
        WorldSpriteCache.getComposeFrameFastOrQueue(
            context = context,
            componentId = componentId,
            variantIndex = variantIndex,
            targetSizePx = targetSizePx,
            frameIndex = frameIndex
        ) {
            cacheVersion++
        }
    }
    Canvas(
        modifier = modifier.graphicsLayer {
            this.scaleX = scaleXFactor
            this.scaleY = scaleYFactor
            this.rotationZ = rotationDeg
            this.alpha = alpha
        }
    ) {
        val dstSize = IntSize(
            size.width.roundToInt().coerceAtLeast(1),
            size.height.roundToInt().coerceAtLeast(1)
        )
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

@Composable
fun LivingTreeSpriteCanvas(
    world: WorldInstance,
    tickSignal: Int,
    targetSizePx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cacheVersion by remember(world.componentId, world.variantIndex, targetSizePx) {
        mutableIntStateOf(0)
    }
    val treeBitmap = remember(world.componentId, world.variantIndex, targetSizePx, cacheVersion) {
        WorldSpriteCache.getBitmapFrameFastOrQueue(
            context = context,
            componentId = world.componentId,
            variantIndex = world.variantIndex,
            targetSizePx = targetSizePx
        ) {
            cacheVersion++
        }
    }
    Canvas(modifier = modifier) {
        val tickRead = tickSignal
        val verRead = cacheVersion
        if (tickRead >= 0 && verRead >= 0 && !WorldSpriteCache.isPlaceholder(treeBitmap)) {
            drawIntoCanvas { canvas ->
                TreeEcosystemCanvasRenderer.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    treeBitmap = treeBitmap,
                    world = world
                )
            }
        }
    }
}

@Composable
fun LivingWaterfallSpriteCanvas(
    world: WorldInstance,
    tickSignal: Int,
    targetSizePx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cacheVersion by remember(world.componentId, world.variantIndex, targetSizePx) {
        mutableIntStateOf(0)
    }
    val waterfallBitmap = remember(world.componentId, world.variantIndex, targetSizePx, cacheVersion) {
        WorldSpriteCache.getBitmapFrameFastOrQueue(
            context = context,
            componentId = world.componentId,
            variantIndex = world.variantIndex,
            targetSizePx = targetSizePx
        ) {
            cacheVersion++
        }
    }
    Canvas(modifier = modifier) {
        val tickRead = tickSignal
        val verRead = cacheVersion
        if (tickRead >= 0 && verRead >= 0 && !WorldSpriteCache.isPlaceholder(waterfallBitmap)) {
            drawIntoCanvas { canvas ->
                WaterfallCanvasRenderer.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    waterfallBitmap = waterfallBitmap,
                    world = world
                )
            }
        }
    }
}

@Composable
fun LivingCharacterSpriteCanvas(
    world: WorldInstance,
    tickSignal: Int,
    targetSizePx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cacheVersion by remember(world.componentId, world.variantIndex, targetSizePx) {
        mutableIntStateOf(0)
    }
    val characterBitmap = remember(world.componentId, world.variantIndex, targetSizePx, cacheVersion) {
        WorldSpriteCache.getBitmapFrameFastOrQueue(
            context = context,
            componentId = world.componentId,
            variantIndex = world.variantIndex,
            targetSizePx = targetSizePx
        ) {
            cacheVersion++
        }
    }
    val rigAssets = remember(world.variantIndex, cacheVersion) {
        CharacterRigCache.getRigFastOrQueue(context, world.variantIndex) {
            cacheVersion++
        }
    }
    Canvas(modifier = modifier) {
        val tickRead = tickSignal
        val verRead = cacheVersion
        if (tickRead >= 0 && verRead >= 0 && (!WorldSpriteCache.isPlaceholder(characterBitmap) || rigAssets != null)) {
            drawIntoCanvas { canvas ->
                CharacterCanvasRenderer.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    characterBitmap = characterBitmap,
                    world = world,
                    rigAssets = rigAssets
                )
            }
        }
    }
}

@Composable
fun LivingDragonSpriteCanvas(
    world: WorldInstance,
    riderWorld: WorldInstance?,
    tickSignal: Int,
    targetSizePx: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cacheVersion by remember(world.componentId, world.variantIndex, targetSizePx) {
        mutableIntStateOf(0)
    }
    val dragonBitmap = remember(world.componentId, world.variantIndex, targetSizePx, cacheVersion) {
        WorldSpriteCache.getBitmapFrameFastOrQueue(
            context = context,
            componentId = world.componentId,
            variantIndex = world.variantIndex,
            targetSizePx = targetSizePx
        ) {
            cacheVersion++
        }
    }
    val dragonRigAssets = remember(world.variantIndex, cacheVersion) {
        DragonRigCache.getRigFastOrQueue(context, world.variantIndex) {
            cacheVersion++
        }
    }

    val riderVariant = riderWorld?.variantIndex ?: -1
    val riderSizeTarget = (targetSizePx * 0.55f).roundToInt().coerceAtLeast(48)
    var riderCacheVersion by remember(riderVariant, riderSizeTarget) { mutableIntStateOf(0) }
    val riderBitmap = remember(riderVariant, riderSizeTarget, riderCacheVersion) {
        if (riderWorld != null) {
            WorldSpriteCache.getBitmapFrameFastOrQueue(
                context = context,
                componentId = riderWorld.componentId,
                variantIndex = riderVariant,
                targetSizePx = riderSizeTarget
            ) {
                riderCacheVersion++
            }
        } else {
            null
        }
    }
    val riderRigAssets = remember(riderVariant, riderCacheVersion) {
        if (riderWorld != null) {
            CharacterRigCache.getRigFastOrQueue(context, riderVariant) {
                riderCacheVersion++
            }
        } else {
            null
        }
    }

    Canvas(modifier = modifier) {
        val tickRead = tickSignal
        val verRead = cacheVersion
        val rVerRead = riderCacheVersion
        if (tickRead >= 0 && verRead >= 0 && rVerRead >= 0 &&
            (!WorldSpriteCache.isPlaceholder(dragonBitmap) || dragonRigAssets != null)
        ) {
            drawIntoCanvas { canvas ->
                DragonCanvasRenderer.draw(
                    canvas = canvas.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    dragonBitmap = dragonBitmap,
                    world = world,
                    frameAssets = dragonRigAssets,
                    riderWorld = riderWorld,
                    riderBitmap = riderBitmap?.takeIf { !WorldSpriteCache.isPlaceholder(it) } ?: riderBitmap,
                    riderRigAssets = riderRigAssets
                )
            }
        }
    }
}

@Composable
fun WorldStageOverlayLayer(
    worldConfigs: List<WorldInstanceConfig>,
    baseSpritePx: Float,
    stageWidthPx: Float,
    stageHeightPx: Float,
    speed: Float,
    interactive: Boolean,
    characterAudioMuted: Boolean = false,
    characterAudioVolume: Float = 0.85f,
    onDuplicateWorld: (String) -> Unit = {},
    onCycleVariant: (String) -> Unit = {},
    onToggleHold: (String, Boolean) -> Unit = { _, _ -> },
    onToggleStopped: (String, Boolean) -> Unit = { _, _ -> },
    onResetTreeGrowth: (String) -> Unit = {},
    onTriggerCharacterAction: (String) -> Unit = {},
    onTriggerDragonCommand: (String, String) -> Unit = { _, _ -> },
    onUpdateGrowth: (String, Float) -> Unit = { _, _ -> },
    onAdjustScale: (String, Float) -> Unit = { _, _ -> },
    onRemoveWorld: (String) -> Unit = {},
    onUpdatePosition: (String, Float, Float) -> Unit = { _, _, _ -> }
) {
    if (worldConfigs.isEmpty()) return
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tapSlopPx = with(density) { 6.dp.toPx() }.coerceAtLeast(6f)

    val audioManager = remember(context) { CharacterAudioManager(context) }
    DisposableEffect(audioManager) {
        onDispose { audioManager.release() }
    }
    LaunchedEffect(characterAudioMuted, characterAudioVolume) {
        audioManager.setMuted(characterAudioMuted)
        audioManager.setVolume(characterAudioVolume)
    }

    val worldIdsKey = worldConfigs.map { it.instanceId }
    val handledRegrowSeqs = remember { mutableStateMapOf<String, Long>() }
    val handledActionSeqs = remember { mutableStateMapOf<String, Long>() }
    val handledDragonCmdSeqs = remember { mutableStateMapOf<String, Long>() }
    val lastSavedGrowths = remember { mutableStateMapOf<String, Float>() }
    val instances = remember(worldIdsKey) {
        mutableStateListOf<WorldInstance>().apply {
            worldConfigs.forEachIndexed { idx, cfg ->
                val itemSizePx = WorldInstance.resolveItemSizePx(
                    baseSpriteSizePx = baseSpritePx,
                    scaleMultiplier = cfg.scaleMultiplier,
                    stageWidth = stageWidthPx,
                    stageHeight = stageHeightPx
                )
                handledRegrowSeqs[cfg.instanceId] = cfg.growthResetSeq
                handledActionSeqs[cfg.instanceId] = cfg.actionTriggerSeq
                handledDragonCmdSeqs[cfg.instanceId] = cfg.dragonCommandSeq
                lastSavedGrowths[cfg.instanceId] = cfg.growthProgress
                add(
                    WorldInstance(
                        config = cfg,
                        stageWidth = stageWidthPx,
                        stageHeight = stageHeightPx,
                        itemSizePx = itemSizePx,
                        indexHint = idx
                    )
                )
            }
        }
    }

    // Keep live variant/hold/stop/scale/regrow/action/dragon sync without recreating instances so movement stays smooth
    LaunchedEffect(worldConfigs) {
        worldConfigs.forEach { cfg ->
            instances.firstOrNull { it.instanceId == cfg.instanceId }?.let { inst ->
                inst.variantIndex = WorldRegistry.normalizeVariant(cfg.componentId, cfg.variantIndex)
                inst.isHeld = cfg.isHeld
                inst.isStopped = cfg.isStopped
                inst.scaleMultiplier = WorldRegistry.clampScale(cfg.scaleMultiplier)
                val prevSeq = handledRegrowSeqs[cfg.instanceId] ?: cfg.growthResetSeq
                if (cfg.growthResetSeq > prevSeq) {
                    inst.growthProgress = WorldRegistry.TREE_INITIAL_GROWTH
                    inst.isStopped = false
                    inst.treeEcosystem?.clearParticlesForReset()
                    lastSavedGrowths[cfg.instanceId] = WorldRegistry.TREE_INITIAL_GROWTH
                }
                handledRegrowSeqs[cfg.instanceId] = cfg.growthResetSeq
                val prevActionSeq = handledActionSeqs[cfg.instanceId] ?: cfg.actionTriggerSeq
                if (cfg.actionTriggerSeq > prevActionSeq) {
                    inst.isStopped = false
                    inst.characterState?.triggerSignatureAction()
                }
                handledActionSeqs[cfg.instanceId] = cfg.actionTriggerSeq
                val prevDragonSeq = handledDragonCmdSeqs[cfg.instanceId] ?: cfg.dragonCommandSeq
                if (cfg.dragonCommandSeq > prevDragonSeq) {
                    inst.isStopped = false
                    val dState = inst.dragonState
                    if (dState != null) {
                        val sizePx = WorldInstance.resolveItemSizePx(
                            baseSpritePx, inst.scaleMultiplier, stageWidthPx, stageHeightPx
                        )
                        val maxX = (stageWidthPx - sizePx).coerceAtLeast(0f)
                        val maxY = (stageHeightPx - sizePx).coerceAtLeast(0f)
                        fun buildSibInfos() = instances.filter { it.instanceId != inst.instanceId }.map { sib ->
                            val sPx = WorldInstance.resolveItemSizePx(baseSpritePx, sib.scaleMultiplier, stageWidthPx, stageHeightPx)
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
                            "DIVE" -> dState.triggerDive(inst.x, inst.y, maxX, maxY)
                            "WALK" -> dState.triggerWalk(inst.x, inst.y, maxX, maxY, sizePx, buildSibInfos())
                            "TOGGLE_LAND_TAKEOFF" -> {
                                dState.toggleLandOrTakeOff(inst.x, inst.y, maxX, maxY, sizePx, buildSibInfos())
                            }
                            "TOGGLE_RIDE" -> {
                                DragonRidingCoordinator.toggleRideForInstance(
                                    inst, instances, stageWidthPx, stageHeightPx, baseSpritePx
                                )
                            }
                        }
                        dState.drainAudioEvents().forEach { audioManager.handleEvent(it) }
                    }
                }
                handledDragonCmdSeqs[cfg.instanceId] = cfg.dragonCommandSeq
            }
        }
    }

    var tickCounter by remember { mutableIntStateOf(0) }
    var activeWorldMenuId by remember { mutableStateOf<String?>(null) }
    val lastTapTimes = remember { mutableStateMapOf<String, Long>() }

    LaunchedEffect(activeWorldMenuId) {
        instances.forEach { inst ->
            inst.isMenuOpen = (inst.instanceId == activeWorldMenuId)
        }
    }

    LaunchedEffect(worldIdsKey, stageWidthPx, stageHeightPx, speed, baseSpritePx, lifecycleOwner) {
        instances.forEach { inst ->
            val sizePx = WorldInstance.resolveItemSizePx(
                baseSpritePx, inst.scaleMultiplier, stageWidthPx, stageHeightPx
            )
            inst.clampToBounds(stageWidthPx, stageHeightPx, sizePx)
        }
        while (isActive) {
            if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                val snapshotSiblings = instances.toList()
                snapshotSiblings.forEach { inst ->
                    val sizePx = WorldInstance.resolveItemSizePx(
                        baseSpritePx, inst.scaleMultiplier, stageWidthPx, stageHeightPx
                    )
                    inst.tickWithEnvironment(
                        playgroundWidth = stageWidthPx,
                        playgroundHeight = stageHeightPx,
                        itemSizePx = sizePx,
                        speed = speed,
                        siblings = snapshotSiblings,
                        siblingBaseSpritePx = baseSpritePx
                    )
                    inst.characterState?.drainAudioEvents()?.forEach { evt ->
                        audioManager.handleEvent(evt)
                    }
                    inst.dragonState?.drainAudioEvents()?.forEach { evt ->
                        audioManager.handleEvent(evt)
                    }
                    if (inst.motionType == WorldMotionType.LIVING_TREE) {
                        val saved = lastSavedGrowths[inst.instanceId] ?: inst.growthProgress
                        val hitFull = inst.growthProgress >= 0.999f && saved < 0.999f
                        if (hitFull || abs(inst.growthProgress - saved) >= 0.08f) {
                            lastSavedGrowths[inst.instanceId] = inst.growthProgress
                            onUpdateGrowth(inst.instanceId, inst.growthProgress)
                        }
                    }
                }
                tickCounter++
            }
            delay(TICK_MS)
        }
    }

    val currentTick = tickCounter
    if (currentTick >= 0) {
        instances.forEach { inst ->
            // Mounted characters render inside their dragon's canvas between wings
            if (inst.characterState?.mountedDragonId != null) return@forEach

            val itemSizePx = WorldInstance.resolveItemSizePx(
                baseSpritePx, inst.scaleMultiplier, stageWidthPx, stageHeightPx
            )
            val itemSizeDp = with(density) { itemSizePx.toDp() }
            Box(
                modifier = Modifier
                    .offset { IntOffset(inst.x.roundToInt(), inst.y.roundToInt()) }
                    .size(itemSizeDp)
                    .then(
                        if (interactive) {
                            Modifier.pointerInput(inst.instanceId, stageWidthPx, stageHeightPx, itemSizePx) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                                        val downPos = down.position
                                        val downTime = down.uptimeMillis
                                        var maxDrag = 0f
                                        activeWorldMenuId = null
                                        inst.startDrag()
                                        down.consume()

                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                inst.endDrag()
                                                val elapsed = change.uptimeMillis - downTime
                                                if (maxDrag < tapSlopPx && elapsed < 420L) {
                                                    val now = change.uptimeMillis
                                                    val prevTap = lastTapTimes[inst.instanceId] ?: 0L
                                                    val cState = inst.characterState
                                                    val dState = inst.dragonState
                                                    if (cState != null && now - prevTap <= 320L) {
                                                        lastTapTimes[inst.instanceId] = 0L
                                                        inst.isStopped = false
                                                        cState.onDoubleTap()
                                                        cState.drainAudioEvents().forEach { evt ->
                                                            audioManager.handleEvent(evt)
                                                        }
                                                        onTriggerCharacterAction(inst.instanceId)
                                                        activeWorldMenuId = null
                                                    } else if (dState != null && now - prevTap <= 320L) {
                                                        lastTapTimes[inst.instanceId] = 0L
                                                        inst.isStopped = false
                                                        dState.onDoubleTap()
                                                        dState.drainAudioEvents().forEach { evt ->
                                                            audioManager.handleEvent(evt)
                                                        }
                                                        activeWorldMenuId = null
                                                    } else {
                                                        lastTapTimes[inst.instanceId] = now
                                                        if (cState != null) {
                                                            cState.onSingleTap((downPos.x / itemSizePx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                                                            cState.drainAudioEvents().forEach { evt ->
                                                                audioManager.handleEvent(evt)
                                                            }
                                                        }
                                                        if (dState != null) {
                                                            dState.onSingleTap((downPos.x / itemSizePx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                                                            dState.drainAudioEvents().forEach { evt ->
                                                                audioManager.handleEvent(evt)
                                                            }
                                                        }
                                                        activeWorldMenuId = inst.instanceId
                                                    }
                                                } else {
                                                    if (inst.motionType == WorldMotionType.CHARACTER_ACTION) {
                                                        DragonRidingCoordinator.tryMountOnDragDrop(
                                                            dropped = inst,
                                                            allInstances = instances,
                                                            stageW = stageWidthPx,
                                                            stageH = stageHeightPx,
                                                            baseSpritePx = baseSpritePx
                                                        )
                                                    }
                                                    inst.characterState?.drainAudioEvents()?.forEach { evt ->
                                                        audioManager.handleEvent(evt)
                                                    }
                                                    inst.dragonState?.drainAudioEvents()?.forEach { evt ->
                                                        audioManager.handleEvent(evt)
                                                    }
                                                    val (xf, yf) = inst.normalizedPosition(
                                                        stageWidthPx, stageHeightPx, itemSizePx
                                                    )
                                                    onUpdatePosition(inst.instanceId, xf, yf)
                                                }
                                                change.consume()
                                                break
                                            }
                                            val delta = change.position - change.previousPosition
                                            val dist = hypot(
                                                change.position.x - downPos.x,
                                                change.position.y - downPos.y
                                            )
                                            if (dist > maxDrag) maxDrag = dist
                                            inst.dragBy(delta.x, delta.y, stageWidthPx, stageHeightPx, itemSizePx)
                                            inst.characterState?.drainAudioEvents()?.forEach { evt ->
                                                audioManager.handleEvent(evt)
                                            }
                                            inst.dragonState?.drainAudioEvents()?.forEach { evt ->
                                                audioManager.handleEvent(evt)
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
                if (inst.motionType == WorldMotionType.LIVING_TREE && inst.treeEcosystem != null) {
                    LivingTreeSpriteCanvas(
                        world = inst,
                        tickSignal = currentTick,
                        targetSizePx = itemSizePx.roundToInt().coerceAtLeast(64),
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (inst.motionType == WorldMotionType.WATERFALL && inst.waterfallState != null) {
                    LivingWaterfallSpriteCanvas(
                        world = inst,
                        tickSignal = currentTick,
                        targetSizePx = itemSizePx.roundToInt().coerceAtLeast(64),
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (inst.motionType == WorldMotionType.CHARACTER_ACTION && inst.characterState != null) {
                    LivingCharacterSpriteCanvas(
                        world = inst,
                        tickSignal = currentTick,
                        targetSizePx = itemSizePx.roundToInt().coerceAtLeast(64),
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (inst.motionType == WorldMotionType.DRAGON_FLIGHT && inst.dragonState != null) {
                    val mountedRider = inst.dragonState?.riderInstanceId?.let { rid ->
                        instances.firstOrNull { it.instanceId == rid }
                    }
                    LivingDragonSpriteCanvas(
                        world = inst,
                        riderWorld = mountedRider,
                        tickSignal = currentTick,
                        targetSizePx = itemSizePx.roundToInt().coerceAtLeast(96),
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    WorldSpriteFrame(
                        componentId = inst.componentId,
                        variantIndex = inst.variantIndex,
                        facingRight = inst.shouldFlipHorizontal,
                        frameIndex = if (inst.componentId == WorldRegistry.ID_BIRDS) inst.birdFrameIndex else -1,
                        targetSizePx = itemSizePx.roundToInt().coerceAtLeast(32),
                        scaleXFactor = inst.scaleXFactor,
                        scaleYFactor = inst.scaleYFactor,
                        rotationDeg = inst.rotationDeg,
                        alpha = inst.alpha,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (interactive && activeWorldMenuId != null) {
            val target = instances.firstOrNull { it.instanceId == activeWorldMenuId }
            if (target != null) {
                val def = WorldRegistry.findComponent(target.componentId)
                val hasMultiVariants = (def?.variantCount ?: 1) > 1
                val isLivingTree = target.motionType == WorldMotionType.LIVING_TREE
                val isCharacter = target.motionType == WorldMotionType.CHARACTER_ACTION && target.characterState != null
                val isDragon = target.motionType == WorldMotionType.DRAGON_FLIGHT && target.dragonState != null
                val hasAnyDragon = instances.any { it.motionType == WorldMotionType.DRAGON_FLIGHT && !it.isStopped }
                val hasAnyHero = instances.any { it.motionType == WorldMotionType.CHARACTER_ACTION && !it.isStopped }
                val charSpec = if (isCharacter) WorldRegistry.characterSpec(target.variantIndex) else null
                val itemSizePx = WorldInstance.resolveItemSizePx(
                    baseSpritePx, target.scaleMultiplier, stageWidthPx, stageHeightPx
                )
                val menuWidthPx = with(density) { (if (isCharacter || isDragon) 348.dp else 312.dp).toPx() }
                val menuHeightPx = with(density) { 154.dp.toPx() }
                val menuX = (target.x + itemSizePx * 0.5f - menuWidthPx * 0.5f)
                    .coerceIn(12f, (stageWidthPx - menuWidthPx - 12f).coerceAtLeast(12f))
                val menuY = if (target.y > stageHeightPx * 0.35f) {
                    (target.y - menuHeightPx - with(density) { 8.dp.toPx() }).coerceAtLeast(16f)
                } else {
                    (target.y + itemSizePx + with(density) { 8.dp.toPx() })
                        .coerceAtMost((stageHeightPx - menuHeightPx - with(density) { 12.dp.toPx() }).coerceAtLeast(16f))
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null
                        ) { activeWorldMenuId = null }
                ) {
                    Column(
                        modifier = Modifier
                            .offset { IntOffset(menuX.roundToInt(), menuY.roundToInt()) }
                            .shadow(8.dp, RoundedCornerShape(22.dp))
                            .clip(RoundedCornerShape(22.dp))
                            .background(PetColors.ObsidianInk)
                            .border(1.2.dp, PetColors.ChampagneGold, RoundedCornerShape(22.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            WorldQuickActionPill("Duplicate", PetColors.ChampagneGold) {
                                activeWorldMenuId = null
                                onDuplicateWorld(target.instanceId)
                            }
                            if (hasMultiVariants) {
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill("Style", Color.White) {
                                    onCycleVariant(target.instanceId)
                                }
                            }
                            if (isLivingTree) {
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill("Regrow", Color(0xFF80E5B5)) {
                                    target.growthProgress = WorldRegistry.TREE_INITIAL_GROWTH
                                    target.isStopped = false
                                    target.treeEcosystem?.clearParticlesForReset()
                                    onResetTreeGrowth(target.instanceId)
                                    activeWorldMenuId = null
                                }
                            }
                            if (charSpec != null) {
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill(charSpec.actionLabel, Color(0xFF9EE6FF)) {
                                    target.isStopped = false
                                    target.characterState?.triggerSignatureAction()
                                    onTriggerCharacterAction(target.instanceId)
                                    activeWorldMenuId = null
                                }
                            }
                            if (isDragon) {
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill(
                                    label = "Roar",
                                    textColor = Color(0xFFFFB74D),
                                    testTag = "world_quick_roar_${target.instanceId}"
                                ) {
                                    target.isStopped = false
                                    target.dragonState?.triggerRoar()
                                    target.dragonState?.drainAudioEvents()?.forEach { audioManager.handleEvent(it) }
                                    activeWorldMenuId = null
                                }
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill(
                                    label = "Dive",
                                    textColor = Color(0xFF9EE6FF),
                                    testTag = "world_quick_dive_${target.instanceId}"
                                ) {
                                    target.isStopped = false
                                    val maxX = (stageWidthPx - itemSizePx).coerceAtLeast(0f)
                                    val maxY = (stageHeightPx - itemSizePx).coerceAtLeast(0f)
                                    target.dragonState?.triggerDive(target.x, target.y, maxX, maxY)
                                    target.dragonState?.drainAudioEvents()?.forEach { audioManager.handleEvent(it) }
                                    activeWorldMenuId = null
                                }
                            }
                            VerticalDivider(
                                modifier = Modifier.height(18.dp),
                                thickness = 1.dp,
                                color = Color(0xFF353A47)
                            )
                            WorldQuickActionPill("Remove", Color(0xFFFF9B9B)) {
                                activeWorldMenuId = null
                                onRemoveWorld(target.instanceId)
                            }
                        }

                        HorizontalDivider(
                            color = Color(0xFF353A47),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            WorldQuickActionPill(
                                label = if (target.isStopped) "Start" else "Stop",
                                textColor = if (target.isStopped) Color(0xFF80E5B5) else Color(0xFFFFD580)
                            ) {
                                val nextStopped = !target.isStopped
                                target.isStopped = nextStopped
                                onToggleStopped(target.instanceId, nextStopped)
                            }
                            VerticalDivider(
                                modifier = Modifier.height(18.dp),
                                thickness = 1.dp,
                                color = Color(0xFF353A47)
                            )
                            WorldQuickActionPill(
                                label = if (target.isHeld) "Float" else "Hold",
                                textColor = if (target.isHeld) Color(0xFF80D8FF) else Color.White
                            ) {
                                val nextHeld = !target.isHeld
                                target.isHeld = nextHeld
                                target.characterState?.onHoldChanged(nextHeld)
                                target.dragonState?.onHoldChanged(nextHeld)
                                onToggleHold(target.instanceId, nextHeld)
                            }
                            if (isCharacter) {
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill("Dance", Color(0xFFFFC1E3)) {
                                    target.isStopped = false
                                    target.characterState?.setQuickState(CharacterAnimState.DANCING)
                                    target.characterState?.drainAudioEvents()?.forEach { audioManager.handleEvent(it) }
                                    activeWorldMenuId = null
                                }
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill("Rest", Color(0xFFB3E5FC)) {
                                    target.isStopped = false
                                    target.characterState?.setQuickState(CharacterAnimState.SITTING)
                                    activeWorldMenuId = null
                                }
                                if (hasAnyDragon) {
                                    VerticalDivider(
                                        modifier = Modifier.height(18.dp),
                                        thickness = 1.dp,
                                        color = Color(0xFF353A47)
                                    )
                                    WorldQuickActionPill(
                                        label = "Ride",
                                        textColor = Color(0xFFFFD54F),
                                        testTag = "world_quick_ride_${target.instanceId}"
                                    ) {
                                        DragonRidingCoordinator.toggleRideForInstance(
                                            target, instances, stageWidthPx, stageHeightPx, baseSpritePx
                                        )
                                        target.characterState?.drainAudioEvents()?.forEach { audioManager.handleEvent(it) }
                                        activeWorldMenuId = null
                                    }
                                }
                            }
                            if (isDragon) {
                                val dState = target.dragonState!!
                                val isGrounded = dState.flightState == DragonFlightState.LANDED ||
                                    dState.flightState == DragonFlightState.WALKING ||
                                    dState.flightState == DragonFlightState.RESTING ||
                                    dState.flightState == DragonFlightState.SWOOP_LANDING
                                fun collectSiblings() = instances.filter { it.instanceId != target.instanceId }.map { sib ->
                                    val sPx = WorldInstance.resolveItemSizePx(baseSpritePx, sib.scaleMultiplier, stageWidthPx, stageHeightPx)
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
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill(
                                    label = "Walk",
                                    textColor = Color(0xFFB9F6CA),
                                    testTag = "world_quick_walk_${target.instanceId}"
                                ) {
                                    target.isStopped = false
                                    val maxX = (stageWidthPx - itemSizePx).coerceAtLeast(0f)
                                    val maxY = (stageHeightPx - itemSizePx).coerceAtLeast(0f)
                                    dState.triggerWalk(target.x, target.y, maxX, maxY, itemSizePx, collectSiblings())
                                    dState.drainAudioEvents().forEach { audioManager.handleEvent(it) }
                                    activeWorldMenuId = null
                                }
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                WorldQuickActionPill(
                                    label = if (isGrounded) "Take Off" else "Land",
                                    textColor = Color(0xFF80E5B5),
                                    testTag = "world_quick_land_${target.instanceId}"
                                ) {
                                    target.isStopped = false
                                    val maxX = (stageWidthPx - itemSizePx).coerceAtLeast(0f)
                                    val maxY = (stageHeightPx - itemSizePx).coerceAtLeast(0f)
                                    dState.toggleLandOrTakeOff(target.x, target.y, maxX, maxY, itemSizePx, collectSiblings())
                                    dState.drainAudioEvents().forEach { audioManager.handleEvent(it) }
                                    activeWorldMenuId = null
                                }
                                if (hasAnyHero || dState.riderInstanceId != null) {
                                    VerticalDivider(
                                        modifier = Modifier.height(18.dp),
                                        thickness = 1.dp,
                                        color = Color(0xFF353A47)
                                    )
                                    WorldQuickActionPill(
                                        label = if (dState.riderInstanceId != null) "Dismount" else "Ride",
                                        textColor = Color(0xFFFFD54F),
                                        testTag = "world_quick_rider_${target.instanceId}"
                                    ) {
                                        DragonRidingCoordinator.toggleRideForInstance(
                                            target, instances, stageWidthPx, stageHeightPx, baseSpritePx
                                        )
                                        dState.drainAudioEvents().forEach { audioManager.handleEvent(it) }
                                        activeWorldMenuId = null
                                    }
                                }
                            }
                            if (isLivingTree) {
                                VerticalDivider(
                                    modifier = Modifier.height(18.dp),
                                    thickness = 1.dp,
                                    color = Color(0xFF353A47)
                                )
                                val growthPct = (target.growthProgress * 100f).roundToInt().coerceIn(25, 100)
                                Text(
                                    text = if (growthPct >= 100) "Full Grown" else "Grow $growthPct%",
                                    color = PetColors.ChampagneGold,
                                    fontFamily = CleanSansFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                        }

                        HorizontalDivider(
                            color = Color(0xFF353A47),
                            thickness = 1.dp,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            WorldQuickActionPill("− Smaller", Color.White) {
                                target.scaleMultiplier = WorldRegistry.adjustScale(
                                    target.scaleMultiplier,
                                    -WorldRegistry.SCALE_STEP_MULTIPLIER
                                )
                                onAdjustScale(target.instanceId, -WorldRegistry.SCALE_STEP_MULTIPLIER)
                            }
                            Text(
                                text = WorldRegistry.formatScalePercent(target.componentId, target.scaleMultiplier),
                                color = PetColors.ChampagneGold,
                                fontFamily = CleanSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            WorldQuickActionPill("+ Larger", Color.White) {
                                target.scaleMultiplier = WorldRegistry.adjustScale(
                                    target.scaleMultiplier,
                                    +WorldRegistry.SCALE_STEP_MULTIPLIER
                                )
                                onAdjustScale(target.instanceId, +WorldRegistry.SCALE_STEP_MULTIPLIER)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldQuickActionPill(
    label: String,
    textColor: Color,
    testTag: String? = null,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontFamily = CleanSansFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp
        )
    }
}

@Composable
fun WorldSectionContent(
    worldInstances: List<WorldInstanceConfig>,
    onAddWorldComponent: (componentId: String, variantIndex: Int?, scaleMultiplier: Float?) -> Unit,
    onDuplicateWorldInstance: (instanceId: String) -> Unit,
    onCycleWorldInstanceVariant: (instanceId: String) -> Unit,
    onSetWorldInstanceVariant: (instanceId: String, variantIndex: Int) -> Unit,
    onToggleWorldInstanceHold: (instanceId: String, isHeld: Boolean) -> Unit,
    onToggleWorldInstanceStopped: (instanceId: String, isStopped: Boolean) -> Unit,
    onResetWorldTreeGrowth: (instanceId: String) -> Unit,
    onTriggerWorldCharacterAction: (instanceId: String) -> Unit,
    onTriggerWorldDragonCommand: (instanceId: String, command: String) -> Unit = { _, _ -> },
    onSetWorldInstanceScale: (instanceId: String, scaleMultiplier: Float) -> Unit,
    onAdjustWorldInstanceScale: (instanceId: String, deltaMultiplier: Float) -> Unit,
    onAdjustWorldComponentScale: (componentId: String, deltaMultiplier: Float) -> Unit,
    onRemoveWorldInstance: (instanceId: String) -> Unit,
    onClearWorldInstances: () -> Unit
) {
    var pickerForComponent by remember { mutableStateOf<WorldComponentDef?>(null) }
    var pickerTargetInstance by remember { mutableStateOf<WorldInstanceConfig?>(null) }
    val catalogScales = remember { mutableStateMapOf<String, Float>() }

    // World Components Catalog
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = "World Elements",
            style = MaterialTheme.typography.titleLarge
        )

        WorldRegistry.components.forEach { def ->
            val activeOfType = worldInstances.filter { it.componentId == def.id }
            val placedCount = activeOfType.size
            val previewVariant = activeOfType.lastOrNull()?.variantIndex ?: 0
            val currentScale = activeOfType.lastOrNull()?.scaleMultiplier
                ?: (catalogScales[def.id] ?: def.defaultScaleMultiplier)

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = PetColors.CardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (placedCount > 0) 1.5.dp else 1.dp,
                        color = if (placedCount > 0) PetColors.ChampagneGold else PetColors.HairlineBorder,
                        shape = RoundedCornerShape(18.dp)
                    )
                    .testTag("world_catalog_${def.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(PetColors.ObsidianInk),
                            contentAlignment = Alignment.Center
                        ) {
                            WorldSpriteFrame(
                                componentId = def.id,
                                variantIndex = previewVariant,
                                targetSizePx = 128,
                                modifier = Modifier.size(54.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = def.name,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                if (placedCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(PetColors.ChampagneTint)
                                            .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "×$placedCount",
                                            style = TabularNumberStyle.copy(
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PetColors.GoldInk
                                            )
                                        )
                                    }
                                }
                            }
                            Text(
                                text = def.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (def.variantCount > 1) {
                                PetTextButton(
                                    onClick = {
                                        pickerTargetInstance = null
                                        pickerForComponent = def
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("world_styles_${def.id}")
                                ) {
                                    Text(
                                        text = "Choose style (${def.variantCount})",
                                        fontFamily = CleanSansFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = PetColors.GoldInk
                                    )
                                }
                            }
                        }

                        PetButton(
                            onClick = {
                                val existingOfType = activeOfType.lastOrNull()
                                if (existingOfType != null) {
                                    onDuplicateWorldInstance(existingOfType.instanceId)
                                } else {
                                    onAddWorldComponent(def.id, null, catalogScales[def.id])
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("world_add_${def.id}")
                        ) {
                            Icon(
                                imageVector = if (placedCount > 0) Icons.Filled.ContentCopy else Icons.Filled.Add,
                                contentDescription = if (placedCount > 0) "Duplicate ${def.name}" else "Add ${def.name}",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (placedCount > 0) "Duplicate" else "Add",
                                fontFamily = CleanSansFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    HorizontalDivider(color = PetColors.HairlineBorder, thickness = 1.dp)

                    WorldScaleControlRow(
                        label = "Size",
                        componentId = def.id,
                        componentName = def.name,
                        scaleMultiplier = currentScale,
                        onDecrease = {
                            if (activeOfType.isNotEmpty()) {
                                onAdjustWorldComponentScale(def.id, -WorldRegistry.SCALE_STEP_MULTIPLIER)
                            } else {
                                catalogScales[def.id] = WorldRegistry.adjustScale(
                                    currentScale,
                                    -WorldRegistry.SCALE_STEP_MULTIPLIER
                                )
                            }
                        },
                        onIncrease = {
                            if (activeOfType.isNotEmpty()) {
                                onAdjustWorldComponentScale(def.id, +WorldRegistry.SCALE_STEP_MULTIPLIER)
                            } else {
                                catalogScales[def.id] = WorldRegistry.adjustScale(
                                    currentScale,
                                    +WorldRegistry.SCALE_STEP_MULTIPLIER
                                )
                            }
                        },
                        onSliderChange = { nextScale ->
                            val clamped = WorldRegistry.clampScale(nextScale)
                            catalogScales[def.id] = clamped
                            if (activeOfType.isNotEmpty()) {
                                activeOfType.forEach { inst ->
                                    onSetWorldInstanceScale(inst.instanceId, clamped)
                                }
                            }
                        },
                        decreaseTestTag = "world_catalog_size_dec_${def.id}",
                        increaseTestTag = "world_catalog_size_inc_${def.id}"
                    )
                }
            }
        }
    }

    // Active Duplicable World Instances on Screen
    Spacer(modifier = Modifier.height(6.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Public,
                contentDescription = null,
                tint = PetColors.GoldInk,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Active on Screen (${worldInstances.size})",
                style = MaterialTheme.typography.titleLarge
            )
        }
        if (worldInstances.isNotEmpty()) {
            PetTextButton(
                onClick = onClearWorldInstances,
                modifier = Modifier.testTag("world_clear_all")
            ) {
                Text(
                    text = "Clear all",
                    color = PetColors.DestructiveRed,
                    fontFamily = CleanSansFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }
    }

    if (worldInstances.isEmpty()) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PetColors.CardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "No World elements added yet",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "Tap Add above to place Clouds, Butterflies, Birds, Stars, Sun, Moon, Living Trees, Waterfalls, Characters, or Dragons — and control, resize, or duplicate them.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    } else {
        val numberByType = mutableMapOf<String, Int>()
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            worldInstances.forEach { instance ->
                val def = WorldRegistry.findComponent(instance.componentId) ?: return@forEach
                val copyIndex = (numberByType[def.id] ?: 0) + 1
                numberByType[def.id] = copyIndex
                val styleLabel = WorldRegistry.variantLabel(def.id, instance.variantIndex)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PetColors.ChampagneTint,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(16.dp))
                        .testTag("world_instance_${instance.instanceId}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(PetColors.ObsidianInk)
                                    .then(
                                        if (def.variantCount > 1) {
                                            Modifier.clickable {
                                                pickerTargetInstance = instance
                                                pickerForComponent = def
                                            }
                                        } else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                WorldSpriteFrame(
                                    componentId = def.id,
                                    variantIndex = instance.variantIndex,
                                    targetSizePx = 96,
                                    modifier = Modifier.size(40.dp)
                                )
                            }

                            val isCharacterCard = def.id == WorldRegistry.ID_CHARACTERS
                            val isDragonCard = def.id == WorldRegistry.ID_DRAGONS
                            val characterSpec = if (isCharacterCard) WorldRegistry.characterSpec(instance.variantIndex) else null
                            val dragonSpec = if (isDragonCard) DragonRegistry.forVariant(instance.variantIndex) else null

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${def.name} #$copyIndex",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        characterSpec != null -> "$styleLabel · ${characterSpec.actionDescription}"
                                        dragonSpec != null -> "$styleLabel · ${dragonSpec.title}"
                                        else -> styleLabel
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = if (characterSpec != null) 2 else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (def.variantCount > 1) {
                                IconButton(
                                    onClick = { onCycleWorldInstanceVariant(instance.instanceId) },
                                    modifier = Modifier.testTag("world_cycle_${instance.instanceId}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Autorenew,
                                        contentDescription = "Switch ${def.name} style",
                                        tint = PetColors.ObsidianInk,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onDuplicateWorldInstance(instance.instanceId) },
                                modifier = Modifier.testTag("world_duplicate_${instance.instanceId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Duplicate ${def.name} #$copyIndex",
                                    tint = PetColors.GoldInk,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { onRemoveWorldInstance(instance.instanceId) },
                                modifier = Modifier.testTag("world_remove_${instance.instanceId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Remove ${def.name} #$copyIndex",
                                    tint = PetColors.DestructiveRed,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = PetColors.ChampagneBorder, thickness = 1.dp)

                        // Stop / Hold / Regrow / Action controls
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isTree = def.id == WorldRegistry.ID_TREES
                            val charSpec = if (def.id == WorldRegistry.ID_CHARACTERS) {
                                WorldRegistry.characterSpec(instance.variantIndex)
                            } else {
                                null
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (instance.isStopped) PetColors.ObsidianInk else PetColors.CardSurface,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        if (instance.isStopped) PetColors.ObsidianInk else PetColors.HairlineBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        onToggleWorldInstanceStopped(instance.instanceId, !instance.isStopped)
                                    }
                                    .testTag("world_stop_${instance.instanceId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (instance.isStopped) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                        contentDescription = if (instance.isStopped) "Resume ${def.name}" else "Stop ${def.name}",
                                        tint = if (instance.isStopped) Color.White else PetColors.ObsidianInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (instance.isStopped) "Resume" else "Stop",
                                        fontFamily = CleanSansFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (instance.isStopped) Color.White else PetColors.ObsidianInk
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (instance.isHeld) PetColors.ObsidianInk else PetColors.CardSurface,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        1.dp,
                                        if (instance.isHeld) PetColors.ObsidianInk else PetColors.HairlineBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        onToggleWorldInstanceHold(instance.instanceId, !instance.isHeld)
                                    }
                                    .testTag("world_hold_${instance.instanceId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (instance.isHeld) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                        contentDescription = if (instance.isHeld) "Release ${def.name}" else "Hold ${def.name}",
                                        tint = if (instance.isHeld) PetColors.ChampagneGold else PetColors.ObsidianInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (instance.isHeld) "Held" else "Hold",
                                        fontFamily = CleanSansFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = if (instance.isHeld) Color.White else PetColors.ObsidianInk
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            if (isTree) {
                                val growthPct = (instance.growthProgress * 100f).roundToInt().coerceIn(25, 100)
                                Text(
                                    text = if (growthPct >= 100) "Full Grown" else "$growthPct% Grown",
                                    style = TabularNumberStyle.copy(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PetColors.GoldInk
                                    )
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onResetWorldTreeGrowth(instance.instanceId)
                                        }
                                        .testTag("world_regrow_${instance.instanceId}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Regrow ${def.name} #$copyIndex",
                                            tint = PetColors.GoldInk,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Regrow",
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.GoldInk
                                        )
                                    }
                                }
                            } else if (charSpec != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onTriggerWorldCharacterAction(instance.instanceId)
                                        }
                                        .testTag("world_action_${instance.instanceId}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = "Trigger ${charSpec.actionLabel} for ${def.name} #$copyIndex",
                                            tint = PetColors.GoldInk,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = charSpec.actionLabel,
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.GoldInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            } else if (def.id == WorldRegistry.ID_DRAGONS) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onTriggerWorldDragonCommand(instance.instanceId, "ROAR")
                                        }
                                        .testTag("world_dragon_roar_${instance.instanceId}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = "Roar ${def.name} #$copyIndex",
                                            tint = PetColors.GoldInk,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Roar",
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.GoldInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onTriggerWorldDragonCommand(instance.instanceId, "TOGGLE_LAND_TAKEOFF")
                                        }
                                        .testTag("world_dragon_flight_${instance.instanceId}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Land / Fly",
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.ObsidianInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (def.id == WorldRegistry.ID_DRAGONS) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onTriggerWorldDragonCommand(instance.instanceId, "DIVE")
                                        }
                                        .testTag("world_dragon_dive_${instance.instanceId}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Dive",
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.ObsidianInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onTriggerWorldDragonCommand(instance.instanceId, "WALK")
                                        }
                                        .testTag("world_dragon_walk_${instance.instanceId}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Walk",
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.ObsidianInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                        .clickable {
                                            onTriggerWorldDragonCommand(instance.instanceId, "TOGGLE_RIDE")
                                        }
                                        .testTag("world_dragon_ride_${instance.instanceId}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Ride Hero",
                                            fontFamily = CleanSansFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.sp,
                                            color = PetColors.GoldInk,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = PetColors.ChampagneBorder, thickness = 1.dp)

                        WorldScaleControlRow(
                            label = "Size",
                            componentId = def.id,
                            componentName = "${def.name} #$copyIndex",
                            scaleMultiplier = instance.scaleMultiplier,
                            onDecrease = {
                                onAdjustWorldInstanceScale(
                                    instance.instanceId,
                                    -WorldRegistry.SCALE_STEP_MULTIPLIER
                                )
                            },
                            onIncrease = {
                                onAdjustWorldInstanceScale(
                                    instance.instanceId,
                                    +WorldRegistry.SCALE_STEP_MULTIPLIER
                                )
                            },
                            onSliderChange = { nextScale ->
                                onSetWorldInstanceScale(instance.instanceId, nextScale)
                            },
                            decreaseTestTag = "world_size_dec_${instance.instanceId}",
                            increaseTestTag = "world_size_inc_${instance.instanceId}"
                        )
                    }
                }
            }
        }
    }

    pickerForComponent?.let { componentDef ->
        val activeInstance = pickerTargetInstance
        AlertDialog(
            onDismissRequest = {
                pickerForComponent = null
                pickerTargetInstance = null
            },
            containerColor = PetColors.CardSurface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = if (activeInstance != null) {
                        "Pick ${componentDef.name} Style"
                    } else {
                        "Add ${componentDef.name} Style"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                val variantRows = (0 until componentDef.variantCount).chunked(3)
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    variantRows.forEach { rowIndices ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowIndices.forEach { variantIdx ->
                                val isCurrent = activeInstance?.variantIndex == variantIdx
                                val isCharactersPicker = componentDef.id == WorldRegistry.ID_CHARACTERS
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isCurrent) PetColors.ChampagneTint else PetColors.CanvasBackground,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(if (isCharactersPicker) 0.80f else 0.9f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (isCurrent) 2.dp else 1.dp,
                                            color = if (isCurrent) PetColors.ChampagneGold else PetColors.HairlineBorder,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            if (activeInstance != null) {
                                                onSetWorldInstanceVariant(activeInstance.instanceId, variantIdx)
                                            } else {
                                                onAddWorldComponent(
                                                    componentDef.id,
                                                    variantIdx,
                                                    catalogScales[componentDef.id]
                                                )
                                            }
                                            pickerForComponent = null
                                            pickerTargetInstance = null
                                        }
                                        .testTag("world_variant_${componentDef.id}_$variantIdx")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(6.dp)
                                    ) {
                                        if (isCurrent) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(PetColors.ChampagneGold),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = "Selected",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(52.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(PetColors.ObsidianInk),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                WorldSpriteFrame(
                                                    componentId = componentDef.id,
                                                    variantIndex = variantIdx,
                                                    targetSizePx = 104,
                                                    modifier = Modifier.size(44.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = WorldRegistry.variantLabel(componentDef.id, variantIdx),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = PetColors.ObsidianInk
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isCharactersPicker) {
                                                Text(
                                                    text = WorldRegistry.characterSpec(variantIdx).actionLabel,
                                                    fontFamily = CleanSansFamily,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 10.sp,
                                                    color = PetColors.GoldInk,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            } else if (componentDef.id == WorldRegistry.ID_DRAGONS) {
                                                Text(
                                                    text = DragonRegistry.forVariant(variantIdx).title,
                                                    fontFamily = CleanSansFamily,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 10.sp,
                                                    color = PetColors.GoldInk,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(3 - rowIndices.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                PetTextButton(onClick = {
                    pickerForComponent = null
                    pickerTargetInstance = null
                }) {
                    Text("Close", color = PetColors.ObsidianInk)
                }
            }
        )
    }
}

@Composable
private fun WorldScaleControlRow(
    label: String,
    componentId: String,
    componentName: String,
    scaleMultiplier: Float,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onSliderChange: (Float) -> Unit,
    decreaseTestTag: String,
    increaseTestTag: String
) {
    val safeScale = WorldRegistry.clampScale(scaleMultiplier)
    val canDecrease = safeScale > WorldRegistry.MIN_SCALE_MULTIPLIER + 0.01f
    val canIncrease = safeScale < WorldRegistry.MAX_SCALE_MULTIPLIER - 0.01f
    val pctLabel = WorldRegistry.formatScalePercent(componentId, safeScale)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "$label · $pctLabel",
            style = TabularNumberStyle.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = PetColors.ObsidianInk
            ),
            modifier = Modifier.width(72.dp)
        )

        IconButton(
            onClick = onDecrease,
            enabled = canDecrease,
            modifier = Modifier.testTag(decreaseTestTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "Decrease $componentName size",
                tint = if (canDecrease) PetColors.ObsidianInk else PetColors.SecondaryMuted,
                modifier = Modifier.size(18.dp)
            )
        }

        Slider(
            value = safeScale,
            onValueChange = onSliderChange,
            valueRange = WorldRegistry.MIN_SCALE_MULTIPLIER..WorldRegistry.MAX_SCALE_MULTIPLIER,
            colors = SliderDefaults.colors(
                thumbColor = PetColors.GoldInk,
                activeTrackColor = PetColors.ChampagneGold,
                inactiveTrackColor = PetColors.HairlineBorder
            ),
            modifier = Modifier.weight(1f)
        )

        IconButton(
            onClick = onIncrease,
            enabled = canIncrease,
            modifier = Modifier.testTag(increaseTestTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Increase $componentName size",
                tint = if (canIncrease) PetColors.ObsidianInk else PetColors.SecondaryMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
