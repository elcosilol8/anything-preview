package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.SourceSpan
import dev.rotalexdev.anything.preview.unified.ir.Viewport

/**
 * Conditional group rules this frontend evaluates: `@container` size
 * queries against the nearest eligible ancestor container and `@media`
 * size queries against the request viewport. A style rule parsed inside
 * one (or several nested) conditional blocks carries them in
 * [CssRule.conditions]; every condition must match for the rule to enter
 * the cascade, at its document [CssRule.order] and with no specificity
 * bonus, exactly like CSS. Non-matching rules are dropped from that
 * element's cascade only — the same rule can match a sibling subtree
 * under a differently sized container.
 *
 * Supported query surface (see [CssQueryCondition]): `width`/`height`,
 * `inline-size`/`block-size` (horizontal-tb mapping, like the logical
 * properties), `aspect-ratio` and `orientation`, each in plain
 * (`width: 400px`), `min-`/`max-` and range (`400px <= width <= 700px`)
 * form, combined with `and`/`or`/`not` and nested parentheses.
 * `@media` additionally accepts a comma list (any query matches), an
 * optional `only`/`not` and a media type (`all`/`screen` match this
 * preview surface; `print`/`speech`/… never do). `@container` accepts
 * an optional container name before the condition. Lengths may use
 * container units (`cqw`/`cqh`/`cqi`/`cqb`/`cqmin`/`cqmax`, resolved
 * against the query container; not inside `calc()`), and `em`/`rem`
 * resolve against the 16dp base.
 *
 * Anything outside that surface — `style()`/`scroll-state()` container
 * queries, features such as `hover` or `prefers-color-scheme`, unknown
 * media types, malformed preludes — parses to a condition that never
 * matches and warns once at parse time
 * (`html.css-query-unsupported`). An unknown feature poisons its whole
 * query, including under `not`/`or`, so an unreadable query can never
 * silently apply; this is stricter than a browser for `or` branches,
 * and declared here rather than hidden.
 */
internal sealed interface CssConditional {
    /** `@container [name] <condition>`: size query on an ancestor container. */
    data class Container(val name: String?, val condition: CssQueryCondition) : CssConditional

    /** `@media <query list>`: size query on the viewport. */
    data class Media(val queries: List<CssMediaQuery>) : CssConditional
}

/**
 * One query of an `@media` list. [typeMatches] is false for a known
 * non-screen type (`print`, …); [unknown] marks a query outside the
 * supported surface, which never matches even when [negated].
 */
internal data class CssMediaQuery(
    val negated: Boolean,
    val typeMatches: Boolean,
    val condition: CssQueryCondition?,
    val unknown: Boolean,
)

/** A boolean query condition over size features. */
internal sealed interface CssQueryCondition {
    data class And(val parts: List<CssQueryCondition>) : CssQueryCondition
    data class Or(val parts: List<CssQueryCondition>) : CssQueryCondition
    data class Not(val inner: CssQueryCondition) : CssQueryCondition
    data class Feature(val feature: CssQueryFeature) : CssQueryCondition

    /** Outside the supported surface; poisons the whole query (see [CssConditional]). */
    data class Unknown(val raw: String) : CssQueryCondition
}

/** Which axes a feature reads; block-axis features need a `size` container. */
internal enum class CssQueryAxis { INLINE, BLOCK, BOTH }

/**
 * One size feature: [comparisons] of the feature's actual value against
 * raw declared values (lengths, or ratios for aspect-ratio), all of
 * which must hold. [orientation] and [booleanContext] are the two
 * comparison-free forms (`orientation: landscape`, `(width)`).
 */
internal data class CssQueryFeature(
    val kind: Kind,
    val comparisons: List<Comparison> = emptyList(),
    val orientation: String? = null,
    val booleanContext: Boolean = false,
) {
    enum class Kind { WIDTH, HEIGHT, ASPECT_RATIO, ORIENTATION }

    /** `actual [operator] value`, operator one of `<`, `<=`, `>`, `>=`, `=`. */
    data class Comparison(val operator: String, val value: String)

    val axis: CssQueryAxis
        get() = when (kind) {
            Kind.WIDTH -> CssQueryAxis.INLINE
            Kind.HEIGHT -> CssQueryAxis.BLOCK
            Kind.ASPECT_RATIO, Kind.ORIENTATION -> CssQueryAxis.BOTH
        }
}

/** Feature names by kind, plain and logical spellings. */
private val FEATURE_KINDS: Map<String, CssQueryFeature.Kind> = mapOf(
    "width" to CssQueryFeature.Kind.WIDTH,
    "inline-size" to CssQueryFeature.Kind.WIDTH,
    "height" to CssQueryFeature.Kind.HEIGHT,
    "block-size" to CssQueryFeature.Kind.HEIGHT,
    "aspect-ratio" to CssQueryFeature.Kind.ASPECT_RATIO,
    "orientation" to CssQueryFeature.Kind.ORIENTATION,
)

