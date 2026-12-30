package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.manifest.ManifestParser
import com.example.models.LogLevel
import com.example.models.ManifestValidationIssue
import com.example.ui.components.IdeCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalIdeColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManifestEditorScreen(
    manifestXml: String,
    validationIssues: List<ManifestValidationIssue>,
    onUpdateXml: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ide = LocalIdeColors.current
    var subTab by remember { mutableIntStateOf(0) }
    val model = remember(manifestXml) { ManifestParser.parse(manifestXml) }
    var newPermission by remember { mutableStateOf("android.permission.") }
    val errorCount = validationIssues.count { it.severity == LogLevel.ERROR }
    val warnCount = validationIssues.count { it.severity == LogLevel.WARN }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill("$errorCount err", if (errorCount > 0) ide.error else ide.success)
                StatusPill("$warnCount warn", if (warnCount > 0) ide.warning else ide.info)
                StatusPill("${model.components.size} comp", MaterialTheme.colorScheme.secondary)
            }
            Button(
                onClick = onSave,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("manifest_save_button")
            ) {
                Icon(Icons.Outlined.Save, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save")
            }
        }

        PrimaryTabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Structured") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("XML Source") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Validation (${validationIssues.size})") })
        }

        when (subTab) {
            0 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item {
                        IdeCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeader("Identity & Versioning")
                                OutlinedTextField(
                                    value = model.packageName,
                                    onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "manifest", "package", it)) },
                                    label = { Text("Package Name") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = model.versionName,
                                        onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "manifest", "android:versionName", it)) },
                                        label = { Text("Version Name") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = model.versionCode,
                                        onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "manifest", "android:versionCode", it)) },
                                        label = { Text("Version Code") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = model.minSdk,
                                        onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "uses-sdk", "android:minSdkVersion", it)) },
                                        label = { Text("minSdk") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = model.targetSdk,
                                        onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "uses-sdk", "android:targetSdkVersion", it)) },
                                        label = { Text("targetSdk") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        IdeCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeader("Application Attributes")
                                OutlinedTextField(
                                    value = model.appLabel,
                                    onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "application", "android:label", it)) },
                                    label = { Text("android:label") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = model.appIcon,
                                    onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "application", "android:icon", it)) },
                                    label = { Text("android:icon") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = model.appTheme,
                                    onValueChange = { onUpdateXml(ManifestParser.updateAttribute(manifestXml, "application", "android:theme", it)) },
                                    label = { Text("android:theme") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("android:debuggable", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = model.debuggable,
                                        onCheckedChange = {
                                            onUpdateXml(ManifestParser.updateAttribute(manifestXml, "application", "android:debuggable", it.toString()))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        IdeCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeader("Permissions (${model.permissions.size})")
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newPermission,
                                        onValueChange = { newPermission = it },
                                        label = { Text("Add permission") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        onUpdateXml(ManifestParser.addPermission(manifestXml, newPermission))
                                        newPermission = "android.permission."
                                    }) {
                                        Icon(Icons.Outlined.Add, "Add permission", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    model.permissions.forEach { perm ->
                                        InputChip(
                                            selected = false,
                                            onClick = { onUpdateXml(ManifestParser.removePermission(manifestXml, perm)) },
                                            label = {
                                                Text(
                                                    text = perm.substringAfterLast('.'),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            trailingIcon = { Icon(Icons.Outlined.Close, "Remove", modifier = Modifier.size(16.dp)) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SectionHeader("Components (${model.components.size})", subtitle = "Activities, services, receivers & providers")
                    }
                    items(model.components.take(40)) { comp ->
                        IdeCard {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatusPill(comp.type.uppercase().take(4), MaterialTheme.colorScheme.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = comp.name.substringAfterLast('.'),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${comp.name} • exported=${comp.exported}",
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
            }
            1 -> {
                BasicTextField(
                    value = manifestXml,
                    onValueChange = onUpdateXml,
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ide.editorBg)
                        .padding(12.dp)
                        .testTag("manifest_raw_xml_editor")
                )
            }
            2 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (validationIssues.isEmpty()) {
                        item {
                            NoticeBanner("No validation issues found.", LogLevel.SUCCESS)
                        }
                    } else {
                        items(validationIssues) { issue ->
                            val prefix = if (issue.line > 0) "Line ${issue.line}: " else ""
                            NoticeBanner("$prefix${issue.message}", issue.severity)
                        }
                    }
                    item {
                        NoticeBanner(
                            "Note: Modifying decoded AndroidManifest.xml updates the workspace project immediately. Recompiling binary AXML inside the APK requires desktop aapt2.",
                            LogLevel.INFO
                        )
                    }
                }
            }
        }
    }
}
