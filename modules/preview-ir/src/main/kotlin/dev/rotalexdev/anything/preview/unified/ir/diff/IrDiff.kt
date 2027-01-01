package dev.rotalexdev.anything.preview.unified.ir.diff

import dev.rotalexdev.anything.preview.unified.ir.UiNode

/**
 * Structural IR diff (9A): old tree -> new tree as an applicable patch,
 * a flat op list for reporting, and the dirty sets the incremental
 * renderer consumes.
 *
 * Matching, per sibling list (see [NodeIdentity]):
 * 1. Declared identities (id, then testTag) match across positions —
 *    this is what detects moves and keeps a reordered keyed list cheap.
 * 2. Hash-identical subtrees match wherever they landed (Keep).
 * 3. Remaining children match by an LCS over node kinds, preserving
 *    order — inserting a sibling at the head matches the shifted tail
 *    instead of rewriting every following node.
 * 4. Leftovers are removals (old) and insertions (new).
 *
 * A matched pair with equal [SubtreeHash] is [NodePatch.Keep]: the whole
 * subtree is clean and neither layout nor paint may touch it. A matched
 * pair whose kind changed is [NodePatch.Replace]. Anything else is
 * [NodePatch.Update] with per-child entries in new order, so
 * [NodePatch.applyTo] reconstructs the new tree exactly, modulo
 * span/bounds (excluded from the render hash on purpose).
 *
 * Dirty classification:
 * - [DirtyKind.LAYOUT]: size/position of the node or its descendants may
 *   change; ancestors are layout-dirty too (their size may change), but
 *   clean sibling subtrees stay clean for the measure cache.
 * - [DirtyKind.PAINT]: only pixels change (color, alpha, border...).
 * - [DirtyKind.SEMANTICS]: only semantics/actions changed; no re-render,
 *   but inspectors/accessibility must refresh.
 */

/** Why a node is dirty; ordered by cost. */
public enum class DirtyKind { SEMANTICS, PAINT, LAYOUT }

public sealed interface NodePatch {
    /** Subtree unchanged (hash-equal): reuse layout and paint as-is. */
    public data class Keep(public val nodeCount: Int) : NodePatch

    /** Whole subtree swapped (kind change or root mismatch). */
    public data class Replace(public val newNode: UiNode) : NodePatch

    /**
     * Same node, edited header and/or children. [newHeader] is the new
     * node with its children stripped; [children] rebuilds them.
     */
    public class Update(
        public val newHeader: UiNode,
        public val headerChanges: HeaderChanges,
        public val children: List<ChildPatch>,
    ) : NodePatch

    /** Rebuilds the new subtree from the old one. See file doc for span/bounds. */
    public fun applyTo(old: UiNode): UiNode = when (this) {
        is Keep -> old
        is Replace -> newNode
        is Update -> newHeader.copy(
            children = children.map { entry ->
                when (entry) {
                    is ChildPatch.Matched -> entry.patch.applyTo(old.children[entry.oldIndex])
                    is ChildPatch.Inserted -> entry.newNode
                }
            },
        )
    }
}

public sealed interface ChildPatch {
    /** Child existed before at [oldIndex]; [moved] when relative order changed. */
    public class Matched(
        public val oldIndex: Int,
        public val moved: Boolean,
        public val patch: NodePatch,
    ) : ChildPatch

    /** Child is new; [newNode] is inserted whole. */
    public class Inserted(public val newNode: UiNode) : ChildPatch
}

