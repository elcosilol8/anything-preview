package dev.rotalexdev.anything.preview.analysis.ide

/**
 * Click-preview-to-source mapping model (10A): the bridge between rendered
 * preview geometry and source text, in both directions.
 *
 *  - Preview -> source: hit-test a point, get the deepest node, its span,
 *    breadcrumb and include chain (a node inflated from `<include
 *    layout="@layout/row">` points into `row.xml`, with the include site as
 *    related location).
 *  - Source -> preview: given a caret offset, find the node(s) it produced
 *    so the host can highlight them while editing.
 *  - Staleness: every map is stamped with document versions; after an edit,
 *    [SourceMap.shiftedBy] adjusts spans in the edited file instead of
 *    throwing the whole map away, and [SourceMap.isStaleFor] tells the host
 *    when a re-render is actually required.
 *
 * Geometry is in dp, origin at the preview's top-left, matching the IR's
 * bounds convention. This file is UI-free data + queries.
 */

public data class PreviewBounds(
    public val x: Double,
    public val y: Double,
    public val width: Double,
    public val height: Double,
) {
    init {
        require(width >= 0 && height >= 0) { "negative size $width x $height" }
    }

    public val right: Double get() = x + width
    public val bottom: Double get() = y + height
    public val area: Double get() = width * height
    public fun contains(px: Double, py: Double): Boolean =
        px >= x && px < right && py >= y && py < bottom

    public fun contains(other: PreviewBounds): Boolean =
        other.x >= x && other.y >= y && other.right <= right && other.bottom <= bottom

    public companion object {
        public val EMPTY: PreviewBounds = PreviewBounds(0.0, 0.0, 0.0, 0.0)
    }
}

/**
 * One rendered node as the mapping layer sees it. [nodeId] is stable within
 * one render (tree path like `0/2/1`); [kind] is the component name;
 * [degraded] marks placeholder nodes for unknown components — they are
 * still clickable and still map to source (that is the point of degrading).
 */
public data class MappedNode(
    public val nodeId: String,
    public val kind: String,
    public val bounds: PreviewBounds,
    public val span: IdeSpan?,
    public val children: List<MappedNode> = emptyList(),
    public val degraded: Boolean = false,
    public val label: String? = null,
    /** Include sites from outermost to this node's file, when inflated via `<include>`. */
    public val includeChain: List<IdeSpan> = emptyList(),
) {
    public fun walk(): Sequence<MappedNode> = sequence {
        yield(this@MappedNode)
        for (child in children) yieldAll(child.walk())
    }

    public val nodeCount: Int get() = 1 + children.sumOf { it.nodeCount }
}

/** What a click resolves to: node + where to jump + context for the UI. */
public data class SourceTarget(
    public val node: MappedNode,
    /** Breadcrumb kinds from root to the node, e.g. `[LinearLayout, CardView, TextView]`. */
    public val breadcrumb: List<String>,
    /** Selection the editor should show (the node's span, if known). */
    public val selection: IdeSpan?,
    /** Include sites to show as "via include at …" related locations. */
    public val viaIncludes: List<IdeSpan>,
)

