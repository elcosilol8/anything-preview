package dev.rotalexdev.anything.preview.frontend.xaml

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/** One attribute of a parsed element; [name] keeps its prefix (`x:Name`, `Grid.Row`). */
internal data class XamlAttribute(val name: String, val value: String, val span: SourceSpan)

/**
 * One parsed element. [name] is the local name without prefix (`StackPanel`
 * for `<controls:StackPanel>`); property elements keep their dotted name
 * (`Grid.RowDefinitions`) so the converter can recognize them. [text] is the
 * decoded character content directly inside the element, trimmed.
 */
internal data class XamlElement(
    val name: String,
    val qualifiedName: String,
    val attributes: List<XamlAttribute>,
    val children: List<XamlElement>,
    val text: String,
    val span: SourceSpan,
) {
    fun attribute(name: String): XamlAttribute? = attributes.firstOrNull { it.name == name }
}

/** A source failure that becomes a [Diagnostic]; never escapes the session. */
internal class XamlSourceException(val diagnostic: Diagnostic) : Exception(diagnostic.message)

/**
 * Deterministic work budget: every charge is a pure function of the source,
 * so the same source always costs the same steps on any machine. Exceeding
 * the budget aborts with `xaml.budget-exceeded` instead of hanging the host.
 */
internal class StepBudget(private val maxSteps: Long) {
    var steps: Long = 0L
        private set

    fun charge(amount: Long) {
        steps += amount
        if (steps > maxSteps) {
            throw XamlSourceException(
                Diagnostic.error(
                    code = "xaml.budget-exceeded",
                    message = "XAML evaluation exceeded its budget of $maxSteps steps",
                    frontendId = XAML_FRONTEND_ID,
                ),
            )
        }
    }
}

internal const val XAML_FRONTEND_ID: String = "xaml"

/** Hard nesting cap, independent of the step budget, so recursion stays bounded. */
internal const val MAX_DEPTH: Int = 100

/**
 * Bounded XML parser written for this frontend (no external code): elements,
 * quoted attributes, self-closing tags, text, CDATA, comments and processing
 * instructions, plus the five predefined entities and numeric character
 * references. `<!DOCTYPE` is rejected outright, so there is no DTD, no
 * external entity and no entity-expansion surface. Malformed input fails
 * with one `xaml.parse-error` diagnostic carrying the source span.
 */
