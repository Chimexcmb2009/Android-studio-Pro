package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.activities.ActivityScanner
import com.example.build.ApkRebuilder
import com.example.decompiler.DecompilationEngine
import com.example.export.ApkExporter
import com.example.export.ZipExportEngine
import com.example.manifest.ManifestParser
import com.example.models.AbiTarget
import com.example.models.ApkExportResult
import com.example.models.AppSettings
import com.example.models.AppTab
import com.example.models.BuildConfigOptions
import com.example.models.BuildRecord
import com.example.models.DiscoveredActivityInfo
import com.example.models.EditorFileKind
import com.example.models.EditorSubMode
import com.example.models.EditorTab
import com.example.models.InstalledAppInfo
import com.example.models.LogCategory
import com.example.models.LogEntry
import com.example.models.LogLevel
import com.example.models.ManifestValidationIssue
import com.example.models.OperationProgress
import com.example.models.ProjectFileNode
import com.example.models.ProjectMetadata
import com.example.models.SigningKeyInfo
import com.example.models.ToolsSubScreen
import com.example.models.UninstalledApkReport
import com.example.models.ZipExportMode
import com.example.models.ZipExportResult
import com.example.signing.ApkKeyManager
import com.example.storage.AppDatabase
import com.example.storage.FavoriteActivityEntity
import com.example.storage.ProjectRepository
import com.example.storage.RecentScanEntity
import com.example.storage.SettingsStore
import com.example.terminal.LogManager
import com.example.utils.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ApkStudioViewModel(application: Application) : AndroidViewModel(application) {
    private val context = application.applicationContext
    private val database = AppDatabase.getInstance(context)
    val repository = ProjectRepository(context, database)
    val settingsStore = SettingsStore(context)
    val logManager = LogManager()
    val keyManager = ApkKeyManager(context)
    val activityScanner = ActivityScanner(context)
    val zipExportEngine = ZipExportEngine(context, logManager)
    val apkExporter = ApkExporter(context, logManager)

    private val decompiler = DecompilationEngine(context, repository, logManager)
    private val rebuilder = ApkRebuilder(context, repository, keyManager, logManager)

    val projects: StateFlow<List<ProjectMetadata>> = repository.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val buildHistory: StateFlow<List<BuildRecord>> = repository.buildHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteActivities: StateFlow<List<FavoriteActivityEntity>> = database.activityMetaDao().observeFavorites()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentScans: StateFlow<List<RecentScanEntity>> = database.activityMetaDao().observeRecentScans()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<AppSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val logs: StateFlow<List<LogEntry>> = logManager.logs

    private val _currentTab = MutableStateFlow(AppTab.DASHBOARD)
    val currentTab: StateFlow<AppTab> = _currentTab.asStateFlow()

    private val _toolsSubScreen = MutableStateFlow(ToolsSubScreen.HUB)
    val toolsSubScreen: StateFlow<ToolsSubScreen> = _toolsSubScreen.asStateFlow()

    private val _editorSubMode = MutableStateFlow(EditorSubMode.CODE)
    val editorSubMode: StateFlow<EditorSubMode> = _editorSubMode.asStateFlow()

    private val _activeProject = MutableStateFlow<ProjectMetadata?>(null)
    val activeProject: StateFlow<ProjectMetadata?> = _activeProject.asStateFlow()

    private val _progress = MutableStateFlow(OperationProgress())
    val progress: StateFlow<OperationProgress> = _progress.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val _loadingApps = MutableStateFlow(false)
    val loadingApps: StateFlow<Boolean> = _loadingApps.asStateFlow()

    private val _openTabs = MutableStateFlow<List<EditorTab>>(emptyList())
    val openTabs: StateFlow<List<EditorTab>> = _openTabs.asStateFlow()

    private val _activeTabPath = MutableStateFlow<String?>(null)
    val activeTabPath: StateFlow<String?> = _activeTabPath.asStateFlow()

    private val _fileExplorerDir = MutableStateFlow("")
    val fileExplorerDir: StateFlow<String> = _fileExplorerDir.asStateFlow()

    private val _fileNodes = MutableStateFlow<List<ProjectFileNode>>(emptyList())
    val fileNodes: StateFlow<List<ProjectFileNode>> = _fileNodes.asStateFlow()

    private val _manifestXml = MutableStateFlow("")
    val manifestXml: StateFlow<String> = _manifestXml.asStateFlow()

    private val _manifestIssues = MutableStateFlow<List<ManifestValidationIssue>>(emptyList())
    val manifestIssues: StateFlow<List<ManifestValidationIssue>> = _manifestIssues.asStateFlow()

    private val _buildConfig = MutableStateFlow(BuildConfigOptions())
    val buildConfig: StateFlow<BuildConfigOptions> = _buildConfig.asStateFlow()

    private val _lastBuildRecord = MutableStateFlow<BuildRecord?>(null)
    val lastBuildRecord: StateFlow<BuildRecord?> = _lastBuildRecord.asStateFlow()

    private val _savedKeystores = MutableStateFlow<List<File>>(emptyList())
    val savedKeystores: StateFlow<List<File>> = _savedKeystores.asStateFlow()

    private val _debugKeyInfo = MutableStateFlow<SigningKeyInfo?>(null)
    val debugKeyInfo: StateFlow<SigningKeyInfo?> = _debugKeyInfo.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    // Enhanced ZIP Export state
    private val _zipExportDialogProject = MutableStateFlow<ProjectMetadata?>(null)
    val zipExportDialogProject: StateFlow<ProjectMetadata?> = _zipExportDialogProject.asStateFlow()

    private val _pendingZipRequest = MutableStateFlow<Triple<ProjectMetadata, ZipExportMode, Set<String>>?>(null)
    val pendingZipRequest: StateFlow<Triple<ProjectMetadata, ZipExportMode, Set<String>>?> = _pendingZipRequest.asStateFlow()

    private val _lastZipExportResult = MutableStateFlow<ZipExportResult?>(null)
    val lastZipExportResult: StateFlow<ZipExportResult?> = _lastZipExportResult.asStateFlow()

    private val _pendingExportBuild = MutableStateFlow<BuildRecord?>(null)
    val pendingExportBuild: StateFlow<BuildRecord?> = _pendingExportBuild.asStateFlow()

    // Activity Explorer & APK Exporter state
    private val _selectedAppForActivities = MutableStateFlow<InstalledAppInfo?>(null)
    val selectedAppForActivities: StateFlow<InstalledAppInfo?> = _selectedAppForActivities.asStateFlow()

    private val _scannedActivities = MutableStateFlow<List<DiscoveredActivityInfo>>(emptyList())
    val scannedActivities: StateFlow<List<DiscoveredActivityInfo>> = _scannedActivities.asStateFlow()

    private val _loadingActivities = MutableStateFlow(false)
    val loadingActivities: StateFlow<Boolean> = _loadingActivities.asStateFlow()

    private val _uninstalledReport = MutableStateFlow<UninstalledApkReport?>(null)
    val uninstalledReport: StateFlow<UninstalledApkReport?> = _uninstalledReport.asStateFlow()

    private val _pendingApkExportApp = MutableStateFlow<InstalledAppInfo?>(null)
    val pendingApkExportApp: StateFlow<InstalledAppInfo?> = _pendingApkExportApp.asStateFlow()

    private val _lastApkExportResult = MutableStateFlow<ApkExportResult?>(null)
    val lastApkExportResult: StateFlow<ApkExportResult?> = _lastApkExportResult.asStateFlow()

    private val _activitiesInitialTab = MutableStateFlow(0)
    val activitiesInitialTab: StateFlow<Int> = _activitiesInitialTab.asStateFlow()

    private val _appsInitialTab = MutableStateFlow(0)
    val appsInitialTab: StateFlow<Int> = _appsInitialTab.asStateFlow()

    private var autoSaveJob: Job? = null
    private var scanJob: Job? = null
    private var activeOpJob: Job? = null

    init {
        logManager.info(LogCategory.GENERAL, "APK Studio Pro engine initialized.")
        refreshInstalledApps(forceRefresh = false)
        refreshKeystores()
    }

    fun navigateTo(
        tab: AppTab,
        toolsSub: ToolsSubScreen = ToolsSubScreen.HUB,
        editorMode: EditorSubMode? = null,
        activitiesTab: Int? = null,
        appsTab: Int? = null
    ) {
        _currentTab.value = tab
        if (tab == AppTab.TOOLS) _toolsSubScreen.value = toolsSub
        if (editorMode != null) _editorSubMode.value = editorMode
        if (activitiesTab != null) _activitiesInitialTab.value = activitiesTab
        if (appsTab != null) _appsInitialTab.value = appsTab
    }

    fun cancelActiveOperation() {
        activeOpJob?.cancel()
        activeOpJob = null
        _progress.value = OperationProgress(active = false)
        logManager.warn(LogCategory.GENERAL, "Operation cancelled by user.")
    }

    fun setToolsSubScreen(sub: ToolsSubScreen) {
        _toolsSubScreen.value = sub
    }

    fun setEditorSubMode(mode: EditorSubMode) {
        _editorSubMode.value = mode
        if (mode == EditorSubMode.MANIFEST) loadManifestForActiveProject()
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun refreshInstalledApps(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            _loadingApps.value = true
            if (forceRefresh) activityScanner.clearCache()
            val list = withContext(Dispatchers.IO) {
                val base = FormatUtils.loadVisibleInstalledApps(context, forceRefresh)
                // Populate activity counts lazily on background dispatcher without blocking UI
                activityScanner.populateActivityCounts(base)
            }
            _installedApps.value = list
            _loadingApps.value = false
            logManager.debug(LogCategory.ACTIVITY, "Indexed ${list.size} visible app(s) with activity counts")
        }
    }

    fun lookupPackage(packageName: String): InstalledAppInfo? =
        FormatUtils.lookupPackageInfo(context, packageName)

    fun refreshKeystores() {
        viewModelScope.launch(Dispatchers.IO) {
            _savedKeystores.value = keyManager.listSavedKeystores()
            runCatching { keyManager.getOrCreateDebugSigner().second }.onSuccess {
                _debugKeyInfo.value = it
            }
        }
    }

    // ==================== ACTIVITY EXPLORER ====================

    fun scanActivitiesForApp(app: InstalledAppInfo, forceRefresh: Boolean = false) {
        scanJob?.cancel()
        _selectedAppForActivities.value = app
        _loadingActivities.value = true
        scanJob = viewModelScope.launch {
            val acts = activityScanner.getActivitiesForPackage(app.packageName, forceRefresh)
            _scannedActivities.value = acts
            _loadingActivities.value = false
            database.activityMetaDao().recordScan(
                RecentScanEntity(
                    packageName = app.packageName,
                    appName = app.appName,
                    activityCount = acts.size,
                    exportedCount = acts.count { it.isExported },
                    scannedAtMs = System.currentTimeMillis()
                )
            )
            logManager.info(
                LogCategory.ACTIVITY,
                "Scanned ${app.appName}: ${acts.size} activities (${acts.count { it.isExported }} exported)"
            )
        }
    }

    fun clearSelectedAppForActivities() {
        _selectedAppForActivities.value = null
        _scannedActivities.value = emptyList()
    }

    fun toggleFavoriteActivity(activity: DiscoveredActivityInfo) {
        viewModelScope.launch(Dispatchers.IO) {
            val exists = favoriteActivities.value.any { it.componentFull == activity.componentFull }
            if (exists) {
                database.activityMetaDao().removeFavorite(activity.componentFull)
                showMessage("Removed from favourites")
            } else {
                database.activityMetaDao().addFavorite(
                    FavoriteActivityEntity(
                        componentFull = activity.componentFull,
                        appName = activity.appName,
                        packageName = activity.packageName,
                        className = activity.className,
                        label = activity.label,
                        addedAtMs = System.currentTimeMillis()
                    )
                )
                showMessage("Added to favourites")
            }
        }
    }

    fun launchActivity(activity: DiscoveredActivityInfo) {
        activityScanner.launchActivity(activity)
            .onSuccess {
                logManager.success(LogCategory.ACTIVITY, it)
                showMessage(it)
            }
            .onFailure {
                logManager.warn(LogCategory.ACTIVITY, "Launch blocked: ${it.message}")
                showMessage(it.message ?: "Cannot launch activity")
            }
    }

    fun createActivityShortcut(activity: DiscoveredActivityInfo) {
        activityScanner.requestPinnedShortcut(activity)
            .onSuccess { showMessage(it) }
            .onFailure { showMessage(it.message ?: "Shortcut creation unavailable") }
    }

    fun inspectUninstalledApkUri(uri: Uri, name: String) {
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            _progress.value = OperationProgress(true, "Inspecting APK", "Decoding manifest without installing...", 0.4f, indeterminate = true)
            activityScanner.inspectUninstalledApkUri(uri, name)
                .onSuccess { report ->
                    _uninstalledReport.value = report
                    _currentTab.value = AppTab.ACTIVITIES
                    _activitiesInitialTab.value = 2
                    logManager.success(
                        LogCategory.ACTIVITY,
                        "Inspected uninstalled APK '${report.appName}': ${report.activities.size} activities, ${report.services.size} services, ${report.receivers.size} receivers"
                    )
                    showMessage("Found ${report.activities.size} activities in ${report.appName}")
                }
                .onFailure { showMessage("APK inspection failed: ${it.message}") }
            _progress.value = OperationProgress(active = false)
        }
    }

    fun inspectProjectApkActivities(project: ProjectMetadata) {
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            _progress.value = OperationProgress(true, "Inspecting ${project.name}", "Parsing manifest components...", 0.4f, indeterminate = true)
            activityScanner.inspectProjectApk(project)
                .onSuccess { report ->
                    _uninstalledReport.value = report
                    _currentTab.value = AppTab.ACTIVITIES
                    _activitiesInitialTab.value = 2
                    showMessage("Parsed ${report.activities.size} activities from ${project.name}")
                }
                .onFailure { showMessage(it.message ?: "Cannot inspect project APK") }
            _progress.value = OperationProgress(active = false)
        }
    }

    fun saveUninstalledReportToActiveProject() {
        val report = _uninstalledReport.value ?: return
        val project = _activeProject.value ?: run {
            showMessage("Open a project first to save the activity scan report.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { activityScanner.saveReportToProject(report, project) }
                .onSuccess { file ->
                    logManager.success(LogCategory.ACTIVITY, "Saved scan report to ${file.name}")
                    showMessage("Saved ${file.name} to project logs/")
                }
                .onFailure { showMessage("Save failed: ${it.message}") }
        }
    }

    fun locateActivityInActiveProject(activity: DiscoveredActivityInfo, preferSmali: Boolean) {
        val project = _activeProject.value ?: run {
            showMessage("Open or decompile '${activity.appName}' first to browse its source.")
            return
        }
        val relBase = activity.className.replace('.', '/')
        val smaliPath = "smali/$relBase.smali"
        val javaPath = "java/$relBase.java"
        val primary = File(project.projectDirPath, if (preferSmali) smaliPath else javaPath)
        val fallback = File(project.projectDirPath, if (preferSmali) javaPath else smaliPath)
        val target = when {
            primary.exists() -> primary to (if (preferSmali) smaliPath else javaPath)
            fallback.exists() -> fallback to (if (preferSmali) javaPath else smaliPath)
            else -> null
        }
        if (target != null) {
            openFileInEditor(
                ProjectFileNode(
                    name = target.first.name,
                    relativePath = target.second,
                    absolutePath = target.first.absolutePath,
                    isDirectory = false,
                    sizeBytes = target.first.length(),
                    kind = FormatUtils.detectFileKind(target.first.name)
                )
            )
            _currentTab.value = AppTab.EDITOR
            _editorSubMode.value = EditorSubMode.CODE
        } else {
            showMessage("Class file not found in current project (${project.name}). Decompile ${activity.appName} first.")
        }
    }

    // ==================== SYSTEM & SPLIT APK EXPORTER ====================

    fun prepareExportAppApkToFolder(app: InstalledAppInfo) {
        _pendingApkExportApp.value = app
    }

    fun exportAppApkToFolder(treeUri: Uri) {
        val app = _pendingApkExportApp.value ?: return
        _pendingApkExportApp.value = null
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            apkExporter.exportAppToFolder(app, treeUri) { _progress.value = it }
                .onSuccess { res ->
                    _lastApkExportResult.value = res
                    showMessage("Exported ${res.exportedFiles.size} APK file(s) to ${res.folderDisplayName}/")
                }
                .onFailure { showMessage("APK export failed: ${it.message}") }
        }
    }

    fun clearLastApkExportResult() {
        _lastApkExportResult.value = null
    }

    // ==================== FULL PROJECT ZIP EXPORT ====================

    fun openZipExportDialog(project: ProjectMetadata? = _activeProject.value) {
        if (project == null) {
            showMessage("Select or open a project first to export a ZIP.")
            return
        }
        _zipExportDialogProject.value = project
    }

    fun dismissZipExportDialog() {
        _zipExportDialogProject.value = null
    }

    fun requestZipExport(project: ProjectMetadata, mode: ZipExportMode, selectedPaths: Set<String>) {
        _zipExportDialogProject.value = null
        _pendingZipRequest.value = Triple(project, mode, selectedPaths)
    }

    fun executeZipExportToUri(destUri: Uri) {
        val req = _pendingZipRequest.value ?: return
        _pendingZipRequest.value = null
        val (project, mode, selectedPaths) = req
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            zipExportEngine.exportToUri(project, destUri, mode, selectedPaths) { _progress.value = it }
                .onSuccess { res ->
                    _lastZipExportResult.value = res
                    showMessage("Verified ZIP export: ${res.fileCount} files (${FormatUtils.formatBytes(res.totalBytes)})")
                }
                .onFailure { showMessage("ZIP export failed: ${it.message}") }
        }
    }

    fun clearLastZipExportResult() {
        _lastZipExportResult.value = null
    }

    fun openExportedZip(result: ZipExportResult) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse(result.outputUriString), "application/zip")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open ZIP archive").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { showMessage("No ZIP viewer app found: ${it.message}") }
    }

    fun shareExportedZip(result: ZipExportResult) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(result.outputUriString))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share project ZIP").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { showMessage("Unable to share ZIP: ${it.message}") }
    }

    // ==================== DECOMPILE & PROJECT WORKSPACE ====================

    fun decompileInstalledApp(app: InstalledAppInfo) {
        if (_progress.value.active) return
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            val result = decompiler.decompileInstalledApp(app) { _progress.value = it }
            result.onSuccess { meta ->
                openProject(meta, switchToEditor = true)
                showMessage("Decompiled ${meta.name} (${meta.classCount} classes)")
            }.onFailure { err ->
                showMessage("Decompilation failed: ${err.message}")
            }
        }
    }

    fun decompileApkUris(baseUri: Uri, splitUris: List<Uri>, name: String) {
        if (_progress.value.active) return
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            val result = decompiler.decompileFromUris(baseUri, splitUris, name) { _progress.value = it }
            result.onSuccess { meta ->
                openProject(meta, switchToEditor = true)
                showMessage("Imported & decompiled ${meta.name}")
            }.onFailure { err ->
                showMessage("Import failed: ${err.message}")
            }
        }
    }

    fun createBlankProject(name: String, packageName: String) {
        viewModelScope.launch {
            runCatching { repository.createBlankProject(name, packageName) }
                .onSuccess { meta ->
                    logManager.success(LogCategory.GENERAL, "Created blank project '${meta.name}' ($packageName)")
                    openProject(meta, switchToEditor = true)
                    showMessage("Created project ${meta.name}")
                }
                .onFailure { showMessage("Error creating project: ${it.message}") }
        }
    }

    fun openProject(project: ProjectMetadata, switchToEditor: Boolean = false) {
        _activeProject.value = project
        _fileExplorerDir.value = ""
        refreshExplorerFiles("")
        _openTabs.value = emptyList()
        _activeTabPath.value = null
        loadManifestForActiveProject()
        val manifestFile = File(project.projectDirPath, "manifest/AndroidManifest.xml")
        if (manifestFile.exists()) {
            openFileInEditor(
                ProjectFileNode(
                    name = "AndroidManifest.xml",
                    relativePath = "manifest/AndroidManifest.xml",
                    absolutePath = manifestFile.absolutePath,
                    isDirectory = false,
                    sizeBytes = manifestFile.length(),
                    kind = EditorFileKind.XML
                )
            )
        }
        val firstAbi = AbiTarget.entries.firstOrNull { it.abiDir != null && it.abiDir in project.availableAbis }
        _buildConfig.update { current ->
            val keep = current.abiTarget == AbiTarget.UNIVERSAL || current.abiTarget.abiDir in project.availableAbis
            current.copy(abiTarget = if (keep) current.abiTarget else (firstAbi ?: AbiTarget.UNIVERSAL))
        }
        if (switchToEditor) {
            _currentTab.value = AppTab.EDITOR
            _editorSubMode.value = EditorSubMode.CODE
        }
    }

    fun renameProject(project: ProjectMetadata, newName: String) {
        viewModelScope.launch {
            val updated = repository.renameProject(project, newName)
            if (_activeProject.value?.id == project.id) _activeProject.value = updated
            showMessage("Renamed to ${updated.name}")
        }
    }

    fun duplicateProject(project: ProjectMetadata) {
        viewModelScope.launch {
            val copy = repository.duplicateProject(project)
            showMessage("Duplicated as ${copy.name}")
        }
    }

    fun deleteProject(project: ProjectMetadata) {
        viewModelScope.launch {
            repository.deleteProject(project)
            if (_activeProject.value?.id == project.id) {
                _activeProject.value = null
                _openTabs.value = emptyList()
                _activeTabPath.value = null
                _fileNodes.value = emptyList()
            }
            showMessage("Deleted ${project.name}")
        }
    }

    fun importProjectZip(uri: Uri) {
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            _progress.value = OperationProgress(true, "Importing Project ZIP", "Extracting safely...", 0.3f, indeterminate = true)
            runCatching { repository.importProjectFromZip(uri) }
                .onSuccess { meta ->
                    logManager.success(LogCategory.GENERAL, "Imported project ZIP: ${meta.name}")
                    openProject(meta, switchToEditor = true)
                    showMessage("Imported project ${meta.name}")
                }
                .onFailure { showMessage("ZIP import failed: ${it.message}") }
            _progress.value = OperationProgress(active = false)
        }
    }

    fun refreshExplorerFiles(relDir: String = _fileExplorerDir.value) {
        val project = _activeProject.value ?: return
        _fileExplorerDir.value = relDir
        viewModelScope.launch(Dispatchers.IO) {
            val nodes = repository.listDirectoryChildren(project, relDir)
            _fileNodes.value = nodes
        }
    }

    fun navigateExplorerUp() {
        val current = _fileExplorerDir.value
        if (current.isEmpty()) return
        val parent = current.substringBeforeLast('/', "")
        refreshExplorerFiles(parent)
    }

    fun openFileInEditor(node: ProjectFileNode) {
        if (node.isDirectory) {
            refreshExplorerFiles(node.relativePath)
            return
        }
        val existing = _openTabs.value.find { it.relativePath == node.relativePath }
        if (existing != null) {
            _activeTabPath.value = existing.relativePath
            _editorSubMode.value = EditorSubMode.CODE
            return
        }
        if (node.kind == EditorFileKind.IMAGE) {
            _editorSubMode.value = EditorSubMode.RESOURCES
            return
        }
        if (node.kind == EditorFileKind.BINARY) {
            showMessage("${node.name} is a binary file (${FormatUtils.formatBytes(node.sizeBytes)}) and cannot be edited as text.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(node.absolutePath)
            if (!file.exists()) return@launch
            val text = if (file.length() > 384_000L) {
                file.inputStream().bufferedReader().use { r ->
                    val buf = CharArray(96_000)
                    val read = r.read(buf)
                    if (read > 0) String(buf, 0, read) + "\n\n/* ... truncated (file exceeds 384 KB) ... */" else ""
                }
            } else {
                file.readText()
            }
            val notice = when {
                node.relativePath.startsWith("java/") ->
                    "Inspection only: Java pseudo-source edits are NOT automatically compiled back into Smali."
                node.relativePath.startsWith("smali/") ->
                    "Smali is the authoritative bytecode format. On-device rebuild preserves original DEX unless reassembled externally."
                else -> null
            }
            val tab = EditorTab(
                relativePath = node.relativePath,
                absolutePath = node.absolutePath,
                displayName = node.name,
                kind = node.kind,
                content = text,
                originalContent = text,
                readOnlyNotice = notice
            )
            _openTabs.update { list -> (list + tab).takeLast(10) }
            _activeTabPath.value = tab.relativePath
            _editorSubMode.value = EditorSubMode.CODE
        }
    }

    fun selectEditorTab(relPath: String) {
        _activeTabPath.value = relPath
    }

    fun closeEditorTab(relPath: String) {
        _openTabs.update { list -> list.filterNot { it.relativePath == relPath } }
        if (_activeTabPath.value == relPath) {
            _activeTabPath.value = _openTabs.value.lastOrNull()?.relativePath
        }
    }

    fun updateActiveTabContent(newContent: String) {
        val path = _activeTabPath.value ?: return
        _openTabs.update { tabs ->
            tabs.map { t ->
                if (t.relativePath == path && t.content != newContent) {
                    val stack = (t.undoStack + t.content).takeLast(20)
                    t.copy(
                        content = newContent,
                        isDirty = newContent != t.originalContent,
                        undoStack = stack,
                        redoStack = emptyList()
                    )
                } else t
            }
        }
        if (settings.value.autoSave) {
            autoSaveJob?.cancel()
            autoSaveJob = viewModelScope.launch {
                delay(1200L)
                saveActiveTab(silent = true)
            }
        }
    }

    fun undoActiveTab() {
        val path = _activeTabPath.value ?: return
        _openTabs.update { tabs ->
            tabs.map { t ->
                if (t.relativePath == path && t.undoStack.isNotEmpty()) {
                    val prev = t.undoStack.last()
                    t.copy(
                        content = prev,
                        isDirty = prev != t.originalContent,
                        undoStack = t.undoStack.dropLast(1),
                        redoStack = (t.redoStack + t.content).takeLast(20)
                    )
                } else t
            }
        }
    }

    fun redoActiveTab() {
        val path = _activeTabPath.value ?: return
        _openTabs.update { tabs ->
            tabs.map { t ->
                if (t.relativePath == path && t.redoStack.isNotEmpty()) {
                    val next = t.redoStack.last()
                    t.copy(
                        content = next,
                        isDirty = next != t.originalContent,
                        undoStack = (t.undoStack + t.content).takeLast(20),
                        redoStack = t.redoStack.dropLast(1)
                    )
                } else t
            }
        }
    }

    fun saveActiveTab(silent: Boolean = false) {
        val path = _activeTabPath.value ?: return
        val tab = _openTabs.value.find { it.relativePath == path } ?: return
        val project = _activeProject.value
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val f = File(tab.absolutePath)
                f.parentFile?.mkdirs()
                f.writeText(tab.content)
                if (tab.relativePath == "manifest/AndroidManifest.xml") {
                    _manifestXml.value = tab.content
                    _manifestIssues.value = ManifestParser.validate(tab.content)
                }
                if (project != null) repository.incrementModification(project.id)
            }.onSuccess {
                _openTabs.update { list ->
                    list.map {
                        if (it.relativePath == path) it.copy(originalContent = tab.content, isDirty = false)
                        else it
                    }
                }
                if (!silent) {
                    logManager.success(LogCategory.GENERAL, "Saved ${tab.relativePath}")
                    showMessage("Saved ${tab.displayName}")
                }
            }.onFailure { err ->
                showMessage("Save failed: ${err.message}")
            }
        }
    }

    fun loadManifestForActiveProject() {
        val project = _activeProject.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(project.projectDirPath, "manifest/AndroidManifest.xml")
            if (file.exists()) {
                val xml = file.readText()
                _manifestXml.value = xml
                _manifestIssues.value = ManifestParser.validate(xml)
            }
        }
    }

    fun updateManifestXml(newXml: String) {
        _manifestXml.value = newXml
        _manifestIssues.value = ManifestParser.validate(newXml)
    }

    fun saveManifestXml() {
        val project = _activeProject.value ?: return
        val xml = _manifestXml.value
        viewModelScope.launch(Dispatchers.IO) {
            val file = File(project.projectDirPath, "manifest/AndroidManifest.xml")
            file.parentFile?.mkdirs()
            file.writeText(xml)
            val issues = ManifestParser.validate(xml)
            _manifestIssues.value = issues
            repository.incrementModification(project.id)
            val errors = issues.count { it.severity == LogLevel.ERROR }
            if (errors == 0) {
                logManager.success(LogCategory.MANIFEST, "Saved & validated AndroidManifest.xml")
                showMessage("Manifest saved (${issues.size} check(s))")
            } else {
                logManager.warn(LogCategory.MANIFEST, "Manifest saved with $errors validation error(s)")
                showMessage("Saved with $errors error(s) — check validation list")
            }
            _openTabs.update { list ->
                list.map {
                    if (it.relativePath == "manifest/AndroidManifest.xml") {
                        it.copy(content = xml, originalContent = xml, isDirty = false)
                    } else it
                }
            }
        }
    }

    fun updateBuildConfig(transform: (BuildConfigOptions) -> BuildConfigOptions) {
        _buildConfig.update(transform)
    }

    fun importCustomKeystore(uri: Uri, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { keyManager.importKeystoreFromUri(uri, name) }
                .onSuccess { file ->
                    _savedKeystores.value = keyManager.listSavedKeystores()
                    _buildConfig.update { it.copy(customKeystorePath = file.absolutePath) }
                    logManager.success(LogCategory.SIGN, "Imported keystore: ${file.name}")
                    showMessage("Imported keystore ${file.name}")
                }
                .onFailure { showMessage("Keystore import failed: ${it.message}") }
        }
    }

    fun rebuildActiveProject() {
        val project = _activeProject.value ?: run {
            showMessage("Open or decompile a project first.")
            return
        }
        if (_progress.value.active) return
        activeOpJob?.cancel()
        activeOpJob = viewModelScope.launch {
            val result = rebuilder.rebuild(project, _buildConfig.value) { _progress.value = it }
            result.onSuccess { record ->
                _lastBuildRecord.value = record
                refreshKeystores()
                showMessage("Build succeeded & verified (${record.verifySchemes})")
            }.onFailure { err ->
                showMessage("Build failed: ${err.message}")
            }
        }
    }

    fun prepareExportBuildApk(record: BuildRecord) {
        _pendingExportBuild.value = record
    }

    fun exportBuildApkToUri(destUri: Uri) {
        val record = _pendingExportBuild.value ?: return
        _pendingExportBuild.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val src = File(record.outputApkPath)
            if (!src.exists()) {
                showMessage("Built APK file no longer exists on disk.")
                return@launch
            }
            runCatching {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    src.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Cannot open destination URI")
            }.onSuccess {
                showMessage("Exported ${src.name}")
            }.onFailure {
                showMessage("Export failed: ${it.message}")
            }
        }
    }

    fun shareBuiltApk(record: BuildRecord) {
        val src = File(record.outputApkPath)
        if (!src.exists()) {
            showMessage("APK file not found.")
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", src)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Share rebuilt APK").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure {
            showMessage("Cannot share APK: ${it.message}")
        }
    }

    fun deleteBuildRecord(id: Long) {
        viewModelScope.launch { repository.deleteBuildRecord(id) }
    }

    fun clearBuildHistory() {
        viewModelScope.launch { repository.clearBuildHistory() }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch { settingsStore.update(transform) }
    }

    override fun onCleared() {
        super.onCleared()
        autoSaveJob?.cancel()
        scanJob?.cancel()
        activeOpJob?.cancel()
    }
}
