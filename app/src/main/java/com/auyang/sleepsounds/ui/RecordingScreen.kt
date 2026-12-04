package com.auyang.sleepsounds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun RecordingScreen(
    state: SleepUiState,
    onStop: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            if (state.recorder.isRecording) "正在记录" else "录音已结束",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = UiFormatters.duration(state.recorder.elapsedMs),
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.padding(vertical = 18.dp),
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(state.recorder.chunkState, style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { state.recorder.inputLevel.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp),
                )
                Text(
                    "当前输入电平",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "电量 ${state.recorder.batteryPercent?.let { "$it%" } ?: "未知"} · " +
                        "可用 ${UiFormatters.storage(state.recorder.freeBytes)}",
                )
                state.recorder.message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
            }
        }

        Spacer(Modifier.height(26.dp))
        if (state.recorder.isRecording) {
            Button(
                onClick = onStop,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.StopCircle, contentDescription = null)
                Text("停止并分析", modifier = Modifier.padding(start = 8.dp))
            }
        } else {
            Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("返回首页")
            }
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        ) {
            Text("录音会在后台继续，返回首页")
        }
    }
}
