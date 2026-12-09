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
                curve[column] = maxOf(curve[column], waveform.smoothedLevelsDbfs[index])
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

}
