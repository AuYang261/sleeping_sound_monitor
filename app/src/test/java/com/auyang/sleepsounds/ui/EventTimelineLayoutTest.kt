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
    fun `event profile contains only samples inside that event`() {
        val frameCount = 1_000
        val waveform = WaveformData(
            timesMs = LongArray(frameCount) { index -> index * 10L },
            levelsDbfs = FloatArray(frameCount) { index ->
                when (index * 10L) {
                    2_000L -> -12f
                    7_000L -> -5f
                    else -> -70f
                }
            },
        )
        val profile = EventTimelineLayout.eventProfile(
            waveform = waveform,
            eventStartMs = 1_000,
            eventEndMs = 5_000,
            columns = 20,
        )

        assertEquals(-12f, requireNotNull(profile.maxOrNull()), 0f)
        assertTrue(profile.none { it == -5f })
    }
}
