package dev.rotalexdev.anything.preview.platform.expansion.index

/*
 * Entry query algebra, optimizer, executor, and text form.
 */

/**
 * Composable query over index entries. Leaves test one field;
 * [And]/[Or]/[Not] combine. [describe] renders a stable text form
 * used in logs and cache keys; [selectivity] estimates the fraction
 * of entries matched so executors can order conjuncts.
 */
public sealed interface EntryQuery {
    /** True when [entry] matches. */
    public fun matches(entry: IndexEntryRecord): Boolean

    /** Stable textual description. */
    public fun describe(): String

    /** Estimated match fraction in `[0, 1]`; lower is more selective. */
    public fun selectivity(): Double

    /** Exact key equality. */
    public data class KeyEquals(public val key: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.key == key
        override fun describe(): String = "key=$key"
        override fun selectivity(): Double = 0.001
    }

    /** Key prefix, optionally case-insensitive. */
    public data class KeyPrefix(public val prefix: String, public val ignoreCase: Boolean = false) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.key.startsWith(prefix, ignoreCase)
        override fun describe(): String = "key^$prefix"
        override fun selectivity(): Double = if (prefix.length >= 4) 0.01 else 0.1
    }

    /** Key suffix. */
    public data class KeySuffix(public val suffix: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.key.endsWith(suffix)
        override fun describe(): String = "key\$$suffix"
        override fun selectivity(): Double = 0.05
    }

    /** Key contains a substring. */
    public data class KeyContains(public val part: String, public val ignoreCase: Boolean = true) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.key.contains(part, ignoreCase)
        override fun describe(): String = "key~$part"
        override fun selectivity(): Double = 0.05
    }

    /** Simple-name equality. */
    public data class NameEquals(public val name: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.name == name
        override fun describe(): String = "name=$name"
        override fun selectivity(): Double = 0.005
    }

    /** Simple-name prefix for completion. */
    public data class NamePrefix(public val prefix: String, public val ignoreCase: Boolean = true) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.name.startsWith(prefix, ignoreCase)
        override fun describe(): String = "name^$prefix"
        override fun selectivity(): Double = if (prefix.length >= 3) 0.02 else 0.2
    }

    /** Domain equality. */
    public data class InDomain(public val domain: IndexDomain) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.domain == domain
        override fun describe(): String = "domain=${domain.wireName}"
        override fun selectivity(): Double = 0.25
    }

    /** Kind equality. */
    public data class OfKind(public val kind: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.kind == kind
        override fun describe(): String = "kind=$kind"
        override fun selectivity(): Double = 0.05
    }

    /** Kind in a set. */
    public data class KindIn(public val kinds: Set<String>) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.kind in kinds
        override fun describe(): String = "kind in ${kinds.sorted().joinToString(",", "[", "]")}"
        override fun selectivity(): Double = minOf(1.0, kinds.size * 0.05)
    }

    /** Document equality. */
    public data class InDocument(public val documentId: IndexDocumentId) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.documentId == documentId
        override fun describe(): String = "doc=${documentId.value}"
        override fun selectivity(): Double = 0.01
    }

    /** Document path prefix, for folder scopes. */
    public data class InFolder(public val folderPrefix: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.documentId.value.startsWith(folderPrefix)
        override fun describe(): String = "folder^$folderPrefix"
        override fun selectivity(): Double = 0.1
    }

    /** Tag presence. */
    public data class HasTag(public val tag: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.hasTag(tag)
        override fun describe(): String = "tag:$tag"
        override fun selectivity(): Double = 0.05
    }

    /** Attribute equality. */
    public data class AttributeEquals(public val name: String, public val value: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.attributes[name] == value
        override fun describe(): String = "attr.$name=$value"
        override fun selectivity(): Double = 0.02
    }

    /** Attribute presence. */
    public data class HasAttribute(public val name: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = name in entry.attributes
        override fun describe(): String = "attr.$name?"
        override fun selectivity(): Double = 0.2
    }

    /** Version at least a bound (changed-since queries). */
    public data class VersionAtLeast(public val version: Long) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.version >= version
        override fun describe(): String = "version>=$version"
        override fun selectivity(): Double = 0.3
    }

    /** Origin equality. */
    public data class FromOrigin(public val origin: EntryOrigin) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.origin == origin
        override fun describe(): String = "origin=${origin.wireName}"
        override fun selectivity(): Double = 0.4
    }

    /** Span overlaps a range in the same document. */
    public data class Overlapping(public val span: SourceSpan) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.span?.overlaps(span) ?: false
        override fun describe(): String = "overlaps ${span.display()}"
        override fun selectivity(): Double = 0.01
    }

    /** Free-text term in the searchable text. */
    public data class TextContains(public val term: String) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = entry.searchText().contains(term.lowercase())
        override fun describe(): String = "text~$term"
        override fun selectivity(): Double = 0.05
    }

    /** Conjunction; empty matches everything. */
    public data class And(public val parts: List<EntryQuery>) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = parts.all { part -> part.matches(entry) }
        override fun describe(): String = parts.joinToString(" AND ", "(", ")") { part -> part.describe() }
        override fun selectivity(): Double = parts.fold(1.0) { acc, part -> acc * part.selectivity() }
    }

    /** Disjunction; empty matches nothing. */
    public data class Or(public val parts: List<EntryQuery>) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = parts.any { part -> part.matches(entry) }
        override fun describe(): String = parts.joinToString(" OR ", "(", ")") { part -> part.describe() }
        override fun selectivity(): Double = 1.0 - parts.fold(1.0) { acc, part -> acc * (1.0 - part.selectivity()) }
    }

    /** Negation. */
    public data class Not(public val inner: EntryQuery) : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = !inner.matches(entry)
        override fun describe(): String = "NOT ${inner.describe()}"
        override fun selectivity(): Double = 1.0 - inner.selectivity()
    }

    /** Matches everything. */
    public data object All : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = true
        override fun describe(): String = "all"
        override fun selectivity(): Double = 1.0
    }

    /** Matches nothing. */
    public data object None : EntryQuery {
        override fun matches(entry: IndexEntryRecord): Boolean = false
        override fun describe(): String = "none"
        override fun selectivity(): Double = 0.0
    }
}

