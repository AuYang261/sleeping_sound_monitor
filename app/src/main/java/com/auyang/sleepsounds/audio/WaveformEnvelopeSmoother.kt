package com.auyang.sleepsounds.audio

object WaveformEnvelopeSmoother {
    private const val DEFAULT_FRAME_MS = 30L
    private const val DEFAULT_WINDOW_MS = 300L

    fun smooth(
        frames: List<LevelFrame>,
        frameMs: Long = DEFAULT_FRAME_MS,
        windowMs: Long = DEFAULT_WINDOW_MS,
    ): List<LevelFrame> {
        if (frames.isEmpty()) return emptyList()
        val smoothed = smooth(
            timesMs = LongArray(frames.size) { frames[it].timeMs },
            levelsDbfs = FloatArray(frames.size) { frames[it].rmsDbfs },
            frameMs = frameMs,
            windowMs = windowMs,
        )
        return frames.mapIndexed { index, frame ->
            LevelFrame(frame.timeMs, smoothed[index])
        }
    }

    fun smooth(
        timesMs: LongArray,
        levelsDbfs: FloatArray,
        frameMs: Long = DEFAULT_FRAME_MS,
        windowMs: Long = DEFAULT_WINDOW_MS,
    ): FloatArray {
        require(timesMs.size == levelsDbfs.size) {
            "Timestamp and level arrays must have the same size"
        }
        if (timesMs.isEmpty()) return FloatArray(0)
        val radius = (windowMs / (2 * frameMs.coerceAtLeast(1))).toInt().coerceAtLeast(1)
        val result = FloatArray(levelsDbfs.size)
        var runStart = 0
        for (index in 1..timesMs.size) {
            val runEnded = index == timesMs.size ||
                timesMs[index] - timesMs[index - 1] > frameMs
            if (!runEnded) continue
            for (frame in runStart until index) {
                var sum = 0.0
                var minimum = Float.POSITIVE_INFINITY
                var maximum = Float.NEGATIVE_INFINITY
                var count = 0
                for (candidate in (frame - radius)..(frame + radius)) {
                    if (candidate !in runStart until index) continue
                    val level = levelsDbfs[candidate]
                    sum += level
                    minimum = minOf(minimum, level)
                    maximum = maxOf(maximum, level)
                    count += 1
                }
                result[frame] = if (count <= 2) {
                    (sum / count).toFloat()
                } else {
                    ((sum - minimum - maximum) / (count - 2)).toFloat()
                }
            }
            runStart = index
        }
        return result
    }
}
