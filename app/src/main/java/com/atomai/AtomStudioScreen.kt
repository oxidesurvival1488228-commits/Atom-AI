package com.atomai

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class AtomIntegrationState {
    READY,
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
 * Catalog entries are not treated as executable plugins. Only READY integrations
 * may be advertised to the agent as callable tools.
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
            description = "Оркестрация игровых проектов требует подключённого движка, сборщика ресурсов и изолированной среды сборки.",
            source = "Atom AI pipeline"
        )
    )

    fun callableTools(): List<AtomPluginDescriptor> =
        integrations.filter { it.state == AtomIntegrationState.READY }

    fun instructionsForTask(task: String, context: Context? = null): String {
        val normalized = task.lowercase()
        val relevant = when {
            listOf("3d", "cad", "модель", "mesh", "glb", "gltf", "stl", "shader", "шейдер").any { normalized.contains(it) } ->
                integrations.filter { it.category.contains("3D") || it.id == "game-creator" }
            listOf("игр", "game", "unity", "unreal", "godot").any { normalized.contains(it) } ->
                integrations.filter { it.id == "game-creator" }
            listOf("дизайн", "интерфейс", "ui", "ux", "glass").any { normalized.contains(it) } ->
                integrations.filter { it.category == "Дизайн" || it.category.contains("визуализация") }
            else -> emptyList()
        }
        if (relevant.isEmpty()) return ""
        val status = relevant.joinToString("\n") { plugin ->
            val availability = when (plugin.state) {
                AtomIntegrationState.READY -> "CALLABLE"
                AtomIntegrationState.ADAPTER_REQUIRED -> "NOT CALLABLE — adapter required"
                AtomIntegrationState.REFERENCE_ONLY -> "REFERENCE ONLY — not an executable tool"
            }
            "- ${plugin.name}: $availability. ${plugin.description}"
        }
        return """
            TASK-SPECIFIC INTEGRATION ROUTING
            The following registry is authoritative for this runtime. Only entries marked CALLABLE may be invoked as tools.
            Never simulate unavailable integrations or claim that a model was generated, exported or tested without a successful adapter operation.
            $status
        """.trimIndent()
    }
}

@Composable
fun AtomStudioScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AtomPageHeader(
            title = "Atom Studio",
            subtitle = "Рабочее пространство для 3D, игр и подключаемых инструментов."
        )
        AtomPanel(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AtomSectionTitle("3D и моделирование")
                Text(
                    "Внешний Sculta-сервер удалён. Atom может помогать проектировать геометрию, писать Blender Python-скрипты и готовить форматы моделей, но фактический экспорт зависит от доступного локального инструмента.",
                    style = MaterialTheme.typography.bodySmall,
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
