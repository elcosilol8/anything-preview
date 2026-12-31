package dev.rotalexdev.anything.preview.engine.hotreload

import dev.rotalexdev.anything.preview.engine.paint.ArgbColor

/*
 * Property inspector: typed view of an IR node's props, editable, with
 * write-back to the original source (XML attribute or Kotlin named
 * argument) via source spans. Edits are values (SourceEdit) so the host
 * applies them through its own document model; an undo stack is included
 * for standalone use.
 */

public enum class PropKind { STRING, INT, FLOAT, BOOLEAN, COLOR, DP, SP, ENUM, DIMENSION }

public data class InspectorProp(
    public val name: String,
    public val kind: PropKind,
    public val value: String,
    public val enumValues: List<String> = emptyList(),
    public val editable: Boolean = true,
    public val source: SourceSpan? = null,
) {
    /** Validates [candidate] against this prop's kind; null means valid. */
    public fun validate(candidate: String): String? = validateValue(kind, candidate, enumValues)

    public fun asBoolean(): Boolean? = value.toBooleanStrictOrNull()
    public fun asFloat(): Float? = value.removeSuffix("dp").removeSuffix("sp").toFloatOrNull()
    public fun asColor(): ArgbColor? = ArgbColor.parse(value)
}

public fun validateValue(kind: PropKind, candidate: String, enumValues: List<String> = emptyList()): String? =
    when (kind) {
        PropKind.STRING -> null
        PropKind.INT -> if (candidate.toIntOrNull() == null) "'$candidate' is not an int" else null
        PropKind.FLOAT -> if (candidate.toFloatOrNull() == null) "'$candidate' is not a float" else null
        PropKind.BOOLEAN ->
            if (candidate.toBooleanStrictOrNull() == null) "'$candidate' is not true/false" else null
        PropKind.COLOR -> if (ArgbColor.parse(candidate) == null) "'$candidate' is not a color" else null
        PropKind.DP -> validateDimension(candidate, "dp")
        PropKind.SP -> validateDimension(candidate, "sp")
        PropKind.DIMENSION -> validateDimension(candidate, null)
        PropKind.ENUM ->
            if (candidate in enumValues) null else "'$candidate' not in $enumValues"
    }

private fun validateDimension(candidate: String, unit: String?): String? {
    val trimmed = candidate.trim()
    if (trimmed in setOf("match_parent", "wrap_content", "fillMaxSize")) return null
    val numeric = trimmed.removeSuffix("dp").removeSuffix("sp").removeSuffix("px")
    if (numeric.toFloatOrNull() == null) return "'$candidate' is not a dimension"
    if (unit != null && !trimmed.endsWith(unit) && trimmed.toFloatOrNull() == null) {
        return "'$candidate' must end with $unit"
    }
    return null
}

/** Infers a prop kind from its name/value when no schema is registered. */
public fun inferPropKind(name: String, value: String): PropKind {
    val lower = name.lowercase()
    return when {
        lower.contains("color") || lower.contains("tint") || lower == "background" -> PropKind.COLOR
        value.toBooleanStrictOrNull() != null -> PropKind.BOOLEAN
        lower.endsWith("dp") ||
            lower.contains("padding") ||
            lower.contains("margin") ||
            lower.contains("width") ||
            lower.contains("height") ||
            lower.contains("size") ||
            lower.contains("radius") ||
            lower.contains("elevation") -> PropKind.DP
        lower.contains("textsize") || lower.contains("fontsize") -> PropKind.SP
        value.toIntOrNull() != null -> PropKind.INT
        value.toFloatOrNull() != null -> PropKind.FLOAT
        ArgbColor.parse(value) != null && value.startsWith("#") -> PropKind.COLOR
        else -> PropKind.STRING
    }
}

/** Schema registry: known props per node kind, with enum values. */
public class InspectorSchema {
    private val schemas = mutableMapOf<String, Map<String, Pair<PropKind, List<String>>>>()

