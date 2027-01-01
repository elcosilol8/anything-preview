package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

private val BINDING_PATTERN: Regex = Regex("""\{\{\s*([A-Za-z_$][\w$]*(?:\.[\w$]+)*)\s*}}""")

/**
 * `{{path}}` template interpolation in text and attribute values,
 * resolved from the request inputs (dotted paths walk nested maps).
 * This is a declared preview convention, not a framework: unresolved
 * expressions stay literal and are recorded in the node's `bindings`.
 */
internal fun HtmlConverter.interpolate(draft: NodeDraft, text: String): String {
    if ("{{" !in text) return text
    return BINDING_PATTERN.replace(text) { match ->
        val path = match.groupValues[1]
        val resolved = resolveInput(path)
        draft.bindings[path] = PropValue.MapVal(
            mapOf(
                "path" to PropValue.Str(path),
                "resolved" to PropValue.Bool(resolved != null),
            ),
        )
        if (resolved == null) match.value else scalarText(resolved)
    }
}

internal fun HtmlConverter.resolveInput(path: String): PropValue? {
    if (path.isEmpty()) return null
    inputs[path]?.let { return it }
    var current: PropValue = inputs[path.substringBefore('.')] ?: return null
    for (segment in path.split('.').drop(1)) {
        current = (current as? PropValue.MapVal)?.entries?.get(segment) ?: return null
    }
    return current
}

internal fun HtmlConverter.scalarText(value: PropValue): String = when (value) {
    is PropValue.Str -> value.value
    is PropValue.Num -> value.render()
    is PropValue.Bool -> value.value.toString()
    else -> value.render()
}
