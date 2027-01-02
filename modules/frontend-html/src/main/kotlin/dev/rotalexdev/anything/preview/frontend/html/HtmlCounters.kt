package dev.rotalexdev.anything.preview.frontend.html

/**
 * Generated content and CSS counters (CSS Content 3 / CSS Lists 3),
 * evaluated in document order by the converter:
 *
 * - `counter-reset` creates a counter whose scope is the creating
 *   element, its descendants, its following siblings and their
 *   descendants. A nested reset of the same name shadows the outer
 *   counter until the inner scope ends (the end of the creating
 *   element's parent), which is what makes `counters()` produce
 *   `1.1`-style nested numbering.
 * - `counter-set` / `counter-increment` mutate the innermost counter
 *   in scope; when none is in scope they first create one as if
 *   `counter-reset: name 0` had been declared on the same element, so
 *   following siblings keep seeing it.
 * - On one element the operations apply in reset, set, increment
 *   order; `::before` runs before the children and `::after` after
 *   them, so an increment on `::before` is visible to the element's
 *   own content and to following siblings.
 * - `content` parts: strings, `counter(name[, style])`,
 *   `counters(name, separator[, style])`, `open-quote`/`close-quote`
 *   (plus the `no-` forms) resolved against the inherited `quotes`
 *   pairs and a document-wide quote depth, and `attr(name)`.
 *   `normal`/`none` generate no box. Reading a counter that is not
 *   in scope creates it at 0 on the reading element, per spec.
 *
 * Counter styles: `decimal`, `decimal-leading-zero`,
 * `lower-alpha`/`upper-alpha` (and the `latin` aliases),
 * `lower-roman`/`upper-roman`, `lower-greek`, the symbol styles
 * `disc`/`circle`/`square`/`disclosure-open`/`disclosure-closed`
 * and `none`. A value outside a style's range (alpha/roman at or
 * below zero, roman above 3999) and an unknown style name fall back
 * to `decimal`, as CSS prescribes. The implicit `list-item` counter
 * is not modelled: list markers number through `list-style-type`
 * instead (see HtmlListStyle.kt).
 *
 * [DEFAULT_QUOTES] holds the UA-default quote pairs (`quotes: auto`
 * in an English document).
 */
internal val DEFAULT_QUOTES: List<Pair<String, String>> =
    listOf("“" to "”", "‘" to "’")

/** One parsed `content` value. */
internal sealed interface ContentValue {
    /** `content: normal`: the element's own contents, no generated box. */
    data object Normal : ContentValue

    /** `content: none`: no box at all. */
    data object None : ContentValue

    /** Generated parts, plus the `/ "alt"` accessibility text when given. */
    data class Parts(val parts: List<ContentPart>, val alt: String? = null) : ContentValue
}

/** One component of a generated `content` value. */
internal sealed interface ContentPart {
    data class Text(val text: String) : ContentPart
    data class Counter(val name: String, val style: String) : ContentPart
    data class Counters(val name: String, val separator: String, val style: String) : ContentPart
    data object OpenQuote : ContentPart
    data object CloseQuote : ContentPart
    data object NoOpenQuote : ContentPart
    data object NoCloseQuote : ContentPart
    data class Attr(val name: String, val fallback: String?) : ContentPart
}

/**
 * Parses a `content` value, or null when it is outside the supported
 * grammar (images/`url()`, `element()`, leader functions, …), so the
 * caller warns and keeps the declaration raw instead of faking it.
 */
internal fun parseContent(value: String): ContentValue? {
    val tokens = splitValueTokens(value.trim())
    if (tokens.isEmpty()) return null
    when (tokens.singleOrNull()?.lowercase()) {
        "normal" -> return ContentValue.Normal
        "none" -> return ContentValue.None
    }
    val slash = tokens.indexOf("/")
    val partTokens = if (slash < 0) tokens else tokens.subList(0, slash)
    val alt = if (slash < 0) {
        null
    } else {
        val altTokens = tokens.subList(slash + 1, tokens.size)
        if (altTokens.size != 1) return null
        unquoteCssString(altTokens[0]) ?: return null
    }
    if (partTokens.isEmpty()) return null
    val parts = partTokens.map { parseContentPart(it) ?: return null }
    return ContentValue.Parts(parts, alt)
}

