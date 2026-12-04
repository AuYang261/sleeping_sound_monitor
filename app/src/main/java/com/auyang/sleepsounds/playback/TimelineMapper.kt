package com.auyang.sleepsounds.playback

import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity

data class PlaybackTarget(
    val chunkIndex: Int,
    val seekMs: Long,
)

object TimelineMapper {
    fun locate(chunks: List<AudioChunkEntity>, sessionMs: Long): PlaybackTarget? {
        if (sessionMs < 0) return null
        val chunk = chunks
            .sortedBy { it.startMs }
            .firstOrNull { candidate ->
                sessionMs >= candidate.startMs &&
                    sessionMs < candidate.startMs + candidate.durationMs
            }
            ?: return null
        return PlaybackTarget(
            chunkIndex = chunk.chunkIndex,
            seekMs = sessionMs - chunk.startMs,
        )
    }

    fun chunksForEvent(
        chunks: List<AudioChunkEntity>,
        event: SoundEvent,
    ): List<AudioChunkEntity> {
        if (event.endMs <= event.startMs) return emptyList()
        return chunks
            .sortedBy { it.startMs }
            .filter { chunk ->
                chunk.startMs < event.endMs &&
                    chunk.startMs + chunk.durationMs > event.startMs
            }
    }
}
