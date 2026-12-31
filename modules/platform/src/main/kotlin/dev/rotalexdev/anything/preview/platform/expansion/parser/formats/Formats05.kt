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

/** GraphQL language definition for the expansion parser catalog. */
public val graphqlSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "graphql",
        displayName = "GraphQL",
        extensions = listOf(
            "graphql",
            "gql",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-graphql",
        ),
        aliases = listOf(
            "graphql",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "type",
            "interface",
            "union",
            "enum",
            "input",
            "scalar",
            "schema",
            "query",
            "mutation",
            "subscription",
            "fragment",
            "on",
            "extend",
            "implements",
            "directive",
            "repeatable",
            "true",
            "false",
            "null",
        ),
        typeNames = setOf(
            "String",
            "Int",
            "Float",
            "Boolean",
            "ID",
            "DateTime",
            "JSON",
            "Upload",
        ),
        builtins = setOf(
            "include",
            "skip",
            "deprecated",
            "specifiedBy",
            "oneOf",
        ),
        operators = listOf(
            ":",
            "!",
            "=",
            "|",
            "&",
            "\u0024",
            "(",
            ")",
            "{",
            "}",
            "[",
            "]",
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
                kind = SymbolKind.CLASS,
                regex = "^type\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "GraphQL type",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^\\s*([A-Za-z_][A-Za-z0-9_]*)\\s*:",
                nameGroup = 1,
                description = "GraphQL field",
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
                title = "GraphQL function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a GraphQL function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "GraphQL conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "GraphQL if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "GraphQL loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "GraphQL for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "GraphQL class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a GraphQL class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "graphql-forbidden",
                regex = "__schema",
                message = "'__schema' is discouraged in GraphQL",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "graphql-introspection",
                regex = "__schema",
                message = "Disable introspection in production",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "graphql-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "GraphQL type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "graphql-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in GraphQL; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "graphql-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in GraphQL",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "type Greeter {",
            "  id: ID!",
            "  name: String!",
            "  greeting: String",
            "}",
            "type Query {",
            "  greeter(id: ID!): Greeter",
            "}",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "__schema",
        ),
    ),
)

