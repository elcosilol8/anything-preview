package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * Container-query context for one element's children, derived after
 * the element's own cascade and [applyCss] — the first moment its
 * declared size, padding, border, margins and `container-type` are all
 * known. The converter does not lay out before cascading (layout is a
 * later renderer pass over the IR), so a query container's size here
 * is the size the converter itself computes for that ancestor, not a
 * laid-out measurement:
 *
 * - a fixed declared size, with `box-sizing`/min/max/aspect-ratio
 *   already folded in by [applyBoxModel], minus padding and border
 *   (queries measure the content box);
 * - a percentage/`calc()`/fill size resolved against the containing
 *   block's computed content size, recursively up to the viewport;
 * - an auto width on a block-level box stretched to the containing
 *   block minus margins (also under a flex-column parent, the cross
 *   axis), which is what block layout does with it;
 * - size containment (`container-type: size`/`inline-size`, or
 *   `contain: size`/`inline-size`/`strict`): contents do not size the
 *   box, so an otherwise content-sized axis collapses to a zero
 *   content size instead of staying unknown. A block-level
 *   `inline-size` container still stretches in width — that width
 *   comes from the containing block, not from its contents.
 *
 * Declared approximations, where the axis stays undetermined (null)
 * and features reading it simply do not match: content-sized axes
 * without containment (auto height, inline/shrink-to-fit width),
 * flex-row/grid item sizing and `flex-grow` distribution, percentage
 * min/max clamps, absolutely positioned boxes without a declared
 * size, and any containing block whose own size was undetermined.
 * The same computed content size is the containing block offered to
 * the children, so percentage sizes below resolve against it too.
 */
internal fun InheritedStyle.withContainerContext(draft: NodeDraft, parent: InheritedStyle): InheritedStyle {
    val size = computedContentSize(draft, parent)
    val type = (draft.props["containerType"] as? PropValue.EnumVal)?.name
    val containers = if (type == "Size" || type == "InlineSize") {
        parent.containers + QueryContainer(
            names = containerNames(draft),
            type = if (type == "Size") "size" else "inline-size",
            widthDp = size.first,
            heightDp = size.second,
        )
    } else {
        parent.containers
    }
    return copy(
        containers = containers,
        containingWidthDp = size.first,
        containingHeightDp = size.second,
        parentDisplay = parentDisplayOf(draft),
    )
}

/** Declared `container-name` idents; `none`/undeclared means unnamed. */
private fun containerNames(draft: NodeDraft): List<String> = (draft.props["containerName"] as? PropValue.ListVal)?.items
    ?.filterIsInstance<PropValue.Str>()
    ?.map { it.value }
    ?: emptyList()

/**
 * The formatting context this element offers its children, for the
 * stretch rule: `flex-column` stretches block-level children on the
 * cross axis; flex-row and grid size items from content/tracks.
 */
private fun parentDisplayOf(draft: NodeDraft): String? {
    val display = (draft.props["display"] as? PropValue.Str)?.value ?: return null
    if (display !in setOf("flex", "inline-flex")) return display
    val direction = (draft.props["flexDirection"] as? PropValue.Str)?.value ?: "row"
    return if (direction.startsWith("column")) "flex-column" else "flex-row"
}

