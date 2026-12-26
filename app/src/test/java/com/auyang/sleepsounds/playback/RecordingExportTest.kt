package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepSessionEntity
import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingExportTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun `suggested file name uses local recording start time`() {
        val session = session("2026-12-09T00:10:00+08:00")

        assertEquals(
            "夜声-2026-12-09_00-10-00.m4a",
            RecordingExport.suggestedFileName(session, zone),
        )
    }

    @Test
    fun `full recording range covers every chunk`() {
        val chunks = listOf(
            chunk(0, 0, 600_000),
            chunk(1, 600_000, 120_000),
        )

        assertEquals(720_000L, RecordingExport.fullSessionDurationMs(chunks))
        assertEquals(0L, RecordingExport.fullSessionDurationMs(emptyList()))
    }

    private fun session(time: String) = SleepSessionEntity(
        id = 1,
        startedAtEpochMs = OffsetDateTime.parse(time).toInstant().toEpochMilli(),
        state = SessionState.READY,
        totalDurationMs = 600_000,
    )

    private fun chunk(index: Int, startMs: Long, durationMs: Long) = AudioChunkEntity(
        id = index.toLong() + 1,
        sessionId = 1,
        chunkIndex = index,
        fileName = "%04d.m4a".format(index),
        startMs = startMs,
        durationMs = durationMs,
    )
}
