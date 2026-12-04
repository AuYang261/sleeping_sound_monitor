package com.auyang.sleepsounds.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SleepSessionEntity::class,
        AudioChunkEntity::class,
        SoundEventEntity::class,
    ],
    version = 3,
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
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE sleep_sessions ADD COLUMN analysisError TEXT",
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE sleep_sessions ADD COLUMN " +
                        "continuousSoundGapMs INTEGER NOT NULL DEFAULT 5000",
                )
            }
        }
    }
}
