package dev.rotalexdev.anything.preview.app

import androidx.compose.ui.input.pointer.PointerIcon
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.render.Affine
import dev.rotalexdev.anything.preview.unified.render.PlacedNode
import dev.rotalexdev.anything.preview.unified.render.Point
import dev.rotalexdev.anything.preview.unified.render.transformAffine

/*
 * Interaction consumption for the IR / DisplayList surface: the typed
 * enum props the frontends already interpret (`cursor`,
 * `pointerEvents`, `userSelect`, `resize` — see the HTML frontend's
 * interaction CSS) become hit regions over the painted canvas.
 *
 * The DisplayList itself carries no interaction data (paint commands
 * only), so regions are derived from the renderer's placed tree,
 * whose bounds are the same layout the commands paint. Values are
 * the PascalCase enum entry names the IR stores (`Pointer`, `None`,
 * `Text`, `Both`, …); a frontend that never sets them gets the CSS
 * initial values, which is also the legacy behavior of this surface.
 *
 * Inheritance follows CSS: `cursor`, `pointer-events` and
 * `user-select` inherit, `resize` does not. A child may re-enable
 * hit testing under a `pointer-events: none` parent, exactly like a
 * browser.
 *
 * Transforms are hit-tested where they paint: each region carries
 * the accumulated paint transform (ancestors outer, own
 * `transformAffine` inner — the nesting the renderer emits), and
 * point/selection tests map the viewport point or rect back into
 * the region's untransformed layout space through its inverse. A
 * singular accumulated transform (`scale(0)` on the node or any
 * ancestor) collapses the subtree to a line/point with no local
 * space, so the region is not hittable and never selected, as in a
 * browser. Limits, declared: the SVG hit-testing values
 * (`visiblePainted`, `fill`, …) are approximated as hittable (the
 * surface has no fill/stroke geometry to test against), ancestor
 * clips are not tested (a transformed child painting outside a
 * clipping ancestor still hits there), selection is per text
 * region, not per character — the canvas paint has no glyph
 * positions to select within — and the overlay highlight/grip and
 * the resize drag delta still use untransformed bounds (only the
 * hit tests here are transform-aware).
 */

/**
 * One laid-out node as an interaction target, in viewport dp.
 * [path] is the child-index path from the IR root, which is how a
 * resize drag addresses the node for re-render. [text] is the node's
 * own selectable text (text kind, no text-bearing descendant), null
 * when the node contributes no text of its own. [bounds] is the
 * untransformed layout box; [transform] is the accumulated paint
 * transform (ancestors composed with the node's own), so the box
 * paints at `transform.apply(bounds)` and hit tests invert it.
 * Identity for untransformed subtrees, which keeps every existing
 * construction and call site behaving exactly as before.
 */
public data class InteractionRegion(
    public val path: List<Int>,
    public val nodeId: String?,
    public val kindId: String,
    public val bounds: Bounds,
    public val pointerEvents: String,
    public val userSelect: String,
    public val cursor: String,
    public val resize: String,
    public val text: String?,
    public val transform: Affine = Affine.IDENTITY,
) {
    /**
     * Inverse of [transform], computed once; null when singular.
     * Body property, so it stays out of equals/copy: it is fully
     * derived from [transform].
     */
    public val inverseTransform: Affine? by lazy { transform.inverseOrNull() }

    /** Axis-aligned hull of the painted box; the painted quad itself may be rotated. */
    public val paintedBounds: Bounds get() = transform.apply(bounds)

    /**
     * False for `pointer-events: none`, empty bounds, and a singular
     * accumulated transform; SVG values approximate to hittable.
     */
    public val hittable: Boolean
        get() = pointerEvents != "None" && !bounds.isEmpty && inverseTransform != null

    /**
     * Viewport point ([x], [y]) in this region's untransformed
     * layout space, or null when [transform] is singular.
     */
    public fun localPoint(x: Double, y: Double): Point? = inverseTransform?.apply(Point(x, y))

    /** True when the viewport point paints inside this region's box. */
    public fun containsPoint(x: Double, y: Double): Boolean {
        val local = localPoint(x, y) ?: return false
        return bounds.contains(local.x, local.y)
    }

    /** Selectable text: `none` opts out, `auto` keeps browser-default text selection. */
    public val selectable: Boolean get() = userSelect != "None" && !text.isNullOrEmpty()

    /** Resize axes from the `resize` keyword; block/inline assume horizontal writing. */
    public val resizeHorizontal: Boolean get() = resize in RESIZE_HORIZONTAL
    public val resizeVertical: Boolean get() = resize in RESIZE_VERTICAL
    public val resizable: Boolean get() = resizeHorizontal || resizeVertical

    private companion object {
        val RESIZE_HORIZONTAL = setOf("Both", "Horizontal", "Inline")
        val RESIZE_VERTICAL = setOf("Both", "Vertical", "Block")
    }
}

