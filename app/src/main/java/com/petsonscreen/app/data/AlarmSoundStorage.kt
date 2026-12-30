package com.petsonscreen.app.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

object AlarmSoundStorage {
    private const val DIR_NAME = "alarm_sounds"
    private const val MAX_FILE_BYTES = 25L * 1024L * 1024L // 25 MB safety limit
    private const val MAX_VIDEO_FALLBACK_BYTES = 40L * 1024L * 1024L // 40 MB fallback for unmuxable codecs
    private const val MUX_BUFFER_SIZE = 1024 * 1024 // 1 MB sample buffer

    data class SavedAudio(
        val absolutePath: String,
        val displayName: String,
        val durationMs: Long = 0L
    )

    fun copyAudioToAppStorage(context: Context, sourceUri: Uri): Result<SavedAudio> {
        return runCatching {
            val resolver = context.contentResolver
            val displayName = resolveDisplayName(context, sourceUri)
            val ext = displayName.substringAfterLast('.', missingDelimiterValue = "mp3")
                .lowercase()
                .filter { it.isLetterOrDigit() }
                .take(8)
                .ifBlank { "mp3" }

            val soundsDir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
            val targetFile = File(soundsDir, "alarm_${UUID.randomUUID()}.$ext")

            val input = resolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("Could not open selected audio file.")

            var totalBytes = 0L
            input.use { stream ->
                targetFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_FILE_BYTES) {
                            targetFile.delete()
                            throw IllegalArgumentException("Audio file is too large (max 25 MB).")
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes == 0L) {
                targetFile.delete()
                throw IllegalStateException("Selected audio file is empty.")
            }

            SavedAudio(
                absolutePath = targetFile.absolutePath,
                displayName = displayName,
                durationMs = readMediaDurationMs(targetFile.absolutePath)
            )
        }
    }

    /**
     * Extracts the audio track from a video picked via the zero-permission Photo Picker
     * into an app-private M4A file so alarms stay small, fast, and reliable.
     * Falls back to copying the video file directly (up to 40 MB) if the container's
     * audio codec cannot be remuxed into MP4.
     */
    fun extractAudioFromVideo(context: Context, sourceUri: Uri): Result<SavedAudio> {
        return runCatching {
            val rawName = resolveDisplayName(context, sourceUri, fallback = "Video Alarm.mp4")
            val baseName = rawName.substringBeforeLast('.').ifBlank { "Video Alarm" }
            val displayName = "$baseName (Video Audio)"
            val soundsDir = File(context.filesDir, DIR_NAME).apply { mkdirs() }

            val muxResult = runCatching {
                extractAudioTrackToM4a(context, sourceUri, soundsDir, displayName)
            }
            if (muxResult.isSuccess) {
                return@runCatching muxResult.getOrThrow()
            }

            val muxError = muxResult.exceptionOrNull()
            if (muxError is NoAudioTrackException) {
                throw muxError
            }

            // Fallback: copy video container if small enough so MediaPlayer can play its audio track
            copyVideoFallback(context, sourceUri, soundsDir, rawName, displayName)
                ?: throw (muxError ?: IllegalStateException("Could not extract audio from this video."))
        }
    }

    private fun extractAudioTrackToM4a(
        context: Context,
        sourceUri: Uri,
        soundsDir: File,
        displayName: String
    ): SavedAudio {
        val targetFile = File(soundsDir, "alarm_vid_${UUID.randomUUID()}.m4a")
        val pfd = context.contentResolver.openFileDescriptor(sourceUri, "r")
            ?: throw IllegalStateException("Could not open selected video.")

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        var muxerStarted = false

        try {
            pfd.use { descriptor ->
                extractor.setDataSource(descriptor.fileDescriptor)

                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = format
                        break
                    }
                }

                if (audioTrackIndex < 0 || audioFormat == null) {
                    throw NoAudioTrackException("This video does not contain an audio track.")
                }

                extractor.selectTrack(audioTrackIndex)

                val trackDurationMs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    (audioFormat.getLong(MediaFormat.KEY_DURATION) / 1000L).coerceAtLeast(0L)
                } else {
                    0L
                }

                muxer = MediaMuxer(targetFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                val outTrack = muxer.addTrack(audioFormat)
                muxer.start()
                muxerStarted = true

                val buffer = ByteBuffer.allocate(MUX_BUFFER_SIZE)
                val info = MediaCodec.BufferInfo()
                var totalBytes = 0L

                while (true) {
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break

                    totalBytes += sampleSize
                    if (totalBytes > MAX_FILE_BYTES) {
                        throw IllegalArgumentException("Extracted audio exceeds the 25 MB limit.")
                    }

                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                    @Suppress("WrongConstant")
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(outTrack, buffer, info)
                    extractor.advance()
                }

                if (totalBytes == 0L) {
                    throw IllegalStateException("Extracted audio track is empty.")
                }

                val measuredDurationMs = readMediaDurationMs(targetFile.absolutePath)
                    .takeIf { it > 0L } ?: trackDurationMs

                return SavedAudio(
                    absolutePath = targetFile.absolutePath,
                    displayName = displayName,
                    durationMs = measuredDurationMs
                )
            }
        } catch (t: Throwable) {
            targetFile.delete()
            throw t
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun copyVideoFallback(
        context: Context,
        sourceUri: Uri,
        soundsDir: File,
        rawName: String,
        displayName: String
    ): SavedAudio? {
        val ext = rawName.substringAfterLast('.', missingDelimiterValue = "mp4")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .take(8)
            .ifBlank { "mp4" }
        val targetFile = File(soundsDir, "alarm_vid_${UUID.randomUUID()}.$ext")
        return runCatching {
            val input = context.contentResolver.openInputStream(sourceUri) ?: return null
            var totalBytes = 0L
            input.use { stream ->
                targetFile.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_VIDEO_FALLBACK_BYTES) {
                            targetFile.delete()
                            return null
                        }
                        out.write(buffer, 0, read)
                    }
                }
            }
            if (totalBytes == 0L) {
                targetFile.delete()
                return null
            }
            val durationMs = readMediaDurationMs(targetFile.absolutePath)
            if (durationMs <= 0L) {
                targetFile.delete()
                return null
            }
            SavedAudio(
                absolutePath = targetFile.absolutePath,
                displayName = displayName,
                durationMs = durationMs
            )
        }.onFailure {
            targetFile.delete()
        }.getOrNull()
    }

    fun readMediaDurationMs(filePath: String): Long {
        if (filePath.isBlank()) return 0L
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(filePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun deleteFileIfUnused(path: String, remainingPaths: Set<String>) {
        if (path.isBlank() || path in remainingPaths) return
        runCatching {
            val file = File(path)
            if (file.exists() && file.parentFile?.name == DIR_NAME) {
                file.delete()
            }
        }
    }

    private fun resolveDisplayName(
        context: Context,
        uri: Uri,
        fallback: String = "Custom Alarm Sound.mp3"
    ): String {
        val queried = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()

        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    private class NoAudioTrackException(message: String) : IllegalStateException(message)
}
