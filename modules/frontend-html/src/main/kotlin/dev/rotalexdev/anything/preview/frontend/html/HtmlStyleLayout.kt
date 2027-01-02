package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Flex/grid alignment: the `place-*` and `flex-flow` shorthands land
 * first and their longhands override them, the same shorthand-then-
 * longhand order [applyBox] uses (the cascade map keeps no source
 * order between different properties, declared there too).
 */
internal fun HtmlConverter.applyFlex(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyPlaceShorthands(draft, take, invalid)
    applyFlexFlow(draft, take, invalid)
    take("flex-direction")?.let { draft.props["flexDirection"] = PropValue.Str(it.trim().lowercase()) }
    take("flex-wrap")?.let { applyFlexWrap(draft, it) }
    for (property in listOf("justify-content", "align-items", "align-content", "align-self")) {
        take(property)?.let { draft.props[camelCase(property)] = PropValue.Str(it.trim().lowercase()) }
    }
    applyGap(draft, take, invalid)
    applyFlexSizing(draft, take, invalid)
    applyGrid(draft, take, invalid)
}

private fun applyFlexWrap(draft: NodeDraft, value: String) {
    val keyword = value.trim().lowercase()
    draft.props["flexWrap"] = PropValue.Str(keyword)
    if (keyword != "nowrap") {
        draft.props["wrap"] = PropValue.Bool(true)
    } else {
        draft.props.remove("wrap")
    }
}

/** Parsed `flex-flow`: direction and/or wrap keyword, either may be absent. */
internal class FlexFlow(val direction: String?, val wrap: String?)

internal val FLEX_DIRECTIONS: Set<String> =
    setOf("row", "row-reverse", "column", "column-reverse")

internal val FLEX_WRAPS: Set<String> = setOf("nowrap", "wrap", "wrap-reverse")

/**
 * `flex-flow` value: one direction and/or one wrap keyword, in any
 * order; null when a token is neither, or a kind repeats.
 */
internal fun parseFlexFlow(value: String): FlexFlow? {
    val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty() || tokens.size > 2) return null
    var direction: String? = null
    var wrap: String? = null
    for (token in tokens) {
        when (token) {
            in FLEX_DIRECTIONS -> if (direction != null) return null else direction = token
            in FLEX_WRAPS -> if (wrap != null) return null else wrap = token
            else -> return null
        }
    }
    return FlexFlow(direction, wrap)
}

private fun applyFlexFlow(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("flex-flow")?.let { value ->
        val flow = parseFlexFlow(value)
        if (flow == null) {
            invalid("flex-flow", value, "a flex direction and/or wrap keyword")
        } else {
            // Shorthand resets both longhands: an absent component is
            // its initial value, which the longhand takes below may
            // still override.
            draft.props["flexDirection"] = PropValue.Str(flow.direction ?: "row")
            applyFlexWrap(draft, flow.wrap ?: "nowrap")
        }
    }
}

/** Box-alignment keywords the `place-*`/`justify-*` values may use. */
internal val ALIGNMENT_KEYWORDS: Set<String> = setOf(
    "normal", "stretch", "center", "start", "end",
    "flex-start", "flex-end", "self-start", "self-end",
    "left", "right", "baseline",
    "space-between", "space-around", "space-evenly", "auto",
)

private val DISTRIBUTION_KEYWORDS: Set<String> =
    setOf("space-between", "space-around", "space-evenly")

/**
 * One alignment value (a `place-*` component or a `justify-*`
 * longhand): an optional `safe`/`unsafe` overflow prefix and the
 * `first`/`last baseline` two-token form normalize to the bare
 * keyword the renderer reads; null when unreadable or when [allowAuto]
 * / [allowDistribution] exclude the keyword for this property.
 */
internal fun parseAlignment(value: String, allowAuto: Boolean = false, allowDistribution: Boolean = false): String? {
    val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val keyword = when {
        tokens.size == 1 -> tokens[0]
        tokens.size == 2 && tokens[0] in setOf("safe", "unsafe") -> tokens[1]
        tokens.size == 2 && tokens[0] in setOf("first", "last") && tokens[1] == "baseline" -> "baseline"
        else -> return null
    }
    if (keyword !in ALIGNMENT_KEYWORDS) return null
    if (keyword == "auto" && !allowAuto) return null
    if (keyword in DISTRIBUTION_KEYWORDS && !allowDistribution) return null
    return keyword
}