/**
 * Flattens [placedRoot] into regions in paint order (parent before
 * children, earlier siblings first), resolving inherited values.
 * The last region containing a point is therefore the topmost.
 * Each region's transform accumulates down the tree — accumulated
 * ancestor transform times the node's own `transformAffine` — the
 * same nesting paint emits, so a child of a rotated parent hit-tests
 * in the rotated frame even when it declares no transform itself.
 * [density]/[fontScale] must match the renderer's layout engine
 * (its defaults, used by the app, are 1f/1f) so `px`/`em` transform
 * components resolve to the affine that actually painted.
 */
public fun interactionRegions(
    placedRoot: PlacedNode,
    density: Float = 1f,
    fontScale: Float = 1f,
): List<InteractionRegion> {
    val regions = mutableListOf<InteractionRegion>()
    fun visit(placed: PlacedNode, path: List<Int>, inherited: Inherited, accumulated: Affine) {
        val props = placed.node.props
        val effective = Inherited(
            pointerEvents = props.enumName("pointerEvents") ?: inherited.pointerEvents,
            userSelect = props.enumName("userSelect") ?: inherited.userSelect,
            cursor = props.enumName("cursor") ?: inherited.cursor,
        )
        val own = placed.node.transformAffine(placed.bounds, density, fontScale)
        val transform = if (own == null) accumulated else accumulated * own
        regions += InteractionRegion(
            path = path,
            nodeId = placed.node.id,
            kindId = placed.node.kind.id,
            bounds = placed.bounds,
            pointerEvents = effective.pointerEvents,
            userSelect = effective.userSelect,
            cursor = effective.cursor,
            resize = effectiveResize(placed.node),
            text = placed.node.ownSelectableText(),
            transform = transform,
        )
        placed.children.forEachIndexed { index, child ->
            visit(child, path + index, effective, transform)
        }
    }
    visit(placedRoot, emptyList(), Inherited(), Affine.IDENTITY)
    return regions
}

/**
 * CSS `resize` only applies when `overflow` is not `visible` on
 * either axis (a visible axis computes to auto beside a non-visible
 * one), so the keyword is dropped without that gate. Frontends that
 * set `resize` without recording overflow get no handle, matching
 * the browser rule rather than inventing one.
 */
private fun effectiveResize(node: UiNode): String {
    val overflowX = node.props.string("overflowX") ?: node.props.string("overflow")
    val overflowY = node.props.string("overflowY") ?: node.props.string("overflow")
    val gated = listOfNotNull(overflowX, overflowY).any { it != "visible" }
    return if (gated) node.props.enumName("resize") ?: "None" else "None"
}

private data class Inherited(
    val pointerEvents: String = "Auto",
    val userSelect: String = "Auto",
    val cursor: String = "Auto",
)

/**
 * Own text only when no descendant carries text, so a selection
 * never counts the same glyphs twice through nested text nodes.
 */
private fun UiNode.ownSelectableText(): String? {
    if (kind != NodeKinds.Text) return null
    val own = props.string("text")?.takeIf { it.isNotEmpty() } ?: return null
    val descendantHasText = children.any { child ->
        child.walk().any { it.kind == NodeKinds.Text && !it.props.string("text").isNullOrEmpty() }
    }
    return if (descendantHasText) null else own
}

/**
 * Topmost hittable region at ([x], [y]) in viewport dp, or null.
 * The point is tested in each region's local (untransformed) space
 * through the inverse accumulated transform, so a rotated/scaled/
 * translated region hits where it paints and not where it laid out.
 * `pointer-events: none` and singular-transform regions are
 * skipped, so the hit falls through to whatever paints below —
 * including a hittable child of a none parent, which paints (and
 * therefore hits) above it.
 */
public fun hitRegion(regions: List<InteractionRegion>, x: Double, y: Double): InteractionRegion? =
    regions.lastOrNull { it.hittable && it.containsPoint(x, y) }

