package dev.rota.preview.engine.a11y

/*
 * Deterministic interaction simulator: click / long-click / scroll /
 * setText / toggle / focus / keyboard over a semantics tree, with a
 * logical clock and an event log. This is the L3/L5 test surface: a test
 * drives the preview exactly like TalkBack or a keyboard would, without
 * a device, and asserts on state + events.
 */

public enum class Key {
    TAB,
    SHIFT_TAB,
    ENTER,
    SPACE,
    ESCAPE,
    ARROW_UP,
    ARROW_DOWN,
    ARROW_LEFT,
    ARROW_RIGHT,
    HOME,
    END,
    BACKSPACE,
    DELETE,
}

public sealed interface SimEvent {
    public val tick: Long
    public val nodeId: String?

    public data class FocusChanged(
        override val tick: Long,
        public val fromId: String?,
        override val nodeId: String?,
    ) : SimEvent

    public data class Clicked(override val tick: Long, override val nodeId: String) : SimEvent
    public data class LongClicked(override val tick: Long, override val nodeId: String) : SimEvent
    public data class Toggled(
        override val tick: Long,
        override val nodeId: String,
        public val checked: Boolean,
    ) : SimEvent

    public data class TextChanged(
        override val tick: Long,
        override val nodeId: String,
        public val text: String,
    ) : SimEvent

    public data class Scrolled(
        override val tick: Long,
        override val nodeId: String,
        public val offsetX: Float,
        public val offsetY: Float,
    ) : SimEvent

    public data class ProgressChanged(
        override val tick: Long,
        override val nodeId: String,
        public val progress: Float,
    ) : SimEvent

    public data class ExpandedChanged(
        override val tick: Long,
        override val nodeId: String,
        public val expanded: Boolean,
    ) : SimEvent

    public data class Announced(
        override val tick: Long,
        override val nodeId: String?,
        public val message: String,
    ) : SimEvent

    public data class Rejected(
        override val tick: Long,
        override val nodeId: String?,
        public val action: String,
        public val reason: String,
    ) : SimEvent
}

/** Outcome of one simulated action: success, or why it was rejected. */
public sealed interface SimResult {
    public data object Ok : SimResult
    public data class Rejected(public val reason: String) : SimResult

    public val isOk: Boolean get() = this is Ok
}

