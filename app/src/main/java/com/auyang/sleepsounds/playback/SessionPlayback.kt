package com.auyang.sleepsounds.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SessionPlayback(
    context: Context,
    playbackStateCallback: (Boolean) -> Unit = {},
    private val progressCallback: (Long?) -> Unit = {},
) {
    private val appContext = context.applicationContext
    private val player: ExoPlayer = ExoPlayer.Builder(appContext).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val stateReporter = PlaybackStateReporter(playbackStateCallback)
    private var activeChunks: List<AudioChunkEntity> = emptyList()
    private var activeSegments: List<PlaybackSegment> = emptyList()
    private var progressJob: Job? = null
    private var playbackSpeed = 1f

    init {
        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    stateReporter.update(isPlaying)
                    if (isPlaying) {
                        startProgressUpdates()
                    } else {
                        reportProgress()
                        progressJob?.cancel()
                    }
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
        activeChunks = ordered
        activeSegments = FilteredPlaybackPlan.segments(ordered, events)
        val items = activeSegments.mapNotNull { segment ->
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
        player.setPlaybackSpeed(playbackSpeed)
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

    fun setPlaybackSpeed(speed: Float): Float {
        val clamped = PlaybackSpeed.clamp(speed)
        playbackSpeed = clamped
        player.setPlaybackSpeed(clamped)
        return clamped
    }

    fun resume(): Boolean {
        if (activeSegments.isEmpty()) return false
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0, 0)
        }
        player.play()
        return true
    }

    fun clear() {
        player.pause()
        player.clearMediaItems()
        activeChunks = emptyList()
        activeSegments = emptyList()
        progressCallback(null)
    }

    fun currentSessionTimeMs(): Long? {
        val mediaIndex = player.currentMediaItemIndex
        val segment = activeSegments.getOrNull(mediaIndex) ?: return null
        return FilteredPlaybackPlan.sessionTimeAt(
            chunks = activeChunks,
            segment = segment,
            positionInSegmentMs = player.currentPosition,
        )
    }

    fun seekToSessionTime(sessionTimeMs: Long): Boolean {
        val target = FilteredPlaybackPlan.seekTarget(
            chunks = activeChunks,
            segments = activeSegments,
            sessionTimeMs = sessionTimeMs,
        ) ?: return false
        player.seekTo(target.mediaItemIndex, target.positionInSegmentMs)
        progressCallback(target.sessionTimeMs)
        return true
    }

    fun release() {
        progressJob?.cancel()
        scope.cancel()
        player.release()
    }

    private fun startProgressUpdates() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                reportProgress()
                delay(100)
            }
        }
    }

    private fun reportProgress() {
        progressCallback(currentSessionTimeMs())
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
