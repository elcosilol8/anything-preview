package dev.rotalexdev.anything.preview.frontend.html

/**
 * How one denominator property fares at paint, as verified by probing
 * the display list (see [CssPaintDenominator]):
 * - [PAINTED]: changing the property in a scene where CSS says it
 *   must change the painting changes the display list, and the
 *   representative value paints as CSS specifies.
 * - [PARTIAL]: the display list changes, but the paint is incomplete
 *   or approximate in a declared way (see
 *   [CssPaintDenominator.partialReasons]).
 * - [DECLARED_ONLY]: the display list does not change in its enabling
 *   scene. The property is still interpreted into typed props (the
 *   interpreted denominator counts it), and some are consumed by
 *   interaction, the scroll-snap API or containing-block layout —
 *   but nothing paints from them (see
 *   [CssPaintDenominator.declaredOnlyReasons]).
 */
public enum class CssPaintSupport {
    PAINTED,
    PARTIAL,
    DECLARED_ONLY,
}

/**
 * The painted denominator: of the [CssDenominator] properties the
 * frontend interprets (283/283 at the time of writing), how many
 * actually paint through the shared renderer into the display list
 * the app consumes. Interpreted is not painted — a typed prop nobody
 * reads changes no pixel — so this classification is probe-verified
 * separately: the test suite applies every property in an enabling
 * scene (flex item, scrollport, table, multicol, …), renders
 * frontend → renderer, and fails when the observed display-list
 * change disagrees with the tier declared here. A renderer change
 * that starts or stops painting a property therefore breaks the
 * probe until this file is updated, instead of silently inflating
 * the counts.
 *
 * Honest limits: [PAINTED] means the representative probe value
 * paints correctly in its scene, not that the property's full value
 * grammar paints (gradients with `url()` layers, 3D transforms and
 * similar subsets stay partial or declared, with reasons). Paint is
 * judged at the display list; the app surface declares its own
 * limits on top (image placeholders, three blend modes compositing
 * unblended), which the partial reasons name where they apply.
 * Coverage stays UNPROVEN until oracle evidence exists.
 */
public object CssPaintDenominator {
    /** Properties that paint as CSS specifies for the probe value. */
    public val painted: Set<String> = PAINTED_PROPERTIES

    /** Properties that paint incompletely or approximately. */
    public val partial: Set<String> = PARTIAL_REASONS.keys

    /** Properties that change no paint in their enabling scene. */
    public val declaredOnly: Set<String> = DECLARED_ONLY_REASONS.keys

    /** Why each partial property is not fully painted. */
    public val partialReasons: Map<String, String> = PARTIAL_REASONS

    /** Why each declared-only property paints nothing (yet). */
    public val declaredOnlyReasons: Map<String, String> = DECLARED_ONLY_REASONS

    /** How many denominator properties paint fully. */
    public val paintedCount: Int get() = painted.size

    /** How many denominator properties paint partially. */
    public val partialCount: Int get() = partial.size

    /** How many denominator properties paint nothing. */
    public val declaredOnlyCount: Int get() = declaredOnly.size

    /** The paint tier of [name], or null when outside the denominator. */
    public fun paintSupportOf(name: String): CssPaintSupport? = when (name) {
        in painted -> CssPaintSupport.PAINTED
        in partial -> CssPaintSupport.PARTIAL
        in declaredOnly -> CssPaintSupport.DECLARED_ONLY
        else -> null
    }
}

