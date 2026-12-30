package com.example.export

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.example.models.ApkExportResult
import com.example.models.InstalledAppInfo
import com.example.models.LogCategory
import com.example.models.OperationProgress
import com.example.terminal.LogManager
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import kotlin.coroutines.coroutineContext

class ApkExporter(
    private val context: Context,
    private val logManager: LogManager
) {
    suspend fun exportAppToFolder(
        app: InstalledAppInfo,
        treeUri: Uri,
        onProgress: (OperationProgress) -> Unit
    ): Result<ApkExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Cannot access selected destination folder.")

            val safeFolderName = FormatUtils.toSafeSlug(app.appName.ifBlank { app.packageName })
            val appFolder = rootDoc.findFile(safeFolderName)?.takeIf { it.isDirectory }
                ?: rootDoc.createDirectory(safeFolderName)
                ?: error("Could not create folder '$safeFolderName' inside selected directory.")

            val sources = mutableListOf<Pair<File, String>>()
            val baseFile = File(app.sourceDir)
            if (baseFile.exists() && baseFile.canRead()) {
                sources.add(baseFile to "base.apk")
            } else {
                error("Base APK is not readable at ${app.sourceDir}.")
            }

            app.splitSourceDirs.forEachIndexed { idx, path ->
                val f = File(path)
                if (f.exists() && f.canRead()) {
                    val cleanName = f.name.ifBlank { "split_$idx.apk" }
                    sources.add(f to cleanName)
                } else {
                    logManager.warn(LogCategory.EXPORT, "Split APK unreadable or missing: $path")
                }
            }

            logManager.info(LogCategory.EXPORT, "Exporting ${app.appName} (${sources.size} APK file(s)) to $safeFolderName/")
            val exportedNames = mutableListOf<String>()
            var totalBytes = 0L
            val buf = ByteArray(64 * 1024)

            sources.forEachIndexed { idx, (srcFile, targetName) ->
                coroutineContext.ensureActive()
                onProgress(
                    OperationProgress(
                        active = true,
                        title = "Exporting ${app.appName}",
                        stage = "${idx + 1}/${sources.size} • $targetName",
                        fraction = (idx.toFloat() / sources.size.toFloat()).coerceIn(0f, 0.95f),
                        processedCount = idx,
                        totalCount = sources.size
                    )
                )

                appFolder.findFile(targetName)?.delete()
                val destDoc = appFolder.createFile("application/vnd.android.package-archive", targetName)
                    ?: error("Could not create '$targetName' in destination folder.")

                context.contentResolver.openOutputStream(destDoc.uri, "wt")?.use { out ->
                    BufferedInputStream(FileInputStream(srcFile), 64 * 1024).use { input ->
                        while (true) {
                            val r = input.read(buf)
                            if (r <= 0) break
                            out.write(buf, 0, r)
                            totalBytes += r
                        }
                    }
                } ?: error("Failed to write $targetName")

                exportedNames.add(targetName)
                logManager.info(LogCategory.EXPORT, "Copied $targetName (${FormatUtils.formatBytes(srcFile.length())})")
            }

            val isSplit = app.splitSourceDirs.isNotEmpty()
            val note = if (isSplit) {
                "Exported ${exportedNames.size} split APK files. Note: Split applications usually require the complete split set to install."
            } else {
                "Exported base APK (${FormatUtils.formatBytes(totalBytes)}) cleanly without modification."
            }
            logManager.success(LogCategory.EXPORT, "Export complete: $safeFolderName/ (${exportedNames.joinToString()})")
            onProgress(OperationProgress(active = false))

            ApkExportResult(
                appName = app.appName,
                packageName = app.packageName,
                versionName = app.versionName,
                folderDisplayName = safeFolderName,
                exportedFiles = exportedNames,
                totalBytes = totalBytes,
                isSplitApp = isSplit,
                success = true,
                message = note
            )
        }.onFailure { err ->
            logManager.error(LogCategory.EXPORT, "APK export failed: ${err.message}")
            onProgress(OperationProgress(active = false))
        }
    }
}