    public fun register(kind: String, props: Map<String, PropKind>): InspectorSchema {
        schemas[kind] = props.mapValues { it.value to emptyList() }
        return this
    }

    public fun registerEnum(kind: String, prop: String, values: List<String>): InspectorSchema {
        val existing = schemas[kind].orEmpty().toMutableMap()
        existing[prop] = PropKind.ENUM to values
        schemas[kind] = existing
        return this
    }

    public fun propsOf(node: IrNode): List<InspectorProp> {
        val schema = schemas[node.kind].orEmpty()
        val names = (schema.keys + node.props.keys).sorted()
        return names.map { name ->
            val (kind, enumValues) = schema[name] ?: (inferPropKind(name, node.props[name] ?: "") to emptyList())
            InspectorProp(
                name = name,
                kind = kind,
                value = node.props[name] ?: "",
                enumValues = enumValues,
                source = node.propSources[name],
            )
        }
    }

    public companion object {
        /** Common Android XML + Compose prop schemas. */
        public fun defaults(): InspectorSchema {
            val schema = InspectorSchema()
            val common = mapOf(
                "layout_width" to PropKind.DIMENSION,
                "layout_height" to PropKind.DIMENSION,
                "padding" to PropKind.DP,
                "text" to PropKind.STRING,
                "textColor" to PropKind.COLOR,
                "textSize" to PropKind.SP,
                "background" to PropKind.COLOR,
                "visibility" to PropKind.ENUM,
                "enabled" to PropKind.BOOLEAN,
                "alpha" to PropKind.FLOAT,
                "elevation" to PropKind.DP,
            )
            for (kind in listOf("TextView", "Button", "LinearLayout", "FrameLayout", "ImageView", "View")) {
                schema.register(kind, common)
                schema.registerEnum(kind, "visibility", listOf("visible", "invisible", "gone"))
            }
            schema.register(
                "Text",
                mapOf(
                    "text" to PropKind.STRING,
                    "fontSize" to PropKind.SP,
                    "color" to PropKind.COLOR,
                    "maxLines" to PropKind.INT,
                ),
            )
            schema.register(
                "Button",
                mapOf("enabled" to PropKind.BOOLEAN, "text" to PropKind.STRING),
            )
            return schema
        }
    }
}

/** One text replacement in a source file. */
public data class SourceEdit(
    public val file: String,
    public val startOffset: Int,
    public val endOffset: Int,
    public val replacement: String,
    public val description: String = "",
) {
    /** Applies this edit to [source] (assumed to be [file]'s content). */
    public fun applyTo(source: String): String {
        require(startOffset in 0..source.length && endOffset in startOffset..source.length) {
            "edit $startOffset..$endOffset outside source of length ${source.length}"
        }
        return source.substring(0, startOffset) + replacement + source.substring(endOffset)
    }

    /** The inverse edit, given the source before this edit was applied. */
    public fun inverse(sourceBefore: String): SourceEdit = SourceEdit(
        file = file,
        startOffset = startOffset,
        endOffset = startOffset + replacement.length,
        replacement = sourceBefore.substring(startOffset, endOffset),
        description = "undo: $description",
    )
}

public enum class SourceLanguage { XML, KOTLIN }

/**
 * Builds write-back edits. When the prop already has a value span, the
 * edit replaces just the value; otherwise it inserts a new attribute /
 * named argument after the node's opening token.
 */
public class InspectorWriter(private val schema: InspectorSchema = InspectorSchema.defaults()) {
    public sealed interface WriteResult {
        public data class Edit(public val edit: SourceEdit) : WriteResult
        public data class Invalid(public val reason: String) : WriteResult
    }

    public fun editProp(
        node: IrNode,
        propName: String,
        newValue: String,
        source: String,
        language: SourceLanguage,
    ): WriteResult {
        val prop = schema.propsOf(node).firstOrNull { it.name == propName }
            ?: InspectorProp(propName, inferPropKind(propName, newValue), node.props[propName] ?: "")
        prop.validate(newValue)?.let { return WriteResult.Invalid(it) }
        val span = node.propSources[propName]
        if (span != null) {
            val formatted = formatValue(newValue, language, prop.kind, source, span)
            return WriteResult.Edit(
                SourceEdit(span.file, span.startOffset, span.endOffset, formatted, "set $propName"),
            )
        }
        val nodeSpan = node.source
            ?: return WriteResult.Invalid("node '${node.id}' has no source span")
        return insertProp(node, propName, newValue, source, language, nodeSpan, prop.kind)
    }

