package com.atomai.data

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object AtomDatabaseProvider {
    private val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "CREATE TABLE IF NOT EXISTS `project_tasks` (" +
                    "`id` TEXT NOT NULL, " +
                    "`projectId` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`description` TEXT NOT NULL, " +
                    "`isDone` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_project_tasks_projectId` " +
                    "ON `project_tasks` (`projectId`)"
            )
            database.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_project_tasks_updatedAt` " +
                    "ON `project_tasks` (`updatedAt`)"
            )
        }
    }

    @Volatile
    private var instance: AtomDatabase? = null

    fun get(context: Context): AtomDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AtomDatabase::class.java,
                "atom-ai.db"
            ).addMigrations(MIGRATION_1_2).build().also { instance = it }
        }
}
