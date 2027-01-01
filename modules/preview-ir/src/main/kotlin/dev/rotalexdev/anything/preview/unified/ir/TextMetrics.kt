package dev.rotalexdev.anything.preview.unified.ir

/**
 * Deterministic glyph advances, in em fractions, shared by every frontend
 * and renderer that must size text without a real font: the same string
 * measures identically on every machine, which real font metrics do not
 * guarantee. Values approximate a humanist sans (Roboto/Noto Sans class):
 * narrow glyphs (`i`, `l`, `t`, `f`) are really narrow and wide ones
 * (`m`, `w`, capitals) really wide, unlike a flat per-character average.
 * This is an approximation by design — surfaces with real fonts inject
 * their own measurer, and oracle evidence records the measured delta
 * against the real renderer instead of claiming font fidelity.
 */
public object GlyphAdvances {
    /** Advance of one [char] as a fraction of the font size. */
    public fun advanceEm(char: Char): Double = when (char) {
        ' ' -> 0.278
        'i', 'j', 'l', 'I', '|' -> 0.240
        'f', 't', '(', ')', '[', ']', '{', '}', ',', '.', ':', ';', '\'', '!', '/' -> 0.290
        'r' -> 0.330
        '-' -> 0.333
        '"' -> 0.355
        '*' -> 0.389
        'c', 's', 'v', 'x', 'y', 'z', 'k' -> 0.500
        'a', 'b', 'd', 'e', 'g', 'h', 'n', 'o', 'p', 'q', 'u', '#', '$', '?', '_' -> 0.556
        'E', 'F', 'L', 'S', 'T', 'Z' -> 0.580
        'A', 'B', 'K', 'P', 'R', 'V', 'X', 'Y', '&' -> 0.640
        'C', 'D', 'H', 'N', 'U' -> 0.690
        'G', 'O', 'Q' -> 0.740
        'M', 'm' -> 0.810
        'W' -> 0.910
        'w' -> 0.722
        '%', 'J' -> if (char == '%') 0.889 else 0.460
        '@' -> 1.015
        '+', '<', '=', '>', '~' -> 0.584
        '\\' -> 0.278
        '^' -> 0.469
        '`' -> 0.222
        in '0'..'9' -> 0.570
        else -> fallbackEm(char)
    }

    /** Advance of [text] in em: the sum of its glyph advances. */
    public fun textWidthEm(text: String): Double = text.sumOf { advanceEm(it) }

    private fun fallbackEm(char: Char): Double = when {
        // Accented Latin letters measure like their base letter.
        char in 'À'..'Å' || char in 'à'..'å' -> advanceEm('a')
        char in 'È'..'Ë' || char in 'è'..'ë' -> advanceEm('e')
        char in 'Ì'..'Ï' || char in 'ì'..'ï' -> advanceEm('i')
        char in 'Ò'..'Ö' || char in 'ò'..'ö' -> advanceEm('o')
        char in 'Ù'..'Ü' || char in 'ù'..'ü' -> advanceEm('u')
        char == 'ñ' || char == 'Ñ' -> advanceEm('n')
        char == 'ç' || char == 'Ç' -> advanceEm('c')
        char == '…' -> 0.778
        char == '—' -> 1.000
        char == '–' -> 0.500
        // CJK, kana, hangul and emoji are full-width in sans fonts.
        char.code >= 0x1100 -> 1.000
        else -> 0.556
    }
}
