package com.example.decompiler

import com.example.models.DexClassSummary
import com.example.models.DexSummary
import java.io.File

object DexInspector {
    private const val MAX_WRITTEN_CLASSES = 350
    private const val MAX_METHODS_PER_CLASS = 60
    private const val MAX_INSNS_PER_METHOD = 80

    private val PRIMITIVE_MAP = mapOf(
        'V' to "void", 'Z' to "boolean", 'B' to "byte", 'S' to "short",
        'C' to "char", 'I' to "int", 'J' to "long", 'F' to "float", 'D' to "double"
    )

    private data class ParsedDex(
        val fileName: String,
        val bytes: ByteArray,
        val strings: List<String>,
        val types: List<String>,
        val fields: List<Triple<String, String, String>>, // owner, name, type
        val methods: List<Triple<String, String, String>>, // owner, name, proto
        val classDefOff: Int,
        val classDefSize: Int
    )

    fun inspectAndExtract(
        dexFiles: List<File>,
        smaliRoot: File,
        javaRoot: File,
        onLog: (String) -> Unit
    ): Pair<DexSummary, List<DexClassSummary>> {
        val classSummaries = mutableListOf<DexClassSummary>()
        var totalMethods = 0
        var totalFields = 0
        var totalStrings = 0
        var writtenSmali = 0
        var writtenJava = 0

        for (dexFile in dexFiles.sortedBy { it.name }) {
            val bytes = runCatching { dexFile.readBytes() }.getOrNull() ?: continue
            val dex = parseDexHeader(dexFile.name, bytes) ?: run {
                onLog("Skipped invalid DEX header in ${dexFile.name}")
                continue
            }
            totalStrings += dex.strings.size
            totalFields += dex.fields.size
            totalMethods += dex.methods.size
            onLog("Parsed ${dexFile.name}: ${dex.classDefSize} classes, ${dex.methods.size} methods, ${dex.strings.size} strings")

            val r = BinaryReader(bytes)
            for (cIdx in 0 until dex.classDefSize) {
                val base = dex.classDefOff + cIdx * 32
                if (base + 32 > bytes.size) break
                val classIdx = r.i32(base)
                val accessFlags = r.i32(base + 4)
                val superIdx = r.i32(base + 8)
                val sourceFileIdx = r.i32(base + 16)
                val classDataOff = r.i32(base + 24)

                val descriptor = dex.types.getOrNull(classIdx) ?: continue
                val superDesc = if (superIdx >= 0) dex.types.getOrNull(superIdx) ?: "Ljava/lang/Object;" else "Ljava/lang/Object;"
                val sourceName = if (sourceFileIdx >= 0) dex.strings.getOrNull(sourceFileIdx) else null
                val javaName = descriptorToJava(descriptor)
                val pkgName = javaName.substringBeforeLast('.', "")

                val parsedData = if (classDataOff in 1 until bytes.size) {
                    readClassData(dex, classDataOff)
                } else null

                val fieldCount = (parsedData?.staticFields?.size ?: 0) + (parsedData?.instanceFields?.size ?: 0)
                val methodCount = (parsedData?.directMethods?.size ?: 0) + (parsedData?.virtualMethods?.size ?: 0)

                classSummaries.add(
                    DexClassSummary(
                        dexFile = dexFile.name,
                        classDescriptor = descriptor,
                        javaClassName = javaName,
                        packageName = pkgName,
                        fieldCount = fieldCount,
                        methodCount = methodCount,
                        superClass = descriptorToJava(superDesc),
                        classIndex = cIdx
                    )
                )

                // Prioritize app-owned classes first and keep file count bounded for fast mobile extraction
                val isFramework = descriptor.startsWith("Landroidx/") ||
                    descriptor.startsWith("Landroid/support/") ||
                    descriptor.startsWith("Lkotlin/") ||
                    descriptor.startsWith("Lkotlinx/") ||
                    descriptor.startsWith("Lcom/google/") ||
                    descriptor.startsWith("Lorg/bouncycastle/") ||
                    descriptor.startsWith("Lorg/jetbrains/")

                if (writtenSmali < MAX_WRITTEN_CLASSES && (!isFramework || dex.classDefSize < 250)) {
                    val relPath = descriptor.removePrefix("L").removeSuffix(";").replace('/', File.separatorChar)
                    val smaliFile = File(smaliRoot, "$relPath.smali")
                    val javaFile = File(javaRoot, "$relPath.java")
                    smaliFile.parentFile?.mkdirs()
                    javaFile.parentFile?.mkdirs()

                    smaliFile.writeText(generateSmali(dex, descriptor, superDesc, accessFlags, sourceName, parsedData))
                    javaFile.writeText(generateJavaPseudo(dex, descriptor, superDesc, accessFlags, parsedData))
                    writtenSmali++
                    writtenJava++
                }
            }
        }

        // Write searchable DEX index JSON into dex/ for quick class lookup
        return DexSummary(
            dexFiles = dexFiles.map { it.name },
            totalClasses = classSummaries.size,
            totalMethods = totalMethods,
            totalFields = totalFields,
            totalStrings = totalStrings,
            generatedSmaliCount = writtenSmali,
            generatedJavaCount = writtenJava
        ) to classSummaries
    }

