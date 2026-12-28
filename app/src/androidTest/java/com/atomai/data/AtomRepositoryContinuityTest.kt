package com.atomai.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AtomRepositoryContinuityTest {
    private lateinit var database: AtomDatabase
    private lateinit var repository: AtomRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AtomDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = AtomRepository(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun deletingParentChatDetachesChildAndPreservesChildMemory() = runBlocking {
        val parent = repository.createChat("Исходный чат", "atom-mini")
        val child = repository.createContinuationChat(parent.id, "Важная сводка")!!

        assertEquals(parent.id, database.memoryDao().latest("CHAT", child.id)?.sourceChatId)

        repository.deleteChat(parent.id)

        assertNull(repository.getChat(parent.id))
        assertNull(repository.getChat(child.id)?.parentChatId)
        assertNull(database.memoryDao().latest("CHAT", parent.id))
        val retainedMemory = repository.latestMemoryForChat(child.id)
        assertNotNull(retainedMemory)
        assertEquals("Важная сводка", retainedMemory?.summary)
        assertNull(database.memoryDao().latest("CHAT", child.id)?.sourceChatId)
    }

    @Test
    fun messageOrderingIsStableWhenTimestampsMatch() = runBlocking {
        val chat = repository.createChat("Порядок", "atom-mini")
        val timestamp = System.currentTimeMillis()
        val first = MessageEntity("first", chat.id, "user", "Первое", timestamp)
        val second = MessageEntity("second", chat.id, "assistant", "Второе", timestamp)

        database.messageDao().upsert(first)
        database.messageDao().upsert(second)

        assertEquals(listOf("first", "second"), repository.getMessages(chat.id).map { it.id })
    }

    @Test
    fun rolloverAbortsIfSourceChatChangesDuringSummarization() = runBlocking {
        val chat = repository.createChat("Исходный чат", "atom-mini")
        repository.saveMessage(chat.id, "assistant", "x".repeat(300))
        repository.saveMessage(chat.id, "user", "Продолжи")

        val result = repository.rolloverIfNeeded(
            chatId = chat.id,
            settings = AppSettingsEntity(contextLength = 64, rolloverThresholdPercent = 50),
            summarizer = MemorySummarizer { _, _ ->
                repository.updateChatModel(chat.id, "atom-code")
                "Сводка"
            },
            reservedResponseTokens = 1
        )

        assert(result is RolloverResult.Failed)
        assertEquals("atom-code", repository.getChat(chat.id)?.modelId)
        assertNull(database.memoryDao().latest("CHAT", chat.id))
        assertEquals(2, repository.getMessages(chat.id).size)
    }

    @Test
    fun latestMemoryUsesInsertionOrderWhenTimestampsMatch() = runBlocking {
        val timestamp = System.currentTimeMillis()
        val first = MemorySnapshotEntity("memory-first", "CHAT", "chat-1", "Старая", null, 2, timestamp)
        val second = MemorySnapshotEntity("memory-second", "CHAT", "chat-1", "Новая", null, 2, timestamp)

        database.memoryDao().upsert(first)
        database.memoryDao().upsert(second)

        assertEquals("Новая", database.memoryDao().latest("CHAT", "chat-1")?.summary)
    }

    @Test
    fun continuationIsNotCreatedForDeletedSourceChat() = runBlocking {
        val source = repository.createChat("Удалённый источник", "atom-mini")
        repository.deleteChat(source.id)

        assertNull(repository.createContinuationChat(source.id, "Не должна сохраниться"))
    }

    @Test
    fun deletingProjectRemovesChatContinuitySnapshots() = runBlocking {
        val project = repository.createProject("Тестовый проект")
        val parent = repository.createChat("Исходный чат", "atom-mini", project.id)
        val child = repository.createContinuationChat(parent.id, "Память проекта")!!

        // Continuation memory belongs to the child chat; the parent has no snapshot.
        assertNull(database.memoryDao().latest("CHAT", parent.id))
        assertNotNull(database.memoryDao().latest("CHAT", child.id))

        repository.deleteProject(project.id)

        assertNull(repository.getChat(parent.id))
        assertNull(repository.getChat(child.id))
        assertNull(database.memoryDao().latest("CHAT", parent.id))
        assertNull(database.memoryDao().latest("CHAT", child.id))
        assertNull(repository.getProject(project.id))
    }
}