private val PAINTED_PROPERTIES: Set<String> = setOf(
    // display-box
    "display", "visibility", "opacity", "box-sizing", "width", "height",
    "min-width", "max-width", "min-height", "max-height", "aspect-ratio",
    "overflow", "overflow-x", "overflow-y", "overflow-block", "overflow-inline",
    "inline-size", "block-size", "min-inline-size", "max-inline-size",
    "min-block-size", "max-block-size",
    // margin-padding
    "margin", "margin-top", "margin-right", "margin-bottom", "margin-left",
    "margin-inline", "margin-block", "margin-inline-start", "margin-inline-end",
    "margin-block-start", "margin-block-end",
    "padding", "padding-top", "padding-right", "padding-bottom", "padding-left",
    "padding-inline", "padding-block", "padding-inline-start", "padding-inline-end",
    "padding-block-start", "padding-block-end",
    // border-outline
    "border", "border-style", "border-radius",
    "border-start-start-radius", "border-start-end-radius",
    "border-end-start-radius", "border-end-end-radius",
    "border-top", "border-right", "border-bottom", "border-left",
    "border-top-style", "border-right-style", "border-bottom-style", "border-left-style",
    "border-spacing",
    "outline", "outline-width", "outline-style", "outline-color", "outline-offset",
    // background
    "background-color", "background-position", "background-size",
    "background-repeat", "background-origin", "background-clip",
    // flex-grid-align
    "flex", "flex-grow", "flex-shrink", "flex-basis", "flex-direction",
    "flex-wrap", "flex-flow", "order", "justify-content", "align-items",
    "align-content", "align-self", "justify-items", "justify-self",
    "place-items", "place-content", "place-self", "gap", "row-gap", "column-gap",
    "grid", "grid-template", "grid-template-columns", "grid-template-rows",
    "grid-template-areas", "grid-auto-columns", "grid-auto-rows", "grid-auto-flow",
    "grid-column", "grid-row", "grid-column-start", "grid-column-end",
    "grid-row-start", "grid-row-end", "grid-area",
    // positioning
    "position", "top", "right", "bottom", "left", "inset", "inset-inline",
    "inset-block", "inset-inline-start", "inset-inline-end",
    "inset-block-start", "inset-block-end", "z-index", "clip",
    // text-font
    "color", "font-size", "line-height", "letter-spacing",
    "text-decoration", "text-decoration-line", "text-decoration-style",
    "text-decoration-color", "text-decoration-thickness", "text-transform",
    "text-indent", "text-align-last", "line-clamp", "text-overflow",
    "white-space", "word-break", "overflow-wrap", "direction",
    "vertical-align", "tab-size", "quotes", "accent-color",
    // list-table
    "list-style", "list-style-type", "caption-side", "empty-cells",
    // transform-motion
    "transform-origin", "translate", "rotate", "scale",
    // effects
    "isolation",
    // interaction-scroll
    "content", "counter-reset", "counter-set", "counter-increment",
    "scrollbar-width", "scrollbar-color",
    // multicol-fragmentation
    "columns", "column-count", "column-width", "column-rule", "column-span",
)

private val PARTIAL_REASONS: Map<String, String> = mapOf(
    "all" to "resets author declarations; UA-seeded defaults (link underline) remain",
    "border-width" to "paints without a border-style; CSS requires a non-none style",
    "border-color" to "paints without a border-style; CSS requires a non-none style",
    "border-top-width" to "paints without a border-style; CSS requires a non-none style",
    "border-right-width" to "paints without a border-style; CSS requires a non-none style",
    "border-bottom-width" to "paints without a border-style; CSS requires a non-none style",
    "border-left-width" to "paints without a border-style; CSS requires a non-none style",
    "border-top-color" to "paints without a border-style; CSS requires a non-none style",
    "border-right-color" to "paints without a border-style; CSS requires a non-none style",
    "border-bottom-color" to "paints without a border-style; CSS requires a non-none style",
    "border-left-color" to "paints without a border-style; CSS requires a non-none style",
    "border-collapse" to "suppresses border-spacing; adjoining cell borders do not merge",
    "background" to "url() layers are never fetched and paint nothing",
    "background-image" to "url() layers are never fetched and paint nothing",
    "background-attachment" to "fixed positions against the viewport; local uses the declared scroll offset only",
    "background-blend-mode" to "app composites hard-light/soft-light/plus-darker unblended",
    "clip-path" to "path()/url() degrade to no clip; basic shapes paint",
    "font" to "family maps to generic families only; variant/stretch subsets",
    "font-family" to "generic families map; unbundled named families fall back",
    "font-weight" to "numeric weight collapses to bold at 500+ in the base text paint",
    "font-style" to "oblique paints as italic",
    "font-variant" to "small-caps paints; other variant axes are declared",
    "font-variation-settings" to "only the wght axis paints (as font weight)",
    "word-spacing" to "display list carries it; the app text painter ignores it",
    "text-align" to "justify behaves as start (no space stretching)",
    "text-shadow" to "blur is layered offset copies, not a Gaussian blur",
    "hyphens" to "auto breaks at soft hyphens only; no hyphenation dictionary",
    "list-style-position" to "inside/outside indent approximates; wrapped lines keep the hanging indent",
    "table-layout" to "fixed shares equally; auto approximates content columns by cell text length",
    "transform" to "2D functions paint; 3D functions are dropped",
    "filter" to "opacity/drop-shadow/containing-block paint; blur and color functions are declared",
    "backdrop-filter" to "forms a containing block; the backdrop itself is not filtered",
    "box-shadow" to "blur is layered expanding rects, not a Gaussian blur",
    "mix-blend-mode" to "app composites hard-light/soft-light/plus-darker unblended",
    "mask-image" to "gradient masks paint; url() masks are never fetched",
    "object-fit" to "carried as contentScale; the app paints an image placeholder",
    "object-position" to "keyword fractions carried; placeholder surface cannot show the shift",
    "will-change" to "transform/filter values form a containing block; nothing else paints",
    "break-before" to "forces a column break in multicol; page breaks read as column breaks",
    "break-after" to "forces a column break in multicol; page breaks read as column breaks",
    "container-type" to "queries evaluate against the converter-computed container size, not laid-out measurement",
    "border-image" to "nine-slice paints gradient sources; url() sources are never fetched and paint nothing",
    "border-image-source" to "gradient sources paint; url() sources are never fetched",
    "border-image-slice" to "slices the gradient image area; url() sources paint nothing",
    "border-image-width" to "sizes the nine-slice regions; url() sources paint nothing",
    "border-image-outset" to "expands the nine-slice area; url() sources paint nothing",
    "border-image-repeat" to "stretch/repeat/round/space tile the gradient; url() sources paint nothing",
    "animation" to "keyframes sample at render time for the animatable property subset",
    "animation-name" to "resolves @keyframes onto the node; unknown names are a no-op",
    "animation-duration" to "sampled deterministically; scroll-driven auto duration is declared",
    "animation-timing-function" to "cubic-bezier/steps/linear sample; other easings degrade declared",
    "animation-delay" to "negative delays and fill phases sample at render time",
    "animation-iteration-count" to "fractional and infinite counts sample at render time",
    "animation-direction" to "all four directions sample at render time",
    "animation-fill-mode" to "all four fill modes sample at render time",
    "animation-play-state" to "paused is the load state; no play/pause history in a deterministic sampler",
)

