package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Code index: imports, calls, references, inheritance.
 */

/** One import directive. */
public data class ImportRecord(
    public val qualifiedName: String,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val alias: String? = null,
    public val isWildcard: Boolean = false,
) {
    init {
        require(qualifiedName.isNotBlank()) { "qualifiedName must not be blank" }
    }

    /** Name usable in code: alias, or last segment. */
    public val usableName: String get() = alias ?: qualifiedName.substringAfterLast('.')

    /** Package part of the import. */
    public val packageName: String get() = qualifiedName.substringBeforeLast('.', "")

    /** Convert to a generic entry. */
    public fun toEntry(): IndexEntryRecord = IndexEntryRecord(
        id = IndexEntryId.of(IndexDomain.CODE, documentId, "import:$qualifiedName", span?.start ?: 0),
        domain = IndexDomain.CODE,
        key = qualifiedName,
        name = usableName,
        documentId = documentId,
        span = span,
        kind = "import",
        tags = buildSet {
            add("import")
            if (isWildcard) add("wildcard")
            alias?.let { value -> add("alias:$value") }
        },
        attributes = mapOf("package" to packageName),
    )
}

/** One call site. */
public data class CallRecord(
    public val calleeQualifiedName: String,
    public val callerQualifiedName: String,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val argumentCount: Int = 0,
    public val namedArguments: List<String> = emptyList(),
    public val isComposableCall: Boolean = false,
    public val receiverText: String? = null,
) {
    init {
        require(calleeQualifiedName.isNotBlank()) { "calleeQualifiedName must not be blank" }
        require(callerQualifiedName.isNotBlank()) { "callerQualifiedName must not be blank" }
        require(argumentCount >= 0) { "argumentCount must be >= 0" }
    }

    /** Simple callee name. */
    public val calleeSimpleName: String get() = calleeQualifiedName.substringAfterLast('.')

    /** Convert to a generic entry. */
    public fun toEntry(): IndexEntryRecord = IndexEntryRecord(
        id = IndexEntryId.of(IndexDomain.CODE, documentId, "call:$calleeQualifiedName", span?.start ?: 0),
        domain = IndexDomain.CODE,
        key = calleeQualifiedName,
        name = calleeSimpleName,
        documentId = documentId,
        span = span,
        kind = "call",
        tags = buildSet {
            add("call")
            if (isComposableCall) add("composable-call")
        },
        attributes = buildMap {
            put("caller", callerQualifiedName)
            put("argumentCount", argumentCount.toString())
            if (namedArguments.isNotEmpty()) put("namedArguments", namedArguments.joinToString(","))
            receiverText?.let { receiver -> put("receiver", receiver) }
        },
    )
}

/** Kind of a symbol reference. */
public enum class ReferenceKind(public val label: String) {
    READ("Read"),
    WRITE("Write"),
    CALL("Call"),
    TYPE("Type"),
    CONSTRUCTOR("Constructor"),
    ANNOTATION("Annotation"),
    IMPORT("Import"),
    OVERRIDE("Override"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase()
}

/** One reference to a symbol from a document. */
public data class ReferenceRecord(
    public val targetQualifiedName: String,
    public val documentId: IndexDocumentId,
    public val span: SourceSpan? = null,
    public val kind: ReferenceKind = ReferenceKind.READ,
    public val containingSymbol: String? = null,
) {
    init {
        require(targetQualifiedName.isNotBlank()) { "targetQualifiedName must not be blank" }
    }

    /** Convert to a generic entry. */
    public fun toEntry(): IndexEntryRecord = IndexEntryRecord(
        id = IndexEntryId.of(IndexDomain.CODE, documentId, "ref:$targetQualifiedName", span?.start ?: 0),
        domain = IndexDomain.CODE,
        key = targetQualifiedName,
        name = targetQualifiedName.substringAfterLast('.'),
        documentId = documentId,
        span = span,
        kind = "reference",
        tags = setOf("reference", kind.wireName),
        attributes = buildMap {
            put("referenceKind", kind.wireName)
            containingSymbol?.let { container -> put("containingSymbol", container) }
        },
    )
}

/** One inheritance edge: subtype extends/implements supertype. */
public data class InheritanceRecord(
    public val subtypeQualifiedName: String,
    public val supertypeQualifiedName: String,
    public val documentId: IndexDocumentId,
    public val isInterface: Boolean = false,
) {
    init {
        require(subtypeQualifiedName.isNotBlank()) { "subtypeQualifiedName must not be blank" }
        require(supertypeQualifiedName.isNotBlank()) { "supertypeQualifiedName must not be blank" }
        require(subtypeQualifiedName != supertypeQualifiedName) { "a type cannot extend itself" }
    }
}

/**
 * Code index: imports, calls, references, and inheritance per
 * document, with unused-import, caller/callee, and hierarchy queries.
 */
public class CodeIndex {
    private val importsByDocument = mutableMapOf<IndexDocumentId, List<ImportRecord>>()
    private val callsByDocument = mutableMapOf<IndexDocumentId, List<CallRecord>>()
    private val referencesByDocument = mutableMapOf<IndexDocumentId, List<ReferenceRecord>>()
    private val inheritance = mutableListOf<InheritanceRecord>()

