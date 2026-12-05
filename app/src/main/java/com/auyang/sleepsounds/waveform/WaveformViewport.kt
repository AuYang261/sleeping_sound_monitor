package com.auyang.sleepsounds.waveform

import kotlin.math.roundToLong

data class WaveformViewport(
    val startMs: Long,
    val endMs: Long,
) {
    init {
        require(endMs > startMs) { "Waveform viewport must have positive duration" }
    }

    val durationMs: Long
        get() = endMs - startMs

    fun zoom(
        totalDurationMs: Long,
        scale: Float,
        focusFraction: Float,
        minWindowMs: Long = MIN_WINDOW_MS,
    ): WaveformViewport {
        if (totalDurationMs <= 0 || scale <= 0f) return this
        val safeFocus = focusFraction.coerceIn(0f, 1f)
        val minimumWindow = minOf(minWindowMs.coerceAtLeast(1), totalDurationMs)
        val requestedWindow = (durationMs / scale).roundToLong().coerceAtLeast(1)
        val newWindow = if (scale > 1f) {
            requestedWindow.coerceIn(minimumWindow, totalDurationMs)
        } else {
            requestedWindow.coerceAtMost(totalDurationMs)
        }
        val focusedTime = timeAt(safeFocus)
        val newStart = (focusedTime - (newWindow * safeFocus).roundToLong())
            .coerceIn(0, totalDurationMs - newWindow)
        return WaveformViewport(newStart, newStart + newWindow)
    }

    fun pan(totalDurationMs: Long, deltaMs: Long): WaveformViewport {
        if (totalDurationMs <= durationMs) return WaveformViewport(0, totalDurationMs)
        val newStart = (startMs + deltaMs).coerceIn(0, totalDurationMs - durationMs)
        return WaveformViewport(newStart, newStart + durationMs)
    }

    fun timeAt(fraction: Float): Long =
        startMs + (durationMs * fraction.coerceIn(0f, 1f)).roundToLong()

    fun ensureTimeVisible(timeMs: Long, totalDurationMs: Long): WaveformViewport {
        if (timeMs in startMs..endMs) return this
        val maximumStart = (totalDurationMs - durationMs).coerceAtLeast(0)
        val newStart = if (timeMs > endMs) {
            (timeMs - (durationMs * 0.9).roundToLong()).coerceIn(0, maximumStart)
        } else {
            (timeMs - (durationMs * 0.1).roundToLong()).coerceIn(0, maximumStart)
        }
        return WaveformViewport(newStart, newStart + durationMs)
    }

    companion object {
        const val MIN_WINDOW_MS = 30_000L

        fun full(durationMs: Long): WaveformViewport {
            val safeDuration = durationMs.coerceAtLeast(1)
            return WaveformViewport(0, safeDuration)
        }
    }
}
