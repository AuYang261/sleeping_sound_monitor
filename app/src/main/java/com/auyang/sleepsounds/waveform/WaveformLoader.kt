package com.auyang.sleepsounds.waveform

import com.auyang.sleepsounds.audio.AmplitudeEnvelopeStore
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class WaveformLoader {
    suspend fun load(
        sessionDir: File,
        chunks: List<AudioChunkEntity>,
    ): WaveformData = withContext(Dispatchers.IO) {
        val frames = chunks
            .sortedBy { it.chunkIndex }
            .flatMap { chunk ->
                runCatching {
                    AmplitudeEnvelopeStore.read(sessionDir, chunk.chunkIndex)
                }.getOrDefault(emptyList())
            }
            .sortedBy { it.timeMs }

        WaveformData(
            timesMs = LongArray(frames.size) { frames[it].timeMs },
            levelsDbfs = FloatArray(frames.size) { frames[it].rmsDbfs },
        )
    }
}
