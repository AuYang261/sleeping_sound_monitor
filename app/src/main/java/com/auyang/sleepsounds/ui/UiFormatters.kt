package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.audio.SoundEvent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object UiFormatters {
    fun duration(milliseconds: Long): String {
        val totalSeconds = (milliseconds.coerceAtLeast(0) / 1_000L)
        val hours = totalSeconds / 3_600
        val minutes = totalSeconds % 3_600 / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun playbackPosition(playheadMs: Long?, totalDurationMs: Long): String {
        if (playheadMs == null) return "--:--:--"
        return duration(playheadMs.coerceIn(0, totalDurationMs.coerceAtLeast(0)))
    }

    fun absolutePlaybackTime(
        startedAtEpochMs: Long,
        playheadMs: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = DateTimeFormatter
        .ofPattern("M月d日 HH:mm:ss", Locale.CHINA)
        .withZone(zoneId)
        .format(Instant.ofEpochMilli(startedAtEpochMs + playheadMs.coerceAtLeast(0)))

    fun currentEventDurationMs(
        playheadMs: Long?,
        events: List<SoundEvent>,
    ): Long? {
        val current = playheadMs ?: return null
        return events
            .firstOrNull { event -> current in event.startMs..event.endMs }
            ?.let { event -> (event.endMs - event.startMs).coerceAtLeast(0) }
    }

    fun storage(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val megabyte = 1024.0 * 1024.0
        val gigabyte = megabyte * 1024.0
        return when {
            bytes < megabyte -> "${(bytes / 1024.0).toLong().coerceAtLeast(0)} KB"
            bytes < gigabyte -> String.format(
                Locale.US,
                "%.0f MB",
                bytes / megabyte,
            )
            else -> String.format(
                Locale.US,
                "%.1f GB",
                bytes / gigabyte,
            )
        }
    }

    fun eventDuration(milliseconds: Long): String {
        val totalSeconds = milliseconds.coerceAtLeast(0) / 1_000L
        val hours = totalSeconds / 3_600
        val minutes = totalSeconds % 3_600 / 60
        val seconds = totalSeconds % 60
        return when {
            hours > 0 && minutes > 0 -> "$hours 小时 $minutes 分"
            hours > 0 -> "$hours 小时"
            minutes > 0 && seconds > 0 -> "$minutes 分 $seconds 秒"
            minutes > 0 -> "$minutes 分钟"
            else -> "$seconds 秒"
        }
    }
}
