package com.auyang.sleepsounds.playback

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.auyang.sleepsounds.audio.SoundEvent
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ExportException(message: String, cause: Throwable? = null) : Exception(message, cause)

class ClipExporter {
    suspend fun exportSession(
        sessionDir: File,
        chunks: List<AudioChunkEntity>,
        destinationFile: File,
    ) {
        val durationMs = DayExportPlanner.fullSessionDurationMs(chunks)
        if (durationMs <= 0L) throw ExportException("录音没有可导出的音频")
        export(
            sessionDir = sessionDir,
            chunks = chunks,
            event = SoundEvent(
                startMs = 0L,
                endMs = durationMs,
                peakDbfs = 0f,
            ),
            destinationFile = destinationFile,
        )
    }

    suspend fun export(
        sessionDir: File,
        chunks: List<AudioChunkEntity>,
        event: SoundEvent,
        destinationFile: File,
    ) {
        withContext(Dispatchers.IO) {
            destinationFile.parentFile?.mkdirs()
            destinationFile.delete()
            val selected = TimelineMapper.chunksForEvent(chunks, event)
            if (selected.isEmpty()) throw ExportException("事件没有对应的音频分块")

            var muxer: MediaMuxer? = null
            var muxerStarted = false
            try {
                muxer = MediaMuxer(
                    destinationFile.absolutePath,
                    MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4,
                )
                var outputTrack = -1
                var referenceFormat: MediaFormat? = null
                var samplesWritten = 0

                selected.forEach { chunk ->
                    val sourceFile = File(File(sessionDir, "full"), chunk.fileName)
                    if (!sourceFile.isFile) throw ExportException("缺少音频分块：${chunk.fileName}")
                    val extractor = MediaExtractor()
                    try {
                        extractor.setDataSource(sourceFile.absolutePath)
                        val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                            extractor.getTrackFormat(index)
                                .getString(MediaFormat.KEY_MIME)
                                ?.startsWith("audio/") == true
                        } ?: throw ExportException("分块没有音频轨道：${chunk.fileName}")
                        extractor.selectTrack(trackIndex)
                        val format = extractor.getTrackFormat(trackIndex)
                        if (referenceFormat == null) {
                            referenceFormat = format
                            outputTrack = muxer!!.addTrack(format)
                            muxer!!.start()
                            muxerStarted = true
                        } else if (!compatible(referenceFormat!!, format)) {
                            throw ExportException("跨分块音频编码格式不一致，无法无损导出")
                        }

                        val localStartUs = (
                            max(0, event.startMs - chunk.startMs) * 1_000L
                            )
                        val localEndUs = (
                            min(chunk.durationMs, event.endMs - chunk.startMs) * 1_000L
                            )
                        extractor.seekTo(localStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        val globalShiftUs = chunk.startMs * 1_000L - event.startMs * 1_000L
                        val info = MediaCodec.BufferInfo()
                        val sampleBuffer = java.nio.ByteBuffer.allocateDirect(256 * 1024)

                        while (true) {
                            val sampleTimeUs = extractor.sampleTime
                            if (sampleTimeUs < 0 || sampleTimeUs >= localEndUs) break
                            val size = extractor.readSampleData(sampleBuffer, 0)
                            if (size < 0) break
                            sampleBuffer.position(0)
                            sampleBuffer.limit(size)
                            if (sampleTimeUs >= localStartUs) {
                                var bufferFlags = 0
                                if (
                                    extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                                ) {
                                    bufferFlags = bufferFlags or MediaCodec.BUFFER_FLAG_KEY_FRAME
                                }
                                if (
                                    extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0
                                ) {
                                    bufferFlags = bufferFlags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
                                }
                                info.set(
                                    0,
                                    size,
                                    (sampleTimeUs + globalShiftUs).coerceAtLeast(0),
                                    bufferFlags,
                                )
                                muxer!!.writeSampleData(outputTrack, sampleBuffer, info)
                                samplesWritten += 1
                            }
                            extractor.advance()
                        }
                    } finally {
                        extractor.release()
                    }
                }

                if (samplesWritten == 0) throw ExportException("没有可导出的音频样本")
            } catch (error: ExportException) {
                throw error
            } catch (error: Exception) {
                throw ExportException("导出音频失败：${error.message}", error)
            } finally {
                runCatching { if (muxerStarted) muxer?.stop() }
                runCatching { muxer?.release() }
                if (!destinationFile.isFile || destinationFile.length() == 0L) {
                    destinationFile.delete()
                }
            }
        }
    }

    private fun compatible(expected: MediaFormat, actual: MediaFormat): Boolean =
        expected.getString(MediaFormat.KEY_MIME) == actual.getString(MediaFormat.KEY_MIME) &&
            expected.getInteger(MediaFormat.KEY_SAMPLE_RATE) ==
            actual.getInteger(MediaFormat.KEY_SAMPLE_RATE) &&
            expected.getInteger(MediaFormat.KEY_CHANNEL_COUNT) ==
            actual.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
}
