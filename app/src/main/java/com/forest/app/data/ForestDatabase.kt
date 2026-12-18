package com.forest.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [EventEntity::class, TaskEntity::class, NoteEntity::class, HolidayPrefEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ForestDatabase : RoomDatabase() {
    abstract fun eventDao(): EventDao
    abstract fun taskDao(): TaskDao
    abstract fun noteDao(): NoteDao
    abstract fun holidayPrefDao(): HolidayPrefDao

    companion object {
        @Volatile
        private var instance: ForestDatabase? = null

        fun get(context: Context): ForestDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ForestDatabase::class.java,
                    "forest.db"
                ).build().also { instance = it }
            }
    }
}
