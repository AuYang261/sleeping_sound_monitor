package com.auyang.sleepsounds.data

import android.content.Context
import com.auyang.sleepsounds.audio.SoundEvent
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import com.auyang.sleepsounds.sleep.StageSpan

data class RestoredSession(
    val session: SleepSessionEntity?,
    val chunks: List<AudioChunkEntity>,
)

class SleepRepository(
    private val context: Context,
    private val dao: SleepDao,
) {
    val sessions: Flow<List<SleepSessionEntity>> = dao.observeSessions()

    fun observeStages(sessionId: Long) = dao.observeStages(sessionId)

    fun observeTags(sessionId: Long) = dao.observeTags(sessionId)

    fun observeTaggedSessionIds() = dao.observeTaggedSessionIds()

    suspend fun addTag(sessionId: Long, timeMs: Long, name: String, createdAtEpochMs: Long): Long =
        dao.insertTag(
            RecordingTagEntity(
                sessionId = sessionId,
                timeMs = timeMs,
                name = name,
                createdAtEpochMs = createdAtEpochMs,
            ),
        )

    suspend fun renameTag(tagId: Long, name: String) = dao.renameTag(tagId, name)

    suspend fun deleteTag(tagId: Long) = dao.deleteTag(tagId)

    suspend fun saveStages(sessionId: Long, spans: List<StageSpan>, replace: Long?) =
        dao.saveStages(sessionId, spans, replace)

    suspend fun removeStages(recordMs: Long) = dao.removeStages(recordMs)

    fun observeChunks(sessionId: Long): Flow<List<AudioChunkEntity>> =
        dao.observeChunks(sessionId)

    fun observeSession(sessionId: Long): Flow<SleepSessionEntity?> =
        dao.observeSession(sessionId)

    fun observeEvents(sessionId: Long): Flow<List<SoundEventEntity>> =
        dao.observeEvents(sessionId)

    suspend fun createSession(
        startedAtEpochMs: Long,
        thresholdLevel: Int,
    ): Long {
        val sessionId = dao.insertSession(
            SleepSessionEntity(
                startedAtEpochMs = startedAtEpochMs,
                state = SessionState.RECORDING,
                thresholdLevel = thresholdLevel,
            ),
        )
        sessionDirectory(sessionId).mkdirs()
        return sessionId
    }

    suspend fun resumeLatestRecording(): RestoredSession {
        val session = dao.getLatestSessionInState(SessionState.RECORDING)
            ?: return RestoredSession(null, emptyList())
        val chunks = dao.getChunks(session.id).filter { chunk ->
            File(fullAudioDirectory(session.id), chunk.fileName).isFile
        }
        val repairedDuration = chunks.maxOfOrNull { it.startMs + it.durationMs } ?: 0
        dao.updateSessionProgress(
            sessionId = session.id,
            state = SessionState.RECORDING,
            stoppedAtEpochMs = session.stoppedAtEpochMs,
            totalDurationMs = repairedDuration,
            gapSummary = session.gapSummary,
        )
        return RestoredSession(
            session = dao.getSession(session.id),
            chunks = chunks,
        )
    }

    suspend fun appendChunk(
        sessionId: Long,
        chunkIndex: Int,
        fileName: String,
        startMs: Long,
        durationMs: Long,
    ): Long {
        val id = dao.insertChunk(
            AudioChunkEntity(
                sessionId = sessionId,
                chunkIndex = chunkIndex,
                fileName = fileName,
                startMs = startMs,
                durationMs = durationMs,
            ),
        )
        dao.updateSessionProgress(
            sessionId = sessionId,
            state = SessionState.RECORDING,
            stoppedAtEpochMs = null,
            totalDurationMs = startMs + durationMs,
            gapSummary = dao.getSession(sessionId)?.gapSummary.orEmpty(),
        )
        return id
    }

    suspend fun stopSession(
        sessionId: Long,
        stoppedAtEpochMs: Long,
        state: SessionState = SessionState.RECORDED,
        gapSummary: String = "",
    ) {
        val chunks = dao.getChunks(sessionId)
        val durationMs = chunks.maxOfOrNull { it.startMs + it.durationMs } ?: 0
        dao.updateSessionProgress(
            sessionId = sessionId,
            state = state,
            stoppedAtEpochMs = stoppedAtEpochMs,
            totalDurationMs = durationMs,
            gapSummary = gapSummary,
        )
    }

    suspend fun updateSessionState(sessionId: Long, state: SessionState, gapSummary: String = "") {
        val session = dao.getSession(sessionId) ?: return
        dao.updateSessionProgress(
            sessionId = sessionId,
            state = state,
            stoppedAtEpochMs = session.stoppedAtEpochMs,
            totalDurationMs = session.totalDurationMs,
            gapSummary = gapSummary.ifBlank { session.gapSummary },
        )
    }

    suspend fun replaceEvents(
        sessionId: Long,
        events: List<SoundEvent>,
        thresholdLevel: Int,
        analysisVersion: Int = 1,
    ) {
        dao.replaceEvents(
            sessionId = sessionId,
            events = events.map { event ->
                SoundEventEntity(
                    sessionId = sessionId,
                    startMs = event.startMs,
                    endMs = event.endMs,
                    peakDbfs = event.peakDbfs,
                    analysisVersion = analysisVersion,
                )
            },
            thresholdLevel = thresholdLevel,
        )
    }

    suspend fun updateDetectionSettings(
        sessionId: Long,
        thresholdLevel: Int,
        continuousSoundGapMs: Long,
    ) {
        dao.updateDetectionSettings(
            sessionId = sessionId,
            thresholdLevel = thresholdLevel,
            continuousSoundGapMs = continuousSoundGapMs,
        )
    }

    suspend fun updateAnalysisError(sessionId: Long, message: String?) {
        dao.updateAnalysisError(sessionId, message)
    }

    suspend fun setEventLabel(eventId: Long, label: SoundLabel?) {
        dao.updateEventLabel(eventId, label)
    }

    suspend fun getSession(sessionId: Long): SleepSessionEntity? = dao.getSession(sessionId)

    suspend fun getChunks(sessionId: Long): List<AudioChunkEntity> = dao.getChunks(sessionId)

    suspend fun getEvents(sessionId: Long): List<SoundEventEntity> = dao.getEvents(sessionId)

    suspend fun deleteSession(sessionId: Long) {
        val directory = sessionDirectory(sessionId)
        if (directory.exists() && !directory.deleteRecursively()) {
            throw IOException("无法删除录音文件，请稍后重试")
        }
        dao.deleteWithStages(sessionId)
    }

    fun sessionDirectory(sessionId: Long): File =
        File(File(context.filesDir, "sleep_sessions"), sessionId.toString())

    fun fullAudioDirectory(sessionId: Long): File =
        File(sessionDirectory(sessionId), "full").apply { mkdirs() }
}
