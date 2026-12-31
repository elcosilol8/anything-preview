package dev.rotalexdev.anything.preview.engine.harvest

/**
 * Parser for Kotlin-signature API dumps (the readable dialect):
 *
 * ```
 * package androidx.compose.material3
 *
 * @Composable
 * public fun Button(
 *     onClick: () -> Unit,
 *     modifier: Modifier = Modifier,
 *     enabled: Boolean = true,
 *     content: @Composable () -> Unit,
 * )
 *
 * public val LocalContentColor: ProvidableCompositionLocal<Color>
 * ```
 *
 * Multi-line signatures are joined by parenthesis balance, parameters are
 * split on top-level commas only (generics, function types and defaults with
 * commas inside brackets do not split), and defaults are recorded because a
 * parameter with a default is a different coverage obligation than a required
 * one: the interpreter must supply the default correctly.
 */
public object KotlinSignatureParser {
    public fun parse(source: String, sourceName: String = "api"): ApiDocument {
        val diagnostics = mutableListOf<HarvestDiagnostic>()
        val state = State(sourceName, diagnostics)
        val logicalLines = joinLogicalLines(source)
        for ((lineNumber, line) in logicalLines) {
            state.consume(lineNumber, line)
        }
        return ApiDocument(state.buildClasses(), ApiDialect.KOTLIN_SIGNATURE, diagnostics)
    }

