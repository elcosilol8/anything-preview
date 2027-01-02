package dev.rotalexdev.anything.preview.frontend.html

/**
 * Quoted CSS strings: recognizing one string token and resolving its
 * backslash escapes per CSS syntax. Used by `content`, `quotes`,
 * list markers and `clip-path: path(...)`.
 */

/** True when [text] is one quoted CSS string. */
internal fun isQuotedString(text: String): Boolean = unquoteCssString(text.trim()) != null

/**
 * The contents of one quoted CSS string, or null when [token] is not
 * exactly one string. Backslash escapes resolve per CSS syntax: a
 * hex escape (`\201C`, optional trailing space) is a code point, an
 * escaped newline is a line continuation, any other escaped
 * character stands for itself. An unescaped quote or newline inside
 * makes the token not a string.
 */
internal fun unquoteCssString(token: String): String? {
    if (token.length < 2) return null
    val quote = token.first()
    if ((quote != '\'' && quote != '"') || token.last() != quote) return null
    val inner = token.substring(1, token.length - 1)
    val result = StringBuilder(inner.length)
    var index = 0
    while (index < inner.length) {
        val char = inner[index]
        when {
            char == quote || char == '\n' || char == '\r' -> return null
            char != '\\' -> {
                result.append(char)
                index++
            }
            index == inner.lastIndex -> return null
            inner[index + 1] == '\n' -> index += 2
            inner[index + 1] == '\r' -> index += if (inner.getOrNull(index + 2) == '\n') 3 else 2
            inner[index + 1].isHexDigit() -> index = appendHexEscape(inner, index, result)
            else -> {
                result.append(inner[index + 1])
                index += 2
            }
        }
    }
    return result.toString()
}

private fun Char.isHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

/** Appends the code point of the hex escape at [start] (the backslash); returns the next index. */
private fun appendHexEscape(inner: String, start: Int, result: StringBuilder): Int {
    var index = start + 1
    var digits = 0
    while (index < inner.length && digits < 6 && inner[index].isHexDigit()) {
        index++
        digits++
    }
    val codePoint = inner.substring(start + 1, index).toInt(16)
    // One whitespace after a hex escape is part of the escape.
    if (index < inner.length && inner[index] in " \t\n\r\u000C") {
        index += if (inner[index] == '\r' && inner.getOrNull(index + 1) == '\n') 2 else 1
    }
    val valid = codePoint in 1..0x10FFFF && codePoint !in 0xD800..0xDFFF
    result.appendCodePoint(if (valid) codePoint else 0xFFFD)
    return index
}
