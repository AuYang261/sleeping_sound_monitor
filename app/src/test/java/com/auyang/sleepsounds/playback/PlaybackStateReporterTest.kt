package com.auyang.sleepsounds.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackStateReporterTest {
    @Test
    fun `reports only state changes`() {
        val reported = mutableListOf<Boolean>()
        val reporter = PlaybackStateReporter { reported += it }

        reporter.update(true)
        reporter.update(true)
        reporter.update(false)
        reporter.update(false)
        reporter.update(true)

        assertEquals(listOf(true, false, true), reported)
    }

    @Test
    fun `first false state is reported`() {
        val reported = mutableListOf<Boolean>()
        val reporter = PlaybackStateReporter { reported += it }

        reporter.update(false)

        assertEquals(listOf(false), reported)
    }
}
