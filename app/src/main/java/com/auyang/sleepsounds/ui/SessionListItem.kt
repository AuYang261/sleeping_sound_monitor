package com.auyang.sleepsounds.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SleepSessionEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SessionListItem(
    session: SleepSessionEntity,
    analysisProgress: Int? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleGapSummary = SessionGapSummary.visibleText(session.gapSummary)
    val visibleState = SessionGapSummary.effectiveState(
        state = session.state,
        gapSummary = session.gapSummary,
    )
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = formatSessionDate(session.startedAtEpochMs),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${UiFormatters.duration(session.totalDurationMs)} · " +
                        visibleState.displayName(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (visibleGapSummary.isNotBlank()) {
                    Text(
                        text = visibleGapSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 2,
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (analysisProgress != null) {
                    Text(
                        text = "$analysisProgress%",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "打开会话",
                )
            }
        }
    }
}

fun SessionState.displayName(): String = when (this) {
    SessionState.RECORDING -> "录音中"
    SessionState.RECORDED -> "等待分析"
    SessionState.ANALYZING -> "正在分析"
    SessionState.READY -> "可回听"
    SessionState.INTERRUPTED -> "有中断"
    SessionState.FAILED -> "处理失败"
}

private fun formatSessionDate(epochMs: Long): String {
    val formatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
    return Instant.ofEpochMilli(epochMs)
        .atZone(ZoneId.systemDefault())
        .format(formatter)
}
