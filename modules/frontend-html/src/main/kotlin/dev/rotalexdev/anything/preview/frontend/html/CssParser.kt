package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/** One `property: value` declaration; [property] is lowercase except `--custom` names. */
internal data class CssDeclaration(val property: String, val value: String, val important: Boolean)

/** Attribute condition of a compound selector: presence, or exact value when [value] is set. */
internal data class CssAttributeSelector(val name: String, val value: String?)

/**
 * One compound selector (`div.card#main[data-kind]`): every condition must
 * hold on the same element. [tag] null means any tag (including `*`).
 * [pseudoElement] is `before`/`after` when the compound ends in
 * `::before`/`::after` (or the legacy single-colon spelling); it is only
 * valid on the last compound of a selector and counts as a type for
 * specificity, like in CSS.
 */
internal data class CssCompound(
    val tag: String?,
    val id: String?,
    val classes: List<String>,
    val attributes: List<CssAttributeSelector>,
    val pseudoElement: String? = null,
) {
    /** Specificity contribution: (ids, classes+attributes, types+pseudo-element). */
    val specificity: Triple<Int, Int, Int>
        get() = Triple(
            if (id != null) 1 else 0,
            classes.size + attributes.size,
            (if (tag != null) 1 else 0) + (if (pseudoElement != null) 1 else 0),
        )

    fun matches(element: HtmlElement): Boolean {
        if (tag != null && element.tag != tag) return false
        if (id != null && element.attrValue("id") != id) return false
        if (classes.isNotEmpty()) {
            val present = element.attrValue("class")?.split(WHITESPACE)?.toSet() ?: emptySet()
            if (!present.containsAll(classes)) return false
        }
        return attributes.all { condition ->
            val actual = element.attrValue(condition.name)
            actual != null && (condition.value == null || actual == condition.value)
        }
    }

    private companion object {
        val WHITESPACE: Regex = Regex("\\s+")
    }
}

/**
 * A complex selector: compounds joined by combinators, left to right.
 * [combinators] holds one entry between consecutive compounds: `' '` for
 * descendant, `'>'` for child. Sibling combinators and pseudo-classes are
 * outside the subset and drop the selector with a warning at parse time;
 * `::before`/`::after` on the last compound select that generated box of
 * the matched element instead of the element itself.
 */
internal data class CssSelector(val compounds: List<CssCompound>, val combinators: List<Char>) {
    /** `before`/`after` when this selector targets a generated box, else null. */
    val pseudoElement: String? get() = compounds.lastOrNull()?.pseudoElement

    val specificity: Triple<Int, Int, Int>
        get() = compounds.fold(Triple(0, 0, 0)) { acc, compound ->
            val part = compound.specificity
            Triple(acc.first + part.first, acc.second + part.second, acc.third + part.third)
        }

    /** [ancestors] is the element chain above [element], outermost first. */
    fun matches(element: HtmlElement, ancestors: List<HtmlElement>): Boolean =
        matchFrom(compounds.lastIndex, element, ancestors)

    private fun matchFrom(index: Int, element: HtmlElement, ancestors: List<HtmlElement>): Boolean {
        if (!compounds[index].matches(element)) return false
        if (index == 0) return true
        return if (combinators[index - 1] == '>') {
            val parent = ancestors.lastOrNull() ?: return false
            matchFrom(index - 1, parent, ancestors.dropLast(1))
        } else {
            // Descendant: any ancestor may satisfy the rest of the selector.
            ancestors.indices.reversed().any { position ->
                matchFrom(index - 1, ancestors[position], ancestors.subList(0, position))
            }
        }
    }
}

/** One style rule: selectors sharing declarations, at document [order]. */
internal data class CssRule(val selectors: List<CssSelector>, val declarations: List<CssDeclaration>, val order: Int)

/**
 * Parser for the CSS subset this frontend applies: style rules with
 * type/class/id/attribute selectors, descendant and child combinators,
 * comma groups, `!important`, custom properties and `var()` (resolved in the
 * cascade, see [resolveCascade]). At-rules (`@media`, `@supports`,
 * `@font-face`, `@keyframes`, `@import`, …) are declared with a
 * `html.css-at-rule-unsupported` warning and skipped — never fetched, never
 * half-applied. Pseudo-classes, pseudo-elements other than
 * `::before`/`::after`/`::marker`/`::first-letter`/`::first-line`/
 * `::selection`/`::placeholder` and sibling combinators drop their selector with a
 * warning; sibling selectors in the same group still apply.
 */
