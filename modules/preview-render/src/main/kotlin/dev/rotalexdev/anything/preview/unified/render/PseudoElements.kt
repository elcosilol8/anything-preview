package dev.rotalexdev.anything.preview.unified.render

import dev.rotalexdev.anything.preview.unified.ir.Bounds
import dev.rotalexdev.anything.preview.unified.ir.UiNode
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * CSS pseudo-element consumption: `::first-letter`, `::first-line`,
 * `::selection`, `::placeholder` and `::marker`.
 *
 * Frontends land these as prefixed typed props on the originating
 * element (`firstLetterColor`, `selectionBackground`,
 * `placeholderFontStyle`, `markerColor`, …; see the HTML frontend's
 * HtmlPseudoElements.kt for the producer side). This file is the
 * consumer: the default text painters segment the node's own text
 * into [TextRun]s, the text-field painter styles its hint, and both
 * renderers paint the list marker as chrome (with layout reserving
 * its box, so it never overlaps the item content).
 *
 * Declared limits, by construction:
 * - Segmentation applies to the node's own text. A pseudo-element
 *   declared on a container whose text lives in child run nodes
 *   (styled inline children the frontend did not flatten) does not
 *   reach into those children; a universal `::selection` still
 *   covers every element because the frontend emits it per element.
 * - The first-line range comes from the deterministic measurer's
 *   wrap at the painted bounds width; a surface wrapping with real
 *   fonts may break the line elsewhere, and the run then covers
 *   the measured first line, not the surface's.
 * - Layout does not re-wrap around a larger first letter/first
 *   line: the leaf height grows by the segment's extra line height
 *   (see [firstSegmentExtraHeight]) and the glyphs may overflow
 *   the line box sideways, as a non-float first letter does.
 * - `text-decoration-color`/`-style` and a segment `line-height`
 *   beyond the height bump are not painted: [TextRun] has no
 *   decoration color and span line height is a paragraph property
 *   surfaces do not take per range.
 * - The marker box is reserved in flow for both
 *   `list-style-position` values: inside reserves the marker's own
 *   width, outside reserves a hanging indent of at least two em
 *   with the marker at its start (with no UA list padding in the
 *   IR, an outside marker painted into the margin would fall off
 *   the item's edge instead of sitting in reserved space).
 */

/** Which text segments a painter asks [styledText] to segment. */
internal enum class PseudoSegment { FirstLetter, FirstLine, Selection }

/** One pseudo-element's declared style, parsed from prefixed props. */
internal data class PseudoStyle(
    val displayNone: Boolean,
    val color: Argb?,
    val background: Argb?,
    val fontSize: Double?,
    val fontWeight: Int?,
    val italic: Boolean?,
    val fontFamily: String?,
    val textTransform: String?,
    val opacity: Double,
    val letterSpacing: Double?,
    val lineHeight: Double?,
    val underline: Boolean,
    val strikethrough: Boolean,
)

/** Prop suffixes a frontend may emit after a pseudo-element prefix. */
private val PSEUDO_SUFFIXES: List<String> = listOf(
    "Display", "Color", "Background", "FontSize", "FontWeight", "FontStyle",
    "FontFamily", "TextTransform", "Opacity", "TextDecorationLine",
    "TextDecorationStyle", "TextDecorationColor", "LetterSpacing", "LineHeight",
)

/** The pseudo-element style declared under [prefix], or null when undeclared. */
internal fun UiNode.pseudoStyle(prefix: String): PseudoStyle? {
    if (PSEUDO_SUFFIXES.none { prefix + it in props }) return null
    val decoration = propString(prefix + "TextDecorationLine").orEmpty()
    return PseudoStyle(
        displayNone = propString(prefix + "Display") == "none",
        color = propColor(prefix + "Color"),
        background = propColor(prefix + "Background"),
        fontSize = propDp(prefix + "FontSize")?.takeIf { it > 0.0 },
        fontWeight = propDp(prefix + "FontWeight")?.roundToInt()?.coerceIn(1, 1000),
        italic = when (propString(prefix + "FontStyle")) {
            "italic", "oblique" -> true
            "normal" -> false
            else -> null
        },
        fontFamily = propString(prefix + "FontFamily"),
        textTransform = propString(prefix + "TextTransform"),
        opacity = (propDp(prefix + "Opacity") ?: 1.0).coerceIn(0.0, 1.0),
        letterSpacing = propDp(prefix + "LetterSpacing"),
        lineHeight = propDp(prefix + "LineHeight")?.takeIf { it > 0.0 },
        underline = "underline" in decoration,
        strikethrough = "line-through" in decoration,
    )
}

/** This style as a run over `[start, endExclusive)`, opacity folded into colors. */
private fun PseudoStyle.toRun(start: Int, endExclusive: Int, base: TextPaint): TextRun = TextRun(
    start = start,
    endExclusive = endExclusive,
    color = color?.multipliedAlpha(opacity)
        ?: if (opacity < 1.0) base.color.multipliedAlpha(opacity) else null,
    background = background?.multipliedAlpha(opacity),
    fontSize = fontSize,
    fontWeight = fontWeight,
    italic = italic,
    letterSpacing = letterSpacing,
    fontFamily = fontFamily,
    underline = underline,
    strikethrough = strikethrough,
)

/** CSS `text-transform` over one segment; unknown values keep the text. */
private fun transformSegment(text: String, transform: String?): String = when (transform) {
    "uppercase" -> text.uppercase()
    "lowercase" -> text.lowercase()
    "capitalize" -> text.split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecaseChar() }
    }
    else -> text
}

