package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.waveform.WaveformData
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
        assertEquals(-50f, isolatedSmoothed, 0f)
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
    fun `audio curve is independent of threshold-driven event ranges`() {
        val waveform = WaveformData(
            timesMs = LongArray(10) { index -> index * 100L },
            levelsDbfs = FloatArray(10) { index ->
                if (index == 5) -20f else -60f
            },
        )

        val curve = EventTimelineLayout.curveFromAudio(
            waveform = waveform,
            viewport = WaveformViewport(0, 1_000),
            columns = 10,
        )

        assertEquals(-20f, curve[5], 0f)
    }
}
