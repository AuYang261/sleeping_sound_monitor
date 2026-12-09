package com.auyang.sleepsounds.analysis

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.auyang.sleepsounds.SleepSoundsApplication
import com.auyang.sleepsounds.audio.AmplitudeEnvelopeStore
import com.auyang.sleepsounds.audio.AudioLevelDecoder
import com.auyang.sleepsounds.audio.DetectionConfig
import com.auyang.sleepsounds.audio.EventDetector
import com.auyang.sleepsounds.audio.LevelFrame
import com.auyang.sleepsounds.audio.PcmLevelSource
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.audio.WaveformEnvelopeSmoother
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepRepository
import java.io.File
import kotlinx.coroutines.CancellationException

class AnalysisWorker(
    appContext: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val sessionId = inputData.getLong(KEY_SESSION_ID, -1)
        if (sessionId <= 0) return Result.failure()
        val app = applicationContext as SleepSoundsApplication
        val repository = app.repository

        return try {
            analyze(
                repository = repository,
                decoder = AudioLevelDecoder(),
                sessionId = sessionId,
            )
            Result.success()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            repository.updateSessionState(
                sessionId = sessionId,
                state = SessionState.FAILED,
            )
            repository.updateAnalysisError(
                sessionId,
                "分析失败：${error.message.orEmpty()}",
            )
            Result.failure(workDataOf(KEY_ERROR to error.message.orEmpty()))
        }
    }

    private suspend fun analyze(
        repository: SleepRepository,
        decoder: PcmLevelSource,
        sessionId: Long,
    ) {
        repository.updateAnalysisError(sessionId, null)
        repository.updateSessionState(sessionId, SessionState.ANALYZING)
        setProgress(
            workDataOf(
                KEY_SESSION_ID to sessionId,
                KEY_PERCENT to 0,
            ),
        )
        val session = repository.getSession(sessionId)
            ?: error("录音会话不存在")
        val chunks = repository.getChunks(sessionId)
        if (chunks.isEmpty()) error("录音会话没有可分析的音频")

        val sessionDir = repository.sessionDirectory(sessionId)
        val frames = ArrayList<LevelFrame>()
        chunks.forEachIndexed { position, chunk ->
            val source = File(repository.fullAudioDirectory(sessionId), chunk.fileName)
            if (!source.isFile) error("音频分块缺失：${chunk.fileName}")
            val chunkFrames = try {
                AmplitudeEnvelopeStore.read(sessionDir, chunk.chunkIndex)
            } catch (_: Exception) {
                decoder.decode(source, chunk.startMs).toList().also { decoded ->
                    if (decoded.isEmpty()) error("无法从 ${chunk.fileName} 读取音量")
                    AmplitudeEnvelopeStore.write(sessionDir, chunk.chunkIndex, decoded)
                }
            }
            frames.addAll(chunkFrames)
            val progress = AnalysisProgress.percent(
                completedChunks = position + 1,
                totalChunks = chunks.size,
            )
            setProgress(
                workDataOf(
                    KEY_SESSION_ID to sessionId,
                    KEY_CHUNK to position + 1,
                    KEY_TOTAL_CHUNKS to chunks.size,
                    KEY_PERCENT to progress,
                ),
            )
        }

        val thresholdDbfs = ThresholdScale.toDbfs(session.thresholdLevel)
        val events = EventDetector(
            DetectionConfig(
                onsetFrames = 1,
                mergeGapMs = session.continuousSoundGapMs,
            ),
        ).detect(WaveformEnvelopeSmoother.smooth(frames), thresholdDbfs)
        repository.replaceEvents(
            sessionId = sessionId,
            events = events,
            thresholdLevel = session.thresholdLevel,
            analysisVersion = (System.currentTimeMillis() / 1_000L).toInt(),
        )
        repository.updateAnalysisError(sessionId, null)
        setProgress(
            workDataOf(
                KEY_SESSION_ID to sessionId,
                KEY_PERCENT to 100,
            ),
        )
        repository.updateSessionState(sessionId, SessionState.READY)
    }

    companion object {
        const val REANALYZE = "com.auyang.sleepsounds.action.REANALYZE"

        private const val KEY_SESSION_ID = "sessionId"
        private const val KEY_CHUNK = "chunk"
        private const val KEY_TOTAL_CHUNKS = "totalChunks"
        private const val KEY_PERCENT = "percent"
        private const val KEY_ERROR = "error"

        fun uniqueWorkName(sessionId: Long): String = "sleep-analysis-$sessionId"

        fun sessionId(workInfo: WorkInfo): Long? =
            workInfo.progress.getLong(KEY_SESSION_ID, -1).takeIf { it > 0 }

        fun progressPercent(workInfo: WorkInfo): Int? =
            workInfo.progress.getInt(KEY_PERCENT, -1).takeIf { it in 0..100 }

        fun enqueue(context: Context, sessionId: Long) {
            val request = OneTimeWorkRequestBuilder<AnalysisWorker>()
                .setInputData(workDataOf(KEY_SESSION_ID to sessionId))
                .addTag(REANALYZE)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueWorkName(sessionId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
