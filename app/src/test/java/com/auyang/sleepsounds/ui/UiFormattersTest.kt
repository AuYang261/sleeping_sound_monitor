package com.auyang.sleepsounds.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class UiFormattersTest {
    @Test
    fun `duration formats seconds minutes and hours`() {
        assertEquals("00:00:59", UiFormatters.duration(59_000))
        assertEquals("01:02:03", UiFormatters.duration(3_723_000))
        assertEquals("08:00:00", UiFormatters.duration(8 * 60 * 60 * 1_000L))
    }

    @Test
    fun `storage formats megabytes and gigabytes with no negative output`() {
        val megabyte = 1024L * 1024
        val gigabyte = 1024L * megabyte

        assertEquals("0 B", UiFormatters.storage(-1))
        assertEquals("500 MB", UiFormatters.storage(500 * megabyte))
        assertEquals("1.5 GB", UiFormatters.storage(gigabyte + gigabyte / 2))
    }
}
