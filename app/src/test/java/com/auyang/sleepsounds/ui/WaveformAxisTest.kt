package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformAxisTest {
    @Test
    fun `axis follows whole recording levels with padding`() {
        val axis = WaveformAxis.fromLevels(floatArrayOf(-50f, -20f, -40f))

        assertEquals(-53f, axis.minDbfs, 0.001f)
        assertEquals(-17f, axis.maxDbfs, 0.001f)
    }

    @Test
    fun `axis keeps a minimum ten decibel span for flat signals`() {
        val axis = WaveformAxis.fromLevels(floatArrayOf(-40f, -40f, -40f))

        assertEquals(-45f, axis.minDbfs, 0.001f)
        assertEquals(-35f, axis.maxDbfs, 0.001f)
    }

    @Test
    fun `axis maps decibels to height and back`() {
        val axis = WaveformAxis(minDbfs = -70f, maxDbfs = 0f)

        assertEquals(0f, axis.dbfsToY(0f, 300f), 0.001f)
        assertEquals(300f, axis.dbfsToY(-70f, 300f), 0.001f)
        for (y in listOf(0f, 75f, 150f, 300f)) {
            assertEquals(y, axis.dbfsToY(axis.yToDbfs(y, 300f), 300f), 0.001f)
        }
    }

    @Test
    fun `axis ignores isolated raw spikes removed by curve smoothing`() {
        val levels = FloatArray(100) { -60f }.apply { this[50] = -5f }
        val waveform = WaveformData(
            timesMs = LongArray(levels.size) { index -> index * 30L },
            levelsDbfs = levels,
        )

        val axis = WaveformAxis.fromWaveform(waveform)

        assertEquals(-55f, axis.maxDbfs, 0.001f)
    }

    @Test
    fun `axis contains the same smoothed curve displayed by the waveform`() {
        val waveform = WaveformData(
            timesMs = LongArray(600) { index -> index * 30L },
            levelsDbfs = FloatArray(600) { index ->
                if (index % 200 < 60) -20f else -50f
            },
        )
        val axis = WaveformAxis.fromWaveform(waveform)
        val curve = EventTimelineLayout.curveFromAudio(
            waveform = waveform,
            viewport = WaveformViewport(0, 18_000),
            columns = 300,
        )

        assertTrue(curve.all { it in axis.minDbfs..axis.maxDbfs })
    }
}