/** Known media types that never match a screen preview. */
private val NON_SCREEN_MEDIA_TYPES: Set<String> = setOf(
    "print", "speech", "projection", "tv", "tty", "braille", "embossed", "handheld", "aural",
)

/** Container-query length units, resolved against the query container. */
internal val CONTAINER_LENGTH_UNITS: Set<String> = setOf("cqw", "cqh", "cqi", "cqb", "cqmin", "cqmax")

/**
 * Parses `@container`/`@media` preludes into [CssConditional]s.
 * Every unreadable piece warns (`html.css-query-unsupported`) and
 * degrades to a never-matching condition; parsing itself never fails.
 */
internal class CssQueryParser(private val sink: DiagnosticSink, private val span: SourceSpan?) {
    /** `@container [name] <condition>`; a missing condition never matches. */
    fun parseContainer(prelude: String): CssConditional {
        val text = prelude.trim()
        if (text.startsWith("(") || isNegatedCondition(text)) {
            return CssConditional.Container(null, parseCondition(text))
        }
        val nameEnd = text.indexOfFirst { it.isWhitespace() || it == '(' }
        val name = if (nameEnd < 0) text else text.substring(0, nameEnd)
        val rest = if (nameEnd < 0) "" else text.substring(nameEnd).trim()
        if (!isCustomIdent(name) || rest.isEmpty()) {
            warn(prelude)
            return CssConditional.Container(null, CssQueryCondition.Unknown(prelude))
        }
        return CssConditional.Container(name, parseCondition(rest))
    }

    /** `@media <query> [, <query>]*`; any one matching query applies the block. */
    fun parseMedia(prelude: String): CssConditional =
        CssConditional.Media(splitQueryList(prelude).map { parseMediaQuery(it.trim()) })

    private fun parseMediaQuery(query: String): CssMediaQuery {
        var rest = query
        var negated = false
        val first = readIdent(rest)
        when (first) {
            "only" -> rest = rest.substring(first.length).trim()
            "not" -> {
                // `not (…)` negates a bare condition; `not screen …`
                // negates the whole typed query. Both are handled by
                // negating the finished query below.
                negated = true
                rest = rest.substring(first.length).trim()
            }
        }
        if (rest.startsWith("(")) {
            return CssMediaQuery(negated, typeMatches = true, parseCondition(rest), unknown = false)
        }
        val type = readIdent(rest)
        if (type.isEmpty()) {
            warn(query)
            return CssMediaQuery(negated, typeMatches = false, condition = null, unknown = true)
        }
        rest = rest.substring(type.length).trim()
        val typeMatches = when (type) {
            "all", "screen" -> true
            in NON_SCREEN_MEDIA_TYPES -> false
            else -> {
                warn(query)
                return CssMediaQuery(negated, typeMatches = false, condition = null, unknown = true)
            }
        }
        if (rest.isEmpty()) return CssMediaQuery(negated, typeMatches, condition = null, unknown = false)
        if (readIdent(rest) != "and") {
            warn(query)
            return CssMediaQuery(negated, typeMatches = false, condition = null, unknown = true)
        }
        val conditionText = rest.substring("and".length).trim()
        return CssMediaQuery(negated, typeMatches, parseCondition(conditionText), unknown = false)
    }

    /** A full condition; trailing garbage poisons it instead of half-applying. */
    internal fun parseCondition(text: String, depth: Int = 0): CssQueryCondition {
        if (depth > MAX_CONDITION_DEPTH) {
            warn(text)
            return CssQueryCondition.Unknown(text)
        }
        val reader = ConditionReader(text, depth)
        val condition = reader.parseCondition()
        if (condition == null || !reader.atEnd()) {
            warn(text)
            return CssQueryCondition.Unknown(text)
        }
        return condition
    }

    internal fun warn(raw: String) {
        sink.warning(
            code = "html.css-query-unsupported",
            message = "CSS query '${raw.trim()}' is outside the supported size-query subset; " +
                "its rules never apply",
            span = span,
        )
    }

    private fun isNegatedCondition(text: String): Boolean {
        val lower = text.lowercase()
        return lower.startsWith("not(") || lower.startsWith("not (")
    }

    private fun readIdent(text: String): String {
        val end = text.indexOfFirst { !it.isLetterOrDigit() && it != '-' && it != '_' }
        return text.substring(0, if (end < 0) text.length else end).lowercase()
    }

