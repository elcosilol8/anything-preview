package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * The remaining paint/text properties as typed props, validated
 * against their grammars so each changes the IR beyond a verbatim
 * string and an unreadable value warns (`html.invalid-value`) and
 * stays raw: `float`/`clear`/`image-rendering`/`break-before`/
 * `break-after`/`unicode-bidi` as keyword enums, `clip` as a rect map
 * of dp/auto sides, `backdrop-filter` as a list of filter-function
 * maps, `mask-image` reusing the background image-layer parser,
 * `column-rule` decomposed into width/style/color props, and the SVG
 * presentation properties (`fill`/`stroke` as colors or paint maps,
 * `stroke-width` as a dim, `stroke-dasharray` as a dim list,
 * `stroke-linecap` as an enum). The renderer paints `clip` rects,
 * gradient `mask-image` layers and `columnRule*` lines between
 * multicol columns; layout does not float or fragment pages, the
 * backdrop itself is not filtered, and SVG presentation props stay
 * declared IR (SVG shapes paint as placeholders).
 */
internal fun HtmlConverter.applyPaintMisc(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyKeywordEnum(
        draft,
        take,
        invalid,
        "float",
        "Float",
        keywordMap("left", "right", "none", "inline-start", "inline-end"),
    )
    applyKeywordEnum(
        draft,
        take,
        invalid,
        "clear",
        "Clear",
        keywordMap("none", "left", "right", "both", "inline-start", "inline-end"),
    )
    applyClipRect(draft, take, invalid)
    applyKeywordEnum(
        draft,
        take,
        invalid,
        "image-rendering",
        "ImageRendering",
        keywordMap("auto", "smooth", "high-quality", "crisp-edges", "pixelated"),
    )
    applyBackdropFilter(draft, take, invalid)
    applyImageLayers(draft, take, invalid, "mask-image")
    applyColumnRule(draft, take, invalid)
    for (property in listOf("break-before", "break-after")) {
        applyKeywordEnum(draft, take, invalid, property, pascalCase(property), BREAK_KEYWORDS)
    }
    applyKeywordEnum(
        draft,
        take,
        invalid,
        "unicode-bidi",
        "UnicodeBidi",
        keywordMap("normal", "embed", "isolate", "bidi-override", "isolate-override", "plaintext"),
    )
    applySvgPaint(draft, take, invalid)
}

internal val BREAK_KEYWORDS: Map<String, String> = keywordMap(
    "auto", "avoid", "avoid-page", "avoid-column", "avoid-region",
    "page", "always", "left", "right", "recto", "verso", "column", "region",
)

/** `clip`: `auto` as an enum, `rect(…)` as a top/right/bottom/left map. */
internal fun HtmlConverter.applyClipRect(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("clip")?.let { value ->
        val text = value.trim().lowercase()
        when {
            text == "auto" -> draft.props["clip"] = PropValue.EnumVal("Clip", "Auto")
            text.startsWith("rect(") && text.endsWith(")") -> {
                val inner = text.substring(5, text.length - 1)
                val tokens = if (inner.contains(',')) {
                    splitTopLevelCommas(inner).map { it.trim() }
                } else {
                    splitValueTokens(inner)
                }
                val sides = tokens.map { token ->
                    if (token == "auto") {
                        PropValue.EnumVal("ClipSide", "Auto")
                    } else {
                        cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
                            ?.let { PropValue.Dim(it, DimUnit.DP) }
                    }
                }
                if (tokens.size != 4 || sides.any { it == null }) {
                    invalid("clip", value, "auto or rect(top right bottom left) lengths")
                } else {
                    val parsed = sides.filterNotNull()
                    draft.props["clip"] = PropValue.MapVal(
                        mapOf(
                            "top" to parsed[0],
                            "right" to parsed[1],
                            "bottom" to parsed[2],
                            "left" to parsed[3],
                        ),
                    )
                }
            }
            else -> invalid("clip", value, "auto or rect(top right bottom left)")
        }
    }
}

