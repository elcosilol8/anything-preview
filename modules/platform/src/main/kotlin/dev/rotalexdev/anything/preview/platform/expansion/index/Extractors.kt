package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Extractors: Kotlin declarations, XML resources/layouts, text markers.
 */

/** Source language an extractor understands. */
public enum class SourceLanguage(public val label: String, public val extensions: Set<String>) {
    KOTLIN("Kotlin", setOf("kt", "kts")),
    JAVA("Java", setOf("java")),
    XML("XML", setOf("xml")),
    JSON("JSON", setOf("json")),
    PROPERTIES("Properties", setOf("properties")),
    MARKDOWN("Markdown", setOf("md")),
    ;

    /** Companion detection. */
    public companion object {
        /** Language by file extension, or null. */
        public fun byExtension(extension: String): SourceLanguage? =
            entries.firstOrNull { language -> extension.lowercase() in language.extensions }

        /** Language by document id extension, or null. */
        public fun of(documentId: IndexDocumentId): SourceLanguage? = byExtension(documentId.extension)
    }
}

/** Result of one extraction pass over a document. */
public data class ExtractionResult(
    public val documentId: IndexDocumentId,
    public val symbols: List<SymbolRecord> = emptyList(),
    public val resources: List<ResourceRecord> = emptyList(),
    public val imports: List<ImportRecord> = emptyList(),
    public val calls: List<CallRecord> = emptyList(),
    public val references: List<ReferenceRecord> = emptyList(),
    public val uiRoots: List<UiNodeRecord> = emptyList(),
    public val previews: List<PreviewRecord> = emptyList(),
    public val warnings: List<String> = emptyList(),
) {
    /** Total extracted records. */
    public val total: Int
        get() = symbols.size + resources.size + imports.size + calls.size +
            references.size + uiRoots.sumOf { root -> root.subtreeSize } + previews.size

    /** Every record as generic entries. */
    public fun toEntries(): List<IndexEntryRecord> = symbols.map { symbol -> symbol.toEntry() } +
        resources.map { resource -> resource.toEntry() } +
        imports.map { record -> record.toEntry() } +
        calls.map { call -> call.toEntry() } +
        references.map { reference -> reference.toEntry() } +
        uiRoots.flatMap { root -> root.toEntries() } +
        previews.map { preview -> preview.toEntry() }

    /** Merge two results for the same document. */
    public fun merge(other: ExtractionResult): ExtractionResult {
        require(documentId == other.documentId) { "cannot merge results of different documents" }
        return ExtractionResult(
            documentId = documentId,
            symbols = symbols + other.symbols,
            resources = resources + other.resources,
            imports = imports + other.imports,
            calls = calls + other.calls,
            references = references + other.references,
            uiRoots = uiRoots + other.uiRoots,
            previews = previews + other.previews,
            warnings = warnings + other.warnings,
        )
    }
}

/** Line/offset helper shared by extractors. */
public class SourceLines(public val text: String) {
    private val lineStarts: List<Int> = buildList {
        add(0)
        for (index in text.indices) {
            if (text[index] == '\n') add(index + 1)
        }
    }

    /** Number of lines. */
    public val lineCount: Int get() = lineStarts.size

    /** Zero-based line containing [offset]. */
    public fun lineAt(offset: Int): Int {
        var low = 0
        var high = lineStarts.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (lineStarts[mid] <= offset) low = mid else high = mid - 1
        }
        return low
    }

    /** Column of [offset] within its line. */
    public fun columnAt(offset: Int): Int = offset - lineStarts[lineAt(offset)]

    /** Span for `[start, end)` with line/column filled in. */
    public fun span(documentId: IndexDocumentId, start: Int, end: Int): SourceSpan =
        SourceSpan(documentId, start, end, lineAt(start), columnAt(start))

    /** Text of one zero-based line, without the newline. */
    public fun lineText(line: Int): String {
        require(line in 0 until lineCount) { "line out of range: $line" }
        val start = lineStarts[line]
        val end = if (line + 1 < lineCount) lineStarts[line + 1] - 1 else text.length
        return text.substring(start, maxOf(start, end))
    }
}