internal class XamlXmlParser(
    private val source: String,
    private val sourceName: String?,
    private val budget: StepBudget,
) {
    private var pos: Int = 0
    private var line: Int = 1
    private var column: Int = 1

    fun parseDocument(): XamlElement {
        // Scanning cost is charged up front, proportional to input size, so a
        // huge document cannot burn unbounded time before the budget trips.
        budget.charge(source.length / CHARS_PER_STEP + 1L)
        if (peek() == '\uFEFF') advance()
        skipMisc()
        if (pos >= source.length) fail("empty XAML document: expected a root element")
        val root = parseElement(depth = 1)
        skipMisc()
        if (pos < source.length) fail("unexpected content after the root element")
        return root
    }

    private fun parseElement(depth: Int): XamlElement {
        if (depth > MAX_DEPTH) fail("element nesting deeper than $MAX_DEPTH levels")
        val start = mark()
        expect('<')
        val qualifiedName = readName() ?: fail("expected an element name after '<'")
        val attributes = readAttributes()
        budget.charge(ELEMENT_COST + attributes.size * ATTRIBUTE_COST)
        if (consume("/>")) {
            return element(qualifiedName, attributes, emptyList(), "", start)
        }
        expect('>')
        val children = mutableListOf<XamlElement>()
        val text = StringBuilder()
        while (true) {
            if (pos >= source.length) fail("unclosed element <$qualifiedName>")
            if (startsWith("</")) {
                advance(2)
                val closing = readName() ?: fail("expected an element name after '</'")
                skipWhitespace()
                expect('>')
                if (closing != qualifiedName) {
                    fail("closing tag </$closing> does not match <$qualifiedName>")
                }
                return element(qualifiedName, attributes, children, text.toString().trim(), start)
            }
            if (startsWith("<!--")) {
                skipComment()
            } else if (startsWith("<![CDATA[")) {
                text.append(readCdata())
            } else if (startsWith("<?")) {
                skipProcessingInstruction()
            } else if (startsWith("<!")) {
                fail("DOCTYPE and other <!...> declarations are not supported")
            } else if (peek() == '<') {
                children += parseElement(depth + 1)
            } else {
                text.append(readText())
            }
        }
    }

    private fun element(
        qualifiedName: String,
        attributes: List<XamlAttribute>,
        children: List<XamlElement>,
        text: String,
        start: Mark,
    ): XamlElement = XamlElement(
        name = qualifiedName.substringAfterLast(':'),
        qualifiedName = qualifiedName,
        attributes = attributes,
        children = children,
        text = text,
        span = spanFrom(start),
    )

    private fun readAttributes(): List<XamlAttribute> {
        val attributes = mutableListOf<XamlAttribute>()
        while (true) {
            skipWhitespace()
            if (pos >= source.length || peek() == '>' || startsWith("/>")) return attributes
            val start = mark()
            val name = readName() ?: fail("expected an attribute name")
            if (attributes.any { it.name == name }) fail("duplicate attribute '$name'")
            skipWhitespace()
            expect('=')
            skipWhitespace()
            val value = readAttributeValue(name)
            attributes += XamlAttribute(name, value, spanFrom(start))
        }
    }

    private fun readAttributeValue(name: String): String {
        val quote = peek() ?: fail("expected a quoted value for attribute '$name'")
        if (quote != '"' && quote != '\'') fail("attribute '$name' value must be quoted")
        advance()
        val value = StringBuilder()
        while (true) {
            val char = peek() ?: fail("unterminated value of attribute '$name'")
            when {
                char == quote -> {
                    advance()
                    return value.toString()
                }
                char == '<' -> fail("'<' is not allowed in the value of attribute '$name'")
                char == '&' -> value.append(readEntity())
                else -> {
                    value.append(char)
                    advance()
                }
            }
        }
    }

    private fun readText(): String {
        val text = StringBuilder()
        while (pos < source.length && peek() != '<') {
            if (peek() == '&') {
                text.append(readEntity())
            } else {
                text.append(peek())
                advance()
            }
        }
        budget.charge(text.length / CHARS_PER_STEP + 1L)
        return text.toString()
    }

    private fun readCdata(): String {
        advance(CDATA_OPEN.length)
        val end = source.indexOf(CDATA_CLOSE, pos)
        if (end < 0) fail("unterminated CDATA section")
        val text = source.substring(pos, end)
        advance(text.length + CDATA_CLOSE.length)
        budget.charge(text.length / CHARS_PER_STEP + 1L)
        return text
    }

    private fun readEntity(): String {
        val start = mark()
        val semicolon = source.indexOf(';', pos)
        if (semicolon < 0 || semicolon - pos > MAX_ENTITY_LENGTH) {
            failAt(start, "unterminated entity reference")
        }
        val body = source.substring(pos + 1, semicolon)
        val decoded = when (body) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> decodeNumericEntity(body) ?: failAt(start, "unknown entity '&$body;'")
        }
        advance(semicolon - pos + 1)
        return decoded
    }

    private fun decodeNumericEntity(body: String): String? {
        val codePoint = when {
            body.startsWith("#x") || body.startsWith("#X") -> body.drop(2).toIntOrNull(16)
            body.startsWith("#") -> body.drop(1).toIntOrNull()
            else -> null
        } ?: return null
        if (codePoint !in 1..MAX_CODE_POINT || codePoint in SURROGATE_RANGE) return null
        return String(Character.toChars(codePoint))
    }

    /** Skips whitespace, comments and processing instructions around the root. */
    private fun skipMisc() {
        while (true) {
            skipWhitespace()
            when {
                startsWith("<!--") -> skipComment()
                startsWith("<?") -> skipProcessingInstruction()
                startsWith("<!") -> fail("DOCTYPE and other <!...> declarations are not supported")
                else -> return
            }
        }
    }

    private fun skipComment() {
        val end = source.indexOf("-->", pos + COMMENT_OPEN.length)
        if (end < 0) fail("unterminated comment")
        advance(end + COMMENT_CLOSE.length - pos)
    }

    private fun skipProcessingInstruction() {
        val end = source.indexOf("?>", pos + 2)
        if (end < 0) fail("unterminated processing instruction")
        advance(end + 2 - pos)
    }

    private fun readName(): String? {
        val start = pos
        while (pos < source.length && isNameChar(source[pos], first = pos == start)) advance()
        return if (pos == start) null else source.substring(start, pos)
    }

    private fun isNameChar(char: Char, first: Boolean): Boolean = char.isLetter() ||
        char == '_' ||
        char == ':' ||
        (!first && (char.isDigit() || char == '-' || char == '.'))

    private fun skipWhitespace() {
        while (pos < source.length && source[pos].isWhitespace()) advance()
    }

    private fun expect(char: Char) {
        if (peek() != char) fail("expected '$char'")
        advance()
    }

    private fun consume(text: String): Boolean {
        if (!startsWith(text)) return false
        advance(text.length)
        return true
    }

    private fun peek(): Char? = source.getOrNull(pos)

    private fun startsWith(text: String): Boolean = source.startsWith(text, pos)

    private fun advance(count: Int = 1) {
        repeat(count) {
            if (pos >= source.length) return
            if (source[pos] == '\n') {
                line++
                column = 1
            } else {
                column++
            }
            pos++
        }
    }

    private data class Mark(val line: Int, val column: Int, val offset: Int)

    private fun mark(): Mark = Mark(line, column, pos)

    private fun spanFrom(start: Mark): SourceSpan = SourceSpan(
        startLine = start.line,
        startColumn = start.column,
        endLine = line,
        endColumn = column,
        file = sourceName,
        startOffset = start.offset,
        endOffset = pos,
    )

    private fun fail(message: String): Nothing = failAt(mark(), message)

    private fun failAt(start: Mark, message: String): Nothing = throw XamlSourceException(
        Diagnostic.error(
            code = "xaml.parse-error",
            message = message,
            span = SourceSpan.point(start.line, start.column, sourceName, start.offset),
            frontendId = XAML_FRONTEND_ID,
        ),
    )

    private companion object {
        const val CHARS_PER_STEP: Long = 16L
        const val ELEMENT_COST: Long = 4L
        const val ATTRIBUTE_COST: Long = 2L
        const val MAX_ENTITY_LENGTH: Int = 12
        const val MAX_CODE_POINT: Int = 0x10FFFF
        val SURROGATE_RANGE: IntRange = 0xD800..0xDFFF
        const val COMMENT_OPEN: String = "<!--"
        const val COMMENT_CLOSE: String = "-->"
        const val CDATA_OPEN: String = "<![CDATA["
        const val CDATA_CLOSE: String = "]]>"
    }
}
