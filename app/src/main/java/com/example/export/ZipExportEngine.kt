package com.example.export

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.models.LogCategory
import com.example.models.OperationProgress
import com.example.models.ProjectMetadata
import com.example.models.ZipExportMode
import com.example.models.ZipExportResult
import com.example.terminal.LogManager
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext

class ZipExportEngine(
    private val context: Context,
    private val logManager: LogManager
) {
    fun collectCandidateFiles(
        project: ProjectMetadata,
        mode: ZipExportMode,
        selectedRelativePaths: Set<String> = emptySet()
    ): List<Pair<File, String>> {
        val root = File(project.projectDirPath)
        if (!root.exists()) return emptyList()
        val rootCanonical = root.canonicalPath
        val result = mutableListOf<Pair<File, String>>()

        fun addTree(file: File, excludeBuild: Boolean, excludeOriginal: Boolean) {
            if (!file.exists()) return
            file.walkTopDown()
                .onEnter { dir ->
                    val rel = relPath(rootCanonical, dir)
                    if (rel.isEmpty()) true
                    else if (excludeBuild && (rel == "build" || rel.startsWith("build/"))) false
                    else if (excludeOriginal && (rel == "original" || rel.startsWith("original/"))) false
                    else true
                }
                .filter { it.isFile }
                .forEach { f -> result.add(f to relPath(rootCanonical, f)) }
        }

        when (mode) {
            ZipExportMode.COMPLETE_NO_BUILD -> addTree(root, excludeBuild = true, excludeOriginal = true)
            ZipExportMode.COMPLETE_WITH_ORIGINAL_APK -> addTree(root, excludeBuild = true, excludeOriginal = false)
            ZipExportMode.JAVA_ONLY -> addTree(File(root, "java"), excludeBuild = true, excludeOriginal = true)
            ZipExportMode.SMALI_ONLY -> addTree(File(root, "smali"), excludeBuild = true, excludeOriginal = true)
            ZipExportMode.RESOURCES_ONLY -> {
                addTree(File(root, "resources"), excludeBuild = true, excludeOriginal = true)
                addTree(File(root, "assets"), excludeBuild = true, excludeOriginal = true)
            }
            ZipExportMode.MANIFEST_AND_CONFIG -> {
                addTree(File(root, "manifest"), excludeBuild = true, excludeOriginal = true)
                addTree(File(root, "logs"), excludeBuild = true, excludeOriginal = true)
                listOf("project.json", "settings.gradle", "build.gradle").forEach { name ->
                    val f = File(root, name)
                    if (f.exists() && f.isFile) result.add(f to name)
                }
            }
            ZipExportMode.ORIGINAL_APK_ONLY -> {
                addTree(File(root, "original"), excludeBuild = true, excludeOriginal = false)
            }
            ZipExportMode.SELECTED_FILES -> {
                selectedRelativePaths.forEach { rel ->
                    val target = FormatUtils.safeChildFile(root, rel) ?: return@forEach
                    if (target.isDirectory) addTree(target, excludeBuild = false, excludeOriginal = false)
                    else if (target.isFile) result.add(target to relPath(rootCanonical, target))
                }
            }
        }
        return result
    }

    suspend fun exportToUri(
        project: ProjectMetadata,
        destUri: Uri,
        mode: ZipExportMode,
        selectedRelativePaths: Set<String> = emptySet(),
        onProgress: (OperationProgress) -> Unit
    ): Result<ZipExportResult> = withContext(Dispatchers.IO) {
        runCatching {
            val files = collectCandidateFiles(project, mode, selectedRelativePaths)
            if (files.isEmpty()) error("No files found to export for mode '${mode.label}'.")

            val fileName = queryName(destUri) ?: "${project.slug}_Project.zip"
            logManager.info(LogCategory.EXPORT, "Starting ZIP export ($fileName): ${files.size} file(s), mode=${mode.label}")
            onProgress(OperationProgress(true, "Exporting ZIP", "Preparing ${files.size} files...", 0.02f, processedCount = 0, totalCount = files.size))

            val usedNames = HashSet<String>(files.size)
            var duplicateCount = 0
            var writtenEntries = 0
            var totalBytes = 0L
            val buf = ByteArray(32 * 1024)

            context.contentResolver.openOutputStream(destUri, "wt")?.use { rawOut ->
                ZipOutputStream(BufferedOutputStream(rawOut, 64 * 1024)).use { zos ->
                    files.forEachIndexed { idx, (file, rawRel) ->
                        coroutineContext.ensureActive()
                        var entryName = rawRel.replace('\\', '/').trimStart('/')
                        if (!usedNames.add(entryName)) {
                            duplicateCount++
                            val base = entryName.substringBeforeLast('.')
                            val ext = entryName.substringAfterLast('.', "")
                            var copyNum = 2
                            while (!usedNames.add(if (ext.isNotEmpty()) "${base}_$copyNum.$ext" else "${base}_$copyNum")) {
                                copyNum++
                            }
                            entryName = if (ext.isNotEmpty()) "${base}_$copyNum.$ext" else "${base}_$copyNum"
                        }

                        val entry = ZipEntry(entryName).apply { time = file.lastModified() }
                        zos.putNextEntry(entry)
                        BufferedInputStream(FileInputStream(file), 32 * 1024).use { bis ->
                            while (true) {
                                val r = bis.read(buf)
                                if (r <= 0) break
                                zos.write(buf, 0, r)
                                totalBytes += r
                            }
                        }
                        zos.closeEntry()
                        writtenEntries++

                        if (idx % 10 == 0 || idx == files.lastIndex) {
                            val frac = (idx + 1).toFloat() / files.size.toFloat()
                            onProgress(
                                OperationProgress(
                                    active = true,
                                    title = "Exporting ${project.name}",
                                    stage = "${idx + 1}/${files.size} • ${file.name}",
                                    fraction = frac.coerceIn(0f, 0.94f),
                                    processedCount = idx + 1,
                                    totalCount = files.size
                                )
                            )
                        }
                    }
                }
            } ?: error("Storage permission denied or destination URI cannot be opened for writing.")

            // Verify generated ZIP integrity by reading back central directory
            onProgress(OperationProgress(true, "Verifying ZIP", "Checking archive entries...", 0.97f, processedCount = writtenEntries, totalCount = files.size))
            var verifiedCount = 0
            context.contentResolver.openInputStream(destUri)?.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn, 32 * 1024)).use { zis ->
                    while (zis.nextEntry != null) {
                        verifiedCount++
                        zis.closeEntry()
                    }
                }
            } ?: error("Cannot reopen ZIP archive for verification.")

            if (verifiedCount != writtenEntries) {
                error("ZIP verification mismatch: wrote $writtenEntries entries but verified $verifiedCount.")
            }

            logManager.success(
                LogCategory.EXPORT,
                "Verified ZIP export '$fileName': $verifiedCount files (${FormatUtils.formatBytes(totalBytes)}), $duplicateCount duplicates renamed"
            )
            onProgress(OperationProgress(active = false))
            ZipExportResult(
                outputUriString = destUri.toString(),
                fileName = fileName,
                fileCount = verifiedCount,
                totalBytes = totalBytes,
                duplicateCount = duplicateCount,
                verified = true,
                modeLabel = mode.label,
                timestampMs = System.currentTimeMillis()
            )
        }.onFailure { err ->
            logManager.error(LogCategory.EXPORT, "ZIP export failed: ${err.message}")
            onProgress(OperationProgress(active = false))
        }
    }

    private fun relPath(rootCanonical: String, file: File): String =
        file.canonicalPath.removePrefix(rootCanonical)
            .trimStart(File.separatorChar)
            .replace(File.separatorChar, '/')

    private fun queryName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
}
