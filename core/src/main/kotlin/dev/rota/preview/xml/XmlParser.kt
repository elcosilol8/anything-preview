package dev.rota.preview.xml

/**
 * A small, dependency-free XML parser written for layout preview.
 *
 * It implements the subset of XML 1.0 that Android layout and values files
 * actually use: elements, attributes (single or double quoted), text,
 * CDATA sections, comments, processing instructions, an optional XML
 * declaration and DOCTYPE, namespace prefixes (kept, not resolved beyond
 * recording `xmlns` declarations), and the predefined plus numeric character
 * entities. It is not a validating parser and does no DTD processing.
 *
 * Every element and attribute carries a [SourceSpan] so later stages can
 * point diagnostics at the exact source location.
 */

public data class XmlAttribute(
    public val qualifiedName: String,
    public val prefix: String?,
    public val localName: String,
    public val value: String,
    public val span: SourceSpan,
) {
    override fun toString(): String = "$qualifiedName=\"$value\""
}

public data class XmlElement(
    public val qualifiedName: String,
    public val prefix: String?,
    public val localName: String,
    public val attributes: List<XmlAttribute>,
    public val children: List<XmlElement>,
    /** Concatenated, entity-decoded character data directly inside this element. */
    public val text: String,
    /** `xmlns` / `xmlns:prefix` declarations made on this element. */
    public val namespaceDeclarations: Map<String, String>,
    public val span: SourceSpan,
) {
    /** First attribute with [localName], preferring [prefix] when given. */
    public fun attribute(localName: String, prefix: String? = null): XmlAttribute? =
        attributes.firstOrNull { it.localName == localName && (prefix == null || it.prefix == prefix) }
            ?: attributes.firstOrNull { it.localName == localName }

    public fun attributeValue(localName: String, prefix: String? = null): String? = attribute(localName, prefix)?.value

    override fun toString(): String =
        "<$qualifiedName ${attributes.joinToString(" ")}>${children.size} children</$qualifiedName>"
}

public data class XmlDocument(public val root: XmlElement, public val encoding: String?)

public object XmlParser {

    public fun parse(source: String): PreviewResult<XmlDocument> {
        val cursor = Cursor(source)
        return try {
            cursor.parseDocument()
        } catch (failure: ParseFailure) {
            PreviewResult.Failure(listOf(failure.diagnostic))
        }
    }

    private class ParseFailure(val diagnostic: Diagnostic) : RuntimeException(diagnostic.message)

    private class Cursor(private val source: String) {
        private var pos: Int = 0
        private var encoding: String? = null

        private val eof: Boolean get() = pos >= source.length

        fun parseDocument(): PreviewResult<XmlDocument> {
            skipMisc()
            if (eof) {
                fail(DiagnosticCode.EMPTY_DOCUMENT, "document is empty", pos)
            }
            if (!startsWith("<") || startsWith("</")) {
                fail(DiagnosticCode.XML_MALFORMED, "expected a root element", pos)
            }
            val root = parseElement(depth = 0)
            skipMisc()
            if (!eof) {
                fail(DiagnosticCode.XML_MALFORMED, "unexpected content after the root element", pos)
            }
            return PreviewResult.Success(XmlDocument(root, encoding))
        }

        /** Skips whitespace, comments, processing instructions and DOCTYPE. */
        private fun skipMisc() {
            while (true) {
                skipWhitespace()
                when {
                    startsWith("<?xml") && isBoundary(pos + 5) -> parseXmlDeclaration()
                    startsWith("<!--") -> skipComment()
                    startsWith("<?") -> skipProcessingInstruction()
                    startsWith("<!DOCTYPE") -> skipDoctype()
                    else -> return
                }
            }
        }

        private fun parseXmlDeclaration() {
            val start = pos
            val end = source.indexOf("?>", pos)
            if (end < 0) fail(DiagnosticCode.XML_MALFORMED, "unterminated XML declaration", start)
            val body = source.substring(pos, end)
            encoding = Regex("""encoding\s*=\s*["']([^"']+)["']""").find(body)?.groupValues?.get(1)
            pos = end + 2
        }

        private fun skipComment() {
            val start = pos
            val end = source.indexOf("-->", pos + 4)
            if (end < 0) fail(DiagnosticCode.XML_MALFORMED, "unterminated comment", start)
            pos = end + 3
        }

        private fun skipProcessingInstruction() {
            val start = pos
            val end = source.indexOf("?>", pos + 2)
            if (end < 0) fail(DiagnosticCode.XML_MALFORMED, "unterminated processing instruction", start)
            pos = end + 2
        }

