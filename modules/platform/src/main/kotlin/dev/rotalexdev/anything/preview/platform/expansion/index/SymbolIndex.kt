package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Symbol index: declarations, signatures, containers, subtypes.
 */

/** Kind of a declared symbol. */
public enum class SymbolKind(
    public val label: String,
    public val keyword: String,
    public val canContain: Boolean,
    public val canBeOverridden: Boolean,
) {
    CLASS("Class", "class", true, false),
    INTERFACE("Interface", "interface", true, false),
    OBJECT("Object", "object", true, false),
    ENUM_CLASS("Enum class", "enum class", true, false),
    ANNOTATION_CLASS("Annotation class", "annotation class", true, false),
    VALUE_CLASS("Value class", "value class", true, false),
    DATA_CLASS("Data class", "data class", true, false),
    SEALED_CLASS("Sealed class", "sealed class", true, false),
    SEALED_INTERFACE("Sealed interface", "sealed interface", true, false),
    FUNCTION("Function", "fun", false, true),
    COMPOSABLE("Composable", "@Composable fun", false, false),
    CONSTRUCTOR("Constructor", "constructor", false, false),
    PROPERTY("Property", "val", false, true),
    VARIABLE("Variable", "var", false, true),
    TYPEALIAS("Type alias", "typealias", false, false),
    PARAMETER("Parameter", "", false, false),
    ENUM_ENTRY("Enum entry", "", false, false),
    COMPANION("Companion object", "companion object", true, false),
    EXTENSION_FUNCTION("Extension function", "fun", false, false),
    EXTENSION_PROPERTY("Extension property", "val", false, false),
    PACKAGE("Package", "package", true, false),
    MODULE("Module", "module", true, false),
    ;

    /** Stable wire name of this kind. */
    public val wireName: String get() = name.lowercase().replace('_', '-')

    /** True for type-like kinds. */
    public val isType: Boolean
        get() = this in setOf(
            CLASS, INTERFACE, OBJECT, ENUM_CLASS, ANNOTATION_CLASS,
            VALUE_CLASS, DATA_CLASS, SEALED_CLASS, SEALED_INTERFACE, TYPEALIAS,
        )

    /** Companion lookups. */
    public companion object {
        /** Kind by wire name, or null. */
        public fun byWireName(wireName: String): SymbolKind? = entries.firstOrNull { kind -> kind.wireName == wireName }
    }
}

/** Visibility of a declaration. */
public enum class SymbolVisibility(public val label: String, public val rank: Int) {
    PRIVATE("private", 0),
    PROTECTED("protected", 1),
    INTERNAL("internal", 2),
    PUBLIC("public", 3),
    ;

    /** True when this visibility is at least as open as [other]. */
    public fun isAtLeast(other: SymbolVisibility): Boolean = rank >= other.rank

    /** Companion parsing. */
    public companion object {
        /** Parse a modifier word; defaults to public like Kotlin. */
        public fun parse(word: String?): SymbolVisibility = when (word?.lowercase()) {
            "private" -> PRIVATE
            "protected" -> PROTECTED
            "internal" -> INTERNAL
            else -> PUBLIC
        }
    }
}

/** Modality of a declaration. */
public enum class SymbolModality(public val label: String) {
    FINAL("final"),
    OPEN("open"),
    ABSTRACT("abstract"),
    SEALED("sealed"),
    ;

    /** Companion parsing. */
    public companion object {
        /** Parse a modifier word; defaults to final like Kotlin. */
        public fun parse(word: String?): SymbolModality = when (word?.lowercase()) {
            "open" -> OPEN
            "abstract" -> ABSTRACT
            "sealed" -> SEALED
            else -> FINAL
        }
    }
}

/** One parameter of a function or constructor signature. */
public data class SymbolParameter(
    public val name: String,
    public val type: String,
    public val hasDefault: Boolean = false,
    public val isVararg: Boolean = false,
    public val isVal: Boolean = false,
    public val isVar: Boolean = false,
) {
    init {
        require(name.isNotBlank()) { "SymbolParameter.name must not be blank" }
        require(type.isNotBlank()) { "SymbolParameter.type must not be blank" }
    }

    /** Rendered parameter, for example `val count: Int = 0`. */
    public fun render(): String = buildString {
        if (isVararg) append("vararg ")
        if (isVal) append("val ")
        if (isVar) append("var ")
        append(name)
        append(": ")
        append(type)
        if (hasDefault) append(" = …")
    }
}

