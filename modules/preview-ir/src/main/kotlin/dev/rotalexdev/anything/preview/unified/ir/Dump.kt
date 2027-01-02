package dev.rotalexdev.anything.preview.unified.ir

/**
 * Human-readable tree dump for debugging, golden tests and diagnostics:
 *
 * ```
 * column#root {background=#FFFFFFFF} [padding=16] @layout.xml:1:1
 *   text {text="Save", textSize=16sp} (actions: save)
 * ```
 *
 * One node per line, children indented by [indent] spaces. Props render via
 * [PropValue.render]; the bracketed section summarizes the non-empty [Style]
 * fields; semantics appear only as `[tag=…]`/`[label=…]` when set.
 */
public fun UiNode.dump(indent: Int = 2): String {
    require(indent >= 0) { "dump indent must be >= 0, was $indent" }
    val out = StringBuilder()
    dumpInto(out, level = 0, indent = indent)
    return out.toString()
}

private fun UiNode.dumpInto(out: StringBuilder, level: Int, indent: Int) {
    if (out.isNotEmpty()) out.append('\n')
    out.append(" ".repeat(level * indent))
    out.append(kind.id)
    id?.let { out.append('#').append(it) }
    if (!props.isEmpty) {
        out.append(
            props.asMap().entries.joinToString(prefix = " {", postfix = "}") { (key, value) ->
                "$key=${value.render()}"
            },
        )
    }
    styleSummary()?.let { out.append(" [").append(it).append(']') }
    semantics.testTag?.let { out.append(" [tag=").append(it).append(']') }
    semantics.label?.let { out.append(" [label=\"").append(it).append("\"]") }
    if (actions.isNotEmpty()) {
        out.append(actions.joinToString(prefix = " (actions: ", postfix = ")") { it.id })
    }
    bounds?.let {
        out.append(" [bounds=").append(formatNumber(it.x)).append(',').append(formatNumber(it.y))
            .append(' ').append(formatNumber(it.width)).append('x').append(formatNumber(it.height)).append(']')
    }
    span?.let { out.append(" @").append(it) }
    for (child in children) child.dumpInto(out, level + 1, indent)
}

private fun UiNode.styleSummary(): String? {
    if (style.isEmpty) return null
    val parts = mutableListOf<String>()
    style.padding?.let { parts += "padding=${it.render()}" }
    style.margin?.let { parts += "margin=${it.render()}" }
    style.background?.let { parts += "background=${it.toHexString()}" }
    style.cornerRadius?.let { parts += "corner=${formatNumber(it)}" }
    style.alpha?.let { parts += "alpha=$it" }
    style.elevation?.let { parts += "elevation=${formatNumber(it)}" }
    style.border?.let { parts += "border=${formatNumber(it.width)} ${it.color.toHexString()}" }
    style.width?.let { parts += "width=${it.render()}" }
    style.height?.let { parts += "height=${it.render()}" }
    style.weight?.let { parts += "weight=$it" }
    return parts.joinToString(separator = ", ")
}

private fun Insets.render(): String = if (left == right && top == bottom) {
    if (left == top) formatNumber(left) else "${formatNumber(left)}x${formatNumber(top)}"
} else {
    "(${formatNumber(left)},${formatNumber(top)},${formatNumber(right)},${formatNumber(bottom)})"
}

private fun SizeSpec.render(): String = when (this) {
    is SizeSpec.Fixed -> formatNumber(dp)
    SizeSpec.Fill -> "fill"
    SizeSpec.Wrap -> "wrap"
    is SizeSpec.Fraction -> "${formatNumber(fraction * 100)}%"
    is SizeSpec.Calc -> "calc(${formatNumber(
        fraction * 100,
    )}% ${if (dp >= 0) "+" else "-"} ${formatNumber(kotlin.math.abs(dp))}dp)"
}

/** Dump of a whole evaluation: meta line, tree, then diagnostics. */
public fun PreviewResult.dump(): String = when (this) {
    is PreviewResult.Success -> buildString {
        append("success frontend=").append(meta.frontendId)
        append(" steps=").append(meta.steps)
        append(" actions=").append(meta.actionIds.joinToString(prefix = "[", postfix = "]"))
        append('\n').append(root.dump())
        for (diagnostic in diagnostics) append('\n').append(diagnostic)
    }
    is PreviewResult.Failure -> buildString {
        append("failure")
        for (diagnostic in diagnostics) append('\n').append(diagnostic)
    }
}
