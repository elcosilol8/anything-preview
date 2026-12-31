package dev.rotalexdev.anything.preview.engine.a11y

import dev.rotalexdev.anything.preview.engine.paint.ArgbColor
import dev.rotalexdev.anything.preview.engine.paint.Rect

/*
 * Semantics tree (proposal 10): the accessibility-facing mirror of the
 * preview IR. Interpreters emit this alongside the display list; TalkBack
 * order, the interaction simulator and the audit all consume it. Modeled
 * on Compose semantics + Android AccessibilityNodeInfo, reduced to what a
 * preview can know deterministically.
 */

public enum class Role {
    BUTTON,
    CHECKBOX,
    RADIO_BUTTON,
    SWITCH,
    SLIDER,
    TEXT_FIELD,
    IMAGE,
    TEXT,
    HEADING,
    LINK,
    TAB,
    LIST,
    LIST_ITEM,
    SCROLL_CONTAINER,
    DIALOG,
    PROGRESS,
    CONTAINER,
    CUSTOM,
}

public enum class SemanticsAction {
    CLICK,
    LONG_CLICK,
    SCROLL_FORWARD,
    SCROLL_BACKWARD,
    SET_TEXT,
    SET_PROGRESS,
    EXPAND,
    COLLAPSE,
    DISMISS,
    COPY,
    PASTE,
    CUT,
    SELECT,
    FOCUS,
    CLEAR_FOCUS,
}

/** Dynamic state of a node; the simulator mutates copies of this. */
public data class NodeState(
    public val enabled: Boolean = true,
    public val focused: Boolean = false,
    public val pressed: Boolean = false,
    public val checked: Boolean? = null,
    public val selected: Boolean = false,
    public val expanded: Boolean? = null,
    public val password: Boolean = false,
    public val readOnly: Boolean = false,
    /** Slider/progress value in `0..1` when applicable. */
    public val progress: Float? = null,
    public val scrollOffsetX: Float = 0f,
    public val scrollOffsetY: Float = 0f,
    public val error: String? = null,
)

public enum class LiveRegion { NONE, POLITE, ASSERTIVE }

public enum class Importance { AUTO, YES, NO, NO_HIDE_DESCENDANTS }

/**
 * One semantics node. [label] is the visible/accessible name,
 * [contentDescription] overrides it for screen readers (Compose rule),
 * [text] is editable/displayed text content.
 */
public data class SemanticsNode(
    public val id: String,
    public val role: Role = Role.CONTAINER,
    public val label: String? = null,
    public val contentDescription: String? = null,
    public val text: String? = null,
    public val bounds: Rect = Rect.EMPTY,
    public val children: List<SemanticsNode> = emptyList(),
    public val actions: Set<SemanticsAction> = emptySet(),
    public val state: NodeState = NodeState(),
    public val mergeDescendants: Boolean = false,
    public val importance: Importance = Importance.AUTO,
    public val traversalIndex: Float? = null,
    public val liveRegion: LiveRegion = LiveRegion.NONE,
    public val heading: Boolean = false,
    public val focusable: Boolean = false,
    /** Scrollable content size (for scroll simulation clamping). */
    public val contentWidth: Float = 0f,
    public val contentHeight: Float = 0f,
    public val foreground: ArgbColor? = null,
    public val background: ArgbColor? = null,
    /** Originating IR node id, for click-to-source mapping. */
    public val sourceNodeId: String? = null,
) {
    init {
        require(id.isNotBlank()) { "SemanticsNode.id must not be blank" }
    }

    /** What a screen reader announces as the name. */
    public val accessibleName: String?
        get() = contentDescription ?: label ?: text

    public val isClickable: Boolean get() = SemanticsAction.CLICK in actions
    public val isEditable: Boolean get() = SemanticsAction.SET_TEXT in actions
    public val isScrollable: Boolean
        get() = SemanticsAction.SCROLL_FORWARD in actions || SemanticsAction.SCROLL_BACKWARD in actions

    /** Important for accessibility after AUTO resolution. */
    public val isImportant: Boolean
        get() = when (importance) {
            Importance.YES -> true
            Importance.NO, Importance.NO_HIDE_DESCENDANTS -> false
            Importance.AUTO ->
                accessibleName != null ||
                    actions.isNotEmpty() ||
                    focusable ||
                    heading ||
                    role != Role.CONTAINER
        }

    public fun flatten(): List<SemanticsNode> {
        val out = mutableListOf<SemanticsNode>()
        fun visit(node: SemanticsNode) {
            out += node
            node.children.forEach(::visit)
        }
        visit(this)
        return out
    }

    public fun findById(id: String): SemanticsNode? = flatten().firstOrNull { it.id == id }

    public fun findByRole(role: Role): List<SemanticsNode> = flatten().filter { it.role == role }

    public fun findByLabel(label: String, ignoreCase: Boolean = true): List<SemanticsNode> =
        flatten().filter { it.accessibleName?.equals(label, ignoreCase) == true }

    public fun nodeCount(): Int = 1 + children.sumOf { it.nodeCount() }

    public fun depth(): Int = 1 + (children.maxOfOrNull { it.depth() } ?: 0)

    /** Returns a copy with the node [id] replaced by [transform] result. */
    public fun updateNode(id: String, transform: (SemanticsNode) -> SemanticsNode): SemanticsNode {
        if (this.id == id) return transform(this)
        return copy(children = children.map { it.updateNode(id, transform) })
    }

    /**
     * The merged tree TalkBack sees: `mergeDescendants` nodes absorb their
     * descendants' names/actions into one stop; `NO_HIDE_DESCENDANTS`
     * subtrees disappear entirely.
     */
    public fun merged(): SemanticsNode? {
        if (importance == Importance.NO_HIDE_DESCENDANTS) return null
        if (mergeDescendants) {
            val descendants = children.flatMap { it.flatten() }
            val names = descendants.mapNotNull { it.accessibleName }.filter { it.isNotBlank() }
            val mergedActions = actions + descendants.flatMap { it.actions }
            val mergedLabel = accessibleName ?: names.joinToString(", ").ifBlank { null }
            return copy(
                label = mergedLabel,
                contentDescription = null,
                actions = mergedActions,
                children = emptyList(),
            )
        }
        return copy(children = children.mapNotNull { it.merged() })
    }
}

