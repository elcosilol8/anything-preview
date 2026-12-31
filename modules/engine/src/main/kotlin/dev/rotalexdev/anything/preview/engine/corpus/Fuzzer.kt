package dev.rotalexdev.anything.preview.engine.corpus

import dev.rotalexdev.anything.preview.engine.oracle.SourceKind

/** One mutation applied to a corpus case; replayable from seed + index. */
public data class Mutation(
    public val caseId: String,
    public val index: Int,
    public val description: String,
    public val source: String,
)

/**
 * Deterministic mutation fuzzer over corpus snippets (proposal 11).
 *
 * Mutations are semantic, not byte-level: XML attribute values are replaced
 * with other values of the same family (dimension, color, boolean, enum
 * token, text), attributes are dropped or duplicated, orientation/gravity
 * tokens flip; Compose numeric/dp/sp literals scale, booleans flip, string
 * literals grow/shrink. Byte-level fuzzing of XML mostly rediscovers that
 * unclosed tags do not parse; value-level mutation explores the layout and
 * evaluator space where real bugs live (negative sizes, huge weights,
 * empty text, unknown enum values…).
 *
 * Every generated case is a pure function of (seed, case, index): a failure
 * report carries those three and anyone can replay it exactly.
 */
public class CorpusFuzzer(public val seed: Long) {
    public fun mutations(case: CorpusCase, count: Int): List<Mutation> {
        require(count >= 0) { "mutation count must not be negative" }
        return (0 until count).map { index -> mutation(case, index) }
    }

    public fun mutation(case: CorpusCase, index: Int): Mutation {
        val random = SeededRandom(seed xor (case.id.hashCode().toLong() shl SEED_SHIFT) xor index.toLong())
        val (description, source) = when (case.kind) {
            SourceKind.XML -> mutateXml(case.source, random)
            SourceKind.COMPOSE -> mutateCompose(case.source, random)
        }
        return Mutation(case.id, index, description, source)
    }

    // ------------------------------------------------------------------ XML

    private fun mutateXml(source: String, random: SeededRandom): Pair<String, String> {
        val attributes = ATTRIBUTE_REGEX.findAll(source).toList()
        if (attributes.isEmpty()) return "noop (no attributes)" to source
        val target = random.pick(attributes)
        val name = target.groupValues[1]
        val value = target.groupValues[2]
        return when (random.nextInt(XML_MUTATION_KINDS)) {
            0 -> {
                val replacement = replacementValue(name, value, random)
                "set $name=\"$replacement\" (was \"$value\")" to
                    source.replaceRange(target.range, "$name=\"$replacement\"")
            }
            1 -> "drop attribute $name" to source.removeRange(leadingSpaceRange(source, target.range))
            2 ->
                "duplicate attribute $name" to
                    source.replaceRange(target.range, "${target.value} ${target.value}")
            else -> {
                val replacement = extremeValue(value, random)
                "extreme $name=\"$replacement\" (was \"$value\")" to
                    source.replaceRange(target.range, "$name=\"$replacement\"")
            }
        }
    }

    private fun leadingSpaceRange(source: String, range: IntRange): IntRange {
        var start = range.first
        while (start > 0 && (source[start - 1] == ' ' || source[start - 1] == '\n')) start--
        return start..range.last
    }

    private fun replacementValue(name: String, value: String, random: SeededRandom): String = when {
        value.endsWith("dp") || value.endsWith("sp") || value.endsWith("px") ->
            random.pick(DIMENSIONS)
        value.startsWith("#") -> random.pick(COLORS)
        value == "true" || value == "false" -> if (value == "true") "false" else "true"
        value == "match_parent" || value == "wrap_content" || value == "0dp" ->
            random.pick(SIZES)
        '|' in value -> random.pick(GRAVITIES)
        name.endsWith("orientation") -> random.pick(ORIENTATIONS)
        name.endsWith("visibility") -> random.pick(VISIBILITIES)
        value.toDoubleOrNull() != null -> random.pick(NUMBERS)
        else -> random.pick(TEXTS)
    }