/**
 * Selectable regions intersecting [selection] (viewport dp), in
 * paint order. `user-select: none`, `pointer-events: none` and
 * singular-transform regions never contribute text. The selection
 * rect's corners are mapped into the region's local space through
 * the inverse transform — a parallelogram there, not a rect — and
 * tested against the layout box with a separating-axis test, so a
 * selection covering only the axis-aligned hull of a rotated region
 * does not select it.
 */
public fun selectedRegions(regions: List<InteractionRegion>, selection: Bounds): List<InteractionRegion> =
    regions.filter { region ->
        if (!region.selectable || region.pointerEvents == "None") return@filter false
        val inverse = region.inverseTransform ?: return@filter false
        val localQuad = listOf(
            inverse.apply(Point(selection.x, selection.y)),
            inverse.apply(Point(selection.right, selection.y)),
            inverse.apply(Point(selection.right, selection.bottom)),
            inverse.apply(Point(selection.x, selection.bottom)),
        )
        quadIntersectsBounds(localQuad, region.bounds)
    }

/**
 * Separating-axis intersection of a convex quad with an axis-aligned
 * box, interiors overlapping (touching edges do not intersect, as
 * [Bounds.intersects]). Axes: the box's two, plus the quad's two
 * distinct edge normals — a parallelogram from an affine inverse
 * needs no more.
 */
private fun quadIntersectsBounds(quad: List<Point>, bounds: Bounds): Boolean {
    val boxCorners = listOf(
        Point(bounds.x, bounds.y),
        Point(bounds.right, bounds.y),
        Point(bounds.right, bounds.bottom),
        Point(bounds.x, bounds.bottom),
    )
    val axes = mutableListOf(Point(1.0, 0.0), Point(0.0, 1.0))
    for (edge in 0..1) {
        val from = quad[edge]
        val to = quad[edge + 1]
        axes += Point(-(to.y - from.y), to.x - from.x)
    }
    return axes.all { axis ->
        if (axis.x == 0.0 && axis.y == 0.0) return@all true
        val quadProjection = quad.map { it.x * axis.x + it.y * axis.y }
        val boxProjection = boxCorners.map { it.x * axis.x + it.y * axis.y }
        quadProjection.min() < boxProjection.max() && boxProjection.min() < quadProjection.max()
    }
}

/** Selected text as copied: region texts in paint order, space-joined. */
public fun selectedText(regions: List<InteractionRegion>, selection: Bounds): String =
    selectedRegions(regions, selection).mapNotNull { it.text }.joinToString(" ")

/**
 * Resizable region whose bottom-right handle zone contains ([x], [y]):
 * the corner square of [handleDp] inside the region, topmost first,
 * tested in local space through the inverse transform — the handle
 * is the painted bottom-right corner, wherever rotation/scale put
 * it, and [handleDp] is measured in local dp, so the grip scales
 * with the region exactly as the painted grip does. A
 * `pointer-events: none` or singular-transform region has no
 * handle, as in a browser.
 */
public fun resizeHandleRegion(
    regions: List<InteractionRegion>,
    x: Double,
    y: Double,
    handleDp: Double = RESIZE_HANDLE_DP,
): InteractionRegion? = regions.lastOrNull { region ->
    if (!region.resizable || !region.hittable) return@lastOrNull false
    val local = region.localPoint(x, y) ?: return@lastOrNull false
    local.x in (region.bounds.right - handleDp)..region.bounds.right &&
        local.y in (region.bounds.bottom - handleDp)..region.bounds.bottom
}

public const val RESIZE_HANDLE_DP: Double = 18.0

/**
 * Compose pointer icon for a CSS `cursor` entry name. The common
 * Compose API (shared Android/desktop sources) offers only Default,
 * Hand, Text and Crosshair, so the remaining keywords map to the
 * nearest of those; `none`, `wait`, `not-allowed` and the resize
 * cursors have no common equivalent and fall back to Default —
 * declared, not silently claimed. On touch-only devices the icon
 * never shows; it applies to mouse/stylus hover.
 */
public fun cursorPointerIcon(cursor: String): PointerIcon = when (cursor) {
    "Pointer", "Alias", "Copy", "Grab", "Grabbing", "Move", "AllScroll",
    "ContextMenu", "Help",
    -> PointerIcon.Hand

    "Text", "VerticalText" -> PointerIcon.Text
    "Crosshair", "Cell" -> PointerIcon.Crosshair
    else -> PointerIcon.Default
}
