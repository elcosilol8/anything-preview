package dev.rotalexdev.anything.preview.platform.expansion.quickfix.dsl

import dev.rotalexdev.anything.preview.platform.QuickFixKind
import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleCategory
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleCondition
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleExample
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleIdentity
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleMatch
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSafety
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleSpec
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.RuleTransform
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.SafetyLevel
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.TransformKind
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.and
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.not
import dev.rotalexdev.anything.preview.platform.expansion.quickfix.core.or

/**
 * Builder DSL for authoring catalog rules and ad-hoc host rules.
 *
 * Example:
 * ```
 * val rule = quickFixRule("kotlin.remove-semicolon", "Remove semicolon") {
 *     category = RuleCategory.KOTLIN_IDIOM
 *     files("*.kt")
 *     pattern(";\\s*$")
 *     replaceWith("")
 *     explanation = "Kotlin does not need statement semicolons."
 *     example("Main.kt", listOf("val x = 1;"), listOf("val x = 1"))
 * }
 * ```
 */

@DslMarker
public annotation class RuleDslMarker

@RuleDslMarker
public class RuleBuilder(private val id: String, private val title: String) {
    public var category: RuleCategory = RuleCategory.REFACTOR
    public var kind: QuickFixKind = QuickFixKind.QUICK_FIX
    public var severity: Severity = Severity.WARNING
    public var diagnosticCode: String? = null
    public var safetyLevel: SafetyLevel = SafetyLevel.SAFE
    public var priority: Int = 50
    public var idempotent: Boolean = true
    public var explanation: String = ""
    public var transformKind: TransformKind = TransformKind.REGEX_REPLACE
    public var maxMatches: Int = Int.MAX_VALUE

    private val globs = mutableListOf<String>()
    private val tags = mutableListOf<String>()
    private var pattern: String = ""
    private var replacement: String = ""
    private var condition: RuleCondition = RuleCondition.Always()
    private var example: RuleExample? = null

    public fun files(vararg globs: String) {
        this.globs += globs
    }

    public fun tags(vararg tags: String) {
        this.tags += tags
    }

    public fun pattern(pattern: String) {
        this.pattern = pattern
    }

    public fun replaceWith(replacement: String) {
        this.replacement = replacement
    }

    public fun condition(condition: RuleCondition) {
        this.condition = condition
    }

    public fun requirePresent(regex: String) {
        condition = condition and RuleCondition.RegexPresent(regex)
    }

    public fun requireAbsent(regex: String) {
        condition = condition and RuleCondition.RegexAbsent(regex)
    }

    public fun example(fileName: String, before: List<String>, after: List<String>) {
        example = RuleExample(fileName, before, after)
    }

    internal fun build(): RuleSpec {
        require(pattern.isNotBlank()) { "rule $id: pattern() was not set" }
        val verifiedExample = example ?: error("rule $id: example() was not set")
        return RuleSpec(
            identity = RuleIdentity(
                id = id,
                title = title,
                category = category,
                kind = kind,
                severity = severity,
                diagnosticCode = diagnosticCode,
                tags = tags.toList(),
            ),
            match = RuleMatch(
                fileGlobs = globs.ifEmpty { listOf("**/*") },
                pattern = pattern,
                condition = condition,
            ),
            transform = RuleTransform(
                kind = transformKind,
                replacement = replacement,
                maxMatches = maxMatches,
            ),
            safety = RuleSafety(
                level = safetyLevel,
                priority = priority,
                idempotent = idempotent,
                explanation = explanation,
            ),
            example = verifiedExample,
        )
    }
}

public fun quickFixRule(id: String, title: String, block: RuleBuilder.() -> Unit): RuleSpec =
    RuleBuilder(id, title).apply(block).build()

@RuleDslMarker
public class RuleCatalogBuilder {
    private val rules = mutableListOf<RuleSpec>()

    public fun rule(id: String, title: String, block: RuleBuilder.() -> Unit) {
        rules += quickFixRule(id, title, block)
    }

    public fun include(rules: List<RuleSpec>) {
        this.rules += rules
    }

    internal fun build(): List<RuleSpec> = rules.toList()
}

public fun ruleCatalog(block: RuleCatalogBuilder.() -> Unit): List<RuleSpec> = RuleCatalogBuilder().apply(block).build()

/** Condition DSL helpers with readable names. */
public object Conditions {
    public fun present(regex: String): RuleCondition = RuleCondition.RegexPresent(regex)
    public fun absent(regex: String): RuleCondition = RuleCondition.RegexAbsent(regex)
    public fun fileName(glob: String): RuleCondition = RuleCondition.FileNameMatches(glob)
    public fun atLeastLines(lines: Int): RuleCondition = RuleCondition.LineCountAtLeast(lines)
    public fun containsAll(vararg needles: String): RuleCondition = RuleCondition.ContainsAll(needles.toList())

    public fun allOf(vararg parts: RuleCondition): RuleCondition = RuleCondition.And(parts.toList())

    public fun anyOf(vararg parts: RuleCondition): RuleCondition = RuleCondition.Or(parts.toList())

    public fun noneOf(vararg parts: RuleCondition): RuleCondition = RuleCondition.Not(RuleCondition.Or(parts.toList()))
}

/** Demonstrates condition composition; used by the lane tests. */
public fun sampleCompositeCondition(): RuleCondition =
    (Conditions.present("class\\s+\\w+") and !Conditions.present("abstract\\s+class")) or
        Conditions.fileName("**/*Test.kt")
