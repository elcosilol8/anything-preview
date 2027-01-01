package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Insets
import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.UiNode

/*
 * The prop vocabulary layout and paint read from IR nodes, in one place.
 *
 * Frontends emit kind-specific attributes as props; render cannot know every
 * frontend's spelling, so it defines a small shared vocabulary and accepts
 * the obvious aliases. A frontend that wants first-class rendering emits
 * these keys (the unified frontends do); anything else is preserved in the
 * tree untouched and simply does not affect layout/paint.
 *
 * | Key | Type | Meaning |
 * |---|---|---|
 * | `text` (alias `label`, `title`) | Str | text content / control label |
 * | `hint` (alias `placeholder`) | Str | text-field placeholder |
 * | `fontSize` | Num/Dim(sp) | text size |
 * | `color` | Color | text/icon tint |
 * | `bold`, `italic` | Bool | text style |
 * | `maxLines`, `ellipsis` | Num, Bool | text truncation |
 * | `textAlign` | EnumVal/Str | start/center/end |
 * | `src` | Ref/Str | image/icon source |
 * | `contentScale` | EnumVal/Str | fit/crop/stretch/inside/none |
 * | `checked` | Bool | checkbox/switch/radio state |
 * | `progress` | Num 0..1 | progress/slider fraction |
 * | `layout` | Str | layout strategy id override (see [LayoutRegistry]) |
 * | `gap` (alias `spacing`) | Num/Dim | flex/grid gap between children |
 * | `arrangement` | EnumVal/Str | flex main-axis distribution |
 * | `alignment` | EnumVal/Str | flex cross-axis / stack alignment |
 * | `wrap` | Bool | flex line wrapping |
 * | `columns`, `columnSpan`, `rowSpan` | Num | grid placement |
 * | `alignSelf` | EnumVal/Str | per-child stack/flex alignment override |
 * | `inline` | Bool | inline-level child inside an `inline-flow` container |
 * | `lineBreak` | Bool | forced line break inside `inline-flow` (`<br>`) |
 * | `verticalAlign` | EnumVal/Str | line-box alignment: baseline/top/middle/bottom/sub/super |
 * | `lineHeight` | Num/Dim | text line height in dp (unitless CSS multipliers resolve in the frontend) |
 * | `clip` | Bool | clip children to node bounds |
 * | `width`/`height` props | Num/Dim | intrinsic size hint for leaves |
 * | `minWidth`/`maxWidth`/`minHeight`/`maxHeight` | Num/Dim | own size limits, applied by
 * [LayoutEngine] on every node (QML aliases `layoutMinimumWidth`/`layoutMaximumWidth`/
 * `layoutMinimumHeight`/`layoutMaximumHeight`, from `Layout.minimumWidth` etc.) |
 * | `anchors` | MapVal | QML anchors against the parent (`fill`/`centerIn`/`left`/`right`/
 * `top`/`bottom`/`horizontalCenter`/`verticalCenter` = `parent…` strings,
 * `margins`/`leftMargin`/… numbers); resolved by the stack strategy |
 * | `layoutAlignment` | EnumVal/Str | QML `Layout.alignment` (`Qt.AlignCenter`, …; combined
 * flags arrive as `layoutAlignmentExpression`); acts as `alignSelf` when none is declared |
 * | `visibility` | EnumVal/Str | `gone` subtree was never placed: bounds stay null |
 * | `bounds` | MapVal | frontend-placed x/y/width/height in dp, promoted by the bounds pass |
 *
 * Sizes that both frontends share (padding, margin, background, corner,
 * alpha, border, width/height spec, weight) live in `Style`, not props.
 */

/** String prop, or null when absent / not a string. */
public fun UiNode.propString(key: String): String? = props.string(key)

/** First present string among [keys] (alias resolution). */
public fun UiNode.propString(vararg keys: String): String? {
    for (key in keys) props.string(key)?.let { return it }
    return null
}

/** Boolean prop, or null when absent / not a boolean. */
public fun UiNode.propBool(key: String): Boolean? = props.bool(key)

/**
 * Numeric prop in dp: reads [PropValue.Num] directly and [PropValue.Dim]
 * resolved through [density]/[fontScale] (fractions resolve to null here;
 * layout handles those through `SizeSpec`).
 */
public fun UiNode.propDp(key: String, density: Float = 1f, fontScale: Float = 1f): Double? =
    props.double(key) ?: props.dimDp(key, density, fontScale)

/** First present numeric prop among [keys], in dp. */
public fun UiNode.propDp(vararg keys: String, density: Float = 1f, fontScale: Float = 1f): Double? {
    for (key in keys) propDp(key, density, fontScale)?.let { return it }
    return null
}

/** Color prop as paint [Argb], or null. */
public fun UiNode.propColor(key: String): Argb? = props.color(key)?.toArgb()

/**
 * Enum-like prop normalized for comparison: the constant name of an
 * [PropValue.EnumVal] or a plain string, lowercased with `-`/`_`/spaces
 * removed, so `SpaceBetween`, `space-between` and `space_between` all
 * compare equal. Null when absent.
 */
public fun UiNode.propEnum(key: String): String? {
    val raw = props.enumName(key) ?: props.string(key) ?: return null
    return raw.lowercase().filter { it.isLetterOrDigit() }
}

/** Text content of a node: `text`, falling back to `label`/`title`/semantics label. */
public fun UiNode.textContent(): String? = propString("text", "label", "title") ?: semantics.label

/** Padding from style, zero when unspecified. */
public val UiNode.paddingInsets: Insets get() = style.padding ?: Insets.ZERO

/** Margin from style, zero when unspecified. */
public val UiNode.marginInsets: Insets get() = style.margin ?: Insets.ZERO

/** Flex weight from style or the `weight` prop; 0 means unweighted. */
public fun UiNode.flexWeight(): Double = style.weight?.toDouble() ?: propDp("weight")?.coerceAtLeast(0.0) ?: 0.0

/**
 * Own minimum size on one axis in dp: `minWidth`/`minHeight`, falling back
 * to the QML `Layout.minimumWidth` spelling the frontend records as
 * `layoutMinimumWidth`/`layoutMinimumHeight`. Num and Dim both read
 * (Dim through [density]/[fontScale]; a fraction Dim has no absolute size
 * and reads as absent). Negative values clamp to 0.
 */
internal fun UiNode.minSizeProp(horizontal: Boolean, density: Float, fontScale: Float): Double? = if (horizontal) {
    propDp("minWidth", "layoutMinimumWidth", density = density, fontScale = fontScale)
} else {
    propDp("minHeight", "layoutMinimumHeight", density = density, fontScale = fontScale)
}?.coerceAtLeast(0.0)

/** Own maximum size on one axis in dp; see [minSizeProp] for the spellings. */
internal fun UiNode.maxSizeProp(horizontal: Boolean, density: Float, fontScale: Float): Double? = if (horizontal) {
    propDp("maxWidth", "layoutMaximumWidth", density = density, fontScale = fontScale)
} else {
    propDp("maxHeight", "layoutMaximumHeight", density = density, fontScale = fontScale)
}?.coerceAtLeast(0.0)