/**
 * Kotlin source extractor: package, imports, declarations
 * (class/interface/object/fun/val/var/typealias/enum), composables,
 * previews, and simple call sites. Regex-and-brace based by design:
 * it feeds an index, it is not a compiler front end.
 */
public object KotlinExtractor {
    private val PACKAGE_REGEX = Regex("""(?m)^\s*package\s+([\w.]+)""")
    private val IMPORT_REGEX = Regex("""(?m)^\s*import\s+([\w.*]+)(?:\s+as\s+(\w+))?""")
    private val DECLARATION_REGEX = Regex(
        """(?m)^([ \t]*)((?:@\w+(?:\([^)]*\))?\s*)*)""" +
            """((?:public|private|protected|internal|open|final|abstract|sealed|data|value|inner|""" +
            """enum|annotation|companion|suspend|inline|operator|infix|tailrec|lateinit|const|""" +
            """override|expect|actual)\s+)*""" +
            """(class|interface|object|fun|val|var|typealias)\s+(?:<[^>]+>\s*)?(?:([\w.]+)\.)?(\w+|\"[^\"]+\")""",
    )
    private val CALL_REGEX = Regex("""(?<![\w.])([A-Z]\w*|[a-z]\w*)\s*\(""")

    /** Extract everything understood from Kotlin [text]. */
    public fun extract(documentId: IndexDocumentId, text: String, version: Long = 0): ExtractionResult {
        val lines = SourceLines(text)
        val packageName = PACKAGE_REGEX.find(text)?.groupValues?.get(1) ?: ""
        val imports = IMPORT_REGEX.findAll(text).map { match ->
            val qualified = match.groupValues[1]
            ImportRecord(
                qualifiedName = qualified.removeSuffix(".*"),
                documentId = documentId,
                span = lines.span(documentId, match.range.first, match.range.last + 1),
                alias = match.groupValues[2].ifEmpty { null },
                isWildcard = qualified.endsWith(".*"),
            )
        }.toList()
        val symbols = mutableListOf<SymbolRecord>()
        val previews = mutableListOf<PreviewRecord>()
        val containers = mutableListOf<Pair<Int, String>>()
        for (match in DECLARATION_REGEX.findAll(text)) {
            val indent = match.groupValues[1].length
            val annotations = Regex("""@(\w+)""").findAll(match.groupValues[2])
                .map { annotation -> annotation.groupValues[1] }.toList()
            val modifiers = match.groupValues[3].split(Regex("""\s+"""))
                .filter { word -> word.isNotBlank() }.toSet()
            val keyword = match.groupValues[4]
            val receiver = match.groupValues[5]
            val simpleName = match.groupValues[6].trim('"')
            while (containers.isNotEmpty() && containers.last().first >= indent) {
                containers.removeAt(containers.lastIndex)
            }
            val container = containers.lastOrNull()?.second
            val qualified = listOf(packageName, container?.removePrefix(packageName)?.trim('.'), simpleName)
                .filter { part -> !part.isNullOrEmpty() }
                .joinToString(".")
            val kind = kindOf(keyword, modifiers, annotations, receiver)
            val span = lines.span(documentId, match.range.first, match.range.last + 1)
            symbols += symbolRecord(
                DeclarationContext(
                    documentId = documentId,
                    text = text,
                    matchEnd = match.range.last + 1,
                    qualified = qualified,
                    simpleName = simpleName,
                    kind = kind,
                    span = span,
                    keyword = keyword,
                    receiver = receiver,
                    modifiers = modifiers,
                    annotations = annotations,
                    container = container,
                    packageName = packageName,
                    version = version,
                ),
            )
            if ("Preview" in annotations) {
                previews += PreviewRecord(
                    composableQualifiedName = qualified,
                    documentId = documentId,
                    span = span,
                    variants = listOf(PreviewVariant(name = simpleName, widthDp = 360, heightDp = 640)),
                    version = version,
                )
            }
            if (kind.canContain) containers += indent to qualified
        }
        val calls = extractCalls(documentId, text, lines, symbols, packageName)
        return ExtractionResult(
            documentId = documentId,
            symbols = symbols,
            imports = imports,
            calls = calls,
            previews = previews,
        )
    }

