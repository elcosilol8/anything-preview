package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath
import dev.rotalexdev.anything.preview.vfs.VirtualFileSystem

/*
 * Small data-format tools over VFS files: Java properties, INI, dotenv and
 * a minimal JSON reader/writer. Parsers preserve enough structure to edit
 * one key and write back without reformatting the whole file (properties
 * and INI keep comments and order; JSON is re-rendered canonically).
 */

/** Ordered key/value document with comments, for properties and INI files. */
public class KeyValueDocument {
    public sealed interface Line {
        public data class Entry(
            public val section: String,
            public val key: String,
            public val value: String,
            public val separator: String = "=",
        ) : Line

        public data class Comment(public val text: String) : Line

        public data class SectionHeader(public val name: String) : Line

        public data class Blank(public val text: String = "") : Line
    }

    private val lines = ArrayList<Line>()

    public fun lines(): List<Line> = lines.toList()

    public fun entries(section: String = ""): List<Line.Entry> =
        lines.filterIsInstance<Line.Entry>().filter { it.section == section }

    public fun sections(): List<String> = lines.filterIsInstance<Line.SectionHeader>().map { it.name }

    public fun get(key: String, section: String = ""): String? = entries(section).lastOrNull { it.key == key }?.value

    public fun getInt(key: String, section: String = ""): Int? = get(key, section)?.toIntOrNull()

    public fun getBoolean(key: String, section: String = ""): Boolean? = when (get(key, section)?.lowercase()) {
        "true", "yes", "1", "on" -> true
        "false", "no", "0", "off" -> false
        else -> null
    }

    public fun keys(section: String = ""): List<String> = entries(section).map { it.key }.distinct()

    /** Sets [key], replacing the last occurrence or appending at section end. */
    public fun set(key: String, value: String, section: String = "") {
        val existingIndex = lines.indexOfLast {
            it is Line.Entry && it.key == key && it.section == section
        }
        if (existingIndex >= 0) {
            val old = lines[existingIndex] as Line.Entry
            lines[existingIndex] = old.copy(value = value)
            return
        }
        if (section.isNotEmpty() && section !in sections()) {
            lines.add(Line.SectionHeader(section))
        }
        val insertAt = if (section.isEmpty()) {
            lines.size
        } else {
            val headerIndex = lines.indexOfLast {
                it is Line.SectionHeader && it.name == section
            }
            var cursor = headerIndex + 1
            while (cursor < lines.size && lines[cursor] !is Line.SectionHeader) cursor++
            cursor
        }
        lines.add(insertAt, Line.Entry(section, key, value))
    }

    public fun remove(key: String, section: String = ""): Boolean {
        val before = lines.size
        lines.removeAll { it is Line.Entry && it.key == key && it.section == section }
        return lines.size != before
    }

    internal fun addLine(line: Line) {
        lines.add(line)
    }

    public fun render(): String = lines.joinToString("\n") { line ->
        when (line) {
            is Line.Entry -> "${line.key}${line.separator}${line.value}"
            is Line.Comment -> line.text
            is Line.SectionHeader -> "[${line.name}]"
            is Line.Blank -> line.text
        }
    } + if (lines.isEmpty()) "" else "\n"

    public fun toMap(section: String = ""): Map<String, String> = entries(section).associate { it.key to it.value }
}