/** Conjunction of two queries, flattened. */
public infix fun EntryQuery.and(other: EntryQuery): EntryQuery {
    val left = if (this is EntryQuery.And) parts else listOf(this)
    val right = if (other is EntryQuery.And) other.parts else listOf(other)
    return EntryQuery.And(left + right)
}

/** Disjunction of two queries, flattened. */
public infix fun EntryQuery.or(other: EntryQuery): EntryQuery {
    val left = if (this is EntryQuery.Or) parts else listOf(this)
    val right = if (other is EntryQuery.Or) other.parts else listOf(other)
    return EntryQuery.Or(left + right)
}

/** Negation operator. */
public operator fun EntryQuery.not(): EntryQuery = EntryQuery.Not(this)

/** Named query constructors so call sites read declaratively. */
public object EntryQueries {
    /** Exact key. */
    public fun key(key: String): EntryQuery = EntryQuery.KeyEquals(key)

    /** Key prefix. */
    public fun keyPrefix(prefix: String, ignoreCase: Boolean = false): EntryQuery =
        EntryQuery.KeyPrefix(prefix, ignoreCase)

    /** Name prefix. */
    public fun namePrefix(prefix: String): EntryQuery = EntryQuery.NamePrefix(prefix)

    /** Domain restriction. */
    public fun domain(domain: IndexDomain): EntryQuery = EntryQuery.InDomain(domain)

    /** Kind restriction. */
    public fun kind(kind: String): EntryQuery = EntryQuery.OfKind(kind)

    /** Tag restriction. */
    public fun tag(tag: String): EntryQuery = EntryQuery.HasTag(tag)

    /** Symbol lookup: exact key in the symbol domain. */
    public fun symbol(qualifiedName: String): EntryQuery =
        EntryQuery.InDomain(IndexDomain.SYMBOL) and EntryQuery.KeyEquals(qualifiedName)

    /** Resource lookup by type and name. */
    public fun resource(type: ResourceType, name: String): EntryQuery =
        EntryQuery.InDomain(IndexDomain.RESOURCE) and EntryQuery.KeyEquals("${type.wireName}/$name")

    /** Component usage lookup. */
    public fun component(component: String): EntryQuery =
        EntryQuery.InDomain(IndexDomain.UI) and EntryQuery.KeyEquals(component)

    /** Composables only. */
    public fun composables(): EntryQuery = EntryQuery.InDomain(IndexDomain.SYMBOL) and EntryQuery.HasTag("composable")

    /** Previews only. */
    public fun previews(): EntryQuery = EntryQuery.InDomain(IndexDomain.UI) and EntryQuery.OfKind("preview")

    /** Public API only. */
    public fun publicApi(): EntryQuery = EntryQuery.HasTag("public-api")

    /** Changed at or after [version]. */
    public fun changedSince(version: Long): EntryQuery = EntryQuery.VersionAtLeast(version)

    /** Everything. */
    public fun all(): EntryQuery = EntryQuery.All
}

