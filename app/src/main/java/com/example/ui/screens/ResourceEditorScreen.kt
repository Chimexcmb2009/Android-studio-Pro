package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.models.ImageResourceInfo
import com.example.models.ProjectMetadata
import com.example.models.ResourceEntry
import com.example.resources.ResourceHelper
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.IdeCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils
import java.io.File

@Composable
fun ResourceEditorScreen(
    project: ProjectMetadata,
    onShowMessage: (String) -> Unit,
    onOpenXmlInCodeEditor: (File) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ide = LocalIdeColors.current
    var subTab by remember { mutableIntStateOf(0) }
    var refreshKey by remember { mutableIntStateOf(0) }

    val images = remember(project.id, refreshKey) { ResourceHelper.listImages(project) }
    val layouts = remember(project.id, refreshKey) { ResourceHelper.listLayoutXmlFiles(project) }

    var selectedImage by remember { mutableStateOf<ImageResourceInfo?>(null) }
    var replaceTarget by remember { mutableStateOf<ImageResourceInfo?>(null) }
    var exportTarget by remember { mutableStateOf<ImageResourceInfo?>(null) }
    var renameTarget by remember { mutableStateOf<ImageResourceInfo?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val target = replaceTarget
        if (uri != null && target != null) {
            val ok = ResourceHelper.replaceImageFromUri(context, File(target.absolutePath), uri)
            if (ok) {
                refreshKey++
                selectedImage = null
                onShowMessage("Replaced ${target.name}")
            } else {
                onShowMessage("Could not replace image")
            }
        }
        replaceTarget = null
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/*")
    ) { uri: Uri? ->
        val target = exportTarget
        if (uri != null && target != null) {
            val ok = ResourceHelper.exportFileToUri(context, File(target.absolutePath), uri)
            onShowMessage(if (ok) "Exported ${target.name}" else "Export failed")
        }
        exportTarget = null
    }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Images (${images.size})") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Strings") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Colors") })
            Tab(selected = subTab == 3, onClick = { subTab = 3 }, text = { Text("Layouts") })
        }

        when (subTab) {
            0 -> {
                if (images.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        EmptyWorkspaceCard(
                            icon = Icons.Outlined.Image,
                            title = "No bitmap resources found",
                            description = "PNG, JPG, and WEBP drawables and mipmaps extracted from this APK appear here."
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(images, key = { it.absolutePath }) { img ->
                            IdeCard(onClick = { selectedImage = img }) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AsyncImage(
                                        model = File(img.absolutePath),
                                        contentDescription = img.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .padding(4.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(img.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(img.relativePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            StatusPill(img.extension, MaterialTheme.colorScheme.primary)
                                            if (img.widthPx > 0) StatusPill("${img.widthPx}×${img.heightPx}", ide.info)
                                            StatusPill(FormatUtils.formatBytes(img.sizeBytes), MaterialTheme.colorScheme.secondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> ValueXmlEditorTab(
                project = project,
                fileName = "strings.xml",
                tag = "string",
                isColor = false,
                onSaved = { onShowMessage("Saved strings.xml") }
            )
            2 -> ValueXmlEditorTab(
                project = project,
                fileName = "colors.xml",
                tag = "color",
                isColor = true,
                onSaved = { onShowMessage("Saved colors.xml") }
            )
            3 -> {
                var selectedLayout by remember { mutableStateOf<File?>(null) }
                if (layouts.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        EmptyWorkspaceCard(
                            icon = Icons.Outlined.Image,
                            title = "No layout XML files",
                            description = "Decoded layout and drawable XML files appear here with hierarchy preview."
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(layouts, key = { it.absolutePath }) { file ->
                            IdeCard(onClick = { selectedLayout = file }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(file.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${file.parentFile?.name}/${file.name} • ${FormatUtils.formatBytes(file.length())}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    TextButton(onClick = { onOpenXmlInCodeEditor(file) }) { Text("Edit XML") }
                                }
                            }
                        }
                    }
                }
                selectedLayout?.let { layoutFile ->
                    val tree = remember(layoutFile.absolutePath) {
                        ResourceHelper.extractLayoutPreviewTags(runCatching { layoutFile.readText() }.getOrDefault(""))
                    }
                    AlertDialog(
                        onDismissRequest = { selectedLayout = null },
                        title = { Text(layoutFile.name) },
                        text = {
                            LazyColumn(modifier = Modifier.height(300.dp)) {
                                items(tree) { (depth, label) ->
                                    Text(
                                        text = "${"  ".repeat(depth)}• $label",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = {
                                selectedLayout = null
                                onOpenXmlInCodeEditor(layoutFile)
                            }) { Text("Open Source") }
                        },
                        dismissButton = {
                            TextButton(onClick = { selectedLayout = null }) { Text("Close") }
                        }
                    )
                }
            }
        }
    }

    selectedImage?.let { img ->
        AlertDialog(
            onDismissRequest = { selectedImage = null },
            title = { Text(img.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AsyncImage(
                        model = File(img.absolutePath),
                        contentDescription = img.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(8.dp)
                    )
                    Text(
                        text = "${img.widthPx} × ${img.heightPx} px  •  ${FormatUtils.formatBytes(img.sizeBytes)}  •  ${img.extension}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            replaceTarget = img
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Outlined.SwapHoriz, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Replace")
                        }
                        OutlinedButton(onClick = {
                            exportTarget = img
                            exportLauncher.launch(img.name)
                        }) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            renameTarget = img
                            selectedImage = null
                        }) {
                            Icon(Icons.Outlined.DriveFileRenameOutline, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Rename")
                        }
                        TextButton(onClick = {
                            runCatching { File(img.absolutePath).delete() }
                            refreshKey++
                            selectedImage = null
                            onShowMessage("Deleted ${img.name}")
                        }) {
                            Icon(Icons.Outlined.DeleteOutline, null, tint = ide.error, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", color = ide.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedImage = null }) { Text("Close") }
            }
        )
    }

    renameTarget?.let { img ->
        var newName by remember(img.absolutePath) { mutableStateOf(img.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Resource") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val src = File(img.absolutePath)
                    val dst = File(src.parentFile, newName.trim())
                    if (newName.isNotBlank() && src.renameTo(dst)) {
                        refreshKey++
                        onShowMessage("Renamed to ${dst.name}")
                    }
                    renameTarget = null
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ValueXmlEditorTab(
    project: ProjectMetadata,
    fileName: String,
    tag: String,
    isColor: Boolean,
    onSaved: () -> Unit
) {
    val file = remember(project.id, fileName) { File(project.projectDirPath, "resources/res/values/$fileName") }
    var entries by remember(file.absolutePath) {
        mutableStateOf(ResourceHelper.parseValueXml(file, tag))
    }
    var filter by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = filter,
                onValueChange = { filter = it },
                placeholder = { Text("Filter $fileName...") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Outlined.Add, "Add entry", tint = MaterialTheme.colorScheme.primary)
            }
            Button(
                onClick = {
                    ResourceHelper.saveValueXml(file, tag, entries)
                    onSaved()
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save")
            }
        }

        val visible = entries.withIndex().filter {
            filter.isBlank() ||
                it.value.name.contains(filter, ignoreCase = true) ||
                it.value.value.contains(filter, ignoreCase = true)
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(visible, key = { "${it.index}_${it.value.name}" }) { (origIdx, item) ->
                IdeCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isColor) {
                            val parsed = runCatching { Color(android.graphics.Color.parseColor(item.value)) }
                                .getOrDefault(MaterialTheme.colorScheme.outline)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(parsed)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedTextField(
                                value = item.value,
                                onValueChange = { updatedVal ->
                                    entries = entries.toMutableList().apply {
                                        this[origIdx] = item.copy(value = updatedVal)
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        IconButton(onClick = {
                            entries = entries.toMutableList().apply { removeAt(origIdx) }
                        }) {
                            Icon(Icons.Outlined.DeleteOutline, "Delete entry")
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var value by remember { mutableStateOf(if (isColor) "#FF3B82F6" else "") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Add $tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        entries = entries + ResourceEntry(name.trim(), value, tag)
                    }
                    showAddDialog = false
                }) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }
}
