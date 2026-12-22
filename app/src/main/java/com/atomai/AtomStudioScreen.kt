package com.atomai

import android.content.Context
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
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import kotlinx.coroutines.launch
import java.io.File

enum class AtomIntegrationState {
    READY,
    REMOTE_SERVICE_REQUIRED,
    ADAPTER_REQUIRED,
    REFERENCE_ONLY
}

data class AtomPluginDescriptor(
    val id: String,
    val name: String,
    val category: String,
    val state: AtomIntegrationState,
    val description: String,
    val source: String
)

/**
 * Honest capability registry. A catalog entry is not treated as an executable plugin:
 * only READY integrations may be advertised to the agent as callable tools.
 */
object AtomPluginRegistry {
    val integrations = listOf(
        AtomPluginDescriptor(
            id = "skill-engine",
            name = "Atom Skill Engine",
            category = "Навыки и агенты",
            state = AtomIntegrationState.READY,
            description = "Индексирует Agent Skills и справочные материалы, выбирает инструкции по задаче. Инструкции не исполняются как код.",
            source = "Встроенный модуль Atom AI"
        ),
        AtomPluginDescriptor(
            id = "sculta",
            name = "Sculta 3D",
            category = "3D и геометрия",
            state = AtomIntegrationState.REMOTE_SERVICE_REQUIRED,
            description = "HTTPS-клиент Sculta Server добавлен. Для генерации требуется ваш приватный Sculta HTTP worker; Android не запускает npm/npx MCP-команду как настольная ОС.",
            source = "https://github.com/wrong-nebula/sculta"
        ),
        AtomPluginDescriptor(
            id = "react-three-fiber",
            name = "React Three Fiber",
            category = "3D и визуализация",
            state = AtomIntegrationState.REFERENCE_ONLY,
            description = "React/WebGL-библиотека для интерактивной 3D-визуализации. Не является нативным Compose-компонентом.",
            source = "https://github.com/pmndrs/react-three-fiber"
        ),
        AtomPluginDescriptor(
            id = "shadergradient",
            name = "ShaderGradient",
            category = "3D и визуализация",
            state = AtomIntegrationState.REFERENCE_ONLY,
            description = "WebGL-шейдеры и градиентные сцены; требуется отдельный Android/WebView адаптер.",
            source = "https://github.com/ruucm/shadergradient"
        ),
        AtomPluginDescriptor(
            id = "liquid-glass",
            name = "Liquid Glass",
            category = "Дизайн",
            state = AtomIntegrationState.REFERENCE_ONLY,
            description = "Визуальные эффекты из веб-экосистемы. Принципы можно адаптировать к Compose, исходную JS-библиотеку нельзя считать нативным плагином.",
            source = "https://github.com/dashersw/liquid-glass-js"
        ),
        AtomPluginDescriptor(
            id = "game-creator",
            name = "Atom Game Creator",
            category = "Разработка игр",
            state = AtomIntegrationState.ADAPTER_REQUIRED,
            description = "Оркестрация игровых проектов требует подключённого движка, сборщика ресурсов и изолированной среды сборки. Sculta отвечает только за часть 3D-геометрии.",
            source = "Atom AI pipeline"
        )
    )

    fun callableTools(): List<AtomPluginDescriptor> =
        integrations.filter { it.state == AtomIntegrationState.READY }

    fun instructionsForTask(task: String, context: Context? = null): String {
        val normalized = task.lowercase()
        val scultaConfigured = context?.let { ScultaBridgeClient.configuredServerUrl(it) != null } == true
        val relevant = when {
            listOf("3d", "cad", "sculta", "модель", "mesh", "glb", "gltf", "stl", "shader", "шейдер").any { normalized.contains(it) } ->
                integrations.filter { it.category.contains("3D") || it.id == "game-creator" }
            listOf("игр", "game", "unity", "unreal", "godot").any { normalized.contains(it) } ->
                integrations.filter { it.id == "game-creator" || it.id == "sculta" }
            listOf("дизайн", "интерфейс", "ui", "ux", "glass").any { normalized.contains(it) } ->
                integrations.filter { it.category == "Дизайн" || it.category.contains("визуализация") }
            else -> emptyList()
        }
        if (relevant.isEmpty()) return ""
        val status = relevant.joinToString("\n") { plugin ->
            val availability = when {
                plugin.id == "sculta" && scultaConfigured ->
                    "CONFIGURED — call sculta.generate_glb with a Sculta-Pipe code argument; connectivity is checked during execution"
                plugin.state == AtomIntegrationState.READY -> "CALLABLE"
                plugin.state == AtomIntegrationState.REMOTE_SERVICE_REQUIRED -> "NOT CALLABLE — configure private HTTPS server"
                plugin.state == AtomIntegrationState.ADAPTER_REQUIRED -> "NOT CALLABLE — adapter required"
                else -> "REFERENCE ONLY — not an executable tool"
            }
            "- ${plugin.name}: $availability. ${plugin.description}"
        }
        return """
            TASK-SPECIFIC INTEGRATION ROUTING
            The following registry is authoritative for this runtime. Only entries marked CALLABLE or CONFIGURED may be invoked as tools.
            Never simulate unavailable integrations or claim that a model was generated, exported or tested without a successful adapter operation.
            $status
        """.trimIndent()
    }
}

