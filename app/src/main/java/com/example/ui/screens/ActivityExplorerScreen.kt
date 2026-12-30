package com.example.ui.screens

import android.graphics.drawable.Drawable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Tab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.models.ActivityFilterMode
import com.example.models.ActivitySortMode
import com.example.models.DiscoveredActivityInfo
import com.example.models.InstalledAppInfo
import com.example.models.LogLevel
import com.example.models.ProjectMetadata
import com.example.models.UninstalledApkReport
import com.example.storage.FavoriteActivityEntity
import com.example.storage.RecentScanEntity
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.IdeCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActivityExplorerScreen(
    initialTab: Int,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    selectedApp: InstalledAppInfo?,
    scannedActivities: List<DiscoveredActivityInfo>,
    isLoadingActivities: Boolean,
    favorites: List<FavoriteActivityEntity>,
    recentScans: List<RecentScanEntity>,
    projects: List<ProjectMetadata>,
    uninstalledReport: UninstalledApkReport?,
    onRefreshApps: () -> Unit,
    onSelectApp: (InstalledAppInfo) -> Unit,
    onClearSelectedApp: () -> Unit,
    onToggleFavorite: (DiscoveredActivityInfo) -> Unit,
    onLaunchActivity: (DiscoveredActivityInfo) -> Unit,
    onCreateShortcut: (DiscoveredActivityInfo) -> Unit,
    onExportAppApk: (InstalledAppInfo) -> Unit,
    onDecompileApp: (InstalledAppInfo) -> Unit,
    onPickUninstalledApk: () -> Unit,
    onInspectProjectApk: (ProjectMetadata) -> Unit,
    onSaveUninstalledReport: () -> Unit,
    onLocateInProject: (DiscoveredActivityInfo, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ide = LocalIdeColors.current
    val clipboard = LocalClipboardManager.current

    var tabIndex by remember { mutableIntStateOf(initialTab) }
    LaunchedEffect(initialTab) { tabIndex = initialTab }

    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf(ActivityFilterMode.ALL) }
    var sortMode by remember { mutableStateOf(ActivitySortMode.APP_NAME) }
    var pageLimit by remember { mutableIntStateOf(40) }
    var detailActivity by remember { mutableStateOf<DiscoveredActivityInfo?>(null) }

    val favoriteSet = remember(favorites) { favorites.map { it.componentFull }.toSet() }
    val recentPkgSet = remember(recentScans) { recentScans.map { it.packageName }.toSet() }

    if (selectedApp != null) {
        BackHandler { onClearSelectedApp() }
    }

    // Drill-down: Activity list for selected installed app
    if (selectedApp != null && tabIndex != 2) {
        var actSearch by remember(selectedApp.packageName) { mutableStateOf("") }
        var onlyExported by remember { mutableStateOf(false) }
        var actLimit by remember { mutableIntStateOf(50) }

        val visibleActs = remember(scannedActivities, actSearch, onlyExported) {
            scannedActivities
                .filter { !onlyExported || it.isExported }
                .filter {
                    actSearch.isBlank() ||
                        it.className.contains(actSearch, true) ||
                        it.label.contains(actSearch, true) ||
                        it.intentFilters.any { f ->
                            f.actions.any { a -> a.contains(actSearch, true) } ||
                                f.categories.any { c -> c.contains(actSearch, true) }
                        }
                }
        }

        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClearSelectedApp) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to apps")
                }
                CachedAppIcon(selectedApp.packageName, selectedApp.icon, 36)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(selectedApp.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${selectedApp.packageName} • ${scannedActivities.size} activities",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { onExportAppApk(selectedApp) }) {
                    Icon(Icons.Outlined.Download, "Export APK to folder", tint = MaterialTheme.colorScheme.primary)
                }
            }
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = actSearch,
                    onValueChange = { actSearch = it },
                    placeholder = { Text("Search class, action, category...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(selected = onlyExported, onClick = { onlyExported = !onlyExported }, label = { Text("Exported Only") })
                StatusPill("${scannedActivities.count { it.isExported }} exported", ide.success)
                StatusPill("${scannedActivities.count { !it.isExported }} private", MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (isLoadingActivities) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (visibleActs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    EmptyWorkspaceCard(
                        icon = Icons.Outlined.Android,
                        title = "No matching activities",
                        description = "No manifest-declared activities matched your filter for this app."
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleActs.take(actLimit), key = { it.uniqueKey }) { act ->
                        ActivityRowCard(
                            activity = act,
                            isFavorite = act.componentFull in favoriteSet,
                            onClick = { detailActivity = act },
                            onLaunch = { onLaunchActivity(act) },
                            onToggleFav = { onToggleFavorite(act) },
                            onCopy = {
                                clipboard.setText(AnnotatedString(act.componentShort))
                                onShowMessage("Copied ${act.componentShort}")
                            }
                        )
                    }
                    if (visibleActs.size > actLimit) {
                        item {
                            OutlinedButton(
                                onClick = { actLimit += 50 },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Load more (${visibleActs.size - actLimit} remaining)")
                            }
                        }
                    }
                }
            }
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Explorer") }, modifier = Modifier.testTag("act_tab_explorer"))
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("System") }, modifier = Modifier.testTag("act_tab_system"))
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Uninstalled") }, modifier = Modifier.testTag("act_tab_uninstalled"))
            }

            when (tabIndex) {
                0, 1 -> {
                    val isSystemTab = tabIndex == 1
                    val filteredApps = remember(installedApps, searchQuery, filterMode, sortMode, isSystemTab, recentPkgSet, favoriteSet) {
                        installedApps
                            .filter { if (isSystemTab) it.isSystemApp else true }
                            .filter { app ->
                                if (isSystemTab) true else when (filterMode) {
                                    ActivityFilterMode.ALL -> true
                                    ActivityFilterMode.USER -> !app.isSystemApp
                                    ActivityFilterMode.SYSTEM -> app.isSystemApp
                                    ActivityFilterMode.RECENT -> app.packageName in recentPkgSet
                                    ActivityFilterMode.HAS_EXPORTED -> app.exportedActivityCount > 0
                                    ActivityFilterMode.HAS_NON_EXPORTED -> app.nonExportedActivityCount > 0
                                    ActivityFilterMode.FAVORITES -> favorites.any { it.packageName == app.packageName }
                                }
                            }
                            .filter {
                                searchQuery.isBlank() ||
                                    it.appName.contains(searchQuery, true) ||
                                    it.packageName.contains(searchQuery, true)
                            }
                            .let { list ->
                                when (sortMode) {
                                    ActivitySortMode.APP_NAME, ActivitySortMode.ALPHABETICAL -> list.sortedBy { it.appName.lowercase() }
                                    ActivitySortMode.PACKAGE_NAME -> list.sortedBy { it.packageName.lowercase() }
                                    ActivitySortMode.ACTIVITY_COUNT -> list.sortedByDescending { it.activityCount }
                                    ActivitySortMode.SYSTEM_FIRST -> list.sortedWith(compareBy({ !it.isSystemApp }, { it.appName.lowercase() }))
                                    ActivitySortMode.USER_FIRST -> list.sortedWith(compareBy({ it.isSystemApp }, { it.appName.lowercase() }))
                                }
                            }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(if (isSystemTab) "Search system apps..." else "Search app or package...") },
                                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                                trailingIcon = if (searchQuery.isNotEmpty()) {
                                    { IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Outlined.Close, "Clear") } }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("activity_search_input")
                            )
                            IconButton(onClick = onRefreshApps) { Icon(Icons.Outlined.Refresh, "Rescan") }
                        }

                        if (!isSystemTab) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ActivityFilterMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = filterMode == mode,
                                        onClick = { filterMode = mode },
                                        label = { Text(mode.label) }
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ActivitySortMode.entries.forEach { sm ->
                                FilterChip(
                                    selected = sortMode == sm,
                                    onClick = { sortMode = sm },
                                    label = { Text("Sort: ${sm.label}") }
                                )
                            }
                        }
                    }

                    if (isLoadingApps) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    } else if (filteredApps.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            EmptyWorkspaceCard(
                                icon = Icons.Outlined.Android,
                                title = "No applications matched",
                                description = if (isSystemTab) "Visible system apps are discovered dynamically via targeted <queries> rules on Android 11+." else "Adjust your filter or refresh the package scan."
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (!isSystemTab && filterMode == ActivityFilterMode.FAVORITES && favorites.isNotEmpty()) {
                                item { SectionHeader("Favourite Activities (${favorites.size})") }
                                items(favorites, key = { it.componentFull }) { fav ->
                                    IdeCard(onClick = {
                                        val foundApp = installedApps.find { it.packageName == fav.packageName }
                                        if (foundApp != null) onSelectApp(foundApp)
                                    }) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(Icons.Rounded.Star, null, tint = ide.warning, modifier = Modifier.size(20.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(fav.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(fav.componentFull, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = {
                                                clipboard.setText(AnnotatedString(fav.componentFull))
                                                onShowMessage("Copied ${fav.componentFull}")
                                            }) { Icon(Icons.Outlined.ContentCopy, "Copy") }
                                        }
                                    }
                                }
                            }
                            items(filteredApps.take(pageLimit), key = { it.packageName }) { app ->
                                IdeCard(onClick = { onSelectApp(app) }, modifier = Modifier.testTag("act_app_${app.packageName}")) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CachedAppIcon(app.packageName, app.icon, 44)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(app.appName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                StatusPill(if (app.isSystemApp) "SYSTEM" else "USER", if (app.isSystemApp) ide.warning else ide.success)
                                                StatusPill("${app.activityCount} act", MaterialTheme.colorScheme.primary)
                                                StatusPill("${app.exportedActivityCount} exp", ide.info)
                                                if (app.splitSourceDirs.isNotEmpty()) StatusPill("SPLIT", MaterialTheme.colorScheme.secondary)
                                            }
                                        }
                                        IconButton(onClick = { onExportAppApk(app) }) {
                                            Icon(Icons.Outlined.Download, "Export APK", tint = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                            if (filteredApps.size > pageLimit) {
                                item {
                                    OutlinedButton(onClick = { pageLimit += 40 }, modifier = Modifier.fillMaxWidth()) {
                                        Text("Load more (${filteredApps.size - pageLimit} remaining)")
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                    }
                }
                2 -> {
                    UninstalledInspectorPane(
                        projects = projects,
                        report = uninstalledReport,
                        isFavorite = { it.componentFull in favoriteSet },
                        onPickApk = onPickUninstalledApk,
                        onInspectProject = onInspectProjectApk,
                        onSaveReport = onSaveUninstalledReport,
                        onSelectDetail = { detailActivity = it },
                        onToggleFavorite = onToggleFavorite,
                        onCopy = { txt ->
                            clipboard.setText(AnnotatedString(txt))
                            onShowMessage("Copied $txt")
                        }
                    )
                }
            }
        }
    }

    detailActivity?.let { act ->
        val isFav = act.componentFull in favoriteSet
        ModalBottomSheet(onDismissRequest = { detailActivity = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CachedAppIcon(act.packageName, act.icon, 48)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(act.label, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${act.appName} • v${act.versionName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onToggleFavorite(act) }) {
                        Icon(if (isFav) Icons.Rounded.Star else Icons.Outlined.StarBorder, "Favourite", tint = ide.warning)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill(act.componentType.uppercase(), MaterialTheme.colorScheme.primary)
                    StatusPill(if (act.isExported) "EXPORTED" else "PRIVATE", if (act.isExported) ide.success else ide.warning)
                    StatusPill(if (act.isEnabled) "ENABLED" else "DISABLED", if (act.isEnabled) ide.info else ide.error)
                    if (act.isUninstalledApk) StatusPill("UNINSTALLED APK", ide.warning)
                }
                Text("Component:\n${act.componentShort}\n${act.componentFull}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                Text("Launch mode: ${act.launchMode} • Config: ${act.configChanges.ifBlank { "none" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (act.permission.isNotBlank()) NoticeBanner("Requires permission: ${act.permission}", LogLevel.WARN)
                if (act.themeName.isNotBlank()) Text("Theme: ${act.themeName}", style = MaterialTheme.typography.labelSmall)
                if (act.parentActivity.isNotBlank()) Text("Parent: ${act.parentActivity}", style = MaterialTheme.typography.labelSmall)

                if (act.intentFilters.isNotEmpty()) {
                    SectionHeader("Intent Filters (${act.intentFilters.size})")
                    act.intentFilters.take(5).forEach { f ->
                        IdeCard {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (f.actions.isNotEmpty()) Text("Actions: ${f.actions.joinToString()}", style = MaterialTheme.typography.labelSmall)
                                if (f.categories.isNotEmpty()) Text("Categories: ${f.categories.joinToString()}", style = MaterialTheme.typography.labelSmall)
                                if (f.dataSchemes.isNotEmpty()) Text("Schemes: ${f.dataSchemes.joinToString()}", style = MaterialTheme.typography.labelSmall)
                                if (f.mimeTypes.isNotEmpty()) Text("MIME: ${f.mimeTypes.joinToString()}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                if (act.manifestSnippet.isNotBlank()) {
                    SectionHeader("Manifest Declaration")
                    Text(
                        text = act.manifestSnippet,
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ide.editorBg)
                            .padding(10.dp)
                    )
                }

                if (!act.isUninstalledApk) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onLaunchActivity(act) },
                            enabled = act.isEnabled,
                            modifier = Modifier.weight(1f).testTag("detail_launch_activity_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Launch, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Launch")
                        }
                        OutlinedButton(onClick = { onCreateShortcut(act) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.PushPin, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Shortcut")
                        }
                    }
                } else {
                    NoticeBanner(
                        "Uninstalled APK activity — cannot be launched directly without installing the APK and its dependencies.",
                        LogLevel.WARN
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(act.componentShort))
                        onShowMessage("Copied component name")
                    }) {
                        Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy Component")
                    }
                    OutlinedButton(onClick = {
                        clipboard.setText(AnnotatedString(act.manifestSnippet))
                        onShowMessage("Copied manifest XML snippet")
                    }) { Text("Copy XML") }
                    OutlinedButton(onClick = { detailActivity = null; onLocateInProject(act, true) }) {
                        Icon(Icons.Outlined.Code, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open Smali")
                    }
                    OutlinedButton(onClick = { detailActivity = null; onLocateInProject(act, false) }) {
                        Text("Open Java")
                    }
                }

                val containingApp = installedApps.find { it.packageName == act.packageName }
                if (containingApp != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { detailActivity = null; onExportAppApk(containingApp) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export APK")
                        }
                        Button(onClick = { detailActivity = null; onDecompileApp(containingApp) }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Decompile")
                        }
                    }
                }
                NoticeBanner(
                    "Individual activities depend on their containing APK's resources, manifest, and signature and cannot be extracted as standalone installable APKs.",
                    LogLevel.INFO
                )
            }
        }
    }
}

@Composable
private fun ActivityRowCard(
    activity: DiscoveredActivityInfo,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onLaunch: () -> Unit,
    onToggleFav: () -> Unit,
    onCopy: () -> Unit
) {
    val ide = LocalIdeColors.current
    IdeCard(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(activity.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    activity.className,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    StatusPill(
                        text = if (activity.isExported) "EXP" else "PRIV",
                        color = if (activity.isExported) ide.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        icon = if (!activity.isExported) Icons.Rounded.Lock else null
                    )
                    if (!activity.isEnabled) StatusPill("DISABLED", ide.error)
                    if (activity.isUninstalledApk) StatusPill("UNINST", ide.warning)
                    if (activity.permission.isNotBlank()) StatusPill("PERM", ide.warning)
                }
            }
            IconButton(onClick = onToggleFav) {
                Icon(if (isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder, "Favourite", tint = ide.warning)
            }
            IconButton(onClick = onCopy) {
                Icon(Icons.Outlined.ContentCopy, "Copy component", modifier = Modifier.size(18.dp))
            }
            if (!activity.isUninstalledApk) {
                IconButton(onClick = onLaunch) {
                    Icon(Icons.AutoMirrored.Outlined.Launch, "Launch", tint = if (activity.isExported && activity.isEnabled) ide.success else MaterialTheme.colorScheme.outline)
                }
            }
        }
    }
}

@Composable
private fun UninstalledInspectorPane(
    projects: List<ProjectMetadata>,
    report: UninstalledApkReport?,
    isFavorite: (DiscoveredActivityInfo) -> Boolean,
    onPickApk: () -> Unit,
    onInspectProject: (ProjectMetadata) -> Unit,
    onSaveReport: () -> Unit,
    onSelectDetail: (DiscoveredActivityInfo) -> Unit,
    onToggleFavorite: (DiscoveredActivityInfo) -> Unit,
    onCopy: (String) -> Unit
) {
    val ide = LocalIdeColors.current
    var compTab by remember { mutableIntStateOf(0) }

    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            IdeCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader("Inspect Uninstalled APK", subtitle = "Decode manifest without installing")
                    Button(onClick = onPickApk, modifier = Modifier.fillMaxWidth().testTag("inspect_uninstalled_apk_button")) {
                        Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pick APK from Storage")
                    }
                    if (projects.isNotEmpty()) {
                        Text("Or inspect an existing project's original APK:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        projects.take(3).forEach { proj ->
                            OutlinedButton(onClick = { onInspectProject(proj) }, modifier = Modifier.fillMaxWidth()) {
                                Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("${proj.name} (${proj.packageName})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        if (report != null) {
            item {
                IdeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(report.appName, style = MaterialTheme.typography.titleMedium)
                                Text(report.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill("UNINSTALLED", ide.warning)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusPill("v${report.versionName}", MaterialTheme.colorScheme.primary)
                            StatusPill("API ${report.minSdk}–${report.targetSdk}", MaterialTheme.colorScheme.secondary)
                            StatusPill("${report.permissions.size} perms", ide.info)
                        }
                        OutlinedButton(onClick = onSaveReport, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Scan Report JSON to Active Project")
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(selected = compTab == 0, onClick = { compTab = 0 }, label = { Text("Activities (${report.activities.size})") })
                    FilterChip(selected = compTab == 1, onClick = { compTab = 1 }, label = { Text("Services (${report.services.size})") })
                    FilterChip(selected = compTab == 2, onClick = { compTab = 2 }, label = { Text("Receivers (${report.receivers.size})") })
                    FilterChip(selected = compTab == 3, onClick = { compTab = 3 }, label = { Text("Providers (${report.providers.size})") })
                }
            }
            val list = when (compTab) {
                0 -> report.activities
                1 -> report.services
                2 -> report.receivers
                else -> report.providers
            }
            items(list, key = { it.uniqueKey }) { act ->
                ActivityRowCard(
                    activity = act,
                    isFavorite = isFavorite(act),
                    onClick = { onSelectDetail(act) },
                    onLaunch = {},
                    onToggleFav = { onToggleFavorite(act) },
                    onCopy = { onCopy(act.componentShort) }
                )
            }
        }
    }
}

@Composable
fun CachedAppIcon(cacheKey: String, drawable: Drawable?, sizeDp: Int) {
    val bmp = remember(cacheKey, drawable) {
        FormatUtils.getCachedIcon(cacheKey, drawable, sizePx = (sizeDp * 2).coerceIn(48, 128))
    }
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = "App icon",
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Android, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size((sizeDp * 0.55f).dp))
        }
    }
}
