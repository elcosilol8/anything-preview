package dev.rotalexdev.anything.preview.platform.expansion.completion.index

/*
 * Symbol index for fast prefix completion over large catalogs.
 *
 * A trie keyed by lowercase label characters; lookup walks the prefix and
 * collects the subtree, so cost tracks matches rather than catalog size.
 */

import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CatalogEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.EntryContributor
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ItemKind

/** Trie node; children keyed by next character. */
public class TrieNode {
    public val children: MutableMap<Char, TrieNode> = LinkedHashMap()
    public val entries: MutableList<CatalogEntry> = ArrayList()
    public var subtreeCount: Int = 0
}

/** Prefix index over catalog entries. */
public class SymbolIndex {
    private val root = TrieNode()
    private var size = 0

    public fun add(entry: CatalogEntry) {
        var node = root
        node.subtreeCount++
        for (ch in entry.label.lowercase()) {
            node = node.children.getOrPut(ch) { TrieNode() }
            node.subtreeCount++
        }
        node.entries.add(entry)
        size++
    }

    public fun addAll(entries: Collection<CatalogEntry>) {
        for (entry in entries) add(entry)
    }

    public fun size(): Int = size

    /** Entries whose label starts with [prefix], case-insensitive. */
    public fun withPrefix(prefix: String, limit: Int = 200): List<CatalogEntry> {
        require(limit > 0) { "limit must be > 0" }
        var node = root
        for (ch in prefix.lowercase()) {
            node = node.children[ch] ?: return emptyList()
        }
        val result = ArrayList<CatalogEntry>()
        collect(node, result, limit)
        return result
    }

    private fun collect(node: TrieNode, out: MutableList<CatalogEntry>, limit: Int) {
        if (out.size >= limit) return
        out.addAll(node.entries.take(limit - out.size))
        for (child in node.children.values) {
            if (out.size >= limit) return
            collect(child, out, limit)
        }
    }

    public fun exact(label: String): List<CatalogEntry> {
        var node = root
        for (ch in label.lowercase()) {
            node = node.children[ch] ?: return emptyList()
        }
        return node.entries.filter { it.label.equals(label, ignoreCase = true) }
    }

    public fun contains(label: String): Boolean = exact(label).isNotEmpty()

    /** Longest common prefix of all labels starting with [prefix]. */
    public fun commonPrefix(prefix: String): String {
        var node = root
        for (ch in prefix.lowercase()) {
            node = node.children[ch] ?: return prefix
        }
        val builder = StringBuilder(prefix.lowercase())
        while (node.entries.isEmpty() && node.children.size == 1) {
            val (ch, child) = node.children.entries.first()
            builder.append(ch)
            node = child
        }
        return builder.toString()
    }

    public fun countWithPrefix(prefix: String): Int {
        var node = root
        for (ch in prefix.lowercase()) {
            node = node.children[ch] ?: return 0
        }
        return node.subtreeCount - node.entries.size + node.entries.size
    }

    public fun kindsWithPrefix(prefix: String): Set<ItemKind> = withPrefix(prefix, limit = 1000).map { it.kind }.toSet()

    public fun clear() {
        root.children.clear()
        root.entries.clear()
        root.subtreeCount = 0
        size = 0
    }
}

/** Contributor backed by a [SymbolIndex], querying by typed prefix. */
public class IndexedContributor(private val index: SymbolIndex, private val limit: Int = 200) : EntryContributor {
    override fun contribute(request: CompletionRequest): List<CatalogEntry> = index.withPrefix(request.prefix(), limit)

    public fun describe(): String = "indexed: " + index.size() + " symbols"
}

/** Builds an index from several catalogs, de-duplicated by label+source. */
public object SymbolIndexBuilder {
    public fun build(catalogs: List<List<CatalogEntry>>): SymbolIndex {
        val index = SymbolIndex()
        val seen = HashSet<String>()
        for (catalog in catalogs) {
            for (entry in catalog) {
                if (seen.add(entry.label + "|" + entry.source)) index.add(entry)
            }
        }
        return index
    }

