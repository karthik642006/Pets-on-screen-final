package com.petsonscreen.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.petsonscreen.app.ui.theme.PetOutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import com.petsonscreen.app.ui.theme.PetTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.petsonscreen.app.model.PetAppPreferences
import com.petsonscreen.app.ui.components.PetSpriteFrame
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.TabularNumberStyle

private val COUNT_LABELS = listOf(
    "One at random",
    "Two at random",
    "Three at random",
    "Four at random",
    "Five at random",
    "Six at random",
    "Seven at random",
    "Eight at random",
    "Nine at random"
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    prefs: PetAppPreferences,
    canDrawOverlays: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectNumberOnScreen: (Int) -> Unit,
    onToggleDisplayPet: (Int) -> Unit,
    onClearSelectedDisplayPets: () -> Unit,
    onTogglePetsHidden: () -> Unit,
    onSlotEmptyClick: (Int) -> Unit,
    onSlotFilledClick: (Int) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCountPicker by remember { mutableStateOf(false) }

    val filledCount = prefs.filledSlotsCount
    val activeCount = prefs.activeDisplayCount()
    val pinnedPetIds = prefs.resolvedDisplayPetIds().orEmpty()
    val isPinned = pinnedPetIds.isNotEmpty()
    val pinnedNames = pinnedPetIds.mapNotNull { prefs.findPet(it)?.name }
    val pinnedNamesSummary = when {
        pinnedNames.isEmpty() -> ""
        pinnedNames.size <= 2 -> pinnedNames.joinToString(", ")
        else -> "${pinnedNames.take(2).joinToString(", ")} +${pinnedNames.size - 2}"
    }
    val worldSuffix = if (prefs.activeWorldCount > 0) {
        " · ${prefs.activeWorldCount} world"
    } else ""
    val subtitleText = when {
        !prefs.enabled || prefs.petsHidden -> "$filledCount of 9 slots filled · Paused"
        isPinned -> "$filledCount of 9 slots filled · Showing ${pinnedPetIds.size} selected$worldSuffix"
        else -> "$filledCount of 9 slots filled · $activeCount active on screen$worldSuffix"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PetColors.CanvasBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Editorial Header
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Pets On Screen",
                    style = MaterialTheme.typography.displaySmall
                )
                Text(
                    text = subtitleText,
                    style = TabularNumberStyle.copy(
                        fontSize = 14.sp,
                        color = PetColors.SecondaryMuted
                    )
                )
            }

            // Obsidian Master Switch Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = PetColors.ObsidianInk,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_master_switch_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Pets on Screen",
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                        val modeNote = when {
                            !prefs.enabled -> "Companions are resting"
                            prefs.petsHidden -> "Hidden via quick toggle"
                            canDrawOverlays -> "Floating over all apps"
                            else -> "Roaming inside app · Tap to enable overlay"
                        }
                        Text(
                            text = modeNote,
                            fontFamily = CleanSansFamily,
                            fontSize = 13.sp,
                            color = if (prefs.enabled && !canDrawOverlays) PetColors.ChampagneBorder else Color(0xFFA0A8B8),
                            modifier = if (prefs.enabled && !canDrawOverlays) {
                                Modifier.clickable(onClick = onRequestOverlayPermission)
                            } else Modifier
                        )
                    }

                    Switch(
                        checked = prefs.enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PetColors.ChampagneGold,
                            uncheckedThumbColor = Color(0xFFD0D5DD),
                            uncheckedTrackColor = Color(0xFF282C36),
                            uncheckedBorderColor = Color(0xFF3A3F4D)
                        ),
                        modifier = Modifier.testTag("home_enabled_switch")
                    )
                }
            }

            // Active Companions Picker + Hide/Show toggle
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = PetColors.CardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(20.dp))
                    .clickable { showCountPicker = true }
                    .testTag("home_active_companions_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(PetColors.ChampagneTint)
                                .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Group,
                                contentDescription = "Active Companions",
                                tint = PetColors.GoldInk,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp)
                        ) {
                            Text(
                                text = "Active Companions",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (isPinned) {
                                    "Selected: $pinnedNamesSummary"
                                } else {
                                    COUNT_LABELS[(prefs.numberOnScreen - 1).coerceIn(0, 8)]
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = if (isPinned) "${pinnedPetIds.size}" else "${prefs.numberOnScreen}",
                        style = TabularNumberStyle.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PetColors.GoldInk
                        )
                    )
                }
            }

            if (prefs.enabled) {
                PetOutlinedButton(
                    onClick = onTogglePetsHidden,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.dp,
                        if (prefs.petsHidden) PetColors.GoldInk else PetColors.ControlBorder
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (prefs.petsHidden) PetColors.ChampagneTint else PetColors.CardSurface,
                        contentColor = PetColors.ObsidianInk
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_hide_show_button")
                ) {
                    Icon(
                        imageVector = if (prefs.petsHidden) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                        contentDescription = null,
                        tint = if (prefs.petsHidden) PetColors.ChampagneGold else PetColors.ObsidianInk,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (prefs.petsHidden) "Show pets" else "Hide pets",
                        fontFamily = CleanSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
            }

            // Companion Roster 3x3 Grid
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = null,
                        tint = PetColors.SecondaryMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Companion Roster",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Text(
                    text = "$filledCount / 9",
                    style = TabularNumberStyle.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PetColors.SecondaryMuted
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (isPinned) 48.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isPinned) {
                        "Showing: $pinnedNamesSummary"
                    } else {
                        "Tap a pet to show on screen · Hold for details"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = if (isPinned) PetColors.GoldInk else PetColors.SecondaryMuted,
                        fontWeight = if (isPinned) FontWeight.Medium else FontWeight.Normal
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                if (isPinned) {
                    PetTextButton(
                        onClick = onClearSelectedDisplayPets,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("roster_reset_random_button")
                    ) {
                        Text(
                            text = "Random",
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = PetColors.ObsidianInk
                        )
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (row in 0 until 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (col in 0 until 3) {
                            val slotIdx = row * 3 + col
                            val petId = prefs.slots.getOrNull(slotIdx)
                            val pet = prefs.findPet(petId)
                            val isSelectedForScreen = pet != null && pet.id in pinnedPetIds
                            val slotNumber = String.format("%02d", slotIdx + 1)

                            val cardBg = if (isSelectedForScreen) {
                                PetColors.ChampagneTint
                            } else {
                                PetColors.CardSurface
                            }
                            val cardBorderColor = when {
                                isSelectedForScreen -> PetColors.ChampagneGold
                                pet != null && !isPinned -> PetColors.ChampagneBorder
                                else -> PetColors.HairlineBorder
                            }
                            val cardBorderWidth = if (isSelectedForScreen) 2.dp else 1.dp

                            val slotDescription = when {
                                pet == null -> "Empty slot $slotNumber. Tap to assign a companion."
                                isSelectedForScreen -> "${pet.name}, selected to display on screen. Tap to deselect or hold for details."
                                else -> "${pet.name}, not selected. Tap to display on screen or hold for details."
                            }

                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cardBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(0.84f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(
                                        width = cardBorderWidth,
                                        color = cardBorderColor,
                                        shape = RoundedCornerShape(18.dp)
                                    )
                                    .semantics { contentDescription = slotDescription }
                                    .combinedClickable(
                                        onClick = {
                                            if (pet != null) {
                                                onToggleDisplayPet(pet.id)
                                            } else {
                                                onSlotEmptyClick(slotIdx)
                                            }
                                        },
                                        onLongClick = {
                                            if (pet != null) {
                                                onSlotFilledClick(pet.id)
                                            }
                                        }
                                    )
                                    .testTag("roster_slot_${slotIdx + 1}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 8.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        text = slotNumber,
                                        style = TabularNumberStyle.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = when {
                                                isSelectedForScreen -> PetColors.GoldInk
                                                pet != null -> PetColors.ChampagneGold
                                                else -> PetColors.SubtleNumbers
                                            }
                                        ),
                                        modifier = Modifier.align(Alignment.TopStart)
                                    )

                                    if (pet != null) {
                                        Icon(
                                            imageVector = if (isSelectedForScreen) {
                                                Icons.Filled.CheckCircle
                                            } else {
                                                Icons.Outlined.RadioButtonUnchecked
                                            },
                                            contentDescription = null,
                                            tint = if (isSelectedForScreen) {
                                                PetColors.ChampagneGold
                                            } else {
                                                PetColors.SubtleNumbers
                                            },
                                            modifier = Modifier
                                                .size(18.dp)
                                                .align(Alignment.TopEnd)
                                        )

                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Bottom
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (isSelectedForScreen) PetColors.CardSurface else PetColors.StageBackground
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                PetSpriteFrame(
                                                    petId = pet.id,
                                                    frameIndex = 0,
                                                    facingRight = false,
                                                    modifier = Modifier.size(48.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Text(
                                                text = pet.name,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = PetColors.ObsidianInk
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isSelectedForScreen) "On screen" else "Tap to show",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = if (isSelectedForScreen) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (isSelectedForScreen) PetColors.GoldInk else PetColors.SecondaryMuted
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .align(Alignment.Center)
                                                .clip(CircleShape)
                                                .background(PetColors.CanvasBackground)
                                                .border(1.dp, PetColors.HairlineBorder, CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Add,
                                                contentDescription = "Assign companion to slot $slotNumber",
                                                tint = PetColors.SecondaryMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showCountPicker) {
        AlertDialog(
            onDismissRequest = { showCountPicker = false },
            containerColor = PetColors.CardSurface,
            title = {
                Text(
                    text = "Active Companions",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    COUNT_LABELS.forEachIndexed { idx, label ->
                        val count = idx + 1
                        val selected = !isPinned && prefs.numberOnScreen == count
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) PetColors.ChampagneTint else PetColors.CanvasBackground)
                                .border(
                                    1.dp,
                                    if (selected) PetColors.ChampagneGold else PetColors.HairlineBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    onSelectNumberOnScreen(count)
                                    showCountPicker = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                .testTag("active_count_option_$count"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = PetColors.GoldInk,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                PetTextButton(onClick = { showCountPicker = false }) {
                    Text("Close", color = PetColors.ObsidianInk)
                }
            }
        )
    }
}
