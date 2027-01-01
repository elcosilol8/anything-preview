package dev.rotalexdev.anything.preview.apisurface.extract

/**
 * Structural masking for source scanning: returns a copy of [source] with
 * comments and string/char literal *contents* replaced by spaces (newlines
 * and total length preserved), so brace/paren matching and keyword search
 * over the masked text can never be fooled by `"}"` or `// fun fake()`,
 * while offsets still index the original text for slicing defaults,
 * annotation arguments and doc comments.
 *
 * Handles Kotlin (`//`, nested `/* */`, `"..."` with `${}` templates kept
 * masked as a whole, `"""..."""`, `'c'`) and Java (`//`, `/* */`, strings,
 * text blocks). It is a scanner, not a lexer for a compiler: malformed
 * input masks to end-of-file instead of throwing.
 */
public fun maskSource(source: String): String {
    val out = source.toCharArray()
    fun blank(from: Int, to: Int) {
        for (i in from until minOf(to, out.size)) if (out[i] != '\n') out[i] = ' '
    }
    var i = 0
    val n = source.length
    while (i < n) {
        when {
            source.startsWith("//", i) -> {
                var j = i
                while (j < n && source[j] != '\n') j++
                blank(i, j)
                i = j
            }
            source.startsWith("/*", i) -> {
                var depth = 1
                var j = i + 2
                while (j < n && depth > 0) {
                    if (source.startsWith("/*", j)) {
                        depth++
                        j += 2
                    } else if (source.startsWith("*/", j)) {
                        depth--
                        j += 2
                    } else {
                        j++
                    }
                }
                blank(i, j)
                i = j
            }
            source.startsWith("\"\"\"", i) -> {
                val end = source.indexOf("\"\"\"", i + 3)
                val j = if (end < 0) n else end + 3
                blank(i + 3, maxOf(i + 3, j - 3))
                i = j
            }
            source[i] == '"' -> {
                var j = i + 1
                while (j < n && source[j] != '"' && source[j] != '\n') {
                    if (source[j] == '\\') j++
                    j++
                }
                blank(i + 1, j)
                i = minOf(j + 1, n)
            }
            source[i] == '\'' -> {
                var j = i + 1
                while (j < n && source[j] != '\'' && source[j] != '\n') {
                    if (source[j] == '\\') j++
                    j++
                }
                // Only mask short char literals; a stray apostrophe in a
                // comment-free context (generics label) must not eat code.
                if (j < n && source[j] == '\'' && j - i <= 4) {
                    blank(i + 1, j)
                    i = j + 1
                } else {
                    i++
                }
            }
            else -> i++
        }
    }
    return String(out)
}

/** 1-based line number of [offset] in [text]. */
public fun lineOf(text: String, offset: Int): Int {
    var line = 1
    for (i in 0 until minOf(offset, text.length)) if (text[i] == '\n') line++
    return line
}

/** Index of the bracket matching the one at [open] in masked [text], or -1. */
public fun matchingBracket(text: String, open: Int): Int {
    val openCh = text[open]
    val closeCh = when (openCh) {
        '(' -> ')';
        '{' -> '}';
        '[' -> ']';
        '<' -> '>';
        else -> return -1
    }
    var depth = 0
    for (i in open until text.length) {
        when (text[i]) {
            openCh -> depth++
            closeCh -> {
                depth--
                if (depth == 0) return i
            }
        }
    }
    return -1
}

/** First string literal's content in [text] (for @Deprecated messages). */
public fun firstStringLiteral(text: String): String {
    val start = text.indexOf('"')
    if (start < 0) return ""
    if (text.startsWith("\"\"\"", start)) {
        val end = text.indexOf("\"\"\"", start + 3)
        return if (end < 0) text.substring(start + 3) else text.substring(start + 3, end)
    }
    val sb = StringBuilder()
    var i = start + 1
    while (i < text.length && text[i] != '"') {
        if (text[i] == '\\' && i + 1 < text.length) {
            sb.append(text[i + 1])
            i += 2
        } else {
            sb.append(text[i])
            i++
        }
    }
    return sb.toString()
}
