package com.petsonscreen.app.service

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.petsonscreen.app.MainActivity
import com.petsonscreen.app.ai.PetBrain
import com.petsonscreen.app.ai.PetBrainAction
import com.petsonscreen.app.ai.PetChat
import com.petsonscreen.app.data.PetPreferencesRepository
import com.petsonscreen.app.emote.EmoteRegistry
import com.petsonscreen.app.model.PetCommandAction
import com.petsonscreen.app.ui.components.ActionRingTheme
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.EditorialSerifFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Translucent foreground Activity launched when the user taps Speak on a floating
 * home-screen companion. Running SpeechRecognizer in a real foreground Activity gives
 * reliable Android microphone access with a visible mic indicator and avoids background
 * service cutoffs on Android 11–16+.
 */
class OverlayVoiceActivity : ComponentActivity() {

    private var ttsEngine: TextToSpeech? = null
    private var ttsReady = false
    private var pendingTtsText: Triple<String, String, Int>? = null
    private val petChat = PetChat()
    @Volatile
    private var petBrain: PetBrain? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val petId = intent.getIntExtra(EXTRA_PET_ID, 8)
        val repository = PetPreferencesRepository.getInstance(applicationContext)
        val prefs = repository.state.value
        val petName = intent.getStringExtra(EXTRA_PET_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: prefs.findPet(petId)?.name
            ?: "Sheru Bhai"
        val language = intent.getStringExtra(EXTRA_LANGUAGE)
            ?.takeIf { it.isNotBlank() }
            ?: prefs.petBrainLanguage
        val primaryLocaleTag = intent.getStringExtra(EXTRA_LOCALE_TAG)
            ?.takeIf { it.isNotBlank() }
            ?: PetBrain.SUPPORTED_LOCALES.firstOrNull { it.code == language }?.bcp47
            ?: "en-US"
        val themeOverride = intent.getStringExtra(EXTRA_THEME_OVERRIDE) ?: prefs.ringThemeOverride

        ttsEngine = runCatching {
            TextToSpeech(applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    pendingTtsText?.let { (text, locale, id) ->
                        pendingTtsText = null
                        speakNow(text, locale, id)
                    }
                }
            }
        }.getOrNull()

