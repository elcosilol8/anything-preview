package dev.rotalexdev.anything.preview.compose

/** Source position, 1-based line/column, 0-based offset. */
public data class SourceSpan(public val line: Int, public val column: Int, public val offset: Int = 0) {
    override fun toString(): String = "$line:$column"
    public companion object {
        public val NONE: SourceSpan = SourceSpan(0, 0, 0)
    }
}

public enum class PreviewErrorKind {
    Lex,
    Parse,
    Eval,
    BudgetExceeded,
    DepthExceeded,
    NodeLimit,
    Cancelled,
    NoEntryPoint,
}

/** Structured, serialisable form of a failure (what [PreviewResult.Failure] carries). */
public data class PreviewError(
    public val kind: PreviewErrorKind,
    public val message: String,
    public val span: SourceSpan = SourceSpan.NONE,
) {
    override fun toString(): String = if (span == SourceSpan.NONE) "$kind: $message" else "$kind at $span: $message"
}

/** Base type for every failure this interpreter raises on purpose. */
public sealed class PreviewException(
    public val kind: PreviewErrorKind,
    message: String,
    public val span: SourceSpan = SourceSpan.NONE,
) : RuntimeException(message) {
    public fun toError(): PreviewError = PreviewError(kind, message ?: kind.name, span)
    override fun toString(): String = toError().toString()
}

public class LexException(message: String, span: SourceSpan) : PreviewException(PreviewErrorKind.Lex, message, span)

public class ParseException(message: String, span: SourceSpan) :
    PreviewException(PreviewErrorKind.Parse, message, span)

public class EvalException(message: String, span: SourceSpan = SourceSpan.NONE) :
    PreviewException(PreviewErrorKind.Eval, message, span)

/** The deterministic step budget ran out; [stepsUsed] is what was consumed. */
public class BudgetExceededException(public val stepsUsed: Long, public val limit: Long, span: SourceSpan) :
    PreviewException(
        PreviewErrorKind.BudgetExceeded,
        "step budget exceeded: $stepsUsed steps used, limit is $limit",
        span,
    )

public class DepthExceededException(what: String, public val limit: Int, span: SourceSpan) :
    PreviewException(PreviewErrorKind.DepthExceeded, "$what depth limit exceeded (max $limit)", span)

public class NodeLimitException(public val limit: Int, span: SourceSpan) :
    PreviewException(PreviewErrorKind.NodeLimit, "node limit exceeded (max $limit nodes)", span)

public class NoEntryPointException(message: String) : PreviewException(PreviewErrorKind.NoEntryPoint, message)

/** Thrown by a hook to stop evaluation cleanly; surfaced as [PreviewErrorKind.Cancelled]. */
public class PreviewAbortException(message: String = "evaluation aborted by hook") :
    PreviewException(PreviewErrorKind.Cancelled, message)
