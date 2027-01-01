package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.NodeKind
import dev.rotalexdev.anything.preview.unified.ir.NodeKinds
import dev.rotalexdev.anything.preview.unified.ir.Role

/**
 * Element vocabulary of this frontend: the HTML elements this subset maps to
 * shared IR kinds. This table is the implementation, not a coverage
 * denominator: HTML is a living standard and this frontend does not claim a
 * percentage of it (coverage stays UNPROVEN without oracle evidence).
 * Elements outside the table are not dropped: they become `html.<tag>` nodes
 * with a `html.unknown-element` warning, children included — that is also how
 * custom elements degrade, since no definition is ever executed or fetched.
 *
 * Some kinds are contextual and therefore absent or provisional here:
 * `input` depends on its `type`, containers become row/column/grid/scroll
 * from CSS `display`/`overflow`, and `a`/`span`-family inline elements map to
 * text. The converter applies those rules over this base table.
 */
internal val ELEMENT_KINDS: Map<String, NodeKind> = mapOf(
    // Document structure and layout containers (block flow -> column).
    "html" to NodeKinds.Scaffold,
    "body" to NodeKinds.Column,
    "header" to NodeKinds.TopBar,
    "footer" to NodeKinds.BottomBar,
    "nav" to NodeKinds.Row,
    "main" to NodeKinds.Column,
    "section" to NodeKinds.Column,
    "article" to NodeKinds.Column,
    "aside" to NodeKinds.Column,
    "div" to NodeKinds.Column,
    "form" to NodeKinds.Column,
    "fieldset" to NodeKinds.Card,
    "figure" to NodeKinds.Column,
    "blockquote" to NodeKinds.Surface,
    "address" to NodeKinds.Column,
    "search" to NodeKinds.Column,
    "hgroup" to NodeKinds.Column,
    "details" to NodeKind("html.details"),
    "summary" to NodeKinds.Row,
    "dialog" to NodeKinds.Dialog,
    "ul" to NodeKinds.List,
    "ol" to NodeKinds.List,
    "menu" to NodeKinds.List,
    "li" to NodeKinds.Row,
    "dl" to NodeKinds.Column,
    "dt" to NodeKinds.Text,
    "dd" to NodeKinds.Column,
    "table" to NodeKinds.Grid,
    "tr" to NodeKinds.Row,
    "td" to NodeKinds.Box,
    "th" to NodeKinds.Box,
    "caption" to NodeKinds.Text,
    "hr" to NodeKinds.Divider,
    "br" to NodeKinds.Spacer,
    // Text and inline content.
    "h1" to NodeKinds.Text,
    "h2" to NodeKinds.Text,
    "h3" to NodeKinds.Text,
    "h4" to NodeKinds.Text,
    "h5" to NodeKinds.Text,
    "h6" to NodeKinds.Text,
    "p" to NodeKinds.Text,
    "span" to NodeKinds.Text,
    "a" to NodeKinds.Text,
    "label" to NodeKinds.Text,
    "legend" to NodeKinds.Text,
    "figcaption" to NodeKinds.Text,
    "strong" to NodeKinds.Text,
    "em" to NodeKinds.Text,
    "b" to NodeKinds.Text,
    "i" to NodeKinds.Text,
    "u" to NodeKinds.Text,
    "s" to NodeKinds.Text,
    "small" to NodeKinds.Text,
    "sub" to NodeKinds.Text,
    "sup" to NodeKinds.Text,
    "mark" to NodeKinds.Text,
    "abbr" to NodeKinds.Text,
    "cite" to NodeKinds.Text,
    "q" to NodeKinds.Text,
    "code" to NodeKinds.Text,
    "kbd" to NodeKinds.Text,
    "samp" to NodeKinds.Text,
    "var" to NodeKinds.Text,
    "time" to NodeKinds.Text,
    "data" to NodeKinds.Text,
    "dfn" to NodeKinds.Text,
    "pre" to NodeKinds.Text,
    // Media and embedded content (declared, never fetched or executed).
    "img" to NodeKinds.Image,
    "picture" to NodeKinds.Image,
    "progress" to NodeKinds.Progress,
    "meter" to NodeKinds.Progress,
    "svg" to NodeKind("html.svg"),
    "canvas" to NodeKind("html.canvas"),
    "video" to NodeKind("html.video"),
    "audio" to NodeKind("html.audio"),
    "iframe" to NodeKind("html.iframe"),
    "object" to NodeKind("html.object"),
    "embed" to NodeKind("html.embed"),
    "map" to NodeKind("html.map"),
    // Interactive controls (`input` is refined by type in the converter).
    "button" to NodeKinds.Button,
    "input" to NodeKinds.TextField,
    "textarea" to NodeKinds.TextField,
    "select" to NodeKind("html.select"),
    "option" to NodeKind("html.option"),
    "optgroup" to NodeKind("html.optgroup"),
    "datalist" to NodeKind("html.datalist"),
    "output" to NodeKinds.Text,
    "ins" to NodeKinds.Text,
    "del" to NodeKinds.Text,
    "bdi" to NodeKinds.Text,
    "bdo" to NodeKinds.Text,
    "ruby" to NodeKinds.Text,
    "rt" to NodeKinds.Text,
    "rp" to NodeKinds.Text,
    "slot" to NodeKinds.Box,
)

/** Heading level per tag; headings also get a default font size (see converter). */
internal val HEADING_LEVELS: Map<String, Int> = mapOf(
    "h1" to 1,
    "h2" to 2,
    "h3" to 3,
    "h4" to 4,
    "h5" to 5,
    "h6" to 6,
)

