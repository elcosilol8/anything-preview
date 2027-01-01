package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/** `width`/`height` attributes: pixels, or a percentage of the parent. */
internal fun applyDimensionAttributes(draft: NodeDraft) {
    draft.element.attrValue("width")?.let { draft.attrWidth = dimensionSpec(it) }
    draft.element.attrValue("height")?.let { draft.attrHeight = dimensionSpec(it) }
}

internal fun dimensionSpec(value: String): SizeSpec? {
    val text = value.trim()
    if (text.endsWith("%")) {
        val percent = parseCssNumber(text.dropLast(1)) ?: return null
        return if (percent >= 100.0) SizeSpec.Fill else SizeSpec.Fraction((percent / 100.0).coerceIn(0.0, 1.0))
    }
    val pixels = parseCssNumber(text.removeSuffix("px")) ?: return null
    return if (pixels >= 0.0) SizeSpec.Fixed(pixels) else null
}

internal fun HtmlConverter.applyPicture(draft: NodeDraft) {
    val image = draft.element.elementChildren.firstOrNull { it.tag == "img" } ?: return
    image.attrValue("src")?.let { src ->
        applyUrl(draft, HtmlAttribute("src", src, image.span), interpolate(draft, src))
    }
    image.attrValue("alt")?.let { draft.props["alt"] = PropValue.Str(it) }
    image.attrValue("width")?.let { draft.attrWidth = dimensionSpec(it) }
    image.attrValue("height")?.let { draft.attrHeight = dimensionSpec(it) }
}

internal fun applyFraction(draft: NodeDraft) {
    val value = draft.props.numberOr("value", 0.0)
    val min = if (draft.element.tag == "meter") draft.props.numberOr("min", 0.0) else 0.0
    val max = draft.props.numberOr("max", 1.0)
    draft.props.putIfAbsent("value", PropValue.Num(value))
    draft.props.putIfAbsent("max", PropValue.Num(max))
    if (max > min) {
        draft.props["fraction"] = PropValue.Num(((value - min) / (max - min)).coerceIn(0.0, 1.0))
    }
}

/** IR prop key for an attribute name. */
internal fun propKey(attributeName: String): String = when (attributeName) {
    "for" -> "htmlFor"
    "viewbox" -> "viewBox"
    "class" -> "className"
    else -> camelCase(attributeName)
}

/** Typed value for an attribute this frontend does not interpret. */
internal fun inferPropValue(value: String): PropValue {
    if (value.isEmpty()) return PropValue.Bool(true)
    when (value.trim().lowercase()) {
        "true" -> return PropValue.Bool(true)
        "false" -> return PropValue.Bool(false)
    }
    parseCssNumber(value)?.let { return PropValue.Num(it) }
    return PropValue.Str(value)
}

internal val HANDLER_PATTERN: Regex = Regex("^\\s*(?:return\\s+)?([A-Za-z_$][\\w$]*)\\s*\\(")
internal val WHITESPACE: Regex = Regex("\\s+")

internal val URL_ATTRIBUTES: Set<String> = setOf(
    "href",
    "src",
    "action",
    "cite",
    "poster",
    "data",
    "formaction",
    "background",
)

internal val BOOLEAN_ATTRIBUTES: Set<String> = setOf(
    "checked", "disabled", "selected", "open", "readonly", "required", "multiple",
    "controls", "autoplay", "loop", "muted", "reversed", "novalidate", "autofocus",
    "hidden", "async", "defer", "itemscope", "nomodule", "playsinline", "default",
    "inert", "truespeed", "visible",
)

internal val NUMBER_ATTRIBUTES: Set<String> = setOf(
    "maxlength", "minlength", "rows", "cols",
    "colspan", "rowspan", "span", "start", "size", "width", "height",
)

/** Numeric on range/number/progress/meter, a date/time string elsewhere. */
internal val NUMERIC_OR_STRING_ATTRIBUTES: Set<String> = setOf("min", "max", "step", "low", "high", "optimum")

internal val STRING_ATTRIBUTES: Set<String> = setOf(
    "name", "placeholder", "alt", "type", "method", "target", "rel", "for",
    "autocomplete", "pattern", "accept", "label", "scope", "datetime", "viewbox",
    "enctype", "list", "inputmode", "enterkeyhint", "loading", "decoding",
    "referrerpolicy", "crossorigin", "media", "sizes", "srcset", "usemap",
    "headers", "abbr", "axis", "charset", "content", "http-equiv", "wrap",
    "capture", "kind", "srclang", "preload", "shape", "coords", "ping",
)