internal val BACKDROP_FILTER_FUNCTIONS: Set<String> = setOf(
    "blur", "brightness", "contrast", "grayscale", "sepia", "saturate",
    "invert", "opacity", "hue-rotate", "drop-shadow", "url",
)

/**
 * `backdrop-filter`: `none` as an enum, otherwise one map per filter
 * function — blur radius as a dim, amount functions as a normalized
 * number (`50%` → 0.5), `hue-rotate` as degrees, `drop-shadow` as a
 * shadow map, `url(…)` as the declared target (never fetched).
 */
internal fun HtmlConverter.applyBackdropFilter(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("backdrop-filter")?.let { value ->
        if (value.trim().lowercase() == "none") {
            draft.props["backdropFilter"] = PropValue.EnumVal("BackdropFilter", "None")
            return@let
        }
        val filters = splitValueTokens(value.trim()).map { parseFilterFunction(it, draft) }
        if (filters.isEmpty() || filters.any { it == null }) {
            invalid("backdrop-filter", value, "none, or filter functions like blur(4px)")
        } else {
            draft.props["backdropFilter"] = PropValue.ListVal(filters.filterNotNull())
            // CSS: a backdrop-filter other than none forms a containing
            // block (and a stacking context) like filter does. The
            // backdrop itself is not painted — no surface here can
            // read what is behind the element — but fixed/absolute
            // descendants capture exactly as CSS says.
            draft.props["formsContainingBlock"] = PropValue.Bool(true)
        }
    }
}

internal fun HtmlConverter.parseFilterFunction(text: String, draft: NodeDraft): PropValue? {
    val open = text.indexOf('(')
    if (open <= 0 || !text.endsWith(")")) return null
    val function = text.substring(0, open).trim().lowercase()
    if (function !in BACKDROP_FILTER_FUNCTIONS) return null
    val inner = text.substring(open + 1, text.length - 1).trim()
    val entries = linkedMapOf<String, PropValue>(
        "function" to PropValue.EnumVal("FilterFunction", pascalCase(function)),
    )
    when (function) {
        "blur" -> entries["radius"] = cssLengthDp(inner, viewport, fontSizeDp = draft.fontSizeDp)
            ?.takeIf { it >= 0.0 }
            ?.let { PropValue.Dim(it, DimUnit.DP) } ?: return null
        "hue-rotate" -> entries["angleDeg"] =
            PropValue.Num(parseAngleDeg(inner.lowercase()) ?: return null)
        "drop-shadow" -> entries["shadow"] =
            parseShadow(inner, draft, box = false)?.toPropValue(box = false) ?: return null
        "url" -> entries["url"] = PropValue.Str(unquoteCssString(inner) ?: inner)
        else -> {
            val amount = if (inner.endsWith("%")) {
                parseCssNumber(inner.dropLast(1))?.div(100.0)
            } else {
                parseCssNumber(inner)
            }?.takeIf { it >= 0.0 } ?: return null
            entries["amount"] = PropValue.Num(amount)
        }
    }
    return PropValue.MapVal(entries)
}

/**
 * `column-rule`: width/style/color tokens in any order land as
 * `columnRuleWidth` (dim), `columnRuleStyle` (enum) and
 * `columnRuleColor` (color); omitted components take the CSS initial
 * values (medium width, none style) so the shorthand is fully read.
 */
internal fun HtmlConverter.applyColumnRule(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("column-rule")?.let { value ->
        var width: Double? = null
        var style: String? = null
        var color: PropValue.Color? = null
        var valid = true
        for (token in splitValueTokens(value)) {
            val lower = token.lowercase()
            val parsedColor = parseCssColor(token)
            val parsedWidth = borderWidthDp(token, draft)
            when {
                lower in BORDER_STYLES && style == null -> style = lower
                parsedColor != null && color == null -> color = parsedColor
                parsedWidth != null && width == null -> width = parsedWidth
                else -> valid = false
            }
        }
        if (!valid) {
            invalid("column-rule", value, "width, style and color tokens")
        } else {
            draft.props["columnRuleWidth"] = PropValue.Dim(width ?: 3.0, DimUnit.DP)
            draft.props["columnRuleStyle"] =
                PropValue.EnumVal("ColumnRuleStyle", pascalCase(style ?: "none"))
            color?.let { draft.props["columnRuleColor"] = it }
        }
    }
}