        private fun skipDoctype() {
            val start = pos
            var depth = 0
            while (!eof) {
                when (source[pos]) {
                    '[' -> depth++

                    ']' -> depth--

                    '>' -> if (depth <= 0) {
                        pos++
                        return
                    }
                }
                pos++
            }
            fail(DiagnosticCode.XML_MALFORMED, "unterminated DOCTYPE", start)
        }

        private fun parseElement(depth: Int): XmlElement {
            if (depth > MAX_DEPTH) {
                fail(DiagnosticCode.LIMIT_EXCEEDED, "element nesting deeper than $MAX_DEPTH", pos)
            }
            val start = pos
            expect('<')
            val qualified = parseName()
            val (prefix, local) = splitQualified(qualified)
            val attributes = mutableListOf<XmlAttribute>()
            val seenNames = mutableSetOf<String>()
            val namespaces = linkedMapOf<String, String>()

            while (true) {
                skipWhitespace()
                if (eof) fail(DiagnosticCode.XML_UNCLOSED_TAG, "tag <$qualified> is not closed", start)
                when {
                    startsWith("/>") -> {
                        pos += 2
                        return element(qualified, prefix, local, attributes, emptyList(), "", namespaces, start)
                    }

                    startsWith(">") -> {
                        pos++
                        break
                    }

                    else -> {
                        val attribute = parseAttribute()
                        if (!seenNames.add(attribute.qualifiedName)) {
                            fail(
                                DiagnosticCode.XML_DUPLICATE_ATTRIBUTE,
                                "duplicate attribute '${attribute.qualifiedName}' on <$qualified>",
                                attribute.span.startOffset,
                            )
                        }
                        when {
                            attribute.qualifiedName == "xmlns" -> namespaces[""] = attribute.value
                            attribute.prefix == "xmlns" -> namespaces[attribute.localName] = attribute.value
                            else -> attributes += attribute
                        }
                    }
                }
            }

            val children = mutableListOf<XmlElement>()
            val text = StringBuilder()
            while (true) {
                if (eof) {
                    fail(DiagnosticCode.XML_UNCLOSED_TAG, "element <$qualified> is not closed", start)
                }
                when {
                    startsWith("</") -> {
                        val closeStart = pos
                        pos += 2
                        val closing = parseName()
                        skipWhitespace()
                        if (eof || source[pos] != '>') {
                            fail(DiagnosticCode.XML_MALFORMED, "expected '>' to close </$closing>", pos)
                        }
                        pos++
                        if (closing != qualified) {
                            fail(
                                DiagnosticCode.XML_MISMATCHED_TAG,
                                "closing tag </$closing> does not match <$qualified>",
                                closeStart,
                            )
                        }
                        return element(
                            qualified,
                            prefix,
                            local,
                            attributes,
                            children,
                            text.toString(),
                            namespaces,
                            start,
                        )
                    }

                    startsWith("<!--") -> skipComment()

                    startsWith("<![CDATA[") -> text.append(parseCdata())

                    startsWith("<?") -> skipProcessingInstruction()

                    startsWith("<!") -> fail(DiagnosticCode.XML_MALFORMED, "unexpected markup declaration", pos)

                    startsWith("<") -> children += parseElement(depth + 1)

                    else -> text.append(parseText())
                }
            }
        }

        private fun element(
            qualified: String,
            prefix: String?,
            local: String,
            attributes: List<XmlAttribute>,
            children: List<XmlElement>,
            text: String,
            namespaces: Map<String, String>,
            start: Int,
        ): XmlElement = XmlElement(
            qualifiedName = qualified,
            prefix = prefix,
            localName = local,
            attributes = attributes.toList(),
            children = children,
            text = text,
            namespaceDeclarations = namespaces.toMap(),
            span = span(start, pos),
        )