/** Which header fields changed, and whether layout is affected. */
public class HeaderChanges(
    public val idChanged: Boolean,
    public val changedPropKeys: Set<String>,
    public val addedPropKeys: Set<String>,
    public val removedPropKeys: Set<String>,
    public val styleChanged: Boolean,
    public val layoutStyleChanged: Boolean,
    public val paintStyleChanged: Boolean,
    public val semanticsChanged: Boolean,
    public val actionsChanged: Boolean,
) {
    public val isEmpty: Boolean
        get() = !idChanged && changedPropKeys.isEmpty() && addedPropKeys.isEmpty() &&
            removedPropKeys.isEmpty() && !styleChanged && !semanticsChanged && !actionsChanged

    /** Coarsest dirty kind this header edit alone implies, null when empty. */
    public val dirtyKind: DirtyKind?
        get() = when {
            layoutStyleChanged || (changedPropKeys + addedPropKeys + removedPropKeys).any { it in LAYOUT_PROP_KEYS } ->
                DirtyKind.LAYOUT
            paintStyleChanged || idChanged ||
                (changedPropKeys + addedPropKeys + removedPropKeys).isNotEmpty() -> DirtyKind.PAINT
            semanticsChanged || actionsChanged -> DirtyKind.SEMANTICS
            else -> null
        }

    public companion object {
        /**
         * Props the render vocabulary reads for sizing/arrangement
         * (see preview-render NodeProps). Unknown props default to
         * PAINT: a custom painter may read them, layout strategies in
         * the registry are the only layout readers and they use these.
         */
        public val LAYOUT_PROP_KEYS: Set<String> = setOf(
            "text", "label", "title", "hint", "placeholder", "value",
            "fontSize", "bold", "italic", "maxLines", "ellipsis", "textAlign",
            "layout", "gap", "spacing", "arrangement", "alignment", "wrap",
            "columns", "columnSpan", "rowSpan", "alignSelf",
            "width", "height", "weight", "visibility", "bounds",
            "checked", "progress", "selected", "orientation", "type",
        )
    }
}

/** One flat, reportable edit. Paths are in the new tree, except [Removed]. */
public sealed interface DiffOp {
    public val path: NodePath

    public data class Inserted(override val path: NodePath, public val nodeCount: Int) : DiffOp
    public data class Removed(override val path: NodePath, public val nodeCount: Int) : DiffOp
    public data class Replaced(override val path: NodePath, public val nodeCount: Int) : DiffOp
    public data class Updated(
        override val path: NodePath,
        public val changes: HeaderChanges,
    ) : DiffOp

    public data class Moved(
        public val fromPath: NodePath,
        override val path: NodePath,
    ) : DiffOp
}

/** Dirty paths by kind, with ancestor propagation for layout already applied. */
public class DirtySet(
    public val layout: Set<NodePath>,
    public val paint: Set<NodePath>,
    public val semantics: Set<NodePath>,
) {
    public val isEmpty: Boolean get() = layout.isEmpty() && paint.isEmpty() && semantics.isEmpty()

    /** Highest layout-dirty paths: re-measure roots (descendants implied). */
    public val layoutRoots: Set<NodePath> get() = minimal(layout)

    /** Highest paint-dirty paths not already covered by a layout root. */
    public val paintRoots: Set<NodePath> get() =
        minimal(paint.filter { path -> layoutRoots.none { it.isAncestorOrSelfOf(path) } }.toSet())

    public fun kindAt(path: NodePath): DirtyKind? = when {
        path in layout -> DirtyKind.LAYOUT
        path in paint -> DirtyKind.PAINT
        path in semantics -> DirtyKind.SEMANTICS
        else -> null
    }

    private fun minimal(paths: Set<NodePath>): Set<NodePath> =
        paths.filter { path -> paths.none { other -> other != path && other.isAncestorOf(path) } }.toSet()

    public companion object {
        public val EMPTY: DirtySet = DirtySet(emptySet(), emptySet(), emptySet())
    }
}

public class IrDiffResult(
    public val patch: NodePatch,
    public val ops: List<DiffOp>,
    public val dirty: DirtySet,
    /** Declared identity keys that collided among siblings, old and new. */
    public val duplicateIdentities: List<String>,
    public val oldNodeCount: Int,
    public val newNodeCount: Int,
    /** Nodes inside Keep subtrees: proven untouched by this edit. */
    public val unchangedNodeCount: Int,
) {
    public val isEmpty: Boolean get() = patch is NodePatch.Keep
    public val insertedCount: Int get() = ops.count { it is DiffOp.Inserted }
    public val removedCount: Int get() = ops.count { it is DiffOp.Removed }
    public val updatedCount: Int get() = ops.count { it is DiffOp.Updated }
    public val movedCount: Int get() = ops.count { it is DiffOp.Moved }
    public val replacedCount: Int get() = ops.count { it is DiffOp.Replaced }

    /** Fraction of the new tree proven unchanged, 0.0..1.0. */
    public val unchangedFraction: Double
        get() = if (newNodeCount == 0) 1.0 else unchangedNodeCount.toDouble() / newNodeCount

    public fun summary(): String =
        "diff old=$oldNodeCount new=$newNodeCount keep=$unchangedNodeCount " +
            "ins=$insertedCount rem=$removedCount upd=$updatedCount mov=$movedCount rep=$replacedCount " +
            "dirty(layout=${dirty.layout.size},paint=${dirty.paint.size},sem=${dirty.semantics.size})"
}

