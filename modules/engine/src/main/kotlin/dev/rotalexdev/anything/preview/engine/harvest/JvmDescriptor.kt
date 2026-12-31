package dev.rotalexdev.anything.preview.engine.harvest

/**
 * Parser for JVM type/method descriptors as they appear in
 * binary-compatibility-validator `.api` files, e.g.
 * `(Landroidx/compose/ui/Modifier;IF)V`.
 *
 * Descriptors are decoded to readable Kotlin-ish type names
 * (`androidx.compose.ui.Modifier`, `Int`, `Float`, `Unit`) because the
 * denominator is read by humans in reports, and because parameter identity
 * for coverage is positional + typed: `Button(Modifier, …)` and an overload
 * `Button(Boolean, …)` must not collapse into one entry.
 */
public sealed interface JvmType {
    public val displayName: String

    public data class Primitive(public val code: Char, override val displayName: String) : JvmType

    public data class ObjectType(public val internalName: String) : JvmType {
        override val displayName: String get() = internalName.replace('/', '.').replace('$', '.')
        public val simpleName: String get() = displayName.substringAfterLast('.')
        public val packageName: String get() = displayName.substringBeforeLast('.', "")
    }

    public data class ArrayType(public val element: JvmType) : JvmType {
        override val displayName: String get() = "Array<${element.displayName}>"
    }
}

public data class MethodDescriptor(public val parameters: List<JvmType>, public val returnType: JvmType) {
    public fun display(): String =
        parameters.joinToString(", ", "(", ")") { it.displayName } + ": " + returnType.displayName
}

public object JvmDescriptorParser {
    private val primitives: Map<Char, String> = mapOf(
        'Z' to "Boolean",
        'B' to "Byte",
        'C' to "Char",
        'S' to "Short",
        'I' to "Int",
        'J' to "Long",
        'F' to "Float",
        'D' to "Double",
        'V' to "Unit",
    )

    /** Parses one type descriptor at [start]; returns type and next index. */
    public fun parseType(descriptor: String, start: Int = 0): Pair<JvmType, Int>? {
        if (start >= descriptor.length) return null
        return when (val code = descriptor[start]) {
            in primitives -> JvmType.Primitive(code, primitives.getValue(code)) to start + 1
            'L' -> {
                val end = descriptor.indexOf(';', start)
                if (end < 0) {
                    null
                } else {
                    JvmType.ObjectType(descriptor.substring(start + 1, end)) to end + 1
                }
            }
            '[' -> parseType(descriptor, start + 1)?.let { (element, next) ->
                JvmType.ArrayType(element) to next
            }
            else -> null
        }
    }

    /** Parses a full `(params)return` method descriptor; null when malformed. */
    public fun parseMethod(descriptor: String): MethodDescriptor? {
        val trimmed = descriptor.trim()
        if (!trimmed.startsWith("(")) return null
        val params = mutableListOf<JvmType>()
        var index = 1
        while (index < trimmed.length && trimmed[index] != ')') {
            val (type, next) = parseType(trimmed, index) ?: return null
            params += type
            index = next
        }
        if (index >= trimmed.length) return null
        val (returnType, end) = parseType(trimmed, index + 1) ?: return null
        if (end != trimmed.length) return null
        return MethodDescriptor(params, returnType)
    }

    public fun isDescriptor(text: String): Boolean = parseMethod(text) != null
}
