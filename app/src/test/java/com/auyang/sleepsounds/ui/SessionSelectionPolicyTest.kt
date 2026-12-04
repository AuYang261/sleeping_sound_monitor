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
}
