package dev.rotalexdev.anything.preview.xml

/**
 * Text and JSON dumps of the IR and of placed trees.
 *
 * These exist for snapshot tests and debugging: the output is stable
 * (sorted attributes, fixed number formatting) so a diff means the layout
 * actually changed.
 */

public fun UiNode.dump(): String {
    val out = StringBuilder()
    dumpInto(out, depth = 0)
    return out.toString().trimEnd()
}

private fun UiNode.dumpInto(out: StringBuilder, depth: Int) {
    out.append("  ".repeat(depth)).append(debugName)
    id?.let { out.append(" id=").append(it) }
    out.append(" w=").append(dimensionLabel(layoutParams.width))
    out.append(" h=").append(dimensionLabel(layoutParams.height))
    if (layoutParams.weight != 0f) out.append(" weight=").append(layoutParams.weight.fmt())
    if (common.visibility != Visibility.VISIBLE) {
        out.append(" visibility=").append(common.visibility.name.lowercase())
    }
    (common.background as? Background.Color)?.let {
        out.append(" bg=").append(it.color.toHexString())
    }
    (common.background as? Background.Drawable)?.let { out.append(" bg=@drawable/").append(it.name) }
    when (this) {
        is LinearNode -> out.append(" orientation=").append(orientation.name.lowercase())
        is TextNode -> out.append(" text=\"").append(text.escapeForDump()).append('"')
        is ButtonNode -> out.append(" text=\"").append(text.escapeForDump()).append('"')
        is EditTextNode -> hint?.let { out.append(" hint=\"").append(it.escapeForDump()).append('"') }
        is CompoundNode -> out.append(" text=\"").append(text.escapeForDump())
            .append("\" checked=").append(checked)
        is ImageNode -> source?.let { out.append(" src=@drawable/").append(it) }
        is ProgressNode -> out.append(" progress=").append(progress).append('/').append(max)
        is UnknownNode -> out.append(" (unmodeled)")
        is CardNode -> out.append(" corner=").append(card.cornerRadiusDp.fmt()).append("dp")
            .append(if (card.checked) " checked=true" else "")
        is RecyclerNode -> {
            layoutManager?.let { out.append(" manager=").append(it) }
            if (spanCount > 1) out.append(" span=").append(spanCount)
            itemLayout?.let { out.append(" item=@layout/").append(it) }
            out.append(" (placeholder)")
        }
        is ChipNode -> out.append(" text=\"").append(text.escapeForDump())
            .append("\" checked=").append(checked)
        is ChipGroupNode -> if (singleSelection) out.append(" singleSelection=true")
        is ToolbarNode -> title?.let { out.append(" title=\"").append(it.escapeForDump()).append('"') }
        is BottomNavigationNode -> {
            menu?.let { out.append(" menu=@menu/").append(it) }
            out.append(" (placeholder)")
        }
        is NavigationViewNode -> {
            menu?.let { out.append(" menu=@menu/").append(it) }
            headerLayout?.let { out.append(" header=@layout/").append(it) }
            out.append(" (placeholder)")
        }
        is TabLayoutNode -> out.append(" mode=").append(tabMode)
        is ViewPagerNode -> out.append(" (placeholder)")
        is RadioGroupNode -> checkedButtonId?.let { out.append(" checkedButton=").append(it) }
        is SeekBarNode -> out.append(" progress=").append(progress).append('/').append(max)
        is RatingBarNode -> out.append(" rating=").append(rating.fmt()).append('/').append(numStars)
        is SpinnerNode -> selectedEntry?.let {
            out.append(" selected=\"").append(it.escapeForDump()).append('"')
        }
        is TextInputLayoutNode -> hint?.let {
            out.append(" hint=\"").append(it.escapeForDump()).append('"')
        }
        is FabNode -> if (text.isNotEmpty()) {
            out.append(" text=\"").append(text.escapeForDump()).append('"')
        } else {
            icon?.let { out.append(" icon=@drawable/").append(it) }
        }
        is GridLayoutNode -> out.append(" columns=").append(columnCount)
        is TableLayoutNode -> if (stretchColumns.isNotEmpty()) {
            out.append(" stretch=").append(stretchColumns.joinToString(","))
        }
        is DividerNode -> out.append(" thickness=").append(thicknessDp.fmt()).append("dp")
        is ConstraintHelperNode -> {
            if (referencedIds.isNotEmpty()) {
                out.append(" refs=").append(referencedIds.joinToString(","))
            }
            guide.percent?.let { out.append(" percent=").append(it.fmt()) }
            guide.beginDp?.let { out.append(" begin=").append(it.fmt()).append("dp") }
        }
        is ViewStubNode -> inflatedLayout?.let { out.append(" layout=@layout/").append(it) }
        is RelativeNode -> Unit
        is DrawerNode -> openDrawer?.let { out.append(" openDrawer=").append(it) }
        is CoordinatorNode -> Unit
        is CollapsingToolbarNode -> title?.let {
            out.append(" title=\"").append(it.escapeForDump()).append('"')
        }
        is SearchViewNode -> {
            queryHint?.let { out.append(" queryHint=\"").append(it.escapeForDump()).append('"') }
            if (query.isNotEmpty()) out.append(" query=\"").append(query.escapeForDump()).append('"')
            if (isIconified) out.append(" iconified=true")
        }
        is WebViewNode -> {
            url?.let { out.append(" url=").append(it) }
            out.append(" (placeholder)")
        }
        is VideoViewNode -> {
            source?.let { out.append(" src=").append(it) }
            out.append(" (placeholder)")
        }
        is DatePickerNode -> {
            out.append(" mode=").append(mode.name.lowercase())
            date?.let { out.append(" date=").append(it.toIsoString()) }
        }
        is TimePickerNode -> {
            out.append(" mode=").append(mode.name.lowercase())
            timeLabel()?.let { out.append(" time=").append(it) }
        }
        is CalendarViewNode -> date?.let { out.append(" date=").append(it.toIsoString()) }
        is NumberPickerNode -> out.append(" value=").append(value)
            .append(" range=").append(minValue).append("..").append(maxValue)
            .append(if (wrapSelectorWheel) " wrap=true" else "")
        else -> Unit
    }
    layoutParams.relative?.let { rules ->
        val declared = rules.targets()
        if (declared.isNotEmpty()) out.append(" rules->").append(declared.joinToString(","))
    }
    layoutParams.coordinator?.let { params ->
        params.anchorId?.let { out.append(" anchor=@id/").append(it) }
        params.behavior?.let { out.append(" behavior=").append(it.substringAfterLast('.')) }
        params.collapseMode?.let { out.append(" collapseMode=").append(it) }
    }
    out.append('\n')
    for (child in children) child.dumpInto(out, depth + 1)
}

