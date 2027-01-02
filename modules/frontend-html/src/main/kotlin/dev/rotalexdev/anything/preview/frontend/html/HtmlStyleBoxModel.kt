package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SizeSpec

/**
 * Final box-model pass, after padding/border/sizes/align-self are known.
 *
 * The renderer's size spec is the border-box total (padding deflates
 * the content box inside it), so:
 * - `box-sizing: border-box`: the declared fixed size already is the
 *   spec, padding and border inside it; the spec only grows when
 *   padding+border alone exceed the declared size (content floors at
 *   zero, as in CSS).
 * - `content-box` (the default): the spec is declared + padding +
 *   border on that axis, so the content keeps the declared size.
 * Percentage/fill/wrap sizes cannot absorb padding into a spec and
 * pass through unchanged; the typed `boxSizing` prop still records
 * the declaration.
 *
 * Absolute min/max clamps apply to the declared box before that
 * adjustment (min wins over max, per spec); percentage clamps stay
 * fraction props. `aspect-ratio` records a typed `aspectRatio` number
 * and derives the missing axis when the other is a fixed size and this
 * axis is auto/absent — with neither axis fixed there is nothing
 * honest to derive, the prop alone is declared.
 *
 * Horizontal auto margins center a definite-width box: both sides
 * auto sets `marginAuto` (inline-flow centering) and, unless the
 * author declared `align-self`, `alignSelf=center` for block/flex
 * parents; a single auto side pushes to the opposite edge
 * (`margin-left:auto` → alignSelf=end).
 */
internal fun HtmlConverter.applyBoxModel(
    draft: NodeDraft,
    declarations: Map<String, String>,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    val borderBox = applyBoxSizing(draft, take, invalid)
    val ratio = applyAspectRatio(draft, take, invalid)
    deriveBoxModelSizes(draft, borderBox, ratio)
    applyAutoMargins(draft, declarations)
}

