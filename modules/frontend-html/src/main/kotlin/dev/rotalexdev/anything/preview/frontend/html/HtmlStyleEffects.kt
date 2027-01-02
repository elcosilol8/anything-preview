package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Effects, multicol/fragmentation and text/counter properties as typed
 * props, validated against their grammars so an unreadable value warns
 * (`html.invalid-value`) and stays raw instead of passing verbatim:
 * `isolation`/`mix-blend-mode`/`font-kerning`/`break-inside`/
 * `column-span` as keyword enums, `background-blend-mode` as a list of
 * blend enums, `clip-path` as a shape enum plus the normalized basic
 * shape, the `columns` family as `multicolCount`/`multicolWidth` (the
 * plain `columnCount` prop already means grid columns), `widows`/
 * `orphans` as positive integers, `quotes` as the unquoted string
 * pairs, and `counter-reset`/`counter-increment` as name-to-integer
 * maps with the spec defaults (0 / 1) filled in. The renderer does
 * not consume these yet — like `cursor`, they are interpreted IR a
 * paint/text surface can read, not a claim that blending, clipping,
 * multicol layout or generated counters render. Limits: `clip-path`
 * covers the basic shapes (`circle`/`ellipse`/`inset`/`polygon`/
 * `rect`/`xywh`/`path`/`url`/`none`); `path()` data and `url()`
 * targets are preserved, not resolved, and position arguments are
 * token-validated, not resolved to coordinates.
 */
internal fun HtmlConverter.applyEffectsCss(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyKeywordEnum(draft, take, invalid, "isolation", "Isolation", ISOLATION_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "mix-blend-mode", "BlendMode", BLEND_MODE_KEYWORDS)
    applyBackgroundBlendMode(draft, take, invalid)
    applyClipPath(draft, take, invalid)
    applyColumns(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "column-span", "ColumnSpan", COLUMN_SPAN_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "break-inside", "BreakInside", BREAK_INSIDE_KEYWORDS)
    applyPositiveInteger(draft, take, invalid, "widows")
    applyPositiveInteger(draft, take, invalid, "orphans")
    applyKeywordEnum(draft, take, invalid, "font-kerning", "FontKerning", FONT_KERNING_KEYWORDS)
    applyQuotes(draft, take, invalid)
    applyCounter(draft, take, invalid, "counter-reset", defaultValue = 0)
    applyCounter(draft, take, invalid, "counter-increment", defaultValue = 1)
}

internal val ISOLATION_KEYWORDS: Map<String, String> = keywordMap("auto", "isolate")

internal val BLEND_MODE_KEYWORDS: Map<String, String> = keywordMap(
    "normal", "multiply", "screen", "overlay", "darken", "lighten",
    "color-dodge", "color-burn", "hard-light", "soft-light",
    "difference", "exclusion", "hue", "saturation", "color", "luminosity",
    "plus-darker", "plus-lighter",
)

internal val COLUMN_SPAN_KEYWORDS: Map<String, String> = keywordMap("none", "all")

internal val BREAK_INSIDE_KEYWORDS: Map<String, String> =
    keywordMap("auto", "avoid", "avoid-page", "avoid-column", "avoid-region")

internal val FONT_KERNING_KEYWORDS: Map<String, String> = keywordMap("auto", "normal", "none")

/** `background-blend-mode`: one blend keyword per background layer. */
internal fun applyBackgroundBlendMode(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-blend-mode")?.let { value ->
        val keywords = value.split(',').map { it.trim().lowercase() }
        if (keywords.isEmpty() || keywords.any { it !in BLEND_MODE_KEYWORDS }) {
            invalid(
                "background-blend-mode",
                value,
                "a comma-separated list of ${BLEND_MODE_KEYWORDS.keys.joinToString(", ")}",
            )
        } else {
            draft.props["backgroundBlendMode"] = PropValue.ListVal(
                keywords.map { PropValue.EnumVal("BlendMode", BLEND_MODE_KEYWORDS.getValue(it)) },
            )
        }
    }
}

/**
 * `clip-path` basic shapes: the shape kind as an enum plus the
 * normalized shape text (lowercase function name, collapsed inner
 * whitespace), so a paint surface reads typed data instead of
 * re-parsing the raw declaration.
 */
internal fun HtmlConverter.applyClipPath(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("clip-path")?.let { value ->
        val text = value.trim()
        val shape = parseClipPathShape(text, draft)
        if (shape == null) {
            invalid(
                "clip-path",
                value,
                "none, url(...), or a basic shape: circle(), ellipse(), inset(), " +
                    "polygon(), rect(), xywh() or path()",
            )
        } else {
            draft.props["clipPathShape"] = PropValue.EnumVal("ClipPathShape", shape)
            if (shape != "None") {
                val open = text.indexOf('(')
                val inner = text.substring(open + 1, text.length - 1).trim()
                    .replace(Regex("\\s+"), " ")
                draft.props["clipPath"] = PropValue.Str("${text.substring(0, open).lowercase()}($inner)")
            }
        }
    }
}

