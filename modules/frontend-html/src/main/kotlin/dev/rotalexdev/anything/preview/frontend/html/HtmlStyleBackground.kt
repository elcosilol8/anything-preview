package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Background layer properties as typed per-layer props, so each one
 * changes the IR beyond a verbatim camelCase string: `background-image`
 * layers are maps (`kind` enum plus the declared `url` — never fetched —
 * or the parsed gradient: type enum, angle/direction and color stops
 * with positions), `background-position` layers normalize keywords to
 * x/y percentages (`center` → 50/50) or dp offsets, `background-size`
 * is a `Cover`/`Contain`/`Auto` enum or a width/height map,
 * `background-repeat` resolves `repeat-x`/`repeat-y` to per-axis enums,
 * and origin/clip/attachment are enum lists. The renderer paints a
 * single background color, so layers stay declared IR (a single linear
 * gradient also lands as `backgroundGradientColors`/`…AngleDeg` for a
 * paint surface that grows gradient support); nothing is fetched and
 * no layer is silently dropped — an unreadable value warns
 * (`html.invalid-value`) and stays raw.
 */
internal fun HtmlConverter.applyBackgroundLayers(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyImageLayers(draft, take, invalid, "background-image")
    applyBackgroundPosition(draft, take, invalid)
    applyBackgroundSize(draft, take, invalid)
    applyBackgroundRepeat(draft, take, invalid)
    applyLayerEnums(draft, take, invalid, "background-origin", "BackgroundOrigin", BACKGROUND_BOX_KEYWORDS)
    applyLayerEnums(
        draft,
        take,
        invalid,
        "background-clip",
        "BackgroundClip",
        BACKGROUND_BOX_KEYWORDS + ("text" to "Text"),
    )
    applyLayerEnums(
        draft,
        take,
        invalid,
        "background-attachment",
        "BackgroundAttachment",
        keywordMap("scroll", "fixed", "local"),
    )
}

internal val BACKGROUND_BOX_KEYWORDS: Map<String, String> =
    keywordMap("border-box", "padding-box", "content-box")

/** One enum per comma-separated layer (`background-origin` and kin). */
internal fun applyLayerEnums(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
    property: String,
    type: String,
    keywords: Map<String, String>,
) {
    take(property)?.let { value ->
        val layers = splitTopLevelCommas(value).map { it.trim().lowercase() }
        if (layers.isEmpty() || layers.any { it !in keywords }) {
            invalid(property, value, "a comma-separated list of ${keywords.keys.joinToString(", ")}")
        } else {
            draft.props[camelCase(property)] =
                PropValue.ListVal(layers.map { PropValue.EnumVal(type, keywords.getValue(it)) })
        }
    }
}

/**
 * `background-image` / `mask-image`: `none` as an enum, otherwise one
 * typed map per layer. `url(…)` keeps the declared target unquoted and
 * is never fetched; gradients keep their parsed stops.
 */
internal fun HtmlConverter.applyImageLayers(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
    property: String,
) {
    take(property)?.let { value ->
        val text = value.trim()
        if (text.lowercase() == "none") {
            draft.props[camelCase(property)] = PropValue.EnumVal(pascalCase(property), "None")
            return@let
        }
        val layers = splitTopLevelCommas(text).map { parseImageLayer(it.trim(), draft) }
        if (layers.isEmpty() || layers.any { it == null }) {
            invalid(property, value, "none, url(…), or a gradient function, comma-separated per layer")
        } else {
            draft.props[camelCase(property)] = PropValue.ListVal(layers.filterNotNull())
            if (property == "background-image") deriveGradientProps(draft, layers.filterNotNull())
        }
    }
}

/** A single linear gradient also lands as flat colors + angle for paint. */
private fun deriveGradientProps(draft: NodeDraft, layers: List<PropValue>) {
    val layer = (layers.singleOrNull() as? PropValue.MapVal)?.entries ?: return
    val kind = (layer["kind"] as? PropValue.EnumVal)?.name
    val stops = (layer["stops"] as? PropValue.ListVal)?.items ?: return
    val colors = stops.mapNotNull { ((it as? PropValue.MapVal)?.entries?.get("color") as? PropValue.Color) }
    if (kind == "LinearGradient" && colors.size == stops.size && colors.isNotEmpty()) {
        draft.props["backgroundGradientColors"] = PropValue.ListVal(colors)
        (layer["angleDeg"] as? PropValue.Num)?.let { draft.props["backgroundGradientAngleDeg"] = it }
    }
}

internal val GRADIENT_FUNCTIONS: Map<String, String> = mapOf(
    "linear-gradient" to "LinearGradient",
    "radial-gradient" to "RadialGradient",
    "conic-gradient" to "ConicGradient",
    "repeating-linear-gradient" to "RepeatingLinearGradient",
    "repeating-radial-gradient" to "RepeatingRadialGradient",
    "repeating-conic-gradient" to "RepeatingConicGradient",
)