/**
 * Query optimizer: flattens nested And/Or, removes All/None,
 * deduplicates identical leaves, pushes Not through And/Or
 * (De Morgan), cancels double negation, and orders conjuncts by
 * ascending selectivity so cheap selective tests run first.
 */
public object EntryQueryOptimizer {
    /** Optimized equivalent of [query]. */
    public fun optimize(query: EntryQuery): EntryQuery = when (query) {
        is EntryQuery.And -> optimizeAnd(query.parts)
        is EntryQuery.Or -> optimizeOr(query.parts)
        is EntryQuery.Not -> optimizeNot(query.inner)
        else -> query
    }

    private fun optimizeAnd(parts: List<EntryQuery>): EntryQuery {
        val flat = parts.flatMap { part ->
            val optimized = optimize(part)
            if (optimized is EntryQuery.And) optimized.parts else listOf(optimized)
        }
        if (flat.any { part -> part is EntryQuery.None }) return EntryQuery.None
        val kept = flat.filter { part -> part !is EntryQuery.All }
            .distinctBy { part -> part.describe() }
            .sortedBy { part -> part.selectivity() }
        return when (kept.size) {
            0 -> EntryQuery.All
            1 -> kept.first()
            else -> EntryQuery.And(kept)
        }
    }

    private fun optimizeOr(parts: List<EntryQuery>): EntryQuery {
        val flat = parts.flatMap { part ->
            val optimized = optimize(part)
            if (optimized is EntryQuery.Or) optimized.parts else listOf(optimized)
        }
        if (flat.any { part -> part is EntryQuery.All }) return EntryQuery.All
        val kept = flat.filter { part -> part !is EntryQuery.None }
            .distinctBy { part -> part.describe() }
            .sortedByDescending { part -> part.selectivity() }
        return when (kept.size) {
            0 -> EntryQuery.None
            1 -> kept.first()
            else -> EntryQuery.Or(kept)
        }
    }

    private fun optimizeNot(inner: EntryQuery): EntryQuery = when (val optimized = optimize(inner)) {
        is EntryQuery.All -> EntryQuery.None
        is EntryQuery.None -> EntryQuery.All
        is EntryQuery.Not -> optimized.inner
        is EntryQuery.And -> optimizeOr(optimized.parts.map { part -> EntryQuery.Not(part) })
        is EntryQuery.Or -> optimizeAnd(optimized.parts.map { part -> EntryQuery.Not(part) })
        else -> EntryQuery.Not(optimized)
    }

    /** Leaf count of [query]; a rough cost estimate. */
    public fun leafCount(query: EntryQuery): Int = when (query) {
        is EntryQuery.And -> query.parts.sumOf { part -> leafCount(part) }
        is EntryQuery.Or -> query.parts.sumOf { part -> leafCount(part) }
        is EntryQuery.Not -> leafCount(query.inner)
        else -> 1
    }

    /** Exact-key leaf inside a conjunction, for inverted-map routing. */
    public fun exactKeyLeaf(query: EntryQuery): String? = when (query) {
        is EntryQuery.KeyEquals -> query.key
        is EntryQuery.And -> query.parts.firstNotNullOfOrNull { part -> exactKeyLeaf(part) }
        else -> null
    }
}

/** Execution plan chosen for a query against a store. */
public enum class QueryPlanKind(public val label: String) {
    EXACT_KEY("Exact key via inverted map"),
    KEY_PREFIX("Key prefix scan over key set"),
    DOMAIN_BUCKET("Domain bucket scan"),
    DOCUMENT_BUCKET("Document bucket scan"),
    FULL_SCAN("Full scan"),
    EMPTY("Provably empty"),
    ;

    /** Stable wire name. */
    public val wireName: String get() = name.lowercase().replace('_', '-')
}

/** A query plus its chosen plan and estimated cost. */
public data class QueryPlan(
    public val query: EntryQuery,
    public val kind: QueryPlanKind,
    public val estimatedCandidates: Int,
    public val description: String,
)

/**
 * Query executor over a [TypedIndexStore]. Routes exact-key and
 * prefix conjuncts to the inverted map, domain/document conjuncts
 * to buckets, and everything else to a scan; results are sorted
 * and paged deterministically.
 */
