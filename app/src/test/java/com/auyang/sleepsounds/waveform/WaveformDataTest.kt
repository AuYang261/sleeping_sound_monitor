package com.auyang.sleepsounds.waveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WaveformDataTest {
    @Test
    fun `visible range uses binary search across eight hours`() {
        val times = longArrayOf(
            0,
            2 * 60 * 60 * 1_000L,
            3 * 60 * 60 * 1_000L,
            8 * 60 * 60 * 1_000L,
        )
        val waveform = WaveformData(
            timesMs = times,
            levelsDbfs = floatArrayOf(-70f, -55f, -20f, -60f),
        )

        assertEquals(
            1..2,
            waveform.visibleIndexRange(
                startMs = 2 * 60 * 60 * 1_000L,
                endMs = 4 * 60 * 60 * 1_000L,
            ),
        )
    }

    @Test
    fun `empty visible range is returned outside the recording`() {
        val waveform = WaveformData(
            timesMs = longArrayOf(1_000, 2_000),
            levelsDbfs = floatArrayOf(-40f, -30f),
        )

        assertEquals(
            IntRange.EMPTY,
            waveform.visibleIndexRange(5_000, 9_000),
        )
    }

    @Test
    fun `mismatched arrays are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            WaveformData(longArrayOf(0, 1), floatArrayOf(-30f))
        }
    }

    @Test
    fun `out of order timestamps are rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            WaveformData(
                timesMs = longArrayOf(0, 2_000, 1_000),
                levelsDbfs = floatArrayOf(-40f, -30f, -20f),
            )
        }
    }
}
