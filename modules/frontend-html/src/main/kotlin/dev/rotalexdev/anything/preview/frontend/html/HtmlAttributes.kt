package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * Attribute application: identity/semantics, control state, URLs, events and
 * bindings are typed into the draft; anything else is preserved as a prop
 * with an inferred type, so no attribute is silently dropped. Attribute
 * values pass through `{{path}}` interpolation first (except event handler
 * code and `style`, which are declared verbatim).
 */
internal fun HtmlConverter.applyAttributes(draft: NodeDraft) {
    seedImplicitClick(draft)
    for (attribute in draft.element.attributes) {
        applyAttribute(draft, attribute)
    }
    applyTagSpecific(draft)
}

/** Controls a browser activates on click get an implicit action (see converter). */
private fun seedImplicitClick(draft: NodeDraft) {
    val tag = draft.element.tag
    draft.implicitClick = when {
        draft.kind in TOGGLE_KINDS || draft.kind == NodeKinds.Button -> true
        tag == "a" && draft.element.hasAttribute("href") -> true
        tag == "summary" || tag == "select" -> true
        tag == "input" &&
            draft.element.attrValue("type")?.lowercase() in
            setOf("submit", "button", "reset", "image") -> true
        else -> false
    }
}

private fun HtmlConverter.applyAttribute(draft: NodeDraft, attribute: HtmlAttribute) {
    val name = attribute.name
    when {
        name == "style" -> draft.inlineStyle = attribute.value
        name.startsWith("on") && name.length > 2 -> applyEventAttribute(draft, attribute)
        name == "data-bind" -> applyDataBind(draft, attribute)
        else -> applyValueAttribute(draft, attribute, interpolate(draft, attribute.value))
    }
}

/**
 * Inline handler code is declared, never executed: the action is named by
 * the first called function when there is one (`save()` → `click:save@key`),
 * otherwise `inline`, and the raw code stays in `eventHandlers`.
 */
private fun applyEventAttribute(draft: NodeDraft, attribute: HtmlAttribute) {
    val event = attribute.name.removePrefix("on")
    val raw = attribute.value.trim()
    val handler = HANDLER_PATTERN.find(raw)?.groupValues?.get(1) ?: "inline"
    draft.pendingEvents += PendingEvent(event, handler, raw)
    draft.implicitClick = draft.implicitClick || event == "click"
}

/** `data-bind="path"` binds the element's text to a request input. */
private fun HtmlConverter.applyDataBind(draft: NodeDraft, attribute: HtmlAttribute) {
    val path = attribute.value.trim()
    val resolved = resolveInput(path)
    draft.bindings[path] = PropValue.MapVal(
        mapOf(
            "path" to PropValue.Str(path),
            "resolved" to PropValue.Bool(resolved != null),
        ),
    )
    draft.props["text"] = PropValue.Str(
        if (resolved == null) "{{$path}}" else scalarText(resolved),
    )
}

private fun HtmlConverter.applyValueAttribute(draft: NodeDraft, attribute: HtmlAttribute, value: String) {
    when (attribute.name) {
        "id" -> draft.id = value.trim().takeIf { it.isNotEmpty() }
        "class" -> applyClass(draft, value)
        "title" -> draft.props["title"] = PropValue.Str(value)
        "lang", "dir" -> draft.props[attribute.name] = PropValue.Str(value)
        "hidden" -> draft.props["visible"] = PropValue.Bool(false)
        "tabindex" -> applyNumberProp(draft, "tabIndex", value, attribute)
        "role" -> applyRole(draft, value)
        "aria-label" -> draft.label = value
        "aria-hidden" -> {
            draft.ariaProps["hidden"] = PropValue.Str(value)
            if (value.trim().lowercase() == "true") draft.props["visible"] = PropValue.Bool(false)
        }
        "data-testid", "data-test-id", "data-test" -> draft.testTag = value
        "contenteditable" -> draft.props["contentEditable"] =
            PropValue.Bool(value.trim().lowercase() != "false")
        else -> applyGenericAttribute(draft, attribute, value)
    }
}

