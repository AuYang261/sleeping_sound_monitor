package com.auyang.sleepsounds.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.auyang.sleepsounds.sleep.StageSpan

@Database(
    entities = [
        SleepSessionEntity::class,
        AudioChunkEntity::class,
        SoundEventEntity::class,
        StageSpan::class,
        RecordingTagEntity::class,
    ],
    version = 5,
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
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()

        internal val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE recording_tags (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "sessionId INTEGER NOT NULL, " +
                        "timeMs INTEGER NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "createdAtEpochMs INTEGER NOT NULL, " +
                        "FOREIGN KEY(sessionId) REFERENCES sleep_sessions(id) ON DELETE CASCADE)",
                )
                database.execSQL(
                    "CREATE INDEX index_recording_tags_sessionId ON recording_tags(sessionId)",
                )
            }
        }

        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE sleep_stages (recordMs INTEGER NOT NULL, startMs INTEGER NOT NULL, " +
                        "endMs INTEGER NOT NULL, stage TEXT NOT NULL, source TEXT NOT NULL, " +
                        "PRIMARY KEY(recordMs, startMs))",
                )
            }
        }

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
