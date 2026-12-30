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

    @Test
    fun displaySoundLabel_supportsPresetAudioAndTts() {
        val preset = AlarmReminderItem(
            title = "Morning Walk",
            time = "07:00 AM",
            sound = "Bell",
            soundType = AlarmReminderItem.SOUND_TYPE_PRESET
        )
        assertEquals("Bell", preset.displaySoundLabel())

        val audioNamed = AlarmReminderItem(
            title = "Workout",
            time = "06:30 AM",
            soundType = AlarmReminderItem.SOUND_TYPE_AUDIO,
            customSoundName = "sunrise.mp3",
            customSoundPath = "/data/user/0/app/files/alarm_sounds/sunrise.mp3"
        )
        assertEquals("sunrise.mp3", audioNamed.displaySoundLabel())

        val audioUnnamed = AlarmReminderItem(
            title = "Workout",
            time = "06:30 AM",
            soundType = AlarmReminderItem.SOUND_TYPE_AUDIO,
            customSoundName = "   "
        )
        assertEquals("Custom Audio", audioUnnamed.displaySoundLabel())

        val ttsWord = AlarmReminderItem(
            title = "Medicine",
            time = "09:00 AM",
            soundType = AlarmReminderItem.SOUND_TYPE_TTS,
            customSoundText = "Wake up buddy"
        )
        assertEquals("Word: Wake up buddy", ttsWord.displaySoundLabel())

        val ttsFallback = AlarmReminderItem(
            title = "Drink Water",
            time = "11:00 AM",
            soundType = AlarmReminderItem.SOUND_TYPE_TTS,
            customSoundText = ""
        )
        assertEquals("Word: Drink Water", ttsFallback.displaySoundLabel())
    }

    @Test
    fun formatTime_omitsZeroSecondsAndIncludesNonZeroSeconds() {
        assertEquals("09:15 AM", AlarmTimeHelper.formatTime12h(9, 15, 0))
        assertEquals("09:15:30 AM", AlarmTimeHelper.formatTime12h(9, 15, 30))
        assertEquals("21:05", AlarmTimeHelper.formatTime24h(21, 5, 0))
        assertEquals("21:05:45", AlarmTimeHelper.formatTime24h(21, 5, 45))
    }

    @Test
    fun parseLocalTime_supportsSecondsPrecision() {
        assertEquals(LocalTime.of(9, 15, 30), AlarmTimeHelper.parseLocalTime("09:15:30 AM"))
        assertEquals(LocalTime.of(21, 5, 45), AlarmTimeHelper.parseLocalTime("21:05:45"))
        assertEquals(LocalTime.of(7, 30, 5), AlarmTimeHelper.parseLocalTime("7:30:05am"))
    }

    @Test
    fun nextTriggerDateTime_respectsSecondsPrecision() {
        val now = LocalDateTime.of(2026, 12, 20, 10, 0, 20)
        val sameMinuteFuture = AlarmTimeHelper.nextTriggerDateTime("10:00:45 AM", "2026-12-20", recurring = false, now = now)
        assertEquals(LocalDateTime.of(2026, 12, 20, 10, 0, 45), sameMinuteFuture)

        val sameMinutePast = AlarmTimeHelper.nextTriggerDateTime("10:00:10 AM", "2026-12-20", recurring = false, now = now)
        assertNull(sameMinutePast)
    }

    @Test
    fun formatExactCountdown_showsSecondsWhenNeeded() {
        val now = LocalDateTime.of(2026, 12, 20, 10, 0, 0)
        assertEquals("In 30s", AlarmTimeHelper.formatExactCountdown(now.plusSeconds(30), now))
        assertEquals("In 4m 30s", AlarmTimeHelper.formatExactCountdown(now.plusMinutes(4).plusSeconds(30), now))
        assertEquals("In 5m", AlarmTimeHelper.formatExactCountdown(now.plusMinutes(5), now))
        assertEquals("In 1h 2m 10s", AlarmTimeHelper.formatExactCountdown(now.plusHours(1).plusMinutes(2).plusSeconds(10), now))
        assertEquals("Now", AlarmTimeHelper.formatExactCountdown(now, now))
    }

    @Test
    fun formatDuration_formatsStopwatchAndCountdownValues() {
        assertEquals("05:00", AlarmTimeHelper.formatDuration(300_000L))
        assertEquals("01:02:03", AlarmTimeHelper.formatDuration(3_723_000L))
        assertEquals("01:23.45", AlarmTimeHelper.formatDuration(83_450L, showCentiseconds = true))
        assertEquals("01:00:05.09", AlarmTimeHelper.formatDuration(3_605_090L, showCentiseconds = true))
        assertEquals("00:00.00", AlarmTimeHelper.formatDuration(-500L, showCentiseconds = true))
    }

    @Test
    fun formatActivityDateHeader_labelsTodayYesterdayAndOlderDates() {
        val today = LocalDate.of(2026, 12, 21)
        assertTrue(AlarmTimeHelper.formatActivityDateHeader(today, today).startsWith("Today · "))
        assertTrue(AlarmTimeHelper.formatActivityDateHeader(today.minusDays(1), today).startsWith("Yesterday · "))
        val older = AlarmTimeHelper.formatActivityDateHeader(LocalDate.of(2026, 12, 18), today)
        assertFalse(older.startsWith("Today"))
        assertFalse(older.startsWith("Yesterday"))
        assertTrue(older.contains("2026"))
    }

    @Test
    fun formatExactTimestamp_includesFullYearAndSeconds() {
        val zone = java.time.ZoneId.of("UTC")
        val millis = LocalDateTime.of(2026, 12, 21, 14, 5, 9).atZone(zone).toInstant().toEpochMilli()
        val formatted24 = AlarmTimeHelper.formatExactTimestamp(millis, is24Hour = true, zoneId = zone)
        assertTrue(formatted24.contains("2026"))
        assertTrue(formatted24.contains("14:05:09"))

        val formatted12 = AlarmTimeHelper.formatExactTimestamp(millis, is24Hour = false, zoneId = zone)
        assertTrue(formatted12.contains("2026"))
        assertTrue(formatted12.contains("02:05:09 PM"))
    }

    @Test
    fun groupItemsByDateDescending_groupsNewestDateAndItemFirst() {
        val zone = java.time.ZoneId.of("UTC")
        val dec20Morning = LocalDateTime.of(2026, 12, 20, 8, 0).atZone(zone).toInstant().toEpochMilli()
        val dec21Morning = LocalDateTime.of(2026, 12, 21, 9, 0).atZone(zone).toInstant().toEpochMilli()
        val dec21Evening = LocalDateTime.of(2026, 12, 21, 18, 30).atZone(zone).toInstant().toEpochMilli()
        val grouped = AlarmTimeHelper.groupItemsByDateDescending(
            items = listOf("a" to dec20Morning, "b" to dec21Morning, "c" to dec21Evening),
            timestampOf = { it.second },
            zoneId = zone
        )
        assertEquals(2, grouped.size)
        assertEquals(LocalDate.of(2026, 12, 21), grouped[0].first)
        assertEquals(listOf("c", "b"), grouped[0].second.map { it.first })
        assertEquals(LocalDate.of(2026, 12, 20), grouped[1].first)
        assertEquals(listOf("a"), grouped[1].second.map { it.first })
    }
}