    private fun parseDexHeader(fileName: String, bytes: ByteArray): ParsedDex? {
        if (bytes.size < 112) return null
        val magic = String(bytes, 0, 4, Charsets.US_ASCII)
        if (magic != "dex\n") return null
        val r = BinaryReader(bytes)
        val stringIdsSize = r.i32(56).coerceIn(0, 500_000)
        val stringIdsOff = r.i32(60)
        val typeIdsSize = r.i32(64).coerceIn(0, 200_000)
        val typeIdsOff = r.i32(68)
        val protoIdsSize = r.i32(72).coerceIn(0, 200_000)
        val protoIdsOff = r.i32(76)
        val fieldIdsSize = r.i32(80).coerceIn(0, 250_000)
        val fieldIdsOff = r.i32(84)
        val methodIdsSize = r.i32(88).coerceIn(0, 250_000)
        val methodIdsOff = r.i32(92)
        val classDefsSize = r.i32(96).coerceIn(0, 150_000)
        val classDefsOff = r.i32(100)

        val strings = ArrayList<String>(stringIdsSize)
        for (i in 0 until stringIdsSize) {
            val p = stringIdsOff + i * 4
            if (p + 4 > bytes.size) break
            strings.add(r.readMutf8At(r.i32(p)))
        }

        val types = ArrayList<String>(typeIdsSize)
        for (i in 0 until typeIdsSize) {
            val p = typeIdsOff + i * 4
            if (p + 4 > bytes.size) break
            val sIdx = r.i32(p)
            types.add(strings.getOrNull(sIdx) ?: "Ljava/lang/Object;")
        }

        val protos = ArrayList<String>(protoIdsSize)
        for (i in 0 until protoIdsSize) {
            val p = protoIdsOff + i * 12
            if (p + 12 > bytes.size) break
            val retType = types.getOrNull(r.i32(p + 4)) ?: "V"
            val paramsOff = r.i32(p + 8)
            val paramStr = if (paramsOff > 0 && paramsOff + 4 <= bytes.size) {
                val cnt = r.i32(paramsOff).coerceIn(0, 32)
                buildString {
                    for (k in 0 until cnt) {
                        val tp = paramsOff + 4 + k * 2
                        if (tp + 2 > bytes.size) break
                        append(types.getOrNull(r.u16(tp)) ?: "Ljava/lang/Object;")
                    }
                }
            } else ""
            protos.add("($paramStr)$retType")
        }

        val fields = ArrayList<Triple<String, String, String>>(fieldIdsSize)
        for (i in 0 until fieldIdsSize) {
            val p = fieldIdsOff + i * 8
            if (p + 8 > bytes.size) break
            val owner = types.getOrNull(r.u16(p)) ?: ""
            val fType = types.getOrNull(r.u16(p + 2)) ?: ""
            val fName = strings.getOrNull(r.i32(p + 4)) ?: ""
            fields.add(Triple(owner, fName, fType))
        }

        val methods = ArrayList<Triple<String, String, String>>(methodIdsSize)
        for (i in 0 until methodIdsSize) {
            val p = methodIdsOff + i * 8
            if (p + 8 > bytes.size) break
            val owner = types.getOrNull(r.u16(p)) ?: ""
            val proto = protos.getOrNull(r.u16(p + 2)) ?: "()V"
            val mName = strings.getOrNull(r.i32(p + 4)) ?: ""
            methods.add(Triple(owner, mName, proto))
        }

        return ParsedDex(fileName, bytes, strings, types, fields, methods, classDefsOff, classDefsSize)
    }

    private data class EncodedField(val fieldIdx: Int, val accessFlags: Int)
    private data class EncodedMethod(val methodIdx: Int, val accessFlags: Int, val codeOff: Int)
    private data class ClassData(
        val staticFields: List<EncodedField>,
        val instanceFields: List<EncodedField>,
        val directMethods: List<EncodedMethod>,
        val virtualMethods: List<EncodedMethod>
    )

