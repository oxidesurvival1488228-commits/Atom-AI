package com.atomai

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    Column(modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        AtomPageHeader(
            title = "История чатов",
            subtitle = "Все переписки, включая чаты внутри проектов."
        )
        Spacer(Modifier.height(14.dp))
        if (chats.isEmpty()) {
            AtomPanel(modifier = Modifier.fillMaxWidth()) { Text("История пока пуста. Создайте новый чат — он появится здесь.", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
            AtomPanel(modifier = Modifier.fillMaxWidth()) { Text("Библиотека пока пуста. Добавляйте документы в проектах или к сообщениям.", modifier = Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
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
    onCloudReady: () -> Unit = {},
    cloudSetupOnly: Boolean = false,
    onCancelCloudSetup: () -> Unit = {},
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
    val cloudStored = remember { CloudInferenceClient.loadSettings(context) }
    var cloudBaseUrl by remember { mutableStateOf(cloudStored.baseUrl) }
    var cloudModel by remember { mutableStateOf(cloudStored.model) }
    var cloudApiKey by remember { mutableStateOf("") }
    var cloudHasKey by remember { mutableStateOf(cloudStored.hasApiKey) }
    var cloudEnabled by remember { mutableStateOf(cloudStored.enabled) }
    var cloudStatus by remember { mutableStateOf<String?>(null) }
    var cloudModels by remember { mutableStateOf<List<String>>(emptyList()) }
    val characterPrefs = remember { context.getSharedPreferences("atom-ai-character", android.content.Context.MODE_PRIVATE) }
    var characterStyle by remember { mutableStateOf(characterPrefs.getString("style", "По умолчанию") ?: "По умолчанию") }
    var friendliness by remember { mutableStateOf(characterPrefs.getInt("friendliness", 55).toFloat()) }
    var enthusiasm by remember { mutableStateOf(characterPrefs.getInt("enthusiasm", 65).toFloat()) }
    var structure by remember { mutableStateOf(characterPrefs.getInt("structure", 55).toFloat()) }
    var emojis by remember { mutableStateOf(characterPrefs.getInt("emojis", 15).toFloat()) }
    var detail by remember { mutableStateOf(characterPrefs.getInt("detail", 55).toFloat()) }
    var humor by remember { mutableStateOf(characterPrefs.getInt("humor", 30).toFloat()) }
    var styleMenuExpanded by remember { mutableStateOf(false) }
    var activeSection by remember { mutableStateOf(if (cloudSetupOnly) "Подключения" else "Общие") }
    fun saveCharacter(key: String, value: Int) { characterPrefs.edit().putInt(key, value).apply() }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AtomPageHeader(
            title = "Настройки",
            subtitle = "Персональная конфигурация SINGULARITY"
        )
        if (cloudSetupOnly) {
            OutlinedButton(onClick = onCancelCloudSetup, modifier = Modifier.fillMaxWidth()) {
                Text("Вернуться к выбору локальной модели")
            }
        }
        AtomPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Общие", "Поведение", "Модели", "Подключения").forEach { section ->
                    val selected = activeSection == section
                    Surface(
                        modifier = Modifier.weight(1f).clickable { activeSection = section },
                        shape = AtomDesignTokens.controlShape,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Text(
                            section,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 13.dp),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }
            }
        }
        androidx.compose.animation.Crossfade(targetState = activeSection, label = "settings-section") { section ->
            AtomEntrance(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (section) {
                    "Общие" -> {
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                AtomSectionTitle("Оформление")
                                Text("Выберите визуальный режим приложения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("light" to "Светлая", "black" to "Ночная", "original" to "Оригинал").forEach { (mode, label) ->
                                        val selected = themeMode == mode
                                        Surface(
                                            modifier = Modifier.weight(1f).clickable { onThemeChange(mode) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(label, modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Визуализации в чате", style = MaterialTheme.typography.titleSmall)
                                        Text("Изображения, графики и схемы в ответах, когда они полезны.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(checked = visualizationsEnabled, onCheckedChange = onVisualizationsChange)
                                }
                            }
                        }
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("О приложении")
                                Text("SINGULARITY", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, letterSpacing = 1.4.sp)
                                Text("Персональная интеллектуальная система с проектами, памятью, инструментами и средой разработки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    "Поведение" -> {
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("Характер ассистента")
                                Text("Изменения сохраняются автоматически и применяются к следующим ответам.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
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
                                listOf(
                                    "Дружелюбие" to friendliness,
                                    "Энтузиазм" to enthusiasm,
                                    "Заголовки и списки" to structure,
                                    "Эмодзи" to emojis,
                                    "Подробность" to detail,
                                    "Юмор и ирония" to humor
                                ).forEach { (label, value) ->
                                    Text("$label: ${value.toInt()}%", style = MaterialTheme.typography.labelLarge)
                                    Slider(
                                        value = value,
                                        onValueChange = { next ->
                                            when (label) {
                                                "Дружелюбие" -> friendliness = next
                                                "Энтузиазм" -> enthusiasm = next
                                                "Заголовки и списки" -> structure = next
                                                "Эмодзи" -> emojis = next
                                                "Подробность" -> detail = next
                                                else -> humor = next
                                            }
                                            saveCharacter(
                                                when (label) {
                                                    "Дружелюбие" -> "friendliness"
                                                    "Энтузиазм" -> "enthusiasm"
                                                    "Заголовки и списки" -> "structure"
                                                    "Эмодзи" -> "emojis"
                                                    "Подробность" -> "detail"
                                                    else -> "humor"
                                                },
                                                next.toInt()
                                            )
                                        },
                                        valueRange = 0f..100f
                                    )
                                }
                                TextButton(onClick = {
                                    characterStyle = "По умолчанию"
                                    friendliness = 55f; enthusiasm = 65f; structure = 55f; emojis = 15f; detail = 55f; humor = 30f
                                    characterPrefs.edit().clear().apply()
                                }) { Text("Сбросить характер") }
                            }
                        }
                    }
                    "Модели" -> {
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("Параметры генерации")
                                Text("Temperature: ${"%.2f".format(temperature)}")
                                Slider(value = temperature, onValueChange = { temperature = it }, valueRange = 0f..1.5f)
                                Text("Контекст: ${contextLength.toInt()} токенов")
                                Slider(value = contextLength, onValueChange = { contextLength = it }, valueRange = 2048f..32768f, steps = 5)
                                Text("Потоки CPU: ${threads.toInt()}")
                                Slider(value = threads, onValueChange = { threads = it }, valueRange = 1f..8f, steps = 6)
                                Text("Автоперенос контекста: ${rollover.toInt()}%")
                                Slider(value = rollover, onValueChange = { rollover = it }, valueRange = 60f..90f, steps = 5)
                                Button(
                                    onClick = {
                                        scope.launch {
                                            repository.saveSettings(settings.copy(
                                                temperature = temperature,
                                                contextLength = contextLength.toInt(),
                                                threads = threads.toInt(),
                                                rolloverThresholdPercent = rollover.toInt(),
                                                systemPrompt = systemPrompt
                                            ))
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Сохранить параметры") }
                            }
                        }
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                AtomSectionTitle("Персональные инструкции")
                                Text("Постоянные правила для новых чатов. Инструкции проекта имеют дополнительный приоритет внутри выбранного проекта.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                OutlinedTextField(
                                    value = systemPrompt,
                                    onValueChange = { systemPrompt = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    minLines = 4,
                                    maxLines = 10,
                                    placeholder = { Text("Например: отвечай на русском; сначала краткий вывод, затем детали; проверяй крайние случаи…") },
                                    label = { Text("Мои правила и предписания") }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { systemPrompt = listOf(systemPrompt, "Отвечай на русском языке, если я явно не попрошу другой язык.").filter { it.isNotBlank() }.joinToString("\n") }) { Text("Русский") }
                                    TextButton(onClick = { systemPrompt = listOf(systemPrompt, "Сначала давай краткий ответ, затем необходимые детали.").filter { it.isNotBlank() }.joinToString("\n") }) { Text("Кратко") }
                                    TextButton(onClick = { systemPrompt = listOf(systemPrompt, "Проверяй факты, явно отмечай неопределённость и не выдумывай источники.").filter { it.isNotBlank() }.joinToString("\n") }) { Text("Проверка фактов") }
                                }
                                Button(
                                    onClick = { scope.launch { repository.saveSettings(settings.copy(systemPrompt = systemPrompt)) } },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Сохранить инструкции") }
                            }
                        }
                    }
                    else -> {
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                AtomSectionTitle("Облачный интеллект · FreeLLMAPI")
                                Text(
                                    "OpenAI-compatible endpoint. Адрес должен быть доступен именно с телефона; localhost телефона не указывает на ваш компьютер. Для удалённого сервера используйте HTTPS.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "При отправке облачный сервер получает текст запроса, историю этого чата, извлечённый текст вложений проекта/сообщения и выбранные изображения. Не включайте облачный режим для конфиденциальных данных, если не доверяете серверу.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Использовать облачный чат", style = MaterialTheme.typography.titleSmall)
                                        Text("Обычные чаты отправляются на выбранный сервер. SINGULARITY Code пока остаётся на локальной модели.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Switch(checked = cloudEnabled, onCheckedChange = { cloudEnabled = it })
                                }
                                OutlinedTextField(
                                    value = cloudBaseUrl,
                                    onValueChange = { cloudBaseUrl = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text("API base URL") },
                                    placeholder = { Text("https://your-server.example/v1") }
                                )
                                OutlinedTextField(
                                    value = cloudModel,
                                    onValueChange = { cloudModel = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    label = { Text("Модель / routing id") },
                                    placeholder = { Text("auto") }
                                )
                                OutlinedTextField(
                                    value = cloudApiKey,
                                    onValueChange = { cloudApiKey = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    label = { Text("API key") },
                                    placeholder = { Text(if (cloudHasKey) "Ключ сохранён · введите новый для замены" else "Вставьте unified API key") }
                                )
                                Text(
                                    if (cloudHasKey) "Ключ хранится зашифрованным через Android Keystore." else "Ключ будет зашифрован Android Keystore и не попадёт в Git.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            cloudStatus = null
                                            runCatching {
                                                CloudInferenceClient.saveSettings(context, cloudBaseUrl, cloudModel, cloudApiKey, cloudEnabled)
                                                cloudApiKey = ""
                                            }.onSuccess {
                                                cloudHasKey = CloudInferenceClient.loadSettings(context).hasApiKey
                                                cloudStatus = if (cloudEnabled) "Настройки сохранены. Облачный чат активен." else "Настройки сохранены. Используется локальный режим."
                                                if (cloudSetupOnly && CloudInferenceClient.isEnabled(context)) onCloudReady()
                                            }.onFailure { cloudStatus = it.message ?: "Не удалось сохранить подключение." }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Сохранить") }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                cloudStatus = "Проверяю подключение и каталог моделей…"
                                                runCatching {
                                                    CloudInferenceClient.saveSettings(context, cloudBaseUrl, cloudModel, cloudApiKey, cloudEnabled)
                                                    cloudApiKey = ""
                                                    cloudHasKey = CloudInferenceClient.loadSettings(context).hasApiKey
                                                    CloudInferenceClient.fetchModels(context).getOrThrow()
                                                }.onSuccess { ids ->
                                                    cloudModels = ids
                                                    cloudStatus = if (ids.isEmpty()) "Подключение работает, но каталог моделей пуст." else "Подключено. Найдено моделей: ${ids.size}."
                                                }.onFailure { cloudStatus = it.message ?: "Проверка подключения не удалась." }
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Проверить") }
                                }
                                if (cloudModels.isNotEmpty()) {
                                    Text("Доступные модели: ${cloudModels.take(8).joinToString(", ")}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (cloudModels.size > 8) Text("И ещё ${cloudModels.size - 8}…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                cloudStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                                TextButton(onClick = {
                                    CloudInferenceClient.clearApiKey(context)
                                    cloudApiKey = ""
                                    cloudHasKey = false
                                    cloudEnabled = false
                                    cloudStatus = "API key удалён. Облачный режим отключён."
                                }) { Text("Удалить сохранённый API key") }
                            }
                        }
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("Доступ к файлам")
                                DownloadsAccessSection()
                            }
                        }
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("Облачная компиляция Pawn")
                                GitHubPawnBuildSection()
                            }
                        }
                        AtomPanel(modifier = Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AtomSectionTitle("Облачная сборка проектов")
                                GitHubProjectBuildSection()
                            }
                        }
                    }
                }
            }
            }
        }
        Text(
            "Настройки и персональные инструкции хранятся на устройстве. Лимит контекста дополнительно ограничивается возможностями выбранной модели.",
            modifier = Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun formatLibraryBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format("%.1f МБ", bytes / (1024f * 1024f))
}
