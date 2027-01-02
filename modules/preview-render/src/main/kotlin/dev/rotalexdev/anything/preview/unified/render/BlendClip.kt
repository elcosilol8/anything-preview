package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.max
import kotlin.math.sqrt

/*
 * CSS blending/clipping props consumed at paint: `mixBlendMode` and
 * `isolation` keyword enums become the [PaintCommand.Group] layer the
 * renderer wraps a node in, and the `clipPath` basic-shape text (with
 * its `clipPathShape` kind) resolves against the node's laid-out
 * border box into a [ClipShape] in dp.
 *
 * Declared limits, so nothing here fakes an effect:
 * - `backgroundBlendMode` blends background layers, not the element:
 *   it is consumed with the layer stack in Background.kt, never as
 *   `mix-blend-mode` here.
 * - `clip-path: path()` / `url()` resolve to no clip at all: SVG path
 *   data and external clip references are preserved in the IR, not
 *   resolved, and a substitute rectangle would clip wrongly.
 * - Lengths resolve with the frontend's unit contract (`px`/`dp` 1:1,
 *   `rem` 16dp, `em` the node's font size, absolute units at CSS
 *   ratios); viewport units (`vw`/`vh`) and math functions (`calc()`)
 *   do not resolve here and drop the clip rather than guess.
 */

/** CSS `mix-blend-mode` of this node; [BlendMode.Normal] when undeclared/unknown. */
public fun UiNode.blendModeProp(): BlendMode = blendModeNamed(propEnum("mixBlendMode"))

/** A normalized blend keyword (`multiply`, `colordodge`, …) as [BlendMode]. */
internal fun blendModeNamed(name: String?): BlendMode = when (name) {
    "multiply" -> BlendMode.Multiply
    "screen" -> BlendMode.Screen
    "overlay" -> BlendMode.Overlay
    "darken" -> BlendMode.Darken
    "lighten" -> BlendMode.Lighten
    "colordodge" -> BlendMode.ColorDodge
    "colorburn" -> BlendMode.ColorBurn
    "hardlight" -> BlendMode.HardLight
    "softlight" -> BlendMode.SoftLight
    "difference" -> BlendMode.Difference
    "exclusion" -> BlendMode.Exclusion
    "hue" -> BlendMode.Hue
    "saturation" -> BlendMode.Saturation
    "color" -> BlendMode.Color
    "luminosity" -> BlendMode.Luminosity
    "plusdarker" -> BlendMode.PlusDarker
    "pluslighter" -> BlendMode.PlusLighter
    else -> BlendMode.Normal
}

/** CSS `isolation` of this node; [Isolation.Auto] when undeclared/unknown. */
public fun UiNode.isolationProp(): Isolation =
    if (propEnum("isolation") == "isolate") Isolation.Isolate else Isolation.Auto

/**
 * The node's CSS `clip-path` resolved against its border box [bounds]
 * (the reference box for basic shapes), or null when it declares none,
 * declares `none`, or declares a shape this renderer cannot resolve
 * (`path()`/`url()`/viewport units/math functions — see the file
 * header). Percentages follow CSS Shapes: polygon/inset/rect/xywh
 * resolve per axis, ellipse radii against width/height, and a circle
 * percentage against `sqrt(width² + height²) / sqrt(2)`.
 */
public fun UiNode.clipPathShape(bounds: Bounds): ClipShape? {
    val kind = propEnum("clipPathShape")
    if (kind == "none" || kind == "path" || kind == "url") return null
    val text = propString("clipPath")?.trim()?.lowercase() ?: return legacyClipShape(bounds)
    val open = text.indexOf('(')
    if (open <= 0 || !text.endsWith(")")) return null
    val inner = text.substring(open + 1, text.length - 1).trim()
    val resolver = ClipLengthResolver(bounds, propDp("fontSize") ?: BASE_FONT_DP)
    return when (text.substring(0, open).trim()) {
        "circle" -> resolver.circle(inner)
        "ellipse" -> resolver.ellipse(inner)
        "inset" -> resolver.inset(inner)
        "rect" -> resolver.rect(inner)
        "xywh" -> resolver.xywh(inner)
        "polygon" -> resolver.polygon(inner)
        else -> null
    }
}

