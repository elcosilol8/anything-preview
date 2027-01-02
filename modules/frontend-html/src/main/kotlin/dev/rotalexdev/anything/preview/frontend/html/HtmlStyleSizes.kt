package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * `width`/`height` plus the `min-`/`max-` clamps, then the `width`/
 * `height` attribute fallback for axes CSS did not declare. The logical
 * `inline-size`/`block-size` family lands on the same axes first
 * (horizontal-tb mapping, like the logical insets; `writing-mode` is
 * not interpreted), so a physical declaration of the same axis wins,
 * the cascade map keeping no source order between the aliases. Fixed
 * sizes land provisionally; [applyBoxModel] rewrites them with the
 * box-sizing/min-max/aspect-ratio adjustment.
 */
internal fun HtmlConverter.applySizes(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    // Declaration order decides between aliases (`inline-size` vs
    // `width`, `min-inline-size` vs `min-width`): the cascade map
    // keeps first-offer order, and the later alias wins, as in CSS.
    val sizeProperties = mapOf(
        "inline-size" to true,
        "block-size" to false,
        "width" to true,
        "height" to false,
    )
    val constraintTargets = mapOf(
        "min-inline-size" to "min-width",
        "max-inline-size" to "max-width",
        "min-block-size" to "min-height",
        "max-block-size" to "max-height",
        "min-width" to "min-width",
        "max-width" to "max-width",
        "min-height" to "min-height",
        "max-height" to "max-height",
    )
    for (property in declarations.keys) {
        sizeProperties[property]?.let { applyDeclaredSize(draft, property, it, take, invalid) }
        constraintTargets[property]?.let { applySizeConstraint(draft, property, it, take, invalid) }
    }
    applyAttrSizeFallbacks(draft, declarations)
}

internal fun HtmlConverter.applyDeclaredSize(
    draft: NodeDraft,
    property: String,
    isWidth: Boolean,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val value = take(property) ?: return
    when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> if (size.value < 0.0) {
            invalid(property, value, "a length, percentage or sizing keyword")
        } else {
            setDeclaredSize(draft, isWidth, SizeSpec.Fixed(size.value), size.value)
        }
        is CssSize.Fraction -> if (size.value < 0.0) {
            invalid(property, value, "a length, percentage or sizing keyword")
        } else {
            val spec = if (size.value >= 1.0) SizeSpec.Fill else SizeSpec.Fraction(size.value)
            setDeclaredSize(draft, isWidth, spec, fixedDp = null)
        }
        is CssSize.Mixed ->
            setDeclaredSize(draft, isWidth, SizeSpec.Calc(size.fraction, size.dp), fixedDp = null)
        // `auto` keeps the axis auto-or-absent for aspect-ratio; a
        // sizing keyword is a definite wrap and clears the flag.
        CssSize.Auto -> setDeclaredSize(draft, isWidth, SizeSpec.Wrap, fixedDp = null, definite = false)
        CssSize.Wrap -> setDeclaredSize(draft, isWidth, SizeSpec.Wrap, fixedDp = null)
        null -> invalid(property, value, "a length, percentage or sizing keyword")
    }
}

/** Writes one axis' provisional spec; [definite] sizes clear auto-or-absent. */
internal fun setDeclaredSize(
    draft: NodeDraft,
    isWidth: Boolean,
    spec: SizeSpec,
    fixedDp: Double?,
    definite: Boolean = true,
) {
    // A later alias declaration replaces the earlier one whole: a
    // non-fixed spec clears any fixed dp the logical alias declared.
    if (isWidth) {
        draft.width = spec
        draft.declaredWidthDp = fixedDp
        draft.widthAutoOrAbsent = !definite
    } else {
        draft.height = spec
        draft.declaredHeightDp = fixedDp
        draft.heightAutoOrAbsent = !definite
    }
}

internal fun HtmlConverter.applySizeConstraint(
    draft: NodeDraft,
    property: String,
    target: String,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val value = take(property) ?: return
    // The no-constraint keywords are valid and simply declare nothing.
    if (isNoConstraintKeyword(property, value.trim().lowercase())) return
    // Percentages stay fractions of the containing block (shared
    // minWidth/maxWidth/... prop vocabulary, DimUnit.FRACTION);
    // resolving them against the viewport would invent a parent size.
    // Absolute clamps also land on the draft so applyBoxModel can
    // clamp a fixed spec the renderer would otherwise not clamp.
    when (val size = parseCssSize(value, viewport, draft.fontSizeDp)) {
        is CssSize.Dp -> if (size.value < 0.0) {
            invalid(property, value, "a non-negative length or percentage")
        } else {
            draft.props[camelCase(target)] = PropValue.Dim(size.value, DimUnit.DP)
            storeMinMaxDp(draft, target, size.value)
        }
        is CssSize.Fraction -> if (size.value < 0.0) {
            invalid(property, value, "a non-negative length or percentage")
        } else {
            draft.props[camelCase(target)] = PropValue.Dim(size.value, DimUnit.FRACTION)
        }
        is CssSize.Mixed -> draft.props[camelCase(target)] = size.toPropValue()!!
        else -> invalid(property, value, "a non-negative length or percentage")
    }
}

/** `max-*: none` and `min-*: auto` declare no constraint. */
internal fun isNoConstraintKeyword(property: String, keyword: String): Boolean {
    if (property.startsWith("max-")) return keyword == "none"
    if (property.startsWith("min-")) return keyword == "auto"
    return false
}

internal fun storeMinMaxDp(draft: NodeDraft, property: String, value: Double) {
    when (property) {
        "min-width" -> draft.minWidthDp = value
        "max-width" -> draft.maxWidthDp = value
        "min-height" -> draft.minHeightDp = value
        else -> draft.maxHeightDp = value
    }
}

/** Attribute sizes apply only on axes CSS did not declare at all. */
internal fun applyAttrSizeFallbacks(draft: NodeDraft, declarations: Map<String, String>) {
    if ("width" !in declarations && "inline-size" !in declarations && draft.attrWidth != null) {
        draft.width = draft.attrWidth
        (draft.attrWidth as? SizeSpec.Fixed)?.let {
            draft.declaredWidthDp = it.dp
            draft.widthAutoOrAbsent = false
        }
    }
    if ("height" !in declarations && "block-size" !in declarations && draft.attrHeight != null) {
        draft.height = draft.attrHeight
        (draft.attrHeight as? SizeSpec.Fixed)?.let {
            draft.declaredHeightDp = it.dp
            draft.heightAutoOrAbsent = false
        }
    }
}
