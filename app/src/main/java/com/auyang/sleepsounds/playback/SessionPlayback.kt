package com.auyang.sleepsounds.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File

class SessionPlayback(
    context: Context,
    playbackStateCallback: (Boolean) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val player: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private val stateReporter = PlaybackStateReporter(playbackStateCallback)

    init {
        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    stateReporter.update(isPlaying)
                }
            },
        )
    }

    fun playEvents(
        chunks: List<AudioChunkEntity>,
        events: List<SoundEvent>,
    ): Int {
        val ordered = chunks.sortedBy { it.startMs }
        val chunksByIndex = ordered.associateBy { it.chunkIndex }
        val items = FilteredPlaybackPlan.segments(ordered, events).mapNotNull { segment ->
            val chunk = chunksByIndex[segment.chunkIndex] ?: return@mapNotNull null
            MediaItem.Builder()
                .setUri(chunkUri(chunk))
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(segment.startMs)
                        .setEndPositionMs(segment.endMs)
                        .build(),
                )
                .build()
        }
        if (items.isEmpty()) return 0
        player.setMediaItems(items)
        player.prepare()
        player.play()
        return items.size
    }

    fun playEvent(
        chunks: List<AudioChunkEntity>,
        event: SoundEvent,
    ): Int = playEvents(chunks, listOf(event))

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
