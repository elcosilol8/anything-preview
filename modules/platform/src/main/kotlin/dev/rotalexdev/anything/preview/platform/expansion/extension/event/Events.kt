package dev.rotalexdev.anything.preview.platform.expansion.extension.event

/*
 * Extension event bus with typed topics, filters and replay.
 *
 * Events are values; subscribers declare topic patterns (`editor.*`) and
 * optional filters. The bus keeps a bounded journal so late subscribers
 * can replay what they missed.
 */

import dev.rotalexdev.anything.preview.platform.expansion.extension.core.ExtensionDomain

/** One event published by the host or an extension. */
public data class ExtensionEvent(
    public val topic: String,
    public val sourceId: String,
    public val payload: Map<String, String> = emptyMap(),
    public val atMillis: Long = 0L,
) {
    init {
        require(topic.isNotBlank()) { "topic must not be blank" }
    }

    public fun domain(): ExtensionDomain? {
        val head = topic.substringBefore('.').uppercase()
        return ExtensionDomain.entries.firstOrNull { it.name == head }
    }

    public fun matchesPattern(pattern: String): Boolean = when {
        pattern == "*" -> true
        pattern.endsWith(".*") -> topic.startsWith(pattern.dropLast(1))
        else -> pattern == topic
    }

    public fun summary(): String = topic + " from " + sourceId +
        if (payload.isEmpty()) "" else " " + payload
}

/** Subscriber callback; failures are contained by the bus. */
public fun interface ExtensionEventListener {
    public fun onEvent(event: ExtensionEvent)
}

/** Subscription handle. */
public data class Subscription(public val id: Int, public val pattern: String, public val ownerId: String)

/** Topic-pattern event bus with a bounded replay journal. */
public class ExtensionEventBus(private val journalCapacity: Int = 256) {
    private data class Entry(
        val subscription: Subscription,
        val listener: ExtensionEventListener,
        val filter: (ExtensionEvent) -> Boolean,
    )

    private val entries = ArrayList<Entry>()
    private val journal = ArrayDeque<ExtensionEvent>()
    private var nextId = 1
    private var listenerFailures = 0
    private var published = 0L

    init {
        require(journalCapacity > 0) { "journalCapacity must be > 0" }
    }

    public fun subscribe(ownerId: String, pattern: String, listener: ExtensionEventListener): Subscription =
        subscribe(ownerId, pattern, { true }, listener)

    public fun subscribe(
        ownerId: String,
        pattern: String,
        filter: (ExtensionEvent) -> Boolean,
        listener: ExtensionEventListener,
    ): Subscription {
        val subscription = Subscription(nextId++, pattern, ownerId)
        entries.add(Entry(subscription, listener, filter))
        return subscription
    }

    public fun unsubscribe(subscription: Subscription): Boolean =
        entries.removeAll { it.subscription.id == subscription.id }

    public fun unsubscribeAll(ownerId: String): Int {
        val before = entries.size
        entries.removeAll { it.subscription.ownerId == ownerId }
        return before - entries.size
    }

    /** Publishes to matching subscribers; returns how many were notified. */
    public fun publish(event: ExtensionEvent): Int {
        published++
        journal.addLast(event)
        while (journal.size > journalCapacity) journal.removeFirst()
        var notified = 0
        for (entry in entries.toList()) {
            if (event.matchesPattern(entry.subscription.pattern) && safeFilter(entry, event)) {
                try {
                    entry.listener.onEvent(event)
                    notified++
                } catch (t: Throwable) {
                    if (t is VirtualMachineError) throw t
                    listenerFailures++
                }
            }
        }
        return notified
    }

    private fun safeFilter(entry: Entry, event: ExtensionEvent): Boolean = try {
        entry.filter(event)
    } catch (t: Throwable) {
        if (t is VirtualMachineError) throw t
        listenerFailures++
        false
    }

    /** Replays journal events matching [pattern] to [listener]. */
    public fun replay(pattern: String, listener: ExtensionEventListener): Int {
        var count = 0
        for (event in journal) {
            if (event.matchesPattern(pattern)) {
                listener.onEvent(event)
                count++
            }
        }
        return count
    }