        setContent {
            OverlayVoiceScreen(
                petId = petId,
                petName = petName,
                language = language,
                primaryLocaleTag = primaryLocaleTag,
                themeOverride = themeOverride,
                petChat = petChat,
                loadBrain = {
                    petBrain ?: withContext(Dispatchers.Default) {
                        runCatching { PetBrain(applicationContext) }.getOrNull().also {
                            petBrain = it
                        }
                    }
                },
                onStopTts = { runCatching { ttsEngine?.stop() } },
                onSpeakReply = { text, localeTag -> speakReply(text, localeTag, petId) },
                onExecuteShortcut = { raw -> handleHostShortcut(repository, raw) },
                onExecuteBrainAction = { actionIntent, action ->
                    executeBrainAction(repository, petId, actionIntent, action)
                },
                onRecordConversation = { user, reply ->
                    repository.appendConversation(user, reply)
                },
                onClose = { finish() }
            )
        }
    }

    private fun speakReply(text: String, localeTag: String, petId: Int) {
        if (text.isBlank()) return
        if (ttsReady && ttsEngine != null) {
            speakNow(text, localeTag, petId)
        } else {
            pendingTtsText = Triple(text, localeTag, petId)
        }
    }

    private fun speakNow(text: String, localeTag: String, petId: Int) {
        val engine = ttsEngine ?: return
        runCatching {
            val locale = Locale.forLanguageTag(localeTag)
            val result = engine.setLanguage(locale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.US
            }
            val profile = petBrain?.voiceProfile(petId)
            engine.setPitch(profile?.pitch ?: 1.0f)
            engine.setSpeechRate(profile?.rate ?: 1.0f)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "overlay_voice_${System.nanoTime()}")
        }
    }

    private fun handleHostShortcut(repository: PetPreferencesRepository, rawText: String): String? {
        val norm = rawText.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        fun openTab(tab: String, label: String): String {
            startActivity(Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_TARGET_TAB, tab)
            })
            return label
        }
        return when (norm) {
            "home", "open home", "go home", "go to home" ->
                openTab(MainActivity.TAB_HOME, "Opening Home roster.")
            "collection", "open collection", "go to collection", "show collection" ->
                openTab(MainActivity.TAB_COLLECTION, "Opening Companion Collection.")
            "assistant", "open assistant", "life assistant", "open life assistant",
            "calendar", "open calendar", "alarm", "alarms", "open alarm", "open alarms",
            "medicine", "open medicine", "tasks", "open tasks" ->
                openTab(MainActivity.TAB_ASSISTANT, "Opening Life Assistant.")
            "settings", "open settings", "go to settings", "open pet settings" ->
                openTab(MainActivity.TAB_SETTINGS, "Opening Settings!")
            "show", "show pets" -> {
                repository.setPetsHidden(false)
                PetOverlayService.syncServiceState(applicationContext, repository.state.value)
                "Your companions are back on screen."
            }
            "hide", "hide pets" -> {
                repository.setPetsHidden(true)
                PetOverlayService.syncServiceState(applicationContext, repository.state.value)
                "Companions tucked away out of sight."
            }
            else -> null
        }
    }

    private fun executeBrainAction(
        repository: PetPreferencesRepository,
        petId: Int,
        intent: String,
        action: PetBrainAction
    ): String {
        return when (intent) {
            "STOP" -> {
                repository.dispatchPetCommand(PetCommandAction.HOLD)
                "Stopped. Say resume to move again."
            }
            "DISABLE_OVERLAY" -> {
                repository.dispatchPetCommand(PetCommandAction.STOP)
                repository.setEnabled(false)
                PetOverlayService.syncServiceState(applicationContext, repository.state.value)
                "Stopping now. See you soon!"
            }
            "HOLD" -> {
                repository.dispatchPetCommand(PetCommandAction.HOLD)
                "Holding right here! Drag me anywhere."
            }
            "RESUME" -> {
                if (repository.state.value.petsHidden) {
                    repository.setPetsHidden(false)
                    PetOverlayService.syncServiceState(applicationContext, repository.state.value)
                }
                repository.dispatchPetCommand(PetCommandAction.RESUME)
                "Moving again!"
            }
            "DANCE" -> {
                repository.dispatchPetCommand(PetCommandAction.DANCE)
                "Dancing now!"
            }
            "WALK" -> {
                repository.dispatchPetCommand(PetCommandAction.WALK)
                "Walking across your screen!"
            }
            "MOVE_LEFT" -> {
                repository.dispatchPetCommand(PetCommandAction.MOVE_LEFT)
                "Moving left!"
            }
            "MOVE_RIGHT" -> {
                repository.dispatchPetCommand(PetCommandAction.MOVE_RIGHT)
                "Moving right!"
            }
            "JUMP" -> {
                repository.dispatchPetCommand(PetCommandAction.JUMP)
                "Jumping high!"
            }
            "SIT" -> {
                repository.dispatchPetCommand(PetCommandAction.SIT)
                "Sitting down to relax."
            }
            "SLEEP" -> {
                repository.dispatchPetCommand(PetCommandAction.SLEEP)
                "Taking a nap."
            }
            "WAKE" -> {
                repository.dispatchPetCommand(PetCommandAction.WAKE)
                "Awake and ready!"
            }
            "EMOTE_CAR" -> {
                if (EmoteRegistry.hasEmotes(petId)) {
                    repository.dispatchEmote(EmoteRegistry.EMOTE_ROYAL_SUPERCAR_SHOWER, petId)
                    "Launching Supercar Flower Shower!"
                } else {
                    "Supercar Shower is a Sheru Bhai emote."
                }
            }
            "EMOTE_HELICOPTER" -> {
                if (EmoteRegistry.hasEmotes(petId)) {
                    repository.dispatchEmote(EmoteRegistry.EMOTE_BILLIONAIRES_COMMAND, petId)
                    "Executing Billionaire's Command!"
                } else {
                    "Billionaire's Command is a Sheru Bhai emote."
                }
            }
            "EMOTE_HORSE" -> {
                if (EmoteRegistry.hasEmotes(petId)) {
                    repository.dispatchEmote(EmoteRegistry.EMOTE_ROYAL_INFERNO_RIDE, petId)
                    "Summoning Royal Inferno Stallion!"
                } else {
                    "Royal Inferno Ride is a Sheru Bhai emote."
                }
            }
            "EMOTE_TRANSFORM" -> {
                repository.dispatchPetCommand(PetCommandAction.SPECIAL_ACTION)
                "Showing my special transformation move!"
            }
            "OPEN_EMOTES" -> {
                "Tap your pet and choose Emote to pick one."
            }
            "OPEN_SETTINGS" -> {
                startActivity(Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_TARGET_TAB, MainActivity.TAB_SETTINGS)
                })
                "Opening Settings!"
            }
            "THEME_FIRE" -> {
                repository.setRingThemeOverride("FLAME")
                "Switched ring theme to Royal Fire!"
            }
            "THEME_ICE" -> {
                repository.setRingThemeOverride("FROST")
                "Switched ring theme to Frost Crystal!"
            }
            "THEME_FLOWER" -> {
                repository.setRingThemeOverride("FLORAL")
                "Switched ring theme to Floral Vine!"
            }
            else -> "Action \"${action.type}\" is not supported here."
        }
    }

    override fun onDestroy() {
        runCatching {
            ttsEngine?.stop()
            ttsEngine?.shutdown()
        }
        ttsEngine = null
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_PET_ID = "extra_pet_id"
        private const val EXTRA_PET_NAME = "extra_pet_name"
        private const val EXTRA_LANGUAGE = "extra_language"
        private const val EXTRA_LOCALE_TAG = "extra_locale_tag"
        private const val EXTRA_THEME_OVERRIDE = "extra_theme_override"

        fun createIntent(
            context: Context,
            petId: Int,
            petName: String,
            language: String,
            localeTag: String,
            themeOverride: String
        ): Intent {
            return Intent(context, OverlayVoiceActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_PET_ID, petId)
                putExtra(EXTRA_PET_NAME, petName)
                putExtra(EXTRA_LANGUAGE, language)
                putExtra(EXTRA_LOCALE_TAG, localeTag)
                putExtra(EXTRA_THEME_OVERRIDE, themeOverride)
            }
        }
    }
}

