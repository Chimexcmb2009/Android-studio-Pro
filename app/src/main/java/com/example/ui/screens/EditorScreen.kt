package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FindReplace
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.editors.SyntaxHighlighter
import com.example.models.AppSettings
import com.example.models.EditorFileKind
import com.example.models.EditorSubMode
import com.example.models.EditorTab
import com.example.models.LogEntry
import com.example.models.LogLevel
import com.example.models.ManifestValidationIssue
import com.example.models.ProjectFileNode
import com.example.models.ProjectMetadata
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.LogEntryRow
import com.example.ui.components.NoticeBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils
import java.io.File

@Composable
fun EditorScreen(
    activeProject: ProjectMetadata?,
    subMode: EditorSubMode,
    openTabs: List<EditorTab>,
    activeTabPath: String?,
    explorerDir: String,
    explorerNodes: List<ProjectFileNode>,
    manifestXml: String,
    manifestIssues: List<ManifestValidationIssue>,
    logs: List<LogEntry>,
    settings: AppSettings,
    onSelectSubMode: (EditorSubMode) -> Unit,
    onNavigateToApps: () -> Unit,
    onOpenNode: (ProjectFileNode) -> Unit,
    onNavigateExplorerUp: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onUpdateTabContent: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveTab: () -> Unit,
    onUpdateManifestXml: (String) -> Unit,
    onSaveManifest: () -> Unit,
    onToggleWrap: () -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onExportZip: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (activeProject == null) {
        Box(modifier = modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            EmptyWorkspaceCard(
                icon = Icons.Outlined.Code,
                title = "No active project",
                description = "Select or decompile an APK first to browse files, edit Smali/Java/XML, and customize resources.",
                actionLabel = "Select Application",
                onAction = onNavigateToApps
            )
        }
        return
    }

    val modeIndex = when (subMode) {
        EditorSubMode.CODE -> 0
        EditorSubMode.RESOURCES -> 1
        EditorSubMode.MANIFEST -> 2
    }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = modeIndex) {
            Tab(
                selected = modeIndex == 0,
                onClick = { onSelectSubMode(EditorSubMode.CODE) },
                text = { Text("Code") },
                modifier = Modifier.testTag("editor_mode_code")
            )
            Tab(
                selected = modeIndex == 1,
                onClick = { onSelectSubMode(EditorSubMode.RESOURCES) },
                text = { Text("Resources") },
                modifier = Modifier.testTag("editor_mode_resources")
            )
            Tab(
                selected = modeIndex == 2,
                onClick = { onSelectSubMode(EditorSubMode.MANIFEST) },
                text = { Text("Manifest") },
                modifier = Modifier.testTag("editor_mode_manifest")
            )
        }

        when (subMode) {
            EditorSubMode.CODE -> CodeIdePanel(
                activeProject = activeProject,
                openTabs = openTabs,
                activeTab = openTabs.find { it.relativePath == activeTabPath },
                explorerDir = explorerDir,
                explorerNodes = explorerNodes,
                logs = logs,
                settings = settings,
                onOpenNode = onOpenNode,
                onNavigateExplorerUp = onNavigateExplorerUp,
                onSelectTab = onSelectTab,
                onCloseTab = onCloseTab,
                onUpdateTabContent = onUpdateTabContent,
                onUndo = onUndo,
                onRedo = onRedo,
                onSaveTab = onSaveTab,
                onToggleWrap = onToggleWrap,
                onChangeFontSize = onChangeFontSize,
                onExportZip = onExportZip,
                onShowMessage = onShowMessage
            )
            EditorSubMode.RESOURCES -> ResourceEditorScreen(
                project = activeProject,
                onShowMessage = onShowMessage,
                onOpenXmlInCodeEditor = { file ->
                    val rootCanon = File(activeProject.projectDirPath).canonicalPath
                    val rel = file.canonicalPath.removePrefix(rootCanon).trimStart(File.separatorChar).replace(File.separatorChar, '/')
                    onOpenNode(
                        ProjectFileNode(
                            name = file.name,
                            relativePath = rel,
                            absolutePath = file.absolutePath,
                            isDirectory = false,
                            sizeBytes = file.length(),
                            kind = EditorFileKind.XML
                        )
                    )
                }
            )
            EditorSubMode.MANIFEST -> ManifestEditorScreen(
                manifestXml = manifestXml,
                validationIssues = manifestIssues,
                onUpdateXml = onUpdateManifestXml,
                onSave = onSaveManifest
            )
        }
    }
}

