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

/** Use dash list markers. */
public val mdListMarkerRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.list-marker",
        title = "Use dash list markers",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.list-marker",
        tags = listOf("markdown", "lists"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^(\\s*)\\*\\s+",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241- ",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Consistent list markers render predictably.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("* First item"),
        afterLines = listOf("- First item"),
    ),
)

/** Use 1. for ordered list items. */
public val mdOrderedListOnesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.ordered-list-ones",
        title = "Use 1. for ordered list items",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.ordered-list-ones",
        tags = listOf("markdown", "lists"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^(\\s*)\\d+\\.\\s+",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u002411. ",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Renderers renumber ordered lists automatically.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("2. Second step"),
        afterLines = listOf("1. Second step"),
    ),
)

/** Add link text. */
public val mdLinkEmptyTextRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.link-empty-text",
        title = "Add link text",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.link-empty-text",
        tags = listOf("markdown", "links", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "\\[\\]\\((https?://[^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "[link](\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Empty link text is invisible to screen readers.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("See [](https://example.com)."),
        afterLines = listOf("See [link](https://example.com)."),
    ),
)

/** Add image alt text placeholder. */
public val mdImageAltRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.image-alt",
        title = "Add image alt text placeholder",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.image-alt",
        tags = listOf("markdown", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "!\\[\\]\\(([^)]+)\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "![TODO: describe image](\u00241)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Images need alt text for screen readers.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("![](diagram.png)"),
        afterLines = listOf("![TODO: describe image](diagram.png)"),
    ),
)

/** Wrap bare URLs in angle brackets. */
public val mdBareUrlRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.bare-url",
        title = "Wrap bare URLs in angle brackets",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.bare-url",
        tags = listOf("markdown", "links"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "(?<![(\\[<])(https?://[^\\s)]+)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Angle brackets make autolinks unambiguous.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("See https://example.com for details."),
        afterLines = listOf("See <https://example.com> for details."),
    ),
)

/** Add language to code fence. */
public val mdCodeFenceLanguageRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.code-fence-language",
        title = "Add language to code fence",
        category = RuleCategory.DOCUMENTATION,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.code-fence-language",
        tags = listOf("markdown", "code"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^```\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "```text",
        maxMatches = 1,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "A fence language enables syntax highlighting.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("```", "hello", "```"),
        afterLines = listOf("```text", "hello", "```"),
    ),
)

/** Remove trailing spaces in headings. */
public val mdTrailingSpacesHeadingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.trailing-spaces-heading",
        title = "Remove trailing spaces in headings",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.trailing-spaces-heading",
        tags = listOf("markdown", "whitespace"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^(#{1,6}\\s+.*?)[ \\t]+\u0024",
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
        explanation = "Trailing spaces are invisible noise.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("# Greeter   "),
        afterLines = listOf("# Greeter"),
    ),
)

/** Collapse multiple blank lines. */
public val mdMultipleBlankLinesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.multiple-blank-lines",
        title = "Collapse multiple blank lines",
        category = RuleCategory.WHITESPACE,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.multiple-blank-lines",
        tags = listOf("markdown", "whitespace"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "\\n{3,}",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.COLLAPSE_BLANK_LINES,
        replacement = "\n\n",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "More than one blank line adds no meaning.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("First.", "", "", "", "Second."),
        afterLines = listOf("First.", "", "Second."),
    ),
)

/** Use asterisks for emphasis. */
public val mdEmphasisUnderscoreRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.emphasis-underscore",
        title = "Use asterisks for emphasis",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.emphasis-underscore",
        tags = listOf("markdown", "emphasis"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "(?<![\\w])_([^_\\n]+)_(?![\\w])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "*\u00241*",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Asterisk emphasis works inside words in more renderers.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("This is _important_."),
        afterLines = listOf("This is *important*."),
    ),
)

