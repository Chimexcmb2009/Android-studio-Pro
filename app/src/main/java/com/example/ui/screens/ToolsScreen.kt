package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.models.AbiTarget
import com.example.models.AppSettings
import com.example.models.LogEntry
import com.example.models.LogLevel
import com.example.models.ThemeMode
import com.example.models.ToolsSubScreen
import com.example.sdk.SdkEnvironmentInspector
import com.example.ui.components.IdeCard
import com.example.ui.components.LogEntryRow
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalIdeColors
import com.example.utils.FormatUtils
import java.io.File

@Composable
fun ToolsScreen(
    subScreen: ToolsSubScreen,
    logs: List<LogEntry>,
    settings: AppSettings,
    activeProjectName: String? = null,
    onExportProjectZip: (() -> Unit)? = null,
    onSelectSubScreen: (ToolsSubScreen) -> Unit,
    onClearLogs: () -> Unit,
    onSaveLogsToFile: (File) -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (subScreen != ToolsSubScreen.HUB) {
        BackHandler { onSelectSubScreen(ToolsSubScreen.HUB) }
    }

    when (subScreen) {
        ToolsSubScreen.HUB -> ToolsHub(logs.size, onSelectSubScreen, modifier)
        ToolsSubScreen.SDK_MANAGER -> SdkManagerPane(onBack = { onSelectSubScreen(ToolsSubScreen.HUB) }, modifier = modifier)
        ToolsSubScreen.TERMINAL -> TerminalPane(
            logs = logs,
            onClear = onClearLogs,
            onSaveLogs = onSaveLogsToFile,
            onBack = { onSelectSubScreen(ToolsSubScreen.HUB) },
            onShowMessage = onShowMessage,
            modifier = modifier
        )
        ToolsSubScreen.SETTINGS -> SettingsPane(
            settings = settings,
            activeProjectName = activeProjectName,
            onExportProjectZip = onExportProjectZip,
            onUpdateSettings = onUpdateSettings,
            onBack = { onSelectSubScreen(ToolsSubScreen.HUB) },
            modifier = modifier
        )
    }
}

@Composable
private fun ToolsHub(
    logCount: Int,
    onSelectSubScreen: (ToolsSubScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val ide = LocalIdeColors.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader("Workstation Tools", subtitle = "SDK telemetry, build console & preferences")
        }
        item {
            IdeCard(onClick = { onSelectSubScreen(ToolsSubScreen.SDK_MANAGER) }, modifier = Modifier.testTag("tools_open_sdk")) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Outlined.Memory, null, tint = ide.info, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("SDK & Build Tools Manager", style = MaterialTheme.typography.titleMedium)
                        Text("Device API, ABIs, ART/JVM heap, bundled engines & desktop toolchain status", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            IdeCard(onClick = { onSelectSubScreen(ToolsSubScreen.TERMINAL) }, modifier = Modifier.testTag("tools_open_terminal")) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Outlined.Terminal, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Build Console & Logs", style = MaterialTheme.typography.titleMedium)
                        Text("$logCount live entries • Search, filter errors/warnings, copy & save logs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            IdeCard(onClick = { onSelectSubScreen(ToolsSubScreen.SETTINGS) }, modifier = Modifier.testTag("tools_open_settings")) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Icon(Icons.Outlined.Settings, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Application Settings", style = MaterialTheme.typography.titleMedium)
                        Text("Theme mode, editor font size, word wrap, auto-save & default ABI/SDK", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            NoticeBanner(stringResource(R.string.responsible_use_notice), LogLevel.INFO)
        }
    }
}

@Composable
private fun SdkManagerPane(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val ide = LocalIdeColors.current
    val components = remember { SdkEnvironmentInspector.inspect(context) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text("SDK & Build Tools Manager", style = MaterialTheme.typography.titleMedium)
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(components) { comp ->
                IdeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(comp.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            StatusPill(
                                text = if (comp.availableOnDevice) "READY" else "DESKTOP",
                                color = if (comp.availableOnDevice) ide.success else ide.warning
                            )
                        }
                        Text(comp.versionOrInfo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(comp.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                NoticeBanner(stringResource(R.string.sdk_limitation_notice), LogLevel.INFO)
            }
        }
    }
}

@Composable
private fun TerminalPane(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    onSaveLogs: (File) -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ide = LocalIdeColors.current
    var search by remember { mutableStateOf("") }
    var filterLevel by remember { mutableStateOf<LogLevel?>(null) }

    val visible = remember(logs, search, filterLevel) {
        logs.filter { filterLevel == null || it.level == filterLevel }
            .filter { search.isBlank() || it.message.contains(search, true) || it.category.label.contains(search, true) }
            .reversed()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text("Build Console (${visible.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = {
                val txt = visible.joinToString("\n") { "[${FormatUtils.formatTime(it.timestampMs)}] [${it.level.tag}] [${it.category.label}] ${it.message}" }
                clipboard.setText(AnnotatedString(txt))
                onShowMessage("Copied ${visible.size} log line(s)")
            }) { Icon(Icons.Outlined.ContentCopy, "Copy logs") }
            IconButton(onClick = {
                val file = File(context.filesDir, "exports/build_console_${FormatUtils.fileTimestamp()}.log")
                onSaveLogs(file)
                onShowMessage("Saved log to ${file.name}")
            }) { Icon(Icons.Outlined.Save, "Save logs") }
            IconButton(onClick = onClear) { Icon(Icons.Outlined.DeleteSweep, "Clear logs") }
        }
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Filter logs...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = filterLevel == null, onClick = { filterLevel = null }, label = { Text("All") })
                FilterChip(selected = filterLevel == LogLevel.ERROR, onClick = { filterLevel = LogLevel.ERROR }, label = { Text("Errors") })
                FilterChip(selected = filterLevel == LogLevel.WARN, onClick = { filterLevel = LogLevel.WARN }, label = { Text("Warnings") })
                FilterChip(selected = filterLevel == LogLevel.SUCCESS, onClick = { filterLevel = LogLevel.SUCCESS }, label = { Text("OK") })
            }
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ide.editorBg),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(visible, key = { it.id }) { entry ->
                LogEntryRow(entry)
            }
        }
    }
}

