package dev.rotalexdev.anything.preview.engine.coverage

/**
 * Minimal JSON value model + writer + parser, dependency-free (the core
 * module has zero runtime dependencies and coverage reports must not add
 * one). Only what reports need: objects, arrays, strings, numbers, booleans,
 * null. The parser is strict about trailing garbage so a truncated report
 * file fails loudly instead of diffing against half a snapshot.
 */
public sealed interface JsonValue {
    public data class Obj(public val fields: Map<String, JsonValue>) : JsonValue
    public data class Arr(public val items: List<JsonValue>) : JsonValue
    public data class Str(public val value: String) : JsonValue
    public data class Num(public val value: Double) : JsonValue
    public data class Bool(public val value: Boolean) : JsonValue
    public data object Null : JsonValue

    public fun render(indent: Int = 2): String {
        val out = StringBuilder()
        writeTo(out, 0, indent)
        return out.toString()
    }

    private fun writeTo(out: StringBuilder, depth: Int, indent: Int) {
        when (this) {
            is Obj -> writeObject(this, out, depth, indent)
            is Arr -> writeArray(this, out, depth, indent)
            is Str -> out.append('"').append(escapeJson(value)).append('"')
            is Num -> out.append(formatJsonNumber(value))
            is Bool -> out.append(value.toString())
            Null -> out.append("null")
        }
    }

    private fun writeObject(obj: Obj, out: StringBuilder, depth: Int, indent: Int) {
        if (obj.fields.isEmpty()) {
            out.append("{}")
            return
        }
        out.append("{\n")
        val entries = obj.fields.entries.toList()
        entries.forEachIndexed { index, (key, value) ->
            out.append(" ".repeat(indent * (depth + 1)))
            out.append('"').append(escapeJson(key)).append("\": ")
            value.writeTo(out, depth + 1, indent)
            if (index < entries.lastIndex) out.append(',')
            out.append('\n')
        }
        out.append(" ".repeat(indent * depth)).append('}')
    }

    private fun writeArray(arr: Arr, out: StringBuilder, depth: Int, indent: Int) {
        if (arr.items.isEmpty()) {
            out.append("[]")
            return
        }
        val scalarOnly = arr.items.all { it is Str || it is Num || it is Bool || it is Null }
        if (scalarOnly) {
            out.append('[')
            arr.items.forEachIndexed { index, item ->
                if (index > 0) out.append(", ")
                item.writeTo(out, depth, indent)
            }
            out.append(']')
            return
        }
        out.append("[\n")
        arr.items.forEachIndexed { index, item ->
            out.append(" ".repeat(indent * (depth + 1)))
            item.writeTo(out, depth + 1, indent)
            if (index < arr.items.lastIndex) out.append(',')
            out.append('\n')
        }
        out.append(" ".repeat(indent * depth)).append(']')
    }
}

public fun jsonObject(vararg fields: Pair<String, JsonValue>): JsonValue.Obj = JsonValue.Obj(linkedMapOf(*fields))

public fun jsonArray(items: Iterable<JsonValue>): JsonValue.Arr = JsonValue.Arr(items.toList())

public fun String.json(): JsonValue.Str = JsonValue.Str(this)

public fun Int.json(): JsonValue.Num = JsonValue.Num(toDouble())

public fun Double.json(): JsonValue.Num = JsonValue.Num(this)

public fun Boolean.json(): JsonValue.Bool = JsonValue.Bool(this)

internal fun escapeJson(value: String): String {
    val out = StringBuilder(value.length)
    for (ch in value) {
        when (ch) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            else -> if (ch.code < JSON_CONTROL_LIMIT) {
                out.append("\\u").append(ch.code.toString(HEX_RADIX).padStart(4, '0'))
            } else {
                out.append(ch)
            }
        }
    }
    return out.toString()
}

internal fun formatJsonNumber(value: Double): String = when {
    value.isNaN() || value.isInfinite() -> "null"
    value == value.toLong().toDouble() && kotlin.math.abs(value) < JSON_SAFE_INTEGER ->
        value.toLong().toString()
    else -> value.toString()
}

private const val JSON_CONTROL_LIMIT: Int = 0x20
private const val HEX_RADIX: Int = 16
private const val JSON_SAFE_INTEGER: Double = 9.0e15
