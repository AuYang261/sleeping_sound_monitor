package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.data.SessionState

object AnalysisButtonPolicy {
    fun label(sessionState: SessionState, settingsDirty: Boolean): String = when {
        sessionState == SessionState.ANALYZING -> "正在分析…"
        settingsDirty -> "应用并重新分析"
        sessionState == SessionState.FAILED -> "重试分析"
        else -> "重新分析"
    }

    fun enabled(sessionState: SessionState): Boolean =
        sessionState != SessionState.ANALYZING
}
