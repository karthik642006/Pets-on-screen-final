package com.petsonscreen.app.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.petsonscreen.app.MainActivity
import com.petsonscreen.app.data.LifeAssistantRepository

class AssistantAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val alarmId = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_ID) ?: return
        val title = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_TITLE)
            ?: context.getString(R.string.assistant_alarm_default_title)
        val time = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_TIME) ?: ""
        val recurring = intent.getBooleanExtra(AssistantAlarmScheduler.EXTRA_ALARM_RECURRING, false)

        postNotification(context, alarmId, title, time)

        val repo = LifeAssistantRepository.getInstance(context)
        val storedAlarm = repo.alarms.value.find { it.id == alarmId }
        if (storedAlarm != null && storedAlarm.enabled) {
            if (recurring || storedAlarm.recurring) {
                AssistantAlarmScheduler.scheduleAlarm(context, storedAlarm)
            } else {
                repo.setAlarmEnabled(alarmId, false)
            }
        }
    }

    private fun postNotification(context: Context, alarmId: String, title: String, time: String) {
        ensureChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            alarmId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (time.isNotBlank()) {
            context.getString(R.string.assistant_alarm_notification_body, time)
        } else {
            context.getString(R.string.assistant_alarm_notification_body_now)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(contentText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(alarmId.hashCode(), notification)
        }
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.assistant_alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.assistant_alarm_channel_description)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "assistant_alarms"
    }
}