private const val BASE_FONT_DP: Double = 16.0

private val LENGTH_TOKEN: Regex =
    Regex("""^([+-]?(?:\d+\.?\d*|\.\d+)(?:e[+-]?\d+)?)(%|px|dp|rem|em|pt|pc|in|cm|mm)?$""")

/** Resolves clip-path length tokens against one node's border box. */
private class ClipLengthResolver(private val bounds: Bounds, private val fontSizeDp: Double) {
    /** One length token in dp; `%` resolves against [percentBasis]. Null when unreadable. */
    fun length(token: String, percentBasis: Double): Double? {
        val match = LENGTH_TOKEN.matchEntire(token) ?: return null
        val amount = match.groupValues[1].toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return when (match.groupValues[2]) {
            "%" -> amount / 100.0 * percentBasis
            "px", "dp" -> amount
            "rem" -> amount * BASE_FONT_DP
            "em" -> amount * fontSizeDp
            "pt" -> amount * 96.0 / 72.0
            "pc" -> amount * 16.0
            "in" -> amount * 96.0
            "cm" -> amount * 96.0 / 2.54
            "mm" -> amount * 96.0 / 25.4
            // Unitless zero is the one unitless CSS length.
            else -> if (amount == 0.0) 0.0 else null
        }
    }

    fun circle(inner: String): ClipShape? {
        val (radiusTokens, positionTokens) = splitAtPosition(inner)
        if (radiusTokens.size > 1) return null
        val center = position(positionTokens) ?: return null
        val radius = if (radiusTokens.isEmpty()) {
            closestSide(center, horizontal = true, vertical = true)
        } else {
            radialRadius(radiusTokens[0], center, percentBasis = circlePercentBasis(), axis = null)
        } ?: return null
        return ClipShape.Circle(center, max(0.0, radius))
    }

    fun ellipse(inner: String): ClipShape? {
        val (radiusTokens, positionTokens) = splitAtPosition(inner)
        if (radiusTokens.isNotEmpty() && radiusTokens.size != 2) return null
        val center = position(positionTokens) ?: return null
        val radiusX = if (radiusTokens.isEmpty()) {
            closestSide(center, horizontal = true, vertical = false)
        } else {
            radialRadius(radiusTokens[0], center, percentBasis = bounds.width, axis = true)
        } ?: return null
        val radiusY = if (radiusTokens.isEmpty()) {
            closestSide(center, horizontal = false, vertical = true)
        } else {
            radialRadius(radiusTokens[1], center, percentBasis = bounds.height, axis = false)
        } ?: return null
        return ClipShape.Ellipse(center, max(0.0, radiusX), max(0.0, radiusY))
    }

    fun inset(inner: String): ClipShape? {
        val (offsetTokens, radii) = splitRound(inner) ?: return null
        if (offsetTokens.size !in 1..4) return null
        // Expand the shorthand to top/right/bottom/left tokens first, so
        // a single percentage token resolves against each axis' basis.
        val expanded = when (offsetTokens.size) {
            1 -> listOf(offsetTokens[0], offsetTokens[0], offsetTokens[0], offsetTokens[0])
            2 -> listOf(offsetTokens[0], offsetTokens[1], offsetTokens[0], offsetTokens[1])
            3 -> listOf(offsetTokens[0], offsetTokens[1], offsetTokens[2], offsetTokens[1])
            else -> offsetTokens
        }
        val values = expanded.mapIndexed { index, token ->
            length(token, if (index % 2 == 0) bounds.height else bounds.width) ?: return null
        }
        val (top, right, bottom, left) = values
        val shapeBounds = Bounds(
            x = bounds.x + left,
            y = bounds.y + top,
            width = max(0.0, bounds.width - left - right),
            height = max(0.0, bounds.height - top - bottom),
        )
        return ClipShape.Inset(shapeBounds, radii)
    }