public object PropertiesFormat {
    /** Parses Java-properties text: `key=value`, `key: value`, `#`/`!` comments. */
    public fun parse(text: String): KeyValueDocument {
        val document = KeyValueDocument()
        var pendingContinuation: String? = null
        for (rawLine in text.lines()) {
            val line = if (pendingContinuation != null) {
                val joined = pendingContinuation + rawLine.trimStart()
                pendingContinuation = null
                joined
            } else {
                rawLine
            }
            if (line.endsWith("\\") && !line.endsWith("\\\\")) {
                pendingContinuation = line.dropLast(1)
                continue
            }
            val trimmed = line.trim()
            when {
                trimmed.isEmpty() -> document.addLine(KeyValueDocument.Line.Blank())
                trimmed.startsWith("#") || trimmed.startsWith("!") ->
                    document.addLine(KeyValueDocument.Line.Comment(line))
                else -> {
                    val separatorIndex = findSeparator(trimmed)
                    if (separatorIndex < 0) {
                        document.addLine(
                            KeyValueDocument.Line.Entry("", unescape(trimmed), ""),
                        )
                    } else {
                        val key = unescape(trimmed.substring(0, separatorIndex).trim())
                        var rest = trimmed.substring(separatorIndex).trimStart()
                        var separator = "="
                        if (rest.startsWith("=") || rest.startsWith(":")) {
                            separator = rest.substring(0, 1)
                            rest = rest.drop(1).trimStart()
                        }
                        document.addLine(
                            KeyValueDocument.Line.Entry(
                                section = "",
                                key = key,
                                value = unescape(rest),
                                separator = separator,
                            ),
                        )
                    }
                }
            }
        }
        return document
    }

    private fun findSeparator(line: String): Int {
        var escaped = false
        for (index in line.indices) {
            val ch = line[index]
            when {
                escaped -> escaped = false
                ch == '\\' -> escaped = true
                ch == '=' || ch == ':' || ch == ' ' || ch == '\t' -> return index
            }
        }
        return -1
    }

    public fun unescape(text: String): String {
        val out = StringBuilder()
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            if (ch == '\\' && index + 1 < text.length) {
                when (val next = text[index + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    'u' -> {
                        if (index + 5 < text.length) {
                            val hex = text.substring(index + 2, index + 6)
                            out.append(hex.toIntOrNull(16)?.toChar() ?: 'u')
                            index += 4
                        } else {
                            out.append('u')
                        }
                    }
                    else -> out.append(next)
                }
                index += 2
            } else {
                out.append(ch)
                index++
            }
        }
        return out.toString()
    }

    public fun escape(text: String): String = buildString {
        for (ch in text) {
            when (ch) {
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\t' -> append("\\t")
                '\r' -> append("\\r")
                '=' -> append("\\=")
                ':' -> append("\\:")
                else -> append(ch)
            }
        }
    }
}

public object IniFormat {
    /** Parses INI text with `[section]` headers and `;`/`#` comments. */
    public fun parse(text: String): KeyValueDocument {
        val document = KeyValueDocument()
        var section = ""
        for (rawLine in text.lines()) {
            val trimmed = rawLine.trim()
            when {
                trimmed.isEmpty() -> document.addLine(KeyValueDocument.Line.Blank())
                trimmed.startsWith(";") || trimmed.startsWith("#") ->
                    document.addLine(KeyValueDocument.Line.Comment(rawLine))
                trimmed.startsWith("[") && trimmed.endsWith("]") -> {
                    section = trimmed.substring(1, trimmed.length - 1).trim()
                    document.addLine(KeyValueDocument.Line.SectionHeader(section))
                }
                else -> {
                    val equals = trimmed.indexOf('=')
                    if (equals < 0) {
                        document.addLine(
                            KeyValueDocument.Line.Entry(section, trimmed, "true"),
                        )
                    } else {
                        document.addLine(
                            KeyValueDocument.Line.Entry(
                                section = section,
                                key = trimmed.substring(0, equals).trim(),
                                value = unquote(trimmed.substring(equals + 1).trim()),
                            ),
                        )
                    }
                }
            }
        }
        return document
    }

    private fun unquote(value: String): String {
        val doubleQuoted = value.startsWith("\"") && value.endsWith("\"")
        val singleQuoted = value.startsWith("'") && value.endsWith("'")
        return if (value.length >= 2 && (doubleQuoted || singleQuoted)) {
            value.substring(1, value.length - 1)
        } else {
            value
        }
    }
}

