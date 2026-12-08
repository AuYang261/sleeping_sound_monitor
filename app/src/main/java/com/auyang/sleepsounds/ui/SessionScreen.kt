package com.auyang.sleepsounds.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.audio.SoundEvent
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
    onSeekPlayhead: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onPlayEvent: (Long) -> Unit,
    onExport: (Long, Uri) -> Unit,
    onSetLabel: (Long, SoundLabel) -> Unit,
    onDelete: () -> Unit,
    onOpenLandscape: () -> Unit,
) {
    val session = state.selectedSession
    val playbackEvents = if (state.previewEventCount != null || state.settingsDirty) {
        state.previewEvents
    } else {
        state.events.map { event -> SoundEvent(event.startMs, event.endMs, event.peakDbfs) }
    }
    val totalEventDurationMs = UiFormatters.totalEventDurationMs(playbackEvents)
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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            UiFormatters.storage(sessionBytes),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            UiFormatters.duration(session.totalDurationMs),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            session.state.displayName(),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    Text(
                        "${playbackEvents.size} 个有声片段" +
                            "（共 ${UiFormatters.duration(totalEventDurationMs)}）",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp),
                        contentAlignment = Alignment.Center,
                    ) {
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
                                playheadMs = state.playheadMs,
                                absolutePlayheadText = state.playheadMs?.let { playheadMs ->
                                    UiFormatters.absolutePlaybackTime(
                                        startedAtEpochMs = session.startedAtEpochMs,
                                        playheadMs = playheadMs,
                                    )
                                },
                                isPlaying = state.isPlaying,
                                onPlayheadSeek = onSeekPlayhead,
                                height = 250.dp,
                            )
                        }
                    }
                    val playbackEnabled = state.isPlaying ||
                        (
                            !state.previewLoading &&
                                (state.events.isNotEmpty() || state.previewEvents.isNotEmpty())
                            )
                    if (state.playheadMs == null) {
                        Button(
                            onClick = onTogglePlayback,
                            enabled = playbackEnabled,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Text(
                                "播放有声片段",
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onTogglePlayback,
                                enabled = playbackEnabled,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    if (state.isPlaying) {
                                        Icons.Default.Pause
                                    } else {
                                        Icons.Default.PlayArrow
                                    },
                                    contentDescription = null,
                                )
                                Text(
                                    if (state.isPlaying) "暂停" else "继续",
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                            PlaybackSpeedControl(
                                speed = state.playbackSpeed,
                                onSpeedChange = onSetPlaybackSpeed,
                                modifier = Modifier.width(104.dp),
                            )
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
                            "参数已修改，正在自动更新…",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall,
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
            items(
                items = state.events,
                key = { event -> event.id },
                contentType = { "event" },
            ) { event ->
                val playEvent = remember(event.id, onPlayEvent) {
                    { onPlayEvent(event.id) }
                }
                val exportEvent = remember(event.id, createDocument) {
                    {
                        pendingExportEventId = event.id
                        createDocument.launch(
                            "夜声-${UiFormatters.duration(event.startMs).replace(':', '-')}.m4a",
                        )
                    }
                }
                val setEventLabel = remember(event.id, onSetLabel) {
                    { label: SoundLabel -> onSetLabel(event.id, label) }
                }
                EventCard(
                    event = event,
                    onPlay = playEvent,
                    onExport = exportEvent,
                    onSetLabel = setEventLabel,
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
    var labelMenuExpanded by remember(event.id) { mutableStateOf(false) }
    val startTime = remember(event.startMs) {
        UiFormatters.duration(event.startMs)
    }
    val eventDuration = remember(event.startMs, event.endMs) {
        UiFormatters.eventDuration(event.endMs - event.startMs)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                buildString {
                    append(startTime)
                    append(" · ")
                    append(eventDuration)
                    append(" · 峰值 ")
                    append(event.peakDbfs.toInt())
                    append(" dBFS")
                    event.userLabel?.let { label ->
                        append(" · ")
                        append(label.displayName())
                    }
                },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = "播放片段",
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = onExport,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Default.FileDownload,
                        contentDescription = "导出片段",
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box {
                    IconButton(
                        onClick = { labelMenuExpanded = true },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "标记片段",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = labelMenuExpanded,
                        onDismissRequest = { labelMenuExpanded = false },
                    ) {
                        LabelMenuItem("打呼噜", SoundLabel.SNORE, event.userLabel) {
                            labelMenuExpanded = false
                            onSetLabel(it)
                        }
                        LabelMenuItem("说梦话", SoundLabel.SLEEP_TALK, event.userLabel) {
                            labelMenuExpanded = false
                            onSetLabel(it)
                        }
                        LabelMenuItem("其他", SoundLabel.OTHER, event.userLabel) {
                            labelMenuExpanded = false
                            onSetLabel(it)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LabelMenuItem(
    text: String,
    label: SoundLabel,
    selectedLabel: SoundLabel?,
    onSetLabel: (SoundLabel) -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                if (selectedLabel == label) "✓ $text" else text,
            )
        },
        onClick = { onSetLabel(label) },
    )
}

private fun SoundLabel.displayName(): String = when (this) {
    SoundLabel.SNORE -> "打呼噜"
    SoundLabel.SLEEP_TALK -> "说梦话"
    SoundLabel.OTHER -> "其他"
}
