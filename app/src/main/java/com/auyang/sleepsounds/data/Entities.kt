package com.auyang.sleepsounds.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

enum class SessionState {
    RECORDING,
    RECORDED,
    ANALYZING,
    READY,
    INTERRUPTED,
    FAILED,
}

enum class SoundLabel {
    SNORE,
    SLEEP_TALK,
    OTHER,
}

@Entity(tableName = "sleep_sessions")
data class SleepSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val startedAtEpochMs: Long,
    val stoppedAtEpochMs: Long? = null,
    val state: SessionState,
    val thresholdLevel: Int = 50,
    val continuousSoundGapMs: Long = 5_000,
    val totalDurationMs: Long = 0,
    val gapSummary: String = "",
    val analysisError: String? = null,
)

@Entity(
    tableName = "audio_chunks",
    foreignKeys = [
        ForeignKey(
            entity = SleepSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("sessionId"),
        Index(value = ["sessionId", "chunkIndex"], unique = true),
    ],
)
data class AudioChunkEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val chunkIndex: Int,
    val fileName: String,
    val startMs: Long,
    val durationMs: Long,
)

@Entity(
    tableName = "sound_events",
    foreignKeys = [
        ForeignKey(
            entity = SleepSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class SoundEventEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val startMs: Long,
    val endMs: Long,
    val peakDbfs: Float,
    val analysisVersion: Int,
    val userLabel: SoundLabel? = null,
)

@Entity(
    tableName = "recording_tags",
    foreignKeys = [
        ForeignKey(
            entity = SleepSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("sessionId")],
)
data class RecordingTagEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val sessionId: Long,
    val timeMs: Long,
    val name: String,
    val createdAtEpochMs: Long,
)

class SleepTypeConverters {
    @TypeConverter
    fun sessionStateToString(value: SessionState): String = value.name

    @TypeConverter
    fun stringToSessionState(value: String): SessionState = SessionState.valueOf(value)

    @TypeConverter
    fun soundLabelToString(value: SoundLabel?): String? = value?.name

    @TypeConverter
    fun stringToSoundLabel(value: String?): SoundLabel? = value?.let(SoundLabel::valueOf)
}

