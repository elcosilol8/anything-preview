package dev.rotalexdev.anything.preview.frontend.html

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
 * pairs, `counter-reset`/`counter-set`/`counter-increment` as
 * name-to-integer maps with the spec defaults (0 / 0 / 1) filled in,
 * and `content` as parsed generated-content parts. The counter maps
 * and `content` are consumed by the converter itself (generated
 * `::before`/`::after` text in document order, see HtmlCounters.kt).
 * The renderer consumes `isolation`/`mix-blend-mode` (one group
 * layer per node) and `clip-path` basic shapes (resolved against
 * the node's border box at paint), and the multicol family at
 * layout (`multicolCount`/`multicolWidth`, `column-span: all`,
 * `break-inside` by construction; `widows`/`orphans` stay declared,
 * with no line fragmentation to govern); `background-blend-mode`
 * stays unconsumed because the renderer paints a single background
 * color, with no background layers to blend. Limits: `clip-path`
 * covers the basic shapes (`circle`/`ellipse`/`inset`/`polygon`/
 * `rect`/`xywh`/`path`/`url`/`none`); `path()` data and `url()`
 * targets are preserved, not resolved, and degrade to no clip at
 * paint.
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
    applyCounter(draft, take, invalid, "counter-set", defaultValue = 0)
    applyCounter(draft, take, invalid, "counter-increment", defaultValue = 1)
    applyContent(draft, take, invalid)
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
    val radiusCountValid = radiusTokens.isEmpty() ||
        radiusTokens.size == radii ||
        (radii == 1 && radiusTokens.size == 1)
    val radiusValid = radiusCountValid &&
        radiusTokens.all {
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
    return points.size >= 3 &&
        points.all { point ->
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
 * `content`: `normal`/`none` as a `Content` enum, otherwise the parsed
 * parts as a list of typed descriptors (`text:…`, `counter:name:style`,
 * `counters:name:separator:style`, `open-quote`, `attr:name`) plus the
 * parsed value on the draft, which the converter evaluates against the
 * live counters when it generates the box. Image/`url()` content is
 * outside the grammar and stays raw with a warning.
 */
internal fun applyContent(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("content")?.let { value ->
        val parsed = parseContent(value)
        if (parsed == null) {
            invalid(
                "content",
                value,
                "normal, none, or strings, counter()/counters(), " +
                    "open-quote/close-quote and attr() parts",
            )
        } else {
            draft.contentValue = parsed
            draft.props["content"] = when (parsed) {
                ContentValue.Normal -> PropValue.EnumVal("Content", "Normal")
                ContentValue.None -> PropValue.EnumVal("Content", "None")
                is ContentValue.Parts -> PropValue.ListVal(
                    parsed.parts.map { PropValue.Str(contentPartDescriptor(it)) },
                )
            }
            parsed.altText()?.let { draft.props["contentAlt"] = PropValue.Str(it) }
        }
    }
}

private fun ContentValue.altText(): String? = (this as? ContentValue.Parts)?.alt

private fun contentPartDescriptor(part: ContentPart): String = when (part) {
    is ContentPart.Text -> "text:${part.text}"
    is ContentPart.Counter -> "counter:${part.name}:${part.style}"
    is ContentPart.Counters -> "counters:${part.name}:${part.separator}:${part.style}"
    ContentPart.OpenQuote -> "open-quote"
    ContentPart.CloseQuote -> "close-quote"
    ContentPart.NoOpenQuote -> "no-open-quote"
    ContentPart.NoCloseQuote -> "no-close-quote"
    is ContentPart.Attr -> "attr:${part.name}"
}
