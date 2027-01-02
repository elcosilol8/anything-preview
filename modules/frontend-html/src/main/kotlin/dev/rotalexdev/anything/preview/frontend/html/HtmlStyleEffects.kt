package dev.rotalexdev.anything.preview.frontend.html

import dev.rotalexdev.anything.preview.unified.ir.PropValue

/**
 * Effects, multicol/fragmentation and text/counter properties as typed
 * props, validated against their grammars so an unreadable value warns
 * (`html.invalid-value`) and stays raw instead of passing verbatim:
 * `isolation`/`mix-blend-mode`/`font-kerning`/`break-inside`/
 * `column-span` as keyword enums, `background-blend-mode` as a list of
 * blend enums, `clip-path` as a shape enum plus the normalized basic
 * shape, the `columns` family as `multicolCount`/`multicolWidth` (the
 * plain `columnCount` prop already means grid columns), `widows`/
 * `orphans` as positive integers, `quotes` as the unquoted string
 * pairs, `counter-reset`/`counter-set`/`counter-increment` as
 * name-to-integer maps with the spec defaults (0 / 0 / 1) filled in,
 * and `content` as parsed generated-content parts. The counter maps
 * and `content` are consumed by the converter itself (generated
 * `::before`/`::after` text in document order, see HtmlCounters.kt).
 * The renderer consumes `isolation`/`mix-blend-mode` (one group
 * layer per node) and `clip-path` basic shapes (resolved against
 * the node's border box at paint), and the multicol family at
 * layout (`multicolCount`/`multicolWidth`, `column-span: all`,
 * `break-inside` by construction; `widows`/`orphans` stay declared,
 * with no line fragmentation to govern); `background-blend-mode`
 * stays unconsumed because the renderer paints a single background
 * color, with no background layers to blend. Limits: `clip-path`
 * covers the basic shapes (`circle`/`ellipse`/`inset`/`polygon`/
 * `rect`/`xywh`/`path`/`url`/`none`); `path()` data and `url()`
 * targets are preserved, not resolved, and degrade to no clip at
 * paint.
 */
internal fun HtmlConverter.applyEffectsCss(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    applyKeywordEnum(draft, take, invalid, "isolation", "Isolation", ISOLATION_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "mix-blend-mode", "BlendMode", BLEND_MODE_KEYWORDS)
    applyBackgroundBlendMode(draft, take, invalid)
    applyClipPath(draft, take, invalid)
    applyColumns(draft, take, invalid)
    applyKeywordEnum(draft, take, invalid, "column-span", "ColumnSpan", COLUMN_SPAN_KEYWORDS)
    applyKeywordEnum(draft, take, invalid, "break-inside", "BreakInside", BREAK_INSIDE_KEYWORDS)
    applyPositiveInteger(draft, take, invalid, "widows")
    applyPositiveInteger(draft, take, invalid, "orphans")
    applyKeywordEnum(draft, take, invalid, "font-kerning", "FontKerning", FONT_KERNING_KEYWORDS)
    applyQuotes(draft, take, invalid)
    applyCounter(draft, take, invalid, "counter-reset", defaultValue = 0)
    applyCounter(draft, take, invalid, "counter-set", defaultValue = 0)
    applyCounter(draft, take, invalid, "counter-increment", defaultValue = 1)
    applyContent(draft, take, invalid)
}

internal val ISOLATION_KEYWORDS: Map<String, String> = keywordMap("auto", "isolate")

internal val BLEND_MODE_KEYWORDS: Map<String, String> = keywordMap(
    "normal", "multiply", "screen", "overlay", "darken", "lighten",
    "color-dodge", "color-burn", "hard-light", "soft-light",
    "difference", "exclusion", "hue", "saturation", "color", "luminosity",
    "plus-darker", "plus-lighter",
)

internal val COLUMN_SPAN_KEYWORDS: Map<String, String> = keywordMap("none", "all")

internal val BREAK_INSIDE_KEYWORDS: Map<String, String> =
    keywordMap("auto", "avoid", "avoid-page", "avoid-column", "avoid-region")

internal val FONT_KERNING_KEYWORDS: Map<String, String> = keywordMap("auto", "normal", "none")

/** `background-blend-mode`: one blend keyword per background layer. */
internal fun applyBackgroundBlendMode(
    draft: NodeDraft,
    take: (String) -> String?,
    invalid: (String, String, String) -> Unit,
) {
    take("background-blend-mode")?.let { value ->
        val keywords = value.split(',').map { it.trim().lowercase() }
        if (keywords.isEmpty() || keywords.any { it !in BLEND_MODE_KEYWORDS }) {
            invalid(
                "background-blend-mode",
                value,
                "a comma-separated list of ${BLEND_MODE_KEYWORDS.keys.joinToString(", ")}",
            )
        } else {
            draft.props["backgroundBlendMode"] = PropValue.ListVal(
                keywords.map { PropValue.EnumVal("BlendMode", BLEND_MODE_KEYWORDS.getValue(it)) },
            )
        }
    }
}

/**
 * `content`: `normal`/`none` as a `Content` enum, otherwise the parsed
 * parts as a list of typed descriptors (`text:…`, `counter:name:style`,
 * `counters:name:separator:style`, `open-quote`, `attr:name`) plus the
 * parsed value on the draft, which the converter evaluates against the
 * live counters when it generates the box. Image/`url()` content is
 * outside the grammar and stays raw with a warning.
 */
internal fun applyContent(draft: NodeDraft, take: (String) -> String?, invalid: (String, String, String) -> Unit) {
    take("content")?.let { value ->
        val parsed = parseContent(value)
        if (parsed == null) {
            invalid(
                "content",
                value,
                "normal, none, or strings, counter()/counters(), " +
                    "open-quote/close-quote and attr() parts",
            )
        } else {
            draft.contentValue = parsed
            draft.props["content"] = when (parsed) {
                ContentValue.Normal -> PropValue.EnumVal("Content", "Normal")
                ContentValue.None -> PropValue.EnumVal("Content", "None")
                is ContentValue.Parts -> PropValue.ListVal(
                    parsed.parts.map { PropValue.Str(contentPartDescriptor(it)) },
                )
            }
            parsed.altText()?.let { draft.props["contentAlt"] = PropValue.Str(it) }
        }
    }
}

private fun ContentValue.altText(): String? = (this as? ContentValue.Parts)?.alt

private fun contentPartDescriptor(part: ContentPart): String = when (part) {
    is ContentPart.Text -> "text:${part.text}"
    is ContentPart.Counter -> "counter:${part.name}:${part.style}"
    is ContentPart.Counters -> "counters:${part.name}:${part.separator}:${part.style}"
    ContentPart.OpenQuote -> "open-quote"
    ContentPart.CloseQuote -> "close-quote"
    ContentPart.NoOpenQuote -> "no-open-quote"
    ContentPart.NoCloseQuote -> "no-close-quote"
    is ContentPart.Attr -> "attr:${part.name}"
}
