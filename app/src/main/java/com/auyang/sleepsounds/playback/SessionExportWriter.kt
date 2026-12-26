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

    suspend fun export(
        destinationUri: Uri,
        sessionDir: File,
        chunks: List<AudioChunkEntity>,
    ) = withContext(Dispatchers.IO) {
        val temporary = File.createTempFile("session-export-", ".m4a", appContext.cacheDir)
        var startedWriting = false
        try {
            exporter.exportSession(sessionDir, chunks, temporary)
            val output = appContext.contentResolver.openOutputStream(destinationUri, "w")
                ?: throw ExportException("无法写入所选文件")
            startedWriting = true
            output.use { target ->
                temporary.inputStream().use { source -> source.copyTo(target, 64 * 1024) }
            }
        } catch (error: CancellationException) {
            if (startedWriting) deleteDestination(destinationUri)
            throw error
        } catch (error: ExportException) {
            if (startedWriting) deleteDestination(destinationUri)
            throw error
        } catch (error: Exception) {
            if (startedWriting) deleteDestination(destinationUri)
            throw ExportException("保存导出文件失败：${error.message}", error)
        } finally {
            temporary.delete()
        }
    }

    private fun deleteDestination(uri: Uri) {
        runCatching { appContext.contentResolver.delete(uri, null, null) }
    }
}