@Composable
private fun CodeIdePanel(
    activeProject: ProjectMetadata,
    openTabs: List<EditorTab>,
    activeTab: EditorTab?,
    explorerDir: String,
    explorerNodes: List<ProjectFileNode>,
    logs: List<LogEntry>,
    settings: AppSettings,
    onOpenNode: (ProjectFileNode) -> Unit,
    onNavigateExplorerUp: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onUpdateTabContent: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSaveTab: () -> Unit,
    onToggleWrap: () -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onExportZip: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val ide = LocalIdeColors.current
    var showExplorer by remember { mutableStateOf(false) }
    var showBottomLogs by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var showDiffDialog by remember { mutableStateOf(false) }
    var showGoToLine by remember { mutableStateOf(false) }
    var highlightedLine by remember { mutableIntStateOf(-1) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            // Side File Explorer on tablets/wide screens
            if (isWide) {
                FileExplorerPane(
                    projectName = activeProject.name,
                    explorerDir = explorerDir,
                    nodes = explorerNodes,
                    onOpenNode = onOpenNode,
                    onUp = onNavigateExplorerUp,
                    modifier = Modifier.width(230.dp).fillMaxHeight()
                )
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Top IDE Toolbar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isWide) {
                            IconButton(
                                onClick = { showExplorer = !showExplorer },
                                modifier = Modifier.testTag("editor_toggle_explorer")
                            ) {
                                Icon(
                                    imageVector = if (showExplorer) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                                    contentDescription = "File Explorer",
                                    tint = if (showExplorer) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(onClick = onSaveTab, enabled = activeTab != null, modifier = Modifier.testTag("editor_save_button")) {
                            Icon(Icons.Outlined.Save, "Save", tint = if (activeTab?.isDirty == true) ide.warning else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onUndo, enabled = activeTab?.undoStack?.isNotEmpty() == true) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, "Undo")
                        }
                        IconButton(onClick = onRedo, enabled = activeTab?.redoStack?.isNotEmpty() == true) {
                            Icon(Icons.AutoMirrored.Outlined.Redo, "Redo")
                        }
                        IconButton(onClick = { showSearchBar = !showSearchBar }, modifier = Modifier.testTag("editor_search_toggle")) {
                            Icon(Icons.Outlined.Search, "Find & Replace", tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showGoToLine = true }, enabled = activeTab != null) {
                            Icon(Icons.Outlined.FormatSize, "Go to line / font")
                        }
                        IconButton(onClick = onToggleWrap) {
                            Icon(
                                Icons.AutoMirrored.Outlined.WrapText,
                                "Toggle word wrap",
                                tint = if (settings.wordWrap) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showDiffDialog = true }, enabled = activeTab?.isDirty == true) {
                            Icon(Icons.Outlined.CompareArrows, "Compare with saved")
                        }
                        IconButton(onClick = { showBottomLogs = !showBottomLogs }, modifier = Modifier.testTag("editor_toggle_logs")) {
                            Icon(Icons.Outlined.Terminal, "Build logs", tint = if (showBottomLogs) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = onExportZip, modifier = Modifier.testTag("editor_export_zip_button")) {
                            Icon(Icons.Outlined.Archive, "Export Project ZIP", tint = MaterialTheme.colorScheme.secondary)
                        }
                    }
                }

                // Expandable mobile explorer drawer
                AnimatedVisibility(visible = !isWide && showExplorer) {
                    FileExplorerPane(
                        projectName = activeProject.name,
                        explorerDir = explorerDir,
                        nodes = explorerNodes,
                        onOpenNode = { node ->
                            onOpenNode(node)
                            if (!node.isDirectory) showExplorer = false
                        },
                        onUp = onNavigateExplorerUp,
                        modifier = Modifier.fillMaxWidth().height(230.dp)
                    )
                }

                // Search & Replace Bar
                AnimatedVisibility(visible = showSearchBar && activeTab != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Find...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = replaceQuery,
                                    onValueChange = { replaceQuery = it },
                                    placeholder = { Text("Replace...") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = {
                                    if (activeTab != null && searchQuery.isNotEmpty()) {
                                        val updated = activeTab.content.replace(searchQuery, replaceQuery, ignoreCase = false)
                                        onUpdateTabContent(updated)
                                        onShowMessage("Replaced all occurrences of '$searchQuery'")
                                    }
                                }) {
                                    Icon(Icons.Outlined.FindReplace, "Replace all")
                                }
                            }
                        }
                    }
                }

                // Open Tabs Bar
                if (openTabs.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(openTabs, key = { it.relativePath }) { tab ->
                            val isSelected = tab.relativePath == activeTab?.relativePath
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent,
                                border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
                                modifier = Modifier.clickable { onSelectTab(tab.relativePath) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (tab.isDirty) {
                                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ide.warning))
                                    }
                                    Text(
                                        text = tab.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    IconButton(
                                        onClick = { onCloseTab(tab.relativePath) },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.Outlined.Close, "Close tab", modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

                // Active Editor Body
                if (activeTab == null) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        EmptyWorkspaceCard(
                            icon = Icons.Outlined.Description,
                            title = "Open a file to inspect or edit",
                            description = "Tap the folder button to explore java/, smali/, resources/, assets/, lib/, and manifest/.",
                            actionLabel = "Open File Explorer",
                            onAction = { showExplorer = true }
                        )
                    }
                } else {
                    if (activeTab.readOnlyNotice != null) {
                        NoticeBanner(
                            text = activeTab.readOnlyNotice,
                            severity = LogLevel.WARN,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    val vScroll = rememberScrollState()
                    val hScroll = rememberScrollState()
                    val lineCount = remember(activeTab.content) { activeTab.content.count { it == '\n' } + 1 }
                    val gutterText = remember(lineCount) { (1..lineCount).joinToString("\n") }
                    val highlightTransform = remember(activeTab.kind, ide, searchQuery) {
                        VisualTransformation { text ->
                            TransformedText(
                                SyntaxHighlighter.highlight(text.text, activeTab.kind, ide, searchQuery),
                                OffsetMapping.Identity
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(ide.editorBg)
                            .verticalScroll(vScroll)
                    ) {
                        if (settings.showLineNumbers) {
                            Text(
                                text = gutterText,
                                style = TextStyle(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = settings.editorFontSizeSp.sp,
                                    lineHeight = (settings.editorFontSizeSp + 6).sp,
                                    color = if (highlightedLine > 0) ide.warning else ide.gutterText,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End
                                ),
                                modifier = Modifier
                                    .background(ide.gutterBg)
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                            )
                            Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                        }
                        BasicTextField(
                            value = activeTab.content,
                            onValueChange = onUpdateTabContent,
                            textStyle = TextStyle(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = settings.editorFontSizeSp.sp,
                                lineHeight = (settings.editorFontSizeSp + 6).sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            visualTransformation = highlightTransform,
                            modifier = Modifier
                                .weight(1f)
                                .then(if (!settings.wordWrap) Modifier.horizontalScroll(hScroll) else Modifier)
                                .padding(10.dp)
                                .testTag("code_editor_textfield")
                        )
                    }

                    // Status bar
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${activeTab.kind.name} • $lineCount lines • ${activeTab.content.length} chars",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${settings.editorFontSizeSp}sp • ${if (activeTab.isDirty) "Modified" else "Saved"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeTab.isDirty) ide.warning else ide.success
                            )
                        }
                    }
                }

                // Bottom Collapsible Logs Panel
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showBottomLogs = !showBottomLogs }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.Terminal, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Build Output & Logs (${logs.size})", style = MaterialTheme.typography.labelSmall)
                            }
                            Icon(
                                if (showBottomLogs) Icons.Outlined.ExpandMore else Icons.Outlined.ExpandLess,
                                contentDescription = "Toggle logs"
                            )
                        }
                        AnimatedVisibility(visible = showBottomLogs) {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(150.dp)
                                    .background(ide.editorBg)
                            ) {
                                items(logs.takeLast(60).reversed(), key = { it.id }) { entry ->
                                    LogEntryRow(entry)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGoToLine && activeTab != null) {
        var lineInput by remember { mutableStateOf("1") }
        AlertDialog(
            onDismissRequest = { showGoToLine = false },
            title = { Text("Go to Line & Font Size") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = lineInput,
                        onValueChange = { lineInput = it.filter(Char::isDigit) },
                        label = { Text("Highlight Line #") },
                        singleLine = true
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Editor Font: ${settings.editorFontSizeSp}sp")
                        Row {
                            TextButton(onClick = { onChangeFontSize((settings.editorFontSizeSp - 1).coerceAtLeast(10)) }) { Text("A-") }
                            TextButton(onClick = { onChangeFontSize((settings.editorFontSizeSp + 1).coerceAtMost(22)) }) { Text("A+") }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    highlightedLine = lineInput.toIntOrNull() ?: -1
                    showGoToLine = false
                }) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showGoToLine = false }) { Text("Close") } }
        )
    }

    if (showDiffDialog && activeTab != null) {
        val diffLines = remember(activeTab.originalContent, activeTab.content) {
            SyntaxHighlighter.computeSimpleDiffLines(activeTab.originalContent, activeTab.content)
        }
        AlertDialog(
            onDismissRequest = { showDiffDialog = false },
            title = { Text("Compare with Saved: ${activeTab.displayName}") },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .height(300.dp)
                        .fillMaxWidth()
                        .background(ide.editorBg)
                        .padding(6.dp)
                ) {
                    items(diffLines) { (prefix, line) ->
                        val color = when (prefix) {
                            '+' -> ide.success
                            '-' -> ide.error
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Text(
                            text = "$prefix $line",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = color,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDiffDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun FileExplorerPane(
    projectName: String,
    explorerDir: String,
    nodes: List<ProjectFileNode>,
    onOpenNode: (ProjectFileNode) -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (explorerDir.isNotEmpty()) {
                    IconButton(onClick = onUp) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Parent folder", modifier = Modifier.size(18.dp))
                    }
                }
                Text(
                    text = explorerDir.ifBlank { projectName },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp).weight(1f)
                )
            }
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(nodes, key = { it.absolutePath }) { node ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenNode(node) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = when {
                                node.isDirectory -> Icons.Outlined.Folder
                                node.kind == EditorFileKind.IMAGE -> Icons.Outlined.Image
                                else -> Icons.Outlined.Description
                            },
                            contentDescription = null,
                            tint = if (node.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = node.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!node.isDirectory) {
                            Text(
                                text = FormatUtils.formatBytes(node.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
