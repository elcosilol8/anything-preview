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

/** JSON language definition for the expansion parser catalog. */
public val jsonSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "json",
        displayName = "JSON",
        extensions = listOf(
            "json",
            "jsonc",
            "json5",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-json",
        ),
        aliases = listOf(
            "json",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "true",
            "false",
            "null",
        ),
        typeNames = setOf(
            "string",
            "number",
            "boolean",
            "object",
            "array",
        ),
        builtins = setOf(
            "name",
            "version",
            "dependencies",
            "scripts",
            "author",
            "license",
            "main",
        ),
        operators = listOf(
            ":",
            ",",
        ),
        lineComments = listOf(),
        blockComments = listOf(),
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
                kind = SymbolKind.KEY,
                regex = "\"([A-Za-z_][A-Za-z0-9_]*)\"\\s*:",
                nameGroup = 1,
                description = "JSON object key",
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
                trigger = "pair",
                title = "JSON key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a JSON entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "JSON section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a JSON section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "JSON list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a JSON list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "JSON comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a JSON comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "json-forbidden",
                regex = "NaN",
                message = "'NaN' is discouraged in JSON",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "json-trailing-comma",
                regex = ",\\s*[}\\]]",
                message = "Trailing commas are invalid JSON",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "json-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "JSON type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "json-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in JSON; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "json-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in JSON",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "{",
            "  \"name\": \"greeter\",",
            "  \"version\": \"1.0.0\",",
            "  \"private\": true,",
            "  \"count\": 3",
            "}",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "NaN",
        ),
    ),
)

/** Grammar sketch for JSON: declarations, statements and expressions. */
public fun jsonGrammar(): Grammar = grammar("json", "Program") {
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
        alt("','", "Expression")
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

/** YAML language definition for the expansion parser catalog. */
public val yamlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "yaml",
        displayName = "YAML",
        extensions = listOf(
            "yaml",
            "yml",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-yaml",
        ),
        aliases = listOf(
            "yaml",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "true",
            "false",
            "null",
            "yes",
            "no",
            "on",
            "off",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "float",
            "boolean",
            "sequence",
            "mapping",
            "timestamp",
        ),
        builtins = setOf(
            "name",
            "version",
            "services",
            "image",
            "ports",
            "environment",
            "volumes",
            "depends_on",
            "build",
            "command",
        ),
        operators = listOf(
            ":",
            "-",
            "?",
            "|",
            ">",
            "&",
            "*",
            "!",
            "%",
            "@",
            "`",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(),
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
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.INDENTATION,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Za-z_][A-Za-z0-9_-]*)\\s*:",
                nameGroup = 1,
                description = "YAML mapping key",
            ),
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^([A-Za-z_][A-Za-z0-9_-]*):\\s*\u0024",
                nameGroup = 1,
                description = "YAML section",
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
                trigger = "pair",
                title = "YAML key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a YAML entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "YAML section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a YAML section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "YAML list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a YAML list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "YAML comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a YAML comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "yaml-forbidden",
                regex = "\\\t",
                message = "'\t' is discouraged in YAML",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "yaml-tab-indent",
                regex = "^\\t",
                message = "YAML forbids tab indentation",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "yaml-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "YAML type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "yaml-pass-only",
                regex = "^\\s*pass\\s*\u0024",
                message = "pass-only body in YAML is probably unfinished",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "yaml-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in YAML",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "name: greeter",
            "version: 1.0.0",
            "services:",
            "  app:",
            "    image: greeter:latest",
            "    ports:",
            "      - \"8080:80\"",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for YAML: declarations, statements and expressions. */
