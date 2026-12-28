package com.atomai

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
        title = "SINGULARITY Core",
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
        title = "SINGULARITY Code",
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
        title = "SINGULARITY Vision",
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
    onOpenCloudSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
    firstRun: Boolean = false,
    initialSelectedModelId: String = "atom-mini"
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeDownload by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 260),
        label = "model-download-progress"
    )
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedArtifactId by remember(initialSelectedModelId) { mutableStateOf(initialSelectedModelId) }
    var importTarget by remember { mutableStateOf<ModelArtifact?>(null) }

    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = importTarget
        if (uri != null && target != null) {
            scope.launch {
                runCatching { importModelFile(context, uri, target) }
                    .onSuccess {
                        status = "${target.title}: файл проверен и готов."
                        onSelectModel(target.id)
                    }
                    .onFailure { error = it.message ?: "Не удалось импортировать модель." }
                importTarget = null
            }
        }
    }

    val selectedArtifact = modelArtifacts.firstOrNull { it.id == selectedArtifactId } ?: modelArtifacts.first()
    val selectedFile = File(context.filesDir, "models/${selectedArtifact.id}.litertlm")
    val selectedInstalled = selectedFile.isFile && selectedFile.length() == selectedArtifact.expectedBytes

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (firstRun) {
            AtomPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SingularityBlackHole(Modifier.size(116.dp), active = true)
                    Text("SINGULARITY  /  INITIALIZATION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, letterSpacing = 2.sp)
                    Text("Выберите интеллект системы.", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Выберите вычислительное ядро. SINGULARITY загрузит его на устройство, проверит целостность и только после этого откроет рабочее пространство.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("01", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Выбор модели")
                        Text("—")
                        Text("02", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Загрузка")
                        Text("—")
                        Text("03", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        Text("Проверка")
                    }
                    OutlinedButton(onClick = onOpenCloudSettings, modifier = Modifier.fillMaxWidth()) {
                        Text("Подключить облачный интеллект вместо загрузки модели")
                    }
                }
            }
        } else {
            AtomPageHeader(title = "Модели", subtitle = "Локальные модели · загрузка, проверка и управление")
            Text(
                "Модели хранятся на устройстве. Перед активацией SINGULARITY проверяет размер и SHA-256.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        modelArtifacts.forEach { artifact ->
            val installedFile = File(context.filesDir, "models/${artifact.id}.litertlm")
            val installed = installedFile.isFile && installedFile.length() == artifact.expectedBytes
            val needsReplacement = installedFile.isFile && !installed
            val selected = selectedArtifactId == artifact.id
            AtomPanel(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(artifact.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                if (artifact.supportsImages) "Локальное ядро · обработка изображений"
                                else if (artifact.id == "atom-code") "Локальное ядро · программирование"
                                else "Локальное универсальное ядро",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (installed) {
                            Text("УСТАНОВЛЕНА", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        } else if (selected) {
                            Text("ВЫБРАНА", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        "${formatModelSize(artifact.expectedBytes)} · ${artifact.licenseName}" +
                            if (artifact.supportsImages) " · Работа с изображениями" else " · Текстовая модель",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (needsReplacement) {
                        Text("Найдена неполная или старая версия файла. Новая загрузка заменит её только после проверки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (activeDownload == artifact.id) {
                        LinearProgressIndicator(progress = { animatedProgress }, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(progress = { animatedProgress }, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Column(Modifier.weight(1f)) {
                                Text("Загрузка модели · ${(animatedProgress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Text("Файл проверяется перед установкой", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    if (installed) {
                        Button(
                            enabled = activeDownload == null,
                            onClick = { onSelectModel(artifact.id) }
                        ) { Text(if (firstRun) "Использовать эту модель" else "Активировать") }
                    } else if (artifact.gated) {
                        OutlinedButton(
                            enabled = activeDownload == null,
                            onClick = {
                                importTarget = artifact
                                importPicker.launch(arrayOf("application/octet-stream", "*/*"))
                            }
                        ) { Text("Импортировать проверенный файл") }
                        TextButton(onClick = {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(artifact.modelPage)))
                        }) { Text("Открыть страницу модели и принять лицензию") }
                    } else {
                        OutlinedButton(
                            enabled = activeDownload == null,
                            onClick = { selectedArtifactId = artifact.id }
                        ) { Text(if (selected) "Выбрана" else "Выбрать модель") }
                    }
                }
            }
        }

        if (!selectedInstalled && !selectedArtifact.gated) {
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = activeDownload == null,
                onClick = {
                    val artifact = selectedArtifact
                    activeDownload = artifact.id
                    progress = 0f
                    error = null
                    status = null
                    scope.launch {
                        runCatching {
                            downloadModel(context, artifact) { value -> progress = value }
                        }.onSuccess {
                            status = "${artifact.title}: загрузка и проверка завершены. Запускаю Atom…"
                            onSelectModel(artifact.id)
                        }.onFailure {
                            error = it.message ?: "Ошибка загрузки модели."
                        }
                        activeDownload = null
                    }
                }
            ) {
                Text(if (firstRun) "Скачать ${selectedArtifact.title} и начать" else "Скачать выбранную модель")
            }
        } else if (selectedInstalled) {
            Button(modifier = Modifier.fillMaxWidth(), onClick = { onSelectModel(selectedArtifact.id) }) {
                Text("Продолжить с ${selectedArtifact.title}")
            }
        }
        status?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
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
