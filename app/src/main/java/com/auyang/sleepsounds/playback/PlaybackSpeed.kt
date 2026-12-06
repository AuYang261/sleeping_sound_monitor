package com.auyang.sleepsounds.playback

import java.util.Locale
import kotlin.math.roundToInt

object PlaybackSpeed {
    const val MIN = 0.5f
    const val MAX = 2f
    val options = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

    fun clamp(speed: Float): Float = speed.coerceIn(MIN, MAX)

    fun label(speed: Float): String {
        val clamped = clamp(speed)
        val hundredths = (clamped * 100).roundToInt()
        val pattern = if (hundredths % 10 == 0) "%.1f×" else "%.2f×"
        return String.format(Locale.US, pattern, clamped)
    }
}
