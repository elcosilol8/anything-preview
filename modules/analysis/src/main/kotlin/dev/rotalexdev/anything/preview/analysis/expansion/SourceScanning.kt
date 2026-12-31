package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.SourceSpan

/*
 * Source scanning helpers shared by rules: line indexing, a tolerant XML
 * tag/attribute scanner, Kotlin comment/string masking (so pattern rules do
 * not fire inside literals), import extraction and brace matching. These
 * are lexical tools, not parsers; rules that need real syntax should say so
 * in their descriptor and stay conservative.
 */

/** Maps offsets to 1-based line/column and back. */
public class LineIndex(text: String) {
    private val lineStarts: IntArray
    public val lineCount: Int
    public val textLength: Int = text.length

    init {
        val starts = ArrayList<Int>()
        starts.add(0)
        for (index in text.indices) {
            if (text[index] == '\n' && index + 1 < text.length) {
                starts.add(index + 1)
            }
        }
        lineStarts = starts.toIntArray()
        lineCount = starts.size
    }

    public fun lineOf(offset: Int): Int {
        var low = 0
        var high = lineStarts.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (lineStarts[mid] <= offset) low = mid else high = mid - 1
        }
        return low + 1
    }

    public fun columnOf(offset: Int): Int = offset - lineStarts[lineOf(offset) - 1] + 1

    public fun offsetOf(line: Int, column: Int): Int {
        val index = (line - 1).coerceIn(0, lineStarts.size - 1)
        return lineStarts[index] + (column - 1).coerceAtLeast(0)
    }

    public fun lineStart(line: Int): Int = lineStarts[(line - 1).coerceIn(0, lineStarts.size - 1)]
}

/** One XML attribute with spans for value replacement fixes. */
public data class XmlAttr(
    public val name: String,
    public val value: String,
    public val nameStart: Int,
    public val valueStart: Int,
    public val valueEnd: Int,
    public val quote: Char,
)

/** One XML start/empty tag. End tags are reported with [isEndTag]. */
public data class XmlTag(
    public val name: String,
    public val start: Int,
    public val end: Int,
    public val attributes: List<XmlAttr>,
    public val selfClosing: Boolean,
    public val isEndTag: Boolean,
) {
    public val localName: String get() = name.substringAfterLast(':')

    public fun attr(name: String): XmlAttr? =
        attributes.firstOrNull { it.name == name || it.name.substringAfterLast(':') == name }

    public fun attrValue(name: String): String? = attr(name)?.value

    public fun hasAttr(name: String): Boolean = attr(name) != null

    public fun span(file: AnalysisFile): SourceSpan = file.span(start, end)

    /** Offset where a new attribute can be inserted (before `>` or `/>`). */
    public val attributeInsertOffset: Int
        get() = if (selfClosing) end - 2 else end - 1
}

public object XmlScanner {
    /** All tags in [text], in order. Comments, PIs and CDATA are skipped. */
    public fun tags(text: String): List<XmlTag> {
        val result = ArrayList<XmlTag>()
        var index = 0
        while (index < text.length) {
            val open = text.indexOf('<', index)
            if (open < 0) break
            when {
                text.startsWith("<!--", open) -> {
                    val close = text.indexOf("-->", open + 4)
                    index = if (close < 0) text.length else close + 3
                }
                text.startsWith("<![CDATA[", open) -> {
                    val close = text.indexOf("]]>", open + 9)
                    index = if (close < 0) text.length else close + 3
                }
                text.startsWith("<?", open) -> {
                    val close = text.indexOf("?>", open + 2)
                    index = if (close < 0) text.length else close + 2
                }
                text.startsWith("<!", open) -> {
                    val close = text.indexOf('>', open + 2)
                    index = if (close < 0) text.length else close + 1
                }
                else -> {
                    val tag = parseTag(text, open)
                    if (tag == null) {
                        index = open + 1
                    } else {
                        result.add(tag)
                        index = tag.end
                    }
                }
            }
        }
        return result
    }

