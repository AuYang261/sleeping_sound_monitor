package com.auyang.sleepsounds.recording

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTimelineTest {
    @Test
    fun `next chunk start includes real wall clock interruption`() {
        val startedAt = 1_000_000L
        val lastRecordedEnd = 10 * 60 * 1_000L
        val resumedAt = startedAt + lastRecordedEnd + 2 * 60 * 1_000L

        assertEquals(
            12 * 60 * 1_000L,
            SessionTimeline(startedAt).nextChunkStartMs(lastRecordedEnd, resumedAt),
        )
    }

    @Test
    fun `next chunk start never moves before existing recording`() {
        val startedAt = 1_000_000L
        val lastRecordedEnd = 8 * 60 * 60 * 1_000L

        assertEquals(
            lastRecordedEnd,
            SessionTimeline(startedAt).nextChunkStartMs(
                lastRecordedEnd,
                startedAt + lastRecordedEnd - 1,
            ),
        )
    }
}
