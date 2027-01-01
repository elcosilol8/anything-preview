package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue

/** Boolean attributes are true by presence, whatever the value says (HTML rule). */
internal fun applyBooleanAttribute(draft: NodeDraft, name: String) {
    when (name) {
        "checked" -> {
            draft.checked = true
            draft.props["checked"] = PropValue.Bool(true)
        }
        "disabled" -> {
            draft.disabled = true
            draft.props["disabled"] = PropValue.Bool(true)
        }
        "selected" -> draft.props["selected"] = PropValue.Bool(true)
        "open" -> draft.props["open"] = PropValue.Bool(true)
        "readonly" -> draft.props["readOnly"] = PropValue.Bool(true)
        "required" -> draft.props["required"] = PropValue.Bool(true)
        "multiple" -> draft.props["multiple"] = PropValue.Bool(true)
        "controls" -> draft.props["controls"] = PropValue.Bool(true)
        "autoplay" -> draft.props["autoplay"] = PropValue.Bool(true)
        "loop" -> draft.props["loop"] = PropValue.Bool(true)
        "muted" -> draft.props["muted"] = PropValue.Bool(true)
        "reversed" -> draft.props["reversed"] = PropValue.Bool(true)
        "novalidate" -> draft.props["noValidate"] = PropValue.Bool(true)
        "autofocus" -> draft.props["autofocus"] = PropValue.Bool(true)
        else -> draft.props[camelCase(name)] = PropValue.Bool(true)
    }
}

internal fun HtmlConverter.applyNumberProp(draft: NodeDraft, key: String, value: String, attribute: HtmlAttribute) {
    val number = parseCssNumber(value)
    if (number == null) {
        sink.warning(
            code = "html.invalid-value",
            message = "invalid value '$value' for ${attribute.name}: expected a number; kept raw",
            span = attribute.span,
        )
        draft.props[key] = PropValue.Str(value)
    } else {
        draft.props[key] = PropValue.Num(number)
    }
}

/** `value` is numeric only where the control is; elsewhere it is text. */
internal fun HtmlConverter.applyValueProp(draft: NodeDraft, value: String, attribute: HtmlAttribute) {
    val type = draft.element.attrValue("type")?.trim()?.lowercase()
    val numeric = draft.element.tag in setOf("progress", "meter", "li", "data") ||
        (draft.element.tag == "input" && type in setOf("range", "number"))
    if (numeric) {
        applyNumberProp(draft, "value", value, attribute)
    } else {
        draft.props["value"] = PropValue.Str(value)
    }
}

internal fun applyNumericOrString(draft: NodeDraft, name: String, value: String) {
    val number = parseCssNumber(value)
    draft.props[name] = if (number == null) PropValue.Str(value) else PropValue.Num(number)
}

/** Per-tag props that need the whole element: input type/value, sizes, fractions. */
internal fun HtmlConverter.applyTagSpecific(draft: NodeDraft) {
    val element = draft.element
    when (element.tag) {
        "input" -> applyInputSpecific(draft)
        "button" -> draft.props.putIfAbsent(
            "buttonType",
            PropValue.Str(element.attrValue("type")?.trim()?.lowercase() ?: "submit"),
        )
        "textarea" -> {
            draft.props["multiline"] = PropValue.Bool(true)
            element.attrValue("value")?.let { draft.props["value"] = PropValue.Str(interpolate(draft, it)) }
        }
        "img", "canvas", "video", "svg" -> applyDimensionAttributes(draft)
        "picture" -> applyPicture(draft)
        "progress", "meter" -> applyFraction(draft)
        "details", "dialog" -> draft.props.putIfAbsent("open", PropValue.Bool(false))
        "iframe", "object", "embed" -> sink.warning(
            code = "html.embedded-content-not-loaded",
            message = "<${element.tag}> embedded content is declared but never loaded",
            span = element.span,
        )
        "svg" -> sink.warning(
            code = "html.svg-not-rendered",
            message = "inline <svg> is declared as html.svg; its drawing is not rendered",
            span = element.span,
        )
    }
    HEADING_LEVELS[element.tag]?.let { draft.props["headingLevel"] = PropValue.Num(it.toDouble()) }
    if (draft.kind == NodeKinds.Checkbox || draft.kind == NodeKinds.Radio) {
        draft.props.putIfAbsent("checked", PropValue.Bool(draft.checked ?: false))
        if (draft.checked == null) draft.checked = false
    }
}

internal fun HtmlConverter.applyInputSpecific(draft: NodeDraft) {
    val element = draft.element
    val type = element.attrValue("type")?.trim()?.lowercase() ?: "text"
    draft.props["inputType"] = PropValue.Str(type)
    when (type) {
        "password" -> draft.props["password"] = PropValue.Bool(true)
        "hidden" -> draft.props["visible"] = PropValue.Bool(false)
        "submit", "reset" -> draft.props.putIfAbsent(
            "text",
            PropValue.Str(if (type == "submit") "Submit" else "Reset"),
        )
        "image" -> applyDimensionAttributes(draft)
    }
    if (draft.kind == NodeKinds.Slider) {
        val min = draft.props.numberOr("min", 0.0)
        val max = draft.props.numberOr("max", 100.0)
        val value = draft.props.numberOr("value", (min + max) / 2.0)
        draft.props.putIfAbsent("min", PropValue.Num(min))
        draft.props.putIfAbsent("max", PropValue.Num(max))
        draft.props.putIfAbsent("value", PropValue.Num(value))
        if (max > min) draft.props["fraction"] = PropValue.Num(((value - min) / (max - min)).coerceIn(0.0, 1.0))
    }
}

internal fun MutableMap<String, PropValue>.numberOr(key: String, fallback: Double): Double =
    (this[key] as? PropValue.Num)?.value ?: fallback

/** `width`/`height` attributes: pixels, or a percentage of the parent. */
