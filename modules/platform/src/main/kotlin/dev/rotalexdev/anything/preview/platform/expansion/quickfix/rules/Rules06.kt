package dev.rotalexdev.anything.preview.platform.expansion.quickfix.rules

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

/** Enable configuration cache. */
public val gradleConfigurationCacheRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "gradle.configuration-cache",
        title = "Enable configuration cache",
        category = RuleCategory.PERFORMANCE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "gradle.configuration-cache",
        tags = listOf("gradle", "performance"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/gradle.properties"),
        pattern = "org\\.gradle\\.configuration-cache\\s*=\\s*false",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "org.gradle.configuration-cache=true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Configuration cache skips re-running build scripts.",
    ),
    example = RuleExample(
        fileName = "gradle.properties",
        beforeLines = listOf("org.gradle.configuration-cache=false"),
        afterLines = listOf("org.gradle.configuration-cache=true"),
    ),
)

/** Remove trailing comma in JSON. */
public val jsonTrailingCommaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.trailing-comma",
        title = "Remove trailing comma in JSON",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.trailing-comma",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = ",(\\s*[}\\]])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Trailing commas are invalid JSON.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{", "  \"name\": \"greeter\",", "}"),
        afterLines = listOf("{", "  \"name\": \"greeter\"", "}"),
    ),
)

/** Use double quotes in JSON. */
public val jsonSingleQuotesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.single-quotes",
        title = "Use double quotes in JSON",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.single-quotes",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = "'([^']*)'",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "JSON strings require double quotes.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{'name': 'greeter'}"),
        afterLines = listOf("{\"name\": \"greeter\"}"),
    ),
)

/** Quote JSON object keys. */
public val jsonUnquotedKeyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.unquoted-key",
        title = "Quote JSON object keys",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.unquoted-key",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = "([{,]\\s*)([A-Za-z_][A-Za-z0-9_]*)\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\"\u00242\":",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "JSON keys must be quoted strings.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{name: \"greeter\"}"),
        afterLines = listOf("{\"name\": \"greeter\"}"),
    ),
)

/** Lowercase JSON true. */
public val jsonTrueCasingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.true-casing",
        title = "Lowercase JSON true",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.true-casing",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = ":\\s*True\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "JSON literals are lowercase.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{\"enabled\": True}"),
        afterLines = listOf("{\"enabled\": true}"),
    ),
)

/** Lowercase JSON false. */
public val jsonFalseCasingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.false-casing",
        title = "Lowercase JSON false",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.false-casing",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = ":\\s*False\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": false",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "JSON literals are lowercase.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{\"enabled\": False}"),
        afterLines = listOf("{\"enabled\": false}"),
    ),
)

/** Lowercase JSON null. */
public val jsonNullCasingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.null-casing",
        title = "Lowercase JSON null",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.null-casing",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = ":\\s*None\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": null",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "JSON null is lowercase; None is Python.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{\"value\": None}"),
        afterLines = listOf("{\"value\": null}"),
    ),
)

/** Replace NaN with null in JSON. */
public val jsonNanToNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.nan-to-null",
        title = "Replace NaN with null in JSON",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.nan-to-null",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = ":\\s*NaN\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": null",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "NaN is not valid JSON.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{\"ratio\": NaN}"),
        afterLines = listOf("{\"ratio\": null}"),
    ),
)

/** Replace Infinity with null in JSON. */
public val jsonInfinityToNullRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.infinity-to-null",
        title = "Replace Infinity with null in JSON",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.infinity-to-null",
        tags = listOf("json", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = ":\\s*Infinity\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": null",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Infinity is not valid JSON.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{\"limit\": Infinity}"),
        afterLines = listOf("{\"limit\": null}"),
    ),
)

/** Remove // comments from JSON. */
public val jsonCommentRemovalRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.comment-removal",
        title = "Remove // comments from JSON",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.comment-removal",
        tags = listOf("json", "syntax", "cleanup"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = "^\\s*//.*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.DELETE_MATCHING_LINES,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Standard JSON has no comments.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("  // TODO: rename", "  \"name\": \"greeter\""),
        afterLines = listOf("  \"name\": \"greeter\""),
    ),
)