/**
 * A `place-*` value as (align, justify): one component sets both
 * axes, two set align then justify. The combined `safe center`
 * single-axis form is one component, so token count alone cannot
 * split; components are peeled greedily from the left.
 */
internal fun parsePlace(
    value: String,
    allowAuto: Boolean = false,
    allowDistribution: Boolean = false,
): Pair<String, String>? {
    val tokens = value.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null
    fun component(from: Int): Pair<String, Int>? {
        for (size in 2 downTo 1) {
            if (from + size > tokens.size) continue
            val parsed = parseAlignment(
                tokens.subList(from, from + size).joinToString(" "),
                allowAuto,
                allowDistribution,
            )
            if (parsed != null) return parsed to from + size
        }
        return null
    }
    val (align, next) = component(0) ?: return null
    if (next == tokens.size) return align to align
    val (justify, end) = component(next) ?: return null
    return if (end == tokens.size) align to justify else null
}

/**
 * `place-items`/`place-content`/`place-self` expand onto the align/
 * justify longhand props the renderer already reads, and the
 * `justify-items`/`justify-self` longhands land beside them;
 * `justify-content`/`align-*` longhands taken afterwards override.
 */
private fun applyPlaceShorthands(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    fun place(
        property: String,
        alignProp: String,
        justifyProp: String,
        allowAuto: Boolean = false,
        allowDistribution: Boolean = false,
    ) {
        take(property)?.let { value ->
            val parsed = parsePlace(value, allowAuto, allowDistribution)
            if (parsed == null) {
                invalid(property, value, "one or two alignment keywords")
            } else {
                draft.props[alignProp] = PropValue.Str(parsed.first)
                draft.props[justifyProp] = justifyPropValue(justifyProp, parsed.second)
            }
        }
    }
    place("place-items", "alignItems", "justifyItems")
    place("place-content", "alignContent", "justifyContent", allowDistribution = true)
    place("place-self", "alignSelf", "justifySelf", allowAuto = true)
    take("justify-items")?.let { value ->
        val parsed = parseAlignment(value)
        if (parsed == null) {
            invalid("justify-items", value, "an alignment keyword")
        } else {
            draft.props["justifyItems"] = justifyPropValue("justifyItems", parsed)
        }
    }
    take("justify-self")?.let { value ->
        val parsed = parseAlignment(value, allowAuto = true)
        if (parsed == null) {
            invalid("justify-self", value, "an alignment keyword or auto")
        } else {
            draft.props["justifySelf"] = justifyPropValue("justifySelf", parsed)
        }
    }
}

internal fun HtmlConverter.applyGap(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("gap")?.let { value ->
        val tokens = splitValueTokens(value)
        val row = tokens.getOrNull(0)?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) }
        val column = tokens.getOrNull(1)?.let { cssLengthDp(it, viewport, fontSizeDp = draft.fontSizeDp) } ?: row
        if (row == null || column == null) {
            invalid("gap", value, "one or two lengths")
        } else {
            draft.props["rowGap"] = PropValue.Dim(row, DimUnit.DP)
            draft.props["columnGap"] = PropValue.Dim(column, DimUnit.DP)
            draft.props["gap"] = PropValue.Dim(row, DimUnit.DP)
        }
    }
    for (property in listOf("row-gap", "column-gap")) {
        take(property)?.let { value ->
            val dp = cssLengthDp(value, viewport, fontSizeDp = draft.fontSizeDp)
            if (dp == null) {
                invalid(property, value, "a length")
            } else {
                draft.props[camelCase(property)] = PropValue.Dim(dp, DimUnit.DP)
            }
        }
    }
}

/**
 * Grid container/item declarations interpreted into the shared renderer
 * vocabulary: track lists land as normalized strings (`gridTemplateColumns`/
 * `gridTemplateRows`/`gridAutoColumns`/`gridAutoRows`, lengths resolved to
 * px against the viewport/font so the renderer only reads px/dp/%/fr/auto)
 * plus the declared track counts, `grid-template-areas` as
 * `gridTemplateAreas` plus its shape counts, and `grid-area` as `gridArea`.
 * Malformed values warn through [invalid] and stay raw; nothing is
 * half-applied.
 */
