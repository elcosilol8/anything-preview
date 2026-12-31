package dev.rotalexdev.anything.preview.engine.text

/**
 * Font metrics abstraction (proposal 8).
 *
 * Honest limit, declared up front: this is NOT HarfBuzz shaping. There is
 * no ligature substitution, no complex-script reordering beyond the
 * simplified bidi in Bidi.kt, and no glyph positioning. What exists is a
 * real measurement/layout engine over injectable metrics: when the surface
 * has Skiko/HarfBuzz, it implements [FontMetrics] with shaped advances and
 * every line-breaking/ellipsis/alignment result here becomes exact for
 * that font. Until then, [ProportionalMetrics] approximates a typical
 * sans (Roboto-like advance ratios) and [MonospaceMetrics] is exact for
 * monospace faces.
 */
public data class TextStyle(
    public val fontSizePx: Float = 14f,
    public val fontWeight: Int = 400,
    public val italic: Boolean = false,
    public val letterSpacingPx: Float = 0f,
    public val fontFamily: String? = null,
) {
    public val isBold: Boolean get() = fontWeight >= 600

    public fun scaled(factor: Float): TextStyle =
        copy(fontSizePx = fontSizePx * factor, letterSpacingPx = letterSpacingPx * factor)
}

public data class FontMetricsValues(
    /** Distance from baseline to top of tallest glyph (negative up). */
    public val ascentPx: Float,
    public val descentPx: Float,
    public val leadingPx: Float,
    public val topPx: Float,
    public val bottomPx: Float,
) {
    public val lineHeightPx: Float get() = descentPx - ascentPx + leadingPx
}

public interface FontMetrics {
    /** Advance width of one code point at [style], including letter spacing. */
    public fun advance(codePoint: Int, style: TextStyle): Float

    /** Kerning adjustment between two adjacent code points (usually <= 0). */
    public fun kerning(first: Int, second: Int, style: TextStyle): Float = 0f

    public fun values(style: TextStyle): FontMetricsValues

    /** Width of a run of text; default sums advances + kerning. */
    public fun measure(text: CharSequence, style: TextStyle): Float {
        var width = 0f
        var previous = -1
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            if (previous >= 0) width += kerning(previous, codePoint, style)
            width += advance(codePoint, style)
            previous = codePoint
            index += Character.charCount(codePoint)
        }
        return width
    }
}

/** Exact metrics for monospace faces: every glyph 0.6em by default. */
public class MonospaceMetrics(private val advanceEm: Float = 0.6f) : FontMetrics {
    override fun advance(codePoint: Int, style: TextStyle): Float = style.fontSizePx * advanceEm + style.letterSpacingPx

    override fun values(style: TextStyle): FontMetricsValues = FontMetricsValues(
        ascentPx = -0.8f * style.fontSizePx,
        descentPx = 0.2f * style.fontSizePx,
        leadingPx = 0.2f * style.fontSizePx,
        topPx = -0.9f * style.fontSizePx,
        bottomPx = 0.25f * style.fontSizePx,
    )
}

/**
 * Proportional metrics approximating a humanist sans. Advance ratios are
 * per character class (narrow/wide/digit/uppercase/CJK/emoji/combining),
 * with a small table for the letters whose width differs most from their
 * class. Bold adds 2%, italic is width-neutral, as in real text fonts.
 */
public class ProportionalMetrics : FontMetrics {
    override fun advance(codePoint: Int, style: TextStyle): Float {
        val em = advanceEm(codePoint)
        val weightFactor = when {
            style.fontWeight >= 700 -> 1.03f
            style.fontWeight >= 600 -> 1.02f
            style.fontWeight <= 300 -> 0.98f
            else -> 1f
        }
        return style.fontSizePx * em * weightFactor + style.letterSpacingPx
    }

    override fun kerning(first: Int, second: Int, style: TextStyle): Float {
        val pair = first.toChar().toString() + second.toChar().toString()
        val kernEm = KERNING_PAIRS[pair] ?: return 0f
        return kernEm * style.fontSizePx
    }

    override fun values(style: TextStyle): FontMetricsValues = FontMetricsValues(
        ascentPx = -0.905f * style.fontSizePx,
        descentPx = 0.212f * style.fontSizePx,
        leadingPx = 0.083f * style.fontSizePx,
        topPx = -1.05f * style.fontSizePx,
        bottomPx = 0.28f * style.fontSizePx,
    )

    public fun advanceEm(codePoint: Int): Float {
        if (codePoint < 128) return asciiAdvance(codePoint.toChar())
        return when {
            isCombining(codePoint) -> 0f
            isCjk(codePoint) -> 1f
            isEmoji(codePoint) -> 1f
            codePoint in 0x0400..0x04FF -> 0.58f
            codePoint in 0x0370..0x03FF -> 0.56f
            codePoint in 0x0590..0x05FF -> 0.55f
            codePoint in 0x0600..0x06FF -> 0.58f
            codePoint in 0x0900..0x097F -> 0.62f
            codePoint in 0x0E00..0x0E7F -> 0.5f
            codePoint in 0x00C0..0x024F -> 0.55f
            else -> 0.55f
        }
    }