/** One image layer: `url(…)`, a gradient, or another image function declared by name. */
internal fun HtmlConverter.parseImageLayer(text: String, draft: NodeDraft): PropValue? {
    val open = text.indexOf('(')
    if (open <= 0 || !text.endsWith(")")) return null
    val function = text.substring(0, open).trim().lowercase()
    val inner = text.substring(open + 1, text.length - 1).trim()
    return when {
        function == "url" -> {
            val target = unquoteCssString(inner) ?: inner
            if (target.isEmpty()) {
                null
            } else {
                PropValue.MapVal(
                    mapOf(
                        "kind" to PropValue.EnumVal("BackgroundImageKind", "Url"),
                        "url" to PropValue.Str(target),
                    ),
                )
            }
        }
        function in GRADIENT_FUNCTIONS -> parseGradient(function, inner, draft)
        function in setOf("image-set", "cross-fade", "element", "image") ->
            if (inner.isEmpty()) {
                null
            } else {
                PropValue.MapVal(
                    mapOf(
                        "kind" to PropValue.EnumVal("BackgroundImageKind", pascalCase(function)),
                        "declared" to PropValue.Str(inner.replace(WHITESPACE_RUN, " ")),
                    ),
                )
            }
        else -> null
    }
}

/**
 * A gradient: optional prelude (`45deg`, `to right`, `circle at center`,
 * `from 90deg`, size/position keywords) plus color stops. Stops must
 * carry a readable color; a stop position is a percentage or a length.
 */
internal fun HtmlConverter.parseGradient(function: String, inner: String, draft: NodeDraft): PropValue? {
    val parts = splitTopLevelCommas(inner).map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val entries = linkedMapOf<String, PropValue>(
        "kind" to PropValue.EnumVal("BackgroundImageKind", GRADIENT_FUNCTIONS.getValue(function)),
    )
    var stopParts = parts
    val prelude = parts[0]
    if (parseGradientStop(prelude, draft) == null) {
        if (!applyGradientPrelude(entries, prelude)) return null
        stopParts = parts.drop(1)
    }
    if (stopParts.isEmpty()) return null
    val stops = stopParts.map { parseGradientStop(it, draft) }
    if (stops.any { it == null }) return null
    entries["stops"] = PropValue.ListVal(stops.filterNotNull())
    return PropValue.MapVal(entries)
}

/** Gradient prelude tokens: angle, `to <side>`, shape/size/position keywords. */
private fun applyGradientPrelude(entries: MutableMap<String, PropValue>, prelude: String): Boolean {
    val tokens = splitValueTokens(prelude.lowercase())
    if (tokens.isEmpty()) return false
    var index = 0
    var valid = true
    while (valid && index < tokens.size) {
        val token = tokens[index]
        val angle = parseAngleDeg(token)
        when {
            angle != null -> entries["angleDeg"] = PropValue.Num(angle)
            token == "to" -> {
                val sides = tokens.drop(index + 1).takeWhile { it in GRADIENT_SIDES }
                if (sides.isEmpty() || sides.size > 2) {
                    valid = false
                } else {
                    entries["direction"] = PropValue.EnumVal(
                        "GradientDirection",
                        sides.joinToString("") { pascalCase(it) },
                    )
                    entries["angleDeg"] = PropValue.Num(gradientDirectionAngle(sides))
                    index += sides.size
                }
            }
            token == "from" -> {
                val from = tokens.getOrNull(index + 1)?.let { parseAngleDeg(it) }
                if (from == null) valid = false else entries["angleDeg"] = PropValue.Num(from)
                index++
            }
            token in GRADIENT_PRELUDE_KEYWORDS ->
                entries["shape"] = PropValue.EnumVal("GradientShape", pascalCase(token))
            token == "at" -> {
                val position = tokens.drop(index + 1).takeWhile { it in GRADIENT_SIDES || it.endsWith("%") }
                if (position.isEmpty()) {
                    valid = false
                } else {
                    entries["position"] = PropValue.Str(position.joinToString(" "))
                    index += position.size
                }
            }
            token.endsWith("%") && parseCssNumber(token.dropLast(1)) != null ->
                entries["sizePercent"] = PropValue.Num(parseCssNumber(token.dropLast(1))!!)
            else -> valid = false
        }
        index++
    }
    return valid
}

internal val GRADIENT_SIDES: Set<String> = setOf("left", "right", "top", "bottom", "center")

internal val GRADIENT_PRELUDE_KEYWORDS: Set<String> = setOf(
    "circle",
    "ellipse",
    "closest-side",
    "closest-corner",
    "farthest-side",
    "farthest-corner",
)