    /** Joins physical lines while parentheses/brackets are unbalanced. */
    internal fun joinLogicalLines(source: String): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        val buffer = StringBuilder()
        var startLine = 1
        var depth = 0
        source.lineSequence().forEachIndexed { index, raw ->
            val line = if (raw.trim().startsWith("//")) "" else raw.trim()
            if (buffer.isEmpty() && line.isEmpty()) return@forEachIndexed
            if (buffer.isEmpty()) startLine = index + 1
            if (buffer.isNotEmpty()) buffer.append(' ')
            buffer.append(line)
            depth += line.count { it == '(' || it == '[' } - line.count { it == ')' || it == ']' }
            if (depth <= 0) {
                result += startLine to buffer.toString()
                buffer.clear()
                depth = 0
            }
        }
        if (buffer.isNotEmpty()) result += startLine to buffer.toString()
        return result
    }

    /** Splits on commas that are not nested in `<>`, `()`, `[]` or `{}`. */
    internal fun splitTopLevel(text: String): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = 0
        for (index in text.indices) {
            when (text[index]) {
                '<', '(', '[', '{' -> depth++
                // '>' of a function type arrow '->' is not a generic close.
                '>' -> if (text.getOrNull(index - 1) != '-') depth--
                ')', ']', '}' -> depth--
                ',' -> if (depth == 0) {
                    parts += text.substring(start, index)
                    start = index + 1
                }
            }
        }
        parts += text.substring(start)
        return parts.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private class State(private val sourceName: String, private val diagnostics: MutableList<HarvestDiagnostic>) {
        private var packageName: String = ""
        private var currentClass: String? = null
        private var pendingAnnotations: MutableList<String> = mutableListOf()
        private val functionsByOwner: MutableMap<String, MutableList<ApiFunction>> = LinkedHashMap()
        private val propertiesByOwner: MutableMap<String, MutableList<ApiProperty>> = LinkedHashMap()
        private val classModifiers: MutableMap<String, Set<String>> = LinkedHashMap()

        fun buildClasses(): List<ApiClass> {
            val owners = (functionsByOwner.keys + propertiesByOwner.keys + classModifiers.keys).distinct()
            return owners.map { owner ->
                ApiClass(
                    name = owner,
                    modifiers = classModifiers[owner] ?: emptySet(),
                    functions = functionsByOwner[owner]?.toList() ?: emptyList(),
                    properties = propertiesByOwner[owner]?.toList() ?: emptyList(),
                )
            }
        }

        fun consume(lineNumber: Int, line: String) {
            when {
                line.startsWith("package ") -> packageName = line.removePrefix("package ").trim()
                line.startsWith("@") -> pendingAnnotations += line.removePrefix("@")
                    .substringBefore('(').substringBefore(' ').trim()
                line == "}" -> currentClass = null
                isClassHeader(line) -> openClass(line)
                line.contains(" fun ") || line.startsWith("fun ") -> parseFunction(lineNumber, line)
                isProperty(line) -> parseProperty(line)
                line.isBlank() -> Unit
                else -> diagnostics += HarvestDiagnostic(
                    sourceName,
                    lineNumber,
                    "unrecognized signature line: '$line'",
                )
            }
        }

        private fun isClassHeader(line: String): Boolean =
            (line.contains(" class ") || line.contains(" interface ") || line.contains(" object ")) &&
                line.endsWith("{")

        private fun openClass(line: String) {
            val tokens = line.removeSuffix("{").trim().split(WHITESPACE)
            val kindIndex = tokens.indexOfFirst { it == "class" || it == "interface" || it == "object" }
            val simple = tokens.getOrNull(kindIndex + 1)?.substringBefore('<') ?: return
            currentClass = if (packageName.isEmpty()) simple else "$packageName.$simple"
            classModifiers[currentClass!!] = tokens.take(kindIndex).toSet()
            pendingAnnotations.clear()
        }

        private fun owner(): String = currentClass
            ?: if (packageName.isEmpty()) "<top-level>" else "$packageName.<top-level>"

        private fun parseFunction(lineNumber: Int, line: String) {
            val funIndex = line.indexOf("fun ")
            val afterFun = line.substring(funIndex + 4).trim()
            val paren = afterFun.indexOf('(')
            if (paren < 0) {
                diagnostics += HarvestDiagnostic(sourceName, lineNumber, "function without parameters: '$line'")
                return
            }
            val rawName = afterFun.substring(0, paren).trim()
            // Extension receiver: `Modifier.padding(...)` -> owner hint + name.
            val name = rawName.substringAfterLast('.').substringBefore('<')
            val receiver = rawName.substringBeforeLast('.', "")
            val close = matchingParen(afterFun, paren)
            if (close < 0) {
                diagnostics += HarvestDiagnostic(sourceName, lineNumber, "unbalanced parentheses: '$line'")
                return
            }
            val paramsText = afterFun.substring(paren + 1, close)
            val tail = afterFun.substring(close + 1).trim()
            val returnType = if (tail.startsWith(":")) tail.removePrefix(":").trim() else "Unit"
            val parameters = splitTopLevel(paramsText).mapIndexed { index, raw ->
                parseParameter(raw, index)
            }
            val ownerName = if (receiver.isNotEmpty() && currentClass == null) {
                if (packageName.isEmpty()) receiver else "$packageName.$receiver"
            } else {
                owner()
            }
            functionsByOwner.getOrPut(ownerName) { mutableListOf() } += ApiFunction(
                ownerClass = ownerName,
                name = name,
                parameters = parameters,
                returnType = returnType.ifEmpty { "Unit" },
                modifiers = line.substring(0, funIndex).split(WHITESPACE)
                    .filter { it.isNotEmpty() }.toSet(),
                annotations = pendingAnnotations.toList(),
            )
            pendingAnnotations.clear()
        }

        private fun parseParameter(raw: String, index: Int): ApiParameter {
            val withoutAnnotations = raw.replace(ANNOTATION, "").trim()
            val defaultSplit = topLevelEquals(withoutAnnotations)
            val declaration = if (defaultSplit >= 0) {
                withoutAnnotations.substring(0, defaultSplit).trim()
            } else {
                withoutAnnotations
            }
            val colon = declaration.indexOf(':')
            val name = if (colon > 0) declaration.substring(0, colon).trim() else null
            var type = if (colon > 0) declaration.substring(colon + 1).trim() else declaration
            val isVararg = type.startsWith("vararg ") || declaration.startsWith("vararg ")
            type = type.removePrefix("vararg ").removePrefix("noinline ").removePrefix("crossinline ")
            return ApiParameter(
                name = name?.removePrefix("vararg ")?.takeIf { it.isNotEmpty() },
                typeName = type,
                hasDefault = defaultSplit >= 0,
                isVararg = isVararg,
                index = index,
            )
        }

        private fun isProperty(line: String): Boolean = (
            line.contains(" val ") ||
                line.contains(" var ") ||
                line.startsWith("val ") ||
                line.startsWith("var ")
            ) &&
            line.contains(':')

        private fun parseProperty(line: String) {
            val keyword = if (line.contains(" val ") || line.startsWith("val ")) "val " else "var "
            val after = line.substring(line.indexOf(keyword) + keyword.length)
            val colon = after.indexOf(':')
            if (colon <= 0) return
            val name = after.substring(0, colon).trim().substringAfterLast('.')
            val type = after.substring(colon + 1).substringBefore('=').trim()
            propertiesByOwner.getOrPut(owner()) { mutableListOf() } += ApiProperty(
                ownerClass = owner(),
                name = name,
                typeName = type,
                modifiers = line.substring(0, line.indexOf(keyword)).split(WHITESPACE)
                    .filter { it.isNotEmpty() }.toSet(),
            )
            pendingAnnotations.clear()
        }

        private fun matchingParen(text: String, open: Int): Int {
            var depth = 0
            for (index in open until text.length) {
                when (text[index]) {
                    '(' -> depth++
                    ')' -> {
                        depth--
                        if (depth == 0) return index
                    }
                }
            }
            return -1
        }

        private fun topLevelEquals(text: String): Int {
            var depth = 0
            for (index in text.indices) {
                when (text[index]) {
                    '<', '(', '[', '{' -> depth++
                    '>' -> if (text.getOrNull(index - 1) != '-') depth--
                    ')', ']', '}' -> depth--
                    '=' -> if (depth == 0) {
                        val prev = text.getOrNull(index - 1)
                        val next = text.getOrNull(index + 1)
                        if (prev != '=' && prev != '!' && prev != '<' && prev != '>' && next != '=') {
                            return index
                        }
                    }
                }
            }
            return -1
        }

        private companion object {
            val WHITESPACE: Regex = Regex("\\s+")
            val ANNOTATION: Regex = Regex("@[A-Za-z0-9_.]+(\\([^)]*\\))?\\s*")
        }
    }
}

/** Dialect detection + single entry point for `.api` harvesting. */
public object ApiFileParser {
    public fun detect(source: String): ApiDialect {
        val looksBcv = source.lineSequence().any { line ->
            val trimmed = line.trim()
            (trimmed.contains(" fun ") || trimmed.startsWith("fun ")) &&
                trimmed.contains('(') &&
                JvmDescriptorParser.isDescriptor(
                    trimmed.substring(trimmed.indexOf('(')).replace(" ", ""),
                )
        }
        return if (looksBcv) ApiDialect.BINARY_COMPATIBILITY else ApiDialect.KOTLIN_SIGNATURE
    }

    public fun parse(source: String, sourceName: String = "api"): ApiDocument = when (detect(source)) {
        ApiDialect.BINARY_COMPATIBILITY -> BcvApiParser.parse(source, sourceName)
        ApiDialect.KOTLIN_SIGNATURE -> KotlinSignatureParser.parse(source, sourceName)
    }
}