@Composable
private fun SettingsPane(
    settings: AppSettings,
    activeProjectName: String?,
    onExportProjectZip: (() -> Unit)?,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") }
            Text("Application Settings", style = MaterialTheme.typography.titleMedium)
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                IdeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Appearance")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            }
            item {
                IdeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader("Code Editor")
                        Text("Font Size: ${settings.editorFontSizeSp}sp (JetBrains Mono)", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.editorFontSizeSp.toFloat(),
                            onValueChange = { v -> onUpdateSettings { it.copy(editorFontSizeSp = v.toInt()) } },
                            valueRange = 10f..22f,
                            steps = 11
                        )
                        SettingSwitchRow("Word Wrap", settings.wordWrap) { c -> onUpdateSettings { it.copy(wordWrap = c) } }
                        SettingSwitchRow("Show Line Numbers", settings.showLineNumbers) { c -> onUpdateSettings { it.copy(showLineNumbers = c) } }
                        SettingSwitchRow("Automatic Saving", settings.autoSave) { c -> onUpdateSettings { it.copy(autoSave = c) } }
                    }
                }
            }
            item {
                IdeCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionHeader("Build Defaults")
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(AbiTarget.UNIVERSAL, AbiTarget.ARM64, AbiTarget.ARMV7).forEach { target ->
                                FilterChip(
                                    selected = settings.defaultAbi == target,
                                    onClick = { onUpdateSettings { it.copy(defaultAbi = target) } },
                                    label = { Text(target.label) }
                                )
                            }
                        }
                        SettingSwitchRow("Build Completion Alerts", settings.buildNotifications) { c -> onUpdateSettings { it.copy(buildNotifications = c) } }
                    }
                }
            }
            if (onExportProjectZip != null) {
                item {
                    IdeCard {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeader("Project Export")
                            Text(
                                text = activeProjectName?.let { "Package '$it' as a portable ZIP archive." }
                                    ?: "Open or select a project to export its files to a ZIP archive.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onExportProjectZip,
                                modifier = Modifier.fillMaxWidth().testTag("settings_export_zip_button")
                            ) {
                                Icon(Icons.Outlined.Archive, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Export Project ZIP")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
