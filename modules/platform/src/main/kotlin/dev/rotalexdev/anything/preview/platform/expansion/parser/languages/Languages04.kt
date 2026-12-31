package dev.rotalexdev.anything.preview.platform.expansion.parser.languages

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

/** Ruby language definition for the expansion parser catalog. */
public val rubySpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "ruby",
        displayName = "Ruby",
        extensions = listOf(
            "rb",
            "rake",
            "gemspec",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-ruby",
        ),
        aliases = listOf(
            "ruby",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "alias",
            "and",
            "begin",
            "BEGIN",
            "break",
            "case",
            "class",
            "def",
            "defined",
            "do",
            "else",
            "elsif",
            "end",
            "END",
            "ensure",
            "false",
            "for",
            "if",
            "in",
            "module",
            "next",
            "nil",
            "not",
            "or",
            "redo",
            "rescue",
            "retry",
            "return",
            "self",
            "super",
            "then",
            "true",
            "undef",
            "unless",
            "until",
            "when",
            "while",
            "yield",
            "require",
            "attr_accessor",
            "attr_reader",
            "private",
            "public",
            "protected",
            "lambda",
            "proc",
        ),
        typeNames = setOf(
            "String",
            "Integer",
            "Float",
            "Array",
            "Hash",
            "Symbol",
            "Object",
            "Class",
            "Module",
            "Numeric",
            "Time",
            "Date",
        ),
        builtins = setOf(
            "puts",
            "print",
            "p",
            "raise",
            "require_relative",
            "each",
            "map",
            "select",
            "reject",
            "inject",
            "freeze",
            "dup",
            "clone",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "++",
            "--",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            "->",
            "=>",
            "::",
            "?.",
            "?:",
            "..",
            "...",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
            "^",
            "~",
            "?",
            ":",
        ),
        lineComments = listOf(
            "#",
        ),
        blockComments = listOf(
            BlockCommentSpec(
                start = "=begin",
                end = "=end",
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
        blockStyle = BlockStyle.END_KEYWORD,
        declarations = listOf(
            DeclarationPattern(
                kind = SymbolKind.CLASS,
                regex = "\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Ruby class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bdef\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "Ruby function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "(@name)\\s*=",
                nameGroup = 1,
                description = "Ruby variable assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "Ruby constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "Ruby import",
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
        statementTerminators = listOf(),
        annotationPrefix = null,
        preprocessorPrefix = null,
    ),
    assistance = AssistanceSpec(
        snippets = listOf(
            SnippetSpec(
                trigger = "fn",
                title = "Ruby function",
                body = listOf(
                    "def \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Ruby function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "Ruby conditional",
                body = listOf(
                    "if \u00241",
                    "  \u00242",
                    "else",
                    "  \u00240",
                    "end",
                ),
                description = "Ruby if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "Ruby loop",
                body = listOf(
                    "for \u00241 in \u00242",
                    "  \u00240",
                    "end",
                ),
                description = "Ruby for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "Ruby class",
                body = listOf(
                    "class \u00241",
                    "  \u00240",
                    "end",
                ),
                description = "Define a Ruby class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "ruby-debug-output",
                regex = "\\bputs\\b",
                message = "Debug output via puts should not ship in Ruby",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ruby-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in Ruby",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ruby-global-var",
                regex = "\\\u0024[a-z_]+",
                message = "Global variables make state hard to trace",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ruby-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "Ruby type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ruby-todo-marker",
                regex = "\\bTODO\\b",
                message = "Unresolved TODO in Ruby source",
                severity = Severity.INFO,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ruby-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in Ruby",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "class Greeter",
            "  def initialize(name)",
            "    @name = name",
            "  end",
            "  def greet",
            "    \"Hello #{@name}\"",
            "  end",
            "end",
        ),
        debugPrintToken = "puts",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for Ruby: declarations, statements and expressions. */
public fun rubyGrammar(): Grammar = grammar("ruby", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'def'", "Identifier", "Group", "Block")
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
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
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

/** PHP language definition for the expansion parser catalog. */
public val phpSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "php",
        displayName = "PHP",
        extensions = listOf(
            "php",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-php",
        ),
        aliases = listOf(
            "php",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "abstract",
            "and",
            "array",
            "as",
            "break",
            "callable",
            "case",
            "catch",
            "class",
            "clone",
            "const",
            "continue",
            "declare",
            "default",
            "do",
            "echo",
            "else",
            "elseif",
            "enddeclare",
            "endfor",
            "endforeach",
            "endif",
            "endswitch",
            "endwhile",
            "extends",
            "final",
            "finally",
            "fn",
            "for",
            "foreach",
            "function",
            "global",
            "goto",
            "if",
            "implements",
            "include",
            "instanceof",
            "insteadof",
            "interface",
            "isset",
            "list",
            "match",
            "namespace",
            "new",
            "or",
            "private",
            "protected",
            "public",
            "readonly",
            "require",
            "return",
            "static",
            "switch",
            "throw",
            "trait",
            "try",
            "unset",
            "use",
            "var",
            "while",
            "xor",
            "yield",
            "true",
            "false",
            "null",
        ),
        typeNames = setOf(
            "int",
            "float",
            "bool",
            "string",
            "object",
            "mixed",
            "void",
            "iterable",
            "self",
            "parent",
        ),
        builtins = setOf(
            "print",
            "var_dump",
            "count",
            "strlen",
            "array_map",
            "array_filter",
            "implode",
            "explode",
            "json_encode",
            "json_decode",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "++",
            "--",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            "->",
            "=>",
            "::",
            "?.",
            "?:",
            "..",
            "...",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
            "^",
            "~",
            "?",
            ":",
            "===",
            "!==",
            "**",
            "??",
        ),
        lineComments = listOf(
            "//",
            "#",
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
                regex = "\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "PHP class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "\\bfunction\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "PHP function declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "(\\\u0024message)\\s*=",
                nameGroup = 1,
                description = "PHP variable assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "PHP constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "PHP import",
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
                title = "PHP function",
                body = listOf(
                    "function \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a PHP function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "PHP conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "PHP if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "PHP loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "PHP for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "PHP class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a PHP class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "php-debug-output",
                regex = "\\bvar_dump\\b",
                message = "Debug output via var_dump should not ship in PHP",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "php-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in PHP",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "php-superglobal",
                regex = "\\\u0024_(GET|POST|REQUEST)",
                message = "Validate superglobal input before use",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "php-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "PHP type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "php-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in PHP; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "php-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in PHP",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "<?php",
            "class Greeter {",
            "    public function greet(): string {",
            "        \u0024message = \"Hello\";",
            "        return \u0024message;",
            "    }",
            "}",
        ),
        debugPrintToken = "var_dump",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for PHP: declarations, statements and expressions. */
public fun phpGrammar(): Grammar = grammar("php", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'function'", "Identifier", "Group", "Block")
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
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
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

/** JavaScript language definition for the expansion parser catalog. */
public val javascriptSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "javascript",
        displayName = "JavaScript",
        extensions = listOf(
            "js",
            "mjs",
            "cjs",
            "jsx",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-javascript",
        ),
        aliases = listOf(
            "javascript",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "break",
            "case",
            "catch",
            "class",
            "const",
            "continue",
            "debugger",
            "default",
            "delete",
            "do",
            "else",
            "export",
            "extends",
            "false",
            "finally",
            "for",
            "function",
            "if",
            "import",
            "in",
            "instanceof",
            "let",
            "new",
            "null",
            "return",
            "super",
            "switch",
            "this",
            "throw",
            "true",
            "try",
            "typeof",
            "var",
            "void",
            "while",
            "with",
            "yield",
            "async",
            "await",
            "of",
            "static",
            "get",
            "set",
        ),
        typeNames = setOf(
            "String",
            "Number",
            "Boolean",
            "Object",
            "Array",
            "Promise",
            "Map",
            "Set",
            "Symbol",
            "BigInt",
            "Date",
            "RegExp",
            "Error",
        ),
        builtins = setOf(
            "console",
            "log",
            "require",
            "module",
            "exports",
            "parseInt",
            "parseFloat",
            "isNaN",
            "encodeURIComponent",
            "setTimeout",
            "setInterval",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "++",
            "--",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            "->",
            "=>",
            "::",
            "?.",
            "?:",
            "..",
            "...",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
            "^",
            "~",
            "?",
            ":",
            "===",
            "!==",
            "**",
            "??",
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
            StringSpec(
                quote = "`",
                multiline = true,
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
                regex = "\\bclass\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "JavaScript class declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_][A-Za-z0-9_]*)\\s*\\(\\)\\s*\\{",
                nameGroup = 1,
                description = "JavaScript function definition",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bconst\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "JavaScript variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "JavaScript constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "JavaScript import",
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
                title = "JavaScript function",
                body = listOf(
                    "greet \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a JavaScript function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "JavaScript conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "JavaScript if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "JavaScript loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "JavaScript for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "JavaScript class",
                body = listOf(
                    "class \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a JavaScript class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "javascript-debug-output",
                regex = "\\blog\\b",
                message = "Debug output via log should not ship in JavaScript",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "javascript-forbidden",
                regex = "eval",
                message = "'eval' is discouraged in JavaScript",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "js-var",
                regex = "\\bvar\\s+\\w+",
                message = "Prefer let or const over var",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "javascript-type-name-case",
                regex = "\\bclass\\s+[a-z]",
                message = "JavaScript type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "javascript-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in JavaScript; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "javascript-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in JavaScript",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "class Greeter {",
            "  constructor(name) {",
            "    this.name = name;",
            "  }",
            "  greet() {",
            "    const message = \"Hello\";",
            "    return message + this.name;",
            "  }",
            "}",
        ),
        debugPrintToken = "log",
        forbiddenTokens = listOf(
            "eval",
        ),
    ),
)

/** Grammar sketch for JavaScript: declarations, statements and expressions. */
public fun javascriptGrammar(): Grammar = grammar("javascript", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'class'", "Identifier", "Block")
        alt("'greet'", "Identifier", "Group", "Block")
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
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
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

/** TypeScript language definition for the expansion parser catalog. */
public val typescriptSpec: LanguageSpec = LanguageSpec(
    identity = LanguageIdentity(
        id = "typescript",
        displayName = "TypeScript",
        extensions = listOf(
            "ts",
            "tsx",
            "mts",
            "cts",
        ),
        fileNames = listOf(),
        mimeTypes = listOf(
            "text/x-typescript",
        ),
        aliases = listOf(
            "typescript",
        ),
    ),
    lexical = LexicalSpec(
        keywords = setOf(
            "break",
            "case",
            "catch",
            "class",
            "const",
            "continue",
            "debugger",
            "default",
            "delete",
            "do",
            "else",
            "export",
            "extends",
            "false",
            "finally",
            "for",
            "function",
            "if",
            "import",
            "in",
            "instanceof",
            "let",
            "new",
            "null",
            "return",
            "super",
            "switch",
            "this",
            "throw",
            "true",
            "try",
            "typeof",
            "var",
            "void",
            "while",
            "with",
            "yield",
            "async",
            "await",
            "of",
            "static",
            "get",
            "set",
            "interface",
            "type",
            "enum",
            "namespace",
            "declare",
            "abstract",
            "readonly",
            "private",
            "protected",
            "public",
            "implements",
            "keyof",
            "infer",
            "is",
            "as",
            "satisfies",
        ),
        typeNames = setOf(
            "string",
            "number",
            "boolean",
            "object",
            "unknown",
            "never",
            "any",
            "Promise",
            "Array",
            "Map",
            "Set",
            "Record",
            "Partial",
            "Required",
            "Readonly",
            "Pick",
            "Omit",
        ),
        builtins = setOf(
            "console",
            "log",
            "require",
            "parseInt",
            "parseFloat",
            "isNaN",
            "encodeURIComponent",
            "setTimeout",
            "setInterval",
        ),
        operators = listOf(
            "==",
            "!=",
            "<=",
            ">=",
            "&&",
            "||",
            "++",
            "--",
            "+=",
            "-=",
            "*=",
            "/=",
            "%=",
            "->",
            "=>",
            "::",
            "?.",
            "?:",
            "..",
            "...",
            "=",
            "<",
            ">",
            "+",
            "-",
            "*",
            "/",
            "%",
            "!",
            "&",
            "|",
            "^",
            "~",
            "?",
            ":",
            "===",
            "!==",
            "**",
            "??",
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
            StringSpec(
                quote = "`",
                multiline = true,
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
                regex = "\\binterface\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "TypeScript interface declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.FUNCTION,
                regex = "^([a-z_][A-Za-z0-9_]*)\\s*\\(\\)\\s*\\{",
                nameGroup = 1,
                description = "TypeScript function definition",
            ),
            DeclarationPattern(
                kind = SymbolKind.VARIABLE,
                regex = "\\bconst\\s+([A-Za-z_][A-Za-z0-9_]*)",
                nameGroup = 1,
                description = "TypeScript variable declaration",
            ),
            DeclarationPattern(
                kind = SymbolKind.CONSTANT,
                regex = "\\b([A-Z][A-Z0-9_]{2,})\\s*=",
                nameGroup = 1,
                description = "TypeScript constant assignment",
            ),
            DeclarationPattern(
                kind = SymbolKind.MODULE,
                regex = "^\\s*(?:import|use|require|include|using)\\s+([A-Za-z_][A-Za-z0-9_.]*)",
                nameGroup = 1,
                description = "TypeScript import",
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
                title = "TypeScript function",
                body = listOf(
                    "greet \u00241(\u00242) {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a TypeScript function",
            ),
            SnippetSpec(
                trigger = "if",
                title = "TypeScript conditional",
                body = listOf(
                    "if (\u00241) {",
                    "    \u00242",
                    "} else {",
                    "    \u00240",
                    "}",
                ),
                description = "TypeScript if/else",
            ),
            SnippetSpec(
                trigger = "for",
                title = "TypeScript loop",
                body = listOf(
                    "for (\u00241) {",
                    "    \u00240",
                    "}",
                ),
                description = "TypeScript for loop",
            ),
            SnippetSpec(
                trigger = "class",
                title = "TypeScript class",
                body = listOf(
                    "interface \u00241 {",
                    "    \u00240",
                    "}",
                ),
                description = "Define a TypeScript class",
            ),
        ),
        diagnosticRules = listOf(
            LanguageDiagnosticRule(
                id = "typescript-debug-output",
                regex = "\\blog\\b",
                message = "Debug output via log should not ship in TypeScript",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "typescript-forbidden",
                regex = "any",
                message = "'any' is discouraged in TypeScript",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "ts-any",
                regex = ":\\s*any\\b",
                message = "Avoid any; use unknown or a precise type",
                severity = Severity.WARNING,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "typescript-type-name-case",
                regex = "\\binterface\\s+[a-z]",
                message = "TypeScript type names should start with an uppercase letter",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "typescript-empty-block",
                regex = "\\{\\s*\\}",
                message = "Empty block in TypeScript; add a comment or remove it",
                severity = Severity.HINT,
                negated = false,
            ),
            LanguageDiagnosticRule(
                id = "typescript-long-identifier",
                regex = "\\b[A-Za-z_][A-Za-z0-9_]{40,}\\b",
                message = "Identifier longer than 40 characters in TypeScript",
                severity = Severity.HINT,
                negated = false,
            ),
        ),
        sampleLines = listOf(
            "interface Greeter {",
            "  name: string;",
            "  greet(): string;",
            "}",
            "const greeter: Greeter = {",
            "  name: \"Ada\",",
            "  greet() { return \"Hello\"; },",
            "};",
        ),
        debugPrintToken = "log",
        forbiddenTokens = listOf(
            "any",
        ),
    ),
)

/** Grammar sketch for TypeScript: declarations, statements and expressions. */
public fun typescriptGrammar(): Grammar = grammar("typescript", "Program") {
    rule("Program") {
        alt("Declaration", "Program")
        epsilon()
    }
    rule("Declaration") {
        alt("'interface'", "Identifier", "Block")
        alt("'greet'", "Identifier", "Group", "Block")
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
        alt("'if'", "Expression", "Block")
        alt("'return'", "Expression")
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
