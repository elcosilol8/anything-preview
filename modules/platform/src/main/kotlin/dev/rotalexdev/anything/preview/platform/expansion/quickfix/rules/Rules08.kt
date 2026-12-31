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

/** Remove inline event handlers. */
public val htmlInlineHandlerRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.inline-handler",
        title = "Remove inline event handlers",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "html.inline-handler",
        tags = listOf("html", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "\\son(click|load|error)=\"[^\"]*\"",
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
        explanation = "Inline handlers break under a strict CSP.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<button onclick=\"save()\">Save</button>"),
        afterLines = listOf("<button>Save</button>"),
    ),
)

/** Remove javascript: URLs. */
public val htmlJavascriptUrlRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.javascript-url",
        title = "Remove javascript: URLs",
        category = RuleCategory.SECURITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.ERROR,
        diagnosticCode = "html.javascript-url",
        tags = listOf("html", "security"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "href=\"javascript:[^\"]*\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "href=\"#\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "javascript: URLs are an XSS vector.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<a href=\"javascript:alert(1)\">x</a>"),
        afterLines = listOf("<a href=\"#\">x</a>"),
    ),
)

/** Add autocomplete to password input. */
public val htmlAutocompletePasswordRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.autocomplete-password",
        title = "Add autocomplete to password input",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.autocomplete-password",
        tags = listOf("html", "forms"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<input type=\"password\"(?![^>]*autocomplete)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<input type=\"password\" autocomplete=\"current-password\"\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Autocomplete hints help password managers.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<input type=\"password\" name=\"pw\">"),
        afterLines = listOf("<input type=\"password\" autocomplete=\"current-password\" name=\"pw\">"),
    ),
)

/** Add inputmode to numeric input. */
public val htmlInputmodeNumericRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.inputmode-numeric",
        title = "Add inputmode to numeric input",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.inputmode-numeric",
        tags = listOf("html", "forms", "mobile"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<input type=\"number\"(?![^>]*inputmode)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<input type=\"number\" inputmode=\"numeric\"\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "inputmode shows the right mobile keyboard.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<input type=\"number\" name=\"count\">"),
        afterLines = listOf("<input type=\"number\" inputmode=\"numeric\" name=\"count\">"),
    ),
)

/** Add title to iframe. */
public val htmlIframeTitleRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.iframe-title",
        title = "Add title to iframe",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.iframe-title",
        tags = listOf("html", "accessibility"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<iframe(?![^>]*\\btitle=)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<iframe title=\"Embedded content\"\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Screen readers announce iframe titles.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<iframe src=\"https://example.com\"></iframe>"),
        afterLines = listOf("<iframe title=\"Embedded content\" src=\"https://example.com\"></iframe>"),
    ),
)

/** Add scope to table headers. */
public val htmlTableScopeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.table-scope",
        title = "Add scope to table headers",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.table-scope",
        tags = listOf("html", "accessibility", "tables"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<th(?![^>]*\\bscope=)([^>]*?)>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<th scope=\"col\"\u00241>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Scope tells screen readers which cells a header describes.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<th>Name</th>"),
        afterLines = listOf("<th scope=\"col\">Name</th>"),
    ),
)

/** Flag skipped heading levels. */
public val htmlHeadingSkipHintRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.heading-skip-hint",
        title = "Flag skipped heading levels",
        category = RuleCategory.ACCESSIBILITY,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.heading-skip-hint",
        tags = listOf("html", "accessibility", "headings"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<h1>([^<]*)</h1>\\s*<h3>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<h1>\u00241</h1>\n<h2>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Heading levels should not skip.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<h1>Title</h1>", "<h3>Section</h3>"),
        afterLines = listOf("<h1>Title</h1>", "<h2>Section</h3>"),
    ),
)

