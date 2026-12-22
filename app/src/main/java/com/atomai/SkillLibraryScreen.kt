package com.atomai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.atomai.skills.SkillCatalogEntry
import com.atomai.skills.SkillDocument
import com.atomai.skills.SkillEngine
import kotlinx.coroutines.launch

@Composable
fun SkillLibraryScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var catalog by remember { mutableStateOf<List<SkillCatalogEntry>>(emptyList()) }
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("all") }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var selectedEntry by remember { mutableStateOf<SkillCatalogEntry?>(null) }
    var selectedDocument by remember { mutableStateOf<SkillDocument?>(null) }
    var loadingDocument by remember { mutableStateOf(false) }

    LaunchedEffect(refreshKey) {
        loading = true
        error = null
        runCatching { SkillEngine.loadCatalog(context, forceRefresh = refreshKey > 0) }
            .onSuccess { catalog = it }
            .onFailure { error = it.message ?: "Не удалось обновить каталог." }
        loading = false
    }

    val categories = remember(catalog) {
        listOf("all") + catalog.map { it.category }.distinct().sorted()
    }
    val filtered = remember(catalog, search, selectedCategory) {
        catalog.filter { entry ->
            val matchesCategory = selectedCategory == "all" || entry.category == selectedCategory
            val haystack = listOf(entry.title, entry.source, entry.path, entry.sourceLabel)
                .joinToString(" ").lowercase()
            matchesCategory && (search.isBlank() || haystack.contains(search.trim().lowercase()))
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AtomPageHeader(
            title = "Библиотека навыков",
            subtitle = "Инструменты, знания и Agent Skills для задач Atom.",
            action = {
                TextButton(onClick = { refreshKey++ }, enabled = !loading) {
                    Text(if (loading) "Обновление…" else "Обновить")
                }
            }
        )

        AtomPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("НАВЫКИ", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary, letterSpacing = 1.4.sp)
                    Text("\${catalog.count { it.isAgentSkill }}", style = MaterialTheme.typography.headlineSmall)
                    Text("Agent Skills", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("КАТАЛОГ", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary, letterSpacing = 1.4.sp)
                    Text("\${catalog.size}", style = MaterialTheme.typography.headlineSmall)
                    Text("записей", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("ИСТОЧНИКИ", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary, letterSpacing = 1.4.sp)
                    Text("\${catalog.map { it.source }.distinct().size}", style = MaterialTheme.typography.headlineSmall)
                    Text("подключено", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Поиск по навыкам и источникам") }
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories, key = { it }) { category ->
                FilterChip(
                    selected = selectedCategory == category,
                    onClick = { selectedCategory = category },
                    label = { Text(categoryLabel(category)) }
                )
            }
        }

        Text(
            when {
                loading -> "Сканирую источники GitHub…"
                error != null -> error!!
                else -> "Найдено: ${filtered.size} записей · ${catalog.count { it.isAgentSkill }} Agent Skills · ${catalog.map { it.source }.distinct().size} источников"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (loading && catalog.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator()
                Text("Загружаю индекс репозиториев. При первом запуске это может занять некоторое время.")
            }
        } else if (filtered.isEmpty()) {
            AtomPanel(modifier = Modifier.fillMaxWidth()) {
                Text(
                    if (error != null) "Каталог пока недоступен. Проверьте подключение и нажмите «Обновить»."
                    else "По этому запросу ничего не найдено.",
                    modifier = Modifier.padding(18.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { entry ->
                    AtomPanel(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .clickable {
                                    selectedEntry = entry
                                    selectedDocument = null
                                    loadingDocument = true
                                    scope.launch {
                                        selectedDocument = SkillEngine.loadSkillDocument(context, entry)
                                        loadingDocument = false
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    if (entry.isAgentSkill) "AGENT SKILL" else "REFERENCE",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    categoryLabel(entry.category),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Text(entry.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                entry.source + " · " + entry.path,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                selectedEntry = null
                selectedDocument = null
            },
            title = { Text(entry.title) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(entry.source, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text(entry.path, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when {
                        loadingDocument -> CircularProgressIndicator()
                        selectedDocument == null -> Text("Не удалось загрузить документ. Проверьте подключение и попробуйте позже.")
                        else -> Text(
                            selectedDocument!!.content.take(18000),
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    selectedEntry = null
                    selectedDocument = null
                }) { Text("Закрыть") }
            }
        )
    }
}

private fun categoryLabel(category: String): String = when (category) {
    "all" -> "Все"
    "design" -> "Дизайн"
    "android" -> "Android"
    "programming" -> "Код"
    "web" -> "Веб"
    "games" -> "Игры"
    "ai" -> "ИИ"
    "backend" -> "Backend"
    "git" -> "Git"
    "build" -> "Сборка"
    "documents" -> "Документы"
    "security" -> "Безопасность"
    "automation" -> "Автоматизация"
    "media" -> "Графика"
    "testing" -> "Тестирование"
    "docs" -> "Документация"
    "discovery" -> "Поиск навыков"
    "pawn" -> "Pawn"
    "samp" -> "SA-MP"
    "crmp" -> "CRMP"
    "openmp" -> "open.mp"
    "plugins" -> "Плагины"
    else -> category.replaceFirstChar { it.uppercase() }
}
