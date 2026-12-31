package dev.rotalexdev.anything.preview.platform.expansion.parser.formats

import dev.rotalexdev.anything.preview.platform.Severity
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.AssistanceSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.BlockCommentSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.BlockStyle
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.DeclarationPattern
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageDiagnosticRule
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageIdentity
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LanguageSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.LexicalSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SnippetSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.StringSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.StructureSpec
import dev.rotalexdev.anything.preview.platform.expansion.parser.core.SymbolKind
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.Grammar
import dev.rotalexdev.anything.preview.platform.expansion.parser.grammar.grammar

/** HTML language definition for the expansion parser catalog. */
public val htmlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "html",
        displayName = "HTML",
        extensions = listOf(
            "html",
            "htm",
            "xhtml",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-html",
        ),
        aliases = listOf(
            "html",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "html",
            "head",
            "body",
            "title",
            "meta",
            "link",
            "script",
            "style",
            "div",
            "span",
            "p",
            "a",
            "img",
            "ul",
            "ol",
            "li",
            "table",
            "thead",
            "tbody",
            "tr",
            "td",
            "th",
            "form",
            "input",
            "button",
            "label",
            "select",
            "option",
            "textarea",
            "nav",
            "header",
            "footer",
            "main",
            "section",
            "article",
            "aside",
            "h1",
            "h2",
            "h3",
            "h4",
            "h5",
            "h6",
            "br",
            "hr",
            "strong",
            "em",
            "code",
            "pre",
            "blockquote",
            "figure",
            "figcaption",
            "video",
            "audio",
            "source",
            "canvas",
            "svg",
            "path",
        ),
        typeNames = setOf(
            "text",
            "password",
            "email",
            "number",
            "checkbox",
            "radio",
            "submit",
            "hidden",
            "file",
            "date",
            "color",
            "range",
        ),
        builtins = setOf(
            "class",
            "id",
            "href",
            "src",
            "alt",
            "role",
            "aria-label",
            "data-testid",
            "onclick",
        ),
        operators = listOf(
            "=",
            "/",
            "<",
            ">",
            "!",
        ),
        lineComments = listOf(),
        blockComments = listOf(
            BlockCommentSpec(
                start = "<!--",
                end = "-->",
                nested = false,
            ),
        ),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.TAGS,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.TAG,
                regex = "<([A-Za-z][A-Za-z0-9-]*)",
                nameGroup = 1,
                description = "HTML element tag",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "id=\"([A-Za-z_][A-Za-z0-9_-]*)\"",
                nameGroup = 1,
                description = "HTML id attribute",
            ),
        ),
        foldingPairs = listOf(
            "<" to ">",
        ),
        indentOpeners = listOf(
            "<",
        ),
        indentClosers = listOf(
            ">",
        ),
        statementTerminators = listOf(),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "tag",
                title = "HTML element",
                body = listOf(
                    "<\u00241>\u00242</\u00241>",
                    "\u00240",
                ),
                description = "Insert a HTML element",
            ),
            SnippetSpec(
                trigger = "attr",
                title = "HTML attribute",
                body = listOf(
                    "\u00241=\"\u00242\"",
                    "\u00240",
                ),
                description = "Insert a HTML attribute",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "HTML comment",
                body = listOf(
                    "<!-- \u00241 -->",
                    "\u00240",
                ),
                description = "Insert a HTML comment",
            ),
            SnippetSpec(
                trigger = "doc",
                title = "HTML document",
                body = listOf(
                    "<\u00241>",
                    "  \u00240",
                    "</\u00241>",
                ),
                description = "Insert a HTML document skeleton",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "html-forbidden",
                regex = "marquee",
                message = "'marquee' is discouraged in HTML",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "html-inline-handler",
                regex = "\\bon(click|load|error)\\s*=",
                message = "Inline event handlers hurt CSP",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "html-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in HTML source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "html-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in HTML",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "<!DOCTYPE html>",
            "<html lang=\"en\">",
            "  <head><title>Greeter</title></head>",
            "  <body>",
            "    <main><h1>Hello</h1></main>",
            "  </body>",
            "</html>",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "marquee",
        ),
    ),
)

