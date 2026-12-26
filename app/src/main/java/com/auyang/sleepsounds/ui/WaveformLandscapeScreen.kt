package com.auyang.sleepsounds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.audio.ThresholdScale

@Composable
fun WaveformLandscapeScreen(
    state: SleepUiState,
    onBack: () -> Unit,
    onSetThreshold: (Int) -> Unit,
    onSeekPlayhead: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onSetPlaybackSpeed: (Float) -> Unit,
    onJumpToTag: (Long) -> Unit,
    onDeleteTag: (Long) -> Unit,
) {
    val session = state.selectedSession
    val waveformTags = remember(state.tags) {
        state.tags.map { tag -> WaveformTag(tag.id, tag.timeMs, tag.name) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(4.dp),
    ) {
        when {
            session == null -> {
                Text(
                    "正在读取会话…",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            state.waveformLoading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Text("正在读取波形…", modifier = Modifier.padding(top = 12.dp))
                }
            }
            else -> {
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
                        session?.let {
                            UiFormatters.absolutePlaybackTime(
                                startedAtEpochMs = it.startedAtEpochMs,
                                playheadMs = playheadMs,
                            )
                        }
                    },
                    isPlaying = state.isPlaying,
                    onPlayheadSeek = onSeekPlayhead,
                    modifier = Modifier.fillMaxSize(),
                    fillAvailableHeight = true,
                    stages = if (state.showStages) state.stages else emptyList(),
                    tags = waveformTags,
                    onTagClick = { tag -> onJumpToTag(tag.timeMs) },
                    onTagDelete = { tag -> onDeleteTag(tag.id) },
                )
            }
        }

        Surface(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
            tonalElevation = 3.dp,
            shadowElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(
                    onClick = onTogglePlayback,
                    enabled = state.isPlaying ||
                        (!state.previewLoading && state.previewEvents.isNotEmpty()),
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "暂停" else "播放",
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    UiFormatters.playbackPosition(
                        state.playheadMs,
                        session?.totalDurationMs ?: 0,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                if (state.playheadMs != null) {
                    PlaybackSpeedControl(
                        speed = state.playbackSpeed,
                        onSpeedChange = onSetPlaybackSpeed,
                        modifier = Modifier.width(96.dp),
                    )
                }
            }
        }

        FilledTonalIconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .size(40.dp),
        ) {
            Icon(
                Icons.Default.FullscreenExit,
                contentDescription = "退出横屏",
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
