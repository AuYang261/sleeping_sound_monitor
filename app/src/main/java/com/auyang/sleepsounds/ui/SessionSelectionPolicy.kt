package com.auyang.sleepsounds.ui

object SessionSelectionPolicy {
    fun thresholdLevel(
        currentSessionId: Long?,
        incomingSessionId: Long,
        currentSliderLevel: Int,
        persistedThreshold: Int?,
    ): Int = if (currentSessionId == incomingSessionId) {
        currentSliderLevel
    } else {
        persistedThreshold ?: currentSliderLevel
    }

    fun continuousSoundGapMs(
        currentSessionId: Long?,
        incomingSessionId: Long,
        currentGapMs: Long,
        persistedGapMs: Long?,
    ): Long = if (currentSessionId == incomingSessionId) {
        currentGapMs
    } else {
        persistedGapMs ?: currentGapMs
    }
}
