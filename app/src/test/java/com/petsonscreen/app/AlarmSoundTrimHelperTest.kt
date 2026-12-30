package com.petsonscreen.app

import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmSoundTrimHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSoundTrimHelperTest {

    @Test
    fun normalizeRange_fullTrackWhenZeroEnd() {
        val range = AlarmSoundTrimHelper.normalizeRange(durationMs = 120_000L, startMs = 0L, endMs = 0L)
        assertEquals(0L, range.startMs)
        assertEquals(120_000L, range.endMs)
        assertFalse(range.isTrimmed)
    }

    @Test
    fun normalizeRange_clampsStartEndAndMinimumClip() {
        val range = AlarmSoundTrimHelper.normalizeRange(durationMs = 60_000L, startMs = 59_800L, endMs = 59_900L)
        assertEquals(59_000L, range.startMs)
        assertEquals(60_000L, range.endMs)
        assertTrue(range.isTrimmed)
    }

    @Test
    fun normalizeRange_handlesValidMiddleClip() {
        val range = AlarmSoundTrimHelper.normalizeRange(durationMs = 180_000L, startMs = 15_000L, endMs = 45_000L)
        assertEquals(15_000L, range.startMs)
        assertEquals(45_000L, range.endMs)
        assertEquals(30_000L, range.clipDurationMs)
        assertTrue(range.isTrimmed)
    }

    @Test
    fun formatClipTime_formatsMinutesAndHours() {
        assertEquals("0:00", AlarmSoundTrimHelper.formatClipTime(0L))
        assertEquals("0:15", AlarmSoundTrimHelper.formatClipTime(15_000L))
        assertEquals("3:42", AlarmSoundTrimHelper.formatClipTime(222_000L))
        assertEquals("1:02:05", AlarmSoundTrimHelper.formatClipTime(3_725_000L))
    }

    @Test
    fun alarmReminderItem_displaySoundLabelIncludesTrimRange() {
        val trimmed = AlarmReminderItem(
            title = "Wake Up",
            time = "07:00 AM",
            soundType = AlarmReminderItem.SOUND_TYPE_AUDIO,
            customSoundName = "My Clip (Video Audio)",
            customSoundStartMs = 15_000L,
            customSoundEndMs = 45_000L,
            customSoundDurationMs = 90_000L
        )
        assertEquals("My Clip (Video Audio) (0:15 – 0:45)", trimmed.displaySoundLabel())

        val full = trimmed.copy(customSoundStartMs = 0L, customSoundEndMs = 0L)
        assertEquals("My Clip (Video Audio)", full.displaySoundLabel())
    }
}
