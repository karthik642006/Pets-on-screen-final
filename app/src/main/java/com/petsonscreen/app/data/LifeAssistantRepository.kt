package com.petsonscreen.app.data

import android.content.Context
import android.content.SharedPreferences
import com.petsonscreen.app.model.ActivityLogEntry
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.MedicineItem
import com.petsonscreen.app.model.MessageBoardItem
import com.petsonscreen.app.model.MotivationConfig
import com.petsonscreen.app.model.TaskItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

class LifeAssistantRepository private constructor(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("pet_life_assistant_prefs", Context.MODE_PRIVATE)

    private val _medicines = MutableStateFlow(loadMedicines())
    val medicines: StateFlow<List<MedicineItem>> = _medicines.asStateFlow()

    private val _tasks = MutableStateFlow(loadTasks())
    val tasks: StateFlow<List<TaskItem>> = _tasks.asStateFlow()

    private val _boards = MutableStateFlow(loadBoards())
    val boards: StateFlow<List<MessageBoardItem>> = _boards.asStateFlow()

    private val _motivation = MutableStateFlow(loadMotivation())
    val motivation: StateFlow<MotivationConfig> = _motivation.asStateFlow()

    private val _alarms = MutableStateFlow(loadAlarms())
    val alarms: StateFlow<List<AlarmReminderItem>> = _alarms.asStateFlow()

    private val _activityLogs = MutableStateFlow(loadLogs())
    val activityLogs: StateFlow<List<ActivityLogEntry>> = _activityLogs.asStateFlow()

    fun addMedicine(item: MedicineItem) {
        val list = _medicines.value + item
        _medicines.value = list
        saveMedicines(list)
        logActivity("MEDICINE", "Added Medicine", "${item.name} (${item.dosage})")
    }

    fun updateMedicineStatus(id: String, status: String) {
        val list = _medicines.value.map { if (it.id == id) it.copy(status = status) else it }
        _medicines.value = list
        saveMedicines(list)
        list.find { it.id == id }?.let {
            logActivity("MEDICINE", "Medicine $status", it.name)
        }
    }

    fun deleteMedicine(id: String) {
        val item = _medicines.value.find { it.id == id }
        val list = _medicines.value.filter { it.id != id }
        _medicines.value = list
        saveMedicines(list)
        if (item != null) logActivity("MEDICINE", "Deleted Medicine", item.name)
    }

    fun addTask(item: TaskItem) {
        val list = _tasks.value + item
        _tasks.value = list
        saveTasks(list)
        logActivity("TASK", "Added Task", item.title)
    }

    fun toggleTaskComplete(id: String) {
        val nowMs = System.currentTimeMillis()
        val list = _tasks.value.map {
            if (it.id == id) {
                val next = !it.isCompleted
                if (next) {
                    logActivity("TASK", "Completed Task", it.title, nowMs)
                    it.copy(isCompleted = true, completedAt = nowMs)
                } else {
                    logActivity("TASK", "Reopened Task", it.title, nowMs)
                    it.copy(isCompleted = false, completedAt = null)
                }
            } else it
        }
        _tasks.value = list
        saveTasks(list)
    }

    fun deleteTask(id: String) {
        val item = _tasks.value.find { it.id == id }
        val list = _tasks.value.filter { it.id != id }
        _tasks.value = list
        saveTasks(list)
        if (item != null) logActivity("TASK", "Deleted Task", item.title)
    }

    fun addBoard(item: MessageBoardItem) {
        var list = _boards.value
        val isFirst = list.isEmpty() || item.isActiveBoard
        if (isFirst) {
            list = list.map { it.copy(isActiveBoard = false) }
        }
        val updated = list + (if (isFirst) item.copy(isActiveBoard = true) else item)
        _boards.value = updated
        saveBoards(updated)
        logActivity("BOARD", "Created Message Board", item.title)
    }

    fun updateBoard(item: MessageBoardItem) {
        val list = _boards.value.map { if (it.id == item.id) item else it }
        _boards.value = list
        saveBoards(list)
    }

    fun setActiveBoard(id: String) {
        val list = _boards.value.map { it.copy(isActiveBoard = it.id == id) }
        _boards.value = list
        saveBoards(list)
        list.find { it.id == id }?.let { logActivity("BOARD", "Activated Board", it.title) }
    }

    fun deleteBoard(id: String) {
        val list = _boards.value.filter { it.id != id }
        _boards.value = list
        saveBoards(list)
    }

    fun updateMotivation(config: MotivationConfig) {
        _motivation.value = config
        prefs.edit().putString("motivation_json", jsonFromMotivation(config).toString()).apply()
    }

    fun addAlarm(item: AlarmReminderItem) {
        val list = _alarms.value + item
        _alarms.value = list
        saveAlarms(list)
        logActivity("ALARM", "Added Reminder", item.title)
    }

    fun toggleAlarm(id: String) {
        val list = _alarms.value.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }
        _alarms.value = list
        saveAlarms(list)
    }

    fun setAlarmEnabled(id: String, enabled: Boolean) {
        val list = _alarms.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        _alarms.value = list
        saveAlarms(list)
    }

    fun deleteAlarm(id: String) {
        val removed = _alarms.value.find { it.id == id }
        val list = _alarms.value.filter { it.id != id }
        _alarms.value = list
        saveAlarms(list)
        if (removed != null && removed.customSoundPath.isNotBlank()) {
            val remaining = list.mapNotNull { it.customSoundPath.takeIf(String::isNotBlank) }.toSet()
            AlarmSoundStorage.deleteFileIfUnused(removed.customSoundPath, remaining)
        }
    }

    private fun logActivity(
        type: String,
        title: String,
        detail: String,
        timestampMs: Long = System.currentTimeMillis()
    ) {
        val entry = ActivityLogEntry(type = type, title = title, detail = detail, timestamp = timestampMs)
        val list = listOf(entry) + _activityLogs.value.take(MAX_ACTIVITY_LOGS - 1)
        _activityLogs.value = list
        saveLogs(list)
    }

    // JSON persistence helpers
    private fun loadMedicines(): List<MedicineItem> {
        val raw = prefs.getString("medicines_json", null) ?: return defaultMedicines()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                MedicineItem(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    dosage = o.optString("dosage"),
                    time = o.optString("time"),
                    frequency = o.optString("frequency", "Daily"),
                    durationDays = o.optInt("durationDays", 7),
                    instructions = o.optString("instructions", ""),
                    soundUri = o.optString("soundUri", "default"),
                    assignedPetId = o.optInt("assignedPetId", 8),
                    status = o.optString("status", "Pending"),
                    remainingPills = o.optInt("remainingPills", 20),
                    refillThreshold = o.optInt("refillThreshold", 5),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
                )
            }
        }.getOrDefault(defaultMedicines())
    }

    private fun saveMedicines(list: List<MedicineItem>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("dosage", m.dosage)
                put("time", m.time)
                put("frequency", m.frequency)
                put("durationDays", m.durationDays)
                put("instructions", m.instructions)
                put("soundUri", m.soundUri)
                put("assignedPetId", m.assignedPetId)
                put("status", m.status)
                put("remainingPills", m.remainingPills)
                put("refillThreshold", m.refillThreshold)
                put("timestamp", m.timestamp)
            })
        }
        prefs.edit().putString("medicines_json", arr.toString()).apply()
    }

    private fun defaultMedicines() = listOf(
        MedicineItem(name = "Vitamin D3", dosage = "1 tablet", time = "09:00 AM", instructions = "Take with breakfast"),
        MedicineItem(name = "Omega-3", dosage = "1 softgel", time = "01:30 PM", instructions = "After lunch")
    )

    private fun loadTasks(): List<TaskItem> {
        val raw = prefs.getString("tasks_json", null) ?: return defaultTasks()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                TaskItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    description = o.optString("description"),
                    priority = o.optString("priority", "Medium"),
                    category = o.optString("category", "General"),
                    deadline = o.optString("deadline", ""),
                    recurring = o.optString("recurring", "None"),
                    isCompleted = o.optBoolean("isCompleted", false),
                    completedAt = if (o.has("completedAt") && !o.isNull("completedAt")) {
                        o.optLong("completedAt").takeIf { it > 0L }
                    } else null,
                    assignedPetId = o.optInt("assignedPetId", 8),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
                )
            }
        }.getOrDefault(defaultTasks())
    }

    private fun saveTasks(list: List<TaskItem>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("title", t.title)
                put("description", t.description)
                put("priority", t.priority)
                put("category", t.category)
                put("deadline", t.deadline)
                put("recurring", t.recurring)
                put("isCompleted", t.isCompleted)
                if (t.completedAt != null) put("completedAt", t.completedAt)
                put("assignedPetId", t.assignedPetId)
                put("timestamp", t.timestamp)
            })
        }
        prefs.edit().putString("tasks_json", arr.toString()).apply()
    }

    private fun defaultTasks() = listOf(
        TaskItem(title = "Hydrate and stretch", priority = "High", category = "Health", description = "Drink 500ml water and stand up."),
        TaskItem(title = "Review project goals", priority = "Medium", category = "Work", description = "Check upcoming milestones.")
    )

    private fun loadBoards(): List<MessageBoardItem> {
        val raw = prefs.getString("boards_json", null) ?: return defaultBoards()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                MessageBoardItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    content = o.optString("content"),
                    languageCode = o.optString("languageCode", "en"),
                    fontStyle = o.optString("fontStyle", "CleanSans"),
                    textColorHex = o.optString("textColorHex", "#FFFFFF"),
                    textSizeSp = o.optInt("textSizeSp", 16),
                    alignment = o.optString("alignment", "Center"),
                    theme = o.optString("theme", "RoyalGold"),
                    isActiveBoard = o.optBoolean("isActiveBoard", false),
                    scheduleTime = o.optString("scheduleTime", ""),
                    durationSeconds = o.optInt("durationSeconds", 30),
                    autoRotate = o.optBoolean("autoRotate", true),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
                )
            }
        }.getOrDefault(defaultBoards())
    }

    private fun saveBoards(list: List<MessageBoardItem>) {
        val arr = JSONArray()
        list.forEach { b ->
            arr.put(JSONObject().apply {
                put("id", b.id)
                put("title", b.title)
                put("content", b.content)
                put("languageCode", b.languageCode)
                put("fontStyle", b.fontStyle)
                put("textColorHex", b.textColorHex)
                put("textSizeSp", b.textSizeSp)
                put("alignment", b.alignment)
                put("theme", b.theme)
                put("isActiveBoard", b.isActiveBoard)
                put("scheduleTime", b.scheduleTime)
                put("durationSeconds", b.durationSeconds)
                put("autoRotate", b.autoRotate)
                put("timestamp", b.timestamp)
            })
        }
        prefs.edit().putString("boards_json", arr.toString()).apply()
    }

    private fun defaultBoards() = listOf(
        MessageBoardItem(title = "Royal Greeting", content = "Greetings! Make today legendary.", theme = "RoyalGold", isActiveBoard = true),
        MessageBoardItem(title = "Focus Zone", content = "Deep work in progress. Stay awesome!", theme = "Ice", isActiveBoard = false)
    )

    private fun loadMotivation(): MotivationConfig {
        val raw = prefs.getString("motivation_json", null) ?: return MotivationConfig()
        return runCatching {
            val o = JSONObject(raw)
            MotivationConfig(
                enabled = o.optBoolean("enabled", true),
                frequencyHours = o.optInt("frequencyHours", 4),
                quietHoursStart = o.optString("quietHoursStart", "22:00"),
                quietHoursEnd = o.optString("quietHoursEnd", "07:00"),
                morningGreeting = o.optBoolean("morningGreeting", true),
                bedtimeMessage = o.optBoolean("bedtimeMessage", true),
                taskCelebration = o.optBoolean("taskCelebration", true),
                randomQuotes = o.optBoolean("randomQuotes", true)
            )
        }.getOrDefault(MotivationConfig())
    }

    private fun jsonFromMotivation(c: MotivationConfig) = JSONObject().apply {
        put("enabled", c.enabled)
        put("frequencyHours", c.frequencyHours)
        put("quietHoursStart", c.quietHoursStart)
        put("quietHoursEnd", c.quietHoursEnd)
        put("morningGreeting", c.morningGreeting)
        put("bedtimeMessage", c.bedtimeMessage)
        put("taskCelebration", c.taskCelebration)
        put("randomQuotes", c.randomQuotes)
    }

    private fun loadAlarms(): List<AlarmReminderItem> {
        val raw = prefs.getString("alarms_json", null) ?: return defaultAlarms()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                AlarmReminderItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    time = o.optString("time"),
                    date = o.optString("date", ""),
                    recurring = o.optBoolean("recurring", false),
                    sound = o.optString("sound", "Chime"),
                    soundType = o.optString("soundType", AlarmReminderItem.SOUND_TYPE_PRESET),
                    customSoundPath = o.optString("customSoundPath", ""),
                    customSoundName = o.optString("customSoundName", ""),
                    customSoundText = o.optString("customSoundText", ""),
                    customSoundStartMs = o.optLong("customSoundStartMs", 0L).coerceAtLeast(0L),
                    customSoundEndMs = o.optLong("customSoundEndMs", 0L).coerceAtLeast(0L),
                    customSoundDurationMs = o.optLong("customSoundDurationMs", 0L).coerceAtLeast(0L),
                    vibration = o.optBoolean("vibration", true),
                    assignedPetId = o.optInt("assignedPetId", 8),
                    messageBoardId = o.optString("messageBoardId", ""),
                    enabled = o.optBoolean("enabled", true),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
                )
            }
        }.getOrDefault(defaultAlarms())
    }

    private fun saveAlarms(list: List<AlarmReminderItem>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(JSONObject().apply {
                put("id", a.id)
                put("title", a.title)
                put("time", a.time)
                put("date", a.date)
                put("recurring", a.recurring)
                put("sound", a.sound)
                put("soundType", a.soundType)
                put("customSoundPath", a.customSoundPath)
                put("customSoundName", a.customSoundName)
                put("customSoundText", a.customSoundText)
                put("customSoundStartMs", a.customSoundStartMs)
                put("customSoundEndMs", a.customSoundEndMs)
                put("customSoundDurationMs", a.customSoundDurationMs)
                put("vibration", a.vibration)
                put("assignedPetId", a.assignedPetId)
                put("messageBoardId", a.messageBoardId)
                put("enabled", a.enabled)
                put("timestamp", a.timestamp)
            })
        }
        prefs.edit().putString("alarms_json", arr.toString()).apply()
    }

    private fun defaultAlarms() = listOf(
        AlarmReminderItem(title = "Morning Stretch", time = "08:15 AM", recurring = true),
        AlarmReminderItem(title = "Hydration Check", time = "03:00 PM", recurring = true)
    )

    private fun loadLogs(): List<ActivityLogEntry> {
        val raw = prefs.getString("logs_json", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                ActivityLogEntry(
                    id = o.optString("id"),
                    type = o.optString("type", "GENERAL"),
                    title = o.optString("title"),
                    detail = o.optString("detail", ""),
                    timestamp = o.optLong("timestamp", System.currentTimeMillis())
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveLogs(list: List<ActivityLogEntry>) {
        val arr = JSONArray()
        list.take(MAX_ACTIVITY_LOGS).forEach { l ->
            arr.put(JSONObject().apply {
                put("id", l.id)
                put("type", l.type)
                put("title", l.title)
                put("detail", l.detail)
                put("timestamp", l.timestamp)
            })
        }
        prefs.edit().putString("logs_json", arr.toString()).apply()
    }

    companion object {
        private const val MAX_ACTIVITY_LOGS = 300

        @Volatile
        private var INSTANCE: LifeAssistantRepository? = null

        fun getInstance(context: Context): LifeAssistantRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LifeAssistantRepository(context).also { INSTANCE = it }
            }
        }
    }
}
