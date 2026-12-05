package com.auyang.sleepsounds.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformViewport
import kotlin.math.roundToLong

object WaveformScale {
    const val MIN_DBFS = -70f
    const val MAX_DBFS = 0f

    fun dbfsToY(dbfs: Float, heightPx: Float): Float {
        val fraction = ((MAX_DBFS - dbfs) / (MAX_DBFS - MIN_DBFS)).coerceIn(0f, 1f)
        return fraction * heightPx
    }

    fun yToDbfs(y: Float, heightPx: Float): Float {
        if (heightPx <= 0f) return MIN_DBFS
        val fraction = (y / heightPx).coerceIn(0f, 1f)
        return MAX_DBFS - fraction * (MAX_DBFS - MIN_DBFS)
    }

    fun amplitudeBar(dbfs: Float, heightPx: Float): AmplitudeBar =
        AmplitudeBar(top = dbfsToY(dbfs, heightPx), bottom = heightPx)
}

data class AmplitudeBar(
    val top: Float,
    val bottom: Float,
)

@Composable
fun WaveformEditor(
    waveform: WaveformData?,
    durationMs: Long,
    events: List<SoundEvent>,
    thresholdDbfs: Float,
    onThresholdDbfsChange: (Float) -> Unit,
    playheadMs: Long? = null,
    isPlaying: Boolean = false,
    onPlayheadSeek: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
    fillAvailableHeight: Boolean = false,
) {
    val totalDuration = durationMs.coerceAtLeast(1)
    var viewport by remember(waveform, totalDuration) {
        mutableStateOf(WaveformViewport.full(totalDuration))
    }
    val latestViewport by rememberUpdatedState(viewport)
    val latestThreshold by rememberUpdatedState(thresholdDbfs)
    val latestPlayhead by rememberUpdatedState(playheadMs)
    val density = LocalDensity.current
    val labelTextSize = with(density) { 10.sp.toPx() }
    val thresholdColor = Color(0xFFE5A72F)
    val playheadColor = Color(0xFFD84A4A)
    val waveformColor = Color(0xFF486487)
    val eventColor = Color(0x33405A88)
    val gridColor = Color(0x1F45546B)
    val textColor = Color(0xFF637083)

    LaunchedEffect(playheadMs, isPlaying) {
        val currentPlayhead = playheadMs
        if (isPlaying && currentPlayhead != null) {
            viewport = viewport.ensureTimeVisible(currentPlayhead, totalDuration)
        }
    }

    val sizedModifier = if (fillAvailableHeight) {
        modifier.fillMaxSize()
    } else {
        modifier.fillMaxWidth().height(height)
    }
    BoxWithConstraints(modifier = sizedModifier.clipToBounds()) {
        val heightPx = with(density) { maxHeight.toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        val thresholdY = WaveformScale.dbfsToY(latestThreshold, heightPx)
        val playheadDragState = rememberDraggableState { delta ->
            val current = latestPlayhead ?: return@rememberDraggableState
            val currentX = timeToX(current, latestViewport, widthPx)
            val newX = (currentX + delta).coerceIn(0f, widthPx)
            onPlayheadSeek(latestViewport.timeAt(newX / widthPx))
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(waveform, totalDuration) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val current = latestViewport
                        var next = current
                        if (pan.x != 0f) {
                            next = next.pan(
                                totalDurationMs = totalDuration,
                                deltaMs = -(pan.x / size.width * current.durationMs).roundToLong(),
                            )
                        }
                        if (zoom != 1f) {
                            next = next.zoom(
                                totalDurationMs = totalDuration,
                                scale = zoom,
                                focusFraction = (centroid.x / size.width).coerceIn(0f, 1f),
                            )
                        }
                        viewport = next
                    }
                },
        ) {
            drawRect(Color(0xFFF7F8FC))
            listOf(0f, -20f, -40f, -60f).forEach { dbfs ->
                val y = WaveformScale.dbfsToY(dbfs, size.height)
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            events.forEach { event ->
                val startX = timeToX(event.startMs, viewport, size.width)
                val endX = timeToX(event.endMs, viewport, size.width)
                if (endX >= 0f && startX <= size.width) {
                    drawRect(
                        color = eventColor,
                        topLeft = Offset(startX.coerceAtLeast(0f), 0f),
                        size = androidx.compose.ui.geometry.Size(
                            width = (endX.coerceAtMost(size.width) - startX.coerceAtLeast(0f))
                                .coerceAtLeast(1f),
                            height = size.height,
                        ),
                    )
                }
            }

            waveform?.let {
                drawWaveform(it, viewport, waveformColor)
            }

            playheadMs?.let { playhead ->
                if (playhead in viewport.startMs..viewport.endMs) {
                    val x = timeToX(playhead, viewport, size.width)
                    drawLine(
                        color = playheadColor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 3f,
                    )
                    drawCircle(
                        color = playheadColor,
                        radius = 6f,
                        center = Offset(x, 6f),
                    )
                }
            }

            val lineY = WaveformScale.dbfsToY(latestThreshold, size.height)
            drawLine(
                color = thresholdColor,
                start = Offset(0f, lineY),
                end = Offset(size.width, lineY),
                strokeWidth = 3f,
            )
            drawThresholdLabel(
                text = "${latestThreshold.roundToLong()} dBFS",
                y = lineY,
                textColor = thresholdColor,
                textSize = labelTextSize,
            )
            drawTimeLabels(viewport, textColor, labelTextSize)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .offset(y = with(density) { thresholdY.toDp() } - 22.dp)
                .pointerInput(heightPx) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val currentY = WaveformScale.dbfsToY(latestThreshold, heightPx)
                        onThresholdDbfsChange(
                            WaveformScale.yToDbfs(
                                (currentY + dragAmount.y).coerceIn(0f, heightPx),
                                heightPx,
                            ),
                        )
                    }
                },
        )

        latestPlayhead
            ?.takeIf { it in viewport.startMs..viewport.endMs }
            ?.let { playhead ->
                val playheadX = timeToX(playhead, viewport, widthPx)
                Box(
                    modifier = Modifier
                        .width(32.dp)
                        .fillMaxHeight()
                        .offset(x = with(density) { playheadX.toDp() } - 16.dp)
                        .draggable(
                            state = playheadDragState,
                            orientation = Orientation.Horizontal,
                        ),
                )
            }
    }
}

