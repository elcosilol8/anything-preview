package dev.rotalexdev.anything.preview.platform.expansion.completion.contributors

/*
 * Completion contributors over catalogs, documents and indexes.
 *
 * A contributor only answers "what exists here"; filtering and ranking
 * happen later. Each contributor declares the contexts it serves so the
 * engine can skip irrelevant work.
 */

import dev.rotalexdev.anything.preview.platform.expansion.completion.context.ClassifiedContext
import dev.rotalexdev.anything.preview.platform.expansion.completion.context.ContextClassifier
import dev.rotalexdev.anything.preview.platform.expansion.completion.context.ContextKind
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CatalogEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.EntryContributor
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ItemKind
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ScoredEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.ranking.RankingPipeline

/** Contributor that serves a fixed catalog in matching contexts. */
public class CatalogContributor(
    public val sourceId: String,
    private val catalog: List<CatalogEntry>,
    private val contexts: Set<ContextKind> = emptySet(),
    private val languages: Set<String> = emptySet(),
) : EntryContributor {
    override fun contribute(request: CompletionRequest): List<CatalogEntry> {
        if (languages.isNotEmpty() && request.languageId !in languages) return emptyList()
        if (contexts.isNotEmpty()) {
            val classified = ContextClassifier.classify(request)
            if (classified.kind !in contexts) return emptyList()
        }
        return catalog
    }

    public fun size(): Int = catalog.size

    public fun describe(): String = sourceId + ": " + catalog.size + " entries" +
        if (languages.isEmpty()) "" else " for " + languages.sorted()
}

/** Words already in the document, most frequent first. */
public class DocumentWordContributor(private val minLength: Int = 3) : EntryContributor {
    init {
        require(minLength > 0) { "minLength must be > 0" }
    }

    override fun contribute(request: CompletionRequest): List<CatalogEntry> {
        val counts = LinkedHashMap<String, Int>()
        var current = StringBuilder()
        fun flush() {
            if (current.length >= minLength) {
                val word = current.toString()
                counts[word] = (counts[word] ?: 0) + 1
            }
            current = StringBuilder()
        }
        for (ch in request.text) {
            if (CompletionRequest.isIdentifierPart(ch)) current.append(ch) else flush()
        }
        flush()
        val prefix = request.prefix()
        return counts.entries
            .filter { it.key != prefix }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { (word, count) ->
                CatalogEntry(
                    label = word,
                    kind = ItemKind.TEXT,
                    detail = "in document (" + count + "x)",
                    insertText = word,
                    priority = minOf(count * 2, 20),
                    source = "document",
                    documentation = "Word already present in this document",
                )
            }
    }
}

/** Recently accepted labels as re-completion candidates. */
public class RecentEntryContributor : EntryContributor {
    private val recent = ArrayList<CatalogEntry>()

    public fun recordAccepted(entry: CatalogEntry) {
        recent.removeAll { it.label == entry.label }
        recent.add(0, entry)
        while (recent.size > 64) recent.removeAt(recent.lastIndex)
    }

    public fun recentEntries(): List<CatalogEntry> = recent.toList()

    override fun contribute(request: CompletionRequest): List<CatalogEntry> = recent.toList()
}

/** File path segments for path completion inside strings. */
public class FilePathContributor(private val paths: List<String>) : EntryContributor {
    override fun contribute(request: CompletionRequest): List<CatalogEntry> {
        val classified = ContextClassifier.classify(request)
        if (classified.kind != ContextKind.STRING &&
            classified.kind != ContextKind.FILE_PATH
        ) {
            return emptyList()
        }
        return paths.map { path ->
            CatalogEntry(
                label = path.substringAfterLast('/'),
                kind = ItemKind.FILE,
                detail = path,
                insertText = path,
                priority = 0,
                source = "files",
                documentation = "File " + path,
            )
        }
    }
}

/** Engine merging contributors and ranking with a pipeline. */
public class CompletionEngineX(
    private val contributors: List<EntryContributor>,
    private val pipeline: RankingPipeline = RankingPipeline.defaultPipeline(),
) {
    /** Failures per contributor, contained instead of propagated. */
    public var contributorFailures: Int = 0
        private set

    public fun complete(request: CompletionRequest, limit: Int = 100): List<ScoredEntry> {
        val entries = ArrayList<CatalogEntry>()
        for (contributor in contributors) {
            try {
                entries.addAll(contributor.contribute(request))
            } catch (t: Throwable) {
                if (t is VirtualMachineError) throw t
                contributorFailures++
            }
        }
        return pipeline.rank(entries, request, limit)
    }

    public fun completeLabels(request: CompletionRequest, limit: Int = 100): List<String> =
        complete(request, limit).map { it.entry.label }

    public fun classify(request: CompletionRequest): ClassifiedContext = ContextClassifier.classify(request)
}

/**
 * Contributor factory for kotlin keywords in code position.
 * Wraps a catalog with the right context and language gates.
 */
