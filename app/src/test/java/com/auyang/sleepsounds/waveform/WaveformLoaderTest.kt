package com.auyang.sleepsounds.waveform

import com.auyang.sleepsounds.audio.AmplitudeEnvelopeStore
import com.auyang.sleepsounds.audio.LevelFrame
import com.auyang.sleepsounds.data.AudioChunkEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WaveformLoaderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `chunks are merged into sorted waveform arrays`() = runTest {
        val sessionDir = temporaryFolder.newFolder("session")
        AmplitudeEnvelopeStore.write(
            sessionDir,
            chunkIndex = 2,
            frames = listOf(LevelFrame(9_000, -12f)),
        )
        AmplitudeEnvelopeStore.write(
            sessionDir,
            chunkIndex = 0,
            frames = listOf(
                LevelFrame(1_000, -40f),
                LevelFrame(1_030, -35f),
            ),
        )
        AmplitudeEnvelopeStore.write(
            sessionDir,
            chunkIndex = 1,
            frames = listOf(LevelFrame(5_000, -20f)),
        )

        val waveform = WaveformLoader().load(
            sessionDir = sessionDir,
            chunks = listOf(
                chunk(index = 1, startMs = 5_000),
                chunk(index = 2, startMs = 9_000),
                chunk(index = 0, startMs = 1_000),
            ),
        )

        assertArrayEquals(
            longArrayOf(1_000, 1_030, 5_000, 9_000),
            waveform.timesMs,
        )
        assertArrayEquals(
            floatArrayOf(-40f, -35f, -20f, -12f),
            waveform.levelsDbfs,
            0.001f,
        )
    }

    private fun chunk(index: Int, startMs: Long) = AudioChunkEntity(
        id = index.toLong() + 1,
        sessionId = 1,
        chunkIndex = index,
        fileName = "%04d.m4a".format(index),
        startMs = startMs,
        durationMs = 10_000,
    )
}
