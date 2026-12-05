package com.auyang.sleepsounds.audio

import kotlin.math.roundToInt

object ThresholdScale {
    private const val MIN_DBFS = -70f
    private const val MID_DBFS = -45f
    private const val MAX_DBFS = -15f

    fun toDbfs(level: Int): Float {
        val clamped = level.coerceIn(0, 100)
        return if (clamped <= 50) {
            MIN_DBFS + (MID_DBFS - MIN_DBFS) * (clamped / 50f)
        } else {
            MID_DBFS + (MAX_DBFS - MID_DBFS) * ((clamped - 50) / 50f)
        }
    }

    fun fromDbfs(dbfs: Float): Int {
        val clamped = dbfs.coerceIn(MIN_DBFS, MAX_DBFS)
        val value = if (clamped <= MID_DBFS) {
            50f * (clamped - MIN_DBFS) / (MID_DBFS - MIN_DBFS)
        } else {
            50f + 50f * (clamped - MID_DBFS) / (MAX_DBFS - MID_DBFS)
        }
        return value.roundToInt().coerceIn(0, 100)
    }
}

data class LevelFrame(
    val timeMs: Long,
    val rmsDbfs: Float,
)

data class SoundEvent(
    val startMs: Long,
    val endMs: Long,
    val peakDbfs: Float,
)

data class DetectionConfig(
    val frameMs: Long = 30,
    val onsetFrames: Int = 10,
    val mergeGapMs: Long = 5_000,
    val leadMs: Long = 2_000,
    val tailMs: Long = 1_500,
)

class EventDetector(
    private val config: DetectionConfig = DetectionConfig(),
) {
    fun detect(frames: List<LevelFrame>, thresholdDbfs: Float): List<SoundEvent> =
        detect(
            frameCount = frames.size,
            timeAt = { frames[it].timeMs },
            levelAt = { frames[it].rmsDbfs },
            thresholdDbfs = thresholdDbfs,
        )

    fun detect(
        timesMs: LongArray,
        levelsDbfs: FloatArray,
        thresholdDbfs: Float,
    ): List<SoundEvent> {
        require(timesMs.size == levelsDbfs.size) {
            "Timestamp and level arrays must have the same size"
        }
        return detect(
            frameCount = timesMs.size,
            timeAt = { timesMs[it] },
            levelAt = { levelsDbfs[it] },
            thresholdDbfs = thresholdDbfs,
        )
    }

    private fun detect(
        frameCount: Int,
        timeAt: (Int) -> Long,
        levelAt: (Int) -> Float,
        thresholdDbfs: Float,
    ): List<SoundEvent> {
        if (frameCount == 0) return emptyList()

        val rawEvents = findRawEvents(frameCount, timeAt, levelAt, thresholdDbfs)
        val mergedEvents = merge(rawEvents)
        val sessionStartMs = timeAt(0)
        val sessionEndMs = timeAt(frameCount - 1) + config.frameMs

        return mergedEvents.mapIndexed { index, event ->
            val previousEndMs = mergedEvents.getOrNull(index - 1)?.endMs
            val nextStartMs = mergedEvents.getOrNull(index + 1)?.startMs
            val leadMs = previousEndMs?.let { previousEnd ->
                config.leadMs.coerceAtMost((event.startMs - previousEnd) / 2)
            } ?: config.leadMs
            val tailMs = nextStartMs?.let { nextStart ->
                config.tailMs.coerceAtMost((nextStart - event.endMs) / 2)
            } ?: config.tailMs
            val paddedStart = (event.startMs - leadMs).coerceAtLeast(sessionStartMs)
            val paddedEnd = (event.endMs + tailMs).coerceAtMost(sessionEndMs)
            SoundEvent(paddedStart, paddedEnd, event.peakDbfs)
        }
    }

    private fun findRawEvents(
        frameCount: Int,
        timeAt: (Int) -> Long,
        levelAt: (Int) -> Float,
        thresholdDbfs: Float,
    ): List<SoundEvent> {
        val events = mutableListOf<SoundEvent>()
        var startMs: Long? = null
        var endMs = 0L
        var samplesAboveThreshold = 0
        var peakDbfs = Float.NEGATIVE_INFINITY
        var previousFrameTimeMs: Long? = null

        fun finishCurrentEvent() {
            val currentStart = startMs
            if (currentStart != null && samplesAboveThreshold >= config.onsetFrames) {
                events += SoundEvent(
                    startMs = currentStart,
                    endMs = endMs,
                    peakDbfs = peakDbfs,
                )
            }
            startMs = null
            samplesAboveThreshold = 0
            peakDbfs = Float.NEGATIVE_INFINITY
        }

        repeat(frameCount) { index ->
            val frameTimeMs = timeAt(index)
            val frameDbfs = levelAt(index)
            val previousTime = previousFrameTimeMs
            if (previousTime != null && frameTimeMs - previousTime > config.frameMs) {
                finishCurrentEvent()
            }
            val isAboveThreshold = frameDbfs > thresholdDbfs
            if (isAboveThreshold) {
                if (startMs == null) startMs = frameTimeMs
                samplesAboveThreshold += 1
                endMs = frameTimeMs + config.frameMs
                peakDbfs = maxOf(peakDbfs, frameDbfs)
            } else {
                finishCurrentEvent()
            }
            previousFrameTimeMs = frameTimeMs
        }
        finishCurrentEvent()
        return events
    }

    private fun merge(events: List<SoundEvent>): List<SoundEvent> {
        if (events.isEmpty()) return emptyList()

        val merged = mutableListOf(events.first())
        events.drop(1).forEach { event ->
            val previous = merged.last()
            if (event.startMs - previous.endMs <= config.mergeGapMs) {
                merged[merged.lastIndex] = previous.copy(
                    endMs = event.endMs,
                    peakDbfs = maxOf(previous.peakDbfs, event.peakDbfs),
                )
            } else {
                merged += event
            }
        }
        return merged
    }

}