    public fun journal(): List<ExtensionEvent> = journal.toList()

    public fun journalFor(pattern: String): List<ExtensionEvent> = journal.filter { it.matchesPattern(pattern) }

    public fun subscriberCount(): Int = entries.size

    public fun publishedCount(): Long = published

    public fun listenerFailureCount(): Int = listenerFailures

    public fun topicsSeen(): Set<String> = journal.map { it.topic }.toSet()
}

/**
 * Topic `editor.documentOpened`: a document was opened.
 * Helpers build and recognise these events without string typos.
 */
public object EditorDocumentOpenedTopic {
    public const val TOPIC: String = "editor.documentOpened"
    public const val PATTERN: String = "editor.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a document was opened"
}

/**
 * Topic `editor.documentSaved`: a document was saved.
 * Helpers build and recognise these events without string typos.
 */
public object EditorDocumentSavedTopic {
    public const val TOPIC: String = "editor.documentSaved"
    public const val PATTERN: String = "editor.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a document was saved"
}

/**
 * Topic `editor.selectionChanged`: the selection changed.
 * Helpers build and recognise these events without string typos.
 */
public object EditorSelectionChangedTopic {
    public const val TOPIC: String = "editor.selectionChanged"
    public const val PATTERN: String = "editor.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": the selection changed"
}

/**
 * Topic `editor.caretMoved`: the caret moved.
 * Helpers build and recognise these events without string typos.
 */
public object EditorCaretMovedTopic {
    public const val TOPIC: String = "editor.caretMoved"
    public const val PATTERN: String = "editor.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": the caret moved"
}

/**
 * Topic `preview.renderStarted`: preview rendering started.
 * Helpers build and recognise these events without string typos.
 */
public object PreviewRenderStartedTopic {
    public const val TOPIC: String = "preview.renderStarted"
    public const val PATTERN: String = "preview.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": preview rendering started"
}

/**
 * Topic `preview.renderFinished`: preview rendering finished.
 * Helpers build and recognise these events without string typos.
 */
public object PreviewRenderFinishedTopic {
    public const val TOPIC: String = "preview.renderFinished"
    public const val PATTERN: String = "preview.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": preview rendering finished"
}

/**
 * Topic `preview.renderFailed`: preview rendering failed.
 * Helpers build and recognise these events without string typos.
 */
public object PreviewRenderFailedTopic {
    public const val TOPIC: String = "preview.renderFailed"
    public const val PATTERN: String = "preview.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": preview rendering failed"
}

/**
 * Topic `preview.deviceChanged`: preview device changed.
 * Helpers build and recognise these events without string typos.
 */
public object PreviewDeviceChangedTopic {
    public const val TOPIC: String = "preview.deviceChanged"
    public const val PATTERN: String = "preview.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": preview device changed"
}

/**
 * Topic `language.diagnosticsChanged`: diagnostics changed.
 * Helpers build and recognise these events without string typos.
 */
public object LanguageDiagnosticsChangedTopic {
    public const val TOPIC: String = "language.diagnosticsChanged"
    public const val PATTERN: String = "language.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": diagnostics changed"
}

/**
 * Topic `language.symbolsIndexed`: symbols were indexed.
 * Helpers build and recognise these events without string typos.
 */
public object LanguageSymbolsIndexedTopic {
    public const val TOPIC: String = "language.symbolsIndexed"
    public const val PATTERN: String = "language.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": symbols were indexed"
}

/**
 * Topic `build.taskStarted`: a build task started.
 * Helpers build and recognise these events without string typos.
 */
public object BuildTaskStartedTopic {
    public const val TOPIC: String = "build.taskStarted"
    public const val PATTERN: String = "build.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a build task started"
}

/**
 * Topic `build.taskFinished`: a build task finished.
 * Helpers build and recognise these events without string typos.
 */
public object BuildTaskFinishedTopic {
    public const val TOPIC: String = "build.taskFinished"
    public const val PATTERN: String = "build.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a build task finished"
}

/**
 * Topic `vcs.branchChanged`: the current branch changed.
 * Helpers build and recognise these events without string typos.
 */
