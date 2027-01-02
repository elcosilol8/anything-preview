package dev.rotalexdev.anything.preview.unified.render.incremental

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport
import dev.rotalexdev.anything.preview.unified.ir.diff.HashConfig
import dev.rotalexdev.anything.preview.unified.ir.diff.SubtreeHash
import dev.rotalexdev.anything.preview.unified.ir.diff.SubtreeHasher
import dev.rotalexdev.anything.preview.unified.render.Constraints
import dev.rotalexdev.anything.preview.unified.render.LayoutEngine
import dev.rotalexdev.anything.preview.unified.render.LayoutRegistry
import dev.rotalexdev.anything.preview.unified.render.MeasureScope
import dev.rotalexdev.anything.preview.unified.render.MeasuredNode
import dev.rotalexdev.anything.preview.unified.render.PlacedChild
import dev.rotalexdev.anything.preview.unified.render.PlacedNode
import dev.rotalexdev.anything.preview.unified.render.Point
import dev.rotalexdev.anything.preview.unified.render.Size
import dev.rotalexdev.anything.preview.unified.render.SubgridAxis
import dev.rotalexdev.anything.preview.unified.render.SubgridContext
import dev.rotalexdev.anything.preview.unified.render.TextMeasurer
import dev.rotalexdev.anything.preview.unified.render.deflatedBy
import dev.rotalexdev.anything.preview.unified.render.formsAbsoluteContainingBlock
import dev.rotalexdev.anything.preview.unified.render.formsFixedContainingBlock
import dev.rotalexdev.anything.preview.unified.render.isOutOfFlow
import dev.rotalexdev.anything.preview.unified.render.markerLineHeight
import dev.rotalexdev.anything.preview.unified.render.markerReserve
import dev.rotalexdev.anything.preview.unified.render.paddingInsets
import dev.rotalexdev.anything.preview.unified.render.relativeShift
import dev.rotalexdev.anything.preview.unified.render.resolveOutOfFlow

/**
 * Incremental layout (9A): measure results cached by
 * (subtree hash, constraints, subgrid context, environment
 * fingerprint) — the same subgrid item under different parent
 * tracks is a different measure and must not hit.
 *
 * The stock [LayoutEngine] measures recursively with no memo, so a
 * one-character edit re-measures the whole tree. This engine applies
 * the same cross-cutting rules (padding, style width/height spec —
 * mirrored from `LayoutEngine.measure`, equivalence-tested against it)
 * but routes every child measurement through the cache: a subtree whose
 * hash and constraints are unchanged returns its previous
 * [MeasuredNode] without running its layout strategy or touching its
 * descendants. Only the dirty path from the diff actually measures.
 *
 * Cache correctness rests on the hash: equal hash + equal constraints +
 * equal fingerprint (registry version, density, fontScale, measurer)
 * implies equal measured size and child offsets, because strategies are
 * pure functions of (node, constraints, scope environment). A custom
 * strategy that reads outside state breaks that contract exactly as it
 * would break any memo; [registryVersion] is the caller's lever to
 * invalidate when registrations change.
 *
 * Out-of-flow boxes follow the stock engine's containing-block rules
 * (see ContainingBlock.kt): strategies append placeholders, a
 * containing-block node's measure resolves the pending descendants it
 * captures before caching (their bounds depend only on that node's
 * size, which the constraints already key; the transform/flag props
 * are part of the subtree hash), and root/viewport resolution happens
 * after the cached measure on every call, never inside the cache — a
 * cached static subtree with a pending placeholder therefore stays
 * valid under any containing block.
 *
 * A hit returns a tree referencing the *old* node instances. Since the
 * hash ignores spans, those spans may be stale; [rebindOnHit] rebuilds
 * the measured tree with the new node instances zipped by structure
 * (child counts are hash-guaranteed equal), so inspectors always see
 * current spans. Rebinding allocates but never measures.
 */
