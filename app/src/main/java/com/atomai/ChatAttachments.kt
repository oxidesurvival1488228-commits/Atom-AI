package com.atomai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class PendingAttachment(
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String
)

suspend fun copyChatAttachment(context: Context, uri: Uri): PendingAttachment =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
        val safeName = displayName.replace(Regex("[^A-Za-z0-9._ -]"), "_")
        val directory = File(context.filesDir, "chat-attachments").apply { mkdirs() }
        val destination = File(directory, "${UUID.randomUUID()}_$safeName")
        try {
            resolver.openInputStream(uri)?.use { input ->
                destination.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                    }
                    output.flush()
                }
            } ?: error("Не удалось открыть выбранный файл")
        } catch (error: Throwable) {
            destination.delete()
            throw error
        }
        PendingAttachment(
            displayName = displayName,
            mimeType = resolver.getType(uri) ?: "application/octet-stream",
            sizeBytes = destination.length(),
            localPath = destination.absolutePath
        )
    }

fun formatAttachmentSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format("%.1f МБ", bytes / (1024f * 1024f))
}
