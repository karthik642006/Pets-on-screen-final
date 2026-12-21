package com.petsonscreen.app.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.petsonscreen.app.data.LifeAssistantRepository
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.MedicineItem
import com.petsonscreen.app.model.MessageBoardItem
import com.petsonscreen.app.model.MotivationConfig
import com.petsonscreen.app.model.TaskItem
import kotlinx.coroutines.flow.StateFlow

class AssistantViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LifeAssistantRepository.getInstance(application)

    val medicines: StateFlow<List<MedicineItem>> = repository.medicines
    val tasks: StateFlow<List<TaskItem>> = repository.tasks
    val boards: StateFlow<List<MessageBoardItem>> = repository.boards
    val motivation: StateFlow<MotivationConfig> = repository.motivation
    val alarms: StateFlow<List<AlarmReminderItem>> = repository.alarms
    val activityLogs = repository.activityLogs

    fun addMedicine(item: MedicineItem) = repository.addMedicine(item)
    fun updateMedicineStatus(id: String, status: String) = repository.updateMedicineStatus(id, status)
    fun deleteMedicine(id: String) = repository.deleteMedicine(id)

    fun addTask(item: TaskItem) = repository.addTask(item)
    fun toggleTaskComplete(id: String) = repository.toggleTaskComplete(id)
    fun deleteTask(id: String) = repository.deleteTask(id)

    fun addBoard(item: MessageBoardItem) = repository.addBoard(item)
    fun updateBoard(item: MessageBoardItem) = repository.updateBoard(item)
    fun setActiveBoard(id: String) = repository.setActiveBoard(id)
    fun deleteBoard(id: String) = repository.deleteBoard(id)

    fun updateMotivation(config: MotivationConfig) = repository.updateMotivation(config)

    fun addAlarm(item: AlarmReminderItem) = repository.addAlarm(item)
    fun toggleAlarm(id: String) = repository.toggleAlarm(id)
    fun deleteAlarm(id: String) = repository.deleteAlarm(id)
}
