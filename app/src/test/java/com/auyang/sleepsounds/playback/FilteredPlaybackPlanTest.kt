package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class FilteredPlaybackPlanTest {
    private val chunks = listOf(
        chunk(index = 0, startMs = 0),
        chunk(index = 1, startMs = 600_000),
    )

    @Test
    fun `two events are ordered and the silent gap is omitted`() {
        val segments = FilteredPlaybackPlan.segments(
            chunks = chunks,
            events = listOf(
                SoundEvent(startMs = 20_000, endMs = 23_000, peakDbfs = -10f),
                SoundEvent(startMs = 5_000, endMs = 8_000, peakDbfs = -12f),
            ),
        )

        assertEquals(
            listOf(
                PlaybackSegment(chunkIndex = 0, startMs = 5_000, endMs = 8_000),
                PlaybackSegment(chunkIndex = 0, startMs = 20_000, endMs = 23_000),
            ),
            segments,
        )
    }

    @Test
    fun `event crossing a chunk boundary produces adjacent clips`() {
        val segments = FilteredPlaybackPlan.segments(
            chunks = chunks,
            events = listOf(
                SoundEvent(startMs = 590_000, endMs = 610_000, peakDbfs = -8f),
            ),
        )

        assertEquals(
            listOf(
                PlaybackSegment(chunkIndex = 0, startMs = 590_000, endMs = 600_000),
                PlaybackSegment(chunkIndex = 1, startMs = 0, endMs = 10_000),
            ),
            segments,
        )
    }

    private fun chunk(index: Int, startMs: Long) = AudioChunkEntity(
        id = index.toLong() + 1,
        sessionId = 1,
        chunkIndex = index,
        fileName = "%04d.m4a".format(index),
        startMs = startMs,
        durationMs = 600_000,
    )
}
