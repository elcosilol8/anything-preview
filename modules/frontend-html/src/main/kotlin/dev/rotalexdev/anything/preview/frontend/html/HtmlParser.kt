package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Diagnostic
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/**
 * Bounded HTML parser written for this frontend (no external code): elements,
 * quoted/unquoted/boolean attributes, void elements, raw-text elements
 * (`script`/`style`/`title`/`textarea`), comments, doctype, character
 * references and the implied-end-tag subset in [IMPLIED_CLOSE].
 *
 * Recovery is the contract, mirroring how browsers treat real-world markup:
 * mismatched or unmatched end tags, unclosed elements and duplicate
 * attributes degrade to `html.*` warnings and a usable tree, never to a
 * failed preview. Only the hard bounds fail the evaluation: source larger
 * than [MAX_SOURCE_CHARS], nesting deeper than [MAX_DEPTH], or the step
 * budget. Nothing is fetched and no script is executed — `script` content is
 * captured as text so the converter can discard it with a warning.
 *
 * Declared deviation: a self-closing slash on a non-void element (`<div/>`)
 * is honored instead of ignored as the HTML standard requires, because
 * preview sources are often written XHTML-style and honoring it keeps the
 * tree the author sees.
 */
internal class HtmlParser(
    private val source: String,
    private val sourceName: String?,
    private val budget: StepBudget,
    private val sink: DiagnosticSink,
) {
    private var pos: Int = 0
    private var line: Int = 1
    private var column: Int = 1

    /** Mutable tree builder node; frozen into [HtmlElement] when closed. */
    private class Builder(val tag: String, val attributes: List<HtmlAttribute>, val start: Mark) {
        val children: MutableList<HtmlNode> = mutableListOf()
    }

    private data class Mark(val line: Int, val column: Int, val offset: Int)

    /**
     * Parses the document and returns the top-level nodes (usually one
     * `<html>` element, or the fragment's nodes). The converter decides the
     * root; a fragment is a first-class input, not an error.
     */
    fun parseDocument(): List<HtmlNode> {
        if (source.length > MAX_SOURCE_CHARS) {
            throw HtmlSourceException(
                Diagnostic.error(
                    code = "html.source-too-large",
                    message = "HTML source of ${source.length} chars exceeds the " +
                        "$MAX_SOURCE_CHARS char limit",
                    frontendId = HTML_FRONTEND_ID,
                ),
            )
        }
        // Scanning cost is charged up front, proportional to input size, so a
        // huge document cannot burn unbounded time before the budget trips.
        budget.charge(source.length / CHARS_PER_STEP + 1L)
        if (peek() == '\uFEFF') advance()
        val stack = ArrayDeque<Builder>()
        val roots = mutableListOf<HtmlNode>()
        while (pos < source.length) {
            when {
                startsWith("<!--") -> skipComment()
                startsWith("<!") || startsWith("<?") -> skipDeclaration()
                startsWith("</") -> closeElement(stack, roots)
                peek() == '<' && nextIsLetter() -> openElement(stack, roots)
                else -> readText()?.let { attachFrozen(stack, roots, it) }
            }
        }
        while (stack.isNotEmpty()) {
            val open = stack.removeLast()
            if (open.tag !in OPTIONAL_END_TAGS) {
                sink.warning(
                    code = "html.unclosed-element",
                    message = "element <${open.tag}> was not closed; closed at end of input",
                    span = spanFrom(open.start),
                )
            }
            attachFrozen(stack, roots, freeze(open))
        }
        if (roots.none { it is HtmlElement }) {
            failAt(mark(), "empty HTML document: expected at least one element")
        }
        return roots
    }

    private fun openElement(stack: ArrayDeque<Builder>, roots: MutableList<HtmlNode>) {
        val start = mark()
        advance() // '<'
        val tag = readTagName()
        val attributes = readAttributes(tag)
        val selfClosing = consume("/>")
        if (!selfClosing) {
            if (peek() != '>') failAt(mark(), "expected '>' to close the <$tag> start tag")
            advance()
        }
        budget.charge(ELEMENT_COST + attributes.size * ATTRIBUTE_COST)
        closeImplied(stack, roots, tag)
        if (stack.size >= MAX_DEPTH) {
            failAt(start, "element nesting deeper than $MAX_DEPTH levels")
        }
        val builder = Builder(tag, attributes, start)
        when {
            tag in VOID_ELEMENTS || selfClosing -> attachFrozen(stack, roots, freeze(builder))
            tag in RAW_TEXT_ELEMENTS -> {
                readRawText(builder, tag)
                attachFrozen(stack, roots, freeze(builder))
            }
            else -> stack.addLast(builder)
        }
    }

    /** Pops open elements that a start tag [tag] implicitly closes. */
    private fun closeImplied(stack: ArrayDeque<Builder>, roots: MutableList<HtmlNode>, tag: String) {
        while (true) {
            val open = stack.lastOrNull() ?: return
            val closers = IMPLIED_CLOSE[open.tag] ?: return
            if (tag !in closers) return
            stack.removeLast()
            attachFrozen(stack, roots, freeze(open))
        }
    }

    private fun closeElement(stack: ArrayDeque<Builder>, roots: MutableList<HtmlNode>) {
        val start = mark()
        advance(2) // '</'
        val tag = readTagName()
        skipUntilTagEnd()
        if (tag.isEmpty()) return
        val depth = stack.indexOfLast { it.tag == tag }
        if (depth < 0) {
            if (tag !in VOID_ELEMENTS) {
                sink.warning(
                    code = "html.unmatched-end-tag",
                    message = "end tag </$tag> has no open element; ignored",
                    span = spanFrom(start),
                )
            }
            return
        }
        while (stack.size > depth) {
            val open = stack.removeLast()
            if (open.tag != tag && open.tag !in OPTIONAL_END_TAGS) {
                sink.warning(
                    code = "html.unclosed-element",
                    message = "element <${open.tag}> was not closed before </$tag>; closed implicitly",
                    span = spanFrom(open.start),
                )
            }
            attachFrozen(stack, roots, freeze(open))
        }
    }

    private fun attachFrozen(stack: ArrayDeque<Builder>, roots: MutableList<HtmlNode>, node: HtmlNode) {
        val parent = stack.lastOrNull()
        if (parent == null) roots += node else parent.children += node
    }

    private fun freeze(builder: Builder): HtmlElement = HtmlElement(
        tag = builder.tag,
        attributes = builder.attributes,
        children = builder.children.toList(),
        span = spanFrom(builder.start),
    )

    /** Raw text up to `</tag`; entities decoded only for RCDATA (`title`/`textarea`). */
    private fun readRawText(builder: Builder, tag: String) {
        val start = mark()
        val close = "</$tag"
        var end = source.indexOfIgnoreCase(close, pos)
        if (end < 0) {
            end = source.length
            sink.warning(
                code = "html.unclosed-element",
                message = "raw-text element <$tag> was not closed; closed at end of input",
                span = spanFrom(builder.start),
            )
        }
        val raw = source.substring(pos, end)
        advance(end - pos)
        if (raw.isNotEmpty()) {
            val text = if (tag == "title" || tag == "textarea") decodeHtmlEntities(raw, sink) else raw
            builder.children += HtmlText(text, spanFrom(start))
            budget.charge(raw.length / CHARS_PER_STEP + 1L)
        }
        if (pos < source.length) {
            advance(close.length)
            skipUntilTagEnd()
        }
    }

    private fun readAttributes(tag: String): List<HtmlAttribute> {
        val attributes = mutableListOf<HtmlAttribute>()
        val seen = mutableSetOf<String>()
        while (true) {
            skipWhitespace()
            if (pos >= source.length || peek() == '>' || startsWith("/>")) return attributes
            val start = mark()
            val name = readAttributeName()
            if (name.isEmpty()) {
                // Stray character inside a tag (e.g. a lone '/'): skip it and go on.
                advance()
                continue
            }
            skipWhitespace()
            val value = if (consume("=")) {
                skipWhitespace()
                readAttributeValue()
            } else {
                ""
            }
            when {
                !seen.add(name) -> sink.warning(
                    code = "html.duplicate-attribute",
                    message = "duplicate attribute '$name' on <$tag>; the first value wins",
                    span = spanFrom(start),
                )
                attributes.size >= MAX_ATTRIBUTES -> sink.warning(
                    code = "html.too-many-attributes",
                    message = "element <$tag> has more than $MAX_ATTRIBUTES attributes; extras dropped",
                    span = spanFrom(start),
                )
                else -> attributes += HtmlAttribute(name, value, spanFrom(start))
            }
        }
    }

    private fun readAttributeValue(): String {
        val quote = peek()
        if (quote == '"' || quote == '\'') {
            advance()
            val start = pos
            val end = source.indexOf(quote, pos)
            if (end < 0) failAt(mark(), "unterminated quoted attribute value")
            val raw = source.substring(start, end)
            advance(end - pos + 1)
            return decodeHtmlEntities(raw, sink)
        }
        val start = pos
        while (pos < source.length && !source[pos].isWhitespace() && source[pos] != '>') {
            if (source[pos] == '/' && source.getOrNull(pos + 1) == '>') break
            advance()
        }
        return decodeHtmlEntities(source.substring(start, pos), sink)
    }

    private fun readText(): HtmlText? {
        val start = mark()
        val text = StringBuilder()
        while (pos < source.length) {
            if (atMarkupStart()) break
            text.append(peek())
            advance()
        }
        if (text.isEmpty()) return null
        budget.charge(text.length / CHARS_PER_STEP + 1L)
        return HtmlText(decodeHtmlEntities(text.toString(), sink), spanFrom(start))
    }

    private fun skipComment() {
        val end = source.indexOf("-->", pos + COMMENT_OPEN.length)
        if (end < 0) {
            sink.warning(code = "html.unclosed-comment", message = "comment was not closed; skipped to end of input")
            advance(source.length - pos)
        } else {
            advance(end + COMMENT_CLOSE.length - pos)
        }
    }

    /** Doctype, CDATA-looking and `<?…>` declarations: skipped, never interpreted. */
    private fun skipDeclaration() {
        val end = source.indexOf('>', pos)
        if (end < 0) {
            advance(source.length - pos)
        } else {
            advance(end + 1 - pos)
        }
    }

    private fun skipUntilTagEnd() {
        while (pos < source.length && peek() != '>') advance()
        if (pos < source.length) advance()
    }

    private fun readTagName(): String {
        val start = pos
        while (pos < source.length && (source[pos].isLetterOrDigit() || source[pos] == '-')) advance()
        return source.substring(start, pos).lowercase()
    }

    private fun readAttributeName(): String {
        val start = pos
        while (pos < source.length) {
            val char = source[pos]
            if (char in ATTRIBUTE_NAME_END) break
            advance()
        }
        return source.substring(start, pos).lowercase()
    }

    private fun skipWhitespace() {
        while (pos < source.length && source[pos].isWhitespace()) advance()
    }

    private fun consume(text: String): Boolean {
        if (!startsWith(text)) return false
        advance(text.length)
        return true
    }

    private fun peek(): Char? = source.getOrNull(pos)

    private fun nextIsLetter(): Boolean = source.getOrNull(pos + 1)?.isLetter() == true

    /** True when the cursor sits on `<` that opens markup, not literal text. */
    private fun atMarkupStart(): Boolean {
        if (peek() != '<') return false
        return nextIsLetter() || startsWith("<!") || startsWith("<?") || startsWith("</")
    }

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

    private fun failAt(start: Mark, message: String): Nothing = throw HtmlSourceException(
        Diagnostic.error(
            code = "html.parse-error",
            message = message,
            span = SourceSpan.point(start.line, start.column, sourceName, start.offset),
            frontendId = HTML_FRONTEND_ID,
        ),
    )

    private companion object {
        const val CHARS_PER_STEP: Long = 16L
        const val ELEMENT_COST: Long = 4L
        const val ATTRIBUTE_COST: Long = 2L
        val ATTRIBUTE_NAME_END: Set<Char> = setOf(' ', '\t', '\n', '\r', '\u000C', '=', '>', '/')
        const val COMMENT_OPEN: String = "<!--"
        const val COMMENT_CLOSE: String = "-->"
    }
}

private fun String.indexOfIgnoreCase(needle: String, from: Int): Int {
    var index = from
    val last = length - needle.length
    while (index <= last) {
        if (regionMatches(index, needle, 0, needle.length, ignoreCase = true)) return index
        index++
    }
    return -1
}
