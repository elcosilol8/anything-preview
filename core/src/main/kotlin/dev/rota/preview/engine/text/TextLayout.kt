package dev.rota.preview.engine.text

import kotlin.math.abs

/**
 * Text measurement and layout (proposal 8): paragraphs split on newlines,
 * segments from break opportunities, greedy or balanced breaking,
 * maxLines with ellipsis (end/middle/start), alignment including
 * justification by space expansion, line height, first baseline,
 * intrinsic widths, hit testing and selection rectangles.
 *
 * Glyph positions are logical-order advances from [FontMetrics]; visual
 * order for RTL runs comes from [Bidi.visualRuns] and is exposed per line
 * so a renderer can draw runs right-to-left.
 */
public enum class EllipsisMode { NONE, END, MIDDLE, START }

public data class TextLayoutParams(
    public val maxWidthPx: Float = Float.MAX_VALUE,
    public val maxLines: Int = Int.MAX_VALUE,
    public val ellipsis: EllipsisMode = EllipsisMode.NONE,
    public val textAlign: TextAlign = TextAlign.START,
    public val textDirection: TextDirection = TextDirection.CONTENT_OR_LTR,
    public val lineHeightPx: Float? = null,
    public val lineSpacingMultiplier: Float = 1f,
    public val lineSpacingExtraPx: Float = 0f,
    public val breakStrategy: BreakStrategy = BreakStrategy.GREEDY,
    public val hyphenation: Hyphenation = Hyphenation.NONE,
    public val includeFontPadding: Boolean = true,
)

public data class LaidOutLine(
    public val start: Int,
    public val end: Int,
    public val text: String,
    public val widthPx: Float,
    public val leftPx: Float,
    public val topPx: Float,
    public val baselinePx: Float,
    public val heightPx: Float,
    public val isRtl: Boolean,
    public val ellipsized: Boolean = false,
    /** Extra width added to each space when justified. */
    public val justificationSpaceExtraPx: Float = 0f,
    public val visualRuns: List<BidiRun> = emptyList(),
)

public data class TextLayoutResult(
    public val lines: List<LaidOutLine>,
    public val widthPx: Float,
    public val heightPx: Float,
    public val firstBaselinePx: Float,
    public val lastBaselinePx: Float,
    public val didExceedMaxLines: Boolean,
    public val paragraphDirection: TextDirection,
) {
    public val lineCount: Int get() = lines.size
}

public data class TextRect(
    public val left: Float,
    public val top: Float,
    public val right: Float,
    public val bottom: Float,
)

