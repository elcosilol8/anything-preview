package dev.rota.preview.unified.ir

/**
 * Deterministic JSON serialization of the IR, hand-written to keep the
 * module at zero runtime dependencies. Key order is fixed (insertion order
 * for props), unset fields are omitted, and numbers print without a
 * trailing `.0`, so output is stable enough for golden files and snapshot
 * tests. This is a one-way export for tooling/inspectors; there is no
 * parser here by design.
 *
 * [indent] is the spaces per level; `indent = 0` produces compact JSON.
 */

public fun UiNode.toJson(indent: Int = 2): String {
    require(indent >= 0) { "toJson indent must be >= 0, was $indent" }
    return nodeJson(level = 0, indent = indent)
}

public fun PropValue.toJson(indent: Int = 2): String {
    require(indent >= 0) { "toJson indent must be >= 0, was $indent" }
    return valueJson(level = 0, indent = indent)
}

public fun Diagnostic.toJson(indent: Int = 2): String {
    require(indent >= 0) { "toJson indent must be >= 0, was $indent" }
    return diagnosticJson(level = 0, indent = indent)
}

public fun PreviewResult.toJson(indent: Int = 2): String {
    require(indent >= 0) { "toJson indent must be >= 0, was $indent" }
    val fields = mutableListOf<Pair<String, String>>()
    when (this) {
        is PreviewResult.Success -> {
            fields += "status" to jsonString("success")
            fields += "meta" to meta.metaJson(level = 1, indent = indent)
            if (diagnostics.isNotEmpty()) {
                fields += "diagnostics" to jsonArray(diagnostics.map { it.diagnosticJson(2, indent) }, 1, indent)
            }
            fields += "root" to root.nodeJson(level = 1, indent = indent)
        }
        is PreviewResult.Failure -> {
            fields += "status" to jsonString("failure")
            fields += "diagnostics" to jsonArray(diagnostics.map { it.diagnosticJson(2, indent) }, 1, indent)
        }
    }
    return jsonObject(fields, level = 0, indent = indent)
}

private fun UiNode.nodeJson(level: Int, indent: Int): String {
    val fields = mutableListOf<Pair<String, String>>()
    fields += "kind" to jsonString(kind.id)
    id?.let { fields += "id" to jsonString(it) }
    if (!props.isEmpty) {
        val entries = props.asMap().map { (key, value) -> key to value.valueJson(level + 2, indent) }
        fields += "props" to jsonObject(entries, level + 1, indent)
    }
    if (!style.isEmpty) fields += "style" to style.styleJson(level + 1, indent)
    if (!semantics.isEmpty) fields += "semantics" to semantics.semanticsJson(level + 1, indent)
    if (actions.isNotEmpty()) {
        fields += "actions" to jsonArray(actions.map { it.actionJson(level + 2, indent) }, level + 1, indent)
    }
    span?.let { fields += "span" to it.spanJson(level + 1, indent) }
    bounds?.let { fields += "bounds" to it.boundsJson(level + 1, indent) }
    if (children.isNotEmpty()) {
        fields += "children" to jsonArray(children.map { it.nodeJson(level + 2, indent) }, level + 1, indent)
    }
    return jsonObject(fields, level, indent)
}

private fun PropValue.valueJson(level: Int, indent: Int): String {
    val fields = mutableListOf<Pair<String, String>>()
    when (this) {
        is PropValue.Str -> {
            fields += "type" to jsonString("string")
            fields += "value" to jsonString(value)
        }
        is PropValue.Num -> {
            fields += "type" to jsonString("number")
            fields += "value" to formatNumber(value)
        }
        is PropValue.Bool -> {
            fields += "type" to jsonString("boolean")
            fields += "value" to value.toString()
        }
        is PropValue.Color -> {
            fields += "type" to jsonString("color")
            fields += "value" to jsonString(toHexString())
            fields += "argb" to argb.toString()
        }
        is PropValue.Dim -> {
            fields += "type" to jsonString("dim")
            fields += "value" to formatNumber(value)
            fields += "unit" to jsonString(unit.suffix)
        }
        is PropValue.EnumVal -> {
            fields += "type" to jsonString("enum")
            fields += "enumType" to jsonString(type)
            fields += "name" to jsonString(name)
        }
        is PropValue.ListVal -> {
            fields += "type" to jsonString("list")
            fields += "items" to jsonArray(items.map { it.valueJson(level + 2, indent) }, level + 1, indent)
        }
        is PropValue.MapVal -> {
            fields += "type" to jsonString("map")
            val entries = this.entries.map { (key, value) -> key to value.valueJson(level + 2, indent) }
            fields += "entries" to jsonObject(entries, level + 1, indent)
        }
        is PropValue.Ref -> {
            fields += "type" to jsonString("ref")
            fields += "kind" to jsonString(kind.id)
            fields += "name" to jsonString(name)
        }
        PropValue.Null -> fields += "type" to jsonString("null")
    }
    return jsonObject(fields, level, indent)
}

private fun Style.styleJson(level: Int, indent: Int): String {
    val fields = mutableListOf<Pair<String, String>>()
    padding?.let { fields += "padding" to it.insetsJson(level + 1, indent) }
    margin?.let { fields += "margin" to it.insetsJson(level + 1, indent) }
    background?.let { fields += "background" to jsonString(it.toHexString()) }
    cornerRadius?.let { fields += "cornerRadius" to formatNumber(it) }
    alpha?.let { fields += "alpha" to formatNumber(it.toDouble()) }
    elevation?.let { fields += "elevation" to formatNumber(it) }
    border?.let { fields += "border" to it.borderJson(level + 1, indent) }
    width?.let { fields += "width" to it.sizeSpecJson(level + 1, indent) }
    height?.let { fields += "height" to it.sizeSpecJson(level + 1, indent) }
    weight?.let { fields += "weight" to formatNumber(it.toDouble()) }
    return jsonObject(fields, level, indent)
}

