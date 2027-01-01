package dev.rotalexdev.anything.preview.frontend.html

/**
 * The element denominator for HTML coverage: the element vocabulary of
 * the WHATWG HTML standard (the elements defined in its index, without
 * obsolete elements). This list is the *denominator definition*, not a
 * support claim: which of these map to shared IR kinds is derived from
 * the converter's own catalog ([ELEMENT_KINDS] plus the contextual
 * `input` mapping), and the test suite probes every denominator element
 * through the frontend to verify the classification against real
 * evaluation instead of trusting this table.
 *
 * Elements outside [mapped] are not dropped: non-rendered ones
 * (head/meta/link/style/…) are consumed as document structure, and the
 * rest degrade to declared `html.<tag>` nodes with a warning. CSS has
 * no denominator here — properties are interpreted or preserved raw,
 * and no percentage of CSS is claimed. Coverage stays UNPROVEN until
 * oracle evidence exists; a mapped share is not a fidelity level.
 */
public object HtmlDenominator {
    /** Every element in the denominator, in standard-index order. */
    public val elements: List<String> = listOf(
        "html", "head", "title", "base", "link", "meta", "style",
        "body", "article", "section", "nav", "aside", "h1", "h2", "h3",
        "h4", "h5", "h6", "hgroup", "header", "footer", "address",
        "p", "hr", "pre", "blockquote", "ol", "ul", "menu", "li", "dl",
        "dt", "dd", "figure", "figcaption", "main", "search", "div",
        "a", "em", "strong", "small", "s", "cite", "q", "dfn", "abbr",
        "ruby", "rt", "rp", "data", "time", "code", "var", "samp",
        "kbd", "sub", "sup", "i", "b", "u", "mark", "bdi", "bdo",
        "span", "br", "wbr", "ins", "del", "picture", "source", "img",
        "iframe", "embed", "object", "video", "audio", "track", "map",
        "area", "table", "caption", "colgroup", "col", "tbody", "thead",
        "tfoot", "tr", "td", "th", "form", "label", "input", "button",
        "select", "datalist", "optgroup", "option", "textarea",
        "output", "progress", "meter", "fieldset", "legend", "details",
        "summary", "dialog", "script", "noscript", "template", "slot",
        "canvas",
    )

    /** Denominator elements mapped to a shared IR kind by the converter. */
    public val mapped: Set<String> =
        elements.filter { it in ELEMENT_KINDS || it == "input" }.toSet()

    /** Denominator elements that degrade declared instead of mapping. */
    public val degraded: Set<String> = elements.toSet() - mapped

    /** How many denominator elements map to shared kinds. */
    public val mappedCount: Int get() = mapped.size
}
