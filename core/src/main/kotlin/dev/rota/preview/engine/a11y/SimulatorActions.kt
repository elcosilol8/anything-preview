package dev.rota.preview.engine.a11y

/*
 * Secondary simulator actions as extensions on [InteractionSimulator]:
 * scrolling shortcuts, expand/collapse, keyboard model, live regions and
 * hot-reload tree replacement. Split from the core class so each file
 * stays focused (and under the detekt function-count limit).
 */

public fun InteractionSimulator.scrollForward(id: String): SimResult {
    val node = node(id) ?: return reject(id, "scrollForward", "no node with id '$id'")
    val page = if (node.bounds.height > 0f) node.bounds.height else 100f
    return scrollBy(id, 0f, page)
}

public fun InteractionSimulator.scrollBackward(id: String): SimResult {
    val node = node(id) ?: return reject(id, "scrollBackward", "no node with id '$id'")
    val page = if (node.bounds.height > 0f) node.bounds.height else 100f
    return scrollBy(id, 0f, -page)
}

public fun InteractionSimulator.expand(id: String): SimResult = setExpanded(id, true)

public fun InteractionSimulator.collapse(id: String): SimResult = setExpanded(id, false)

private fun InteractionSimulator.setExpanded(id: String, expanded: Boolean): SimResult {
    val (node, failure) = requireNode(id, if (expanded) "expand" else "collapse")
    if (failure != null) return failure
    checkNotNull(node)
    val needed = if (expanded) SemanticsAction.EXPAND else SemanticsAction.COLLAPSE
    if (needed !in node.actions && node.state.expanded == null) {
        return reject(id, needed.name.lowercase(), "node '$id' is not expandable")
    }
    root = root.updateNode(id) { it.copy(state = it.state.copy(expanded = expanded)) }
    log += SimEvent.ExpandedChanged(nextTick(), id, expanded)
    return SimResult.Ok
}

/** Keyboard model: tab order, activation, slider arrows, editing. */
public fun InteractionSimulator.key(key: Key): SimResult {
    return when (key) {
        Key.TAB, Key.ARROW_DOWN, Key.ARROW_RIGHT -> {
            if (adjustSlider(key)) SimResult.Ok else focusNextOrReject()
        }
        Key.SHIFT_TAB, Key.ARROW_UP, Key.ARROW_LEFT -> {
            if (adjustSlider(key)) SimResult.Ok else focusPreviousOrReject()
        }
        Key.ENTER, Key.SPACE -> activateFocused()
        Key.ESCAPE -> clearFocus()
        Key.HOME -> focusEdge(first = true)
        Key.END -> focusEdge(first = false)
        Key.BACKSPACE -> editFocused(backspace = true)
        Key.DELETE -> editFocused(backspace = false)
    }
}

private fun InteractionSimulator.adjustSlider(key: Key): Boolean {
    val id = focusedId ?: return false
    val node = node(id) ?: return false
    if (node.role != Role.SLIDER) return false
    val step = when (key) {
        Key.ARROW_RIGHT, Key.ARROW_UP -> 0.1f
        Key.ARROW_LEFT, Key.ARROW_DOWN -> -0.1f
        else -> return false
    }
    val current = node.state.progress ?: 0f
    return setProgress(id, current + step).isOk
}

private fun InteractionSimulator.focusNextOrReject(): SimResult =
    if (focusNext() != null) SimResult.Ok else reject(null, "focusNext", "no focusable nodes")

private fun InteractionSimulator.focusPreviousOrReject(): SimResult =
    if (focusPrevious() != null) SimResult.Ok else reject(null, "focusPrevious", "no focusable nodes")

private fun InteractionSimulator.activateFocused(): SimResult {
    val id = focusedId ?: return reject(null, "activate", "nothing is focused")
    val node = node(id) ?: return reject(id, "activate", "focused node vanished")
    if (SemanticsAction.CLICK !in node.actions) {
        return reject(id, "activate", "focused node '$id' is not clickable")
    }
    return click(id)
}

private fun InteractionSimulator.focusEdge(first: Boolean): SimResult {
    val focusable = talkBackOrder().focusOrder()
    if (focusable.isEmpty()) return reject(null, "focusEdge", "no focusable nodes")
    setFocus(if (first) focusable.first().id else focusable.last().id)
    return SimResult.Ok
}

private fun InteractionSimulator.editFocused(backspace: Boolean): SimResult {
    val id = focusedId ?: return reject(null, "edit", "nothing is focused")
    val node = node(id) ?: return reject(id, "edit", "focused node vanished")
    val text = node.text ?: ""
    val newText = if (backspace) text.dropLast(1) else text
    return setText(id, newText)
}

/** Announcements a live region would speak for the current tree. */
public fun InteractionSimulator.liveAnnouncements(): List<String> =
    root.flatten()
        .filter { it.liveRegion != LiveRegion.NONE }
        .mapNotNull { it.accessibleName }

/** Replaces the tree (hot reload) keeping focus when the id survives. */
public fun InteractionSimulator.replaceTree(newRoot: SemanticsNode) {
    root = newRoot
    val focus = focusedId
    if (focus != null && newRoot.findById(focus) == null) {
        focusedId = null
        log += SimEvent.FocusChanged(nextTick(), focus, null)
    }
}