    private data class DeclarationContext(
        val documentId: IndexDocumentId,
        val text: String,
        val matchEnd: Int,
        val qualified: String,
        val simpleName: String,
        val kind: SymbolKind,
        val span: SourceSpan,
        val keyword: String,
        val receiver: String,
        val modifiers: Set<String>,
        val annotations: List<String>,
        val container: String?,
        val packageName: String,
        val version: Long,
    )

    private fun symbolRecord(context: DeclarationContext): SymbolRecord {
        val signature = if (context.keyword == "fun") {
            val rest = context.text.substring(context.matchEnd).takeWhile { ch -> ch != '{' && ch != '\n' }
            SymbolSignature.parse(rest.trim()).copy(
                receiverType = context.receiver.ifEmpty { null },
                isSuspend = "suspend" in context.modifiers,
                isInline = "inline" in context.modifiers,
                isOperator = "operator" in context.modifiers,
                isInfix = "infix" in context.modifiers,
            )
        } else {
            null
        }
        val declaredType = if (context.keyword == "val" || context.keyword == "var") {
            val rest = context.text.substring(context.matchEnd).takeWhile { ch -> ch != '=' && ch != '\n' }
            rest.trim().removePrefix(":").trim().ifEmpty { null }
        } else {
            null
        }
        return SymbolRecord(
            qualifiedName = context.qualified,
            simpleName = context.simpleName,
            kind = context.kind,
            documentId = context.documentId,
            span = context.span,
            visibility = SymbolVisibility.parse(
                context.modifiers.firstOrNull { word ->
                    word in setOf("public", "private", "protected", "internal")
                },
            ),
            modality = SymbolModality.parse(
                context.modifiers.firstOrNull { word -> word in setOf("open", "abstract", "sealed", "final") },
            ),
            containerQualifiedName = context.container,
            packageName = context.packageName,
            signature = signature,
            declaredType = declaredType,
            annotations = context.annotations,
            modifiers = context.modifiers,
            version = context.version,
        )
    }

    private fun classKind(modifiers: Set<String>): SymbolKind = when {
        "enum" in modifiers -> SymbolKind.ENUM_CLASS
        "annotation" in modifiers -> SymbolKind.ANNOTATION_CLASS
        "data" in modifiers -> SymbolKind.DATA_CLASS
        "value" in modifiers -> SymbolKind.VALUE_CLASS
        "sealed" in modifiers -> SymbolKind.SEALED_CLASS
        else -> SymbolKind.CLASS
    }

    private fun kindOf(
        keyword: String,
        modifiers: Set<String>,
        annotations: List<String>,
        receiver: String,
    ): SymbolKind = when (keyword) {
        "class" -> classKind(modifiers)
        "interface" -> if ("sealed" in modifiers) SymbolKind.SEALED_INTERFACE else SymbolKind.INTERFACE
        "object" -> if ("companion" in modifiers) SymbolKind.COMPANION else SymbolKind.OBJECT
        "fun" -> when {
            "Composable" in annotations -> SymbolKind.COMPOSABLE
            receiver.isNotEmpty() -> SymbolKind.EXTENSION_FUNCTION
            else -> SymbolKind.FUNCTION
        }
        "val" -> if (receiver.isNotEmpty()) SymbolKind.EXTENSION_PROPERTY else SymbolKind.PROPERTY
        "var" -> SymbolKind.VARIABLE
        "typealias" -> SymbolKind.TYPEALIAS
        else -> SymbolKind.FUNCTION
    }

