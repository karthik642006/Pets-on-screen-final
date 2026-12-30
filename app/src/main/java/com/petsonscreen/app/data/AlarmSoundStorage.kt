package com.petsonscreen.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID

object AlarmSoundStorage {
    private const val DIR_NAME = "alarm_sounds"
    private const val MAX_FILE_BYTES = 25L * 1024L * 1024L // 25 MB safety limit

    data class SavedAudio(
        val absolutePath: String,
        val displayName: String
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
                displayName = displayName
            )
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

    private fun resolveDisplayName(context: Context, uri: Uri): String {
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
            ?: "Custom Alarm Sound.mp3"
    }
}