    fun rect(inner: String): ClipShape? {
        val (offsetTokens, radii) = splitRound(inner) ?: return null
        if (offsetTokens.size != 4) return null
        // `auto` computes to 0 for top/left and to 100% for right/bottom.
        val top = rectOffset(offsetTokens[0], bounds.height, auto = 0.0) ?: return null
        val right = rectOffset(offsetTokens[1], bounds.width, auto = bounds.width) ?: return null
        val bottom = rectOffset(offsetTokens[2], bounds.height, auto = bounds.height) ?: return null
        val left = rectOffset(offsetTokens[3], bounds.width, auto = 0.0) ?: return null
        val shapeBounds = Bounds(
            x = bounds.x + left,
            y = bounds.y + top,
            width = max(0.0, right - left),
            height = max(0.0, bottom - top),
        )
        return ClipShape.Rect(shapeBounds, radii)
    }

    fun xywh(inner: String): ClipShape? {
        val (offsetTokens, radii) = splitRound(inner) ?: return null
        if (offsetTokens.size != 4) return null
        val x = length(offsetTokens[0], bounds.width) ?: return null
        val y = length(offsetTokens[1], bounds.height) ?: return null
        val width = length(offsetTokens[2], bounds.width) ?: return null
        val height = length(offsetTokens[3], bounds.height) ?: return null
        val shapeBounds = Bounds(bounds.x + x, bounds.y + y, max(0.0, width), max(0.0, height))
        return ClipShape.Xywh(shapeBounds, radii)
    }

