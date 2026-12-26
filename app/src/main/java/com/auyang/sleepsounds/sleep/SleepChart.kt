package com.auyang.sleepsounds.sleep

import androidx.room.Entity
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToLong

enum class Stage(val title: String) {
    AWAKE("清醒"), REM("快速眼动"), LIGHT("浅睡"), DEEP("深睡")
}

@Entity(tableName = "sleep_stages", primaryKeys = ["recordMs", "startMs"])
data class StageSpan(
    val recordMs: Long,
    val startMs: Long,
    val endMs: Long,
    val stage: Stage,
    val source: String = "huawei_screenshot",
)

data class Band(val stage: Stage, val pixels: Int)

data class Chart(
    val bands: List<Band>,
    val startClock: String?,
    val endClock: String?,
    val startDate: String?,
    val endDate: String?,
) {
    // The chart covers elapsed time including waking, unlike the sleep total at the top.
    fun spans(date: LocalDate, start: LocalTime, end: LocalTime, zone: ZoneId): List<StageSpan> {
        val from = date.atTime(start).atZone(zone).toInstant().toEpochMilli()
        val until = (if (end < start) date.plusDays(1) else date)
            .atTime(end).atZone(zone).toInstant().toEpochMilli()
        val minutes = (until - from) / 60_000
        if (minutes !in 1..1200) return emptyList()
        val width = bands.sumOf { it.pixels }
        var x = 0
        var boundary = from
        val result = mutableListOf<StageSpan>()
        for (band in bands) {
            x += band.pixels
            val next = from + (minutes.toDouble() * x / width).roundToLong() * 60_000
            if (next <= boundary) continue
            val previous = result.lastOrNull()
            if (previous?.stage == band.stage) {
                result[result.lastIndex] = previous.copy(endMs = next)
            } else {
                result += StageSpan(from, boundary, next, band.stage)
            }
            boundary = next
        }
        return result
    }

    fun suggestedDate(sessionMs: Long, zone: ZoneId): LocalDate {
        val reference = Instant.ofEpochMilli(sessionMs).atZone(zone)
        val label = startDate
        if (label != null) {
            val dates = (reference.year - 1..reference.year + 1).mapNotNull { year ->
                runCatching { LocalDate.parse("$year-$label") }.getOrNull()
            }
            dates.minByOrNull { abs(it.toEpochDay() - reference.toLocalDate().toEpochDay()) }
                ?.let { return it }
        }
        val clock = startClock?.let(LocalTime::parse) ?: return reference.toLocalDate()
        return (-1L..1L).map { reference.toLocalDate().plusDays(it) }
            .minBy { abs(it.atTime(clock).atZone(zone).toInstant().toEpochMilli() - sessionMs) }
    }
}

fun List<StageSpan>.relativeTo(origin: Long, duration: Long): List<StageSpan> =
    filter { it.endMs > origin && it.startMs < origin + duration }
        .map { it.copy(startMs = it.startMs - origin, endMs = it.endMs - origin) }
