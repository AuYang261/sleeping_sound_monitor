package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import kotlin.math.max
import kotlin.math.min

data class PlaybackSegment(
    val chunkIndex: Int,
    val startMs: Long,
    val endMs: Long,
)

data class FilteredSeekTarget(
    val mediaItemIndex: Int,
    val positionInSegmentMs: Long,
    val sessionTimeMs: Long,
)

object FilteredPlaybackPlan {
    fun segments(
        chunks: List<AudioChunkEntity>,
        events: List<SoundEvent>,
    ): List<PlaybackSegment> {
        val orderedChunks = chunks.sortedBy { it.startMs }
        return events
            .sortedBy { it.startMs }
            .flatMap { event ->
                TimelineMapper.chunksForEvent(orderedChunks, event).mapNotNull { chunk ->
                    val startMs = max(0, event.startMs - chunk.startMs)
                    val endMs = min(chunk.durationMs, event.endMs - chunk.startMs)
                    if (endMs <= startMs) {
                        null
                    } else {
                        PlaybackSegment(chunk.chunkIndex, startMs, endMs)
                    }
                }
            }
    }

    fun sessionTimeAt(
        chunks: List<AudioChunkEntity>,
        segment: PlaybackSegment,
        positionInSegmentMs: Long,
    ): Long? {
        val chunk = chunks.firstOrNull { it.chunkIndex == segment.chunkIndex } ?: return null
        val localPosition = positionInSegmentMs.coerceIn(
            minimumValue = 0,
            maximumValue = segment.endMs - segment.startMs,
        )
        return chunk.startMs + segment.startMs + localPosition
    }

    fun seekTarget(
        chunks: List<AudioChunkEntity>,
        segments: List<PlaybackSegment>,
        sessionTimeMs: Long,
    ): FilteredSeekTarget? {
        if (segments.isEmpty()) return null
        val chunkByIndex = chunks.associateBy { it.chunkIndex }
        val timedSegments = segments.mapNotNull { segment ->
            val chunk = chunkByIndex[segment.chunkIndex] ?: return@mapNotNull null
            segment to (chunk.startMs + segment.startMs)
        }
        if (timedSegments.isEmpty()) return null

        timedSegments.forEachIndexed { index, (segment, startMs) ->
            val endMs = startMs + (segment.endMs - segment.startMs)
            when {
                sessionTimeMs < startMs -> return FilteredSeekTarget(
                    mediaItemIndex = index,
                    positionInSegmentMs = 0,
                    sessionTimeMs = startMs,
                )
                sessionTimeMs <= endMs -> {
                    val position = (sessionTimeMs - startMs).coerceIn(
                        0,
                        segment.endMs - segment.startMs,
                    )
                    return FilteredSeekTarget(
                        mediaItemIndex = index,
                        positionInSegmentMs = position,
                        sessionTimeMs = startMs + position,
                    )
                }
            }
        }
        val lastIndex = timedSegments.lastIndex
        val (lastSegment, lastStartMs) = timedSegments.last()
        return FilteredSeekTarget(
            mediaItemIndex = lastIndex,
            positionInSegmentMs = lastSegment.endMs - lastSegment.startMs,
            sessionTimeMs = lastStartMs + (lastSegment.endMs - lastSegment.startMs),
        )
    }
}
