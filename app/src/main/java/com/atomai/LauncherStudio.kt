package com.atomai

import android.content.Context
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import java.util.zip.ZipFile

private data class LauncherArchiveReport(
    val file: File,
    val title: String,
    val kind: String,
    val entries: Int,
    val bytes: Long,
    val highlights: List<String>,
    val sample: List<String>
)

@Composable
fun LauncherStudioScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedMode by remember { mutableStateOf("apk") }
    var report by remember { mutableStateOf<LauncherArchiveReport?>(null) }
    var status by remember { mutableStateOf("Выберите APK лаунчера или ZIP-архив исходного проекта.") }
    var busy by remember { mutableStateOf(false) }

    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            busy = true
            status = "Копирую и анализирую архив…"
            scope.launch {
                val result = withContext(Dispatchers.IO) { inspectLauncherArchive(context, uri) }
                result.onSuccess {
                    report = it
                    selectedMode = if (it.kind == "APK") "apk" else "source"
                    status = "Первичный анализ завершён. Оригинал сохранён без изменений."
                }.onFailure {
                    status = "Не удалось прочитать архив: ${it.message ?: "неизвестная ошибка"}"
                }
                busy = false
            }
        }
    }

    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Atom Launcher Studio", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Рабочая мастерская для Android-лаунчеров и игровых ресурсов. Начните с APK или архива исходного проекта.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { selectedMode = "apk" }) { Text(if (selectedMode == "apk") "✓ Только APK" else "Только APK") }
            OutlinedButton(onClick = { selectedMode = "source" }) { Text(if (selectedMode == "source") "✓ Исходники" else "Исходники") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (selectedMode == "apk") "Режим: анализ готового APK" else "Режим: исходный проект", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (selectedMode == "apk")
                        "Выберите APK. Studio сохранит копию и проверит состав архива: манифест, DEX, ресурсы, assets и библиотеки."
                    else
                        "Выберите ZIP с проектом. Studio проверит Gradle-файлы, структуру исходников, ресурсы и конфигурацию сборки.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedButton(
                    enabled = !busy,
                    onClick = {
                        archivePicker.launch(
                            if (selectedMode == "apk")
                                arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*")
                            else
                                arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream", "*/*")
                        )
                    }
                ) { Text(if (busy) "Анализ…" else if (selectedMode == "apk") "Выбрать APK" else "Выбрать ZIP проекта") }
            }
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
        report?.let { item ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                    Text("${item.kind} · ${item.entries} элементов · ${formatStudioBytes(item.bytes)}")
                    Text("Найдено:", style = MaterialTheme.typography.titleSmall)
                    item.highlights.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    Text("Примеры файлов:", style = MaterialTheme.typography.titleSmall)
                    LazyColumn(Modifier.fillMaxWidth().height(180.dp)) {
                        items(item.sample) { path -> Text(path, style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(onClick = {
                        report = null
                        status = "Архив закрыт. Сохранённая копия останется в рабочей папке Atom."
                    }) { Text("Закрыть анализ") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Игровые ресурсы", style = MaterialTheme.typography.titleMedium)
                Text("Следующий этап: просмотр и редактирование текстур, моделей, карт, кеша и архивов с предварительным просмотром и резервными копиями.", style = MaterialTheme.typography.bodySmall)
                Text("Поддержка форматов будет определяться по реальным файлам проекта — универсального формата кеша для всех CRMP/SA-MP лаунчеров нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Портирование на iPhone", style = MaterialTheme.typography.titleMedium)
                Text("Отдельный iOS-проект с адаптацией интерфейса и логики. Это не простая конвертация APK: нужны совместимый исходный код, iOS-инструменты сборки, macOS/Xcode и подпись Apple.", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (report != null) {
            Text("Пока доступен безопасный первичный анализ. Изменение APK, декомпиляция и повторная сборка ещё не подключены.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun inspectLauncherArchive(context: Context, uri: Uri): Result<LauncherArchiveReport> = runCatching {
    val name = queryStudioDisplayName(context, uri)
    val extension = name.substringAfterLast('.', "").lowercase()
    require(extension == "apk" || extension == "zip") { "Поддерживаются APK и ZIP-архивы исходников." }
    val directory = File(context.filesDir, "launcher-studio/imports").apply { mkdirs() }
    val target = File(directory, "${System.currentTimeMillis()}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
    context.contentResolver.openInputStream(uri).use { input ->
        requireNotNull(input) { "Android не предоставил доступ к выбранному файлу." }
        target.outputStream().use { output -> input.copyTo(output) }
    }
    require(target.length() > 0L) { "Выбранный файл пуст." }
    require(target.length() <= 1024L * 1024L * 1024L) { "Файл превышает лимит первичного импорта 1 ГБ." }
    ZipFile(target).use { zip ->
        val entries = zip.entries().asSequence().toList()
        val paths = entries.map { it.name }
        val isApk = extension == "apk"
        val highlights = if (isApk) {
            listOf(
                if (paths.any { it == "AndroidManifest.xml" }) "AndroidManifest.xml найден" else "AndroidManifest.xml не найден",
                "${paths.count { it.matches(Regex("classes(\\\\d*)\\\\.dex")) }} DEX-файлов",
                "${paths.count { it.startsWith("res/") }} элементов в res/",
                "${paths.count { it.startsWith("assets/") }} элементов в assets/",
                "${paths.count { it.startsWith("lib/") }} нативных библиотек"
            )
        } else {
            listOf(
                if (paths.any { it.endsWith("settings.gradle") || it.endsWith("settings.gradle.kts") }) "Gradle settings найден" else "Gradle settings не найден",
                if (paths.any { it.endsWith("build.gradle") || it.endsWith("build.gradle.kts") }) "Gradle build-файл найден" else "Gradle build-файл не найден",
                "${paths.count { it.contains("/src/") || it.startsWith("src/") }} файлов/путей исходников",
                "${paths.count { it.contains("AndroidManifest.xml") }} AndroidManifest.xml"
            )
        }
        LauncherArchiveReport(
            file = target,
            title = name,
            kind = if (isApk) "APK" else "ZIP исходников/ресурсов",
            entries = entries.size,
            bytes = target.length(),
            highlights = highlights,
            sample = paths.take(80)
        )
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
