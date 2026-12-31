package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisContext
import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Analyzer
import dev.rotalexdev.anything.preview.analysis.CollectingDiagnosticSink
import dev.rotalexdev.anything.preview.analysis.Diagnostic
import dev.rotalexdev.anything.preview.analysis.QuickFix
import dev.rotalexdev.anything.preview.analysis.Severity
import dev.rotalexdev.anything.preview.analysis.SourceSpan

/**
 * Expansion of API 10 (analyzer): a rule engine on top of the base
 * [Analyzer] surface.
 *
 * A rule is a [RuleDescriptor] (identity, severity, category, explanation,
 * examples) plus a check function. [RuleSetAnalyzer] adapts any set of
 * rules to the base [Analyzer] interface so the existing registry, caching
 * and sink machinery apply unchanged. Configuration (enable/disable,
 * severity override, per-rule options, include/exclude globs), suppression
 * comments and baselines are handled by the runner, not by each rule.
 */

public enum class RuleCategory(public val label: String, public val description: String) {
    ACCESSIBILITY("accessibility", "Screen-reader, touch-target and contrast problems"),
    LAYOUT("layout", "View hierarchy, sizing and constraint problems"),
    RESOURCES("resources", "Resource naming, values and organization"),
    KOTLIN("kotlin", "Kotlin correctness and idiom problems"),
    COMPOSE("compose", "Compose recomposition, state and API misuse"),
    PERFORMANCE("performance", "Allocations, blocking work and wasteful patterns"),
    SECURITY("security", "Secrets, cleartext, exported components, weak crypto"),
    MANIFEST("manifest", "AndroidManifest declarations and permissions"),
    GRADLE("gradle", "Build script reproducibility and hygiene"),
    I18N("i18n", "Hardcoded text, plurals, locale and RTL problems"),
    XML("xml", "XML structure and attribute problems"),
    STYLE("style", "Naming and formatting conventions"),
    CORRECTNESS("correctness", "Likely bugs independent of language"),
}

/**
 * Static description of one rule. [extensions] limits the files the rule
 * runs on (empty means all). Examples are short snippets shown in docs and
 * IDE hovers; they are part of the rule contract, not decoration.
 */
public data class RuleDescriptor(
    public val id: String,
    public val code: String,
    public val severity: Severity,
    public val category: RuleCategory,
    public val title: String,
    public val description: String,
    public val rationale: String,
    public val badExample: String,
    public val goodExample: String,
    public val extensions: Set<String> = emptySet(),
) {
    init {
        require(id.isNotBlank()) { "rule id must not be blank" }
        require(code.isNotBlank()) { "rule code must not be blank" }
        require(title.isNotBlank()) { "rule title must not be blank" }
    }

    public fun supports(file: AnalysisFile): Boolean = extensions.isEmpty() || file.extension in extensions

    public fun describe(): String = "$code [${category.label}] $title: $description"
}

/** Per-rule configuration: enablement, severity override and string options. */
public data class RuleConfig(
    public val enabled: Boolean = true,
    public val severityOverride: Severity? = null,
    public val options: Map<String, String> = emptyMap(),
) {
    public fun option(key: String, default: String): String = options[key] ?: default

    public fun intOption(key: String, default: Int): Int = options[key]?.toIntOrNull() ?: default

    public fun booleanOption(key: String, default: Boolean): Boolean = when (options[key]?.lowercase()) {
        "true", "yes", "1" -> true
        "false", "no", "0" -> false
        else -> default
    }
}

/** Whole-run configuration: per-rule settings plus path filters. */
public data class ExpansionConfig(
    public val rules: Map<String, RuleConfig> = emptyMap(),
    public val includePatterns: List<String> = emptyList(),
    public val excludePatterns: List<String> = emptyList(),
    public val minimumSeverity: Severity = Severity.HINT,
    public val respectSuppressions: Boolean = true,
) {
    public fun configFor(descriptor: RuleDescriptor): RuleConfig =
        rules[descriptor.id] ?: rules[descriptor.code] ?: RuleConfig()

    public fun isEnabled(descriptor: RuleDescriptor): Boolean = configFor(descriptor).enabled

    public fun severityFor(descriptor: RuleDescriptor): Severity =
        configFor(descriptor).severityOverride ?: descriptor.severity

    public fun acceptsPath(path: String): Boolean {
        if (includePatterns.isNotEmpty() &&
            includePatterns.none { PathMatcher.matches(it, path) }
        ) {
            return false
        }
        return excludePatterns.none { PathMatcher.matches(it, path) }
    }

    public fun withRule(id: String, config: RuleConfig): ExpansionConfig = copy(rules = rules + (id to config))

    public fun disabling(vararg ids: String): ExpansionConfig =
        copy(rules = rules + ids.associateWith { RuleConfig(enabled = false) })

    public fun onlyCategories(categories: Set<RuleCategory>): ExpansionConfig = copy(
        rules = rules + RuleCatalog.all()
            .filter { it.descriptor.category !in categories }
            .associate { it.descriptor.id to RuleConfig(enabled = false) },
    )
}

