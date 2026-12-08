package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.data.SessionState
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionGapSummaryTest {
    @Test
    fun `audio focus messages are hidden from session list`() {
        assertEquals(
            "",
            SessionGapSummary.visibleText(
                "音频焦点被其他应用占用；无法获取音频焦点",
            ),
        )
    }

    @Test
    fun `other interruption messages remain visible`() {
        assertEquals(
            "麦克风意外中断",
            SessionGapSummary.visibleText(
                "音频焦点被其他应用占用；麦克风意外中断",
            ),
        )
    }

    @Test
    fun `audio focus only no longer changes the displayed state`() {
        assertEquals(
            SessionState.READY,
            SessionGapSummary.effectiveState(
                state = SessionState.INTERRUPTED,
                gapSummary = "音频焦点被其他应用占用",
            ),
        )
        assertEquals(
            SessionState.INTERRUPTED,
            SessionGapSummary.effectiveState(
                state = SessionState.INTERRUPTED,
                gapSummary = "麦克风意外中断",
            ),
        )
    }
}