    /** Total imports. */
    public val importCount: Int get() = importsByDocument.values.sumOf { imports -> imports.size }

    /** Total call sites. */
    public val callCount: Int get() = callsByDocument.values.sumOf { calls -> calls.size }

    /** Total references. */
    public val referenceCount: Int get() = referencesByDocument.values.sumOf { refs -> refs.size }

    /** Replace imports of [documentId]. */
    public fun replaceImports(documentId: IndexDocumentId, imports: List<ImportRecord>) {
        importsByDocument[documentId] = imports.toList()
    }

    /** Replace calls of [documentId]. */
    public fun replaceCalls(documentId: IndexDocumentId, calls: List<CallRecord>) {
        callsByDocument[documentId] = calls.toList()
    }

    /** Replace references of [documentId]. */
    public fun replaceReferences(documentId: IndexDocumentId, references: List<ReferenceRecord>) {
        referencesByDocument[documentId] = references.toList()
    }

    /** Add inheritance edges, replacing edges from the same documents. */
    public fun replaceInheritance(documentId: IndexDocumentId, edges: List<InheritanceRecord>) {
        inheritance.removeAll { edge -> edge.documentId == documentId }
        inheritance += edges
    }

    /** Remove everything indexed for [documentId]. */
    public fun removeDocument(documentId: IndexDocumentId) {
        importsByDocument.remove(documentId)
        callsByDocument.remove(documentId)
        referencesByDocument.remove(documentId)
        inheritance.removeAll { edge -> edge.documentId == documentId }
    }

    /** Clear everything. */
    public fun clear() {
        importsByDocument.clear()
        callsByDocument.clear()
        referencesByDocument.clear()
        inheritance.clear()
    }

    /** Imports of one document, in source order. */
    public fun imports(documentId: IndexDocumentId): List<ImportRecord> =
        (importsByDocument[documentId] ?: emptyList()).sortedBy { record -> record.span?.start ?: Int.MAX_VALUE }

    /** All imports of a qualified name across documents. */
    public fun importsOf(qualifiedName: String): List<ImportRecord> =
        importsByDocument.values.flatten().filter { record -> record.qualifiedName == qualifiedName }

    /**
     * Imports whose usable name never appears in [documentText] outside
     * the import lines themselves. Wildcard imports are never flagged.
     */
    public fun unusedImports(documentId: IndexDocumentId, documentText: String): List<ImportRecord> {
        val body = documentText.lineSequence()
            .filter { line -> !line.trimStart().startsWith("import ") }
            .joinToString("\n")
        return imports(documentId).filter { record ->
            !record.isWildcard && !containsWord(body, record.usableName)
        }
    }

    /** Duplicate imports of one document (same qualified name twice). */
    public fun duplicateImports(documentId: IndexDocumentId): List<ImportRecord> =
        imports(documentId).groupBy { record -> record.qualifiedName }
            .values.filter { group -> group.size > 1 }.flatten()

    /** Call sites of [calleeQualifiedName]. */
    public fun callsTo(calleeQualifiedName: String): List<CallRecord> =
        callsByDocument.values.flatten().filter { call -> call.calleeQualifiedName == calleeQualifiedName }

    /** Calls made by [callerQualifiedName]. */
    public fun callsFrom(callerQualifiedName: String): List<CallRecord> =
        callsByDocument.values.flatten().filter { call -> call.callerQualifiedName == callerQualifiedName }

    /** Distinct callers of a callee, sorted. */
    public fun callersOf(calleeQualifiedName: String): List<String> =
        callsTo(calleeQualifiedName).map { call -> call.callerQualifiedName }.distinct().sorted()

