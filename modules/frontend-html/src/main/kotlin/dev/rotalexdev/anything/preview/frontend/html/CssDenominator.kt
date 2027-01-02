package dev.rotalexdev.anything.preview.frontend.html

/**
 * How one denominator property fares in this frontend, as verified by
 * probing (see [CssDenominator]):
 * - [SUPPORTED]: a representative value is interpreted into `Style`, a
 *   typed prop, a reshaped kind or a visibility/weight effect.
 * - [PARTIAL]: the value is preserved verbatim as a declared camelCase
 *   string prop ([RAW_PROP_PROPERTIES]); the converter does not
 *   interpret it, so nothing renders from it.
 * - [UNSUPPORTED]: the declaration is preserved raw in the node's `css`
 *   prop and declared with an `html.css-property-unsupported` warning.
 */
public enum class CssPropertySupport {
    SUPPORTED,
    PARTIAL,
    UNSUPPORTED,
}

/**
 * One denominator entry: [name] in its spec [group], plus a representative
 * valid [probeValue] the test suite applies through the real frontend to
 * classify the property from the observed IR effect.
 */
public data class CssPropertyProbe(public val name: String, public val group: String, public val probeValue: String)

/**
 * The property denominator for CSS coverage, analogous to
 * [HtmlDenominator]: a broad curated surface of standard CSS properties
 * grouped by spec module (box/display, margin/padding, borders,
 * backgrounds, flex/grid/alignment, positioning, text/fonts, lists/
 * tables, transforms/motion, effects, interaction/scroll, multicol/
 * fragmentation, SVG presentation). Shorthands and their longhands are
 * separate entries, so the counts weight families with many longhands.
 * Excluded by definition: custom properties (`--*`, supported through
 * `var()`), vendor-prefixed properties, at-rules and selectors (separate
 * axes, declared with their own warnings), and properties outside this
 * list — an unlisted property is not claimed either way, it degrades raw
 * with the same unsupported warning, except the few in
 * [EXTRA_INTERPRETED_CSS_PROPERTIES] (`container-name`, `container`),
 * which are interpreted but deliberately not counted here.
 *
 * This list is the *denominator definition*, not a support claim. The
 * classification is derived from the converter's own catalogs —
 * [INTERPRETED_CSS_PROPERTIES] for [supported], [RAW_PROP_PROPERTIES]
 * for [partial], the rest [unsupported] — and the test suite probes
 * every entry through the frontend (apply [CssPropertyProbe.probeValue],
 * compare the IR against a no-style baseline, check the raw `css` prop
 * and warnings) and fails if the observed tier differs. A converter
 * change that is not reflected in the catalogs therefore breaks the
 * probe instead of silently inflating the counts.
 *
 * Honest limits: [supported] means the representative probe value is
 * interpreted, not that the property's full value grammar is — other
 * values may still degrade raw with a warning (`calc()`, gradients,
 * multi-value forms the subset truncates). Some supported properties
 * land as typed props the shared renderer consumes (flex-shrink/
 * flex-basis, position/offsets, percentage min/max, direction,
 * transform/transform-origin and the filter/will-change
 * containing-block flag);
 * others change geometry here (margin-auto centering, aspect-ratio
 * derivation, box-sizing spec adjustment, order sorting, absolute
 * min/max clamping). Logical sizes/overflow map to the physical axes
 * (horizontal-tb; `writing-mode` is unsupported), and the interaction/
 * scroll properties land as typed props: the scroll ones the renderer
 * consumes at paint (overflow clip/offsets/scrollbars/snap API), the
 * interaction ones it does not consume yet: keyword enums
 * (cursor/pointer-events/user-select/resize/
 * appearance/scroll-behavior/overscroll-behavior/scroll-snap-type/
 * scroll-snap-align/scrollbar-width), a `touch-action` enum list,
 * `scroll-margin`/`scroll-padding` side Dims (logical sides mapped
 * horizontal-tb, physical longhands win) and `scrollbar-color`
 * thumb/track colors. The effects/multicol/text batch is the same
 * shape: `isolation`/`mix-blend-mode`/`font-kerning`/`break-inside`/
 * `column-span` keyword enums, a `background-blend-mode` enum list,
 * `clip-path` basic shapes (shape enum + normalized text), the
 * `columns` family as `multicolCount`/`multicolWidth`, `widows`/
 * `orphans` integers and `quotes` string pairs. The renderer
 * consumes `isolation`/`mix-blend-mode`/`clip-path` at paint and
 * the multicol family at layout (balanced columns,
 * `column-span: all`, `break-inside` by construction;
 * `widows`/`orphans` declared only). Background layers paint in the
 * renderer: gradient layers with position/size/repeat/origin/clip/
 * attachment and per-layer `background-blend-mode` in an isolated
 * stack, `background-clip: text` masking to glyphs; `url()` layers
 * are never fetched and paint nothing. Counters and generated
 * content are
 * consumed here: `counter-reset`/`counter-set`/`counter-increment`
 * run in document order with CSS scoping, `content` (strings,
 * `counter()`/`counters()` in decimal/alpha/roman and related
 * styles, open/close quotes against inherited `quotes`, `attr()`)
 * generates `::before`/`::after` text nodes and replaces an
 * element's contents, and the `list-style` family plus
 * `text-decoration` shorthand land as typed props with real `li`
 * marker numbering (start/reversed/value/type hints). Limits:
 * `::marker`/`::first-letter`/`::first-line`/`::selection`/
 * `::placeholder` land as prefixed typed props and the renderer
 * paints them (marker chrome with a reserved layout box,
 * first-letter/first-line text runs, selection and placeholder
 * styling; segmentation covers the node's own text only),
 * other pseudo-elements drop with a warning, image `content`
 * stays raw, the
 * implicit `list-item` counter is not modelled, and a
 * `list-style-image` is declared but never fetched, so the text
 * marker remains the fallback. The motion batch paints:
 * `animation` expands to its longhands (millisecond times, easing
 * maps with validated `cubic-bezier`/`steps`, iteration counts) and
 * `@keyframes` resolves onto animated nodes as typed frames the
 * renderer samples deterministically at its render time (opacity,
 * transform, colors, sizes/offsets before layout, font-size,
 * letter-spacing, corner radius, visibility, z-index; other
 * keyframe properties are declared unsupported, and a name without
 * a `@keyframes` rule is a no-op). `transition` expands to its
 * longhands for the renderer's pure transition sampler, but no
 * style-change event exists in a static preview, so transitions do
 * not run at paint. `border-image` expands to
 * source/slice/width/outset/repeat and the renderer paints the
 * nine-slice for gradient sources (a `url(…)` source is never
 * fetched, paints nothing, and still replaces the normal border).
 * The containment batch is typed props: `contain`/
 * `content-visibility`/`container-type`/`text-justify`/
 * `text-size-adjust`/`transform-style`/`perspective`/
 * `backface-visibility` as enums, numbers or Dims — no containment
 * layout or 3D projection happens at paint. At-rules are a separate
 * axis from this property denominator: `@container` size queries
 * (named/unnamed, `min-`/`max-`/range features over width, height,
 * inline/block size, aspect-ratio and orientation, combined with
 * `and`/`or`/`not`, nestable) evaluate in the cascade against the
 * nearest eligible ancestor container, and `@media` size queries
 * against the request viewport; matching rules apply at their
 * document order, non-matching ones drop for that element, and an
 * unknown feature warns (`html.css-query-unsupported`) and never
 * applies. The container size is the converter-computed content box
 * (declared/percentage/stretch size, size containment collapsing a
 * content-sized axis to zero), not a laid-out measurement: an axis
 * the converter cannot determine without layout (auto height,
 * shrink-to-fit, flex/grid item sizing) does not match, including
 * under `not`. `style()`/`scroll-state()` queries and `@supports`
 * stay unsupported with a warning.
 * `all` is the exception: it resets the author declarations before
 * it in cascade order (except `direction`/`unicode-bidi`/custom
 * properties) and, except for `inherit`, the inherited text values;
 * UA-seeded draft defaults such as link underline remain. Coverage stays
 * UNPROVEN until oracle evidence exists; a supported share is not a fidelity level.
 *
 * Interpreted is not painted: [CssPaintDenominator] classifies the
 * same 283 properties by whether changing them changes the display
 * list (painted / partial / declared-only, probe-verified the same
 * way), which is the denominator to quote for visual fidelity.
 */
