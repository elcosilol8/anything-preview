package dev.rotalexdev.anything.preview.frontend.xaml

/**
 * A parsed markup extension: `{Binding Title, Mode=TwoWay}` becomes name
 * `Binding`, positional `["Title"]`, named `{Mode=TwoWay}`. Values keep
 * their raw text (quotes stripped); nothing is evaluated.
 */
internal data class MarkupExtension(val name: String, val positional: List<String>, val named: Map<String, String>) {
    /** The binding path: positional first, then `Path=`, else empty (whole object). */
    val bindingPath: String
        get() = positional.firstOrNull() ?: named["Path"] ?: ""
}

/**
 * Parses [value] as a markup extension, or returns null when it is a plain
 * literal. The XAML escape `{}` (a literal starting with `{`) is not an
 * extension; callers strip it with [unescapeLiteral].
 */
internal fun parseMarkupExtension(value: String): MarkupExtension? {
    val text = value.trim()
    if (!text.startsWith("{") || !text.endsWith("}") || text.startsWith("{}")) return null
    val inner = text.drop(1).dropLast(1).trim()
    if (inner.isEmpty()) return null
    val nameEnd = inner.indexOfFirst { it.isWhitespace() || it == ',' }
    val name = if (nameEnd < 0) inner else inner.substring(0, nameEnd)
    if (name.isEmpty()) return null
    val rest = if (nameEnd < 0) "" else inner.substring(nameEnd).trim().removePrefix(",").trim()
    val positional = mutableListOf<String>()
    val named = LinkedHashMap<String, String>()
    for (part in splitTopLevel(rest)) {
        val trimmed = part.trim()
        if (trimmed.isEmpty()) continue
        val equals = indexOfTopLevelEquals(trimmed)
        if (equals > 0) {
            named[trimmed.substring(0, equals).trim()] =
                unquote(trimmed.substring(equals + 1).trim())
        } else {
            positional += unquote(trimmed)
        }
    }
    return MarkupExtension(name, positional, named)
}

/** Strips the `{}` literal escape: `{}{Binding}` is the text `{Binding}`. */
internal fun unescapeLiteral(value: String): String = if (value.startsWith("{}")) value.drop(2) else value

/** Splits on commas that are not inside quotes or nested braces. */
private fun splitTopLevel(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val parts = mutableListOf<String>()
    var depth = 0
    var quote: Char? = null
    var start = 0
    for ((index, char) in text.withIndex()) {
        when {
            quote != null -> if (char == quote) quote = null
            char == '\'' || char == '"' -> quote = char
            char == '{' -> depth++
            char == '}' -> depth--
            char == ',' && depth == 0 -> {
                parts += text.substring(start, index)
                start = index + 1
            }
        }
    }
    parts += text.substring(start)
    return parts
}

private fun indexOfTopLevelEquals(text: String): Int {
    var depth = 0
    var quote: Char? = null
    for ((index, char) in text.withIndex()) {
        when {
            quote != null -> if (char == quote) quote = null
            char == '\'' || char == '"' -> quote = char
            char == '{' -> depth++
            char == '}' -> depth--
            char == '=' && depth == 0 -> return index
        }
    }
    return -1
}

private fun unquote(text: String): String {
    val quoted = text.length >= 2 &&
        (
            (text.first() == '\'' && text.last() == '\'') ||
                (text.first() == '"' && text.last() == '"')
            )
    return if (quoted) text.drop(1).dropLast(1) else text
}