public class EntryQueryExecutor(public val store: TypedIndexStore) {
    /** Plan [query] without executing it. */
    public fun plan(query: EntryQuery): QueryPlan {
        val optimized = EntryQueryOptimizer.optimize(query)
        val total = store.size
        val estimated = (total * optimized.selectivity()).toInt().coerceIn(0, total)
        val kind = when {
            optimized is EntryQuery.None -> QueryPlanKind.EMPTY
            EntryQueryOptimizer.exactKeyLeaf(optimized) != null -> QueryPlanKind.EXACT_KEY
            keyPrefixLeaf(optimized) != null -> QueryPlanKind.KEY_PREFIX
            inDocumentLeaf(optimized) != null -> QueryPlanKind.DOCUMENT_BUCKET
            inDomainLeaf(optimized) != null -> QueryPlanKind.DOMAIN_BUCKET
            else -> QueryPlanKind.FULL_SCAN
        }
        return QueryPlan(optimized, kind, estimated, "${kind.label}: ${optimized.describe()}")
    }

    /** Execute [query], sorted, optionally limited. */
    public fun execute(
        query: EntryQuery,
        sortOrder: IndexSortOrder = IndexSortOrder.KEY_ASC,
        limit: Int = Int.MAX_VALUE,
    ): List<IndexEntryRecord> {
        require(limit > 0) { "limit must be > 0" }
        val optimized = EntryQueryOptimizer.optimize(query)
        if (optimized is EntryQuery.None) return emptyList()
        val candidates = candidatesFor(optimized)
        return candidates
            .filter { entry -> optimized.matches(entry) }
            .sortedWith(sortOrder.comparator())
            .take(limit)
    }

    /** Execute and page. */
    public fun executePaged(
        query: EntryQuery,
        request: IndexPageRequest,
        sortOrder: IndexSortOrder = IndexSortOrder.KEY_ASC,
    ): IndexPage<IndexEntryRecord> = execute(query, sortOrder).indexPage(request)

    /** Count matches without materializing sorted results. */
    public fun count(query: EntryQuery): Int {
        val optimized = EntryQueryOptimizer.optimize(query)
        if (optimized is EntryQuery.None) return 0
        return candidatesFor(optimized).count { entry -> optimized.matches(entry) }
    }

    /** True when at least one entry matches. */
    public fun exists(query: EntryQuery): Boolean {
        val optimized = EntryQueryOptimizer.optimize(query)
        if (optimized is EntryQuery.None) return false
        return candidatesFor(optimized).any { entry -> optimized.matches(entry) }
    }

    /** First match in sort order, or null. */
    public fun first(query: EntryQuery, sortOrder: IndexSortOrder = IndexSortOrder.KEY_ASC): IndexEntryRecord? =
        execute(query, sortOrder, limit = 1).firstOrNull()

    /** Group matches by kind with counts. */
    public fun groupByKind(query: EntryQuery): Map<String, List<IndexEntryRecord>> =
        execute(query).groupBy { entry -> entry.kind }

    /** Group matches by document. */
    public fun groupByDocument(query: EntryQuery): Map<IndexDocumentId, List<IndexEntryRecord>> =
        execute(query).groupBy { entry -> entry.documentId }

    /** Group matches by domain. */
    public fun groupByDomain(query: EntryQuery): Map<IndexDomain, List<IndexEntryRecord>> =
        execute(query).groupBy { entry -> entry.domain }

    /** Distinct keys of matches, sorted. */
    public fun distinctKeys(query: EntryQuery): List<String> =
        execute(query).map { entry -> entry.key }.distinct().sorted()

    /** Facet counts: kind to count, descending. */
    public fun kindFacets(query: EntryQuery): List<Pair<String, Int>> =
        execute(query).groupingBy { entry -> entry.kind }.eachCount().entries
            .sortedWith(
                compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }
                    .thenBy { entry -> entry.key },
            )
            .map { entry -> entry.key to entry.value }

    /** Facet counts: tag to count, descending. */
    public fun tagFacets(query: EntryQuery): List<Pair<String, Int>> = execute(query).flatMap { entry -> entry.tags }
        .groupingBy { tag -> tag }.eachCount().entries
        .sortedWith(
            compareByDescending<Map.Entry<String, Int>> { entry -> entry.value }
                .thenBy { entry -> entry.key },
        )
        .map { entry -> entry.key to entry.value }

    private fun candidatesFor(query: EntryQuery): List<IndexEntryRecord> {
        val exactKey = EntryQueryOptimizer.exactKeyLeaf(query)
        if (exactKey != null) return store.byKey(exactKey)
        val prefix = keyPrefixLeaf(query)
        if (prefix != null && query is EntryQuery.And) {
            return store.byKeyPrefix(prefix.prefix, prefix.ignoreCase, limit = Int.MAX_VALUE)
        }
        val document = inDocumentLeaf(query)
        if (document != null && query is EntryQuery.And) return store.byDocument(document.documentId)
        val domain = inDomainLeaf(query)
        if (domain != null && query is EntryQuery.And) return store.byDomain(domain.domain)
        return store.all()
    }

    private fun keyPrefixLeaf(query: EntryQuery): EntryQuery.KeyPrefix? = when (query) {
        is EntryQuery.KeyPrefix -> query
        is EntryQuery.And -> query.parts.firstNotNullOfOrNull { part -> keyPrefixLeaf(part) }
        else -> null
    }

    private fun inDocumentLeaf(query: EntryQuery): EntryQuery.InDocument? = when (query) {
        is EntryQuery.InDocument -> query
        is EntryQuery.And -> query.parts.firstNotNullOfOrNull { part -> inDocumentLeaf(part) }
        else -> null
    }

    private fun inDomainLeaf(query: EntryQuery): EntryQuery.InDomain? = when (query) {
        is EntryQuery.InDomain -> query
        is EntryQuery.And -> query.parts.firstNotNullOfOrNull { part -> inDomainLeaf(part) }
        else -> null
    }
}