private fun parseContentPart(token: String): ContentPart? {
    val text = unquoteCssString(token)
    val keyword = when (token.lowercase()) {
        "open-quote" -> ContentPart.OpenQuote
        "close-quote" -> ContentPart.CloseQuote
        "no-open-quote" -> ContentPart.NoOpenQuote
        "no-close-quote" -> ContentPart.NoCloseQuote
        else -> null
    }
    val open = token.indexOf('(')
    val function = if (open > 0 && token.endsWith(")")) {
        val args = splitTopLevelCommas(token.substring(open + 1, token.length - 1))
            .map { it.trim() }
        when (token.substring(0, open).trim().lowercase()) {
            "counter" -> parseCounterPart(args)
            "counters" -> parseCountersPart(args)
            "attr" -> parseAttrPart(args)
            else -> null
        }
    } else {
        null
    }
    return text?.let { ContentPart.Text(it) } ?: keyword ?: function
}

private fun parseCounterPart(args: List<String>): ContentPart? {
    if (args.size !in 1..2 || !isCounterName(args[0])) return null
    val style = args.getOrNull(1)?.lowercase() ?: "decimal"
    if (!COUNTER_STYLE_PATTERN.matches(style)) return null
    return ContentPart.Counter(args[0], style)
}

private fun parseCountersPart(args: List<String>): ContentPart? {
    if (args.size !in 2..3 || !isCounterName(args[0])) return null
    val separator = unquoteCssString(args[1]) ?: return null
    val style = args.getOrNull(2)?.lowercase() ?: "decimal"
    if (!COUNTER_STYLE_PATTERN.matches(style)) return null
    return ContentPart.Counters(args[0], separator, style)
}

private fun parseAttrPart(args: List<String>): ContentPart? {
    if (args.size !in 1..2) return null
    val name = args[0].lowercase()
    if (!ATTR_NAME_PATTERN.matches(name)) return null
    val fallback = args.getOrNull(1)?.let { unquoteCssString(it) ?: return null }
    return ContentPart.Attr(name, fallback)
}

private val COUNTER_STYLE_PATTERN: Regex = Regex("""-?[a-z_][a-z0-9_-]*""")
private val ATTR_NAME_PATTERN: Regex = Regex("""[a-z_][a-z0-9_-]*""")

/** Splits function arguments on top-level commas, keeping strings whole. */
internal fun splitTopLevelCommas(text: String): List<String> {
    val parts = mutableListOf<String>()
    var parenDepth = 0
    var quote: Char? = null
    var start = 0
    for (index in text.indices) {
        val char = text[index]
        when {
            quote != null -> if (char == quote && text.getOrNull(index - 1) != '\\') quote = null
            char == '"' || char == '\'' -> quote = char
            char == '(' -> parenDepth++
            char == ')' -> parenDepth--
            char == ',' && parenDepth == 0 -> {
                parts += text.substring(start, index)
                start = index + 1
            }
        }
    }
    parts += text.substring(start)
    return parts
}

/** One live counter: its [value] and the depth of the creator's parent. */
private class CounterInstance(var value: Int, val scopeParentDepth: Int)

/**
 * The document-order counter state of one conversion: a stack of
 * instances per counter name (outermost first) plus the quote depth.
 * [closeDepth] ends the scopes created by an element's children when
 * that element finishes, which is exactly the CSS scope rule.
 */
internal class CounterScope {
    private val stacks: LinkedHashMap<String, MutableList<CounterInstance>> = LinkedHashMap()
    private var quoteDepth: Int = 0

    /** `counter-reset`: a fresh counter shadowing any outer one. */
    fun reset(name: String, value: Int, elementDepth: Int) {
        stacks.getOrPut(name) { mutableListOf() } += CounterInstance(value, elementDepth - 1)
    }

    /** `counter-set`: mutate the innermost counter, creating it at 0 first if needed. */
    fun set(name: String, value: Int, elementDepth: Int) {
        ensure(name, elementDepth).value = value
    }

    /** `counter-increment`: add to the innermost counter, creating it at 0 first if needed. */
    fun increment(name: String, delta: Int, elementDepth: Int) {
        ensure(name, elementDepth).value += delta
    }

    /** The innermost value, creating the counter at 0 on the reader if out of scope. */
    fun value(name: String, elementDepth: Int): Int = ensure(name, elementDepth).value

    /** Every in-scope value, outermost first, for `counters()`. */
    fun values(name: String, elementDepth: Int): List<Int> {
        ensure(name, elementDepth)
        return stacks.getValue(name).map { it.value }
    }

    /** Ends scopes created by children of the element at [depth] that just finished. */
    fun closeDepth(depth: Int) {
        for (stack in stacks.values) {
            stack.removeAll { it.scopeParentDepth >= depth }
        }
    }

