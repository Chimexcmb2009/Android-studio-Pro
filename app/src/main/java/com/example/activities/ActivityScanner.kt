package com.example.activities

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.util.Xml
import com.example.decompiler.ArscDecoder
import com.example.decompiler.AxmlDecoder
import com.example.models.DiscoveredActivityInfo
import com.example.models.InstalledAppInfo
import com.example.models.IntentFilterInfo
import com.example.models.ProjectMetadata
import com.example.models.UninstalledApkReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.StringReader
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

class ActivityScanner(private val context: Context) {
    private val pm = context.packageManager
    private val appActivitiesCache = ConcurrentHashMap<String, List<DiscoveredActivityInfo>>()
    private val intentFilterCache = ConcurrentHashMap<String, Map<String, List<IntentFilterInfo>>>()

    fun clearCache() {
        appActivitiesCache.clear()
        intentFilterCache.clear()
    }

    suspend fun getActivitiesForPackage(
        packageName: String,
        forceRefresh: Boolean = false
    ): List<DiscoveredActivityInfo> = withContext(Dispatchers.IO) {
        if (!forceRefresh) {
            appActivitiesCache[packageName]?.let { return@withContext it }
        }

        val flags = PackageManager.GET_ACTIVITIES or
            PackageManager.GET_META_DATA or
            PackageManager.MATCH_DISABLED_COMPONENTS
        val pkgInfo: PackageInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, flags)
            }
        }.getOrNull() ?: return@withContext emptyList()

        val appInfo = pkgInfo.applicationInfo ?: return@withContext emptyList()
        val appName = appInfo.loadLabel(pm).toString().ifBlank { packageName }
        val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        val appIcon = runCatching { appInfo.loadIcon(pm) }.getOrNull()
        val versionName = pkgInfo.versionName ?: "1.0"
        val sourceApk = appInfo.sourceDir ?: ""

        // Query intent filters for launchable activities in this package
        val filterMap = buildIntentFilterMapForPackage(packageName)
        val launchableSet = queryLaunchableComponents(packageName)

        val list = pkgInfo.activities.orEmpty().map { act ->
            val cls = act.name
            val enabled = act.enabled && try {
                when (pm.getComponentEnabledSetting(ComponentName(packageName, cls))) {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> false
                    else -> true
                }
            } catch (_: Throwable) {
                act.enabled
            }
            val label = runCatching { act.loadLabel(pm).toString() }.getOrDefault("").ifBlank {
                cls.substringAfterLast('.')
            }
            val launchMode = launchModeName(act.launchMode)
            val themeName = runCatching {
                val themeRes = act.themeResource
                if (themeRes != 0) {
                    runCatching { pm.getResourcesForApplication(packageName).getResourceName(themeRes) }
                        .getOrElse { "0x${themeRes.toString(16)}" }
                } else ""
            }.getOrDefault("")
            val isLaunchable = act.exported && enabled && act.permission.isNullOrBlank() ||
                cls in launchableSet

            DiscoveredActivityInfo(
                appName = appName,
                packageName = packageName,
                versionName = versionName,
                className = cls,
                label = label,
                isSystemApp = isSys,
                isExported = act.exported,
                isEnabled = enabled,
                isLaunchable = isLaunchable,
                isUninstalledApk = false,
                permission = act.permission ?: "",
                launchMode = launchMode,
                parentActivity = act.parentActivityName ?: "",
                configChanges = formatConfigChanges(act.configChanges),
                themeName = themeName,
                intentFilters = filterMap[cls].orEmpty(),
                sourceApkPath = sourceApk,
                icon = runCatching { act.loadIcon(pm) }.getOrNull() ?: appIcon,
                manifestSnippet = buildManifestSnippet(act, launchMode),
                componentType = "activity"
            )
        }.sortedWith(compareByDescending<DiscoveredActivityInfo> { it.isExported }.thenBy { it.className.substringAfterLast('.').lowercase() })

        appActivitiesCache[packageName] = list
        list
    }

    suspend fun populateActivityCounts(apps: List<InstalledAppInfo>): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            apps.map { app ->
                val acts = appActivitiesCache[app.packageName]
                    ?: getActivitiesForPackage(app.packageName)
                app.copy(
                    activityCount = acts.size,
                    exportedActivityCount = acts.count { it.isExported },
                    nonExportedActivityCount = acts.count { !it.isExported }
                )
            }
        }

    fun launchActivity(activity: DiscoveredActivityInfo): Result<String> {
        if (activity.isUninstalledApk) {
            return Result.failure(IllegalStateException("Uninstalled APK activities cannot be launched directly until the app is installed."))
        }
        if (!activity.isEnabled) {
            return Result.failure(IllegalStateException("This activity is disabled in AndroidManifest or by the user."))
        }
        if (!activity.isExported && activity.packageName != context.packageName) {
            return Result.failure(IllegalStateException("Security restriction: this activity is not exported (android:exported=\"false\")."))
        }
        val intent = Intent().apply {
            component = ComponentName(activity.packageName, activity.className)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (activity.intentFilters.any { it.actions.contains(Intent.ACTION_MAIN) }) {
                action = Intent.ACTION_MAIN
            }
        }
        return try {
            context.startActivity(intent)
            Result.success("Launched ${activity.componentShort}")
        } catch (se: SecurityException) {
            Result.failure(IllegalStateException("Permission denied by Android OS: ${se.message ?: "requires system or signature permission"}"))
        } catch (_: ActivityNotFoundException) {
            Result.failure(IllegalStateException("Activity not found or not accessible to this user."))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException("Unable to launch: ${t.message}"))
        }
    }

    fun requestPinnedShortcut(activity: DiscoveredActivityInfo): Result<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return Result.failure(IllegalStateException("Pinned shortcuts require Android 8.0+."))
        }
        if (activity.isUninstalledApk || !activity.isLaunchable) {
            return Result.failure(IllegalStateException("Only launchable installed activities can be pinned."))
        }
        val sm = context.getSystemService(ShortcutManager::class.java)
            ?: return Result.failure(IllegalStateException("ShortcutManager unavailable."))
        if (!sm.isRequestPinShortcutSupported) {
            return Result.failure(IllegalStateException("Current launcher does not support pinned shortcuts."))
        }
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(activity.packageName, activity.className)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val icon = activity.icon?.let { d ->
            runCatching {
                val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                d.setBounds(0, 0, canvas.width, canvas.height)
                d.draw(canvas)
                Icon.createWithBitmap(bmp)
            }.getOrNull()
        } ?: Icon.createWithResource(context, android.R.drawable.sym_def_app_icon)

        val info = ShortcutInfo.Builder(context, "act_${activity.packageName}_${activity.className.hashCode()}")
            .setShortLabel(activity.label.ifBlank { activity.className.substringAfterLast('.') }.take(25))
            .setLongLabel(activity.componentShort)
            .setIcon(icon)
            .setIntent(launchIntent)
            .build()

        val ok = sm.requestPinShortcut(info, null)
        return if (ok) Result.success("Shortcut request sent to launcher.")
        else Result.failure(IllegalStateException("Launcher declined shortcut request."))
    }

    suspend fun inspectUninstalledApkUri(uri: Uri, displayLabel: String): Result<UninstalledApkReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempApk = File(context.cacheDir, "inspect_${System.currentTimeMillis()}.apk")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempApk).use { output -> input.copyTo(output) }
                } ?: error("Cannot read selected APK URI.")
                try {
                    inspectApkFile(tempApk, displayLabel)
                } finally {
                    tempApk.delete()
                }
            }
        }

    suspend fun inspectProjectApk(project: ProjectMetadata): Result<UninstalledApkReport> =
        withContext(Dispatchers.IO) {
            runCatching {
                val apk = File(project.originalApkPath)
                if (!apk.exists()) error("Original APK not found inside project '${project.name}'.")
                inspectApkFile(apk, "${project.name} (original.apk)", project.projectDirPath)
            }
        }

    private fun inspectApkFile(
        apkFile: File,
        sourceLabel: String,
        projectDirPath: String = ""
    ): UninstalledApkReport {
        var manifestBytes: ByteArray? = null
        var arscBytes: ByteArray? = null
        ZipInputStream(BufferedInputStream(FileInputStream(apkFile))).use { zis ->
            while (true) {
                val e = zis.nextEntry ?: break
                when (e.name) {
                    "AndroidManifest.xml" -> manifestBytes = zis.readBytes()
                    "resources.arsc" -> arscBytes = zis.readBytes()
                }
                zis.closeEntry()
                if (manifestBytes != null && arscBytes != null) break
            }
        }
        val mBytes = manifestBytes ?: error("APK is missing AndroidManifest.xml.")
        val arsc = arscBytes?.let { runCatching { ArscDecoder.decode(it) }.getOrNull() }
        val xml = AxmlDecoder.decode(mBytes, arsc?.idToRef.orEmpty())
        val appNameFromArsc = arsc?.strings?.get("app_name")

        var pkg = ""
        var appName = appNameFromArsc ?: sourceLabel
        var vName = "1.0"
        var vCode = 1L
        var minSdk = 21
        var targetSdk = 34
        val permissions = mutableListOf<String>()
        val features = mutableListOf<String>()
        val activities = mutableListOf<DiscoveredActivityInfo>()
        val services = mutableListOf<DiscoveredActivityInfo>()
        val receivers = mutableListOf<DiscoveredActivityInfo>()
        val providers = mutableListOf<DiscoveredActivityInfo>()

        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(StringReader(xml))

        var currentCompType: String? = null
        var currentCompName = ""
        var currentExported = false
        var currentEnabled = true
        var currentPerm = ""
        var currentLaunchMode = "standard"
        var currentTheme = ""
        var currentParent = ""
        var currentFilters = mutableListOf<IntentFilterInfo>()
        var inFilter = false
        var fActions = mutableListOf<String>()
        var fCats = mutableListOf<String>()
        var fSchemes = mutableListOf<String>()
        var fMimes = mutableListOf<String>()

        fun attr(name: String): String =
            parser.getAttributeValue(null, "android:$name")
                ?: parser.getAttributeValue(null, name)
                ?: ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "manifest" -> {
                            pkg = parser.getAttributeValue(null, "package") ?: pkg
                            vName = attr("versionName").ifBlank { vName }
                            vCode = attr("versionCode").toLongOrNull() ?: vCode
                        }
                        "uses-sdk" -> {
                            minSdk = attr("minSdkVersion").toIntOrNull() ?: minSdk
                            targetSdk = attr("targetSdkVersion").toIntOrNull() ?: targetSdk
                        }
                        "uses-permission", "uses-permission-sdk-23" -> {
                            val p = attr("name")
                            if (p.isNotBlank()) permissions.add(p)
                        }
                        "uses-feature" -> {
                            val f = attr("name")
                            if (f.isNotBlank()) features.add(f)
                        }
                        "application" -> {
                            val lbl = attr("label")
                            if (lbl.isNotBlank() && !lbl.startsWith("@")) appName = lbl
                        }
                        "activity", "activity-alias", "service", "receiver", "provider" -> {
                            currentCompType = parser.name
                            val rawName = attr("name")
                            currentCompName = if (rawName.startsWith(".") && pkg.isNotBlank()) "$pkg$rawName" else rawName
                            val expStr = attr("exported")
                            currentExported = expStr.equals("true", true)
                            val enStr = attr("enabled")
                            currentEnabled = if (enStr.isBlank()) true else enStr.equals("true", true)
                            currentPerm = attr("permission")
                            currentLaunchMode = attr("launchMode").ifBlank { "standard" }
                            currentTheme = attr("theme")
                            currentParent = attr("parentActivityName")
                            currentFilters = mutableListOf()
                        }
                        "intent-filter" -> if (currentCompType != null) {
                            inFilter = true
                            fActions = mutableListOf()
                            fCats = mutableListOf()
                            fSchemes = mutableListOf()
                            fMimes = mutableListOf()
                        }
                        "action" -> if (inFilter) attr("name").takeIf { it.isNotBlank() }?.let { fActions.add(it) }
                        "category" -> if (inFilter) attr("name").takeIf { it.isNotBlank() }?.let { fCats.add(it) }
                        "data" -> if (inFilter) {
                            attr("scheme").takeIf { it.isNotBlank() }?.let { fSchemes.add(it) }
                            attr("mimeType").takeIf { it.isNotBlank() }?.let { fMimes.add(it) }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "intent-filter" -> if (inFilter) {
                            inFilter = false
                            currentFilters.add(IntentFilterInfo(fActions, fCats, fSchemes, fMimes))
                        }
                        "activity", "activity-alias", "service", "receiver", "provider" -> {
                            val type = currentCompType
                            if (type != null && currentCompName.isNotBlank()) {
                                val snippet = """<$type android:name="$currentCompName" android:exported="$currentExported" android:enabled="$currentEnabled"${if (currentPerm.isNotBlank()) """ android:permission="$currentPerm"""" else ""} />"""
                                val info = DiscoveredActivityInfo(
                                    appName = appName,
                                    packageName = pkg,
                                    versionName = vName,
                                    className = currentCompName,
                                    label = currentCompName.substringAfterLast('.'),
                                    isSystemApp = false,
                                    isExported = currentExported || (currentFilters.isNotEmpty() && targetSdk < 31),
                                    isEnabled = currentEnabled,
                                    isLaunchable = false,
                                    isUninstalledApk = true,
                                    permission = currentPerm,
                                    launchMode = currentLaunchMode,
                                    parentActivity = currentParent,
                                    themeName = currentTheme,
                                    intentFilters = currentFilters,
                                    sourceApkPath = apkFile.absolutePath,
                                    projectDirPath = projectDirPath,
                                    manifestSnippet = snippet,
                                    componentType = type
                                )
                                when (type) {
                                    "activity", "activity-alias" -> activities.add(info)
                                    "service" -> services.add(info)
                                    "receiver" -> receivers.add(info)
                                    "provider" -> providers.add(info)
                                }
                            }
                            currentCompType = null
                        }
                    }
                }
            }
            event = parser.next()
        }

        return UninstalledApkReport(
            sourceLabel = sourceLabel,
            sourcePath = apkFile.absolutePath,
            packageName = pkg,
            appName = appName,
            versionName = vName,
            versionCode = vCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = permissions.distinct(),
            requiredFeatures = features.distinct(),
            activities = activities,
            services = services,
            receivers = receivers,
            providers = providers
        )
    }

    fun saveReportToProject(report: UninstalledApkReport, project: ProjectMetadata): File {
        val outFile = File(project.projectDirPath, "logs/activity_scan_${System.currentTimeMillis()}.json")
        outFile.parentFile?.mkdirs()
        val obj = JSONObject().apply {
            put("packageName", report.packageName)
            put("appName", report.appName)
            put("versionName", report.versionName)
            put("minSdk", report.minSdk)
            put("targetSdk", report.targetSdk)
            put("permissions", JSONArray(report.permissions))
            put("requiredFeatures", JSONArray(report.requiredFeatures))
            put("activities", JSONArray(report.activities.map { it.className }))
            put("services", JSONArray(report.services.map { it.className }))
            put("receivers", JSONArray(report.receivers.map { it.className }))
            put("providers", JSONArray(report.providers.map { it.className }))
        }
        outFile.writeText(obj.toString(2))
        return outFile
    }

    private fun queryLaunchableComponents(pkg: String): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg)
        val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return res.mapNotNull { it.activityInfo?.name }.toSet()
    }

    private fun buildIntentFilterMapForPackage(pkg: String): Map<String, List<IntentFilterInfo>> {
        intentFilterCache[pkg]?.let { return it }
        val result = HashMap<String, MutableList<IntentFilterInfo>>()
        val actions = listOf(Intent.ACTION_MAIN, Intent.ACTION_VIEW, Intent.ACTION_SEND)
        for (act in actions) {
            val intent = Intent(act).setPackage(pkg)
            val resolved = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.GET_RESOLVED_FILTER.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, PackageManager.GET_RESOLVED_FILTER)
                }
            }.getOrDefault(emptyList())

            for (ri in resolved) {
                val cls = ri.activityInfo?.name ?: continue
                val f = ri.filter ?: continue
                val acts = (0 until f.countActions()).map { f.getAction(it) }
                val cats = (0 until f.countCategories()).map { f.getCategory(it) }
                val schemes = (0 until f.countDataSchemes()).map { f.getDataScheme(it) }
                val mimes = (0 until f.countDataTypes()).map { f.getDataType(it) }
                result.getOrPut(cls) { mutableListOf() }.add(IntentFilterInfo(acts, cats, schemes, mimes))
            }
        }
        intentFilterCache[pkg] = result
        return result
    }

    private fun launchModeName(mode: Int): String = when (mode) {
        ActivityInfo.LAUNCH_SINGLE_TOP -> "singleTop"
        ActivityInfo.LAUNCH_SINGLE_TASK -> "singleTask"
        ActivityInfo.LAUNCH_SINGLE_INSTANCE -> "singleInstance"
        ActivityInfo.LAUNCH_SINGLE_INSTANCE_PER_TASK -> "singleInstancePerTask"
        else -> "standard"
    }

    private fun formatConfigChanges(mask: Int): String = buildList {
        if (mask and ActivityInfo.CONFIG_ORIENTATION != 0) add("orientation")
        if (mask and ActivityInfo.CONFIG_SCREEN_SIZE != 0) add("screenSize")
        if (mask and ActivityInfo.CONFIG_KEYBOARD_HIDDEN != 0) add("keyboardHidden")
        if (mask and ActivityInfo.CONFIG_UI_MODE != 0) add("uiMode")
        if (mask and ActivityInfo.CONFIG_LOCALE != 0) add("locale")
    }.joinToString("|").ifBlank { "none" }

    private fun buildManifestSnippet(act: ActivityInfo, launchMode: String): String = buildString {
        appendLine("<activity")
        appendLine("""    android:name="${act.name}"""")
        appendLine("""    android:exported="${act.exported}"""")
        appendLine("""    android:enabled="${act.enabled}"""")
        appendLine("""    android:launchMode="$launchMode"""")
        if (!act.permission.isNullOrBlank()) {
            appendLine("""    android:permission="${act.permission}"""")
        }
        if (!act.parentActivityName.isNullOrBlank()) {
            appendLine("""    android:parentActivityName="${act.parentActivityName}"""")
        }
        append("/>")
    }
}