        private fun parseAttribute(): XmlAttribute {
            val start = pos
            val qualified = parseName()
            skipWhitespace()
            if (eof || source[pos] != '=') {
                fail(DiagnosticCode.XML_MALFORMED, "expected '=' after attribute '$qualified'", pos)
            }
            pos++
            skipWhitespace()
            if (eof || (source[pos] != '"' && source[pos] != '\'')) {
                fail(DiagnosticCode.XML_MALFORMED, "attribute '$qualified' value must be quoted", pos)
            }
            val quote = source[pos]
            pos++
            val value = StringBuilder()
            while (true) {
                if (eof) {
                    fail(DiagnosticCode.XML_MALFORMED, "unterminated value of attribute '$qualified'", start)
                }
                val c = source[pos]
                when {
                    c == quote -> {
                        pos++
                        break
                    }

                    c == '<' -> fail(
                        DiagnosticCode.XML_MALFORMED,
                        "'<' is not allowed in attribute '$qualified' value (use &lt;)",
                        pos,
                    )

                    c == '&' -> value.append(parseEntity())

                    // XML normalizes literal whitespace in attribute values to spaces.
                    c == '\n' || c == '\r' || c == '\t' -> {
                        value.append(' ')
                        pos++
                    }

                    else -> {
                        value.append(c)
                        pos++
                    }
                }
            }
            val (prefix, local) = splitQualified(qualified)
            return XmlAttribute(qualified, prefix, local, value.toString(), span(start, pos))
        }

        private fun parseText(): String {
            val out = StringBuilder()
            while (!eof && source[pos] != '<') {
                if (source[pos] == '&') {
                    out.append(parseEntity())
                } else {
                    out.append(source[pos])
                    pos++
                }
            }
            return out.toString()
        }

        private fun parseCdata(): String {
            val start = pos
            pos += "<![CDATA[".length
            val end = source.indexOf("]]>", pos)
            if (end < 0) fail(DiagnosticCode.XML_MALFORMED, "unterminated CDATA section", start)
            val body = source.substring(pos, end)
            pos = end + 3
            return body
        }

        private fun parseEntity(): String {
            val start = pos
            val end = source.indexOf(';', pos)
            if (end < 0 || end - pos > MAX_ENTITY_LENGTH) {
                fail(DiagnosticCode.XML_BAD_ENTITY, "unterminated entity reference", start)
            }
            val body = source.substring(pos + 1, end)
            pos = end + 1
            return when (body) {
                "amp" -> "&"

                "lt" -> "<"

                "gt" -> ">"

                "quot" -> "\""

                "apos" -> "'"

                else -> {
                    val codePoint = when {
                        body.startsWith("#x") || body.startsWith("#X") ->
                            body.drop(2).toIntOrNull(16)

                        body.startsWith("#") -> body.drop(1).toIntOrNull(10)

                        else -> null
                    }
                    if (codePoint == null || codePoint !in 0..0x10FFFF) {
                        fail(DiagnosticCode.XML_BAD_ENTITY, "unknown entity '&$body;'", start)
                    }
                    String(Character.toChars(codePoint))
                }
            }
        }

        private fun parseName(): String {
            val start = pos
            if (eof || !isNameStart(source[pos])) {
                fail(DiagnosticCode.XML_MALFORMED, "expected an element or attribute name", pos)
            }
            pos++
            while (!eof && isNameChar(source[pos])) pos++
            return source.substring(start, pos)
        }

        private fun isNameStart(c: Char): Boolean = c.isLetter() || c == '_' || c == ':'

        private fun isNameChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_' || c == ':' || c == '-' || c == '.'

        private fun splitQualified(qualified: String): Pair<String?, String> {
            val colon = qualified.indexOf(':')
            return if (colon <= 0) {
                null to qualified
            } else {
                qualified.substring(0, colon) to qualified.substring(colon + 1)
            }
        }

        private fun startsWith(prefix: String): Boolean = source.startsWith(prefix, pos)

        private fun isBoundary(index: Int): Boolean =
            index >= source.length || source[index].isWhitespace() || source[index] == '?'

        private fun skipWhitespace() {
            while (!eof && source[pos].isWhitespace()) pos++
        }

        private fun expect(c: Char) {
            if (eof || source[pos] != c) fail(DiagnosticCode.XML_MALFORMED, "expected '$c'", pos)
            pos++
        }

        private fun span(start: Int, end: Int): SourceSpan {
            var line = 1
            var column = 1
            var i = 0
            while (i < start && i < source.length) {
                if (source[i] == '\n') {
                    line++
                    column = 1
                } else {
                    column++
                }
                i++
            }
            return SourceSpan(start, end, line, column)
        }

        private fun fail(code: DiagnosticCode, message: String, offset: Int): Nothing = throw ParseFailure(
            Diagnostic(
                Severity.ERROR,
                code,
                message,
                span(offset.coerceIn(0, source.length), offset.coerceIn(0, source.length)),
            ),
        )

        private companion object {
            const val MAX_DEPTH = 256
            const val MAX_ENTITY_LENGTH = 12
        }
    }
}
