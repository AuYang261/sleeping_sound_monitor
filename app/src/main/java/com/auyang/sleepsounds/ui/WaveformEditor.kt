package com.auyang.sleepsounds.ui

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import com.auyang.sleepsounds.sleep.StageSpan
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.style.TextOverflow
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.waveform.WaveformData
import com.auyang.sleepsounds.waveform.WaveformViewport
import kotlin.math.roundToLong

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WaveformEditor(
    waveform: WaveformData?,
    durationMs: Long,
    events: List<SoundEvent>,
    thresholdDbfs: Float,
    onThresholdDbfsChange: (Float) -> Unit,
    playheadMs: Long? = null,
    absolutePlayheadText: String? = null,
    isPlaying: Boolean = false,
    onPlayheadSeek: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    height: Dp = 260.dp,
    fillAvailableHeight: Boolean = false,
    stages: List<StageSpan> = emptyList(),
    tags: List<WaveformTag> = emptyList(),
    onTagClick: (WaveformTag) -> Unit = {},
    onTagDelete: (WaveformTag) -> Unit = {},
) {
    val totalDuration = durationMs.coerceAtLeast(1)
    var viewport by remember(totalDuration) {
        mutableStateOf(WaveformViewport.full(totalDuration))
    }
    val latestViewport by rememberUpdatedState(viewport)
    val latestThreshold by rememberUpdatedState(thresholdDbfs)
    val latestPlayhead by rememberUpdatedState(playheadMs)
    val density = LocalDensity.current
    val labelTextSize = with(density) { 10.sp.toPx() }
    val thresholdColor = Color(0xFFE5A72F)
    val playheadColor = Color(0xFFD84A4A)
    val eventRegionColor = Color(0x33405A88)
    val eventOutlineColor = Color(0xFF405A88)
    val gridColor = Color(0x1F45546B)
    val textColor = Color(0xFF637083)
    val tagColor = Color(0xFF168C7D)
    val tagFontSize = 9.sp
    val tagLineHeight = 10.sp
    val tagHorizontalPadding = 4.dp
    val tagVerticalPadding = 1.dp
    val tagMaxWidth = 96.dp
    val tagLabelWidths = remember(tags, density) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { tagFontSize.toPx() }
            typeface = android.graphics.Typeface.DEFAULT
        }
        val horizontalPaddingPx = with(density) { tagHorizontalPadding.toPx() }
        val maxWidthPx = with(density) { tagMaxWidth.toPx() }
        tags.associate { tag ->
            tag.id to TagMarkerLayout.labelWidth(
                textWidthPx = textPaint.measureText(tag.name),
                horizontalPaddingPx = horizontalPaddingPx,
                maxWidthPx = maxWidthPx,
            )
        }
    }
    val waveformAxis = remember(waveform) {
        WaveformAxis.fromWaveform(waveform)
    }
    var dragOriginMs by remember { mutableStateOf<Long?>(null) }
    var dragPlayheadMs by remember { mutableStateOf<Long?>(null) }
    var dragDeltaPx by remember { mutableStateOf(0f) }
    var selectedTag by remember { mutableStateOf<WaveformTag?>(null) }
    val displayedPlayheadMs = dragPlayheadMs ?: playheadMs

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
    Column(sizedModifier) {
        if (stages.isNotEmpty()) {
            if (fillAvailableHeight) Spacer(Modifier.height(58.dp))
            StageTrack(stages, viewport, displayedPlayheadMs)
        }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val heightPx = with(density) { maxHeight.toPx() }
        val widthPx = with(density) { maxWidth.toPx() }
        val thresholdY = waveformAxis.dbfsToY(latestThreshold, heightPx)
        val playheadDragState = rememberDraggableState { delta ->
            val origin = dragOriginMs ?: return@rememberDraggableState
            dragDeltaPx += delta
            dragPlayheadMs = PlayheadDragMath.timeAt(
                startMs = origin,
                deltaPx = dragDeltaPx,
                viewport = latestViewport,
                widthPx = widthPx,
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(totalDuration) {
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
            listOf(0f, 1f / 3f, 2f / 3f, 1f).forEach { fraction ->
                val y = fraction * size.height
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            }
            val columns = size.width.toInt().coerceAtLeast(2)
            val eventBars = EventTimelineLayout.visibleBars(events, viewport)
            eventBars.forEach { event ->
                val left = event.startFraction * size.width
                val right = event.endFraction * size.width
                drawRect(
                    color = eventRegionColor,
                    topLeft = Offset(left, 0f),
                    size = Size(width = (right - left).coerceAtLeast(1f), height = size.height),
                )
            }
            val displayCurve = EventTimelineLayout.curveFromAudio(
                waveform = waveform,
                viewport = viewport,
                columns = columns,
            )
            val curvePath = Path()
            displayCurve.forEachIndexed { index, dbfs ->
                val x = size.width * index / (columns - 1).coerceAtLeast(1)
                val y = waveformAxis.dbfsToY(dbfs, size.height)
                if (index == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
            }
            drawPath(
                path = curvePath,
                color = eventOutlineColor,
                style = Stroke(width = 2f),
            )

            tags.forEach { tag ->
                val x = TagMarkerLayout.xFor(tag.timeMs, viewport, size.width)
                    ?: return@forEach
                drawLine(
                    color = tagColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 2f,
                )
                drawCircle(
                    color = tagColor,
                    radius = 5f,
                    center = Offset(x, 5f),
                )
            }

            displayedPlayheadMs?.let { playhead ->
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

            absolutePlayheadText?.let { label ->
                val playhead = displayedPlayheadMs ?: return@let
                if (playhead !in viewport.startMs..viewport.endMs) return@let
                val x = timeToX(playhead, viewport, size.width)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = playheadColor.toArgb()
                    textSize = labelTextSize
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }
                val stage = stages.find { playhead in it.startMs until it.endMs }?.stage
                val caption = if (stage == null) label else "$label · ${stage.title}"
                val textWidth = paint.measureText(caption)
                val horizontalPadding = 6f
                val labelWidth = textWidth + horizontalPadding * 2
                val labelHeight = labelTextSize + 8f
                val left = PlayheadLabelLayout.leftFor(x, labelWidth, size.width)
                val top = size.height - labelHeight - 18f
                drawRoundRect(
                    color = Color(0xE6FFFFFF),
                    topLeft = Offset(left, top),
                    size = Size(labelWidth, labelHeight),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f),
                )
                drawContext.canvas.nativeCanvas.drawText(
                    caption,
                    left + horizontalPadding,
                    top + labelTextSize + 1f,
                    paint,
                )
            }

            val lineY = waveformAxis.dbfsToY(latestThreshold, size.height)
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
                        val currentY = waveformAxis.dbfsToY(latestThreshold, heightPx)
                        onThresholdDbfsChange(
                            waveformAxis.yToDbfs(
                                (currentY + dragAmount.y).coerceIn(0f, heightPx),
                                heightPx,
                            ),
                        )
                    }
                },
        )

        displayedPlayheadMs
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
                            onDragStarted = {
                                latestPlayhead?.let { current ->
                                    dragOriginMs = current
                                    dragDeltaPx = 0f
                                    dragPlayheadMs = current
                                }
                            },
                            onDragStopped = {
                                val finalPlayhead = dragPlayheadMs
                                dragOriginMs = null
                                dragDeltaPx = 0f
                                dragPlayheadMs = null
                                finalPlayhead?.let(onPlayheadSeek)
                            },
                        ),
                )
            }

        val visibleTags = tags.mapNotNull { tag ->
            TagMarkerLayout.xFor(tag.timeMs, viewport, widthPx)?.let { x -> tag to x }
        }
        visibleTags.forEachIndexed { index, (tag, centerX) ->
            val tagBoxWidthPx = tagLabelWidths[tag.id] ?: 0f
            val leftPx = TagMarkerLayout.boxLeft(centerX, tagBoxWidthPx, widthPx)
            Box(
                modifier = Modifier
                    .offset(
                        x = with(density) { leftPx.toDp() },
                        y = (3 + (index % 3) * 20).dp,
                    )
                    .widthIn(max = tagMaxWidth)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xE8E5F5F2))
                    .combinedClickable(
                        onClick = { onTagClick(tag) },
                        onLongClick = { selectedTag = tag },
                    )
                    .padding(
                        horizontal = tagHorizontalPadding,
                        vertical = tagVerticalPadding,
                    ),
            ) {
                Text(
                    text = tag.name,
                    color = tagColor,
                    fontSize = tagFontSize,
                    lineHeight = tagLineHeight,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

    selectedTag?.let { tag ->
        AlertDialog(
            onDismissRequest = { selectedTag = null },
            title = { Text("标签：${tag.name}") },
            text = {
                Text(
                    "录音位置：${TagMarkerLayout.positionText(tag.timeMs)}\n\n" +
                        "删除只移除这个标签，不会删除录音。",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTag = null
                        onTagDelete(tag)
                    },
                ) {
                    Text("删除")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedTag = null }) {
                    Text("关闭")
                }
            },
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
