package com.example.decompiler

import java.util.Locale

object AxmlDecoder {
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_XML_TYPE = 0x0003
    private const val RES_XML_START_NAMESPACE_TYPE = 0x0100
    private const val RES_XML_END_NAMESPACE_TYPE = 0x0101
    private const val RES_XML_START_ELEMENT_TYPE = 0x0102
    private const val RES_XML_END_ELEMENT_TYPE = 0x0103
    private const val RES_XML_CDATA_TYPE = 0x0104
    private const val RES_XML_RESOURCE_MAP_TYPE = 0x0180

    private const val TYPE_NULL = 0x00
    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_ATTRIBUTE = 0x02
    private const val TYPE_STRING = 0x03
    private const val TYPE_FLOAT = 0x04
    private const val TYPE_DIMENSION = 0x05
    private const val TYPE_FRACTION = 0x06
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val TYPE_INT_BOOLEAN = 0x12
    private const val TYPE_FIRST_COLOR_INT = 0x1C
    private const val TYPE_LAST_COLOR_INT = 0x1F

    fun isBinaryXml(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val r = BinaryReader(bytes)
        return r.u16(0) == RES_XML_TYPE
    }

    fun decode(bytes: ByteArray, resMap: Map<Int, String> = emptyMap()): String {
        if (!isBinaryXml(bytes)) {
            return String(bytes, Charsets.UTF_8)
        }
        val r = BinaryReader(bytes)
        val xmlHeaderSize = r.u16(2)
        val xmlSize = r.i32(4).coerceAtMost(bytes.size)
        var stringPool: List<String> = emptyList()
        val pendingNamespaces = LinkedHashMap<String, String>()
        val activePrefixes = HashMap<String, String>()
        val out = StringBuilder()
        out.appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        var indent = 0
        var pos = xmlHeaderSize
        var rootOpened = false

        while (pos + 8 <= xmlSize) {
            val type = r.u16(pos)
            val cHeader = r.u16(pos + 2)
            val cSize = r.i32(pos + 4)
            if (cSize < 8 || pos + cSize > bytes.size) break

            when (type) {
                RES_STRING_POOL_TYPE -> {
                    stringPool = BinaryReader.readStringPool(bytes, pos)
                }
                RES_XML_RESOURCE_MAP_TYPE -> {
                    // Resource ID mapping for attribute names (indices align with string pool)
                }
                RES_XML_START_NAMESPACE_TYPE -> {
                    if (pos + 24 <= bytes.size) {
                        val prefixIdx = r.i32(pos + 16)
                        val uriIdx = r.i32(pos + 20)
                        val prefix = stringPool.getOrNull(prefixIdx) ?: ""
                        val uri = stringPool.getOrNull(uriIdx) ?: ""
                        if (prefix.isNotEmpty() && uri.isNotEmpty()) {
                            pendingNamespaces[prefix] = uri
                            activePrefixes[uri] = prefix
                        }
                    }
                }
                RES_XML_END_NAMESPACE_TYPE -> {
                    if (pos + 24 <= bytes.size) {
                        val uriIdx = r.i32(pos + 20)
                        val uri = stringPool.getOrNull(uriIdx) ?: ""
                        activePrefixes.remove(uri)
                    }
                }
                RES_XML_START_ELEMENT_TYPE -> {
                    if (pos + 36 <= bytes.size) {
                        val nameIdx = r.i32(pos + 20)
                        val attrStart = r.u16(pos + 24)
                        val attrSize = r.u16(pos + 26).coerceAtLeast(20)
                        val attrCount = r.u16(pos + 28)
                        val tagName = stringPool.getOrNull(nameIdx) ?: "node"

                        repeat(indent) { out.append("    ") }
                        out.append('<').append(tagName)

                        if (!rootOpened && pendingNamespaces.isNotEmpty()) {
                            for ((p, u) in pendingNamespaces) {
                                out.append('\n')
                                repeat(indent + 1) { out.append("    ") }
                                out.append("""xmlns:$p="${ArscDecoder.escapeXml(u)}"""")
                            }
                            pendingNamespaces.clear()
                            rootOpened = true
                        } else if (pendingNamespaces.isNotEmpty()) {
                            for ((p, u) in pendingNamespaces) {
                                out.append(""" xmlns:$p="${ArscDecoder.escapeXml(u)}"""")
                            }
                            pendingNamespaces.clear()
                        }

                        var attrPos = pos + 16 + attrStart
                        for (i in 0 until attrCount) {
                            if (attrPos + 20 > pos + cSize) break
                            val nsIdx = r.i32(attrPos)
                            val aNameIdx = r.i32(attrPos + 4)
                            val rawValIdx = r.i32(attrPos + 8)
                            val valType = r.u8(attrPos + 15)
                            val valData = r.i32(attrPos + 16)

                            val nsUri = if (nsIdx >= 0) stringPool.getOrNull(nsIdx) else null
                            val prefix = nsUri?.let { activePrefixes[it] ?: if (it.contains("android")) "android" else null }
                            val attrName = stringPool.getOrNull(aNameIdx) ?: "attr_$i"
                            val fullName = if (!prefix.isNullOrEmpty()) "$prefix:$attrName" else attrName
                            val attrVal = formatAttrValue(rawValIdx, valType, valData, stringPool, resMap)

                            if (attrCount > 2) {
                                out.append('\n')
                                repeat(indent + 1) { out.append("    ") }
                            } else {
                                out.append(' ')
                            }
                            out.append(fullName).append("=\"").append(ArscDecoder.escapeXml(attrVal)).append('"')
                            attrPos += attrSize
                        }
                        out.appendLine(">")
                        indent++
                    }
                }
                RES_XML_END_ELEMENT_TYPE -> {
                    indent = (indent - 1).coerceAtLeast(0)
                    val nameIdx = r.i32(pos + 20)
                    val tagName = stringPool.getOrNull(nameIdx) ?: "node"
                    repeat(indent) { out.append("    ") }
                    out.append("</").append(tagName).appendLine(">")
                }
                RES_XML_CDATA_TYPE -> {
                    val dataIdx = r.i32(pos + 16)
                    val text = stringPool.getOrNull(dataIdx) ?: ""
                    if (text.isNotBlank()) {
                        repeat(indent) { out.append("    ") }
                        out.appendLine(ArscDecoder.escapeXml(text))
                    }
                }
            }
            pos += cSize
        }
        return out.toString()
    }

    private fun formatAttrValue(
        rawValIdx: Int,
        valType: Int,
        valData: Int,
        stringPool: List<String>,
        resMap: Map<Int, String>
    ): String {
        if (rawValIdx >= 0) {
            stringPool.getOrNull(rawValIdx)?.let { return it }
        }
        return when (valType) {
            TYPE_STRING -> stringPool.getOrNull(valData) ?: ""
            TYPE_REFERENCE -> resMap[valData] ?: String.format(Locale.US, "@0x%08x", valData)
            TYPE_ATTRIBUTE -> resMap[valData]?.replaceFirst("@", "?")
                ?: String.format(Locale.US, "?0x%08x", valData)
            TYPE_INT_DEC -> valData.toString()
            TYPE_INT_HEX -> String.format(Locale.US, "0x%x", valData)
            TYPE_INT_BOOLEAN -> if (valData != 0) "true" else "false"
            TYPE_FLOAT -> java.lang.Float.intBitsToFloat(valData).toString()
            TYPE_DIMENSION -> ArscDecoder.formatDimension(valData)
            TYPE_FRACTION -> String.format(Locale.US, "%.2f%%", (valData ushr 8) / 256f)
            in TYPE_FIRST_COLOR_INT..TYPE_LAST_COLOR_INT -> String.format(Locale.US, "#%08X", valData)
            TYPE_NULL -> ""
            else -> String.format(Locale.US, "0x%x", valData)
        }
    }
}
