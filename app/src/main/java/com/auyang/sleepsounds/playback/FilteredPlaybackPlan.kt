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
}
