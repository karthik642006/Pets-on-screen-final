package com.petsonscreen.app.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.petsonscreen.app.ai.PetBrain
import com.petsonscreen.app.ai.PetBrainAction
import com.petsonscreen.app.ai.PetChat
import com.petsonscreen.app.data.PetPreferencesRepository
import com.petsonscreen.app.emote.EmoteRegistry
import com.petsonscreen.app.data.LifeAssistantRepository
import com.petsonscreen.app.model.ActivityLogEntry
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmTimeHelper
import com.petsonscreen.app.model.CommandEvent
import com.petsonscreen.app.model.EmoteTriggerEvent
import com.petsonscreen.app.model.MedicineItem
import com.petsonscreen.app.model.MessageBoardItem
import com.petsonscreen.app.model.MotivationConfig
import com.petsonscreen.app.model.PetAppPreferences
import com.petsonscreen.app.model.PetCommandAction
import com.petsonscreen.app.model.TaskItem
import com.petsonscreen.app.model.TtsUtterance
import com.petsonscreen.app.service.AssistantAlarmScheduler
import com.petsonscreen.app.service.PetOverlayService
import com.petsonscreen.app.ui.components.ActiveQuickAlarmUiState
import com.petsonscreen.app.ui.components.StopwatchLap
import com.petsonscreen.app.ui.components.StopwatchUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

sealed interface UiNavCommand {
    data object OpenHome : UiNavCommand
    data object OpenCollection : UiNavCommand
    data object OpenSettings : UiNavCommand
}

enum class CollectionSection {
    PETS,
    WORLD
}

