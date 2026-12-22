package com.atomai

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.database.Cursor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

private data class DownloadDocument(
    val uri: Uri,
    val name: String,
    val mimeType: String,
    val size: Long
)

@Composable
fun DownloadsAccessSection() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("atom-download-access", Context.MODE_PRIVATE) }
    var treeUri by remember { mutableStateOf(prefs.getString("treeUri", null)?.let(Uri::parse)) }
    var documents by remember { mutableStateOf<List<DownloadDocument>>(emptyList()) }
    var status by remember { mutableStateOf("Доступ не выдан") }
    var editing by remember { mutableStateOf<DownloadDocument?>(null) }
    var editorText by remember { mutableStateOf("") }
    var editorName by remember { mutableStateOf("") }
    var showNewFile by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<DownloadDocument?>(null) }
    val scope = rememberCoroutineScope()

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val persisted = runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            persisted.onSuccess {
                treeUri = uri
                prefs.edit().putString("treeUri", uri.toString()).apply()
                status = "Папка подключена"
            }.onFailure {
                status = "Android не разрешил сохранить доступ: ${it.message ?: "выберите папку повторно"}"
            }
        }
    }

    fun refresh() {
        val current = treeUri ?: return
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { listDownloadDocuments(context, current) } }
                .onSuccess { documents = it; status = "Файлов найдено: ${it.size}" }
                .onFailure { status = "Не удалось прочитать папку: ${it.message}" }
        }
    }

    LaunchedEffect(treeUri) { refresh() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Доступ к файлам телефона", style = MaterialTheme.typography.titleMedium)
        Text(
            "Выберите папку «Download / Загрузки». Atom получит доступ только к выбранной папке и её содержимому. Разрешение можно отозвать здесь в любой момент.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { folderPicker.launch(treeUri) }) {
                Text(if (treeUri == null) "Выбрать папку" else "Изменить папку")
            }
            if (treeUri != null) {
                TextButton(onClick = { refresh() }) { Text("Обновить") }
                TextButton(onClick = {
                    treeUri?.let { uri ->
                        runCatching { context.contentResolver.releasePersistableUriPermission(uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
                    }
                    treeUri = null
                    documents = emptyList()
                    prefs.edit().remove("treeUri").apply()
                    status = "Доступ отозван"
                }) { Text("Отозвать") }
            }
        }
        if (treeUri != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Содержимое выбранной папки", style = MaterialTheme.typography.titleSmall)
                TextButton(onClick = { showNewFile = true }) { Text("＋ Новый файл") }
            }
            if (documents.isEmpty()) {
                Text("В папке пока нет файлов или список ещё не обновлён.", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(documents, key = { it.uri.toString() }) { doc ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (isEditableText(doc)) {
                                    scope.launch {
                                        runCatching { withContext(Dispatchers.IO) { readDocumentText(context, doc.uri) } }
                                            .onSuccess { editorText = it; editorName = doc.name; editing = doc }
                                            .onFailure { status = "Не удалось открыть файл: ${it.message}" }
                                    }
                                } else status = "Этот формат доступен для просмотра имени, но не для текстового редактирования."
                            }.padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(doc.name, style = MaterialTheme.typography.bodyMedium)
                                Text("${doc.mimeType} · ${formatDownloadSize(doc.size)}", style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { confirmDelete = doc }) { Text("Удалить") }
                        }
                    }
                }
            }
        }
    }

    editing?.let { doc ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Редактирование файла") },
            text = {
                Column {
                    Text(doc.name, style = MaterialTheme.typography.labelSmall)
                    OutlinedTextField(
                        value = editorText,
                        onValueChange = { editorText = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 8,
                        maxLines = 16
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { writeDocumentText(context, doc.uri, editorText) } }
                            .onSuccess { status = "Файл сохранён"; editing = null; refresh() }
                            .onFailure { status = "Не удалось сохранить: ${it.message}" }
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Отмена") } }
        )
    }

    if (showNewFile) {
        var newName by remember { mutableStateOf("new-file.txt") }
        var newContent by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFile = false },
            title = { Text("Новый текстовый файл") },
            text = {
                Column {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Имя файла") })
                    OutlinedTextField(value = newContent, onValueChange = { newContent = it }, label = { Text("Содержимое") }, modifier = Modifier.fillMaxWidth(), minLines = 4)
                }
            },
            confirmButton = {
                TextButton(enabled = newName.isNotBlank() && !newName.contains("/") && !newName.contains("\\"),
                    onClick = {
                        val parent = treeUri
                        if (parent != null) scope.launch {
                            runCatching { withContext(Dispatchers.IO) { createTextDocument(context, parent, newName.trim(), newContent) } }
                                .onSuccess { status = "Файл создан"; showNewFile = false; refresh() }
                                .onFailure { status = "Не удалось создать файл: ${it.message}" }
                        }
                    }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }) { Text("Отмена") } }
        )
    }

    confirmDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Удалить файл?") },
            text = { Text("Файл «${doc.name}» будет удалён из выбранной папки. Это действие нельзя отменить.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        runCatching { withContext(Dispatchers.IO) { DocumentsContract.deleteDocument(context.contentResolver, doc.uri) } }
                            .onSuccess { status = "Файл удалён"; confirmDelete = null; refresh() }
                            .onFailure { status = "Не удалось удалить файл: ${it.message}" }
                    }
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Отмена") } }
        )
    }
}