/** Parsed function signature: receiver, parameters, return type. */
public data class SymbolSignature(
    public val receiverType: String? = null,
    public val parameters: List<SymbolParameter> = emptyList(),
    public val returnType: String = "Unit",
    public val typeParameters: List<String> = emptyList(),
    public val isSuspend: Boolean = false,
    public val isInline: Boolean = false,
    public val isOperator: Boolean = false,
    public val isInfix: Boolean = false,
) {
    /** Number of parameters without defaults (minimum arity). */
    public val requiredArity: Int get() = parameters.count { parameter -> !parameter.hasDefault && !parameter.isVararg }

    /** Maximum arity, or null when a vararg makes it unbounded. */
    public val maxArity: Int? get() = if (parameters.any { parameter -> parameter.isVararg }) null else parameters.size

    /** True when a call with [argumentCount] positional arguments can bind. */
    public fun acceptsArity(argumentCount: Int): Boolean {
        if (argumentCount < requiredArity) return false
        val max = maxArity ?: return true
        return argumentCount <= max
    }

    /** Rendered signature without the function name. */
    public fun render(): String = buildString {
        if (isSuspend) append("suspend ")
        if (isInline) append("inline ")
        if (isOperator) append("operator ")
        if (isInfix) append("infix ")
        if (typeParameters.isNotEmpty()) {
            append(typeParameters.joinToString(prefix = "<", postfix = "> "))
        }
        if (receiverType != null) {
            append(receiverType)
            append('.')
        }
        append(parameters.joinToString(prefix = "(", postfix = ")") { parameter -> parameter.render() })
        append(": ")
        append(returnType)
    }

    /** Companion parser for the subset extractors produce. */
    public companion object {
        /**
         * Parse `(name: Type = default, vararg xs: Int): Return` style
         * text. Splitting respects nested `<>`, `()`, and `[]` so
         * generic and function types stay intact.
         */
        public fun parse(text: String): SymbolSignature {
            val trimmed = text.trim()
            val open = trimmed.indexOf('(')
            if (open < 0) return SymbolSignature(returnType = trimmed.ifEmpty { "Unit" })
            val close = matchingParen(trimmed, open)
            val inside = if (close > open) trimmed.substring(open + 1, close) else ""
            val tail = if (close >= 0 && close + 1 < trimmed.length) trimmed.substring(close + 1).trim() else ""
            val returnType = tail.removePrefix(":").trim().ifEmpty { "Unit" }
            val parameters = splitTopLevel(inside)
                .filter { part -> part.isNotBlank() }
                .map { part -> parseParameter(part.trim()) }
            return SymbolSignature(parameters = parameters, returnType = returnType)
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

        private fun splitTopLevel(text: String): List<String> {
            val parts = mutableListOf<String>()
            var depth = 0
            var start = 0
            for (index in text.indices) {
                when (text[index]) {
                    '(', '<', '[' -> depth++
                    ')', '>', ']' -> depth--
                    ',' -> if (depth == 0) {
                        parts += text.substring(start, index)
                        start = index + 1
                    }
                }
            }
            if (start < text.length) parts += text.substring(start)
            return parts
        }

        private fun parseParameter(part: String): SymbolParameter {
            var rest = part
            val isVararg = rest.startsWith("vararg ")
            if (isVararg) rest = rest.removePrefix("vararg ").trim()
            val isVal = rest.startsWith("val ")
            if (isVal) rest = rest.removePrefix("val ").trim()
            val isVar = rest.startsWith("var ")
            if (isVar) rest = rest.removePrefix("var ").trim()
            val colon = rest.indexOf(':')
            if (colon <
                0
            ) {
                return SymbolParameter(name = rest, type = "Any", isVararg = isVararg, isVal = isVal, isVar = isVar)
            }
            val name = rest.substring(0, colon).trim()
            var type = rest.substring(colon + 1).trim()
            val hasDefault = topLevelEquals(type)
            if (hasDefault) type = type.substring(0, type.indexOf('=')).trim()
            return SymbolParameter(
                name = name,
                type = type.ifEmpty { "Any" },
                hasDefault = hasDefault,
                isVararg = isVararg,
                isVal = isVal,
                isVar = isVar,
            )
        }

        private fun topLevelEquals(type: String): Boolean {
            var depth = 0
            for (index in type.indices) {
                when (type[index]) {
                    '(', '<', '[' -> depth++
                    ')', '>', ']' -> depth--
                    '=' -> if (depth == 0) return true
                }
            }
            return false
        }
    }
}

/**
 * One declared symbol. [qualifiedName] is the lookup key;
 * [containerQualifiedName] links members to their enclosing type or
 * package so outline and breadcrumb queries are simple walks.
 */
public data class SymbolRecord(
    public val qualifiedName: String,
    public val simpleName: String,
    public val kind: SymbolKind,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val visibility: SymbolVisibility = SymbolVisibility.PUBLIC,
    public val modality: SymbolModality = SymbolModality.FINAL,
    public val containerQualifiedName: String? = null,
    public val packageName: String = "",
    public val signature: SymbolSignature? = null,
    public val declaredType: String? = null,
    public val supertypes: List<String> = emptyList(),
    public val annotations: List<String> = emptyList(),
    public val modifiers: Set<String> = emptySet(),
    public val documentation: String = "",
    public val version: Long = 0,
) {
    init {
        require(qualifiedName.isNotBlank()) { "qualifiedName must not be blank" }
        require(simpleName.isNotBlank()) { "simpleName must not be blank" }
        require(version >= 0) { "version must be >= 0" }
    }

    /** True when this symbol is a composable function. */
    public val isComposable: Boolean
        get() = kind == SymbolKind.COMPOSABLE || "Composable" in annotations

    /** True when this symbol can contain members. */
    public val canContain: Boolean get() = kind.canContain

    /** Package part of the qualified name, or empty. */
    public val inferredPackage: String
        get() = if (packageName.isNotEmpty()) {
            packageName
        } else {
            qualifiedName.substringBeforeLast('.', "")
        }

    /** Display name with signature for functions. */
    public fun display(): String = when {
        signature != null -> "$simpleName${signature.render()}"
        declaredType != null -> "$simpleName: $declaredType"
        else -> simpleName
    }

    /** Convert to a generic index entry for cross-domain queries. */
    public fun toEntry(): IndexEntryRecord = IndexEntryRecord(
        id = IndexEntryId.of(IndexDomain.SYMBOL, documentId, qualifiedName, span?.start ?: 0),
        domain = IndexDomain.SYMBOL,
        key = qualifiedName,
        name = simpleName,
        documentId = documentId,
        span = span,
        kind = kind.wireName,
        tags = buildSet {
            add(kind.wireName)
            if (isComposable) add("composable")
            if (visibility == SymbolVisibility.PUBLIC) add("public-api")
            addAll(annotations.map { annotation -> "annotation:$annotation" })
        },
        attributes = buildMap {
            put("visibility", visibility.name.lowercase())
            put("modality", modality.name.lowercase())
            containerQualifiedName?.let { container -> put("container", container) }
            declaredType?.let { type -> put("type", type) }
            if (supertypes.isNotEmpty()) put("supertypes", supertypes.joinToString(","))
            if (documentation.isNotEmpty()) put("documentation", documentation)
        },
        version = version,
    )
}

/**
 * Symbol index: declarations by qualified name, simple name, container,
 * and document. Replacing a document's symbols is atomic per document.
 */
public class SymbolIndex {
    private val byQualified = mutableMapOf<String, MutableList<SymbolRecord>>()
    private val byDocument = mutableMapOf<IndexDocumentId, List<SymbolRecord>>()

    /** Total symbols. */
    public val size: Int get() = byDocument.values.sumOf { symbols -> symbols.size }

    /** Replace all symbols of [documentId] with [symbols]. */
    public fun replaceDocument(documentId: IndexDocumentId, symbols: List<SymbolRecord>) {
        for (symbol in symbols) {
            require(symbol.documentId == documentId) { "symbol ${symbol.qualifiedName} is not in $documentId" }
        }
        removeDocument(documentId)
        byDocument[documentId] = symbols.toList()
        for (symbol in symbols) {
            byQualified.getOrPut(symbol.qualifiedName) { mutableListOf() } += symbol
        }
    }

    /** Remove all symbols of [documentId]. */
    public fun removeDocument(documentId: IndexDocumentId) {
        val removed = byDocument.remove(documentId) ?: return
        for (symbol in removed) {
            val list = byQualified[symbol.qualifiedName] ?: continue
            list.remove(symbol)
            if (list.isEmpty()) byQualified.remove(symbol.qualifiedName)
        }
    }

    /** Clear the whole index. */
    public fun clear() {
        byQualified.clear()
        byDocument.clear()
    }

    /** Symbols with exactly this qualified name (overloads included). */
    public fun byQualifiedName(qualifiedName: String): List<SymbolRecord> = (byQualified[qualifiedName] ?: emptyList())
        .sortedWith(compareBy({ symbol -> symbol.documentId.value }, { symbol -> symbol.span?.start ?: -1 }))

    /** First symbol with this qualified name, or null. */
    public fun find(qualifiedName: String): SymbolRecord? = byQualifiedName(qualifiedName).firstOrNull()

    /** Symbols whose simple name equals [simpleName]. */
    public fun bySimpleName(simpleName: String): List<SymbolRecord> =
        all().filter { symbol -> symbol.simpleName == simpleName }

    /** Symbols whose simple name starts with [prefix], for completion. */
    public fun bySimpleNamePrefix(prefix: String, limit: Int = 100): List<SymbolRecord> {
        require(limit > 0) { "limit must be > 0" }
        return all()
            .filter { symbol -> symbol.simpleName.startsWith(prefix, ignoreCase = true) }
            .sortedWith(compareBy({ symbol -> symbol.simpleName.lowercase() }, { symbol -> symbol.qualifiedName }))
            .take(limit)
    }

    /** Direct members of [containerQualifiedName]. */
    public fun membersOf(containerQualifiedName: String): List<SymbolRecord> =
        all().filter { symbol -> symbol.containerQualifiedName == containerQualifiedName }
            .sortedWith(compareBy({ symbol -> symbol.kind.ordinal }, { symbol -> symbol.simpleName }))

    /** Symbols declared in [documentId], in source order. */
    public fun inDocument(documentId: IndexDocumentId): List<SymbolRecord> = (byDocument[documentId] ?: emptyList())
        .sortedBy { symbol -> symbol.span?.start ?: Int.MAX_VALUE }

    /** Symbols of one kind. */
    public fun ofKind(kind: SymbolKind): List<SymbolRecord> = all().filter { symbol -> symbol.kind == kind }

    /** All composable functions, sorted by qualified name. */
    public fun composables(): List<SymbolRecord> = all().filter { symbol -> symbol.isComposable }
        .sortedBy { symbol -> symbol.qualifiedName }

    /** Public API surface: public symbols not inside a private container. */
    public fun publicApi(): List<SymbolRecord> {
        val privateContainers = all()
            .filter { symbol -> symbol.visibility == SymbolVisibility.PRIVATE }
            .map { symbol -> symbol.qualifiedName }
            .toSet()
        return all().filter { symbol ->
            symbol.visibility == SymbolVisibility.PUBLIC &&
                symbol.containerQualifiedName !in privateContainers
        }
    }

    /** Ancestor chain via containers, outermost first, excluding self. */
    public fun breadcrumbs(qualifiedName: String): List<SymbolRecord> {
        val chain = mutableListOf<SymbolRecord>()
        var current = find(qualifiedName)?.containerQualifiedName
        val seen = mutableSetOf<String>()
        while (current != null && seen.add(current)) {
            val parent = find(current) ?: break
            chain += parent
            current = parent.containerQualifiedName
        }
        return chain.reversed()
    }

    /** Direct subtypes: symbols listing [qualifiedName] as a supertype. */
    public fun directSubtypes(qualifiedName: String): List<SymbolRecord> =
        all().filter { symbol -> qualifiedName in symbol.supertypes }
            .sortedBy { symbol -> symbol.qualifiedName }

    /** All transitive subtypes, breadth-first, cycle-safe. */
    public fun allSubtypes(qualifiedName: String): List<SymbolRecord> {
        val result = mutableListOf<SymbolRecord>()
        val seen = mutableSetOf(qualifiedName)
        val queue = ArrayDeque<String>()
        queue.add(qualifiedName)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (subtype in directSubtypes(current)) {
                if (seen.add(subtype.qualifiedName)) {
                    result += subtype
                    queue.add(subtype.qualifiedName)
                }
            }
        }
        return result
    }

    /** Every symbol, sorted by qualified name. */
    public fun all(): List<SymbolRecord> = byDocument.values.flatten()
        .sortedWith(compareBy({ symbol -> symbol.qualifiedName }, { symbol -> symbol.span?.start ?: -1 }))

    /** Convert every symbol to a generic entry. */
    public fun toEntries(): List<IndexEntryRecord> = all().map { symbol -> symbol.toEntry() }

    /** Counts per kind, for diagnostics. */
    public fun countsByKind(): Map<SymbolKind, Int> = all().groupingBy { symbol -> symbol.kind }.eachCount()
}

