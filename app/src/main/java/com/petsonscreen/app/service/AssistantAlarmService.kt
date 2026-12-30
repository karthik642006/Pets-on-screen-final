package com.petsonscreen.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.petsonscreen.app.MainActivity
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmSoundTrimHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

data class ActiveRingingAlarm(
    val id: String,
    val title: String,
    val time: String,
    val soundLabel: String,
    val soundType: String,
    val customSoundPath: String,
    val customSoundName: String,
    val customSoundText: String,
    val customSoundStartMs: Long = 0L,
    val customSoundEndMs: Long = 0L,
    val customSoundDurationMs: Long = 0L,
    val soundPreset: String,
    val vibration: Boolean
)

class AssistantAlarmService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrimLoopJob: Job? = null
    private var ttsEngine: TextToSpeech? = null
    private var ttsLoopJob: Job? = null
    private var toneLoopJob: Job? = null
    private var toneGenerator: ToneGenerator? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentAlarm: ActiveRingingAlarm? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_ALARM -> {
                stopRingingAndShutdown()
                return START_NOT_STICKY
            }
            ACTION_SNOOZE_ALARM -> {
                val alarm = currentAlarm
                if (alarm != null) {
                    AssistantAlarmScheduler.scheduleSnoozeAlarm(this, alarm, SNOOZE_MINUTES)
                }
                stopRingingAndShutdown()
                return START_NOT_STICKY
            }
            ACTION_START_ALARM, null -> {
                val alarm = extractAlarm(intent)
                if (alarm == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startRinging(alarm)
                return START_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun extractAlarm(intent: Intent?): ActiveRingingAlarm? {
        if (intent == null) return null
        val id = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_ID) ?: return null
        val title = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_TITLE)
            ?: getString(R.string.assistant_alarm_default_title)
        val time = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_TIME) ?: ""
        val soundPreset = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_ALARM_SOUND) ?: "Chime"
        val soundType = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_SOUND_TYPE)
            ?: AlarmReminderItem.SOUND_TYPE_PRESET
        val customSoundPath = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_PATH) ?: ""
        val customSoundName = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_NAME) ?: ""
        val customSoundText = intent.getStringExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_TEXT) ?: ""
        val customSoundStartMs = intent.getLongExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_START_MS, 0L)
            .coerceAtLeast(0L)
        val customSoundEndMs = intent.getLongExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_END_MS, 0L)
            .coerceAtLeast(0L)
        val customSoundDurationMs = intent.getLongExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_DURATION_MS, 0L)
            .coerceAtLeast(0L)
        val vibration = intent.getBooleanExtra(AssistantAlarmScheduler.EXTRA_VIBRATION, true)

        val soundLabel = when (soundType) {
            AlarmReminderItem.SOUND_TYPE_AUDIO -> {
                val base = customSoundName.ifBlank { "Custom Audio" }
                if (AlarmSoundTrimHelper.isTrimmed(customSoundDurationMs, customSoundStartMs, customSoundEndMs)) {
                    val range = AlarmSoundTrimHelper.formatRangeLabel(
                        durationMs = if (customSoundDurationMs > 0L) customSoundDurationMs else customSoundEndMs,
                        startMs = customSoundStartMs,
                        endMs = customSoundEndMs
                    )
                    "$base ($range)"
                } else {
                    base
                }
            }
            AlarmReminderItem.SOUND_TYPE_TTS -> "Speaking: ${customSoundText.ifBlank { title }}"
            else -> soundPreset
        }

        return ActiveRingingAlarm(
            id = id,
            title = title,
            time = time,
            soundLabel = soundLabel,
            soundType = soundType,
            customSoundPath = customSoundPath,
            customSoundName = customSoundName,
            customSoundText = customSoundText,
            customSoundStartMs = customSoundStartMs,
            customSoundEndMs = customSoundEndMs,
            customSoundDurationMs = customSoundDurationMs,
            soundPreset = soundPreset,
            vibration = vibration
        )
    }

    private fun startRinging(alarm: ActiveRingingAlarm) {
        stopPlaybackOnly()
        currentAlarm = alarm
        _activeAlarm.value = alarm

        acquireWakeLock()
        ensureChannel()
        startForeground(NOTIFICATION_ID, buildOngoingNotification(alarm))

        when (alarm.soundType) {
            AlarmReminderItem.SOUND_TYPE_AUDIO -> startCustomAudioLoop(
                filePath = alarm.customSoundPath,
                startMs = alarm.customSoundStartMs,
                endMs = alarm.customSoundEndMs,
                durationMs = alarm.customSoundDurationMs
            )
            AlarmReminderItem.SOUND_TYPE_TTS -> {
                val phrase = alarm.customSoundText.trim().ifBlank { alarm.title }
                startTtsWordLoop(phrase)
            }
            else -> startDefaultRingtoneLoop()
        }

        if (alarm.vibration) {
            startVibrationLoop()
        }
    }

    private fun startCustomAudioLoop(
        filePath: String,
        startMs: Long,
        endMs: Long,
        durationMs: Long
    ) {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) {
            startDefaultRingtoneLoop()
            return
        }
        val started = runCatching {
            var isSeekingBack = false
            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAudioAttributes())
                setDataSource(file.absolutePath)
                setOnErrorListener { _, _, _ ->
                    startDefaultRingtoneLoop()
                    true
                }
                prepare()
            }
            val measuredDuration = player.duration.toLong().coerceAtLeast(0L)
            val totalDuration = if (measuredDuration > 0L) measuredDuration else durationMs
            val range = AlarmSoundTrimHelper.normalizeRange(
                durationMs = totalDuration,
                startMs = startMs,
                endMs = endMs
            )

            if (!range.isTrimmed) {
                player.isLooping = true
                player.start()
            } else {
                player.isLooping = false
                player.setOnSeekCompleteListener {
                    isSeekingBack = false
                    runCatching {
                        if (mediaPlayer === player && !player.isPlaying) {
                            player.start()
                        }
                    }
                }
                player.setOnCompletionListener {
                    if (mediaPlayer === player && currentAlarm != null) {
                        isSeekingBack = true
                        seekPlayerCompat(player, range.startMs)
                    }
                }
                if (range.startMs > 0L) {
                    isSeekingBack = true
                    seekPlayerCompat(player, range.startMs)
                }
                player.start()

                audioTrimLoopJob?.cancel()
                audioTrimLoopJob = serviceScope.launch {
                    while (isActive && mediaPlayer === player && currentAlarm != null) {
                        if (!isSeekingBack) {
                            val pos = runCatching { player.currentPosition.toLong() }.getOrDefault(0L)
                            if (pos >= range.endMs) {
                                isSeekingBack = true
                                seekPlayerCompat(player, range.startMs)
                            }
                        }
                        delay(80L)
                    }
                }
            }
            mediaPlayer = player
            true
        }.getOrDefault(false)

        if (!started) {
            startDefaultRingtoneLoop()
        }
    }

    private fun seekPlayerCompat(player: MediaPlayer, positionMs: Long) {
        val safeMs = positionMs.coerceAtLeast(0L)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                player.seekTo(safeMs, MediaPlayer.SEEK_CLOSEST)
            } else {
                player.seekTo(safeMs.toInt())
            }
        }
    }

    private fun startDefaultRingtoneLoop() {
        stopMediaAndTone()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        if (uri != null) {
            val started = runCatching {
                val player = MediaPlayer().apply {
                    setAudioAttributes(alarmAudioAttributes())
                    setDataSource(this@AssistantAlarmService, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = player
                true
            }.getOrDefault(false)
            if (started) return
        }

        // Fallback repeating beep tone so alarm is never silent
        toneLoopJob = serviceScope.launch {
            val generator = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 90) }.getOrNull()
            toneGenerator = generator
            while (isActive) {
                runCatching { generator?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450) }
                delay(1000L)
            }
        }
    }

    private fun startTtsWordLoop(phrase: String) {
        stopTts()
        var engineRef: TextToSpeech? = null
        engineRef = TextToSpeech(applicationContext) { status ->
            val engine = engineRef ?: return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                startDefaultRingtoneLoop()
                return@TextToSpeech
            }
            runCatching {
                engine.setAudioAttributes(alarmAudioAttributes())
                val langRes = engine.setLanguage(Locale.getDefault())
                if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.language = Locale.US
                }
                engine.setSpeechRate(0.95f)
                engine.setPitch(1.0f)
                engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        scheduleNextTtsRepeat(engine, phrase)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        scheduleNextTtsRepeat(engine, phrase)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        scheduleNextTtsRepeat(engine, phrase)
                    }
                })
                speakPhrase(engine, phrase)
            }.onFailure {
                startDefaultRingtoneLoop()
            }
        }
        ttsEngine = engineRef
    }

    private fun scheduleNextTtsRepeat(engine: TextToSpeech, phrase: String) {
        ttsLoopJob?.cancel()
        ttsLoopJob = serviceScope.launch {
            delay(750L)
            if (isActive && currentAlarm != null && ttsEngine === engine) {
                speakPhrase(engine, phrase)
            }
        }
    }

    private fun speakPhrase(engine: TextToSpeech, phrase: String) {
        runCatching {
            engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "alarm_tts_${System.nanoTime()}")
        }
    }

    private fun startVibrationLoop() {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        vibrator = vib
        runCatching {
            if (vib?.hasVibrator() == true) {
                val pattern = longArrayOf(0L, 650L, 450L)
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            }
        }
    }

    private fun alarmAudioAttributes(): AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun buildOngoingNotification(alarm: ActiveRingingAlarm): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPendingIntent = PendingIntent.getActivity(
            this,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AssistantAlarmService::class.java).apply {
            action = ACTION_STOP_ALARM
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQ_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(this, AssistantAlarmService::class.java).apply {
            action = ACTION_SNOOZE_ALARM
        }
        val snoozePendingIntent = PendingIntent.getService(
            this,
            REQ_SNOOZE,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = buildString {
            if (alarm.time.isNotBlank()) append(alarm.time)
            if (alarm.soundLabel.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(alarm.soundLabel)
            }
        }.ifBlank { getString(R.string.assistant_alarm_notification_body_now) }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(alarm.title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openPendingIntent)
            .addAction(0, getString(R.string.assistant_alarm_snooze_button), snoozePendingIntent)
            .addAction(0, getString(R.string.assistant_alarm_turn_off_button), stopPendingIntent)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.assistant_alarm_ringing_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.assistant_alarm_ringing_channel_description)
            // Sound is played directly by this service in a continuous loop until user stops it
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (wakeLock?.isHeld == true) return
            wakeLock = pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "PetsOnScreen:AlarmRingingLock"
            ).apply {
                acquire(10 * 60 * 1000L) // 10 min safety timeout
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun stopMediaAndTone() {
        audioTrimLoopJob?.cancel()
        audioTrimLoopJob = null
        toneLoopJob?.cancel()
        toneLoopJob = null
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    private fun stopTts() {
        ttsLoopJob?.cancel()
        ttsLoopJob = null
        runCatching {
            ttsEngine?.stop()
            ttsEngine?.shutdown()
        }
        ttsEngine = null
    }

    private fun stopPlaybackOnly() {
        stopMediaAndTone()
        stopTts()
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun stopRingingAndShutdown() {
        stopPlaybackOnly()
        releaseWakeLock()
        currentAlarm = null
        _activeAlarm.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopPlaybackOnly()
        releaseWakeLock()
        currentAlarm = null
        _activeAlarm.value = null
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "assistant_alarms_ringing"
        const val NOTIFICATION_ID = 4201
        private const val REQ_STOP = 4202
        private const val REQ_SNOOZE = 4203
        const val SNOOZE_MINUTES = 5

        const val ACTION_START_ALARM = "com.petsonscreen.app.action.START_ALARM"
        const val ACTION_STOP_ALARM = "com.petsonscreen.app.action.STOP_ALARM"
        const val ACTION_SNOOZE_ALARM = "com.petsonscreen.app.action.SNOOZE_ALARM"

        private val _activeAlarm = MutableStateFlow<ActiveRingingAlarm?>(null)
        val activeAlarm: StateFlow<ActiveRingingAlarm?> = _activeAlarm.asStateFlow()

        fun startAlarm(context: Context, alarm: AlarmReminderItem) {
            val intent = Intent(context, AssistantAlarmService::class.java).apply {
                action = ACTION_START_ALARM
                putExtra(AssistantAlarmScheduler.EXTRA_ALARM_ID, alarm.id)
                putExtra(AssistantAlarmScheduler.EXTRA_ALARM_TITLE, alarm.title)
                putExtra(AssistantAlarmScheduler.EXTRA_ALARM_TIME, alarm.time)
                putExtra(AssistantAlarmScheduler.EXTRA_ALARM_SOUND, alarm.sound)
                putExtra(AssistantAlarmScheduler.EXTRA_SOUND_TYPE, alarm.soundType)
                putExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_PATH, alarm.customSoundPath)
                putExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_NAME, alarm.customSoundName)
                putExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_TEXT, alarm.customSoundText)
                putExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_START_MS, alarm.customSoundStartMs)
                putExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_END_MS, alarm.customSoundEndMs)
                putExtra(AssistantAlarmScheduler.EXTRA_CUSTOM_SOUND_DURATION_MS, alarm.customSoundDurationMs)
                putExtra(AssistantAlarmScheduler.EXTRA_VIBRATION, alarm.vibration)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stopAlarm(context: Context) {
            val intent = Intent(context, AssistantAlarmService::class.java).apply {
                action = ACTION_STOP_ALARM
            }
            runCatching { context.startService(intent) }
            _activeAlarm.value = null
        }

        fun snoozeAlarm(context: Context) {
            val intent = Intent(context, AssistantAlarmService::class.java).apply {
                action = ACTION_SNOOZE_ALARM
            }
            runCatching { context.startService(intent) }
            _activeAlarm.value = null
        }
    }
}
