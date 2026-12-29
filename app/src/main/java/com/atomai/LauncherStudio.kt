package com.atomai

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import java.io.File
import java.nio.file.Files
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject

private data class LauncherArchiveReport(
    val file: File,
    val title: String,
    val kind: String,
    val entries: Int,
    val bytes: Long,
    val highlights: List<String>,
    val sample: List<String>,
    val workspace: File? = null
)

private data class StudioFile(val file: File, val relativePath: String, val bytes: Long)

@Composable
fun LauncherStudioScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember(context) { mutableStateOf(loadLauncherReport(context)) }
    var selectedMode by remember { mutableStateOf(if (report?.kind == "APK") "apk" else "source") }
    var status by remember { mutableStateOf("Выберите APK лаунчера или ZIP-архив исходного проекта.") }
    var busy by remember { mutableStateOf(false) }
    var buildRepository by remember(context) { mutableStateOf(AtomGitHubBuildClient.loadRepository(context)) }
    var buildRef by remember(context) { mutableStateOf(AtomGitHubBuildClient.loadRef(context)) }
    var workspaceFiles by remember(report?.workspace) {
        mutableStateOf(report?.workspace?.let { listStudioFiles(it) }.orEmpty())
    }
    var editingFile by remember { mutableStateOf<StudioFile?>(null) }
    var editorText by remember { mutableStateOf("") }
    var editorStatus by remember { mutableStateOf("") }

    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            status = "Копирую и анализирую архив…"
            scope.launch {
                val result = withContext(Dispatchers.IO) { inspectLauncherArchive(context, uri) }
                result.onSuccess { item ->
                    report = item
                    saveLauncherReport(context, item)
                    selectedMode = if (item.kind == "APK") "apk" else "source"
                    workspaceFiles = item.workspace?.let { listStudioFiles(it) }.orEmpty()
                    status = if (item.workspace != null) "Исходники распакованы в изолированную рабочую папку. Оригинал не изменён."
                        else "Первичный анализ APK завершён. Оригинал сохранён без изменений."
                }.onFailure {
                    status = "Не удалось прочитать архив: ${it.message ?: "неизвестная ошибка"}"
                }
                busy = false
            }
        }
    }

    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val current = report?.workspace
        if (uri != null && current != null) {
            busy = true
            status = "Создаю ZIP с изменёнными исходниками…"
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val temporary = File(context.cacheDir, "launcher-export-${System.currentTimeMillis()}.zip")
                        try {
                            ZipOutputStream(temporary.outputStream().buffered()).use { zip ->
                                zipStudioWorkspace(current, zip)
                            }
                            context.contentResolver.openOutputStream(uri).use { output ->
                                requireNotNull(output) { "Не удалось открыть файл для экспорта." }
                                temporary.inputStream().buffered().use { it.copyTo(output) }
                            }
                        } finally {
                            temporary.delete()
                        }
                    }
                }
                status = result.fold({ "Экспорт завершён. ZIP сохранён в выбранное место." }, { "Ошибка экспорта: ${it.message}" })
                busy = false
            }
        }
    }

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AtomPageHeader(
            title = "Launcher Studio",
            subtitle = "Анализ APK · редактура исходников · игровые ресурсы"
        )
        AtomPanel(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Безопасная рабочая среда: оригиналы архивов остаются нетронутыми, все изменения выполняются в отдельной копии.",
                modifier = Modifier.padding(18.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { selectedMode = "apk" }) { Text(if (selectedMode == "apk") "✓ Только APK" else "Только APK") }
            OutlinedButton(onClick = { selectedMode = "source" }) { Text(if (selectedMode == "source") "✓ Исходники" else "Исходники") }
        }
        AtomPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AtomSectionTitle(if (selectedMode == "apk") "Режим: готовый APK" else "Режим: исходный проект")
                Text(
                    if (selectedMode == "apk")
                        "Импорт APK и инвентаризация манифеста, DEX, ресурсов, assets и нативных библиотек."
                    else
                        "Импорт ZIP, безопасная распаковка исходников, просмотр и редактирование текстовых файлов.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(enabled = !busy, onClick = {
                    archivePicker.launch(if (selectedMode == "apk")
                        arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")
                    else arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*"))
                }) { Text(if (busy) "Обработка…" else if (selectedMode == "apk") "Выбрать APK" else "Выбрать ZIP проекта") }
            }
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        report?.let { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text("${item.kind} · ${item.entries} элементов · ${formatStudioBytes(item.bytes)}")
                    item.highlights.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    if (item.workspace != null) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Файлы проекта: ${workspaceFiles.size}", style = MaterialTheme.typography.titleSmall)
                            TextButton(enabled = !busy, onClick = { exportPicker.launch("atom-launcher-edited.zip") }) { Text("Экспорт ZIP") }
                        }
                        AtomPanel(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("Облачная сборка проекта")
                                Text(
                                    "Отправить распакованную рабочую копию в отдельную GitHub-ветку и собрать её на GitHub Actions. Нужен сохранённый GitHub token с правом записи в исходный репозиторий и запуска workflow Atom.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = buildRepository,
                                    onValueChange = { buildRepository = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("GitHub repository (owner/name)") },
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = buildRef,
                                    onValueChange = { buildRef = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("Базовая ветка") },
                                    singleLine = true
                                )
                                Button(
                                    enabled = !busy && buildRepository.isNotBlank() && AtomGitHubBuildClient.hasToken(context),
                                    onClick = {
                                        val root = report?.workspace ?: return@Button
                                        busy = true
                                        status = "Подготавливаю облачную сборку…"
                                        AtomGitHubBuildClient.saveSettings(context, buildRepository, buildRef)
                                        scope.launch {
                                            val result = AtomProjectCloudTransfer.uploadWorkspaceAndDispatch(
                                                context = context,
                                                workspace = root,
                                                repository = buildRepository,
                                                baseRef = buildRef,
                                                profile = "auto",
                                                onProgress = { message -> scope.launch { status = message } }
                                            )
                                            status = result.fold(
                                                onSuccess = { it },
                                                onFailure = { "Ошибка облачной сборки: ${it.message ?: "неизвестная ошибка"}" }
                                            )
                                            busy = false
                                        }
                                    }
                                ) { Text(if (busy) "Сборка выполняется…" else "Отправить и собрать проект") }
                                if (!AtomGitHubBuildClient.hasToken(context)) {
                                    Text("GitHub token ещё не сохранён. Добавьте его в настройках сборки.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        LazyColumn(Modifier.fillMaxWidth().height(250.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(workspaceFiles, key = { it.relativePath }) { entry ->
                                Column(Modifier.fillMaxWidth().clickable {
                                    if (isStudioTextFile(entry.file) && entry.bytes <= 8L * 1024L * 1024L) {
                                        scope.launch {
                                            val loaded = withContext(Dispatchers.IO) { runCatching { entry.file.readText(Charsets.UTF_8) } }
                                            loaded.onSuccess { editorText = it; editingFile = entry; editorStatus = "Изменения сохраняются только в рабочей копии." }
                                                .onFailure { editorStatus = "Не удалось прочитать текст: ${it.message}" }
                                        }
                                    } else {
                                        editorStatus = "Файл доступен в рабочей папке, но не подходит для безопасного текстового редактирования."
                                    }
                                }.padding(horizontal = 10.dp, vertical = 9.dp)) {
                                    Text(entry.relativePath, style = MaterialTheme.typography.bodyMedium)
                                    Text(formatStudioBytes(entry.bytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxWidth().height(180.dp)) {
                            items(item.sample) { path -> Text(path, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }
        if (editorStatus.isNotBlank()) Text(editorStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AtomSectionTitle("APK: следующий этап")
                Text("Сейчас APK анализируется без изменения. Для изменения ресурсов и кода потребуется подключить декомпилятор/сборщик, проверку подписи и отдельный процесс перепаковки. Простое редактирование ZIP-содержимого не создаёт рабочий APK.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AtomSectionTitle("Игровые ресурсы")
                Text("Планируется форматно-зависимый просмотр и редактура карт, текстур, моделей, скинов и кеша. Форматы проверяются по конкретному клиенту и версии игры.", style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AtomSectionTitle("Портирование на iPhone")
                Text("Это отдельная iOS-реализация, а не конвертация APK. Для сборки нужны совместимый iOS-код, macOS/Xcode и подпись Apple.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    editingFile?.let { entry ->
        AlertDialog(
            onDismissRequest = { editingFile = null },
            title = { Text(entry.relativePath) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Редактируется рабочая копия. Оригинальный архив не затрагивается.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = editorText, onValueChange = { editorText = it }, modifier = Modifier.fillMaxWidth(), minLines = 8, maxLines = 16)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val workspaceRoot = report?.workspace
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                requireNotNull(workspaceRoot) { "Рабочая папка больше недоступна." }
                                saveStudioTextFile(workspaceRoot, entry.file, editorText)
                            }
                        }
                        result.onSuccess {
                            status = "Сохранено: ${entry.relativePath}"
                            workspaceFiles = report?.workspace?.let { listStudioFiles(it) }.orEmpty()
                            editingFile = null
                        }.onFailure { editorStatus = "Ошибка сохранения: ${it.message}" }
                    }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editingFile = null }) { Text("Отмена") } }
        )
    }
}

private const val LAUNCHER_STUDIO_PREFS = "atom-launcher-studio"
private const val LAUNCHER_STUDIO_REPORT_KEY = "active_report"

private fun saveLauncherReport(context: Context, report: LauncherArchiveReport) {
    val value = JSONObject()
        .put("archive_path", report.file.absolutePath)
        .put("title", report.title)
        .put("kind", report.kind)
        .put("entries", report.entries)
        .put("bytes", report.bytes)
        .put("highlights", JSONArray(report.highlights))
        .put("sample", JSONArray(report.sample))
        .put("workspace_path", report.workspace?.absolutePath ?: JSONObject.NULL)
    context.getSharedPreferences(LAUNCHER_STUDIO_PREFS, Context.MODE_PRIVATE)
        .edit().putString(LAUNCHER_STUDIO_REPORT_KEY, value.toString()).apply()
}

private fun loadLauncherReport(context: Context): LauncherArchiveReport? = runCatching {
    val raw = context.getSharedPreferences(LAUNCHER_STUDIO_PREFS, Context.MODE_PRIVATE)
        .getString(LAUNCHER_STUDIO_REPORT_KEY, null)
    if (raw == null) {
        null
    } else {
        val value = JSONObject(raw)
        val archive = File(value.getString("archive_path"))
        if (!archive.isFile) {
            null
        } else {
            val workspacePath = value.optString("workspace_path").takeIf { it.isNotBlank() && it != "null" }
            val workspace = workspacePath?.let { File(it) }?.takeIf { it.isDirectory }
            fun strings(key: String): List<String> {
                val array = value.optJSONArray(key) ?: return emptyList()
                return (0 until array.length()).map { array.optString(it) }
            }
            LauncherArchiveReport(
                file = archive,
                title = value.optString("title", archive.name),
                kind = value.optString("kind", "ZIP исходников"),
                entries = value.optInt("entries"),
                bytes = value.optLong("bytes", archive.length()),
                highlights = strings("highlights"),
                sample = strings("sample"),
                workspace = workspace
            )
        }
    }
}.getOrNull()

private fun inspectLauncherArchive(context: Context, uri: Uri): Result<LauncherArchiveReport> = runCatching {
    val name = queryStudioDisplayName(context, uri)
    val extension = name.substringAfterLast('.', "").lowercase()
    require(extension == "apk" || extension == "zip") { "Поддерживаются APK и ZIP-архивы." }
    val directory = File(context.filesDir, "launcher-studio/imports").apply { mkdirs() }
    val target = File(directory, "${System.currentTimeMillis()}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
    try {
        context.contentResolver.openInputStream(uri).use { input ->
        requireNotNull(input) { "Android не предоставил доступ к выбранному файлу." }
        target.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                require(total <= MAX_STUDIO_ARCHIVE_BYTES) { "Архив превышает лимит 512 МБ." }
                output.write(buffer, 0, count)
            }
        }
    }
    require(target.length() > 0L) { "Выбранный файл пуст." }
    ZipFile(target).use { zip ->
        val entries = zip.entries().asSequence().toList()
        require(entries.size <= MAX_STUDIO_ENTRIES) { "В архиве слишком много элементов." }
        val paths = entries.map { it.name }
        val isApk = extension == "apk"
        val highlights = if (isApk) listOf(
            if (paths.any { it == "AndroidManifest.xml" }) "AndroidManifest.xml найден" else "AndroidManifest.xml не найден",
            "${paths.count { it.matches(Regex("classes(\\d*)\\.dex")) }} DEX-файлов",
            "${paths.count { it.startsWith("res/") }} элементов в res/",
            "${paths.count { it.startsWith("assets/") }} элементов в assets/",
            "${paths.count { it.startsWith("lib/") }} нативных библиотек"
        ) else listOf(
            if (paths.any { it.endsWith("settings.gradle") || it.endsWith("settings.gradle.kts") }) "Gradle settings найден" else "Gradle settings не найден",
            if (paths.any { it.endsWith("build.gradle") || it.endsWith("build.gradle.kts") }) "Gradle build-файл найден" else "Gradle build-файл не найден",
            "${paths.count { it.contains("/src/") || it.startsWith("src/") }} файлов/путей исходников",
            "${paths.count { it.contains("AndroidManifest.xml") }} AndroidManifest.xml"
        )
        val workspace = if (isApk) null else File(context.filesDir, "launcher-studio/workspaces/${System.currentTimeMillis()}").apply { mkdirs() }
            if (workspace != null) {
                try {
                    extractStudioZip(target, workspace)
                } catch (failure: Exception) {
                    workspace.deleteRecursively()
                    throw failure
                }
            }
            LauncherArchiveReport(target, name, if (isApk) "APK" else "ZIP исходников", entries.size, target.length(), highlights, paths.take(80), workspace)
        }
    } catch (failure: Exception) {
        target.delete()
        throw failure
    }
}

private const val MAX_STUDIO_ARCHIVE_BYTES = 512L * 1024L * 1024L
private const val MAX_STUDIO_EXTRACTED_BYTES = 1024L * 1024L * 1024L
private const val MAX_STUDIO_ENTRIES = 20000
private const val MAX_STUDIO_FILE_BYTES = 64L * 1024L * 1024L

private fun extractStudioZip(archive: File, destination: File) {
    val root = destination.canonicalFile
    var extracted = 0L
    var count = 0
    val seenFiles = mutableSetOf<String>()
    ZipInputStream(archive.inputStream().buffered()).use { input ->
        while (true) {
            val entry = input.nextEntry ?: break
            count++
            require(count <= MAX_STUDIO_ENTRIES) { "Превышен лимит количества файлов." }
            val normalizedName = entry.name.replace('\\', '/')
            val segments = normalizedName.trimEnd('/').split('/')
            require(normalizedName.isNotBlank() && !normalizedName.startsWith("/") &&
                normalizedName.length <= 1024 &&
                segments.all { segment ->
                    segment.isNotBlank() && segment != "." && segment != ".." &&
                        segment.length <= 255 && segment.none { it.isISOControl() }
                }) { "В архиве обнаружен небезопасный или неоднозначный путь." }
            val output = File(root, normalizedName).canonicalFile
            require(output.path.startsWith(root.path + File.separator)) { "В архиве обнаружен небезопасный путь." }
            val normalizedPath = output.relativeTo(root).invariantSeparatorsPath
            if (!entry.isDirectory) {
                require(seenFiles.add(normalizedPath)) { "В архиве повторяется файл: $normalizedPath." }
            }
            if (entry.isDirectory) {
                require(!seenFiles.contains(normalizedPath)) { "Путь одновременно обозначен как файл и папка: $normalizedPath." }
                output.mkdirs()
            } else {
                output.parentFile?.mkdirs()
                var fileBytes = 0L
                output.outputStream().buffered().use { stream ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        fileBytes += read
                        extracted += read
                        require(fileBytes <= MAX_STUDIO_FILE_BYTES) { "Файл в архиве превышает лимит 64 МБ." }
                        require(extracted <= MAX_STUDIO_EXTRACTED_BYTES) { "Распакованный проект превышает лимит 1 ГБ." }
                        stream.write(buffer, 0, read)
                    }
                }
            }
            input.closeEntry()
        }
    }
}

private fun saveStudioTextFile(root: File, target: File, content: String) {
    val bytes = content.toByteArray(Charsets.UTF_8)
    require(bytes.size <= 8 * 1024 * 1024) { "Редактор ограничен 8 МБ на файл." }
    val canonicalRoot = root.canonicalFile
    val canonicalTarget = target.canonicalFile
    require(canonicalTarget.path.startsWith(canonicalRoot.path + File.separator)) {
        "Файл находится вне рабочей папки."
    }
    val temporary = File(canonicalTarget.parentFile, ".${canonicalTarget.name}.atom-tmp")
    try {
        temporary.outputStream().buffered().use { it.write(bytes) }
        try {
            Files.move(temporary.toPath(), canonicalTarget.toPath(),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(temporary.toPath(), canonicalTarget.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        temporary.delete()
    }
}

private fun listStudioFiles(root: File): List<StudioFile> {
    if (!root.exists()) return emptyList()
    return root.walkTopDown().filter { it.isFile }.take(5000).map {
        StudioFile(it, it.relativeTo(root).invariantSeparatorsPath, it.length())
    }.toList()
}

private fun isStudioTextFile(file: File): Boolean {
    val ext = file.extension.lowercase()
    return ext in setOf("kt", "kts", "java", "xml", "gradle", "properties", "pro", "txt", "md", "json", "yml", "yaml", "toml", "pwn", "inc", "cpp", "h", "c", "swift", "plist", "html", "css", "js", "ts")
}

private fun zipStudioWorkspace(root: File, zip: ZipOutputStream) {
    root.walkTopDown().filter { it.isFile }.forEach { file ->
        val relative = file.relativeTo(root).invariantSeparatorsPath
        zip.putNextEntry(ZipEntry(relative))
        file.inputStream().buffered().use { it.copyTo(zip) }
        zip.closeEntry()
    }
}

private fun queryStudioDisplayName(context: Context, uri: Uri): String {
    var result = "launcher-import"
    context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (index >= 0) result = cursor.getString(index) ?: result
        }
    }
    return result
}

private fun formatStudioBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "${"%.1f".format(bytes / (1024.0 * 1024.0))} МБ"
    bytes >= 1024L -> "${"%.1f".format(bytes / 1024.0)} КБ"
    else -> "$bytes Б"
}
