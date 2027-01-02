package dev.rotalexdev.anything.preview.app

import androidx.compose.ui.input.pointer.PointerIcon
import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import dev.rotalexdev.anything.preview.unified.render.PlacedNode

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
 * browser. Limits, declared: the SVG hit-testing values
 * (`visiblePainted`, `fill`, …) are approximated as hittable (the
 * surface has no fill/stroke geometry to test against), transforms
 * are not inverted for hit testing (bounds are the untransformed
 * layout box, as in the inspector), and selection is per text
 * region, not per character — the canvas paint has no glyph
 * positions to select within.
 */

/**
 * One laid-out node as an interaction target, in viewport dp.
 * [path] is the child-index path from the IR root, which is how a
 * resize drag addresses the node for re-render. [text] is the node's
 * own selectable text (text kind, no text-bearing descendant), null
 * when the node contributes no text of its own.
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
) {
    /** False only for `pointer-events: none`; SVG values approximate to hittable. */
    public val hittable: Boolean get() = pointerEvents != "None" && !bounds.isEmpty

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
 */
public fun interactionRegions(placedRoot: PlacedNode): List<InteractionRegion> {
    val regions = mutableListOf<InteractionRegion>()
    fun visit(placed: PlacedNode, path: List<Int>, inherited: Inherited) {
        val props = placed.node.props
        val effective = Inherited(
            pointerEvents = props.enumName("pointerEvents") ?: inherited.pointerEvents,
            userSelect = props.enumName("userSelect") ?: inherited.userSelect,
            cursor = props.enumName("cursor") ?: inherited.cursor,
        )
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
        )
        placed.children.forEachIndexed { index, child -> visit(child, path + index, effective) }
    }
    visit(placedRoot, emptyList(), Inherited())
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
 * `pointer-events: none` regions are skipped, so the hit falls
 * through to whatever paints below — including a hittable child of
 * a none parent, which paints (and therefore hits) above it.
 */
public fun hitRegion(regions: List<InteractionRegion>, x: Double, y: Double): InteractionRegion? =
    regions.lastOrNull { it.hittable && it.bounds.contains(x, y) }

/**
 * Selectable regions intersecting [selection] (viewport dp), in
 * paint order. `user-select: none` and `pointer-events: none`
 * regions never contribute text.
 */
public fun selectedRegions(regions: List<InteractionRegion>, selection: Bounds): List<InteractionRegion> =
    regions.filter {
        it.selectable && it.pointerEvents != "None" && it.bounds.intersects(selection)
    }

/** Selected text as copied: region texts in paint order, space-joined. */
public fun selectedText(regions: List<InteractionRegion>, selection: Bounds): String =
    selectedRegions(regions, selection).mapNotNull { it.text }.joinToString(" ")

/**
 * Resizable region whose bottom-right handle zone contains ([x], [y]):
 * the corner square of [handleDp] inside the region, topmost first.
 * A `pointer-events: none` region has no handle, as in a browser.
 */
public fun resizeHandleRegion(
    regions: List<InteractionRegion>,
    x: Double,
    y: Double,
    handleDp: Double = RESIZE_HANDLE_DP,
): InteractionRegion? = regions.lastOrNull { region ->
    region.resizable && region.hittable &&
        x in (region.bounds.right - handleDp)..region.bounds.right &&
        y in (region.bounds.bottom - handleDp)..region.bounds.bottom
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