/** Default heading font sizes in sp, the usual browser `em` scale at a 16sp base. */
internal val HEADING_FONT_SIZES: Map<String, Double> = mapOf(
    "h1" to 32.0,
    "h2" to 24.0,
    "h3" to 18.72,
    "h4" to 16.0,
    "h5" to 13.28,
    "h6" to 10.72,
)

/** Inline elements flattened to a text node when they hold only inline content. */
internal val INLINE_TAGS: Set<String> = setOf(
    "span", "a", "label", "strong", "em", "b", "i", "u", "s", "small", "sub", "sup",
    "mark", "abbr", "cite", "q", "code", "kbd", "samp", "var", "time", "data", "dfn",
    "output", "bdi", "bdo", "ruby", "rt", "rp", "wbr",
)

/** Elements that never have children or an end tag. */
internal val VOID_ELEMENTS: Set<String> = setOf(
    "area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta",
    "param", "source", "track", "wbr",
)

/**
 * Raw-text elements: content is character data up to the matching end tag,
 * never markup. `script` content is captured only to be discarded by the
 * converter (never executed); `style` content is the CSS input; `title` and
 * `textarea` are RCDATA (entities decoded, tags not recognized).
 */
internal val RAW_TEXT_ELEMENTS: Set<String> = setOf("script", "style", "title", "textarea")

/** Elements whose end tag HTML allows omitting; left open at EOF they do not warn. */
internal val OPTIONAL_END_TAGS: Set<String> = setOf(
    "html", "head", "body", "p", "li", "dt", "dd", "tr", "td", "th", "thead",
    "tbody", "tfoot", "option", "optgroup", "colgroup", "caption", "rt", "rp",
)

/**
 * Implied end tags (subset of the HTML tree-construction rules): when a start
 * tag on the right appears, an open element on the left is closed first.
 * This is what makes `<ul><li>a<li>b</ul>` and `<p>one<p>two` parse as
 * siblings instead of nesting forever.
 */
internal val IMPLIED_CLOSE: Map<String, Set<String>> = mapOf(
    "p" to setOf(
        "address", "article", "aside", "blockquote", "details", "div", "dl",
        "fieldset", "figcaption", "figure", "footer", "form", "h1", "h2", "h3",
        "h4", "h5", "h6", "header", "hgroup", "hr", "main", "menu", "nav", "ol",
        "p", "pre", "search", "section", "table", "ul",
    ),
    "li" to setOf("li"),
    "dt" to setOf("dt", "dd"),
    "dd" to setOf("dt", "dd"),
    "tr" to setOf("tr"),
    "td" to setOf("td", "th", "tr"),
    "th" to setOf("td", "th", "tr"),
    "thead" to setOf("tbody", "tfoot"),
    "tbody" to setOf("tbody", "tfoot"),
    "option" to setOf("option", "optgroup"),
    "optgroup" to setOf("optgroup"),
    "head" to setOf("body"),
    "a" to setOf("a"),
    "button" to setOf("button"),
    "caption" to setOf("thead", "tbody", "tfoot", "tr"),
    "colgroup" to setOf("thead", "tbody", "tfoot", "tr", "caption"),
)

/** Accessibility role per shared kind; kinds absent here get no role. */
internal val KIND_ROLES: Map<NodeKind, Role> = mapOf(
    NodeKinds.Button to Role.BUTTON,
    NodeKinds.Checkbox to Role.CHECKBOX,
    NodeKinds.Switch to Role.SWITCH,
    NodeKinds.Radio to Role.RADIO_BUTTON,
    NodeKinds.Slider to Role.SLIDER,
    NodeKinds.TextField to Role.TEXT_FIELD,
    NodeKinds.Image to Role.IMAGE,
    NodeKinds.Progress to Role.PROGRESS_BAR,
    NodeKinds.Tab to Role.TAB,
    NodeKinds.Column to Role.CONTAINER,
    NodeKinds.Row to Role.CONTAINER,
    NodeKinds.Box to Role.CONTAINER,
    NodeKinds.Stack to Role.CONTAINER,
    NodeKinds.Grid to Role.CONTAINER,
    NodeKinds.Scroll to Role.CONTAINER,
    NodeKinds.List to Role.CONTAINER,
    NodeKinds.Surface to Role.CONTAINER,
    NodeKinds.Card to Role.CONTAINER,
    NodeKinds.Scaffold to Role.CONTAINER,
)

/** Explicit `role="…"` values mapped to IR roles; anything else stays a raw prop. */
internal val ARIA_ROLES: Map<String, Role> = mapOf(
    "button" to Role.BUTTON,
    "checkbox" to Role.CHECKBOX,
    "switch" to Role.SWITCH,
    "radio" to Role.RADIO_BUTTON,
    "slider" to Role.SLIDER,
    "textbox" to Role.TEXT_FIELD,
    "searchbox" to Role.TEXT_FIELD,
    "img" to Role.IMAGE,
    "heading" to Role.HEADING,
    "tab" to Role.TAB,
    "link" to Role.LINK,
    "progressbar" to Role.PROGRESS_BAR,
)

/** Kinds whose checked state a dispatch toggles in the session. */
internal val TOGGLE_KINDS: Set<NodeKind> = setOf(
    NodeKinds.Checkbox,
    NodeKinds.Radio,
    NodeKinds.Switch,
)

/**
 * Inline-level elements (UA default `display:inline`/`inline-block`):
 * in block flow they shrink to content and pack into line boxes instead
 * of stretching to the container width. The converter marks them with
 * the `inline` prop (author `display` overrides it) plus
 * `alignSelf=start` for flex parents.
 */
internal val INLINE_LEVEL_TAGS: Set<String> = INLINE_TAGS + setOf(
    "button", "input", "select", "textarea", "img", "picture", "video",
    "audio", "canvas", "svg", "progress", "meter", "iframe", "embed",
    "object", "map", "slot", "br",
)