/** CSS gradient direction angle: 0deg points up, clockwise. */
internal fun gradientDirectionAngle(sides: List<String>): Double {
    val horizontal = when {
        "right" in sides -> 1
        "left" in sides -> -1
        else -> 0
    }
    val vertical = when {
        "bottom" in sides -> 1
        "top" in sides -> -1
        else -> 0
    }
    return when {
        horizontal == 0 && vertical <= 0 -> 0.0
        horizontal == 0 -> 180.0
        vertical == 0 && horizontal > 0 -> 90.0
        vertical == 0 -> 270.0
        horizontal > 0 && vertical > 0 -> 135.0
        horizontal > 0 -> 45.0
        vertical > 0 -> 225.0
        else -> 315.0
    }
}

/** An angle in degrees (`45deg`, `0.25turn`, `1rad`, `100grad`), or null. */
internal fun parseAngleDeg(token: String): Double? {
    val text = token.trim().lowercase()
    val (number, factor) = when {
        text.endsWith("deg") -> text.dropLast(3) to 1.0
        text.endsWith("turn") -> text.dropLast(4) to 360.0
        text.endsWith("grad") -> text.dropLast(4) to 0.9
        text.endsWith("rad") -> text.dropLast(3) to (180.0 / Math.PI)
        else -> return null
    }
    return parseCssNumber(number)?.times(factor)
}

/** One color stop: a color plus an optional percentage/length position. */
internal fun HtmlConverter.parseGradientStop(text: String, draft: NodeDraft): PropValue? {
    val tokens = splitValueTokens(text)
    if (tokens.isEmpty() || tokens.size > 3) return null
    val color = parseCssColor(tokens[0]) ?: return null
    val entries = linkedMapOf<String, PropValue>("color" to color)
    val position = tokens.getOrNull(1)
    if (position != null) {
        when {
            position.endsWith("%") ->
                entries["positionPercent"] = PropValue.Num(
                    parseCssNumber(position.dropLast(1)) ?: return null,
                )
            else -> entries["position"] = PropValue.Dim(
                cssLengthDp(position, viewport, fontSizeDp = draft.fontSizeDp) ?: return null,
                DimUnit.DP,
            )
        }
    }
    // A second position is the double-position syntax (a hard stop band).
    val second = tokens.getOrNull(2)
    if (second != null) {
        if (!second.endsWith("%")) return null
        entries["positionEndPercent"] = PropValue.Num(parseCssNumber(second.dropLast(1)) ?: return null)
    }
    return PropValue.MapVal(entries)
}

/**
 * `background-position` per layer: keywords normalize to percentages
 * (`left`/`top` 0, `center` 50, `right`/`bottom` 100), percentages stay
 * percentages, lengths stay dp; the 3/4-token edge-offset form keeps
 * its edge keyword plus offset.
 */
internal fun HtmlConverter.applyBackgroundPosition(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-position")?.let { value ->
        val layers = splitTopLevelCommas(value).map { parseBackgroundPosition(it.trim(), draft) }
        if (layers.isEmpty() || layers.any { it == null }) {
            invalid("background-position", value, "position keywords, percentages or lengths per layer")
        } else {
            draft.props["backgroundPosition"] = PropValue.ListVal(layers.filterNotNull())
        }
    }
}

internal fun HtmlConverter.parseBackgroundPosition(text: String, draft: NodeDraft): PropValue? {
    val tokens = splitValueTokens(text.lowercase())
    if (tokens.isEmpty() || tokens.size > 4) return null
    // Edge-offset form: `right 10px bottom 20px` / `left 10px top`.
    if (tokens.size >= 3) {
        val entries = linkedMapOf<String, PropValue>()
        var index = 0
        while (index < tokens.size) {
            val edge = tokens[index]
            if (edge !in setOf("left", "right", "top", "bottom")) return null
            val axis = if (edge == "left" || edge == "right") "x" else "y"
            if (entries.containsKey("${axis}Edge")) return null
            entries["${axis}Edge"] = PropValue.EnumVal("BackgroundPositionEdge", pascalCase(edge))
            val offset = tokens.getOrNull(index + 1)
            if (offset != null && offset !in setOf("left", "right", "top", "bottom")) {
                entries["${axis}Offset"] = positionComponent(offset, draft) ?: return null
                index++
            }
            index++
        }
        return if (entries.isEmpty()) null else PropValue.MapVal(entries)
    }
    val first = tokens[0]
    val second = tokens.getOrNull(1)
    // Two horizontal or two vertical keywords are not a position.
    if (first in setOf("left", "right") && second in setOf("left", "right")) return null
    if (first in setOf("top", "bottom") && second in setOf("top", "bottom")) return null
    val x: PropValue?
    val y: PropValue?
    when {
        first in setOf("top", "bottom") -> {
            y = keywordPercent(first)
            x = if (second == null) keywordPercent("center") else positionComponent(second, draft)
        }
        second in setOf("left", "right") -> {
            x = keywordPercent(second!!)
            y = positionComponent(first, draft)
        }
        else -> {
            x = positionComponent(first, draft)
            y = if (second == null) keywordPercent("center") else positionComponent(second, draft)
        }
    }
    if (x == null || y == null) return null
    return PropValue.MapVal(mapOf("x" to x, "y" to y))
}

