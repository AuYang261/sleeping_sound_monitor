package com.auyang.sleepsounds.waveform

import com.auyang.sleepsounds.audio.WaveformEnvelopeSmoother

class WaveformData(
    val timesMs: LongArray,
    val levelsDbfs: FloatArray,
) {
    init {
        require(timesMs.size == levelsDbfs.size) {
            "Timestamp and level arrays must have the same size"
        }
        for (index in 1 until timesMs.size) {
            require(timesMs[index] >= timesMs[index - 1]) {
                "Waveform timestamps must be sorted"
            }
        }
    }

    val smoothedLevelsDbfs: FloatArray =
        WaveformEnvelopeSmoother.smooth(timesMs, levelsDbfs)

    fun visibleIndexRange(startMs: Long, endMs: Long): IntRange {
        if (timesMs.isEmpty() || endMs < startMs) return IntRange.EMPTY
        val first = lowerBound(startMs)
        val lastExclusive = upperBound(endMs)
        return if (first >= lastExclusive) IntRange.EMPTY else first..(lastExclusive - 1)
    }

    private fun lowerBound(value: Long): Int {
        var low = 0
        var high = timesMs.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (timesMs[middle] < value) low = middle + 1 else high = middle
        }
        return low
    }

    private fun upperBound(value: Long): Int {
        var low = 0
        var high = timesMs.size
        while (low < high) {
            val middle = (low + high) ushr 1
            if (timesMs[middle] <= value) low = middle + 1 else high = middle
        }
        return low
    }
}
