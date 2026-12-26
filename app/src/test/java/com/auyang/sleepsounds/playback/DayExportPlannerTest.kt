package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.data.AudioChunkEntity
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepSessionEntity
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DayExportPlannerTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val day = LocalDate.of(2026, 12, 9)

    @Test
    fun `sessions are selected by local recording start date`() {
        val beforeMidnight = session(1, "2026-12-08T23:50:00+08:00")
        val afterMidnight = session(2, "2026-12-09T00:10:00+08:00")

        val plans = DayExportPlanner.plansForDate(
            sessions = listOf(beforeMidnight, afterMidnight),
            date = day,
            zoneId = zone,
        )

        assertEquals(listOf(2L), plans.map { it.session.id })
        assertEquals("夜声-2026-12-09_00-10-00.m4a", plans.single().fileName)
    }

    @Test
    fun `existing file names receive a numeric suffix`() {
        assertEquals(
            "夜声-2026-12-09_00-10-00-2.m4a",
            DayExportPlanner.uniqueFileName(
                "夜声-2026-12-09_00-10-00.m4a",
                setOf("夜声-2026-12-09_00-10-00.m4a"),
            ),
        )
    }

    @Test
    fun `full recording range covers every chunk`() {
        val chunks = listOf(
            chunk(0, 0, 600_000),
            chunk(1, 600_000, 120_000),
        )

        assertEquals(720_000L, DayExportPlanner.fullSessionDurationMs(chunks))
        assertTrue(DayExportPlanner.plansForDate(emptyList(), day, zone).isEmpty())
    }

    private fun session(id: Long, time: String) = SleepSessionEntity(
        id = id,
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
