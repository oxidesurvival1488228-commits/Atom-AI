package com.atomai.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        ChatEntity::class,
        MessageEntity::class,
        AttachmentEntity::class,
        MemorySnapshotEntity::class,
        AppSettingsEntity::class,
        ProjectTaskEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class AtomDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun memoryDao(): MemoryDao
    abstract fun settingsDao(): SettingsDao
    abstract fun projectTaskDao(): ProjectTaskDao
}
