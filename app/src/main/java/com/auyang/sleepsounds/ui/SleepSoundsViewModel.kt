package com.auyang.sleepsounds.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.auyang.sleepsounds.SleepSoundsApplication
import com.auyang.sleepsounds.analysis.AnalysisWorker
import com.auyang.sleepsounds.audio.AmplitudeEnvelopeStore
import com.auyang.sleepsounds.audio.EventDetector
import com.auyang.sleepsounds.audio.LevelFrame
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepSessionEntity
import com.auyang.sleepsounds.data.SoundEventEntity
import com.auyang.sleepsounds.data.SoundLabel
import com.auyang.sleepsounds.playback.ClipExporter
import com.auyang.sleepsounds.playback.SessionPlayback
import com.auyang.sleepsounds.recording.RecorderUiState
import com.auyang.sleepsounds.recording.StartResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SleepUiState(
    val audioPermission: Boolean = false,
    val notificationPermission: Boolean = false,
    val recorder: RecorderUiState = RecorderUiState(),
    val sessions: List<SleepSessionEntity> = emptyList(),
    val selectedSession: SleepSessionEntity? = null,
    val chunks: List<AudioChunkEntity> = emptyList(),
    val events: List<SoundEventEntity> = emptyList(),
    val thresholdLevel: Int = 50,
    val previewEventCount: Int? = null,
    val previewLoading: Boolean = false,
    val auditionActive: Boolean = false,
    val message: String? = null,
)

