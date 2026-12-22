package com.atomai.data

import androidx.room.withTransaction
import java.util.UUID
import kotlinx.coroutines.flow.Flow

fun interface MemorySummarizer {
    suspend fun summarize(transcript: String, previousSummary: String?): String
}

sealed interface RolloverResult {
    data class NotNeeded(val estimatedTokens: Int, val thresholdTokens: Int) : RolloverResult
    data class Created(val continuation: ChatEntity, val summary: MemorySnapshotEntity) : RolloverResult
    data class Failed(val reason: String) : RolloverResult
}

class AtomRepository(private val database: AtomDatabase) {
    fun observeProjects(): Flow<List<ProjectEntity>> = database.projectDao().observeProjects()

    fun observeProjectChats(projectId: String): Flow<List<ChatEntity>> =
        database.chatDao().observeChats(projectId)

    fun observeStandaloneChats(): Flow<List<ChatEntity>> =
        database.chatDao().observeChats(null)

    fun observeMessages(chatId: String): Flow<List<MessageEntity>> =
        database.messageDao().observeMessages(chatId)

    fun observeProjectFiles(projectId: String): Flow<List<AttachmentEntity>> =
        database.attachmentDao().observeProjectFiles(projectId)

    suspend fun createProject(name: String, description: String = "", instructions: String = ""): ProjectEntity {
        val now = System.currentTimeMillis()
        return ProjectEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim().ifBlank { "Новый проект" },
            description = description,
            instructions = instructions,
            createdAt = now,
            updatedAt = now
        ).also { database.projectDao().upsert(it) }
    }

    suspend fun updateProject(project: ProjectEntity) {
        database.projectDao().upsert(project.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun createChat(title: String, modelId: String, projectId: String? = null): ChatEntity {
        val now = System.currentTimeMillis()
        return ChatEntity(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "Новый чат" },
            projectId = projectId,
            modelId = modelId,
            createdAt = now,
            updatedAt = now
        ).also { database.chatDao().upsert(it) }
    }

    suspend fun saveMessage(chatId: String, role: String, content: String): MessageEntity {
        val now = System.currentTimeMillis()
        val message = MessageEntity(
            id = UUID.randomUUID().toString(),
            chatId = chatId,
            role = role,
            content = content,
            createdAt = now
        )
        database.withTransaction {
            database.messageDao().upsert(message)
            database.chatDao().touch(chatId, now)
        }
        return message
    }

    suspend fun editMessage(message: MessageEntity, newContent: String) {
        database.messageDao().upsert(
            message.copy(content = newContent, editedAt = System.currentTimeMillis(), isEdited = true)
        )
    }

    suspend fun addProjectFile(
        projectId: String,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        localPath: String
    ): AttachmentEntity {
        val file = AttachmentEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            localPath = localPath,
            createdAt = System.currentTimeMillis()
        )
        database.attachmentDao().upsert(file)
        return file
    }

    /**
     * Creates a linked continuation only after a non-empty summary is produced.
     * The original chat and its complete transcript are never deleted.
     */
    suspend fun rolloverIfNeeded(
        chatId: String,
        settings: AppSettingsEntity,
        summarizer: MemorySummarizer,
        reservedResponseTokens: Int = 512
    ): RolloverResult {
        val chat = database.chatDao().getChat(chatId)
            ?: return RolloverResult.Failed("Исходный чат не найден.")

        val messages = database.messageDao().getMessages(chatId)
        val previous = database.memoryDao().latest(
            if (chat.projectId == null) "CHAT" else "PROJECT",
            chat.projectId ?: chatId
        )
        val transcript = messages.joinToString("\n") { "${it.role}: ${it.content}" }
        val transcriptTokens = estimateTokens(transcript)
        val previousTokens = previous?.tokenEstimate ?: 0
        val promptTokens = estimateTokens(settings.systemPrompt)
        val availableTokens = (settings.contextLength - reservedResponseTokens).coerceAtLeast(1)
        val threshold = (availableTokens * settings.rolloverThresholdPercent.coerceIn(50, 95) / 100)
        val estimated = transcriptTokens + previousTokens + promptTokens

        if (estimated < threshold) return RolloverResult.NotNeeded(estimated, threshold)
        if (transcript.isBlank()) return RolloverResult.Failed("Нет сообщений для переноса.")

        val summaryText = runCatching {
            summarizer.summarize(transcript, previous?.summary)
        }.getOrElse {
            return RolloverResult.Failed("Не удалось создать сводку: ${it.message ?: "ошибка генерации"}")
        }.trim()

        if (summaryText.isBlank()) {
            return RolloverResult.Failed("Сводка пуста. Старый чат сохранён, перенос не выполнен.")
        }

        val now = System.currentTimeMillis()
        val nextChat = ChatEntity(
            id = UUID.randomUUID().toString(),
            title = "${chat.title} — продолжение",
            projectId = chat.projectId,
            modelId = chat.modelId,
            parentChatId = chat.id,
            createdAt = now,
            updatedAt = now
        )
        val snapshot = MemorySnapshotEntity(
            id = UUID.randomUUID().toString(),
            scopeType = if (chat.projectId == null) "CHAT" else "PROJECT",
            scopeId = chat.projectId ?: chat.id,
            summary = summaryText,
            sourceChatId = chat.id,
            tokenEstimate = estimateTokens(summaryText),
            createdAt = now
        )

        database.withTransaction {
            database.memoryDao().upsert(snapshot)
            database.chatDao().upsert(nextChat)
        }
        return RolloverResult.Created(nextChat, snapshot)
    }

    private fun estimateTokens(text: String): Int = (text.length / 4.0).toInt().coerceAtLeast(0)
}
