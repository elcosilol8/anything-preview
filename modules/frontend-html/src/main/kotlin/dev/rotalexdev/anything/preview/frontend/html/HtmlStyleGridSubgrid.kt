package dev.rotalexdev.anything.preview.frontend.html

/*
 * Subgrid track-list normalization: `subgrid` plus its optional
 * line-name groups, split from HtmlStyleGrid.kt for the detekt
 * per-file function limit.
 */

/** `[name name]` with validated idents, single-spaced; null when malformed. */
internal fun normalizeLineNames(token: String): String? {
    if (!token.startsWith("[") || !token.endsWith("]")) return null
    val names = token.removeSurrounding("[", "]").trim()
        .split(Regex("\\s+")).filter { it.isNotEmpty() }
    val valid = names.isNotEmpty() &&
        names.all {
            GRID_IDENT.matches(it) && it !in setOf("auto", "span", "default")
        }
    return if (valid) "[${names.joinToString(" ")}]" else null
}

/**
 * `subgrid` plus its optional line-name list: `[names]` groups and
 * `repeat(n, [names] …)` only — a track size here is malformed.
 */
internal fun normalizeSubgrid(text: String): String? {
    // `subgrid[a]` tokenizes as the keyword plus a line-name group.
    val spaced = if (text.startsWith("subgrid[")) "subgrid " + text.removePrefix("subgrid") else text
    val tokens = splitGridTokens(spaced)
    if (tokens.firstOrNull() != "subgrid") return null
    val normalized = mutableListOf("subgrid")
    var groups = 0
    for (token in tokens.drop(1)) {
        when {
            token.startsWith("[") -> {
                normalized += normalizeLineNames(token) ?: return null
                groups++
            }
            token.startsWith("repeat(") && token.endsWith(")") -> {
                val repeat = normalizeSubgridRepeat(token) ?: return null
                groups += repeat.second
                normalized += repeat.first
            }
            else -> return null
        }
        if (groups > 1000) return null
    }
    return normalized.joinToString(" ")
}

/** `repeat(n, [names] …)` inside a subgrid: (normalized, name groups). */
internal fun normalizeSubgridRepeat(token: String): Pair<String, Int>? {
    val inner = token.substring(token.indexOf('(') + 1, token.length - 1)
    val comma = gridTopLevelComma(inner) ?: return null
    val count = inner.substring(0, comma).trim().toIntOrNull()
        ?.takeIf { it in 1..1000 } ?: return null
    val names = splitGridTokens(inner.substring(comma + 1))
        .map { normalizeLineNames(it) ?: return null }
    if (names.isEmpty()) return null
    return "repeat($count, ${names.joinToString(" ")})" to count * names.size
}
