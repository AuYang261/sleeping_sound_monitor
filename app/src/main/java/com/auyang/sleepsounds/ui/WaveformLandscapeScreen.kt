package com.auyang.sleepsounds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.audio.ThresholdScale
import com.auyang.sleepsounds.data.SessionState
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun WaveformLandscapeScreen(
    state: SleepUiState,
    onBack: () -> Unit,
    onSetThreshold: (Int) -> Unit,
    onSetContinuousSoundGap: (Long) -> Unit,
    onApplyDetection: () -> Unit,
    onPlayFiltered: () -> Unit,
    onPause: () -> Unit,
) {
    val session = state.selectedSession
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回竖屏会话详情",
                )
            }
            Text(
                session?.let {
                    "波形编辑 · ${UiFormatters.duration(it.totalDurationMs)} · " +
                        "${state.previewEvents.size} 个事件"
                } ?: "波形编辑",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onBack) {
                Icon(Icons.Default.FullscreenExit, contentDescription = "退出横屏")
            }
        }

        if (session == null) {
            Text("正在读取会话…", modifier = Modifier.padding(24.dp))
            return
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.waveformLoading) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator()
                    Text("正在读取波形…", modifier = Modifier.padding(top = 12.dp))
                }
            } else {
                WaveformEditor(
                    waveform = state.waveform,
                    durationMs = session.totalDurationMs,
                    events = state.previewEvents,
                    thresholdDbfs = ThresholdScale.toDbfs(state.thresholdLevel),
                    onThresholdDbfsChange = { dbfs ->
                        onSetThreshold(ThresholdScale.fromDbfs(dbfs))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    fillAvailableHeight = true,
                )
            }

            Column(
                modifier = Modifier
                    .width(310.dp)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "音量阈值 ${ThresholdScale.toDbfs(state.thresholdLevel).toInt()} dBFS",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("上下拖动波形中的黄色线", style = MaterialTheme.typography.bodySmall)
                Text(
                    "连续声音间隔阈值 " +
                        String.format(
                            Locale.US,
                            "%.1f 秒",
                            state.continuousSoundGapMs / 1_000.0,
                        ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Slider(
                    value = state.continuousSoundGapMs.toFloat(),
                    onValueChange = {
                        onSetContinuousSoundGap((it / 100f).roundToLong() * 100L)
                    },
                    valueRange = 0f..30_000f,
                    steps = 299,
                )
                Text(
                    when {
                        state.previewLoading -> "正在计算预计事件…"
                        state.previewEventCount != null ->
                            "预计 ${state.previewEventCount} 个事件"
                        else -> "等待波形数据"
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
                Button(
                    onClick = onPlayFiltered,
                    enabled = state.previewEvents.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text("播放有声事件", modifier = Modifier.padding(start = 6.dp))
                }
                OutlinedButton(
                    onClick = onPause,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Pause, contentDescription = null)
                    Text("暂停", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}
