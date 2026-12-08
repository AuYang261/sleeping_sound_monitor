package com.auyang.sleepsounds.analysis

object AnalysisProgress {
    fun percent(completedChunks: Int, totalChunks: Int): Int {
        if (totalChunks <= 0) return 0
        val completed = completedChunks.coerceIn(0, totalChunks)
        return completed * 90 / totalChunks
    }
}
