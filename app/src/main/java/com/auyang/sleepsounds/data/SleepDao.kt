package com.auyang.sleepsounds.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SleepDao {
    @Insert
    suspend fun insertSession(session: SleepSessionEntity): Long

    @Query("SELECT * FROM sleep_sessions WHERE id = :sessionId")
    suspend fun getSession(sessionId: Long): SleepSessionEntity?

    @Query("SELECT * FROM sleep_sessions WHERE id = :sessionId")
    fun observeSession(sessionId: Long): Flow<SleepSessionEntity?>

    @Query("SELECT * FROM sleep_sessions ORDER BY startedAtEpochMs DESC")
    suspend fun getSessions(): List<SleepSessionEntity>

    @Query("SELECT * FROM sleep_sessions ORDER BY startedAtEpochMs DESC")
    fun observeSessions(): Flow<List<SleepSessionEntity>>

    @Query(
        "SELECT * FROM sleep_sessions WHERE state = :state " +
            "ORDER BY startedAtEpochMs DESC LIMIT 1",
    )
    suspend fun getLatestSessionInState(state: SessionState): SleepSessionEntity?

    @Query(
        "UPDATE sleep_sessions SET state = :state, stoppedAtEpochMs = :stoppedAtEpochMs, " +
            "totalDurationMs = :totalDurationMs, gapSummary = :gapSummary WHERE id = :sessionId",
    )
    suspend fun updateSessionProgress(
        sessionId: Long,
        state: SessionState,
        stoppedAtEpochMs: Long?,
        totalDurationMs: Long,
        gapSummary: String,
    )

    @Query("UPDATE sleep_sessions SET thresholdLevel = :thresholdLevel WHERE id = :sessionId")
    suspend fun updateThreshold(sessionId: Long, thresholdLevel: Int)

    @Query(
        "UPDATE sleep_sessions SET thresholdLevel = :thresholdLevel, " +
            "continuousSoundGapMs = :continuousSoundGapMs WHERE id = :sessionId",
    )
    suspend fun updateDetectionSettings(
        sessionId: Long,
        thresholdLevel: Int,
        continuousSoundGapMs: Long,
    )

    @Query("UPDATE sleep_sessions SET analysisError = :message WHERE id = :sessionId")
    suspend fun updateAnalysisError(sessionId: Long, message: String?)

    @Insert
    suspend fun insertChunk(chunk: AudioChunkEntity): Long

    @Query("SELECT * FROM audio_chunks WHERE sessionId = :sessionId ORDER BY chunkIndex")
    suspend fun getChunks(sessionId: Long): List<AudioChunkEntity>

    @Query("SELECT * FROM audio_chunks WHERE sessionId = :sessionId ORDER BY chunkIndex")
    fun observeChunks(sessionId: Long): Flow<List<AudioChunkEntity>>

    @Insert
    suspend fun insertEvent(event: SoundEventEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvents(events: List<SoundEventEntity>)

    @Query("SELECT * FROM sound_events WHERE sessionId = :sessionId ORDER BY startMs, endMs")
    suspend fun getEvents(sessionId: Long): List<SoundEventEntity>

    @Query("SELECT * FROM sound_events WHERE sessionId = :sessionId ORDER BY startMs, endMs")
    fun observeEvents(sessionId: Long): Flow<List<SoundEventEntity>>

    @Query("DELETE FROM sound_events WHERE sessionId = :sessionId")
    suspend fun deleteEventsForSession(sessionId: Long)

    @Query("UPDATE sound_events SET userLabel = :label WHERE id = :eventId")
    suspend fun updateEventLabel(eventId: Long, label: SoundLabel?)

    @Transaction
    suspend fun replaceEvents(
        sessionId: Long,
        events: List<SoundEventEntity>,
        thresholdLevel: Int,
    ) {
        updateThreshold(sessionId, thresholdLevel)
        deleteEventsForSession(sessionId)
        insertEvents(events.map { it.copy(sessionId = sessionId) })
    }

    @Query("DELETE FROM sleep_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: Long)
}
