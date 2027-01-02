package com.petsonscreen.app.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import com.petsonscreen.app.ai.PetBrain
import com.petsonscreen.app.model.BuiltInPets
import com.petsonscreen.app.model.CommandEvent
import com.petsonscreen.app.model.ConversationTurn
import com.petsonscreen.app.model.EmoteTriggerEvent
import com.petsonscreen.app.model.PetAppPreferences
import com.petsonscreen.app.model.PetCommandAction
import com.petsonscreen.app.model.PetItem
import com.petsonscreen.app.model.PetScale
import com.petsonscreen.app.model.WorldInstanceConfig
import com.petsonscreen.app.model.WorldRegistry
import com.petsonscreen.app.sprites.PetSpriteCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

class PetPreferencesRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(readSnapshot())
    val state: StateFlow<PetAppPreferences> = _state.asStateFlow()

    private val _commandEvents = MutableStateFlow<CommandEvent?>(null)
    val commandEvents: StateFlow<CommandEvent?> = _commandEvents.asStateFlow()

    private val _emoteEvents = MutableStateFlow<EmoteTriggerEvent?>(null)
    val emoteEvents: StateFlow<EmoteTriggerEvent?> = _emoteEvents.asStateFlow()

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        _state.value = readSnapshot()
        if (key == KEY_CMD_SEQ) {
            val seq = prefs.getLong(KEY_CMD_SEQ, 0L)
            val cmdName = prefs.getString(KEY_CMD_ACTION, null)
            if (seq > 0L && cmdName != null) {
                runCatching { PetCommandAction.valueOf(cmdName) }.getOrNull()?.let { action ->
                    _commandEvents.value = CommandEvent(seq, action)
                }
            }
        }
        if (key == KEY_EMOTE_SEQ) {
            val emoteSeq = prefs.getLong(KEY_EMOTE_SEQ, 0L)
            val emoteId = prefs.getString(KEY_EMOTE_ID, null)
            val emotePetId = prefs.getInt(KEY_EMOTE_PET_ID, 8)
            if (emoteSeq > 0L && !emoteId.isNullOrBlank()) {
                _emoteEvents.value = EmoteTriggerEvent(emoteSeq, emoteId, emotePetId)
            }
        }
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun reload() {
        _state.value = readSnapshot()
    }

    private fun readSnapshot(): PetAppPreferences {
        val slots = parseSlots(prefs.getString(KEY_SLOTS, null))
        val imported = parseImported(prefs.getString(KEY_IMPORTED, null))
        val conversation = parseConversation(prefs.getString(KEY_CONVERSATION, null))
        val selectedDisplayPetIds = parseIntList(prefs.getString(KEY_SELECTED_DISPLAY_PETS, null))
        val worldInstances = parseWorldInstances(prefs.getString(KEY_WORLD_INSTANCES, null))
        return PetAppPreferences(
            onboarded = prefs.getBoolean(KEY_ONBOARDED, false),
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            petsHidden = prefs.getBoolean(KEY_PETS_HIDDEN, false),
            numberOnScreen = prefs.getInt(KEY_NUMBER_ON_SCREEN, 1).coerceIn(1, 9),
            size = if (prefs.contains(KEY_SIZE_MM)) {
                PetScale.clampMm(prefs.getFloat(KEY_SIZE_MM, PetScale.DEFAULT_SIZE_MM))
            } else {
                PetScale.DEFAULT_SIZE_MM
            },
            speed = prefs.getFloat(KEY_SPEED, 1.5f).coerceIn(1.0f, 5.0f),
            timeChange = prefs.getInt(KEY_TIME_CHANGE, 5).coerceIn(1, 60),
            slots = slots,
            imported = imported,
            conversation = conversation,
            surveyAnswer = prefs.getString(KEY_SURVEY_ANSWER, null),
            petBrainLanguage = prefs.getString(KEY_BRAIN_LANGUAGE, null)
                ?.takeIf { code -> PetBrain.SUPPORTED_LOCALES.any { it.code == code } }
                ?: PetBrain.defaultLanguageForDevice(),
            userName = prefs.getString(KEY_USER_NAME, "").orEmpty(),
            ringThemeOverride = prefs.getString(KEY_RING_THEME, "AUTO").orEmpty().ifBlank { "AUTO" },
            selectedDisplayPetIds = selectedDisplayPetIds,
            worldInstances = worldInstances,
            characterAudioMuted = prefs.getBoolean(KEY_CHAR_AUDIO_MUTED, false),
            characterAudioVolume = prefs.getFloat(KEY_CHAR_AUDIO_VOLUME, 0.85f).coerceIn(0f, 1f)
        )
    }

    fun completeOnboarding(surveyAnswer: String?, enablePets: Boolean = true) {
        prefs.edit()
            .putBoolean(KEY_ONBOARDED, true)
            .putBoolean(KEY_ENABLED, enablePets)
            .putBoolean(KEY_PETS_HIDDEN, false)
            .apply {
                if (surveyAnswer != null) putString(KEY_SURVEY_ANSWER, surveyAnswer)
            }
            .apply()
        reload()
    }

    fun setEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_ENABLED, enabled)
            .apply {
                if (enabled) putBoolean(KEY_PETS_HIDDEN, false)
            }
            .apply()
        reload()
    }

    fun setPetsHidden(hidden: Boolean) {
        prefs.edit().putBoolean(KEY_PETS_HIDDEN, hidden).apply()
        reload()
    }

    fun setNumberOnScreen(count: Int) {
        prefs.edit()
            .putInt(KEY_NUMBER_ON_SCREEN, count.coerceIn(1, 9))
            .remove(KEY_SELECTED_DISPLAY_PETS)
            .apply()
        reload()
    }

    fun toggleDisplayPet(petId: Int) {
        val currentSlots = _state.value.slots
        if (!currentSlots.contains(petId)) return
        val currentSelected = _state.value.selectedDisplayPetIds
            .filter { id -> currentSlots.contains(id) }
            .distinct()
        val updated = if (petId in currentSelected) {
            currentSelected - petId
        } else {
            currentSelected + petId
        }
        setSelectedDisplayPets(updated)
    }

    fun setSelectedDisplayPets(petIds: List<Int>) {
        val currentSlots = _state.value.slots
        val sanitized = petIds
            .filter { id -> currentSlots.contains(id) }
            .distinct()
        prefs.edit().apply {
            if (sanitized.isEmpty()) {
                remove(KEY_SELECTED_DISPLAY_PETS)
            } else {
                putString(KEY_SELECTED_DISPLAY_PETS, encodeIntList(sanitized))
            }
        }.apply()
        reload()
    }

    fun setSize(sizeMm: Float) {
        val clamped = PetScale.clampMm(sizeMm)
        prefs.edit().putFloat(KEY_SIZE_MM, clamped).apply()
        reload()
    }

    fun setSpeed(speed: Float) {
        val snapped = ((speed * 10f).toInt() / 10f).coerceIn(1.0f, 5.0f)
        prefs.edit().putFloat(KEY_SPEED, snapped).apply()
        reload()
    }

    fun setTimeChange(minutes: Int) {
        prefs.edit().putInt(KEY_TIME_CHANGE, minutes.coerceIn(1, 60)).apply()
        reload()
    }

    fun setCharacterAudioMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_CHAR_AUDIO_MUTED, muted).apply()
        reload()
    }

    fun setCharacterAudioVolume(volume: Float) {
        prefs.edit().putFloat(KEY_CHAR_AUDIO_VOLUME, volume.coerceIn(0f, 1f)).apply()
        reload()
    }

    fun setSlot(slotIndex: Int, petId: Int?) {
        if (slotIndex !in 0 until 9) return
        val current = _state.value.slots.toMutableList()
        current[slotIndex] = petId
        val prunedSelected = _state.value.selectedDisplayPetIds
            .filter { id -> current.contains(id) }
            .distinct()
        prefs.edit()
            .putString(KEY_SLOTS, encodeSlots(current))
            .apply {
                if (prunedSelected.isEmpty()) {
                    remove(KEY_SELECTED_DISPLAY_PETS)
                } else {
                    putString(KEY_SELECTED_DISPLAY_PETS, encodeIntList(prunedSelected))
                }
            }
            .apply()
        reload()
    }

    fun addToFirstEmptySlot(petId: Int): Boolean {
        val current = _state.value.slots.toMutableList()
        val emptyIdx = current.indexOfFirst { it == null }
        if (emptyIdx < 0) return false
        current[emptyIdx] = petId
        prefs.edit().putString(KEY_SLOTS, encodeSlots(current)).apply()
        reload()
        return true
    }

    fun removeFromAllSlots(petId: Int) {
        val current = _state.value.slots.map { if (it == petId) null else it }
        val prunedSelected = _state.value.selectedDisplayPetIds
            .filter { id -> id != petId && current.contains(id) }
            .distinct()
        prefs.edit()
            .putString(KEY_SLOTS, encodeSlots(current))
            .apply {
                if (prunedSelected.isEmpty()) {
                    remove(KEY_SELECTED_DISPLAY_PETS)
                } else {
                    putString(KEY_SELECTED_DISPLAY_PETS, encodeIntList(prunedSelected))
                }
            }
            .apply()
        reload()
    }

    fun addWorldComponent(
        componentId: String,
        variantIndex: Int? = null,
        scaleMultiplier: Float? = null
    ): WorldInstanceConfig? {
        val current = _state.value.worldInstances
        val created = WorldRegistry.createInstance(
            componentId = componentId,
            existing = current,
            preferredVariant = variantIndex,
            preferredScale = scaleMultiplier
        ) ?: return null
        val updated = current + created
        prefs.edit()
            .putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated))
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_PETS_HIDDEN, false)
            .apply()
        reload()
        return created
    }

    fun duplicateWorldInstance(
        instanceId: String,
        cycleVariantIfMulti: Boolean = false
    ): WorldInstanceConfig? {
        val current = _state.value.worldInstances
        val source = current.firstOrNull { it.instanceId == instanceId } ?: return null
        val duplicate = WorldRegistry.duplicateInstance(
            source = source,
            existing = current,
            cycleVariantIfMulti = cycleVariantIfMulti
        )
        val sourceIdx = current.indexOfFirst { it.instanceId == instanceId }
        val updated = current.toMutableList().apply {
            add(sourceIdx + 1, duplicate)
        }
        prefs.edit()
            .putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated))
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_PETS_HIDDEN, false)
            .apply()
        reload()
        return duplicate
    }

    fun setWorldInstanceVariant(instanceId: String, variantIndex: Int) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId) {
                changed = true
                item.copy(
                    variantIndex = WorldRegistry.normalizeVariant(item.componentId, variantIndex)
                )
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun setWorldInstanceHold(instanceId: String, isHeld: Boolean) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId && item.isHeld != isHeld) {
                changed = true
                item.copy(isHeld = isHeld)
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun setWorldInstanceStopped(instanceId: String, isStopped: Boolean) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId && item.isStopped != isStopped) {
                changed = true
                item.copy(isStopped = isStopped)
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun setWorldInstanceGrowth(instanceId: String, growthProgress: Float) {
        val clamped = growthProgress.coerceIn(WorldRegistry.TREE_INITIAL_GROWTH, 1.0f)
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId &&
                item.componentId == WorldRegistry.ID_TREES &&
                kotlin.math.abs(item.growthProgress - clamped) > 0.005f
            ) {
                changed = true
                item.copy(growthProgress = clamped)
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun resetWorldTreeGrowth(instanceId: String) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId && item.componentId == WorldRegistry.ID_TREES) {
                changed = true
                item.copy(
                    growthProgress = WorldRegistry.TREE_INITIAL_GROWTH,
                    isStopped = false,
                    growthResetSeq = item.growthResetSeq + 1L
                )
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun triggerWorldCharacterAction(instanceId: String) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId && item.componentId == WorldRegistry.ID_CHARACTERS) {
                changed = true
                item.copy(
                    isStopped = false,
                    actionTriggerSeq = item.actionTriggerSeq + 1L
                )
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun triggerWorldDragonCommand(instanceId: String, command: String) {
        val normalized = command.trim().uppercase()
        if (normalized.isEmpty()) return
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId && item.componentId == WorldRegistry.ID_DRAGONS) {
                changed = true
                item.copy(
                    isStopped = false,
                    dragonCommand = normalized,
                    dragonCommandSeq = item.dragonCommandSeq + 1L
                )
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun setWorldInstanceScale(instanceId: String, scaleMultiplier: Float) {
        val clamped = WorldRegistry.clampScale(scaleMultiplier)
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId && kotlin.math.abs(item.scaleMultiplier - clamped) > 0.005f) {
                changed = true
                item.copy(scaleMultiplier = clamped)
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun adjustWorldInstanceScale(instanceId: String, deltaMultiplier: Float) {
        val item = _state.value.worldInstances.firstOrNull { it.instanceId == instanceId } ?: return
        setWorldInstanceScale(instanceId, WorldRegistry.adjustScale(item.scaleMultiplier, deltaMultiplier))
    }

    fun adjustWorldComponentScale(componentId: String, deltaMultiplier: Float) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.componentId == componentId) {
                val nextScale = WorldRegistry.adjustScale(item.scaleMultiplier, deltaMultiplier)
                if (kotlin.math.abs(item.scaleMultiplier - nextScale) > 0.005f) {
                    changed = true
                    item.copy(scaleMultiplier = nextScale)
                } else {
                    item
                }
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun setWorldInstancePosition(instanceId: String, xFrac: Float, yFrac: Float) {
        val current = _state.value.worldInstances
        var changed = false
        val updated = current.map { item ->
            if (item.instanceId == instanceId) {
                changed = true
                item.copy(
                    xFrac = xFrac.coerceIn(0f, 1f),
                    yFrac = yFrac.coerceIn(0f, 1f)
                )
            } else {
                item
            }
        }
        if (!changed) return
        prefs.edit().putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated)).apply()
        reload()
    }

    fun removeWorldInstance(instanceId: String) {
        val updated = _state.value.worldInstances.filterNot { it.instanceId == instanceId }
        prefs.edit().apply {
            if (updated.isEmpty()) {
                remove(KEY_WORLD_INSTANCES)
            } else {
                putString(KEY_WORLD_INSTANCES, encodeWorldInstances(updated))
            }
        }.apply()
        reload()
    }

    fun clearWorldInstances() {
        prefs.edit().remove(KEY_WORLD_INSTANCES).apply()
        reload()
    }

    fun currentCommandSeq(): Long = prefs.getLong(KEY_CMD_SEQ, 0L)

    fun currentEmoteSeq(): Long = prefs.getLong(KEY_EMOTE_SEQ, 0L)

    fun dispatchPetCommand(action: PetCommandAction) {
        val seq = prefs.getLong(KEY_CMD_SEQ, 0L) + 1L
        prefs.edit()
            .putLong(KEY_CMD_SEQ, seq)
            .putString(KEY_CMD_ACTION, action.name)
            .apply()
        _commandEvents.value = CommandEvent(seq, action)
    }

    fun dispatchEmote(emoteId: String, targetPetId: Int = 8) {
        val seq = prefs.getLong(KEY_EMOTE_SEQ, 0L) + 1L
        prefs.edit()
            .putLong(KEY_EMOTE_SEQ, seq)
            .putString(KEY_EMOTE_ID, emoteId)
            .putInt(KEY_EMOTE_PET_ID, targetPetId)
            .apply()
        _emoteEvents.value = EmoteTriggerEvent(seq, emoteId, targetPetId)
    }

    fun appendConversation(userText: String, replyText: String) {
        val now = System.currentTimeMillis()
        val updated = (_state.value.conversation + listOf(
            ConversationTurn(id = now, isUser = true, text = userText, timestamp = now),
            ConversationTurn(id = now + 1, isUser = false, text = replyText, timestamp = now + 1)
        )).takeLast(20)
        prefs.edit().putString(KEY_CONVERSATION, encodeConversation(updated)).apply()
        reload()
    }

    fun clearConversation() {
        prefs.edit().remove(KEY_CONVERSATION).apply()
        reload()
    }

    fun setPetBrainLanguage(code: String) {
        val valid = if (PetBrain.SUPPORTED_LOCALES.any { it.code == code }) code else "en"
        prefs.edit().putString(KEY_BRAIN_LANGUAGE, valid).apply()
        reload()
    }

    fun setUserName(name: String) {
        prefs.edit().putString(KEY_USER_NAME, name.trim().take(40)).apply()
        reload()
    }

    fun setRingThemeOverride(theme: String) {
        val normalized = when (theme.uppercase()) {
            "FLAME", "FIRE" -> "FLAME"
            "FROST", "ICE" -> "FROST"
            "FLORAL", "FLOWER" -> "FLORAL"
            else -> "AUTO"
        }
        prefs.edit().putString(KEY_RING_THEME, normalized).apply()
        reload()
    }

    suspend fun importShimejiZip(uri: Uri): Result<PetItem> = withContext(Dispatchers.IO) {
        runCatching {
            val currentImported = _state.value.imported
            val nextId = (currentImported.maxOfOrNull { it.id } ?: 1000) + 1
            val rawName = resolveDisplayName(uri)
                ?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?.replace('-', ' ')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.uppercase() }
                ?: "Custom Pet #$nextId"

            val targetDir = File(appContext.filesDir, "pets/data_$nextId")
            if (targetDir.exists()) targetDir.deleteRecursively()
            targetDir.mkdirs()

            val extractedFrames = mutableMapOf<Int, ByteArray>()
            var firstFallbackPng: ByteArray? = null

            appContext.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(input).use { zis ->
                    var entry = zis.nextEntry
                    val buffer = ByteArray(8192)
                    while (entry != null) {
                        if (!entry.isDirectory) {
                            val fileName = entry.name.substringAfterLast('/').substringAfterLast('\\')
                            val normalized = fileName.lowercase()
                                .replace(" ", "")
                                .replace("_", "")
                            if (normalized.endsWith(".png")) {
                                val out = ByteArrayOutputStream()
                                var read: Int
                                while (zis.read(buffer).also { read = it } != -1) {
                                    out.write(buffer, 0, read)
                                }
                                val bytes = out.toByteArray()
                                if (bytes.isNotEmpty()) {
                                    if (firstFallbackPng == null) firstFallbackPng = bytes
                                    val match = SHIME_REGEX.matchEntire(normalized)
                                    if (match != null) {
                                        val frameNum = match.groupValues[1].toIntOrNull()
                                        if (frameNum != null && frameNum in 1..46) {
                                            extractedFrames[frameNum] = bytes
                                        }
                                    }
                                }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            } ?: throw IllegalStateException("Could not open selected ZIP file.")

            val baseFrame = extractedFrames[1] ?: firstFallbackPng
                ?: throw IllegalStateException("No shime1.png–shime46.png frames found in the ZIP archive.")

            for (frameNum in 1..46) {
                val data = extractedFrames[frameNum] ?: baseFrame
                FileOutputStream(File(targetDir, "shime$frameNum.png")).use { fos ->
                    fos.write(data)
                }
            }

            val newPet = PetItem(
                id = nextId,
                name = rawName,
                category = "My Pets",
                isBuiltIn = false
            )
            val updatedList = currentImported + newPet
            prefs.edit().putString(KEY_IMPORTED, encodeImported(updatedList)).apply()
            PetSpriteCache.clearPet(nextId)
            withContext(Dispatchers.Main) { reload() }
            newPet
        }
    }

    fun deleteImportedPet(petId: Int) {
        if (petId < 1001) return
        val updatedImported = _state.value.imported.filterNot { it.id == petId }
        val updatedSlots = _state.value.slots.map { if (it == petId) null else it }
        val prunedSelected = _state.value.selectedDisplayPetIds
            .filter { id -> id != petId && updatedSlots.contains(id) }
            .distinct()
        prefs.edit()
            .putString(KEY_IMPORTED, encodeImported(updatedImported))
            .putString(KEY_SLOTS, encodeSlots(updatedSlots))
            .apply {
                if (prunedSelected.isEmpty()) {
                    remove(KEY_SELECTED_DISPLAY_PETS)
                } else {
                    putString(KEY_SELECTED_DISPLAY_PETS, encodeIntList(prunedSelected))
                }
            }
            .apply()
        File(appContext.filesDir, "pets/data_$petId").deleteRecursively()
        PetSpriteCache.clearPet(petId)
        reload()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }

    private fun parseSlots(raw: String?): List<Int?> {
        if (raw.isNullOrBlank()) return DEFAULT_SLOTS
        return runCatching {
            val arr = JSONArray(raw)
            List(9) { i ->
                if (i < arr.length() && !arr.isNull(i)) arr.getInt(i) else null
            }
        }.getOrDefault(DEFAULT_SLOTS)
    }

    private fun encodeSlots(slots: List<Int?>): String {
        val arr = JSONArray()
        for (i in 0 until 9) {
            val v = slots.getOrNull(i)
            if (v == null) arr.put(JSONObject.NULL) else arr.put(v)
        }
        return arr.toString()
    }

    private fun parseIntList(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct()
    }

    private fun encodeIntList(items: List<Int>): String = items.distinct().joinToString(",")

    private fun parseImported(raw: String?): List<PetItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        PetItem(
                            id = obj.getInt("id"),
                            name = obj.getString("name"),
                            category = obj.optString("category", "My Pets"),
                            isBuiltIn = false
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeImported(items: List<PetItem>): String {
        val arr = JSONArray()
        items.forEach { pet ->
            arr.put(JSONObject().apply {
                put("id", pet.id)
                put("name", pet.name)
                put("category", pet.category)
            })
        }
        return arr.toString()
    }

    private fun parseConversation(raw: String?): List<ConversationTurn> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        ConversationTurn(
                            id = obj.getLong("id"),
                            isUser = obj.getBoolean("isUser"),
                            text = obj.getString("text"),
                            timestamp = obj.getLong("timestamp")
                        )
                    )
                }
            }.takeLast(20)
        }.getOrDefault(emptyList())
    }

    private fun encodeConversation(turns: List<ConversationTurn>): String {
        val arr = JSONArray()
        turns.takeLast(20).forEach { turn ->
            arr.put(JSONObject().apply {
                put("id", turn.id)
                put("isUser", turn.isUser)
                put("text", turn.text)
                put("timestamp", turn.timestamp)
            })
        }
        return arr.toString()
    }

    private fun parseWorldInstances(raw: String?): List<WorldInstanceConfig> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val compId = obj.optString("componentId", "")
                    if (WorldRegistry.findComponent(compId) != null) {
                        val variant = obj.optInt("variantIndex", 0)
                        val defaultGrowth = if (compId == WorldRegistry.ID_TREES) {
                            WorldRegistry.TREE_INITIAL_GROWTH.toDouble()
                        } else {
                            1.0
                        }
                        val minGrowth = if (compId == WorldRegistry.ID_TREES) {
                            WorldRegistry.TREE_INITIAL_GROWTH
                        } else {
                            1.0f
                        }
                        add(
                            WorldInstanceConfig(
                                instanceId = obj.optString("instanceId")
                                    .ifBlank { java.util.UUID.randomUUID().toString() },
                                componentId = compId,
                                variantIndex = WorldRegistry.normalizeVariant(compId, variant),
                                scaleMultiplier = WorldRegistry.clampScale(
                                    obj.optDouble("scaleMultiplier", 1.0).toFloat()
                                ),
                                xFrac = obj.optDouble("xFrac", -1.0).toFloat(),
                                yFrac = obj.optDouble("yFrac", -1.0).toFloat(),
                                isHeld = obj.optBoolean("isHeld", false),
                                isStopped = obj.optBoolean("isStopped", false),
                                growthProgress = obj.optDouble("growthProgress", defaultGrowth)
                                    .toFloat()
                                    .coerceIn(minGrowth, 1.0f),
                                growthResetSeq = obj.optLong("growthResetSeq", 0L),
                                actionTriggerSeq = obj.optLong("actionTriggerSeq", 0L),
                                dragonCommand = obj.optString("dragonCommand", ""),
                                dragonCommandSeq = obj.optLong("dragonCommandSeq", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeWorldInstances(items: List<WorldInstanceConfig>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("instanceId", item.instanceId)
                put("componentId", item.componentId)
                put("variantIndex", item.variantIndex)
                put("scaleMultiplier", item.scaleMultiplier.toDouble())
                put("xFrac", item.xFrac.toDouble())
                put("yFrac", item.yFrac.toDouble())
                put("isHeld", item.isHeld)
                put("isStopped", item.isStopped)
                put("growthProgress", item.growthProgress.toDouble())
                put("growthResetSeq", item.growthResetSeq)
                put("actionTriggerSeq", item.actionTriggerSeq)
                put("dragonCommand", item.dragonCommand)
                put("dragonCommandSeq", item.dragonCommandSeq)
            })
        }
        return arr.toString()
    }

    companion object {
        private const val PREFS_NAME = "pets_on_screen_prefs"
        private const val KEY_ONBOARDED = "onboarded"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_PETS_HIDDEN = "pets_hidden"
        private const val KEY_NUMBER_ON_SCREEN = "number_on_screen"
        private const val KEY_SIZE_MM = "size_mm"
        private const val KEY_SPEED = "speed"
        private const val KEY_TIME_CHANGE = "time_change"
        private const val KEY_SLOTS = "slots"
        private const val KEY_IMPORTED = "imported"
        private const val KEY_CONVERSATION = "conversation"
        private const val KEY_SURVEY_ANSWER = "survey_answer"
        private const val KEY_CMD_SEQ = "cmd_seq"
        private const val KEY_CMD_ACTION = "cmd_action"
        private const val KEY_EMOTE_SEQ = "emote_seq"
        private const val KEY_EMOTE_ID = "emote_id"
        private const val KEY_EMOTE_PET_ID = "emote_pet_id"
        private const val KEY_BRAIN_LANGUAGE = "petbrain_language"
        private const val KEY_USER_NAME = "petbrain_user_name"
        private const val KEY_RING_THEME = "ring_theme_override"
        private const val KEY_SELECTED_DISPLAY_PETS = "selected_display_pets"
        private const val KEY_WORLD_INSTANCES = "world_instances"
        private const val KEY_CHAR_AUDIO_MUTED = "char_audio_muted"
        private const val KEY_CHAR_AUDIO_VOLUME = "char_audio_volume"

        private val DEFAULT_SLOTS = listOf(1, 3, 5, null, null, null, null, null, null)
        private val SHIME_REGEX = Regex("shime(\\d{1,2})\\.png")

        @Volatile
        private var instance: PetPreferencesRepository? = null

        fun getInstance(context: Context): PetPreferencesRepository {
            return instance ?: synchronized(this) {
                instance ?: PetPreferencesRepository(context).also { instance = it }
            }
        }
    }
}
