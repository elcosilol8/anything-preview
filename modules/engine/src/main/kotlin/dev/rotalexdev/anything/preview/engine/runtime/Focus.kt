package dev.rotalexdev.anything.preview.engine.runtime

/**
 * Focus system (proposal 6): a tree of focusable nodes with spatial
 * traversal, focus request/clear, focus-change notification through
 * snapshot state, and key-event dispatch that bubbles to ancestors.
 */

public enum class FocusDirection { UP, DOWN, LEFT, RIGHT, NEXT, PREVIOUS, ENTER, EXIT }

public enum class FocusState { ACTIVE, ACTIVE_PARENT, CAPTURED, INACTIVE, DISABLED }

public class FocusNode(
    public val id: String,
    public var bounds: Rect = Rect.Zero,
    public var canFocus: Boolean = true,
    public var focusable: Boolean = true,
) {
    public var parent: FocusNode? = null
        internal set

    internal val childList: MutableList<FocusNode> = mutableListOf()
    public val children: List<FocusNode> get() = childList

    private val stateHolder: MutableState<FocusState> = mutableStateOf(FocusState.INACTIVE)
    public val focusState: FocusState get() = stateHolder.value
    public val isFocused: Boolean get() = focusState == FocusState.ACTIVE
    public val hasFocus: Boolean
        get() = isFocused || childList.any { it.hasFocus }

    public var onFocusChanged: ((FocusState) -> Unit)? = null
    public var onKeyEvent: ((KeyEvent) -> Boolean)? = null
    public var onPreviewKeyEvent: ((KeyEvent) -> Boolean)? = null

    public fun addChild(child: FocusNode): FocusNode {
        child.parent = this
        childList += child
        return child
    }

    public fun removeChild(child: FocusNode) {
        childList.remove(child)
        child.parent = null
    }

    internal fun setFocusState(state: FocusState) {
        if (stateHolder.value != state) {
            stateHolder.value = state
            onFocusChanged?.invoke(state)
        }
    }

    internal fun focusableDescendants(): List<FocusNode> {
        val out = mutableListOf<FocusNode>()
        fun visit(node: FocusNode) {
            if (node.focusable && node.canFocus) out += node
            for (child in node.childList) visit(child)
        }
        visit(this)
        return out
    }

    override fun toString(): String = "FocusNode($id, $focusState)"
}

public enum class KeyEventType { KEY_DOWN, KEY_UP }

public data class KeyEvent(
    public val key: String,
    public val type: KeyEventType = KeyEventType.KEY_DOWN,
    public val isCtrlPressed: Boolean = false,
    public val isShiftPressed: Boolean = false,
    public val isAltPressed: Boolean = false,
)

public class FocusManager(public val root: FocusNode = FocusNode("root", focusable = false)) {
    private val focusedHolder: MutableState<FocusNode?> = mutableStateOf(null)
    public val focusedNode: FocusNode? get() = focusedHolder.value

    public fun requestFocus(node: FocusNode): Boolean {
        if (!node.focusable || !node.canFocus) return false
        val previous = focusedHolder.value
        if (previous === node) return true
        previous?.setFocusState(FocusState.INACTIVE)
        updateAncestors(previous, FocusState.INACTIVE)
        focusedHolder.value = node
        node.setFocusState(FocusState.ACTIVE)
        updateAncestors(node, FocusState.ACTIVE_PARENT)
        return true
    }

    public fun clearFocus(force: Boolean = false): Boolean {
        val previous = focusedHolder.value ?: return false
        if (!force && previous.focusState == FocusState.CAPTURED) return false
        previous.setFocusState(FocusState.INACTIVE)
        updateAncestors(previous, FocusState.INACTIVE)
        focusedHolder.value = null
        return true
    }

    private fun updateAncestors(node: FocusNode?, state: FocusState) {
        var current = node?.parent
        while (current != null) {
            if (current.focusState != FocusState.ACTIVE) current.setFocusState(state)
            current = current.parent
        }
    }

    /** Moves focus spatially or sequentially; returns the new node. */
    public fun moveFocus(direction: FocusDirection): FocusNode? {
        val candidates = root.focusableDescendants()
        if (candidates.isEmpty()) return null
        val current = focusedHolder.value
        val next = when (direction) {
            FocusDirection.NEXT, FocusDirection.ENTER -> sequential(candidates, current, 1)
            FocusDirection.PREVIOUS, FocusDirection.EXIT -> sequential(candidates, current, -1)
            else -> spatial(candidates, current, direction) ?: return current
        }
        requestFocus(next)
        return next
    }

    private fun sequential(candidates: List<FocusNode>, current: FocusNode?, step: Int): FocusNode {
        if (current == null) return if (step > 0) candidates.first() else candidates.last()
        val index = candidates.indexOf(current)
        if (index < 0) return candidates.first()
        return candidates[(index + step).mod(candidates.size)]
    }

    private fun spatial(candidates: List<FocusNode>, current: FocusNode?, direction: FocusDirection): FocusNode? {
        if (current == null) return candidates.first()
        val from = current.bounds.center
        return candidates
            .filter { it !== current }
            .filter { isInDirection(from, it.bounds.center, direction) }
            .minByOrNull { distanceScore(from, it.bounds.center, direction) }
    }

    private fun isInDirection(from: Offset, to: Offset, direction: FocusDirection): Boolean = when (direction) {
        FocusDirection.UP -> to.y < from.y
        FocusDirection.DOWN -> to.y > from.y
        FocusDirection.LEFT -> to.x < from.x
        FocusDirection.RIGHT -> to.x > from.x
        else -> false
    }

    private fun distanceScore(from: Offset, to: Offset, direction: FocusDirection): Float {
        val primary = when (direction) {
            FocusDirection.UP, FocusDirection.DOWN -> kotlin.math.abs(to.y - from.y)
            else -> kotlin.math.abs(to.x - from.x)
        }
        val secondary = when (direction) {
            FocusDirection.UP, FocusDirection.DOWN -> kotlin.math.abs(to.x - from.x)
            else -> kotlin.math.abs(to.y - from.y)
        }
        return primary + secondary * SECONDARY_WEIGHT
    }

    /**
     * Dispatches a key event: preview handlers root→focused, then
     * handlers focused→root. Tab/arrow navigation is built in.
     */
    public fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.type == KeyEventType.KEY_DOWN) {
            when (event.key) {
                "Tab" -> {
                    moveFocus(
                        if (event.isShiftPressed) {
                            FocusDirection.PREVIOUS
                        } else {
                            FocusDirection.NEXT
                        },
                    )
                    return true
                }
                "ArrowUp" -> return moveFocus(FocusDirection.UP) != null
                "ArrowDown" -> return moveFocus(FocusDirection.DOWN) != null
                "ArrowLeft" -> return moveFocus(FocusDirection.LEFT) != null
                "ArrowRight" -> return moveFocus(FocusDirection.RIGHT) != null
                "Escape" -> return clearFocus()
            }
        }
        val path = mutableListOf<FocusNode>()
        var node = focusedHolder.value
        while (node != null) {
            path += node
            node = node.parent
        }
        for (ancestor in path.reversed()) {
            if (ancestor.onPreviewKeyEvent?.invoke(event) == true) return true
        }
        for (target in path) {
            if (target.onKeyEvent?.invoke(event) == true) return true
        }
        return false
    }

    private companion object {
        const val SECONDARY_WEIGHT: Float = 4f
    }
}
