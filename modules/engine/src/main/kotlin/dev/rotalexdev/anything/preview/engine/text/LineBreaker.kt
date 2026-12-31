package dev.rotalexdev.anything.preview.engine.text

/**
 * Line breaking (proposal 8): break-opportunity detection following the
 * core of UAX #14 (spaces, hyphens, slashes, CJK ideographs, punctuation
 * classes) plus two breaking strategies — greedy (Android's default
 * simple strategy) and Knuth-Plass optimal-fit dynamic programming
 * (balanced lines, Android's `breakStrategy=balanced` analogue).
 */
public enum class BreakStrategy { GREEDY, BALANCED }

public enum class Hyphenation { NONE, NORMAL, FULL }

public object BreakOpportunities {
    /**
     * Indices in [text] where a line may break (the break is before the
     * index; trailing spaces stay on the previous line and are trimmed
     * from its measured width by the layout engine).
     */
    public fun find(text: CharSequence): List<Int> {
        val result = mutableListOf<Int>()
        var index = 0
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            val next = index + Character.charCount(codePoint)
            if (next >= text.length) break
            val nextCodePoint = Character.codePointAt(text, next)
            if (canBreakBetween(codePoint, nextCodePoint)) result += next
            index = next
        }
        return result
    }

    public fun canBreakBetween(before: Int, after: Int): Boolean {
        if (before == '\n'.code) return true
        if (after == '\n'.code) return false
        if (isSpace(before)) return !isSpace(after)
        if (isSpace(after)) return false
        // No break before closing punctuation or after opening punctuation.
        if (after in NO_BREAK_BEFORE) return false
        if (before in NO_BREAK_AFTER) return false
        if (before == '-'.code || before == 0x2010 || before == 0x2013) return true
        if (before == '/'.code) return true
        if (ProportionalMetrics.isCjk(before) || ProportionalMetrics.isCjk(after)) {
            return after !in NO_BREAK_BEFORE_CJK
        }
        if (before == 0x200B) return true
        return false
    }

    private fun isSpace(codePoint: Int): Boolean = codePoint == ' '.code || codePoint == '\t'.code

    private val NO_BREAK_BEFORE = setOf(
        '.'.code, ','.code, '!'.code, '?'.code, ';'.code, ':'.code,
        ')'.code, ']'.code, '}'.code, '%'.code, 0x201D, 0x2019,
    )
    private val NO_BREAK_AFTER = setOf(
        '('.code,
        '['.code,
        '{'.code,
        0x201C,
        0x2018,
        '$'.code,
        0x20AC,
    )
    private val NO_BREAK_BEFORE_CJK = setOf(
        0x3001, 0x3002, 0xFF01, 0xFF1F, 0xFF09, 0x3011, 0x300D, 0x30FC,
        0x30A1, 0x30A3, 0x30A5, 0x30A7, 0x30A9, 0x30E3, 0x30E5, 0x30E7,
    )

    /**
     * Simple hyphenation points inside one word: after a vowel-consonant
     * boundary with at least two letters on each side. This is a declared
     * approximation of Liang patterns, used only when hyphenation is on.
     */
    public fun hyphenationPoints(word: CharSequence): List<Int> {
        if (word.length < 5) return emptyList()
        val points = mutableListOf<Int>()
        for (i in 2 until word.length - 1) {
            val before = word[i - 1].lowercaseChar()
            val at = word[i].lowercaseChar()
            val after = word[i + 1].lowercaseChar()
            if (before in VOWELS && at !in VOWELS && after in VOWELS) {
                points += i
            }
        }
        return points
    }

    private const val VOWELS = "aeiouáéíóúàèìòùäëïöü"
}

/** One candidate line segment between break opportunities. */
public data class TextSegment(
    public val start: Int,
    public val end: Int,
    public val widthPx: Float,
    public val spaceWidthPx: Float,
)

public object LineBreaking {
    /**
     * Greedy breaking: pack segments until the next one overflows.
     * Returns (start, end) ranges per line, end exclusive, spaces at line
     * ends included in the range but excluded from [lineWidths] by caller.
     */
    public fun greedy(
        segments: List<TextSegment>,
        maxWidthPx: Float,
        firstLineIndentPx: Float = 0f,
        restIndentPx: Float = 0f,
    ): List<IntRange> {
        if (segments.isEmpty()) return emptyList()
        val lines = mutableListOf<IntRange>()
        var lineStart = 0
        var lineWidth = 0f
        var index = 0
        while (index < segments.size) {
            val segment = segments[index]
            val indent = if (lines.isEmpty()) firstLineIndentPx else restIndentPx
            val available = maxWidthPx - indent
            val fits = lineWidth + segment.widthPx <= available || index == lineStart
            if (fits) {
                lineWidth += segment.widthPx + segment.spaceWidthPx
                index++
            } else {
                lines += lineStart until index
                lineStart = index
                lineWidth = 0f
            }
        }
        if (lineStart < segments.size) lines += lineStart until segments.size
        return lines
    }

    /**
     * Knuth-Plass optimal breaking: dynamic programming minimizing the sum
     * of cubed slack (demerits), with the last line free. Lines that must
     * overflow pay a steep penalty instead of being forbidden, so a single
     * over-long word still lays out.
     */
    public fun balanced(
        segments: List<TextSegment>,
        maxWidthPx: Float,
        firstLineIndentPx: Float = 0f,
        restIndentPx: Float = 0f,
    ): List<IntRange> {
        val count = segments.size
        if (count == 0) return emptyList()
        val prefixWidth = FloatArray(count + 1)
        for (i in 0 until count) {
            prefixWidth[i + 1] = prefixWidth[i] + segments[i].widthPx + segments[i].spaceWidthPx
        }
        fun lineWidth(from: Int, until: Int): Float {
            val last = segments[until - 1]
            return prefixWidth[until] - prefixWidth[from] - last.spaceWidthPx
        }
        val infinity = Double.POSITIVE_INFINITY
        val cost = DoubleArray(count + 1) { infinity }
        val previous = IntArray(count + 1) { -1 }
        cost[0] = 0.0
        for (end in 1..count) {
            for (start in 0 until end) {
                if (cost[start] == infinity) continue
                val indent = if (start == 0) firstLineIndentPx else restIndentPx
                val available = maxWidthPx - indent
                val width = lineWidth(start, end)
                val slack = available - width
                val demerits = when {
                    end == count && slack >= 0f -> 0.0
                    slack >= 0f -> slack.toDouble() * slack * slack
                    end - start == 1 -> OVERFLOW_PENALTY + slack.toDouble() * slack * 100.0
                    else -> continue
                }
                val total = cost[start] + demerits
                if (total < cost[end]) {
                    cost[end] = total
                    previous[end] = start
                }
            }
        }
        val lines = mutableListOf<IntRange>()
        var end = count
        while (end > 0) {
            val start = previous[end].coerceAtLeast(0)
            lines += start until end
            end = start
        }
        return lines.asReversed()
    }

    private const val OVERFLOW_PENALTY = 1e12
}
