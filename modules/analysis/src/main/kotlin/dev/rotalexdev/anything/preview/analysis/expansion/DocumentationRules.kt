package dev.rotalexdev.anything.preview.analysis.expansion

import dev.rotalexdev.anything.preview.analysis.AnalysisFile
import dev.rotalexdev.anything.preview.analysis.Severity

/*
 * documentation rules. Each rule is a descriptor plus a lexical check;
 * spans point at the offending text and quick fixes are offered only when
 * the replacement is mechanical and safe.
 */

/**
 * TODOs without tracking references rot forever.
 */
public class DocTodoNoIssueRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-todo-no-issue",
        code = "DOC_TODO_NO_ISSUE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "TODO without issue reference",
        description = "TODOs without tracking references rot forever.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// TODO fix later",
        goodExample = "// TODO(#123) fix",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "TODO without issue reference")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("//\\s*TODO(?!\\s*\\(\\s*#?\\d+)")
    }
}

/**
 * FIXME marks known-broken code; track it.
 */
public class DocFixmeRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-fixme",
        code = "DOC_FIXME",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "FIXME present",
        description = "FIXME marks known-broken code; track it.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// FIXME broken",
        goodExample = "fix or file an issue",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "FIXME comment")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("//\\s*FIXME")
    }
}

/**
 * Hacks need an explanation and an exit plan.
 */
public class DocXxxHackRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-xxx-hack",
        code = "DOC_XXX_HACK",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "HACK/XXX comment",
        description = "Hacks need an explanation and an exit plan.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// HACK",
        goodExample = "explain why and when to remove",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "HACK/XXX comment")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("//\\s*(HACK|XXX)\\b")
    }
}

/**
 * Comment lines over 120 columns hurt review.
 */
public class DocCommentTooLongRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-comment-too-long",
        code = "DOC_COMMENT_TOO_LONG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Very long comment line",
        description = "Comment lines over 120 columns hurt review.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "200-char comment",
        goodExample = "wrap the comment",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val trimmed = line.trimStart()
            if ((trimmed.startsWith("//") || trimmed.startsWith("*")) &&
                line.length > 120
            ) {
                context.report(
                    descriptor,
                    file.lineSpan(lineNumber),
                    "Comment line is ${line.length} columns",
                )
            }
        }
    }
}

/**
 * Empty KDoc is noise.
 */
public class DocKdocEmptyRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-kdoc-empty",
        code = "DOC_KDOC_EMPTY",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Empty KDoc",
        description = "Empty KDoc is noise.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "/** */",
        goodExample = "write docs or remove",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Empty KDoc block")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("/\\*\\*\\s*\\*/")
    }
}

/**
 * Documented functions should document parameters.
 */
public class DocKdocParamMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-kdoc-param-missing",
        code = "DOC_KDOC_PARAM_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "KDoc @param missing",
        description = "Documented functions should document parameters.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "/** Loads. */ fun load(id: String)",
        goodExample = "@param id user id",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        val pattern = Regex("""fun\s+(\w+)\s*\(([^)]*)\)""")
        for (match in pattern.findAll(masked)) {
            context.checkCancelled()
            val params = match.groupValues[2]
            if (params.isBlank()) continue
            val before = masked.substring(
                maxOf(0, match.range.first - 600),
                match.range.first,
            )
            if ("/**" in before && "@param" !in before) {
                context.report(
                    descriptor,
                    file.span(match.range.first, match.range.last + 1),
                    "KDoc for ${match.groupValues[1]} lacks @param",
                )
            }
        }
    }
}

/**
 * Deprecations need migration guidance.
 */
public class DocDeprecatedNoMessageRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-deprecated-no-message",
        code = "DOC_DEPRECATED_NO_MESSAGE",
        severity = severityOverride ?: Severity.WARNING,
        category = RuleCategory.STYLE,
        title = "@Deprecated without message",
        description = "Deprecations need migration guidance.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "@Deprecated(\"\")",
        goodExample = "@Deprecated(\"Use loadUser\")",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@Deprecated with empty message")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Deprecated\\s*\\(\\s*\\\"\\\"\\s*\\)")
    }
}

/**
 * ReplaceWith enables automated migration.
 */
public class DocDeprecatedNoReplaceRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-deprecated-no-replace",
        code = "DOC_DEPRECATED_NO_REPLACE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "@Deprecated without ReplaceWith",
        description = "ReplaceWith enables automated migration.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "@Deprecated(\"old\")",
        goodExample = "@Deprecated(\"old\", ReplaceWith(\"new()\"))",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@Deprecated without ReplaceWith")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@Deprecated\\s*\\(\\s*\\\"[^\\\"]*\\\"\\s*\\)")
    }
}

/**
 * Suppressions should say why.
 */