internal fun HtmlConverter.applyGrid(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for (property in listOf("grid-template-columns", "grid-template-rows")) {
        take(property)?.let { value ->
            val normalized = normalizeGridTrackList(draft, value)
            if (normalized == null) {
                invalid(property, value, "a track list (lengths, %, fr, auto, repeat(n, …), minmax(a, b)) or none")
            } else {
                draft.props[camelCase(property)] = PropValue.Str(normalized)
                val count = gridTrackListCount(normalized)
                if (count > 0) {
                    val key = if (property.endsWith("columns")) "columnCount" else "rowCount"
                    draft.props[key] = PropValue.Num(count.toDouble())
                }
            }
        }
    }
    take("grid-template-areas")?.let { value ->
        if (value.trim().equals("none", ignoreCase = true)) {
            draft.props["gridTemplateAreas"] = PropValue.Str("none")
        } else {
            val shape = gridAreasShape(value)
            if (shape == null) {
                invalid("grid-template-areas", value, "quoted rows of area names forming rectangles, or none")
            } else {
                draft.props["gridTemplateAreas"] = PropValue.Str(value.trim())
                if ("columnCount" !in draft.props) draft.props["columnCount"] = PropValue.Num(shape.first.toDouble())
                if ("rowCount" !in draft.props) draft.props["rowCount"] = PropValue.Num(shape.second.toDouble())
            }
        }
    }
    for ((property, countKey) in listOf(
        "grid-auto-columns" to "gridAutoColumnCount",
        "grid-auto-rows" to "gridAutoRowCount",
    )) {
        take(property)?.let { value ->
            val normalized = normalizeGridTrackList(draft, value)?.takeIf { it != "none" }
            if (normalized == null) {
                invalid(property, value, "a track size (length, %, fr, auto or minmax(a, b))")
            } else {
                draft.props[camelCase(property)] = PropValue.Str(normalized)
                draft.props[countKey] = PropValue.Num(gridTrackListCount(normalized).toDouble())
            }
        }
    }
    take("grid-area")?.let { value ->
        if (isValidGridArea(value)) {
            draft.props["gridArea"] = PropValue.Str(value.trim())
            applyGridAreaDecomposition(draft, value.trim())
        } else {
            invalid("grid-area", value, "an area name or row / column / row-end / column-end lines")
        }
    }
}

/**
 * The parsed form of a valid `grid-area`, beside the normalized string
 * the renderer resolves: a name lands as `gridAreaName`, numeric parts
 * decompose to the start-line/span props (explicit longhands applied
 * later in the pipeline override them, as in CSS).
 */
internal fun applyGridAreaDecomposition(draft: NodeDraft, value: String) {
    if ('/' !in value && GRID_IDENT.matches(value) && value.lowercase() !in setOf("auto", "span")) {
        draft.props["gridAreaName"] = PropValue.Str(value)
        return
    }
    val parts = value.split('/').map { it.trim().lowercase() }
    decomposeGridAreaAxis(draft, parts.getOrNull(0), parts.getOrNull(2), "gridRowStart", "rowSpan")
    decomposeGridAreaAxis(draft, parts.getOrNull(1), parts.getOrNull(3), "gridColumnStart", "columnSpan")
}

/** One axis of a numeric `grid-area`: start line and/or span as typed props. */
private fun decomposeGridAreaAxis(
    draft: NodeDraft,
    startToken: String?,
    endToken: String?,
    startKey: String,
    spanKey: String,
) {
    fun line(token: String?): Int? = token?.toIntOrNull()?.takeIf { it != 0 }
    fun span(token: String?): Int? = token
        ?.takeIf { it.startsWith("span") }
        ?.removePrefix("span")?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    val start = line(startToken)
    val end = line(endToken)
    val resolvedSpan = span(endToken)
        ?: if (start != null && end != null) (end - start).takeIf { it > 0 } else span(startToken)
    val resolvedStart = start ?: if (end != null && span(startToken) != null) end - span(startToken)!! else null
    resolvedStart?.let { draft.props[startKey] = PropValue.Num(it.toDouble()) }
    resolvedSpan?.let { draft.props[spanKey] = PropValue.Num(it.toDouble()) }
}

private val GRID_LENGTH: Regex = Regex("""^(\d+(?:\.\d+)?|\.\d+)([a-z%]+)?$""")
private val GRID_IDENT: Regex = Regex("""^-?[A-Za-z_][A-Za-z0-9_-]*$""")

/**
 * A track list normalized for the renderer: keywords lowercased, lengths
 * resolved to px, `repeat()`/`minmax()` structure kept. Null when any
 * token is outside the supported grammar (`calc()`, `fit-content()`,
 * `repeat(auto-fill, …)`, negative or unitless-nonzero sizes).
 */