/** Replace empty href with #. */
public val htmlEmptyHrefRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.empty-href",
        title = "Replace empty href with #",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.empty-href",
        tags = listOf("html", "links"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "href=\"\"",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "href=\"#\"",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Empty href reloads the current page.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<a href=\"\">x</a>"),
        afterLines = listOf("<a href=\"#\">x</a>"),
    ),
)

/** Normalize br tag. */
public val htmlSelfClosingBrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.self-closing-br",
        title = "Normalize br tag",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.self-closing-br",
        tags = listOf("html", "syntax"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<br\\s*/>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<br>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Void elements need no self-closing slash in HTML.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("First<br/>Second"),
        afterLines = listOf("First<br>Second"),
    ),
)

/** Replace <center> with <div>. */
public val htmlDeprecatedCenterRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-center",
        title = "Replace <center> with <div>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-center",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)center(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241div\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Centering is a layout concern for CSS.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<center>text</center>"),
        afterLines = listOf("<div>text</div>"),
    ),
)

/** Replace <font> with <span>. */
public val htmlDeprecatedFontRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-font",
        title = "Replace <font> with <span>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-font",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)font(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241span\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Font presentation belongs in CSS.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<font>text</font>"),
        afterLines = listOf("<span>text</span>"),
    ),
)

/** Replace <b> with <strong>. */
public val htmlDeprecatedBRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-b",
        title = "Replace <b> with <strong>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-b",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)b(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241strong\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "strong conveys importance, b only weight.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<b>text</b>"),
        afterLines = listOf("<strong>text</strong>"),
    ),
)

/** Replace <i> with <em>. */
public val htmlDeprecatedIRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-i",
        title = "Replace <i> with <em>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-i",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)i(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241em\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "em conveys emphasis, i only italics.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<i>text</i>"),
        afterLines = listOf("<em>text</em>"),
    ),
)

/** Replace <s> with <del>. */
public val htmlDeprecatedSRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-s",
        title = "Replace <s> with <del>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-s",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)s(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241del\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "del conveys deleted content.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<s>text</s>"),
        afterLines = listOf("<del>text</del>"),
    ),
)

/** Replace <strike> with <del>. */
public val htmlDeprecatedStrikeRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-strike",
        title = "Replace <strike> with <del>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-strike",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)strike(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241del\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "del conveys deleted content.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<strike>text</strike>"),
        afterLines = listOf("<del>text</del>"),
    ),
)

/** Replace <tt> with <code>. */
public val htmlDeprecatedTtRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-tt",
        title = "Replace <tt> with <code>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-tt",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)tt(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241code\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "code conveys code, tt only monospace.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<tt>text</tt>"),
        afterLines = listOf("<code>text</code>"),
    ),
)

/** Replace <big> with <span>. */
public val htmlDeprecatedBigRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-big",
        title = "Replace <big> with <span>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-big",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)big(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241span\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Font size belongs in CSS.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<big>text</big>"),
        afterLines = listOf("<span>text</span>"),
    ),
)

/** Replace <nobr> with <span>. */
public val htmlDeprecatedNobrRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-nobr",
        title = "Replace <nobr> with <span>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-nobr",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)nobr(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241span\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Line breaking belongs in CSS.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<nobr>text</nobr>"),
        afterLines = listOf("<span>text</span>"),
    ),
)

/** Replace <acronym> with <abbr>. */
public val htmlDeprecatedAcronymRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-acronym",
        title = "Replace <acronym> with <abbr>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-acronym",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)acronym(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241abbr\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "abbr replaced acronym in HTML5.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<acronym>text</acronym>"),
        afterLines = listOf("<abbr>text</abbr>"),
    ),
)

/** Replace <dir> with <ul>. */
public val htmlDeprecatedDirRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-dir",
        title = "Replace <dir> with <ul>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-dir",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)dir(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241ul\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "ul replaced dir in HTML5.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<dir>text</dir>"),
        afterLines = listOf("<ul>text</ul>"),
    ),
)