/** Use asterisks for strong emphasis. */
public val mdStrongUnderscoreRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.strong-underscore",
        title = "Use asterisks for strong emphasis",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.strong-underscore",
        tags = listOf("markdown", "emphasis"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "__([^_\\n]+)__",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "**\u00241**",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Consistent emphasis markers simplify tooling.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("This is __critical__."),
        afterLines = listOf("This is **critical**."),
    ),
)

/** Space table pipes. */
public val mdTablePipeSpacingRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.table-pipe-spacing",
        title = "Space table pipes",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.table-pipe-spacing",
        tags = listOf("markdown", "tables"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "\\|\\s*([^|\\n]+?)\\s*\\|",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "| \u00241 |",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Spaced pipes keep tables readable as plain text.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("|name|"),
        afterLines = listOf("| name |"),
    ),
)

/** Add space after blockquote marker. */
public val mdBlockquoteSpaceRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.blockquote-space",
        title = "Add space after blockquote marker",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.blockquote-space",
        tags = listOf("markdown", "quotes"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^>([^ >\\n])",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "> \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Blockquote markers read better with a space.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf(">quoted text"),
        afterLines = listOf("> quoted text"),
    ),
)

/** Normalize horizontal rules. */
public val mdHorizontalRuleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.horizontal-rule",
        title = "Normalize horizontal rules",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.horizontal-rule",
        tags = listOf("markdown", "style"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^\\*{3,}\\s*\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "---",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "--- is the conventional thematic break.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("***"),
        afterLines = listOf("---"),
    ),
)

/** Replace <br> with blank line. */
public val mdHtmlBrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.html-br",
        title = "Replace <br> with blank line",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.html-br",
        tags = listOf("markdown", "html"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "<br\\s*/?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\n",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Markdown paragraphs replace HTML line breaks.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("First<br>Second"),
        afterLines = listOf("First", "Second"),
    ),
)

/** Convert TODO to task list item. */
public val mdTodoCheckboxRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.todo-checkbox",
        title = "Convert TODO to task list item",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.todo-checkbox",
        tags = listOf("markdown", "tasks"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^-\\s+TODO:\\s*(.+)\u0024",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "- [ ] \u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Task list items render as checkboxes.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("- TODO: write docs"),
        afterLines = listOf("- [ ] write docs"),
    ),
)

/** Lowercase done checkbox. */
public val mdDoneCheckboxCaseRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.done-checkbox-case",
        title = "Lowercase done checkbox",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.done-checkbox-case",
        tags = listOf("markdown", "tasks"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "^-\\s+\\[X\\]",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "- [x]",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Lowercase x is the portable checked marker.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("- [X] write docs"),
        afterLines = listOf("- [x] write docs"),
    ),
)

/** Use double quotes for link titles. */
public val mdLinkTitleQuotesRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.link-title-quotes",
        title = "Use double quotes for link titles",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.link-title-quotes",
        tags = listOf("markdown", "links"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "\\]\\((\\S+)\\s+'([^']+)'\\)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "](\u00241 \"\u00242\")",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Double quotes are the conventional link title form.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("[docs](https://example.com 'Docs')"),
        afterLines = listOf("[docs](https://example.com \"Docs\")"),
    ),
)

/** Inline reference links hint. */
public val mdReferenceLinkInlineRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "md.reference-link-inline",
        title = "Inline reference links hint",
        category = RuleCategory.MARKDOWN,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "md.reference-link-inline",
        tags = listOf("markdown", "links"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.md"),
        pattern = "\\[([^\\]]+)\\]\\[(\\w+)\\]",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "[\u00241](#\u00242)",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Inline links keep the target next to the text.",
    ),
    example = RuleExample(
        fileName = "README.md",
        beforeLines = listOf("[install][setup]"),
        afterLines = listOf("[install](#setup)"),
    ),
)

/** Add HTML doctype. */
public val htmlDoctypeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.doctype",
        title = "Add HTML doctype",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.doctype",
        tags = listOf("html", "document"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "^(<html)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<!DOCTYPE html>\n\u00241",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "The doctype selects standards mode rendering.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<html lang=\"en\">"),
        afterLines = listOf("<!DOCTYPE html>", "<html lang=\"en\">"),
    ),
)

