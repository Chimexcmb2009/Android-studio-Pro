package com.example.sdk

import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.models.SdkComponentStatus
import com.example.utils.FormatUtils

object SdkEnvironmentInspector {
    fun inspect(context: Context): List<SdkComponentStatus> {
        val rt = Runtime.getRuntime()
        val stat = StatFs(context.filesDir.absolutePath)
        val freeBytes = stat.availableBlocksLong * stat.blockSizeLong
        val totalBytes = stat.blockCountLong * stat.blockSizeLong

        return listOf(
            // Device Runtime
            SdkComponentStatus(
                name = "Android Platform",
                category = "Runtime",
                versionOrInfo = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                availableOnDevice = true,
                description = "${Build.MANUFACTURER} ${Build.MODEL} • Patch ${Build.VERSION.SECURITY_PATCH}"
            ),
            SdkComponentStatus(
                name = "Supported ABIs",
                category = "Runtime",
                versionOrInfo = Build.SUPPORTED_ABIS.joinToString(", "),
                availableOnDevice = true,
                description = "Primary arch: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"} • os.arch=${System.getProperty("os.arch")}"
            ),
            SdkComponentStatus(
                name = "ART / JVM Runtime",
                category = "Runtime",
                versionOrInfo = "${System.getProperty("java.vm.name") ?: "ART"} (${System.getProperty("java.version") ?: "0"})",
                availableOnDevice = true,
                description = "Heap limit: ${FormatUtils.formatBytes(rt.maxMemory())} • Cores: ${rt.availableProcessors()}"
            ),
            SdkComponentStatus(
                name = "Workspace Storage",
                category = "Runtime",
                versionOrInfo = "${FormatUtils.formatBytes(freeBytes)} free",
                availableOnDevice = true,
                description = "Total: ${FormatUtils.formatBytes(totalBytes)} (app-private internal storage)"
            ),
            // Bundled On-Device Toolchain
            SdkComponentStatus(
                name = "AXML Binary XML Decoder",
                category = "Bundled Engine",
                versionOrInfo = "Built-in v1.0",
                availableOnDevice = true,
                description = "Pure-Kotlin AndroidManifest.xml and compiled XML decoder."
            ),
            SdkComponentStatus(
                name = "ARSC Resource Table Decoder",
                category = "Bundled Engine",
                versionOrInfo = "Built-in v1.0",
                availableOnDevice = true,
                description = "Decodes strings, colors, dimens, bools, integers & resource IDs."
            ),
            SdkComponentStatus(
                name = "DEX / Smali / Java Inspector",
                category = "Bundled Engine",
                versionOrInfo = "Built-in Multidex",
                availableOnDevice = true,
                description = "Parses classes*.dex headers, Dalvik opcodes, and Java pseudo-source."
            ),
            SdkComponentStatus(
                name = "ZipAlign Engine",
                category = "Bundled Engine",
                versionOrInfo = "4-byte / 4KB Page",
                availableOnDevice = true,
                description = "Aligns uncompressed resources.arsc and native .so entries."
            ),
            SdkComponentStatus(
                name = "Google apksig Signer & Verifier",
                category = "Bundled Engine",
                versionOrInfo = "v8.7.3 (v1/v2/v3)",
                availableOnDevice = true,
                description = "Official APK Signing Schemes v1, v2, and v3 + cryptographic verify."
            ),
            SdkComponentStatus(
                name = "BouncyCastle PKCS12 Keygen",
                category = "Bundled Engine",
                versionOrInfo = "v1.79 (RSA-2048)",
                availableOnDevice = true,
                description = "Generates self-signed X.509 certificates and reads JKS/PKCS12 keys."
            ),
            // Desktop / External Toolchain (Honest Status)
            SdkComponentStatus(
                name = "aapt2 Resource Compiler",
                category = "Desktop Only",
                versionOrInfo = "Not bundled on Android",
                availableOnDevice = false,
                description = "Required to recompile modified XML/ARSC back into binary resources. Install Android SDK Build-Tools on a desktop host or Termux/proot."
            ),
            SdkComponentStatus(
                name = "smali / baksmali / d8 Compiler",
                category = "Desktop Only",
                versionOrInfo = "Not bundled on Android",
                availableOnDevice = false,
                description = "Required to reassemble modified .smali or compile .java into new classes.dex bytecode. Export project ZIP to rebuild on desktop."
            ),
            SdkComponentStatus(
                name = "Android SDK Platforms (API 24–36)",
                category = "Desktop Only",
                versionOrInfo = "Use android.jar on host",
                availableOnDevice = false,
                description = "Full Gradle/javac builds require JDK 17+ and Android SDK Command-line Tools on a desktop workstation."
            )
        )
    }
}
