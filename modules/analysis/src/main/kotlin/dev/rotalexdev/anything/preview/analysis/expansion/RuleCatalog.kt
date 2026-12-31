package dev.rotalexdev.anything.preview.analysis.expansion

/**
 * Registry of every built-in expansion rule, grouped by category.
 * [all] is the full set; [byCategory] and [recommended] are the subsets
 * most integrations start from.
 */
public object RuleCatalog {
    public fun accessibility(): List<ExpansionRule> = accessibilityXmlRules() + composeA11yRules()

    public fun layout(): List<ExpansionRule> = layoutXmlRules()

    public fun resources(): List<ExpansionRule> = resourceRules() + drawableRules() +
        resourceNamingRules()

    public fun kotlin(): List<ExpansionRule> = kotlinRules1() + kotlinRules2() + kotlinRules3() + coroutineRules()

    public fun compose(): List<ExpansionRule> = composeRules1() + composeRules2()

    public fun performance(): List<ExpansionRule> = performanceRules()

    public fun security(): List<ExpansionRule> = securityRules()

    public fun manifest(): List<ExpansionRule> = manifestRules()

    public fun gradle(): List<ExpansionRule> = gradleRules()

    public fun i18n(): List<ExpansionRule> = i18nRules()

    public fun xml(): List<ExpansionRule> = xmlStructureRules()

    public fun style(): List<ExpansionRule> = styleRules() + namingRules() +
        documentationRules()

    public fun correctness(): List<ExpansionRule> = correctnessRules() + androidApiRules() + testingRules()

    public fun byCategory(category: RuleCategory): List<ExpansionRule> = when (category) {
        RuleCategory.ACCESSIBILITY -> accessibility()
        RuleCategory.LAYOUT -> layout()
        RuleCategory.RESOURCES -> resources()
        RuleCategory.KOTLIN -> kotlin()
        RuleCategory.COMPOSE -> compose()
        RuleCategory.PERFORMANCE -> performance()
        RuleCategory.SECURITY -> security()
        RuleCategory.MANIFEST -> manifest()
        RuleCategory.GRADLE -> gradle()
        RuleCategory.I18N -> i18n()
        RuleCategory.XML -> xml()
        RuleCategory.STYLE -> style()
        RuleCategory.CORRECTNESS -> correctness()
    }

    public fun all(): List<ExpansionRule> = RuleCategory.entries.flatMap { byCategory(it) }

    public fun allRuleSet(): RuleSet = RuleSet("all", all())

    /** Errors and warnings only: the set to enable first in a new project. */
    public fun recommended(): RuleSet = RuleSet(
        "recommended",
        all().filter {
            it.descriptor.severity == dev.rotalexdev.anything.preview.analysis.Severity.ERROR ||
                it.descriptor.severity == dev.rotalexdev.anything.preview.analysis.Severity.WARNING
        },
    )

    public fun forExtension(extension: String): RuleSet = RuleSet(
        "for-$extension",
        all().filter {
            it.descriptor.extensions.isEmpty() ||
                extension in it.descriptor.extensions
        },
    )

    public fun find(idOrCode: String): ExpansionRule? = all().firstOrNull {
        it.descriptor.id == idOrCode || it.descriptor.code == idOrCode
    }

    public val size: Int get() = all().size

    /** Markdown documentation for every rule, grouped by category. */
    public fun documentation(): String = buildString {
        append("# Analyzer rules\n\n")
        for (category in RuleCategory.entries) {
            val rules = byCategory(category)
            if (rules.isEmpty()) continue
            append("## ").append(category.label).append("\n\n")
            append(category.description).append("\n\n")
            for (rule in rules.sortedBy { it.descriptor.code }) {
                val descriptor = rule.descriptor
                append("### ").append(descriptor.code)
                append(" — ").append(descriptor.title).append("\n\n")
                append(descriptor.description).append("\n\n")
                append("- Severity: ").append(descriptor.severity.name).append("\n")
                append("- Extensions: ")
                append(
                    descriptor.extensions.joinToString(", ").ifEmpty { "all" },
                )
                append("\n")
                if (descriptor.badExample.isNotEmpty()) {
                    append("- Bad: `").append(descriptor.badExample).append("`\n")
                }
                if (descriptor.goodExample.isNotEmpty()) {
                    append("- Good: `").append(descriptor.goodExample).append("`\n")
                }
                append("\n")
            }
        }
    }
}