/**
 * Emits [text] with the requested pseudo-element segments as runs:
 * selection under everything, first-line over it, first-letter last
 * (later runs win per attribute). Segment `text-transform`s rewrite
 * the emitted text itself, ranges recomputed over the result. With
 * no pseudo props this emits exactly the plain text command.
 */
internal fun DisplayListBuilder.styledText(
    node: UiNode,
    text: String,
    bounds: Bounds,
    paint: TextPaint,
    measurer: TextMeasurer,
    segments: Set<PseudoSegment>,
) {
    val letter = if (PseudoSegment.FirstLetter in segments) {
        node.pseudoStyle("firstLetter")?.takeUnless { it.displayNone }
    } else {
        null
    }
    val line = if (PseudoSegment.FirstLine in segments) {
        node.pseudoStyle("firstLine")?.takeUnless { it.displayNone }
    } else {
        null
    }
    val selection = if (PseudoSegment.Selection in segments) {
        node.pseudoStyle("selection")?.takeUnless { it.displayNone }
    } else {
        null
    }
    if (letter == null && line == null && selection == null) {
        val caps = node.smallCapsText(text, paint)
        decoratedText(
            node,
            caps?.first ?: text,
            bounds,
            paint,
            measurer,
            caps?.second.orEmpty(),
        )
        return
    }
    val letterRange = if (letter != null) firstLetterRange(text) else null
    val letterStart = letterRange?.first ?: 0
    val letterEnd = letterRange?.let { it.last + 1 } ?: 0
    var lineEnd = if (line != null) firstLineEnd(text, paint, bounds.width, measurer) else text.length
    // An empty first line (leading forced break) must not cut the
    // first letter out of its own line segment.
    if (letterRange != null) lineEnd = max(lineEnd, letterEnd)
    val before = transformSegment(text.substring(0, letterStart), line?.textTransform)
    val letterText = transformSegment(
        text.substring(letterStart, letterEnd),
        letter?.textTransform ?: line?.textTransform,
    )
    val restOfLine = transformSegment(text.substring(letterEnd, lineEnd), line?.textTransform)
    val afterLine = text.substring(lineEnd)
    val painted = before + letterText + restOfLine + afterLine
    val runs = mutableListOf<TextRun>()
    selection?.let { runs += it.toRun(0, painted.length, paint) }
    line?.let { runs += it.toRun(0, before.length + letterText.length + restOfLine.length, paint) }
    letter?.let {
        if (letterRange != null) {
            runs += it.toRun(before.length, before.length + letterText.length, paint)
        }
    }
    val caps = node.smallCapsText(painted, paint)
    decoratedText(
        node,
        caps?.first ?: painted,
        bounds,
        paint,
        measurer,
        (caps?.second.orEmpty() + runs)
            .filter { !it.isEmptyStyle && it.endExclusive > it.start },
    )
}