    /** Distinct callees of a caller, sorted. */
    public fun calleesOf(callerQualifiedName: String): List<String> =
        callsFrom(callerQualifiedName).map { call -> call.calleeQualifiedName }.distinct().sorted()

    /** Most-called callees, descending, at most [limit]. */
    public fun hotCallees(limit: Int = 20): List<Pair<String, Int>> {
        require(limit > 0) { "limit must be > 0" }
        return callsByDocument.values.flatten()
            .groupingBy { call -> call.calleeQualifiedName }.eachCount().entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }
                    .thenBy { entry -> entry.key },
            )
            .take(limit)
            .map { entry -> entry.key to entry.value }
    }

    /** References to [targetQualifiedName], optionally of one kind. */
    public fun referencesTo(targetQualifiedName: String, kind: ReferenceKind? = null): List<ReferenceRecord> =
        referencesByDocument.values.flatten().filter { reference ->
            reference.targetQualifiedName == targetQualifiedName && (kind == null || reference.kind == kind)
        }

    /** Documents referencing [targetQualifiedName]. */
    public fun documentsReferencing(targetQualifiedName: String): List<IndexDocumentId> =
        referencesTo(targetQualifiedName).map { reference -> reference.documentId }
            .distinct().sortedBy { documentId -> documentId.value }

    /** Direct supertypes of a type. */
    public fun supertypesOf(qualifiedName: String): List<String> =
        inheritance.filter { edge -> edge.subtypeQualifiedName == qualifiedName }
            .map { edge -> edge.supertypeQualifiedName }.distinct().sorted()

    /** Direct subtypes of a type. */
    public fun subtypesOf(qualifiedName: String): List<String> =
        inheritance.filter { edge -> edge.supertypeQualifiedName == qualifiedName }
            .map { edge -> edge.subtypeQualifiedName }.distinct().sorted()

    /** All transitive supertypes, breadth-first, cycle-safe. */
    public fun allSupertypes(qualifiedName: String): List<String> {
        val result = mutableListOf<String>()
        val seen = mutableSetOf(qualifiedName)
        val queue = ArrayDeque<String>()
        queue.add(qualifiedName)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (supertype in supertypesOf(current)) {
                if (seen.add(supertype)) {
                    result += supertype
                    queue.add(supertype)
                }
            }
        }
        return result
    }

    /** True when [subtype] transitively extends [supertype]. */
    public fun isSubtypeOf(subtype: String, supertype: String): Boolean = supertype in allSupertypes(subtype)

    /** Convert imports, calls, and references to generic entries. */
    public fun toEntries(): List<IndexEntryRecord> =
        importsByDocument.values.flatten().map { record -> record.toEntry() } +
            callsByDocument.values.flatten().map { call -> call.toEntry() } +
            referencesByDocument.values.flatten().map { reference -> reference.toEntry() }

    private fun containsWord(text: String, word: String): Boolean {
        if (word.isEmpty()) return false
        var index = text.indexOf(word)
        while (index >= 0) {
            val beforeOk = index == 0 || (!text[index - 1].isLetterOrDigit() && text[index - 1] != '_')
            val afterIndex = index + word.length
            val afterOk = afterIndex >= text.length ||
                (!text[afterIndex].isLetterOrDigit() && text[afterIndex] != '_')
            if (beforeOk && afterOk) return true
            index = text.indexOf(word, index + 1)
        }
        return false
    }
}