public object CssDenominator {
    /** Every denominator property with its group and probe value. */
    public val probes: List<CssPropertyProbe> =
        group(
            "display-box",
            "all" to "initial",
            "display" to "none",
            "visibility" to "hidden",
            "opacity" to "0.5",
            "box-sizing" to "border-box",
            "width" to "120px",
            "height" to "80px",
            "min-width" to "40px",
            "max-width" to "200px",
            "min-height" to "30px",
            "max-height" to "160px",
            "aspect-ratio" to "16/9",
            "overflow" to "AUTO",
            "overflow-x" to "auto",
            "overflow-y" to "scroll",
            "overflow-block" to "auto",
            "overflow-inline" to "auto",
            "inline-size" to "120px",
            "block-size" to "80px",
            "min-inline-size" to "40px",
            "max-inline-size" to "200px",
            "min-block-size" to "30px",
            "max-block-size" to "160px",
            "contain" to "size layout",
            "content-visibility" to "auto",
            "container-type" to "inline-size",
        ) + group(
            "margin-padding",
            "margin" to "8px",
            "margin-top" to "8px",
            "margin-right" to "8px",
            "margin-bottom" to "8px",
            "margin-left" to "8px",
            "margin-inline" to "8px",
            "margin-block" to "8px",
            "margin-inline-start" to "8px",
            "margin-inline-end" to "8px",
            "margin-block-start" to "8px",
            "margin-block-end" to "8px",
            "padding" to "8px",
            "padding-top" to "8px",
            "padding-right" to "8px",
            "padding-bottom" to "8px",
            "padding-left" to "8px",
            "padding-inline" to "8px",
            "padding-block" to "8px",
            "padding-inline-start" to "8px",
            "padding-inline-end" to "8px",
            "padding-block-start" to "8px",
            "padding-block-end" to "8px",
        ) + group(
            "border-outline",
            "border" to "2px solid #112233",
            "border-width" to "2px",
            "border-style" to "dashed",
            "border-color" to "#112233",
            "border-radius" to "12px",
            "border-top" to "2px solid #112233",
            "border-right" to "2px solid #112233",
            "border-bottom" to "2px solid #112233",
            "border-left" to "2px solid #112233",
            "border-top-width" to "2px",
            "border-right-width" to "2px",
            "border-bottom-width" to "2px",
            "border-left-width" to "2px",
            "border-top-style" to "dashed",
            "border-right-style" to "dashed",
            "border-bottom-style" to "dashed",
            "border-left-style" to "dashed",
            "border-top-color" to "#112233",
            "border-right-color" to "#112233",
            "border-bottom-color" to "#112233",
            "border-left-color" to "#112233",
            "border-start-start-radius" to "12px",
            "border-start-end-radius" to "12px",
            "border-end-start-radius" to "12px",
            "border-end-end-radius" to "12px",
            "border-image" to "url(border.png) 30",
            "border-image-source" to "url(border.png)",
            "border-image-slice" to "30",
            "border-image-width" to "2px",
            "border-image-outset" to "4px",
            "border-image-repeat" to "round",
            "border-collapse" to "collapse",
            "border-spacing" to "4px",
            "outline" to "2px solid #112233",
            "outline-width" to "2px",
            "outline-style" to "solid",
            "outline-color" to "#112233",
            "outline-offset" to "4px",
        ) + group(
            "background",
            "background" to "#112233",
            "background-color" to "#112233",
            "background-image" to "linear-gradient(red, blue)",
            "background-position" to "center",
            "background-size" to "cover",
            "background-repeat" to "no-repeat",
            "background-origin" to "padding-box",
            "background-clip" to "text",
            "background-attachment" to "fixed",
            "background-blend-mode" to "multiply",
        ) + group(
            "flex-grid-align",
            "flex" to "2",
            "flex-grow" to "2",
            "flex-shrink" to "0",
            "flex-basis" to "120px",
            "flex-direction" to "COLUMN",
            "flex-wrap" to "WRAP",
            "flex-flow" to "column wrap",
            "order" to "2",
            "justify-content" to "CENTER",
            "align-items" to "CENTER",
            "align-content" to "CENTER",
            "align-self" to "CENTER",
            "justify-items" to "center",
            "justify-self" to "center",
            "place-items" to "center",
            "place-content" to "center",
            "place-self" to "center",
            "gap" to "8px",
            "row-gap" to "8px",
            "column-gap" to "8px",
            "grid" to "1fr / 1fr",
            "grid-template" to "\"a b\" 40px / 1fr 2fr",
            "grid-template-columns" to "repeat(3, 1fr)",
            "grid-template-rows" to "repeat(2, 1fr)",
            "grid-template-areas" to "'a b'",
            "grid-auto-columns" to "1fr",
            "grid-auto-rows" to "1fr",
            "grid-auto-flow" to "dense",
            "grid-column" to "1 / 3",
            "grid-row" to "1 / 2",
            "grid-column-start" to "1",
            "grid-column-end" to "3",
            "grid-row-start" to "1",
            "grid-row-end" to "2",
            "grid-area" to "header",
        ) + group(
            "positioning",
            "position" to "ABSOLUTE",
            "top" to "8px",
            "right" to "8px",
            "bottom" to "8px",
            "left" to "8px",
            "inset" to "8px",
            "inset-inline" to "8px",
            "inset-block" to "8px",
            "inset-inline-start" to "8px",
            "inset-inline-end" to "8px",
            "inset-block-start" to "8px",
            "inset-block-end" to "8px",
            "z-index" to "3",
            "float" to "left",
            "clear" to "both",
            "clip" to "rect(0 0 0 0)",
            "clip-path" to "circle(50%)",
        ) + group(
            "text-font",
            "color" to "#112233",
            "font" to "italic bold 16px Georgia",
            "font-family" to "Georgia, serif",
            "font-size" to "20px",
            "font-weight" to "700",
            "font-style" to "ITALIC",
            "font-variant" to "small-caps",
            "font-stretch" to "condensed",
            "font-kerning" to "none",
            "font-feature-settings" to "'liga' 0",
            "font-variation-settings" to "'wght' 700",
            "line-height" to "1.5",
            "letter-spacing" to "2px",
            "word-spacing" to "4px",
            "text-align" to "CENTER",
            "text-decoration" to "underline",
            "text-decoration-line" to "underline",
            "text-decoration-style" to "wavy",
            "text-decoration-color" to "#112233",
            "text-decoration-thickness" to "2px",
            "text-transform" to "uppercase",
            "text-indent" to "16px",
            "text-align-last" to "center",
            "line-clamp" to "2",
            "text-overflow" to "ellipsis",
            "text-shadow" to "1px 1px 2px #000000",
            "text-rendering" to "optimizeLegibility",
            "white-space" to "nowrap",
            "word-break" to "break-all",
            "overflow-wrap" to "anywhere",
            "hyphens" to "auto",
            "direction" to "rtl",
            "unicode-bidi" to "isolate",
            "writing-mode" to "vertical-rl",
            "vertical-align" to "middle",
            "text-justify" to "inter-word",
            "tab-size" to "4",
            "quotes" to "'«' '»'",
            "caret-color" to "#112233",
            "accent-color" to "#112233",
            "text-size-adjust" to "100%",
        ) + group(
            "list-table",
            "list-style" to "square inside",
            "list-style-type" to "square",
            "list-style-position" to "inside",
            "list-style-image" to "url(marker.png)",
            "table-layout" to "fixed",
            "caption-side" to "bottom",
            "empty-cells" to "hide",
        ) + group(
            "transform-motion",
            "transform" to "rotate(45deg)",
            "transform-origin" to "center",
            "transform-style" to "preserve-3d",
            "translate" to "8px 8px",
            "rotate" to "45deg",
            "scale" to "1.5",
            "perspective" to "600px",
            "backface-visibility" to "hidden",
            "transition" to "opacity 200ms ease",
            "transition-property" to "opacity",
            "transition-duration" to "200ms",
            "transition-timing-function" to "ease",
            "transition-delay" to "50ms",
            "animation" to "fade 1s ease",
            "animation-name" to "fade",
            "animation-duration" to "1s",
            "animation-timing-function" to "ease",
            "animation-delay" to "50ms",
            "animation-iteration-count" to "infinite",
            "animation-direction" to "alternate",
            "animation-fill-mode" to "both",
            "animation-play-state" to "paused",
        ) + group(
            "effects",
            "filter" to "blur(4px)",
            "backdrop-filter" to "blur(4px)",
            "box-shadow" to "0 2px 8px #000000",
            "mix-blend-mode" to "multiply",
            "isolation" to "isolate",
            "mask-image" to "linear-gradient(black, transparent)",
            "object-fit" to "cover",
            "object-position" to "center",
            "image-rendering" to "pixelated",
        ) + group(
            "interaction-scroll",
            "cursor" to "pointer",
            "pointer-events" to "none",
            "user-select" to "none",
            "resize" to "both",
            "scroll-behavior" to "smooth",
            "scroll-margin" to "8px",
            "scroll-margin-top" to "8px",
            "scroll-margin-right" to "8px",
            "scroll-margin-bottom" to "8px",
            "scroll-margin-left" to "8px",
            "scroll-margin-block" to "8px",
            "scroll-margin-block-start" to "8px",
            "scroll-margin-block-end" to "8px",
            "scroll-margin-inline" to "8px",
            "scroll-margin-inline-start" to "8px",
            "scroll-margin-inline-end" to "8px",
            "scroll-padding" to "8px",
            "scroll-padding-top" to "8px",
            "scroll-padding-right" to "8px",
            "scroll-padding-bottom" to "8px",
            "scroll-padding-left" to "8px",
            "scroll-padding-block" to "8px",
            "scroll-padding-block-start" to "8px",
            "scroll-padding-block-end" to "8px",
            "scroll-padding-inline" to "8px",
            "scroll-padding-inline-start" to "8px",
            "scroll-padding-inline-end" to "8px",
            "touch-action" to "manipulation",
            "appearance" to "none",
            "content" to "'x'",
            "counter-reset" to "item",
            "counter-set" to "item 3",
            "counter-increment" to "item",
            "overscroll-behavior" to "contain",
            "overscroll-behavior-x" to "contain",
            "overscroll-behavior-y" to "contain",
            "scroll-snap-type" to "x mandatory",
            "scroll-snap-align" to "start",
            "scrollbar-width" to "thin",
            "scrollbar-color" to "#112233 #ffffff",
            "will-change" to "transform",
        ) + group(
            "multicol-fragmentation",
            "columns" to "2",
            "column-count" to "2",
            "column-width" to "160px",
            "column-rule" to "1px solid #112233",
            "column-span" to "all",
            "break-inside" to "avoid",
            "break-before" to "page",
            "break-after" to "page",
            "orphans" to "2",
            "widows" to "2",
        ) + group(
            "svg-presentation",
            "fill" to "#112233",
            "stroke" to "#112233",
            "stroke-width" to "2px",
            "stroke-dasharray" to "4 2",
            "stroke-linecap" to "round",
        )