    private fun ensure(name: String, elementDepth: Int): CounterInstance {
        val stack = stacks.getOrPut(name) { mutableListOf() }
        if (stack.isEmpty()) stack += CounterInstance(0, elementDepth - 1)
        return stack.last()
    }

    /**
     * Evaluates generated [parts] against the current counters and the
     * inherited [quotes] pairs (empty means `quotes: none`).
     * [elementDepth] is the depth of the box generating the content,
     * used when a read has to create its counter. [attrValue] reads
     * attributes of the originating element for `attr()`.
     */
    fun evaluate(
        parts: List<ContentPart>,
        quotes: List<Pair<String, String>>,
        elementDepth: Int,
        attrValue: (String) -> String?,
    ): String = buildString {
        for (part in parts) {
            when (part) {
                is ContentPart.Text -> append(part.text)
                is ContentPart.Counter ->
                    append(formatCounter(value(part.name, elementDepth), part.style))
                is ContentPart.Counters -> append(
                    values(part.name, elementDepth)
                        .joinToString(part.separator) { formatCounter(it, part.style) },
                )
                ContentPart.OpenQuote -> append(openQuote(quotes))
                ContentPart.CloseQuote -> append(closeQuote(quotes))
                ContentPart.NoOpenQuote -> quoteDepth++
                ContentPart.NoCloseQuote -> if (quoteDepth > 0) quoteDepth--
                is ContentPart.Attr -> append(attrValue(part.name) ?: part.fallback ?: "")
            }
        }
    }

    private fun openQuote(quotes: List<Pair<String, String>>): String {
        val pair = quotes.getOrNull(minOf(quoteDepth, quotes.lastIndex))
        quoteDepth++
        return pair?.first ?: ""
    }

    private fun closeQuote(quotes: List<Pair<String, String>>): String {
        if (quoteDepth == 0) return ""
        quoteDepth--
        val pair = quotes.getOrNull(minOf(quoteDepth, quotes.lastIndex))
        return pair?.second ?: ""
    }
}

/** Formats [value] in a counter style; out-of-range and unknown styles use decimal. */
internal fun formatCounter(value: Int, style: String): String = when (style.lowercase()) {
    "decimal" -> value.toString()
    "decimal-leading-zero" -> when {
        value in 0..9 -> "0$value"
        value in -9..-1 -> "-0${-value}"
        else -> value.toString()
    }
    "lower-alpha", "lower-latin" -> alphabetic(value, 'a') ?: value.toString()
    "upper-alpha", "upper-latin" -> alphabetic(value, 'A') ?: value.toString()
    "lower-roman" -> roman(value)?.lowercase() ?: value.toString()
    "upper-roman" -> roman(value) ?: value.toString()
    "lower-greek" -> greek(value) ?: value.toString()
    "disc" -> "•"
    "circle" -> "◦"
    "square" -> "▪"
    "disclosure-open" -> "▾"
    "disclosure-closed" -> "▸"
    "none" -> ""
    else -> value.toString()
}

/** Bijective base-26 (`1=a … 26=z, 27=aa`); null outside the positive range. */
private fun alphabetic(value: Int, first: Char): String? {
    if (value <= 0) return null
    var remaining = value
    val result = StringBuilder()
    while (remaining > 0) {
        remaining--
        result.append(first + remaining % ALPHABET_SIZE)
        remaining /= ALPHABET_SIZE
    }
    return result.reverse().toString()
}

private const val ALPHABET_SIZE: Int = 26

private val GREEK_LETTERS: String = "αβγδεζηθικλμνξοπρστυφχψω"

/** Lowercase Greek alphabetic system (24 letters, no final sigma). */
private fun greek(value: Int): String? {
    if (value <= 0) return null
    var remaining = value
    val result = StringBuilder()
    while (remaining > 0) {
        remaining--
        result.append(GREEK_LETTERS[remaining % GREEK_LETTERS.length])
        remaining /= GREEK_LETTERS.length
    }
    return result.reverse().toString()
}

private val ROMAN_NUMERALS: List<Pair<Int, String>> = listOf(
    1000 to "M", 900 to "CM", 500 to "D", 400 to "CD",
    100 to "C", 90 to "XC", 50 to "L", 40 to "XL",
    10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I",
)

/** Roman numerals for 1..3999; null outside that range. */
private fun roman(value: Int): String? {
    if (value !in 1..3999) return null
    var remaining = value
    val result = StringBuilder()
    for ((amount, numeral) in ROMAN_NUMERALS) {
        while (remaining >= amount) {
            result.append(numeral)
            remaining -= amount
        }
    }
    return result.toString()
}
