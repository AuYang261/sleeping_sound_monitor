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
}
