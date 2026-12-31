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
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Public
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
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
import com.petsonscreen.app.engine.TICK_MS
import com.petsonscreen.app.engine.WorldInstance
import com.petsonscreen.app.model.WorldComponentDef
import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.sprites.WorldSpriteCache
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetButton
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.PetOutlinedButton
import com.petsonscreen.app.ui.theme.PetTextButton
import com.petsonscreen.app.ui.theme.TabularNumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun WorldSpriteFrame(
    componentId: String,
    variantIndex: Int,
    facingRight: Boolean = false,
    modifier: Modifier = Modifier,
    targetSizePx: Int = 256,
    scaleXFactor: Float = 1f,
    scaleYFactor: Float = 1f,
    rotationDeg: Float = 0f,
    alpha: Float = 1f
) {
    val context = LocalContext.current
    var cacheVersion by remember(componentId, variantIndex, targetSizePx) { mutableIntStateOf(0) }
    val imageBitmap = remember(componentId, variantIndex, targetSizePx, cacheVersion) {
        WorldSpriteCache.getComposeFrameFastOrQueue(
            context = context,
            componentId = componentId,
            variantIndex = variantIndex,
            targetSizePx = targetSizePx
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
fun WorldStageOverlayLayer(
    worldConfigs: List<WorldInstanceConfig>,
    baseSpritePx: Float,
    stageWidthPx: Float,
    stageHeightPx: Float,
    speed: Float,
    interactive: Boolean,
    onDuplicateWorld: (String) -> Unit = {},
    onCycleVariant: (String) -> Unit = {},
    onToggleHold: (String, Boolean) -> Unit = { _, _ -> },
    onAdjustScale: (String, Float) -> Unit = { _, _ -> },
    onRemoveWorld: (String) -> Unit = {},
    onUpdatePosition: (String, Float, Float) -> Unit = { _, _, _ -> }
) {
    if (worldConfigs.isEmpty()) return
    val density = LocalDensity.current
    val tapSlopPx = with(density) { 6.dp.toPx() }.coerceAtLeast(6f)

    val worldIdsKey = worldConfigs.map { it.instanceId }
    val instances = remember(worldIdsKey) {
        mutableStateListOf<WorldInstance>().apply {
            worldConfigs.forEachIndexed { idx, cfg ->
                val itemSizePx = WorldInstance.resolveItemSizePx(
                    baseSpriteSizePx = baseSpritePx,
                    scaleMultiplier = cfg.scaleMultiplier,
                    stageWidth = stageWidthPx,
                    stageHeight = stageHeightPx
                )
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

    // Keep live variant/hold/scale sync without recreating instances so movement stays smooth
    LaunchedEffect(worldConfigs) {
        worldConfigs.forEach { cfg ->
            instances.firstOrNull { it.instanceId == cfg.instanceId }?.let { inst ->
                inst.variantIndex = WorldRegistry.normalizeVariant(cfg.componentId, cfg.variantIndex)
                inst.isHeld = cfg.isHeld
                inst.scaleMultiplier = WorldRegistry.clampScale(cfg.scaleMultiplier)
            }
        }
    }

    var tickCounter by remember { mutableIntStateOf(0) }
    var activeWorldMenuId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeWorldMenuId) {
        instances.forEach { inst ->
            inst.isMenuOpen = (inst.instanceId == activeWorldMenuId)
        }
    }

    LaunchedEffect(worldIdsKey, stageWidthPx, stageHeightPx, speed, baseSpritePx) {
        instances.forEach { inst ->
            val sizePx = WorldInstance.resolveItemSizePx(
                baseSpritePx, inst.scaleMultiplier, stageWidthPx, stageHeightPx
            )
            inst.clampToBounds(stageWidthPx, stageHeightPx, sizePx)
        }
        while (isActive) {
            instances.forEach { inst ->
                val sizePx = WorldInstance.resolveItemSizePx(
                    baseSpritePx, inst.scaleMultiplier, stageWidthPx, stageHeightPx
                )
                inst.tick(stageWidthPx, stageHeightPx, sizePx, speed)
            }
            tickCounter++
            delay(TICK_MS)
        }
    }

    val currentTick = tickCounter
    if (currentTick >= 0) {
        instances.forEach { inst ->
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
                                                    activeWorldMenuId = inst.instanceId
                                                } else {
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
                WorldSpriteFrame(
                    componentId = inst.componentId,
                    variantIndex = inst.variantIndex,
                    facingRight = inst.facingRight,
                    targetSizePx = itemSizePx.roundToInt().coerceAtLeast(32),
                    scaleXFactor = inst.scaleXFactor,
                    scaleYFactor = inst.scaleYFactor,
                    rotationDeg = inst.rotationDeg,
                    alpha = inst.alpha,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (interactive && activeWorldMenuId != null) {
            val target = instances.firstOrNull { it.instanceId == activeWorldMenuId }
            if (target != null) {
                val def = WorldRegistry.findComponent(target.componentId)
                val hasMultiVariants = (def?.variantCount ?: 1) > 1
                val itemSizePx = WorldInstance.resolveItemSizePx(
                    baseSpritePx, target.scaleMultiplier, stageWidthPx, stageHeightPx
                )
                val menuWidthPx = with(density) { 290.dp.toPx() }
                val menuHeightPx = with(density) { 104.dp.toPx() }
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
                            VerticalDivider(
                                modifier = Modifier.height(18.dp),
                                thickness = 1.dp,
                                color = Color(0xFF353A47)
                            )
                            WorldQuickActionPill(
                                if (target.isHeld) "Float" else "Hold",
                                Color.White
                            ) {
                                val nextHeld = !target.isHeld
                                target.isHeld = nextHeld
                                onToggleHold(target.instanceId, nextHeld)
                                activeWorldMenuId = null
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
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                    text = "Tap Add above to place Clouds, Butterflies, Stars, Sun, or Moon — and resize or duplicate as many copies as you like.",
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
                                    text = styleLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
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
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isCurrent) PetColors.ChampagneTint else PetColors.CanvasBackground,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(0.9f)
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