internal class CssParser(private val sink: DiagnosticSink, private val budget: StepBudget) {
    /**
     * Parses one stylesheet. [orderStart] keeps cascade order across several
     * `<style>` elements; the returned rules continue from it.
     */
    fun parseStylesheet(css: String, span: SourceSpan?, orderStart: Int): List<CssRule> {
        budget.charge(css.length / CHARS_PER_STEP + 1L)
        val text = stripComments(css)
        val rules = mutableListOf<CssRule>()
        var order = orderStart
        var index = 0
        while (index < text.length) {
            index = skipWhitespace(text, index)
            if (index >= text.length) break
            if (text[index] == '@') {
                index = skipAtRule(text, index, span)
                continue
            }
            val brace = findTopLevel(text, index, '{')
            if (brace < 0) {
                if (text.substring(index).isNotBlank()) {
                    sink.warning(
                        code = "html.css-invalid-rule",
                        message = "CSS text without a declaration block was skipped",
                        span = span,
                    )
                }
                break
            }
            val close = matchingBrace(text, brace)
            val selectorText = text.substring(index, brace).trim()
            val body = text.substring(brace + 1, if (close < 0) text.length else close)
            val selectors = parseSelectorGroup(selectorText, span)
            val declarations = parseDeclarations(body, span)
            if (selectors.isNotEmpty() && declarations.isNotEmpty()) {
                rules += CssRule(selectors, declarations, order)
                budget.charge(RULE_COST + declarations.size)
            }
            order++
            index = if (close < 0) text.length else close + 1
        }
        return rules
    }

    /** Parses an inline `style="…"` attribute value into declarations. */
    fun parseInlineStyle(style: String, span: SourceSpan?): List<CssDeclaration> =
        parseDeclarations(stripComments(style), span)