/** Builder DSL mirroring how an interpreter would emit semantics. */
public class SemanticsBuilder(private val id: String) {
    public var role: Role = Role.CONTAINER
    public var label: String? = null
    public var contentDescription: String? = null
    public var text: String? = null
    public var bounds: Rect = Rect.EMPTY
    public var mergeDescendants: Boolean = false
    public var heading: Boolean = false
    public var focusable: Boolean = false
    public var traversalIndex: Float? = null
    public var liveRegion: LiveRegion = LiveRegion.NONE
    public var state: NodeState = NodeState()
    private val actions = mutableSetOf<SemanticsAction>()
    private val children = mutableListOf<SemanticsNode>()

    public fun action(action: SemanticsAction) {
        actions += action
    }

    public fun clickable() {
        actions += SemanticsAction.CLICK
        focusable = true
        if (role == Role.CONTAINER) role = Role.BUTTON
    }

    public fun toggleable(checked: Boolean) {
        actions += SemanticsAction.CLICK
        focusable = true
        state = state.copy(checked = checked)
    }

    public fun editable(initialText: String = "") {
        actions += SemanticsAction.SET_TEXT
        actions += SemanticsAction.CLICK
        focusable = true
        role = Role.TEXT_FIELD
        text = initialText
    }

    public fun scrollable() {
        actions += SemanticsAction.SCROLL_FORWARD
        actions += SemanticsAction.SCROLL_BACKWARD
        if (role == Role.CONTAINER) role = Role.SCROLL_CONTAINER
    }

    public fun child(id: String, block: SemanticsBuilder.() -> Unit) {
        children += SemanticsBuilder(id).apply(block).build()
    }

    public fun add(node: SemanticsNode) {
        children += node
    }

    public fun build(): SemanticsNode = SemanticsNode(
        id = id,
        role = role,
        label = label,
        contentDescription = contentDescription,
        text = text,
        bounds = bounds,
        children = children.toList(),
        actions = actions.toSet(),
        state = state,
        mergeDescendants = mergeDescendants,
        traversalIndex = traversalIndex,
        liveRegion = liveRegion,
        heading = heading,
        focusable = focusable,
    )
}

public fun semantics(id: String, block: SemanticsBuilder.() -> Unit): SemanticsNode =
    SemanticsBuilder(id).apply(block).build()

/** Structural problems in a tree (duplicate ids, empty bounds, ...). */
public data class SemanticsProblem(public val nodeId: String, public val message: String)

public fun validateSemantics(root: SemanticsNode): List<SemanticsProblem> {
    val problems = mutableListOf<SemanticsProblem>()
    val seen = mutableSetOf<String>()
    for (node in root.flatten()) {
        if (!seen.add(node.id)) {
            problems += SemanticsProblem(node.id, "duplicate semantics id '${node.id}'")
        }
        if (node.isImportant && node.bounds.isEmpty && node.children.isEmpty()) {
            problems += SemanticsProblem(node.id, "important node has empty bounds")
        }
        if (node.state.progress != null && node.state.progress !in 0f..1f) {
            problems += SemanticsProblem(node.id, "progress outside 0..1: ${node.state.progress}")
        }
        if (node.role == Role.SLIDER && SemanticsAction.SET_PROGRESS !in node.actions) {
            problems += SemanticsProblem(node.id, "slider without SET_PROGRESS action")
        }
        if (node.state.checked != null && !node.isClickable) {
            problems += SemanticsProblem(node.id, "checked state on non-clickable node")
        }
    }
    return problems
}
