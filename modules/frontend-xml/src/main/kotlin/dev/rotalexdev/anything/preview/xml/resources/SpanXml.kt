package dev.rotalexdev.anything.preview.xml.resources

/*
 * Span-tracking XML reader for resource files (`res/values*`, `res/drawable*`,
 * layouts). Deliberately small and non-throwing: malformed input yields
 * [ResDiagnostic]s plus whatever tree could be recovered, because a preview
 * must degrade, never break (decision 10A). Every element and attribute keeps
 * its exact source span so diagnostics and quick fixes can point at — and
 * edit — the real text.
 *
 * Why not a library: the repo's module convention is zero mandatory
 * dependencies; kxml2/XmlPullParser give line/column but not attribute value
 * spans (needed for quick-fix edits), and AAPT2 / AGP's ResourceMerger are a
 * native binary / Gradle-coupled Java stack, not embeddable Kotlin. The
 * grammar needed here (elements, attributes, text, comments, CDATA, entity
 * references) is small; namespaces are kept as raw prefixes, which is all
 * resource linking needs.
 */

/** Half-open `[start, end)` range in one file; line/column are 1-based. */
public data class ResSpan(
    public val file: String,
    public val start: Int,
    public val end: Int,
    public val line: Int,
    public val column: Int,
) {
    init {
        require(start >= 0 && end >= start) { "invalid span $start..$end" }
        require(line >= 1 && column >= 1) { "line/column are 1-based" }
    }

    public val length: Int get() = end - start
    override fun toString(): String = "$file:$line:$column"

    public companion object {
        public fun of(file: String, text: String, start: Int, end: Int): ResSpan {
            val s = start.coerceIn(0, text.length)
            val e = end.coerceIn(s, text.length)
            var line = 1
            var lineStart = 0
            for (i in 0 until s) {
                if (text[i] == '\n') {
                    line++
                    lineStart = i + 1
                }
            }
            return ResSpan(file, s, e, line, s - lineStart + 1)
        }
    }
}

public enum class ResSeverity { INFO, WARNING, ERROR }

/** Resource-pipeline diagnostic as data; converted to IDE diagnostics by the ide package. */
public data class ResDiagnostic(
    public val severity: ResSeverity,
    public val code: String,
    public val message: String,
    public val span: ResSpan? = null,
) {
    override fun toString(): String = "${severity.name.lowercase()} $code${span?.let { " at $it" } ?: ""}: $message"
}

public object ResCodes {
    public const val MALFORMED_XML: String = "xml.malformed"
    public const val UNRESOLVED_RESOURCE: String = "xml.unresolved-resource"
    public const val RESOURCE_CYCLE: String = "xml.resource-cycle"
    public const val DUPLICATE_RESOURCE: String = "xml.duplicate-resource"
    public const val DUPLICATE_ID: String = "xml.duplicate-id"
    public const val UNRESOLVED_THEME_ATTR: String = "xml.unresolved-theme-attr"
    public const val UNRESOLVED_STYLE_PARENT: String = "xml.unresolved-style-parent"
    public const val INVALID_QUALIFIER: String = "xml.invalid-qualifier"
    public const val INVALID_VALUE: String = "xml.invalid-value"
    public const val UNKNOWN_TAG: String = "xml.unknown-tag"
    public const val UNKNOWN_DRAWABLE: String = "xml.unknown-drawable"
    public const val TYPE_MISMATCH: String = "xml.resource-type-mismatch"
    public const val MISSING_NAME: String = "xml.missing-name"
    public const val SHADOWED_RESOURCE: String = "xml.shadowed-resource"
}

public data class XmlAttr(
    /** Raw qualified name, e.g. `android:text`, `app:layout_constraintTop_toTopOf`, `name`. */
    public val name: String,
    public val value: String,
    /** Span of the whole `name="value"` (or bare name). */
    public val span: ResSpan,
    /** Span of the value inside the quotes; quick fixes replace exactly this. */
    public val valueSpan: ResSpan,
) {
    public val prefix: String? get() = name.substringBefore(':', "").ifEmpty { null }
    public val localName: String get() = name.substringAfter(':')
}

