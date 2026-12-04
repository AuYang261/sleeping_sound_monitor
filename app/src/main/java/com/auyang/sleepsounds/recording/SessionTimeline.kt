package com.auyang.sleepsounds.recording

class SessionTimeline(private val startedAtEpochMs: Long) {
    fun nextChunkStartMs(lastRecordedEndMs: Long, nowEpochMs: Long): Long =
        maxOf(lastRecordedEndMs, (nowEpochMs - startedAtEpochMs).coerceAtLeast(0))
}
