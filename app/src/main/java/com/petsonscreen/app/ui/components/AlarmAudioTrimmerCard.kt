package com.petsonscreen.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.petsonscreen.app.model.AlarmSoundTrimHelper
import com.petsonscreen.app.ui.theme.CleanSansFamily
import com.petsonscreen.app.ui.theme.PetColors
import com.petsonscreen.app.ui.theme.TabularNumberStyle

@Composable
fun AlarmAudioTrimmerCard(
    displayName: String,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    isPreviewing: Boolean,
    previewPositionMs: Long,
    onRangeChange: (newStartMs: Long, newEndMs: Long) -> Unit,
    onResetFullSong: () -> Unit,
    onTogglePreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val range = AlarmSoundTrimHelper.normalizeRange(
        durationMs = durationMs,
        startMs = startMs,
        endMs = endMs
    )
    val effectiveEnd = if (range.endMs > 0L) range.endMs else durationMs
    val isTrimmed = range.isTrimmed
    val canTrim = durationMs > AlarmSoundTrimHelper.MIN_CLIP_MS

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(PetColors.CardSurface)
            .border(
                1.dp,
                if (isTrimmed) PetColors.ChampagneGold else PetColors.HairlineBorder,
                RoundedCornerShape(14.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Track header + Preview toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.AudioFile,
                contentDescription = null,
                tint = PetColors.ChampagneGold,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = PetColors.ObsidianInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = if (durationMs > 0L) {
                    if (isTrimmed) {
                        stringResource(
                            R.string.assistant_audio_trim_summary,
                            AlarmSoundTrimHelper.formatClipTime(range.startMs),
                            AlarmSoundTrimHelper.formatClipTime(range.endMs),
                            AlarmSoundTrimHelper.formatDurationShort(range.clipDurationMs)
                        )
                    } else {
                        stringResource(
                            R.string.assistant_audio_full_duration,
                            AlarmSoundTrimHelper.formatClipTime(durationMs)
                        )
                    }
                } else {
                    stringResource(R.string.assistant_audio_ready_label)
                }
                Text(
                    text = metaText,
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        color = if (isTrimmed) PetColors.GoldInk else PetColors.SecondaryMuted,
                        fontWeight = if (isTrimmed) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isPreviewing) PetColors.ObsidianInk else PetColors.ChampagneTint,
                border = BorderStroke(1.dp, if (isPreviewing) PetColors.ObsidianInk else PetColors.ChampagneGold)
            ) {
                IconButton(
                    onClick = onTogglePreview,
                    modifier = Modifier.testTag("alarm_preview_audio_button")
                ) {
                    Icon(
                        imageVector = if (isPreviewing) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.assistant_preview_sound_desc),
                        tint = if (isPreviewing) Color.White else PetColors.ObsidianInk
                    )
                }
            }
        }

        // Live preview progress bar
        if (isPreviewing && effectiveEnd > range.startMs) {
            val fraction = ((previewPositionMs - range.startMs).toFloat() /
                (effectiveEnd - range.startMs).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { fraction },
                    color = PetColors.ChampagneGold,
                    trackColor = PetColors.StageBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Text(
                    text = stringResource(
                        R.string.assistant_audio_preview_position,
                        AlarmSoundTrimHelper.formatClipTime(previewPositionMs.coerceIn(range.startMs, effectiveEnd)),
                        AlarmSoundTrimHelper.formatClipTime(effectiveEnd)
                    ),
                    style = TabularNumberStyle.copy(
                        fontSize = 11.sp,
                        color = PetColors.GoldInk,
                        fontWeight = FontWeight.Medium
                    )
                )
            }
        }

        // Start & End trimmer controls
        if (canTrim) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCut,
                        contentDescription = null,
                        tint = PetColors.GoldInk,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.assistant_audio_trim_title),
                        fontFamily = CleanSansFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = PetColors.ObsidianInk
                    )
                }

                if (isTrimmed) {
                    TextButton(
                        onClick = onResetFullSong,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("alarm_trim_full_song_button")
                    ) {
                        Text(
                            text = stringResource(R.string.assistant_audio_full_song_action),
                            fontFamily = CleanSansFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = PetColors.GoldInk,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            RangeSlider(
                value = range.startMs.toFloat()..range.endMs.toFloat(),
                onValueChange = { sliderRange ->
                    val normalized = AlarmSoundTrimHelper.normalizeRange(
                        durationMs = durationMs,
                        startMs = sliderRange.start.toLong(),
                        endMs = sliderRange.endInclusive.toLong()
                    )
                    onRangeChange(normalized.startMs, normalized.endMs)
                },
                valueRange = 0f..durationMs.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = PetColors.ObsidianInk,
                    activeTrackColor = PetColors.ChampagneGold,
                    inactiveTrackColor = PetColors.StageBackground
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("alarm_trim_range_slider")
            )

            // Fine-tune start / end steppers (-1s / +1s)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TrimPointStepper(
                    label = stringResource(R.string.assistant_audio_start_label),
                    timeText = AlarmSoundTrimHelper.formatClipTime(range.startMs),
                    canDecrease = range.startMs > 0L,
                    canIncrease = (range.startMs + 1000L) <= (range.endMs - AlarmSoundTrimHelper.MIN_CLIP_MS),
                    onDecrease = {
                        val next = AlarmSoundTrimHelper.normalizeRange(
                            durationMs = durationMs,
                            startMs = range.startMs - 1000L,
                            endMs = range.endMs
                        )
                        onRangeChange(next.startMs, next.endMs)
                    },
                    onIncrease = {
                        val next = AlarmSoundTrimHelper.normalizeRange(
                            durationMs = durationMs,
                            startMs = range.startMs + 1000L,
                            endMs = range.endMs
                        )
                        onRangeChange(next.startMs, next.endMs)
                    },
                    tagPrefix = "alarm_trim_start",
                    modifier = Modifier.weight(1f)
                )

                TrimPointStepper(
                    label = stringResource(R.string.assistant_audio_end_label),
                    timeText = AlarmSoundTrimHelper.formatClipTime(range.endMs),
                    canDecrease = (range.endMs - 1000L) >= (range.startMs + AlarmSoundTrimHelper.MIN_CLIP_MS),
                    canIncrease = range.endMs < durationMs,
                    onDecrease = {
                        val next = AlarmSoundTrimHelper.normalizeRange(
                            durationMs = durationMs,
                            startMs = range.startMs,
                            endMs = range.endMs - 1000L
                        )
                        onRangeChange(next.startMs, next.endMs)
                    },
                    onIncrease = {
                        val next = AlarmSoundTrimHelper.normalizeRange(
                            durationMs = durationMs,
                            startMs = range.startMs,
                            endMs = range.endMs + 1000L
                        )
                        onRangeChange(next.startMs, next.endMs)
                    },
                    tagPrefix = "alarm_trim_end",
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = stringResource(R.string.assistant_audio_trim_hint),
                style = MaterialTheme.typography.labelSmall,
                color = PetColors.SecondaryMuted
            )
        }
    }
}

@Composable
private fun TrimPointStepper(
    label: String,
    timeText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(PetColors.CanvasBackground)
            .border(1.dp, PetColors.HairlineBorder, RoundedCornerShape(10.dp))
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            fontFamily = CleanSansFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = PetColors.SecondaryMuted
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = timeText,
            style = TabularNumberStyle.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = PetColors.ObsidianInk
            ),
            modifier = Modifier.testTag("${tagPrefix}_label")
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            IconButton(
                onClick = onDecrease,
                enabled = canDecrease,
                modifier = Modifier.testTag("${tagPrefix}_minus_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Remove,
                    contentDescription = "Decrease $label by 1 second",
                    tint = if (canDecrease) PetColors.ObsidianInk else PetColors.SubtleNumbers,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(2.dp))
            IconButton(
                onClick = onIncrease,
                enabled = canIncrease,
                modifier = Modifier.testTag("${tagPrefix}_plus_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = "Increase $label by 1 second",
                    tint = if (canIncrease) PetColors.ObsidianInk else PetColors.SubtleNumbers,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