    /** Every denominator property name, in group order. */
    public val properties: List<String> = probes.map { it.name }

    /** Denominator properties by spec-module group. */
    public val groups: Map<String, List<String>> = probes.groupBy({ it.group }, { it.name })

    /** Denominator properties the converter interprets (probe-verified). */
    public val supported: Set<String> = properties.filter { it in INTERPRETED_CSS_PROPERTIES }.toSet()

    /** Denominator properties preserved verbatim as declared props. */
    public val partial: Set<String> = properties.filter { it in RAW_PROP_PROPERTIES }.toSet()

    /** Denominator properties that degrade raw with a warning. */
    public val unsupported: Set<String> = properties.toSet() - supported - partial

    /** How many denominator properties are interpreted. */
    public val supportedCount: Int get() = supported.size

    /** How many denominator properties are preserved verbatim only. */
    public val partialCount: Int get() = partial.size

    /** How many denominator properties degrade raw with a warning. */
    public val unsupportedCount: Int get() = unsupported.size

    /** The tier of [name], or null when it is outside the denominator. */
    public fun supportOf(name: String): CssPropertySupport? = when (name) {
        in supported -> CssPropertySupport.SUPPORTED
        in partial -> CssPropertySupport.PARTIAL
        in unsupported -> CssPropertySupport.UNSUPPORTED
        else -> null
    }

