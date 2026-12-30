package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.models.AbiTarget
import com.example.models.BuildConfigOptions
import com.example.models.BuildRecord
import com.example.models.BuildVariant
import com.example.models.LogLevel
import com.example.models.ProjectMetadata
import com.example.models.SigningKeyInfo
import com.example.models.SigningMode
import com.example.ui.components.EmptyWorkspaceCard
import com.example.ui.components.IdeCard
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuildScreen(
    activeProject: ProjectMetadata?,
    buildConfig: BuildConfigOptions,
    buildHistory: List<BuildRecord>,
    lastBuildRecord: BuildRecord?,
    debugKeyInfo: SigningKeyInfo?,
    savedKeystores: List<File>,
    isBusy: Boolean,
    onUpdateConfig: ((BuildConfigOptions) -> BuildConfigOptions) -> Unit,
    onRebuild: () -> Unit,
    onPickKeystore: () -> Unit,
    onExportApk: (BuildRecord) -> Unit,
    onShareApk: (BuildRecord) -> Unit,
    onDeleteBuildRecord: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onNavigateToApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ide = LocalIdeColors.current
    var subTab by remember { mutableIntStateOf(0) }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Build & Sign") }, modifier = Modifier.testTag("build_tab_config"))
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("History (${buildHistory.size})") }, modifier = Modifier.testTag("build_tab_history"))
        }

        if (subTab == 0) {
            if (activeProject == null) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyWorkspaceCard(
                        icon = Icons.Outlined.Build,
                        title = "No project selected",
                        description = "Decompile or open a project to configure architecture targets, signing keys, and generate a verified signed APK.",
                        actionLabel = "Select Application",
                        onAction = onNavigateToApps
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Active project summary
                    item {
                        IdeCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(activeProject.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${activeProject.packageName} • v${activeProject.versionName} (${activeProject.versionCode})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    StatusPill("API ${activeProject.minSdk}–${activeProject.targetSdk}", MaterialTheme.colorScheme.primary)
                                    StatusPill(
                                        if (activeProject.availableAbis.isEmpty()) "Pure DEX" else activeProject.availableAbis.joinToString("/"),
                                        ide.success
                                    )
                                }
                            }
                        }
                    }

                    // Variant & Architecture
                    item {
                        IdeCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader("Build Variant & Architecture")
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BuildVariant.entries.forEach { variant ->
                                        FilterChip(
                                            selected = buildConfig.variant == variant,
                                            onClick = { onUpdateConfig { it.copy(variant = variant) } },
                                            label = { Text(variant.label) }
                                        )
                                    }
                                }
                                Text("Target ABI (verified against actual .so libraries)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AbiTarget.entries.forEach { target ->
                                        val supported = target.abiDir == null ||
                                            activeProject.availableAbis.isEmpty() ||
                                            target.abiDir in activeProject.availableAbis
                                        FilterChip(
                                            selected = buildConfig.abiTarget == target,
                                            onClick = { onUpdateConfig { it.copy(abiTarget = target) } },
                                            enabled = supported,
                                            label = { Text(if (supported) target.label else "${target.label} (N/A)") }
                                        )
                                    }
                                }
                                if (activeProject.availableAbis.isEmpty()) {
                                    NoticeBanner(
                                        "This APK contains no native .so libraries — it is pure DEX bytecode and compatible across ABIs.",
                                        LogLevel.INFO
                                    )
                                }
                            }
                        }
                    }

                    // SDK Configuration
                    item {
                        IdeCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader("Android SDK Metadata")
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OutlinedTextField(
                                        value = buildConfig.compileSdk.toString(),
                                        onValueChange = { v -> v.toIntOrNull()?.let { n -> onUpdateConfig { it.copy(compileSdk = n) } } },
                                        label = { Text("compileSdk") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = buildConfig.buildToolsVersion,
                                        onValueChange = { v -> onUpdateConfig { it.copy(buildToolsVersion = v) } },
                                        label = { Text("Build Tools") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                NoticeBanner(stringResource(R.string.sdk_limitation_notice), LogLevel.INFO)
                            }
                        }
                    }

                    // Signing & Alignment
                    item {
                        IdeCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader("Signing & ZipAlign (Official apksig)")
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SigningMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = buildConfig.signingMode == mode,
                                            onClick = { onUpdateConfig { it.copy(signingMode = mode) } },
                                            label = { Text(mode.label) }
                                        )
                                    }
                                }
                                when (buildConfig.signingMode) {
                                    SigningMode.GENERATED_DEBUG -> {
                                        debugKeyInfo?.let { info ->
                                            Text(
                                                "Subject: ${info.subject}\nSHA-256: ${info.sha256Fingerprint.take(47)}…",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    SigningMode.GENERATED_RELEASE -> {
                                        OutlinedTextField(
                                            value = buildConfig.newKeyCn,
                                            onValueChange = { v -> onUpdateConfig { it.copy(newKeyCn = v) } },
                                            label = { Text("Certificate Common Name (CN)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = buildConfig.newKeyAlias,
                                                onValueChange = { v -> onUpdateConfig { it.copy(newKeyAlias = v) } },
                                                label = { Text("Key Alias") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = buildConfig.newKeyPassword,
                                                onValueChange = { v -> onUpdateConfig { it.copy(newKeyPassword = v) } },
                                                label = { Text("Password (6+ chars)") },
                                                singleLine = true,
                                                visualTransformation = PasswordVisualTransformation(),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                    SigningMode.IMPORTED_KEY -> {
                                        OutlinedButton(onClick = onPickKeystore, modifier = Modifier.fillMaxWidth()) {
                                            Icon(Icons.Outlined.UploadFile, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(buildConfig.customKeystorePath?.let { File(it).name } ?: "Import .p12 / .jks Keystore")
                                        }
                                        if (savedKeystores.isNotEmpty() && buildConfig.customKeystorePath == null) {
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                savedKeystores.take(4).forEach { f ->
                                                    FilterChip(
                                                        selected = false,
                                                        onClick = { onUpdateConfig { it.copy(customKeystorePath = f.absolutePath) } },
                                                        label = { Text(f.name) }
                                                    )
                                                }
                                            }
                                        }
                                        OutlinedTextField(
                                            value = buildConfig.customKeystorePassword,
                                            onValueChange = { v -> onUpdateConfig { it.copy(customKeystorePassword = v) } },
                                            label = { Text("Store Password") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = buildConfig.customKeyAlias,
                                                onValueChange = { v -> onUpdateConfig { it.copy(customKeyAlias = v) } },
                                                label = { Text("Alias (optional)") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = buildConfig.customKeyPassword,
                                                onValueChange = { v -> onUpdateConfig { it.copy(customKeyPassword = v) } },
                                                label = { Text("Key Password") },
                                                singleLine = true,
                                                visualTransformation = PasswordVisualTransformation(),
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = buildConfig.enableZipAlign, onCheckedChange = { c -> onUpdateConfig { it.copy(enableZipAlign = c) } })
                                    Text("ZipAlign", style = MaterialTheme.typography.bodySmall)
                                    Checkbox(checked = buildConfig.enableV1Signing, onCheckedChange = { c -> onUpdateConfig { it.copy(enableV1Signing = c) } })
                                    Text("v1", style = MaterialTheme.typography.bodySmall)
                                    Checkbox(checked = buildConfig.enableV2Signing, onCheckedChange = { c -> onUpdateConfig { it.copy(enableV2Signing = c) } })
                                    Text("v2", style = MaterialTheme.typography.bodySmall)
                                    Checkbox(checked = buildConfig.enableV3Signing, onCheckedChange = { c -> onUpdateConfig { it.copy(enableV3Signing = c) } })
                                    Text("v3", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    // Signature Notice
                    item {
                        NoticeBanner(stringResource(R.string.signature_notice), LogLevel.WARN)
                    }

                    // Build CTA
                    item {
                        Button(
                            onClick = onRebuild,
                            enabled = !isBusy,
                            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("start_rebuild_apk_button")
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isBusy) "Building..." else "Rebuild, Align & Sign APK", style = MaterialTheme.typography.titleSmall)
                        }
                    }

                    // Last Build Output Result
                    lastBuildRecord?.let { rec ->
                        item {
                            BuildRecordCard(
                                record = rec,
                                onExport = { onExportApk(rec) },
                                onShare = { onShareApk(rec) },
                                onDelete = null
                            )
                        }
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (buildHistory.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Build Log Archive", style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = onClearHistory) { Text("Clear All") }
                        }
                    }
                    items(buildHistory, key = { it.id }) { rec ->
                        BuildRecordCard(
                            record = rec,
                            onExport = { onExportApk(rec) },
                            onShare = { onShareApk(rec) },
                            onDelete = { onDeleteBuildRecord(rec.id) }
                        )
                    }
                } else {
                    item {
                        EmptyWorkspaceCard(
                            icon = Icons.Outlined.Key,
                            title = "No build history yet",
                            description = "Rebuilt, aligned, and cryptographically verified APKs will appear here with SHA-256 fingerprints."
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BuildRecordCard(
    record: BuildRecord,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val ide = LocalIdeColors.current
    IdeCard(borderColor = if (record.verified) ide.success.copy(alpha = 0.4f) else ide.error.copy(alpha = 0.4f)) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (record.verified) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = if (record.verified) ide.success else ide.error
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${record.projectName} • ${record.variant}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        FormatUtils.formatDateTime(record.timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Outlined.DeleteOutline, "Delete build record")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(record.abiTarget, MaterialTheme.colorScheme.primary)
                StatusPill(if (record.verified) "Verified ${record.verifySchemes}" else "Failed", if (record.verified) ide.success else ide.error)
                if (record.outputSizeBytes > 0) StatusPill(FormatUtils.formatBytes(record.outputSizeBytes), ide.info)
                StatusPill(FormatUtils.formatDuration(record.durationMs), MaterialTheme.colorScheme.secondary)
            }
            if (record.verified) {
                Text(
                    text = "SHA-256: ${record.signerFingerprint.take(52)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onExport, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export APK")
                    }
                    OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            } else if (record.errorSummary.isNotBlank()) {
                NoticeBanner(record.errorSummary, LogLevel.ERROR)
            }
        }
    }
}