/** Kotlin keywords and modifiers recognised by extractors (chunk A, 40 entries). */
public object KotlinKeywordChunkA {
    /** Entries in chunk A. */
    public val entries: List<KotlinKeywordDescriptor> = listOf(
        KotlinKeywordDescriptor(
            word = "public",
            category = "visibility",
            description = "Visible everywhere",
        ),
        KotlinKeywordDescriptor(
            word = "private",
            category = "visibility",
            description = "Visible in scope",
        ),
        KotlinKeywordDescriptor(
            word = "protected",
            category = "visibility",
            description = "Visible in subclasses",
        ),
        KotlinKeywordDescriptor(
            word = "internal",
            category = "visibility",
            description = "Visible in module",
        ),
        KotlinKeywordDescriptor(
            word = "open",
            category = "modality",
            description = "Can be overridden",
        ),
        KotlinKeywordDescriptor(
            word = "final",
            category = "modality",
            description = "Cannot be overridden",
        ),
        KotlinKeywordDescriptor(
            word = "abstract",
            category = "modality",
            description = "Must be implemented",
        ),
        KotlinKeywordDescriptor(
            word = "sealed",
            category = "modality",
            description = "Restricted hierarchy",
        ),
        KotlinKeywordDescriptor(
            word = "data",
            category = "class",
            description = "Data class",
        ),
        KotlinKeywordDescriptor(
            word = "value",
            category = "class",
            description = "Value class",
        ),
        KotlinKeywordDescriptor(
            word = "inner",
            category = "class",
            description = "Inner class",
        ),
        KotlinKeywordDescriptor(
            word = "enum",
            category = "class",
            description = "Enum class",
        ),
        KotlinKeywordDescriptor(
            word = "annotation",
            category = "class",
            description = "Annotation class",
        ),
        KotlinKeywordDescriptor(
            word = "companion",
            category = "class",
            description = "Companion object",
        ),
        KotlinKeywordDescriptor(
            word = "suspend",
            category = "function",
            description = "Suspending function",
        ),
        KotlinKeywordDescriptor(
            word = "inline",
            category = "function",
            description = "Inline function",
        ),
        KotlinKeywordDescriptor(
            word = "noinline",
            category = "parameter",
            description = "Non-inlined lambda parameter",
        ),
        KotlinKeywordDescriptor(
            word = "crossinline",
            category = "parameter",
            description = "Crossinline lambda",
        ),
        KotlinKeywordDescriptor(
            word = "operator",
            category = "function",
            description = "Operator function",
        ),
        KotlinKeywordDescriptor(
            word = "infix",
            category = "function",
            description = "Infix function",
        ),
        KotlinKeywordDescriptor(
            word = "tailrec",
            category = "function",
            description = "Tail-recursive function",
        ),
        KotlinKeywordDescriptor(
            word = "external",
            category = "function",
            description = "External declaration",
        ),
        KotlinKeywordDescriptor(
            word = "override",
            category = "member",
            description = "Overrides a member",
        ),
        KotlinKeywordDescriptor(
            word = "lateinit",
            category = "property",
            description = "Late-initialized property",
        ),
        KotlinKeywordDescriptor(
            word = "const",
            category = "property",
            description = "Compile-time constant",
        ),
        KotlinKeywordDescriptor(
            word = "vararg",
            category = "parameter",
            description = "Variable arguments",
        ),
        KotlinKeywordDescriptor(
            word = "reified",
            category = "type-parameter",
            description = "Reified type parameter",
        ),
        KotlinKeywordDescriptor(
            word = "out",
            category = "variance",
            description = "Covariant type parameter",
        ),
        KotlinKeywordDescriptor(
            word = "in",
            category = "variance",
            description = "Contravariant type parameter",
        ),
        KotlinKeywordDescriptor(
            word = "where",
            category = "type-parameter",
            description = "Type parameter bounds",
        ),
        KotlinKeywordDescriptor(
            word = "by",
            category = "delegation",
            description = "Delegation",
        ),
        KotlinKeywordDescriptor(
            word = "delegate",
            category = "delegation",
            description = "Property delegate",
        ),
        KotlinKeywordDescriptor(
            word = "actual",
            category = "multiplatform",
            description = "Actual declaration",
        ),
        KotlinKeywordDescriptor(
            word = "expect",
            category = "multiplatform",
            description = "Expected declaration",
        ),
        KotlinKeywordDescriptor(
            word = "fun",
            category = "declaration",
            description = "Function declaration",
        ),
        KotlinKeywordDescriptor(
            word = "val",
            category = "declaration",
            description = "Read-only property",
        ),
        KotlinKeywordDescriptor(
            word = "var",
            category = "declaration",
            description = "Mutable property",
        ),
        KotlinKeywordDescriptor(
            word = "object",
            category = "declaration",
            description = "Object declaration",
        ),
        KotlinKeywordDescriptor(
            word = "interface",
            category = "declaration",
            description = "Interface declaration",
        ),
        KotlinKeywordDescriptor(
            word = "class",
            category = "declaration",
            description = "Class declaration",
        ),
    )
}