    private fun extractCalls(
        documentId: IndexDocumentId,
        text: String,
        lines: SourceLines,
        symbols: List<SymbolRecord>,
        packageName: String,
    ): List<CallRecord> {
        val declaredNames = symbols.map { symbol -> symbol.simpleName }.toSet()
        val calls = mutableListOf<CallRecord>()
        for (match in CALL_REGEX.findAll(text)) {
            val callee = match.groupValues[1]
            if (KotlinKeywords.isKeyword(callee)) continue
            val lineStart = text.lastIndexOf('\n', match.range.first) + 1
            val linePrefix = text.substring(lineStart, match.range.first)
            if (linePrefix.contains("fun ") || linePrefix.contains("class ")) continue
            val caller = symbols
                .filter { symbol -> (symbol.span?.start ?: Int.MAX_VALUE) <= match.range.first }
                .maxByOrNull { symbol -> symbol.span?.start ?: -1 }
                ?.qualifiedName ?: packageName.ifEmpty { "<file>" }
            calls += CallRecord(
                calleeQualifiedName = if (packageName.isEmpty()) callee else "$packageName.$callee",
                callerQualifiedName = caller,
                documentId = documentId,
                span = lines.span(documentId, match.range.first, match.range.last + 1),
                isComposableCall = callee.first().isUpperCase() && callee in declaredNames,
            )
        }
        return calls
    }
}

/**
 * XML resource extractor: values files (string/color/dimen/bool/
 * integer/style/plurals/array) and layout element trees.
 */
