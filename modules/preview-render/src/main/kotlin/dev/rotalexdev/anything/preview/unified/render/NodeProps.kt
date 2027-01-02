package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.DimUnit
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
 * | `columns`/`columnCount`, `rows`/`rowCount` | Num | declared grid track counts |
 * | `columnSpan`/`gridColumnSpan`, `rowSpan`/`gridRowSpan` | Num | grid item spans |
 * | `gridColumnStart`, `gridRowStart` | Num | CSS grid start lines (1-based;
 * negative counts back from the last declared line) |
 * | `gridColumn`, `gridRow` | Num | XAML `Grid.Column`/`Grid.Row` cell
 * indexes (0-based; the CSS raw strings of the same name are not numeric
 * and never reach placement) |
 * | `gridAutoFlow` (alias `autoFlow`) | Str | `row`/`column`, optionally
 * `dense` (`row dense`, `column dense`, bare `dense` = row dense) |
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
 * | `flexShrink`, `flexBasis` | Num, Num/Dim/Str | CSS flex item shrink factor (declared; HTML seeds the CSS initial 1)
 * and main-size base (length, fraction of the container main size, or
 * `auto`/`content`); resolved by the flex strategy |
 * | `position` | Str | CSS positioning: `static`/`relative`/`sticky` stay
 * in flow (relative shifts by its offsets; sticky has no scroll offset in
 * a preview, so it keeps its static position and its offsets act as the
 * stick thresholds they are, not as a shift), `absolute` leaves the flow
 * and places against its containing block — the padding box of the
 * nearest positioned ancestor, or the viewport (initial containing
 * block) when there is none — and `fixed` leaves the flow and places
 * against the viewport. A standalone `measure` without a viewport
 * resolves both against the measured root's box instead, declared.
 * Transformed/filtered ancestors also form containing blocks in CSS;
 * the IR carries no such flag, so only positioned ancestors count here |
 * | `top`/`right`/`bottom`/`left` | Dim | positioning offsets; a fraction
 * Dim resolves against the containing block extent on that axis |
 * | `anchors` | MapVal | QML anchors (`fill`/`centerIn`/`left`/`right`/
 * `top`/`bottom`/`horizontalCenter`/`verticalCenter`/`baseline` =
 * `parent…` or `<siblingId>.<line>` strings,
 * `margins`/`leftMargin`/…/`horizontalCenterOffset` numbers); resolved by
 * the stack strategy, siblings in dependency order |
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
 * (Dim through [density]/[fontScale]); a fraction Dim is a percentage of
 * [basis] (the containing block extent the parent offered on that axis,
 * CSS `min-width: 50%`) and reads as absent when [basis] is unbounded.
 * Negative values clamp to 0.
 */
internal fun UiNode.minSizeProp(
    horizontal: Boolean,
    density: Float,
    fontScale: Float,
    basis: Double = Double.POSITIVE_INFINITY,
): Double? = sizeLimitProp(horizontal, minimum = true, density, fontScale, basis)

/** Own maximum size on one axis in dp; see [minSizeProp] for the spellings. */
internal fun UiNode.maxSizeProp(
    horizontal: Boolean,
    density: Float,
    fontScale: Float,
    basis: Double = Double.POSITIVE_INFINITY,
): Double? = sizeLimitProp(horizontal, minimum = false, density, fontScale, basis)

private fun UiNode.sizeLimitProp(
    horizontal: Boolean,
    minimum: Boolean,
    density: Float,
    fontScale: Float,
    basis: Double,
): Double? {
    val keys = when {
        horizontal && minimum -> arrayOf("minWidth", "layoutMinimumWidth")
        horizontal -> arrayOf("maxWidth", "layoutMaximumWidth")
        minimum -> arrayOf("minHeight", "layoutMinimumHeight")
        else -> arrayOf("maxHeight", "layoutMaximumHeight")
    }
    for (key in keys) {
        resolveDimProp(key, density, fontScale, basis)?.let { return it.coerceAtLeast(0.0) }
    }
    return null
}

/**
 * One numeric prop in dp where a fraction Dim resolves against [basis]
 * (percentage of the containing block); null when absent, unreadable, or
 * a fraction without a finite [basis] to resolve against.
 */
internal fun UiNode.resolveDimProp(key: String, density: Float, fontScale: Float, basis: Double): Double? =
    when (val value = props[key]) {
        is PropValue.Num -> value.value
        is PropValue.Dim -> if (value.unit == DimUnit.FRACTION) {
            if (basis.isFinite()) value.value * basis else null
        } else {
            value.toDp(density, fontScale)
        }
        else -> null
    }

/**
 * CSS `flex-shrink` factor. Undeclared means 0 here, not the CSS initial
 * 1: the shared flex strategy also lays out Compose/XML rows, whose
 * children overflow instead of shrinking. The HTML frontend seeds the
 * CSS initial value on flex items, so CSS shrink still applies by
 * default there; a declared `flexBasis` alone implies shrink 1.
 */
internal fun UiNode.flexShrink(): Double =
    (propDp("flexShrink") ?: if ("flexBasis" in props) 1.0 else 0.0).coerceAtLeast(0.0)

/**
 * CSS `flex-basis` as a definite main size in dp: a length, or a fraction
 * of [containerMain]. Null for `auto`/`content`/sizing keywords and when
 * undeclared — the item's own size spec / intrinsic size is the base then.
 */
internal fun UiNode.flexBasisDp(containerMain: Double, density: Float, fontScale: Float): Double? =
    resolveDimProp("flexBasis", density, fontScale, containerMain)?.coerceAtLeast(0.0)

/** CSS `position` keyword normalized; `static` when undeclared/unknown. */
internal fun UiNode.positionKeyword(): String = when (val keyword = propEnum("position")) {
    "relative", "absolute", "fixed", "sticky" -> keyword
    else -> "static"
}

/**
 * True when CSS positioning takes this node out of its parent's flow.
 * `sticky` is not out of flow: without a scroll offset it occupies its
 * static position like a relative box (its `top`/`bottom` are stick
 * thresholds, not shifts), so strategies lay it out in flow.
 */
internal fun UiNode.isOutOfFlow(): Boolean = positionKeyword() in setOf("absolute", "fixed")

/**
 * True when this node is positioned (`relative`/`absolute`/`fixed`/
 * `sticky`), so it forms the containing block for absolutely positioned
 * descendants. CSS also makes transformed/filtered ancestors containing
 * blocks; the IR has no such flag, so positioned is the whole rule here.
 */
internal fun UiNode.isPositioned(): Boolean = positionKeyword() != "static"

/**
 * One positioning offset (`top`/`right`/`bottom`/`left`) in dp, a
 * fraction Dim resolving against [basis] (the containing block extent on
 * that axis). Null when the side is `auto`/undeclared.
 */
internal fun UiNode.offsetProp(side: String, basis: Double, density: Float, fontScale: Float): Double? =
    resolveDimProp(side, density, fontScale, basis)
