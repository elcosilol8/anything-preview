package dev.rotalexdev.anything.preview.unified.ir

/**
 * Facts about one evaluation that hosts and coverage tooling need regardless
 * of which frontend produced the tree.
 *
 * [frontendId] is a plain string for the same reason as
 * [Diagnostic.frontendId]: the IR does not depend on the SPI package.
 * [steps] is the deterministic work counter the frontend charged against
 * the request budget (0 when the frontend does not meter). [actionIds] are
 * the dispatchable actions of the resulting tree, in document order —
 * normally `root.actionIds()`.
 */
public data class PreviewMeta(
    public val frontendId: String,
    public val steps: Long = 0L,
    public val actionIds: List<String> = emptyList(),
) {
    init {
        require(frontendId.isNotBlank()) { "PreviewMeta frontendId must not be blank" }
        require(steps >= 0L) { "PreviewMeta steps must be >= 0, was $steps" }
    }
}

/**
 * The single result type of every frontend evaluation, replacing the
 * duplicated `PreviewResult` of the XML and Compose APIs.
 *
 * [Success] carries a usable tree; its diagnostics are normally warnings
 * and infos, but a frontend may attach errors for a partially recovered
 * tree — check [List.hasErrors] when that distinction matters. [Failure]
 * carries no tree and must explain itself: at least one diagnostic.
 */
public sealed interface PreviewResult {
    public val diagnostics: List<Diagnostic>
    public val isSuccess: Boolean get() = this is Success

    /** The tree when this is [Success], null on [Failure]. */
    public val rootOrNull: UiNode? get() = (this as? Success)?.root

    public data class Success(
        public val root: UiNode,
        override val diagnostics: List<Diagnostic> = emptyList(),
        public val meta: PreviewMeta,
    ) : PreviewResult

    public data class Failure(override val diagnostics: List<Diagnostic>) : PreviewResult {
        init {
            require(diagnostics.isNotEmpty()) { "PreviewResult.Failure must carry at least one diagnostic" }
        }
    }

    /** Collapses the result to one value; the exhaustive alternative to casts. */
    public fun <T> fold(onSuccess: (Success) -> T, onFailure: (Failure) -> T): T = when (this) {
        is Success -> onSuccess(this)
        is Failure -> onFailure(this)
    }

    /** Transforms the tree of a [Success]; a [Failure] passes through unchanged. */
    public fun mapRoot(transform: (UiNode) -> UiNode): PreviewResult = when (this) {
        is Success -> copy(root = transform(root))
        is Failure -> this
    }
}
