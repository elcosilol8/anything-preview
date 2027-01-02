package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.ir.Viewport

/*
 * The bounds pass: annotates an IR tree with the geometry layout computed,
 * so inspectors and renderers read [UiNode.bounds] from the same tree they
 * render instead of a side table. Two entry points, by where the geometry
 * comes from:
 *
 *  - [BoundsLayout.annotate] / [UiNode.withLayoutBounds] run the existing
 *    [LayoutEngine] (flex/stack/grid/inline-flow/multicol/leaf
 *    strategies) for a [Viewport] and copy every [PlacedNode]
 *    rectangle onto its node. This is the Compose
 *    path: the Compose IR carries padding/size/fill/weight in style and
 *    arrangement/alignment/gap in props, but no laid-out geometry.
 *  - [UiNode.withPromotedBounds] promotes geometry a frontend already laid
 *    out and recorded as a structured `bounds` prop (the XML path, whose
 *    own layout engine placed the tree) into the typed [UiNode.bounds]
 *    field, without recomputing anything.
 *
 * Honesty rules both paths share: a node inside a `visibility = gone`
 * container was never placed, so its bounds stay null instead of being
 * invented; the gone container itself keeps the rectangle it was placed
 * with. Bounds are dp in viewport coordinates, origin top-left.
 */

/**
 * Reusable bounds pass over the shared [LayoutEngine]: deterministic for a
 * given tree, registry, text measurer and viewport (the default measurer
 * is font-free, so results do not depend on the host machine).
 */
public class BoundsLayout(
    public val registry: LayoutRegistry = LayoutRegistry.defaults(),
    public val textMeasurer: TextMeasurer = DeterministicTextMeasurer(),
) {
    /**
     * Lays [root] out in [viewport] and returns a copy of the tree with
     * [UiNode.bounds] assigned from the placed rectangles, children in
     * document order. The root is measured with loose viewport constraints,
     * exactly as [LayoutEngine.layout] does: it fills the viewport only
     * when its style says so (`fillMaxSize` / match-parent), otherwise it
     * wraps its content at the origin. Existing bounds are recomputed, not
     * kept; a child a custom strategy did not place keeps its subtree with
     * bounds cleared rather than stale geometry from an earlier pass.
     * The viewport density/font scale feed dimension and text resolution.
     */
    public fun annotate(root: UiNode, viewport: Viewport): UiNode {
        val engine = LayoutEngine(
            registry = registry,
            textMeasurer = textMeasurer,
            density = viewport.density,
            fontScale = viewport.fontScale,
        )
        return engine.layout(root, viewport).toAnnotatedTree()
    }
}

/** One-shot [BoundsLayout.annotate] with the default registry and measurer. */
public fun UiNode.withLayoutBounds(viewport: Viewport): UiNode = BoundsLayout().annotate(this, viewport)

/**
 * This placed tree as an IR tree with [UiNode.bounds] copied from the
 * placed rectangles. Children keep document order and are matched to
 * placed children by node identity, so a strategy that drops or reorders
 * children cannot silently drop or reorder IR nodes: an unplaced child
 * keeps its subtree with bounds cleared.
 */
public fun PlacedNode.toAnnotatedTree(): UiNode = annotate(insideGone = false)

private fun PlacedNode.annotate(insideGone: Boolean): UiNode {
    val gone = node.isGone()
    val placedByChild = IdentityPlacedChildren(children)
    val annotatedChildren = node.children.map { child ->
        val placedChild = placedByChild.take(child)
        when {
            placedChild != null -> placedChild.annotate(insideGone = insideGone || gone)
            else -> child.withBoundsCleared()
        }
    }
    return node.copy(
        children = annotatedChildren,
        bounds = if (insideGone) null else bounds,
    )
}

/**
 * Promotes a structured `bounds` prop (`x`/`y`/`width`/`height` numbers in
 * dp, as the XML frontend records its placed geometry) into the typed
 * [UiNode.bounds] field, recursively. A node that already has typed bounds
 * keeps them; a malformed prop (missing, non-numeric or negative entries)
 * promotes nothing. Descendants of a `visibility = gone` container stay
 * null: they were never placed.
 */
public fun UiNode.withPromotedBounds(): UiNode = promote(insideGone = false)

private fun UiNode.promote(insideGone: Boolean): UiNode {
    val gone = isGone()
    return copy(
        children = children.map { it.promote(insideGone = insideGone || gone) },
        bounds = if (insideGone) null else bounds ?: propsBounds(),
    )
}

/** True when this node declares `visibility = gone` (enum or string prop). */
private fun UiNode.isGone(): Boolean = propEnum("visibility") == "gone"

/** The structured `bounds` prop as typed [Bounds], or null when absent/malformed. */
private fun UiNode.propsBounds(): Bounds? {
    val entries = props.map("bounds")
    fun number(key: String): Double? = (entries?.get(key) as? PropValue.Num)?.value
    val x = number("x")
    val y = number("y")
    val width = number("width")
    val height = number("height")
    if (x == null || y == null) return null
    if (width == null || height == null) return null
    return if (width < 0.0 || height < 0.0) null else Bounds(x, y, width, height)
}

/** This subtree with every bounds cleared (geometry unknown, never stale). */
private fun UiNode.withBoundsCleared(): UiNode = copy(children = children.map { it.withBoundsCleared() }, bounds = null)

/** Placed children consumable by original-node identity, first match wins. */
private class IdentityPlacedChildren(placed: List<PlacedNode>) {
    private val remaining: MutableList<PlacedNode> = placed.toMutableList()

    fun take(child: UiNode): PlacedNode? {
        val index = remaining.indexOfFirst { it.node === child }
        return if (index >= 0) remaining.removeAt(index) else null
    }
}
