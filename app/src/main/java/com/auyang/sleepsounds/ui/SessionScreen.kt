package com.auyang.sleepsounds.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.data.SessionState
import com.auyang.sleepsounds.data.SoundEventEntity
import com.auyang.sleepsounds.data.SoundLabel
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun SessionScreen(
    state: SleepUiState,
    onBack: () -> Unit,
    onSetThreshold: (Int) -> Unit,
    onSetContinuousSoundGap: (Long) -> Unit,
    onApplyDetection: () -> Unit,
    onPlayFiltered: () -> Unit,
    onPlayEvent: (Long) -> Unit,
    onPause: () -> Unit,
    onExport: (Long, Uri) -> Unit,
    onSetLabel: (Long, SoundLabel) -> Unit,
    onDelete: () -> Unit,
    onOpenLandscape: () -> Unit,
) {
    val session = state.selectedSession
    val context = LocalContext.current
    val sessionBytes = remember(state.chunks, session?.id) {
        session?.let { selected ->
            state.chunks.sumOf { chunk ->
                java.io.File(
                    java.io.File(
                        java.io.File(context.filesDir, "sleep_sessions"),
                        selected.id.toString(),
                    ),
                    "full/${chunk.fileName}",
                ).length()
            }
        } ?: 0L
    }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingExportEventId by remember { mutableStateOf<Long?>(null) }
    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4"),
    ) { uri ->
        val eventId = pendingExportEventId
        if (uri != null && eventId != null) onExport(eventId, uri)
        pendingExportEventId = null
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
                Text(
                    "会话详情",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onOpenLandscape) {
                    Icon(Icons.Default.Fullscreen, contentDescription = "横屏查看波形")
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "删除会话")
                }
            }
        }

        if (session == null) {
            item {
                Text(
                    "正在读取录音会话…",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
            return@LazyColumn
        }

        item {
            Card {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        UiFormatters.storage(sessionBytes),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "${UiFormatters.duration(session.totalDurationMs)} · " +
                            "${state.events.size} 个有声片段 · ${session.state.displayName()}",
                    )
                    if (session.gapSummary.isNotBlank()) {
                        Text(
                            session.gapSummary,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    session.analysisError?.let { error ->
                        Text(
                            error,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    when (session.state) {
                        SessionState.ANALYZING,
                        SessionState.RECORDED -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("正在分析完整录音，原始文件不会被修改。")
                        }
                        SessionState.FAILED -> Text(
                            "分析失败，可以使用下方的分析按钮重试。",
                            color = MaterialTheme.colorScheme.error,
                        )
                        SessionState.INTERRUPTED -> Text(
                            "本次录音包含中断，仍可播放已经保存的分块。",
                            color = MaterialTheme.colorScheme.error,
                        )
                        else -> Unit
                    }
                }
            }
        }

        item {
            Card {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("声音检测", style = MaterialTheme.typography.titleLarge)
                    if (state.waveformLoading) {
                        Text(
                            "正在读取波形…",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        WaveformEditor(
                            waveform = state.waveform,
                            durationMs = session.totalDurationMs,
                            events = state.previewEvents,
                            thresholdDbfs = ThresholdScale.toDbfs(state.thresholdLevel),
                            onThresholdDbfsChange = { dbfs ->
                                onSetThreshold(ThresholdScale.fromDbfs(dbfs))
                            },
                            height = 250.dp,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onPlayFiltered,
                            enabled = !state.previewLoading &&
                                (state.events.isNotEmpty() || state.previewEvents.isNotEmpty()),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Text("播放有声片段", modifier = Modifier.padding(start = 6.dp))
                        }
                        OutlinedButton(onClick = onPause) {
                            Icon(Icons.Default.Pause, contentDescription = null)
                            Text("暂停", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                    Text(
                        "音量阈值：上下拖动黄色线",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "滑块 ${state.thresholdLevel} · " +
                            "${ThresholdScale.toDbfs(state.thresholdLevel).toInt()} dBFS",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text("连续声音间隔阈值", style = MaterialTheme.typography.titleMedium)
                    Text(
                        String.format(
                            Locale.US,
                            "%.1f 秒",
                            state.continuousSoundGapMs / 1_000.0,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Slider(
                        value = state.continuousSoundGapMs.toFloat(),
                        onValueChange = {
                            onSetContinuousSoundGap(
                                (it / 100f).roundToLong() * 100L,
                            )
                        },
                        valueRange = 0f..30_000f,
                        steps = 299,
                    )
                    Text(
                        when {
                            state.previewLoading -> "正在计算预计片段…"
                            state.previewEventCount != null ->
                                "预计 ${state.previewEventCount} 个有声片段"
                            else -> "完整录音分析后可预览片段数量"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.settingsDirty) {
                        Text(
                            "参数已修改，尚未应用",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Button(
                        onClick = onApplyDetection,
                        enabled = state.chunks.isNotEmpty() &&
                            AnalysisButtonPolicy.enabled(session.state),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (session.state != SessionState.ANALYZING) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                        }
                        Text(
                            AnalysisButtonPolicy.label(
                                sessionState = session.state,
                                settingsDirty = state.settingsDirty,
                            ),
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }
        }

        item {
            Text("有声片段", style = MaterialTheme.typography.titleLarge)
        }

        if (state.events.isEmpty()) {
            item {
                Text(
                    if (session.state == SessionState.READY) {
                        "当前阈值下没有检测到声音，可以降低阈值后重新分析。"
                    } else {
                        "分析完成后，有声音的片段会显示在这里。"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else {
            items(state.events, key = { it.id }) { event ->
                EventCard(
                    event = event,
                    onPlay = { onPlayEvent(event.id) },
                    onExport = {
                        pendingExportEventId = event.id
                        createDocument.launch(
                            "夜声-${UiFormatters.duration(event.startMs).replace(':', '-')}.m4a",
                        )
                    },
                    onSetLabel = { onSetLabel(event.id, it) },
                )
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除整次录音？") },
            text = { Text("完整录音、信号包络和标记都会被永久删除。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun EventCard(
    event: SoundEventEntity,
    onPlay: () -> Unit,
    onExport: () -> Unit,
    onSetLabel: (SoundLabel) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        UiFormatters.duration(event.startMs),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        "持续 ${UiFormatters.eventDuration(event.endMs - event.startMs)} · " +
                            "峰值 ${event.peakDbfs.toInt()} dBFS",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row {
                    IconButton(onClick = onPlay) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "播放片段")
                    }
                    IconButton(onClick = onExport) {
                        Icon(Icons.Default.FileDownload, contentDescription = "导出片段")
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LabelChip("打呼噜", SoundLabel.SNORE, event.userLabel, onSetLabel)
                LabelChip("说梦话", SoundLabel.SLEEP_TALK, event.userLabel, onSetLabel)
                LabelChip("其他", SoundLabel.OTHER, event.userLabel, onSetLabel)
            }
        }
    }
}

@Composable
private fun LabelChip(
    text: String,
    label: SoundLabel,
    selectedLabel: SoundLabel?,
    onSetLabel: (SoundLabel) -> Unit,
) {
    FilterChip(
        selected = selectedLabel == label,
        onClick = { onSetLabel(label) },
        label = { Text(text) },
    )
}
