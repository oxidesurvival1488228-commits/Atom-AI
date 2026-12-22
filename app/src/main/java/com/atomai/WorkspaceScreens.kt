package com.atomai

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.atomai.data.AppSettingsEntity
import com.atomai.data.AtomRepository
import com.atomai.data.ChatEntity
import com.atomai.data.AttachmentEntity
import kotlinx.coroutines.launch

@Composable
fun ChatHistoryScreen(
    repository: AtomRepository,
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val chats by repository.observeAllChats().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var pendingDelete by remember { mutableStateOf<ChatEntity?>(null) }

    Column(modifier.fillMaxSize().padding(18.dp)) {
        Text("История чатов", style = MaterialTheme.typography.headlineSmall)
        Text("Все переписки, включая чаты внутри проектов.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        if (chats.isEmpty()) {
            Text("История пока пуста.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chats, key = { it.id }) { chat ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenChat(chat.id) }.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(chat.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${chat.modelId} · ${if (chat.projectId == null) "Личный чат" else "Проект"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { pendingDelete = chat }) { Text("Удалить") }
                    }
                }
            }
        }
    }

    pendingDelete?.let { chat ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Удалить переписку?") },
            text = { Text("Чат «${chat.title}» и его сообщения будут удалены. Файлы проекта останутся в проекте.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch { repository.deleteChat(chat.id) }
                    pendingDelete = null
                }) { Text("Удалить") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Отмена") } }
        )
    }
}

@Composable
fun FileLibraryScreen(
    repository: AtomRepository,
    modifier: Modifier = Modifier
) {
    val files by repository.observeAllFiles().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxSize().padding(18.dp)) {
        Text("Библиотека файлов", style = MaterialTheme.typography.headlineSmall)
        Text("Файлы, добавленные в проекты и сообщения.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        if (files.isEmpty()) {
            Text("Библиотека пока пуста. Добавляйте документы в проектах или к сообщениям.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.id }) { file ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            FileLibraryRow(file)
                        }
                        TextButton(onClick = { scope.launch { repository.deleteAttachment(file.id) } }) {
                            Text("Удалить")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileLibraryRow(file: AttachmentEntity) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(file.displayName, style = MaterialTheme.typography.titleSmall)
        Text(
            "${file.mimeType} · ${formatLibraryBytes(file.sizeBytes)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SettingsScreen(
    repository: AtomRepository,
    darkTheme: Boolean,
    themeMode: String,
    visualizationsEnabled: Boolean,
    onVisualizationsChange: (Boolean) -> Unit,
    onThemeChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val stored by repository.observeSettings().collectAsState(initial = null)
    val settings = stored ?: AppSettingsEntity()
    val scope = rememberCoroutineScope()
    var systemPrompt by remember(settings.systemPrompt) { mutableStateOf(settings.systemPrompt) }
    var temperature by remember(settings.temperature) { mutableStateOf(settings.temperature) }
    var contextLength by remember(settings.contextLength) { mutableStateOf(settings.contextLength.toFloat()) }
    var threads by remember(settings.threads) { mutableStateOf(settings.threads.toFloat()) }
    var rollover by remember(settings.rolloverThresholdPercent) { mutableStateOf(settings.rolloverThresholdPercent.toFloat()) }

    Column(modifier.fillMaxSize().padding(18.dp)) {
        Text("Настройки", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        DownloadsAccessSection()
        Spacer(Modifier.height(18.dp))
        Text("Визуализации в чате", style = MaterialTheme.typography.titleMedium)
        Text("Разрешить Atom добавлять в ответы изображения, графики, диаграммы и схемы, когда это действительно помогает.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (visualizationsEnabled) "Включено" else "Выключено", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = visualizationsEnabled, onCheckedChange = onVisualizationsChange)
        }
        Spacer(Modifier.height(14.dp))
        Text("Оформление", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("light" to "Светлая", "black" to "Чёрная", "original" to "Оригинальная").forEach { (mode, label) ->
                TextButton(onClick = { onThemeChange(mode) }) {
                    Text(if (themeMode == mode) "● $label" else label)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text("Temperature: ${"%.2f".format(temperature)}")
        Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f)
        Spacer(Modifier.height(8.dp))
        Text("Контекст: ${contextLength.toInt()} токенов")
        Slider(
            value = contextLength,
            onValueChange = { contextLength = it },
            valueRange = 2048f..32768f,
            steps = 5
        )
        Spacer(Modifier.height(8.dp))
        Text("Потоки CPU: ${threads.toInt()}")
        Slider(value = threads, onValueChange = { threads = it }, valueRange = 1f..8f, steps = 6)
        Spacer(Modifier.height(8.dp))
        Text("Автоперенос контекста: ${rollover.toInt()}%")
        Slider(value = rollover, onValueChange = { rollover = it }, valueRange = 60f..90f, steps = 5)
        Spacer(Modifier.height(12.dp))
        Text("Персональные инструкции Atom", style = MaterialTheme.typography.titleMedium)
        Text(
            "Постоянные правила для всех новых чатов: стиль ответа, язык, формат, приоритеты и запреты. " +
                "Инструкции проекта имеют дополнительный приоритет внутри выбранного проекта.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = systemPrompt,
            onValueChange = { systemPrompt = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 10,
            placeholder = { Text("Например: отвечай на русском; сначала давай краткий вывод, затем детали; при работе с кодом объясняй изменения и проверяй крайние случаи…") },
            label = { Text("Мои правила и предписания") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                systemPrompt = listOf(systemPrompt, "Отвечай на русском языке, если я явно не попрошу другой язык.").filter { it.isNotBlank() }.joinToString("\n")
            }) { Text("Русский") }
            TextButton(onClick = {
                systemPrompt = listOf(systemPrompt, "Сначала давай краткий ответ, затем необходимые детали.").filter { it.isNotBlank() }.joinToString("\n")
            }) { Text("Кратко") }
            TextButton(onClick = {
                systemPrompt = listOf(systemPrompt, "Проверяй факты, явно отмечай неопределённость и не выдумывай источники.").filter { it.isNotBlank() }.joinToString("\n")
            }) { Text("Проверка фактов") }
        }
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            scope.launch {
                repository.saveSettings(
                    settings.copy(
                        temperature = temperature,
                        contextLength = contextLength.toInt(),
                        threads = threads.toInt(),
                        rolloverThresholdPercent = rollover.toInt(),
                        systemPrompt = systemPrompt
                    )
                )
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Сохранить настройки")
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Настройки и персональные инструкции хранятся только на устройстве. Они применяются при подготовке следующего ответа; лимит контекста дополнительно ограничивается возможностями выбранной модели.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatLibraryBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format("%.1f МБ", bytes / (1024f * 1024f))
}
