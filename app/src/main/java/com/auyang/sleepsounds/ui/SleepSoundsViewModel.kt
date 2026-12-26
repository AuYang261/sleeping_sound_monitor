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
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.auyang.sleepsounds.SleepSoundsApplication
import com.auyang.sleepsounds.analysis.AnalysisWorker
import com.auyang.sleepsounds.audio.AmplitudeEnvelopeStore
import com.auyang.sleepsounds.audio.DetectionConfig
import com.auyang.sleepsounds.audio.EventDetector
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.audio.WaveformEnvelopeSmoother
import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.RecordingTagEntity
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepSessionEntity
import com.auyang.sleepsounds.data.SoundEventEntity
import com.auyang.sleepsounds.data.SoundLabel
import com.auyang.sleepsounds.playback.ClipExporter
import com.auyang.sleepsounds.playback.SessionExportWriter
import com.auyang.sleepsounds.playback.SessionPlayback
import com.auyang.sleepsounds.recording.RecorderUiState
import com.auyang.sleepsounds.recording.StartResult
import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformLoader
import com.auyang.sleepsounds.sleep.StageSpan
import com.auyang.sleepsounds.sleep.relativeTo
import java.io.File
import java.time.Instant
import kotlinx.coroutines.CancellationException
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
    val sleepRecords: List<StageSpan> = emptyList(),
    val stages: List<StageSpan> = emptyList(),
    val showStages: Boolean = true,
    val audioPermission: Boolean = false,
    val notificationPermission: Boolean = false,
    val recorder: RecorderUiState = RecorderUiState(),
    val sessions: List<SleepSessionEntity> = emptyList(),
    val selectedSession: SleepSessionEntity? = null,
    val tags: List<RecordingTagEntity> = emptyList(),
    val taggedSessionIds: Set<Long> = emptySet(),
    val onlyTaggedSessions: Boolean = false,
    val chunks: List<AudioChunkEntity> = emptyList(),
    val events: List<SoundEventEntity> = emptyList(),
    val thresholdLevel: Int = 50,
    val continuousSoundGapMs: Long = 5_000,
    val settingsDirty: Boolean = false,
    val waveform: WaveformData? = null,
    val waveformLoading: Boolean = false,
    val previewEvents: List<SoundEvent> = emptyList(),
    val previewEventCount: Int? = null,
    val previewLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val playheadMs: Long? = null,
    val playbackSpeed: Float = 1f,
    val analysisProgressBySession: Map<Long, Int> = emptyMap(),
    val auditionActive: Boolean = false,
    val exportPreparing: Boolean = false,
    val exportReady: Boolean = false,
    val exportSaving: Boolean = false,
    val message: String? = null,
)

private data class PreparedSessionExport(
    val sessionId: Long,
    val file: File,
)

