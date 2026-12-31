package dev.rota.preview.engine.hotreload

/*
 * IR diff + dirty-subtree invalidation for hot reload.
 *
 * Identity is the node id (interpreters assign stable ids from source
 * position / composition path). The diff classifies added / removed /
 * prop-changed / kind-changed / moved nodes; invalidation then computes
 * the minimal set of subtrees to re-render: a changed node dirties itself,
 * ancestors are layout-dirty only, siblings stay clean. That distinction
 * is what makes hot reload cheaper than a full re-render.
 */

public sealed interface IrChange {
    public val nodeId: String

    public data class Added(override val nodeId: String, public val kind: String) : IrChange
    public data class Removed(override val nodeId: String, public val kind: String) : IrChange

    public data class PropsChanged(
        override val nodeId: String,
        public val changedProps: Map<String, Pair<String?, String?>>,
    ) : IrChange

    public data class KindChanged(
        override val nodeId: String,
        public val before: String,
        public val after: String,
    ) : IrChange

    public data class Moved(
        override val nodeId: String,
        public val fromParent: String?,
        public val toParent: String?,
        public val fromIndex: Int,
        public val toIndex: Int,
    ) : IrChange

    public data class BoundsChanged(override val nodeId: String) : IrChange
}

public data class IrDiff(
    public val changes: List<IrChange>,
    public val beforeCount: Int,
    public val afterCount: Int,
) {
    public val isEmpty: Boolean get() = changes.isEmpty()
    public val added: List<IrChange.Added> get() = changes.filterIsInstance<IrChange.Added>()
    public val removed: List<IrChange.Removed> get() = changes.filterIsInstance<IrChange.Removed>()
    public val propsChanged: List<IrChange.PropsChanged>
        get() = changes.filterIsInstance<IrChange.PropsChanged>()

    /** Fraction of the new tree touched by the edit, `0..1`. */
    public val touchedFraction: Float
        get() = if (afterCount == 0) 0f else changes.size.toFloat() / afterCount

    public fun summary(): String {
        if (isEmpty) return "no changes ($afterCount nodes)"
        return "added=${added.size} removed=${removed.size} " +
            "props=${propsChanged.size} total=${changes.size} nodes=$beforeCount->$afterCount"
    }
}

private data class NodeLocation(val parentId: String?, val index: Int, val node: IrNode)

private fun indexTree(root: IrNode): Map<String, NodeLocation> {
    val map = LinkedHashMap<String, NodeLocation>()
    fun visit(node: IrNode, parentId: String?, index: Int) {
        map[node.id] = NodeLocation(parentId, index, node)
        node.children.forEachIndexed { childIndex, child -> visit(child, node.id, childIndex) }
    }
    visit(root, null, 0)
    return map
}

public fun diffIr(before: IrNode, after: IrNode): IrDiff {
    val beforeIndex = indexTree(before)
    val afterIndex = indexTree(after)
    val changes = mutableListOf<IrChange>()
    for ((id, location) in afterIndex) {
        val old = beforeIndex[id]
        if (old == null) {
            changes += IrChange.Added(id, location.node.kind)
            continue
        }
        if (old.node.kind != location.node.kind) {
            changes += IrChange.KindChanged(id, old.node.kind, location.node.kind)
        }
        val propDiff = diffProps(old.node.props, location.node.props)
        if (propDiff.isNotEmpty()) changes += IrChange.PropsChanged(id, propDiff)
        if (old.parentId != location.parentId || old.index != location.index) {
            changes += IrChange.Moved(id, old.parentId, location.parentId, old.index, location.index)
        }
        if (old.node.bounds != location.node.bounds &&
            old.node.props == location.node.props &&
            old.node.kind == location.node.kind
        ) {
            changes += IrChange.BoundsChanged(id)
        }
    }
    for ((id, location) in beforeIndex) {
        if (id !in afterIndex) changes += IrChange.Removed(id, location.node.kind)
    }
    return IrDiff(changes, before.nodeCount(), after.nodeCount())
}

