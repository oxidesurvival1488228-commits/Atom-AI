package com.atomai.data

import androidx.room.withTransaction
import java.util.UUID
import java.io.File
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
    fun observeProjectTasks(projectId: String): Flow<List<ProjectTaskEntity>> = database.projectTaskDao().observeTasks(projectId)
    fun observeProjectChats(projectId: String): Flow<List<ChatEntity>> = database.chatDao().observeChats(projectId)
    fun observeStandaloneChats(): Flow<List<ChatEntity>> = database.chatDao().observeChats(null)
    fun observeAllChats(): Flow<List<ChatEntity>> = database.chatDao().observeAllChats()
    fun observeAllFiles(): Flow<List<AttachmentEntity>> = database.attachmentDao().observeAllFiles()
    fun observeSettings(): Flow<AppSettingsEntity?> = database.settingsDao().observeSettings()

    suspend fun saveSettings(settings: AppSettingsEntity) = database.settingsDao().upsert(settings)
    fun observeMessages(chatId: String): Flow<List<MessageEntity>> = database.messageDao().observeMessages(chatId)
    suspend fun getMessages(chatId: String): List<MessageEntity> = database.messageDao().getMessages(chatId)
    suspend fun getChat(chatId: String): ChatEntity? = database.chatDao().getChat(chatId)
    suspend fun latestMemoryForChat(chatId: String): MemorySnapshotEntity? {
        val chat = database.chatDao().getChat(chatId) ?: return null
        return database.memoryDao().latest(
            if (chat.projectId == null) "CHAT" else "PROJECT",
            chat.projectId ?: chatId
        )
    }
    suspend fun getProject(projectId: String): ProjectEntity? = database.projectDao().getProject(projectId)
    fun observeProjectFiles(projectId: String): Flow<List<AttachmentEntity>> = database.attachmentDao().observeProjectFiles(projectId)
    suspend fun getProjectFiles(projectId: String): List<AttachmentEntity> = database.attachmentDao().getProjectFiles(projectId)
    suspend fun getMessageAttachments(messageId: String): List<AttachmentEntity> = database.attachmentDao().getMessageAttachments(messageId)
    suspend fun getChatFiles(chatId: String): List<AttachmentEntity> =
        database.messageDao().getMessages(chatId).flatMap { message ->
            database.attachmentDao().getMessageAttachments(message.id)
        }
    fun observeProjectMemory(projectId: String): Flow<MemorySnapshotEntity?> = database.memoryDao().observeLatest("PROJECT", projectId)
    suspend fun saveMemory(snapshot: MemorySnapshotEntity, summary: String) {
        database.memoryDao().upsert(snapshot.copy(summary = summary, tokenEstimate = ContextWindowPolicy.estimateTokens(summary), createdAt = System.currentTimeMillis()))
    }
    fun observeMessageAttachments(messageId: String): Flow<List<AttachmentEntity>> = database.attachmentDao().observeMessageAttachments(messageId)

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

    suspend fun createProjectTask(projectId: String, title: String, description: String = ""): ProjectTaskEntity {
        val now = System.currentTimeMillis()
        return ProjectTaskEntity(
            id = UUID.randomUUID().toString(),
            projectId = projectId,
            title = title.trim(),
            description = description,
            createdAt = now,
            updatedAt = now
        ).also { database.projectTaskDao().upsert(it) }
    }

    suspend fun updateProjectTask(task: ProjectTaskEntity) {
        database.projectTaskDao().upsert(task.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteProjectTask(taskId: String) {
        database.projectTaskDao().delete(taskId)
    }

    suspend fun deleteProject(projectId: String) {
        val projectChats = database.chatDao().getProjectChats(projectId)
        val projectFiles = database.attachmentDao().getProjectFiles(projectId)
        database.withTransaction {
            projectChats.forEach { chat ->
                database.messageDao().getMessages(chat.id).forEach { message ->
                    deleteMessageAttachments(message.id)
                }
                database.messageDao().deleteForChat(chat.id)
                database.chatDao().delete(chat.id)
            }
            projectFiles.forEach { file ->
                runCatching { File(file.localPath).delete() }
                database.attachmentDao().delete(file.id)
            }
            database.projectTaskDao().deleteForProject(projectId)
            database.memoryDao().clear("PROJECT", projectId)
            database.projectDao().delete(projectId)
        }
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

    suspend fun updateChatModel(chatId: String, modelId: String) {
        database.chatDao().updateModel(chatId, modelId, System.currentTimeMillis())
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

    suspend fun deleteChat(chatId: String) {
        database.withTransaction {
            val messages = database.messageDao().getMessages(chatId)
            messages.forEach { deleteMessageAttachments(it.id) }
            database.messageDao().deleteForChat(chatId)
            database.chatDao().delete(chatId)
        }
    }

    suspend fun saveMessageAttachment(
        messageId: String,
        displayName: String,
        mimeType: String,
        sizeBytes: Long,
        localPath: String
    ): AttachmentEntity {
        val attachment = AttachmentEntity(
            id = UUID.randomUUID().toString(),
            messageId = messageId,
            displayName = displayName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            localPath = localPath,
            createdAt = System.currentTimeMillis()
        )
        database.attachmentDao().upsert(attachment)
        return attachment
    }

    suspend fun editMessage(message: MessageEntity, newContent: String) {
        database.messageDao().upsert(
            message.copy(content = newContent, editedAt = System.currentTimeMillis(), isEdited = true)
        )
    }

    private suspend fun deleteMessageAttachments(messageId: String) {
        database.attachmentDao().getMessageAttachments(messageId).forEach { attachment ->
            runCatching { File(attachment.localPath).delete() }
            database.attachmentDao().delete(attachment.id)
        }
    }

    suspend fun deleteAttachment(attachmentId: String) {
        val attachment = database.attachmentDao().getAttachment(attachmentId) ?: return
        runCatching { File(attachment.localPath).delete() }
        database.attachmentDao().delete(attachmentId)
    }

    suspend fun deleteProjectFiles(projectId: String) {
        database.attachmentDao().getProjectFiles(projectId).forEach { attachment ->
            runCatching { File(attachment.localPath).delete() }
            database.attachmentDao().delete(attachment.id)
        }
    }

    suspend fun deleteMessageAndFollowing(messageId: String) {
        val message = database.messageDao().getMessage(messageId) ?: return
        val messages = database.messageDao().getMessages(message.chatId)
        val startIndex = messages.indexOfFirst { it.id == messageId }
        if (startIndex < 0) return
        val removed = messages.drop(startIndex)
        database.withTransaction {
            removed.forEach { item ->
                deleteMessageAttachments(item.id)
                database.messageDao().delete(item.id)
            }
            database.chatDao().touch(message.chatId, System.currentTimeMillis())
        }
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
     * A continuation is created only after a non-empty summary is produced.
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
        val memoryScopeType = if (chat.projectId == null) "CHAT" else "PROJECT"
        val memoryScopeId = chat.projectId ?: chatId
        val previous = database.memoryDao().latest(memoryScopeType, memoryScopeId)
        val fullTranscript = messages.joinToString("\n") { "${it.role}: ${it.content}" }
        val historyToSummarize = if (messages.lastOrNull()?.role == "user") messages.dropLast(1) else messages
        val transcript = historyToSummarize.joinToString("\n") { "${it.role}: ${it.content}" }
        val estimated = ContextWindowPolicy.estimateTokens(fullTranscript) +
            (previous?.tokenEstimate ?: 0) + ContextWindowPolicy.estimateTokens(settings.systemPrompt)
        val threshold = ContextWindowPolicy.rolloverThreshold(
            contextLength = settings.contextLength,
            reservedResponseTokens = reservedResponseTokens,
            thresholdPercent = settings.rolloverThresholdPercent
        )

        if (estimated < threshold) return RolloverResult.NotNeeded(estimated, threshold)
        if (transcript.isBlank()) return RolloverResult.Failed("Недостаточно предыдущей переписки для безопасного переноса. Текущее сообщение сохранено.")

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
            scopeType = memoryScopeType,
            scopeId = if (chat.projectId == null) nextChat.id else chat.projectId,
            summary = summaryText,
            sourceChatId = chat.id,
            tokenEstimate = ContextWindowPolicy.estimateTokens(summaryText),
            createdAt = now
        )

        database.withTransaction {
            database.memoryDao().upsert(snapshot)
            database.chatDao().upsert(nextChat)
        }
        return RolloverResult.Created(nextChat, snapshot)
    }
}
