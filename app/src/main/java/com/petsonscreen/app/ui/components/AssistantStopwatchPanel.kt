package com.petsonscreen.app.ui.components

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.petsonscreen.app.model.AlarmTimeHelper
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.TabularNumberStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDateTime
import java.util.Locale

data class StopwatchLap(
    val number: Int,
    val splitMs: Long,
    val totalMs: Long
)

data class StopwatchUiState(
    val isRunning: Boolean = false,
    val elapsedBeforeStartMs: Long = 0L,
    val startedAtElapsedRealtimeMs: Long = 0L,
    val laps: List<StopwatchLap> = emptyList()
) {
    fun currentElapsedMs(nowElapsedRealtimeMs: Long = SystemClock.elapsedRealtime()): Long {
        return if (isRunning) {
            elapsedBeforeStartMs + (nowElapsedRealtimeMs - startedAtElapsedRealtimeMs).coerceAtLeast(0L)
        } else {
            elapsedBeforeStartMs
        }
    }
}

data class ActiveQuickAlarmUiState(
    val alarmId: String,
    val title: String,
    val targetTimeLabel: String,
    val totalDurationMs: Long,
    val endsAtEpochMs: Long
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StopwatchAndQuickAlarmTab(
    now: LocalDateTime,
    is24Hour: Boolean,
    stopwatchState: StopwatchUiState,
    activeQuickAlarm: ActiveQuickAlarmUiState?,
    onStartStopwatch: () -> Unit,
    onPauseStopwatch: () -> Unit,
    onLapStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onStartQuickAlarm: (durationSeconds: Long, label: String, soundPreset: String) -> Unit,
    onCancelQuickAlarm: (alarmId: String) -> Unit,
    onExtendQuickAlarm: ((alarmId: String, extraSeconds: Long) -> Unit)? = null,
    initialMode: String = "QuickAlarm"
) {
    var mode by remember(initialMode) { mutableStateOf(initialMode) } // "QuickAlarm" | "Stopwatch"

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Mode switcher pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val modes = listOf(
                "QuickAlarm" to stringResource(R.string.assistant_quick_alarm_mode),
                "Stopwatch" to stringResource(R.string.assistant_stopwatch_mode)
            )
            modes.forEach { (key, label) ->
                val selected = mode == key
                Button(
                    onClick = { mode = key },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) PetColors.ObsidianInk else PetColors.CardSurface,
                        contentColor = if (selected) Color.White else PetColors.ObsidianInk
                    ),
                    border = if (selected) null else BorderStroke(1.dp, PetColors.HairlineBorder),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("stopwatch_mode_$key")
                ) {
                    Icon(
                        imageVector = if (key == "QuickAlarm") Icons.Filled.Alarm else Icons.Filled.Timer,
                        contentDescription = null,
                        tint = if (selected) PetColors.ChampagneGold else PetColors.SecondaryMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        fontFamily = CleanSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (mode == "QuickAlarm") {
            QuickAlarmCard(
                now = now,
                is24Hour = is24Hour,
                activeQuickAlarm = activeQuickAlarm,
                onStartQuickAlarm = onStartQuickAlarm,
                onCancelQuickAlarm = onCancelQuickAlarm,
                onExtendQuickAlarm = onExtendQuickAlarm
            )
        } else {
            StopwatchCard(
                state = stopwatchState,
                onStart = onStartStopwatch,
                onPause = onPauseStopwatch,
                onLap = onLapStopwatch,
                onReset = onResetStopwatch
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickAlarmCard(
    now: LocalDateTime,
    is24Hour: Boolean,
    activeQuickAlarm: ActiveQuickAlarmUiState?,
    onStartQuickAlarm: (durationSeconds: Long, label: String, soundPreset: String) -> Unit,
    onCancelQuickAlarm: (alarmId: String) -> Unit,
    onExtendQuickAlarm: ((alarmId: String, extraSeconds: Long) -> Unit)? = null
) {
    var hours by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(5) }
    var seconds by remember { mutableIntStateOf(0) }
    var label by remember { mutableStateOf("") }
    var selectedSound by remember { mutableStateOf("Chime") }

    val totalSeconds = (hours * 3600L) + (minutes * 60L) + seconds
    val previewTarget = now.plusSeconds(totalSeconds.coerceAtLeast(1L))
    val previewTimeLabel = if (is24Hour) {
        AlarmTimeHelper.formatTime24h(previewTarget.hour, previewTarget.minute, previewTarget.second)
    } else {
        AlarmTimeHelper.formatTime12h(previewTarget.hour, previewTarget.minute, previewTarget.second)
    }

    // Smooth remaining countdown when a quick alarm is active
    var epochNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(activeQuickAlarm?.alarmId) {
        if (activeQuickAlarm != null) {
            while (isActive) {
                epochNowMs = System.currentTimeMillis()
                if (epochNowMs >= activeQuickAlarm.endsAtEpochMs) break
                delay(200L)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PetColors.CardSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(22.dp))
            .testTag("quick_alarm_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.assistant_quick_alarm_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = PetColors.ObsidianInk
                )
                Text(
                    text = stringResource(R.string.assistant_quick_alarm_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = PetColors.SecondaryMuted
                )
            }

            if (activeQuickAlarm != null) {
                val remainingMs = (activeQuickAlarm.endsAtEpochMs - epochNowMs).coerceAtLeast(0L)
                val progress = if (activeQuickAlarm.totalDurationMs > 0L) {
                    (1f - remainingMs.toFloat() / activeQuickAlarm.totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else 1f

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PetColors.ChampagneTint)
                        .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(18.dp))
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = activeQuickAlarm.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PetColors.ObsidianInk
                    )
                    Text(
                        text = AlarmTimeHelper.formatDuration(remainingMs, showCentiseconds = false),
                        style = TabularNumberStyle.copy(
                            fontSize = 44.sp,
                            fontWeight = FontWeight.Bold,
                            color = PetColors.ObsidianInk,
                            letterSpacing = (-1).sp
                        ),
                        modifier = Modifier.testTag("quick_alarm_remaining_text")
                    )
                    LinearProgressIndicator(
                        progress = { progress },
                        color = PetColors.ChampagneGold,
                        trackColor = Color.White,
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = stringResource(R.string.assistant_quick_alarm_scheduled, activeQuickAlarm.targetTimeLabel),
                        style = MaterialTheme.typography.bodySmall,
                        color = PetColors.SecondaryMuted,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onExtendQuickAlarm != null) {
                            OutlinedButton(
                                onClick = { onExtendQuickAlarm(activeQuickAlarm.alarmId, 60L) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, PetColors.ChampagneBorder),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = PetColors.CardSurface,
                                    contentColor = PetColors.ObsidianInk
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("quick_alarm_extend_button")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "+1 min",
                                    fontFamily = CleanSansFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { onCancelQuickAlarm(activeQuickAlarm.alarmId) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PetColors.DestructiveRed.copy(alpha = 0.5f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = PetColors.CardSurface,
                                contentColor = PetColors.DestructiveRed
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("quick_alarm_cancel_button")
                        ) {
                            Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.assistant_cancel_quick_alarm_button),
                                fontFamily = CleanSansFamily,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // Selected Duration Big Preview
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PetColors.CanvasBackground)
                    .padding(vertical = 14.dp, horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds),
                    style = TabularNumberStyle.copy(
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = PetColors.ObsidianInk
                    ),
                    modifier = Modifier.testTag("quick_alarm_duration_preview")
                )
                Text(
                    text = if (totalSeconds > 0L) "Rings at $previewTimeLabel" else "Choose at least 1 second",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (totalSeconds > 0L) PetColors.ChampagneGold else PetColors.DestructiveRed
                )
            }

            // Quick presets (including Next 5 min!)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val presets = listOf(
                    Triple("30s", Triple(0, 0, 30), 30L),
                    Triple("1 min", Triple(0, 1, 0), 60L),
                    Triple("2 min", Triple(0, 2, 0), 120L),
                    Triple("5 min", Triple(0, 5, 0), 300L),
                    Triple("10 min", Triple(0, 10, 0), 600L),
                    Triple("15 min", Triple(0, 15, 0), 900L),
                    Triple("30 min", Triple(0, 30, 0), 1800L),
                    Triple("1 hr", Triple(1, 0, 0), 3600L)
                )
                presets.forEach { (chipLabel, hms, presetSecs) ->
                    val selected = totalSeconds == presetSecs
                    FilterChip(
                        selected = selected,
                        onClick = {
                            hours = hms.first
                            minutes = hms.second
                            seconds = hms.third
                        },
                        label = {
                            Text(
                                text = chipLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PetColors.CanvasBackground,
                            labelColor = PetColors.ObsidianInk,
                            selectedContainerColor = PetColors.ChampagneTint,
                            selectedLabelColor = PetColors.ObsidianInk
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = PetColors.HairlineBorder,
                            selectedBorderColor = PetColors.ChampagneGold
                        ),
                        modifier = Modifier.testTag("quick_alarm_preset_${presetSecs}s")
                    )
                }
            }

            // Custom Hours / Minutes / Seconds steppers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DurationUnitStepper(
                    label = "Hours",
                    value = hours,
                    onDecrement = { hours = if (hours <= 0) 23 else hours - 1 },
                    onIncrement = { hours = if (hours >= 23) 0 else hours + 1 },
                    tagPrefix = "quick_hours",
                    modifier = Modifier.weight(1f)
                )
                DurationUnitStepper(
                    label = "Min",
                    value = minutes,
                    onDecrement = { minutes = if (minutes <= 0) 59 else minutes - 1 },
                    onIncrement = { minutes = if (minutes >= 59) 0 else minutes + 1 },
                    tagPrefix = "quick_minutes",
                    modifier = Modifier.weight(1f)
                )
                DurationUnitStepper(
                    label = "Sec",
                    value = seconds,
                    onDecrement = { seconds = if (seconds <= 0) 59 else seconds - 1 },
                    onIncrement = { seconds = if (seconds >= 59) 0 else seconds + 1 },
                    tagPrefix = "quick_seconds",
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text(stringResource(R.string.assistant_quick_alarm_label_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_alarm_label_input")
            )

            // Sound preset chips
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Chime", "Bell", "Soft Tone", "Roar").forEach { sound ->
                    val selected = selectedSound == sound
                    FilterChip(
                        selected = selected,
                        onClick = { selectedSound = sound },
                        label = { Text(sound, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = PetColors.CanvasBackground,
                            labelColor = PetColors.ObsidianInk,
                            selectedContainerColor = PetColors.ChampagneTint,
                            selectedLabelColor = PetColors.ObsidianInk
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = PetColors.HairlineBorder,
                            selectedBorderColor = PetColors.ChampagneGold
                        )
                    )
                }
            }

            Button(
                onClick = {
                    if (totalSeconds > 0L) {
                        val finalLabel = label.trim().ifBlank {
                            "Timer (${AlarmTimeHelper.formatDuration(totalSeconds * 1000L)})"
                        }
                        onStartQuickAlarm(totalSeconds, finalLabel, selectedSound)
                    }
                },
                enabled = totalSeconds > 0L,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PetColors.ObsidianInk,
                    contentColor = Color.White,
                    disabledContainerColor = PetColors.StageBackground,
                    disabledContentColor = PetColors.SecondaryMuted
                ),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("quick_alarm_start_button")
            ) {
                Icon(Icons.Filled.Alarm, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.assistant_set_quick_alarm_button),
                    fontFamily = CleanSansFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun DurationUnitStepper(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PetColors.CanvasBackground,
        border = BorderStroke(1.dp, PetColors.HairlineBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = PetColors.SecondaryMuted
            )
            IconButton(
                onClick = onIncrement,
                modifier = Modifier.testTag("${tagPrefix}_plus")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Increase $label", tint = PetColors.ObsidianInk)
            }
            Text(
                text = String.format(Locale.US, "%02d", value),
                style = TabularNumberStyle.copy(
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = PetColors.ObsidianInk
                )
            )
            IconButton(
                onClick = onDecrement,
                modifier = Modifier.testTag("${tagPrefix}_minus")
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Decrease $label", tint = PetColors.ObsidianInk)
            }
        }
    }
}

@Composable
fun StopwatchCard(
    state: StopwatchUiState,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onLap: () -> Unit,
    onReset: () -> Unit
) {
    var tickMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.isRunning) {
        if (state.isRunning) {
            while (isActive) {
                tickMs = SystemClock.elapsedRealtime()
                delay(32L)
            }
        } else {
            tickMs = SystemClock.elapsedRealtime()
        }
    }
    val elapsedMs = state.currentElapsedMs(tickMs)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PetColors.CardSurface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(22.dp))
            .testTag("stopwatch_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.assistant_stopwatch_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = PetColors.ObsidianInk
                )
                Text(
                    text = stringResource(R.string.assistant_stopwatch_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = PetColors.SecondaryMuted
                )
            }

            // Stopwatch live readout box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(PetColors.CanvasBackground)
                    .border(
                        1.5.dp,
                        if (state.isRunning) PetColors.ChampagneGold else PetColors.HairlineBorder,
                        RoundedCornerShape(20.dp)
                    )
                    .padding(vertical = 28.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = AlarmTimeHelper.formatDuration(elapsedMs, showCentiseconds = true),
                    style = TabularNumberStyle.copy(
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        color = PetColors.ObsidianInk,
                        letterSpacing = (-1).sp
                    ),
                    modifier = Modifier.testTag("stopwatch_elapsed_text")
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.isRunning) {
                    OutlinedButton(
                        onClick = onLap,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PetColors.ChampagneBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PetColors.ChampagneTint,
                            contentColor = PetColors.ObsidianInk
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("stopwatch_lap_button")
                    ) {
                        Icon(Icons.Filled.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.assistant_stopwatch_lap),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = onPause,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PetColors.ObsidianInk,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("stopwatch_pause_button")
                    ) {
                        Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.assistant_stopwatch_pause),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else {
                    if (elapsedMs > 0L) {
                        OutlinedButton(
                            onClick = onReset,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, PetColors.HairlineBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = PetColors.ObsidianInk
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("stopwatch_reset_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.assistant_stopwatch_reset),
                                fontFamily = CleanSansFamily,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Button(
                        onClick = onStart,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PetColors.ObsidianInk,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .testTag("stopwatch_start_button")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (elapsedMs > 0L) R.string.assistant_stopwatch_resume else R.string.assistant_stopwatch_start
                            ),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Lap list
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.assistant_stopwatch_laps_header),
                    style = MaterialTheme.typography.titleSmall,
                    color = PetColors.ObsidianInk
                )
                if (state.laps.isEmpty()) {
                    Text(
                        text = stringResource(R.string.assistant_stopwatch_no_laps),
                        style = MaterialTheme.typography.bodySmall,
                        color = PetColors.SecondaryMuted,
                        textAlign = TextAlign.Start
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PetColors.CanvasBackground,
                        border = BorderStroke(1.dp, PetColors.HairlineBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            state.laps.forEachIndexed { idx, lap ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Lap ${lap.number}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = PetColors.ChampagneGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "+${AlarmTimeHelper.formatDuration(lap.splitMs, showCentiseconds = true)}",
                                        style = TabularNumberStyle.copy(
                                            fontSize = 13.sp,
                                            color = PetColors.SecondaryMuted
                                        )
                                    )
                                    Text(
                                        text = AlarmTimeHelper.formatDuration(lap.totalMs, showCentiseconds = true),
                                        style = TabularNumberStyle.copy(
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PetColors.ObsidianInk
                                        )
                                    )
                                }
                                if (idx < state.laps.lastIndex) {
                                    HorizontalDivider(color = PetColors.HairlineBorder)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