internal fun HtmlConverter.normalizeGridTrackList(draft: NodeDraft, value: String): String? {
    val text = value.trim().lowercase()
    if (text == "none") return "none"
    val normalized = mutableListOf<String>()
    var expanded = 0
    for (token in splitGridTokens(text)) {
        when {
            token.startsWith("[") -> {
                val names = token.removeSurrounding("[", "]").trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (!token.endsWith("]") || names.isEmpty() || names.any { !GRID_IDENT.matches(it) }) return null
                normalized += token
            }
            token.startsWith("repeat(") -> {
                val repeat = normalizeGridRepeat(draft, token) ?: return null
                expanded += repeat.second
                if (expanded > 1000) return null
                normalized += repeat.first
            }
            else -> {
                normalized += normalizeGridTrack(draft, token) ?: return null
                expanded++
                if (expanded > 1000) return null
            }
        }
    }
    return normalized.takeIf { expanded > 0 }?.joinToString(" ")
}

/** `repeat(n, …)` normalized, with its expanded track count. */
private fun HtmlConverter.normalizeGridRepeat(draft: NodeDraft, token: String): Pair<String, Int>? {
    if (!token.endsWith(")")) return null
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = gridTopLevelComma(inner) ?: return null
    val count = inner.substring(0, comma).trim().toIntOrNull()?.takeIf { it in 1..1000 } ?: return null
    val tracks = mutableListOf<String>()
    for (part in splitGridTokens(inner.substring(comma + 1))) {
        if (part.startsWith("[")) {
            tracks += part
        } else {
            if (part.startsWith("repeat(")) return null
            tracks += normalizeGridTrack(draft, part) ?: return null
        }
    }
    val trackCount = tracks.count { !it.startsWith("[") }
    if (trackCount == 0 || trackCount * count > 1000) return null
    return "repeat($count, ${tracks.joinToString(" ")})" to trackCount * count
}

/** One track token normalized; null when unsupported. */
private fun HtmlConverter.normalizeGridTrack(draft: NodeDraft, token: String): String? = when {
    token in setOf("auto", "min-content", "max-content") -> token
    token.startsWith("minmax(") && token.endsWith(")") -> {
        val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
        val comma = gridTopLevelComma(inner)
        val min = comma?.let { normalizeGridBound(draft, inner.substring(0, it), allowFr = false) }
        val max = comma?.let { normalizeGridBound(draft, inner.substring(it + 1), allowFr = true) }
        if (min == null || max == null) null else "minmax($min, $max)"
    }
    else -> normalizeGridBound(draft, token, allowFr = true)
}

/** A track size bound: `%`/`fr` kept, lengths resolved to px, `auto` kept. */
private fun HtmlConverter.normalizeGridBound(draft: NodeDraft, token: String, allowFr: Boolean): String? {
    val text = token.trim()
    if (text in setOf("auto", "min-content", "max-content")) return text
    val match = GRID_LENGTH.matchEntire(text) ?: return null
    val number = match.groupValues[1]
    return when (val unit = match.groupValues[2]) {
        "%" -> "$number%"
        "fr" -> if (allowFr) "$number$unit" else null
        "px", "dp" -> "$number$unit"
        "" -> if (number.toDoubleOrNull() == 0.0) "0px" else null
        else -> cssLengthDp(text, viewport, fontSizeDp = draft.fontSizeDp)
            ?.takeIf { it >= 0.0 }
            ?.let { dp -> "${formatGridDp(dp)}px" }
    }
}

private fun formatGridDp(dp: Double): String =
    if (dp == dp.toLong().toDouble()) dp.toLong().toString() else dp.toString()

/** Expanded track count of a normalized track list (`none` counts 0). */
internal fun gridTrackListCount(normalized: String): Int {
    if (normalized == "none") return 0
    var count = 0
    for (token in splitGridTokens(normalized)) {
        when {
            token.startsWith("[") -> Unit
            token.startsWith("repeat(") -> {
                val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
                val comma = gridTopLevelComma(inner) ?: continue
                val repeat = inner.substring(0, comma).trim().toIntOrNull() ?: continue
                count += repeat * splitGridTokens(inner.substring(comma + 1)).count { !it.startsWith("[") }
            }
            else -> count++
        }
    }
    return count
}

/**
 * Shape (columns to rows) of a `grid-template-areas` value, or null when
 * malformed: unquoted, ragged rows, bad names, or a name whose cells do
 * not form one filled rectangle (invalid as a whole in CSS).
 */
