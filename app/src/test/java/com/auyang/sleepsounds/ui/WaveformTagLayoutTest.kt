package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.waveform.WaveformViewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaveformTagLayoutTest {
    @Test
    fun `tag marker follows zoomed and panned viewport`() {
        val viewport = WaveformViewport(startMs = 4_000, endMs = 6_000)

        assertEquals(100f, requireNotNull(TagMarkerLayout.xFor(5_000, viewport, 200f)), 0.001f)
        assertEquals(0f, requireNotNull(TagMarkerLayout.xFor(4_000, viewport, 200f)), 0.001f)
        assertNull(TagMarkerLayout.xFor(3_999, viewport, 200f))
        assertNull(TagMarkerLayout.xFor(6_001, viewport, 200f))
    }

    @Test
    fun `clickable marker box stays inside waveform bounds`() {
        assertEquals(0f, TagMarkerLayout.boxLeft(3f, 32f, 200f), 0f)
        assertEquals(168f, TagMarkerLayout.boxLeft(199f, 32f, 200f), 0f)
    }

    @Test
    fun `tag label width follows text and stays within limit`() {
        assertEquals(38f, TagMarkerLayout.labelWidth(30f, 4f, 100f), 0f)
        assertEquals(100f, TagMarkerLayout.labelWidth(180f, 4f, 100f), 0f)
    }

    @Test
    fun `tag detail shows recording position in minutes and seconds`() {
        assertEquals("第 0 分 00 秒", TagMarkerLayout.positionText(0L))
        assertEquals("第 1 分 05 秒", TagMarkerLayout.positionText(65_900L))
        assertEquals("第 73 分 15 秒", TagMarkerLayout.positionText(4_395_000L))
    }
}
