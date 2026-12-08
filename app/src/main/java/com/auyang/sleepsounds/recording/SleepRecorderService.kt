package com.auyang.sleepsounds.recording

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.auyang.sleepsounds.MainActivity
import com.auyang.sleepsounds.SleepSoundsApplication
import com.auyang.sleepsounds.analysis.AnalysisWorker
import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepRepository
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SleepRecorderService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recorderMutex = Mutex()
    private val stopping = AtomicBoolean(false)
    private val startInProgress = AtomicBoolean(false)

    private lateinit var repository: SleepRepository
    private lateinit var controller: RecorderController
    private lateinit var audioManager: AudioManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var audioFocusRequest: AudioFocusRequest? = null

    private var sessionId: Long? = null
    private var sessionStartedAtEpochMs = 0L
    private var chunkIndex = 0
    private var chunkStartMs = 0L
    private var chunkStartedAtElapsed = 0L
    private var thresholdLevel = 50
    private var recorder: MediaRecorder? = null
    private var currentChunkFile: File? = null
    private var tickerJob: Job? = null
    private val gaps = mutableListOf<String>()

    override fun onCreate() {
        super.onCreate()
        val app = application as SleepSoundsApplication
        repository = app.repository
        controller = app.recorderController
        audioManager = getSystemService(AudioManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "$packageName:sleep-recording",
        )
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { stopRecording("用户停止") }
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (
                    ContextCompat.checkSelfPermission(
                        this,
                        Manifest.permission.RECORD_AUDIO,
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    controller.update {
                        it.copy(message = "没有录音权限", isRecording = false)
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }
                thresholdLevel = intent?.getIntExtra(EXTRA_THRESHOLD_LEVEL, 50) ?: 50
                enterForeground("准备录音")
                serviceScope.launch { startOrRecoverRecording() }
                return START_STICKY
            }
            else -> return START_STICKY
        }
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        stopAudioFocus()
        releaseWakeLock()
        runCatching {
            recorder?.release()
            recorder = null
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private suspend fun startOrRecoverRecording() {
        if (recorder != null || !startInProgress.compareAndSet(false, true)) return
        try {
            if (stopping.get()) return
            val restored = repository.resumeLatestRecording()
            val session = restored.session ?: run {
                val newSessionId = repository.createSession(
                    startedAtEpochMs = Instant.now().toEpochMilli(),
                    thresholdLevel = thresholdLevel,
                )
                return@run repository.getSession(newSessionId)!!
            }

            sessionId = session.id
            sessionStartedAtEpochMs = session.startedAtEpochMs
            thresholdLevel = session.thresholdLevel
            val lastChunk = restored.chunks.maxByOrNull { it.chunkIndex }
            chunkIndex = (lastChunk?.chunkIndex ?: -1) + 1
            chunkStartMs = lastChunk?.let { it.startMs + it.durationMs } ?: 0L

            // Audio focus can be temporarily unavailable during alarms while
            // microphone recording remains usable.
            requestAudioFocus()
            acquireWakeLock()
            startChunk()
            startTicker()
        } finally {
            startInProgress.set(false)
        }
    }

    private fun startChunk() {
        if (stopping.get()) return
        val activeSessionId = sessionId ?: return
        chunkStartMs = SessionTimeline(sessionStartedAtEpochMs).nextChunkStartMs(
            lastRecordedEndMs = chunkStartMs,
            nowEpochMs = Instant.now().toEpochMilli(),
        )
        val output = File(
            repository.fullAudioDirectory(activeSessionId),
            "%04d.m4a".format(chunkIndex),
        )
        output.delete()

        val created = try {
            createRecorder(output, 16_000)
        } catch (_: Exception) {
            output.delete()
            runCatching { createRecorder(output, 44_100) }.getOrElse { error ->
                reportChunkFailure("无法启动麦克风：${error.message}", retry = true)
                return
            }
        }

        recorder = created
        currentChunkFile = output
        chunkStartedAtElapsed = android.os.SystemClock.elapsedRealtime()
        controller.update {
            it.copy(
                sessionId = activeSessionId,
                chunkState = "正在录制第 ${chunkIndex + 1} 段",
                message = null,
                isRecording = true,
                batteryPercent = controller.deviceStatus().second,
                freeBytes = controller.deviceStatus().first,
            )
        }
        updateNotification("正在录制第 ${chunkIndex + 1} 段")
    }

    private fun createRecorder(output: File, sampleRate: Int): MediaRecorder {
        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        return try {
            newRecorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(sampleRate)
                setAudioEncodingBitRate(48_000)
                setAudioChannels(1)
                setOutputFile(output.absolutePath)
                setOnErrorListener { _, _, _ ->
                    serviceScope.launch {
                        recorderMutex.withLock {
                            finishAndAdvanceChunkLocked()
                            recordGap("麦克风意外中断")
                        }
                        delay(2_000)
                        recorderMutex.withLock {
                            if (recorder == null) startChunk()
                        }
                    }
                }
                prepare()
                start()
            }
        } catch (error: Exception) {
            runCatching { newRecorder.release() }
            throw error
        }
    }

    private fun startTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (isActive && !stopping.get()) {
                delay(1_000)
                val current = recorder ?: continue
                val now = android.os.SystemClock.elapsedRealtime()
                val chunkElapsed = now - chunkStartedAtElapsed
                val totalElapsed = chunkStartMs + chunkElapsed
                val (freeBytes, batteryPercent) = controller.deviceStatus()
                controller.update {
                    it.copy(
                        sessionId = sessionId,
                        elapsedMs = totalElapsed,
                        inputLevel = (
                            runCatching { current.maxAmplitude / 32_767f }
                                .getOrDefault(0f)
                            ).coerceIn(0f, 1f),
                        freeBytes = freeBytes,
                        batteryPercent = batteryPercent,
                        chunkState = "正在录制第 ${chunkIndex + 1} 段",
                        isRecording = true,
                    )
                }

                val stopReason = BatteryAndStorageGuard.mustStop(freeBytes, batteryPercent)
                when {
                    stopReason != null -> {
                        serviceScope.launch {
                            stopRecording(stopReason.message())
                        }
                        return@launch
                    }
                    chunkElapsed >= CHUNK_DURATION_MS -> {
                        recorderMutex.withLock {
                            finishAndAdvanceChunkLocked()
                            startChunk()
                        }
                    }
                }
            }
        }
    }

    private suspend fun finishAndAdvanceChunkLocked() {
        if (finishCurrentChunkLocked()) chunkIndex += 1
    }

    private suspend fun finishCurrentChunkLocked(): Boolean {
        val activeRecorder = recorder ?: return false
        val file = currentChunkFile
        val activeSessionId = sessionId
        val duration = (
            android.os.SystemClock.elapsedRealtime() - chunkStartedAtElapsed
            ).coerceAtLeast(0)
        recorder = null
        currentChunkFile = null
        val stoppedCleanly = runCatching {
            activeRecorder.stop()
        }.isSuccess
        runCatching { activeRecorder.release() }

        if (file != null && file.isFile && file.length() > 0) {
            if (activeSessionId != null) {
                repository.appendChunk(
                    sessionId = activeSessionId,
                    chunkIndex = chunkIndex,
                    fileName = file.name,
                    startMs = chunkStartMs,
                    durationMs = duration,
                )
            }
            chunkStartMs += duration
        } else if (!stoppedCleanly) {
            recordGap("第 ${chunkIndex + 1} 段未完整写入")
        }
        return true
    }

    private suspend fun stopRecording(message: String) {
        if (!stopping.compareAndSet(false, true)) return
        tickerJob?.cancel()
        recorderMutex.withLock {
            finishCurrentChunkLocked()
        }
        sessionId?.let { id ->
            repository.stopSession(
                sessionId = id,
                stoppedAtEpochMs = Instant.now().toEpochMilli(),
                state = if (gaps.isEmpty()) SessionState.RECORDED else SessionState.INTERRUPTED,
                gapSummary = gaps.joinToString("；"),
            )
            AnalysisWorker.enqueue(this, id)
        }
        controller.update {
            it.copy(
                sessionId = sessionId,
                elapsedMs = chunkStartMs,
                inputLevel = 0f,
                chunkState = "录音已结束",
                message = message,
                isRecording = false,
            )
        }
        updateNotification("录音已结束，等待分析")
        stopAudioFocus()
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private suspend fun recordGap(reason: String) {
        val gapTimeMs = SessionTimeline(sessionStartedAtEpochMs).nextChunkStartMs(
            lastRecordedEndMs = chunkStartMs,
            nowEpochMs = Instant.now().toEpochMilli(),
        )
        gaps += "$reason（会话时间 ${formatElapsed(gapTimeMs)}）"
    }

    private fun reportChunkFailure(message: String, retry: Boolean) {
        controller.update {
            it.copy(chunkState = "录音中断", message = message, isRecording = retry)
        }
        if (retry) {
            serviceScope.launch {
                delay(2_000)
                recorderMutex.withLock { startChunk() }
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { focusChange ->
                if (focusChange <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    serviceScope.launch {
                        recorderMutex.withLock {
                            finishAndAdvanceChunkLocked()
                        }
                    }
                } else if (focusChange == AudioManager.AUDIOFOCUS_GAIN) {
                    serviceScope.launch {
                        delay(1_000)
                        recorderMutex.withLock {
                            if (!stopping.get() && recorder == null) startChunk()
                        }
                    }
                }
            }
            .build()
        audioFocusRequest = request
        return audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun stopAudioFocus() {
        audioFocusRequest?.let(audioManager::abandonAudioFocusRequest)
        audioFocusRequest = null
    }

    private fun acquireWakeLock() {
        if (!wakeLock.isHeld) wakeLock.acquire(12 * 60 * 60 * 1_000L)
    }

    private fun releaseWakeLock() {
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun enterForeground(text: String) {
        val notification = buildNotification(text)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    private fun buildNotification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, SleepRecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("夜声记录")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .addAction(0, "停止录音", stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "睡眠录音",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "整夜录音期间显示状态"
            setSound(null, null)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun StopReason.message(): String = when (this) {
        StopReason.INSUFFICIENT_STORAGE -> "存储空间不足，已安全停止录音"
        StopReason.LOW_BATTERY -> "电量低于 5%，已安全停止录音"
    }

    private fun formatElapsed(ms: Long): String {
        val totalSeconds = ms / 1_000
        val hours = totalSeconds / 3_600
        val minutes = totalSeconds % 3_600 / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }

    companion object {
        const val ACTION_START = "com.auyang.sleepsounds.action.START"
        const val ACTION_STOP = "com.auyang.sleepsounds.action.STOP"
        const val EXTRA_THRESHOLD_LEVEL = "thresholdLevel"

        private const val CHANNEL_ID = "sleep_recording"
        private const val NOTIFICATION_ID = 4101
        private const val CHUNK_DURATION_MS = 10 * 60 * 1_000L
    }
}
