package com.atomai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class ModelArtifact(
    val id: String,
    val title: String,
    val baseModel: String,
    val fileName: String,
    val downloadUrl: String,
    val expectedBytes: Long,
    val sha256: String,
    val licenseName: String,
    val gated: Boolean = false,
    val supportsImages: Boolean = false,
    val modelPage: String
)

private val modelArtifacts = listOf(
    ModelArtifact(
        id = "atom-mini",
        title = "Atom Mini",
        baseModel = "Qwen2.5-1.5B-Instruct",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        expectedBytes = 1597922856L,
        sha256 = "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e",
        licenseName = "Apache 2.0",
        modelPage = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct"
    ),
    ModelArtifact(
        id = "atom-code",
        title = "Atom Code",
        baseModel = "Qwen2.5-Coder-3B-Instruct",
        fileName = "Qwen2.5_Coder_3B_It.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-Coder-3B-Instruct/resolve/main/Qwen2.5_Coder_3B_It.litertlm",
        expectedBytes = 3433083824L,
        sha256 = "78d23da074383f52f852b945b8090870e6c9dded02a842f535ee3ccb9e2874f3",
        licenseName = "Apache 2.0",
        modelPage = "https://huggingface.co/litert-community/Qwen2.5-Coder-3B-Instruct"
    ),
    ModelArtifact(
        id = "atom-max-4",
        title = "Atom Max 4.0",
        baseModel = "Gemma 4 E4B",
        fileName = "gemma-4-E4B-it.litertlm",
        downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        expectedBytes = 3486040064L,
        sha256 = "5fe10535721076d52470ace26f54952b1648fbbaf5e56f707e5432a74dc5bd1d",
        licenseName = "Apache 2.0",
        supportsImages = true,
        modelPage = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm"
    )
)