private fun applyClass(draft: NodeDraft, value: String) {
    val classes = value.split(WHITESPACE).filter { it.isNotEmpty() }
    if (classes.isEmpty()) return
    draft.props["className"] = PropValue.Str(classes.joinToString(" "))
    draft.props["classes"] = PropValue.ListVal(classes.map { PropValue.Str(it) })
}

private fun applyRole(draft: NodeDraft, value: String) {
    val role = value.trim().lowercase()
    draft.props["ariaRole"] = PropValue.Str(role)
    ARIA_ROLES[role]?.let { draft.roleOverride = it }
    if (role == "switch") draft.implicitClick = true
}

private fun HtmlConverter.applyGenericAttribute(draft: NodeDraft, attribute: HtmlAttribute, value: String) {
    val name = attribute.name
    when {
        name.startsWith("data-") -> draft.dataProps[camelCase(name.removePrefix("data-"))] =
            inferPropValue(value)
        name.startsWith("aria-") -> draft.ariaProps[camelCase(name.removePrefix("aria-"))] =
            inferPropValue(value)
        name in URL_ATTRIBUTES -> applyUrl(draft, attribute, value)
        name in BOOLEAN_ATTRIBUTES -> applyBooleanAttribute(draft, name)
        name == "value" -> applyValueProp(draft, value, attribute)
        name in NUMBER_ATTRIBUTES -> applyNumberProp(draft, camelCase(name), value, attribute)
        name in NUMERIC_OR_STRING_ATTRIBUTES -> applyNumericOrString(draft, name, value)
        name in STRING_ATTRIBUTES -> draft.props[propKey(name)] = PropValue.Str(value)
        else -> draft.props[camelCase(name)] = inferPropValue(value)
    }
}

/**
 * URLs are props only — nothing is fetched or navigated. Script-bearing
 * schemes (`javascript:`, `vbscript:`, `data:text/html`) are dropped with a
 * warning so a host rendering the prop cannot be tricked into running them.
 */
private fun HtmlConverter.applyUrl(draft: NodeDraft, attribute: HtmlAttribute, value: String) {
    val url = value.trim()
    val scheme = url.substringBefore(':', "").lowercase()
        .filter { it.isLetterOrDigit() || it == '+' || it == '-' || it == '.' }
    val unsafe = scheme in setOf("javascript", "vbscript") ||
        (scheme == "data" && !url.lowercase().startsWith("data:image/"))
    if (unsafe) {
        sink.warning(
            code = "html.unsafe-url",
            message = "unsafe URL scheme in ${attribute.name} dropped; URLs are never executed or fetched",
            span = attribute.span,
        )
        return
    }
    draft.props[propKey(attribute.name)] = PropValue.Str(url)
}

