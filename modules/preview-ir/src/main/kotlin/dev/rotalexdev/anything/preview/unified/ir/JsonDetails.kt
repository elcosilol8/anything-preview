package dev.rotalexdev.anything.preview.unified.ir

/*
 * JSON fragments for the IR detail types (style, semantics, span, bounds,
 * diagnostic, meta); the public entry points, node/value serialization and
 * the object/array/string primitives live in Json.
 */

internal fun Style.styleJson(level: Int, indent: Int): String {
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
        is SizeSpec.Calc -> listOf(
            "type" to jsonString("calc"),
            "fraction" to formatNumber(fraction),
            "dp" to formatNumber(dp),
        )
    }
    return jsonObject(fields, level, indent)
}

internal fun Semantics.semanticsJson(level: Int, indent: Int): String {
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

internal fun NodeAction.actionJson(level: Int, indent: Int): String {
    val fields = mutableListOf("id" to jsonString(id))
    label?.let { fields += "label" to jsonString(it) }
    return jsonObject(fields, level, indent)
}

internal fun SourceSpan.spanJson(level: Int, indent: Int): String {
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

internal fun Bounds.boundsJson(level: Int, indent: Int): String = jsonObject(
    listOf(
        "x" to formatNumber(x),
        "y" to formatNumber(y),
        "width" to formatNumber(width),
        "height" to formatNumber(height),
    ),
    level,
    indent,
)

internal fun Diagnostic.diagnosticJson(level: Int, indent: Int): String {
    val fields = mutableListOf(
        "severity" to jsonString(severity.name.lowercase()),
        "code" to jsonString(code),
        "message" to jsonString(message),
    )
    span?.let { fields += "span" to it.spanJson(level + 1, indent) }
    frontendId?.let { fields += "frontendId" to jsonString(it) }
    return jsonObject(fields, level, indent)
}

internal fun PreviewMeta.metaJson(level: Int, indent: Int): String = jsonObject(
    listOf(
        "frontendId" to jsonString(frontendId),
        "steps" to steps.toString(),
        "actionIds" to jsonArray(actionIds.map { jsonString(it) }, level + 1, indent),
    ),
    level,
    indent,
)
