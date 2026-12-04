package com.auyang.sleepsounds.recording

enum class StopReason {
    INSUFFICIENT_STORAGE,
    LOW_BATTERY,
}

data class GuardResult(
    val canStart: Boolean,
    val reason: StopReason? = null,
    val warning: String? = null,
)

object BatteryAndStorageGuard {
    const val MIN_START_BYTES = 1024L * 1024 * 1024
    const val MIN_RECORDING_BYTES = 500L * 1024 * 1024
    const val MIN_BATTERY_PERCENT = 5

    fun canStart(freeBytes: Long, batteryPercent: Int?): GuardResult = when {
        freeBytes < MIN_START_BYTES -> GuardResult(
            canStart = false,
            reason = StopReason.INSUFFICIENT_STORAGE,
            warning = "存储空间不足 1 GB",
        )
        batteryPercent != null && batteryPercent < MIN_BATTERY_PERCENT -> GuardResult(
            canStart = false,
            reason = StopReason.LOW_BATTERY,
            warning = "电量低于 5%",
        )
        batteryPercent == null -> GuardResult(
            canStart = true,
            warning = "无法读取电量，将继续录音",
        )
        else -> GuardResult(canStart = true)
    }

    fun mustStop(freeBytes: Long, batteryPercent: Int?): StopReason? = when {
        freeBytes < MIN_RECORDING_BYTES -> StopReason.INSUFFICIENT_STORAGE
        batteryPercent != null && batteryPercent < MIN_BATTERY_PERCENT -> StopReason.LOW_BATTERY
        else -> null
    }
}
