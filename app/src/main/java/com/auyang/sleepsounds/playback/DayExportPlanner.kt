package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.SleepSessionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class DayExportPlan(
    val session: SleepSessionEntity,
    val fileName: String,
)

object DayExportPlanner {
    private val fileTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    fun plansForDate(
        sessions: List<SleepSessionEntity>,
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<DayExportPlan> = sessions
        .filter { session ->
            Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zoneId).toLocalDate() == date
        }
        .sortedBy { it.startedAtEpochMs }
        .map { session ->
            DayExportPlan(
                session = session,
                fileName = "夜声-" +
                    fileTimeFormatter.format(Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zoneId)) +
                    ".m4a",
            )
        }

    fun uniqueFileName(preferred: String, existingNames: Set<String>): String {
        if (preferred !in existingNames) return preferred
        val extensionIndex = preferred.lastIndexOf('.')
        val stem = if (extensionIndex > 0) preferred.substring(0, extensionIndex) else preferred
        val extension = if (extensionIndex > 0) preferred.substring(extensionIndex) else ""
        var suffix = 2
        while (true) {
            val candidate = "$stem-$suffix$extension"
            if (candidate !in existingNames) return candidate
            suffix += 1
        }
    }

    fun fullSessionDurationMs(chunks: List<AudioChunkEntity>): Long =
        chunks.maxOfOrNull { chunk -> chunk.startMs + chunk.durationMs } ?: 0L
}