class SleepSoundsViewModel(
    private val app: SleepSoundsApplication,
) : ViewModel() {
    private val repository = app.repository
    private val recorder = app.recorderController
    private val playback = SessionPlayback(app)
    private val exporter = ClipExporter()
    private val mutableState = MutableStateFlow(
        SleepUiState(recorder = recorder.currentState()),
    )
    val state: StateFlow<SleepUiState> = mutableState.asStateFlow()

    private var selectedSessionId: Long? = null
    private var detailJob: Job? = null
    private var previewJob: Job? = null
    private var auditionJob: Job? = null
    private var auditionRecorder: MediaRecorder? = null
    private var auditionPlayer: MediaPlayer? = null
    private var auditionFile: File? = null

    init {
        updatePermissions(app)
        viewModelScope.launch {
            repository.sessions.collect { sessions ->
                mutableState.update { it.copy(sessions = sessions) }
            }
        }
        viewModelScope.launch {
            recorder.state.collect { recorderState ->
                mutableState.update { it.copy(recorder = recorderState) }
            }
        }
    }

    fun updatePermissions(context: Context) {
        val audio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val notification = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        mutableState.update {
            it.copy(
                audioPermission = audio,
                notificationPermission = notification,
            )
        }
    }

    fun startRecording() {
        cancelAudition(preserveFile = false)
        viewModelScope.launch {
            val threshold = mutableState.value.thresholdLevel
            when (val result = recorder.start(threshold)) {
                is StartResult.Started -> Unit
                is StartResult.Blocked -> showMessage(result.message)
                StartResult.MissingPermission -> showMessage("请先允许录音权限")
                is StartResult.Failed -> showMessage(result.message)
            }
        }
    }

    fun stopRecording() {
        recorder.stopAndAnalyze()
        showMessage("正在结束录音并准备分析")
    }

    fun selectSession(sessionId: Long) {
        selectedSessionId = sessionId
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            combine(
                repository.observeSession(sessionId),
                repository.observeChunks(sessionId),
                repository.observeEvents(sessionId),
            ) { session, chunks, events ->
                Triple(session, chunks, events)
            }.collect { (session, chunks, events) ->
                mutableState.update {
                    val sessionChanged = it.selectedSession?.id != sessionId
                    it.copy(
                        selectedSession = session,
                        chunks = chunks,
                        events = events,
                        thresholdLevel = SessionSelectionPolicy.thresholdLevel(
                            currentSessionId = it.selectedSession?.id,
                            incomingSessionId = sessionId,
                            currentSliderLevel = it.thresholdLevel,
                            persistedThreshold = session?.thresholdLevel,
                        ),
                        previewEventCount = if (sessionChanged) {
                            null
                        } else {
                            it.previewEventCount
                        },
                    )
                }
                if (session != null && mutableState.value.previewEventCount == null) {
                    previewThreshold(session.thresholdLevel)
                }
            }
        }
    }

    fun setThresholdLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        mutableState.update {
            it.copy(thresholdLevel = clamped, previewLoading = true)
        }
        previewThreshold(clamped)
    }

    fun applyThresholdAndAnalyze() {
        val session = mutableState.value.selectedSession ?: return
        val level = mutableState.value.thresholdLevel
        viewModelScope.launch {
            repository.updateThreshold(session.id, level)
            AnalysisWorker.enqueue(app, session.id)
            showMessage("已按 ${ThresholdScale.toDbfs(level).toInt()} dBFS 重新分析")
        }
    }

    fun reanalyze() {
        val session = mutableState.value.selectedSession ?: return
        viewModelScope.launch {
            repository.updateThreshold(session.id, mutableState.value.thresholdLevel)
            AnalysisWorker.enqueue(app, session.id)
            showMessage("已开始重新分析")
        }
    }

    fun setEventLabel(eventId: Long, label: SoundLabel) {
        viewModelScope.launch {
            repository.setEventLabel(eventId, label)
        }
    }

    fun playFullRecording() {
        val session = mutableState.value.selectedSession ?: return
        selectSession(session.id)
        val chunks = mutableState.value.chunks
        val firstStart = chunks.minOfOrNull { it.startMs } ?: return
        playback.playFromSessionMs(chunks, firstStart)
    }

    fun playEvent(eventId: Long) {
        val event = mutableState.value.events.firstOrNull { it.id == eventId } ?: return
        playback.playEvent(
            mutableState.value.chunks,
            SoundEvent(event.startMs, event.endMs, event.peakDbfs),
        )
    }

    fun pausePlayback() {
        playback.pause()
    }

    fun exportEvent(eventId: Long, destination: Uri) {
        val session = mutableState.value.selectedSession ?: return
        val event = mutableState.value.events.firstOrNull { it.id == eventId } ?: return
        val chunks = mutableState.value.chunks
        viewModelScope.launch {
            val temporary = File(app.cacheDir, "event-${event.id}.m4a")
            try {
                withContext(Dispatchers.IO) {
                    exporter.export(
                        sessionDir = repository.sessionDirectory(session.id),
                        chunks = chunks,
                        event = SoundEvent(event.startMs, event.endMs, event.peakDbfs),
                        destinationFile = temporary,
                    )
                    app.contentResolver.openOutputStream(destination)?.use { output ->
                        temporary.inputStream().use { input -> input.copyTo(output) }
                    } ?: error("无法打开导出位置")
                }
                showMessage("片段已导出")
            } catch (error: Exception) {
                showMessage(error.message ?: "导出失败")
            } finally {
                temporary.delete()
            }
        }
    }

    fun deleteSelectedSession(onDeleted: () -> Unit) {
        val sessionId = mutableState.value.selectedSession?.id ?: return
        viewModelScope.launch {
            try {
                playback.pause()
                repository.deleteSession(sessionId)
                selectedSessionId = null
                detailJob?.cancel()
                mutableState.update {
                    it.copy(
                        selectedSession = null,
                        chunks = emptyList(),
                        events = emptyList(),
                        thresholdLevel = 50,
                        previewEventCount = null,
                    )
                }
                onDeleted()
            } catch (error: Exception) {
                showMessage(error.message ?: "删除会话失败")
            }
        }
    }

    fun startOrFinishAudition() {
        if (mutableState.value.auditionActive) {
            finishAudition(playBack = true)
        } else {
            startAudition()
        }
    }

    fun cancelAuditionForNavigation() {
        cancelAudition(preserveFile = false)
    }

    fun clearMessage() {
        mutableState.update { it.copy(message = null) }
    }

    override fun onCleared() {
        auditionJob?.cancel()
        auditionRecorder?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        auditionPlayer?.release()
        auditionFile?.delete()
        playback.release()
        super.onCleared()
    }

    private fun previewThreshold(level: Int) {
        val session = mutableState.value.selectedSession ?: return
        val chunks = mutableState.value.chunks
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(200)
            val count = withContext(Dispatchers.Default) {
                runCatching {
                    val frames = ArrayList<LevelFrame>()
                    chunks.forEach { chunk ->
                        frames.addAll(
                            AmplitudeEnvelopeStore.read(
                                repository.sessionDirectory(session.id),
                                chunk.chunkIndex,
                            ),
                        )
                    }
                    EventDetector()
                        .detect(frames, ThresholdScale.toDbfs(level))
                        .size
                }.getOrNull()
            }
            mutableState.update {
                it.copy(previewEventCount = count, previewLoading = false)
            }
        }
    }

    private fun startAudition() {
        if (!mutableState.value.audioPermission) {
            showMessage("请先允许录音权限")
            return
        }
        auditionFile?.delete()
        val file = File(app.cacheDir, "audition.m4a")
        try {
            val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(app)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mediaRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(48_000)
                setAudioChannels(1)
                setOutputFile(file.absolutePath)
                prepare()
                start()
            }
            auditionRecorder = mediaRecorder
            auditionFile = file
            mutableState.update { it.copy(auditionActive = true) }
            auditionJob = viewModelScope.launch {
                delay(15_000)
                finishAudition(playBack = true)
            }
        } catch (error: Exception) {
            auditionRecorder?.release()
            auditionRecorder = null
            file.delete()
            showMessage("环境试听启动失败：${error.message}")
        }
    }

    private fun finishAudition(playBack: Boolean) {
        auditionJob?.cancel()
        auditionJob = null
        val file = auditionFile
        val recorder = auditionRecorder
        auditionRecorder = null
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        mutableState.update { it.copy(auditionActive = false) }
        if (!playBack || file == null || !file.isFile || file.length() == 0L) {
            file?.delete()
            return
        }
        auditionPlayer?.release()
        auditionPlayer = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            setOnCompletionListener {
                it.release()
                file.delete()
            }
            prepare()
            start()
        }
    }

    private fun cancelAudition(preserveFile: Boolean = false) {
        auditionJob?.cancel()
        auditionJob = null
        runCatching { auditionRecorder?.stop() }
        runCatching { auditionRecorder?.release() }
        auditionRecorder = null
        auditionPlayer?.release()
        auditionPlayer = null
        if (!preserveFile) auditionFile?.delete()
        auditionFile = null
        mutableState.update { it.copy(auditionActive = false) }
    }

    private fun showMessage(message: String) {
        mutableState.update { it.copy(message = message) }
    }

    companion object {
        fun factory(app: SleepSoundsApplication): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SleepSoundsViewModel(app) }
            }
    }
}