    private fun asciiAdvance(char: Char): Float = when (char) {
        ' ' -> 0.25f
        'i', 'j', 'l', 'I', '|' -> 0.26f
        'f', 't', 'r', '(', ')', '[', ']', '{', '}' -> 0.33f
        '.', ',', ':', ';', '!', '\'', '`' -> 0.28f
        '-' -> 0.36f
        'm', 'w' -> 0.86f
        'M', 'W' -> 0.92f
        in '0'..'9' -> 0.556f
        in 'A'..'Z' -> 0.68f
        else -> 0.52f
    }

    public companion object {
        private val KERNING_PAIRS = mapOf(
            "AV" to -0.04f,
            "VA" to -0.04f,
            "Yo" to -0.03f,
            "To" to -0.03f,
            "Te" to -0.02f,
            "Ly" to -0.03f,
            "P." to -0.03f,
            "r." to -0.02f,
            "f." to -0.02f,
        )

        public fun isCombining(codePoint: Int): Boolean = codePoint in 0x0300..0x036F ||
            codePoint in 0x0483..0x0489 ||
            codePoint in 0x0591..0x05BD ||
            codePoint in 0x0610..0x061A ||
            codePoint in 0x064B..0x065F ||
            codePoint in 0x20D0..0x20F0 ||
            codePoint in 0xFE20..0xFE2F

        public fun isCjk(codePoint: Int): Boolean = codePoint in 0x4E00..0x9FFF ||
            codePoint in 0x3400..0x4DBF ||
            codePoint in 0x3040..0x30FF ||
            codePoint in 0xAC00..0xD7AF ||
            codePoint in 0xF900..0xFAFF ||
            codePoint in 0xFF00..0xFF60

        public fun isEmoji(codePoint: Int): Boolean = codePoint in 0x1F300..0x1FAFF ||
            codePoint in 0x2600..0x27BF ||
            codePoint == 0xFE0F ||
            codePoint == 0x200D
    }
}

/**
 * Font fallback chain: the first metrics that "has" the code point wins,
 * mirroring Android's font fallback for emoji/CJK/symbols.
 */
public class FallbackMetrics(
    private val chain: List<Pair<(Int) -> Boolean, FontMetrics>>,
    private val default: FontMetrics = ProportionalMetrics(),
) : FontMetrics {
    override fun advance(codePoint: Int, style: TextStyle): Float = metricsFor(codePoint).advance(codePoint, style)

    override fun kerning(first: Int, second: Int, style: TextStyle): Float =
        metricsFor(first).kerning(first, second, style)

    override fun values(style: TextStyle): FontMetricsValues = default.values(style)

    private fun metricsFor(codePoint: Int): FontMetrics =
        chain.firstOrNull { (covers, _) -> covers(codePoint) }?.second ?: default

    public companion object {
        /** Sans + emoji/CJK at 1em, the common Android fallback shape. */
        public fun androidLike(): FallbackMetrics = FallbackMetrics(
            chain = listOf(
                { cp: Int -> ProportionalMetrics.isEmoji(cp) } to MonospaceMetrics(1f),
                { cp: Int -> ProportionalMetrics.isCjk(cp) } to MonospaceMetrics(1f),
            ),
        )
    }
}

/** Caching wrapper: measurement is the hot path of text layout. */
public class CachingMetrics(private val delegate: FontMetrics, private val maxEntries: Int = 4096) : FontMetrics {
    private val cache = LinkedHashMap<Long, Float>(256, 0.75f, true)

    override fun advance(codePoint: Int, style: TextStyle): Float {
        val key = cacheKey(codePoint, style)
        cache[key]?.let { return it }
        val value = delegate.advance(codePoint, style)
        if (cache.size >= maxEntries) {
            val iterator = cache.entries.iterator()
            if (iterator.hasNext()) {
                val eldest = iterator.next()
                check(eldest.key != key) { "cache eviction removed the pending entry" }
                iterator.remove()
            }
        }
        cache[key] = value
        return value
    }

    override fun kerning(first: Int, second: Int, style: TextStyle): Float = delegate.kerning(first, second, style)

    override fun values(style: TextStyle): FontMetricsValues = delegate.values(style)

    override fun measure(text: CharSequence, style: TextStyle): Float = delegate.measure(text, style)

    private fun cacheKey(codePoint: Int, style: TextStyle): Long {
        var key = codePoint.toLong()
        key = key * 31 + style.fontSizePx.toBits()
        key = key * 31 + style.fontWeight
        key = key * 31 + style.letterSpacingPx.toBits()
        key = key * 31 + if (style.italic) 1 else 0
        return key
    }
}
