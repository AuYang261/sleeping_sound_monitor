package com.auyang.sleepsounds.playback

import android.content.Context
import android.net.Uri
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SessionExportWriter(
    context: Context,
    private val exporter: ClipExporter = ClipExporter(),
) {
    private val appContext = context.applicationContext

    suspend fun prepare(
        sessionDir: File,
        chunks: List<AudioChunkEntity>,
    ): File = withContext(Dispatchers.IO) {
        val temporary = File.createTempFile("session-export-", ".m4a", appContext.cacheDir)
        try {
            exporter.exportSession(sessionDir, chunks, temporary)
            temporary
        } catch (error: CancellationException) {
            temporary.delete()
            throw error
        } catch (error: Exception) {
            temporary.delete()
            throw error
        }
    }

    suspend fun save(
        preparedFile: File,
        destinationUri: Uri,
    ) = withContext(Dispatchers.IO) {
        try {
            val output = appContext.contentResolver.openOutputStream(destinationUri, "w")
                ?: throw ExportException("无法写入所选文件")
            output.use { target ->
                preparedFile.inputStream().use { source -> source.copyTo(target, 64 * 1024) }
            }
        } catch (error: CancellationException) {
            deleteDestination(destinationUri)
            throw error
        } catch (error: ExportException) {
            deleteDestination(destinationUri)
            throw error
        } catch (error: Exception) {
            deleteDestination(destinationUri)
            throw ExportException("保存导出文件失败：${error.message}", error)
        }
    }

    private fun deleteDestination(uri: Uri) {
        runCatching { appContext.contentResolver.delete(uri, null, null) }
    }
}
