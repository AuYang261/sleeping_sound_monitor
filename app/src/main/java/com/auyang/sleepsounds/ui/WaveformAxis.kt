package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformViewport

data class WaveformAxis(
    val minDbfs: Float,
    val maxDbfs: Float,
) {
    init {
        require(maxDbfs > minDbfs) { "Waveform axis must have a positive span" }
    }

    val spanDbfs: Float
        get() = maxDbfs - minDbfs

    fun dbfsToY(dbfs: Float, heightPx: Float): Float {
        val fraction = ((maxDbfs - dbfs) / spanDbfs).coerceIn(0f, 1f)
        return fraction * heightPx
    }

    fun yToDbfs(y: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return minDbfs
        val fraction = (y / heightPx).coerceIn(0f, 1f)
        return maxDbfs - fraction * spanDbfs
    }

    companion object {
        private const val DEFAULT_MIN_DBFS = -70f
        private const val DEFAULT_MAX_DBFS = 0f
        private const val MINIMUM_SPAN_DBFS = 10f
        private const val MAX_AXIS_COLUMNS = 4_096

        fun fromWaveform(waveform: WaveformData?): WaveformAxis {
            if (waveform == null || waveform.levelsDbfs.isEmpty()) {
                return WaveformAxis(DEFAULT_MIN_DBFS, DEFAULT_MAX_DBFS)
            }
            val startMs = waveform.timesMs.first()
            val endMs = (waveform.timesMs.last() + 30L).coerceAtLeast(startMs + 1L)
            val viewport = WaveformViewport(startMs, endMs)
            val columns = waveform.levelsDbfs.size
                .coerceAtMost(MAX_AXIS_COLUMNS)
                .coerceAtLeast(8)
            val curve = EventTimelineLayout.curveFromAudio(waveform, viewport, columns)
            val smoothed = EventTimelineLayout.smoothForDisplay(
                levelsDbfs = curve,
                columnDurationMs = viewport.durationMs.toDouble() / columns,
            )
            return fromLevels(smoothed)
        }

        fun fromLevels(levelsDbfs: FloatArray): WaveformAxis {
            var observedMin = Float.POSITIVE_INFINITY
            var observedMax = Float.NEGATIVE_INFINITY
            levelsDbfs.forEach { level ->
                if (level.isFinite()) {
                    observedMin = minOf(observedMin, level)
                    observedMax = maxOf(observedMax, level)
                }
            }
            if (!observedMin.isFinite() || !observedMax.isFinite()) {
                return WaveformAxis(DEFAULT_MIN_DBFS, DEFAULT_MAX_DBFS)
            }

            val observedSpan = observedMax - observedMin
            if (observedSpan < MINIMUM_SPAN_DBFS) {
                val center = (observedMin + observedMax) / 2f
                return WaveformAxis(
                    minDbfs = (center - MINIMUM_SPAN_DBFS / 2f).coerceAtLeast(DEFAULT_MIN_DBFS),
                    maxDbfs = (center + MINIMUM_SPAN_DBFS / 2f).coerceAtMost(DEFAULT_MAX_DBFS),
                )
            }

            val padding = observedSpan * 0.1f
            return WaveformAxis(
                minDbfs = (observedMin - padding).coerceAtLeast(DEFAULT_MIN_DBFS),
                maxDbfs = (observedMax + padding).coerceAtMost(DEFAULT_MAX_DBFS),
            )
        }
    }
}
