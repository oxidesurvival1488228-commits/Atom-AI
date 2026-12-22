package com.atomai.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects", indices = [Index("updatedAt")])
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String = "",
    val instructions: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "chats",
    indices = [Index("projectId"), Index("updatedAt"), Index("parentChatId")]
)
data class ChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    val projectId: String? = null,
    val modelId: String,
    val parentChatId: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val isArchived: Boolean = false
)

@Entity(
    tableName = "messages",
    indices = [Index("chatId"), Index(value = ["chatId", "createdAt"])]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val role: String,
    val content: String,
    val createdAt: Long,
    val editedAt: Long? = null,
    val isEdited: Boolean = false
)

@Entity(
    tableName = "attachments",
    indices = [Index("projectId"), Index("messageId")]
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val projectId: String? = null,
    val messageId: String? = null,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localPath: String,
    val createdAt: Long
)

@Entity(
    tableName = "memory_snapshots",
    indices = [Index(value = ["scopeType", "scopeId"]), Index("createdAt")]
)
data class MemorySnapshotEntity(
    @PrimaryKey val id: String,
    // GLOBAL, PROJECT, or CHAT
    val scopeType: String,
    val scopeId: String,
    val summary: String,
    val sourceChatId: String? = null,
    val tokenEstimate: Int,
    val createdAt: Long
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val temperature: Float = 0.7f,
    val contextLength: Int = 4096,
    val threads: Int = 4,
    val rolloverThresholdPercent: Int = 80,
    val systemPrompt: String = "",
    val addAppSafetyFilters: Boolean = false
)

@Entity(tableName = "project_tasks", indices = [Index("projectId"), Index("updatedAt")])
data class ProjectTaskEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val title: String,
    val description: String = "",
    val isDone: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
