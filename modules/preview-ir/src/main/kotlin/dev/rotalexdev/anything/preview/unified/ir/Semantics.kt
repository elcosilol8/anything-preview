package dev.rotalexdev.anything.preview.unified.ir

/** Accessibility role of a node, shared across frontends. */
public enum class Role {
    BUTTON,
    CHECKBOX,
    SWITCH,
    RADIO_BUTTON,
    SLIDER,
    TEXT_FIELD,
    IMAGE,
    HEADING,
    TAB,
    LINK,
    PROGRESS_BAR,
    CONTAINER,
}

/**
 * A dispatchable action on a node: a click handler, a toggle, a text change.
 *
 * [id] is the stable handle a host passes back to
 * `PreviewSession.dispatch(actionId)`; frontends must keep ids unique within
 * one evaluated tree (see [UiNode.actionIds]). [label] is the human-readable
 * name shown by accessibility tooling and preview inspectors.
 */
public data class NodeAction(public val id: String, public val label: String? = null) {
    init {
        require(id.isNotBlank()) { "NodeAction id must not be blank" }
    }
}

/**
 * Accessibility and test identity of a node, factored out of [Props] for the
 * same reason as [Style]: both frontends have the concepts, with different
 * syntax (`contentDescription`/`testTag` vs `android:contentDescription`…).
 *
 * [actions] is the accessibility-exposed view of the node's actions;
 * [UiNode.actions] is the full dispatchable set. Frontends usually set both
 * to the same list; they differ when an action is dispatchable by a host but
 * should not be announced (or vice versa).
 */
public data class Semantics(
    public val role: Role? = null,
    public val label: String? = null,
    public val testTag: String? = null,
    public val stateDescription: String? = null,
    public val heading: Boolean = false,
    public val disabled: Boolean = false,
    public val actions: List<NodeAction> = emptyList(),
) {
    public val isEmpty: Boolean get() = this == EMPTY

    public companion object {
        public val EMPTY: Semantics = Semantics()
    }
}
