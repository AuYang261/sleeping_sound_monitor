package com.auyang.sleepsounds.recording

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.auyang.sleepsounds.data.SleepRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class RecorderUiState(
    val sessionId: Long? = null,
    val elapsedMs: Long = 0,
    val inputLevel: Float = 0f,
    val freeBytes: Long = 0,
    val batteryPercent: Int? = null,
    val chunkState: String = "未开始",
    val message: String? = null,
    val isRecording: Boolean = false,
)

sealed interface StartResult {
    data class Started(val sessionId: Long?) : StartResult
    data class Blocked(val reason: StopReason, val message: String) : StartResult
    data object MissingPermission : StartResult
    data class Failed(val message: String) : StartResult
}

class RecorderController(
    context: Context,
    private val repository: SleepRepository,
) {
    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(
        RecorderUiState(
            freeBytes = availableBytes(),
            batteryPercent = batteryPercent(),
        ),
    )

    val state: StateFlow<RecorderUiState> = mutableState.asStateFlow()

    fun observeState(): StateFlow<RecorderUiState> = state

    suspend fun start(thresholdLevel: Int = 50): StartResult {
        if (
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.RECORD_AUDIO,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return StartResult.MissingPermission
        }

        val guard = BatteryAndStorageGuard.canStart(
            freeBytes = availableBytes(),
            batteryPercent = batteryPercent(),
        )
        if (!guard.canStart) {
            return StartResult.Blocked(
                reason = guard.reason ?: StopReason.INSUFFICIENT_STORAGE,
                message = guard.warning.orEmpty(),
            )
        }

        if (mutableState.value.isRecording) {
            return StartResult.Started(mutableState.value.sessionId)
        }

        val restored = repository.resumeLatestRecording()
        mutableState.value = mutableState.value.copy(
            sessionId = restored.session?.id,
            message = guard.warning,
        )
        return try {
            val intent = Intent(appContext, SleepRecorderService::class.java)
                .setAction(SleepRecorderService.ACTION_START)
                .putExtra(SleepRecorderService.EXTRA_THRESHOLD_LEVEL, thresholdLevel)
            ContextCompat.startForegroundService(appContext, intent)
            StartResult.Started(restored.session?.id)
        } catch (error: Exception) {
            StartResult.Failed(error.message ?: "无法启动录音服务")
        }
    }

    fun stopAndAnalyze() {
        val intent = Intent(appContext, SleepRecorderService::class.java)
            .setAction(SleepRecorderService.ACTION_STOP)
        runCatching { appContext.startService(intent) }
            .onFailure {
                mutableState.value = mutableState.value.copy(
                    message = "停止录音失败：${it.message}",
                )
            }
    }

    internal fun publish(state: RecorderUiState) {
        mutableState.value = state
    }

    internal fun update(transform: (RecorderUiState) -> RecorderUiState) {
        mutableState.value = transform(mutableState.value)
    }

    internal fun currentState(): RecorderUiState = mutableState.value

    internal fun deviceStatus(): Pair<Long, Int?> =
        availableBytes() to batteryPercent()

    private fun availableBytes(): Long = StatFs(appContext.filesDir.absolutePath).availableBytes

    private fun batteryPercent(): Int? {
        val manager = appContext.getSystemService(BatteryManager::class.java) ?: return null
        val value = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        return value.takeIf { it in 0..100 }
    }
}
