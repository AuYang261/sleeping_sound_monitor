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
    val mergeGapMs: Long = 1_500,
    val leadMs: Long = 2_000,
    val tailMs: Long = 1_500,
    val maxEventMs: Long = 60_000,
)

class EventDetector(
    private val config: DetectionConfig = DetectionConfig(),
) {
    fun detect(frames: List<LevelFrame>, thresholdDbfs: Float): List<SoundEvent> {
        if (frames.isEmpty()) return emptyList()

        val rawEvents = findRawEvents(frames, thresholdDbfs)
        val mergedEvents = merge(rawEvents)
        val sessionStartMs = frames.first().timeMs
        val sessionEndMs = frames.last().timeMs + config.frameMs

        return mergedEvents.flatMap { event ->
            val paddedStart = (event.startMs - config.leadMs).coerceAtLeast(sessionStartMs)
            val paddedEnd = (event.endMs + config.tailMs).coerceAtMost(sessionEndMs)
            split(paddedStart, paddedEnd, event.peakDbfs)
        }
    }

    private fun findRawEvents(
        frames: List<LevelFrame>,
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

        frames.forEach { frame ->
            val previousTime = previousFrameTimeMs
            if (previousTime != null && frame.timeMs - previousTime > config.frameMs) {
                finishCurrentEvent()
            }
            val isAboveThreshold = frame.rmsDbfs > thresholdDbfs
            if (isAboveThreshold) {
                if (startMs == null) startMs = frame.timeMs
                samplesAboveThreshold += 1
                endMs = frame.timeMs + config.frameMs
                peakDbfs = maxOf(peakDbfs, frame.rmsDbfs)
            } else {
                finishCurrentEvent()
            }
            previousFrameTimeMs = frame.timeMs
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

    private fun split(startMs: Long, endMs: Long, peakDbfs: Float): List<SoundEvent> {
        if (endMs <= startMs) return emptyList()

        val result = mutableListOf<SoundEvent>()
        var eventStart = startMs
        while (eventStart < endMs) {
            val eventEnd = minOf(eventStart + config.maxEventMs, endMs)
            result += SoundEvent(eventStart, eventEnd, peakDbfs)
            eventStart = eventEnd
        }
        return result
    }
}
