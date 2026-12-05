package com.auyang.sleepsounds.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformPeakSamplerTest {
    @Test
    fun `one hour overview keeps peaks with a bounded number of source points`() {
        val frameCount = 120_000
        val waveform = WaveformData(
            timesMs = LongArray(frameCount) { index -> index * 30L },
            levelsDbfs = FloatArray(frameCount) { index ->
                if (index % 2_000 == 0) -20f else -65f
            },
        )

        val result = WaveformPeakSampler.sample(
            waveform = waveform,
            viewport = WaveformViewport(0, 3_600_000),
            columns = 300,
        )

        assertEquals(300, result.levelsDbfs.size)
        assertEquals(-20f, requireNotNull(result.levelsDbfs.maxOrNull()), 0f)
        assertTrue(result.sourcePointCount <= WaveformPeakSampler.MAX_SOURCE_POINTS)
    }
}
