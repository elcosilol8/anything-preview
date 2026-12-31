package dev.rota.preview.engine.text

/**
 * Annotated strings with complete spans (proposal 8): character spans
 * (color, size, weight, italic, underline, strikethrough, background,
 * baseline shift) and paragraph spans (alignment, line height, indent),
 * with a builder DSL, range queries and span merging for layout.
 */
public data class SpanStyle(
    public val color: Int? = null,
    public val background: Int? = null,
    public val fontSizePx: Float? = null,
    public val fontWeight: Int? = null,
    public val italic: Boolean? = null,
    public val underline: Boolean = false,
    public val strikethrough: Boolean = false,
    public val baselineShiftPx: Float = 0f,
    public val letterSpacingPx: Float? = null,
    public val fontFamily: String? = null,
) {
    /** This style applied over [base]; unset fields keep the base value. */
    public fun mergeOver(base: TextStyle): TextStyle = TextStyle(
        fontSizePx = fontSizePx ?: base.fontSizePx,
        fontWeight = fontWeight ?: base.fontWeight,
        italic = italic ?: base.italic,
        letterSpacingPx = letterSpacingPx ?: base.letterSpacingPx,
        fontFamily = fontFamily ?: base.fontFamily,
    )

    public fun merge(other: SpanStyle): SpanStyle = SpanStyle(
        color = other.color ?: color,
        background = other.background ?: background,
        fontSizePx = other.fontSizePx ?: fontSizePx,
        fontWeight = other.fontWeight ?: fontWeight,
        italic = other.italic ?: italic,
        underline = underline || other.underline,
        strikethrough = strikethrough || other.strikethrough,
        baselineShiftPx = baselineShiftPx + other.baselineShiftPx,
        letterSpacingPx = other.letterSpacingPx ?: letterSpacingPx,
        fontFamily = other.fontFamily ?: fontFamily,
    )
}

public enum class TextAlign { START, END, LEFT, RIGHT, CENTER, JUSTIFY }

public data class ParagraphStyle(
    public val textAlign: TextAlign? = null,
    public val lineHeightPx: Float? = null,
    public val firstLineIndentPx: Float = 0f,
    public val restIndentPx: Float = 0f,
    public val textDirection: TextDirection? = null,
)

public enum class TextDirection { LTR, RTL, CONTENT, CONTENT_OR_LTR, CONTENT_OR_RTL }

public data class SpanRange<T>(
    public val item: T,
    public val start: Int,
    public val end: Int,
) {
    public fun covers(index: Int): Boolean = index in start until end
    public fun overlaps(rangeStart: Int, rangeEnd: Int): Boolean =
        start < rangeEnd && rangeStart < end
}

public class AnnotatedString(
    public val text: String,
    public val spanStyles: List<SpanRange<SpanStyle>> = emptyList(),
    public val paragraphStyles: List<SpanRange<ParagraphStyle>> = emptyList(),
    public val annotations: List<SpanRange<String>> = emptyList(),
) {
    public val length: Int get() = text.length

    public fun spanStylesAt(index: Int): List<SpanStyle> =
        spanStyles.filter { it.covers(index) }.map { it.item }

    /** Effective character style at [index] over [base]. */
    public fun styleAt(index: Int, base: TextStyle): SpanStyle {
        var merged = SpanStyle()
        for (range in spanStyles) {
            if (range.covers(index)) merged = merged.merge(range.item)
        }
        return merged
    }

    public fun paragraphStyleAt(index: Int): ParagraphStyle? =
        paragraphStyles.firstOrNull { it.covers(index) }?.item

    public fun annotations(tag: String, start: Int = 0, end: Int = length): List<SpanRange<String>> =
        annotations.filter { it.item.startsWith("$tag:") && it.overlaps(start, end) }

    /**
     * Splits into maximal runs of constant effective style — the unit the
     * layout engine measures. Runs never split surrogate pairs.
     */
    public fun styleRuns(base: TextStyle): List<StyleRun> {
        if (text.isEmpty()) return emptyList()
        val boundaries = sortedSetOf(0, length)
        for (range in spanStyles) {
            boundaries += range.start.coerceIn(0, length)
            boundaries += range.end.coerceIn(0, length)
        }
        val points = boundaries.toList()
        val runs = mutableListOf<StyleRun>()
        for (i in 0 until points.size - 1) {
            val start = points[i]
            val end = points[i + 1]
            if (start >= end) continue
            val span = styleAt(start, base)
            runs += StyleRun(start, end, span, span.mergeOver(base))
        }
        return runs
    }

    public fun substring(start: Int, end: Int): AnnotatedString {
        val from = start.coerceIn(0, length)
        val to = end.coerceIn(from, length)
        fun <T> shift(ranges: List<SpanRange<T>>): List<SpanRange<T>> =
            ranges.filter { it.overlaps(from, to) }.map {
                SpanRange(
                    it.item,
                    maxOf(it.start, from) - from,
                    minOf(it.end, to) - from,
                )
            }
        return AnnotatedString(
            text.substring(from, to),
            shift(spanStyles),
            shift(paragraphStyles),
            shift(annotations),
        )
    }

    public operator fun plus(other: AnnotatedString): AnnotatedString {
        fun <T> offset(ranges: List<SpanRange<T>>): List<SpanRange<T>> =
            ranges.map { SpanRange(it.item, it.start + length, it.end + length) }
        return AnnotatedString(
            text + other.text,
            spanStyles + offset(other.spanStyles),
            paragraphStyles + offset(other.paragraphStyles),
            annotations + offset(other.annotations),
        )
    }

    override fun toString(): String = text

    public companion object {
        public fun plain(text: String): AnnotatedString = AnnotatedString(text)
    }
}