/** Grammar sketch for HTML: declarations, statements and expressions. */
public fun htmlGrammar(): Grammar = grammar("html", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'<'", "Identifier", "Block")
        alt("'>'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("'='", "Expression", "Block")
        alt("';'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}

/** CSS language definition for the expansion parser catalog. */
public val cssSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "css",
        displayName = "CSS",
        extensions = listOf(
            "css",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-css",
        ),
        aliases = listOf(
            "css",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "color",
            "background",
            "background-color",
            "font-family",
            "font-size",
            "font-weight",
            "line-height",
            "margin",
            "padding",
            "border",
            "border-radius",
            "display",
            "position",
            "top",
            "right",
            "bottom",
            "left",
            "width",
            "height",
            "max-width",
            "min-height",
            "flex",
            "grid",
            "gap",
            "align-items",
            "justify-content",
            "text-align",
            "content",
            "cursor",
            "overflow",
            "opacity",
            "transform",
            "transition",
            "animation",
            "box-shadow",
            "outline",
            "z-index",
        ),
        typeNames = setOf(
            "px",
            "em",
            "rem",
            "vh",
            "vw",
            "percent",
            "fr",
            "deg",
            "s",
            "ms",
        ),
        builtins = setOf(
            "var",
            "calc",
            "rgb",
            "rgba",
            "hsl",
            "hsla",
            "url",
            "linear-gradient",
            "radial-gradient",
            "repeat",
            "minmax",
            "clamp",
        ),
        operators = listOf(
            ":",
            ";",
            ",",
            ">",
            "+",
            "~",
            "*",
            "#",
            ".",
        ),
        lineComments = listOf(),
        blockComments = listOf(
            BlockCommentSpec(
                start = "/*",
                end = "*/",
                nested = false,
            ),
        ),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.RULE,
                regex = "^([.#][A-Za-z_][A-Za-z0-9_-]*)\\s*\\{",
                nameGroup = 1,
                description = "CSS selector rule",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^\\s*([a-z-]+)\\s*:",
                nameGroup = 1,
                description = "CSS property",
            ),
        ),
        foldingPairs = listOf(
            "{" to "}",
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "{",
            "(",
            "[",
        ),
        indentClosers = listOf(
            "}",
            ")",
            "]",
        ),
        statementTerminators = listOf(
            ";",
        ),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "CSS function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a CSS function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "CSS conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "CSS if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "CSS loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "CSS for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "CSS class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a CSS class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "css-forbidden",
                regex = "!important",
                message = "'!important' is discouraged in CSS",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "css-important",
                regex = "!important",
                message = "Avoid !important; fix specificity instead",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "css-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "CSS type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "css-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in CSS; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "css-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in CSS",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            ".greeter {",
            "  color: #112233;",
            "  display: flex;",
            "  gap: 8px;",
            "  padding: 16px;",
            "}",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for CSS: declarations, statements and expressions. */
public fun cssGrammar(): Grammar = grammar("css", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'{'", "Identifier", "Block")
        alt("'}'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("':'", "Expression", "Block")
        alt("';'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}

/** SCSS language definition for the expansion parser catalog. */
public val scssSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "scss",
        displayName = "SCSS",
        extensions = listOf(
            "scss",
            "sass",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-scss",
        ),
        aliases = listOf(
            "scss",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "mixin",
            "include",
            "function",
            "return",
            "if",
            "else",
            "for",
            "each",
            "while",
            "extend",
            "import",
            "use",
            "forward",
            "media",
            "supports",
            "keyframes",
            "content",
            "debug",
            "warn",
            "error",
            "at-root",
        ),
        typeNames = setOf(
            "color",
            "number",
            "string",
            "list",
            "map",
            "bool",
            "null",
        ),
        builtins = setOf(
            "lighten",
            "darken",
            "mix",
            "rgba",
            "percentage",
            "round",
            "ceil",
            "floor",
            "nth",
            "length",
            "join",
            "append",
            "map-get",
        ),
        operators = listOf(
            ":",
            ";",
            ",",
            ">",
            "+",
            "~",
            "*",
            "#",
            ".",
            "&",
            "\u0024",
        ),
        lineComments = listOf(
            "//",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "/*",
                end = "*/",
                nested = false,
            ),
        ),
        strings = listOf(
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.BRACES,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.RULE,
                regex = "^([.#][A-Za-z_][A-Za-z0-9_-]*)\\s*\\{",
                nameGroup = 1,
                description = "SCSS selector rule",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "^\\\u0024([A-Za-z_][A-Za-z0-9_-]*)\\s*:",
                nameGroup = 1,
                description = "SCSS variable",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "@mixin\\s+([A-Za-z_][A-Za-z0-9_-]*)",
                nameGroup = 1,
                description = "SCSS mixin",
            ),
        ),
        foldingPairs = listOf(
            "{" to "}",
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "{",
            "(",
            "[",
        ),
        indentClosers = listOf(
            "}",
            ")",
            "]",
        ),
        statementTerminators = listOf(
            ";",
        ),
        annotationPrefix = "@",
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "SCSS function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a SCSS function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "SCSS conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "SCSS if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "SCSS loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "SCSS for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "SCSS class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a SCSS class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "scss-debug-output",
                regex = "\\bdebug\\b",
                message = "Debug output via debug should not ship in SCSS",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scss-forbidden",
                regex = "!global",
                message = "'!global' is discouraged in SCSS",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scss-global",
                regex = "!global",
                message = "Global assignment hides data flow",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scss-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "SCSS type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scss-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in SCSS; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "scss-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in SCSS",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "\u0024brand: #112233;",
            ".greeter {",
            "  color: \u0024brand;",
            "  display: flex;",
            "  &:hover {",
            "    color: lighten(\u0024brand, 10%);",
            "  }",
            "}",
        ),
        debugPrintToken = "debug",
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for SCSS: declarations, statements and expressions. */
public fun scssGrammar(): Grammar = grammar("scss", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'{'", "Identifier", "Block")
        alt("'}'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("':'", "Expression", "Block")
        alt("';'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}

/** Markdown language definition for the expansion parser catalog. */
public val markdownSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "markdown",
        displayName = "Markdown",
        extensions = listOf(
            "md",
            "markdown",
            "mdx",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-markdown",
        ),
        aliases = listOf(
            "markdown",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "TODO",
            "NOTE",
            "WARNING",
            "IMPORTANT",
            "TIP",
            "CAUTION",
        ),
        typeNames = setOf(
            "heading",
            "paragraph",
            "list",
            "table",
            "code",
            "link",
            "image",
            "blockquote",
        ),
        builtins = setOf(
            "https",
            "http",
            "mailto",
        ),
        operators = listOf(
            "#",
            "*",
            "_",
            "`",
            "[",
            "]",
            "(",
            ")",
            ">",
            "-",
            "|",
        ),
        lineComments = listOf(),
        blockComments = listOf(
            BlockCommentSpec(
                start = "<!--",
                end = "-->",
                nested = false,
            ),
        ),
        strings = listOf(),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^#{1,6}\\s+(.+)\u0024",
                nameGroup = 1,
                description = "Markdown heading",
            ),
        ),
        foldingPairs = listOf(
            "(" to ")",
            "[" to "]",
        ),
        indentOpeners = listOf(
            "(",
            "[",
        ),
        indentClosers = listOf(
            ")",
            "]",
        ),
        statementTerminators = listOf(),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "section",
                title = "Markdown section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Markdown section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Markdown entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Markdown entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Markdown comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Markdown comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Markdown block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Markdown block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "markdown-forbidden",
                regex = "<script",
                message = "'<script' is discouraged in Markdown",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "md-raw-script",
                regex = "<script",
                message = "Raw script tags in Markdown are an XSS risk",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "markdown-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Markdown source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "markdown-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Markdown",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "# Greeter",
            "A small **example** document.",
            "- First item",
            "- Second item",
            "`inline code` and [a link](https://example.com).",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Markdown: declarations, statements and expressions. */
public fun markdownGrammar(): Grammar = grammar("markdown", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'#'", "Identifier", "Block")
        alt("'-'", "Identifier", "Group", "Block")
        alt("Statement")
    }
    rule("Block") {
        alt("'{'", "Program", "'}'")
        alt("Statement")
    }
    rule("Group") {
        alt("'('", "ExpressionList", "')'")
        epsilon()
    }
    rule("Statement") {
        alt("';'", "Expression", "Block")
        alt("'{'", "Expression")
        alt("Expression")
    }
    rule("ExpressionList") {
        alt("Expression", "ExpressionTail")
        epsilon()
    }
    rule("ExpressionTail") {
        alt("','", "Expression", "ExpressionTail")
        epsilon()
    }
    rule("Expression") {
        alt("Term", "OperatorTail")
    }
    rule("OperatorTail") {
        alt("Operator", "Term", "OperatorTail")
        epsilon()
    }
    rule("Term") {
        alt("Identifier")
        alt("Literal")
        alt("Group")
    }
    rule("Identifier") {
        alt("'identifier'")
    }
    rule("Literal") {
        alt("'string'")
        alt("'number'")
    }
    rule("Operator") {
        alt("'+'")
        alt("'-'")
        alt("'*'")
        alt("'/'")
    }
}
