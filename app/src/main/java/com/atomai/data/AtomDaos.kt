package com.atomai.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE isArchived = 0 ORDER BY updatedAt DESC, rowid DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    fun observeProject(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId LIMIT 1")
    suspend fun getProject(projectId: String): ProjectEntity?

    @Upsert
    suspend fun upsert(project: ProjectEntity)

    @Query("UPDATE projects SET isArchived = 1, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun archive(projectId: String, updatedAt: Long)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun delete(projectId: String)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats WHERE isArchived = 0 AND (:projectId IS NULL AND projectId IS NULL OR projectId = :projectId) ORDER BY updatedAt DESC, rowid DESC")
    fun observeChats(projectId: String?): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE projectId = :projectId")
    suspend fun getProjectChats(projectId: String): List<ChatEntity>

    @Query("SELECT * FROM chats WHERE id = :chatId LIMIT 1")
    suspend fun getChat(chatId: String): ChatEntity?

    @Query("SELECT * FROM chats WHERE isArchived = 0 ORDER BY updatedAt DESC, rowid DESC")
    fun observeAllChats(): Flow<List<ChatEntity>>

    @Upsert
    suspend fun upsert(chat: ChatEntity)

    @Query("UPDATE chats SET updatedAt = :updatedAt WHERE id = :chatId")
    suspend fun touch(chatId: String, updatedAt: Long)

    @Query("UPDATE chats SET modelId = :modelId, updatedAt = :updatedAt WHERE id = :chatId")
    suspend fun updateModel(chatId: String, modelId: String, updatedAt: Long)

    @Query("UPDATE chats SET parentChatId = NULL WHERE parentChatId = :chatId")
    suspend fun detachChildren(chatId: String)

    @Query("DELETE FROM chats WHERE id = :chatId")
    suspend fun delete(chatId: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC, rowid ASC")
    fun observeMessages(chatId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC, rowid ASC")
    suspend fun getMessages(chatId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessage(messageId: String): MessageEntity?

    @Upsert
    suspend fun upsert(message: MessageEntity)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun delete(messageId: String)

    @Query("DELETE FROM messages WHERE chatId = :chatId")
    suspend fun deleteForChat(chatId: String)
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE projectId = :projectId ORDER BY createdAt DESC, rowid DESC")
    fun observeProjectFiles(projectId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE projectId = :projectId ORDER BY createdAt DESC, rowid DESC")
    suspend fun getProjectFiles(projectId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments ORDER BY createdAt DESC, rowid DESC")
    fun observeAllFiles(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE messageId = :messageId ORDER BY createdAt ASC, rowid ASC")
    fun observeMessageAttachments(messageId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE messageId = :messageId ORDER BY createdAt ASC, rowid ASC")
    suspend fun getMessageAttachments(messageId: String): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE id = :attachmentId LIMIT 1")
    suspend fun getAttachment(attachmentId: String): AttachmentEntity?

    @Upsert
    suspend fun upsert(attachment: AttachmentEntity)

    @Query("DELETE FROM attachments WHERE id = :attachmentId")
    suspend fun delete(attachmentId: String)

    @Query("DELETE FROM attachments WHERE projectId = :projectId")
    suspend fun deleteProjectFiles(projectId: String)

    @Query("DELETE FROM attachments WHERE messageId = :messageId")
    suspend fun deleteMessageFiles(messageId: String)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memory_snapshots WHERE scopeType = :scopeType AND scopeId = :scopeId ORDER BY createdAt DESC, rowid DESC LIMIT 1")
    suspend fun latest(scopeType: String, scopeId: String): MemorySnapshotEntity?

    @Query("SELECT * FROM memory_snapshots WHERE scopeType = :scopeType AND scopeId = :scopeId ORDER BY createdAt DESC, rowid DESC LIMIT 1")
    fun observeLatest(scopeType: String, scopeId: String): Flow<MemorySnapshotEntity?>

    @Upsert
    suspend fun upsert(snapshot: MemorySnapshotEntity)

    @Query("DELETE FROM memory_snapshots WHERE scopeType = :scopeType AND scopeId = :scopeId")
    suspend fun clear(scopeType: String, scopeId: String)

    @Query("UPDATE memory_snapshots SET sourceChatId = NULL WHERE sourceChatId = :chatId")
    suspend fun clearSourceChatReference(chatId: String)
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<AppSettingsEntity?>

    @Upsert
    suspend fun upsert(settings: AppSettingsEntity)
}

@Dao
interface ProjectTaskDao {
    @Query("SELECT * FROM project_tasks WHERE projectId = :projectId ORDER BY isDone ASC, updatedAt DESC, rowid DESC")
    fun observeTasks(projectId: String): Flow<List<ProjectTaskEntity>>

    @Upsert
    suspend fun upsert(task: ProjectTaskEntity)

    @Query("DELETE FROM project_tasks WHERE id = :taskId")
    suspend fun delete(taskId: String)

    @Query("DELETE FROM project_tasks WHERE projectId = :projectId")
    suspend fun deleteForProject(projectId: String)
}
