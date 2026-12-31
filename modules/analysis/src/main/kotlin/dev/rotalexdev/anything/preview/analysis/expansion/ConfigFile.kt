package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.Severity

/**
 * Analyzer configuration from a properties-style file, so projects can
 * tune rules without code:
 *
 * ```
 * # comment
 * rule.accessibility-xml.missing-content-description.enabled=false
 * rule.KOTLIN_FORCE_UNWRAP.severity=error
 * rule.style-line-too-long.option.max=100
 * include=**&#47;*.kt
 * exclude=build output
 * minimumSeverity=warning
 * respectSuppressions=true
 * ```
 *
 * Unknown keys are collected as warnings instead of failing the load.
 */
public object ConfigFile {

    public data class LoadResult(public val config: ExpansionConfig, public val warnings: List<String>)

    public fun parse(text: String): LoadResult {
        val builder = Builder()
        for ((index, rawLine) in text.lines().withIndex()) {
            builder.line(index + 1, rawLine)
        }
        return builder.build()
    }

    private class Builder {
        private val warnings = ArrayList<String>()
        private val rules = LinkedHashMap<String, RuleConfig>()
        private val includes = ArrayList<String>()
        private val excludes = ArrayList<String>()
        private var minimumSeverity = Severity.HINT
        private var respectSuppressions = true

        private fun ruleConfig(id: String): RuleConfig = rules.getOrPut(id) { RuleConfig() }

        fun line(number: Int, rawLine: String) {
            val line = rawLine.trim()
            if (line.isEmpty() ||
                line.startsWith("#") ||
                line.startsWith("//")
            ) {
                return
            }
            val separator = line.indexOf('=')
            if (separator < 0) {
                warnings += "line $number: no '=' in '$line'"
                return
            }
            val key = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            apply(number, key, value)
        }

        private fun apply(number: Int, key: String, value: String) {
            when {
                key == "include" -> includes += value
                key == "exclude" -> excludes += value
                key == "minimumSeverity" -> {
                    minimumSeverity = parseSeverity(value) ?: run {
                        warnings += "line $number: " +
                            "unknown severity '$value'"
                        Severity.HINT
                    }
                }
                key == "respectSuppressions" ->
                    respectSuppressions = value.toBoolean()
                key.startsWith("rule.") -> ruleKey(number, key, value)
                key.startsWith("category.") &&
                    key.endsWith(".enabled") ->
                    categoryKey(number, key, value)
                else -> warnings += "line $number: unknown key '$key'"
            }
        }

        private fun ruleKey(number: Int, key: String, value: String) {
            val rest = key.removePrefix("rule.")
            when {
                rest.endsWith(".enabled") -> {
                    val id = rest.removeSuffix(".enabled")
                    rules[id] = ruleConfig(id).copy(
                        enabled = value.toBoolean(),
                    )
                }
                rest.endsWith(".severity") -> {
                    val id = rest.removeSuffix(".severity")
                    val severity = parseSeverity(value)
                    if (severity == null) {
                        warnings += "line $number: " +
                            "unknown severity '$value'"
                    } else {
                        rules[id] = ruleConfig(id).copy(
                            severityOverride = severity,
                        )
                    }
                }
                ".option." in rest -> {
                    val id = rest.substringBefore(".option.")
                    val option = rest.substringAfter(".option.")
                    val current = ruleConfig(id)
                    rules[id] = current.copy(
                        options = current.options + (option to value),
                    )
                }
                else ->
                    warnings += "line $number: " +
                        "unknown rule key '$key'"
            }
        }

        private fun categoryKey(number: Int, key: String, value: String) {
            val categoryName = key.removePrefix("category.")
                .removeSuffix(".enabled")
            val category = RuleCategory.entries.firstOrNull {
                it.name.equals(categoryName, ignoreCase = true) ||
                    it.label.equals(categoryName, ignoreCase = true)
            }
            if (category == null) {
                warnings += "line $number: " +
                    "unknown category '$categoryName'"
                return
            }
            for (rule in RuleCatalog.byCategory(category)) {
                val id = rule.descriptor.id
                rules[id] = ruleConfig(id).copy(
                    enabled = value.toBoolean(),
                )
            }
        }

        fun build(): LoadResult = LoadResult(
            ExpansionConfig(
                rules = rules,
                includePatterns = includes,
                excludePatterns = excludes,
                minimumSeverity = minimumSeverity,
                respectSuppressions = respectSuppressions,
            ),
            warnings,
        )
    }

    public fun parseSeverity(value: String): Severity? = when (value.lowercase()) {
        "error" -> Severity.ERROR
        "warning", "warn" -> Severity.WARNING
        "info", "information" -> Severity.INFO
        "hint" -> Severity.HINT
        else -> null
    }

    /** Serializes a config back to the properties format. */
    public fun render(config: ExpansionConfig): String = buildString {
        append("# analyzer configuration\n")
        append("minimumSeverity=")
            .append(config.minimumSeverity.name.lowercase()).append('\n')
        append("respectSuppressions=")
            .append(config.respectSuppressions).append('\n')
        for (pattern in config.includePatterns) {
            append("include=").append(pattern).append('\n')
        }
        for (pattern in config.excludePatterns) {
            append("exclude=").append(pattern).append('\n')
        }
        for ((id, rule) in config.rules.toSortedMap()) {
            if (!rule.enabled) {
                append("rule.").append(id).append(".enabled=false\n")
            }
            rule.severityOverride?.let { severity ->
                append("rule.").append(id).append(".severity=")
                    .append(severity.name.lowercase()).append('\n')
            }
            for ((option, value) in rule.options.toSortedMap()) {
                append("rule.").append(id).append(".option.")
                    .append(option).append('=').append(value).append('\n')
            }
        }
    }

    /** Later config wins per rule; patterns accumulate. */
    public fun merge(base: ExpansionConfig, overlay: ExpansionConfig): ExpansionConfig = ExpansionConfig(
        rules = base.rules + overlay.rules,
        includePatterns = base.includePatterns + overlay.includePatterns,
        excludePatterns = base.excludePatterns + overlay.excludePatterns,
        minimumSeverity = overlay.minimumSeverity,
        respectSuppressions = overlay.respectSuppressions,
    )
}
