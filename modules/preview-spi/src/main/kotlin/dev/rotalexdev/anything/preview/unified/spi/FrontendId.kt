package dev.rotalexdev.anything.preview.unified.spi

/**
 * Identity of a registered [PreviewFrontend]: the open replacement for the
 * closed `SourceKind` enum `{XML, COMPOSE}`. Adding a frontend is a
 * registration, not an enum edit that every `when` must absorb.
 *
 * Ids are lowercase kebab-case (`xml`, `compose`, `acme-html`) and stable:
 * they appear in diagnostics, metadata and persisted settings.
 */
@JvmInline
public value class FrontendId(public val value: String) {
    init {
        require(ID_PATTERN.matches(value)) {
            "FrontendId must be lowercase kebab-case, was '$value'"
        }
    }

    override fun toString(): String = value

    public companion object {
        private val ID_PATTERN: Regex = Regex("[a-z][a-z0-9]*(?:-[a-z0-9]+)*")

        /** The Android XML layout frontend. */
        public val Xml: FrontendId = FrontendId("xml")

        /** The Jetpack Compose frontend. */
        public val Compose: FrontendId = FrontendId("compose")

        /** True when [value] is a valid [FrontendId]. */
        public fun isValid(value: String): Boolean = ID_PATTERN.matches(value)
    }
}
