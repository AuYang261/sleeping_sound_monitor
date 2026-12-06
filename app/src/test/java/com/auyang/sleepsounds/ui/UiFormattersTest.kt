package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.audio.SoundEvent
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test
    fun `event duration stays readable for long continuous sounds`() {
        assertEquals("59 秒", UiFormatters.eventDuration(59_000))
        assertEquals("1 分 29 秒", UiFormatters.eventDuration(89_000))
        assertEquals("2 小时 3 分", UiFormatters.eventDuration(7_380_000))
    }

    @Test
    fun `playback position is a clamped session clock`() {
        assertEquals("--:--:--", UiFormatters.playbackPosition(null, 3_600_000))
        assertEquals("00:00:00", UiFormatters.playbackPosition(0, 3_600_000))
        assertEquals("01:02:03", UiFormatters.playbackPosition(3_723_000, 4_000_000))
        assertEquals("01:00:00", UiFormatters.playbackPosition(3_723_000, 3_600_000))
    }

    @Test
    fun `absolute playback time adds the recording offset`() {
        val startedAt = java.time.OffsetDateTime
            .parse("2026-12-05T23:59:50+08:00")
            .toInstant()
            .toEpochMilli()

        assertEquals(
            "12月6日 00:00:05",
            UiFormatters.absolutePlaybackTime(
                startedAtEpochMs = startedAt,
                playheadMs = 15_000,
                zoneId = ZoneId.of("Asia/Shanghai"),
            ),
        )
    }

    @Test
    fun `current event duration uses the event containing the playhead`() {
        val events = listOf(
            SoundEvent(startMs = 3_000, endMs = 9_000, peakDbfs = -20f),
            SoundEvent(startMs = 12_000, endMs = 18_000, peakDbfs = -18f),
        )

        assertEquals(6_000L, UiFormatters.currentEventDurationMs(6_000, events))
        assertNull(UiFormatters.currentEventDurationMs(10_000, events))
    }
}
