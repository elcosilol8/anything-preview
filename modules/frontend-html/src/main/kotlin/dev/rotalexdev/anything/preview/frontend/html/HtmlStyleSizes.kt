package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * `width`/`height` plus the `min-`/`max-` clamps, then the `width`/
 * `height` attribute fallback for axes CSS did not declare. Fixed sizes
 * land provisionally; [applyBoxModel] rewrites them with the
 * box-sizing/min-max/aspect-ratio adjustment.
 */
internal fun HtmlConverter.applySizes(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    for ((property, isWidth) in listOf("width" to true, "height" to false)) {
        applyDeclaredSize(draft, property, isWidth, take, invalid)
    }
    for (property in listOf("min-width", "max-width", "min-height", "max-height")) {
        applySizeConstraint(draft, property, take, invalid)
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
    if (isWidth) {
        draft.width = spec
        if (fixedDp != null) draft.declaredWidthDp = fixedDp
        if (definite) draft.widthAutoOrAbsent = false
    } else {
        draft.height = spec
        if (fixedDp != null) draft.declaredHeightDp = fixedDp
        if (definite) draft.heightAutoOrAbsent = false
    }
}

internal fun HtmlConverter.applySizeConstraint(
    draft: NodeDraft,
    property: String,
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
            draft.props[camelCase(property)] = PropValue.Dim(size.value, DimUnit.DP)
            storeMinMaxDp(draft, property, size.value)
        }
        is CssSize.Fraction -> if (size.value < 0.0) {
            invalid(property, value, "a non-negative length or percentage")
        } else {
            draft.props[camelCase(property)] = PropValue.Dim(size.value, DimUnit.FRACTION)
        }
        is CssSize.Mixed -> draft.props[camelCase(property)] = size.toPropValue()!!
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
    if ("width" !in declarations && draft.attrWidth != null) {
        draft.width = draft.attrWidth
        (draft.attrWidth as? SizeSpec.Fixed)?.let {
            draft.declaredWidthDp = it.dp
            draft.widthAutoOrAbsent = false
        }
    }
    if ("height" !in declarations && draft.attrHeight != null) {
        draft.height = draft.attrHeight
        (draft.attrHeight as? SizeSpec.Fixed)?.let {
            draft.declaredHeightDp = it.dp
            draft.heightAutoOrAbsent = false
        }
    }
}
