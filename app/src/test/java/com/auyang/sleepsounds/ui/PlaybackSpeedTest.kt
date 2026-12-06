package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.playback.PlaybackSpeed
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackSpeedTest {
    @Test
    fun `speed labels preserve useful precision`() {
        assertEquals("0.5×", PlaybackSpeed.label(0.5f))
        assertEquals("0.75×", PlaybackSpeed.label(0.75f))
        assertEquals("1.0×", PlaybackSpeed.label(1f))
        assertEquals("1.25×", PlaybackSpeed.label(1.25f))
        assertEquals("1.5×", PlaybackSpeed.label(1.5f))
    }

    @Test
    fun `speed is clamped to supported playback range`() {
        assertEquals(0.5f, PlaybackSpeed.clamp(0.1f), 0f)
        assertEquals(2f, PlaybackSpeed.clamp(3f), 0f)
    }
}