private fun Insets.insetsJson(level: Int, indent: Int): String = jsonObject(
    listOf(
        "left" to formatNumber(left),
        "top" to formatNumber(top),
        "right" to formatNumber(right),
        "bottom" to formatNumber(bottom),
    ),
    level,
    indent,
)

private fun Border.borderJson(level: Int, indent: Int): String {
    val fields = mutableListOf(
        "width" to formatNumber(width),
        "color" to jsonString(color.toHexString()),
    )
    cornerRadiusDp?.let { fields += "cornerRadius" to formatNumber(it) }
    return jsonObject(fields, level, indent)
}

private fun SizeSpec.sizeSpecJson(level: Int, indent: Int): String {
    val fields = when (this) {
        is SizeSpec.Fixed -> listOf("type" to jsonString("fixed"), "dp" to formatNumber(dp))
        SizeSpec.Fill -> listOf("type" to jsonString("fill"))
        SizeSpec.Wrap -> listOf("type" to jsonString("wrap"))
        is SizeSpec.Fraction -> listOf("type" to jsonString("fraction"), "fraction" to formatNumber(fraction))
    }
    return jsonObject(fields, level, indent)
}

private fun Semantics.semanticsJson(level: Int, indent: Int): String {
    val fields = mutableListOf<Pair<String, String>>()
    role?.let { fields += "role" to jsonString(it.name) }
    label?.let { fields += "label" to jsonString(it) }
    testTag?.let { fields += "testTag" to jsonString(it) }
    stateDescription?.let { fields += "stateDescription" to jsonString(it) }
    if (heading) fields += "heading" to "true"
    if (disabled) fields += "disabled" to "true"
    if (actions.isNotEmpty()) {
        fields += "actions" to jsonArray(actions.map { it.actionJson(level + 2, indent) }, level + 1, indent)
    }
    return jsonObject(fields, level, indent)
}

private fun NodeAction.actionJson(level: Int, indent: Int): String {
    val fields = mutableListOf("id" to jsonString(id))
    label?.let { fields += "label" to jsonString(it) }
    return jsonObject(fields, level, indent)
}

private fun SourceSpan.spanJson(level: Int, indent: Int): String {
    val fields = mutableListOf<Pair<String, String>>()
    file?.let { fields += "file" to jsonString(it) }
    fields += "startLine" to startLine.toString()
    fields += "startColumn" to startColumn.toString()
    fields += "endLine" to endLine.toString()
    fields += "endColumn" to endColumn.toString()
    startOffset?.let { fields += "startOffset" to it.toString() }
    endOffset?.let { fields += "endOffset" to it.toString() }
    return jsonObject(fields, level, indent)
}

private fun Bounds.boundsJson(level: Int, indent: Int): String = jsonObject(
    listOf(
        "x" to formatNumber(x),
        "y" to formatNumber(y),
        "width" to formatNumber(width),
        "height" to formatNumber(height),
    ),
    level,
    indent,
)

private fun Diagnostic.diagnosticJson(level: Int, indent: Int): String {
    val fields = mutableListOf(
        "severity" to jsonString(severity.name.lowercase()),
        "code" to jsonString(code),
        "message" to jsonString(message),
    )
    span?.let { fields += "span" to it.spanJson(level + 1, indent) }
    frontendId?.let { fields += "frontendId" to jsonString(it) }
    return jsonObject(fields, level, indent)
}

private fun PreviewMeta.metaJson(level: Int, indent: Int): String = jsonObject(
    listOf(
        "frontendId" to jsonString(frontendId),
        "steps" to steps.toString(),
        "actionIds" to jsonArray(actionIds.map { jsonString(it) }, level + 1, indent),
    ),
    level,
    indent,
)

private fun jsonObject(fields: List<Pair<String, String>>, level: Int, indent: Int): String {
    if (fields.isEmpty()) return "{}"
    if (indent == 0) {
        return fields.joinToString(prefix = "{", postfix = "}", separator = ",") { (key, value) ->
            "${jsonString(key)}:$value"
        }
    }
    val pad = " ".repeat((level + 1) * indent)
    val closingPad = " ".repeat(level * indent)
    return fields.joinToString(prefix = "{\n", postfix = "\n$closingPad}", separator = ",\n") { (key, value) ->
        "$pad${jsonString(key)}: $value"
    }
}

private fun jsonArray(items: List<String>, level: Int, indent: Int): String {
    if (items.isEmpty()) return "[]"
    if (indent == 0) return items.joinToString(prefix = "[", postfix = "]", separator = ",")
    val pad = " ".repeat((level + 1) * indent)
    val closingPad = " ".repeat(level * indent)
    return items.joinToString(prefix = "[\n", postfix = "\n$closingPad]", separator = ",\n") { "$pad$it" }
}

private fun jsonString(value: String): String {
    val out = StringBuilder(value.length + 2)
    out.append('"')
    for (char in value) {
        when (char) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            else -> if (char < ' ') {
                out.append("\\u").append(char.code.toString(16).padStart(4, '0'))
            } else {
                out.append(char)
            }
        }
    }
    out.append('"')
    return out.toString()
}