public object XmlResourceExtractor {
    private val VALUE_REGEX = Regex(
        """<(string|color|dimen|bool|integer|fraction|style|plurals|string-array|integer-array|array|item)\s+""" +
            """name="([^"]+)"([^>]*)>(.*?)</\1>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val ELEMENT_REGEX = Regex("""<([A-Za-z][\w.]*)((?:\s+[\w:.-]+="[^"]*")*)\s*(/?)>""")
    private val ATTRIBUTE_REGEX = Regex("""([\w:.-]+)="([^"]*)"""")

    /** Extract resource records from a values XML document. */
    public fun extractValues(
        documentId: IndexDocumentId,
        text: String,
        qualifiers: ResourceQualifiers = ResourceQualifiers.DEFAULT,
        version: Long = 0,
    ): ExtractionResult {
        val lines = SourceLines(text)
        val resources = mutableListOf<ResourceRecord>()
        for (match in VALUE_REGEX.findAll(text)) {
            val tag = match.groupValues[1]
            val name = match.groupValues[2]
            val attrs = match.groupValues[3]
            val value = match.groupValues[4].trim()
            val type = when (tag) {
                "string" -> ResourceType.STRING
                "color" -> ResourceType.COLOR
                "dimen" -> ResourceType.DIMEN
                "bool" -> ResourceType.BOOL
                "integer" -> ResourceType.INTEGER
                "fraction" -> ResourceType.FRACTION
                "style" -> ResourceType.STYLE
                "plurals" -> ResourceType.PLURALS
                "string-array", "integer-array", "array" -> ResourceType.ARRAY
                else -> continue
            }
            resources += ResourceRecord(
                type = type,
                name = name,
                value = value,
                documentId = documentId,
                qualifiers = qualifiers,
                span = lines.span(documentId, match.range.first, match.range.last + 1),
                translatable = !attrs.contains("translatable=\"false\""),
                version = version,
            )
        }
        return ExtractionResult(documentId = documentId, resources = resources)
    }

    /** Extract a UI tree from a layout XML document. */
    public fun extractLayout(documentId: IndexDocumentId, text: String, version: Long = 0): ExtractionResult {
        val lines = SourceLines(text)
        val stack = mutableListOf<MutableNode>()
        var root: MutableNode? = null
        var counter = 0
        for (match in ELEMENT_REGEX.findAll(text)) {
            val tag = match.groupValues[1]
            if (tag == "?xml" || tag.startsWith("!--")) continue
            val attrs = ATTRIBUTE_REGEX.findAll(match.groupValues[2])
                .map { attr -> attr.groupValues[1] to attr.groupValues[2] }.toList()
            val node = MutableNode(
                id = "xml-${counter++}",
                component = tag.substringAfterLast('.'),
                documentId = documentId,
                span = lines.span(documentId, match.range.first, match.range.last + 1),
                properties = attrs.map { attr ->
                    UiProperty(name = attr.first.substringAfterLast(':'), valueText = attr.second)
                },
                testTag = attrs.firstOrNull { attr -> attr.first.endsWith(":id") }
                    ?.second?.removePrefix("@+id/")?.removePrefix("@id/"),
                text = attrs.firstOrNull { attr -> attr.first.endsWith(":text") }?.second,
                contentDescription = attrs.firstOrNull { attr -> attr.first.endsWith(":contentDescription") }?.second,
                version = version,
            )
            val parent = stack.lastOrNull()
            if (parent == null) {
                if (root == null) root = node
            } else {
                parent.children += node
            }
            if (match.groupValues[3] != "/") stack += node
            if (match.groupValues[3] == "/" && parent != null) {
                // Self-closing: already attached, nothing to pop.
            }
        }
        val roots = listOfNotNull(root?.freeze())
        return ExtractionResult(documentId = documentId, uiRoots = roots)
    }

    private class MutableNode(
        val id: String,
        val component: String,
        val documentId: IndexDocumentId,
        val span: SourceSpan?,
        val properties: List<UiProperty>,
        val testTag: String?,
        val text: String?,
        val contentDescription: String?,
        val version: Long,
    ) {
        val children = mutableListOf<MutableNode>()

        fun freeze(): UiNodeRecord = UiNodeRecord(
            id = id,
            component = component,
            documentId = documentId,
            span = span,
            properties = properties,
            children = children.map { child -> child.freeze() },
            testTag = testTag,
            text = text,
            contentDescription = contentDescription,
            version = version,
        )
    }
}

/** String-literal and TODO extractor for text indexing. */
public object TextExtractor {
    private val STRING_REGEX = Regex(""""([^"\\]*(?:\\.[^"\\]*)*)"""")
    private val TODO_REGEX = Regex("""(?i)\b(TODO|FIXME|XXX|HACK)\b[:\s]*(.*)""")

    /** Extract string literals and TODO markers as entries. */
    public fun extractEntries(documentId: IndexDocumentId, text: String, version: Long = 0): List<IndexEntryRecord> {
        val lines = SourceLines(text)
        val entries = mutableListOf<IndexEntryRecord>()
        for (match in STRING_REGEX.findAll(text)) {
            val value = match.groupValues[1]
            if (value.length < 2) continue
            entries += IndexEntryRecord(
                id = IndexEntryId.of(IndexDomain.TEXT, documentId, value, match.range.first),
                domain = IndexDomain.TEXT,
                key = value,
                name = value.take(60),
                documentId = documentId,
                span = lines.span(documentId, match.range.first, match.range.last + 1),
                kind = "string-literal",
                tags = setOf("string-literal"),
                version = version,
            )
        }
        for (match in TODO_REGEX.findAll(text)) {
            val marker = match.groupValues[1].uppercase()
            val message = match.groupValues[2].trim()
            entries += IndexEntryRecord(
                id = IndexEntryId.of(IndexDomain.TEXT, documentId, marker, match.range.first),
                domain = IndexDomain.TEXT,
                key = "$marker: $message",
                name = marker,
                documentId = documentId,
                span = lines.span(documentId, match.range.first, match.range.last + 1),
                kind = "todo",
                tags = setOf("todo", marker.lowercase()),
                attributes = mapOf("message" to message),
                version = version,
            )
        }
        return entries
    }
}

/** Dispatch extraction by language and folder conventions. */
public object DocumentExtractor {
    /** Extract [text] according to [documentId] extension and folder. */
    public fun extract(documentId: IndexDocumentId, text: String, version: Long = 0): ExtractionResult {
        val language = SourceLanguage.of(documentId)
        val path = documentId.value
        return when {
            language == SourceLanguage.KOTLIN || language == SourceLanguage.JAVA ->
                KotlinExtractor.extract(documentId, text, version)
            language == SourceLanguage.XML && "/values" in path -> {
                val folder = path.substringBeforeLast('/').substringAfterLast('/')
                val qualifiers = ResourceQualifiers.parseFolder(folder).second
                XmlResourceExtractor.extractValues(documentId, text, qualifiers, version)
            }
            language == SourceLanguage.XML && "/layout" in path ->
                XmlResourceExtractor.extractLayout(documentId, text, version)
            language == SourceLanguage.XML ->
                XmlResourceExtractor.extractValues(documentId, text, version = version)
            else -> ExtractionResult(documentId = documentId, warnings = listOf("no extractor for $path"))
        }
    }
}
