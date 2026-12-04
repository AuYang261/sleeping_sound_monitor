package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimelineMapperTest {
    private val chunks = listOf(
        chunk(index = 0, startMs = 0),
        chunk(index = 1, startMs = 600_000),
        chunk(index = 2, startMs = 1_200_000),
    )

    @Test
    fun `exact chunk start maps to that chunk at zero`() {
        assertEquals(
            PlaybackTarget(chunkIndex = 1, seekMs = 0),
            TimelineMapper.locate(chunks, 600_000),
        )
        assertEquals(
            PlaybackTarget(chunkIndex = 2, seekMs = 0),
            TimelineMapper.locate(chunks, 1_200_000),
        )
    }

    @Test
    fun `one millisecond before boundary maps to previous chunk end`() {
        assertEquals(
            PlaybackTarget(chunkIndex = 0, seekMs = 599_999),
            TimelineMapper.locate(chunks, 599_999),
        )
        assertEquals(
            PlaybackTarget(chunkIndex = 1, seekMs = 599_999),
            TimelineMapper.locate(chunks, 1_199_999),
        )
    }

    @Test
    fun `ten minute boundary does not skip audio`() {
        val before = TimelineMapper.locate(chunks, 599_990)!!
        val atBoundary = TimelineMapper.locate(chunks, 600_000)!!

        assertEquals(0, before.chunkIndex)
        assertEquals(599_990, before.seekMs)
        assertEquals(1, atBoundary.chunkIndex)
        assertEquals(0, atBoundary.seekMs)
    }

    @Test
    fun `event crossing twenty minutes returns both chunks`() {
        val event = SoundEvent(
            startMs = 1_190_000,
            endMs = 1_210_000,
            peakDbfs = -10f,
        )

        assertEquals(
            listOf(1, 2),
            TimelineMapper.chunksForEvent(chunks, event).map { it.chunkIndex },
        )
    }

    @Test
    fun `negative and past end times do not map`() {
        assertNull(TimelineMapper.locate(chunks, -1))
        assertNull(TimelineMapper.locate(chunks, 1_800_000))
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