internal fun gridAreasShape(value: String): Pair<Int, Int>? {
    val rows = mutableListOf<List<String?>>()
    var index = 0
    val text = value.trim()
    while (index < text.length) {
        val char = text[index]
        when {
            char.isWhitespace() -> index++
            char == '\'' || char == '"' -> {
                val end = text.indexOf(char, index + 1)
                if (end < 0) return null
                val cells = text.substring(index + 1, end).trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (cells.isEmpty()) return null
                rows += cells.map { if (it.all { cell -> cell == '.' }) null else it }
                index = end + 1
            }
            else -> return null
        }
    }
    if (rows.isEmpty()) return null
    val columns = rows.first().size
    if (columns == 0 || rows.any { it.size != columns }) return null
    val names = rows.flatten().filterNotNull()
    if (names.any { !GRID_IDENT.matches(it) }) return null
    for (name in names.distinct()) {
        val cells = rows.flatMapIndexed { row, line ->
            line.mapIndexedNotNull { column, cell -> if (cell == name) row to column else null }
        }
        val rowSpan = cells.maxOf { it.first } - cells.minOf { it.first } + 1
        val columnSpan = cells.maxOf { it.second } - cells.minOf { it.second } + 1
        if (cells.size != rowSpan * columnSpan) return null
    }
    return columns to rows.size
}

/** A `grid-area` value: one area name, or 1–4 numeric line/`span N`/`auto` parts. */
internal fun isValidGridArea(value: String): Boolean {
    val text = value.trim()
    if (text.isEmpty()) return false
    if ('/' !in text && GRID_IDENT.matches(text) && text.lowercase() !in setOf("auto", "span")) return true
    val parts = text.split('/').map { it.trim().lowercase() }
    if (parts.size !in 1..4) return false
    return parts.all { part ->
        part == "auto" ||
            part.toIntOrNull()?.let { it != 0 } == true ||
            (part.startsWith("span") && part.removePrefix("span").trim().toIntOrNull()?.let { it > 0 } == true)
    }
}

/** Splits on top-level whitespace, keeping `(…)` and `[…]` groups whole. */
internal fun splitGridTokens(value: String): List<String> {
    val tokens = mutableListOf<String>()
    var depth = 0
    var start = -1
    for (index in value.indices) {
        val char = value[index]
        when {
            char == '(' || char == '[' -> {
                if (start < 0) start = index
                depth++
            }
            char == ')' || char == ']' -> depth--
            char.isWhitespace() && depth == 0 -> {
                if (start >= 0) {
                    tokens += value.substring(start, index)
                    start = -1
                }
            }
            else -> if (start < 0) start = index
        }
    }
    if (start >= 0) tokens += value.substring(start)
    return tokens
}

/** Index of the first comma outside any nested parentheses, or null. */
internal fun gridTopLevelComma(value: String): Int? {
    var depth = 0
    for (index in value.indices) {
        when (value[index]) {
            '(' -> depth++
            ')' -> depth--
            ',' -> if (depth == 0) return index
        }
    }
    return null
}

/** Properties preserved verbatim as camelCase string props (declared, not interpreted). */
internal val RAW_PROP_PROPERTIES: List<String> = listOf(
    "cursor",
    "text-decoration",
    "list-style-type",
    "pointer-events",
    "user-select",
)

internal val BORDER_STYLES: Set<String> = setOf(
    "none", "hidden", "solid", "dashed", "dotted", "double", "groove", "ridge", "inset", "outset",
)

internal val FONT_SIZE_KEYWORDS: Map<String, Double> = mapOf(
    "xx-small" to 9.0,
    "x-small" to 10.0,
    "small" to 13.0,
    "medium" to 16.0,
    "large" to 18.0,
    "x-large" to 24.0,
    "xx-large" to 32.0,
)

/** `font-size` → `fontSize`, the IR prop spelling. */
internal fun camelCase(name: String): String = name.split('-').filter { it.isNotEmpty() }
    .mapIndexed { index, part ->
        if (index == 0) part else part.replaceFirstChar { it.uppercaseChar() }
    }
    .joinToString("")

/**
 * `justify-items`/`justify-self` as typed enums (like `vertical-align`),
 * so the value is interpreted data the grid strategy reads, not a
 * verbatim string; `justify-content` keeps its historical Str form.
 */
private fun justifyPropValue(prop: String, keyword: String): PropValue = when (prop) {
    "justifyItems" -> PropValue.EnumVal("JustifyItems", enumName(keyword))
    "justifySelf" -> PropValue.EnumVal("JustifySelf", enumName(keyword))
    else -> PropValue.Str(keyword)
}
