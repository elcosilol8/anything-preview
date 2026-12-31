package dev.rotalexdev.anything.preview.platform.expansion.completion.ranking

/*
 * Fuzzy matching for completion filtering and ranking.
 *
 * Matchers are pure functions returning a score plus matched ranges, so the
 * UI can highlight exactly why an item survived the filter.
 */

/** Match outcome: score plus matched character ranges in the candidate. */
public data class FuzzyMatch(public val score: Int, public val matchedIndexes: List<Int>) {
    public fun isMatch(): Boolean = score > Int.MIN_VALUE / 2

    public companion object {
        public val NO_MATCH: FuzzyMatch = FuzzyMatch(Int.MIN_VALUE / 2, emptyList())
    }
}

/** Core matchers shared by weighers and filters. */
public object FuzzyMatcher {
    /** Exact-case prefix, best possible match. */
    public fun exactPrefix(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        if (!candidate.startsWith(prefix)) return FuzzyMatch.NO_MATCH
        return FuzzyMatch(1000 - candidate.length, prefix.indices.toList())
    }

    /** Case-insensitive prefix. */
    public fun prefixIgnoreCase(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        if (!candidate.startsWith(prefix, ignoreCase = true)) return FuzzyMatch.NO_MATCH
        val exactCase = candidate.startsWith(prefix)
        return FuzzyMatch(if (exactCase) 900 else 800, prefix.indices.toList())
    }

    /** Substring anywhere, earlier is better. */
    public fun substring(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        val index = candidate.indexOf(prefix, ignoreCase = true)
        if (index < 0) return FuzzyMatch.NO_MATCH
        return FuzzyMatch(500 - index * 10, (index until index + prefix.length).toList())
    }

    /** Subsequence match with bonuses for word starts and consecutiveness. */
    public fun subsequence(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        val indexes = ArrayList<Int>()
        var searchFrom = 0
        for (ch in prefix) {
            var found = -1
            var i = searchFrom
            while (i < candidate.length) {
                if (candidate[i].equals(ch, ignoreCase = true)) {
                    found = i
                    break
                }
                i++
            }
            if (found < 0) return FuzzyMatch.NO_MATCH
            indexes.add(found)
            searchFrom = found + 1
        }
        var score = 300
        for (position in indexes.indices) {
            val index = indexes[position]
            if (index == 0 || !candidate[index - 1].isLetterOrDigit()) score += 40
            if (candidate[index].isUpperCase() && index > 0) score += 25
            if (position > 0 && indexes[position - 1] == index - 1) score += 30
        }
        score -= (candidate.length - prefix.length).coerceAtMost(50)
        return FuzzyMatch(score, indexes)
    }

    /** Camel-case initials: `gvc` matches `getViewContext`. */
    public fun camelInitials(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        val initials = ArrayList<Int>()
        for (i in candidate.indices) {
            if (i == 0 || candidate[i].isUpperCase() || candidate[i - 1] == '_') {
                initials.add(i)
            }
        }
        if (prefix.length > initials.size) return FuzzyMatch.NO_MATCH
        for (i in prefix.indices) {
            if (!candidate[initials[i]].equals(prefix[i], ignoreCase = true)) {
                return FuzzyMatch.NO_MATCH
            }
        }
        return FuzzyMatch(650, initials.take(prefix.length))
    }

    /** Acronym of underscore/space separated words. */
    public fun acronym(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        val starts = ArrayList<Int>()
        for (i in candidate.indices) {
            if (isWordStart(candidate, i)) {
                starts.add(i)
            }
        }
        if (prefix.length > starts.size) return FuzzyMatch.NO_MATCH
        for (i in prefix.indices) {
            if (!candidate[starts[i]].equals(prefix[i], ignoreCase = true)) {
                return FuzzyMatch.NO_MATCH
            }
        }
        return FuzzyMatch(600, starts.take(prefix.length))
    }

    private fun isWordStart(candidate: String, index: Int): Boolean {
        if (index == 0) return true
        val previous = candidate[index - 1]
        return previous == '_' || previous == ' ' || previous == '-'
    }

    /** Levenshtein distance, bounded by early exit over [maxDistance]. */
    public fun editDistance(a: String, b: String, maxDistance: Int = 3): Int {
        if (kotlin.math.abs(a.length - b.length) > maxDistance) return maxDistance + 1
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            var rowMin = current[0]
            for (j in 1..b.length) {
                val cost = if (a[i - 1].equals(b[j - 1], ignoreCase = true)) 0 else 1
                current[j] = minOf(
                    previous[j] + 1,
                    current[j - 1] + 1,
                    previous[j - 1] + cost,
                )
                rowMin = minOf(rowMin, current[j])
            }
            if (rowMin > maxDistance) return maxDistance + 1
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }

    /** Typo-tolerant match against the candidate's prefix of similar length. */
    public fun typo(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.length < 3) return FuzzyMatch.NO_MATCH
        val head = candidate.take(prefix.length + 1)
        val distance = editDistance(head.lowercase(), prefix.lowercase(), maxDistance = 2)
        if (distance > 2) return FuzzyMatch.NO_MATCH
        return FuzzyMatch(400 - distance * 100, prefix.indices.toList())
    }

    /** Best score across all matchers, with the winning ranges. */
    public fun best(candidate: String, prefix: String): FuzzyMatch {
        if (prefix.isEmpty()) return FuzzyMatch(0, emptyList())
        val attempts = listOf(
            exactPrefix(candidate, prefix),
            prefixIgnoreCase(candidate, prefix),
            camelInitials(candidate, prefix),
            acronym(candidate, prefix),
            substring(candidate, prefix),
            subsequence(candidate, prefix),
            typo(candidate, prefix),
        )
        return attempts.maxByOrNull { it.score } ?: FuzzyMatch.NO_MATCH
    }

    public fun matches(candidate: String, prefix: String): Boolean = best(candidate, prefix).isMatch()
}

/** Highlights matched indexes with markers, for debugging and tests. */
public object MatchHighlighter {
    public fun highlight(candidate: String, match: FuzzyMatch, marker: String = "*"): String {
        if (match.matchedIndexes.isEmpty()) return candidate
        val matched = match.matchedIndexes.toSet()
        val builder = StringBuilder()
        for (i in candidate.indices) {
            if (i in matched) builder.append(marker)
            builder.append(candidate[i])
            if (i in matched) builder.append(marker)
        }
        return builder.toString()
    }

    /** Splits candidate into (text, matched) segments for UI rendering. */
    public fun segments(candidate: String, match: FuzzyMatch): List<Pair<String, Boolean>> {
        if (candidate.isEmpty()) return emptyList()
        val matched = match.matchedIndexes.toSet()
        val result = ArrayList<Pair<String, Boolean>>()
        var start = 0
        var current = 0 in matched
        for (i in 1 until candidate.length) {
            val flag = i in matched
            if (flag != current) {
                result.add(candidate.substring(start, i) to current)
                start = i
                current = flag
            }
        }
        result.add(candidate.substring(start) to current)
        return result
    }
}