/** Records the `boxSizing` prop; true only for `border-box`. */
internal fun applyBoxSizing(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Boolean {
    var borderBox = false
    take("box-sizing")?.let { value ->
        when (value.trim().lowercase()) {
            "border-box" -> {
                borderBox = true
                draft.props["boxSizing"] = PropValue.EnumVal("BoxSizing", "BorderBox")
            }
            "content-box" -> draft.props["boxSizing"] = PropValue.EnumVal("BoxSizing", "ContentBox")
            else -> invalid("box-sizing", value, "content-box or border-box")
        }
    }
    return borderBox
}

/** Records the `aspectRatio` prop; the parsed ratio, or null. */
internal fun applyAspectRatio(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
): Double? {
    var ratio: Double? = null
    take("aspect-ratio")?.let { value ->
        ratio = parseAspectRatio(value)
        when {
            ratio != null -> draft.props["aspectRatio"] = PropValue.Num(ratio)
            value.trim().lowercase() == "auto" -> Unit
            else -> invalid("aspect-ratio", value, "auto, a positive number, or a width/height ratio")
        }
    }
    return ratio
}

/** Clamps [value] to the absolute min/max; min wins over max, per spec. */
internal fun clampSize(value: Double, min: Double?, max: Double?): Double {
    var result = value
    if (max != null) result = minOf(result, max)
    if (min != null) result = maxOf(result, min)
    return result
}

/**
 * Clamps the declared fixed sizes, derives a missing axis from the
 * aspect ratio, and writes the final specs with padding/border folded
 * in per box-sizing.
 */
internal fun deriveBoxModelSizes(draft: NodeDraft, borderBox: Boolean, ratio: Double?) {
    val declaredWidth = draft.declaredWidthDp?.let { clampSize(it, draft.minWidthDp, draft.maxWidthDp) }
    val declaredHeight = draft.declaredHeightDp?.let { clampSize(it, draft.minHeightDp, draft.maxHeightDp) }
    val (widthDp, heightDp) = deriveAspectAxis(draft, ratio, declaredWidth, declaredHeight)
    val padding = draft.padding ?: Insets.ZERO
    val border = borderAxisDp(draft)
    widthDp?.let { draft.width = boxModelSpec(it, padding.left + padding.right + border, borderBox) }
    heightDp?.let { draft.height = boxModelSpec(it, padding.top + padding.bottom + border, borderBox) }
    // A calc() size under content-box grows by the extras on its dp
    // component; border-box already declares the total.
    if (!borderBox) {
        (draft.width as? SizeSpec.Calc)?.let {
            draft.width = it.copy(dp = it.dp + padding.left + padding.right + border)
        }
        (draft.height as? SizeSpec.Calc)?.let {
            draft.height = it.copy(dp = it.dp + padding.top + padding.bottom + border)
        }
    }
}

/** The missing axis from the ratio, when this axis is auto/absent. */
internal fun deriveAspectAxis(
    draft: NodeDraft,
    ratio: Double?,
    widthDp: Double?,
    heightDp: Double?,
): Pair<Double?, Double?> {
    if (ratio == null) return widthDp to heightDp
    if (widthDp != null && heightDp == null && draft.heightAutoOrAbsent) {
        return widthDp to clampSize(widthDp / ratio, draft.minHeightDp, draft.maxHeightDp)
    }
    if (heightDp != null && widthDp == null && draft.widthAutoOrAbsent) {
        return clampSize(heightDp * ratio, draft.minWidthDp, draft.maxWidthDp) to heightDp
    }
    return widthDp to heightDp
}

/** Border-box keeps the declared total; content-box adds the extras. */
internal fun boxModelSpec(declared: Double, extras: Double, borderBox: Boolean): SizeSpec =
    SizeSpec.Fixed(if (borderBox) maxOf(declared, extras) else declared + extras)

/** Horizontal auto margins, unless the author declared `align-self`. */
internal fun applyAutoMargins(draft: NodeDraft, declarations: Map<String, String>) {
    val definiteWidth = draft.width is SizeSpec.Fixed ||
        draft.width is SizeSpec.Fraction ||
        draft.width is SizeSpec.Calc
    if (draft.marginLeftAuto && draft.marginRightAuto) {
        draft.props["marginAuto"] = PropValue.Bool(true)
        if (definiteWidth && "align-self" !in declarations) {
            draft.props["alignSelf"] = PropValue.Str("center")
        }
    } else if (definiteWidth && "align-self" !in declarations) {
        if (draft.marginLeftAuto) draft.props["alignSelf"] = PropValue.Str("end")
        if (draft.marginRightAuto) draft.props["alignSelf"] = PropValue.Str("start")
    }
}

/** `16/9`, `16 / 9`, `1.5`, `auto 16/9` → width/height ratio; null otherwise. */
internal fun parseAspectRatio(value: String): Double? {
    val tokens = splitValueTokens(value.trim().lowercase()).filter { it != "auto" }
    val joined = tokens.joinToString("")
    val parts = joined.split('/')
    val ratio = when (parts.size) {
        1 -> parseCssNumber(parts[0])
        2 -> {
            val width = parseCssNumber(parts[0]) ?: return null
            val height = parseCssNumber(parts[1]) ?: return null
            if (height == 0.0) return null
            width / height
        }
        else -> return null
    }
    return ratio?.takeIf { it > 0.0 && it.isFinite() }
}

/** Both border sides on one axis, mirroring NodeDraft.border()'s defaults. */
internal fun borderAxisDp(draft: NodeDraft): Double {
    if (draft.borderStyle == "none" || draft.borderStyle == "hidden") return 0.0
    if (draft.borderColor == null && draft.borderWidth == null && draft.borderStyle == null) return 0.0
    val width = draft.borderWidth ?: if (draft.borderStyle != null) 3.0 else 1.0
    return width * 2.0
}
