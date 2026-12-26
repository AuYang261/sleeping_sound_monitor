package com.auyang.sleepsounds.sleep

import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class HuaweiChartReaderTest {
    @Test fun stageMeasuresExcludeMissingAudioAndSplitFrames() {
        val signal = com.auyang.sleepsounds.waveform.WaveformData(
            longArrayOf(0, 30, 60000, 60030), floatArrayOf(-20f, -20f, -60f, -60f),
        )
        val comparison = SoundComparison(signal, -45f)
        assertEquals(SoundWindow(90, 45, -20f), comparison.measure(15, 60045))
        assertEquals(SoundWindow(0, 0, null), comparison.measure(60, 60000))
        val totals = comparison.byStage(listOf(
            StageSpan(0, 0, 45, Stage.DEEP), StageSpan(0, 45, 60060, Stage.LIGHT),
        ))
        assertEquals(45L, totals.getValue(Stage.DEEP).observedMs)
        assertEquals(15L, totals.getValue(Stage.LIGHT).aboveMs)
    }

    @Test fun readsBandsWithoutCaptionsAndRejectsUnrelatedImage() {
        val w = 1000
        val rgb = IntArray(w * 900) { 0xffffff }
        val reader = HuaweiChartReader(w, 900, rgb)
        assertThrows(IllegalArgumentException::class.java) { reader.read() }
        val colors = listOf(0xf3bd4d, 0xe78286, 0xbc71da, 0x8739e7)
        val expected = listOf(2, 3, 2, 0, 1, 2)
        expected.forEachIndexed { index, row ->
            val y = 175 + row * 89
            for (i in y - 33..y + 33) {
                val start = i * w + 50 + index * 150
                rgb.fill(colors[row], start, start + 150)
            }
        }
        assertEquals(expected, reader.read().bands.map { it.stage.ordinal })
        assertNull(reader.read().startClock)
        for (y in 0 until 900) rgb.fill(0xffffff, y * w + 400, y * w + 500)
        assertThrows(IllegalArgumentException::class.java) { reader.read() }
    }

    @Test fun overnightAndYearBoundary() {
        val chart = Chart(listOf(Band(Stage.DEEP, 1), Band(Stage.LIGHT, 2)), "23:00", "05:00", "12-31", "01-01")
        val zone = ZoneOffset.UTC
        val date = chart.suggestedDate(0L, zone)
        assertEquals(LocalDate.of(1969, 12, 31), date)
        val spans = chart.spans(date, LocalTime.of(23, 0), LocalTime.of(5, 0), zone)
        assertEquals(3600000L, spans.first().endMs)
        assertEquals(18000000L, spans.last().endMs)
        assertEquals(1, spans.relativeTo(3600000, 60000).size)
        assertTrue(spans.relativeTo(18000000L, 3600000).isEmpty())
    }

    // Optional private fixture, kept out of source control and the APK.
    @Test fun mate70DayView() {
        val path = System.getenv("SLEEP_SCREENSHOT")
        assumeTrue(!path.isNullOrBlank())
        val src = File(path!!).readBytes()
        for (w in listOf(1216, 1080, 810)) {
            val h = 2688 * w / 1216
            val rgb = IntArray(w * h) { i ->
                val pos = (i % w * 1216 / w + i / w * 2688 / h * 1216) * 3
                ((src[pos].toInt() and 255) shl 16) or
                    ((src[pos + 1].toInt() and 255) shl 8) or (src[pos + 2].toInt() and 255)
            }
            val chart = HuaweiChartReader(w, h, rgb).read()
            val spans = chart.spans(LocalDate.of(2026, 12, 13), LocalTime.of(1, 37), LocalTime.of(10, 1), ZoneOffset.UTC)
            val totals = Stage.entries.map { type -> spans.filter { it.stage == type }.sumOf { it.endMs - it.startMs } / 60000 }
            println("$w ${chart.startDate} ${chart.startClock} ${chart.endDate} ${chart.endClock} $totals " +
                spans.filter { it.stage == Stage.AWAKE }.map { (it.startMs / 60000) % 1440 })
            assertEquals(2, spans.count { it.stage == Stage.AWAKE })
            totals.zip(listOf(8, 118, 223, 155)).forEach { (value, expected) ->
                assertEquals(expected.toDouble(), value.toDouble(), 5.0)
            }
            assertEquals("01:37", chart.startClock)
            assertEquals("10:01", chart.endClock)
            assertEquals("12-13", chart.startDate)
            assertEquals("12-13", chart.endDate)
        }
    }
}
