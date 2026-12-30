package com.example.decompiler

import android.content.Context
import android.net.Uri
import com.android.apksig.ApkVerifier
import com.example.manifest.ManifestParser
import com.example.models.InstalledAppInfo
import com.example.models.LogCategory
import com.example.models.OperationProgress
import com.example.models.ProjectMetadata
import com.example.storage.ProjectRepository
import com.example.terminal.LogManager
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.ZipInputStream

class DecompilationEngine(
    private val context: Context,
    private val repository: ProjectRepository,
    private val logManager: LogManager
) {
    suspend fun decompileInstalledApp(
        app: InstalledAppInfo,
        onProgress: (OperationProgress) -> Unit
    ): Result<ProjectMetadata> = withContext(Dispatchers.IO) {
        val baseFile = File(app.sourceDir)
        if (!baseFile.exists()) {
            val msg = "Base APK file is not readable: ${app.sourceDir}"
            logManager.error(LogCategory.DECOMPILE, msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        val splitFiles = app.splitSourceDirs.mapNotNull { File(it).takeIf { f -> f.exists() && f.canRead() } }
        decompileFromFiles(
            baseApkSource = baseFile,
            splitSources = splitFiles,
            displayName = app.appName,
            fallbackPkg = app.packageName,
            onProgress = onProgress
        )
    }

    suspend fun decompileFromUris(
        baseUri: Uri,
        splitUris: List<Uri>,
        suggestedName: String,
        onProgress: (OperationProgress) -> Unit
    ): Result<ProjectMetadata> = withContext(Dispatchers.IO) {
        runCatching {
            onProgress(OperationProgress(true, "Importing APK", "Copying APK from SAF...", 0.05f))
            logManager.info(LogCategory.DECOMPILE, "Importing base APK from Storage Access Framework...")
            val slug = repository.uniqueSlug(FormatUtils.toSafeSlug(suggestedName))
            val projectDir = repository.createProjectSkeleton(File(repository.workspaceRoot, slug))
            val baseDest = File(projectDir, "original/original.apk")
            context.contentResolver.openInputStream(baseUri)?.use { input ->
                FileOutputStream(baseDest).use { output -> input.copyTo(output) }
            } ?: error("Unable to open selected APK file stream")

            val splitDests = mutableListOf<File>()
            splitUris.forEachIndexed { idx, sUri ->
                val splitDest = File(projectDir, "original/splits/split_$idx.apk").apply {
                    parentFile?.mkdirs()
                }
                context.contentResolver.openInputStream(sUri)?.use { input ->
                    FileOutputStream(splitDest).use { output -> input.copyTo(output) }
                }
                if (splitDest.exists() && splitDest.length() > 0L) splitDests.add(splitDest)
            }

            extractAndAnalyze(projectDir, slug, baseDest, splitDests, suggestedName, "unknown.package", onProgress)
        }.onFailure { err ->
            logManager.error(LogCategory.DECOMPILE, "Decompilation failed: ${err.message}")
            onProgress(OperationProgress(active = false))
        }
    }

    private suspend fun decompileFromFiles(
        baseApkSource: File,
        splitSources: List<File>,
        displayName: String,
        fallbackPkg: String,
        onProgress: (OperationProgress) -> Unit
    ): Result<ProjectMetadata> = runCatching {
        onProgress(OperationProgress(true, "Decompiling $displayName", "Preserving original APK...", 0.05f))
        logManager.info(LogCategory.DECOMPILE, "Starting decompilation for $displayName ($fallbackPkg)")
        val slug = repository.uniqueSlug(FormatUtils.toSafeSlug(displayName.ifBlank { fallbackPkg }))
        val projectDir = repository.createProjectSkeleton(File(repository.workspaceRoot, slug))
        val baseDest = File(projectDir, "original/original.apk")
        baseApkSource.copyTo(baseDest, overwrite = true)

        val splitDests = mutableListOf<File>()
        splitSources.forEach { sf ->
            val dst = File(projectDir, "original/splits/${sf.name}").apply { parentFile?.mkdirs() }
            runCatching {
                sf.copyTo(dst, overwrite = true)
                splitDests.add(dst)
            }.onFailure {
                logManager.warn(LogCategory.DECOMPILE, "Could not copy split APK ${sf.name}: ${it.message}")
            }
        }
        if (splitDests.isNotEmpty()) {
            logManager.info(LogCategory.DECOMPILE, "Copied ${splitDests.size} split APK file(s)")
        }

        extractAndAnalyze(projectDir, slug, baseDest, splitDests, displayName, fallbackPkg, onProgress)
    }.onFailure { err ->
        logManager.error(LogCategory.DECOMPILE, "Decompilation failed: ${err.message}")
        onProgress(OperationProgress(active = false))
    }

    private suspend fun extractAndAnalyze(
        projectDir: File,
        slug: String,
        baseApk: File,
        splitApks: List<File>,
        displayName: String,
        fallbackPkg: String,
        onProgress: (OperationProgress) -> Unit
    ): ProjectMetadata {
        val rawResourcesBytes = mutableListOf<Pair<String, ByteArray>>()
        var arscBytes: ByteArray? = null
        var manifestBytes: ByteArray? = null
        val dexFiles = mutableListOf<File>()
        val abisFound = linkedSetOf<String>()
        var assetCount = 0
        var resFileCount = 0
        val maxEntries = 30_000
        var entryCount = 0
        val buf = ByteArray(16 * 1024)

        onProgress(OperationProgress(true, "Extracting $displayName", "Unpacking APK archive...", 0.18f))
        logManager.info(LogCategory.DECOMPILE, "Unpacking ${baseApk.name} (${FormatUtils.formatBytes(baseApk.length())})")

        val allApks = listOf(baseApk) + splitApks
        for ((apkIdx, apkFile) in allApks.withIndex()) {
            ZipInputStream(BufferedInputStream(FileInputStream(apkFile))).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (++entryCount > maxEntries) error("APK exceeds entry safety limit ($maxEntries)")
                    val name = entry.name.replace('\\', '/')
                    if (name.contains("..") || name.startsWith("/")) {
                        logManager.warn(LogCategory.DECOMPILE, "Skipped unsafe archive path: $name")
                        zis.closeEntry()
                        continue
                    }
                    if (!entry.isDirectory) {
                        when {
                            apkIdx == 0 && name == "AndroidManifest.xml" -> {
                                manifestBytes = zis.readBytes()
                            }
                            apkIdx == 0 && name == "resources.arsc" -> {
                                arscBytes = zis.readBytes()
                            }
                            name.endsWith(".dex") && !name.contains('/') -> {
                                val targetName = if (apkIdx == 0) name else "split${apkIdx}_$name"
                                val out = FormatUtils.safeChildFile(File(projectDir, "dex"), targetName)
                                if (out != null) {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos ->
                                        while (true) {
                                            val r = zis.read(buf)
                                            if (r <= 0) break
                                            fos.write(buf, 0, r)
                                        }
                                    }
                                    dexFiles.add(out)
                                }
                            }
                            name.startsWith("lib/") -> {
                                val parts = name.split('/')
                                if (parts.size >= 3) abisFound.add(parts[1])
                                val out = FormatUtils.safeChildFile(projectDir, name)
                                if (out != null) {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                                }
                            }
                            name.startsWith("assets/") -> {
                                val out = FormatUtils.safeChildFile(projectDir, name)
                                if (out != null) {
                                    out.parentFile?.mkdirs()
                                    FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                                    assetCount++
                                }
                            }
                            name.startsWith("res/") -> {
                                val lower = name.lowercase()
                                if (lower.endsWith(".xml") && rawResourcesBytes.size < 450) {
                                    rawResourcesBytes.add(name to zis.readBytes())
                                    resFileCount++
                                } else {
                                    val out = FormatUtils.safeChildFile(File(projectDir, "resources"), name)
                                    if (out != null) {
                                        out.parentFile?.mkdirs()
                                        FileOutputStream(out).use { fos -> zis.copyTo(fos) }
                                        resFileCount++
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }
        }

        // Step 2: Decode resources.arsc
        onProgress(OperationProgress(true, "Extracting $displayName", "Decoding resources.arsc...", 0.38f))
        val arscResult = arscBytes?.let { bytes ->
            runCatching { ArscDecoder.decode(bytes) }
                .onSuccess { res ->
                    logManager.success(
                        LogCategory.ARSC,
                        "Decoded resources.arsc: ${res.totalEntries} entries, ${res.strings.size} strings, ${res.colors.size} colors, ${res.dimens.size} dimens"
                    )
                    val valuesDir = File(projectDir, "resources/res/values").apply { mkdirs() }
                    if (res.strings.isNotEmpty()) {
                        File(valuesDir, "strings.xml").writeText(ArscDecoder.toXmlResources("string", res.strings))
                    }
                    if (res.colors.isNotEmpty()) {
                        File(valuesDir, "colors.xml").writeText(ArscDecoder.toXmlResources("color", res.colors))
                    }
                    if (res.dimens.isNotEmpty()) {
                        File(valuesDir, "dimens.xml").writeText(ArscDecoder.toXmlResources("dimen", res.dimens))
                    }
                    if (res.bools.isNotEmpty()) {
                        File(valuesDir, "bools.xml").writeText(ArscDecoder.toXmlResources("bool", res.bools))
                    }
                    if (res.integers.isNotEmpty()) {
                        File(valuesDir, "integers.xml").writeText(ArscDecoder.toXmlResources("integer", res.integers))
                    }
                }
                .onFailure { logManager.warn(LogCategory.ARSC, "resources.arsc decode warning: ${it.message}") }
                .getOrNull()
        }
        val resIdMap = arscResult?.idToRef.orEmpty()

        // Step 3: Decode binary AndroidManifest.xml + binary XML resources
        onProgress(OperationProgress(true, "Extracting $displayName", "Decoding AndroidManifest.xml...", 0.50f))
        val decodedManifest = manifestBytes?.let { bytes ->
            runCatching { AxmlDecoder.decode(bytes, resIdMap) }
                .onSuccess { logManager.success(LogCategory.AXML, "Decoded AndroidManifest.xml (${it.lines().size} lines)") }
                .onFailure { logManager.error(LogCategory.AXML, "Manifest AXML decode failed: ${it.message}") }
                .getOrNull()
        } ?: error("APK is missing a valid AndroidManifest.xml")

        File(projectDir, "manifest/AndroidManifest.xml").apply {
            parentFile?.mkdirs()
            writeText(decodedManifest)
        }

        for ((path, xmlBytes) in rawResourcesBytes) {
            val out = FormatUtils.safeChildFile(File(projectDir, "resources"), path) ?: continue
            out.parentFile?.mkdirs()
            val decoded = runCatching { AxmlDecoder.decode(xmlBytes, resIdMap) }
                .getOrElse { String(xmlBytes, Charsets.UTF_8) }
            out.writeText(decoded)
        }

        // Step 4: Parse DEX bytecode -> Smali + Java inspection files
        onProgress(OperationProgress(true, "Extracting $displayName", "Disassembling ${dexFiles.size} DEX file(s)...", 0.68f))
        val (dexSummary, _) = DexInspector.inspectAndExtract(
            dexFiles = dexFiles,
            smaliRoot = File(projectDir, "smali"),
            javaRoot = File(projectDir, "java"),
            onLog = { logManager.info(LogCategory.DEX, it) }
        )
        logManager.success(
            LogCategory.SMALI,
            "Generated ${dexSummary.generatedSmaliCount} Smali & ${dexSummary.generatedJavaCount} Java inspection files (${dexSummary.totalClasses} classes indexed)"
        )

        // Step 5: Inspect original APK signing certificate via official apksig ApkVerifier
        onProgress(OperationProgress(true, "Extracting $displayName", "Inspecting original signature...", 0.88f))
        val (origSha256, origSubject) = inspectOriginalSignature(baseApk)

        // Step 6: Parse metadata from decoded manifest
        val manifestModel = ManifestParser.parse(decodedManifest)
        val pkgName = manifestModel.packageName.ifBlank { arscResult?.packageName ?: fallbackPkg }
        val now = System.currentTimeMillis()
        val metadata = ProjectMetadata(
            id = UUID.randomUUID().toString(),
            name = displayName.ifBlank { pkgName },
            slug = slug,
            packageName = pkgName,
            versionName = manifestModel.versionName.ifBlank { "1.0" },
            versionCode = manifestModel.versionCode.toLongOrNull() ?: 1L,
            minSdk = manifestModel.minSdk.toIntOrNull() ?: 21,
            targetSdk = manifestModel.targetSdk.toIntOrNull() ?: 34,
            compileSdk = 35,
            buildToolsVersion = "35.0.0",
            originalApkPath = baseApk.absolutePath,
            originalApkSize = baseApk.length(),
            splitApkCount = splitApks.size,
            projectDirPath = projectDir.absolutePath,
            createdAt = now,
            updatedAt = now,
            availableAbis = abisFound.sorted(),
            dexFileCount = dexFiles.size,
            classCount = dexSummary.totalClasses,
            resourceCount = resFileCount,
            assetCount = assetCount,
            originalSignerSha256 = origSha256,
            originalSignerSubject = origSubject
        )

        repository.saveProject(metadata)
        logManager.writeLogsToFile(File(projectDir, "logs/decompile_${FormatUtils.fileTimestamp()}.log"))
        logManager.success(LogCategory.DECOMPILE, "Project '${metadata.name}' ready (${abisFound.size} ABI(s): ${abisFound.joinToString().ifBlank { "none (pure bytecode)" }})")
        onProgress(OperationProgress(active = false))
        return metadata
    }

    private fun inspectOriginalSignature(apk: File): Pair<String, String> = runCatching {
        val result = ApkVerifier.Builder(apk).build().verify()
        val cert = result.signerCertificates.firstOrNull()
        if (cert != null) {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            val hex = digest.joinToString(":") { "%02X".format(it) }
            val schemes = buildList {
                if (result.isVerifiedUsingV1Scheme) add("v1")
                if (result.isVerifiedUsingV2Scheme) add("v2")
                if (result.isVerifiedUsingV3Scheme) add("v3")
                if (result.isVerifiedUsingV4Scheme) add("v4")
            }.joinToString("+")
            logManager.info(LogCategory.VERIFY, "Original signature verified ($schemes): ${cert.subjectX500Principal.name}")
            hex to "${cert.subjectX500Principal.name} ($schemes)"
        } else {
            "Unsigned" to "No signer certificate found"
        }
    }.getOrElse {
        "Unverified" to (it.message ?: "Signature check error")
    }
}
