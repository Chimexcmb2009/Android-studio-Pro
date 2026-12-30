package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.models.AppTab
import com.example.models.BuildRecord
import com.example.models.LogLevel
import com.example.models.ProjectMetadata
import com.example.models.ToolsSubScreen
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.IdeCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils

private data class QuickAction(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
    val tag: String,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    projects: List<ProjectMetadata>,
    buildHistory: List<BuildRecord>,
    activeProject: ProjectMetadata?,
    onNavigate: (AppTab, ToolsSubScreen) -> Unit,
    onLaunchApkImport: () -> Unit,
    onLaunchProjectZipImport: () -> Unit,
    onCreateBlankProject: (String, String) -> Unit,
    onOpenProject: (ProjectMetadata) -> Unit,
    onRenameProject: (ProjectMetadata, String) -> Unit,
    onDuplicateProject: (ProjectMetadata) -> Unit,
    onDeleteProject: (ProjectMetadata) -> Unit,
    onExportProjectZip: (ProjectMetadata) -> Unit,
    modifier: Modifier = Modifier
) {
    val ide = LocalIdeColors.current
    var showNewDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectMetadata?>(null) }
    var deleteTarget by remember { mutableStateOf<ProjectMetadata?>(null) }

    val quickActions = listOf(
        QuickAction("New Decompile", "Pick APK or app", Icons.Rounded.RocketLaunch, MaterialTheme.colorScheme.primary, "qa_new_decompile") {
            onNavigate(AppTab.APPS, ToolsSubScreen.HUB)
        },
        QuickAction("Open Project", "Import ZIP", Icons.Outlined.FolderOpen, MaterialTheme.colorScheme.secondary, "qa_open_project", onLaunchProjectZipImport),
        QuickAction("Installed Apps", "Device browser", Icons.Outlined.Android, ide.success, "qa_installed_apps") {
            onNavigate(AppTab.APPS, ToolsSubScreen.HUB)
        },
        QuickAction("Import APK", "SAF / Split", Icons.Outlined.UploadFile, ide.info, "qa_import_apk", onLaunchApkImport),
        QuickAction("Project Editor", "Code & Smali", Icons.Outlined.Code, MaterialTheme.colorScheme.primary, "qa_project_editor") {
            onNavigate(AppTab.EDITOR, ToolsSubScreen.HUB)
        },
        QuickAction("Build APK", "Align & Sign", Icons.Outlined.Build, ide.warning, "qa_build_apk") {
            onNavigate(AppTab.BUILD, ToolsSubScreen.HUB)
        },
        QuickAction("Build History", "${buildHistory.size} records", Icons.Outlined.History, MaterialTheme.colorScheme.secondary, "qa_build_history") {
            onNavigate(AppTab.BUILD, ToolsSubScreen.HUB)
        },
        QuickAction("SDK Manager", "Tools & ABIs", Icons.Outlined.Memory, ide.info, "qa_sdk_manager") {
            onNavigate(AppTab.TOOLS, ToolsSubScreen.SDK_MANAGER)
        },
        QuickAction("Settings", "Theme & editor", Icons.Outlined.Settings, MaterialTheme.colorScheme.onSurfaceVariant, "qa_settings") {
            onNavigate(AppTab.TOOLS, ToolsSubScreen.SETTINGS)
        }
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Workstation Banner
        item {
            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_dashboard_hero_1798656522003)
            } else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0D1117))
            ) {
                AsyncImage(
                    model = R.drawable.img_dashboard_hero_1798656522003,
                    contentDescription = stringResource(R.string.content_desc_hero_banner),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xE80D1117),
                                    Color(0xAA0D1117),
                                    Color(0x330D1117)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill("WORKSTATION", Color(0xFF60A5FA), icon = Icons.Rounded.Layers)
                        StatusPill("v1/v2/v3 SIGN", Color(0xFFA78BFA))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFFE6EDF3)
                        )
                        Text(
                            text = "AXML • ARSC • Multidex Smali • ZipAlign • apksig",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9AA5B4)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onLaunchApkImport,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("hero_import_apk_button")
                        ) {
                            Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import APK", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { showNewDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0x66FFFFFF)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("hero_new_project_button")
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Color(0xFFE6EDF3), modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Blank", color = Color(0xFFE6EDF3), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Active Workspace Snapshot (if open)
        if (activeProject != null) {
            item {
                IdeCard(
                    onClick = { onNavigate(AppTab.EDITOR, ToolsSubScreen.HUB) },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                            Icon(Icons.Outlined.Code, null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Active: ${activeProject.name}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${activeProject.packageName} • v${activeProject.versionName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onNavigate(AppTab.EDITOR, ToolsSubScreen.HUB) },
                            modifier = Modifier.testTag("resume_active_project_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, "Resume project", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // 3x3 Workstation Grid
        item {
            SectionHeader(
                title = "Workstation",
                subtitle = "Core reverse-engineering, editing & build actions"
            )
        }
        items(quickActions.chunked(3)) { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { action ->
                    IdeCard(
                        onClick = action.onClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(action.tag)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(action.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(action.icon, null, tint = action.accent, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = action.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = action.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Recent Projects
        item {
            SectionHeader(
                title = "Recent Projects",
                subtitle = "${projects.size} workspace(s) in private storage",
                action = {
                    TextButton(
                        onClick = { onNavigate(AppTab.APPS, ToolsSubScreen.HUB) },
                        modifier = Modifier.testTag("dashboard_decompile_cta")
                    ) {
                        Text("+ Decompile")
                    }
                }
            )
        }
        if (projects.isEmpty()) {
            item {
                EmptyWorkspaceCard(
                    icon = Icons.Outlined.FileOpen,
                    title = "No decompiled projects yet",
                    description = "Import an APK via Storage Access Framework or select an installed app to decode its manifest, resources, DEX bytecode, and Smali.",
                    actionLabel = "Browse Installed Apps",
                    onAction = { onNavigate(AppTab.APPS, ToolsSubScreen.HUB) }
                )
            }
        } else {
            items(projects, key = { it.id }) { proj ->
                ProjectListCard(
                    project = proj,
                    onOpen = { onOpenProject(proj) },
                    onRename = { renameTarget = proj },
                    onDuplicate = { onDuplicateProject(proj) },
                    onExportZip = { onExportProjectZip(proj) },
                    onDelete = { deleteTarget = proj }
                )
            }
        }

        // Recent Built APKs
        if (buildHistory.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Recently Built APKs",
                    subtitle = "Latest signed & verified outputs"
                )
            }
            items(buildHistory.take(3), key = { it.id }) { rec ->
                IdeCard(onClick = { onNavigate(AppTab.BUILD, ToolsSubScreen.HUB) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (rec.verified) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (rec.verified) ide.success else ide.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${rec.projectName} (${rec.variant} • ${rec.abiTarget})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (rec.verified) {
                                    "Verified ${rec.verifySchemes} • ${FormatUtils.formatBytes(rec.outputSizeBytes)} • ${FormatUtils.formatDateTime(rec.timestampMs)}"
                                } else {
                                    "Failed: ${rec.errorSummary.take(60)}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Responsible use footer
        item {
            NoticeBanner(
                text = stringResource(R.string.responsible_use_notice),
                severity = LogLevel.INFO
            )
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showNewDialog) {
        var name by remember { mutableStateOf("") }
        var pkg by remember { mutableStateOf("com.example.myapp") }
        AlertDialog(
            onDismissRequest = { showNewDialog = false },
            title = { Text("Create Blank Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Project Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_project_name_input")
                    )
                    OutlinedTextField(
                        value = pkg,
                        onValueChange = { pkg = it },
                        label = { Text("Package Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_project_pkg_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank() && pkg.isNotBlank()) {
                            onCreateBlankProject(name, pkg)
                            showNewDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_create_project_button")
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Project") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(target, newName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Project?") },
            text = { Text("This permanently deletes '${target.name}' and all extracted files inside your private workspace.") },
            confirmButton = {
                Button(onClick = {
                    onDeleteProject(target)
                    deleteTarget = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProjectListCard(
    project: ProjectMetadata,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExportZip: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val ide = LocalIdeColors.current

    IdeCard(onClick = onOpen, modifier = Modifier.testTag("project_card_${project.slug}")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Android, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = project.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${project.packageName} • v${project.versionName} (${project.versionCode})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Outlined.MoreVert, "Project options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, null) },
                            onClick = { menuExpanded = false; onRename() }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                            onClick = { menuExpanded = false; onDuplicate() }
                        )
                        DropdownMenuItem(
                            text = { Text("Export ZIP") },
                            leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                            onClick = { menuExpanded = false; onExportZip() }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = ide.error) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = ide.error) },
                            onClick = { menuExpanded = false; onDelete() }
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill("API ${project.minSdk}–${project.targetSdk}", MaterialTheme.colorScheme.primary)
                StatusPill("${project.dexFileCount} DEX", MaterialTheme.colorScheme.secondary)
                StatusPill("${project.classCount} cls", ide.info)
                if (project.availableAbis.isNotEmpty()) {
                    StatusPill(project.availableAbis.first(), ide.success)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "APK: ${FormatUtils.formatBytes(project.originalApkSize)} • ${project.resourceCount} res",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = FormatUtils.formatDateTime(project.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