/** Content-box (width, height) the converter computes for [draft]; see file KDoc. */
private fun computedContentSize(draft: NodeDraft, parent: InheritedStyle): Pair<Double?, Double?> {
    val padding = draft.padding ?: Insets.ZERO
    val margin = draft.margin ?: Insets.ZERO
    val containedInline = hasSizeContainment(draft, inline = true)
    val containedBlock = hasSizeContainment(draft, inline = false)
    var width = axisContentSize(
        spec = draft.width,
        containingDp = parent.containingWidthDp,
        extrasDp = padding.left + padding.right + (draft.borderHorizontalDp ?: 0.0),
        marginsDp = margin.left + margin.right,
        // Only an auto/absent width stretches; fit-content shrinks.
        stretch = draft.widthAutoOrAbsent && stretchesInWidth(draft, parent),
        contained = containedInline,
        minDp = draft.minWidthDp,
        maxDp = draft.maxWidthDp,
    )
    var height = axisContentSize(
        spec = draft.height,
        containingDp = parent.containingHeightDp,
        extrasDp = padding.top + padding.bottom + (draft.borderVerticalDp ?: 0.0),
        marginsDp = margin.top + margin.bottom,
        stretch = false,
        contained = containedBlock,
        minDp = draft.minHeightDp,
        maxDp = draft.maxHeightDp,
    )
    // A declared aspect-ratio ties the axes: derive the undetermined
    // one from the determined one (content-box approximation).
    val ratio = (draft.props["aspectRatio"] as? PropValue.Num)?.value
    if (ratio != null && ratio > 0.0) {
        if (width != null && height == null) height = width / ratio
        if (height != null && width == null) width = height * ratio
    }
    return width to height
}

/**
 * One axis of [computedContentSize]. [spec] is the border-box spec
 * [applyBoxModel] produced, so padding/border [extrasDp] come back
 * off to reach the content box queries measure.
 */
private fun axisContentSize(
    spec: SizeSpec?,
    containingDp: Double?,
    extrasDp: Double,
    marginsDp: Double,
    stretch: Boolean,
    contained: Boolean,
    minDp: Double?,
    maxDp: Double?,
): Double? {
    val borderBox = when (spec) {
        is SizeSpec.Fixed -> spec.dp
        // Fill is a declared 100%: margins overflow, not subtract.
        SizeSpec.Fill -> containingDp
        is SizeSpec.Fraction -> containingDp?.times(spec.fraction)
        is SizeSpec.Calc -> containingDp?.let { spec.resolve(it) }
        SizeSpec.Wrap, null -> when {
            stretch -> containingDp?.minus(marginsDp)
            // Size containment: contents contribute nothing, so a
            // content-sized axis is exactly its padding and border.
            contained -> extrasDp
            else -> null
        }
    } ?: return null
    // A fixed spec was already clamped on the declared box by
    // applyBoxModel; percentage/fill/stretch sizes clamp here, on the
    // content box (declared min/max plus the extras around it).
    val clamped = if (spec is SizeSpec.Fixed) {
        borderBox
    } else {
        clampSize(borderBox, minDp?.plus(extrasDp), maxDp?.plus(extrasDp))
    }
    return (clamped - extrasDp).coerceAtLeast(0.0)
}

/**
 * Block-level boxes stretch to the containing block width in normal
 * flow and as flex-column cross-axis items (unless `align-self`
 * opts out); inline-level, flex-row/grid items and absolutely
 * positioned boxes shrink to fit instead.
 */
private fun stretchesInWidth(draft: NodeDraft, parent: InheritedStyle): Boolean {
    if ((draft.props["inline"] as? PropValue.Bool)?.value == true) return false
    val position = (draft.props["position"] as? PropValue.Str)?.value?.trim()?.lowercase()
    if (position == "absolute" || position == "fixed") return false
    return when (parent.parentDisplay) {
        "flex-row", "grid", "inline-grid", "inline-flex" -> false
        "flex-column" -> {
            val alignSelf = (draft.props["alignSelf"] as? PropValue.Str)?.value?.trim()?.lowercase()
            alignSelf == null || alignSelf == "stretch" || alignSelf == "auto"
        }
        else -> true
    }
}

/**
 * Size containment on one axis, from `container-type` or the expanded
 * `contain` list (`strict` already expanded to include `size`).
 */
private fun hasSizeContainment(draft: NodeDraft, inline: Boolean): Boolean {
    val type = (draft.props["containerType"] as? PropValue.EnumVal)?.name
    if (type == "Size") return true
    if (type == "InlineSize" && inline) return true
    val contain = (draft.props["contain"] as? PropValue.ListVal)?.items
        ?.filterIsInstance<PropValue.EnumVal>()
        ?.map { it.name }
        ?: emptyList()
    return "Size" in contain || (inline && "InlineSize" in contain)
}
