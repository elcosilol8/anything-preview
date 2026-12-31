package dev.rotalexdev.anything.preview.unified.ir

/** Severity of a [Diagnostic]. Errors fail an evaluation; warnings do not. */
public enum class Severity {
    INFO,
    WARNING,
    ERROR,
}

/**
 * The single diagnostic type for every frontend: a parse error, an unknown
 * component, a budget overrun and a coverage gap are all reported the same
 * way, so hosts render one list instead of one per frontend.
 *
 * [code] is a stable machine-readable identifier, namespaced by producer,
 * e.g. `xml.unknown-widget`, `compose.budget-exceeded`, `spi.unknown-frontend`.
 * Codes are part of the public contract: tests and suppressions key off them,
 * so a shipped code never changes meaning. [message] is for humans and may
 * be reworded freely.
 *
 * [frontendId] is the producing frontend's id as a plain string: the IR must
 * not depend on the SPI package, so it cannot reference `FrontendId` here.
 */
public data class Diagnostic(
    public val severity: Severity,
    public val code: String,
    public val message: String,
    public val span: SourceSpan? = null,
    public val frontendId: String? = null,
) {
    init {
        require(code.isNotBlank()) { "Diagnostic code must not be blank" }
        require(message.isNotBlank()) { "Diagnostic message must not be blank" }
    }

    public val isError: Boolean get() = severity == Severity.ERROR

    /** `error xml.unknown-widget at layout.xml:3:5: message` (span optional). */
    override fun toString(): String {
        val where = span?.let { " at $it" } ?: ""
        return "${severity.name.lowercase()} $code$where: $message"
    }

    public companion object {
        public fun error(
            code: String,
            message: String,
            span: SourceSpan? = null,
            frontendId: String? = null,
        ): Diagnostic = Diagnostic(Severity.ERROR, code, message, span, frontendId)

        public fun warning(
            code: String,
            message: String,
            span: SourceSpan? = null,
            frontendId: String? = null,
        ): Diagnostic = Diagnostic(Severity.WARNING, code, message, span, frontendId)

        public fun info(
            code: String,
            message: String,
            span: SourceSpan? = null,
            frontendId: String? = null,
        ): Diagnostic = Diagnostic(Severity.INFO, code, message, span, frontendId)
    }
}

/** True when the list contains at least one [Severity.ERROR]. */
public val List<Diagnostic>.hasErrors: Boolean get() = any { it.isError }

/** Only the errors, in original order. */
public fun List<Diagnostic>.errors(): List<Diagnostic> = filter { it.isError }

/** Only the warnings, in original order. */
public fun List<Diagnostic>.warnings(): List<Diagnostic> = filter { it.severity == Severity.WARNING }
