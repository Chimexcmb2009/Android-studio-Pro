package com.example.models

import android.graphics.drawable.Drawable

enum class AppTab(val label: String) {
    DASHBOARD("Home"),
    APPS("Apps"),
    EDITOR("Editor"),
    BUILD("Build"),
    TOOLS("Tools")
}

enum class ToolsSubScreen {
    HUB,
    SDK_MANAGER,
    TERMINAL,
    SETTINGS
}

enum class EditorSubMode {
    CODE,
    RESOURCES,
    MANIFEST
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("Auto")
}

enum class AbiTarget(val label: String, val abiDir: String?) {
    UNIVERSAL("Universal", null),
    ARM64("arm64-v8a", "arm64-v8a"),
    ARMV7("armeabi-v7a", "armeabi-v7a"),
    X86("x86", "x86"),
    X86_64("x86_64", "x86_64")
}

enum class BuildVariant(val label: String) {
    DEBUG("Debug"),
    RELEASE("Release")
}

enum class SigningMode(val label: String) {
    GENERATED_DEBUG("Built-in Debug Key"),
    GENERATED_RELEASE("New RSA Keystore"),
    IMPORTED_KEY("User Keystore (.p12/.jks)")
}

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERROR"),
    SUCCESS("OK"),
    DEBUG("DBG")
}

enum class LogCategory(val label: String) {
    GENERAL("GEN"),
    DECOMPILE("DECOMP"),
    AXML("AXML"),
    ARSC("ARSC"),
    DEX("DEX"),
    SMALI("SMALI"),
    MANIFEST("MANIFEST"),
    RESOURCE("RES"),
    BUILD("BUILD"),
    ALIGN("ALIGN"),
    SIGN("SIGN"),
    VERIFY("VERIFY")
}

data class LogEntry(
    val id: Long,
    val timestampMs: Long,
    val level: LogLevel,
    val category: LogCategory,
    val message: String
)

data class OperationProgress(
    val active: Boolean = false,
    val title: String = "",
    val stage: String = "",
    val fraction: Float = 0f,
    val indeterminate: Boolean = false
)

data class InstalledAppInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val sizeBytes: Long,
    val sourceDir: String,
    val splitSourceDirs: List<String>,
    val isSystemApp: Boolean,
    val icon: Drawable? = null
)

data class AbiInfo(
    val abiName: String,
    val libraryCount: Int,
    val totalBytes: Long,
    val libraryNames: List<String> = emptyList()
)

data class DexClassSummary(
    val dexFile: String,
    val classDescriptor: String,
    val javaClassName: String,
    val packageName: String,
    val fieldCount: Int,
    val methodCount: Int,
    val superClass: String,
    val classIndex: Int
)

data class DexSummary(
    val dexFiles: List<String>,
    val totalClasses: Int,
    val totalMethods: Int,
    val totalFields: Int,
    val totalStrings: Int,
    val generatedSmaliCount: Int,
    val generatedJavaCount: Int
)

data class ProjectMetadata(
    val id: String,
    val name: String,
    val slug: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val compileSdk: Int,
    val buildToolsVersion: String,
    val originalApkPath: String,
    val originalApkSize: Long,
    val splitApkCount: Int,
    val projectDirPath: String,
    val createdAt: Long,
    val updatedAt: Long,
    val availableAbis: List<String>,
    val dexFileCount: Int,
    val classCount: Int,
    val resourceCount: Int,
    val assetCount: Int,
    val originalSignerSha256: String,
    val originalSignerSubject: String,
    val modificationsCount: Int = 0,
    val status: String = "READY"
)

data class BuildRecord(
    val id: Long,
    val projectId: String,
    val projectName: String,
    val packageName: String,
    val variant: String,
    val abiTarget: String,
    val signingMode: String,
    val outputApkPath: String,
    val outputSizeBytes: Long,
    val durationMs: Long,
    val verified: Boolean,
    val verifySchemes: String,
    val signerFingerprint: String,
    val status: String,
    val errorSummary: String,
    val timestampMs: Long
)

enum class EditorFileKind {
    JAVA, SMALI, XML, JSON, PROPERTIES, GRADLE, TEXT, IMAGE, BINARY
}

data class ProjectFileNode(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val kind: EditorFileKind,
    val depth: Int = 0
)

data class EditorTab(
    val relativePath: String,
    val absolutePath: String,
    val displayName: String,
    val kind: EditorFileKind,
    val content: String,
    val originalContent: String,
    val isDirty: Boolean = false,
    val errorLines: List<Int> = emptyList(),
    val readOnlyNotice: String? = null,
    val undoStack: List<String> = emptyList(),
    val redoStack: List<String> = emptyList()
)

data class ResourceEntry(
    val name: String,
    val value: String,
    val type: String
)

data class ImageResourceInfo(
    val name: String,
    val relativePath: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val widthPx: Int,
    val heightPx: Int,
    val extension: String
)

data class ManifestComponent(
    val type: String, // activity, service, receiver, provider
    val name: String,
    val exported: String,
    val extra: String = ""
)

data class ManifestModel(
    val packageName: String = "",
    val versionName: String = "",
    val versionCode: String = "",
    val minSdk: String = "",
    val targetSdk: String = "",
    val appLabel: String = "",
    val appIcon: String = "",
    val appTheme: String = "",
    val debuggable: Boolean = false,
    val allowBackup: Boolean = true,
    val permissions: List<String> = emptyList(),
    val components: List<ManifestComponent> = emptyList(),
    val rawXml: String = ""
)

data class ManifestValidationIssue(
    val severity: LogLevel,
    val message: String,
    val line: Int = 0
)

data class BuildConfigOptions(
    val variant: BuildVariant = BuildVariant.DEBUG,
    val abiTarget: AbiTarget = AbiTarget.UNIVERSAL,
    val signingMode: SigningMode = SigningMode.GENERATED_DEBUG,
    val minSdkOverride: Int? = null,
    val targetSdkOverride: Int? = null,
    val compileSdk: Int = 35,
    val buildToolsVersion: String = "35.0.0",
    val enableZipAlign: Boolean = true,
    val enableV1Signing: Boolean = true,
    val enableV2Signing: Boolean = true,
    val enableV3Signing: Boolean = true,
    val customKeystorePath: String? = null,
    val customKeystorePassword: String = "",
    val customKeyAlias: String = "",
    val customKeyPassword: String = "",
    val newKeyCn: String = "APK Studio Pro Developer",
    val newKeyAlias: String = "release_key",
    val newKeyPassword: String = "apkstudio123"
)

data class SigningKeyInfo(
    val alias: String,
    val keystorePath: String,
    val subject: String,
    val sha256Fingerprint: String,
    val validUntil: String,
    val algorithm: String,
    val isBuiltInDebug: Boolean = false
)

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val editorFontSizeSp: Int = 13,
    val wordWrap: Boolean = false,
    val autoSave: Boolean = true,
    val showLineNumbers: Boolean = true,
    val defaultAbi: AbiTarget = AbiTarget.UNIVERSAL,
    val defaultCompileSdk: Int = 35,
    val defaultBuildTools: String = "35.0.0",
    val buildNotifications: Boolean = true
)

data class SdkComponentStatus(
    val name: String,
    val category: String,
    val versionOrInfo: String,
    val availableOnDevice: Boolean,
    val description: String
)
