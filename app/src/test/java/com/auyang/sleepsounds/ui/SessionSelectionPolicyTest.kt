package com.auyang.sleepsounds.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionSelectionPolicyTest {
    @Test
    fun `same session update preserves the user's slider value`() {
        assertEquals(
            13,
            SessionSelectionPolicy.thresholdLevel(
                currentSessionId = 4,
                incomingSessionId = 4,
                currentSliderLevel = 13,
                persistedThreshold = 50,
            ),
        )
    }

    @Test
    fun `opening another session loads its persisted threshold`() {
        assertEquals(
            50,
            SessionSelectionPolicy.thresholdLevel(
                currentSessionId = 4,
                incomingSessionId = 5,
                currentSliderLevel = 13,
                persistedThreshold = 50,
            ),
        )
    }

    @Test
    fun `missing persisted threshold keeps the current slider`() {
        assertEquals(
            13,
            SessionSelectionPolicy.thresholdLevel(
                currentSessionId = null,
                incomingSessionId = 5,
                currentSliderLevel = 13,
                persistedThreshold = null,
            ),
        )
    }

    @Test
    fun `same session update preserves the user's continuous gap`() {
        assertEquals(
            12_300L,
            SessionSelectionPolicy.continuousSoundGapMs(
                currentSessionId = 4,
                incomingSessionId = 4,
                currentGapMs = 12_300,
                persistedGapMs = 5_000,
            ),
        )
    }

    @Test
    fun `opening another session loads its persisted continuous gap`() {
        assertEquals(
            5_000L,
            SessionSelectionPolicy.continuousSoundGapMs(
                currentSessionId = 4,
                incomingSessionId = 5,
                currentGapMs = 12_300,
                persistedGapMs = 5_000,
            ),
        )
    }
}
