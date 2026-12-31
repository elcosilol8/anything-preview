package dev.rotalexdev.anything.preview.engine.hotreload

import dev.rotalexdev.anything.preview.engine.paint.Rect

/*
 * Generic preview IR node for hot reload (proposal 13). XML and Compose
 * interpreters both lower to trees of these: kind + string props +
 * children + source span + laid-out bounds. Diff/invalidation/inspector
 * work on this shape regardless of which front-end produced it.
 */

/** A span in a source file: 0-based offsets plus 1-based line/column. */
public data class SourceSpan(
    public val file: String,
    public val startOffset: Int,
    public val endOffset: Int,
    public val startLine: Int = 1,
    public val startColumn: Int = 1,
) {
    init {
        require(startOffset >= 0 && endOffset >= startOffset) { "invalid span $startOffset..$endOffset" }
    }

    public val length: Int get() = endOffset - startOffset

    public fun contains(offset: Int): Boolean = offset in startOffset until endOffset

    public fun shiftedBy(delta: Int): SourceSpan =
        copy(startOffset = startOffset + delta, endOffset = endOffset + delta)

    override fun toString(): String = "$file:$startLine:$startColumn"
}

public data class IrNode(
    public val id: String,
    public val kind: String,
    public val props: Map<String, String> = emptyMap(),
    public val children: List<IrNode> = emptyList(),
    public val bounds: Rect = Rect.EMPTY,
    public val source: SourceSpan? = null,
    /** Per-prop source spans, for inspector write-back. */
    public val propSources: Map<String, SourceSpan> = emptyMap(),
) {
    init {
        require(id.isNotBlank()) { "IrNode.id must not be blank" }
        require(kind.isNotBlank()) { "IrNode.kind must not be blank" }
    }

    public fun flatten(): List<IrNode> {
        val out = mutableListOf<IrNode>()
        fun visit(node: IrNode) {
            out += node
            node.children.forEach(::visit)
        }
        visit(this)
        return out
    }

    public fun findById(id: String): IrNode? = flatten().firstOrNull { it.id == id }

    public fun nodeCount(): Int = 1 + children.sumOf { it.nodeCount() }

    public fun depth(): Int = 1 + (children.maxOfOrNull { it.depth() } ?: 0)

    /** Path of ids from this root down to [id], or null when absent. */
    public fun pathTo(id: String): List<String>? {
        if (this.id == id) return listOf(this.id)
        for (child in children) {
            child.pathTo(id)?.let { return listOf(this.id) + it }
        }
        return null
    }

    public fun parentOf(id: String): IrNode? {
        if (children.any { it.id == id }) return this
        for (child in children) {
            child.parentOf(id)?.let { return it }
        }
        return null
    }

    public fun updateNode(id: String, transform: (IrNode) -> IrNode): IrNode {
        if (this.id == id) return transform(this)
        return copy(children = children.map { it.updateNode(id, transform) })
    }

    public fun removeNode(id: String): IrNode =
        copy(children = children.filter { it.id != id }.map { it.removeNode(id) })

    /**
     * Structural hash of kind+props+children (bounds/source excluded:
     * layout-only changes do not dirty paint identity, they dirty layout).
     */
    public fun structuralHash(): Long {
        var hash = 1469598103934665603L
        fun mix(value: Long) {
            hash = (hash xor value) * 1099511628211L
        }
        mix(kind.hashCode().toLong())
        for ((key, value) in props.toSortedMap()) {
            mix(key.hashCode().toLong())
            mix(value.hashCode().toLong())
        }
        mix(children.size.toLong())
        for (child in children) mix(child.structuralHash())
        return hash
    }

    /** Hash including bounds: changes when layout moves anything. */
    public fun layoutHash(): Long {
        var hash = structuralHash()
        fun mix(value: Long) {
            hash = (hash xor value) * 1099511628211L
        }
        mix(bounds.left.toBits().toLong())
        mix(bounds.top.toBits().toLong())
        mix(bounds.width.toBits().toLong())
        mix(bounds.height.toBits().toLong())
        for (child in children) mix(child.layoutHash())
        return hash
    }

    public fun dump(): String {
        val out = StringBuilder()
        fun visit(node: IrNode, depth: Int) {
            out.append("  ".repeat(depth)).append(node.kind).append(" #").append(node.id)
            if (node.props.isNotEmpty()) {
                out.append(" {")
                out.append(node.props.entries.joinToString(", ") { "${it.key}=${it.value}" })
                out.append('}')
            }
            if (!node.bounds.isEmpty) {
                out.append(" [").append(node.bounds.left).append(',').append(node.bounds.top)
                    .append(' ').append(node.bounds.width).append('x').append(node.bounds.height)
                    .append(']')
            }
            node.source?.let { out.append(" @").append(it) }
            out.appendLine()
            node.children.forEach { visit(it, depth + 1) }
        }
        visit(this, 0)
        return out.toString().trimEnd()
    }
}

/** Builder DSL for IR trees (tests, adapters, synthetic benchmarks). */
public class IrBuilder(private val id: String, private val kind: String) {
    private val props = mutableMapOf<String, String>()
    private val children = mutableListOf<IrNode>()
    public var bounds: Rect = Rect.EMPTY
    public var source: SourceSpan? = null

    public fun prop(name: String, value: String): IrBuilder = apply { props[name] = value }

    public fun props(values: Map<String, String>): IrBuilder = apply { props += values }

    public fun child(id: String, kind: String, block: IrBuilder.() -> Unit = {}): IrBuilder = apply {
        children += IrBuilder(id, kind).apply(block).build()
    }

    public fun add(node: IrNode): IrBuilder = apply { children += node }

    public fun build(): IrNode = IrNode(id, kind, props.toMap(), children.toList(), bounds, source)
}

public fun irNode(id: String, kind: String, block: IrBuilder.() -> Unit = {}): IrNode =
    IrBuilder(id, kind).apply(block).build()
