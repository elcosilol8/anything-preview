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
