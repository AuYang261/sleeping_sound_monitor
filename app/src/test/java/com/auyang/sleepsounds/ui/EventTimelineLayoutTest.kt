package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.waveform.WaveformViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EventTimelineLayoutTest {
    @Test
    fun `events are clipped to the visible timeline`() {
        val bars = EventTimelineLayout.visibleBars(
            events = listOf(
                SoundEvent(startMs = 500, endMs = 1_000, peakDbfs = -20f),
                SoundEvent(startMs = 2_000, endMs = 2_500, peakDbfs = -15f),
                SoundEvent(startMs = 8_000, endMs = 9_000, peakDbfs = -10f),
            ),
            viewport = WaveformViewport(startMs = 0, endMs = 4_000),
        )

        assertEquals(
            listOf(
                VisibleEventBar(
                    startMs = 500,
                    endMs = 1_000,
                    startFraction = 0.125f,
                    endFraction = 0.25f,
                    peakDbfs = -20f,
                ),
                VisibleEventBar(
                    startMs = 2_000,
                    endMs = 2_500,
                    startFraction = 0.5f,
                    endFraction = 0.625f,
                    peakDbfs = -15f,
                ),
            ),
            bars,
        )
    }

    @Test
    fun `300 millisecond smoothing removes isolated spikes but keeps sustained peaks`() {
        val isolated = FloatArray(30) { -50f }.apply { this[15] = -10f }
        val sustained = FloatArray(30) { -70f }.apply {
            for (index in 10..20) this[index] = -10f
        }

        val isolatedSmoothed = EventTimelineLayout.smoothForDisplay(
            levelsDbfs = isolated,
            columnDurationMs = 30.0,
        )[15]
        assertTrue(isolatedSmoothed < -45f)
        assertTrue(isolatedSmoothed > -70f)
        assertEquals(
            -10f,
            EventTimelineLayout.smoothForDisplay(
                levelsDbfs = sustained,
                columnDurationMs = 30.0,
            )[15],
            0f,
        )
    }

    @Test
    fun `non-event curve is capped below threshold instead of removed`() {
        val capped = EventTimelineLayout.qualifyForDisplay(
            levelsDbfs = floatArrayOf(-30f, -30f, -60f),
            eventBars = listOf(
                VisibleEventBar(
                    startMs = 0,
                    endMs = 1_000,
                    startFraction = 0f,
                    endFraction = 1f / 3f,
                    peakDbfs = -30f,
                ),
            ),
            thresholdDbfs = -45f,
        )

        assertEquals(-30f, capped[0], 0f)
        assertEquals(-45.5f, capped[1], 0f)
        assertEquals(-60f, capped[2], 0f)
    }
}