    fun polygon(inner: String): ClipShape? {
        val parts = inner.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val evenOdd = parts.firstOrNull() == "evenodd"
        val pointParts = if (parts.firstOrNull() in setOf("evenodd", "nonzero")) parts.drop(1) else parts
        if (pointParts.size < 3) return null
        val points = pointParts.map { part ->
            val tokens = part.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tokens.size != 2) return null
            val x = length(tokens[0], bounds.width) ?: return null
            val y = length(tokens[1], bounds.height) ?: return null
            Point(bounds.x + x, bounds.y + y)
        }
        return ClipShape.Polygon(points, evenOdd)
    }

    private fun rectOffset(token: String, percentBasis: Double, auto: Double): Double? =
        if (token == "auto") auto else length(token, percentBasis)

    /** Splits `<radii> at <position>`; no `at` means the default center position. */
    private fun splitAtPosition(inner: String): Pair<List<String>, List<String>> {
        val tokens = inner.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val at = tokens.indexOf("at")
        return if (at < 0) tokens to emptyList() else tokens.subList(0, at) to tokens.subList(at + 1, tokens.size)
    }

    /** Splits `<offsets> [round <radii>]`, resolving the radii; null when malformed. */
    private fun splitRound(inner: String): Pair<List<String>, CornerRadii>? {
        val tokens = inner.replace("/", " / ").split(Regex("\\s+")).filter { it.isNotEmpty() }
        val round = tokens.indexOf("round")
        if (round < 0) return tokens to CornerRadii.ZERO
        val radii = cornerRadii(tokens.subList(round + 1, tokens.size)) ?: return null
        return tokens.subList(0, round) to radii
    }

    /** `round` radii: 1–4 horizontal, optionally `/` 1–4 vertical (CSS corner order). */
    private fun cornerRadii(tokens: List<String>): CornerRadii? {
        val slash = tokens.indexOf("/")
        val horizontalTokens = if (slash < 0) tokens else tokens.subList(0, slash)
        val verticalTokens = if (slash < 0) horizontalTokens else tokens.subList(slash + 1, tokens.size)
        if (horizontalTokens.size !in 1..4 || verticalTokens.size !in 1..4) return null
        val horizontal = horizontalTokens.map { token ->
            length(token, bounds.width)?.takeIf { it >= 0.0 } ?: return null
        }
        val vertical = verticalTokens.map { token ->
            length(token, bounds.height)?.takeIf { it >= 0.0 } ?: return null
        }
        val (hTl, hTr, hBr, hBl) = expandCorners(horizontal)
        val (vTl, vTr, vBr, vBl) = expandCorners(vertical)
        return CornerRadii(
            topLeft = ClipCornerRadius(hTl, vTl),
            topRight = ClipCornerRadius(hTr, vTr),
            bottomRight = ClipCornerRadius(hBr, vBr),
            bottomLeft = ClipCornerRadius(hBl, vBl),
        )
    }

    /** A circle/ellipse radius token: length, `%`, `closest-side` or `farthest-side`. */
    private fun radialRadius(token: String, center: Point, percentBasis: Double, axis: Boolean?): Double? =
        when (token) {
            "closest-side" -> sideDistance(center, axis, closest = true)
            "farthest-side" -> sideDistance(center, axis, closest = false)
            else -> length(token, percentBasis)?.takeIf { it >= 0.0 }
        }

    private fun circlePercentBasis(): Double =
        sqrt(bounds.width * bounds.width + bounds.height * bounds.height) / sqrt(2.0)

    private fun closestSide(center: Point, horizontal: Boolean, vertical: Boolean): Double {
        val distances = mutableListOf<Double>()
        if (horizontal) {
            distances += center.x - bounds.x
            distances += bounds.right - center.x
        }
        if (vertical) {
            distances += center.y - bounds.y
            distances += bounds.bottom - center.y
        }
        return max(0.0, distances.min())
    }

    /** Distance from [center] to the closest/farthest side; [axis] null = all four sides. */
    private fun sideDistance(center: Point, axis: Boolean?, closest: Boolean): Double {
        val distances = when (axis) {
            true -> listOf(center.x - bounds.x, bounds.right - center.x)
            false -> listOf(center.y - bounds.y, bounds.bottom - center.y)
            null -> listOf(
                center.x - bounds.x,
                bounds.right - center.x,
                center.y - bounds.y,
                bounds.bottom - center.y,
            )
        }
        return max(0.0, if (closest) distances.min() else distances.max())
    }

    /**
     * A `<position>` after `at`: keywords, lengths, and edge offsets
     * (`right 10px bottom 20px`) in any order. Undeclared axis = center.
     */
    private fun position(tokens: List<String>): Point? {
        var x: Double? = null
        var y: Double? = null
        var index = 0
        while (index < tokens.size) {
            val token = tokens[index]
            val offset = tokens.getOrNull(index + 1)?.takeIf { LENGTH_TOKEN.matches(it) }
            when (token) {
                "left", "right" -> {
                    if (x != null) return null
                    val fromEdge = offset?.let { length(it, bounds.width) ?: return null } ?: 0.0
                    x = if (token == "left") bounds.x + fromEdge else bounds.right - fromEdge
                    if (offset != null) index++
                }
                "top", "bottom" -> {
                    if (y != null) return null
                    val fromEdge = offset?.let { length(it, bounds.height) ?: return null } ?: 0.0
                    y = if (token == "top") bounds.y + fromEdge else bounds.bottom - fromEdge
                    if (offset != null) index++
                }
                "center" -> {
                    when {
                        x == null -> x = bounds.centerX
                        y == null -> y = bounds.centerY
                        else -> return null
                    }
                }
                else -> {
                    // A bare length pair is x then y, from the top-left.
                    when {
                        x == null -> x = bounds.x + (length(token, bounds.width) ?: return null)
                        y == null -> y = bounds.y + (length(token, bounds.height) ?: return null)
                        else -> return null
                    }
                }
            }
            index++
        }
        return Point(x ?: bounds.centerX, y ?: bounds.centerY)
    }

    /** CSS corner shorthand (TL/TR/BR/BL) expanded to four. */
    private fun expandCorners(values: List<Double>): List<Double> = when (values.size) {
        1 -> listOf(values[0], values[0], values[0], values[0])
        2 -> listOf(values[0], values[1], values[0], values[1])
        3 -> listOf(values[0], values[1], values[2], values[1])
        else -> values
    }
}

/**
 * Legacy CSS `clip: rect(top right bottom left)` for absolutely
 * positioned elements, from the typed `clip` prop map. Right/bottom
 * measure from the element's top-left edge (the legacy definition),
 * `auto` sides take the border-box extent. Null when undeclared,
 * `auto`, or the element is not absolutely positioned (CSS ignores
 * `clip` otherwise).
 */
