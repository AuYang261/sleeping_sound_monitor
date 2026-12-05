package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.waveform.WaveformViewport
import kotlin.math.roundToLong

object PlayheadDragMath {
    fun timeAt(
        startMs: Long,
        deltaPx: Float,
        viewport: WaveformViewport,
        widthPx: Float,
    ): Long {
        if (widthPx <= 0f) {
            return startMs.coerceIn(viewport.startMs, viewport.endMs)
        }
        val deltaMs = (
            deltaPx.toDouble() / widthPx.toDouble() * viewport.durationMs
            ).roundToLong()
        return (startMs + deltaMs).coerceIn(viewport.startMs, viewport.endMs)
    }
}