public object VcsBranchChangedTopic {
    public const val TOPIC: String = "vcs.branchChanged"
    public const val PATTERN: String = "vcs.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": the current branch changed"
}

/**
 * Topic `vcs.statusChanged`: vcs status changed.
 * Helpers build and recognise these events without string typos.
 */
public object VcsStatusChangedTopic {
    public const val TOPIC: String = "vcs.statusChanged"
    public const val PATTERN: String = "vcs.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": vcs status changed"
}

/**
 * Topic `debug.sessionStarted`: a debug session started.
 * Helpers build and recognise these events without string typos.
 */
public object DebugSessionStartedTopic {
    public const val TOPIC: String = "debug.sessionStarted"
    public const val PATTERN: String = "debug.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a debug session started"
}

/**
 * Topic `debug.breakpointHit`: a breakpoint was hit.
 * Helpers build and recognise these events without string typos.
 */
public object DebugBreakpointHitTopic {
    public const val TOPIC: String = "debug.breakpointHit"
    public const val PATTERN: String = "debug.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a breakpoint was hit"
}

/**
 * Topic `test.runFinished`: a test run finished.
 * Helpers build and recognise these events without string typos.
 */
public object TestRunFinishedTopic {
    public const val TOPIC: String = "test.runFinished"
    public const val PATTERN: String = "test.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a test run finished"
}

/**
 * Topic `ui.themeChanged`: the theme changed.
 * Helpers build and recognise these events without string typos.
 */
public object UiThemeChangedTopic {
    public const val TOPIC: String = "ui.themeChanged"
    public const val PATTERN: String = "ui.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": the theme changed"
}

/**
 * Topic `ui.viewVisibilityChanged`: a view changed visibility.
 * Helpers build and recognise these events without string typos.
 */
public object UiViewVisibilityChangedTopic {
    public const val TOPIC: String = "ui.viewVisibilityChanged"
    public const val PATTERN: String = "ui.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": a view changed visibility"
}

/**
 * Topic `workspace.foldersChanged`: workspace folders changed.
 * Helpers build and recognise these events without string typos.
 */
public object WorkspaceFoldersChangedTopic {
    public const val TOPIC: String = "workspace.foldersChanged"
    public const val PATTERN: String = "workspace.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": workspace folders changed"
}

/**
 * Topic `workspace.trustChanged`: workspace trust changed.
 * Helpers build and recognise these events without string typos.
 */
public object WorkspaceTrustChangedTopic {
    public const val TOPIC: String = "workspace.trustChanged"
    public const val PATTERN: String = "workspace.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": workspace trust changed"
}

/**
 * Topic `extension.activated`: an extension activated.
 * Helpers build and recognise these events without string typos.
 */
public object ExtensionActivatedTopic {
    public const val TOPIC: String = "extension.activated"
    public const val PATTERN: String = "extension.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": an extension activated"
}

/**
 * Topic `extension.deactivated`: an extension deactivated.
 * Helpers build and recognise these events without string typos.
 */
public object ExtensionDeactivatedTopic {
    public const val TOPIC: String = "extension.deactivated"
    public const val PATTERN: String = "extension.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": an extension deactivated"
}

/**
 * Topic `extension.quarantined`: an extension was quarantined.
 * Helpers build and recognise these events without string typos.
 */
public object ExtensionQuarantinedTopic {
    public const val TOPIC: String = "extension.quarantined"
    public const val PATTERN: String = "extension.*"

    public fun event(
        sourceId: String,
        payload: Map<String, String> = emptyMap(),
        atMillis: Long = 0L,
    ): ExtensionEvent = ExtensionEvent(TOPIC, sourceId, payload, atMillis)

    public fun matches(event: ExtensionEvent): Boolean = event.topic == TOPIC

    public fun filter(events: List<ExtensionEvent>): List<ExtensionEvent> = events.filter { matches(it) }

    public fun latest(events: List<ExtensionEvent>): ExtensionEvent? = filter(events).maxByOrNull { it.atMillis }

    public fun describe(): String = TOPIC + ": an extension was quarantined"
}