/** Well-known annotations recognised by extractors (chunk A, 32 entries). */
public object AnnotationChunkA {
    /** Entries in chunk A. */
    public val entries: List<AnnotationDescriptor> = listOf(
        AnnotationDescriptor(
            name = "Composable",
            packageName = "androidx.compose.runtime",
            description = "Marks a composable function",
            target = "function",
            qualifiedName = "androidx.compose.runtime.Composable",
        ),
        AnnotationDescriptor(
            name = "Preview",
            packageName = "androidx.compose.ui.tooling.preview",
            description = "Marks a preview composable",
            target = "function",
            qualifiedName = "androidx.compose.ui.tooling.preview.Preview",
        ),
        AnnotationDescriptor(
            name = "Stable",
            packageName = "androidx.compose.runtime",
            description = "Type is stable for composition",
            target = "class",
            qualifiedName = "androidx.compose.runtime.Stable",
        ),
        AnnotationDescriptor(
            name = "Immutable",
            packageName = "androidx.compose.runtime",
            description = "Type is immutable for composition",
            target = "class",
            qualifiedName = "androidx.compose.runtime.Immutable",
        ),
        AnnotationDescriptor(
            name = "Deprecated",
            packageName = "kotlin",
            description = "Marks an API as deprecated",
            target = "any",
            qualifiedName = "kotlin.Deprecated",
        ),
        AnnotationDescriptor(
            name = "Suppress",
            packageName = "kotlin",
            description = "Suppresses compiler warnings",
            target = "any",
            qualifiedName = "kotlin.Suppress",
        ),
        AnnotationDescriptor(
            name = "OptIn",
            packageName = "kotlin",
            description = "Opts in to an experimental API",
            target = "any",
            qualifiedName = "kotlin.OptIn",
        ),
        AnnotationDescriptor(
            name = "ExperimentalStdlibApi",
            packageName = "kotlin",
            description = "Experimental standard library API",
            target = "class",
            qualifiedName = "kotlin.ExperimentalStdlibApi",
        ),
        AnnotationDescriptor(
            name = "JvmStatic",
            packageName = "kotlin.jvm",
            description = "Generates a static method",
            target = "function",
            qualifiedName = "kotlin.jvm.JvmStatic",
        ),
        AnnotationDescriptor(
            name = "JvmField",
            packageName = "kotlin.jvm",
            description = "Exposes a property as a field",
            target = "property",
            qualifiedName = "kotlin.jvm.JvmField",
        ),
        AnnotationDescriptor(
            name = "JvmOverloads",
            packageName = "kotlin.jvm",
            description = "Generates overloads for defaults",
            target = "function",
            qualifiedName = "kotlin.jvm.JvmOverloads",
        ),
        AnnotationDescriptor(
            name = "JvmName",
            packageName = "kotlin.jvm",
            description = "Sets the JVM name",
            target = "any",
            qualifiedName = "kotlin.jvm.JvmName",
        ),
        AnnotationDescriptor(
            name = "JvmInline",
            packageName = "kotlin.jvm",
            description = "Value class inline representation",
            target = "class",
            qualifiedName = "kotlin.jvm.JvmInline",
        ),
        AnnotationDescriptor(
            name = "Throws",
            packageName = "kotlin",
            description = "Declares checked exceptions for Java",
            target = "function",
            qualifiedName = "kotlin.Throws",
        ),
        AnnotationDescriptor(
            name = "Volatile",
            packageName = "kotlin.concurrent",
            description = "Volatile field semantics",
            target = "property",
            qualifiedName = "kotlin.concurrent.Volatile",
        ),
        AnnotationDescriptor(
            name = "Synchronized",
            packageName = "kotlin.concurrent",
            description = "Synchronized method",
            target = "function",
            qualifiedName = "kotlin.concurrent.Synchronized",
        ),
        AnnotationDescriptor(
            name = "Transient",
            packageName = "kotlin.jvm",
            description = "Transient field for serialization",
            target = "property",
            qualifiedName = "kotlin.jvm.Transient",
        ),
        AnnotationDescriptor(
            name = "Serializable",
            packageName = "kotlinx.serialization",
            description = "Serializable type",
            target = "class",
            qualifiedName = "kotlinx.serialization.Serializable",
        ),
        AnnotationDescriptor(
            name = "SerialName",
            packageName = "kotlinx.serialization",
            description = "Serialization name override",
            target = "any",
            qualifiedName = "kotlinx.serialization.SerialName",
        ),
        AnnotationDescriptor(
            name = "TransientSerialization",
            packageName = "kotlinx.serialization",
            description = "Excluded from serialization",
            target = "property",
            qualifiedName = "kotlinx.serialization.TransientSerialization",
        ),
        AnnotationDescriptor(
            name = "AndroidEntryPoint",
            packageName = "dagger.hilt.android",
            description = "Hilt entry point",
            target = "class",
            qualifiedName = "dagger.hilt.android.AndroidEntryPoint",
        ),
        AnnotationDescriptor(
            name = "HiltViewModel",
            packageName = "dagger.hilt.android.lifecycle",
            description = "Hilt ViewModel",
            target = "class",
            qualifiedName = "dagger.hilt.android.lifecycle.HiltViewModel",
        ),
        AnnotationDescriptor(
            name = "Inject",
            packageName = "javax.inject",
            description = "Dependency injection point",
            target = "constructor",
            qualifiedName = "javax.inject.Inject",
        ),
        AnnotationDescriptor(
            name = "Provides",
            packageName = "dagger",
            description = "Provides a dependency",
            target = "function",
            qualifiedName = "dagger.Provides",
        ),
        AnnotationDescriptor(
            name = "Binds",
            packageName = "dagger",
            description = "Binds an implementation",
            target = "function",
            qualifiedName = "dagger.Binds",
        ),
        AnnotationDescriptor(
            name = "Module",
            packageName = "dagger",
            description = "Dependency module",
            target = "class",
            qualifiedName = "dagger.Module",
        ),
        AnnotationDescriptor(
            name = "Singleton",
            packageName = "javax.inject",
            description = "Singleton scope",
            target = "class",
            qualifiedName = "javax.inject.Singleton",
        ),
        AnnotationDescriptor(
            name = "Entity",
            packageName = "androidx.room",
            description = "Room entity",
            target = "class",
            qualifiedName = "androidx.room.Entity",
        ),
        AnnotationDescriptor(
            name = "Dao",
            packageName = "androidx.room",
            description = "Room data access object",
            target = "interface",
            qualifiedName = "androidx.room.Dao",
        ),
        AnnotationDescriptor(
            name = "Database",
            packageName = "androidx.room",
            description = "Room database",
            target = "class",
            qualifiedName = "androidx.room.Database",
        ),
        AnnotationDescriptor(
            name = "Query",
            packageName = "androidx.room",
            description = "Room query",
            target = "function",
            qualifiedName = "androidx.room.Query",
        ),
        AnnotationDescriptor(
            name = "Insert",
            packageName = "androidx.room",
            description = "Room insert",
            target = "function",
            qualifiedName = "androidx.room.Insert",
        ),
    )
}

