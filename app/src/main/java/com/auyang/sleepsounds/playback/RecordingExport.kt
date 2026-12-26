package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.SleepSessionEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object RecordingExport {
    private val fileTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")

    fun suggestedFileName(
        session: SleepSessionEntity,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = "夜声-" +
        fileTimeFormatter.format(
            Instant.ofEpochMilli(session.startedAtEpochMs).atZone(zoneId),
        ) + ".m4a"

    fun fullSessionDurationMs(chunks: List<AudioChunkEntity>): Long =
        chunks.maxOfOrNull { chunk -> chunk.startMs + chunk.durationMs } ?: 0L
}
