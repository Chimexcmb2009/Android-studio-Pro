package com.example.utils

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.example.models.EditorFileKind
import com.example.models.InstalledAppInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object FormatUtils {
    private val dateTimeFormat = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US)
    private val timeOnlyFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val fileStampFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)

    // In-memory LRU cache to eliminate expensive repeated Drawable->Bitmap allocations during scrolling
    private val iconCache = object : LruCache<String, ImageBitmap>(120) {}

    @Volatile
    private var cachedApps: List<InstalledAppInfo>? = null

    fun getCachedIcon(key: String, drawable: Drawable?, sizePx: Int = 96): ImageBitmap? {
        if (drawable == null) return null
        iconCache.get(key)?.let { return it }
        val bmp = runCatching {
            val w = drawable.intrinsicWidth.coerceIn(48, sizePx)
            val h = drawable.intrinsicHeight.coerceIn(48, sizePx)
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            out.asImageBitmap()
        }.getOrNull() ?: return null
        iconCache.put(key, bmp)
        return bmp
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        return String.format(Locale.US, "%.1f %s", bytes / 1024.0.pow(digitGroups.toDouble()), units[digitGroups])
    }

    fun formatDateTime(ms: Long): String = synchronized(dateTimeFormat) { dateTimeFormat.format(Date(ms)) }
    fun formatTime(ms: Long): String = synchronized(timeOnlyFormat) { timeOnlyFormat.format(Date(ms)) }
    fun fileTimestamp(): String = synchronized(fileStampFormat) { fileStampFormat.format(Date()) }

    fun formatDuration(ms: Long): String {
        if (ms < 1000L) return "${ms}ms"
        val sec = ms / 1000.0
        return if (sec < 60.0) String.format(Locale.US, "%.1fs", sec)
        else {
            val mins = (sec / 60.0).toInt()
            val rem = (sec % 60.0).toInt()
            "${mins}m ${rem}s"
        }
    }

    fun toSafeSlug(input: String): String {
        val clean = input.trim()
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_', '.')
        return if (clean.isEmpty()) "project_${System.currentTimeMillis()}" else clean.take(64)
    }

    fun detectFileKind(fileName: String): EditorFileKind {
        val lower = fileName.lowercase(Locale.US)
        return when {
            lower.endsWith(".java") || lower.endsWith(".kt") -> EditorFileKind.JAVA
            lower.endsWith(".smali") -> EditorFileKind.SMALI
            lower.endsWith(".xml") -> EditorFileKind.XML
            lower.endsWith(".json") -> EditorFileKind.JSON
            lower.endsWith(".properties") -> EditorFileKind.PROPERTIES
            lower.endsWith(".gradle") || lower.endsWith(".kts") -> EditorFileKind.GRADLE
            lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") ||
                lower.endsWith(".webp") || lower.endsWith(".gif") -> EditorFileKind.IMAGE
            lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".cfg") ||
                lower.endsWith(".conf") || lower.endsWith(".pro") || lower.endsWith(".log") ||
                lower.endsWith(".mf") || lower.endsWith(".sf") || lower.endsWith(".csv") -> EditorFileKind.TEXT
            lower.endsWith(".dex") || lower.endsWith(".so") || lower.endsWith(".arsc") ||
                lower.endsWith(".apk") || lower.endsWith(".zip") || lower.endsWith(".rsa") ||
                lower.endsWith(".dsa") || lower.endsWith(".ec") || lower.endsWith(".ttf") ||
                lower.endsWith(".otf") || lower.endsWith(".bin") -> EditorFileKind.BINARY
            else -> EditorFileKind.TEXT
        }
    }

    fun safeChildFile(parent: File, childRelativePath: String): File? {
        val normalized = childRelativePath.replace('\\', '/').trimStart('/')
        if (normalized.isEmpty()) return null
        val target = File(parent, normalized)
        val parentCanonical = parent.canonicalPath
        val targetCanonical = target.canonicalPath
        return if (targetCanonical == parentCanonical || targetCanonical.startsWith(parentCanonical + File.separator)) {
            target
        } else {
            null
        }
    }

    fun loadVisibleInstalledApps(context: Context, forceRefresh: Boolean = false): List<InstalledAppInfo> {
        if (!forceRefresh) {
            cachedApps?.let { return it }
        }
        val pm = context.packageManager
        val seenPackages = HashSet<String>()
        val results = mutableListOf<InstalledAppInfo>()

        // Always include our own app for instant self-inspection
        if (seenPackages.add(context.packageName)) {
            lookupPackageInfo(context, context.packageName)?.let { results.add(it) }
        }

        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            Intent(Intent.ACTION_MAIN),
            Intent(android.provider.Settings.ACTION_SETTINGS),
            Intent(Intent.ACTION_VIEW),
            Intent(Intent.ACTION_SEND)
        )

        for (intent in intents) {
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, 0)
                }
            }.getOrDefault(emptyList())

            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (!seenPackages.add(pkg)) continue
                lookupPackageInfo(context, pkg)?.let { results.add(it) }
            }
        }

        val sorted = results.sortedWith(compareBy({ it.isSystemApp }, { it.appName.lowercase(Locale.US) }))
        cachedApps = sorted
        return sorted
    }

    fun lookupPackageInfo(context: Context, packageName: String): InstalledAppInfo? {
        val pm = context.packageManager
        return runCatching {
            val pkgInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName.trim(), PackageManager.PackageInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName.trim(), 0)
            }
            val appInfo = pkgInfo.applicationInfo ?: return null
            val sourceDir = appInfo.sourceDir ?: return null
            val splits = appInfo.splitSourceDirs?.toList().orEmpty()
            val totalSize = (listOf(sourceDir) + splits).sumOf { path ->
                runCatching { File(path).length() }.getOrDefault(0L)
            }
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
            val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            InstalledAppInfo(
                appName = appInfo.loadLabel(pm).toString().ifBlank { packageName },
                packageName = pkgInfo.packageName,
                versionName = pkgInfo.versionName ?: "1.0",
                versionCode = vCode,
                minSdk = appInfo.minSdkVersion,
                targetSdk = appInfo.targetSdkVersion,
                sizeBytes = totalSize,
                sourceDir = sourceDir,
                splitSourceDirs = splits,
                isSystemApp = isSys,
                icon = runCatching { appInfo.loadIcon(pm) }.getOrNull()
            )
        }.getOrNull()
    }
}
