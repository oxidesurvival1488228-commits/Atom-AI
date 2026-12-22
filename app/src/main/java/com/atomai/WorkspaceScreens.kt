package com.atomai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri

import androidx.compose.animation.animateContentSize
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
        AtomPageHeader(
            title = "История чатов",
            subtitle = "Все переписки, включая чаты внутри проектов."
        )
        Spacer(Modifier.height(14.dp))
        if (chats.isEmpty()) {
            Text("История пока пуста.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chats, key = { it.id }) { chat ->
                    val parentChat = chat.parentChatId?.let { parentId ->
                        chats.firstOrNull { it.id == parentId }
                    }
                    val continuationChats = chats.filter { it.parentChatId == chat.id }
                    AtomEntrance(modifier = Modifier.fillMaxWidth()) {
                    AtomPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenChat(chat.id) }.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(chat.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${chat.modelId} · ${if (chat.projectId == null) "Личный чат" else "Проект"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (chat.parentChatId != null) {
                                Text(
                                    "Продолжение связанной переписки",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (parentChat != null) {
                                TextButton(onClick = { onOpenChat(parentChat.id) }) {
                                    Text("← К предыдущему чату: " + parentChat.title)
                                }
                            }
                            continuationChats.forEach { continuation ->
                                TextButton(onClick = { onOpenChat(continuation.id) }) {
                                    Text("Открыть продолжение: " + continuation.title)
                                }
                            }
                        }
                        TextButton(onClick = { pendingDelete = chat }) { Text("Удалить") }
                    }
                    }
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
        AtomPageHeader(
            title = "Библиотека файлов",
            subtitle = "Файлы, добавленные в проекты и сообщения."
        )
        Spacer(Modifier.height(14.dp))
        if (files.isEmpty()) {
            Text("Библиотека пока пуста. Добавляйте документы в проектах или к сообщениям.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.id }) { file ->
                    AtomEntrance(modifier = Modifier.fillMaxWidth()) {
                    AtomPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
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
private fun GitHubPawnBuildSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sourceRepository by remember { mutableStateOf(AtomGitHubBuildClient.loadRepository(context)) }
    var sourceRef by remember { mutableStateOf(AtomGitHubBuildClient.loadRef(context)) }
    var token by remember { mutableStateOf("") }
    var hasToken by remember { mutableStateOf(AtomGitHubBuildClient.hasToken(context)) }
    var projectTree by remember { mutableStateOf<String?>(null) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                projectTree = uri.toString()
                status = "Папка проекта выбрана. Будут отправлены только .pwn, .pawn и .inc."
            } catch (error: Exception) {
                status = error.message ?: "Не удалось получить доступ к папке."
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Облачная компиляция Pawn", style = MaterialTheme.typography.titleMedium)
        Text(
            "Выберите папку на телефоне: Atom загрузит Pawn-исходники в отдельную ветку GitHub, запустит компиляцию и автоматически вернёт .amx и журналы в эту же папку.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = sourceRepository,
            onValueChange = { sourceRepository = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Публичный репозиторий для исходников (owner/name)") }
        )
        OutlinedTextField(
            value = sourceRef,
            onValueChange = { sourceRef = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Базовая ветка (например main)") }
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            label = { Text(if (hasToken) "Новый GitHub token (пусто — использовать сохранённый)" else "GitHub token") }
        )
        Text(
            if (hasToken) "Token хранится зашифрованным через Android Keystore."
            else "Fine-grained PAT: Contents Read and write для исходного репозитория; Actions Read and write для oxidesurvival1488228-commits/Atom-AI. Выберите оба репозитория в настройках токена.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                try {
                    if (token.isNotBlank()) {
                        AtomGitHubBuildClient.saveToken(context, token)
                        token = ""
                        hasToken = true
                        status = "GitHub token сохранён в Android Keystore."
                    }
                    AtomGitHubBuildClient.saveSettings(context, sourceRepository, sourceRef)
                } catch (error: Exception) {
                    status = error.message ?: "Не удалось сохранить настройки."
                }
            }) { Text("Сохранить") }
            if (hasToken) {
                TextButton(onClick = {
                    AtomGitHubBuildClient.clearToken(context)
                    hasToken = false
                    token = ""
                    status = "Сохранённый token удалён."
                }) { Text("Удалить token") }
            }
        }
        OutlinedTextField(
            value = if (projectTree == null) "Папка не выбрана" else "Папка проекта выбрана",
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            label = { Text("Локальный проект") }
        )
        Button(
            onClick = { folderPicker.launch(null) },
            enabled = !running
        ) { Text("Выбрать папку проекта") }

        Button(
            onClick = {
                AtomGitHubBuildClient.saveSettings(context, sourceRepository, sourceRef)
                if (token.isNotBlank()) {
                    try {
                        AtomGitHubBuildClient.saveToken(context, token)
                        token = ""
                        hasToken = true
                    } catch (error: Exception) {
                        status = error.message ?: "Не удалось сохранить token."
                        return@Button
                    }
                }
                val selectedTree = projectTree ?: return@Button
                running = true
                status = "Подготавливаю проект…"
                scope.launch {
                    val result = GitHubPawnProjectTransfer.uploadBuildAndDownload(
                        context,
                        Uri.parse(selectedTree),
                        sourceRepository,
                        sourceRef
                    ) { message -> scope.launch { status = message } }
                    status = result.fold({ it }, { it.message ?: "Не удалось завершить облачную сборку." })
                    running = false
                }
            },
            enabled = !running && projectTree != null && sourceRepository.isNotBlank() && hasToken
        ) {
            Text(if (running) "Выполняется…" else "Загрузить проект, собрать и вернуть .amx")
        }
        if (running) {
            Text("Не закрывайте Atom до завершения передачи и скачивания результата.", style = MaterialTheme.typography.labelSmall)
        }
        status?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            "Безопасные ограничения: только .pwn/.pawn/.inc; до 2 000 файлов, 10 МБ на файл и 100 МБ суммарно. Результаты сохраняются в Atom-Pawn-Build внутри выбранной папки. Поддерживаются публичные репозитории; приватные исходники не отправляются. GitHub Actions применяет собственные лимиты.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/oxidesurvival1488228-commits/Atom-AI/actions/workflows/pawn-build.yml")
                )
            )
        }) { Text("Открыть историю GitHub Actions") }
    }
}


