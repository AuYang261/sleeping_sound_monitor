package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.data.SessionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalysisButtonPolicyTest {
    @Test
    fun `dirty parameters use apply and analyze label`() {
        assertEquals(
            "应用并重新分析",
            AnalysisButtonPolicy.label(SessionState.READY, settingsDirty = true),
        )
    }

    @Test
    fun `clean failed analysis uses retry label`() {
        assertEquals(
            "重试分析",
            AnalysisButtonPolicy.label(SessionState.FAILED, settingsDirty = false),
        )
    }

    @Test
    fun `analyzing state uses progress label and disables button`() {
        assertEquals(
            "正在分析…",
            AnalysisButtonPolicy.label(SessionState.ANALYZING, settingsDirty = true),
        )
        assertFalse(AnalysisButtonPolicy.enabled(SessionState.ANALYZING))
    }

    @Test
    fun `clean ready state uses reanalyze label and enables button`() {
        assertEquals(
            "重新分析",
            AnalysisButtonPolicy.label(SessionState.READY, settingsDirty = false),
        )
        assertTrue(AnalysisButtonPolicy.enabled(SessionState.READY))
    }
}