    private fun parseTag(text: String, open: Int): XmlTag? {
        var cursor = open + 1
        var isEndTag = false
        if (cursor < text.length && text[cursor] == '/') {
            isEndTag = true
            cursor++
        }
        val nameStart = cursor
        while (cursor < text.length &&
            (text[cursor].isLetterOrDigit() || text[cursor] in "_-.:")
        ) {
            cursor++
        }
        if (cursor == nameStart) return null
        val name = text.substring(nameStart, cursor)
        val attributes = ArrayList<XmlAttr>()
        var selfClosing = false
        while (cursor < text.length) {
            while (cursor < text.length && text[cursor].isWhitespace()) cursor++
            if (cursor >= text.length) return null
            when {
                text.startsWith("/>", cursor) -> {
                    selfClosing = true
                    cursor += 2
                    return XmlTag(name, open, cursor, attributes, selfClosing, isEndTag)
                }
                text[cursor] == '>' -> {
                    cursor++
                    return XmlTag(name, open, cursor, attributes, selfClosing, isEndTag)
                }
                else -> {
                    val attr = parseAttribute(text, cursor) ?: return null
                    attributes.add(attr.first)
                    cursor = attr.second
                }
            }
        }
        return null
    }

    private fun parseAttribute(text: String, start: Int): Pair<XmlAttr, Int>? {
        var cursor = start
        while (cursor < text.length &&
            (text[cursor].isLetterOrDigit() || text[cursor] in "_-.:")
        ) {
            cursor++
        }
        if (cursor == start) return null
        val name = text.substring(start, cursor)
        while (cursor < text.length && text[cursor].isWhitespace()) cursor++
        if (cursor >= text.length || text[cursor] != '=') {
            return XmlAttr(name, "", start, cursor, cursor, '"') to cursor
        }
        cursor++
        while (cursor < text.length && text[cursor].isWhitespace()) cursor++
        if (cursor >= text.length || (text[cursor] != '"' && text[cursor] != '\'')) {
            return null
        }
        val quote = text[cursor]
        val valueStart = cursor + 1
        val valueEnd = text.indexOf(quote, valueStart)
        if (valueEnd < 0) return null
        val value = text.substring(valueStart, valueEnd)
        return XmlAttr(name, value, start, valueStart, valueEnd, quote) to valueEnd + 1
    }

    /** Start tags (not end tags) with the given local [name]. */
    public fun tagsNamed(text: String, name: String): List<XmlTag> =
        tags(text).filter { !it.isEndTag && it.localName == name }

    /** Nesting depth of the tag at [tagIndex] within [tags]. */
    public fun depthAt(tags: List<XmlTag>, tagIndex: Int): Int {
        var depth = 0
        for (index in 0 until tagIndex) {
            val tag = tags[index]
            if (tag.isEndTag) {
                depth = maxOf(0, depth - 1)
            } else if (!tag.selfClosing) {
                depth++
            }
        }
        return depth
    }

    /** Maximum element nesting depth in [text]. */
    public fun maxDepth(text: String): Int {
        val all = tags(text)
        var depth = 0
        var max = 0
        for (tag in all) {
            if (tag.isEndTag) {
                depth = maxOf(0, depth - 1)
            } else if (!tag.selfClosing) {
                depth++
                max = maxOf(max, depth)
            }
        }
        return max
    }

    /** Values of `android:id` / `id` attributes, without the `@+id/` prefix. */
    public fun declaredIds(text: String): List<Pair<String, XmlTag>> = tags(text).mapNotNull { tag ->
        val value = tag.attrValue("id") ?: return@mapNotNull null
        val id = value.removePrefix("@+id/").removePrefix("@id/")
        id to tag
    }

    /** Resource references like `@string/app_name` found in attribute values. */
    public fun resourceReferences(text: String): List<String> {
        val pattern = Regex("""@\+?([a-z]+)/([A-Za-z0-9_]+)""")
        return pattern.findAll(text).map { it.value }.distinct().toList()
    }
}

/** Lexical helpers for Kotlin sources. */
public object KotlinScanner {
    /**
     * Returns [text] with comments and string/char literal contents replaced
     * by spaces (newlines preserved), so pattern rules only see code.
     */
    public fun masked(text: String): String {
        val out = text.toCharArray()
        var index = 0
        while (index < text.length) {
            index = when {
                text.startsWith("//", index) -> maskLineComment(text, out, index)
                text.startsWith("/*", index) -> maskBlockComment(text, out, index)
                text.startsWith("\"\"\"", index) -> maskRawString(text, out, index)
                text[index] == '"' || text[index] == '\'' ->
                    maskQuoted(text, out, index)
                else -> index + 1
            }
        }
        return String(out)
    }

    private fun maskRange(text: String, out: CharArray, from: Int, until: Int) {
        for (cursor in from until until) {
            if (text[cursor] != '\n') out[cursor] = ' '
        }
    }

    private fun maskLineComment(text: String, out: CharArray, index: Int): Int {
        var cursor = index
        while (cursor < text.length && text[cursor] != '\n') cursor++
        maskRange(text, out, index, cursor)
        return cursor
    }