/**
 * Computes [IrDiffResult]s. One differ per session: it owns the
 * [SubtreeHasher] memo, so shared subtrees across evaluations hash once.
 */
public class IrDiffer(public val hasher: SubtreeHasher = SubtreeHasher()) {
    public fun diff(old: UiNode, new: UiNode): IrDiffResult {
        val context = DiffContext(hasher)
        val patch = context.diffNode(old, new, NodePath.ROOT, NodePath.ROOT)
        return IrDiffResult(
            patch = patch,
            ops = context.ops,
            dirty = context.buildDirtySet(),
            duplicateIdentities = context.duplicates.distinct(),
            oldNodeCount = old.nodeCount,
            newNodeCount = new.nodeCount,
            unchangedNodeCount = context.unchangedNodeCount,
        )
    }
}

/** One-shot diff without a shared hasher. */
public fun diffIr(old: UiNode, new: UiNode): IrDiffResult = IrDiffer().diff(old, new)

private class DiffContext(private val hasher: SubtreeHasher) {
    val ops = mutableListOf<DiffOp>()
    val duplicates = mutableListOf<String>()
    var unchangedNodeCount = 0
        private set

    private val layoutDirty = LinkedHashSet<NodePath>()
    private val paintDirty = LinkedHashSet<NodePath>()
    private val semanticsDirty = LinkedHashSet<NodePath>()

    fun buildDirtySet(): DirtySet {
        // Layout dirtiness propagates to ancestors: a child's size change
        // can resize every container above it. Paint/semantics do not.
        val propagated = LinkedHashSet<NodePath>()
        for (path in layoutDirty) {
            var current: NodePath? = path
            while (current != null) {
                propagated += current
                current = current.parent
            }
        }
        return DirtySet(propagated, paintDirty - propagated, semanticsDirty - propagated - paintDirty)
    }

    private fun markDirty(path: NodePath, kind: DirtyKind) {
        when (kind) {
            DirtyKind.LAYOUT -> layoutDirty += path
            DirtyKind.PAINT -> paintDirty += path
            DirtyKind.SEMANTICS -> semanticsDirty += path
        }
    }

    fun diffNode(old: UiNode, new: UiNode, oldPath: NodePath, newPath: NodePath): NodePatch {
        if (old === new || hasher.hash(old) == hasher.hash(new)) {
            unchangedNodeCount += new.nodeCount
            return NodePatch.Keep(new.nodeCount)
        }
        if (old.kind != new.kind) {
            ops += DiffOp.Replaced(newPath, new.nodeCount)
            markDirty(newPath, DirtyKind.LAYOUT)
            return NodePatch.Replace(new)
        }
        val headerChanges = headerChanges(old, new)
        if (!headerChanges.isEmpty) {
            ops += DiffOp.Updated(newPath, headerChanges)
            headerChanges.dirtyKind?.let { markDirty(newPath, it) }
        }
        val childPatches = diffChildren(old, new, oldPath, newPath)
        return NodePatch.Update(
            newHeader = new.copy(children = emptyList()),
            headerChanges = headerChanges,
            children = childPatches,
        )
    }

