package com.petsonscreen.app.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

object AlarmTimeHelper {
    private val TIME_12H_FORMATTER = DateTimeFormatter.ofPattern("hh:mm a", Locale.US)
    private val TIME_24H_FORMATTER = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val DISPLAY_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())
    private val SHORT_DATE_FORMATTER = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    private val FULL_DATE_FORMATTER = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault())

    fun formatTime12h(hour: Int, minute: Int): String =
        LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).format(TIME_12H_FORMATTER)

    fun formatTime24h(hour: Int, minute: Int): String =
        LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).format(TIME_24H_FORMATTER)

    fun formatDisplayDate(date: LocalDate): String = date.format(DISPLAY_DATE_FORMATTER)

    fun formatShortDate(date: LocalDate): String = date.format(SHORT_DATE_FORMATTER)

    fun formatFullDate(date: LocalDate): String = date.format(FULL_DATE_FORMATTER)

    fun parseLocalTime(raw: String): LocalTime? {
        val cleaned = raw.trim().uppercase(Locale.US)
        if (cleaned.isEmpty()) return null
        val candidates = listOf(
            DateTimeFormatter.ofPattern("h:mm a", Locale.US),
            DateTimeFormatter.ofPattern("hh:mm a", Locale.US),
            DateTimeFormatter.ofPattern("H:mm", Locale.US),
            DateTimeFormatter.ofPattern("HH:mm", Locale.US),
            DateTimeFormatter.ofPattern("h:mma", Locale.US)
        )
        for (formatter in candidates) {
            try {
                return LocalTime.parse(cleaned, formatter)
            } catch (_: DateTimeParseException) {
                // Try next format
            }
        }
        return null
    }

    fun parseIsoDate(raw: String): LocalDate? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        return runCatching { LocalDate.parse(cleaned, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
    }

    fun nextTriggerDateTime(
        timeString: String,
        isoDate: String,
        recurring: Boolean,
        now: LocalDateTime = LocalDateTime.now()
    ): LocalDateTime? {
        val time = parseLocalTime(timeString) ?: return null
        val selectedDate = parseIsoDate(isoDate)
        return when {
            selectedDate != null && !recurring -> {
                val candidate = LocalDateTime.of(selectedDate, time)
                if (candidate.isAfter(now)) candidate else null
            }
            selectedDate != null && recurring -> {
                var candidate = LocalDateTime.of(selectedDate, time)
                if (!candidate.isAfter(now)) {
                    candidate = LocalDateTime.of(now.toLocalDate(), time)
                    if (!candidate.isAfter(now)) {
                        candidate = candidate.plusDays(1)
                    }
                }
                candidate
            }
            else -> {
                var candidate = LocalDateTime.of(now.toLocalDate(), time)
                if (!candidate.isAfter(now)) {
                    candidate = candidate.plusDays(1)
                }
                candidate
            }
        }
    }

    fun nextTriggerMillis(
        alarm: AlarmReminderItem,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val next = nextTriggerDateTime(
            timeString = alarm.time,
            isoDate = alarm.date,
            recurring = alarm.recurring,
            now = now
        ) ?: return null
        return next.atZone(zoneId).toInstant().toEpochMilli()
    }

    fun formatCountdown(target: LocalDateTime, now: LocalDateTime = LocalDateTime.now()): String {
        val duration = Duration.between(now, target)
        if (duration.isNegative || duration.isZero) return "Now"
        val totalMinutes = duration.toMinutes()
        val days = totalMinutes / (24 * 60)
        val hours = (totalMinutes % (24 * 60)) / 60
        val minutes = totalMinutes % 60
        return when {
            days > 0 -> "In ${days}d ${hours}h"
            hours > 0 && minutes > 0 -> "In ${hours}h ${minutes}m"
            hours > 0 -> "In ${hours}h"
            minutes > 0 -> "In ${minutes}m"
            else -> "In <1m"
        }
    }

    fun formatAlarmSubtitle(alarm: AlarmReminderItem): String {
        val date = parseIsoDate(alarm.date)
        return when {
            alarm.recurring && date != null -> "Daily · from ${formatShortDate(date)}"
            alarm.recurring -> "Daily"
            date != null -> formatDisplayDate(date)
            else -> "One-time"
        }
    }

    fun alarmAppliesToDate(alarm: AlarmReminderItem, date: LocalDate): Boolean {
        val alarmDate = parseIsoDate(alarm.date)
        return when {
            alarm.recurring && alarmDate == null -> true
            alarm.recurring && alarmDate != null -> !date.isBefore(alarmDate)
            alarmDate != null -> alarmDate == date
            else -> date == LocalDate.now()
        }
    }
}
