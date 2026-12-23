package com.petsonscreen.app.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.petsonscreen.app.ui.theme.PetButton
import androidx.compose.material3.ButtonDefaults
import com.petsonscreen.app.ui.theme.PetOutlinedButton
import androidx.compose.foundation.BorderStroke
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.EditorialSerifFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.viewmodel.PendingBrainAction
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CharacterActionRing(
    petId: Int,
    centerX: Float,
    centerY: Float,
    stageWidthPx: Float,
    stageHeightPx: Float,
    ringRadiusDp: Dp = 104.dp,
    ringThemeOverride: String? = null,
    isHeld: Boolean = false,
    onAction: (RingAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val theme = remember(petId, ringThemeOverride) { ActionRingTheme.forPet(petId, ringThemeOverride) }
    val medallionSizeDp = 62.dp
    val medallionSizePx = with(density) { medallionSizeDp.toPx() }
    val medallionRadiusPx = medallionSizePx * 0.5f
    val maxAllowedRadiusPx = (minOf(stageWidthPx, stageHeightPx) * 0.5f - medallionRadiusPx - 14f)
        .coerceAtLeast(68f)
    val ringRadiusPx = minOf(with(density) { ringRadiusDp.toPx() }, maxAllowedRadiusPx)
    val outerMarginPx = ringRadiusPx + medallionRadiusPx + with(density) { 10.dp.toPx() }

    val clampedCx = centerX.coerceIn(
        outerMarginPx.coerceAtMost(stageWidthPx * 0.5f),
        (stageWidthPx - outerMarginPx).coerceAtLeast(stageWidthPx * 0.5f)
    )
    val clampedCy = centerY.coerceIn(
        outerMarginPx.coerceAtMost(stageHeightPx * 0.5f),
        (stageHeightPx - outerMarginPx).coerceAtLeast(stageHeightPx * 0.5f)
    )

    val canvasSizePx = ((ringRadiusPx + medallionRadiusPx) * 2.25f).roundToInt()
    val canvasSizeDp = with(density) { canvasSizePx.toDp() }

    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { appeared = true }
    val popScale by animateFloatAsState(
        targetValue = if (appeared) 1f else 0.65f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "ring_pop_scale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "ring_glow")
    val phaseRad by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring_phase"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Tap-outside dismiss scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        )

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (clampedCx - canvasSizePx * 0.5f).roundToInt(),
                        (clampedCy - canvasSizePx * 0.5f).roundToInt()
                    )
                }
                .size(canvasSizeDp)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                    alpha = popScale.coerceIn(0f, 1f)
                }
        ) {
            // Luminous ornate ring artwork
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                drawIntoCanvas { canvas ->
                    ActionRingCanvasPainter.drawRingBackground(
                        canvas = canvas.nativeCanvas,
                        cx = cx,
                        cy = cy,
                        ringRadius = ringRadiusPx,
                        theme = theme,
                        phaseRad = phaseRad
                    )
                }
            }

            // 5 radial circular medallions (all >= 62.dp for comfortable tapping)
            RingAction.entries.forEach { action ->
                val isReleaseToggle = action == RingAction.HOLD && isHeld
                val displayLabel = if (isReleaseToggle) "RELEASE" else action.label
                val rad = action.angleDeg * (PI.toFloat() / 180f)
                val mx = canvasSizePx * 0.5f + cos(rad) * ringRadiusPx - medallionRadiusPx
                val my = canvasSizePx * 0.5f + sin(rad) * ringRadiusPx - medallionRadiusPx
                Box(
                    modifier = Modifier
                        .offset { IntOffset(mx.roundToInt(), my.roundToInt()) }
                        .size(medallionSizeDp)
                        .clip(CircleShape)
                        .semantics { contentDescription = displayLabel }
                        .testTag(
                            if (isReleaseToggle) "action_ring_release"
                            else "action_ring_${action.name.lowercase()}"
                        )
                        .clickable(role = Role.Button) { onAction(action) },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = size.width * 0.5f
                        drawIntoCanvas { canvas ->
                            ActionRingCanvasPainter.drawMedallion(
                                canvas = canvas.nativeCanvas,
                                cx = c,
                                cy = c,
                                radius = c * 0.94f,
                                theme = theme,
                                pressed = isReleaseToggle
                            )
                            ActionRingCanvasPainter.drawActionGlyph(
                                canvas = canvas.nativeCanvas,
                                cx = c,
                                cy = c - size.height * 0.14f,
                                size = size.width * 0.44f,
                                action = action,
                                color = theme.textColor,
                                isHeld = isHeld
                            )
                        }
                    }
                    Text(
                        text = displayLabel,
                        color = Color(theme.textColor),
                        fontFamily = EditorialSerifFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (action == RingAction.SETTINGS || isReleaseToggle) 9.sp else 10.sp,
                        letterSpacing = 0.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 11.dp, start = 4.dp, end = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EmotePickerCard(
    petId: Int,
    ringThemeOverride: String? = null,
    onSelectEmote: (RingEmoteOption) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val theme = remember(petId, ringThemeOverride) { ActionRingTheme.forPet(petId, ringThemeOverride) }
    val options = remember(petId) { buildRingEmoteOptions(petId) }
    val borderColor = Color(theme.medallionBorderColor)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xF212141B),
            tonalElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 340.dp)
                .border(1.5.dp, borderColor, RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = borderColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Choose Emote",
                            color = Color.White,
                            fontFamily = EditorialSerifFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("emote_picker_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close emotes",
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                options.forEach { option ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (option.isCinematic) {
                            Color(theme.medallionCoreColor).copy(alpha = 0.85f)
                        } else {
                            Color(0xFF1F2330)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .border(
                                width = 1.dp,
                                color = if (option.isCinematic) borderColor else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelectEmote(option) }
                            .testTag("emote_option_${option.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    color = if (option.isCinematic) Color(theme.textColor) else Color.White,
                                    fontFamily = CleanSansFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp
                                )
                                Text(
                                    text = option.subtitle,
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontFamily = CleanSansFamily,
                                    fontSize = 11.sp
                                )
                            }
                            Icon(
                                imageVector = if (option.isCinematic) Icons.Filled.AutoAwesome else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                tint = if (option.isCinematic) borderColor else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpeakOverlayCard(
    petId: Int,
    ringThemeOverride: String? = null,
    speechLocaleTag: String = "en-US",
    lastReply: String? = null,
    pendingAction: PendingBrainAction? = null,
    onConfirmAction: () -> Unit = {},
    onCancelAction: () -> Unit = {},
    onSendSpokenText: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val theme = remember(petId, ringThemeOverride) { ActionRingTheme.forPet(petId, ringThemeOverride) }
    val borderColor = Color(theme.medallionBorderColor)

    var isListening by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Tap mic and talk to your companion") }
    var typedText by remember { mutableStateOf("") }

    val speechRecognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else {
            null
        }
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                isListening = true
                statusText = "Listening..."
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {
                isListening = false
            }
            override fun onError(error: Int) {
                isListening = false
                statusText = "Didn't catch that. Tap mic or type below."
            }
            override fun onResults(results: Bundle?) {
                isListening = false
                val spoken = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!spoken.isNullOrEmpty()) {
                    statusText = "You: \"$spoken\""
                    onSendSpokenText(spoken)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            runCatching { speechRecognizer?.destroy() }
        }
    }

    fun startListening() {
        val recognizer = speechRecognizer
        if (recognizer == null) {
            statusText = "Speech unavailable. Type a message below."
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLocaleTag)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        isListening = true
        statusText = "Listening ($speechLocaleTag)..."
        runCatching { recognizer.startListening(intent) }.onFailure {
            isListening = false
            statusText = "Could not start mic. Type below instead."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startListening()
        else statusText = "Microphone permission needed for voice chat."
    }

    LaunchedEffect(Unit) {
        if (speechRecognizer == null) {
            statusText = "Speech unavailable. Type a message below."
            return@LaunchedEffect
        }
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            startListening()
        } else {
            statusText = "Type below or tap mic for voice chat."
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xF212141B),
            tonalElevation = 8.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 350.dp)
                .border(1.5.dp, borderColor, RoundedCornerShape(24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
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
                        text = "Speak to Companion",
                        color = Color.White,
                        fontFamily = EditorialSerifFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("speak_overlay_close")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close speak",
                            tint = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }

                // Mic trigger circle
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(if (isListening) Color(theme.accentColor) else Color(theme.medallionCoreColor))
                        .border(2.dp, borderColor, CircleShape)
                        .clickable {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) startListening()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        .testTag("speak_mic_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Filled.GraphicEq else Icons.Filled.Mic,
                        contentDescription = "Talk",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    text = statusText,
                    color = Color(theme.textColor),
                    fontFamily = CleanSansFamily,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                if (!lastReply.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(theme.medallionCoreColor).copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, borderColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    ) {
                        Text(
                            text = lastReply,
                            color = Color.White,
                            fontFamily = CleanSansFamily,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }

                if (pendingAction != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PetOutlinedButton(
                            onClick = onCancelAction,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("speak_cancel_pending")
                        ) {
                            Text("Cancel", fontFamily = CleanSansFamily, fontSize = 13.sp)
                        }
                        PetButton(
                            onClick = onConfirmAction,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PetColors.GoldAction,
                                contentColor = PetColors.ObsidianInk
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("speak_confirm_pending")
                        ) {
                            Text("Confirm", fontFamily = CleanSansFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = typedText,
                        onValueChange = { typedText = it },
                        placeholder = {
                            Text(
                                text = "Or type: walk, jump, sit...",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = borderColor,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = borderColor
                        ),
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val msg = typedText.trim()
                                if (msg.isNotEmpty()) {
                                    typedText = ""
                                    statusText = "You: \"$msg\""
                                    onSendSpokenText(msg)
                                }
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("speak_text_input")
                    )

                    IconButton(
                        onClick = {
                            val msg = typedText.trim()
                            if (msg.isNotEmpty()) {
                                typedText = ""
                                statusText = "You: \"$msg\""
                                onSendSpokenText(msg)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(PetColors.ChampagneGold)
                            .testTag("speak_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send command",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
