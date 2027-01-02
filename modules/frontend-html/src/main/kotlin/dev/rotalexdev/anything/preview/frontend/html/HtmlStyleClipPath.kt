package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * `clip-path` basic shapes as typed props: the shape kind as an enum
 * plus the normalized shape text, validated against each shape's
 * grammar so an unreadable value warns and stays raw. Split out of
 * HtmlStyleEffects.kt, which see for the effects family as a whole.
 */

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