/** Well-known annotations recognised by extractors (chunk B, 30 entries). */
public object AnnotationChunkB {
    /** Entries in chunk B. */
    public val entries: List<AnnotationDescriptor> = listOf(
        AnnotationDescriptor(
            name = "Update",
            packageName = "androidx.room",
            description = "Room update",
            target = "function",
            qualifiedName = "androidx.room.Update",
        ),
        AnnotationDescriptor(
            name = "Delete",
            packageName = "androidx.room",
            description = "Room delete",
            target = "function",
            qualifiedName = "androidx.room.Delete",
        ),
        AnnotationDescriptor(
            name = "PrimaryKey",
            packageName = "androidx.room",
            description = "Room primary key",
            target = "property",
            qualifiedName = "androidx.room.PrimaryKey",
        ),
        AnnotationDescriptor(
            name = "ColumnInfo",
            packageName = "androidx.room",
            description = "Room column info",
            target = "property",
            qualifiedName = "androidx.room.ColumnInfo",
        ),
        AnnotationDescriptor(
            name = "Test",
            packageName = "org.junit",
            description = "JUnit test",
            target = "function",
            qualifiedName = "org.junit.Test",
        ),
        AnnotationDescriptor(
            name = "Before",
            packageName = "org.junit",
            description = "JUnit setup",
            target = "function",
            qualifiedName = "org.junit.Before",
        ),
        AnnotationDescriptor(
            name = "After",
            packageName = "org.junit",
            description = "JUnit teardown",
            target = "function",
            qualifiedName = "org.junit.After",
        ),
        AnnotationDescriptor(
            name = "Ignore",
            packageName = "org.junit",
            description = "Ignored test",
            target = "function",
            qualifiedName = "org.junit.Ignore",
        ),
        AnnotationDescriptor(
            name = "RunWith",
            packageName = "org.junit.runner",
            description = "JUnit runner",
            target = "class",
            qualifiedName = "org.junit.runner.RunWith",
        ),
        AnnotationDescriptor(
            name = "Keep",
            packageName = "androidx.annotation",
            description = "Keep from shrinking",
            target = "any",
            qualifiedName = "androidx.annotation.Keep",
        ),
        AnnotationDescriptor(
            name = "StringRes",
            packageName = "androidx.annotation",
            description = "String resource id",
            target = "parameter",
            qualifiedName = "androidx.annotation.StringRes",
        ),
        AnnotationDescriptor(
            name = "DrawableRes",
            packageName = "androidx.annotation",
            description = "Drawable resource id",
            target = "parameter",
            qualifiedName = "androidx.annotation.DrawableRes",
        ),
        AnnotationDescriptor(
            name = "ColorRes",
            packageName = "androidx.annotation",
            description = "Color resource id",
            target = "parameter",
            qualifiedName = "androidx.annotation.ColorRes",
        ),
        AnnotationDescriptor(
            name = "DimenRes",
            packageName = "androidx.annotation",
            description = "Dimension resource id",
            target = "parameter",
            qualifiedName = "androidx.annotation.DimenRes",
        ),
        AnnotationDescriptor(
            name = "LayoutRes",
            packageName = "androidx.annotation",
            description = "Layout resource id",
            target = "parameter",
            qualifiedName = "androidx.annotation.LayoutRes",
        ),
        AnnotationDescriptor(
            name = "IdRes",
            packageName = "androidx.annotation",
            description = "Id resource",
            target = "parameter",
            qualifiedName = "androidx.annotation.IdRes",
        ),
        AnnotationDescriptor(
            name = "NonNull",
            packageName = "androidx.annotation",
            description = "Non-null contract",
            target = "any",
            qualifiedName = "androidx.annotation.NonNull",
        ),
        AnnotationDescriptor(
            name = "Nullable",
            packageName = "androidx.annotation",
            description = "Nullable contract",
            target = "any",
            qualifiedName = "androidx.annotation.Nullable",
        ),
        AnnotationDescriptor(
            name = "UiThread",
            packageName = "androidx.annotation",
            description = "Must run on UI thread",
            target = "function",
            qualifiedName = "androidx.annotation.UiThread",
        ),
        AnnotationDescriptor(
            name = "WorkerThread",
            packageName = "androidx.annotation",
            description = "Must run on worker thread",
            target = "function",
            qualifiedName = "androidx.annotation.WorkerThread",
        ),
        AnnotationDescriptor(
            name = "MainThread",
            packageName = "androidx.annotation",
            description = "Must run on main thread",
            target = "function",
            qualifiedName = "androidx.annotation.MainThread",
        ),
        AnnotationDescriptor(
            name = "RequiresApi",
            packageName = "androidx.annotation",
            description = "Requires an API level",
            target = "any",
            qualifiedName = "androidx.annotation.RequiresApi",
        ),
        AnnotationDescriptor(
            name = "RequiresPermission",
            packageName = "androidx.annotation",
            description = "Requires a permission",
            target = "function",
            qualifiedName = "androidx.annotation.RequiresPermission",
        ),
        AnnotationDescriptor(
            name = "VisibleForTesting",
            packageName = "androidx.annotation",
            description = "Visible for testing",
            target = "any",
            qualifiedName = "androidx.annotation.VisibleForTesting",
        ),
        AnnotationDescriptor(
            name = "Parcelize",
            packageName = "kotlinx.parcelize",
            description = "Parcelable implementation",
            target = "class",
            qualifiedName = "kotlinx.parcelize.Parcelize",
        ),
        AnnotationDescriptor(
            name = "RestrictTo",
            packageName = "androidx.annotation",
            description = "Restricted API scope",
            target = "any",
            qualifiedName = "androidx.annotation.RestrictTo",
        ),
        AnnotationDescriptor(
            name = "CheckResult",
            packageName = "androidx.annotation",
            description = "Result must be checked",
            target = "function",
            qualifiedName = "androidx.annotation.CheckResult",
        ),
        AnnotationDescriptor(
            name = "IntRange",
            packageName = "androidx.annotation",
            description = "Integer range contract",
            target = "parameter",
            qualifiedName = "androidx.annotation.IntRange",
        ),
        AnnotationDescriptor(
            name = "FloatRange",
            packageName = "androidx.annotation",
            description = "Float range contract",
            target = "parameter",
            qualifiedName = "androidx.annotation.FloatRange",
        ),
        AnnotationDescriptor(
            name = "Size",
            packageName = "androidx.annotation",
            description = "Size contract",
            target = "parameter",
            qualifiedName = "androidx.annotation.Size",
        ),
    )
}