/** Flag duplicate JSON keys. */
public val jsonDuplicateKeyHintRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "json.duplicate-key-hint",
        title = "Flag duplicate JSON keys",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "json.duplicate-key-hint",
        tags = listOf("json", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.json"),
        pattern = "\"(\\w+)\"\\s*:\\s*[^,}\\n]+,\\s*\"\\1\"\\s*:",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241\": /* duplicate key */",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Duplicate keys silently keep the last value.",
    ),
    example = RuleExample(
        fileName = "data.json",
        beforeLines = listOf("{\"name\": \"a\", \"name\": \"b\"}"),
        afterLines = listOf("{\"name\": /* duplicate key */ \"b\"}"),
    ),
)

/** Replace tab indentation in YAML. */
public val yamlTabIndentRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.tab-indent",
        title = "Replace tab indentation in YAML",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.tab-indent",
        tags = listOf("yaml", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = "^\\t",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "  ",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "YAML forbids tabs for indentation.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("\tname: greeter"),
        afterLines = listOf("  name: greeter"),
    ),
)

/** Replace YAML yes with true. */
public val yamlYesToTrueRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.yes-to-true",
        title = "Replace YAML yes with true",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.yes-to-true",
        tags = listOf("yaml", "boolean"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = ":\\s*yes\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "YAML 1.2 treats yes as a string, not a boolean.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("enabled: yes"),
        afterLines = listOf("enabled: true"),
    ),
)

/** Replace YAML no with false. */
public val yamlNoToFalseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.no-to-false",
        title = "Replace YAML no with false",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.no-to-false",
        tags = listOf("yaml", "boolean"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = ":\\s*no\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": false",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "YAML 1.2 treats no as a string, not a boolean.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("enabled: no"),
        afterLines = listOf("enabled: false"),
    ),
)

/** Replace YAML on with true. */
public val yamlOnToTrueRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.on-to-true",
        title = "Replace YAML on with true",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.on-to-true",
        tags = listOf("yaml", "boolean"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = ":\\s*on\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": true",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "YAML 1.2 treats on as a string, not a boolean.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("enabled: on"),
        afterLines = listOf("enabled: true"),
    ),
)

/** Replace YAML off with false. */
public val yamlOffToFalseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.off-to-false",
        title = "Replace YAML off with false",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.off-to-false",
        tags = listOf("yaml", "boolean"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = ":\\s*off\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": false",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "YAML 1.2 treats off as a string, not a boolean.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("enabled: off"),
        afterLines = listOf("enabled: false"),
    ),
)

/** Replace YAML ~ with null. */
public val yamlNullTildeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.null-tilde",
        title = "Replace YAML ~ with null",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.null-tilde",
        tags = listOf("yaml", "null"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = ":\\s*~\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": null",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Explicit null is clearer than the tilde shorthand.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("value: ~"),
        afterLines = listOf("value: null"),
    ),
)

/** Quote YAML version strings. */
public val yamlQuoteVersionRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.quote-version",
        title = "Quote YAML version strings",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.quote-version",
        tags = listOf("yaml", "types"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = "^version:\\s*(\\d+\\.\\d+)\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "version: \"\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Unquoted 1.10 parses as the float 1.1.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("version: 1.10"),
        afterLines = listOf("version: \"1.10\""),
    ),
)

/** Quote YAML boolean-like strings. */
public val yamlQuoteBoolStringRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.quote-bool-string",
        title = "Quote YAML boolean-like strings",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.quote-bool-string",
        tags = listOf("yaml", "types"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = "^(\\w+):\\s*(y|n)\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241: \"\u00242\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Single y/n can parse as booleans in YAML 1.1.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("answer: y"),
        afterLines = listOf("answer: \"y\""),
    ),
)