/** A position component: keyword → percent number, `%` → percent, length → dp dim. */
internal fun HtmlConverter.positionComponent(token: String, draft: NodeDraft): PropValue? = when {
    token in setOf("left", "right", "top", "bottom", "center") -> keywordPercent(token)
    token.endsWith("%") -> parseCssNumber(token.dropLast(1))?.let { PropValue.Num(it) }
    else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
        ?.let { PropValue.Dim(it, DimUnit.DP) }
}

internal fun keywordPercent(keyword: String): PropValue = PropValue.Num(
    when (keyword) {
        "left", "top" -> 0.0
        "right", "bottom" -> 100.0
        else -> 50.0
    },
)

/**
 * `background-size` per layer: `cover`/`contain` as enums, otherwise a
 * width/height map of dp dims, percentage fractions or `Auto`.
 */
internal fun HtmlConverter.applyBackgroundSize(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-size")?.let { value ->
        val layers = splitTopLevelCommas(value).map { parseBackgroundSize(it.trim(), draft) }
        if (layers.isEmpty() || layers.any { it == null }) {
            invalid("background-size", value, "cover, contain, auto, or one/two lengths or percentages")
        } else {
            draft.props["backgroundSize"] = PropValue.ListVal(layers.filterNotNull())
        }
    }
}

internal fun HtmlConverter.parseBackgroundSize(text: String, draft: NodeDraft): PropValue? {
    val tokens = splitValueTokens(text.lowercase())
    if (tokens.size == 1 && tokens[0] in setOf("cover", "contain")) {
        return PropValue.EnumVal("BackgroundSize", pascalCase(tokens[0]))
    }
    if (tokens.isEmpty() || tokens.size > 2) return null
    fun component(token: String): PropValue? = when {
        token == "auto" -> PropValue.EnumVal("BackgroundSize", "Auto")
        token.endsWith("%") -> parseCssNumber(token.dropLast(1))
            ?.takeIf { it >= 0.0 }
            ?.let { PropValue.Dim(it / 100.0, DimUnit.FRACTION) }
        else -> cssLengthDp(token, viewport, fontSizeDp = draft.fontSizeDp)
            ?.takeIf { it >= 0.0 }
            ?.let { PropValue.Dim(it, DimUnit.DP) }
    }
    val width = component(tokens[0]) ?: return null
    val height = tokens.getOrNull(1)?.let { component(it) ?: return null }
        ?: PropValue.EnumVal("BackgroundSize", "Auto")
    return PropValue.MapVal(mapOf("width" to width, "height" to height))
}

/** `background-repeat` per layer, resolved to per-axis repeat enums. */
internal fun applyBackgroundRepeat(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-repeat")?.let { value ->
        val layers = splitTopLevelCommas(value).map { parseBackgroundRepeat(it.trim()) }
        if (layers.isEmpty() || layers.any { it == null }) {
            invalid("background-repeat", value, "repeat, no-repeat, repeat-x, repeat-y, space or round")
        } else {
            draft.props["backgroundRepeat"] = PropValue.ListVal(layers.filterNotNull())
        }
    }
}

internal fun parseBackgroundRepeat(text: String): PropValue? {
    val tokens = splitValueTokens(text.lowercase())
    fun axis(keyword: String): PropValue? = when (keyword) {
        "repeat" -> PropValue.EnumVal("BackgroundRepeat", "Repeat")
        "no-repeat" -> PropValue.EnumVal("BackgroundRepeat", "NoRepeat")
        "space" -> PropValue.EnumVal("BackgroundRepeat", "Space")
        "round" -> PropValue.EnumVal("BackgroundRepeat", "Round")
        else -> null
    }
    val (x, y) = when {
        tokens == listOf("repeat-x") -> axis("repeat") to axis("no-repeat")
        tokens == listOf("repeat-y") -> axis("no-repeat") to axis("repeat")
        tokens.size == 1 -> axis(tokens[0]) to axis(tokens[0])
        tokens.size == 2 -> axis(tokens[0]) to axis(tokens[1])
        else -> null to null
    }
    if (x == null || y == null) return null
    return PropValue.MapVal(mapOf("x" to x, "y" to y))
}