/** The validated `clip-path` shape name (`Circle`, `Polygon`, …), or null. */
internal fun HtmlConverter.parseClipPathShape(text: String, draft: NodeDraft): String? {
    if (text.lowercase() == "none") return "None"
    val open = text.indexOf('(')
    if (open <= 0 || !text.endsWith(")")) return null
    val function = text.substring(0, open).trim().lowercase()
    val inner = text.substring(open + 1, text.length - 1).trim()
    if (inner.isEmpty() || inner.contains('(') || inner.contains(')')) return null
    val valid = when (function) {
        "url" -> inner.none { it.isWhitespace() } &&
            inner.trim('\'', '"').isNotEmpty()
        "circle" -> isValidRadialShape(inner, draft, radii = 1)
        "ellipse" -> isValidRadialShape(inner, draft, radii = 2)
        "inset" -> isValidInsetShape(inner, draft)
        "polygon" -> isValidPolygonShape(inner, draft)
        "rect" -> isValidRectShape(inner, draft, allowAuto = true)
        "xywh" -> isValidRectShape(inner, draft, allowAuto = false)
        "path" -> isQuotedString(inner)
        else -> false
    }
    return if (valid) pascalCase(function) else null
}

/** `circle(<radius>? at <position>?)` / `ellipse(<rx> <ry>? at …?)`. */
internal fun HtmlConverter.isValidRadialShape(inner: String, draft: NodeDraft, radii: Int): Boolean {
    val tokens = splitValueTokens(inner.lowercase())
    val atIndex = tokens.indexOf("at")
    val radiusTokens = if (atIndex < 0) tokens else tokens.subList(0, atIndex)
    val positionTokens = if (atIndex < 0) emptyList() else tokens.subList(atIndex + 1, tokens.size)
    // `circle` takes at most one radius, `ellipse` both or neither.
    val radiusCountValid = radiusTokens.isEmpty() || radiusTokens.size == radii ||
        (radii == 1 && radiusTokens.size == 1)
    val radiusValid = radiusCountValid && radiusTokens.all {
        it == "closest-side" || it == "farthest-side" || isLengthPercent(it, draft, allowNegative = false)
    }
    return radiusValid && isValidPositionTokens(positionTokens, draft)
}

/** Position keywords / length-percentages, optionally offset (`right 10px`). */
internal fun HtmlConverter.isValidPositionTokens(tokens: List<String>, draft: NodeDraft): Boolean {
    if (tokens.isEmpty()) return true
    if (tokens.size > 4) return false
    val keywords = setOf("left", "right", "top", "bottom", "center")
    return tokens.all { it in keywords || isLengthPercent(it, draft, allowNegative = true) }
}

/** `inset(<length-percentage>{1,4} [round <radius>{1,4}]?)`. */
internal fun HtmlConverter.isValidInsetShape(inner: String, draft: NodeDraft): Boolean {
    val tokens = splitValueTokens(inner.lowercase())
    val roundIndex = tokens.indexOf("round")
    val offsets = if (roundIndex < 0) tokens else tokens.subList(0, roundIndex)
    val radii = if (roundIndex < 0) emptyList() else tokens.subList(roundIndex + 1, tokens.size)
    return offsets.size in 1..4 &&
        offsets.all { isLengthPercent(it, draft, allowNegative = true) } &&
        (roundIndex < 0 || isValidRadiusTokens(radii, draft))
}

/** `rect(<top> <right> <bottom> <left> …)` / `xywh(<x> <y> <w> <h> …)`, `auto` allowed in `rect`. */
internal fun HtmlConverter.isValidRectShape(inner: String, draft: NodeDraft, allowAuto: Boolean): Boolean {
    val tokens = splitValueTokens(inner.lowercase())
    val roundIndex = tokens.indexOf("round")
    val offsets = if (roundIndex < 0) tokens else tokens.subList(0, roundIndex)
    val radii = if (roundIndex < 0) emptyList() else tokens.subList(roundIndex + 1, tokens.size)
    return offsets.size == 4 &&
        offsets.all { (allowAuto && it == "auto") || isLengthPercent(it, draft, allowNegative = true) } &&
        (roundIndex < 0 || isValidRadiusTokens(radii, draft))
}

/** Corner radii after `round`: 1–4 length-percentages, optionally `/` 1–4 more. */
internal fun HtmlConverter.isValidRadiusTokens(tokens: List<String>, draft: NodeDraft): Boolean {
    val slashIndex = tokens.indexOf("/")
    val groups = if (slashIndex < 0) {
        listOf(tokens)
    } else {
        listOf(tokens.subList(0, slashIndex), tokens.subList(slashIndex + 1, tokens.size))
    }
    return groups.all { group ->
        group.size in 1..4 && group.all { isLengthPercent(it, draft, allowNegative = false) }
    }
}

/** `polygon([evenodd|nonzero ,]? <length-percentage> <length-percentage> [, …]+)`. */
internal fun HtmlConverter.isValidPolygonShape(inner: String, draft: NodeDraft): Boolean {
    val parts = inner.lowercase().split(',').map { it.trim() }
    val points = if (parts.firstOrNull() in setOf("evenodd", "nonzero")) parts.drop(1) else parts
    return points.size >= 3 && points.all { point ->
        val coordinates = splitValueTokens(point)
        coordinates.size == 2 && coordinates.all { isLengthPercent(it, draft, allowNegative = true) }
    }
}

/** A length or percentage token (`calc()` included); sizing keywords are not. */
internal fun HtmlConverter.isLengthPercent(token: String, draft: NodeDraft, allowNegative: Boolean): Boolean =
    when (val size = parseCssSize(token, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> allowNegative || size.value >= 0.0
        is CssSize.Fraction -> allowNegative || size.value >= 0.0
        is CssSize.Mixed -> true
        else -> false
    }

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