/** Simple `*`/`**` path matching for include/exclude patterns. */
public object PathMatcher {
    public fun matches(pattern: String, path: String): Boolean {
        val patternParts = pattern.trim('/').split('/').filter { it.isNotEmpty() }
        val pathParts = path.trim('/').split('/').filter { it.isNotEmpty() }
        return matchFrom(patternParts, 0, pathParts, 0)
    }

    private fun matchFrom(pattern: List<String>, patternIndex: Int, path: List<String>, pathIndex: Int): Boolean {
        if (patternIndex == pattern.size) return pathIndex == path.size
        val segment = pattern[patternIndex]
        if (segment == "**") {
            for (skip in pathIndex..path.size) {
                if (matchFrom(pattern, patternIndex + 1, path, skip)) return true
            }
            return false
        }
        if (pathIndex >= path.size) return false
        if (!segmentMatches(segment, path[pathIndex])) return false
        return matchFrom(pattern, patternIndex + 1, path, pathIndex + 1)
    }

    private fun segmentMatches(pattern: String, value: String): Boolean {
        val regex = buildString {
            append('^')
            for (ch in pattern) {
                when (ch) {
                    '*' -> append(".*")
                    '?' -> append('.')
                    else -> append(Regex.escape(ch.toString()))
                }
            }
            append('$')
        }
        return Regex(regex).matches(value)
    }
}

/** Services available to a rule while checking one file. */
public class RuleContext internal constructor(
    public val file: AnalysisFile,
    public val config: ExpansionConfig,
    private val sink: (Diagnostic) -> Unit,
    private val cancelled: () -> Boolean,
) {
    public val isCancelled: Boolean get() = cancelled()

    public fun checkCancelled() {
        if (isCancelled) {
            throw dev.rotalexdev.anything.preview.analysis.AnalysisCancelledException()
        }
    }

    public fun isEnabled(descriptor: RuleDescriptor): Boolean =
        config.isEnabled(descriptor) && descriptor.supports(file)

    public fun option(descriptor: RuleDescriptor, key: String, default: String): String =
        config.configFor(descriptor).option(key, default)

    public fun intOption(descriptor: RuleDescriptor, key: String, default: Int): Int =
        config.configFor(descriptor).intOption(key, default)

    /** Reports one diagnostic; severity comes from config/descriptor. */
    public fun report(
        descriptor: RuleDescriptor,
        span: SourceSpan,
        message: String,
        quickFix: QuickFix? = null,
        related: List<Pair<SourceSpan, String>> = emptyList(),
    ) {
        val severity = config.severityFor(descriptor)
        if (severity.ordinal > config.minimumSeverity.ordinal) return
        sink(
            Diagnostic(
                code = descriptor.code,
                severity = severity,
                message = message,
                span = span,
                source = descriptor.id,
                related = related,
                quickFix = quickFix,
            ),
        )
    }

    /** Reports at a whole-file span. */
    public fun reportFile(descriptor: RuleDescriptor, message: String, quickFix: QuickFix? = null) {
        report(descriptor, SourceSpan.file(file.path), message, quickFix)
    }

    /** Reports at the first occurrence of [needle], or file span when absent. */
    public fun reportAt(descriptor: RuleDescriptor, needle: String, message: String, quickFix: QuickFix? = null) {
        val index = file.text.indexOf(needle)
        val span = if (index >= 0) {
            file.span(index, index + needle.length)
        } else {
            SourceSpan.file(file.path)
        }
        report(descriptor, span, message, quickFix)
    }
}

/** One expansion rule. Implementations must be deterministic per file content. */
public interface ExpansionRule {
    public val descriptor: RuleDescriptor

    public fun check(file: AnalysisFile, context: RuleContext)
}

