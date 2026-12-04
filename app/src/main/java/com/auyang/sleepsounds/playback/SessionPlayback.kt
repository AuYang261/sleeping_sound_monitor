package com.auyang.sleepsounds.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File
import kotlin.math.max
import kotlin.math.min

class SessionPlayback(context: Context) {
    private val appContext = context.applicationContext
    private val player: ExoPlayer = ExoPlayer.Builder(appContext).build()

    fun playFromSessionMs(
        chunks: List<AudioChunkEntity>,
        sessionMs: Long,
    ): PlaybackTarget? {
        val ordered = chunks.sortedBy { it.startMs }
        val target = TimelineMapper.locate(ordered, sessionMs) ?: return null
        val targetIndex = ordered.indexOfFirst { it.chunkIndex == target.chunkIndex }
        if (targetIndex < 0) return null
        val items = ordered.map { chunk ->
            MediaItem.fromUri(chunkUri(chunk))
        }
        player.setMediaItems(items, targetIndex, target.seekMs)
        player.prepare()
        player.play()
        return target
    }

    fun playEvent(
        chunks: List<AudioChunkEntity>,
        event: SoundEvent,
    ): List<AudioChunkEntity> {
        val included = TimelineMapper.chunksForEvent(chunks, event)
        if (included.isEmpty()) return emptyList()
        val items = included.mapNotNull { chunk ->
            val localStart = max(0, event.startMs - chunk.startMs)
            val localEnd = min(chunk.durationMs, event.endMs - chunk.startMs)
            if (localEnd <= localStart) return@mapNotNull null
            MediaItem.Builder()
                .setUri(chunkUri(chunk))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(localStart)
                        .setEndPositionMs(localEnd)
                        .setRelativeToDefaultPosition(true)
                        .build(),
                )
                .build()
        }
        if (items.isEmpty()) return emptyList()
        player.setMediaItems(items)
        player.prepare()
        player.play()
        return included
    }

    fun pause() {
        player.pause()
    }

    fun release() {
        player.release()
    }

    private fun chunkUri(chunk: AudioChunkEntity): Uri {
        val file = File(
            File(
                File(appContext.filesDir, "sleep_sessions"),
                chunk.sessionId.toString(),
            ),
            "full/${chunk.fileName}",
        )
        return Uri.fromFile(file)
    }
}
