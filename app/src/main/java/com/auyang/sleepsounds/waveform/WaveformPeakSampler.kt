package com.auyang.sleepsounds.waveform

data class WaveformPeakSample(
    val levelsDbfs: FloatArray,
    val sourcePointCount: Int,
)

object WaveformPeakSampler {
    const val MAX_SOURCE_POINTS = 8_192
    private const val COLUMN_FLOOR_DBFS = -70f

    fun sample(
        waveform: WaveformData,
        viewport: WaveformViewport,
        columns: Int,
    ): WaveformPeakSample {
        require(columns > 0) { "Waveform columns must be positive" }
        val peaks = FloatArray(columns) { COLUMN_FLOOR_DBFS }
        val visible = waveform.visibleIndexRange(viewport.startMs, viewport.endMs)
        if (visible.isEmpty()) {
            return WaveformPeakSample(peaks, sourcePointCount = 0)
        }

        val visibleCount = visible.last - visible.first + 1
        if (visibleCount <= MAX_SOURCE_POINTS) {
            addPeaks(
                timesMs = waveform.timesMs,
                levelsDbfs = waveform.levelsDbfs,
                indices = visible,
                viewport = viewport,
                columns = columns,
                peaks = peaks,
            )
            return WaveformPeakSample(peaks, sourcePointCount = visibleCount)
        }

        val overview = waveform.overviewSamples()
        addPeaks(
            timesMs = overview.timesMs,
            levelsDbfs = overview.levelsDbfs,
            indices = overview.timesMs.indices,
            viewport = viewport,
            columns = columns,
            peaks = peaks,
        )
        return WaveformPeakSample(peaks, sourcePointCount = overview.timesMs.size)
    }

    private fun addPeaks(
        timesMs: LongArray,
        levelsDbfs: FloatArray,
        indices: IntRange,
        viewport: WaveformViewport,
        columns: Int,
        peaks: FloatArray,
    ) {
        val lastColumn = columns - 1
        for (index in indices) {
            val timeMs = timesMs[index]
            if (timeMs !in viewport.startMs..viewport.endMs) continue
            val fraction = (timeMs - viewport.startMs).toDouble() / viewport.durationMs
            val column = (fraction * columns).toInt().coerceIn(0, lastColumn)
            peaks[column] = maxOf(peaks[column], levelsDbfs[index])
        }
    }
}
