package com.example.models

import android.graphics.drawable.Drawable

enum class AppTab(val label: String) {
    DASHBOARD("Home"),
    ACTIVITIES("Activities"),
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
    ACTIVITY("ACTIVITY"),
    EXPORT("EXPORT"),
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
    val indeterminate: Boolean = false,
    val processedCount: Int = 0,
    val totalCount: Int = 0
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
    val activityCount: Int = 0,
    val exportedActivityCount: Int = 0,
    val nonExportedActivityCount: Int = 0,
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
    val type: String,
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

// ==================== NEW: ZIP EXPORT MODELS ====================

enum class ZipExportMode(val label: String, val description: String) {
    COMPLETE_NO_BUILD("Complete Project", "All source, Smali, resources, manifest & config (excludes temp build/)"),
    COMPLETE_WITH_ORIGINAL_APK("Complete + Original APK", "Full workspace including original/original.apk & splits"),
    JAVA_ONLY("Java Source Only", "Inspection Java pseudo-source under java/"),
    SMALI_ONLY("Smali Source Only", "Disassembled Smali bytecode under smali/"),
    RESOURCES_ONLY("Resources Only", "All decoded resources under resources/ and assets/"),
    MANIFEST_AND_CONFIG("Manifest & Config", "AndroidManifest.xml, project.json & logs/"),
    ORIGINAL_APK_ONLY("Original APK Separately", "Packages original/original.apk & splits inside ZIP"),
    SELECTED_FILES("Selected Files", "Export only the files/folders you select")
}

data class ZipExportResult(
    val outputUriString: String,
    val fileName: String,
    val fileCount: Int,
    val totalBytes: Long,
    val duplicateCount: Int,
    val verified: Boolean,
    val modeLabel: String,
    val timestampMs: Long
)

// ==================== NEW: ACTIVITY EXPLORER MODELS ====================

enum class ActivityFilterMode(val label: String) {
    ALL("All"),
    USER("User Apps"),
    SYSTEM("System Apps"),
    RECENT("Recent"),
    HAS_EXPORTED("Exported"),
    HAS_NON_EXPORTED("Non-Exported"),
    FAVORITES("Favorites")
}

enum class ActivitySortMode(val label: String) {
    APP_NAME("App Name"),
    ALPHABETICAL("A–Z Class"),
    PACKAGE_NAME("Package"),
    ACTIVITY_COUNT("Activity Count"),
    SYSTEM_FIRST("System First"),
    USER_FIRST("User First")
}

data class IntentFilterInfo(
    val actions: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val dataSchemes: List<String> = emptyList(),
    val mimeTypes: List<String> = emptyList()
)

data class DiscoveredActivityInfo(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val className: String,
    val label: String,
    val isSystemApp: Boolean,
    val isExported: Boolean,
    val isEnabled: Boolean,
    val isLaunchable: Boolean,
    val isUninstalledApk: Boolean = false,
    val permission: String = "",
    val launchMode: String = "standard",
    val parentActivity: String = "",
    val configChanges: String = "",
    val themeName: String = "",
    val intentFilters: List<IntentFilterInfo> = emptyList(),
    val sourceApkPath: String = "",
    val projectDirPath: String = "",
    val icon: Drawable? = null,
    val manifestSnippet: String = "",
    val componentType: String = "activity" // activity, activity-alias, service, receiver, provider
) {
    val componentShort: String
        get() {
            val shortCls = if (className.startsWith("$packageName.")) {
                className.removePrefix(packageName)
            } else className
            return "$packageName/$shortCls"
        }

    val componentFull: String
        get() = "$packageName/$className"

    val uniqueKey: String
        get() = "${if (isUninstalledApk) "uninst" else "inst"}:$packageName/$className"
}

data class UninstalledApkReport(
    val sourceLabel: String,
    val sourcePath: String,
    val packageName: String,
    val appName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val permissions: List<String>,
    val requiredFeatures: List<String>,
    val activities: List<DiscoveredActivityInfo>,
    val services: List<DiscoveredActivityInfo>,
    val receivers: List<DiscoveredActivityInfo>,
    val providers: List<DiscoveredActivityInfo>,
    val scannedAtMs: Long = System.currentTimeMillis()
)

data class ApkExportResult(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val folderDisplayName: String,
    val exportedFiles: List<String>,
    val totalBytes: Long,
    val isSplitApp: Boolean,
    val success: Boolean,
    val message: String
)
