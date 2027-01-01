package dev.rotalexdev.anything.preview.unified.ir.diff

import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/**
 * Node identity for structural diff (9A).
 *
 * The IR has no stable node id of its own: [UiNode.id] and
 * `semantics.testTag` are optional and frontends do not guarantee
 * uniqueness. Identity is therefore layered, strongest first:
 *
 * 1. [IdentitySource.EXPLICIT_ID] — `node.id`.
 * 2. [IdentitySource.TEST_TAG] — `node.semantics.testTag`.
 * 3. [IdentitySource.POSITIONAL] — kind + occurrence among same-kind
 *    siblings. This is what makes an id-less tree diffable at all; it
 *    cannot see moves of id-less siblings (a swap reads as two updates),
 *    which is correct-but-coarser, never wrong: the resulting patch
 *    still reconstructs the new tree.
 *
 * Duplicate explicit ids/tags among siblings are disambiguated by
 * occurrence and reported in [IdentityAssignment.duplicates] so the
 * frontend can be told its ids are not unique; diffing still proceeds.
 */

/** Child-index path from the root; the root itself is [ROOT]. */
@JvmInline
public value class NodePath(public val indices: List<Int>) {
    public val depth: Int get() = indices.size
    public val parent: NodePath? get() = if (indices.isEmpty()) null else NodePath(indices.dropLast(1))

    public fun child(index: Int): NodePath = NodePath(indices + index)

    public fun isAncestorOf(other: NodePath): Boolean =
        indices.size < other.indices.size && other.indices.subList(0, indices.size) == indices

    public fun isAncestorOrSelfOf(other: NodePath): Boolean = this == other || isAncestorOf(other)

    override fun toString(): String =
        if (indices.isEmpty()) "/" else indices.joinToString(prefix = "/", separator = "/")

    public companion object {
        public val ROOT: NodePath = NodePath(emptyList())
        public fun of(vararg indices: Int): NodePath = NodePath(indices.toList())
    }
}

public enum class IdentitySource { EXPLICIT_ID, TEST_TAG, POSITIONAL }

/**
 * Matching key of one node among its siblings. Keys are only comparable
 * within one sibling list: the same id under two parents is two nodes.
 */
public data class NodeIdentity(
    public val key: String,
    public val source: IdentitySource,
    public val kind: NodeKind,
    public val occurrence: Int,
) {
    /** True when a frontend declared this identity (id or testTag). */
    public val isDeclared: Boolean get() = source != IdentitySource.POSITIONAL
}

/** Identities of one sibling list, plus the declared keys that collided. */
public class IdentityAssignment(
    public val identities: List<NodeIdentity>,
    public val duplicates: List<String>,
)

/**
 * Assigns an identity to every child in [children] (one sibling list).
 * Declared keys keep their spelling; the n-th duplicate (n >= 1) gets a
 * `#n` suffix so keys stay unique within the list.
 */
public fun assignIdentities(children: List<UiNode>): IdentityAssignment {
    val seenDeclared = HashMap<String, Int>()
    val kindOccurrence = HashMap<NodeKind, Int>()
    val duplicates = mutableListOf<String>()
    val identities = children.map { node ->
        val occurrence = kindOccurrence.getOrDefault(node.kind, 0)
        kindOccurrence[node.kind] = occurrence + 1
        val declared: Pair<String, IdentitySource>? = when {
            node.id != null -> "id:${node.id}" to IdentitySource.EXPLICIT_ID
            node.semantics.testTag != null -> "tag:${node.semantics.testTag}" to IdentitySource.TEST_TAG
            else -> null
        }
        if (declared == null) {
            NodeIdentity(
                key = "pos:${node.kind.id}#$occurrence",
                source = IdentitySource.POSITIONAL,
                kind = node.kind,
                occurrence = occurrence,
            )
        } else {
            val (baseKey, source) = declared
            val dupIndex = seenDeclared.getOrDefault(baseKey, 0)
            seenDeclared[baseKey] = dupIndex + 1
            if (dupIndex > 0 && baseKey !in duplicates) duplicates += baseKey
            NodeIdentity(
                key = if (dupIndex == 0) baseKey else "$baseKey#$dupIndex",
                source = source,
                kind = node.kind,
                occurrence = occurrence,
            )
        }
    }
    return IdentityAssignment(identities, duplicates)
}

/** Identity the root would get as an only child; used for root matching. */
public fun rootIdentity(root: UiNode): NodeIdentity = assignIdentities(listOf(root)).identities.single()

/** Every node of [root] with its path, pre-order. */
public fun UiNode.walkWithPath(path: NodePath = NodePath.ROOT): Sequence<Pair<NodePath, UiNode>> = sequence {
    yield(path to this@walkWithPath)
    children.forEachIndexed { index, child -> yieldAll(child.walkWithPath(path.child(index))) }
}

/** Node at [path], or null when the path does not resolve in this tree. */
public fun UiNode.nodeAt(path: NodePath): UiNode? {
    var current: UiNode = this
    for (index in path.indices) {
        current = current.children.getOrNull(index) ?: return null
    }
    return current
}