/** Kotlin keywords and modifiers recognised by extractors (chunk B, 28 entries). */
public object KotlinKeywordChunkB {
    /** Entries in chunk B. */
    public val entries: List<KotlinKeywordDescriptor> = listOf(
        KotlinKeywordDescriptor(
            word = "typealias",
            category = "declaration",
            description = "Type alias",
        ),
        KotlinKeywordDescriptor(
            word = "constructor",
            category = "declaration",
            description = "Constructor",
        ),
        KotlinKeywordDescriptor(
            word = "init",
            category = "declaration",
            description = "Initializer block",
        ),
        KotlinKeywordDescriptor(
            word = "get",
            category = "accessor",
            description = "Getter",
        ),
        KotlinKeywordDescriptor(
            word = "set",
            category = "accessor",
            description = "Setter",
        ),
        KotlinKeywordDescriptor(
            word = "field",
            category = "accessor",
            description = "Backing field",
        ),
        KotlinKeywordDescriptor(
            word = "it",
            category = "lambda",
            description = "Implicit lambda parameter",
        ),
        KotlinKeywordDescriptor(
            word = "this",
            category = "receiver",
            description = "Current receiver",
        ),
        KotlinKeywordDescriptor(
            word = "super",
            category = "receiver",
            description = "Superclass receiver",
        ),
        KotlinKeywordDescriptor(
            word = "return",
            category = "control",
            description = "Return",
        ),
        KotlinKeywordDescriptor(
            word = "break",
            category = "control",
            description = "Break loop",
        ),
        KotlinKeywordDescriptor(
            word = "continue",
            category = "control",
            description = "Continue loop",
        ),
        KotlinKeywordDescriptor(
            word = "throw",
            category = "control",
            description = "Throw exception",
        ),
        KotlinKeywordDescriptor(
            word = "try",
            category = "control",
            description = "Try block",
        ),
        KotlinKeywordDescriptor(
            word = "catch",
            category = "control",
            description = "Catch block",
        ),
        KotlinKeywordDescriptor(
            word = "finally",
            category = "control",
            description = "Finally block",
        ),
        KotlinKeywordDescriptor(
            word = "when",
            category = "control",
            description = "When expression",
        ),
        KotlinKeywordDescriptor(
            word = "if",
            category = "control",
            description = "If expression",
        ),
        KotlinKeywordDescriptor(
            word = "else",
            category = "control",
            description = "Else branch",
        ),
        KotlinKeywordDescriptor(
            word = "for",
            category = "control",
            description = "For loop",
        ),
        KotlinKeywordDescriptor(
            word = "while",
            category = "control",
            description = "While loop",
        ),
        KotlinKeywordDescriptor(
            word = "do",
            category = "control",
            description = "Do-while loop",
        ),
        KotlinKeywordDescriptor(
            word = "is",
            category = "check",
            description = "Type check",
        ),
        KotlinKeywordDescriptor(
            word = "as",
            category = "cast",
            description = "Type cast",
        ),
        KotlinKeywordDescriptor(
            word = "in",
            category = "check",
            description = "Containment or iteration",
        ),
        KotlinKeywordDescriptor(
            word = "import",
            category = "file",
            description = "Import directive",
        ),
        KotlinKeywordDescriptor(
            word = "package",
            category = "file",
            description = "Package directive",
        ),
        KotlinKeywordDescriptor(
            word = "dynamic",
            category = "type",
            description = "Dynamic type",
        ),
    )
}

/** Kotlin keywords and modifiers recognised by extractors: full catalog aggregated from 2 chunk(s). */
public object KotlinKeywordCatalog {
    /** Every catalog entry, in declaration order. */
    public val entries: List<KotlinKeywordDescriptor> = KotlinKeywordChunkA.entries + KotlinKeywordChunkB.entries

    /** Number of entries in the catalog. */
    public val size: Int get() = entries.size
}

/** Descriptor of a Kotlin keyword or modifier. */
public data class KotlinKeywordDescriptor(
    public val word: String,
    public val category: String,
    public val description: String,
) {
    init {
        require(word.isNotBlank()) { "KotlinKeywordDescriptor.word must not be blank" }
    }
}

/** Lookups over the keyword catalog. */
public object KotlinKeywords {
    /** True when [word] is a known keyword or modifier. */
    public fun isKeyword(word: String): Boolean =
        KotlinKeywordCatalog.entries.any { descriptor -> descriptor.word == word }

    /** Keywords of one category, sorted. */
    public fun ofCategory(category: String): List<KotlinKeywordDescriptor> =
        KotlinKeywordCatalog.entries.filter { descriptor -> descriptor.category == category }
            .sortedBy { descriptor -> descriptor.word }

    /** Distinct categories, sorted. */
    public fun categories(): List<String> =
        KotlinKeywordCatalog.entries.map { descriptor -> descriptor.category }.distinct().sorted()

    /** Visibility words. */
    public fun visibilityWords(): List<String> = ofCategory("visibility").map { descriptor -> descriptor.word }
}