    /** Splits an `@media` list on top-level commas. */
    private fun splitQueryList(prelude: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (index in prelude.indices) {
            when (prelude[index]) {
                '(' -> depth++
                ')' -> depth--
                ',' -> if (depth == 0) {
                    parts += prelude.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += prelude.substring(start)
        return parts
    }

    /**
     * Recursive descent over one condition string, following the
     * media-condition grammar: `not` before one parenthesized part,
     * or parenthesized parts joined by a single repeated `and`/`or`.
     * Mixing `and`/`or` (or combining `not` with a joiner) without
     * parentheses is invalid CSS and poisons the query, as in a
     * browser. Keywords are case-insensitive, as in CSS.
     */
    private inner class ConditionReader(private val text: String, private val depth: Int) {
        private var index: Int = 0

        fun atEnd(): Boolean {
            skipWhitespace()
            return index >= text.length
        }

        fun parseCondition(): CssQueryCondition? {
            skipWhitespace()
            if (consumeKeyword("not")) {
                val inner = parseInParens() ?: return null
                return CssQueryCondition.Not(inner)
            }
            val first = parseInParens() ?: return null
            skipWhitespace()
            val joiner = when {
                consumeKeyword("and") -> "and"
                consumeKeyword("or") -> "or"
                else -> return first
            }
            val parts = mutableListOf(first)
            while (true) {
                parts += parseInParens() ?: return null
                val saved = index
                skipWhitespace()
                if (!consumeKeyword(joiner)) {
                    index = saved
                    break
                }
            }
            return if (joiner == "and") CssQueryCondition.And(parts) else CssQueryCondition.Or(parts)
        }

        /** One parenthesized feature or nested condition. */
        private fun parseInParens(): CssQueryCondition? {
            skipWhitespace()
            if (index >= text.length || text[index] != '(') return null
            val close = matchingParen(text, index)
            if (close < 0) return null
            val inner = text.substring(index + 1, close).trim()
            index = close + 1
            return parseParenthesized(inner)
        }

        /** Inside one pair of parentheses: a nested condition or one feature. */
        private fun parseParenthesized(inner: String): CssQueryCondition? {
            val lower = inner.lowercase()
            val nested = inner.startsWith("(") ||
                lower.startsWith("not(") ||
                lower.startsWith("not (") ||
                hasTopLevelKeyword(inner, "and") ||
                hasTopLevelKeyword(inner, "or")
            if (nested) return parseCondition(inner, depth + 1)
            val feature = parseFeature(inner)
            if (feature == null) {
                warn(inner)
                return CssQueryCondition.Unknown(inner)
            }
            return CssQueryCondition.Feature(feature)
        }

        private fun consumeKeyword(keyword: String): Boolean {
            if (!text.regionMatches(index, keyword, 0, keyword.length, ignoreCase = true)) return false
            val after = index + keyword.length
            if (after < text.length && (text[after].isLetterOrDigit() || text[after] == '-')) return false
            index = after
            return true
        }

        private fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }
    }
}

/** True when [keyword] appears as a word outside any nested parentheses. */
private fun hasTopLevelKeyword(text: String, keyword: String): Boolean {
    var depth = 0
    var index = 0
    while (index < text.length) {
        when {
            text[index] == '(' -> depth++
            text[index] == ')' -> depth--
            depth == 0 &&
                text.regionMatches(index, keyword, 0, keyword.length, ignoreCase = true) &&
                (index == 0 || text[index - 1].isWhitespace()) &&
                (
                    index + keyword.length >= text.length ||
                        text[index + keyword.length].isWhitespace() ||
                        text[index + keyword.length] == '('
                    ) -> return true
        }
        index++
    }
    return false
}

private fun matchingParen(text: String, open: Int): Int {
    var depth = 0
    for (index in open until text.length) {
        when (text[index]) {
            '(' -> depth++
            ')' -> {
                depth--
                if (depth == 0) return index
            }
        }
    }
    return -1
}

/**
 * One feature inside parentheses: `min-width: 400px`, `width >= 400px`,
 * `400px <= width <= 700px`, `orientation: landscape`, or the boolean
 * context `(width)`. Null when outside the supported surface.
 */
private fun parseFeature(inner: String): CssQueryFeature? {
    val colon = topLevelColon(inner)
    if (colon >= 0) {
        return parseColonFeature(
            inner.substring(0, colon).trim().lowercase(),
            inner.substring(colon + 1).trim(),
        )
    }
    val tokens = rangeTokens(inner) ?: return null
    if (tokens.size == 1) {
        val kind = FEATURE_KINDS[tokens.single().lowercase()] ?: return null
        if (kind == CssQueryFeature.Kind.ORIENTATION) return null
        return CssQueryFeature(kind, booleanContext = true)
    }
    return parseRangeFeature(tokens)
}

/** `name: value` with optional `min-`/`max-` prefix on the name. */
private fun parseColonFeature(name: String, value: String): CssQueryFeature? {
    val operator = when {
        name.startsWith("min-") -> ">="
        name.startsWith("max-") -> "<="
        else -> "="
    }
    val base = name.removePrefix("min-").removePrefix("max-")
    val kind = FEATURE_KINDS[base] ?: return null
    if (kind == CssQueryFeature.Kind.ORIENTATION) {
        if (operator != "=") return null
        val orientation = value.lowercase()
        if (orientation != "portrait" && orientation != "landscape") return null
        return CssQueryFeature(kind, orientation = orientation)
    }
    if (!isValidFeatureValue(kind, value)) return null
    return CssQueryFeature(kind, listOf(CssQueryFeature.Comparison(operator, value)))
}

/** Range form: `value op name`, `name op value`, or `value op name op value`. */
private fun parseRangeFeature(tokens: List<String>): CssQueryFeature? {
    val namePositions = tokens.indices.filter { FEATURE_KINDS.containsKey(tokens[it].lowercase()) }
    if (namePositions.size != 1) return null
    val nameAt = namePositions.single()
    val kind = FEATURE_KINDS.getValue(tokens[nameAt].lowercase())
    if (kind == CssQueryFeature.Kind.ORIENTATION) return null
    val comparisons = mutableListOf<CssQueryFeature.Comparison>()
    if (nameAt == 2) {
        // value op name: flip the operator onto the feature.
        comparisons += CssQueryFeature.Comparison(flipOperator(tokens[1]) ?: return null, tokens[0])
    } else if (nameAt != 0) {
        return null
    }
    if (nameAt + 2 < tokens.size) {
        comparisons += CssQueryFeature.Comparison(tokens[nameAt + 1], tokens[nameAt + 2])
    }
    val consumed = when {
        nameAt == 0 -> 3
        tokens.size == 3 -> 3
        else -> 5
    }
    if (tokens.size != consumed || comparisons.isEmpty()) return null
    if (comparisons.any { it.operator !in OPERATORS || !isValidFeatureValue(kind, it.value) }) return null
    return CssQueryFeature(kind, comparisons)
}

private val OPERATORS: Set<String> = setOf("<", "<=", ">", ">=", "=")

private fun flipOperator(operator: String): String? = when (operator) {
    "<" -> ">"
    "<=" -> ">="
    ">" -> "<"
    ">=" -> "<="
    "=" -> "="
    else -> null
}

/**
 * A feature value this frontend can resolve: a non-negative length
 * (container units included; percentages and mixed `calc()` are not
 * valid query lengths), or a positive ratio for aspect-ratio.
 */
private fun isValidFeatureValue(kind: CssQueryFeature.Kind, value: String): Boolean {
    if (kind == CssQueryFeature.Kind.ASPECT_RATIO) return parseAspectRatio(value) != null
    val text = value.trim().lowercase()
    val containerUnit = CONTAINER_LENGTH_UNITS.firstOrNull { text.endsWith(it) }
    if (containerUnit != null) {
        val amount = parseCssNumber(text.dropLast(containerUnit.length)) ?: return false
        return amount >= 0.0
    }
    val size = parseCssSize(text, Viewport(100.0, 100.0))
    return size is CssSize.Dp && size.value >= 0.0
}

/** Index of a `:` outside parentheses (a `calc()` value may hold none, but be safe). */
private fun topLevelColon(text: String): Int {
    var depth = 0
    for (index in text.indices) {
        when (text[index]) {
            '(' -> depth++
            ')' -> depth--
            ':' -> if (depth == 0) return index
        }
    }
    return -1
}

/**
 * Splits a range feature into value/operator/name tokens; a value may
 * be a `calc(…)` with spaces inside. Null on unbalanced parentheses.
 */
private fun rangeTokens(inner: String): List<String>? {
    val tokens = mutableListOf<String>()
    var index = 0
    while (index < inner.length) {
        val char = inner[index]
        when {
            char.isWhitespace() -> index++
            char == '<' || char == '>' || char == '=' -> {
                val two = inner.substring(index, minOf(index + 2, inner.length))
                if (two == "<=" || two == ">=") {
                    tokens += two
                    index += 2
                } else {
                    tokens += char.toString()
                    index++
                }
            }
            else -> {
                var end = index
                var depth = 0
                while (end < inner.length) {
                    val current = inner[end]
                    if (current == '(') depth++
                    if (current == ')') depth--
                    if (depth < 0) return null
                    if (depth == 0 && (current.isWhitespace() || current in "<>=")) break
                    end++
                }
                if (depth != 0) return null
                tokens += inner.substring(index, end)
                index = end
            }
        }
    }
    return tokens
}

/** Parenthesis nesting cap for query conditions; deeper queries never apply. */
private const val MAX_CONDITION_DEPTH: Int = 32