/** Add YAML document start marker. */
public val yamlDocumentStartRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "yaml.document-start",
        title = "Add YAML document start marker",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "yaml.document-start",
        tags = listOf("yaml", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.yaml", "**/*.yml"),
        pattern = "^(name:.*)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "---\n\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "The --- marker makes document boundaries explicit.",
    ),
    example = RuleExample(
        fileName = "config.yaml",
        beforeLines = listOf("name: greeter"),
        afterLines = listOf("---", "name: greeter"),
    ),
)

/** Flag duplicate TOML tables. */
public val tomlDuplicateTableHintRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "toml.duplicate-table-hint",
        title = "Flag duplicate TOML tables",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "toml.duplicate-table-hint",
        tags = listOf("toml", "correctness"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.toml"),
        pattern = "^\\[(\\w+)\\]\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "[\u00241] # check for duplicate table",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Defining a TOML table twice is an error.",
    ),
    example = RuleExample(
        fileName = "config.toml",
        beforeLines = listOf("[package]"),
        afterLines = listOf("[package] # check for duplicate table"),
    ),
)

/** Quote TOML keys with dots. */
public val tomlQuoteKeyRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "toml.quote-key",
        title = "Quote TOML keys with dots",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "toml.quote-key",
        tags = listOf("toml", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.toml"),
        pattern = "^([\\w-]+)\\.([\\w-]+)\\s*=",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\"\u00241.\u00242\" =",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Dotted keys create nested tables unless quoted.",
    ),
    example = RuleExample(
        fileName = "config.toml",
        beforeLines = listOf("server.port = 8080"),
        afterLines = listOf("\"server.port\" = 8080"),
    ),
)

/** Quote env values containing spaces. */
public val envQuoteSpacesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "env.quote-spaces",
        title = "Quote env values containing spaces",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "env.quote-spaces",
        tags = listOf("env", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/.env", "**/*.env"),
        pattern = "^([A-Z_]+)=([^\\\"\\n]*\\s[^\\\"\\n]*)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241=\"\u00242\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Unquoted spaces break env file parsers.",
    ),
    example = RuleExample(
        fileName = ".env",
        beforeLines = listOf("GREETING=hello world"),
        afterLines = listOf("GREETING=\"hello world\""),
    ),
)

/** Remove export prefix from env file. */
public val envExportPrefixRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "env.export-prefix",
        title = "Remove export prefix from env file",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "env.export-prefix",
        tags = listOf("env", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/.env", "**/*.env"),
        pattern = "^export\\s+([A-Z_]+=)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Docker env files do not understand export.",
    ),
    example = RuleExample(
        fileName = ".env",
        beforeLines = listOf("export PORT=8080"),
        afterLines = listOf("PORT=8080"),
    ),
)

/** Use # comments in INI files. */
public val iniSemicolonCommentRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "ini.semicolon-comment",
        title = "Use # comments in INI files",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "ini.semicolon-comment",
        tags = listOf("ini", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.ini", "**/*.cfg"),
        pattern = "^;\\s*(.*)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "# \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "# is the portable INI comment marker.",
    ),
    example = RuleExample(
        fileName = "config.ini",
        beforeLines = listOf("; server settings"),
        afterLines = listOf("# server settings"),
    ),
)

/** Use = separator in properties. */
public val propertiesColonSeparatorRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "properties.colon-separator",
        title = "Use = separator in properties",
        category = RuleCategory.JSON_YAML,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "properties.colon-separator",
        tags = listOf("properties", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.properties"),
        pattern = "^([\\w.-]+):\\s*(.+)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241=\u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "The = separator is the conventional properties form.",
    ),
    example = RuleExample(
        fileName = "app.properties",
        beforeLines = listOf("server.port: 8080"),
        afterLines = listOf("server.port=8080"),
    ),
)

/** Add space after heading hashes. */
public val mdHeadingSpaceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.heading-space",
        title = "Add space after heading hashes",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.heading-space",
        tags = listOf("markdown", "headings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^(#{1,6})([^ #\\n])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241 \u00242",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "ATX headings require a space after the hashes.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("#Greeter"),
        afterLines = listOf("# Greeter"),
    ),
)

/** Remove closing heading hashes. */
public val mdHeadingTrailingHashRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.heading-trailing-hash",
        title = "Remove closing heading hashes",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.heading-trailing-hash",
        tags = listOf("markdown", "headings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^(#{1,6}\\s+.*?)\\s+#+\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Closing hashes add noise without meaning.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("## Install ##"),
        afterLines = listOf("## Install"),
    ),
)