private fun diffProps(
    before: Map<String, String>,
    after: Map<String, String>,
): Map<String, Pair<String?, String?>> {
    val keys = before.keys + after.keys
    val diff = mutableMapOf<String, Pair<String?, String?>>()
    for (key in keys) {
        if (before[key] != after[key]) diff[key] = before[key] to after[key]
    }
    return diff
}

/**
 * Invalidation plan: which subtrees re-render, which only re-layout.
 * [dirtySubtrees] are maximal changed roots (no ancestor also dirty);
 * [layoutOnly] ancestors need bounds recomputation but keep paint cache.
 */
public data class InvalidationPlan(
    public val dirtySubtrees: Set<String>,
    public val layoutOnly: Set<String>,
    public val removed: Set<String>,
    public val fullReload: Boolean,
) {
    public val isNoOp: Boolean get() = dirtySubtrees.isEmpty() && removed.isEmpty() && !fullReload

    public fun summary(): String =
        "dirty=${dirtySubtrees.size} layoutOnly=${layoutOnly.size} " +
            "removed=${removed.size} fullReload=$fullReload"
}

public fun planInvalidation(before: IrNode, after: IrNode, diff: IrDiff = diffIr(before, after)): InvalidationPlan {
    if (before.id != after.id || before.kind != after.kind) {
        return InvalidationPlan(setOf(after.id), emptySet(), emptySet(), fullReload = true)
    }
    val changedIds = diff.changes
        .filter { it !is IrChange.Removed && it !is IrChange.BoundsChanged }
        .map { it.nodeId }
        .toSet()
    val removedIds = diff.removed.map { it.nodeId }.toSet()
    // A changed node whose ancestor also changed is covered by the ancestor.
    val dirty = changedIds.filter { id ->
        val path = after.pathTo(id).orEmpty()
        path.dropLast(1).none { it in changedIds }
    }.toSet()
    val layoutOnly = mutableSetOf<String>()
    for (id in dirty + removedIds) {
        val path = after.pathTo(id) ?: before.pathTo(id).orEmpty()
        for (ancestor in path.dropLast(1)) {
            if (ancestor !in dirty) layoutOnly += ancestor
        }
    }
    // Bounds-only changes dirty layout of the node itself, not paint.
    for (change in diff.changes.filterIsInstance<IrChange.BoundsChanged>()) {
        if (change.nodeId !in dirty) layoutOnly += change.nodeId
    }
    return InvalidationPlan(dirty, layoutOnly, removedIds, fullReload = false)
}

/**
 * Applies [diff] conceptually: returns the subtrees of [after] that must
 * be re-rendered, so a renderer can splice them into the previous frame.
 */
public fun dirtySubtreeRoots(after: IrNode, plan: InvalidationPlan): List<IrNode> =
    plan.dirtySubtrees.mapNotNull { after.findById(it) }

/**
 * Incremental session: keeps the current tree, accepts edited trees,
 * returns the invalidation plan each time and tracks reload statistics.
 */
public class HotReloadSession(initial: IrNode) {
    public var current: IrNode = initial
        private set

    public var reloadCount: Int = 0
        private set

    public var fullReloadCount: Int = 0
        private set

    public var totalDirtyNodes: Long = 0
        private set

    public data class ReloadResult(
        public val diff: IrDiff,
        public val plan: InvalidationPlan,
        public val tree: IrNode,
    )

    public fun reload(edited: IrNode): ReloadResult {
        val diff = diffIr(current, edited)
        val plan = planInvalidation(current, edited, diff)
        reloadCount++
        if (plan.fullReload) fullReloadCount++
        totalDirtyNodes += plan.dirtySubtrees.sumOf { id ->
            edited.findById(id)?.nodeCount() ?: 0
        }
        current = edited
        return ReloadResult(diff, plan, edited)
    }

    /** Average dirty nodes per reload; the hot-reload efficiency metric. */
    public fun averageDirtyNodes(): Float =
        if (reloadCount == 0) 0f else totalDirtyNodes.toFloat() / reloadCount
}
