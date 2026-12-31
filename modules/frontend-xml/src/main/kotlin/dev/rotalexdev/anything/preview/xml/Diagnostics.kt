package dev.rotalexdev.anything.preview.xml

/*
 * Diagnostics and result types shared by every stage of the preview pipeline.
 *
 * The pipeline is deliberately non-throwing for user input: malformed XML,
 * dangling resource references and unsupported attributes are reported as
 * [Diagnostic] values inside a [PreviewResult] instead of exceptions, so a
 * preview surface can render whatever succeeded and show the rest inline.
 * Exceptions are reserved for programmer errors (for example, building a
 * resource table with a blank name through the DSL).
 */

/** A half-open range in a source document. [line] and [column] are 1-based. */
public data class SourceSpan(
    public val startOffset: Int,
    public val endOffset: Int,
    public val line: Int,
    public val column: Int,
) {
    init {
        require(startOffset >= 0) { "startOffset must be >= 0" }
        require(endOffset >= startOffset) { "endOffset must be >= startOffset" }
        require(line >= 1 && column >= 1) { "line/column are 1-based" }
    }

    override fun toString(): String = "$line:$column"

    public companion object {
        public val UNKNOWN: SourceSpan = SourceSpan(0, 0, 1, 1)
    }
}

public enum class Severity { INFO, WARNING, ERROR }

/** Stable machine-readable diagnostic codes; safe to assert on in tests. */
public enum class DiagnosticCode {
    XML_MALFORMED,
    XML_UNCLOSED_TAG,
    XML_MISMATCHED_TAG,
    XML_BAD_ENTITY,
    XML_DUPLICATE_ATTRIBUTE,
    EMPTY_DOCUMENT,
    UNKNOWN_TAG,
    UNKNOWN_ATTRIBUTE,
    MISSING_ATTRIBUTE,
    INVALID_ATTRIBUTE_VALUE,
    UNRESOLVED_RESOURCE,
    RESOURCE_CYCLE,
    UNRESOLVED_THEME_ATTRIBUTE,
    UNRESOLVED_STYLE,
    DUPLICATE_ID,
    UNRESOLVED_CONSTRAINT_TARGET,
    SELF_CONSTRAINT,
    CONFLICTING_CONSTRAINTS,
    INCLUDE_NOT_FOUND,
    MERGE_NOT_ROOT,
    LIMIT_EXCEEDED,
    LAYOUT_OVERFLOW,

    /** A `<data>` block or `@{...}` expression was skipped (DataBinding). */
    BINDING_EXPRESSION_IGNORED,

    /** A RelativeLayout rule targets an id that is not a sibling. */
    UNRESOLVED_RELATIVE_TARGET,

    /** RelativeLayout rules form a dependency cycle; it is broken, not hung on. */
    RELATIVE_LAYOUT_CYCLE,
}

public data class Diagnostic(
    public val severity: Severity,
    public val code: DiagnosticCode,
    public val message: String,
    public val span: SourceSpan? = null,
    /** Slash-separated element path, e.g. `/LinearLayout/TextView[1]`. */
    public val path: String? = null,
) {
    override fun toString(): String = buildString {
        append(severity.name.lowercase())
        append(" [").append(code.name).append("] ")
        if (span != null) append(span).append(' ')
        if (path != null) append(path).append(": ")
        append(message)
    }
}

/** Mutable collector threaded through interpretation; never exposed mutably. */
internal class DiagnosticBag {
    private val items = mutableListOf<Diagnostic>()

    fun add(diagnostic: Diagnostic) {
        items += diagnostic
    }

    fun info(code: DiagnosticCode, message: String, span: SourceSpan? = null, path: String? = null) =
        add(Diagnostic(Severity.INFO, code, message, span, path))

    fun warning(code: DiagnosticCode, message: String, span: SourceSpan? = null, path: String? = null) =
        add(Diagnostic(Severity.WARNING, code, message, span, path))

    fun error(code: DiagnosticCode, message: String, span: SourceSpan? = null, path: String? = null) =
        add(Diagnostic(Severity.ERROR, code, message, span, path))

    fun absorb(other: List<Diagnostic>) {
        items += other
    }

    fun snapshot(): List<Diagnostic> = items.toList()

    fun hasErrors(): Boolean = items.any { it.severity == Severity.ERROR }
}

/**
 * Result of a pipeline stage. [Success] may still carry warnings; [Failure]
 * means no usable value was produced (its diagnostics explain why).
 */
public sealed interface PreviewResult<out T> {
    public val diagnostics: List<Diagnostic>

    public data class Success<T>(public val value: T, override val diagnostics: List<Diagnostic> = emptyList()) :
        PreviewResult<T>

    public data class Failure(override val diagnostics: List<Diagnostic>) : PreviewResult<Nothing> {
        init {
            require(diagnostics.isNotEmpty()) { "Failure needs at least one diagnostic" }
        }
    }

    public val isSuccess: Boolean get() = this is Success

    public fun valueOrNull(): T? = (this as? Success)?.value

    public fun valueOrThrow(): T = when (this) {
        is Success -> value
        is Failure -> throw IllegalStateException(
            "Preview failed:\n" + diagnostics.joinToString("\n") { "  $it" },
        )
    }

    public fun <R> map(transform: (T) -> R): PreviewResult<R> = when (this) {
        is Success -> Success(transform(value), diagnostics)
        is Failure -> this
    }

    public fun <R> flatMap(transform: (T, List<Diagnostic>) -> PreviewResult<R>): PreviewResult<R> = when (this) {
        is Success -> when (val next = transform(value, diagnostics)) {
            is Success -> Success(next.value, diagnostics + next.diagnostics)
            is Failure -> Failure(diagnostics + next.diagnostics)
        }
        is Failure -> this
    }
}
