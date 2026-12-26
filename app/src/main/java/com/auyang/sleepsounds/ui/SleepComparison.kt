package com.auyang.sleepsounds.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.sleep.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun SleepComparison(
    state: SleepUiState,
    onRemove: (Long) -> Unit,
    onSave: (Long, List<StageSpan>, Long?) -> Unit,
) {
    val session = state.selectedSession ?: return
    val spans = state.stages
    var remove by remember(session.id) { mutableStateOf<Long?>(null) }
    val comparison = remember(state.waveform, state.thresholdLevel) {
        state.waveform?.let { SoundComparison(it, ThresholdScale.toDbfs(state.thresholdLevel)) }
    }
    var totals by remember(comparison, spans) { mutableStateOf(emptyMap<Stage, SoundWindow>()) }
    LaunchedEffect(comparison, spans) {
        totals = withContext(Dispatchers.Default) { comparison?.byStage(spans).orEmpty() }
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("各睡眠阶段的有声占比", style = MaterialTheme.typography.titleMedium)
            Text("按当前音量阈值计算，仅统计有录音的时段。", style = MaterialTheme.typography.bodySmall)
            for (stage in Stage.entries) {
                val total = totals[stage]
                val label = when {
                    total == null || total.observedMs == 0L -> "—"
                    total.aboveMs == 0L -> "0%"
                    total.aboveMs * 1000 < total.observedMs -> "<0.1%"
                    else -> String.format(Locale.CHINA, "%.1f%%", 100.0 * total.aboveMs / total.observedMs)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("●  ", color = stage.tint)
                    Text(stage.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(label, style = MaterialTheme.typography.titleSmall)
                }
            }
            HorizontalDivider()
            state.sleepRecords.groupBy { it.recordMs }.forEach { (id, record) ->
                Text("睡眠时段  ${clock(id)} – ${clock(record.last().endMs)}", style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    SleepImport(session, state.sleepRecords, onSave)
                    TextButton({ remove = id }) { Text("删除导入记录", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
    remove?.let { record ->
        AlertDialog(
            onDismissRequest = { remove = null },
            title = { Text("删除这晚的导入记录？") },
            text = { Text("这会删除从截图导入的整晚分期，所有关联录音都会失去分期标注。录音、相册截图和华为运动健康中的数据都会保留。") },
            confirmButton = { TextButton({ onRemove(record); remove = null }) { Text("删除", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ remove = null }) { Text("取消") } },
        )
    }
}
