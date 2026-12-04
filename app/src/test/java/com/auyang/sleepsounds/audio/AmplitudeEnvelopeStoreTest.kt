package com.auyang.sleepsounds.audio

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AmplitudeEnvelopeStoreTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `480 samples at sixteen kilohertz produce one thirty millisecond frame`() {
        val samples = ShortArray(480) { if (it % 2 == 0) Short.MAX_VALUE else Short.MIN_VALUE }

        val frames = PcmLevelProcessor.framesFromPcm(
            samples = samples,
            sampleRate = 16_000,
            frameMs = 30,
            startMs = 1_000,
        )

        assertEquals(1, frames.size)
        assertEquals(1_000, frames.single().timeMs)
        assertEquals(0f, frames.single().rmsDbfs, 0.01f)
    }

    @Test
    fun `479 samples do not produce a complete frame`() {
        val frames = PcmLevelProcessor.framesFromPcm(
            samples = ShortArray(479),
            sampleRate = 16_000,
            frameMs = 30,
            startMs = 0,
        )

        assertEquals(emptyList<LevelFrame>(), frames)
    }

    @Test
    fun `silent input uses negative ninety six dBFS floor`() {
        val frames = PcmLevelProcessor.framesFromPcm(
            samples = ShortArray(480),
            sampleRate = 16_000,
            frameMs = 30,
            startMs = 0,
        )

        assertEquals(-96f, frames.single().rmsDbfs)
    }

    @Test
    fun `envelope survives versioned disk round trip`() {
        val sessionDir = temporaryFolder.newFolder("session")
        val frames = listOf(
            LevelFrame(timeMs = 0, rmsDbfs = -96f),
            LevelFrame(timeMs = 30, rmsDbfs = -12.25f),
            LevelFrame(timeMs = 8 * 60 * 60 * 1_000L, rmsDbfs = -31.5f),
        )

        AmplitudeEnvelopeStore.write(sessionDir, chunkIndex = 3, frames)
        val restored = AmplitudeEnvelopeStore.read(sessionDir, chunkIndex = 3)

        assertEquals(frames, restored)
    }

    @Test
    fun `truncated envelope throws readable IO exception`() {
        val sessionDir = temporaryFolder.newFolder("session")
        val storage = AmplitudeEnvelopeStore.write(
            sessionDir,
            chunkIndex = 0,
            frames = listOf(LevelFrame(123, -20f), LevelFrame(153, -21f)),
        )
        RandomAccessFile(storage, "rw").use { it.setLength(storage.length() - 3) }

        val error = assertThrows(IOException::class.java) {
            AmplitudeEnvelopeStore.read(sessionDir, chunkIndex = 0)
        }

        assertEquals(true, error.message?.contains("损坏"))
    }
}
