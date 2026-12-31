package dev.rotalexdev.anything.preview.engine.paint

/*
 * Deterministic 5x7 bitmap font.
 *
 * A preview engine that must produce identical pixels on every machine
 * cannot depend on platform fonts. This tiny font is the honest floor:
 * ASCII + Latin-1 accents folded to base letters, bold by double-strike,
 * italic by shear. It is NOT a text shaping engine (proposal 8 owns that);
 * it exists so text ops rasterize deterministically everywhere.
 */
public object BitmapFont {
    public const val GLYPH_WIDTH: Int = 5
    public const val GLYPH_HEIGHT: Int = 7
    public const val ADVANCE_UNITS: Int = 6

    /** Scale factor from glyph units to px for [fontSize]. */
    public fun scaleFor(fontSize: Float): Float = fontSize / GLYPH_HEIGHT

    /** Advance width of one character in px, including letter spacing. */
    public fun charAdvance(style: TextStyle): Float = ADVANCE_UNITS * scaleFor(style.fontSize) + style.letterSpacing

    /** Width of a single line (no wrapping) in px. */
    public fun lineWidth(text: String, style: TextStyle): Float {
        if (text.isEmpty()) return 0f
        return text.length * charAdvance(style) - style.letterSpacing
    }

    /** One laid-out line: text plus its measured width. */
    public data class Line(public val text: String, public val width: Float)

    /**
     * Word-wraps [text] to [maxWidth], honoring explicit newlines,
     * [TextStyle.maxLines] and ellipsis truncation. Words longer than the
     * line are hard-broken by character.
     */
    public fun layout(text: String, style: TextStyle, maxWidth: Float): List<Line> {
        val lines = mutableListOf<Line>()
        for (paragraph in text.split("\n")) {
            wrapParagraph(paragraph, style, maxWidth, lines)
        }
        if (lines.isEmpty()) lines += Line("", 0f)
        if (lines.size <= style.maxLines) return lines
        val kept = lines.take(style.maxLines).toMutableList()
        if (style.ellipsis && kept.isNotEmpty()) {
            val last = kept.last()
            kept[kept.size - 1] = Line(ellipsize(last.text, style, maxWidth), 0f)
                .let { it.copy(width = lineWidth(it.text, style)) }
        }
        return kept
    }