/**
 * The first-letter segment of [text] as an inclusive range: leading
 * punctuation (quotes, `¡`, `«`, brackets) joins the first grapheme
 * cluster — base plus combining marks, variation selectors, emoji
 * modifiers and ZWJ sequences — per the CSS first typographic unit.
 * Null when the text has no non-space character.
 */
internal fun firstLetterRange(text: String): IntRange? {
    var index = 0
    while (index < text.length && text[index].isWhitespace()) index++
    if (index >= text.length) return null
    val start = index
    while (index < text.length && isLeadingPunctuation(text[index])) {
        index = graphemeEnd(text, index)
    }
    if (index >= text.length) return start until text.length
    return start until graphemeEnd(text, index)
}

private fun isLeadingPunctuation(char: Char): Boolean =
    char.category.name.contains("PUNCTUATION") || char in "«»¿¡\"'([{<"

/** End index (exclusive) of the grapheme cluster starting at [start]. */
private fun graphemeEnd(text: String, start: Int): Int {
    var index = start + Character.charCount(Character.codePointAt(text, start))
    // A regional-indicator pair is one flag grapheme.
    if (isRegionalIndicator(text, start) && index < text.length && isRegionalIndicator(text, index)) {
        index += Character.charCount(Character.codePointAt(text, index))
    }
    while (index < text.length) {
        val codePoint = Character.codePointAt(text, index)
        when {
            isCombining(codePoint) || codePoint in 0xFE00..0xFE0F || codePoint in 0x1F3FB..0x1F3FF ->
                index += Character.charCount(codePoint)
            codePoint == 0x200D && index + 1 < text.length -> {
                // ZWJ joins the next grapheme into this cluster.
                index = graphemeEnd(text, index + 1)
            }
            else -> return index
        }
    }
    return index
}

private fun isRegionalIndicator(text: String, index: Int): Boolean =
    Character.codePointAt(text, index) in 0x1F1E6..0x1F1FF

private fun isCombining(codePoint: Int): Boolean = when (Character.getType(codePoint).toByte()) {
    Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> true
    else -> false
}

/**
 * End index (exclusive) of the first wrapped line of [text] at
 * [width], from the measurer's own wrap. The wrapped line is a
 * prefix of the text modulo collapsed spaces and a taken soft
 * hyphen (painted `-`), so its length is the range end, clamped to
 * the first forced break; declared approximation for uncollapsed
 * input the frontend did not normalize.
 */
internal fun firstLineEnd(text: String, paint: TextPaint, width: Double, measurer: TextMeasurer): Int {
    if (text.isEmpty()) return 0
    val firstLine = measurer.wrap(text, paint, width).firstOrNull() ?: return text.length
    var end = minOf(firstLine.length, text.length)
    val forcedBreak = text.indexOf('\n')
    if (forcedBreak >= 0) end = minOf(end, forcedBreak)
    while (end > 0 && text[end - 1] == '\u00AD') end--
    return end
}

/**
 * Extra first-line height a larger first-letter/first-line segment
 * needs over [base]'s line height, so leaf layout reserves it
 * instead of letting the segment overflow into the next line's box.
 */
internal fun UiNode.firstSegmentExtraHeight(base: TextPaint): Double {
    fun segmentLineHeight(prefix: String): Double {
        val style = pseudoStyle(prefix)?.takeUnless { it.displayNone } ?: return 0.0
        return style.lineHeight ?: style.fontSize?.times(1.25) ?: 0.0
    }
    val segment = max(segmentLineHeight("firstLetter"), segmentLineHeight("firstLine"))
    return max(0.0, segment - base.effectiveLineHeight)
}

/**
 * Paints a text field's placeholder [hint] under `::placeholder`:
 * color, size, weight, style, spacing and opacity override the
 * muted base paint; background, family and decoration ride a run
 * over the whole hint. `display: none` hides the hint entirely.
 */
