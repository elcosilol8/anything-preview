package dev.rota.preview.engine.coverage

/** Parse failure with 1-based position; reports are machine-read, so be exact. */
public class JsonParseException(
    message: String,
    public val line: Int,
    public val column: Int,
) : IllegalArgumentException("$message at $line:$column")

/** Recursive-descent JSON parser for [JsonValue]; strict, no trailing garbage. */
public object JsonParser {
    public fun parse(text: String): JsonValue {
        val cursor = Cursor(text)
        cursor.skipWhitespace()
        val value = cursor.parseValue()
        cursor.skipWhitespace()
        if (!cursor.atEnd) cursor.fail("trailing content after JSON value")
        return value
    }

    private class Cursor(private val text: String) {
        private var pos: Int = 0

        val atEnd: Boolean get() = pos >= text.length

        fun fail(message: String): Nothing {
            val before = text.substring(0, pos.coerceAtMost(text.length))
            val line = before.count { it == '\n' } + 1
            val column = pos - before.lastIndexOf('\n')
            throw JsonParseException(message, line, column)
        }

        fun skipWhitespace() {
            while (pos < text.length && text[pos] in " \t\n\r") pos++
        }

        fun parseValue(): JsonValue {
            if (atEnd) fail("unexpected end of input")
            return when (text[pos]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> JsonValue.Str(parseString())
                't' -> parseLiteral("true", JsonValue.Bool(true))
                'f' -> parseLiteral("false", JsonValue.Bool(false))
                'n' -> parseLiteral("null", JsonValue.Null)
                else -> parseNumber()
            }
        }

        private fun parseObject(): JsonValue.Obj {
            expect('{')
            val fields = LinkedHashMap<String, JsonValue>()
            skipWhitespace()
            if (consume('}')) return JsonValue.Obj(fields)
            while (true) {
                skipWhitespace()
                if (atEnd || text[pos] != '"') fail("expected object key")
                val key = parseString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                fields[key] = parseValue()
                skipWhitespace()
                if (consume('}')) break
                expect(',')
            }
            return JsonValue.Obj(fields)
        }

        private fun parseArray(): JsonValue.Arr {
            expect('[')
            val items = mutableListOf<JsonValue>()
            skipWhitespace()
            if (consume(']')) return JsonValue.Arr(items)
            while (true) {
                skipWhitespace()
                items += parseValue()
                skipWhitespace()
                if (consume(']')) break
                expect(',')
            }
            return JsonValue.Arr(items)
        }

        private fun parseString(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                if (atEnd) fail("unterminated string")
                when (val ch = text[pos++]) {
                    '"' -> return out.toString()
                    '\\' -> out.append(parseEscape())
                    else -> out.append(ch)
                }
            }
        }

        private fun parseEscape(): Char {
            if (atEnd) fail("unterminated escape")
            return when (val esc = text[pos++]) {
                '"' -> '"'
                '\\' -> '\\'
                '/' -> '/'
                'b' -> '\b'
                'f' -> '\u000C'
                'n' -> '\n'
                'r' -> '\r'
                't' -> '\t'
                'u' -> parseUnicodeEscape()
                else -> fail("invalid escape '\\$esc'")
            }
        }

        private fun parseUnicodeEscape(): Char {
            if (pos + UNICODE_DIGITS > text.length) fail("truncated \\u escape")
            val hex = text.substring(pos, pos + UNICODE_DIGITS)
            pos += UNICODE_DIGITS
            val code = hex.toIntOrNull(HEX_RADIX) ?: fail("invalid \\u escape '$hex'")
            return code.toChar()
        }

        private fun parseLiteral(word: String, value: JsonValue): JsonValue {
            if (!text.startsWith(word, pos)) fail("invalid literal, expected '$word'")
            pos += word.length
            return value
        }

        private fun parseNumber(): JsonValue.Num {
            val start = pos
            if (!atEnd && text[pos] == '-') pos++
            while (!atEnd && text[pos].isDigit()) pos++
            if (!atEnd && text[pos] == '.') {
                pos++
                while (!atEnd && text[pos].isDigit()) pos++
            }
            if (!atEnd && (text[pos] == 'e' || text[pos] == 'E')) {
                pos++
                if (!atEnd && (text[pos] == '+' || text[pos] == '-')) pos++
                while (!atEnd && text[pos].isDigit()) pos++
            }
            val raw = text.substring(start, pos)
            val parsed = raw.toDoubleOrNull() ?: fail("invalid number '$raw'")
            return JsonValue.Num(parsed)
        }

        private fun expect(ch: Char) {
            if (atEnd || text[pos] != ch) fail("expected '$ch'")
            pos++
        }

        private fun consume(ch: Char): Boolean {
            if (!atEnd && text[pos] == ch) {
                pos++
                return true
            }
            return false
        }

        private companion object {
            const val UNICODE_DIGITS: Int = 4
            const val HEX_RADIX: Int = 16
        }
    }
}

// Typed accessors used by report (de)serialization; missing/wrong type is an
// error with the field name, never a silent default.

public fun JsonValue.Obj.required(name: String): JsonValue =
    fields[name] ?: throw IllegalArgumentException("missing JSON field '$name'")

public fun JsonValue.asString(field: String): String =
    (this as? JsonValue.Str)?.value
        ?: throw IllegalArgumentException("JSON field '$field' must be a string")

public fun JsonValue.asDouble(field: String): Double =
    (this as? JsonValue.Num)?.value
        ?: throw IllegalArgumentException("JSON field '$field' must be a number")

public fun JsonValue.asBool(field: String): Boolean =
    (this as? JsonValue.Bool)?.value
        ?: throw IllegalArgumentException("JSON field '$field' must be a boolean")

public fun JsonValue.asArray(field: String): List<JsonValue> =
    (this as? JsonValue.Arr)?.items
        ?: throw IllegalArgumentException("JSON field '$field' must be an array")

public fun JsonValue.asObject(field: String): JsonValue.Obj =
    this as? JsonValue.Obj
        ?: throw IllegalArgumentException("JSON field '$field' must be an object")