    public fun buildFrom(vararg catalogs: List<CatalogEntry>): SymbolIndex = build(catalogs.toList())
}

/**
 * Filter KeywordOnly: only keywords survive.
 * Pure predicate plus list application.
 */
public object KeywordOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.kind == ItemKind.KEYWORD

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "KeywordOnly: only keywords survive"
}

/**
 * Filter TypeOnly: only types survive.
 * Pure predicate plus list application.
 */
public object TypeOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean =
        entry.kind == ItemKind.CLASS || entry.kind == ItemKind.INTERFACE || entry.kind == ItemKind.ENUM

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "TypeOnly: only types survive"
}

/**
 * Filter CallableOnly: only callables survive.
 * Pure predicate plus list application.
 */
public object CallableOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean =
        entry.kind == ItemKind.FUNCTION || entry.kind == ItemKind.METHOD || entry.kind == ItemKind.CONSTRUCTOR

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "CallableOnly: only callables survive"
}

/**
 * Filter MemberOnly: only members survive.
 * Pure predicate plus list application.
 */
public object MemberOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean =
        entry.kind == ItemKind.PROPERTY || entry.kind == ItemKind.FIELD || entry.kind == ItemKind.METHOD

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "MemberOnly: only members survive"
}

/**
 * Filter SnippetOnly: only snippets survive.
 * Pure predicate plus list application.
 */
public object SnippetOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.kind == ItemKind.SNIPPET

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "SnippetOnly: only snippets survive"
}

/**
 * Filter ElementOnly: only elements survive.
 * Pure predicate plus list application.
 */
public object ElementOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.kind == ItemKind.ELEMENT

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "ElementOnly: only elements survive"
}

/**
 * Filter AttributeOnly: only attributes survive.
 * Pure predicate plus list application.
 */
public object AttributeOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.kind == ItemKind.ATTRIBUTE

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "AttributeOnly: only attributes survive"
}

/**
 * Filter ResourceOnly: only resources survive.
 * Pure predicate plus list application.
 */
public object ResourceOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.kind == ItemKind.RESOURCE

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "ResourceOnly: only resources survive"
}

/**
 * Filter NoText: plain text words are dropped.
 * Pure predicate plus list application.
 */
public object NoTextFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.kind != ItemKind.TEXT

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "NoText: plain text words are dropped"
}

/**
 * Filter NoDeprecated: deprecated entries are dropped.
 * Pure predicate plus list application.
 */
public object NoDeprecatedFilter {
    public fun accepts(entry: CatalogEntry): Boolean = !entry.detail.lowercase().contains("deprecated")

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "NoDeprecated: deprecated entries are dropped"
}

/**
 * Filter DocumentedOnly: only documented entries survive.
 * Pure predicate plus list application.
 */
public object DocumentedOnlyFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.documentation.isNotBlank()

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "DocumentedOnly: only documented entries survive"
}

/**
 * Filter ShortLabel: labels over 24 chars are dropped.
 * Pure predicate plus list application.
 */
public object ShortLabelFilter {
    public fun accepts(entry: CatalogEntry): Boolean = entry.label.length <= 24

    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { accepts(it) }

    public fun rejected(entries: List<CatalogEntry>): List<CatalogEntry> = entries.filter { !accepts(it) }

    public const val DESCRIPTION: String = "ShortLabel: labels over 24 chars are dropped"
}

/** Composes filters conjunctively. */
public class FilterChain(private val predicates: List<(CatalogEntry) -> Boolean>) {
    public fun apply(entries: List<CatalogEntry>): List<CatalogEntry> =
        entries.filter { entry -> predicates.all { it(entry) } }

    public fun accepts(entry: CatalogEntry): Boolean = predicates.all { it(entry) }

    public fun size(): Int = predicates.size
}
