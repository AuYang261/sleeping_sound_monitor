package com.auyang.sleepsounds.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class WaveformScaleTest {
    @Test
    fun `zero dbfs maps to top and negative seventy maps to bottom`() {
        assertEquals(0f, WaveformScale.dbfsToY(0f, 300f), 0.001f)
        assertEquals(300f, WaveformScale.dbfsToY(-70f, 300f), 0.001f)
    }

    @Test
    fun `y to dbfs to y round trips`() {
        listOf(0f, 45f, 150f, 300f).forEach { y ->
            assertEquals(
                y,
                WaveformScale.dbfsToY(WaveformScale.yToDbfs(y, 300f), 300f),
                0.001f,
            )
        }
    }

    @Test
    fun `values outside the display range are clamped`() {
        assertEquals(0f, WaveformScale.dbfsToY(10f, 300f), 0.001f)
        assertEquals(300f, WaveformScale.dbfsToY(-100f, 300f), 0.001f)
        assertEquals(0f, WaveformScale.yToDbfs(-10f, 300f), 0.001f)
        assertEquals(-70f, WaveformScale.yToDbfs(320f, 300f), 0.001f)
    }

    @Test
    fun `waveform amplitude rises upward from the baseline`() {
        val bar = WaveformScale.amplitudeBar(-35f, 300f)

        assertEquals(150f, bar.top, 0.001f)
        assertEquals(300f, bar.bottom, 0.001f)
    }
}