/**
 * Text form of queries for logs, saved searches, and CLI input:
 * `domain=symbol AND kind=composable AND name^Prev`, with `NOT`
 * and parentheses. Parsing is intentionally small and strict.
 */
public object EntryQueryText {
    /** Parse [text] into a query; throws on malformed input. */
    public fun parse(text: String): EntryQuery {
        val tokens = tokenize(text)
        require(tokens.isNotEmpty()) { "query text must not be empty" }
        val parser = Parser(tokens)
        val query = parser.parseOr()
        require(parser.atEnd()) { "trailing tokens in query: $text" }
        return EntryQueryOptimizer.optimize(query)
    }

    private fun isTokenChar(ch: Char): Boolean = !ch.isWhitespace() && ch != '(' && ch != ')'

    private fun tokenize(text: String): List<String> {
        val tokens = mutableListOf<String>()
        var index = 0
        while (index < text.length) {
            val ch = text[index]
            when {
                ch.isWhitespace() -> index++
                ch == '(' || ch == ')' -> {
                    tokens += ch.toString()
                    index++
                }
                else -> {
                    var end = index
                    while (end < text.length && isTokenChar(text[end])) {
                        end++
                    }
                    tokens += text.substring(index, end)
                    index = end
                }
            }
        }
        return tokens
    }

    private class Parser(private val tokens: List<String>) {
        private var position = 0

        fun atEnd(): Boolean = position >= tokens.size

        fun parseOr(): EntryQuery {
            var left = parseAnd()
            while (peek() == "OR") {
                position++
                left = left or parseAnd()
            }
            return left
        }

        fun parseAnd(): EntryQuery {
            var left = parseUnary()
            while (peek() == "AND") {
                position++
                left = left and parseUnary()
            }
            return left
        }

        private fun parseUnary(): EntryQuery = when (val token = next()) {
            "NOT" -> EntryQuery.Not(parseUnary())
            "(" -> {
                val inner = parseOr()
                require(next() == ")") { "expected closing parenthesis" }
                inner
            }
            null -> error("unexpected end of query")
            else -> leaf(token)
        }

        private fun peek(): String? = tokens.getOrNull(position)

        private fun next(): String? = tokens.getOrNull(position++)

        private fun leaf(token: String): EntryQuery = when {
            token == "all" -> EntryQuery.All
            token == "none" -> EntryQuery.None
            token.startsWith("key=") -> EntryQuery.KeyEquals(token.removePrefix("key="))
            token.startsWith("key^") -> EntryQuery.KeyPrefix(token.removePrefix("key^"))
            token.startsWith("name=") -> EntryQuery.NameEquals(token.removePrefix("name="))
            token.startsWith("name^") -> EntryQuery.NamePrefix(token.removePrefix("name^"))
            token.startsWith("kind=") -> EntryQuery.OfKind(token.removePrefix("kind="))
            token.startsWith("tag:") -> EntryQuery.HasTag(token.removePrefix("tag:"))
            token.startsWith("domain=") -> {
                val domain = IndexDomain.byWireName(token.removePrefix("domain="))
                    ?: error("unknown domain in token: $token")
                EntryQuery.InDomain(domain)
            }
            token.startsWith("doc=") -> EntryQuery.InDocument(IndexDocumentId(token.removePrefix("doc=")))
            token.startsWith("folder^") -> EntryQuery.InFolder(token.removePrefix("folder^"))
            token.startsWith("text~") -> EntryQuery.TextContains(token.removePrefix("text~"))
            token.startsWith("version>=") -> EntryQuery.VersionAtLeast(
                token.removePrefix("version>=").toLongOrNull() ?: error("bad version in token: $token"),
            )
            else -> EntryQuery.TextContains(token)
        }
    }
}
