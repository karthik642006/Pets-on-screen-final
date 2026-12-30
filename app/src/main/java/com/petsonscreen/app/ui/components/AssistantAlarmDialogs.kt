package com.petsonscreen.app.ui.components

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.petsonscreen.app.data.AlarmSoundStorage
import com.petsonscreen.app.model.AlarmReminderItem
import com.petsonscreen.app.model.AlarmSoundTrimHelper
import com.petsonscreen.app.model.AlarmTimeHelper
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.TabularNumberStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.Locale

@Composable
fun RealTimeCalendarDialog(
    now: LocalDateTime,
    is24Hour: Boolean,
    onToggle24Hour: () -> Unit,
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    alarms: List<AlarmReminderItem>,
    onChangeMonth: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onSetAlarmForDate: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = PetColors.CanvasBackground,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(24.dp))
                .testTag("real_time_calendar_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.assistant_realtime_calendar_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = PetColors.ObsidianInk,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PetColors.CardSurface,
                        border = BorderStroke(1.dp, PetColors.HairlineBorder)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("calendar_dialog_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.assistant_close_action),
                                tint = PetColors.ObsidianInk
                            )
                        }
                    }
                }

                RealTimeClockCard(
                    now = now,
                    is24Hour = is24Hour,
                    onToggle24Hour = onToggle24Hour,
                    onSetAlarmClick = {
                        onDismiss()
                        onSetAlarmForDate(selectedDate)
                    }
                )

                AssistantCalendarCard(
                    displayedMonth = displayedMonth,
                    selectedDate = selectedDate,
                    today = now.toLocalDate(),
                    alarms = alarms,
                    onChangeMonth = onChangeMonth,
                    onSelectDate = onSelectDate,
                    onSetAlarmForDate = { date ->
                        onDismiss()
                        onSetAlarmForDate(date)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RealTimeAlarmPickerDialog(
    initialDate: LocalDate,
    is24Hour: Boolean,
    now: LocalDateTime,
    onDismiss: () -> Unit,
    onSave: (AlarmReminderItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val defaultTime = remember { now.toLocalTime().plusMinutes(5) }
    var title by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var recurring by remember { mutableStateOf(false) }
    var vibration by remember { mutableStateOf(true) }

    // Custom sound state: PRESET | AUDIO | TTS
    var soundType by remember { mutableStateOf(AlarmReminderItem.SOUND_TYPE_PRESET) }
    var selectedPreset by remember { mutableStateOf("Chime") }
    var customSoundPath by remember { mutableStateOf("") }
    var customSoundName by remember { mutableStateOf("") }
    var customSoundText by remember { mutableStateOf("") }
    var customSoundDurationMs by remember { mutableLongStateOf(0L) }
    var customSoundStartMs by remember { mutableLongStateOf(0L) }
    var customSoundEndMs by remember { mutableLongStateOf(0L) }
    var isCopyingAudio by remember { mutableStateOf(false) }
    var isExtractingVideo by remember { mutableStateOf(false) }
    var audioError by remember { mutableStateOf<String?>(null) }

    var useClockDial by remember { mutableStateOf(true) }
    var showDatePicker by remember { mutableStateOf(false) }
    var includeSeconds by remember { mutableStateOf(false) }
    var selectedSeconds by remember { mutableIntStateOf(0) }

    // Local preview playback (cleaned up on dispose)
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var previewLoopJob by remember { mutableStateOf<Job?>(null) }
    var previewTts by remember { mutableStateOf<TextToSpeech?>(null) }
    var isPreviewing by remember { mutableStateOf(false) }
    var previewPositionMs by remember { mutableLongStateOf(0L) }

    fun seekPreviewCompat(mp: MediaPlayer, positionMs: Long) {
        val safe = positionMs.coerceAtLeast(0L)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                mp.seekTo(safe, MediaPlayer.SEEK_CLOSEST)
            } else {
                mp.seekTo(safe.toInt())
            }
        }
    }

    fun stopPreview() {
        previewLoopJob?.cancel()
        previewLoopJob = null
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        runCatching { previewTts?.stop() }
        isPreviewing = false
        previewPositionMs = customSoundStartMs
    }

    DisposableEffect(Unit) {
        onDispose {
            previewLoopJob?.cancel()
            runCatching { previewPlayer?.stop() }
            runCatching { previewPlayer?.release() }
            runCatching {
                previewTts?.stop()
                previewTts?.shutdown()
            }
        }
    }

    fun previewCustomAudio(path: String, startMs: Long, endMs: Long, durationMs: Long) {
        stopPreview()
        if (path.isBlank()) return
        audioError = null
        val started = runCatching {
            var seeking = false
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(path)
                prepare()
            }
            val measured = mp.duration.toLong().coerceAtLeast(0L)
            val totalDuration = if (measured > 0L) measured else durationMs
            if (customSoundDurationMs <= 0L && measured > 0L) {
                customSoundDurationMs = measured
                customSoundEndMs = measured
            }
            val range = AlarmSoundTrimHelper.normalizeRange(
                durationMs = totalDuration,
                startMs = startMs,
                endMs = endMs
            )

            mp.isLooping = !range.isTrimmed
            mp.setOnSeekCompleteListener {
                seeking = false
                runCatching {
                    if (previewPlayer === mp && !mp.isPlaying) {
                        mp.start()
                    }
                }
            }
            mp.setOnCompletionListener {
                if (previewPlayer === mp && range.isTrimmed) {
                    seeking = true
                    previewPositionMs = range.startMs
                    seekPreviewCompat(mp, range.startMs)
                } else {
                    stopPreview()
                }
            }
            if (range.startMs > 0L) {
                seeking = true
                seekPreviewCompat(mp, range.startMs)
            }
            mp.start()

            previewPlayer = mp
            previewPositionMs = range.startMs
            isPreviewing = true

            previewLoopJob = scope.launch {
                while (isActive && previewPlayer === mp) {
                    if (!seeking) {
                        val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(range.startMs)
                        previewPositionMs = pos
                        if (range.isTrimmed && pos >= range.endMs) {
                            seeking = true
                            previewPositionMs = range.startMs
                            seekPreviewCompat(mp, range.startMs)
                        }
                    }
                    delay(80L)
                }
            }
            true
        }.getOrDefault(false)
        if (!started) {
            audioError = context.getString(R.string.assistant_audio_preview_error)
        }
    }

    fun previewSpokenWord(word: String) {
        stopPreview()
        val phrase = word.trim()
        if (phrase.isEmpty()) return
        isPreviewing = true
        val existing = previewTts
        if (existing != null) {
            runCatching {
                existing.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "alarm_preview_tts")
            }
            return
        }
        var created: TextToSpeech? = null
        created = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val engine = created ?: return@TextToSpeech
                runCatching {
                    engine.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    val res = engine.setLanguage(Locale.getDefault())
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        engine.language = Locale.US
                    }
                    engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "alarm_preview_tts")
                }
            } else {
                isPreviewing = false
            }
        }
        previewTts = created
    }

    // Zero-permission SAF audio file picker
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        stopPreview()
        audioError = null
        isCopyingAudio = true
        isExtractingVideo = false
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AlarmSoundStorage.copyAudioToAppStorage(context, uri)
            }
            isCopyingAudio = false
            result.onSuccess { saved ->
                customSoundPath = saved.absolutePath
                customSoundName = saved.displayName
                customSoundDurationMs = saved.durationMs
                customSoundStartMs = 0L
                customSoundEndMs = saved.durationMs
                previewPositionMs = 0L
                soundType = AlarmReminderItem.SOUND_TYPE_AUDIO
            }.onFailure { err ->
                audioError = err.message ?: context.getString(R.string.assistant_audio_upload_error)
            }
        }
    }

    // Zero-permission Android Photo Picker for videos & albums
    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        stopPreview()
        audioError = null
        isCopyingAudio = true
        isExtractingVideo = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AlarmSoundStorage.extractAudioFromVideo(context, uri)
            }
            isCopyingAudio = false
            isExtractingVideo = false
            result.onSuccess { saved ->
                customSoundPath = saved.absolutePath
                customSoundName = saved.displayName
                customSoundDurationMs = saved.durationMs
                customSoundStartMs = 0L
                customSoundEndMs = saved.durationMs
                previewPositionMs = 0L
                soundType = AlarmReminderItem.SOUND_TYPE_AUDIO
            }.onFailure { err ->
                audioError = err.message ?: context.getString(R.string.assistant_video_upload_error)
            }
        }
    }

    val timePickerState = rememberTimePickerState(
        initialHour = defaultTime.hour,
        initialMinute = defaultTime.minute,
        is24Hour = is24Hour
    )

    val effectiveSeconds = if (includeSeconds) selectedSeconds.coerceIn(0, 59) else 0
    val formattedTime = AlarmTimeHelper.formatTime12h(
        hour = timePickerState.hour,
        minute = timePickerState.minute,
        second = effectiveSeconds
    )
    val previewTrigger = AlarmTimeHelper.nextTriggerDateTime(
        timeString = formattedTime,
        isoDate = selectedDate.toString(),
        recurring = recurring,
        now = now
    )
    val countdownLabel = previewTrigger?.let { AlarmTimeHelper.formatExactCountdown(it, now) }

    val canSave = previewTrigger != null && when (soundType) {
        AlarmReminderItem.SOUND_TYPE_AUDIO -> customSoundPath.isNotBlank() && !isCopyingAudio
        AlarmReminderItem.SOUND_TYPE_TTS -> customSoundText.trim().isNotEmpty()
        else -> true
    }

    Dialog(
        onDismissRequest = {
            stopPreview()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = PetColors.CardSurface,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(24.dp))
                .testTag("real_time_alarm_picker_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.assistant_alarm_dialog_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = PetColors.ObsidianInk
                        )
                        Text(
                            text = countdownLabel?.let {
                                stringResource(R.string.assistant_alarm_countdown_preview, it)
                            } ?: stringResource(R.string.assistant_alarm_past_time_warning),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (countdownLabel != null) PetColors.ChampagneGold else PetColors.DestructiveRed,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = PetColors.CanvasBackground,
                        border = BorderStroke(1.dp, PetColors.HairlineBorder)
                    ) {
                        IconButton(
                            onClick = { useClockDial = !useClockDial },
                            modifier = Modifier.testTag("toggle_clock_input_mode")
                        ) {
                            Icon(
                                imageVector = if (useClockDial) Icons.Filled.Keyboard else Icons.Filled.AccessTime,
                                contentDescription = stringResource(R.string.assistant_toggle_clock_mode),
                                tint = PetColors.ObsidianInk
                            )
                        }
                    }
                }

                // Real-time M3 Clock Dial / Input
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(PetColors.CanvasBackground)
                        .padding(vertical = 12.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val pickerColors = TimePickerDefaults.colors(
                        clockDialColor = PetColors.StageBackground,
                        clockDialSelectedContentColor = Color.White,
                        clockDialUnselectedContentColor = PetColors.ObsidianInk,
                        selectorColor = PetColors.ChampagneGold,
                        containerColor = PetColors.CardSurface,
                        periodSelectorBorderColor = PetColors.HairlineBorder,
                        periodSelectorSelectedContainerColor = PetColors.ObsidianInk,
                        periodSelectorSelectedContentColor = Color.White,
                        periodSelectorUnselectedContainerColor = PetColors.CardSurface,
                        periodSelectorUnselectedContentColor = PetColors.SecondaryMuted,
                        timeSelectorSelectedContainerColor = PetColors.ChampagneTint,
                        timeSelectorSelectedContentColor = PetColors.ObsidianInk,
                        timeSelectorUnselectedContainerColor = PetColors.CardSurface,
                        timeSelectorUnselectedContentColor = PetColors.SecondaryMuted
                    )
                    if (useClockDial) {
                        TimePicker(state = timePickerState, colors = pickerColors)
                    } else {
                        TimeInput(state = timePickerState, colors = pickerColors)
                    }
                }

                // Optional Seconds Selector
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PetColors.CanvasBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            if (includeSeconds) PetColors.ChampagneGold else PetColors.HairlineBorder,
                            RoundedCornerShape(14.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = null,
                                    tint = if (includeSeconds) PetColors.ChampagneGold else PetColors.SecondaryMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = stringResource(R.string.assistant_alarm_seconds_toggle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PetColors.ObsidianInk,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = stringResource(R.string.assistant_alarm_seconds_helper),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PetColors.SecondaryMuted
                                    )
                                }
                            }
                            Switch(
                                checked = includeSeconds,
                                onCheckedChange = { enabled ->
                                    includeSeconds = enabled
                                    if (!enabled) selectedSeconds = 0
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = PetColors.ChampagneGold
                                ),
                                modifier = Modifier.testTag("alarm_include_seconds_switch")
                            )
                        }

                        if (includeSeconds) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    border = BorderStroke(1.dp, PetColors.HairlineBorder)
                                ) {
                                    IconButton(
                                        onClick = {
                                            selectedSeconds = if (selectedSeconds <= 0) 59 else selectedSeconds - 1
                                        },
                                        modifier = Modifier.testTag("alarm_seconds_minus_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Remove,
                                            contentDescription = "Decrease seconds",
                                            tint = PetColors.ObsidianInk
                                        )
                                    }
                                }

                                Text(
                                    text = String.format(Locale.US, ":%02d sec", selectedSeconds),
                                    style = TabularNumberStyle.copy(
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PetColors.ObsidianInk
                                    ),
                                    modifier = Modifier
                                        .padding(horizontal = 18.dp)
                                        .testTag("alarm_seconds_value")
                                )

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = PetColors.CardSurface,
                                    border = BorderStroke(1.dp, PetColors.HairlineBorder)
                                ) {
                                    IconButton(
                                        onClick = {
                                            selectedSeconds = if (selectedSeconds >= 59) 0 else selectedSeconds + 1
                                        },
                                        modifier = Modifier.testTag("alarm_seconds_plus_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Increase seconds",
                                            tint = PetColors.ObsidianInk
                                        )
                                    }
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(0, 15, 30, 45).forEach { sec ->
                                    val selected = selectedSeconds == sec
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedSeconds = sec },
                                        label = {
                                            Text(
                                                text = String.format(Locale.US, "%02ds", sec),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = PetColors.CardSurface,
                                            labelColor = PetColors.ObsidianInk,
                                            selectedContainerColor = PetColors.ChampagneTint,
                                            selectedLabelColor = PetColors.ObsidianInk
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = PetColors.HairlineBorder,
                                            selectedBorderColor = PetColors.ChampagneGold
                                        ),
                                        modifier = Modifier.testTag("alarm_seconds_preset_$sec")
                                    )
                                }
                            }
                        }
                    }
                }

                // Date Picker Row
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PetColors.CanvasBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .clickable { showDatePicker = true }
                        .testTag("alarm_date_picker_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EditCalendar,
                                contentDescription = null,
                                tint = PetColors.ChampagneGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.assistant_alarm_date_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PetColors.SecondaryMuted
                                )
                                Text(
                                    text = AlarmTimeHelper.formatFullDate(selectedDate),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PetColors.ObsidianInk
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PetColors.ChampagneTint,
                            border = BorderStroke(1.dp, PetColors.ChampagneBorder)
                        ) {
                            Text(
                                text = stringResource(R.string.assistant_change_action),
                                style = MaterialTheme.typography.labelMedium,
                                color = PetColors.ObsidianInk,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Alarm Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.assistant_alarm_title_label)) },
                    placeholder = { Text(stringResource(R.string.assistant_alarm_title_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alarm_title_input")
                )

                // Custom Sound Section: Built-in | Upload Music | Type Word
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = PetColors.CanvasBackground,
                    border = BorderStroke(1.dp, PetColors.HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = PetColors.ChampagneGold,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.assistant_alarm_sound_label),
                                style = MaterialTheme.typography.titleSmall,
                                color = PetColors.ObsidianInk
                            )
                        }

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Triple(AlarmReminderItem.SOUND_TYPE_PRESET, stringResource(R.string.assistant_sound_mode_builtin), Icons.Filled.GraphicEq),
                                Triple(AlarmReminderItem.SOUND_TYPE_AUDIO, stringResource(R.string.assistant_sound_mode_upload), Icons.Filled.UploadFile),
                                Triple(AlarmReminderItem.SOUND_TYPE_TTS, stringResource(R.string.assistant_sound_mode_word), Icons.Filled.RecordVoiceOver)
                            ).forEach { (type, label, icon) ->
                                val selected = soundType == type
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        stopPreview()
                                        soundType = type
                                        audioError = null
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = PetColors.CardSurface,
                                        labelColor = PetColors.ObsidianInk,
                                        iconColor = PetColors.SecondaryMuted,
                                        selectedContainerColor = PetColors.ObsidianInk,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = PetColors.ChampagneGold
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = PetColors.HairlineBorder,
                                        selectedBorderColor = PetColors.ObsidianInk
                                    ),
                                    modifier = Modifier.testTag("alarm_sound_mode_$type")
                                )
                            }
                        }

                        when (soundType) {
                            AlarmReminderItem.SOUND_TYPE_PRESET -> {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("Chime", "Bell", "Soft Tone", "Roar").forEach { sound ->
                                        FilterChip(
                                            selected = selectedPreset == sound,
                                            onClick = { selectedPreset = sound },
                                            label = { Text(sound, fontSize = 12.sp, maxLines = 1, softWrap = false) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                containerColor = PetColors.CardSurface,
                                                labelColor = PetColors.ObsidianInk,
                                                selectedContainerColor = PetColors.ChampagneTint,
                                                selectedLabelColor = PetColors.ObsidianInk
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = selectedPreset == sound,
                                                borderColor = PetColors.HairlineBorder,
                                                selectedBorderColor = PetColors.ChampagneGold
                                            ),
                                            modifier = Modifier.testTag("alarm_sound_$sound")
                                        )
                                    }
                                }
                            }

                            AlarmReminderItem.SOUND_TYPE_AUDIO -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { audioPickerLauncher.launch(arrayOf("audio/*")) },
                                        enabled = !isCopyingAudio,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, PetColors.ChampagneGold),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = PetColors.ChampagneTint,
                                            contentColor = PetColors.ObsidianInk
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("alarm_upload_music_button")
                                    ) {
                                        if (isCopyingAudio && !isExtractingVideo) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = PetColors.ObsidianInk
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.UploadFile,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (customSoundName.isBlank()) {
                                                stringResource(R.string.assistant_upload_music_action)
                                            } else {
                                                stringResource(R.string.assistant_replace_music_action)
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            videoPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                            )
                                        },
                                        enabled = !isCopyingAudio,
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, PetColors.ObsidianInk),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = PetColors.CardSurface,
                                            contentColor = PetColors.ObsidianInk
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("alarm_upload_video_button")
                                    ) {
                                        if (isExtractingVideo) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = PetColors.ObsidianInk
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Filled.VideoLibrary,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(R.string.assistant_upload_video_action),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (isExtractingVideo) {
                                    Text(
                                        text = stringResource(R.string.assistant_video_extracting_label),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PetColors.GoldInk,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (customSoundName.isNotBlank()) {
                                    AlarmAudioTrimmerCard(
                                        displayName = customSoundName,
                                        durationMs = customSoundDurationMs,
                                        startMs = customSoundStartMs,
                                        endMs = customSoundEndMs,
                                        isPreviewing = isPreviewing,
                                        previewPositionMs = previewPositionMs,
                                        onRangeChange = { newStart, newEnd ->
                                            if (isPreviewing) stopPreview()
                                            customSoundStartMs = newStart
                                            customSoundEndMs = newEnd
                                            previewPositionMs = newStart
                                        },
                                        onResetFullSong = {
                                            if (isPreviewing) stopPreview()
                                            customSoundStartMs = 0L
                                            customSoundEndMs = customSoundDurationMs
                                            previewPositionMs = 0L
                                        },
                                        onTogglePreview = {
                                            if (isPreviewing) {
                                                stopPreview()
                                            } else {
                                                previewCustomAudio(
                                                    path = customSoundPath,
                                                    startMs = customSoundStartMs,
                                                    endMs = customSoundEndMs,
                                                    durationMs = customSoundDurationMs
                                                )
                                            }
                                        }
                                    )
                                }

                                if (audioError != null) {
                                    Text(
                                        text = audioError ?: "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PetColors.DestructiveRed
                                    )
                                }
                            }

                            AlarmReminderItem.SOUND_TYPE_TTS -> {
                                OutlinedTextField(
                                    value = customSoundText,
                                    onValueChange = { customSoundText = it },
                                    label = { Text(stringResource(R.string.assistant_word_sound_label)) },
                                    placeholder = { Text(stringResource(R.string.assistant_word_sound_placeholder)) },
                                    singleLine = false,
                                    maxLines = 2,
                                    shape = RoundedCornerShape(12.dp),
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                if (isPreviewing) stopPreview() else previewSpokenWord(customSoundText)
                                            },
                                            enabled = customSoundText.isNotBlank() || isPreviewing,
                                            modifier = Modifier.testTag("alarm_preview_word_button")
                                        ) {
                                            Icon(
                                                imageVector = if (isPreviewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                                contentDescription = stringResource(R.string.assistant_preview_word_desc),
                                                tint = PetColors.ChampagneGold
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("alarm_word_sound_input")
                                )
                                Text(
                                    text = stringResource(R.string.assistant_word_sound_helper),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PetColors.SecondaryMuted
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.assistant_alarm_continuous_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = PetColors.ChampagneGold,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Repeat daily & Vibration toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Repeat,
                            contentDescription = null,
                            tint = PetColors.ChampagneGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.assistant_alarm_repeat_daily),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PetColors.ObsidianInk,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = recurring,
                        onCheckedChange = { recurring = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PetColors.ChampagneGold
                        ),
                        modifier = Modifier.testTag("alarm_repeat_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = null,
                            tint = PetColors.ChampagneGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.assistant_alarm_vibrate_label),
                            style = MaterialTheme.typography.bodyMedium,
                            color = PetColors.ObsidianInk,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Switch(
                        checked = vibration,
                        onCheckedChange = { vibration = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = PetColors.ChampagneGold
                        ),
                        modifier = Modifier.testTag("alarm_vibration_switch")
                    )
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            stopPreview()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, PetColors.HairlineBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = PetColors.ObsidianInk
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("alarm_cancel_button")
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_cancel_action),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            stopPreview()
                            val finalTitle = title.trim().ifBlank {
                                if (soundType == AlarmReminderItem.SOUND_TYPE_TTS && customSoundText.isNotBlank()) {
                                    customSoundText.trim().take(40)
                                } else {
                                    "Pet Alarm"
                                }
                            }
                            val isAudioMode = soundType == AlarmReminderItem.SOUND_TYPE_AUDIO
                            val normalizedRange = if (isAudioMode && customSoundDurationMs > 0L) {
                                AlarmSoundTrimHelper.normalizeRange(
                                    durationMs = customSoundDurationMs,
                                    startMs = customSoundStartMs,
                                    endMs = customSoundEndMs
                                )
                            } else {
                                null
                            }
                            onSave(
                                AlarmReminderItem(
                                    title = finalTitle,
                                    time = formattedTime,
                                    date = selectedDate.toString(),
                                    recurring = recurring,
                                    sound = selectedPreset,
                                    soundType = soundType,
                                    customSoundPath = if (isAudioMode) customSoundPath else "",
                                    customSoundName = if (isAudioMode) customSoundName else "",
                                    customSoundText = if (soundType == AlarmReminderItem.SOUND_TYPE_TTS) customSoundText.trim() else "",
                                    customSoundStartMs = if (isAudioMode && normalizedRange?.isTrimmed == true) normalizedRange.startMs else 0L,
                                    customSoundEndMs = if (isAudioMode && normalizedRange?.isTrimmed == true) normalizedRange.endMs else 0L,
                                    customSoundDurationMs = if (isAudioMode) customSoundDurationMs else 0L,
                                    vibration = vibration,
                                    enabled = true
                                )
                            )
                        },
                        enabled = canSave,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PetColors.ObsidianInk,
                            contentColor = Color.White,
                            disabledContainerColor = PetColors.StageBackground,
                            disabledContentColor = PetColors.SecondaryMuted
                        ),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("alarm_save_button")
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_save_alarm_action),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDate) {
            selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = DatePickerDefaults.colors(containerColor = PetColors.CardSurface),
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("date_picker_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.assistant_ok_action),
                        color = PetColors.ObsidianInk,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(
                        text = stringResource(R.string.assistant_cancel_action),
                        color = PetColors.SecondaryMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = PetColors.CardSurface,
                    selectedDayContainerColor = PetColors.ObsidianInk,
                    selectedDayContentColor = Color.White,
                    todayDateBorderColor = PetColors.ChampagneGold,
                    todayContentColor = PetColors.ObsidianInk
                )
            )
        }
    }
}