public class TextLayoutEngine(
    private val metrics: FontMetrics = ProportionalMetrics(),
) {
    public fun layout(
        annotated: AnnotatedString,
        baseStyle: TextStyle,
        params: TextLayoutParams = TextLayoutParams(),
    ): TextLayoutResult {
        val paragraphRtl = Bidi.isRtlParagraph(annotated.text, params.textDirection)
        val runs = annotated.styleRuns(baseStyle)
        val rawLines = mutableListOf<RawLine>()
        var paragraphStart = 0
        val paragraphs = splitParagraphs(annotated.text)
        for (paragraph in paragraphs) {
            rawLines += layoutParagraph(
                annotated,
                runs,
                paragraph,
                baseStyle,
                params,
                paragraphRtl,
            )
            paragraphStart = paragraph.last + 1
        }
        val limited = applyMaxLines(rawLines, annotated, runs, baseStyle, params)
        return finish(limited, annotated, baseStyle, params, paragraphRtl)
    }

    public fun layout(
        text: String,
        baseStyle: TextStyle,
        params: TextLayoutParams = TextLayoutParams(),
    ): TextLayoutResult = layout(AnnotatedString.plain(text), baseStyle, params)

    /** Width of the longest word (min intrinsic) and longest line (max). */
    public fun intrinsicWidths(
        annotated: AnnotatedString,
        baseStyle: TextStyle,
    ): Pair<Float, Float> {
        val runs = annotated.styleRuns(baseStyle)
        var minWidth = 0f
        var maxWidth = 0f
        for (paragraph in splitParagraphs(annotated.text)) {
            val segments = segmentsOf(annotated, runs, paragraph, baseStyle, Hyphenation.NONE)
            for (segment in segments) {
                minWidth = maxOf(minWidth, segment.widthPx)
            }
            val paragraphWidth = measureRange(annotated, runs, paragraph.first, paragraph.last + 1, baseStyle)
            maxWidth = maxOf(maxWidth, paragraphWidth)
        }
        return minWidth to maxWidth
    }

    public fun measure(text: String, style: TextStyle): Float = metrics.measure(text, style)

    private data class RawLine(
        val start: Int,
        val end: Int,
        val widthPx: Float,
        val ellipsized: Boolean = false,
        val displayText: String? = null,
    )

    private fun splitParagraphs(text: String): List<IntRange> {
        val paragraphs = mutableListOf<IntRange>()
        var start = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                paragraphs += start until i
                start = i + 1
            }
        }
        paragraphs += start until text.length
        return paragraphs
    }

    private fun layoutParagraph(
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        paragraph: IntRange,
        baseStyle: TextStyle,
        params: TextLayoutParams,
        paragraphRtl: Boolean,
    ): List<RawLine> {
        val paragraphStyle = annotated.paragraphStyleAt(paragraph.first)
        val firstIndent = paragraphStyle?.firstLineIndentPx ?: 0f
        val restIndent = paragraphStyle?.restIndentPx ?: 0f
        if (paragraph.isEmpty()) {
            return listOf(RawLine(paragraph.first, paragraph.first, 0f))
        }
        val segments = segmentsOf(annotated, runs, paragraph, baseStyle, params.hyphenation)
        val ranges = when (params.breakStrategy) {
            BreakStrategy.GREEDY -> LineBreaking.greedy(
                segments,
                params.maxWidthPx,
                firstIndent,
                restIndent,
            )
            BreakStrategy.BALANCED -> LineBreaking.balanced(
                segments,
                params.maxWidthPx,
                firstIndent,
                restIndent,
            )
        }
        return ranges.map { range ->
            val first = segments[range.first]
            val last = segments[range.last]
            val width = measureRange(annotated, runs, first.start, last.end, baseStyle, trimEnd = true)
            RawLine(first.start, last.end, width)
        }
    }

    /**
     * Word segments with measured widths. A segment is text up to the next
     * break opportunity; its trailing spaces are measured separately so
     * line width can exclude them.
     */
    private fun segmentsOf(
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        paragraph: IntRange,
        baseStyle: TextStyle,
        hyphenation: Hyphenation,
    ): List<TextSegment> {
        val text = annotated.text
        val paragraphText = text.substring(paragraph.first, paragraph.last + 1)
        val breaks = BreakOpportunities.find(paragraphText)
            .map { it + paragraph.first }
            .toMutableList()
        if (hyphenation != Hyphenation.NONE) {
            addHyphenationBreaks(text, paragraph, breaks)
        }
        val boundaries = (listOf(paragraph.first) + breaks + listOf(paragraph.last + 1))
            .distinct().sorted()
        val segments = mutableListOf<TextSegment>()
        for (i in 0 until boundaries.size - 1) {
            val start = boundaries[i]
            val end = boundaries[i + 1]
            if (start >= end) continue
            var contentEnd = end
            while (contentEnd > start && text[contentEnd - 1] == ' ') contentEnd--
            val width = measureRange(annotated, runs, start, contentEnd, baseStyle)
            val spaceWidth = measureRange(annotated, runs, contentEnd, end, baseStyle)
            segments += TextSegment(start, end, width, spaceWidth)
        }
        return segments
    }

    private fun addHyphenationBreaks(
        text: String,
        paragraph: IntRange,
        breaks: MutableList<Int>,
    ) {
        var wordStart = paragraph.first
        var index = paragraph.first
        while (index <= paragraph.last + 1) {
            if (index == paragraph.last + 1 || text[index] == ' ') {
                val word = text.substring(wordStart, index)
                for (point in BreakOpportunities.hyphenationPoints(word)) {
                    breaks += wordStart + point
                }
                wordStart = index + 1
            }
            index++
        }
    }

    /** Measured width of [start, end) honoring per-run styles. */
    public fun measureRange(
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        start: Int,
        end: Int,
        baseStyle: TextStyle,
        trimEnd: Boolean = false,
    ): Float {
        var effectiveEnd = end
        if (trimEnd) {
            while (effectiveEnd > start && annotated.text[effectiveEnd - 1] == ' ') {
                effectiveEnd--
            }
        }
        var width = 0f
        for (run in runs) {
            val from = maxOf(run.start, start)
            val to = minOf(run.end, effectiveEnd)
            if (from >= to) continue
            width += metrics.measure(annotated.text.substring(from, to), run.textStyle)
        }
        if (runs.isEmpty() && effectiveEnd > start) {
            width = metrics.measure(annotated.text.substring(start, effectiveEnd), baseStyle)
        }
        return width
    }

    private fun applyMaxLines(
        rawLines: List<RawLine>,
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        baseStyle: TextStyle,
        params: TextLayoutParams,
    ): Pair<List<RawLine>, Boolean> {
        if (rawLines.size <= params.maxLines) return rawLines to false
        val kept = rawLines.take(params.maxLines).toMutableList()
        if (params.ellipsis != EllipsisMode.NONE && kept.isNotEmpty()) {
            val lastIndex = kept.size - 1
            val last = kept[lastIndex]
            // The ellipsized line reflows the remaining text into one line.
            val remainingStart = last.start
            val remainingEnd = rawLines.last().end
            kept[lastIndex] = ellipsize(
                annotated,
                runs,
                remainingStart,
                remainingEnd,
                baseStyle,
                params,
            )
        }
        return kept to true
    }

    private fun ellipsize(
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        start: Int,
        end: Int,
        baseStyle: TextStyle,
        params: TextLayoutParams,
    ): RawLine {
        val ellipsis = "…"
        val ellipsisWidth = metrics.measure(ellipsis, baseStyle)
        val available = params.maxWidthPx - ellipsisWidth
        val text = annotated.text
        val display = when (params.ellipsis) {
            EllipsisMode.END, EllipsisMode.NONE -> {
                val cut = fitEnd(annotated, runs, start, end, baseStyle, available)
                text.substring(start, cut).trimEnd() + ellipsis
            }
            EllipsisMode.START -> {
                val cut = fitStart(annotated, runs, start, end, baseStyle, available)
                ellipsis + text.substring(cut, end).trimStart()
            }
            EllipsisMode.MIDDLE -> {
                val half = available / 2f
                val headCut = fitEnd(annotated, runs, start, end, baseStyle, half)
                val tailCut = fitStart(annotated, runs, headCut, end, baseStyle, half)
                text.substring(start, headCut).trimEnd() + ellipsis +
                    text.substring(tailCut, end).trimStart()
            }
        }
        return RawLine(
            start = start,
            end = end,
            widthPx = metrics.measure(display, baseStyle),
            ellipsized = true,
            displayText = display,
        )
    }

    /** Largest end index whose measured width fits [available]. */
    private fun fitEnd(
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        start: Int,
        end: Int,
        baseStyle: TextStyle,
        available: Float,
    ): Int {
        var low = start
        var high = end
        while (low < high) {
            val mid = (low + high + 1) / 2
            val width = measureRange(annotated, runs, start, mid, baseStyle, trimEnd = true)
            if (width <= available) low = mid else high = mid - 1
        }
        return low
    }

    private fun fitStart(
        annotated: AnnotatedString,
        runs: List<StyleRun>,
        start: Int,
        end: Int,
        baseStyle: TextStyle,
        available: Float,
    ): Int {
        var low = start
        var high = end
        while (low < high) {
            val mid = (low + high) / 2
            val width = measureRange(annotated, runs, mid, end, baseStyle)
            if (width <= available) high = mid else low = mid + 1
        }
        return low
    }

    private fun finish(
        limited: Pair<List<RawLine>, Boolean>,
        annotated: AnnotatedString,
        baseStyle: TextStyle,
        params: TextLayoutParams,
        paragraphRtl: Boolean,
    ): TextLayoutResult {
        val (rawLines, exceeded) = limited
        val values = metrics.values(baseStyle)
        val naturalLineHeight = values.lineHeightPx
        val lineHeight = (params.lineHeightPx
            ?: naturalLineHeight * params.lineSpacingMultiplier +
            params.lineSpacingExtraPx)
        val ascent = if (params.includeFontPadding) values.topPx else values.ascentPx
        val lines = mutableListOf<LaidOutLine>()
        var top = 0f
        for ((index, raw) in rawLines.withIndex()) {
            val paragraphStyle = annotated.paragraphStyleAt(raw.start)
            val align = paragraphStyle?.textAlign ?: params.textAlign
            val indent = if (index == 0) {
                paragraphStyle?.firstLineIndentPx ?: 0f
            } else {
                paragraphStyle?.restIndentPx ?: 0f
            }
            val isLastLine = index == rawLines.size - 1
            val justifyExtra = justificationExtra(raw, annotated, params, align, isLastLine)
            val displayWidth = if (justifyExtra > 0f) params.maxWidthPx else raw.widthPx
            val left = alignmentLeft(align, displayWidth, params.maxWidthPx, paragraphRtl) + indent
            val lineText = raw.displayText
                ?: annotated.text.substring(raw.start, raw.end).trimEnd()
            lines += LaidOutLine(
                start = raw.start,
                end = raw.end,
                text = lineText,
                widthPx = displayWidth,
                leftPx = left,
                topPx = top,
                baselinePx = top - ascent,
                heightPx = lineHeight,
                isRtl = paragraphRtl,
                ellipsized = raw.ellipsized,
                justificationSpaceExtraPx = justifyExtra,
                visualRuns = Bidi.visualRuns(lineText, if (paragraphRtl) 1 else 0),
            )
            top += lineHeight
        }
        val width = lines.maxOfOrNull { it.leftPx + it.widthPx } ?: 0f
        return TextLayoutResult(
            lines = lines,
            widthPx = width,
            heightPx = top,
            firstBaselinePx = lines.firstOrNull()?.baselinePx ?: 0f,
            lastBaselinePx = lines.lastOrNull()?.baselinePx ?: 0f,
            didExceedMaxLines = exceeded,
            paragraphDirection = if (paragraphRtl) TextDirection.RTL else TextDirection.LTR,
        )
    }

    private fun justificationExtra(
        raw: RawLine,
        annotated: AnnotatedString,
        params: TextLayoutParams,
        align: TextAlign,
        isLastLine: Boolean,
    ): Float {
        if (align != TextAlign.JUSTIFY || isLastLine || raw.ellipsized) return 0f
        if (params.maxWidthPx == Float.MAX_VALUE) return 0f
        val spaces = annotated.text.substring(raw.start, raw.end).count { it == ' ' }
        if (spaces == 0) return 0f
        val slack = params.maxWidthPx - raw.widthPx
        return if (slack > 0f) slack / spaces else 0f
    }

    private fun alignmentLeft(
        align: TextAlign,
        lineWidth: Float,
        maxWidth: Float,
        paragraphRtl: Boolean,
    ): Float {
        if (maxWidth == Float.MAX_VALUE) return 0f
        val slack = (maxWidth - lineWidth).coerceAtLeast(0f)
        return when (align) {
            TextAlign.LEFT, TextAlign.JUSTIFY -> 0f
            TextAlign.RIGHT -> slack
            TextAlign.CENTER -> slack / 2f
            TextAlign.START -> if (paragraphRtl) slack else 0f
            TextAlign.END -> if (paragraphRtl) 0f else slack
        }
    }

    /** Character offset nearest to a point, for tap-to-cursor. */
    public fun offsetForPosition(
        result: TextLayoutResult,
        annotated: AnnotatedString,
        baseStyle: TextStyle,
        xPx: Float,
        yPx: Float,
    ): Int {
        val line = result.lines.minByOrNull { line ->
            when {
                yPx < line.topPx -> line.topPx - yPx
                yPx > line.topPx + line.heightPx -> yPx - (line.topPx + line.heightPx)
                else -> 0f
            }
        } ?: return 0
        val runs = annotated.styleRuns(baseStyle)
        var bestOffset = line.start
        var bestDistance = Float.MAX_VALUE
        for (offset in line.start..line.end) {
            val x = line.leftPx +
                measureRange(annotated, runs, line.start, offset, baseStyle, trimEnd = false)
            val distance = abs(x - xPx)
            if (distance < bestDistance) {
                bestDistance = distance
                bestOffset = offset
            }
        }
        return bestOffset
    }

    /** Selection rectangles for [start, end), one per touched line. */
    public fun selectionRects(
        result: TextLayoutResult,
        annotated: AnnotatedString,
        baseStyle: TextStyle,
        start: Int,
        end: Int,
    ): List<TextRect> {
        val runs = annotated.styleRuns(baseStyle)
        val rects = mutableListOf<TextRect>()
        for (line in result.lines) {
            val from = maxOf(start, line.start)
            val to = minOf(end, line.end)
            if (from >= to) continue
            val left = line.leftPx +
                measureRange(annotated, runs, line.start, from, baseStyle)
            val right = line.leftPx +
                measureRange(annotated, runs, line.start, to, baseStyle)
            rects += TextRect(left, line.topPx, right, line.topPx + line.heightPx)
        }
        return rects
    }

    /** Caret x position for [offset] within its line. */
    public fun caretPosition(
        result: TextLayoutResult,
        annotated: AnnotatedString,
        baseStyle: TextStyle,
        offset: Int,
    ): Pair<Float, Float>? {
        val line = result.lines.firstOrNull { offset in it.start..it.end } ?: return null
        val runs = annotated.styleRuns(baseStyle)
        val x = line.leftPx + measureRange(annotated, runs, line.start, offset, baseStyle)
        return x to line.baselinePx
    }
}
