package com.auyang.sleepsounds.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.auyang.sleepsounds.sleep.Stage
import com.auyang.sleepsounds.sleep.StageSpan
import com.auyang.sleepsounds.waveform.WaveformViewport
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val Stage.tint: Color get() = when (this) {
    Stage.AWAKE -> Color(0xFFF3AB24)
    Stage.REM -> Color(0xFFF7797C)
    Stage.LIGHT -> Color(0xFFC372DA)
    Stage.DEEP -> Color(0xFF863FE3)
}

private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm")
internal fun clock(ms: Long): String =
    clockFormatter.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
internal fun StageTrack(
    stages: List<StageSpan>,
    viewport: WaveformViewport,
    playhead: Long? = null,
    onSelectTime: ((Long) -> Unit)? = null,
) {
    val grid = MaterialTheme.colorScheme.onSurface.copy(alpha = .08f)
    val input = if (onSelectTime == null) Modifier else Modifier.pointerInput(stages, viewport) {
        detectTapGestures { tap ->
            val time = viewport.timeAt(tap.x / size.width)
            if (stages.any { time in it.startMs until it.endMs }) onSelectTime(time)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(64.dp).then(input).semantics {
        contentDescription = "睡眠分期，从上到下为清醒、快速眼动、浅睡、深睡"
    }) {
        val row = size.height / 4
        fun x(ms: Long) = ((ms - viewport.startMs).toDouble() / viewport.durationMs * size.width).toFloat()
        fun y(span: StageSpan) = (span.stage.ordinal + .5f) * row
        repeat(4) { index ->
            val middle = (index + .5f) * row
            drawLine(grid, Offset(0f, middle), Offset(size.width, middle))
        }
        stages.forEachIndexed { i, span ->
            if (span.startMs >= viewport.endMs || span.endMs <= viewport.startMs) return@forEachIndexed
            val left = x(span.startMs).coerceAtLeast(0f)
            val right = x(span.endMs).coerceAtMost(size.width)
            val prev = stages.getOrNull(i - 1)
            if (prev?.endMs == span.startMs && span.startMs >= viewport.startMs) {
                drawLine(span.stage.tint.copy(.6f), Offset(left, y(prev)), Offset(left, y(span)), 1.dp.toPx())
            }
            drawRect(span.stage.tint, Offset(left, y(span) - row * .34f), Size((right - left).coerceAtLeast(1f), row * .68f))
        }
        if (playhead != null && playhead in viewport.startMs..viewport.endMs) {
            drawLine(Color(0xFFD84A4A), Offset(x(playhead), 0f), Offset(x(playhead), size.height), 1.5.dp.toPx())
        }
    }
}

@Composable
internal fun StageLegend(spans: List<StageSpan>? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Stage.entries.forEach { stage ->
            Column {
                Row {
                    Text("● ", color = stage.tint, style = MaterialTheme.typography.labelMedium)
                    Text(stage.title, style = MaterialTheme.typography.labelMedium)
                }
                if (spans != null) {
                    val minutes = spans.filter { it.stage == stage }.sumOf { it.endMs - it.startMs } / 60000
                    Text("${minutes} 分", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
