package com.auyang.sleepsounds.ui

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    state: SleepUiState,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onStartRecording: () -> Unit,
    onOpenRecording: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onToggleAudition: () -> Unit,
    onLeave: () -> Unit,
) {
    DisposableEffect(Unit) {
        onDispose(onLeave)
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Spacer(Modifier.height(16.dp))
            Text("夜声记录", style = MaterialTheme.typography.headlineLarge)
            Text(
                "整夜保留录音，醒来后只看有声音的片段",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StatusCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.BatteryFull,
                    title = "电量",
                    value = state.recorder.batteryPercent?.let { "$it%" } ?: "未知",
                )
                StatusCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Default.Storage,
                    title = "可用空间",
                    value = UiFormatters.storage(state.recorder.freeBytes),
                )
            }
        }

        if (!state.audioPermission || !state.notificationPermission) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("需要录音和通知权限", style = MaterialTheme.typography.titleMedium)
                        Text("录音必须显示系统通知，锁屏后才能持续运行。")
                        Button(onClick = onRequestPermissions) {
                            Text("授予权限")
                        }
                    }
                }
            }
        }

        item {
            Card {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("开始整夜录音", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "每 10 分钟保存一段，约 22 MB/小时。原始录音会保留。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = if (state.recorder.isRecording) {
                            onOpenRecording
                        } else {
                            onStartRecording
                        },
                        enabled = state.audioPermission,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null)
                        Text(
                            text = if (state.recorder.isRecording) {
                                "查看正在进行的录音"
                            } else {
                                "开始记录"
                            },
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onToggleAudition,
                        enabled = state.audioPermission && !state.recorder.isRecording,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Text(
                            if (state.auditionActive) "结束试听并播放" else "15 秒环境试听",
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Settings, contentDescription = null)
                Text("设置后台运行与电池优化", modifier = Modifier.padding(start = 8.dp))
            }
        }

        item {
            Text(
                "录音会话",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 10.dp),
            )
        }

        if (state.sessions.isEmpty()) {
            item {
                Text(
                    "还没有录音。睡前点击“开始记录”，手机锁屏后仍会继续。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 18.dp),
                )
            }
        } else {
            items(state.sessions, key = { it.id }) { session ->
                SessionListItem(
                    session = session,
                    analysisProgress = state.analysisProgressBySession[session.id],
                    onClick = { onOpenSession(session.id) },
                )
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun StatusCard(
    modifier: Modifier,
    icon: ImageVector,
    title: String,
    value: String,
) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.labelMedium)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}