    private fun maskBlockComment(text: String, out: CharArray, index: Int): Int {
        var depth = 1
        var cursor = index + 2
        while (cursor < text.length && depth > 0) {
            when {
                text.startsWith("/*", cursor) -> {
                    depth++
                    cursor += 2
                }
                text.startsWith("*/", cursor) -> {
                    depth--
                    cursor += 2
                }
                else -> cursor++
            }
        }
        maskRange(text, out, index, cursor)
        return cursor
    }

    private fun maskRawString(text: String, out: CharArray, index: Int): Int {
        val close = text.indexOf("\"\"\"", index + 3)
        val end = if (close < 0) text.length else close + 3
        maskRange(text, out, index, end)
        return end
    }

    private fun maskQuoted(text: String, out: CharArray, index: Int): Int {
        val quote = text[index]
        var cursor = index + 1
        while (cursor < text.length &&
            text[cursor] != quote &&
            text[cursor] != '\n'
        ) {
            cursor += if (text[cursor] == '\\' &&
                cursor + 1 < text.length
            ) {
                2
            } else {
                1
            }
        }
        if (cursor < text.length && text[cursor] == quote) cursor++
        maskRange(text, out, index, cursor)
        return cursor
    }

    /** Imported fully-qualified names, in order, without aliases. */
    public fun imports(text: String): List<String> = text.lines()
        .map { it.trim() }
        .filter { it.startsWith("import ") }
        .map { it.removePrefix("import ").substringBefore(" as ").trim() }

    /** Package declaration, or null. */
    public fun packageName(text: String): String? = text.lines()
        .map { it.trim() }
        .firstOrNull { it.startsWith("package ") }
        ?.removePrefix("package ")?.trim()

    /** Names of declared functions (lexical approximation). */
    public fun functionNames(text: String): List<String> {
        val pattern = Regex("""\bfun\s+(?:<[^>]+>\s+)?(?:[A-Za-z_][\w.]*\.)?([A-Za-z_]\w*)\s*\(""")
        return pattern.findAll(masked(text)).map { it.groupValues[1] }.toList()
    }

    /** Names of declared classes/objects/interfaces/enums. */
    public fun typeNames(text: String): List<String> {
        val pattern = Regex("""\b(?:class|object|interface|enum class)\s+([A-Za-z_]\w*)""")
        return pattern.findAll(masked(text)).map { it.groupValues[1] }.toList()
    }

    /** Brace depth at [offset] in masked code. */
    public fun braceDepthAt(maskedText: String, offset: Int): Int {
        var depth = 0
        for (index in 0 until minOf(offset, maskedText.length)) {
            when (maskedText[index]) {
                '{' -> depth++
                '}' -> depth = maxOf(0, depth - 1)
            }
        }
        return depth
    }

    /** Offset of the closing brace matching the opening brace at [openOffset]. */
    public fun matchingBrace(maskedText: String, openOffset: Int): Int {
        var depth = 0
        for (index in openOffset until maskedText.length) {
            when (maskedText[index]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return -1
    }

    /** Annotation names used in the file, without `@` or arguments. */
    public fun annotations(text: String): List<String> {
        val pattern = Regex("""@([A-Za-z_][\w.]*)""")
        return pattern.findAll(masked(text)).map { it.groupValues[1] }.toList()
    }
}

/** Regex match with span, for rule implementations. */
public data class TextMatch(
    public val value: String,
    public val start: Int,
    public val end: Int,
    public val groups: List<String>,
) {
    public fun span(file: AnalysisFile): SourceSpan = file.span(start, end)

    public fun group(index: Int): String = groups.getOrElse(index) { "" }
}

public object TextSearch {
    public fun findAll(text: String, pattern: Regex): List<TextMatch> = pattern.findAll(text).map { match ->
        TextMatch(
            value = match.value,
            start = match.range.first,
            end = match.range.last + 1,
            groups = match.groupValues,
        )
    }.toList()

    public fun findAllInCode(file: AnalysisFile, pattern: Regex): List<TextMatch> =
        findAll(KotlinScanner.masked(file.text), pattern)

    public fun countOccurrences(text: String, needle: String): Int {
        if (needle.isEmpty()) return 0
        var count = 0
        var index = text.indexOf(needle)
        while (index >= 0) {
            count++
            index = text.indexOf(needle, index + needle.length)
        }
        return count
    }

    /** Lines with their 1-based numbers, for line-oriented rules. */
    public fun numberedLines(text: String): List<Pair<Int, String>> =
        text.lines().mapIndexed { index, line -> index + 1 to line }
}
