package com.petsonscreen.app.model

data class MedicineItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val dosage: String,
    val time: String, // "08:00 AM"
    val frequency: String = "Daily", // Daily, Weekly, As Needed
    val durationDays: Int = 7,
    val instructions: String = "Take with water",
    val soundUri: String = "default",
    val assignedPetId: Int = 8,
    val status: String = "Pending", // Pending, Taken, Snoozed, Skipped
    val remainingPills: Int = 20,
    val refillThreshold: Int = 5,
    val timestamp: Long = System.currentTimeMillis()
)

data class TaskItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val description: String = "",
    val priority: String = "Medium", // Low, Medium, High
    val category: String = "General", // Work, Health, Personal
    val deadline: String = "",
    val recurring: String = "None", // None, Daily, Weekly
    val isCompleted: Boolean = false,
    val completedAt: Long? = null,
    val assignedPetId: Int = 8,
    val timestamp: Long = System.currentTimeMillis()
)

data class MessageBoardItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val content: String,
    val languageCode: String = "en",
    val fontStyle: String = "CleanSans", // CleanSans, Serif, Monospace
    val textColorHex: String = "#FFFFFF",
    val textSizeSp: Int = 16,
    val alignment: String = "Center", // Left, Center, Right
    val theme: String = "RoyalGold", // RoyalGold, Fire, Ice, Floral, Wooden, Neon
    val isActiveBoard: Boolean = false,
    val scheduleTime: String = "",
    val durationSeconds: Int = 30,
    val autoRotate: Boolean = true,
    val timestamp: Long = System.currentTimeMillis()
)

data class MotivationConfig(
    val enabled: Boolean = true,
    val frequencyHours: Int = 4,
    val quietHoursStart: String = "22:00",
    val quietHoursEnd: String = "07:00",
    val morningGreeting: Boolean = true,
    val bedtimeMessage: Boolean = true,
    val taskCelebration: Boolean = true,
    val randomQuotes: Boolean = true
)

data class AlarmReminderItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val title: String,
    val time: String,
    val date: String = "",
    val recurring: Boolean = false,
    val sound: String = "Chime",
    val soundType: String = SOUND_TYPE_PRESET,
    val customSoundPath: String = "",
    val customSoundName: String = "",
    val customSoundText: String = "",
    val customSoundStartMs: Long = 0L,
    val customSoundEndMs: Long = 0L,
    val customSoundDurationMs: Long = 0L,
    val vibration: Boolean = true,
    val assignedPetId: Int = 8,
    val messageBoardId: String = "",
    val enabled: Boolean = true,
    val timestamp: Long = System.currentTimeMillis()
) {
    fun displaySoundLabel(): String = when (soundType) {
        SOUND_TYPE_AUDIO -> {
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
        SOUND_TYPE_TTS -> "Word: ${customSoundText.ifBlank { title }}"
        else -> sound
    }

    companion object {
        const val SOUND_TYPE_PRESET = "PRESET"
        const val SOUND_TYPE_AUDIO = "AUDIO"
        const val SOUND_TYPE_TTS = "TTS"
    }
}

data class ActivityLogEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val type: String, // "MEDICINE", "TASK", "REMINDER", "MOTIVATION"
    val title: String,
    val detail: String,
    val timestamp: Long = System.currentTimeMillis()
)