    internal fun parseDeclarations(body: String, span: SourceSpan?): List<CssDeclaration> {
        val declarations = mutableListOf<CssDeclaration>()
        for (part in splitTopLevel(body, ';')) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val colon = findTopLevel(trimmed, 0, ':')
            if (colon <= 0) {
                sink.warning(
                    code = "html.css-invalid-declaration",
                    message = "CSS declaration '$trimmed' has no property; skipped",
                    span = span,
                )
                continue
            }
            val rawProperty = trimmed.substring(0, colon).trim()
            var value = trimmed.substring(colon + 1).trim()
            val important = IMPORTANT_SUFFIX.containsMatchIn(value)
            if (important) value = IMPORTANT_SUFFIX.replace(value, "").trim()
            if (value.isEmpty()) {
                sink.warning(
                    code = "html.css-invalid-declaration",
                    message = "CSS declaration '$rawProperty' has no value; skipped",
                    span = span,
                )
                continue
            }
            val property = if (rawProperty.startsWith("--")) rawProperty else rawProperty.lowercase()
            declarations += CssDeclaration(property, value, important)
        }
        return declarations
    }

    private fun parseSelectorGroup(text: String, span: SourceSpan?): List<CssSelector> {
        val selectors = mutableListOf<CssSelector>()
        for (part in splitTopLevel(text, ',')) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            parseSelector(trimmed, span)?.let { selectors += it }
        }
        return selectors
    }

    private fun parseSelector(text: String, span: SourceSpan?): CssSelector? {
        val compounds = mutableListOf<CssCompound>()
        val combinators = mutableListOf<Char>()
        var index = 0
        var pendingCombinator: Char? = null
        while (index < text.length) {
            index = skipWhitespace(text, index)
            if (index >= text.length) break
            when (text[index]) {
                '>' -> {
                    pendingCombinator = '>'
                    index++
                }
                '+', '~' -> {
                    sink.warning(
                        code = "html.css-selector-unsupported",
                        message = "sibling combinator in selector '$text' is not supported; selector dropped",
                        span = span,
                    )
                    return null
                }
                else -> {
                    val end = compoundEnd(text, index)
                    val compound = parseCompound(text.substring(index, end), text, span) ?: return null
                    if (compounds.isNotEmpty()) combinators += pendingCombinator ?: ' '
                    compounds += compound
                    pendingCombinator = null
                    index = end
                }
            }
        }
        if (compounds.isEmpty()) return null
        if (compounds.dropLast(1).any { it.pseudoElement != null }) {
            sink.warning(
                code = "html.css-selector-unsupported",
                message = "pseudo-element is only supported at the end of selector '$text'; selector dropped",
                span = span,
            )
            return null
        }
        return CssSelector(compounds, combinators)
    }

    /** End index of the compound selector starting at [start] (brackets may hold spaces). */
    private fun compoundEnd(text: String, start: Int): Int {
        var index = start
        var bracketDepth = 0
        while (index < text.length) {
            val char = text[index]
            when {
                char == '[' -> bracketDepth++
                char == ']' -> bracketDepth--
                bracketDepth == 0 && (char.isWhitespace() || char == '>' || char == '+' || char == '~') ->
                    return index
            }
            index++
        }
        return index
    }

    private fun parseCompound(text: String, selector: String, span: SourceSpan?): CssCompound? {
        var index = 0
        var tag: String? = null
        var id: String? = null
        var pseudoElement: String? = null
        val classes = mutableListOf<String>()
        val attributes = mutableListOf<CssAttributeSelector>()
        if (text.startsWith(":root") && (text.length == ROOT.length || text[ROOT.length] in ".#[:")) {
            // :root is the one pseudo-class with a static meaning here: <html>.
            tag = "html"
            index = ROOT.length
        } else if (index < text.length && (text[index].isLetter() || text[index] == '*')) {
            val end = readIdent(text, index)
            val name = text.substring(index, end)
            if (name != "*") tag = name.lowercase()
            index = end
        }
        while (index < text.length) {
            when (text[index]) {
                '.', '#' -> {
                    val end = readIdent(text, index + 1)
                    if (end == index + 1) return unsupportedSelector(selector, span)
                    val name = text.substring(index + 1, end)
                    if (text[index] == '.') classes += name else id = name
                    index = end
                }
                '[' -> {
                    val close = text.indexOf(']', index)
                    if (close < 0) return unsupportedSelector(selector, span)
                    val condition = parseAttributeSelector(text.substring(index + 1, close))
                        ?: return unsupportedSelector(selector, span)
                    attributes += condition
                    index = close + 1
                }
                ':' -> {
                    // ::before/::after (and legacy :before/:after) must
                    // end the compound; every other pseudo drops it.
                    val rest = text.substring(index).lowercase()
                    pseudoElement = pseudoElementName(rest)
                        ?: return unsupportedSelector(selector, span)
                    index = text.length
                }
                else -> return unsupportedSelector(selector, span)
            }
        }
        return CssCompound(tag, id, classes, attributes, pseudoElement)
    }

    /** Supported pseudo-element ending a compound; null drops the selector. */
    private fun pseudoElementName(rest: String): String? = when (rest) {
        "::before", ":before" -> "before"
        "::after", ":after" -> "after"
        "::marker" -> "marker"
        "::first-letter", ":first-letter" -> "first-letter"
        "::first-line", ":first-line" -> "first-line"
        "::selection" -> "selection"
        "::placeholder" -> "placeholder"
        else -> null
    }

    private fun unsupportedSelector(selector: String, span: SourceSpan?): CssCompound? {
        sink.warning(
            code = "html.css-selector-unsupported",
            message = "selector '$selector' is outside the supported subset; selector dropped",
            span = span,
        )
        return null
    }

    private fun parseAttributeSelector(body: String): CssAttributeSelector? {
        val trimmed = body.trim()
        val equals = trimmed.indexOf('=')
        if (equals < 0) {
            return if (IDENT.matches(trimmed)) CssAttributeSelector(trimmed.lowercase(), null) else null
        }
        // Only exact match; ~=, |=, ^=, $=, *= end the name with an operator char.
        val name = trimmed.substring(0, equals).trim()
        if (!IDENT.matches(name)) return null
        var value = trimmed.substring(equals + 1).trim()
        if (isQuoted(value)) value = value.drop(1).dropLast(1)
        return CssAttributeSelector(name.lowercase(), value)
    }

    /** Skips an at-rule (statement or block) after declaring it unsupported. */
    private fun skipAtRule(text: String, start: Int, span: SourceSpan?): Int {
        var index = start + 1
        while (index < text.length && (text[index].isLetterOrDigit() || text[index] == '-')) index++
        val name = text.substring(start + 1, index)
        sink.warning(
            code = "html.css-at-rule-unsupported",
            message = "CSS at-rule '@$name' is declared but not applied" +
                if (name == "import") " (external stylesheets are never fetched)" else "",
            span = span,
        )
        while (index < text.length) {
            when (text[index]) {
                ';' -> return index + 1
                '{' -> {
                    val close = matchingBrace(text, index)
                    return if (close < 0) text.length else close + 1
                }
                else -> index++
            }
        }
        return index
    }

    private fun stripComments(css: String): String {
        if ("/*" !in css) return css
        val result = StringBuilder(css.length)
        var index = 0
        while (index < css.length) {
            if (css.startsWith("/*", index)) {
                val end = css.indexOf("*/", index + 2)
                index = if (end < 0) css.length else end + 2
                result.append(' ')
            } else {
                result.append(css[index])
                index++
            }
        }
        return result.toString()
    }

    private fun matchingBrace(text: String, open: Int): Int {
        var depth = 0
        var quote: Char? = null
        for (index in open until text.length) {
            val char = text[index]
            when {
                quote != null -> if (char == quote) quote = null
                char == '"' || char == '\'' -> quote = char
                char == '{' -> depth++
                char == '}' -> {
                    depth--
                    if (depth == 0) return index
                }
            }
        }
        return -1
    }

    private fun findTopLevel(text: String, from: Int, target: Char): Int {
        var parenDepth = 0
        var quote: Char? = null
        for (index in from until text.length) {
            val char = text[index]
            when {
                quote != null -> if (char == quote) quote = null
                char == '"' || char == '\'' -> quote = char
                char == '(' -> parenDepth++
                char == ')' -> parenDepth--
                char == target && parenDepth == 0 -> return index
            }
        }
        return -1
    }

    private fun splitTopLevel(text: String, separator: Char): List<String> {
        val parts = mutableListOf<String>()
        var parenDepth = 0
        var bracketDepth = 0
        var quote: Char? = null
        var start = 0
        for (index in text.indices) {
            val char = text[index]
            when {
                quote != null -> if (char == quote) quote = null
                char == '"' || char == '\'' -> quote = char
                char == '(' -> parenDepth++
                char == ')' -> parenDepth--
                char == '[' -> bracketDepth++
                char == ']' -> bracketDepth--
                char == separator && parenDepth == 0 && bracketDepth == 0 -> {
                    parts += text.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += text.substring(start)
        return parts
    }

    private fun readIdent(text: String, start: Int): Int {
        var index = start
        while (index < text.length) {
            val char = text[index]
            if (char in IDENT_CHARS || char.isLetterOrDigit()) index++ else break
        }
        return index
    }

    private fun skipWhitespace(text: String, from: Int): Int {
        var index = from
        while (index < text.length && text[index].isWhitespace()) index++
        return index
    }

    private companion object {
        const val CHARS_PER_STEP: Long = 16L
        const val RULE_COST: Long = 2L
        const val ROOT: String = ":root"
        val IDENT: Regex = Regex("[A-Za-z_][A-Za-z0-9_-]*")
        val IDENT_CHARS: Set<Char> = setOf('-', '_', '*')
        val IMPORTANT_SUFFIX: Regex = Regex("!\\s*important\\s*$", RegexOption.IGNORE_CASE)
    }
}

/**
 * The cascade for one element: declarations from matched [rules] plus the
 * inline `style` attribute, reduced to one winning value per property.
 * Winning order, weakest to strongest: normal rules by (specificity, order),
 * normal inline, `!important` rules, `!important` inline.
 *
 * Custom properties (`--name`) cascade the same way, inherit through
 * [inheritedCustomProperties], and `var(--name, fallback)` in any value is
 * substituted (bounded passes, so reference cycles terminate with a warning
 * and the declaration dropped).
 */
internal fun resolveCascade(
    rules: List<CssRule>,
    element: HtmlElement,
    ancestors: List<HtmlElement>,
    inline: List<CssDeclaration>,
    inheritedCustomProperties: Map<String, String>,
    sink: DiagnosticSink,
    span: SourceSpan?,
    pseudoElement: String? = null,
): Map<String, String> {
    val winners = collectCascadeWinners(rules, element, ancestors, inline, pseudoElement)

    val customProperties = LinkedHashMap(inheritedCustomProperties)
    for ((property, candidate) in winners) {
        if (property.startsWith("--")) customProperties[property] = candidate.value
    }
    val resolved = LinkedHashMap<String, String>()
    for ((property, candidate) in winners) {
        if (property.startsWith("--")) continue
        val value = substituteVars(candidate.value, customProperties)
        if (value == null) {
            sink.warning(
                code = "html.css-unresolved-var",
                message = "CSS value '${candidate.value}' for '$property' uses an unresolved var(); dropped",
                span = span,
            )
        } else {
            resolved[property] = value
        }
    }
    // Custom properties ride along under their own names for inheritance.
    for ((name, value) in customProperties) resolved[name] = value
    return resolved
}

/** One declaration competing in the cascade, with its winning-order keys. */
private data class CascadeCandidate(
    val value: String,
    val tier: Int,
    val specificity: Triple<Int, Int, Int>,
    val order: Int,
) {
    /** True when this candidate beats [current] (tier, then specificity, then order). */
    fun beats(current: CascadeCandidate?): Boolean {
        if (current == null) return true
        if (tier != current.tier) return tier > current.tier
        val bySpecificity = compareSpecificity(specificity, current.specificity)
        return if (bySpecificity != 0) bySpecificity > 0 else order >= current.order
    }
}

/** Reduces matched rules plus inline declarations to one winner per property. */
private fun collectCascadeWinners(
    rules: List<CssRule>,
    element: HtmlElement,
    ancestors: List<HtmlElement>,
    inline: List<CssDeclaration>,
    pseudoElement: String?,
): Map<String, CascadeCandidate> {
    val winners = LinkedHashMap<String, CascadeCandidate>()
    fun offer(declaration: CssDeclaration, inlineTier: Boolean, specificity: Triple<Int, Int, Int>, order: Int) {
        val tier = when {
            declaration.important && inlineTier -> 3
            declaration.important -> 2
            inlineTier -> 1
            else -> 0
        }
        val candidate = CascadeCandidate(declaration.value, tier, specificity, order)
        if (candidate.beats(winners[declaration.property])) {
            winners[declaration.property] = candidate
        }
    }
    for (rule in rules) {
        val specificity = rule.selectors
            .filter { it.pseudoElement == pseudoElement && it.matches(element, ancestors) }
            .maxWithOrNull { a, b -> compareSpecificity(a.specificity, b.specificity) }
            ?.specificity ?: continue
        for (declaration in rule.declarations) offer(declaration, false, specificity, rule.order)
    }
    inline.forEachIndexed { index, declaration -> offer(declaration, true, Triple(0, 0, 0), index) }
    return winners
}

private fun isQuoted(value: String): Boolean =
    value.length >= 2 && value.first() in setOf('"', '\'') && value.last() == value.first()

private fun compareSpecificity(a: Triple<Int, Int, Int>, b: Triple<Int, Int, Int>): Int = when {
    a.first != b.first -> a.first - b.first
    a.second != b.second -> a.second - b.second
    else -> a.third - b.third
}

/** Substitutes `var(--name)` / `var(--name, fallback)`; null when unresolvable or cyclic. */
private fun substituteVars(value: String, customProperties: Map<String, String>): String? {
    var result = value
    repeat(MAX_VAR_PASSES) {
        val start = result.indexOf("var(")
        if (start < 0) return result.trim()
        val close = matchingParen(result, start + VAR_OPEN.length - 1)
        if (close < 0) return null
        val inner = result.substring(start + VAR_OPEN.length, close)
        val comma = inner.indexOf(',')
        val name = (if (comma < 0) inner else inner.substring(0, comma)).trim()
        val fallback = if (comma < 0) null else inner.substring(comma + 1).trim()
        val replacement = customProperties[name] ?: fallback ?: return null
        result = result.substring(0, start) + replacement + result.substring(close + 1)
    }
    return if ("var(" in result) null else result.trim()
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

private const val MAX_VAR_PASSES: Int = 8
private const val VAR_OPEN: String = "var("