private fun listDownloadDocuments(context: Context, treeUri: Uri): List<DownloadDocument> {
    val treeId = DocumentsContract.getTreeDocumentId(treeUri)
    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
    val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE
    )
    val result = mutableListOf<DownloadDocument>()
    context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
        val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
        val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
        val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
        while (cursor.moveToNext()) {
            val id = cursor.getString(idIndex) ?: continue
            val uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
            result.add(DownloadDocument(uri, cursor.getString(nameIndex) ?: "Без имени",
                cursor.getString(mimeIndex) ?: "application/octet-stream",
                if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else 0L))
        }
    }
    return result.sortedBy { it.name.lowercase() }
}

private fun isEditableText(doc: DownloadDocument): Boolean {
    val extension = doc.name.substringAfterLast('.', "").lowercase()
    return doc.mimeType.startsWith("text/") ||
        extension in setOf("txt", "md", "pwn", "inc", "pawn", "json", "ini", "cfg", "xml", "yml", "yaml", "log", "sql", "java", "kt", "cpp", "h", "hpp", "c", "js", "ts", "html", "css", "py", "sh")
}

private const val MAX_DOWNLOAD_TEXT_BYTES = 8 * 1024 * 1024

private fun readDocumentBytes(context: Context, uri: Uri): ByteArray {
    val input = context.contentResolver.openInputStream(uri) ?: error("Файл недоступен")
    input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_DOWNLOAD_TEXT_BYTES) {
                "Файл больше 8 МБ; текстовый просмотр ограничен"
            }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }
}

private fun readDocumentText(context: Context, uri: Uri): String =
    readDocumentBytes(context, uri).toString(Charsets.UTF_8)

private fun writeDocumentText(context: Context, uri: Uri, content: String) {
    val replacement = content.toByteArray(Charsets.UTF_8)
    require(replacement.size <= MAX_DOWNLOAD_TEXT_BYTES) { "Новый текст превышает лимит 8 МБ." }
    val resolver = context.contentResolver
    val previous = readDocumentBytes(context, uri)
    try {
        val output = resolver.openOutputStream(uri, "wt") ?: error("Не удалось открыть файл для записи")
        output.use { it.write(replacement) }
    } catch (failure: Exception) {
        // SAF providers do not guarantee atomic replacement; make a best-effort rollback.
        runCatching {
            resolver.openOutputStream(uri, "wt")?.use { it.write(previous) }
                ?: error("Не удалось восстановить исходное содержимое.")
        }.onFailure { failure.addSuppressed(it) }
        throw failure
    }
}

private fun createTextDocument(context: Context, treeUri: Uri, name: String, content: String) {
    val parentId = DocumentsContract.getTreeDocumentId(treeUri)
    val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentId)
    val fileUri = DocumentsContract.createDocument(context.contentResolver, parentUri, "text/plain", name)
        ?: error("Провайдер не создал файл")
    try {
        writeDocumentText(context, fileUri, content)
    } catch (failure: Exception) {
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, fileUri) }
            .onFailure { failure.addSuppressed(it) }
        throw failure
    }
}

private fun formatDownloadSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format("%.1f МБ", bytes / (1024f * 1024f))
}
