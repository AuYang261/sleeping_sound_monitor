package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.waveform.WaveformViewport
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayheadDragMathTest {
    private val viewport = WaveformViewport(startMs = 0, endMs = 30_000)

    @Test
    fun `incremental drag positions accumulate across silence`() {
        assertEquals(
            19_000L,
            PlayheadDragMath.timeAt(
                startMs = 22_000,
                deltaPx = -30f,
                viewport = viewport,
                widthPx = 300f,
            ),
        )
        assertEquals(
            16_000L,
            PlayheadDragMath.timeAt(
                startMs = 22_000,
                deltaPx = -60f,
                viewport = viewport,
                widthPx = 300f,
            ),
        )
    }
}
