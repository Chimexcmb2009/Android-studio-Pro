package com.example.decompiler

import java.util.Locale

data class ArscDecodeResult(
    val idToRef: Map<Int, String>,
    val strings: LinkedHashMap<String, String>,
    val colors: LinkedHashMap<String, String>,
    val dimens: LinkedHashMap<String, String>,
    val bools: LinkedHashMap<String, String>,
    val integers: LinkedHashMap<String, String>,
    val packageName: String,
    val totalEntries: Int
)

object ArscDecoder {
    private const val RES_STRING_POOL_TYPE = 0x0001
    private const val RES_TABLE_TYPE = 0x0002
    private const val RES_TABLE_PACKAGE_TYPE = 0x0200
    private const val RES_TABLE_TYPE_TYPE = 0x0201
    private const val RES_TABLE_TYPE_SPEC_TYPE = 0x0202

    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_STRING = 0x03
    private const val TYPE_DIMENSION = 0x05
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val TYPE_INT_BOOLEAN = 0x12
    private const val TYPE_FIRST_COLOR_INT = 0x1C
    private const val TYPE_LAST_COLOR_INT = 0x1F

    private val DIMEN_UNITS = arrayOf("px", "dp", "sp", "pt", "in", "mm")
    private val RADIX_MULTS = floatArrayOf(1.0f, 1.0f / 128f, 1.0f / 32768f, 1.0f / 8388608f)