public data class XmlElement(
    public val name: String,
    public val attrs: List<XmlAttr>,
    public val children: List<XmlElement>,
    /** Concatenated direct text content, entity-decoded, untrimmed. */
    public val text: String,
    /** Span of the start tag `<name ...>` (or whole element when self-closing). */
    public val span: ResSpan,
    /** Span of just the tag name inside the start tag; rename fixes edit this. */
    public val nameSpan: ResSpan,
    public val selfClosing: Boolean,
    /** Span of the tag name in `</name>`; null when self-closing/unclosed. Rename fixes edit both. */
    public val closeNameSpan: ResSpan? = null,
) {
    public val prefix: String? get() = name.substringBefore(':', "").ifEmpty { null }
    public val localName: String get() = name.substringAfter(':')

    public fun attr(local: String): XmlAttr? = attrs.firstOrNull { it.localName == local }
    public fun attrValue(local: String): String? = attr(local)?.value
    public fun child(local: String): XmlElement? = children.firstOrNull { it.localName == local }
    public fun childrenNamed(local: String): List<XmlElement> = children.filter { it.localName == local }

    public fun walk(): Sequence<XmlElement> = sequence {
        yield(this@XmlElement)
        for (c in children) yieldAll(c.walk())
    }
}

public data class XmlDocument(
    public val file: String,
    public val source: String,
    public val root: XmlElement?,
    public val diagnostics: List<ResDiagnostic>,
) {
    public val isUsable: Boolean get() = root != null
}

public object SpanXml {

    public fun parse(file: String, source: String): XmlDocument {
        val p = Parser(file, source)
        return p.parseDocument()
    }

