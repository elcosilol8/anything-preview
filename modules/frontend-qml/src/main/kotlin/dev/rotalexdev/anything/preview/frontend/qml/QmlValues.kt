package dev.rotalexdev.anything.preview.frontend.qml

import dev.rotalexdev.anything.preview.unified.ir.PropValue
import dev.rotalexdev.anything.preview.unified.ir.SourceSpan

/**
 * Parsed QML value. Only literals, identifier references and literal
 * arrays/objects are typed; anything that would need a JavaScript engine
 * (bindings, calls, operators, script blocks) stays [Expression]/[Script]
 * raw text and is never executed by this frontend.
 */
internal sealed interface QmlValue {
    val span: SourceSpan

    data class Str(val value: String, override val span: SourceSpan) : QmlValue

    data class Num(val value: Double, override val span: SourceSpan) : QmlValue

    data class Bool(val value: Boolean, override val span: SourceSpan) : QmlValue

    data class Null(override val span: SourceSpan) : QmlValue

    /** Dotted identifier path: `parent`, `root.width`, `Text.AlignHCenter`. */
    data class Ident(val path: List<String>, override val span: SourceSpan) : QmlValue {
        val dotted: String get() = path.joinToString(".")
    }

    data class ArrayVal(val items: List<QmlValue>, override val span: SourceSpan) : QmlValue

    data class ObjectVal(val entries: Map<String, QmlValue>, override val span: SourceSpan) : QmlValue

    /** A child object used as a value, e.g. `State { ... }` inside `states: [...]`. */
    data class ChildObject(val node: QmlObject, override val span: SourceSpan) : QmlValue

    /** A binding/call/operator expression kept raw; never evaluated. */
    data class Expression(val raw: String, override val span: SourceSpan) : QmlValue

    /** A `{ ... }` script block kept raw; never executed. */
    data class Script(val raw: String, override val span: SourceSpan) : QmlValue
}

/** One member of a QML object body. */
internal sealed interface QmlMember {
    val span: SourceSpan

    /** `name: value`, including dotted names (`anchors.fill`, `Layout.fillWidth`). */
    data class Assignment(val name: String, val value: QmlValue, override val span: SourceSpan) : QmlMember

    /**
     * A nested object: a child item. [propertyName] is set for object-valued
     * properties (`background: Rectangle { ... }`), which are declared and
     * kept as children, not applied as that property.
     */
    data class Child(val node: QmlObject, override val span: SourceSpan, val propertyName: String? = null) : QmlMember

    /**
     * Signal handler (`onClicked: { ... }`). [body] is the raw handler text,
     * declared for dispatch-as-state-mark; it is never executed.
     */
    data class Handler(val name: String, val body: String, override val span: SourceSpan) : QmlMember

    /**
     * `property`/`signal`/`function`/`enum` declaration. Declared in props;
     * functions and property bindings are never executed or evaluated.
     */
    data class Declaration(
        val kind: String,
        val name: String,
        val value: QmlValue?,
        val raw: String,
        override val span: SourceSpan,
    ) : QmlMember
}

/** One parsed QML object: `TypeName { members }`. */
internal data class QmlObject(
    /** Local type name (`Button` for `Controls.Button`). */
    val typeName: String,
    /** Qualified spelling as written (`Controls.Button`). */
    val qualifiedName: String,
    val members: List<QmlMember>,
    val span: SourceSpan,
)

/** A parsed document: leading imports/pragmas plus the single root object. */
internal data class QmlDocument(val imports: List<String>, val root: QmlObject)

/**
 * A Qt color literal: `#RGB`, `#RRGGBB`, `#AARRGGBB` (Qt puts alpha first,
 * matching [PropValue.Color.parseOrNull]) or a common named color.
 * Anything else returns null so the converter can warn and keep the raw text.
 */
internal fun parseQmlColor(value: String): PropValue.Color? {
    val text = value.trim()
    if (text.startsWith("#")) return PropValue.Color.parseOrNull(text)
    return NAMED_COLORS[text.lowercase()]?.let { PropValue.Color(it) }
}

/** `RowLayout` -> `row-layout`, for namespaced kinds of unknown types. */
internal fun kebabCase(name: String): String {
    val result = StringBuilder()
    for ((index, char) in name.withIndex()) {
        when {
            char.isUpperCase() && index > 0 && name[index - 1].isLowerCase() ->
                result.append('-').append(char.lowercaseChar())

            char.isLetterOrDigit() -> result.append(char.lowercaseChar())
            else -> result.append('-')
        }
    }
    return result.toString().trim('-').ifEmpty { "item" }
}

/** Common Qt/SVG named colors, packed ARGB. Not the full SVG table. */
internal val NAMED_COLORS: Map<String, Long> = mapOf(
    "transparent" to 0x00000000L,
    "black" to 0xFF000000L,
    "white" to 0xFFFFFFFFL,
    "red" to 0xFFFF0000L,
    "green" to 0xFF008000L,
    "blue" to 0xFF0000FFL,
    "yellow" to 0xFFFFFF00L,
    "orange" to 0xFFFFA500L,
    "purple" to 0xFF800080L,
    "pink" to 0xFFFFC0CBL,
    "brown" to 0xFFA52A2AL,
    "gray" to 0xFF808080L,
    "grey" to 0xFF808080L,
    "lightgray" to 0xFFD3D3D3L,
    "lightgrey" to 0xFFD3D3D3L,
    "darkgray" to 0xFFA9A9A9L,
    "darkgrey" to 0xFFA9A9A9L,
    "silver" to 0xFFC0C0C0L,
    "gold" to 0xFFFFD700L,
    "cyan" to 0xFF00FFFFL,
    "magenta" to 0xFFFF00FFL,
    "lime" to 0xFF00FF00L,
    "navy" to 0xFF000080L,
    "teal" to 0xFF008080L,
    "maroon" to 0xFF800000L,
    "olive" to 0xFF808000L,
    "aqua" to 0xFF00FFFFL,
    "fuchsia" to 0xFFFF00FFL,
    "coral" to 0xFFFF7F50L,
    "crimson" to 0xFFDC143CL,
    "indigo" to 0xFF4B0082L,
    "ivory" to 0xFFFFFFF0L,
    "khaki" to 0xFFF0E68CL,
    "lavender" to 0xFFE6E6FAL,
    "salmon" to 0xFFFA8072L,
    "skyblue" to 0xFF87CEEBL,
    "steelblue" to 0xFF4682B4L,
    "tomato" to 0xFFFF6347L,
    "turquoise" to 0xFF40E0D0L,
    "violet" to 0xFFEE82EEL,
)
