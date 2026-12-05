package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformViewport
import kotlin.math.roundToInt

data class VisibleEventBar(
    val startMs: Long,
    val endMs: Long,
    val startFraction: Float,
    val endFraction: Float,
    val peakDbfs: Float,
)

object EventTimelineLayout {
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

    fun curveForDisplay(
        waveform: WaveformData?,
        viewport: WaveformViewport,
        columns: Int,
        eventBars: List<VisibleEventBar>,
    ): FloatArray {
        require(columns > 0) { "Curve columns must be positive" }
        val curve = FloatArray(columns) { FLOOR_DBFS }
        val hasSample = BooleanArray(columns)
        val visible = waveform?.visibleIndexRange(viewport.startMs, viewport.endMs)
        if (waveform != null && visible != null && !visible.isEmpty()) {
            val visibleCount = visible.last - visible.first + 1
            val maximumSamples = columns * SAMPLES_PER_COLUMN
            val stride = if (visibleCount <= maximumSamples) {
                1
            } else {
                (visibleCount + maximumSamples - 1) / maximumSamples
            }
            var index = visible.first
            while (index <= visible.last) {
                val fraction = (
                    (waveform.timesMs[index] - viewport.startMs).toDouble() /
                        viewport.durationMs
                    ).coerceIn(0.0, 1.0)
                val column = (fraction * (columns - 1)).roundToInt()
                curve[column] = maxOf(curve[column], waveform.levelsDbfs[index])
                hasSample[column] = true
                index += stride
            }
        }

        var previous = FLOOR_DBFS
        for (column in curve.indices) {
            if (hasSample[column]) {
                previous = curve[column]
            } else {
                curve[column] = previous
            }
        }
        for (bar in eventBars) {
            val start = (bar.startFraction * (columns - 1)).toInt().coerceIn(0, columns - 1)
            val end = (bar.endFraction * (columns - 1)).roundToInt().coerceIn(0, columns - 1)
            for (column in start..end) {
                curve[column] = maxOf(curve[column], bar.peakDbfs)
            }
        }
        return curve
    }

    fun smoothForDisplay(
        levelsDbfs: FloatArray,
        columnDurationMs: Double,
        windowMs: Long = 300,
    ): FloatArray {
        if (levelsDbfs.isEmpty() || columnDurationMs <= 0.0) return levelsDbfs
        val radius = (windowMs / (2.0 * columnDurationMs)).roundToInt().coerceAtLeast(1)
        return FloatArray(levelsDbfs.size) { index ->
            var sum = 0.0
            var count = 0
            for (candidate in (index - radius)..(index + radius)) {
                if (candidate in levelsDbfs.indices) {
                    sum += levelsDbfs[candidate]
                    count += 1
                }
            }
            (sum / count).toFloat()
        }
    }

    fun qualifyForDisplay(
        levelsDbfs: FloatArray,
        eventBars: List<VisibleEventBar>,
        thresholdDbfs: Float,
    ): FloatArray {
        if (levelsDbfs.isEmpty() || eventBars.isEmpty()) {
            return FloatArray(levelsDbfs.size) { index ->
                val level = levelsDbfs[index]
                minOf(level, thresholdDbfs - 0.5f)
            }
        }
        val maximumOutsideEvent = thresholdDbfs - 0.5f
        return FloatArray(levelsDbfs.size) { index ->
            val fraction = (index + 0.5f) / levelsDbfs.size
            val insideEvent = eventBars.any { bar ->
                fraction >= bar.startFraction && fraction < bar.endFraction
            }
            val level = levelsDbfs[index]
            if (insideEvent) level else minOf(level, maximumOutsideEvent)
        }
    }
}
