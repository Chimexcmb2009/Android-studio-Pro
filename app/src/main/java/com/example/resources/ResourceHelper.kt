package com.example.resources

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Xml
import com.example.decompiler.ArscDecoder
import com.example.models.ImageResourceInfo
import com.example.models.ProjectMetadata
import com.example.models.ResourceEntry
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader

object ResourceHelper {
    fun listImages(project: ProjectMetadata): List<ImageResourceInfo> {
        val root = File(project.projectDirPath)
        val resRoot = File(root, "resources/res")
        if (!resRoot.exists()) return emptyList()
        val rootCanonical = root.canonicalPath
        val result = mutableListOf<ImageResourceInfo>()
        resRoot.walkTopDown()
            .filter { it.isFile }
            .filter { it.extension.lowercase() in setOf("png", "jpg", "jpeg", "webp") }
            .take(250)
            .forEach { file ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                runCatching { BitmapFactory.decodeFile(file.absolutePath, bounds) }
                val rel = file.canonicalPath.removePrefix(rootCanonical)
                    .trimStart(File.separatorChar)
                    .replace(File.separatorChar, '/')
                result.add(
                    ImageResourceInfo(
                        name = file.name,
                        relativePath = rel,
                        absolutePath = file.absolutePath,
                        sizeBytes = file.length(),
                        widthPx = bounds.outWidth.coerceAtLeast(0),
                        heightPx = bounds.outHeight.coerceAtLeast(0),
                        extension = file.extension.uppercase()
                    )
                )
            }
        return result.sortedBy { it.relativePath.lowercase() }
    }

    fun listLayoutXmlFiles(project: ProjectMetadata): List<File> {
        val resRoot = File(project.projectDirPath, "resources/res")
        if (!resRoot.exists()) return emptyList()
        return resRoot.walkTopDown()
            .filter { it.isFile && it.extension.equals("xml", ignoreCase = true) }
            .filter { it.parentFile?.name?.startsWith("layout") == true || it.parentFile?.name?.startsWith("drawable") == true }
            .sortedBy { it.name.lowercase() }
            .take(150)
            .toList()
    }

    fun parseValueXml(file: File, expectedTag: String): List<ResourceEntry> {
        if (!file.exists()) return emptyList()
        val xml = runCatching { file.readText() }.getOrElse { return emptyList() }
        val entries = mutableListOf<ResourceEntry>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setInput(StringReader(xml))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == expectedTag) {
                    val name = parser.getAttributeValue(null, "name") ?: ""
                    val value = parser.nextText() ?: ""
                    if (name.isNotBlank()) entries.add(ResourceEntry(name, value, expectedTag))
                }
                event = parser.next()
            }
        }
        return entries
    }

    fun saveValueXml(file: File, tag: String, entries: List<ResourceEntry>) {
        file.parentFile?.mkdirs()
        val content = buildString {
            appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
            appendLine("<resources>")
            entries.forEach { e ->
                appendLine("""    <$tag name="${ArscDecoder.escapeXml(e.name)}">${ArscDecoder.escapeXml(e.value)}</$tag>""")
            }
            appendLine("</resources>")
        }
        file.writeText(content)
    }

    fun replaceImageFromUri(context: Context, targetFile: File, uri: Uri): Boolean = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(targetFile).use { output -> input.copyTo(output) }
        } ?: return false
        true
    }.getOrDefault(false)

    fun exportFileToUri(context: Context, sourceFile: File, destUri: Uri): Boolean = runCatching {
        context.contentResolver.openOutputStream(destUri)?.use { output ->
            sourceFile.inputStream().use { input -> input.copyTo(output) }
        } ?: return false
        true
    }.getOrDefault(false)

    fun extractLayoutPreviewTags(xml: String): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        runCatching {
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(StringReader(xml))
            var depth = 0
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT && result.size < 80) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val id = parser.getAttributeValue(null, "android:id")?.substringAfterLast('/')
                        val text = parser.getAttributeValue(null, "android:text")
                        val label = buildString {
                            append(parser.name.substringAfterLast('.'))
                            if (!id.isNullOrBlank()) append("  #$id")
                            if (!text.isNullOrBlank()) append("  \"${text.take(28)}\"")
                        }
                        result.add(depth to label)
                        depth++
                    }
                    XmlPullParser.END_TAG -> {
                        depth = (depth - 1).coerceAtLeast(0)
                    }
                }
                event = parser.next()
            }
        }
        return result
    }
}
