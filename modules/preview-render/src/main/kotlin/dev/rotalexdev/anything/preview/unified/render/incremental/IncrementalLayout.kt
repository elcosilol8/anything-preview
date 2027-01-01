package dev.rotalexdev.anything.preview.unified.render.incremental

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
import dev.rotalexdev.anything.preview.unified.render.TextMeasurer
import dev.rotalexdev.anything.preview.unified.render.paddingInsets

/**
 * Incremental layout (9A): measure results cached by
 * (subtree hash, constraints, environment fingerprint).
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

    private data class MeasureKey(val subtree: SubtreeHash, val constraints: Constraints, val fingerprint: String)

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
        return measure(root, constraints).placeAt(Point.ZERO)
    }

    /** Measures [node] under [constraints], cache-first. */
    public fun measure(node: UiNode, constraints: Constraints): MeasuredNode {
        val key = MeasureKey(hasher.hash(node), constraints, fingerprint)
        cache[key]?.let { cached ->
            cacheHits++
            reusedNodes += node.nodeCount
            return if (rebindOnHit && cached.node !== node) rebind(cached, node) else cached
        }
        cacheMisses++
        measuredNodes++
        val measured = measureUncached(node, constraints)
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
    private fun measureUncached(node: UiNode, constraints: Constraints): MeasuredNode {
        val padding = node.paddingInsets
        val specified = applySizeSpec(node, constraints)
        val contentConstraints = specified.deflate(padding)
        val scope = EngineScope()
        val content = registry.strategyFor(node).measure(node, contentConstraints, scope)
        val total = specified.constrain(
            Size(
                width = content.size.width + padding.horizontal,
                height = content.size.height + padding.vertical,
            ),
        )
        val children = content.children.map { child ->
            PlacedChild(
                offset = Point(child.offset.x + padding.left, child.offset.y + padding.top),
                measured = child.measured,
            )
        }
        return MeasuredNode(node, total, children)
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
        if (cached.node.kind != newNode.kind || cached.children.size != newNode.children.size) return cached
        return MeasuredNode(
            node = newNode,
            size = cached.size,
            children = cached.children.mapIndexed { index, child ->
                PlacedChild(child.offset, rebind(child.measured, newNode.children[index]))
            },
        )
    }

    private inner class EngineScope : MeasureScope {
        override val density: Float get() = this@IncrementalLayoutEngine.density
        override val fontScale: Float get() = this@IncrementalLayoutEngine.fontScale
        override val textMeasurer: TextMeasurer get() = this@IncrementalLayoutEngine.textMeasurer

        override fun measure(child: UiNode, constraints: Constraints): MeasuredNode =
            this@IncrementalLayoutEngine.measure(child, constraints)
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