/** Well-known annotations recognised by extractors: full catalog aggregated from 2 chunk(s). */
public object AnnotationCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<AnnotationDescriptor> = AnnotationChunkA.entries + AnnotationChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a well-known annotation. */
public data class AnnotationDescriptor(
    public val name: String,
    public val packageName: String,
    public val description: String,
    public val target: String,
    public val qualifiedName: String,
) {
    init {
        require(name.isNotBlank()) { "AnnotationDescriptor.name must not be blank" }
    }
}

/** Lookups over the annotation catalog. */
public object Annotations {
    /** Descriptor by simple name, or null. */
    public fun byName(name: String): AnnotationDescriptor? =
        AnnotationCatalog.entries.firstOrNull { descriptor -> descriptor.name == name }

    /** Descriptor by qualified name, or null. */
    public fun byQualifiedName(qualifiedName: String): AnnotationDescriptor? =
        AnnotationCatalog.entries.firstOrNull { descriptor -> descriptor.qualifiedName == qualifiedName }

    /** Annotations applicable to [target] (or to any target). */
    public fun forTarget(target: String): List<AnnotationDescriptor> =
        AnnotationCatalog.entries.filter { descriptor -> descriptor.target == target || descriptor.target == "any" }

    /** Annotations from one package. */
    public fun inPackage(packageName: String): List<AnnotationDescriptor> =
        AnnotationCatalog.entries.filter { descriptor -> descriptor.packageName == packageName }

    /** Names starting with [prefix], for completion. */
    public fun namesWithPrefix(prefix: String, limit: Int = 50): List<String> {
        require(limit > 0) { "limit must be > 0" }
        return AnnotationCatalog.entries
            .filter { descriptor -> descriptor.name.startsWith(prefix, ignoreCase = true) }
            .map { descriptor -> descriptor.name }
            .sorted()
            .take(limit)
    }
}
