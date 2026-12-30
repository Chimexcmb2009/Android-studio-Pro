package com.example.build

import android.content.Context
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.example.manifest.ManifestParser
import com.example.models.BuildConfigOptions
import com.example.models.BuildRecord
import com.example.models.LogCategory
import com.example.models.LogLevel
import com.example.models.OperationProgress
import com.example.models.ProjectMetadata
import com.example.models.SigningMode
import com.example.signing.ApkKeyManager
import com.example.storage.ProjectRepository
import com.example.terminal.LogManager
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class ApkRebuilder(
    private val context: Context,
    private val repository: ProjectRepository,
    private val keyManager: ApkKeyManager,
    private val logManager: LogManager
) {
    suspend fun rebuild(
        project: ProjectMetadata,
        config: BuildConfigOptions,
        onProgress: (OperationProgress) -> Unit
    ): Result<BuildRecord> = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        try {
            onProgress(OperationProgress(true, "Building ${project.name}", "Validating project & manifest...", 0.10f))
            logManager.info(LogCategory.BUILD, "=== Starting ${config.variant.label} rebuild for ${project.name} (${config.abiTarget.label}) ===")

            val projectDir = File(project.projectDirPath)
            val originalApk = File(project.originalApkPath)
            if (!originalApk.exists()) {
                error("Original base APK not found at original/original.apk. Blank projects without an imported APK cannot be rebuilt on-device without aapt2/d8.")
            }

            // 1. Validate Manifest XML
            val manifestFile = File(projectDir, "manifest/AndroidManifest.xml")
            if (!manifestFile.exists()) error("Missing manifest/AndroidManifest.xml in project")
            val manifestIssues = ManifestParser.validate(manifestFile.readText())
            val manifestErrors = manifestIssues.filter { it.severity == LogLevel.ERROR }
            manifestIssues.forEach { issue ->
                logManager.log(issue.severity, LogCategory.MANIFEST, issue.message)
            }
            if (manifestErrors.isNotEmpty()) {
                error("Manifest validation failed with ${manifestErrors.size} error(s): ${manifestErrors.first().message}")
            }

            // 2. Verify selected ABI exists if targeting specific native architecture
            val selectedAbiDir = config.abiTarget.abiDir
            if (selectedAbiDir != null && project.availableAbis.isNotEmpty() && selectedAbiDir !in project.availableAbis) {
                error("Requested ABI '$selectedAbiDir' has no native libraries in this APK. Available ABIs: ${project.availableAbis.joinToString()}.")
            }
            if (selectedAbiDir != null && project.availableAbis.isEmpty()) {
                logManager.warn(LogCategory.BUILD, "APK contains no native .so libraries (pure DEX/Java); output remains ABI-independent.")
            }

            // 3. Collect base archive entries, applying modified assets/images/resources and stripping old META-INF signatures
            onProgress(OperationProgress(true, "Building ${project.name}", "Packaging resources & native libs...", 0.35f))
            val payloads = mutableListOf<ZipAligner.EntryPayload>()
            val existingNames = HashSet<String>()
            var strippedSigCount = 0
            var replacedCount = 0
            var filteredAbiEntries = 0

            ZipInputStream(BufferedInputStream(FileInputStream(originalApk))).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name.replace('\\', '/')
                    if (!entry.isDirectory) {
                        val upper = name.uppercase()
                        val isSignatureFile = upper.startsWith("META-INF/") && (
                            upper == "META-INF/MANIFEST.MF" ||
                                upper.endsWith(".SF") ||
                                upper.endsWith(".RSA") ||
                                upper.endsWith(".DSA") ||
                                upper.endsWith(".EC")
                            )
                        if (isSignatureFile) {
                            strippedSigCount++
                            zis.closeEntry()
                            continue
                        }

                        if (selectedAbiDir != null && name.startsWith("lib/")) {
                            val parts = name.split('/')
                            if (parts.size >= 3 && parts[1] != selectedAbiDir) {
                                filteredAbiEntries++
                                zis.closeEntry()
                                continue
                            }
                        }

                        // Overlay modified non-XML resource images or assets from workspace if user changed them
                        val overrideFile = when {
                            name.startsWith("assets/") -> FormatUtils.safeChildFile(projectDir, name)
                            name.startsWith("res/") && !name.endsWith(".xml", true) ->
                                FormatUtils.safeChildFile(File(projectDir, "resources"), name)
                            else -> null
                        }
                        val bytes = if (overrideFile != null && overrideFile.exists() && overrideFile.isFile) {
                            val origBytes = zis.readBytes()
                            val newBytes = overrideFile.readBytes()
                            if (!origBytes.contentEquals(newBytes)) {
                                replacedCount++
                                logManager.info(LogCategory.RESOURCE, "Injected modified entry: $name")
                                newBytes
                            } else origBytes
                        } else {
                            zis.readBytes()
                        }

                        val storeRaw = name == "resources.arsc" ||
                            (entry.method == ZipEntry.STORED) ||
                            name.endsWith(".so") && entry.method == ZipEntry.STORED
                        payloads.add(ZipAligner.EntryPayload(name, bytes, storeRaw))
                        existingNames.add(name)
                    }
                    zis.closeEntry()
                }
            }

            // Include newly added asset files
            val assetsDir = File(projectDir, "assets")
            if (assetsDir.exists()) {
                val rootCanon = projectDir.canonicalPath
                assetsDir.walkTopDown().filter { it.isFile }.forEach { file ->
                    val rel = file.canonicalPath.removePrefix(rootCanon)
                        .trimStart(File.separatorChar)
                        .replace(File.separatorChar, '/')
                    if (rel !in existingNames) {
                        payloads.add(ZipAligner.EntryPayload(rel, file.readBytes(), false))
                        replacedCount++
                        logManager.info(LogCategory.BUILD, "Added new asset: $rel")
                    }
                }
            }

            logManager.info(
                LogCategory.BUILD,
                "Packaged ${payloads.size} entries (stripped $strippedSigCount old sig files, $replacedCount modified overlays, $filteredAbiEntries ABI entries filtered)"
            )
            logManager.warn(
                LogCategory.BUILD,
                "Note: Compiled resources.arsc and DEX bytecode from original APK are preserved intact. Full binary AXML/Smali/Java recompilation requires desktop aapt2/d8/smali tooling."
            )

            // 4. ZipAlign
            onProgress(OperationProgress(true, "Building ${project.name}", "Running ZipAlign (4-byte / 4KB)...", 0.58f))
            val buildDir = File(projectDir, "build").apply { mkdirs() }
            val stamp = FormatUtils.fileTimestamp()
            val unsignedApk = File(buildDir, "${project.slug}_aligned_$stamp.apk")
            val signedApk = File(
                buildDir,
                "${project.slug}_${config.variant.label.lowercase()}_${config.abiTarget.label}_$stamp.apk"
            )
            val alignedCount = ZipAligner.writeAlignedZip(unsignedApk, payloads, config.enableZipAlign)
            logManager.success(LogCategory.ALIGN, "ZipAlign completed: $alignedCount uncompressed entries aligned.")

            // 5. Load / Generate Signing Key
            onProgress(OperationProgress(true, "Building ${project.name}", "Preparing signing key...", 0.72f))
            val (signerConfig, keyInfo) = when (config.signingMode) {
                SigningMode.GENERATED_DEBUG -> keyManager.getOrCreateDebugSigner()
                SigningMode.GENERATED_RELEASE -> keyManager.generateReleaseSigner(
                    alias = config.newKeyAlias,
                    password = config.newKeyPassword,
                    commonName = config.newKeyCn
                )
                SigningMode.IMPORTED_KEY -> {
                    val ksPath = config.customKeystorePath ?: error("No custom keystore file selected")
                    val ksFile = File(ksPath)
                    if (!ksFile.exists()) error("Selected keystore file does not exist")
                    keyManager.loadSignerConfig(
                        keystoreFile = ksFile,
                        storePassword = config.customKeystorePassword,
                        alias = config.customKeyAlias,
                        keyPassword = config.customKeyPassword
                    )
                }
            }
            logManager.info(LogCategory.SIGN, "Signing with alias '${keyInfo.alias}' (${keyInfo.algorithm})")

            // 6. Real v1/v2/v3 APK signing via Google apksig
            onProgress(OperationProgress(true, "Building ${project.name}", "Signing APK (v1/v2/v3)...", 0.84f))
            ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(unsignedApk)
                .setOutputApk(signedApk)
                .setV1SigningEnabled(config.enableV1Signing)
                .setV2SigningEnabled(config.enableV2Signing)
                .setV3SigningEnabled(config.enableV3Signing)
                .setCreatedBy("APK Studio Pro")
                .build()
                .sign()

            unsignedApk.delete()

            // 7. Real cryptographic verification via apksig ApkVerifier
            onProgress(OperationProgress(true, "Building ${project.name}", "Verifying APK signature...", 0.94f))
            val verifyResult = ApkVerifier.Builder(signedApk).build().verify()
            val verified = verifyResult.isVerified
            val schemes = buildList {
                if (verifyResult.isVerifiedUsingV1Scheme) add("v1")
                if (verifyResult.isVerifiedUsingV2Scheme) add("v2")
                if (verifyResult.isVerifiedUsingV3Scheme) add("v3")
            }.joinToString("+").ifBlank { "none" }

            if (!verified) {
                val errDetails = verifyResult.allErrors.joinToString("; ") { it.toString() }
                error("APK signature verification failed: $errDetails")
            }

            val cert = verifyResult.signerCertificates.firstOrNull()
            val fingerprint = cert?.let {
                MessageDigest.getInstance("SHA-256").digest(it.encoded)
                    .joinToString(":") { b -> "%02X".format(b) }
            } ?: keyInfo.sha256Fingerprint

            val durationMs = System.currentTimeMillis() - startMs
            logManager.success(
                LogCategory.VERIFY,
                "VERIFIED ($schemes) in ${FormatUtils.formatDuration(durationMs)} — ${signedApk.name} (${FormatUtils.formatBytes(signedApk.length())})"
            )
            logManager.writeLogsToFile(File(projectDir, "logs/build_$stamp.log"))

            val record = BuildRecord(
                id = 0L,
                projectId = project.id,
                projectName = project.name,
                packageName = project.packageName,
                variant = config.variant.label,
                abiTarget = config.abiTarget.label,
                signingMode = config.signingMode.label,
                outputApkPath = signedApk.absolutePath,
                outputSizeBytes = signedApk.length(),
                durationMs = durationMs,
                verified = true,
                verifySchemes = schemes,
                signerFingerprint = fingerprint,
                status = "SUCCESS",
                errorSummary = "",
                timestampMs = System.currentTimeMillis()
            )
            val savedId = repository.recordBuild(record)
            onProgress(OperationProgress(active = false))
            Result.success(record.copy(id = savedId))
        } catch (t: Throwable) {
            val durationMs = System.currentTimeMillis() - startMs
            val msg = t.message ?: "Unknown rebuild error"
            logManager.error(LogCategory.BUILD, "BUILD FAILED: $msg")
            val failedRecord = BuildRecord(
                id = 0L,
                projectId = project.id,
                projectName = project.name,
                packageName = project.packageName,
                variant = config.variant.label,
                abiTarget = config.abiTarget.label,
                signingMode = config.signingMode.label,
                outputApkPath = "",
                outputSizeBytes = 0L,
                durationMs = durationMs,
                verified = false,
                verifySchemes = "none",
                signerFingerprint = "",
                status = "FAILED",
                errorSummary = msg,
                timestampMs = System.currentTimeMillis()
            )
            repository.recordBuild(failedRecord)
            onProgress(OperationProgress(active = false))
            Result.failure(t)
        }
    }
}
