package com.auyang.sleepsounds.analysis

import org.junit.Assert.assertEquals
import org.junit.Test

class AnalysisProgressTest {
    @Test
    fun `chunk progress reserves the final stage for event detection`() {
        assertEquals(0, AnalysisProgress.percent(completedChunks = 0, totalChunks = 4))
        assertEquals(22, AnalysisProgress.percent(completedChunks = 1, totalChunks = 4))
        assertEquals(90, AnalysisProgress.percent(completedChunks = 4, totalChunks = 4))
    }

    @Test
    fun `empty analysis progress is zero`() {
        assertEquals(0, AnalysisProgress.percent(completedChunks = 0, totalChunks = 0))
    }
}