    fun decode(bytes: ByteArray): ArscDecodeResult {
        val r = BinaryReader(bytes)
        val idToRef = HashMap<Int, String>(4096)
        val strings = LinkedHashMap<String, String>()
        val colors = LinkedHashMap<String, String>()
        val dimens = LinkedHashMap<String, String>()
        val bools = LinkedHashMap<String, String>()
        val integers = LinkedHashMap<String, String>()
        var pkgName = ""
        var totalEntries = 0

        if (bytes.size < 12) {
            return ArscDecodeResult(idToRef, strings, colors, dimens, bools, integers, pkgName, 0)
        }
        val tableType = r.u16(0)
        if (tableType != RES_TABLE_TYPE) {
            return ArscDecodeResult(idToRef, strings, colors, dimens, bools, integers, pkgName, 0)
        }
        val headerSize = r.u16(2)
        val tableSize = r.i32(4).coerceAtMost(bytes.size)
        var globalStrings: List<String> = emptyList()

        var pos = headerSize
        while (pos + 8 <= tableSize) {
            val type = r.u16(pos)
            val cHeader = r.u16(pos + 2)
            val cSize = r.i32(pos + 4)
            if (cSize < 8 || pos + cSize > bytes.size) break

            when (type) {
                RES_STRING_POOL_TYPE -> {
                    globalStrings = BinaryReader.readStringPool(bytes, pos)
                }
                RES_TABLE_PACKAGE_TYPE -> {
                    val pkgId = r.i32(pos + 8)
                    val nameBytes = ByteArray(256)
                    System.arraycopy(bytes, pos + 12, nameBytes, 0, minOf(256, bytes.size - (pos + 12)))
                    val decodedName = String(nameBytes, Charsets.UTF_16LE).substringBefore('\u0000')
                    if (pkgName.isEmpty()) pkgName = decodedName

                    val typeStringsRel = r.i32(pos + 268)
                    val keyStringsRel = r.i32(pos + 276)
                    val typeStrings = if (typeStringsRel > 0 && pos + typeStringsRel < bytes.size) {
                        BinaryReader.readStringPool(bytes, pos + typeStringsRel)
                    } else emptyList()
                    val keyStrings = if (keyStringsRel > 0 && pos + keyStringsRel < bytes.size) {
                        BinaryReader.readStringPool(bytes, pos + keyStringsRel)
                    } else emptyList()

                    var innerPos = pos + cHeader
                    val pkgEnd = (pos + cSize).coerceAtMost(bytes.size)
                    while (innerPos + 8 <= pkgEnd) {
                        val innerType = r.u16(innerPos)
                        val innerHeader = r.u16(innerPos + 2)
                        val innerSize = r.i32(innerPos + 4)
                        if (innerSize < 8 || innerPos + innerSize > pkgEnd) break

                        if (innerType == RES_TABLE_TYPE_TYPE && innerHeader >= 20) {
                            val typeId = r.u8(innerPos + 8)
                            val entryCount = r.i32(innerPos + 12)
                            val entriesStart = r.i32(innerPos + 16)
                            val typeName = typeStrings.getOrNull(typeId - 1) ?: "res$typeId"
                            val offsetsPos = innerPos + innerHeader
                            val dataBase = innerPos + entriesStart
                            val maxEntries = entryCount.coerceIn(0, 60_000)

                            for (entryIdx in 0 until maxEntries) {
                                val offPtr = offsetsPos + entryIdx * 4
                                if (offPtr + 4 > pkgEnd) break
                                val relOff = r.i32(offPtr)
                                if (relOff == -1) continue
                                val entryPos = dataBase + relOff
                                if (entryPos + 8 > pkgEnd) continue

                                val eSize = r.u16(entryPos)
                                val eFlags = r.u16(entryPos + 2)
                                val keyIdx = r.i32(entryPos + 4)
                                val keyName = keyStrings.getOrNull(keyIdx) ?: "entry_$entryIdx"
                                val resId = (pkgId shl 24) or (typeId shl 16) or entryIdx
                                idToRef.putIfAbsent(resId, "@$typeName/$keyName")
                                totalEntries++

                                // Simple (non-complex) entry value
                                val isComplex = (eFlags and 0x0001) != 0
                                if (!isComplex && entryPos + eSize + 8 <= pkgEnd) {
                                    val valType = r.u8(entryPos + eSize + 3)
                                    val valData = r.i32(entryPos + eSize + 4)
                                    when (typeName) {
                                        "string" -> if (valType == TYPE_STRING && !strings.containsKey(keyName) && strings.size < 2500) {
                                            strings[keyName] = globalStrings.getOrNull(valData) ?: ""
                                        }
                                        "color" -> if (!colors.containsKey(keyName) && colors.size < 1200) {
                                            val formatted = when (valType) {
                                                in TYPE_FIRST_COLOR_INT..TYPE_LAST_COLOR_INT ->
                                                    String.format(Locale.US, "#%08X", valData)
                                                TYPE_REFERENCE -> idToRef[valData]
                                                    ?: String.format(Locale.US, "@0x%08x", valData)
                                                TYPE_STRING -> globalStrings.getOrNull(valData) ?: ""
                                                else -> null
                                            }
                                            if (formatted != null) colors[keyName] = formatted
                                        }
                                        "dimen" -> if (!dimens.containsKey(keyName) && dimens.size < 1200) {
                                            if (valType == TYPE_DIMENSION) {
                                                dimens[keyName] = formatDimension(valData)
                                            }
                                        }
                                        "bool" -> if (valType == TYPE_INT_BOOLEAN && !bools.containsKey(keyName) && bools.size < 600) {
                                            bools[keyName] = if (valData != 0) "true" else "false"
                                        }
                                        "integer" -> if ((valType == TYPE_INT_DEC || valType == TYPE_INT_HEX) && !integers.containsKey(keyName) && integers.size < 600) {
                                            integers[keyName] = valData.toString()
                                        }
                                    }
                                }
                            }
                        } else if (innerType == RES_TABLE_TYPE_SPEC_TYPE) {
                            // Skip type spec table cleanly
                        }
                        innerPos += innerSize
                    }
                }
            }
            pos += cSize
        }

        return ArscDecodeResult(
            idToRef = idToRef,
            strings = strings,
            colors = colors,
            dimens = dimens,
            bools = bools,
            integers = integers,
            packageName = pkgName,
            totalEntries = totalEntries
        )
    }

    fun formatDimension(data: Int): String {
        val unitIdx = data and 0x0F
        val radixIdx = (data ushr 4) and 0x03
        val mantissa = data ushr 8
        val value = mantissa * RADIX_MULTS[radixIdx]
        val unit = DIMEN_UNITS.getOrElse(unitIdx) { "px" }
        return if (value == value.toInt().toFloat()) {
            "${value.toInt()}$unit"
        } else {
            String.format(Locale.US, "%.2f%s", value, unit)
        }
    }

    fun toXmlResources(tag: String, entries: Map<String, String>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<resources>")
        for ((k, v) in entries) {
            appendLine("""    <$tag name="${escapeXml(k)}">${escapeXml(v)}</$tag>""")
        }
        appendLine("</resources>")
    }

    fun escapeXml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("\n", "\\n")
}