    private fun group(name: String, vararg entries: Pair<String, String>): List<CssPropertyProbe> =
        entries.map { (property, probeValue) -> CssPropertyProbe(property, name, probeValue) }
}

/**
 * Properties [HtmlConverter.applyCss] interprets into `Style`, typed
 * props, kind reshaping or visibility/weight effects — the catalog
 * [CssDenominator.supported] is derived from, and the set whose invalid
 * values warn as `html.invalid-value` instead of
 * `html.css-property-unsupported`. The probe test verifies every entry
 * really lands in the IR and every interpreted property is listed, so
 * this catalog cannot drift from the converter unnoticed.
 */
internal val INTERPRETED_CSS_PROPERTIES: Set<String> = setOf(
    "display", "visibility", "opacity",
    "width", "height", "min-width", "max-width", "min-height", "max-height",
    "box-sizing", "aspect-ratio",
    "overflow", "overflow-x", "overflow-y",
    "margin", "margin-top", "margin-right", "margin-bottom", "margin-left",
    "padding", "padding-top", "padding-right", "padding-bottom", "padding-left",
    "border", "border-width", "border-style", "border-color", "border-radius",
    "background", "background-color",
    "flex", "flex-grow", "flex-shrink", "flex-basis",
    "flex-direction", "flex-wrap", "order",
    "justify-content", "align-items", "align-content", "align-self",
    "gap", "row-gap", "column-gap",
    "grid", "grid-template", "grid-template-columns", "grid-template-rows",
    "grid-template-areas", "grid-auto-columns", "grid-auto-rows", "grid-area",
    "position", "top", "right", "bottom", "left", "z-index",
    "inset", "inset-inline", "inset-block",
    "inset-inline-start", "inset-inline-end", "inset-block-start", "inset-block-end",
    "color", "font-family", "font-size", "font-weight", "font-style",
    "line-height", "letter-spacing", "text-align",
    "text-transform", "white-space", "vertical-align", "object-fit",
    "text-overflow", "grid-column", "grid-row", "direction",
    "word-spacing", "tab-size", "text-indent", "word-break", "overflow-wrap",
    "text-decoration-line", "text-decoration-style", "text-decoration-color",
    "text-decoration-thickness", "list-style-position", "accent-color",
    "caret-color", "object-position",
    "grid-auto-flow", "grid-column-start", "grid-column-end",
    "grid-row-start", "grid-row-end",
    "transform", "transform-origin", "filter", "will-change",
    "translate", "rotate", "scale",
    "flex-flow", "place-items", "place-content", "place-self",
    "justify-items", "justify-self",
    "hyphens", "text-align-last", "line-clamp",
    "inline-size", "block-size",
    "min-inline-size", "max-inline-size", "min-block-size", "max-block-size",
    "overflow-block", "overflow-inline",
    "cursor", "pointer-events", "user-select", "resize",
    "scroll-behavior", "touch-action", "appearance",
    "scroll-margin", "scroll-margin-top", "scroll-margin-right",
    "scroll-margin-bottom", "scroll-margin-left",
    "scroll-margin-block", "scroll-margin-block-start", "scroll-margin-block-end",
    "scroll-margin-inline", "scroll-margin-inline-start", "scroll-margin-inline-end",
    "scroll-padding", "scroll-padding-top", "scroll-padding-right",
    "scroll-padding-bottom", "scroll-padding-left",
    "scroll-padding-block", "scroll-padding-block-start", "scroll-padding-block-end",
    "scroll-padding-inline", "scroll-padding-inline-start", "scroll-padding-inline-end",
    "overscroll-behavior", "overscroll-behavior-x", "overscroll-behavior-y",
    "scroll-snap-type", "scroll-snap-align", "scrollbar-width", "scrollbar-color",
    "isolation", "mix-blend-mode", "background-blend-mode", "clip-path",
    "columns", "column-count", "column-width", "column-span", "break-inside",
    "widows", "orphans", "font-kerning", "quotes",
    "counter-reset", "counter-set", "counter-increment", "content",
    "list-style", "list-style-type", "list-style-image", "text-decoration",
    "margin-inline", "margin-block", "margin-inline-start", "margin-inline-end",
    "margin-block-start", "margin-block-end", "padding-inline", "padding-block",
    "padding-inline-start", "padding-inline-end", "padding-block-start",
    "padding-block-end", "border-top", "border-right", "border-bottom",
    "border-left", "border-top-width", "border-right-width", "border-bottom-width",
    "border-left-width", "border-top-style", "border-right-style",
    "border-bottom-style", "border-left-style", "border-top-color",
    "border-right-color", "border-bottom-color", "border-left-color",
    "border-start-start-radius", "border-start-end-radius",
    "border-end-start-radius", "border-end-end-radius", "border-collapse",
    "border-spacing", "outline", "outline-width", "outline-style",
    "outline-color", "outline-offset", "table-layout", "caption-side",
    "empty-cells", "background-image", "background-position", "background-size",
    "background-repeat", "background-origin", "background-clip",
    "background-attachment", "box-shadow", "text-shadow", "font", "font-variant",
    "font-stretch", "font-feature-settings", "font-variation-settings",
    "text-rendering", "unicode-bidi", "writing-mode", "float", "clear", "clip",
    "image-rendering", "backdrop-filter", "mask-image", "column-rule",
    "break-before", "break-after", "fill", "stroke", "stroke-width",
    "stroke-dasharray", "stroke-linecap",
    "all", "contain", "content-visibility", "container-type",
    "border-image", "border-image-source", "border-image-slice",
    "border-image-width", "border-image-outset", "border-image-repeat",
    "text-justify", "text-size-adjust", "transform-style", "perspective",
    "backface-visibility", "transition", "transition-property",
    "transition-duration", "transition-timing-function", "transition-delay",
    "animation", "animation-name", "animation-duration",
    "animation-timing-function", "animation-delay",
    "animation-iteration-count", "animation-direction",
    "animation-fill-mode", "animation-play-state",
)

/**
 * Properties the converter interprets that are deliberately outside
 * the [CssDenominator] — interpreted so they do not degrade raw, but
 * not counted in the denominator's supported share. Invalid values
 * warn as `html.invalid-value`, like [INTERPRETED_CSS_PROPERTIES].
 */
internal val EXTRA_INTERPRETED_CSS_PROPERTIES: Set<String> = setOf(
    "container-name",
    "container",
)