public class SourceMap(
    public val root: MappedNode,
    /** Document versions this map was rendered from, by file. */
    public val documentVersions: Map<String, Long> = emptyMap(),
    public val renderId: Long = 0,
) {
    private val byId: Map<String, MappedNode> = root.walk().associateBy { it.nodeId }
    private val parentOf: Map<String, MappedNode> = buildMap {
        for (node in root.walk()) for (child in node.children) put(child.nodeId, node)
    }

    public fun node(nodeId: String): MappedNode? = byId[nodeId]
    public val nodeCount: Int get() = byId.size
    public fun degradedNodes(): List<MappedNode> = root.walk().filter { it.degraded }.toList()

    /**
     * Deepest node containing ([x], [y]) in dp. Among siblings the smallest
     * area wins (a badge over a card selects the badge); zero-area nodes are
     * skipped unless nothing else matches.
     */
    public fun hitTest(x: Double, y: Double): SourceTarget? {
        var best: MappedNode? = null
        var bestDepth = -1
        fun visit(node: MappedNode, depth: Int) {
            if (!node.bounds.contains(x, y)) return
            val better = depth > bestDepth ||
                (depth == bestDepth && best != null && node.bounds.area < best!!.bounds.area)
            if (better) { best = node; bestDepth = depth }
            for (child in node.children) visit(child, depth + 1)
        }
        visit(root, 0)
        val node = best ?: return null
        return targetFor(node)
    }

    /** All nodes under the point, deepest first — for "select parent" cycling. */
    public fun hitStack(x: Double, y: Double): List<SourceTarget> {
        val hits = mutableListOf<Pair<MappedNode, Int>>()
        fun visit(node: MappedNode, depth: Int) {
            if (!node.bounds.contains(x, y)) return
            hits += node to depth
            for (child in node.children) visit(child, depth + 1)
        }
        visit(root, 0)
        return hits
            .sortedWith(compareByDescending<Pair<MappedNode, Int>> { it.second }.thenBy { it.first.bounds.area })
            .map { targetFor(it.first) }
    }

    /** Parent target of [nodeId], for keyboard "expand selection" in the preview. */
    public fun parentTarget(nodeId: String): SourceTarget? =
        parentOf[nodeId]?.let { targetFor(it) }

    public fun targetFor(node: MappedNode): SourceTarget {
        val breadcrumb = mutableListOf<String>()
        var current: MappedNode? = node
        while (current != null) {
            breadcrumb += current.kind
            current = parentOf[current.nodeId]
        }
        breadcrumb.reverse()
        return SourceTarget(node, breadcrumb, node.span, node.includeChain)
    }

    /**
     * Source -> preview: nodes whose span contains [offset] in [file],
     * innermost (smallest span) first. Editing an attribute highlights the
     * element that attribute belongs to.
     */
    public fun nodesAtSource(file: String, offset: Int): List<MappedNode> =
        root.walk()
            .filter { it.span != null && it.span.file == file && it.span.contains(offset) }
            .sortedBy { it.span!!.length }
            .toList()

    /** Nodes produced by exactly this span (e.g. a diagnostic's span). */
    public fun nodesForSpan(span: IdeSpan): List<MappedNode> =
        root.walk().filter {
            val s = it.span
            s != null && s.file == span.file && s.startOffset == span.startOffset && s.endOffset == span.endOffset
        }.toList()

    /** True when any mapped file moved past the version this map was built from. */
    public fun isStaleFor(currentVersions: Map<String, Long>): Boolean =
        documentVersions.any { (file, version) -> (currentVersions[file] ?: version) != version }

    /**
     * Adjusts spans in [file] after a single text edit (replace
     * `[editStart, editEnd)` with [replacementLength] chars), so click
     * mapping survives typing until the next render. Spans fully before the
     * edit are untouched, spans after it shift, spans containing it grow or
     * shrink. Line/column are recomputed only when [newText] is supplied.
     */
    public fun shiftedBy(
        file: String,
        editStart: Int,
        editEnd: Int,
        replacementLength: Int,
        newText: String? = null,
        newVersion: Long? = null,
    ): SourceMap {
        val delta = replacementLength - (editEnd - editStart)
        fun shift(span: IdeSpan?): IdeSpan? {
            if (span == null || span.file != file || delta == 0) return span
            val newStart = when {
                span.startOffset >= editEnd -> span.startOffset + delta
                span.startOffset > editStart -> editStart + replacementLength
                else -> span.startOffset
            }
            val newEnd = when {
                span.endOffset >= editEnd -> span.endOffset + delta
                span.endOffset > editStart -> editStart + replacementLength
                else -> span.endOffset
            }
            return if (newText != null) {
                IdeSpan.of(file, newText, newStart, maxOf(newStart, newEnd))
            } else {
                span.copy(startOffset = newStart, endOffset = maxOf(newStart, newEnd))
            }
        }
        fun mapNode(node: MappedNode): MappedNode = node.copy(
            span = shift(node.span),
            includeChain = node.includeChain.mapNotNull { shift(it) },
            children = node.children.map { mapNode(it) },
        )
        val versions = if (newVersion != null) documentVersions + (file to newVersion) else documentVersions
        return SourceMap(mapNode(root), versions, renderId)
    }
}

/** Builder that assigns stable tree-path ids while a renderer walks its tree. */
public class SourceMapBuilder {
    public fun build(
        kind: String,
        bounds: PreviewBounds,
        span: IdeSpan?,
        degraded: Boolean = false,
        label: String? = null,
        includeChain: List<IdeSpan> = emptyList(),
        children: List<MappedNode> = emptyList(),
    ): MappedNode = assignIds(
        MappedNode("", kind, bounds, span, children, degraded, label, includeChain), "0",
    )

    private fun assignIds(node: MappedNode, id: String): MappedNode =
        node.copy(
            nodeId = id,
            children = node.children.mapIndexed { index, child -> assignIds(child, "$id/$index") },
        )
}