    private fun formatValue(
        value: String,
        language: SourceLanguage,
        kind: PropKind,
        source: String,
        span: SourceSpan,
    ): String {
        val existing = source.substring(span.startOffset, span.endOffset)
        val quoted = existing.startsWith("\"")
        return when (language) {
            SourceLanguage.XML -> if (quoted) "\"$value\"" else value
            SourceLanguage.KOTLIN -> when (kind) {
                PropKind.STRING, PropKind.ENUM -> "\"${escapeKotlin(value)}\""
                PropKind.DP, PropKind.SP -> {
                    val numeric = value.removeSuffix("dp").removeSuffix("sp")
                    val unit = if (kind == PropKind.SP) "sp" else "dp"
                    "$numeric.$unit"
                }
                PropKind.COLOR -> "Color(${ArgbColor.parse(value)?.packed?.let { "0x%08X".format(it) } ?: value})"
                else -> value
            }
        }
    }

    private fun insertProp(
        node: IrNode,
        propName: String,
        newValue: String,
        source: String,
        language: SourceLanguage,
        nodeSpan: SourceSpan,
        kind: PropKind,
    ): WriteResult {
        return when (language) {
            SourceLanguage.XML -> {
                val tagEnd = findXmlTagNameEnd(source, nodeSpan.startOffset)
                    ?: return WriteResult.Invalid("cannot find XML tag for node '${node.id}'")
                val attribute = " android:$propName=\"$newValue\""
                WriteResult.Edit(
                    SourceEdit(nodeSpan.file, tagEnd, tagEnd, attribute, "insert $propName"),
                )
            }
            SourceLanguage.KOTLIN -> {
                val paren = source.indexOf('(', nodeSpan.startOffset)
                if (paren < 0 || paren > nodeSpan.endOffset) {
                    return WriteResult.Invalid("cannot find call parentheses for node '${node.id}'")
                }
                val formatted = formatValue(newValue, language, kind, source, nodeSpan)
                val insertion = "$propName = $formatted, "
                WriteResult.Edit(
                    SourceEdit(nodeSpan.file, paren + 1, paren + 1, insertion, "insert $propName"),
                )
            }
        }
    }

    private fun findXmlTagNameEnd(source: String, startOffset: Int): Int? {
        val tagStart = source.indexOf('<', startOffset)
        if (tagStart < 0) return null
        var index = tagStart + 1
        while (index < source.length &&
            (source[index].isLetterOrDigit() || source[index] in "._:")
        ) {
            index++
        }
        return if (index > tagStart + 1) index else null
    }

    private fun escapeKotlin(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
}

/** Undo/redo stack over source edits applied to one document. */
public class EditHistory(initialSource: String) {
    public var source: String = initialSource
        private set

    private val undoStack = mutableListOf<SourceEdit>()
    private val redoStack = mutableListOf<SourceEdit>()

    public val canUndo: Boolean get() = undoStack.isNotEmpty()
    public val canRedo: Boolean get() = redoStack.isNotEmpty()

    public fun apply(edit: SourceEdit) {
        val inverse = edit.inverse(source)
        source = edit.applyTo(source)
        undoStack += inverse
        redoStack.clear()
    }

    public fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        val inverse = undoStack.removeAt(undoStack.size - 1)
        val redo = inverse.inverse(source)
        source = inverse.applyTo(source)
        redoStack += redo
        return true
    }

    public fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        val edit = redoStack.removeAt(redoStack.size - 1)
        val inverse = edit.inverse(source)
        source = edit.applyTo(source)
        undoStack += inverse
        return true
    }
}