/** Grammar sketch for GraphQL: declarations, statements and expressions. */
public fun graphqlGrammar(): Grammar = grammar("graphql", "Program") {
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
        alt("'!'", "Expression")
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

/** Protocol Buffers language definition for the expansion parser catalog. */
public val protobufSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "protobuf",
        displayName = "Protocol Buffers",
        extensions = listOf(
            "proto",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-protobuf",
        ),
        aliases = listOf(
            "protobuf",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "syntax",
            "package",
            "import",
            "option",
            "message",
            "enum",
            "service",
            "rpc",
            "returns",
            "stream",
            "reserved",
            "extensions",
            "extend",
            "oneof",
            "map",
            "repeated",
            "optional",
            "required",
            "group",
            "weak",
            "public",
        ),
        typeNames = setOf(
            "double",
            "float",
            "int32",
            "int64",
            "uint32",
            "uint64",
            "sint32",
            "sint64",
            "fixed32",
            "fixed64",
            "sfixed32",
            "sfixed64",
            "bool",
            "string",
            "bytes",
        ),
        builtins = setOf(
            "java_package",
            "java_outer_classname",
            "go_package",
            "optimize_for",
            "cc_enable_arenas",
        ),
        operators = listOf(
            "=",
            ";",
            "{",
            "}",
            "[",
            "]",
            "<",
            ">",
            ".",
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
                kind = SymbolKind.CLASS,
                regex = "^message\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Proto message",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "^\\s*(?:repeated\\s+|optional\\s+)?\\w+\\s+([a-z_][a-z0-9_]*)\\s*=",
                nameGroup = 1,
                description = "Proto field",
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
                title = "Protocol Buffers function",
                body = listOf(
                    "fun \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Protocol Buffers function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Protocol Buffers conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "Protocol Buffers if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Protocol Buffers loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "Protocol Buffers for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Protocol Buffers class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a Protocol Buffers class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "protobuf-forbidden",
                regex = "required",
                message = "'required' is discouraged in Protocol Buffers",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "proto-required",
                regex = "^\\s*required\\b",
                message = "required fields are a proto2 footgun",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "protobuf-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Protocol Buffers type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "protobuf-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in Protocol Buffers; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "protobuf-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Protocol Buffers",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "syntax = \"proto3\";",
            "package greeter.v1;",
            "message Greeter {",
            "  string name = 1;",
            "  int32 count = 2;",
            "}",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(
            "required",
        ),
    ),
)

/** Grammar sketch for Protocol Buffers: declarations, statements and expressions. */
public fun protobufGrammar(): Grammar = grammar("protobuf", "Program") {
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

/** LaTeX language definition for the expansion parser catalog. */
public val latexSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "latex",
        displayName = "LaTeX",
        extensions = listOf(
            "tex",
            "sty",
            "cls",
            "bib",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-latex",
        ),
        aliases = listOf(
            "latex",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "documentclass",
            "usepackage",
            "begin",
            "end",
            "section",
            "subsection",
            "subsubsection",
            "paragraph",
            "chapter",
            "part",
            "title",
            "author",
            "date",
            "maketitle",
            "tableofcontents",
            "item",
            "emph",
            "textbf",
            "textit",
            "texttt",
            "underline",
            "href",
            "url",
            "includegraphics",
            "label",
            "ref",
            "cite",
            "footnote",
            "caption",
            "centering",
        ),
        typeNames = setOf(
            "article",
            "report",
            "book",
            "letter",
            "beamer",
        ),
        builtins = setOf(
            "amsmath",
            "graphicx",
            "hyperref",
            "geometry",
            "inputenc",
            "fontenc",
            "babel",
            "xcolor",
            "listings",
        ),
        operators = listOf(
            "\\",
            "{",
            "}",
            "[",
            "]",
            "\u0024",
            "&",
            "#",
            "^",
            "_",
            "~",
            "%",
        ),
        lineComments = listOf(
            "%",
        ),
        blockComments = listOf(),
        strings = listOf(),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.SECTION,
                regex = "\\\\section\\{([^}]+)\\}",
                nameGroup = 1,
                description = "LaTeX section",
            ),
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "\\\\title\\{([^}]+)\\}",
                nameGroup = 1,
                description = "LaTeX title",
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
                title = "LaTeX section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a LaTeX section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "LaTeX entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a LaTeX entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "LaTeX comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a LaTeX comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "LaTeX block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a LaTeX block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "latex-forbidden",
                regex = "\\\\write18",
                message = "'\\write18' is discouraged in LaTeX",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "latex-shell-escape",
                regex = "\\\\write18",
                message = "Shell escape executes arbitrary commands",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "latex-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in LaTeX source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "latex-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in LaTeX",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "\\documentclass{article}",
            "\\title{Greeter}",
            "\\begin{document}",
            "\\maketitle",
            "Hello, world.",
            "\\end{document}",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for LaTeX: declarations, statements and expressions. */
public fun latexGrammar(): Grammar = grammar("latex", "Program") {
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

/** Regular Expression language definition for the expansion parser catalog. */
public val regexSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "regex",
        displayName = "Regular Expression",
        extensions = listOf(
            "regex",
            "regexp",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-regex",
        ),
        aliases = listOf(
            "regex",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "d",
            "w",
            "s",
            "D",
            "W",
            "S",
            "b",
            "B",
            "A",
            "z",
            "G",
        ),
        typeNames = setOf(
            "character",
            "class",
            "group",
            "alternation",
            "quantifier",
            "anchor",
        ),
        builtins = setOf(
            "i",
            "m",
            "x",
            "u",
            "g",
            "y",
        ),
        operators = listOf(
            "^",
            "\u0024",
            ".",
            "*",
            "+",
            "?",
            "{",
            "}",
            "[",
            "]",
            "(",
            ")",
            "|",
            "\\",
        ),
        lineComments = listOf(),
        blockComments = listOf(),
        strings = listOf(),
        caseSensitive = true,
    ),
    structure = StructureSpec(
        blockStyle = BlockStyle.NONE,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.KEY,
                regex = "\\(\\?<([A-Za-z_][A-Za-z0-9_]*)>",
                nameGroup = 1,
                description = "Named capture group",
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
                title = "Regular Expression section",
                body = listOf(
                    "\u00241",
                    "\u00240",
                ),
                description = "Insert a Regular Expression section",
            ),
            SnippetSpec(
                trigger = "entry",
                title = "Regular Expression entry",
                body = listOf(
                    "\u00241 = \u00242",
                    "\u00240",
                ),
                description = "Insert a Regular Expression entry",
            ),
            SnippetSpec(
                trigger = "comment",
                title = "Regular Expression comment",
                body = listOf(
                    "# \u00241",
                    "\u00240",
                ),
                description = "Insert a Regular Expression comment",
            ),
            SnippetSpec(
                trigger = "block",
                title = "Regular Expression block",
                body = listOf(
                    "\u00241 {",
                    "  \u00240",
                    "}",
                ),
                description = "Insert a Regular Expression block",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "regex-forbidden",
                regex = "\\.\\*\\.\\*",
                message = "'.*.*' is discouraged in Regular Expression",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "regex-nested-quantifier",
                regex = "\\(\\.\\*\\)\\+",
                message = "Nested quantifiers risk catastrophic backtracking",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "regex-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Regular Expression source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "regex-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Regular Expression",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "^(?<name>[A-Za-z_][A-Za-z0-9_]*)\\s*=\\s*(?<value>.+)\u0024",
        ),
        debugPrintToken = null,
        forbiddenTokens = listOf(),
    ),
)

/** Grammar sketch for Regular Expression: declarations, statements and expressions. */
public fun regexGrammar(): Grammar = grammar("regex", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'('", "Identifier", "Block")
        alt("')'", "Identifier", "Group", "Block")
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
        alt("'|'", "Expression", "Block")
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
