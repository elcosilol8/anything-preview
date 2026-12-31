package dev.rotalexdev.anything.preview.compose

/*
 * Deterministic serialisations of the IR: an indented text dump for
 * humans/goldens and a compact JSON form for tooling. Both are pure
 * functions of the tree — same tree, same bytes, on every run.
 * Props are emitted in sorted key order here (canonical form), even
 * though the IR preserves source order.
 */

/** One line per node: `Kind(id) [modifier…] prop=value "text"`. */
public fun UiNode.dump(): String {
    val out = StringBuilder()
    fun rec(node: UiNode, indent: String) {
        out.append(indent).append(node.kind).append('(').append(node.id).append(')')
        node.headline()?.let { out.append(' ').append(it) }
        if (node.modifiers.isNotEmpty()) {
            out.append(" [").append(node.modifiers.joinToString(".") { it.render() }).append(']')
        }
        val props = node.displayProps()
        if (props.isNotEmpty()) {
            out.append(' ').append(
                props.entries.sortedBy { it.key }
                    .joinToString(" ") { (key, value) -> "$key=${value.render()}" },
            )
        }
        out.append('\n')
        for (child in node.children) rec(child, "$indent  ")
    }
    rec(this, "")
    return out.toString().trimEnd('\n')
}

/** The node's most identifying payload, for dumps. */
private fun UiNode.headline(): String? = when (this) {
    is UiNode.Text -> PropValue.Str(text).render()
    is UiNode.Column -> listOfNotNull(
        verticalArrangement?.let { "verticalArrangement=Arrangement.$it" },
        horizontalAlignment?.let { "horizontalAlignment=Alignment.${it.name}" },
    ).joinToString(" ").ifEmpty { null }
    is UiNode.Row -> listOfNotNull(
        horizontalArrangement?.let { "horizontalArrangement=Arrangement.$it" },
        verticalAlignment?.let { "verticalAlignment=Alignment.${it.name}" },
    ).joinToString(" ").ifEmpty { null }
    is UiNode.Box -> contentAlignment?.let { "contentAlignment=Alignment.${it.name}" }
    is UiNode.Button -> if (enabled) null else "enabled=false"
    is UiNode.Surface -> color?.let { "color=$it" }
    is UiNode.Divider -> listOfNotNull(
        thickness?.let { "thickness=$it" },
        color?.let { "color=$it" },
    ).joinToString(" ").ifEmpty { null }
    is UiNode.Canvas -> "declaredSize=$declaredSize commands=[${commands.joinToString("; ") { it.render() }}]"
    is UiNode.DatePicker -> "selectedDateMillis=$selectedDateMillis displayedMonthMillis=$displayedMonthMillis"
    is UiNode.DateRangePicker ->
        "selectedStartDateMillis=$selectedStartDateMillis selectedEndDateMillis=$selectedEndDateMillis " +
            "displayedMonthMillis=$displayedMonthMillis"
    is UiNode.TimePicker -> "hour=$hour minute=$minute is24Hour=$is24Hour"
    else -> null
}

/** Typed fields folded into props for display, without duplicating [UiNode.props]. */
private fun UiNode.displayProps(): Map<String, PropValue> {
    val out = LinkedHashMap<String, PropValue>()
    when (this) {
        is UiNode.Text -> {
            color?.let { out["color"] = PropValue.ColorVal(it) }
            fontSize?.let { out["fontSize"] = PropValue.SpVal(it) }
            fontWeight?.let { out["fontWeight"] = PropValue.EnumVal("FontWeight.${it.name}") }
            textAlign?.let { out["textAlign"] = PropValue.EnumVal("TextAlign.${it.name}") }
            maxLines?.let { out["maxLines"] = PropValue.Num(it.toDouble()) }
        }
        is UiNode.Canvas -> {
            out["declaredWidth"] = PropValue.Num(declaredSize.width)
            out["declaredHeight"] = PropValue.Num(declaredSize.height)
            out["commands"] = PropValue.ListVal(commands.map { PropValue.Str(it.render()) })
        }
        is UiNode.DatePicker -> {
            out["selectedDateMillis"] = selectedDateMillis?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
            out["displayedMonthMillis"] = displayedMonthMillis?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
        }
        is UiNode.DateRangePicker -> {
            out["selectedStartDateMillis"] =
                selectedStartDateMillis?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
            out["selectedEndDateMillis"] =
                selectedEndDateMillis?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
            out["displayedMonthMillis"] = displayedMonthMillis?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
        }
        is UiNode.TimePicker -> {
            out["hour"] = hour?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
            out["minute"] = minute?.let { PropValue.Num(it.toDouble()) } ?: PropValue.Null
            out["is24Hour"] = PropValue.Bool(is24Hour)
        }
        else -> Unit
    }
    out.putAll(props)
    return out
}

/**
 * Compact JSON: `{"kind":"Column","id":"0","modifiers":[…],"props":{…},"children":[…]}`.
 * Hand-written (no dependencies) with full string escaping.
 */
public fun UiNode.toJson(): String {
    val out = StringBuilder()
    fun writeString(value: String) {
        out.append('"')
        for (c in value) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                else -> if (c.code < 0x20) {
                    out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
                } else {
                    out.append(c)
                }
            }
        }
        out.append('"')
    }
    fun writeProp(value: PropValue) {
        when (value) {
            is PropValue.Str -> writeString(value.value)
            is PropValue.Num -> out.append(formatNumber(value.value))
            is PropValue.Bool -> out.append(value.value)
            is PropValue.DpVal -> out.append("{\"dp\":").append(formatNumber(value.value.value)).append('}')
            is PropValue.SpVal -> out.append("{\"sp\":").append(formatNumber(value.value.value)).append('}')
            is PropValue.ColorVal -> {
                out.append("{\"color\":")
                writeString(value.value.toHex())
                value.value.name?.let {
                    out.append(",\"name\":")
                    writeString(it)
                }
                out.append('}')
            }
            is PropValue.EnumVal -> {
                out.append("{\"enum\":")
                writeString(value.path)
                out.append('}')
            }
            is PropValue.ListVal -> {
                out.append('[')
                value.values.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    writeProp(item)
                }
                out.append(']')
            }
            PropValue.Null -> out.append("null")
        }
    }
    fun rec(node: UiNode) {
        out.append("{\"kind\":")
        writeString(node.kind)
        out.append(",\"id\":")
        writeString(node.id)
        if (node is UiNode.Text) {
            out.append(",\"text\":")
            writeString(node.text)
        }
        if (node.modifiers.isNotEmpty()) {
            out.append(",\"modifiers\":[")
            node.modifiers.forEachIndexed { index, spec ->
                if (index > 0) out.append(',')
                writeString(spec.render())
            }
            out.append(']')
        }
        val props = node.displayProps()
        if (props.isNotEmpty()) {
            out.append(",\"props\":{")
            props.entries.sortedBy { it.key }.forEachIndexed { index, (key, value) ->
                if (index > 0) out.append(',')
                writeString(key)
                out.append(':')
                writeProp(value)
            }
            out.append('}')
        }
        if (node.children.isNotEmpty()) {
            out.append(",\"children\":[")
            node.children.forEachIndexed { index, child ->
                if (index > 0) out.append(',')
                rec(child)
            }
            out.append(']')
        }
        out.append('}')
    }
    rec(this)
    return out.toString()
}
