package com.auyang.sleepsounds.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import kotlin.math.log10
import kotlin.math.sqrt

fun interface PcmLevelSource {
    fun decode(file: File, startMs: Long): Sequence<LevelFrame>
}

object PcmLevelProcessor {
    fun framesFromPcm(
        samples: ShortArray,
        sampleRate: Int,
        frameMs: Int,
        startMs: Long,
    ): List<LevelFrame> {
        if (sampleRate <= 0 || frameMs <= 0) return emptyList()
        val samplesPerFrame = sampleRate.toLong() * frameMs / 1_000L
        if (samplesPerFrame <= 0) return emptyList()
        val frameCount = samples.size / samplesPerFrame
        if (frameCount == 0L) return emptyList()

        return List(frameCount.toInt()) { frameIndex ->
            val offset = (frameIndex * samplesPerFrame).toInt()
            var squareSum = 0.0
            repeat(samplesPerFrame.toInt()) { index ->
                val normalized = samples[offset + index] / 32_768.0
                squareSum += normalized * normalized
            }
            val rms = sqrt(squareSum / samplesPerFrame)
            val dbfs = if (rms <= 0.0) {
                -96f
            } else {
                (20.0 * log10(rms)).toFloat().coerceAtLeast(-96f)
            }
            val timeMs = startMs + (offset.toLong() * 1_000L / sampleRate)
            LevelFrame(timeMs, dbfs)
        }
    }
}

class AudioLevelDecoder : PcmLevelSource {
    override fun decode(file: File, startMs: Long): Sequence<LevelFrame> = sequence {
        val mono = decodeMono(file)
        val samples16k = if (mono.sampleRate == TARGET_SAMPLE_RATE) {
            mono.samples
        } else {
            resampleLinear(mono.samples, mono.sampleRate, TARGET_SAMPLE_RATE)
        }
        yieldAll(
            PcmLevelProcessor.framesFromPcm(
                samples = samples16k,
                sampleRate = TARGET_SAMPLE_RATE,
                frameMs = FRAME_MS,
                startMs = startMs,
            ),
        )
    }

    private fun decodeMono(file: File): MonoPcm {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(file.absolutePath)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index)
                    .getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            } ?: error("文件中没有音频轨道：${file.name}")
            extractor.selectTrack(trackIndex)
            val inputFormat = extractor.getTrackFormat(trackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val sampleAccumulator = ShortAccumulator()
            val bufferInfo = MediaCodec.BufferInfo()
            var outputFormat = inputFormat
            var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var inputEnded = false
            var outputEnded = false

            while (!outputEnded) {
                if (!inputEnded) {
                    val inputIndex = codec.dequeueInputBuffer(10_000)
                    if (inputIndex >= 0) {
                        val buffer = codec.getInputBuffer(inputIndex)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                            )
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(
                                inputIndex,
                                0,
                                size,
                                extractor.sampleTime,
                                0,
                            )
                            extractor.advance()
                        }
                    }
                }

                when (val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000)) {
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        outputFormat = codec.outputFormat
                        sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channelCount = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    else -> if (outputIndex >= 0) {
                        val output = codec.getOutputBuffer(outputIndex)!!
                        if (bufferInfo.size > 0) {
                            output.position(bufferInfo.offset)
                            output.limit(bufferInfo.offset + bufferInfo.size)
                            val shorts = output.order(java.nio.ByteOrder.nativeOrder()).asShortBuffer()
                            while (shorts.remaining() >= channelCount) {
                                var sum = 0
                                repeat(channelCount) { sum += shorts.get() }
                                sampleAccumulator.add((sum / channelCount).toShort())
                            }
                        }
                        outputEnded =
                            bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(outputIndex, false)
                    }
                }
            }
            if (sampleRate <= 0 || channelCount <= 0) {
                error("音频编码参数无效：${file.name}")
            }
            return MonoPcm(sampleAccumulator.toShortArray(), sampleRate)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun resampleLinear(
        source: ShortArray,
        sourceRate: Int,
        targetRate: Int,
    ): ShortArray {
        if (source.isEmpty() || sourceRate == targetRate) return source
        val targetSize = (source.size.toLong() * targetRate / sourceRate)
            .coerceAtLeast(1)
            .toInt()
        return ShortArray(targetSize) { index ->
            val sourcePosition = index.toDouble() * sourceRate / targetRate
            val lower = sourcePosition.toInt().coerceIn(0, source.lastIndex)
            val upper = (lower + 1).coerceAtMost(source.lastIndex)
            val fraction = sourcePosition - lower
            (source[lower] + (source[upper] - source[lower]) * fraction)
                .toInt()
                .toShort()
        }
    }

    private data class MonoPcm(
        val samples: ShortArray,
        val sampleRate: Int,
    )

    private class ShortAccumulator(initialCapacity: Int = 1_048_576) {
        private var values = ShortArray(initialCapacity)
        private var size = 0

        fun add(value: Short) {
            if (size == values.size) values = values.copyOf(values.size * 2)
            values[size++] = value
        }

        fun toShortArray(): ShortArray = values.copyOf(size)
    }

    private companion object {
        const val TARGET_SAMPLE_RATE = 16_000
        const val FRAME_MS = 30
    }
}