@Composable
private fun GitHubProjectBuildSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sourceRepository by remember { mutableStateOf(AtomGitHubBuildClient.loadRepository(context)) }
    var sourceRef by remember { mutableStateOf(AtomGitHubBuildClient.loadRef(context)) }
    var profile by remember { mutableStateOf("auto") }
    var token by remember { mutableStateOf("") }
    var hasToken by remember { mutableStateOf(AtomGitHubBuildClient.hasToken(context)) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var projectFolderUri by remember { mutableStateOf(AtomGitHubBuildClient.loadProjectTreeUri(context)) }
    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
                projectFolderUri = uri.toString()
                AtomGitHubBuildClient.saveProjectTreeUri(context, projectFolderUri)
                status = "Папка проекта выбрана."
            } catch (error: Exception) {
                status = error.message ?: "Не удалось сохранить доступ к папке."
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Универсальная облачная сборка", style = MaterialTheme.typography.titleMedium)
        Text(
            "Ручной запуск сборки публичного проекта на GitHub Actions. Обычные изменения файлов не запускают APK-сборку.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = sourceRepository,
            onValueChange = { sourceRepository = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Публичный репозиторий (owner/name)") }
        )
        OutlinedTextField(
            value = sourceRef,
            onValueChange = { sourceRef = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Ветка, тег или commit") }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { folderPicker.launch(null) }) { Text("Выбрать папку проекта") }
            TextButton(
                enabled = projectFolderUri != null,
                onClick = {
                    projectFolderUri = null
                    AtomGitHubBuildClient.saveProjectTreeUri(context, null)
                    status = "Папка проекта отвязана."
                }
            ) { Text("Сбросить") }
        }
        Text(
            if (projectFolderUri == null) "Папка не выбрана. Для сборки из чата выберите корневую папку проекта."
            else "Папка проекта подключена. При запуске в отдельную ветку будут загружены её файлы.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = profile,
            onValueChange = { profile = it.lowercase() },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Профиль: auto / android / gradle / maven / cmake / node") }
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            label = { Text(if (hasToken) "Новый GitHub token (пусто — использовать сохранённый)" else "GitHub token") }
        )
        Text(
            if (hasToken) "Token хранится зашифрованным через Android Keystore."
            else "Нужен Fine-grained PAT: Contents: Read and write для исходного репозитория и Actions: Read and write для Atom-AI. Исходный репозиторий должен быть публичным.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                try {
                    if (token.isNotBlank()) {
                        AtomGitHubBuildClient.saveToken(context, token)
                        token = ""
                        hasToken = true
                    }
                    AtomGitHubBuildClient.saveSettings(context, sourceRepository, sourceRef)
                    AtomGitHubBuildClient.saveProjectTreeUri(context, projectFolderUri)
                    status = "Настройки сохранены."
                } catch (error: Exception) {
                    status = error.message ?: "Не удалось сохранить настройки."
                }
            }) { Text("Сохранить") }
            if (hasToken) {
                TextButton(onClick = {
                    AtomGitHubBuildClient.clearToken(context)
                    hasToken = false
                    token = ""
                    status = "GitHub token удалён."
                }) { Text("Удалить token") }
            }
        }
        Button(
            enabled = !running && hasToken && sourceRepository.isNotBlank() && projectFolderUri != null,
            onClick = {
                AtomGitHubBuildClient.saveSettings(context, sourceRepository, sourceRef)
                if (token.isNotBlank()) {
                    try {
                        AtomGitHubBuildClient.saveToken(context, token)
                        token = ""
                        hasToken = true
                    } catch (error: Exception) {
                        status = error.message ?: "Не удалось сохранить token."
                        return@Button
                    }
                }
                val selectedFolder = projectFolderUri?.let { Uri.parse(it) }
                if (selectedFolder == null) {
                    status = "Сначала выберите папку проекта."
                    return@Button
                }
                status = "Подготавливаю снимок проекта…"
                running = true
                scope.launch {
                    val result = AtomProjectCloudTransfer.uploadAndDispatch(
                        context = context,
                        treeUri = selectedFolder,
                        repository = sourceRepository,
                        baseRef = sourceRef,
                        profile = profile,
                        onProgress = { message -> scope.launch { status = message } }
                    )
                    status = result.fold({ it }, { it.message ?: "Не удалось загрузить проект и запустить сборку." })
                    running = false
                }
            }
        ) { Text(if (running) "Загрузка и запуск…" else "Загрузить проект и собрать") }
        OutlinedButton(
            enabled = !running && hasToken && projectFolderUri != null,
            onClick = {
                val selectedFolder = projectFolderUri?.let { Uri.parse(it) } ?: return@OutlinedButton
                running = true
                status = "Проверяю последнюю успешную сборку…"
                scope.launch {
                    val result = AtomProjectCloudTransfer.downloadLatestArtifact(
                        context = context,
                        treeUri = selectedFolder,
                        onProgress = { message -> scope.launch { status = message } }
                    )
                    status = result.fold({ it }, { it.message ?: "Не удалось скачать артефакт." })
                    running = false
                }
            }
        ) { Text(if (running) "Обработка…" else "Скачать результат последней сборки") }
        status?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    Uri.parse("https://github.com/oxidesurvival1488228-commits/Atom-AI/actions/workflows/project-cloud-build.yml")
                )
            )
        }) { Text("Открыть сборки и скачать артефакты") }
        Text(
            "Для запуска из чата Atom загрузит снимок выбранной папки в новую ветку публичного GitHub-репозитория. Игнорируются .git, build, .gradle, node_modules и временные каталоги. Запускайте только доверенные проекты. Unity пока не поддерживается.",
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
    val context = LocalContext.current
    val characterPrefs = remember { context.getSharedPreferences("atom-ai-character", android.content.Context.MODE_PRIVATE) }
    var characterStyle by remember { mutableStateOf(characterPrefs.getString("style", "По умолчанию") ?: "По умолчанию") }
    var friendliness by remember { mutableStateOf(characterPrefs.getInt("friendliness", 55).toFloat()) }
    var enthusiasm by remember { mutableStateOf(characterPrefs.getInt("enthusiasm", 65).toFloat()) }
    var structure by remember { mutableStateOf(characterPrefs.getInt("structure", 55).toFloat()) }
    var emojis by remember { mutableStateOf(characterPrefs.getInt("emojis", 15).toFloat()) }
    var detail by remember { mutableStateOf(characterPrefs.getInt("detail", 55).toFloat()) }
    var humor by remember { mutableStateOf(characterPrefs.getInt("humor", 30).toFloat()) }
    var styleMenuExpanded by remember { mutableStateOf(false) }
    fun saveCharacter(key: String, value: Int) { characterPrefs.edit().putInt(key, value).apply() }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        AtomPageHeader(
            title = "Настройки",
            subtitle = "Управление Atom, моделями и рабочими подключениями"
        )
        Spacer(Modifier.height(18.dp))
        DownloadsAccessSection()
        Spacer(Modifier.height(18.dp))
        GitHubPawnBuildSection()
        GitHubProjectBuildSection()
        Spacer(Modifier.height(20.dp))
        Text("Визуализации в чате", style = MaterialTheme.typography.titleMedium)
        Text("Разрешить Atom добавлять в ответы изображения, графики, диаграммы и схемы, когда это действительно помогает.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (visualizationsEnabled) "Включено" else "Выключено", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = visualizationsEnabled, onCheckedChange = onVisualizationsChange)
        }
        Spacer(Modifier.height(20.dp))
        Text("Характер Atom", style = MaterialTheme.typography.titleLarge)
        Text("Настройте манеру общения. Изменения сохраняются автоматически и применяются к следующим ответам.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Стиль и тон", style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = { styleMenuExpanded = true }) { Text("$characterStyle  ▾") }
            DropdownMenu(expanded = styleMenuExpanded, onDismissRequest = { styleMenuExpanded = false }) {
                listOf("По умолчанию", "Дружелюбный", "Деловой", "Профессиональный", "Неформальный", "Сдержанный", "С юмором").forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = {
                        characterStyle = option
                        characterPrefs.edit().putString("style", option).apply()
                        styleMenuExpanded = false
                    })
                }
            }
        }
        Text("Дружелюбие: ${friendliness.toInt()}%")
        Slider(value = friendliness, onValueChange = { friendliness = it; saveCharacter("friendliness", it.toInt()) }, valueRange = 0f..100f)
        Text("Энтузиазм: ${enthusiasm.toInt()}%")
        Slider(value = enthusiasm, onValueChange = { enthusiasm = it; saveCharacter("enthusiasm", it.toInt()) }, valueRange = 0f..100f)
        Text("Заголовки и списки: ${structure.toInt()}%")
        Slider(value = structure, onValueChange = { structure = it; saveCharacter("structure", it.toInt()) }, valueRange = 0f..100f)
        Text("Эмодзи: ${emojis.toInt()}%")
        Slider(value = emojis, onValueChange = { emojis = it; saveCharacter("emojis", it.toInt()) }, valueRange = 0f..100f)
        Text("Подробность: ${detail.toInt()}%")
        Slider(value = detail, onValueChange = { detail = it; saveCharacter("detail", it.toInt()) }, valueRange = 0f..100f)
        Text("Юмор и ирония: ${humor.toInt()}%")
        Slider(value = humor, onValueChange = { humor = it; saveCharacter("humor", it.toInt()) }, valueRange = 0f..100f)
        TextButton(onClick = {
            characterStyle = "По умолчанию"
            friendliness = 55f; enthusiasm = 65f; structure = 55f; emojis = 15f; detail = 55f; humor = 30f
            characterPrefs.edit().clear().apply()
        }) { Text("Сбросить характер") }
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