public object KotlinKeywordContributorFactory {
    public const val SOURCE: String = "kotlinKeyword"
    public val context: ContextKind = ContextKind.CODE
    public const val LANGUAGE: String = "kotlin"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": kotlin keywords in code position"
}

/**
 * Contributor factory for compose components in code position.
 * Wraps a catalog with the right context and language gates.
 */
public object ComposeComponentContributorFactory {
    public const val SOURCE: String = "composeComponent"
    public val context: ContextKind = ContextKind.CODE
    public const val LANGUAGE: String = "kotlin"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": compose components in code position"
}

/**
 * Contributor factory for xml elements in tag position.
 * Wraps a catalog with the right context and language gates.
 */
public object XmlElementContributorFactory {
    public const val SOURCE: String = "xmlElement"
    public val context: ContextKind = ContextKind.TAG_NAME
    public const val LANGUAGE: String = "xml"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": xml elements in tag position"
}

/**
 * Contributor factory for xml attributes in attribute position.
 * Wraps a catalog with the right context and language gates.
 */
public object XmlAttributeContributorFactory {
    public const val SOURCE: String = "xmlAttribute"
    public val context: ContextKind = ContextKind.ATTRIBUTE_NAME
    public const val LANGUAGE: String = "xml"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": xml attributes in attribute position"
}

/**
 * Contributor factory for xml values in attribute value position.
 * Wraps a catalog with the right context and language gates.
 */
public object XmlValueContributorFactory {
    public const val SOURCE: String = "xmlValue"
    public val context: ContextKind = ContextKind.ATTRIBUTE_VALUE
    public const val LANGUAGE: String = "xml"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": xml values in attribute value position"
}

/**
 * Contributor factory for android resources in reference position.
 * Wraps a catalog with the right context and language gates.
 */
public object ResourceContributorFactory {
    public const val SOURCE: String = "resource"
    public val context: ContextKind = ContextKind.RESOURCE_REFERENCE
    public const val LANGUAGE: String = "xml"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": android resources in reference position"
}

/**
 * Contributor factory for packages and classes on import lines.
 * Wraps a catalog with the right context and language gates.
 */
public object ImportContributorFactory {
    public const val SOURCE: String = "import"
    public val context: ContextKind = ContextKind.IMPORT
    public const val LANGUAGE: String = "kotlin"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": packages and classes on import lines"
}

/**
 * Contributor factory for annotations after @.
 * Wraps a catalog with the right context and language gates.
 */
public object AnnotationContributorFactory {
    public const val SOURCE: String = "annotation"
    public val context: ContextKind = ContextKind.ANNOTATION
    public const val LANGUAGE: String = "kotlin"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": annotations after @"
}

/**
 * Contributor factory for members after a dot.
 * Wraps a catalog with the right context and language gates.
 */
public object MemberContributorFactory {
    public const val SOURCE: String = "member"
    public val context: ContextKind = ContextKind.MEMBER_ACCESS
    public const val LANGUAGE: String = "kotlin"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": members after a dot"
}

/**
 * Contributor factory for snippets in code position.
 * Wraps a catalog with the right context and language gates.
 */
public object SnippetContributorFactory {
    public const val SOURCE: String = "snippet"
    public val context: ContextKind = ContextKind.CODE
    public const val LANGUAGE: String = "kotlin"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": snippets in code position"
}

/**
 * Contributor factory for css properties in declaration position.
 * Wraps a catalog with the right context and language gates.
 */
public object CssPropertyContributorFactory {
    public const val SOURCE: String = "cssProperty"
    public val context: ContextKind = ContextKind.CODE
    public const val LANGUAGE: String = "css"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": css properties in declaration position"
}

/**
 * Contributor factory for html elements in tag position.
 * Wraps a catalog with the right context and language gates.
 */
public object HtmlElementContributorFactory {
    public const val SOURCE: String = "htmlElement"
    public val context: ContextKind = ContextKind.TAG_NAME
    public const val LANGUAGE: String = "html"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": html elements in tag position"
}

/**
 * Contributor factory for gradle dsl in build scripts.
 * Wraps a catalog with the right context and language gates.
 */
public object GradleDslContributorFactory {
    public const val SOURCE: String = "gradleDsl"
    public val context: ContextKind = ContextKind.CODE
    public const val LANGUAGE: String = "gradle"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": gradle dsl in build scripts"
}

/**
 * Contributor factory for markdown constructs in prose.
 * Wraps a catalog with the right context and language gates.
 */
public object MarkdownContributorFactory {
    public const val SOURCE: String = "markdown"
    public val context: ContextKind = ContextKind.CODE
    public const val LANGUAGE: String = "markdown"

    public fun create(catalog: List<CatalogEntry>): CatalogContributor = CatalogContributor(
        sourceId = SOURCE,
        catalog = catalog,
        contexts = setOf(context),
        languages = setOf(LANGUAGE),
    )

    public fun accepts(request: CompletionRequest): Boolean = request.languageId == LANGUAGE &&
        ContextClassifier.classify(request).kind == context

    public fun describe(): String = SOURCE + ": markdown constructs in prose"
}
