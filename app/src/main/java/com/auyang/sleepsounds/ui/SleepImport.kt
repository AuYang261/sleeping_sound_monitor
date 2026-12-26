package com.auyang.sleepsounds.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.data.SleepSessionEntity
import com.auyang.sleepsounds.sleep.*
import com.auyang.sleepsounds.waveform.WaveformViewport
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SleepImport(
    session: SleepSessionEntity,
    records: List<StageSpan>,
    onSave: (Long, List<StageSpan>, Long?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resolver = LocalContext.current.contentResolver
    var chart by remember(session.id) { mutableStateOf<Chart?>(null) }
    var error by remember(session.id) { mutableStateOf<String?>(null) }
    var busy by remember(session.id) { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                chart = withContext(Dispatchers.IO) { readScreenshot(resolver, uri) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = if (e is IllegalArgumentException) e.message ?: "请重新选择图片"
                    else "无法读取图片，请从相册选择本机保存的完整截图"
            } finally {
                busy = false
            }
        }
    }
    TextButton(onClick = { picker.launch("image/*") }, enabled = !busy) {
        Text(if (busy) "识别中…" else if (records.isEmpty()) "导入睡眠截图" else "更换睡眠截图")
    }
    error?.let {
        AlertDialog(
            onDismissRequest = { error = null },
            title = { Text("无法识别分期") },
            text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("知道了") } },
        )
    }
    chart?.let { draft ->
        ImportPreview(draft, session, records, onDismiss = { chart = null }) { spans, replace ->
            onSave(session.id, spans, replace)
            chart = null
        }
    }
}

@Composable
private fun ImportPreview(
    chart: Chart,
    session: SleepSessionEntity,
    records: List<StageSpan>,
    onDismiss: () -> Unit,
    onConfirm: (List<StageSpan>, Long?) -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    var date by remember { mutableStateOf(chart.suggestedDate(session.startedAtEpochMs, zone).toString()) }
    var start by remember { mutableStateOf(chart.startClock.orEmpty()) }
    var end by remember { mutableStateOf(chart.endClock.orEmpty()) }
    val parsed = remember(date, start, end) {
        runCatching {
            chart.spans(LocalDate.parse(date), LocalTime.parse(start), LocalTime.parse(end), zone)
        }.getOrDefault(emptyList())
    }
    var spans by remember(parsed) { mutableStateOf(parsed) }
    var selected by remember(parsed) { mutableIntStateOf(-1) }
    val first = spans.firstOrNull()?.startMs ?: 0L
    val last = spans.lastOrNull()?.endMs ?: 0L
    val matches = records.filter { it.startMs < last && it.endMs > first }.map { it.recordMs }.distinct()
    val overlap = minOf(last, session.startedAtEpochMs + session.totalDurationMs) - maxOf(first, session.startedAtEpochMs)
    val problem = when {
        spans.isEmpty() -> "请填写入睡日期和时间，时长须在 20 小时内"
        overlap <= 0 -> "与当前录音没有重叠，请核对日期或切换录音"
        matches.size > 1 -> "与多份已有分期重叠，请核对时间"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("核对睡眠分期") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("录音从 " + UiFormatters.absolutePlaybackTime(session.startedAtEpochMs, 0) + " 开始")
                Text(if (chart.startDate == null || chart.startClock == null || chart.endClock == null)
                    "部分标签未识别，请对照原图补全。日期按录音推算。"
                    else "年份按录音推算。醒来时间早于入睡时，自动跨到次日。")
                OutlinedTextField(date, { date = it.take(10) }, singleLine = true,
                    label = { Text("入睡日期 YYYY-MM-DD") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(start, { start = it.take(5) }, singleLine = true,
                        label = { Text("入睡") }, placeholder = { Text("01:37") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(end, { end = it.take(5) }, singleLine = true,
                        label = { Text("醒来") }, placeholder = { Text("10:01") }, modifier = Modifier.weight(1f))
                }
                if (spans.isNotEmpty()) {
                    StageTrack(spans, WaveformViewport(first, last), spans.getOrNull(selected)?.startMs) { time ->
                        selected = spans.indexOfFirst { time in it.startMs until it.endMs }
                    }
                    StageLegend(spans)
                    val asleep = spans.filter { it.stage != Stage.AWAKE }.sumOf { it.endMs - it.startMs }
                    val awake = spans.filterIndexed { i, s -> s.stage == Stage.AWAKE && spans.getOrNull(i - 1)?.stage != Stage.AWAKE }
                    Text("睡眠约 ${UiFormatters.eventDuration(asleep)} · 清醒 ${awake.size} 次")
                    Text("点图可修正分期。修改起止时间将重算整张图。", style = MaterialTheme.typography.bodySmall)
                    if (selected in spans.indices) {
                        StageCorrection(spans, selected, { selected = it }, { spans = it })
                    }
                }
                if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
                else {
                    Text("与录音重叠 ${UiFormatters.eventDuration(overlap)}，仅保存时间和分期。")
                    if (matches.isNotEmpty()) Text("将替换重叠的整晚分期，其他关联录音也会更新。", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(enabled = problem == null, onClick = {
                val merged = mutableListOf<StageSpan>()
                for (span in spans) {
                    val previous = merged.lastOrNull()
                    if (previous?.stage == span.stage) merged[merged.lastIndex] = previous.copy(endMs = span.endMs)
                    else merged.add(span)
                }
                onConfirm(merged, matches.singleOrNull())
            }) { Text(if (matches.isEmpty()) "保存分期" else "确认替换") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun StageCorrection(
    spans: List<StageSpan>, index: Int, select: (Int) -> Unit, update: (List<StageSpan>) -> Unit,
) {
    val span = spans[index]
    var expanded by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({ select(index - 1) }, enabled = index > 0) { Text("上一段") }
        Box {
            TextButton({ expanded = true }) { Text(span.stage.title + " ▾") }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                Stage.entries.forEach { type ->
                    DropdownMenuItem(text = { Text(type.title) }, onClick = {
                        update(spans.toMutableList().apply { set(index, span.copy(stage = type)) })
                        expanded = false
                    })
                }
            }
        }
        TextButton({ select(index + 1) }, enabled = index < spans.lastIndex) { Text("下一段") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${clock(span.startMs)}–${clock(span.endMs)}", Modifier.weight(1f))
        val next = spans.getOrNull(index + 1)
        if (next != null) {
            for (delta in listOf(-60000, 60000)) {
                val boundary = span.endMs + delta
                TextButton(enabled = boundary > span.startMs && boundary < next.endMs, onClick = {
                    update(spans.toMutableList().apply {
                        set(index, span.copy(endMs = boundary))
                        set(index + 1, next.copy(startMs = boundary))
                    })
                }) { Text(if (delta < 0) "结束−1分" else "结束+1分") }
            }
        }
    }
}