    /** Decodes the five predefined entities plus numeric character references. */
    public fun decodeEntities(raw: String): String {
        if ('&' !in raw) return raw
        val out = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '&') {
                val semi = raw.indexOf(';', i)
                if (semi in (i + 1)..(i + 12)) {
                    val body = raw.substring(i + 1, semi)
                    val decoded: Char? = when (body) {
                        "amp" -> '&';
                        "lt" -> '<';
                        "gt" -> '>';
                        "quot" -> '"';
                        "apos" -> '\''
                        else -> when {
                            body.startsWith("#x") || body.startsWith("#X") ->
                                body.drop(2).toIntOrNull(16)?.toChar()
                            body.startsWith("#") -> body.drop(1).toIntOrNull()?.toChar()
                            else -> null
                        }
                    }
                    if (decoded != null) {
                        out.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            out.append(c)
            i++
        }
        return out.toString()
    }

    private class Parser(private val file: String, private val src: String) {
        private var pos = 0
        private val diags = mutableListOf<ResDiagnostic>()

        private fun span(start: Int, end: Int): ResSpan = ResSpan.of(file, src, start, end)
        private fun error(message: String, start: Int, end: Int = start + 1) {
            diags +=
                ResDiagnostic(ResSeverity.ERROR, ResCodes.MALFORMED_XML, message, span(start, minOf(end, src.length)))
        }

        fun parseDocument(): XmlDocument {
            skipMisc()
            if (pos >= src.length) {
                error("empty document", 0)
                return XmlDocument(file, src, null, diags)
            }
            val root = parseElement()
            skipMisc()
            if (pos < src.length) error("content after root element", pos)
            return XmlDocument(file, src, root, diags)
        }

        private fun skipMisc() {
            while (pos < src.length) {
                when {
                    src[pos].isWhitespace() -> pos++
                    src.startsWith("<?", pos) -> skipUntil("?>", "processing instruction")
                    src.startsWith("<!--", pos) -> skipUntil("-->", "comment")
                    src.startsWith("<!DOCTYPE", pos) -> skipUntil(">", "doctype")
                    else -> return
                }
            }
        }

        private fun skipUntil(end: String, what: String) {
            val idx = src.indexOf(end, pos)
            if (idx < 0) {
                error("unterminated $what", pos)
                pos = src.length
            } else {
                pos = idx + end.length
            }
        }

        private fun parseName(): String {
            val start = pos
            while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] in "_-.:@+")) pos++
            return src.substring(start, pos)
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun parseElement(): XmlElement? {
            val tagStart = pos
            if (pos >= src.length || src[pos] != '<') {
                error("expected '<'", pos)
                return null
            }
            pos++ // '<'
            val nameStart = pos
            val name = parseName()
            if (name.isEmpty()) {
                error("expected element name", pos)
                return null
            }
            val nameSpan = span(nameStart, pos)
            val attrs = mutableListOf<XmlAttr>()
            val seen = mutableSetOf<String>()
            var selfClosing = false
            while (true) {
                skipWs()
                if (pos >= src.length) {
                    error("unterminated start tag <$name>", tagStart)
                    break
                }
                if (src.startsWith("/>", pos)) {
                    pos += 2
                    selfClosing = true
                    break
                }
                if (src[pos] == '>') {
                    pos++
                    break
                }
                val attrStart = pos
                val attrName = parseName()
                if (attrName.isEmpty()) {
                    error("expected attribute name in <$name>", pos)
                    pos++
                    continue
                }
                skipWs()
                var value = ""
                var valueSpan = span(pos, pos)
                if (pos < src.length && src[pos] == '=') {
                    pos++
                    skipWs()
                    if (pos < src.length && (src[pos] == '"' || src[pos] == '\'')) {
                        val quote = src[pos]
                        pos++
                        val vStart = pos
                        val vEnd = src.indexOf(quote, pos)
                        if (vEnd < 0) {
                            error("unterminated value of attribute '$attrName'", vStart)
                            value = decodeEntities(src.substring(vStart))
                            valueSpan = span(vStart, src.length)
                            pos = src.length
                        } else {
                            value = decodeEntities(src.substring(vStart, vEnd))
                            valueSpan = span(vStart, vEnd)
                            pos = vEnd + 1
                        }
                    } else {
                        error("attribute '$attrName' value must be quoted", pos)
                    }
                }
                if (!seen.add(attrName)) {
                    diags += ResDiagnostic(
                        ResSeverity.WARNING,
                        ResCodes.MALFORMED_XML,
                        "duplicate attribute '$attrName' on <$name>; first value wins",
                        span(attrStart, pos),
                    )
                } else {
                    attrs += XmlAttr(attrName, value, span(attrStart, pos), valueSpan)
                }
            }
            val startTagSpan = span(tagStart, pos)
            if (selfClosing) return XmlElement(name, attrs, emptyList(), "", startTagSpan, nameSpan, true)

            val children = mutableListOf<XmlElement>()
            val text = StringBuilder()
            while (pos < src.length) {
                when {
                    src.startsWith("</", pos) -> {
                        val closeStart = pos
                        pos += 2
                        val closeNameStart = pos
                        val closeName = parseName()
                        val closeNameSpan = span(closeNameStart, pos)
                        skipWs()
                        if (pos < src.length && src[pos] == '>') pos++
                        if (closeName != name) {
                            error("mismatched closing tag </$closeName> for <$name>", closeStart, pos)
                        }
                        return XmlElement(
                            name,
                            attrs,
                            children,
                            text.toString(),
                            startTagSpan,
                            nameSpan,
                            false,
                            closeNameSpan,
                        )
                    }
                    src.startsWith("<!--", pos) -> skipUntil("-->", "comment")
                    src.startsWith("<![CDATA[", pos) -> {
                        val end = src.indexOf("]]>", pos)
                        if (end <
                            0
                        ) {
                            error("unterminated CDATA", pos)
                            text.append(src.substring(pos + 9))
                            pos = src.length
                        } else {
                            text.append(src.substring(pos + 9, end))
                            pos = end + 3
                        }
                    }
                    src.startsWith("<?", pos) -> skipUntil("?>", "processing instruction")
                    src[pos] == '<' -> parseElement()?.let { children += it }
                    else -> {
                        val next = src.indexOf('<', pos).let { if (it < 0) src.length else it }
                        text.append(decodeEntities(src.substring(pos, next)))
                        pos = next
                    }
                }
            }
            error("unclosed element <$name>", tagStart, tagStart + name.length + 1)
            return XmlElement(name, attrs, children, text.toString(), startTagSpan, nameSpan, false)
        }
    }
}