public object DotEnvFormat {
    /** Parses dotenv text: `KEY=value`, optional `export`, quoted values. */
    public fun parse(text: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val body = line.removePrefix("export ").trim()
            val equals = body.indexOf('=')
            if (equals < 0) continue
            val key = body.substring(0, equals).trim()
            var value = body.substring(equals + 1).trim()
            if (value.length >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
                value = PropertiesFormat.unescape(value.substring(1, value.length - 1))
            } else if (value.length >= 2 && value.startsWith("'") && value.endsWith("'")) {
                value = value.substring(1, value.length - 1)
            } else {
                value = value.substringBefore(" #").trim()
            }
            if (key.isNotEmpty()) result[key] = value
        }
        return result
    }

    public fun render(values: Map<String, String>): String = values.entries.joinToString("\n") { (key, value) ->
        if (value.any { it.isWhitespace() || it == '#' }) {
            "$key=\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        } else {
            "$key=$value"
        }
    } + "\n"

    /** Expands `${VAR}` and `$VAR` references from [environment]. */
    public fun expand(value: String, environment: Map<String, String>): String {
        var result = value
        val braced = Regex("""\$\{([A-Za-z_][A-Za-z0-9_]*)}""")
        result = braced.replace(result) { match ->
            environment[match.groupValues[1]] ?: ""
        }
        val plain = Regex("""\$([A-Za-z_][A-Za-z0-9_]*)""")
        result = plain.replace(result) { match ->
            environment[match.groupValues[1]] ?: ""
        }
        return result
    }
}

/** Minimal JSON value model with parser and canonical writer. */
public sealed interface JsonValue {
    public data class Obj(public val fields: Map<String, JsonValue>) : JsonValue

    public data class Arr(public val items: List<JsonValue>) : JsonValue

    public data class Str(public val value: String) : JsonValue

    public data class Num(public val raw: String) : JsonValue {
        public val asDouble: Double get() = raw.toDouble()

        public val asLong: Long get() = raw.toDouble().toLong()
    }

    public data class Bool(public val value: Boolean) : JsonValue

    public data object Null : JsonValue

    public fun asObject(): Map<String, JsonValue>? = (this as? Obj)?.fields

    public fun asArray(): List<JsonValue>? = (this as? Arr)?.items

    public fun asString(): String? = (this as? Str)?.value

    public fun get(key: String): JsonValue? = asObject()?.get(key)

    public fun render(indent: Int = 2): String {
        val out = StringBuilder()
        writeTo(out, 0, indent)
        return out.toString()
    }

    private fun writeTo(out: StringBuilder, level: Int, indent: Int) {
        when (this) {
            is Obj -> {
                if (fields.isEmpty()) {
                    out.append("{}")
                    return
                }
                out.append("{\n")
                val entries = fields.entries.toList()
                entries.forEachIndexed { index, (key, value) ->
                    out.append(" ".repeat(indent * (level + 1)))
                    out.append(quote(key)).append(": ")
                    value.writeTo(out, level + 1, indent)
                    if (index < entries.size - 1) out.append(',')
                    out.append('\n')
                }
                out.append(" ".repeat(indent * level)).append('}')
            }
            is Arr -> {
                if (items.isEmpty()) {
                    out.append("[]")
                    return
                }
                out.append("[\n")
                items.forEachIndexed { index, item ->
                    out.append(" ".repeat(indent * (level + 1)))
                    item.writeTo(out, level + 1, indent)
                    if (index < items.size - 1) out.append(',')
                    out.append('\n')
                }
                out.append(" ".repeat(indent * level)).append(']')
            }
            is Str -> out.append(quote(value))
            is Num -> out.append(raw)
            is Bool -> out.append(value.toString())
            Null -> out.append("null")
        }
    }