    private fun wrapParagraph(paragraph: String, style: TextStyle, maxWidth: Float, out: MutableList<Line>) {
        if (paragraph.isEmpty()) {
            out += Line("", 0f)
            return
        }
        if (!maxWidth.isFinite() || lineWidth(paragraph, style) <= maxWidth) {
            out += Line(paragraph, lineWidth(paragraph, style))
            return
        }
        var current = StringBuilder()
        for (word in paragraph.split(" ")) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            when {
                lineWidth(candidate, style) <= maxWidth -> current = StringBuilder(candidate)
                lineWidth(word, style) <= maxWidth -> {
                    out += Line(current.toString(), lineWidth(current.toString(), style))
                    current = StringBuilder(word)
                }
                else -> {
                    if (current.isNotEmpty()) {
                        out += Line(current.toString(), lineWidth(current.toString(), style))
                        current = StringBuilder()
                    }
                    current = StringBuilder(hardBreak(word, style, maxWidth, out))
                }
            }
        }
        if (current.isNotEmpty() || out.isEmpty()) {
            out += Line(current.toString(), lineWidth(current.toString(), style))
        }
    }

    /** Breaks an over-long word; returns the trailing partial chunk. */
    private fun hardBreak(word: String, style: TextStyle, maxWidth: Float, out: MutableList<Line>): String {
        var rest = word
        while (rest.isNotEmpty() && lineWidth(rest, style) > maxWidth) {
            var count = 1
            while (count < rest.length && lineWidth(rest.substring(0, count + 1), style) <= maxWidth) count++
            val chunk = rest.substring(0, count)
            out += Line(chunk, lineWidth(chunk, style))
            rest = rest.substring(count)
        }
        return rest
    }

    private fun ellipsize(text: String, style: TextStyle, maxWidth: Float): String {
        val ellipsis = "…"
        if (!maxWidth.isFinite()) return text + ellipsis
        var trimmed = text
        while (trimmed.isNotEmpty() && lineWidth(trimmed + ellipsis, style) > maxWidth) {
            trimmed = trimmed.dropLast(1)
        }
        return trimmed.trimEnd() + ellipsis
    }

    /** Measured block size for [text] wrapped at [maxWidth]. */
    public fun measure(text: String, style: TextStyle, maxWidth: Float = Float.POSITIVE_INFINITY): Size {
        val lines = layout(text, style, maxWidth)
        val width = lines.maxOfOrNull { it.width } ?: 0f
        return Size(width, lines.size * style.effectiveLineHeight)
    }

    /** Glyph rows (7 values, 5 bits each, bit 4 = leftmost) for [char]. */
    public fun glyphRows(char: Char): IntArray = GLYPHS[fold(char)] ?: GLYPHS.getValue('?')

    public fun hasGlyph(char: Char): Boolean = fold(char) in GLYPHS

    /** Folds accented Latin letters to their base glyph. */
    internal fun fold(char: Char): Char = when (char) {
        'á', 'à', 'ä', 'â' -> 'a'
        'Á', 'À', 'Ä', 'Â' -> 'A'
        'é', 'è', 'ë', 'ê' -> 'e'
        'É', 'È', 'Ë', 'Ê' -> 'E'
        'í', 'ì', 'ï', 'î' -> 'i'
        'Í', 'Ì', 'Ï', 'Î' -> 'I'
        'ó', 'ò', 'ö', 'ô' -> 'o'
        'Ó', 'Ò', 'Ö', 'Ô' -> 'O'
        'ú', 'ù', 'ü', 'û' -> 'u'
        'Ú', 'Ù', 'Ü', 'Û' -> 'U'
        'ñ' -> 'n'
        'Ñ' -> 'N'
        'ç' -> 'c'
        'Ç' -> 'C'
        '…' -> '.'
        '–', '—' -> '-'
        '‘', '’' -> '\''
        '“', '”' -> '"'
        else -> char
    }

    private fun glyph(vararg rows: Int): IntArray {
        require(rows.size == GLYPH_HEIGHT)
        return rows
    }

    private val GLYPHS: Map<Char, IntArray> = mapOf(
        ' ' to glyph(0, 0, 0, 0, 0, 0, 0),
        'A' to glyph(14, 17, 17, 31, 17, 17, 17),
        'B' to glyph(30, 17, 17, 30, 17, 17, 30),
        'C' to glyph(14, 17, 16, 16, 16, 17, 14),
        'D' to glyph(28, 18, 17, 17, 17, 18, 28),
        'E' to glyph(31, 16, 16, 30, 16, 16, 31),
        'F' to glyph(31, 16, 16, 30, 16, 16, 16),
        'G' to glyph(14, 17, 16, 23, 17, 17, 15),
        'H' to glyph(17, 17, 17, 31, 17, 17, 17),
        'I' to glyph(14, 4, 4, 4, 4, 4, 14),
        'J' to glyph(7, 2, 2, 2, 2, 18, 12),
        'K' to glyph(17, 18, 20, 24, 20, 18, 17),
        'L' to glyph(16, 16, 16, 16, 16, 16, 31),
        'M' to glyph(17, 27, 21, 21, 17, 17, 17),
        'N' to glyph(17, 25, 21, 19, 17, 17, 17),
        'O' to glyph(14, 17, 17, 17, 17, 17, 14),
        'P' to glyph(30, 17, 17, 30, 16, 16, 16),
        'Q' to glyph(14, 17, 17, 17, 21, 18, 13),
        'R' to glyph(30, 17, 17, 30, 20, 18, 17),
        'S' to glyph(15, 16, 16, 14, 1, 1, 30),
        'T' to glyph(31, 4, 4, 4, 4, 4, 4),
        'U' to glyph(17, 17, 17, 17, 17, 17, 14),
        'V' to glyph(17, 17, 17, 17, 17, 10, 4),
        'W' to glyph(17, 17, 17, 21, 21, 27, 17),
        'X' to glyph(17, 10, 4, 4, 4, 10, 17),
        'Y' to glyph(17, 10, 4, 4, 4, 4, 4),
        'Z' to glyph(31, 1, 2, 4, 8, 16, 31),
        'a' to glyph(0, 0, 14, 1, 15, 17, 15),
        'b' to glyph(16, 16, 22, 25, 17, 17, 30),
        'c' to glyph(0, 0, 14, 16, 16, 17, 14),
        'd' to glyph(1, 1, 13, 19, 17, 17, 15),
        'e' to glyph(0, 0, 14, 17, 31, 16, 14),
        'f' to glyph(6, 8, 30, 8, 8, 8, 8),
        'g' to glyph(0, 15, 17, 17, 15, 1, 14),
        'h' to glyph(16, 16, 22, 25, 17, 17, 17),
        'i' to glyph(4, 0, 12, 4, 4, 4, 14),
        'j' to glyph(2, 0, 6, 2, 2, 18, 12),
        'k' to glyph(16, 16, 18, 20, 24, 20, 18),
        'l' to glyph(12, 4, 4, 4, 4, 4, 14),
        'm' to glyph(0, 0, 26, 21, 21, 21, 21),
        'n' to glyph(0, 0, 22, 25, 17, 17, 17),
        'o' to glyph(0, 0, 14, 17, 17, 17, 14),
        'p' to glyph(0, 0, 30, 17, 30, 16, 16),
        'q' to glyph(0, 0, 13, 19, 15, 1, 1),
        'r' to glyph(0, 0, 22, 25, 16, 16, 16),
        's' to glyph(0, 0, 15, 16, 14, 1, 30),
        't' to glyph(8, 8, 30, 8, 8, 9, 6),
        'u' to glyph(0, 0, 17, 17, 17, 19, 13),
        'v' to glyph(0, 0, 17, 17, 17, 10, 4),
        'w' to glyph(0, 0, 17, 21, 21, 21, 10),
        'x' to glyph(0, 0, 17, 10, 4, 10, 17),
        'y' to glyph(0, 0, 17, 17, 15, 1, 14),
        'z' to glyph(0, 0, 31, 2, 4, 8, 31),
        '0' to glyph(14, 17, 19, 21, 25, 17, 14),
        '1' to glyph(4, 12, 4, 4, 4, 4, 14),
        '2' to glyph(14, 17, 1, 2, 4, 8, 31),
        '3' to glyph(31, 2, 4, 2, 1, 17, 14),
        '4' to glyph(2, 6, 10, 18, 31, 2, 2),
        '5' to glyph(31, 16, 30, 1, 1, 17, 14),
        '6' to glyph(6, 8, 16, 30, 17, 17, 14),
        '7' to glyph(31, 1, 2, 4, 8, 8, 8),
        '8' to glyph(14, 17, 17, 14, 17, 17, 14),
        '9' to glyph(14, 17, 17, 15, 1, 2, 12),
        '.' to glyph(0, 0, 0, 0, 0, 12, 12),
        ',' to glyph(0, 0, 0, 0, 12, 4, 8),
        '!' to glyph(4, 4, 4, 4, 4, 0, 4),
        '?' to glyph(14, 17, 1, 2, 4, 0, 4),
        ':' to glyph(0, 12, 12, 0, 12, 12, 0),
        ';' to glyph(0, 12, 12, 0, 12, 4, 8),
        '-' to glyph(0, 0, 0, 31, 0, 0, 0),
        '_' to glyph(0, 0, 0, 0, 0, 0, 31),
        '+' to glyph(0, 4, 4, 31, 4, 4, 0),
        '=' to glyph(0, 0, 31, 0, 31, 0, 0),
        '/' to glyph(1, 1, 2, 4, 8, 16, 16),
        '\\' to glyph(16, 16, 8, 4, 2, 1, 1),
        '(' to glyph(2, 4, 8, 8, 8, 4, 2),
        ')' to glyph(8, 4, 2, 2, 2, 4, 8),
        '[' to glyph(14, 8, 8, 8, 8, 8, 14),
        ']' to glyph(14, 2, 2, 2, 2, 2, 14),
        '\'' to glyph(4, 4, 8, 0, 0, 0, 0),
        '"' to glyph(10, 10, 10, 0, 0, 0, 0),
        '%' to glyph(24, 25, 2, 4, 8, 19, 3),
        '@' to glyph(14, 17, 23, 21, 23, 16, 14),
        '#' to glyph(10, 10, 31, 10, 31, 10, 10),
        '$' to glyph(4, 15, 20, 14, 5, 30, 4),
        '&' to glyph(12, 18, 20, 8, 21, 18, 13),
        '*' to glyph(0, 21, 14, 31, 14, 21, 0),
        '<' to glyph(2, 4, 8, 16, 8, 4, 2),
        '>' to glyph(8, 4, 2, 1, 2, 4, 8),
        '|' to glyph(4, 4, 4, 4, 4, 4, 4),
        '~' to glyph(0, 0, 8, 21, 2, 0, 0),
        '^' to glyph(4, 10, 17, 0, 0, 0, 0),
        '`' to glyph(8, 4, 2, 0, 0, 0, 0),
        '{' to glyph(6, 8, 8, 28, 8, 8, 6),
        '}' to glyph(12, 2, 2, 7, 2, 2, 12),
    )
}
