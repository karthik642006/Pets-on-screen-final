package com.petsonscreen.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.petsonscreen.app.data.LifeAssistantRepository
import com.petsonscreen.app.model.AlarmReminderItem

class AssistantAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_ID) ?: return
        val repo = LifeAssistantRepository.getInstance(context)
        val storedAlarm = repo.alarms.value.find { it.id == alarmId }

        val alarm = storedAlarm ?: AlarmReminderItem(
            id = alarmId,
            title = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_TITLE) ?: "Pet Alarm",
            time = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_TIME) ?: "",
            recurring = intent.getBooleanExtra(AssistantAlarmScheduler.EXTRA_ALARM_RECURRING, false),
            sound = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_SOUND) ?: "Chime",
            soundType = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_SOUND_TYPE)
                ?: AlarmReminderItem.SOUND_TYPE_PRESET,
            customSoundPath = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_PATH) ?: "",
            customSoundName = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_NAME) ?: "",
            customSoundText = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_TEXT) ?: "",
            customSoundStartMs = intent.getLongExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_START_MS, 0L),
            customSoundEndMs = intent.getLongExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_END_MS, 0L),
            customSoundDurationMs = intent.getLongExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_DURATION_MS, 0L),
            vibration = intent.getBooleanExtra(AssistantAlarmScheduler.EXTRA_VIBRATION, true),
            enabled = true
        )

        // Start foreground ringing service that plays continuously until turned off
        AssistantAlarmService.startAlarm(context, alarm)

        val recurring = intent.getBooleanExtra(AssistantAlarmScheduler.EXTRA_ALARM_RECURRING, alarm.recurring)
        if (storedAlarm != null && storedAlarm.enabled) {
            if (recurring || storedAlarm.recurring) {
                AssistantAlarmScheduler.scheduleAlarm(context, storedAlarm)
            } else {
                repo.setAlarmEnabled(alarmId, false)
            }
        }
    }
}
