package com.atomai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SingularityHomeScreen(
    modelReady: Boolean,
    onOpenAssistant: () -> Unit,
    onOpenCode: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    "PERSONAL INTELLIGENCE",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 9.sp,
                    letterSpacing = 2.2.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Система готова к работе",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF152018),
                border = BorderStroke(1.dp, Color(0xFF5D966E).copy(alpha = 0.34f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier.size(6.dp),
                        shape = RoundedCornerShape(50),
                        color = if (modelReady) Color(0xFF7ED69A) else Color(0xFFD8A85C)
                    ) {}
                    Text(
                        if (modelReady) "ONLINE" else "STANDBY",
                        color = Color(0xFFE6E9E4),
                        fontSize = 9.sp,
                        letterSpacing = 1.2.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        SingularityBlackHole(
            modifier = Modifier.size(244.dp),
            active = false
        )
        Text(
            "За горизонтом — возможности",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(7.dp))
        Text(
            "Одна система для идей, знаний и разработки.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(26.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingularityActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.ChatBubbleOutline,
                eyebrow = "INTELLIGENCE",
                title = "AI Assistant",
                detail = "Диалог и анализ",
                onClick = onOpenAssistant
            )
            SingularityActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Code,
                eyebrow = "AUTONOMOUS IDE",
                title = "Code",
                detail = "Разработка с агентом",
                onClick = onOpenCode
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingularityActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.FolderOpen,
                eyebrow = "WORKSPACES",
                title = "Проекты",
                detail = "Файлы и контекст",
                onClick = onOpenProjects
            )
            SingularityActionCard(
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.History,
                eyebrow = "CONTINUITY",
                title = "История",
                detail = "Предыдущие сессии",
                onClick = onOpenHistory
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "SINGULARITY  ·  BEYOND THE EVENT HORIZON",
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f),
            fontSize = 8.sp,
            letterSpacing = 1.6.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SingularityActionCard(
    modifier: Modifier,
    icon: ImageVector,
    eyebrow: String,
    title: String,
    detail: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(126.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    eyebrow,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    fontSize = 7.sp,
                    letterSpacing = 1.0.sp
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text(detail, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
