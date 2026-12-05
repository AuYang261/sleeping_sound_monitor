package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformViewport

data class VisibleEventBar(
    val startMs: Long,
    val endMs: Long,
    val startFraction: Float,
    val endFraction: Float,
    val peakDbfs: Float,
)

object EventTimelineLayout {
    private const val MAX_EVENT_SOURCE_POINTS = 8_192
    private const val SAMPLES_PER_COLUMN = 8
    private const val FLOOR_DBFS = -70f

    fun visibleBars(
        events: List<SoundEvent>,
        viewport: WaveformViewport,
    ): List<VisibleEventBar> = events.mapNotNull { event ->
        val startMs = maxOf(event.startMs, viewport.startMs)
        val endMs = minOf(event.endMs, viewport.endMs)
        if (endMs <= startMs) {
            null
        } else {
            VisibleEventBar(
                startMs = startMs,
                endMs = endMs,
                startFraction = (startMs - viewport.startMs).toFloat() / viewport.durationMs,
                endFraction = (endMs - viewport.startMs).toFloat() / viewport.durationMs,
                peakDbfs = event.peakDbfs,
            )
        }
    }

    fun eventProfile(
        waveform: WaveformData,
        eventStartMs: Long,
        eventEndMs: Long,
        columns: Int,
    ): FloatArray {
        require(columns > 0) { "Event profile columns must be positive" }
        val profile = FloatArray(columns) { FLOOR_DBFS }
        if (eventEndMs <= eventStartMs) return profile
        val visible = waveform.visibleIndexRange(eventStartMs, eventEndMs)
        if (visible.isEmpty()) return profile

        val visibleCount = visible.last - visible.first + 1
        val stride = if (visibleCount <= MAX_EVENT_SOURCE_POINTS) {
            1
        } else {
            (
                visibleCount.toDouble() /
                    (columns.toDouble() * SAMPLES_PER_COLUMN)
                ).toInt().coerceAtLeast(1)
        }
        var index = visible.first
        val eventDuration = eventEndMs - eventStartMs
        while (index <= visible.last) {
            val fraction = (waveform.timesMs[index] - eventStartMs).toDouble() / eventDuration
            val column = (fraction * columns).toInt().coerceIn(0, columns - 1)
            profile[column] = maxOf(profile[column], waveform.levelsDbfs[index])
            index += stride
        }
        return profile
    }
}
