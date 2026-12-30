package com.example.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.models.AppTab
import com.example.models.ThemeMode
import com.example.models.ToolsSubScreen
import com.example.ui.components.ActiveOperationStrip
import com.example.ui.components.ApkExportResultDialog
import com.example.ui.components.ZipExportOptionsDialog
import com.example.ui.components.ZipExportResultDialog
import com.example.ui.screens.ActivityExplorerScreen
import com.example.ui.screens.AppsImportScreen
import com.example.ui.screens.BuildScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.theme.ApkStudioTheme
import com.example.viewmodel.ApkStudioViewModel
import kotlinx.coroutines.launch

private data class NavItemSpec(
    val tab: AppTab,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val RAIL_AND_DRAWER_ITEMS = listOf(
    NavItemSpec(AppTab.DASHBOARD, Icons.Filled.Home, Icons.Outlined.Home),
    NavItemSpec(AppTab.ACTIVITIES, Icons.Filled.Policy, Icons.Outlined.Policy),
    NavItemSpec(AppTab.APPS, Icons.Filled.Android, Icons.Outlined.Android),
    NavItemSpec(AppTab.EDITOR, Icons.Filled.Code, Icons.Outlined.Code),
    NavItemSpec(AppTab.BUILD, Icons.Filled.Build, Icons.Outlined.Build),
    NavItemSpec(AppTab.TOOLS, Icons.Filled.Tune, Icons.Outlined.Tune)
)

// M3 NavigationBar recommends up to 5 items; Tools is accessible from TopAppBar & Drawer.
private val BOTTOM_NAV_ITEMS = RAIL_AND_DRAWER_ITEMS.filterNot { it.tab == AppTab.TOOLS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApkStudioApp(viewModel: ApkStudioViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val toolsSub by viewModel.toolsSubScreen.collectAsStateWithLifecycle()
    val editorMode by viewModel.editorSubMode.collectAsStateWithLifecycle()
    val activitiesInitialTab by viewModel.activitiesInitialTab.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val buildHistory by viewModel.buildHistory.collectAsStateWithLifecycle()
    val lastBuild by viewModel.lastBuildRecord.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val loadingApps by viewModel.loadingApps.collectAsStateWithLifecycle()
    val openTabs by viewModel.openTabs.collectAsStateWithLifecycle()
    val activeTabPath by viewModel.activeTabPath.collectAsStateWithLifecycle()
    val explorerDir by viewModel.fileExplorerDir.collectAsStateWithLifecycle()
    val explorerNodes by viewModel.fileNodes.collectAsStateWithLifecycle()
    val manifestXml by viewModel.manifestXml.collectAsStateWithLifecycle()
    val manifestIssues by viewModel.manifestIssues.collectAsStateWithLifecycle()
    val buildConfig by viewModel.buildConfig.collectAsStateWithLifecycle()
    val savedKeystores by viewModel.savedKeystores.collectAsStateWithLifecycle()
    val debugKeyInfo by viewModel.debugKeyInfo.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val snackbarMsg by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    // ZIP Export & APK Export states
    val zipExportDialogProject by viewModel.zipExportDialogProject.collectAsStateWithLifecycle()
    val pendingZipRequest by viewModel.pendingZipRequest.collectAsStateWithLifecycle()
    val lastZipExportResult by viewModel.lastZipExportResult.collectAsStateWithLifecycle()
    val pendingExportBuild by viewModel.pendingExportBuild.collectAsStateWithLifecycle()
    val pendingApkExportApp by viewModel.pendingApkExportApp.collectAsStateWithLifecycle()
    val lastApkExportResult by viewModel.lastApkExportResult.collectAsStateWithLifecycle()

    // Activity Explorer states
    val selectedAppForActivities by viewModel.selectedAppForActivities.collectAsStateWithLifecycle()
    val scannedActivities by viewModel.scannedActivities.collectAsStateWithLifecycle()
    val loadingActivities by viewModel.loadingActivities.collectAsStateWithLifecycle()
    val favoriteActivities by viewModel.favoriteActivities.collectAsStateWithLifecycle()
    val recentScans by viewModel.recentScans.collectAsStateWithLifecycle()
    val uninstalledReport by viewModel.uninstalledReport.collectAsStateWithLifecycle()

    val darkTheme = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    // SAF Launchers
    val pickSingleApk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context.contentResolver, uri)?.substringBeforeLast('.') ?: "ImportedAPK"
            viewModel.decompileApkUris(uri, emptyList(), name)
        }
    }

    val pickUninstalledApk = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context.contentResolver, uri)?.substringBeforeLast('.') ?: "UninstalledAPK"
            viewModel.inspectUninstalledApkUri(uri, name)
        }
    }

    val pickSplitApks = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val base = uris.first()
            val splits = uris.drop(1)
            val name = queryDisplayName(context.contentResolver, base)?.substringBeforeLast('.') ?: "SplitBundle"
            viewModel.decompileApkUris(base, splits, name)
        }
    }

    val pickProjectZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importProjectZip(uri)
    }

    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) viewModel.executeZipExportToUri(uri)
    }

    val exportAppFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri: Uri? ->
        if (treeUri != null) viewModel.exportAppApkToFolder(treeUri)
    }

    val exportBuildApkLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportBuildApkToUri(uri)
    }

    val pickKeystoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = queryDisplayName(context.contentResolver, uri) ?: "user_keystore.p12"
            viewModel.importCustomKeystore(uri, name)
        }
    }

    LaunchedEffect(pendingZipRequest) {
        pendingZipRequest?.let { (project, mode, _) ->
            val safeName = project.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val suffix = when (mode.name) {
                "COMPLETE_NO_BUILD" -> "Project"
                "COMPLETE_WITH_ORIGINAL_APK" -> "Full"
                "JAVA_ONLY" -> "Java"
                "SMALI_ONLY" -> "Smali"
                "RESOURCES_ONLY" -> "Resources"
                "MANIFEST_AND_CONFIG" -> "Config"
                "ORIGINAL_APK_ONLY" -> "OriginalAPK"
                else -> "Selected"
            }
            exportZipLauncher.launch("${safeName}_${suffix}.zip")
        }
    }
    LaunchedEffect(pendingApkExportApp) {
        if (pendingApkExportApp != null) {
            exportAppFolderLauncher.launch(null)
        }
    }
    LaunchedEffect(pendingExportBuild) {
        pendingExportBuild?.let { exportBuildApkLauncher.launch("${it.projectName.replace(" ", "_")}_${it.variant}.apk") }
    }
    LaunchedEffect(snackbarMsg) {
        snackbarMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearSnackbar()
        }
    }

    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        viewModel.navigateTo(AppTab.DASHBOARD)
    }

    ApkStudioTheme(darkTheme = darkTheme) {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Code, null, tint = Color.White)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            activeProject?.packageName ?: "No project loaded",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HorizontalDivider()
                    Spacer(Modifier.height(8.dp))
                    RAIL_AND_DRAWER_ITEMS.forEach { item ->
                        NavigationDrawerItem(
                            label = { Text(item.tab.label) },
                            selected = currentTab == item.tab,
                            icon = { Icon(if (currentTab == item.tab) item.selectedIcon else item.unselectedIcon, null) },
                            onClick = {
                                viewModel.navigateTo(item.tab)
                                scope.launch { drawerState.close() }
                            },
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    NavigationDrawerItem(
                        label = { Text("Import APK (SAF)") },
                        selected = false,
                        icon = { Icon(Icons.Outlined.UploadFile, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            pickSingleApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Import Project ZIP") },
                        selected = false,
                        icon = { Icon(Icons.Outlined.UploadFile, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            pickProjectZip.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Export Project ZIP") },
                        selected = false,
                        icon = { Icon(Icons.Outlined.Archive, null) },
                        onClick = {
                            scope.launch { drawerState.close() }
                            viewModel.openZipExportDialog(activeProject ?: projects.firstOrNull())
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("SDK Manager") },
                        selected = currentTab == AppTab.TOOLS && toolsSub == ToolsSubScreen.SDK_MANAGER,
                        icon = { Icon(Icons.Outlined.Memory, null) },
                        onClick = {
                            viewModel.navigateTo(AppTab.TOOLS, ToolsSubScreen.SDK_MANAGER)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Build Console") },
                        selected = currentTab == AppTab.TOOLS && toolsSub == ToolsSubScreen.TERMINAL,
                        icon = { Icon(Icons.Outlined.Terminal, null) },
                        onClick = {
                            viewModel.navigateTo(AppTab.TOOLS, ToolsSubScreen.TERMINAL)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                    NavigationDrawerItem(
                        label = { Text("Settings") },
                        selected = currentTab == AppTab.TOOLS && toolsSub == ToolsSubScreen.SETTINGS,
                        icon = { Icon(Icons.Outlined.Settings, null) },
                        onClick = {
                            viewModel.navigateTo(AppTab.TOOLS, ToolsSubScreen.SETTINGS)
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.padding(horizontal = 12.dp)
                    )
                }
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 800.dp

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(
                                        text = when (currentTab) {
                                            AppTab.DASHBOARD -> stringResource(R.string.app_name)
                                            AppTab.ACTIVITIES -> "Activity Explorer"
                                            AppTab.APPS -> "Apps & Import"
                                            AppTab.EDITOR -> activeProject?.name ?: "Project Editor"
                                            AppTab.BUILD -> "Build & Sign"
                                            AppTab.TOOLS -> "Tools"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (currentTab == AppTab.EDITOR && activeProject != null) {
                                        Text(
                                            text = activeProject!!.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            },
                            navigationIcon = {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_drawer_button")
                                ) {
                                    Icon(Icons.Outlined.Menu, stringResource(R.string.content_desc_menu))
                                }
                            },
                            actions = {
                                IconButton(
                                    onClick = { viewModel.navigateTo(AppTab.TOOLS, ToolsSubScreen.TERMINAL) },
                                    modifier = Modifier.testTag("topbar_terminal_button")
                                ) {
                                    Icon(Icons.Outlined.Terminal, "Open Build Console")
                                }
                                IconButton(
                                    onClick = { viewModel.navigateTo(AppTab.TOOLS, ToolsSubScreen.SETTINGS) },
                                    modifier = Modifier.testTag("topbar_settings_button")
                                ) {
                                    Icon(Icons.Outlined.Settings, "Open Settings")
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            )
                        )
                    },
                    bottomBar = {
                        if (!useRail) {
                            NavigationBar {
                                BOTTOM_NAV_ITEMS.forEach { item ->
                                    val selected = currentTab == item.tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(item.tab) },
                                        icon = { Icon(if (selected) item.selectedIcon else item.unselectedIcon, item.tab.label) },
                                        label = { Text(item.tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useRail) {
                            NavigationRail(modifier = Modifier.fillMaxHeight()) {
                                RAIL_AND_DRAWER_ITEMS.forEach { item ->
                                    val selected = currentTab == item.tab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(item.tab) },
                                        icon = { Icon(if (selected) item.selectedIcon else item.unselectedIcon, item.tab.label) },
                                        label = { Text(item.tab.label) }
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            ActiveOperationStrip(
                                progress = progress,
                                onCancel = viewModel::cancelActiveOperation
                            )
                            Crossfade(targetState = currentTab, label = "tab_fade", modifier = Modifier.weight(1f)) { tab ->
                                when (tab) {
                                    AppTab.DASHBOARD -> DashboardScreen(
                                        projects = projects,
                                        installedApps = installedApps,
                                        buildHistory = buildHistory,
                                        activeProject = activeProject,
                                        onNavigate = { targetTab, subIdx ->
                                            when (targetTab) {
                                                AppTab.ACTIVITIES -> viewModel.navigateTo(targetTab, activitiesTab = subIdx)
                                                AppTab.APPS -> viewModel.navigateTo(targetTab, appsTab = subIdx)
                                                else -> viewModel.navigateTo(targetTab)
                                            }
                                        },
                                        onLaunchApkImport = {
                                            pickSingleApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                                        },
                                        onLaunchUninstalledInspect = {
                                            pickUninstalledApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                                        },
                                        onOpenZipExport = viewModel::openZipExportDialog,
                                        onCreateBlankProject = viewModel::createBlankProject,
                                        onOpenProject = { viewModel.openProject(it, switchToEditor = true) },
                                        onInspectAppActivities = { app ->
                                            viewModel.scanActivitiesForApp(app)
                                            viewModel.navigateTo(AppTab.ACTIVITIES, activitiesTab = 0)
                                        },
                                        onRenameProject = viewModel::renameProject,
                                        onDuplicateProject = viewModel::duplicateProject,
                                        onDeleteProject = viewModel::deleteProject
                                    )
                                    AppTab.ACTIVITIES -> ActivityExplorerScreen(
                                        initialTab = activitiesInitialTab,
                                        installedApps = installedApps,
                                        isLoadingApps = loadingApps,
                                        selectedApp = selectedAppForActivities,
                                        scannedActivities = scannedActivities,
                                        isLoadingActivities = loadingActivities,
                                        favorites = favoriteActivities,
                                        recentScans = recentScans,
                                        projects = projects,
                                        uninstalledReport = uninstalledReport,
                                        onRefreshApps = { viewModel.refreshInstalledApps(forceRefresh = true) },
                                        onSelectApp = { app -> viewModel.scanActivitiesForApp(app) },
                                        onClearSelectedApp = viewModel::clearSelectedAppForActivities,
                                        onToggleFavorite = viewModel::toggleFavoriteActivity,
                                        onLaunchActivity = viewModel::launchActivity,
                                        onCreateShortcut = viewModel::createActivityShortcut,
                                        onExportAppApk = viewModel::prepareExportAppApkToFolder,
                                        onDecompileApp = viewModel::decompileInstalledApp,
                                        onPickUninstalledApk = {
                                            pickUninstalledApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                                        },
                                        onInspectProjectApk = viewModel::inspectProjectApkActivities,
                                        onSaveUninstalledReport = viewModel::saveUninstalledReportToActiveProject,
                                        onLocateInProject = viewModel::locateActivityInActiveProject,
                                        onShowMessage = viewModel::showMessage
                                    )
                                    AppTab.APPS -> AppsImportScreen(
                                        installedApps = installedApps,
                                        isLoadingApps = loadingApps,
                                        isBusy = progress.active,
                                        onRefreshApps = { viewModel.refreshInstalledApps(forceRefresh = true) },
                                        onLookupPackage = viewModel::lookupPackage,
                                        onDecompileApp = viewModel::decompileInstalledApp,
                                        onExportAppApk = viewModel::prepareExportAppApkToFolder,
                                        onPickSingleApk = {
                                            pickSingleApk.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                                        },
                                        onPickSplitApks = {
                                            pickSplitApks.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream", "*/*"))
                                        }
                                    )
                                    AppTab.EDITOR -> EditorScreen(
                                        activeProject = activeProject,
                                        subMode = editorMode,
                                        openTabs = openTabs,
                                        activeTabPath = activeTabPath,
                                        explorerDir = explorerDir,
                                        explorerNodes = explorerNodes,
                                        manifestXml = manifestXml,
                                        manifestIssues = manifestIssues,
                                        logs = logs,
                                        settings = settings,
                                        onSelectSubMode = viewModel::setEditorSubMode,
                                        onNavigateToApps = { viewModel.navigateTo(AppTab.APPS) },
                                        onOpenNode = viewModel::openFileInEditor,
                                        onNavigateExplorerUp = viewModel::navigateExplorerUp,
                                        onSelectTab = viewModel::selectEditorTab,
                                        onCloseTab = viewModel::closeEditorTab,
                                        onUpdateTabContent = viewModel::updateActiveTabContent,
                                        onUndo = viewModel::undoActiveTab,
                                        onRedo = viewModel::redoActiveTab,
                                        onSaveTab = { viewModel.saveActiveTab(false) },
                                        onUpdateManifestXml = viewModel::updateManifestXml,
                                        onSaveManifest = viewModel::saveManifestXml,
                                        onToggleWrap = { viewModel.updateSettings { it.copy(wordWrap = !it.wordWrap) } },
                                        onChangeFontSize = { sz -> viewModel.updateSettings { it.copy(editorFontSizeSp = sz) } },
                                        onExportZip = { viewModel.openZipExportDialog(activeProject) },
                                        onShowMessage = viewModel::showMessage
                                    )
                                    AppTab.BUILD -> BuildScreen(
                                        activeProject = activeProject,
                                        buildConfig = buildConfig,
                                        buildHistory = buildHistory,
                                        lastBuildRecord = lastBuild,
                                        debugKeyInfo = debugKeyInfo,
                                        savedKeystores = savedKeystores,
                                        isBusy = progress.active,
                                        onUpdateConfig = viewModel::updateBuildConfig,
                                        onRebuild = viewModel::rebuildActiveProject,
                                        onPickKeystore = { pickKeystoreLauncher.launch(arrayOf("*/*")) },
                                        onExportApk = viewModel::prepareExportBuildApk,
                                        onShareApk = viewModel::shareBuiltApk,
                                        onDeleteBuildRecord = viewModel::deleteBuildRecord,
                                        onClearHistory = viewModel::clearBuildHistory,
                                        onNavigateToApps = { viewModel.navigateTo(AppTab.APPS) }
                                    )
                                    AppTab.TOOLS -> ToolsScreen(
                                        subScreen = toolsSub,
                                        logs = logs,
                                        settings = settings,
                                        activeProjectName = activeProject?.name,
                                        onExportProjectZip = { viewModel.openZipExportDialog(activeProject ?: projects.firstOrNull()) },
                                        onSelectSubScreen = viewModel::setToolsSubScreen,
                                        onClearLogs = viewModel.logManager::clear,
                                        onSaveLogsToFile = { viewModel.logManager.writeLogsToFile(it) },
                                        onUpdateSettings = viewModel::updateSettings,
                                        onShowMessage = viewModel::showMessage
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        zipExportDialogProject?.let { project ->
            ZipExportOptionsDialog(
                project = project,
                onDismiss = viewModel::dismissZipExportDialog,
                onConfirm = { mode, selected -> viewModel.requestZipExport(project, mode, selected) }
            )
        }

        lastZipExportResult?.let { result ->
            ZipExportResultDialog(
                result = result,
                onOpenZip = { viewModel.openExportedZip(result) },
                onShareZip = { viewModel.shareExportedZip(result) },
                onExportAnother = {
                    viewModel.clearLastZipExportResult()
                    viewModel.openZipExportDialog(activeProject ?: projects.firstOrNull())
                },
                onDismiss = viewModel::clearLastZipExportResult
            )
        }

        lastApkExportResult?.let { result ->
            ApkExportResultDialog(
                result = result,
                onDismiss = viewModel::clearLastApkExportResult
            )
        }
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String? = runCatching {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()