public class DocSuppressNoReasonRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-suppress-no-reason",
        code = "DOC_SUPPRESS_NO_REASON",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "@Suppress without comment",
        description = "Suppressions should say why.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "@Suppress(\"UNCHECKED_CAST\")",
        goodExample = "add a comment explaining",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 6) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many @Suppress; verify each has a reason (" + matches.size + " occurrences, limit 6)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("@Suppress\\s*\\(")
    }
}

/**
 * Commented imports are dead weight.
 */
public class DocCommentedImportRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-commented-import",
        code = "DOC_COMMENTED_IMPORT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Commented import",
        description = "Commented imports are dead weight.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// import com.example.Foo",
        goodExample = "delete it",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "Commented-out import")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("^\\s*//\\s*import\\s+")
    }
}

/**
 * Source files in libraries carry license headers.
 */
public class DocLicenseHeaderMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-license-header-missing",
        code = "DOC_LICENSE_HEADER_MISSING",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "License header missing",
        description = "Source files in libraries carry license headers.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "no header",
        goodExample = "add license header",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val head = file.text.take(400)
        if ("Copyright" !in head &&
            "SPDX" !in head &&
            "Licensed" !in head
        ) {
            context.reportFile(descriptor, "No license header")
        }
    }
}

/**
 * @author tags go stale; version control knows.
 */
public class DocAuthorTagRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-author-tag",
        code = "DOC_AUTHOR_TAG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "@author tag",
        description = "@author tags go stale; version control knows.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "@author Jane",
        goodExample = "remove @author",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@author tag goes stale")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@author\\b")
    }
}

/**
 * @since tags are rarely maintained accurately.
 */
public class DocSinceTagRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-since-tag",
        code = "DOC_SINCE_TAG",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "@since tag",
        description = "@since tags are rarely maintained accurately.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "@since 1.0",
        goodExample = "remove or verify",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 4) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Many @since tags; verify accuracy (" + matches.size + " occurrences, limit 4)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("@since\\b")
    }
}

/**
 * KDoc links use [Name] syntax.
 */
public class DocLinkBrokenFormatRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-link-broken-format",
        code = "DOC_LINK_BROKEN_FORMAT",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Malformed KDoc link",
        description = "KDoc links use [Name] syntax.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "see {@link Foo}",
        goodExample = "see [Foo]",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Javadoc {@link} syntax in KDoc")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\{@link\\s")
    }
}

/**
 * Fenced code in KDoc should name the language.
 */
public class DocCodeFenceLanguageRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-code-fence-language",
        code = "DOC_CODE_FENCE_LANGUAGE",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Code fence without language",
        description = "Fenced code in KDoc should name the language.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "``` without kotlin",
        goodExample = "```kotlin",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "Code fence without language")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("^\\s*\\*\\s*```\\s*\$")
    }
}

/**
 * Complex public APIs benefit from a usage example.
 */
public class DocExampleMissingPublicRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-example-missing-public",
        code = "DOC_EXAMPLE_MISSING_PUBLIC",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Public API without example",
        description = "Complex public APIs benefit from a usage example.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "public fun configure(...) no example",
        goodExample = "add @sample or example",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val matches = TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)
        if (matches.size <= 25) return
        val first = matches.first()
        context.report(
            descriptor,
            first.span(file),
            "Large public API; check examples (" + matches.size + " occurrences, limit 25)",
        )
    }

    private companion object {
        val PATTERN: Regex = Regex("(?m)^public\\s+(fun|class)\\b")
    }
}

/**
 * Lorem ipsum and placeholder text must not ship.
 */
public class DocReadmeTodoRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-readme-todo",
        code = "DOC_README_TODO",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Placeholder text",
        description = "Lorem ipsum and placeholder text must not ship.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "Lorem ipsum dolor",
        goodExample = "real content",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Placeholder text")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("(?i)lorem ipsum|placeholder text|sample text here")
    }
}

/**
 * Documentation links should be https.
 */
public class DocUrlHttpRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-url-http",
        code = "DOC_URL_HTTP",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "http URL in docs",
        description = "Documentation links should be https.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "http://example.com/docs",
        goodExample = "https://example.com/docs",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "http URL; prefer https")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("http://(?!localhost|127\\.0\\.0\\.1|schemas\\.android\\.com|www\\.w3\\.org)")
    }
}

/**
 * Versions in comments go stale.
 */
public class DocVersionHardcodedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-version-hardcoded",
        code = "DOC_VERSION_HARDCODED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "Hardcoded version in comment",
        description = "Versions in comments go stale.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// since version 1.2.3 of the API",
        goodExample = "link the changelog",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "Hardcoded version in comment")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("//[^\\n]*\\bversion\\s+\\d+\\.\\d+\\.\\d+")
    }
}

/**
 * Comments restating the code add noise.
 */
public class DocCommentObviousRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-comment-obvious",
        code = "DOC_COMMENT_OBVIOUS",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Obvious comment",
        description = "Comments restating the code add noise.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "// increment i\\ni++",
        goodExample = "delete the comment",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for ((lineNumber, line) in TextSearch.numberedLines(file.text)) {
            context.checkCancelled()
            val match = PATTERN.find(line) ?: continue
            val span = file.lineSpan(
                lineNumber,
                match.range.first + 1,
                match.range.last + 2,
            )
            context.report(descriptor, span, "Comment restates the code")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("//\\s*(increment|decrement|return|set|get)\\s+\\w+\\s*\$")
    }
}

/**
 * Private declarations rarely need full KDoc.
 */
public class DocKdocOnPrivateRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-kdoc-on-private",
        code = "DOC_KDOC_ON_PRIVATE",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "KDoc on private",
        description = "Private declarations rarely need full KDoc.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "/** Helper. */ private fun x()",
        goodExample = "short comment or none",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "KDoc on private declaration")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("\\*/\\s*\\n\\s*private\\s+(fun|val|class)")
    }
}

/**
 * Packages with many files benefit from package docs.
 */
public class DocPackageDocMissingRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-package-doc-missing",
        code = "DOC_PACKAGE_DOC_MISSING",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "Package documentation",
        description = "Packages with many files benefit from package docs.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "no package-info",
        goodExample = "add package KDoc",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        if (file.path.endsWith("package-info.kt")) return
        val types = KotlinScanner.typeNames(file.text)
        if (types.size >= 3 && "/**" !in file.text.take(300)) {
            context.reportFile(
                descriptor,
                "File declares ${types.size} types without file KDoc",
            )
        }
    }
}

/**
 * Functions throwing documented exceptions should declare them.
 */
public class DocThrownNotDocumentedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-thrown-not-documented",
        code = "DOC_THROWN_NOT_DOCUMENTED",
        severity = severityOverride ?: Severity.INFO,
        category = RuleCategory.STYLE,
        title = "@throws missing",
        description = "Functions throwing documented exceptions should declare them.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "throw IllegalStateException without @throws",
        goodExample = "@throws IllegalStateException",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        val masked = KotlinScanner.masked(file.text)
        if ("throw " in masked &&
            "@throws" !in file.text &&
            "/**" in file.text
        ) {
            context.reportAt(
                descriptor,
                "throw ",
                "Throws without @throws documentation",
            )
        }
    }
}

/**
 * @return on Unit functions is noise.
 */
public class DocReturnUnitDocumentedRule(private val severityOverride: Severity? = null) : ExpansionRule {
    override val descriptor: RuleDescriptor = RuleDescriptor(
        id = "doc-return-unit-documented",
        code = "DOC_RETURN_UNIT_DOCUMENTED",
        severity = severityOverride ?: Severity.HINT,
        category = RuleCategory.STYLE,
        title = "@return on Unit",
        description = "@return on Unit functions is noise.",
        rationale = "Consistent style keeps large codebases reviewable and diffs small.",
        badExample = "@return Unit",
        goodExample = "remove @return",
        extensions = setOf("kt"),
    )

    override fun check(file: AnalysisFile, context: RuleContext) {
        if (!context.isEnabled(descriptor)) return
        for (match in TextSearch.findAll(KotlinScanner.masked(file.text), PATTERN)) {
            context.checkCancelled()
            context.report(descriptor, match.span(file), "@return Unit is noise")
        }
    }

    private companion object {
        val PATTERN: Regex = Regex("@return\\s+Unit\\b")
    }
}

/**
 * All documentation rules in this file.
 */
public fun documentationRules(): List<ExpansionRule> = listOf(
    DocTodoNoIssueRule(),
    DocFixmeRule(),
    DocXxxHackRule(),
    DocCommentTooLongRule(),
    DocKdocEmptyRule(),
    DocKdocParamMissingRule(),
    DocDeprecatedNoMessageRule(),
    DocDeprecatedNoReplaceRule(),
    DocSuppressNoReasonRule(),
    DocCommentedImportRule(),
    DocLicenseHeaderMissingRule(),
    DocAuthorTagRule(),
    DocSinceTagRule(),
    DocLinkBrokenFormatRule(),
    DocCodeFenceLanguageRule(),
    DocExampleMissingPublicRule(),
    DocReadmeTodoRule(),
    DocUrlHttpRule(),
    DocVersionHardcodedRule(),
    DocCommentObviousRule(),
    DocKdocOnPrivateRule(),
    DocPackageDocMissingRule(),
    DocThrownNotDocumentedRule(),
    DocReturnUnitDocumentedRule(),
)