    private fun headerChanges(old: UiNode, new: UiNode): HeaderChanges {
        val oldProps = old.props.asMap()
        val newProps = new.props.asMap()
        val layoutStyleChanged =
            old.style.padding != new.style.padding || old.style.margin != new.style.margin ||
                old.style.width != new.style.width || old.style.height != new.style.height ||
                old.style.weight != new.style.weight
        val paintStyleChanged =
            old.style.background != new.style.background ||
                old.style.cornerRadius != new.style.cornerRadius ||
                old.style.alpha != new.style.alpha ||
                old.style.elevation != new.style.elevation ||
                old.style.border != new.style.border
        return HeaderChanges(
            idChanged = old.id != new.id,
            changedPropKeys = (oldProps.keys intersect newProps.keys)
                .filter { oldProps[it] != newProps[it] }.toSet(),
            addedPropKeys = newProps.keys - oldProps.keys,
            removedPropKeys = oldProps.keys - newProps.keys,
            styleChanged = old.style != new.style,
            layoutStyleChanged = layoutStyleChanged,
            paintStyleChanged = paintStyleChanged,
            semanticsChanged = old.semantics != new.semantics,
            actionsChanged = old.actions != new.actions,
        )
    }

    private fun diffChildren(
        old: UiNode,
        new: UiNode,
        oldPath: NodePath,
        newPath: NodePath,
    ): List<ChildPatch> {
        if (old.children.isEmpty() && new.children.isEmpty()) return emptyList()
        val oldIds = assignIdentities(old.children)
        val newIds = assignIdentities(new.children)
        duplicates += oldIds.duplicates
        duplicates += newIds.duplicates

        val matchOldToNew = HashMap<Int, Int>()
        val matchNewToOld = HashMap<Int, Int>()

        // Phase 1: declared identities match across positions (moves).
        // Kind may differ: same identity, new kind is a Replace, which
        // diffNode emits; insert+remove would lose that information.
        val oldByKey = HashMap<String, Int>()
        oldIds.identities.forEachIndexed { index, identity ->
            if (identity.isDeclared) oldByKey[identity.key] = index
        }
        newIds.identities.forEachIndexed { newIndex, identity ->
            if (!identity.isDeclared) return@forEachIndexed
            val oldIndex = oldByKey[identity.key] ?: return@forEachIndexed
            matchOldToNew[oldIndex] = newIndex
            matchNewToOld[newIndex] = oldIndex
        }

        // Phase 2: hash-identical subtrees match wherever they landed.
        // Without this, inserting an id-less sibling at the head would
        // pair every shifted tail node with its predecessor by kind and
        // rewrite them all; identical subtrees are Keep, by definition.
        val freeOldByHash = HashMap<SubtreeHash, ArrayDeque<Int>>()
        for (oldIndex in old.children.indices) {
            if (oldIndex in matchOldToNew) continue
            freeOldByHash.getOrPut(hasher.hash(old.children[oldIndex])) { ArrayDeque() }
                .addLast(oldIndex)
        }
        for (newIndex in new.children.indices) {
            if (newIndex in matchNewToOld) continue
            val queue = freeOldByHash[hasher.hash(new.children[newIndex])] ?: continue
            if (queue.isEmpty()) continue
            val oldIndex = queue.removeFirst()
            matchOldToNew[oldIndex] = newIndex
            matchNewToOld[newIndex] = oldIndex
        }

        // Phase 3: LCS over kinds for the rest, order-preserving.
        val freeOld = old.children.indices.filter { it !in matchOldToNew }
        val freeNew = new.children.indices.filter { it !in matchNewToOld }
        for ((oldIndex, newIndex) in lcsKindMatches(old, new, freeOld, freeNew)) {
            matchOldToNew[oldIndex] = newIndex
            matchNewToOld[newIndex] = oldIndex
        }

        // Moves: declared matches outside the longest in-order subsequence.
        val movedNewIndices = movedIndices(matchNewToOld)

        // Structural change under this parent dirties its layout.
        val hasInsertOrRemove = matchNewToOld.size != new.children.size ||
            matchOldToNew.size != old.children.size
        if (hasInsertOrRemove || movedNewIndices.isNotEmpty()) {
            markDirty(newPath, DirtyKind.LAYOUT)
        }

        val result = ArrayList<ChildPatch>(new.children.size)
        new.children.forEachIndexed { newIndex, newChild ->
            val childNewPath = newPath.child(newIndex)
            val oldIndex = matchNewToOld[newIndex]
            if (oldIndex == null) {
                ops += DiffOp.Inserted(childNewPath, newChild.nodeCount)
                markDirty(childNewPath, DirtyKind.LAYOUT)
                result += ChildPatch.Inserted(newChild)
            } else {
                val moved = newIndex in movedNewIndices
                if (moved) {
                    ops += DiffOp.Moved(oldPath.child(oldIndex), childNewPath)
                    markDirty(childNewPath, DirtyKind.LAYOUT)
                }
                val patch = diffNode(
                    old.children[oldIndex],
                    newChild,
                    oldPath.child(oldIndex),
                    childNewPath,
                )
                result += ChildPatch.Matched(oldIndex, moved, patch)
            }
        }
        old.children.forEachIndexed { oldIndex, oldChild ->
            if (oldIndex !in matchOldToNew) {
                ops += DiffOp.Removed(oldPath.child(oldIndex), oldChild.nodeCount)
            }
        }
        return result
    }

