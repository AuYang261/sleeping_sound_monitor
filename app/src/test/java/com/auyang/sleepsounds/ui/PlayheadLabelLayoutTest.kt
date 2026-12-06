package com.auyang.sleepsounds.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayheadLabelLayoutTest {
    @Test
    fun `playhead label is clamped inside waveform bounds`() {
        assertEquals(4f, PlayheadLabelLayout.leftFor(20f, 100f, 300f), 0f)
        assertEquals(196f, PlayheadLabelLayout.leftFor(250f, 100f, 300f), 0f)
        assertEquals(100f, PlayheadLabelLayout.leftFor(150f, 100f, 300f), 0f)
    }
}
