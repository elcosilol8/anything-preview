package dev.rotalexdev.anything.preview.engine.a11y

/*
 * TalkBack traversal model: linear reading order over the merged tree.
 *
 * Order rules (approximation of Android's): explicit traversalIndex wins
 * first (ascending), remaining nodes follow visual reading order: rows
 * grouped by vertical overlap, left-to-right inside a row (mirrored for
 * RTL). Only important nodes with a name or an action are stops.
 */
public class TalkBackOrder(root: SemanticsNode, public val rtl: Boolean = false) {
    /** Stops in traversal order. */
    public val stops: List<SemanticsNode> = computeStops(root)

    private fun computeStops(root: SemanticsNode): List<SemanticsNode> {
        val merged = root.merged() ?: return emptyList()
        val candidates = merged.flatten().filter { node ->
            node.isImportant && (node.accessibleName != null || node.actions.isNotEmpty())
        }
        val indexed = candidates.filter { it.traversalIndex != null }
            .sortedBy { it.traversalIndex }
        val rest = readingOrder(candidates.filter { it.traversalIndex == null })
        return indexed + rest
    }

    private fun readingOrder(nodes: List<SemanticsNode>): List<SemanticsNode> {
        if (nodes.isEmpty()) return emptyList()
        val sorted = nodes.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
        val rows = mutableListOf<MutableList<SemanticsNode>>()
        for (node in sorted) {
            val row = rows.lastOrNull()
            val overlapsRow = row != null &&
                row.any { other ->
                    val overlap = minOf(other.bounds.bottom, node.bounds.bottom) -
                        maxOf(other.bounds.top, node.bounds.top)
                    val minHeight = minOf(other.bounds.height, node.bounds.height)
                    minHeight > 0f && overlap > minHeight * 0.5f
                }
            if (overlapsRow) {
                row += node
            } else {
                rows += mutableListOf(node)
            }
        }
        return rows.flatMap { row ->
            if (rtl) row.sortedByDescending { it.bounds.left } else row.sortedBy { it.bounds.left }
        }
    }

    public fun indexOf(id: String): Int = stops.indexOfFirst { it.id == id }

    /** Next stop after [currentId] (null = before first); wraps if asked. */
    public fun next(currentId: String?, wrap: Boolean = false): SemanticsNode? {
        if (stops.isEmpty()) return null
        if (currentId == null) return stops.first()
        val index = indexOf(currentId)
        if (index < 0) return stops.first()
        return when {
            index + 1 < stops.size -> stops[index + 1]
            wrap -> stops.first()
            else -> null
        }
    }

    public fun previous(currentId: String?, wrap: Boolean = false): SemanticsNode? {
        if (stops.isEmpty()) return null
        if (currentId == null) return stops.last()
        val index = indexOf(currentId)
        if (index < 0) return stops.last()
        return when {
            index > 0 -> stops[index - 1]
            wrap -> stops.last()
            else -> null
        }
    }

    /** Headings in traversal order (TalkBack heading navigation). */
    public fun headings(): List<SemanticsNode> = stops.filter { it.heading || it.role == Role.HEADING }

    /** Focusable stops only (keyboard / switch access order). */
    public fun focusOrder(): List<SemanticsNode> = stops.filter { it.focusable && it.state.enabled }

    /** The announcement TalkBack would speak for [node]. */
    public fun announcement(node: SemanticsNode): String {
        val parts = mutableListOf<String>()
        node.accessibleName?.let { parts += it }
        roleName(node)?.let { parts += it }
        stateDescription(node)?.let { parts += it }
        if (!node.state.enabled) parts += "disabled"
        hint(node)?.let { parts += it }
        return parts.joinToString(", ")
    }

    private fun roleName(node: SemanticsNode): String? = when (node.role) {
        Role.BUTTON -> "button"
        Role.CHECKBOX -> "checkbox"
        Role.RADIO_BUTTON -> "radio button"
        Role.SWITCH -> "switch"
        Role.SLIDER -> "slider"
        Role.TEXT_FIELD -> "edit box"
        Role.IMAGE -> "image"
        Role.HEADING -> "heading"
        Role.LINK -> "link"
        Role.TAB -> "tab"
        Role.DIALOG -> "dialog"
        Role.PROGRESS -> "progress bar"
        Role.TEXT, Role.LIST, Role.LIST_ITEM, Role.SCROLL_CONTAINER,
        Role.CONTAINER, Role.CUSTOM,
        -> if (node.heading) "heading" else null
    }

    private fun stateDescription(node: SemanticsNode): String? {
        val state = node.state
        val parts = mutableListOf<String>()
        when (state.checked) {
            true -> parts += if (node.role == Role.SWITCH) "on" else "checked"
            false -> parts += if (node.role == Role.SWITCH) "off" else "not checked"
            null -> Unit
        }
        if (state.selected) parts += "selected"
        when (state.expanded) {
            true -> parts += "expanded"
            false -> parts += "collapsed"
            null -> Unit
        }
        state.progress?.let { parts += "${(it * 100).toInt()} percent" }
        if (state.password && node.text != null) parts += "password, ${node.text.length} characters"
        state.error?.let { parts += "error: $it" }
        return parts.joinToString(", ").ifBlank { null }
    }

    private fun hint(node: SemanticsNode): String? = when {
        !node.state.enabled -> null
        SemanticsAction.CLICK in node.actions && node.role == Role.TEXT_FIELD ->
            "double tap to edit"
        SemanticsAction.CLICK in node.actions -> "double tap to activate"
        SemanticsAction.SCROLL_FORWARD in node.actions -> "swipe with two fingers to scroll"
        else -> null
    }

    /** Full spoken script of the screen, one stop per line. */
    public fun script(): String = stops.joinToString("\n") { announcement(it) }
}
