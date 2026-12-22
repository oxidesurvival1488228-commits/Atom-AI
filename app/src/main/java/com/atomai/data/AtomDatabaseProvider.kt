package com.atomai.data

import android.content.Context
import androidx.room.Room

object AtomDatabaseProvider {
    @Volatile
    private var instance: AtomDatabase? = null

    fun get(context: Context): AtomDatabase =
        instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AtomDatabase::class.java,
                "atom-ai.db"
            ).build().also { instance = it }
        }
}
