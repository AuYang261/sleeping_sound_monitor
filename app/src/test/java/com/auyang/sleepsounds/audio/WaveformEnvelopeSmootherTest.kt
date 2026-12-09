package com.auyang.sleepsounds.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformEnvelopeSmootherTest {
    @Test
    fun `300 millisecond filter removes isolated spikes and keeps sustained peaks`() {
        val isolated = FloatArray(30) { -50f }.apply { this[15] = -10f }
        val sustained = FloatArray(30) { -70f }.apply {
            for (index in 10..20) this[index] = -10f
        }
        val times = LongArray(30) { index -> index * 30L }

        assertEquals(
            -50f,
            WaveformEnvelopeSmoother.smooth(times, isolated)[15],
            0f,
        )
        assertEquals(
            -10f,
            WaveformEnvelopeSmoother.smooth(times, sustained)[15],
            0f,
        )
    }

    @Test
    fun `detector sees the same smoothed envelope shown in the curve`() {
        val times = LongArray(30) { index -> index * 30L }
        val isolated = FloatArray(30) { -50f }.apply { this[15] = -10f }
        val smoothed = WaveformEnvelopeSmoother.smooth(times, isolated)
        val detector = EventDetector(
            DetectionConfig(
                frameMs = 30,
                onsetFrames = 1,
                mergeGapMs = 0,
                leadMs = 0,
                tailMs = 0,
            ),
        )

        val events = detector.detect(times, smoothed, thresholdDbfs = -45f)

        assertTrue(events.isEmpty())
    }
}
