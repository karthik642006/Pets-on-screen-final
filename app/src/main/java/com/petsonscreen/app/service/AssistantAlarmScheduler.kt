package com.petsonscreen.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmTimeHelper

object AssistantAlarmScheduler {
    const val EXTRA_ALARM_ID = "extra_alarm_id"
    const val EXTRA_ALARM_TITLE = "extra_alarm_title"
    const val EXTRA_ALARM_TIME = "extra_alarm_time"
    const val EXTRA_ALARM_RECURRING = "extra_alarm_recurring"
    const val EXTRA_ALARM_SOUND = "extra_alarm_sound"
    const val EXTRA_SOUND_TYPE = "extra_sound_type"
    const val EXTRA_CUSTOM_SOUND_PATH = "extra_custom_sound_path"
    const val EXTRA_CUSTOM_SOUND_NAME = "extra_custom_sound_name"
    const val EXTRA_CUSTOM_SOUND_TEXT = "extra_custom_sound_text"
    const val EXTRA_CUSTOM_SOUND_START_MS = "extra_custom_sound_start_ms"
    const val EXTRA_CUSTOM_SOUND_END_MS = "extra_custom_sound_end_ms"
    const val EXTRA_CUSTOM_SOUND_DURATION_MS = "extra_custom_sound_duration_ms"
    const val EXTRA_VIBRATION = "extra_vibration"

    fun scheduleAlarm(context: Context, alarm: AlarmReminderItem) {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm.id)
            return
        }
        val triggerAtMillis = AlarmTimeHelper.nextTriggerMillis(alarm) ?: return
        scheduleAtMillis(context, triggerAtMillis, buildPendingIntent(context, alarm, alarm.id.hashCode()))
    }

    fun scheduleSnoozeAlarm(context: Context, alarm: ActiveRingingAlarm, minutes: Int) {
        val triggerAtMillis = System.currentTimeMillis() + (minutes.coerceAtLeast(1) * 60_000L)
        val intent = Intent(context, AssistantAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_TITLE, alarm.title)
            putExtra(EXTRA_ALARM_TIME, alarm.time)
            putExtra(EXTRA_ALARM_RECURRING, false)
            putExtra(EXTRA_ALARM_SOUND, alarm.soundPreset)
            putExtra(EXTRA_SOUND_TYPE, alarm.soundType)
            putExtra(EXTRA_CUSTOM_SOUND_PATH, alarm.customSoundPath)
            putExtra(EXTRA_CUSTOM_SOUND_NAME, alarm.customSoundName)
            putExtra(EXTRA_CUSTOM_SOUND_TEXT, alarm.customSoundText)
            putExtra(EXTRA_CUSTOM_SOUND_START_MS, alarm.customSoundStartMs)
            putExtra(EXTRA_CUSTOM_SOUND_END_MS, alarm.customSoundEndMs)
            putExtra(EXTRA_CUSTOM_SOUND_DURATION_MS, alarm.customSoundDurationMs)
            putExtra(EXTRA_VIBRATION, alarm.vibration)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            "${alarm.id}_snooze".hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAtMillis(context, triggerAtMillis, pendingIntent)
    }

    private fun scheduleAtMillis(context: Context, triggerAtMillis: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
    }

    fun cancelAlarm(context: Context, alarmId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, AssistantAlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            alarmId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val snoozeIntent = PendingIntent.getBroadcast(
            context,
            "${alarmId}_snooze".hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
            alarmManager.cancel(snoozeIntent)
            snoozeIntent.cancel()
        }
    }

    fun rescheduleAll(context: Context, alarms: List<AlarmReminderItem>) {
        alarms.forEach { alarm ->
            if (alarm.enabled) {
                scheduleAlarm(context, alarm)
            } else {
                cancelAlarm(context, alarm.id)
            }
        }
    }

    private fun buildPendingIntent(
        context: Context,
        alarm: AlarmReminderItem,
        requestCode: Int
    ): PendingIntent {
        val intent = Intent(context, AssistantAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_TITLE, alarm.title)
            putExtra(EXTRA_ALARM_TIME, alarm.time)
            putExtra(EXTRA_ALARM_RECURRING, alarm.recurring)
            putExtra(EXTRA_ALARM_SOUND, alarm.sound)
            putExtra(EXTRA_SOUND_TYPE, alarm.soundType)
            putExtra(EXTRA_CUSTOM_SOUND_PATH, alarm.customSoundPath)
            putExtra(EXTRA_CUSTOM_SOUND_NAME, alarm.customSoundName)
            putExtra(EXTRA_CUSTOM_SOUND_TEXT, alarm.customSoundText)
            putExtra(EXTRA_CUSTOM_SOUND_START_MS, alarm.customSoundStartMs)
            putExtra(EXTRA_CUSTOM_SOUND_END_MS, alarm.customSoundEndMs)
            putExtra(EXTRA_CUSTOM_SOUND_DURATION_MS, alarm.customSoundDurationMs)
            putExtra(EXTRA_VIBRATION, alarm.vibration)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
