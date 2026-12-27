package com.atomai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.atomai.data.AtomRepository
import com.atomai.data.ProjectEntity
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    repository: AtomRepository,
    defaultModelId: String,
    screenTitle: String = "Проекты",
    screenSubtitle: String = "Рабочие пространства с отдельной памятью и файлами",
    onOpenChat: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val projects by repository.observeProjects().collectAsState(initial = emptyList())
    var selectedProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var projectToDelete by remember { mutableStateOf<ProjectEntity?>(null) }
    val scope = rememberCoroutineScope()

    if (selectedProject != null) {
        ProjectWorkspaceScreen(
            project = selectedProject!!,
            repository = repository,
            defaultModelId = defaultModelId,
            onBack = { selectedProject = null },
            onOpenChat = onOpenChat,
            showPhoneFolderAccess = screenTitle == "SINGULARITY Code",
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
        AtomPageHeader(
            title = screenTitle,
            subtitle = screenSubtitle,
            action = { Button(onClick = { showCreateDialog = true }) { Text("＋ Создать") } }
        )
        Spacer(Modifier.height(16.dp))
        if (projects.isEmpty()) {
            AtomPanel(modifier = Modifier.fillMaxWidth()) { Text("Пока нет проектов. Создайте проект, чтобы объединить связанные чаты, инструкции и документы.", modifier = Modifier.padding(20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(projects, key = { it.id }) { project ->
                    AtomEntrance(modifier = Modifier.fillMaxWidth()) {
                    Card(
                        onClick = { selectedProject = project },
                        modifier = Modifier.fillMaxWidth().animateContentSize(),
                        shape = AtomDesignTokens.cardShape,
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)
                        ),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                        )
                    ) {
                        Column(Modifier.padding(18.dp)) {
                            Text(project.name, style = MaterialTheme.typography.titleMedium)
                            if (project.description.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(project.description, style = MaterialTheme.typography.bodySmall)
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Открыть рабочее пространство  →",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = { projectToDelete = project }) { Text("Удалить проект") }
                        }
                    }
                    }
                }
            }
        }
    }

    projectToDelete?.let { project ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text("Удалить проект?") },
            text = { Text("Будут удалены проект «${project.name}», его чаты, задачи, файлы и память. Это действие необратимо.") },
            confirmButton = {
                Button(onClick = {
                    scope.launch { repository.deleteProject(project.id) }
                    projectToDelete = null
                }) { Text("Удалить всё") }
            },
            dismissButton = { TextButton(onClick = { projectToDelete = null }) { Text("Отмена") } }
        )
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Новый проект") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(description, { description = it }, label = { Text("Описание") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        selectedProject = repository.createProject(name, description)
                        showCreateDialog = false
                    }
                }, enabled = name.isNotBlank()) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Отмена") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProjectWorkspaceScreen(
    project: ProjectEntity,
    repository: AtomRepository,
    defaultModelId: String,
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    showPhoneFolderAccess: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chats by repository.observeProjectChats(project.id).collectAsState(initial = emptyList())
    val tasks by repository.observeProjectTasks(project.id).collectAsState(initial = emptyList())
    val files by repository.observeProjectFiles(project.id).collectAsState(initial = emptyList())
    val memory by repository.observeProjectMemory(project.id).collectAsState(initial = null)
    var memoryDraft by remember(memory?.id) { mutableStateOf(memory?.summary.orEmpty()) }
    var instructions by remember(project.id) { mutableStateOf(project.instructions) }
    var showTaskDialog by remember { mutableStateOf(false) }
    var importingFiles by remember { mutableStateOf(false) }
    var importStatus by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                importingFiles = true
                var imported = 0
                var failed = 0
                importStatus = "Подготовка ${uris.size} файлов…"
                try {
                    uris.forEachIndexed { index, uri ->
                        importStatus = "Импорт ${index + 1} из ${uris.size}…"
                        try {
                            val saved = copyIntoProjectStorage(context, uri, project.id)
                            repository.addProjectFile(
                                projectId = project.id,
                                displayName = saved.name,
                                mimeType = saved.mimeType,
                                sizeBytes = saved.size,
                                localPath = saved.path
                            )
                            imported++
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed++
                        }
                    }
                    importStatus = buildString {
                        append("Импорт завершён: добавлено $imported")
                        if (failed > 0) append(", ошибок $failed")
                        append(" из ${uris.size}.")
                    }
                } finally {
                    importingFiles = false
                }
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(18.dp)) {
        TextButton(onClick = onBack) { Text("← Все проекты") }
        AtomPageHeader(
            title = project.name,
            subtitle = project.description.ifBlank { "Рабочее пространство проекта" }
        )
        Spacer(Modifier.height(14.dp))
        AtomSectionTitle("Инструкции проекта")
        OutlinedTextField(
            value = instructions,
            onValueChange = { instructions = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Правила и контекст для всех чатов проекта…") },
            minLines = 2,
            maxLines = 5
        )
        TextButton(onClick = {
            scope.launch { repository.updateProject(project.copy(instructions = instructions)) }
        }) { Text("Сохранить инструкции") }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            AtomSectionTitle("Файлы проекта · ${files.size}")
            TextButton(enabled = !importingFiles, onClick = { filePicker.launch(arrayOf("*/*")) }) {
                Text(if (importingFiles) "Импорт…" else "＋ Добавить файлы")
            }
        }
        if (importingFiles) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        importStatus?.let { status ->
            Text(status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showPhoneFolderAccess) {
            AtomPanel(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AtomSectionTitle("Файлы телефона · Downloads")
                    Text(
                        "Подключите папку через системный выбор Android. Доступ останется ограниченным только выбранной папкой.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    DownloadsAccessSection()
                }
            }
        }
        if (files.isEmpty()) {
            Text("Файлы проекта появятся здесь.", style = MaterialTheme.typography.bodySmall)
        } else {
            files.forEach { file ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    if (file.mimeType.startsWith("image/")) {
                        AsyncImage(
                            model = File(file.localPath),
                            contentDescription = file.displayName,
                            modifier = Modifier.size(44.dp),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(file.displayName, style = MaterialTheme.typography.bodySmall)
                        Text(formatBytes(file.sizeBytes), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { scope.launch { repository.deleteAttachment(file.id) } }) { Text("×") }
                }
            }
        }

        if (memory != null) {
            Spacer(Modifier.height(12.dp))
            AtomSectionTitle("Память проекта")
            OutlinedTextField(
                value = memoryDraft,
                onValueChange = { memoryDraft = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 8
            )
            TextButton(onClick = {
                scope.launch { repository.saveMemory(memory!!, memoryDraft) }
            }) { Text("Сохранить изменения памяти") }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Задачи проекта", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { showTaskDialog = true }) { Text("＋ Добавить") }
        }
        if (tasks.isEmpty()) {
            Text("Задач пока нет.", style = MaterialTheme.typography.bodySmall)
        } else {
            tasks.forEach { task ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = task.isDone,
                        onCheckedChange = { checked ->
                            scope.launch { repository.updateProjectTask(task.copy(isDone = checked)) }
                        }
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            task.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        if (task.description.isNotBlank()) {
                            Text(task.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    TextButton(onClick = { scope.launch { repository.deleteProjectTask(task.id) } }) { Text("×") }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Чаты проекта", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = {
                scope.launch {
                    val chat = repository.createChat(
                        title = "Новый чат",
                        modelId = defaultModelId,
                        projectId = project.id
                    )
                    onOpenChat(chat.id)
                }
            }) { Text("＋ Новый чат") }
        }
        if (chats.isEmpty()) {
            Text("Создайте первый чат проекта.", style = MaterialTheme.typography.bodySmall)
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chats, key = { it.id }) { chat ->
                    Card(onClick = { onOpenChat(chat.id) }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text(chat.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${chat.modelId}  ·  открыть чат",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTaskDialog) {
        var taskTitle by remember { mutableStateOf("") }
        var taskDescription by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTaskDialog = false },
            title = { Text("Новая задача") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(taskTitle, { taskTitle = it }, label = { Text("Название") }, singleLine = true)
                    OutlinedTextField(taskDescription, { taskDescription = it }, label = { Text("Описание") })
                }
            },
            confirmButton = {
                Button(
                    enabled = taskTitle.isNotBlank(),
                    onClick = {
                        scope.launch { repository.createProjectTask(project.id, taskTitle, taskDescription) }
                        showTaskDialog = false
                    }
                ) { Text("Добавить") }
            },
            dismissButton = { TextButton(onClick = { showTaskDialog = false }) { Text("Отмена") } }
        )
    }
}

private data class SavedProjectFile(
    val name: String,
    val mimeType: String,
    val size: Long,
    val path: String
)

private suspend fun copyIntoProjectStorage(
    context: Context,
    uri: Uri,
    projectId: String
): SavedProjectFile = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "attachment"
    val safeName = displayName.replace(Regex("[^A-Za-z0-9._ -]"), "_")
    val directory = File(context.filesDir, "projects/$projectId").apply { mkdirs() }
    val destination = File(directory, "${UUID.randomUUID()}_$safeName")
    try {
        resolver.openInputStream(uri)?.use { input ->
            destination.outputStream().buffered().use { output -> input.copyTo(output) }
        } ?: error("Не удалось открыть выбранный файл")
    } catch (error: Throwable) {
        destination.delete()
        throw error
    }
    SavedProjectFile(
        name = displayName,
        mimeType = resolver.getType(uri) ?: "application/octet-stream",
        size = destination.length(),
        path = destination.absolutePath
    )
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> "${bytes / 1024} КБ"
    else -> String.format("%.1f МБ", bytes / (1024f * 1024f))
}
