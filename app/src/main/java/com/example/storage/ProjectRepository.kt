package com.example.storage

import android.content.Context
import android.net.Uri
import com.example.models.BuildRecord
import com.example.models.ProjectFileNode
import com.example.models.ProjectMetadata
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class ProjectRepository(
    private val context: Context,
    private val database: AppDatabase
) {
    val workspaceRoot: File = File(context.filesDir, "APKStudioProjects").apply { mkdirs() }
    val exportsRoot: File = File(context.filesDir, "exports").apply { mkdirs() }

    val projects: Flow<List<ProjectMetadata>> =
        database.projectDao().observeAll().map { list -> list.map { it.toModel() } }

    val buildHistory: Flow<List<BuildRecord>> =
        database.buildHistoryDao().observeAll().map { list -> list.map { it.toModel() } }

    suspend fun saveProject(metadata: ProjectMetadata) = withContext(Dispatchers.IO) {
        val dir = File(metadata.projectDirPath).apply { mkdirs() }
        writeProjectJson(dir, metadata)
        database.projectDao().upsert(ProjectEntity.fromModel(metadata))
    }

    suspend fun recordBuild(record: BuildRecord): Long = withContext(Dispatchers.IO) {
        database.buildHistoryDao().insert(
            BuildHistoryEntity(
                projectId = record.projectId,
                projectName = record.projectName,
                packageName = record.packageName,
                variant = record.variant,
                abiTarget = record.abiTarget,
                signingMode = record.signingMode,
                outputApkPath = record.outputApkPath,
                outputSizeBytes = record.outputSizeBytes,
                durationMs = record.durationMs,
                verified = record.verified,
                verifySchemes = record.verifySchemes,
                signerFingerprint = record.signerFingerprint,
                status = record.status,
                errorSummary = record.errorSummary,
                timestampMs = record.timestampMs
            )
        )
    }

    suspend fun deleteBuildRecord(id: Long) = withContext(Dispatchers.IO) {
        database.buildHistoryDao().deleteById(id)
    }

    suspend fun clearBuildHistory() = withContext(Dispatchers.IO) {
        database.buildHistoryDao().clearAll()
    }

    suspend fun incrementModification(projectId: String) = withContext(Dispatchers.IO) {
        val current = database.projectDao().getById(projectId)?.toModel() ?: return@withContext
        val updated = current.copy(
            modificationsCount = current.modificationsCount + 1,
            updatedAt = System.currentTimeMillis()
        )
        saveProject(updated)
    }

    suspend fun createBlankProject(name: String, packageName: String): ProjectMetadata =
        withContext(Dispatchers.IO) {
            val slug = uniqueSlug(FormatUtils.toSafeSlug(name))
            val dir = createProjectSkeleton(File(workspaceRoot, slug))
            val manifestXml = """
                <?xml version="1.0" encoding="utf-8"?>
                <manifest xmlns:android="http://schemas.android.com/apk/res/android"
                    package="$packageName"
                    android:versionCode="1"
                    android:versionName="1.0">

                    <uses-sdk android:minSdkVersion="24" android:targetSdkVersion="35" />

                    <application
                        android:label="$name"
                        android:allowBackup="true"
                        android:supportsRtl="true"
                        android:theme="@style/Theme.App">
                        <activity
                            android:name=".MainActivity"
                            android:exported="true">
                            <intent-filter>
                                <action android:name="android.intent.action.MAIN" />
                                <category android:name="android.intent.category.LAUNCHER" />
                            </intent-filter>
                        </activity>
                    </application>
                </manifest>
            """.trimIndent()
            File(dir, "manifest/AndroidManifest.xml").writeText(manifestXml)
            File(dir, "resources/res/values/strings.xml").apply {
                parentFile?.mkdirs()
                writeText(
                    """
                    <?xml version="1.0" encoding="utf-8"?>
                    <resources>
                        <string name="app_name">$name</string>
                    </resources>
                    """.trimIndent()
                )
            }
            File(dir, "resources/res/values/colors.xml").writeText(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <resources>
                    <color name="colorPrimary">#3B82F6</color>
                    <color name="colorAccent">#8B5CF6</color>
                    <color name="backgroundDark">#0D1117</color>
                </resources>
                """.trimIndent()
            )
            File(dir, "resources/res/values/dimens.xml").writeText(
                """
                <?xml version="1.0" encoding="utf-8"?>
                <resources>
                    <dimen name="spacing_standard">16dp</dimen>
                    <dimen name="corner_radius">12dp</dimen>
                </resources>
                """.trimIndent()
            )

            val now = System.currentTimeMillis()
            val metadata = ProjectMetadata(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                slug = slug,
                packageName = packageName.trim(),
                versionName = "1.0",
                versionCode = 1L,
                minSdk = 24,
                targetSdk = 35,
                compileSdk = 35,
                buildToolsVersion = "35.0.0",
                originalApkPath = "",
                originalApkSize = 0L,
                splitApkCount = 0,
                projectDirPath = dir.absolutePath,
                createdAt = now,
                updatedAt = now,
                availableAbis = emptyList(),
                dexFileCount = 0,
                classCount = 0,
                resourceCount = 3,
                assetCount = 0,
                originalSignerSha256 = "None (blank workspace)",
                originalSignerSubject = "Not yet built"
            )
            saveProject(metadata)
            metadata
        }

    fun createProjectSkeleton(rootDir: File): File {
        listOf(
            "original",
            "java",
            "smali",
            "dex",
            "resources/res/layout",
            "resources/res/drawable",
            "resources/res/mipmap",
            "resources/res/values",
            "resources/res/xml",
            "resources/res/anim",
            "assets",
            "lib/arm64-v8a",
            "lib/armeabi-v7a",
            "lib/x86",
            "lib/x86_64",
            "manifest",
            "build",
            "logs"
        ).forEach { File(rootDir, it).mkdirs() }
        return rootDir
    }

    fun uniqueSlug(base: String): String {
        var candidate = base
        var i = 2
        while (File(workspaceRoot, candidate).exists()) {
            candidate = "${base}_$i"
            i++
        }
        return candidate
    }

    suspend fun renameProject(project: ProjectMetadata, newName: String): ProjectMetadata =
        withContext(Dispatchers.IO) {
            val trimmed = newName.trim().ifBlank { project.name }
            val updated = project.copy(name = trimmed, updatedAt = System.currentTimeMillis())
            saveProject(updated)
            updated
        }

    suspend fun duplicateProject(project: ProjectMetadata): ProjectMetadata =
        withContext(Dispatchers.IO) {
            val src = File(project.projectDirPath)
            val newSlug = uniqueSlug("${project.slug}_copy")
            val dst = File(workspaceRoot, newSlug)
            src.copyRecursively(dst, overwrite = true)
            val now = System.currentTimeMillis()
            val copy = project.copy(
                id = UUID.randomUUID().toString(),
                name = "${project.name} Copy",
                slug = newSlug,
                projectDirPath = dst.absolutePath,
                originalApkPath = if (project.originalApkPath.isNotBlank()) {
                    File(dst, "original/original.apk").absolutePath
                } else "",
                createdAt = now,
                updatedAt = now
            )
            saveProject(copy)
            copy
        }

    suspend fun deleteProject(project: ProjectMetadata) = withContext(Dispatchers.IO) {
        val dir = File(project.projectDirPath)
        if (dir.canonicalPath.startsWith(workspaceRoot.canonicalPath + File.separator)) {
            dir.deleteRecursively()
        }
        database.projectDao().deleteById(project.id)
    }

    suspend fun exportProjectAsZip(project: ProjectMetadata, destUri: Uri): Long =
        withContext(Dispatchers.IO) {
            val root = File(project.projectDirPath)
            var totalBytes = 0L
            context.contentResolver.openOutputStream(destUri)?.use { rawOut ->
                ZipOutputStream(BufferedOutputStream(rawOut)).use { zos ->
                    val rootCanonical = root.canonicalPath
                    root.walkTopDown().filter { it.isFile }.forEach { file ->
                        val rel = file.canonicalPath.removePrefix(rootCanonical)
                            .trimStart(File.separatorChar)
                            .replace(File.separatorChar, '/')
                        val entry = ZipEntry(rel)
                        zos.putNextEntry(entry)
                        FileInputStream(file).use { fis ->
                            totalBytes += fis.copyTo(zos)
                        }
                        zos.closeEntry()
                    }
                }
            } ?: error("Cannot open destination URI for ZIP export")
            totalBytes
        }

    suspend fun importProjectFromZip(zipUri: Uri): ProjectMetadata = withContext(Dispatchers.IO) {
        val tempSlug = uniqueSlug("imported_${FormatUtils.fileTimestamp()}")
        val targetDir = File(workspaceRoot, tempSlug).apply { mkdirs() }
        val maxFiles = 25000
        val maxBytes = 1024L * 1024L * 512L
        var extractedFiles = 0
        var extractedBytes = 0L

        try {
            context.contentResolver.openInputStream(zipUri)?.use { rawIn ->
                ZipInputStream(BufferedInputStream(rawIn)).use { zis ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (++extractedFiles > maxFiles) error("Project ZIP exceeds entry safety limit")
                        val outFile = FormatUtils.safeChildFile(targetDir, entry.name)
                            ?: error("Unsafe path in ZIP archive: ${entry.name}")
                        if (entry.isDirectory) {
                            outFile.mkdirs()
                        } else {
                            outFile.parentFile?.mkdirs()
                            FileOutputStream(outFile).use { fos ->
                                while (true) {
                                    val r = zis.read(buf)
                                    if (r <= 0) break
                                    extractedBytes += r
                                    if (extractedBytes > maxBytes) error("Project ZIP exceeds size safety limit")
                                    fos.write(buf, 0, r)
                                }
                            }
                        }
                        zis.closeEntry()
                    }
                }
            } ?: error("Cannot open ZIP input stream")

            createProjectSkeleton(targetDir)
            val jsonFile = File(targetDir, "project.json")
            val meta = if (jsonFile.exists()) {
                readProjectJson(jsonFile, targetDir)
            } else {
                val now = System.currentTimeMillis()
                ProjectMetadata(
                    id = UUID.randomUUID().toString(),
                    name = tempSlug,
                    slug = tempSlug,
                    packageName = "com.imported.app",
                    versionName = "1.0",
                    versionCode = 1L,
                    minSdk = 24,
                    targetSdk = 35,
                    compileSdk = 35,
                    buildToolsVersion = "35.0.0",
                    originalApkPath = File(targetDir, "original/original.apk")
                        .takeIf { it.exists() }?.absolutePath.orEmpty(),
                    originalApkSize = File(targetDir, "original/original.apk")
                        .takeIf { it.exists() }?.length() ?: 0L,
                    splitApkCount = 0,
                    projectDirPath = targetDir.absolutePath,
                    createdAt = now,
                    updatedAt = now,
                    availableAbis = emptyList(),
                    dexFileCount = File(targetDir, "dex").listFiles()?.count { it.extension == "dex" } ?: 0,
                    classCount = 0,
                    resourceCount = 0,
                    assetCount = 0,
                    originalSignerSha256 = "Unknown",
                    originalSignerSubject = "Imported ZIP"
                )
            }
            saveProject(meta)
            meta
        } catch (t: Throwable) {
            targetDir.deleteRecursively()
            throw t
        }
    }

    fun listDirectoryChildren(project: ProjectMetadata, relativePath: String): List<ProjectFileNode> {
        val root = File(project.projectDirPath)
        val dir = if (relativePath.isBlank()) root else FormatUtils.safeChildFile(root, relativePath) ?: return emptyList()
        if (!dir.exists() || !dir.isDirectory) return emptyList()
        val rootCanonical = root.canonicalPath
        return dir.listFiles().orEmpty()
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .map { file ->
                val rel = file.canonicalPath.removePrefix(rootCanonical)
                    .trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                ProjectFileNode(
                    name = file.name,
                    relativePath = rel,
                    absolutePath = file.absolutePath,
                    isDirectory = file.isDirectory,
                    sizeBytes = if (file.isFile) file.length() else 0L,
                    kind = FormatUtils.detectFileKind(file.name),
                    depth = rel.count { it == '/' }
                )
            }
    }

    private fun writeProjectJson(dir: File, m: ProjectMetadata) {
        val obj = JSONObject().apply {
            put("id", m.id)
            put("name", m.name)
            put("slug", m.slug)
            put("packageName", m.packageName)
            put("versionName", m.versionName)
            put("versionCode", m.versionCode)
            put("minSdk", m.minSdk)
            put("targetSdk", m.targetSdk)
            put("compileSdk", m.compileSdk)
            put("buildToolsVersion", m.buildToolsVersion)
            put("originalApkSize", m.originalApkSize)
            put("splitApkCount", m.splitApkCount)
            put("createdAt", m.createdAt)
            put("updatedAt", m.updatedAt)
            put("availableAbis", JSONArray(m.availableAbis))
            put("dexFileCount", m.dexFileCount)
            put("classCount", m.classCount)
            put("resourceCount", m.resourceCount)
            put("assetCount", m.assetCount)
            put("originalSignerSha256", m.originalSignerSha256)
            put("originalSignerSubject", m.originalSignerSubject)
            put("modificationsCount", m.modificationsCount)
            put("status", m.status)
        }
        File(dir, "project.json").writeText(obj.toString(2))
    }

    private fun readProjectJson(jsonFile: File, targetDir: File): ProjectMetadata {
        val o = JSONObject(jsonFile.readText())
        val abis = mutableListOf<String>()
        val arr = o.optJSONArray("availableAbis")
        if (arr != null) {
            for (i in 0 until arr.length()) abis.add(arr.optString(i))
        }
        val origApk = File(targetDir, "original/original.apk")
        val now = System.currentTimeMillis()
        return ProjectMetadata(
            id = UUID.randomUUID().toString(),
            name = o.optString("name", targetDir.name),
            slug = targetDir.name,
            packageName = o.optString("packageName", "com.imported.app"),
            versionName = o.optString("versionName", "1.0"),
            versionCode = o.optLong("versionCode", 1L),
            minSdk = o.optInt("minSdk", 24),
            targetSdk = o.optInt("targetSdk", 35),
            compileSdk = o.optInt("compileSdk", 35),
            buildToolsVersion = o.optString("buildToolsVersion", "35.0.0"),
            originalApkPath = if (origApk.exists()) origApk.absolutePath else "",
            originalApkSize = if (origApk.exists()) origApk.length() else 0L,
            splitApkCount = o.optInt("splitApkCount", 0),
            projectDirPath = targetDir.absolutePath,
            createdAt = o.optLong("createdAt", now),
            updatedAt = now,
            availableAbis = abis,
            dexFileCount = o.optInt("dexFileCount", 0),
            classCount = o.optInt("classCount", 0),
            resourceCount = o.optInt("resourceCount", 0),
            assetCount = o.optInt("assetCount", 0),
            originalSignerSha256 = o.optString("originalSignerSha256", "Unknown"),
            originalSignerSubject = o.optString("originalSignerSubject", "Imported"),
            modificationsCount = o.optInt("modificationsCount", 0),
            status = o.optString("status", "READY")
        )
    }
}
