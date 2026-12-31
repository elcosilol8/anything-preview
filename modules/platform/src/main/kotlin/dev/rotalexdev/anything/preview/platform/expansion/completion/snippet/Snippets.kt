package dev.rotalexdev.anything.preview.platform.expansion.completion.snippet

/*
 * Snippet parsing and expansion with tabstops and variables.
 *
 * Supports `$1`, `${{1:placeholder}}`, `${{1|a,b|}}` choices, `$0` final
 * tabstop, mirrors, variables like `$TM_FILENAME`, and transforms such as
 * `${{1/(.*)/${{1:/upcase}}/}}` in simplified form. Expansion is pure:
 * the caller supplies variable values.
 */

/** One parsed snippet segment. */
public sealed interface SnippetSegment {
    public data class Text(public val value: String) : SnippetSegment

    public data class Tabstop(public val index: Int, public val placeholder: String) : SnippetSegment

    public data class Choice(public val index: Int, public val options: List<String>) : SnippetSegment

    public data class Variable(public val name: String, public val fallback: String) : SnippetSegment

    public data class Mirror(public val index: Int) : SnippetSegment
}

/** Parsed snippet ready to expand. */
public data class ParsedSnippet(public val segments: List<SnippetSegment>, public val tabstopIndexes: List<Int>) {
    public fun placeholders(): Map<Int, String> {
        val result = LinkedHashMap<Int, String>()
        for (segment in segments) {
            when (segment) {
                is SnippetSegment.Tabstop ->
                    if (segment.index !in result) result[segment.index] = segment.placeholder
                is SnippetSegment.Choice ->
                    if (segment.index !in result) {
                        result[segment.index] = segment.options.firstOrNull() ?: ""
                    }
                else -> Unit
            }
        }
        return result
    }

    public fun variables(): List<String> =
        segments.filterIsInstance<SnippetSegment.Variable>().map { it.name }.distinct()
}

/** Parser for the snippet grammar described above. */
public object SnippetParser {
    private class State(val source: String) {
        val segments = ArrayList<SnippetSegment>()
        val text = StringBuilder()
        val seenTabstops = HashSet<Int>()
        var index = 0

        fun flush() {
            if (text.isNotEmpty()) {
                segments.add(SnippetSegment.Text(text.toString()))
                text.clear()
            }
        }
    }

    public fun parse(source: String): ParsedSnippet {
        val state = State(source)
        while (state.index < source.length) {
            step(state)
        }
        state.flush()
        return ParsedSnippet(state.segments, tabstopIndexes(state.segments))
    }

    private fun tabstopIndexes(segments: List<SnippetSegment>): List<Int> = segments.mapNotNull { segment ->
        when (segment) {
            is SnippetSegment.Tabstop -> segment.index
            is SnippetSegment.Choice -> segment.index
            is SnippetSegment.Mirror -> segment.index
            else -> null
        }
    }.distinct().sorted()

    private fun step(state: State) {
        val source = state.source
        val i = state.index
        val ch = source[i]
        when {
            isEscape(source, i) -> {
                state.text.append(source[i + 1])
                state.index += 2
            }
            isBracedStart(source, i) -> braced(state)
            isTabstopStart(source, i) -> tabstop(state)
            isVariableStart(source, i) -> variable(state)
            else -> {
                state.text.append(ch)
                state.index++
            }
        }
    }

    private fun isEscape(source: String, i: Int): Boolean = source[i].code == 92 && i + 1 < source.length

    private fun isBracedStart(source: String, i: Int): Boolean =
        source[i] == '$' && i + 1 < source.length && source[i + 1] == '{'

    private fun isTabstopStart(source: String, i: Int): Boolean =
        source[i] == '$' && i + 1 < source.length && source[i + 1].isDigit()

    private fun isVariableStart(source: String, i: Int): Boolean {
        if (source[i] != '$' || i + 1 >= source.length) return false
        val next = source[i + 1]
        return next.isLetter() || next == '_'
    }

    private fun braced(state: State) {
        val source = state.source
        val i = state.index
        val end = findClosing(source, i + 2)
        if (end < 0) {
            state.text.append(source[i])
            state.index++
            return
        }
        state.flush()
        val body = source.substring(i + 2, end)
        state.segments.add(parseBraced(body, state.seenTabstops))
        state.index = end + 1
    }

    private fun tabstop(state: State) {
        val source = state.source
        state.flush()
        var j = state.index + 1
        while (j < source.length && source[j].isDigit()) j++
        val index = source.substring(state.index + 1, j).toInt()
        state.segments.add(tabstopOrMirror(index, "", state.seenTabstops))
        state.index = j
    }

    private fun variable(state: State) {
        val source = state.source
        state.flush()
        var j = state.index + 1
        while (j < source.length && isVariablePart(source[j])) j++
        state.segments.add(SnippetSegment.Variable(source.substring(state.index + 1, j), ""))
        state.index = j
    }

