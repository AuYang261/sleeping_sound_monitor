package com.auyang.sleepsounds.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.playback.RecordingExport
import com.auyang.sleepsounds.sleep.StageSpan
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun SessionScreen(
    state: SleepUiState,
    onSaveStages: (Long, List<StageSpan>, Long?) -> Unit,
    onRemoveStages: (Long) -> Unit,
    onToggleStages: () -> Unit,
    onBack: () -> Unit,
    onSetThreshold: (Int) -> Unit,
    onSetContinuousSoundGap: (Long) -> Unit,
    onSeekPlayhead: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onPausePlayback: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onAddTagAtPlayhead: (String?) -> Unit,
    onJumpToTag: (Long) -> Unit,
    onDeleteTag: (Long) -> Unit,
    onPrepareExport: () -> Unit,
    onConsumeExportReady: () -> Unit,
    onSaveExport: (Uri) -> Unit,
    onCancelExport: () -> Unit,
    onDelete: () -> Unit,
    onOpenLandscape: () -> Unit,
) {
    val session = state.selectedSession
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("audio/mp4"),
    ) { uri -> if (uri != null) onSaveExport(uri) else onCancelExport() }
    val exportFileName = remember(session?.id, session?.startedAtEpochMs) {
        session?.let { RecordingExport.suggestedFileName(it) } ?: "夜声录音.m4a"
    }
    LaunchedEffect(state.exportReady) {
        if (state.exportReady) {
            exportLauncher.launch(exportFileName)
            onConsumeExportReady()
        }
    }
    DisposableEffect(Unit) {
        onDispose(onCancelExport)
    }
    val playbackEvents = remember(state.previewEventCount, state.settingsDirty, state.previewEvents, state.events) {
        if (state.previewEventCount != null || state.settingsDirty) {
            state.previewEvents
        } else {
            state.events.map { event -> SoundEvent(event.startMs, event.endMs, event.peakDbfs) }
        }
    }
    val totalEventDurationMs = remember(playbackEvents) { UiFormatters.totalEventDurationMs(playbackEvents) }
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
    var showTagDialog by remember { mutableStateOf(false) }
    var tagName by remember { mutableStateOf("") }
    val waveformTags = remember(state.tags) {
        state.tags.map { tag -> WaveformTag(tag.id, tag.timeMs, tag.name) }
    }

    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                Column(Modifier.weight(1f)) {
                    Text(
                        session?.let { UiFormatters.absolutePlaybackTime(it.startedAtEpochMs, 0).dropLast(3) }
                            ?: "录音详情",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (session != null) {
                        Text(
                            "${UiFormatters.duration(session.totalDurationMs)}  ·  ${UiFormatters.storage(sessionBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(
                    onClick = onPrepareExport,
                    enabled = state.chunks.isNotEmpty() &&
                        !state.exportPreparing &&
                        !state.exportReady &&
                        !state.exportSaving,
                ) {
                    Text(
                        if (state.exportPreparing || state.exportSaving) {
                            "导出中"
                        } else {
                            "导出"
                        },
                    )
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Default.Delete, contentDescription = "删除录音")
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
            Card(colors = colors) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val hasStages = state.stages.isNotEmpty() && state.showStages
                    val editorHeight = if (hasStages) 314.dp else 250.dp
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (state.stages.isEmpty()) "录音波形" else "睡眠分期",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        if (state.stages.isEmpty()) {
                            SleepImport(session, state.sleepRecords, onSaveStages)
                        } else {
                            Switch(checked = hasStages, onCheckedChange = { onToggleStages() })
                        }
                    }
                    if (hasStages) StageLegend()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(editorHeight),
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
                                height = editorHeight,
                                stages = if (hasStages) state.stages else emptyList(),
                                tags = waveformTags,
                                onTagClick = { tag -> onJumpToTag(tag.timeMs) },
                                onTagDelete = { tag -> onDeleteTag(tag.id) },
                            )
                        }
                    }
                    val playbackEnabled = state.isPlaying ||
                        (
                            !state.previewLoading &&
                                (state.events.isNotEmpty() || state.previewEvents.isNotEmpty())
                            )
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when {
                                state.waveformLoading || state.previewLoading -> "正在分析声音…"
                                playbackEvents.isEmpty() -> "当前阈值下没有有声片段"
                                else -> "${playbackEvents.size} 段声音  ·  共 ${UiFormatters.duration(totalEventDurationMs)}"
                            },
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = onOpenLandscape) {
                            Text("横屏")
                        }
                        TextButton(
                            onClick = {
                                onPausePlayback()
                                tagName = TagNaming.nextDefault(state.tags.map { it.name })
                                showTagDialog = true
                            },
                            enabled = state.playheadMs != null,
                        ) {
                            Text("打标签")
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onTogglePlayback, enabled = playbackEnabled, modifier = Modifier.weight(1f)) {
                            Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null)
                            Text(
                                when {
                                    state.isPlaying -> "暂停"
                                    state.playheadMs != null -> "继续播放"
                                    else -> "播放有声片段"
                                },
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                        PlaybackSpeedControl(state.playbackSpeed, onSetPlaybackSpeed, Modifier.width(96.dp))
                    }
                }
            }
        }
        item {
            Card(colors = colors) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("音量阈值", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(String.format(Locale.US, "%.1f dBFS", ThresholdScale.toDbfs(state.thresholdLevel)))
                    }
                    Text("拖动波形上的黄线，越高保留的声音越少。", style = MaterialTheme.typography.bodySmall)
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("片段合并间隔", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(String.format(Locale.US, "%.1f 秒", state.continuousSoundGapMs / 1000.0))
                    }
                    Text("两段声音的间隔不超过此值时，合并播放。", style = MaterialTheme.typography.bodySmall)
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
                }
            }
        }

        if (state.stages.isNotEmpty()) {
            item {
                SleepComparison(state, onRemoveStages, onSaveStages)
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除整次录音？") },
            text = { Text("录音和分析结果将永久删除。如果这是该晚最后一条关联录音，导入的睡眠分期也会删除。") },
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

    if (showTagDialog) {
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("在当前时间打标签") },
            text = {
                OutlinedTextField(
                    value = tagName,
                    onValueChange = { tagName = it },
                    label = { Text("标签名称") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddTagAtPlayhead(tagName)
                        showTagDialog = false
                    },
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTagDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

