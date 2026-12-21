package com.petsonscreen.app

import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmTimeHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class AlarmTimeHelperTest {

    @Test
    fun parseLocalTime_supports12And24HourFormats() {
        assertEquals(LocalTime.of(9, 0), AlarmTimeHelper.parseLocalTime("09:00 AM"))
        assertEquals(LocalTime.of(21, 5), AlarmTimeHelper.parseLocalTime("9:05 pm"))
        assertEquals(LocalTime.of(14, 30), AlarmTimeHelper.parseLocalTime("14:30"))
        assertEquals(LocalTime.of(0, 15), AlarmTimeHelper.parseLocalTime("12:15 AM"))
        assertNull(AlarmTimeHelper.parseLocalTime("not-a-time"))
    }

    @Test
    fun nextTriggerDateTime_oneTimeFutureAndPast() {
        val now = LocalDateTime.of(2026, 12, 20, 10, 0)
        val future = AlarmTimeHelper.nextTriggerDateTime("11:30 AM", "2026-12-20", recurring = false, now = now)
        assertEquals(LocalDateTime.of(2026, 12, 20, 11, 30), future)

        val past = AlarmTimeHelper.nextTriggerDateTime("09:00 AM", "2026-12-20", recurring = false, now = now)
        assertNull(past)
    }

    @Test
    fun nextTriggerDateTime_recurringRollsToNextDay() {
        val now = LocalDateTime.of(2026, 12, 20, 10, 0)
        val next = AlarmTimeHelper.nextTriggerDateTime("08:15 AM", "", recurring = true, now = now)
        assertEquals(LocalDateTime.of(2026, 12, 21, 8, 15), next)

        val startFuture = AlarmTimeHelper.nextTriggerDateTime("08:15 AM", "2026-12-25", recurring = true, now = now)
        assertEquals(LocalDateTime.of(2026, 12, 25, 8, 15), startFuture)
    }

    @Test
    fun formatCountdown_humanReadableOutputs() {
        val now = LocalDateTime.of(2026, 12, 20, 10, 0)
        assertEquals("In 30m", AlarmTimeHelper.formatCountdown(now.plusMinutes(30), now))
        assertEquals("In 2h", AlarmTimeHelper.formatCountdown(now.plusHours(2), now))
        assertEquals("In 2h 15m", AlarmTimeHelper.formatCountdown(now.plusHours(2).plusMinutes(15), now))
        assertEquals("In 1d 3h", AlarmTimeHelper.formatCountdown(now.plusDays(1).plusHours(3), now))
        assertEquals("In <1m", AlarmTimeHelper.formatCountdown(now.plusSeconds(30), now))
    }

    @Test
    fun alarmAppliesToDate_matchesCalendarRules() {
        val dec20 = LocalDate.of(2026, 12, 20)
        val dec21 = LocalDate.of(2026, 12, 21)
        val dec19 = LocalDate.of(2026, 12, 19)

        val oneTime = AlarmReminderItem(title = "Vet visit", time = "04:00 PM", date = "2026-12-20", recurring = false)
        assertTrue(AlarmTimeHelper.alarmAppliesToDate(oneTime, dec20))
        assertFalse(AlarmTimeHelper.alarmAppliesToDate(oneTime, dec21))

        val recurringFromDec20 = AlarmReminderItem(title = "Walk", time = "07:00 AM", date = "2026-12-20", recurring = true)
        assertFalse(AlarmTimeHelper.alarmAppliesToDate(recurringFromDec20, dec19))
        assertTrue(AlarmTimeHelper.alarmAppliesToDate(recurringFromDec20, dec20))
        assertTrue(AlarmTimeHelper.alarmAppliesToDate(recurringFromDec20, dec21))

        val recurringAlways = AlarmReminderItem(title = "Stretch", time = "08:15 AM", date = "", recurring = true)
        assertTrue(AlarmTimeHelper.alarmAppliesToDate(recurringAlways, dec19))
        assertNotNull(AlarmTimeHelper.nextTriggerMillis(recurringAlways))
    }
}
