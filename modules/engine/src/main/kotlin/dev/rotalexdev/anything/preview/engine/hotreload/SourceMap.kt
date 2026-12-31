package dev.rotalexdev.anything.preview.engine.hotreload

import dev.rotalexdev.anything.preview.engine.paint.Point

/*
 * Source mapping both ways: click in preview -> deepest IR node -> source
 * span; cursor in source -> IR node(s) it produced. Bounds come from
 * layout; spans come from the parsers.
 */
public class SourceMap(private val root: IrNode) {
    private val nodes: List<IrNode> = root.flatten()

    /**
     * Deepest node whose bounds contain [point]. Ties (overlapping
     * siblings) resolve to the later sibling, matching paint order.
     */
    public fun nodeAt(point: Point): IrNode? {
        var best: IrNode? = null
        var bestDepth = -1
        fun visit(node: IrNode, depth: Int) {
            if (!node.bounds.isEmpty && node.bounds.contains(point) && depth >= bestDepth) {
                best = node
                bestDepth = depth
            }
            node.children.forEach { visit(it, depth + 1) }
        }
        visit(root, 0)
        return best
    }

    /** All nodes under [point], deepest first (for overlap pickers). */
    public fun nodesAt(point: Point): List<IrNode> {
        val hits = mutableListOf<Pair<IrNode, Int>>()
        fun visit(node: IrNode, depth: Int) {
            if (!node.bounds.isEmpty && node.bounds.contains(point)) hits += node to depth
            node.children.forEach { visit(it, depth + 1) }
        }
        visit(root, 0)
        return hits.sortedByDescending { it.second }.map { it.first }
    }

    /** Source span for a preview click, or null when unmapped. */
    public fun sourceAt(point: Point): SourceSpan? = nodeAt(point)?.source

    /** Node produced by the source at [offset] in [file] (innermost span). */
    public fun nodeForSource(file: String, offset: Int): IrNode? = nodes
        .filter { node ->
            val span = node.source
            span != null && span.file == file && span.contains(offset)
        }
        .minByOrNull { it.source!!.length }

    /** Prop whose value span contains [offset], as (node, propName). */
    public fun propForSource(file: String, offset: Int): Pair<IrNode, String>? {
        for (node in nodes) {
            for ((prop, span) in node.propSources) {
                if (span.file == file && span.contains(offset)) return node to prop
            }
        }
        return null
    }

    public fun spanOf(nodeId: String): SourceSpan? = root.findById(nodeId)?.source

    /** Fraction of nodes carrying a source span (mapping quality metric). */
    public fun mappedFraction(): Float {
        if (nodes.isEmpty()) return 0f
        return nodes.count { it.source != null }.toFloat() / nodes.size
    }
}

/**
 * Computes line/column for offsets in [text] and builds spans. Parsers
 * that only track offsets use this to enrich spans for the inspector.
 */
public class LineIndex(private val text: String) {
    private val lineStarts: IntArray = run {
        val starts = mutableListOf(0)
        text.forEachIndexed { index, char ->
            if (char == '\n') starts += index + 1
        }
        starts.toIntArray()
    }

    public val lineCount: Int get() = lineStarts.size

    /** 1-based (line, column) for [offset]. */
    public fun lineColumn(offset: Int): Pair<Int, Int> {
        val clamped = offset.coerceIn(0, text.length)
        var low = 0
        var high = lineStarts.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (lineStarts[mid] <= clamped) low = mid else high = mid - 1
        }
        return (low + 1) to (clamped - lineStarts[low] + 1)
    }

    public fun offsetOf(line: Int, column: Int): Int {
        val lineIndex = (line - 1).coerceIn(0, lineStarts.size - 1)
        return (lineStarts[lineIndex] + column - 1).coerceIn(0, text.length)
    }

    public fun span(file: String, startOffset: Int, endOffset: Int): SourceSpan {
        val (line, column) = lineColumn(startOffset)
        return SourceSpan(file, startOffset, endOffset, line, column)
    }

    public fun lineText(line: Int): String {
        val start = lineStarts.getOrElse(line - 1) { return "" }
        val end = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        return text.substring(start, end)
    }
}