    private fun extremeValue(value: String, random: SeededRandom): String = when {
        value.endsWith("dp") || value.endsWith("sp") -> random.pick(EXTREME_DIMENSIONS)
        value.toDoubleOrNull() != null -> random.pick(EXTREME_NUMBERS)
        else -> random.pick(EXTREME_TEXTS)
    }

    // -------------------------------------------------------------- Compose

    private fun mutateCompose(source: String, random: SeededRandom): Pair<String, String> {
        val candidates = mutableListOf<Triple<IntRange, String, String>>()
        for (match in DP_LITERAL.findAll(source)) {
            candidates += Triple(match.range, "dp", match.value)
        }
        for (match in BOOLEAN_LITERAL.findAll(source)) {
            candidates += Triple(match.range, "boolean", match.value)
        }
        for (match in STRING_LITERAL.findAll(source)) {
            candidates += Triple(match.range, "string", match.value)
        }
        for (match in NUMBER_LITERAL.findAll(source)) {
            candidates += Triple(match.range, "number", match.value)
        }
        if (candidates.isEmpty()) return "noop (nothing mutable)" to source
        val (range, family, original) = random.pick(candidates)
        val replacement = when (family) {
            "dp" -> random.pick(DP_LITERALS)
            "boolean" -> if (original == "true") "false" else "true"
            "string" -> "\"" + random.pick(TEXTS) + "\""
            else -> random.pick(NUMBERS)
        }
        return "replace $family $original with $replacement" to
            source.replaceRange(range, replacement)
    }

    private companion object {
        const val SEED_SHIFT: Int = 21
        const val XML_MUTATION_KINDS: Int = 4
        val ATTRIBUTE_REGEX: Regex = Regex("""([A-Za-z_][A-Za-z0-9_:.\-]*)="([^"]*)"""")
        val DP_LITERAL: Regex = Regex("""\d+(\.\d+)?\.(dp|sp)""")
        val BOOLEAN_LITERAL: Regex = Regex("""\b(true|false)\b""")
        val STRING_LITERAL: Regex = Regex(""""([^"\\]*)"""")
        val NUMBER_LITERAL: Regex = Regex("""(?<![\w.])\d+(\.\d+)?f?(?![\w])""")

        val DIMENSIONS: List<String> = listOf(
            "0dp", "1dp", "4dp", "8dp", "16dp", "24dp", "48dp", "96dp", "200dp", "360dp",
        )
        val EXTREME_DIMENSIONS: List<String> = listOf(
            "-16dp",
            "0dp",
            "10000dp",
            "0.5dp",
            "9999sp",
        )
        val COLORS: List<String> = listOf(
            "#000000",
            "#FFFFFF",
            "#FF0000",
            "#6200EE",
            "#80121212",
            "#00000000",
        )
        val SIZES: List<String> = listOf("match_parent", "wrap_content", "0dp", "120dp")
        val GRAVITIES: List<String> = listOf(
            "center",
            "top|start",
            "bottom|end",
            "center_vertical",
            "end",
            "fill",
        )
        val ORIENTATIONS: List<String> = listOf("vertical", "horizontal")
        val VISIBILITIES: List<String> = listOf("visible", "invisible", "gone")
        val NUMBERS: List<String> = listOf("0", "1", "2", "0.5", "10", "100")
        val EXTREME_NUMBERS: List<String> = listOf("-1", "0", "1000000", "0.0001")
        val TEXTS: List<String> = listOf(
            "",
            "A",
            "Hello",
            "A much longer piece of text that wraps several times over",
            "1234567890",
            "Line one\nLine two",
        )
        val EXTREME_TEXTS: List<String> = listOf(
            "",
            "x".repeat(200),
            "not_a_real_enum_value",
            "@string/missing",
            "?attr/unknown",
        )
        val DP_LITERALS: List<String> = listOf(
            "0.dp",
            "1.dp",
            "4.dp",
            "16.dp",
            "48.dp",
            "200.dp",
            "12.sp",
            "24.sp",
        )
    }
}