public class IncrementalLayoutEngine(
    public val registry: LayoutRegistry = LayoutRegistry.defaults(),
    public val textMeasurer: TextMeasurer,
    public val density: Float = 1f,
    public val fontScale: Float = 1f,
    public val registryVersion: String = "defaults-1",
    public val hasher: SubtreeHasher = SubtreeHasher(RENDER_HASH_CONFIG),
    public val maxCacheEntries: Int = 8_192,
    public val rebindOnHit: Boolean = true,
) {
    init {
        require(maxCacheEntries > 0) { "maxCacheEntries must be > 0" }
    }

    private data class MeasureKey(
        val subtree: SubtreeHash,
        val constraints: Constraints,
        val subgrid: SubgridContext?,
        val fingerprint: String,
    )

    private val fingerprint: String =
        "registry=$registryVersion;density=$density;fontScale=$fontScale;" +
            "measurer=${textMeasurer.javaClass.name}"

    private val cache = LinkedHashMap<MeasureKey, MeasuredNode>(256, 0.75f, true)

    public var cacheHits: Long = 0L
        private set
    public var cacheMisses: Long = 0L
        private set

    /** Nodes whose layout strategy actually ran, cumulative. */
    public var measuredNodes: Long = 0L
        private set

    /** Nodes inside subtrees served from cache, cumulative. */
    public var reusedNodes: Long = 0L
        private set

    public val cacheSize: Int get() = cache.size

    public fun layout(root: UiNode, viewport: Viewport): PlacedNode {
        val constraints = Constraints(maxWidth = viewport.widthDp, maxHeight = viewport.heightDp)
        val viewportSize = Size(viewport.widthDp, viewport.heightDp)
        val measured = resolveOutOfFlow(
            measured = measureCached(root, constraints),
            absoluteBlock = viewportSize,
            fixedBlock = viewportSize,
            density = density,
            fontScale = fontScale,
            measureChild = { child, childConstraints -> measureCached(child, childConstraints) },
        )
        return measured.placeAt(Point.ZERO)
    }

    /**
     * Measures [node] under [constraints], cache-first. Like the stock
     * engine's standalone measure, out-of-flow leftovers resolve
     * against this node's box (no viewport here); [layout] resolves
     * them against the viewport.
     */
    public fun measure(node: UiNode, constraints: Constraints): MeasuredNode {
        val measured = measureCached(node, constraints)
        return resolveOutOfFlow(
            measured = measured,
            absoluteBlock = measured.size,
            fixedBlock = measured.size,
            density = density,
            fontScale = fontScale,
            measureChild = { child, childConstraints -> measureCached(child, childConstraints) },
        )
    }

    /**
     * Cache-first recursive measure; root leftovers stay pending.
     * [subgrid] is the parent grid's track context for this node
     * alone (see LayoutEngine.measureNode) and part of the key.
     */
    private fun measureCached(node: UiNode, constraints: Constraints, subgrid: SubgridContext? = null): MeasuredNode {
        val key = MeasureKey(hasher.hash(node), constraints, subgrid, fingerprint)
        cache[key]?.let { cached ->
            cacheHits++
            reusedNodes += node.nodeCount
            return if (rebindOnHit && cached.node !== node) rebind(cached, node) else cached
        }
        cacheMisses++
        measuredNodes++
        val measured = measureUncached(node, constraints, subgrid)
        cache[key] = measured
        while (cache.size > maxCacheEntries) {
            val eldest = cache.entries.iterator()
            val eldestKey = eldest.next().key
            check(cache.remove(eldestKey) != null)
        }
        return measured
    }

    public fun clearCache() {
        cache.clear()
    }

    public fun resetStats() {
        cacheHits = 0L
        cacheMisses = 0L
        measuredNodes = 0L
        reusedNodes = 0L
    }

    public fun statsSummary(): String = "layout hits=$cacheHits misses=$cacheMisses measured=$measuredNodes " +
        "reused=$reusedNodes cacheEntries=${cache.size}"

    /** Mirrors LayoutEngine.measure exactly; see class doc. */
    private fun measureUncached(node: UiNode, constraints: Constraints, subgrid: SubgridContext?): MeasuredNode {
        val padding = node.paddingInsets
        val specified = applySizeSpec(node, constraints)
        // Same list-marker reserve as LayoutEngine.measureNode.
        val markerReserve = node.markerReserve(textMeasurer)
        val contentConstraints = specified.deflate(padding)
            .deflate(Insets(markerReserve, 0.0, 0.0, 0.0))
        val scope = EngineScope(subgrid.deflatedBy(padding))
        val content = registry.strategyFor(node).measure(node, contentConstraints, scope)
        val total = specified.constrain(
            Size(
                width = content.size.width + padding.horizontal + markerReserve,
                height = maxOf(content.size.height, node.markerLineHeight()) + padding.vertical,
            ),
        )
        val children = content.children.map { child ->
            val shift = relativeShift(
                child.measured.node,
                Size(
                    maxOf(0.0, total.width - padding.horizontal),
                    maxOf(0.0, total.height - padding.vertical),
                ),
                density,
                fontScale,
            )
            PlacedChild(
                offset = Point(
                    child.offset.x + padding.left + markerReserve + shift.x,
                    child.offset.y + padding.top + shift.y,
                ),
                measured = child.measured,
            )
        }
        val measured = MeasuredNode(node, total, children)
        // Mirrors LayoutEngine.measureNode: positioned captures
        // `absolute` only, transformed/flagged captures `fixed` too.
        val absoluteBlock = if (node.formsAbsoluteContainingBlock()) total else null
        val fixedBlock = if (node.formsFixedContainingBlock()) total else null
        return if (absoluteBlock != null || fixedBlock != null) {
            resolveOutOfFlow(
                measured = measured,
                absoluteBlock = absoluteBlock,
                fixedBlock = fixedBlock,
                density = density,
                fontScale = fontScale,
                measureChild = { child, childConstraints -> measureCached(child, childConstraints) },
            )
        } else {
            measured
        }
    }

    private fun applySizeSpec(node: UiNode, constraints: Constraints): Constraints {
        var result = constraints
        result = applyAxisSpec(node.style.width, result, horizontal = true)
        result = applyAxisSpec(node.style.height, result, horizontal = false)
        return result
    }

    private fun applyAxisSpec(spec: SizeSpec?, constraints: Constraints, horizontal: Boolean): Constraints {
        val maxOffered = if (horizontal) constraints.maxWidth else constraints.maxHeight
        val pinned: Double? = when (spec) {
            null, SizeSpec.Wrap -> null
            is SizeSpec.Fixed -> spec.dp
            SizeSpec.Fill -> if (maxOffered.isFinite()) maxOffered else null
            is SizeSpec.Fraction -> if (maxOffered.isFinite()) maxOffered * spec.fraction else null
            is SizeSpec.Calc -> if (maxOffered.isFinite()) spec.resolve(maxOffered) else null
        }
        if (pinned == null) return constraints
        val clamped = if (horizontal) constraints.constrainWidth(pinned) else constraints.constrainHeight(pinned)
        return if (horizontal) {
            constraints.copy(minWidth = clamped, maxWidth = clamped)
        } else {
            constraints.copy(minHeight = clamped, maxHeight = clamped)
        }
    }

    /** Substitutes [newNode] instances into a cached measured tree, by structure. */
    private fun rebind(cached: MeasuredNode, newNode: UiNode): MeasuredNode {
        // An unresolved out-of-flow placeholder has no measured children
        // to zip; rebind the node itself so resolution measures the
        // current instance, not the cached one.
        if (cached.children.isEmpty() && !cached.containingBlockResolved && newNode.isOutOfFlow()) {
            return MeasuredNode(newNode, cached.size)
        }
        if (cached.node.kind != newNode.kind || cached.children.size != newNode.children.size) return cached
        return MeasuredNode(
            node = newNode,
            size = cached.size,
            children = cached.children.mapIndexed { index, child ->
                PlacedChild(child.offset, rebind(child.measured, newNode.children[index]))
            },
        ).also { it.containingBlockResolved = cached.containingBlockResolved }
    }

    private inner class EngineScope(override val subgridContext: SubgridContext?) : MeasureScope {
        override val density: Float get() = this@IncrementalLayoutEngine.density
        override val fontScale: Float get() = this@IncrementalLayoutEngine.fontScale
        override val textMeasurer: TextMeasurer get() = this@IncrementalLayoutEngine.textMeasurer

        override fun measure(child: UiNode, constraints: Constraints): MeasuredNode =
            this@IncrementalLayoutEngine.measureCached(child, constraints)

        override fun measureWithSubgrid(
            child: UiNode,
            constraints: Constraints,
            columns: SubgridAxis?,
            rows: SubgridAxis?,
        ): MeasuredNode = this@IncrementalLayoutEngine.measureCached(child, constraints, SubgridContext(columns, rows))
    }

    public companion object {
        /**
         * Hash for render caches: actions excluded (paint/layout never
         * read them), semantics included (default painters read
         * label/disabled), span/bounds excluded as always.
         */
        public val RENDER_HASH_CONFIG: HashConfig = HashConfig(includeActions = false)
    }
}