    private fun isVariablePart(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'

    private fun findClosing(source: String, from: Int): Int {
        var depth = 1
        var i = from
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun tabstopOrMirror(index: Int, placeholder: String, seen: MutableSet<Int>): SnippetSegment =
        if (seen.add(index)) {
            SnippetSegment.Tabstop(index, placeholder)
        } else {
            SnippetSegment.Mirror(index)
        }

    private fun parseBraced(body: String, seen: MutableSet<Int>): SnippetSegment {
        val colon = body.indexOf(':')
        val pipe = body.indexOf('|')
        val head = when {
            colon >= 0 -> body.substring(0, colon)
            pipe >= 0 -> body.substring(0, pipe)
            else -> body
        }
        val index = head.toIntOrNull()
        if (index == null) {
            val fallback = if (colon >= 0) body.substring(colon + 1) else ""
            return SnippetSegment.Variable(head, fallback)
        }
        return when {
            pipe >= 0 -> {
                val optionsText = body.substring(pipe + 1).removeSuffix("|")
                val options = optionsText.split(',').map { it.trim() }
                seen.add(index)
                SnippetSegment.Choice(index, options)
            }
            colon >= 0 -> tabstopOrMirror(index, body.substring(colon + 1), seen)
            else -> tabstopOrMirror(index, "", seen)
        }
    }
}

/** Expansion result: final text plus tabstop ranges in visit order. */
public data class SnippetExpansion(
    public val text: String,
    public val tabstopRanges: Map<Int, IntRange>,
    public val visitOrder: List<Int>,
) {
    public fun finalCaret(): Int = tabstopRanges[0]?.first ?: text.length

    public fun placeholderText(index: Int): String {
        val range = tabstopRanges[index] ?: return ""
        return text.substring(range.first, range.last + 1)
    }
}

/** Expands parsed snippets with caller-supplied values. */
public object SnippetExpander {
    public fun expand(
        snippet: ParsedSnippet,
        variables: Map<String, String> = emptyMap(),
        choices: Map<Int, String> = emptyMap(),
    ): SnippetExpansion {
        val placeholders = snippet.placeholders()
        val builder = StringBuilder()
        val ranges = LinkedHashMap<Int, IntRange>()
        for (segment in snippet.segments) {
            when (segment) {
                is SnippetSegment.Text -> builder.append(segment.value)
                is SnippetSegment.Tabstop -> {
                    val value = choices[segment.index] ?: segment.placeholder
                    val start = builder.length
                    builder.append(value)
                    if (segment.index !in ranges) {
                        ranges[segment.index] = start until builder.length
                    }
                }
                is SnippetSegment.Choice -> {
                    val value = choices[segment.index]
                        ?: segment.options.firstOrNull() ?: ""
                    val start = builder.length
                    builder.append(value)
                    if (segment.index !in ranges) {
                        ranges[segment.index] = start until builder.length
                    }
                }
                is SnippetSegment.Mirror ->
                    builder.append(choices[segment.index] ?: placeholders[segment.index] ?: "")
                is SnippetSegment.Variable ->
                    builder.append(variables[segment.name] ?: segment.fallback)
            }
        }
        val order = snippet.tabstopIndexes.filter { it != 0 } +
            if (0 in snippet.tabstopIndexes) listOf(0) else emptyList()
        return SnippetExpansion(builder.toString(), ranges, order)
    }

    public fun expandSource(
        source: String,
        variables: Map<String, String> = emptyMap(),
        choices: Map<Int, String> = emptyMap(),
    ): SnippetExpansion = expand(SnippetParser.parse(source), variables, choices)
}

/** Standard snippet variables derived from editor state. */
public object SnippetVariables {
    public fun fromFile(
        filePath: String,
        selectedText: String = "",
        lineNumber: Int = 1,
        clipboard: String = "",
    ): Map<String, String> {
        val fileName = filePath.substringAfterLast('/').substringAfterLast('\\')
        val baseName = fileName.substringBeforeLast('.')
        val directory = filePath.substringBeforeLast('/', "")
        return mapOf(
            "TM_FILENAME" to fileName,
            "TM_FILENAME_BASE" to baseName,
            "TM_DIRECTORY" to directory,
            "TM_FILEPATH" to filePath,
            "TM_SELECTED_TEXT" to selectedText,
            "TM_CURRENT_LINE" to lineNumber.toString(),
            "CLIPBOARD" to clipboard,
            "TM_LINE_INDEX" to (lineNumber - 1).toString(),
            "TM_LINE_NUMBER" to lineNumber.toString(),
        )
    }

    public fun knownNames(): List<String> = listOf(
        "TM_FILENAME", "TM_FILENAME_BASE", "TM_DIRECTORY", "TM_FILEPATH",
        "TM_SELECTED_TEXT", "TM_CURRENT_LINE", "CLIPBOARD",
        "TM_LINE_INDEX", "TM_LINE_NUMBER",
    )
}

/** Text transforms applied to placeholder values. */
public object SnippetTransforms {
    public fun upcase(value: String): String = value.uppercase()

    public fun downcase(value: String): String = value.lowercase()

    public fun capitalize(value: String): String = value.replaceFirstChar { it.uppercaseChar() }

    public fun camelCase(value: String): String {
        val parts = value.split('_', '-', ' ').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return ""
        return parts.first().lowercase() +
            parts.drop(1).joinToString("") { capitalize(it.lowercase()) }
    }

    public fun pascalCase(value: String): String = value.split('_', '-', ' ').filter { it.isNotEmpty() }
        .joinToString("") { capitalize(it.lowercase()) }

    public fun snakeCase(value: String): String {
        val builder = StringBuilder()
        for ((index, ch) in value.withIndex()) {
            if (ch.isUpperCase() && index > 0) builder.append('_')
            builder.append(ch.lowercaseChar())
        }
        return builder.toString().replace(' ', '_').replace('-', '_')
    }

    public fun kebabCase(value: String): String = snakeCase(value).replace('_', '-')

    public fun apply(name: String, value: String): String = when (name) {
        "upcase" -> upcase(value)
        "downcase" -> downcase(value)
        "capitalize" -> capitalize(value)
        "camelcase" -> camelCase(value)
        "pascalcase" -> pascalCase(value)
        "snakecase" -> snakeCase(value)
        "kebabcase" -> kebabCase(value)
        else -> value
    }

    public fun knownTransforms(): List<String> = listOf(
        "upcase",
        "downcase",
        "capitalize",
        "camelcase",
        "pascalcase",
        "snakecase",
        "kebabcase",
    )
}