private fun dimensionLabel(dimension: Dimension): String = when (dimension) {
    is Dimension.Dp -> "${dimension.value.fmt()}dp"
    is Dimension.Sp -> "${dimension.value.fmt()}sp"
    is Dimension.Px -> "${dimension.value.fmt()}px"
    is Dimension.Percent -> "${(dimension.fraction * 100).fmt()}%"
    Dimension.MatchParent -> "match_parent"
    Dimension.WrapContent -> "wrap_content"
}

private fun String.escapeForDump(): String = replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")

public fun PlacedNode.dump(): String {
    val out = StringBuilder()
    dumpInto(out, depth = 0)
    return out.toString().trimEnd()
}

private fun PlacedNode.dumpInto(out: StringBuilder, depth: Int) {
    out.append("  ".repeat(depth)).append(node.debugName)
    node.id?.let { out.append(" id=").append(it) }
    out.append(' ').append(rect.toString()).append('\n')
    for (child in children) child.dumpInto(out, depth + 1)
}

/** Minimal JSON serialization of a placed tree (no external dependencies). */
public fun PlacedNode.toJson(): String {
    val out = StringBuilder()
    writeJson(out)
    return out.toString()
}

private fun PlacedNode.writeJson(out: StringBuilder) {
    out.append('{')
    out.append("\"tag\":").append(jsonString(node.debugName))
    node.id?.let { out.append(",\"id\":").append(jsonString(it)) }
    out.append(",\"x\":").append(rect.left.fmt())
    out.append(",\"y\":").append(rect.top.fmt())
    out.append(",\"width\":").append(rect.width.fmt())
    out.append(",\"height\":").append(rect.height.fmt())
    when (val n = node) {
        is TextNode -> out.append(",\"text\":").append(jsonString(n.text))
        is ButtonNode -> out.append(",\"text\":").append(jsonString(n.text))
        is CompoundNode -> out.append(",\"text\":").append(jsonString(n.text))
            .append(",\"checked\":").append(n.checked)
        is ImageNode -> n.source?.let { out.append(",\"src\":").append(jsonString(it)) }
        is ChipNode -> out.append(",\"text\":").append(jsonString(n.text))
            .append(",\"checked\":").append(n.checked)
        is ToolbarNode -> n.title?.let { out.append(",\"title\":").append(jsonString(it)) }
        is RecyclerNode -> n.itemLayout?.let {
            out.append(",\"itemLayout\":").append(jsonString(it))
        }
        is SpinnerNode -> n.selectedEntry?.let {
            out.append(",\"selected\":").append(jsonString(it))
        }
        is SeekBarNode -> out.append(",\"progress\":").append(n.progress)
            .append(",\"max\":").append(n.max)
        is RatingBarNode -> out.append(",\"rating\":").append(n.rating.fmt())
        is SearchViewNode -> n.queryHint?.let {
            out.append(",\"queryHint\":").append(jsonString(it))
        }
        is WebViewNode -> n.url?.let { out.append(",\"url\":").append(jsonString(it)) }
        is VideoViewNode -> n.source?.let { out.append(",\"src\":").append(jsonString(it)) }
        is DatePickerNode -> n.date?.let {
            out.append(",\"date\":").append(jsonString(it.toIsoString()))
        }
        is CalendarViewNode -> n.date?.let {
            out.append(",\"date\":").append(jsonString(it.toIsoString()))
        }
        is TimePickerNode -> n.timeLabel()?.let {
            out.append(",\"time\":").append(jsonString(it))
        }
        is NumberPickerNode -> out.append(",\"value\":").append(n.value)
            .append(",\"minValue\":").append(n.minValue)
            .append(",\"maxValue\":").append(n.maxValue)
        else -> Unit
    }
    if (children.isNotEmpty()) {
        out.append(",\"children\":[")
        children.forEachIndexed { index, child ->
            if (index > 0) out.append(',')
            child.writeJson(out)
        }
        out.append(']')
    }
    out.append('}')
}

private fun jsonString(value: String): String = buildString {
    append('"')
    for (c in value) {
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
        }
    }
    append('"')
}
