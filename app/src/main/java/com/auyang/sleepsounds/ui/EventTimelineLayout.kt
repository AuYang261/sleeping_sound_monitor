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

    fun curveFromAudio(
        waveform: WaveformData?,
        viewport: WaveformViewport,
        columns: Int,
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
            var minimum = Float.POSITIVE_INFINITY
            var maximum = Float.NEGATIVE_INFINITY
            for (candidate in (index - radius)..(index + radius)) {
                if (candidate in levelsDbfs.indices) {
                    val level = levelsDbfs[candidate]
                    sum += level
                    minimum = minOf(minimum, level)
                    maximum = maxOf(maximum, level)
                    count += 1
                }
            }
            if (count <= 2) {
                (sum / count).toFloat()
            } else {
                ((sum - minimum - maximum) / (count - 2)).toFloat()
            }
        }
    }

}