    private fun readClassData(dex: ParsedDex, offset: Int): ClassData {
        val r = BinaryReader(dex.bytes)
        r.position = offset
        val sfCount = r.readUleb128().coerceIn(0, 2000)
        val ifCount = r.readUleb128().coerceIn(0, 2000)
        val dmCount = r.readUleb128().coerceIn(0, 2000)
        val vmCount = r.readUleb128().coerceIn(0, 2000)

        fun readFields(cnt: Int): List<EncodedField> {
            val list = ArrayList<EncodedField>(cnt)
            var idx = 0
            for (i in 0 until cnt) {
                idx += r.readUleb128()
                val flags = r.readUleb128()
                list.add(EncodedField(idx, flags))
            }
            return list
        }

        fun readMethods(cnt: Int): List<EncodedMethod> {
            val list = ArrayList<EncodedMethod>(cnt)
            var idx = 0
            for (i in 0 until cnt) {
                idx += r.readUleb128()
                val flags = r.readUleb128()
                val codeOff = r.readUleb128()
                list.add(EncodedMethod(idx, flags, codeOff))
            }
            return list
        }

        return ClassData(
            staticFields = readFields(sfCount),
            instanceFields = readFields(ifCount),
            directMethods = readMethods(dmCount),
            virtualMethods = readMethods(vmCount)
        )
    }

