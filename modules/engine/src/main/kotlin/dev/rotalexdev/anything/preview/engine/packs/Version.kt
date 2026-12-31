package dev.rotalexdev.anything.preview.engine.packs

/*
 * Semantic versions and ranges for versioned packs (proposal 12).
 * Supports the range forms pack manifests actually use: exact, `>=`,
 * caret (compatible), tilde (patch-level), bracket intervals and `*`.
 */
public data class SemVer(
    public val major: Int,
    public val minor: Int = 0,
    public val patch: Int = 0,
    public val prerelease: String? = null,
) : Comparable<SemVer> {
    init {
        require(major >= 0 && minor >= 0 && patch >= 0) { "version components must be >= 0" }
    }

    override fun compareTo(other: SemVer): Int {
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch }).let {
            if (it != 0) return it
        }
        // A release outranks its prereleases (semver rule).
        return when {
            prerelease == null && other.prerelease == null -> 0
            prerelease == null -> 1
            other.prerelease == null -> -1
            else -> comparePrerelease(prerelease, other.prerelease)
        }
    }

    private fun comparePrerelease(a: String, b: String): Int {
        val aParts = a.split(".")
        val bParts = b.split(".")
        for (i in 0 until maxOf(aParts.size, bParts.size)) {
            val aPart = aParts.getOrNull(i) ?: return -1
            val bPart = bParts.getOrNull(i) ?: return 1
            val aNumber = aPart.toLongOrNull()
            val bNumber = bPart.toLongOrNull()
            val compared = when {
                aNumber != null && bNumber != null -> aNumber.compareTo(bNumber)
                aNumber != null -> -1
                bNumber != null -> 1
                else -> aPart.compareTo(bPart)
            }
            if (compared != 0) return compared
        }
        return 0
    }

    public fun nextMajor(): SemVer = SemVer(major + 1, 0, 0)
    public fun nextMinor(): SemVer = SemVer(major, minor + 1, 0)

    override fun toString(): String = "$major.$minor.$patch" + (prerelease?.let { "-$it" } ?: "")

    public companion object {
        /** Parses `1`, `1.2`, `1.2.3`, `1.2.3-alpha.1`; null on garbage. */
        public fun parse(text: String): SemVer? {
            val trimmed = text.trim().removePrefix("v")
            if (trimmed.isEmpty()) return null
            val main = trimmed.substringBefore("-")
            val prerelease = trimmed.substringAfter("-", "").ifBlank { null }
            val parts = main.split(".")
            if (parts.size > 3) return null
            val numbers = parts.map { it.toIntOrNull() ?: return null }
            if (numbers.any { it < 0 }) return null
            return SemVer(
                numbers[0],
                numbers.getOrElse(1) { 0 },
                numbers.getOrElse(2) { 0 },
                prerelease,
            )
        }
    }
}

public sealed interface VersionRange {
    public fun contains(version: SemVer): Boolean

    public data object AnyVersion : VersionRange {
        override fun contains(version: SemVer): Boolean = true
        override fun toString(): String = "*"
    }

    public data class Exact(public val version: SemVer) : VersionRange {
        override fun contains(version: SemVer): Boolean = version == this.version
        override fun toString(): String = version.toString()
    }

    public data class AtLeast(public val version: SemVer) : VersionRange {
        override fun contains(version: SemVer): Boolean = version >= this.version
        override fun toString(): String = ">=$version"
    }

    /** `[low, high)` / `(low, high]` style interval; null bound = open. */
    public data class Interval(
        public val low: SemVer?,
        public val lowInclusive: Boolean,
        public val high: SemVer?,
        public val highInclusive: Boolean,
    ) : VersionRange {
        override fun contains(version: SemVer): Boolean {
            if (low != null) {
                if (lowInclusive && version < low) return false
                if (!lowInclusive && version <= low) return false
            }
            if (high != null) {
                if (highInclusive && version > high) return false
                if (!highInclusive && version >= high) return false
            }
            return true
        }

        override fun toString(): String {
            val open = if (lowInclusive) "[" else "("
            val close = if (highInclusive) "]" else ")"
            return "$open${low ?: ""},${high ?: ""}$close"
        }
    }

    public companion object {
        /**
         * Parses `*`, `1.2.3`, `>=1.2`, `^1.2.3` (compatible: same major,
         * or same minor for 0.x), `~1.2.3` (same minor), `[1.0,2.0)`.
         */
        public fun parse(text: String): VersionRange? {
            val trimmed = text.trim()
            return when {
                trimmed == "*" || trimmed.isEmpty() -> AnyVersion
                trimmed.startsWith(">=") ->
                    SemVer.parse(trimmed.drop(2))?.let { AtLeast(it) }
                trimmed.startsWith("^") -> {
                    val base = SemVer.parse(trimmed.drop(1)) ?: return null
                    val high = if (base.major > 0) base.nextMajor() else base.nextMinor()
                    Interval(base, lowInclusive = true, high, highInclusive = false)
                }
                trimmed.startsWith("~") -> {
                    val base = SemVer.parse(trimmed.drop(1)) ?: return null
                    Interval(base, lowInclusive = true, base.nextMinor(), highInclusive = false)
                }
                trimmed.startsWith("[") || trimmed.startsWith("(") -> parseInterval(trimmed)
                else -> SemVer.parse(trimmed)?.let { Exact(it) }
            }
        }

        private fun parseInterval(text: String): VersionRange? {
            val lowInclusive = text.first() == '['
            val highInclusive = text.last() == ']'
            if (text.last() != ']' && text.last() != ')') return null
            val inner = text.substring(1, text.length - 1)
            val parts = inner.split(",")
            if (parts.size != 2) return null
            val low = parts[0].trim().ifBlank { null }?.let { SemVer.parse(it) ?: return null }
            val high = parts[1].trim().ifBlank { null }?.let { SemVer.parse(it) ?: return null }
            return Interval(low, lowInclusive, high, highInclusive)
        }
    }
}
