package dev.rotalexdev.anything.preview.app

import dev.rotalexdev.anything.preview.compose.ComposePreviewSession
import dev.rotalexdev.anything.preview.compose.PreviewResult as ComposeResult
import dev.rotalexdev.anything.preview.compose.UiNode as ComposeNode
import dev.rotalexdev.anything.preview.xml.PreviewResult as XmlResult
import dev.rotalexdev.anything.preview.xml.UiNode as XmlNode
import dev.rotalexdev.anything.preview.xml.countNodes
import dev.rotalexdev.anything.preview.xml.preview

/** Outcome of one Compose evaluation, ready to render. */
public sealed interface ComposeOutcome {
    public val dump: String
    public val diagnostics: List<String>
    public val stepsUsed: Long

    public data class Success(
        public val root: ComposeNode,
        public val nodeCount: Int,
        public val actionIds: List<String>,
        override val dump: String,
        override val diagnostics: List<String>,
        override val stepsUsed: Long,
    ) : ComposeOutcome

    public data class Failure(
        public val message: String,
        override val dump: String,
        override val diagnostics: List<String>,
        override val stepsUsed: Long,
    ) : ComposeOutcome
}

/** Outcome of one XML layout interpretation, ready to render. */
public sealed interface XmlOutcome {
    public val dump: String
    public val diagnostics: List<String>

    public data class Success(
        public val root: XmlNode,
        public val nodeCount: Int,
        override val dump: String,
        override val diagnostics: List<String>,
    ) : XmlOutcome

    public data class Failure(override val dump: String, override val diagnostics: List<String>) : XmlOutcome
}

/**
 * Stateful facade over the core preview APIs. The Compose session is kept
 * alive so click dispatch preserves `remember` state, exactly like a real
 * preview surface; XML previews are one-shot through the `preview { }` DSL.
 * Not thread-safe: drive it from the UI thread.
 */
public class PreviewStudio {
    private var session = ComposePreviewSession()

    public fun evaluateCompose(source: String): ComposeOutcome = session.evaluate(source).toOutcome()

    /** Dispatches a click action id from the last successful tree. */
    public fun dispatchClick(actionId: String): ComposeOutcome = session.dispatchClick(actionId).toOutcome()

    /** Drops `remember` state and re-evaluates [source] from scratch. */
    public fun resetCompose(source: String): ComposeOutcome {
        session = ComposePreviewSession()
        return evaluateCompose(source)
    }

    public fun evaluateXml(source: String): XmlOutcome {
        val result = preview {
            viewport(360, 640)
            xml(source)
        }
        return when (result) {
            is XmlResult.Success -> XmlOutcome.Success(
                root = result.value.root,
                nodeCount = result.value.root.countNodes(),
                dump = result.value.dump(),
                diagnostics = result.diagnostics.map { it.toString() },
            )

            is XmlResult.Failure -> XmlOutcome.Failure(
                dump = result.diagnostics.joinToString("\n") { it.toString() },
                diagnostics = result.diagnostics.map { it.toString() },
            )
        }
    }

    private fun ComposeResult.toOutcome(): ComposeOutcome = when (this) {
        is ComposeResult.Success -> ComposeOutcome.Success(
            root = root,
            nodeCount = root.count(),
            actionIds = actionIds,
            dump = dump(),
            diagnostics = diagnostics,
            stepsUsed = stepsUsed,
        )

        is ComposeResult.Failure -> ComposeOutcome.Failure(
            message = error.message,
            dump = dump(),
            diagnostics = diagnostics,
            stepsUsed = stepsUsed,
        )
    }
}