    private fun generateSmali(
        dex: ParsedDex,
        descriptor: String,
        superDesc: String,
        accessFlags: Int,
        sourceName: String?,
        data: ClassData?
    ): String = buildString {
        appendLine(".class ${formatModifiers(accessFlags)}$descriptor")
        appendLine(".super $superDesc")
        if (!sourceName.isNullOrBlank()) appendLine(""".source "$sourceName"""")
        appendLine()

        if (data != null) {
            if (data.staticFields.isNotEmpty()) {
                appendLine("# static fields")
                for (f in data.staticFields) {
                    val info = dex.fields.getOrNull(f.fieldIdx) ?: continue
                    appendLine(".field ${formatModifiers(f.accessFlags)}${info.second}:${info.third}")
                }
                appendLine()
            }
            if (data.instanceFields.isNotEmpty()) {
                appendLine("# instance fields")
                for (f in data.instanceFields) {
                    val info = dex.fields.getOrNull(f.fieldIdx) ?: continue
                    appendLine(".field ${formatModifiers(f.accessFlags)}${info.second}:${info.third}")
                }
                appendLine()
            }
            val allMethods = (data.directMethods + data.virtualMethods).take(MAX_METHODS_PER_CLASS)
            for (m in allMethods) {
                val info = dex.methods.getOrNull(m.methodIdx) ?: continue
                appendLine(".method ${formatModifiers(m.accessFlags)}${info.second}${info.third}")
                if (m.codeOff > 0 && m.codeOff + 16 <= dex.bytes.size) {
                    val r = BinaryReader(dex.bytes)
                    val regs = r.u16(m.codeOff)
                    val insnsSize = r.i32(m.codeOff + 12).coerceIn(0, 4096)
                    appendLine("    .registers $regs")
                    val insnStart = m.codeOff + 16
                    val insns = disassembleDalvik(dex, insnStart, insnsSize)
                    insns.forEach { appendLine("    $it") }
                }
                appendLine(".end method")
                appendLine()
            }
        }
    }

    private fun generateJavaPseudo(
        dex: ParsedDex,
        descriptor: String,
        superDesc: String,
        accessFlags: Int,
        data: ClassData?
    ): String = buildString {
        val fqcn = descriptorToJava(descriptor)
        val pkg = fqcn.substringBeforeLast('.', "")
        val simpleName = fqcn.substringAfterLast('.')
        val superSimple = descriptorToJava(superDesc)

        appendLine("// NOTE: Generated from ${dex.fileName} for inspection.")
        appendLine("// Smali and original resources are the authoritative rebuildable representation.")
        appendLine("// Edits to this .java file are NOT automatically translated back into Smali bytecode.")
        appendLine()
        if (pkg.isNotEmpty()) {
            appendLine("package $pkg;")
            appendLine()
        }
        val kind = when {
            (accessFlags and 0x200) != 0 -> "interface"
            (accessFlags and 0x4000) != 0 -> "enum"
            else -> "class"
        }
        val ext = if (superSimple != "java.lang.Object" && kind == "class") " extends $superSimple" else ""
        appendLine("${formatModifiers(accessFlags)}$kind $simpleName$ext {")
        appendLine()

        if (data != null) {
            for (f in data.staticFields + data.instanceFields) {
                val info = dex.fields.getOrNull(f.fieldIdx) ?: continue
                appendLine("    ${formatModifiers(f.accessFlags)}${descriptorToJava(info.third)} ${info.second};")
            }
            if (data.staticFields.isNotEmpty() || data.instanceFields.isNotEmpty()) appendLine()

            val allMethods = (data.directMethods + data.virtualMethods).take(MAX_METHODS_PER_CLASS)
            for (m in allMethods) {
                val info = dex.methods.getOrNull(m.methodIdx) ?: continue
                val (params, ret) = formatProtoJava(info.third)
                val body = if (m.codeOff > 0 && m.codeOff + 16 <= dex.bytes.size) {
                    val r = BinaryReader(dex.bytes)
                    val insnsSize = r.i32(m.codeOff + 12).coerceIn(0, 4096)
                    extractJavaHints(dex, m.codeOff + 16, insnsSize)
                } else emptyList()

                appendLine("    ${formatModifiers(m.accessFlags)}$ret ${info.second}($params) {")
                if (body.isEmpty()) {
                    appendLine("        // bytecode method (no high-level statements extracted)")
                } else {
                    body.forEach { appendLine("        $it") }
                }
                appendLine("    }")
                appendLine()
            }
        }
        appendLine("}")
    }

    private fun disassembleDalvik(dex: ParsedDex, startOffset: Int, wordCount: Int): List<String> {
        val out = mutableListOf<String>()
        val r = BinaryReader(dex.bytes)
        var i = 0
        while (i < wordCount && out.size < MAX_INSNS_PER_METHOD) {
            val pos = startOffset + i * 2
            if (pos + 2 > dex.bytes.size) break
            val unit = r.u16(pos)
            val op = unit and 0xFF
            val hi = (unit ushr 8) and 0xFF

            when (op) {
                0x00 -> { out.add("nop"); i += 1 }
                0x01 -> { out.add("move v${hi and 0x0F}, v${hi ushr 4}"); i += 1 }
                0x0E -> { out.add("return-void"); i += 1 }
                0x0F -> { out.add("return v$hi"); i += 1 }
                0x11 -> { out.add("return-object v$hi"); i += 1 }
                0x12 -> { out.add("const/4 v${hi and 0x0F}, ${(hi shl 24) shr 28}"); i += 1 }
                0x13 -> { val lit = r.u16(pos + 2).toShort(); out.add("const/16 v$hi, $lit"); i += 2 }
                0x1A -> {
                    val sIdx = r.u16(pos + 2)
                    val s = dex.strings.getOrNull(sIdx)?.replace("\n", "\\n")?.replace("\"", "\\\"") ?: ""
                    out.add("""const-string v$hi, "${s.take(80)}"""")
                    i += 2
                }
                0x1C -> {
                    val tIdx = r.u16(pos + 2)
                    out.add("const-class v$hi, ${dex.types.getOrNull(tIdx) ?: "?"}")
                    i += 2
                }
                0x1F -> {
                    val tIdx = r.u16(pos + 2)
                    out.add("check-cast v$hi, ${dex.types.getOrNull(tIdx) ?: "?"}")
                    i += 2
                }
                0x22 -> {
                    val tIdx = r.u16(pos + 2)
                    out.add("new-instance v$hi, ${dex.types.getOrNull(tIdx) ?: "?"}")
                    i += 2
                }
                0x28 -> { out.add("goto +${hi.toByte()}"); i += 1 }
                in 0x32..0x37 -> {
                    val off = r.u16(pos + 2).toShort()
                    val opName = listOf("if-eq", "if-ne", "if-lt", "if-ge", "if-gt", "if-le")[op - 0x32]
                    out.add("$opName v${hi and 0x0F}, v${hi ushr 4}, :cond_$off")
                    i += 2
                }
                in 0x52..0x5F -> {
                    val fIdx = r.u16(pos + 2)
                    val f = dex.fields.getOrNull(fIdx)
                    val mn = if (op <= 0x58) "iget" else "iput"
                    out.add("$mn v${hi and 0x0F}, v${hi ushr 4}, ${f?.first}->${f?.second}:${f?.third}")
                    i += 2
                }
                in 0x60..0x6D -> {
                    val fIdx = r.u16(pos + 2)
                    val f = dex.fields.getOrNull(fIdx)
                    val mn = if (op <= 0x66) "sget" else "sput"
                    out.add("$mn v$hi, ${f?.first}->${f?.second}:${f?.third}")
                    i += 2
                }
                in 0x6E..0x72 -> {
                    val mIdx = r.u16(pos + 2)
                    val m = dex.methods.getOrNull(mIdx)
                    val mn = listOf("invoke-virtual", "invoke-super", "invoke-direct", "invoke-static", "invoke-interface")[op - 0x6E]
                    out.add("$mn {..}, ${m?.first}->${m?.second}${m?.third}")
                    i += 3
                }
                0x0A, 0x0C -> { out.add("move-result${if (op == 0x0C) "-object" else ""} v$hi"); i += 1 }
                0x27 -> { out.add("throw v$hi"); i += 1 }
                else -> {
                    out.add(String.format(".raw 0x%02x ; word=0x%04x", op, unit))
                    i += opcodeWidth(op)
                }
            }
        }
        return out
    }

    private fun extractJavaHints(dex: ParsedDex, startOffset: Int, wordCount: Int): List<String> {
        val out = mutableListOf<String>()
        val r = BinaryReader(dex.bytes)
        var i = 0
        while (i < wordCount && out.size < 25) {
            val pos = startOffset + i * 2
            if (pos + 2 > dex.bytes.size) break
            val unit = r.u16(pos)
            val op = unit and 0xFF
            when (op) {
                0x1A -> {
                    val s = dex.strings.getOrNull(r.u16(pos + 2))?.replace("\n", "\\n")?.replace("\"", "\\\"")
                    if (!s.isNullOrEmpty()) out.add("""// string ref: "${s.take(64)}"""")
                    i += 2
                }
                0x22 -> {
                    val t = dex.types.getOrNull(r.u16(pos + 2))
                    if (t != null) out.add("new ${descriptorToJava(t)}(...);")
                    i += 2
                }
                in 0x6E..0x72 -> {
                    val m = dex.methods.getOrNull(r.u16(pos + 2))
                    if (m != null) {
                        val owner = descriptorToJava(m.first).substringAfterLast('.')
                        out.add("$owner.${m.second}(...);")
                    }
                    i += 3
                }
                0x0E -> { out.add("return;"); i += 1 }
                else -> i += opcodeWidth(op)
            }
        }
        return out
    }

    private fun opcodeWidth(op: Int): Int = when (op) {
        in 0x00..0x01, 0x04, 0x07, in 0x0A..0x12, in 0x1D..0x1E, 0x21, 0x27, 0x28, in 0x7B..0x8F, in 0xB0..0xCF -> 1
        0x02, 0x05, 0x08, 0x13, 0x15, 0x16, 0x19, 0x1A, 0x1C, 0x1F, 0x20, 0x22, 0x23, 0x29, in 0x2D..0x3D,
        in 0x44..0x6D, in 0x90..0xAF, in 0xD0..0xE2 -> 2
        0x03, 0x06, 0x09, 0x14, 0x17, 0x1B, in 0x24..0x26, 0x2A, 0x2B, 0x2C, in 0x6E..0x78 -> 3
        0x18 -> 5
        else -> 1
    }

    private fun formatModifiers(flags: Int): String = buildString {
        if ((flags and 0x0001) != 0) append("public ")
        if ((flags and 0x0002) != 0) append("private ")
        if ((flags and 0x0004) != 0) append("protected ")
        if ((flags and 0x0008) != 0) append("static ")
        if ((flags and 0x0010) != 0) append("final ")
        if ((flags and 0x0400) != 0) append("abstract ")
    }

    fun descriptorToJava(desc: String): String {
        if (desc.isEmpty()) return "Object"
        if (desc.startsWith("[")) return descriptorToJava(desc.substring(1)) + "[]"
        if (desc.length == 1) return PRIMITIVE_MAP[desc[0]] ?: desc
        return desc.removePrefix("L").removeSuffix(";").replace('/', '.')
    }

    private fun formatProtoJava(proto: String): Pair<String, String> {
        val closeIdx = proto.indexOf(')')
        if (closeIdx < 0) return "" to "void"
        val ret = descriptorToJava(proto.substring(closeIdx + 1))
        val rawParams = proto.substring(1, closeIdx)
        val params = mutableListOf<String>()
        var i = 0
        var argIdx = 0
        while (i < rawParams.length) {
            var arr = ""
            while (i < rawParams.length && rawParams[i] == '[') {
                arr += "[]"
                i++
            }
            if (i >= rawParams.length) break
            val typeStr = if (rawParams[i] == 'L') {
                val semi = rawParams.indexOf(';', i)
                if (semi < 0) break
                val sub = rawParams.substring(i, semi + 1)
                i = semi + 1
                descriptorToJava(sub).substringAfterLast('.') + arr
            } else {
                val ch = rawParams[i++]
                (PRIMITIVE_MAP[ch] ?: "Object") + arr
            }
            params.add("$typeStr arg$argIdx")
            argIdx++
        }
        return params.joinToString(", ") to ret
    }
}
