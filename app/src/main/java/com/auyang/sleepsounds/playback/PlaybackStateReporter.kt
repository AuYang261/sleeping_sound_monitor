package com.auyang.sleepsounds.playback

class PlaybackStateReporter(
    private val callback: (Boolean) -> Unit,
) {
    private var lastReported: Boolean? = null

    fun update(isPlaying: Boolean) {
        if (lastReported == isPlaying) return
        lastReported = isPlaying
        callback(isPlaying)
    }
}
