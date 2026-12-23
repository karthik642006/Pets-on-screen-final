package com.petsonscreen.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AlarmAdd
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Schedule
import com.petsonscreen.app.ui.theme.PetButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.petsonscreen.app.ui.theme.PetOutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import com.petsonscreen.app.ui.theme.PetTextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmTimeHelper
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.EditorialSerifFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.TabularNumberStyle
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun rememberCurrentDateTime(): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            val current = LocalDateTime.now()
            now = current
            val millisUntilNextSecond = 1000L - (System.currentTimeMillis() % 1000L)
            delay(millisUntilNextSecond.coerceIn(200L, 1000L))
        }
    }
    return now
}

@Composable
fun RealTimeClockCard(
    now: LocalDateTime,
    is24Hour: Boolean,
    onToggle24Hour: () -> Unit,
    onSetAlarmClick: () -> Unit,
    onOpenCalendarClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val timeFormatter = remember(is24Hour) {
        if (is24Hour) DateTimeFormatter.ofPattern("HH:mm", Locale.US)
        else DateTimeFormatter.ofPattern("hh:mm", Locale.US)
    }
    val secondsFormatter = remember { DateTimeFormatter.ofPattern("ss", Locale.US) }
    val amPmFormatter = remember { DateTimeFormatter.ofPattern("a", Locale.US) }
    val zoneName = remember(now.toLocalDate()) {
        ZoneId.systemDefault().getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }

    val shape = RoundedCornerShape(24.dp)
    Surface(
        shape = shape,
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                brush = Brush.linearGradient(
                    colors = listOf(
                        PetColors.ObsidianInk,
                        Color(0xFF1D212B),
                        Color(0xFF231F19)
                    )
                )
            )
            .border(1.dp, PetColors.ChampagneGold.copy(alpha = 0.35f), shape)
            .testTag("real_time_clock_card")
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar: label + 12h/24h toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(PetColors.ChampagneGold)
                    )
                    Text(
                        text = stringResource(R.string.assistant_live_clock_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = PetColors.ChampagneGold,
                        letterSpacing = 1.1.sp
                    )
                    Text(
                        text = "· $zoneName",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }

                FilterChip(
                    selected = is24Hour,
                    onClick = onToggle24Hour,
                    label = {
                        Text(
                            text = if (is24Hour) {
                                stringResource(R.string.assistant_clock_format_24h)
                            } else {
                                stringResource(R.string.assistant_clock_format_12h)
                            },
                            fontFamily = CleanSansFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Color.White.copy(alpha = 0.08f),
                        labelColor = Color.White.copy(alpha = 0.9f),
                        selectedContainerColor = PetColors.GoldAction,
                        selectedLabelColor = PetColors.ObsidianInk
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = is24Hour,
                        borderColor = Color.White.copy(alpha = 0.2f),
                        selectedBorderColor = PetColors.ChampagneGold
                    ),
                    modifier = Modifier.testTag("toggle_24h_chip")
                )
            }

            // Analog dial + digital readout
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                AnalogClockDial(
                    time = now.toLocalTime(),
                    size = 92.dp
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = now.format(timeFormatter),
                            style = TabularNumberStyle.copy(
                                fontSize = 40.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                letterSpacing = (-1).sp
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        Column(
                            modifier = Modifier.padding(bottom = 5.dp),
                            verticalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            if (!is24Hour) {
                                Text(
                                    text = now.format(amPmFormatter),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PetColors.ChampagneGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = ":${now.format(secondsFormatter)}",
                                style = TabularNumberStyle.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            )
                        }
                    }

                    Text(
                        text = AlarmTimeHelper.formatFullDate(now.toLocalDate()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Action buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PetButton(
                    onClick = onSetAlarmClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PetColors.GoldAction,
                        contentColor = PetColors.ObsidianInk
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("clock_set_alarm_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AlarmAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.assistant_set_alarm_button),
                        fontFamily = CleanSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                if (onOpenCalendarClick != null) {
                    PetOutlinedButton(
                        onClick = onOpenCalendarClick,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            Color.White.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("clock_open_calendar_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.assistant_calendar_button),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AnalogClockDial(
    time: LocalTime,
    size: Dp = 92.dp,
    modifier: Modifier = Modifier
) {
    val dialDesc = stringResource(
        R.string.assistant_analog_clock_desc,
        time.hour,
        time.minute
    )
    val gold = PetColors.ChampagneGold
    val subtleTick = Color.White.copy(alpha = 0.32f)
    val faceFill = Color(0xFF161920)
    val handWhite = Color.White

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = dialDesc }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val radius = (minOf(this.size.width, this.size.height) / 2f) - 2.dp.toPx()

        // Dial surface
        drawCircle(color = faceFill, radius = radius, center = center)
        drawCircle(
            color = gold.copy(alpha = 0.55f),
            radius = radius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // 12 hour ticks
        for (i in 0 until 12) {
            val angleRad = ((i * 30) - 90) * (PI / 180.0)
            val isCardinal = i % 3 == 0
            val outer = radius - 5.dp.toPx()
            val inner = outer - if (isCardinal) 7.dp.toPx() else 4.dp.toPx()
            val start = Offset(
                x = center.x + (cos(angleRad) * inner).toFloat(),
                y = center.y + (sin(angleRad) * inner).toFloat()
            )
            val end = Offset(
                x = center.x + (cos(angleRad) * outer).toFloat(),
                y = center.y + (sin(angleRad) * outer).toFloat()
            )
            drawLine(
                color = if (isCardinal) gold else subtleTick,
                start = start,
                end = end,
                strokeWidth = if (isCardinal) 2.2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Hour hand
        val hourAngleDeg = ((time.hour % 12) + time.minute / 60f) * 30f - 90f
        val hourAngleRad = hourAngleDeg * (PI / 180.0)
        drawLine(
            color = handWhite,
            start = center,
            end = Offset(
                x = center.x + (cos(hourAngleRad) * radius * 0.48f).toFloat(),
                y = center.y + (sin(hourAngleRad) * radius * 0.48f).toFloat()
            ),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Minute hand
        val minAngleDeg = (time.minute + time.second / 60f) * 6f - 90f
        val minAngleRad = minAngleDeg * (PI / 180.0)
        drawLine(
            color = handWhite.copy(alpha = 0.92f),
            start = center,
            end = Offset(
                x = center.x + (cos(minAngleRad) * radius * 0.68f).toFloat(),
                y = center.y + (sin(minAngleRad) * radius * 0.68f).toFloat()
            ),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Second hand
        val secAngleDeg = time.second * 6f - 90f
        val secAngleRad = secAngleDeg * (PI / 180.0)
        drawLine(
            color = gold,
            start = Offset(
                x = center.x - (cos(secAngleRad) * radius * 0.14f).toFloat(),
                y = center.y - (sin(secAngleRad) * radius * 0.14f).toFloat()
            ),
            end = Offset(
                x = center.x + (cos(secAngleRad) * radius * 0.78f).toFloat(),
                y = center.y + (sin(secAngleRad) * radius * 0.78f).toFloat()
            ),
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round
        )

        // Center cap
        drawCircle(color = gold, radius = 3.5.dp.toPx(), center = center)
        drawCircle(color = faceFill, radius = 1.4.dp.toPx(), center = center)
    }
}

@Composable
fun CompactClockBanner(
    now: LocalDateTime,
    is24Hour: Boolean,
    onSetAlarmClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val timeFormatter = remember(is24Hour) {
        if (is24Hour) DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
        else DateTimeFormatter.ofPattern("hh:mm:ss a", Locale.US)
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = PetColors.ObsidianInk,
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_clock_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = PetColors.ChampagneGold,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = now.format(timeFormatter),
                        style = TabularNumberStyle.copy(
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    )
                    Text(
                        text = AlarmTimeHelper.formatDisplayDate(now.toLocalDate()),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
            PetTextButton(
                onClick = onSetAlarmClick,
                modifier = Modifier.testTag("banner_pick_time_button")
            ) {
                Text(
                    text = stringResource(R.string.assistant_pick_time_action),
                    color = PetColors.ChampagneGold,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun AssistantCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    today: LocalDate,
    alarms: List<AlarmReminderItem>,
    onChangeMonth: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSetAlarmForDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier
) {
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    val firstDayOfMonth = remember(displayedMonth) { displayedMonth.atDay(1) }
    val daysInMonth = remember(displayedMonth) { displayedMonth.lengthOfMonth() }
    // Sunday = 0 .. Saturday = 6
    val leadingBlanks = remember(firstDayOfMonth) { firstDayOfMonth.dayOfWeek.value % 7 }
    val totalCells = remember(leadingBlanks, daysInMonth) {
        val raw = leadingBlanks + daysInMonth
        if (raw % 7 == 0) raw else raw + (7 - (raw % 7))
    }
    val weekdayLabels = remember { listOf("S", "M", "T", "W", "T", "F", "S") }
    val selectedDateAlarms = remember(alarms, selectedDate) {
        alarms.filter { AlarmTimeHelper.alarmAppliesToDate(it, selectedDate) }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PetColors.CardSurface,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(22.dp))
            .testTag("assistant_calendar_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Month navigation header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = displayedMonth.format(monthFormatter),
                        style = MaterialTheme.typography.titleLarge,
                        color = PetColors.ObsidianInk
                    )
                    Text(
                        text = stringResource(R.string.assistant_calendar_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = PetColors.SecondaryMuted
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (displayedMonth != YearMonth.from(today) || selectedDate != today) {
                        PetTextButton(
                            onClick = {
                                onChangeMonth(YearMonth.from(today))
                                onSelectDate(today)
                            },
                            modifier = Modifier.testTag("calendar_today_button")
                        ) {
                            Text(
                                text = stringResource(R.string.assistant_calendar_today),
                                color = PetColors.GoldInk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    }
                    IconButton(
                        onClick = { onChangeMonth(displayedMonth.minusMonths(1)) },
                        modifier = Modifier.testTag("calendar_prev_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.assistant_calendar_prev_month),
                            tint = PetColors.ObsidianInk
                        )
                    }
                    IconButton(
                        onClick = { onChangeMonth(displayedMonth.plusMonths(1)) },
                        modifier = Modifier.testTag("calendar_next_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.assistant_calendar_next_month),
                            tint = PetColors.ObsidianInk
                        )
                    }
                }
            }

            // Weekday header row
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = PetColors.SecondaryMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar day grid
            val weeks = totalCells / 7
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (week in 0 until weeks) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        for (dow in 0 until 7) {
                            val cellIndex = week * 7 + dow
                            val dayNumber = cellIndex - leadingBlanks + 1
                            if (dayNumber in 1..daysInMonth) {
                                val cellDate = displayedMonth.atDay(dayNumber)
                                val isSelected = cellDate == selectedDate
                                val isToday = cellDate == today
                                val hasAlarm = alarms.any {
                                    it.enabled && AlarmTimeHelper.alarmAppliesToDate(it, cellDate)
                                }
                                val cellDesc = buildString {
                                    append(AlarmTimeHelper.formatFullDate(cellDate))
                                    if (isToday) append(", Today")
                                    if (hasAlarm) append(", has alarm")
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(CircleShape)
                                        .clickable { onSelectDate(cellDate) }
                                        .semantics { contentDescription = cellDesc }
                                        .testTag("calendar_day_${cellDate}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    isSelected -> PetColors.ObsidianInk
                                                    isToday -> PetColors.ChampagneTint
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .then(
                                                if (isToday && !isSelected) {
                                                    Modifier.border(
                                                        1.5.dp,
                                                        PetColors.ChampagneGold,
                                                        CircleShape
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = dayNumber.toString(),
                                                style = TabularNumberStyle.copy(
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected || isToday) {
                                                        FontWeight.Bold
                                                    } else {
                                                        FontWeight.Medium
                                                    },
                                                    color = when {
                                                        isSelected -> Color.White
                                                        isToday -> PetColors.ObsidianInk
                                                        else -> PetColors.ObsidianInk
                                                    }
                                                )
                                            )
                                            if (hasAlarm) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isSelected) PetColors.ChampagneGold
                                                            else PetColors.ChampagneGold
                                                        )
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = PetColors.HairlineBorder)

            // Selected date agenda footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = AlarmTimeHelper.formatDisplayDate(selectedDate),
                        style = MaterialTheme.typography.titleSmall,
                        color = PetColors.ObsidianInk
                    )
                    Text(
                        text = if (selectedDateAlarms.isEmpty()) {
                            stringResource(R.string.assistant_calendar_no_alarms)
                        } else {
                            stringResource(
                                R.string.assistant_calendar_alarm_count,
                                selectedDateAlarms.size
                            )
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = PetColors.SecondaryMuted
                    )
                }

                PetButton(
                    onClick = { onSetAlarmForDate(selectedDate) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PetColors.ObsidianInk,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("calendar_set_alarm_for_date_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AlarmAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.assistant_set_alarm_button),
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }

            if (selectedDateAlarms.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    selectedDateAlarms.forEach { alarm ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(PetColors.ChampagneTint)
                                .border(1.dp, PetColors.ChampagneBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alarm.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PetColors.ObsidianInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (alarm.recurring) {
                                        "${alarm.sound} · Daily"
                                    } else {
                                        alarm.sound
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PetColors.SecondaryMuted
                                )
                            }
                            Text(
                                text = alarm.time,
                                style = TabularNumberStyle.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (alarm.enabled) PetColors.ChampagneGold else PetColors.SubtleNumbers
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RealTimeAlarmPickerDialog(
    initialDate: LocalDate,
    is24Hour: Boolean,
    now: LocalDateTime,
    onDismiss: () -> Unit,
    onSave: (AlarmReminderItem) -> Unit
) {
    val defaultTime = remember {
        now.toLocalTime().plusMinutes(5)
    }
    var title by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var recurring by remember { mutableStateOf(false) }
    var selectedSound by remember { mutableStateOf("Chime") }
    var useClockDial by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }

    val timePickerState = rememberTimePickerState(
        initialHour = defaultTime.hour,
        initialMinute = defaultTime.minute,
        is24Hour = is24Hour
    )

    val formattedTime = AlarmTimeHelper.formatTime12h(timePickerState.hour, timePickerState.minute)
    val previewTrigger = AlarmTimeHelper.nextTriggerDateTime(
        timeString = formattedTime,
        isoDate = selectedDate.toString(),
        recurring = recurring,
        now = now
    )
    val countdownLabel = previewTrigger?.let { AlarmTimeHelper.formatCountdown(it, now) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = PetColors.CardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(24.dp))
                .testTag("real_time_alarm_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.assistant_alarm_dialog_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = PetColors.ObsidianInk
                        )
                        Text(
                            text = countdownLabel?.let {
                                stringResource(R.string.assistant_alarm_countdown_preview, it)
                            } ?: stringResource(R.string.assistant_alarm_past_time_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (countdownLabel != null) PetColors.ChampagneGold else PetColors.DestructiveRed,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    IconButton(
                        onClick = { useClockDial = !useClockDial },
                        modifier = Modifier.testTag("toggle_clock_input_mode")
                    ) {
                        Icon(
                            imageVector = if (useClockDial) Icons.Filled.Keyboard else Icons.Filled.AccessTime,
                            contentDescription = stringResource(R.string.assistant_toggle_clock_mode),
                            tint = PetColors.ObsidianInk
                        )
                    }
                }

                // Real-time M3 Clock Dial / Input
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PetColors.CanvasBackground)
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val pickerColors = TimePickerDefaults.colors(
                        clockDialColor = PetColors.StageBackground,
                        clockDialSelectedContentColor = Color.White,
                        clockDialUnselectedContentColor = PetColors.ObsidianInk,
                        selectorColor = PetColors.GoldInk,
                        containerColor = PetColors.CardSurface,
                        periodSelectorBorderColor = PetColors.HairlineBorder,
                        periodSelectorSelectedContainerColor = PetColors.ObsidianInk,
                        periodSelectorSelectedContentColor = Color.White,
                        periodSelectorUnselectedContainerColor = PetColors.CardSurface,
                        periodSelectorUnselectedContentColor = PetColors.SecondaryMuted,
                        timeSelectorSelectedContainerColor = PetColors.ChampagneTint,
                        timeSelectorSelectedContentColor = PetColors.ObsidianInk,
                        timeSelectorUnselectedContainerColor = PetColors.CardSurface,
                        timeSelectorUnselectedContentColor = PetColors.SecondaryMuted
                    )
                    if (useClockDial) {
                        TimePicker(
                            state = timePickerState,
                            colors = pickerColors
                        )
                    } else {
                        TimeInput(
                            state = timePickerState,
                            colors = pickerColors
                        )
                    }
                }

                // Date Picker Row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PetColors.CanvasBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .clickable { showDatePicker = true }
                        .testTag("alarm_date_picker_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditCalendar,
                                contentDescription = null,
                                tint = PetColors.ChampagneGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.assistant_alarm_date_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PetColors.SecondaryMuted
                                )
                                Text(
                                    text = AlarmTimeHelper.formatFullDate(selectedDate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PetColors.ObsidianInk
                                )
                            }
                        }
                        Text(
                            text = stringResource(R.string.assistant_change_action),
                            style = MaterialTheme.typography.labelMedium,
                            color = PetColors.ChampagneGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Alarm Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.assistant_alarm_title_label)) },
                    placeholder = { Text(stringResource(R.string.assistant_alarm_title_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_title_input")
                )

                // Repeat daily toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Repeat,
                            contentDescription = null,
                            tint = PetColors.ChampagneGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.assistant_alarm_repeat_daily),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PetColors.ObsidianInk,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = recurring,
                        onCheckedChange = { recurring = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PetColors.ChampagneGold
                        ),
                        modifier = Modifier.testTag("alarm_repeat_switch")
                    )
                }

                // Sound selection
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.assistant_alarm_sound_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = PetColors.SecondaryMuted
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Chime", "Bell", "Soft Tone", "Roar").forEach { sound ->
                            FilterChip(
                                selected = selectedSound == sound,
                                onClick = { selectedSound = sound },
                                label = { Text(sound, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PetColors.ChampagneTint,
                                    selectedLabelColor = PetColors.ObsidianInk
                                ),
                                modifier = Modifier.testTag("alarm_sound_$sound")
                            )
                        }
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PetTextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("alarm_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_cancel_action),
                            color = PetColors.SecondaryMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    PetButton(
                        onClick = {
                            val finalTitle = title.trim().ifBlank { "Pet Alarm" }
                            onSave(
                                AlarmReminderItem(
                                    title = finalTitle,
                                    time = formattedTime,
                                    date = selectedDate.toString(),
                                    recurring = recurring,
                                    sound = selectedSound,
                                    enabled = true
                                )
                            )
                        },
                        enabled = previewTrigger != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PetColors.ObsidianInk,
                            contentColor = Color.White,
                            disabledContainerColor = PetColors.DisabledSurface,
                            disabledContentColor = PetColors.SecondaryMuted
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("alarm_save_button")
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_save_alarm_action),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDate) {
            selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = DatePickerDefaults.colors(containerColor = PetColors.CardSurface),
            confirmButton = {
                PetTextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("date_picker_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.assistant_ok_action),
                        color = PetColors.ObsidianInk,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                PetTextButton(onClick = { showDatePicker = false }) {
                    Text(
                        text = stringResource(R.string.assistant_cancel_action),
                        color = PetColors.SecondaryMuted
                    )
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = PetColors.CardSurface,
                    selectedDayContainerColor = PetColors.ObsidianInk,
                    selectedDayContentColor = Color.White,
                    todayDateBorderColor = PetColors.ChampagneGold,
                    todayContentColor = PetColors.ObsidianInk
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleClockTimePickerDialog(
    initialTime: String,
    is24Hour: Boolean,
    onDismiss: () -> Unit,
    onTimeSelected: (String) -> Unit
) {
    val parsed = remember(initialTime) {
        AlarmTimeHelper.parseLocalTime(initialTime) ?: LocalTime.of(9, 0)
    }
    val state = rememberTimePickerState(
        initialHour = parsed.hour,
        initialMinute = parsed.minute,
        is24Hour = is24Hour
    )
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = PetColors.CardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.assistant_select_time_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = PetColors.ObsidianInk
                )
                TimePicker(
                    state = state,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = PetColors.StageBackground,
                        clockDialSelectedContentColor = Color.White,
                        selectorColor = PetColors.GoldInk,
                        timeSelectorSelectedContainerColor = PetColors.ChampagneTint,
                        periodSelectorSelectedContainerColor = PetColors.ObsidianInk,
                        periodSelectorSelectedContentColor = Color.White
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    PetTextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.assistant_cancel_action), color = PetColors.SecondaryMuted)
                    }
                    PetButton(
                        onClick = {
                            onTimeSelected(AlarmTimeHelper.formatTime12h(state.hour, state.minute))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PetColors.ObsidianInk)
                    ) {
                        Text(stringResource(R.string.assistant_ok_action))
                    }
                }
            }
        }
    }
}
