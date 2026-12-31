package dev.rotalexdev.anything.preview.vfs.expansion

import dev.rotalexdev.anything.preview.vfs.VPath

/**
 * Extended glob matching beyond the base `GlobPattern`: brace alternation
 * (`*.{kt,kts}`), character classes (`[a-z]`, `[!0-9]`), escaping with `\`,
 * and whole-pattern negation with a leading `!`. Patterns are compiled once
 * into segment matchers; matching is allocation-light and deterministic.
 */
public class ExtendedGlob(pattern: String) {
    public val source: String = pattern

    public val negated: Boolean = pattern.startsWith("!")

    private val alternatives: List<List<SegmentMatcher>> =
        expandBraces(if (negated) pattern.drop(1) else pattern).map { alternative ->
            alternative.trim('/').split('/').filter { it.isNotEmpty() }
                .map { segment -> SegmentMatcher(segment) }
        }

    public fun matches(path: VPath): Boolean {
        val matched = alternatives.any { segments -> matchSegments(segments, 0, path.segments, 0) }
        return if (negated) !matched else matched
    }

    public fun matchesAny(paths: List<VPath>): List<VPath> = paths.filter { matches(it) }

    private fun matchSegments(
        pattern: List<SegmentMatcher>,
        patternIndex: Int,
        path: List<String>,
        pathIndex: Int,
    ): Boolean {
        if (patternIndex == pattern.size) return pathIndex == path.size
        val segment = pattern[patternIndex]
        if (segment.isDoubleStar) {
            for (skip in pathIndex..path.size) {
                if (matchSegments(pattern, patternIndex + 1, path, skip)) return true
            }
            return false
        }
        if (pathIndex >= path.size) return false
        if (!segment.matches(path[pathIndex])) return false
        return matchSegments(pattern, patternIndex + 1, path, pathIndex + 1)
    }

    private class SegmentMatcher(private val pattern: String) {
        val isDoubleStar: Boolean = pattern == "**"

        fun matches(value: String): Boolean = matchFrom(0, value, 0)

        private fun matchFrom(p: Int, value: String, v: Int): Boolean {
            if (p == pattern.length) return v == value.length
            return when (val ch = pattern[p]) {
                '*' -> {
                    var next = v
                    var matched = false
                    while (!matched && next <= value.length) {
                        matched = matchFrom(p + 1, value, next)
                        next++
                    }
                    matched
                }
                '?' -> v < value.length && matchFrom(p + 1, value, v + 1)
                '\\' ->
                    p + 1 < pattern.length &&
                        v < value.length &&
                        pattern[p + 1] == value[v] &&
                        matchFrom(p + 2, value, v + 1)
                '[' -> {
                    if (v >= value.length) {
                        false
                    } else {
                        val close = pattern.indexOf(']', p + 1)
                        if (close < 0) {
                            value[v] == '[' && matchFrom(p + 1, value, v + 1)
                        } else {
                            classMatches(pattern.substring(p + 1, close), value[v]) &&
                                matchFrom(close + 1, value, v + 1)
                        }
                    }
                }
                else -> v < value.length && ch == value[v] && matchFrom(p + 1, value, v + 1)
            }
        }

        private fun classMatches(spec: String, ch: Char): Boolean {
            var index = 0
            var negate = false
            if (spec.startsWith("!") || spec.startsWith("^")) {
                negate = true
                index = 1
            }
            var matched = false
            while (index < spec.length) {
                if (index + 2 < spec.length && spec[index + 1] == '-') {
                    if (ch in spec[index]..spec[index + 2]) matched = true
                    index += 3
                } else {
                    if (spec[index] == ch) matched = true
                    index++
                }
            }
            return matched != negate
        }
    }