/** Rule defined by a lambda, for project-local checks. */
public class LambdaRule(
    override val descriptor: RuleDescriptor,
    private val body: (AnalysisFile, RuleContext) -> Unit,
) : ExpansionRule {
    override fun check(file: AnalysisFile, context: RuleContext) {
        body(file, context)
    }
}

/** A named set of rules with lookup and filtering helpers. */
public class RuleSet(public val name: String, rules: List<ExpansionRule>) {
    private val rules: List<ExpansionRule> = rules.toList()

    public val size: Int get() = rules.size

    public fun rules(): List<ExpansionRule> = rules

    public fun descriptors(): List<RuleDescriptor> = rules.map { it.descriptor }

    public fun byId(id: String): ExpansionRule? = rules.firstOrNull { it.descriptor.id == id }

    public fun byCode(code: String): ExpansionRule? = rules.firstOrNull { it.descriptor.code == code }

    public fun inCategory(category: RuleCategory): RuleSet =
        RuleSet("$name/${category.label}", rules.filter { it.descriptor.category == category })

    public fun forExtension(extension: String): RuleSet = RuleSet(
        "$name/$extension",
        rules.filter {
            it.descriptor.extensions.isEmpty() || extension in it.descriptor.extensions
        },
    )

    public operator fun plus(other: RuleSet): RuleSet = RuleSet("$name+${other.name}", rules + other.rules)

    public fun codes(): List<String> = descriptors().map { it.code }.sorted()

    /** Duplicate ids/codes inside the set; empty when well-formed. */
    public fun duplicates(): List<String> {
        val ids = descriptors().groupBy { it.id }.filter { it.value.size > 1 }.keys
        val codes = descriptors().groupBy { it.code }.filter { it.value.size > 1 }.keys
        return (ids + codes).sorted()
    }
}

/**
 * Adapts a [RuleSet] to the base [Analyzer] interface. Suppression comments
 * and the baseline filter diagnostics after rules run; a throwing rule
 * becomes one internal-error diagnostic and the rest continue.
 */
public class RuleSetAnalyzer(
    public val ruleSet: RuleSet,
    public val config: ExpansionConfig = ExpansionConfig(),
    public val baseline: Baseline = Baseline.EMPTY,
) : Analyzer {
    override val id: String = "expansion:" + ruleSet.name

    override val version: Int = 1

    override fun supports(file: AnalysisFile): Boolean = config.acceptsPath(file.path) &&
        ruleSet.rules().any { it.descriptor.supports(file) }

    override fun analyze(file: AnalysisFile, context: AnalysisContext) {
        val collecting = CollectingDiagnosticSink()
        val ruleContext = RuleContext(
            file = file,
            config = config,
            sink = { diagnostic -> collecting.report(diagnostic) },
            cancelled = { context.isCancelled },
        )
        for (rule in ruleSet.rules()) {
            context.checkCancelled()
            if (!config.isEnabled(rule.descriptor)) continue
            if (!rule.descriptor.supports(file)) continue
            try {
                rule.check(file, ruleContext)
            } catch (cancelled: dev.rotalexdev.anything.preview.analysis.AnalysisCancelledException) {
                throw cancelled
            } catch (failure: Throwable) {
                collecting.report(
                    Diagnostic(
                        code = "RULE_INTERNAL_ERROR",
                        severity = Severity.ERROR,
                        message = "Rule ${rule.descriptor.id} failed on ${file.path}: " +
                            (failure.message ?: failure::class.simpleName),
                        span = SourceSpan.file(file.path),
                        source = rule.descriptor.id,
                    ),
                )
            }
        }
        val suppressions = if (config.respectSuppressions) {
            Suppressions.parse(file)
        } else {
            Suppressions.NONE
        }
        for (diagnostic in collecting.diagnostics()) {
            if (suppressions.isSuppressed(diagnostic)) continue
            if (baseline.contains(diagnostic, file)) continue
            context.sink.report(diagnostic)
        }
    }
}

/** Convenience: run [ruleSet] over [files] and collect diagnostics. */
public fun runRules(
    ruleSet: RuleSet,
    files: List<AnalysisFile>,
    config: ExpansionConfig = ExpansionConfig(),
    baseline: Baseline = Baseline.EMPTY,
): List<Diagnostic> {
    val registry = dev.rotalexdev.anything.preview.analysis.AnalyzerRegistry()
    registry.register(RuleSetAnalyzer(ruleSet, config, baseline))
    return registry.run(files).diagnostics
}
