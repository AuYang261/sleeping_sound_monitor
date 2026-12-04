package com.auyang.sleepsounds.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class ThresholdScaleTest {
    @Test
    fun `slider endpoints and midpoint match the product contract`() {
        assertEquals(-70f, ThresholdScale.toDbfs(0))
        assertEquals(-45f, ThresholdScale.toDbfs(50))
        assertEquals(-15f, ThresholdScale.toDbfs(100))
    }

    @Test
    fun `slider values are clamped to the supported range`() {
        assertEquals(-70f, ThresholdScale.toDbfs(-99))
        assertEquals(-15f, ThresholdScale.toDbfs(101))
    }

    @Test
    fun `dBFS endpoints midpoints and slider values round trip exactly`() {
        assertEquals(0, ThresholdScale.fromDbfs(-70f))
        assertEquals(50, ThresholdScale.fromDbfs(-45f))
        assertEquals(100, ThresholdScale.fromDbfs(-15f))
        assertEquals(25, ThresholdScale.fromDbfs(-57.5f))
        assertEquals(75, ThresholdScale.fromDbfs(-30f))

        (0..100).forEach { level ->
            assertEquals(level, ThresholdScale.fromDbfs(ThresholdScale.toDbfs(level)))
        }
    }
}
