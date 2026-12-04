package com.auyang.sleepsounds.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        SleepSessionEntity::class,
        AudioChunkEntity::class,
        SoundEventEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(SleepTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sleepDao(): SleepDao

    companion object {
        fun create(context: Context): AppDatabase = Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "sleep_sounds.db",
        ).build()
    }
}
