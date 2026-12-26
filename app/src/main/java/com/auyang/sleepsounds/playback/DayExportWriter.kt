package com.auyang.sleepsounds.playback

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.auyang.sleepsounds.data.AudioChunkEntity
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DayExportResult(
    val exportedCount: Int,
    val failedCount: Int,
)

class DayExportWriter(
    context: Context,
    private val exporter: ClipExporter = ClipExporter(),
) {
    private val appContext = context.applicationContext

    suspend fun export(
        treeUri: Uri,
        plans: List<DayExportPlan>,
        loadSession: suspend (Long) -> Pair<File, List<AudioChunkEntity>>,
    ): DayExportResult = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(appContext, treeUri)
            ?: throw ExportException("无法打开所选目录")
        if (!root.isDirectory || !root.canWrite()) {
            throw ExportException("所选目录不可写")
        }
        var exported = 0
        var failed = 0
        plans.forEach { plan ->
            val temporary = File(appContext.cacheDir, "day-export-${plan.session.id}.m4a")
            var destination: DocumentFile? = null
            try {
                val (sessionDir, chunks) = loadSession(plan.session.id)
                exporter.exportSession(sessionDir, chunks, temporary)
                val existingNames = root.listFiles().mapNotNull { it.name }.toSet()
                val fileName = DayExportPlanner.uniqueFileName(plan.fileName, existingNames)
                destination = root.createFile("audio/mp4", fileName)
                    ?: throw ExportException("无法创建文件：$fileName")
                val output = appContext.contentResolver.openOutputStream(destination.uri, "w")
                    ?: throw ExportException("无法写入文件：$fileName")
                output.use { target -> temporary.inputStream().use { source -> source.copyTo(target) } }
                exported += 1
            } catch (error: CancellationException) {
                destination?.delete()
                throw error
            } catch (_: Exception) {
                destination?.delete()
                failed += 1
            } finally {
                temporary.delete()
            }
        }
        DayExportResult(exportedCount = exported, failedCount = failed)
    }
}