public class InteractionSimulator(
    initialRoot: SemanticsNode,
    public val rtl: Boolean = false,
) {
    public var root: SemanticsNode = initialRoot
        internal set

    public var focusedId: String? = null
        internal set

    public var pressedId: String? = null
        private set

    private var tick = 0L
    internal val log = mutableListOf<SimEvent>()

    public val events: List<SimEvent> get() = log.toList()
    public val currentTick: Long get() = tick

    public fun node(id: String): SemanticsNode? = root.findById(id)

    public fun talkBackOrder(): TalkBackOrder = TalkBackOrder(root, rtl)

    internal fun nextTick(): Long = ++tick

    internal fun reject(nodeId: String?, action: String, reason: String): SimResult {
        log += SimEvent.Rejected(nextTick(), nodeId, action, reason)
        return SimResult.Rejected(reason)
    }

    internal fun requireNode(id: String, action: String): Pair<SemanticsNode?, SimResult?> {
        val node = node(id)
        if (node == null) return null to reject(id, action, "no node with id '$id'")
        if (!node.state.enabled) return null to reject(id, action, "node '$id' is disabled")
        return node to null
    }

    public fun focus(id: String): SimResult {
        val (node, failure) = requireNode(id, "focus")
        if (failure != null) return failure
        checkNotNull(node)
        if (!node.focusable && node.actions.isEmpty()) {
            return reject(id, "focus", "node '$id' is not focusable")
        }
        setFocus(id)
        return SimResult.Ok
    }

    public fun clearFocus(): SimResult {
        setFocus(null)
        return SimResult.Ok
    }

    internal fun setFocus(id: String?) {
        if (focusedId == id) return
        val from = focusedId
        focusedId?.let { previous ->
            root = root.updateNode(previous) { it.copy(state = it.state.copy(focused = false)) }
        }
        focusedId = id
        id?.let { next ->
            root = root.updateNode(next) { it.copy(state = it.state.copy(focused = true)) }
        }
        log += SimEvent.FocusChanged(nextTick(), from, id)
        id?.let { focused ->
            node(focused)?.let { log += SimEvent.Announced(tick, focused, talkBackOrder().announcement(it)) }
        }
    }

    /** Moves focus along TalkBack order; returns the newly focused node. */
    public fun focusNext(wrap: Boolean = true): SemanticsNode? {
        val order = talkBackOrder()
        val focusable = order.focusOrder()
        if (focusable.isEmpty()) return null
        val index = focusable.indexOfFirst { it.id == focusedId }
        val next = when {
            index < 0 -> focusable.first()
            index + 1 < focusable.size -> focusable[index + 1]
            wrap -> focusable.first()
            else -> return null
        }
        setFocus(next.id)
        return node(next.id)
    }

    public fun focusPrevious(wrap: Boolean = true): SemanticsNode? {
        val focusable = talkBackOrder().focusOrder()
        if (focusable.isEmpty()) return null
        val index = focusable.indexOfFirst { it.id == focusedId }
        val previous = when {
            index < 0 -> focusable.last()
            index > 0 -> focusable[index - 1]
            wrap -> focusable.last()
            else -> return null
        }
        setFocus(previous.id)
        return node(previous.id)
    }

    public fun press(id: String): SimResult {
        val (_, failure) = requireNode(id, "press")
        if (failure != null) return failure
        pressedId = id
        root = root.updateNode(id) { it.copy(state = it.state.copy(pressed = true)) }
        return SimResult.Ok
    }

    public fun release(): SimResult {
        val id = pressedId ?: return SimResult.Ok
        pressedId = null
        root = root.updateNode(id) { it.copy(state = it.state.copy(pressed = false)) }
        return SimResult.Ok
    }

    public fun click(id: String): SimResult {
        val (node, failure) = requireNode(id, "click")
        if (failure != null) return failure
        checkNotNull(node)
        if (SemanticsAction.CLICK !in node.actions) {
            return reject(id, "click", "node '$id' has no CLICK action")
        }
        press(id)
        release()
        if (node.focusable) setFocus(id)
        log += SimEvent.Clicked(nextTick(), id)
        applyClickSideEffects(node)
        return SimResult.Ok
    }

    private fun applyClickSideEffects(node: SemanticsNode) {
        val current = node(node.id) ?: return
        when {
            current.state.checked != null -> {
                val newValue = !current.state.checked
                root = root.updateNode(node.id) { it.copy(state = it.state.copy(checked = newValue)) }
                log += SimEvent.Toggled(nextTick(), node.id, newValue)
            }
            current.state.expanded != null -> {
                val newValue = !current.state.expanded
                root = root.updateNode(node.id) { it.copy(state = it.state.copy(expanded = newValue)) }
                log += SimEvent.ExpandedChanged(nextTick(), node.id, newValue)
            }
            current.role == Role.RADIO_BUTTON || current.role == Role.TAB -> selectExclusive(node.id)
        }
    }

    /** Radio/tab semantics: selecting one deselects its siblings. */
    private fun selectExclusive(id: String) {
        val parent = findParent(root, id) ?: return
        for (sibling in parent.children) {
            val selected = sibling.id == id
            if (sibling.state.selected != selected) {
                root = root.updateNode(sibling.id) { it.copy(state = it.state.copy(selected = selected)) }
            }
        }
    }

    private fun findParent(node: SemanticsNode, childId: String): SemanticsNode? {
        if (node.children.any { it.id == childId }) return node
        for (child in node.children) {
            findParent(child, childId)?.let { return it }
        }
        return null
    }

    public fun longClick(id: String): SimResult {
        val (node, failure) = requireNode(id, "longClick")
        if (failure != null) return failure
        checkNotNull(node)
        if (SemanticsAction.LONG_CLICK !in node.actions) {
            return reject(id, "longClick", "node '$id' has no LONG_CLICK action")
        }
        log += SimEvent.LongClicked(nextTick(), id)
        return SimResult.Ok
    }

    public fun setText(id: String, text: String): SimResult {
        val (node, failure) = requireNode(id, "setText")
        if (failure != null) return failure
        checkNotNull(node)
        if (SemanticsAction.SET_TEXT !in node.actions) {
            return reject(id, "setText", "node '$id' is not editable")
        }
        if (node.state.readOnly) return reject(id, "setText", "node '$id' is read-only")
        root = root.updateNode(id) { it.copy(text = text, label = it.label) }
        log += SimEvent.TextChanged(nextTick(), id, text)
        return SimResult.Ok
    }

    /** Types into the focused editable node, appending to its text. */
    public fun typeText(text: String): SimResult {
        val id = focusedId ?: return reject(null, "typeText", "nothing is focused")
        val node = node(id) ?: return reject(id, "typeText", "focused node vanished")
        return setText(id, (node.text ?: "") + text)
    }

    public fun setProgress(id: String, progress: Float): SimResult {
        val (node, failure) = requireNode(id, "setProgress")
        if (failure != null) return failure
        checkNotNull(node)
        if (SemanticsAction.SET_PROGRESS !in node.actions) {
            return reject(id, "setProgress", "node '$id' has no SET_PROGRESS action")
        }
        val clamped = progress.coerceIn(0f, 1f)
        root = root.updateNode(id) { it.copy(state = it.state.copy(progress = clamped)) }
        log += SimEvent.ProgressChanged(nextTick(), id, clamped)
        return SimResult.Ok
    }

    /** Scrolls by deltas, clamped to the scrollable range. */
    public fun scrollBy(id: String, dx: Float, dy: Float): SimResult {
        val (node, failure) = requireNode(id, "scroll")
        if (failure != null) return failure
        checkNotNull(node)
        if (!node.isScrollable) return reject(id, "scroll", "node '$id' is not scrollable")
        val maxX = maxOf(0f, node.contentWidth - node.bounds.width)
        val maxY = maxOf(0f, node.contentHeight - node.bounds.height)
        val newX = (node.state.scrollOffsetX + dx).coerceIn(0f, maxX)
        val newY = (node.state.scrollOffsetY + dy).coerceIn(0f, maxY)
        root = root.updateNode(id) {
            it.copy(state = it.state.copy(scrollOffsetX = newX, scrollOffsetY = newY))
        }
        log += SimEvent.Scrolled(nextTick(), id, newX, newY)
        return SimResult.Ok
    }
}