/** Boolean attributes are true by presence, whatever the value says (HTML rule). */
private fun applyBooleanAttribute(draft: NodeDraft, name: String) {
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

private fun HtmlConverter.applyNumberProp(draft: NodeDraft, key: String, value: String, attribute: HtmlAttribute) {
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
private fun HtmlConverter.applyValueProp(draft: NodeDraft, value: String, attribute: HtmlAttribute) {
    val type = draft.element.attrValue("type")?.trim()?.lowercase()
    val numeric = draft.element.tag in setOf("progress", "meter", "li", "data") ||
        (draft.element.tag == "input" && type in setOf("range", "number"))
    if (numeric) {
        applyNumberProp(draft, "value", value, attribute)
    } else {
        draft.props["value"] = PropValue.Str(value)
    }
}

private fun applyNumericOrString(draft: NodeDraft, name: String, value: String) {
    val number = parseCssNumber(value)
    draft.props[name] = if (number == null) PropValue.Str(value) else PropValue.Num(number)
}

/** Per-tag props that need the whole element: input type/value, sizes, fractions. */
private fun HtmlConverter.applyTagSpecific(draft: NodeDraft) {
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

private fun HtmlConverter.applyInputSpecific(draft: NodeDraft) {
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

private fun MutableMap<String, PropValue>.numberOr(key: String, fallback: Double): Double =
    (this[key] as? PropValue.Num)?.value ?: fallback

/** `width`/`height` attributes: pixels, or a percentage of the parent. */
private fun applyDimensionAttributes(draft: NodeDraft) {
    draft.element.attrValue("width")?.let { draft.attrWidth = dimensionSpec(it) }
    draft.element.attrValue("height")?.let { draft.attrHeight = dimensionSpec(it) }
}

private fun dimensionSpec(value: String): SizeSpec? {
    val text = value.trim()
    if (text.endsWith("%")) {
        val percent = parseCssNumber(text.dropLast(1)) ?: return null
        return if (percent >= 100.0) SizeSpec.Fill else SizeSpec.Fraction((percent / 100.0).coerceIn(0.0, 1.0))
    }
    val pixels = parseCssNumber(text.removeSuffix("px")) ?: return null
    return if (pixels >= 0.0) SizeSpec.Fixed(pixels) else null
}

private fun HtmlConverter.applyPicture(draft: NodeDraft) {
    val image = draft.element.elementChildren.firstOrNull { it.tag == "img" } ?: return
    image.attrValue("src")?.let { src ->
        applyUrl(draft, HtmlAttribute("src", src, image.span), interpolate(draft, src))
    }
    image.attrValue("alt")?.let { draft.props["alt"] = PropValue.Str(it) }
    image.attrValue("width")?.let { draft.attrWidth = dimensionSpec(it) }
    image.attrValue("height")?.let { draft.attrHeight = dimensionSpec(it) }
}

private fun applyFraction(draft: NodeDraft) {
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
private fun propKey(attributeName: String): String = when (attributeName) {
    "for" -> "htmlFor"
    "viewbox" -> "viewBox"
    "class" -> "className"
    else -> camelCase(attributeName)
}

/** Typed value for an attribute this frontend does not interpret. */
private fun inferPropValue(value: String): PropValue {
    if (value.isEmpty()) return PropValue.Bool(true)
    when (value.trim().lowercase()) {
        "true" -> return PropValue.Bool(true)
        "false" -> return PropValue.Bool(false)
    }
    parseCssNumber(value)?.let { return PropValue.Num(it) }
    return PropValue.Str(value)
}

private val HANDLER_PATTERN: Regex = Regex("^\\s*(?:return\\s+)?([A-Za-z_$][\\w$]*)\\s*\\(")
private val WHITESPACE: Regex = Regex("\\s+")

private val URL_ATTRIBUTES: Set<String> = setOf(
    "href",
    "src",
    "action",
    "cite",
    "poster",
    "data",
    "formaction",
    "background",
)

private val BOOLEAN_ATTRIBUTES: Set<String> = setOf(
    "checked", "disabled", "selected", "open", "readonly", "required", "multiple",
    "controls", "autoplay", "loop", "muted", "reversed", "novalidate", "autofocus",
    "hidden", "async", "defer", "itemscope", "nomodule", "playsinline", "default",
    "inert", "truespeed", "visible",
)

private val NUMBER_ATTRIBUTES: Set<String> = setOf(
    "maxlength", "minlength", "rows", "cols",
    "colspan", "rowspan", "span", "start", "size", "width", "height",
)

/** Numeric on range/number/progress/meter, a date/time string elsewhere. */
private val NUMERIC_OR_STRING_ATTRIBUTES: Set<String> = setOf("min", "max", "step", "low", "high", "optimum")

private val STRING_ATTRIBUTES: Set<String> = setOf(
    "name", "placeholder", "alt", "type", "method", "target", "rel", "for",
    "autocomplete", "pattern", "accept", "label", "scope", "datetime", "viewbox",
    "enctype", "list", "inputmode", "enterkeyhint", "loading", "decoding",
    "referrerpolicy", "crossorigin", "media", "sizes", "srcset", "usemap",
    "headers", "abbr", "axis", "charset", "content", "http-equiv", "wrap",
    "capture", "kind", "srclang", "preload", "shape", "coords", "ping",
)
