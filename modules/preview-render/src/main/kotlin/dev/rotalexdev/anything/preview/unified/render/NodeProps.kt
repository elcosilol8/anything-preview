package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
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
 * | `lineClamp` | Num | CSS `line-clamp`: inline-flow keeps at most this
 * many line boxes (with ellipsis on the last kept text run); the frontend
 * also emits `maxLines` so a lone text node truncates the same way |
 * | `textAlign` | EnumVal/Str | start/center/end |
 * | `textAlignLast` | EnumVal/Str | CSS `text-align-last`: last-line (and
 * pre-forced-break line) alignment in inline-flow; `auto` = `textAlign` |
 * | `textIndent` | Num/Dim | CSS `text-indent` in dp (percentages resolve
 * in the frontend): first line of the block shifts by it, negative =
 * hanging indent; layout wraps the first line against the remaining
 * width and paint shifts it inside the bounds |
 * | `hyphens` | EnumVal/Str | CSS `hyphens`: none/manual/auto (`auto`
 * breaks at soft hyphens only; no dictionary ships) |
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
 * | `multicolCount`, `multicolWidth` | Num, Num/Dim (or `Auto` enum) | CSS
 * `column-count`/`column-width`: a count above one or a definite width
 * auto-selects the multicol strategy in a block formatting context
 * (flex/grid/table containers and an explicit non-`inline-flow`
 * `layout` prop keep their strategy); count and width combine per the
 * CSS pseudo-algorithm, `columnGap` (else `gap`) separates the
 * columns, and each run between spanners balances. See
 * MulticolLayout.kt for the model and its declared limits |
 * | `columnSpan`/`gridColumnSpan`, `rowSpan`/`gridRowSpan` | Num | grid item spans;
 * the `ColumnSpan` enum `All` on `columnSpan` is instead the multicol
 * spanner: full content width, cutting the column flow |
 * | `breakInside` | EnumVal/Str | CSS `break-inside`: honored by
 * construction — no multicol child fragments across columns, declared
 * or not (one rectangle per node) |
 * | `widows`, `orphans` | Num | declared, not consumed: with no line
 * fragmentation across columns there is nothing for them to govern |
 * | `gridColumnStart`, `gridRowStart` | Num | CSS grid start lines (1-based;
 * negative counts back from the last declared line) |
 * | `gridColumn`, `gridRow` | Num | XAML `Grid.Column`/`Grid.Row` cell
 * indexes (0-based; the CSS raw strings of the same name are not numeric
 * and never reach placement) |
 * | `gridAutoFlow` (alias `autoFlow`) | Str | `row`/`column`, optionally
 * `dense` (`row dense`, `column dense`, bare `dense` = row dense) |
 * | `gridTemplateColumns`, `gridTemplateRows` | Str | CSS track lists
 * (`px`/`dp`/`%`/`fr`/`auto`/`repeat(n, …)`/`minmax(a, b)`/`none`);
 * per-track sizing, unreadable templates degrade to uniform tracks |
 * | `gridAutoColumns`, `gridAutoRows` | Str | track size(s) for implicit
 * tracks created beyond the template/areas |
 * | `gridTemplateAreas` | Str | quoted area rows (`'head head' 'side main'`);
 * defines the explicit grid shape, non-rectangular names are dropped |
 * | `gridArea` | Str | item placement: an area name, or numeric
 * `row / column / rowEnd / columnEnd` (lines, `span N`, `auto`); explicit
 * start/span props win per axis (the HTML frontend also emits the parsed
 * `gridAreaName` or start/span decomposition beside it) |
 * | `alignSelf` | EnumVal/Str | per-child stack/flex alignment override |
 * | `inline` | Bool | inline-level child inside an `inline-flow` container |
 * | `lineBreak` | Bool | forced line break inside `inline-flow` (`<br>`) |
 * | `verticalAlign` | EnumVal/Str | line-box alignment: baseline/top/middle/bottom/sub/super |
 * | `lineHeight` | Num/Dim | text line height in dp (unitless CSS multipliers resolve in the frontend) |
 * | `clip` | Bool | clip children to node bounds |
 * | `mixBlendMode` | EnumVal/Str | CSS `mix-blend-mode`: the node and
 * its subtree paint as one [PaintCommand.Group] layer blended against
 * the backdrop beneath it; `normal`/undeclared paints directly |
 * | `isolation` | EnumVal/Str | CSS `isolation`: `isolate` forces that
 * group layer even at alpha 1 so descendant blend modes composite
 * inside it only |
 * | `backgroundImage` | ListVal of MapVal, or `None` enum | CSS
 * `background-image` layers, topmost first: each map carries a `kind`
 * enum (`LinearGradient`/`RadialGradient`/`ConicGradient`, the
 * `Repeating…` forms, `Url` and the other image functions), gradient
 * `stops` (color plus `positionPercent`/`position` dp/
 * `positionEndPercent`), `angleDeg`, `shape`, `position` text and
 * `sizePercent`. Gradient layers paint as [PaintCommand.Gradient]
 * tiles over the background color; `url(…)` layers are never fetched
 * and paint nothing (no placeholder), but still count for list
 * matching. With no `backgroundImage`, a flat
 * `backgroundGradientColors` list (+ `backgroundGradientAngleDeg`)
 * paints as one linear layer. See Background.kt for the limits |
 * | `backgroundPosition` | ListVal of MapVal | CSS
 * `background-position` per layer: `x`/`y` components (Num percent of
 * area−tile, Dim dp) or the edge form (`xEdge`/`yEdge` enums plus
 * `xOffset`/`yOffset`, percent of the positioning area or dp).
 * Undeclared layers default to `0% 0%`; lists cycle to the layer
 * count, as do the rows below |
 * | `backgroundSize` | ListVal of EnumVal/MapVal | CSS
 * `background-size` per layer: `Cover`/`Contain` enums or a
 * `width`/`height` map (Dim dp, Dim fraction of the positioning
 * area, `Auto` enum). Gradients have no intrinsic size, so
 * cover/contain/auto fill the positioning area |
 * | `backgroundRepeat` | ListVal of MapVal | CSS `background-repeat`
 * per layer as `x`/`y` axis enums (`Repeat`/`NoRepeat`/`Space`/
 * `Round`); repeat grids fill the painting area, `space` distributes
 * whole tiles flush to its edges, `round` rescales the tile to a
 * whole count. Default `repeat` |
 * | `backgroundOrigin` | ListVal of EnumVal | CSS `background-origin`
 * per layer (`BorderBox`/`PaddingBox`/`ContentBox`), the positioning
 * area; default `padding-box` |
 * | `backgroundClip` | ListVal of EnumVal | CSS `background-clip`
 * per layer (the origin boxes plus `Text`), the painting area;
 * default `border-box`. `Text` masks the layer — and the background
 * color when the final clip value is `Text` — to the subtree's text
 * glyphs ([PaintCommand.Mask]) |
 * | `backgroundAttachment` | ListVal of EnumVal | CSS
 * `background-attachment` per layer (`Scroll`/`Fixed`/`Local`):
 * `fixed` positions against the viewport, `local` against the
 * content box shifted by the declared scroll offset, `scroll`
 * against the origin box. Default `scroll` |
 * | `backgroundBlendMode` | ListVal of EnumVal | CSS
 * `background-blend-mode` per layer: each painted gradient layer
 * blends against the background stack beneath it inside an isolated
 * group, never against the page backdrop and never as
 * `mix-blend-mode` |
 * | `borderImageSource` | MapVal or `None` enum | CSS
 * `border-image-source`: one typed image layer map like a
 * `backgroundImage` layer. A declared source replaces the normal
 * border paint; gradient sources paint the nine-slice, `url(…)`
 * sources are never fetched and paint nothing (no placeholder).
 * See BorderImage.kt for the full model |
 * | `borderImageSlice` + `borderImageSliceFill` | ListVal + Bool |
 * CSS `border-image-slice`: four offsets (top/right/bottom/left;
 * Num dp into the border image area, Dim fraction of its extent)
 * plus the `fill` flag for the center region. Default `100%`, no
 * fill |
 * | `borderImageWidth` | ListVal | CSS `border-image-width`: four
 * values (Num multiplier of the border width, Dim dp, Dim fraction
 * of the area extent, `Auto` enum = border width). Default `1` |
 * | `borderImageOutset` | ListVal | CSS `border-image-outset`: four
 * values (Num multiplier of the border width, Dim dp) expanding
 * the paint area beyond the border box. Default `0` |
 * | `borderImageRepeat` | ListVal of EnumVal | CSS
 * `border-image-repeat`: horizontal then vertical axis enums
 * (`Stretch`/`Repeat`/`Round`/`Space`) for the edges and center.
 * Default `stretch`. `border-radius` does not clip the image |
 * | `clipPathShape` + `clipPath` | EnumVal + Str | CSS `clip-path`
 * basic shape (`circle`/`ellipse`/`inset`/`polygon`/`rect`/`xywh`)
 * resolved against the node's border box into a [ClipShape] clipping
 * the node's whole painting; `none` clips nothing, and `path()`/
 * `url()` degrade to no clip (preserved in the IR, never a fake
 * rectangle). See BlendClip.kt for the length/unit limits |
 * | `overflow`, `overflowX`, `overflowY` | Str | CSS overflow per axis
 * (`visible`/`hidden`/`clip`/`scroll`/`auto`; per-axis props win, the
 * combined prop fills an undeclared axis). Non-`visible` clips children
 * to the scrollport at paint; `scroll` always paints a scrollbar,
 * `auto` only when content overflows, `hidden` scrolls without one,
 * `clip` never scrolls. The CSS computed adjustment applies (`visible`
 * beside a scrolling axis computes to `auto`, `clip` to `hidden`). A
 * `scroll`-kind node with no overflow props scrolls vertically (or
 * horizontally with `vertical: false` / `horizontal: true`, the
 * Compose/XML axis hints) and clips the other axis. See Scroll.kt |
 * | `scrollTop`, `scrollLeft` | Num/Dim | declared scroll offset in dp,
 * applied paint-time as a translate inside the clip and clamped to the
 * scrollable range; layout bounds stay unscrolled. With no overflow
 * declared on that axis the offset implies `overflow: auto` there, so a
 * host can drive scroll position with these props alone; an explicit
 * `visible`/`clip` ignores them, as in CSS |
 * | `scrollbarWidth` | EnumVal/Str | CSS `scrollbar-width`:
 * `auto` (12dp bar) / `thin` (6dp) / `none` (no bar painted; clipping
 * and offsets still apply) |
 * | `scrollbarThumbColor`, `scrollbarTrackColor` | Color | CSS
 * `scrollbar-color` thumb/track; theme outline/track when undeclared |
 * | `scrollSnapTypeAxis`, `scrollSnapTypeStrictness` | EnumVal/Str |
 * CSS `scroll-snap-type`: axis `x`/`y`/`block`/`inline`/`both`/`none`
 * plus `mandatory`/`proximity` (proximity when undeclared). Consumed
 * by the snap API (`snapOffsets`/`snapOffset`/`clampScrollOffset` in
 * Scroll.kt); paint does not auto-snap a declared offset |
 * | `scrollSnapAlign`, `scrollSnapAlignBlock`, `scrollSnapAlignInline` |
 * EnumVal/Str | CSS `scroll-snap-align` per axis (`none`/`start`/
 * `center`/`end`); per-axis props win over the aggregate |
 * | `scrollPaddingTop`/`Right`/`Bottom`/`Left` | Dim | CSS
 * `scroll-padding` sides; fractions resolve against the scrollport
 * extent on their axis, `auto`/undeclared = 0 |
 * | `scrollMarginTop`/`Right`/`Bottom`/`Left` | Dim | CSS
 * `scroll-margin` sides (negative kept); a snap child's margin box is
 * what aligns to the snapport |
 * | `width`/`height` props | Num/Dim | intrinsic size hint for leaves |
 * | `minWidth`/`maxWidth`/`minHeight`/`maxHeight` | Num/Dim | own size limits, applied by
 * [LayoutEngine] on every node (QML aliases `layoutMinimumWidth`/`layoutMaximumWidth`/
 * `layoutMinimumHeight`/`layoutMaximumHeight`, from `Layout.minimumWidth` etc.) |
 * | `flexShrink`, `flexBasis` | Num, Num/Dim/Str | CSS flex item shrink factor (declared; HTML seeds the CSS initial 1)
 * and main-size base (length, fraction of the container main size, or
 * `auto`/`content`); resolved by the flex strategy |
 * | `position` | Str | CSS positioning: `static`/`relative`/`sticky` stay
 * in flow (relative shifts by its offsets; sticky keeps its static
 * layout position and paint counter-shifts it against the scrollport
 * edges its offsets name when its parent is a scroll container with a
 * declared offset — see Scroll.kt), `absolute` leaves the flow
 * and places against its containing block — the padding box of the
 * nearest ancestor that forms one (positioned, transformed, or flagged
 * `formsContainingBlock`), or the viewport (initial containing block)
 * when there is none — and `fixed` leaves the flow and places against
 * the viewport, unless a transformed/flagged ancestor captures it (a
 * merely positioned ancestor never does). A standalone `measure`
 * without a viewport resolves leftovers against the measured root's
 * box instead, declared |
 * | `top`/`right`/`bottom`/`left` | Dim | positioning offsets; a fraction
 * Dim resolves against the containing block extent on that axis |
 * | `transform` | ListVal of MapVal | CSS transform functions in declared
 * order, one map per function: `fn` Str (`translate`/`scale`/`rotate`/
 * `matrix`); translate carries `x`/`y` Dim (a fraction resolves against
 * the node's own width/height, the CSS reference box), scale carries
 * `x`/`y` Num factors, rotate carries `deg` Num (clockwise), matrix
 * carries `a`/`b`/`c`/`d`/`e`/`f` Num (CSS `matrix(a,b,c,d,e,f)`,
 * `e`/`f` in dp). An empty list is `transform: none`. Any non-empty
 * list — even an identity one like `scale(1)` — forms a containing
 * block for `absolute` and `fixed` descendants, and paint wraps the
 * node and its descendants in the composed [Affine]. Layout bounds
 * stay the untransformed box: the transform is paint-time, so the
 * containing block is that box and percentage offsets resolve against
 * it pre-transform, as in CSS layout |
 * | `transformOriginX`/`transformOriginY` | Dim | transform origin offset
 * from the node's top-left; a fraction resolves against its own
 * width/height. Undeclared means center (the CSS initial `50% 50%`) |
 * | `animationName`, `animationDurationMs`, `animationDelayMs`,
 * `animationTimingFunction`, `animationIterationCount`,
 * `animationDirection`, `animationFillMode`, `animationPlayState` |
 * ListVal | CSS animation longhands as aligned lists (names Str,
 * times Num milliseconds, easings MapVal with `kind` enum plus
 * bezier `x1`/`y1`/`x2`/`y2` or steps `count`/`position`, iteration
 * Num or `Infinite` enum, direction/fill/play-state enums). Lists
 * cycle to the name list; absent lists take the CSS initial values.
 * Sampled deterministically at the render time (see
 * AnimationSampler.kt): delay (negative included), direction,
 * fractional/infinite iterations, fill modes and paused all apply |
 * | `animationKeyframes` | MapVal | resolved `@keyframes` by name:
 * each value is a ListVal of frame MapVals (`offset` Num 0..1,
 * optional `timingFunction` easing map for the segment starting at
 * that frame, `props` MapVal of typed animatable values: `opacity`
 * Num, `transform` list as above, `backgroundColor`/`color` Color,
 * `width`/`height`/`minWidth`/`maxWidth`/`minHeight`/`maxHeight`/
 * `top`/`right`/`bottom`/`left` Dim or calc map, `fontSize` Dim(sp),
 * `letterSpacing` Dim, `cornerRadius` Num, `visibility` Str,
 * `zIndex` Num). Sampling rewrites style/props before layout, so
 * animated sizes reflow; a name with no entry here does not animate |
 * | `transitionProperty`, `transitionDurationMs`,
 * `transitionTimingFunction`, `transitionDelayMs` | ListVal | CSS
 * transition longhands as aligned lists (property names Str, times
 * Num milliseconds, easings as above). Consumed by the pure
 * transition sampler (`transitionSpecs`/`sampleTransitions`); a
 * static render has no style-change event, so transitions do not
 * run at paint |
 * | `formsContainingBlock` | Bool | this node forms a containing block
 * for `absolute` and `fixed` descendants without a painted transform:
 * CSS `filter` other than `none`, or `will-change: transform`/`filter`.
 * The flag is the whole effect here — no filter is painted |
 * | `filter`, `willChange` | Str | the declared CSS values, kept for
 * inspectors; only the `formsContainingBlock` flag above affects
 * layout, and neither paints |
 * | `anchors` | MapVal | QML anchors (`fill`/`centerIn`/`left`/`right`/
 * `top`/`bottom`/`horizontalCenter`/`verticalCenter`/`baseline` =
 * `parent…` or `<siblingId>.<line>` strings,
 * `margins`/`leftMargin`/…/`horizontalCenterOffset` numbers); resolved by
 * the stack strategy, siblings in dependency order |
 * | `layoutAlignment` | EnumVal/Str | QML `Layout.alignment` (`Qt.AlignCenter`, …; combined
 * flags arrive as `layoutAlignmentExpression`); acts as `alignSelf` when none is declared |
 * | `visibility` | EnumVal/Str | `gone` subtree was never placed: bounds stay null |
 * | `bounds` | MapVal | frontend-placed x/y/width/height in dp, promoted by the bounds pass |
 * | `marker` | Str | list marker text (already `::marker` content-resolved);
 * layout reserves its measured box at the content inline start and paint
 * draws it there, children shifted by the reserve |
 * | `marker*`, `firstLetter*`, `firstLine*`, `selection*`, `placeholder*` |
 * prefixed typed props | CSS pseudo-element styles (`Color`/`Background`
 * Color, `FontSize` Dim(sp), `FontWeight` Num, `FontStyle`/`FontFamily`/
 * `TextTransform` Str, `Opacity` Num, `TextDecorationLine` Str,
 * `LetterSpacing` Dim, `LineHeight` Num, `Display` Str `none`): consumed
 * as [TextRun] segments / hint style / marker paint; see
 * PseudoElements.kt for the segmentation rules and declared limits |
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

/**
 * True when CSS removes this box from layout and paint entirely:
 * `display: none`, or the frontend's `visible = false` marker
 * (hidden attribute, `content: none`) without a `visibility`
 * declaration — `visibility: hidden` keeps its layout space and is
 * paint-only, see [isPaintHidden].
 */
internal fun UiNode.isLayoutRemoved(): Boolean {
    if (propEnum("display") == "none") return true
    if (propBool("visible") != false) return false
    return propEnum("visibility") !in setOf("hidden", "collapse")
}

/**
 * True when this subtree must not paint: layout-removed, or
 * `visibility: hidden`/`collapse` (space kept, nothing drawn; a
 * descendant re-declaring `visibility: visible` still stays hidden —
 * declared limit, the IR marker does not distinguish the override).
 */
internal fun UiNode.isPaintHidden(): Boolean =
    isLayoutRemoved() || propEnum("visibility") in setOf("hidden", "collapse")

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
        // A mixed calc() length: fraction of the basis plus a dp offset.
        is PropValue.MapVal -> {
            val fraction = (value.entries["fraction"] as? PropValue.Num)?.value
            val dp = (value.entries["dp"] as? PropValue.Num)?.value
            if (fraction == null || dp == null || !basis.isFinite()) null else fraction * basis + dp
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
 * `sticky` is not out of flow: it occupies its static position like a
 * relative box (its `top`/`bottom` are stick thresholds, not shifts),
 * so strategies lay it out in flow and paint applies the stick
 * counter-shift inside a scroll container (see Scroll.kt).
 */
internal fun UiNode.isOutOfFlow(): Boolean = positionKeyword() in setOf("absolute", "fixed")

/**
 * True when this node is positioned (`relative`/`absolute`/`fixed`/
 * `sticky`). Positioned alone forms the containing block for
 * `absolute` descendants only; see [formsFixedContainingBlock] for the
 * ancestors that also capture `fixed`.
 */
internal fun UiNode.isPositioned(): Boolean = positionKeyword() != "static"

/** Transform function names the paint pass composes; see the `transform` row above. */
private val TRANSFORM_FUNCTIONS: Set<String> = setOf("translate", "scale", "rotate", "skew", "matrix")

/**
 * True when this node declares a transform other than `none` (a
 * non-empty `transform` list with at least one known function). An
 * identity transform still counts: CSS forms the containing block from
 * the declaration, not from the resulting matrix.
 */
internal fun UiNode.hasTransform(): Boolean = props.list("transform").orEmpty().any { entry ->
    (entry as? PropValue.MapVal)?.entries?.get("fn")
        ?.let { (it as? PropValue.Str)?.value } in TRANSFORM_FUNCTIONS
}

/**
 * True when this node forms a containing block for `fixed` descendants
 * (and therefore also for `absolute` ones): a transform, or the
 * `formsContainingBlock` flag a frontend sets for `filter` other than
 * `none` / `will-change: transform`/`filter`. A merely positioned
 * ancestor is not one — `fixed` inside it still anchors to the
 * viewport.
 */
internal fun UiNode.formsFixedContainingBlock(): Boolean = hasTransform() || propBool("formsContainingBlock") == true

/** True when this node forms the containing block for `absolute` descendants. */
internal fun UiNode.formsAbsoluteContainingBlock(): Boolean = isPositioned() || formsFixedContainingBlock()

/**
 * The paint-time [Affine] of this node's `transform` list composed in
 * declared order around its transform origin (default center), in
 * viewport coordinates for a node laid out at [bounds]. Null when the
 * node declares no transform (`none`/absent/malformed entries only).
 * Percentage translates and origins resolve against the node's own
 * size, the CSS reference box; layout bounds are untouched. Public
 * so hit testing outside this module composes exactly the transform
 * paint applied (ancestors outer, this node inner) and inverts it,
 * instead of re-deriving the `transform` prop grammar.
 */
public fun UiNode.transformAffine(bounds: Bounds, density: Float = 1f, fontScale: Float = 1f): Affine? {
    val functions = props.list("transform").orEmpty()
        .mapNotNull { entry -> (entry as? PropValue.MapVal)?.entries }
        .mapNotNull { fields -> transformFunctionAffine(fields, bounds, density, fontScale) }
    if (functions.isEmpty()) return null
    // CSS list order: `transform: A B` is the matrix product A * B, so
    // B applies to points first. Folding left with Affine.times (outer
    // * inner applies inner first) builds exactly that product.
    val composed = functions.fold(Affine.IDENTITY) { acc, function -> acc * function }
    val origin = Point(
        x = bounds.x + (
            resolveDimProp("transformOriginX", density, fontScale, bounds.width)
                ?: bounds.width / 2
            ),
        y = bounds.y + (
            resolveDimProp("transformOriginY", density, fontScale, bounds.height)
                ?: bounds.height / 2
            ),
    )
    return Affine.translate(origin.x, origin.y) * composed *
        Affine.translate(-origin.x, -origin.y)
}

/** One `transform` list entry as an [Affine]; null for unknown/malformed entries. */
private fun transformFunctionAffine(
    fields: Map<String, PropValue>,
    bounds: Bounds,
    density: Float,
    fontScale: Float,
): Affine? {
    fun num(key: String): Double? = (fields[key] as? PropValue.Num)?.value
    fun dim(key: String, basis: Double): Double? = when (val value = fields[key]) {
        is PropValue.Num -> value.value
        is PropValue.Dim -> if (value.unit == DimUnit.FRACTION) {
            value.value * basis
        } else {
            value.toDp(density, fontScale)
        }
        is PropValue.MapVal -> {
            val fraction = (value.entries["fraction"] as? PropValue.Num)?.value
            val dp = (value.entries["dp"] as? PropValue.Num)?.value
            if (fraction == null || dp == null) null else fraction * basis + dp
        }
        else -> null
    }
    return when ((fields["fn"] as? PropValue.Str)?.value) {
        "translate" -> Affine.translate(
            dim("x", bounds.width) ?: 0.0,
            dim("y", bounds.height) ?: 0.0,
        )
        "scale" -> {
            val x = num("x") ?: return null
            Affine.scale(x, num("y") ?: x)
        }
        "rotate" -> num("deg")?.let { Affine.rotate(it) }
        "skew" -> Affine.skew(num("xDeg") ?: 0.0, num("yDeg") ?: 0.0)
        "matrix" -> {
            val a = num("a") ?: return null
            val b = num("b") ?: return null
            val c = num("c") ?: return null
            val d = num("d") ?: return null
            Affine(a, b, c, d, num("e") ?: 0.0, num("f") ?: 0.0)
        }
        else -> null
    }
}

/**
 * One positioning offset (`top`/`right`/`bottom`/`left`) in dp, a
 * fraction Dim resolving against [basis] (the containing block extent on
 * that axis). Null when the side is `auto`/undeclared.
 */
internal fun UiNode.offsetProp(side: String, basis: Double, density: Float, fontScale: Float): Double? =
    resolveDimProp(side, density, fontScale, basis)
