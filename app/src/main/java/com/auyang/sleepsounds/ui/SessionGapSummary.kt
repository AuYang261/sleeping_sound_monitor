package com.auyang.sleepsounds.ui

import com.auyang.sleepsounds.data.SessionState

object SessionGapSummary {
    fun visibleText(gapSummary: String): String = gapSummary
        .split("；")
        .map(String::trim)
        .filter(String::isNotEmpty)
        .filterNot { it.contains("音频焦点") }
        .joinToString("；")

    fun effectiveState(
        state: SessionState,
        gapSummary: String,
    ): SessionState = if (
        state == SessionState.INTERRUPTED &&
        visibleText(gapSummary).isBlank()
    ) {
        SessionState.READY
    } else {
        state
    }
}
