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
internal fun seedImplicitClick(draft: NodeDraft) {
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

internal fun HtmlConverter.applyAttribute(draft: NodeDraft, attribute: HtmlAttribute) {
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
internal fun applyEventAttribute(draft: NodeDraft, attribute: HtmlAttribute) {
    val event = attribute.name.removePrefix("on")
    val raw = attribute.value.trim()
    val handler = HANDLER_PATTERN.find(raw)?.groupValues?.get(1) ?: "inline"
    draft.pendingEvents += PendingEvent(event, handler, raw)
    draft.implicitClick = draft.implicitClick || event == "click"
}

/** `data-bind="path"` binds the element's text to a request input. */
internal fun HtmlConverter.applyDataBind(draft: NodeDraft, attribute: HtmlAttribute) {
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

internal fun HtmlConverter.applyValueAttribute(draft: NodeDraft, attribute: HtmlAttribute, value: String) {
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

internal fun applyClass(draft: NodeDraft, value: String) {
    val classes = value.split(WHITESPACE).filter { it.isNotEmpty() }
    if (classes.isEmpty()) return
    draft.props["className"] = PropValue.Str(classes.joinToString(" "))
    draft.props["classes"] = PropValue.ListVal(classes.map { PropValue.Str(it) })
}

internal fun applyRole(draft: NodeDraft, value: String) {
    val role = value.trim().lowercase()
    draft.props["ariaRole"] = PropValue.Str(role)
    ARIA_ROLES[role]?.let { draft.roleOverride = it }
    if (role == "switch") draft.implicitClick = true
}

internal fun HtmlConverter.applyGenericAttribute(draft: NodeDraft, attribute: HtmlAttribute, value: String) {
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
internal fun HtmlConverter.applyUrl(draft: NodeDraft, attribute: HtmlAttribute, value: String) {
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