private val DECLARED_ONLY_REASONS: Map<String, String> = mapOf(
    "contain" to "size containment only collapses content-sized axes for container sizing; no containment layout paint",
    "content-visibility" to "content skipping is not modelled",
    "float" to "float layout is not modelled",
    "clear" to "float layout is not modelled",
    "font-stretch" to "no glyph-width scaling in the text paint",
    "font-kerning" to "no kerning control in the text paint",
    "font-feature-settings" to "OpenType features are not applied",
    "text-rendering" to "no text rendering mode switch",
    "unicode-bidi" to "bidi embedding levels are not modelled",
    "writing-mode" to "vertical writing modes are not modelled (horizontal-tb only)",
    "text-justify" to "justified space stretching is not modelled",
    "caret-color" to "no caret paints in a static preview",
    "text-size-adjust" to "no automatic text inflation to adjust",
    "list-style-image" to "marker image is never fetched; text marker remains",
    "transform-style" to "3D rendering context is not modelled",
    "perspective" to "3D projection is not modelled",
    "backface-visibility" to "3D projection is not modelled",
    "transition" to "pure sampler exists; no style-change event triggers it in a static preview",
    "transition-property" to "pure sampler exists; no style-change event triggers it in a static preview",
    "transition-duration" to "pure sampler exists; no style-change event triggers it in a static preview",
    "transition-timing-function" to "pure sampler exists; no style-change event triggers it in a static preview",
    "transition-delay" to "pure sampler exists; no style-change event triggers it in a static preview",
    "image-rendering" to "no image pixels are loaded to resample",
    "cursor" to "consumed by the app interaction layer, not paint",
    "pointer-events" to "consumed by the app interaction layer, not paint",
    "user-select" to "consumed by the app interaction layer, not paint",
    "resize" to "consumed by the app interaction layer, not paint",
    "scroll-behavior" to "no scroll animation in a static preview",
    "scroll-margin" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-top" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-right" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-bottom" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-left" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-block" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-block-start" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-block-end" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-inline" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-inline-start" to "consumed by the scroll-snap API, not paint",
    "scroll-margin-inline-end" to "consumed by the scroll-snap API, not paint",
    "scroll-padding" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-top" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-right" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-bottom" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-left" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-block" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-block-start" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-block-end" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-inline" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-inline-start" to "consumed by the scroll-snap API, not paint",
    "scroll-padding-inline-end" to "consumed by the scroll-snap API, not paint",
    "touch-action" to "consumed by the app interaction layer, not paint",
    "appearance" to "native control appearance is not modelled",
    "overscroll-behavior" to "no scroll chaining in a static preview",
    "overscroll-behavior-x" to "no scroll chaining in a static preview",
    "overscroll-behavior-y" to "no scroll chaining in a static preview",
    "scroll-snap-type" to "consumed by the scroll-snap API; paint does not auto-snap",
    "scroll-snap-align" to "consumed by the scroll-snap API; paint does not auto-snap",
    "break-inside" to "honored by construction: no child fragments across columns",
    "orphans" to "no line fragmentation across columns to govern",
    "widows" to "no line fragmentation across columns to govern",
    "fill" to "SVG shapes paint as placeholders; presentation props are declared",
    "stroke" to "SVG shapes paint as placeholders; presentation props are declared",
    "stroke-width" to "SVG shapes paint as placeholders; presentation props are declared",
    "stroke-dasharray" to "SVG shapes paint as placeholders; presentation props are declared",
    "stroke-linecap" to "SVG shapes paint as placeholders; presentation props are declared",
)