/** Replace <menuitem> with <li>. */
public val htmlDeprecatedMenuitemRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-menuitem",
        title = "Replace <menuitem> with <li>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-menuitem",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)menuitem(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241li\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "menuitem was removed from HTML.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<menuitem>text</menuitem>"),
        afterLines = listOf("<li>text</li>"),
    ),
)

/** Replace <basefont> with <span>. */
public val htmlDeprecatedBasefontRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-basefont",
        title = "Replace <basefont> with <span>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-basefont",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)basefont(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241span\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Base font presentation belongs in CSS.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<basefont>text</basefont>"),
        afterLines = listOf("<span>text</span>"),
    ),
)

/** Replace <frame> with <iframe>. */
public val htmlDeprecatedFrameRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-frame",
        title = "Replace <frame> with <iframe>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-frame",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)frame(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241iframe\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Frames were removed from HTML5.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<frame>text</frame>"),
        afterLines = listOf("<iframe>text</iframe>"),
    ),
)

/** Replace <frameset> with <div>. */
public val htmlDeprecatedFramesetRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "html.deprecated-frameset",
        title = "Replace <frameset> with <div>",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "html.deprecated-frameset",
        tags = listOf("html", "semantics", "deprecated"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.html", "**/*.htm"),
        pattern = "<(/?)frameset(\\s[^>]*)?>",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = "<\u00241div\u00242>",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.REVIEW,
        priority = 50,
        idempotent = true,
        explanation = "Framesets were removed from HTML5.",
    ),
    example = RuleExample(
        fileName = "index.html",
        beforeLines = listOf("<frameset>text</frameset>"),
        afterLines = listOf("<div>text</div>"),
    ),
)

/** Remove unit from zero px. */
public val cssZeroUnitPxRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.zero-unit-px",
        title = "Remove unit from zero px",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.zero-unit-px",
        tags = listOf("css", "units"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = ":\\s*0px\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": 0",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Zero needs no unit.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("margin: 0px;"),
        afterLines = listOf("margin: 0;"),
    ),
)

/** Remove unit from zero em. */
public val cssZeroUnitEmRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.zero-unit-em",
        title = "Remove unit from zero em",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.zero-unit-em",
        tags = listOf("css", "units"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = ":\\s*0em\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": 0",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Zero needs no unit.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("padding: 0em;"),
        afterLines = listOf("padding: 0;"),
    ),
)

/** Remove unit from zero rem. */
public val cssZeroUnitRemRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.zero-unit-rem",
        title = "Remove unit from zero rem",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.zero-unit-rem",
        tags = listOf("css", "units"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = ":\\s*0rem\\b",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": 0",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Zero needs no unit.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("gap: 0rem;"),
        afterLines = listOf("gap: 0;"),
    ),
)

/** Remove unit from zero percent. */
public val cssZeroUnitPercentRule: RuleSpec = RuleSpec(
    identity = RuleIdentity(
        id = "css.zero-unit-percent",
        title = "Remove unit from zero percent",
        category = RuleCategory.HTML_CSS,
        kind = QuickFixKind.QUICK_FIX,
        severity = Severity.WARNING,
        diagnosticCode = "css.zero-unit-percent",
        tags = listOf("css", "units"),
    ),
    match = RuleMatch(
        fileGlobs = listOf("**/*.css", "**/*.scss"),
        pattern = ":\\s*0%",
        condition = RuleCondition.Always(),
        multiline = true,
    ),
    transform = RuleTransform(
        kind = TransformKind.REGEX_REPLACE,
        replacement = ": 0",
        maxMatches = Int.MAX_VALUE,
    ),
    safety = RuleSafety(
        level = SafetyLevel.SAFE,
        priority = 80,
        idempotent = true,
        explanation = "Zero needs no unit.",
    ),
    example = RuleExample(
        fileName = "styles.css",
        beforeLines = listOf("width: 0%;"),
        afterLines = listOf("width: 0;"),
    ),
)
