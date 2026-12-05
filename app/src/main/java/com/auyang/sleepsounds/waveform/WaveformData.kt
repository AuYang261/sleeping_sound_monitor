package com.auyang.sleepsounds.waveform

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

    private val overview = buildOverview()

    fun visibleIndexRange(startMs: Long, endMs: Long): IntRange {
        if (timesMs.isEmpty() || endMs < startMs) return IntRange.EMPTY
        val first = lowerBound(startMs)
        val lastExclusive = upperBound(endMs)
        return if (first >= lastExclusive) IntRange.EMPTY else first..(lastExclusive - 1)
    }

    internal fun overviewSamples(): WaveformOverviewSamples = overview

    private fun buildOverview(): WaveformOverviewSamples {
        if (timesMs.isEmpty()) {
            return WaveformOverviewSamples(LongArray(0), FloatArray(0))
        }
        val bucketSize = (timesMs.size + WaveformPeakSampler.MAX_SOURCE_POINTS - 1) /
            WaveformPeakSampler.MAX_SOURCE_POINTS
        val bucketCount = (timesMs.size + bucketSize - 1) / bucketSize
        val overviewTimes = LongArray(bucketCount)
        val overviewLevels = FloatArray(bucketCount)
        repeat(bucketCount) { bucket ->
            val start = bucket * bucketSize
            val endExclusive = minOf(start + bucketSize, timesMs.size)
            var peak = Float.NEGATIVE_INFINITY
            for (index in start until endExclusive) {
                peak = maxOf(peak, levelsDbfs[index])
            }
            overviewTimes[bucket] = timesMs[(start + endExclusive - 1) / 2]
            overviewLevels[bucket] = peak
        }
        return WaveformOverviewSamples(overviewTimes, overviewLevels)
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

internal data class WaveformOverviewSamples(
    val timesMs: LongArray,
    val levelsDbfs: FloatArray,
)