public data class StyleRun(
    public val start: Int,
    public val end: Int,
    public val spanStyle: SpanStyle,
    public val textStyle: TextStyle,
)

@DslMarker
public annotation class AnnotatedStringDslMarker

@AnnotatedStringDslMarker
public class AnnotatedStringBuilder internal constructor() {
    private val text = StringBuilder()
    private val spanStyles = mutableListOf<SpanRange<SpanStyle>>()
    private val paragraphStyles = mutableListOf<SpanRange<ParagraphStyle>>()
    private val annotations = mutableListOf<SpanRange<String>>()
    private val styleStack = mutableListOf<Pair<SpanStyle, Int>>()
    private val paragraphStack = mutableListOf<Pair<ParagraphStyle, Int>>()

    public val length: Int get() = text.length

    public fun append(value: String) {
        text.append(value)
    }

    public fun append(value: AnnotatedString) {
        val offset = text.length
        text.append(value.text)
        spanStyles += value.spanStyles.map {
            SpanRange(it.item, it.start + offset, it.end + offset)
        }
        paragraphStyles += value.paragraphStyles.map {
            SpanRange(it.item, it.start + offset, it.end + offset)
        }
        annotations += value.annotations.map {
            SpanRange(it.item, it.start + offset, it.end + offset)
        }
    }

    public fun pushStyle(style: SpanStyle): Int {
        styleStack += style to text.length
        return styleStack.size - 1
    }

    public fun popStyle() {
        val (style, start) = styleStack.removeAt(styleStack.size - 1)
        if (text.length > start) spanStyles += SpanRange(style, start, text.length)
    }

    public fun withStyle(style: SpanStyle, block: AnnotatedStringBuilder.() -> Unit) {
        pushStyle(style)
        block()
        popStyle()
    }

    public fun withParagraph(style: ParagraphStyle, block: AnnotatedStringBuilder.() -> Unit) {
        paragraphStack += style to text.length
        block()
        val (paragraph, start) = paragraphStack.removeAt(paragraphStack.size - 1)
        if (text.length > start) {
            paragraphStyles += SpanRange(paragraph, start, text.length)
        }
    }

    public fun addStyle(style: SpanStyle, start: Int, end: Int) {
        spanStyles += SpanRange(style, start, end)
    }

    public fun addAnnotation(tag: String, value: String, start: Int, end: Int) {
        annotations += SpanRange("$tag:$value", start, end)
    }

    public fun withAnnotation(
        tag: String,
        value: String,
        block: AnnotatedStringBuilder.() -> Unit,
    ) {
        val start = text.length
        block()
        addAnnotation(tag, value, start, text.length)
    }

    internal fun build(): AnnotatedString {
        while (styleStack.isNotEmpty()) popStyle()
        return AnnotatedString(
            text.toString(),
            spanStyles.toList(),
            paragraphStyles.toList(),
            annotations.toList(),
        )
    }
}

public fun buildAnnotatedString(block: AnnotatedStringBuilder.() -> Unit): AnnotatedString {
    val builder = AnnotatedStringBuilder()
    builder.block()
    return builder.build()
}
