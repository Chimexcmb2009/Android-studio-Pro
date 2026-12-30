package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RocketLaunch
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
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.models.InstalledAppInfo
import com.example.models.LogLevel
import com.example.ui.components.IdeCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsImportScreen(
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    isBusy: Boolean,
    onRefreshApps: () -> Unit,
    onLookupPackage: (String) -> InstalledAppInfo?,
    onDecompileApp: (InstalledAppInfo) -> Unit,
    onPickSingleApk: () -> Unit,
    onPickSplitApks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ide = LocalIdeColors.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    var sortBySize by remember { mutableStateOf(false) }
    var selectedApp by remember { mutableStateOf<InstalledAppInfo?>(null) }

    var manualPkg by remember { mutableStateOf("") }
    var lookupResult by remember { mutableStateOf<InstalledAppInfo?>(null) }
    var lookupError by remember { mutableStateOf<String?>(null) }

    val filteredApps = remember(installedApps, searchQuery, showSystem, sortBySize) {
        installedApps
            .filter { showSystem || !it.isSystemApp }
            .filter {
                searchQuery.isBlank() ||
                    it.appName.contains(searchQuery, ignoreCase = true) ||
                    it.packageName.contains(searchQuery, ignoreCase = true)
            }
            .let { list ->
                if (sortBySize) list.sortedByDescending { it.sizeBytes } else list
            }
    }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tabIndex) {
            Tab(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                text = { Text("Installed Apps (${filteredApps.size})") },
                modifier = Modifier.testTag("tab_installed_apps")
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text("Import APK / Lookup") },
                modifier = Modifier.testTag("tab_import_apk")
            )
        }

        if (tabIndex == 0) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search name or package...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Outlined.Close, "Clear search")
                                }
                            }
                        } else null,
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("apps_search_input")
                    )
                    IconButton(
                        onClick = onRefreshApps,
                        modifier = Modifier.testTag("apps_refresh_button")
                    ) {
                        Icon(Icons.Outlined.Refresh, "Refresh apps")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = showSystem,
                        onClick = { showSystem = !showSystem },
                        label = { Text("Include System") },
                        modifier = Modifier.testTag("filter_system_apps")
                    )
                    FilterChip(
                        selected = sortBySize,
                        onClick = { sortBySize = !sortBySize },
                        label = { Text("Sort by Size") },
                        modifier = Modifier.testTag("filter_sort_size")
                    )
                }
            }

            if (isLoadingApps) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        AppRowCard(app = app, onClick = { selectedApp = app })
                    }
                    item {
                        Spacer(Modifier.height(8.dp))
                        NoticeBanner(
                            text = "App visibility uses targeted <queries> intent filters (no QUERY_ALL_PACKAGES permission). Use the Import APK tab to open any .apk or split APK bundle via SAF.",
                            severity = LogLevel.INFO
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    IdeCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Outlined.UploadFile, null, tint = MaterialTheme.colorScheme.primary)
                                Text("Storage Access Framework Import", style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = "Select a standalone .apk file or choose a base APK together with split APKs (ABI/density/language splits). Zero storage permissions required.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onPickSingleApk,
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).testTag("pick_single_apk_button")
                                ) {
                                    Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pick APK")
                                }
                                OutlinedButton(
                                    onClick = onPickSplitApks,
                                    enabled = !isBusy,
                                    modifier = Modifier.weight(1f).testTag("pick_split_apk_button")
                                ) {
                                    Icon(Icons.Rounded.Layers, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Split Bundle")
                                }
                            }
                        }
                    }
                }

                item {
                    IdeCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Find App by Package Name", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = manualPkg,
                                onValueChange = {
                                    manualPkg = it
                                    lookupError = null
                                },
                                label = { Text("Package Name (e.g. com.example.app)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("manual_package_input")
                            )
                            Button(
                                onClick = {
                                    val found = onLookupPackage(manualPkg)
                                    if (found != null) {
                                        lookupResult = found
                                        lookupError = null
                                    } else {
                                        lookupResult = null
                                        lookupError = "Package '$manualPkg' is not visible via targeted <queries> or is not installed. Import its APK via SAF instead."
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("lookup_package_button")
                            ) {
                                Icon(Icons.Outlined.Search, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lookup Package")
                            }
                            lookupError?.let {
                                NoticeBanner(it, LogLevel.WARN)
                            }
                            lookupResult?.let { app ->
                                AppRowCard(app = app, onClick = { selectedApp = app })
                            }
                        }
                    }
                }

                item {
                    NoticeBanner(
                        text = "Original APK files and split bundles are preserved unmodified under original/. Treat imported APKs as untrusted input — Zip-Slip & size limits are enforced automatically.",
                        severity = LogLevel.INFO
                    )
                }
            }
        }
    }

    selectedApp?.let { app ->
        ModalBottomSheet(onDismissRequest = { selectedApp = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AppDrawableIcon(app.icon, sizeDp = 52)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(app.appName, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill("v${app.versionName} (${app.versionCode})", MaterialTheme.colorScheme.primary)
                    StatusPill("API ${app.minSdk}–${app.targetSdk}", MaterialTheme.colorScheme.secondary)
                    StatusPill(FormatUtils.formatBytes(app.sizeBytes), ide.info)
                }
                if (app.splitSourceDirs.isNotEmpty()) {
                    NoticeBanner(
                        "Split APK detected (${app.splitSourceDirs.size} additional split file(s)). All readable splits will be copied and indexed.",
                        LogLevel.INFO
                    )
                }
                Text(
                    text = "Source: ${app.sourceDir}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        selectedApp = null
                        onDecompileApp(app)
                    },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth().testTag("sheet_decompile_button")
                ) {
                    Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Decompile to Project Workspace")
                }
            }
        }
    }
}

@Composable
private fun AppRowCard(app: InstalledAppInfo, onClick: () -> Unit) {
    val ide = LocalIdeColors.current
    IdeCard(onClick = onClick, modifier = Modifier.testTag("app_card_${app.packageName}")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppDrawableIcon(app.icon, sizeDp = 44)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = app.appName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill("v${app.versionName}", MaterialTheme.colorScheme.primary)
                    StatusPill("SDK ${app.minSdk}/${app.targetSdk}", MaterialTheme.colorScheme.secondary)
                    StatusPill(FormatUtils.formatBytes(app.sizeBytes), ide.info)
                    if (app.splitSourceDirs.isNotEmpty()) {
                        StatusPill("${app.splitSourceDirs.size + 1} splits", ide.warning)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppDrawableIcon(drawable: Drawable?, sizeDp: Int) {
    val bitmap = remember(drawable) {
        drawable?.let { d ->
            runCatching {
                val w = d.intrinsicWidth.coerceIn(48, 128)
                val h = d.intrinsicHeight.coerceIn(48, 128)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                d.setBounds(0, 0, canvas.width, canvas.height)
                d.draw(canvas)
                bmp.asImageBitmap()
            }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "App icon",
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Android, null, tint = MaterialTheme.colorScheme.primary)
        }
    }
}
