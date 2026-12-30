package com.example.manifest

import android.util.Xml
import com.example.models.LogLevel
import com.example.models.ManifestComponent
import com.example.models.ManifestModel
import com.example.models.ManifestValidationIssue
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

object ManifestParser {
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    fun parse(xml: String): ManifestModel {
        var packageName = ""
        var versionName = ""
        var versionCode = ""
        var minSdk = ""
        var targetSdk = ""
        var appLabel = ""
        var appIcon = ""
        var appTheme = ""
        var debuggable = false
        var allowBackup = true
        val permissions = mutableListOf<String>()
        val components = mutableListOf<ManifestComponent>()

        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    val tag = parser.name
                    when (tag) {
                        "manifest" -> {
                            packageName = parser.getAttributeValue(null, "package") ?: ""
                            versionName = attr(parser, "versionName")
                            versionCode = attr(parser, "versionCode")
                        }
                        "uses-sdk" -> {
                            minSdk = attr(parser, "minSdkVersion")
                            targetSdk = attr(parser, "targetSdkVersion")
                        }
                        "uses-permission", "uses-permission-sdk-23" -> {
                            val perm = attr(parser, "name")
                            if (perm.isNotBlank() && !permissions.contains(perm)) permissions.add(perm)
                        }
                        "application" -> {
                            appLabel = attr(parser, "label")
                            appIcon = attr(parser, "icon")
                            appTheme = attr(parser, "theme")
                            debuggable = attr(parser, "debuggable").equals("true", ignoreCase = true)
                            val backup = attr(parser, "allowBackup")
                            if (backup.isNotBlank()) allowBackup = backup.equals("true", ignoreCase = true)
                        }
                        "activity", "activity-alias", "service", "receiver", "provider" -> {
                            val name = attr(parser, "name")
                            val exported = attr(parser, "exported").ifBlank { "unspecified" }
                            val extra = when (tag) {
                                "provider" -> attr(parser, "authorities")
                                "service" -> attr(parser, "foregroundServiceType")
                                else -> attr(parser, "launchMode")
                            }
                            if (name.isNotBlank()) {
                                components.add(ManifestComponent(tag, name, exported, extra))
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }

        return ManifestModel(
            packageName = packageName,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            appLabel = appLabel,
            appIcon = appIcon,
            appTheme = appTheme,
            debuggable = debuggable,
            allowBackup = allowBackup,
            permissions = permissions,
            components = components,
            rawXml = xml
        )
    }

    private fun attr(parser: XmlPullParser, name: String): String {
        return parser.getAttributeValue(ANDROID_NS, name)
            ?: parser.getAttributeValue(null, "android:$name")
            ?: parser.getAttributeValue(null, name)
            ?: ""
    }

    fun updateAttribute(xml: String, tagName: String, attrName: String, newValue: String): String {
        val escaped = newValue.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;")
        val attrPattern = Regex("""(<$tagName\b[^>]*?\b$attrName=")([^"]*)(")""", RegexOption.DOT_MATCHES_ALL)
        val attrMatch = attrPattern.find(xml)
        if (attrMatch != null) {
            val replacement = "${attrMatch.groupValues[1]}$escaped${attrMatch.groupValues[3]}"
            return xml.replaceRange(attrMatch.range, replacement)
        }
        val tagStart = Regex("""(<$tagName\b)""")
        val tagMatch = tagStart.find(xml)
        if (tagMatch != null) {
            val replacement = "${tagMatch.groupValues[1]}\n    $attrName=\"$escaped\""
            return xml.replaceRange(tagMatch.range, replacement)
        }
        return xml
    }

    fun addPermission(xml: String, permissionName: String): String {
        val clean = permissionName.trim()
        if (clean.isEmpty() || xml.contains("\"$clean\"")) return xml
        val line = """    <uses-permission android:name="$clean" />"""
        val insertIdx = xml.indexOf("<application")
        return if (insertIdx > 0) {
            xml.substring(0, insertIdx) + line + "\n" + xml.substring(insertIdx)
        } else {
            xml
        }
    }

    fun removePermission(xml: String, permissionName: String): String {
        val pattern = Regex(
            """^\s*<uses-permission(?:-sdk-23)?\b[^>]*\bname="${Regex.escape(permissionName)}"[^>]*/>\s*\n?""",
            setOf(RegexOption.MULTILINE)
        )
        return pattern.replace(xml, "")
    }

    fun validate(xml: String): List<ManifestValidationIssue> {
        val issues = mutableListOf<ManifestValidationIssue>()
        if (xml.isBlank()) {
            issues.add(ManifestValidationIssue(LogLevel.ERROR, "AndroidManifest.xml is empty.", 1))
            return issues
        }
        // Syntax validation via PullParser
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                event = parser.next()
            }
        }.onFailure { err ->
            val line = Regex("""line\s+(\d+)""").find(err.message.orEmpty())?.groupValues?.get(1)?.toIntOrNull() ?: 1
            issues.add(ManifestValidationIssue(LogLevel.ERROR, "XML syntax error: ${err.message}", line))
            return issues
        }

        val model = parse(xml)
        if (model.packageName.isBlank()) {
            issues.add(ManifestValidationIssue(LogLevel.ERROR, "Missing package attribute on <manifest>.", 2))
        }
        val min = model.minSdk.toIntOrNull()
        val target = model.targetSdk.toIntOrNull()
        if (min != null && target != null && min > target) {
            issues.add(ManifestValidationIssue(LogLevel.ERROR, "minSdkVersion ($min) cannot be higher than targetSdkVersion ($target)."))
        }
        if (target != null && target < 31) {
            issues.add(ManifestValidationIssue(LogLevel.WARN, "targetSdkVersion ($target) is below API 31 (Android 12). Explicit android:exported rules apply on newer devices."))
        }
        if (target != null && target >= 34) {
            val hasFgs = model.components.any { it.type == "service" && it.extra.isBlank() }
            if (hasFgs) {
                issues.add(ManifestValidationIssue(LogLevel.WARN, "Android 14+ (targetSdk >= 34): Services running in foreground must declare android:foregroundServiceType."))
            }
        }
        if (model.debuggable) {
            issues.add(ManifestValidationIssue(LogLevel.WARN, "android:debuggable is true — disable before distributing release builds."))
        }
        val restricted = listOf(
            "REQUEST_INSTALL_PACKAGES" to "High-risk permission prohibited on Google Play Creator Program.",
            "BIND_ACCESSIBILITY_SERVICE" to "Unconditionally restricted on Creator Program.",
            "READ_SMS" to "Sensitive SMS permission restricted by Play policy.",
            "MANAGE_EXTERNAL_STORAGE" to "Prefer Storage Access Framework or Photo Picker instead.",
            "QUERY_ALL_PACKAGES" to "Prefer targeted <queries> intent filters instead."
        )
        for (p in model.permissions) {
            for ((token, note) in restricted) {
                if (p.endsWith(token)) {
                    issues.add(ManifestValidationIssue(LogLevel.WARN, "Permission $token: $note"))
                }
            }
        }
        if (issues.isEmpty()) {
            issues.add(ManifestValidationIssue(LogLevel.SUCCESS, "AndroidManifest.xml passed XML syntax and compatibility checks."))
        }
        return issues
    }
}