/** Add lang attribute to html. */
public val htmlLangAttributeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.lang-attribute",
        title = "Add lang attribute to html",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.lang-attribute",
        tags = listOf("html", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<html(?![^>]*\\blang=)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<html lang=\"en\">",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Screen readers need the document language.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<html>"),
        afterLines = listOf("<html lang=\"en\">"),
    ),
)

/** Add charset meta. */
public val htmlCharsetMetaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.charset-meta",
        title = "Add charset meta",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.charset-meta",
        tags = listOf("html", "document"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "(<head>)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\n<meta charset=\"utf-8\">",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "Charset must be declared early to avoid mojibake.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<head>"),
        afterLines = listOf("<head>", "<meta charset=\"utf-8\">"),
    ),
)

/** Add viewport meta. */
public val htmlViewportMetaRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.viewport-meta",
        title = "Add viewport meta",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.viewport-meta",
        tags = listOf("html", "mobile"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "(<meta charset=\"utf-8\">)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "\u00241\n<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = false,
        explanation = "Without a viewport meta mobile browsers zoom out.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<meta charset=\"utf-8\">"),
        afterLines = listOf(
            "<meta charset=\"utf-8\">",
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">",
        ),
    ),
)

/** Add alt attribute to img. */
public val htmlImgAltRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.img-alt",
        title = "Add alt attribute to img",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.img-alt",
        tags = listOf("html", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<img(?![^>]*\\balt=)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<img\u00241 alt=\"\">",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Every img needs alt text, empty for decorative images.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<img src=\"star.png\">"),
        afterLines = listOf("<img src=\"star.png\" alt=\"\">"),
    ),
)

/** Add type to button. */
public val htmlButtonTypeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.button-type",
        title = "Add type to button",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.button-type",
        tags = listOf("html", "forms"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<button(?![^>]*\\btype=)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<button type=\"button\"\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Buttons default to submit inside forms.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<button>Save</button>"),
        afterLines = listOf("<button type=\"button\">Save</button>"),
    ),
)

/** Associate label with input hint. */
public val htmlInputLabelRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.input-label",
        title = "Associate label with input hint",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.input-label",
        tags = listOf("html", "accessibility", "forms"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<input id=\"(\\w+)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<label for=\"\u00241\">\u00241</label><input id=\"\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = false,
        explanation = "Inputs need programmatic labels.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<input id=\"email\">"),
        afterLines = listOf("<label for=\"email\">email</label><input id=\"email\">"),
    ),
)

/** Add rel noopener to target blank. */
public val htmlTargetBlankRelRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.target-blank-rel",
        title = "Add rel noopener to target blank",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "html.target-blank-rel",
        tags = listOf("html", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "target=\"_blank\"(?![^>]*rel=)",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "target=\"_blank\" rel=\"noopener noreferrer\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "target=_blank without noopener exposes window.opener.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<a href=\"https://example.com\" target=\"_blank\">x</a>"),
        afterLines = listOf("<a href=\"https://example.com\" target=\"_blank\" rel=\"noopener noreferrer\">x</a>"),
    ),
)

/** Upgrade http links to https. */
public val htmlHttpLinkRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.http-link",
        title = "Upgrade http links to https",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "html.http-link",
        tags = listOf("html", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "href=\"http://([^\"]+)\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "href=\"https://\u00241\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "HTTPS protects users from network tampering.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<a href=\"http://example.com\">x</a>"),
        afterLines = listOf("<a href=\"https://example.com\">x</a>"),
    ),
)

/** Flag inline styles. */
public val htmlInlineStyleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.inline-style",
        title = "Flag inline styles",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.inline-style",
        tags = listOf("html", "css"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "\\sstyle=\"[^\"]*\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.RISKY,
        priority = 20,
        idempotent = true,
        explanation = "Inline styles bypass the cascade and CSP.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<p style=\"color: red\">Hi</p>"),
        afterLines = listOf("<p>Hi</p>"),
    ),
)
