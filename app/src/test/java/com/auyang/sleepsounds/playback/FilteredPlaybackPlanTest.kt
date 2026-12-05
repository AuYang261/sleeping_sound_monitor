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

    @Test
    fun `player position maps back to original session time`() {
        val segment = PlaybackSegment(
            chunkIndex = 1,
            startMs = 5_000,
            endMs = 9_000,
        )

        assertEquals(
            606_000L,
            FilteredPlaybackPlan.sessionTimeAt(
                chunks = chunks,
                segment = segment,
                positionInSegmentMs = 1_000,
            ),
        )
    }

    @Test
    fun `position outside the segment is clamped`() {
        val segment = PlaybackSegment(
            chunkIndex = 1,
            startMs = 5_000,
            endMs = 9_000,
        )

        assertEquals(
            605_000L,
            FilteredPlaybackPlan.sessionTimeAt(chunks, segment, -1_000),
        )
        assertEquals(
            609_000L,
            FilteredPlaybackPlan.sessionTimeAt(chunks, segment, 10_000),
        )
    }

    @Test
    fun `seek inside a playable event uses that media item`() {
        val segments = listOf(
            PlaybackSegment(chunkIndex = 0, startMs = 1_000, endMs = 6_000),
            PlaybackSegment(chunkIndex = 1, startMs = 5_000, endMs = 10_000),
        )

        assertEquals(
            FilteredSeekTarget(
                mediaItemIndex = 0,
                positionInSegmentMs = 1_000,
                sessionTimeMs = 2_000,
            ),
            FilteredPlaybackPlan.seekTarget(
                chunks = chunks,
                segments = segments,
                sessionTimeMs = 2_000,
            ),
        )
    }

    @Test
    fun `seek in silence moves to the next playable event`() {
        val segments = listOf(
            PlaybackSegment(chunkIndex = 0, startMs = 1_000, endMs = 6_000),
            PlaybackSegment(chunkIndex = 1, startMs = 5_000, endMs = 10_000),
        )

        assertEquals(
            FilteredSeekTarget(
                mediaItemIndex = 1,
                positionInSegmentMs = 0,
                sessionTimeMs = 605_000,
            ),
            FilteredPlaybackPlan.seekTarget(
                chunks = chunks,
                segments = segments,
                sessionTimeMs = 100_000,
            ),
        )
    }

    @Test
    fun `seek after the last event clamps to its end`() {
        val segments = listOf(
            PlaybackSegment(chunkIndex = 1, startMs = 5_000, endMs = 10_000),
        )

        assertEquals(
            FilteredSeekTarget(
                mediaItemIndex = 0,
                positionInSegmentMs = 5_000,
                sessionTimeMs = 610_000,
            ),
            FilteredPlaybackPlan.seekTarget(chunks, segments, 700_000),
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