@Composable
fun AtomStudioScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preferences = remember { context.getSharedPreferences("atom-sculta", android.content.Context.MODE_PRIVATE) }
    var serverUrl by remember { mutableStateOf(preferences.getString("serverUrl", "") ?: "") }
    var script by remember {
        mutableStateOf(
            """units("mm")
plate = box(80, 40, 8)
  | cut(cyl(6, 8))"""
        )
    }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Sculta server не проверен.") }
    var pendingExport by remember { mutableStateOf<ByteArray?>(null) }
    var selectedArtifact by remember { mutableStateOf<File?>(null) }
    var generatedArtifacts by remember { mutableStateOf<List<File>>(emptyList()) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var lastExportInfo by remember { mutableStateOf<String?>(null) }

    fun refreshGeneratedArtifacts() {
        generatedArtifacts = File(context.filesDir, "sculta/generated")
            .listFiles()
            .orEmpty()
            .filter { it.isFile && it.extension.equals("glb", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
        previewFile = File(context.filesDir, "sculta/previews").listFiles()
            .orEmpty().filter { it.isFile && it.extension.equals("png", true) }
            .maxByOrNull { it.lastModified() }
    }
    LaunchedEffect(Unit) { refreshGeneratedArtifacts() }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        val bytes = pendingExport
        val artifact = selectedArtifact
        if (uri != null && (bytes != null || artifact != null)) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    if (artifact != null) artifact.inputStream().use { it.copyTo(output) }
                    else output.write(bytes ?: error("Нет данных GLB."))
                } ?: error("Не удалось открыть файл для записи.")
            }.onSuccess {
                val savedSize = artifact?.length() ?: bytes?.size?.toLong() ?: 0L
                status = "GLB сохранён. Размер: ${savedSize / 1024} КБ."
                pendingExport = null
                selectedArtifact = null
            }.onFailure {
                status = it.message ?: "Не удалось сохранить GLB."
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AtomPageHeader(
            title = "Atom Studio",
            subtitle = "3D-моделирование и реестр подключаемых инструментов."
        )

        AtomPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AtomSectionTitle("Sculta 3D · HTTPS Bridge")
                Text(
                    "Укажите адрес приватного Sculta Server за HTTPS reverse proxy. Сам сервер не имеет встроенной авторизации: не открывайте его напрямую в публичный интернет.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = {
                        serverUrl = it
                        preferences.edit().putString("serverUrl", it).apply()
                        pendingExport = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("HTTPS URL Sculta Server") },
                    placeholder = { Text("https://sculta.example.com") }
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            busy = true
                            status = "Проверяю Sculta server…"
                            runCatching { ScultaBridgeClient.health(serverUrl) }
                                .onSuccess { status = "Sculta ${it.version} готов · workers: ${it.workers}" }
                                .onFailure { status = it.message ?: "Не удалось подключиться." }
                            busy = false
                        }
                    },
                    enabled = !busy && serverUrl.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Проверить соединение") }

                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it; pendingExport = null },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 5,
                    maxLines = 12,
                    label = { Text("Sculta-Pipe") }
                )
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            pendingExport = null
                            status = "Проверяю геометрию и экспортирую GLB…"
                            try {
                                val result = ScultaBridgeClient.exportGlb(serverUrl, script)
                                pendingExport = result.bytes
                                lastExportInfo = "Время: ${result.elapsedMs} мс · вершин: ${result.vertices} · граней: ${result.faces} · watertight: ${result.watertight}"
                                val previewBytes = runCatching {
                                    ScultaBridgeClient.exportPreviewPng(serverUrl, script)
                                }.getOrNull()
                                if (previewBytes != null) {
                                    val previewDirectory = File(context.filesDir, "sculta/previews")
                                    if (!previewDirectory.exists()) previewDirectory.mkdirs()
                                    previewFile = File(previewDirectory, "atom-preview-${System.currentTimeMillis()}.png")
                                        .also { it.writeBytes(previewBytes) }
                                }
                                status = if (previewFile != null) {
                                    "Модель прошла строгую проверку. GLB и предпросмотр готовы."
                                } else {
                                    "Модель прошла строгую проверку. GLB готов; PNG предпросмотр не получен."
                                }
                            } catch (error: Exception) {
                                status = error.message ?: "Экспорт не выполнен."
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy && serverUrl.isNotBlank() && script.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (busy) CircularProgressIndicator()
                    else Text("Сгенерировать и проверить GLB")
                }
                previewFile?.let { preview ->
                    AsyncImage(
                        model = preview,
                        contentDescription = "Sculta 3D four-view geometry preview",
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                if (pendingExport != null) {
                    Button(
                        onClick = { saveLauncher.launch("atom-model.glb") },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Сохранить текущий GLB…") }
                }
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Артефакты агента: ${generatedArtifacts.size}", style = MaterialTheme.typography.labelMedium)
                    OutlinedButton(onClick = { refreshGeneratedArtifacts() }, enabled = !busy) {
                        Text("Обновить")
                    }
                }
                generatedArtifacts.take(8).forEach { artifact ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(artifact.name, style = MaterialTheme.typography.labelMedium)
                            Text("${artifact.length() / 1024} КБ", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                selectedArtifact = artifact
                                pendingExport = null
                                saveLauncher.launch(artifact.name)
                            }
                        ) { Text("Сохранить") }
                    }
                }
                Text(status, style = MaterialTheme.typography.bodySmall)
                lastExportInfo?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    "Sculta использует GPL-3.0-or-later. Перед включением движка в распространяемую сборку Atom AI требуется отдельная проверка лицензии.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        AtomSectionTitle("Реестр интеграций")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AtomPluginRegistry.integrations, key = { it.id }) { item ->
                AtomPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            when (item.state) {
                                AtomIntegrationState.READY -> "Готово"
                                AtomIntegrationState.REMOTE_SERVICE_REQUIRED -> "Требуется сервер"
                                AtomIntegrationState.ADAPTER_REQUIRED -> "Требуется адаптер"
                                AtomIntegrationState.REFERENCE_ONLY -> "Справочный источник"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when (item.state) {
                                AtomIntegrationState.READY -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Text(item.description, style = MaterialTheme.typography.bodySmall)
                        Text(item.source, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}
