package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.models.ApkExportResult
import com.example.models.LogLevel
import com.example.models.ProjectMetadata
import com.example.models.ZipExportMode
import com.example.models.ZipExportResult
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils
import java.io.File

@Composable
fun ZipExportOptionsDialog(
    project: ProjectMetadata,
    onDismiss: () -> Unit,
    onConfirm: (ZipExportMode, Set<String>) -> Unit
) {
    var selectedMode by remember { mutableStateOf(ZipExportMode.COMPLETE_NO_BUILD) }
    val topEntries = remember(project.projectDirPath) {
        File(project.projectDirPath).listFiles().orEmpty()
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .map { it.name }
    }
    var selectedPaths by remember { mutableStateOf(setOf("manifest", "resources", "smali", "project.json").intersect(topEntries.toSet())) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Archive, null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Export Project ZIP") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Text(
                        text = "${project.name} • Choose what to package:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                items(ZipExportMode.entries) { mode ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedMode = mode }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedMode == mode, onClick = { selectedMode = mode })
                        Spacer(Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mode.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                mode.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (selectedMode == ZipExportMode.SELECTED_FILES && topEntries.isNotEmpty()) {
                    item {
                        Text(
                            "Select project folders/files:",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )
                    }
                    items(topEntries) { entry ->
                        val checked = entry in selectedPaths
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPaths = if (checked) selectedPaths - entry else selectedPaths + entry
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { c ->
                                    selectedPaths = if (c) selectedPaths + entry else selectedPaths - entry
                                }
                            )
                            Text(entry, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMode, selectedPaths) },
                enabled = selectedMode != ZipExportMode.SELECTED_FILES || selectedPaths.isNotEmpty(),
                modifier = Modifier.testTag("confirm_zip_export_button")
            ) {
                Text("Choose Destination")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ZipExportResultDialog(
    result: ZipExportResult,
    onOpenZip: () -> Unit,
    onShareZip: () -> Unit,
    onExportAnother: () -> Unit,
    onDismiss: () -> Unit
) {
    val ide = LocalIdeColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CheckCircle, null, tint = ide.success, modifier = Modifier.size(32.dp)) },
        title = { Text("ZIP Export Verified") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(result.fileName, style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill("${result.fileCount} files", MaterialTheme.colorScheme.primary)
                    StatusPill(FormatUtils.formatBytes(result.totalBytes), ide.info)
                    if (result.duplicateCount > 0) {
                        StatusPill("${result.duplicateCount} renamed", ide.warning)
                    }
                }
                Text(
                    "Mode: ${result.modeLabel}\nIntegrity check passed (central directory verified).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onOpenZip, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.FolderOpen, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Open")
                    }
                    OutlinedButton(onClick = onShareZip, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                OutlinedButton(onClick = onExportAnother, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Another Copy")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
fun ApkExportResultDialog(
    result: ApkExportResult,
    onDismiss: () -> Unit
) {
    val ide = LocalIdeColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.CheckCircle, null, tint = ide.success, modifier = Modifier.size(32.dp)) },
        title = { Text("APK Export Complete") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${result.appName} (v${result.versionName})", style = MaterialTheme.typography.titleSmall)
                Text(result.packageName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusPill("${result.exportedFiles.size} file(s)", MaterialTheme.colorScheme.primary)
                    StatusPill(FormatUtils.formatBytes(result.totalBytes), ide.info)
                    if (result.isSplitApp) StatusPill("Split Set", ide.warning)
                }
                Text("Folder: ${result.folderDisplayName}/", style = MaterialTheme.typography.labelSmall)
                result.exportedFiles.forEach { name ->
                    Text("• $name", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                NoticeBanner(result.message, if (result.isSplitApp) LogLevel.WARN else LogLevel.INFO)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        }
    )
}
