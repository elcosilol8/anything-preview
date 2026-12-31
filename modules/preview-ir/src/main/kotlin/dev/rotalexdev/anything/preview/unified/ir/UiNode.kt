package dev.rotalexdev.anything.preview.unified.ir

/**
 * One node of the unified IR tree: the single replacement for the sealed
 * `xml.UiNode` (49 widget classes) and `compose.UiNode` (kind + modifiers).
 *
 * The node is open by design — [kind] is a [NodeKind], not a class — so a
 * new component in either frontend is data, not a new type that every
 * `when` in layout/render/coverage must learn. Kind-specific attributes go
 * in [props]; the concepts both frontends share are factored into [style]
 * and [semantics]; [actions] are the dispatchable handles a host can invoke
 * through a preview session; [span] traces the node back to source.
 * [bounds] is null in a freshly evaluated tree; a layout pass annotates it
 * (via [transform] + `copy`) when it has measured the tree, so rendering
 * and inspectors read geometry from the same tree they render.
 *
 * Nodes are immutable by convention: [children] and [actions] must be
 * treated as read-only lists (the DSL builders copy on construction).
 * Rewrites produce new trees, see [transform].
 */
public data class UiNode(
    public val kind: NodeKind,
    public val id: String? = null,
    public val props: Props = Props.EMPTY,
    public val style: Style = Style.EMPTY,
    public val semantics: Semantics = Semantics.EMPTY,
    public val children: List<UiNode> = emptyList(),
    public val span: SourceSpan? = null,
    public val actions: List<NodeAction> = emptyList(),
    public val bounds: Bounds? = null,
) {
    /** Total number of nodes in this subtree, including this node. */
    public val nodeCount: Int get() = 1 + children.sumOf { it.nodeCount }

    /** Longest root-to-leaf path length; a leaf has depth 1. */
    public val depth: Int get() = 1 + (children.maxOfOrNull { it.depth } ?: 0)

    public val isLeaf: Boolean get() = children.isEmpty()

    /** Pre-order traversal of this subtree, starting with this node. */
    public fun walk(): Sequence<UiNode> = sequence {
        yield(this@UiNode)
        for (child in children) yieldAll(child.walk())
    }

    /** Every node in this subtree with the given [kind], in document order. */
    public fun findAll(kind: NodeKind): List<UiNode> = walk().filter { it.kind == kind }.toList()

    /** First node in this subtree matching [predicate], in document order. */
    public fun findFirst(predicate: (UiNode) -> Boolean): UiNode? = walk().firstOrNull(predicate)

    /** First node with the given [id], in document order. */
    public fun findById(id: String): UiNode? = findFirst { it.id == id }

    /** First node with the given semantics test tag, in document order. */
    public fun findByTestTag(testTag: String): UiNode? = findFirst { it.semantics.testTag == testTag }

    /**
     * Ids of every dispatchable action in this subtree, in document order,
     * duplicates removed. This is what `PreviewMeta.actionIds` reports.
     */
    public fun actionIds(): List<String> = walk().flatMap { it.actions }.map { it.id }.distinct().toList()

    /** A copy with [transform] applied bottom-up to every node in the subtree. */
    public fun transform(transform: (UiNode) -> UiNode): UiNode {
        val mappedChildren = children.map { it.transform(transform) }
        val rebuilt = if (mappedChildren == children) this else copy(children = mappedChildren)
        return transform(rebuilt)
    }

    /** A copy with [child] appended. */
    public fun withChild(child: UiNode): UiNode = copy(children = children + child)

    /** A copy with the given [props] merged over the current ones. */
    public fun withProps(props: Props): UiNode = copy(props = this.props.mergedWith(props))
}
