package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/** Multicol, fragmentation, quotes and counter properties; see HtmlStyleEffects.kt. */
/**
 * The `columns` family: the shorthand takes a column width and/or a
 * column count in either order, the longhands win over it (the cascade
 * map keeps no source order between the aliases, like the scroll
 * families). `auto` stays an explicit enum instead of vanishing.
 */
internal fun HtmlConverter.applyColumns(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("columns")?.let { value ->
        val tokens = splitValueTokens(value.trim().lowercase())
        val parsed = parseColumnsShorthand(tokens, draft)
        if (parsed == null) {
            invalid("columns", value, "a column width and/or a positive integer count, or auto")
        } else {
            parsed.first?.let { draft.props["multicolWidth"] = it }
            parsed.second?.let { draft.props["multicolCount"] = it }
        }
    }
    take("column-width")?.let { value ->
        val width = parseColumnWidth(value.trim().lowercase(), draft)
        if (width == null) {
            invalid("column-width", value, "auto or a positive length")
        } else {
            draft.props["multicolWidth"] = width
        }
    }
    take("column-count")?.let { value ->
        val count = parseColumnCount(value.trim().lowercase())
        if (count == null) {
            invalid("column-count", value, "auto or a positive integer")
        } else {
            draft.props["multicolCount"] = count
        }
    }
}

/** (width, count) from the `columns` shorthand tokens, either may be absent. */
internal fun HtmlConverter.parseColumnsShorthand(
    tokens: List<String>,
    draft: NodeDraft,
): Pair<PropValue?, PropValue?>? {
    if (tokens.size !in 1..2) return null
    var width: PropValue? = null
    var count: PropValue? = null
    // Non-auto tokens first: an `auto` beside one fills the other slot
    // (`columns: auto 2` is an auto width with a count of 2).
    for (token in tokens.filter { it != "auto" }) {
        val asCount = parseColumnCount(token)
        val asWidth = parseColumnWidth(token, draft)
        when {
            // A bare positive integer is a count; `0` is neither.
            asCount != null && asCount !is PropValue.EnumVal && count == null -> count = asCount
            asWidth != null && asWidth !is PropValue.EnumVal && width == null -> width = asWidth
            else -> return null
        }
    }
    repeat(tokens.count { it == "auto" }) {
        when {
            width == null && count == null -> {
                width = PropValue.EnumVal("MulticolWidth", "Auto")
                count = PropValue.EnumVal("MulticolCount", "Auto")
            }
            width == null -> width = PropValue.EnumVal("MulticolWidth", "Auto")
            count == null -> count = PropValue.EnumVal("MulticolCount", "Auto")
            else -> return null
        }
    }
    return width to count
}

/** `column-count` value: `auto` enum or a positive integer. */
internal fun parseColumnCount(token: String): PropValue? = when {
    token == "auto" -> PropValue.EnumVal("MulticolCount", "Auto")
    else -> token.toIntOrNull()?.takeIf { it > 0 }?.let { PropValue.Num(it.toDouble()) }
}

/** `column-width` value: `auto` enum or a positive length (percentages are invalid CSS here). */
internal fun HtmlConverter.parseColumnWidth(token: String, draft: NodeDraft): PropValue? {
    if (token == "auto") return PropValue.EnumVal("MulticolWidth", "Auto")
    val size = parseCssSize(token, viewport, draft.fontSizeDp)
    return (size as? CssSize.Dp)?.value?.takeIf { it > 0.0 }?.let { PropValue.Dim(it, DimUnit.DP) }
}

/** `widows`/`orphans`: a positive integer count of lines. */
internal fun applyPositiveInteger(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
    property: String,
) {
    take(property)?.let { value ->
        val count = value.trim().toIntOrNull()?.takeIf { it > 0 }
        if (count == null) {
            invalid(property, value, "a positive integer")
        } else {
            draft.props[camelCase(property)] = PropValue.Num(count.toDouble())
        }
    }
}

/**
 * `quotes`: `none`/`auto` as an enum, otherwise open/close string
 * pairs as a flat list of the unquoted strings.
 */
internal fun applyQuotes(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("quotes")?.let { value ->
        val text = value.trim()
        when (text.lowercase()) {
            "none" -> draft.props["quotes"] = PropValue.EnumVal("Quotes", "None")
            "auto" -> draft.props["quotes"] = PropValue.EnumVal("Quotes", "Auto")
            else -> {
                val strings = splitValueTokens(text).map { unquoteCssString(it) }
                if (strings.size < 2 || strings.size % 2 != 0 || strings.any { it == null }) {
                    invalid("quotes", value, "none, auto, or pairs of quoted strings")
                } else {
                    draft.props["quotes"] = PropValue.ListVal(
                        strings.filterNotNull().map { PropValue.Str(it) },
                    )
                }
            }
        }
    }
}

/** True when [text] is one quoted CSS string. */
internal fun isQuotedString(text: String): Boolean = unquoteCssString(text.trim()) != null

/** The contents of one quoted CSS string (backslash escapes resolved), or null. */
internal fun unquoteCssString(token: String): String? {
    if (token.length < 2) return null
    val quote = token.first()
    if ((quote != '\'' && quote != '"') || token.last() != quote) return null
    val inner = token.substring(1, token.length - 1)
    if (inner.contains(quote) && !inner.contains("\\$quote")) return null
    return inner.replace("\\$quote", quote.toString()).replace("\\\\", "\\")
}

/**
 * `counter-reset`/`counter-increment`: `none` as an enum, otherwise a
 * name-to-integer map; an omitted integer takes the spec default
 * ([defaultValue]). Counter names are custom idents — CSS-wide
 * keywords and `none` are not valid names.
 */
internal fun applyCounter(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
    property: String,
    defaultValue: Int,
) {
    take(property)?.let { value ->
        val text = value.trim()
        if (text.lowercase() == "none") {
            draft.props[camelCase(property)] = PropValue.EnumVal(pascalCase(property), "None")
            return@let
        }
        val tokens = splitValueTokens(text)
        val counters = linkedMapOf<String, PropValue>()
        var index = 0
        var valid = tokens.isNotEmpty()
        while (valid && index < tokens.size) {
            val name = tokens[index]
            if (!isCounterName(name)) {
                valid = false
                break
            }
            val explicit = tokens.getOrNull(index + 1)?.toIntOrNull()
            counters[name] = PropValue.Num((explicit ?: defaultValue).toDouble())
            index += if (explicit != null) 2 else 1
        }
        if (!valid) {
            invalid(property, value, "none, or counter names with optional integers")
        } else {
            draft.props[camelCase(property)] = PropValue.MapVal(counters)
        }
    }
}

/** A counter name: a custom ident that is not a reserved keyword. */
internal fun isCounterName(token: String): Boolean =
    COUNTER_NAME_PATTERN.matches(token) && token.lowercase() !in RESERVED_COUNTER_NAMES

internal val COUNTER_NAME_PATTERN: Regex = Regex("""-?[A-Za-z_][A-Za-z0-9_-]*""")

internal val RESERVED_COUNTER_NAMES: Set<String> = setOf(
    "none",
    "default",
    "inherit",
    "initial",
    "unset",
    "revert",
    "revert-layer",
)
