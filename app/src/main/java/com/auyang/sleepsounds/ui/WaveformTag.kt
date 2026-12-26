package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.waveform.WaveformViewport

data class WaveformTag(
    val id: Long,
    val timeMs: Long,
    val name: String,
)

object TagMarkerLayout {
    fun xFor(timeMs: Long, viewport: WaveformViewport, widthPx: Float): Float? {
        if (timeMs !in viewport.startMs..viewport.endMs || widthPx <= 0f) return null
        return (
            (timeMs - viewport.startMs).toDouble() /
                viewport.durationMs.toDouble() * widthPx
            ).toFloat()
    }

    fun boxLeft(centerX: Float, boxWidthPx: Float, containerWidthPx: Float): Float =
        (centerX - boxWidthPx / 2f).coerceIn(0f, (containerWidthPx - boxWidthPx).coerceAtLeast(0f))

    fun labelWidth(
        textWidthPx: Float,
        horizontalPaddingPx: Float,
        maxWidthPx: Float,
    ): Float = (
        kotlin.math.ceil(textWidthPx.toDouble()).toFloat() + horizontalPaddingPx * 2f
        ).coerceAtMost(maxWidthPx)

    fun positionText(timeMs: Long): String {
        val totalSeconds = timeMs.coerceAtLeast(0L) / 1_000L
        val minutes = totalSeconds / 60L
        val seconds = (totalSeconds % 60L).toString().padStart(2, '0')
        return "第 $minutes 分 $seconds 秒"
    }
}