@Composable
fun ModelManagerScreen(
    onSelectModel: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeDownload by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var importTarget by remember { mutableStateOf<ModelArtifact?>(null) }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = importTarget
        if (uri != null && target != null) {
            scope.launch {
                runCatching { importModelFile(context, uri, target) }
                    .onSuccess { status = "${target.title}: модель импортирована и проверена." }
                    .onFailure { error = it.message ?: "Не удалось импортировать модель." }
                importTarget = null
            }
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AtomPageHeader(title = "Модели", subtitle = "Локальные модели · загрузка, проверка и управление")
        Text(
            "Загрузка выполняется по HTTPS в закрытое хранилище приложения. Перед активацией проверяется SHA-256.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        modelArtifacts.forEach { artifact ->
            val installedFile = File(context.filesDir, "models/${artifact.id}.litertlm")
            val installed = installedFile.isFile && installedFile.length() == artifact.expectedBytes
            val needsReplacement = installedFile.isFile && !installed
            AtomPanel(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(artifact.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text(artifact.baseModel, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "${formatModelSize(artifact.expectedBytes)} · ${artifact.licenseName}" +
                            if (artifact.supportsImages) " · Анализ изображений" else " · Текстовая модель",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (needsReplacement) {
                        Text(
                            "Найдена старая или неполная версия файла. Загрузите Qwen, чтобы безопасно заменить её.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (activeDownload == artifact.id) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text("${(progress * 100).toInt()}% · загрузка и проверка", style = MaterialTheme.typography.labelSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (installed) {
                            Button(onClick = { onSelectModel(artifact.id) }) { Text("Использовать") }
                        } else if (artifact.gated) {
                            TextButton(onClick = {
                                importTarget = artifact
                                importPicker.launch(arrayOf("application/octet-stream", "*/*"))
                            }) { Text("Импортировать файл") }
                        } else {
                            Button(
                                enabled = activeDownload == null,
                                onClick = {
                                    activeDownload = artifact.id
                                    progress = 0f
                                    error = null
                                    status = null
                                    scope.launch {
                                        runCatching {
                                            downloadModel(context, artifact) { value -> progress = value }
                                        }.onSuccess {
                                            status = "${artifact.title}: загрузка и проверка завершены."
                                        }.onFailure {
                                            error = it.message ?: "Ошибка загрузки модели."
                                        }
                                        activeDownload = null
                                    }
                                }
                            ) { Text(if (needsReplacement) "Заменить модель" else "Загрузить") }
                        }
                    }
                    if (artifact.gated) {
                        TextButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(artifact.modelPage)))
                        }) { Text("Открыть страницу модели и принять лицензию") }
                        Text(
                            "Для Gemma требуется принять условия лицензии Hugging Face в браузере, затем скачать файл вручную и импортировать его сюда.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

private suspend fun downloadModel(
    context: Context,
    artifact: ModelArtifact,
    onProgress: (Float) -> Unit
) = withContext(Dispatchers.IO) {
    val directory = File(context.filesDir, "models").apply { mkdirs() }
    val destination = File(directory, "${artifact.id}.litertlm")
    val temporary = File(directory, "${artifact.id}.litertlm.part")
    temporary.delete()
    ensureModelStorage(directory, artifact.expectedBytes)
    val connection = (URL(artifact.downloadUrl).openConnection() as HttpURLConnection).apply {
        connectTimeout = 30_000
        readTimeout = 90_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "AtomAI-Android")
    }
    try {
        connection.connect()
        if (connection.responseCode !in 200..299) {
            error("Сервер вернул HTTP ${connection.responseCode}.")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        var received = 0L
        BufferedInputStream(connection.inputStream).use { input ->
            FileOutputStream(temporary).use { output ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    received += count
                    onProgress((received.toFloat() / artifact.expectedBytes).coerceIn(0f, 1f))
                }
                output.fd.sync()
            }
        }
        if (received != artifact.expectedBytes) {
            error("Размер файла не совпал: получено $received байт, ожидалось ${artifact.expectedBytes}.")
        }
        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
        if (!actualHash.equals(artifact.sha256, ignoreCase = true)) {
            error("SHA-256 не совпал. Файл отклонён.")
        }
        promoteVerifiedModel(temporary, destination)
    } catch (error: Exception) {
        temporary.delete()
        throw error
    } finally {
        connection.disconnect()
    }
}

private suspend fun importModelFile(context: Context, uri: Uri, artifact: ModelArtifact) =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val destinationDir = File(context.filesDir, "models").apply { mkdirs() }
        val temporary = File(destinationDir, "${artifact.id}.import.part")
        val destination = File(destinationDir, "${artifact.id}.litertlm")
        temporary.delete()
        ensureModelStorage(destinationDir, artifact.expectedBytes)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(temporary).use { output ->
                    val buffer = ByteArray(1024 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        received += count
                    }
                    output.fd.sync()
                }
            } ?: error("Не удалось открыть выбранный файл.")
            if (received != artifact.expectedBytes) {
                error("Размер файла не совпал с ожидаемым.")
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualHash.equals(artifact.sha256, ignoreCase = true)) {
                error("SHA-256 не совпал. Файл отклонён.")
            }
            promoteVerifiedModel(temporary, destination)
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }

private fun ensureModelStorage(directory: File, requiredBytes: Long) {
    val available = StatFs(directory.absolutePath).availableBytes
    val safetyReserve = 256L * 1024L * 1024L
    if (available < requiredBytes + safetyReserve) {
        error(
            "Недостаточно свободной памяти. Нужно примерно ${formatModelSize(requiredBytes + safetyReserve)}, " +
                "доступно ${formatModelSize(available)}. Освободите место и повторите."
        )
    }
}

/** Replace an installed model only after the new file has passed size and SHA-256 checks. */
private fun promoteVerifiedModel(temporary: File, destination: File) {
    val backup = File(destination.parentFile, destination.name + ".backup")
    backup.delete()
    val hadPrevious = destination.exists()
    if (hadPrevious && !destination.renameTo(backup)) {
        error("Не удалось безопасно подготовить замену установленной модели.")
    }
    if (!temporary.renameTo(destination)) {
        if (hadPrevious) backup.renameTo(destination)
        error("Не удалось сохранить проверенную модель. Предыдущая версия сохранена.")
    }
    backup.delete()
}

private fun formatModelSize(bytes: Long): String =
    String.format("%.2f GB", bytes / 1_000_000_000.0)
