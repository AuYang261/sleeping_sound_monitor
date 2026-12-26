package com.auyang.sleepsounds.sleep

import com.auyang.sleepsounds.waveform.WaveformData

data class SoundWindow(val observedMs: Long, val aboveMs: Long, val peak: Float?)

class SoundComparison(private val waveform: WaveformData, private val threshold: Float) {
    // Use the displayed signal directly. Playback padding, merged silences and
    // missing chunks must not contribute to time above threshold.
    fun measure(start: Long, end: Long): SoundWindow {
        var observed = 0L
        var above = 0L
        var peak: Float? = null
        val times = waveform.timesMs
        for (i in waveform.visibleIndexRange(start - 29, end - 1)) {
            val level = waveform.smoothedLevelsDbfs[i]
            val until = minOf(times[i] + 30, times.getOrNull(i + 1) ?: end, end)
            val length = until - maxOf(times[i], start)
            if (length <= 0 || !level.isFinite()) continue
            observed += length
            if (level >= threshold) above += length
            peak = maxOf(peak ?: level, level)
        }
        return SoundWindow(observed, above, peak)
    }

    fun byStage(spans: List<StageSpan>): Map<Stage, SoundWindow> {
        val result = mutableMapOf<Stage, SoundWindow>()
        for (span in spans) {
            val window = measure(span.startMs, span.endMs)
            val old = result[span.stage]
            result[span.stage] = if (old == null) window else SoundWindow(
                old.observedMs + window.observedMs, old.aboveMs + window.aboveMs,
                listOfNotNull(old.peak, window.peak).maxOrNull(),
            )
        }
        return result
    }
}
