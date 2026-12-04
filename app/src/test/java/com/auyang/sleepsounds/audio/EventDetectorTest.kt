package com.auyang.sleepsounds.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDetectorTest {
    @Test
    fun `290 millisecond blip is rejected`() {
        val frames = buildFrames(
            startMs = 5_000,
            loudFrames = 29,
            quietFramesAfter = 200,
        )

        val events = detector().detect(frames, thresholdDbfs = -45f)

        assertTrue(events.isEmpty())
    }

    @Test
    fun `300 millisecond blip includes lead and tail`() {
        val frames = buildFrames(
            startMs = 0,
            quietFramesBefore = 200,
            loudFrames = 30,
            quietFramesAfter = 200,
        )

        val events = detector().detect(frames, thresholdDbfs = -45f)

        assertEquals(1, events.size)
        assertEquals(0, events.single().startMs)
        assertEquals(3_800, events.single().endMs)
        assertEquals(-10f, events.single().peakDbfs, 0.001f)
    }

    @Test
    fun `1400 millisecond gap merges adjacent sound groups`() {
        val frames = buildFrames(
            startMs = 0,
            loudFrames = 30,
            gapMs = 1_400,
            secondLoudFrames = 30,
            quietFramesAfter = 500,
        )

        val events = detector().detect(frames, thresholdDbfs = -45f)

        assertEquals(1, events.size)
        assertEquals(0, events.single().startMs)
        assertEquals(3_500, events.single().endMs)
    }

    @Test
    fun `1600 millisecond gap keeps adjacent sound groups separate`() {
        val frames = buildFrames(
            startMs = 5_000,
            quietFramesBefore = 200,
            loudFrames = 30,
            gapMs = 1_600,
            secondLoudFrames = 30,
            quietFramesAfter = 200,
        )

        val events = detector().detect(frames, thresholdDbfs = -45f)

        assertEquals(2, events.size)
        assertEquals(5_000, events[0].startMs)
        assertEquals(8_800, events[0].endMs)
        assertEquals(6_900, events[1].startMs)
        assertEquals(10_700, events[1].endMs)
    }

    @Test
    fun `130 second loud region is split into sixty second events`() {
        val frames = buildFrames(
            startMs = 0,
            loudFrames = 13_000,
        )
        val detector = EventDetector(
            DetectionConfig(
                frameMs = 10,
                onsetFrames = 30,
                mergeGapMs = 1_500,
                leadMs = 0,
                tailMs = 0,
                maxEventMs = 60_000,
            ),
        )

        val events = detector.detect(frames, thresholdDbfs = -45f)

        assertEquals(listOf(0L, 60_000L, 120_000L), events.map { it.startMs })
        assertEquals(listOf(60_000L, 120_000L, 130_000L), events.map { it.endMs })
    }

    @Test
    fun `sound crossing the twenty minute position remains one event`() {
        val frames = buildFrames(
            startMs = 1_198_500,
            quietFramesBefore = 100,
            loudFrames = 100,
            quietFramesAfter = 100,
        )

        val events = detector().detect(frames, thresholdDbfs = -45f)

        assertEquals(1, events.size)
        assertEquals(1_198_500, events.single().startMs)
        assertEquals(1_201_500, events.single().endMs)
        assertTrue(events.single().startMs < 1_200_000)
        assertTrue(events.single().endMs > 1_200_000)
    }

    @Test
    fun `frame exactly at threshold does not start an event`() {
        val frames = buildFrames(
            startMs = 0,
            loudFrames = 50,
            loudDbfs = -45f,
            quietFramesAfter = 50,
        )

        val events = detector().detect(frames, thresholdDbfs = -45f)

        assertTrue(events.isEmpty())
    }

    @Test
    fun `missing audio interval splits otherwise continuous loud frames`() {
        val firstChunk = buildFrames(
            startMs = 1_000,
            loudFrames = 30,
        )
        val resumedChunk = buildFrames(
            startMs = 121_000,
            loudFrames = 30,
            quietFramesAfter = 200,
        )

        val events = detector().detect(firstChunk + resumedChunk, thresholdDbfs = -45f)

        assertEquals(2, events.size)
        assertEquals(1_000, events[0].startMs)
        assertEquals(2_800, events[0].endMs)
        assertEquals(119_000, events[1].startMs)
        assertEquals(122_800, events[1].endMs)
    }

    private fun detector() = EventDetector(
        DetectionConfig(
            frameMs = 10,
            onsetFrames = 30,
            mergeGapMs = 1_500,
            leadMs = 2_000,
            tailMs = 1_500,
            maxEventMs = 60_000,
        ),
    )

    private fun buildFrames(
        startMs: Long,
        quietFramesBefore: Int = 0,
        loudFrames: Int,
        loudDbfs: Float = -10f,
        gapMs: Long = 0,
        secondLoudFrames: Int = 0,
        quietFramesAfter: Int = 0,
    ): List<LevelFrame> {
        val frames = mutableListOf<LevelFrame>()
        var timeMs = startMs
        repeat(quietFramesBefore) {
            frames += LevelFrame(timeMs, -90f)
            timeMs += 10
        }
        repeat(loudFrames) {
            frames += LevelFrame(timeMs, loudDbfs)
            timeMs += 10
        }
        var remainingGap = gapMs
        while (remainingGap > 0) {
            frames += LevelFrame(timeMs, -90f)
            timeMs += 10
            remainingGap -= 10
        }
        repeat(secondLoudFrames) {
            frames += LevelFrame(timeMs, loudDbfs)
            timeMs += 10
        }
        repeat(quietFramesAfter) {
            frames += LevelFrame(timeMs, -90f)
            timeMs += 10
        }
        return frames
    }
}
