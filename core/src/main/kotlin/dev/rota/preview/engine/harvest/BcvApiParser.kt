package dev.rota.preview.engine.harvest

/**
 * Parser for binary-compatibility-validator `.api` dumps, the format
 * AndroidX commits next to each library:
 *
 * ```
 * public final class androidx/compose/material3/ButtonKt {
 *     public static final fun Button (Landroidx/compose/ui/Modifier;
 *         Lkotlin/jvm/functions/Function0;Landroidx/compose/runtime/Composer;II)V
 *     public static final field $stable I
 * }
 * ```
 *
 * Class headers carry modifiers and an optional `: super, interfaces` list;
 * member lines are `fun name (descriptor)Ret`, `field name Type`, or a
 * constructor `<init>`. Anything unrecognized becomes a diagnostic with its
 * line number instead of aborting the harvest: a new BCV version adding a
 * line kind must degrade to "some entries missing, loudly", never to a crash
 * or a silently smaller denominator.
 */
public object BcvApiParser {
    private val modifierWords: Set<String> = setOf(
        "public", "private", "protected", "internal", "final", "abstract",
        "open", "static", "sealed", "data", "inner", "value", "enum",
        "annotation", "suspend", "inline", "operator", "infix", "tailrec",
        "external", "const", "lateinit", "override", "synthetic", "bridge",
    )

    public fun parse(source: String, sourceName: String = "api"): ApiDocument {
        val diagnostics = mutableListOf<HarvestDiagnostic>()
        val classes = mutableListOf<ApiClass>()
        var current: ClassBuilder? = null
        source.lineSequence().forEachIndexed { index, rawLine ->
            val line = rawLine.trim()
            val lineNumber = index + 1
            when {
                line.isEmpty() || line.startsWith("//") -> Unit
                line == "}" -> {
                    current?.let { classes += it.build() }
                    current = null
                }
                line.endsWith("{") -> {
                    current?.let { classes += it.build() }
                    current = parseClassHeader(line, sourceName, lineNumber, diagnostics)
                }
                current != null -> parseMember(line, current, sourceName, lineNumber, diagnostics)
                else -> diagnostics += HarvestDiagnostic(
                    sourceName,
                    lineNumber,
                    "member line outside any class block: '$line'",
                )
            }
        }
        current?.let { classes += it.build() }
        return ApiDocument(classes, ApiDialect.BINARY_COMPATIBILITY, diagnostics)
    }

    private class ClassBuilder(
        val name: String,
        val modifiers: Set<String>,
        val superTypes: List<String>,
    ) {
        val functions: MutableList<ApiFunction> = mutableListOf()
        val properties: MutableList<ApiProperty> = mutableListOf()

        fun build(): ApiClass = ApiClass(name, modifiers, superTypes, functions.toList(), properties.toList())
    }

    private fun parseClassHeader(
        line: String,
        sourceName: String,
        lineNumber: Int,
        diagnostics: MutableList<HarvestDiagnostic>,
    ): ClassBuilder? {
        val body = line.removeSuffix("{").trim()
        val (head, supers) = splitSupertypes(body)
        val tokens = head.split(WHITESPACE).filter { it.isNotEmpty() }
        val kindIndex = tokens.indexOfFirst { it == "class" || it == "interface" }
        if (kindIndex < 0 || kindIndex == tokens.lastIndex) {
            diagnostics += HarvestDiagnostic(sourceName, lineNumber, "unrecognized class header: '$line'")
            return null
        }
        val modifiers = tokens.take(kindIndex).filter { it in modifierWords }.toSet() +
            if (tokens[kindIndex] == "interface") setOf("interface") else emptySet()
        val name = tokens[kindIndex + 1].replace('/', '.')
        return ClassBuilder(name, modifiers, supers)
    }

    private fun splitSupertypes(body: String): Pair<String, List<String>> {
        val colon = body.indexOf(" : ")
        if (colon < 0) return body to emptyList()
        val supers = body.substring(colon + 3).split(',')
            .map { it.trim().replace('/', '.') }
            .filter { it.isNotEmpty() }
        return body.substring(0, colon) to supers
    }

    private fun parseMember(
        line: String,
        owner: ClassBuilder,
        sourceName: String,
        lineNumber: Int,
        diagnostics: MutableList<HarvestDiagnostic>,
    ) {
        val tokens = line.split(WHITESPACE).filter { it.isNotEmpty() }
        val kindIndex = tokens.indexOfFirst { it == "fun" || it == "field" }
        if (kindIndex < 0 || kindIndex + 1 >= tokens.size) {
            diagnostics += HarvestDiagnostic(sourceName, lineNumber, "unrecognized member line: '$line'")
            return
        }
        val modifiers = tokens.take(kindIndex).filter { it in modifierWords }.toSet()
        val name = tokens[kindIndex + 1]
        val rest = tokens.drop(kindIndex + 2).joinToString(" ")
        when (tokens[kindIndex]) {
            "fun" -> parseFunction(name, rest, modifiers, owner, sourceName, lineNumber, diagnostics)
            else -> parseField(name, rest, modifiers, owner, sourceName, lineNumber, diagnostics)
        }
    }

    private fun parseFunction(
        name: String,
        descriptorText: String,
        modifiers: Set<String>,
        owner: ClassBuilder,
        sourceName: String,
        lineNumber: Int,
        diagnostics: MutableList<HarvestDiagnostic>,
    ) {
        val descriptor = JvmDescriptorParser.parseMethod(descriptorText.replace(" ", ""))
        if (descriptor == null) {
            diagnostics += HarvestDiagnostic(
                sourceName,
                lineNumber,
                "malformed method descriptor for '$name': '$descriptorText'",
            )
            return
        }
        owner.functions += ApiFunction(
            ownerClass = owner.name,
            name = name,
            parameters = descriptor.parameters.mapIndexed { index, type ->
                ApiParameter(name = null, typeName = type.displayName, index = index)
            },
            returnType = descriptor.returnType.displayName,
            modifiers = modifiers,
            isConstructor = name == "<init>",
        )
    }

    private fun parseField(
        name: String,
        typeText: String,
        modifiers: Set<String>,
        owner: ClassBuilder,
        sourceName: String,
        lineNumber: Int,
        diagnostics: MutableList<HarvestDiagnostic>,
    ) {
        val parsed = JvmDescriptorParser.parseType(typeText.replace(" ", ""))
        if (parsed == null) {
            diagnostics += HarvestDiagnostic(
                sourceName,
                lineNumber,
                "malformed field type for '$name': '$typeText'",
            )
            return
        }
        owner.properties += ApiProperty(owner.name, name, parsed.first.displayName, modifiers)
    }

    private val WHITESPACE: Regex = Regex("\\s+")
}
