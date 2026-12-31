package dev.rotalexdev.anything.preview.platform.expansion.completion.session

/*
 * Completion session state: paging, selection and refinement.
 *
 * A session owns the current candidate list; typing refines it without
 * re-querying contributors, and selection wraps deterministically.
 */

import dev.rotalexdev.anything.preview.platform.expansion.completion.core.CompletionRequest
import dev.rotalexdev.anything.preview.platform.expansion.completion.core.ScoredEntry
import dev.rotalexdev.anything.preview.platform.expansion.completion.ranking.FuzzyMatcher

/** Session lifecycle states. */
public enum class SessionState {
    IDLE,
    LOADING,
    SHOWING,
    ACCEPTED,
    DISMISSED,
}

/** One completion popup session. */
public class CompletionSession(private val pageSize: Int = 10) {
    private var entries: List<ScoredEntry> = emptyList()
    private var selectedIndex: Int = 0
    private var state: SessionState = SessionState.IDLE
    private var request: CompletionRequest? = null

    init {
        require(pageSize > 0) { "pageSize must be > 0" }
    }

    public fun open(request: CompletionRequest, candidates: List<ScoredEntry>) {
        this.request = request
        entries = candidates
        selectedIndex = 0
        state = if (candidates.isEmpty()) SessionState.IDLE else SessionState.SHOWING
    }

    public fun state(): SessionState = state

    public fun isShowing(): Boolean = state == SessionState.SHOWING

    public fun size(): Int = entries.size

    public fun selected(): ScoredEntry? = entries.getOrNull(selectedIndex)

    public fun selectedIndex(): Int = selectedIndex

    public fun moveDown(): ScoredEntry? {
        if (entries.isEmpty()) return null
        selectedIndex = (selectedIndex + 1) % entries.size
        return selected()
    }

    public fun moveUp(): ScoredEntry? {
        if (entries.isEmpty()) return null
        selectedIndex = (selectedIndex - 1 + entries.size) % entries.size
        return selected()
    }

    public fun pageDown(): ScoredEntry? {
        if (entries.isEmpty()) return null
        selectedIndex = minOf(selectedIndex + pageSize, entries.lastIndex)
        return selected()
    }

    public fun pageUp(): ScoredEntry? {
        if (entries.isEmpty()) return null
        selectedIndex = maxOf(selectedIndex - pageSize, 0)
        return selected()
    }

    public fun select(index: Int): ScoredEntry? {
        if (index !in entries.indices) return null
        selectedIndex = index
        return selected()
    }

    /** Visible page containing the selection. */
    public fun visiblePage(): List<ScoredEntry> {
        if (entries.isEmpty()) return emptyList()
        val pageStart = (selectedIndex / pageSize) * pageSize
        return entries.subList(pageStart, minOf(pageStart + pageSize, entries.size))
    }

    public fun pageCount(): Int = if (entries.isEmpty()) 0 else (entries.size + pageSize - 1) / pageSize

    /** Refines candidates by a longer prefix without re-querying. */
    public fun refine(newPrefix: String): Int {
        entries = entries.filter { FuzzyMatcher.matches(it.entry.filterText(), newPrefix) }
        selectedIndex = 0
        state = if (entries.isEmpty()) SessionState.IDLE else SessionState.SHOWING
        return entries.size
    }

    public fun accept(): ScoredEntry? {
        val chosen = selected()
        state = if (chosen == null) SessionState.DISMISSED else SessionState.ACCEPTED
        return chosen
    }

    public fun dismiss() {
        state = SessionState.DISMISSED
        entries = emptyList()
        selectedIndex = 0
    }

    public fun currentRequest(): CompletionRequest? = request

    public fun labels(): List<String> = entries.map { it.entry.label }
}

/** Groups scored entries by kind for sectioned popups. */
public object EntryGrouping {
    public fun byKind(entries: List<ScoredEntry>): Map<String, List<ScoredEntry>> =
        entries.groupBy { it.entry.kind.label }

    public fun bySource(entries: List<ScoredEntry>): Map<String, List<ScoredEntry>> =
        entries.groupBy { it.entry.source }

    public fun firstLetterGroups(entries: List<ScoredEntry>): Map<Char, List<ScoredEntry>> =
        entries.groupBy { it.entry.label.first().uppercaseChar() }

    public fun sectionTitles(entries: List<ScoredEntry>): List<String> = byKind(entries).keys.sorted()
}

/** Renders entry documentation as plain text or markdown. */
public object DocumentationRenderer {
    public fun plain(entry: ScoredEntry): String {
        val item = entry.entry
        val lines = ArrayList<String>()
        lines.add(item.label + " [" + item.kind.label + "]")
        if (item.detail.isNotBlank()) lines.add(item.detail)
        if (item.documentation.isNotBlank() && item.documentation != item.detail) {
            lines.add(item.documentation)
        }
        lines.add("source: " + item.source)
        return lines.joinToString("\n")
    }

    public fun markdown(entry: ScoredEntry): String {
        val item = entry.entry
        val builder = StringBuilder()
        builder.append("**").append(item.label).append("**")
        builder.append(" _").append(item.kind.label).append("_\n\n")
        if (item.detail.isNotBlank()) builder.append(item.detail).append("\n\n")
        if (item.documentation.isNotBlank() && item.documentation != item.detail) {
            builder.append(item.documentation).append("\n")
        }
        return builder.toString().trimEnd()
    }

    /** First sentence of the documentation, for compact popups. */
    public fun summary(entry: ScoredEntry, maxLength: Int = 80): String {
        val text = entry.entry.documentation.ifBlank { entry.entry.detail }
        val firstSentence = text.substringBefore(". ").trim()
        return if (firstSentence.length <= maxLength) {
            firstSentence
        } else {
            firstSentence.take(maxLength - 1) + "…"
        }
    }
}

/**
 * Session key Down: move selection down.
 * Returns the newly selected entry, or null when none applies.
 */
public object DownSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.moveDown()

    public const val DESCRIPTION: String = "Down: move selection down"
}

/**
 * Session key Up: move selection up.
 * Returns the newly selected entry, or null when none applies.
 */
public object UpSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.moveUp()

    public const val DESCRIPTION: String = "Up: move selection up"
}

/**
 * Session key PageDown: move selection a page down.
 * Returns the newly selected entry, or null when none applies.
 */
public object PageDownSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.pageDown()

    public const val DESCRIPTION: String = "PageDown: move selection a page down"
}

/**
 * Session key PageUp: move selection a page up.
 * Returns the newly selected entry, or null when none applies.
 */
public object PageUpSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.pageUp()

    public const val DESCRIPTION: String = "PageUp: move selection a page up"
}

/**
 * Session key Accept: accept the selected entry.
 * Returns the newly selected entry, or null when none applies.
 */
public object AcceptSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.accept()

    public const val DESCRIPTION: String = "Accept: accept the selected entry"
}

/**
 * Session key Dismiss: dismiss the popup.
 * Returns the newly selected entry, or null when none applies.
 */
public object DismissSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.dismiss().let { null }

    public const val DESCRIPTION: String = "Dismiss: dismiss the popup"
}

/**
 * Session key First: jump to the first entry.
 * Returns the newly selected entry, or null when none applies.
 */
public object FirstSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.select(0)

    public const val DESCRIPTION: String = "First: jump to the first entry"
}

/**
 * Session key Last: jump to the last entry.
 * Returns the newly selected entry, or null when none applies.
 */
public object LastSessionKey {
    public fun apply(session: CompletionSession): ScoredEntry? = session.select(session.size() - 1)

    public const val DESCRIPTION: String = "Last: jump to the last entry"
}
