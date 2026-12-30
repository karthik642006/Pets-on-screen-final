package com.petsonscreen.app.model

import java.util.Locale

data class AudioTrimRange(
    val startMs: Long,
    val endMs: Long,
    val durationMs: Long
) {
    val clipDurationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)

    val isTrimmed: Boolean
        get() = AlarmSoundTrimHelper.isTrimmed(durationMs, startMs, endMs)
}

object AlarmSoundTrimHelper {
    const val MIN_CLIP_MS = 1_000L
    private const val END_EPSILON_MS = 300L

    fun normalizeRange(
        durationMs: Long,
        startMs: Long,
        endMs: Long,
        minClipMs: Long = MIN_CLIP_MS
    ): AudioTrimRange {
        val safeDuration = durationMs.coerceAtLeast(0L)
        if (safeDuration <= 0L) {
            return AudioTrimRange(startMs = 0L, endMs = 0L, durationMs = 0L)
        }
        val effectiveMin = minOf(minClipMs.coerceAtLeast(100L), safeDuration)
        val clampedStart = startMs.coerceIn(0L, (safeDuration - effectiveMin).coerceAtLeast(0L))
        val rawEnd = if (endMs <= 0L || endMs > safeDuration) safeDuration else endMs
        val clampedEnd = rawEnd.coerceIn(
            (clampedStart + effectiveMin).coerceAtMost(safeDuration),
            safeDuration
        )
        return AudioTrimRange(
            startMs = clampedStart,
            endMs = clampedEnd,
            durationMs = safeDuration
        )
    }

    fun isTrimmed(durationMs: Long, startMs: Long, endMs: Long): Boolean {
        if (startMs > 0L) return true
        if (endMs <= 0L) return false
        if (durationMs <= 0L) return endMs > 0L
        return endMs < (durationMs - END_EPSILON_MS)
    }

    fun formatClipTime(ms: Long): String {
        val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatRangeLabel(startMs: Long, endMs: Long, durationMs: Long): String {
        val range = normalizeRange(durationMs, startMs, endMs)
        return "${formatClipTime(range.startMs)} – ${formatClipTime(range.endMs)}"
    }

    fun formatDurationShort(ms: Long): String {
        val totalSeconds = ((ms.coerceAtLeast(0L) + 500L) / 1000L)
        return if (totalSeconds < 60L) {
            "${totalSeconds}s"
        } else {
            formatClipTime(ms)
        }
    }
}