data class PendingBrainAction(
    val id: Long,
    val intent: String,
    val action: PetBrainAction,
    val label: String,
    val prompt: String,
    val targetPetId: Int,
    val language: String
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PetPreferencesRepository.getInstance(application)
    private val lifeRepository = LifeAssistantRepository.getInstance(application)

    val preferences: StateFlow<PetAppPreferences> = repository.state
    val commandEvents: StateFlow<CommandEvent?> = repository.commandEvents
    val emoteEvents: StateFlow<EmoteTriggerEvent?> = repository.emoteEvents

    val medicines: StateFlow<List<MedicineItem>> = lifeRepository.medicines
    val tasks: StateFlow<List<TaskItem>> = lifeRepository.tasks
    val boards: StateFlow<List<MessageBoardItem>> = lifeRepository.boards
    val motivation: StateFlow<MotivationConfig> = lifeRepository.motivation
    val alarms: StateFlow<List<AlarmReminderItem>> = lifeRepository.alarms
    val activityLogs: StateFlow<List<ActivityLogEntry>> = lifeRepository.activityLogs

    fun addMedicine(item: MedicineItem) = lifeRepository.addMedicine(item)
    fun updateMedicineStatus(id: String, status: String) = lifeRepository.updateMedicineStatus(id, status)
    fun deleteMedicine(id: String) = lifeRepository.deleteMedicine(id)

    fun addTask(item: TaskItem) = lifeRepository.addTask(item)
    fun toggleTaskComplete(id: String) = lifeRepository.toggleTaskComplete(id)
    fun deleteTask(id: String) = lifeRepository.deleteTask(id)

    fun addBoard(item: MessageBoardItem) = lifeRepository.addBoard(item)
    fun updateBoard(item: MessageBoardItem) = lifeRepository.updateBoard(item)
    fun setActiveBoard(id: String) = lifeRepository.setActiveBoard(id)
    fun deleteBoard(id: String) = lifeRepository.deleteBoard(id)

    fun updateMotivation(config: MotivationConfig) = lifeRepository.updateMotivation(config)

    fun addAlarm(item: AlarmReminderItem) {
        lifeRepository.addAlarm(item)
        AssistantAlarmScheduler.scheduleAlarm(getApplication(), item)
    }

    fun toggleAlarm(id: String) {
        lifeRepository.toggleAlarm(id)
        val updated = lifeRepository.alarms.value.find { it.id == id }
        if (updated != null) {
            AssistantAlarmScheduler.scheduleAlarm(getApplication(), updated)
        } else {
            AssistantAlarmScheduler.cancelAlarm(getApplication(), id)
        }
    }

    fun deleteAlarm(id: String) {
        AssistantAlarmScheduler.cancelAlarm(getApplication(), id)
        lifeRepository.deleteAlarm(id)
        if (_activeQuickAlarm.value?.alarmId == id) {
            _activeQuickAlarm.value = null
        }
    }

    private val _stopwatchState = MutableStateFlow(StopwatchUiState())
    val stopwatchState: StateFlow<StopwatchUiState> = _stopwatchState.asStateFlow()

    private val _activeQuickAlarm = MutableStateFlow<ActiveQuickAlarmUiState?>(null)
    val activeQuickAlarm: StateFlow<ActiveQuickAlarmUiState?> = _activeQuickAlarm.asStateFlow()

    fun startStopwatch() {
        val current = _stopwatchState.value
        if (current.isRunning) return
        _stopwatchState.value = current.copy(
            isRunning = true,
            startedAtElapsedRealtimeMs = SystemClock.elapsedRealtime()
        )
    }

    fun pauseStopwatch() {
        val current = _stopwatchState.value
        if (!current.isRunning) return
        val nowElapsed = SystemClock.elapsedRealtime()
        _stopwatchState.value = current.copy(
            isRunning = false,
            elapsedBeforeStartMs = current.currentElapsedMs(nowElapsed),
            startedAtElapsedRealtimeMs = 0L
        )
    }

    fun lapStopwatch() {
        val current = _stopwatchState.value
        val totalMs = current.currentElapsedMs(SystemClock.elapsedRealtime())
        if (totalMs <= 0L) return
        val previousTotal = current.laps.firstOrNull()?.totalMs ?: 0L
        val splitMs = (totalMs - previousTotal).coerceAtLeast(0L)
        val lap = StopwatchLap(
            number = current.laps.size + 1,
            splitMs = splitMs,
            totalMs = totalMs
        )
        _stopwatchState.value = current.copy(laps = listOf(lap) + current.laps)
    }

    fun resetStopwatch() {
        _stopwatchState.value = StopwatchUiState()
    }

    fun startQuickAlarm(durationSeconds: Long, label: String, soundPreset: String) {
        val safeSeconds = durationSeconds.coerceAtLeast(1L)
        _activeQuickAlarm.value?.let { previous ->
            deleteAlarm(previous.alarmId)
        }
        val target = LocalDateTime.now().plusSeconds(safeSeconds)
        val formattedTime = AlarmTimeHelper.formatTime12h(target.hour, target.minute, target.second)
        val cleanTitle = label.trim().ifBlank {
            "Quick Alarm (${AlarmTimeHelper.formatDuration(safeSeconds * 1000L)})"
        }
        val alarm = AlarmReminderItem(
            title = cleanTitle,
            time = formattedTime,
            date = target.toLocalDate().toString(),
            recurring = false,
            sound = soundPreset,
            soundType = AlarmReminderItem.SOUND_TYPE_PRESET,
            enabled = true
        )
        addAlarm(alarm)
        _activeQuickAlarm.value = ActiveQuickAlarmUiState(
            alarmId = alarm.id,
            title = cleanTitle,
            targetTimeLabel = formattedTime,
            totalDurationMs = safeSeconds * 1000L,
            endsAtEpochMs = System.currentTimeMillis() + safeSeconds * 1000L
        )
    }

    fun cancelQuickAlarm(alarmId: String) {
        deleteAlarm(alarmId)
        if (_activeQuickAlarm.value?.alarmId == alarmId) {
            _activeQuickAlarm.value = null
        }
    }

    fun extendQuickAlarm(alarmId: String, extraSeconds: Long) {
        val current = _activeQuickAlarm.value ?: return
        if (current.alarmId != alarmId) return
        val safeExtra = extraSeconds.coerceAtLeast(1L)
        val existingAlarm = lifeRepository.alarms.value.find { it.id == alarmId }
        val baseEpochMs = maxOf(current.endsAtEpochMs, System.currentTimeMillis())
        val newEndsAtMs = baseEpochMs + safeExtra * 1000L
        val remainingSeconds = ((newEndsAtMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(1L)
        val newTarget = LocalDateTime.now().plusSeconds(remainingSeconds)
        val newFormattedTime = AlarmTimeHelper.formatTime12h(newTarget.hour, newTarget.minute, newTarget.second)
        val updatedAlarm = (existingAlarm ?: AlarmReminderItem(
            id = alarmId,
            title = current.title,
            time = newFormattedTime,
            date = newTarget.toLocalDate().toString(),
            recurring = false,
            sound = "Chime",
            soundType = AlarmReminderItem.SOUND_TYPE_PRESET,
            enabled = true
        )).copy(
            time = newFormattedTime,
            date = newTarget.toLocalDate().toString(),
            enabled = true
        )
        AssistantAlarmScheduler.cancelAlarm(getApplication(), alarmId)
        lifeRepository.deleteAlarm(alarmId)
        addAlarm(updatedAlarm)
        _activeQuickAlarm.value = current.copy(
            alarmId = updatedAlarm.id,
            targetTimeLabel = newFormattedTime,
            totalDurationMs = maxOf(current.totalDurationMs, remainingSeconds * 1000L),
            endsAtEpochMs = newEndsAtMs
        )
    }

    private val _canDrawOverlays = MutableStateFlow(Settings.canDrawOverlays(application))
    val canDrawOverlays: StateFlow<Boolean> = _canDrawOverlays.asStateFlow()

    private val _showOverlayPermissionDialog = MutableStateFlow(false)
    val showOverlayPermissionDialog: StateFlow<Boolean> = _showOverlayPermissionDialog.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _collectionSection = MutableStateFlow(CollectionSection.PETS)
    val collectionSection: StateFlow<CollectionSection> = _collectionSection.asStateFlow()

    private val _collectionPage = MutableStateFlow(0)
    val collectionPage: StateFlow<Int> = _collectionPage.asStateFlow()

    private val _targetSlotIndex = MutableStateFlow<Int?>(null)
    val targetSlotIndex: StateFlow<Int?> = _targetSlotIndex.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _navEvents = MutableSharedFlow<UiNavCommand>(extraBufferCapacity = 4)
    val navEvents: SharedFlow<UiNavCommand> = _navEvents.asSharedFlow()

    private val _ttsSpeechEvents = MutableSharedFlow<TtsUtterance>(extraBufferCapacity = 4)
    val ttsSpeechEvents: SharedFlow<TtsUtterance> = _ttsSpeechEvents.asSharedFlow()

    private val _openEmotesEvents = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val openEmotesEvents: SharedFlow<Int> = _openEmotesEvents.asSharedFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingBrainAction?>(null)
    val pendingConfirmation: StateFlow<PendingBrainAction?> = _pendingConfirmation.asStateFlow()

    private val _lastPetReply = MutableStateFlow<String?>(null)
    val lastPetReply: StateFlow<String?> = _lastPetReply.asStateFlow()

    private val _brainReady = MutableStateFlow(false)
    val brainReady: StateFlow<Boolean> = _brainReady.asStateFlow()

    private val petChat = PetChat()

    @Volatile
    private var petBrain: PetBrain? = null

    init {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.Default) {
                runCatching { PetBrain(getApplication()) }.getOrNull()
            }
            petBrain = loaded
            _brainReady.value = loaded != null
        }
    }

    fun refreshOverlayPermission() {
        val granted = Settings.canDrawOverlays(getApplication())
        _canDrawOverlays.value = granted
        val prefs = preferences.value
        if (granted && prefs.enabled) {
            PetOverlayService.syncServiceState(getApplication(), prefs)
        }
    }

    fun dismissOverlayPermissionDialog() {
        _showOverlayPermissionDialog.value = false
    }

    fun completeOnboarding(surveyAnswer: String?) {
        repository.completeOnboarding(surveyAnswer, enablePets = true)
        val granted = Settings.canDrawOverlays(getApplication())
        _canDrawOverlays.value = granted
        if (granted) {
            PetOverlayService.syncServiceState(getApplication(), repository.state.value)
        } else {
            _showOverlayPermissionDialog.value = true
        }
    }

    fun setPetsEnabled(enabled: Boolean) {
        repository.setEnabled(enabled)
        val granted = Settings.canDrawOverlays(getApplication())
        _canDrawOverlays.value = granted
        if (enabled && !granted) {
            _showOverlayPermissionDialog.value = true
        }
        PetOverlayService.syncServiceState(getApplication(), repository.state.value)
    }

    fun togglePetsHidden() {
        val next = !preferences.value.petsHidden
        repository.setPetsHidden(next)
        PetOverlayService.syncServiceState(getApplication(), repository.state.value)
    }

    fun setNumberOnScreen(count: Int) {
        repository.setNumberOnScreen(count)
    }

    fun toggleDisplayPet(petId: Int) {
        repository.toggleDisplayPet(petId)
    }

    fun clearSelectedDisplayPets() {
        repository.setSelectedDisplayPets(emptyList())
    }

    fun setSize(size: Float) {
        repository.setSize(size)
    }

    fun setSpeed(speed: Float) {
        repository.setSpeed(speed)
    }

    fun setTimeChange(minutes: Int) {
        repository.setTimeChange(minutes)
    }

    fun setPetBrainLanguage(code: String) {
        repository.setPetBrainLanguage(code)
    }

    fun setUserName(name: String) {
        repository.setUserName(name)
    }

    fun setRingThemeOverride(theme: String) {
        repository.setRingThemeOverride(theme)
    }

    fun setCharacterAudioMuted(muted: Boolean) {
        repository.setCharacterAudioMuted(muted)
    }

    fun setCharacterAudioVolume(volume: Float) {
        repository.setCharacterAudioVolume(volume)
    }

    fun beginSlotSelection(slotIndex: Int) {
        _targetSlotIndex.value = slotIndex
        _collectionSection.value = CollectionSection.PETS
    }

    fun clearSlotSelection() {
        _targetSlotIndex.value = null
    }

    fun setCollectionSection(section: CollectionSection) {
        _collectionSection.value = section
    }

    fun addWorldComponent(
        componentId: String,
        variantIndex: Int? = null,
        scaleMultiplier: Float? = null
    ) {
        val added = repository.addWorldComponent(componentId, variantIndex, scaleMultiplier) ?: return
        syncServiceIfPermitted()
        val label = com.petsonscreen.app.model.WorldRegistry.findComponent(added.componentId)?.name ?: "World item"
        _statusBanner.value = "Added $label to screen"
    }

    fun duplicateWorldInstance(instanceId: String, cycleVariantIfMulti: Boolean = false) {
        val duplicated = repository.duplicateWorldInstance(instanceId, cycleVariantIfMulti) ?: return
        syncServiceIfPermitted()
        val label = com.petsonscreen.app.model.WorldRegistry.findComponent(duplicated.componentId)?.name ?: "World item"
        _statusBanner.value = "Duplicated $label on screen"
    }

    fun cycleWorldInstanceVariant(instanceId: String) {
        val item = preferences.value.worldInstances.firstOrNull { it.instanceId == instanceId } ?: return
        repository.setWorldInstanceVariant(instanceId, item.variantIndex + 1)
    }

    fun setWorldInstanceVariant(instanceId: String, variantIndex: Int) {
        repository.setWorldInstanceVariant(instanceId, variantIndex)
    }

    fun setWorldInstanceHold(instanceId: String, isHeld: Boolean) {
        repository.setWorldInstanceHold(instanceId, isHeld)
    }

    fun setWorldInstanceStopped(instanceId: String, isStopped: Boolean) {
        repository.setWorldInstanceStopped(instanceId, isStopped)
    }

    fun setWorldInstanceGrowth(instanceId: String, growthProgress: Float) {
        repository.setWorldInstanceGrowth(instanceId, growthProgress)
    }

    fun resetWorldTreeGrowth(instanceId: String) {
        repository.resetWorldTreeGrowth(instanceId)
    }

    fun triggerWorldCharacterAction(instanceId: String) {
        repository.triggerWorldCharacterAction(instanceId)
    }

    fun triggerWorldDragonCommand(instanceId: String, command: String) {
        repository.triggerWorldDragonCommand(instanceId, command)
    }

    fun setWorldInstanceScale(instanceId: String, scaleMultiplier: Float) {
        repository.setWorldInstanceScale(instanceId, scaleMultiplier)
    }

    fun adjustWorldInstanceScale(instanceId: String, deltaMultiplier: Float) {
        repository.adjustWorldInstanceScale(instanceId, deltaMultiplier)
    }

    fun adjustWorldComponentScale(componentId: String, deltaMultiplier: Float) {
        repository.adjustWorldComponentScale(componentId, deltaMultiplier)
    }

    fun updateWorldInstancePosition(instanceId: String, xFrac: Float, yFrac: Float) {
        repository.setWorldInstancePosition(instanceId, xFrac, yFrac)
    }

    fun removeWorldInstance(instanceId: String) {
        repository.removeWorldInstance(instanceId)
        syncServiceIfPermitted()
    }

    fun clearWorldInstances() {
        repository.clearWorldInstances()
        syncServiceIfPermitted()
        _statusBanner.value = "Cleared all World components"
    }

    private fun syncServiceIfPermitted() {
        val granted = Settings.canDrawOverlays(getApplication())
        _canDrawOverlays.value = granted
        val current = repository.state.value
        if (granted && current.enabled) {
            PetOverlayService.syncServiceState(getApplication(), current)
        }
    }

    fun assignPetToTargetSlot(petId: Int) {
        val slot = _targetSlotIndex.value
        if (slot != null) {
            repository.setSlot(slot, petId)
            _targetSlotIndex.value = null
        }
    }

    fun addPetToHome(petId: Int): Boolean {
        return repository.addToFirstEmptySlot(petId)
    }

    fun removePetFromHome(petId: Int) {
        repository.removeFromAllSlots(petId)
    }

    fun setCategory(category: String) {
        _selectedCategory.value = category
        _collectionPage.value = 0
    }

    fun setCollectionPage(page: Int) {
        _collectionPage.value = page.coerceAtLeast(0)
    }

    fun importZip(uri: Uri) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            val result = repository.importShimejiZip(uri)
            _isImporting.value = false
            result.onSuccess { pet ->
                _selectedCategory.value = "My Pets"
                _collectionPage.value = 0
                _statusBanner.value = "Imported \"${pet.name}\" (46 frames)"
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Failed to import Shimeji ZIP pack"
            }
        }
    }

    fun deleteImportedPet(petId: Int) {
        repository.deleteImportedPet(petId)
        val remainingImported = repository.state.value.imported
        if (remainingImported.isEmpty() && _selectedCategory.value == "My Pets") {
            _selectedCategory.value = "All"
            _collectionPage.value = 0
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearConversation() {
        _lastPetReply.value = null
        _pendingConfirmation.value = null
        repository.clearConversation()
    }

    fun triggerEmote(emoteId: String, petId: Int = 8) {
        repository.dispatchEmote(emoteId, petId)
    }

    fun currentSpeechLocaleTag(): String {
        val lang = preferences.value.petBrainLanguage
        return petBrain?.speechLocaleTag(lang)
            ?: PetBrain.SUPPORTED_LOCALES.firstOrNull { it.code == lang }?.bcp47
            ?: "en-US"
    }

    /** Executes a previously ML-proposed action ONLY after an explicit user confirmation tap. */
    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        val brain = petBrain
        val outcome = executeBrainAction(pending.intent, pending.action, pending.targetPetId)
        val reply = outcome.message
        _lastPetReply.value = reply
        repository.appendConversation("Confirm: ${pending.label}", reply)
        emitSpeech(reply, pending.language, pending.targetPetId, brain)
    }

    fun cancelPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        val reply = "Okay, cancelled."
        _lastPetReply.value = reply
        repository.appendConversation("Cancel: ${pending.label}", reply)
    }

    fun processCommand(rawText: String, targetPetId: Int? = null) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return

        viewModelScope.launch {
            val prefs = preferences.value
            val activePetId = targetPetId
                ?: prefs.resolvedDisplayPetIds()?.firstOrNull()
                ?: prefs.slots.firstOrNull { it != null }
                ?: 8
            val activePetName = prefs.findPet(activePetId)?.name ?: "Sheru Bhai"
            val language = prefs.petBrainLanguage

            val brain = petBrain ?: withContext(Dispatchers.Default) {
                runCatching { PetBrain(getApplication()) }.getOrNull().also {
                    petBrain = it
                    _brainReady.value = it != null
                }
            }

            if (brain == null) {
                val fallbackReply = "Local companion model is still loading. Please try again."
                _lastPetReply.value = fallbackReply
                repository.appendConversation(trimmed, fallbackReply)
                return@launch
            }

            val lower = trimmed.lowercase()
            // Preserve quick host screen navigation shortcuts when not handled by PetBrain aliases
            if (lower == "home" || lower == "open home") {
                _pendingConfirmation.value = null
                _navEvents.tryEmit(UiNavCommand.OpenHome)
                val reply = "Opening Home roster."
                _lastPetReply.value = reply
                repository.appendConversation(trimmed, reply)
                emitSpeech(reply, language, activePetId, brain)
                return@launch
            }
            if (lower == "collection" || lower == "open collection") {
                _pendingConfirmation.value = null
                _navEvents.tryEmit(UiNavCommand.OpenCollection)
                val reply = "Opening Companion Collection."
                _lastPetReply.value = reply
                repository.appendConversation(trimmed, reply)
                emitSpeech(reply, language, activePetId, brain)
                return@launch
            }
            if (lower == "show" || lower == "show pets") {
                _pendingConfirmation.value = null
                if (!prefs.enabled) {
                    setPetsEnabled(true)
                } else {
                    repository.setPetsHidden(false)
                    PetOverlayService.syncServiceState(getApplication(), repository.state.value)
                }
                val reply = "Your companions are back on screen."
                _lastPetReply.value = reply
                repository.appendConversation(trimmed, reply)
                emitSpeech(reply, language, activePetId, brain)
                return@launch
            }
            if (lower == "hide" || lower == "hide pets") {
                _pendingConfirmation.value = null
                if (prefs.enabled) {
                    repository.setPetsHidden(true)
                    PetOverlayService.syncServiceState(getApplication(), repository.state.value)
                }
                val reply = "Companions tucked away out of sight."
                _lastPetReply.value = reply
                repository.appendConversation(trimmed, reply)
                emitSpeech(reply, language, activePetId, brain)
                return@launch
            }

            val turn = withContext(Dispatchers.Default) {
                petChat.respond(
                    brain = brain,
                    transcripts = listOf(trimmed),
                    petName = activePetName,
                    userName = prefs.userName.ifBlank { null },
                    language = language,
                    petId = activePetId
                )
            }

            val reply: String = when {
                turn.action != null && turn.requiresConfirmation -> {
                    val label = brain.localizedActionLabel(turn.intent, language)
                        ?.takeIf { it.isNotBlank() }
                        ?: (turn.action.id.ifBlank { turn.action.type }).replace('_', ' ')
                    _pendingConfirmation.value = PendingBrainAction(
                        id = System.currentTimeMillis(),
                        intent = turn.intent,
                        action = turn.action,
                        label = label,
                        prompt = turn.reply,
                        targetPetId = activePetId,
                        language = language
                    )
                    turn.reply
                }
                turn.action != null -> {
                    _pendingConfirmation.value = null
                    val outcome = executeBrainAction(turn.intent, turn.action, activePetId)
                    if (outcome.succeeded) turn.reply else outcome.message
                }
                else -> {
                    _pendingConfirmation.value = null
                    turn.reply
                }
            }

            _lastPetReply.value = reply
            repository.appendConversation(trimmed, reply)
            emitSpeech(reply, language, activePetId, brain)
        }
    }

    private data class ActionOutcome(val succeeded: Boolean, val message: String)

    private fun executeBrainAction(
        intent: String,
        action: PetBrainAction,
        targetPetId: Int
    ): ActionOutcome {
        return when (intent) {
            "DANCE" -> {
                repository.dispatchPetCommand(PetCommandAction.DANCE)
                ActionOutcome(true, "Dancing now!")
            }
            "JUMP" -> {
                repository.dispatchPetCommand(PetCommandAction.JUMP)
                ActionOutcome(true, "Jumping high!")
            }
            "WALK" -> {
                repository.dispatchPetCommand(PetCommandAction.WALK)
                ActionOutcome(true, "Walking across your screen.")
            }
            "MOVE_LEFT" -> {
                repository.dispatchPetCommand(PetCommandAction.MOVE_LEFT)
                ActionOutcome(true, "Moving left.")
            }
            "MOVE_RIGHT" -> {
                repository.dispatchPetCommand(PetCommandAction.MOVE_RIGHT)
                ActionOutcome(true, "Moving right.")
            }
            "HOLD" -> {
                repository.dispatchPetCommand(PetCommandAction.HOLD)
                ActionOutcome(true, "Holding position.")
            }
            "RESUME" -> {
                if (preferences.value.petsHidden) {
                    repository.setPetsHidden(false)
                    PetOverlayService.syncServiceState(getApplication(), repository.state.value)
                }
                repository.dispatchPetCommand(PetCommandAction.RESUME)
                ActionOutcome(true, "Moving again!")
            }
            "SIT" -> {
                repository.dispatchPetCommand(PetCommandAction.SIT)
                ActionOutcome(true, "Sitting quietly.")
            }
            "STOP" -> {
                repository.dispatchPetCommand(PetCommandAction.HOLD)
                ActionOutcome(true, "Stopped. Say resume to move again.")
            }
            "DISABLE_OVERLAY" -> {
                repository.dispatchPetCommand(PetCommandAction.STOP)
                if (preferences.value.enabled) {
                    setPetsEnabled(false)
                }
                ActionOutcome(true, "Stopped companions.")
            }
            "SLEEP" -> {
                repository.dispatchPetCommand(PetCommandAction.SLEEP)
                ActionOutcome(true, "Resting quietly.")
            }
            "WAKE" -> {
                repository.dispatchPetCommand(PetCommandAction.WAKE)
                ActionOutcome(true, "Awake and ready!")
            }
            "EMOTE_HELICOPTER" -> dispatchCinematicEmote(
                EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND,
                "Billionaire's Command",
                targetPetId
            )
            "EMOTE_CAR" -> dispatchCinematicEmote(
                EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER,
                "Royal Supercar Shower",
                targetPetId
            )
            "EMOTE_HORSE" -> dispatchCinematicEmote(
                EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE,
                "Royal Inferno Ride",
                targetPetId
            )
            "EMOTE_TRANSFORM" -> {
                repository.dispatchPetCommand(PetCommandAction.SPECIAL_ACTION)
                ActionOutcome(true, "Playing signature transformation pose!")
            }
            "OPEN_EMOTES" -> {
                _openEmotesEvents.tryEmit(targetPetId)
                ActionOutcome(true, "Opening your emote menu.")
            }
            "OPEN_SETTINGS" -> {
                _navEvents.tryEmit(UiNavCommand.OpenSettings)
                ActionOutcome(true, "Opening Settings.")
            }
            "THEME_FIRE" -> {
                repository.setRingThemeOverride("FLAME")
                ActionOutcome(true, "Switched ring theme to Royal Fire.")
            }
            "THEME_ICE" -> {
                repository.setRingThemeOverride("FROST")
                ActionOutcome(true, "Switched ring theme to Frost Crystal.")
            }
            "THEME_FLOWER" -> {
                repository.setRingThemeOverride("FLORAL")
                ActionOutcome(true, "Switched ring theme to Floral Vine.")
            }
            else -> ActionOutcome(false, "Action \"${action.type}\" is not supported for this companion.")
        }
    }

    private fun dispatchCinematicEmote(emoteId: String, title: String, preferredPetId: Int): ActionOutcome {
        val sheruPetId = 8
        val sheruActive = (preferences.value.resolvedDisplayPetIds()
            ?: preferences.value.slots.filterNotNull()).contains(sheruPetId)
        val hasDirectEmote = EmoteRegistry.hasEmotes(preferredPetId)
        return when {
            hasDirectEmote -> {
                repository.dispatchEmote(emoteId, preferredPetId)
                ActionOutcome(true, "Playing $title!")
            }
            sheruActive && preferences.value.enabled && !preferences.value.petsHidden -> {
                repository.dispatchEmote(emoteId, sheruPetId)
                ActionOutcome(true, "Playing $title for Sheru Bhai!")
            }
            else -> {
                ActionOutcome(false, "$title is a Sheru Bhai cinematic emote. Add Sheru Bhai to your active screen first.")
            }
        }
    }

    private fun emitSpeech(text: String, language: String, petId: Int, brain: PetBrain?) {
        val localeTag = brain?.speechLocaleTag(language) ?: "en-US"
        val profile = brain?.voiceProfile(petId)
        _ttsSpeechEvents.tryEmit(
            TtsUtterance(
                id = System.nanoTime(),
                text = text,
                localeTag = localeTag,
                pitch = profile?.pitch ?: 1.0f,
                rate = profile?.rate ?: 1.0f
            )
        )
    }
}
