package com.example.storage

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.models.AbiTarget
import com.example.models.AppSettings
import com.example.models.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "apk_studio_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_SIZE = intPreferencesKey("editor_font_size")
        val WORD_WRAP = booleanPreferencesKey("word_wrap")
        val AUTO_SAVE = booleanPreferencesKey("auto_save")
        val SHOW_LINE_NUMBERS = booleanPreferencesKey("show_line_numbers")
        val DEFAULT_ABI = stringPreferencesKey("default_abi")
        val DEFAULT_COMPILE_SDK = intPreferencesKey("default_compile_sdk")
        val DEFAULT_BUILD_TOOLS = stringPreferencesKey("default_build_tools")
        val BUILD_NOTIFICATIONS = booleanPreferencesKey("build_notifications")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            editorFontSizeSp = (prefs[Keys.FONT_SIZE] ?: 13).coerceIn(10, 22),
            wordWrap = prefs[Keys.WORD_WRAP] ?: false,
            autoSave = prefs[Keys.AUTO_SAVE] ?: true,
            showLineNumbers = prefs[Keys.SHOW_LINE_NUMBERS] ?: true,
            defaultAbi = runCatching {
                AbiTarget.valueOf(prefs[Keys.DEFAULT_ABI] ?: AbiTarget.UNIVERSAL.name)
            }.getOrDefault(AbiTarget.UNIVERSAL),
            defaultCompileSdk = prefs[Keys.DEFAULT_COMPILE_SDK] ?: 35,
            defaultBuildTools = prefs[Keys.DEFAULT_BUILD_TOOLS] ?: "35.0.0",
            buildNotifications = prefs[Keys.BUILD_NOTIFICATIONS] ?: true
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.settingsDataStore.edit { prefs ->
            val current = AppSettings(
                themeMode = runCatching {
                    ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
                }.getOrDefault(ThemeMode.DARK),
                editorFontSizeSp = prefs[Keys.FONT_SIZE] ?: 13,
                wordWrap = prefs[Keys.WORD_WRAP] ?: false,
                autoSave = prefs[Keys.AUTO_SAVE] ?: true,
                showLineNumbers = prefs[Keys.SHOW_LINE_NUMBERS] ?: true,
                defaultAbi = runCatching {
                    AbiTarget.valueOf(prefs[Keys.DEFAULT_ABI] ?: AbiTarget.UNIVERSAL.name)
                }.getOrDefault(AbiTarget.UNIVERSAL),
                defaultCompileSdk = prefs[Keys.DEFAULT_COMPILE_SDK] ?: 35,
                defaultBuildTools = prefs[Keys.DEFAULT_BUILD_TOOLS] ?: "35.0.0",
                buildNotifications = prefs[Keys.BUILD_NOTIFICATIONS] ?: true
            )
            val next = transform(current)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.FONT_SIZE] = next.editorFontSizeSp.coerceIn(10, 22)
            prefs[Keys.WORD_WRAP] = next.wordWrap
            prefs[Keys.AUTO_SAVE] = next.autoSave
            prefs[Keys.SHOW_LINE_NUMBERS] = next.showLineNumbers
            prefs[Keys.DEFAULT_ABI] = next.defaultAbi.name
            prefs[Keys.DEFAULT_COMPILE_SDK] = next.defaultCompileSdk
            prefs[Keys.DEFAULT_BUILD_TOOLS] = next.defaultBuildTools
            prefs[Keys.BUILD_NOTIFICATIONS] = next.buildNotifications
        }
    }
}