private fun DrawScope.drawWaveform(
    waveform: WaveformData,
    viewport: WaveformViewport,
    color: Color,
) {
    val visible = waveform.visibleIndexRange(viewport.startMs, viewport.endMs)
    if (visible.isEmpty()) return
    val columns = size.width.toInt().coerceAtLeast(1)
    val peaks = FloatArray(columns) { WaveformScale.MIN_DBFS }
    for (index in visible) {
        val x = timeToX(waveform.timesMs[index], viewport, size.width)
        if (x !in 0f..size.width) continue
        val column = x.toInt().coerceIn(0, columns - 1)
        peaks[column] = maxOf(peaks[column], waveform.levelsDbfs[index])
    }
    peaks.forEachIndexed { column, dbfs ->
        if (dbfs <= WaveformScale.MIN_DBFS) return@forEachIndexed
        val bar = WaveformScale.amplitudeBar(dbfs, size.height)
        drawLine(
            color = color,
            start = Offset(column.toFloat(), bar.bottom),
            end = Offset(column.toFloat(), bar.top),
            strokeWidth = 1f,
        )
    }
}

private fun timeToX(
    timeMs: Long,
    viewport: WaveformViewport,
    widthPx: Float,
): Float = ((timeMs - viewport.startMs).toDouble() / viewport.durationMs * widthPx).toFloat()

private fun DrawScope.drawThresholdLabel(
    text: String,
    y: Float,
    textColor: Color,
    textSize: Float,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor.toArgb()
        this.textSize = textSize
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    drawContext.canvas.nativeCanvas.drawText(
        text,
        8f,
        (y - 7f).coerceAtLeast(textSize + 4f),
        paint,
    )
}

private fun DrawScope.drawTimeLabels(
    viewport: WaveformViewport,
    textColor: Color,
    textSize: Float,
) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor.toArgb()
        this.textSize = textSize
    }
    val positions = listOf(0f, 1f / 3f, 2f / 3f, 1f)
    positions.forEach { fraction ->
        val timeMs = viewport.timeAt(fraction)
        val text = formatTimelineTime(timeMs)
        val textWidth = paint.measureText(text)
        val x = (size.width * fraction - textWidth / 2f)
            .coerceIn(0f, size.width - textWidth)
        drawContext.canvas.nativeCanvas.drawText(text, x, size.height - 6f, paint)
    }
}

private fun formatTimelineTime(timeMs: Long): String {
    val totalSeconds = timeMs.coerceAtLeast(0) / 1_000
    val hours = totalSeconds / 3_600
    val minutes = totalSeconds % 3_600 / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