private fun UiNode.legacyClipShape(bounds: Bounds): ClipShape? {
    if (positionKeyword() != "absolute" && positionKeyword() != "fixed") return null
    val fields = (props["clip"] as? PropValue.MapVal)
        ?.entries ?: return null
    fun side(key: String, auto: Double): Double = when (val value = fields[key]) {
        is PropValue.Dim -> value.toDp() ?: auto
        is PropValue.Num -> value.value
        else -> auto
    }
    val top = side("top", 0.0)
    val right = side("right", bounds.width)
    val bottom = side("bottom", bounds.height)
    val left = side("left", 0.0)
    return ClipShape.Rect(
        Bounds(
            bounds.x + left,
            bounds.y + top,
            max(0.0, right - left),
            max(0.0, bottom - top),
        ),
    )
}

/**
 * CSS `filter: opacity(amount)` as a group-alpha multiplier (1 when
 * undeclared). The other filter functions have no display-list
 * primitive and stay declared; `drop-shadow` is approximated by
 * [filterDropShadow]. Parsing the declared string here keeps the
 * frontend's verbatim prop the single source.
 */
internal fun UiNode.filterOpacity(): Double {
    val declared = propString("filter")?.lowercase() ?: return 1.0
    val match = Regex("""opacity\(\s*([0-9]*\.?[0-9]+)(%?)\s*\)""").find(declared) ?: return 1.0
    val amount = match.groupValues[1].toDoubleOrNull() ?: return 1.0
    val fraction = if (match.groupValues[2] == "%") amount / 100.0 else amount
    return fraction.coerceIn(0.0, 1.0)
}

/**
 * CSS `filter: drop-shadow(offset-x offset-y blur color)` as a box
 * shadow approximation over the element's border box. The true
 * shadow follows the element's alpha silhouette; for the rectangular
 * boxes previews mostly contain the two agree, and non-rectangular
 * content declares the approximation instead of faking a silhouette.
 */
internal fun UiNode.filterDropShadow(): BoxShadowPaint? {
    val declared = propString("filter") ?: return null
    val start = declared.lowercase().indexOf("drop-shadow(")
    if (start < 0) return null
    val inner = declared.substring(start + "drop-shadow(".length)
        .substringBefore(')').trim()
    val tokens = inner.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val lengths = tokens.mapNotNull { token ->
        token.removeSuffix("px").removeSuffix("dp").toDoubleOrNull()
    }
    if (lengths.size < 2) return null
    val colorToken = tokens.firstOrNull {
        it.removeSuffix("px").removeSuffix("dp").toDoubleOrNull() == null
    }
    return BoxShadowPaint(
        offsetX = lengths[0],
        offsetY = lengths[1],
        blur = if (lengths.size > 2) max(0.0, lengths[2]) else 0.0,
        spread = 0.0,
        inset = false,
        color = colorToken?.let { parseFilterColor(it) } ?: Argb.BLACK,
    )
}

/** A `#rgb`/`#rrggbb`/`#rrggbbaa` or basic named color from a filter string. */
private fun parseFilterColor(token: String): Argb? {
    val named = mapOf(
        "black" to Argb.BLACK,
        "white" to Argb.WHITE,
        "red" to Argb.rgb(255, 0, 0),
        "green" to Argb.rgb(0, 128, 0),
        "blue" to Argb.rgb(0, 0, 255),
        "gray" to Argb.rgb(128, 128, 128),
        "grey" to Argb.rgb(128, 128, 128),
        "transparent" to Argb.TRANSPARENT,
    )
    named[token.lowercase()]?.let { return it }
    if (!token.startsWith("#")) return null
    val hex = token.drop(1)
    val value = hex.toLongOrNull(16) ?: return null
    return when (hex.length) {
        3 -> Argb.rgb(
            ((value shr 8) and 0xF).toInt() * 17,
            ((value shr 4) and 0xF).toInt() * 17,
            (value and 0xF).toInt() * 17,
        )
        6 -> Argb(0xFF000000L or value)
        8 -> Argb(((value and 0xFF) shl 24) or (value ushr 8))
        else -> null
    }
}