/** SVG presentation properties: fill/stroke paint, width, dash, cap. */
internal fun HtmlConverter.applySvgPaint(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for (property in listOf("fill", "stroke")) {
        take(property)?.let { value ->
            val paint = parseSvgPaint(value)
            if (paint == null) {
                invalid(property, value, "a color, none, currentColor, or url(#id)")
            } else {
                draft.props[property] = paint
            }
        }
    }
    take("stroke-width")?.let { value ->
        val text = value.trim().lowercase()
        val width = when {
            text.endsWith("%") -> parseCssNumber(text.dropLast(1))
                ?.takeIf { it >= 0.0 }
                ?.let { PropValue.Dim(it / 100.0, DimUnit.FRACTION) }
            else -> (
                cssLengthDp(text, viewport, fontSizeDp = draft.fontSizeDp)
                    ?: parseCssNumber(text)
                )
                ?.takeIf { it >= 0.0 }
                ?.let { PropValue.Dim(it, DimUnit.DP) }
        }
        if (width == null) {
            invalid("stroke-width", value, "a non-negative length, percentage or number")
        } else {
            draft.props["strokeWidth"] = width
        }
    }
    take("stroke-dasharray")?.let { value ->
        val text = value.trim().lowercase()
        if (text == "none") {
            draft.props["strokeDasharray"] = PropValue.EnumVal("StrokeDasharray", "None")
            return@let
        }
        val tokens = text.split(',', ' ', '\t').filter { it.isNotBlank() }
        val dashes = tokens.map { token ->
            when {
                token.endsWith("%") -> parseCssNumber(token.dropLast(1))
                    ?.takeIf { it >= 0.0 }
                    ?.let { PropValue.Dim(it / 100.0, DimUnit.FRACTION) }
                else -> (
                    cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
                        ?: parseCssNumber(token)
                    )
                    ?.takeIf { it >= 0.0 }
                    ?.let { PropValue.Dim(it, DimUnit.DP) }
            }
        }
        if (tokens.isEmpty() || dashes.any { it == null }) {
            invalid("stroke-dasharray", value, "none, or lengths/numbers separated by spaces or commas")
        } else {
            draft.props["strokeDasharray"] = PropValue.ListVal(dashes.filterNotNull())
        }
    }
    applyKeywordEnum(
        draft,
        take,
        invalid,
        "stroke-linecap",
        "StrokeLinecap",
        keywordMap("butt", "round", "square"),
    )
}

/**
 * An SVG paint: a color as-is, `none`/`currentColor`/context paints as
 * enums, `url(#id)` (with optional fallback paint) as a map naming the
 * referenced paint server — declared, never resolved here.
 */
internal fun parseSvgPaint(value: String): PropValue? {
    val text = value.trim()
    val lower = text.lowercase()
    parseCssColor(text)?.let { return it }
    return when {
        lower == "none" -> PropValue.EnumVal("SvgPaint", "None")
        lower == "currentcolor" -> PropValue.EnumVal("SvgPaint", "CurrentColor")
        lower == "context-fill" -> PropValue.EnumVal("SvgPaint", "ContextFill")
        lower == "context-stroke" -> PropValue.EnumVal("SvgPaint", "ContextStroke")
        lower.startsWith("url(") -> {
            val close = text.indexOf(')')
            if (close < 0) {
                null
            } else {
                val target = text.substring(4, close).trim().trim('"', '\'')
                val fallback = text.substring(close + 1).trim()
                val entries = linkedMapOf<String, PropValue>(
                    "kind" to PropValue.EnumVal("SvgPaint", "Url"),
                    "ref" to PropValue.Str(target),
                )
                if (fallback.isNotEmpty()) {
                    entries["fallback"] = parseSvgPaint(fallback) ?: return null
                }
                if (target.isEmpty()) null else PropValue.MapVal(entries)
            }
        }
        else -> null
    }
}
