package com.example.editors

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.models.EditorFileKind
import com.example.ui.theme.IdeSyntaxColors

object SyntaxHighlighter {
    private val JAVA_KEYWORDS = Regex(
        """\b(package|import|public|private|protected|static|final|abstract|class|interface|enum|extends|implements|new|return|if|else|for|while|do|switch|case|default|break|continue|try|catch|finally|throw|throws|void|boolean|byte|short|char|int|long|float|double|null|true|false|this|super|instanceof|synchronized|volatile|transient|native|fun|val|var|object|data|when)\b"""
    )
    private val SMALI_DIRECTIVES = Regex("""\.[a-zA-Z0-9_-]+""")
    private val SMALI_OPCODES = Regex(
        """\b(const-string|const-class|const/4|const/16|const|invoke-virtual|invoke-super|invoke-direct|invoke-static|invoke-interface|move-result-object|move-result|move|return-void|return-object|return|new-instance|check-cast|iget|iput|sget|sput|if-eq|if-ne|if-lt|if-ge|if-gt|if-le|goto|nop|throw)\b"""
    )
    private val SMALI_REGS = Regex("""\b([vp]\d+)\b""")
    private val STRING_REGEX = Regex(""""(\\.|[^"\\])*"""")
    private val NUMBER_REGEX = Regex("""\b(0x[0-9a-fA-F]+|\d+(\.\d+)?[fFdDlL]?)\b""")
    private val ANNOTATION_REGEX = Regex("""@[A-Za-z_][A-Za-z0-9_]*""")
    private val XML_TAG_REGEX = Regex("""</?[A-Za-z0-9_.:-]+|/?>""")
    private val XML_ATTR_REGEX = Regex("""\b([A-Za-z0-9_.:-]+)(?=\s*=)""")
    private val LINE_COMMENT_REGEX = Regex("""//.*$""", RegexOption.MULTILINE)
    private val HASH_COMMENT_REGEX = Regex("""#.*$""", RegexOption.MULTILINE)
    private val XML_COMMENT_REGEX = Regex("""<!--[\s\S]*?-->""")
    private val TYPE_REGEX = Regex("""\b[A-Z][A-Za-z0-9_]*\b""")

    fun highlight(
        text: String,
        kind: EditorFileKind,
        colors: IdeSyntaxColors,
        searchQuery: String = ""
    ): AnnotatedString = buildAnnotatedString {
        append(text)
        // Skip expensive full-doc regex spans on large files to maintain 60fps editor responsiveness
        if (text.length > 25_000) return@buildAnnotatedString

        fun apply(regex: Regex, style: SpanStyle) {
            regex.findAll(text).forEach { m ->
                addStyle(style, m.range.first, m.range.last + 1)
            }
        }

        when (kind) {
            EditorFileKind.JAVA, EditorFileKind.GRADLE -> {
                apply(TYPE_REGEX, SpanStyle(color = colors.typeName))
                apply(NUMBER_REGEX, SpanStyle(color = colors.number))
                apply(JAVA_KEYWORDS, SpanStyle(color = colors.keyword, fontWeight = FontWeight.SemiBold))
                apply(ANNOTATION_REGEX, SpanStyle(color = colors.annotation))
                apply(STRING_REGEX, SpanStyle(color = colors.stringLiteral))
                apply(LINE_COMMENT_REGEX, SpanStyle(color = colors.comment))
            }
            EditorFileKind.SMALI -> {
                apply(NUMBER_REGEX, SpanStyle(color = colors.number))
                apply(SMALI_DIRECTIVES, SpanStyle(color = colors.typeName, fontWeight = FontWeight.SemiBold))
                apply(SMALI_OPCODES, SpanStyle(color = colors.smaliOpcode, fontWeight = FontWeight.Medium))
                apply(SMALI_REGS, SpanStyle(color = colors.smaliRegister))
                apply(STRING_REGEX, SpanStyle(color = colors.stringLiteral))
                apply(HASH_COMMENT_REGEX, SpanStyle(color = colors.comment))
            }
            EditorFileKind.XML -> {
                apply(XML_ATTR_REGEX, SpanStyle(color = colors.xmlAttr))
                apply(XML_TAG_REGEX, SpanStyle(color = colors.xmlTag, fontWeight = FontWeight.Medium))
                apply(STRING_REGEX, SpanStyle(color = colors.stringLiteral))
                apply(XML_COMMENT_REGEX, SpanStyle(color = colors.comment))
            }
            EditorFileKind.JSON -> {
                apply(NUMBER_REGEX, SpanStyle(color = colors.number))
                apply(Regex("""\b(true|false|null)\b"""), SpanStyle(color = colors.keyword))
                apply(STRING_REGEX, SpanStyle(color = colors.stringLiteral))
                apply(Regex(""""[^"]*"(?=\s*:)"""), SpanStyle(color = colors.xmlAttr, fontWeight = FontWeight.Medium))
            }
            EditorFileKind.PROPERTIES -> {
                apply(Regex("""^[A-Za-z0-9._-]+""", RegexOption.MULTILINE), SpanStyle(color = colors.xmlAttr))
                apply(HASH_COMMENT_REGEX, SpanStyle(color = colors.comment))
            }
            else -> {
                apply(STRING_REGEX, SpanStyle(color = colors.stringLiteral))
                apply(NUMBER_REGEX, SpanStyle(color = colors.number))
            }
        }

        if (searchQuery.isNotBlank()) {
            val lowerText = text.lowercase()
            val lowerQ = searchQuery.lowercase()
            var idx = lowerText.indexOf(lowerQ)
            while (idx >= 0) {
                addStyle(SpanStyle(background = colors.searchMatchBg), idx, idx + searchQuery.length)
                idx = lowerText.indexOf(lowerQ, idx + searchQuery.length)
            }
        }
    }

    fun detectBracketMatch(text: String, cursor: Int): String? {
        if (text.isEmpty()) return null
        val pairs = mapOf('{' to '}', '(' to ')', '[' to ']', '<' to '>')
        val close = mapOf('}' to '{', ')' to '(', ']' to '[', '>' to '<')
        val pos = cursor.coerceIn(0, text.lastIndex)
        val ch = text[pos]
        if (ch in pairs) return "Bracket '$ch' paired with '${pairs[ch]}'"
        if (ch in close) return "Bracket '$ch' paired with '${close[ch]}'"
        return null
    }

    fun computeSimpleDiffLines(original: String, modified: String): List<Pair<Char, String>> {
        val oLines = original.lines()
        val mLines = modified.lines()
        val max = maxOf(oLines.size, mLines.size).coerceAtMost(200)
        val out = mutableListOf<Pair<Char, String>>()
        for (i in 0 until max) {
            val o = oLines.getOrNull(i)
            val m = mLines.getOrNull(i)
            when {
                o == m && o != null -> out.add(' ' to o)
                o != null && m == null -> out.add('-' to o)
                o == null && m != null -> out.add('+' to m)
                o != m -> {
                    if (o != null) out.add('-' to o)
                    if (m != null) out.add('+' to m)
                }
            }
        }
        return out
    }
}
