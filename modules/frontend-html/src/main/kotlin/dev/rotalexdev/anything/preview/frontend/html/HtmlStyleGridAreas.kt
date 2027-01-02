package dev.rotalexdev.anything.preview.frontend.html

/**
 * Shape (columns to rows) of a `grid-template-areas` value, or null when
 * malformed: unquoted, ragged rows, bad names, or a name whose cells do
 * not form one filled rectangle (invalid as a whole in CSS).
 */
internal fun gridAreasShape(value: String): Pair<Int, Int>? {
    val rows = mutableListOf<List<String?>>()
    var index = 0
    val text = value.trim()
    while (index < text.length) {
        val char = text[index]
        when {
            char.isWhitespace() -> index++
            char == '\'' || char == '"' -> {
                val end = text.indexOf(char, index + 1)
                if (end < 0) return null
                val cells = text.substring(index + 1, end).trim()
                    .split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (cells.isEmpty()) return null
                rows += cells.map { if (it.all { cell -> cell == '.' }) null else it }
                index = end + 1
            }
            else -> return null
        }
    }
    if (rows.isEmpty()) return null
    val columns = rows.first().size
    if (columns == 0 || rows.any { it.size != columns }) return null
    val names = rows.flatten().filterNotNull()
    if (names.any { !GRID_IDENT.matches(it) }) return null
    for (name in names.distinct()) {
        val cells = rows.flatMapIndexed { row, line ->
            line.mapIndexedNotNull { column, cell -> if (cell == name) row to column else null }
        }
        val rowSpan = cells.maxOf { it.first } - cells.minOf { it.first } + 1
        val columnSpan = cells.maxOf { it.second } - cells.minOf { it.second } + 1
        if (cells.size != rowSpan * columnSpan) return null
    }
    return columns to rows.size
}

/** A `grid-area` value: one area name, or 1–4 numeric line/`span N`/`auto` parts. */
internal fun isValidGridArea(value: String): Boolean {
    val text = value.trim()
    if (text.isEmpty()) return false
    if ('/' !in text && GRID_IDENT.matches(text) && text.lowercase() !in setOf("auto", "span")) return true
    val parts = text.split('/').map { it.trim().lowercase() }
    if (parts.size !in 1..4) return false
    return parts.all { part ->
        part == "auto" ||
            part.toIntOrNull()?.let { it != 0 } == true ||
            (part.startsWith("span") && part.removePrefix("span").trim().toIntOrNull()?.let { it > 0 } == true)
    }
}

/** Splits on top-level whitespace, keeping `(…)` and `[…]` groups whole. */
internal fun splitGridTokens(value: String): List<String> {
    val tokens = mutableListOf<String>()
    var depth = 0
    var start = -1
    for (index in value.indices) {
        val char = value[index]
        when {
            char == '(' || char == '[' -> {
                if (start < 0) start = index
                depth++
            }
            char == ')' || char == ']' -> depth--
            char.isWhitespace() && depth == 0 -> {
                if (start >= 0) {
                    tokens += value.substring(start, index)
                    start = -1
                }
            }
            else -> if (start < 0) start = index
        }
    }
    if (start >= 0) tokens += value.substring(start)
    return tokens
}

/** Index of the first comma outside any nested parentheses, or null. */
internal fun gridTopLevelComma(value: String): Int? {
    var depth = 0
    for (index in value.indices) {
        when (value[index]) {
            '(' -> depth++
            ')' -> depth--
            ',' -> if (depth == 0) return index
        }
    }
    return null
}