    public companion object {
        /** Expands `{a,b}` alternations (nesting supported) into plain patterns. */
        public fun expandBraces(pattern: String): List<String> {
            val open = findBraceOpen(pattern) ?: return listOf(pattern)
            val close = findBraceClose(pattern, open) ?: return listOf(pattern)
            val inner = pattern.substring(open + 1, close)
            val options = splitTopLevel(inner)
            if (options.size < 2) return listOf(pattern)
            val prefix = pattern.substring(0, open)
            val suffix = pattern.substring(close + 1)
            return options.flatMap { option -> expandBraces(prefix + option + suffix) }
        }

        private fun findBraceOpen(pattern: String): Int? {
            var escaped = false
            for (index in pattern.indices) {
                val ch = pattern[index]
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '{' -> return index
                }
            }
            return null
        }

        private fun findBraceClose(pattern: String, open: Int): Int? {
            var depth = 0
            var escaped = false
            for (index in open until pattern.length) {
                val ch = pattern[index]
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '{' -> depth++
                    ch == '}' -> {
                        depth--
                        if (depth == 0) return index
                    }
                }
            }
            return null
        }

        private fun splitTopLevel(inner: String): List<String> {
            val parts = ArrayList<String>()
            var depth = 0
            var start = 0
            for (index in inner.indices) {
                when (inner[index]) {
                    '{' -> depth++
                    '}' -> depth--
                    ',' -> if (depth == 0) {
                        parts.add(inner.substring(start, index))
                        start = index + 1
                    }
                }
            }
            parts.add(inner.substring(start))
            return parts
        }
    }
}

/** A set of [ExtendedGlob]s; a path matches when any positive matches and no negation does. */
public class GlobSet(patterns: List<String>) {
    private val positives: List<ExtendedGlob> =
        patterns.filter { !it.startsWith("!") }.map { ExtendedGlob(it) }
    private val negatives: List<ExtendedGlob> =
        patterns.filter { it.startsWith("!") }.map { ExtendedGlob(it.drop(1)) }

    public val patternCount: Int = patterns.size

    public fun matches(path: VPath): Boolean {
        if (positives.isNotEmpty() && positives.none { it.matches(path) }) return false
        return negatives.none { it.matches(path) }
    }

    public fun filter(paths: List<VPath>): List<VPath> = paths.filter { matches(it) }

    public fun partition(paths: List<VPath>): Pair<List<VPath>, List<VPath>> = paths.partition { matches(it) }

    public companion object {
        public fun of(vararg patterns: String): GlobSet = GlobSet(patterns.toList())

        public val ALL: GlobSet = GlobSet(listOf("**"))

        public val NONE: GlobSet = GlobSet(listOf("!**"))
    }
}

/** Convenience constructors for the glob shapes preview tooling uses most. */
public object Globs {
    public fun extension(vararg extensions: String): ExtendedGlob {
        val cleaned = extensions.map { it.trimStart('.') }
        val pattern = if (cleaned.size == 1) {
            "**/*.${cleaned[0]}"
        } else {
            "**/*.{${cleaned.joinToString(",")}}"
        }
        return ExtendedGlob(pattern)
    }

    public fun under(root: VPath): ExtendedGlob = ExtendedGlob(root.value.trimEnd('/') + "/**")

    public fun fileName(name: String): ExtendedGlob = ExtendedGlob("**/$name")

    public fun kotlinSources(): GlobSet = GlobSet.of("**/*.kt", "**/*.kts")

    public fun androidResources(): GlobSet = GlobSet.of(
        "**/res/**/*.xml",
        "**/res/**/*.png",
        "**/res/**/*.webp",
        "**/res/**/*.jpg",
    )

    public fun previewSources(): GlobSet = GlobSet.of(
        "**/*.kt",
        "**/*.xml",
        "!**/build/**",
        "!**/.git/**",
    )

    public fun generatedOutputs(): GlobSet = GlobSet.of(
        "**/build/**",
        "**/out/**",
        "**/.gradle/**",
        "**/*.class",
        "**/*.jar",
        "**/*.dex",
    )
}