    public companion object {
        public fun quote(text: String): String = buildString {
            append('"')
            for (ch in text) {
                when (ch) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    '\b' -> append("\\b")
                    '' -> append("\\f")
                    else -> if (ch.code < 32) {
                        append("\\u")
                        append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
            append('"')
        }
    }
}

public class JsonParseException(message: String) : RuntimeException(message)

public object JsonFormat {
    public fun parse(text: String): JsonValue {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.atEnd()) {
            throw JsonParseException("trailing content at ${parser.position}")
        }
        return value
    }

    public fun parseOrNull(text: String): JsonValue? = try {
        parse(text)
    } catch (failure: JsonParseException) {
        null
    }

    private class Parser(private val text: String) {
        var position: Int = 0
            private set

        fun atEnd(): Boolean = position >= text.length

        fun skipWhitespace() {
            while (position < text.length && text[position].isWhitespace()) position++
        }

        fun parseValue(): JsonValue {
            skipWhitespace()
            if (atEnd()) throw JsonParseException("unexpected end of input")
            return when (text[position]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true", JsonValue.Bool(true))
                'f' -> parseLiteral("false", JsonValue.Bool(false))
                'n' -> parseLiteral("null", JsonValue.Null)
                else -> parseNumber()
            }
        }

        private fun parseObject(): JsonValue {
            expect('{')
            val fields = LinkedHashMap<String, JsonValue>()
            skipWhitespace()
            if (peek('}')) {
                position++
                return JsonValue.Obj(fields)
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                fields[key] = parseValue()
                skipWhitespace()
                when {
                    peek(',') -> position++
                    peek('}') -> {
                        position++
                        return JsonValue.Obj(fields)
                    }
                    else -> throw JsonParseException("expected ',' or '}' at $position")
                }
            }
        }

        private fun parseArray(): JsonValue {
            expect('[')
            val items = ArrayList<JsonValue>()
            skipWhitespace()
            if (peek(']')) {
                position++
                return JsonValue.Arr(items)
            }
            while (true) {
                items.add(parseValue())
                skipWhitespace()
                when {
                    peek(',') -> position++
                    peek(']') -> {
                        position++
                        return JsonValue.Arr(items)
                    }
                    else -> throw JsonParseException("expected ',' or ']' at $position")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val out = StringBuilder()
            while (position < text.length) {
                val ch = text[position]
                when {
                    ch == '"' -> {
                        position++
                        return out.toString()
                    }
                    ch == '\\' && position + 1 < text.length -> {
                        when (val escaped = text[position + 1]) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'b' -> out.append('\b')
                            'f' -> out.append('')
                            'u' -> {
                                val hex = text.substring(position + 2, position + 6)
                                out.append(hex.toInt(16).toChar())
                                position += 4
                            }
                            else -> throw JsonParseException(
                                "bad escape \\$escaped at $position",
                            )
                        }
                        position += 2
                    }
                    else -> {
                        out.append(ch)
                        position++
                    }
                }
            }
            throw JsonParseException("unterminated string")
        }

        private fun parseNumber(): JsonValue {
            val start = position
            if (peek('-')) position++
            while (position < text.length &&
                (text[position].isDigit() || text[position] in ".eE+-")
            ) {
                position++
            }
            if (start == position) {
                throw JsonParseException("unexpected character at $position")
            }
            val raw = text.substring(start, position)
            if (raw.toDoubleOrNull() == null) {
                throw JsonParseException("bad number '$raw' at $start")
            }
            return JsonValue.Num(raw)
        }

        private fun parseLiteral(word: String, value: JsonValue): JsonValue {
            if (!text.startsWith(word, position)) {
                throw JsonParseException("expected '$word' at $position")
            }
            position += word.length
            return value
        }

        private fun peek(ch: Char): Boolean = position < text.length && text[position] == ch

        private fun expect(ch: Char) {
            skipWhitespace()
            if (!peek(ch)) throw JsonParseException("expected '$ch' at $position")
            position++
        }
    }
}

/** Reads and edits data files inside a VFS in place. */
public class VfsDataFiles(private val vfs: VirtualFileSystem) {
    public fun readProperties(path: VPath): KeyValueDocument = PropertiesFormat.parse(vfs.readText(path) ?: "")

    public fun writeProperties(path: VPath, document: KeyValueDocument) {
        vfs.writeText(path, document.render())
    }

    public fun setProperty(path: VPath, key: String, value: String) {
        val document = readProperties(path)
        document.set(key, value)
        writeProperties(path, document)
    }

    public fun readIni(path: VPath): KeyValueDocument = IniFormat.parse(vfs.readText(path) ?: "")

    public fun readDotEnv(path: VPath): Map<String, String> = DotEnvFormat.parse(vfs.readText(path) ?: "")

    public fun readJson(path: VPath): JsonValue? = vfs.readText(path)?.let { JsonFormat.parseOrNull(it) }

    public fun writeJson(path: VPath, value: JsonValue) {
        vfs.writeText(path, value.render() + "\n")
    }
}