public fun yamlGrammar(): Grammar = grammar("yaml", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("':'", "Identifier", "Block")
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

/** TOML language definition for the expansion parser catalog. */
public val tomlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "toml",
        displayName = "TOML",
        extensions = listOf(
            "toml",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-toml",
        ),
        aliases = listOf(
            "toml",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "true",
            "false",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "float",
            "boolean",
            "datetime",
            "array",
            "table",
        ),
        builtins = setOf(
            "package",
            "name",
            "version",
            "edition",
            "dependencies",
            "features",
            "profile",
            "release",
            "debug",
        ),
        operators = listOf(
            "=",
            ".",
            ",",
            "[",
            "]",
            "{",
            "}",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(),
        strings = listOf(
            StringSpec(
                quote = "\"\"\"",
                multiline = true,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'''",
                multiline = true,
                escapes = false,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "\"",
                multiline = false,
                escapes = true,
                prefixes = listOf(),
            ),
            StringSpec(
                quote = "'",
                multiline = false,
                escapes = false,
                prefixes = listOf(),
            ),
        ),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "^\\[([A-Za-z0-9_.-]+)\\]",
                nameGroup = 1,
                description = "TOML table header",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^([A-Za-z_][A-Za-z0-9_-]*)\\s*=",
                nameGroup = 1,
                description = "TOML key",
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
                trigger = "pair",
                title = "TOML key value",
                body = listOf(
                    "\u00241: \u00242",
                    "\u00240",
                ),
                description = "Insert a TOML entry",
            ),
            SnippetSpec(
                trigger = "section",
                title = "TOML section",
                body = listOf(
                    "[\u00241]",
                    "\u00242 = \u00240",
                ),
                description = "Insert a TOML section",
            ),
            SnippetSpec(
                trigger = "list",
                title = "TOML list",
                body = listOf(
                    "- \u00241",
                    "- \u00242",
                    "\u00240",
                ),
                description = "Insert a TOML list",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "TOML comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a TOML comment",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "toml-forbidden",
                regex = "NaN",
                message = "'NaN' is discouraged in TOML",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "toml-duplicate-key",
                regex = "^(\\w+)\\s*=.*\\n\\1\\s*=",
                message = "Duplicate TOML keys are invalid",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "toml-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in TOML source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "toml-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in TOML",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "[package]",
            "name = \"greeter\"",
            "version = \"1.0.0\"",
            "edition = \"2021\"",
            "[dependencies]",
            "serde = \"1.0\"",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "NaN",
        ),
    ),
)

/** Grammar sketch for TOML: declarations, statements and expressions. */
public fun tomlGrammar(): Grammar = grammar("toml", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'['", "Identifier", "Block")
        alt("']'", "Identifier", "Group", "Block")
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

/** XML language definition for the expansion parser catalog. */
public val xmlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "xml",
        displayName = "XML",
        extensions = listOf(
            "xml",
            "xsd",
            "xsl",
            "svg",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-xml",
        ),
        aliases = listOf(
            "xml",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "xml",
            "version",
            "encoding",
            "standalone",
            "doctype",
            "element",
            "attlist",
            "entity",
            "notation",
            "cdata",
        ),
        typeNames = setOf(
            "string",
            "integer",
            "boolean",
            "decimal",
            "dateTime",
            "anyURI",
            "ID",
            "IDREF",
            "NMTOKEN",
        ),
        builtins = setOf(
            "LinearLayout",
            "TextView",
            "Button",
            "ImageView",
            "RecyclerView",
            "ConstraintLayout",
            "FrameLayout",
        ),
        operators = listOf(
            "=",
            "/",
            "<",
            ">",
            "?",
            "!",
            ":",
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
                regex = "<([A-Za-z_][A-Za-z0-9_.-]*)",
                nameGroup = 1,
                description = "XML element tag",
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
                title = "XML element",
                body = listOf(
                    "<\u00241>\u00242</\u00241>",
                    "\u00240",
                ),
                description = "Insert a XML element",
            ),
            SnippetSpec(
                trigger = "attr",
                title = "XML attribute",
                body = listOf(
                    "\u00241=\"\u00242\"",
                    "\u00240",
                ),
                description = "Insert a XML attribute",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "XML comment",
                body = listOf(
                    "<!-- \u00241 -->",
                    "\u00240",
                ),
                description = "Insert a XML comment",
            ),
            SnippetSpec(
                trigger = "doc",
                title = "XML document",
                body = listOf(
                    "<\u00241>",
                    "  \u00240",
                    "</\u00241>",
                ),
                description = "Insert a XML document skeleton",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "xml-forbidden",
                regex = "DOCTYPE",
                message = "'DOCTYPE' is discouraged in XML",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "xml-xxe-doctype",
                regex = "<!DOCTYPE[^>]*\\[",
                message = "Internal DTD subsets enable XXE",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "xml-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in XML source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "xml-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in XML",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "<?xml version=\"1.0\" encoding=\"utf-8\"?>",
            "<LinearLayout xmlns:android=\"http://schemas.android.com/apk/res/android\">",
            "    <TextView android:text=\"Hello\" />",
            "</LinearLayout>",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "DOCTYPE",
        ),
    ),
)

/** Grammar sketch for XML: declarations, statements and expressions. */
public fun xmlGrammar(): Grammar = grammar("xml", "Program") {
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
