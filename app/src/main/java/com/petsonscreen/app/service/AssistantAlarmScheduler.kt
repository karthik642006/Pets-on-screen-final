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

    fun scheduleAlarm(context: Context, alarm: AlarmReminderItem) {
        if (!alarm.enabled) {
            cancelAlarm(context, alarm.id)
            return
        }
        val triggerAtMillis = AlarmTimeHelper.nextTriggerMillis(alarm) ?: return
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context, alarm)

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
        runCatching {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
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

    private fun buildPendingIntent(context: Context, alarm: AlarmReminderItem): PendingIntent {
        val intent = Intent(context, AssistantAlarmReceiver::class.java).apply {
            putExtra(EXTRA_ALARM_ID, alarm.id)
            putExtra(EXTRA_ALARM_TITLE, alarm.title)
            putExtra(EXTRA_ALARM_TIME, alarm.time)
            putExtra(EXTRA_ALARM_RECURRING, alarm.recurring)
            putExtra(EXTRA_ALARM_SOUND, alarm.sound)
        }
        return PendingIntent.getBroadcast(
            context,
            alarm.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
