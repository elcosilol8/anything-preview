package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.Severity

/**
 * DSL for configuring analysis runs and declaring project-local rules.
 *
 * ```kotlin
 * val config = analysisConfig {
 *     disable("todo-markers")
 *     severity("LINE_TOO_LONG", Severity.ERROR)
 *     rule("max-line") { option("limit", "100") }
 *     exclude("build output")
 *     minimumSeverity = Severity.WARNING
 * }
 * ```
 */

@DslMarker
public annotation class AnalysisDsl

@AnalysisDsl
public class RuleConfigBuilder {
    public var enabled: Boolean = true
    public var severityOverride: Severity? = null
    private val options = LinkedHashMap<String, String>()

    public fun option(key: String, value: String) {
        options[key] = value
    }

    public fun option(key: String, value: Int) {
        options[key] = value.toString()
    }

    public fun option(key: String, value: Boolean) {
        options[key] = value.toString()
    }

    internal fun build(): RuleConfig = RuleConfig(enabled, severityOverride, options.toMap())
}

@AnalysisDsl
public class AnalysisConfigBuilder {
    private val rules = LinkedHashMap<String, RuleConfig>()
    private val includes = ArrayList<String>()
    private val excludes = ArrayList<String>()

    public var minimumSeverity: Severity = Severity.HINT
    public var respectSuppressions: Boolean = true

    public fun rule(id: String, block: RuleConfigBuilder.() -> Unit) {
        val builder = RuleConfigBuilder()
        builder.block()
        rules[id] = builder.build()
    }

    public fun disable(vararg ids: String) {
        for (id in ids) rules[id] = RuleConfig(enabled = false)
    }

    public fun enable(vararg ids: String) {
        for (id in ids) rules[id] = RuleConfig(enabled = true)
    }

    public fun severity(id: String, severity: Severity) {
        val existing = rules[id] ?: RuleConfig()
        rules[id] = existing.copy(severityOverride = severity)
    }

    public fun include(vararg patterns: String) {
        includes.addAll(patterns)
    }

    public fun exclude(vararg patterns: String) {
        excludes.addAll(patterns)
    }

    public fun excludeGenerated() {
        exclude("**/build/**", "**/.git/**", "**/generated/**", "**/*.class")
    }

    public fun onlyCategories(vararg categories: RuleCategory) {
        val wanted = categories.toSet()
        for (rule in RuleCatalog.all()) {
            if (rule.descriptor.category !in wanted) {
                rules[rule.descriptor.id] = RuleConfig(enabled = false)
            }
        }
    }

    public fun disableCategory(category: RuleCategory) {
        for (rule in RuleCatalog.all()) {
            if (rule.descriptor.category == category) {
                rules[rule.descriptor.id] = RuleConfig(enabled = false)
            }
        }
    }

    internal fun build(): ExpansionConfig = ExpansionConfig(
        rules = rules.toMap(),
        includePatterns = includes.toList(),
        excludePatterns = excludes.toList(),
        minimumSeverity = minimumSeverity,
        respectSuppressions = respectSuppressions,
    )
}

public fun analysisConfig(block: AnalysisConfigBuilder.() -> Unit): ExpansionConfig {
    val builder = AnalysisConfigBuilder()
    builder.block()
    return builder.build()
}

/** Builder for one project-local rule with a regex check. */
@AnalysisDsl
public class RuleBuilder(private val id: String) {
    public var code: String = id.uppercase().replace('-', '_')
    public var severity: Severity = Severity.WARNING
    public var category: RuleCategory = RuleCategory.CORRECTNESS
    public var title: String = id
    public var description: String = ""
    public var rationale: String = ""
    public var badExample: String = ""
    public var goodExample: String = ""
    public var extensions: Set<String> = emptySet()
    private var checkBody: ((dev.rotalexdev.anything.preview.analysis.AnalysisFile, RuleContext) -> Unit)? =
        null

    public fun check(body: (dev.rotalexdev.anything.preview.analysis.AnalysisFile, RuleContext) -> Unit) {
        checkBody = body
    }

    /** Convenience: report every regex match with [message]. */
    public fun regex(pattern: String, message: String) {
        val compiled = Regex(pattern)
        checkBody = { file, context ->
            for (match in TextSearch.findAll(file.text, compiled)) {
                context.report(descriptor(), match.span(file), message)
            }
        }
    }

    /** Convenience: report when [needle] appears in the file. */
    public fun contains(needle: String, message: String) {
        checkBody = { file, context ->
            if (needle in file.text) {
                context.reportAt(descriptor(), needle, message)
            }
        }
    }

    internal fun descriptor(): RuleDescriptor = RuleDescriptor(
        id = id,
        code = code,
        severity = severity,
        category = category,
        title = title,
        description = description.ifEmpty { title },
        rationale = rationale.ifEmpty { description.ifEmpty { title } },
        badExample = badExample,
        goodExample = goodExample,
        extensions = extensions,
    )

    internal fun build(): ExpansionRule {
        val body = checkBody
            ?: error("rule '$id' has no check body")
        return LambdaRule(descriptor(), body)
    }
}

public fun rule(id: String, block: RuleBuilder.() -> Unit): ExpansionRule {
    val builder = RuleBuilder(id)
    builder.block()
    return builder.build()
}

/** Builder collecting rules into a [RuleSet]. */
@AnalysisDsl
public class RuleSetBuilder(private val name: String) {
    private val rules = ArrayList<ExpansionRule>()

    public fun add(rule: ExpansionRule) {
        rules.add(rule)
    }

    public fun addAll(rules: Iterable<ExpansionRule>) {
        this.rules.addAll(rules)
    }

    public fun rule(id: String, block: RuleBuilder.() -> Unit) {
        rules.add(dev.rotalexdev.anything.preview.analysis.expansion.rule(id, block))
    }

    public fun category(category: RuleCategory) {
        rules.addAll(
            RuleCatalog.all().filter { it.descriptor.category == category },
        )
    }

    public fun allBuiltins() {
        rules.addAll(RuleCatalog.all())
    }

    internal fun build(): RuleSet = RuleSet(name, rules)
}

public fun ruleSet(name: String, block: RuleSetBuilder.() -> Unit): RuleSet {
    val builder = RuleSetBuilder(name)
    builder.block()
    return builder.build()
}
