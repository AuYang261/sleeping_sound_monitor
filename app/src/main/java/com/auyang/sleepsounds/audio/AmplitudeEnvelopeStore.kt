package com.auyang.sleepsounds.audio

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

object AmplitudeEnvelopeStore {
    private const val MAGIC = 0x31535345
    private const val VERSION = 1
    private const val HEADER_BYTES = 12
    private const val BYTES_PER_FRAME = 12
    private const val MAX_FRAME_COUNT = 27 * 60 * 60 * 34

    fun write(
        sessionDir: File,
        chunkIndex: Int,
        frames: List<LevelFrame>,
    ): File {
        if (frames.size > MAX_FRAME_COUNT) {
            throw IOException("音量包络帧数异常：${frames.size}")
        }
        val envelopeDir = File(sessionDir, "envelopes").apply { mkdirs() }
        val destination = File(envelopeDir, "%04d.f32".format(chunkIndex))
        val temporary = File(envelopeDir, "${destination.name}.tmp")
        try {
            DataOutputStream(FileOutputStream(temporary)).use { output ->
                output.writeLittleEndianInt(MAGIC)
                output.writeLittleEndianInt(VERSION)
                output.writeLittleEndianInt(frames.size)
                frames.forEach { frame ->
                    output.writeLong(java.lang.Long.reverseBytes(frame.timeMs))
                    output.writeInt(
                        java.lang.Integer.reverseBytes(
                            java.lang.Float.floatToRawIntBits(frame.rmsDbfs),
                        ),
                    )
                }
            }
            if (destination.exists() && !destination.delete()) {
                throw IOException("无法替换旧音量包络：${destination.name}")
            }
            if (!temporary.renameTo(destination)) {
                throw IOException("无法保存音量包络：${destination.name}")
            }
            return destination
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    fun read(sessionDir: File, chunkIndex: Int): List<LevelFrame> {
        val source = File(
            File(sessionDir, "envelopes"),
            "%04d.f32".format(chunkIndex),
        )
        if (!source.isFile) throw IOException("无法读取音量包络：${source.name}")
        try {
            DataInputStream(FileInputStream(source)).use { input ->
                val magic = input.readLittleEndianInt()
                val version = input.readLittleEndianInt()
                if (magic != MAGIC || version != VERSION) {
                    throw IOException("音量包络版本不受支持")
                }
                val count = input.readLittleEndianInt()
                if (count !in 0..MAX_FRAME_COUNT) {
                    throw IOException("音量包络帧数异常：$count")
                }
                val expectedLength = HEADER_BYTES.toLong() + count.toLong() * BYTES_PER_FRAME
                if (source.length() != expectedLength) {
                    throw IOException("音量包络文件损坏：长度不一致")
                }
                return List(count) {
                    val timeMs = java.lang.Long.reverseBytes(input.readLong())
                    val bits = java.lang.Integer.reverseBytes(input.readInt())
                    LevelFrame(timeMs, java.lang.Float.intBitsToFloat(bits))
                }
            }
        } catch (error: EOFException) {
            throw IOException("音量包络文件损坏：数据不完整", error)
        }
    }

    private fun DataOutputStream.writeLittleEndianInt(value: Int) {
        writeInt(java.lang.Integer.reverseBytes(value))
    }

    private fun DataInputStream.readLittleEndianInt(): Int =
        java.lang.Integer.reverseBytes(readInt())
}