    /** New indices whose matched old index breaks the longest increasing run. */
    private fun movedIndices(matchNewToOld: Map<Int, Int>): Set<Int> {
        val pairs = matchNewToOld.entries.sortedBy { it.key }
        if (pairs.size < 2) return emptySet()
        // LIS over old indices (patience, O(n log n)) with parent pointers.
        val tails = mutableListOf<Int>() // indices into pairs
        val parent = IntArray(pairs.size) { -1 }
        for (i in pairs.indices) {
            var lo = 0
            var hi = tails.size
            while (lo < hi) {
                val mid = (lo + hi) / 2
                if (pairs[tails[mid]].value < pairs[i].value) lo = mid + 1 else hi = mid
            }
            if (lo > 0) parent[i] = tails[lo - 1]
            if (lo == tails.size) tails += i else tails[lo] = i
        }
        val inOrder = HashSet<Int>()
        var cursor = tails.lastOrNull() ?: -1
        while (cursor >= 0) {
            inOrder += pairs[cursor].key
            cursor = parent[cursor]
        }
        return pairs.map { it.key }.filter { it !in inOrder }.toSet()
    }

    /**
     * LCS matches between free old/new children by kind. DP table is
     * capped: beyond [LCS_CELL_CAP] cells (pathological sibling counts)
     * it degrades to greedy same-kind pairing in order, which still
     * reconstructs exactly, just with coarser dirty sets.
     */
    private fun lcsKindMatches(
        old: UiNode,
        new: UiNode,
        freeOld: List<Int>,
        freeNew: List<Int>,
    ): List<Pair<Int, Int>> {
        if (freeOld.isEmpty() || freeNew.isEmpty()) return emptyList()
        if (freeOld.size.toLong() * freeNew.size > LCS_CELL_CAP) {
            val queues = HashMap<dev.rotalexdev.anything.preview.unified.ir.NodeKind, ArrayDeque<Int>>()
            for (oldIndex in freeOld) {
                queues.getOrPut(old.children[oldIndex].kind) { ArrayDeque() }.addLast(oldIndex)
            }
            val matches = mutableListOf<Pair<Int, Int>>()
            for (newIndex in freeNew) {
                val queue = queues[new.children[newIndex].kind] ?: continue
                if (queue.isNotEmpty()) matches += queue.removeFirst() to newIndex
            }
            return matches
        }
        val rows = freeOld.size
        val cols = freeNew.size
        val dp = Array(rows + 1) { IntArray(cols + 1) }
        for (i in rows - 1 downTo 0) {
            for (j in cols - 1 downTo 0) {
                dp[i][j] = if (old.children[freeOld[i]].kind == new.children[freeNew[j]].kind) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val matches = mutableListOf<Pair<Int, Int>>()
        var i = 0
        var j = 0
        while (i < rows && j < cols) {
            when {
                old.children[freeOld[i]].kind == new.children[freeNew[j]].kind -> {
                    matches += freeOld[i] to freeNew[j]
                    i++; j++
                }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        return matches
    }

    private companion object {
        const val LCS_CELL_CAP: Long = 262_144L
    }
}
