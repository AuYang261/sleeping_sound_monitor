package com.auyang.sleepsounds.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformViewportTest {
    @Test
    fun `full view covers the complete recording`() {
        assertEquals(
            WaveformViewport(0, 600_000),
            WaveformViewport.full(600_000),
        )
    }

    @Test
    fun `zoom clamps to thirty second minimum window`() {
        val viewport = WaveformViewport.full(3_600_000)

        val zoomed = viewport.zoom(
            totalDurationMs = 3_600_000,
            scale = 100_000f,
            focusFraction = 0.5f,
        )

        assertEquals(30_000, zoomed.durationMs)
        assertEquals(1_785_000, zoomed.startMs)
    }

    @Test
    fun `focal zoom keeps touched timestamp stable`() {
        val viewport = WaveformViewport(100_000, 200_000)
        val focusFraction = 0.25f
        val focusedTime = 125_000L

        val zoomed = viewport.zoom(
            totalDurationMs = 300_000,
            scale = 2f,
            focusFraction = focusFraction,
        )

        assertEquals(focusedTime, zoomed.timeAt(focusFraction))
    }

    @Test
    fun `pan clamps at recording boundaries`() {
        val viewport = WaveformViewport(10_000, 40_000)

        assertEquals(
            WaveformViewport(0, 30_000),
            viewport.pan(totalDurationMs = 100_000, deltaMs = -20_000),
        )
        assertEquals(
            WaveformViewport(70_000, 100_000),
            viewport.pan(totalDurationMs = 100_000, deltaMs = 100_000),
        )
    }

    @Test
    fun `zoom result never exceeds recording bounds`() {
        val viewport = WaveformViewport(58_000, 60_000)
        val zoomed = viewport.zoom(
            totalDurationMs = 60_000,
            scale = 0.5f,
            focusFraction = 0.9f,
        )

        assertEquals(4_000, zoomed.durationMs)
        assertTrue(zoomed.startMs >= 0)
        assertTrue(zoomed.endMs <= 60_000)
    }

    @Test
    fun `playhead is brought into view without changing zoom`() {
        val viewport = WaveformViewport(10_000, 20_000)

        assertEquals(
            WaveformViewport(15_000, 25_000),
            viewport.ensureTimeVisible(timeMs = 24_000, totalDurationMs = 60_000),
        )
        assertEquals(
            WaveformViewport(0, 10_000),
            viewport.ensureTimeVisible(timeMs = 1_000, totalDurationMs = 60_000),
        )
        assertEquals(
            viewport,
            viewport.ensureTimeVisible(timeMs = 15_000, totalDurationMs = 60_000),
        )
    }
}