internal fun DisplayListBuilder.placeholderText(node: UiNode, hint: String, bounds: Bounds, base: TextPaint) {
    val style = node.pseudoStyle("placeholder")
    if (style?.displayNone == true) return
    if (style == null) {
        text(hint, bounds, base, node.id)
        return
    }
    val paint = base.copy(
        color = (style.color ?: base.color).multipliedAlpha(style.opacity),
        fontSize = style.fontSize ?: base.fontSize,
        bold = style.fontWeight?.let { it >= 500 } ?: base.bold,
        italic = style.italic ?: base.italic,
        letterSpacing = style.letterSpacing ?: base.letterSpacing,
    )
    val painted = transformSegment(hint, style.textTransform)
    val run = style.toRun(0, painted.length, base).copy(
        color = null,
        fontSize = null,
        italic = null,
        letterSpacing = null,
    )
    text(painted, bounds, paint, node.id, listOf(run).filter { !it.isEmptyStyle })
}

/** The list marker text to paint, or null (none declared, empty, or `display: none`). */
internal fun UiNode.markerText(): String? {
    if (pseudoStyle("marker")?.displayNone == true) return null
    return propString("marker")?.takeIf { it.isNotEmpty() }
}

/** Marker paint: the node's text paint under `::marker` overrides. */
private fun UiNode.markerPaint(defaultColor: Argb): TextPaint {
    val base = textPaint(defaultColor)
    val style = pseudoStyle("marker") ?: return base
    return base.copy(
        color = (style.color ?: base.color).multipliedAlpha(style.opacity),
        fontSize = style.fontSize ?: base.fontSize,
        bold = style.fontWeight?.let { it >= 500 } ?: base.bold,
        italic = style.italic ?: base.italic,
        letterSpacing = style.letterSpacing ?: base.letterSpacing,
        lineHeight = style.lineHeight ?: base.lineHeight,
    )
}

/** Gap between marker and item content: half an em, unless the marker ends in space. */
private fun markerGap(marker: String, paint: TextPaint): Double =
    if (marker.last().isWhitespace()) 0.0 else paint.fontSize * 0.5

/**
 * Inline space layout reserves for the marker (its measured width
 * plus [markerGap]); 0 when there is no marker to paint. Both
 * layout engines add this to the node's width and shift its
 * children by it, so marker and content never overlap.
 */
internal fun UiNode.markerReserve(measurer: TextMeasurer): Double {
    val marker = markerText() ?: return 0.0
    val paint = markerPaint(Argb.BLACK)
    val painted = transformSegment(marker, pseudoStyle("marker")?.textTransform)
    val width = measurer.measure(painted, paint, Double.POSITIVE_INFINITY).width
    val inline = width + markerGap(painted, paint)
    // list-style-position: inside keeps the marker inline (content
    // starts right after it); outside hangs the content at a fixed
    // indent with the marker in the space before it. The indent is
    // at least two em so short markers still hang.
    return if (propEnum("listStylePosition") == "inside") {
        inline
    } else {
        max(inline, paint.fontSize * 2)
    }
}

/** Marker line height, for the node's height floor in layout. */
internal fun UiNode.markerLineHeight(): Double =
    if (markerText() == null) 0.0 else markerPaint(Argb.BLACK).effectiveLineHeight

/**
 * Paints the list marker in the box layout reserved at the content
 * box's inline start, under `::marker` color/size/weight/style;
 * background, family and decoration ride a run over the marker.
 * The marker text itself already carries any `::marker` content
 * replacement (the frontend resolves it into the `marker` prop).
 */
internal fun DisplayListBuilder.paintMarker(node: UiNode, bounds: Bounds, theme: RenderTheme, measurer: TextMeasurer) {
    val marker = node.markerText() ?: return
    val style = node.pseudoStyle("marker")
    val paint = node.markerPaint(theme.onSurface)
    val painted = transformSegment(marker, style?.textTransform)
    val padding = node.paddingInsets
    val markerWidth = measurer.measure(painted, paint, Double.POSITIVE_INFINITY).width
    val markerBounds = Bounds(
        x = bounds.x + padding.left,
        y = bounds.y + padding.top,
        width = markerWidth,
        height = paint.effectiveLineHeight,
    )
    val runs = style?.let {
        val run = it.toRun(0, painted.length, paint).copy(
            color = null,
            fontSize = null,
            italic = null,
            letterSpacing = null,
        )
        listOf(run).filter { candidate -> !candidate.isEmptyStyle }
    }.orEmpty()
    text(painted, markerBounds, paint, node.id, runs)
}