private data class PendingOverlayAction(
    val intent: String,
    val action: PetBrainAction,
    val spoken: String
)

@Composable
private fun OverlayVoiceScreen(
    petId: Int,
    petName: String,
    language: String,
    primaryLocaleTag: String,
    themeOverride: String,
    petChat: PetChat,
    loadBrain: suspend () -> PetBrain?,
    onStopTts: () -> Unit,
    onSpeakReply: (text: String, localeTag: String) -> Unit,
    onExecuteShortcut: (String) -> String?,
    onExecuteBrainAction: (intent: String, action: PetBrainAction) -> String,
    onRecordConversation: (user: String, reply: String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val theme = remember(petId, themeOverride) { ActionRingTheme.forPet(petId, themeOverride) }
    val borderColor = Color(theme.medallionBorderColor)
    val deviceLocaleTag = remember {
        Locale.getDefault().toLanguageTag().takeIf { it.isNotBlank() } ?: "en-US"
    }
    val fallbackLocaleTag = remember(primaryLocaleTag, deviceLocaleTag) {
        if (!deviceLocaleTag.equals(primaryLocaleTag, ignoreCase = true)) deviceLocaleTag else "en-US"
    }

    var isListening by remember { mutableStateOf(false) }
    var isThinking by remember { mutableStateOf(false) }
    var activeLocaleTag by remember { mutableStateOf(primaryLocaleTag) }
    var heardText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Tap mic and talk to $petName") }
    var replyText by remember { mutableStateOf<String?>(null) }
    var typedText by remember { mutableStateOf("") }
    var pendingAction by remember { mutableStateOf<PendingOverlayAction?>(null) }
    var sessionCounter by remember { mutableIntStateOf(0) }
    var latestPartial by remember { mutableStateOf("") }

    var speechRecognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun releaseRecognizer() {
        val current = speechRecognizer
        speechRecognizer = null
        runCatching { current?.cancel() }
        runCatching { current?.destroy() }
    }

    fun submitCommand(transcripts: List<String>, localeForReply: String = activeLocaleTag) {
        val cleaned = transcripts.map { it.trim() }.filter { it.isNotBlank() }
        val spoken = cleaned.firstOrNull().orEmpty()
        if (spoken.isBlank()) {
            isListening = false
            statusText = "Didn't catch any words. Tap mic or type below."
            return
        }
        releaseRecognizer()
        isListening = false
        isThinking = true
        pendingAction = null
        heardText = spoken
        statusText = "Thinking..."

        val shortcutReply = onExecuteShortcut(spoken)
        if (shortcutReply != null) {
            isThinking = false
            replyText = shortcutReply
            statusText = "Tap mic to ask something else"
            onRecordConversation(spoken, shortcutReply)
            onSpeakReply(shortcutReply, localeForReply)
            return
        }

        scope.launch {
            val brain = loadBrain()
            if (brain == null) {
                isThinking = false
                statusText = "Companion AI is still loading. Try again."
                return@launch
            }
            val userName = PetPreferencesRepository.getInstance(context.applicationContext)
                .state.value.userName.ifBlank { null }
            val turn = withContext(Dispatchers.Default) {
                petChat.respond(
                    brain = brain,
                    petId = petId,
                    transcripts = cleaned,
                    petName = petName,
                    userName = userName,
                    language = language
                )
            }
            isThinking = false
            val requestedAction = turn.action
            if (requestedAction != null && turn.requiresConfirmation) {
                pendingAction = PendingOverlayAction(turn.intent, requestedAction, spoken)
                replyText = turn.reply
                statusText = "Confirm action below"
                onSpeakReply(turn.reply, localeForReply)
            } else {
                val finalReply = if (requestedAction != null) {
                    onExecuteBrainAction(turn.intent, requestedAction)
                    turn.reply
                } else {
                    turn.reply
                }
                replyText = finalReply
                statusText = "Tap mic to keep talking"
                onRecordConversation(spoken, finalReply)
                onSpeakReply(finalReply, localeForReply)
            }
        }
    }

    val systemVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isListening = false
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                .orEmpty()
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(5)
            if (matches.isNotEmpty()) {
                submitCommand(matches, activeLocaleTag)
            } else {
                statusText = "Didn't catch that. Tap mic to try again."
            }
        } else {
            statusText = "Tap mic to speak or type below."
        }
    }

    fun launchSystemVoicePrompt() {
        releaseRecognizer()
        onStopTts()
        pendingAction = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, primaryLocaleTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, primaryLocaleTag)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to $petName")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        }
        runCatching {
            isListening = true
            statusText = "Listening..."
            systemVoiceLauncher.launch(intent)
        }.onFailure {
            isListening = false
            statusText = "System voice prompt unavailable. Type below."
        }
    }

    fun startForegroundListening(localeToUse: String, allowFallback: Boolean) {
        releaseRecognizer()
        onStopTts()
        pendingAction = null
        replyText = null
        latestPartial = ""
        heardText = ""
        activeLocaleTag = localeToUse
        val sessionId = ++sessionCounter

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            statusText = "Inline speech unavailable. Tap System Mic or type below."
            isListening = false
            return
        }

        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (recognizer == null) {
            launchSystemVoicePrompt()
            return
        }
        speechRecognizer = recognizer
        isListening = true
        statusText = "Listening ($localeToUse)... Speak now"

        fun isCurrent() = sessionId == sessionCounter && isListening

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (isCurrent()) statusText = "Listening ($localeToUse)... Speak now"
            }

            override fun onBeginningOfSpeech() {
                if (isCurrent()) statusText = "Hearing you..."
            }

            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                if (sessionId == sessionCounter) {
                    statusText = "Processing speech..."
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (sessionId != sessionCounter) return
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull { it.isNotBlank() }
                    ?.trim()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    latestPartial = partial
                    heardText = partial
                }
            }

            override fun onError(error: Int) {
                if (sessionId != sessionCounter) return
                if (allowFallback &&
                    (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == SpeechRecognizer.ERROR_NETWORK) &&
                    !fallbackLocaleTag.equals(localeToUse, ignoreCase = true)
                ) {
                    statusText = "Switching mic to $fallbackLocaleTag..."
                    scope.launch {
                        delay(200L)
                        if (sessionId == sessionCounter) {
                            startForegroundListening(fallbackLocaleTag, allowFallback = false)
                        }
                    }
                    return
                }
                if (latestPartial.isNotBlank() &&
                    (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                        error == SpeechRecognizer.ERROR_CLIENT)
                ) {
                    submitCommand(listOf(latestPartial), localeToUse)
                    return
                }
                isListening = false
                releaseRecognizer()
                statusText = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap mic or System Mic."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech heard. Tap mic to speak."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic is busy. Wait a moment and tap mic."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Allow Microphone permission to listen."
                    SpeechRecognizer.ERROR_AUDIO -> "Mic audio issue. Try System Mic or type below."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Voice needs network or an offline pack."
                    else -> "Couldn't hear clearly. Tap mic or System Mic."
                }
            }

            override fun onResults(results: Bundle?) {
                if (sessionId != sessionCounter) return
                val alternatives = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    .orEmpty()
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .take(5)
                val finalList = alternatives.ifEmpty {
                    if (latestPartial.isNotBlank()) listOf(latestPartial) else emptyList()
                }
                submitCommand(finalList, localeToUse)
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeToUse)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeToUse)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            releaseRecognizer()
            isListening = false
            launchSystemVoicePrompt()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startForegroundListening(primaryLocaleTag, allowFallback = true)
        } else {
            statusText = "Microphone permission needed for voice chat."
        }
    }

    fun triggerMicToggle() {
        if (isListening) {
            releaseRecognizer()
            isListening = false
            statusText = "Stopped listening. Tap mic to speak again."
            return
        }
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            startForegroundListening(primaryLocaleTag, allowFallback = true)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose { releaseRecognizer() }
    }

    LaunchedEffect(Unit) {
        delay(220L)
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            startForegroundListening(primaryLocaleTag, allowFallback = true)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "overlay_mic_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "overlay_mic_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.25f))
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    releaseRecognizer()
                    onClose()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xF512141B),
            tonalElevation = 10.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .border(1.5.dp, borderColor, RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("overlay_voice_card")
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Speak to $petName",
                        color = Color.White,
                        fontFamily = EditorialSerifFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    IconButton(
                        onClick = {
                            releaseRecognizer()
                            onClose()
                        },
                        modifier = Modifier.testTag("overlay_voice_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close speak",
                            tint = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                // Visible pulsing mic button circle matching in-app Speak experience
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .scale(if (isListening) pulseScale else 1f)
                        .clip(CircleShape)
                        .background(if (isListening) Color(theme.accentColor) else Color(theme.medallionCoreColor))
                        .border(2.dp, borderColor, CircleShape)
                        .clickable { triggerMicToggle() }
                        .testTag("overlay_voice_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Tap to speak",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                if (heardText.isNotBlank()) {
                    Text(
                        text = "You: \"$heardText\"",
                        color = Color.White.copy(alpha = 0.9f),
                        fontFamily = CleanSansFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }

                Text(
                    text = statusText,
                    color = Color(theme.textColor),
                    fontFamily = CleanSansFamily,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                TextButton(
                    onClick = {
                        val hasMic = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            launchSystemVoicePrompt()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier.testTag("overlay_voice_system_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.RecordVoiceOver,
                        contentDescription = null,
                        tint = borderColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Use System Mic",
                        color = borderColor,
                        fontFamily = CleanSansFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (!replyText.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(theme.medallionCoreColor).copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, borderColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = replyText.orEmpty(),
                            color = Color.White,
                            fontFamily = CleanSansFamily,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                pendingAction?.let { pending ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                pendingAction = null
                                replyText = "Okay, cancelled."
                                statusText = "Tap mic to speak again"
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("overlay_voice_cancel_action")
                        ) {
                            Text("Cancel", fontFamily = CleanSansFamily, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                val outcome = onExecuteBrainAction(pending.intent, pending.action)
                                pendingAction = null
                                replyText = outcome
                                statusText = "Done!"
                                onRecordConversation(pending.spoken, outcome)
                                onSpeakReply(outcome, activeLocaleTag)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = borderColor,
                                contentColor = Color(0xFF12141B)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("overlay_voice_confirm_action")
                        ) {
                            Text("Confirm", fontFamily = CleanSansFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                OutlinedTextField(
                    value = typedText,
                    onValueChange = { typedText = it },
                    placeholder = {
                        Text(
                            text = "Or type a message...",
                            color = Color.White.copy(alpha = 0.55f),
                            fontFamily = CleanSansFamily,
                            fontSize = 13.sp
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = borderColor,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.28f),
                        cursorColor = borderColor
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (typedText.isNotBlank() && !isThinking) {
                                val toSend = typedText
                                typedText = ""
                                submitCommand(listOf(toSend), primaryLocaleTag)
                            }
                        }
                    ),
                    trailingIcon = {
                        IconButton(
                            enabled = typedText.isNotBlank() && !isThinking,
                            onClick = {
                                if (typedText.isNotBlank()) {
                                    val toSend = typedText
                                    typedText = ""
                                    submitCommand(listOf(toSend), primaryLocaleTag)
                                }
                            },
                            modifier = Modifier.testTag("overlay_voice_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = if (typedText.isNotBlank()) borderColor else Color.White.copy(alpha = 0.35f)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("overlay_voice_text_input")
                )
            }
        }
    }
}
