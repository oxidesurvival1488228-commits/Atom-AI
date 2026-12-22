package com.atomai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONArray

private data class AtomModel(
    val id: String,
    val name: String,
    val baseModel: String,
    val description: String
)

private data class ChatMessage(val text: String, val fromUser: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val models = loadModels()
        setContent { AtomAiApp(models) }
    }

    private fun loadModels(): List<AtomModel> = runCatching {
        val source = assets.open("models.json").bufferedReader().use { it.readText() }
        val json = JSONArray(source)
        List(json.length()) { index ->
            val item = json.getJSONObject(index)
            AtomModel(
                id = item.getString("id"),
                name = item.getString("name"),
                baseModel = item.getString("baseModel"),
                description = item.getString("description")
            )
        }
    }.getOrElse { emptyList() }
}

@Composable
private fun AtomAiApp(models: List<AtomModel>) {
    var darkTheme by remember { mutableStateOf(false) }
    MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            ChatScreen(models, darkTheme) { darkTheme = it }
        }
    }
}

@Composable
private fun ChatScreen(
    models: List<AtomModel>,
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit
) {
    var selectedModel by remember(models) { mutableStateOf(models.firstOrNull()) }
    var menuExpanded by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf(ChatMessage("Здравствуйте. Я Atom AI. Выберите модель и отправьте сообщение.", false))
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("ATOM AI", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Локальный ИИ-ассистент", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Тёмная тема", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.width(6.dp))
                Switch(checked = darkTheme, onCheckedChange = onThemeChange)
            }
        }

        Box {
            TextButton(onClick = { menuExpanded = true }, enabled = models.isNotEmpty()) {
                Text(selectedModel?.name ?: "Модели не найдены")
                Text("  ▾")
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                models.forEach { model ->
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(model.name, fontWeight = FontWeight.SemiBold)
                                Text(model.baseModel, style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        onClick = { selectedModel = model; menuExpanded = false }
                    )
                }
            }
        }

        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages) { message ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (message.fromUser) Arrangement.End else Arrangement.Start
                ) {
                    Card(
                        Modifier.fillMaxWidth(0.88f),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (message.fromUser)
                                MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Text(message.text, Modifier.padding(14.dp), color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        Text(
            selectedModel?.description ?: "Каталог моделей пуст.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Напишите сообщение…") },
                maxLines = 4
            )
            Button(
                enabled = input.isNotBlank(),
                onClick = {
                    val text = input.trim()
                    if (text.isNotEmpty()) {
                        messages.add(ChatMessage(text, true))
                        messages.add(ChatMessage(
                            "Интерфейс готов. Локальный движок будет подключён отдельным этапом.",
                            false
                        ))
                        input = ""
                    }
                }
            ) { Text("Отправить") }
        }
    }
}