class SleepSoundsViewModel(
    private val app: SleepSoundsApplication,
) : ViewModel() {
    private val repository = app.repository
    private val recorder = app.recorderController
    private val playback = SessionPlayback(
        context = app,
        playbackStateCallback = { playing ->
            mutableState.update { it.copy(isPlaying = playing) }
        },
        progressCallback = { sessionMs ->
            mutableState.update { it.copy(playheadMs = sessionMs) }
        },
    )
    private val exporter = ClipExporter()
    private val sessionExportWriter = SessionExportWriter(app)
    private val mutableState = MutableStateFlow(
        SleepUiState(recorder = recorder.currentState()),
    )
    val state: StateFlow<SleepUiState> = mutableState.asStateFlow()

    private var selectedSessionId: Long? = null
    private var detailJob: Job? = null
    private var waveformLoadJob: Job? = null
    private var waveformSessionId: Long? = null
    private var previewJob: Job? = null
    private var settingsPersistJob: Job? = null
    private var auditionJob: Job? = null
    private var auditionRecorder: MediaRecorder? = null
    private var auditionPlayer: MediaPlayer? = null
    private var auditionFile: File? = null
    private var sessionExportJob: Job? = null
    private var preparedExport: PreparedSessionExport? = null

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
        viewModelScope.launch {
            repository.observeTaggedSessionIds().collect { ids ->
                mutableState.update { it.copy(taggedSessionIds = ids.toSet()) }
            }
        }
        viewModelScope.launch {
            WorkManager.getInstance(app)
                .getWorkInfosByTagFlow(AnalysisWorker.REANALYZE)
                .collect { workInfos ->
                    val activeProgress = workInfos
                        .filter { info ->
                            info.state == WorkInfo.State.ENQUEUED ||
                                info.state == WorkInfo.State.RUNNING
                        }
                        .mapNotNull { info ->
                            AnalysisWorker.sessionId(info)?.let { id ->
                                id to (AnalysisWorker.progressPercent(info) ?: 0)
                            }
                        }
                        .groupBy({ it.first }, { it.second })
                        .mapValues { (_, values) -> values.maxOrNull() ?: 0 }
                    mutableState.update {
                        it.copy(analysisProgressBySession = activeProgress)
                    }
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
        if (preparedExport?.sessionId != sessionId) cancelPreparedSessionExport()
        selectedSessionId = sessionId
        detailJob?.cancel()
        detailJob = viewModelScope.launch {
            combine(
                repository.observeSession(sessionId),
                repository.observeChunks(sessionId),
                repository.observeEvents(sessionId),
            ) { session, chunks, events -> Triple(session, chunks, events) }
                .combine(repository.observeStages(sessionId)) { detail, records -> detail to records }
                .combine(repository.observeTags(sessionId)) { stageDetail, tags ->
                    Triple(stageDetail.first, stageDetail.second, tags)
                }
                .collect { (detail, records, tags) ->
                val (session, chunks, events) = detail
                val sessionChanged = mutableState.value.selectedSession?.id != sessionId
                if (sessionChanged) {
                    playback.clear()
                    waveformLoadJob?.cancel()
                    settingsPersistJob?.cancel()
                    waveformSessionId = null
                }
                mutableState.update {
                    val chunksChanged = it.chunks != chunks
                    val threshold = SessionSelectionPolicy.thresholdLevel(
                        currentSessionId = it.selectedSession?.id,
                        incomingSessionId = sessionId,
                        currentSliderLevel = it.thresholdLevel,
                        persistedThreshold = session?.thresholdLevel,
                    )
                    val continuousGap = SessionSelectionPolicy.continuousSoundGapMs(
                        currentSessionId = it.selectedSession?.id,
                        incomingSessionId = sessionId,
                        currentGapMs = it.continuousSoundGapMs,
                        persistedGapMs = session?.continuousSoundGapMs,
                    )
                    it.copy(
                        selectedSession = session,
                        tags = tags,
                        sleepRecords = records,
                        stages = if (session == null) emptyList() else
                            records.relativeTo(session.startedAtEpochMs, session.totalDurationMs),
                        showStages = sessionChanged || it.showStages,
                        chunks = chunks,
                        events = events,
                        waveform = if (sessionChanged) null else it.waveform,
                        waveformLoading = if (sessionChanged) false else it.waveformLoading,
                        previewEvents = if (sessionChanged) emptyList() else it.previewEvents,
                        playheadMs = if (sessionChanged) null else it.playheadMs,
                        thresholdLevel = threshold,
                        continuousSoundGapMs = continuousGap,
                        settingsDirty = isSettingsDirty(threshold, continuousGap, session),
                        previewEventCount = if (sessionChanged || chunksChanged) {
                            null
                        } else {
                            it.previewEventCount
                        },
                    )
                }
                if (session != null && mutableState.value.previewEventCount == null) {
                    previewDetection(
                        thresholdLevel = mutableState.value.thresholdLevel,
                        continuousSoundGapMs = mutableState.value.continuousSoundGapMs,
                    )
                }
                if (
                    session?.state == SessionState.READY &&
                    chunks.isNotEmpty() &&
                    waveformSessionId != sessionId &&
                    waveformLoadJob?.isActive != true
                ) {
                    loadWaveform(sessionId, chunks)
                }
            }
        }
    }

    fun setThresholdLevel(level: Int) {
        val clamped = level.coerceIn(0, 100)
        playback.clear()
        mutableState.update {
            it.copy(
                thresholdLevel = clamped,
                settingsDirty = isSettingsDirty(
                    threshold = clamped,
                    gapMs = it.continuousSoundGapMs,
                    session = it.selectedSession,
                ),
                previewLoading = true,
            )
        }
        previewDetection(
            thresholdLevel = clamped,
            continuousSoundGapMs = mutableState.value.continuousSoundGapMs,
        )
        scheduleDetectionSettingsSave()
    }

    fun setContinuousSoundGapMs(gapMs: Long) {
        val clamped = (((gapMs + 50L) / 100L) * 100L).coerceIn(0, 30_000)
        playback.clear()
        mutableState.update {
            it.copy(
                continuousSoundGapMs = clamped,
                settingsDirty = isSettingsDirty(
                    threshold = it.thresholdLevel,
                    gapMs = clamped,
                    session = it.selectedSession,
                ),
                previewLoading = true,
            )
        }
        previewDetection(
            thresholdLevel = mutableState.value.thresholdLevel,
            continuousSoundGapMs = clamped,
        )
        scheduleDetectionSettingsSave()
    }

    private fun persistDetectionSettingsAndAnalyze() {
        val session = mutableState.value.selectedSession ?: return
        val level = mutableState.value.thresholdLevel
        val gapMs = mutableState.value.continuousSoundGapMs
        viewModelScope.launch {
            repository.updateDetectionSettings(session.id, level, gapMs)
            AnalysisWorker.enqueue(app, session.id)
        }
    }

    fun setEventLabel(eventId: Long, label: SoundLabel) {
        viewModelScope.launch {
            repository.setEventLabel(eventId, label)
        }
    }

    fun toggleStages() {
        mutableState.update { it.copy(showStages = !it.showStages) }
    }

    fun saveStages(sessionId: Long, spans: List<StageSpan>, replace: Long?) {
        viewModelScope.launch {
            try {
                repository.saveStages(sessionId, spans, replace)
                mutableState.update { it.copy(showStages = true) }
                showMessage("已保存分期，时间重叠的录音会自动匹配")
            } catch (e: Exception) {
                showMessage("保存失败，请检查睡眠日期和录音时段是否重叠")
            }
        }
    }

    fun removeStages(recordMs: Long) {
        viewModelScope.launch {
            try {
                repository.removeStages(recordMs)
            } catch (e: Exception) {
                showMessage("未能移除睡眠分期")
            }
        }
    }

    fun addTagAtPlayhead(rawName: String?) {
        val state = mutableState.value
        val session = state.selectedSession ?: return
        val timeMs = state.playheadMs ?: run {
            showMessage("请先播放或拖动播放头到要标记的位置")
            return
        }
        val name = TagNaming.clean(rawName)
            ?: TagNaming.nextDefault(state.tags.map { it.name })
        viewModelScope.launch {
            try {
                repository.addTag(
                    sessionId = session.id,
                    timeMs = timeMs,
                    name = name,
                    createdAtEpochMs = Instant.now().toEpochMilli(),
                )
                showMessage("已添加标签：$name")
            } catch (_: Exception) {
                showMessage("标签保存失败")
            }
        }
    }

    fun renameTag(tagId: Long, rawName: String?) {
        val name = TagNaming.clean(rawName) ?: return
        viewModelScope.launch {
            runCatching { repository.renameTag(tagId, name) }
                .onFailure { showMessage("标签改名失败") }
        }
    }

    fun deleteTag(tagId: Long) {
        val tagName = mutableState.value.tags.firstOrNull { it.id == tagId }?.name
        viewModelScope.launch {
            runCatching { repository.deleteTag(tagId) }
                .onSuccess {
                    if (tagName != null) showMessage("已删除标签：$tagName")
                }
                .onFailure { showMessage("标签删除失败") }
        }
    }

    fun jumpToTag(timeMs: Long) {
        seekPlayhead(timeMs)
    }

    fun toggleTaggedFilter() {
        mutableState.update { it.copy(onlyTaggedSessions = !it.onlyTaggedSessions) }
    }

    fun prepareSelectedSessionExport() {
        val state = mutableState.value
        if (sessionExportJob?.isActive == true || preparedExport != null) {
            showMessage("正在导出，请稍候")
            return
        }
        val session = state.selectedSession ?: return
        if (state.chunks.isEmpty()) {
            showMessage("录音没有可导出的音频")
            return
        }
        val chunks = state.chunks
        sessionExportJob = viewModelScope.launch {
            mutableState.update {
                it.copy(exportPreparing = true, exportReady = false, exportSaving = false)
            }
            try {
                val file = sessionExportWriter.prepare(
                    sessionDir = repository.sessionDirectory(session.id),
                    chunks = chunks,
                )
                preparedExport = PreparedSessionExport(session.id, file)
                mutableState.update { it.copy(exportPreparing = false, exportReady = true) }
            } catch (error: CancellationException) {
                mutableState.update { it.copy(exportPreparing = false, exportReady = false) }
                throw error
            } catch (error: Exception) {
                mutableState.update { it.copy(exportPreparing = false, exportReady = false) }
                showMessage(error.message ?: "导出录音失败")
            }
        }
    }

    fun consumeExportReady() {
        mutableState.update { it.copy(exportReady = false) }
    }

    fun savePreparedSessionExport(destinationUri: Uri) {
        val prepared = preparedExport ?: run {
            showMessage("导出准备已失效，请重试")
            return
        }
        if (sessionExportJob?.isActive == true) {
            showMessage("正在导出，请稍候")
            return
        }
        sessionExportJob = viewModelScope.launch {
            mutableState.update { it.copy(exportSaving = true) }
            try {
                sessionExportWriter.save(prepared.file, destinationUri)
                showMessage("已导出录音")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showMessage(error.message ?: "导出录音失败")
            } finally {
                prepared.file.delete()
                if (preparedExport === prepared) preparedExport = null
                mutableState.update {
                    it.copy(exportPreparing = false, exportReady = false, exportSaving = false)
                }
            }
        }
    }

    fun cancelPreparedSessionExport() {
        sessionExportJob?.cancel()
        preparedExport?.file?.delete()
        preparedExport = null
        mutableState.update {
            it.copy(exportPreparing = false, exportReady = false, exportSaving = false)
        }
    }

    fun togglePlayback() {
        val state = mutableState.value
        if (state.isPlaying) {
            pausePlayback()
            return
        }
        if (state.previewLoading) {
            showMessage("正在更新有声片段，请稍候")
            return
        }
        if (playback.resume()) return
        val events = if (state.previewEventCount != null || state.settingsDirty) {
            state.previewEvents
        } else {
            state.events.map { event ->
                SoundEvent(event.startMs, event.endMs, event.peakDbfs)
            }
        }
        if (events.isEmpty()) {
            showMessage("当前检测参数下没有可播放的有声片段")
            return
        }
        if (playback.playEvents(state.chunks, events) > 0) {
            state.playheadMs?.let(playback::seekToSessionTime)
        }
    }

    fun pausePlayback() {
        if (!mutableState.value.isPlaying) return
        playback.pause()
        mutableState.update { it.copy(isPlaying = false) }
    }

    fun seekPlayhead(sessionTimeMs: Long) {
        val duration = mutableState.value.selectedSession?.totalDurationMs ?: return
        val clamped = sessionTimeMs.coerceIn(0, duration)
        mutableState.update { it.copy(playheadMs = clamped) }
        playback.seekToSessionTime(clamped)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = playback.setPlaybackSpeed(speed)
        mutableState.update { it.copy(playbackSpeed = clamped) }
    }

    fun playEvent(eventId: Long) {
        val event = mutableState.value.events.firstOrNull { it.id == eventId } ?: return
        playback.playEvent(
            mutableState.value.chunks,
            SoundEvent(event.startMs, event.endMs, event.peakDbfs),
        )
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
                playback.clear()
                settingsPersistJob?.cancel()
                repository.deleteSession(sessionId)
                selectedSessionId = null
                detailJob?.cancel()
                mutableState.update {
                    it.copy(
                        selectedSession = null,
                        chunks = emptyList(),
                        events = emptyList(),
                        thresholdLevel = 50,
                        continuousSoundGapMs = 5_000,
                        settingsDirty = false,
                        waveform = null,
                        waveformLoading = false,
                        previewEvents = emptyList(),
                        previewEventCount = null,
                        isPlaying = false,
                        playheadMs = null,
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
        sessionExportJob?.cancel()
        preparedExport?.file?.delete()
        playback.release()
        super.onCleared()
    }

    private fun previewDetection(thresholdLevel: Int, continuousSoundGapMs: Long) {
        val session = mutableState.value.selectedSession ?: return
        val chunks = mutableState.value.chunks
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(200)
            val count = withContext(Dispatchers.Default) {
                runCatching {
                    val detector = EventDetector(
                        DetectionConfig(
                            onsetFrames = 1,
                            mergeGapMs = continuousSoundGapMs,
                        ),
                    )
                    val thresholdDbfs = ThresholdScale.toDbfs(thresholdLevel)
                    mutableState.value.waveform
                        ?.takeIf { waveformSessionId == session.id }
                        ?.let { waveform ->
                            detector.detect(
                                timesMs = waveform.timesMs,
                                levelsDbfs = waveform.smoothedLevelsDbfs,
                                thresholdDbfs = thresholdDbfs,
                            )
                        }
                        ?: run {
                            val frames = buildList {
                                chunks.forEach { chunk ->
                                    addAll(
                                        AmplitudeEnvelopeStore.read(
                                            repository.sessionDirectory(session.id),
                                            chunk.chunkIndex,
                                        ),
                                    )
                                }
                            }
                            detector.detect(
                                WaveformEnvelopeSmoother.smooth(frames),
                                thresholdDbfs,
                            )
                        }
                }.getOrNull()
            }
            mutableState.update {
                it.copy(
                    previewEvents = count.orEmpty(),
                    previewEventCount = count?.size,
                    previewLoading = false,
                )
            }
        }
    }

    private fun loadWaveform(sessionId: Long, chunks: List<AudioChunkEntity>) {
        waveformLoadJob?.cancel()
        waveformLoadJob = viewModelScope.launch {
            mutableState.update {
                if (it.selectedSession?.id == sessionId) {
                    it.copy(waveformLoading = true)
                } else {
                    it
                }
            }
            try {
                val waveform = WaveformLoader().load(
                    sessionDir = repository.sessionDirectory(sessionId),
                    chunks = chunks,
                )
                if (selectedSessionId != sessionId) return@launch
                waveformSessionId = sessionId
                mutableState.update {
                    it.copy(
                        waveform = waveform,
                        waveformLoading = false,
                        previewEventCount = null,
                    )
                }
                previewDetection(
                    thresholdLevel = mutableState.value.thresholdLevel,
                    continuousSoundGapMs = mutableState.value.continuousSoundGapMs,
                )
            } catch (error: Exception) {
                if (selectedSessionId == sessionId) {
                    mutableState.update {
                        it.copy(waveformLoading = false)
                    }
                    showMessage("波形读取失败：${error.message}")
                }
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

    private fun scheduleDetectionSettingsSave() {
        val session = mutableState.value.selectedSession ?: return
        settingsPersistJob?.cancel()
        settingsPersistJob = viewModelScope.launch {
            delay(600)
            if (selectedSessionId == session.id) {
                persistDetectionSettingsAndAnalyze()
            }
        }
    }

    private fun isSettingsDirty(
        threshold: Int,
        gapMs: Long,
        session: SleepSessionEntity?,
    ): Boolean = session != null &&
        (
            threshold != session.thresholdLevel ||
                gapMs != session.continuousSoundGapMs
            )

    companion object {
        fun factory(app: SleepSoundsApplication): ViewModelProvider.Factory =
            viewModelFactory {
                initializer { SleepSoundsViewModel(app) }
            }
    }
}
